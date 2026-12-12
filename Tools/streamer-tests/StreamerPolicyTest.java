import com.exteragram.messenger.streamer.StreamerPolicy;

public class StreamerPolicyTest {
    private static void check(boolean c, String m) {
        if (!c) throw new AssertionError(m);
    }

    public static void main(String[] args) {
        check(StreamerPolicy.fakeName(null).equals("Streamer"), "null name");
        check(StreamerPolicy.fakeName("   ").equals("Streamer"), "blank name");
        check(StreamerPolicy.fakeName("  Neo ").equals("Neo"), "trim");
        check(StreamerPolicy.fakeName("x".repeat(100)).length() == 32, "cap");

        String masked = StreamerPolicy.maskPhone("+7 912 345 67 89");
        check(masked.equals("+• ••• ••• •• ••"), "masked: " + masked);
        check(StreamerPolicy.maskPhone("79123456789").equals("•••••••••••"), "no plus");
        check(StreamerPolicy.maskPhone("").equals(""), "empty phone");
        check(StreamerPolicy.maskPhone(null) == null, "null phone");

        check(StreamerPolicy.maskUsername("@durov").equals("@•••••"), "username");
        check(StreamerPolicy.maskUsername("durov").equals("•••••"), "username without at");
        check(StreamerPolicy.maskUsername("@").equals("@"), "bare at");
        check(StreamerPolicy.maskUsername(null) == null, "null username");

        check(StreamerPolicy.active(true, true) && !StreamerPolicy.active(false, true) && !StreamerPolicy.active(true, false), "active");
        check(StreamerPolicy.needsConfirmation(true, true) && !StreamerPolicy.needsConfirmation(false, true), "guard");
        boolean hideAccounts = StreamerPolicy.active(true, true);
        check(!StreamerPolicy.canOpenAccountMenu(hideAccounts, false), "hidden account switcher");
        check(StreamerPolicy.canOpenAccountMenu(hideAccounts, true), "standalone actions can remain");
        check(StreamerPolicy.canOpenAccountMenu(StreamerPolicy.active(true, false), false), "account masking opted out");
        check(StreamerPolicy.canOpenAccountMenu(StreamerPolicy.active(false, true), false), "inactive or masked Streamer");
        check(StreamerPolicy.PREVIEW_MASK.length() == 16, "preview mask");
        System.out.println("StreamerPolicyTest OK");
    }
}
