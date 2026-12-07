package com.exteragram.messenger.utils.chats;

/**
 * Pure Java resolution logic for default silent sending (MSG08) and checkbox selection speed (UX19).
 */
public final class ChatSendPolicy {

    public static final int SILENT_DEFAULT = 0;
    public static final int SILENT_ALWAYS = 1;
    public static final int SILENT_NEVER = 2;

    public static final int SPEED_0_5X = 0;
    public static final int SPEED_1X = 1;
    public static final int SPEED_1_5X = 2;
    public static final int SPEED_2X = 3;
    public static final int SPEED_INSTANT = 4;

    private ChatSendPolicy() {
    }

    public static boolean shouldSendSilent(boolean globalSilent, int chatOverride) {
        return switch (chatOverride) {
            case SILENT_ALWAYS -> true;
            case SILENT_NEVER -> false;
            default -> globalSilent;
        };
    }

    /** Returns progress delta for one frame of dtMs, or >= 1.0f for instant completion. */
    public static float computeSelectionDelta(long dtMs, int speedPreset) {
        if (speedPreset == SPEED_INSTANT) {
            return 1.0f;
        }
        float durationMs = switch (speedPreset) {
            case SPEED_0_5X -> 400.0f;
            case SPEED_1_5X -> 133.3f;
            case SPEED_2X -> 100.0f;
            default -> 200.0f;
        };
        return Math.max(0L, dtMs) / durationMs;
    }
}
