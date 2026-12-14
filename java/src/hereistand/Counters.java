// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The counter mix (5: "The pieces provided are an absolute limit"; 5.2; 17). Land unit counters are printed with a
 * regular on one side and a mercenary (Ottoman: cavalry) on the other (5.2), so the three kinds share one stock per
 * denomination. Squadrons are one counter each (Ottoman corsairs are on the back of its squadrons). The counts are the
 * 500th Anniversary second printing's, from Mark's component inventory ("Components Inventory for Here I Stand",
 * 2026-12-09). A stack may be made up again from bigger or smaller counters of the same kind in the same space at any
 * time (5.2; 17's example), which is how a build finds a counter when the small ones have run out.
 */
final class Counters {
  private Counters() { }

  /** Land unit counters per denomination {1, 2, 4, 6}, regulars and mercenaries or cavalry together. */
  static final Map<String, int[]> LAND = new LinkedHashMap<>();
  /** Naval counters: squadrons (and the Ottoman corsairs on their backs). */
  static final Map<String, Integer> NAVAL = new LinkedHashMap<>();
  static final int[] DENOMS = {6, 4, 2, 1};
  /** Minor and independent land counters: {front, back, how many}. */
  static final Map<String, int[][]> MINOR = new LinkedHashMap<>();


  static {
    LAND.put("Ottoman", new int[] {11, 7, 4, 1});
    LAND.put("Hapsburg", new int[] {12, 7, 4, 1});   // the inventory notes "6?" twos for the 2nd printing; 7 counted
    LAND.put("England", new int[] {9, 5, 2, 1});
    LAND.put("France", new int[] {10, 5, 3, 1});
    LAND.put("Papacy", new int[] {7, 4, 2, 0});
    LAND.put("Protestant", new int[] {8, 5, 2, 0});
    NAVAL.put("Ottoman", 9);
    NAVAL.put("Hapsburg", 6);
    NAVAL.put("England", 5);
    NAVAL.put("France", 5);
    NAVAL.put("Papacy", 2);
    NAVAL.put("Genoa", 1);
    NAVAL.put("Scotland", 1);
    NAVAL.put("Venice", 4);
    // minor powers and independents: each counter shows one strength on the front and another on the back
    // (inventory "Land Unit (1/2)", "(2/4)"; independents also have plain 1s). 500th Anniversary second printing:
    // 5 more independent 1/2 counters ("+5 in 500th, 2nd printing"), so 10.
    MINOR.put("Hungary", new int[][] {{1, 2, 3}, {2, 4, 1}});
    MINOR.put("Genoa", new int[][] {{1, 2, 2}});
    MINOR.put("Scotland", new int[][] {{1, 2, 3}});
    MINOR.put("Venice", new int[][] {{1, 2, 4}});
    MINOR.put("Independent", new int[][] {{1, 1, 4}, {1, 2, 10}});
  }

  /** Whether these unit strengths can all be shown at once by the power's minor counters (each counter one face). */
  static boolean fits(String pw, List<Integer> strengths) {
    final int[][] kinds = MINOR.get(pw);
    final int[] left = new int[kinds.length];
    for (int i = 0; i < kinds.length; i++) left[i] = kinds[i][2];
    final List<Integer> flexible = new ArrayList<>();
    for (int st : strengths) {             // a strength only one kind of counter shows takes that kind first
      int only = -1, n = 0;
      for (int i = 0; i < kinds.length; i++) if (kinds[i][0] == st || kinds[i][1] == st) { only = i; n++; }
      if (n == 0) return false;
      if (n == 1) { if (--left[only] < 0) return false; } else flexible.add(st);
    }
    int spare = 0;
    for (int l : left) spare += l;
    return flexible.size() <= spare;        // with two kinds, a strength both show fits any spare counter
  }

  /** The minor's counters not in play, per kind of Counters.MINOR (strengths both kinds show fill the first kind). */
  static int[] minorFree(String pw) {
    final int[][] kinds = MINOR.get(pw);
    final int[] left = new int[kinds.length];
    for (int i = 0; i < kinds.length; i++) left[i] = kinds[i][2];
    final List<Integer> flexible = new ArrayList<>();
    for (int st : minorInUse(pw, new ArrayList<>())) {
      int only = -1, n = 0;
      for (int i = 0; i < kinds.length; i++) if (kinds[i][0] == st || kinds[i][1] == st) { only = i; n++; }
      if (n == 1) left[only]--; else if (n > 1) flexible.add(st);
    }
    for (int f : flexible) {
      for (int i = 0; i < kinds.length; i++) if (left[i] > 0 && (kinds[i][0] == f || kinds[i][1] == f)) { left[i]--; break; }
    }
    for (int i = 0; i < left.length; i++) left[i] = Math.max(0, left[i]);
    return left;
  }

  private static List<Integer> minorInUse(String pw, List<GamePiece> except) {
    final List<Integer> out = new ArrayList<>();
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      if (Pool.isPool(m)) continue;                       // the force pool holds the counters not in play
      for (GamePiece g : Engine.pieces(m)) {
        if (!Land.isUnit(g) || except.contains(g) || !Engine.name(g).startsWith(pw + " ")) continue;
        out.add(Land.strength(g));
      }
    }
    return out;
  }

  /** A way to show `total` with the minor's free counters, biggest pieces first, or null. */
  static List<Integer> minorChange(String pw, int total, List<Integer> others, String type) {
    final List<Integer> faces = Land.DENOMS.getOrDefault(type, List.of(1));
    return minorChange(pw, total, others, faces, 0, new ArrayList<>());
  }

  /** Every way the minor's counter mix makes up total (biggest faces first). */
  static List<List<Integer>> minorChanges(String pw, int total, List<Integer> others, String type) {
    final List<List<Integer>> out = new ArrayList<>();
    minorAll(pw, total, others, Land.DENOMS.getOrDefault(type, List.of(1)), 0, new ArrayList<>(), out);
    return out;
  }

  private static void minorAll(String pw, int left, List<Integer> others, List<Integer> faces, int from, List<Integer> sofar, List<List<Integer>> out) {
    if (out.size() > 200) return;
    if (left == 0) {
      final List<Integer> all = new ArrayList<>(others);
      all.addAll(sofar);
      if (fits(pw, all)) out.add(new ArrayList<>(sofar));
      return;
    }
    for (int i = from; i < faces.size(); i++) {
      if (faces.get(i) > left) continue;
      sofar.add(faces.get(i));
      minorAll(pw, left - faces.get(i), others, faces, i, sofar, out);
      sofar.remove(sofar.size() - 1);
    }
  }

  private static List<Integer> minorChange(String pw, int left, List<Integer> others, List<Integer> faces, int from,
      List<Integer> sofar) {
    if (left == 0) {
      final List<Integer> all = new ArrayList<>(others);
      all.addAll(sofar);
      return fits(pw, all) ? new ArrayList<>(sofar) : null;
    }
    for (int i = from; i < faces.size(); i++) {
      if (faces.get(i) > left) continue;
      sofar.add(faces.get(i));
      final List<Integer> r = minorChange(pw, left - faces.get(i), others, faces, i, sofar);
      sofar.remove(sofar.size() - 1);
      if (r != null) return r;
    }
    return null;
  }

  private static int sum(int[] a) { int n = 0; for (int x : a) n += x; return n; }

  /** Every stack of land units on the map made up again with the fewest counters the counter mix allows (5.2:
   *  "replacing several pieces ... with a stronger piece"; Mark, 2026-12-10: exchange with the pool for the minimum
   *  pieces). Done at the end of each impulse and after Winter, when no move or battle holds pieces by id. */
  static Command tidy() {
    Command c = new NullCommand();
    for (Data.Space s : Data.SPACES.values()) {
      final java.util.Set<String> types = new java.util.LinkedHashSet<>();
      for (GamePiece g : Religion.at(s)) if (Land.isUnit(g)) types.add(Engine.name(g).replaceFirst(" \\(\\d\\)$", ""));
      for (String type : types) c = c.append(tidy(type, s));
    }
    return c;
  }

  static Command tidy(String type, Data.Space s) {
    final List<GamePiece> here = stack(type, s);
    if (here.size() < 2) return new NullCommand();
    final String pw = power(type);
    Command c = new NullCommand();
    if (MINOR.containsKey(pw)) {
      final List<Integer> use = minorChange(pw, Land.units(here), minorInUse(pw, here), type);
      if (use == null || use.size() >= here.size()) return c;
      for (GamePiece g : here) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
      for (int d : use) { final GamePiece g = Religion.clone(type + " (" + d + ")"); if (g != null) c = c.append(Land.place(g, s)); }
      return c;
    }
    if (!LAND.containsKey(pw)) return c;
    final int[] use = change(Land.units(here), free(pw, here), type);
    if (use == null || sum(use) >= here.size()) return c;
    for (GamePiece g : here) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    return c.append(place(type, use, s));
  }

  private static int idx(int d) { return d == 1 ? 0 : d == 2 ? 1 : d == 4 ? 2 : 3; }

  private static String power(String type) { return type.substring(0, type.indexOf(' ')); }

  private static String kind(String type) { return type.substring(type.indexOf(' ') + 1); }

  /** Land counters of the power on any map, by denomination index. */
  static int[] inUse(String pw, List<GamePiece> except) {
    final int[] n = new int[4];
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      if (Pool.isPool(m)) continue;                       // the force pool holds the counters not in play
      for (GamePiece g : Engine.pieces(m)) {
        if (!Land.isUnit(g) || except.contains(g)) continue;
        if (!pw.equals(Engine.name(g).substring(0, Engine.name(g).indexOf(' ')))) continue;
        n[idx(Land.strength(g))]++;
      }
    }
    return n;
  }

  /** The counters of this type (power and kind) in the space. */
  static List<GamePiece> stack(String type, Data.Space s) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : Religion.at(s)) if (Land.isUnit(g) && Engine.name(g).startsWith(type + " (")) out.add(g);
    return out;
  }

  /**
   * Remakes the stack of this type in the space so that exactly n of its units are on counters of their own, which
   * go into {@code moving} (Mark, 2026-12-10: "break the units down!!!"); the rest stay on the fewest counters. Whole
   * counters that already add up to n are used as they are. Returns the command, or null when the counter mix can't
   * make it (5.2).
   */
  static Command split(String type, Data.Space s, int n, List<GamePiece> moving) { return split(type, s, n, moving, true); }

  private static Command split(String type, Data.Space s, int n, List<GamePiece> moving, boolean retry) {
    final List<GamePiece> here = stack(type, s);
    final int total = Land.units(here);
    if (n <= 0) return new NullCommand();
    if (n >= total) { moving.addAll(here); return new NullCommand(); }
    final List<GamePiece> sub = subset(here, n);
    if (sub != null) { moving.addAll(sub); return new NullCommand(); }
    final String pw = power(type);
    Command c = new NullCommand();
    if (MINOR.containsKey(pw)) {
      List<Integer> go = null, stay = null;
      for (List<Integer> g : minorChanges(pw, n, minorInUse(pw, here), type)) {   // going and staying made up together (5.2)
        final List<Integer> others = new ArrayList<>(minorInUse(pw, here));
        others.addAll(g);
        final List<Integer> st = minorChange(pw, total - n, others, type);
        if (st != null) { go = g; stay = st; break; }
      }
      if (go == null && !retry) return null;
      if (go == null) {
        final Command t = Engine.prop("Land").isEmpty() ? tidyPower(power(type), s) : new NullCommand();
        if (t.isNull()) return null;
        final Command r = split(type, s, n, moving, false);
        if (r == null) { t.getUndoCommand().execute(); return null; }
        return t.append(r);
      }
      for (GamePiece g : here) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
      for (int d : stay) { final GamePiece g = Religion.clone(type + " (" + d + ")"); if (g != null) c = c.append(Land.place(g, s)); }
      for (int d : go) { final GamePiece g = Religion.clone(type + " (" + d + ")"); if (g != null) { c = c.append(Land.place(g, s)); moving.add(g); } }
      return c;
    }
    if (!LAND.containsKey(pw)) return null;
    final int[] free = free(pw, here);
    int[] go = null, stay = null;
    for (int[] g : changes(n, free, type)) {   // the units going and those staying are made up together (5.2)
      final int[] left = free.clone();
      for (int i = 0; i < 4; i++) left[i] -= g[i];
      final int[] st = change(total - n, left, type);
      if (st != null && (go == null || sum(g) + sum(st) < sum(go) + sum(stay))) { go = g; stay = st; }
    }
    if (go == null && !retry) return null;
    if (go == null) {
      // the pool is short: make up this power's other stacks of the type with the fewest counters, which frees
      // small ones (5.2; Mark, 2026-12-13: "a 6 for 1 swap will work"), then try once more
      final Command t = Engine.prop("Land").isEmpty() ? tidyPower(power(type), s) : new NullCommand();
      if (t.isNull()) return null;
      final Command r = split(type, s, n, moving, false);
      if (r == null) { t.getUndoCommand().execute(); return null; }
      return t.append(r);
    }
    for (GamePiece g : here) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    c = c.append(place(type, stay, s));
    for (int d : DENOMS) {
      for (int i = 0; i < go[idx(d)]; i++) {
        final GamePiece g = Religion.clone(type + " (" + d + ")");
        if (g != null) { c = c.append(Land.place(g, s)); moving.add(g); }
      }
    }
    return c;
  }

  /** Whole counters of the stack adding up to exactly n, or null. */
  private static List<GamePiece> subset(List<GamePiece> here, int n) {
    final int k = here.size();
    if (k > 16) return null;
    for (int mask = 1; mask < (1 << k); mask++) {
      int sum = 0;
      for (int i = 0; i < k; i++) if ((mask & (1 << i)) != 0) sum += Land.strength(here.get(i));
      if (sum != n) continue;
      final List<GamePiece> out = new ArrayList<>();
      for (int i = 0; i < k; i++) if ((mask & (1 << i)) != 0) out.add(here.get(i));
      return out;
    }
    return null;
  }

  /** How to make up `total` from the free counters with the fewest counters: counts per denomination index, or null. */
  static int[] change(int total, int[] free, String type) {
    final List<int[]> all = changes(total, free, type);
    return all.isEmpty() ? null : all.get(0);
  }

  /** Every way to make up `total` from the free counters, fewest counters first (a greedy pick could use up the
   *  counter the units staying behind need: Mark, 2026-12-13, 5 of 6 regulars refused). */
  static List<int[]> changes(int total, int[] free, String type) {
    final List<Integer> printed = Land.DENOMS.getOrDefault(type, List.of(1));
    final List<int[]> out = new ArrayList<>();
    changes(total, free, printed, 0, new int[4], out);
    out.sort(java.util.Comparator.comparingInt(Counters::sum));
    return out;
  }

  private static void changes(int left, int[] free, List<Integer> printed, int di, int[] use, List<int[]> out) {
    if (left == 0) { out.add(use.clone()); return; }
    if (di >= DENOMS.length || out.size() > 200) return;
    final int d = DENOMS[di];
    final int max = printed.contains(d) ? Math.min(free[idx(d)], left / d) : 0;
    for (int k = max; k >= 0; k--) {
      use[idx(d)] = k;
      changes(left - k * d, free, printed, di + 1, use, out);
    }
    use[idx(d)] = 0;
  }

  /** The most units of this type that can be added to the space now, the stack made up again if need be. */
  static int room(String type, Data.Space s) {
    final String pw = power(type);
    if (MINOR.containsKey(pw)) {
      final List<GamePiece> here = stack(type, s);
      final List<Integer> others = minorInUse(pw, here);
      final int have = Land.units(here);
      int n = 0;
      while (n < 30 && minorChange(pw, have + n + 1, others, type) != null) n++;
      return n;
    }
    if (!LAND.containsKey(pw)) return Integer.MAX_VALUE;
    // as the stacks are, or with small counters freed "wherever possible across the board" (5.2)
    final int now = roomNow(type, s);
    return now >= 6 ? now : Math.max(now, roomWith(type, s, freeIfTidied(pw, s, type)));
  }

  /** The room with the counters as they are now. */
  static int roomNow(String type, Data.Space s) {
    final String pw = power(type);
    if (MINOR.containsKey(pw) || !LAND.containsKey(pw)) return room(type, s);
    return roomWith(type, s, free(pw, stack(type, s)));
  }

  private static int roomWith(String type, Data.Space s, int[] free) {
    final int have = Land.units(stack(type, s));
    int n = 0;
    while (n < 30 && change(have + n + 1, free, type) != null) n++;
    return n;
  }

  /** The power's free counters if its stacks outside this space were made up with the fewest counters (tidyPower). */
  static int[] freeIfTidied(String pw, Data.Space except, String skipType) {
    final int[] free = LAND.get(pw).clone();
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      if (Pool.isPool(m)) continue;
      final java.util.Map<String, List<GamePiece>> stacks = new LinkedHashMap<>();
      for (GamePiece g : Engine.pieces(m)) {
        if (!Land.isUnit(g) || !Engine.name(g).startsWith(pw + " ")) continue;
        final String loc = String.valueOf(g.getProperty("LocationName"));
        if (Religion.EUROPE.equals(m.getMapName()) && except != null && except.name.equals(loc)) {
          // this space is left as it is (a battle may hold its pieces): its other kinds keep their counters
          if (!Engine.name(g).startsWith(skipType + " (")) free[idx(Land.strength(g))]--;
          continue;
        }
        stacks.computeIfAbsent(m.getMapName() + "|" + loc + "|" + Engine.name(g).replaceFirst(" \\(\\d\\)$", ""), k -> new ArrayList<>()).add(g);
      }
      for (java.util.Map.Entry<String, List<GamePiece>> e : stacks.entrySet()) {
        final String type = e.getKey().substring(e.getKey().lastIndexOf('|') + 1);
        final boolean onMap = Religion.EUROPE.equals(m.getMapName()) && Data.SPACES.containsKey(e.getKey().split("\\|")[1]);
        final int[] use = onMap ? change(Land.units(e.getValue()), free, type) : null;
        if (use != null) for (int i = 0; i < 4; i++) free[i] -= use[i];
        else for (GamePiece g : e.getValue()) free[idx(Land.strength(g))]--;
      }
    }
    for (int i = 0; i < 4; i++) free[i] = Math.max(0, free[i]);
    return free;
  }

  private static int[] free(String pw, List<GamePiece> here) {
    final int[] used = inUse(pw, here);
    final int[] lim = LAND.get(pw);
    final int[] free = new int[4];
    for (int i = 0; i < 4; i++) free[i] = Math.max(0, lim[i] - used[i]);
    return free;
  }

  /**
   * Adds n units of the type ("France regular") to the space within the counter mix, making the stack up again from
   * other denominations where that finds room (5.2, 17). Returns the command and the number actually added in added[0].
   */
  static Command add(String type, int n, Data.Space s, int[] added) {
    final String pw = power(type);
    if (MINOR.containsKey(pw)) return addMinor(pw, type, n, s, added);
    if (!LAND.containsKey(pw)) {
      added[0] = n;
      return plain(type, n, s);
    }
    // short of counters: first make up the power's stacks elsewhere with the fewest counters, which frees small ones
    // (5.2; Mark, 2026-12-14: Landsknechts placed 1 mercenary of 4). Never this space: a battle may hold its pieces by id.
    final Command freed = roomNow(type, s) < n ? tidyPower(pw, s) : new NullCommand();
    final int k = Math.min(n, roomNow(type, s));
    added[0] = k;
    if (k <= 0) return freed;
    return freed.append(addNow(type, pw, k, s));
  }

  /** Every stack of the power's land units outside this space made up with the fewest counters (5.2). */
  static Command tidyPower(String pw, Data.Space except) {
    Command c = new NullCommand();
    for (Data.Space o : Data.SPACES.values()) {
      if (o == except) continue;
      final java.util.Set<String> types = new java.util.LinkedHashSet<>();
      for (GamePiece g : Religion.at(o)) if (Land.isUnit(g) && Engine.name(g).startsWith(pw + " ")) types.add(Engine.name(g).replaceFirst(" \\(\\d\\)$", ""));
      for (String t : types) c = c.append(tidy(t, o));
    }
    return c;
  }

  private static Command addNow(String type, String pw, int k, Data.Space s) {
    final List<GamePiece> here = stack(type, s);
    final int[] free = free(pw, new ArrayList<>());
    // new counters only, the stack as it is, unless making the whole stack up again uses fewer pieces (Mark,
    // 2026-12-10: "exchange military units, optimally with the pool for minimum pieces used")
    final int[] plainUse = change(k, free, type);
    final int[] whole = change(Land.units(here) + k, free(pw, here), type);
    if (plainUse != null && (whole == null || here.size() + sum(plainUse) <= sum(whole))) return place(type, plainUse, s);
    // otherwise make the whole stack up again (5.2: "replacing several pieces ... with a stronger piece")
    final int[] use = change(Land.units(here) + k, free(pw, here), type);
    Command c = new NullCommand();
    for (GamePiece g : here) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    return c.append(place(type, use, s));
  }

  private static Command addMinor(String pw, String type, int n, Data.Space s, int[] added) {
    final int k = Math.min(n, room(type, s));
    added[0] = k;
    if (k <= 0) return new NullCommand();
    final List<GamePiece> here = stack(type, s);
    final List<Integer> simple = minorChange(pw, k, minorInUse(pw, new ArrayList<>()), type);
    Command c = new NullCommand();
    List<Integer> use = simple;
    if (use == null) {                      // make the stack up again (5.2)
      use = minorChange(pw, Land.units(here) + k, minorInUse(pw, here), type);
      for (GamePiece g : here) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    }
    for (int d : use) {
      final GamePiece g = Religion.clone(type + " (" + d + ")");
      if (g != null) c = c.append(Land.place(g, s));
    }
    return c;
  }

  private static Command place(String type, int[] use, Data.Space s) {
    Command c = new NullCommand();
    for (int d : DENOMS) {
      for (int i = 0; i < use[idx(d)]; i++) {
        final GamePiece g = Religion.clone(type + " (" + d + ")");
        if (g != null) c = c.append(Land.place(g, s));
      }
    }
    return c;
  }

  private static Command plain(String type, int n, Data.Space s) {
    Command c = new NullCommand();
    for (int d : Land.DENOMS.getOrDefault(type, List.of(1))) {
      while (n >= d) {
        final GamePiece g = Religion.clone(type + " (" + d + ")");
        if (g == null) break;
        c = c.append(Land.place(g, s));
        n -= d;
      }
    }
    return c;
  }

  /** Squadrons or corsairs of the power on any map. */
  static int navalInUse(String pw) {
    int n = 0;
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      if (Pool.isPool(m)) continue;                       // the force pool holds the counters not in play
      for (GamePiece g : Engine.pieces(m)) {
        final String name = Engine.name(g);
        if (name.equals(pw + " squadron") || name.equals(pw + " corsair")) n++;
      }
    }
    return n;
  }

  static boolean navalRoom(String pw) { return !NAVAL.containsKey(pw) || navalInUse(pw) < NAVAL.get(pw); }

  static String noRoom(String pw, String what) {
    return Data.The(pw) + " has no " + what + " counter left: the pieces provided are an absolute limit (5, 17).";
  }
}
