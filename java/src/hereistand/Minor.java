// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Minor powers (22): activation (22.2) and deactivation (22.4), for the Diplomatic cards that call for them.
 * A minor power is active when an Allied marker joins it to a major power on the Diplomatic Status Display.
 */
final class Minor {
  private Minor() { }

  static final List<String> MINORS = List.of("Genoa", "Hungary", "Scotland", "Venice");

  /** The major power this minor is allied to, or "" when inactive. */
  static String ally(String minor) {
    for (String pw : Land.ORDER) if (Land.status("Allied", pw, minor)) return pw;
    if ("Hungary".equals(minor) && Engine.twoPlayer()) return "Hapsburg";   // Two-Player set-up: Hungary starts a Hapsburg ally
    return "";
  }

  /** 22.2 Minor Power Activation Table. */
  static boolean mayActivate(String major, String minor) {
    switch (minor) {
      case "Genoa": return List.of("France", "Hapsburg", "Papacy").contains(major);
      case "Hungary": return "Hapsburg".equals(major);
      case "Scotland": return List.of("England", "France").contains(major);
      case "Venice": return List.of("France", "Hapsburg", "Papacy").contains(major);
      default: return false;
    }
  }

  /** 22.2 steps 1, 3, 4 and 5. Step 2 (declarations of war) does not apply in the Two-Player Variant, where only the
   *  Diplomatic cards make war (Two-Player 7). */
  static Command activate(String minor, String major, String why) {
    // 22.2 step 2 (six-power): the powers at war with the minor may declare war on the major at no cost
    final List<String> may = new ArrayList<>();
    if (!Engine.twoPlayer()) {
      for (String p : Land.ORDER) {
        if (p.equals(major) || !Land.atWar(p, minor) || Land.atWar(p, major)) continue;
        if (!Segments.dowBlock(p, major, false).isEmpty()) continue;
        may.add(p);
      }
    }
    Command c = activate0(minor, major, why);
    if (may.isEmpty()) return c;
    return c.append(Engine.set("MinorWar", minor + "|" + major + "|" + String.join(",", may)))
            .append(Setup.say(Data.The(may.get(0)) + ", at war with " + minor + ", may declare war on " + Data.the(major) + " at no cost; if not, its units in "
                              + minor + "'s spaces are displaced (22.2 step 2)."));
  }

  /** act("minorwar", "yes"|"no"): the first power waiting answers 22.2 step 2. */
  static Command minorWar(String[] a) {
    final String p = Engine.prop("MinorWar");
    if (p.isEmpty()) return Engine.refuse("No power is deciding on war after an activation (22.2).");
    final String[] f = p.split("\\|", -1);
    final List<String> may = new ArrayList<>(List.of(f[2].split(",")));
    final String pw = may.remove(0);
    if (!Engine.mayAct(pw)) return Engine.refuse(Data.The(pw) + " decides (22.2 step 2).");
    Command c = Engine.set("MinorWar", may.isEmpty() ? "" : f[0] + "|" + f[1] + "|" + String.join(",", may));
    if (a.length > 0 && "yes".equals(a[0])) {
      c = c.append(Diplo.warMarker(pw, f[1])).append(Setup.say(Data.The(pw) + " declares war on " + Data.the(f[1]) + " at no cost (22.2 step 2)."));
      if ("Action".equals(Engine.phase())) c = c.append(Naval.atWar(pw, f[1]));
    }
    else {
      c = c.append(Setup.say(Data.The(pw) + " does not declare war on the " + f[1] + ": its units in " + f[0] + "'s spaces are displaced (22.2 step 2, 12.5)."));
      for (Data.Space s : Data.SPACES.values()) {
        if (!f[0].equals(s.home)) continue;
        for (GamePiece g : forces(s)) if (pw.equals(unitPower(g))) c = c.append(displace(g, s, pw));
      }
    }
    if (!may.isEmpty()) c = c.append(Setup.say(Data.The(may.get(0)) + " may also declare war on " + Data.the(f[1]) + " (22.2 step 2)."));
    return c;
  }

  static List<String[]> minorWarChoices() {
    final List<String[]> out = new ArrayList<>();
    final String p = Engine.prop("MinorWar");
    if (p.isEmpty()) return out;
    final String[] f = p.split("\\|", -1);
    final String pw = f[2].split(",")[0];
    if (!Engine.mayAct(pw)) return out;
    out.add(new String[] {"Declare war on " + Data.the(f[1]) + " at no cost", "minorwar", "yes"});
    out.add(new String[] {"Don't: units in " + f[0] + "'s spaces are displaced", "minorwar", "no"});
    return out;
  }

  // ------------------------------------------------------------------ the defeat of Hungary-Bohemia (22.5)

  static final List<String> HUNGARIAN_KEYS = List.of("Belgrade", "Buda", "Prague");

  /** After an assault or field battle: has the Ottoman won its war with Hungary-Bohemia? (22.5) */
  static Command hungaryCheck() {
    if (Engine.twoPlayer() || "true".equals(Engine.prop("HungaryDefeated"))) return new NullCommand();
    // 1532 and Tournament start after Mohacs (1526): Hungary-Bohemia is already a Hapsburg ally for good, the Ottoman
    // holds Buda; 22.5 can't happen again (Hungary review, 2026-12-13)
    final String sk = Engine.prop("ScenarioKey");
    if (sk.startsWith("1532") || sk.startsWith("Tournament")) return new NullCommand();
    int keys = 0;
    for (String k : HUNGARIAN_KEYS) if ("Ottoman".equals(Engine.control(Data.SPACES.get(k)))) keys++;
    int regs = 0;
    for (Data.Space s : Data.SPACES.values()) for (GamePiece g : Land.army(s, null, null)) if (Engine.name(g).startsWith("Hungary regular")) regs += Land.strength(g);
    final boolean married = "Hapsburg".equals(ally("Hungary"));
    if (!(married ? keys >= 2 : keys >= 1 && regs <= 4)) return new NullCommand();
    Command c = Engine.set("HungaryDefeated", "true")
                      .append(Setup.say("The Ottoman defeats Hungary-Bohemia (22.5): " + (married ? "it controls two Hungarian home keys" : "it controls a Hungarian home key and 4 or fewer Hungarian regulars remain") + "."));
    if (Land.allied("Ottoman", "Hapsburg")) c = c.append(unally("Ottoman", "Hapsburg"));
    if (!Land.atWar("Ottoman", "Hapsburg")) {
      c = c.append(Diplo.warMarker("Ottoman", "Hapsburg")).append(Setup.say("The Hapsburgs must intervene: the Ottoman and the Hapsburgs are at war (22.5)."));
      if ("Action".equals(Engine.phase())) c = c.append(Naval.atWar("Hapsburg", "Ottoman"));
    }
    // Hungarian units under siege are eliminated (22.5), anywhere on the map. Done before the activation below: once
    // Hungary is a Hapsburg ally its units count as Hapsburg ones and no longer match the "besieged: Hungary" entry.
    // Married (Diplomatic Marriage): Hungary is already a Hapsburg ally, so its besieged units sit under the Hapsburg entry.
    final List<String> unbesieged = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      final String under = Land.besieged(s.name, "Hungary") ? "Hungary" : married && Land.besieged(s.name, "Hapsburg") ? "Hapsburg" : "";
      final List<GamePiece> inside = new ArrayList<>(), outside = new ArrayList<>();
      for (GamePiece g : Religion.at(s)) if (Engine.name(g).startsWith("Hungary ") && Land.isUnit(g)) (under.isEmpty() ? outside : inside).add(g);
      if (!outside.isEmpty()) unbesieged.add(s.name);
      if (under.isEmpty()) continue;
      if (!inside.isEmpty()) {
        c = c.append(Setup.say("The Hungarian units besieged in " + s.name + " are eliminated (22.5).")).append(Land.lose(inside, Land.units(inside), "Hungary"));
      }
      // the siege ends too (Mark: Treachery! offered Buda), unless Hapsburg units are still inside
      if ("Hungary".equals(under) || Land.units(Land.army(s, "Hapsburg", true)) == 0) c = c.append(Land.setBesieged(s.name, under, false)).append(Land.clearSiege(s.name));
    }
    // all Hungarian home spaces with Ottoman land units come under Ottoman control, keys under siege too (22.5)
    for (Data.Space s : Data.SPACES.values()) {
      if (!"Hungary".equals(s.home)) continue;
      boolean ottoman = false;
      for (GamePiece g : Land.army(s, "Ottoman", null)) if (Land.isUnit(g)) ottoman = true;
      if (ottoman && !"Ottoman".equals(Engine.control(s))) c = c.append(Land.control("Ottoman", s, false, "22.5"));
    }
    if (!married) c = c.append(activate0("Hungary", "Hapsburg", "Hungary's defeat"));
    c = c.append(Setup.say("Hungary-Bohemia stays a Hapsburg ally for the rest of the game (22.5)."));
    if (!unbesieged.isEmpty()) c = c.append(Setup.say("The Hungarian units not under siege (" + String.join(", ", unbesieged) + ") stay and are run by the Hapsburgs (22.5, 22.3)."));
    final GamePiece ww = Religion.clone("War Winner 2 VP");
    final int[] at = Setup.region("Power Cards", "Ottoman Bonus VP: Ottoman");
    if (ww != null && at != null) c = c.append(Engine.map("Power Cards").placeOrMerge(ww, new Point(at[0], at[1])));
    return c.append(Setup.say("The Ottoman gains 2 VP as War Winner against Hungary (22.5)."));
  }

  /** The Allied marker between two powers comes off. */
  static Command unally(String a, String b) {
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if (!"Allied".equals(Engine.name(g))) continue;
      final String loc = String.valueOf(g.getProperty("LocationName"));
      if (loc.contains(Diplo.PAIR_NAME.get(a)) && loc.contains(Diplo.PAIR_NAME.get(b))) { final Command r = new RemovePiece(g); r.execute(); return r; }
    }
    return new NullCommand();
  }

  static Command activate0(String minor, String major, String why) {
    Command c = Setup.say(minor + " becomes " + Diplo.anAlly(major) + " (" + why + ", 22.2).");
    c = c.append(marker("Allied", major, minor));
    for (Data.Space s : Data.SPACES.values()) {
      if (!minor.equals(Engine.control(s))) continue;
      final GamePiece m = Religion.clone(major + (s.key() ? " key control" : " control"));
      if (m != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(m, new Point(s.x, s.y)));
    }
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if (!"At War".equals(Engine.name(g))) continue;
      final String loc = String.valueOf(g.getProperty("LocationName"));
      if (loc.endsWith(" and " + minor) || loc.startsWith(minor + " and ")) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    }
    return c;
  }

  /** 22.4: the Allied marker goes; the ally's control markers leave the minor's home spaces; other powers' units there
   *  are displaced (12.5); the minor's land units go to its nearest fortified home space, its squadrons to a home port. */
  static Command deactivate(String minor, String why) {
    final String was = ally(minor);
    Command c = Setup.say(minor + " is no longer " + (was.isEmpty() ? "active" : Diplo.anAlly(was))
                          + " (" + why + ", 22.4).");
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if (!"Allied".equals(Engine.name(g))) continue;
      final String loc = String.valueOf(g.getProperty("LocationName"));
      if (loc.endsWith(" and " + minor) || loc.endsWith(" and the " + minor)) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    }
    final List<Data.Space> cleared = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (!minor.equals(s.home)) continue;
      for (GamePiece g : Religion.at(s)) {
        if (Engine.name(g).endsWith(" control") && !Engine.name(g).startsWith(minor)) {
          final Command r = new RemovePiece(g);
          r.execute();
          c = c.append(r);
          if (!cleared.contains(s)) cleared.add(s);
        }
      }
    }
    for (Data.Space s : cleared) {
      for (GamePiece g : forces(s)) {
        final String pw = unitPower(g);
        if (pw.isEmpty() || minor.equals(pw)) continue;
        c = c.append(displace(g, s, pw));
      }
    }
    for (Data.Space s : Data.SPACES.values()) {
      for (GamePiece g : forces(s)) {
        if (!minor.equals(unitPower(g))) continue;
        final boolean naval = Engine.name(g).endsWith(" squadron");
        if (minor.equals(s.home) && (!naval || !s.seas.isEmpty())) continue;
        final Data.Space to = nearest(s, o -> minor.equals(o.home) && minor.equals(Engine.control(o)) && (naval ? !o.seas.isEmpty() : o.fortified()));
        final Data.Space to2 = to != null || naval ? to : nearest(s, o -> minor.equals(o.home) && minor.equals(Engine.control(o)));
        if (to2 == null) {
          final Command r = new RemovePiece(g);
          r.execute();
          c = c.append(r).append(Setup.say(Engine.name(g) + " in " + s.name + " is eliminated: no home space to return to (22.4)."));
        }
        else c = c.append(Land.place(g, to2)).append(Setup.say(Engine.name(g) + " returns from " + s.name + " to " + to2.name + " (22.4)."));
      }
    }
    return c;
  }

  /** Land units, leaders and squadrons in a space. */
  static List<GamePiece> forces(Data.Space s) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : Religion.at(s)) if (Land.isUnit(g) || Land.isLeader(g) || Engine.name(g).endsWith(" squadron")) out.add(g);
    return out;
  }

  /** The power a unit, leader or squadron belongs to, as printed (not its ally), or "". */
  static String unitPower(GamePiece g) {
    final String n = Engine.name(g);
    if (Land.isUnit(g)) return Land.UNIT.matcher(n).replaceAll("$1");
    if (n.endsWith(" squadron")) return n.substring(0, n.length() - " squadron".length());
    final Data.Leader l = Data.LEADERS.get(n);
    return l == null ? "" : l.power;
  }

  /** 12.5: land units and leaders to the nearest friendly fortified space, squadrons to the nearest friendly port. */
  static Command displace(GamePiece g, Data.Space from, String pw) {
    final String owner = Land.isUnit(g) ? Land.owner(g) : pw;
    final boolean naval = Engine.name(g).endsWith(" squadron");
    // 12.5: the nearest fortified space (port, for ships) controlled by their own power, not an ally's, counting sea
    // zones as spaces (Mark, 2026-12-13: an Ottoman regular went from Ravenna to French Milan)
    final Data.Space to = nearestBySea(from, o -> o != from && owner.equals(Engine.control(o))
                                                   && (naval ? !o.seas.isEmpty() : o.fortified()));
    if (to == null) {
      final Command r = new RemovePiece(g);
      r.execute();
      return r.append(Setup.say(Engine.name(g) + " in " + from.name + " has nowhere to go and is eliminated (12.5)."));
    }
    return Land.place(g, to).append(Setup.say(Engine.name(g) + " is displaced from " + from.name + " to " + to.name + " (12.5)."));
  }

  /** The nearest space meeting the test, counting sea zones as spaces on the way (12.5); ties: the first found. */
  static Data.Space nearestBySea(Data.Space from, Predicate<Data.Space> ok) {
    final Map<String, List<Data.Space>> ports = new java.util.HashMap<>();
    for (Data.Space p : Data.SPACES.values()) for (String z : p.seas) ports.computeIfAbsent(z, k -> new ArrayList<>()).add(p);
    final Set<String> seen = new LinkedHashSet<>();
    final ArrayDeque<String> q = new ArrayDeque<>();   // "L:space" or "S:sea zone"
    q.add("L:" + from.name);
    seen.add("L:" + from.name);
    while (!q.isEmpty()) {
      final String k = q.poll();
      final List<String> next = new ArrayList<>();
      if (k.startsWith("L:")) {
        final Data.Space s = Data.SPACES.get(k.substring(2));
        if (s == null) continue;
        if (ok.test(s)) return s;
        for (String n : s.adjacent) next.add("L:" + n);
        for (String n : s.passes) next.add("L:" + n);
        for (String z : s.seas) next.add("S:" + z);
      }
      else {
        final String z = k.substring(2);
        for (String n : Data.SEA_ADJ.getOrDefault(z, Set.of())) next.add("S:" + n);
        for (Data.Space p : ports.getOrDefault(z, List.of())) next.add("L:" + p.name);
      }
      for (String n : next) if (seen.add(n)) q.add(n);
    }
    return null;
  }

  /** The nearest space, by connections, meeting the test (ties: the first found). */
  static Data.Space nearest(Data.Space from, Predicate<Data.Space> ok) {
    final Set<String> seen = new LinkedHashSet<>();
    final ArrayDeque<Data.Space> q = new ArrayDeque<>();
    q.add(from);
    seen.add(from.name);
    while (!q.isEmpty()) {
      final Data.Space s = q.poll();
      if (ok.test(s)) return s;
      for (String n : s.adjacent) {
        if (seen.add(n) && Data.SPACES.get(n) != null) q.add(Data.SPACES.get(n));
      }
    }
    return null;
  }

  /** An Allied (or At War) marker on the box of these two powers on the Diplomatic Status Display. */
  static Command marker(String kind, String a, String b) {
    final String[] ab = Diplo.PAIR_ORDER.indexOf(a) <= Diplo.PAIR_ORDER.indexOf(b) ? new String[] {a, b} : new String[] {b, a};
    int[] at = Setup.region(Religion.EUROPE, Diplo.PAIR_NAME.get(ab[0]) + " and " + Diplo.PAIR_NAME.get(ab[1]));
    if (at == null) at = Setup.region(Religion.EUROPE, Diplo.PAIR_NAME.get(ab[0]) + " and the " + Diplo.PAIR_NAME.get(ab[1]));
    final GamePiece m = Religion.clone(kind);
    return at == null || m == null ? new NullCommand() : Engine.map(Religion.EUROPE).placeOrMerge(m, new Point(at[0], at[1]));
  }
}
