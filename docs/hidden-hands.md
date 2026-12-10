# Hidden hands in Here I Stand (plan v0.7.x)

In a game between people on different computers, each power's hand is held by the Fair Play service (vassal-base
`vbase.hands`, core-rules "Hidden hands"). No computer, save, log or Synchronize then holds another power's cards.
Solo, hot-seat and bot-only games keep their cards as Vassal pieces, as they always have.

## Where the code is
- `Cards.java` moves every card: into a hand, onto a pile, off the deck. In a local game it moves pieces (v0.3.40).
  Hidden hands change this class, not the rules code.
- The rules code asks `Cards.hand(power)` for a hand. On the holder's computer that is its cards. On other computers
  a hidden hand is a count of card backs, enough for every public rule (admin rating, hand sizes, 6.2 draws).

## What happens when (once the service API is live)
| Moment | Service call | On every computer |
|---|---|---|
| Game start (turn-based room or live server with two or more people) | `register` (Main Deck cards, set-aside cards, six seats, one army per power, `bot` for a bot's seat); each seat's computer `claim`s it | card backs in each hand |
| Card Draw Phase (6.2) | `/deck` adds the cards entering this turn and removes the cards that left; `giveBack` the discards; `deal` each power its count | the deal is checked (`dealOk`); the holder opens it |
| A card played (11) | none: the command carries `Hands.wire(card)` | `playOk`, then the card goes to the discard pile as a public piece |
| Random draw from a hand (deals 9.1, events) | slot picked on public information, then `/pass` to the drawer | only the drawer can open it |
| A card given (deals 9.1, Lady Jane Grey, Diplomatic Overture) | `/pass` | the receiver opens it |
| Random discard (Akinji, Cloth Prices, and others) | slot picked on public information, then `reveal` | the card goes to the discard pile |
| A hand reviewed (Spanish Inquisition, Papal Inquisition) | `/show` owner to viewer | only the viewer sees it |
| A card drawn for a public effect (Knights of St. John, Corsair Raid) | `/draw` | shown to all, then discarded or returned |
| Game over | `finish` (two armies) | every card is published for replays and reports |

Home cards are always public and never in the hidden deck. Two-Player Diplomatic cards follow the same plan with their
own deck.

## Status
- v0.3.40: every card move goes through `Cards`; no change in play.
- v0.3.42: core 336de86 (base v0.8.0, the service's pass/show/deck/draw live); the Diet of Worms cards are sealed
  (vbase.sealed), and between computers the seal carries the card's k:card:salt so the resolving computer can play it.
- v0.3.43: hidden hands in play (`HisHands.java`). At the first Card Draw Phase of a six-power game between computers
  (or a turn-based room; preference "Hide each power's cards", on by default) the Main Deck goes to the service: its
  pieces leave the game, the cards still to come are registered as set aside. Deals (`deal`), plays and discards (the
  holder's card, or `reveal` for a card this computer can't open), gifts and random draws (`pass`), public draws
  (`draw`: Knights of St. John, Mary I, the Two-Player Hapsburg card), cards joining the deck (`deck` add), cards removed
  (`deck` aside), the reshuffle (`giveBack` from HHOut), the inquisitions (`show`: only the viewer's computer reads
  the cards) and End game (`finish`, when the phase becomes Over). Every deal, play, pass and draw is checked on every
  computer (`HisHands.Check`); a failure is a ⚠ line in the chat log. Steps with a hidden-hand move are reveals for Undo.
- Public information only: with hidden hands a player holding hidden cards is always asked in Response, Combat and
  Siege Artillery windows, whatever they hold (Response.mayAnswer, Combat.mayPlay, Response.siegeArtillery).
- Steps that name a card in a hand (Lady Jane Grey, Sack of Rome) keep refs ("#k" for a hidden card; Cards.ref,
  byRef, label); the log names a card drawn at random only once it is revealed.
- Tests: test/FakeHands.java is a stand-in for the service (same formats, its own signing key added with Fair.addKey);
  Check.hiddenHands plays the deal, a play, a pass, card backs, a reveal, a public draw, a review and the reshuffle.
- Not yet: the Two-Player Variant (its Diplomatic deck would need a second service deck; hands stay pieces there).
