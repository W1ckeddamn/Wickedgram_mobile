package com.exteragram.messenger.automation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Pure Java rule matcher for message content filtering (text, caption, and URL entities). */
public final class ContentFilterPolicy {

    public static final int MAX_REGEX_LENGTH = 512;

    public static final String PRESET_CRYPTO_REGEX =
            "(?i)(\\b(airdrop|giveaway|whitelist|presale|cryptocurrency|binance|bybit|1win|casino|freespin|"
            + "\u043a\u0430\u0437\u0438\u043d\u043e|\u043a\u0440\u0438\u043f\u0442(\u0430|\u044b|\u0443|\u043e\u0439|\u043e\u0432\u0430\u043b\u044e\u0442)|"
            + "\u0440\u0430\u0437\u0434\u0430\u0447[\u0430-\u044f]|\u0432\u0443\u043b\u043a\u0430\u043d|"
            + "\u0441\u0442\u0430\u0432\u043a[\u0430-\u044f]|\u0441\u0438\u0433\u043d\u0430\u043b[\u0430-\u044f]|"
            + "\u0437\u0430\u0440\u0430\u0431\u043e\u0442\u043e\u043a|\u043f\u0430\u0441\u0441\u0438\u0432\u043d\u044b\u0439\\s+\u0434\u043e\u0445\u043e\u0434|"
            + "\u0438\u043d\u0441\u0430\u0439\u0434(\u0435\u0440)?|\u0441\u043b\u0438\u0432\\s+\u0441\u0445\u0435\u043c|"
            + "\u0434\u043e\u0433\u043e\u0432\u043e\u0440\u043d(\u043e\u0439|\u044b\u0435)\\s+\u043c\u0430\u0442\u0447)\\b)";

    public static final String PRESET_LINKS_REGEX =
            "(?i)(t\\.me/\\+[a-zA-Z0-9_-]+|t\\.me/joinchat/[a-zA-Z0-9_-]+|bit\\.ly/[a-zA-Z0-9_-]+|"
            + "tinyurl\\.com/[a-zA-Z0-9_-]+|cutt\\.ly/[a-zA-Z0-9_-]+|is\\.gd/[a-zA-Z0-9_-]+)";

    private static final Pattern PRESET_CRYPTO_PATTERN = Pattern.compile(PRESET_CRYPTO_REGEX);
    private static final Pattern PRESET_LINKS_PATTERN = Pattern.compile(PRESET_LINKS_REGEX);

    public final boolean enabled;
    public final boolean filterChannels;
    public final boolean filterGroups;
    public final boolean filterDms;
    public final boolean presetCrypto;
    public final boolean presetLinks;
    public final List<String> keywordsLower;
    public final List<Pattern> customPatterns;

    public ContentFilterPolicy(
            boolean enabled,
            boolean filterChannels,
            boolean filterGroups,
            boolean filterDms,
            boolean presetCrypto,
            boolean presetLinks,
            List<String> keywords,
            List<String> regexPatterns
    ) {
        this.enabled = enabled;
        this.filterChannels = filterChannels;
        this.filterGroups = filterGroups;
        this.filterDms = filterDms;
        this.presetCrypto = presetCrypto;
        this.presetLinks = presetLinks;

        ArrayList<String> kws = new ArrayList<>();
        if (keywords != null) {
            for (String kw : keywords) {
                if (kw != null) {
                    String trimmed = kw.trim().toLowerCase(Locale.ROOT);
                    if (!trimmed.isEmpty() && !kws.contains(trimmed)) {
                        kws.add(trimmed);
                    }
                }
            }
        }
        this.keywordsLower = Collections.unmodifiableList(kws);

        ArrayList<Pattern> patterns = new ArrayList<>();
        if (regexPatterns != null) {
            for (String rgx : regexPatterns) {
                Pattern compiled = tryCompile(rgx);
                if (compiled != null) {
                    patterns.add(compiled);
                }
            }
        }
        this.customPatterns = Collections.unmodifiableList(patterns);
    }

    public static Pattern validateAndCompile(String regex) throws PatternSyntaxException {
        if (regex == null) {
            throw new PatternSyntaxException("Empty regex", "", 0);
        }
        String trimmed = regex.trim();
        if (trimmed.isEmpty()) {
            throw new PatternSyntaxException("Empty regex", "", 0);
        }
        if (trimmed.length() > MAX_REGEX_LENGTH) {
            throw new PatternSyntaxException("Pattern exceeds max length", trimmed, MAX_REGEX_LENGTH);
        }
        return Pattern.compile(trimmed, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    public static Pattern tryCompile(String regex) {
        try {
            return validateAndCompile(regex);
        } catch (PatternSyntaxException ignored) {
            return null;
        }
    }

    public boolean appliesToScope(ChatScope scope) {
        if (scope == null) {
            return false;
        }
        return switch (scope) {
            case PRIVATE -> filterDms;
            case GROUP -> filterGroups;
            case CHANNEL -> filterChannels;
        };
    }

    public boolean matches(
            boolean isOutgoing,
            ChatScope scope,
            String text,
            String caption,
            List<String> entityUrls
    ) {
        if (!enabled || isOutgoing || !appliesToScope(scope)) {
            return false;
        }

        String combined = combineText(text, caption);
        if (!combined.isEmpty()) {
            String lower = combined.toLowerCase(Locale.ROOT);
            for (int i = 0; i < keywordsLower.size(); i++) {
                if (lower.contains(keywordsLower.get(i))) {
                    return true;
                }
            }
            for (int i = 0; i < customPatterns.size(); i++) {
                if (customPatterns.get(i).matcher(combined).find()) {
                    return true;
                }
            }
            if (presetCrypto && PRESET_CRYPTO_PATTERN.matcher(combined).find()) {
                return true;
            }
            if (presetLinks && PRESET_LINKS_PATTERN.matcher(combined).find()) {
                return true;
            }
        }

        if (entityUrls != null && !entityUrls.isEmpty()) {
            for (int i = 0; i < entityUrls.size(); i++) {
                String url = entityUrls.get(i);
                if (url == null || url.isEmpty()) {
                    continue;
                }
                if (presetLinks && PRESET_LINKS_PATTERN.matcher(url).find()) {
                    return true;
                }
                String urlLower = url.toLowerCase(Locale.ROOT);
                for (int k = 0; k < keywordsLower.size(); k++) {
                    if (urlLower.contains(keywordsLower.get(k))) {
                        return true;
                    }
                }
                for (int p = 0; p < customPatterns.size(); p++) {
                    if (customPatterns.get(p).matcher(url).find()) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    public static String combineText(String text, String caption) {
        boolean hasText = text != null && !text.isEmpty();
        boolean hasCaption = caption != null && !caption.isEmpty();
        if (hasText && hasCaption && !text.equals(caption)) {
            return text + "\n" + caption;
        }
        if (hasText) {
            return text;
        }
        if (hasCaption) {
            return caption;
        }
        return "";
    }
}
