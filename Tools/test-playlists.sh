#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="build/playlist-tests"
mkdir -p "$out"
main="TMessagesProj/src/main/java/com/exteragram/messenger/player/playlists"
tests="TMessagesProj/src/test/java/com/exteragram/messenger/player/playlists"
javac --release 17 -encoding UTF-8 -d "$out" "$main/PlaylistLibrary.java" "$tests/PlaylistLibraryTest.java" "$main/PlaylistQueue.java" "$tests/PlaylistQueueTest.java"
java -cp "$out" com.exteragram.messenger.player.playlists.PlaylistLibraryTest
java -cp "$out" com.exteragram.messenger.player.playlists.PlaylistQueueTest
json="$out/json.jar"
if [ ! -f "$json" ]; then
  curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$json"
fi
printf '%s  %s\n' 3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed "$json" | sha256sum -c -
classpath="$out:$json"
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) classpath="$out;$json";; esac
javac --release 17 -encoding UTF-8 -cp "$classpath" -d "$out" "$main/PlaylistCodec.java" "$tests/PlaylistCodecTest.java"
java -cp "$classpath" com.exteragram.messenger.player.playlists.PlaylistCodecTest
javac --release 17 -encoding UTF-8 -cp "$out" -d "$out" "$main/PlaylistPolicy.java" "$tests/PlaylistPolicyTest.java"
java -cp "$out" com.exteragram.messenger.player.playlists.PlaylistPolicyTest
