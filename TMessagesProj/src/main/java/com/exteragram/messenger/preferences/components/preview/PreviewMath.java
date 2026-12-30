package com.exteragram.messenger.preferences.components.preview;

import java.util.Arrays;

/** Timing and layout of the settings previews. Kept free of Android classes so host tests can run it. */
public final class PreviewMath {

    public static final int TAB_CHATS = 0;
    public static final int TAB_ARCHIVE = 1;
    public static final int TAB_CONTACTS = 2;
    public static final int TAB_FEED = 3;
    public static final int TAB_MUSIC = 4;
    public static final int TAB_CALLS = 5;
    public static final int TAB_SETTINGS = 6;
    public static final int TAB_PROFILE = 7;
    public static final int TAB_COUNT = 8;

    private static final long RING_FILL_MS = 2600L;
    private static final long RING_HOLD_MS = 600L;
    private static final long WAVE_MS = 1200L;
    private static final float STOCK_RING_DP = 3f;

    private PreviewMath() {
    }

    /** Fill of the media loader ring, 0..1, repeating with a short pause when full. */
    public static float ringProgress(long elapsedMs) {
        final long time = elapsedMs % (RING_FILL_MS + RING_HOLD_MS);
        return Math.min(1f, time / (float) RING_FILL_MS);
    }

    /** Same sway as MediaActionDrawable: 15 degrees each way over 1.2 s. */
    public static float ringWaveDegrees(long elapsedMs) {
        return (float) Math.sin((elapsedMs % WAVE_MS) / (double) WAVE_MS * 2.0 * Math.PI) * 15f;
    }

    public static float ringStrokeDp(boolean custom, int thicknessDp) {
        return custom ? thicknessDp : STOCK_RING_DP;
    }

    /**
     * Raw progress of a page moving forward, resting, moving back and resting again.
     * Values above 1 mean the way back: 1..2 maps to returning from the second page.
     */
    public static float swipeCycle(long elapsedMs, long moveMs, long restMs) {
        final long time = elapsedMs % (2L * (moveMs + restMs));
        if (time < restMs) {
            return 0f;
        }
        if (time < restMs + moveMs) {
            return (time - restMs) / (float) moveMs;
        }
        if (time < 2L * restMs + moveMs) {
            return 1f;
        }
        return 1f + (time - 2L * restMs - moveMs) / (float) moveMs;
    }

    /** Same curve as FolderSwipe: full size at rest, smallest halfway between folders. */
    public static float pageScale(float offset, int shrinkPercent) {
        final double clamped = Math.min(1.0, Math.abs(offset));
        return 1f - shrinkPercent / 100f * (float) Math.sin(clamped * Math.PI);
    }

    /** Bottom bar tabs in the order used by MainTabsActivity. */
    public static int[] visibleTabs(boolean archive, boolean contacts, boolean feed, boolean music, boolean calls) {
        final int[] tabs = new int[TAB_COUNT];
        int count = 0;
        tabs[count++] = TAB_CHATS;
        if (archive) {
            tabs[count++] = TAB_ARCHIVE;
        }
        if (feed) {
            tabs[count++] = TAB_FEED;
        } else if (contacts) {
            tabs[count++] = TAB_CONTACTS;
        }
        if (music) {
            tabs[count++] = TAB_MUSIC;
        }
        tabs[count++] = calls ? TAB_CALLS : TAB_SETTINGS;
        tabs[count++] = TAB_PROFILE;
        return Arrays.copyOf(tabs, count);
    }
}
