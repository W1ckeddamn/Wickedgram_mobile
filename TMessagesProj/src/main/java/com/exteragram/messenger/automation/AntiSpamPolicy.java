package com.exteragram.messenger.automation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Pure Java evaluator for unknown-sender anti-spam checks (text, caption, and URL entities). */
public final class AntiSpamPolicy {

    public enum Action {
        MUTE(0),
        ARCHIVE_AND_MUTE(1),
        BLOCK(2);

        public final int code;

        Action(int code) {
            this.code = code;
        }

        public static Action fromCode(int code) {
            for (Action value : values()) {
                if (value.code == code) {
                    return value;
                }
            }
            return MUTE;
        }
    }

    private static final Pattern URL_PATTERN = Pattern.compile(
            "(?i)\\b(https?://|www\\.|t\\.me/|telegram\\.me/)[-a-zA-Z0-9+&@#/%?=~_|!:,.;]*[-a-zA-Z0-9+&@#/%=~_|]"
    );

    private AntiSpamPolicy() {
    }

    public static List<String> parseKeywords(String rawKeywords) {
        if (rawKeywords == null || rawKeywords.trim().isEmpty()) {
            return List.of();
        }
        String[] parts = rawKeywords.split("[,;\\n]+");
        ArrayList<String> out = new ArrayList<>();
        for (String part : parts) {
            String trimmed = part.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty() && !out.contains(trimmed)) {
                out.add(trimmed);
            }
        }
        return out;
    }

    public static boolean isSpam(
            boolean enabled,
            boolean isOutgoing,
            boolean isPrivateUserDialog,
            boolean isContact,
            boolean isTrustedSystemOrBot,
            boolean blockUnknownLinks,
            String rawKeywords,
            String text,
            String caption,
            List<String> entityUrls
    ) {
        if (!enabled || isOutgoing || !isPrivateUserDialog || isContact || isTrustedSystemOrBot) {
            return false;
        }

        String combined = ContentFilterPolicy.combineText(text, caption);
        if (blockUnknownLinks) {
            if (entityUrls != null && !entityUrls.isEmpty()) {
                return true;
            }
            if (!combined.isEmpty() && URL_PATTERN.matcher(combined).find()) {
                return true;
            }
        }

        List<String> keywords = parseKeywords(rawKeywords);
        if (!keywords.isEmpty() && !combined.isEmpty()) {
            String lower = combined.toLowerCase(Locale.ROOT);
            for (int i = 0; i < keywords.size(); i++) {
                if (lower.contains(keywords.get(i))) {
                    return true;
                }
            }
        }

        return false;
    }
}
