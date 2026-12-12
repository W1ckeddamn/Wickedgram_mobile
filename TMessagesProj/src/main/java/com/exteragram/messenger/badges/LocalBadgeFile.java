package com.exteragram.messenger.badges;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;

/** A portable list of personal labels. Never feeds the server's profile or trust APIs. */
public final class LocalBadgeFile {
    public static final int MAX_BYTES = 512 * 1024;
    public final long ownerId;
    public final LinkedHashSet<Long> admins = new LinkedHashSet<>();
    public final LinkedHashMap<Long, Badge> badges = new LinkedHashMap<>();

    public record Badge(long userId, String title, String description, int iconType, long customEmojiDocumentId, int color) {}

    public LocalBadgeFile(long ownerId) {
        this.ownerId = ownerId;
    }

    public boolean canEdit(long userId) {
        return userId > 0 && (userId == ownerId || admins.contains(userId));
    }

    public static String read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) != -1;) {
            if (n > MAX_BYTES - out.size()) throw new IOException("Large badge list");
            out.write(buf, 0, n);
        }
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(out.toByteArray())).toString();
    }

    private static long id(Object value) throws JSONException {
        if (value instanceof Integer || value instanceof Long) {
            long n = ((Number) value).longValue();
            if (n > 0) return n;
        }
        throw new JSONException("Invalid ID");
    }

    private static String text(JSONObject o, String key, int max) throws JSONException {
        Object value = o.has(key) ? o.get(key) : "";
        if (!(value instanceof String s) || s.length() > max || s.matches("(?s).*[\\p{Cc}\\p{Cf}].*")) {
            throw new JSONException("Invalid label");
        }
        return s.trim();
    }

    public static LocalBadgeFile parse(String json, long defaultOwner) throws JSONException {
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) throw new JSONException("Large list");
        JSONObject obj = new JSONObject(json);
        if (obj.optInt("version", 1) != 1) throw new JSONException("Unknown version");
        LocalBadgeFile file = new LocalBadgeFile(obj.has("ownerId") ? id(obj.get("ownerId")) : id(defaultOwner));
        JSONArray admins = obj.has("admins") ? obj.getJSONArray("admins") : new JSONArray();
        JSONArray badges = obj.getJSONArray("badges");
        if (admins.length() > 100 || badges.length() > 1000) throw new JSONException("List limit");
        for (int i = 0; i < admins.length(); i++) {
            long admin = id(admins.get(i));
            if (admin != file.ownerId) file.admins.add(admin);
        }
        for (int i = 0; i < badges.length(); i++) {
            JSONObject entry = badges.getJSONObject(i);
            long uid = id(entry.get("userId"));
            String title = text(entry, "title", 64);
            if (title.isEmpty() || file.badges.containsKey(uid)) throw new JSONException("Invalid entry");
            file.badges.put(uid, new Badge(uid, title, text(entry, "description", 256), entry.optInt("iconType", 1),
                    entry.optLong("customEmojiDocumentId", 0L), entry.optInt("color", 0)));
        }
        return file;
    }

    public String encode() throws JSONException {
        JSONArray entries = new JSONArray();
        for (Badge badge : badges.values()) {
            entries.put(new JSONObject().put("userId", badge.userId).put("title", badge.title)
                    .put("description", badge.description).put("iconType", badge.iconType)
                    .put("customEmojiDocumentId", badge.customEmojiDocumentId).put("color", badge.color));
        }
        return new JSONObject().put("version", 1).put("ownerId", ownerId)
                .put("admins", new JSONArray(admins)).put("badges", entries).toString();
    }
}
