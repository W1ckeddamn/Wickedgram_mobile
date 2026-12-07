package com.exteragram.messenger.utils.text;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rewrites social media URLs to embed-friendly mirrors before sending (MSG25).
 * Pure Java so host tests can verify every rule without Android SDK dependencies.
 */
public final class SocialLinkFixer {

    private static final Pattern URL_PATTERN = Pattern.compile("https?://[^\\s<>()\\[\\]\"']+");

    private SocialLinkFixer() {
    }

    public static String rewriteUrl(String url) {
        if (url == null || url.isEmpty()) {
            return url;
        }
        String trailing = "";
        String core = url;
        while (!core.isEmpty()) {
            char last = core.charAt(core.length() - 1);
            if (last == '.' || last == ',' || last == '!' || last == '?' || last == ':' || last == ';') {
                trailing = last + trailing;
                core = core.substring(0, core.length() - 1);
            } else {
                break;
            }
        }
        try {
            URI uri = URI.create(core);
            String host = uri.getHost();
            if (host == null) {
                return url;
            }
            String lowerHost = host.toLowerCase(Locale.ROOT);
            String targetHost = mapHost(lowerHost, uri.getRawPath());
            if (targetHost == null || targetHost.equals(lowerHost)) {
                return url;
            }
            int schemeIdx = core.indexOf("://");
            if (schemeIdx < 0) {
                return url;
            }
            int authStart = schemeIdx + 3;
            int pathStart = core.indexOf('/', authStart);
            if (pathStart < 0) {
                pathStart = core.indexOf('?', authStart);
            }
            if (pathStart < 0) {
                pathStart = core.indexOf('#', authStart);
            }
            String authority = pathStart < 0 ? core.substring(authStart) : core.substring(authStart, pathStart);
            String tail = pathStart < 0 ? "" : core.substring(pathStart);

            int atIdx = authority.lastIndexOf('@');
            String userInfo = atIdx >= 0 ? authority.substring(0, atIdx + 1) : "";
            String hostPort = atIdx >= 0 ? authority.substring(atIdx + 1) : authority;
            int colonIdx = hostPort.lastIndexOf(':');
            String portPart = colonIdx >= 0 ? hostPort.substring(colonIdx) : "";

            return core.substring(0, authStart) + userInfo + targetHost + portPart + tail + trailing;
        } catch (Throwable ignored) {
            return url;
        }
    }

    private static String mapHost(String lowerHost, String rawPath) {
        String cleanPath = rawPath != null ? rawPath : "";
        switch (lowerHost) {
            case "x.com":
            case "www.x.com":
            case "mobile.x.com":
                return cleanPath.contains("/status/") ? "fixupx.com" : null;
            case "twitter.com":
            case "www.twitter.com":
            case "mobile.twitter.com":
                return cleanPath.contains("/status/") ? "fxtwitter.com" : null;
            case "instagram.com":
            case "www.instagram.com":
                if (cleanPath.startsWith("/p/")
                        || cleanPath.startsWith("/reel/")
                        || cleanPath.startsWith("/reels/")
                        || cleanPath.startsWith("/tv/")
                        || cleanPath.startsWith("/share/")) {
                    return "ddinstagram.com";
                }
                return null;
            case "tiktok.com":
            case "www.tiktok.com":
            case "m.tiktok.com":
            case "vm.tiktok.com":
            case "vt.tiktok.com":
                return "vxtiktok.com";
            case "pixiv.net":
            case "www.pixiv.net":
                return cleanPath.contains("/artworks/") ? "phixiv.net" : null;
            case "reddit.com":
            case "www.reddit.com":
            case "old.reddit.com":
                return cleanPath.contains("/comments/") || cleanPath.contains("/s/") ? "vxreddit.com" : null;
            default:
                return null;
        }
    }

    public static final class TextEntityRange {
        public int offset;
        public int length;

        public TextEntityRange(int offset, int length) {
            this.offset = offset;
            this.length = length;
        }
    }

    public static String rewriteText(String text) {
        return rewriteTextWithEntities(text, null);
    }

    public static String rewriteTextWithEntities(String text, java.util.List<TextEntityRange> entities) {
        if (text == null || text.isEmpty() || !text.contains("://")) {
            return text;
        }
        Matcher m = URL_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder(text.length() + 16);
        int last = 0;
        boolean changed = false;
        int cumulativeShift = 0;
        while (m.find()) {
            String orig = m.group();
            String fixed = rewriteUrl(orig);
            sb.append(text, last, m.start());
            sb.append(fixed);
            if (!fixed.equals(orig)) {
                changed = true;
                int delta = fixed.length() - orig.length();
                if (delta != 0 && entities != null && !entities.isEmpty()) {
                    int origEnd = m.end() + cumulativeShift;
                    int origStart = m.start() + cumulativeShift;
                    for (int i = 0; i < entities.size(); i++) {
                        TextEntityRange r = entities.get(i);
                        int eEnd = r.offset + r.length;
                        if (r.offset >= origEnd) {
                            r.offset += delta;
                        } else if (r.offset <= origStart && eEnd >= origEnd) {
                            r.length = Math.max(0, r.length + delta);
                        }
                    }
                    cumulativeShift += delta;
                }
            }
            last = m.end();
        }
        if (!changed) {
            return text;
        }
        sb.append(text, last, text.length());
        return sb.toString();
    }
}
