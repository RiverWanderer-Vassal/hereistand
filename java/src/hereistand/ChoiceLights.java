// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
/*
 * Here I Stand module. Game code under the Fan Module Source Licence 1.0; see LICENSE.
 */
package hereistand;

import VASSAL.build.module.Map;
import VASSAL.build.module.map.Drawable;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Map lights for the choice window (Mark, 2026-12-13: "highlight from where the attack is coming and the target loc and
 * source loc for the selected option"): while a choice about an enemy move is open (interception, avoiding battle,
 * withdrawal, retreat), the space the move comes from (red) and the space it goes to (yellow); while the pointer is on
 * an option, the spaces that option names (cyan, as the "from" ring of a move).
 */
final class ChoiceLights implements Drawable {
  private ChoiceLights() { }

  static final Color ENEMY = new Color(255, 40, 0);
  private static final Set<String> from = new LinkedHashSet<>(), target = new LinkedHashSet<>(), hover = new LinkedHashSet<>(), coach = new LinkedHashSet<>(),
    pick = new LinkedHashSet<>();
  static final Color COACH = new Color(0, 170, 70);
  private static ChoiceLights on;

  /** The enemy move behind the step now open, if any: its source and target spaces. */
  static void context() { context(java.util.List.of()); }

  /** Also lights the spaces an event step asks you to pick (Unrest, Jesuit universities, ...): a click on one picks it
   *  (HisMenu.spaceMenu). Mark, 2026-12-16, Peasants' War: "I was given no opportunity to specify locations for unrest,
   *  or I didn't notice it" (the choices were only a long list in the choice window). */
  static void context(java.util.List<String[]> opts) {
    from.clear();
    target.clear();
    pick.clear();
    for (String[] o : opts) if (o.length > 4 && "estep".equals(o[2]) && "space".equals(o[3]) && Data.SPACES.containsKey(o[4])) pick.add(o[4]);
    final String[] land = Land.pending();
    if (land != null && land.length > 3) {
      if (Data.SPACES.containsKey(land[2]) && !land[2].equals(land[3])) from.add(land[2]);
      if (Data.SPACES.containsKey(land[3])) target.add(land[3]);
    }
    final String[] naval = Naval.pending();
    if (naval != null && naval.length > 2 && "intercept".equals(naval[0])) {
      final String[] f = naval[2].split(";", -1);
      if (f.length > 2) for (String t : f[2].split(",")) if (Data.SPACES.containsKey(t)) target.add(t);
    }
    install();
  }

  /** The option under the pointer: the spaces it names (null clears). */
  static void hover(String[] args) {
    hover.clear();
    if (args != null) for (String a : args) if (Data.SPACES.containsKey(a) && !target.contains(a)) hover.add(a);
    repaint();
  }

  /** The coach's pick: the spaces it names, ringed green (null clears). */
  static void coach(String[] args) {
    coach.clear();
    if (args != null) for (String a : args) if (Data.SPACES.containsKey(a)) coach.add(a);
    install();
  }

  /** The spaces lit for the open step's picks (tests). */
  static Set<String> picks() { return pick; }

  static void clear() {
    coach.clear();
    from.clear();
    target.clear();
    pick.clear();
    hover.clear();
    repaint();
  }

  private static void install() {
    final Map m = Engine.map(Religion.EUROPE);
    if (m == null) return;
    if (on == null) { on = new ChoiceLights(); m.addDrawComponent(on); }
    m.repaint();
  }

  private static void repaint() {
    final Map m = Engine.map(Religion.EUROPE);
    if (m != null) m.repaint();
  }

  @Override public void draw(Graphics g, Map map) {
    if (from.isEmpty() && target.isEmpty() && hover.isEmpty() && coach.isEmpty() && pick.isEmpty()) return;
    final Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    final double z = map.getZoom() * map.getView().getGraphicsConfiguration().getDefaultTransform().getScaleX();
    for (String s : pick) if (!hover.contains(s) && !coach.contains(s)) MoveTool.ring(g2, map, Data.SPACES.get(s), MoveTool.ONE, z);
    for (String s : coach) if (!hover.contains(s)) MoveTool.ring(g2, map, Data.SPACES.get(s), COACH, z);
    for (String s : from) MoveTool.ring(g2, map, Data.SPACES.get(s), ENEMY, z);
    for (String s : target) MoveTool.ring(g2, map, Data.SPACES.get(s), MoveTool.TWO, z);
    for (String s : hover) MoveTool.ring(g2, map, Data.SPACES.get(s), MoveTool.FROM, z);
    g2.dispose();
  }

  @Override public boolean drawAboveCounters() { return true; }
}
