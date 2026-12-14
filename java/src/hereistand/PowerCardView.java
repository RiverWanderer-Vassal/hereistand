// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
/*
 * Here I Stand module. Game code under the Fan Module Source Licence 1.0; see LICENSE.
 */
package hereistand;

import VASSAL.build.module.Map;
import VASSAL.build.module.map.Drawable;
import VASSAL.counters.GamePiece;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * The power's own power card, as it stands on the Power Cards map (markers and ruler included), drawn in its hand
 * window to the right of the card slots (Mark, 2026-12-14: "in my hand window - give me a image of my power card too").
 */
final class PowerCardView implements Drawable {
  /** The six cards on the Power Cards picture (3825 x 1650): three across, two down. */
  static final int CARD_W = 1275, CARD_H = 825;
  private static final String[] ORDER = {"Ottoman", "Hapsburg", "England", "France", "Papacy", "Protestant"};
  /** Where it goes in the hand window (build.py widens the hand board to fit). */
  static final int AT_X = 5100, AT_Y = 240;

  private final String power;
  private String shown = "";

  private PowerCardView(String power) { this.power = power; }

  static void install(Map hand) {
    final String pw = hand.getMapName().substring(0, hand.getMapName().length() - " hand".length());
    final PowerCardView v = new PowerCardView(pw);
    hand.addDrawComponent(v);
    new javax.swing.Timer(1000, a -> v.refresh(hand)).start();
  }

  static Rectangle source(String power) {
    for (int i = 0; i < ORDER.length; i++) {
      if (ORDER[i].equals(power)) return new Rectangle((i % 3) * CARD_W, (i / 3) * CARD_H, CARD_W, CARD_H);
    }
    return null;
  }

  /** Repaints the hand when the card's markers or ruler change. */
  private void refresh(Map hand) {
    if (!hand.getView().isShowing()) return;
    final StringBuilder sig = new StringBuilder(Engine.prop("Ruler " + power));
    final Map pc = Engine.map("Power Cards");
    final Rectangle src = source(power);
    if (pc != null && src != null) {
      for (GamePiece p : Engine.pieces(pc)) {
        if (src.contains(p.getPosition())) sig.append('|').append(Engine.name(p)).append('@').append(p.getPosition().x).append(',').append(p.getPosition().y)
                                              .append(p.getProperty("Side"));
      }
    }
    if (!sig.toString().equals(shown)) { shown = sig.toString(); hand.repaint(); }
  }

  @Override public void draw(Graphics g, Map hand) {
    final Map pc = Engine.map("Power Cards");
    final Rectangle src = source(power);
    if (pc == null || src == null) return;
    final double os = hand.getView().getGraphicsConfiguration().getDefaultTransform().getScaleX();
    paint(g, power, hand.mapToDrawing(new Rectangle(AT_X, AT_Y, CARD_W, CARD_H), os), hand.getView());
  }

  /** The power's card at this scale, for the tests (out/power-card.png). */
  static BufferedImage render(String power, double z) {
    final BufferedImage im = new BufferedImage((int) Math.round(CARD_W * z) + 1, (int) Math.round(CARD_H * z) + 1, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = im.createGraphics();
    paint(g, power, new Rectangle(0, 0, (int) Math.round(CARD_W * z), (int) Math.round(CARD_H * z)), null);
    g.dispose();
    return im;
  }

  private static void paint(Graphics g, String power, Rectangle dest, java.awt.Component obs) {
    final Map pc = Engine.map("Power Cards");
    final Rectangle src = source(power);
    if (pc == null || src == null) return;
    final double z = dest.getWidth() / CARD_W;
    final Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    final BufferedImage sheet = boardImage(pc);
    if (sheet != null) {
      final Rectangle s = src.intersection(new Rectangle(0, 0, sheet.getWidth(), sheet.getHeight()));
      g2.drawImage(sheet, dest.x, dest.y, dest.x + dest.width, dest.y + dest.height, s.x, s.y, s.x + s.width, s.y + s.height, null);
    }
    final java.util.function.UnaryOperator<Rectangle> to = r -> new Rectangle(
      (int) Math.round(dest.x + (r.x - src.x) * z), (int) Math.round(dest.y + (r.y - src.y) * z),
      (int) Math.round(r.width * z), (int) Math.round(r.height * z));
    RulerCards.drawFor(g2, power, to);
    for (GamePiece p : Engine.pieces(pc)) {
      final Point at = p.getPosition();
      if (!src.contains(at)) continue;
      p.draw(g2, (int) Math.round(dest.x + (at.x - src.x) * z), (int) Math.round(dest.y + (at.y - src.y) * z), obs, z);
    }
    g2.setColor(new java.awt.Color(40, 30, 20));
    g2.drawRect(dest.x, dest.y, dest.width, dest.height);
    g2.dispose();
  }

  /** A map's board picture (one board), whole. */
  static BufferedImage boardImage(Map m) {
    for (VASSAL.build.module.map.boardPicker.Board b : m.getBoards()) {
      final java.util.List<String> names = new java.util.ArrayList<>();
      b.addLocalImageNames(names);
      for (String n : names) {
        try {
          final Image im = VASSAL.tools.imageop.Op.load(n).getImage();
          if (im instanceof BufferedImage) return (BufferedImage) im;
        }
        catch (RuntimeException e) { /* try the next */ }
      }
    }
    return null;
  }

  @Override public boolean drawAboveCounters() { return false; }
}
