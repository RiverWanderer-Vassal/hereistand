// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.vassalfix;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;

import VASSAL.i18n.Resources;

/**
 * VASSAL FIX, TO BE REMOVED with its package (see {@link VassalFix}). The module's About box, following the system's
 * conventions, as Mark's Vassal PR 15381 makes Vassal's (its {@code VASSAL.tools.swing.AboutDialog}):
 * <ul>
 * <li>Mac: a panel with no title and no buttons, closed by its close button, Escape or Cmd-W; choosing About again
 * brings it to the front.</li>
 * <li>Windows: a modal "About &lt;name&gt;" dialog with OK.</li>
 * <li>Linux and others: a modeless "About &lt;name&gt;" dialog with Close.</li>
 * </ul>
 * Vassal's small logo and "Vassal Engine &lt;version&gt;" sit at the bottom right ({@link VassalFix#vassalBadge}).
 * The picture sits above the name, in bold, and the version lines (HTML, so module info may hold &lt;br&gt;; the text
 * wraps, never cut). A picture larger than {@value #MAX_W} x {@value #MAX_H} is scaled down for the box only (the
 * module's file is untouched); a smaller one is shown at its own size.
 */
final class AboutBox extends JDialog {
  private static final long serialVersionUID = 1L;

  static final int MAX_W = 640;
  static final int MAX_H = 480;

  private static AboutBox open;
  private final String name;

  /** Shows the About box, or brings one already open for the same name to the front. */
  static void show(Window owner, String name, Image image, List<String> lines) {
    if (open != null && open.isDisplayable() && name.equals(open.name)) {
      open.toFront();
      return;
    }
    if (open != null) open.dispose();
    open = new AboutBox(owner, name, image, lines);
    open.setVisible(true);
  }

  /** The box now open, or null (for the tests). */
  static AboutBox current() { return open != null && open.isDisplayable() ? open : null; }

  static boolean isWindows() { return System.getProperty("os.name", "").toLowerCase().startsWith("windows"); }

  AboutBox(Window owner, String name, Image image, List<String> lines) {
    super(owner, VassalFix.isMac() ? "" : "About " + name, isWindows() ? ModalityType.APPLICATION_MODAL : ModalityType.MODELESS);
    this.name = name;
    setDefaultCloseOperation(DISPOSE_ON_CLOSE);
    setResizable(false);

    final JPanel content = new JPanel(new BorderLayout(0, 12));
    content.setBorder(BorderFactory.createEmptyBorder(20, 24, 16, 24));

    if (image != null) {
      final JLabel pic = new JLabel(new ImageIcon(fit(image)));
      pic.setHorizontalAlignment(SwingConstants.CENTER);
      content.add(pic, BorderLayout.NORTH);
    }

    final JPanel text = new JPanel();
    text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
    final int wrap = Math.max(320, image == null ? 0 : Math.min(MAX_W, fitWidth(image)));
    final JLabel title = new JLabel("<html><div style='text-align:center; width:" + wrap + "px'>" + esc(name) + "</div></html>");
    title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + 6f));
    title.setAlignmentX(CENTER_ALIGNMENT);
    text.add(title);
    text.add(Box.createVerticalStrut(6));
    // one centred HTML block, as Vassal's About had, so "Additional module info" may use <br>; wraps at the box's width
    final JLabel info = new JLabel("<html><div style='text-align:center; width:" + wrap + "px'>" + String.join("<br>", lines) + "</div></html>");
    info.setHorizontalAlignment(SwingConstants.CENTER);
    info.setAlignmentX(CENTER_ALIGNMENT);
    text.add(info);
    content.add(text, BorderLayout.CENTER);

    final AbstractAction close = new AbstractAction() {
      private static final long serialVersionUID = 1L;
      @Override public void actionPerformed(ActionEvent e) { dispose(); }
    };
    // the bottom: OK or Close (not on a Mac), and Vassal's badge in the bottom right corner (Mark, 2026-12-08)
    final JPanel south = new JPanel(new BorderLayout(0, 10));
    if (!VassalFix.isMac()) {
      final JButton button = new JButton(close);
      button.setText(Resources.getString(isWindows() ? "General.ok" : "General.close"));
      final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
      buttons.add(button);
      south.add(buttons, BorderLayout.NORTH);
      getRootPane().setDefaultButton(button);
    }
    final JPanel badge = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
    badge.add(VassalFix.vassalBadge(null));
    south.add(badge, BorderLayout.SOUTH);
    content.add(south, BorderLayout.SOUTH);
    final JComponent root = getRootPane();
    root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close");
    if (VassalFix.isMac()) {
      root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
        KeyStroke.getKeyStroke(KeyEvent.VK_W, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()), "close");
    }
    root.getActionMap().put("close", close);

    setContentPane(content);
    pack();
    setLocationRelativeTo(owner);
  }

  private static String esc(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  private static double scale(Image img) {
    final int w = img.getWidth(null), h = img.getHeight(null);
    if (w <= 0 || h <= 0 || (w <= MAX_W && h <= MAX_H)) return 1;
    return Math.min((double) MAX_W / w, (double) MAX_H / h);
  }

  private static int fitWidth(Image img) { return (int) Math.round(img.getWidth(null) * scale(img)); }

  private static Image fit(Image img) {
    final double s = scale(img);
    if (s == 1) return img;
    return img.getScaledInstance((int) Math.round(img.getWidth(null) * s), (int) Math.round(img.getHeight(null) * s), Image.SCALE_SMOOTH);
  }
}
