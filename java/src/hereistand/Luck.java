// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Luck (Mark, 2026-12-12): for each major power, what its dice gave against what they should give on average.
 * Hits (battles, assaults, naval combat, piracy, debates, the Diet of Worms): a die hits on a 5 or 6, so each die is
 * worth 1/3 of a hit. Religious attempts (Reformation and Counter Reformation, 18.3, 18.4): each attempt is worth its
 * chance of success, worked out from both sides' dice, the ties rule and the 6 that wins at once. The powers are ranked
 * by actual against expected, reported at the end of each impulse and at the end of the game.
 *
 * <p>State, in the global property Luck: "power:kind:actual:expected-in-thousandths;..." (kinds: hits, religion).
 */
final class Luck {
  private Luck() { }

  static final String HITS = "hits", RELIGION = "religion";

  /** {power -> kind -> {actual, expected x1000}}. */
  static Map<String, Map<String, long[]>> read() {
    final Map<String, Map<String, long[]>> out = new LinkedHashMap<>();
    for (String e : Engine.prop("Luck").split(";")) {
      final String[] f = e.split(":");
      if (f.length != 4) continue;
      try { out.computeIfAbsent(f[0], k -> new LinkedHashMap<>()).put(f[1], new long[] {Long.parseLong(f[2]), Long.parseLong(f[3])}); }
      catch (NumberFormatException x) { /* a damaged entry is skipped */ }
    }
    return out;
  }

  private static Command write(Map<String, Map<String, long[]>> m) {
    final List<String> parts = new ArrayList<>();
    for (Map.Entry<String, Map<String, long[]>> p : m.entrySet()) {
      for (Map.Entry<String, long[]> k : p.getValue().entrySet()) parts.add(p.getKey() + ":" + k.getKey() + ":" + k.getValue()[0] + ":" + k.getValue()[1]);
    }
    return Engine.set("Luck", String.join(";", parts));
  }

  /** The major power a side's dice count for: a minor's or independent's dice count for nobody. */
  private static String major(String side) {
    if (side == null) return null;
    if (Data.MAJORS.contains(side)) return side;
    final String a = Minor.ally(side);
    return Data.MAJORS.contains(a) ? a : null;
  }

  /** Dice rolled for hits on 5 or 6. */
  static Command hits(String side, int[] dice) {
    final String pw = major(side);
    if (pw == null || dice == null || dice.length == 0) return new NullCommand();
    int h = 0;
    for (int v : dice) if (v >= 5) h++;
    return add(pw, HITS, h, dice.length * 1000L / 3);
  }

  /** A contest won or lost, with its chance of being won (0 to 1). */
  static Command contest(String side, String kind, double chance, boolean won) {
    final String pw = major(side);
    if (pw == null) return new NullCommand();
    return add(pw, kind, won ? 1 : 0, Math.round(chance * 1000));
  }

  private static Command add(String pw, String kind, long actual, long expected1000) {
    final Map<String, Map<String, long[]>> m = read();
    final long[] v = m.computeIfAbsent(pw, k -> new LinkedHashMap<>()).computeIfAbsent(kind, k -> new long[2]);
    v[0] += actual;
    v[1] += expected1000;
    return write(m);
  }

  /** The chance that the best of n dice (+plus) beats the best of m dice: ties to the attacker when attackerTies, and a
   *  6 (after plus) wins at once when sixWins (18.3, 18.4). m == 0: the attacker needs only a die. */
  static double attemptChance(int n, int plus, int m, boolean attackerTies, boolean sixWins) {
    if (n <= 0) return 0;
    double p = 0;
    for (int a = 1; a <= 6; a++) {
      final double pa = Math.pow(a / 6.0, n) - Math.pow((a - 1) / 6.0, n);
      final int best = a + plus;
      if (sixWins && best >= 6) { p += pa; continue; }
      if (m <= 0) { p += pa; continue; }
      double win = 0;
      for (int d = 1; d <= 6; d++) {
        final double pd = Math.pow(d / 6.0, m) - Math.pow((d - 1) / 6.0, m);
        if (best > d || (best == d && attackerTies)) win += pd;
      }
      p += pa * win;
    }
    return p;
  }

  /** "Ottoman 1.21 (41 hits for 33.9 expected; ...)", most fortunate first. */
  static List<String> ranking() {
    final Map<String, Map<String, long[]>> m = read();
    final List<String[]> rows = new ArrayList<>();
    for (String pw : Engine.players()) {
      final Map<String, long[]> k = m.getOrDefault(pw, Map.of());
      long act = 0, exp = 0;
      final List<String> parts = new ArrayList<>();
      for (String kind : List.of(HITS, RELIGION)) {
        final long[] v = k.get(kind);
        if (v == null || v[1] == 0) continue;
        act += v[0] * 1000;
        exp += v[1];
        parts.add(v[0] + (HITS.equals(kind) ? " hit" + (v[0] == 1 ? "" : "s") : " religious win" + (v[0] == 1 ? "" : "s"))
                  + " for " + String.format(java.util.Locale.ROOT, "%.1f", v[1] / 1000.0) + " expected");
      }
      if (exp == 0) continue;
      final double ratio = (double) act / exp;
      rows.add(new String[] {String.format(java.util.Locale.ROOT, "%08.3f", ratio), pw + " " + String.format(java.util.Locale.ROOT, "%.2f", ratio)
                             + " (" + String.join("; ", parts) + ")"});
    }
    rows.sort((a, b) -> b[0].compareTo(a[0]));
    final List<String> out = new ArrayList<>();
    for (String[] r : rows) out.add(r[1]);
    return out;
  }

  /** The ranking as one log line, or nothing before any dice. */
  static Command report(String when) {
    final List<String> r = ranking();
    final boolean end = when.contains("end of the game");
    if (r.isEmpty() || (!end && Engine.prop("Luck").equals(Engine.prop("LuckReported")))) return new NullCommand();   // only when it changed
    return Engine.set("LuckReported", Engine.prop("Luck")).append(Setup.say("Luck " + when + " (dice results against the average; 1.00 is average, higher is luckier): " + String.join(", ", r) + "."));
  }
}
