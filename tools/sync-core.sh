#!/bin/bash
# CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
# Brings this module repo's core files up to date with the core repo.
#   tools/sync-core.sh            sync from the core repo and branch in module.json ("core")
#   tools/sync-core.sh <path|url> sync from that core instead (a local clone, or another URL)
#   tools/sync-core.sh --check    only say whether this repo is behind core (exit 1 if it is)
#   tools/sync-core.sh --force    sync even over local edits to core files (they are lost: move them to core)
# Core files are listed in core-files.txt (core's copy decides). .core-version records the core commit they
# match. A core file edited here since the last sync stops the sync: make that change in core instead.
# After a sync: ./build.sh, then a pull request "Sync core <commit>".
set -euo pipefail
# this script is itself a core file and may be replaced while it runs: run from a copy
if [ -z "${SYNC_CORE_ROOT:-}" ]; then
  SYNC_CORE_ROOT=$(cd "$(dirname "$0")/.." && pwd); export SYNC_CORE_ROOT
  self=$(mktemp); cp "$0" "$self"; trap 'rm -f "$self"' EXIT
  bash "$self" "$@"; exit $?
fi
cd "$SYNC_CORE_ROOT"
CHECK=0; FORCE=0; SRC=""
for a in "$@"; do case $a in --check) CHECK=1;; --force) FORCE=1;; -*) echo "unknown option $a"; exit 2;; *) SRC=$a;; esac; done

read -r CFG_REPO CFG_REF < <(python3 -c "
import json; c = json.load(open('module.json')).get('core') or {}
print(c.get('repo') or '-', c.get('ref') or 'main')")
SRC=${SRC:-$CFG_REPO}
[ "$SRC" != "-" ] || { echo 'no core repo: set "core": {"repo": "...", "ref": "main"} in module.json, or pass one'; exit 2; }
HAVE=$(sed -n 's/^commit: //p' .core-version 2>/dev/null || true)

norm() { sed -E 's#\.git$##; s#/+$##; s#^git@github\.com:#https://github.com/#' <<<"$1" | tr 'A-Z' 'a-z'; }
ORIGIN=$(git remote get-url origin 2>/dev/null || true)
if [ -n "$ORIGIN" ] && [ "$(norm "$ORIGIN")" = "$(norm "$SRC")" ]; then echo "this is the core repo itself: nothing to sync"; exit 0; fi

tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
git clone -q "$SRC" "$tmp/core"
git -C "$tmp/core" checkout -q "$CFG_REF" 2>/dev/null || true
CORE=$(git -C "$tmp/core" rev-parse HEAD)
SHORT=${CORE:0:12}
[ "$(cd "$tmp/core" && pwd -P)" != "$(pwd -P)" ] || { echo "this is the core repo itself"; exit 2; }
[ -f "$tmp/core/core-files.txt" ] || { echo "$SRC has no core-files.txt: not a core repo"; exit 2; }
FILES=$(grep -vE '^\s*(#|$)' "$tmp/core/core-files.txt")

if [ "$HAVE" = "$CORE" ]; then echo "UP TO DATE with core $SHORT"; exit 0; fi
if [ $CHECK = 1 ]; then
  n=$( [ -n "$HAVE" ] && git -C "$tmp/core" rev-list --count "$HAVE..$CORE" 2>/dev/null || echo "?")
  echo "BEHIND core: this repo has ${HAVE:+core ${HAVE:0:12}}${HAVE:-no sync yet}, core is at $SHORT ($n commits). Run tools/sync-core.sh."
  git -C "$tmp/core" log --oneline "${HAVE:+$HAVE..}$CORE" 2>/dev/null | head -20 || true
  exit 1
fi

# uncommitted changes to core files would be overwritten: stop
dirty=$(git status --porcelain -- $FILES 2>/dev/null || true)
[ -z "$dirty" ] || [ $FORCE = 1 ] || { echo "uncommitted changes to core files: commit or stash them first"; echo "$dirty"; exit 1; }

# core files edited here since the last sync: stop, unless --force
if [ -n "$HAVE" ] && git -C "$tmp/core" cat-file -e "$HAVE^{commit}" 2>/dev/null; then
  edited=""
  for f in $FILES; do
    if git -C "$tmp/core" cat-file -e "$HAVE:$f" 2>/dev/null && [ -f "$f" ]; then
      git -C "$tmp/core" show "$HAVE:$f" | cmp -s - "$f" || edited="$edited $f"
    fi
  done
  if [ -n "$edited" ] && [ $FORCE = 0 ]; then
    echo "NOT SYNCED: core files edited in this repo since core ${HAVE:0:12}:"
    for f in $edited; do echo "  $f"; done
    echo "Make those changes in the core repo (the core thread), then sync; or --force to drop them."
    exit 1
  fi
elif [ -n "$HAVE" ]; then
  echo "note: core commit ${HAVE:0:12} isn't in $SRC; can't check for local edits"
fi

for f in $FILES; do
  mkdir -p "$(dirname "$f")"
  cp -p "$tmp/core/$f" "$f"
done
# files core no longer owns: deleted here when core deleted them and this repo never changed them (a removed core
# class would otherwise still compile into the module); otherwise kept, as the game's now
if [ -n "$HAVE" ] && git -C "$tmp/core" cat-file -e "$HAVE:core-files.txt" 2>/dev/null; then
  for f in $(git -C "$tmp/core" show "$HAVE:core-files.txt" | grep -vE '^\s*(#|$)'); do
    grep -qxF "$f" <<<"$FILES" && continue
    if [ -f "$f" ] && [ ! -e "$tmp/core/$f" ] && git -C "$tmp/core" show "$HAVE:$f" 2>/dev/null | cmp -s - "$f"; then
      rm -f "$f"; echo "removed $f (core removed it)"
    else
      echo "note: $f is no longer a core file (kept; it is now the game's)"
    fi
  done
fi
{
  echo "repo: $SRC"
  echo "ref: $CFG_REF"
  echo "commit: $CORE"
  echo "synced: $(date '+%Y-%m-%d %H:%M %Z')"
} > .core-version

echo "SYNCED to core $SHORT$( [ -n "$HAVE" ] && echo " (was ${HAVE:0:12})")"
git -C "$tmp/core" log --oneline "${HAVE:+$HAVE..}$CORE" 2>/dev/null | head -20 || true
git status --short -- $FILES .core-version || true
echo "Next: ./build.sh, then a pull request \"Sync core $SHORT\"."
