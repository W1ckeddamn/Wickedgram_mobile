package com.exteragram.messenger.player.playlists;

import java.util.List;
import static com.exteragram.messenger.player.playlists.PlaylistLibrary.TrackKey;

public final class PlaylistQueueTest {
    record Song(TrackKey key, String label) { }
    public static void main(String[] args) {
        Song a = new Song(new TrackKey(1, 10, 5), "a");
        Song b = new Song(new TrackKey(1, 20, 5), "b");
        Song active = new Song(a.key(), "active");
        var result = PlaylistQueue.select(List.of(b, a), a.key(), active, Song::key);
        check(result.selected() == active, "same-current-track must reuse active object");
        check(result.messages().equals(List.of(b, active)), "must replace queue in exact order");
        check(result.selectedIndex() == 1, "composite identity must select correct dialog");
        check(PlaylistQueue.select(List.of(b), a.key(), active, Song::key) == null,
            "missing selected identity must not play adjacent available row");
        check(PlaylistQueue.select(List.of(a), new TrackKey(2, 10, 5), null, Song::key) == null,
            "must not select another account owner");
        boolean immutable = false;
        try { result.messages().clear(); } catch (UnsupportedOperationException expected) { immutable = true; }
        check(immutable, "result must be immutable");
        check(PlaylistQueue.reuseActive(a, active, Song::key) == active,
            "destination chat queue must keep reconstructed active instance for shuffle transitions");
        check(PlaylistQueue.reuseActive(b, active, Song::key) == b, "different dialogs must not be substituted");
        System.out.println("Playlist queue: 8 behavioral assertions passed");
    }
    static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
