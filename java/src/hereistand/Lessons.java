// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
/*
 * Here I Stand module. Game code under the Fan Module Source Licence 1.0; see LICENSE.
 */
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.configure.BooleanConfigurer;
import VASSAL.configure.StringConfigurer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Learn the game (Training; Mark, 2026-12-13): short lessons that come up in the choice window the first time each
 * kind of step reaches you in a real game, so you learn by playing it. Each names its rules. All of them are also in
 * Training, "Lessons". Seen lessons are remembered on this computer; "Start the lessons again" clears them.
 */
final class Lessons {
  private Lessons() { }

  /** id, title, text, rules. Terse (Mark: no gas). */
  static final String[][] ALL = {
    {"turn", "A turn",
     "Each turn: Card Draw, Diplomacy, Spring Deployment, the Action Phase (one card per power in turn, round after round, until all pass), Winter, the New World, then the victory check. Turn 1 adds Luther's 95 Theses and the Diet of Worms.",
     "7"},
    {"impulse", "Your impulse",
     "Click a card in your hand: Event, or CP (the number in its shield) to spend. Cards framed green can be played as events now; Mandatory Events always are. You may pass once your Home card and any Mandatory Event are played and you hold no more cards than your ruler's Administrative Rating.",
     "6.1, 11"},
    {"move", "Spending CP and moving",
     "Each action has a CP cost (Reference Card, More menu). Moving a formation 1 space costs 1 CP, 2 over a pass. Without a leader a formation is at most 4 units; with leaders, up to their command ratings. On the map: click a stack, then a lit space.",
     "11.1, 13.1, 5.1"},
    {"intercept", "Interception, avoiding battle, withdrawing",
     "When an enemy moves next to you or into your space you may intercept or avoid battle: two dice plus your best leader's battle rating, 9 or more succeeds. Or withdraw into a fortified space you hold; then it may be put under siege.",
     "13.2, 13.3, 13.4"},
    {"battle", "Field battle",
     "Each side rolls 1 die per land unit plus the best leader's battle rating; the defender adds 1. Every 5 or 6 is a hit and kills a unit. Most hits wins; the defender wins ties. The loser retreats.",
     "14, 14.1"},
    {"siege", "Sieges and assaults",
     "Units that withdraw into a fortified space are besieged when the enemy outnumbers them. From the next impulse the besieger may assault (1 CP), with a line of communication, only if the defender has no squadron in a sea zone next to the port and, if it has squadrons in the port, you have more next to it.",
     "15, 15.1"},
    {"naval", "Ships and piracy",
     "A Naval Move (1 CP) lets all your ships move one step each: port to sea, sea to sea, or sea to port. Enemy ships may intercept or avoid battle; meeting them means a naval battle. The Ottoman's corsairs may raid a sea zone for VP, cards or ships (2 CP).",
     "16.1, 16.2, 16.4"},
    {"religion", "The Reformation",
     "Treatises, translations, debates and book burning give attempts to flip spaces Protestant or Catholic; the best die on each side decides. Reformation ties: Protestant in the target zone, Papacy elsewhere. Counter Reformation ties: Protestant, unless Paul III or Julius III rules and the space is in the target zone.",
     "18.1, 18.3, 18.4, 18.5"},
    {"diplomacy", "Diplomacy",
     "Powers bargain in pairs. Only some items bind (peace, alliances, cards, spaces, leaders, loans); promises do not. Then wars are declared, and a power losing a war may sue for peace.",
     "9.1, 9.3, 9.6"},
    {"spring", "Spring Deployment",
     "Free, once a turn: move one formation from your capital to a space you control, along spaces you control, none in unrest, no pass, at most one sea zone crossed.",
     "10"},
    {"winter", "Winter",
     "Ships go to the nearest port you control; land units go to a capital or the nearest fortified space you control (4 at most; if it is full, the capital). Loaned squadrons go back. Each power but the Protestant gets 1 regular in its capital if it holds it, free of unrest.",
     "19.1, 19.3, 19.5"},
    {"victory", "Winning",
     "At the end of each turn: 25 VP or more wins (the highest total). From Turn 4, a power 5 VP ahead of every other wins by domination. After Turn 9 the highest total wins. A military or religious victory wins at once.",
     "23.1, 23.3"},
  };

  private static BooleanConfigurer pref;
  private static StringConfigurer seenPref;

  static void install() {
    final GameModule gm = GameModule.getGameModule();
    if (gm == null || pref != null) return;
    pref = new BooleanConfigurer("hisLessons", "Lessons as you play (Training)", Boolean.TRUE);
    gm.getPrefs().addOption("Here I Stand", pref);
    seenPref = new StringConfigurer("hisLessonsSeen", null, "");
    gm.getPrefs().addOption(null, seenPref);
  }

  static boolean on() { return pref == null || pref.booleanValue(); }

  static void set(boolean v) { if (pref != null) pref.setValue(v); }

  private static Set<String> seen() {
    final Set<String> s = new LinkedHashSet<>();
    final String v = seenPref == null ? "" : seenPref.getValueString();
    if (v != null) for (String x : v.split(",")) if (!x.isEmpty()) s.add(x);
    return s;
  }

  static void markSeen(String id) {
    final Set<String> s = seen();
    if (s.add(id) && seenPref != null) seenPref.setValue(String.join(",", s));
  }

  static void reset() { if (seenPref != null) seenPref.setValue(""); }

  static String[] byId(String id) {
    for (String[] l : ALL) if (l[0].equals(id)) return l;
    return null;
  }

  /** The kinds of step this window shows, most specific first (ids of ALL). */
  static List<String> kinds(String phase, boolean ownImpulse, boolean spending, List<String[]> opts) {
    final List<String> k = new ArrayList<>();
    for (String[] o : opts) {
      if (o.length < 3) continue;
      final String a = o[2], a1 = o.length > 3 ? o[3] : "";
      if (Arrays.asList("intercept", "avoid", "withdraw").contains(a)) k.add("intercept");
      if (Arrays.asList("fight", "loss", "combat", "janissaries", "retreat").contains(a)) k.add("battle");
      if ("spend".equals(a) && "Assault or foreign war".equals(a1)) k.add("siege");
      if ("naval".equals(a) || "spend".equals(a) && ("Naval move".equals(a1) || "Initiate piracy in sea zone".equals(a1))) k.add("naval");
      if ("attempt".equals(a) || "spend".equals(a) && Arrays.asList("Publish treatise", "Translate scripture", "Burn books", "Call theological debate").contains(a1)) k.add("religion");
      if ("move".equals(a)) k.add("move");
    }
    if (spending) k.add("move");
    if ("Diplomacy".equals(phase)) k.add("diplomacy");
    if ("Spring Deployment".equals(phase)) k.add("spring");
    if ("Winter".equals(phase)) { k.add("winter"); k.add("victory"); }
    if (ownImpulse) k.add("impulse");
    k.add("turn");
    return new ArrayList<>(new LinkedHashSet<>(k));
  }

  /** The lesson to show now: the first kind not yet seen, or null (lessons off, or all seen). */
  static String[] next(List<String> kinds) {
    if (!on()) return null;
    final Set<String> s = seen();
    // "A turn" comes first of all, whatever the first step is
    if (!s.contains("turn")) return byId("turn");
    for (String id : kinds) if (!s.contains(id)) return byId(id);
    return null;
  }

  /** Every lesson, for the Training menu. */
  static void showAll() {
    final StringBuilder b = new StringBuilder("<html><body style='width:420px'>");
    for (String[] l : ALL) b.append("<p><b>").append(l[1]).append("</b> (").append(l[3]).append(")<br>").append(l[2]).append("</p><br>");
    final javax.swing.JLabel text = new javax.swing.JLabel(b.append("</body></html>").toString());
    text.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 8, 8));
    final javax.swing.JScrollPane sp = new javax.swing.JScrollPane(text);
    sp.setHorizontalScrollBarPolicy(javax.swing.JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    sp.getVerticalScrollBar().setUnitIncrement(16);
    sp.setPreferredSize(new java.awt.Dimension(480, 520));
    javax.swing.JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), sp, "Here I Stand: lessons",
      javax.swing.JOptionPane.PLAIN_MESSAGE);
  }
}
