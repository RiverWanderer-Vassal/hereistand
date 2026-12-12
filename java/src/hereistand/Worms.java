package hereistand;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The Diet of Worms (18.1, Turn 1 only): the Protestant, Hapsburg and Papacy each commit a card (not a Mandatory
 * Event; a Home card may be used); once all three have, the cards are revealed, the Protestant rolls its card's CP + 4
 * dice and the Papacy and Hapsburg their cards' CP, hits on 5 and 6; the side with more hits flips the difference in
 * German-zone spaces next to its own religion (designer-reviewed FAQ, 18.1: the difference in hits). In the Two-Player
 * Variant the Hapsburg card is the top card of the deck; a Mandatory Event drawn is just a 2 CP card.
 * In a game between people on different computers each choice is sealed (vbase.sealed, core-rules "Sealed choices"):
 * the others learn only that the power has committed, and the global property Worms &lt;power&gt; says "sealed". Once
 * all three are in, each computer opens its own seals, and the computer that sealed the Protestant's choice resolves
 * the Diet. Otherwise (solo, hot seat, bots) the property holds the card's name and the third commit resolves it.
 */
final class Worms {
  private Worms() { }

  static final List<String> POWERS = List.of("Protestant", "Hapsburg", "Papacy");

  static String chosen(String power) { return Engine.prop("Worms " + power); }

  static final String WHAT = "Turn 1: Diet of Worms";
  static final String SEALED = "sealed";
  /** Powers whose choice this computer sealed (it resolves the Diet when it sealed the Protestant's). */
  private static final java.util.Set<String> heldHere = new java.util.HashSet<>();

  /** The committed card's name: from the property, or from the opened seal; null while still sealed. */
  static String card(String power) {
    final String v = chosen(power);
    final String t = SEALED.equals(v) ? vbase.sealed.Sealed.opened(WHAT, power) : v;
    return t == null ? null : t.split("\t", 2)[0];   // hidden hands: name, then the card's wire text (HisHands)
  }

  /** For vbase.sealed: the module's side of a sealed choice. */
  static final vbase.sealed.Sealed.Host HOST = new vbase.sealed.Sealed.Host() {
    @Override public void sealed(String what, String side) { if (WHAT.equals(what)) javax.swing.SwingUtilities.invokeLater(Worms::afterSeal); }
    @Override public void opened(String what, String side, String text, boolean ok) {
      if (WHAT.equals(what)) javax.swing.SwingUtilities.invokeLater(Worms::afterOpen);
    }
    @Override public String prefsTab() { return "Here I Stand"; }
  };

  private static boolean allIn() { return POWERS.stream().noneMatch(p -> chosen(p).isEmpty()); }

  /** All three are in: this computer opens the seals it holds. */
  static void afterSeal() {
    if (!allIn() || "true".equals(Engine.prop("WormsDone"))) return;
    Command c = new NullCommand();
    for (String pw : POWERS) {
      if (!SEALED.equals(chosen(pw))) continue;
      final Command o = vbase.sealed.Sealed.open(WHAT, pw);
      if (o != null) c = c.append(o);
    }
    if (c.isNull()) return;
    c.execute();
    VASSAL.build.GameModule.getGameModule().sendAndLog(c);
  }

  /** Every seal is open: the computer that sealed the Protestant's choice resolves the Diet. */
  static void afterOpen() {
    if (!allIn() || "true".equals(Engine.prop("WormsDone")) || !heldHere.contains("Protestant")) return;
    for (String pw : POWERS) if (card(pw) == null) return;
    heldHere.clear();
    final Command c = Engine.act("wormsresolve");   // done here as it is made, with the dice and checks of any step
    if (c.isNull()) return;
    VASSAL.build.GameModule.getGameModule().sendAndLog(c);
  }

  /** The cards in a power's hand it may commit (18.1 step 1). */
  static List<GamePiece> choices(String power) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece p : Engine.hand(power)) {
      if (!"Mandatory".equals(String.valueOf(p.getProperty("CardType"))) && !"Diplomacy".equals(String.valueOf(p.getProperty("CardType")))) out.add(p);
    }
    return out;
  }

  static int cp(GamePiece card) {
    try { return Integer.parseInt(String.valueOf(card.getProperty("CP")).trim()); } catch (NumberFormatException e) { return 0; }
  }

  /** A power commits a card; when the third is in, the Diet is resolved. */
  static Command commit(String power, String cardName) {
    if ("true".equals(Engine.prop("WormsDone"))) return Engine.refuse("The Diet of Worms has been resolved.");
    if (Engine.twoPlayer() && "Hapsburg".equals(power)) return Engine.refuse("In the Two-Player Variant the Hapsburg card is drawn from the deck (Scenario Book, Two-Player 18).");
    if (!"Diet of Worms".equals(Engine.phase())) return Engine.refuse("Cards are committed in the Diet of Worms Phase (18.1).");
    if (!POWERS.contains(power)) return Engine.refuse("Only the Protestant, Hapsburg and Papacy take part in the Diet of Worms (18.1).");
    if (!Engine.mayAct(power)) return Engine.refuse("You don't play the " + power + ".");
    if (!chosen(power).isEmpty()) return Engine.refuse(power + " has already committed a card.");
    GamePiece card = null;
    for (GamePiece p : choices(power)) if (cardName.equals(Engine.name(p))) card = p;
    if (card == null) {
      return Engine.refuse(cardName + " can't be committed: it must be in the " + power + " hand and not a Mandatory Event (18.1).");
    }
    // the card waits in the hand until all three are in; the chat names no card until then
    final String wire = HisHands.isHidden(card) ? HisHands.wireOf(card) : "";
    final Command seal = vbase.sealed.Sealed.seal(WHAT, power, wire.isEmpty() ? cardName : cardName + "\t" + wire);
    if (!(seal instanceof vbase.sealed.Sealed.OpenCommand)) {
      heldHere.add(power);
      Command c = Engine.set("Worms " + power, SEALED);
      c = c.append(Setup.say(power + " commits a card to the Diet of Worms (18.1)."));
      seal.execute();          // made here, not yet done (the property and the chat are done as made)
      return c.append(seal);   // when it is the third, each computer opens its own seals (afterSeal)
    }
    Command c = Engine.set("Worms " + power, cardName);
    c = c.append(Setup.say(power + " commits a card to the Diet of Worms (18.1)."));
    if (POWERS.stream().allMatch(p -> p.equals(power) || !chosen(p).isEmpty())) {
      c = c.append(resolve());
    }
    return c;
  }

  /** Resolves the Diet once every sealed choice is open (afterOpen, through Engine.act). */
  static Command resolveOpened() {
    if ("true".equals(Engine.prop("WormsDone")) || !allIn()) return Engine.refuse("The Diet of Worms is not ready to resolve (18.1).");
    for (String pw : POWERS) if (card(pw) == null) return Engine.refuse("The Diet of Worms waits for the sealed cards to open (18.1).");
    return resolve();
  }

  /** Two-Player Variant: the Hapsburg card is drawn from the top of the deck (Scenario Book, Two-Player 18). */
  static Command drawHapsburg() {
    final GamePiece top = Cards.reveal("Main Deck");
    if (top == null) return new NullCommand();
    Command c = Cards.toHand("Hapsburg", top);
    c = c.append(Engine.set("Worms Hapsburg", Engine.name(top)));
    return c.append(Setup.say("The Hapsburg card for the Diet of Worms is drawn from the deck: " + Engine.name(top) + "."));
  }

  private static Command resolve() {
    Command c = new NullCommand();
    final java.util.Map<String, GamePiece> cards = new java.util.LinkedHashMap<>();
    for (String pw : POWERS) {
      final String n = String.valueOf(card(pw));
      GamePiece card = null;
      for (GamePiece p : Engine.hand(pw)) if (n.equals(Engine.name(p))) card = p;
      if (card == null && HisHands.on() && SEALED.equals(chosen(pw))) {   // another computer's hidden card, opened from its seal
        final String t = vbase.sealed.Sealed.opened(WHAT, pw);
        if (t != null && t.contains("\t")) card = HisHands.known(pw, t.split("\t", 2)[1]);
      }
      cards.put(pw, card);
    }
    final List<String> shown = new ArrayList<>();
    final java.util.Map<String, Integer> cps = new java.util.LinkedHashMap<>();
    for (java.util.Map.Entry<String, GamePiece> e : cards.entrySet()) {
      int cp = e.getValue() == null ? 0 : cp(e.getValue());
      // Two-Player: a Mandatory Event drawn for the Hapsburg is just a 2 CP card
      if (e.getValue() != null && "Mandatory".equals(String.valueOf(e.getValue().getProperty("CardType")))) cp = 2;
      cps.put(e.getKey(), cp);
      shown.add(e.getKey() + ": " + (e.getValue() == null ? "?" : Engine.name(e.getValue())) + " (" + cp + " CP)");
    }
    c = c.append(Setup.say("Diet of Worms cards revealed: " + String.join(", ", shown) + "."));
    final java.util.Random rng = Engine.rng();
    final int[] prot = Religion.roll(rng, cps.get("Protestant") + 4, "Diet of Worms, Protestant");
    final int[] haps = Religion.roll(rng, cps.get("Hapsburg"), "Diet of Worms, Hapsburg");
    final int[] pope = Religion.roll(rng, cps.get("Papacy"), "Diet of Worms, Papacy");
    final Command luck = Luck.hits("Protestant", prot).append(Luck.hits("Hapsburg", haps)).append(Luck.hits("Papacy", pope));
    final int ph = hits(prot), ch = hits(haps) + hits(pope);
    c = c.append(Setup.say("Protestant rolls " + prot.length + " dice " + Arrays.toString(prot) + ": " + ph + " hits; Papacy "
      + Arrays.toString(pope) + " and Hapsburg " + Arrays.toString(haps) + ": " + ch + " Catholic hits (18.1)."));
    // the cards are spent: to the discard pile (Home cards come back at the next Card Draw Phase, 6.1)
    final DrawPile discards = DrawPile.findDrawPile("Discard Pile");
    for (GamePiece card : cards.values()) {
      if (card != null && discards != null) c = c.append(Cards.toPile(card, discards));
    }
    for (String pw : POWERS) c = c.append(Engine.set("Worms " + pw, ""));
    if (ph > ch) {
      c = c.append(Engine.set("Attempts", "Flip|German|" + (ph - ch) + "|Protestant"));
      c = c.append(Setup.say("The Protestant flips " + (ph - ch) + " German-speaking space" + (ph - ch > 1 ? "s" : "")
                             + " next to a Protestant space to Protestant influence (18.1)."));
    }
    else if (ch > ph) {
      c = c.append(Engine.set("Attempts", "Flip|German|" + (ch - ph) + "|Catholic"));
      c = c.append(Setup.say("The Papacy flips " + (ch - ph) + " German-speaking space" + (ch - ph > 1 ? "s" : "")
                             + " next to a Catholic space to Catholic influence (18.1)."));
    }
    else c = c.append(Setup.say("Equal hits: the Diet is inconclusive (18.1)."));
    return c.append(luck).append(Engine.set("WormsDone", "true"));
  }

  static int hits(int[] r) { int n = 0; for (int v : r) if (v >= 5) n++; return n; }
}
