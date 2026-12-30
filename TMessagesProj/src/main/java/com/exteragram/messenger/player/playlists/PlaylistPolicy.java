package com.exteragram.messenger.player.playlists;

/** Rules shared by async resolution and owner-specific UI callbacks. */
public final class PlaylistPolicy {
 private PlaylistPolicy() { }
 public static final class VersionGate {
  private final java.util.concurrent.atomic.AtomicLong version = new java.util.concurrent.atomic.AtomicLong();
  public long token() { return version.get(); }
  public void changed() { version.incrementAndGet(); }
  public boolean isCurrent(long token) { return token == version.get(); }
 }
 public static boolean canPublish(int account, long owner, int selectedAccount, long currentOwner, boolean activated) {
  return owner > 0 && account == selectedAccount && owner == currentOwner && activated;
 }
 public static boolean backupFits(long libraryCharacters, long encodedFileBytes) {
  return libraryCharacters <= 1024 * 1024 && encodedFileBytes <= 4 * 1024 * 1024;
 }
 /** Row of a track in a list that shows the queue as is (direct) or from its end; -1 when it is not there. */
 public static int listPosition(int index, int size, boolean direct, boolean header) {
  if (index < 0 || index >= size) return -1;
  return (direct ? index : size - 1 - index) + (header ? 1 : 0);
 }
 /** "Track N of M". A shuffled queue is played from its end, so the number follows the playing order. */
 public static int trackNumber(int index, int loaded, int total, boolean direct, boolean shuffled) {
  return shuffled || !direct ? loaded - index : total - loaded + index + 1;
 }
 public static boolean available(boolean deleted, boolean confirmed, boolean cached, boolean online) {
  return !deleted && (confirmed || !online && cached);
 }
}
