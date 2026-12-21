// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.vassalfix;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Taskbar;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;

/**
 * VASSAL FIX, TO BE REMOVED with its package (see {@link VassalFix}): the module's own icon in the Mac Dock, ported
 * from Mark's Vassal PR 15385 (its {@code VASSAL.tools.icon.ModuleIcon} and {@code VASSAL.launch.ModuleDockIcon}), so
 * that each running module can be told apart from the Module Manager and from other modules. Each module runs in its
 * own Player, which exits when the module closes, so the icon never has to be put back.
 * <p>
 * Draws a module's icon: the module's About image on a rounded tile or, for a
 * module without one, a generic tile of game pieces (cards, a counter, a pawn
 * and a die on a hex grid) in one of {@link #PALETTE}'s colours, chosen from
 * the module's name so that a module always gets the same colour. A badge
 * can be added in the bottom-right corner.
 *
 * <p>Used for the macOS Dock icon of a running module. Kept apart from that
 * so that other icons for a module, such as thumbnails stored in its files,
 * can be drawn the same way.</p>
 *
 * <p>The tile follows Apple's icon grid, leaving a transparent margin.</p>
 */
public final class ModuleIcon {

  /** The badge in the icon's bottom-right corner. */
  public enum Badge {
    /** no badge */
    NONE,
    /** the Vassal logo */
    VASSAL
  }

  // Everything is drawn in a BASE px square and scaled to the size asked for.
  private static final int BASE = 512;
  private static final int SIZE = BASE;

  // Apple's icon grid: the tile is 824 of 1024 px, corner radius 185.
  private static final double TILE_INSET = SIZE * 100.0 / 1024.0;
  private static final double TILE = SIZE - 2 * TILE_INSET;
  private static final double TILE_RADIUS = TILE * 185.0 / 824.0;

  /**
   * Tile colours for modules without an About image. Mid-dark and well
   * separated so that white cards and dice, and the blue pawn, stand out
   * on every one.
   */
  static final Color[] PALETTE = {
    new Color(0x1E7A5A), // green
    new Color(0xA83A2E), // red
    new Color(0x3F4A57), // slate
    new Color(0x5F7224), // olive
    new Color(0xC0821C), // ochre
    new Color(0x3E3F9E), // indigo
    new Color(0x1F6E80), // teal
    new Color(0x6B3D7A), // purple
    new Color(0x7A4E2D), // brown
    new Color(0x7D2449), // burgundy
  };

  private ModuleIcon() {
  }

  /** Size in pixels of the Dock icon; the Dock scales it down. */
  static final int DOCK_SIZE = 512;

  /**
   * Sets the Mac Dock icon for the module: its About picture (one that is only a copy of Vassal's splash, as many
   * older modules carry, counts as none), else the generic tile in the module's colour; Vassal's badge in the corner.
   * Does nothing where the Dock icon can't be set; never throws (a failure leaves Vassal's icon).
   */
  static void setDockIcon(String moduleName, BufferedImage about) {
    try {
      if (!Taskbar.isTaskbarSupported()) { VassalFix.log("Dock icon: Taskbar not supported"); return; }
      final Taskbar tb = Taskbar.getTaskbar();
      if (!tb.isSupported(Taskbar.Feature.ICON_IMAGE)) { VassalFix.log("Dock icon: ICON_IMAGE not supported"); return; }
      final boolean own = about != null && !isStockSplash(about);
      tb.setIconImage(render(moduleName, own ? about : null, DOCK_SIZE, Badge.VASSAL));
      VassalFix.log("Dock icon: set (" + (own ? "About picture " + about.getWidth() + "x" + about.getHeight() : "generic tile") + ")");
    }
    catch (Throwable e) {   // a decoration only; never stop a module loading over it
      VassalFix.log("Dock icon: failed: " + e);
    }
  }

  /**
   * The sizes Windows and Linux ask a window's icon for (title bar, taskbar, Alt-Tab, task switchers), at 100% to 200%
   * scaling. The system picks the nearest; giving each avoids its blurry rescale of one big picture.
   */
  static final int[] WINDOW_SIZES = {16, 20, 24, 32, 40, 48, 64, 96, 128, 256};
  /** Below this the Vassal badge is a smudge of a few pixels, so the smaller icons are drawn without it. */
  static final int WINDOW_BADGE_MIN = 32;

  /** The icons set on the module's windows (Windows, Linux), or null before {@link #setWindowIcons}. */
  private static volatile java.util.List<java.awt.Image> windowIcons;
  private static volatile boolean windowWatch;

  /**
   * Windows and Linux: the module's icon on its windows. Those systems take the taskbar's, the dock's, Alt-Tab's and
   * the title bar's icon from the window itself, not from a Dock call, so the same tile the Mac Dock shows is set on
   * the Player window and on every window the module opens after it (its own and Vassal's). Each module has its own
   * Player, so every window there is the module's. Never throws (a failure leaves Vassal's icon).
   */
  static void setWindowIcons(String moduleName, BufferedImage about) {
    try {
      if (java.awt.GraphicsEnvironment.isHeadless()) return;
      final boolean own = about != null && !isStockSplash(about);
      windowIcons = windowIcons(moduleName, own ? about : null);
      javax.swing.SwingUtilities.invokeLater(() -> {
        try {
          for (final java.awt.Window w : java.awt.Window.getWindows()) apply(w);
          if (!windowWatch) {
            windowWatch = true;
            java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
              if (e.getID() == java.awt.event.WindowEvent.WINDOW_OPENED && e.getSource() instanceof java.awt.Window) {
                apply((java.awt.Window) e.getSource());
              }
            }, java.awt.AWTEvent.WINDOW_EVENT_MASK);
          }
        }
        catch (Throwable x) { VassalFix.log("window icons: failed: " + x); }
      });
      VassalFix.log("window icons: set (" + (own ? "About picture " + about.getWidth() + "x" + about.getHeight() : "generic tile") + ")");
    }
    catch (Throwable e) {   // a decoration only; never stop a module loading over it
      VassalFix.log("window icons: failed: " + e);
    }
  }

  /** Sets the module's icons on a frame or dialog (an owned dialog shows its owner's anyway). */
  private static void apply(java.awt.Window w) {
    final java.util.List<java.awt.Image> icons = windowIcons;
    if (icons == null || !(w instanceof java.awt.Frame || w instanceof java.awt.Dialog)) return;
    if (icons.equals(w.getIconImages())) return;
    w.setIconImages(icons);
  }

  /**
   * The module's icon at each of {@link #WINDOW_SIZES}: the tile cropped to its edges (no Apple grid margin, so it fills
   * the taskbar's square as other programs' icons do), Vassal's badge from {@link #WINDOW_BADGE_MIN} up.
   */
  public static java.util.List<java.awt.Image> windowIcons(String moduleName, BufferedImage about) {
    final BufferedImage badged = tileOnly(render(moduleName, about, BASE, Badge.VASSAL));
    final BufferedImage plain = tileOnly(render(moduleName, about, BASE, Badge.NONE));
    final java.util.List<java.awt.Image> out = new java.util.ArrayList<>();
    for (final int s : WINDOW_SIZES) out.add(scale(s >= WINDOW_BADGE_MIN ? badged : plain, s));
    return java.util.Collections.unmodifiableList(out);
  }

  /** The tile from a {@link #render}ed icon at {@link #BASE}, without the Apple grid's margin. */
  static BufferedImage tileOnly(BufferedImage icon) {
    final int pad = (int) Math.round(SIZE / 128.0);   // the badge's edge and the tile's outline reach just past the tile
    final int x = (int) Math.floor(TILE_INSET) - pad;
    final int w = (int) Math.ceil(TILE) + 2 * pad;
    return icon.getSubimage(x, x, w, w);
  }

  /** Halves until near the size, then the last step: sharper than one big bicubic step. */
  static BufferedImage scale(BufferedImage src, int size) {
    BufferedImage cur = src;
    while (cur.getWidth() / 2 >= size) cur = resize(cur, cur.getWidth() / 2);
    return cur.getWidth() == size ? cur : resize(cur, size);
  }

  private static BufferedImage resize(BufferedImage src, int size) {
    final BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = out.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.drawImage(src, 0, 0, size, size, null);
    }
    finally {
      g.dispose();
    }
    return out;
  }

  /** One of Vassal's own pictures (its jar's /images/...), or null. Looked up through Vassal's own class first: the
   *  module's class loader did not find them on a Mac (cc-ue-core ModuleAbout, Vassal 3.8.2). */
  static BufferedImage vassalImage(String name) {
    final ClassLoader[] cls = { VASSAL.Info.class.getClassLoader(), Thread.currentThread().getContextClassLoader(), ModuleIcon.class.getClassLoader() };
    try (InputStream in = VASSAL.Info.class.getResourceAsStream(name)) {
      if (in != null) { final BufferedImage im = ImageIO.read(in); if (im != null) return im; }
    }
    catch (java.io.IOException | RuntimeException e) { /* next */ }
    for (final ClassLoader cl : cls) {
      if (cl == null) continue;
      try (InputStream in = cl.getResourceAsStream(name.substring(1))) {
        if (in != null) { final BufferedImage im = ImageIO.read(in); if (im != null) return im; }
      }
      catch (java.io.IOException | RuntimeException e) { /* next */ }
    }
    return null;
  }

  // The stock splash, reduced to THUMB x THUMB, loaded on first use
  private static final int THUMB = 16;
  private static int[] splashThumb;

  /**
   * @return whether the image is (a copy of) the stock Vassal splash. Compared
   * at low resolution, so resized or recompressed copies match too.
   */
  static boolean isStockSplash(BufferedImage img) {
    final int[] ref = getSplashThumb();
    if (ref == null || img.getWidth() == 0 || img.getHeight() == 0) {
      return false;
    }

    // the splash is 600x500; a copy keeps its shape
    final double aspect = (double) img.getWidth() / img.getHeight();
    if (Math.abs(aspect - 1.2) > 0.03) {
      return false;
    }

    final int[] t = thumb(img);
    long diff = 0;
    for (int i = 0; i < t.length; ++i) {
      diff += Math.abs(((t[i] >> 16) & 0xFF) - ((ref[i] >> 16) & 0xFF));
      diff += Math.abs(((t[i] >> 8) & 0xFF) - ((ref[i] >> 8) & 0xFF));
      diff += Math.abs((t[i] & 0xFF) - (ref[i] & 0xFF));
    }
    // mean difference per channel, out of 255
    return diff / (t.length * 3.0) < 12;
  }

  private static synchronized int[] getSplashThumb() {
    if (splashThumb == null) {
      final BufferedImage splash = vassalImage("/images/Splash.png");
      splashThumb = splash == null ? new int[0] : thumb(splash);
    }
    return splashThumb.length == 0 ? null : splashThumb;
  }

  /** Averages the image down to THUMB x THUMB opaque RGB pixels. */
  private static int[] thumb(BufferedImage img) {
    final int w = img.getWidth();
    final int h = img.getHeight();
    final int[] px = img.getRGB(0, 0, w, h, null, 0, w);
    final long[] sum = new long[THUMB * THUMB * 3];
    final long[] count = new long[THUMB * THUMB];
    for (int y = 0; y < h; ++y) {
      final int ty = y * THUMB / h;
      for (int x = 0; x < w; ++x) {
        final int c = ty * THUMB + x * THUMB / w;
        final int p = px[y * w + x];
        sum[3 * c] += (p >> 16) & 0xFF;
        sum[3 * c + 1] += (p >> 8) & 0xFF;
        sum[3 * c + 2] += p & 0xFF;
        ++count[c];
      }
    }
    final int[] out = new int[THUMB * THUMB];
    for (int c = 0; c < out.length; ++c) {
      final long n = Math.max(1, count[c]);
      out[c] = (int) (sum[3 * c] / n) << 16 | (int) (sum[3 * c + 1] / n) << 8 | (int) (sum[3 * c + 2] / n);
    }
    return out;
  }

  /**
   * @param moduleName the module's name, which picks the tile colour when
   *                   there is no About image
   * @param aboutImage the module's About image, or null
   * @param size       width and height of the icon in pixels
   * @param badge      the corner badge
   * @return a square icon with a transparent margin around the tile
   */
  public static BufferedImage render(String moduleName, BufferedImage aboutImage, int size, Badge badge) {
    final BufferedImage icon = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = icon.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

      // all drawing is vector, so it scales cleanly to any size
      g.scale((double) size / BASE, (double) size / BASE);

      final Shape tile;
      if (aboutImage != null && aspect(aboutImage) > CROP_ASPECT) {
        // a picture too wide or tall to crop stands on its own, with clear space round it (Mark, 2026-12-21:
        // "transparent backgrounds please"; was very light grey, before that a darkened blur of itself)
        final double fit = Math.min(TILE / aboutImage.getWidth(), TILE / aboutImage.getHeight());
        final double w = aboutImage.getWidth() * fit, h = aboutImage.getHeight() * fit;
        final double r = PICTURE_RADIUS * Math.min(w, h) / TILE;
        tile = new RoundRectangle2D.Double(TILE_INSET + (TILE - w) / 2, TILE_INSET + (TILE - h) / 2, w, h, 2 * r, 2 * r);
        drawShadow(g, (RoundRectangle2D) tile);
        final Shape oldClip = g.getClip();
        g.clip(tile);
        drawCentred(g, aboutImage, w, h);
        g.setClip(oldClip);
      }
      else {
        tile = new RoundRectangle2D.Double(TILE_INSET, TILE_INSET, TILE, TILE, 2 * TILE_RADIUS, 2 * TILE_RADIUS);
        drawShadow(g, (RoundRectangle2D) tile);
        final Shape oldClip = g.getClip();
        g.clip(tile);
        if (aboutImage != null) {
          // a nearly square picture fills the tile, cropped a little; its own transparency is kept
          final double fill = Math.max(TILE / aboutImage.getWidth(), TILE / aboutImage.getHeight());
          drawCentred(g, aboutImage, aboutImage.getWidth() * fill, aboutImage.getHeight() * fill);
        }
        else {
          drawTropes(g, colourFor(moduleName));
        }
        g.setClip(oldClip);
      }

      g.setColor(new Color(0, 0, 0, 60));
      g.setStroke(new BasicStroke((float) (SIZE / 256.0)));
      g.draw(tile);

      if (badge == Badge.VASSAL) {
        drawBadge(g, tile.getBounds2D());
      }
    }
    finally {
      g.dispose();
    }
    return icon;
  }

  /**
   * @return the tile colour for a module name; the same name always gives
   * the same colour, on every system
   */
  static Color colourFor(String moduleName) {
    final String name = moduleName == null ? "" : moduleName.trim();
    // String.hashCode() is fixed by the Java spec, so this is stable
    return PALETTE[Math.floorMod(name.hashCode(), PALETTE.length)];
  }

  private static void drawShadow(Graphics2D g, RoundRectangle2D shape) {
    // a soft shadow under the tile, as other Dock icons have
    final double off = SIZE / 100.0;
    for (int i = 6; i >= 1; --i) {
      final double grow = i * SIZE / 256.0;
      g.setColor(new Color(0, 0, 0, 7));
      g.fill(new RoundRectangle2D.Double(
        shape.getX() - grow, shape.getY() - grow + off,
        shape.getWidth() + 2 * grow, shape.getHeight() + 2 * grow,
        shape.getArcWidth() + 2 * grow, shape.getArcHeight() + 2 * grow));
    }
  }

  /**
   * Pictures at least this close to square fill the tile, cropped a little at the edges. Any other is shown whole,
   * fitted to the tile's width or height, on its own with clear space round it, so a box cover's title is never cut
   * (Waterloo 200's 525 x 371 cover read "ATERLOO 20" when cropped; Mark, 2026-12-08, took it for a corrupt picture).
   */
  static final double CROP_ASPECT = 1.15;

  /** Corner radius of a picture shown whole, for its shorter side the tile's size; smaller than the tile's. */
  private static final double PICTURE_RADIUS = TILE * 60.0 / 824.0;

  private static double aspect(BufferedImage img) {
    final double iw = img.getWidth(), ih = img.getHeight();
    return Math.max(iw / ih, ih / iw);
  }

  private static void drawCentred(Graphics2D g, BufferedImage img, double w, double h) {
    final double x = TILE_INSET + (TILE - w) / 2;
    final double y = TILE_INSET + (TILE - h) / 2;
    g.drawImage(img, (int) Math.round(x), (int) Math.round(y), (int) Math.round(w), (int) Math.round(h), null);
  }

  //
  // The generic tile. Coordinates are fractions of the tile's size.
  //

  private static double tx(double f) {
    return TILE_INSET + f * TILE;
  }

  private static double ts(double f) {
    return f * TILE;
  }

  private static void drawTropes(Graphics2D g, Color base) {
    // background: the module's colour, lighter at the top
    g.setPaint(new GradientPaint(
      0, (float) TILE_INSET, brighter(base, 0.12),
      0, (float) (TILE_INSET + TILE), darker(base, 0.18)));
    g.fillRect(0, 0, SIZE, SIZE);

    drawHexGrid(g);

    final AffineTransform saved = g.getTransform();

    // the back card, fanned out to the left
    g.rotate(Math.toRadians(-9), tx(0.33), tx(0.52));
    drawCard(g, tx(0.12), tx(0.08), false);
    g.setTransform(saved);

    // the front card, the King of Diamonds
    g.rotate(Math.toRadians(-4), tx(0.40), tx(0.52));
    drawCard(g, tx(0.22), tx(0.06), true);
    g.setTransform(saved);

    // the counter
    g.rotate(Math.toRadians(-6), tx(0.70), tx(0.27));
    drawCounter(g, tx(0.535), tx(0.105), ts(0.33));
    g.setTransform(saved);

    drawPawn(g, tx(0.305), tx(0.52));

    // the die
    g.rotate(Math.toRadians(14), tx(0.575), tx(0.665));
    drawDie(g, tx(0.575), tx(0.665), ts(0.25));
    g.setTransform(saved);
  }

  private static void drawHexGrid(Graphics2D g) {
    // flat-topped hexes
    final double r = ts(0.085);
    final double w = 1.5 * r;
    final double h = Math.sqrt(3) * r;

    final Path2D grid = new Path2D.Double();
    for (int col = -1; col * w < SIZE + r; ++col) {
      final double cx = TILE_INSET + col * w;
      final double yoff = (col & 1) == 0 ? 0 : h / 2;
      for (int row = -1; row * h < SIZE + h; ++row) {
        final double cy = TILE_INSET + row * h + yoff;
        for (int i = 0; i < 6; ++i) {
          final double a = Math.toRadians(60 * i);
          final double x = cx + r * Math.cos(a);
          final double y = cy + r * Math.sin(a);
          if (i == 0) {
            grid.moveTo(x, y);
          }
          else {
            grid.lineTo(x, y);
          }
        }
        grid.closePath();
      }
    }

    g.setColor(new Color(255, 255, 255, 60));
    g.setStroke(new BasicStroke((float) (SIZE / 256.0)));
    g.draw(grid);
  }

  private static void dropShadow(Graphics2D g, Shape s) {
    final AffineTransform saved = g.getTransform();
    g.translate(SIZE / 170.0, SIZE / 110.0);
    g.setColor(new Color(0, 0, 0, 70));
    g.fill(s);
    g.setTransform(saved);
  }

  private static void drawCard(Graphics2D g, double x, double y, boolean face) {
    final double w = ts(0.33);
    final double h = ts(0.46);
    final Shape card = new RoundRectangle2D.Double(x, y, w, h, ts(0.05), ts(0.05));

    dropShadow(g, card);
    g.setColor(new Color(0xFAF8F2));
    g.fill(card);
    g.setColor(new Color(0x9A968C));
    g.setStroke(new BasicStroke((float) (SIZE / 300.0)));
    g.draw(card);

    if (!face) {
      // only the corner pip of the back card shows
      drawDiamond(g, x + ts(0.04), y + ts(0.05), ts(0.022), new Color(0xC8102E));
      return;
    }

    g.setColor(Color.BLACK);
    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.round(ts(0.085))));
    g.drawString("K", (float) (x + ts(0.025)), (float) (y + ts(0.09)));

    drawDiamond(g, x + w / 2, y + h / 2, ts(0.07), Color.BLACK);
  }

  private static void drawDiamond(Graphics2D g, double cx, double cy, double r, Color c) {
    final Path2D d = new Path2D.Double();
    d.moveTo(cx, cy - r * 1.3);
    d.lineTo(cx + r, cy);
    d.lineTo(cx, cy + r * 1.3);
    d.lineTo(cx - r, cy);
    d.closePath();
    g.setColor(c);
    g.fill(d);
  }

  private static void drawCounter(Graphics2D g, double x, double y, double s) {
    final Shape counter = new RoundRectangle2D.Double(x, y, s, s, s * 0.08, s * 0.08);
    dropShadow(g, counter);
    g.setColor(new Color(0x93A86A));
    g.fill(counter);
    g.setColor(new Color(0x2F3A1F));
    g.setStroke(new BasicStroke((float) (s * 0.025)));
    g.draw(counter);

    // the NATO infantry symbol
    final double bw = s * 0.56;
    final double bh = s * 0.32;
    final double bx = x + (s - bw) / 2;
    final double by = y + s * 0.17;
    final Path2D sym = new Path2D.Double();
    sym.append(new Rectangle2D.Double(bx, by, bw, bh), false);
    sym.moveTo(bx, by);
    sym.lineTo(bx + bw, by + bh);
    sym.moveTo(bx + bw, by);
    sym.lineTo(bx, by + bh);
    g.setStroke(new BasicStroke((float) (s * 0.035)));
    g.draw(sym);

    // combat factors
    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.round(s * 0.2)));
    final String factors = "4-4-6";
    final FontMetrics fm = g.getFontMetrics();
    g.drawString(factors,
      (float) (x + (s - fm.stringWidth(factors)) / 2), (float) (y + s * 0.82));
  }

  private static void drawPawn(Graphics2D g, double cx, double top) {
    final double headR = ts(0.06);
    final Path2D pawn = new Path2D.Double();
    pawn.append(new Ellipse2D.Double(cx - headR, top, 2 * headR, 2 * headR), false);

    // body: a neck flaring out to a skirt
    final double neckY = top + headR * 1.7;
    final double skirtY = top + ts(0.25);
    final Path2D body = new Path2D.Double();
    body.moveTo(cx - ts(0.03), neckY);
    body.lineTo(cx + ts(0.03), neckY);
    body.curveTo(cx + ts(0.035), neckY + ts(0.08), cx + ts(0.08), skirtY - ts(0.03), cx + ts(0.085), skirtY);
    body.lineTo(cx - ts(0.085), skirtY);
    body.curveTo(cx - ts(0.08), skirtY - ts(0.03), cx - ts(0.035), neckY + ts(0.08), cx - ts(0.03), neckY);
    body.closePath();
    pawn.append(body, false);

    // base
    pawn.append(new RoundRectangle2D.Double(
      cx - ts(0.11), skirtY - ts(0.005), ts(0.22), ts(0.05), ts(0.03), ts(0.03)), false);

    dropShadow(g, pawn);
    g.setPaint(new GradientPaint(
      (float) (cx - ts(0.1)), 0, new Color(0x3C6CC8),
      (float) (cx + ts(0.1)), 0, new Color(0x1F3F8A)));
    g.fill(pawn);
  }

  private static void drawDie(Graphics2D g, double cx, double cy, double s) {
    final Shape die = new RoundRectangle2D.Double(cx - s / 2, cy - s / 2, s, s, s * 0.22, s * 0.22);
    dropShadow(g, die);
    g.setColor(Color.WHITE);
    g.fill(die);
    g.setColor(new Color(0x8C8C8C));
    g.setStroke(new BasicStroke((float) (s * 0.02)));
    g.draw(die);

    // three pips on the diagonal
    final double pr = s * 0.085;
    g.setColor(new Color(0x111111));
    for (int i = -1; i <= 1; ++i) {
      final double px = cx + i * s * 0.25;
      final double py = cy + i * s * 0.25;
      g.fill(new Ellipse2D.Double(px - pr, py - pr, 2 * pr, 2 * pr));
    }
  }

  /** The Vassal logo on a pale disc in the tile's bottom-right corner. */
  private static void drawBadge(Graphics2D g, java.awt.geom.Rectangle2D on) {
    // at the bottom right of the tile, or of a picture shown whole
    final double r = ts(0.175);
    final double cx = on.getMaxX() - r * 0.95;
    final double cy = on.getMaxY() - r * 0.95;
    final Shape disc = new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r);

    dropShadow(g, disc);
    g.setColor(new Color(0xEEF0EA));
    g.fill(disc);
    g.setColor(new Color(0, 0, 0, 50));
    g.setStroke(new BasicStroke((float) (SIZE / 300.0)));
    g.draw(disc);

    final BufferedImage logo = vassalImage("/images/VASSAL-256x256.png");
    if (logo != null) {
      final double ls = r * 1.6;
      g.drawImage(logo, (int) Math.round(cx - ls / 2), (int) Math.round(cy - ls / 2),
        (int) Math.round(ls), (int) Math.round(ls), null);
    }
  }

  private static Color brighter(Color c, double f) {
    return new Color(
      (int) Math.round(c.getRed() + (255 - c.getRed()) * f),
      (int) Math.round(c.getGreen() + (255 - c.getGreen()) * f),
      (int) Math.round(c.getBlue() + (255 - c.getBlue()) * f));
  }

  private static Color darker(Color c, double f) {
    return new Color(
      (int) Math.round(c.getRed() * (1 - f)),
      (int) Math.round(c.getGreen() * (1 - f)),
      (int) Math.round(c.getBlue() * (1 - f)));
  }
}
