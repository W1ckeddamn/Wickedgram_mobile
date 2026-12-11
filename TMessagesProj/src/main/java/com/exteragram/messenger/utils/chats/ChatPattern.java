package com.exteragram.messenger.utils.chats;

import com.google.re2j.Pattern;
import com.google.re2j.PatternSyntaxException;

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
}
