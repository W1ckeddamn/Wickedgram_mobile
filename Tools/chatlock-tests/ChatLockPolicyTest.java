import com.exteragram.messenger.vault.ChatLockPolicy;

import java.util.Set;
import java.util.TreeSet;

public class ChatLockPolicyTest {

    private static int checks;

    private static void check(boolean condition, String name) {
        checks++;
        if (!condition) {
            throw new AssertionError(name);
        }
    }

    public static void main(String[] args) {
        // grace window
        check(!ChatLockPolicy.shouldAsk(false, 0, 0, 1000), "no secure lock never asks");
        check(ChatLockPolicy.shouldAsk(true, 0, 5000, 5001), "grace 0 always asks");
        check(ChatLockPolicy.shouldAsk(true, 60, 0, 5000), "never unlocked asks");
        check(!ChatLockPolicy.shouldAsk(true, 60, 10_000, 69_999), "inside grace does not ask");
        check(ChatLockPolicy.shouldAsk(true, 60, 10_000, 70_000), "grace end asks");
        check(ChatLockPolicy.shouldAsk(true, 60, 10_000, 5_000), "clock moved back asks");
        check(ChatLockPolicy.sanitizeGrace(300) == 300 && ChatLockPolicy.sanitizeGrace(7) == 0, "sanitize grace");
        check(ChatLockPolicy.graceIndex(900) == 3 && ChatLockPolicy.graceIndex(-1) == 0, "grace index");

        // which dialogs are locked
        Set<Long> locked = new TreeSet<>();
        locked.add(42L);
        check(ChatLockPolicy.isLocked(locked, false, false, 42L, false, 7L), "explicit chat");
        check(!ChatLockPolicy.isLocked(locked, false, false, 43L, false, 7L), "other chat open");
        check(ChatLockPolicy.isLocked(null, true, false, 99L, true, 7L), "secret section");
        check(!ChatLockPolicy.isLocked(null, true, false, 99L, false, 7L), "secret off for plain chat");
        check(ChatLockPolicy.isLocked(null, false, true, 7L, false, 7L), "saved messages");
        check(!ChatLockPolicy.isLocked(null, false, true, 7L, false, 0L), "unknown self never matches");
        check(!ChatLockPolicy.isLocked(locked, true, true, 0L, false, 7L), "dialog 0 never locked");

        // reset and import must ask while any lock is set
        check(!ChatLockPolicy.hasAnyLock("", false, false, false, false) && !ChatLockPolicy.hasAnyLock(null, false, false, false, false), "no locks");
        check(ChatLockPolicy.hasAnyLock("1:3", false, false, false, false), "single chat lock");
        check(ChatLockPolicy.hasAnyLock("", true, false, false, false) && ChatLockPolicy.hasAnyLock("", false, true, false, false)
                && ChatLockPolicy.hasAnyLock("", false, false, true, false) && ChatLockPolicy.hasAnyLock("", false, false, false, true), "section locks");

        // per-account storage
        String raw = ChatLockPolicy.serialize("", 1L, set(5L, 3L));
        check(raw.equals("1:3,5"), "serialize sorted: " + raw);
        raw = ChatLockPolicy.serialize(raw, 2L, set(-100L));
        check(raw.equals("1:3,5;2:-100"), "second account kept apart: " + raw);
        check(ChatLockPolicy.parse(raw, 1L).equals(set(3L, 5L)), "parse owner 1");
        check(ChatLockPolicy.parse(raw, 2L).equals(set(-100L)), "parse owner 2");
        check(ChatLockPolicy.parse(raw, 3L).isEmpty(), "unknown owner empty");
        raw = ChatLockPolicy.serialize(raw, 1L, set());
        check(raw.equals("2:-100"), "clearing owner keeps others: " + raw);
        check(ChatLockPolicy.parse("1:x,2;bad;:5;2:7", 2L).equals(set(7L)), "damaged blocks dropped");
        check(ChatLockPolicy.parse(null, 1L).isEmpty(), "null parse");

        System.out.println("ChatLockPolicyTest ok (" + checks + " checks)");
    }

    private static Set<Long> set(Long... ids) {
        Set<Long> s = new TreeSet<>();
        for (Long id : ids) {
            s.add(id);
        }
        return s;
    }
}
