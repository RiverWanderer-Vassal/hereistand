// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

/**
 * Foreign War cards (21.7): Revolt in Egypt (92), Revolt in Ireland (93), War in Persia (110).
 * The card goes on the map near the power's home spaces; the power moves the card's number of its land units there
 * (from any space not under siege) and may add one army leader (21.7: "One army leader may be selected"); the
 * foreign army is made of independent units. The war is fought with Assault or foreign war (1 CP): a field battle with
 * no formation limit, no die for a defender and no retreat. While the units there are fewer than the card's number,
 * new land unit builds go on the card (card text; FAQ: not the Winter regular). -1 Card marker while the war goes
 * on; 1 War Winner VP when it ends, the survivors back to the capital (or another friendly home key).
 * ForeignWars lists the cards in play.
 */
final class ForeignWar {
  private ForeignWar() { }

  /** card: title, power, units called for, foreign units, spot x, spot y, the foreign army. */
  static final Map<Integer, String[]> CARDS = new LinkedHashMap<>();
  static {
    CARDS.put(92, new String[] {"Revolt in Egypt", "Ottoman", "3", "3", "4960", "2380", "Egyptians"});
    CARDS.put(93, new String[] {"Revolt in Ireland", "England", "4", "3", "1080", "1150", "Irish"});
    CARDS.put(110, new String[] {"War in Persia", "Ottoman", "5", "4", "4990", "1560", "Persians"});
  }

  static final Map<Integer, Data.Space> SPOTS = new LinkedHashMap<>();
  static {
    for (Map.Entry<Integer, String[]> e : CARDS.entrySet()) {
      final String[] f = e.getValue();
      SPOTS.put(e.getKey(), new Data.Space(new String[] {"S", f[0], f[4], f[5], "", "unfortified"}));
    }
  }

  static boolean isCard(int n) { return CARDS.containsKey(n); }

  static List<Integer> active() {
    final List<Integer> out = new ArrayList<>();
    for (String s : Engine.prop("ForeignWars").split(",")) if (!s.isEmpty()) out.add(Integer.parseInt(s));
    return out;
  }

  static Integer byName(String name) {
    for (Map.Entry<Integer, String[]> e : CARDS.entrySet()) if (e.getValue()[0].equals(name)) return e.getKey();
    return null;
  }

  /** The spot of a foreign war in play, by the card's title, or null. */
  static Data.Space spot(String name) {
    final Integer n = byName(name);
    return n != null && active().contains(n) ? SPOTS.get(n) : null;
  }

  static boolean isSpot(Data.Space s) { return SPOTS.containsValue(s); }

  static String power(int n) { return CARDS.get(n)[1]; }

  static int need(int n) { return Integer.parseInt(CARDS.get(n)[2]); }

  /** The power's own land units and leaders on the card. */
  static List<GamePiece> force(int n) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : Religion.at(SPOTS.get(n))) {
      if (Land.isLeader(g) || Land.isUnit(g) && Engine.name(g).startsWith(power(n) + " ")) out.add(g);
    }
    return out;
  }

  static List<GamePiece> foes(int n) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : Religion.at(SPOTS.get(n))) if (Land.isUnit(g) && !Engine.name(g).startsWith(power(n) + " ")) out.add(g);
    return out;
  }

  static int strength(int n) { return Land.units(force(n)); }

  /** The power's foreign war still short of the card's number of units, or null: its new land units go there. */
  static Integer shortOf(String pw) {
    for (int n : active()) if (power(n).equals(pw) && strength(n) < need(n)) return n;
    return null;
  }

  // ------------------------------------------------------------------ the event

  static Command start(int n, String player) {
    final String[] f = CARDS.get(n);
    final Data.Space s = SPOTS.get(n);
    Command c = Engine.set("ForeignWars", join(active(), n, true));
    final GamePiece card = Engine.findCard(n);
    if (card != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(card, new Point(s.x, s.y - 170)));
    final boolean orig = Cards.originalEdition();
    final int foes = foreign(n);
    c = c.append(Diplo.units("Independent regular", foes, s));
    if (orig) {   // the 2010 cards: one foreign unit fewer, no -1 Card marker and no War Winner VP (original 21.7)
      c = c.append(Setup.say(f[0] + ": " + Data.the(f[1]) + " fights a foreign war against " + foes + " " + f[6] + " (original 21.7). It moves " + f[2]
                             + " land units there (and may add one army leader)."));
    }
    else {
      final GamePiece minus = Religion.clone("-1 Card");
      if (minus != null) c = c.append(Engine.map("Power Cards").placeOrMerge(minus, minusPoint(f[1])));
      c = c.append(Setup.say(f[0] + ": " + Data.the(f[1]) + " fights a foreign war against " + foes + " " + f[6] + " (21.7). It moves " + f[2]
                             + " land units there (and may add one army leader), has a -1 Card marker until the war ends, and gains"
                             + " 1 War Winner VP when it does."));
    }
    if (n == 93 && ("France".equals(player) || "Hapsburg".equals(player)) && !irishGifts(player).isEmpty()) {
      return c.append(Events.set("irish", player, "1", String.valueOf(n)))
              .append(Setup.say("Revolt in Ireland: " + player + " may remove 1 of its land units from the map to make the Irish " + (foes + 1) + " (card 93)."));
    }
    c = c.append(next(n));
    if (strength(n) < need(n) && !unitChoices(n).isEmpty()) {
      c = c.append(Setup.say("How: " + Data.the(f[1]) + " right-clicks one of its land units and chooses how many to send from"
                             + " its space (or uses the \u201cYour choice\u201d window) (21.7)."));
    }
    return c;
  }

  /** The foreign army at the start: the card's number; one fewer on the 2010 cards (Egypt 2, Ireland 2, Persia 3). */
  static int foreign(int n) { return Integer.parseInt(CARDS.get(n)[3]) - (Cards.originalEdition() ? 1 : 0); }

  static Point minusPoint(String pw) {
    final int[] at = Setup.region("Power Cards", pw + " -1 Card");
    if (at != null) return new Point(at[0], at[1]);
    return "Ottoman".equals(pw) ? new Point(760, 300) : new Point(0, 0);
  }

  /** Units the war's power must still move: the unit step, then the leader step, then done. */
  static Command next(int n) {
    final int left = need(n) - strength(n);
    if (left > 0 && !unitChoices(n).isEmpty()) return Events.set("fwunits", power(n), String.valueOf(left), String.valueOf(n));
    if (!leaders(n).isEmpty() && force(n).stream().noneMatch(Land::isLeader)) return Events.set("fwleader", power(n), "1", String.valueOf(n));
    return Events.done();
  }

  /** "space|type" of the power's own land units on the map, not in a space under siege (21.7). */
  static List<String> unitChoices(int n) {
    final String pw = power(n);
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (Military.underSiege(s)) continue;
      for (String k : List.of("regular", "mercenary", "cavalry")) {
        for (GamePiece g : Religion.at(s)) if ((pw + " " + k).equals(type(g))) { out.add(s.name + "|" + pw + " " + k); break; }
      }
    }
    return out;
  }

  /** Units of a type in a space (counters' strengths added). */
  static int have(Data.Space s, String type) {
    int u = 0;
    if (s != null) for (GamePiece g : Religion.at(s)) if (type.equals(type(g))) u += Land.strength(g);
    return u;
  }

  static String type(GamePiece g) {
    final java.util.regex.Matcher m = Land.UNIT.matcher(Engine.name(g));
    return m.matches() ? m.group(1) + " " + m.group(2) : "";
  }

  /** The power's army leaders on the map, besieged or not (21.7). */
  static List<GamePiece> leaders(int n) {
    final List<GamePiece> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      for (GamePiece g : Religion.at(s)) {
        final Data.Leader l = Data.LEADERS.get(Engine.name(g));
        if (l != null && l.power.equals(power(n))) out.add(g);
      }
    }
    return out;
  }

  /** France or the Hapsburgs giving a unit to the Irish: "space|type" of their own land units on the map. */
  static List<String> irishGifts(String pw) {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      for (String k : List.of("regular", "mercenary", "cavalry")) {
        for (GamePiece g : Religion.at(s)) if ((pw + " " + k).equals(type(g))) { out.add(s.name + "|" + pw + " " + k); break; }
      }
    }
    return out;
  }

  /** One unit of a type comes off a space: the stack is made up again one smaller (5.2). */
  static Command takeOne(Data.Space s, String type) {
    final List<GamePiece> here = new ArrayList<>();
    for (GamePiece g : Religion.at(s)) if (type.equals(type(g))) here.add(g);
    return Land.rebuild(here, type, Land.units(here) - 1);
  }

  /** One unit of a type moves from a space to the card: a 1-unit counter itself, or the stack made up one smaller
   *  and a 1-unit counter on the card (the same units, so the counter mix is not consulted). */
  static Command moveOne(Data.Space s, String type, Data.Space to) {
    for (GamePiece g : Religion.at(s)) if (type.equals(type(g)) && Land.strength(g) == 1) return Land.place(g, to);
    final GamePiece one = Religion.clone(type + " (1)");
    final Command c = takeOne(s, type);
    return one == null ? c : c.append(Land.place(one, to));
  }

  static boolean isStep(String[] st) { return List.of("fwunits", "fwleader", "irish").contains(st[0]); }

  static String title(String[] st) {
    if (!isStep(st)) return null;
    final String card = CARDS.get(Integer.parseInt(st[3]))[0];
    switch (st[0]) {
      case "fwunits": return st[1] + ": " + card + ", " + st[2] + " more land unit" + ("1".equals(st[2]) ? "" : "s") + " to send";
      case "fwleader": return st[1] + ": " + card + ", send an army leader?";
      case "irish": return st[1] + ": " + card + ", give the Irish a unit?";
      default: return null;
    }
  }

  static boolean choices(String[] st, List<String[]> out) {
    if (!isStep(st)) return false;
    final int n = Integer.parseInt(st[3]);
    switch (st[0]) {
      case "fwunits": {
        // Mark, 2026-12-10 (moving units): send several of a space's units in one go, not one click each
        final int left = Integer.parseInt(st[2]);
        for (String k : unitChoices(n)) {
          final String[] f = k.split("\\|");
          final String kind = f[1].substring(f[1].indexOf(' ') + 1);
          out.add(new String[] {"1 " + kind + " from " + f[0], "estep", "unit", f[0], f[1]});
          final int most = Math.min(left, have(Data.SPACES.get(f[0]), f[1]));
          if (most > 1) out.add(new String[] {most + " " + ("regular".equals(kind) ? "regulars" : "mercenary".equals(kind) ? "mercenaries" : kind) + " from " + f[0], "estep", "unit", f[0], f[1], String.valueOf(most)});
        }
        return true;
      }
      case "fwleader":
        for (GamePiece g : leaders(n)) out.add(new String[] {Engine.name(g), "estep", "leader", Engine.name(g)});
        out.add(new String[] {"No leader", "estep", "none"});
        return true;
      case "irish":
        for (String k : irishGifts(st[1])) { final String[] f = k.split("\\|"); out.add(new String[] {"Remove 1 " + f[1].substring(f[1].indexOf(' ') + 1) + " from " + f[0], "estep", "unit", f[0], f[1]}); }
        out.add(new String[] {"No: the Irish stay at 3", "estep", "none"});
        return true;
      default: return false;
    }
  }

  static Command act(String[] st, String[] a) {
    if (!isStep(st)) return null;
    final int n = Integer.parseInt(st[3]);
    final String what = a.length > 0 ? a[0] : "";
    final Data.Space card = SPOTS.get(n);
    switch (st[0]) {
      case "fwunits": {
        if (!"unit".equals(what) || a.length < 3 || !unitChoices(n).contains(a[1] + "|" + a[2])) {
          return Engine.refuse("Choose one of " + Data.the(power(n)) + "'s land units in a space not under siege (21.7).");
        }
        final Data.Space s = Data.SPACES.get(a[1]);
        int k = 1;
        try { if (a.length > 3) k = Integer.parseInt(a[3]); } catch (NumberFormatException e) { k = 0; }
        if (k < 1 || k > Integer.parseInt(st[2]) || k > have(s, a[2])) return Engine.refuse("Send between 1 and " + Math.min(Integer.parseInt(st[2]), have(s, a[2])) + " of those units (21.7).");
        Command c = new NullCommand();
        for (int i = 0; i < k; i++) c = c.append(moveOne(s, a[2], card));
        c = c.append(Setup.say(CARDS.get(n)[0] + ": " + k + " " + a[2] + " leave" + (k == 1 ? "s " : " ") + s.name + " for the foreign war (21.7)."));
        return c.append(next(n));
      }
      case "fwleader": {
        if ("none".equals(what)) return Events.done().append(Setup.say(CARDS.get(n)[0] + ": no army leader goes (21.7)."));
        GamePiece l = null;
        for (GamePiece g : leaders(n)) if (a.length > 1 && a[1].equals(Engine.name(g))) l = g;
        if (!"leader".equals(what) || l == null) return Engine.refuse("Choose one of " + Data.the(power(n)) + "'s army leaders on the map, or none (21.7).");
        return Engine.map(Religion.EUROPE).placeOrMerge(l, new Point(card.x, card.y)).append(Events.done())
                     .append(Setup.say(CARDS.get(n)[0] + ": " + Engine.name(l) + " goes to the foreign war (21.7)."));
      }
      case "irish": {
        if ("none".equals(what)) return next(n).append(Setup.say("Revolt in Ireland: " + st[1] + " gives the Irish no unit (card 93)."));
        if (!"unit".equals(what) || a.length < 3 || !irishGifts(st[1]).contains(a[1] + "|" + a[2])) {
          return Engine.refuse("Choose one of your land units on the map, or none (card 93).");
        }
        final Data.Space s = Data.SPACES.get(a[1]);
        return takeOne(s, a[2]).append(Diplo.units("Independent regular", 1, card))
                 .append(Setup.say("Revolt in Ireland: " + st[1] + " removes 1 " + a[2] + " from " + s.name + "; the Irish are 4 (card 93)."))
                 .append(next(n));
      }
      default: return null;
    }
  }

  // ------------------------------------------------------------------ the fighting

  static String fightBlock(String pw, String name) {
    final Integer n = byName(name);
    if (n == null || !active().contains(n)) return name + " is not a foreign war in play (21.7).";
    if (!power(n).equals(pw)) return "Only " + Data.the(power(n)) + " fights " + name + " (21.7).";
    if (Land.units(force(n)) == 0) return Data.The(pw) + " has no land units on " + name + " to fight with (21.7).";
    return "";
  }

  /** One Fight Foreign War action (21.7): a field battle with no formation limit, no defender's die and no retreat. */
  static Command fight(String pw, String name, Random rng) { return fight(pw, name, rng, ""); }

  /** The battle "just like a field battle" (21.7), with the Combat cards declared (mods, see Combat): Arquebusiers,
   *  Field Artillery, Surprise Attack, Landsknechts and Swiss Mercenaries, and Janissaries after the rolls (14 step 7). */
  static Command fight(String pw, String name, Random rng, String mods) {
    final int n = byName(name);
    final String[] f = CARDS.get(n);
    final List<GamePiece> own = force(n), them = foes(n);
    int an = Land.units(own) + Land.bestBattle(own) + Combat.extra(mods, "A", pw, "field"), dn = Land.units(them);
    final boolean first = Combat.has(mods, "A", 29);
    int[] ar, dr;
    int ah, dh, early = 0;
    Command c = new NullCommand();
    final String[] pre = Combat.takePreset();
    if (pre != null) {
      ar = Combat.ints(pre[0]); dr = Combat.ints(pre[1]);
      ah = Debate.hits(ar); dh = Debate.hits(dr);
      an = ar.length; dn = dr.length;
      if (first) early = ah;
    }
    else {
      ar = Religion.roll(rng, an, f[0] + ", " + pw);
      ah = Debate.hits(ar);
      if (first) {   // Surprise Attack (29): the foreign units count their dice after the hits
        early = ah;
        dn = Math.max(0, dn - Math.min(ah, dn));
      }
      dr = Religion.roll(rng, dn, f[0] + ", the " + f[6]);
      dh = Debate.hits(dr);
      if (Combat.janissaries(pw, java.util.Set.of("Independent"), mods)) {
        return Combat.janissaryWindow("foreign", pw, name, "", mods, ar, dr, 0, 0, f[0] + " (21.7): " + Data.the(pw) + " rolls " + an + " dice "
                                      + Arrays.toString(ar) + ", " + ah + " hits; the " + f[6] + " roll " + dn + " dice " + Arrays.toString(dr) + ", " + dh + " hits.");
      }
    }
    if (first) c = c.append(Setup.say("Surprise Attack: " + Data.the(pw) + " rolls first, " + ar.length + " dice " + Arrays.toString(ar) + ", " + ah + " hits.")).append(Land.lose(them, Math.min(ah, Land.units(them)), "Independent"));
    if (pre != null && Combat.has(mods, "A", 1)) { final int[] x = Religion.roll(rng, 5, "Janissaries, " + f[0]); ar = Combat.concat(ar, x); ah += Debate.hits(x); an += 5; }
    c = c.append(Setup.say(f[0] + " (21.7): " + Data.the(pw) + " rolls " + an + (an == 1 ? " die " : " dice ") + Arrays.toString(ar) + ", " + ah
                          + (ah == 1 ? " hit" : " hits") + "; the " + f[6] + " roll " + dn + (dn == 1 ? " die " : " dice ") + Arrays.toString(dr)
                          + ", " + dh + (dh == 1 ? " hit." : " hits.")));
    final List<GamePiece> ownNow = force(n), themNow = foes(n);
    int al = Math.min(dh, Land.units(ownNow)), dl = Math.min(ah - early, Land.units(themNow));
    // 14 step 9: both sides wiped out, the side that rolled more dice keeps 1; with no defender (21.7), equal dice keep none
    if (!first && al == Land.units(ownNow) && dl == Land.units(themNow) && al > 0 && dl > 0 && an != dn) { if (an > dn) al--; else dl--; }
    c = c.append(Land.lose(ownNow, al, pw)).append(Land.lose(themNow, dl, "Independent"));
    if (Land.units(foes(n)) > 0) return c.append(Setup.say("The foreign war goes on: another Fight Foreign War action later (21.7)."));
    return c.append(end(n));
  }

  /** The war is won: the survivors home, the -1 Card marker off, 1 War Winner VP, the card to the discards (21.7). */
  static Command end(int n) {
    final String[] f = CARDS.get(n);
    final String pw = f[1];
    Command c = Engine.set("ForeignWars", join(active(), n, false));
    final Data.Space home = home(pw);
    for (GamePiece g : force(n)) if (home != null) c = c.append(Land.place(g, home));
    for (GamePiece g : Engine.pieces(Engine.map("Power Cards"))) {
      if ("-1 Card".equals(Engine.name(g)) && Engine.near(g, pw)) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); break; }
    }
    final boolean orig = Cards.originalEdition();   // no War Winner VP on the 2010 cards
    final GamePiece ww = orig ? null : Religion.clone("War Winner 1 VP");
    final int[] at = Setup.region("Power Cards", Diplo.adj(pw) + " Bonus VP: " + pw);
    if (ww != null && at != null) c = c.append(Engine.map("Power Cards").placeOrMerge(ww, new Point(at[0], at[1])));
    final GamePiece card = Engine.findCard(n);
    final DrawPile d = DrawPile.findDrawPile("Discard Pile");
    if (card != null && d != null) c = c.append(Cards.toPile(card, d));
    if (orig) return c.append(Setup.say(f[0] + " is over: " + Data.the(pw) + "'s units there go to " + (home == null ? "its home spaces" : home.name) + " (original 21.7)."));
    return c.append(Setup.say(f[0] + " is over: " + Data.the(pw) + " wins 1 War Winner VP; its -1 Card marker comes off and its units there go to "
                              + (home == null ? "its home spaces" : home.name) + " (21.7)."));
  }

  /** The capital, or another friendly home key if enemy units hold it (21.7). */
  static Data.Space home(String pw) {
    Data.Space other = null;
    for (Data.Space s : Data.SPACES.values()) {
      if (!pw.equals(s.home) || !s.key() || !pw.equals(Engine.control(s))) continue;
      boolean enemy = false;
      for (String o : Land.powersIn(s, null)) if (Land.atWar(pw, o)) enemy = true;
      if (enemy) continue;
      if ("capital".equals(s.type)) return s;
      if (other == null) other = s;
    }
    return other;
  }

  static String join(List<Integer> l, int n, boolean add) {
    final List<String> out = new ArrayList<>();
    for (int x : l) if (x != n) out.add(String.valueOf(x));
    if (add) out.add(String.valueOf(n));
    return String.join(",", out);
  }
}
