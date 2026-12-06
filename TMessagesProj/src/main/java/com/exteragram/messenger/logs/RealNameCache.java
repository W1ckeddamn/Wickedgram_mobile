package com.exteragram.messenger.logs;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.util.LinkedHashMap;

/** Caches real Telegram display names separately from local contact renames, per account owner. */
public final class RealNameCache {

    private static final String PREF_PREFIX = "wg_real_names_";
    private static final String KEY_MAP = "real_names_json";

    private static final RealNameCache[] instances = new RealNameCache[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            locks[i] = new Object();
        }
    }

    public static RealNameCache getInstance(int account) {
        int safe = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        RealNameCache local = instances[safe];
        if (local == null) {
            synchronized (locks[safe]) {
                local = instances[safe];
                if (local == null) {
                    instances[safe] = local = new RealNameCache(safe);
                }
            }
        }
        return local;
    }

    private final int currentAccount;
    private final Object lock = new Object();
    private long loadedOwnerId = Long.MIN_VALUE;
    private LinkedHashMap<Long, String> map = new LinkedHashMap<>(64, 0.75f, true);

    private RealNameCache(int account) {
        this.currentAccount = account;
    }

    private long currentOwnerId() {
        UserConfig uc = UserConfig.getInstance(currentAccount);
        long id = uc != null ? uc.getClientUserId() : 0L;
        return id != 0L ? id : (long) currentAccount;
    }

    private SharedPreferences prefs(long ownerId) {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREF_PREFIX + ownerId, Context.MODE_PRIVATE);
    }

    private void ensureLoaded() {
        long owner = currentOwnerId();
        synchronized (lock) {
            if (loadedOwnerId == owner) {
                return;
            }
            String raw = prefs(owner).getString(KEY_MAP, "");
            map = LogsCodec.parseRealNameMap(raw, LogsCodec.DEFAULT_MAX_REAL_NAMES);
            loadedOwnerId = owner;
        }
    }

    public void putIfStranger(TLRPC.User user) {
        if (!ExteraConfig.getShowRealName()) {
            return;
        }
        if (user == null || user.id <= 0L || user.self || user.contact || user.min || user.bot) {
            return;
        }
        put(user.id, user.first_name, user.last_name);
    }

    public void put(long userId, String firstName, String lastName) {
        if (!ExteraConfig.getShowRealName() || userId <= 0L) {
            return;
        }
        String full = LogsCodec.formatFullName(firstName, lastName);
        if (TextUtils.isEmpty(full)) {
            return;
        }
        ensureLoaded();
        long owner = currentOwnerId();
        synchronized (lock) {
            String prev = map.get(userId);
            if (full.equals(prev)) {
                return;
            }
            map.put(userId, full);
            LogsCodec.trimLruToMax(map, LogsCodec.DEFAULT_MAX_REAL_NAMES);
            prefs(owner).edit().putString(KEY_MAP, LogsCodec.serializeRealNameMap(map)).apply();
        }
    }

    public String getRealName(long userId) {
        if (!ExteraConfig.getShowRealName() || userId <= 0L) {
            return null;
        }
        ensureLoaded();
        synchronized (lock) {
            return map.get(userId);
        }
    }

    public int size() {
        ensureLoaded();
        synchronized (lock) {
            return map.size();
        }
    }

    public void clear() {
        ensureLoaded();
        long owner = currentOwnerId();
        synchronized (lock) {
            map.clear();
            prefs(owner).edit().remove(KEY_MAP).apply();
        }
    }
}
