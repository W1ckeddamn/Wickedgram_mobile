#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="build/url-cleaner-tests"
mkdir -p "$out"
main="TMessagesProj/src/main/java/com/exteragram/messenger/utils/text"
tests="TMessagesProj/src/test/java/com/exteragram/messenger/utils/text"
javac --release 17 -encoding UTF-8 -d "$out" "$main/UrlCleaner.java" "$tests/UrlCleanerTest.java"
java -cp "$out" com.exteragram.messenger.utils.text.UrlCleanerTest
