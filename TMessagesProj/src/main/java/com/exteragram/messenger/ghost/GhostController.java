package com.exteragram.messenger.ghost;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.UserConfig;

import java.util.Map;

/** Runtime state and the master switch of Ghost Mode (PRIV09, PRIV11). */
public final class GhostController {

    /** Choice made for the story viewer that is open now (only used in the "ask" mode). */
    public static volatile boolean storySessionAnonymous;

    private GhostController() {
    }

    private static String cachedRaw;
    private static long cachedOwner;
    private static Map<Long, int[]> cachedMap;

    private static synchronized Map<Long, int[]> overrides(long owner) {
        String raw = ExteraConfig.getGhostChats();
        if (cachedMap == null || cachedOwner != owner || !raw.equals(cachedRaw)) {
            cachedMap = GhostOverrides.parse(raw, owner);
            cachedRaw = raw;
            cachedOwner = owner;
        }
        return cachedMap;
    }

    private static long owner(int account) {
        return UserConfig.getInstance(account).getClientUserId();
    }

    public static int getOverride(int account, long dialogId, int kind) {
        return GhostOverrides.get(overrides(owner(account)), dialogId, kind);
    }

    public static synchronized void setOverride(int account, long dialogId, int kind, int value) {
        long owner = owner(account);
        Map<Long, int[]> map = new java.util.TreeMap<>(overrides(owner));
        GhostOverrides.put(map, dialogId, kind, value);
        ExteraConfig.setGhostChats(GhostOverrides.serialize(ExteraConfig.getGhostChats(), owner, map));
    }

    /** PRIV01: read receipts are not sent for this chat. */
    public static boolean hideRead(int account, long dialogId) {
        return GhostOverrides.resolve(ExteraConfig.getGhostRead(), getOverride(account, dialogId, GhostOverrides.KIND_READ));
    }

    /** PRIV05: chat actions are not sent for this chat. */
    public static boolean hideTyping(int account, long dialogId) {
        return GhostOverrides.resolve(ExteraConfig.getGhostTyping(), getOverride(account, dialogId, GhostOverrides.KIND_TYPING));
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
