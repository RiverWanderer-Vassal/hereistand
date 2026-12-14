// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
/*
 * Here I Stand module. Game code under the Fan Module Source Licence 1.0; see LICENSE.
 */
package hereistand;

import VASSAL.build.module.Map;
import VASSAL.build.module.map.Drawable;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;

/**
 * The ruler a Mandatory Event brought in, shown over the printed ruler on the power cards (3.3; Scenario Book 1532:
 * "place card #10 over the picture of Leo X"). Mark, 2026-12-14: Leo X still showed on Turn 4 after Clement VII.
 */
final class RulerCards implements Drawable {
  private static final String[][] ZONES = {
    {"Ottoman", "Ottoman Ruler"}, {"Hapsburg", "Hapsburg Ruler"}, {"England", "English Ruler"},
    {"France", "French Ruler"}, {"Papacy", "Pope"}, {"Protestant", "Protestant Ruler"}};
  private static final int W = 374, H = 524;

  /** The card that brought this power's ruler in, or 0 for the printed one. */
  static int card(String power) {
    final String r = Engine.prop("Ruler " + power);
    if (r.isEmpty()) return 0;
    for (Data.Card c : Data.CARDS.values()) if (!c.twoPlayer && c.title.equals(c.number + " " + r)) return c.number;
    return 0;
  }

  @Override public void draw(Graphics g, Map map) {
    if (Engine.prop("ScenarioKey").isEmpty()) return;
    final Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    final double os = map.getView().getGraphicsConfiguration().getDefaultTransform().getScaleX();
    for (String[] z : ZONES) {
      final int n = card(z[0]);
      if (n == 0) continue;
      final int[] at = Setup.region("Power Cards", z[1] + ": Ruler");
      if (at == null) continue;
      final Image im = image(n);
      if (im == null) continue;
      final Rectangle d = map.mapToDrawing(new Rectangle(at[0] - W / 2, at[1] - H / 2, W, H), os);
      g2.drawImage(im, d.x, d.y, d.width, d.height, null);
    }
    g2.dispose();
  }

  private static Image image(int n) {
    try { return VASSAL.tools.imageop.Op.load(String.format("HIS-%03d.svg", n)).getImage(); }
    catch (RuntimeException e) { return null; }
  }

  @Override public boolean drawAboveCounters() { return false; }
}
