package com.exteragram.messenger.automation;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.R;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BulletinFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Unknown-sender private DM anti-spam controller backed by AntiSpamPolicy. */
public final class AntiSpamController implements NotificationCenter.NotificationCenterDelegate {

    private static final String PREF_PREFIX = "wg_antispam_";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_BLOCK_UNKNOWN_LINKS = "block_unknown_links";
    private static final String KEY_KEYWORDS = "keywords";
    private static final String KEY_ACTION = "action";
    private static final String KEY_BLOCKED_COUNT = "blocked_count";

    private static final AntiSpamController[] instances = new AntiSpamController[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            locks[i] = new Object();
        }
    }

    public static AntiSpamController getInstance(int account) {
        int safeAccount = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        AntiSpamController local = instances[safeAccount];
        if (local == null) {
            synchronized (locks[safeAccount]) {
                local = instances[safeAccount];
                if (local == null) {
                    instances[safeAccount] = local = new AntiSpamController(safeAccount);
                }
            }
        }
        return local;
    }

    private final int currentAccount;
    private final Object stateLock = new Object();
    private final AtomicInteger blockedCount = new AtomicInteger(0);
    private final AutomationRuleModel.DeduplicationWindow dedup = new AutomationRuleModel.DeduplicationWindow(256);

    private long loadedOwnerId = Long.MIN_VALUE;
    private boolean started;
    private volatile boolean enabled;
    private volatile boolean blockUnknownLinks = true;
    private volatile String keywords = "";
    private volatile AntiSpamPolicy.Action action = AntiSpamPolicy.Action.MUTE;

    private AntiSpamController(int account) {
        this.currentAccount = account;
        ensureLoaded();
    }

    private long currentOwnerId() {
        UserConfig uc = UserConfig.getInstance(currentAccount);
        long id = uc != null ? uc.getClientUserId() : 0L;
        return id != 0L ? id : (long) currentAccount;
    }

    private SharedPreferences prefs() {
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return null;
        }
        return context.getSharedPreferences(PREF_PREFIX + currentOwnerId(), Context.MODE_PRIVATE);
    }

    private void ensureLoaded() {
        long owner = currentOwnerId();
        synchronized (stateLock) {
            if (loadedOwnerId == owner) {
                return;
            }
            loadedOwnerId = owner;
            SharedPreferences sp = prefs();
            if (sp == null) {
                return;
            }
            enabled = sp.getBoolean(KEY_ENABLED, false);
            blockUnknownLinks = sp.getBoolean(KEY_BLOCK_UNKNOWN_LINKS, true);
            keywords = sp.getString(KEY_KEYWORDS, "");
            action = AntiSpamPolicy.Action.fromCode(sp.getInt(KEY_ACTION, AntiSpamPolicy.Action.MUTE.code));
            blockedCount.set(sp.getInt(KEY_BLOCKED_COUNT, 0));
        }
    }

    public synchronized void start() {
        if (started) {
            return;
        }
        started = true;
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getInstance(currentAccount)
                .addObserver(this, NotificationCenter.didReceiveNewMessages));
    }

    public synchronized void stop() {
        if (!started) {
            return;
        }
        started = false;
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getInstance(currentAccount)
                .removeObserver(this, NotificationCenter.didReceiveNewMessages));
    }

    public boolean isEnabled() {
        ensureLoaded();
        return enabled;
    }

    public void setEnabled(boolean value) {
        ensureLoaded();
        synchronized (stateLock) {
            enabled = value;
            SharedPreferences sp = prefs();
            if (sp != null) sp.edit().putBoolean(KEY_ENABLED, value).apply();
        }
    }

    public boolean isBlockUnknownLinks() {
        ensureLoaded();
        return blockUnknownLinks;
    }

    public void setBlockUnknownLinks(boolean value) {
        ensureLoaded();
        synchronized (stateLock) {
            blockUnknownLinks = value;
            SharedPreferences sp = prefs();
            if (sp != null) sp.edit().putBoolean(KEY_BLOCK_UNKNOWN_LINKS, value).apply();
        }
    }

    public String getKeywords() {
        ensureLoaded();
        return keywords != null ? keywords : "";
    }

    public void setKeywords(String value) {
        String safe = value != null ? value.trim() : "";
        ensureLoaded();
        synchronized (stateLock) {
            keywords = safe;
            SharedPreferences sp = prefs();
            if (sp != null) sp.edit().putString(KEY_KEYWORDS, safe).apply();
        }
    }

    public AntiSpamPolicy.Action getAction() {
        ensureLoaded();
        return action;
    }

    public void setAction(AntiSpamPolicy.Action newAction) {
        AntiSpamPolicy.Action safe = newAction != null ? newAction : AntiSpamPolicy.Action.MUTE;
        ensureLoaded();
        synchronized (stateLock) {
            action = safe;
            SharedPreferences sp = prefs();
            if (sp != null) sp.edit().putInt(KEY_ACTION, safe.code).apply();
        }
    }

    public int getBlockedCount() {
        ensureLoaded();
        return blockedCount.get();
    }

    public void resetBlockedCount() {
        ensureLoaded();
        blockedCount.set(0);
        SharedPreferences sp = prefs();
        if (sp != null) sp.edit().putInt(KEY_BLOCKED_COUNT, 0).apply();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id != NotificationCenter.didReceiveNewMessages || account != currentAccount) {
            return;
        }
        ensureLoaded();
        if (!enabled) {
            return;
        }
        if (args == null || args.length <= 1 || Boolean.TRUE.equals(args.length > 2 ? args[2] : null)) {
            return;
        }
        if (!(args[1] instanceof ArrayList<?> rawList) || rawList.isEmpty()) {
            return;
        }
        for (int i = 0; i < rawList.size(); i++) {
            Object item = rawList.get(i);
            if (item instanceof MessageObject msg) {
                evaluateMessage(msg);
            }
        }
    }

    private void evaluateMessage(MessageObject msg) {
        if (msg == null || msg.isOut() || msg.isOutOwner()) {
            return;
        }
        long dialogId = msg.getDialogId();
        boolean isPrivate = DialogObject.isUserDialog(dialogId);
        if (!isPrivate) {
            return;
        }
        long fromId = msg.getFromChatId();
        if (fromId == 0L && msg.messageOwner != null && msg.messageOwner.from_id != null) {
            fromId = msg.messageOwner.from_id.user_id;
        }
        if (fromId <= 0L) {
            return;
        }

        boolean isContact = ContactsController.getInstance(currentAccount).isContact(fromId);
        TLRPC.User sender = MessagesController.getInstance(currentAccount).getUser(fromId);
        boolean trusted = UserObject.isService(fromId) || sender != null && (sender.verified || sender.bot || sender.self || sender.contact);

        String text = AutomationFacade.extractText(msg);
        String caption = AutomationFacade.extractCaption(msg);
        List<String> urls = AutomationFacade.extractUrls(msg, ContentFilterPolicy.combineText(text, caption));

        if (!AntiSpamPolicy.isSpam(enabled, false, true, isContact, trusted, blockUnknownLinks, keywords, text, caption, urls)) {
            return;
        }
        if (!dedup.markIfNew(currentOwnerId(), dialogId, msg.getId())) {
            return;
        }
        final long owner = currentOwnerId();
        final long userId = fromId;
        ifNeverWrote(dialogId, () -> {
            if (enabled && currentOwnerId() == owner) {
                applyAction(msg, sender, userId, dialogId);
            }
        });
    }

    /** A person the user has written to is not a stranger, even without a saved contact. */
    private void ifNeverWrote(long dialogId, Runnable action) {
        Integer readByPeer = MessagesController.getInstance(currentAccount).dialogs_read_outbox_max.get(dialogId);
        if (readByPeer != null && readByPeer > 0) {
            return;
        }
        MessagesStorage storage = MessagesStorage.getInstance(currentAccount);
        storage.getStorageQueue().postRunnable(() -> {
            // When the history cannot be read nothing is done: the action may delete the chat.
            boolean wrote = true;
            SQLiteCursor cursor = null;
            try {
                cursor = storage.getDatabase().queryFinalized("SELECT mid FROM messages_v2 WHERE uid = " + dialogId + " AND out = 1 LIMIT 1");
                wrote = cursor.next();
            } catch (Exception e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) {
                    cursor.dispose();
                }
            }
            if (!wrote) {
                AndroidUtilities.runOnUIThread(action);
            }
        });
    }

    private void applyAction(MessageObject msg, TLRPC.User sender, long userId, long dialogId) {
        FileLog.d("WickedgramAntiSpam: flagged spam from user=" + userId + " dialog=" + dialogId);
        int newCount = blockedCount.incrementAndGet();
        SharedPreferences sp = prefs();
        if (sp != null) {
            sp.edit().putInt(KEY_BLOCKED_COUNT, newCount).apply();
        }

        int date = msg.messageOwner != null ? msg.messageOwner.date : (int) (System.currentTimeMillis() / 1000L);
        MessagesController mc = MessagesController.getInstance(currentAccount);
        NotificationsController nc = NotificationsController.getInstance(currentAccount);
        AntiSpamPolicy.Action currentAction = action;

        if (currentAction == AntiSpamPolicy.Action.MUTE) {
            nc.muteUntil(dialogId, 0L, Integer.MAX_VALUE);
            mc.markDialogAsRead(dialogId, msg.getId(), 0, date, false, 0L, 0, true, 0);
        } else if (currentAction == AntiSpamPolicy.Action.ARCHIVE_AND_MUTE) {
            mc.addDialogToFolder(dialogId, 1, -1, 0L);
            nc.muteUntil(dialogId, 0L, Integer.MAX_VALUE);
            mc.markDialogAsRead(dialogId, msg.getId(), 0, date, false, 0L, 0, true, 0);
        } else if (currentAction == AntiSpamPolicy.Action.BLOCK) {
            mc.blockPeer(userId);
            mc.deleteDialog(dialogId, 0, false);
        }

        AndroidUtilities.runOnUIThread(() -> {
            try {
                BulletinFactory factory = BulletinFactory.global();
                if (factory != null) {
                    String senderName = sender != null ? ContactsController.formatName(sender.first_name, sender.last_name) : String.valueOf(userId);
                    String text = LocaleController.formatString(R.string.WgAntiSpamBlockedAlert, senderName);
                    factory.createSimpleBulletin(R.raw.chats_infotip, text).show();
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        });
    }
}
