package vmcore;

import VASSAL.build.GameModule;
import VASSAL.command.Command;
import VASSAL.build.module.GameComponent;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.Timer;

/**
 * The test report (Mark, 6 Dec 2026: "give the player a one stop shop. prompt to report to github when they close a game
 * or the game crashes. Except games that end normally (close) with no actions taken. at that point report everything
 * logged in a single github issue (test report)"; "a prompt - with opportunity to enter email address ... and any
 * summary / further comments on the play test. The report should go automatically if the player confirms").
 * <p>
 * When a game that saw play (its log has steps) is closed, and when the module hits an error of its own during a game,
 * the player is asked whether to send a test report: a box for a summary or further comments, an optional email
 * (remembered, never in the issue), Send or Don't send. Sending goes at once, with no GitHub account (see
 * {@link Reports}), as kind "test": its title is the game's log name, the same on every player's computer, so the first
 * copy opens the game's issue and each other player's copy is a comment on it. It holds the summary, every #comment
 * note from the game's chat, the scenario, where the game stood, the module, Vassal and computer versions, the error's
 * trace after a crash, and the game's log folder zipped (kept privately for the developers). One report per game and
 * occasion: after a crash's report, closing the game asks again only if play went on.
 */
public final class TestReport implements GameComponent, VASSAL.command.CommandEncoder {
  private TestReport() { }

  /**
   * Once one player has sent a game's test report, nobody is asked again for that game (Mark, 6 Dec 2026: "once one
   * player reports, stop prompting. (per game)"): the games reported are remembered on this computer, and the sender's
   * Vassal tells the other players' (a {@link Sent} command, also kept in the game's log, so a game by email learns it
   * too).
   */
  static final java.util.Set<String> REPORTED = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>());
  static final String PREFIX = "vmcoreTestReport\t";
  static final int KEEP = 200;

  static void loadReported() {
    REPORTED.clear();
    for (String g : Reports.prefs().get("reportedGames", "").split("\n")) if (!g.isEmpty()) REPORTED.add(g);
  }

  /** Notes a game as reported, here and in this computer's preferences (the last 200 games). */
  static void markReported(String game) {
    if (game == null || game.isEmpty()) return;
    REPORTED.add(game);
    final java.util.List<String> all = new java.util.ArrayList<>(REPORTED);
    final String keep = String.join("\n", all.subList(Math.max(0, all.size() - KEEP), all.size()));
    try { Reports.prefs().put("reportedGames", keep.length() > 7000 ? keep.substring(keep.length() - 7000) : keep); } catch (RuntimeException e) { /* this session only */ }
  }

  static boolean reported(String game) { return REPORTED.contains(game); }

  /** Forgets a game (the tests' own). */
  static void forget(String game) {
    REPORTED.remove(game);
    try { Reports.prefs().put("reportedGames", String.join("\n", new java.util.ArrayList<>(REPORTED))); } catch (RuntimeException e) { /* fine */ }
  }

  /** "Player sent this game's test report": the other players' Vassal stops asking about the game. */
  static final class Sent extends Command {
    final String game, who, issue;
    Sent(String game, String who, String issue) { this.game = game; this.who = who; this.issue = issue; }
    @Override protected void executeCommand() { markReported(game); }
    @Override protected Command myUndoCommand() { return null; }
  }

  @Override public Command decode(String s) {
    if (s == null || !s.startsWith(PREFIX)) return null;
    final String[] p = s.substring(PREFIX.length()).split("\t", -1);
    return new Sent(p[0], p.length > 1 ? p[1] : "", p.length > 2 ? p[2] : "");
  }

  @Override public String encode(Command c) {
    if (!(c instanceof Sent)) return null;
    final Sent t = (Sent) c;
    return PREFIX + clean(t.game) + "\t" + clean(t.who) + "\t" + clean(t.issue);
  }

  static String clean(String s) { return s == null ? "" : s.replace('\t', ' ').replace('\n', ' '); }

  /** Tells the other players (and the game's log, while the game is open) that this game's report has gone. */
  static void tellOthers(String game, String issue) {
    try {
      final GameModule gm = GameModule.getGameModule();
      final Object n = gm.getPrefs().getValue(GameModule.REAL_NAME);
      final Sent c = new Sent(game, n == null ? "" : n.toString(), issue);
      if (Reports.gameOpen()) gm.sendAndLog(c);
      else if (gm.getServer() != null && gm.getServer().isConnected()) gm.getServer().sendToOthers(c);
    } catch (RuntimeException e) { /* the others may be asked too */ }
  }

  private static TestReport installed;
  private static Timer watch;
  private static Thread.UncaughtExceptionHandler before;

  /** The game as last seen while open (GameLogs ends its log before this hears the game close). */
  static volatile int steps;
  static volatile File log;
  static volatile String where = "";
  /** The steps when a report was last sent for this game (-1: none). */
  static volatile int reportedAt = -1;
  /** An error of the module's own during this game, not yet reported. */
  static volatile Throwable crash;
  static volatile boolean asking;

  static void install() {
    if (installed != null) return;
    installed = new TestReport();
    loadReported();
    GameModule.getGameModule().addCommandEncoder(installed);
    GameModule.getGameModule().getGameState().addGameComponent(installed);
    watch = new Timer(2000, e -> look());
    watch.start();
    before = Thread.getDefaultUncaughtExceptionHandler();
    Thread.setDefaultUncaughtExceptionHandler((th, ex) -> {
      try { crashed(ex); } catch (Throwable ignored) { /* never in the way */ }
      if (before != null) before.uncaughtException(th, ex);
    });
  }

  static void uninstall() {
    if (installed == null) return;
    GameModule.getGameModule().getGameState().removeGameComponent(installed);
    GameModule.getGameModule().removeCommandEncoder(installed);
    installed = null;
    if (watch != null) watch.stop();
    watch = null;
  }

  /** Notes the game's log, its steps and where it stands (every 2 seconds while a game is open). */
  static void look() {
    if (!Reports.gameOpen()) return;
    final GameLogs g = GameLogs.get();
    if (g == null) return;
    steps = g.steps();
    if (g.current() != null) log = g.current();
    try { where = Reports.host.whereNow(); } catch (RuntimeException e) { /* as it was */ }
  }

  /** Whether closing this game asks for a report: play happened, and not all of it already reported. */
  static boolean worthAsking(int stepsSeen, int reported) { return stepsSeen > 0 && stepsSeen > reported; }

  @Override
  public void setup(boolean gameStarting) {
    if (gameStarting) { steps = 0; log = null; where = ""; reportedAt = -1; crash = null; return; }
    // the game is closing: GameLogs (first of the game's components) has just written its log
    final int s = steps;
    final File l = log;
    final String w = where;
    final Throwable c = crash;
    final int r = reportedAt;
    steps = 0; log = null; crash = null; reportedAt = -1;
    if (c == null && !worthAsking(s, r)) return;
    ask(c != null, s, l, w, c);
  }

  @Override public Command getRestoreCommand() { return null; }

  /** An uncaught error: if it is the module's own and a game is open, the player is offered a report (once). */
  static void crashed(Throwable e) {
    if (Reports.host == null || !Reports.host.ours(e) || !Reports.gameOpen() || crash != null) return;
    crash = e;
    javax.swing.SwingUtilities.invokeLater(() -> {
      look();
      final Throwable c = crash;
      if (c == null || asking) return;
      ask(true, steps, log, where, c);
      crash = null;
      reportedAt = steps;
    });
  }

  /** The game's name for the issue: its log's name without .vlog or a later session's -N, the same for every player. */
  static String gameName(File l) {
    if (l == null) return "a game";
    return l.getName().replaceAll("(?i)\\.vlog$", "").replaceAll("-\\d{1,3}$", "");
  }

  static String title(File l) { return "[" + Reports.host.prefix() + "] Test report: " + gameName(l); }

  /** The #comment notes from a game's chat files (each "&lt;log&gt; chat.txt" in its folder). */
  static String comments(File folder) {
    final StringBuilder b = new StringBuilder();
    final File[] chats = folder == null ? null : folder.listFiles(f -> f.getName().endsWith(" chat.txt"));
    if (chats == null) return "";
    java.util.Arrays.sort(chats);
    for (File f : chats) {
      try {
        for (String line : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8))
          if (line.contains("#comment")) b.append(line.substring(line.indexOf("#comment")).trim()).append('\n');
      } catch (Exception e) { /* left out */ }
    }
    return b.toString().trim();
  }

  static String trace(Throwable e) {
    if (e == null) return "";
    final StringWriter w = new StringWriter();
    e.printStackTrace(new PrintWriter(w));
    return w.toString();
  }

  /** The test report's fields (the service's test form): summary, comments, scenario, environment, game state, trace. */
  static Map<String, String> fields(String summary, File folder, String w, int stepsSeen, boolean crashed, Throwable e, String env) {
    final Map<String, String> f = new LinkedHashMap<>();
    final String s = summary == null ? "" : summary.trim();
    f.put("what-happened", (crashed ? "The module hit an error during the game.\n\n" : "")
      + (s.isEmpty() ? "(No summary given.)" : s));
    f.put("comments", comments(folder));
    f.put("scenario", Reports.host.scenario());
    f.put("environment", env);
    f.put("game-state", (w == null || w.isEmpty() ? "" : w + "; ") + stepsSeen + " steps logged; "
      + (crashed ? "sent after an error" : "sent on closing the game"));
    f.put("debug", trace(e));
    return f;
  }

  /** Sends the test report (or saves it). Off the UI thread. */
  static String deliver(String summary, String email, File l, String w, int stepsSeen, Throwable e) {
    final File folder = l == null ? Reports.logsFolder() : l.getParentFile();
    return Reports.deliver("test", title(l), fields(summary, folder, w, stepsSeen, e != null, e, Reports.environment()), email, folder);
  }

  /** The offer: a summary box, the email, Send or Don't send; sending goes at once, the window waiting till it's done. */
  static void ask(boolean crashed, int stepsSeen, File l, String w, Throwable e) {
    if (Reports.host == null || Reports.host.testing() || asking || (l != null && reported(gameName(l)))) return;
    asking = true;
    try {
      if (l != null) Reports.writeLogNow();
      final GameModule gm = GameModule.getGameModule();
      final JDialog d = new JDialog(gm.getPlayerWindow(), Reports.t(crashed ? "test.titleCrash" : "test.title"), true);
      final JPanel p = new JPanel(new GridBagLayout());
      p.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
      final GridBagConstraints c = new GridBagConstraints();
      c.gridx = 0; c.gridy = 0; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.anchor = GridBagConstraints.WEST;
      c.insets = new Insets(0, 0, 6, 0);
      p.add(label(Reports.t(crashed ? "test.introCrash" : "test.intro")), c);
      c.gridy++; p.add(label(Reports.t("test.summary")), c);
      final JTextArea text = new JTextArea(6, 48);
      text.setLineWrap(true); text.setWrapStyleWord(true);
      c.gridy++; c.weighty = 1; c.fill = GridBagConstraints.BOTH; p.add(new JScrollPane(text), c);
      c.weighty = 0; c.fill = GridBagConstraints.HORIZONTAL;
      c.gridy++; p.add(label(Reports.t("report.email")), c);
      final JTextField email = new JTextField(Reports.prefs().get("email", ""));
      c.gridy++; p.add(email, c);
      c.gridy++; p.add(label(Reports.t("test.private")), c);
      final JButton send = new JButton(Reports.t("test.send")), skip = new JButton(Reports.t("test.skip"));
      final JPanel buttons = new JPanel(); buttons.add(send); buttons.add(skip);
      final String[] outcome = {null};
      skip.addActionListener(ev -> d.dispose());
      send.addActionListener(ev -> {
        final String mail = email.getText().trim();
        if (mail.isEmpty()) Reports.prefs().remove("email"); else Reports.prefs().put("email", mail);
        send.setEnabled(false); skip.setEnabled(false); send.setText(Reports.t("report.sending"));
        final String summary = text.getText(), env = Reports.environment();
        // the window stays (modal) until the report has gone, so closing Vassal straight after doesn't cut it off
        new SwingWorker<String, Void>() {
          @Override protected String doInBackground() { return deliver(summary, mail, l, w, stepsSeen, e); }
          @Override protected void done() {
            try { outcome[0] = get(); } catch (Exception ex) { outcome[0] = "saved nowhere\n" + ex.getMessage(); }
            if (outcome[0].startsWith("sent") && l != null) { markReported(gameName(l)); tellOthers(gameName(l), outcome[0].split(" ")[1]); }
            d.dispose();
          }
        }.execute();
      });
      d.getContentPane().add(p, BorderLayout.CENTER);
      d.getContentPane().add(buttons, BorderLayout.SOUTH);
      d.pack();
      d.setMinimumSize(new Dimension(520, d.getHeight()));
      d.setLocationRelativeTo(gm.getPlayerWindow());
      d.setVisible(true);   // modal: returns when sent or skipped
      if (outcome[0] != null) Reports.answer(outcome[0], "test.sent");
    } finally {
      asking = false;
    }
  }

  static JLabel label(String html) { return new JLabel(Reports.wrap(html)); }
}
