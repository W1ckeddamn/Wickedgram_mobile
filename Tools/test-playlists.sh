#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="build/playlist-tests"
mkdir -p "$out"
main="TMessagesProj/src/main/java/com/exteragram/messenger/player/playlists"
tests="TMessagesProj/src/test/java/com/exteragram/messenger/player/playlists"
javac --release 17 -encoding UTF-8 -d "$out" "$main/PlaylistLibrary.java" "$tests/PlaylistLibraryTest.java"
java -cp "$out" com.exteragram.messenger.player.playlists.PlaylistLibraryTest
