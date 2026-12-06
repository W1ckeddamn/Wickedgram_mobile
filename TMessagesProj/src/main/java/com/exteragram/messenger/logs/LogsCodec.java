package com.exteragram.messenger.logs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure Java serializers and bounded cache helpers for real-name cache and read-date cache. */
public final class LogsCodec {

    public static final int DEFAULT_MAX_REAL_NAMES = 5000;

    public static final class ReadParticipantRecord {
        public final long userId;
        public final int date;

        public ReadParticipantRecord(long userId, int date) {
            this.userId = userId;
            this.date = Math.max(0, date);
        }
    }

    private LogsCodec() {
    }

    public static String formatFullName(String firstName, String lastName) {
        String f = firstName != null ? firstName.trim() : "";
        String l = lastName != null ? lastName.trim() : "";
        if (f.isEmpty()) {
            return l;
        }
        if (l.isEmpty()) {
            return f;
        }
        return f + " " + l;
    }

    public static void trimLruToMax(Map<Long, String> lruMap, int maxEntries) {
        if (lruMap == null || maxEntries <= 0) {
            return;
        }
        while (lruMap.size() > maxEntries) {
            Long oldestKey = lruMap.keySet().iterator().next();
            lruMap.remove(oldestKey);
        }
    }

    public static String serializeRealNameMap(Map<Long, String> map) {
        JSONObject obj = new JSONObject();
        if (map != null) {
            for (Map.Entry<Long, String> entry : map.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    try {
                        obj.put(String.valueOf(entry.getKey()), entry.getValue());
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return obj.toString();
    }

    public static LinkedHashMap<Long, String> parseRealNameMap(String rawJson, int maxEntries) {
        LinkedHashMap<Long, String> map = new LinkedHashMap<>(64, 0.75f, true);
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return map;
        }
        try {
            JSONObject obj = new JSONObject(rawJson);
            JSONArray names = obj.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String key = names.optString(i, "");
                    if (key.isEmpty()) {
                        continue;
                    }
                    long uid = Long.parseLong(key);
                    String val = obj.optString(key, "").trim();
                    if (uid > 0L && !val.isEmpty()) {
                        map.put(uid, val);
                    }
                }
            }
            trimLruToMax(map, maxEntries > 0 ? maxEntries : DEFAULT_MAX_REAL_NAMES);
        } catch (Exception ignored) {
        }
        return map;
    }

    public static String serializeGroupReadDates(List<ReadParticipantRecord> peers) {
        JSONArray arr = new JSONArray();
        if (peers != null) {
            for (ReadParticipantRecord p : peers) {
                if (p == null || p.userId == 0L) {
                    continue;
                }
                JSONObject o = new JSONObject();
                try {
                    o.put("u", p.userId);
                    o.put("d", p.date);
                    arr.put(o);
                } catch (Exception ignored) {
                }
            }
        }
        return arr.toString();
    }

    public static ArrayList<ReadParticipantRecord> parseGroupReadDates(String rawJson) {
        ArrayList<ReadParticipantRecord> list = new ArrayList<>();
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return list;
        }
        try {
            JSONArray arr = new JSONArray(rawJson);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                long uid = o.optLong("u", 0L);
                int date = o.optInt("d", 0);
                if (uid != 0L) {
                    list.add(new ReadParticipantRecord(uid, date));
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }
}
