#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

out="build/backup-options-tests"
mkdir -p "$out"
main="TMessagesProj/src/main/java/com/exteragram/messenger"
javac --release 17 -encoding UTF-8 -d "$out" \
    "$main/ghost/GhostPolicy.java" \
    "$main/simulator/ActivitySimulatorPolicy.java" \
    "$main/vault/ChatLockPolicy.java" \
    "$main/backup/BackupOptionPolicy.java" \
    Tools/backup-options-tests/BackupOptionPolicyTest.java
java -ea -cp "$out" com.exteragram.messenger.backup.BackupOptionPolicyTest
