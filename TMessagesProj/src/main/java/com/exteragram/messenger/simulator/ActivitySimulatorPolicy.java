package com.exteragram.messenger.simulator;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Android-free rules of the activity simulator (BG01-BG04): the schedule, micro breaks and what to do
 * with a saved session after a restart. {@code ActivitySimulator} owns alarms, notifications and requests.
 */
public final class ActivitySimulatorPolicy {

    public static final int[] DURATION_MINUTES = {15, 30, 60, 120, 240, 480};
    public static final int DEFAULT_DURATION = 60;
    public static final int MAX_DURATION = 24 * 60;
    public static final long PING_INTERVAL_MS = 50_000L;
    public static final long BREAK_AFTER_MS = 15 * 60_000L;
    public static final long BREAK_LENGTH_MS = 90_000L;

    public static final int REPEAT_ONCE = 0;
    public static final int REPEAT_DAILY = 1;

    public enum Presence {ONLINE, OFFLINE}

    public enum AfterFinish {NOTHING, DISABLE_SCHEDULE, RESCHEDULE}

    public enum Restore {NONE, RESUME, EXPIRE}

    private ActivitySimulatorPolicy() {
    }

    public static int sanitizeDuration(int minutes) {
        if (minutes <= 0) {
            return DEFAULT_DURATION;
        }
        return Math.min(minutes, MAX_DURATION);
    }

    public static int sanitizeHour(int hour) {
        return Math.max(0, Math.min(23, hour));
    }

    public static int sanitizeMinute(int minute) {
        return Math.max(0, Math.min(59, minute));
    }

    public static int sanitizeRepeat(int repeat) {
        return repeat == REPEAT_DAILY ? REPEAT_DAILY : REPEAT_ONCE;
    }

    public static int durationIndex(int minutes) {
        for (int i = 0; i < DURATION_MINUTES.length; i++) {
            if (DURATION_MINUTES[i] == minutes) {
                return i;
            }
        }
        return -1;
    }

    /** The next wall-clock moment at hour:minute strictly after {@code nowMs} (one second margin). */
    public static long nextTrigger(long nowMs, int hour, int minute, TimeZone zone) {
        Calendar cal = Calendar.getInstance(zone, Locale.US);
        cal.setTimeInMillis(nowMs);
        cal.set(Calendar.HOUR_OF_DAY, sanitizeHour(hour));
        cal.set(Calendar.MINUTE, sanitizeMinute(minute));
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= nowMs + 1000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return cal.getTimeInMillis();
    }

    public static long remainingSeconds(boolean running, long endMs, long nowMs) {
        return running ? Math.max(0L, (endMs - nowMs) / 1000L) : 0L;
    }

    public static AfterFinish afterNaturalFinish(boolean scheduleEnabled, int repeat) {
        if (!scheduleEnabled) {
            return AfterFinish.NOTHING;
        }
        return sanitizeRepeat(repeat) == REPEAT_DAILY ? AfterFinish.RESCHEDULE : AfterFinish.DISABLE_SCHEDULE;
    }

    /** What to do with a session saved before the process died or the device rebooted. */
    public static Restore restore(boolean savedActive, long savedEndMs, long nowMs) {
        if (!savedActive) {
            return Restore.NONE;
        }
        return savedEndMs > nowMs ? Restore.RESUME : Restore.EXPIRE;
    }

    public static String formatRemaining(long seconds) {
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        return hours > 0
                ? String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, secs)
                : String.format(Locale.US, "%02d:%02d", minutes, secs);
    }

    public static String formatTime(int hour, int minute) {
        return String.format(Locale.US, "%02d:%02d", sanitizeHour(hour), sanitizeMinute(minute));
    }

    /** Tracks short offline pauses so a long session does not look like a bot. */
    public static final class BreakTracker {
        private boolean onBreak;
        private long breakEndMs;
        private long lastBreakMs;

        public BreakTracker(long startMs) {
            lastBreakMs = startMs;
        }

        public boolean isOnBreak() {
            return onBreak;
        }

        public Presence tick(long nowMs, boolean enabled) {
            if (onBreak) {
                if (nowMs >= breakEndMs) {
                    onBreak = false;
                    lastBreakMs = nowMs;
                    return Presence.ONLINE;
                }
                return Presence.OFFLINE;
            }
            if (enabled && nowMs - lastBreakMs >= BREAK_AFTER_MS) {
                onBreak = true;
                breakEndMs = nowMs + BREAK_LENGTH_MS;
                return Presence.OFFLINE;
            }
            return Presence.ONLINE;
        }
    }
}
