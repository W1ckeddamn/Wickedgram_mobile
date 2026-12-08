#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

out="build/chatlock-tests"
rm -rf "$out"
mkdir -p "$out"

main="TMessagesProj/src/main/java/com/exteragram/messenger/vault"
javac --release 17 -encoding UTF-8 -d "$out" \
    "$main/ChatLockPolicy.java" \
    "Tools/chatlock-tests/ChatLockPolicyTest.java"

java -ea -cp "$out" ChatLockPolicyTest
