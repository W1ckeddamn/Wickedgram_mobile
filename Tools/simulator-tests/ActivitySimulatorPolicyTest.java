import com.exteragram.messenger.simulator.ActivitySimulatorPolicy;
import com.exteragram.messenger.simulator.ActivitySimulatorPolicy.*;

import java.util.Calendar;
import java.util.TimeZone;

public class ActivitySimulatorPolicyTest {
    private static void check(boolean c, String m) {
        if (!c) throw new AssertionError(m);
    }

    private static long at(TimeZone z, int y, int mo, int d, int h, int mi, int s) {
        Calendar c = Calendar.getInstance(z);
        c.clear();
        c.set(y, mo, d, h, mi, s);
        return c.getTimeInMillis();
    }

    public static void main(String[] args) {
        check(ActivitySimulatorPolicy.sanitizeDuration(0) == 60, "zero duration");
        check(ActivitySimulatorPolicy.sanitizeDuration(-5) == 60, "negative duration");
        check(ActivitySimulatorPolicy.sanitizeDuration(99999) == 1440, "cap duration");
        check(ActivitySimulatorPolicy.sanitizeDuration(30) == 30, "keep duration");
        check(ActivitySimulatorPolicy.sanitizeHour(25) == 23 && ActivitySimulatorPolicy.sanitizeHour(-1) == 0, "hour");
        check(ActivitySimulatorPolicy.sanitizeMinute(99) == 59, "minute");
        check(ActivitySimulatorPolicy.sanitizeRepeat(7) == 0 && ActivitySimulatorPolicy.sanitizeRepeat(1) == 1, "repeat");
        check(ActivitySimulatorPolicy.durationIndex(120) == 3 && ActivitySimulatorPolicy.durationIndex(7) == -1, "index");

        TimeZone z = TimeZone.getTimeZone("UTC");
        long now = at(z, 2026, Calendar.JUNE, 10, 12, 0, 0);
        check(ActivitySimulatorPolicy.nextTrigger(now, 13, 30, z) == at(z, 2026, Calendar.JUNE, 10, 13, 30, 0), "later today");
        check(ActivitySimulatorPolicy.nextTrigger(now, 9, 0, z) == at(z, 2026, Calendar.JUNE, 11, 9, 0, 0), "tomorrow");
        check(ActivitySimulatorPolicy.nextTrigger(now, 12, 0, z) == at(z, 2026, Calendar.JUNE, 11, 12, 0, 0), "same minute rolls over");
        check(ActivitySimulatorPolicy.nextTrigger(now + 500, 12, 0, z) == at(z, 2026, Calendar.JUNE, 11, 12, 0, 0), "margin");
        check(ActivitySimulatorPolicy.nextTrigger(at(z, 2026, Calendar.DECEMBER, 31, 23, 59, 30), 0, 5, z)
                == at(z, 2027, Calendar.JANUARY, 1, 0, 5, 0), "year rollover");

        check(ActivitySimulatorPolicy.remainingSeconds(false, 5000, 0) == 0, "not running");
        check(ActivitySimulatorPolicy.remainingSeconds(true, 5000, 0) == 5, "remaining");
        check(ActivitySimulatorPolicy.remainingSeconds(true, 1000, 5000) == 0, "past end");

        check(ActivitySimulatorPolicy.afterNaturalFinish(false, 1) == AfterFinish.NOTHING, "no schedule");
        check(ActivitySimulatorPolicy.afterNaturalFinish(true, 0) == AfterFinish.DISABLE_SCHEDULE, "once");
        check(ActivitySimulatorPolicy.afterNaturalFinish(true, 1) == AfterFinish.RESCHEDULE, "daily");

        check(ActivitySimulatorPolicy.restore(false, 9999, 1) == Restore.NONE, "not saved");
        check(ActivitySimulatorPolicy.restore(true, 9999, 1) == Restore.RESUME, "resume");
        check(ActivitySimulatorPolicy.restore(true, 1, 9999) == Restore.EXPIRE, "expire");
        check(ActivitySimulatorPolicy.restore(true, 5, 5) == Restore.EXPIRE, "end is exclusive");

        check(ActivitySimulatorPolicy.formatRemaining(65).equals("01:05"), "mm:ss");
        check(ActivitySimulatorPolicy.formatRemaining(3725).equals("01:02:05"), "hh:mm:ss");
        check(ActivitySimulatorPolicy.formatTime(7, 5).equals("07:05"), "time");

        BreakTracker t = new BreakTracker(0);
        check(t.tick(60_000, true) == Presence.ONLINE && !t.isOnBreak(), "early online");
        long breakStart = ActivitySimulatorPolicy.BREAK_AFTER_MS;
        check(t.tick(breakStart, true) == Presence.OFFLINE && t.isOnBreak(), "break starts");
        check(t.tick(breakStart + 50_000, true) == Presence.OFFLINE, "still on break");
        long resume = breakStart + ActivitySimulatorPolicy.BREAK_LENGTH_MS;
        check(t.tick(resume, true) == Presence.ONLINE && !t.isOnBreak(), "break ends");
        check(t.tick(resume + 60_000, true) == Presence.ONLINE, "no second break soon");
        BreakTracker off = new BreakTracker(0);
        check(off.tick(10 * ActivitySimulatorPolicy.BREAK_AFTER_MS, false) == Presence.ONLINE, "breaks disabled");
        System.out.println("ActivitySimulatorPolicyTest OK");
    }
}
