import com.exteragram.messenger.utils.chats.MessageMenuOrder;
import java.util.Arrays;
import java.util.List;

public class MessageMenuOrderTest {
    public static void main(String[] args) {
        List<String> defaults = List.of("a", "b", "c", "d");
        assert MessageMenuOrder.parse("", defaults).equals(defaults);
        assert MessageMenuOrder.parse(null, defaults).equals(defaults);
        assert MessageMenuOrder.parse("d,c,b,a", defaults).equals(List.of("d", "c", "b", "a"));
        assert MessageMenuOrder.parse("d,x,d,a", defaults).equals(List.of("d", "a", "b", "c")) : "unknown, repeated and missing names";
        assert MessageMenuOrder.parse("c,b", defaults).equals(List.of("a", "c", "d", "b"));
        assert MessageMenuOrder.encode(defaults, defaults).isEmpty();
        assert MessageMenuOrder.encode(List.of("b", "a", "c", "d"), defaults).equals("b,a,c,d");

        assert MessageMenuOrder.move(defaults, List.of("d", "a")).equals(List.of("d", "b", "c", "a")) : "hidden items keep places";
        assert MessageMenuOrder.move(defaults, List.of()).equals(defaults);

        assert MessageMenuOrder.isValid("") && MessageMenuOrder.isValid("reply,mark_read");
        for (String bad : new String[]{null, ",", "a,", "A", "a b", "a,".repeat(600) + "a"}) assert !MessageMenuOrder.isValid(bad) : bad;

        assert Arrays.equals(MessageMenuOrder.arrange(new int[]{-1, 5, 2, -1, 2, 0}), new int[]{0, 5, 2, 3, 4, 1}) : "fixed places and stable ties";
        assert MessageMenuOrder.arrange(new int[0]).length == 0;
        System.out.println("Message menu order passed");
    }
}
