package com.exteragram.messenger.vault;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.StatsController;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/** Background vault archiver and manual deep-scanner (all or N messages per chat) (8A). */
public final class BackgroundArchiver {

    public static final class ScanProgress {
        public final int currentChat;
        public final int totalChats;
        public final int mediaEnqueued;
        public final boolean completed;

        public ScanProgress(int currentChat, int totalChats, int mediaEnqueued, boolean completed) {
            this.currentChat = currentChat;
            this.totalChats = totalChats;
            this.mediaEnqueued = mediaEnqueued;
            this.completed = completed;
        }
    }

    private static final BackgroundArchiver[] instances = new BackgroundArchiver[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            locks[i] = new Object();
        }
    }

    public static BackgroundArchiver getInstance(int account) {
        int safe = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        BackgroundArchiver local = instances[safe];
        if (local == null) {
            synchronized (locks[safe]) {
                local = instances[safe];
                if (local == null) {
                    instances[safe] = local = new BackgroundArchiver(safe);
                }
            }
        }
        return local;
    }

    private final int currentAccount;
    private final DispatchQueue archiverQueue;
    private final AtomicBoolean syncing = new AtomicBoolean(false);
    private volatile boolean started = false;

    private BackgroundArchiver(int account) {
        this.currentAccount = account;
        this.archiverQueue = new DispatchQueue("wgArchiver_" + account);
    }

    public void start() {
        if (started) {
            return;
        }
        started = true;
        if (ExteraConfig.getVaultBackgroundArchiverEnabled()
                && ExteraConfig.getVaultBackgroundArchiverActivationTime() == 0L) {
            ExteraConfig.setVaultBackgroundArchiverActivationTime(System.currentTimeMillis() / 1000L);
        }
        if (ExteraConfig.getVaultBackgroundArchiverEnabled()
                && ExteraConfig.getVaultBackgroundArchiverMode() == VaultPolicy.ARCHIVER_FULL_SYNC) {
            triggerSync(false);
        }
    }

    public void onNewMessage(long dialogId, TLRPC.Message message) {
        if (dialogId == 0L || message == null) {
            return;
        }
        if (!ExteraConfig.getVaultAutoDownload() && !ExteraConfig.getVaultBackgroundArchiverEnabled()) {
            return;
        }
        long activationTime = ExteraConfig.getVaultBackgroundArchiverActivationTime();
        if (ExteraConfig.getVaultBackgroundArchiverEnabled()
                && ExteraConfig.getVaultBackgroundArchiverMode() == VaultPolicy.ARCHIVER_NEW_ONLY
                && activationTime > 0L
                && message.date > 0
                && message.date < activationTime - 60L) {
            return;
        }
        VaultPreferences prefs = VaultPreferences.getInstance(currentAccount);
        if (prefs.canVaultDownload(dialogId, message)) {
            VaultManager.getInstance(currentAccount).isolateMediaForMessage(
                    new MessageObject(currentAccount, message, false, false));
        }
    }

    public void triggerSync(boolean force) {
        if (!force && (!ExteraConfig.getVaultBackgroundArchiverEnabled()
                || ExteraConfig.getVaultBackgroundArchiverMode() != VaultPolicy.ARCHIVER_FULL_SYNC)) {
            return;
        }
        if (ExteraConfig.getVaultAutoDownloadOnlyWifi()
                && ApplicationLoader.getAutodownloadNetworkType() != StatsController.TYPE_WIFI) {
            return;
        }
        forceDeepScanAll(100, null);
    }

    /** Deep-scans up to maxMessages (or all when maxMessages <= 0) for one dialog and archives media to Vault. */
    public void forceScanDialog(long dialogId, int maxMessages, Utilities.Callback<Integer> onComplete) {
        if (dialogId == 0L) {
            if (onComplete != null) {
                onComplete.run(0);
            }
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            TLRPC.InputPeer peer = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
            if (peer == null || peer instanceof TLRPC.TL_inputPeerEmpty) {
                if (onComplete != null) {
                    onComplete.run(0);
                }
                return;
            }
            scanDialogPage(dialogId, peer, 0, maxMessages, 0, 0, onComplete);
        });
    }

    private void scanDialogPage(
            long dialogId,
            TLRPC.InputPeer peer,
            int offsetId,
            int maxMessages,
            int scannedSoFar,
            int archivedSoFar,
            Utilities.Callback<Integer> onComplete) {
        TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
        req.peer = peer;
        req.offset_id = offsetId;
        int remaining = maxMessages > 0 ? Math.min(100, maxMessages - scannedSoFar) : 100;
        req.limit = Math.max(1, remaining);

        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> {
            if (error != null || !(response instanceof TLRPC.messages_Messages)) {
                if (onComplete != null) {
                    AndroidUtilities.runOnUIThread(() -> onComplete.run(archivedSoFar));
                }
                return;
            }
            TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
            if (res.messages == null || res.messages.isEmpty()) {
                if (onComplete != null) {
                    AndroidUtilities.runOnUIThread(() -> onComplete.run(archivedSoFar));
                }
                return;
            }

            VaultPreferences prefs = VaultPreferences.getInstance(currentAccount);
            VaultManager vault = VaultManager.getInstance(currentAccount);
            int enqueued = 0;
            int minId = offsetId;
            for (int i = 0; i < res.messages.size(); i++) {
                TLRPC.Message msg = res.messages.get(i);
                if (msg == null) {
                    continue;
                }
                if (minId == 0 || msg.id < minId) {
                    minId = msg.id;
                }
                if (prefs.canVaultDownload(dialogId, msg)
                        || (prefs.getChatOverride(dialogId).mode == VaultPolicy.MODE_ALWAYS
                                && VaultPreferences.resolveMediaKind(msg) != VaultPolicy.MediaKind.NONE)) {
                    vault.isolateMediaForMessage(new MessageObject(currentAccount, msg, false, false));
                    enqueued++;
                }
            }
            int nextScanned = scannedSoFar + res.messages.size();
            int nextArchived = archivedSoFar + enqueued;
            boolean reachedLimit = maxMessages > 0 && nextScanned >= maxMessages;
            if (res.messages.size() < req.limit || reachedLimit || minId == offsetId) {
                if (onComplete != null) {
                    AndroidUtilities.runOnUIThread(() -> onComplete.run(nextArchived));
                }
            } else {
                final int nextOffset = minId;
                archiverQueue.postRunnable(() ->
                        scanDialogPage(dialogId, peer, nextOffset, maxMessages, nextScanned, nextArchived, onComplete), 400L);
            }
        });
    }

    /** Deep-scans recent dialogs sequentially so FloodWait is avoided. */
    public void forceDeepScanAll(int messagesPerChat, Utilities.Callback<ScanProgress> progressCallback) {
        if (!syncing.compareAndSet(false, true)) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            ArrayList<TLRPC.Dialog> dialogs = new ArrayList<>(MessagesController.getInstance(currentAccount).getAllDialogs());
            ArrayList<Long> targets = new ArrayList<>();
            VaultPreferences prefs = VaultPreferences.getInstance(currentAccount);
            for (TLRPC.Dialog d : dialogs) {
                if (d == null || d.id == 0L) {
                    continue;
                }
                if (d.folder_id == 1 && !ExteraConfig.getVaultScopeArchived()) {
                    continue;
                }
                if (prefs.isChatAntiDelete(d.id)) {
                    targets.add(d.id);
                }
            }
            if (targets.isEmpty()) {
                syncing.set(false);
                if (progressCallback != null) {
                    progressCallback.run(new ScanProgress(0, 0, 0, true));
                }
                return;
            }
            scanNextTarget(targets, 0, 0, messagesPerChat, progressCallback);
        });
    }

    private void scanNextTarget(
            ArrayList<Long> targets,
            int index,
            int totalEnqueued,
            int messagesPerChat,
            Utilities.Callback<ScanProgress> progressCallback) {
        if (index >= targets.size()) {
            syncing.set(false);
            if (progressCallback != null) {
                AndroidUtilities.runOnUIThread(() ->
                        progressCallback.run(new ScanProgress(targets.size(), targets.size(), totalEnqueued, true)));
            }
            return;
        }
        long did = targets.get(index);
        if (progressCallback != null) {
            AndroidUtilities.runOnUIThread(() ->
                    progressCallback.run(new ScanProgress(index + 1, targets.size(), totalEnqueued, false)));
        }
        forceScanDialog(did, messagesPerChat, added -> {
            int sum = totalEnqueued + (added != null ? added : 0);
            archiverQueue.postRunnable(() ->
                    scanNextTarget(targets, index + 1, sum, messagesPerChat, progressCallback), 300L);
        });
    }
}
