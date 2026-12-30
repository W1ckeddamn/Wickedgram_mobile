package com.exteragram.messenger.utils.chats;

import java.util.ArrayList;
import java.util.List;

/** Pure rules of the user's message menu order: stored text, moving within a visible part, sorting a menu. */
public final class MessageMenuOrder {

    private static final int MAX_LENGTH = 1000;

    private MessageMenuOrder() {
    }

    /** Unknown and repeated names are skipped; an item missing in the text goes right after its default neighbour. */
    public static List<String> parse(String raw, List<String> defaults) {
        final ArrayList<String> out = new ArrayList<>();
        if (raw != null) {
            for (String id : raw.split(",")) {
                if (defaults.contains(id) && !out.contains(id)) {
                    out.add(id);
                }
            }
        }
        for (int i = 0; i < defaults.size(); i++) {
            if (!out.contains(defaults.get(i))) {
                out.add(i == 0 ? 0 : out.indexOf(defaults.get(i - 1)) + 1, defaults.get(i));
            }
        }
        return out;
    }

    /** Empty when nothing differs from the default order. */
    public static String encode(List<String> order, List<String> defaults) {
        return order.equals(defaults) ? "" : String.join(",", order);
    }

    public static boolean isValid(String raw) {
        return raw != null && raw.length() <= MAX_LENGTH && (raw.isEmpty() || raw.matches("[a-z_]+(,[a-z_]+)*"));
    }

    /** Puts the moved items, in their new order, into the places they held; the others stay where they were. */
    public static <T> List<T> move(List<T> full, List<T> moved) {
        final ArrayList<T> out = new ArrayList<>(full);
        int next = 0;
        for (int i = 0; i < out.size() && next < moved.size(); i++) {
            if (moved.contains(out.get(i))) {
                out.set(i, moved.get(next++));
            }
        }
        return out;
    }

    /**
     * Source index for every place of a menu. A negative rank marks an item without a chosen order: it keeps its place.
     * Items of equal rank keep their mutual order.
     */
    public static int[] arrange(int[] ranks) {
        final ArrayList<Integer> movable = new ArrayList<>();
        for (int i = 0; i < ranks.length; i++) {
            if (ranks[i] >= 0) {
                movable.add(i);
            }
        }
        movable.sort((a, b) -> Integer.compare(ranks[a], ranks[b]));
        final int[] out = new int[ranks.length];
        int next = 0;
        for (int i = 0; i < ranks.length; i++) {
            out[i] = ranks[i] >= 0 ? movable.get(next++) : i;
        }
        return out;
    }
}
