// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.ui;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import VASSAL.build.module.Map;

/**
 * Hand windows the player places and sizes freely (Mark, 2026-12-18: "flexible hand window positioning and sizing"; from
 * the C&amp;C UE modules' hand window and ScreenLayouts): a player hand or other private map in a window of its own opens
 * fitted to its contents the first time (never larger than most of the screen), may be moved and resized at will, and
 * opens again where and at the size the player left it, kept for each arrangement of screens (a laptop alone, the
 * laptop with a monitor), so plugging in a monitor brings back the layout used with it. Always kept on a screen.
 * Kept on this computer (java.util.prefs, node {@code <prefix>/handWindows}), never in the game's saves.
 * <pre>
 *   vbase.ui.HandWindows.manage(hand, "waterloo200");   // for each PlayerHand or PrivateMap with its own window
 * </pre>
 */
public final class HandWindows {
  private HandWindows() { }

  /** The most of the screen's usable area a first-time window takes. */
  static final double FIRST_MAX = 0.8;

  /** The screens now, by size: "1440x900", or "1440x900+2560x1440" with a monitor. */
  static String screens() {
    if (GraphicsEnvironment.isHeadless()) return "headless";
    final List<String> l = new ArrayList<>();
    for (final GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
      final Rectangle b = d.getDefaultConfiguration().getBounds();
      l.add(b.width + "x" + b.height);
    }
    java.util.Collections.sort(l);
    return String.join("+", l);
  }

  /** The usable areas of the screens (less menu bars, docks and task bars). */
  static List<Rectangle> usable() {
    final List<Rectangle> l = new ArrayList<>();
    if (GraphicsEnvironment.isHeadless()) return l;
    for (final GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
      final GraphicsConfiguration c = d.getDefaultConfiguration();
      final Rectangle b = c.getBounds();
      final Insets i = Toolkit.getDefaultToolkit().getScreenInsets(c);
      l.add(new Rectangle(b.x + i.left, b.y + i.top, b.width - i.left - i.right, b.height - i.top - i.bottom));
    }
    return l;
  }

  /** "x,y,w,h" back to bounds, or null. */
  static Rectangle parse(String s) {
    if (s == null) return null;
    try {
      final String[] p = s.split(",");
      final Rectangle r = new Rectangle(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()), Integer.parseInt(p[3].trim()));
      return r.width > 0 && r.height > 0 ? r : null;
    } catch (RuntimeException e) { return null; }
  }

  static String format(Rectangle r) { return r.x + "," + r.y + "," + r.width + "," + r.height; }

  /**
   * Bounds kept on a screen: no larger than the screen it is mostly on (else the first), moved fully onto it. A window
   * left on a monitor that is gone comes back onto a screen there is.
   */
  static Rectangle onScreen(Rectangle r, List<Rectangle> screens) {
    if (screens.isEmpty()) return new Rectangle(r);
    Rectangle best = screens.get(0);
    long most = -1;
    for (final Rectangle s : screens) {
      final Rectangle x = s.intersection(r);
      final long a = x.isEmpty() ? 0 : (long) x.width * x.height;
      if (a > most) { most = a; best = s; }
    }
    final int w = Math.min(r.width, best.width), h = Math.min(r.height, best.height);
    final int x = Math.max(best.x, Math.min(r.x, best.x + best.width - w)), y = Math.max(best.y, Math.min(r.y, best.y + best.height - h));
    return new Rectangle(x, y, w, h);
  }

  /** A first-time size: the contents plus the window's frame, at most FIRST_MAX of the screen. */
  static Dimension firstSize(Dimension contents, Insets frame, Rectangle screen) {
    final int w = contents.width + frame.left + frame.right + 4, h = contents.height + frame.top + frame.bottom + 4;
    return new Dimension(Math.max(200, Math.min(w, (int) (screen.width * FIRST_MAX))), Math.max(120, Math.min(h, (int) (screen.height * FIRST_MAX))));
  }

  /** Manages a hand's (or private map's) own window; the game's prefix ("waterloo200") names where it is kept. */
  public static void manage(Map hand, String prefix) {
    if (hand == null) return;
    final JComponent view = hand.getView();
    manage(view, prefix, hand.getMapName(), () -> {
      final Dimension m = hand.mapSize();
      final double z = hand.getZoom();
      return new Dimension((int) Math.ceil(m.width * z), (int) Math.ceil(m.height * z));
    });
  }

  /** The same for any component in a window of its own (for the tests and for games' own hand panels). */
  public static void manage(Component contents, String prefix, String name, java.util.function.Supplier<Dimension> size) {
    final Preferences node = Preferences.userRoot().node(prefix + "/handWindows");
    final Window[] managed = { null };
    final Timer save = new Timer(500, null);
    save.setRepeats(false);
    final ComponentAdapter changed = new ComponentAdapter() {
      @Override public void componentMoved(ComponentEvent e) { save.restart(); }
      @Override public void componentResized(ComponentEvent e) { save.restart(); }
      @Override public void componentShown(ComponentEvent e) { place(managed[0], node, name, size); }
    };
    save.addActionListener(e -> {
      final Window w = managed[0];
      if (w != null && w.isShowing()) node.put(key(name), format(w.getBounds()));
    });
    final Runnable take = () -> {
      final Window w = SwingUtilities.getWindowAncestor(contents);
      if (w == null || w == managed[0] || isMain(w)) return;
      if (managed[0] != null) managed[0].removeComponentListener(changed);
      managed[0] = w;
      w.addComponentListener(changed);
      if (w.isShowing()) place(w, node, name, size);
    };
    contents.addHierarchyListener(e -> {
      if ((e.getChangeFlags() & (HierarchyEvent.PARENT_CHANGED | HierarchyEvent.SHOWING_CHANGED)) != 0) take.run();
    });
    take.run();
  }

  /** The Player's main window is Vassal's to place, not ours. */
  static boolean isMain(Window w) {
    try { return w == VASSAL.build.GameModule.getGameModule().getPlayerWindow(); }
    catch (RuntimeException | LinkageError e) { return false; }
  }

  static String key(String name) {
    final String k = screens() + "|" + (name == null ? "" : name);
    return k.length() > Preferences.MAX_KEY_LENGTH ? Integer.toHexString(k.hashCode()) : k;
  }

  /** Puts the window where it was left with these screens, else fits it to its contents on the screen it is on. */
  static void place(Window w, Preferences node, String name, java.util.function.Supplier<Dimension> size) {
    if (w == null) return;
    final List<Rectangle> screens = usable();
    final Rectangle kept = parse(node.get(key(name), null));
    if (kept != null) {
      w.setBounds(onScreen(kept, screens));
      return;
    }
    final Rectangle here = screens.isEmpty() ? new Rectangle(0, 0, 1440, 900) : onScreen(w.getBounds(), screens);
    Rectangle screen = screens.isEmpty() ? here : screens.get(0);
    for (final Rectangle s : screens) if (s.intersects(here)) { screen = s; break; }
    Dimension c;
    try { c = size.get(); } catch (RuntimeException e) { c = null; }
    if (c == null || c.width <= 0 || c.height <= 0) return;
    final Dimension d = firstSize(c, w.getInsets(), screen);
    w.setBounds(onScreen(new Rectangle(w.getX(), w.getY(), d.width, d.height), screens));
  }
}
