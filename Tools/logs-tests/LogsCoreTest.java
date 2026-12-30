import com.exteragram.messenger.logs.ActivityLogModel;
import com.exteragram.messenger.logs.ActivityLogModel.ActivityEntry;
import com.exteragram.messenger.logs.LogRetentionPolicy;
import com.exteragram.messenger.logs.LogsCodec;
import com.exteragram.messenger.logs.LogsCodec.ReadParticipantRecord;
import com.exteragram.messenger.logs.ProfileChangeModel;
import com.exteragram.messenger.logs.ProfileChangeModel.ProfileChangeEntry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;

public final class LogsCoreTest {

    private static int checks = 0;

    public static void main(String[] args) {
        testActivitySessionAndDurations();
        testProfileChangeDiff();
        testRealNameAndReadDatesCodec();
        testRetention();
        System.out.println("Logs core: " + checks + " behavioral assertions passed");
    }

    private static void testRetention() {
        check(LogRetentionPolicy.cutoffSeconds(100L * 86_400L, 90), 10L * 86_400L, "90 days cutoff");
        check(LogRetentionPolicy.cutoffSeconds(100L * 86_400L, LogRetentionPolicy.FOREVER), 0L, "Forever removes nothing");
        check(LogRetentionPolicy.cutoffSeconds(100L * 86_400L, LogRetentionPolicy.UNDECIDED), 0L, "Undecided removes nothing");
        check(LogRetentionPolicy.cutoffSeconds(86_400L, 90), 0L, "Wrong clock removes nothing");
    }

    private static void testActivitySessionAndDurations() {
        check(ActivityLogModel.isSessionActive(ActivityLogModel.TRIGGER_REACTION, 1000L, 1000L, 1001L), false, "Reaction is instant event");
        check(ActivityLogModel.isSessionActive(ActivityLogModel.TRIGGER_TYPING, 1000L, 1002L, 1008L), true, "Typing active within 6s");
        check(ActivityLogModel.isSessionActive(ActivityLogModel.TRIGGER_TYPING, 1000L, 1002L, 1009L), false, "Typing expires after 6s");
        check(ActivityLogModel.isSessionActive(ActivityLogModel.TRIGGER_ONLINE, 1000L, 1050L, 1140L), true, "Online active within 90s");
        check(ActivityLogModel.isSessionActive(ActivityLogModel.TRIGGER_ONLINE, 1000L, 1050L, 1141L), false, "Online expires after 90s");

        long dayStart = 2000L;
        // Closed session overlapping midnight [1900..2100] -> 100s today
        // Unclosed DB row matching active session [2500..0] with now=2620 -> 120s today (NOT double-counted!)
        List<ActivityEntry> entries = Arrays.asList(
                new ActivityEntry(2500L, 0L, ActivityLogModel.TRIGGER_ONLINE),
                new ActivityEntry(1900L, 2100L, ActivityLogModel.TRIGGER_ONLINE)
        );
        List<long[]> today = ActivityLogModel.mergedSegments(entries, dayStart, dayStart + 86_400L, 2500L, 2620L);
        check(ActivityLogModel.totalSeconds(today), 220L, "Today total clips midnight and avoids active double-count");
        check(today.size(), 2, "Both overlapping midnight & active count today");
        check(ActivityLogModel.totalSeconds(ActivityLogModel.mergedSegments(entries, 0L, dayStart, 2500L, 2620L)), 100L, "Part before midnight belongs to yesterday");
        check(ActivityLogModel.totalSeconds(ActivityLogModel.mergedSegments(new ArrayList<>(), dayStart, 9000L, 2500L, 2620L)), 120L, "Open session missing in the log still counts");
        List<ActivityEntry> overlapping = Arrays.asList(
                new ActivityEntry(3050L, 3070L, ActivityLogModel.TRIGGER_TYPING),
                new ActivityEntry(3000L, 3100L, ActivityLogModel.TRIGGER_ONLINE));
        check(ActivityLogModel.totalSeconds(ActivityLogModel.mergedSegments(overlapping, 0L, 9000L, 0L, 9000L)), 100L, "Typing while online counts once");

        check(ActivityLogModel.formatDurationMinutes(0L, "0m", "h", "m"), "0m", "Zero duration");
        check(ActivityLogModel.formatDurationMinutes(3900L, "0m", "h", "m"), "1 h 5 m", "Hours + minutes format");
        check(ActivityLogModel.formatSessionDuration(15L, "0m", "h", "m", "s"), "15 s", "Short seconds format");
    }

    private static void testProfileChangeDiff() {
        List<ProfileChangeEntry> basic = ProfileChangeModel.diffBasicFields(
                "Alice ", "Alice", "old_user", "new_user", "", "+123", 5000L);
        check(basic.size(), 2, "Trimmed identical name ignored, username & phone detected");
        check(basic.get(0).field, ProfileChangeModel.FIELD_USERNAME, "Username change field");
        check(basic.get(1).field, ProfileChangeModel.FIELD_PHONE, "Phone change field");

        List<ProfileChangeEntry> full = ProfileChangeModel.diffFullFields(
                "Bio 1", "Bio 2", "01.02", "01.02", 3, 5, 6000L);
        check(full.size(), 2, "Bio & gifts changes detected");
        check(full.get(0).field, ProfileChangeModel.FIELD_BIO, "Bio field");
        check(full.get(1).field, ProfileChangeModel.FIELD_GIFTS, "Gifts field");
        check(full.get(1).newValue, "5", "Gifts new value");
    }

    private static void testRealNameAndReadDatesCodec() {
        LinkedHashMap<Long, String> map = new LinkedHashMap<>(16, 0.75f, true);
        map.put(1L, LogsCodec.formatFullName("John", "Doe"));
        map.put(2L, LogsCodec.formatFullName("Jane", ""));
        map.put(3L, LogsCodec.formatFullName("", "Smith"));
        LogsCodec.trimLruToMax(map, 2);
        check(map.size(), 2, "LRU trims oldest entry");
        check(map.containsKey(1L), false, "Oldest entry evicted");
        check(map.get(2L), "Jane", "Second entry retained");

        String serialized = LogsCodec.serializeRealNameMap(map);
        LinkedHashMap<Long, String> reparsed = LogsCodec.parseRealNameMap(serialized, 10);
        check(reparsed.size(), 2, "Roundtrip real name map size");
        check(reparsed.get(3L), "Smith", "Roundtrip real name value");

        List<ReadParticipantRecord> peers = Arrays.asList(
                new ReadParticipantRecord(101L, 1700000100),
                new ReadParticipantRecord(-202L, 0)
        );
        ArrayList<ReadParticipantRecord> decodedPeers = LogsCodec.parseGroupReadDates(
                LogsCodec.serializeGroupReadDates(peers));
        check(decodedPeers.size(), 2, "Roundtrip group read dates size");
        check(decodedPeers.get(0).date, 1700000100, "Group read date preserved");
        check(decodedPeers.get(1).userId, -202L, "Group chat peer ID preserved");
    }

    private static void check(Object actual, Object expected, String msg) {
        if (actual == null ? expected != null : !actual.equals(expected)) {
            throw new AssertionError(msg + ": expected=[" + expected + "] actual=[" + actual + "]");
        }
        checks++;
    }
}
