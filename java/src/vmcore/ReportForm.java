package vmcore;

import VASSAL.build.GameModule;
import VASSAL.tools.menu.MenuItemProxy;
import VASSAL.tools.menu.MenuManager;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * Help › Report an issue or request (Mark, 6 Dec 2026): a problem with the module, or a request, sent as a public issue
 * with no GitHub account (see {@link Reports}). The categories are the module's ({@link Reports.Host#categories}); the
 * game's logs go with it unless the player unticks them ("if they use the report-an-issue link it should include the
 * full logs").
 */
public final class ReportForm {
  private ReportForm() { }

  /** A category: its id (text report.cat.&lt;id&gt;) and the service's kind for it. */
  public static final class Category {
    public final String id, kind;
    Category(String id) { this.id = id; this.kind = id.equals("request") ? "request" : "problem"; }
    String key() { return "report.cat." + id; }
    String label() { return Reports.t(key()); }
    String english() { return Reports.en(key()); }
    String hint() { return Reports.t(kind.equals("request") ? "report.hint.request" : "report.hint.problem"); }
    @Override public String toString() { return label(); }
  }

  static Category[] categories() {
    return Reports.host.categories().stream().map(Category::new).toArray(Category[]::new);
  }

  static Category of(String id) { return new Category(id); }

  static JDialog shown;
  private static MenuItemProxy item;

  static void install() {
    if (item != null) return;
    item = new MenuItemProxy(new AbstractAction(Reports.t("report.menu")) {
      @Override public void actionPerformed(ActionEvent e) { open(); }
    });
    MenuManager.getInstance().addToSection("Documentation.Module", item);
  }

  static void uninstall() {
    if (item != null) MenuManager.getInstance().removeFromSection("Documentation.Module", item);
    item = null;
    if (shown != null) shown.dispose();
    shown = null;
  }

  /** The issue's title: "[prefix] &lt;category&gt;: &lt;first line of the text, up to 70 characters&gt;". */
  static String title(Category c, String text) {
    String first = text == null ? "" : text.trim().split("\\R", 2)[0].trim();
    if (first.length() > 70) first = first.substring(0, 70).replaceAll("\\s+\\S*$", "") + "...";
    return "[" + Reports.host.prefix() + "] " + c.english().replaceAll(":.*", "") + (first.isEmpty() ? "" : ": " + first);
  }

  /**
   * The issue's fields (vassal-module-issues' forms): a problem as what happened (its category first), where in the
   * game and the environment; a request as the request (where it was sent from) and the environment.
   */
  static Map<String, String> fields(Category c, String text, String where, String environment) {
    final Map<String, String> f = new LinkedHashMap<>();
    final String t = text == null ? "" : text.trim(), w = where == null ? "" : where.trim();
    if (c.kind.equals("request")) {
      f.put("request", t + (w.isEmpty() ? "" : "\n\n(Sent from: " + w + ")"));
    } else {
      f.put("what-happened", "Category: " + c.english() + "\n\n" + t);
      f.put("scenario", Reports.host.scenario());
      f.put("game-state", w);
    }
    f.put("environment", environment == null ? "" : environment);
    return f;
  }

  /** Sends (or saves) a report from the form. Off the UI thread. */
  static String deliver(Category c, String text, String where, String env, String email, File logs) {
    return Reports.deliver(c.kind, title(c, text), fields(c, text, where, env), email, logs);
  }

  static void open() {
    if (Reports.host.testing()) return;
    final GameModule gm = GameModule.getGameModule();
    final JDialog d = new JDialog(gm.getPlayerWindow(), Reports.t("report.title"), false);
    final JPanel p = new JPanel(new GridBagLayout());
    p.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    final GridBagConstraints c = new GridBagConstraints();
    c.gridx = 0; c.gridy = 0; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.anchor = GridBagConstraints.WEST;
    c.insets = new Insets(0, 0, 6, 0);

    p.add(label(Reports.t("report.intro")), c);
    c.gridy++; p.add(label(Reports.t("report.about")), c);
    final Category[] cats = categories();
    final JComboBox<Category> kind = new JComboBox<>(cats);
    c.gridy++; p.add(kind, c);
    final JLabel hint = label(cats[0].hint());
    c.gridy++; p.add(hint, c);
    final JTextArea text = new JTextArea(7, 48);
    text.setLineWrap(true); text.setWrapStyleWord(true);
    c.gridy++; c.weighty = 1; c.fill = GridBagConstraints.BOTH; p.add(new JScrollPane(text), c);
    c.weighty = 0; c.fill = GridBagConstraints.HORIZONTAL;
    final JTextArea whereBox = new JTextArea(Reports.host.whereNow(), 2, 48);
    whereBox.setLineWrap(true); whereBox.setWrapStyleWord(true);
    c.gridy++; p.add(label(Reports.t("report.where")), c);
    c.gridy++; p.add(new JScrollPane(whereBox), c);
    final File logs = Reports.logsFolder();
    final JCheckBox attach = new JCheckBox(Reports.wrap(logs == null ? Reports.t("report.noLogs") : Reports.t("report.attachLogs", logs.getName())), logs != null);
    attach.setEnabled(logs != null);
    c.gridy++; p.add(attach, c);
    c.gridy++; p.add(label(Reports.t("report.email")), c);
    final JTextField email = new JTextField(Reports.prefs().get("email", ""));
    c.gridy++; p.add(email, c);
    c.gridy++; p.add(label(Reports.t("report.public")), c);
    kind.addActionListener(e -> hint.setText(Reports.wrap(((Category) kind.getSelectedItem()).hint())));

    final JButton send = new JButton(Reports.t("report.send")), cancel = new JButton(Reports.t("report.cancel"));
    final JPanel buttons = new JPanel(); buttons.add(send); buttons.add(cancel);
    cancel.addActionListener(e -> d.dispose());
    send.addActionListener(e -> {
      if (text.getText().trim().isEmpty()) { text.requestFocusInWindow(); hint.setText(Reports.wrap(Reports.t("report.empty"))); return; }
      final Category cat = (Category) kind.getSelectedItem();
      final String mail = email.getText().trim();
      if (mail.isEmpty()) Reports.prefs().remove("email"); else Reports.prefs().put("email", mail);
      send.setEnabled(false); send.setText(Reports.t("report.sending"));
      Reports.lastResult = "";
      final String body = text.getText(), at = whereBox.getText().trim(), env = Reports.environment();
      final File withLogs = attach.isSelected() ? logs : null;
      if (withLogs != null) Reports.writeLogNow();
      final Thread t = new Thread(() -> {
        final String outcome = deliver(cat, body, at, env, mail, withLogs);
        SwingUtilities.invokeLater(() -> { d.dispose(); Reports.answer(outcome, "report.sent"); });
      }, Reports.host.name() + " report");
      t.setDaemon(true); t.start();
    });

    d.getContentPane().add(p, BorderLayout.CENTER);
    d.getContentPane().add(buttons, BorderLayout.SOUTH);
    d.pack();
    d.setMinimumSize(new Dimension(520, d.getHeight()));
    d.setLocationRelativeTo(gm.getPlayerWindow());
    d.setVisible(true);
    shown = d;
    text.requestFocusInWindow();
  }

  static JLabel label(String html) { return new JLabel(Reports.wrap(html)); }
}
