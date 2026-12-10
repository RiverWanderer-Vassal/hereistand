#!/bin/bash
# BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
# Fails if module code uses a JDK-internal API. Vassal 3.8.2+ runs modules on its own bundled Java, and its
# module class loader could not load sun.misc.Unsafe (CCA UE 0.1.143, Nov 2026). Standard Java (java.*, javax.*)
# and Vassal's API only. Allowed: com.sun.management, behind a catch of Throwable.
# Usage: tools/jdk-check.sh [source dirs...]   (default: java/)
set -uo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd); cd "$ROOT"
dirs=("$@"); [ ${#dirs[@]} -eq 0 ] && dirs=(java)
[ -d "${dirs[0]}" ] || { echo "JDK CHECK: no sources"; exit 0; }
# perl, not grep -P: macOS grep has no -P
command -v perl >/dev/null || { echo "JDK CHECK FAILED: perl is needed"; exit 1; }
hits=$(find "${dirs[@]}" -name '*.java' -type f -print0 | xargs -0 perl -ne 'next if m{^\s*(//|\*|/\*)}; print "$ARGV:$.:$_" if /(^|[^A-Za-z0-9_."])(sun\.(misc|reflect|nio\.ch|security|awt|font)\b|jdk\.internal\b|com\.sun\.(?!management\b)[a-z])/; close ARGV if eof')
if [ -n "$hits" ]; then echo "JDK CHECK FAILED: JDK-internal APIs:"; echo "$hits"; exit 1; fi
echo "JDK CHECK OK"
