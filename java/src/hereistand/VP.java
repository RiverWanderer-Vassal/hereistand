// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.util.ArrayList;
import java.util.List;

/**
 * Victory points (23.2) and the victories decided in the Victory Determination Phase (23.3), with the Two-Player
 * Variant's Domination Victory (Scenario Book, Two-Player 19). Totals are computed for the Papacy and the Protestant,
 * the two powers that score in the Two-Player game; the other powers' totals are their base VP only for now.
 * Global property VPHistory keeps each turn's totals for breaking ties: "turn:power=vp,power=vp;...".
 */
final class VP {
  private VP() { }

  /** The Protestant Spaces Track, as printed on the Religious Struggle card: the Papal (purple) and Protestant (brown)
   *  special VP for 0 to 49 Protestant spaces; 50 is a Religious Victory (23.1). */
  static final int[] PAPAL = new int[50], PROTESTANT = new int[50];
  static {
    final int[][] bands = {{0, 15}, {4, 14}, {7, 13}, {10, 12}, {14, 11}, {17, 10}, {20, 9}, {24, 8}, {27, 7}, {30, 6},
                           {34, 5}, {37, 4}, {40, 3}, {44, 2}, {47, 1}};
    for (int i = 0; i < bands.length; i++) {
      final int end = i + 1 < bands.length ? bands[i + 1][0] : 50;
      for (int n = bands[i][0]; n < end; n++) { PAPAL[n] = bands[i][1]; PROTESTANT[n] = 15 - bands[i][1]; }
    }
  }

  static int protestantSpaces(boolean countUnrest) {
    int n = 0;
    for (Data.Space s : Data.SPACES.values()) if (Religion.protestant(s) && (countUnrest || !Religion.unrest(s))) n++;
    return n;
  }

  static int special(String power) {
    final int ps = Math.min(49, protestantSpaces(false));   // a space in unrest is not Protestant for VP (12.4)
    switch (power) {
      case "Papacy": return PAPAL[ps] + Engine.intProp("StPetersVP", 0);
      case "Protestant": return PROTESTANT[ps];
      case "Ottoman": return Engine.intProp("PiracyVP", 0);                         // piracy (16.4, 23.2)
      case "Hapsburg": {                                                             // electorates, after the League (23.2)
        if (!"true".equals(Engine.prop("Schmalkaldic"))) return 0;
        int n = 0;
        for (String e : Data.ELECTORATES) { final Data.Space s = Data.SPACES.get(e); if ("Hapsburg".equals(Engine.control(s)) && !Religion.unrest(s)) n++; }
        return n;
      }
      case "England": {                                                              // male heir, English Protestant spaces (23.2)
        if (Engine.twoPlayer()) return 0;
        int en = 0;
        for (Data.Space s : Data.SPACES.values()) if ("England".equals(s.home) && Religion.protestant(s) && !Religion.unrest(s)) en++;   // 12.4
        return Henry.heirVP() + en / 2;
      }
      case "France": return Engine.intProp("ChateauxVP", 0);                         // chateaux (23.2)
      default: return 0;
    }
  }

  /** Bonus VP (23.2): debaters burned or disgraced, the Full Bible, events, and War Winner markers in the power's Bonus VP box. */
  static int bonus(String power) {
    int n = 0;
    if ("Papacy".equals(power)) n += Engine.intProp("DebateVP Papacy", 0);
    if ("Protestant".equals(power)) n += Engine.intProp("DebateVP Protestant", 0) + Engine.intProp("BibleVP", 0);
    n += Engine.intProp("EventVP " + power, 0);   // Copernicus (47), Michael Servetus (51)
    n -= Phony.vp(power);
    n += NewWorld.vp(power);   // discoveries and conquests (20.2, 20.3)   // Phony War markers (9.6 step 6)
    final java.awt.Rectangle box = Peace.zone("Power Cards", (Diplo.adj(power).equals("Papal") ? "Papacy" : Diplo.adj(power)) + " Bonus VP");
    if (box != null) {
      for (GamePiece g : Engine.pieces(Engine.map("Power Cards"))) {
        if (!box.contains(g.getPosition())) continue;
        if ("War Winner 1 VP".equals(Engine.name(g))) n += 1;
        if ("War Winner 2 VP".equals(Engine.name(g))) n += 2;
      }
    }
    return n;
  }

  static int total(String power) { return Engine.baseVP(power) + special(power) + bonus(power); }

  static String line(String power) {
    return power + " " + total(power) + " (base " + Engine.baseVP(power) + ", special " + special(power) + ", bonus " + bonus(power) + ")";
  }

  /** The VP that count for victory (Scenario Book, Games with 3 to 5 players, Victory Point Calculation): of one
   *  player's two powers, the higher counts at most the lower's total plus 5. */
  static int forVictory(String pw) {
    final int v = total(pw);
    if (Cards.originalEdition()) return v;   // original Scenario Book: only Domination changes (domination(), below)
    for (String o : Engine.players()) {
      if (Engine.samePlayer(pw, o)) {
        final int w = total(o);
        if (v > w) return Math.min(v, w + 5);
      }
    }
    return v;
  }

  /** The VP a power counts for a Domination Victory. Original edition (2010 Scenario Book, Controlling 2 Powers,
   *  Domination Victory): the two powers of one player count the average of their totals. 500th: forVictory. */
  static double domination(String pw) {
    if (!Cards.originalEdition()) return forVictory(pw);
    for (String o : Engine.players()) if (!o.equals(pw) && Engine.samePlayer(pw, o)) return (total(pw) + total(o)) / 2.0;
    return total(pw);
  }

  /** Victory as it stands, in one short line (Mark, issue 121: "easier to tell what true win condition is for 3 player
   *  mode"): each power's VP as it counts for victory, a capped one shown "25, counts 21", then the targets (23.3). */
  static String standing() {
    final List<String> ps = Engine.players();
    final List<String> each = new ArrayList<>();
    String lead = "";
    double hi = -1;
    for (String pw : ps) {
      final int v = total(pw), c = forVictory(pw);
      each.add(pw + " " + (c == v ? String.valueOf(v) : v + ", counts " + c));
      final double d = domination(pw);
      if (d > hi) { hi = d; lead = pw; }
    }
    final int standard = "Tournament".equals(Engine.prop("ScenarioKey")) ? 23 : 25;
    final int margin = Engine.twoPlayer() ? 8 : Cards.originalEdition() && "Tournament".equals(Engine.prop("ScenarioKey")) ? 4 : 5;
    // the nearest rival for Domination is the best power of another player
    double rival = -1;
    for (String o : ps) if (!o.equals(lead) && !Engine.samePlayer(lead, o)) rival = Math.max(rival, domination(o));
    final String gap = rival < 0 ? "" : " " + lead + " leads by " + fmt(hi - rival) + ".";
    return "Victory: " + String.join("; ", each) + ". Wins at " + standard + "; from Turn 4, a " + margin + " VP lead"
           + " over every other player." + gap;
  }

  private static String fmt(double d) { return d == Math.rint(d) ? String.valueOf((int) d) : String.format(java.util.Locale.ROOT, "%.1f", d); }

  /** The Victory Determination Phase (23.3; Two-Player 19). Returns the winner, or "" if the game goes on. */
  static String decide(StringBuilder why) {
    final List<String> ps = Engine.players();
    final int turn = Engine.turn();
    String best = "";
    int top = -1;
    boolean tie = false;
    for (String pw : ps) {
      final int v = forVictory(pw);
      if (v > top) { top = v; best = pw; tie = false; }
      else if (v == top) tie = true;
    }
    final int standard = "Tournament".equals(Engine.prop("ScenarioKey")) ? 23 : 25;   // Tournament scenario, special rule 3
    if (top >= standard) {
      final String w = tie ? tieBreak(ps, top) : best;
      // a two-power player's total as counted (Fable review L11): "Ottoman, 30 VP, counted as 25 (France 20 + 5; Scenario Book)"
      String counted = w + " wins with " + top + " VP";
      if (!w.isEmpty() && total(w) != top) {
        for (String o : Engine.players()) if (!o.equals(w) && Engine.samePlayer(w, o))
          counted = w + " wins: " + total(w) + " VP, counted as " + top + " (" + o + " " + total(o) + " + 5; Scenario Book, Controlling 2 Powers)";
      }
      why.append("Standard Victory: ").append(w.isEmpty() ? "a tie that earlier turns do not break" : counted).append(" (23.3).");
      return w.isEmpty() ? "tie" : w;
    }
    if (turn >= 4) {
      // Tournament scenario, special rule 2: still 5 VP in the 500th Scenario Book, 4 VP in the original one
      final int margin = Engine.twoPlayer() ? 8 : Cards.originalEdition() && "Tournament".equals(Engine.prop("ScenarioKey")) ? 4 : 5;
      for (String pw : ps) {
        boolean dom = true;
        for (String o : ps) if (!o.equals(pw) && !Engine.samePlayer(pw, o) && domination(pw) - domination(o) < margin) dom = false;
        if (dom) {
          why.append("Domination Victory: ").append(pw).append(" leads every other power by ").append(margin).append(" VP or more (")
             .append(Engine.twoPlayer() ? "Two-Player 19" : "23.3").append(").");
          return pw;
        }
      }
    }
    if (turn >= Engine.intProp("LastTurn", 9)) {
      final String w = tie ? tieBreak(ps, top) : best;
      why.append("Time Limit Victory: ").append(w.isEmpty() ? "a tie that earlier turns do not break" : w + " wins with " + top + " VP").append(" (23.3).");
      return w.isEmpty() ? "tie" : w;
    }
    return "";
  }

  /** 23.3: the tied power with the highest total in the previous turn, going back a turn at a time. */
  static String tieBreak(List<String> ps, int top) {
    final List<String> tied = new ArrayList<>();
    for (String pw : ps) if (total(pw) == top) tied.add(pw);
    final String[] turns = Engine.prop("VPHistory").isEmpty() ? new String[0] : Engine.prop("VPHistory").split(";");
    for (int i = turns.length - 1; i >= 0; i--) {
      final java.util.Map<String, Integer> m = new java.util.HashMap<>();
      for (String kv : turns[i].substring(turns[i].indexOf(':') + 1).split(",")) {
        final String[] f = kv.split("=");
        if (f.length == 2) m.put(f[0], Integer.parseInt(f[1]));
      }
      int hi = -1;
      String w = "";
      boolean t = false;
      for (String pw : tied) {
        final int v = m.getOrDefault(pw, -1);
        if (v > hi) { hi = v; w = pw; t = false; }
        else if (v == hi) t = true;
      }
      if (!t && !w.isEmpty()) return w;
    }
    return "";
  }

  static Command record() {
    final List<String> kv = new ArrayList<>();
    for (String pw : Engine.players()) kv.add(pw + "=" + total(pw));
    final String h = Engine.prop("VPHistory");
    return Engine.set("VPHistory", (h.isEmpty() ? "" : h + ";") + Engine.turn() + ":" + String.join(",", kv));
  }

  /** 23.1 Military Victory: a power (not the Protestant) whose Auto Win box is open in the Action Phase, the keys
   *  it needs free of unrest (Engine.covered counts a key in unrest as covering a box). Six-power game only. */
  static Command militaryVictory() {
    if ("Over".equals(Engine.phase()) || Engine.twoPlayer()) return new NullCommand();
    for (String pw : Engine.players()) {
      if ("Protestant".equals(pw) || !Data.BOXES.containsKey(pw)) continue;
      if (Engine.covered(pw) > 0) continue;
      return Engine.set("Phase", "Over").append(Luck.report("at the end of the game")).append(Setup.say("Military Victory: " + Data.the(pw) + " controls enough keys to open the Auto Win box"
                                                          + " on its power card. The " + pw + " wins (23.1)."));
    }
    return new NullCommand();
  }

  /** 23.1 Religious Victory: 50 Protestant spaces, none in unrest; checked after every action. */
  static Command religiousVictory() {
    if ("Over".equals(Engine.phase()) || !Engine.players().contains("Protestant")) return new NullCommand();
    if (protestantSpaces(false) < 50) return new NullCommand();
    return Engine.set("Phase", "Over").append(Luck.report("at the end of the game")).append(Setup.say("Religious Victory: 50 spaces under Protestant religious influence, none in unrest."
                                                        + " The Protestant wins (23.1)."));
  }

  // ------------------------------------------------------------------ the VP track (Mark, 2026-12-11: "you are neglecting to update VP")

  /** Each power's VP marker on the Victory Track follows its total (23.2), and a change is logged. Global property
   *  VPShown holds the totals last shown ("power=vp,..."); the first call only places the markers. */
  /** The Turn marker sits on the Turn Track box of the current turn (Mark, 2026-12-13: it never moved). Run after
   *  every action, so old saves put it right at the next step. */
  static Command turnMarker() {
    final VASSAL.build.module.Map m = Engine.map(Religion.EUROPE);
    if (m == null || Engine.prop("ScenarioKey").isEmpty()) return new NullCommand();
    final int[] at = Setup.region(Religion.EUROPE, "Turn " + Engine.turn());
    if (at == null) return new NullCommand();
    for (GamePiece g : Engine.pieces(m)) {
      if (!"Turn marker".equals(Engine.name(g))) continue;
      if (Math.abs(g.getPosition().x - at[0]) <= 20 && Math.abs(g.getPosition().y - at[1]) <= 20) return new NullCommand();
      return m.placeOrMerge(g, new java.awt.Point(at[0], at[1]));
    }
    return new NullCommand();
  }

  static Command sync() {
    final VASSAL.build.module.Map m = Engine.map(Religion.EUROPE);
    if (m == null || Engine.prop("ScenarioKey").isEmpty()) return new NullCommand();
    final java.util.Map<String, Integer> shown = new java.util.LinkedHashMap<>();
    for (String e : Engine.prop("VPShown").split(",")) {
      final int k = e.indexOf('=');
      if (k > 0) try { shown.put(e.substring(0, k), Integer.parseInt(e.substring(k + 1))); } catch (NumberFormatException x) { /* none */ }
    }
    final boolean first = shown.isEmpty();
    Command c = new NullCommand();
    final List<String> changes = new ArrayList<>(), now = new ArrayList<>();
    boolean any = false;
    for (String pw : Data.MAJORS) {
      GamePiece marker = null;
      for (GamePiece g : Engine.pieces(m)) if ((pw + " VP").equals(Engine.name(g))) marker = g;
      if (marker == null) continue;
      final int vp = total(pw);
      now.add(pw + "=" + vp);
      final Integer was = shown.get(pw);
      if (was != null && was == vp && !first) continue;
      any = true;
      final int[] at = Setup.region(Religion.EUROPE, "Victory Track " + (Math.max(0, vp) % 30));
      if (at != null && (Math.abs(marker.getPosition().x - at[0]) > 20 || Math.abs(marker.getPosition().y - at[1]) > 20)) {
        c = c.append(m.placeOrMerge(marker, new java.awt.Point(at[0], at[1])));
      }
      if (!first && was != null) changes.add(pw + " " + was + " to " + vp);
    }
    if (!any) return c;
    c = c.append(Engine.set("VPShown", String.join(",", now)));
    if (!changes.isEmpty()) c = c.append(Setup.say("Victory points: " + String.join("; ", changes) + " (23.2)."));
    return c;
  }
}
