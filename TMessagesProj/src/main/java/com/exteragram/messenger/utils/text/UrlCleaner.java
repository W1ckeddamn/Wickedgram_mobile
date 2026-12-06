package com.exteragram.messenger.utils.text;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class UrlCleaner {

    private static final Pattern URL_CLEAN_PATTERN = Pattern.compile("https?://[^\\s\"'<>]+", Pattern.CASE_INSENSITIVE);
    private static final Set<String> TRACKING_PARAMS = Set.of(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
        "fbclid", "gclid", "gbraid", "wbraid", "si", "igshid", "ref", "ref_src",
        "yclid", "ysclid", "mc_eid", "_hsenc", "_hsmi"
    );

    private UrlCleaner() {
    }

    public static String cleanUrl(String url) {
        if (url == null || (!startsWithHttpScheme(url))) {
            return url;
        }
        try {
            int fIndex = url.indexOf('#');
            String beforeFragment = fIndex >= 0 ? url.substring(0, fIndex) : url;
            String fragment = fIndex >= 0 ? url.substring(fIndex) : "";

            int qIndex = beforeFragment.indexOf('?');
            if (qIndex < 0) {
                return url;
            }
            String base = beforeFragment.substring(0, qIndex);
            String query = beforeFragment.substring(qIndex + 1);
            if (query.isEmpty()) {
                return base + fragment;
            }

            String[] pairs = query.split("&");
            StringBuilder newQuery = new StringBuilder();
            boolean changed = false;
            for (String pair : pairs) {
                if (pair.isEmpty()) {
                    changed = true;
                    continue;
                }
                int eq = pair.indexOf('=');
                String key = (eq >= 0 ? pair.substring(0, eq) : pair).toLowerCase(Locale.ROOT);
                if (isTrackingParam(key)) {
                    changed = true;
                } else {
                    if (newQuery.length() > 0) {
                        newQuery.append('&');
                    }
                    newQuery.append(pair);
                }
            }
            if (!changed) {
                return url;
            }
            if (newQuery.length() > 0) {
                return base + "?" + newQuery + fragment;
            }
            return base + fragment;
        } catch (Exception e) {
            return url;
        }
    }

    public static CharSequence cleanUrls(CharSequence text) {
        if (text == null) {
            return null;
        }
        String str = text.toString();
        String lower = str.toLowerCase(Locale.ROOT);
        if (!lower.contains("http://") && !lower.contains("https://")) {
            return text;
        }
        try {
            Matcher matcher = URL_CLEAN_PATTERN.matcher(str);
            StringBuilder sb = null;
            int lastEnd = 0;
            while (matcher.find()) {
                String match = matcher.group();
                int trimEnd = trimTrailingPunctuationIndex(match);
                String coreUrl = match.substring(0, trimEnd);
                String trailing = match.substring(trimEnd);
                String cleaned = cleanUrl(coreUrl);
                if (!cleaned.equals(coreUrl)) {
                    if (sb == null) {
                        sb = new StringBuilder(str.length());
                    }
                    sb.append(str, lastEnd, matcher.start());
                    sb.append(cleaned).append(trailing);
                    lastEnd = matcher.end();
                }
            }
            if (sb == null) {
                return text;
            }
            sb.append(str, lastEnd, str.length());
            return sb.toString();
        } catch (Exception e) {
            return text;
        }
    }

    private static boolean startsWithHttpScheme(String url) {
        return url.regionMatches(true, 0, "http://", 0, 7)
            || url.regionMatches(true, 0, "https://", 0, 8);
    }

    private static boolean isTrackingParam(String lowerKey) {
        return lowerKey.startsWith("utm_") || TRACKING_PARAMS.contains(lowerKey);
    }

    private static int trimTrailingPunctuationIndex(String url) {
        int end = url.length();
        while (end > 0) {
            char c = url.charAt(end - 1);
            if (c == '.' || c == ',' || c == ';' || c == ':' || c == '!' || c == '?') {
                end--;
            } else if (c == ')' && countChar(url, '(', end) < countChar(url, ')', end)) {
                end--;
            } else if (c == ']' && countChar(url, '[', end) < countChar(url, ']', end)) {
                end--;
            } else {
                break;
            }
        }
        return end;
    }

    private static int countChar(String s, char target, int limit) {
        int count = 0;
        for (int i = 0; i < limit; i++) {
            if (s.charAt(i) == target) {
                count++;
            }
        }
        return count;
    }
}
