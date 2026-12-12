// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.Map;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayList;
import java.util.List;

/**
 * The Force Pool window: every land and naval counter not in play, one fanned row per power and counter kind, so the
 * counters left can be counted (5: "The pieces provided are an absolute limit"; 5.2: a land counter is a regular on
 * one side and a mercenary or cavalry on the other). Layout from data/pool.txt (src/pool.py). After every step, and
 * after a set-up or a free drag, sync() makes each row hold exactly the counters not in play (Counters' limits less
 * those on the other maps). A pool counter can be flipped to its other side; in enforced play a counter dragged from
 * the pool onto a space is the build action for it (17).
 */
final class Pool {
  private Pool() { }

  static final String MAP = "Force Pool";
  static final int STEP = 26;

  /** One row of the pool: {power, kind, x, y, count, face, other face}. */
  static final class Cell {
    final String power, kind, face, other;
    final int x, y, count;
    Cell(String[] f) {
      power = f[1]; kind = f[2]; x = Integer.parseInt(f[3]); y = Integer.parseInt(f[4]); count = Integer.parseInt(f[5]);
      face = f[6]; other = f.length > 7 ? f[7] : "";
    }
    int width() { return "naval".equals(kind) ? 190 : 100; }
    boolean holds(Point p) {
      return p.y > y - 60 && p.y < y + 60 && p.x > x - width() / 2 - 10 && p.x < x + width() / 2 + (count - 1) * STEP + 10;
    }
    boolean shows(String name) { return name.equals(face) || name.equals(other); }
  }

  private static List<Cell> cells;

  static List<Cell> cells() {
    if (cells == null) {
      final List<Cell> out = new ArrayList<>();
      for (String l : Setup.read("data/pool.txt")) if (l.startsWith("C|")) out.add(new Cell(l.split("\\|", -1)));
      cells = out;
    }
    return cells;
  }

  static Map map() { return Map.getMapById(MAP) != null ? Map.getMapById(MAP) : Setup.findMap(MAP); }

  static boolean isPool(Map m) { return m != null && MAP.equals(m.getMapName()); }

  static boolean inPool(GamePiece p) { return isPool(p.getMap()); }

  static Cell cellOf(GamePiece p) {
    if (!inPool(p)) return null;
    for (Cell c : cells()) if (c.holds(p.getPosition()) && c.shows(Engine.name(p))) return c;
    for (Cell c : cells()) if (c.shows(Engine.name(p))) return c;
    return null;
  }

  /** How many of the cell's counters are not in play. */
  static int free(Cell c) {
    final String pw = c.power;
    if ("naval".equals(c.kind)) return Math.max(0, Counters.NAVAL.getOrDefault(pw, 0) - Counters.navalInUse(pw));
    if (c.kind.startsWith("d")) {
      final int d = Integer.parseInt(c.kind.substring(1));
      final int i = d == 1 ? 0 : d == 2 ? 1 : d == 4 ? 2 : 3;
      return Math.max(0, Counters.LAND.get(pw)[i] - Counters.inUse(pw, new ArrayList<>())[i]);
    }
    final int[][] kinds = Counters.MINOR.get(pw);
    final int[] left = Counters.minorFree(pw);
    for (int i = 0; i < kinds.length; i++) {
      if (("k" + kinds[i][0] + kinds[i][1]).equals(c.kind)) return left[i];
    }
    return 0;
  }

  /** Makes every row hold the counters not in play, keeping the side each pool counter shows. */
  static Command sync() {
    final Map m = map();
    if (m == null) return new NullCommand();
    final List<List<GamePiece>> now = new ArrayList<>();
    for (int i = 0; i < cells().size(); i++) now.add(new ArrayList<>());
    final List<GamePiece> strays = new ArrayList<>();
    for (GamePiece p : Engine.pieces(m)) {
      final Cell c = cellOf(p);
      if (c == null) strays.add(p); else now.get(cells().indexOf(c)).add(p);
    }
    Command cmd = new NullCommand();
    for (GamePiece p : strays) {             // not a pool counter (a marker dropped here): back where it belongs is the player's call; leave it
      if (Land.isUnit(p) || Naval.isNaval(p)) { final Command r = new RemovePiece(p); r.execute(); cmd = cmd.append(r); }
    }
    for (int i = 0; i < cells().size(); i++) {
      final Cell c = cells().get(i);
      final List<GamePiece> have = now.get(i);
      have.sort((a, b) -> Integer.compare(a.getPosition().x, b.getPosition().x));
      final int want = free(c);
      boolean placed = have.size() == want;
      for (int k = 0; placed && k < have.size(); k++) {
        final Point at = have.get(k).getPosition();
        if (at.x != c.x + k * STEP || at.y != c.y) placed = false;
      }
      if (placed) continue;
      final List<String> names = new ArrayList<>();
      for (GamePiece p : have) names.add(Engine.name(p));
      while (names.size() < want) names.add(c.face);
      while (names.size() > want) names.remove(names.size() - 1);
      for (GamePiece p : have) { final Command r = new RemovePiece(p); r.execute(); cmd = cmd.append(r); }
      for (int k = 0; k < names.size(); k++) {
        final GamePiece g = Religion.clone(names.get(k));
        if (g != null) cmd = cmd.append(m.placeAt(g, new Point(c.x + k * STEP, c.y)));
      }
    }
    return cmd;
  }

  /** Turns a pool counter over: a regular to a mercenary or cavalry and back, a minor's 1 to its 2 (5.2). */
  static Command flip(GamePiece p) {
    final Cell c = cellOf(p);
    if (c == null || c.other.isEmpty()) return new NullCommand();
    final String to = Engine.name(p).equals(c.face) ? c.other : c.face;
    final GamePiece g = Religion.clone(to);
    if (g == null) return new NullCommand();
    final Point at = p.getPosition();
    final Map m = p.getMap();
    final Command r = new RemovePiece(p);
    r.execute();
    return r.append(m.placeAt(g, at)).append(Setup.say("Force pool: a " + Engine.name(p) + " counter turned over to "
      + to + " (5.2)."));
  }

  /** The other side's name of a pool counter, or "". */
  static String otherSide(GamePiece p) {
    final Cell c = cellOf(p);
    if (c == null || c.other.isEmpty()) return "";
    return Engine.name(p).equals(c.face) ? c.other : c.face;
  }

  /** The build action a counter dragged from the pool stands for (17), or null. */
  static String buildFor(GamePiece p) {
    final String n = Engine.name(p);
    if (n.endsWith(" corsair")) return "Build corsair";
    if (n.endsWith(" squadron")) return "Build naval squadron";
    if (n.contains(" mercenary (")) return "Buy mercenary";
    if (n.contains(" cavalry (")) return "Raise cavalry (Sipahi)";
    if (n.contains(" regular (")) return "Raise regular troop";
    return null;
  }
}
