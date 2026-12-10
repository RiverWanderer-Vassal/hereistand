# Here I Stand: plan and milestones

Proposed 2026-12-08, to agree with Mark before deep work. Each milestone is one or more pull requests, each
delivered to iCloud "Claude Vassal Development/Here I Stand" and tested by Mark in Vassal.

## Sources
- Rules Manual 2023, Scenario Book 2023 (scenarios 1517, 1532, Tournament, and the Two-Player Variant at the back),
  PAC-1, PAC-2 (sequence of play, the two-player sequence on its back), PAC-3 (debaters). Project files:
  hereistand/rules.
- FAQ: the designer-reviewed "Here I Stand FAQ" (Google Doc; sections by rule number, Scenario Book FAQ, Card FAQ,
  Unresolved Matters) and the rozzwell.com card manifest (card text, CP, entry turn, removal, per-card FAQ). Every
  card event and rules area is checked against both; unofficial (margin-commented) and unresolved items are listed in
  docs/handover.md with the reading chosen.
- Art: community module v3.5.0 (map, counters, cards, power cards), under an assumed standard GMT Vassal approval
  (Mark, 2026-12-08; docs/copyright.md).
- No official solitaire system or bot exists that we found; the bots are designed from the rules.

## Shape of the module (standards)
- Core and vassal-base standards: generated from source, tests in every build, logs for every action, Help > Report
  an issue, test reports on close/crash, game logs to Documents/Vassal Module Logs/Here I Stand, About and Dock
  icon from the box art, Discord status (key `hereistand`), translations with the English originals always in Help.
- From CCUE: the pointer, the player's own side at the bottom where it applies, prompts on or by the piece (not in
  the top bar), smooth trackpad zoom.
- Enforcement as Fleet: refuse an illegal action at the earliest point it can be fixed; one legality test for the
  bar, keys, drags and menus; undo for the last action, the impulse and the phase; a Free mode switch.
- Hidden hands: each power's cards are seen only by its player; bots see only what their power may see.
- One rules engine in Java (`Engine.act`, as Waterloo 200), with game data (spaces, connections, passes, ports,
  sea zones, language zones, cards, leaders, debaters, setups) in source files checked by tests against the rules.

## Milestones
| Version | What it brings | Playable as |
|---|---|---|
| v0.1 | The table: map with every space, connection, pass, port and sea zone as data; all units, leaders, debaters, explorers and markers; six power cards, Religious Struggle card, Diplomatic Status display, VP and turn tracks; main and diplomacy decks with hidden hands; set-ups for 1517, 1532, Tournament and Two-Player; automatic VP; Help with all rule books; all standards above | Hand-moved, fully logged |
| v0.2 | Turn engine: every phase of the sequence of play (PAC-2), card draw, impulse order, passing, Spring Deployment, Winter, victory checks; the guide bar and undo | Phases guided, actions still by hand |
| v0.3 | Religion: Reformation and Counter-Reformation attempts, debates, burnings, Bible translation, St Peter's, Jesuits, Protestant states | The religious game enforced |
| v0.4 | Two-Player Variant complete: its political limits, Diplomatic Deck and sequence; the land war it needs (movement, LOC, field battle, siege and assault, retreat), and every card event that can occur in it | Two-Player game fully enforced |
| v0.5 | Papacy and Protestant bots | Two-Player game solo, either side, or bot against bot |
| v0.6 | Six-power war: naval movement and battle, piracy, interception and avoid battle, minor powers, declarations of war, alliances, peace, ransom, excommunication, Henry VIII's marriages, New World | Six-power game enforced except remaining events |
| v0.7 | Every remaining card event, mandatory events, response and combat cards | Six-power game fully enforced |
| v0.7.x | Hidden hands for games between people on different computers (core vbase.hands, from the multiplayer thread, 2026-12-09): each power's hand dealt by the Fair Play service, random draws from a hand through HandService.reveal | Hands hidden and checked in online play |
| v0.8 to v0.11 | Ottoman, Hapsburg, France, England bots, including bot diplomacy (offers and answers by fixed policy) | Any mix of players and bots |
| v1.0 | Bot-against-bot runs over many games with no refused step; tutorial; tidy-up | Release candidate |

Each bot: plays through the same entry points as a player, scores candidate actions with a power-specific
policy from the rules and the designer's notes (victory paths per power), with some randomness, and logs its
reasoning in short lines.

## Open questions for Mark
- Milestone order (two-player first, as above, or all six powers' rules before any bot).
