// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.about;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.swing.JComponent;

/**
 * The module's picture (box art, title and version; no other words) with its box covers (docs/about.md): each box
 * opens its page on the publisher's site and names itself in a tooltip; hovering any visible part of a box brings the
 * whole box to the front (its cover drawn whole, with a drop shadow and an edge) and all of it becomes the click area
 * until the pointer leaves it. For the About window and the Start Screen alike (Mark, 2026-12-13).
 */
public final class Picture extends JComponent {
  private static final long serialVersionUID = 1L;

  private final transient BufferedImage image;
  private final transient List<Box> boxes;
  private final double scale;
  private int up = -1;

  /**
   * @param image the picture
   * @param boxes its box covers, front-most first (may be empty)
   * @param maxW the widest it may be shown (scaled down to fit, never up)
   * @param maxH the highest it may be shown
   */
  public Picture(BufferedImage image, List<Box> boxes, int maxW, int maxH) {
    this.image = image;
    this.boxes = boxes == null ? List.of() : new ArrayList<>(boxes);
    final int w = Math.max(1, image.getWidth()), h = Math.max(1, image.getHeight());
    this.scale = Math.min(1.0, Math.min((double) maxW / w, (double) maxH / h));
    final Dimension d = new Dimension((int) Math.round(w * scale), (int) Math.round(h * scale));
    setPreferredSize(d);
    setMinimumSize(d);
    setMaximumSize(d);
    final MouseAdapter m = new MouseAdapter() {
      @Override public void mouseMoved(MouseEvent e) { hover(toPicture(e.getX(), e.getY())); }
      @Override public void mouseExited(MouseEvent e) { hover(null); }
      @Override public void mouseClicked(MouseEvent e) {
        final Box b = at(toPicture(e.getX(), e.getY()));
        if (b != null && b.url != null) VASSAL.tools.BrowserSupport.openURL(b.url);
      }
    };
    addMouseListener(m);
    addMouseMotionListener(m);
  }

  /** The point of the picture's own pixels under (x, y) of this component. */
  Point2D.Double toPicture(int x, int y) {
    final double ox = (getWidth() - image.getWidth() * scale) / 2, oy = (getHeight() - image.getHeight() * scale) / 2;
    return new Point2D.Double((x - ox) / scale, (y - oy) / scale);
  }

  /** The pointer moved to p (picture pixels; null: it left): lifts the box under it, sets the hand and tooltip. */
  void hover(Point2D p) {
    int now = -1;
    if (p != null && up >= 0 && boxes.get(up).full != null && boxes.get(up).full.contains(p)) now = up;   // stays up on any of it
    else if (p != null) {
      for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).area.contains(p)) { now = i; break; }
    }
    if (now >= 0 && boxes.get(now).cover == null) now = -1;
    if (now != up) { up = now; repaint(); }
    final Box b = at(p);
    setCursor(Cursor.getPredefinedCursor(b != null && b.url != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    final String t = b == null ? null : b.tip;
    if (!Objects.equals(t, getToolTipText())) setToolTipText(t);
  }

  /** The box a click at p opens: the lifted box anywhere on it, else the front-most box whose visible part is there. */
  Box at(Point2D p) {
    if (p == null) return null;
    if (up >= 0 && boxes.get(up).full != null && boxes.get(up).full.contains(p)) return boxes.get(up);
    for (final Box b : boxes) if (b.area.contains(p)) return b;
    return null;
  }

  /** The box lifted now, or null (for the tests). */
  Box lifted() { return up < 0 ? null : boxes.get(up); }

  @Override protected void paintComponent(Graphics g0) {
    final Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.translate((getWidth() - image.getWidth() * scale) / 2, (getHeight() - image.getHeight() * scale) / 2);
      g.scale(scale, scale);
      g.drawImage(image, 0, 0, null);
      if (up < 0) return;
      final Box l = boxes.get(up);
      g.rotate(Math.toRadians(l.deg), l.cx, l.cy);
      final int bx = (int) Math.round(l.cx - l.w / 2), by = (int) Math.round(l.cy - l.h / 2);
      final int bw = (int) Math.round(l.w), bh = (int) Math.round(l.h);
      for (int s = 8; s > 0; s -= 2) {   // a soft drop shadow
        g.setColor(new Color(0, 0, 0, 22));
        g.fillRoundRect(bx - s + 4, by - s + 6, bw + 2 * s, bh + 2 * s, 2 * s, 2 * s);
      }
      g.drawImage(l.cover, bx, by, bw, bh, null);
      g.setColor(new Color(0, 0, 0, 120));
      g.drawRect(bx, by, bw - 1, bh - 1);
    }
    finally {
      g.dispose();
    }
  }
}
