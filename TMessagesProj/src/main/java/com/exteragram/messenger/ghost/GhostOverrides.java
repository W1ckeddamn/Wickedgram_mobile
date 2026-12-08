package com.exteragram.messenger.ghost;

import java.util.Map;
import java.util.TreeMap;

/**
 * Per-chat Ghost Mode choices: read receipts and typing can follow the global switch, be forced on or forced off
 * for one chat. Storage: {@code "<ownerId>:<dialogId>=<RT>,<dialogId>=<RT>;<ownerId>:..."}, so accounts never share
 * a choice. R and T are 0 (follow global), 1 (hidden) or 2 (visible).
 */
public final class GhostOverrides {

    public static final int KIND_READ = 0;
    public static final int KIND_TYPING = 1;

    public static final int FOLLOW_GLOBAL = 0;
    public static final int FORCE_HIDDEN = 1;
    public static final int FORCE_VISIBLE = 2;

    private GhostOverrides() {
    }

    public static int sanitize(int value) {
        return value == FORCE_HIDDEN || value == FORCE_VISIBLE ? value : FOLLOW_GLOBAL;
    }

    /** True when the signal is suppressed in this chat. */
    public static boolean resolve(boolean globalHidden, int override) {
        if (override == FORCE_HIDDEN) {
            return true;
        }
        if (override == FORCE_VISIBLE) {
            return false;
        }
        return globalHidden;
    }

    public static Map<Long, int[]> parse(String raw, long ownerId) {
        Map<Long, int[]> out = new TreeMap<>();
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        for (String block : raw.split(";")) {
            int colon = block.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            try {
                if (Long.parseLong(block.substring(0, colon)) != ownerId) {
                    continue;
                }
                String entries = block.substring(colon + 1);
                if (entries.isEmpty()) {
                    continue;
                }
                for (String entry : entries.split(",")) {
                    int eq = entry.indexOf('=');
                    if (eq <= 0 || entry.length() != eq + 3) {
                        continue;
                    }
                    int r = Character.digit(entry.charAt(eq + 1), 10);
                    int t = Character.digit(entry.charAt(eq + 2), 10);
                    if (r < 0 || t < 0) {
                        continue;
                    }
                    int[] values = {sanitize(r), sanitize(t)};
                    if (values[0] != FOLLOW_GLOBAL || values[1] != FOLLOW_GLOBAL) {
                        out.put(Long.parseLong(entry.substring(0, eq).trim()), values);
                    }
                }
            } catch (NumberFormatException ignore) {
                // A damaged block is dropped rather than applying a choice to the wrong chat.
            }
        }
        return out;
    }

    public static String serialize(String raw, long ownerId, Map<Long, int[]> map) {
        StringBuilder sb = new StringBuilder();
        if (raw != null && !raw.isEmpty()) {
            for (String block : raw.split(";")) {
                int colon = block.indexOf(':');
                if (colon <= 0) {
                    continue;
                }
                try {
                    if (Long.parseLong(block.substring(0, colon)) == ownerId) {
                        continue;
                    }
                } catch (NumberFormatException e) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append(';');
                }
                sb.append(block);
            }
        }
        if (map != null && !map.isEmpty()) {
            StringBuilder own = new StringBuilder();
            for (Map.Entry<Long, int[]> e : new TreeMap<>(map).entrySet()) {
                int[] v = e.getValue();
                if (v == null || v.length < 2 || sanitize(v[0]) == FOLLOW_GLOBAL && sanitize(v[1]) == FOLLOW_GLOBAL) {
                    continue;
                }
                if (own.length() > 0) {
                    own.append(',');
                }
                own.append(e.getKey()).append('=').append(sanitize(v[0])).append(sanitize(v[1]));
            }
            if (own.length() > 0) {
                if (sb.length() > 0) {
                    sb.append(';');
                }
                sb.append(ownerId).append(':').append(own);
            }
        }
        return sb.toString();
    }

    public static int get(Map<Long, int[]> map, long dialogId, int kind) {
        int[] v = map != null ? map.get(dialogId) : null;
        return v == null || kind < 0 || kind > 1 ? FOLLOW_GLOBAL : sanitize(v[kind]);
    }

    public static void put(Map<Long, int[]> map, long dialogId, int kind, int value) {
        if (dialogId == 0L || kind < 0 || kind > 1) {
            return;
        }
        int[] v = map.get(dialogId);
        if (v == null) {
            v = new int[2];
        } else {
            v = v.clone();
        }
        v[kind] = sanitize(value);
        if (v[0] == FOLLOW_GLOBAL && v[1] == FOLLOW_GLOBAL) {
            map.remove(dialogId);
        } else {
            map.put(dialogId, v);
        }
    }
}
