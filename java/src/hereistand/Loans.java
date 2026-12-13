// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loaned naval squadrons (9.2): announced with an alliance, for the turn; one direction between two powers a turn;
 * never to the Protestant; the giver's squadrons in one port, with a path of sea zones (no port space) to a port of the
 * receiver; each gets the receiver's Loaned marker and goes to the receiver's nearest port, counting sea zones. It is
 * then the receiver's naval unit. Winter (19.1): the Loaned markers come off. Global property Loans "pieceId>receiver,...".
 * Deal item loan:N:PORT:GIVER[:leader] (with "leader", the giver's naval leader in that port goes too, 9.2).
 */
final class Loans {
  private Loans() { }

  static Map<String, String> loans() {
    final Map<String, String> m = new HashMap<>();
    for (String e : Engine.prop("Loans").split(",")) if (e.contains(">")) m.put(e.split(">")[0], e.split(">")[1]);
    return m;
  }

  /** The power a loaned squadron serves this turn, or "". */
  static String receiver(GamePiece g) { return g == null ? "" : loans().getOrDefault(g.getId(), ""); }

  /** A Loaned marker that goes with this loaned squadron: one of its receiver's markers where the squadron is, or null.
   *  Several loaned squadrons in one place share the markers there, one each. */
  static GamePiece marker(GamePiece g) {
    final String taker = receiver(g);
    if (taker.isEmpty() || g.getMap() == null) return null;
    final String here = Naval.where(g);
    if (here.isEmpty()) return null;
    for (GamePiece m : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if ((taker + " Loaned").equals(Engine.name(m)) && here.equals(Naval.where(m))) return m;
    }
    return null;
  }

  /** The giver's own squadrons (not on loan, not corsairs) in a port. */
  static List<GamePiece> squadrons(String giver, String port) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : Naval.at(port)) {
      if ((giver + " squadron").equals(Engine.name(g)) && receiver(g).isEmpty()) out.add(g);
    }
    return out;
  }

  /** The giver's naval leader in the port, not on loan, or null (9.2: he may go with the loaned squadrons). */
  static GamePiece leader(String giver, String port) {
    for (GamePiece g : Naval.at(port)) {
      if (Naval.isNavalLeader(g) && giver.equals(Naval.owner(g))) return g;
    }
    return null;
  }

  /** The receiver's nearest controlled port by sea zones from the port (no port spaces on the way), or null. */
  static Data.Space nearest(String port, String taker) {
    final Data.Space from = Data.SPACES.get(port);
    if (from == null || from.seas.isEmpty()) return null;
    final Map<String, Integer> dist = new HashMap<>();
    final Deque<String> q = new ArrayDeque<>();
    for (String z : from.seas) { dist.put(z, 1); q.add(z); }
    while (!q.isEmpty()) {
      final String z = q.poll();
      for (String n : Data.SEA_ADJ.getOrDefault(z, java.util.Set.of())) if (!dist.containsKey(n)) { dist.put(n, dist.get(z) + 1); q.add(n); }
    }
    Data.Space best = null;
    int bd = Integer.MAX_VALUE;
    for (Data.Space s : Data.SPACES.values()) {
      if (s.seas.isEmpty() || s == from || !taker.equals(Engine.control(s))) continue;
      for (String z : s.seas) {
        final Integer d = dist.get(z);
        if (d != null && d < bd) { bd = d; best = s; }
      }
    }
    return best;
  }

  static String check(String a, String b, String[] f, boolean allyToo) {
    if (f.length < 4) return "Name the number of squadrons, the port and the giver.";
    final int n = Integer.parseInt(f[1]);
    final String port = f[2], giver = f[3], taker = giver.equals(a) ? b : a;
    if ("Protestant".equals(taker)) return "Naval units are never loaned to the Protestant (9.2).";
    if (!allyToo) return "Squadrons are loaned only with an alliance announced at the same time (9.2).";
    if (n < 1) return "Loan at least one squadron (9.2).";
    if (squadrons(giver, port).size() < n) return giver + " has not " + n + " squadron" + (n > 1 ? "s" : "") + " of its own in " + port + " (9.2).";
    if (Segments.list("Gifts").contains("loan:" + taker + ">" + giver)) return taker + " already loaned squadrons to " + giver + " this turn: one direction only (9.2).";
    if (nearest(port, taker) == null) return "No path of sea zones from " + port + " to a port of the " + taker + " (9.2).";
    if (f.length > 4 && "leader".equals(f[4]) && leader(giver, port) == null) return giver + " has no naval leader in " + port + " to loan with the squadrons (9.2).";
    return "";
  }

  /** Both directions in one deal are refused (9.2). */
  static String bothWays(List<String> items) {
    final java.util.Set<String> givers = new java.util.HashSet<>();
    for (String it : items) if (it.startsWith("loan:")) givers.add(it.split(":")[3]);
    return givers.size() > 1 ? "Squadrons may be loaned in one direction only between two powers in a turn (9.2)." : "";
  }

  static Command apply(String a, String b, String[] f) {
    final int n = Integer.parseInt(f[1]);
    final String port = f[2], giver = f[3], taker = giver.equals(a) ? b : a;
    final Data.Space to = nearest(port, taker);
    final List<String> l = new ArrayList<>(Arrays.asList(Engine.prop("Loans").split(",")));
    l.remove("");
    Command c = Segments.add("Gifts", "loan:" + giver + ">" + taker);
    final List<GamePiece> sq = squadrons(giver, port).subList(0, n);
    for (GamePiece g : new ArrayList<>(sq)) {
      l.add(g.getId() + ">" + taker);
      c = c.append(Naval.put(g, to.name));
      final GamePiece m = Religion.clone(taker + " Loaned");
      if (m != null) c = c.append(Naval.put(m, to.name));
    }
    String with = "";
    final GamePiece ld = f.length > 4 && "leader".equals(f[4]) ? leader(giver, port) : null;
    if (ld != null) {
      l.add(ld.getId() + ">" + taker);
      c = c.append(Naval.put(ld, to.name));
      with = " with " + Engine.name(ld);
    }
    c = c.append(Engine.set("Loans", String.join(",", l)));
    return c.append(Setup.say(giver + " loans " + n + " squadron" + (n > 1 ? "s" : "") + with + " from " + port + " to " + Data.the(taker) + ", now in " + to.name
                              + " (9.2): they move, fight, retreat and intercept as " + Data.the(taker) + "'s until the Winter Phase."));
  }

  /** Winter (19.1): the Loaned markers come off; the squadrons go home with their owner's other naval units. */
  static Command winter() {
    if (Engine.prop("Loans").isEmpty()) return new NullCommand();
    Command c = Engine.set("Loans", "");
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if (Engine.name(g).endsWith(" Loaned")) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    }
    return c.append(Setup.say("Loaned squadrons return to their owners (19.1)."));
  }
}
