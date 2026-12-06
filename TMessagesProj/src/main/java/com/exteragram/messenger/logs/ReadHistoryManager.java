package com.exteragram.messenger.logs;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Pair;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Caches PM and group outbox read dates locally with owner isolation and zero UI-thread SQLite blocking. */
public final class ReadHistoryManager {

    private static final String PREF_GROUP_PREFIX = "wg_group_read_dates_";
    private static final int MAX_PM_RAM_ENTRIES = 2000;
    private static final int MAX_GROUP_RAM_ENTRIES = 400;

    private static final ReadHistoryManager[] instances = new ReadHistoryManager[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            locks[i] = new Object();
        }
    }

    public static ReadHistoryManager getInstance(int account) {
        int safe = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        ReadHistoryManager local = instances[safe];
        if (local == null) {
            synchronized (locks[safe]) {
                local = instances[safe];
                if (local == null) {
                    instances[safe] = local = new ReadHistoryManager(safe);
                }
            }
        }
        return local;
    }

    private final int currentAccount;
    private final Object lock = new Object();

    private final LinkedHashMap<String, Integer> pmReadCache = new LinkedHashMap<String, Integer>(128, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
            return size() > MAX_PM_RAM_ENTRIES;
        }
    };

    private final LinkedHashMap<String, ArrayList<LogsCodec.ReadParticipantRecord>> groupReadCache =
            new LinkedHashMap<String, ArrayList<LogsCodec.ReadParticipantRecord>>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, ArrayList<LogsCodec.ReadParticipantRecord>> eldest) {
                    return size() > MAX_GROUP_RAM_ENTRIES;
                }
            };

    private final ConcurrentHashMap<String, Boolean> pendingDbLookups = new ConcurrentHashMap<>();
    private long loadedOwnerId = Long.MIN_VALUE;
    private volatile boolean preloaded = false;

    private ReadHistoryManager(int account) {
        this.currentAccount = account;
    }

    public void start() {
        ensureLoaded();
        if (!preloaded) {
            preloaded = true;
            MessagesStorage.getInstance(currentAccount).preloadWickedgramReadDates(map -> {
                if (map == null || map.isEmpty()) {
                    return;
                }
                synchronized (lock) {
                    pmReadCache.putAll(map);
                }
            });
        }
    }

    private long currentOwnerId() {
        UserConfig uc = UserConfig.getInstance(currentAccount);
        long id = uc != null ? uc.getClientUserId() : 0L;
        return id != 0L ? id : (long) currentAccount;
    }

    private SharedPreferences groupPrefs(long ownerId) {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREF_GROUP_PREFIX + ownerId, Context.MODE_PRIVATE);
    }

    private void ensureLoaded() {
        long owner = currentOwnerId();
        synchronized (lock) {
            if (loadedOwnerId == owner) {
                return;
            }
            pmReadCache.clear();
            groupReadCache.clear();
            pendingDbLookups.clear();
            SharedPreferences sp = groupPrefs(owner);
            for (Map.Entry<String, ?> entry : sp.getAll().entrySet()) {
                if (entry.getValue() instanceof String) {
                    ArrayList<LogsCodec.ReadParticipantRecord> parsed = LogsCodec.parseGroupReadDates((String) entry.getValue());
                    if (!parsed.isEmpty()) {
                        groupReadCache.put(entry.getKey(), parsed);
                    }
                }
            }
            loadedOwnerId = owner;
            preloaded = false;
        }
    }

    private static String key(long dialogId, int messageId) {
        return dialogId + "_" + messageId;
    }

    public void onOutboxRead(long dialogId, int maxId, int readDate) {
        if (!ExteraConfig.getTrackReadDate() || dialogId == 0L || maxId <= 0 || readDate <= 0) {
            return;
        }
        ensureLoaded();
        putCachedReadDate(dialogId, maxId, readDate);
        MessagesStorage.getInstance(currentAccount).saveWickedgramReadDate(dialogId, maxId, readDate);
    }

    public void putCachedReadDate(long dialogId, int messageId, int readDate) {
        if (dialogId == 0L || messageId <= 0 || readDate <= 0) {
            return;
        }
        ensureLoaded();
        synchronized (lock) {
            String k = key(dialogId, messageId);
            Integer existing = pmReadCache.get(k);
            if (existing == null || existing <= 0) {
                pmReadCache.put(k, readDate);
            }
        }
    }

    public int getCachedMessageReadDate(long dialogId, int messageId) {
        if (dialogId == 0L || messageId <= 0) {
            return 0;
        }
        ensureLoaded();
        String k = key(dialogId, messageId);
        synchronized (lock) {
            Integer val = pmReadCache.get(k);
            if (val != null) {
                return val;
            }
        }
        if (pendingDbLookups.putIfAbsent(k, Boolean.TRUE) == null) {
            MessagesStorage.getInstance(currentAccount).getWickedgramReadDate(dialogId, messageId, date -> {
                pendingDbLookups.remove(k);
                int val = date != null ? date : 0;
                if (val > 0) {
                    synchronized (lock) {
                        pmReadCache.put(k, val);
                    }
                }
            });
        }
        return 0;
    }

    public void getMessageReadDateAsync(long dialogId, int messageId, Utilities.Callback<Integer> callback) {
        if (dialogId == 0L || messageId <= 0) {
            if (callback != null) {
                callback.run(0);
            }
            return;
        }
        ensureLoaded();
        String k = key(dialogId, messageId);
        synchronized (lock) {
            Integer val = pmReadCache.get(k);
            if (val != null && val > 0) {
                if (callback != null) {
                    callback.run(val);
                }
                return;
            }
        }
        MessagesStorage.getInstance(currentAccount).getWickedgramReadDate(dialogId, messageId, date -> {
            int val = date != null ? date : 0;
            if (val > 0) {
                synchronized (lock) {
                    pmReadCache.put(k, val);
                }
            }
            if (callback != null) {
                callback.run(val);
            }
        });
    }

    public void saveGroupReadDates(long dialogId, int messageId, List<Pair<Long, Integer>> peers) {
        if (!ExteraConfig.getTrackReadDate() || dialogId == 0L || messageId <= 0 || peers == null || peers.isEmpty()) {
            return;
        }
        ensureLoaded();
        ArrayList<LogsCodec.ReadParticipantRecord> records = new ArrayList<>(peers.size());
        for (Pair<Long, Integer> p : peers) {
            if (p != null && p.first != null && p.first != 0L) {
                records.add(new LogsCodec.ReadParticipantRecord(p.first, p.second != null ? p.second : 0));
            }
        }
        if (records.isEmpty()) {
            return;
        }
        String k = key(dialogId, messageId);
        String serialized = LogsCodec.serializeGroupReadDates(records);
        long owner = currentOwnerId();
        synchronized (lock) {
            groupReadCache.put(k, records);
            SharedPreferences sp = groupPrefs(owner);
            SharedPreferences.Editor editor = sp.edit().putString(k, serialized);
            Map<String, ?> all = sp.getAll();
            if (all.size() > MAX_GROUP_RAM_ENTRIES) {
                int removeCount = all.size() - MAX_GROUP_RAM_ENTRIES;
                for (String oldKey : all.keySet()) {
                    if (!k.equals(oldKey) && !groupReadCache.containsKey(oldKey)) {
                        editor.remove(oldKey);
                        if (--removeCount <= 0) {
                            break;
                        }
                    }
                }
            }
            editor.apply();
        }
    }

    public ArrayList<Pair<Long, Integer>> getGroupReadDates(long dialogId, int messageId) {
        ArrayList<Pair<Long, Integer>> out = new ArrayList<>();
        if (dialogId == 0L || messageId <= 0) {
            return out;
        }
        ensureLoaded();
        String k = key(dialogId, messageId);
        ArrayList<LogsCodec.ReadParticipantRecord> records;
        synchronized (lock) {
            records = groupReadCache.get(k);
        }
        if (records != null) {
            for (LogsCodec.ReadParticipantRecord r : records) {
                out.add(new Pair<>(r.userId, r.date));
            }
        }
        return out;
    }

    public int getGroupReadDatesCount() {
        ensureLoaded();
        synchronized (lock) {
            return groupReadCache.size();
        }
    }

    public void clearAll(Runnable onDone) {
        ensureLoaded();
        long owner = currentOwnerId();
        synchronized (lock) {
            pmReadCache.clear();
            groupReadCache.clear();
            pendingDbLookups.clear();
            groupPrefs(owner).edit().clear().apply();
        }
        MessagesStorage.getInstance(currentAccount).clearWickedgramReadDates(onDone);
    }
}
