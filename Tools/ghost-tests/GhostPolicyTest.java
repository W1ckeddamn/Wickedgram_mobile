import com.exteragram.messenger.ghost.GhostPolicy;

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
        System.out.println("GhostPolicyTest OK");
    }
}
