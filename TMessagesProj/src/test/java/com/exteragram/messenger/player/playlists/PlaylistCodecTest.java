package com.exteragram.messenger.player.playlists;

import java.io.IOException;
import java.util.List;
import static com.exteragram.messenger.player.playlists.PlaylistLibrary.*;

public final class PlaylistCodecTest {
    public static void main(String[] args) throws Exception {
        State state = new State(1, 123, List.of(new Playlist("one", "Музыка", 45,
                List.of(new TrackRef(new TrackKey(123, -1009, 8), 77, "snapshot", "Трек", "Author")))));
        check(PlaylistCodec.decode(PlaylistCodec.encode(state)).equals(state), "JSON round trip must preserve identity and order");
        String raw = PlaylistCodec.encode(state).replace("\"tracks\":[", "\"tracks\":[null,{\"bad\":true},");
        check(PlaylistCodec.decode(raw).equals(state), "bad track records must not destroy valid neighbours");
        boolean rejected = false;
        try { PlaylistCodec.decode("{\"schema\":1,\"owner\":123.5,\"playlists\":[]}"); }
        catch (IOException expected) { rejected = true; }
        check(rejected, "fractional account identity must not be silently truncated");
        rejected = false;
        try { PlaylistCodec.decode("broken-json"); } catch (IOException expected) { rejected = true; }
        check(rejected, "malformed root must fail without returning an empty library");
        rejected = false;
        try { PlaylistCodec.decodeForOwner(PlaylistCodec.encode(state), 456); }
        catch (IOException expected) { rejected = true; }
        check(rejected, "backup from another owner must not be reassigned to active account");
        check(PlaylistCodec.decodeForOwner(PlaylistCodec.encode(state), 123).equals(state), "own backup must be accepted");
        State deleted = new State(1, 123, List.of(new Playlist("one", "list", 1,
            List.of(new TrackRef(new TrackKey(123, -1009, 8), 77, "snapshot", "title", "author", true)))));
        check(PlaylistCodec.decodeForOwner(PlaylistCodec.encode(deleted), 123).equals(deleted), "authoritative unavailable state survives JSON backup/restart");
        System.out.println("Playlist codec: 7 behavioral assertions passed");
    }
    static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
