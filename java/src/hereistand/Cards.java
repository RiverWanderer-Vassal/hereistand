// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import java.awt.Point;
import java.util.List;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

/**
 * Every card that moves goes through here: into a hand, into a pile, off the deck. In a game played on one computer
 * (solo, hot-seat, bots) the cards are Vassal pieces moved by commands, as they always were. Hidden hands (v0.7.x;
 * docs/hidden-hands.md) will change only this class: a card in a hand will then be held by the Fair Play service and
 * shown on its holder's computer only.
 */
final class Cards {
  private Cards() { }

  /** The cards in a power's hand, Diplomatic cards included. */
  static List<GamePiece> hand(String power) {
    final List<GamePiece> out = Engine.pieces(Engine.map(power + " hand"));
    if (HisHands.on()) out.addAll(HisHands.hidden(power));
    return out;
  }

  private static final String MAIN = "Main Deck";

  private static boolean hiddenDeck(String pile) { return MAIN.equals(pile) && HisHands.on(); }

  /** Hand windows (Mark, 2026-12-10: "deal the cards to space-out slots"): one card per slot, side by side, a row for
   *  the action cards and one below for Diplomatic cards. build.py sizes the window for SLOTS slots a row. */
  static final int SLOT_X = 250, SLOT_DX = 408, ROW_Y = 350, DIPLO_Y = 960, SLOTS = 12;

  static Point slotPoint(int i, boolean diplo) { return new Point(SLOT_X + i * SLOT_DX, diplo ? DIPLO_Y : ROW_Y); }

  /** The first slot of the row with no card on it (a card at the far end shares the last slot). */
  static Point freeSlot(String power, boolean diplo, GamePiece except) {
    final VASSAL.build.module.Map m = Engine.map(power + " hand");
    final List<GamePiece> there = m == null ? List.of() : Engine.pieces(m);
    for (int i = 0; i < SLOTS; i++) {
      final Point p = slotPoint(i, diplo);
      boolean used = false;
      for (GamePiece g : there) {
        if (g == except || g.getPosition() == null) continue;
        if (Math.abs(g.getPosition().x - p.x) < SLOT_DX / 2 && Math.abs(g.getPosition().y - p.y) < 200) { used = true; break; }
      }
      if (!used) return p;
    }
    return slotPoint(SLOTS - 1, diplo);
  }

  /** Free slots after the cards shown, where hidden cards (HisHands) are drawn: k-th hidden card. */
  static Point hiddenSlot(String power, int k) {
    final VASSAL.build.module.Map m = Engine.map(power + " hand");
    int used = 0;
    for (int i = 0; i < SLOTS && m != null; i++) {
      final Point p = slotPoint(i, false);
      boolean taken = false;
      for (GamePiece g : Engine.pieces(m)) {
        if (g.getPosition() != null && Math.abs(g.getPosition().x - p.x) < SLOT_DX / 2 && Math.abs(g.getPosition().y - p.y) < 200) { taken = true; break; }
      }
      if (!taken && used++ == k) return p;
    }
    return slotPoint(Math.min(SLOTS - 1, k), false);
  }

  /** Does this game follow the original (2010) edition? Set by the New game window (property Edition). */
  static boolean originalEdition() { return "Original".equals(Engine.prop("Edition")); }

  /** Cards whose CP, type or turn of entry differ in the original (2010) deck: number -> {CP, type, entry}, null = same.
   *  Source: the 2010 card manifest (rozzwell.com/his2010manifest) against the 500th one. Cards 111-116 are not in the
   *  2010 deck at all (Setup leaves them out of the game). */
  static final java.util.Map<Integer, String[]> ORIGINAL = java.util.Map.of(
      40, new String[] {"2", null, null},          // Machiavelli: The Prince, 2 CP (500th: 3 CP)
      47, new String[] {null, null, "4"},          // Copernicus enters on Turn 4 (500th: Turn 5)
      97, new String[] {null, "Event", "1"});      // Scots Raid: an Event from Turn 1 (500th: Mandatory, Turn 3)

  /** The original-edition change for a card, or null when the game follows the 500th edition or the card is the same. */
  static String[] original(int number) { return originalEdition() ? ORIGINAL.get(number) : null; }

  /** 2010 cards: the numbers that are in the original deck (1-110 and the Diplomatic cards 201-219). */
  static boolean inOriginalDeck(int number) { return number <= 110 || number > 200; }

  private static int number(GamePiece card) {
    try { return Integer.parseInt(String.valueOf(card.getProperty("Number")).trim()); } catch (NumberFormatException e) { return 0; }
  }

  /** A card's type (Home, Mandatory, Combat, Response, Event, Diplomacy) in the edition this game follows. */
  static String type(GamePiece card) {
    final String[] o = original(number(card));
    return o != null && o[1] != null ? o[1] : String.valueOf(card.getProperty("CardType"));
  }

  /** A card's CP value in the edition this game follows (0 for none). */
  static int cp(GamePiece card) {
    final String[] o = original(number(card));
    try { return Integer.parseInt((o != null && o[0] != null ? o[0] : String.valueOf(card.getProperty("CP"))).trim()); }
    catch (NumberFormatException e) { return 0; }
  }

  static boolean diplo(GamePiece card) { return "Diplomacy".equals(Cards.type(card)); }

  /** A card into a power's hand, in its first free slot: Diplomatic cards in the row below the others. */
  static Command toHand(String power, GamePiece card) {
    if (card == null || card == HisHands.DECK_TOP) return toHand(power, card, slotPoint(0, false));
    return toHand(power, card, freeSlot(power, diplo(card), card));
  }

  static Command toHand(String power, GamePiece card, Point at) {
    if (HisHands.on()) {
      if (card == HisHands.DECK_TOP) { final Command c = HisHands.deal(power, 1); return c == null ? new NullCommand() : c; }
      if (HisHands.isHidden(card)) return HisHands.pass(card, power);
    }
    final VASSAL.build.module.Map m = Engine.map(power + " hand");
    return m == null || card == null ? new NullCommand() : m.placeOrMerge(card, at);
  }

  /** A card onto a pile ("Discard Pile", "Removed From Game", "Main Deck", "Diplomatic Discards", ...). */
  static Command toPile(GamePiece card, String pile) { return toPile(card, DrawPile.findDrawPile(pile)); }

  static Command toPile(GamePiece card, DrawPile pile) {
    if (pile != null && HisHands.on()) {
      if (HisHands.isHidden(card)) return HisHands.toPile(card, pile.getConfigureName());
      if (card != null && card != HisHands.DECK_TOP && MAIN.equals(pile.getConfigureName())) return HisHands.intoDeck(List.of(card));
    }
    return pile == null || card == null ? new NullCommand() : pile.getMap().placeOrMerge(card, pile.getPosition());
  }

  static Command discard(GamePiece card) { return toPile(card, "Discard Pile"); }

  /** A card from a hand to the discard pile, face up; shown[0] is then the card as all see it (its CP, its name):
   *  with hidden hands a card this computer can't see is revealed by the service first. */
  static Command discardShown(GamePiece card, GamePiece[] shown) {
    if (HisHands.on() && HisHands.isHidden(card)) return HisHands.toPile(card, "Discard Pile", shown);
    shown[0] = card;
    return discard(card);
  }

  /** How a step names a card in a hand, to find it again: its name, or "#k" for a hidden card (HisHands). */
  static String ref(GamePiece card) {
    final String[] s = HisHands.slot(card);
    return s != null ? "#" + s[1] : Engine.name(card);
  }

  /** The card a power received last (dealt or passed), as a ref. */
  static String lastRef(String power) {
    final List<vbase.hands.Hands.Slot> s = HisHands.slots(power);
    return HisHands.on() && !s.isEmpty() ? "#" + s.get(s.size() - 1).k : "";
  }

  /** The card a ref names in a power's hand, or null. */
  static GamePiece byRef(String power, String ref) {
    for (GamePiece p : hand(power)) if (ref.equals(ref(p))) return p;
    return null;
  }

  /** A ref as the power's player reads it: the card's name where this computer can see it, else "a card". */
  static String label(String power, String ref) {
    if (!ref.startsWith("#")) return ref;
    final GamePiece p = byRef(power, ref);
    final String n = p == null ? HisHands.HIDDEN : Engine.name(p);
    return HisHands.HIDDEN.equals(n) ? "a card" : n;
  }

  /** A card's name for the log: "a card" while hidden (with hidden hands nobody else may read it). */
  static String said(GamePiece card) { return HisHands.isHidden(card) ? "a card" : Engine.name(card); }

  static Command remove(GamePiece card) { return toPile(card, "Removed From Game"); }

  /** The number of cards in a pile (0 when there is none). */
  static int count(String pile) {
    if (hiddenDeck(pile)) return Engine.intProp("HHLeft", 0);
    final DrawPile d = DrawPile.findDrawPile(pile);
    return d == null || d.getDeck() == null ? 0 : d.getDeck().getPieceCount();
  }

  /** A power draws the top card of a pile into its hand, unseen by the others (6.2). Null when the pile is empty. */
  static Command drawTo(String power, String pile) { return drawTo(power, pile, null); }

  static Command drawTo(String power, String pile, Point at) {
    if (hiddenDeck(pile)) return HisHands.deal(power, 1);
    final GamePiece top = top(pile);
    if (top == null) return null;
    return at == null ? toHand(power, top) : toHand(power, top, at);
  }

  /** The top card of a pile, drawn for all to see (its CP or text are read by a rule); null when the pile is empty.
   *  Move it on with toHand, toPile or discard. */
  static GamePiece reveal(String pile) {
    if (!hiddenDeck(pile)) return top(pile);
    final Command[] c = {new NullCommand()};
    final GamePiece p = HisHands.draw(c);
    Engine.diceCmd = Engine.diceCmd.append(c[0]);   // goes ahead of the step's own commands, as a roll does
    return p;
  }

  /** Shuffles a pile. */
  static Command shuffle(String pile) {
    if (hiddenDeck(pile)) return new NullCommand();   // the service draws at random
    final DrawPile d = DrawPile.findDrawPile(pile);
    return d == null || d.getDeck() == null || d.getDeck().getPieceCount() == 0 ? new NullCommand() : d.getDeck().shuffle();
  }

  /** Every card of one pile onto another, but those the filter keeps back; how many moved. */
  static Command moveAll(String from, String to, java.util.function.Predicate<GamePiece> keep, int[] moved) {
    if (hiddenDeck(to)) {
      final List<GamePiece> in = new java.util.ArrayList<>();
      for (GamePiece p : pile(from)) if (keep == null || !keep.test(p)) in.add(p);
      if (moved != null) moved[0] += in.size();
      return in.isEmpty() ? new NullCommand() : HisHands.intoDeck(in);
    }
    Command c = new NullCommand();
    for (GamePiece p : pile(from)) {
      if (keep != null && keep.test(p)) continue;
      c = c.append(toPile(p, to));
      if (moved != null) moved[0]++;
    }
    return c;
  }

  /** The card with this number in one of these piles, or null. */
  static GamePiece find(int number, String... piles) {
    for (String pl : piles) for (GamePiece p : pile(pl)) if (Engine.cardNumber(p) == number) return p;
    return null;
  }

  /** The card with this name in one of these piles, or null. */
  static GamePiece find(String name, String... piles) {
    for (String pl : piles) for (GamePiece p : pile(pl)) if (name.equals(Engine.name(p))) return p;
    return null;
  }

  /** Whether a card lies in this pile. */
  static boolean inPile(GamePiece card, String pile) {
    final DrawPile d = DrawPile.findDrawPile(pile);
    return card != null && d != null && d.getDeck() != null && card.getParent() == d.getDeck();
  }

  /** The top card of a pile, or null when it is empty. */
  static GamePiece top(String pile) {
    if (hiddenDeck(pile)) return Engine.intProp("HHLeft", 0) > 0 ? HisHands.DECK_TOP : null;
    final DrawPile d = DrawPile.findDrawPile(pile);
    if (d == null || d.getDeck() == null || d.getDeck().getPieceCount() == 0) return null;
    return d.getDeck().getPieceAt(d.getDeck().getPieceCount() - 1);
  }

  /** The cards in a pile, top last; empty when there is none. */
  static List<GamePiece> pile(String pile) {
    final DrawPile d = DrawPile.findDrawPile(pile);
    return d == null || d.getDeck() == null ? List.of() : new java.util.ArrayList<>(d.getDeck().asList());
  }
}
