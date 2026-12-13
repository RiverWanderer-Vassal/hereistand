// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.about;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.UIManager;
import javax.swing.event.HyperlinkEvent;

import VASSAL.build.GameModule;

/**
 * The About window for a module of a published game (docs/about.md; Mark, 2026-12-13, from the C&amp;C UE modules),
 * top to bottom: the picture (art, title and version only; box covers lift on hover and open their pages), the heading
 * line ("A Vassal module for &lt;Designer&gt;'s &lt;Game&gt;."), the three notice lines with the publisher's policy linked,
 * the buttons Credits, Find a copy, Licence, Privacy and Close, and Vassal's badge small at the bottom right. Text
 * always wraps; one About window at a time.
 * <p>
 * Usage, first in the game's {@code addTo}:
 * {@code if (vbase.vassalfix.VassalFix.install(() -> vbase.about.About.show(null, MyGame.about()))) return;}
 */
public final class About {
  private About() { }

  /** The widest the picture is shown in About. */
  public static final int MAX_W = 640;
  /** The highest the picture is shown in About. */
  public static final int MAX_H = 420;
  /** The width the text wraps at when the picture is narrower. */
  static final int MIN_TEXT_W = 460;

  private static JDialog open;

  /** What one module's About shows. Unset parts are left out (no Find a copy in a Guest build, for one). */
  public static final class Spec {
    String name = "";
    BufferedImage picture;
    final List<Box> boxes = new ArrayList<>();
    String heading = "";
    final List<String> notice = new ArrayList<>();
    String credits;
    String findCopy;
    String licence;
    String privacy;

    /** The module's name, for the window's title. */
    public Spec name(String s) { name = s == null ? "" : s; return this; }
    /** The picture: box art, the module's title and the version, and no other words. */
    public Spec picture(BufferedImage img) { picture = img; return this; }
    /** A box cover in the picture, front-most first. */
    public Spec box(Box b) { if (b != null) boxes.add(b); return this; }
    /** The heading line: {@link About#heading}. */
    public Spec heading(String s) { heading = s == null ? "" : s; return this; }
    /** The notice lines, HTML (links allowed): {@link About#notice}. */
    public Spec notice(List<String> lines) { notice.clear(); if (lines != null) notice.addAll(lines); return this; }
    /** Credits, HTML. */
    public Spec credits(String html) { credits = html; return this; }
    /** Find a copy: the publisher's page for the game (null in a Guest build). */
    public Spec findCopy(String url) { findCopy = url; return this; }
    /** The licence, plain text (module/LICENSE.txt). */
    public Spec licence(String text) { licence = text; return this; }
    /** The Privacy page, HTML: {@link Privacy#html}. */
    public Spec privacy(String html) { privacy = html; return this; }
  }

  /** "A Vassal module for &lt;Designer&gt;'s &lt;Game&gt;." (no designer: "A Vassal module for &lt;Game&gt;."). */
  public static String heading(String designer, String game) {
    return "A Vassal module for " + (designer == null || designer.isEmpty() ? "" : possessive(esc(designer)) + " ") + esc(game) + ".";
  }

  /**
   * The three notice lines (HTML): "Produced under &lt;Publisher&gt;'s &lt;policy&gt;." with the policy's name linked;
   * "All original game content for &lt;Game&gt; is copyright and TM &lt;Publisher&gt;, and may be used only under that
   * policy."; "Unofficial: not a &lt;Publisher&gt; product, and not endorsed by &lt;Publisher&gt; or &lt;Designer&gt;."
   * A publisher with no published policy (policyUrl null): no first line, and the second says only whose the content is.
   *
   * @param publisher as it names itself in its notices ("GMT Games, LLC" for the copyright line is the caller's choice)
   * @param policyName e.g. "Fan Creation Policy"
   */
  public static List<String> notice(String publisher, String policyName, String policyUrl, String game, String designer) {
    final List<String> l = new ArrayList<>();
    final String p = esc(publisher), g = esc(game);
    if (policyUrl != null && !policyUrl.isEmpty()) {
      l.add("Produced under " + possessive(p) + " <a href='" + esc(policyUrl) + "'>" + esc(policyName) + "</a>.");
      l.add("All original game content for " + g + " is copyright and TM " + p + ", and may be used only under that policy.");
    }
    else {
      l.add("All original game content for " + g + " is copyright " + p + ".");
    }
    l.add("Unofficial: not a " + p + " product, and not endorsed by " + p
      + (designer == null || designer.isEmpty() ? "" : " or " + esc(designer)) + ".");
    return l;
  }

  /** The picture at {@code images/<file>} in the module, or null. The stream is closed (an open one holds the .vmod). */
  public static BufferedImage image(String file) {
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("images/" + file)) {
      return ImageIO.read(in);
    }
    catch (Exception e) {
      return null;
    }
  }

  /** Shows the About window, or brings the one already open to the front. Owner null: the Player's window. */
  public static void show(Window owner, Spec s) {
    if (open != null && open.isDisplayable()) {
      open.toFront();
      return;
    }
    open = build(owner != null ? owner : playerWindow(), s);
    open.setVisible(true);
  }

  /** The window now open, or null (for the tests). */
  static JDialog current() { return open != null && open.isDisplayable() ? open : null; }

  static Window playerWindow() {
    try { return GameModule.getGameModule().getPlayerWindow(); }
    catch (RuntimeException | LinkageError e) { return null; }
  }

  static JDialog build(Window owner, Spec s) {
    final JDialog d = new JDialog(owner, "About " + s.name, java.awt.Dialog.ModalityType.MODELESS);
    d.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
    d.setResizable(false);
    final JPanel content = new JPanel(new BorderLayout(0, 12));
    content.setBorder(BorderFactory.createEmptyBorder(16, 20, 12, 20));

    int width = MIN_TEXT_W;
    if (s.picture != null) {
      final Picture pic = new Picture(s.picture, s.boxes, MAX_W, MAX_H);
      pic.setName("aboutPicture");
      final JPanel holder = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
      holder.add(pic);
      content.add(holder, BorderLayout.NORTH);
      width = Math.max(width, pic.getPreferredSize().width);
    }

    final StringBuilder t = new StringBuilder();
    if (!s.heading.isEmpty()) t.append("<p style='font-weight:bold; font-size:110%; margin:0 0 8px 0'>").append(s.heading).append("</p>");
    for (final String line : s.notice) t.append("<p style='margin:0 0 3px 0'>").append(line).append("</p>");
    final JEditorPane text = html(t.toString(), width, true);
    text.setName("aboutText");
    content.add(text, BorderLayout.CENTER);

    final AbstractAction close = new AbstractAction("Close") {
      private static final long serialVersionUID = 1L;
      @Override public void actionPerformed(ActionEvent e) { d.dispose(); }
    };
    final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
    buttons.setName("aboutButtons");
    if (s.credits != null) buttons.add(button("Credits", () -> page(d, "Credits", s.credits)));
    if (s.findCopy != null) buttons.add(button("Find a copy", () -> VASSAL.tools.BrowserSupport.openURL(s.findCopy)));
    if (s.licence != null) buttons.add(button("Licence", () -> page(d, "Licence", plain(s.licence))));
    if (s.privacy != null) buttons.add(button("Privacy", () -> page(d, "Privacy", s.privacy)));
    final JButton closeButton = new JButton(close);
    buttons.add(closeButton);
    d.getRootPane().setDefaultButton(closeButton);

    final JPanel south = new JPanel();
    south.setLayout(new BoxLayout(south, BoxLayout.Y_AXIS));
    buttons.setAlignmentX(Component.CENTER_ALIGNMENT);
    south.add(buttons);
    final JPanel badge = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
    badge.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
    badge.add(vbase.vassalfix.VassalFix.vassalBadge(null));
    badge.setAlignmentX(Component.CENTER_ALIGNMENT);
    south.add(badge);
    content.add(south, BorderLayout.SOUTH);

    closeKeys(d.getRootPane(), close);
    d.setContentPane(content);
    d.pack();
    d.setLocationRelativeTo(owner);
    return d;
  }

  static JButton button(String label, Runnable r) {
    final JButton b = new JButton(label);
    b.addActionListener(e -> r.run());
    return b;
  }

  /** A page of text (Credits, Licence, Privacy) over {@code owner}, wrapping, scrolling when long; links open. */
  public static JDialog page(Window owner, String title, String html) {
    final JDialog d = new JDialog(owner, title, java.awt.Dialog.ModalityType.MODELESS);
    d.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
    final JEditorPane text = html(html, 520, false);
    text.setName("pageText");
    final JScrollPane scroll = new JScrollPane(text, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    scroll.setBorder(BorderFactory.createEmptyBorder());
    final int screenH = Toolkit.getDefaultToolkit().getScreenSize().height;
    scroll.setPreferredSize(new Dimension(540, Math.min(text.getPreferredSize().height + 4, Math.max(300, screenH * 2 / 3))));
    final AbstractAction close = new AbstractAction("Close") {
      private static final long serialVersionUID = 1L;
      @Override public void actionPerformed(ActionEvent e) { d.dispose(); }
    };
    final JButton b = new JButton(close);
    final JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
    south.add(b);
    final JPanel content = new JPanel(new BorderLayout(0, 10));
    content.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
    content.add(scroll, BorderLayout.CENTER);
    content.add(south, BorderLayout.SOUTH);
    d.getRootPane().setDefaultButton(b);
    closeKeys(d.getRootPane(), close);
    d.setContentPane(content);
    d.pack();
    d.setLocationRelativeTo(owner);
    if (owner != null && owner.isShowing()) d.setVisible(true);
    return d;
  }

  /** An HTML pane in the look and feel's font, wrapping at {@code width}, its links opening in the browser. */
  static JEditorPane html(String body, int width, boolean centre) {
    final Font f = UIManager.getFont("Label.font") != null ? UIManager.getFont("Label.font") : new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    final Color fg = UIManager.getColor("Label.foreground") != null ? UIManager.getColor("Label.foreground") : Color.BLACK;
    final JEditorPane p = new JEditorPane("text/html", "<html><body style='margin:0; font-family:" + f.getFamily()
      + "; font-size:" + f.getSize() + "pt; color:" + hex(fg) + (centre ? "; text-align:center" : "") + "'>" + body + "</body></html>");
    p.setEditable(false);
    p.setOpaque(false);
    p.setBorder(null);
    p.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    p.addHyperlinkListener(e -> {
      if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED && e.getURL() != null) VASSAL.tools.BrowserSupport.openURL(e.getURL().toString());
    });
    p.setSize(width, Short.MAX_VALUE);   // wrap at the width, then take the height that needs
    p.setPreferredSize(new Dimension(width, p.getPreferredSize().height));
    return p;
  }

  /** Plain text (a licence) as HTML: escaped, blank lines between paragraphs, line breaks kept. */
  static String plain(String text) {
    final StringBuilder b = new StringBuilder();
    for (final String para : text.replace("\r", "").trim().split("\n\\s*\n")) {
      b.append("<p>").append(esc(para).replace("\n", "<br>")).append("</p>");
    }
    return b.toString();
  }

  static void closeKeys(JComponent root, AbstractAction close) {
    root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close");
    root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
      KeyStroke.getKeyStroke(KeyEvent.VK_W, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()), "close");
    root.getActionMap().put("close", close);
  }

  static String esc(String s) { return Privacy.esc(s); }

  /** "GMT Games'", "Richard Borg's". */
  static String possessive(String s) { return s.endsWith("s") ? s + "'" : s + "'s"; }

  static String hex(Color c) { return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue()); }
}
