package com.exteragram.messenger.utils.media;

import java.util.Locale;

/**
 * Pure Java sticker set owner extraction utilities (PRIV24).
 * Uses the 64-bit sticker set ID layout heuristic with fallback to `_by_<username>` suffix parsing.
 */
public final class StickerOwnerExtractor {

    public static final class Resolution {
        public final long ownerId;
        public final String fallbackUsername;

        public Resolution(long ownerId, String fallbackUsername) {
            this.ownerId = ownerId;
            this.fallbackUsername = fallbackUsername;
        }
    }

    private StickerOwnerExtractor() {
    }

    public static long extractOwnerId(long setId) {
        long ownerId = setId >> 32;
        if (((setId >> 16) & 0xff) == 0x3f) {
            ownerId |= 0x80000000L;
        }
        if (((setId >> 24) & 0xff) != 0) {
            ownerId += 0x100000000L;
        }
        return ownerId;
    }

    /** Extracts a Telegram username (without leading @) from short_name containing `_by_<username>`. */
    public static String extractByUsername(String shortName) {
        if (shortName == null || shortName.isEmpty()) {
            return null;
        }
        String lower = shortName.toLowerCase(Locale.ROOT);
        int idx = lower.lastIndexOf("_by_");
        if (idx < 0 || idx + 4 >= shortName.length()) {
            return null;
        }
        String candidate = shortName.substring(idx + 4);
        if (candidate.isEmpty() || candidate.length() > 32) {
            return null;
        }
        for (int i = 0; i < candidate.length(); i++) {
            char c = candidate.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '_';
            if (!ok) {
                return null;
            }
        }
        return candidate;
    }

    public static Resolution resolve(long setId, String shortName) {
        long id = extractOwnerId(setId);
        return new Resolution(id > 0 ? id : 0L, extractByUsername(shortName));
    }
}
