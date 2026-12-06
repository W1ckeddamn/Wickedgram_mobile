package com.exteragram.messenger.vault;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Pure Java edit version detection and word-level diff helper to keep edit history concise and readable. */
public final class EditDiffModel {

    public static final int KIND_EQUAL = 0;
    public static final int KIND_DELETE = 1;
    public static final int KIND_INSERT = 2;

    private static final int MAX_LCS_TOKENS = 220;

    public static final class DiffSegment {
        public final int kind;
        public final String text;

        public DiffSegment(int kind, String text) {
            this.kind = kind;
            this.text = text == null ? "" : text;
        }
    }

    private EditDiffModel() {
    }

    public static String normalizeText(String text) {
        return text == null ? "" : text;
    }

    public static int resolveOldVersionDate(int oldEditDate, int oldDate, int newVersionDate) {
        int resolved = oldEditDate != 0 ? oldEditDate : oldDate;
        if (resolved >= newVersionDate && newVersionDate > 0) {
            resolved = newVersionDate - 1;
        }
        return Math.max(0, resolved);
    }

    public static boolean isMeaningfulEdit(
            String oldText,
            String newText,
            int oldEditDate,
            int newEditDate,
            boolean sameMedia,
            boolean hadOldMedia,
            boolean hasNewMedia) {
        if (!Objects.equals(normalizeText(oldText), normalizeText(newText))) {
            return true;
        }
        if ((hadOldMedia || hasNewMedia) && !sameMedia) {
            return true;
        }
        return newEditDate != 0 && oldEditDate != newEditDate;
    }

    /** Computes compact word/whitespace-level diff segments between two message revisions. */
    public static List<DiffSegment> computeWordDiff(String oldText, String newText) {
        String a = normalizeText(oldText);
        String b = normalizeText(newText);
        if (a.equals(b)) {
            return a.isEmpty()
                    ? Collections.emptyList()
                    : Collections.singletonList(new DiffSegment(KIND_EQUAL, a));
        }
        if (a.isEmpty()) {
            return Collections.singletonList(new DiffSegment(KIND_INSERT, b));
        }
        if (b.isEmpty()) {
            return Collections.singletonList(new DiffSegment(KIND_DELETE, a));
        }

        List<String> ta = tokenize(a);
        List<String> tb = tokenize(b);
        int n = ta.size();
        int m = tb.size();
        if (n > MAX_LCS_TOKENS || m > MAX_LCS_TOKENS) {
            List<DiffSegment> fallback = new ArrayList<>(2);
            fallback.add(new DiffSegment(KIND_DELETE, a));
            fallback.add(new DiffSegment(KIND_INSERT, b));
            return fallback;
        }

        int[][] dp = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            String tokA = ta.get(i);
            for (int j = m - 1; j >= 0; j--) {
                if (tokA.equals(tb.get(j))) {
                    dp[i][j] = dp[i + 1][j + 1] + 1;
                } else {
                    dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);
                }
            }
        }

        List<DiffSegment> raw = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < n && j < m) {
            if (ta.get(i).equals(tb.get(j))) {
                appendMerged(raw, KIND_EQUAL, ta.get(i));
                i++;
                j++;
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                appendMerged(raw, KIND_DELETE, ta.get(i));
                i++;
            } else {
                appendMerged(raw, KIND_INSERT, tb.get(j));
                j++;
            }
        }
        while (i < n) {
            appendMerged(raw, KIND_DELETE, ta.get(i++));
        }
        while (j < m) {
            appendMerged(raw, KIND_INSERT, tb.get(j++));
        }
        return raw;
    }

    private static List<String> tokenize(String s) {
        List<String> tokens = new ArrayList<>();
        int len = s.length();
        int start = 0;
        boolean prevSpace = Character.isWhitespace(s.charAt(0));
        for (int i = 1; i < len; i++) {
            boolean space = Character.isWhitespace(s.charAt(i));
            if (space != prevSpace) {
                tokens.add(s.substring(start, i));
                start = i;
                prevSpace = space;
            }
        }
        tokens.add(s.substring(start));
        return tokens;
    }

    private static void appendMerged(List<DiffSegment> out, int kind, String text) {
        if (text.isEmpty()) {
            return;
        }
        if (!out.isEmpty()) {
            DiffSegment last = out.get(out.size() - 1);
            if (last.kind == kind) {
                out.set(out.size() - 1, new DiffSegment(kind, last.text + text));
                return;
            }
        }
        out.add(new DiffSegment(kind, text));
    }
}
