# Claude diplomacy (optional)

Plan (Mark accepted 2026-12-14, "crack on"): https://claude.ai/artifact/98cKbUEB19WV5ZdHpH7PCD
Phases: 1 trial, 2 solo Claude diplomacy, 3 table talk, 4 online secret talks on the Fair Play service (each player's
own key; the host never sees talks), 5 cross-game player profiles (opt-in, Discord-keyed).

## How it works (phase 2, v0.3.195)
- Tools > "Claude diplomacy…" (ClaudeSettings): on/off, the player's Claude API key, model (Haiku 5.5 default since v0.3.199, Sonnet
  5.5, Opus 5.5), most a game may spend (default $5). Java preferences on this computer only; never in a save, log,
  report or room. Standard Java HTTP (Claude.java), no SDK jar: vassal-base rule "standard Java and Vassal's API only".
- Negotiation Segment (9.1, the only private talk): Talks.open sets TalkOpen when a person here has a bot partner; the
  bots wait (Bot.step) until "Talks are over". Guide offers "Talk privately with X (Claude)" (TalkWindow, local).
- Claude gets: SYSTEM (rules 9.1 and FAQ limits, persona, JSON answer), the brief (VP, wars, alliances, grudge, the
  legal TERMS from Deals.items with each term's worth to the bot from Policy.itemValue, MEMORY of this person) and the
  talk. It answers talk/offer/accept/reject with term ids. Talks.why re-checks: known ids, Deals.check, worth >= 0 to
  the bot; a refused offer is asked again once with the reason, then stands as talk.
- Agreed deals: property Agreed. The proposer (earlier in Impulse Order) drafts and announces exactly that deal
  (Policy.draftScore/proposeScore), the partner confirms it (Bot "confirm" 30). Deals.answer -> Talks.answered (kept,
  or broken + grudge); Deals.lapse -> Talks.close (not carried out = broken by whoever owed the next step).
- Memory: TalkMemory lines turn|bot|person|kind|text (offers, agreed, promises, kept, broken), last 300. Solo: in the
  save (a global property). Not hidden from someone who opens the save in an editor; online secrecy is phase 4.
- Spend: ClaudeSpend; the window shows it; Talks.say refuses past the cap.

## Table talk (phase 3, v0.3.196)
- TableTalk listens to the chat (vbase.room.LogTap). A line with "@<power name>" (NAMES: France, French, Francis, pope,
  Rome, Ottomans, Turks, Suleiman, Habsburg, Charles, England, Henry, Protestant, Luther...) addressed to a bot power is
  answered on the bot host with its key, as a public log line "X to Y: “...” (table talk, not binding, 9.1)". The
  speaker is the first power this computer plays that no bot plays (solo). One answer every 3 seconds at most.
- Claude returns reply, kind (promise, threat, warning, request, other) and a one-line summary; all but "other" go to
  TalkMemory as "table talk, <kind>"; a threat adds a grudge once a turn. Talks read that memory in Negotiation.

## Trial (phase 1)
By hand, with a key in HIS_CLAUDE_API_KEY (or ANTHROPIC_API_KEY):
    TEST_PROPS="-Dbot.six=true -Dbot.human=France -Dbot.seed=N -Dclaude.trial=honest|liar|hard -Dbot.ms=3000000 -Dtest.watchdog.ms=3600000" ./build.sh
A second Claude (TalkTrial) plays France's talks with a persona; out/claude-trial.txt has every exchange, cost, time per
call, final VP and each bot's grudge against France. Baseline: the same seed without -Dclaude.trial (built-in
diplomacy). -Dclaude.fake=true runs the harness with a stand-in (numbers meaningless). Liar: France's own bot-played
steps ignore its agreements (Talks.trialBreaker).
Measure: deals carried out outside the rules or the bot's limits (target 0), VP vs baseline, liar punished, $ and
seconds per reply for Haiku 5.5 and Sonnet 5.5 (-Dclaude.model=claude-haiku-5-5).

## Trial results (phase 1, 2026-12-14, v0.3.198)
Report: https://claude.ai/artifact/MsB6pdMmqidBTi42YnBk96. 33 games (Sonnet honest 8, liar 8, hard 4; Haiku 5; baseline
8), $12.13 for both Claudes. No deal outside the rules or the bot's limits. France VP: built-in 19.2, Sonnet honest 17.8,
liar 16.1 (grudges 21 vs 12: punished). The leak: Claude bots' greedy offers (towns for peace) that the stand-in took;
once 8 towns for white peace gave the Hapsburgs a military win. Sonnet about $0.10 a turn of talks for both sides, Haiku
about $0.007; both about 2 s a reply. Not fixed: bot stalls (14 of 33 games, 2 of 8 baselines), "VP 21 to 1" on a
military win, seeds don't replay exactly (compare groups). Runs: build once, then `java ... Check` per game from its own
directory (./build.sh runs the game twice, on two Vassal versions, paying twice).
