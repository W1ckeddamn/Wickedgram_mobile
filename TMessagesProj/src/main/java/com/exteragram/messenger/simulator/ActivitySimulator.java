package com.exteragram.messenger.simulator;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.tl.TL_account;

import java.util.TimeZone;

/**
 * BG01-BG04: keeps the account shown as online for a chosen time, on demand or on a schedule.
 * State lives in a preference file per account, so accounts never share a session or a schedule.
 */
public final class ActivitySimulator {

    public static final String ACTION_START = "com.exteragram.messenger.simulator.START";
    public static final String ACTION_STOP = "com.exteragram.messenger.simulator.STOP";
    public static final String ACTION_PING = "com.exteragram.messenger.simulator.PING";
    public static final String EXTRA_ACCOUNT = "account";

    private static final String CHANNEL_ID = "wg_activity_simulator";
    private static final int NOTIFICATION_ID_BASE = 880000;

    private static final ActivitySimulator[] INSTANCES = new ActivitySimulator[UserConfig.MAX_ACCOUNT_COUNT];

    public static ActivitySimulator getInstance(int account) {
        synchronized (ActivitySimulator.class) {
            if (INSTANCES[account] == null) {
                INSTANCES[account] = new ActivitySimulator(account);
            }
            return INSTANCES[account];
        }
    }

    /** Called after a reboot or an app update: restores sessions and schedules of every signed-in account. */
    public static void onBoot() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) {
                getInstance(a).restore();
            }
        }
    }

    private final int account;
    private final SharedPreferences prefs;

    private boolean running;
    private long startMs;
    private long endMs;
    private ActivitySimulatorPolicy.BreakTracker tracker;

    private final Runnable pingRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isRunning()) {
                return;
            }
            tick(System.currentTimeMillis());
            if (isRunning()) {
                AndroidUtilities.runOnUIThread(this, ActivitySimulatorPolicy.PING_INTERVAL_MS);
            }
        }
    };

    private ActivitySimulator(int account) {
        this.account = account;
        this.prefs = ApplicationLoader.applicationContext.getSharedPreferences("wg_simulator_" + account, Context.MODE_PRIVATE);
        applySaved(false);
    }

    // ---- state -----------------------------------------------------------------------------

    public synchronized boolean isRunning() {
        return running;
    }

    /** True while the account must be presented as online (not during a micro break). */
    public synchronized boolean isSimulationActive() {
        if (!running) {
            return false;
        }
        if (System.currentTimeMillis() >= endMs) {
            AndroidUtilities.runOnUIThread(() -> stop(true));
            return false;
        }
        return tracker == null || !tracker.isOnBreak();
    }

    public synchronized long remainingSeconds() {
        return ActivitySimulatorPolicy.remainingSeconds(running, endMs, System.currentTimeMillis());
    }

    // ---- BG01: quick start / stop ------------------------------------------------------------

    public synchronized void start(int minutes) {
        minutes = ActivitySimulatorPolicy.sanitizeDuration(minutes);
        long now = System.currentTimeMillis();
        startMs = now;
        endMs = now + minutes * 60_000L;
        running = true;
        tracker = new ActivitySimulatorPolicy.BreakTracker(now);
        prefs.edit().putBoolean("active", true).putLong("start", startMs).putLong("end", endMs).apply();
        ExteraConfig.setSimQuickDuration(minutes);

        begin(now);
        if (ExteraConfig.getSimNotify()) {
            toast(LocaleController.getString(R.string.WgSimStarted));
        }
    }

    public synchronized void stop(boolean finished) {
        if (!running) {
            return;
        }
        running = false;
        tracker = null;
        prefs.edit().putBoolean("active", false).putLong("start", 0).putLong("end", 0).apply();
        AndroidUtilities.cancelRunOnUIThread(pingRunnable);
        cancelAlarm(ACTION_STOP);
        cancelAlarm(ACTION_PING);
        sendPresence(true);
        dismissNotification();

        if (finished) {
            switch (ActivitySimulatorPolicy.afterNaturalFinish(scheduleEnabled(), scheduleRepeat())) {
                case DISABLE_SCHEDULE -> prefs.edit().putBoolean("sched_on", false).apply();
                case RESCHEDULE -> scheduleNext();
                default -> {
                }
            }
            if (ExteraConfig.getSimNotify()) {
                toast(LocaleController.getString(R.string.WgSimFinished));
            }
        }
    }

    // ---- BG02: schedule ----------------------------------------------------------------------

    public boolean scheduleEnabled() {
        return prefs.getBoolean("sched_on", false);
    }

    public int scheduleHour() {
        return ActivitySimulatorPolicy.sanitizeHour(prefs.getInt("sched_hour", 9));
    }

    public int scheduleMinute() {
        return ActivitySimulatorPolicy.sanitizeMinute(prefs.getInt("sched_minute", 0));
    }

    public int scheduleDuration() {
        return ActivitySimulatorPolicy.sanitizeDuration(prefs.getInt("sched_duration", ActivitySimulatorPolicy.DEFAULT_DURATION));
    }

    public int scheduleRepeat() {
        return ActivitySimulatorPolicy.sanitizeRepeat(prefs.getInt("sched_repeat", ActivitySimulatorPolicy.REPEAT_ONCE));
    }

    public synchronized void configureSchedule(int hour, int minute, int durationMinutes, int repeat) {
        prefs.edit()
                .putInt("sched_hour", ActivitySimulatorPolicy.sanitizeHour(hour))
                .putInt("sched_minute", ActivitySimulatorPolicy.sanitizeMinute(minute))
                .putInt("sched_duration", ActivitySimulatorPolicy.sanitizeDuration(durationMinutes))
                .putInt("sched_repeat", ActivitySimulatorPolicy.sanitizeRepeat(repeat))
                .apply();
        if (scheduleEnabled()) {
            scheduleNext();
        }
    }

    public synchronized void setScheduleEnabled(boolean enabled) {
        prefs.edit().putBoolean("sched_on", enabled).apply();
        if (enabled) {
            scheduleNext();
        } else {
            cancelAlarm(ACTION_START);
        }
    }

    private void scheduleNext() {
        long at = ActivitySimulatorPolicy.nextTrigger(System.currentTimeMillis(), scheduleHour(), scheduleMinute(), TimeZone.getDefault());
        setAlarm(ACTION_START, at);
    }

    // ---- BG04: restore -----------------------------------------------------------------------

    private void applySaved(boolean touchAlarms) {
        long now = System.currentTimeMillis();
        switch (ActivitySimulatorPolicy.restore(prefs.getBoolean("active", false), prefs.getLong("end", 0), now)) {
            case RESUME -> {
                running = true;
                startMs = prefs.getLong("start", now);
                endMs = prefs.getLong("end", now);
                tracker = new ActivitySimulatorPolicy.BreakTracker(now);
                if (touchAlarms) {
                    begin(now);
                } else {
                    AndroidUtilities.runOnUIThread(pingRunnable, 1000);
                }
            }
            case EXPIRE -> prefs.edit().putBoolean("active", false).apply();
            default -> {
            }
        }
    }

    public synchronized void restore() {
        if (scheduleEnabled()) {
            scheduleNext();
        }
        if (!running) {
            applySaved(true);
        } else {
            begin(System.currentTimeMillis());
        }
    }

    /** Called from the alarm receiver. */
    public synchronized void onAlarm(Intent intent) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_START.equals(action)) {
            if (!running) {
                start(scheduleDuration());
            }
            if (scheduleEnabled() && scheduleRepeat() == ActivitySimulatorPolicy.REPEAT_DAILY) {
                scheduleNext();
            }
        } else if (ACTION_STOP.equals(action)) {
            stop(true);
        } else if (ACTION_PING.equals(action) && running) {
            long now = System.currentTimeMillis();
            if (now >= endMs) {
                stop(true);
            } else {
                tick(now);
                setAlarm(ACTION_PING, now + ActivitySimulatorPolicy.PING_INTERVAL_MS);
            }
        }
    }

    // ---- BG03: micro breaks and notification -------------------------------------------------

    private void begin(long now) {
        ConnectionsManager.getInstance(account).resumeNetworkMaybe();
        sendPresence(false);
        setAlarm(ACTION_STOP, endMs);
        setAlarm(ACTION_PING, now + ActivitySimulatorPolicy.PING_INTERVAL_MS);
        AndroidUtilities.cancelRunOnUIThread(pingRunnable);
        AndroidUtilities.runOnUIThread(pingRunnable, ActivitySimulatorPolicy.PING_INTERVAL_MS);
        updateNotification();
    }

    private synchronized void tick(long now) {
        if (!running) {
            return;
        }
        if (now >= endMs) {
            stop(true);
            return;
        }
        if (tracker == null) {
            tracker = new ActivitySimulatorPolicy.BreakTracker(now);
        }
        boolean offline = tracker.tick(now, ExteraConfig.getSimMicroBreaks()) == ActivitySimulatorPolicy.Presence.OFFLINE;
        sendPresence(offline);
        updateNotification();
    }

    private void sendPresence(boolean offline) {
        try {
            TL_account.updateStatus req = new TL_account.updateStatus();
            req.offline = offline;
            ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.d("ActivitySimulator offline=" + offline + " error=" + error);
                }
            });
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private PendingIntent pending(String action) {
        Context context = ApplicationLoader.applicationContext;
        Intent intent = new Intent(context, ActivitySimulatorReceiver.class);
        intent.setAction(action);
        intent.putExtra(EXTRA_ACCOUNT, account);
        int code = 8000 + account * 10 + (ACTION_START.equals(action) ? 1 : ACTION_STOP.equals(action) ? 2 : 3);
        return PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void setAlarm(String action, long atMs) {
        AlarmManager am = (AlarmManager) ApplicationLoader.applicationContext.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        PendingIntent pi = pending(action);
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
            }
        } catch (SecurityException e) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
            } catch (Throwable t) {
                FileLog.e(t);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void cancelAlarm(String action) {
        AlarmManager am = (AlarmManager) ApplicationLoader.applicationContext.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            try {
                am.cancel(pending(action));
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
    }

    private void updateNotification() {
        if (!running || !ExteraConfig.getSimNotify()) {
            return;
        }
        try {
            Context context = ApplicationLoader.applicationContext;
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(CHANNEL_ID, LocaleController.getString(R.string.WgSimTitle), NotificationManager.IMPORTANCE_LOW);
                channel.enableVibration(false);
                channel.enableLights(false);
                nm.createNotificationChannel(channel);
            }
            boolean onBreak = tracker != null && tracker.isOnBreak();
            String text = onBreak
                    ? LocaleController.getString(R.string.WgSimBreak)
                    : LocaleController.formatString(R.string.WgSimRemaining, ActivitySimulatorPolicy.formatRemaining(remainingSeconds()));
            Intent open = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
            if (open == null) {
                open = new Intent(Intent.ACTION_MAIN);
            }
            PendingIntent openPi = PendingIntent.getActivity(context, 8900 + account, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.msg_usersearch)
                    .setContentTitle(LocaleController.getString(R.string.WgSimTitle))
                    .setContentText(text)
                    .setOngoing(true)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setContentIntent(openPi)
                    .addAction(R.drawable.msg_cancel, LocaleController.getString(R.string.WgSimStop), pending(ACTION_STOP));
            nm.notify(NOTIFICATION_ID_BASE + account, b.build());
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void dismissNotification() {
        try {
            NotificationManager nm = (NotificationManager) ApplicationLoader.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(NOTIFICATION_ID_BASE + account);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void toast(String message) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                android.widget.Toast.makeText(ApplicationLoader.applicationContext, message, android.widget.Toast.LENGTH_SHORT).show();
            } catch (Throwable ignore) {
            }
        });
    }
}
