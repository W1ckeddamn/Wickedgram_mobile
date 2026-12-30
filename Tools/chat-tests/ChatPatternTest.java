import com.exteragram.messenger.utils.chats.ChatPattern;
import com.exteragram.messenger.player.MusicSource;
import com.exteragram.messenger.utils.chats.BulkDeletePolicy;
import com.exteragram.messenger.utils.chats.ChatSendPolicy;
import java.util.List;

public class ChatPatternTest {
    private static List<String> tabs(boolean contacts, boolean music) {
        var tabs = new java.util.ArrayList<>(List.of("chats"));
        if (contacts) tabs.add("contacts");
        if (music) tabs.add("music");
        tabs.add("settings");
        tabs.add("profile");
        return tabs;
    }

    public static void main(String[] args) {
        for (String s : ChatPattern.EXAMPLES) assert ChatPattern.compile(s) != null;
        assert ChatPattern.compile("^привет").matcher("abc\nПривет").find();
        assert !ChatPattern.compile("(a+)+$").matcher("a".repeat(50000) + "!").find();
        assert ChatPattern.compile("[") == null;
        assert ChatPattern.compile("x".repeat(257)) == null;
        assert ChatPattern.presets("a\na\n[\nb").equals(List.of("a","b"));
        assert MusicSource.read(101, "") == 101;
        assert MusicSource.read(102, "-123") == -123;
        assert MusicSource.read(0, "123") == 0;
        assert MusicSource.read(101, "9999999999999999") == 101;
        assert !MusicSource.valid("0") && !MusicSource.valid("1.5");
        List<Boolean> flags = List.of(false, true);
        for (boolean contacts : flags) for (boolean music : flags) {
            for (boolean nextContacts : flags) for (boolean nextMusic : flags) {
                var old = tabs(contacts, music);
                var next = tabs(nextContacts, nextMusic);
                for (int i = 0; i < old.size(); i++) {
                    int expected = Math.max(0, next.indexOf(old.get(i)));
                    assert MusicSource.remapTab(i, contacts, music, nextContacts, nextMusic) == expected;
                }
            }
        }
        System.out.println("Music sources and tab transitions passed");
        System.out.println("Chat search, templates passed");
        bulkDelete();
        photoSize();
        chatChoices();
        System.out.println("Bulk deletion and photo size passed");
    }

    private static void bulkDelete() {
        assert BulkDeletePolicy.retryAfterSeconds("FLOOD_WAIT_7") == 7;
        assert BulkDeletePolicy.retryAfterSeconds("FLOOD_PREMIUM_WAIT_3") == 3;
        assert BulkDeletePolicy.retryAfterSeconds("FLOOD_WAIT_" + BulkDeletePolicy.MAX_WAIT_SECONDS) == BulkDeletePolicy.MAX_WAIT_SECONDS;
        for (String error : new String[]{null, "", "PEER_ID_INVALID", "FLOOD_WAIT_", "FLOOD_WAIT_x", "FLOOD_WAIT_-5", "FLOOD_WAIT_0", "FLOOD_WAIT_86400"}) {
            assert BulkDeletePolicy.retryAfterSeconds(error) == 0 : error;
        }
        assert BulkDeletePolicy.isOwn(true, 0, 10) && BulkDeletePolicy.isOwn(false, 10, 10);
        assert !BulkDeletePolicy.isOwn(false, 11, 10) : "a message of the other person must never be deleted";
        assert !BulkDeletePolicy.isOwn(false, 0, 0) && !BulkDeletePolicy.isOwn(true, 0, 0);
        assert BulkDeletePolicy.hasNextPage(100, 500, 0) && BulkDeletePolicy.hasNextPage(1, 499, 500);
        assert !BulkDeletePolicy.hasNextPage(0, 5, 0) && !BulkDeletePolicy.hasNextPage(5, 500, 500) && !BulkDeletePolicy.hasNextPage(5, 501, 500);
        assert BulkDeletePolicy.progress(5, 0) == 0f && BulkDeletePolicy.progress(5, 10) == 0.5f && BulkDeletePolicy.progress(12, 10) == 1f;
    }

    private static void chatChoices() {
        java.util.Map<String, Object> stored = new java.util.HashMap<>();
        assert ChatSendPolicy.encodeChatChoices(stored) == null;
        stored.put("silent_-1001234567890", 1);
        stored.put("photo_size_42", 3);
        stored.put("video_doc_42", 2);
        String raw = ChatSendPolicy.encodeChatChoices(stored);
        assert ChatSendPolicy.decodeChatChoices(raw).equals(stored) : raw;
        stored.put("something_else", "text");
        stored.put("silent_7", 0);
        assert raw.equals(ChatSendPolicy.encodeChatChoices(stored)) : "foreign and default values are not exported";
        for (String bad : new String[]{null, "", ";", "silent_42", "silent_42=", "silent_42=0", "silent_42=3", "video_doc_42=3", "photo_size_42=4", "silent_0=1",
                "silent_42=1;", "silent_42=1;silent_42=2", "silent_42=11", "silent_9999999999999999999=1", "other_42=1", "silent_x=1", raw + ";silent_=1"}) {
            assert ChatSendPolicy.decodeChatChoices(bad) == null : bad;
        }
    }

    private static void photoSize() {
        assert ChatSendPolicy.photoSize(ChatSendPolicy.PHOTO_DEFAULT, false, 1280) == 1280;
        assert ChatSendPolicy.photoSize(ChatSendPolicy.PHOTO_DEFAULT, true, 2560) == 2560;
        assert ChatSendPolicy.photoSize(ChatSendPolicy.PHOTO_DEFAULT, false, 3840) == 3840;
        assert ChatSendPolicy.photoSize(ChatSendPolicy.PHOTO_1280, false, 3840) == 1280;
        assert ChatSendPolicy.photoSize(ChatSendPolicy.PHOTO_1280, true, 3840) == 2560;
        assert ChatSendPolicy.photoSize(ChatSendPolicy.PHOTO_2560, false, 1280) == 2560;
        assert ChatSendPolicy.photoSize(ChatSendPolicy.PHOTO_3840, true, 2560) == 3840;
        assert ChatSendPolicy.photoSize(9, false, 1280) == 1280;
    }
}
