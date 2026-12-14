// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
/*
 * Here I Stand module. Game code under the Fan Module Source Licence 1.0; see LICENSE.
 */
package hereistand;

import VASSAL.build.module.Map;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

/**
 * On the power cards and the Religious Struggle display: with the pointer on a marker, the printed slot under it
 * shows beside the pointer, enlarged (Mark, 2026-12-14: "mouseover of a marker ... should show the image of the
 * space beneath"). Gone as soon as the pointer leaves the marker.
 */
final class SlotPeek {
  private SlotPeek() { }

  private static javax.swing.Popup popup;
  private static GamePiece over;

  static void install(Map m) {
    m.getView().addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
      @Override public void mouseMoved(MouseEvent e) { moved(m, e); }
      @Override public void mouseDragged(MouseEvent e) { hide(); }
    });
    m.getView().addMouseListener(new java.awt.event.MouseAdapter() {
      @Override public void mouseExited(MouseEvent e) { hide(); }
      @Override public void mousePressed(MouseEvent e) { hide(); }
    });
  }

  /** The marker under this map point (not a card), or null. */
  static GamePiece markerAt(Map m, Point at) {
    GamePiece hit = null;
    for (GamePiece p : Engine.pieces(m)) {
      if ("card".equals(String.valueOf(p.getProperty("Kind")))) continue;
      final Rectangle r = p.boundingBox();
      r.translate(p.getPosition().x, p.getPosition().y);
      if (r.contains(at)) hit = p;   // the last drawn is on top
    }
    return hit;
  }

  /** The printed board under a piece, a little wider than the piece. */
  static BufferedImage beneath(Map m, GamePiece p) {
    final BufferedImage sheet = PowerCardView.boardImage(m);
    if (sheet == null) return null;
    final Rectangle r = p.boundingBox();
    r.translate(p.getPosition().x, p.getPosition().y);
    r.grow(r.width / 5, r.height / 5);
    final Rectangle s = r.intersection(new Rectangle(0, 0, sheet.getWidth(), sheet.getHeight()));
    return s.isEmpty() ? null : sheet.getSubimage(s.x, s.y, s.width, s.height);
  }

  private static void moved(Map m, MouseEvent e) {
    GamePiece p = null;
    try { p = markerAt(m, m.componentToMap(e.getPoint())); }
    catch (RuntimeException x) { p = null; }
    if (p == over) return;
    hide();
    if (p == null) return;
    final BufferedImage im = beneath(m, p);
    if (im == null) return;
    over = p;
    final double z = Math.max(0.5, Math.min(2.5, m.getZoom() * 1.6));
    final int w = (int) Math.round(im.getWidth() * z), h = (int) Math.round(im.getHeight() * z);
    final javax.swing.JLabel l = new javax.swing.JLabel(new javax.swing.ImageIcon(im.getScaledInstance(w, h, java.awt.Image.SCALE_SMOOTH)));
    l.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(40, 30, 20), 2));
    final Point s = e.getLocationOnScreen();
    popup = javax.swing.PopupFactory.getSharedInstance().getPopup(m.getView(), l, s.x - w - 16, s.y + 16);
    popup.show();
  }

  static void hide() {
    if (popup != null) popup.hide();
    popup = null;
    over = null;
  }
}
