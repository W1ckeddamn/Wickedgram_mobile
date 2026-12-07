import com.exteragram.messenger.vault.StealthAccessPolicy;

public final class StealthAccessTest {
    private static int checks;

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    public static void main(String[] args) {
        check(StealthAccessPolicy.isValidPin("1234"), "4 digits valid");
        check(StealthAccessPolicy.isValidPin("1234567890123456"), "16 digits valid");
        check(!StealthAccessPolicy.isValidPin("123"), "3 digits rejected");
        check(!StealthAccessPolicy.isValidPin("12345678901234567"), "17 digits rejected");
        check(!StealthAccessPolicy.isValidPin("12a4"), "letters rejected");
        check(!StealthAccessPolicy.isValidPin("12 4"), "space rejected");
        check(!StealthAccessPolicy.isValidPin(null), "null rejected");
        check(!StealthAccessPolicy.isValidPin("١٢٣٤"), "non-ASCII digits rejected");

        byte[] salt = StealthAccessPolicy.newSalt();
        byte[] other = StealthAccessPolicy.newSalt();
        byte[] hash = StealthAccessPolicy.hash("4821", salt);
        check(hash.length == 32, "256-bit hash");
        check(StealthAccessPolicy.verify("4821", salt, hash), "correct pin verifies");
        check(!StealthAccessPolicy.verify("4822", salt, hash), "wrong pin rejected");
        check(!StealthAccessPolicy.verify("4821", other, hash), "other salt rejected");
        check(!StealthAccessPolicy.verify("48", salt, hash), "malformed pin rejected without hashing");
        check(!java.util.Arrays.equals(hash, StealthAccessPolicy.hash("4821", other)), "salt changes hash");

        byte[] round = StealthAccessPolicy.fromHex(StealthAccessPolicy.toHex(hash));
        check(java.util.Arrays.equals(hash, round), "hex round trip");
        check(StealthAccessPolicy.fromHex("zz") == null, "bad hex rejected");
        check(StealthAccessPolicy.fromHex("abc") == null, "odd hex rejected");
        check(StealthAccessPolicy.fromHex(null) == null, "null hex rejected");

        check(StealthAccessPolicy.lockoutMillis(0) == 0, "no lockout at 0");
        check(StealthAccessPolicy.lockoutMillis(2) == 0, "no lockout before third failure");
        check(StealthAccessPolicy.lockoutMillis(3) == 30_000L, "30s at third failure");
        check(StealthAccessPolicy.lockoutMillis(4) == 60_000L, "doubles");
        check(StealthAccessPolicy.lockoutMillis(5) == 120_000L, "doubles again");
        check(StealthAccessPolicy.lockoutMillis(100) == 15 * 60_000L, "capped at 15 min");

        check(StealthAccessPolicy.remainingMillis(3, 1_000L, 11_000L) == 20_000L, "remaining counts down");
        check(StealthAccessPolicy.remainingMillis(3, 1_000L, 40_000L) == 0L, "expired lockout is zero");
        check(StealthAccessPolicy.remainingMillis(3, 50_000L, 10_000L) == 30_000L, "clock rollback keeps full wait");
        check(StealthAccessPolicy.remainingMillis(2, 0L, 0L) == 0L, "no lockout means no wait");

        System.out.println("Stealth access policy: " + checks + " assertions passed");
    }
}
