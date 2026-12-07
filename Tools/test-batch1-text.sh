#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="build/batch1-tests"
mkdir -p "$out"
javac --release 17 -encoding UTF-8 -d "$out" \
  "TMessagesProj/src/main/java/com/exteragram/messenger/utils/text/SocialLinkFixer.java" \
  "TMessagesProj/src/main/java/com/exteragram/messenger/utils/text/MessageMarkdownFormatter.java" \
  "TMessagesProj/src/main/java/com/exteragram/messenger/utils/text/JsonPrettyPrinter.java" \
  "TMessagesProj/src/main/java/com/exteragram/messenger/utils/chats/ChatSendPolicy.java" \
  "TMessagesProj/src/test/java/com/exteragram/messenger/utils/text/Batch1TextTest.java"
java -cp "$out" com.exteragram.messenger.utils.text.Batch1TextTest
