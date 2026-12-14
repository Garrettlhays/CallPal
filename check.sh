#!/bin/sh
# Checks the number and screening logic on this computer. No Android needed.
set -e
cd "$(dirname "$0")"
out=$(mktemp -d)
javac -encoding UTF-8 -d "$out" app/src/main/java/com/techpal/callpal/core/*.java app/src/test/java/com/techpal/callpal/core/*.java
LC_ALL=C.UTF-8 java -cp "$out" com.techpal.callpal.core.CoreTest
