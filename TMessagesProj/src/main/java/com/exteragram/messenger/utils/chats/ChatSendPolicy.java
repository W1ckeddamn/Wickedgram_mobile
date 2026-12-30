package com.exteragram.messenger.utils.chats;

/**
 * Pure Java resolution logic for default silent sending (MSG08), checkbox selection speed (UX19),
 * sending videos as documents (CAM19), and split voice/round/music autoplay (MUS10).
 */
public final class ChatSendPolicy {

    public static final int SILENT_DEFAULT = 0;
    public static final int SILENT_ALWAYS = 1;
    public static final int SILENT_NEVER = 2;

    public static final int VIDEO_DOC_DEFAULT = 0;
    public static final int VIDEO_DOC_ALWAYS = 1;
    public static final int VIDEO_DOC_NEVER = 2;

    public static final int PHOTO_DEFAULT = 0;
    public static final int PHOTO_1280 = 1;
    public static final int PHOTO_2560 = 2;
    public static final int PHOTO_3840 = 3;

    public static final int SPEED_0_5X = 0;
    public static final int SPEED_1X = 1;
    public static final int SPEED_1_5X = 2;
    public static final int SPEED_2X = 3;
    public static final int SPEED_INSTANT = 4;

    private ChatSendPolicy() {
    }

    private static boolean resolveTriState(boolean globalDefault, int chatOverride) {
        return switch (chatOverride) {
            case 1 -> true;
            case 2 -> false;
            default -> globalDefault;
        };
    }

    public static boolean shouldSendSilent(boolean globalSilent, int chatOverride) {
        return resolveTriState(globalSilent, chatOverride);
    }

    public static boolean shouldSendVideoAsDocument(boolean unlocked, boolean globalSendVideoAsDoc, int chatOverride) {
        if (!unlocked) {
            return false;
        }
        return resolveTriState(globalSendVideoAsDoc, chatOverride);
    }

    /**
     * Longest side of a photo sent to a chat. "HD" chosen for this very message never gives less than 2560,
     * so a small size set for the chat does not cancel it.
     */
    public static int photoSize(int chatOverride, boolean highQuality, int generalSize) {
        final int size = switch (chatOverride) {
            case PHOTO_1280 -> 1280;
            case PHOTO_2560 -> 2560;
            case PHOTO_3840 -> 3840;
            default -> generalSize;
        };
        return highQuality ? Math.max(size, 2560) : size;
    }

    public static boolean isAutoplayAllowed(
            boolean unlocked,
            boolean isRoundVideo,
            boolean isVoice,
            boolean autoplayVoice,
            boolean autoplayRound,
            boolean autoplayMusic) {
        if (!unlocked) {
            return true;
        }
        if (isRoundVideo) {
            return autoplayRound;
        }
        if (isVoice) {
            return autoplayVoice;
        }
        return autoplayMusic;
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
