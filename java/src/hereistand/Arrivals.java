// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What the Card Draw Phase adds before the cards (8.2): reformers (Zwingli Turn 2 in Zürich, Calvin Turn 4 in Geneva,
 * Cranmer in London the turn after Henry VIII marries Anne Boleyn, each turning his space Protestant), the debaters
 * whose turn of entry (printed on the counter's back) has come (the English Cranmer, Coverdale and Latimer wait for the
 * reformer Cranmer), Maurice of Saxony on Turn 6 in an electorate under Protestant political control (the Protestant's
 * choice), and the naval units and naval leaders on the Turn Track: units back to the force pool, leaders to a friendly
 * port (else they wait another turn). Arrived keeps who has entered, so a debater burnt or disgraced never comes back.
 */
final class Arrivals {
  private Arrivals() { }

  private static List<String> arrived() {
    final List<String> out = new ArrayList<>();
    for (String s : Engine.prop("Arrived").split(",")) if (!s.isBlank()) out.add(s);
    return out;
  }

  private static Command mark(String who) {
    final List<String> a = arrived();
    a.add(who);
    return Engine.set("Arrived", String.join(",", a));
  }

  private static boolean onEurope(String name) {
    for (GamePiece p : Engine.pieces(Engine.map(Religion.EUROPE))) if (name.equals(Engine.name(p))) return true;
    return false;
  }

  /** Everything 8.2 adds at the start of the Card Draw Phase of turn t. */
  static Command cardDraw(int t) {
    Command c = new NullCommand();
    // reformers (8.2 table)
    if (t == 2) c = c.append(reformer("Zwingli", "Zürich"));
    if (t == 4) c = c.append(reformer("Calvin", "Geneva"));
    if (Engine.twoPlayer() ? t >= 5 : "true".equals(Engine.prop("AnneBoleyn")) && Engine.intProp("BoleynTurn", 99) < t) {
      c = c.append(reformer("Cranmer", "London"));   // Two-Player 21.3: married on Turn 4, so Cranmer enters on Turn 5
    }
    // debaters (8.2): those whose turn has come; the English three wait for the reformer Cranmer
    final boolean cranmer = onEurope("Cranmer (reformer)");
    for (Data.Debater d : Data.DEBATERS.values()) {
      final boolean due = d.afterCranmer ? cranmer && d.turn <= t && !arrived().contains("debater " + d.name) : d.turn == t;
      if ("Zwingli".equals(d.name) && "true".equals(Engine.prop("ZwingliGone"))) continue;
      if (!due || Events.debater(d.name) != null || arrived().contains("debater " + d.name)) continue;
      final GamePiece p = Religion.clone(d.name + " (debater)");
      if (p == null) continue;
      c = c.append(Debate.moveTo(p, Debate.box(d.zone) + " Uncommitted")).append(mark("debater " + d.name))
           .append(Setup.say(d.name + " enters play: " + (d.papal() ? "a Papal" : ("English".equals(d.zone) ? "an " : "a ") + d.zone) + " debater, value " + d.value + " (8.2)."));
    }
    if (t >= 4 && !cranmer) {
      for (String n : List.of("Cranmer", "Coverdale", "Latimer")) {
        if (Data.DEBATERS.get(n) != null && !arrived().contains("debater " + n) && Events.debater(n) == null && t == 4) {
          c = c.append(Setup.say(n + " waits: the English debaters enter with the reformer Cranmer (8.2)."));
        }
      }
    }
    c = c.append(navalBack(t));
    // Maurice of Saxony, Turn 6 (8.2): the Protestant chooses the electorate
    if (t == 6 && !Engine.twoPlayer() && Military.mauriceSide().isEmpty() && !arrived().contains("Maurice")) {
      final List<Data.Space> el = electorates();
      if (el.isEmpty()) c = c.append(Setup.say("Maurice of Saxony can't enter: no electorate is under Protestant political control (8.2)."));
      else if (el.size() == 1) c = c.append(mark("Maurice")).append(Diplo.leader("Maurice of Saxony (Protestant)", el.get(0)))
                                    .append(Setup.say("Maurice of Saxony enters in " + el.get(0).name + ", the only electorate under Protestant control (8.2)."));
      else c = c.append(Events.set("maurice82", "Protestant", "1", ""))
                 .append(Setup.say("Maurice of Saxony enters: the Protestant chooses an electorate it controls (8.2)."));
    }
    return c;
  }

  private static List<Data.Space> electorates() {
    final List<Data.Space> out = new ArrayList<>();
    for (String e : Data.ELECTORATES) {
      final Data.Space s = Data.SPACES.get(e);
      if (s != null && "Protestant".equals(Engine.control(s))) out.add(s);
    }
    return out;
  }

  private static Command reformer(String name, String home) {
    if (arrived().contains("reformer " + name) || onEurope(name + " (reformer)") || Events.isOffMap(name)) return new NullCommand();
    if ("Zwingli".equals(name) && "true".equals(Engine.prop("ZwingliGone"))) return new NullCommand();
    final Data.Space s = Data.SPACES.get(home);
    final GamePiece r = Religion.clone(name + " (reformer)");
    if (s == null || r == null) return new NullCommand();
    Command c = mark("reformer " + name).append(Engine.map(Religion.EUROPE).placeOrMerge(r, new Point(s.x, s.y)))
                .append(Setup.say(name + " enters play: the reformer goes to " + s.name + " (8.2)."));
    if (!Religion.protestant(s)) c = c.append(Religion.flip(s, true));
    return c;
  }

  /** Naval units on this turn's box of the Turn Track go back to the force pool; naval leaders go to a friendly port,
   *  else wait for the next turn (8.2, 16.2 step 10). */
  private static Command navalBack(int t) {
    Command c = new NullCommand();
    final int[] next = Setup.region(Religion.EUROPE, "Turn " + Math.min(9, t + 1));
    for (GamePiece g : new ArrayList<>(Engine.pieces(Engine.map(Religion.EUROPE)))) {
      if (!("Turn " + t).equals(String.valueOf(g.getProperty("LocationName")))) continue;
      final String n = Engine.name(g);
      if (Naval.isNavalLeader(g)) {
        final String pw = Naval.owner(g);
        final Data.Space s = friendlyPort(pw);
        if (s != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(g, new Point(s.x, s.y))).append(Setup.say(n + " returns, in " + s.name + " (8.2)."));
        else if (next != null && t < 9) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(g, new Point(next[0], next[1])))
                                          .append(Setup.say(n + " has no friendly port to return to: he waits another turn (8.2)."));
      }
      else if (n.endsWith(" squadron") || n.endsWith(" corsair")) {
        final Command r = new RemovePiece(g);
        r.execute();
        c = c.append(r).append(Setup.say(n + " returns to the force pool and may be built again (8.2)."));
      }
    }
    return c;
  }

  /** A port the power controls: its capital if that is a port, else the first by name (8.2: "a friendly port"). */
  private static Data.Space friendlyPort(String pw) {
    for (Data.Space c : Spring.capitals(pw)) if (!c.seas.isEmpty() && pw.equals(Engine.control(c))) return c;
    Data.Space best = null;
    for (Data.Space s : Data.SPACES.values()) {
      if (s.seas.isEmpty() || !pw.equals(Engine.control(s))) continue;
      if (best == null || s.name.compareTo(best.name) < 0) best = s;
    }
    return best;
  }

  // ------------------------------------------------------------------ the Protestant's choice for Maurice (8.2)

  static boolean isStep(String[] st) { return "maurice82".equals(st[0]); }

  static String title(String[] st) { return isStep(st) ? "Protestant: where does Maurice of Saxony enter?" : null; }

  static boolean choices(String[] st, List<String[]> out) {
    if (!isStep(st)) return false;
    for (Data.Space s : electorates()) out.add(new String[] {"In " + s.name, "estep", "space", s.name});
    return true;
  }

  static Command act(String[] st, String[] a) {
    if (!isStep(st)) return null;
    final Data.Space s = a.length > 1 ? Data.SPACES.get(a[1]) : null;
    if (a.length < 2 || !"space".equals(a[0]) || s == null || !electorates().contains(s)) {
      return Engine.refuse("Choose an electorate under Protestant political control (8.2).");
    }
    return Events.done().append(mark("Maurice")).append(Diplo.leader("Maurice of Saxony (Protestant)", s))
                 .append(Setup.say("Maurice of Saxony enters in " + s.name + " (8.2)."));
  }

  @SuppressWarnings("unused")
  private static List<String> all() { return Arrays.asList(Engine.prop("Arrived").split(",")); }
}
