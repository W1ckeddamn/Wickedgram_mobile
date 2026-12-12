#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=build/gallery-round
mkdir -p "$out"
javac --release 17 -encoding UTF-8 -d "$out" \
  TMessagesProj/src/main/java/com/exteragram/messenger/utils/chats/GalleryRoundPolicy.java \
  Tools/round-tests/GalleryRoundTest.java
java -ea -cp "$out" GalleryRoundTest
