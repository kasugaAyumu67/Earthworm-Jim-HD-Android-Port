#!/usr/bin/env bash
# Compiles and runs the GameImporter host tests (needs a JDK 17+).
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="$(mktemp -d)"
SRC="app/src/main/java/com/ewj/hd/GameImporter.java host-tests/com/ewj/hd/GameImporterTest.java"
if command -v javac >/dev/null 2>&1; then
  javac -d "$OUT" $SRC
else
  # JRE with the compiler module only (no javac on PATH)
  java -m jdk.compiler/com.sun.tools.javac.Main -d "$OUT" $SRC
fi
java -Dfile.encoding=UTF-8 -cp "$OUT" com.ewj.hd.GameImporterTest
rm -rf "$OUT"
