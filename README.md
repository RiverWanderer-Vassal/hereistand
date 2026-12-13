# Here I Stand: Vassal module

> Vassal module produced under GMT Games' Fan Creation Policy (gmtgames.com/t-licensing.aspx).
> All original game content for Here I Stand is copyright and TM GMT Games, LLC, and may be used only under that policy.
> An unofficial community project; not an official GMT Games release.
>
> Licences: the game's own code is source-available under the Fan Module Source Licence 1.0 (play Here I Stand
> in Vassal or CyberBoard only, within GMT's policy; no ports, no commercial use); the shared Vassal code is LGPL
> 2.1. See [LICENSE](LICENSE).

A [Vassal](https://vassalengine.org) module for **Here I Stand**, generated from source: the art, the
layout and the module itself are built by scripts, so a change is an edit and a rebuild, and every build is
tested headlessly against real VASSAL.

> Made from the Vassal module template. Set up the Claude project once from `project-kit/` (in the
> template folder), start each game with `./new-module.sh "Game Name" SHORT package`, then work through
> "First steps" below.

## Reusing this module
Thinking of reusing material from this module? GMT Games' content in it (the art, map, counters and cards, the game's names, and any card or rules text) is copyright and TM GMT Games, LLC. You may reuse it only under GMT Games' Fan Creation Policy, [https://www.gmtgames.com/t-licensing.aspx](https://www.gmtgames.com/t-licensing.aspx); for anything that policy does not allow, ask GMT Games (licensing@gmtgames.com). This module's code is under the licences set out in [LICENSE](LICENSE) (the game's own code: Fan Module Source Licence 1.0; the shared Vassal code: LGPL 2.1).


## Credits

Game design Ed Beach; published by GMT Games. Map, counters and cards come from the community module Here I Stand
(500th Anniversary Edition) v3.5.0 by JoelCFC25 on the [Vassal Module Library](https://vassalengine.org/library/projects/Here_I_Stand),
the foundation of this module; its original-edition module was first made by alfonso. Not recommended for normal play:
please use that standard module. Full credits: `module/CREDITS.txt`.

## Build
    ./build.sh               # compile custom code against Vassal 3.8.0, write dist/<Name>_v<version>.vmod,
                             # run the checks and the tests on 3.8.0 and 3.8.4
    ./build.sh --no-tests    # build only
    ./build.sh --plain       # without the custom code: a plain Vassal module
    tools/deliver.sh         # copy the build to the delivery folder: same file name, one version stub
    tools/sync-core.sh       # bring the core files up to date with the core repo (--check: only report)

Needs python3 with Pillow (`pip install pillow`), a JDK 17 or later, and Vassal 3.8.x. `tools/vassal-lib.sh`
finds Vassal (`$VASSAL_LIB`, then `~/vassal/VASSAL-3.8.*` if 3.8.4 or newer, then a Vassal app in /Applications on a Mac) or
downloads the Linux build of 3.8.4 (the current release) into `~/vassal`. On Linux the tests run under `xvfb-run`.

## Layout
| Path | What it is |
|---|---|
| `module.json` | name, short name, Java package, version, description, `VassalVersion`, player sides, `deliverDir`, `core` (the core repo) |
| `core-files.txt`, `.core-version` | which files belong to the core repo, and which core commit they match |
| `src/layout.py` | sizes, positions and names shared by the art and the module |
| `src/build.py` | **the module**: pieces, maps, zones, toolbar; writes `buildFile.xml`, `moduledata` and the .vmod |
| `src/vmod.py` | helpers for the buildFile's components (maps, boards, grids, dice, turn tracker...) and packing |
| `src/seq.py` | Vassal's SequenceEncoder and trait encodings in Python (Marker, Layer, Send To Location, Report Action, Trigger, Can Rotate, Non-Rectangular, Calculated Property) |
| `src/art.py` | GMT's art from `$ART_DIR` (private art-gmt repo, fetched by `./build.sh`), copied unchanged; same-size stand-ins without it |
| `src/data/art-sizes.tsv` | every picture the build expects, with its size (for the stand-ins) |
| `help/` | the in-module "How to use this module" pages (`index.html` first); packing zips them to `help/How_to_use_this_module`, where Vassal's Help menu reads them |
| `java/src/<package>/` | the game's custom code (sample: `Welcome`; `GameReports`, the game's side of the logs and reports), compiled for Java 11 and packed into the .vmod |
| `java/src/vmcore/` | (core) every game logged (`GameLogs`, `ChatLog`, `LogSaver`, `LogNames`) and the reports: Help > Report an issue or request and the test report on closing or a crash (`Reports`, `ReportForm`, `TestReport`); packed by `vmod.custom_code` |
| `java/src/vbase/` | (core, from vassal-base at a tag: `tools/sync-base.sh`) **Vassal fix, to be removed** once Vassal has it: one About for the module where the system puts it, an About box that follows the system with Vassal's badge, and the module's own icon and name in the Mac Dock (`docs/core-rules.md`, "Vassal fixes"); the game calls `vbase.vassalfix.VassalFix.install` in its `addTo` |
| `test/Check.java` | the game's headless checks: drives pieces by their key commands, checks each one is logged in the chat |
| `test/CheckReports.java` | (core) run by `VassalTest` after `Check`: the logs and reports, against a local stand-in for the report service |
| `test/CheckVassalFix.java` | (core, Vassal fix) run by `VassalTest` after `CheckReports`: About placement, the About box, the Dock icon's drawing; writes `out/vassalfix-*.png` |
| `test/VassalTest.java` | (core) loads the .vmod as Vassal does, starts a game, checks each Help page opens; helpers for `Check`. Vassal's prefs and logs for the tests go under `out/vassal/`, never the player's own Vassal folder |
| `tools/` | `vassal-lib.sh`, `jdk-check.sh` (no JDK internals), `deprecation-check.sh` (no deprecated Vassal API), `deliver.sh` (delivery with a version stub) |
| `module/` | `LICENSE.txt`, `CREDITS.txt`, `CHANGELOG.txt` (all shipped in the .vmod), `DESCRIPTION.md` |
| `docs/` | `core-rules.md` (core: rules for every module), `handover.md` (state and decisions), `copyright.md` (permission and release checklist) |
| `.github/` | build-and-test workflow, release tagging on merge, PR template |

## Core and modules
This template is also the **core repo** (`RiverWanderer-Vassal/vassal-module-core`). Each game is its own
repo, made with `new-module.sh`. The files in `core-files.txt` (build script, tools, `seq.py`, `vmod.py`,
`VassalTest.java`, `docs/core-rules.md`, workflows) belong to core: change them in core, then run
`tools/sync-core.sh` in each module repo, rebuild, and open a pull request. Everything else belongs to the
game. The sync refuses to overwrite a core file that was edited in the module: move that change to core.

`out/` (work files, `out/snapshot.png` of the test game) and `dist/` (the .vmod) are not in git.

## First steps for a new game
1. Fill in `module.json` (`deliverDir` defaults to iCloud Drive/Claude Vassal Development/<SHORT>; never Dropbox), `module/LICENSE.txt`, `module/CREDITS.txt` and `docs/copyright.md` (who owns the
   game, and whether you may publish a module).
2. Put the real map and counter art in `assets/` (or `ART_DIR`) and set the sizes in `src/layout.py`.
3. Replace the example pieces in `src/build.py` with the game's, and the example checks in `test/Check.java`.
   Keep a Report Action on every command (logs are essential), wording places descriptively, never by grid square.
   For a trait `seq.py` doesn't have yet: make it in the Vassal editor, save, and copy its encoding from the
   saved `buildFile.xml` into a new helper.
4. Delete `java/` if the module needs no custom code.
5. `./build.sh`, then open `dist/*.vmod` in Vassal and play it; `tools/deliver.sh` when it's ready for Mark.

## Delivery and releases
Development builds: bump `version`, add a `module/CHANGELOG.txt` line, `./build.sh`, `tools/deliver.sh`. The
delivery folder keeps one `<Name>.vmod` (replaced in place, never while it is open in Vassal) and one stub
`<Name>-v<version>.txt` with the checksum and a `Previous:` line; it also gets a copy of `assets/`.

Releases: as above, then merge a pull request whose
description has a line `Release: vX.Y.Z`: the `release-tag` workflow tags the merge and makes a GitHub Release.
