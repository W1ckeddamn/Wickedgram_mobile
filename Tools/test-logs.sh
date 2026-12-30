#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

out="build/logs-tests"
rm -rf "$out"
mkdir -p "$out"

json="build/playlist-tests/json.jar"
mkdir -p "$(dirname "$json")"
if [ ! -f "$json" ]; then
  curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$json"
fi
printf '%s  %s\n' 3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed "$json" | sha256sum -c -

classpath="$out:$json"
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) classpath="$out;$json";; esac

main="TMessagesProj/src/main/java/com/exteragram/messenger/logs"
javac --release 17 -encoding UTF-8 -cp "$classpath" -d "$out" \
    "$main/ActivityLogModel.java" \
    "$main/ProfileChangeModel.java" \
    "$main/LogsCodec.java" \
    "$main/LogRetentionPolicy.java" \
    "Tools/logs-tests/LogsCoreTest.java"

java -ea -cp "$classpath" LogsCoreTest
