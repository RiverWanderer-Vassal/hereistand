#!/bin/bash
# CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
# Publishes a public release of this module on the public issues repo (docs/core-rules.md, "Public releases";
# Mark, 2026-12-09: "pushing all public releases via the public issues repo ... should be a general rule").
# The same scheme as the C&C Ultimate Edition modules (cc-ue-core tools/publish-release.sh):
#   1. if --library is given, the Vassal module library page must already show this version;
#   2. a GitHub release <key>-v<version> on RiverWanderer-Vassal/vassal-module-issues, with the built .vmod
#      (under its one delivered file name) and What's new: every changelog entry since the last published version;
#   3. releases/versions.json there says this version is the newest (date, address, size, SHA-256, What's new),
#      written last, so nothing is offered before it is out.
# <key> is "release.key" in module.json, else report.id in lower case with only letters and digits (waterloo200).
#
# Usage: tools/publish-release.sh [--dev] [--library <Vassal library page URL>] [--dry-run]
#   --dev: a test build for testers (Mark, 2026-12-09: "we do also need a way to publish dev releases"): a GitHub
#   pre-release tagged <key>-v<version>-dev, and the "dev" line of versions.json (the "full" line is the public one).
# Run it only when Mark asks for a public release (the same ask as "dev to live"), after ./build.sh, and only if
# docs/copyright.md allows public distribution. Needs gh signed in with write access to the issues repo (Mark's
# Mac: cloud sessions are refused), python3, curl.
set -euo pipefail
cd "$(dirname "$0")/.."
REPO=${RELEASE_REPO:-RiverWanderer-Vassal/vassal-module-issues}
lib=""; dry=0; dev=0
while [ $# -gt 0 ]; do case $1 in
  --library) lib=$2; shift 2;; --dry-run) dry=1; shift;; --dev) dev=1; shift;; *) echo "unknown option $1"; exit 2;; esac; done
read -r NAME VERSION KEY < <(python3 -c "
import json, re; c = json.load(open('module.json'))
key = (c.get('release') or {}).get('key') or re.sub(r'[^a-z0-9]', '', ((c.get('report') or {}).get('id') or c['name']).lower())
print(c['name'].replace(' ', ''), c['version'], key)")
SRC="dist/${NAME}_v${VERSION}.vmod"
[ -f "$SRC" ] || { echo "no $SRC: run ./build.sh first"; exit 1; }
LINE=full; TAG="$KEY-v$VERSION"
[ $dev = 1 ] && { LINE=dev; TAG="$TAG-dev"; }

if [ -n "$lib" ] && ! curl -fsSL "$lib" | grep -q -- "$VERSION"; then
  echo "NOT PUBLISHED: the Vassal library page does not show $VERSION yet. Upload it there first."; exit 1
fi

cur=$(gh api "repos/$REPO/contents/releases/versions.json" 2>/dev/null) || cur='{}'   # none yet: the first release
WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT
# What's new: every changelog entry above the last published version (or the newest entry only)
python3 - "$KEY" "$cur" module/CHANGELOG.txt "$LINE" > "$WORK/news.txt" <<'PY'
import base64, json, re, sys
key, cur, path, line = sys.argv[1:5]
c = json.loads(cur); v = json.loads(base64.b64decode(c["content"])) if "content" in c else {}
prev = ((v.get(key) or {}).get(line) or {}).get("version", "")
lines = open(path, encoding="utf-8").read().splitlines()
head = re.compile(r'^v(\d+(?:\.\d+)*[^\s:(,]*)')
starts = [i for i, l in enumerate(lines) if head.match(l)]
if not starts:
    print("\n".join(lines).strip()); sys.exit()
versions = [head.match(lines[i]).group(1) for i in starts]
end = starts[1] if len(starts) > 1 else len(lines)
if prev in versions and versions.index(prev) > 0:
    end = starts[versions.index(prev)]
print("\n".join(lines[:end]).strip())
PY
echo "Release $TAG ($LINE) on $REPO, file $NAME.vmod, What's new:"; sed 's/^/  /' "$WORK/news.txt"
[ $dry = 1 ] && { echo "DRY RUN: nothing published"; exit 0; }

rel=$(gh api "repos/$REPO/releases/tags/$TAG" --jq .id 2>/dev/null || true)
[ -n "$rel" ] || rel=$(gh api -X POST "repos/$REPO/releases" -f tag_name="$TAG" -f target_commitish=main \
                       -f name="$TAG" -F prerelease=$([ $dev = 1 ] && echo true || echo false) \
                       -F body=@"$WORK/news.txt" --jq .id)
url=$(gh api "repos/$REPO/releases/$rel/assets" --jq ".[] | select(.name == \"$NAME.vmod\") | .browser_download_url")
[ -n "$url" ] || url=$(gh api -X POST -H "Content-Type: application/octet-stream" --input "$SRC" \
    "https://uploads.github.com/repos/$REPO/releases/$rel/assets?name=$NAME.vmod" --jq .browser_download_url)

python3 - "$KEY" "$VERSION" "$WORK/news.txt" "$cur" "$SRC" "$url" "$LINE" > "$WORK/versions.json" <<'PY'
import base64, datetime, hashlib, json, os, sys
key, ver, news, cur, f, url, line = sys.argv[1:8]
c = json.loads(cur); v = json.loads(base64.b64decode(c["content"])) if "content" in c else {}
v.setdefault(key, {})[line] = {"version": ver, "date": datetime.date.today().isoformat(), "url": url,
    "size": os.path.getsize(f), "sha256": hashlib.sha256(open(f, "rb").read()).hexdigest(),
    "news": open(news, encoding="utf-8").read().strip()}
print(json.dumps(v, indent=2, ensure_ascii=False))
PY
sha=$(echo "$cur" | python3 -c 'import sys, json; print(json.load(sys.stdin).get("sha", ""))')
args=(-X PUT "repos/$REPO/contents/releases/versions.json" -f message="versions.json: $TAG"
      -f content="$(base64 < "$WORK/versions.json" | tr -d '\n')")
[ -n "$sha" ] && args+=(-f sha="$sha")
gh api "${args[@]}" --jq .commit.html_url >/dev/null
echo "PUBLISHED: https://github.com/$REPO/releases/tag/$TAG"
