// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;

/**
 * The module's About, in the C&amp;C UE format (Mark, 2026-12-12: "do an about for here i stand that provides similar
 * format to that in CCUE (CCN in particular), including 'how to get the game'"): the box cover (a click opens GMT's
 * page), the name and version, one heading line and GMT's notice in three short lines, then Credits, Find a copy, Licence and Privacy,
 * Close, and Vassal's badge at the bottom right. Help's About (the Mac's application menu About) opens it
 * (vbase.vassalfix.VassalFix.install).
 */
final class HisAbout {
  private HisAbout() { }

  static final Color NAVY = new Color(16, 28, 64), CREAM = new Color(0xf2ead8), GOLD = new Color(0xe8c870), GREY = new Color(0x9aa4c0);
  static final String NAME = "Here I Stand (Training)", GAME = "Here I Stand";

  /** The edition the About is about: title, cover (images/), page at GMT, BoardGameGeek id, words to search the shops
   *  for. The 500th Anniversary Edition only (Mark, 2026-12-12: "just 'about' the anniversary edition"). */
  static final String[][] EDITIONS = {
    { "500th Anniversary Edition", "HIS_cover_500th.jpg", "https://www.gmtgames.com/p-1214-here-i-stand-500th-anniversary-reprint-edition-3rd-printing.aspx", "242722", "Here I Stand 500th Anniversary" },
  };

  private static JDialog open;

  static void show() {
    if (open != null && open.isDisplayable()) { open.toFront(); return; }
    final Window owner = GameModule.getGameModule().getPlayerWindow();
    final JDialog d = new JDialog(owner, "About " + NAME, java.awt.Dialog.ModalityType.MODELESS);
    final JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.setBackground(NAVY);
    p.setBorder(BorderFactory.createEmptyBorder(18, 24, 8, 24));
    final BufferedImage cover = image(EDITIONS[0][1]);
    if (cover != null) {
      final JLabel l = new JLabel(new ImageIcon(scaled(cover, 360)));
      link(l, EDITIONS[0][2], "Open the " + GAME + " " + EDITIONS[0][0] + " page at GMT Games");
      p.add(row(l));
    }
    final JLabel n = new JLabel(NAME, SwingConstants.CENTER);
    n.setForeground(GOLD);
    n.setFont(n.getFont().deriveFont(Font.BOLD, 24f));
    p.add(row(n));
    final JLabel v = new JLabel("Version " + GameModule.getGameModule().getGameVersion(), SwingConstants.CENTER);
    v.setForeground(CREAM);
    v.setFont(v.getFont().deriveFont(Font.PLAIN, 13f));
    p.add(row(v));
    // the About pattern for Mark's modules (2026-12-13): one heading line, then GMT's notice in three short lines, the
    // policy linked; "unofficial" said once
    final JLabel h = new JLabel("<html><body style='width:400px;text-align:center'>A Vassal module for Ed Beach's Here I Stand.</body></html>", SwingConstants.CENTER);
    h.setForeground(CREAM);
    h.setBorder(BorderFactory.createEmptyBorder(10, 0, 2, 0));
    p.add(row(h));
    final JLabel std = standardNote(GOLD);
    std.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
    p.add(row(std));
    final JLabel l1 = new JLabel("<html><body style='width:400px;text-align:center'>Produced under GMT Games' <u>Fan Creation Policy</u>.</body></html>", SwingConstants.CENTER);
    l1.setForeground(GREY);
    link(l1, POLICY, "Open GMT Games' Fan Creation Policy");
    p.add(row(l1));
    for (String s : new String[] {
        "All original game content for Here I Stand is copyright and TM GMT Games, LLC, and may be used only under that policy.",
        "Unofficial: not a GMT Games product, and not endorsed by GMT Games or Ed Beach."}) {
      final JLabel t = new JLabel("<html><body style='width:400px;text-align:center'>" + s + "</body></html>", SwingConstants.CENTER);
      t.setForeground(GREY);
      p.add(row(t));
    }
    final JPanel bs = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8));
    bs.setOpaque(false);
    bs.add(button("Credits", () -> text(d, "Credits", "CREDITS.txt")));
    bs.add(button("Find a copy", () -> getTheGame(d)));
    bs.add(button("Licence", () -> text(d, "Licence", "LICENSE.txt")));
    bs.add(button("Privacy", () -> text(d, "Privacy", "PRIVACY.txt")));
    p.add(bs);
    final JPanel cs = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 4));
    cs.setOpaque(false);
    final JButton close = new JButton("Close");
    close.addActionListener(e -> d.dispose());
    cs.add(close);
    p.add(cs);
    final JPanel foot = new JPanel(new BorderLayout());   // Vassal's logo and version, small, at the right (core standard)
    foot.setOpaque(false);
    foot.setBorder(BorderFactory.createEmptyBorder(6, 0, 2, 0));
    final JPanel east = new JPanel(new GridBagLayout());
    east.setOpaque(false);
    east.add(vbase.vassalfix.VassalFix.vassalBadge(GREY));
    foot.add(east, BorderLayout.EAST);
    p.add(foot);
    d.setContentPane(p);
    d.getRootPane().setDefaultButton(close);
    d.pack();
    d.setResizable(false);
    d.setLocationRelativeTo(owner);
    open = d;
    d.setVisible(true);
  }

  /** The standard Here I Stand module on the Vassal Module Library (Mark, 2026-12-13: this one is for training). */
  static final String STANDARD = "https://vassalengine.org/library/projects/Here_I_Stand";

  /** "Not recommended for normal play", linked to the standard module (About and the New game window). */
  static JLabel standardNote(Color fg) {
    final JLabel l = new JLabel("<html><body style='width:400px;text-align:center'>Not recommended for normal play: please use the"
        + " <u>standard module</u>.</body></html>", SwingConstants.CENTER);
    l.setForeground(fg);
    link(l, STANDARD, "Open the Here I Stand page on the Vassal Module Library");
    return l;
  }

  /** GMT's Fan Creation Policy page. */
  static final String POLICY = "https://www.gmtgames.com/t-licensing.aspx";


  /** Find a copy: each edition's box (a click opens its page at GMT), and under it where to find a copy:
   *  BoardGamePrices, GeekMarket and eBay, as CCN UE's Find a copy (the shops' sites for the player's country). */
  static void getTheGame(Window owner) {
    final JDialog d = new JDialog(owner, "Find a copy", java.awt.Dialog.ModalityType.MODELESS);
    final JPanel p = new JPanel(new BorderLayout());
    p.setBackground(NAVY);
    p.setBorder(BorderFactory.createEmptyBorder(16, 20, 10, 20));
    final JLabel head = new JLabel("<html><body style='width:300px;text-align:center'>Click the box for its page at GMT Games;"
        + " under it, where to find a copy.</body></html>");
    head.setForeground(CREAM);
    p.add(head, BorderLayout.NORTH);
    final JPanel boxes = new JPanel(new FlowLayout(FlowLayout.CENTER, 24, 12));
    boxes.setOpaque(false);
    for (String[] e : EDITIONS) {
      final JPanel col = new JPanel();
      col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
      col.setOpaque(false);
      final BufferedImage img = image(e[1]);
      final JLabel cover = img != null ? new JLabel(new ImageIcon(scaled(img, 200))) : frame(e[0]);
      link(cover, e[2], "Open the page at GMT Games");
      col.add(row(cover));
      final JLabel title = new JLabel("<html><body style='width:170px;text-align:center'>" + e[0] + "</body></html>", SwingConstants.CENTER);
      title.setForeground(GOLD);
      col.add(row(title));
      final String cc = java.util.Locale.getDefault().getCountry();
      col.add(row(shop("BoardGamePrices", "https://" + pricesHost(cc) + "/item/search?search=" + enc(e[4]))));
      col.add(row(shop("GeekMarket", "https://boardgamegeek.com/boardgame/" + e[3] + "/x/marketplace/geekmarket")));
      col.add(row(shop("eBay", "https://" + ebayHost(cc) + "/sch/i.html?_nkw=" + enc(e[4]))));
      boxes.add(col);
    }
    p.add(boxes, BorderLayout.CENTER);
    final JPanel cs = new JPanel(new FlowLayout(FlowLayout.CENTER));
    cs.setOpaque(false);
    final JButton close = new JButton("Close");
    close.addActionListener(ev -> d.dispose());
    cs.add(close);
    p.add(cs, BorderLayout.SOUTH);
    d.setContentPane(p);
    d.getRootPane().setDefaultButton(close);
    d.pack();
    d.setResizable(false);
    d.setLocationRelativeTo(owner);
    d.setVisible(true);
  }

  /** BoardGamePrices for the player's country: the UK's and the USA's own sites, else the European one (as CCN UE). */
  static String pricesHost(String cc) {
    switch (cc) { case "GB": return "boardgameprices.co.uk"; case "US": return "boardgameprices.com"; default: return "boardgameprices.eu"; }
  }

  /** eBay's own site for the player's country; www.ebay.com where there is none (as CCN UE). */
  static String ebayHost(String cc) {
    switch (cc) {
      case "GB": return "www.ebay.co.uk"; case "IE": return "www.ebay.ie"; case "DE": return "www.ebay.de"; case "AT": return "www.ebay.at";
      case "CH": return "www.ebay.ch"; case "FR": return "www.ebay.fr"; case "IT": return "www.ebay.it"; case "ES": return "www.ebay.es";
      case "NL": return "www.ebay.nl"; case "PL": return "www.ebay.pl"; case "CA": return "www.ebay.ca"; case "AU": return "www.ebay.com.au";
      default: return "www.ebay.com";
    }
  }

  static String enc(String q) { return URLEncoder.encode(q.replaceAll("[^\\p{L}\\p{N}]+", " ").trim(), StandardCharsets.UTF_8); }

  private static JLabel shop(String name, String url) {
    final JLabel l = new JLabel("<html><u>" + name + "</u></html>", SwingConstants.CENTER);
    l.setForeground(CREAM);
    link(l, url, url);
    return l;
  }

  /** An empty box frame with the edition's name, where the module has no cover for it. */
  private static JLabel frame(String title) {
    final JLabel l = new JLabel("<html><body style='width:110px;text-align:center'>" + GAME + "<br>" + title + "</body></html>", SwingConstants.CENTER);
    l.setForeground(GREY);
    l.setPreferredSize(new Dimension(151, 200));
    l.setBorder(BorderFactory.createLineBorder(GREY, 2));
    return l;
  }

  static void link(JComponent c, String url, String tip) {
    c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    c.setToolTipText(tip);
    c.addMouseListener(new java.awt.event.MouseAdapter() {
      @Override public void mouseClicked(java.awt.event.MouseEvent e) { VASSAL.tools.BrowserSupport.openURL(url); }
    });
  }

  private static JButton button(String label, Runnable r) {
    final JButton b = new JButton(label);
    b.addActionListener(e -> r.run());
    return b;
  }

  private static JPanel row(JComponent c) {
    final JPanel r = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 3));
    r.setOpaque(false);
    r.add(c);
    return r;
  }

  /** A text file of the module (credits, licence) in a window of its own, wrapped. */
  private static void text(Window owner, String title, String file) {
    final JTextArea a = new JTextArea(read(file), 24, 90);
    a.setEditable(false);
    a.setLineWrap(true);
    a.setWrapStyleWord(true);
    a.setCaretPosition(0);
    final JDialog d = new JDialog(owner, title + " — " + NAME, java.awt.Dialog.ModalityType.MODELESS);
    d.setContentPane(new JScrollPane(a));
    d.pack();
    d.setLocationRelativeTo(owner);
    d.setVisible(true);
  }

  /** A file of the module, the stream closed once read (an open archive stream holds the module file's lock). */
  static String read(String file) {
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream(file)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    catch (Exception e) { return "(" + file + " is not in this module.)"; }
  }

  static BufferedImage image(String name) {
    if (name.isEmpty()) return null;
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("images/" + name)) { return javax.imageio.ImageIO.read(in); }
    catch (Exception e) { return null; }
  }

  /** The picture at this height, smooth. */
  /** The picture h points high, sharp on a Retina screen too: a 1x and a 2x copy (never above the picture's own size),
   *  each made by area-averaging, so the cover keeps its quality (Mark, 2026-12-13: his cover at full quality). */
  static Image scaled(BufferedImage im, int h) {
    final java.util.List<Image> sizes = new java.util.ArrayList<>();
    for (int k = 1; k <= 2; k++) {
      final int hh = Math.min(im.getHeight(), h * k), ww = Math.max(1, im.getWidth() * hh / im.getHeight());
      final BufferedImage out = new BufferedImage(ww, hh, BufferedImage.TYPE_INT_ARGB);
      final Graphics2D g = out.createGraphics();
      g.drawImage(hh == im.getHeight() ? im : im.getScaledInstance(ww, hh, Image.SCALE_AREA_AVERAGING), 0, 0, null);
      g.dispose();
      sizes.add(out);
    }
    if (sizes.get(0).getHeight(null) == sizes.get(1).getHeight(null)) return sizes.get(0);
    return new java.awt.image.BaseMultiResolutionImage(sizes.toArray(new Image[0]));
  }

}
