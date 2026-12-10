#!/bin/bash
# CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
# Delivers the built .vmod to the delivery folder, one in, one out:
#   <deliver dir>/<Name>.vmod            the module, same file name every time (replaced in place)
#   <deliver dir>/<Name>-v<version>.txt  the stub: version, date, checksum and the Previous version
# The old stub is removed when the new one is written, so the folder always holds one module and one stub.
# Refuses to replace a .vmod that Vassal (or anything else) has open: close it first.
# Also copies assets/ into <deliver dir>/assets/, so every asset is saved twice (repo and delivery folder).
#
# Usage: tools/deliver.sh [deliver dir]
#   default: $DELIVER_DIR, else "deliverDir" in module.json
# Never point this at Dropbox for development builds: Dropbox is only for files shared externally.
set -euo pipefail
cd "$(dirname "$0")/.."
read -r NAME VERSION CFGDIR < <(python3 -c "import json; c=json.load(open('module.json')); print(c['name'].replace(' ',''), c['version'], c.get('deliverDir') or '-')")
DIR=${1:-${DELIVER_DIR:-$CFGDIR}}
[ "$DIR" != "-" ] && [ -n "$DIR" ] || { echo "no delivery folder: pass one, set DELIVER_DIR, or set deliverDir in module.json"; exit 2; }
DIR=${DIR/#\~/$HOME}
case "$DIR" in *[Dd]ropbox*) [ "${ALLOW_DROPBOX:-0}" = 1 ] || { echo "refusing to deliver into Dropbox (external sharing only). ALLOW_DROPBOX=1 to override, only when asked."; exit 2; };; esac
SRC="dist/${NAME}_v${VERSION}.vmod"
[ -f "$SRC" ] || { echo "no $SRC: run ./build.sh first"; exit 1; }
mkdir -p "$DIR"
DEST="$DIR/$NAME.vmod"

# Who has the module open: system services that only read files (macOS's virtual machines, Spotlight, iCloud and
# backup) don't count (Here I Stand, 2026-12-09: com.apple.Virtualization.VirtualMachine held every iCloud file).
# Any other holder may be Vassal, whose Player can carry the module's own name on a Mac (the Dock-name fix).
IGNORE='^(com\.apple\.Virtu.*|mds|mds_stores|mdworker.*|bird|cloudd|fileproviderd|backupd.*|QuickLook.*|revisiond|filecoordinationd)$'
if [ -f "$DEST" ] && command -v lsof >/dev/null; then
  HOLDERS=$(lsof +c 0 -Fc "$DEST" 2>/dev/null | sed -n 's/^c//p' | grep -Ev "$IGNORE" | sort -u || true)
  if [ -n "$HOLDERS" ]; then
    echo "NOT DELIVERED: $DEST is open in: $(echo "$HOLDERS" | paste -sd, -). Close it (in Vassal?) and run this again."; exit 1
  fi
fi

OLD=$(ls "$DIR/$NAME"-v*.txt 2>/dev/null | head -1 || true)
PREV=none
[ -n "$OLD" ] && PREV=$(basename "$OLD" .txt | sed "s/^$NAME-v//")
[ "$PREV" = "$VERSION" ] && PREV=$(sed -n 's/^Previous: //p' "$OLD")   # a rebuild of the same version

cp "$SRC" "$DEST.part" && mv -f "$DEST.part" "$DEST"
SUM=$( (shasum -a 256 "$DEST" 2>/dev/null || sha256sum "$DEST") | cut -d' ' -f1)
STUB="$DIR/$NAME-v$VERSION.txt"
{
  echo "Module: $NAME.vmod"
  echo "Version: $VERSION"
  echo "Built: $(date '+%Y-%m-%d %H:%M %Z')"
  echo "SHA-256: $SUM"
  echo "Previous: $PREV"
  echo
  echo "Changes (module/CHANGELOG.txt):"
  # every entry newer than the Previous version, so versions built between deliveries are listed too; only the
  # newest entry when there is no Previous or it isn't in the changelog (Here I Stand, 2026-12-09)
  python3 - "$PREV" module/CHANGELOG.txt <<'PY'
import re, sys
prev, path = sys.argv[1], sys.argv[2]
lines = open(path, encoding='utf-8').read().splitlines()
head = re.compile(r'^v(\d+(?:\.\d+)*[^\s:(,]*)')
starts = [i for i, l in enumerate(lines) if head.match(l)]
if not starts:
    print('\n'.join(lines)); sys.exit()
versions = [head.match(lines[i]).group(1) for i in starts]
end = starts[1] if len(starts) > 1 else len(lines)                 # the newest entry only
if prev in versions and versions.index(prev) > 0:
    end = starts[versions.index(prev)]                              # everything above the Previous version
print('\n'.join(lines[:end]).rstrip())
PY
} > "$STUB.part"
mv -f "$STUB.part" "$STUB"
for s in "$DIR/$NAME"-v*.txt; do [ "$s" = "$STUB" ] || rm -f "$s"; done

if [ -d assets ] && [ -n "$(ls -A assets | grep -v '^README.md$' || true)" ]; then
  mkdir -p "$DIR/assets"
  rsync -a --exclude README.md assets/ "$DIR/assets/" 2>/dev/null || cp -R assets/. "$DIR/assets/"
fi
echo "DELIVERED: $DEST (v$VERSION, previous $PREV); stub $(basename "$STUB")"
