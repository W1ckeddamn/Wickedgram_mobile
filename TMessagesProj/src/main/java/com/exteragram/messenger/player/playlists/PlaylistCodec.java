package com.exteragram.messenger.player.playlists;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import static com.exteragram.messenger.player.playlists.PlaylistLibrary.*;

public final class PlaylistCodec {
    private PlaylistCodec() { }
    public static String encode(State state) throws IOException {
        try {
            JSONObject root = new JSONObject().put("schema", state.schemaVersion()).put("owner", state.ownerId());
            JSONArray lists = new JSONArray();
            for (Playlist list : state.playlists()) {
                JSONArray tracks = new JSONArray();
                for (TrackRef track : list.tracks()) tracks.put(new JSONObject()
                    .put("owner", track.key().ownerId()).put("dialog", track.key().dialogId()).put("message", track.key().messageId())
                    .put("document", track.documentId()).put("snapshot", track.snapshot()).put("title", track.title()).put("author", track.author()).put("unavailable", track.unavailable()));
                lists.put(new JSONObject().put("id", list.id()).put("title", list.title()).put("created", list.createdAt()).put("tracks", tracks));
            }
            return root.put("playlists", lists).toString();
        } catch (JSONException e) { throw new IOException("Invalid playlist state", e); }
    }
    public static State decodeForOwner(String raw, long owner) throws IOException {
        State state = decode(raw);
        if (owner <= 0 || state.ownerId() != owner || state.schemaVersion() != SCHEMA_VERSION)
            throw new IOException("Foreign owner or unsupported playlist schema");
        return state;
    }
    public static State decode(String raw) throws IOException {
        try {
            JSONObject root = new JSONObject(raw);
            ArrayList<Playlist> lists = new ArrayList<>();
            JSONArray values = root.getJSONArray("playlists");
            for (int i = 0; i < values.length(); i++) {
                JSONObject list = values.optJSONObject(i);
                if (list == null) continue;
                try {
                    ArrayList<TrackRef> tracks = new ArrayList<>();
                    JSONArray items = list.getJSONArray("tracks");
                    for (int j = 0; j < items.length(); j++) {
                        JSONObject track = items.optJSONObject(j);
                        if (track == null) continue;
                        try {
                            tracks.add(new TrackRef(new TrackKey(exactLong(track, "owner"), exactLong(track, "dialog"), exactInt(track, "message")),
                                exactLong(track, "document"), track.getString("snapshot"), track.optString("title"), track.optString("author"), track.optBoolean("unavailable", false)));
                        } catch (JSONException ignored) { }
                    }
                    lists.add(new Playlist(list.getString("id"), list.getString("title"), list.optLong("created"), tracks));
                } catch (JSONException ignored) { }
            }
            return new State(exactInt(root, "schema"), exactLong(root, "owner"), lists);
        } catch (JSONException e) { throw new IOException("Unreadable playlist library; original data retained", e); }
    }
    private static long exactLong(JSONObject object, String key) throws JSONException {
        try { return Long.parseLong(object.get(key).toString()); }
        catch (NumberFormatException e) { throw new JSONException("Non-integral identity: " + key); }
    }
    private static int exactInt(JSONObject object, String key) throws JSONException {
        long value = exactLong(object, key);
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) throw new JSONException("Identity out of range: " + key);
        return (int) value;
    }

}
