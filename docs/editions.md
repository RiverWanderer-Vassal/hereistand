# Editions: 500th Anniversary and original (2010)

The New game window offers both editions (property `Edition`: `500th` or `Original`). The original is the 2010
second printing: rule book, Scenario Book and reference card (kept in art-gmt `here-i-stand/art/rules/` for the code's
reference; not in the module since v0.3.128), and its deck from the 2010 card manifest (rozzwell.com/his2010manifest). Mark, 2026-12-12: the Two-Player
Variant is the same in both.

Status key: done = the original edition plays it; todo = still plays the 500th way.

## Deck
| Card | Original (2010) | 500th | Status |
|---|---|---|---|
| 111-116 | not in the deck | Colonial Governor/Native Uprising, Thomas More, Imperial Coronation, La Forêt's Embassy, Thomas Cromwell, Rough Wooing | done (removed from the game at set-up) |
| 40 Machiavelli: The Prince | 2 CP; a free declaration of war only | 3 CP; the war, then 2 CP of actions | done |
| 47 Copernicus | enters Turn 4; 2 VP; may be played in Victory Determination to stop a Domination Victory | enters Turn 5; 2 VP or 1 VP and a card | done, except play in Victory Determination |
| 97 Scots Raid | Event from Turn 1; a die + Scottish units - English units in the north, 4+: a random English card pays for Scottish regulars in Edinburgh, 2 CP each | Mandatory, Turn 3 | done (regulars only, no squadrons yet) |

Card effects that differ (paraphrased from the two manifests; check the card before coding each):
- 4 Patron of the Arts: a die, 3-6 = 1 VP, no roll if France controls Milan; no Chateau Table, no cards (21.4). done
- 12 Master of Italy: no card for a power holding exactly 2 of the keys. done
- 30 Tercios: no defensive use against 3+ Hapsburg regulars. done
- 42 Roxelana: the same in both (checked against both manifests).
- 51 Michael Servetus: the Protestant discards only in the Action Phase; may be played in Victory Determination. todo
- 54 Potosi Silver Mines: removes no colony marker. done
- 71 City State Rebels: the same in both (1 home regular).
- 74 Diplomatic Overture: give the card first (never a Mandatory Event), then draw 2. done
- 91 Ransom: the leader may go to any home fortified space his power holds, a besieged one too. done
- 92/93/110 Foreign wars: Egypt 2, Ireland 2 (France or the Hapsburgs may add 1), Persia 3; no War Winner VP or -1 card. done
- 95 Sack of Rome: no leader dice (original 21.5 step 2). done. Both editions: St. Peter's loses 5 CP, not all of it (fixed for both).
- 101 Smallpox: the one-conquest-a-turn limit is a rule in both (20.3); no change.
- 104 Trace Italienne: may go where another power has units. done
- 205 Diplomatic Pressure: no look at the opponent's Diplomatic cards. todo

## Scenario Book
- 1517 and the Two-Player Variant: the same set-ups. done
- 1532: the Papacy has Rome (2 regulars, 1 mercenary, 1 squadron) and Ravenna (1 regular, 1 mercenary); Florence is
  independent (1 regular), Siena independent; Papacy 5 control markers on its card, 15 VP; Turn 3 cards added: 14,
  40, 42. done
- Tournament: Domination by 4 VP (500th: 5); no special rule for Dissolution of the Monasteries. done
- Controlling 2 Powers: Domination compares the average of a player's two powers; Standard Victory uses each power's
  own VP (500th: the higher counts at most the lower + 5). done

## Rules (2010 rule book against the 2023 one)
All todo unless marked:
- No Phony War (9.6). done
- Piracy: no limit of 4 a turn; each hit any award. done
- New World: no Uncharted (-1) or Charts Available markers; no Colonial Governor. done
- Displaced units go to the nearest fortified space or capital (9.3 step 3), not 12.5's procedure.
- Excess attacking units still roll dice (14). done. Leaders intercepting alone: not modelled in either edition yet.
- Foreign wars: no builds on the card's own terms, no -1 card, no War Winner VP.
- Spaces granted in deals: only the giver's capital and an allied minor's home key may not be granted (9.1). done
- Diet of Worms: a Home card may be chosen in both. Copernicus 2 VP: done.
- Debater bonuses are allocated by the Protestant or Papal player.
- Sack of Rome: leaders do not add dice.
- Mandatory/Home discard rules as 2010 6.1; electorates can be placed while under siege.
- Minor powers are not activated by building a regular in them.
- Stirling is unfortified (no Upgrade Kit); Scottish units winter in Edinburgh. done
- Mary I: Response and Combat cards only for CP in the Action Phase (21.3).
