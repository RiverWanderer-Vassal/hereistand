# Here I Stand Vassal module: notes for Claude

Generated-from-source Vassal module, made from the core template. Read first:
- `docs/core-rules.md`: the rules for every module (building, logs, player text, art, delivery, workflow).
  A core file: to change a rule, change it in the core repo and sync.
- `README.md`: layout, build and tests. `docs/handover.md`: current state and decisions (keep it up to date
  at the end of each piece of work). `docs/copyright.md`: rights.

## Core files and game files
Files listed in `core-files.txt` come from the core repo (`core` in `module.json`); `.core-version` says
which core commit they match. Don't edit them here: change them in core (the core thread), then run
`tools/sync-core.sh` in this repo, rebuild, and open a pull request. Everything else is this game's.
`tools/sync-core.sh --check` says whether this repo is behind core; run it at the start of a thread.

## This game
- Game: Here I Stand, 500th Anniversary Edition (GMT Games, designer Ed Beach). Six powers: Ottoman, Hapsburg,
  England, France, Papacy, Protestant (impulse order, rule 3.2).
- Rules source: Rules Manual 2023 ("HIS_RULES_2023-Final"), Scenario Book 2023, player aids PAC-1, PAC-2 (sequence of
  play) and PAC-3 (debaters), all in the project's files at hereistand/rules (PDFs with a text layer, plus .txt
  extracts). FAQ: "Here I Stand FAQ" (Google Doc 1JqkAYkJ3B6lDqZ0OMNnIy_ZdhKGlQwMfwpx_pZv-CFQ, rulings reviewed by
  Ed Beach; margin-commented items are as yet unofficial; text copy in hereistand/rules/HIS_FAQ_designer-reviewed.txt),
  and the card manifest https://rozzwell.com/hismanifest/ (every card 1-116 and 201-219 with its text and card FAQ;
  Mark, 2026-12-08). Check both before ruling. Cite the rule number in every "Rules check" line and code comment. The rule book beats Mark's suggestions; tell him when they differ.
- Art: from the community module Here_I_Stand_500th_3.5.0.vmod (Vassal Library; maintainer's contact in its notes;
  no licence file), copy in the project's files at hereistand/art-original. Mark, 2026-12-08 (said twice): the art is
  covered by a standard GMT Vassal approval/licence; nothing waits on GMT or the community module's author.
- Public repo, code only (Mark, 2026-12-10): never commit GMT's art, rule books, card text or
  scans here. They live in the private repo RiverWanderer-Vassal/art-gmt (`here-i-stand/art`: the pictures, `rules/`,
  `cards-text.json`, `discord/`); `./build.sh` fetches them (tools/get-art.sh) and every delivered build has them.
  GitHub builds have none: `src/art.py` draws same-size stand-ins from `src/data/art-sizes.tsv`, the rule books are
  one blank page, cards have no text. A new picture goes into art-gmt (with MANIFEST.sha256) and art-sizes.tsv.
  Personal details stay out too (commits use the GitHub noreply address). The old private repo
  (`hereistand-archive`) keeps the history up to v0.3.77.
- Licences (Mark, 2026-12-12): files in core-files.txt (vmcore, vbase, core tools) are LGPL 2.1; everything else is
  this game's code under the Fan Module Source Licence 1.0 (`LICENSE-FAN-MODULE.md`: Vassal/CyberBoard only, within
  GMT's Fan Creation Policy, no ports, no commercial use). `LICENSE` explains the split. A new game source file starts
  with the `SPDX-License-Identifier: LicenseRef-Fan-Module-1.0` header. GMT notice: three lines (`GMT_NOTICE` in src/build.py).
- Enforcement (coordinator, 2026-12-04, Fleet standard): refuse an illegal action at the earliest point the player
  can still fix it, never a dead end; one legality test shared by the bar, keys, drags and menus; undo for the last
  action, the impulse and the phase. A Free mode switch as in Waterloo 200.
- Bots for all six powers (Mark, 2026-12-08). No official solitaire system found; bots are designed from the rules,
  as Waterloo 200's were, and play through the same entry points as a player.
- Plan and milestones: docs/plan.md.
