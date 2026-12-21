# Core rules for every module

CORE FILE (from the core repo, kept up to date by `tools/sync-core.sh`: change it in core, not here).
These hold for every game. The game's own notes are in `CLAUDE.md`; the project memory holds the same
rules with their reasons.

## Building
- **The module is generated.** Change `src/build.py` / `src/layout.py` and rebuild; never hand-edit
  `buildFile.xml` or edit the .vmod in the Vassal editor except to learn an encoding.
- **Every build runs the tests:** `./build.sh` must end `BUILD OK` with `ALL OK` from `Check`. Add a check
  to `test/Check.java` for every key command or behaviour you add. Look at `out/snapshot.png` after layout changes.
- **Vassal version:** `vassalVersion` in `module.json` is the oldest version players may use (3.8.0). Custom
  code compiles against exactly that version, so it can't use anything newer; the tests run on it and on the
  current release (3.8.4, `WANT` in `tools/vassal-lib.sh`: raise it when a new 3.8.x comes out).
- **Custom code:** standard Java (`java.*`, `javax.*`) and Vassal's public API only, never `sun.*`,
  `jdk.internal.*` or `com.sun.*` (Vassal runs modules on its own bundled Java); nothing Vassal marks
  deprecated (players would see "Obsolete Custom Code"). `build.sh` checks both. The module must still load
  and play by hand without the custom code (`./build.sh --plain`).
- **Headless tests:** run game setup on the EDT (off it, setup can deadlock with the chat log); a modal dialog
  hangs a headless run, so `Check` turns off the log-file prompts and has a 2-minute watchdog. Give a piece the
  `Properties.SNAPSHOT` before a key press (as `Check.key` does), or Report Actions can't name it.
- **Tests never touch the player's Vassal folder:** the test JVM gets `-DVASSAL.conf`/`-DVASSAL.cache` under
  `out/vassal/` (`VassalTest` falls back to a temp folder), since the tests change prefs such as the log-file prompts.
- **Help pages:** Vassal's Help menu reads a zip at `help/<title, spaces as _>`, not loose files; `vmod.pack()`
  makes it from `help/`, and `VassalTest` checks each Help page opens.

## What players see
- **Preferences or Settings** (Mark, 2026-12-18): player text that sends the player to Vassal's Preferences uses
  `vbase.ui.Settings.where()` ("Settings (Cmd+,)" on macOS 13 and later, "Preferences (Cmd+,)" on older Macs, "File >
  Preferences" on Windows and Linux), never a fixed "Preferences".
- **Never write `GameModule.getUserId()` anywhere.** It is derived from the player's Vassal password. Keep it out of
  logs, saves, chat, reports, Discord and any service. Comparing it in memory with the roster's `playerId`, as Vassal
  does, is fine. To name players, use the roster's player names. To tell computers apart, use a random id made for
  the session (as `vbase.fair` does). Here I Stand found and fixed a leak (2026-12-09).
- **Logs are essential.** Every game action reports in the chat log (a Report Action, `seq.report`), so a
  .vlog is a full record of the game that can be replayed and analysed. `Check.logged` tests it; a new
  command without a report line is not finished.
  Moves by hand count too: Vassal reports every move on the same map with the map's `moveWithinFormat`, so
  core's maps say "moves from <place> to <place>" and leave out a shuffle within one place
  (`onlyReportChangedLocation`); `VassalTest` checks every map, and `move(piece, point)` returns the line.
- **No grid coordinates in player text** (chat reports, captions, help, notes): name places descriptively
  ("the left-flank redoubt", "Eliminated box"). `$location$` is for debugging only. When talking to Mark,
  name a square by its letter-number coordinate (e.g. C8), never an internal col,row pair.
- **Wrap, never truncate.** Text in windows, labels, tooltips and charts wraps or the box grows; never cut
  it off with "…" or clip it.
- **"Vassal"**, not "VASSAL", in all prose. Code identifiers (`VASSAL.build...`, `VASSAL_LIB`) stay as they are.
- **The game's own spellings and terms** in on-screen text.
- **Originals always available.** When the module carries a translated asset (rule book, player aid, help
  page, chart), it also offers the original-language version, through a standard option: the Help menu
  lists every version it carries, each labelled with its language, the player's language first. A
  translation never hides or replaces anything in the original.
- **No loss of quality** in any image or sound without Mark's OK: no lossy re-saves, no resizing of source
  art in packaging. Any change players would notice is a red flag: ask first.

## Reporting problems and test reports (Mark, 2026-12-06)
- **No GitHub account needed, ever.** Every module has **Help > Report an issue or request**, and every report
  goes through the report service (fairplay-service `POST /reports`, then `/reports/{id}/submit`), which opens
  the issue on the public `RiverWanderer-Vassal/vassal-module-issues`. The module carries no secret. A GitHub
  form may be offered as a second route, never the only one.
- **Test reports, one stop.** When a player closes a game, or the module or Vassal crashes, the module asks
  whether to send a test report. Not when a game is closed with no actions taken. The prompt has a box for a
  summary or further comments on the play test and an optional email; if the player confirms, it sends at
  once, with nothing more to do. Testers never quote versions or attach logs by hand.
- **Once per game** (Mark, 2026-12-06: "once one player reports, stop prompting (per game)"). When any player
  sends the game's test report, no one is asked again for that game: the sender's module puts a logged line in
  the game (so every client, and a reopened save or log, knows it went) and keeps a record of games sent on
  the computer. The report's title carries the game's log name, so copies from other players join one issue.
- **One issue holds everything logged:** the full game log (`.vlog` and chat, from the game's log folder, as a
  zip), module, Vassal, Java and computer versions, turn and phase, the crash trace if any, every `#comment`
  line, and the player's summary. Kind `test` on the service (labels `mod: <module>`, `test-report`, `via-relay`).
- **The game files reach the developers** (Mark, 2026-12-10: "aren't the game logs in the github issue?? They
  should be!!!!!"). The zip holds the players' names and chat, so the public issue lists it without a link, and it
  never goes into a module repo (module repos may be public). One private repo, `RiverWanderer-Vassal/vassal-test-reports`,
  runs a daily job that copies every test report's files from the report service into its branch `files`, one
  folder per issue (`<issue>/`, other players' copies in `copy-<k>/`), and comments on the issue with the folder's
  link, which only people with access to that repo can open. A folder goes when the service deletes the files. Its
  two secrets (`RELAY_ADMIN_TOKEN`, `ISSUES_TOKEN`) are set there once. A thread reads a report's files with
  `git fetch origin files` in a clone of it (or runs the job first: `gh api -X POST
  repos/RiverWanderer-Vassal/vassal-test-reports/actions/workflows/report-files.yml/dispatches -f ref=main`).
- **The email** is remembered on the computer, sent to the service privately and never put in the issue. The
  in-game `#comment` bubble has no email field.
- **When it can't be sent,** the report is saved beside the game's logs (`Reports/`) and the player is told
  where. The tests switch sending off (`-D<package>.reportRelay=off`) and never show a modal prompt.
- **The code is core's** (`java/src/vmcore`: `Reports`, `ReportForm`, `TestReport`, with `GameLogs`); the game
  supplies only a `vmcore.Reports.Host` (the template's `GameReports`: id, names, where the game stands,
  categories, texts in the player's language) and installs it in its `addTo`, after `GameLogs`. Its `build.py`
  packs the code with `vmod.custom_code(OUT, WORK, PKG)`. `test/CheckReports.java` checks it in every build.
- **A new module is registered with the service** before its first delivery: one `MODULES` line in
  fairplay-service `src/reports.js` (id = the module's `reportId` in `module.json`), its labels in
  vassal-module-issues `labels.yml` and `categories.yml`. `new-module.sh` prints both. Mark deploys the service.

## Pending-moves badge (every module; Mark, 2026-12-10)
- "The widget is good. Promote it to standard." Every module calls `vbase.badge.PendingBadge.start(() -> "<key>")` in
  its `addTo` (after the Vassal fix) and `PendingBadge.stop()` in `removeFrom`; `<key>` is its release key (as in
  `tools/publish-release.sh`: `waterloo200`, `hereistand`, `fleet`).
- It installs a helper that starts at login, so the player is asked once for all their modules (Mark: "if the badge
  is already installed, turn it on per module. If first time for any module prompt, otherwise take the last answer"):
  a module new to the computer turns itself on when the helper is there, else takes the last answer from any module,
  and asks only when there is none. The preference (General tab) turns it off for that module alone.
- While on, the helper shows the module's turn-based games waiting on the player and its update line (full releases
  on vassal-module-issues only, never dev builds). See vassal-base `docs/pending-moves.md`.

## Discord status (every module; Mark, 2026-12-09)
Mark: "Adopt multiplayer support (fairplay, play by turn, discord integration etc) for core and all vassal modules".
Every module sets the player's Discord status through vassal-base's `vbase.discord` (vassal-base `docs/discord.md`),
the same as the C&C UE modules: "Playing Vassal", the game (or game and scenario), and Solo / Solo vs the bot /
Online / Turn-based with where the game stands ("Turn 3") or "Game over", with the module's picture and the Vassal logo.
- **How a game uses it:** in `addTo`, after `VassalFix.install`, call `vbase.discord.DiscordStatus.start(host)` with a
  `DiscordStatus.Host` giving at least `name()` and `asset()`, and `turn()`, `settingUp()`, `bot()`, `over()` where the
  game has them; call `DiscordStatus.changed()` when the turn or phase moves on. Put the option in the game's own
  preferences tab (`prefsTab()`). Never pass the player's Vassal password (`getUserId()`) or any personal detail.
- **The picture:** one 1024x1024 PNG per module, keyed by its short name in lower case, uploaded by Mark to the shared
  "Vassal" Discord application (Developer Portal > Rich Presence > Art Assets); keep a copy in the repo and in the
  delivery folder's `Discord/` (Mark, 2026-12-03).

## Fair Play dice (every module that rolls; Mark, 2026-12-09)
Games between people on different computers roll through the Fair Play service, as the C&C UE modules do: vassal-base
`vbase.fair` (vassal-base `docs/fair-play.md`). Every roll is signed by the service, bound to what it is for, numbered,
and checked on every other computer as it arrives; a roll that fails a check, or one made without the service, stands
and is reported in the chat log (⚠), never blocked and never a popup. Solo, hot-seat and bot games roll locally.
- **How a game uses it:** `FairPlay.start(host)` in `addTo` (Host: `serviceModule()` = the module's report id, which
  must be in the service's MODULES; `label()` = the scenario only; the option in the game's preferences tab). Make
  **every** roll through `FairPlay.roll(description, count, sides)`: the description is public text that says what the
  roll is for ("Combat at the farm, turn 3: 4 blocks"); send `roll.command` with the step, **before** the step's own
  commands; put `roll.note` in the roll's log line; record the step as revealed for Undo. Never `new Random()` or
  Vassal's RNG for a game roll (picking at random from a roll: `roll.more()`).
- **Privacy:** never a player's name or Vassal password in a description or label.
- **Discord sign-in and bans (Mark, 2026-12-13):** secured games in this project's modules need the player signed in
  with Discord (Tools > Sign in with Discord…); Mark bans players from his Discord server and the service refuses
  them. vbase does it all: unsigned, the roll is made here (logged as not secured) and the sign-in window is offered;
  banned, the chat says so and rolls are made here. A module that starts service games itself (hidden hands) handles
  `DiceService.Refused.signIn()` and `banned()` the same way, never a dead end.

## Turn-based play (every module; Mark, 2026-12-09)
Players on different computers can play turn by turn, days apart, through the Fair Play service's rooms, as the C&C UE
modules do: vassal-base `vbase.room` (vassal-base `docs/rooms.md`). Every command Vassal logs goes to the room, so the
module needs no encoding of its own; the opponent fetches it, or gets it live while both are in the game. A move the
service refuses (not this seat's turn, no connection) is kept, reported in the chat log (⚠) and sent with the next one.
- **How a game uses it:** `TurnBased.start(host)` in `addTo` (Host: `serviceModule()` as for Fair Play; `awaiting()` =
  the side whose decision comes next, or null once the game is over; `label()` = the scenario only; `sides()`, `turn()`,
  `bot()`). Return `TurnBased.status()` from the Discord host's `turnBased()`. A module that wraps BasicLogger's
  `logOutput` itself listens through `LogTap.listen` instead. Rolls in a turn-based game are always secured.
- **Privacy:** seat names are sanitised side names; the room code is the only thing players share. Never a player's
  name or Vassal password in a label.
- **Test:** `TEST_PROPS="-Dvbase.diceUrl=http://127.0.0.1:8787" ./build.sh` against a local service (`wrangler dev`
  with the module in MODULES) plays start, moves both ways and join (test/CheckTurnBased.java); without it only the
  log hook is checked.

## Hidden hands (every module with private cards; Mark, 2026-12-09)
In a game between people on different computers, a card only its holder may see is dealt by the Fair Play service,
locked to that seat, as in the C&C UE modules: vassal-base `vbase.hands` (vassal-base `docs/hands.md`). No computer,
save, log or Synchronize then holds another player's hand. Solo, hot-seat and bot-only games keep cards locally.
- **How a game uses it:** the rules code holds the hands. `HandService.register` the deck (card names) and seats (each
  with its side), `claim` each seat with `new HiddenHands(module, game).key()`, `deal` off the UI thread and put the
  deal number, `Hands.wire(slots)` and the signature in the command (never the card), open your own with
  `hands.open`, and put `Hands.wire(card)` in the command that plays it. Every computer checks `dealOk` and `playOk`;
  a failed check is reported in the chat log (⚠), never a popup. Hand sizes stay public.
- **Decide on public information:** a rule that needs a hidden card (a random discard) picks the slot from public
  information and then `HandService.reveal`s it; nothing may pause or answer differently because of a card the
  other side cannot see.
- **Extras** (vassal-base `docs/hands.md`): pass a held card to another seat (`HandService.pass`), a private review
  of another seat's hand (`show`), a public draw for a rule that reads a drawn card (`draw`), cards that join or leave
  the deck mid-game (`register` with `aside`, `deck`). Each is checked on every computer, as deals and plays are.
- **Privacy:** the seat key comes from the player's identity on this computer (`vbase.room.Identity`), never from
  Vassal's getUserId().

## Sealed choices (every module with secret simultaneous choices; Mark, 2026-12-09: on by default)
A choice the rules make in secret and at the same time (both sides assign units, bid, pick orders) is sealed on each
computer and opened together: vassal-base `vbase.sealed` (vassal-base `docs/sealed.md`). The other side learns only
that the choice was made, until every side has made it.
- **How a game uses it:** `Sealed.start(host)` in `addTo`; `Sealed.seal(what, side, text)` when a side commits (send
  and execute the command); when `Sealed.allSealed(what, sides...)`, each side's computer sends `Sealed.open(what, side)`;
  apply the choice in `Host.opened` on every computer. Keep the pieces off the map or masked until then: their moves would
  show the choice. A mismatch is reported in the chat log (⚠), never blocked.
- **Default:** on in games between people on different computers and in turn-based rooms (preference "Seal secret
  choices"); solo, hot-seat and bot games open at once. Opening is a reveal for Undo.
- **Privacy:** `what` names the choice and turn; never a player's name or Vassal password.

## Undo and Redo (every module; Mark, 2026-12-09)
Mark: "undo and redo follow the core rules established by ccue, including buttons ... those should apply universally
with my vassal modules". The rules, buttons and keys are vassal-base's `vbase.undo` (vassal-base `docs/undo.md`,
copied into core `java/src/vbase/`); in short:
- **Undo** takes back your **own** steps one at a time, never past a step that rolled dice, drew cards, revealed a
  hidden piece or card, or answered the opponent; solo and hot-seat have no limit; an observer never undoes. An undo
  is **never logged** (no "UNDO:" lines). **Redo** puts back what you undid, exactly as played, until a new step.
- **Vassal's own Undo** button and key use the module's Undo under the same limit (`VassalSteps.claimVassalUndo()`),
  so a player can never take back a roll through Vassal's toolbar.
- **The buttons:** the Undo and Redo pair (`UndoRedo.pair()`, mirror arrows, same size), hovers saying what each would
  do now or why not; greyed buttons readable (`vbase.ui.ReadableButton`, for every button a module makes).
- **Keys:** Ctrl/Cmd+Z and Page Up undo; Ctrl+Y or Ctrl/Cmd+Shift+Z and Page Down (when there is something to redo)
  redo (`UndoRedo.keys`).
- **Back and Reset**, where a game has phases: Back is Undo; Reset takes back the current (or just-ended) phase, never
  past the limit.
- **How a module does it:** a module whose steps are Vassal commands records each one after making it:
  `steps.record(command, logLine, side, revealed)` (`VassalSteps`); a module with its own record supplies an
  `UndoRedo.Host` using `Undo.limit`/`refusal`. Whose step it was and whether it showed hidden information are the
  game's to say. The texts are English built in; pass the module's translations with `Texts.or(...)`.
- A module with no rules code of its own (pieces moved only by hand in Vassal) keeps Vassal's Undo for now: it can't
  tell a roll from a move. Say so in its handover.

## Vassal fixes (custom code standing in for Vassal, to be removed)
Where Vassal itself falls short of a standard and Mark has proposed the fix to Vassal, modules carry the same
behaviour as module code until a Vassal release has it. The code is in **vassal-base**
(RiverWanderer-Vassal/vassal-base, public, LGPL; Mark, 2026-12-08), shared with the C&C Ultimate Edition modules;
core copies it at a release tag into `java/src/vbase/` with `tools/sync-base.sh` and modules get it through
`tools/sync-core.sh`. What it does, and how to remove it: vassal-base `docs/vassal-fixes.md`. In short:
- One About for the module where the system puts it (Mac application menu; elsewhere the last item of Help), an
  About box that follows the system, Vassal's 16 px logo and "Vassal Engine <version>" at the bottom right of every
  About (Mark's own standard), the module's own icon in the Mac Dock, and its name (not "java") there through a
  one-time restart (off in Preferences > Compatibility, Mac only).
- **How a game uses it:** keep the About Screen in the buildFile (`V.documentation(x, about_image=...)`), so the
  module still has an About without the custom code (`./build.sh --plain`), and call it **first** in the game's
  `addTo`: `if (vbase.vassalfix.VassalFix.install(GameAbout::show)) return;` (the About pattern, "About, Start Screen
  and Privacy" below), or `install(null)` for Vassal's plain About box. When it returns true the Player is about to
  halt for the Dock name's restart, so nothing else may be set up. `vmcore.vassalfix.VassalFix` still passes the
  call on for games not yet changed. **Pack `vbase` into the module:** `V.custom_code` in `src/vmod.py` does; a game whose
  own `build.py` copies compiled packages itself must copy `vbase` beside its package and `vmcore`, or every test
  fails with `NoClassDefFoundError: vbase/vassalfix/VassalFix` (Waterloo 200, 2026-12-09). `test/CheckVassalFix.java` (run by `VassalTest`) checks it in every build.
- **To remove:** as vassal-base `docs/vassal-fixes.md` says, then delete `test/CheckVassalFix.java` and its line in
  `VassalTest`, and the `VassalFix.install` line in each game's `addTo`.

## About, Start Screen and Privacy (every module of a published game; Mark, 2026-12-13)
The C&C UE modules' About pattern, standard for every module (vassal-base `vbase.about`, `docs/about.md` there; the
template's `GameAbout.java`). Fill in the game's own designer, publisher, policy and links; where the publisher has
its own fan or licensing policy, use its wording in place of GMT's.
- **About window** (Help > About, and About... on a Start Screen), top to bottom: the **picture** (box art, the module's
  title and version, and no other words: all text goes below it, readable at normal size); the **heading line** "A
  Vassal module for <Designer>'s <Game>." (no scope line); the **notice**, three short lines: "Produced under
  <Publisher>'s Fan Creation Policy." (the policy's name links to its page), "All original game content for <Game> is
  copyright and TM <Publisher>, and may be used only under that policy.", "Unofficial: not a <Publisher> product, and
  not endorsed by <Publisher> or <Designer>." ("unofficial" once, nowhere else in About); the **buttons** Credits,
  Find a copy (not in Guest builds), Licence, Privacy, Close; Vassal's logo and version small at the bottom right.
  Text always wraps; one About window at a time. Wire it with `VassalFix.install(GameAbout::show)`.
- **Box covers:** where the picture shows overlapping box covers (base game and expansions), each box is a click
  area opening that box's page on the publisher's site, with a tooltip naming it. Hovering any visible part brings
  the whole box to the front (drawn whole, drop shadow and edge) and all of it opens its page until the pointer leaves.
  A Start Screen uses the same picture (`vbase.about.Picture`) and behaves the same way.
- **Start Screen and scenario browser** (a game that has them): no pre-game bar at all (no Display/Style/Pieces menu,
  no Vassal toolbar buttons, no chat); display settings stay in Preferences and on the game's toolbar on the
  battlefield; the game toolbar appears only on the battlefield; the window opens fitted to the page, capped at the
  screen size; Privacy is reached from About, not from the Start Screen.
- **Privacy page** (About > Privacy): `vbase.about.Privacy.html` with only the features the module really has, in its
  fixed order (secure dice, reporting, game files for support, how it is used, server records, turn-based games and
  Discord, your data, last updated). Short and plain, nothing about Vassal passwords. Every statement must match what
  the service does: when a retention period changes in the service, change the page in the same release.
- **Outside About:** `module/LICENSE.txt` and the README carry the full notice and the "Reusing this module" section
  ("Licences" below); the code licence split and both licence texts for GMT games; **no publisher rule book, playbook
  or rules HTML inside the .vmod** (Help > Rules opens the publisher's own published copies; player aids and reference
  cards used as component art may stay); the decisions recorded in the private art repo's licence note (as art-gmt
  `GMT-VASSAL-LICENCE.md`).
- **Checklist for a module:** picture with art, title and version only; heading, then the notice with the policy
  linked; box areas with hover-to-front and click to the publisher's page, in About and the Start Screen; no pre-game
  bar on the Start Screen or in the browser; Privacy lists only the module's real features, with true retention
  periods; LICENSE/README notice and "Reusing this module"; no rule book PDFs in the package.

## Map buttons and hand windows (every module; Mark, 2026-12-18)
- **Map buttons** ("Vassal+" map options): every play map has the buttons at the top right of its visible area: zoom
  in, zoom out, the whole map, and a comment button where the game takes comments (`vbase.ui.MapButtons.add`). They
  float over the map, so a click never reaches a piece.
- **Hand windows:** every player hand or private map in a window of its own opens fitted to its contents the first
  time, is moved and resized freely, and opens again as the player left it, kept per arrangement of screens
  (`vbase.ui.HandWindows.manage`). Never a fixed size or place.
- The template's `Welcome.setup` does both for every map at the first game; vassal-base `docs/map-and-hands.md`.

## Art and files
- **Assets are saved twice:** in the repo (`assets/`, or `ART_DIR` for art that may not be committed) and in
  the delivery folder (`tools/deliver.sh` copies `assets/`). Never leave a made or fixed asset only in `out/`.
- Commit only art you may share. Publisher scans stay out of the module's git. They live in Mark's private art
  repos, one per publisher (`RiverWanderer-Vassal/art-gmt`, `art-vento-nuovo`, `art-victory-games`; Mark,
  2026-12-09): `<game>/art/` is exactly what the build reads as `ART_DIR`, `<game>/sources/` the originals,
  `<game>/MANIFEST.sha256` the checksums. Name it in module.json, `"art": {"repo": "RiverWanderer-Vassal/art-vento-nuovo",
  "path": "waterloo-200/art"}`: `./build.sh` then uses it (fetched by `tools/get-art.sh` on the first build into
  `~/.cache/vassal-module-art`, never iCloud, Dropbox or Documents; run `tools/get-art.sh` to update it). `ART_DIR`
  or an `art-private/` folder still win when present. New or fixed publisher art goes into the art repo by PR.
- **Bevelled counters** (games with die-cut cardboard counters; Mark, 2026-12-21): the build bevels each counter's
  picture with `src/bevel.py` (`bevel.bevel_images(IMG, names)` in `src/build.py`, after the art is in place): a
  raised edge that follows the counter's own outline from its transparency (round, hexagonal, rectangular), lit
  from the top left. Only the build's copies are changed, at full size and as PNG; the source art never is. Not for
  blocks, cards or markers that are not cardboard counters in the game.
- **Delivery:** `tools/deliver.sh` puts the build in the delivery folder (`deliverDir` in `module.json`) under
  the same file name every time, with one stub `<Name>-v<version>.txt` beside it (version, checksum, a
  `Previous:` line); the old stub goes when the new one arrives (one in, one out).
- **Never overwrite an open .vmod, and ask to close only the module that is open** (Mark, 2026-12-21). Vassal keeps
  no file handle on a loaded .vmod, and "some Vassal is running" is not an answer. `deliver.sh` refuses only when a
  Vassal Player's command line names that exact .vmod, or the module's open marker beside it
  (`.<Name>.vmod.open`, from vassal-base `OpenMarker`) has a heartbeat under 5 minutes old, which also covers the
  other Mac over iCloud; it names the computer. A thread with folder access only reads that marker the same way.
  Otherwise deliver at once, without asking. Never judge by window titles.
- **Game logs folder:** a module that saves game logs automatically writes them to
  `Documents/Vassal Module Logs/<game>/`, one folder per game holding its `.vlog` and `<name> chat.txt`
  (Mark, 2026-12-03; C&C modules keep their own folder). The tests point it under `out/`, never Mark's
  real Documents folder.
- **Dropbox is only for files shared externally** (the release copy players download). Development builds,
  source bundles and work files never go there; a release copy goes to Dropbox only when Mark asks.
- Delete work files you made on Mark's machine once they are no longer needed.

## Licences
- **Core and vassal-base files are LGPL 2.1** (Mark, 2026-12-10): every file in `core-files.txt`, wherever it is copied.
- **A module's own files** are LGPL 2.1 too (the repo's `LICENSE`), unless the module chooses the **Fan Module Source
  Licence 1.0** for them, as GMT games do (Mark, 2026-12-12): source-available, only to play that game in Vassal or
  CyberBoard, within the publisher's fan policy, free of charge, no ports to other platforms, no commercial use.
  Such a repo has `LICENSE` (which files are under which licence, by `core-files.txt`), `LICENSE-LGPL-2.1.txt` and
  `LICENSE-FAN-MODULE.md`; its game source files carry `SPDX-License-Identifier: LicenseRef-Fan-Module-1.0`, and
  its build copies both licence texts into the .vmod. `new-module.sh --publisher GMT` sets all of this up, with
  GMT's three-line notice (`"notice"` in module.json) in Vassal's About box and in `module/LICENSE.txt`. Here I
  Stand (from v0.3.129) is the first. A core file never carries the fan licence.
- Neither licence covers the publisher's art, rules or text (`docs/copyright.md`).
- **Reusing this module** (Mark, 2026-12-12): every GMT module, whatever its code's licence, says in its `LICENSE`,
  `README.md` and `module/LICENSE.txt` (inside the .vmod) that GMT's content may be reused only under GMT's Fan
  Creation Policy, else by asking GMT (licensing@gmtgames.com); `new-module.sh --publisher GMT` writes it. Every other module has the same section in `README.md` and
  `module/LICENSE.txt` (Mark, 2026-12-12: "that can apply to any module"): the publisher's content may be reused only
  under that publisher's own fan or electronic-module terms, linked, where it has published any; where it has none
  (checked and recorded in `docs/copyright.md`; never guessed), the section says to ask the publisher or present
  rights holder before reusing any of it. The module's code stays under the licence in `LICENSE`.

## Workflow
- A branch and pull request per change, test results in the description; a release PR carries
  `Release: vX.Y.Z`. Give links to PRs, issues and branches whenever you mention them.
- Bump the version and add a `module/CHANGELOG.txt` line with every build that is delivered.
- Don't distribute the module publicly until `docs/copyright.md` says it may be.
- **Releases go through the public issues repo** (Mark, 2026-12-09: "pushing all public releases via the public
  issues repo ... should be a general rule"; "we do also need a way to publish dev releases"). Every release a
  player or tester downloads is a GitHub release on `RiverWanderer-Vassal/vassal-module-issues`, made by
  `tools/publish-release.sh` (on Mark's Mac: cloud sessions can't create releases). It carries the built .vmod under
  its one delivered name and What's new (every changelog entry since the last release of that kind), and writes
  `releases/versions.json` last, so update checks never offer a version that isn't out. Tag `<key>-v<version>`
  for a public release, `<key>-v<version>-dev` (a GitHub pre-release, the `dev` line of versions.json) for a test
  build; `<key>` is `release.key` in module.json, else the report id in lower case (`waterloo200`, `hereistand`),
  the same key as the Discord picture. The C&C Ultimate Edition modules use the same repo and scheme.
  A public release only when Mark asks ("dev to live", which also puts the copy in Dropbox), a dev release when he
  asks for one for testers ("dev to testers"); give `--library <page>` once the module is in the Vassal library,
  so a release is never ahead of it.
