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

    private static final java.util.regex.Pattern CHAT_CHOICE = java.util.regex.Pattern.compile("(silent|photo_size|video_doc)_(-?[1-9]\\d{0,18})");

    /** One stored choice of a chat, e.g. {@code silent_-100123 = 1}. The default is never stored. */
    public static boolean isChatChoice(String key, Object value) {
        if (key == null || !(value instanceof Integer choice)) {
            return false;
        }
        final java.util.regex.Matcher matcher = CHAT_CHOICE.matcher(key);
        if (!matcher.matches()) {
            return false;
        }
        try {
            Long.parseLong(matcher.group(2));
        } catch (NumberFormatException e) {
            return false;
        }
        return choice > 0 && choice <= ("photo_size".equals(matcher.group(1)) ? PHOTO_3840 : SILENT_NEVER);
    }

    /** Backup form of the choices of one account; null when there are none. */
    public static String encodeChatChoices(java.util.Map<String, ?> stored) {
        final StringBuilder out = new StringBuilder();
        for (java.util.Map.Entry<String, ?> entry : new java.util.TreeMap<>(stored).entrySet()) {
            if (isChatChoice(entry.getKey(), entry.getValue())) {
                out.append(out.length() == 0 ? "" : ";").append(entry.getKey()).append('=').append(entry.getValue());
            }
        }
        return out.length() == 0 ? null : out.toString();
    }

    /** Null when any part is damaged, so a broken backup never applies a choice to the wrong chat. */
    public static java.util.Map<String, Integer> decodeChatChoices(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        final java.util.TreeMap<String, Integer> choices = new java.util.TreeMap<>();
        for (String part : raw.split(";", -1)) {
            final int eq = part.indexOf('=');
            if (eq <= 0 || part.length() != eq + 2) {
                return null;
            }
            final String key = part.substring(0, eq);
            final Integer choice = part.charAt(eq + 1) - '0';
            if (!isChatChoice(key, choice) || choices.put(key, choice) != null) {
                return null;
            }
        }
        return choices;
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
