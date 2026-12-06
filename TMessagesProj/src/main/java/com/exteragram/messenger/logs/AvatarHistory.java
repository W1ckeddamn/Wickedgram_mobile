package com.exteragram.messenger.logs;

import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;

import com.exteragram.messenger.ExteraConfig;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/** Archives user and chat profile avatars per account owner without blocking UI on disk I/O. */
public final class AvatarHistory implements NotificationCenter.NotificationCenterDelegate {

    public static final int MAX_ENTRIES_PER_DIALOG = 40;

    public static final class AvatarEntry {
        public final long dialogId;
        public final long photoId;
        public final long timestamp;
        public final String localPath;

        public AvatarEntry(long dialogId, long photoId, long timestamp, String localPath) {
            this.dialogId = dialogId;
            this.photoId = photoId;
            this.timestamp = timestamp;
            this.localPath = localPath != null ? localPath : "";
        }

        public JSONObject toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("dialogId", dialogId);
                obj.put("photoId", photoId);
                obj.put("timestamp", timestamp);
                obj.put("localPath", localPath);
            } catch (Exception ignored) {
            }
            return obj;
        }

        public static AvatarEntry fromJson(JSONObject obj) {
            if (obj == null) {
                return null;
            }
            long did = obj.optLong("dialogId", 0L);
            long pid = obj.optLong("photoId", 0L);
            long ts = obj.optLong("timestamp", 0L);
            String path = obj.optString("localPath", "");
            if (did == 0L || TextUtils.isEmpty(path)) {
                return null;
            }
            return new AvatarEntry(did, pid, ts, path);
        }
    }

    private static final class PendingAvatar {
        final long ownerId;
        final long dialogId;
        final long photoId;

        PendingAvatar(long ownerId, long dialogId, long photoId) {
            this.ownerId = ownerId;
            this.dialogId = dialogId;
            this.photoId = photoId;
        }
    }

    private static final AvatarHistory[] instances = new AvatarHistory[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            locks[i] = new Object();
        }
    }

    public static AvatarHistory getInstance(int account) {
        int safe = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        AvatarHistory local = instances[safe];
        if (local == null) {
            synchronized (locks[safe]) {
                local = instances[safe];
                if (local == null) {
                    instances[safe] = local = new AvatarHistory(safe);
                }
            }
        }
        return local;
    }

    private final int currentAccount;
    private final DispatchQueue queue;
    private final ConcurrentHashMap<String, Integer> countCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Boolean> countLoading = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, PendingAvatar> pendingDownloads = new ConcurrentHashMap<>();
    private volatile boolean started = false;

    private AvatarHistory(int account) {
        this.currentAccount = account;
        this.queue = new DispatchQueue("wgAvatarHistory_" + account);
    }

    public void start() {
        if (started) {
            return;
        }
        started = true;
        AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.fileLoaded));
    }

    private long currentOwnerId() {
        UserConfig uc = UserConfig.getInstance(currentAccount);
        long id = uc != null ? uc.getClientUserId() : 0L;
        return id != 0L ? id : (long) currentAccount;
    }

    private static String cacheKey(long ownerId, long dialogId) {
        return ownerId + "_" + dialogId;
    }

    private static File getOwnerDir(long ownerId) {
        File base = new File(ApplicationLoader.getFilesDirFixed(), "wg_avatar_history/" + ownerId);
        if (!base.exists()) {
            base.mkdirs();
        }
        return base;
    }

    private static File getIndexFile(long ownerId, long dialogId) {
        return new File(getOwnerDir(ownerId), "history_" + dialogId + ".json");
    }

    /** Non-blocking UI lookup; asynchronously warms count cache on miss. */
    public int getAvatarHistoryCountCached(long dialogId) {
        if (dialogId == 0L) {
            return 0;
        }
        long owner = currentOwnerId();
        String key = cacheKey(owner, dialogId);
        Integer count = countCache.get(key);
        if (count != null) {
            return count;
        }
        if (countLoading.putIfAbsent(key, Boolean.TRUE) == null) {
            queue.postRunnable(() -> {
                try {
                    ArrayList<AvatarEntry> list = readHistorySync(owner, dialogId);
                    countCache.put(key, list.size());
                } finally {
                    countLoading.remove(key);
                }
            });
        }
        return 0;
    }

    public void getAvatarHistory(long dialogId, Utilities.Callback<ArrayList<AvatarEntry>> callback) {
        if (dialogId == 0L) {
            if (callback != null) {
                callback.run(new ArrayList<>());
            }
            return;
        }
        long owner = currentOwnerId();
        queue.postRunnable(() -> {
            ArrayList<AvatarEntry> list = readHistorySync(owner, dialogId);
            countCache.put(cacheKey(owner, dialogId), list.size());
            if (callback != null) {
                AndroidUtilities.runOnUIThread(() -> callback.run(list));
            }
        });
    }

    public void checkAndRecordAvatar(TLRPC.User user) {
        if (!ExteraConfig.getAvatarHistoryEnabled() || user == null || user.photo == null || user.min) {
            return;
        }
        long photoId = resolvePhotoId(user.photo.photo_id, user.photo.photo_big);
        if (photoId == 0L) {
            return;
        }
        recordAvatarAsync(user.id, photoId, user.photo.photo_big, user);
    }

    public void checkAndRecordAvatar(TLRPC.Chat chat) {
        if (!ExteraConfig.getAvatarHistoryEnabled() || chat == null || chat.photo == null) {
            return;
        }
        long photoId = resolvePhotoId(chat.photo.photo_id, chat.photo.photo_big);
        if (photoId == 0L) {
            return;
        }
        recordAvatarAsync(-chat.id, photoId, chat.photo.photo_big, chat);
    }

    private static long resolvePhotoId(long photoId, TLRPC.FileLocation loc) {
        if (photoId != 0L) {
            return photoId;
        }
        if (loc != null) {
            return loc.volume_id * 31L + loc.local_id;
        }
        return 0L;
    }

    private void recordAvatarAsync(long dialogId, long photoId, TLRPC.FileLocation location, Object parentObject) {
        if (location == null || dialogId == 0L || photoId == 0L) {
            return;
        }
        start();
        long owner = currentOwnerId();
        queue.postRunnable(() -> {
            ArrayList<AvatarEntry> history = readHistorySync(owner, dialogId);
            for (AvatarEntry e : history) {
                if (e.photoId == photoId) {
                    countCache.put(cacheKey(owner, dialogId), history.size());
                    return;
                }
            }
            File srcFile = FileLoader.getInstance(currentAccount).getPathToAttach(location, true);
            if (srcFile != null && srcFile.exists()) {
                saveAvatarFileSync(owner, dialogId, photoId, srcFile);
                return;
            }
            ImageLocation imageLocation = null;
            if (parentObject instanceof TLRPC.User) {
                imageLocation = ImageLocation.getForUserOrChat(currentAccount, (TLRPC.User) parentObject, ImageLocation.TYPE_BIG);
            } else if (parentObject instanceof TLRPC.Chat) {
                imageLocation = ImageLocation.getForUserOrChat(currentAccount, (TLRPC.Chat) parentObject, ImageLocation.TYPE_BIG);
            }
            if (imageLocation == null) {
                imageLocation = ImageLocation.getForLocal(location);
            }
            if (imageLocation != null) {
                String attachName = FileLoader.getAttachFileName(location);
                if (!TextUtils.isEmpty(attachName)) {
                    pendingDownloads.put(attachName, new PendingAvatar(owner, dialogId, photoId));
                    final ImageLocation finalLoc = imageLocation;
                    AndroidUtilities.runOnUIThread(() ->
                            FileLoader.getInstance(currentAccount).loadFile(finalLoc, parentObject, null, FileLoader.PRIORITY_LOW, 1));
                }
            }
        });
    }

    public void deleteEntry(long dialogId, long photoId, Runnable onDone) {
        long owner = currentOwnerId();
        queue.postRunnable(() -> {
            ArrayList<AvatarEntry> list = readHistorySync(owner, dialogId);
            ArrayList<AvatarEntry> kept = new ArrayList<>(list.size());
            for (AvatarEntry e : list) {
                if (e.photoId == photoId) {
                    safeDelete(e.localPath);
                } else {
                    kept.add(e);
                }
            }
            writeHistorySync(owner, dialogId, kept);
            countCache.put(cacheKey(owner, dialogId), kept.size());
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
        });
    }

    public void clearDialogHistory(long dialogId, Runnable onDone) {
        long owner = currentOwnerId();
        queue.postRunnable(() -> {
            ArrayList<AvatarEntry> list = readHistorySync(owner, dialogId);
            for (AvatarEntry e : list) {
                safeDelete(e.localPath);
            }
            File index = getIndexFile(owner, dialogId);
            if (index.exists()) {
                index.delete();
            }
            countCache.put(cacheKey(owner, dialogId), 0);
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
        });
    }

    public void clearAll(Runnable onDone) {
        long owner = currentOwnerId();
        queue.postRunnable(() -> {
            File dir = getOwnerDir(owner);
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    f.delete();
                }
            }
            for (String key : countCache.keySet()) {
                if (key.startsWith(owner + "_")) {
                    countCache.remove(key);
                }
            }
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
        });
    }

    public static void saveToGallery(Context context, File file, Utilities.Callback<Boolean> callback) {
        if (context == null || file == null || !file.exists()) {
            if (callback != null) {
                callback.run(false);
            }
            return;
        }
        String lower = file.getName().toLowerCase(Locale.ROOT);
        String mime = "image/jpeg";
        if (lower.endsWith(".png")) {
            mime = "image/png";
        } else if (lower.endsWith(".webp")) {
            mime = "image/webp";
        }
        MediaController.saveFile(file.getAbsolutePath(), context, 0, file.getName(), mime, (Uri uri) -> {
            if (callback != null) {
                callback.run(uri != null);
            }
        });
    }

    private ArrayList<AvatarEntry> readHistorySync(long ownerId, long dialogId) {
        ArrayList<AvatarEntry> result = new ArrayList<>();
        File indexFile = getIndexFile(ownerId, dialogId);
        if (!indexFile.exists()) {
            return result;
        }
        try (FileInputStream fis = new FileInputStream(indexFile)) {
            byte[] bytes = new byte[(int) Math.min(indexFile.length(), 1024 * 1024)];
            int read = fis.read(bytes);
            if (read <= 0) {
                return result;
            }
            JSONArray array = new JSONArray(new String(bytes, 0, read, StandardCharsets.UTF_8));
            for (int i = 0; i < array.length(); i++) {
                AvatarEntry entry = AvatarEntry.fromJson(array.optJSONObject(i));
                if (entry != null && new File(entry.localPath).exists()) {
                    result.add(entry);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        Collections.sort(result, (a, b) -> Long.compare(b.timestamp, a.timestamp));
        return result;
    }

    private void writeHistorySync(long ownerId, long dialogId, ArrayList<AvatarEntry> list) {
        try {
            JSONArray array = new JSONArray();
            for (AvatarEntry entry : list) {
                array.put(entry.toJson());
            }
            try (FileOutputStream fos = new FileOutputStream(getIndexFile(ownerId, dialogId))) {
                fos.write(array.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private void saveAvatarFileSync(long ownerId, long dialogId, long photoId, File srcFile) {
        try {
            File destFile = new File(getOwnerDir(ownerId), "avatar_" + dialogId + "_" + photoId + ".jpg");
            if (!destFile.exists()) {
                copyFile(srcFile, destFile);
            }
            ArrayList<AvatarEntry> history = readHistorySync(ownerId, dialogId);
            for (AvatarEntry entry : history) {
                if (entry.photoId == photoId) {
                    countCache.put(cacheKey(ownerId, dialogId), history.size());
                    return;
                }
            }
            history.add(0, new AvatarEntry(dialogId, photoId, System.currentTimeMillis(), destFile.getAbsolutePath()));
            while (history.size() > MAX_ENTRIES_PER_DIALOG) {
                AvatarEntry removed = history.remove(history.size() - 1);
                safeDelete(removed.localPath);
            }
            writeHistorySync(ownerId, dialogId, history);
            countCache.put(cacheKey(ownerId, dialogId), history.size());
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void safeDelete(String path) {
        if (!TextUtils.isEmpty(path)) {
            try {
                new File(path).delete();
            } catch (Exception ignored) {
            }
        }
    }

    private static void copyFile(File src, File dst) throws Exception {
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) > 0) {
                out.write(buf, 0, len);
            }
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.fileLoaded && args != null && args.length >= 2) {
            String fileName = args[0] instanceof String ? (String) args[0] : null;
            File file = args[1] instanceof File ? (File) args[1] : null;
            if (fileName == null || file == null || !file.exists()) {
                return;
            }
            PendingAvatar pending = pendingDownloads.remove(fileName);
            if (pending != null) {
                queue.postRunnable(() -> saveAvatarFileSync(pending.ownerId, pending.dialogId, pending.photoId, file));
            }
        }
    }
}
