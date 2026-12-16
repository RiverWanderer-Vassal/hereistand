// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Piracy (16.4): the Ottoman's corsairs in a sea zone, 2 CP, against a major power with a port on the zone; once a
 * zone a turn, four a turn. The target and the Ottoman's enemies roll against the corsairs; the corsairs left roll for
 * piracy; for each hit the target eliminates a squadron in or next to the zone, lets the Ottoman draw a card from its
 * hand, or gives 1 Piracy VP (10 at most), dividing the hits as equally as it can among the awards possible.
 * Global properties: PiracyZones (zones pirated this turn), PiracyVP, Piracy "target|zone|hits left|squadrons,cards,VP given".
 */
final class Piracy {
  private Piracy() { }

  static final String ACTION = "Initiate piracy in sea zone";

  static List<String> zones() {
    final String p = Engine.prop("PiracyZones");
    return p.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(p.split(",")));
  }

  static List<GamePiece> corsairs(String zone) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : Naval.at(zone)) if ("Ottoman corsair".equals(Engine.name(g))) out.add(g);
    return out;
  }

  /** The target's ports on the zone. */
  static List<Data.Space> ports(String target, String zone) {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if (s.seas.contains(zone) && target.equals(Engine.control(s))) out.add(s);
    return out;
  }

  static List<String> targets(String zone) {
    final List<String> out = new ArrayList<>();
    for (String t : Land.ORDER) if (!"Ottoman".equals(t) && !"Protestant".equals(t) && !ports(t, zone).isEmpty()) out.add(t);
    return out;
  }

  static String block(String pw, String zone, String target) {
    if (!"Ottoman".equals(pw)) return "Only the Ottoman initiates piracy (16.4).";
    if (!Engine.prop("FoulWeather").isEmpty()) return "Foul Weather: no piracy this impulse (card 31).";
    if (!Data.SEAS.containsKey(zone)) return "Name a sea zone (16.4).";
    if (corsairs(zone).isEmpty()) return "The Ottoman has no corsairs in " + zone + " (16.4).";
    if (zones().contains(zone)) return "Piracy was already initiated in " + zone + " this turn (16.4).";
    if (zones().size() >= 4 && !Cards.originalEdition()) return "Four piracy actions a turn at most (16.4).";   // no such limit in 2010
    if (!targets(zone).contains(target)) return target + " controls no port on " + zone + " (16.4).";
    if (Engine.samePlayer(pw, target)) return "One player holds the Ottoman and " + Data.the(target) + ": no piracy against it (Scenario Book, Controlling 2 Powers).";
    return "";
  }

  /** Step 2: the target's dice against the corsairs, with what gives them. */
  static int defence(String target, String zone, List<String> why) {
    int n = 0;
    for (GamePiece g : Naval.at(zone)) if (Engine.name(g).endsWith(" squadron") && target.equals(Naval.owner(g))) { n += 2; why.add("2 for a squadron in " + zone); }
    for (String loc : Naval.adjacent(zone)) {
      for (GamePiece g : Naval.at(loc)) {
        if (!Engine.name(g).endsWith(" squadron")) continue;
        final String o = Naval.owner(g);
        if (target.equals(o) || Land.atWar("Ottoman", o)) { n++; why.add("1 for a " + Diplo.adj(o) + " squadron in " + loc); }
      }
    }
    for (Data.Space s : Data.SPACES.values()) {
      if (!"fortress".equals(s.type) || !s.seas.contains(zone) || Land.unrest(s) || Military.underSiege(s)) continue;
      final String c = Engine.control(s);
      final boolean knights = "Independent".equals(c);   // reading: an independent fortress (Rhodes) is the Knights of St. John's
      if (target.equals(c) || knights || Land.atWar("Ottoman", c)) { n++; why.add("1 for the fortress of " + s.name + (knights ? " (Knights of St. John)" : "")); }
    }
    return n;
  }

  static Command initiate(String pw, String arg, Random rng) {
    final String[] f = arg.split(">", -1);
    final String zone = f[0], target = f.length > 1 ? f[1] : "";
    Command c = Engine.set("PiracyZones", String.join(",", add(zones(), zone)));
    final GamePiece m = Religion.clone("Piracy");
    if (m != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(m, markPoint(zone)));   // beside the ships, seen (16.4 step 1)
    c = c.append(Setup.say("The Ottoman corsairs in " + zone + " turn to piracy against the " + target + " (16.4 step 1)."));
    final List<String> why = new ArrayList<>();
    final int dd = defence(target, zone, why);
    final List<GamePiece> cors = corsairs(zone);
    if (dd > 0) {
      final int[] r = Religion.roll(rng, dd, "piracy defence");
      final int h = Math.min(Debate.hits(r), cors.size());
      c = c.append(Setup.say(Data.The(target) + " rolls " + dd + " dice against the pirates (" + String.join(", ", why) + "): " + Arrays.toString(r)
                             + ", " + Debate.hits(r) + " hit" + (Debate.hits(r) == 1 ? "" : "s") + " (16.4 steps 2 and 3).")).append(Luck.hits(target, r));
      if (h > 0) c = c.append(Naval.lose(new ArrayList<>(cors.subList(0, h)), "Ottoman", Naval.at(zone)));
    }
    else c = c.append(Setup.say(Data.The(target) + " has no dice against the pirates (16.4 step 2)."));
    final int left = corsairs(zone).size();
    if (left == 0) return c.append(Setup.say("No corsairs are left: no piracy roll (16.4 step 4)."));
    final int base = left == 1 || ports(target, zone).size() == 1 ? 1 : 2;
    int od = base;
    String lead = "";
    for (GamePiece g : Naval.at(zone)) {
      final int[] l = Naval.LEADERS.get(Engine.name(g));
      if (l != null && "Ottoman".equals(Naval.owner(g)) && l[1] > 0) { od += l[1]; lead += ", +" + l[1] + " for " + Engine.name(g); }
    }
    final int[] r = Religion.roll(rng, od, "piracy");
    final int h = Debate.hits(r);
    c = c.append(Setup.say("The Ottoman rolls " + od + " piracy dice (" + base + " base" + lead
                           + "): " + Arrays.toString(r) + ", " + h + " hit" + (h == 1 ? "" : "s") + " (16.4 steps 4 and 5).")).append(Luck.hits("Ottoman", r));
    if (h == 0) return c;
    if ("true".equals(Engine.prop("Julia")) && "Tyrrhenian Sea".equals(zone)) {   // Julia Gonzaga (card 84)
      c = c.append(Engine.set("Julia", "")).append(Events.vp("Ottoman", 1, "Julia Gonzaga, card 84"));
    }
    c = c.append(Engine.set("Piracy", String.join("|", target, zone, String.valueOf(h), "0,0,0")));
    return c.append(next());
  }

  static List<String> add(List<String> l, String s) { l.add(s); return l; }

  /** The Piracy marker's place in a sea zone: beside the ships, not under them (Mark, 2026-12-16). */
  static java.awt.Point markPoint(String zone) {
    final int[] m = Data.SEA_MARK.get(zone);
    return m != null ? new java.awt.Point(m[0], m[1]) : Naval.point(zone);
  }

  static String[] pending() { final String p = Engine.prop("Piracy"); return p.isEmpty() ? null : p.split("\\|", -1); }

  /** The squadrons the target controls in or next to the zone. */
  static List<GamePiece> squadrons(String target, String zone) {
    final List<GamePiece> out = new ArrayList<>();
    final List<String> locs = new ArrayList<>(Naval.adjacent(zone));
    locs.add(0, zone);
    for (String loc : locs) for (GamePiece g : Naval.at(loc)) if (Engine.name(g).endsWith(" squadron") && target.equals(Naval.owner(g))) out.add(g);
    return out;
  }

  /** The awards allowed for the next hit: the possible ones given least so far (16.4 step 5). {label, choice}. */
  static List<String[]> choices() {
    final String[] p = pending();
    final List<String[]> out = new ArrayList<>();
    if (p == null) return out;
    final String target = p[0], zone = p[1];
    final int[] given = Arrays.stream(p[3].split(",")).mapToInt(Integer::parseInt).toArray();
    final Map<Integer, List<String[]>> by = new LinkedHashMap<>();
    for (GamePiece g : squadrons(target, zone)) by.computeIfAbsent(0, k -> new ArrayList<>()).add(new String[] {"Eliminate the " + Engine.name(g) + " in " + Naval.where(g), "squadron", g.getId()});
    if (!Events.drawable(target).isEmpty()) by.computeIfAbsent(1, k -> new ArrayList<>()).add(new String[] {"The Ottoman draws a card at random from " + Data.the(target) + "'s hand", "card"});
    if (Engine.intProp("PiracyVP", 0) < 10) by.computeIfAbsent(2, k -> new ArrayList<>()).add(new String[] {"The Ottoman gains 1 Piracy VP", "vp"});
    if (Cards.originalEdition()) { for (List<String[]> l : by.values()) out.addAll(l); return out; }   // 2010 16.4 step 5: any award for each hit
    int least = Integer.MAX_VALUE;
    for (int k : by.keySet()) least = Math.min(least, given[k]);
    for (Map.Entry<Integer, List<String[]>> e : by.entrySet()) if (given[e.getKey()] == least) out.addAll(e.getValue());
    return out;
  }

  /** Award the next hit, by itself when only one award is allowed. */
  static Command next() {
    final String[] p = pending();
    if (p == null) return new NullCommand();
    if (Integer.parseInt(p[2]) <= 0) return Engine.set("Piracy", "");
    final List<String[]> ch = choices();
    if (ch.isEmpty()) return Engine.set("Piracy", "").append(Setup.say(Data.The(p[0]) + " has nothing left to give for the other hits (16.4)."));
    if (ch.size() == 1) return award(ch.get(0), true);
    // said once a raid, not before every hit (Fable review L13)
    return "0,0,0".equals(p[3]) ? Setup.say(Data.The(p[0]) + " chooses what each of the " + p[2] + " piracy hits costs (16.4 step 5).") : new NullCommand();
  }

  static Command award(String[] ch, boolean only) {
    final String[] p = pending();
    final String target = p[0];
    final int[] given = Arrays.stream(p[3].split(",")).mapToInt(Integer::parseInt).toArray();
    Command c;
    switch (ch[1]) {
      case "squadron": {
        GamePiece g = null;
        for (GamePiece s : squadrons(target, p[1])) if (s.getId().equals(ch[2])) g = s;
        c = Naval.lose(new ArrayList<>(List.of(g)), target, List.of());
        given[0]++;
        break;
      }
      case "card": c = Segments.draw(target, "Ottoman", "Piracy (16.4)"); given[1]++; break;
      default: {
        final int vp = Engine.intProp("PiracyVP", 0) + 1;
        c = Engine.set("PiracyVP", String.valueOf(vp)).append(Setup.say("The Ottoman gains 1 Piracy VP (" + vp + " in all; 16.4)."));
        c = c.append(track(vp));
        given[2]++;
      }
    }
    c = c.append(Engine.set("Piracy", String.join("|", p[0], p[1], String.valueOf(Integer.parseInt(p[2]) - 1),
                                                  given[0] + "," + given[1] + "," + given[2])));
    return c.append(next());
  }

  /** The Piracy VP marker on the Ottoman power card. */
  static Command track(int vp) {
    final int[] at = Setup.region("Power Cards", "Ottoman Piracy: " + vp + "P");
    for (GamePiece g : Engine.pieces(Engine.map("Power Cards"))) {
      if ("Piracy VP".equals(Engine.name(g)) && at != null) return Engine.map("Power Cards").placeOrMerge(g, new Point(at[0], at[1]));
    }
    return new NullCommand();
  }

  /** act("piracy", choice[, piece id]): the target's award for a hit. */
  static Command act(String[] a) {
    final String[] p = pending();
    if (p == null) return Engine.refuse("No piracy hits wait for an award (16.4).");
    if (!Engine.mayAct(p[0])) return Engine.refuse(Data.The(p[0]) + " chooses (16.4 step 5).");
    for (String[] ch : choices()) {
      if (a.length > 0 && ch[1].equals(a[0]) && (ch.length < 3 || (a.length > 1 && ch[2].equals(a[1])))) return award(ch, false);
    }
    return Engine.refuse("That award isn't allowed now: the hits are divided as equally as possible among the awards possible (16.4 step 5).");
  }

  /** Winter (19.6): the Piracy markers come off. */
  static Command winter() {
    Command c = Engine.set("PiracyZones", "");
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) if ("Piracy".equals(Engine.name(g))) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    return c;
  }
}
