// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.build.module.map.Drawable;
import VASSAL.build.module.map.ImageSaver;
import VASSAL.build.module.map.Zoomer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.List;

/**
 * The map's own buttons down its right edge, as in Waterloo 200 and the C&C UE modules (Mark, 2026-12-12: "the map
 * coding and buttons used in Waterloo 200/CCUE are preferable"): zoom in, zoom out, the whole map, and a picture of the
 * map (Vassal's Save Image), and a comment on the game for the test report (Mark, 2026-12-12). Painted on the map in window coordinates, well spaced; a pointer resting on one names it.
 * The maps' toolbar zoom and Save Image buttons are taken away.
 */
final class MapButtons extends MouseAdapter implements Drawable {
  static final int ZOOM_IN = 0, ZOOM_OUT = 1, FIT = 2, PHOTO = 3, COMMENT = 4;
  static final String[] TIPS = {"Zoom in", "Zoom out", "The whole map", "Save a picture of the map",
                                "Comment on the game (goes in the log, for the test report)"};
  static final Color FACE = new Color(255, 250, 235, 215), EDGE = new Color(0x8c7a52), INK = new Color(0x2a1d0a);
  static final int SIZE = 30, STEP = 38, MARGIN = 10;

  private static final List<MapButtons> ALL = new ArrayList<>();

  private final Map map;
  private final Zoomer zoomer;
  private final ImageSaver saver;
  private final int[] ids;   // the buttons shown, top to bottom
  private int hover = -1;

  private MapButtons(Map map, Zoomer zoomer, ImageSaver saver) {
    this.map = map;
    this.zoomer = zoomer;
    this.saver = saver;
    this.ids = saver != null ? new int[] {ZOOM_IN, ZOOM_OUT, FIT, PHOTO, COMMENT} : new int[] {ZOOM_IN, ZOOM_OUT, FIT, COMMENT};
  }

  /** On every map with a Zoomer: the painted buttons in place of the toolbar ones. */
  private static Recap.Rings rings;

  static void install() {
    if (!ALL.isEmpty()) return;
    final Map eu = Engine.map(Religion.EUROPE);
    if (eu != null && rings == null) { rings = new Recap.Rings(); eu.addDrawComponent(rings); }
    for (Map m : Map.getMapList()) {
      final List<Zoomer> zs = m.getComponentsOf(Zoomer.class);
      if (zs.isEmpty()) continue;
      final List<ImageSaver> is = m.getComponentsOf(ImageSaver.class);
      final MapButtons b = new MapButtons(m, zs.get(0), is.isEmpty() ? null : is.get(0));
      ALL.add(b);
      m.addDrawComponent(b);
      // first in line, so a press on a button is consumed before the map's own handling sees it
      final java.awt.Component v = m.getView();
      final java.awt.event.MouseListener[] old = v.getMouseListeners();
      for (java.awt.event.MouseListener l : old) v.removeMouseListener(l);
      v.addMouseListener(b);
      for (java.awt.event.MouseListener l : old) v.addMouseListener(l);
      v.addMouseMotionListener(b);
      b.hideToolbarButtons();
    }
  }

  static void uninstall() {
    final Map eu = Engine.map(Religion.EUROPE);
    if (eu != null && rings != null) eu.removeDrawComponent(rings);
    rings = null;
    for (MapButtons b : ALL) {
      b.map.removeDrawComponent(b);
      b.map.getView().removeMouseListener(b);
      b.map.getView().removeMouseMotionListener(b);
    }
    ALL.clear();
  }

  private void hideToolbarButtons() {
    for (String f : new String[] {"zoomInButton", "zoomOutButton", "zoomPickButton"}) hide(Zoomer.class, zoomer, f);
    if (saver != null) hide(ImageSaver.class, saver, "launch");
    map.getToolBar().revalidate();
  }

  private static void hide(Class<?> c, Object o, String field) {
    try {
      final java.lang.reflect.Field fd = c.getDeclaredField(field);
      fd.setAccessible(true);
      final Object b = fd.get(o);
      if (b instanceof java.awt.Component) ((java.awt.Component) b).setVisible(false);
    }
    catch (ReflectiveOperationException | RuntimeException e) { /* the toolbar button stays */ }
  }

  private Rectangle at(int i) {
    final Rectangle v = map.getView().getVisibleRect();
    return new Rectangle(v.x + v.width - SIZE - MARGIN, v.y + MARGIN + i * STEP, SIZE, SIZE);
  }

  private int hit(Point p) {
    for (int i = 0; i < ids.length; i++) if (at(i).contains(p)) return i;
    return -1;
  }

  @Override public void mouseMoved(MouseEvent e) { setHover(hit(e.getPoint())); }
  @Override public void mouseExited(MouseEvent e) { setHover(-1); }

  private void setHover(int h) { if (h != hover) { hover = h; map.getView().repaint(); } }

  private boolean pressed;

  @Override
  public void mousePressed(MouseEvent e) {
    pressed = false;
    if (e.getButton() != MouseEvent.BUTTON1) return;
    final int i = hit(e.getPoint());
    if (i < 0) return;
    pressed = true;
    e.consume();
    switch (ids[i]) {
      case ZOOM_IN: zoomer.zoomIn(); break;
      case ZOOM_OUT: zoomer.zoomOut(); break;
      case FIT: fit(); break;
      case PHOTO: if (saver != null) saver.writeMapAsImage(); break;
      case COMMENT: setHover(-1); comment(); break;
      default: break;
    }
  }

  @Override public void mouseReleased(MouseEvent e) { if (pressed) { e.consume(); pressed = false; } }
  @Override public void mouseClicked(MouseEvent e) { if (hit(e.getPoint()) >= 0) e.consume(); }

  /**
   * A comment on the game for the test report, as Waterloo 200's map button: a "#comment" line in everyone's log with
   * the player's name, the turn and the phase or impulse.
   */
  static void comment() {
    final GameModule gm = GameModule.getGameModule();
    final String text = javax.swing.JOptionPane.showInputDialog(gm.getPlayerWindow(),
        "Your comment on the game so far (a bug, the rules, the display, an idea).\nIt goes in the log for everyone, marked #comment.",
        "Comment on the game", javax.swing.JOptionPane.PLAIN_MESSAGE);
    if (text == null || text.trim().isEmpty()) return;
    final String imp = Engine.prop("Impulse");
    final String when = "Turn " + Engine.turn() + ", " + Engine.phase() + (imp.isEmpty() ? "" : ", " + imp + " impulse");
    final VASSAL.command.Command c = new VASSAL.build.module.Chatter.DisplayText(gm.getChatter(),
        "#comment (" + gm.getPrefs().getValue(GameModule.REAL_NAME) + ", " + when + "): " + text.trim());
    c.execute();
    gm.sendAndLog(c);
  }

  /** The whole map in the window. */
  private void fit() {
    final java.awt.Dimension size = map.mapSize();
    final Rectangle v = map.getView().getVisibleRect();
    if (size.width <= 0 || size.height <= 0) return;
    zoomer.setZoomFactor(Math.min(v.width / (double) size.width, v.height / (double) size.height));
  }

  @Override public boolean drawAboveCounters() { return true; }

  @Override
  public void draw(Graphics g0, Map m) {
    if (GameModule.getGameModule() == null) return;
    final Graphics2D g = (Graphics2D) g0.create();
    try {
      final double os = g.getDeviceConfiguration().getDefaultTransform().getScaleX();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      final AffineTransform t = g.getTransform();   // drawn in window pixels, as Waterloo 200's map buttons
      t.scale(os, os);
      g.setTransform(t);
      for (int i = 0; i < ids.length; i++) {
        final Rectangle r = at(i);
        g.setColor(FACE);
        g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
        g.setColor(i == hover ? new Color(0xb0402a) : EDGE);
        g.setStroke(new BasicStroke(i == hover ? 2.2f : 1.5f));
        g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
        icon(g, ids[i], r);
      }
      if (hover >= 0 && hover < ids.length) tip(g, at(hover), TIPS[ids[hover]]);
    }
    finally { g.dispose(); }
  }

  private static void icon(Graphics2D g, int i, Rectangle r) {
    g.setColor(INK);
    if (i == COMMENT) {   // a speech bubble with lines of writing, as Waterloo 200's
      g.setStroke(new BasicStroke(1.6f));
      final int x = r.x + 6, y = r.y + 7, w = 18, h = 12;
      g.drawRoundRect(x, y, w, h, 5, 5);
      g.drawLine(x + 4, y + h, x + 3, y + h + 5);
      g.drawLine(x + 3, y + h + 5, x + 9, y + h);
      g.setStroke(new BasicStroke(1.2f));
      g.drawLine(x + 4, y + 4, x + w - 4, y + 4);
      g.drawLine(x + 4, y + 8, x + w - 7, y + 8);
      return;
    }
    if (i == PHOTO) {   // a camera
      g.setStroke(new BasicStroke(1.6f));
      g.drawRoundRect(r.x + 6, r.y + 10, 18, 12, 3, 3);
      g.drawRect(r.x + 11, r.y + 7, 7, 3);
      g.drawOval(r.x + 11, r.y + 12, 8, 8);
      return;
    }
    final String s = i == ZOOM_IN ? "+" : i == ZOOM_OUT ? "−" : "⤢";
    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, i == FIT ? 16 : 20));
    final FontMetrics fm = g.getFontMetrics();
    g.drawString(s, r.x + (r.width - fm.stringWidth(s)) / 2, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
  }

  /** The button's name, to its left. */
  private static void tip(Graphics2D g, Rectangle r, String text) {
    g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
    final FontMetrics fm = g.getFontMetrics();
    final int w = fm.stringWidth(text) + 14, h = fm.getHeight() + 8;
    final int x = r.x - w - 6, y = r.y + (r.height - h) / 2;
    g.setColor(new Color(250, 246, 232, 240));
    g.fillRoundRect(x, y, w, h, 8, 8);
    g.setColor(EDGE);
    g.setStroke(new BasicStroke(1f));
    g.drawRoundRect(x, y, w, h, 8, 8);
    g.setColor(INK);
    g.drawString(text, x + 7, y + 4 + fm.getAscent());
  }
}
