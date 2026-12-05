package com.exteragram.messenger.player.playlists;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.exteragram.messenger.player.playlists.PlaylistLibrary.Playlist;
import com.exteragram.messenger.player.playlists.PlaylistLibrary.State;
import com.exteragram.messenger.player.playlists.PlaylistLibrary.TrackKey;
import com.exteragram.messenger.player.playlists.PlaylistLibrary.TrackRef;

/** Host-runnable behavioral tests; no Android runtime or third-party test dependency. */
public final class PlaylistLibraryTest {
    private static int passed;

    private static final class MemoryStorage implements PlaylistLibrary.Storage {
        State saved;
        int writes;
        boolean failWrites;

        public State read() { return saved; }
        public void write(State state) throws IOException {
            if (failWrites) throw new IOException("disk unavailable");
            saved = state;
            writes++;
        }
    }

    private static TrackRef track(long owner, long dialog, int message) {
        return new TrackRef(new TrackKey(owner, dialog, message), 42L,
                "snapshot-" + dialog + "-" + message, "Track " + message, "Artist");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void sameMessageDifferentDialogIsNotDuplicate() throws Exception {
        PlaylistLibrary library = new PlaylistLibrary(101, new MemoryStorage());
        Playlist list = library.create("Music");
        check(library.addTrack(list.id(), track(101, -10, 7)), "first track rejected");
        check(library.addTrack(list.id(), track(101, -20, 7)), "same mid/document in another dialog rejected");
        check(library.getPlaylist(list.id()).tracks().size() == 2, "dialog identity collapsed");
    }

    private static void sameMessageIsDuplicate() throws Exception {
        MemoryStorage storage = new MemoryStorage();
        PlaylistLibrary library = new PlaylistLibrary(101, storage);
        Playlist list = library.create("Music");
        library.addTrack(list.id(), track(101, 10, 7));
        int writes = storage.writes;
        check(!library.addTrack(list.id(), track(101, 10, 7)), "duplicate inserted");
        check(storage.writes == writes, "no-op duplicate unexpectedly persisted");
    }

    private static void libraryReloadPreservesOrder() throws Exception {
        MemoryStorage storage = new MemoryStorage();
        PlaylistLibrary library = new PlaylistLibrary(101, storage);
        Playlist list = library.create("  Road trip  ");
        library.addTrack(list.id(), track(101, 100, 90));
        library.addTrack(list.id(), track(101, 200, 2));
        Playlist restored = new PlaylistLibrary(101, storage).getPlaylist(list.id());
        check(restored.title().equals("Road trip"), "title was not normalized");
        check(restored.tracks().get(0).key().messageId() == 90, "order sorted by message ID");
        check(restored.tracks().get(1).key().dialogId() == 200, "second track changed");
    }

    private static void ownerMismatchDoesNotLoad() throws Exception {
        MemoryStorage storage = new MemoryStorage();
        PlaylistLibrary library = new PlaylistLibrary(101, storage);
        library.create("Private");
        int writes = storage.writes;
        try {
            new PlaylistLibrary(202, storage);
            throw new AssertionError("another owner loaded the library");
        } catch (IllegalStateException expected) {
            check(storage.writes == writes, "owner mismatch overwrote stored library");
        }
    }

    private static void foreignTrackIsRejected() throws Exception {
        PlaylistLibrary library = new PlaylistLibrary(101, new MemoryStorage());
        Playlist list = library.create("Music");
        try {
            library.addTrack(list.id(), track(202, 10, 7));
            throw new AssertionError("another account's track was accepted");
        } catch (IllegalArgumentException expected) {
            check(library.getPlaylist(list.id()).tracks().isEmpty(), "foreign track leaked");
        }
    }

    private static void renameRejectsBlank() throws Exception {
        PlaylistLibrary library = new PlaylistLibrary(101, new MemoryStorage());
        Playlist list = library.create("Original");
        try {
            library.rename(list.id(), " \t ");
            throw new AssertionError("blank title accepted");
        } catch (IllegalArgumentException expected) {
            check(library.getPlaylist(list.id()).title().equals("Original"), "failed rename changed title");
        }
    }

    private static void corruptRecordDoesNotDestroyOtherEntries() throws Exception {
        MemoryStorage storage = new MemoryStorage();
        Playlist good = new Playlist("good", "Valid", 1L,
                Arrays.asList(track(101, 10, 1), null, track(202, 10, 2), track(101, 10, 1)));
        storage.saved = new State(1, 101, Arrays.asList(null,
                new Playlist("", "Broken", 2L, List.of()), good,
                new Playlist("good", "Duplicate ID", 3L, List.of())));
        PlaylistLibrary restored = new PlaylistLibrary(101, storage);
        check(restored.getPlaylists().size() == 1, "valid record lost or corrupt record retained");
        check(restored.getPlaylist("good").tracks().size() == 1, "invalid/duplicate tracks retained");
        check(storage.writes == 0, "reading damaged entries silently overwrote disk");
    }

    private static void failedWriteDoesNotMutateMemory() throws Exception {
        MemoryStorage storage = new MemoryStorage();
        PlaylistLibrary library = new PlaylistLibrary(101, storage);
        Playlist list = library.create("Original");
        storage.failWrites = true;
        try {
            library.rename(list.id(), "Lost rename");
            throw new AssertionError("write failure was ignored");
        } catch (IOException expected) {
            check(library.getPlaylist(list.id()).title().equals("Original"), "unsaved rename visible in memory");
        }
    }

    private static void snapshotsCannotMutateLibrary() throws Exception {
        PlaylistLibrary library = new PlaylistLibrary(101, new MemoryStorage());
        Playlist list = library.create("Music");
        library.addTrack(list.id(), track(101, 1, 1));
        try {
            library.getPlaylist(list.id()).tracks().clear();
            throw new AssertionError("track snapshot is mutable");
        } catch (UnsupportedOperationException expected) { }
        library.rename(list.id(), "Updated");
        check(list.title().equals("Music") && list.tracks().isEmpty(), "old snapshot mutated");
        check(library.getPlaylist(list.id()).tracks().size() == 1, "snapshot removal changed library");
    }

    private static void deleteAndRemoveSurviveReload() throws Exception {
        MemoryStorage storage = new MemoryStorage();
        PlaylistLibrary library = new PlaylistLibrary(101, storage);
        Playlist list = library.create("Music");
        Playlist removed = library.create("Remove me");
        TrackRef first = track(101, 1, 1), second = track(101, 2, 1);
        library.addTrack(list.id(), first);
        library.addTrack(list.id(), second);
        check(library.removeTrack(list.id(), first.key()), "remove rejected");
        check(library.delete(removed.id()), "delete rejected");
        PlaylistLibrary restored = new PlaylistLibrary(101, storage);
        check(restored.getPlaylist(removed.id()) == null, "deleted playlist returned");
        check(restored.getPlaylist(list.id()).tracks().equals(List.of(second)), "wrong track removed");
    }

    private static void unsupportedSchemaIsNotOverwritten() throws Exception {
        MemoryStorage storage = new MemoryStorage();
        storage.saved = new State(99, 101, List.of());
        try {
            new PlaylistLibrary(101, storage);
            throw new AssertionError("future schema silently accepted");
        } catch (IllegalStateException expected) {
            check(storage.writes == 0, "future schema overwritten");
        }
    }

    private static void unknownIdsDoNotWrite() throws Exception {
        MemoryStorage storage = new MemoryStorage();
        PlaylistLibrary library = new PlaylistLibrary(101, storage);
        check(!library.delete("missing"), "unknown delete succeeded");
        check(!library.rename("missing", "Name"), "unknown rename succeeded");
        check(!library.removeTrack("missing", track(101, 1, 1).key()), "unknown remove succeeded");
        check(storage.writes == 0, "unknown mutation wrote storage");
    }

    @FunctionalInterface private interface Test { void run() throws Exception; }
    private static void run(String name, Test test) throws Exception {
        test.run();
        passed++;
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) throws Exception {
        run("sameMessageDifferentDialogIsNotDuplicate", PlaylistLibraryTest::sameMessageDifferentDialogIsNotDuplicate);
        run("sameMessageIsDuplicate", PlaylistLibraryTest::sameMessageIsDuplicate);
        run("libraryReloadPreservesOrder", PlaylistLibraryTest::libraryReloadPreservesOrder);
        run("ownerMismatchDoesNotLoad", PlaylistLibraryTest::ownerMismatchDoesNotLoad);
        run("foreignTrackIsRejected", PlaylistLibraryTest::foreignTrackIsRejected);
        run("renameRejectsBlank", PlaylistLibraryTest::renameRejectsBlank);
        run("corruptRecordDoesNotDestroyOtherEntries", PlaylistLibraryTest::corruptRecordDoesNotDestroyOtherEntries);
        run("failedWriteDoesNotMutateMemory", PlaylistLibraryTest::failedWriteDoesNotMutateMemory);
        run("snapshotsCannotMutateLibrary", PlaylistLibraryTest::snapshotsCannotMutateLibrary);
        run("deleteAndRemoveSurviveReload", PlaylistLibraryTest::deleteAndRemoveSurviveReload);
        run("unsupportedSchemaIsNotOverwritten", PlaylistLibraryTest::unsupportedSchemaIsNotOverwritten);
        run("unknownIdsDoNotWrite", PlaylistLibraryTest::unknownIdsDoNotWrite);
        System.out.println("Playlist model: " + passed + " behavioral tests passed");
    }
}
