import com.exteragram.messenger.utils.chats.ChatPattern;
import java.util.List;

public class ChatPatternTest {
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
        System.out.println("Chat search, templates and IP parsing passed");
    }
}
