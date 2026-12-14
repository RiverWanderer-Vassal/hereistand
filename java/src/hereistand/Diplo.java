// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.List;
import java.util.Random;

/**
 * The Two-Player Variant's Diplomacy Phase (Scenario Book, Two-Player 9): from Turn 2, the Papacy and then the
 * Protestant each play one of the two Diplomatic cards in their hand; a card that helps the other side is resolved by
 * that side. Invasions put the At War marker on the Diplomatic Status Display; Knights of St. John and Secret Protestant
 * Circle are carried out; the other effects (units placed, cards drawn) are made by hand for now, as the log says.
 * Global property DiploPlayed lists who has played this turn.
 */
final class Diplo {
  private Diplo() { }

  static final List<String> ORDER = List.of("Papacy", "Protestant");
  static final List<String> PAIR_ORDER = List.of("Ottoman", "Hapsburg", "England", "France", "Papacy", "Protestant",
                                                 "Genoa", "Hungary", "Scotland", "Venice");
  static final java.util.Map<String, String> PAIR_NAME = java.util.Map.of("Ottoman", "Ottomans", "Hapsburg", "Hapsburgs",
    "England", "England", "France", "France", "Papacy", "Papacy", "Protestant", "Protestants", "Genoa", "Genoa",
    "Hungary", "Hungary", "Scotland", "Scotland", "Venice", "Venice");

  static boolean due() { return Engine.twoPlayer() && "Diplomacy".equals(Engine.phase()) && Engine.turn() >= 2; }

  static List<String> played() {
    final String p = Engine.prop("DiploPlayed");
    return p.isEmpty() ? List.of() : List.of(p.split(","));
  }

  /** Whose play it is, or "" when both have played. */
  static String next() {
    for (String pw : ORDER) if (!played().contains(pw)) return pw;
    return "";
  }

  static List<GamePiece> cards(String power) {
    final List<GamePiece> out = new java.util.ArrayList<>();
    for (GamePiece p : Engine.hand(power)) if ("Diplomacy".equals(Cards.type(p))) out.add(p);
    return out;
  }

  static Command play(String card, Random rng) {
    if (!due()) return Engine.refuse("Diplomatic cards are played in the Diplomacy Phase from Turn 2 (Two-Player 9).");
    if (DiploEvents.step() != null || invasion() != null || Peace.pending() != null) {
      return Engine.refuse("Finish the Diplomatic event or peace under way first (Two-Player 9).");
    }
    final String pw = next();
    if (pw.isEmpty()) return Engine.refuse("Both Diplomatic cards have been played this turn.");
    if (!Engine.mayAct(pw)) return Engine.refuse(Data.The(pw) + " plays first (Two-Player 9).");
    final String forced = Engine.prop("DiploForced");
    if ("Protestant".equals(pw) && !forced.isEmpty() && !forced.equals(card)) {
      return Engine.refuse("The Protestant must play " + forced + " this turn (Diplomatic Pressure or Spanish Inquisition).");
    }
    GamePiece p = null;
    for (GamePiece g : cards(pw)) if (card.equals(Engine.name(g))) p = g;
    if (p == null) return Engine.refuse(card + " is not a Diplomatic card in " + Data.the(pw) + "'s hand.");
    final int n = Engine.cardNumber(p);
    Command c = Setup.say(pw + " plays the Diplomatic card " + card + " (Two-Player 9).");
    // Henry Petitions for Divorce leaves the Diplomatic Deck after play (card 207)
    final DrawPile out = DrawPile.findDrawPile(n == 207 ? "Removed From Game" : "Diplomatic Discards");
    if (out != null) c = c.append(Cards.toPile(p, out));
    if ("Protestant".equals(pw)) c = c.append(Engine.set("DiploForced", ""));
    final String tt = Engine.prop("DiploTurnCards");
    c = c.append(Engine.set("DiploTurnCards", (tt.isEmpty() ? "" : tt + ",") + n));
    c = c.append(Engine.set("DiploPlayed", String.join(",", played().isEmpty() ? List.of(pw) : concat(played(), pw))));
    return c.append(effect(n, pw, rng));
  }

  private static List<String> concat(List<String> a, String b) {
    final List<String> out = new java.util.ArrayList<>(a);
    out.add(b);
    return out;
  }

  static Command effect(int n, String pw, Random rng) {
    switch (n) {
      case 202: return war("France", "Papacy", false).append(invade("France", "Protestant", "Montmorency", 2, 2, 0, true, card(n)));
      case 206: return war("France", "Papacy", true).append(invade("France", "Protestant",
                       "Henry II".equals(Engine.ruler("France").name) ? "Henry II" : "Francis I", 3, 3, 0, true, card(n)));
      case 211: {
        final boolean sl = "true".equals(Engine.prop("Schmalkaldic"));
        return (sl ? new NullCommand() : war("Hapsburg", "Papacy", true))
               .append(invade("Hapsburg", sl ? "Papacy" : "Protestant", "Duke of Alva", 2, 2, 0, true, card(n)));
      }
      case 213: return invade("Hapsburg", "Papacy", "Ferdinand", 2, 4, 0, false, card(n));
      case 214: return invade("Hapsburg", "Papacy", "Charles V", 3, 5, 0, false, card(n));
      case 216: return war("Ottoman", "Papacy", true).append(invade("Ottoman", "Protestant", "Suleiman", 5, 0, 4, false, card(n)));
      case 208: return knights();
      case 217: return circle(rng);
      default: {
        final Command e = DiploEvents.start(n, pw, rng);
        return e != null ? e : byHand("Carry out the card's text (Two-Player 9).");
      }
    }
  }

  static String card(int n) {
    final GamePiece p = Engine.findCard(n);
    return p == null ? "card " + n : Engine.name(p);
  }

  // ------------------------------------------------------------------ invasions (Two-Player 9, cards 202-216)

  /** Pending invasion: stage|power|controller|leader|regulars|mercenaries|squadrons|choice|card|space. */
  static String[] invasion() {
    final String p = Engine.prop("Invade");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  /** The invading power's unit types use the power names of the counters (France, Hapsburg, Ottoman). */
  static Command invade(String power, String controller, String leader, int regs, int mercs, int ships, boolean choice,
                        String card) {
    return Engine.set("Invade", String.join("|", "place", power, controller, leader, String.valueOf(regs), String.valueOf(mercs),
                                            String.valueOf(ships), String.valueOf(choice), card, ""))
           .append(Setup.say(card + ": " + Data.the(controller) + " places " + leader + ", " + force(power, regs, mercs, ships)
                             + " in a " + adj(power) + "-controlled space."));
  }

  /** The adjective for a power's units in player text: French, Papal, English, Genoese, Venetian, Scottish, Hungarian. */
  static String adj(String power) {
    return java.util.Map.of("France", "French", "Papacy", "Papal", "England", "English", "Genoa", "Genoese", "Venice", "Venetian",
                            "Scotland", "Scottish", "Hungary", "Hungarian").getOrDefault(power, power);
  }

  static String anAlly(String power) { return ("England".equals(power) ? "an " : "a ") + adj(power) + " ally"; }

  static String force(String power, int regs, int mercs, int ships) {
    power = adj(power);
    final List<String> f = new java.util.ArrayList<>();
    if (regs > 0) f.add(regs + " " + power + " regular" + (regs == 1 ? "" : "s"));
    if (mercs > 0) f.add(mercs + " " + power + " mercenar" + (mercs == 1 ? "y" : "ies"));
    if (ships > 0) f.add(ships + " " + power + " squadron" + (ships == 1 ? "" : "s"));
    return String.join(", ", f);
  }

  /** Spaces the pending invasion force may be placed in: controlled by the invading power; a port if it brings squadrons. */
  static List<Data.Space> invasionSpaces() {
    final String[] v = invasion();
    final List<Data.Space> out = new java.util.ArrayList<>();
    if (v == null) return out;
    for (Data.Space s : Data.SPACES.values()) {
      if (!v[1].equals(Engine.control(s))) continue;
      if (Integer.parseInt(v[6]) > 0 && s.seas.isEmpty()) continue;
      out.add(s);
    }
    return out;
  }

  /** Home ports of the invading power, for the extra squadron. */
  static List<Data.Space> homePorts() {
    final String[] v = invasion();
    final List<Data.Space> out = new java.util.ArrayList<>();
    if (v == null) return out;
    for (Data.Space s : Data.SPACES.values()) if (v[1].equals(s.home) && !s.seas.isEmpty() && v[1].equals(Engine.control(s))) out.add(s);
    return out;
  }

  /** "invade <space>" places the force; then, where the card offers it, "invade port <space>" or "invade mercenaries". */
  static Command invadeAct(String[] args) {
    final String[] v = invasion();
    if (v == null) return Engine.refuse("No invasion force is waiting to be placed.");
    if (!Engine.mayAct(v[2])) return Engine.refuse(Data.The(v[2]) + " places this invasion force (" + v[8] + ").");
    if ("place".equals(v[0])) {
      final Data.Space s = args.length == 0 ? null : Data.SPACES.get(args[0]);
      if (s == null) return Engine.refuse("Name the space.");
      if (!invasionSpaces().contains(s)) {
        return Engine.refuse(s.name + " is not a " + adj(v[1]) + "-controlled space" + (Integer.parseInt(v[6]) > 0 ? " with a port" : "")
                             + " (" + v[8] + ").");
      }
      Command c = Setup.say(v[2] + " places the " + adj(v[1]) + " invasion force in " + s.name + ": " + v[3] + ", "
                            + force(v[1], Integer.parseInt(v[4]), Integer.parseInt(v[5]), Integer.parseInt(v[6])) + ".");
      c = c.append(leader(v[3], s));
      c = c.append(units(v[1] + " regular", Integer.parseInt(v[4]), s));
      c = c.append(units(v[1] + " mercenary", Integer.parseInt(v[5]), s));
      for (int i = 0; i < Integer.parseInt(v[6]); i++) c = c.append(squadron(v[1], s));
      c = c.append(drawMain(v[2]));
      if ("true".equals(v[7])) {
        v[0] = "extra";
        v[9] = s.name;
        return c.append(Engine.set("Invade", String.join("|", v)))
                .append(Setup.say(v[2] + " now adds 1 " + adj(v[1]) + " squadron in a " + adj(v[1]) + " home port, or 2 more mercenaries in " + s.name + "."));
      }
      return c.append(Engine.set("Invade", ""));
    }
    if (args.length > 0 && "mercenaries".equals(args[0])) {
      final Data.Space s = Data.SPACES.get(v[9]);
      return units(v[1] + " mercenary", 2, s).append(Engine.set("Invade", ""))
             .append(Setup.say(v[2] + " adds 2 " + adj(v[1]) + " mercenaries in " + s.name + " (" + v[8] + ")."));
    }
    if (args.length > 1 && "port".equals(args[0])) {
      final Data.Space s = Data.SPACES.get(args[1]);
      if (s == null || !homePorts().contains(s)) return Engine.refuse(args[1] + " is not a " + adj(v[1]) + " home port under " + adj(v[1]) + " control (" + v[8] + ").");
      return squadron(v[1], s).append(Engine.set("Invade", ""))
             .append(Setup.say(v[2] + " places 1 " + adj(v[1]) + " squadron in " + s.name + " (" + v[8] + ")."));
    }
    return Engine.refuse("Choose a " + adj(v[1]) + " home port for the squadron, or 2 more mercenaries (" + v[8] + ").");
  }

  /** The leader comes from wherever he is (off the map after Winter, Two-Player 19), or from the counter tray. */
  static Command leader(String name, Data.Space s) {
    GamePiece g = null;
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      for (GamePiece p : Engine.pieces(m)) if (name.equals(Engine.name(p))) g = p;
    }
    if (g == null) g = Religion.clone(name);
    return g == null ? Setup.say(name + " counter not found: place him by hand.") : Land.place(g, s);
  }

  /** n units of the type ("France regular") into the space, within the counter mix (5, 5.2; Counters). */
  static Command units(String type, int n, Data.Space s) {
    final int[] added = new int[1];
    final Command c = Counters.add(type, n, s, added);
    if (added[0] >= n) return c;
    return c.append(Setup.say("Only " + added[0] + " of the " + n + " " + (n > 1 ? (type.endsWith("y") ? type.substring(0, type.length() - 1) + "ies" : type + "s") : type) + " for " + s.name
                              + " can be placed: the counter mix is used up (5)."));
  }

  static Command squadron(String power, Data.Space s) {
    if (!Counters.navalRoom(power)) return Setup.say(Counters.noRoom(power, "squadron"));
    final GamePiece g = Religion.clone(power + " squadron");
    return g == null ? new NullCommand() : Land.place(g, s);
  }

  static Command drawMain(String power) { return drawMain(power, 1); }

  /** n cards from the Main Deck, said in one line (Fable review L15: "France draws 2 cards."). */
  static Command drawMain(String power, int n) {
    Command c = new NullCommand();
    int got = 0;
    for (int i = 0; i < n; i++) {
      final Command d = Cards.drawTo(power, "Main Deck");
      if (d == null) break;
      c = c.append(d);
      got++;
    }
    if (got == 0) return c.append(Setup.say("The Main Deck is empty: no card drawn."));
    return c.append(Setup.say(power + " draws " + got + (got == 1 ? " card" : " cards") + " from the Main Deck" + (got < n ? " (the deck ran out)" : "") + "."));
  }

  /** Two-Player 19: French, Hapsburg and Ottoman army leaders leave play at Winter, even if captured. */
  static Command winterLeaders() {
    if (!Engine.twoPlayer()) return new NullCommand();
    Command c = new NullCommand();
    final List<String> gone = new java.util.ArrayList<>();
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      for (GamePiece p : Engine.pieces(m)) {
        final Data.Leader l = Data.LEADERS.get(Engine.name(p));
        if (l == null || !List.of("France", "Hapsburg", "Ottoman").contains(l.power)) continue;
        final Command r = new VASSAL.command.RemovePiece(p);
        r.execute();
        c = c.append(r);
        gone.add(l.name);
      }
    }
    return gone.isEmpty() ? c : c.append(Setup.say("Winter: " + String.join(", ", gone) + " leave play until an invasion brings them back (Two-Player 19)."));
  }

  static Command toDiscards(GamePiece p) {
    final DrawPile out = DrawPile.findDrawPile("Diplomatic Discards");
    return out == null ? new NullCommand() : Cards.toPile(p, out);
  }

  /** One Diplomatic card from the Diplomatic Deck into a hand (Two-Player 6.2). */
  static Command drawDiplo(String power) {
    final Command c = Cards.drawTo(power, "Diplomatic Deck");
    return c == null ? Setup.say("The Diplomatic Deck is empty: no card drawn.") : c;
  }

  /** After the Schmalkaldic League, at the start of the next turn, the nine later Diplomatic cards join the Diplomatic
   *  Deck with its discards, and it is shuffled (Two-Player 6.2). */
  static Command addLaterCards() {
    if (!Engine.twoPlayer() || !"true".equals(Engine.prop("Schmalkaldic"))) return new NullCommand();
    if (DrawPile.findDrawPile("Diplomatic Deck") == null || Cards.count("Diplomatic Cards Not Yet In Play") == 0) return new NullCommand();
    Command c = Cards.moveAll("Diplomatic Cards Not Yet In Play", "Diplomatic Deck", null, null);
    c = c.append(Cards.moveAll("Diplomatic Discards", "Diplomatic Deck", null, null));
    c = c.append(Cards.shuffle("Diplomatic Deck"));
    return c.append(Setup.say("The nine later Diplomatic cards and the Diplomatic discards are shuffled into the Diplomatic Deck (Two-Player 6.2)."));
  }

  static Command byHand(String what) { return Setup.say(what + " (by hand for now)"); }

  /** Puts an At War marker on the pair's box of the Diplomatic Status Display (Two-Player 9). */
  static Command war(String a, String b, boolean say) {
    if (Land.atWar(a, b)) return new NullCommand();
    final String[] ab = PAIR_ORDER.indexOf(a) <= PAIR_ORDER.indexOf(b) ? new String[] {a, b} : new String[] {b, a};
    int[] at = Setup.region(Religion.EUROPE, PAIR_NAME.get(ab[0]) + " and " + PAIR_NAME.get(ab[1]));
    if (at == null) at = Setup.region(Religion.EUROPE, PAIR_NAME.get(ab[0]) + " and the " + PAIR_NAME.get(ab[1]));
    final GamePiece m = Religion.clone("At War");
    Command c = Setup.say(a + " and " + b + " are now at war (Two-Player 9).");
    if (at != null && m != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(m, new Point(at[0], at[1])));
    return c;
  }

  /** An At War marker on the pair's box, said by the caller. */
  static Command warMarker(String a, String b) {
    if (Land.atWar(a, b)) return new NullCommand();
    final String[] ab = PAIR_ORDER.indexOf(a) <= PAIR_ORDER.indexOf(b) ? new String[] {a, b} : new String[] {b, a};
    int[] at = Setup.region(Religion.EUROPE, PAIR_NAME.get(ab[0]) + " and " + PAIR_NAME.get(ab[1]));
    if (at == null) at = Setup.region(Religion.EUROPE, PAIR_NAME.get(ab[0]) + " and the " + PAIR_NAME.get(ab[1]));
    final GamePiece m = Religion.clone("At War");
    return at != null && m != null ? Engine.map(Religion.EUROPE).placeOrMerge(m, new Point(at[0], at[1])) : new NullCommand();
  }

  /** Two powers allied (Two-Player: the Hapsburgs and the Papacy after the Schmalkaldic League): an Allied marker. */
  static Command ally(String a, String b) {
    if (Land.allied(a, b) && !Engine.pieces(Engine.map(Religion.EUROPE)).isEmpty()) {
      for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) if ("Allied".equals(Engine.name(g))) {
        final String at = String.valueOf(g.getProperty("LocationName"));
        if (at.contains(PAIR_NAME.get(a)) && at.contains(PAIR_NAME.get(b))) return new NullCommand();
      }
    }
    final String[] ab = PAIR_ORDER.indexOf(a) <= PAIR_ORDER.indexOf(b) ? new String[] {a, b} : new String[] {b, a};
    int[] at = Setup.region(Religion.EUROPE, PAIR_NAME.get(ab[0]) + " and " + PAIR_NAME.get(ab[1]));
    if (at == null) at = Setup.region(Religion.EUROPE, PAIR_NAME.get(ab[0]) + " and the " + PAIR_NAME.get(ab[1]));
    final GamePiece m = Religion.clone("Allied");
    return at != null && m != null ? Engine.map(Religion.EUROPE).placeOrMerge(m, new Point(at[0], at[1])) : new NullCommand();
  }

  /** Knights of St. John (208): the CP of the top card of the Main Deck go to St Peter's. */
  static Command knights() {
    final GamePiece top = Cards.reveal("Main Deck");
    if (top == null) return Setup.say("The Main Deck is empty.");
    final int cp = Worms.cp(top);
    Command c = Setup.say("Knights of St. John: the card drawn, " + Engine.name(top) + ", gives " + cp + " CP to St Peter's.");
    for (int i = 0; i < cp; i++) c = c.append(Actions.stPeters());
    return c.append(Cards.discard(top));
  }

  /** Secret Protestant Circle (217): 1-3, one Italian space; 4-6, one Italian and one Spanish space to Protestant. */
  static Command circle(Random rng) {
    final int r = Religion.die(rng, "Diplomacy");
    Command c = Setup.say("Secret Protestant Circle: the die shows " + r + (r <= 3 ? ", 1 Italian space turns Protestant."
                                                                                     : ", 1 Italian and 1 Spanish space turn Protestant."));
    return c.append(Engine.set("Attempts", "Flip|" + (r <= 3 ? "Italian" : "Italian,Spanish") + "|" + (r <= 3 ? 1 : 2) + "|Protestant|circle"));
  }
}
