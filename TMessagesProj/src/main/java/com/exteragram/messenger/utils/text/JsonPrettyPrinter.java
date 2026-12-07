package com.exteragram.messenger.utils.text;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure Java strict JSON detector, pretty-printer, and syntax token classifier (MSG21).
 */
public final class JsonPrettyPrinter {

    public enum TokenKind {
        PUNCTUATION,
        KEY,
        STRING,
        NUMBER,
        LITERAL,
        WHITESPACE
    }

    public static final class Token {
        public final TokenKind kind;
        public final String text;

        public Token(TokenKind kind, String text) {
            this.kind = kind;
            this.text = text;
        }
    }

    private JsonPrettyPrinter() {
    }

    public static boolean isLikelyJson(String text) {
        if (text == null) {
            return false;
        }
        String trimmed = text.trim();
        if (trimmed.length() < 2) {
            return false;
        }
        char first = trimmed.charAt(0);
        char last = trimmed.charAt(trimmed.length() - 1);
        if (!((first == '{' && last == '}') || (first == '[' && last == ']'))) {
            return false;
        }
        return prettyPrint(trimmed) != null;
    }

    public static String prettyPrint(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        Parser parser = new Parser(trimmed);
        Object root;
        try {
            root = parser.parseValue();
            parser.skipWs();
            if (parser.pos != trimmed.length()) {
                return null;
            }
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (!(root instanceof JsonObj || root instanceof JsonArr)) {
            return null;
        }
        StringBuilder sb = new StringBuilder(trimmed.length() + 64);
        writeValue(root, 0, sb);
        return sb.toString();
    }

    public static List<Token> tokenize(String prettyJson) {
        List<Token> out = new ArrayList<>();
        if (prettyJson == null || prettyJson.isEmpty()) {
            return out;
        }
        int n = prettyJson.length();
        int i = 0;
        while (i < n) {
            char c = prettyJson.charAt(i);
            if (Character.isWhitespace(c)) {
                int start = i;
                while (i < n && Character.isWhitespace(prettyJson.charAt(i))) {
                    i++;
                }
                out.add(new Token(TokenKind.WHITESPACE, prettyJson.substring(start, i)));
            } else if (c == '{' || c == '}' || c == '[' || c == ']' || c == ':' || c == ',') {
                out.add(new Token(TokenKind.PUNCTUATION, String.valueOf(c)));
                i++;
            } else if (c == '"') {
                int start = i++;
                while (i < n) {
                    char sc = prettyJson.charAt(i++);
                    if (sc == '\\' && i < n) {
                        i++;
                    } else if (sc == '"') {
                        break;
                    }
                }
                int j = i;
                while (j < n && (prettyJson.charAt(j) == ' ' || prettyJson.charAt(j) == '\t')) {
                    j++;
                }
                TokenKind kind = (j < n && prettyJson.charAt(j) == ':') ? TokenKind.KEY : TokenKind.STRING;
                out.add(new Token(kind, prettyJson.substring(start, i)));
            } else if (c == '-' || (c >= '0' && c <= '9')) {
                int start = i++;
                while (i < n) {
                    char nc = prettyJson.charAt(i);
                    if ((nc >= '0' && nc <= '9') || nc == '.' || nc == 'e' || nc == 'E' || nc == '+' || nc == '-') {
                        i++;
                    } else {
                        break;
                    }
                }
                out.add(new Token(TokenKind.NUMBER, prettyJson.substring(start, i)));
            } else {
                int start = i;
                while (i < n && Character.isLetter(prettyJson.charAt(i))) {
                    i++;
                }
                if (i == start) {
                    out.add(new Token(TokenKind.PUNCTUATION, String.valueOf(c)));
                    i++;
                } else {
                    out.add(new Token(TokenKind.LITERAL, prettyJson.substring(start, i)));
                }
            }
        }
        return out;
    }

    private static void writeValue(Object val, int indent, StringBuilder sb) {
        if (val instanceof JsonObj obj) {
            if (obj.keys.isEmpty()) {
                sb.append("{}");
                return;
            }
            sb.append("{\n");
            for (int i = 0; i < obj.keys.size(); i++) {
                appendIndent(sb, indent + 2);
                appendEscapedString(obj.keys.get(i), sb);
                sb.append(": ");
                writeValue(obj.values.get(i), indent + 2, sb);
                if (i + 1 < obj.keys.size()) {
                    sb.append(',');
                }
                sb.append('\n');
            }
            appendIndent(sb, indent);
            sb.append('}');
        } else if (val instanceof JsonArr arr) {
            if (arr.items.isEmpty()) {
                sb.append("[]");
                return;
            }
            sb.append("[\n");
            for (int i = 0; i < arr.items.size(); i++) {
                appendIndent(sb, indent + 2);
                writeValue(arr.items.get(i), indent + 2, sb);
                if (i + 1 < arr.items.size()) {
                    sb.append(',');
                }
                sb.append('\n');
            }
            appendIndent(sb, indent);
            sb.append(']');
        } else if (val instanceof JsonStr s) {
            appendEscapedString(s.value, sb);
        } else if (val instanceof JsonRaw r) {
            sb.append(r.raw);
        }
    }

    private static void appendIndent(StringBuilder sb, int count) {
        for (int i = 0; i < count; i++) {
            sb.append(' ');
        }
    }

    private static void appendEscapedString(String s, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
    }

    private static final class JsonObj {
        final List<String> keys = new ArrayList<>();
        final List<Object> values = new ArrayList<>();
    }

    private static final class JsonArr {
        final List<Object> items = new ArrayList<>();
    }

    private static final class JsonStr {
        final String value;
        JsonStr(String value) { this.value = value; }
    }

    private static final class JsonRaw {
        final String raw;
        JsonRaw(String raw) { this.raw = raw; }
    }

    private static final class Parser {
        final String s;
        int pos = 0;

        Parser(String s) { this.s = s; }

        void skipWs() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) {
                pos++;
            }
        }

        Object parseValue() {
            skipWs();
            if (pos >= s.length()) throw new IllegalArgumentException("EOF");
            char c = s.charAt(pos);
            return switch (c) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> new JsonStr(parseString());
                case 't' -> expectLiteral("true");
                case 'f' -> expectLiteral("false");
                case 'n' -> expectLiteral("null");
                default -> (c == '-' || (c >= '0' && c <= '9')) ? parseNumber() : throwUnexpected();
            };
        }

        Object throwUnexpected() {
            throw new IllegalArgumentException("Unexpected char at " + pos);
        }

        Object expectLiteral(String lit) {
            if (!s.startsWith(lit, pos)) throw new IllegalArgumentException("Invalid literal");
            pos += lit.length();
            return new JsonRaw(lit);
        }

        JsonObj parseObject() {
            pos++; // '{'
            JsonObj obj = new JsonObj();
            skipWs();
            if (pos < s.length() && s.charAt(pos) == '}') {
                pos++;
                return obj;
            }
            while (true) {
                skipWs();
                if (pos >= s.length() || s.charAt(pos) != '"') throw new IllegalArgumentException("Expected key");
                String key = parseString();
                skipWs();
                if (pos >= s.length() || s.charAt(pos) != ':') throw new IllegalArgumentException("Expected ':'");
                pos++;
                Object val = parseValue();
                obj.keys.add(key);
                obj.values.add(val);
                skipWs();
                if (pos >= s.length()) throw new IllegalArgumentException("Unterminated object");
                char sep = s.charAt(pos++);
                if (sep == '}') break;
                if (sep != ',') throw new IllegalArgumentException("Expected ',' or '}'");
            }
            return obj;
        }

        JsonArr parseArray() {
            pos++; // '['
            JsonArr arr = new JsonArr();
            skipWs();
            if (pos < s.length() && s.charAt(pos) == ']') {
                pos++;
                return arr;
            }
            while (true) {
                arr.items.add(parseValue());
                skipWs();
                if (pos >= s.length()) throw new IllegalArgumentException("Unterminated array");
                char sep = s.charAt(pos++);
                if (sep == ']') break;
                if (sep != ',') throw new IllegalArgumentException("Expected ',' or ']'");
            }
            return arr;
        }

        String parseString() {
            pos++; // '"'
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c < 0x20) throw new IllegalArgumentException("Control char");
                if (c == '\\') {
                    if (pos >= s.length()) throw new IllegalArgumentException("Bad escape");
                    char esc = s.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> sb.append(esc);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > s.length()) throw new IllegalArgumentException("Bad unicode");
                            String hex = s.substring(pos, pos + 4);
                            sb.append((char) Integer.parseInt(hex, 16));
                            pos += 4;
                        }
                        default -> throw new IllegalArgumentException("Unknown escape");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated string");
        }

        JsonRaw parseNumber() {
            int start = pos;
            if (s.charAt(pos) == '-') pos++;
            if (pos >= s.length() || !Character.isDigit(s.charAt(pos))) throw new IllegalArgumentException("Bad number");
            if (s.charAt(pos) == '0') {
                pos++;
                if (pos < s.length() && Character.isDigit(s.charAt(pos))) throw new IllegalArgumentException("Leading zero");
            } else {
                while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
            }
            if (pos < s.length() && s.charAt(pos) == '.') {
                pos++;
                if (pos >= s.length() || !Character.isDigit(s.charAt(pos))) throw new IllegalArgumentException("Bad fraction");
                while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
            }
            if (pos < s.length() && (s.charAt(pos) == 'e' || s.charAt(pos) == 'E')) {
                pos++;
                if (pos < s.length() && (s.charAt(pos) == '+' || s.charAt(pos) == '-')) pos++;
                if (pos >= s.length() || !Character.isDigit(s.charAt(pos))) throw new IllegalArgumentException("Bad exponent");
                while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
            }
            return new JsonRaw(s.substring(start, pos));
        }
    }
}
