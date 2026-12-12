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
import java.awt.RenderingHints;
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
 * page), the name and version, one line on the module and GMT's notice, then Credits, How to get the game and Licence,
 * Close, and Vassal's badge at the bottom right. Help's About (the Mac's application menu About) opens it
 * (vbase.vassalfix.VassalFix.install).
 */
final class HisAbout {
  private HisAbout() { }

  static final Color NAVY = new Color(16, 28, 64), CREAM = new Color(0xf2ead8), GOLD = new Color(0xe8c870), GREY = new Color(0x9aa4c0);
  static final String NAME = "Here I Stand";

  /** The editions: title, cover (images/), page at GMT, BoardGameGeek id, words to search the shops for. The 2010
   *  edition is out of print: its link is GMT's Here I Stand series page (where the 500th and its upgrade kit are). */
  static final String[][] EDITIONS = {
    { "500th Anniversary Edition", "HIS_cover.jpg", "https://www.gmtgames.com/p-1214-here-i-stand-500th-anniversary-reprint-edition-3rd-printing.aspx", "242722", "Here I Stand 500th Anniversary" },
    { "Original edition (2006, rules 2010)", "", "https://www.gmtgames.com/c-131-here-i-stand-series.aspx", "17392", "Here I Stand Wars of the Reformation GMT" },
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
      final JLabel l = new JLabel(new ImageIcon(scaled(cover, 240)));
      link(l, EDITIONS[0][2], "Open the " + NAME + " " + EDITIONS[0][0] + " page at GMT Games");
      p.add(row(l));
    }
    final JLabel n = new JLabel(NAME, SwingConstants.CENTER);
    n.setForeground(GOLD);
    n.setFont(n.getFont().deriveFont(Font.BOLD, 24f));
    p.add(row(n));
    final JLabel v = new JLabel("Wars of the Reformation, 1517-1555 · Vassal module v" + GameModule.getGameModule().getGameVersion(), SwingConstants.CENTER);
    v.setForeground(CREAM);
    v.setFont(v.getFont().deriveFont(Font.PLAIN, 14f));
    p.add(row(v));
    final StringBuilder line = new StringBuilder("A Vassal module for Here I Stand, the GMT Games board game by Ed Beach: the rules enforced, "
        + "with bots for every power; the 500th Anniversary and original editions.<br><br>");
    for (String s : GMT_NOTICE) line.append(s).append("<br>");
    final JLabel t = new JLabel("<html><body style='width:420px;text-align:center'>" + line + "</body></html>", SwingConstants.CENTER);
    t.setForeground(GREY);
    p.add(row(t));
    final JPanel bs = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8));
    bs.setOpaque(false);
    bs.add(button("Credits", () -> text(d, "Credits", "CREDITS.txt")));
    bs.add(button("How to get the game", () -> getTheGame(d)));
    bs.add(button("Licence", () -> text(d, "Licence", "LICENSE.txt")));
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

  /** GMT's Fan Creation Policy notice (the same three lines as the module's About box info and LICENSE.txt). */
  static final String[] GMT_NOTICE = {
    "Vassal module produced under GMT Games' Fan Creation Policy (gmtgames.com/t-licensing.aspx).",
    "All original game content for Here I Stand is copyright and TM GMT Games, LLC, and may be used only under that policy.",
    "An unofficial community project; not an official GMT Games release."};

  /** How to get the game: each edition's box (a click opens its page at GMT), and under it where to find a copy:
   *  BoardGamePrices, GeekMarket and eBay, as CCN UE's Find a copy (the shops' sites for the player's country). */
  static void getTheGame(Window owner) {
    final JDialog d = new JDialog(owner, "How to get the game", java.awt.Dialog.ModalityType.MODELESS);
    final JPanel p = new JPanel(new BorderLayout());
    p.setBackground(NAVY);
    p.setBorder(BorderFactory.createEmptyBorder(16, 20, 10, 20));
    final JLabel head = new JLabel("<html><body style='width:460px'>" + NAME + " is published by GMT Games. Click a box to open its page at GMT; "
        + "under each box, where to find a copy. GMT's permission for Vassal modules asks that at least one player owns the game.</body></html>");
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
    final JLabel l = new JLabel("<html><body style='width:110px;text-align:center'>" + NAME + "<br>" + title + "</body></html>", SwingConstants.CENTER);
    l.setForeground(GREY);
    l.setPreferredSize(new Dimension(151, 200));
    l.setBorder(BorderFactory.createLineBorder(GREY, 2));
    return l;
  }

  private static void link(JComponent c, String url, String tip) {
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
  static Image scaled(BufferedImage im, int h) {
    final int w = Math.max(1, im.getWidth() * h / im.getHeight());
    final BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = out.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.drawImage(im, 0, 0, w, h, null);
    g.dispose();
    return out;
  }
}
