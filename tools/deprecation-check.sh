#!/bin/bash
# BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
# Fails if compiled module code calls anything Vassal lists as deprecated: Vassal would warn players with
# "Obsolete Custom Code". (From the Racket Dice module, Nov 2026.)
# Usage: tools/deprecation-check.sh <Vassal lib> <classes dir>
set -euo pipefail
LIB=$1; CLS=$2
[ -d "$CLS" ] || { echo "DEPRECATION CHECK: no custom classes"; exit 0; }
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
unzip -p "$LIB/Vengine.jar" deprecated | cut -f1 | sed -E 's/\(.*//' | sort -u > "$tmp/deprecated"
find "$CLS" -name '*.class' -print0 | xargs -0 -n1 javap -c -p 2>/dev/null \
  | grep -oE 'VASSAL/[A-Za-z0-9/$]+\.[A-Za-z0-9_<>]+' | sed 's#/#.#g' | sort -u > "$tmp/refs" || true
if grep -Fxf "$tmp/deprecated" "$tmp/refs"; then echo "DEPRECATION CHECK FAILED: deprecated Vassal API (above)"; exit 1; fi
echo "DEPRECATION CHECK OK"
