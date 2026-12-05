package com.exteragram.messenger.player.playlists;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Account-owner scoped playlist rules, independent of Android and Telegram runtime objects. */
public final class PlaylistLibrary {
    public static final int SCHEMA_VERSION = 1;

    public interface Storage {
        State read() throws IOException;
        void write(State state) throws IOException;
    }

    public record TrackKey(long ownerId, long dialogId, int messageId) { }

    public record TrackRef(TrackKey key, long documentId, String snapshot, String title, String author, boolean unavailable) {
        public TrackRef(TrackKey key, long documentId, String snapshot, String title, String author) {
            this(key, documentId, snapshot, title, author, false);
        }
        public TrackRef {
            snapshot = snapshot == null ? "" : snapshot;
            title = title == null ? "" : title;
            author = author == null ? "" : author;
        }
    }

    public record Playlist(String id, String title, long createdAt, List<TrackRef> tracks) {
        public Playlist { tracks = immutableCopy(tracks); }
    }

    public record State(int schemaVersion, long ownerId, List<Playlist> playlists) {
        public State { playlists = immutableCopy(playlists); }
    }

    private final long ownerId;
    private final Storage storage;
    private State state;

    public PlaylistLibrary(long ownerId, Storage storage) throws IOException {
        if (ownerId <= 0) throw new IllegalArgumentException("An activated account owner is required");
        this.ownerId = ownerId;
        this.storage = Objects.requireNonNull(storage);
        State loaded = storage.read();
        if (loaded == null) {
            state = new State(SCHEMA_VERSION, ownerId, List.of());
        } else {
            if (loaded.ownerId() != ownerId) throw new IllegalStateException("Playlist owner mismatch");
            if (loaded.schemaVersion() != SCHEMA_VERSION) throw new IllegalStateException("Unsupported playlist schema");
            state = sanitize(loaded);
        }
    }

    public synchronized List<Playlist> getPlaylists() { return state.playlists(); }
    public synchronized State snapshot() { return state; }

    public synchronized Playlist getPlaylist(String id) {
        int index = indexOf(id);
        return index < 0 ? null : state.playlists().get(index);
    }

    public synchronized Playlist create(String title) throws IOException {
        Playlist list = new Playlist(UUID.randomUUID().toString(), normalizedTitle(title),
                System.currentTimeMillis(), List.of());
        ArrayList<Playlist> next = new ArrayList<>(state.playlists());
        next.add(list);
        persist(next);
        return list;
    }

    public synchronized boolean rename(String id, String title) throws IOException {
        String normalized = normalizedTitle(title);
        int index = indexOf(id);
        if (index < 0) return false;
        Playlist previous = state.playlists().get(index);
        if (previous.title().equals(normalized)) return true;
        replace(index, new Playlist(previous.id(), normalized, previous.createdAt(), previous.tracks()));
        return true;
    }

    public synchronized boolean delete(String id) throws IOException {
        int index = indexOf(id);
        if (index < 0) return false;
        ArrayList<Playlist> next = new ArrayList<>(state.playlists());
        next.remove(index);
        persist(next);
        return true;
    }

    public synchronized boolean addTrack(String id, TrackRef track) throws IOException {
        if (!validTrack(track)) throw new IllegalArgumentException("Invalid track or foreign owner");
        int index = indexOf(id);
        if (index < 0) return false;
        Playlist previous = state.playlists().get(index);
        for (TrackRef stored : previous.tracks()) {
            if (stored.key().equals(track.key())) return false;
        }
        ArrayList<TrackRef> tracks = new ArrayList<>(previous.tracks());
        tracks.add(track);
        replace(index, new Playlist(previous.id(), previous.title(), previous.createdAt(), tracks));
        return true;
    }

    public synchronized boolean removeTrack(String id, TrackKey key) throws IOException {
        int index = indexOf(id);
        if (index < 0 || key == null) return false;
        Playlist previous = state.playlists().get(index);
        ArrayList<TrackRef> tracks = new ArrayList<>(previous.tracks());
        if (!tracks.removeIf(track -> track.key().equals(key))) return false;
        replace(index, new Playlist(previous.id(), previous.title(), previous.createdAt(), tracks));
        return true;
    }

    public synchronized void markUnavailable(TrackKey key) throws IOException {
        ArrayList<Playlist> next = new ArrayList<>();
        boolean changed = false;
        for (Playlist list : state.playlists()) {
            ArrayList<TrackRef> tracks = new ArrayList<>();
            for (TrackRef track : list.tracks()) {
                if (track.key().equals(key) && !track.unavailable()) {
                    track = new TrackRef(track.key(), track.documentId(), track.snapshot(), track.title(), track.author(), true);
                    changed = true;
                }
                tracks.add(track);
            }
            next.add(new Playlist(list.id(), list.title(), list.createdAt(), tracks));
        }
        if (changed) persist(next);
    }

    private int indexOf(String id) {
        if (id == null) return -1;
        for (int i = 0; i < state.playlists().size(); i++) {
            if (id.equals(state.playlists().get(i).id())) return i;
        }
        return -1;
    }

    private void replace(int index, Playlist playlist) throws IOException {
        ArrayList<Playlist> next = new ArrayList<>(state.playlists());
        next.set(index, playlist);
        persist(next);
    }

    private void persist(List<Playlist> playlists) throws IOException {
        State next = new State(SCHEMA_VERSION, ownerId, playlists);
        // A failed write must not appear as a completed edit in the UI or subsequent reads.
        storage.write(next);
        state = next;
    }

    private State sanitize(State loaded) {
        ArrayList<Playlist> playlists = new ArrayList<>();
        HashSet<String> ids = new HashSet<>();
        for (Playlist playlist : loaded.playlists()) {
            if (playlist == null || playlist.id() == null || playlist.id().isBlank()
                    || playlist.title() == null || playlist.title().isBlank() || !ids.add(playlist.id())) continue;
            ArrayList<TrackRef> tracks = new ArrayList<>();
            HashSet<TrackKey> keys = new HashSet<>();
            for (TrackRef track : playlist.tracks()) {
                if (validTrack(track) && keys.add(track.key())) tracks.add(track);
            }
            playlists.add(new Playlist(playlist.id(), playlist.title().trim(), playlist.createdAt(), tracks));
        }
        return new State(SCHEMA_VERSION, ownerId, playlists);
    }

    private boolean validTrack(TrackRef track) {
        return track != null && track.key() != null && track.key().ownerId() == ownerId
                && track.key().dialogId() != 0 && track.key().messageId() > 0
                && track.documentId() > 0 && !track.snapshot().isEmpty();
    }

    private static String normalizedTitle(String title) {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Playlist name cannot be blank");
        return title.trim();
    }

    private static <T> List<T> immutableCopy(List<T> values) {
        return values == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(values));
    }
}
