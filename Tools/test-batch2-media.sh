#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="build/batch2-tests"
mkdir -p "$out"
javac --release 17 -encoding UTF-8 -d "$out" \
  "TMessagesProj/src/main/java/com/exteragram/messenger/utils/chats/ChatSendPolicy.java" \
  "TMessagesProj/src/main/java/com/exteragram/messenger/utils/media/StickerOwnerExtractor.java" \
  "TMessagesProj/src/main/java/com/exteragram/messenger/utils/text/UnsupportedMessageFormatter.java" \
  "TMessagesProj/src/test/java/com/exteragram/messenger/utils/media/Batch2MediaTest.java"
java -cp "$out" com.exteragram.messenger.utils.media.Batch2MediaTest
