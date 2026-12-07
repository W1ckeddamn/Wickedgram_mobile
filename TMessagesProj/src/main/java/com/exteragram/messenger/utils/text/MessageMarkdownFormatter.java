package com.exteragram.messenger.utils.text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure Java converter from message text + styled spans into clean Markdown (MSG20).
 */
public final class MessageMarkdownFormatter {

    public enum SpanType {
        BOLD,
        ITALIC,
        STRIKE,
        UNDERLINE,
        SPOILER,
        CODE,
        PRE,
        TEXT_URL,
        MENTION_NAME,
        BLOCKQUOTE
    }

    public static final class Span {
        public final int offset;
        public final int length;
        public final SpanType type;
        public final String extra; // language for PRE, url for TEXT_URL, userId for MENTION_NAME

        public Span(int offset, int length, SpanType type, String extra) {
            this.offset = offset;
            this.length = length;
            this.type = type;
            this.extra = extra != null ? extra : "";
        }
    }

    private static final class Token {
        final int pos;
        final int order;
        final boolean isOpen;
        final String text;

        Token(int pos, int order, boolean isOpen, String text) {
            this.pos = pos;
            this.order = order;
            this.isOpen = isOpen;
            this.text = text;
        }
    }

    private MessageMarkdownFormatter() {
    }

    public static String toMarkdown(String rawText, List<Span> spans) {
        if (rawText == null || rawText.isEmpty()) {
            return "";
        }
        if (spans == null || spans.isEmpty()) {
            return rawText;
        }
        int len = rawText.length();
        List<Span> valid = new ArrayList<>();
        List<Span> blockquotes = new ArrayList<>();
        for (Span s : spans) {
            if (s == null || s.offset < 0 || s.length <= 0 || s.offset >= len) {
                continue;
            }
            if (s.type == SpanType.BLOCKQUOTE) {
                blockquotes.add(s);
            } else {
                valid.add(s);
            }
        }

        // Longest spans wrap shorter nested spans cleanly.
        valid.sort(Comparator.comparingInt((Span s) -> s.offset)
                .thenComparing((a, b) -> Integer.compare(b.length, a.length)));

        List<Token> tokens = new ArrayList<>();
        int seq = 0;
        for (Span s : valid) {
            int start = Math.max(0, Math.min(len, s.offset));
            int end = Math.max(start, Math.min(len, s.offset + s.length));
            if (end <= start) {
                continue;
            }
            String open = "";
            String close = "";
            switch (s.type) {
                case BOLD:
                    open = "**";
                    close = "**";
                    break;
                case ITALIC:
                    open = "*";
                    close = "*";
                    break;
                case STRIKE:
                    open = "~~";
                    close = "~~";
                    break;
                case UNDERLINE:
                    open = "__";
                    close = "__";
                    break;
                case SPOILER:
                    open = "||";
                    close = "||";
                    break;
                case CODE:
                    open = "`";
                    close = "`";
                    break;
                case PRE:
                    open = "```" + s.extra + "\n";
                    close = "\n```";
                    break;
                case TEXT_URL:
                    open = "[";
                    close = "](" + s.extra + ")";
                    break;
                case MENTION_NAME:
                    open = "[";
                    close = "](tg://user?id=" + s.extra + ")";
                    break;
                default:
                    break;
            }
            if (!open.isEmpty() || !close.isEmpty()) {
                int id = ++seq;
                tokens.add(new Token(start, id, true, open));
                tokens.add(new Token(end, -id, false, close));
            }
        }

        tokens.sort((a, b) -> {
            if (a.pos != b.pos) {
                return Integer.compare(a.pos, b.pos);
            }
            if (a.isOpen != b.isOpen) {
                return a.isOpen ? 1 : -1; // Close before opening at the same index
            }
            return Integer.compare(a.order, b.order);
        });

        StringBuilder out = new StringBuilder(len + 32);
        int cursor = 0;
        int tokenIdx = 0;
        while (cursor <= len) {
            while (tokenIdx < tokens.size() && tokens.get(tokenIdx).pos == cursor) {
                out.append(tokens.get(tokenIdx).text);
                tokenIdx++;
            }
            if (cursor == len) {
                break;
            }
            char ch = rawText.charAt(cursor);
            boolean atLineStart = cursor == 0 || rawText.charAt(cursor - 1) == '\n';
            if (atLineStart && isInsideQuote(cursor, blockquotes)) {
                out.append("> ");
            }
            out.append(ch);
            cursor++;
        }
        return out.toString();
    }

    private static boolean isInsideQuote(int pos, List<Span> quotes) {
        for (Span q : quotes) {
            if (pos >= q.offset && pos < q.offset + q.length) {
                return true;
            }
        }
        return false;
    }
}
