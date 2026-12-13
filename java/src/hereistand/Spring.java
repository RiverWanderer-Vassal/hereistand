// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Spring Deployment (10): in impulse order, each power may move one formation from its capital to a friendly-controlled
 * space, free, along a path of friendly-controlled spaces not in unrest, crossing no pass and at most one sea zone
 * (port to port, no other major power's ships in ports on that sea, at most 5 units). Spring Preparations (card 102)
 * lifts the restrictions marked (*): passes, other powers' ships and the 5-unit limit. The Protestant never deploys;
 * in the Two-Player game only the Papacy does, and only into the German or Italian language zones (Two-Player 10).
 * State: Deployed (the powers that have deployed or declined this turn), SpringPrep (the power whose card is in play).
 */
final class Spring {
  private Spring() { }

  static List<String> done() {
    final List<String> out = new ArrayList<>();
    for (String s : Engine.prop("Deployed").split(",")) if (!s.isBlank()) out.add(s);
    return out;
  }

  static boolean may(String pw) {
    if ("Protestant".equals(pw)) return false;
    return !Engine.twoPlayer() || "Papacy".equals(pw);
  }

  /** The power whose turn it is to deploy or decline, or "" when all have (10: impulse order). */
  static String next() {
    if (!"Spring Deployment".equals(Engine.phase())) return "";
    for (String p : Engine.players()) if (may(p) && !done().contains(p)) return p;
    return "";
  }

  static List<Data.Space> capitals(String pw) {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if ("capital".equals(s.type) && pw.equals(s.home)) out.add(s);
    return out;
  }

  private static boolean prepared(String pw) { return pw.equals(Engine.prop("SpringPrep")); }

  /** A land space the deploying formation may pass through or stop in (10). */
  private static boolean open(String pw, Data.Space s) {
    if (!Land.friendly(pw, s) || Religion.unrest(s)) return false;
    for (String o : Land.powersIn(s, null)) if (!Land.allied(pw, o)) return false;   // only friendly units there
    return true;
  }

  /** A sea zone the path may cross: no other major power's naval units in a port on it, unless Spring Preparations (10*). */
  private static boolean seaOpen(String pw, String sea) {
    if (prepared(pw)) return true;
    for (Data.Space p : Data.SPACES.values()) {
      if (!p.seas.contains(sea)) continue;
      for (GamePiece g : Naval.at(p.name)) {
        if (Naval.isNaval(g) && !pw.equals(Naval.owner(g)) && Data.MAJORS.contains(Naval.owner(g))) return false;
      }
    }
    return true;
  }

  /** Every space the formation can reach from the capital: name -> the sea zone crossed ("" for none). */
  static Map<String, String> reach(String pw, Data.Space from, int units) {
    final Map<String, String> seen = new LinkedHashMap<>();
    final ArrayDeque<String[]> q = new ArrayDeque<>();   // {space, sea crossed}
    if (!open(pw, from)) return seen;
    seen.put(from.name, "");
    q.add(new String[] {from.name, ""});
    while (!q.isEmpty()) {
      final String[] x = q.poll();
      final Data.Space s = Data.SPACES.get(x[0]);
      final List<String[]> steps = new ArrayList<>();
      for (String n : s.adjacent) {
        if (s.passes.contains(n) && !prepared(pw)) continue;                         // 10*: no pass
        steps.add(new String[] {n, x[1]});
      }
      if (x[1].isEmpty() && (units <= 5 || prepared(pw))) {                          // 10*: one sea zone, 5 units
        for (String sea : s.seas) {
          if (!seaOpen(pw, sea)) continue;
          for (Data.Space p : Data.SPACES.values()) if (p != s && p.seas.contains(sea)) steps.add(new String[] {p.name, sea});
        }
      }
      for (String[] st : steps) {
        final Data.Space t = Data.SPACES.get(st[0]);
        if (t == null || seen.containsKey(t.name) || !open(pw, t)) continue;
        seen.put(t.name, st[1]);
        q.add(st);
      }
    }
    seen.remove(from.name);
    if (Engine.twoPlayer()) seen.keySet().removeIf(n -> !Set.of("German", "Italian").contains(Data.SPACES.get(n).language));
    return seen;
  }

  /** The spaces this formation may deploy to from its capital (10), for the click-to-move lights; empty with a reason in block(). */
  static Map<String, String> targets(String pw, Data.Space from, List<GamePiece> f) {
    if (!block(pw, from, f).isEmpty()) return new LinkedHashMap<>();
    return reach(pw, from, Land.units(f));
  }

  /** Why this formation can't deploy at all ("" when it can, somewhere): the same tests as deploy() (10). */
  static String block(String pw, Data.Space from, List<GamePiece> f) {
    if (f.isEmpty()) return "Tick at least one unit or leader (10).";
    if (Land.units(f) > Land.formationLimit(f)) return "The formation holds at most " + Land.formationLimit(f) + " land units: its leaders' command rating (10).";
    if (reach(pw, from, Land.units(f)).isEmpty()) return "No space can be reached: the path must run through friendly-controlled spaces not in unrest, "
                                                          + "with no pass, across at most one sea zone free of other powers' ships, with at most 5 units by sea (10).";
    return "";
  }

  /** The destinations, nearest an enemy first (Mark, 2026-12-12): land steps to the nearest space an enemy at war
   *  controls or holds units in; ties by name. */
  static List<String> nearestEnemyFirst(String pw, java.util.Collection<String> spaces) {
    final java.util.Set<String> enemy = new java.util.HashSet<>();
    for (Data.Space s : Data.SPACES.values()) {
      final String ctl = Engine.control(s);
      boolean hostile = !ctl.isEmpty() && !ctl.equals(pw) && Land.atWar(pw, ctl);
      if (!hostile) for (GamePiece g : Land.army(s, null, null)) { final String o = Land.owner(g); if (o != null && !o.equals(pw) && Land.atWar(pw, o)) { hostile = true; break; } }
      if (hostile) enemy.add(s.name);
    }
    // multi-source search outward from the enemy spaces
    final Map<String, Integer> d = new java.util.HashMap<>();
    final ArrayDeque<String> q = new ArrayDeque<>();
    for (String e : enemy) { d.put(e, 0); q.add(e); }
    while (!q.isEmpty()) {
      final String at = q.poll();
      final Data.Space s = Data.SPACES.get(at);
      if (s == null) continue;
      final List<String> next = new ArrayList<>(s.adjacent);
      next.addAll(s.passes);
      for (String nb : next) if (!d.containsKey(nb)) { d.put(nb, d.get(at) + 1); q.add(nb); }
    }
    final List<String> out = new ArrayList<>(spaces);
    out.sort(java.util.Comparator.<String>comparingInt(x -> d.getOrDefault(x, Integer.MAX_VALUE)).thenComparing(x -> x));
    return out;
  }

  /** The ids argument for the default formation in the capital: the largest, leaving 1 unit behind (see keep). */
  static final String BEST = "best";

  /**
   * How many land units the default deployment takes: the largest formation, but 1 unit stays to hold the capital when
   * there are 2 or more (Mark, 2026-12-13: "as a general rule, the default should be to leave 1 unit back in the
   * capital"; rule 10 sets no such limit, so the player may still send them all with the checklist).
   */
  static int defaultUnits(List<GamePiece> army) {
    final int all = Land.units(army.stream().filter(Land::isUnit).collect(java.util.stream.Collectors.toList()));
    return Math.min(Land.formationUnits(army), all >= 2 ? all - 1 : all);
  }

  /** How many land units stay in the capital when n deploy. */
  static int stay(List<GamePiece> army, int n) {
    return Land.units(army.stream().filter(Land::isUnit).collect(java.util.stream.Collectors.toList())) - n;
  }

  /** The default formation, counters broken down to make it (5.2). */
  static List<GamePiece> defaultMade(Data.Space s, List<GamePiece> army, Command[] made) {
    made[0] = new NullCommand();
    final List<GamePiece> leaders = new ArrayList<>(), us = new ArrayList<>();
    for (GamePiece g : Land.formation(army)) if (Land.isLeader(g)) leaders.add(g);
    for (GamePiece g : army) if (Land.isUnit(g)) us.add(g);
    final String ids = Land.resolve(Land.spec(s, leaders, Land.want(us, defaultUnits(army))), made);
    return ids == null ? Land.formationMade(s, army, made) : Land.byIds(ids);
  }

  /** act("deploy", from, to, ids or BEST) or act("deploy", "none"). */
  static Command deploy(String[] args) {
    if (!"Spring Deployment".equals(Engine.phase())) return Engine.refuse("Spring deployment is made in the Spring Deployment Phase (10).");
    final String pw = next();
    if (pw.isEmpty()) return Engine.refuse("Every power has made or declined its spring deployment (10). To go on, choose \u201cFinish this phase: go to the next\u201d in the turn menu.");
    if (Engine.enforced() && !Engine.mayAct(pw)) return Engine.refuse(Data.The(pw) + " deploys now (10: impulse order).");
    if (args.length == 0 || "none".equals(args[0])) return mark(pw).append(Setup.say(Data.The(pw) + " makes no spring deployment (10)."));
    if (args.length < 3) return Engine.refuse("Name the capital, the destination and the units (10).");
    final Data.Space from = Data.SPACES.get(args[0]), to = Data.SPACES.get(args[1]);
    if (from == null || to == null) return Engine.refuse("Name both spaces (10).");
    if (!capitals(pw).contains(from)) return Engine.refuse("Spring deployment starts in " + Data.the(pw) + "'s capital (10).");
    // BEST: the largest formation in the capital, counters broken down to make it (5.1, 5.2)
    final Command[] made = {new NullCommand()};
    if (BEST.equals(args[2])) {   // the checks first: breaking counters down is done at once
      if (Engine.twoPlayer() && !Set.of("German", "Italian").contains(to.language))
        return Engine.refuse("The Papacy deploys only into the German or Italian language zones (Two-Player 10).");
      if (!reach(pw, from, defaultUnits(Land.army(from, pw, null))).containsKey(to.name))
        return Engine.refuse(to.name + " can't be reached from " + from.name + " (10).");
    }
    final List<GamePiece> f = BEST.equals(args[2]) ? defaultMade(from, Land.army(from, pw, null), made) : Land.byIds(args[2]);
    if (f.isEmpty()) return Engine.refuse("Name the units to deploy (10).");
    for (GamePiece g : f) {
      if (!(Land.isUnit(g) || Land.isLeader(g)) || !pw.equals(Land.owner(g)) || !Land.army(from, pw, null).contains(g)) {
        return Engine.refuse(Engine.name(g) + " is not a " + pw + " land unit or army leader in " + from.name + " (10).");
      }
    }
    final int units = Land.units(f);
    if (units > Land.formationLimit(f)) return Engine.refuse("The formation holds at most " + Land.formationLimit(f) + " land units: its leaders' command rating (10).");
    if (Engine.twoPlayer() && !Set.of("German", "Italian").contains(to.language)) {
      return Engine.refuse("The Papacy deploys only into the German or Italian language zones (Two-Player 10).");
    }
    final Map<String, String> r = reach(pw, from, units);
    if (!r.containsKey(to.name)) {
      return Engine.refuse(to.name + " can't be reached: the path must run through friendly-controlled spaces not in unrest, with no pass, "
                           + "across at most one sea zone free of other powers' ships, with at most 5 units by sea (10).");
    }
    Command c = made[0].append(mark(pw));   // only now: Engine.set changes the property at once
    for (GamePiece g : f) c = c.append(Land.place(g, to));
    final String sea = r.get(to.name);
    return c.append(Setup.say(Data.The(pw) + " spring deploys " + Land.names(f) + " from " + from.name + " to " + to.name
                              + (sea.isEmpty() ? "" : " across the " + sea) + " (10)."));
  }

  private static Command mark(String pw) { return Engine.set("Deployed", String.join(",", new LinkedHashSet<>(concat(done(), pw)))); }

  private static List<String> concat(List<String> a, String b) {
    final List<String> out = new ArrayList<>(a);
    out.add(b);
    return out;
  }

  /** The Guide's choices: {label, "deploy", args...}, for the power whose turn it is. */
  static List<String[]> choices() {
    final List<String[]> out = new ArrayList<>();
    final String pw = next();
    if (pw.isEmpty() || !Engine.mayAct(pw)) return out;
    for (Data.Space cap : capitals(pw)) {
      // the largest formation, counters broken down when it deploys (Mark, 2026-12-12: whole counters gave 3 of 4)
      final List<GamePiece> army = Land.army(cap, pw, null);
      final List<GamePiece> f = Land.formation(army);
      if (f.isEmpty()) continue;
      final int n = defaultUnits(army);
      final List<String> who = new ArrayList<>();
      for (GamePiece g : f) if (Land.isLeader(g)) who.add(Engine.name(g));
      if (n > 0) who.add(n + " unit" + (n > 1 ? "s" : "") + (stay(army, n) > 0 ? " (" + stay(army, n) + " stay" + (stay(army, n) == 1 ? "s" : "") + " in " + cap.name + ")" : ""));
      final String label = String.join(", ", who);
      for (String to : nearestEnemyFirst(pw, reach(pw, cap, n).keySet())) {
        out.add(new String[] {"from " + cap.name + " to " + to + ": " + label, "deploy", cap.name, to, BEST});
      }
    }
    // Spring Preparations and Venetian Informant are played in this phase, before the power deploys (6.1, card 102)
    for (GamePiece c : Engine.hand(pw)) {
      final int num = Engine.cardNumber(c);
      if ((num == 102 || num == 109) && Actions.springBlock(pw, num).isEmpty())
        out.add(new String[] {"First play " + Engine.name(c) + " as an event", "event", Engine.name(c)});
    }
    out.add(new String[] {"No spring deployment", "deploy", "none"});
    return out;
  }

  static String title() { return next() + ": spring deployment (10)"; }
}
