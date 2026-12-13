// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.about;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

/**
 * One box cover in the About picture or the Start Screen (docs/about.md, "Box covers"): the part of the picture it
 * covers, the publisher's page for it and its tooltip, and optionally how it looks lifted to the front (its own cover
 * drawn whole, centred at (cx, cy), {@code h} high, turned by {@code deg} degrees clockwise). All in the picture's own
 * pixels.
 */
public final class Box {
  final Shape area;
  final String url;
  final String tip;
  BufferedImage cover;
  double cx, cy, w, h, deg;
  Shape full;

  /** A box covering {@code area} of the picture; a click opens {@code url}; {@code tip} names it. */
  public Box(Shape area, String url, String tip) {
    this.area = area;
    this.url = url;
    this.tip = tip;
  }

  /** A rectangle of the picture. */
  public static Box rect(double x, double y, double w, double h, String url, String tip) {
    return new Box(new Rectangle2D.Double(x, y, w, h), url, tip);
  }

  /**
   * How the box looks lifted to the front when the pointer is over any visible part of it: {@code cover} drawn whole,
   * centred at (cx, cy), {@code h} high (its width from the cover's proportions), turned {@code deg} degrees clockwise.
   * While lifted, all of it is the click area. A box with no lift is never lifted (a Guest build without covers).
   */
  public Box lift(BufferedImage cover, double cx, double cy, double h, double deg) {
    this.cover = cover;
    this.cx = cx;
    this.cy = cy;
    this.h = h;
    this.w = cover == null || cover.getHeight() == 0 ? h * 0.74 : h * cover.getWidth() / cover.getHeight();
    this.deg = deg;
    this.full = cover == null ? null : rotated(cx, cy, w, h, deg);
    return this;
  }

  /** A w x h rectangle centred at (cx, cy), turned {@code deg} degrees clockwise. */
  public static Shape rotated(double cx, double cy, double w, double h, double deg) {
    return AffineTransform.getRotateInstance(Math.toRadians(deg), cx, cy)
      .createTransformedShape(new Rectangle2D.Double(cx - w / 2, cy - h / 2, w, h));
  }

  /** This box's page. */
  public String url() { return url; }

  /** This box's tooltip. */
  public String tip() { return tip; }
}
