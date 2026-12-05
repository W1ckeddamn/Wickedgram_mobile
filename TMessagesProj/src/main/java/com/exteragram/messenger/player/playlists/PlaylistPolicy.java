package com.exteragram.messenger.player.playlists;

/** Rules shared by async resolution and owner-specific UI callbacks. */
public final class PlaylistPolicy {
 private PlaylistPolicy() { }
 public static boolean canPublish(int account, long owner, int selectedAccount, long currentOwner, boolean activated) {
  return owner > 0 && account == selectedAccount && owner == currentOwner && activated;
 }
 public static boolean backupFits(long libraryCharacters, long encodedFileBytes) {
  return libraryCharacters <= 1024 * 1024 && encodedFileBytes <= 4 * 1024 * 1024;
 }
 public static boolean available(boolean deleted, boolean confirmed, boolean cached, boolean online) {
  return !deleted && (confirmed || !online && cached);
 }
}
