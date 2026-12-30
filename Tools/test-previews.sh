#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=build/preview-tests
mkdir -p "$out"
javac --release 17 -encoding UTF-8 -d "$out" \
  TMessagesProj/src/main/java/com/exteragram/messenger/preferences/components/preview/PreviewMath.java \
  Tools/preview-tests/PreviewMathTest.java
java -ea -cp "$out" PreviewMathTest
