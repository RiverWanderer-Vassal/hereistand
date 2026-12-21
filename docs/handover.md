# Here I Stand: handover

Status on 10 December 2026:
- **Version:** v0.3.77 (`module.json`; core 02df49f, base v0.12.0 with the pending-moves badge started in Welcome.addTo): the table, the four set-ups, the map as data, the turn engine (phases,
  card draw and deal, impulses and passing, base VP), Luther's 95 Theses, Reformation attempts, the Diet of Worms,
  impulses with CP spending (11.1), the religious actions (18) theological debates (18.5), and the land war's
  moves, interception, avoid battle, field battle, retreat, sieges laid and control of unfortified spaces (12 to 14), and the Two-Player Diplomacy Phase (Diplomatic cards, invasions placed by their controller, Papal peace by suing or Papal Bull). v0.2.1 delivered 2026-12-09 (iMac: default python3 3.15 has no Pillow; the build uses python3.13). No release copy.
- **Source art:** the community module v3.5.0 (copy in the project's files at hereistand/art-original). Covered by a standard GMT Vassal approval (Mark, 2026-12-08).
- **Public, code only (2026-12-10):** to stop paying for Actions minutes, Mark chose a new public repo with a fresh history (LGPL 2.1, like vassal-base); the old repo, whose history holds the GMT art, rule books and card text, stays private as `hereistand-archive`. GMT's material is in the private art-gmt repo (`here-i-stand/art`: pictures, `rules/` PDFs, `cards-text.json` keyed by card picture, `discord/`), fetched by `./build.sh`; a build with it is identical to v0.3.77's. GitHub builds use stand-ins (`src/art.py`, sizes in `src/data/art-sizes.tsv`); the card-text test runs only with the art.
- **Licences (v0.3.129, Mark, 2026-12-12):** the game's own code and data (everything not in core-files.txt) is under the
  Fan Module Source Licence 1.0 (`LICENSE-FAN-MODULE.md`): Vassal/CyberBoard only, within GMT's Fan Creation Policy, no
  ports, no commercial use; the shared core and base code stays LGPL 2.1 (`LICENSE-LGPL-2.1.txt`); `LICENSE` explains
  the split; both texts ship in the .vmod. Copies taken before v0.3.129 keep the LGPL. The GMT notice is three lines
  (`GMT_NOTICE` in src/build.py; About box, module/LICENSE.txt, README, LICENSE). v0.3.130 adds "Reusing this module"
  (Mark, 2026-12-12: GMT content reusable only under GMT's Fan Creation Policy) to LICENSE, README and module/LICENSE.txt.
- **Plan:** docs/plan.md (milestones v0.1 to v1.0), waiting for Mark's agreement.

## Core sync b46c1f3 (v0.3.217)
- vassal-base v0.21.0: open-module heartbeat marker (.<Name>.vmod.open); tools/deliver.sh refuses only when this module is open.

## Bevelled counters (v0.3.216)
- Mark, 2026-12-21: "bevelled counters will look better in games with cardboard counters. Apply this to HIS also".
- Core's src/bevel.py works on PNG only; HIS counters are SVG (vector + small embedded PNG), and rasterising them would
  lose quality. So src/svgbevel.py (module-owned) adds an SVG filter inside each counter file at build time: outline
  (alpha >= 128) eroded and blurred, diffuse light from the top left, white/black edge only, clipped to the outline.
  Tuned by eye against core bevel.py on the same counters (SCALE, GAIN, SHADE).
- build.py bevels every picture of K.pieces() except cards (HIS-*). Check.java renders Unrest.svg through Vassal's
  own SVG loader (out/bevel-unrest.png) and checks the top edge is lit (art builds only).
- Core sync f3371fa (vassal-base v0.20.2: Dock icon transparent surround).
- If core wants SVG bevels for other modules, svgbevel.py can move to core.

## Core sync 296c247 (v0.3.215)
- Core PR 61: every PieceSlot gets its own gpid; pack() refuses gpid 0 or clashes. build.py's own CardSlots and
  PieceSlots (decks, palettes, unit counters) use x.slot_gpid(S.GPIDS.get(txt)).

## Issue 129: Renegade owner, unrest removal (v0.3.214)
- Mark's game 26121602 (log read from the Mac): England besieged Brussels from Antwerp; Charles Bourbon then put the
  Renegade leader in Calais. leaders.json gives him "Independent", so Land.hasEnemy(England, Calais) was true and
  Land.loc found no source (Antwerp was in unrest, Calais held an "enemy"): no assault. Property Renegade = the playing
  power (set in the bourbon step, cleared in Winter 19.2); Land.owner reads it.
- Unrest: Guide splits "remove unrest (1 CP)" from "control an unfortified space"; ChoiceLights.pickSpaces lights
  removable unrest spaces; HisMenu.picksAt labels "Remove unrest in X (1 CP)". Land.controlBlock no longer refuses a
  fortified space in unrest (12.4 has no such limit).

## Hover picture face (v0.3.213)
- Mark, 2026-12-16 ("another non-fix"): Brandenburg's hover said Protestant but showed the Hapsburg marker's Catholic
  (yellow) face. HisMenu.picture cached by BasicName, shared by both faces; now keyed by the face too.
- The state was right: a Protestant home space turned Protestant stays Hapsburg-controlled until the League (21.6, League
  "convert all Protestant home spaces"; 2.4 marker examples 5-7). The note now says so.
- Test reads the Wittenberg hover picture's pixels (white = Protestant face) and saves the hover as
  tmp/his-hover-wittenberg.png.

## Six Wives as an event (v0.3.212)
- Mark, 2026-12-16: on Turn 1 the choice window listed Six Wives under "1 event not playable now" (the marriage only
  starts Turn 2) and the hand's Event button was greyed, though the card's war option is its event (card 3 text, 21.3).
- Guide: card 3 gives event-menu rows "…: war on X, then 5 CP" (action sixwives) and "…: advance Henry's marriage"
  (event, greyed before Turn 2); it goes to NOT_NOW only when neither is open. The separate Six Wives menu is gone.
- HisMenu.cardPlays: Event button covers event + sixwives (isEvent); with several, a click opens a list of them.
- Turn-long events (6.1: Augsburg Confession, Printing Press, The Wartburg): Events.turnEffect places the marker on
  this turn's Turn Track box (rows below the Turn marker, clear of Thomas More); Events.clearTurnEffects at Card Draw.

## File name HereIStand(Training).vmod (v0.3.211)
- Mark, 2026-12-16: "yes" to renaming the file. module.json name = "Here I Stand (Training)", so build.py and
  tools/deliver.sh (name without spaces) make dist/HereIStand(Training)_vX.vmod and deliver HereIStand(Training).vmod with
  stub HereIStand(Training)-vX.txt. The old HereIStand.vmod and its stub were removed by hand at the first delivery.
  Log/report folders and Discord keep "Here I Stand" (Java constants).

## Shown name everywhere (v0.3.210)
- Mark, 2026-12-16: "should be called Here I Stand (Training)". moduledata <name> (Vassal's module list) and help @NAME@ now use
  build.py SHOWN_NAME; Preferences tab and two dialogs use HisAbout.NAME. Kept "Here I Stand": module.json name (vmod file
  name), GameLogs/Reports folders (vmcore uses host.name() for Documents/Vassal Module Logs/<name>/Reports), Discord status.

## Core sync e022cd4 (v0.3.209)
- Core PR 58: vmcore Reports.deliver no longer swallows a refused zip upload (why issues 120-128 had "No files attached");
  the zip stays in Reports/, the submit notes the service error. Flat zip entries.

## Six Wives from the hand; space hover (v0.3.208)
- Mark's game 26121601 (issue 128, no log attached; comments only). HisMenu.of(card) matched options by card name; the
  "sixwives" option names its target, so a hand click on card 3 gave only Event | CP. Now matched for card 3.
- HisMenu.noteAt falls back to the space under the pointer (HisMover.spaceAt 45) when no control marker is there;
  HisMenu.note(space, img) shows religion from Religion.protestant (none for Ottoman home spaces, 2.3).
- DOW payment in the Diplomacy Phase already accepts Home cards (9.6 bars only Mandatory Events).

## Event UI and bot parity review (v0.3.202 on; Mark, 2026-12-16)
- Mark: "similar cards - such as Gabelle Revolt and Revolt of the Communeros - should have the same level of support. There
  may be other cards that the module is not adequately providing a UI for. Or other bot actions - such as the Piracy one."
  Gabelle Revolt (80), Janissaries Rebel (82), Revolt of the Communeros (94), Pilgrimage of Grace (64), Cloth Prices (72),
  the Papal Bull's unrest and Book of Common Prayer all share Peasants' War's step (Events.unrestStep), so v0.3.201 covered them.
- v0.3.202, the two gaps behind "I didn't notice it":
  - ChoiceLights.pickSpaces(option): every pick step's spaces are lit (actions in ChoiceLights.PICKS: estep, dstep, attempt,
    flip, peace, invade, avoid, retreat, intercept; any argument that is a space; activate/deactivate/power words left out,
    Genoa and Venice being both minors and spaces). HisMenu.pickMenu: a click within 45 px of a lit space lists its picks in
    the step's own words, before any piece under the pointer is looked at (an enemy unit or a non-control marker on top
    returned without a menu). Still two clicks (space, then the pick): an attempt rolls dice, which undo can't take back.
  - Prompt.owes(options): the window opens whenever the person has a step that is not open at any time (Guide.ANY_TIME:
    halley, bonus). Prompt.waiting knew only EventStep, Land, Window, Respond, Attempts, Sue, Intervene, the own impulse,
    DSeg turn, Winter and Spring: a step kept in Piracy, NWChoice, Invade, DiploStep, Peace, Garrison, Janissaries, Rowers,
    RowersRoll, DebateWait or MinorWar on another power's impulse never opened it. Guide.STEP_PROPS is the one list of
    properties both the window and "waiting for ..." are keyed on (those were missing from both keys).

- v0.3.203, bots (findings B1 to B5; doc https://claude.ai/artifact/Qsy1HTJoFWNJEmoT2LUr7E): every "which space / which power" of an
  event step scored 5 plus the random tie-break. Policy.pick(power, step, option) now gives a view for unrest (Policy.unrestValue:
  6 x harm, +3 for an enemy key; own and allies below "Place no more"), unit placements (buildPlace/2, +1 for "All N in X"),
  the "for a power" markers (Policy.benefit: own 12, ally 5, enemy -6), Halley's Comet (Policy.halley; Bot.best skips a
  "halley" option scoring under 10, so the card is kept), Mercenaries Demand Pay, Informant, Akinji, Overture, The Prince,
  City State Rebels, Trace Italienne, Treachery! and foreign-war units. Null = no view: the old 5 stands.
  Policy.sixEvent: 48/50/53/54 only when the bot's own power is eligible; 64, 82, 88 by Policy.unrestOnEnemies (markers on
  powers at war: 20 + 9 each, from 2 or 3); 89 Ottoman 60; 99 New World powers 40; 91 for an own captured leader 50.
  B7: Bot.score "piracy": VP 8 (3 once the Ottoman has 20 VP or leads by 3), squadron 6, card 4 (16.4's example).
  Seeded games before: France gave Plantations to England; the Hapsburgs' Halley's Comet hit the Protestant twice;
  Janissaries went to Scutari, Nezh, Larissa and Coron.
- v0.3.204, B6 fleets (Mark, 2026-12-16: "yes"). Policy "fleets" section: seaNeeds(power) = the sea zones it wants ships in:
  a blockade (15.1; weight 10, 11 once it has more squadrons than those in the port), a one-zone crossing for an army
  of 3 or more in a port to a target no army stands within 4 land steps of (crossing(), 8), and a fight it should win
  (enemy ships beside its ports or siege, reachDice >= enemy dice + 2; corsairs 9, others 6). fleetAdd scores a declared
  move (whole stack only; into a wanted zone 24+, a step nearer 18+; never out of a wanted zone, never into ships it
  would not beat), fleetUseful gates the Naval Move action (37), transport() scores 16.3 (land way longer than the CP;
  enemy space 30 to 44; on enemy units only with 3 more), squadron() the build (40 blockade, 34 crossing, 30/25 against
  piracy for the first two beside a zone the corsairs can gather in), navalAnswer the interception.
  First try had crossings of up to 3 zones: one fleet can hold one zone, so the Ottoman squadrons went Ionian Sea,
  Adriatic Sea and back all turn. Hence one-zone crossings and "a fleet in a wanted zone stays".
  Seeded games (seeds 3 and 7): before 0 transports and no naval combat; after, the Ottoman landed on Rhodes and Tunis,
  12 naval combats in one game, no bot error.
- v0.3.205 (Mark, 2026-12-16: "fixes please yes. and can we have bots travelling across up to 3 sea zones ?"):
  - Crossings of up to 3 zones (Policy.crossing), planned only with as many naval units on the map as zones (16.3 step 2).
    fleetAdd: from a wanted zone all but one naval unit may go on to the next unheld zone of a crossing (n = free - 1);
    from anywhere else the whole stack moves. So a fleet strings itself out, one Naval Move a zone.
  - U6: Halley's Comet's "skips its next impulse" is not offered for the player's own power (Guide menu and the
    MoreEvents "halley" step). The card says "any power", so Engine.act still takes it.
  - B8: Policy.pick covers the Two-Player Diplomatic Deck steps: corsair, plague (Policy.unitPower), vienna, ships,
    marriage, henry, henryzone, henrymercs, henryregs. Not weighed: doria, venice, pressure (Protestant's two options).
- v0.3.206 (Mark, 2026-12-16: "decide on whether a 1 2 or 3 sea zone crossing is effective, and optimise risk and cost";
  "do also weigh intercept risks and impacts"). Policy "sea routes by cost and risk":
  - seaRoutes(port, zone): every way of 3 zones or fewer. routeCost: 2 a CP (zones + 1) plus the naval units each zone
    takes to hold; -1 when a zone holds enemy ships or the fleet is too small. crossing() takes the cheapest, from a port
    with a line of communication (Land.loc), so a way round a waiting fleet can beat the short one.
  - threat(zone) = the strongest enemy fleet next to it; holdUnits = squadrons to match it (1 to 4). fleetAdd leaves
    holdUnits behind in a wanted zone, not 1.
  - interceptRisk (16.1 step 4): for each enemy fleet next to a destination with no friendly ship, pIntercept(leader's
    rating) x the dice it has over the mover + 1, x 6; taken off the move's score.
  - landingRisk (16.3 steps 3 and 4, 13.2): chance any enemy army next to the port intercepts x 30 when it and the
    units there would match the landing force, x 10 within 2; taken off transport()'s score.
  - transport() refuses an enemy space when the origin port has no line of communication (12.1); seaNeeds keeps the
    crossing's zones wanted (crossing(pw, target, 0)) while an army is outside the target with no land line.
- v0.3.207 (Mark, 2026-12-16: "crack on with land too"): Policy.moveRisk(mover, from, to, formation), taken off every
  Bot.move score. Same conditions as Land.interceptors (13.2): not into a friendly fortified space not under siege, not
  across a pass, not by a besieged stack; one power's stacks only (the most units one power can bring). Chance any stack
  succeeds x 24 when the enemy would match the formation, x 10 within 2 units, 0 with the 2-unit margin kept.
  Found by the seed 7 game: Naval.interceptors offered an inactive minor's squadron an interception (22.1: "do not
  intercept or avoid battle"; naval units "remain in their port and defend"), a dead end for bots and people alike.
  Naval.interceptors and advanceAvoid now skip a power that is a minor (Naval.owner gives the minor's own name only
  while it has no major ally).
- Still open from the review: U5 a map pick is two clicks (space, then the pick), kept on purpose.

## Pick spaces on the map (v0.3.201)
- Mark, 2026-12-16 (issue 126, Peasants' War): the unrest picks were only a long list in the choice window. ChoiceLights.context(opts)
  now rings (magenta) every space an "estep space X" option names; a click opens HisMenu.spaceMenu with that pick. The
  unrest title says "click a lit space on the map". The report had no log (secrets missing); the game's chat log on the
  iMac stopped before the card, so who played it is unknown.

## Piracy marker and corsair gathering (v0.3.200)
- Mark, 2026-12-16: "the ottoman bot did not optimise its Corsairs for piracy (left one behind in Algiers). Also it has not
  placed a piracy marker". The marker was placed at the zone's ship point in the Control layer, so under the corsairs.
  build.py sea_marker_point writes a second point per zone (Z|zone|x|y|mx|my, inside the board.json outline);
  Data.SEA_MARK, Piracy.markPoint. Old saves keep their hidden markers until Winter (19.6).
- Bot: Policy.gather/pirateZone/corsairGain; navalAdd scores the bigger declared move higher (+4 into pirateZone); the
  Naval move spend scores 39 + 4*gain and "Initiate piracy" 36 + 3*corsairs (max 3), so it gathers before pirating.
  Mark's log was not read (his Mac was offline): cause of the corsair left in Algiers is inferred from the scoring
  (random tie-break between "1 to" and "2 to", and piracy outscoring the gathering move).

## Claude trial follow-ups (v0.3.199)
- Fair offers (trial 2026-12-14: a Claude bot asked 8 French towns for white peace and the Hapsburgs won on it):
  Talks.greed refuses a bot's own offer that gets more than twice what it gives plus 4 (Policy.itemValue), or yields
  keys that would open the receiver's Auto Win box (23.1). Only the bot's offers; the person may still offer more.
  The prompt says so. Default model Claude Haiku 5.5 (same speed, a tenth of Sonnet's cost).
- 23.1/23.2: the last key box is Auto Win, printed with no cards and no VP. Engine.lastUncovered now returns the box
  before it when Auto Win is open ("Victory points: France 21 to 1" and a 1-card draw, trial seed 4).
- "Bot stalls" in the trial were the harness: botGame6 stopped at the first empty bot look on the person's turn; a
  game's timer looks again every PACE ms and goes on (checked: the second look acts). The harness now looks once more.
  The "last refusal" it prints is often stale, not the cause. Why the first look is empty is not known yet.

## Turn 1 deal answered before England is done (v0.3.198)
- 8.1/9.1: on Turn 1 the partner confirms England's deal "now"; Bot.step now skips a bot England while a deal it
  announced waits for an answer, so a person's France or Hapsburg gets to confirm it (the bot England ended at once and
  the deal lapsed with a grudge). Refusing "done" instead made the bot England loop (Bot.best tries every option).
  TalkTrial logs the persona's message when it accepts a bot's offer.

## Agreed-deal loop fix (v0.3.197)
- Claude trial, seed 1, Turn 6: a power holding a deal agreed in talks drafted it and set it aside for ever once it was
  announced or no longer legal (9.1). Policy.agreedDead stops that (announced, set aside this turn, or Deals.check
  refuses it); Deals "clear" marks the partner as offered this turn. Would have hung a real game with a bot proposer.

## Claude table talk (v0.3.196)
- "@France ..." in the chat: the bot answers in public, remembers, a threat is a grudge (TableTalk; docs/claude-diplomacy.md).

## Claude diplomacy, solo (v0.3.195)
- Optional, off by default; the player's own Claude API key (Tools > Claude diplomacy). Private talks with bot powers in
  the Negotiation Segment only (9.1); the engine sets the bot's limits and checks every term; agreed deals are announced
  and confirmed as 9.1 says; bots remember offers, promises and broken deals. Design, trial command and next phases:
  docs/claude-diplomacy.md. Trial waits on a key from Mark (cloud environment variable or his Mac).

## Strategy by power (v0.3.194)
- Mark, 2026-12-14: the guides are per power, so a standalone window (Training > "Strategy by power"), tailored per
  edition. StrategyGuide.java reuses Walkthroughs.TIPS/P1517/P1532/T1532/SEEK/VP; EDITION holds per-power {500th,
  original} notes taken only from docs/editions.md items marked done (checked against both rule books and manifests);
  ANNIV_ONLY (cards 111-116) drops from "cards to want" in the original. Add a note there when editions.md gains one.

## Lessons follow the 20-minute teach (v0.3.193)
- Mark sent Ed Beach's C3i 2006 article "Learning Here I Stand in 20 Minutes or Less" (BGG file, first edition; image-only,
  not in the repo). Lessons.ALL now runs in its order (18 lessons); Lessons.INTRO (powers, map, units, turn) is shown first,
  one per window, then the first unseen kind for the step. New: powers, map, units, cards (respond/combat options and own
  impulse), build (spend on build actions), newworld (Explore/Colonize/Conquer). Every text checked against the 2023 rules.
- Credits: Lessons.CREDIT (foot of "All lessons") and CREDITS.txt name C3i; walkthrough guides credited as BoardGameGeek guides.

## Walkthroughs draw on the player guides (v0.3.192)
- Mark, 2026-12-14 ("I would"): the strategy walkthroughs may use the two guides behind the bot notes (project files
  hereistand/bot-notes/strategy-notes.md: "Comprehensive Strategy Guide", Evan's "1532 Scenario Strategy Tips").
  Walkthroughs.TIPS (any scenario), T1532 (1532/Tournament Turns 4-5), SEEK (cards to want), all in our own words; credit
  line in the window and in module/CREDITS.txt. The guides themselves stay out of the repo.

## Card review, group D (v0.3.191)
- S2: Debate.subs offers no Luther via Here I Stand once NoProtestantDebates (The Wartburg) is set. S3 Halley's Comet:
  "Play as event" opens MoreEvents step "halley" (Response.halley resolves it); played in your own impulse with no card
  yet, it is that impulse's card (Played, CP 0); SkipImpulse cleared at Card Draw. S4 Leipzig: "ban2" keeps a debater
  out of the second round (Debate.banned2 -> property LeipzigBan, read by Debate.second; every Debate.call resets it).
  S5 Landsknechts/Swiss: Response windows "move" (enemy at war) and "rebels" (Military "rebels" step offers it before
  the dice); the card's event runs at once (Military.start), its step holds the window in ResumeRespond and Events.done
  resumes it (Response.resume). S6 Venetian Informant: MoreEvents step "informant"; the chosen hand is shown in a dialog
  only on the viewer's computer (MoreEvents.showHand; the Command carries no card names). S7 Sack of Rome: Combat window
  kind "sack" (place = the stack's space, defender Papacy): Arquebusiers, Field Artillery for both; Mercenaries Bribed
  for the Papacy (bribed mercs go to Rome and don't defend, FAQ); attacker's Landsknechts/Swiss. Military.sack(k, rng, mods).
  Surprise Attack and Tercios are not offered in the sack (no field-battle step order there).

## Card review, group C (v0.3.190)
- E3 Mary I, six-power (21.3 "English Impulses Under Mary I"): Rulers.maryImpulse in Actions.playForCP/playEvent; a
  non-Mandatory English card is shown and a die rolled (only while an English home space in the English zone is
  Protestant); on 1-3 the card is spent, impulse over (Played set, CP 0), Papacy burns books (2 CR attempts) / debates /
  both by CP. Rulers.maryRules: England's Combat (Combat.ok) and Response (Response.answers, playEvent) cards only for CP.
- E9 Foul Weather: Response window "piracy" (Actions piracy case; carryOn spends); FoulWeather blocks Piracy.block and
  Naval.startBlock. Test helper `run` passes piracy windows.
- E10 Foreign Recruits: no Hapsburg build in an electorate before the League; allied minors' regulars/squadrons in any
  controlled space (spend arg "Space~Minor"; Military.buildBlock/build with minor; Genoese/Venetian squadrons only in
  Mediterranean ports, Military.OCEAN). Guide lists "Raise regular troop, Venetian ..." menus.

## Card review, group B (v0.3.189)
- E2 Papal Inquisition (six-player): step "inquisition" first asks the target (England or the Protestant, st[3]), then
  the hand is shown and drawn from. E4 Papal Bull: Military.bullRulers (grounds per 21.5: war with the Papacy, allied to
  the Ottoman, Henry VIII with a Protestant English home space; never Henry's heirs, one French ruler only) and
  bullReformers; property ExcomEver lists everyone ever excommunicated (none again on a later turn; 1532/Tournament start
  with Luther). A ruler gets a -1 Card marker (ForeignWar.minusPoint) and unrest kind "bull <power>". E5 Thomas Cromwell:
  Response window "bull" when Cranmer is the target (Response.answers 115; carryOn excommunicates). E7
  Rulers.swapLeader: the owner chooses capital or the old leader's space (MoreEvents step "newleader"); a captured old
  leader leaves the game and the new one enters in the capital; Two-Player unchanged.

## Card review, group A (v0.3.188)
- Mark accepted every finding of the card review (Claude Doc "Here I Stand: card review (v0.3.187)"). Group A:
  P1 Maurice of Saxony only Hapsburg/Protestant (six-player); P2 Roxelana gives the Ottoman 4 CP and arms property
  Roxelana (Actions.spend: one assault by Suleiman's formation at no CP, siege laid this impulse allowed; cleared by
  Land.newImpulse); E1 Dissolution six-player card (England draws 2, 3 attempts); E6 Defender of the Faith: England draws
  1 after the attempts (flag "defender"); E8 Janissaries: no unrest, no pirate haven, Ottoman foreign war cards added;
  E11 Events.discardable (no Home, no Mandatory) for Spanish Inquisition, Thomas More (skipped if none) and Sack of Rome's
  keep-one; S1 Julia Gonzaga needs Barbary Pirates; S8 Corsair Raid's card loss is random, never a Home card.

## Pirate Haven by any power (v0.3.187)
- Mark: "Only Ottoman plays Pirate Haven - really? I don't see that on the card". Card 89 has no "Playable by"; rule 6.1
  (Playing Cards): any power may play an event that directs another power, and the power named on the card resolves it.
  WarEvents.block no longer refuses; the step was already the Ottoman's.

## Situational events (v0.3.186)
- Mark: "bots make no effort to play events even when seemingly obvious - e.g. unpaid mercs". eventValue 106/107 from
  the board: Bot.bestMercs/bestCamp (Military.unitsAt, foe(): at war 1, neutral 0.25, self/ally/same player -1);
  worth 20 + 12 per merc / 14 per unit lost, from 2 up. Their estep "unit" choices score the same way (before: first
  option). Many Event cards still default to 6 (list in PR 110); next candidates: 87, 91, 70, 76, 108, 73.

## Card choices in event steps (v0.3.185)
- Mark: coach told France to discard Andrea Doria (Genoa) for Patron of the Arts. Every estep/dstep "card" option
  scored 5, so Coach.pick took the first. Bot.cardChoice: worth = max(eventValue to its holder, 20 + 8 CP); own/ally
  hand discard or give = 100 - worth, enemy's = worth, "Play X" = worth, "must play" = the enemy's worst. eventValue 68
  (Andrea Doria) 62 for France/Hapsburg/Papacy unless Genoa is already theirs. Mark's "1 CP card worth 4 CP" not named.

## Power card in the hand, slot peek (v0.3.184)
- Mark: "in my hand window - give me a image of my power card too" and hover on a marker in a slot shows the space beneath.
  PowerCardView (Drawable on each "X hand"; hand board widened 5000 -> 6450, card at 5100,240): the power's card cut
  from the Power Cards picture (3 x 2 grid of 1275 x 825), its markers (pieces inside that rectangle) and RulerCards.drawFor.
  Repaints when the markers or ruler change (1 s check). SlotPeek: Power Cards and Religious Struggle maps, a popup with
  the board picture under the marker (+20%), enlarged. Tests write out/power-card.png and out/slot-peek.png.

## Home keys keep a square marker (v0.3.183)
- Mark: York, regained by England at peace (9.3 step 5), left bare. 2.4 rule 1: every key holds a square marker; the
  Scenario Book's SCM puts a major's own marker on its home keys. Land.ownKey(pw, s); Land.control, takeFortress and
  Military's minor restore place it; Engine.syncKeys puts back any missing (old saves). Power cards were already right.
- module.json description (Module Manager): Mark's words, "Here I Stand - training & proof of concept module".

## Victory standing (v0.3.182)
- Mark, issue 121 (test report): "easier to tell what true win condition is for 3 player mode". VP.standing(): each
  power "X v" or "X v, counts c" (forVictory), Standard target, Domination margin, leader's lead over the best power of
  another player (domination()). Shown at the top of the Victory Record window and in Recap's summary when the
  person's seat holds two powers and VP changed.

## Quiet religion on control change (v0.3.181)
- Mark's final log (game 26121402): "Liege turns Protestant religious influence" after the Hapsburg took an already
  Protestant Liege. Land.control/takeFortress and Military (minor home back) re-place the control marker and flip it
  to keep the influence: now Religion.keepProtestant (no log line). Rest of that log checked: fine.

## Spring lights go out (v0.3.180)
- Mark: spring deployment highlights stayed after the phase. MoveTool.stale(): "deploy" lights belong to the power
  Spring.next() named when armed (armedFor); Guide's refresh (springPreview) disarms them once that changes or the
  phase ends; "winter" lights once Winter ends. Lights are a Swing overlay, not saved, so old saves need nothing.

## Player aids restored (v0.3.179)
- Mark, 2026-12-14: player aids back in the module "in the same format as before" (removed in v0.3.128 with the rule
  books). build.py PLAYER_AIDS: PAC-1/2/3 PDFs from the art repo's rules folder, BrowserPDFFile items in Help. The
  rule books (2023 and 2010 rules and scenario books) stay out, linked from help/rules.html.
- Mark: module name "Here I Stand (Training)": build.py SHOWN_NAME (BasicModule name, About title), HisAbout.NAME;
  HisAbout.GAME stays "Here I Stand" for the GMT/Find a copy text. File name, log folder, prefs tab unchanged.
- Mark: "is all the tiling needed?" Vassal 3.8 TilingHandler.isFresh re-tiles an image when its zip entry time is
  newer than any of its tiles; vmod.pack takes file mtimes, so every build re-tiled everything. build.py
  _stable_image_times sets each image's mtime from src/data/image-times.json (SHA-1 -> first art-build time) before
  pack; art builds rewrite the record, commit it with the PR. (Could move into core vmod.pack for every module.)

## Winter with allied minors; victory caps logged (v0.3.178)
- Mark: Winter at Pressburg offered only Vienna ("room 1"), not Buda. Buda/Pressburg, retaken for Hungary (a Hapsburg
  ally), read as Hungary-controlled, so Winter skipped them. Winter.held(side, space) counts an active minor ally's
  spaces; targets() intersects the targets of each printed power in a mixed stack.
- Mark: "25 VP, game should end" in a 3-player game: Hapsburg 25 / Papacy 16 counts 21, Protestant 25 / England 19
  counts 24 (Scenario Book, Games with 3 to 5 players), so no winner: correct. Engine.victory now logs the caps.

## Ruler cards on the power cards (v0.3.177)
- Mark: "Leo X still in turn 4". Log 26121304: Clement VII happened in Winter of Turn 2 (19.8) and "Ruler Papacy" was
  set, but nothing on the board showed it. RulerCards (Drawable on Power Cards, under the counters) draws the ruler's
  Mandatory Event card (HIS-0NN.svg) over the printed ruler box, at the "<zone>: Ruler" region points added to
  displays.json.
- Same version: Land.modText names the interception/avoid modifiers (Mark read "+1" with Charles V as wrong: +2 -1
  for Ottoman cavalry, 13.2). Counters.add calls tidyPower (all the power's stacks outside the space, all kinds: they
  share counters) when short (Mark: Landsknechts gave 1 of 4; Foreign Recruits stopped at 2 mercenaries). Counters.room =
  max(roomNow, room with freeIfTidied); Guide hides non-build spends, moves and control while BuildOnly; split's fallback uses tidyPower too. Rulings told
  Mark: Foul Weather cost 1 CP, then moving again Trieste to Graz is allowed (FAQ: free to spend the rest).

## Splitting stacks (v0.3.176)
- Mark: Winter "5 of 6 regulars" from Marseille refused by the counter mix. Counters.split picked the going units
  greedily (biggest first), which could take the counter the staying units needed. Now Counters.changes lists every
  way (fewest counters first) and split takes the best joint pair; if none, tidyOthers remakes the type's other stacks
  with the fewest counters (frees 1s), retries once, and undoes that tidy if it still fails. Minors the same way.
  Mark's exact counter state wasn't read from his save.

## Event cards framed, click to play (v0.3.175)
- Mark: highlight cards playable as Event, then ask Event or CP when one is selected. HisMenu.EventGlow (Drawable on
  each "X hand" map; a 1 s Swing timer rechecks Guide.personOptions "event" args while the hand shows) draws a green
  frame; HisMenu.handClick on a plain left click shows the Event | N CP buttons (HisMenu.cardPlays, shared with the
  right-click menu).

## Hungary review fixes (v0.3.174)
- From the review thread "Review Hungary-Bohemia war handling" (memory hereistand-hungary-review), Mark: fix all five.
  1 in v0.3.172 (Land.captured). 2: Minor.hungaryCheck skips ScenarioKey 1532*/Tournament* (Mohacs already happened).
  3: married case looks for the Hapsburg Besieged entry too. 4: Land.battle, passive defender withdrew and the winners
  don't outnumber it: breakSiege (14 step 12, 15.3). 5: Land.control(pw, s, transfer, rule); Land.noRetreatWhy; one
  line for unbesieged Hungarian units (22.5, 22.3).

## Turn marker (v0.3.173)
- Nothing moved the Turn marker after set-up (Mark). VP.turnMarker puts it on "Turn N" (Turn property) after every
  action, beside VP.sync, so old saves correct themselves at the next step.

## Leaders beaten by an inactive minor (v0.3.172)
- Mark's game 26121303: Suleiman's 7 units lost at Buda to Hungary (inactive). Retreat to Mohacs was illegal (14.1:
  the attacker must go back where it came from, and Mohacs was still Hungarian; moving in doesn't take control), so
  the units were rightly eliminated. Suleiman was logged "captured by Hungary" but left in Buda. Designer FAQ:
  independents and inactive minors never capture; the leader goes to the nearest fortified space or capital (as 15.1
  step 11). Land.captured does this for field battles (14 step 10) and destroyed relief forces (15.2); an active
  minor's major ally keeps the leader on its card.

## Displacement (v0.3.171)
- Mark's game 26121303: Papacy regained Ravenna by peace (9.3 step 5) and the Ottoman regular there went to Milan,
  French and allied to the Ottoman. 12.5 sends displaced units to a fortified space controlled by *their* power or its
  capital, counting sea zones as spaces. Minor.displace now needs owner == control and uses Minor.nearestBySea (land
  connections, passes, ports to their seas, sea-to-sea). Ties still take the first found (12.5 says the owner picks).

## Fable review 2026-12-13 (Mark: "Yes fix", all findings)
- Review doc: https://claude.ai/artifact/PkLhfWZw8VMkJAdMhvYpCn (R1-R2 rules, B1-B5 bots, U1-U10 UI, L1-L19 log, T1-T3).
- v0.3.162: R1 relief forces (Land.battle reads the relief ids from the Land move state; Land.reliefLost); T2 lessons.
  Not done in R1: the "withhold the garrison" choice (inside units always join).
- v0.3.164: R2 Winter.targets/destination: nearest friendly fortress computed over all (full ones too); full -> capital
  only; the Protestant keeps the next-nearest rule (19.3 exception 1). Test "Winter R2" in Check.
- v0.3.163: B1 Bot.LAST_MOVE (-30 for reversing; Coach.chose records the person's moves, T1), -20 for leaving an own
  siege; B2 Policy.capitalInDanger (pass 0.1, move home +24, build +10); B3 Policy.canStrike gates the leader clause of
  wantsWar; B4 Bot.score estep papal/ban by debater value; B5 promises only to person powers, one per turn.
- v0.3.165: U1 Prompt.fold (collapsed sections, Prompt.opened); U2 HisMenu card popup Event | N CP buttons; U3
  Guide.confirmEnd; U4 build.py immob + Layer=Control for Fortress/Unrest/Jesuit University/Pirate Haven/Piracy; U5
  Prompt title names the power, Winter.block message; U6/U7 Guide.hint (popup by the pointer, 5 s) for refusals and
  click hints; U8 Deals.propose message; U9 MoveTool room labels, Winter.fullNote short; U10 HandBar tooltip.
  L1 Luck in Engine.victory; L2 Actions CP left; L3 Events no extra line; L5 Segments.done silent; L17 Land.lose(rule),
  "(11)" dropped; L18 Engine Turn 1 line; L19 NewWorld Cabot; L7 Steps "Undone:"; L8 Land.battle jan line; L9
  Land.tercioNote; L11 VP.decide counted line; L14 Actions.stPeters; L15 Diplo.drawMain(pw, n). Still open: L4 (one
  line per run of passes), L12 raw Vassal lines, L13 piracy merge, L15 unit placements, L16 adjectives, U5 dimming the other power's stacks, the "withhold the garrison" choice.
- v0.3.166: 15.2 withhold choice: Combat.start asks (property Garrison; act "garrison" join|keep; GarrisonAsked/
  GarrisonKeep reset in Land.battle(att, at, entered)); Land.garrison(at, att) = inside less the entering formation.
  L4: Engine.nextImpulse says no "X impulse." line.
- v0.3.167: L16 Setup.english (in Setup.say): France/England/Papacy + unit words -> French/English/Papal; "the
  France" -> "France". Piece names unchanged.
- v0.3.170: Guide.sail (status-row button, sailRefresh) for Naval "declare"; Naval.moreToDeclare: declaring the last
  movable unit executes at once (Mark, 2026-12-13).
- v0.3.169: HisMenu.text skips the zone grouping of long lists (Guide.bySpace "X language zone (N)") and names the
  step: "<action> in <space> (<n> CP)".
- v0.3.168: HandBar.refresh hides the hand buttons while ScenarioKey is empty (Mark's screenshot: six "0" tiles).
- R2 reading checked (19.3 step 2 vs exception 1): only the Protestant moves on to the next nearest fortress when the
  nearest is full; others go to the nearest or the capital.

## One copy of each card (v0.3.161)
- Check.oneCopy: every card number has one piece in play (decks, hands, maps), ignoring the decks Two-Player
  Versions and Removed From Game (7 numbers have both versions). Run at the start and after the 2P bot game.

## Two-power seats' hands; fortresses stay (v0.3.160)
- HandBar.open: if Vassal's PlayerHand button is disabled but Engine.myPowers() holds the power (combined seat),
  enable it and open (Vassal set the button before the seat was claimed). Mark's 3-player game, Ottoman and France.
- Trace Italienne (104): the Fortress marker and Fortresses property stay through any control change (Land.control
  removes only control markers). No rule removes it (card text, 9.3, FAQs; 21.6 League skips Fortress spaces).

## Strategy walkthroughs (v0.3.159)
- Walkthroughs.java: window (scenario box, tab per power): start wars/VP (hard-coded from src/data/scenarios.json
  "war"/"vp"; keep in step), VP sources (23.2), a plan per power for 1517 (also Two-Player) and 1532 (also
  Tournament), Policy.TARGETS listed and ringed green. Own words from the rules and the bots' plans; the strategy
  guides in project files (bot-notes) are other authors' work and stay out (asked Mark, 2026-12-13).

## Lessons as you play (v0.3.158)
- Lessons.java: ALL = 12 lessons {id, title, text, rules}, texts checked against the 2023 rules (7, 11, 13, 14, 15,
  16.1, 18, 9, 10, 19, 23). kinds() maps the window's options/phase to lesson ids; next() = "turn" first, then the
  first unseen kind. Seen ids in preference hisLessonsSeen (this computer); on/off hisLessons.
- Prompt shows the lesson box (blue) at the top with "Got it" (marks seen). Training menu: on/off, read all, reset.
- Next: strategy walkthroughs per scenario and power (plan (b)), from project files hereistand/bot-notes/strategy-notes.md.

## Training: play the bots, the coach (v0.3.157)
- Training.java: toolbar "Training" menu (Play the bots: new game; Coach on/off). Lessons and strategy walkthroughs
  join this menu next (Mark's plan, 2026-12-13: (c) bots first, then (a) lessons, (b) walkthroughs).
- Coach.java: pick = highest Bot.score for the person's power over Guide.personOptions (no random); why() = a short
  reason by action. Prompt shows "Coach: ..." at the top, ★ on the button, ChoiceLights.coach rings green.
  Turn review: Prompt.refresh -> Coach.maybeReview when the Turn changes (choices made in the window only).
  Preference hisCoach (this computer; default on). Nothing goes in the log or game.

## Assault blockade and piracy dice (v0.3.156)
- 15.1 blockade: Land.squadrons counts Naval.of(loc, power), so loaned squadrons count for the receiver (9.2) and a
  minor's for its ally; corsairs never. Any defender squadron in an adjacent sea zone blocks; with defender squadrons
  in the port, the attacker needs more in the adjacent sea zones. Mark's Barcelona case (2026-12-13): France had
  loaned Ottoman squadrons in the Gulf of Lyon; they were not counted before.
- 16.4 step 2: a squadron in a port adjacent to the piracy zone rolls 1 die even if the port is besieged; only the
  fortress die excludes unrest/siege (keys never give it). Checked for Mark, no change.

## Original edition (v0.3.126)
Mark, 2026-12-12, sent the 2010 rule book, Scenario Book and reference card (art-gmt here-i-stand/art/rules/,
project files hereistand/rules-2010 with .txt extracts) and the 2010 card manifest rozzwell.com/his2010manifest
(WebFetch works; curl is blocked). "2 player mode is the same cards and rules." Property Edition = "Original" picks
it in Setup.offer; set-ups are scenarios/<key>-Original.txt (build.py original_scenario, scenarios.json "original"
blocks); Cards.ORIGINAL / Cards.type / Cards.cp / Data.Card.type() and entry() give the edition's card values;
Cards.originalEdition() switches rules. docs/editions.md lists every difference and what is done. v0.3.127 added
the 2010 card events and rules (see editions.md); open: Copernicus/Servetus in Victory Determination, Scots Raid
squadrons, Mary I's Response/Combat restriction, debater bonus allocation, minor activation by building.

## About (v0.3.140)
Mark, 2026-12-12: an About like CCN UE's, with "how to get the game". HisAbout.java (passed to VassalFix.install in
Welcome): CCN UE's slim About layout (navy/gold, cover linking to GMT p-1214, version line, GMT notice, Credits /
Find a copy / Licence, Close, VassalFix.vassalBadge). Find a copy: the 500th Anniversary Edition only (GMT p-1214, BGG 242722;
Mark, v0.3.141: "just 'about' the anniversary edition"), shops as CCN UE's Boxes (BoardGamePrices/eBay by country, GeekMarket by BGG id). Test pictures: out/about.png,
out/get-the-game.png. Button and window renamed "Find a copy" (Mark, v0.3.143).

## Dice in the log (v0.3.138)
Mark, 2026-12-12: "Dice rolls need showing with icons in the log. Results: highlight the outcome in bold red".
Setup.say -> Setup.dice: on a line with "[a, b, ...]" or "rolls a+b", the dice become <img src='dieN.png'> (drawn by
build.py die_faces(), 18 px) and the outcome (Setup.OUTCOME: N hits, X wins ..., fails/succeeds, becomes
Protestant/Catholic) is wrapped in bold red. GlobalOptions chatterHTMLSupport='Always' (core default Never). Plain-text
log copies: vmcore.ChatLog saves the chat window's rendered text, so no tags reach them, but a picture is a blank there;
v0.3.139 keeps the numbers beside the faces in small grey "[a, b]" so the copies (and test reports) keep each roll.

## Spring deployment lights (v0.3.137)
Mark, 2026-12-12: "spring deployment could be shown by highlighting like winter and movement". MoveTool.springPreview
(from the Guide tick) arms the person's own deployment once per power a turn: the capital with the larger formation
(two for the Hapsburgs) and the destinations of Spring.choices' "best" entries, action "deploy" with ids "best".

## Dragged naval moves and Response cards (v0.3.136)
Mark, 2026-12-12 ("STILL can't move a fleet ... in Algiers"): HisMover's "navalstart" spent the Naval move and then
declared the drag at once, but when a Response window (Foul Weather) opened first no Naval Move was pending yet, so the
declaration was skipped and the ships stayed. Now the drag is kept in property NavalDrag (from>to>n>power) and
Naval.start declares it when the action starts; Land.newImpulse clears it. Test: a corsair/squadron fleet in Algiers
dragged to the Barbary Coast, with England's Response window passed, is declared and moves (the v0.3.118 test only
checked the route, not the move).

## Joining a siege (v0.3.135)
Mark, 2026-12-12: reinforcements to a siege before the assault. Rule 15.1 (last paragraph of the procedure): units
joining a stack already besieging may take part in the assault. Land.afterEntry used to treat every entry that
outnumbered the garrison as a new siege (NewSieges), so the assault was refused that impulse; now a power already
listed in Sieges for that space just joins it.

## Space centres (v0.3.134)
Mark, 2026-12-12: Trieste's x in src/data/spaces.json was 3337, the circle's centre is 3375. Checked every space by
flood-filling the map picture from its point (a script, not in the repo): only Trieste was off (Oran and Tripoli show
up only because their circles are two-coloured). Counters already in Trieste in a saved game stay where they are.

## Comment button (v0.3.133)
Mark, 2026-12-12: the map buttons end with a comment button, as Waterloo 200 (MapButtons.COMMENT, MapButtons.comment):
a "#comment (name, Turn N, phase, X impulse): text" line in the log, which the test report carries.

## Place all here (v0.3.132)
Mark, 2026-12-12: an event placing several units offers "All N ... in X" first. Events.allHere builds it from each
"1 ... in X" choice of the steps in Events.PLACE_STEPS (janissaries, mercs, auld, ships); Events.placeAll repeats the
one-unit act in that space until none are left, the step ends or one is refused. Bots score it under the single
choices (Bot.score "estep"), so their placements spread as before. Shipbuilding for the Papacy/Protestant (card 210,
DiploEvents "ships", a dstep) is not covered yet.

## Decisions and rulings
- Combat cards (Combat.java): a window opens only when the side's player holds a card that fits, so a pause tells the
  other player such a card is held. This trades a little hidden information for fewer prompts.
  - Landsknechts and Swiss Mercenaries played in a battle put their mercenaries in that battle's space; played as events
    in the player's own impulse (v0.3.62) they are event steps: the placing power clicks a space holding land units it
    controls (its own or an active minor ally's), not under siege or in unrest, one mercenary at a time; the Ottoman's
    Landsknechts eliminates 2 mercenaries anywhere, one at a time; Swiss Mercenaries played by the Ottoman has France
    place 4 French ones (cards 33, 36; FAQ; 17). No Protestant mercenaries before the Schmalkaldic League (21.6; FAQ).
  - Mercenaries Bribed adds mercenaries of the power fighting on the player's side.
- Response cards (Response.java): windows open only for a player holding a card that fits (the same trade as Combat
  cards). Foul Weather and Gout cost 1 CP and stop the announced action (FAQ: the CP left may be spent freely).
  Siege Artillery's "LOC of 4 or fewer land spaces" is read as at most 4 steps over land from a fortified home space
  of the assaulting power. Professional Rowers (34; not in the Two-Player deck, v0.3.63): after both sides' naval
  combat rolls (16.2 step 6), each player holding it is asked in turn (with hidden hands, every player with hidden
  cards) and may give 3 more dice to either side (property Rowers; the fight resumes with the same rolls, as after
  Janissaries); on an interception or avoid battle roll it adds or takes 2 after the dice (property RowersRoll),
  asked only when the total is 7 to 10, where it can change the result. Not in piracy.
- Naval (Naval.java): naval leader ratings are from the counters (Andrea Doria 2, Barbarossa 2 and P1, Dragut 1 and P2).
  Simplifications, each logged:
  - a naval leader moves with his ships only when they would leave him alone;
  - an interception uses the whole stack;
  - against several enemy powers in one place, the active power fights them in impulse order;
  - casualties take squadrons before corsairs.
  A port of another power can be entered only when enemy ships are in it, so an independent port is closed (16.1 read
  literally). Naval transport is made in one step (the route is chosen from the menu, shortest chain of sea zones), as
  16.3 allows no stop at sea. Foul Weather answers naval transport (Response "transport"); piracy and loans have their own notes below.
- Diplomatic events (DiploEvents.java, Minor.java): a step that needs a choice is held in DiploStep and answered from
  the Turn menu; the phase and the next Diplomatic card wait for it. Readings:
  - Plague counts land spaces only (a squadron in port counts as a unit there), not sea zones.
  - Siege of Vienna remembers the units' counters; a counter rebuilt by losses loses the mark.
  - Andrea Doria's "4 CP of Genoese units" are 2 units at 2 CP each (regular or squadron, PAC-1 costs).
  - Venetian Alliance does nothing when Venice is a French ally (the card names no case for it).
  - Minor activation skips step 2 (declarations of war) in the Two-Player game, where only cards make war (Two-Player 7).
  - Deactivation displaces units by the nearest friendly space found by connections (12.5).
  - Machiavelli: on a VP tie the player of the card chooses (card text).
- Main-deck events (Events.java, 11): a step that needs a choice is held in EventStep and answered from the Turn menu
  (`estep`); flips use Religion's Flip kinds (trent, inquisition, anabaptists, frederick). Readings:
  - An event whose text starts "If X is uncommitted" can't be played without X uncommitted (18.3: "only playable if").
    Papal Inquisition is the exception: only its first part needs Caraffa; the hand review and choice always happen.
  - Affair of the Placards makes 4 attempts as the card says (the rule book's list in 18.3 says 3).
  - In the Two-Player game Papal Inquisition targets the Protestant hand (England is not a power).
  - Frederick the Wise takes Wartburg back at once (it can only help), unless the Protestant played it this turn (6.2).
  - Fuggers' "-1 Card" is a property (Fuggers) counted at the next deal, not a marker on the power card.
  - Event VP (Copernicus, Servetus) are kept in EventVP <power> and counted as bonus VP.
  - Mandatory Events (Rulers.java): Occurred lists those that have happened; Winter resolves the ones due (19.8).
    Henry II takes Francis I's space when Francis is on the map (the French player may choose Paris: not offered yet).
    Master of Italy VP for a power that does not score in this game are only logged. After the League, an electorate's
    regulars on the Electorate display come on only under Protestant religious influence and political control, not
    under siege (Religion.electorates after every step; v0.3.68). Land.control by the Protestant of its own home
    space places a Protestant control marker (Religion.protestantMarker; before v0.3.68 it read as Hapsburg). Mary I's English succession reading: "the turn after" the previous ruler came in.
  - Military.java (Home cards and army events). Readings: Leipzig Debate's ban applies to one round the Papacy picks (first or second, FAQ; v0.3.191); Here I
    Stand's "playing or holding" lets the Protestant play the card taken in the same impulse (OnlyCard) or hold it;
    its debate substitution is done (v0.3.41, Debate.waiting). City State Rebels losses go mercenaries first (as 14 step 9
    here); hits on 5 or 6. Ransom's choice of space goes to the player controlling the leader's power, else the card's
    player. A Fortress marker from Trace Italienne is placed, but sieges don't read it yet.
  - Every main-deck event in the Two-Player deck now runs from the card. Gaps, logged: Sack of Rome's battle offers
    no Combat cards; Venetian Informant's secret review is by asking the other player; Spring Preparations' deployment
    allowances and "before any power deploys" (property Deployed) wait for spring deployment to be enforced; Here I
    Stand's debate substitution is done (v0.3.41).
- Bots (v0.3.14, Bot.java; plan v0.5): the Guide's Bots menu sets the global property Bots (powers) and BotHost (the
  computer that runs them). Every PACE ms that computer's bot looks at Guide.options() as its power (Engine.botSide makes
  mySide and mayAct answer for the bot, so every rules check applies to it), scores each choice (Bot.score) plus a
  little randomness, and makes the best one the rules accept. Bots press "next" when every player is a bot, or in the
  Luther, Card Draw, Diplomacy, Diet of Worms and Action phases when no person has a choice; Spring Deployment, Winter
  and Victory wait for a person in a mixed game. The Guide now shows each side only its own choices (mayAct on every
  section). Policy is basic: cards for CP (Mandatory Events as events), the Protestant publishes and translates
  (German first) and debates, the Papacy burns books, builds St Peter's, founds universities and debates; attempts
  by best odds; Combat and Response cards kept; no war plan yet. The test plays a whole Two-Player game bot against
  bot (out/bot-game.txt holds its log; the seeded game ends Papacy 19, Protestant 18 VP) and checks a person-against-bot
  game waits for the person. v0.3.15: Bot.eventValue rates each 2P-deck event for each side against a CP play
  (strong events for the side beat their CP; events helping the other side are worth nothing); Combat cards are played
  in the bot's battles; moves score by the odds (attack only with 2 more units) or to take an enemy's space, and
  Control unfortified space scores high on an enemy's space. -Dbot.seed=N plays another seeded game (14 seeds checked
  on 2026-12-09: all finish, wins on both sides, mostly Domination on Turns 4-8). Next for the bots: holding cards,
  Response cards, minor powers and invasions with a plan, short reasoning lines in the log.
- Fixes found by the bot games: Zwingli Dons Armor and the Zwingli reformer named Zurich, not the map's Zürich (crash); a space is a Reformation or Counter Reformation target once per impulse, not once per
  action (18.3, 18.4; Targeted now clears only at the impulse's end and each phase); attempts or flips with no space
  left are lost instead of stopping the game (Religion.noTargets, after every action); builds (17) are made by the
  engine in a chosen space: friendly home space (any controlled one not under siege with Foreign Recruits), not in
  unrest, no enemy units, a port for ships; no Protestant builds before the Schmalkaldic League (21.6) and no
  Protestant ships in the Two-Player game (Two-Player 14). v0.3.66: any major power raises its active minor ally's regulars in the minor's home spaces and builds its squadrons in its home ports (22.3; Military.minorBuild/builder).
- Spring Deployment (v0.3.16, Spring.java; 10): act("deploy", capital, to, ids) or act("deploy", "none"), in impulse
  order (Deployed lists who has deployed or declined; cleared at Card Draw). Checks: the power's capital (either
  Hapsburg one), a formation within its command rating, a path through friendly-controlled spaces not in unrest and
  holding only friendly units, no pass, at most one sea zone port to port with no other major power's ships in ports
  on it and at most 5 units by sea; Spring Preparations (SpringPrep) lifts the (*) items. The Protestant never deploys;
  in the Two-Player game only the Papacy, into the German or Italian zones. Drags in this phase are deployments. Not
  done: loaned squadrons (6-player). The bots decline to deploy for now.
- Drags (v0.3.13, HisMover.java, the Europe map's piece mover): while the rules are enforced in the Action Phase, a
  drag of land units or leaders from one space to another space is Engine.act("move", from, to, ids), the same
  checks, cost and log as the Guide's Move; a refusal puts the pieces back and says why. A drag of units from two
  spaces at once, or of naval units, is refused (naval moves go through the Guide, 16.1). Free: drags from the palette,
  within a space, to or from boxes and displays, outside the Action Phase (Spring Deployment and Winter are still by
  hand) and in free play. build.py swaps the map's PieceMover line for it (vmod.map_furniture is a core file).
- Six-power Diplomacy Phase (v0.3.19, Segments.java; 9): the segments in order, each power in Impulse Order
  (DSeg, DTurn): Negotiation, Peace (only powers at war; none on the last turn), Ransom (only powers with a captive
  leader), Excommunication (only excommunicated rulers), War, then paying. Turn 1: England's negotiations only (8.1).
  Done: Ransom (9.4: captor draws 1 random non-Home card; leader to his capital, else a friendly home key), removing
  excommunication (9.5), declarations of war with the map's cost boxes and every 9.6 restriction, the France/Papacy
  interventions for Scotland/Venice with the Phony War marker, and payment with cards (no Mandatory Event).
  Readings: the France-Scotland and Papacy-Venice boxes are the intervention costs, so those powers do not declare
  war on their natural allies; the Anne Boleyn discount reads the AnneBoleyn property, which nothing sets yet (21.3
  marriages to come). v0.3.20: suing for peace (Sue.java, 9.3 steps 1 to 8: "captured" read as the other power now holding one of
  its home spaces or army leaders; a regained leader goes to the capital, else the first friendly home key) and deals
  (Deals.java, 9.1): the power whose turn it is drafts items with a later power, announces, and the partner confirms
  on its own turn (Turn 1: England with the Hapsburgs or France, confirmed at once); unanswered deals lapse at the
  segment's end. Items: white peace, alliance, a captive returned, yielding a space (Ceded noted for 9.3), 1-2 random
  cards, up to 4 mercenaries from one space (received in the capital, the Hapsburgs' first controlled one, or the
  Protestant's first controlled electorate), rescinding excommunication. v0.3.24: loaned squadrons (Loans.java, 9.2): deal item loan:N:PORT:GIVER, only with an "ally" item in the same
  deal, never to the Protestant, one direction a turn (Gifts "loan:a>b"; both directions in one deal refused), a
  path of sea zones to a port the receiver controls (Data.SEA_ADJ only, so no port spaces); the squadrons go to the
  receiver's nearest such port by sea zones with its Loaned marker (catalog "<power> Loaned", renamed from "...
  loaned squadron" so it doesn't count as a squadron), and Naval.owner gives the receiver (property Loans). Winter
  removes the markers and clears Loans (19.1). A naval leader in the port may go with them (v0.3.33).
- Piracy (v0.3.25, Piracy.java, 16.4): the Ottoman's "Initiate piracy in sea zone" action (spend arg "zone>target");
  once a zone a turn, four a turn (PiracyZones, Piracy markers off in Winter); the target's dice (2 per own squadron in
  the zone, 1 per squadron of the target or an Ottoman enemy in an adjacent port or zone, 1 per fortress of the target,
  an Ottoman enemy or the Knights next to the zone, not in unrest or under siege; reading: an independent fortress,
  Rhodes, is the Knights'); the corsairs left roll 1 or 2 dice plus Barbarossa/Dragut's piracy rating; each hit is
  awarded by the target (property Piracy; Guide menu; only target acts meanwhile) among the possible awards given least
  so far, by itself when only one is allowed. PiracyVP counts in the Ottoman bonus VP and moves the Piracy VP marker.
- VP for every power (v0.3.26, VP.special, 23.2): Ottoman Piracy VP; Hapsburg electorates it controls (not in
  unrest) once the Schmalkaldic League is played; England the heir (5 Edward, 2 Elizabeth) and 1 per 2 English home
  spaces Protestant (six-power only); France ChateauxVP (0 until Patron of the Arts is enforced). Bonus: -1 per Phony
  War marker (Phony.java, property PhonyWars): off after a field battle or assault between the declarer and the minor
  or the intervener; peace with the intervener first makes it permanent.
- Inactive minor powers and independent units (v0.3.27, Land.passive, 22.1, 22.6): no impulse; entered, 4 units or
  fewer in a fortified space withdraw at once (siege if outnumbered), else they fight; beaten, they don't retreat:
  up to 4 withdraw into the fortifications, the rest are eliminated (unfortified: all). Independent units are at war
  with every power (Land.atWar) so any power may enter and attack them; player text calls them "the independent force".
  Activation step 2 (Minor.activate, six-power): powers at war with the minor (and not with the major) may declare
  war on the major at no cost (property MinorWar; Guide menu; other actions wait), else their units in the minor's
  home spaces are displaced. An intervention puts the intervener at war first, so the declarer isn't asked. Defeat of
  Hungary-Bohemia (Minor.hungaryCheck after each field battle or assault, 22.5): Hapsburg war, Hungary a Hapsburg ally
  for good, Hungarian home spaces with Ottoman units to the Ottoman, besieged Hungarian units eliminated, War Winner
  2 VP marker in the Ottoman Bonus VP box (HungaryDefeated).
- Home cards (v0.3.28, six-power): Janissaries as an event (card 1: 4 regulars, one at a time, in controlled Ottoman
  home spaces, not Algiers; foreign war cards not yet), Holy Roman Emperor (card 2: Charles V, with the Duke of Alva if
  in his space, to a controlled Hapsburg home space not in unrest and free of enemy units, then 5 CP; Gout may
  stop the move), Patron of the Arts (card 4, Chateaux.java, 21.4: the Chateau Table read from the French power
  card, the modifiers, draws then a chosen discard that is never a Home card or Mandatory Event, ChateauxVP to 6;
  1532 starts at 2). Janissaries as a Combat card (v0.3.30, card 1): after both sides' rolls in a field battle or naval
  combat with the Ottoman on a side and card 1 in its hand, the battle waits (Janissaries property, act "janissaries"
  play|pass) and goes on with the same rolls plus 5 (field) or 4 (naval) Ottoman dice. With Surprise Attack (v0.3.34)
  both sides roll first (the second side's dice counted from the survivors), the window opens before any loss, then
  the first roller's hits come off and the Janissaries' hits count at step 9 (14 step 7 comes after step 6). The
  immediate naval battles after a declaration of war (9.6) offer it too (Naval.janContext "dow"). Gout
  (v0.3.30, card 32) answers Charles V's Holy Roman Emperor move (Response kind "hre"): he stays, no CP lost, the
  5 CP remain, and he may not move or assault this impulse.
- The New World (v0.3.29, NewWorld.java, 20): Explore 2 CP, Colonize 2/3 CP, Conquer 4 CP for England, France and the
  Hapsburgs, each once a turn (an action under way is an NWUnderway entry; its marker or colony goes to the Crossing
  Atlantic box); colony limits 2/2/3; no action without an explorer, conquistador or conquest marker left. The New
  World Phase draws the explorers and conquistadors at random and resolves explorations best rating first (ties
  England, France, Hapsburg), then conquests (Hapsburg, England, France), then lands the colonies. Tables: Exploration,
  Circumnavigation and Conquests Tables from PAC-1 (picture, the text layer lacks them); New World Riches Table and VP
  from the map; ratings from the counters. A roll of 10+ with more than one option open waits for the power (Turn
  menu, act "newworld"); one option is taken at once. Readings: a roll whose table entry and every entry below are
  taken claims nothing and the counter returns to the pool (20.2 and 20.3 say only "next available below"); Colonial
  Governor/Native Uprising follow card 111's text (a No Effect becomes Card/Elim) and touch conquests too (FAQ).
  Riches roll after the shuffle and before the deal (PAC-2), the Hapsburg cards through the Raiders (French, English,
  Protestant). New World VP count from NWClaims (VP.bonus), depleted and eliminated conquests included. The markers'
  events (Galleons 48, Raiders 49, Mercator 50, Plantations 53, Potosi 54, Smallpox 101, Cabot 99, cards 77/98,
  Colonial Governor 111) set the NW* properties the code already reads; the events themselves are v0.7.
  Set-ups from the Scenario Book (scenarios.json new_world). The bot that plays a power also resolves its New World
  choice; New World is now one of the phases a bot may move on.
- Discord status (v0.3.31, HisDiscord.java; core f9f76ca, vbase.discord): name Here I Stand, asset hereistand
  (art-gmt here-i-stand/art/discord/hereistand.png, the map's title cartouche at 1024x1024; Mark uploads it to the Vassal Discord app),
  details with the scenario, turn "Turn N (years)" from the Scenario Book, refreshed on Turn/Phase/Scenario/Bots changes.
- Key boxes (v0.3.37, Engine.covered/keys/syncKeys; 4 rules 1-2, 12.4): the cards and VP per key come from the
  map, the keys each power controls (Algiers only after Barbary Pirates), less one per key of its in unrest; after
  every action syncKeys puts the right number of square markers and Unrest markers on the power cards' boxes (from
  the right). Before, taking a key never uncovered a box. Set-up (build.py): 1532 and Tournament take card 10 out of
  the deck (Clement VII rules), and the Mandatory Events out of the deck at the start are in Occurred, so no Winter
  due date fires them again.
- 3 to 5 players (v0.3.73; Scenario Book, Games with 3 to 5 players / Controlling 2 Powers): combined sides in
  module.json and Engine.COMBINED (build.py COMBINED_SIDES gives the hands' side lists); Engine.powersOf/myPowers,
  mayAct by powers; Engine.samePlayer reads the roster (tests: combinedOverride). Restrictions in Segments.dowBlock,
  Deals.check (cards, mercs, yield bar a home space) and Piracy.block. Prompt.current picks the power with a step;
  HisRoster drops a combined side when one of its powers is held (and in Two-Player). Bots play single powers only.
- Naval losses (v0.3.72, Naval.casualties with the side's power): loaned and minor allies' squadrons go first, logged as
  the owner's choice; no pause for a person (squadrons are otherwise alike). A person-chosen naval loss step is not done.
- Hand slots (v0.3.71, Cards.freeSlot/hiddenSlot; Mark, 2026-12-10): 12 slots a row, x = 250 + 408 i, action cards at
  y 350, Diplomatic cards at y 960; the hand board is 5000 x 1300 (build.py). Hidden cards (HisHands) are drawn in the
  free slots after the shown ones. Move lights (MoveTool.Lights): magenta 1 CP, yellow 2 CP, cyan origin, black edge.
- Long menus (v0.3.70, Guide.bySpace/fill): a list of more than 16 spaces is split into language-zone submenus
  (Spaces outside the language zones for the rest), sorted by name; used for build/buy, Jesuit universities and the
  deal "gives a space" lists. Deal kinds are labelled by giver (Segments.menu).
- 1532 religion (v0.3.69; Scenario Book 2023, 1532 set-up): the book gives "Protestant Spaces: 19" but no list. Reading:
  the 21 Protestant home spaces less the five the Hapsburg list gives an HCM (Regensburg, Salzburg, Muenster, Cologne,
  Trier) = 16, plus Breslau, Basel and Zurich (hcm, Protestant side) = 19; the community module's 1532 save agrees
  (it also converts Geneva, the book's 20th space for Calvin). Set-up places a flipped Protestant control marker on
  the 16 (scenarios.json protestant_home_pcm) and sets Schmalkaldic=true (league_formed; card 13 is out of the game).
  v0.3.70: war_winners (Ottoman 2, Hapsburg 1 War Winner 1 VP markers). Check.startVP tests 1517 and 1532 against
  the book's Initial VP Count.
- v0.7 events, batch 1 (v0.3.37, MoreEvents.java): Barbary Pirates (9; Algiers in play, corsairs and piracy only
  after it, Algiers out of play before; only corsairs in Algiers and the havens, PirateHavens), Dragut (18),
  Diplomatic Overture (74; the card given is not named, FAQ), Gabelle Revolt (80), Janissaries Rebel (82),
  Julia Gonzaga (84, Julia property, Piracy), Communeros (94), Sale of Moluccas (96, the power holding the
  Circumnavigation claim), Shipbuilding (100; minor ally squadrons, FAQ; Ottoman 2 corsairs per squadron),
  Imperial Coronation (113; reading: the Hapsburgs draw 1, and the player too when not the Hapsburgs) and La Forêt (114)
  (Rulers.triggered via MoreEvents.triggered). Unrest needs no leaders either (12.4 "or leaders"; Events.occupied).
  Algiers is closed to naval moves too (v0.3.41).
- v0.7 events, batch 2 (v0.3.38): MinorEvents.java: Andrea Doria (68; both halves, FAQ: anyone may strike back),
  Auld Alliance (69), Diplomatic Marriage (73; top half only, not in the Diplomacy Phase, FAQ), Venetian Alliance (108),
  Rough Wooing (116; Edward born and Mary I not yet occurred). WarEvents.java: Akinji Raiders (66), Cloth Prices
  Fluctuate (72), John Zapolya (83), Knights of St. John (86; FAQ: unoccupied port; Independent control + Fortress),
  Mercenaries Demand Pay (87; Home card allowed, no Mandatory Event, FAQ), Pirate Haven (89; PirateHavens), Threat to
  Power (103; LeadersOut, back at the Card Draw Phase via ForeignWar.home). Data.Space.fortified() now counts Fortress
  markers (Fortresses property; Trace Italienne records it too). Diplomatic Marriage when suing for peace (Sue.java
  "marriage") and Auld Alliance / Venetian Alliance as an intervention's payment (Segments.pay) are done.
- v0.3.65 (card text on hover): build.py writes each card's manifest text as field 8 of the K lines in
  data/powers.txt (Data.Card.text); Guide.cardTip(args) is the tooltip of any menu item or "Your choice" button that
  names a card.
- v0.3.64 (blocked events): Guide's "play a card as an event" menu greys a card whose Events.block (or the Spring
  Deployment rule for 102/109, 6.1) refuses it now, the reason as its tooltip; Guide.collect skips disabled items, so
  the "Your choice" window, the card menus and the bots never offer it; the card's right-click menu shows "Play as an
  event (not now)" greyed (HisMenu.eventWhyNot).
- v0.3.50 (Mark's UI feedback, 2026-12-09, part 1): HisMenu replaces MenuDisplayer on every map: the guide's options
  that name the piece (a card's name; a unit's id or its space) come first in its right-click menu. Card zoom:
  CounterDetailViewer on the hands; the main map's viewer no longer filters cards out. Next: force pools of the
  real counters (one counter, regular/mercenary or cavalry sides, 5.2), palette without units, palette tidy.
- v0.3.49 (Mark, 2026-12-09: not clear how a game with 5 bots starts): Setup.askBots after the scenario dialog;
  Bot.menu adds "I play the X; bots play the rest" and "No bots".
- v0.3.48 (against the leader): Policy.leader (3 VP or more ahead) feeds wantsWar (5 VP or more behind it), ally -3,
  peace -3 unless losing. Seven seeds before it: the Hapsburgs won 5 (often by Turn 4). Multi-seed runs:
  TEST_PROPS="-Dbot.six=true -Dbot.ms=120000 -Dbot.seed=N" ./build.sh.
- v0.3.47 (offers floated before the round; Mark, 2026-12-09: an offer made before the Diplomacy round and then not
  made or accepted in it is a non-binding promise too): Policy.floats, Bot.floatOffers (from Segments.start), the
  Floated property; Deals.kept strikes off a kept one, Deals.broken (a declined deal the decliner said it would take)
  and Segments.unkept (offers not made by the end of Negotiation) add grudges.
- v0.3.46 (bot targets): Policy.TARGETS per power (from the strategy notes), openTargets (held by a power at war with
  it), towardTarget adds to Bot.move and Policy.deployScore (12 into a target, 5 for a step nearer).
- v0.3.45 (bot spite and promises): Policy.grudge (Grudges property, victim>offender, added on every declaration of
  war on a major and every intervention, again when the declarer had promised peace that turn; plus home spaces held,
  plus 3 while the Papacy keeps the ruler excommunicated). A grudge stops alliances, card/mercenary/loan gifts and
  easy peace with that power, and brings war on it at 6, or at 3 against the worst one once the bot is 8 VP behind
  the leader. Policy.promises: at the end of its negotiations a bot says, not binding (9.1), "no quarrel" to the power
  it means to attack (two times in three) and reassures its natural ally (Promises property, cleared each Diplomacy
  Phase). Policy.deployScore: spring deployment to cut the land steps to the nearest enemy at war (toFront), not when
  the capital is within 2 of one. Data.the/The: no article before England and France in player text.
  Not yet: bots weighing what others promise them.
- v0.3.44 (six-power bots, first policy): Policy.java (natural enemies/allies, losing, deal values, six-power event
  values); Bot.score uses it for dow/sue/peace/draft/propose/confirm. A six-bot game by hand:
  `TEST_PROPS="-Dbot.six=true -Dbot.ms=100000" ./build.sh` (log out/bot-game6.txt; not in the normal run, for time).
  Fixed Deals.answer (the answered deal never left the list), one announced deal per partner, Land.respond refused
  while a Combat window is open. Next: deception and spite (Mark's bot rules), deployment, targets per power.
- v0.3.43 (hidden hands in play): HisHands.java with Cards.java; see docs/hidden-hands.md "Status" for what each
  service call does and what is not hidden yet (Two-Player). Test stand-in test/FakeHands.java.
- v0.3.42 (sealed Diet of Worms): core 336de86 (base v0.8.0). Worms.HOST is the vbase.sealed host (Welcome
  starts it). Between computers a commit seals the card (property Worms <power> = "sealed"); after the third, each
  computer opens its own seals (afterSeal), and the computer that sealed the Protestant's choice resolves through
  Engine.act("wormsresolve"). Solo, hot seat and bots: unchanged (the third commit resolves). Test: Check runs the
  Diet sealed (Sealed.alsoWanted). Land.interceptors: in Two-Player only powers someone controls intercept
  (Two-Player 3; found by a stalled bot game).
- v0.3.41 (enforcement gaps): Engine.victory uses VP.decide for six powers too; VP.militaryVictory after every act
  in the Action Phase (Engine.covered == 0, six-power only). Debate.rounds is resumable: before a round the Protestant
  may substitute Luther (card 7 in hand, German zone) or Bullinger (round 2), DebateWait / act "debatesub"; Luther's
  "returns off-map if excommunicated" is not modelled. Pole +1 die at Trent. Algiers closed to naval moves and
  transport before card 9 (Naval.moveBlock, Land.transportBlock). Foreign wars go through Combat kind "foreign"
  (cards 24, 25, 29, 33, 36 for the attacker; Janissaries window), ForeignWar.fight(pw, name, rng, mods); Military.where
  / spacesAndWars let Unsanitary Camp and Unpaid Mercenaries target a foreign war card (manifest FAQ). Sue "marriage"
  (card 73 second half: regain all, no payment; the war winner VP stays). Segments.pay: Auld Alliance / Venetian
  Alliance paying for an intervention starts their reinforcement step.
- Hidden hands (v0.7.x): plan in docs/hidden-hands.md. v0.3.40: Cards.java moves every card (hands, piles, deck);
  Engine.hand delegates to it. The service API it needs (/pass, /show, /deck, /draw) is being added by the
  multiplayer thread (2026-12-09).
- v0.7 events, batch 3 (v0.3.39): WorldEvents.java (chained from WarEvents' defaults): Galleons (48), Huguenot
  Raiders (49; England, France or the Protestant with a home port under Protestant influence), Mercator's Map (50),
  Plantations (53), Potosi (54; colony "Potosi", counter "Potosi Silver Mines" via NewWorld.counter), Fountain of
  Youth (77) and Search for Cibola (98) (NWCancelled power:kind:turn blocks that kind until next turn; the Underway
  marker goes to the Turn Track; FAQ Cabot handling), Sebastian Cabot (99; NWCabot, an extra voyage that doesn't use up
  the power's exploration; card removed only when Cabot dies), Smallpox (101; manifest FAQ: always a new voyage, never
  the Hapsburgs on Turn 1), Colonial Governor (111), Roxelana (42; Ottoman: a free assault by Suleiman's formation even
  on a siege begun this impulse; others: 4 CP and 2 of them may send Suleiman to Istanbul, captured too, if Istanbul
  is Ottoman; since v0.3.188 the Ottoman gets the 4 CP too, card review P2), Spanish Inquisition (58; flip kind "spanish", the Hapsburgs pick the
  discard, then draw, then a Papal debate), Lady Jane Grey (59; EnglishRulerTurn), Thomas More (112; NoEnglishDebates,
  Debate.extraEach; removal per its card), Scots Raid (97; Raid "France|cp after": Actions.active() is France, spends
  and moves only in the six raid spaces, no transport or naval moves (FAQ), assaults need no siege from the start of the
  impulse (Land.assaultBlock anyTime); ends by "raid done" or when the CP are spent (WorldEvents.raidCheck after every
  act); reading of the disputed FAQ item: the 6 CP come whether or not Stirling was already French).
- Turn-based play (v0.3.36; core 9661a96, vbase.room): Welcome starts TurnBased (service module HereIStand, label
  the scenario, sides the powers in play, turn the turn number, not with bots). awaiting() (Welcome) is the first
  power from the impulse power on with a choice on the turn guide (Bot.options), else the impulse power or the first
  power; null when the game is over. HisDiscord returns TurnBased.status() for turnBased().
- Fair Play dice (v0.3.32; core 0c1ecb0, vbase.fair): Welcome starts FairPlay (service module HereIStand, label the
  scenario). Every die goes through Religion.roll(rng, n, what) / Religion.die: with the live RNG (Engine.LiveRng,
  i.e. not seeded) it is Engine.fairDice, a FairPlay roll described "Here I Stand, turn T: what"; LiveRng.nextInt(n)
  (picks at random) is a FairPlay roll of one n-sided die. Engine.act sends the rolls' commands ahead of the step and
  logs their notes in one "Dice:" line. Seeded tests and the test Dice class roll as before. Card shuffles and draws
  stay with Vassal (hidden hands later, from the multiplayer thread).
- Foreign War cards (v0.3.35, ForeignWar.java, 21.7): Revolt in Egypt (92), Revolt in Ireland (93), War in Persia (110).
  The card goes on the Europe map at a fixed spot near the power (pseudo Data.Space in ForeignWar.SPOTS, not in
  Data.SPACES: east of the Aegean, east of the Black Sea, west of Plymouth), the independent units under it,
  a -1 Card marker on the power card (Ottoman: at 760,300, nearest the Ottoman key boxes), ForeignWars lists the cards.
  Steps: "irish" (France/Hapsburg player may remove 1 land unit, Irish 4), "fwunits" (the war's power moves its own
  units one at a time from spaces not under siege), "fwleader" (one army leader per 21.7, though the card text says
  "any leaders desired"; the rule book wins). Fight: "Assault or foreign war" with the card's title (Turn menu
  "Fight foreign war: ..."); units + best battle rating against the foreign units, no defender's die, no retreat;
  reading: both wiped out with equal dice keeps none (no defender, 14 step 9). Won: survivors to the capital (or
  another friendly home key), -1 Card off, War Winner 1 VP in the Bonus VP box, card to the discards. Builds
  (Military.buildBlock): while short, new land units go only on the card (Winter regular excepted, FAQ).
  Combat cards, Janissaries, Unsanitary Camp and Unpaid Mercenaries apply to foreign wars (v0.3.41).
- Machiavelli: The Prince (v0.3.33, card 40, Military.java "prince" step): war on a major power with no DOW cost
  (Segments.dowBlock checks), then 2 CP; Naval.atWar for immediate naval battles. Loans (9.2): a deal item
  loan:N:PORT:GIVER:leader also lends the giver's naval leader in that port (Loans.leader: Naval.owner is the giver);
  his id goes in Loans with the squadrons, so Naval.owner gives the receiver; Winter clears Loans.
- Fixed (v0.3.30): Engine.who() and BotHost used GameModule.getUserId(), which is the player's Vassal password: the
  log line for Bots or Free/Enforced with no side showed it, and BotHost put it in the game file. Now who() is the
  Vassal real name and BotHost a random id kept in Java preferences (Bot.HOST). Never use getUserId.
- Fixed (v0.3.29): Patron of the Arts put its discard on the Diplomatic discard pile instead of the main one.
- Fixed (v0.3.25): a bot letting an announced assault or naval move go on had the action refused (the impulse power's
  check saw the responder), which left the window closed and the mover re-announcing until the bots stopped. Response
  carryOn now acts for the announcer (Engine.actingFor) and keeps the window if the action is refused. The bots don't play
  six-power games yet.
- Henry VIII's marriages (v0.3.21, Henry.java, 21.3): the Marital Status marker starts on Catherine of Aragon
  (1517) or Ask for Divorce (1532, Tournament) on the Power Cards; Six Wives of Henry VIII as an event (Turn 2 on)
  and the Papal divorce deal (9.1: marker on Ask for Divorce, no Papacy-Hapsburg alliance that turn) move it one
  space right. A new wife rolls on the Pregnancy Chart (Jane Seymour +1; a result already rolled moves up to the
  next unused one); results 1 to 6 as printed on the map. Benefits: Anne Boleyn (Hapsburg 2 CP off a DOW on England;
  cards 62-64 and Cranmer, Coverdale, Latimer the turn after), Anne of Cleves (England and an allied Protestant each
  draw), Kathryn Howard (England draws). "Beheaded" advances the marker again at England's first pass that turn.
  Heir VP: Edward 5, Elizabeth 2. The six-power succession reads the chart. v0.3.22: the home card's other option
  (Guide "England: Six Wives of Henry VIII, declare war then 5 CP", act "sixwives"): war on France, the Hapsburgs or
  Scotland in England's impulse, the 9.6 restrictions "at all times" only, then 5 CP; against Scotland France may
  intervene without a card (no 2 CP, no Diplomacy payment) and every other action waits for its answer. v0.3.23 (Naval.atWar,
  NavalDow): a war made in the Action Phase (Six Wives; France's intervention then) brings an immediate naval
  battle in each sea zone where both powers have naval units; reading: the declarer (the intervener's enemy) attacks,
  as 9.6 does not say; equal hits, the attacker retreats and then the defender (9.6). Combat cards as in 16.2.
  Hook Naval.atWar into the other Action Phase wars (Machiavelli, minor activation 22.2, Hungary 22.5) as they come.
- Undo and Redo (v0.3.18, Steps.java; core-rules "Undo and Redo", vbase.undo.VassalSteps): every Engine.act step
  made from the Guide, a bot or a drag on the Europe map, and every free drag there, is recorded with whose step it
  was (the bot's power, the player's side; "person" for a solitaire player against bots; none in solo or hot-seat)
  and whether it revealed: it drew a random number (Engine.rng flags Engine.rolled), played a card (cp, event, diplo,
  worms, combat, respond, halley, theses) or moved a piece into or out of a hand. The Undo/Redo pair sits at the left
  of the toolbar's Turn button; keys Ctrl/Cmd+Z, Page Up, Ctrl+Y or Cmd+Shift+Z, Page Down; Vassal's own Undo is
  claimed. Not undoable: drags on the other maps (hands, displays, power cards), since Vassal's undo is blocked.
- Response windows (v0.3.18): while an announced action waits for a Response card, only "respond" (and next, mode,
  bots) may act; the bot game stalled on Turn 6 when the Protestant re-announced a move each step.
- Counter limits (v0.3.17, Counters.java; rule 5 "The pieces provided are an absolute limit", 5.2, 17): from Mark's
  inventory of his 500th Anniversary (2nd printing) copy, Google Sheet "Components Inventory for Here I Stand".
  Land counters of 1, 2, 4 and 6: Ottoman 11/7/4/1, Hapsburg 12/7/4/1, England 9/5/2/1, France 10/5/3/1, Papacy
  7/4/2/0, Protestant 8/5/2/0. Squadrons: Ottoman 9, Hapsburg 6, England 5, France 5, Papacy 2 (Genoa 1, Scotland 1,
  Venice 4). Readings: regulars share counters with mercenaries/cavalry (one per denomination, two sides), so all
  kinds draw on one pool; Ottoman corsairs are the backs of squadrons; the sheet marks the Hapsburg 2s "6?" and 7
  are counted; minor powers' land units are not limited. Placing makes change (5.2): new counters first, else the
  space's stack is re-made from free denominations; what can't be placed is logged. Builds are refused when the mix
  is used up. Not done: making change in combat losses beyond Land's own.
- VP (VP.java): totals only for the Papacy and the Protestant (the Two-Player scorers). Base VP still counts the
  power card's boxes, and Land.control clones control markers rather than taking them off the power card, so base VP
  from captured keys needs that fixed when key captures matter (6-player work).
- Two-Player invasions (cards 202-216): the controller places the force in any space the invading power controls
  (a port when it brings squadrons, as naval units sit only in ports or seas). The leader is moved from wherever he is,
  or taken from the counter tray after Winter removed him (Two-Player 19), within the counter limits.
- Two-Player peace (Two-Player 9): offered from the Turn menu at the start of the Diplomacy Phase, before the
  Diplomatic cards. A Papal unit removed when suing is 1 strength point of a land counter or 1 squadron, of the
  Papacy's choosing. The Excommunicated marker goes on the Papal card's excommunication strip, not over the exact name.
- Two-Player Knights of St. John (208): "draw a card from the Main Deck" read as drawn only for its CP, then
  discarded (no FAQ; the card text gives no hand to keep it in).
- Land war (Land.java): a step waiting on another player is held in the global property Land and answered from the
  Turn menu. Casualties: the cheapest first (mercenaries, then cavalry, then regulars) for bots and when there is no
  real choice; a person chooses otherwise (v0.3.59-60, 14 step 9). LOC (12.1) is traced over land and over sea zones holding a friendly naval unit. Relief force losses that
  tie (15.2: back inside) are simplified, so units inside stay inside. Naval units, Response and Combat cards are in (Naval, Response, Combat.java).
- Debater values, zones and bonuses: as printed on the counters (src/data/debaters.json; PAC-3 has no table). A debater
  is in the game when on the Religious Struggle card; committed = flipped. Debate bonuses (Eck, Gardiner, Aleander, Campeggio)
  apply by themselves; the others are committed from the Turn menu (Bonus.java). Bullinger, Pole, Leipzig Debate and Here I
  Stand substitutions are done (v0.3.41).
- Impulses (11): enforced mode refuses ending an impulse with no card played or passed. Every action and every card
  event is carried out by the engine (the early "effects by hand" stage is over; see the version notes). Translate
  scripture goes to the New Testament until it is complete, then to the Full Bible (18: no Bible before the NT).
  Debater bonuses are not applied yet (v0.3 debaters).
- Diet of Worms (18.1): the winner flips the difference in hits (designer-reviewed FAQ 18.1). Flips may go next to a
  space across a pass too. A committed card waits in its owner's hand (hands are private) and the chat names no card
  until all three are in; the card's name is held in a global property, which a determined player could inspect.
  If no German space is left to flip, the remaining flips are lost.
- 2026-12-08: Mark asked for a fully rules-enforced module with bots for all six powers, to the standards of this project and the relevant CCUE ones. Repo created from core c226b4b.

- Counter mix (v0.3.51): minor and independent land counters are two-sided (inventory "Land Unit (1/2)", "(2/4)");
  Counters.MINOR holds {front, back, count}. Independents: 4 plain 1s + 10 1/2 (500th 2nd printing adds 5). Leaders
  are unique named counters already. The palette still hands out unlimited units: force pools are the next step.
- Edition (Mark, 2026-12-09): new-game box offers 500th Anniversary; the original edition is greyed out until Mark
  supplies its rule book. Property Edition = 500th. Inventory differences to apply then: Copernicus 2 VP before the
  Anniversary edition, unrest markers 23 vs 19, HCM counts (sheet column F).

- Force Pool (v0.3.52): src/pool.py lays out the Force Pool map (image, data/pool.txt); Pool.java keeps each row at
  the counters not in play (sync() after every Engine.act, set-up and free drag; Counters skips the pool map). Pool
  counters turn over by right-click (HisMenu). Enforced: a pool drag onto a space in the Action Phase = spend
  build action. Unit PieceSlots live in a hidden "Unit counters" PieceWindow (Religion.clone needs them). Leaders are
  not in the pool yet. Delivered v0.3.52 as a file in the thread (Mark on ShinyMac; no GitHub sign-in there yet).

- Click-to-move (v0.3.53, MoveTool.java): HisMenu adds "Move from X..." for a unit/leader when the active power may
  move from that space; checklist dialog, then Land.moveBlock lights destinations (Map.pushMouseListener + a
  Drawable); the click runs act move. HisMover (enforced): drops off the spaces refused; unit drags to another space
  outside the Action/Spring Deployment phases refused; control markers can't be dragged off their space, and their
  menu lists the guide's steps naming their space.

## Module
- Data (src/data, made by tools/import_community.py from the community module and checked by eye against the map
  picture): spaces.json (134 spaces: home power, type, language zone), board.json (map zones and boxes),
  displays.json (power cards, key boxes, Religious Struggle card), cards.json (142 cards, titles/CP/entry from the
  rozzwell manifest), card-manifest.txt, scenarios.json (the Scenario Book set-ups).
- Maps: Europe (zones: sea zones, tracks, displays, then a whole-map "Europe" zone whose regions are the 134
  spaces, so a location is always a space or box name); Power Cards; Religious Struggle; Cards (8 DrawPiles); a hand
  per major power (side-restricted).
- Map as data: src/data/connections.json (204 connections, 16 passes, ports, sea-zone adjacency). Connections read
  from the map picture by tools/read_connections.py (198 found), cross-checked with the open-source Saito Here I Stand
  data, and the 22 more it lists checked by eye. Ports: 75 anchor badges on the map, counted per space, all agree.
  Readings: Stirling has no anchor on the 500th map, so it is not a port (Saito says Irish Sea); Ragusa stands on tan
  so it is in no language zone (2.5; Saito says Italian); Palma is Spanish (Balearics are not tan, unlike Corsica and
  Sardinia). build.py fails if the data disagrees with itself. Both files go into the vmod at data/.
- Sea zones are named points of the whole-map grid (layout.SEA_POINTS), not the community module's outlines, which
  missed much of each sea; boxes with no places in them (Crossing Atlantic, Pregnancy Chart) are one place each.
- Corrections to the community module's data: Cagliari added; Black Sea and Baltic Sea zones added; Scotland and
  Milan homes fixed; the Turn Track zone extended to cover its number row.
- Pieces: src/catalog.py (241). Every piece: Ctrl+F flip (two-sided pieces), Ctrl+D remove, both logged.
  Cards are masked for their holder.
- Set-up: build.py writes scenarios/<key>.txt (P/C/V/L lines); java Setup.run(key) plays them as one logged Command;
  Welcome offers the choice when a new game starts with an empty map.
- Two-Player set-up readings (Scenario Book, Two-Player Variant "Setup"): the Hungarian regular in Prague stays (Prague
  is Hapsburg-controlled, Hungary a Hapsburg ally); Buda and Belgrade get 1 Ottoman regular and an Ottoman SCM; the
  other Hungarian home spaces get Ottoman HCMs. 
- Turn engine (java Engine, Data, Guide): state in global properties Turn, LastTurn, Phase (Start, Luther, Card Draw,
  Diplomacy, Diet of Worms, Spring Deployment, Action, Winter, New World, Victory, Over), Impulse, Passes,
  Ruler <power>, Mode (Enforced/Free), Scenario, ScenarioKey. Engine.act("next"|"pass"|"done"|"mode", ...) is the one
  entry point (players through the Turn menu, tests by reflection, bots later). Data comes from data/map.txt and
  data/powers.txt in the vmod (written by build.py from src/data; powers.json holds the power cards' boxes and the
  rulers' admin and card bonus).
- Card deal (6.2): base = the last uncovered key box (square control and Unrest markers on the power card cover
  boxes); Protestant 5 with 4+ electorates under Protestant control, else 4; + ruler bonus; - each -1 Card marker on
  that power card; +1 on Turn 4 for England and France in 1532, for all six in the Tournament scenario.
  Checked: 1517 deals Ottoman 3, Hapsburg 5, England 3, France 4, Papacy 3, Protestant 4.
- Religion (java Religion): a space is Protestant if its control marker shows the Protestant side (name ends
  "(Protestant)") or is a Protestant control marker; else Catholic. Pending attempts in the global property Attempts
  (kind|zones|count|flags, flags: theses, plus1); Targeted lists this impulse's targets. Dice per 18.3/18.4 (passes and
  unrest excluded, one stack counts once, Ottoman and Henry VIII's English units unaligned). Check reproduces the
  rule book's Reformation Attempt Example exactly. A space with no marker gets its home's marker (Germany: Hapsburg,
  minors and independents: Independent) on flipping. Electorates bring their regulars on first conversion (21.6).
- Political control of a space for the engine: the control marker within 45 px of the space, else its home power.
- Undo/redo (Steps.java, v0.3.18), special and bonus VP (v0.3.26) and the phases' own steps (Diplomacy, Spring
  Deployment, Winter, New World) are all done; the earlier "not done yet" note here is obsolete.
- Toolbar: Roll dice, Pieces, Charts, Power cards, Religious Struggle, Cards, the six hands, Notes.

## Reports
- Report service id: `HereIStand`, registered (test reports arrive on vassal-module-issues, e.g. issue 108).

## Tests
- `Check`: Luther's 95 Theses and the rule book's Reformation example (18.3); impulses and CP (11, 11.1), translation, treatise, St Peter's,
  burn books; the Diet of Worms (refusals, secret
  commitments, reveal, dice, discards, the winner's flips; seeded); the turn engine through Turn 1 of 1517 (deal counts, hands, pass refused with a Home card, Free play,
  six passes, base VP, Turn 2); empty table at start, all 142 cards in decks, the 1517 set-up (leaders, Electorate Display, Turn 1,
  deck 68 / later 41 / home cards in hands), move/flip/remove logs, every space and sea zone named where printed.

## Winter (v0.3.54)
- Winter.java does 19.3 to 19.5; Engine's Winter case runs 19.1 to 19.8 in order. Readings: 19.3 paths may cross
  any sea zones; "nearest" is by land/sea steps with control ignored, then the attrition test needs every space
  after the first friendly and free of unrest; only the nearest fortified spaces (ties alike) are tried before a
  capital. Next-space lists are cached (map data only): without the cache the bot game ran past its 45 s.
- 9.3 step 4: the loser removes 2 units of its choice, so a French regular taken from Geneva on peace was legal.
- Issue 108's late bot diplomacy messages: Bot.best logged the promise after the "done" act, so it fell in the next
  turn; fixed in v0.3.55 (the promise is made first). A field battle with no defending units left is won by the attacker.
- Test-report logs no longer go into this repo (it is public; core 39e2f5d): they go to the private
  RiverWanderer-Vassal/vassal-test-reports once it is live (issue 108's logs included).

## v0.3.55 notes
- Prompt.java: the "Your choice" window opens when the rules wait on this computer's player (EventStep, Land, Window,
  Respond, Attempts, Sue, Intervene, own Diplomacy turn, own Spring Deployment). Buttons are Guide.options(), so the
  one legality test serves it. "Later" hides it until the step changes. Test: out/prompt.png.
- Arrivals.java (8.2): debater entry turns are from the counter backs (T:n); Cranmer, Coverdale and Latimer (T:4?)
  wait for the reformer Cranmer. Arrived keeps who has entered so burnt/disgraced debaters never return. Two-Player:
  Henry is taken as married to Anne Boleyn on Turn 4 (Two-Player 21.3), so Cranmer and cards 62-64 enter on Turn 5.
- HisRoster overrides getSides (Vassal's side prompt starts from it) to leave out powers a bot plays.
- Religion.at reads top-level pieces only (a stack shares its position) and Engine.control uses it: the bot game is
  about 5x faster (CI had run past the 45 s budget).
- Unruled: Schmalkaldic League leaders when no Protestant regulars stack exists (21.6 is silent): since v0.3.57 each enters
  in the Protestant-controlled space nearest his named space (Wittenberg, Kassel), the rule's own measure, so nothing waits
  on a hand placement; with none, he stays out of play.

## Undo of a card play (v0.3.79)
- Mark, 2026-12-10: "undo needs to be able to take back a card play unless hidden information (e.g. another player's
  decision) has been revealed". Steps.record: "cp", "event" and "diplo" are no longer reveals; a card moving out of
  the impulse power's own hand is not one either (Steps.handMove(c, own)); a hidden-hand "play" check is not one
  (HisHands.reveals). Still reveals: dice, a card into any hand or out of another power's, worms/combat/respond/halley/
  theses, and any other hidden-hand step; another power's or a bot's step stops Undo (vbase.undo's own-steps rule).
- A refused undo by key shows "- Undo: it stops at ..." in this player's chat only (Steps.HOST wraps STEPS).
- Not yet tried against the live Fair Play service: undoing a hidden card's play puts its slot back from the game
  state (HH power), the card having been seen by the others.

## Bots: measuring strength (v0.3.80)
- Seeded all-bot games: `TEST_PROPS="-Dbot.six=true -Dbot.ms=240000 -Dbot.seed=N" ./build.sh` plays one game per
  Vassal version (out/bot-game6.txt holds the last). Run them in a copy of the repo so the main clone can still build.
  Compare mean VP per power and counts (assaults, Response cards, deals, Six Wives events) on the same seeds.
- v0.3.80 follows the strategy notes (Policy: buildPlace, assaultScore, respondScore, zoneRate, GUARD; Bot: KEEP and
  keepBack, Six Wives, Papal Bull, New World weights). Seeds 1-6, mean VP, v0.3.76 (11 games) then the v0.3.80 draft
  (4 games): Ottoman 17/19, Hapsburg 21/22, England 13/22, France 19/20, Papacy 19/13, Protestant 10/16. The Papacy
  fell, so v0.3.80 burns books more readily and keeps Papal Bull for CP after Turn 1; re-measure it.
- Seeds 1-6, mean VP: v0.3.80 (5 games) Papacy 12.6, Protestant 15.0; v0.3.81 (Policy.jesuitPlace, Papacy keeps no
  cards back; 5 games) Ottoman 14, Hapsburg 22, England 21, France 19, Papacy 14, Protestant 15. Next for the Papacy:
  debaters (strongest first), Florence by way of Modena; the Ottoman is now lowest.
- v0.3.82: the Ottoman's corsairs sail for piracy (Policy.corsairsToSail, navalAdd, pirateSea; Bot scores "Naval
  move" and "naval add/go"). Seeds 1-3 (3 games): Ottoman 14 -> 18, about 5 piracy actions a game.
- v0.3.84: debates with the odds (Policy.debateEdge: mean attacker dice v mean defender dice in the chosen pool, /3
  = expected hits a round) and Policy.bonusCost (6 per value point over 2). Florence by way of Modena was already in
  Policy.TARGETS (independent spaces need no declaration).
  Seeds 2-4, first game each, v0.3.82 then v0.3.84: Papacy 13/13/10 -> 20/22/14, Protestant 18/17/18 -> 12/6/12.
  The Protestant is now lowest: next, its debates and treatises against the stronger Papacy.
- v0.3.85: the Protestant's debate base 50 -> 40 (it had swapped treatises and translations for ~10 debates a game).
  Seeds 2-4: Ottoman 18, Hapsburg 20, England 21, France 22, Papacy 12, Protestant 20. The Papacy is lowest again:
  its v0.3.84 gain came mostly from the Protestant's weak play. Next for the Papacy: St Peter's, Papal Bull targets,
  burning books with Paul III (strategy notes).
- v0.3.86: St Peter's score 55 -> 58 + 3 x CP on the track (1 once its 5 VP are in). Seeds 2-4: Ottoman 14, Hapsburg
  19, England 17, France 20, Papacy 17, Protestant 15; St Peter's 18-25 CP a game.

- v0.3.87: Spring Preparations (102) was left from the Two-Player game (Papacy only, regular to Rome) and was never
  offered in Spring Deployment. Now Actions.springBlock (card text: not the Protestant, own capital controlled; before
  the power deploys) is the one test, Spring.choices offers it, and the regular goes to each controlled capital.

- v0.3.88 (Mark, 2026-12-10: "leaders don't return to capital! No opportunity to adjust the units"): Winter land
  return is power by power (props WinterDone, WinterLeft). Winter.begin/advance/next/choices/targets/block/act;
  MoveTool, HisMover drags and Prompt handle phase "Winter"; act "winter" from|to|ids or "done". Bots and powers with
  nothing away go by Winter.land. "next" in Winter finishes the rest by the rules (no dead end). 19.4-19.8 run in
  Winter.rest() once all are home. Rule reading: leaders return only with units or when their space is vacated
  (19.3 step 3); units in a friendly fortress may optionally go to a capital (step 1). 19.5 replacements were already
  done (logged "1 X regular joins in <capital>").

## Undo audit and stack break-down (v0.3.89)
- Mark, 2026-12-10: "heartily sick of the undo button not working". Audit (seeded game, France played by a person,
  `-Dbot.human=France`, botGame6 writes out/undo.txt): 278 own steps, 230 undoable right after; every refusal was
  "The last step was your opponent's", from bots answering 0.6 s (Bot.PACE) after the person's step: passes,
  "does not intercept", end of impulse. vbase.undo rules: undo walks back over your own unrevealed steps only.
- Fix (Steps.record): a bot's decline (Steps.DECLINES: intercept none, respond/janissaries/rowers/artillery pass)
  that revealed nothing is recorded as the person's step and tagged (TAGS); Steps.undo() takes the tagged steps back
  first, then the person's step. A real answer stays the bot's side and stops Undo with the reason. The person's own
  Foul Weather auto-pass is no longer a reveal. Empty commands aren't recorded by VassalSteps, so no tag then.
- Mark, same day: "break the units down ... offered to move 5 units". Counters.split(type, space, n, moving) remakes
  a stack so n units are on their own counters; Land.formationArg gives the menus either ids or a spec
  "@from|leaders|type:n,..." which Engine.act resolves (Land.resolve) before the rules run and undoes on refusal.
  MoveTool has a spinner per unit type. Transport by sea: min(5, command limit) (11.5).
- Piracy (16.4), checked for Mark: one attempt per sea zone, at most 4 a turn; any number of corsairs, even one; no
  naval leader needed; the corsairs must be in the sea zone (not in port). Piracy.block matches.

## Control markers (v0.3.90)
- Mark, 2026-12-10: key and control markers shouldn't need dragging. The rules already place and flip them (Land.control
  and the events); taking an unfortified space is a 1 CP action (12.2), so it can't be automatic on entry. Instead:
  MoveTool offers it by the space right after a move (HisMenu.spaceMenu/controlStep), a left click on a control marker
  or empty space opens the space's steps, and a control marker dropped on a space that step allows runs it (HisMover).

## Player counts, hand buttons (v0.3.125)
- Setup.seats(n): the Scenario Book's seats for 2-6 players; global property Players records it. Engine.held treats a
  seat of that count as one player (so Controlling 2 Powers binds bot seats too); HisRoster offers only those seats.
- VP.forVictory: Scenario Book Victory Point Calculation (higher of one player's powers capped at lower + 5), used
  by VP.decide.
- HandIcon: key (drawn from a 2x picture), cards, column house+Home count / "A:" admin; "may pass" / "has passed".

## Map buttons, rings, Hungary check (v0.3.124)
- MapButtons.java: painted buttons (zoom in/out, fit, Save image) on every map with a Zoomer, as Waterloo 200's Buttons;
  toolbar zoom/ImageSaver buttons hidden; its MouseListener goes first on the view and consumes presses on a button.
  Installed by Guide (not in tests). Also adds Recap.Rings to Europe.
- Recap: "Control changed elsewhere" line; RINGS per power = spaces whose control changed since its last own step,
  drawn as orange dashed rings during that step.
- Minor.hungaryCheck also at the end of Land.afterLosses (every field battle end) and after an assault with chosen
  losses (Mark's game 26121202: Hungary down to 1 regular after Buda, defeat came only at a later assault).
- Spring.nearestEnemyFirst sorts destinations by land steps from spaces an enemy at war controls or occupies;
  Guide.bySpaceInOrder keeps that order.

## Status row, More menu, New game window (v0.3.123)
- Guide.row(): undo/redo, Turn and the status label in a JPanel at the NORTH of the player window's control panel
  (toolbar if none). Turn button has a fixed width (client property his.fixedWidth, read by HandBar.size).
- HandBar: key pictures (HandBar.key: <power>_key.svg, Protestant_hand.svg) via Op.load/Op.scale; "More" button
  gathers ChartWindow, the palette PieceWindow, Notes, Dice, Victory record, the vbase.room button and the roster's
  Retire, keeps them hidden (hideMore each refresh) and clicks them from a popup. The ChartWindow ("Reference Card")
  frame packs to the card's width when shown (fit).
- Setup.offer: one New game window (scenario, edition, Me/Bot/Another player per power). sideFor maps your powers to a
  side (one, combined pair, Solitaire, or observer). HisRoster.isFinished skips Vassal's side step on an empty table;
  HisRoster.claim takes the side through Vassal's own launch() (promptForSide returns the preset). Cancel = Vassal's prompt.
- Spring.choices offers ids "best" (Spring.BEST): deploy() checks reach first, then Land.formationMade breaks counters
  down. HisMenu.controlNote: marker picture (rendered to a temp PNG, cached per face) + space, home, controller.

## Icons, reference card, Victory record, luck (v0.3.122)
- Toolbar icons drawn by src/art.py (glyphs in layout.ICONS); windows with an icon have no text; HandBar.TIPS sets the
  map buttons' tooltips. HEIGHT 36 so two lines of text fit (the Turn button's "finish the phase" is two lines).
- Reference card: PAC-1 (2017) pages rendered at 150 dpi into art-gmt (reference-p1/p2.jpg, art-gmt PR 11); Charts
  has a tab per page at zoom 1.0. The old 2006 referencechart.jpg and vp-chart tab are no longer used as charts.
- VictoryRecord.java: vp-chart.jpg at 1.6x with VPHistory (VP.record each Victory phase) drawn in; luck ranking below.
- Luck.java: property Luck (power:kind:actual:expected x1000). Hits: Land field/assault, Naval, Piracy, Debate, Worms
  (each die 1/3). Religion: attemptChance (exact, ties rule, 6 wins at once). Reported (only when changed) at each
  impulse's end (Engine done) and at the game's end; LuckReported holds the last one logged.

## Hand buttons, toolbar, palette (v0.3.121)
- Mark, 2026-12-12: HandBar.java draws one button per power (faction colour, cards in hand, Home cards "H", pass mark:
  green tick = may pass (11: Engine.passBlock for own powers; public facts only for others), ring = passed in this run
  of passes). Vassal's PlayerHand launch buttons are hidden (they grey out for hands you can't open).
  HandBar.standardise gives every toolbar button one height (HEIGHT) and FlowLayout gaps (GAP).
- Palette (build.py): each tab a ListWidget of kinds (KIND_LABEL); minors and independents under "Minors".
- His other module (~/Vassal Modules/Here_I_Stand_500th_1.1X on ShinyMac) shows hand counts in an Inventory
  ("Cards in Hand": Event and Home counts per hand).

## Review of Mark's finished game, 2026-12-11 (v0.3.120)
- Engine.flip turns the "Side" Embellishment directly (ChangeTracker): the Ctrl+F key fired the piece's report trait,
  which shows "Ottoman flips X" locally before quiet() can strip it.
- Steps.undo/redo log "<side> undoes/redoes: <step>" (Mark's log showed one naval move twice: the first was undone).
- Turn menu offers "End the impulse" only after a card is played (Mark was refused 3 times at the end).
- Winter naval line: one (19.3), "returns" for one piece.

## Stale siege and marker hover (v0.3.119)
- Mark, 2026-12-11: Treachery! offered "Buda (besieged by Ottoman)" with Buda Ottoman. Minor 22.5 cleared Besieged but
  not Sieges; now clearSiege too, and Military.treacheryTargets skips sieges whose besieger controls the space.
- No hover note on markers (v0.3.116 looked only at the top piece; markers lie under units). HisMenu.noteAt scans the
  markers' own bounds, on Europe and Power Cards. Not confirmed on a Mac screen yet.

## Naval drags (v0.3.118)
- Mark, 2026-12-11: "a ship built this impulse can still be part of a Naval Move". Nothing in 16.1/17.2 stops it and the
  Turn menu offered it; his drag from Algiers to the Barbary Coast was refused ("Drop units on a space"). HisMover.navalDrag:
  in the Action Phase a drag of ships to the nearest adjacent port/sea zone (Naval.nearest) declares "naval add", or
  "navalstart" = spend Naval move then add. Land units in the dragged stack stay. Test: corsairs Ionian -> Aegean.

## "Finish this phase" (v0.3.117)
- Mark, 2026-12-11: make "Finish this phase" prominent only when nothing more is pending. Guide.addFinish: Engine.nextBlock()
  (the refusal checks of next(), side-effect free) non-empty -> greyed item with the reason; the person's own steps in the
  menu or Guide.waitingOn() non-empty -> plain item at the bottom naming what is open; else bold green at the top, and the
  Turn button turns green (Guide.hot, worked out with waitingOn's cache). Guide.menu(false) builds the options without it
  (the status timer collects options off the event thread, so no shared flag). Test: Check.finishState.

## Mark's game reports, 2026-12-11 (v0.3.108 to v0.3.116)
- Recap names minor-power interventions and deactivations (v0.3.108).
- Winter.fullNote: a nearer full fortress that holds own units says "send some to a capital first" (19.3; v0.3.109).
- Land.owner uses Minor.ally directly; Land.allied no longer widens through minors (v0.3.107 gave France's Scottish
  units to France's allies; v0.3.110).
- HisMenu.spaceMenu offers the space's own units and leaders (Winter at Rhodes; v0.3.111).
- MoveTool.destinations lights naval transport ports for ticked units; a click runs "transport" (v0.3.112).
- No Janissaries window once the field battle is decided; Bot avoid/withdraw/fight by Bot.defenderOdds (v0.3.113).
- Force Pool map uses HisMover.poolDrop: no drags in while enforced, free play only pool units, drags undoable (v0.3.114).
- Guide transport check counts the units carried (a single 6-counter was never offered; v0.3.115).
- Control markers: Immobilized (never move, never stack), Layer=Control under a LayeredPieceCollection on Europe and
  Power Cards, hover note HisMenu.controlNote; old saves need Tools > Refresh Counters (v0.3.116).
- The 2P bot-game timing test ("reaches Turn 9 in 45 s") can fail on a slow run; it passed on rerun.

## Active minor powers (v0.3.107)
- Engine.control: a major power's control marker beats an Independent one in the same space, whatever the stacking
  order (activation places the ally's marker beside the religion-only independent marker).
- Land.atWar and Land.allied read an active minor as its major ally (22.2 step 5: the minor's At War markers are removed
  and its diplomacy is the ally's; 22.3). Mark's report 2026-12-11: Ottoman DOW on Venice, Papacy intervened, Ottoman
  could not enter Venice. Test in Check after the intervention.

## Rules review and impulse summary (v0.3.98)
- Mark, 2026-12-11 asked for a review of rule compliance and UI (done by a reviewer agent). Fixed in v0.3.98: Winter
  distances (each land space and sea zone 1, 12.5/19.3; issue 112 Trieste to Vienna), forts with partial room lit and
  an over-full send refused with the room left, sieges lifted at the end of Winter (Land.checkSiege, 15.3), an
  Independent marker on a minor home (Religion.flip) read as the minor's control (Engine.control; Mark's Venice report,
  22.1), peace/deal transfers of spaces in unrest change control (Land.control(pw, s, true), 9.3/9.1), VP ignore spaces
  in unrest (12.4).
- v0.3.99: 14.1 withdrawal (Land state "retreat|who|space|entered|ids|W", act retreat inside <n>; after a withdrawal
  the rest keep "|S"; checkSiege after the retreat) and ships in a port taken by assault go to the Turn Track
  (Land.shipsInPort, 15.1 step 10).
- v0.3.100: Land.formationMade (breaks counters down for the largest formation; intercept, assault, field battle);
  Land.portShipsLeave (12.2: the sea zone is chosen for the owner, preferring one next to its own port).
- Still open from the review: 13.1 mixed stacks; 13.3 avoid with a lone leader or part of a stack; 13.4
  continue after withdrawal; leaders captured with no retreat (14.1/15.3); 19.3 exception 3 (Hapsburg through
  electorates before the League); interception out of a besieging stack doesn't re-test the siege; independent
  regulars count as enemy-adjacent for 12.2(b) though 22.6 says they only defend. UI: phase ends need "Finish",
  moving takes several clicks, naval moves are menu-only, reaction prompts lack strengths/odds, steps offered that
  will be refused, no Winter preview.
- Recap.java (Mark, 2026-12-11): start-of-impulse summary. Prompt.refresh calls Recap.track with this computer's
  people; a snapshot is taken when each of their impulses ends (first look after loading: no summary); at the next
  impulse start (no card played yet) the "Your choice" window shows "Since your last impulse": control, unrest,
  sieges, land/naval/leaders, cards in/out of hand, war/peace/alliances, VP, Protestant spaces. Local only, not logged.

## Open items
- Seen once (v0.3.29 build, unseeded): the Two-Player bot game stalled in the Action Phase of Turn 4 with the
  Protestant to play (281 actions). Seeds 2-6 and 101-103 finish; not reproduced yet.
- Mark's choice of milestone order (two-player first recommended); then v0.2 (connections, ports, passes).
- Report service id HereIStand registered (fairplay-service PR 39, vassal-module-issues PR 107); live once Mark deploys the service.

- v0.3.57 (UI pass from walk-throughs): Check.botGame6 with -Dbot.tour=true writes out/tour.txt, one entry per kind of
  step the person meets (phase, step properties, option groups) with its choices; read it for wording and gaps.
  Engine.personView / Engine.mine(): the "Your choice" window (Guide.personOptions), map menus, click-to-move and drags
  never act for a bot's power (the Turn menu still can, to step in). Prompt drills into nested option groups one level
  at a time (Back), and offers "let every move go on" for this impulse / this turn on Foul Weather / Gout windows
  (kept on this computer only; it answers "respond pass" for the player). Spring deployment uses MoveTool's checklist
  (Spring.targets / Spring.block, the same tests as deploy). Setup.say turns "1 dice"/"1 hits" into "1 die"/"1 hit".
- v0.3.58: Guide.waitingOn() (turn bar): the powers with a step now (Bot.options per power, Halley's Comet and debater
  bonuses ignored), worked out only when the state key changes. Land.lose order: mercenary, cavalry, regular (rules
  example at 14). v0.3.59: field battles pause for a person's choice of losses (Land state losses|who|space|left|A/D|defender losses|kinds|rest~;
  act loss <kind>|cheapest; Land.afterLosses runs the rest of the battle). v0.3.60: assaults too (stages SA/SD, rest = space~attacker~controller~hits; Land.assaultTail). Naval battles need no
  choice: 16.2 step 8 fixes the order (squadrons per 2 hits, then corsairs; loaned and allied squadrons go first, logged).
  Foreign wars: only the power's own units, cheapest first.


## Shipbuilding, both in one port (v0.3.142)
Diplomacy card 210 (DiploEvents step "ships") now offers "Both squadrons in X" (act buildall) before the one-at-a-time
builds, as Events.allHere does for the main-deck placements (Mark, 2026-12-12). Test in Check.java after Corsair Raid.


## Core b8e0ae8, Fair Play sign-in (v0.3.144)
vassal-base v0.14.0: DiceService.newGame sends the player's secret; the service (fairplay-service 0.6.15) refuses
unsigned players (Refused.signIn, 401) and banned accounts (Refused.banned, 403). HisHands.start catches both: sign-in
offers DiceService.signInWindow once a session and retries at the next Card Draw Phase (Engine.cardDraw calls start each
time); banned says so in the log. Both fall back to hands on every computer. Not covered by a headless test (needs the service).


## Cover and lean About (v0.3.145)
Mark's 500th box cover (his.jpg, 645x885, 2026-12-13) is art-gmt here-i-stand/art/HIS_cover_500th.jpg (art-gmt PR 17),
layout.ABOUT_IMAGE (Vassal's start screen, native size) and HisAbout's cover (360 points, 1x+2x area-averaged copies via
BaseMultiResolutionImage). The About follows Mark's About pattern (2026-12-13, from the C&C UE modules): cover, name, version; "A Vassal module
for Ed Beach's Here I Stand."; GMT's notice as three short lines with the policy linked (HisAbout.POLICY); buttons Credits,
Find a copy, Licence, Privacy (module/PRIVACY.txt: reports, test-report files, server records only; no dice or turn-based
sections, those services are leaving this module), Close, Vassal badge. LICENSE.txt/README keep the full notice.
Find a copy's heading is one line.


## Red and blue log dice (v0.3.146)
build.py die_faces draws images/dieR1-6 and dieB1-6 (22 px, white pips at 30/50/70%; Mark, 2026-12-13: the game's dice are
red and blue with white pips). Setup.dice colours the dice lists of a line in turn, red then blue (attacker, defender);
a "rolls a+b" sum is red.

## Choice lights and Surprise Attack log (v0.3.147)
ChoiceLights.java (Mark, 2026-12-13): while the choice window is open, Land.pending's from (red) and to (yellow), naval
interception targets (yellow); hovering an option lights the spaces in its args (cyan). Prompt.show calls context(),
hide/Later clear. MoveTool.ring is shared. Surprise Attack (29): the engine rolled once (checked); the field battle line
now says the first roller "rolled first (Surprise Attack, above)" with its hits instead of re-listing its dice, first
roller first.

## Naval click (v0.3.148)
Mark: "click method for designating a naval move does not work on Istanbul". A click on a ship did nothing (HisMenu only
handled land units and leaders; a ship-topped stack, as Istanbul's, gave no menu). HisMenu.navalMenu: left or right click on
a naval unit or leader lists ofLoc(Naval.where(p)): the naval steps naming its port/sea, or "Naval move from X (1 CP)" first.
Check.java puts a ship in every port and sea zone and checks Naval.where finds it there (no geometry clash; none found).
## Spring deployment default (v0.3.149)
Mark, 2026-12-13: make starting from the capital obvious; default to leave 1 unit back. Rule 10 sets no such limit (the
whole formation may go), so it is only the default: Spring.defaultUnits/defaultMade (BEST), the choices' label says how many
stay, MoveTool.choose's spinners start there, Prompt's hint names the capital. Bots deploy the same default.

## Server services off (v0.3.150)
Mark, 2026-12-13: "I'm removing the cloudflare services from this module for now - the focus is training." Welcome.SERVICES
= false skips PendingBadge, FairPlay, HisHands.install and TurnBased.start (code kept; HisHands.wanted also checks it).
Kept: reports (vmcore), Discord status (local Discord app only), sealed Diet of Worms (local). Privacy page lists reports only.

## Log fixes from Mark's game 26121301 (v0.3.152)
Naval.names counts and uses adjectives; Winter's naval return line drops "France's"; NewWorld doesn't repeat the power for
Cabot (French); Diplomatic Overture's gift line gives the receiver's hand size. Cabot's play and loss (3+1 = 4, lost at sea,
card 99 removed) were correct.
## Own powers' deal note (v0.3.154)
Mark's game 26121301 (Ottoman and France, one seat): "what happened to the cards the Ottomans were supposed to give France". The
Scenario Book (Controlling 2 Powers) bars card draws, mercenaries and spaces between one player's powers (Diplomatic Overture's
card excepted), so Deals.items left them out silently. Deals.choices now adds a note item ("ownpowers"; refuses with the reason).
## Interception odds, Loaned markers (v0.3.155)
Mark: "if I intercept successfully then I am the defender, no?" Yes (14 step 3). The battle already did so; the prompt's odds had
the sides swapped (Land.interceptOdds now). Mark: loaned ships left their markers behind: Naval.put moves one of the receiver's
Loaned markers with a loaned squadron (Loans.marker); Naval losses remove it.
