#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

out="build/simulator-tests"
rm -rf "$out"
mkdir -p "$out"

main="TMessagesProj/src/main/java/com/exteragram/messenger/simulator"
javac --release 17 -encoding UTF-8 -d "$out" \
    "$main/ActivitySimulatorPolicy.java" \
    "Tools/simulator-tests/ActivitySimulatorPolicyTest.java"

java -ea -cp "$out" ActivitySimulatorPolicyTest
