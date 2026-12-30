#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=build/chat-tools
mkdir -p "$out"
jar="$out/re2j.jar"
if [ ! -f "$jar" ]; then
  curl --retry 3 -fsSL https://repo.maven.apache.org/maven2/com/google/re2j/re2j/1.8/re2j-1.8.jar -o "$jar"
fi
echo "7b52c72156dd7f98b3237a5b35c1d34fba381b21048c89208913ad80a45dfbd7  $jar" | sha256sum -c -
javac --release 17 -encoding UTF-8 -cp "$jar" -d "$out" \
  TMessagesProj/src/main/java/com/exteragram/messenger/utils/chats/ChatPattern.java \
  TMessagesProj/src/main/java/com/exteragram/messenger/player/MusicSource.java \
  TMessagesProj/src/main/java/com/exteragram/messenger/utils/chats/BulkDeletePolicy.java \
  TMessagesProj/src/main/java/com/exteragram/messenger/utils/chats/ChatSendPolicy.java \
  TMessagesProj/src/main/java/com/exteragram/messenger/utils/chats/MessageMenuOrder.java \
  Tools/chat-tests/ChatPatternTest.java \
  Tools/chat-tests/MessageMenuOrderTest.java
sep=:
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=';';; esac
java -ea -cp "$out$sep$jar" ChatPatternTest
java -ea -cp "$out$sep$jar" MessageMenuOrderTest
