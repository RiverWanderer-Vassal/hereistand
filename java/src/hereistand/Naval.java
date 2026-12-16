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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Naval moves and naval combat (16.1, 16.2). A Naval Move action (1 CP) lets every naval unit of the active power, its
 * active minor allies, and (Two-Player 11) the powers it acts for, move to an adjacent location; the moves are declared,
 * then made together; then enemy stacks may intercept, enemy stacks at sea may avoid battle, and naval combats follow.
 * The step under way is held in the global property Naval: stage|active|data, with stages
 * <ul>
 *   <li>declare: data = declared moves "from>to>count>power" joined by ";";</li>
 *   <li>intercept: data = destinations entered by stacks standing vertically ";" tried "power@from" ","
 *       ";" done destinations;</li>
 *   <li>avoid: data = sea zones still offering avoid battle;</li>
 *   <li>retreat: data = loser|location|options.</li>
 * </ul>
 * NavalBeaten lists naval pieces that lost a naval combat this impulse and may not move (16.1).
 */
final class Naval {
  private Naval() { }

  /** Naval leaders as printed on their counters (5.1): battle rating, piracy rating. */
  static final Map<String, int[]> LEADERS = Map.of("Andrea Doria", new int[] {2, 0}, "Barbarossa", new int[] {2, 1},
                                                   "Dragut", new int[] {1, 2});
  static final Map<String, String> LEADER_POWER = Map.of("Andrea Doria", "Genoa", "Barbarossa", "Ottoman", "Dragut", "Ottoman");

  static String[] pending() {
    final String p = Engine.prop("Naval");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  static Command setState(String... f) { return Engine.set("Naval", String.join("|", f)); }

  // ------------------------------------------------------------------ the pieces and where they are

  static boolean isNaval(GamePiece g) {
    final String n = Engine.name(g);
    return n.endsWith(" squadron") || "Ottoman corsair".equals(n);
  }

  static boolean isNavalLeader(GamePiece g) { return LEADERS.containsKey(Engine.name(g)); }

  /** The power a naval piece belongs to as printed (Genoa, Venice...). */
  static String printed(GamePiece g) {
    final String n = Engine.name(g);
    if (n.endsWith(" squadron")) return n.substring(0, n.length() - " squadron".length());
    if ("Ottoman corsair".equals(n)) return "Ottoman";
    return LEADER_POWER.getOrDefault(n, "");
  }

  /** The major power commanding it: a minor's units count for their ally (22.3). */
  static String owner(GamePiece g) {
    final String lent = Loans.receiver(g);
    if (!lent.isEmpty()) return lent;
    final String p = printed(g);
    if (Land.ORDER.contains(p)) return p;
    final String a = Minor.ally(p);
    return a.isEmpty() ? p : a;
  }

  static boolean isPort(String loc) { final Data.Space s = Data.SPACES.get(loc); return s != null && !s.seas.isEmpty(); }

  static boolean isSea(String loc) { return Data.SEAS.containsKey(loc); }

  /** The port or sea zone a piece is in, or "". */
  static String where(GamePiece g) {
    final Point pt = g.getPosition();
    for (Data.Space s : Data.SPACES.values()) {
      if (!s.seas.isEmpty() && Math.abs(pt.x - s.x) <= 45 && Math.abs(pt.y - s.y) <= 45) return s.name;
    }
    for (Map.Entry<String, int[]> z : Data.SEAS.entrySet()) {
      if (Math.abs(pt.x - z.getValue()[0]) <= 80 && Math.abs(pt.y - z.getValue()[1]) <= 80) return z.getKey();
    }
    return "";
  }

  /** The location among these nearest a point on the map (a port by its space, a sea zone by its centre), or "". */
  static String nearest(Point pt, java.util.Collection<String> locs) {
    String best = "";
    long bd = 420L * 420L;   // a drop well away from every candidate means nothing
    for (String l : locs) {
      final Data.Space s = Data.SPACES.get(l);
      final int[] z = Data.SEAS.get(l);
      final int x = s != null ? s.x : z != null ? z[0] : Integer.MIN_VALUE / 2, y = s != null ? s.y : z != null ? z[1] : Integer.MIN_VALUE / 2;
      final long dx = pt.x - x, dy = pt.y - y, d = dx * dx + dy * dy;
      if (d < bd) { bd = d; best = l; }
    }
    return best;
  }

  static List<GamePiece> at(String loc) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) if ((isNaval(g) || isNavalLeader(g)) && loc.equals(where(g))) out.add(g);
    return out;
  }

  static List<GamePiece> of(String loc, String power) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : at(loc)) if (power.equals(owner(g))) out.add(g);
    return out;
  }

  static int ships(List<GamePiece> ps) { int n = 0; for (GamePiece g : ps) if (isNaval(g)) n++; return n; }

  static Set<String> powersAt(String loc) {
    final Set<String> out = new LinkedHashSet<>();
    for (GamePiece g : at(loc)) if (isNaval(g)) out.add(owner(g));
    return out;
  }

  /** Adjacent locations (16.1): a port's sea zones; a sea zone's ports and the sea zones sharing its boundary. */
  static List<String> adjacent(String loc) {
    final List<String> out = new ArrayList<>();
    final Data.Space s = Data.SPACES.get(loc);
    if (s != null) { out.addAll(s.seas); return out; }
    for (Data.Space p : Data.SPACES.values()) if (p.seas.contains(loc)) out.add(p.name);
    out.addAll(Data.SEA_ADJ.getOrDefault(loc, Set.of()));
    return out;
  }

  static boolean enemyShips(String power, String loc) {
    for (String o : powersAt(loc)) if (Land.atWar(power, o)) return true;
    return false;
  }

  static Point point(String loc) {
    final Data.Space s = Data.SPACES.get(loc);
    if (s != null) return new Point(s.x, s.y);
    final int[] z = Data.SEAS.get(loc);
    if (z == null) throw new IllegalStateException("no place named [" + loc + "] among " + Data.SEAS.keySet());
    return new Point(z[0], z[1]);
  }

  /** Puts a naval piece in a port or sea zone; a loaned squadron takes one of its receiver's Loaned markers with it (9.2;
   *  Mark, 2026-12-13: "loaned ships didn't take their markers during a naval move"). */
  static Command put(GamePiece g, String loc) {
    final GamePiece mark = Loans.marker(g);
    Command c = Engine.map(Religion.EUROPE).placeOrMerge(g, point(loc));
    if (mark != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(mark, point(loc)));
    return c;
  }

  static List<String> beaten() { return Engine.prop("NavalBeaten").isEmpty() ? List.of() : Arrays.asList(Engine.prop("NavalBeaten").split(",")); }

  // ------------------------------------------------------------------ declaring and making the moves (16.1)

  /** The powers whose naval units this Naval Move moves: the active power's own, and in the Two-Player game the powers
   *  it acts for (Two-Player 11: "if taken by the Papacy, their naval units may also move"). */
  static List<String> movers(String active) {
    final List<String> out = new ArrayList<>();
    for (String pw : Land.ORDER) if (Land.controls(active, pw)) out.add(pw);
    return out;
  }

  /** Why this power may not take a Naval Move action now, or "". */
  static String startBlock(String active) {
    if (pending() != null) return "Finish the naval move under way first (16.1).";
    if (!Engine.prop("FoulWeather").isEmpty()) return "Foul Weather: no naval move this impulse (card 31).";
    if (!Land.state().isEmpty()) return "Finish the land move under way first (13).";
    for (String pw : movers(active)) {
      for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) if (isNaval(g) && pw.equals(owner(g)) && !where(g).isEmpty()) return "";
    }
    return active + " has no naval units to move (16.1).";
  }

  static Command start(String active) {
    Command c = setState("declare", active, "").append(Setup.say(active + " takes a Naval Move action: declare each move, then make them together (16.1)."));
    // the drag that took the action (HisMover): its move is declared now, also when a Response card window came first
    // (Mark, 2026-12-12: a fleet dragged out of Algiers stayed put while another power could answer the action)
    final String[] f = Engine.prop("NavalDrag").split(">");
    if (f.length == 4) {
      c = c.append(Engine.set("NavalDrag", ""));
      final int n = Integer.parseInt(f[2]);
      if (moveBlock(active, f[0], f[1], n, f[3]).isEmpty()) {
        c = c.append(setState("declare", active, String.join(">", f)))
             .append(Setup.say(active + " declares " + n + " " + Diplo.adj(f[3]) + " naval unit" + (n == 1 ? "" : "s") + " from " + f[0] + " to " + f[1] + " (16.1)."));
      }
    }
    return c;
  }

  /** Whether any naval unit of the active power's movers is still free to be declared somewhere legal (16.1). */
  static boolean moreToDeclare(String active) {
    for (String pw : movers(active)) {
      final Set<String> locs = new LinkedHashSet<>();
      for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) if (isNaval(g) && pw.equals(owner(g))) locs.add(where(g));
      for (String from : locs) {
        if (from.isEmpty() || free(from, pw) == 0) continue;
        for (String to : adjacent(from)) if (moveBlock(active, from, to, 1, pw).isEmpty()) return true;
      }
    }
    return false;
  }

  static List<String> declared() {
    final String[] p = pending();
    return p == null || p[2].isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(p[2].split(";")));
  }

  /** Naval units of a power in a location still free to be declared. */
  static int free(String loc, String power) {
    int n = 0;
    for (GamePiece g : of(loc, power)) if (isNaval(g) && !beaten().contains(g.getId())) n++;
    for (String d : declared()) {
      final String[] f = d.split(">");
      if (f[0].equals(loc) && f[3].equals(power)) n -= Integer.parseInt(f[2]);
    }
    return n;
  }

  /** Why these units may not move from one location to the other, or "" (16.1 restrictions). */
  static String moveBlock(String active, String from, String to, int n, String power) {
    if (!movers(active).contains(power)) return active + " does not move " + power + " naval units (16.1; Two-Player 11).";
    if (!adjacent(from).contains(to)) return to + " is not next to " + from + " (16.1).";
    if (n < 1 || n > free(from, power)) return "There are not " + n + " " + Diplo.adj(power) + " naval units free to move in " + from + " (16.1).";
    if (isPort(to)) {
      final String alg = MoreEvents.algiersBlock(Data.SPACES.get(to));
      if (!alg.isEmpty()) return alg;
      final String ctl = Engine.control(Data.SPACES.get(to));
      if (!power.equals(ctl) && !enemyShips(power, to)) return to + " is a port controlled by " + ctl + " with no enemy naval units in it (16.1).";
      if (!Land.twoPlayerMove(power, Data.SPACES.get(to))) return power + " units may not enter " + to + " in the Two-Player Variant (13).";
    }
    if ("Atlantic Ocean".equals(to)) {
      for (GamePiece g : of(from, power)) {
        if (List.of("Genoa", "Venice").contains(printed(g))) return "Genoese and Venetian naval units never enter the Atlantic Ocean (16.1).";
      }
    }
    return "";
  }

  /** "naval add <from> <to> <count> [power]", "naval go", then the answers to each step. */
  static Command act(String[] a, Random rng) {
    final String[] p = pending();
    if (p == null) return Engine.refuse("No naval move is under way (16.1).");
    final String what = a.length > 0 ? a[0] : "";
    switch (p[0]) {
      case "declare": {
        if (!Engine.mayAct(p[1])) return Engine.refuse("It is " + Data.the(p[1]) + "'s impulse.");
        if ("add".equals(what)) {
          if (a.length < 4) return Engine.refuse("Name the location, the destination and how many units.");
          int n;
          try { n = Integer.parseInt(a[3]); } catch (NumberFormatException e) { return Engine.refuse("How many units?"); }
          String power = a.length > 4 ? a[4] : "";
          if (power.isEmpty()) for (String pw : movers(p[1])) if (free(a[1], pw) > 0) { power = pw; break; }
          final String err = moveBlock(p[1], a[1], a[2], n, power.isEmpty() ? p[1] : power);
          if (!err.isEmpty()) return Engine.refuse(err);
          final List<String> d = declared();
          d.add(a[1] + ">" + a[2] + ">" + n + ">" + power);
          final Command c = setState("declare", p[1], String.join(";", d))
                 .append(Setup.say(p[1] + " declares " + n + " " + Diplo.adj(power) + " naval unit" + (n == 1 ? "" : "s") + " from " + a[1] + " to " + a[2] + " (16.1)."));
          // the last unit that could move is declared: the moves are made at once, no button needed (Mark, 2026-12-13)
          return moreToDeclare(p[1]) ? c : c.append(Setup.say("Every naval unit that can move is declared: the moves are made (16.1).")).append(execute(p[1]));
        }
        if ("go".equals(what)) {
          if (declared().isEmpty()) return Engine.refuse("Declare at least one move first (16.1).");
          return execute(p[1]);
        }
        return Engine.refuse("Declare a move, or make the declared moves (16.1).");
      }
      case "intercept": return interceptAct(p, a, rng);
      case "avoid": return avoidAct(p, a, rng);
      case "retreat": return retreatAct(p, a);
      default: return Engine.refuse("Nothing to choose.");
    }
  }

  /** 16.1 step 2: all moves at once; a stack arriving in a sea zone with no friendly units stands vertically. */
  static Command execute(String active) {
    Command c = new NullCommand();
    final Set<String> vertical = new LinkedHashSet<>();
    final Map<String, List<GamePiece>> moving = new LinkedHashMap<>();
    final Set<GamePiece> chosen = new LinkedHashSet<>();
    for (String d : declared()) {
      final String[] f = d.split(">");
      final List<GamePiece> go = new ArrayList<>();
      int n = Integer.parseInt(f[2]);
      for (GamePiece g : of(f[0], f[3])) if (n > 0 && isNaval(g) && !beaten().contains(g.getId()) && !chosen.contains(g)) { go.add(g); n--; }
      chosen.addAll(go);
      // naval leaders go with a naval unit leaving when the move would leave them alone (16.1)
      final List<GamePiece> left = new ArrayList<>(of(f[0], f[3]));
      left.removeAll(go);
      for (List<GamePiece> m : moving.values()) left.removeAll(m);
      if (ships(left) == 0) for (GamePiece g : left) if (isNavalLeader(g)) go.add(g);
      moving.put(d, go);
    }
    for (Map.Entry<String, List<GamePiece>> e : moving.entrySet()) {
      final String[] f = e.getKey().split(">");
      boolean friendly = false;
      for (String o : powersAt(f[1])) if (Land.allied(f[3], o)) friendly = true;
      if (isSea(f[1]) && !friendly) vertical.add(f[1]);
    }
    for (Map.Entry<String, List<GamePiece>> e : moving.entrySet()) {
      final String[] f = e.getKey().split(">");
      if (e.getValue().isEmpty()) continue;
      for (GamePiece g : e.getValue()) c = c.append(put(g, f[1]));
      c = c.append(Setup.say(names(e.getValue()) + " move" + (e.getValue().size() == 1 ? "s" : "") + " from " + f[0] + " to " + f[1] + " (16.1)."));
    }
    final List<String> dests = new ArrayList<>();
    for (String d : declared()) { final String t = d.split(">")[1]; if (!dests.contains(t)) dests.add(t); }
    c = c.append(setState("intercept", active, String.join(",", vertical) + ";;" + String.join(",", dests)));
    return c.append(advance());
  }

  /** Naval units and leaders for the log, counted: "3 Ottoman corsairs, Barbarossa", "1 French squadron" (Mark's game
   *  log, 2026-12-13, had "France's France squadron" and "Ottoman corsair, Ottoman corsair, Ottoman corsair"). */
  static String names(List<GamePiece> ps) {
    final java.util.LinkedHashMap<String, Integer> n = new java.util.LinkedHashMap<>();
    for (GamePiece g : ps) {
      String nm = Engine.name(g);
      if (nm.endsWith(" squadron")) nm = Diplo.adj(nm.substring(0, nm.length() - " squadron".length())) + " squadron";
      n.merge(nm, 1, Integer::sum);
    }
    final List<String> out = new ArrayList<>();
    for (java.util.Map.Entry<String, Integer> e : n.entrySet()) {
      final boolean unit = e.getKey().endsWith(" squadron") || e.getKey().endsWith(" corsair");
      out.add(unit ? e.getValue() + " " + e.getKey() + (e.getValue() > 1 ? "s" : "") : e.getKey());
    }
    return String.join(", ", out);
  }

  // ------------------------------------------------------------------ interception (16.1 step 4)

  /** Stacks that may still try to intercept, as "power@from>destination". */
  static List<String> interceptors() {
    final String[] p = pending();
    final List<String> out = new ArrayList<>();
    if (p == null || !"intercept".equals(p[0])) return out;
    final String[] f = p[2].split(";", -1);
    final List<String> vertical = f[0].isEmpty() ? List.of() : Arrays.asList(f[0].split(","));
    final List<String> tried = f[1].isEmpty() ? List.of() : Arrays.asList(f[1].split(","));
    String won = "";
    for (String t : tried) if (t.startsWith("won:")) won = t.substring(4);
    for (String dest : vertical) {
      for (String from : adjacent(dest)) {
        if (!powersAt(from).stream().noneMatch(o -> movers(p[1]).contains(o))) continue;   // not from a location holding the active power's ships
        for (String o : powersAt(from)) {
          // 22.1: an inactive minor power's naval units stay in port and only defend; they never intercept. (A seeded
          // bot game, 2026-12-16: England sailed beside Edinburgh at war with Scotland and the game waited on
          // "Scotland may intercept", which no player could answer.)
          if (Minor.MINORS.contains(o)) continue;
          if (!won.isEmpty() && !won.equals(o)) continue;
          boolean enemy = false;
          for (String m : powersAt(dest)) if (movers(p[1]).contains(m) && Land.atWar(o, m)) enemy = true;
          if (!enemy || tried.contains(o + "@" + from + ">" + dest)) continue;
          out.add(o + "@" + from + ">" + dest);
        }
      }
    }
    return out;
  }

  static Command interceptAct(String[] p, String[] a, Random rng) {
    final List<String> can = interceptors();
    if (can.isEmpty()) return advance();
    final String who = can.get(0).split("@")[0];
    if (!Engine.mayAct(who)) return Engine.refuse("The " + Diplo.adj(who) + " naval units may intercept first (16.1).");
    final String[] f = p[2].split(";", -1);
    final List<String> tried = new ArrayList<>(f[1].isEmpty() ? List.of() : Arrays.asList(f[1].split(",")));
    if ("none".equals(a.length > 0 ? a[0] : "")) {
      for (String k : can) if (k.startsWith(who + "@")) tried.add(k);
      return setState("intercept", p[1], f[0] + ";" + String.join(",", tried) + ";" + f[2])
             .append(Setup.say(who + " does not intercept (16.1).")).append(advance());
    }
    final String key = a.length > 2 ? who + "@" + a[1] + ">" + a[2] : "";
    if (!can.contains(key)) return Engine.refuse("Those naval units may not intercept (16.1).");
    tried.add(key);
    final List<GamePiece> stack = of(a[1], who);
    final int lead = bestLeader(stack);
    final int[] d = Religion.roll(rng, 2);
    final int total = d[0] + d[1] + lead;
    final String roll = who + " tries to intercept from " + a[1] + " into " + a[2] + ": " + d[0] + "+" + d[1] + (lead > 0 ? " +" + lead : "") + " = " + total;
    final Command c = setState("intercept", p[1], f[0] + ";" + String.join(",", tried) + ";" + f[2]);
    final Command w = rollWindow("intercept", who, a[1], a[2], total, roll);
    return w != null ? c.append(w) : c.append(Setup.say(roll + (total >= 9 ? ", success (16.1)." : ", fails (16.1)."))).append(rollFinish("intercept", who, a[1], a[2], total));
  }

  // ------------------------------------------------------------------ Professional Rowers on an interception or avoid battle roll (card 34)

  /** Property RowersRoll: kind (intercept or avoid)|power rolling|from|to|total|player asked. */
  static String[] rollPending() {
    final String p = Engine.prop("RowersRoll");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  /** After the dice, any player holding Professional Rowers may change the roll by 2 (card 34), asked only when that
   *  could change the result (a total of 7 to 10); null when nobody is asked. */
  static Command rollWindow(String kind, String who, String from, String to, int total, String roll) {
    if (total < 7 || total > 10) return null;
    final String pl = Combat.rowers("");
    if (pl.isEmpty()) return null;
    return Setup.say(roll + ".").append(Engine.set("RowersRoll", String.join("|", kind, who, from, to, String.valueOf(total), pl)))
           .append(Setup.say(pl + " may play Professional Rowers to add 2 to or take 2 from the roll (card 34)."));
  }

  /** The result of the interception or avoid battle roll (16.1), then the naval move goes on. */
  static Command rollFinish(String kind, String who, String from, String to, int total) {
    Command c = new NullCommand();
    if (total >= 9) {
      for (GamePiece g : of(from, who)) c = c.append(put(g, to));
      if ("intercept".equals(kind)) {
        final String[] p = pending();
        final String[] f = p[2].split(";", -1);
        final List<String> tried = new ArrayList<>(f[1].isEmpty() ? List.of() : Arrays.asList(f[1].split(",")));
        tried.add("won:" + who);
        c = c.append(setState("intercept", p[1], f[0] + ";" + String.join(",", tried) + ";" + f[2]));
      }
    }
    return c.append(advance());
  }

  /** act("rowers", "+2"|"-2"|"pass") on an interception or avoid battle roll (card 34). */
  static Command rowersRollAct(String[] a) {
    final String[] r = rollPending();
    if (!Engine.mayAct(r[5])) return Engine.refuse(Data.The(r[5]) + " decides on Professional Rowers (card 34).");
    final String what = a.length > 0 ? a[0] : "";
    int total = Integer.parseInt(r[4]);
    final String act = "intercept".equals(r[0]) ? "interception" : "avoid battle";
    Command c = Engine.set("RowersRoll", "");
    if ("+2".equals(what) || "-2".equals(what)) {
      final GamePiece card = Response.held(r[5], 34);
      if (card == null) return Engine.refuse("Professional Rowers is not in " + Data.the(r[5]) + "'s hand (card 34).");
      total += "+2".equals(what) ? 2 : -2;
      c = c.append(Setup.say(r[5] + " plays Professional Rowers: " + what + " to " + r[1] + "'s " + act + " roll, now " + total + " (card 34)."))
           .append(Response.discard(card)).append(Events.record(r[5], 34));
    }
    else if (!"pass".equals(what)) return Engine.refuse("Add 2, take 2, or don't play Professional Rowers (card 34).");
    else {
      c = c.append(Setup.say(r[5] + " does not play Professional Rowers."));
      final String next = Combat.rowers(r[5]);
      if (!next.isEmpty()) {
        r[5] = next;
        return c.append(Engine.set("RowersRoll", String.join("|", r))).append(Setup.say(next + " may play Professional Rowers (card 34)."));
      }
    }
    c = c.append(Setup.say(r[1] + "'s " + act + (total >= 9 ? " succeeds" : " fails") + " (16.1)."));
    return c.append(rollFinish(r[0], r[1], r[2], r[3], total));
  }

  static int bestLeader(List<GamePiece> ps) {
    int b = 0;
    for (GamePiece g : ps) if (isNavalLeader(g)) b = Math.max(b, LEADERS.get(Engine.name(g))[0]);
    return b;
  }

  // ------------------------------------------------------------------ avoid battle (16.1 step 5)

  /** Sea zones entered by the vertical stacks where no interception happened and enemy ships stand normally. */
  static List<String> avoidZones(String active, String vertical, String tried) {
    final List<String> out = new ArrayList<>();
    if (vertical.isEmpty()) return out;
    final List<String> t = tried.isEmpty() ? List.of() : Arrays.asList(tried.split(","));
    for (String z : vertical.split(",")) {
      boolean intercepted = false;
      for (String k : t) if (k.endsWith(">" + z) && t.contains("won:" + k.split("@")[0]) && !of(z, k.split("@")[0]).isEmpty()) intercepted = true;
      if (intercepted) continue;
      for (String o : powersAt(z)) if (!movers(active).contains(o) && movers(active).stream().anyMatch(m -> Land.atWar(o, m))) { out.add(z); break; }
    }
    return out;
  }

  static List<String> avoidTargets(String power, String zone) {
    final List<String> out = new ArrayList<>();
    for (String l : adjacent(zone)) {
      if (isPort(l) ? power.equals(Engine.control(Data.SPACES.get(l))) : !enemyShips(power, l)) out.add(l);
    }
    return out;
  }

  static Command avoidAct(String[] p, String[] a, Random rng) {
    final String[] pf = p[2].split("#", -1);
    final List<String> zones = pf[0].isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(pf[0].split(",")));
    if (zones.isEmpty()) return advance();
    final String z = zones.get(0);
    String who = "";
    for (String o : powersAt(z)) if (!movers(p[1]).contains(o)) { who = o; break; }
    if (!Engine.mayAct(who)) return Engine.refuse("The " + Diplo.adj(who) + " naval units in " + z + " may avoid battle first (16.1).");
    zones.remove(0);
    Command c;
    if ("stay".equals(a.length > 0 ? a[0] : "")) c = Setup.say(who + " stays in " + z + " to fight (16.1).");
    else {
      final String to = a.length > 1 ? a[1] : "";
      if (!avoidTargets(who, z).contains(to)) return Engine.refuse(to + " is not a place " + who + " may avoid battle into (16.1).");
      final List<GamePiece> stack = of(z, who);
      final int[] d = Religion.roll(rng, 2);
      final int total = d[0] + d[1] + bestLeader(stack);
      final String roll = who + " tries to avoid battle from " + z + " to " + to + ": " + d[0] + "+" + d[1]
                          + (bestLeader(stack) > 0 ? " +" + bestLeader(stack) : "") + " = " + total;
      final Command st = setState("avoid", p[1], String.join(",", zones) + "#" + (pf.length > 1 ? pf[1] : ""));
      final Command w = rollWindow("avoid", who, z, to, total, roll);
      if (w != null) return st.append(w);
      return st.append(Setup.say(roll + (total >= 9 ? ", success (16.1)." : ", fails (16.1)."))).append(rollFinish("avoid", who, z, to, total));
    }
    return c.append(setState("avoid", p[1], String.join(",", zones) + "#" + (pf.length > 1 ? pf[1] : ""))).append(advance());
  }

  // ------------------------------------------------------------------ the next step

  /** Moves the naval move on to the next step that needs an answer, fighting the combats when none does. */
  static Command advance() {
    final String[] p = pending();
    if (p == null) return new NullCommand();
    switch (p[0]) {
      case "intercept": {
        final List<String> can = interceptors();
        if (!can.isEmpty()) return Setup.say(can.get(0).split("@")[0] + " may intercept (16.1).");
        final String[] f = p[2].split(";", -1);
        final List<String> zones = avoidZones(p[1], f[0], f[1]);
        return setState("avoid", p[1], String.join(",", zones) + "#" + f[2]).append(advanceAvoid());
      }
      case "avoid": return advanceAvoid();
      default: return new NullCommand();
    }
  }

  private static Command advanceAvoid() {
    final String[] p = pending();
    final String[] f = p[2].split("#", -1);
    final List<String> zones = f[0].isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(f[0].split(",")));
    // a zone with no enemy left, or no place to go, offers nothing
    while (!zones.isEmpty()) {
      final String z = zones.get(0);
      String who = "";
      for (String o : powersAt(z)) if (!movers(p[1]).contains(o)) { who = o; break; }
      if (!who.isEmpty() && !Minor.MINORS.contains(who) && !avoidTargets(who, z).isEmpty()) break;   // 22.1: an inactive minor never avoids battle
      zones.remove(0);
    }
    if (!zones.isEmpty()) {
      return setState("avoid", p[1], String.join(",", zones) + "#" + (f.length > 1 ? f[1] : ""))
             .append(Setup.say("The naval units in " + zones.get(0) + " may try to avoid battle (16.1)."));
    }
    return combats(p[1], f.length > 1 ? f[1] : "");
  }

  // ------------------------------------------------------------------ naval combat (16.2)

  /** The next naval combat of this move, through the Combat cards window (16.2 steps 3, 4); one at a time, as each
   *  may end in a retreat to choose. A combat already fought leaves one side gone, so the search starts afresh. */
  static Command combats(String active, String dests) {
    Command c = Engine.set("Naval", "");
    for (String loc : dests.isEmpty() ? new String[0] : dests.split(",")) {
      for (String att : new ArrayList<>(movers(active))) {
        if (of(loc, att).stream().noneMatch(Naval::isNaval)) continue;
        for (String def : Land.ORDER) {
          if (!Land.atWar(att, def) || of(loc, def).stream().noneMatch(Naval::isNaval)) continue;
          return c.append(Combat.start("naval", att, loc, active + "#" + dests));
        }
      }
    }
    return c;
  }

  /** After the Combat cards: the combat, then a retreat to choose, or the next combat. */
  static Command resolveCombat(String att, String loc, String context, String mods) {
    if ("dow".equals(context)) return resolveDow(att, loc, mods);
    String def = "";
    for (String o : Land.ORDER) if (Land.atWar(att, o) && of(loc, o).stream().anyMatch(Naval::isNaval)) { def = o; break; }
    if (def.isEmpty() || of(loc, att).stream().noneMatch(Naval::isNaval)) return new NullCommand();
    final String[] cx = context.split("#", -1);
    final Command[] out = new Command[1];
    janContext = context;
    try { fight(att, def, loc, mods, out); } finally { janContext = null; }
    Command c = out[0];
    if (!Engine.prop("Janissaries").isEmpty() || !Engine.prop("Rowers").isEmpty()) return c;   // waits for Janissaries (card 1) or Professional Rowers (card 34)
    if (Engine.prop("Naval").startsWith("retreat")) return c.append(setState("retreat", pending()[1], pending()[2] + "#" + cx[0] + "#" + (cx.length > 1 ? cx[1] : "")));
    return c.append(combats(cx[0], cx.length > 1 ? cx[1] : ""));
  }

  /** The context of the naval combat being fought ("dow" in the immediate battles after a declaration of war, 9.6),
   *  while Janissaries (card 1) may still pause it. */
  static String janContext;

  static int dice(List<GamePiece> ps) {
    int n = 0;
    for (GamePiece g : ps) n += Engine.name(g).endsWith(" squadron") ? 2 : isNaval(g) ? 1 : 0;
    return n + bestLeader(ps);
  }

  /** One naval combat (16.2); returns true if the attacker won. */
  static boolean fight(String att, String def, String loc, String mods, Command[] out) {
    final Random rng = Engine.rng();
    final List<GamePiece> a = of(loc, att), d = of(loc, def);
    int ad = dice(a) + Combat.extra(mods, "A", att, "naval"), dd = dice(d) + (isPort(loc) ? 1 : 0) + Combat.extra(mods, "D", def, "naval");
    int[] ar, dr;
    final String[] pre = Combat.takePreset();
    boolean rowersAsked = false;
    if (pre != null && pre.length > 4 && "rowers".equals(pre[4])) {   // Professional Rowers (card 34): asked; 3 more dice if played
      rowersAsked = true;
      ar = Combat.ints(pre[0]); dr = Combat.ints(pre[1]);
      if (Combat.has(mods, "A", 1)) ad += 4;
      if (Combat.has(mods, "D", 1)) dd += 4;
      if (Combat.has(mods, "A", 34)) { ar = Combat.concat(ar, Religion.roll(rng, 3, "Professional Rowers in " + loc)); ad += 3; }
      if (Combat.has(mods, "D", 34)) { dr = Combat.concat(dr, Religion.roll(rng, 3, "Professional Rowers in " + loc)); dd += 3; }
    }
    else if (pre != null) {   // Janissaries (card 1): the rolls already seen, and 4 more Ottoman dice if it was played
      ar = Combat.ints(pre[0]); dr = Combat.ints(pre[1]);
      if (Combat.has(mods, "A", 1)) { ar = Combat.concat(ar, Religion.roll(rng, 4, "Janissaries in " + loc)); ad += 4; }
      if (Combat.has(mods, "D", 1)) { dr = Combat.concat(dr, Religion.roll(rng, 4, "Janissaries in " + loc)); dd += 4; }
    }
    else {
      ar = Religion.roll(rng, ad, "naval combat in " + loc + ", " + att); dr = Religion.roll(rng, dd, "naval combat in " + loc + ", " + def);
      if (janContext != null && Combat.janissaries(att, List.of(def), mods)) {
        out[0] = Combat.janissaryWindow("naval", att, loc, janContext, mods, ar, dr, 0, 0,
          "Naval combat in " + loc + ": " + att + " " + ad + " dice " + Arrays.toString(ar) + ", " + Debate.hits(ar) + " hits; "
          + def + " " + dd + " dice " + Arrays.toString(dr) + ", " + Debate.hits(dr) + " hits.");
        return false;
      }
    }
    // 16.2 step 6: any power may then play Professional Rowers for one side (card 34; not in piracy)
    if (janContext != null && !rowersAsked) {
      final String rp = Combat.rowers("");
      if (!rp.isEmpty()) {
        out[0] = Combat.rowersWindow(att, def, loc, janContext, mods, ar, dr, rp,
          "Naval combat in " + loc + ": " + att + " " + ad + " dice " + Arrays.toString(ar) + ", " + Debate.hits(ar) + " hits; "
          + def + " " + dd + " dice " + Arrays.toString(dr) + ", " + Debate.hits(dr) + " hits.");
        return false;
      }
    }
    final int ah = Debate.hits(ar), dh = Debate.hits(dr);
    final boolean attWon = ah > dh;
    lastTie = ah == dh;
    Command c = Setup.say("Naval combat in " + loc + ": " + att + " " + ad + " dice " + Arrays.toString(ar) + ", " + ah + " hits; "
                          + def + " " + dd + " dice" + (isPort(loc) ? " (1 as defender in port)" : "") + " " + Arrays.toString(dr) + ", " + dh
                          + " hits. " + (attWon ? att : def) + " wins" + (ah == dh ? " the tie as defender" : "") + " (16.2).");
    c = c.append(Luck.hits(att, ar)).append(Luck.hits(def, dr));
    final List<GamePiece> aLost = casualties(a, dh, !attWon, att), dLost = casualties(d, ah, attWon, def);
    // both sides eliminated: the side that rolled more dice keeps 1 unit; equal dice, the defender (16.2 step 8)
    if (aLost.size() == ships(a) && dLost.size() == ships(d) && ships(a) + ships(d) > 0) {
      final List<GamePiece> keep = ad > dd ? aLost : dLost;
      if (!keep.isEmpty()) keep.remove(keep.size() - 1);
    }
    c = c.append(lose(aLost, att, a)).append(lose(dLost, def, d));
    // 16.2 step 9: in a port the attacker always retreats; at sea the loser does
    final String loser = isPort(loc) ? att : attWon ? def : att;
    if (!of(loc, loser).isEmpty()) c = c.append(retreatStart(loser, loc, loser.equals(att) ? def : att));
    final List<String> b = new ArrayList<>(beaten());
    for (GamePiece g : of(loc, attWon ? def : att)) b.add(g.getId());
    c = c.append(Engine.set("NavalBeaten", String.join(",", b)));
    out[0] = c;
    return attWon;
  }

  /** 16.2 step 8: 1 squadron per 2 hits; then, against the Ottoman, 1 corsair per hit left; an odd hit left costs the
   *  loser 1 more squadron. Squadrons go before corsairs. */
  static List<GamePiece> casualties(List<GamePiece> side, int hits, boolean loser) { return casualties(side, hits, loser, ""); }

  /** As above; the side's power (its owner's choice, 16.2 step 8) gives up loaned and minor allies' squadrons before
   *  its own. */
  static List<GamePiece> casualties(List<GamePiece> side, int hits, boolean loser, String power) {
    final List<GamePiece> sq = new ArrayList<>(), co = new ArrayList<>(), out = new ArrayList<>();
    for (GamePiece g : side) { if (Engine.name(g).endsWith(" squadron")) sq.add(g); else if (isNaval(g)) co.add(g); }
    if (!power.isEmpty()) sq.sort(java.util.Comparator.comparing(g -> Engine.name(g).startsWith(power + " ")));
    int h = hits;
    while (h >= 2 && !sq.isEmpty()) { out.add(sq.remove(0)); h -= 2; }
    while (h >= 1 && !co.isEmpty()) { out.add(co.remove(0)); h--; }
    if (h == 1 && loser && !sq.isEmpty()) out.add(sq.remove(0));
    return out;
  }

  /** Lost naval units go to the Turn Track (16.2 step 10); a side's leaders go too if it is wiped out. */
  static Command lose(List<GamePiece> lost, String power, List<GamePiece> side) {
    if (lost.isEmpty()) return new NullCommand();
    boolean mixed = false;
    for (GamePiece g : side) if (Engine.name(g).endsWith(" squadron") && !Engine.name(g).startsWith(power + " ")) mixed = true;
    Command c = Setup.say(power + " loses " + names(lost) + ", placed on the Turn Track (16.2"
                          + (mixed ? "; its choice: loaned and allied squadrons go before its own" : "") + ").");
    final List<GamePiece> gone = new ArrayList<>(lost);
    if (lost.size() == ships(side)) for (GamePiece g : side) if (isNavalLeader(g)) gone.add(g);
    final int[] at = Setup.region(Religion.EUROPE, "Turn " + Math.min(9, Engine.turn() + 1));
    for (GamePiece g : gone) {
      final GamePiece mark = Loans.marker(g);   // a loaned squadron lost: its Loaned marker comes off (9.2)
      if (mark != null) { final Command r = new RemovePiece(mark); r.execute(); c = c.append(r); }
      if (at != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(g, new Point(at[0], at[1])));
      else { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    }
    return c;
  }

  // ------------------------------------------------------------------ retreat (16.2 step 9)

  static List<String> retreatTargets(String power, String loc) {
    final List<String> out = new ArrayList<>();
    for (String l : adjacent(loc)) {
      if (enemyShips(power, l)) continue;
      if (isPort(l) && !power.equals(Engine.control(Data.SPACES.get(l)))) continue;
      if (isPort(loc) && isPort(l)) continue;
      out.add(l);
    }
    return out;
  }

  static Command retreatStart(String loser, String loc, String winner) {
    final List<String> to = retreatTargets(loser, loc);
    if (to.isEmpty()) {
      final List<GamePiece> left = of(loc, loser);
      Command c = Setup.say(loser + " has nowhere to retreat from " + loc + ": its naval units there are eliminated (16.2).");
      return c.append(lose(left, loser, left));
    }
    if (to.size() == 1) return retreatTo(loser, loc, to.get(0)).append(Setup.say("(The only place to retreat to.)"));
    return setState("retreat", loser, loc).append(Setup.say(loser + " retreats from " + loc + ": choose where (16.2)."));
  }

  static Command retreatTo(String loser, String loc, String to) {
    Command c = new NullCommand();
    for (GamePiece g : of(loc, loser)) c = c.append(put(g, to));
    return c.append(Setup.say(loser + " retreats its naval units from " + loc + " to " + to + " (16.2)."));
  }

  static Command retreatAct(String[] p, String[] a) {
    final String[] f = p[2].split("#", -1);
    if (!Engine.mayAct(p[1])) return Engine.refuse("The " + p[1] + " chooses where to retreat.");
    final String to = a.length > 0 ? a[0] : "";
    if (!retreatTargets(p[1], f[0]).contains(to)) return Engine.refuse(to + " is not a place " + p[1] + " may retreat to (16.2).");
    Command c = Engine.set("Naval", "").append(retreatTo(p[1], f[0], to));
    if (f.length > 1 && "dow".equals(f[1])) return c.append(dowContinue());
    return f.length > 2 ? c.append(combats(f[1], f[2])) : c;
  }

  // ------------------------------------------------------------------ war declared in the Action Phase (9.6)

  static boolean lastTie;

  /** NavalDow "declarer|target|zones fought|power to retreat after a tie|its zone", or null. */
  static String[] dowBattle() {
    final String p = Engine.prop("NavalDow");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  /** A state of war made in the Action Phase: an immediate naval battle in each sea zone where naval units of the two
   *  powers meet; equal hits, both retreat (9.6). Reading: the declarer attacks. */
  static Command atWar(String a, String b) {
    if (!Engine.prop("Naval").isEmpty() || !Engine.prop("NavalDow").isEmpty()) return new NullCommand();
    return Engine.set("NavalDow", String.join("|", a, b, "", "", "")).append(dowContinue());
  }

  static Command dowContinue() {
    final String[] d = dowBattle();
    if (d == null) return new NullCommand();
    if (!d[3].isEmpty()) {
      Command c = Engine.set("NavalDow", String.join("|", d[0], d[1], d[2], "", ""));
      if (of(d[4], d[3]).stream().anyMatch(Naval::isNaval)) {
        c = c.append(Setup.say("Equal hits: " + Data.the(d[3]) + " retreats too (9.6).")).append(retreatStart(d[3], d[4], d[3].equals(d[0]) ? d[1] : d[0]));
        if (Engine.prop("Naval").startsWith("retreat")) return c.append(setState("retreat", d[3], d[4] + "#dow"));
      }
      return c.append(dowContinue());
    }
    final List<String> done = d[2].isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(d[2].split(",")));
    for (String z : Data.SEAS.keySet()) {
      if (done.contains(z)) continue;
      if (of(z, d[0]).stream().noneMatch(Naval::isNaval) || of(z, d[1]).stream().noneMatch(Naval::isNaval)) continue;
      done.add(z);
      return Engine.set("NavalDow", String.join("|", d[0], d[1], String.join(",", done), "", ""))
                   .append(Setup.say(Data.The(d[0]) + " and " + Data.the(d[1]) + " are now at war with naval units in " + z + ": an immediate naval battle (9.6)."))
                   .append(Combat.start("naval", d[0], z, "dow"));
    }
    return Engine.set("NavalDow", "");
  }

  static Command resolveDow(String att, String loc, String mods) {
    final String[] d = dowBattle();
    final String def = d == null ? "" : d[1];
    if (def.isEmpty() || of(loc, att).stream().noneMatch(Naval::isNaval) || of(loc, def).stream().noneMatch(Naval::isNaval)) return dowContinue();
    final Command[] out = new Command[1];
    janContext = "dow";
    try { fight(att, def, loc, mods, out); } finally { janContext = null; }
    Command c = out[0];
    if (!Engine.prop("Janissaries").isEmpty() || !Engine.prop("Rowers").isEmpty()) return c;   // waits for Janissaries (card 1) or Professional Rowers (card 34)
    // at sea the loser (on a tie, the attacker) retreats in fight(); on a tie the defender retreats after it
    if (lastTie) c = c.append(Engine.set("NavalDow", String.join("|", d[0], d[1], d[2], def, loc)));
    if (Engine.prop("Naval").startsWith("retreat")) return c.append(setState("retreat", pending()[1], pending()[2] + "#dow"));
    return c.append(dowContinue());
  }

  /** The Turn menu for the step under way. */
  static void menu(javax.swing.JMenu into, java.util.function.Function<String[], javax.swing.JMenuItem> item) {
    final String[] p = pending();
    if (p == null || rollPending() != null || Combat.rowersPending() != null) return;   // Professional Rowers first (card 34)
    switch (p[0]) {
      case "declare": {
        if (!Engine.mayAct(p[1])) return;
        for (String pw : movers(p[1])) {
          final Set<String> locs = new LinkedHashSet<>();
          for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) if (isNaval(g) && pw.equals(owner(g))) locs.add(where(g));
          for (String from : locs) {
            if (from.isEmpty() || free(from, pw) == 0) continue;
            final javax.swing.JMenu fm = new javax.swing.JMenu(Diplo.adj(pw) + " naval units in " + from + " (" + free(from, pw) + " free)");
            for (String to : adjacent(from)) {
              for (int n = free(from, pw); n >= 1; n--) {
                if (moveBlock(p[1], from, to, n, pw).isEmpty()) fm.add(item.apply(new String[] {n + " to " + to, "naval", "add", from, to, String.valueOf(n), pw}));
              }
            }
            if (fm.getItemCount() > 0) into.add(fm);
          }
        }
        if (!declared().isEmpty()) into.add(item.apply(new String[] {"Make the declared moves", "naval", "go"}));
        break;
      }
      case "intercept": {
        // only the power that may intercept is asked, never the moving player (16.1 step 4; Mark, 2026-12-11)
        final List<String> can = interceptors();
        if (can.isEmpty()) break;
        final String first = can.get(0).split("@")[0];
        if (!Engine.mayAct(first)) break;
        for (String k : can) {
          final String who = k.split("@")[0], from = k.split("@")[1].split(">")[0], to = k.split(">")[1];
          if (who.equals(first)) into.add(item.apply(new String[] {who + ": intercept from " + from + " into " + to, "naval", "try", from, to}));
        }
        into.add(item.apply(new String[] {first + ": don't intercept", "naval", "none"}));
        break;
      }
      case "avoid": {
        final String z = p[2].split("#")[0].split(",")[0];
        String who = "";
        for (String o : powersAt(z)) if (!movers(p[1]).contains(o)) { who = o; break; }
        if (who.isEmpty() || !Engine.mayAct(who)) break;                 // the power that may avoid battle is asked (16.1)
        for (String to : avoidTargets(who, z)) into.add(item.apply(new String[] {who + ": avoid battle into " + to, "naval", "avoid", to}));
        into.add(item.apply(new String[] {who + ": stay and fight", "naval", "stay"}));
        break;
      }
      case "retreat":
        if (!Engine.mayAct(p[1])) break;
        for (String to : retreatTargets(p[1], p[2].split("#")[0])) into.add(item.apply(new String[] {p[1] + ": retreat to " + to, "naval", to}));
        break;
      default: break;
    }
  }

  static String title() {
    final String[] p = pending();
    if (p == null) return "";
    switch (p[0]) {
      case "declare": return p[1] + ": Naval Move, declare the moves";
      case "intercept": { final List<String> can = interceptors(); return can.isEmpty() ? "Naval Move: interception" : can.get(0).split("@")[0] + " may intercept (Naval Move, 16.1)"; }
      case "avoid": return "Naval Move: avoid battle";
      case "retreat": return p[1] + ": naval retreat from " + p[2].split("#")[0];
      default: return "Naval Move";
    }
  }
}
