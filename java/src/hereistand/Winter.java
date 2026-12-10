package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

/**
 * The Winter Phase's returning home, alliances and replacements (19.3 to 19.5), done by the rules code (Mark's test
 * report, 2026-12-10: "Wintering rules not enforced"). Where the rules leave the owner a choice, the code takes the one
 * that keeps the most units and says so in the log: a stack that must move goes to the nearest fortified space its power
 * controls with room (4 land units, capitals unlimited) along a path that avoids attrition if there is one, else to a
 * capital so reached, else to the nearest space anyway and takes attrition (half, rounded up, mercenaries first).
 * Units already in a fortified space their power controls stay (the return to the capital is optional), apart from the
 * excess over 4.
 */
final class Winter {
  private Winter() { }

  static final int LIMIT = 4;

  // ------------------------------------------------------------------ naval units (19.3)

  /** Naval units not in a port their major power controls go to the nearest such port by sea; none: eliminated. */
  static Command naval() {
    Command c = new NullCommand();
    final Map<String, List<GamePiece>> byPlace = new LinkedHashMap<>();
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if (!Naval.isNaval(g) && !Naval.isNavalLeader(g)) continue;
      final String loc = Naval.where(g);
      if (!loc.isEmpty()) byPlace.computeIfAbsent(loc, k -> new ArrayList<>()).add(g);
    }
    for (Map.Entry<String, List<GamePiece>> e : byPlace.entrySet()) {
      final Map<String, List<GamePiece>> byOwner = new LinkedHashMap<>();
      for (GamePiece g : e.getValue()) byOwner.computeIfAbsent(Naval.owner(g), k -> new ArrayList<>()).add(g);
      for (Map.Entry<String, List<GamePiece>> o : byOwner.entrySet()) {
        final String pw = o.getKey(), loc = e.getKey();
        final Data.Space here = Data.SPACES.get(loc);
        if (here != null && pw.equals(Engine.control(here))) continue;                     // home already
        final String port = nearestPort(pw, loc);
        if (port == null) {
          for (GamePiece g : o.getValue()) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
          c = c.append(Setup.say("Winter: " + Data.the(pw) + "'s naval units in " + loc + " have no port to return to and are eliminated (19.3)."));
          continue;
        }
        for (GamePiece g : o.getValue()) c = c.append(Naval.put(g, port));
        c = c.append(Setup.say("Winter: " + Data.the(pw) + "'s " + Naval.names(o.getValue()) + " return from " + loc + " to " + port + " (19.3)."));
      }
    }
    return c;
  }

  /** The nearest port the power controls, by sea zones (through sea zones only), or null. */
  static String nearestPort(String pw, String from) {
    final ArrayDeque<String> q = new ArrayDeque<>();
    final Map<String, Integer> d = new HashMap<>();
    q.add(from);
    d.put(from, 0);
    String best = null;
    int bd = Integer.MAX_VALUE;
    while (!q.isEmpty()) {
      final String n = q.poll();
      final int dn = d.get(n);
      if (dn > bd) break;
      final Data.Space s = Data.SPACES.get(n);
      if (s != null && !n.equals(from)) {                                   // a port: an end, never a way through
        if (pw.equals(Engine.control(s)) && dn < bd) { best = n; bd = dn; }
        continue;
      }
      for (String m : Naval.adjacent(n)) if (!d.containsKey(m)) { d.put(m, dn + 1); q.add(m); }
    }
    return best;
  }

  // ------------------------------------------------------------------ land units (19.3)

  /** The power whose control counts for these units: a minor's major ally (22.3), else the power itself. */
  static String side(String printed) {
    if (Land.ORDER.contains(printed)) return printed;
    final String a = Minor.ally(printed);
    return a.isEmpty() ? printed : a;
  }

  /** Where the units may winter as "capital": a major's capitals, a minor's keys (Scotland: Edinburgh and Stirling). */
  static List<Data.Space> homes(String printed) {
    final List<Data.Space> out = new ArrayList<>();
    if ("Protestant".equals(printed)) return out;
    if (Land.ORDER.contains(printed)) return Spring.capitals(printed);
    for (Data.Space s : Data.SPACES.values()) if (printed.equals(s.home) && s.key()) out.add(s);
    if ("Scotland".equals(printed)) { final Data.Space st = Data.SPACES.get("Stirling"); if (st != null && !out.contains(st)) out.add(st); }
    return out;
  }

  private static String printed(GamePiece g) {
    final Matcher m = Land.UNIT.matcher(Engine.name(g));
    if (m.matches()) return m.group(1);
    return Land.isLeader(g) ? Data.LEADERS.get(Engine.name(g)).power : "";
  }

  /** Land units in the space of all powers (for the limit of 4). */
  private static int landUnits(Data.Space s) {
    int n = 0;
    for (GamePiece g : Religion.at(s)) if (Land.isUnit(g)) n += Land.strength(g);
    return n;
  }

  /** Spaces one land step away, and ports joined by sea (paths may cross any sea zones, 19.3). */
  private static final Map<String, List<String>> NEXT = new HashMap<>();   // map data only: worked out once

  private static List<String> next(Data.Space s, boolean bySea) {
    if (bySea) return NEXT.computeIfAbsent(s.name, k -> next(s));
    return new ArrayList<>(s.adjacent);
  }

  private static List<String> next(Data.Space s) {
    final boolean bySea = true;
    final List<String> out = new ArrayList<>(s.adjacent);
    if (bySea && !s.seas.isEmpty()) {
      final ArrayDeque<String> q = new ArrayDeque<>(s.seas);
      final java.util.Set<String> seen = new java.util.HashSet<>(s.seas);
      while (!q.isEmpty()) {
        final String z = q.poll();
        for (String m : Naval.adjacent(z)) {
          if (Data.SPACES.containsKey(m)) { if (!out.contains(m) && !m.equals(s.name)) out.add(m); }
          else if (seen.add(m)) q.add(m);
        }
      }
    }
    return out;
  }

  /** Direct distances over land (control ignored, 19.3 step 2), from the space. */
  static Map<String, Integer> distances(Data.Space from) {
    final Map<String, Integer> d = new HashMap<>();
    final ArrayDeque<Data.Space> q = new ArrayDeque<>();
    d.put(from.name, 0);
    q.add(from);
    while (!q.isEmpty()) {
      final Data.Space s = q.poll();
      for (String n : next(s, true)) {
        final Data.Space t = Data.SPACES.get(n);
        if (t != null && !d.containsKey(n)) { d.put(n, d.get(s.name) + 1); q.add(t); }
      }
    }
    return d;
  }

  /** A path without attrition: every space after the first friendly to the power and free of unrest (19.3). */
  static boolean safe(String pw, Data.Space from, Data.Space to) {
    if (from == to) return true;
    final ArrayDeque<Data.Space> q = new ArrayDeque<>();
    final java.util.Set<String> seen = new java.util.HashSet<>();
    q.add(from);
    seen.add(from.name);
    while (!q.isEmpty()) {
      final Data.Space s = q.poll();
      for (String n : next(s, true)) {
        final Data.Space t = Data.SPACES.get(n);
        if (t == null || !seen.add(n) || !Land.friendly(pw, t) || Religion.unrest(t)) continue;
        if (t == to) return true;
        q.add(t);
      }
    }
    return false;
  }

  /** Every land unit and army leader goes home as 19.3 directs; then the stacking limit in friendly fortresses. */
  static Command land() {
    Command c = new NullCommand();
    final List<String> powers = new ArrayList<>(Land.ORDER);
    for (String m : Minor.MINORS) if (!Minor.ally(m).isEmpty()) powers.add(m);
    for (String pw : powers) c = c.append(land(pw));
    return c;
  }

  private static Command land(String printed) {
    Command c = new NullCommand();
    final String pw = side(printed);
    final List<Data.Space> homes = homes(printed);
    final Map<String, Integer> room = new HashMap<>();       // land units each friendly fortress may still take
    for (Data.Space s : Data.SPACES.values()) {
      if (!s.fortified() || !pw.equals(Engine.control(s))) continue;
      room.put(s.name, homes.contains(s) ? 99 : Math.max(0, LIMIT - landUnits(s)));
    }
    for (Data.Space s : new ArrayList<>(Data.SPACES.values())) {
      final List<GamePiece> units = new ArrayList<>(), leaders = new ArrayList<>();
      for (GamePiece g : Religion.at(s)) {
        if (!printed.equals(printed(g))) continue;
        if (Land.isUnit(g)) units.add(g); else if (Land.isLeader(g)) leaders.add(g);
      }
      if (units.isEmpty() && leaders.isEmpty()) continue;
      final boolean home = homes.contains(s) && pw.equals(Engine.control(s));
      if (home) continue;                                                       // in its capital: may not move
      final boolean stays = s.fortified() && pw.equals(Engine.control(s));
      int n = Land.units(units);
      int keep = 0;
      if (stays) {                                                              // step 1: the excess over 4 goes to a capital
        final int others = landUnits(s) - n;
        keep = Math.max(0, Math.min(n, LIMIT - others));
        if (keep == n) continue;
      }
      c = c.append(send(printed, pw, s, units, leaders, n - keep, keep, homes, room, stays));
    }
    return c;
  }

  /** Moves `move` of the units (and the leaders, if the space is left empty) from the space; `keep` stay. */
  private static Command send(String printed, String pw, Data.Space s, List<GamePiece> units, List<GamePiece> leaders,
                              int move, int keep, List<Data.Space> homes, Map<String, Integer> room, boolean excess) {
    Command c = new NullCommand();
    final List<String> tokens = tokens(units);                 // one entry a unit: its type ("France regular")
    // the units that stay keep the regulars; mercenaries go first (they are the ones lost to attrition too)
    tokens.sort((a, b) -> Integer.compare(rank(b), rank(a)));
    final List<String> staying = new ArrayList<>(tokens.subList(tokens.size() - keep, tokens.size()));
    final List<String> going = new ArrayList<>(tokens.subList(0, tokens.size() - keep));
    final Map<Data.Space, List<String>> plan = new LinkedHashMap<>();
    final List<String> lostAll = new ArrayList<>();
    final Map<String, Integer> dist = distances(s);
    while (!going.isEmpty()) {
      final Data.Space to = destination(printed, pw, s, homes, room, dist, excess);
      if (to == null) { lostAll.addAll(going); going.clear(); break; }
      final int fit = Math.min(going.size(), room.getOrDefault(to.name, homes.contains(to) ? 99 : 0));
      final List<String> part = new ArrayList<>(going.subList(0, fit));
      going.subList(0, fit).clear();
      room.put(to.name, room.getOrDefault(to.name, 0) - fit);
      plan.computeIfAbsent(to, k -> new ArrayList<>()).addAll(part);
    }
    // take the units off the space, then put back the ones staying and place the rest where they go
    for (GamePiece g : units) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    c = c.append(place(staying, s));
    for (Map.Entry<Data.Space, List<String>> e : plan.entrySet()) {
      final Data.Space to = e.getKey();
      final List<String> part = e.getValue();
      final boolean ok = safe(pw, s, to);
      final int lost = ok ? 0 : (part.size() + 1) / 2;
      final List<String> arrive = new ArrayList<>(part.subList(lost, part.size()));
      c = c.append(place(arrive, to));
      c = c.append(Setup.say("Winter: " + part.size() + " " + Diplo.adj(printed) + " unit" + (part.size() > 1 ? "s" : "") + " from " + s.name
        + (excess ? " (over the limit of 4)" : "") + " go" + (part.size() > 1 ? "" : "es") + " to " + to.name
        + (ok ? "" : "; no friendly path free of unrest, so " + lost + " " + (lost > 1 ? "are" : "is") + " lost to attrition") + " (19.3)."));
    }
    if (!lostAll.isEmpty()) {
      c = c.append(Setup.say("Winter: " + lostAll.size() + " " + Diplo.adj(printed) + " unit" + (lostAll.size() > 1 ? "s" : "") + " in " + s.name
        + (lostAll.size() > 1 ? " have" : " has") + " no fortified space or capital under friendly control to return to and "
        + (lostAll.size() > 1 ? "are" : "is") + " eliminated (19.3)."));
    }
    // army leaders: with the biggest group leaving, if the space is left without their units; else to a capital (19.3 step 3)
    if (!leaders.isEmpty() && staying.isEmpty()) {
      Data.Space with = null;
      int most = 0;
      for (Map.Entry<Data.Space, List<String>> e : plan.entrySet()) if (e.getValue().size() > most) { most = e.getValue().size(); with = e.getKey(); }
      if (with == null) for (Data.Space h : homes) if (pw.equals(Engine.control(h))) { with = h; break; }
      for (GamePiece l : leaders) {
        if (with == null) { c = c.append(Setup.say("Winter: " + Engine.name(l) + " has nowhere friendly to go and stays in " + s.name + " (19.3).")); continue; }
        c = c.append(Land.place(l, with)).append(Setup.say("Winter: " + Engine.name(l) + " goes to " + with.name + " (19.3 step 3)."));
      }
    }
    return c;
  }

  /** The best place for the next units leaving the space: nearest friendly fortress with room reached without
   *  attrition, else a capital so reached, else the nearest with room (attrition); null when none (19.3, exceptions). */
  private static Data.Space destination(String printed, String pw, Data.Space s, List<Data.Space> homes,
                                        Map<String, Integer> room, Map<String, Integer> dist, boolean excess) {
    final List<Data.Space> forts = new ArrayList<>();
    if (!excess) {                                       // step 1's excess goes to the capital; step 2 may use either
      for (Map.Entry<String, Integer> r : room.entrySet()) {
        final Data.Space t = Data.SPACES.get(r.getKey());
        if (t != null && t != s && r.getValue() > 0 && !homes.contains(t) && dist.containsKey(t.name)) forts.add(t);
      }
      forts.sort((a, b) -> Integer.compare(dist.get(a.name), dist.get(b.name)));
      // only the nearest fortified spaces count (equidistant ones alike)
      if (!forts.isEmpty()) {
        final int near = dist.get(forts.get(0).name);
        forts.removeIf(t -> dist.get(t.name) != near);
      }
    }
    final List<Data.Space> caps = new ArrayList<>();
    for (Data.Space h : homes) if (pw.equals(Engine.control(h))) caps.add(h);   // an enemy-held capital takes no units
    for (Data.Space t : forts) if (safe(pw, s, t)) return t;
    for (Data.Space t : caps) if (safe(pw, s, t)) return t;
    if (!forts.isEmpty()) return forts.get(0);
    if (!caps.isEmpty()) return caps.get(0);
    if ("Protestant".equals(printed)) {                  // no capital: the next nearest fortress with room (exception 1)
      Data.Space best = null;
      for (Map.Entry<String, Integer> r : room.entrySet()) {
        final Data.Space t = Data.SPACES.get(r.getKey());
        if (t == null || t == s || r.getValue() <= 0 || !dist.containsKey(t.name)) continue;
        if (best == null || dist.get(t.name) < dist.get(best.name)) best = t;
      }
      return best;
    }
    return null;
  }

  private static int rank(String type) { return type.endsWith("mercenary") ? 2 : type.endsWith("cavalry") ? 1 : 0; }

  private static List<String> tokens(List<GamePiece> units) {
    final List<String> out = new ArrayList<>();
    for (GamePiece g : units) {
      final Matcher m = Land.UNIT.matcher(Engine.name(g));
      if (!m.matches()) continue;
      for (int i = 0; i < Integer.parseInt(m.group(3)); i++) out.add(m.group(1) + " " + m.group(2));
    }
    return out;
  }

  private static Command place(List<String> tokens, Data.Space s) {
    Command c = new NullCommand();
    final Map<String, Integer> n = new LinkedHashMap<>();
    for (String t : tokens) n.merge(t, 1, Integer::sum);
    for (Map.Entry<String, Integer> e : n.entrySet()) {
      final int[] added = new int[1];
      c = c.append(Counters.add(e.getKey(), e.getValue(), s, added));
    }
    return c;
  }

  // ------------------------------------------------------------------ alliances and replacements (19.4, 19.5)

  /** Allied markers between two major powers come off; alliances with minor powers stay (19.4). */
  static Command alliances() {
    Command c = new NullCommand();
    final VASSAL.build.module.Map m = Engine.map(Religion.EUROPE);
    if (m == null) return c;
    int n = 0;
    for (GamePiece g : Engine.pieces(m)) {
      if (!"Allied".equals(Engine.name(g))) continue;
      final String[] two = m.locationName(g.getPosition()).split(" and ");
      if (two.length != 2) continue;
      final String a = Land.PAIR.get(two[0].replace("the ", "")), b = Land.PAIR.get(two[1].replace("the ", ""));
      if (a == null || b == null || !Land.ORDER.contains(a) || !Land.ORDER.contains(b)) continue;
      final Command r = new RemovePiece(g);
      r.execute();
      c = c.append(r);
      n++;
    }
    return n == 0 ? c : c.append(Setup.say("Winter: the alliances between major powers end (" + n + " Allied marker" + (n > 1 ? "s" : "") + " removed, 19.4)."));
  }

  /** 1 regular in each capital under its power's control and not in unrest; never the Protestant (19.5). */
  static Command replacements() {
    Command c = new NullCommand();
    for (String pw : Engine.players()) {
      if ("Protestant".equals(pw) || !Land.ORDER.contains(pw)) continue;
      for (Data.Space cap : Spring.capitals(pw)) {
        if (!pw.equals(Engine.control(cap)) || Religion.unrest(cap)) continue;
        c = c.append(Diplo.units(pw + " regular", 1, cap)).append(Setup.say("Winter: 1 " + Diplo.adj(pw) + " regular joins in " + cap.name + " (19.5)."));
      }
    }
    return c;
  }
}
