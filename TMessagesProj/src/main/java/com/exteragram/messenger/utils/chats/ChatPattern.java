package com.exteragram.messenger.utils.chats;

import com.google.re2j.Pattern;
import com.google.re2j.PatternSyntaxException;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

public final class ChatPattern {
    private ChatPattern() {}

    public static final int LIMIT = 40;
    public static final String[] EXAMPLES = {
            "https?://[^\\s]+", "@[a-z0-9_]{5,32}", "\\+?\\d[\\d ()-]{6,18}\\d",
            "[\\w.+-]+@[\\w.-]+\\.[a-z]{2,}", "#[\\p{L}\\p{N}_]+"
    };

    public static Pattern compile(String text) {
        if (text == null || text.length() > 256 || text.trim().isEmpty() || text.contains("\n") || text.contains("\r")) return null;
        try {
            return Pattern.compile("(?im)" + text);
        } catch (PatternSyntaxException | IllegalArgumentException e) {
            return null;
        }
    }

    public static List<String> presets(String saved) {
        List<String> rows = new ArrayList<>();
        if (saved.length() <= LIMIT * 257) {
            for (String line : saved.split("\n", LIMIT + 1)) {
                if (!rows.contains(line) && compile(line) != null) rows.add(line);
                if (rows.size() == LIMIT) break;
            }
        }
        return rows;
    }

    private static final java.util.regex.Pattern ADDRESS = java.util.regex.Pattern.compile(
            "(?<![\\w.:])(?:[0-9]{1,3}(?:\\.[0-9]{1,3}){3}(?![\\w]|\\.[\\w])|[a-fA-F0-9:]{2,39}(?![\\w:]))");

    public static List<String> addresses(String text) {
        List<String> found = new ArrayList<>();
        if (text == null) return found;
        var matcher = ADDRESS.matcher(text);
        while (matcher.find() && found.size() < 16) {
            String ip = matcher.group();
            if (ip.contains(".")) {
                boolean ok = true;
                for (String part : ip.split("\\.")) {
                    if (part.length() > 1 && part.startsWith("0") || Integer.parseInt(part) > 255) ok = false;
                }
                if (!ok) continue;
            } else {
                // Only numeric IPv6 candidates reach InetAddress. Never resolve a host name.
                if (ip.indexOf(':') == ip.lastIndexOf(':')) continue;
                try {
                    if (InetAddress.getByName(ip).getAddress().length != 16) continue;
                } catch (UnknownHostException ignored) {
                    continue;
                }
            }
            if (!found.contains(ip)) found.add(ip);
        }
        return found;
    }
}
