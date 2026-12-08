import com.exteragram.messenger.ghost.GhostOverrides;
import com.exteragram.messenger.ghost.GhostPolicy;

import java.util.Map;

public class GhostPolicyTest {
    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        for (int a : new int[]{3, 4, 5, 8, 9}) check(GhostPolicy.isUploadAction(a), "upload " + a);
        for (int a : new int[]{0, 1, 2, 6, 7, 10, 11, -1}) check(!GhostPolicy.isUploadAction(a), "not upload " + a);

        check(GhostPolicy.suppressTyping(true, false, 0), "typing off");
        check(!GhostPolicy.suppressTyping(false, false, 0), "typing normal");
        check(GhostPolicy.suppressTyping(false, true, 4), "upload photo hidden");
        check(!GhostPolicy.suppressTyping(false, true, 0), "typing kept when only upload hidden");

        check(GhostPolicy.suppressMediaRead(true, true), "media hidden");
        check(!GhostPolicy.suppressMediaRead(false, true), "media normal without ghost read");
        check(!GhostPolicy.suppressMediaRead(true, false), "media option off");

        check(GhostPolicy.readOnReply(true, true), "read on reply");
        check(!GhostPolicy.readOnReply(false, true), "no ghost no extra read");
        check(!GhostPolicy.readOnReply(true, false), "option off");

        check(GhostPolicy.showMarkAsRead(true, true), "mark visible");
        check(!GhostPolicy.showMarkAsRead(false, true), "mark hidden without ghost");

        check(GhostPolicy.offlineAfterSend(true, true, false), "offline after send");
        check(!GhostPolicy.offlineAfterSend(true, true, true), "simulator keeps online");
        check(!GhostPolicy.offlineAfterSend(false, true, false), "needs ghost online");

        check(!GhostPolicy.storiesAnonymous(GhostPolicy.STORIES_OFF, true), "off ignores session");
        check(GhostPolicy.storiesAnonymous(GhostPolicy.STORIES_ALWAYS, false), "always");
        check(GhostPolicy.storiesAnonymous(GhostPolicy.STORIES_PROMPT, true), "prompt yes");
        check(!GhostPolicy.storiesAnonymous(GhostPolicy.STORIES_PROMPT, false), "prompt no");

        check(GhostPolicy.masterActive(true, true, true), "master on");
        check(!GhostPolicy.masterActive(true, false, true), "master partial");

        check(GhostPolicy.normalizeStoriesMode(7) == GhostPolicy.STORIES_OFF, "bad mode");
        check(GhostPolicy.normalizeStoriesMode(2) == GhostPolicy.STORIES_PROMPT, "prompt kept");
        check(GhostOverrides.resolve(false, GhostOverrides.FORCE_HIDDEN), "forced hidden");
        check(!GhostOverrides.resolve(true, GhostOverrides.FORCE_VISIBLE), "forced visible");
        check(GhostOverrides.resolve(true, 0) && !GhostOverrides.resolve(false, 0), "follows global");
        check(GhostOverrides.sanitize(9) == 0 && GhostOverrides.sanitize(2) == 2, "sanitize override");

        Map<Long, int[]> m = GhostOverrides.parse("", 7);
        check(m.isEmpty(), "empty parse");
        GhostOverrides.put(m, 100, GhostOverrides.KIND_READ, GhostOverrides.FORCE_HIDDEN);
        GhostOverrides.put(m, -200, GhostOverrides.KIND_TYPING, GhostOverrides.FORCE_VISIBLE);
        check(GhostOverrides.get(m, 100, 0) == 1 && GhostOverrides.get(m, 100, 1) == 0, "per kind");
        String raw = GhostOverrides.serialize("", 7, m);
        check(raw.equals("7:-200=02,100=10"), "serialized " + raw);
        String two = GhostOverrides.serialize(raw, 8, GhostOverrides.parse("", 8));
        check(two.equals(raw), "other owner untouched");
        Map<Long, int[]> other = GhostOverrides.parse(raw, 8);
        check(other.isEmpty(), "accounts isolated");
        GhostOverrides.put(other, 100, 0, 2);
        String both = GhostOverrides.serialize(raw, 8, other);
        check(GhostOverrides.get(GhostOverrides.parse(both, 7), 100, 0) == 1, "owner 7 keeps its choice");
        check(GhostOverrides.get(GhostOverrides.parse(both, 8), 100, 0) == 2, "owner 8 own choice");
        GhostOverrides.put(m, 100, 0, 0);
        check(!m.containsKey(100L), "entry removed when back to default");
        check(GhostOverrides.serialize(raw, 7, new java.util.TreeMap<>()).isEmpty(), "owner cleared");
        check(GhostOverrides.parse("7:5=1x,junk;x:1=11;7:6=12", 7).size() == 1, "damaged entries dropped");
        check(GhostOverrides.get(GhostOverrides.parse("7:6=12", 7), 6, 1) == 2, "typing visible read back");
        System.out.println("GhostPolicyTest OK");
    }
}
