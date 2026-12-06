package com.exteragram.messenger.vault;

import java.util.Objects;

/** Pure Java edit version detection helper to keep edit history concise and free of noisy duplicates. */
public final class EditDiffModel {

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
}
