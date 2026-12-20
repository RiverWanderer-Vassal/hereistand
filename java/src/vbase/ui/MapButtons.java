// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JRootPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;

import VASSAL.build.module.Map;

/**
 * The "Vassal+" map buttons (Mark, 2026-12-18: "use the standard Vassal+ map options (buttons top right of map)"; from
 * the C&amp;C UE modules' ccue.ui.BoardButtons): small rounded buttons at the top right of a map's visible area, which stay
 * there as the map scrolls: zoom in, zoom out, the whole map, and optionally a comment on the game (a test report
 * note). They float over the map in the window's layered pane, so a click on them never reaches the map's pieces.
 * <pre>
 *   vbase.ui.MapButtons.add(map, null);                     // zoom in, zoom out, whole map
 *   vbase.ui.MapButtons.add(map, () -> MyGame.comment());   // and a comment button
 * </pre>
 * Call once the map's window is built (the Player's main map: from the game's setup or a GameComponent).
 */
public final class MapButtons extends JComponent {
  private static final long serialVersionUID = 1L;

  /** The buttons, top to bottom. */
  public static final int ZOOM_IN = 0, ZOOM_OUT = 1, WHOLE = 2, COMMENT = 3;
  static final int SIZE = 30, GAP = 6, MARGIN = 10;
  static final Color FACE = new Color(250, 248, 240, 225), EDGE = new Color(70, 70, 70, 200), INK = new Color(40, 40, 40),
    HOVER = new Color(255, 255, 255, 245);
  static final String[] TIPS = { "Zoom in", "Zoom out", "Show the whole map", "Comment on this moment (for the test report)" };

  /** What the buttons do (a Vassal map's own, or a test's). */
  public interface Actions {
    void zoomIn();
    void zoomOut();
    void whole();
  }

  private final transient Actions actions;
  private final transient Runnable comment;
  private int hover = -1;

  MapButtons(Actions actions, Runnable comment) {
    this.actions = actions;
    this.comment = comment;
    setOpaque(false);
    setName("mapButtons");
    final MouseAdapter m = new MouseAdapter() {
      @Override public void mouseMoved(MouseEvent e) { setHover(hit(e.getPoint())); }
      @Override public void mouseExited(MouseEvent e) { setHover(-1); }
      @Override public void mouseClicked(MouseEvent e) { press(hit(e.getPoint())); }
    };
    addMouseListener(m);
    addMouseMotionListener(m);
    final Dimension d = new Dimension(SIZE, count() * SIZE + (count() - 1) * GAP);
    setSize(d);
    setPreferredSize(d);
  }

  /** How many buttons: three, or four with the comment. */
  int count() { return comment == null ? 3 : 4; }

  /** Button i's place in this component. */
  static Rectangle at(int i) { return new Rectangle(0, i * (SIZE + GAP), SIZE, SIZE); }

  /** The button at p, or -1. */
  int hit(Point p) {
    for (int i = 0; i < count(); i++) if (at(i).contains(p)) return i;
    return -1;
  }

  void setHover(int i) {
    if (i == hover) return;
    hover = i;
    setCursor(Cursor.getPredefinedCursor(i >= 0 ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    setToolTipText(i >= 0 ? TIPS[i] : null);
    repaint();
  }

  /** Does button i's job. */
  void press(int i) {
    try {
      if (i == ZOOM_IN) actions.zoomIn();
      else if (i == ZOOM_OUT) actions.zoomOut();
      else if (i == WHOLE) actions.whole();
      else if (i == COMMENT && comment != null) comment.run();
    } catch (RuntimeException e) { /* a convenience: never an error for the player */ }
  }

  /** Where the buttons go: the top right of the viewport, in the layered pane's coordinates. */
  static Point place(Rectangle viewport, int width) {
    return new Point(viewport.x + viewport.width - width - MARGIN, viewport.y + MARGIN);
  }

  @Override protected void paintComponent(Graphics g0) {
    final Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      for (int i = 0; i < count(); i++) {
        final Rectangle r = at(i);
        g.setColor(i == hover ? HOVER : FACE);
        g.fillRoundRect(r.x, r.y, r.width - 1, r.height - 1, 8, 8);
        g.setColor(EDGE);
        g.setStroke(new BasicStroke(1.5f));
        g.drawRoundRect(r.x, r.y, r.width - 1, r.height - 1, 8, 8);
        g.setColor(INK);
        if (i == WHOLE) wholeIcon(g, r);
        else if (i == COMMENT) commentIcon(g, r);
        else {
          final String t = i == ZOOM_IN ? "+" : "\u2212";
          g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
          final FontMetrics fm = g.getFontMetrics();
          g.drawString(t, r.x + (r.width - fm.stringWidth(t)) / 2, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
        }
      }
    }
    finally {
      g.dispose();
    }
  }

  /** Four corner marks: the whole map. */
  static void wholeIcon(Graphics2D g, Rectangle r) {
    g.setStroke(new BasicStroke(2f));
    final int a = r.x + 8, b = r.y + 8, c = r.x + r.width - 9, d = r.y + r.height - 9, k = 5;
    g.drawLine(a, b, a + k, b); g.drawLine(a, b, a, b + k);
    g.drawLine(c, b, c - k, b); g.drawLine(c, b, c, b + k);
    g.drawLine(a, d, a + k, d); g.drawLine(a, d, a, d - k);
    g.drawLine(c, d, c - k, d); g.drawLine(c, d, c, d - k);
  }

  /** A speech bubble with lines of writing. */
  static void commentIcon(Graphics2D g, Rectangle r) {
    g.setStroke(new BasicStroke(1.6f));
    final int x = r.x + 6, y = r.y + 7, w = 18, h = 12;
    g.drawRoundRect(x, y, w, h, 5, 5);
    g.drawLine(x + 4, y + h, x + 3, y + h + 5);
    g.drawLine(x + 3, y + h + 5, x + 9, y + h);
    g.setStroke(new BasicStroke(1.2f));
    g.drawLine(x + 4, y + 4, x + w - 4, y + 4);
    g.drawLine(x + 4, y + 8, x + w - 7, y + 8);
  }

  // ------------------------------------------------------------------ attaching

  /** Adds the buttons to a Vassal map. comment: the comment button's action, or null for none. Returns them, or null. */
  public static MapButtons add(Map map, Runnable comment) {
    if (map == null) return null;
    final JComponent view = map.getView();
    final Actions a = new Actions() {
      @Override public void zoomIn() { if (map.getZoomer() != null) map.getZoomer().zoomIn(); }
      @Override public void zoomOut() { if (map.getZoomer() != null) map.getZoomer().zoomOut(); }
      @Override public void whole() { wholeMap(map); }
    };
    return attach(view, a, comment);
  }

  /** The zoom that shows all of the map in its viewport (never more than 1). */
  static double wholeZoom(Dimension viewport, Dimension map) {
    if (map.width <= 0 || map.height <= 0 || viewport.width <= 0 || viewport.height <= 0) return 1;
    return Math.min(1.0, Math.min((double) viewport.width / map.width, (double) viewport.height / map.height));
  }

  static void wholeMap(Map map) {
    final JViewport vp = viewport(map.getView());
    if (vp == null || map.getZoomer() == null) return;
    final Dimension size = map.mapSize();
    map.getZoomer().setZoomFactor(wholeZoom(vp.getExtentSize(), size));
    map.centerAt(new Point(size.width / 2, size.height / 2));
  }

  static JViewport viewport(Component c) {
    final Container p = c == null ? null : c.getParent();
    return p instanceof JViewport ? (JViewport) p : null;
  }

  /** Puts the buttons over the top right of {@code view}'s viewport, now or once it is in a window. */
  static MapButtons attach(JComponent view, Actions a, Runnable comment) {
    final MapButtons b = new MapButtons(a, comment);
    final Runnable follow = () -> {
      final JViewport vp = viewport(view);
      final JRootPane root = vp == null ? null : SwingUtilities.getRootPane(vp);
      if (root == null) return;
      final JLayeredPane lp = root.getLayeredPane();
      if (b.getParent() != lp) {
        if (b.getParent() != null) b.getParent().remove(b);
        lp.add(b, JLayeredPane.PALETTE_LAYER);
      }
      final Rectangle r = SwingUtilities.convertRectangle(vp.getParent(), vp.getBounds(), lp);
      b.setLocation(place(r, b.getWidth()));
      b.setVisible(vp.isShowing() && r.width > b.getWidth() + 2 * MARGIN && r.height > b.getHeight() + 2 * MARGIN);
      lp.repaint();
    };
    final ComponentAdapter moved = new ComponentAdapter() {
      @Override public void componentResized(ComponentEvent e) { follow.run(); }
      @Override public void componentMoved(ComponentEvent e) { follow.run(); }
      @Override public void componentShown(ComponentEvent e) { follow.run(); }
      @Override public void componentHidden(ComponentEvent e) { follow.run(); }
    };
    view.addHierarchyListener(e -> {
      if ((e.getChangeFlags() & (HierarchyEvent.PARENT_CHANGED | HierarchyEvent.SHOWING_CHANGED)) != 0) {
        final JViewport vp = viewport(view);
        if (vp != null) { vp.removeComponentListener(moved); vp.addComponentListener(moved); }
        SwingUtilities.invokeLater(follow);
      }
    });
    view.addHierarchyBoundsListener(new java.awt.event.HierarchyBoundsAdapter() {
      @Override public void ancestorMoved(HierarchyEvent e) { follow.run(); }
      @Override public void ancestorResized(HierarchyEvent e) { follow.run(); }
    });
    final JViewport vp = viewport(view);
    if (vp != null) vp.addComponentListener(moved);
    follow.run();
    return b;
  }
}
