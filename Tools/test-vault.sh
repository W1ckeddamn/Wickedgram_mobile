#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

out="build/vault-tests"
rm -rf "$out"
mkdir -p "$out"

main="TMessagesProj/src/main/java/com/exteragram/messenger/vault"
javac --release 17 -encoding UTF-8 -d "$out" \
    "$main/VaultPolicy.java" \
    "$main/EditDiffModel.java" \
    "$main/StealthPolicy.java" \
    "Tools/vault-tests/VaultCoreTest.java"

java -ea -cp "$out" VaultCoreTest
