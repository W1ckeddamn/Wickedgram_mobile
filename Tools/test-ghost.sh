#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

out="build/ghost-tests"
rm -rf "$out"
mkdir -p "$out"

main="TMessagesProj/src/main/java/com/exteragram/messenger/ghost"
javac --release 17 -encoding UTF-8 -d "$out" \
    "$main/GhostPolicy.java" \
    "$main/GhostOverrides.java" \
    "Tools/ghost-tests/GhostPolicyTest.java"

java -ea -cp "$out" GhostPolicyTest
