// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Victory Record Sheet (Mark, 2026-12-12: larger, and filled in automatically): the sheet's picture at 1.6 times its
 * size, with each power's VP total at the end of each turn (VP.record, kept in VPHistory at Victory Determination, 23)
 * and, below it, the luck ranking (Luck.java). Opened from its toolbar button; it follows the game while open.
 */
final class VictoryRecord {
  private VictoryRecord() { }

  static final double SCALE = 1.6;
  /** Where the sheet's cells are, on the picture as printed (687 x 449): column centres by power, row centres by turn. */
  static final Map<String, Integer> COLUMN = new LinkedHashMap<>();
  static {
    COLUMN.put("Ottoman", 132);
    COLUMN.put("Hapsburg", 240);
    COLUMN.put("England", 347);
    COLUMN.put("France", 435);
    COLUMN.put("Papacy", 520);
    COLUMN.put("Protestant", 617);
  }
  static final int ROW1 = 98, ROW_STEP = 41;

  private static JButton button;

  static JButton button() { return button; }
  private static JDialog window;
  private static JLabel luck, standing;
  private static BufferedImage sheet;
  private static String shown = "";

  static void install() {
    if (button != null) return;
    button = new JButton();
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("images/icon_vp.png")) {
      button.setIcon(new javax.swing.ImageIcon(javax.imageio.ImageIO.read(in)));
    }
    catch (Exception e) { button.setText("VP"); }
    button.setToolTipText("The Victory Record Sheet: each power's VP at the end of each turn, and the luck of the dice");
    button.setFocusable(false);
    button.addActionListener(e -> open());
    GameModule.getGameModule().getToolBar().add(button);
  }

  static void uninstall() {
    if (button == null) return;
    GameModule.getGameModule().getToolBar().remove(button);
    if (window != null) window.dispose();
    button = null;
    window = null;
  }

  /** {turn -> {power -> VP}} from VPHistory ("turn:power=vp,...;..."). */
  static Map<Integer, Map<String, String>> history() {
    final Map<Integer, Map<String, String>> out = new LinkedHashMap<>();
    for (String e : Engine.prop("VPHistory").split(";")) {
      final int c = e.indexOf(':');
      if (c <= 0) continue;
      try {
        final Map<String, String> row = out.computeIfAbsent(Integer.parseInt(e.substring(0, c)), k -> new LinkedHashMap<>());
        for (String kv : e.substring(c + 1).split(",")) {
          final String[] f = kv.split("=");
          if (f.length == 2) row.put(f[0], f[1]);
        }
      }
      catch (NumberFormatException x) { /* a damaged entry is skipped */ }
    }
    return out;
  }

  private static void open() {
    if (window == null) {
      try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("images/vp-chart.jpg")) {
        sheet = javax.imageio.ImageIO.read(in);
      }
      catch (Exception e) { sheet = null; }
      window = new JDialog(GameModule.getGameModule().getPlayerWindow(), "Victory Record Sheet", false);
      final JPanel p = new JPanel() {
        @Override protected void paintComponent(Graphics g0) {
          super.paintComponent(g0);
          paintSheet((Graphics2D) g0);
        }
      };
      final int w = (int) Math.round((sheet != null ? sheet.getWidth() : 687) * SCALE), h = (int) Math.round((sheet != null ? sheet.getHeight() : 449) * SCALE);
      p.setPreferredSize(new Dimension(w, h));
      luck = new JLabel();
      luck.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 8, 8, 8));
      window.getContentPane().add(p, BorderLayout.CENTER);
      standing = new JLabel();
      standing.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 2, 8));
      window.getContentPane().add(standing, BorderLayout.NORTH);
      window.getContentPane().add(luck, BorderLayout.SOUTH);
    }
    refresh();
    window.pack();
    window.setVisible(true);
  }

  /** Called by the turn guide: repaints an open sheet when the record or the luck changes. */
  static void refresh() {
    if (window == null || !window.isVisible()) return;
    final String now = VP.standing();
    final String key = Engine.prop("VPHistory") + "|" + Engine.prop("Luck") + "|" + now;
    if (key.equals(shown)) return;
    shown = key;
    final List<String> r = Luck.ranking();
    final int w = (int) Math.round((sheet != null ? sheet.getWidth() : 687) * SCALE) - 16;
    standing.setText("<html><body style='width:" + w + "px'>" + now + "</body></html>");
    luck.setText("<html><body style='width:" + w + "px'><b>Luck of the dice</b> (actual against average; 1.00 is average, higher is luckier): "
                 + (r.isEmpty() ? "no dice rolled yet." : String.join("; ", r) + ".") + "</body></html>");
    window.pack();
    window.repaint();
  }

  private static void paintSheet(Graphics2D g) {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    if (sheet != null) g.drawImage(sheet, 0, 0, (int) Math.round(sheet.getWidth() * SCALE), (int) Math.round(sheet.getHeight() * SCALE), null);
    g.setFont(new Font(Font.SERIF, Font.BOLD, (int) Math.round(22 * SCALE / 1.6 * 1.3)));
    for (Map.Entry<Integer, Map<String, String>> row : history().entrySet()) {
      final int y = (int) Math.round((ROW1 + (row.getKey() - 1) * ROW_STEP) * SCALE);
      for (Map.Entry<String, String> cell : row.getValue().entrySet()) {
        final Integer cx = COLUMN.get(cell.getKey());
        if (cx == null) continue;
        final int x = (int) Math.round(cx * SCALE);
        final int tw = g.getFontMetrics().stringWidth(cell.getValue());
        g.setColor(new Color(255, 255, 255, 190));
        g.fillRoundRect(x - tw / 2 - 6, y - 18, tw + 12, 26, 8, 8);
        g.setColor(new Color(40, 30, 20));
        g.drawString(cell.getValue(), x - tw / 2, y + 2);
      }
    }
  }
}
