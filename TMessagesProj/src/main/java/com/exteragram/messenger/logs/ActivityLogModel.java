package com.exteragram.messenger.logs;

import java.util.List;

/** Pure Java model and session math for activity, typing, message, reaction, and self app usage logs. */
public final class ActivityLogModel {

    public static final int TRIGGER_ONLINE = 0;
    public static final int TRIGGER_TYPING = 1;
    public static final int TRIGGER_MESSAGE = 2;
    public static final int TRIGGER_REACTION = 3;
    public static final int TRIGGER_APP_OPEN = 4;

    public static final long TYPING_TIMEOUT_SEC = 6L;
    public static final long SESSION_STALE_SEC = 90L;
    public static final long REACTION_DURATION_SEC = 15L;
    public static final long FALLBACK_DURATION_SEC = 45L;

    public static final class ActivityEntry {
        public final long timeStart;
        public final long timeEnd;
        public final int triggerType;

        public ActivityEntry(long timeStart, long timeEnd, int triggerType) {
            this.timeStart = Math.max(0L, timeStart);
            this.timeEnd = Math.max(0L, timeEnd);
            this.triggerType = triggerType;
        }
    }

    private ActivityLogModel() {
    }

    public static boolean isSessionActive(int triggerType, long startSec, long lastActionSec, long nowSec) {
        if (startSec <= 0L || triggerType == TRIGGER_REACTION) {
            return false;
        }
        long action = Math.max(startSec, lastActionSec);
        if (triggerType == TRIGGER_TYPING) {
            return nowSec - action <= TYPING_TIMEOUT_SEC;
        }
        return nowSec - action <= SESSION_STALE_SEC;
    }

    public static long computeEntryDurationSeconds(ActivityEntry entry, boolean activeNow, long nowSec) {
        if (entry == null) {
            return 0L;
        }
        if (entry.triggerType == TRIGGER_REACTION) {
            return REACTION_DURATION_SEC;
        }
        if (activeNow && entry.timeStart > 0L) {
            return Math.max(1L, nowSec - entry.timeStart);
        }
        if (entry.timeEnd > entry.timeStart) {
            return entry.timeEnd - entry.timeStart;
        }
        return REACTION_DURATION_SEC;
    }

    public static long computeTodayTotalSeconds(
            List<ActivityEntry> entries,
            long dayStartSec,
            long activeStartSec,
            int activeTriggerType,
            boolean isActiveNow,
            long nowSec) {
        long total = 0L;
        boolean accountedActive = false;
        if (entries != null) {
            for (ActivityEntry entry : entries) {
                if (entry == null || entry.timeStart <= 0L) {
                    continue;
                }
                boolean matchesActive = isActiveNow && activeStartSec > 0L && entry.timeStart == activeStartSec;
                long end;
                if (matchesActive) {
                    end = nowSec;
                    accountedActive = true;
                } else if (entry.timeEnd > entry.timeStart) {
                    end = entry.timeEnd;
                } else {
                    end = entry.timeStart + (entry.triggerType == TRIGGER_REACTION ? REACTION_DURATION_SEC : FALLBACK_DURATION_SEC);
                }
                long effectiveStart = Math.max(entry.timeStart, dayStartSec);
                if (end > effectiveStart) {
                    total += (end - effectiveStart);
                }
            }
        }
        if (isActiveNow && !accountedActive && activeStartSec > 0L && activeTriggerType != TRIGGER_REACTION) {
            long effectiveStart = Math.max(activeStartSec, dayStartSec);
            if (nowSec > effectiveStart) {
                total += (nowSec - effectiveStart);
            }
        }
        return total;
    }

    public static int countTodaySessions(List<ActivityEntry> entries, long dayStartSec, boolean isActiveFirst, long nowSec) {
        if (entries == null || entries.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < entries.size(); i++) {
            ActivityEntry entry = entries.get(i);
            if (entry == null || entry.timeStart <= 0L) {
                continue;
            }
            long sessionEnd = (i == 0 && isActiveFirst) ? nowSec : entry.timeEnd;
            if (sessionEnd <= entry.timeStart) {
                sessionEnd = entry.timeStart + REACTION_DURATION_SEC;
            }
            if (sessionEnd > dayStartSec) {
                count++;
            }
        }
        return count;
    }

    public static String formatDurationMinutes(long seconds, String zeroLabel, String hourUnit, String minUnit) {
        if (seconds <= 0L) {
            return zeroLabel;
        }
        long minutes = seconds / 60L;
        long hours = minutes / 60L;
        long remMinutes = minutes % 60L;
        if (hours > 0L) {
            return hours + " " + hourUnit + " " + remMinutes + " " + minUnit;
        }
        return Math.max(1L, minutes) + " " + minUnit;
    }

    public static String formatSessionDuration(long seconds, String zeroLabel, String hourUnit, String minUnit, String secUnit) {
        if (seconds < 60L) {
            return Math.max(1L, seconds) + " " + secUnit;
        }
        return formatDurationMinutes(seconds, zeroLabel, hourUnit, minUnit);
    }
}
