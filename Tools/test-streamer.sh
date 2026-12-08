#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

out="build/streamer-tests"
rm -rf "$out"
mkdir -p "$out"

main="TMessagesProj/src/main/java/com/exteragram/messenger/streamer"
javac --release 17 -encoding UTF-8 -d "$out" \
    "$main/StreamerPolicy.java" \
    "Tools/streamer-tests/StreamerPolicyTest.java"

java -ea -cp "$out" StreamerPolicyTest
