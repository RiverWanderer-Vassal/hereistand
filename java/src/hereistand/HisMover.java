// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.build.module.map.PieceMover;
import VASSAL.command.Command;
import VASSAL.counters.DragBuffer;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Stack;

import java.awt.Point;
import java.util.ArrayList;
import java.util.List;

/**
 * Vassal's piece mover on the Europe map, with the rules checks: while the rules are enforced in the Action Phase, a
 * drag of land units or leaders from one space to another is the Move formation action (13.1), made through
 * Engine.act("move", from, to, ids) exactly as the Guide's menu makes it, so it is checked, paid and logged the same
 * way; a refused drag is put back and says why. A drag of naval units declares their move in a Naval Move (16.1). Drags from the
 * palette, within a space, outside the Action Phase or in free play stay free.
 */
public class HisMover extends PieceMover {

  /** How far from a space centre a drop still lands on it: the nearest centre wins, so this can be generous. */
  static final int DROP = 100;

  /** The space at a point of the Europe map: the nearest space centre within the radius, or null. */
  static Data.Space spaceAt(Point pt, int radius) {
    Data.Space best = null;
    long bd = Long.MAX_VALUE;
    for (Data.Space s : Data.SPACES.values()) {
      final long dx = pt.x - s.x, dy = pt.y - s.y, d = dx * dx + dy * dy;
      if (d <= (long) radius * radius && d < bd) { bd = d; best = s; }
    }
    return best;
  }

  static List<GamePiece> flat(List<GamePiece> dragged) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : dragged) {
      if (g instanceof Stack) out.addAll(((Stack) g).asList()); else out.add(g);
    }
    return out;
  }

  /**
   * What a drag of these pieces to this point means: null when it stays a free drag; {"refuse", why} when it is put
   * back; otherwise {action, from, to, ids} for act: "move" (13.1), "deploy" (10) or "winter" (19.3).
   */
  static String[] route(List<GamePiece> pieces, Point drop) {
    final boolean spring = "Spring Deployment".equals(Engine.prop("Phase"));
    // a counter from the force pool is a new unit: in enforced play only the build action makes one (17)
    if (!pieces.isEmpty() && Pool.inPool(pieces.get(0)) && Engine.enforced()) {
      if (pieces.size() > 1) return new String[] {"refuse", "Build one unit at a time (17)."};
      final GamePiece g = pieces.get(0);
      final String build = Pool.buildFor(g);
      final Data.Space to = spaceAt(drop, DROP);
      if (build == null || to == null) return new String[] {"refuse", "Drop the counter on the space to build in (17)."};
      if (!"Action".equals(Engine.prop("Phase"))) return new String[] {"refuse", "New units are built with CP in the Action Phase, or by an event's own step (17)."};
      if (Land.isUnit(g) && Land.strength(g) != 1) return new String[] {"refuse", "A build adds one unit: drag a counter showing 1 (17.1)."};
      return new String[] {"spend", build, to.name};
    }
    if (!Engine.enforced()) return null;
    // control markers change only by the rules (Mark, 2026-12-09): the rules place and flip them. Mark, 2026-12-10:
    // players shouldn't have to drag them; a marker dropped on a space you may take control of now (12.2, 1 CP) is
    // that step, else a click on the space offers the steps that change it
    for (GamePiece g : pieces) {
      if (!"control".equals(String.valueOf(g.getProperty("Kind")))) continue;
      final Data.Space to = spaceAt(drop, DROP);
      if (to != null && HisMenu.controlStep(to) != null) return new String[] {"spend", "Control unfortified space", to.name};
      if (g.getMap() != null && Religion.EUROPE.equals(g.getMap().getMapName())) {
        final Data.Space at = spaceAt(g.getPosition(), 45);
        if (at != null && at == to) return null;                                   // straightened within its space
        return new String[] {"refuse", "Control markers are placed and flipped by the rules: no need to drag them. Click a space for the steps that change its control."};
      }
    }
    final boolean winter = "Winter".equals(Engine.prop("Phase"));
    final boolean moving = "Action".equals(Engine.prop("Phase")) || spring || winter;
    final List<GamePiece> army = new ArrayList<>();
    boolean naval = false;
    Data.Space from = null;
    for (GamePiece g : pieces) {
      final boolean land = Land.isUnit(g) || Land.isLeader(g), sea = Naval.isNaval(g) || Naval.isNavalLeader(g);
      if (!land && !sea) continue;
      if (g.getMap() == null || !Religion.EUROPE.equals(g.getMap().getMapName())) return null;   // from the palette or another map: a build or a set-up
      final Data.Space at = spaceAt(g.getPosition(), 45);
      if (at == null && sea && "Action".equals(Engine.prop("Phase")) && !Naval.where(g).isEmpty()) {
        final String[] n = navalDrag(pieces, drop);                   // ships in a sea zone (16.1)
        return n != null ? n : new String[] {"refuse", "Naval units move with a Naval Move action (16.1): drop them in a sea zone or port next to where they are."};
      }
      if (at == null) return null;                                    // off the spaces (a display): free
      if (from == null) from = at;
      else if (from != at) return new String[] {"refuse", "Drag one formation at a time, from one space (13.1)."};
      if (sea) naval = true; else army.add(g);
    }
    if (from == null) return null;
    if (naval && "Action".equals(Engine.prop("Phase"))) {
      final String[] n = navalDrag(pieces, drop);
      if (n != null) return n;
    }
    final Data.Space to = spaceAt(drop, DROP);
    if (to == from) return null;                                       // within the space
    // no drag to an illegal place (Mark, 2026-12-09)
    if (to == null) return new String[] {"refuse", "Drop units on a space."};
    if (!moving) return new String[] {"refuse", "Units move in the Action Phase (13); this step is in the turn menu."};
    if (naval && winter) {   // Winter: a port as near as the one they went to (19.3; Mark, 2026-12-11)
      final List<GamePiece> ships = new ArrayList<>();
      for (GamePiece g : pieces) if (Naval.isNaval(g) || Naval.isNavalLeader(g)) ships.add(g);
      return new String[] {"winter", "naval", Land.ids(ships), to.name};
    }
    if (naval) return new String[] {"refuse", "Naval units move with Naval move in the Guide's Turn menu (16.1)."};
    final String acting = winter ? Winter.next() : spring ? Spring.next() : Actions.active();
    if (!acting.isEmpty() && Bot.plays(acting) && !Engine.mine(acting)) return new String[] {"refuse", "A bot plays " + Data.the(acting) + ": its units are its own to move."};
    if (winter) return new String[] {"winter", from.name, to.name, Land.ids(army)};      // going home (19.3)
    if (spring) return new String[] {"deploy", from.name, to.name, Land.ids(army)};      // spring deployment (10)
    return new String[] {"move", from.name, to.name, Land.ids(army)};
  }

  /** A drag of naval units in the Action Phase (Mark, 2026-12-11: a corsair built this impulse in Algiers could not be
   *  dragged to the Barbary Coast): it declares their move in the Naval Move under way, starting one (1 CP) when the
   *  impulse has none yet (16.1). Land units dragged along stay where they are. Null when the drop is not next to them. */
  static String[] navalDrag(List<GamePiece> pieces, Point drop) {
    String from = "", power = "";
    int n = 0;
    for (GamePiece g : pieces) {
      if (!Naval.isNaval(g)) continue;
      final String w = Naval.where(g), pw = Naval.owner(g);
      if (w.isEmpty()) return null;
      if (!from.isEmpty() && !from.equals(w)) return new String[] {"refuse", "Drag naval units from one place at a time (16.1)."};
      if (!power.isEmpty() && !power.equals(pw)) return new String[] {"refuse", "Drag one power's naval units at a time (16.1)."};
      from = w;
      power = pw;
      n++;
    }
    if (n == 0) return null;
    final String to = Naval.nearest(drop, Naval.adjacent(from));
    if (to.isEmpty()) return null;
    final String[] p = Naval.pending();
    if (p != null && "declare".equals(p[0])) return new String[] {"naval", "add", from, to, String.valueOf(n), power};
    if (p != null) return new String[] {"refuse", "Finish the naval move under way first (16.1)."};
    return new String[] {"navalstart", from, to, String.valueOf(n), power};
  }

  /** Why these pieces may not be dropped into the force pool, or "" (5; Mark, 2026-12-11: a control marker and units
   *  from Candia went into the pool and could not be got back). Counters already in the pool may be rearranged. */
  static String poolBlock(List<GamePiece> pieces) {
    for (GamePiece g : pieces) {
      if (Pool.inPool(g)) continue;
      if (Engine.enforced()) return "Units go back to the force pool only by the rules (losses, eliminations): no drags into it (5).";
      if (!(Land.isUnit(g) || Naval.isNaval(g))) return Engine.name(g) + " is not a land or naval unit: only those go in the force pool (5).";
      boolean cell = false;
      for (Pool.Cell c : Pool.cells()) if (c.shows(Engine.name(g))) cell = true;
      if (!cell) return Engine.name(g) + " has no row in the force pool (5).";
    }
    return "";
  }

  private Command poolDrop(Map map, Point p) {
    final String why = poolBlock(flat(DragBuffer.getBuffer().asList()));
    if (!why.isEmpty()) {
      GameModule.getGameModule().warn("Not allowed: " + why);
      return null;
    }
    final Command c = super.movePieces(map, p);
    if (c == null || c.isNull()) return c;
    final Command all = c.append(Pool.sync());
    Steps.recordDrag(all);   // undoable like any other drag
    return all;
  }

  @Override
  public Command movePieces(Map map, Point p) {
    if (Pool.isPool(map)) return poolDrop(map, p);
    if (map == null || !Religion.EUROPE.equals(map.getMapName())) return super.movePieces(map, p);
    final String[] r = route(flat(DragBuffer.getBuffer().asList()), p);
    if (r == null) {
      final Command free = super.movePieces(map, p);
      if (free != null && !free.isNull()) Steps.recordDrag(free);                 // sent by the drop
      return free == null ? null : free.append(Pool.sync());                     // the pool row closes up (5)
    }
    final String why;
    if ("refuse".equals(r[0])) why = r[1];
    else if ("navalstart".equals(r[0])) {   // a Naval Move action, then this move declared in it (16.1)
      Command c = Engine.act("spend", "Naval move");
      if (Engine.refused.isEmpty() && Naval.pending() != null) {
        final Command d = Engine.act("naval", "add", r[1], r[2], r[3], r[4]);
        if (!Engine.refused.isEmpty()) GameModule.getGameModule().warn("Not declared: " + Engine.refused);
        else c = c.append(d);
      }
      if (Engine.refused.isEmpty() || Naval.pending() != null) {
        Steps.record(c, false);
        javax.swing.SwingUtilities.invokeLater(() -> { Guide.deselect(); Guide.refresh(); });
        return c;
      }
      why = Engine.refused;
    }
    else {
      final Command c = Engine.act(r[0], java.util.Arrays.copyOfRange(r, 1, r.length));
      if (Engine.refused.isEmpty()) {
        Steps.record(c, false);
        javax.swing.SwingUtilities.invokeLater(() -> { Guide.deselect(); Guide.refresh(); });
        return c;                                                        // sent and logged by the drop
      }
      why = Engine.refused;
    }
    GameModule.getGameModule().warn("Not allowed: " + why);
    return null;                                                         // nothing moves: the pieces stay where they were
  }
}
