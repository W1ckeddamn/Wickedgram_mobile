package com.exteragram.messenger.logs;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.text.TextUtils;

import androidx.core.app.NotificationCompat;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks peer online/typing/message/reaction sessions and self app activity per account owner. */
public final class ActivityTracker implements NotificationCenter.NotificationCenterDelegate {

    private static final String PREF_PREFIX = "wg_activity_prefs_";
    private static final String KEY_TRACKED_USERS = "tracked_users";
    private static final String CHANNEL_ID = "wg_online_alerts";
    private static final long MAX_EVENT_AGE_SEC = 60L;

    private static final ActivityTracker[] instances = new ActivityTracker[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] instanceLocks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            instanceLocks[i] = new Object();
        }
    }

    public static ActivityTracker getInstance(int account) {
        int safe = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        ActivityTracker local = instances[safe];
        if (local == null) {
            synchronized (instanceLocks[safe]) {
                local = instances[safe];
                if (local == null) {
                    instances[safe] = local = new ActivityTracker(safe);
                }
            }
        }
        return local;
    }

    private final int currentAccount;
    private final Object stateLock = new Object();

    private final ConcurrentHashMap<Long, Long> activeSessions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Integer> activeSessionTypes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Long> lastUserActivityTimes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Long> lastSeenCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Long> lastNotificationTimes = new ConcurrentHashMap<>();
    private final HashMap<Long, Runnable> typingTimeoutRunnables = new HashMap<>();

    private long loadedOwnerId = Long.MIN_VALUE;
    private Set<Long> trackedUsers = Collections.emptySet();
    private volatile long selfCurrentSessionStart = 0L;
    private volatile long lastStatusSyncMs = 0L;
    private volatile boolean started = false;

    private ActivityTracker(int account) {
        this.currentAccount = account;
        ensureTrackedLoaded();
    }

    public void start() {
        ensureTrackedLoaded();
        if (started) {
            return;
        }
        started = true;
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.didUpdateConnectionState);
            if (ConnectionsManager.getInstance(currentAccount).getConnectionState() == ConnectionsManager.ConnectionStateConnected) {
                requestTrackedUserStatuses(false);
            }
        });
    }

    private long currentOwnerId() {
        UserConfig uc = UserConfig.getInstance(currentAccount);
        long id = uc != null ? uc.getClientUserId() : 0L;
        return id != 0L ? id : (long) currentAccount;
    }

    private SharedPreferences prefsForOwner(long ownerId) {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREF_PREFIX + ownerId, Context.MODE_PRIVATE);
    }

    private void ensureTrackedLoaded() {
        long owner = currentOwnerId();
        synchronized (stateLock) {
            if (loadedOwnerId == owner) {
                return;
            }
            activeSessions.clear();
            activeSessionTypes.clear();
            lastUserActivityTimes.clear();
            lastSeenCache.clear();
            lastNotificationTimes.clear();
            selfCurrentSessionStart = 0L;

            SharedPreferences sp = prefsForOwner(owner);
            Set<String> raw = sp.getStringSet(KEY_TRACKED_USERS, null);
            LinkedHashSet<Long> set = new LinkedHashSet<>();
            if (raw != null) {
                for (String s : raw) {
                    try {
                        long id = Long.parseLong(s);
                        if (id > 0L) {
                            set.add(id);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            trackedUsers = Collections.unmodifiableSet(set);
            loadedOwnerId = owner;
        }
    }

    public Set<Long> getTrackedUsers() {
        ensureTrackedLoaded();
        return trackedUsers;
    }

    public int getTrackedUsersCount() {
        return getTrackedUsers().size();
    }

    public boolean isUserTracked(long userId) {
        if (userId <= 0L) {
            return false;
        }
        return getTrackedUsers().contains(userId);
    }

    public boolean setUserTracked(long userId, boolean tracked) {
        if (userId <= 0L || userId == currentOwnerId()) {
            return false;
        }
        ensureTrackedLoaded();
        boolean changed;
        long owner = currentOwnerId();
        synchronized (stateLock) {
            LinkedHashSet<Long> updated = new LinkedHashSet<>(trackedUsers);
            if (tracked) {
                changed = updated.add(userId);
            } else {
                changed = updated.remove(userId);
            }
            if (changed) {
                HashSet<String> encoded = new HashSet<>(updated.size());
                for (Long id : updated) {
                    encoded.add(String.valueOf(id));
                }
                prefsForOwner(owner).edit().putStringSet(KEY_TRACKED_USERS, encoded).apply();
                trackedUsers = Collections.unmodifiableSet(updated);
            }
        }
        if (changed && tracked) {
            requestTrackedUserStatuses(true);
        }
        return changed;
    }

    public void onSelfAppResume() {
        if (!ExteraConfig.getTrackSelfActivity()) {
            return;
        }
        long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        if (selfId <= 0L) {
            return;
        }
        ensureTrackedLoaded();
        long now = System.currentTimeMillis() / 1000L;
        if (selfCurrentSessionStart == 0L) {
            selfCurrentSessionStart = now;
            activeSessions.put(selfId, now);
            activeSessionTypes.put(selfId, ActivityLogModel.TRIGGER_APP_OPEN);
            lastUserActivityTimes.put(selfId, now);
            MessagesStorage.getInstance(currentAccount).saveWickedgramUserActivityStart(
                    selfId, now, ActivityLogModel.TRIGGER_APP_OPEN);
        } else {
            lastUserActivityTimes.put(selfId, now);
        }
    }

    public void onSelfAppPause() {
        long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        if (selfId <= 0L || selfCurrentSessionStart == 0L) {
            return;
        }
        long start = selfCurrentSessionStart;
        long now = System.currentTimeMillis() / 1000L;
        selfCurrentSessionStart = 0L;
        activeSessions.remove(selfId);
        activeSessionTypes.remove(selfId);
        lastUserActivityTimes.remove(selfId);
        lastSeenCache.put(selfId, now);
        MessagesStorage.getInstance(currentAccount).saveWickedgramUserActivityEnd(selfId, start, now);
    }

    private boolean isTrackablePeer(long userId) {
        if (!ExteraConfig.getTrackOnlineStatus()) {
            return false;
        }
        long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        if (userId <= 0L || userId == selfId) {
            return false;
        }
        TLRPC.User user = MessagesController.getInstance(currentAccount).getUser(userId);
        return user == null || !user.bot;
    }

    public void onUserStatusUpdate(long userId, TLRPC.UserStatus status) {
        if (status == null || !isTrackablePeer(userId)) {
            return;
        }
        ensureTrackedLoaded();
        long now = System.currentTimeMillis() / 1000L;
        if (status instanceof TLRPC.TL_userStatusOnline && status.expires > 0
                && status.expires < ConnectionsManager.getInstance(currentAccount).getCurrentTime()) {
            return;
        }
        if (status instanceof TLRPC.TL_userStatusOnline) {
            lastUserActivityTimes.put(userId, now);
            lastSeenCache.put(userId, now);
            if (!activeSessions.containsKey(userId)) {
                cancelTypingTimeout(userId);
                activeSessions.put(userId, now);
                activeSessionTypes.put(userId, ActivityLogModel.TRIGGER_ONLINE);
                MessagesStorage.getInstance(currentAccount).saveWickedgramUserActivityStart(
                        userId, now, ActivityLogModel.TRIGGER_ONLINE);
                checkAndNotifyOnline(userId, now);
            } else {
                Integer currentType = activeSessionTypes.get(userId);
                if (currentType == null || currentType != ActivityLogModel.TRIGGER_TYPING) {
                    activeSessionTypes.put(userId, ActivityLogModel.TRIGGER_ONLINE);
                }
            }
        } else if (status instanceof TLRPC.TL_userStatusOffline) {
            cancelTypingTimeout(userId);
            Long startTime = activeSessions.remove(userId);
            activeSessionTypes.remove(userId);
            lastUserActivityTimes.remove(userId);
            long wasOnline = status.expires > 0 ? status.expires : now;
            if (wasOnline > now + 60L) {
                wasOnline = now;
            }
            lastSeenCache.put(userId, wasOnline);
            if (startTime != null) {
                long end = wasOnline > startTime ? wasOnline : now;
                if (end <= startTime) {
                    end = startTime + 15L;
                }
                MessagesStorage.getInstance(currentAccount).saveWickedgramUserActivityEnd(userId, startTime, end);
            }
        }
    }

    public void onUserTyping(long userId) {
        if (!isTrackablePeer(userId)) {
            return;
        }
        ensureTrackedLoaded();
        long now = System.currentTimeMillis() / 1000L;
        lastUserActivityTimes.put(userId, now);
        lastSeenCache.put(userId, now);
        if (!activeSessions.containsKey(userId)) {
            activeSessions.put(userId, now);
            activeSessionTypes.put(userId, ActivityLogModel.TRIGGER_TYPING);
            MessagesStorage.getInstance(currentAccount).saveWickedgramUserActivityStart(
                    userId, now, ActivityLogModel.TRIGGER_TYPING);
            checkAndNotifyOnline(userId, now);
            notifyInterfacesStatus();
        }
        Integer type = activeSessionTypes.get(userId);
        if (type == null || type == ActivityLogModel.TRIGGER_TYPING) {
            scheduleTypingTimeout(userId);
        }
    }

    public void onUserMessage(long userId, int date) {
        long now = System.currentTimeMillis() / 1000L;
        if (ConnectionsManager.getInstance(currentAccount).getCurrentTime() - date > MAX_EVENT_AGE_SEC
                || !isTrackablePeer(userId)) {
            return;
        }
        ensureTrackedLoaded();
        lastUserActivityTimes.put(userId, now);
        lastSeenCache.put(userId, now);
        if (!activeSessions.containsKey(userId)) {
            activeSessions.put(userId, now);
            activeSessionTypes.put(userId, ActivityLogModel.TRIGGER_MESSAGE);
            MessagesStorage.getInstance(currentAccount).saveWickedgramUserActivityStart(
                    userId, now, ActivityLogModel.TRIGGER_MESSAGE);
            checkAndNotifyOnline(userId, now);
            notifyInterfacesStatus();
        } else {
            cancelTypingTimeout(userId);
            activeSessionTypes.put(userId, ActivityLogModel.TRIGGER_MESSAGE);
        }
    }

    public void onUserReaction(long userId, int date) {
        long now = System.currentTimeMillis() / 1000L;
        if (ConnectionsManager.getInstance(currentAccount).getCurrentTime() - date > MAX_EVENT_AGE_SEC
                || !isTrackablePeer(userId)) {
            return;
        }
        ensureTrackedLoaded();
        lastUserActivityTimes.put(userId, now);
        lastSeenCache.put(userId, now);
        if (!activeSessions.containsKey(userId)) {
            MessagesStorage.getInstance(currentAccount).saveWickedgramUserActivityStart(
                    userId, now, ActivityLogModel.TRIGGER_REACTION);
            MessagesStorage.getInstance(currentAccount).saveWickedgramUserActivityEnd(
                    userId, now, now + ActivityLogModel.REACTION_DURATION_SEC);
            checkAndNotifyOnline(userId, now);
            notifyInterfacesStatus();
        }
    }

    private void notifyInterfacesStatus() {
        AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getInstance(currentAccount).postNotificationName(
                        NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_STATUS));
    }

    private void scheduleTypingTimeout(long userId) {
        AndroidUtilities.runOnUIThread(() -> {
            cancelTypingTimeoutOnUi(userId);
            Runnable r = () -> onTypingTimeout(userId);
            typingTimeoutRunnables.put(userId, r);
            AndroidUtilities.runOnUIThread(r, ActivityLogModel.TYPING_TIMEOUT_SEC * 1000L);
        });
    }

    private void cancelTypingTimeout(long userId) {
        AndroidUtilities.runOnUIThread(() -> cancelTypingTimeoutOnUi(userId));
    }

    private void cancelTypingTimeoutOnUi(long userId) {
        Runnable existing = typingTimeoutRunnables.remove(userId);
        if (existing != null) {
            AndroidUtilities.cancelRunOnUIThread(existing);
        }
    }

    private void onTypingTimeout(long userId) {
        typingTimeoutRunnables.remove(userId);
        Integer type = activeSessionTypes.get(userId);
        if (type != null && type == ActivityLogModel.TRIGGER_TYPING) {
            Long startTime = activeSessions.remove(userId);
            activeSessionTypes.remove(userId);
            Long lastAction = lastUserActivityTimes.remove(userId);
            if (startTime != null) {
                long end = (lastAction != null ? lastAction : startTime) + ActivityLogModel.TYPING_TIMEOUT_SEC;
                lastSeenCache.put(userId, end);
                MessagesStorage.getInstance(currentAccount).saveWickedgramUserActivityEnd(userId, startTime, end);
                notifyInterfacesStatus();
            }
        }
    }

    public boolean isSessionActive(long userId) {
        Long start = activeSessions.get(userId);
        Integer type = activeSessionTypes.get(userId);
        Long last = lastUserActivityTimes.get(userId);
        if (start == null || type == null) {
            return false;
        }
        long now = System.currentTimeMillis() / 1000L;
        boolean active = ActivityLogModel.isSessionActive(type, start, last != null ? last : start, now);
        if (!active && type != ActivityLogModel.TRIGGER_REACTION && type != ActivityLogModel.TRIGGER_TYPING) {
            long lastAction = last != null ? last : start;
            long estimatedEnd = lastAction > start ? lastAction : (start + ActivityLogModel.FALLBACK_DURATION_SEC);
            lastSeenCache.put(userId, estimatedEnd);
            MessagesStorage.getInstance(currentAccount).saveWickedgramUserActivityEnd(userId, start, estimatedEnd);
            activeSessions.remove(userId);
            activeSessionTypes.remove(userId);
            lastUserActivityTimes.remove(userId);
        }
        return active;
    }

    public long getActiveSessionStart(long userId) {
        Long start = activeSessions.get(userId);
        return start != null ? start : 0L;
    }

    public int getActiveSessionType(long userId) {
        Integer t = activeSessionTypes.get(userId);
        return t != null ? t : ActivityLogModel.TRIGGER_ONLINE;
    }

    /** Non-blocking last-seen read; warms DB asynchronously on cache miss and triggers status refresh. */
    public long getLastSeenCached(long userId) {
        if (userId <= 0L) {
            return 0L;
        }
        Long cached = lastSeenCache.get(userId);
        if (cached != null) {
            return cached;
        }
        lastSeenCache.putIfAbsent(userId, 0L);
        MessagesStorage.getInstance(currentAccount).getWickedgramLastSeenAsync(userId, result -> {
            long val = result != null ? result : 0L;
            if (val > 0L) {
                lastSeenCache.put(userId, val);
                NotificationCenter.getInstance(currentAccount).postNotificationName(
                        NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_STATUS);
            }
        });
        return 0L;
    }

    public void getTodayTotalOnlineTimeAsync(long userId, Utilities.Callback<Long> callback) {
        if (userId <= 0L) {
            if (callback != null) {
                callback.run(0L);
            }
            return;
        }
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long dayStart = cal.getTimeInMillis() / 1000L;

        boolean active = isSessionActive(userId);
        long activeStart = active ? getActiveSessionStart(userId) : 0L;
        int activeType = getActiveSessionType(userId);
        MessagesStorage.getInstance(currentAccount).getWickedgramTodayTotalOnlineTime(
                userId, dayStart, activeStart, activeType, active, callback);
    }

    public void getActivityLogs(long userId, int limit, Utilities.Callback<ArrayList<ActivityLogModel.ActivityEntry>> callback) {
        MessagesStorage.getInstance(currentAccount).getWickedgramUserActivityLogs(userId, limit, callback);
    }

    public void clearHistory(long userId, Runnable onDone) {
        cancelTypingTimeout(userId);
        activeSessions.remove(userId);
        activeSessionTypes.remove(userId);
        lastSeenCache.remove(userId);
        lastUserActivityTimes.remove(userId);
        if (userId == UserConfig.getInstance(currentAccount).getClientUserId()) {
            selfCurrentSessionStart = 0L;
        }
        MessagesStorage.getInstance(currentAccount).clearWickedgramUserActivityLogs(userId, () -> {
            if (onDone != null) {
                onDone.run();
            }
            NotificationCenter.getInstance(currentAccount).postNotificationName(
                    NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_STATUS);
        });
    }

    public void clearAllHistory(Runnable onDone) {
        activeSessions.clear();
        activeSessionTypes.clear();
        lastSeenCache.clear();
        lastUserActivityTimes.clear();
        selfCurrentSessionStart = 0L;
        MessagesStorage.getInstance(currentAccount).clearAllWickedgramUserActivityLogs(() -> {
            if (onDone != null) {
                onDone.run();
            }
            NotificationCenter.getInstance(currentAccount).postNotificationName(
                    NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_STATUS);
        });
    }

    private void checkAndNotifyOnline(long userId, long nowSec) {
        if (!ExteraConfig.getNotifyOnUserOnline()) {
            return;
        }
        boolean tracked = isUserTracked(userId);
        if (!tracked && ExteraConfig.getNotifyAllContactsOnline()) {
            TLRPC.User user = MessagesController.getInstance(currentAccount).getUser(userId);
            tracked = user != null && user.contact;
        }
        if (!tracked) {
            return;
        }
        Long lastNotif = lastNotificationTimes.get(userId);
        if (lastNotif != null && nowSec - lastNotif <= 120L) {
            return;
        }
        lastNotificationTimes.put(userId, nowSec);
        AndroidUtilities.runOnUIThread(() -> {
            TLRPC.User user = MessagesController.getInstance(currentAccount).getUser(userId);
            if (user == null || user.bot) {
                return;
            }
            String name = ContactsController.formatName(user.first_name, user.last_name);
            if (TextUtils.isEmpty(name)) {
                name = String.valueOf(userId);
            }
            String msg = LocaleController.formatString(R.string.WgUserOnlineNow, name);
            try {
                BulletinFactory.global().createSimpleBulletin(R.raw.chats_infotip, msg).show();
            } catch (Exception ignored) {
            }
            postSystemOnlineNotification(user, msg);
        });
    }

    private void postSystemOnlineNotification(TLRPC.User user, String message) {
        try {
            Context context = ApplicationLoader.applicationContext;
            if (context == null) {
                return;
            }
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    NotificationChannel channel = new NotificationChannel(
                            CHANNEL_ID,
                            LocaleController.getString(R.string.WgOnlineNotificationChannel),
                            NotificationManager.IMPORTANCE_HIGH);
                    channel.enableVibration(true);
                    channel.enableLights(true);
                    nm.createNotificationChannel(channel);
                }
            }
            Intent intent = new Intent(context, LaunchActivity.class);
            intent.setAction("com.tmessages.openchat." + user.id);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            intent.putExtra("userId", user.id);
            intent.putExtra("currentAccount", currentAccount);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            PendingIntent pi = PendingIntent.getActivity(context, (int) (user.id & 0x7fffffff), intent, flags);

            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.msg_usersearch)
                    .setContentTitle(LocaleController.getString(R.string.WgOnlineNotificationChannel))
                    .setContentText(message)
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setDefaults(NotificationCompat.DEFAULT_ALL);

            nm.notify(120000 + (int) Math.abs(user.id % 100000L), builder.build());
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    public void requestTrackedUserStatuses(boolean force) {
        if (!ExteraConfig.getTrackOnlineStatus()) {
            return;
        }
        long nowMs = System.currentTimeMillis();
        if (!force && nowMs - lastStatusSyncMs < 30_000L) {
            return;
        }
        Set<Long> tracked = getTrackedUsers();
        if (tracked.isEmpty()) {
            return;
        }
        lastStatusSyncMs = nowMs;
        AndroidUtilities.runOnUIThread(() -> {
            ArrayList<TLRPC.InputUser> batch = new ArrayList<>();
            for (Long uid : tracked) {
                TLRPC.InputUser inputUser = MessagesController.getInstance(currentAccount).getInputUser(uid);
                if (inputUser != null) {
                    batch.add(inputUser);
                }
            }
            if (batch.isEmpty()) {
                return;
            }
            for (int i = 0; i < batch.size(); i += 50) {
                TLRPC.TL_users_getUsers req = new TLRPC.TL_users_getUsers();
                int end = Math.min(i + 50, batch.size());
                req.id.addAll(batch.subList(i, end));
                ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> {
                    if (err == null && res instanceof Vector) {
                        Vector vec = (Vector) res;
                        ArrayList<TLRPC.User> users = new ArrayList<>(vec.objects.size());
                        for (int k = 0; k < vec.objects.size(); k++) {
                            Object o = vec.objects.get(k);
                            if (o instanceof TLRPC.User) {
                                TLRPC.User u = (TLRPC.User) o;
                                users.add(u);
                                if (u.status != null) {
                                    onUserStatusUpdate(u.id, u.status);
                                }
                            }
                        }
                        if (!users.isEmpty()) {
                            MessagesController.getInstance(currentAccount).putUsers(users, false);
                        }
                    }
                });
            }
        });
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.didUpdateConnectionState) {
            if (ConnectionsManager.getInstance(currentAccount).getConnectionState() == ConnectionsManager.ConnectionStateConnected) {
                requestTrackedUserStatuses(false);
            }
        }
    }
}
