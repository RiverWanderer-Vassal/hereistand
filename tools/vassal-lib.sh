#!/bin/bash
# BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
# Prints a Vassal lib folder (the one holding Vengine.jar).
#   tools/vassal-lib.sh            the current Vassal ($WANT or newer): the tests run on it
#   tools/vassal-lib.sh 3.8.0      exactly that version: custom code compiles against the module's
#                                  vassalVersion, so it can't use anything newer than players may have
# Current: $VASSAL_LIB if set; the newest Vassal 3.8.x under $VASSAL_HOME (default ~/vassal), if it is $WANT
# or newer; a Vassal app in /Applications (macOS); else Vassal $WANT (Linux build) is downloaded.
# Exact version: $VASSAL_HOME/VASSAL-<version>/lib, downloaded if missing.
set -euo pipefail
WANT=${VASSAL_WANT:-3.8.4}   # the current Vassal release: raise it when a new 3.8.x comes out
H=${VASSAL_HOME:-$HOME/vassal}

fetch() {   # download the Linux build of Vassal $1 into $H
  mkdir -p "$H"; local tmp; tmp=$(mktemp -d)
  echo "downloading Vassal $1 into $H" >&2
  curl -sSfL -o "$tmp/v.tar.bz2" "https://github.com/vassalengine/vassal/releases/download/$1/VASSAL-$1-linux.tar.bz2" >&2
  tar -xjf "$tmp/v.tar.bz2" -C "$H"; rm -rf "$tmp"
}

if [ $# -ge 1 ]; then
  [ -f "$H/VASSAL-$1/lib/Vengine.jar" ] || fetch "$1"
  echo "$H/VASSAL-$1/lib"; exit 0
fi

if [ -n "${VASSAL_LIB:-}" ]; then echo "$VASSAL_LIB"; exit 0; fi
best=$(ls -d "$H"/VASSAL-3.8.*/lib 2>/dev/null | sort -V | tail -1 || true)
# an older local copy than $WANT doesn't count: download $WANT instead
if [ -n "$best" ]; then
  have=$(basename "$(dirname "$best")" | sed 's/^VASSAL-//')
  [ "$(printf '%s\n%s\n' "$have" "$WANT" | sort -V | head -1)" = "$WANT" ] || best=""
fi
if [ -z "$best" ] && [ "$(uname)" = Darwin ]; then
  jar=$(find /Applications -maxdepth 6 -path '*VASSAL*' -name Vengine.jar 2>/dev/null | sort -V | tail -1 || true)
  [ -n "$jar" ] && best=$(dirname "$jar")
fi
if [ -z "$best" ]; then fetch "$WANT"; best="$H/VASSAL-$WANT/lib"; fi
echo "$best"
