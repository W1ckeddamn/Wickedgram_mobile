package com.exteragram.messenger.automation;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** Account/owner-isolated local shadowban list for user, bot, channel, and forwarded source IDs. */
public final class ShadowbanController {

    private static final String PREF_PREFIX = "wg_shadowban_";
    private static final String KEY_IDS = "shadowbanned_ids";

    private static final ShadowbanController[] instances = new ShadowbanController[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            locks[i] = new Object();
        }
    }

    public static ShadowbanController getInstance(int account) {
        int safeAccount = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        ShadowbanController local = instances[safeAccount];
        if (local == null) {
            synchronized (locks[safeAccount]) {
                local = instances[safeAccount];
                if (local == null) {
                    instances[safeAccount] = local = new ShadowbanController(safeAccount);
                }
            }
        }
        return local;
    }

    private final int currentAccount;
    private final Object stateLock = new Object();
    private long loadedOwnerId = Long.MIN_VALUE;
    private volatile Set<Long> shadowBannedIds = Collections.emptySet();

    private ShadowbanController(int account) {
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
                shadowBannedIds = Collections.emptySet();
                return;
            }
            Set<String> raw = sp.getStringSet(KEY_IDS, null);
            LinkedHashSet<Long> parsed = new LinkedHashSet<>();
            if (raw != null) {
                for (String s : raw) {
                    try {
                        long id = Long.parseLong(s);
                        if (id != 0L) {
                            parsed.add(id);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            shadowBannedIds = Collections.unmodifiableSet(parsed);
        }
    }

    private void saveLocked(LinkedHashSet<Long> set) {
        shadowBannedIds = Collections.unmodifiableSet(set);
        SharedPreferences sp = prefs();
        if (sp != null) {
            LinkedHashSet<String> encoded = new LinkedHashSet<>(set.size());
            for (Long id : set) {
                encoded.add(String.valueOf(id));
            }
            sp.edit().putStringSet(KEY_IDS, encoded).apply();
        }
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getInstance(currentAccount)
                .postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL));
    }

    public boolean isShadowBanned(long peerId) {
        if (peerId == 0L) {
            return false;
        }
        ensureLoaded();
        Set<Long> current = shadowBannedIds;
        return current != null && current.contains(peerId);
    }

    public boolean isMessageShadowBanned(MessageObject msg) {
        if (msg == null || msg.isOut() || msg.isOutOwner()) {
            return false;
        }
        ensureLoaded();
        Set<Long> current = shadowBannedIds;
        if (current == null || current.isEmpty()) {
            return false;
        }
        long fromId = msg.getFromChatId();
        if (fromId != 0L && current.contains(fromId)) {
            return true;
        }
        if (msg.messageOwner != null && msg.messageOwner.fwd_from != null && msg.messageOwner.fwd_from.from_id != null) {
            long fwdId = MessageObject.getPeerId(msg.messageOwner.fwd_from.from_id);
            if (fwdId != 0L && current.contains(fwdId)) {
                return true;
            }
        }
        long dialogId = msg.getDialogId();
        return dialogId != 0L && dialogId != fromId && current.contains(dialogId);
    }

    public boolean addShadowBan(long peerId) {
        if (peerId == 0L) {
            return false;
        }
        ensureLoaded();
        synchronized (stateLock) {
            LinkedHashSet<Long> next = new LinkedHashSet<>(shadowBannedIds);
            if (next.add(peerId)) {
                saveLocked(next);
                return true;
            }
            return false;
        }
    }

    void addAll(java.util.Collection<Long> peerIds) {
        ensureLoaded();
        synchronized (stateLock) {
            LinkedHashSet<Long> next = new LinkedHashSet<>(shadowBannedIds);
            if (next.addAll(peerIds)) {
                saveLocked(next);
            }
        }
    }

    public boolean removeShadowBan(long peerId) {
        if (peerId == 0L) {
            return false;
        }
        ensureLoaded();
        synchronized (stateLock) {
            LinkedHashSet<Long> next = new LinkedHashSet<>(shadowBannedIds);
            if (next.remove(peerId)) {
                saveLocked(next);
                return true;
            }
            return false;
        }
    }

    public boolean toggleShadowBan(long peerId) {
        if (peerId == 0L) {
            return false;
        }
        ensureLoaded();
        synchronized (stateLock) {
            LinkedHashSet<Long> next = new LinkedHashSet<>(shadowBannedIds);
            boolean added;
            if (next.contains(peerId)) {
                next.remove(peerId);
                added = false;
            } else {
                next.add(peerId);
                added = true;
            }
            saveLocked(next);
            return added;
        }
    }

    public Set<Long> getShadowBannedIds() {
        ensureLoaded();
        return shadowBannedIds;
    }

    public int getCount() {
        ensureLoaded();
        return shadowBannedIds.size();
    }

    public void clearAll() {
        ensureLoaded();
        synchronized (stateLock) {
            saveLocked(new LinkedHashSet<>());
        }
    }
}
