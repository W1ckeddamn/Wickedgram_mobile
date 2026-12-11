import com.exteragram.messenger.utils.chats.ChatPattern;
import com.exteragram.messenger.player.MusicSource;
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
        assert ChatPattern.addresses("https://1.2.3.4:80/x [2001:db8::1] 1.2.3.4").equals(List.of("1.2.3.4","2001:db8::1"));
        assert ChatPattern.addresses("x1.2.3.4 999.1.2.3 01.2.3.4 1.2.3.4.net 12:23:45").isEmpty();
        assert ChatPattern.addresses("::1 and 127.0.0.1.").equals(List.of("::1","127.0.0.1"));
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
        System.out.println("Chat search, templates and IP parsing passed");
    }
}
