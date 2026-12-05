#!/usr/bin/env bash
# Diagnoses the one generated unit that never finishes (earthworm_jim_hd_register.cpp, CI log of 2026-12-05:
# 25 minutes at -O0, timed out). Runs only the front end (-fsyntax-only, no code generation) and then the
# whole compile with -ftime-report, so the log says whether the time is parsing/semantic analysis or the
# back end. It writes measurements only, never the generated code: that is derived from the player's game.
#   usage: diagnose_register.sh <sdk install dir> <generated dir> <out dir>
set -uo pipefail
SDK="$1"; GEN="$2"; OUT="$3"
mkdir -p "$OUT"
CXX="$(find "$NDK_PATH" -name 'clang++' -path '*linux-x86_64/bin*' | head -1)"
SRC="$GEN/earthworm_jim_hd_register.cpp"
test -f "$SRC" || { echo "missing $SRC" | tee "$OUT/error.txt"; exit 1; }
test -n "$CXX" || { echo "no clang++ in NDK_PATH=$NDK_PATH" | tee "$OUT/error.txt"; exit 1; }
{
  echo "size_bytes=$(stat -c %s "$SRC")"
  echo "lines=$(wc -l < "$SRC")"
  # Longest DEFINE_REX_FUNC body (line count between two definitions), and how many functions the file defines.
  awk '/DEFINE_REX_FUNC\(/{ if(name!=""){ if(NR-start>max){max=NR-start; maxname=name} } name=$0; start=NR; n++ }
       END{ if(NR-start>max){max=NR-start; maxname=name} print "functions=" n; print "largest_body_lines=" max; print "largest_body_head=" substr(maxname,1,120) }' "$SRC"
  echo "max_line_len=$(awk '{ if(length($0)>m) m=length($0) } END{print m}' "$SRC")"
} | tee "$OUT/metrics.txt"
FLAGS=(--target=aarch64-none-linux-android33 --sysroot="$(dirname "$(dirname "$CXX")")/sysroot" -std=gnu++23 -fPIC -march=armv8-a
  -DANDROID -DNDEBUG -I"$GEN/.." -I"$GEN" -I"$(dirname "$GEN")/src" -isystem "$SDK/include" -include "$GEN/earthworm_jim_hd_pch.h")
# 1) front end only: parsing + semantic analysis, no code generation
start=$(date +%s)
timeout 900 "$CXX" "${FLAGS[@]}" -fsyntax-only "$SRC" > "$OUT/syntax.log" 2>&1
echo "syntax_rc=$? secs=$(( $(date +%s) - start ))" | tee -a "$OUT/metrics.txt"
# 2) full compile at -O0 with per-phase timing; the log keeps only the summary, the job is cut at 20 minutes
start=$(date +%s)
timeout 1200 "$CXX" "${FLAGS[@]}" -O0 -c -ftime-report "$SRC" -o "$OUT/register.o" > "$OUT/compile.log" 2>&1
echo "compile_O0_rc=$? secs=$(( $(date +%s) - start ))" | tee -a "$OUT/metrics.txt"
grep -A40 "Miscellaneous Ungrouped Timers\|Pass execution timing report\|Clang front-end time report" "$OUT/compile.log" | head -120 > "$OUT/timers.txt" || true
