#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=build/pin-entry
mkdir -p "$out"
javac --release 17 -encoding UTF-8 -d "$out" \
  TMessagesProj/src/main/java/com/exteragram/messenger/security/PinEntryPolicy.java \
  Tools/pin-tests/PinEntryTest.java
java -ea -cp "$out" PinEntryTest
# Only final submission may compare an emergency code on the lock screen.
view=TMessagesProj/src/main/java/org/telegram/ui/Components/PasscodeView.java
test "$(grep -c 'SharedConfig.checkDuress(' "$view")" -eq 1
grep -Fq 'SharedConfig.checkDuress(password)' "$view"
