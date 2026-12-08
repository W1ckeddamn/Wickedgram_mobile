package com.exteragram.messenger.ghost;

import com.exteragram.messenger.ExteraConfig;

/** Runtime state and the master switch of Ghost Mode (PRIV09, PRIV11). */
public final class GhostController {

    /** Choice made for the story viewer that is open now (only used in the "ask" mode). */
    public static volatile boolean storySessionAnonymous;

    private GhostController() {
    }

    public static boolean isStoriesAnonymous() {
        return GhostPolicy.storiesAnonymous(GhostPolicy.normalizeStoriesMode(ExteraConfig.getGhostStories()), storySessionAnonymous);
    }

    public static boolean isMasterActive() {
        return GhostPolicy.masterActive(ExteraConfig.getGhostRead(), ExteraConfig.getGhostTyping(), ExteraConfig.getGhostOnline());
    }

    /** Flips read, typing and online together; returns the new state. */
    public static boolean toggleMaster() {
        boolean next = !isMasterActive();
        setMaster(next);
        return next;
    }

    public static void setMaster(boolean next) {
        ExteraConfig.setGhostRead(next);
        ExteraConfig.setGhostTyping(next);
        ExteraConfig.setGhostOnline(next);
    }
}
