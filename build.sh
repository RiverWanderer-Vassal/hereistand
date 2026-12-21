#!/bin/bash
# CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
# Build the module and test it.
#   ./build.sh               compile custom code, generate the .vmod into dist/, run the checks and tests
#   ./build.sh --no-tests    build only
#   ./build.sh --plain       build without the custom code (plain Vassal module)
# Custom code compiles against the oldest Vassal players may use (vassalVersion in module.json, 3.8.0), so
# it can't call anything newer. The tests run on that version and on the current one (3.8.4), and the
# deprecation check uses the current one (what players would be warned about).
# Needs: python3 with Pillow, a JDK 17+ (code is compiled for Java 11, as Vassal 3.8 modules may run on it).
# Vassal is found or downloaded by tools/vassal-lib.sh; set VASSAL_LIB to choose the current one.
set -euo pipefail
cd "$(dirname "$0")"
TESTS=1; PLAIN=0
for a in "$@"; do case $a in --no-tests) TESTS=0;; --plain) PLAIN=1;; *) echo "unknown option $a"; exit 2;; esac; done
# Publisher art: ART_DIR if set, else art-private/ if present, else the art repo named by "art" in module.json
# (tools/get-art.sh: fetched into its cache on the first build, outside CI; run it again to update). Without any,
# placeholders of the same size.
if [ -z "${ART_DIR:-}" ]; then
  if [ -d art-private ]; then export ART_DIR="$PWD/art-private"
  else
    AD=$(tools/get-art.sh --dir 2>/dev/null || true)
    if [ -n "$AD" ] && [ ! -d "$AD" ] && [ -z "${CI:-}" ]; then
      tools/get-art.sh >/dev/null || echo "WARNING: couldn't fetch the art (tools/get-art.sh); building with placeholders"
    fi
    [ -n "$AD" ] && [ -d "$AD" ] && export ART_DIR="$AD"
  fi
fi
[ -n "${ART_DIR:-}" ] && echo "ART from $ART_DIR"
read -r PKG MIN < <(python3 -c "import json; c=json.load(open('module.json')); print(c['package'], c['vassalVersion'])")
LIB=$(tools/vassal-lib.sh)            # current Vassal
LIBMIN=$(tools/vassal-lib.sh "$MIN")  # oldest supported Vassal

rm -rf out && mkdir -p out
# Every file of the shared base must be a core file, or tools/sync-core.sh leaves it out of the modules.
for f in $(find java/src/vbase -type f 2>/dev/null | sort); do
  grep -qxF "$f" core-files.txt || { echo "FAIL: $f is not in core-files.txt"; exit 1; }
done
if [ $PLAIN = 0 ] && [ -n "$(find java/src -name '*.java' 2>/dev/null)" ]; then
  tools/jdk-check.sh java
  javac -Xlint:-options --release 11 -encoding UTF-8 -cp "$LIBMIN/*" -d out/modcode $(find java/src -name '*.java')
  echo "COMPILED against Vassal $MIN"
  tools/deprecation-check.sh "$LIB" out/modcode
fi
python3 test/gpids_test.py src | tee out/gpids_test.log; grep -qx "ALL OK" out/gpids_test.log || { echo "TESTS FAILED: gpids"; exit 1; }
python3 test/bevel_test.py src | tee out/bevel_test.log; grep -qx "ALL OK" out/bevel_test.log || { echo "TESTS FAILED: bevel"; exit 1; }
python3 src/build.py out
VMOD=$(cat out/vmod.txt)

if [ $TESTS = 1 ]; then
  javac -encoding UTF-8 -cp "$LIBMIN/*" -d out/test test/*.java
  RUN="java"; [ "$(uname)" = Linux ] && command -v xvfb-run >/dev/null && RUN="xvfb-run -a java"
  EXPECT=""; [ -d out/modcode ] || EXPECT="-Dexpect.custom=false"
  # Vassal's prefs, error log and caches for the tests go under out/, never into the player's own Vassal folder
  EXPECT="$EXPECT -DVASSAL.conf=$PWD/out/vassal/conf -DVASSAL.cache=$PWD/out/vassal/cache"
  for L in "$LIBMIN" "$LIB"; do
    # the version from Vassal's own jar (an installed Mac app's lib is in Contents/Resources, not VASSAL-<version>)
    V=$(unzip -p "$L/Vengine.jar" git.properties 2>/dev/null | sed -n 's/^git\.version=//p' | tr -d '\r' || true)
    [ -n "$V" ] || V=$(basename "$(dirname "$L")" | sed 's/^VASSAL-//')
    echo "--- tests on Vassal $V"
    SNAP=out/snapshot.png; [ "$L" = "$LIBMIN" ] && [ "$L" != "$LIB" ] && SNAP=out/snapshot-$MIN.png
    $RUN $EXPECT -Dvbase.test=true ${TEST_PROPS:-} -cp "out/test:$L/*" Check "$VMOD" "$SNAP" | tee out/test.log
    # a test process that stopped early (e.g. halted for a restart) can exit 0: success is the "ALL OK" line
    grep -qx "ALL OK" out/test.log || { echo "TESTS FAILED: no ALL OK on Vassal $V"; exit 1; }
    [ "$L" = "$LIB" ] && break
  done
fi
echo "BUILD OK: $VMOD"
