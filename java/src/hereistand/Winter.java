// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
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
 * The Winter Phase's returning home, alliances and replacements (19.3 to 19.5). Land units go home power by power in
 * impulse order (Mark, 2026-12-10: "No opportunity to adjust the units"): the owner clicks a stack to send units and
 * leaders to a capital or to the nearest friendly fortress if it has room (the lit spaces), then "Done" sends the rest home
 * by the rules; a bot's power goes straight to the rules. For what is left, where the rules leave the owner a choice,
 * the code takes the one that keeps the most units and says so in the log: a stack that must move goes to the nearest fortified space its power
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
    final List<String> from = new ArrayList<>();                 // id=place before Winter, for a later choice of port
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
        if (here != null && held(pw, here)) continue;                     // home already
        final String port = nearestPort(pw, loc);
        if (port == null) {
          for (GamePiece g : o.getValue()) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
          c = c.append(Setup.say("Winter: " + Data.the(pw) + "'s naval units in " + loc + " have no port to return to and are eliminated (19.3)."));
          continue;
        }
        for (GamePiece g : o.getValue()) c = c.append(Naval.put(g, port));
        final List<String> ports = nearestPorts(pw, loc);
        if (ports.size() > 1) for (GamePiece g : o.getValue()) from.add(g.getId() + "=" + loc);
        c = c.append(Setup.say("Winter: " + Naval.names(o.getValue()) + (o.getValue().size() == 1 ? " returns" : " return") + " from " + loc + " to " + port
          + (ports.size() > 1 ? "; " + Data.the(pw) + " may send " + (o.getValue().size() == 1 ? "it" : "them") + " to " + String.join(" or ", ports) + " instead, as near" : "") + " (19.3)."));
      }
    }
    return c.append(Engine.set(NAVAL_FROM, String.join(",", from)));
  }

  /** Naval units sent to port this Winter that may go to another port as near (19.3): "id=place before Winter". */
  static final String NAVAL_FROM = "WinterNavalFrom";

  /** Every port the power controls at the nearest distance by sea from the place (19.3: equidistant ports are the
   *  owner's choice, and a stack may split between them). */
  static List<String> nearestPorts(String pw, String from) {
    final ArrayDeque<String> q = new ArrayDeque<>();
    final Map<String, Integer> d = new HashMap<>();
    q.add(from);
    d.put(from, 0);
    final List<String> best = new ArrayList<>();
    int bd = Integer.MAX_VALUE;
    while (!q.isEmpty()) {
      final String n = q.poll();
      final int dn = d.get(n);
      if (dn > bd) break;
      final Data.Space s = Data.SPACES.get(n);
      if (s != null && !n.equals(from)) {
        if (held(pw, s)) { if (dn < bd) { best.clear(); bd = dn; } best.add(n); }
        continue;
      }
      for (String m : Naval.adjacent(n)) if (!d.containsKey(m)) { d.put(m, dn + 1); q.add(m); }
    }
    return best;
  }

  /** Where this naval unit came from before Winter, if it may still choose its port; else "". */
  static String navalOrigin(GamePiece g) {
    for (String e : Engine.prop(NAVAL_FROM).split(",")) {
      final int i = e.indexOf('=');
      if (i > 0 && e.substring(0, i).equals(g.getId())) return e.substring(i + 1);
    }
    return "";
  }

  /** The ports this naval unit may winter in instead of where it is now (19.3), while its power hasn't finished Winter. */
  static List<String> navalTargets(GamePiece g) {
    final String o = navalOrigin(g), pw = Naval.owner(g);
    if (o.isEmpty() || !"Winter".equals(Engine.phase()) || "all".equals(Engine.prop(DONE)) || list(DONE).contains(pw)) return new ArrayList<>();
    final List<String> out = nearestPorts(pw, o);
    out.remove(Naval.where(g));
    return out;
  }

  /** act("winter", "naval", ids, port): the owner sends naval units to another port as near as the one they were
   *  sent to (19.3); again and again until its Winter is done (Mark, 2026-12-11: drag fleets between valid ports). */
  static Command navalAct(String[] a) {
    if (a.length < 3) return Engine.refuse("Winter: name the naval units and the port (19.3).");
    final List<GamePiece> f = Land.byIds(a[1]);
    if (f.isEmpty()) return Engine.refuse("Winter: no such naval units.");
    final String pw = Naval.owner(f.get(0)), port = a[2];
    for (GamePiece g : f) {
      if (!Naval.owner(g).equals(pw)) return Engine.refuse("Send one power's naval units at a time (19.3).");
      if (!Engine.mayAct(pw)) return Engine.refuse(Data.The(pw) + "'s naval units are not yours to move.");
      if (navalOrigin(g).isEmpty()) return Engine.refuse(Engine.name(g) + " went to the only nearest port it could: naval units go to the nearest port their power controls (19.3).");
      if (!navalTargets(g).contains(port) && !port.equals(Naval.where(g))) {
        if (list(DONE).contains(pw) || "all".equals(Engine.prop(DONE))) return Engine.refuse(Data.The(pw) + " has finished its Winter moves (19.3).");
        return Engine.refuse(port + " is not one of the nearest ports " + Data.the(pw) + " controls from " + navalOrigin(g) + " ("
          + String.join(", ", nearestPorts(pw, navalOrigin(g))) + ") (19.3).");
      }
    }
    final String was = Naval.where(f.get(0));
    Command c = new NullCommand();
    for (GamePiece g : f) c = c.append(Naval.put(g, port));
    return c.append(Setup.say("Winter: " + Data.the(pw) + " sends " + Naval.names(f) + " from " + was + " to " + port + " instead, as near (19.3)."));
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
        if (held(pw, s) && dn < bd) { best = n; bd = dn; }
        continue;
      }
      for (String m : Naval.adjacent(n)) if (!d.containsKey(m)) { d.put(m, dn + 1); q.add(m); }
    }
    return best;
  }

  // ------------------------------------------------------------------ land units (19.3)

  /** The power whose control counts for these units: a minor's major ally (22.3), else the power itself. */
  /** Is the space controlled by this power, counting its active minor allies' spaces (22.3: an allied minor's home
   *  spaces count as the major's; Mark, 2026-12-14: Buda, retaken for Hungary, was never offered in Winter)? */
  static boolean held(String side, Data.Space t) {
    final String c = Engine.control(t);
    return side.equals(c) || (!Land.ORDER.contains(c) && !"Independent".equals(c) && side.equals(Minor.ally(c)));
  }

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
    // Stirling only in the 500th (a fortress with its Upgrade Kit); the 2010 Scots winter in Edinburgh
    if ("Scotland".equals(printed) && !Cards.originalEdition()) { final Data.Space st = Data.SPACES.get("Stirling"); if (st != null && !out.contains(st)) out.add(st); }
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

  /** Direct distances (control ignored, 19.3 step 2), from the space: each land space and each sea zone crossed
   *  counts 1, as in 12.5 ("Count sea zones as a space"). Before v0.3.98 a sea crossing of any length counted 1, so
   *  from Trieste the Greek ports looked nearer than Vienna (issue 112). Sea zones are left out of the result. */
  static Map<String, Integer> distances(Data.Space from) { return distances(from, ""); }

  /** 19.3 exception 3: before the Schmalkaldic League, Hapsburg units may not move into or through an electorate. */
  static boolean barred(String side, String space) {
    return "Hapsburg".equals(side) && !"true".equals(Engine.prop("Schmalkaldic")) && Data.ELECTORATES.contains(space);
  }

  static Map<String, Integer> distances(Data.Space from, String side) {
    final Map<String, Integer> d = new HashMap<>();
    final ArrayDeque<String> q = new ArrayDeque<>();
    d.put(from.name, 0);
    q.add(from.name);
    while (!q.isEmpty()) {
      final String n = q.poll();
      final Data.Space s = Data.SPACES.get(n);
      final List<String> nb = new ArrayList<>();
      if (s != null) { nb.addAll(s.adjacent); nb.addAll(s.seas); }
      else nb.addAll(Naval.adjacent(n));
      for (String m : nb) {
        if (d.containsKey(m) || (!Data.SPACES.containsKey(m) && !Data.SEAS.containsKey(m)) || barred(side, m)) continue;
        d.put(m, d.get(n) + 1);
        q.add(m);
      }
    }
    d.keySet().removeIf(k -> !Data.SPACES.containsKey(k));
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

  /** Before the Schmalkaldic League the Protestant can not move military units (21.6): its regulars stay in the
   *  electorates they were placed in, through the Winter too (at the League, those in Catholic electorates are
   *  displaced, 21.6, so they must still be there). */
  static boolean frozen(String printed) {
    return "Protestant".equals(printed) && !"true".equals(Engine.prop("Schmalkaldic"));
  }

  private static Command land(String printed) {
    if (frozen(printed)) return new NullCommand();
    Command c = new NullCommand();
    final String pw = side(printed);
    final List<Data.Space> homes = homes(printed);
    final Map<String, Integer> room = new HashMap<>();       // land units each friendly fortress may still take
    for (Data.Space s : Data.SPACES.values()) {
      if (!s.fortified() || !held(pw, s)) continue;
      room.put(s.name, homes.contains(s) ? 99 : Math.max(0, LIMIT - landUnits(s)));
    }
    for (Data.Space s : new ArrayList<>(Data.SPACES.values())) {
      final List<GamePiece> units = new ArrayList<>(), leaders = new ArrayList<>();
      for (GamePiece g : Religion.at(s)) {
        if (!printed.equals(printed(g))) continue;
        if (Land.isUnit(g)) units.add(g); else if (Land.isLeader(g) && !Naval.isNavalLeader(g)) leaders.add(g);
      }
      if (units.isEmpty() && leaders.isEmpty()) continue;
      final boolean home = homes.contains(s) && held(pw, s);
      if (home) continue;                                                       // in its capital: may not move
      final boolean stays = s.fortified() && held(pw, s);
      int n = Land.units(units);
      int keep = 0;
      // an army leader whose space was left empty this winter goes to a capital (19.3 step 3)
      final boolean leftEmpty = units.isEmpty() && left().contains(s.name);
      if (stays && !leftEmpty) {                                                // step 1: the excess over 4 goes to a capital
        final int others = landUnits(s) - n;
        keep = Math.max(0, Math.min(n, LIMIT - others));
        if (keep == n) continue;
      }
      c = c.append(send(printed, pw, s, units, leaders, n - keep, keep, homes, room, stays));
    }
    return c;
  }

  // ------------------------------------------------------------------ the owner's choices, power by power (19.3)

  private static final String DONE = "WinterDone", LEFT = "WinterLeft";

  private static List<String> list(String prop) {
    final List<String> out = new ArrayList<>();
    for (String x : Engine.prop(prop).split(",")) if (!x.isBlank()) out.add(x);
    return out;
  }

  private static List<String> left() { return list(LEFT); }

  /** The power whose land units go home now, or "" (none, or not the Winter Phase). */
  static String next() {
    if (!"Winter".equals(Engine.phase()) || "all".equals(Engine.prop(DONE))) return "";
    final List<String> done = list(DONE);
    for (String p : Engine.players()) if (Land.ORDER.contains(p) && !done.contains(p)) return p;
    return "";
  }

  /** The printed powers whose units this power brings home: itself and the minor powers allied to it (22.3). */
  private static List<String> groups(String pw) {
    final List<String> out = new ArrayList<>(List.of(pw));
    for (String m : Minor.MINORS) if (pw.equals(Minor.ally(m))) out.add(m);
    return out;
  }

  /** This power's (and its minor allies') land units and army leaders in the space. */
  static List<GamePiece> pieces(String pw, Data.Space s) {
    final List<String> gs = groups(pw);
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : Religion.at(s)) {
      if (!(Land.isUnit(g) || (Land.isLeader(g) && !Naval.isNavalLeader(g)))) continue;
      if (gs.contains(printed(g))) out.add(g);
    }
    return out;
  }

  /** Whether the power has land units or leaders anywhere but a capital (or minor key) it controls. */
  private static boolean anyAway(String pw) {
    for (Data.Space s : Data.SPACES.values()) {
      for (GamePiece g : pieces(pw, s)) {
        final String pr = printed(g);
        if (frozen(pr)) continue;
        if (!(homes(pr).contains(s) && held(side(pr), s))) return true;
      }
    }
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if ((Naval.isNaval(g) || Naval.isNavalLeader(g)) && pw.equals(Naval.owner(g)) && !navalTargets(g).isEmpty()) return true;   // a port to choose
    }
    return false;
  }

  /** The land phase starts: the first power to choose, powers with nothing away and bots' powers by the rules. */
  static Command begin() {
    return Engine.set(DONE, "").append(Engine.set(LEFT, "")).append(advance());
  }

  /** Powers with nothing to choose (or a bot's) go home by the rules; when every power is done, 19.4 to 19.8. */
  private static Command advance() {
    Command c = new NullCommand();
    for (String p = next(); !p.isEmpty(); p = next()) {
      if (anyAway(p) && !Bot.plays(p)) {
        return c.append(Setup.say("Winter: " + Data.The(p) + " returns its land units home: click a stack to send units and leaders"
          + " to a capital or the nearest fortified space with room, then Done; the rest go home by the rules (19.3)."));
      }
      c = c.append(finishPower(p));
    }
    return c;
  }

  /** What is left of this power's units goes home by the rules; it is done. */
  private static Command finishPower(String pw) {
    Command c = new NullCommand();
    for (String g : groups(pw)) c = c.append(land(g));
    final List<String> done = list(DONE);
    done.add(pw);
    return c.append(Engine.set(DONE, String.join(",", done)));
  }

  /** Every power's land units home by the rules (the phase ended early), then 19.4 to 19.8. */
  static Command finishAll() {
    Command c = new NullCommand();
    for (String p = next(); !p.isEmpty(); p = next()) c = c.append(finishPower(p));
    return c;
  }

  /** The rest of the Winter Phase, once the land units are home (19.4 to 19.8). */
  static Command rest() {
    if (!"Winter".equals(Engine.phase()) || "all".equals(Engine.prop(DONE))) return new NullCommand();
    // the besiegers have gone home: their sieges are over (15.3; the Fable review, 2026-12-11)
    Command sieges = new NullCommand();
    for (Data.Space s : Data.SPACES.values()) if (s.fortified()) sieges = sieges.append(Land.checkSiege(s));
    return sieges.append(Engine.set(DONE, "all")).append(Engine.set(NAVAL_FROM, "")).append(alliances()).append(replacements()).append(Piracy.winter())
      .append(Debate.uncommitAll()).append(Rulers.winter());
  }

  /** The choices for the power going home now: Done (the units it moves are moved from the map). */
  static List<String[]> choices() {
    final List<String[]> out = new ArrayList<>();
    final String pw = next();
    if (pw.isEmpty() || !Engine.mayAct(pw)) return out;
    final Map<String, List<GamePiece>> groups = new LinkedHashMap<>();
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if (!(Naval.isNaval(g) || Naval.isNavalLeader(g)) || !pw.equals(Naval.owner(g)) || navalTargets(g).isEmpty()) continue;
      groups.computeIfAbsent(Naval.where(g), k -> new ArrayList<>()).add(g);
    }
    for (Map.Entry<String, List<GamePiece>> e : groups.entrySet()) {
      for (String t : navalTargets(e.getValue().get(0))) {
        out.add(new String[] {"Winter: send " + Naval.names(e.getValue()) + " from " + e.getKey() + " to " + t + " instead (19.3)", "winter", "naval", Land.ids(e.getValue()), t});
      }
    }
    out.add(new String[] {"Winter: " + pw + " done, the rest go home by the rules (19.3)", "winter", "done"});
    return out;
  }

  /** Why these pieces can't go home from the space now, or "" (19.3). */
  static String block(String pw, Data.Space s, List<GamePiece> f) {
    if (!pw.equals(next())) return "It is " + (next().isEmpty() ? "no one" : next()) + "'s turn to return land units home (19.3).";
    final List<GamePiece> units = new ArrayList<>(), leaders = new ArrayList<>();
    String pr = null;
    for (GamePiece g : f) {
      if (!pieces(pw, s).contains(g)) return Engine.name(g) + " goes home on its own power's turn: " + Data.the(pw) + "'s units now, apart from it (19.3; Fable review U5).";
      if (Land.isUnit(g)) {
        if (pr != null && !pr.equals(printed(g))) return "Send a minor power's units apart from the major power's: they winter in different places (19.3).";
        pr = printed(g);
        units.add(g);
      } else leaders.add(g);
    }
    if (f.isEmpty()) return "Tick the units or leaders to send home.";
    if (pr == null) pr = printed(leaders.get(0));
    final List<Data.Space> homes = homes(pr);
    if (homes.contains(s) && held(side(pr), s)) return "Units in their own capital stay there (19.3).";
    if (frozen(pr)) return "Before the Schmalkaldic League the Protestant's units do not move: they stay in their electorate (21.6).";
    if (units.isEmpty()) {
      int rest = 0;
      for (GamePiece g : pieces(pw, s)) if (Land.isUnit(g)) rest += Land.strength(g);
      if (rest > 0) return "An army leader goes home with units, or alone once its space is left without them (19.3 step 3).";
    }
    if (targets(pw, s, f).isEmpty()) return "No capital or fortified space under " + Data.the(side(pr)) + "'s control can take them (19.3).";
    return "";
  }

  /** Where these pieces may go: a capital (or minor key) its power controls, and, when they may not stay, the nearest
   *  fortified spaces their power controls with room for them (4 land units; 19.3 steps 1 and 2, exceptions 1 to 4). */
  static Map<String, Integer> targets(String pw, Data.Space s, List<GamePiece> f) {
    // a stack of two powers' units (a major and its minor ally): only where every group may go (19.3)
    final Map<String, List<GamePiece>> groups = new LinkedHashMap<>();
    for (GamePiece g : f) if (Land.isUnit(g)) groups.computeIfAbsent(printed(g), k -> new ArrayList<>()).add(g);
    if (groups.size() > 1) {
      Map<String, Integer> all = null;
      for (List<GamePiece> grp : groups.values()) {
        final List<GamePiece> part = new ArrayList<>(grp);
        for (GamePiece g : f) if (!Land.isUnit(g)) part.add(g);
        final Map<String, Integer> t = targets1(pw, s, part);
        if (all == null) all = new LinkedHashMap<>(t);
        else { all.keySet().retainAll(t.keySet()); for (Map.Entry<String, Integer> e : all.entrySet()) e.setValue(Math.min(e.getValue(), t.get(e.getKey()))); }
      }
      return all;
    }
    return targets1(pw, s, f);
  }

  private static Map<String, Integer> targets1(String pw, Data.Space s, List<GamePiece> f) {
    final Map<String, Integer> out = new LinkedHashMap<>();
    if (f.isEmpty()) return out;
    String pr = null;
    int n = 0;
    for (GamePiece g : f) if (Land.isUnit(g)) { pr = printed(g); n += Land.strength(g); }
    if (pr == null) pr = printed(f.get(0));
    final String side = side(pr);
    final List<Data.Space> homes = homes(pr);
    if (homes.contains(s) && held(side, s)) return out;
    for (Data.Space h : homes) if (held(side, h)) out.put(h.name, 99);   // never an enemy-held capital; no limit
    final boolean stays = s.fortified() && held(side, s);
    if (!stays && n > 0) {
      final Map<String, Integer> dist = distances(s, side);
      final List<Data.Space> forts = new ArrayList<>();
      for (Data.Space t : Data.SPACES.values()) {
        if (t == s || !t.fortified() || homes.contains(t) || !held(side, t) || !dist.containsKey(t.name)) continue;
        // 19.3 step 2: the nearest fortified space, if it has room; only Protestant units go on to the next nearest when
        // it is full (exception 1). Others go home to the capital instead (Fable review R2)
        if (landUnits(t) < LIMIT || !"Protestant".equals(pr)) forts.add(t);
      }
      if ("Scotland".equals(pr)) forts.clear();                                 // Scottish units: Edinburgh or Stirling only
      forts.sort((a, b) -> Integer.compare(dist.get(a.name), dist.get(b.name)));
      if (!forts.isEmpty()) {
        final int near = dist.get(forts.get(0).name);
        for (Data.Space t : forts) if (dist.get(t.name) == near && landUnits(t) < LIMIT) out.put(t.name, LIMIT - landUnits(t));   // value: room left
      }
    }
    return out;
  }

  /** Nearer fortresses of the power that are full now but hold its own units, which may still leave for a capital and so
   *  make room (19.3: up to 4 per space; units in a friendly fortress may return to the capital). "" when none. */
  static String fullNote(String pw, Data.Space s, List<GamePiece> f) {
    String pr = null;
    for (GamePiece g : f) if (Land.isUnit(g)) pr = printed(g);
    if (pr == null || "Scotland".equals(pr)) return "";
    final String side = side(pr);
    final List<Data.Space> homes = homes(pr);
    if (s.fortified() && held(side, s)) return "";
    final Map<String, Integer> dist = distances(s, side);
    int near = Integer.MAX_VALUE;
    for (Data.Space t : Data.SPACES.values()) {
      if (t == s || !t.fortified() || homes.contains(t) || !held(side, t) || !dist.containsKey(t.name)) continue;
      if (landUnits(t) < LIMIT || !"Protestant".equals(pr)) near = Math.min(near, dist.get(t.name));   // R2
    }
    final List<String> full = new ArrayList<>();
    for (Data.Space t : Data.SPACES.values()) {
      if (t == s || !t.fortified() || homes.contains(t) || !held(side, t) || !dist.containsKey(t.name)) continue;
      if (landUnits(t) < LIMIT || dist.get(t.name) > near) continue;
      boolean own = false;
      for (GamePiece g : pieces(pw, t)) if (Land.isUnit(g)) own = true;
      if (own) full.add(t.name + " (" + landUnits(t) + ")");
    }
    if (full.isEmpty()) return "";
    return String.join(" and ", full) + (full.size() > 1 ? " are" : " is") + " full (19.3).";   // Fable review U9
  }

  /** act("winter", "done") or act("winter", from, to, ids): the owner sends pieces home (19.3). */
  static Command act(String... a) {
    final String pw = next();
    if (pw.isEmpty()) return Engine.refuse("Land units go home in the Winter Phase (19.3).");
    if (!Engine.mayAct(pw)) return Engine.refuse(Data.The(pw) + " returns its land units home now (19.3).");
    if (a.length > 0 && "naval".equals(a[0])) return navalAct(a);
    if (a.length > 0 && "done".equals(a[0])) {
      return Setup.say("Winter: " + Data.The(pw) + " has sent home the units it chose; the rest go home by the rules (19.3).")
        .append(finishPower(pw)).append(advance()).append(next().isEmpty() ? rest() : new NullCommand());
    }
    if (a.length < 3) return Engine.refuse("Winter: name the space, the destination and the pieces (19.3).");
    final Data.Space s = Data.SPACES.get(a[0]), to = Data.SPACES.get(a[1]);
    final List<GamePiece> f = Land.byIds(a[2]);
    if (s == null || to == null) return Engine.refuse("No such space.");
    final String why = block(pw, s, f);
    if (!why.isEmpty()) return Engine.refuse(why);
    final Map<String, Integer> tg = targets(pw, s, f);
    if (!tg.containsKey(to.name)) return Engine.refuse(to.name + " is not a capital or the nearest fortified space with room for them (19.3).");
    int want = 0;
    for (GamePiece g : f) if (Land.isUnit(g)) want += Land.strength(g);
    if (!homes(printed(f.get(0))).contains(to) && want > tg.get(to.name))
      return Engine.refuse(to.name + " has room for " + tg.get(to.name) + " more land unit" + (tg.get(to.name) == 1 ? "" : "s")
        + " (4 at most); send that many there and the rest " + ("Protestant".equals(printed(f.get(0))) ? "to the next nearest" : "to a capital") + " (19.3).");
    final List<GamePiece> units = new ArrayList<>(), leaders = new ArrayList<>();
    String pr = null;
    for (GamePiece g : f) if (Land.isUnit(g)) { units.add(g); pr = printed(g); } else leaders.add(g);
    if (pr == null) pr = printed(leaders.get(0));
    final String side = side(pr);
    Command c = new NullCommand();
    final List<String> tokens = tokens(units);
    tokens.sort((x, y) -> Integer.compare(rank(y), rank(x)));                  // mercenaries are lost first
    final boolean ok = safe(side, s, to);
    final int lost = ok ? 0 : (tokens.size() + 1) / 2;
    for (GamePiece g : units) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    c = c.append(place(new ArrayList<>(tokens.subList(lost, tokens.size())), to));
    for (GamePiece l : leaders) c = c.append(Land.place(l, to));
    final List<String> names = new ArrayList<>();
    for (GamePiece l : leaders) names.add(Engine.name(l));
    if (!tokens.isEmpty()) names.add(0, tokens.size() + " " + Diplo.adj(pr) + " unit" + (tokens.size() > 1 ? "s" : ""));
    c = c.append(Setup.say("Winter: " + Data.The(pw) + " sends " + String.join(", ", names) + " from " + s.name + " to " + to.name
      + (ok ? "" : "; no friendly path free of unrest, so " + lost + " " + (lost > 1 ? "are" : "is") + " lost to attrition") + " (19.3)."));
    boolean empty = true;
    for (GamePiece g : pieces(pw, s)) if (Land.isUnit(g)) empty = false;
    if (empty && !units.isEmpty()) {
      final List<String> l = left();
      if (!l.contains(s.name)) { l.add(s.name); c = c.append(Engine.set(LEFT, String.join(",", l))); }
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
    final Map<String, Integer> dist = distances(s, side(printed));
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
      if (with == null) for (Data.Space h : homes) if (held(pw, h)) { with = h; break; }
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
        if (t != null && t != s && (r.getValue() > 0 || !"Protestant".equals(printed)) && !homes.contains(t) && dist.containsKey(t.name)) forts.add(t);
      }
      forts.sort((a, b) -> Integer.compare(dist.get(a.name), dist.get(b.name)));
      // only the nearest fortified spaces count (equidistant ones alike), and only with room: a full nearest space
      // sends the units to the capital, not on to the next (19.3 step 2; exception 1 is the Protestant's alone)
      if (!forts.isEmpty()) {
        final int near = dist.get(forts.get(0).name);
        forts.removeIf(t -> dist.get(t.name) != near || room.getOrDefault(t.name, 0) <= 0);
      }
    }
    final List<Data.Space> caps = new ArrayList<>();
    for (Data.Space h : homes) if (held(pw, h)) caps.add(h);   // an enemy-held capital takes no units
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
        if (!held(pw, cap) || Religion.unrest(cap)) continue;
        c = c.append(Diplo.units(pw + " regular", 1, cap)).append(Setup.say("Winter: 1 " + Diplo.adj(pw) + " regular joins in " + cap.name + " (19.5)."));
      }
    }
    return c;
  }
}
