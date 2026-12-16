// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The land war: formations (5.1), war and alliance from the Diplomatic Status Display (9), Move Formation (13.1) with
 * interception (13.2), avoid battle (13.3) and withdrawing into fortifications (13.4), field battle (14) and retreat
 * (14.1), sieges (15) and Control Unfortified Space with its LOC (12.1, 12.2). A step that waits on another player is
 * held in the global property Land (stage|mover|from|to|piece ids|tried), and that player answers from the Turn menu.
 * Casualties are taken mercenaries first, then cavalry, then regulars (14 step 9 leaves the choice to the owner; the
 * order is stated in the log).
 */
final class Land {
  private Land() { }

  static final Pattern UNIT = Pattern.compile("(\\w+) (regular|mercenary|cavalry) \\((\\d)\\)");
  static final List<String> ORDER = List.of("Ottoman", "Hapsburg", "England", "France", "Papacy", "Protestant");
  static final java.util.Map<String, List<Integer>> DENOMS = new LinkedHashMap<>();
  static {
    // 5.2: the denominations printed for each power (catalog.REGULARS / MERCS / CAVALRY)
    for (String p : List.of("Ottoman", "Hapsburg", "England", "France")) DENOMS.put(p + " regular", List.of(6, 4, 2, 1));
    for (String p : List.of("Papacy", "Protestant", "Hungary")) DENOMS.put(p + " regular", List.of(4, 2, 1));
    for (String p : List.of("Genoa", "Scotland", "Venice", "Independent")) DENOMS.put(p + " regular", List.of(2, 1));
    for (String p : List.of("Hapsburg", "England", "France")) DENOMS.put(p + " mercenary", List.of(6, 4, 2, 1));
    for (String p : List.of("Papacy", "Protestant")) DENOMS.put(p + " mercenary", List.of(4, 2, 1));
    DENOMS.put("Ottoman cavalry", List.of(6, 4, 2, 1));
  }

  // ------------------------------------------------------------------ pieces

  static String state() { return Engine.prop("Land"); }

  static String[] pending() { return state().isEmpty() ? null : state().split("\\|", -1); }

  static boolean isUnit(GamePiece p) { return UNIT.matcher(Engine.name(p)).matches(); }

  static boolean isLeader(GamePiece p) { return Data.LEADERS.containsKey(Engine.name(p)); }

  static int strength(GamePiece p) {
    final Matcher m = UNIT.matcher(Engine.name(p));
    return m.matches() ? Integer.parseInt(m.group(3)) : 0;
  }

  static String kind(GamePiece p) {
    final Matcher m = UNIT.matcher(Engine.name(p));
    return m.matches() ? m.group(2) : "";
  }

  /** The power a piece belongs to; a minor power's units count for the major power allied to it (5.1). */
  static String owner(GamePiece p) {
    String pw;
    final Matcher m = UNIT.matcher(Engine.name(p));
    if (m.matches()) pw = m.group(1);
    else if ("Renegade leader".equals(Engine.name(p)) && !Engine.prop("Renegade").isEmpty()) pw = Engine.prop("Renegade");   // card 70
    else if (isLeader(p)) pw = Data.LEADERS.get(Engine.name(p)).power;
    else return "";
    if (!ORDER.contains(pw)) { final String a = Minor.MINORS.contains(pw) ? Minor.ally(pw) : ""; return a.isEmpty() ? pw : a; }   // 22.3
    return pw;
  }

  /** Land units and army leaders in a space, outside the fortifications unless inside is asked for. */
  static List<GamePiece> army(Data.Space s, String power, Boolean inside) {
    final List<GamePiece> out = new ArrayList<>();
    final boolean in = besieged(s.name, power);
    for (GamePiece p : Religion.at(s)) {
      if (!isUnit(p) && !isLeader(p)) continue;
      if (power != null && !power.equals(owner(p))) continue;
      if (inside != null && besieged(s.name, owner(p)) != inside) continue;
      out.add(p);
    }
    return out;
  }

  static int units(List<GamePiece> ps) { int n = 0; for (GamePiece p : ps) n += strength(p); return n; }

  static Set<String> powersIn(Data.Space s, Boolean inside) {
    final Set<String> out = new LinkedHashSet<>();
    for (GamePiece p : army(s, null, inside)) if (isUnit(p)) out.add(owner(p));
    return out;
  }

  // ------------------------------------------------------------------ odds shown on the prompts (the Fable review, U4)

  /** Chance in percent that 2 dice plus the bonus make 9 or more (13.2 interception, 13.3 avoid battle). */
  static int chance9(int bonus) {
    int ok = 0;
    for (int a = 1; a <= 6; a++) for (int b = 1; b <= 6; b++) if (a + b + bonus >= 9) ok++;
    return Math.round(ok * 100f / 36);
  }

  /** Chance in percent that the attacker scores more hits (5s and 6s) than the defender: the defender wins ties (14). */
  static int winChance(int attDice, int defDice) {
    final double[] a = hitsDist(attDice), d = hitsDist(defDice);
    double w = 0;
    for (int i = 0; i < a.length; i++) for (int j = 0; j < d.length && j < i; j++) w += a[i] * d[j];
    return (int) Math.round(w * 100);
  }

  private static double[] hitsDist(int n) {
    final double[] p = new double[Math.max(0, n) + 1];
    p[0] = 1;
    for (int k = 0; k < n; k++) for (int i = k + 1; i >= 0; i--) p[i] = p[i] * 2 / 3 + (i > 0 ? p[i - 1] / 3 : 0);
    return p;
  }

  /** "Hapsburg 6 dice, you 4 (1 for defending): they win about 55%" for a battle that may come in a space. */
  static String battleOdds(String att, List<GamePiece> attackers, String def, List<GamePiece> defenders) {
    final int an = units(attackers) + bestBattle(attackers), dn = units(defenders) + bestBattle(defenders) + 1;
    return the(att) + " " + an + " dice, " + the(def) + " " + dn + " (1 for defending): " + the(att) + " wins about "
      + winChance(an, dn) + "% (before Combat cards)";
  }

  /** The odds for an interceptor: it fights as the defender (14 step 3: "the intercepting player ... is always considered
   *  the defender in a field battle"; Mark, 2026-12-13), with any units already in the space on its side. */
  static String interceptOdds(String who, List<GamePiece> interceptors, String mover, List<GamePiece> movers, Data.Space to) {
    final List<GamePiece> d = new ArrayList<>(interceptors);
    if (to != null) for (GamePiece g : army(to, null, false)) if (!d.contains(g) && atWar(mover, owner(g))) d.add(g);
    final int an = units(movers) + bestBattle(movers), dn = units(d) + bestBattle(d) + 1;
    return the(mover) + " " + an + (an == 1 ? " die, " : " dice, ") + the(who) + " " + dn + " (1 for defending): " + the(who) + " wins about "
      + (100 - winChance(an, dn)) + "% (before Combat cards)";
  }

  static int bestBattle(List<GamePiece> ps) {
    int b = 0;
    for (GamePiece p : ps) if (isLeader(p)) b = Math.max(b, Data.LEADERS.get(Engine.name(p)).battle);
    return b;
  }

  /** The most land units a formation with these leaders may hold (5.1). */
  static int formationLimit(List<GamePiece> ps) {
    final List<Integer> c = new ArrayList<>();
    for (GamePiece p : ps) if (isLeader(p)) c.add(Data.LEADERS.get(Engine.name(p)).command);
    c.sort(java.util.Collections.reverseOrder());
    if (c.isEmpty()) return 4;
    return c.size() == 1 ? c.get(0) : c.get(0) + c.get(1);
  }

  static boolean cavalry(List<GamePiece> ps) { for (GamePiece p : ps) if ("cavalry".equals(kind(p))) return true; return false; }

  static GamePiece byId(String id) { return GameModule.getGameModule().getGameState().getPieceForId(id); }

  static List<GamePiece> byIds(String ids) {
    final List<GamePiece> out = new ArrayList<>();
    if (ids.isEmpty()) return out;
    for (String id : ids.split(",")) { final GamePiece p = byId(id); if (p != null) out.add(p); }
    return out;
  }

  static String ids(List<GamePiece> ps) {
    final List<String> out = new ArrayList<>();
    for (GamePiece p : ps) out.add(p.getId());
    return String.join(",", out);
  }

  // ------------------------------------------------------------------ any number of units (counters broken down)

  /** How many units of each type ("France regular") move when up to max of the stack's units go: regulars first,
   *  then cavalry, then mercenaries (the cheapest stay). */
  static java.util.LinkedHashMap<String, Integer> want(List<GamePiece> stack, int max) {
    final java.util.LinkedHashMap<String, Integer> have = new java.util.LinkedHashMap<>(), out = new java.util.LinkedHashMap<>();
    for (String k : List.of("regular", "cavalry", "mercenary")) {
      for (GamePiece g : stack) {
        final Matcher m = UNIT.matcher(Engine.name(g));
        if (m.matches() && k.equals(m.group(2))) have.merge(m.group(1) + " " + k, Integer.parseInt(m.group(3)), Integer::sum);
      }
    }
    int left = max;
    for (java.util.Map.Entry<String, Integer> e : have.entrySet()) {
      final int n = Math.min(left, e.getValue());
      if (n > 0) out.put(e.getKey(), n);
      left -= n;
    }
    return out;
  }

  /** A formation named by leaders and unit counts, for a menu item: "@from|leader ids|type:n,type:n". Guide.run breaks
   *  the counters down (Counters.split) and moves exactly those (Mark, 2026-12-10). */
  static String spec(Data.Space from, List<GamePiece> leaders, java.util.Map<String, Integer> counts) {
    final List<String> parts = new ArrayList<>();
    for (java.util.Map.Entry<String, Integer> e : counts.entrySet()) parts.add(e.getKey() + ":" + e.getValue());
    return "@" + from.name + "|" + ids(leaders) + "|" + String.join(",", parts);
  }

  /** The leaders and the most units (up to max) of a stack, as whole counters when they add up, else as a spec. */
  static String formationArg(Data.Space from, List<GamePiece> stack, List<GamePiece> leaders, int max) {
    final java.util.LinkedHashMap<String, Integer> w = want(stack, max);
    final List<GamePiece> whole = new ArrayList<>(leaders);
    for (java.util.Map.Entry<String, Integer> e : w.entrySet()) {
      final List<GamePiece> of = new ArrayList<>();
      for (GamePiece g : stack) if (isUnit(g) && Engine.name(g).startsWith(e.getKey() + " (")) of.add(g);
      final List<GamePiece> sub = exact(of, e.getValue());
      if (sub == null) return spec(from, leaders, w);
      whole.addAll(sub);
    }
    return ids(whole);
  }

  private static List<GamePiece> exact(List<GamePiece> of, int n) {
    final int k = of.size();
    if (k > 16) return null;
    for (int mask = 0; mask < (1 << k); mask++) {
      int sum = 0;
      for (int i = 0; i < k; i++) if ((mask & (1 << i)) != 0) sum += strength(of.get(i));
      if (sum != n) continue;
      final List<GamePiece> out = new ArrayList<>();
      for (int i = 0; i < k; i++) if ((mask & (1 << i)) != 0) out.add(of.get(i));
      return out;
    }
    return null;
  }

  /** The names for a formation argument (ids or a spec), for a menu. */
  static String argNames(String arg) {
    if (!arg.startsWith("@")) return names(byIds(arg));
    final String[] f = arg.substring(1).split("\\|", -1);
    final List<GamePiece> ls = byIds(f[1]);
    int n = 0;
    for (String part : f[2].split(",")) if (!part.isEmpty()) n += Integer.parseInt(part.substring(part.lastIndexOf(':') + 1));
    final List<String> out = new ArrayList<>();
    for (GamePiece l : ls) out.add(Engine.name(l));
    if (n > 0) out.add(n + " unit" + (n > 1 ? "s" : ""));
    return out.isEmpty() ? "no one" : String.join(", ", out);
  }

  /** Breaks the counters down for a spec: the command (already executed) in c[0]; the piece ids to move, or null. */
  static String resolve(String arg, Command[] c) {
    c[0] = new VASSAL.command.NullCommand();
    if (!arg.startsWith("@")) return arg;
    final String[] f = arg.substring(1).split("\\|", -1);
    final Data.Space s = Data.SPACES.get(f[0]);
    if (s == null) return null;
    final List<GamePiece> out = new ArrayList<>(byIds(f[1]));
    for (String part : f[2].split(",")) {
      if (part.isEmpty()) continue;
      final int i = part.lastIndexOf(':');
      final Command x = Counters.split(part.substring(0, i), s, Integer.parseInt(part.substring(i + 1)), out);
      if (x == null) return null;
      c[0] = c[0].append(x);
    }
    return ids(out);
  }

  static String names(List<GamePiece> ps) {
    final List<String> out = new ArrayList<>();
    int n = 0;
    for (GamePiece p : ps) if (isLeader(p)) out.add(Engine.name(p)); else n += strength(p);
    if (n > 0) out.add(n + " unit" + (n > 1 ? "s" : ""));
    return out.isEmpty() ? "no one" : String.join(", ", out);
  }

  // ------------------------------------------------------------------ war and peace (9; Diplomatic Status Display)

  static final java.util.Map<String, String> PAIR = java.util.Map.of("Ottomans", "Ottoman", "Hapsburgs", "Hapsburg",
    "Protestants", "Protestant", "England", "England", "France", "France", "Papacy", "Papacy", "Genoa", "Genoa",
    "Hungary", "Hungary", "Scotland", "Scotland", "Venice", "Venice");

  static boolean status(String marker, String a, String b) {
    if (a.equals(b)) return false;
    final Map m = Engine.map(Religion.EUROPE);
    if (m == null) return false;
    for (GamePiece p : Engine.pieces(m)) {
      if (!marker.equals(Engine.name(p))) continue;
      final String loc = m.locationName(p.getPosition());
      final String[] two = loc.split(" and ");
      if (two.length != 2) continue;
      final String x = PAIR.get(two[0].replace("the ", "")), y = PAIR.get(two[1].replace("the ", ""));
      if ((a.equals(x) && b.equals(y)) || (a.equals(y) && b.equals(x))) return true;
    }
    return false;
  }

  static boolean atWar(String a, String b) {
    if (a.equals(b)) return false;
    if ("Independent".equals(a) || "Independent".equals(b)) return !a.isEmpty() && !b.isEmpty();   // 22.6: they defend against any power
    // 21.6: once the Schmalkaldic League forms, the Hapsburgs and Papacy are at war with the Protestant for good
    if ("true".equals(Engine.prop("Schmalkaldic")) && a.equals("Protestant") != b.equals("Protestant")
        && (Set.of("Hapsburg", "Papacy").contains(a) || Set.of("Hapsburg", "Papacy").contains(b))) return true;
    // 22.2 step 5: an active minor power's diplomacy is its major ally's, so its enemies are the ally's enemies
    final String ma = Minor.MINORS.contains(a) ? Minor.ally(a) : "", mb = Minor.MINORS.contains(b) ? Minor.ally(b) : "";
    if (!ma.isEmpty() || !mb.isEmpty()) return atWar(ma.isEmpty() ? a : ma, mb.isEmpty() ? b : mb);
    return status("At War", a, b);
  }

  static boolean allied(String a, String b) {
    if (a.equals(b)) return true;
    if (Engine.twoPlayer() && "true".equals(Engine.prop("Schmalkaldic")) && Set.of(a, b).equals(Set.of("Hapsburg", "Papacy"))) return true;
    return status("Allied", a, b);
  }

  static boolean friendly(String power, Data.Space s) { return allied(power, Engine.control(s)); }

  /** Two-Player Variant (Scenario Book, 3 and 11): the other major powers act only while at war with the Papacy or the
   *  Protestant, and then on behalf of that power's opponent: moves, naval moves and assaults only. */
  static boolean controls(String active, String unitPower) {
    if (active.equals(unitPower)) return true;
    if (!Engine.twoPlayer() || !ORDER.contains(unitPower)) return false;
    final String opp = "Papacy".equals(active) ? "Protestant" : "Protestant".equals(active) ? "Papacy" : "";
    return !opp.isEmpty() && atWar(unitPower, opp);
  }

  /** The power whose units would assault this space for the active power: its own, or one it acts for (2P 11). */
  static String besieger(String active, Data.Space s) {
    for (String e : Engine.prop("Sieges").split(";")) {
      final String[] f = e.split(":");
      if (f.length == 2 && f[0].equals(s.name) && controls(active, f[1])) return f[1];
    }
    return active;
  }

  /** Two-Player Variant 13: Papal and Protestant units stay in the German and Italian zones; French, Hapsburg and
   *  Ottoman units go there too, and elsewhere only to independent spaces or spaces they control. */
  static boolean twoPlayerMove(String pw, Data.Space s) {
    if (!Engine.twoPlayer()) return true;
    final boolean zone = "German".equals(s.language) || "Italian".equals(s.language);
    if ("Papacy".equals(pw) || "Protestant".equals(pw)) return zone;
    final String ctl = Engine.control(s);
    return zone || "Independent".equals(ctl) || pw.equals(ctl);
  }

  /** Two-Player Variant 2.2: only Metz, Liege and the German and Italian language zones change political control. */
  static String twoPlayerControl(Data.Space s) {
    if (!Engine.twoPlayer()) return "";
    if ("Metz".equals(s.name) || "Liege".equals(s.name) || "German".equals(s.language) || "Italian".equals(s.language)) return "";
    return "In the Two-Player Variant only Metz, Liege and German and Italian spaces change political control (2.2).";
  }

  // ------------------------------------------------------------------ sieges (15): global property Besieged, space:power;...

  static boolean besieged(String space, String power) {
    for (String e : Engine.prop("Besieged").split(";")) if (e.equals(space + ":" + power)) return true;
    return false;
  }

  static Command setBesieged(String space, String power, boolean on) {
    final Set<String> all = new LinkedHashSet<>();
    for (String e : Engine.prop("Besieged").split(";")) if (!e.isEmpty()) all.add(e);
    if (on) all.add(space + ":" + power); else all.remove(space + ":" + power);
    return Engine.set("Besieged", String.join(";", all));
  }

  /** Spaces this power placed under siege this impulse (15.1: no assault then). */
  static Set<String> newSieges() {
    final Set<String> out = new LinkedHashSet<>();
    for (String e : Engine.prop("NewSieges").split(";")) if (!e.isEmpty()) out.add(e);
    return out;
  }

  // ------------------------------------------------------------------ LOC (12.1)

  static boolean unrest(Data.Space s) { return Religion.unrest(s); }

  static boolean hasEnemy(String power, Data.Space s) {
    for (GamePiece p : army(s, null, null)) if (atWar(power, owner(p))) return true;
    return false;
  }

  /** A line of communication from a friendly fortified home space of the power or an ally (12.1), over friendly
   *  spaces and over sea zones holding a friendly naval unit, entered and left through friendly ports. */
  static boolean loc(String power, Data.Space target) {
    final java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>();
    final Set<String> seen = new LinkedHashSet<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (s.fortified() && friendly(power, s) && (allied(power, s.home)) && !unrest(s) && !hasEnemy(power, s) && !Naval.enemyShips(power, s.name)) {
        q.add(s.name);
        seen.add(s.name);
      }
    }
    final boolean league = "true".equals(Engine.prop("Schmalkaldic"));
    while (!q.isEmpty()) {
      final String at = q.poll();
      if (at.equals(target.name)) return true;
      final Data.Space s = Data.SPACES.get(at);
      final List<String> next = new ArrayList<>();
      if (s != null) {
        next.addAll(s.adjacent);
        next.addAll(s.seas);                                   // 12.1: on to a sea zone from a friendly port
      }
      else next.addAll(Naval.adjacent(at));                    // from a sea zone: its ports and the next sea zones
      for (String n : next) {
        if (seen.contains(n)) continue;
        if (n.equals(target.name)) return true;               // the end may be a non-friendly port
        if (Data.SEAS.containsKey(n)) {
          // 12.1: a sea zone joins the LOC only if it holds a friendly naval unit
          boolean ours = false;
          for (String o : Naval.powersAt(n)) if (allied(power, o)) ours = true;
          if (!ours) continue;
        }
        else {
          final Data.Space o = Data.SPACES.get(n);
          if (o == null || !friendly(power, o) || hasEnemy(power, o) || unrest(o) || Naval.enemyShips(power, n)) continue;
          if (!league && Data.ELECTORATES.contains(o.name)) continue;   // 12.1: no LOC through an electorate before the League
        }
        seen.add(n);
        q.add(n);
      }
    }
    return false;
  }

  // ------------------------------------------------------------------ Move Formation (13.1)

  /** Why the formation may not make this move, or "". */
  static String moveBlock(String power, Data.Space from, Data.Space to, List<GamePiece> f) {
    if (Engine.enforced() && "true".equals(Engine.prop("BuildOnly"))) return "Foreign Recruits CP are spent only on building military units (card 76).";
    if (!from.adjacent.contains(to.name)) return to.name + " is not next to " + from.name + " (13.1 step 2).";
    if (!MoreEvents.algiersBlock(to).isEmpty()) return MoreEvents.algiersBlock(to);
    if (f.isEmpty()) return "Choose the units and leaders to move (13.1 step 1).";
    for (GamePiece p : f) {
      if (!power.equals(owner(p))) return Engine.name(p) + " is not " + the(power) + "'s (5.1).";
      if (!Religion.at(from).contains(p)) return Engine.name(p) + " is not in " + from.name + ".";
    }
    if (besieged(from.name, power)) return "Units under siege may not move (15).";
    for (GamePiece p : f) {
      if (Engine.name(p).equals(Engine.prop("Gout"))) return Engine.name(p) + " has gout: he may not move or assault this impulse (card 32).";
      if (!Engine.prop("FoulWeather").isEmpty() && movedIds().contains(p.getId())) {
        return Engine.name(p) + " has moved this impulse: in Foul Weather no land unit moves more than 1 space (card 31).";
      }
    }
    for (GamePiece p : f) if (DiploEvents.frozen(p)) return Engine.name(p) + " may not move this turn (Siege of Vienna, card 218).";
    if (!twoPlayerMove(power, to)) return power + " units may not move to " + to.name + " in the Two-Player Variant (13).";
    if (Arrays.asList(Engine.prop("Beaten").split(",")).contains(from.name + ":" + power)) {
      return "Units that lost a field battle this impulse may not move (13.1).";
    }
    if (newSieges().contains(from.name + ":" + power)) return "Units that laid siege this impulse may not move (13.1).";
    final int n = units(f), lim = formationLimit(f);
    if (n > lim) return n + " units are more than this formation may hold, " + lim + " (5.1).";
    final String ctl = Engine.control(to);
    final boolean leadersOnly = n == 0;
    if (!ctl.equals(power) && !"Independent".equals(ctl) && !atWar(power, ctl) && !allied(power, ctl)) {
      return to.name + " is controlled by " + the(ctl) + ", neither at war with nor allied to " + the(power) + " (13.1).";
    }
    final Set<String> there = powersIn(to, null);
    there.remove(power);
    if (leadersOnly && (atWar(power, ctl) || !there.isEmpty())) return "Leaders alone may not enter an enemy space (13.1).";
    if (!there.isEmpty()) {
      boolean allAllied = true, allEnemy = true;
      for (String o : there) { allAllied &= allied(power, o); allEnemy &= atWar(power, o); }
      if (!allAllied && !allEnemy) return to.name + " holds units of powers that are neither all allies nor all enemies (13.1).";
    }
    return "";
  }

  /** act("move", from, to, what): what is "all" (the whole stack outside fortifications) or piece ids. */
  static Command move(String fromName, String toName, String what) {
    final String active = Actions.active();
    final Data.Space from = Data.SPACES.get(fromName), to = Data.SPACES.get(toName);
    if (from == null || to == null) return Engine.refuse("Name both spaces.");
    if (!state().isEmpty()) return Engine.refuse("Finish the move under way first (13).");
    String pw = active;
    if (!"all".equals(what) && !byIds(what).isEmpty()) pw = owner(byIds(what).get(0));
    if (!controls(active, pw)) return Engine.refuse(active + " may not move " + pw + " units (Two-Player Variant 11).");
    final List<GamePiece> f = "all".equals(what) ? army(from, pw, false) : byIds(what);
    final boolean pass = from.passes.contains(to.name);
    final String action = pass ? "Move formation over pass" : "Move formation in clear";
    final String err = moveBlock(pw, from, to, f);
    if (!err.isEmpty()) return Engine.refuse(err);
    final String raid = WorldEvents.raidMoveBlock(from, to);
    if (!raid.isEmpty()) return Engine.refuse(raid);
    final String paid = Actions.pay(action);
    if (!paid.isEmpty()) return Engine.refuse(paid);
    final Command w = Response.offer("move", active, fromName, toName, what);   // Foul Weather, Gout (cards 31, 32)
    if (w != null) return w;
    Command c = Engine.set("CP", String.valueOf(Actions.cp() - Actions.cost(action, active)));
    c = c.append(moved(f));
    c = c.append(Setup.say((pw.equals(active) ? "" : active + " for ") + The(pw) + " moves " + names(f) + " from " + from.name + " to " + to.name
      + (pass ? " over the pass, 2 CP" : ", 1 CP") + " (13.1)."));
    return c.append(Engine.set("Land", "intercept|" + pw + "|" + from.name + "|" + to.name + "|" + ids(f) + "|")).append(advance());
  }

  /** Why this formation may not make this naval transport, or "" (16.3): from a port, over sea zones each holding a
   *  naval unit of the moving power, to a port next to the last one; at least 2 CP; at most 5 land units. */
  static String transportBlock(String power, Data.Space from, List<String> seas, Data.Space to, List<GamePiece> f, int cpLeft) {
    return transportBlock(power, from, seas, to, f, cpLeft, units(f));
  }

  /** As above, for a formation of n land units taken from these pieces (a counter of 6 is broken down to carry 5). */
  static String transportBlock(String power, Data.Space from, List<String> seas, Data.Space to, List<GamePiece> f, int cpLeft, int n) {
    if (!Engine.prop("FoulWeather").isEmpty()) return "Foul Weather: no naval transport this impulse (card 31).";
    if (from.seas.isEmpty()) return from.name + " is not a port (16.3).";
    if (seas.isEmpty()) return "Name the sea zones crossed (16.3).";
    if (cpLeft < 2) return "Naval transport needs at least 2 CP left (16.3).";
    if (!MoreEvents.algiersBlock(to).isEmpty()) return MoreEvents.algiersBlock(to);
    if (cpLeft < seas.size() + 1) return "This transport costs " + (seas.size() + 1) + " CP; " + cpLeft + " left (16.3).";
    if (besieged(from.name, power)) return "A formation under siege may not be moved by naval transport (16.3).";
    if (n > 5) return "Naval transport carries at most 5 land units (16.3).";
    if (n == 0) return "Choose the land units to carry (16.3).";
    for (GamePiece p : f) {
      if (!power.equals(owner(p)) || !Religion.at(from).contains(p)) return Engine.name(p) + " is not " + the(power) + "'s in " + from.name + ".";
      if (DiploEvents.frozen(p)) return Engine.name(p) + " may not move this turn (Siege of Vienna, card 218).";
    }
    if (Arrays.asList(Engine.prop("Beaten").split(",")).contains(from.name + ":" + power)) return "Units that lost a field battle this impulse may not move (13.1).";
    if (newSieges().contains(from.name + ":" + power)) return "Units that laid siege this impulse may not move (13.1).";
    String prev = from.name;
    for (String sea : seas) {
      if (!Naval.adjacent(prev).contains(sea) || !Data.SEAS.containsKey(sea)) return sea + " is not a sea zone next to " + prev + " (16.3).";
      boolean ours = false;
      for (GamePiece g : Naval.at(sea)) if (Naval.isNaval(g) && power.equals(Naval.owner(g))) ours = true;
      if (!ours) return sea + " holds no " + Diplo.adj(power) + " naval unit (16.3).";
      prev = sea;
    }
    if (!to.seas.contains(prev)) return to.name + " is not a port on " + prev + " (16.3).";
    if (Naval.enemyShips(power, to.name)) return to.name + " holds enemy naval units (16.3).";
    final String ctl = Engine.control(to);
    if (!ctl.equals(power) && !"Independent".equals(ctl) && !atWar(power, ctl) && !allied(power, ctl)) {
      return to.name + " is controlled by " + the(ctl) + ", neither at war with nor allied to " + the(power) + " (16.3).";
    }
    if (!twoPlayerMove(power, to)) return power + " units may not move to " + to.name + " in the Two-Player Variant (13).";
    return "";
  }

  /** Ports reachable by naval transport from this port with these CP, each with its shortest chain of sea zones. */
  static java.util.Map<String, String> transportRoutes(String power, Data.Space from, int cp) {
    final java.util.Map<String, String> out = new LinkedHashMap<>();
    if (from.seas.isEmpty() || cp < 2) return out;
    final java.util.Map<String, String> path = new LinkedHashMap<>();
    final java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>();
    for (String sea : from.seas) if (ownShips(power, sea)) { path.put(sea, sea); q.add(sea); }
    while (!q.isEmpty()) {
      final String sea = q.poll();
      final String chain = path.get(sea);
      final int legs = chain.split(",").length;
      if (legs + 1 > cp) continue;
      for (Data.Space port : Data.SPACES.values()) {
        if (port == from || !port.seas.contains(sea) || out.containsKey(port.name)) continue;
        out.put(port.name, chain);
      }
      for (String n : Data.SEA_ADJ.getOrDefault(sea, Set.of())) {
        if (path.containsKey(n) || !ownShips(power, n)) continue;
        path.put(n, chain + "," + n);
        q.add(n);
      }
    }
    return out;
  }

  static boolean ownShips(String power, String sea) {
    for (GamePiece g : Naval.at(sea)) if (Naval.isNaval(g) && power.equals(Naval.owner(g))) return true;
    return false;
  }

  /** The formation a naval transport carries: every leader, then units up to the formation limit and 5 (16.3). */
  static List<GamePiece> transportFormation(List<GamePiece> stack) {
    final List<GamePiece> f = formation(stack), out = new ArrayList<>();
    int n = 0;
    for (GamePiece g : f) {
      if (isLeader(g)) { out.add(g); continue; }
      if (n + strength(g) <= 5) { out.add(g); n += strength(g); }
    }
    return out;
  }

  /** act("transport", from, "sea,sea", to, what): naval transport (16.3); the arrival is then a move into the port. */
  static Command transport(String fromName, String seaList, String toName, String what) {
    final String active = Actions.active();
    final Data.Space from = Data.SPACES.get(fromName), to = Data.SPACES.get(toName);
    if (from == null || to == null) return Engine.refuse("Name both ports.");
    if (!state().isEmpty()) return Engine.refuse("Finish the move under way first (13).");
    if (!"Action".equals(Engine.phase()) || Actions.played().isEmpty()) return Engine.refuse("Play a card for CP first (11).");
    if (WorldEvents.raid()) return Engine.refuse("The Scots Raid CP can't pay for naval transport (card 97; FAQ).");
    String pw = active;
    if (!"all".equals(what) && !byIds(what).isEmpty()) pw = owner(byIds(what).get(0));
    if (!controls(active, pw)) return Engine.refuse(active + " may not move " + pw + " units (Two-Player Variant 11).");
    final List<GamePiece> f = "all".equals(what) ? army(from, pw, false) : byIds(what);
    final List<String> seas = seaList.isEmpty() ? List.of() : Arrays.asList(seaList.split(","));
    final String err = transportBlock(pw, from, seas, to, f, Actions.cp());
    if (!err.isEmpty()) return Engine.refuse(err);
    final Command w = Response.offer("transport", active, fromName, seaList, toName, what);   // Foul Weather (card 31)
    if (w != null) return w;
    final int cost = seas.size() + 1;
    Command c = Engine.set("CP", String.valueOf(Actions.cp() - cost)).append(Engine.set("Transported", to.name)).append(moved(f));
    c = c.append(Setup.say((pw.equals(active) ? "" : active + " for ") + The(pw) + " moves " + names(f) + " by sea from " + from.name
      + " across " + String.join(", ", seas) + " to " + to.name + ", " + cost + " CP (16.3)."));
    return c.append(Engine.set("Land", "intercept|" + pw + "|" + from.name + "|" + to.name + "|" + ids(f) + "|")).append(advance());
  }

  /** Stacks that may still intercept the pending move (13.2), as "power@space". */
  static List<String> interceptors() {
    final String[] p = pending();
    final List<String> out = new ArrayList<>();
    if (p == null || !"intercept".equals(p[0])) return out;
    final String mover = p[1];
    final Data.Space from = Data.SPACES.get(p[2]), to = Data.SPACES.get(p[3]);
    // 13.2: no interception into a friendly fortified space not under siege
    if (to.fortified() && friendly(mover, to) && powersIn(to, true).isEmpty()) return out;
    final Set<String> there = powersIn(to, false);
    there.remove(mover);
    final Set<String> tried = new LinkedHashSet<>(Arrays.asList(p[5].split(",")));
    final List<GamePiece> movers = byIds(p[4]);
    for (String n : to.adjacent) {
      if (Engine.twoPlayer() && !ORDER.stream().anyMatch(o -> atWar(o, mover) && twoPlayerMove(o, to))) break;
      if (to.passes.contains(n)) continue;   // never across a pass
      final Data.Space s = Data.SPACES.get(n);
      for (String o : ORDER) {
        if (!atWar(o, mover) || tried.contains(o + "@" + n)) continue;
        if (besieged(n, o) || !twoPlayerMove(o, to)) continue;
        // Two-Player 3: another major power takes part in the Action Phase only while at war with the Papacy or Protestant
        if (Engine.twoPlayer() && !controls("Papacy", o) && !controls("Protestant", o)) continue;
        final List<GamePiece> a = army(s, o, false);
        if (a.isEmpty()) continue;
        if (units(a) == 0 && there.isEmpty()) continue;                 // leaders alone only into friendly units
        if (s == from && movers.isEmpty()) continue;
        if (!there.isEmpty() && !there.stream().allMatch(x -> allied(o, x))) continue;
        final String ctl = Engine.control(to);
        if (!allied(o, ctl) && !atWar(o, ctl) && !"Independent".equals(ctl)) continue;
        out.add(o + "@" + n);
      }
    }
    return out;
  }

  /** The modifiers of an interception or avoid-battle roll, each named (Mark, 2026-12-14: "+1" with Charles V, a 2,
   *  read as a mistake): the best battle rating, +1 Ottoman cavalry with the roller, -1 Ottoman cavalry against it (13.2, 13.3). */
  static String modText(String who, List<GamePiece> mine, List<GamePiece> enemy) {
    final StringBuilder b = new StringBuilder();
    final int br = bestBattle(mine);
    if (br > 0) {
      String best = "";
      for (GamePiece g : mine) if (isLeader(g) && Data.LEADERS.containsKey(Engine.name(g)) && Data.LEADERS.get(Engine.name(g)).battle == br) { best = Engine.name(g); break; }
      b.append(" +").append(br).append(best.isEmpty() ? "" : " " + best);
    }
    if ("Ottoman".equals(who) && cavalry(mine)) b.append(" +1 cavalry");
    if (!"Ottoman".equals(who) && cavalry(enemy)) b.append(" -1 Ottoman cavalry");
    return b.toString();
  }

  /** Moves the pending action on to the next step that needs no answer, or stops where a player must choose. */
  static Command advance() {
    final String[] p = pending();
    if (p == null) return new NullCommand();
    switch (p[0]) {
      case "intercept":
        if (!interceptors().isEmpty()) {
          final String who = interceptors().get(0).split("@")[0];
          final List<String> from = new ArrayList<>();
          for (String x : interceptors()) if (x.startsWith(who + "@")) from.add(x.substring(who.length() + 1));
          return Setup.say(The(who) + " may intercept into " + p[3] + " from " + String.join(" or ", from) + " (13.2).");
        }
        return arrive(false);
      case "avoid": return new NullCommand();
      default: return new NullCommand();
    }
  }

  /** The intercepting power answers: act("intercept", space) to try from that space, or act("intercept", "none"). */
  static Command intercept(String space, Random rng) {
    final String[] p = pending();
    if (p == null || !"intercept".equals(p[0])) return Engine.refuse("There is no move to intercept.");
    final List<String> can = interceptors();
    if ("none".equals(space)) {
      final String who = can.isEmpty() ? "" : can.get(0).split("@")[0];
      final List<String> tried = new ArrayList<>(Arrays.asList(p[5].split(",")));
      for (String c : can) if (c.startsWith(who + "@")) tried.add(c);
      p[5] = String.join(",", tried);
      Command c = Setup.say(The(who) + " does not intercept (13.2).");
      return c.append(Engine.set("Land", String.join("|", p))).append(advance());
    }
    String key = null;
    for (String c : can) if (c.endsWith("@" + space)) key = c;
    if (key == null) return Engine.refuse("No stack in " + space + " may intercept this move (13.2).");
    final String who = key.split("@")[0];
    if (!Engine.mayAct(who)) return Engine.refuse("You don't play " + the(who) + ".");
    final Data.Space s = Data.SPACES.get(space), to = Data.SPACES.get(p[3]);
    // the largest formation: every leader, then units up to the limit, regulars first (counters broken down to fit)
    final Command[] made = new Command[1];
    final List<GamePiece> f = formationMade(s, army(s, who, false), made);
    final int[] dice = Religion.roll(rng, 2);
    final int bonus = bestBattle(f) + ("Ottoman".equals(who) && cavalry(f) ? 1 : 0)
                      - (!"Ottoman".equals(who) && cavalry(byIds(p[4])) ? 1 : 0);
    final int total = dice[0] + dice[1] + bonus;
    final boolean ok = total >= 9;
    Command c = made[0].append(Setup.say(The(who) + " tries to intercept from " + space + " with " + names(f) + ": rolls "
      + dice[0] + "+" + dice[1] + modText(who, f, byIds(p[4])) + " = " + total
      + (ok ? ", success (9 or more, 13.2)." : ", fails (13.2).")));
    final List<String> tried = new ArrayList<>(Arrays.asList(p[5].split(",")));
    tried.add(key);
    p[5] = String.join(",", tried);
    if (ok) {
      for (GamePiece g : f) c = c.append(place(g, to));
      c = c.append(checkSiege(s));   // the interceptors may have been besieging it: does the siege still hold (15.3)?
      // 13.2: once one power succeeds no other power may try; this power may try from other spaces
      final List<String> rest = new ArrayList<>(tried);
      for (String x : interceptors()) if (!x.startsWith(who + "@")) rest.add(x);
      p[5] = String.join(",", rest);
      p[5] = p[5] + ",won:" + who;
    }
    c = c.append(Engine.set("Land", String.join("|", p)));
    return c.append(advance());
  }

  /** The largest formation from a stack: every leader, then units up to the limit, mercenaries kept back last. */
  static List<GamePiece> formation(List<GamePiece> stack) {
    final List<GamePiece> out = new ArrayList<>();
    stack = new ArrayList<>(stack);
    stack.removeIf(g -> Engine.name(g).equals(Engine.prop("Gout")));   // Gout (card 32): he may not move or assault
    for (GamePiece g : stack) if (isLeader(g)) out.add(g);
    final int lim = formationLimit(out);
    final List<GamePiece> us = new ArrayList<>();
    for (GamePiece g : stack) if (isUnit(g)) us.add(g);
    us.sort((a, b) -> Integer.compare(strength(b), strength(a)));
    int n = 0;
    for (GamePiece g : us) if (n + strength(g) <= lim) { out.add(g); n += strength(g); }
    return out;
  }

  /** The largest formation, breaking counters down when whole ones can't make it (5.1, 5.2; the Fable review: 8 units
   *  as 4+4 under a command-6 leader gave only 4). The counter change, executed already, is in c[0]. */
  static List<GamePiece> formationMade(Data.Space s, List<GamePiece> stack, Command[] c) {
    c[0] = new NullCommand();
    final List<GamePiece> f = formation(stack);
    final List<GamePiece> leaders = new ArrayList<>(), us = new ArrayList<>();
    for (GamePiece g : f) if (isLeader(g)) leaders.add(g);
    for (GamePiece g : stack) if (isUnit(g)) us.add(g);
    final int target = Math.min(formationLimit(leaders), units(us));
    if (units(f) >= target || s == null) return f;
    final String ids = resolve(spec(s, leaders, want(us, target)), c);
    return ids == null ? f : byIds(ids);
  }

  /** How many units the largest formation holds (for prompts: counters are broken down when it acts). */
  static int formationUnits(List<GamePiece> stack) {
    final List<GamePiece> leaders = new ArrayList<>(), us = new ArrayList<>();
    for (GamePiece g : stack) if (isLeader(g) && !Engine.name(g).equals(Engine.prop("Gout"))) leaders.add(g); else if (isUnit(g)) us.add(g);
    return Math.min(formationLimit(leaders), units(us));
  }

  static Command place(GamePiece g, Data.Space s) {
    final Map m = Engine.map(Religion.EUROPE);
    return m.placeOrMerge(g, new Point(s.x, s.y));
  }

  /** The moving formation enters the destination (13.1 step 5), then avoid battle, withdrawal or battle. */
  static Command arrive(boolean dummy) {
    final String[] p = pending();
    final String mover = p[1];
    final Data.Space to = Data.SPACES.get(p[3]);
    Command c = new NullCommand();
    for (GamePiece g : byIds(p[4])) c = c.append(place(g, to));
    c = c.append(checkSiege(Data.SPACES.get(p[2])));
    final boolean intercepted = p[5].contains("won:");
    final Set<String> enemies = new LinkedHashSet<>();
    for (String o : powersIn(to, false)) if (atWar(mover, o)) enemies.add(o);
    if (enemies.isEmpty()) {
      c = c.append(Engine.set("Land", ""));
      return c.append(afterEntry(mover, to));
    }
    if (intercepted) return c.append(battle(mover, to, p[2]));
    final String who = enemies.iterator().next();
    if (passive(who)) {   // 22.1, 22.6: 4 units or fewer withdraw into the fortifications, 5 or more fight
      final List<GamePiece> them = army(to, who, false);
      if (to.fortified() && units(them) <= 4) {
        c = c.append(Engine.set("Land", "avoid|" + mover + "|" + p[2] + "|" + p[3] + "|" + p[4] + "|" + who));
        c = c.append(Setup.say(The(who) + " in " + to.name + " has no impulse: 4 units or fewer, so they withdraw into the fortifications (22.1)."));
        return c.append(withdraw(who, mover, to, Data.SPACES.get(p[2]), them));
      }
      return c.append(Setup.say(The(who) + " in " + to.name + " has no impulse and holds its ground (22.1).")).append(battle(mover, to, p[2]));
    }
    c = c.append(Engine.set("Land", "avoid|" + mover + "|" + p[2] + "|" + p[3] + "|" + p[4] + "|" + who));
    return c.append(Setup.say(The(who) + " in " + to.name + " may avoid battle"
      + (canWithdraw(who, to) ? ", withdraw into the fortifications" : "") + " or fight (13.3, 13.4)."));
  }

  /** After entering a space with no enemy outside: a siege if enemy units are inside or the space is an empty enemy
   *  fortification (15). */
  static Command afterEntry(String mover, Data.Space to) {
    final String ctl = Engine.control(to);
    if (!to.fortified() || !atWar(mover, ctl)) return new NullCommand();
    final int inside = units(army(to, ctl, true));
    final int mine = units(army(to, mover, false));
    // 15.1: units joining a stack of the same power already besieging the space add to the siege; it did not begin
    // now, so the assault may still come this impulse, with the newcomers in it (Mark, 2026-12-12)
    if (mine > inside && besieged(to.name, ctl) && Arrays.asList(Engine.prop("Sieges").split(";")).contains(to.name + ":" + mover)) {
      return Setup.say(The(mover) + " joins the siege of " + to.name + ": " + mine + " units outside (15.1).");
    }
    if (mine > inside) {
      Command c = setBesieged(to.name, ctl, true);
      c = c.append(Engine.set("NewSieges", Engine.prop("NewSieges") + ";" + to.name + ":" + mover));
      c = c.append(Engine.set("Sieges", Engine.prop("Sieges") + ";" + to.name + ":" + mover));
      return c.append(Setup.say(to.name + " is under siege by " + the(mover) + " (15)."));
    }
    return Setup.say(The(mover) + " does not outnumber the units inside " + to.name + ": no siege (15).");
  }

  static boolean canWithdraw(String who, Data.Space to) {
    return to.fortified() && allied(who, Engine.control(to)) && units(army(to, who, false)) <= 4;
  }

  /** Legal spaces to avoid battle into (13.3). */
  static List<Data.Space> avoidSpaces(String who, Data.Space at, Data.Space vacated) {
    final List<Data.Space> out = new ArrayList<>();
    for (String n : at.adjacent) {
      final Data.Space s = Data.SPACES.get(n);
      if (s == vacated || unrest(s) || !twoPlayerMove(who, s) || !friendly(who, s) || "Independent".equals(Engine.control(s)) && !"Independent".equals(who)) continue;
      if (hasEnemy(who, s)) continue;
      out.add(s);
    }
    return out;
  }

  /** The defender answers: act("avoid", space), act("withdraw") or act("fight"). */
  static Command respond(String how, String space, Random rng) {
    final String[] p = pending();
    if (p == null || !"avoid".equals(p[0])) return Engine.refuse("There is no battle to answer.");
    if (Combat.window() != null) return Engine.refuse("The battle is under way: Combat cards first (14).");
    final String who = p[5], mover = p[1];
    if (!Engine.mayAct(who)) return Engine.refuse("You don't play " + the(who) + ".");
    final Data.Space to = Data.SPACES.get(p[3]), from = Data.SPACES.get(p[2]);
    final List<GamePiece> mine = army(to, who, false);
    Command c = new NullCommand();
    switch (how) {
      case "avoid": {
        final Data.Space dest = Data.SPACES.get(space);
        if (dest == null || !avoidSpaces(who, to, from).contains(dest)) return Engine.refuse(The(who) + " may not avoid battle into " + space + " (13.3).");
        final int[] d = Religion.roll(rng, 2);
        final int bonus = bestBattle(mine) + ("Ottoman".equals(who) && cavalry(mine) ? 1 : 0)
                          - (!"Ottoman".equals(who) && cavalry(byIds(p[4])) ? 1 : 0);
        final int t = d[0] + d[1] + bonus;
        c = c.append(Setup.say(The(who) + " tries to avoid battle into " + dest.name + ": rolls " + d[0] + "+" + d[1]
          + modText(who, mine, byIds(p[4])) + " = " + t + (t >= 9 ? ", success (13.3)." : ", fails (13.3).")));
        if (t >= 9) {
          for (GamePiece g : mine) c = c.append(place(g, dest));
          c = c.append(Engine.set("Land", ""));
          return c.append(afterEntry(mover, to));
        }
        return c.append(battle(mover, to, from.name));
      }
      case "withdraw": {
        if (!canWithdraw(who, to)) return Engine.refuse("Withdrawing needs a fortified space " + the(who) + " or an ally controls, with 4 units or fewer (13.4).");
        return withdraw(who, mover, to, from, mine);
      }
      case "fight": return c.append(battle(mover, to, from.name));
      default: return Engine.refuse("Answer avoid, withdraw or fight.");
    }
  }

  /** Inactive minor powers and independent units: no impulse of their own (22.1, 22.6). */
  static boolean passive(String who) {
    return "Independent".equals(who) || (Minor.MINORS.contains(who) && Minor.ally(who).isEmpty());
  }

  /** The defenders withdraw into the fortifications (13.4); a siege if the mover outnumbers them. */
  static Command withdraw(String who, String mover, Data.Space to, Data.Space from, List<GamePiece> mine) {
    Command c = new NullCommand();
    {
        c = c.append(Setup.say(The(who) + " withdraws " + names(mine) + " into the fortifications of " + to.name + " (13.4)."));
        c = c.append(setBesieged(to.name, who, true));
        c = c.append(Engine.set("Land", ""));
        final int out = units(army(to, mover, false));
        if (out > units(mine)) {
          c = c.append(Engine.set("NewSieges", Engine.prop("NewSieges") + ";" + to.name + ":" + mover));
          c = c.append(Engine.set("Sieges", Engine.prop("Sieges") + ";" + to.name + ":" + mover));
          return c.append(Setup.say(to.name + " is under siege by " + the(mover) + " (15)."));
        }
        c = c.append(setBesieged(to.name, who, true));
        c = c.append(Setup.say(The(mover) + " does not outnumber them: it moves on with its CP, or falls back to " + from.name + " (13.4)."));
        for (GamePiece g : army(to, mover, false)) c = c.append(place(g, from));
        return c;
    }
  }

  // ------------------------------------------------------------------ Field Battle (14)

  static Command battle(String att, Data.Space at, String entered) {
    return Engine.set("GarrisonAsked", "").append(Engine.set("GarrisonKeep", "")).append(Combat.start("field", att, at.name, entered));
  }

  /** The units inside a besieged space that a relief force of the same power may take into its battle (15.2): those
   *  of the power inside, less the formation that just entered. Empty when there is no relief battle. */
  static List<GamePiece> garrison(Data.Space at, String att) {
    final List<GamePiece> out = new ArrayList<>();
    if (!besieged(at.name, att)) return out;
    final String[] lp = pending();
    final Set<String> came = new LinkedHashSet<>();
    if (lp != null && lp.length > 4 && at.name.equals(lp[3])) came.addAll(Arrays.asList(lp[4].split(",")));
    for (GamePiece g : army(at, att, true)) if (!came.contains(g.getId())) out.add(g);
    return out;
  }

  /** The field battle itself (14), with the Combat cards declared (mods, see Combat). */
  static Command battle(String att, Data.Space at, String entered, String mods) {
    final Random rng = Engine.rng();
    final boolean relief = besieged(at.name, att);
    // 15.2: a relief force is the formation that just entered; the rest of its power in the space started inside the
    // fortifications (Mark's game, Bordeaux: every French unit had counted as inside, so the relief force never retreated)
    final String[] lp = pending();
    final List<GamePiece> came = new ArrayList<>();
    if (relief && lp != null && lp.length > 4 && at.name.equals(lp[3])) {
      for (GamePiece g : byIds(lp[4])) if (Religion.at(at).contains(g)) came.add(g);
    }
    final List<GamePiece> a = relief ? came : army(at, att, false);
    final List<GamePiece> inside = new ArrayList<>();
    final boolean keep = at.name.equals(Engine.prop("GarrisonKeep"));   // withheld (15.2)
    if (relief && !keep) for (GamePiece g : army(at, att, true)) if (!came.contains(g)) inside.add(g);
    final List<GamePiece> d = new ArrayList<>();
    final Set<String> defenders = new LinkedHashSet<>();
    for (GamePiece g : army(at, null, false)) if (atWar(att, owner(g))) { d.add(g); defenders.add(owner(g)); }
    final Command[] made = new Command[1];
    final List<GamePiece> af = new ArrayList<>(formationMade(at, a, made));
    af.addAll(inside);   // 15.2: units inside join a relief force's battle, even beyond the formation limit
    final List<GamePiece> all = new ArrayList<>(a);
    all.addAll(inside);
    // 14: excess units beyond the moving formation roll no dice (500th); in the 2010 rules every attacking unit fights
    if (Cards.originalEdition()) { af.clear(); af.addAll(army(at, att, false)); af.addAll(inside); }
    final String def = String.join(" and ", defenders);
    final String def1 = defenders.isEmpty() ? "" : defenders.iterator().next();
    // Tercios (30): the Hapsburgs gain 3 dice hitting on 4-6, or, played against them, roll 3 fewer
    int aT = 0, dT = 0, aCut = 0, dCut = 0;
    for (String side : List.of("A", "D")) {
      if (!Combat.has(mods, side, 30)) continue;
      final String pw = "A".equals(side) ? att : def1;
      if ("Hapsburg".equals(pw)) { if ("A".equals(side)) aT = 3; else dT = 3; }
      else if ("A".equals(side)) dCut = 3; else aCut = 3;
    }
    // 14: excess units beyond the moving formation roll no dice (500th); the 2010 rules let every attacking unit roll
    int an = Math.max(0, units(af) + bestBattle(all) + Combat.extra(mods, "A", att, "field") - aCut);
    int dn = Math.max(0, units(d) + bestBattle(d) + 1 + Combat.extra(mods, "D", def1, "field") - dCut);
    Command c = made[0];
    int[] ar, dr;
    int ah, dh;
    final boolean aFirst = Combat.has(mods, "A", 29), dFirst = !aFirst && Combat.has(mods, "D", 29);
    int aEarly = 0, dEarly = 0;   // Surprise Attack hits already taken before the other side counts its dice
    final String[] pre = Combat.takePreset();
    if (pre == null) tercioNote = "";
    if (pre != null) {   // Janissaries (card 1): the rolls already seen (14 step 7), and 5 more Ottoman dice if it was played
      ar = Combat.ints(pre[0]); dr = Combat.ints(pre[1]);
      ah = Debate.hits(ar) + Integer.parseInt(pre[2]); dh = Debate.hits(dr) + Integer.parseInt(pre[3]);
      an = ar.length; dn = dr.length;
    }
    else if (aFirst) {
      // Surprise Attack (29): that side rolls first; its hits come off before the other side counts its dice
      ar = Religion.roll(rng, an, "field battle in " + at.name + ", " + att); ah = Debate.hits(ar) + tercio(rng, aT);
      final int left = units(d) - Math.min(ah, units(d));
      dn = left == 0 ? 0 : Math.max(0, left + bestBattle(d) + 1 + Combat.extra(mods, "D", def1, "field") - dCut);
      dr = Religion.roll(rng, dn, "field battle in " + at.name + ", the defenders"); dh = Debate.hits(dr) + (dn > 0 ? tercio(rng, dT) : 0);
    }
    else if (dFirst) {
      dr = Religion.roll(rng, dn, "field battle in " + at.name + ", the defenders"); dh = Debate.hits(dr) + tercio(rng, dT);
      final int left = units(af) - Math.min(dh, units(af));
      an = left == 0 ? 0 : Math.max(0, left + bestBattle(army(at, att, null)) + Combat.extra(mods, "A", att, "field") - aCut);
      ar = Religion.roll(rng, an, "field battle in " + at.name + ", " + att); ah = Debate.hits(ar) + (an > 0 ? tercio(rng, aT) : 0);
    }
    else {
      ar = Religion.roll(rng, an, "field battle in " + at.name + ", " + att); dr = Religion.roll(rng, dn, "field battle in " + at.name + ", the defenders");
      ah = Debate.hits(ar) + tercio(rng, aT); dh = Debate.hits(dr) + tercio(rng, dT);
    }
    // Janissaries' 5 more dice change nothing once the Ottoman has already eliminated every enemy unit and won (Mark)
    final boolean decided = "Ottoman".equals(att) ? ah >= units(d) && ah > dh : dh >= units(af) && dh >= ah;
    if (pre == null && !decided && Combat.janissaries(att, defenders, mods)) {
      final String sa = aFirst ? "Surprise Attack: " + the(att) + " rolled first. " : dFirst ? "Surprise Attack: " + the(def) + " rolled first. " : "";
      return c.append(Combat.janissaryWindow("field", att, at.name, entered, mods, ar, dr, ah - Debate.hits(ar), dh - Debate.hits(dr),
        sa + "Field battle in " + at.name + " (14): " + the(att) + " rolls " + an + " dice " + Arrays.toString(ar) + ", " + ah + " hits; "
        + the(def) + " rolls " + dn + " dice (1 for defending) " + Arrays.toString(dr) + ", " + dh + " hits." + tercioNote));
    }
    if (aFirst) {
      aEarly = ah;
      c = c.append(Setup.say("Surprise Attack: " + the(att) + " rolls first, " + an + " dice " + Arrays.toString(ar) + ", " + ah + " hits."));
      c = c.append(lose(d, Math.min(ah, units(d)), def));
    }
    else if (dFirst) {
      dEarly = dh;
      c = c.append(Setup.say("Surprise Attack: " + the(def) + " rolls first, " + dn + " dice " + Arrays.toString(dr) + ", " + dh + " hits."));
      c = c.append(lose(af, Math.min(dh, units(af)), att));
    }
    String jan = "";   // the Janissaries' answer, said once after the rolls already shown (Fable review L8)
    if (pre != null) {   // 14 step 7: the Janissaries' dice count after both sides have rolled
      if (Combat.has(mods, "A", 1)) { final int[] x = Religion.roll(rng, 5, "Janissaries in " + at.name); ar = Combat.concat(ar, x); ah += Debate.hits(x); an += 5; jan = "Janissaries: 5 more dice " + Arrays.toString(x) + ", " + Debate.hits(x) + " hits; " + the(att) + " " + ah + " hits in all. "; }
      if (Combat.has(mods, "D", 1)) { final int[] x = Religion.roll(rng, 5, "Janissaries in " + at.name); dr = Combat.concat(dr, x); dh += Debate.hits(x); dn += 5; jan = "Janissaries: 5 more dice " + Arrays.toString(x) + ", " + Debate.hits(x) + " hits; " + the(def) + " " + dh + " hits in all. "; }
      if (jan.isEmpty()) jan = "Janissaries not played. ";
    }
    c = c.append(Luck.hits(att, ar)).append(Luck.hits(def, dr));   // luck: hits against the average (Mark, 2026-12-12)
    final boolean attWins = ah > dh || units(d) == 0;   // e.g. every defender bribed away (Mercenaries Bribed, 26): nobody is left to hold the space
    // the side that rolled first for Surprise Attack (29) is not shown rolling again (Mark, 2026-12-13): its roll is above
    final String aSays = aFirst && pre == null ? the(att) + " rolled first (Surprise Attack, above): " + ah + (ah == 1 ? " hit" : " hits")
                       : the(att) + " rolls " + an + (an == 1 ? " die " : " dice ") + Arrays.toString(ar) + ", " + ah + (ah == 1 ? " hit" : " hits");
    final String dSays = dFirst && pre == null ? the(def) + " rolled first (Surprise Attack, above): " + dh + (dh == 1 ? " hit. " : " hits. ")
                       : the(def) + " rolls " + dn + " dice (1 for defending) " + Arrays.toString(dr) + ", " + dh + (dh == 1 ? " hit. " : " hits. ");
    final String outcome = attWins ? The(att) + " wins." : The(def) + " wins" + (ah == dh ? " (ties go to the defender)." : ".");
    c = c.append(Setup.say(pre != null ? "Field battle in " + at.name + " (14): " + jan + outcome
      : "Field battle in " + at.name + " (14): " + (dFirst ? dSays + aSays + ". " : aSays + "; " + dSays) + outcome + tercioNote));
    // 14 step 9: casualties; if both sides would be wiped out the side with more dice keeps 1 (the defender on equal dice)
    final List<GamePiece> afNow = new ArrayList<>(army(at, att, null)), dNow = new ArrayList<>();
    for (GamePiece g : army(at, null, false)) if (atWar(att, owner(g))) dNow.add(g);
    int al = aFirst || dFirst ? Math.min(dh - dEarly, units(afNow)) : Math.min(dh, units(af));
    int dl = aFirst || dFirst ? Math.min(ah - aEarly, units(dNow)) : Math.min(ah, units(d));
    if (!aFirst && !dFirst && al == units(af) && dl == units(d) && units(af) > 0 && units(d) > 0) {
      if (an > dn) al--; else dl--;
    }
    if (relief && units(inside) > 0) c = c.append(Setup.say("Relief force: the " + units(inside) + " unit" + (units(inside) == 1 ? "" : "s") + " inside " + at.name + " join (15.2)."));
    final String[] rest = {at.name, att, String.join(",", defenders), entered == null ? "" : entered, String.valueOf(attWins), String.valueOf(relief),
                           ids(came), String.valueOf(ah == dh)};
    // 14 step 9: each side takes its losses; a person whose choice matters picks them (the rules example: "the Ottoman
    // chooses to eliminate the cavalry unit and 4 regulars"), a bot takes the cheapest first
    final List<GamePiece> aSide = aFirst || dFirst ? afNow : af, dSide = aFirst || dFirst ? dNow : d;
    if (choosing(aSide, al, att, relief)) return c.append(askLosses(att, at, al, "A", dl, aSide, rest));
    c = c.append(lose(aSide, al, att));
    if (choosing(dSide, dl, chooser(defenders), relief)) return c.append(askLosses(chooser(defenders), at, dl, "D", 0, dSide, rest));
    return c.append(lose(dSide, dl, def)).append(afterLosses(rest));
  }

  /** The rest of a field battle once both sides have taken their losses (14 steps 10-12; 15.2; 16.3 step 4). */
  static Command afterLosses(String[] rest) {
    final Data.Space at = Data.SPACES.get(rest[0]);
    final String att = rest[1], entered = rest[3].isEmpty() ? null : rest[3];
    final Set<String> defenders = new LinkedHashSet<>(Arrays.asList(rest[2].split(",")));
    final boolean attWins = Boolean.parseBoolean(rest[4]), relief = Boolean.parseBoolean(rest[5]);
    Command c = new NullCommand();
    if (relief && attWins) {
      // 15.2: the besiegers retreat and the siege is broken
      c = c.append(setBesieged(at.name, att, false));
      c = c.append(Setup.say("The siege of " + at.name + " is broken (15.2)."));
    }
    if (relief && !attWins) return c.append(reliefLost(at, att, defenders, entered, rest.length > 6 ? rest[6] : "", rest.length > 7 && Boolean.parseBoolean(rest[7])))
                                     .append(Engine.set("Land", "")).append(Minor.hungaryCheck());
    final Command cap = capture(at, attWins ? defenders : Set.of(att), attWins ? att : defenders.iterator().next());
    c = c.append(cap);
    c = c.append(Engine.set("Land", ""));
    if (attWins) {
      final Command r = retreatOrStay(defenders, at, entered == null ? null : Data.SPACES.get(entered), false);
      c = c.append(r);
      final String ctlAt = Engine.control(at);
      // 14 step 12: a passive defender withdrew inside (22.1) but the winners don't outnumber it: no siege, they retreat (15.3)
      if (at.fortified() && besieged(at.name, ctlAt) && passive(ctlAt) && units(army(at, att, false)) <= units(army(at, ctlAt, true))) c = c.append(breakSiege(att, at));
      else c = c.append(afterEntry(att, at));
    }
    else if (at.name.equals(Engine.prop("Transported"))) {
      // 16.3 step 4: a formation beaten in the port at the end of a naval transport is eliminated, its leaders captured
      final List<GamePiece> left = army(at, att, false);
      c = c.append(Setup.say(The(att) + " lost the battle at the end of a naval transport: its units there are eliminated (16.3)."));
      c = c.append(lose(left, units(left), att)).append(capture(at, Set.of(att), defenders.iterator().next()));
    }
    else c = c.append(retreatOrStay(Set.of(att), at, entered == null ? null : Data.SPACES.get(entered), true));
    // 22.5 at the end of the field battle, also when losses were chosen or Janissaries waited (Mark's game, 2026-12-12:
    // Hungary was left with 1 regular in Buda and the defeat came only at a later assault)
    return c.append(Minor.hungaryCheck());
  }

  /** 15.2, a relief force that lost: units that began inside stay inside; on equal hits relief units may join them up to 4
   *  units inside in all; the other relief units retreat as 14.1; if no relief unit is left, its army leaders are captured
   *  and there is no retreat. The FAQ: units that sortied from inside never leave with the relief force. */
  static Command reliefLost(Data.Space at, String att, Set<String> defenders, String entered, String reliefIds, boolean equal) {
    Command c = new NullCommand();
    final List<GamePiece> rel = new ArrayList<>(), in = new ArrayList<>();
    final Set<String> ids = new LinkedHashSet<>(Arrays.asList(reliefIds.split(",")));
    for (GamePiece g : army(at, att, null)) (ids.contains(g.getId()) ? rel : in).add(g);
    final String winner = chooser(defenders);
    if (units(rel) == 0) {
      for (GamePiece g : rel) {
        if (!isLeader(g)) continue;
        c = c.append(captured(g, at, winner, ": the relief force was destroyed (15.2)."));
      }
      return c;
    }
    final List<GamePiece> go = new ArrayList<>(rel), stay = new ArrayList<>();
    if (equal) {   // up to 4 units inside in all, relief units included
      int room = 4 - units(in);
      for (GamePiece g : rel) if (isUnit(g) && strength(g) <= room) { stay.add(g); room -= strength(g); }
      if (!stay.isEmpty()) for (GamePiece g : rel) if (isLeader(g)) stay.add(g);
      go.removeAll(stay);
      if (!stay.isEmpty()) c = c.append(Setup.say(The(att) + " takes " + names(stay) + " into the fortifications of " + at.name + " (15.2: equal hits, 4 units at most inside)."));
    }
    if (go.isEmpty()) return c;
    return c.append(retreatOrStay(Set.of(att), at, entered == null ? null : Data.SPACES.get(entered), true, go));
  }

  /** The power that picks a defending side's losses: its first major power, else its first power. */
  static String chooser(Set<String> defenders) {
    for (String d : defenders) if (Data.MAJORS.contains(d)) return d;
    return defenders.isEmpty() ? "" : defenders.iterator().next();
  }

  /** Whether a person picks these losses: a person plays the power, the losses are not the whole side, and the side
   *  holds more than one kind of unit (or units of more than one power). Relief battles keep the cheapest-first order. */
  static boolean choosing(List<GamePiece> side, int n, String who, boolean relief) {
    if (n <= 0 || relief || n >= units(side) || who.isEmpty() || Bot.plays(who) || !Engine.enforced()) return false;
    return lossKinds(side).size() > 1;
  }

  /** The units of a side by kind ("Hapsburg regular", "Hungary regular", "Ottoman cavalry"...), in units. */
  static java.util.Map<String, Integer> lossKinds(List<GamePiece> side) {
    final java.util.Map<String, Integer> out = new LinkedHashMap<>();
    for (String k : List.of("mercenary", "cavalry", "regular")) {
      for (GamePiece g : side) if (k.equals(kind(g))) {
        final Matcher m = UNIT.matcher(Engine.name(g));
        m.matches();
        out.merge(m.group(1) + " " + k, strength(g), Integer::sum);
      }
    }
    return out;
  }

  private static String wire(java.util.Map<String, Integer> kinds) {
    final List<String> out = new ArrayList<>();
    for (java.util.Map.Entry<String, Integer> e : kinds.entrySet()) out.add(e.getKey() + "=" + e.getValue());
    return String.join(";", out);
  }

  private static java.util.Map<String, Integer> unwire(String w) {
    final java.util.Map<String, Integer> out = new LinkedHashMap<>();
    for (String x : w.split(";")) if (x.contains("=")) out.put(x.substring(0, x.indexOf('=')), Integer.parseInt(x.substring(x.indexOf('=') + 1)));
    return out;
  }

  /** Land = losses|who|space|left|stage (A, then D)|defender losses still to take|kinds left (Kind=n;...)|rest of the battle (~). */
  private static Command askLosses(String who, Data.Space at, int n, String stage, int next, List<GamePiece> side, String[] rest) {
    return Engine.set("Land", String.join("|", "losses", who, at.name, String.valueOf(n), stage, String.valueOf(next), wire(lossKinds(side)), String.join("~", rest)))
           .append(Setup.say(The(who) + " chooses " + n + " loss" + (n > 1 ? "es" : "") + " in " + at.name + " (14 step 9)."));
  }

  /** The units of this kind in the space that fought (not besieged). */
  private static List<GamePiece> ofKind(Data.Space at, String kindKey, boolean besieged) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : army(at, null, besieged)) {
      if (!isUnit(g)) continue;
      final Matcher m = UNIT.matcher(Engine.name(g));
      if (m.matches() && kindKey.equals(m.group(1) + " " + kind(g))) out.add(g);
    }
    return out;
  }

  /** The choices for the losses step: {label, action, args...}. */
  static List<String[]> lossChoices() {
    final String[] p = pending();
    final List<String[]> out = new ArrayList<>();
    if (p == null || !"losses".equals(p[0])) return out;
    final java.util.Map<String, Integer> kinds = unwire(p[6]);
    out.add(new String[] {"The cheapest first (mercenaries, cavalry, regulars)", "loss", "cheapest"});
    for (java.util.Map.Entry<String, Integer> e : kinds.entrySet()) {
      if (e.getValue() > 0) out.add(new String[] {"Lose 1 " + e.getKey() + " (" + e.getValue() + " left)", "loss", e.getKey()});
    }
    return out;
  }

  static String lossTitle() {
    final String[] p = pending();
    return p == null ? "" : p[1] + ": choose " + p[3] + " loss" + ("1".equals(p[3]) ? "" : "es") + " in " + p[2] + " (14 step 9)";
  }

  /** act("loss", kind | "cheapest"): one loss of that kind, or all the losses left, cheapest first (14 step 9). */
  static Command loss(String what) {
    final String[] p = pending();
    if (p == null || !"losses".equals(p[0])) return Engine.refuse("No losses to choose.");
    if (!Engine.mayAct(p[1])) return Engine.refuse(The(p[1]) + " chooses its losses (14 step 9).");
    final Data.Space at = Data.SPACES.get(p[2]);
    final java.util.Map<String, Integer> kinds = unwire(p[6]);
    final boolean inside = "SD".equals(p[4]);   // an assault's defenders are inside the fortifications
    int left = Integer.parseInt(p[3]);
    Command c = new NullCommand();
    if ("cheapest".equals(what)) {
      final List<GamePiece> side = new ArrayList<>();
      for (String k : kinds.keySet()) if (kinds.get(k) > 0) side.addAll(ofKind(at, k, inside));
      c = c.append(lose(side, left, p[1]));
      left = 0;
    }
    else {
      if (kinds.getOrDefault(what, 0) <= 0) return Engine.refuse("No " + what + " left to lose here (14 step 9).");
      final List<GamePiece> those = ofKind(at, what, inside);
      if (those.isEmpty()) return Engine.refuse("No " + what + " in " + at.name + ".");
      c = c.append(rebuild(those, what, units(those) - 1)).append(Setup.say(The(p[1]) + " loses 1 " + what + " in " + at.name + " (14 step 9)."));
      kinds.put(what, kinds.get(what) - 1);
      left--;
    }
    if (left > 0 && kinds.values().stream().anyMatch(v -> v > 0)) {
      return c.append(Engine.set("Land", String.join("|", p[0], p[1], p[2], String.valueOf(left), p[4], p[5], wire(kinds), p[7])));
    }
    final String[] rest = p[7].split("~", -1);
    if ("SA".equals(p[4]) || "SD".equals(p[4])) {   // an assault (15.1 step 9)
      final String pw = rest[1], ctl = rest[2];
      final int ah = Integer.parseInt(rest[3]);
      c = c.append(Engine.set("Land", ""));
      if ("SA".equals(p[4])) {
        final List<GamePiece> d = army(at, ctl, true);
        final int dl = Math.min(Integer.parseInt(p[5]), units(d));
        if (choosing(d, dl, ctl, false)) return c.append(askLosses(ctl, at, dl, "SD", 0, d, rest));
        c = c.append(lose(d, dl, ctl));
      }
      return c.append(assaultTail(pw, at, ah)).append(Minor.hungaryCheck());   // 22.5, at the end of the assault
    }
    if ("A".equals(p[4])) {
      // the attacker is done: now the defenders' losses (14 step 9)
      final Set<String> defenders = new LinkedHashSet<>(Arrays.asList(rest[2].split(",")));
      final List<GamePiece> dNow = new ArrayList<>();
      for (GamePiece g : army(at, null, false)) if (defenders.contains(owner(g))) dNow.add(g);
      final int dl = Math.min(Integer.parseInt(p[5]), units(dNow));
      final String who = chooser(defenders);
      if (choosing(dNow, dl, who, Boolean.parseBoolean(rest[5]))) return c.append(Engine.set("Land", "")).append(askLosses(who, at, dl, "D", 0, dNow, rest));
      c = c.append(lose(dNow, dl, String.join(" and ", defenders)));
    }
    return c.append(Engine.set("Land", "")).append(afterLosses(rest));
  }

  /** Eliminates n land units from a side: mercenaries first, then cavalry, then regulars, the cheapest first (the
   *  owner's choice in 14 step 9; the rules' own example has the Ottoman take its cavalry before its regulars; this order
   *  is stated in the log). Pieces are broken into smaller ones as needed (5.2). */
  static Command lose(List<GamePiece> side, int n, String who) { return lose(side, n, who, "14 step 9"); }

  /** rule: where the losses come from ("15.1 step 9" in an assault; Fable review L17). */
  static Command lose(List<GamePiece> side, int n, String who, String rule) {
    if (n <= 0) return new NullCommand();
    Command c = Setup.say(The(who) + " loses " + n + " unit" + (n > 1 ? "s" : "") + " (" + rule + "; the cheapest first: mercenaries, then cavalry, then regulars).");
    for (String k : List.of("mercenary", "cavalry", "regular")) {
      final java.util.Map<String, List<GamePiece>> byType = new LinkedHashMap<>();
      for (GamePiece g : side) if (k.equals(kind(g))) {
        final Matcher m = UNIT.matcher(Engine.name(g));
        m.matches();
        byType.computeIfAbsent(m.group(1) + " " + k, x -> new ArrayList<>()).add(g);
      }
      for (java.util.Map.Entry<String, List<GamePiece>> e : byType.entrySet()) {
        if (n <= 0) break;
        final int have = units(e.getValue());
        final int take = Math.min(have, n);
        n -= take;
        c = c.append(rebuild(e.getValue(), e.getKey(), have - take));
      }
    }
    return c;
  }

  /** Replaces these pieces by pieces of the same type totalling n (5.2). */
  static Command rebuild(List<GamePiece> pieces, String type, int n) {
    Command c = new NullCommand();
    if (pieces.isEmpty()) return c;
    final Point at = pieces.get(0).getPosition();
    for (GamePiece g : pieces) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    for (int d : DENOMS.getOrDefault(type, List.of(1))) {
      while (n >= d) {
        final GamePiece g = Religion.clone(type + " (" + d + ")");
        if (g == null) break;
        c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(g, at));
        n -= d;
      }
    }
    return c;
  }

  /** 14 step 10: leaders of a side with no land units left are captured, to the winner's power card. */
  static Command capture(Data.Space at, Set<String> losers, String winner) {
    Command c = new NullCommand();
    for (String l : losers) {
      final List<GamePiece> left = army(at, l, false);
      if (units(left) > 0) continue;
      for (GamePiece g : left) {
        if (!isLeader(g)) continue;
        c = c.append(captured(g, at, winner, " (14 step 10)."));
      }
    }
    return c;
  }

  /** A leader taken by winner. A major power, or a minor's major ally, keeps him on its power card (14 step 10).
   *  FAQ (Buda): independents and inactive minor powers never capture a leader; he goes to the nearest fortified
   *  space his power controls, or his capital (as 15.1 step 11). */
  static Command captured(GamePiece g, Data.Space at, String winner, String tail) {
    String holder = ORDER.contains(winner) ? winner : Minor.ally(winner);
    if (holder != null && !holder.isEmpty()) return Setup.say(Engine.name(g) + " is captured by " + the(holder) + tail).append(toCard(g, holder));
    final String pw = Minor.unitPower(g);
    final Data.Space to = Minor.nearestBySea(at, o -> o != at && pw.equals(Engine.control(o)) && o.fortified());
    final String who = "Independent".equals(winner) ? "an independent space" : winner + ", an inactive minor power,";
    if (to == null) {
      final Command r = new RemovePiece(g);
      r.execute();
      return r.append(Setup.say(Engine.name(g) + " can't be captured by " + who + " and has no fortified space to go to: removed (FAQ, 15.1 step 11)."));
    }
    return place(g, to).append(Setup.say(Engine.name(g) + " can't be captured by " + who + ": he goes to " + to.name + " (FAQ, 15.1 step 11)."));
  }

  static Command toCard(GamePiece g, String power) {
    final Map m = Engine.map("Power Cards");
    final int[] at = Setup.region("Power Cards", (power.equals("England") ? "English" : power.equals("France") ? "French" : power)
                                  + " Bonus VP: " + power);
    return m == null || at == null ? new NullCommand() : m.placeOrMerge(g, new Point(at[0], at[1]));
  }

  /** Why a beaten attacker can't go back where it came from (14.1), for the log; "" for a defender. */
  static String noRetreatWhy(String who, Data.Space at, Data.Space entered, boolean attackerLost) {
    if (!attackerLost || entered == null) return "";
    if (unrest(entered)) return " (" + entered.name + ", where it came from, is in unrest)";
    if (hasEnemy(who, entered)) return " (" + entered.name + ", where it came from, holds enemy units)";
    if (!friendly(who, entered)) return " (" + entered.name + ", where it came from, is " + ("Independent".equals(Engine.control(entered)) ? "independent" : the(Engine.control(entered)) + "-controlled") + ")";
    return "";
  }

  /** Legal retreat spaces (14.1). */
  static List<Data.Space> retreatSpaces(String who, Data.Space at, Data.Space entered, boolean attackerLost) {
    final List<Data.Space> out = new ArrayList<>();
    if (attackerLost) {
      // 14.1: the attacker goes back where it came from, if that space meets the restrictions
      if (entered != null && !unrest(entered) && !hasEnemy(who, entered) && friendly(who, entered)) out.add(entered);
      return out;
    }
    for (String n : at.adjacent) {
      final Data.Space s = Data.SPACES.get(n);
      if (s == entered || unrest(s) || hasEnemy(who, s) || !friendly(who, s) || !twoPlayerMove(who, s)) continue;
      out.add(s);
    }
    return out;
  }

  /** The losers retreat: at once if there is one choice, else the owner chooses (pending Land retreat). */
  static Command retreatOrStay(Set<String> losers, Data.Space at, Data.Space entered, boolean attackerLost) {
    return retreatOrStay(losers, at, entered, attackerLost, null);
  }

  /** only: the pieces that retreat (a relief force, 15.2), else the losers' units outside the fortifications. */
  static Command retreatOrStay(Set<String> losers, Data.Space at, Data.Space entered, boolean attackerLost, List<GamePiece> only) {
    Command c = new NullCommand();
    for (String who : losers) {
      final List<GamePiece> left = only != null ? only : army(at, who, false);
      if (left.isEmpty()) continue;
      if (passive(who) && !attackerLost) {   // 22.1: no retreat; up to 4 units withdraw into the fortifications, the rest are eliminated
        final int keep = at.fortified() ? Math.min(4, units(left)) : 0;
        c = c.append(Setup.say(The(who) + " does not retreat: " + (keep > 0 ? keep + " unit" + (keep > 1 ? "s" : "") + " withdraw into the fortifications of " + at.name
                                                                                 + (units(left) > keep ? ", the rest are eliminated" : "") : "its units are eliminated") + " (22.1)."));
        c = c.append(lose(left, units(left) - keep, who));
        if (keep > 0) c = c.append(setBesieged(at.name, who, true));
        continue;
      }
      c = c.append(Engine.set("Beaten", Engine.prop("Beaten") + "," + at.name + ":" + who));
      final List<Data.Space> to = retreatSpaces(who, at, entered, attackerLost);
      if (!attackerLost && at.fortified() && who.equals(Engine.control(at)) && Data.MAJORS.contains(who) && units(left) > 0) {
        // 14.1: the power controlling a fortified space that lost the battle may withdraw up to 4 land units and any
        // army leaders into the fortifications; the rest retreat to one adjacent space (or are eliminated)
        c = c.append(Engine.set("Land", "retreat|" + who + "|" + at.name + "|" + (entered == null ? "" : entered.name) + "|" + ids(left) + "|W"));
        return c.append(Setup.say(The(who) + " chooses whether to withdraw up to 4 units into the fortifications of " + at.name
          + " and where the rest retreat (14.1)."));
      }
      if (to.isEmpty()) {
        c = c.append(Setup.say(The(who) + " has nowhere to retreat" + noRetreatWhy(who, at, entered, attackerLost) + ": its units are eliminated and its army leaders captured (14.1)."));
        c = c.append(lose(left, units(left), who));
        String winner = "";
        for (GamePiece g : army(at, null, false)) if (atWar(who, owner(g))) { winner = owner(g); break; }
        if (!winner.isEmpty()) c = c.append(capture(at, Set.of(who), winner));
        continue;
      }
      if (to.size() == 1) {
        c = c.append(Setup.say(The(who) + " retreats " + names(left) + " to " + to.get(0).name + " (14.1)."));
        for (GamePiece g : left) c = c.append(place(g, to.get(0)));
        continue;
      }
      c = c.append(Engine.set("Land", "retreat|" + who + "|" + at.name + "|" + (entered == null ? "" : entered.name) + "|" + ids(left) + "|"));
      return c.append(Setup.say(The(who) + " chooses where to retreat from " + at.name + " (14.1)."));
    }
    return c;
  }

  /** act("retreat", space). */
  static Command retreat(String space) { return retreat(space, null); }

  /** act("retreat", "inside", n): 14.1, the controller withdraws n land units (regulars first) and all its army leaders
   *  into the fortifications; the rest retreat, by choice when there is more than one space. */
  static Command retreat(String space, String count) {
    final String[] p = pending();
    if (p == null || !"retreat".equals(p[0])) return Engine.refuse("No retreat to make.");
    if (!Engine.mayAct(p[1])) return Engine.refuse("You don't play " + the(p[1]) + ".");
    if ("inside".equals(space)) {
      if (p.length < 6 || !"W".equals(p[5])) return Engine.refuse("Only the power controlling the fortified space may withdraw into it after a battle (14.1).");
      final Data.Space at = Data.SPACES.get(p[2]);
      final List<GamePiece> all = byIds(p[4]);
      int n;
      try { n = Integer.parseInt(count == null ? "4" : count); } catch (NumberFormatException e) { return Engine.refuse("Name how many units withdraw."); }
      n = Math.max(0, Math.min(Math.min(4, n), units(all)));
      final List<GamePiece> leaders = new ArrayList<>(), units = new ArrayList<>();
      for (GamePiece g : all) if (isLeader(g)) leaders.add(g); else units.add(g);
      final Command[] cc = new Command[1];
      final String in = n == 0 ? ids(leaders) : resolve(spec(at, leaders, want(units, n)), cc);
      if (in == null) return Engine.refuse("The counters can't be made up for " + n + " units (5.2).");
      Command c = cc[0] == null ? new NullCommand() : cc[0];
      final List<GamePiece> inside = byIds(in);
      final List<GamePiece> rest = new ArrayList<>();
      for (GamePiece g : army(at, p[1], null)) if (!inside.contains(g)) rest.add(g);
      c = c.append(Setup.say(The(p[1]) + " withdraws " + names(inside) + " into the fortifications of " + at.name + " (14.1)."));
      c = c.append(setBesieged(at.name, p[1], true));
      if (rest.isEmpty()) return c.append(Engine.set("Land", "")).append(checkSiege(at));
      final List<Data.Space> to = retreatSpaces(p[1], at, p[3].isEmpty() ? null : Data.SPACES.get(p[3]), false);
      if (to.isEmpty()) {
        c = c.append(Setup.say(The(p[1]) + " has nowhere to retreat the rest: they are eliminated (14.1).")).append(lose(rest, units(rest), p[1]));
        return c.append(Engine.set("Land", "")).append(checkSiege(at));
      }
      if (to.size() == 1) {
        c = c.append(Setup.say(The(p[1]) + " retreats " + names(rest) + " to " + to.get(0).name + " (14.1)."));
        for (GamePiece g : rest) c = c.append(place(g, to.get(0)));
        return c.append(Engine.set("Land", "")).append(checkSiege(at));
      }
      return c.append(Engine.set("Land", "retreat|" + p[1] + "|" + p[2] + "|" + p[3] + "|" + ids(rest) + "|S"));
    }
    final Data.Space at = Data.SPACES.get(p[2]), dest = Data.SPACES.get(space);
    final List<Data.Space> ok = retreatSpaces(p[1], at, Data.SPACES.get(p[3]), false);
    if (dest == null || !ok.contains(dest)) return Engine.refuse(The(p[1]) + " may not retreat into " + space + " (14.1).");
    Command c = Setup.say(The(p[1]) + " retreats " + names(byIds(p[4])) + " to " + dest.name + " (14.1).");
    for (GamePiece g : byIds(p[4])) c = c.append(place(g, dest));
    c = c.append(Engine.set("Land", ""));
    // after a withdrawal (S) or with none (W): the attackers must outnumber those inside, or the siege is broken (14 step 12, 15.3)
    if (p.length > 5 && ("W".equals(p[5]) || "S".equals(p[5]))) {
      c = c.append(checkSiege(at));
    }
    return c;
  }

  // ------------------------------------------------------------------ Control Unfortified Space (12.2, 12.4)

  static String controlBlock(String pw, Data.Space s) {
    if (!unrest(s) && !twoPlayerControl(s).isEmpty()) return twoPlayerControl(s);
    final boolean unrest = unrest(s);
    // unrest comes off any space, fortified or not (12.4: Antwerp, a key, was left in unrest)
    if (s.fortified() && !unrest) return s.name + " is fortified: it changes hands by siege, not this action (12.3).";
    final String ctl = Engine.control(s);
    final boolean in = units(army(s, pw, false)) > 0;
    boolean near = false, enemyNear = false;
    for (String n : s.adjacent) {
      if (s.passes.contains(n)) continue;
      final Data.Space o = Data.SPACES.get(n);
      if (units(army(o, pw, null)) > 0) near = true;
      for (GamePiece g : army(o, null, null)) if (isUnit(g) && atWar(pw, owner(g))) enemyNear = true;
    }
    final boolean presence = in || (near && !enemyNear);
    if (unrest) {
      // Two-Player 12: each side may always remove unrest from a space of its own religion
      if (Engine.twoPlayer() && (("Protestant".equals(pw) && Religion.protestant(s)) || ("Papacy".equals(pw) && !Religion.protestant(s)))) return "";
      if (presence || ("Protestant".equals(pw) && "Protestant".equals(s.home) && !"true".equals(Engine.prop("Schmalkaldic")))) return "";
      return "Removing unrest needs your land units in " + s.name + ", or next to it with no enemy units next to it (12.4).";
    }
    if (allied(pw, ctl) && !"Independent".equals(ctl)) return s.name + " is already controlled by " + the(pw) + " or an ally (12.2).";
    if (!"Independent".equals(ctl) && !atWar(pw, ctl)) return s.name + " is controlled by " + the(ctl) + ", not an enemy (12.2).";
    for (String o : powersIn(s, false)) if (!allied(pw, o)) return s.name + " holds " + o + " units (12.2).";
    if (!presence) return "You need land units in " + s.name + ", or next to it with no enemy units next to it (12.2).";
    if (!loc(pw, s)) return "No line of communication to " + s.name + " (12.1).";
    return "";
  }

  static Command control(String pw, Data.Space s) { return control(pw, s, false); }

  /** transfer: the space changes hands by peace terms or a deal (9.3, 9.1): any unrest goes with the old owner. */
  static Command control(String pw, Data.Space s, boolean transfer) { return control(pw, s, transfer, "12.2"); }

  /** rule: the rule the change of hands follows, for the log line. */
  /** 2.4 Square Markers rule 1: every key on the map holds a square marker, its own power's on a major power's home
   *  key it holds (the Scenario Book's SCM); not the Protestant (no square markers), independents or minors on their own.
   *  Mark, 2026-12-14: York, regained by England at peace, was left bare. */
  static boolean ownKey(String pw, Data.Space s) {
    return s.key() && pw.equals(s.home) && Data.MAJORS.contains(pw) && !"Protestant".equals(pw);
  }

  static Command control(String pw, Data.Space s, boolean transfer, String rule) {
    Command c0 = null;
    if (unrest(s)) {
      Command c = Setup.say(The(pw) + " removes the unrest in " + s.name + " (12.4).");
      for (GamePiece g : Religion.at(s)) if ("Unrest".equals(Engine.name(g))) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
      if (!transfer || pw.equals(Engine.control(s))) return c;
      c0 = c;
    }
    final String old = Engine.control(s);
    Command c = (c0 == null ? new NullCommand() : c0).append(Setup.say(The(pw) + " takes control of " + s.name + " from " + the(old) + " (" + rule + ")."));
    final boolean prot = Religion.protestant(s);
    for (GamePiece g : Religion.at(s)) {
      if (Engine.name(g).endsWith(" control")) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    }
    c = c.append(portShipsLeave(pw, s));
    if (!pw.equals(s.home) || ownKey(pw, s)) {
      final GamePiece m = Religion.clone(pw + (s.key() ? " key control" : " control"));
      if (m != null) {
        c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(m, new Point(s.x, s.y)));
        if (prot && !pw.equals("Protestant")) c = c.append(Religion.keepProtestant(s));
      }
    }
    else if ("Protestant".equals(pw)) c = c.append(Religion.protestantMarker(s));   // its own home space: a Protestant marker (21.6)
    else if (prot) c = c.append(Religion.keepProtestant(s));
    return c;
  }

  /** A power in a sentence: its name as the power cards print it, as the rest of the log does ("Hapsburg moves"). */
  static String the(String pw) { return "Independent".equals(pw) ? "the independent force" : pw; }

  static String The(String pw) { return "Independent".equals(pw) ? "The independent force" : pw; }

  // ------------------------------------------------------------------ Assault (15.1) and breaking a siege (15.3)

  /** Squadrons a power commands in the sea zones next to a port (15.1 blockade), or in the port itself: loaned
   *  squadrons count for their receiver (9.2: "treated just like any other naval squadron" of it), a minor's for its
   *  ally (22.3); corsairs never count (15.1). */
  static int squadrons(String power, Data.Space s, boolean inPort) {
    int n = 0;
    for (String loc : inPort ? Collections.singletonList(s.name) : s.seas) {
      for (GamePiece g : Naval.of(loc, power)) if (Engine.name(g).endsWith(" squadron")) n++;
    }
    return n;
  }

  /** Why the active power may not assault this space now, or "" (15.1). */
  static String assaultBlock(String pw, Data.Space s) { return assaultBlock(pw, s, WorldEvents.raidSpace(s)); }

  /** anyTime: Roxelana and Scots Raid allow an assault even on a space not under siege at the start of the impulse
   *  (cards 42, 97). */
  static String assaultBlock(String pw, Data.Space s, boolean anyTime) {
    if (!Engine.prop("FoulWeather").isEmpty()) return "Foul Weather: no assault this impulse (card 31).";
    if (!s.fortified()) return s.name + " is not fortified.";
    if (!twoPlayerControl(s).isEmpty()) return twoPlayerControl(s);
    final String ctl = Engine.control(s);
    if (!atWar(pw, ctl)) return s.name + " is not held by an enemy (15.1).";
    if (!besieged(s.name, ctl) && !powersIn(s, false).contains(pw)) return pw + " is not besieging " + s.name + " (15).";
    if (units(army(s, pw, false)) <= units(army(s, ctl, true)) && units(army(s, ctl, true)) > 0) return pw + " does not outnumber the units inside " + s.name + " (15).";
    if (!(besieged(s.name, ctl) || units(army(s, ctl, true)) == 0)) return s.name + " is not under siege (15).";
    if (!Arrays.asList(Engine.prop("Sieges").split(";")).contains(s.name + ":" + pw)) return s.name + " must be put under siege first (15.1).";
    if (!anyTime && newSieges().contains(s.name + ":" + pw)) return "No assault in the impulse the siege began (15.1).";
    if (Arrays.asList(Engine.prop("Assaulted").split(";")).contains(s.name)) return s.name + " has been assaulted this impulse (15.1).";
    if (!loc(pw, s)) return "No line of communication to " + s.name + " (15.1, 12.1).";
    final int near = squadrons(ctl, s, false), in = squadrons(ctl, s, true), ours = squadrons(pw, s, false);
    if (near > 0) return ctl + " has " + near + " squadron" + (near == 1 ? "" : "s") + " in " + String.join(" or ", s.seas) + ", next to " + s.name + ": no assault while it does (15.1).";
    if (in > 0 && ours <= in) {
      return ctl + " has " + in + " squadron" + (in == 1 ? "" : "s") + " in " + s.name + "; " + pw + " needs more than that in "
          + String.join(" or ", s.seas) + " and has " + ours + " (15.1; loaned squadrons count, corsairs don't).";
    }
    return "";
  }

  /** The Assault/Foreign War action (15.1). */
  static Command assault(String pw, Data.Space s, Random rng) {
    return Engine.set("Assaulted", Engine.prop("Assaulted") + ";" + s.name).append(Combat.start("assault", pw, s.name, ""));
  }

  /** The assault itself (15.1), with the Combat cards declared (mods, see Combat). */
  static Command assault(String pw, Data.Space s, Random rng, String mods) {
    final String ctl = Engine.control(s);
    final Command[] made = new Command[1];
    final List<GamePiece> a = formationMade(s, army(s, pw, false), made);
    final List<GamePiece> d = army(s, ctl, true);
    if (units(a) == 0 || (units(d) > 0 && !Arrays.asList(Engine.prop("Sieges").split(";")).contains(s.name + ":" + pw))) {
      return made[0].append(Setup.say("The assault on " + s.name + " does not take place: the siege is broken (15.1)."));
    }
    final int du = unitsNoCav(d), au = unitsNoCav(a);
    final int an = (du > 0 || units(d) > 0 ? (au + 1) / 2 : au) + bestBattle(a) + Combat.extra(mods, "A", pw, "assault");
    final int dn = du + bestBattle(d) + 1 + Combat.extra(mods, "D", ctl, "assault");
    final int[] ar = Religion.roll(rng, Math.max(an, 0), "assault on " + s.name + ", " + pw), dr = Religion.roll(rng, dn, "assault on " + s.name + ", " + ctl);
    final int ah = Debate.hits(ar), dh = Debate.hits(dr);
    Command c = made[0].append(Setup.say(pw + " assaults " + s.name + " (15.1): " + an + (an == 1 ? " die " : " dice ") + Arrays.toString(ar) + ", "
      + ah + (ah == 1 ? " hit" : " hits") + "; " + ctl + " defends with " + dn + " dice (1 for defending) " + Arrays.toString(dr) + ", "
      + dh + (dh == 1 ? " hit." : " hits."))).append(Luck.hits(pw, ar)).append(Luck.hits(ctl, dr));
    // 15.1 step 8: any power may now play Siege Artillery for the attacker
    final String art = Response.siegeArtillery(pw, s);
    if (!art.isEmpty()) {
      return c.append(Engine.set("Artillery", String.join("|", pw, s.name, String.valueOf(ah), String.valueOf(dh), art)))
              .append(Setup.say(art + " may play Siege Artillery for " + pw + " (15.1 step 8)."));
    }
    return c.append(assaultResult(pw, s, ah, dh));
  }

  /** act("artillery", "play"|"pass"): Siege Artillery (35) after the dice of an assault, then the result. */
  static Command artillery(String what, Random rng) {
    final String p = Engine.prop("Artillery");
    if (p.isEmpty()) return Engine.refuse("No assault waits for Siege Artillery.");
    final String[] f = p.split("\\|", -1);
    if (!Engine.mayAct(f[4])) return Engine.refuse("The " + f[4] + " decides on Siege Artillery.");
    final Data.Space s = Data.SPACES.get(f[1]);
    int ah = Integer.parseInt(f[2]);
    Command c = Engine.set("Artillery", "");
    if ("play".equals(what)) {
      final GamePiece card = Response.held(f[4], 35);
      if (card == null) return Engine.refuse("Siege Artillery is not in " + Data.the(f[4]) + "'s hand.");
      final int extra = Response.artilleryHits(rng);
      ah += extra;
      c = c.append(Response.discard(card)).append(Setup.say(f[4] + " plays Siege Artillery: 2 more dice for " + f[0] + ", hitting on 3 or more: "
                                                             + extra + " more hit" + (extra == 1 ? "" : "s") + " (card 35)."));
    }
    else if (HisHands.on()) {   // hidden hands: the next player is asked (Response.siegeArtillery)
      final String next = Response.siegeArtillery(f[0], s, f[4]);
      if (!next.isEmpty()) {
        return c.append(Setup.say(f[4] + " does not play Siege Artillery.")).append(Engine.set("Artillery", String.join("|", f[0], f[1], f[2], f[3], next)))
                .append(Setup.say(next + " may play Siege Artillery for " + f[0] + " (15.1 step 8)."));
      }
    }
    return c.append(assaultResult(f[0], s, ah, Integer.parseInt(f[3])));
  }

  /** 15.1 steps 9 to 11. */
  static Command assaultResult(String pw, Data.Space s, int ah, int dh) {
    final String ctl = Engine.control(s);
    final Command[] made = new Command[1];
    final List<GamePiece> a = formationMade(s, army(s, pw, false), made);
    final List<GamePiece> d = army(s, ctl, true);
    final int al = Math.min(dh, units(a)), dl = Math.min(ah, units(d));
    final String[] rest = {s.name, pw, ctl, String.valueOf(ah)};
    // 15.1 step 9: as in a field battle, a person whose choice matters picks the losses (14 step 9)
    if (choosing(a, al, pw, false)) return askLosses(pw, s, al, "SA", dl, a, rest);
    Command c = lose(a, al, pw, "15.1 step 9");
    if (choosing(d, dl, ctl, false)) return c.append(askLosses(ctl, s, dl, "SD", 0, d, rest));
    return c.append(lose(d, dl, ctl, "15.1 step 9")).append(assaultTail(pw, s, ah));
  }

  /** 12.2: naval units of a power not friendly to the new controller in a port that changes hands retreat at once to
   *  a sea zone next to the port free of enemy ships (16.2 step 9); one next to a port of their own if there is one
   *  (the owner's choice, made for them). With none, they go to the Turn Track. */
  static Command portShipsLeave(String pw, Data.Space s) {
    if (s.seas.isEmpty() || s.fortified()) return new NullCommand();   // a fortress is taken by assault (15.1 step 10)
    final java.util.Map<String, List<GamePiece>> by = new LinkedHashMap<>();
    for (GamePiece g : Naval.at(s.name)) {
      final String own = Naval.owner(g);
      if (!own.isEmpty() && !allied(pw, own)) by.computeIfAbsent(own, k -> new ArrayList<>()).add(g);
    }
    Command c = new NullCommand();
    for (java.util.Map.Entry<String, List<GamePiece>> e : by.entrySet()) {
      String best = null;
      for (String z : s.seas) {
        if (Naval.enemyShips(e.getKey(), z)) continue;
        if (best == null) best = z;
        boolean home = false;
        for (String q : Naval.adjacent(z)) { final Data.Space o = Data.SPACES.get(q); if (o != null && o != s && e.getKey().equals(Engine.control(o))) home = true; }
        if (home) { best = z; break; }
      }
      if (best == null) { c = c.append(shipsInPort(pw, s, "12.2; no sea zone free of enemy ships")); continue; }
      c = c.append(Setup.say(Naval.names(e.getValue()) + " leave " + s.name + " for the " + best + " (12.2, 16.2 step 9)."));
      for (GamePiece g : e.getValue()) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(g, Naval.point(best)));
    }
    return c;
  }

  /** The defender's naval units and naval leaders in a port taken by assault go to the next turn of the Turn Track
   *  (15.1 step 10); the units may be rebuilt and the leader returns (8.2). */
  static Command shipsInPort(String pw, Data.Space s, String rule) {
    final List<GamePiece> gone = new ArrayList<>();
    for (GamePiece g : Religion.at(s)) {
      if (!Naval.isNaval(g) && !Naval.isNavalLeader(g)) continue;
      final String own = Naval.printed(g);
      if (!own.isEmpty() && !allied(pw, own) && !controls(pw, own)) gone.add(g);
    }
    if (gone.isEmpty()) return new NullCommand();
    Command c = Setup.say(Naval.names(gone) + " in " + s.name + " go to the Turn Track (" + rule + ").");
    final int[] at = Setup.region(Religion.EUROPE, "Turn " + Math.min(9, Engine.turn() + 1));
    for (GamePiece g : gone) {
      if (at != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(g, new java.awt.Point(at[0], at[1])));
      else { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    }
    return c;
  }

  /** 15.1 steps 10 and 11, once both sides have taken their losses. */
  static Command assaultTail(String pw, Data.Space s, int ah) {
    final String ctl = Engine.control(s);
    Command c = new NullCommand();
    final int left = units(army(s, ctl, true)), mine = units(army(s, pw, false));
    if (ah >= 1 && left == 0 && mine > 0) {
      c = c.append(Engine.set("Treachery", ""));
      c = c.append(Setup.say("The assault succeeds: " + pw + " takes " + s.name + " (15.1 step 10)."));
      for (GamePiece g : army(s, ctl, true)) if (isLeader(g)) {
        c = c.append(Setup.say(Engine.name(g) + " is captured by " + pw + " (15.1 step 10).")).append(toCard(g, pw));
      }
      c = c.append(setBesieged(s.name, ctl, false)).append(clearSiege(s.name));
      c = c.append(shipsInPort(pw, s, "15.1 step 10"));
      return c.append(takeFortress(pw, s));
    }
    if (s.name.equals(Engine.prop("Treachery")) && mine > left) {
      // Treachery! (card 105): the besiegers still outnumber the defenders, who are eliminated; leaders captured
      c = c.append(Engine.set("Treachery", "")).append(Setup.say("Treachery!: the besiegers still outnumber the garrison of " + s.name + "."));
      c = c.append(lose(army(s, ctl, true), units(army(s, ctl, true)), ctl));
      for (GamePiece g : army(s, ctl, true)) if (isLeader(g)) c = c.append(Setup.say(Engine.name(g) + " is captured by " + pw + " (card 105).")).append(toCard(g, pw));
      c = c.append(setBesieged(s.name, ctl, false)).append(clearSiege(s.name)).append(shipsInPort(pw, s, "15.1 step 10"));
      return c.append(takeFortress(pw, s));
    }
    c = c.append(Engine.set("Treachery", ""));
    c = c.append(Setup.say("The assault fails (15.1 step 11)."));
    if (mine <= left) c = c.append(breakSiege(pw, s));
    return c;
  }

  static List<String> movedIds() { return Engine.prop("MovedIds").isEmpty() ? List.of() : Arrays.asList(Engine.prop("MovedIds").split(",")); }

  static Command moved(List<GamePiece> f) {
    final List<String> ids = new ArrayList<>(movedIds());
    for (GamePiece g : f) ids.add(g.getId());
    return Engine.set("MovedIds", String.join(",", ids));
  }

  /** An LOC of at most n land spaces from a fortified home space of the power itself (Siege Artillery, card 35). */
  static boolean locWithin(String power, Data.Space target, int n) {
    final java.util.Map<String, Integer> dist = new LinkedHashMap<>();
    final java.util.ArrayDeque<Data.Space> q = new java.util.ArrayDeque<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (s.fortified() && power.equals(s.home) && friendly(power, s) && !unrest(s) && !hasEnemy(power, s)) { q.add(s); dist.put(s.name, 0); }
    }
    final boolean league = "true".equals(Engine.prop("Schmalkaldic"));
    while (!q.isEmpty()) {
      final Data.Space s = q.poll();
      if (s == target) return true;
      final int d = dist.get(s.name);
      if (d >= n) continue;
      for (String nb : s.adjacent) {
        if (dist.containsKey(nb)) continue;
        final Data.Space o = Data.SPACES.get(nb);
        if (o == target) return true;
        if (!friendly(power, o) || hasEnemy(power, o) || unrest(o)) continue;
        if (!league && Data.ELECTORATES.contains(o.name)) continue;
        dist.put(nb, d + 1);
        q.add(o);
      }
    }
    return false;
  }

  /** Tercios (30): 3 more dice hitting on 4, 5 or 6. */
  /** The Tercios dice of the battle under way, shown in its line (Fable review L9: 2 hits came from dice never shown). */
  static String tercioNote = "";

  static int tercio(Random rng, int n) {
    if (n <= 0) return 0;
    int h = 0;
    final int[] r = Religion.roll(rng, n, "Tercios");
    for (int v : r) if (v >= 4) h++;
    tercioNote += " Tercios: " + n + (n == 1 ? " die " : " dice ") + Arrays.toString(r) + " hitting on 4 or more, " + h + (h == 1 ? " hit" : " hits") + " (card 30).";
    return h;
  }

  static int unitsNoCav(List<GamePiece> ps) { int n = 0; for (GamePiece p : ps) if (!"cavalry".equals(kind(p))) n += strength(p); return n; }

  /** A fortified space changes hands (15.1 step 10): the new control marker keeps its religious side. */
  static Command takeFortress(String pw, Data.Space s) {
    final boolean prot = Religion.protestant(s);
    Command c = new NullCommand();
    for (GamePiece g : Religion.at(s)) {
      if (Engine.name(g).endsWith(" control")) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    }
    if (!pw.equals(s.home) || ownKey(pw, s)) {
      final GamePiece m = Religion.clone(pw + (s.key() ? " key control" : " control"));
      if (m != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(m, new Point(s.x, s.y)));
    }
    if (prot) c = c.append(Religion.keepProtestant(s));
    return c;
  }

  static Command clearSiege(String space) {
    final List<String> keep = new ArrayList<>();
    for (String e : Engine.prop("Sieges").split(";")) if (!e.isEmpty() && !e.startsWith(space + ":")) keep.add(e);
    return Engine.set("Sieges", String.join(";", keep));
  }

  /** 15.3: the besiegers no longer outnumber the units inside: they retreat to a legal adjacent space, at no cost. */
  static Command breakSiege(String pw, Data.Space s) {
    final String ctl = Engine.control(s);
    Command c = Setup.say("The siege of " + s.name + " is broken (15.3).");
    c = c.append(setBesieged(s.name, ctl, false)).append(clearSiege(s.name));
    final List<GamePiece> left = army(s, pw, false);
    if (left.isEmpty()) return c;
    final List<Data.Space> to = retreatSpaces(pw, s, null, false);
    if (to.isEmpty()) {
      c = c.append(Setup.say(pw + " has nowhere to retreat: its units are eliminated (15.3)."));
      return c.append(lose(left, units(left), pw)).append(capture(s, Set.of(pw), ctl));
    }
    if (to.size() == 1) {
      c = c.append(Setup.say(pw + " retreats " + names(left) + " to " + to.get(0).name + " (15.3)."));
      for (GamePiece g : left) c = c.append(place(g, to.get(0)));
      return c;
    }
    c = c.append(Engine.set("Land", "retreat|" + pw + "|" + s.name + "||" + ids(left) + "|"));
    return c.append(Setup.say(pw + " chooses where to retreat from " + s.name + " (15.3)."));
  }

  /** After units leave a space: does a siege there still hold (15.3)? */
  static Command checkSiege(Data.Space s) {
    final String ctl = Engine.control(s);
    if (!besieged(s.name, ctl)) return new NullCommand();
    for (String pw : powersIn(s, false)) {
      if (!atWar(pw, ctl)) continue;
      if (units(army(s, pw, false)) <= units(army(s, ctl, true))) return breakSiege(pw, s);
    }
    if (powersIn(s, false).stream().noneMatch(pw -> atWar(pw, ctl))) {
      return setBesieged(s.name, ctl, false).append(clearSiege(s.name)).append(Setup.say("The siege of " + s.name + " is lifted (15.3)."));
    }
    return new NullCommand();
  }

  static Command newImpulse() {
    return Engine.set("Beaten", "").append(Engine.set("NewSieges", "")).append(Engine.set("Assaulted", ""))
           .append(Engine.set("Transported", "")).append(Engine.set("FoulWeather", "")).append(Engine.set("Gout", ""))
           .append(Engine.set("MovedIds", "")).append(Engine.set("NavalDrag", "")).append(Engine.set("Roxelana", ""));
  }
}
