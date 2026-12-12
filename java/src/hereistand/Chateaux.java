// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Patron of the Arts (card 4, 21.4): the Chateau Table on the French power card. Roll a die, modified: +2 Milan
 * French, +1 Florence French, +2 three Italian keys French, +1 Tournament scenario, -1 a French home space controlled
 * by another power, -2 enemy units in a French home space. 8+: 1 VP, draw 2 then discard 1; 5-7: 1 VP, draw 1;
 * 3-4: 1 VP, draw 1 then discard 1; 2 or less: draw 2 then discard 1. At most 6 VP from chateaux (ChateauxVP); then
 * the card is played only for CP. Draws come first; the discard is France's choice, never a Home card or a Mandatory
 * Event, and skipped when only those are left (6.1).
 */
final class Chateaux {
  private Chateaux() { }

  static String block() {
    if (Engine.twoPlayer()) return "";
    if (!"Francis I".equals(Engine.ruler("France").name)) return "Francis I no longer rules France (card 4).";
    for (GamePiece g : Military.captured()) if ("Francis I".equals(Engine.name(g))) return "Francis I is captured (card 4).";
    for (Data.Space s : Data.SPACES.values()) {
      for (GamePiece g : Land.army(s, null, null)) if ("Francis I".equals(Engine.name(g)) && Military.underSiege(s)) return "Francis I is under siege in " + s.name + " (card 4).";
    }
    if (Engine.intProp("ChateauxVP", 0) >= 6) return "France has its 6 VP from chateaux: Patron of the Arts is now played only for CP (21.4).";
    return "";
  }

  static Command roll(Random rng) {
    if (Cards.originalEdition()) return rollOriginal(rng);
    final int die = Religion.die(rng, "Chateau Table");
    final List<String> mods = new ArrayList<>();
    int m = 0;
    if ("France".equals(Engine.control(Data.SPACES.get("Milan")))) { m += 2; mods.add("+2 Milan"); }
    if ("France".equals(Engine.control(Data.SPACES.get("Florence")))) { m += 1; mods.add("+1 Florence"); }
    int italian = 0;
    for (Data.Space s : Data.SPACES.values()) if (s.key() && "Italian".equals(s.language) && "France".equals(Engine.control(s))) italian++;
    if (italian >= 3) { m += 2; mods.add("+2 three Italian keys"); }
    if ("Tournament".equals(Engine.prop("ScenarioKey"))) { m += 1; mods.add("+1 Tournament"); }
    boolean lost = false, occupied = false;
    for (Data.Space s : Data.SPACES.values()) {
      if (!"France".equals(s.home)) continue;
      if (!"France".equals(Engine.control(s))) lost = true;
      for (GamePiece g : Land.army(s, null, null)) if (Land.isUnit(g) && Land.atWar("France", Land.owner(g))) occupied = true;
    }
    if (lost) { m -= 1; mods.add("-1 a French home space lost"); }
    if (occupied) { m -= 2; mods.add("-2 enemy units in a French home space"); }
    final int r = die + m;
    final boolean vp = r >= 3;
    final int draws = r >= 8 || r <= 2 ? 2 : 1;
    final boolean discard = r >= 8 || r <= 4;
    Command c = Setup.say("Patron of the Arts: France rolls " + die + (mods.isEmpty() ? "" : " " + String.join(", ", mods)) + " = " + r + " on the Chateau Table: "
                          + (vp ? "a chateau, 1 VP; " : "no chateau; ") + "draw " + draws + (discard ? ", then discard 1" : "") + " (21.4).");
    if (vp) {
      final int n = Engine.intProp("ChateauxVP", 0) + 1;
      c = c.append(Engine.set("ChateauxVP", String.valueOf(n))).append(track(n));
    }
    for (int i = 0; i < draws; i++) c = c.append(Diplo.drawMain("France"));
    if (!discard) return c;
    if (discardable().isEmpty()) return c.append(Setup.say("France holds only Home cards and Mandatory Events: no discard (6.1)."));
    return c.append(Events.set("chateau", "France", "1", ""));
  }

  /** Original edition (2010 rules 21.4): 1 VP on a roll of 3-6, at once with no roll if France controls Milan; no
   *  Chateau Table and no cards. At most 6 VP from chateaux, as in the 500th (block()). */
  static Command rollOriginal(Random rng) {
    final boolean milan = "France".equals(Engine.control(Data.SPACES.get("Milan")));
    final int die = milan ? 0 : Religion.die(rng, "Patron of the Arts");
    final boolean vp = milan || die >= 3;
    Command c = Setup.say("Patron of the Arts: " + (milan ? "France controls Milan, so the chateau is built with no roll"
                          : "France rolls " + die + (vp ? ", 3 or more: a chateau" : ", under 3: no chateau"))
                          + (vp ? ", 1 VP" : "") + " (original rules 21.4).");
    if (vp) {
      final int n = Engine.intProp("ChateauxVP", 0) + 1;
      c = c.append(Engine.set("ChateauxVP", String.valueOf(n))).append(track(n));
    }
    return c;
  }

  /** France's cards it may choose to discard: not Home cards or Mandatory Events (6.1). */
  static List<GamePiece> discardable() {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece p : DiploEvents.mainHand("France")) {
      final Data.Card d = Data.CARDS.get(Engine.name(p));
      if (d == null || "Home".equals(d.type()) || d.type().startsWith("Mandatory")) continue;
      out.add(p);
    }
    return out;
  }

  static Command discard(String card) {
    for (GamePiece p : discardable()) {
      if (Engine.name(p).equals(card)) {
        final VASSAL.build.module.map.DrawPile dp = VASSAL.build.module.map.DrawPile.findDrawPile("Discard Pile");
        return Events.done().append(dp == null ? new NullCommand() : Cards.toPile(p, dp)).append(Setup.say("Patron of the Arts: France discards " + card + " (21.4)."));
      }
    }
    return Engine.refuse("Choose a card from the French hand, not a Home card or a Mandatory Event (6.1).");
  }

  static Command track(int vp) {
    final int[] at = Setup.region("Power Cards", "French Chateaux: " + Math.min(6, vp) + "C");
    for (GamePiece g : Engine.pieces(Engine.map("Power Cards"))) {
      if ("Chateaux VP".equals(Engine.name(g)) && at != null) return Engine.map("Power Cards").placeOrMerge(g, new Point(at[0], at[1]));
    }
    return new NullCommand();
  }
}
