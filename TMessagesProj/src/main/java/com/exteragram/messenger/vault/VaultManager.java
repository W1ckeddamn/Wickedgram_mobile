package com.exteragram.messenger.vault;

import android.content.Context;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.system.Os;
import android.text.TextUtils;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.utils.SecretMediaExport;
import com.exteragram.messenger.utils.StealthMode;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Owner-isolated local media vault, deletion-state cache, edit archive, ZIP export, and orphan cleaner (8A). */
public final class VaultManager implements NotificationCenter.NotificationCenterDelegate {

    public static final class VaultFileRecord {
        public final int mid;
        public final long dialogId;
        public final String fileName;
        public final String vaultPath;
        public final long sizeBytes;
        public final long modifiedMs;

        public VaultFileRecord(int mid, long dialogId, String fileName, String vaultPath, long sizeBytes, long modifiedMs) {
            this.mid = mid;
            this.dialogId = dialogId;
            this.fileName = fileName != null ? fileName : "";
            this.vaultPath = vaultPath != null ? vaultPath : "";
            this.sizeBytes = sizeBytes;
            this.modifiedMs = modifiedMs;
        }
    }

    public static final class VaultStats {
        public final int totalFiles;
        public final long totalBytes;

        public VaultStats(int totalFiles, long totalBytes) {
            this.totalFiles = totalFiles;
            this.totalBytes = totalBytes;
        }
    }

    private static final class PendingVaultMedia {
        final long ownerId;
        final int messageId;
        final long dialogId;
        final String fileName;
        final int editDate;

        PendingVaultMedia(long ownerId, int messageId, long dialogId, String fileName, int editDate) {
            this.ownerId = ownerId;
            this.messageId = messageId;
            this.dialogId = dialogId;
            this.fileName = fileName;
            this.editDate = editDate;
        }
    }

    private static final VaultManager[] instances = new VaultManager[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            locks[i] = new Object();
        }
    }

    public static VaultManager getInstance(int account) {
        int safe = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        VaultManager local = instances[safe];
        if (local == null) {
            synchronized (locks[safe]) {
                local = instances[safe];
                if (local == null) {
                    instances[safe] = local = new VaultManager(safe);
                }
            }
        }
        return local;
    }

    private final int currentAccount;
    private final DispatchQueue vaultQueue;
    private final ConcurrentHashMap<String, String> vaultCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> deletedCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> userDeletedMsgs = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, PendingVaultMedia> pendingDownloads = new ConcurrentHashMap<>();
    private volatile long loadedOwnerId = Long.MIN_VALUE;
    private volatile boolean started = false;
    private volatile long cachedTotalBytes = 0L;

    private VaultManager(int account) {
        this.currentAccount = account;
        this.vaultQueue = new DispatchQueue("wgVault_" + account);
    }

    public void start() {
        long owner = currentOwnerId();
        boolean ownerChanged = loadedOwnerId != owner;
        if (ownerChanged) {
            vaultCache.clear();
            deletedCache.clear();
            pendingDownloads.clear();
            cachedTotalBytes = 0L;
            loadedOwnerId = owner;
            MessagesStorage.getInstance(currentAccount).loadWickedgramVaultMappings(map -> {
                if (map != null) {
                    vaultCache.putAll(map);
                }
            });
            MessagesStorage.getInstance(currentAccount).loadWickedgramDeletedMessagesCache(map -> {
                if (map != null) {
                    deletedCache.putAll(map);
                }
            });
            vaultQueue.postRunnable(() -> cachedTotalBytes = computeDirSizeSync(getVaultDirForOwner(owner)));
        }
        if (!started) {
            started = true;
            AndroidUtilities.runOnUIThread(() ->
                    NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.fileLoaded));
        }
    }

    private long currentOwnerId() {
        return VaultPreferences.getInstance(currentAccount).currentOwnerId();
    }

    public File getVaultDir() {
        return getVaultDirForOwner(currentOwnerId());
    }

    private static File getVaultDirForOwner(long ownerId) {
        File dir = new File(ApplicationLoader.getFilesDirFixed(), "wg_vault/" + ownerId);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static String delKey(long ownerId, long dialogId, int mid) {
        return ownerId + "_" + dialogId + "_" + mid;
    }

    public boolean isMessageDeleted(long dialogId, int mid) {
        if (dialogId == 0L || mid == 0) {
            return false;
        }
        if (StealthPolicy.isMasked(StealthMode.isStealthBuild(), StealthMode.isUnlocked())) {
            return false;
        }
        start();
        return deletedCache.containsKey(delKey(currentOwnerId(), dialogId, mid));
    }

    /** Internal cache lookup ignoring Stealth UI masking, used when hiding deleted rows on lock. */
    public boolean isMessageDeletedRaw(long dialogId, int mid) {
        if (dialogId == 0L || mid == 0) {
            return false;
        }
        start();
        return deletedCache.containsKey(delKey(currentOwnerId(), dialogId, mid));
    }

    public long getDeletedDate(long dialogId, int mid) {
        if (dialogId == 0L || mid == 0) {
            return 0L;
        }
        if (StealthPolicy.isMasked(StealthMode.isStealthBuild(), StealthMode.isUnlocked())) {
            return 0L;
        }
        start();
        Long ts = deletedCache.get(delKey(currentOwnerId(), dialogId, mid));
        return ts != null ? ts : 0L;
    }

    public void markDeletedInCache(long dialogId, int mid, long deletedDateSec) {
        if (dialogId == 0L || mid == 0) {
            return;
        }
        start();
        deletedCache.put(delKey(currentOwnerId(), dialogId, mid), deletedDateSec);
    }

    /** Records local user-initiated deletions so echoed server updates do not resurrect them as anti-delete. */
    public void markUserDeletedMessages(long dialogId, List<Integer> mids) {
        if (mids == null || mids.isEmpty()) {
            return;
        }
        long owner = currentOwnerId();
        long expiresAt = SystemClock.elapsedRealtime() + 180_000L;
        for (int i = 0; i < mids.size(); i++) {
            Integer mid = mids.get(i);
            if (mid == null || mid == 0) {
                continue;
            }
            userDeletedMsgs.put(delKey(owner, dialogId, mid), expiresAt);
            if (dialogId != 0L) {
                userDeletedMsgs.put(delKey(owner, 0L, mid), expiresAt);
                deletedCache.remove(delKey(owner, dialogId, mid));
            }
        }
        MessagesStorage.getInstance(currentAccount).deleteWickedgramRecordsForMessages(dialogId, mids);
    }

    public boolean isUserInitiatedDelete(long dialogId, int mid) {
        if (mid == 0) {
            return false;
        }
        long owner = currentOwnerId();
        long now = SystemClock.elapsedRealtime();
        Long exp = userDeletedMsgs.get(delKey(owner, dialogId, mid));
        if (exp != null && exp >= now) {
            return true;
        }
        Long expAny = userDeletedMsgs.get(delKey(owner, 0L, mid));
        return expAny != null && expAny >= now;
    }

    public boolean shouldInterceptMessage(TLRPC.Message message) {
        if (message == null) {
            return false;
        }
        long did = message.dialog_id != 0L ? message.dialog_id : MessageObject.getDialogId(message);
        VaultPreferences prefs = VaultPreferences.getInstance(currentAccount);
        return prefs.isChatAntiDelete(did) || prefs.canVaultDownload(did, message);
    }

    public void isolateMediaForMessage(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return;
        }
        TLRPC.Message message = messageObject.messageOwner;
        if (message.media == null || message.media instanceof TLRPC.TL_messageMediaEmpty) {
            return;
        }
        long dialogId = messageObject.getDialogId();
        VaultPreferences prefs = VaultPreferences.getInstance(currentAccount);
        if (!prefs.isChatAntiDelete(dialogId) && !prefs.canVaultDownload(dialogId, message)) {
            return;
        }
        start();
        long owner = currentOwnerId();
        vaultQueue.postRunnable(() -> {
            File localFile = resolveLocalMessageFile(message);
            String fileName = localFile != null ? localFile.getName() : getAttachFileName(message);
            if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                storeFileInVaultSync(owner, message.id, dialogId, fileName, localFile, 0);
                return;
            }
            if ((message.ttl > 0 || DialogObject.isEncryptedDialog(dialogId)) && archiveSecretMediaSync(message)) {
                return;
            }
            if (!prefs.canVaultDownload(dialogId, message)) {
                return;
            }
            scheduleMediaDownload(owner, messageObject, dialogId, 0);
        });
    }

    /**
     * Silently captures view-once / TTL / encrypted secret media into Vault asynchronously,
     * decrypting .enc payloads when needed before local cleanup can remove them.
     */
    public void archiveSecretMedia(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return;
        }
        TLRPC.Message msg = messageObject.messageOwner;
        long dialogId = messageObject.getDialogId();
        if (!VaultPreferences.getInstance(currentAccount).shouldArchiveSecretMedia(dialogId)) {
            return;
        }
        start();
        archiveSecretMediaWithRetry(msg, 0);
    }

    /** View-once media is usually still downloading when the viewer opens, so keep trying until the file lands. */
    private static final long[] SECRET_ARCHIVE_RETRY_MS = {0L, 1000L, 2500L, 5000L, 10000L, 20000L, 40000L};

    private void archiveSecretMediaWithRetry(TLRPC.Message msg, int attempt) {
        vaultQueue.postRunnable(() -> {
            if (archiveSecretMediaSync(msg) || attempt + 1 >= SECRET_ARCHIVE_RETRY_MS.length) {
                return;
            }
            archiveSecretMediaWithRetry(msg, attempt + 1);
        }, SECRET_ARCHIVE_RETRY_MS[attempt]);
    }

    /** Synchronously copies or decrypts TTL / secret media into Vault before local wipe deletes it. */
    public boolean archiveSecretMediaSync(TLRPC.Message message) {
        if (message == null || message.media == null || message.media instanceof TLRPC.TL_messageMediaEmpty) {
            return false;
        }
        long dialogId = message.dialog_id != 0L ? message.dialog_id : MessageObject.getDialogId(message);
        if (dialogId == 0L) {
            return false;
        }
        start();
        long owner = currentOwnerId();
        String existingKey = owner + "_" + dialogId + "_" + message.id;
        if (checkExisting(vaultCache.get(existingKey)) != null) {
            return true;
        }
        MessageObject obj = new MessageObject(currentAccount, message, false, false);
        try (SecretMediaExport export = SecretMediaExport.open(currentAccount, obj)) {
            File source = export != null ? export.getFile() : null;
            if (source == null || !source.isFile() || source.length() <= 0L) {
                return false;
            }
            String attachName = getAttachFileName(message);
            String targetName;
            if (!TextUtils.isEmpty(attachName)) {
                targetName = attachName;
            } else {
                String srcName = source.getName();
                int dot = srcName.lastIndexOf('.');
                String ext = (dot >= 0 && dot < srcName.length() - 1) ? srcName.substring(dot) : ".dat";
                targetName = "ttl_" + dialogId + "_" + message.id + ext;
            }
            File dest = new File(getVaultDirForOwner(owner), targetName);
            boolean stored = source.equals(resolveLocalMessageFile(message))
                    ? linkOrCopyFile(source, dest)
                    : copyFileStrict(source, dest);
            if (!stored) {
                return false;
            }
            String path = dest.getAbsolutePath();
            String cachePrefix = owner + "_";
            vaultCache.put(cachePrefix + targetName, path);
            vaultCache.put(existingKey, path);
            cachedTotalBytes = computeDirSizeSync(getVaultDirForOwner(owner));
            MessagesStorage.getInstance(currentAccount).putWickedgramVaultFile(message.id, dialogId, targetName, path);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean copyFileStrict(File source, File dest) {
        if (source == null || !source.exists() || source.length() == 0L || dest == null) {
            return false;
        }
        File parent = dest.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (FileInputStream in = new FileInputStream(source);
             FileOutputStream out = new FileOutputStream(dest);
             FileChannel inChannel = in.getChannel();
             FileChannel outChannel = out.getChannel()) {
            long pos = 0L;
            long size = inChannel.size();
            while (pos < size) {
                pos += inChannel.transferTo(pos, size - pos, outChannel);
            }
            return dest.exists() && dest.length() > 0L;
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }

    public void isolateMediaForMessage(TLRPC.Message message, String filePath) {
        if (message == null || TextUtils.isEmpty(filePath)) {
            return;
        }
        long dialogId = message.dialog_id != 0L ? message.dialog_id : MessageObject.getDialogId(message);
        VaultPreferences prefs = VaultPreferences.getInstance(currentAccount);
        if (!prefs.isChatAntiDelete(dialogId) && !prefs.canVaultDownload(dialogId, message)) {
            return;
        }
        File file = new File(filePath);
        if (!file.exists() || file.length() == 0L) {
            return;
        }
        start();
        long owner = currentOwnerId();
        vaultQueue.postRunnable(() -> storeFileInVaultSync(owner, message.id, dialogId, file.getName(), file, 0));
    }

    public void isolateMediaForEdit(TLRPC.Message oldMessage, int editDate) {
        if (oldMessage == null || oldMessage.media == null || oldMessage.media instanceof TLRPC.TL_messageMediaEmpty) {
            return;
        }
        if (!ExteraConfig.getSaveEditHistory()) {
            return;
        }
        long dialogId = oldMessage.dialog_id != 0L ? oldMessage.dialog_id : MessageObject.getDialogId(oldMessage);
        if (dialogId == 0L) {
            return;
        }
        start();
        long owner = currentOwnerId();
        vaultQueue.postRunnable(() -> {
            File localFile = resolveLocalMessageFile(oldMessage);
            if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                String vaultName = "edit_" + oldMessage.id + "_" + editDate + "_" + localFile.getName();
                storeFileInVaultSync(owner, oldMessage.id, dialogId, vaultName, localFile, editDate);
            } else {
                MessageObject oldObj = new MessageObject(currentAccount, oldMessage, false, false);
                scheduleMediaDownload(owner, oldObj, dialogId, editDate);
            }
        });
    }

    private void scheduleMediaDownload(long ownerId, MessageObject obj, long dialogId, int editDate) {
        if (obj == null || obj.messageOwner == null) {
            return;
        }
        TLRPC.Message message = obj.messageOwner;
        int maxMb = VaultPreferences.getInstance(currentAccount).getChatOverride(dialogId).maxSizeMb;
        if (maxMb == 0) {
            maxMb = ExteraConfig.getVaultAutoDownloadMaxSizeMb();
        }
        long maxBytes = maxMb > 0 ? (long) maxMb * 1024L * 1024L : Long.MAX_VALUE;
        long size = obj.getSize();
        if (size > 0 && size > maxBytes) {
            return;
        }
        if (message.media instanceof TLRPC.TL_messageMediaDocument && message.media.document != null) {
            TLRPC.Document doc = message.media.document;
            String attachName = FileLoader.getAttachFileName(doc);
            if (!TextUtils.isEmpty(attachName)) {
                acquireTempWakeLock();
                pendingDownloads.put(attachName, new PendingVaultMedia(ownerId, message.id, dialogId, attachName, editDate));
                AndroidUtilities.runOnUIThread(() -> FileLoader.getInstance(currentAccount).loadFile(doc, obj, 1, 0));
            }
        } else if (message.media instanceof TLRPC.TL_messageMediaPhoto && message.media.photo != null) {
            TLRPC.Photo photo = message.media.photo;
            TLRPC.PhotoSize full = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, AndroidUtilities.getPhotoSize(true));
            if (full != null) {
                String attachName = FileLoader.getAttachFileName(full);
                if (!TextUtils.isEmpty(attachName)) {
                    acquireTempWakeLock();
                    pendingDownloads.put(attachName, new PendingVaultMedia(ownerId, message.id, dialogId, attachName, editDate));
                    AndroidUtilities.runOnUIThread(() ->
                            FileLoader.getInstance(currentAccount).loadFile(ImageLocation.getForObject(full, photo), obj, null, 1, 1));
                }
            }
        }
    }

    private void storeFileInVaultSync(long ownerId, int mid, long dialogId, String targetFileName, File sourceFile, int editDate) {
        if (sourceFile == null || !sourceFile.exists() || sourceFile.length() == 0L || TextUtils.isEmpty(targetFileName)) {
            return;
        }
        File dest = new File(getVaultDirForOwner(ownerId), targetFileName);
        if (linkOrCopyFile(sourceFile, dest)) {
            String path = dest.getAbsolutePath();
            String cachePrefix = ownerId + "_";
            vaultCache.put(cachePrefix + targetFileName, path);
            if (editDate != 0) {
                vaultCache.put(cachePrefix + dialogId + "_" + mid + "_edit_" + editDate, path);
            } else {
                vaultCache.put(cachePrefix + dialogId + "_" + mid, path);
            }
            cachedTotalBytes = computeDirSizeSync(getVaultDirForOwner(ownerId));
            MessagesStorage.getInstance(currentAccount).putWickedgramVaultFile(mid, dialogId, targetFileName, path);
        }
    }

    private File resolveLocalMessageFile(TLRPC.Message message) {
        if (!TextUtils.isEmpty(message.attachPath)) {
            File f = new File(message.attachPath);
            if (f.exists() && f.length() > 0L) {
                return f;
            }
        }
        File f = FileLoader.getInstance(currentAccount).getPathToMessage(message, true);
        if (f != null && f.exists() && f.length() > 0L) {
            return f;
        }
        f = FileLoader.getInstance(currentAccount).getPathToMessage(message, false);
        if (f != null && f.exists() && f.length() > 0L) {
            return f;
        }
        return null;
    }

    public static String getAttachFileName(TLRPC.Message message) {
        if (message == null || message.media == null) {
            return null;
        }
        if (message.media instanceof TLRPC.TL_messageMediaDocument && message.media.document != null) {
            return FileLoader.getAttachFileName(message.media.document);
        }
        if (message.media instanceof TLRPC.TL_messageMediaPhoto && message.media.photo != null) {
            TLRPC.PhotoSize sizeFull = FileLoader.getClosestPhotoSizeWithSize(message.media.photo.sizes, AndroidUtilities.getPhotoSize(true));
            if (sizeFull != null) {
                return FileLoader.getAttachFileName(sizeFull);
            }
        }
        return null;
    }

    public File getVaultFile(TLRPC.Message message) {
        if (message == null || message.media == null) {
            return null;
        }
        start();
        long owner = currentOwnerId();
        String prefix = owner + "_";
        String attachName = getAttachFileName(message);
        if (!TextUtils.isEmpty(attachName)) {
            File byName = checkExisting(vaultCache.get(prefix + attachName));
            if (byName != null) {
                return byName;
            }
            File direct = new File(getVaultDirForOwner(owner), attachName);
            if (direct.exists() && direct.length() > 0L) {
                vaultCache.put(prefix + attachName, direct.getAbsolutePath());
                return direct;
            }
        }
        long did = message.dialog_id != 0L ? message.dialog_id : MessageObject.getDialogId(message);
        File byMsg = checkExisting(vaultCache.get(prefix + did + "_" + message.id));
        if (byMsg != null && (attachName == null || byMsg.getName().equals(attachName))) {
            return byMsg;
        }
        return null;
    }

    public File getVaultFileByName(String fileName) {
        if (TextUtils.isEmpty(fileName)) {
            return null;
        }
        start();
        long owner = currentOwnerId();
        File cached = checkExisting(vaultCache.get(owner + "_" + fileName));
        if (cached != null) {
            return cached;
        }
        File direct = new File(getVaultDirForOwner(owner), fileName);
        if (direct.exists() && direct.length() > 0L) {
            vaultCache.put(owner + "_" + fileName, direct.getAbsolutePath());
            return direct;
        }
        return null;
    }

    public File getVaultFileForEdit(long mid, long dialogId, int editDate) {
        start();
        long owner = currentOwnerId();
        File cached = checkExisting(vaultCache.get(owner + "_" + dialogId + "_" + mid + "_edit_" + editDate));
        if (cached != null) {
            return cached;
        }
        File dir = getVaultDirForOwner(owner);
        String prefix = "edit_" + mid + "_" + editDate + "_";
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isFile() && f.getName().startsWith(prefix)) {
                    vaultCache.put(owner + "_" + dialogId + "_" + mid + "_edit_" + editDate, f.getAbsolutePath());
                    return f;
                }
            }
        }
        return null;
    }

    public void onMediaReplaced(long dialogId, int messageId) {
        long owner = currentOwnerId();
        vaultCache.remove(owner + "_" + dialogId + "_" + messageId);
    }

    public void deleteMessagePermanently(MessageObject messageObject) {
        if (messageObject == null) {
            return;
        }
        final int mid = messageObject.getId();
        final long did = messageObject.getDialogId();
        final long owner = currentOwnerId();
        deletedCache.remove(delKey(owner, did, mid));
        vaultQueue.postRunnable(() -> {
            String prefix = owner + "_";
            String path = vaultCache.remove(prefix + did + "_" + mid);
            if (!TextUtils.isEmpty(path)) {
                safeDelete(new File(path));
            }
            for (String key : new ArrayList<>(vaultCache.keySet())) {
                if (key.startsWith(prefix + did + "_" + mid + "_edit_")) {
                    String editPath = vaultCache.remove(key);
                    if (!TextUtils.isEmpty(editPath)) {
                        safeDelete(new File(editPath));
                    }
                }
            }
            if (messageObject.getDocument() != null) {
                String fn = FileLoader.getAttachFileName(messageObject.getDocument());
                if (!TextUtils.isEmpty(fn)) {
                    vaultCache.remove(prefix + fn);
                    safeDelete(new File(getVaultDirForOwner(owner), fn));
                }
            }
            if (messageObject.photoThumbs != null) {
                for (TLRPC.PhotoSize ps : messageObject.photoThumbs) {
                    String fn = FileLoader.getAttachFileName(ps);
                    if (!TextUtils.isEmpty(fn)) {
                        vaultCache.remove(prefix + fn);
                        safeDelete(new File(getVaultDirForOwner(owner), fn));
                    }
                }
            }
            cachedTotalBytes = computeDirSizeSync(getVaultDirForOwner(owner));
            MessagesStorage.getInstance(currentAccount).deleteWickedgramMessagePermanently(mid, did);
        });
        ArrayList<Integer> singleId = new ArrayList<>(1);
        singleId.add(mid);
        long channelId = did < 0 ? -did : 0L;
        AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getInstance(currentAccount).postNotificationName(
                        NotificationCenter.messagesDeleted, singleId, channelId, false));
    }

    public void clearChatVault(long dialogId, Runnable onComplete) {
        long owner = currentOwnerId();
        MessagesStorage.getInstance(currentAccount).getWickedgramVaultRecords(dialogId, records -> {
            vaultQueue.postRunnable(() -> {
                String prefix = owner + "_";
                if (records != null) {
                    for (VaultFileRecord rec : records) {
                        vaultCache.remove(prefix + rec.fileName);
                        vaultCache.remove(prefix + dialogId + "_" + rec.mid);
                        if (!TextUtils.isEmpty(rec.vaultPath)) {
                            safeDelete(new File(rec.vaultPath));
                        }
                    }
                }
                cachedTotalBytes = computeDirSizeSync(getVaultDirForOwner(owner));
                MessagesStorage.getInstance(currentAccount).clearWickedgramChatVault(dialogId, () -> {
                    if (onComplete != null) {
                        onComplete.run();
                    }
                });
            });
        });
    }

    public void clearVault(long olderThanMs, Runnable onComplete) {
        long owner = currentOwnerId();
        vaultQueue.postRunnable(() -> {
            File dir = getVaultDirForOwner(owner);
            File[] files = dir.listFiles();
            long now = System.currentTimeMillis();
            if (files != null) {
                for (File f : files) {
                    if (f != null && f.isFile()) {
                        if (olderThanMs <= 0L || (now - f.lastModified() > olderThanMs)) {
                            vaultCache.remove(owner + "_" + f.getName());
                            f.delete();
                        }
                    }
                }
            }
            if (olderThanMs <= 0L) {
                vaultCache.clear();
                cachedTotalBytes = 0L;
                MessagesStorage.getInstance(currentAccount).clearAllWickedgramVault(onComplete);
            } else {
                cachedTotalBytes = computeDirSizeSync(dir);
                pruneOrphanDatabaseEntries(ignored -> {
                    if (onComplete != null) {
                        onComplete.run();
                    }
                });
            }
        });
    }

    public void pruneOrphanDatabaseEntries(Utilities.Callback<Integer> onComplete) {
        long owner = currentOwnerId();
        MessagesStorage.getInstance(currentAccount).pruneWickedgramVaultOrphans(getVaultDirForOwner(owner), count -> {
            vaultQueue.postRunnable(() -> {
                cachedTotalBytes = computeDirSizeSync(getVaultDirForOwner(owner));
                int result = count != null ? count : 0;
                if (onComplete != null) {
                    AndroidUtilities.runOnUIThread(() -> onComplete.run(result));
                }
            });
        });
    }

    public void getVaultRecords(long dialogId, Utilities.Callback<ArrayList<VaultFileRecord>> callback) {
        MessagesStorage.getInstance(currentAccount).getWickedgramVaultRecords(dialogId, callback);
    }

    public void getVaultStatsAsync(Utilities.Callback<VaultStats> callback) {
        long owner = currentOwnerId();
        vaultQueue.postRunnable(() -> {
            File dir = getVaultDirForOwner(owner);
            File[] files = dir.listFiles();
            int count = 0;
            long total = 0L;
            if (files != null) {
                for (File f : files) {
                    if (f != null && f.isFile() && f.length() > 0L) {
                        count++;
                        total += f.length();
                    }
                }
            }
            cachedTotalBytes = total;
            VaultStats stats = new VaultStats(count, total);
            if (callback != null) {
                AndroidUtilities.runOnUIThread(() -> callback.run(stats));
            }
        });
    }

    public long getCachedTotalBytes() {
        return cachedTotalBytes;
    }

    public void exportVaultToZip(
            File destZip,
            List<File> files,
            Utilities.Callback<Float> progressCallback,
            Utilities.Callback<File> onComplete) {
        if (destZip == null || files == null || files.isEmpty()) {
            if (onComplete != null) {
                AndroidUtilities.runOnUIThread(() -> onComplete.run(null));
            }
            return;
        }
        vaultQueue.postRunnable(() -> {
            boolean success = false;
            Set<String> usedNames = new HashSet<>();
            try (FileOutputStream fos = new FileOutputStream(destZip);
                 ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(fos))) {
                byte[] buf = new byte[16384];
                int total = files.size();
                for (int i = 0; i < total; i++) {
                    File f = files.get(i);
                    if (f == null || !f.exists() || !f.isFile()) {
                        continue;
                    }
                    String entryName = f.getName();
                    if (!usedNames.add(entryName)) {
                        entryName = i + "_" + entryName;
                    }
                    zos.putNextEntry(new ZipEntry(entryName));
                    try (FileInputStream fis = new FileInputStream(f)) {
                        int read;
                        while ((read = fis.read(buf)) > 0) {
                            zos.write(buf, 0, read);
                        }
                    }
                    zos.closeEntry();
                    if (progressCallback != null) {
                        float progress = (float) (i + 1) / total;
                        AndroidUtilities.runOnUIThread(() -> progressCallback.run(progress));
                    }
                }
                zos.flush();
                success = true;
            } catch (Throwable t) {
                FileLog.e(t);
                destZip.delete();
            }
            final File res = success ? destZip : null;
            if (onComplete != null) {
                AndroidUtilities.runOnUIThread(() -> onComplete.run(res));
            }
        });
    }

    public static boolean linkOrCopyFile(File source, File dest) {
        if (source == null || !source.exists() || source.length() == 0L || dest == null) {
            return false;
        }
        if (dest.exists() && dest.length() == source.length()) {
            return true;
        }
        File parent = dest.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try {
                if (dest.exists()) {
                    dest.delete();
                }
                Os.link(source.getAbsolutePath(), dest.getAbsolutePath());
                return true;
            } catch (Throwable ignored) {
            }
        }
        try (FileInputStream in = new FileInputStream(source);
             FileOutputStream out = new FileOutputStream(dest);
             FileChannel inChannel = in.getChannel();
             FileChannel outChannel = out.getChannel()) {
            long pos = 0L;
            long size = inChannel.size();
            while (pos < size) {
                pos += inChannel.transferTo(pos, size - pos, outChannel);
            }
            return dest.exists() && dest.length() > 0L;
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }

    private static File checkExisting(String path) {
        if (TextUtils.isEmpty(path)) {
            return null;
        }
        File f = new File(path);
        return (f.exists() && f.length() > 0L) ? f : null;
    }

    private static long computeDirSizeSync(File dir) {
        if (dir == null || !dir.exists()) {
            return 0L;
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return 0L;
        }
        long sum = 0L;
        for (File f : files) {
            if (f != null && f.isFile()) {
                sum += f.length();
            }
        }
        return sum;
    }

    private static void safeDelete(File f) {
        if (f != null && f.exists()) {
            try {
                f.delete();
            } catch (Exception ignored) {
            }
        }
    }

    private void acquireTempWakeLock() {
        try {
            if (ApplicationLoader.applicationContext != null) {
                PowerManager pm = (PowerManager) ApplicationLoader.applicationContext.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Wickedgram:VaultMediaLock");
                    wl.acquire(35_000L);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.fileLoaded && args != null && args.length >= 2) {
            String fileName = args[0] instanceof String ? (String) args[0] : null;
            File file = args[1] instanceof File ? (File) args[1] : null;
            if (fileName == null || file == null || !file.exists() || file.length() == 0L) {
                return;
            }
            PendingVaultMedia pending = pendingDownloads.remove(fileName);
            if (pending != null) {
                String vaultName = pending.editDate != 0
                        ? ("edit_" + pending.messageId + "_" + pending.editDate + "_" + file.getName())
                        : file.getName();
                vaultQueue.postRunnable(() ->
                        storeFileInVaultSync(pending.ownerId, pending.messageId, pending.dialogId, vaultName, file, pending.editDate));
            }
        }
    }
}
