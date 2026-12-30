package com.exteragram.messenger.player.playlists;
public final class PlaylistPolicyTest {
 public static void main(String[] args) throws Exception {
  check(PlaylistPolicy.canPublish(0, 100, 0, 100, true), "active owner");
  check(!PlaylistPolicy.canPublish(0, 100, 1, 100, true), "account switch must hide old owner even while activated");
  check(!PlaylistPolicy.canPublish(0, 100, 0, 200, true), "slot reuse");
  check(!PlaylistPolicy.canPublish(0, 100, 0, 100, false), "logout");
  check(!PlaylistPolicy.available(true, false, true, false), "authoritatively deleted cached audio must remain unavailable");
  check(!PlaylistPolicy.available(false, false, false, true), "online snapshot alone is not authoritative");
  check(PlaylistPolicy.available(false, true, false, true), "server confirmed audio");
  check(PlaylistPolicy.available(false, false, true, false), "offline cached audio");
  check(!PlaylistPolicy.available(false, false, false, false), "offline uncached audio");
  class Memory implements PlaylistLibrary.Storage {
   PlaylistLibrary.State value;
   public PlaylistLibrary.State read() { return value; }
   public void write(PlaylistLibrary.State state) { value = state; }
  }
  Memory memory = new Memory();
  PlaylistLibrary lib = new PlaylistLibrary(100, memory);
  var list = lib.create("test");
  var key = new PlaylistLibrary.TrackKey(100, -20, 3);
  lib.addTrack(list.id(), new PlaylistLibrary.TrackRef(key, 30, "payload", "title", "author"));
  lib.markUnavailable(key);
  var restored = new PlaylistLibrary(100, memory).getPlaylist(list.id());
  check(restored.tracks().size() == 1 && restored.tracks().get(0).unavailable(), "deletion persists but retains row and selection identity");
  check(!PlaylistPolicy.backupFits(1048577, 50), "oversized library must be reported, not silently filtered");
  check(!PlaylistPolicy.backupFits(100, 4194305), "exported encoded file must fit import limit");
  check(PlaylistPolicy.backupFits(100, 1000), "bounded backup roundtrip");
  for (int size = 1; size <= 4; size++) for (int i = 0; i < size; i++) {
   check(PlaylistPolicy.listPosition(i, size, true, false) == i, "direct list");
   check(PlaylistPolicy.listPosition(i, size, false, false) == size - 1 - i, "reversed list scrolls to the same row the adapter binds");
   check(PlaylistPolicy.listPosition(i, size, false, true) == size - i, "header moves every row by one");
   check(PlaylistPolicy.trackNumber(i, size, size, true, false) == i + 1, "direct number");
   check(PlaylistPolicy.trackNumber(i, size, size, false, false) == size - i, "reversed number");
   check(PlaylistPolicy.trackNumber(i, size, size, true, true) == size - i, "shuffle counts in playing order");
  }
  check(PlaylistPolicy.listPosition(-1, 3, true, true) == -1 && PlaylistPolicy.listPosition(-1, 3, false, false) == -1, "missing track is not a row");
  check(PlaylistPolicy.trackNumber(2, 3, 3, false, true) == 1 && PlaylistPolicy.trackNumber(0, 3, 10, true, false) == 8, "first shuffled track; partly loaded chat");
  PlaylistPolicy.VersionGate gate = new PlaylistPolicy.VersionGate();
  long response = gate.token();
  gate.changed();
  check(!gate.isCurrent(response), "delete/restore/queue change must discard an older async response");
  check(gate.isCurrent(gate.token()), "new response generation may publish");
  System.out.println("Playlist policy: 15 behavioral assertions passed");
 }
 static void check(boolean condition, String message) { if(!condition) throw new AssertionError(message); }
}
