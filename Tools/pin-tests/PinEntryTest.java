import com.exteragram.messenger.security.PinEntryPolicy;

public class PinEntryTest {
    public static void main(String[] args) {
        for (int expected = 4; expected <= 16; expected++) {
            for (int entered = 0; entered <= 17; entered++) {
                assert PinEntryPolicy.complete(true, expected, entered) == (entered == expected);
            }
        }
        assert !PinEntryPolicy.complete(false, 4, 0);
        assert PinEntryPolicy.complete(false, 4, 8);
        System.out.println("PIN entry length checks passed");
    }
}
