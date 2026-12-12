#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=build/export-scope-tests
mkdir -p "$out"
javac --release 17 -encoding UTF-8 -d "$out" \
    TMessagesProj/src/main/java/com/exteragram/messenger/export/VaultExportScope.java \
    Tools/export-tests/VaultExportScopeTest.java
java -ea -cp "$out" com.exteragram.messenger.export.VaultExportScopeTest
