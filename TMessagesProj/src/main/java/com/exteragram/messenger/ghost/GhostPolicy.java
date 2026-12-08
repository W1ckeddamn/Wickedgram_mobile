package com.exteragram.messenger.ghost;

/**
 * Android-free rules for Ghost Mode (PRIV01-PRIV09, PRIV11): which outgoing signals are suppressed.
 * Callers pass the current settings, so the rules stay testable on a plain JVM.
 */
public final class GhostPolicy {

    public static final int STORIES_OFF = 0;
    public static final int STORIES_ALWAYS = 1;
    public static final int STORIES_PROMPT = 2;

    /** Action ids of {@code MessagesController.sendTyping} that report an upload in progress. */
    private static final int[] UPLOAD_ACTIONS = {3, 4, 5, 8, 9};

    private GhostPolicy() {
    }

    public static boolean isUploadAction(int action) {
        for (int id : UPLOAD_ACTIONS) {
            if (id == action) {
                return true;
            }
        }
        return false;
    }

    /** PRIV05/PRIV06: true when the chat action must not be sent to the server. */
    public static boolean suppressTyping(boolean ghostTyping, boolean ghostUpload, int action) {
        return ghostTyping || (ghostUpload && isUploadAction(action));
    }

    /** PRIV01: no read acknowledgement is sent for incoming text. */
    public static boolean suppressRead(boolean ghostRead) {
        return ghostRead;
    }

    /** PRIV03: listened/viewed media is not reported, only while read receipts are suppressed. */
    public static boolean suppressMediaRead(boolean ghostRead, boolean ghostMedia) {
        return ghostRead && ghostMedia;
    }

    /** PRIV02: sending a message marks the chat read on the server, as the other side sees the reply anyway. */
    public static boolean readOnReply(boolean ghostRead, boolean ghostReadOnReply) {
        return ghostRead && ghostReadOnReply;
    }

    /** PRIV04: the manual "mark as read" entry appears only while reads are hidden. */
    public static boolean showMarkAsRead(boolean ghostRead, boolean showOption) {
        return ghostRead && showOption;
    }

    /** PRIV07: the periodic online status is not sent. */
    public static boolean suppressOnline(boolean ghostOnline) {
        return ghostOnline;
    }

    /** PRIV07: after a send the client goes straight back to offline. */
    public static boolean offlineAfterSend(boolean ghostOnline, boolean offlineAfterSend, boolean simulatorActive) {
        return ghostOnline && offlineAfterSend && !simulatorActive;
    }

    /** PRIV08: the "seen at" row of the message menu is hidden. */
    public static boolean hideReadDate(boolean ghostHideReadDate) {
        return ghostHideReadDate;
    }

    /** PRIV09: whether stories opened now are viewed anonymously. */
    public static boolean storiesAnonymous(int mode, boolean sessionChoice) {
        if (mode == STORIES_ALWAYS) {
            return true;
        }
        return mode == STORIES_PROMPT && sessionChoice;
    }

    /** PRIV11: the master switch is "on" only when every channel is suppressed. */
    public static boolean masterActive(boolean read, boolean typing, boolean online) {
        return read && typing && online;
    }

    public static int normalizeStoriesMode(int mode) {
        return mode == STORIES_ALWAYS || mode == STORIES_PROMPT ? mode : STORIES_OFF;
    }
}
