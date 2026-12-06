package com.exteragram.messenger.logs;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks user profile metadata changes (name, username, phone, bio, birthday, gifts) per account. */
public final class ProfileLogger {

    private static final ProfileLogger[] instances = new ProfileLogger[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            locks[i] = new Object();
        }
    }

    public static ProfileLogger getInstance(int account) {
        int safe = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        ProfileLogger local = instances[safe];
        if (local == null) {
            synchronized (locks[safe]) {
                local = instances[safe];
                if (local == null) {
                    instances[safe] = local = new ProfileLogger(safe);
                }
            }
        }
        return local;
    }

    private final int currentAccount;
    private final ConcurrentHashMap<String, String> lastSignatureCache = new ConcurrentHashMap<>();

    private ProfileLogger(int account) {
        this.currentAccount = account;
    }

    public void checkAndLogProfileChanges(TLRPC.User oldUser, TLRPC.User newUser) {
        if (!ExteraConfig.getProfileHistoryEnabled()) {
            return;
        }
        if (oldUser == null || newUser == null || oldUser.id == 0L || oldUser.id != newUser.id) {
            return;
        }
        if (oldUser.bot || newUser.bot || oldUser.min || newUser.min) {
            return;
        }
        if (UserObject.isDeleted(oldUser) || UserObject.isDeleted(newUser)) {
            return;
        }

        long now = System.currentTimeMillis() / 1000L;
        List<ProfileChangeModel.ProfileChangeEntry> changes = ProfileChangeModel.diffBasicFields(
                ProfileChangeModel.joinName(oldUser.first_name, oldUser.last_name),
                ProfileChangeModel.joinName(newUser.first_name, newUser.last_name),
                UserObject.getPublicUsername(oldUser),
                UserObject.getPublicUsername(newUser),
                oldUser.phone,
                newUser.phone,
                now
        );
        saveDeduplicated(newUser.id, changes);
    }

    public void checkAndLogUserFull(TLRPC.UserFull oldFull, TLRPC.UserFull newFull) {
        if (!ExteraConfig.getProfileHistoryEnabled()) {
            return;
        }
        if (oldFull == null || newFull == null || oldFull.id == 0L || oldFull.id != newFull.id) {
            return;
        }
        long now = System.currentTimeMillis() / 1000L;
        List<ProfileChangeModel.ProfileChangeEntry> changes = ProfileChangeModel.diffFullFields(
                oldFull.about,
                newFull.about,
                formatBirthday(oldFull.birthday),
                formatBirthday(newFull.birthday),
                oldFull.stargifts_count,
                newFull.stargifts_count,
                now
        );
        saveDeduplicated(newFull.id, changes);
    }

    private void saveDeduplicated(long userId, List<ProfileChangeModel.ProfileChangeEntry> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return;
        }
        ArrayList<ProfileChangeModel.ProfileChangeEntry> filtered = new ArrayList<>(candidates.size());
        for (ProfileChangeModel.ProfileChangeEntry entry : candidates) {
            String key = userId + "_" + entry.field;
            String sig = entry.oldValue + "->" + entry.newValue;
            String prev = lastSignatureCache.put(key, sig);
            if (!sig.equals(prev)) {
                filtered.add(entry);
            }
        }
        if (!filtered.isEmpty()) {
            MessagesStorage.getInstance(currentAccount).saveWickedgramProfileChanges(userId, filtered);
        }
    }

    private static String formatBirthday(org.telegram.tgnet.tl.TL_account.TL_birthday birthday) {
        if (birthday == null || birthday.day <= 0 || birthday.month <= 0) {
            return "";
        }
        if (birthday.year > 0) {
            return String.format(Locale.US, "%02d.%02d.%04d", birthday.day, birthday.month, birthday.year);
        }
        return String.format(Locale.US, "%02d.%02d", birthday.day, birthday.month);
    }

    public void getProfileChanges(long userId, int limit, Utilities.Callback<ArrayList<ProfileChangeModel.ProfileChangeEntry>> callback) {
        MessagesStorage.getInstance(currentAccount).getWickedgramProfileChanges(userId, limit, callback);
    }

    public void clearProfileChanges(long userId, Runnable onDone) {
        for (String key : lastSignatureCache.keySet()) {
            if (key.startsWith(userId + "_")) {
                lastSignatureCache.remove(key);
            }
        }
        MessagesStorage.getInstance(currentAccount).clearWickedgramProfileChanges(userId, onDone);
    }

    public void clearAllProfileChanges(Runnable onDone) {
        lastSignatureCache.clear();
        MessagesStorage.getInstance(currentAccount).clearAllWickedgramProfileChanges(onDone);
    }
}
