#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=build/network-diagnostics
mkdir -p "$out"
javac --release 17 -encoding UTF-8 -d "$out" \
  TMessagesProj/src/main/java/com/exteragram/messenger/utils/network/NetworkDiagnosticsPolicy.java \
  Tools/network-tests/NetworkDiagnosticsTest.java
java -ea -cp "$out" NetworkDiagnosticsTest
