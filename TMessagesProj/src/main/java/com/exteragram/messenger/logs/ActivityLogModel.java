package com.exteragram.messenger.logs;

import java.util.ArrayList;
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

    /**
     * Activity inside [from, to) as sorted, non-overlapping {start, end} pairs, so typing while online counts once.
     *
     * @param activeStart start of the session that is still open, or 0
     */
    public static List<long[]> mergedSegments(List<ActivityEntry> entries, long from, long to, long activeStart, long nowSec) {
        List<long[]> all = new ArrayList<>();
        boolean activeFound = false;
        for (ActivityEntry entry : entries) {
            if (entry == null || entry.timeStart <= 0L) {
                continue;
            }
            long end;
            if (activeStart > 0L && entry.timeStart == activeStart) {
                activeFound = true;
                end = nowSec;
            } else if (entry.timeEnd > entry.timeStart) {
                end = entry.timeEnd;
            } else {
                end = entry.timeStart + (entry.triggerType == TRIGGER_REACTION ? REACTION_DURATION_SEC : FALLBACK_DURATION_SEC);
            }
            addClipped(all, entry.timeStart, end, from, to);
        }
        if (activeStart > 0L && !activeFound) {
            addClipped(all, activeStart, nowSec, from, to);
        }
        all.sort((a, b) -> Long.compare(a[0], b[0]));
        List<long[]> merged = new ArrayList<>();
        for (long[] segment : all) {
            long[] last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
            if (last != null && segment[0] <= last[1]) {
                last[1] = Math.max(last[1], segment[1]);
            } else {
                merged.add(segment);
            }
        }
        return merged;
    }

    private static void addClipped(List<long[]> out, long start, long end, long from, long to) {
        start = Math.max(start, from);
        end = Math.min(end, to);
        if (end > start) {
            out.add(new long[]{start, end});
        }
    }

    public static long totalSeconds(List<long[]> segments) {
        long total = 0L;
        for (long[] segment : segments) {
            total += segment[1] - segment[0];
        }
        return total;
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
