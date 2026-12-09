package com.exteragram.messenger.vault;

import android.content.Context;
import android.content.SharedPreferences;

import com.exteragram.messenger.utils.StealthMode;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * View-once/TTL media that "burned" while the masked Telegram view was shown. The media is kept on disk
 * and in the database; the masked view draws it as expired, the unlocked view shows it again.
 */
public final class StealthBurnedMedia {

    private static final String PREFS = "wg_burned_media_";
    private static final String KEY = "ids";
    @SuppressWarnings("unchecked")
    private static final Set<String>[] cache = new Set[UserConfig.MAX_ACCOUNT_COUNT];

    private StealthBurnedMedia() {
    }

    static String key(long dialogId, int mid) {
        return dialogId + "_" + mid;
    }

    private static SharedPreferences prefs(int account) {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS + account, Context.MODE_PRIVATE);
    }

    private static synchronized Set<String> load(int account) {
        if (account < 0 || account >= cache.length) {
            return new HashSet<>();
        }
        if (cache[account] == null) {
            cache[account] = new HashSet<>(prefs(account).getStringSet(KEY, new HashSet<>()));
        }
        return cache[account];
    }

    public static synchronized void mark(int account, long dialogId, List<Integer> mids) {
        if (mids == null || mids.isEmpty()) {
            return;
        }
        Set<String> set = load(account);
        boolean changed = false;
        for (Integer mid : mids) {
            if (mid != null && set.add(key(dialogId, mid))) {
                changed = true;
            }
        }
        if (changed) {
            prefs(account).edit().putStringSet(KEY, new HashSet<>(set)).apply();
        }
    }

    public static synchronized boolean isBurned(int account, long dialogId, int mid) {
        return mid != 0 && load(account).contains(key(dialogId, mid));
    }

    /** Masked view: draw the kept media as the stock "expired" bubble. */
    public static boolean hidesAsExpired(int account, long dialogId, int mid) {
        return StealthMode.isMasked() && isBurned(account, dialogId, mid);
    }

    /** Unlocked view: never burn media that was kept while masked. */
    public static boolean keepsUnlocked(int account, long dialogId, int mid) {
        return !StealthMode.isMasked() && isBurned(account, dialogId, mid);
    }

    /** Drops the ids that must stay intact in the unlocked view. */
    public static ArrayList<Integer> withoutKept(int account, long dialogId, List<Integer> mids) {
        ArrayList<Integer> out = new ArrayList<>();
        for (Integer mid : mids) {
            if (mid != null && !keepsUnlocked(account, dialogId, mid)) {
                out.add(mid);
            }
        }
        return out;
    }

    public static synchronized void clear(int account) {
        if (account >= 0 && account < cache.length) {
            cache[account] = new HashSet<>();
        }
        prefs(account).edit().clear().apply();
    }
}
