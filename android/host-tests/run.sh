#!/usr/bin/env bash
# Compiles and runs the GameImporter host tests (needs a JDK 17+).
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="$(mktemp -d)"
javac -d "$OUT" app/src/main/java/com/ewj/hd/GameImporter.java host-tests/com/ewj/hd/GameImporterTest.java
java -cp "$OUT" com.ewj.hd.GameImporterTest
rm -rf "$OUT"
