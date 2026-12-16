package vmcore;

import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.swing.SwingUtilities;

/**
 * Reports from inside a module to the public issues repo, with no GitHub account (Mark, 6 Dec 2026: "no github account
 * required is the requirement"; "give the player a one stop shop"). Made in Waterloo 200 (v0.34.9-v0.34.12) to be
 * lifted into core as it is: everything game-specific is behind {@link Host}, which the module installs.
 * <ul>
 *   <li>{@link ReportForm}: Help › Report an issue or request (kind problem or request; the issue is public).</li>
 *   <li>{@link TestReport}: when a game that saw play is closed, or after a crash, an offer to send a test report (kind
 *       test; one issue per game, every player's copy a comment on it; its files kept privately).</li>
 * </ul>
 * Both go through the report service (https://dice.commandsandcolors.workers.dev, repo RiverWanderer-Vassal/fairplay-service:
 * POST /reports, PUT each file, POST /reports/{id}/submit; the module carries no secret; the service must list the
 * module's id). The game's log folder goes with them, zipped (5 MB at most, the service's limit for a zip). A report
 * that can't be sent is saved in &lt;logs folder&gt;/Reports and put on the clipboard. The optional email is remembered on
 * the computer (preferences) and goes to the service privately, never into the issue. What is sent is in English; the
 * windows are in the player's language (Host.t), with the English below as the default for any text a module lacks.
 */
public final class Reports {
  private Reports() { }

  /** What a module tells the reports. Override what differs; the defaults suit a module with GameLogs installed. */
  public abstract static class Host {
    /** The service's id for the module, e.g. "Waterloo200" (the service's MODULES). */
    public abstract String module();
    /** The module's name for players, e.g. "Waterloo 200". */
    public abstract String name();
    /** The short tag at the start of an issue's title, e.g. "waterloo200". */
    public abstract String prefix();
    /** A text in the player's language, its {n} filled; null (or the key itself) when the module has none. */
    public String t(String key, Object... args) { return null; }
    /** The same text in English (for what is sent); null when the module has none. */
    public String en(String key, Object... args) { return null; }
    /** The player's language code. */
    public String lang() { return java.util.Locale.getDefault().getLanguage(); }
    /** Where the player is in the game, in English ("Turn 3, Impulse phase"), or "No game open". */
    public String whereNow() { return gameOpen() ? "" : "No game open"; }
    /** The scenario or setup being played, in English ("" when it has none). */
    public String scenario() { return ""; }
    /** The categories of Help › Report: ids (texts report.cat.&lt;id&gt;), "request" being the feature request. */
    public List<String> categories() { return List.of("rules", "moves", "screen", "install", "other", "request"); }
    /** The preferences node for the email, e.g. "waterloo200/report". */
    public String prefsNode() { return prefix() + "/report"; }
    /** The system property naming the service's address ("off": only save), e.g. "waterloo200.reportRelay". */
    public String relayProperty() { return prefix() + ".reportRelay"; }
    /** True while the module's tests run (core's VassalTest sets vmcore.test): no window is ever shown. */
    public boolean testing() { return Boolean.getBoolean("vmcore.test") || java.awt.GraphicsEnvironment.isHeadless(); }
    /** Whether a class in this stack trace is the module's own (a crash worth a report). */
    public boolean ours(Throwable e) {
      for (Throwable c = e; c != null; c = c.getCause())
        for (StackTraceElement s : c.getStackTrace())
          if (s.getClassName().startsWith("vmcore.") || s.getClassName().startsWith(prefix() + ".")) return true;
      return false;
    }
  }

  static Host host;

  /** Installs the reports for a module: Help › Report an issue or request, and the test report on closing a game. */
  public static void install(Host h) {
    host = h;
    ReportForm.install();
    TestReport.install();
  }

  public static void uninstall() {
    ReportForm.uninstall();
    TestReport.uninstall();
  }

  public static Host host() { return host; }

  static final String HOME = "https://dice.commandsandcolors.workers.dev";
  /** The service's limit for a zip (fairplay-service src/reports.js FILE_LIMIT). */
  static final int ZIP_LIMIT = 5 << 20;
  /** The logs file's name in the issue. */
  static String zipName() { return host.name() + " game logs.zip"; }

  static Preferences prefs() { return Preferences.userRoot().node(host.prefsNode()); }

  static String relay() {
    final String b = System.getProperty(host.relayProperty());
    return b != null && !b.trim().isEmpty() ? b.trim().replaceAll("/+$", "") : HOME;
  }

  static boolean gameOpen() {
    try { return VASSAL.build.GameModule.getGameModule().getGameState().isGameStarted(); } catch (RuntimeException e) { return false; }
  }

  // ------------------------------------------------------------------ words

  /** The English for every report text: what a module without its own translation shows. */
  static final Map<String, String> EN = new HashMap<>();
  static {
    final String[][] w = {
      {"report.menu", "Report an issue or request..."},
      {"report.title", "Report an issue or request"},
      {"report.intro", "Report a problem with this module, or ask for something. You don't need a GitHub account."},
      {"report.about", "What is it about?"},
      {"report.cat.rules", "A rule: a check, a warning or how a rule is played"},
      {"report.cat.moves", "Moving or placing pieces"},
      {"report.cat.battle", "Battles, hits and losses"},
      {"report.cat.bot", "The bot (the computer opponent)"},
      {"report.cat.screen", "The map, views, sounds or on-screen text"},
      {"report.cat.install", "Installing, opening, saving or loading"},
      {"report.cat.other", "Something else"},
      {"report.cat.request", "A request: something the module could add or do better"},
      {"report.hint.problem", "What you did, what happened, and what you expected."},
      {"report.hint.request", "What you would like, and where it would help you."},
      {"report.where", "Where you were in the game (filled in for you; change it if it's wrong):"},
      {"report.email", "Your email (optional): it helps if we have a question. It is kept private and remembered on this computer."},
      {"report.public", "The report becomes a public issue on GitHub: your text, the category, where you were, and the module, Vassal, Java and computer versions. Your email is not in the issue: only the module's maintainer can see it, to answer you."},
      {"report.send", "Send"},
      {"report.sending", "Sending..."},
      {"report.cancel", "Cancel"},
      {"report.empty", "Please say what happened, or what you would like."},
      {"report.sent.title", "Report sent"},
      {"report.sent", "Thank you. Your report is issue {0}:<br>{1}"},
      {"report.logs.kept", "They are kept in {0}"},
      {"report.saved.title", "Report saved"},
      {"report.saved", "The report couldn't be sent just now, so it has been saved on this computer as<br>{0}<br><br>It is also on the clipboard, ready to paste into an email or a message to the module's maintainer."},
      {"report.attachLogs", "Attach this game's logs ({0}) so the problem can be replayed. The issue links to them publicly, and they show the players' names."},
      {"report.noLogs", "No game logs found to attach."},
      {"test.title", "Send a test report?"},
      {"test.titleCrash", "Something went wrong: send a report?"},
      {"test.intro", "Thank you for playing. Send a test report on this game to the module's developers? It goes automatically, with no GitHub account: the game's log, your #comment notes, where the game stood, and the module, Vassal and computer versions."},
      {"test.introCrash", "The module hit an error. Send a report so it can be fixed? It goes automatically, with no GitHub account: what went wrong, the game's log, your #comment notes, where the game stood, and the module, Vassal and computer versions."},
      {"test.summary", "A summary, or anything more about this play test (optional):"},
      {"test.private", "The report becomes an issue on GitHub; the game's log files are kept privately for the developers. Your email is not in the issue."},
      {"test.send", "Send the report"},
      {"test.skip", "Don't send"},
      {"test.sent", "Thank you. Your test report is issue {0}:<br>{1}"},
    };
    for (String[] p : w) EN.put(p[0], p[1]);
  }

  static String fill(String s, Object... args) {
    for (int i = 0; i < args.length; i++) s = s.replace("{" + i + "}", String.valueOf(args[i]));
    return s;
  }

  /** A text in the player's language: the module's, else the English default. */
  static String t(String key, Object... args) {
    final String s = host == null ? null : host.t(key, args);
    if (s != null && !s.equals(key)) return s;
    return fill(EN.getOrDefault(key, key), args);
  }

  /** A text in English (for what is sent): the module's English, else the default. */
  static String en(String key, Object... args) {
    final String s = host == null ? null : host.en(key, args);
    if (s != null && !s.equals(key)) return s;
    return fill(EN.getOrDefault(key, key), args);
  }

  /** Wraps, never truncates (Mark's standing rule). */
  static String wrap(String html) { return "<html><body style='width:420px'>" + html + "</body></html>"; }

  /** Module, Vassal, Java and computer. */
  static String environment() {
    String v = "";
    try { v = VASSAL.build.GameModule.getGameModule().getGameVersion(); } catch (RuntimeException e) { /* none */ }
    return host.name() + " " + v + ", Vassal " + VASSAL.Info.getVersion() + ", Java " + System.getProperty("java.version")
      + ", " + System.getProperty("os.name") + " " + System.getProperty("os.version") + ", language " + host.lang();
  }

  // ------------------------------------------------------------------ the game's logs

  /** The game's log folder: the game being played, else the last game logged (newest folder); null when none. */
  static File logsFolder() {
    try {
      final GameLogs g = GameLogs.get();
      if (g == null) return null;
      final File cur = g.current();
      if (cur != null && cur.getParentFile() != null && !cur.getParentFile().equals(g.folder())) return cur.getParentFile();
      return newestGame(g.folder());
    } catch (RuntimeException e) { return null; }
  }

  static File newestGame(File root) {
    final File[] dirs = root == null ? null : root.listFiles(f -> f.isDirectory() && !f.getName().startsWith(".") && !f.getName().equals("Reports"));
    if (dirs == null || dirs.length == 0) return null;
    File best = dirs[0];
    for (File d : dirs) if (d.lastModified() > best.lastModified()) best = d;
    return best;
  }

  /** Writes the game's log to its file now, so the zip holds the game up to this moment. */
  static void writeLogNow() {
    try { final GameLogs g = GameLogs.get(); if (g != null) g.writeNow(); } catch (RuntimeException e) { /* sent as it is */ }
  }

  /**
   * The game's log folder zipped (its files, not its pictures), within the service's 5 MB: if all of them are too big,
   * only the logs (.vlog) and the text files (chat, battle, report); if still too big, null.
   */
  static byte[] zipLogs(File dir) throws java.io.IOException {
    if (dir == null) return null;
    final File[] files = dir.listFiles(f -> f.isFile() && !f.getName().startsWith(".") && !f.getName().matches("(?i).+\\.(jpe?g|png|gif)"));
    if (files == null || files.length == 0) return null;
    java.util.Arrays.sort(files);
    for (int pass = 0; pass < 2; pass++) {
      final ByteArrayOutputStream b = new ByteArrayOutputStream();
      try (ZipOutputStream z = new ZipOutputStream(b)) {
        for (File f : files) {
          if (pass == 1 && !f.getName().matches("(?i).+\\.(vlog|txt|md)")) continue;
          z.putNextEntry(new ZipEntry(f.getName()));   // flat, as the C&C UE modules write it
          Files.copy(f.toPath(), z);
          z.closeEntry();
        }
      }
      if (b.size() <= ZIP_LIMIT) return b.toByteArray();
    }
    return null;
  }

  // ------------------------------------------------------------------ sending

  /** The last result, for the tests: "sent #N url", "saved path\nwhy" or "" while sending. */
  static volatile String lastResult = "";

  /**
   * Sends a report: kind (problem, request or test), title, fields (empty ones left out), email ("" for none), the
   * game's log folder (null for none). Returns "sent #N url", or "saved path\nwhy" when it couldn't be sent. Off the UI thread.
   */
  static String deliver(String kind, String title, Map<String, String> fields0, String email, File logs) {
    filesNote = "";
    final Map<String, String> fields = new LinkedHashMap<>(fields0);
    byte[] zip = null;
    String note = "";
    try { zip = zipLogs(logs); } catch (Exception ex) { note = "The game's logs could not be zipped: " + ex.getMessage(); }
    if (logs != null && zip == null && note.isEmpty()) note = "The game's logs were larger than 5 MB, so they were not attached.";
    if (logs == null) note = "No game logs attached.";
    final String main = kind.equals("request") ? "request" : "what-happened";
    if (zip == null) fields.put(main, fields.getOrDefault(main, "") + "\n\n(" + note + ")");
    String why;
    if ("off".equals(relay())) why = "sending is off";
    else {
      try {
        final StringBuilder js = new StringBuilder("{\"module\":").append(q(host.module())).append(",\"kind\":").append(q(kind))
          .append(",\"title\":").append(q(title)).append(",\"fields\":{");
        boolean first = true;
        for (Map.Entry<String, String> e : fields.entrySet()) {
          if (e.getValue() == null || e.getValue().isEmpty()) continue;
          if (!first) js.append(',');
          first = false;
          js.append(q(e.getKey())).append(':').append(q(e.getValue()));
        }
        js.append('}');
        if (email != null && !email.isEmpty()) js.append(",\"email\":").append(q(email));
        js.append(",\"files\":[").append(zip == null ? "" : "{\"name\":" + q(zipName()) + "}").append("]}");
        final String created = call(relay() + "/reports", js.toString(), null);
        final String id = str(created, "reportId"), token = str(created, "uploadToken");
        if (id == null || token == null) throw new java.io.IOException("unexpected answer");
        String submit = "{}";
        if (zip != null) {
          final String up = str(created, "url");
          // a file the service won't take (refused, its storage full) still lets the report go, without it; but the issue
          // says why (the service shows "note" under Files; an older service ignores it) and the zip is kept here
          try { put(up != null ? up : relay() + "/reports/" + id + "/files/" + zipName().replace(" ", "%20"), zip, token); }
          catch (java.io.IOException ex) {
            filesNote = "logs not attached: " + (ex.getMessage() == null ? "no answer" : ex.getMessage());
            submit = "{\"note\":" + q("(" + filesNote + ")") + "}";
            keepZip(zip);
          }
        }
        final String done = call(relay() + "/reports/" + id + "/submit", submit, token);
        final int n = num(done, "issue");
        final String url = str(done, "url");
        return lastResult = "sent #" + n + (url == null ? "" : " " + url);
      } catch (Exception ex) { why = ex.getMessage(); }
    }
    final StringBuilder plain = new StringBuilder(title).append("\n\n");
    for (Map.Entry<String, String> e : fields.entrySet())
      if (e.getValue() != null && !e.getValue().isEmpty()) plain.append(e.getKey()).append(":\n").append(e.getValue()).append("\n\n");
    final String text = plain.toString().trim() + "\n";
    try {
      final File dir = savedFolder();
      dir.mkdirs();
      final File f = new File(dir, "Report " + new SimpleDateFormat("yyyy-MM-dd HHmmss").format(new Date()) + ".txt");
      Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
      if (zip != null) Files.write(new File(dir, f.getName().replace(".txt", " game logs.zip")).toPath(), zip);
      SwingUtilities.invokeLater(() -> {
        try { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null); } catch (Exception ignored) { }
      });
      return lastResult = "saved " + f.getPath() + "\n" + why;
    } catch (Exception ex) {
      return lastResult = "saved nowhere\n" + ex.getMessage();
    }
  }

  /** Why the last report's logs did not reach the service ("" when they did or none were sent), for the tests. */
  static volatile String filesNote = "";
  /** The last zip kept by {@link #keepZip} (the tests delete it). */
  static volatile File keptZip;

  /** A zip the service refused, kept beside the saved reports so the logs are not lost. */
  static void keepZip(byte[] zip) {
    try {
      final File dir = savedFolder();
      dir.mkdirs();
      final File f = new File(dir, "Report " + new SimpleDateFormat("yyyy-MM-dd HHmmss").format(new Date()) + " game logs.zip");
      Files.write(f.toPath(), zip);
      keptZip = f;
    } catch (Exception e) { /* nothing more to do */ }
  }

  /** Where a report that can't be sent is saved: beside the game logs. */
  static File savedFolder() {
    try {
      final GameLogs g = GameLogs.get();
      if (g != null) return new File(g.folder(), "Reports");
    } catch (RuntimeException e) { /* below */ }
    return new File(new File(GameLogs.documents(), GameLogs.PARENT), host.name() + "/Reports");
  }

  /** Tells the player how it went (on the UI thread). */
  static void answer(String outcome, String sentKey) {
    final java.awt.Frame w = VASSAL.build.GameModule.getGameModule().getPlayerWindow();
    if (outcome.startsWith("sent")) {
      final String[] p = outcome.split(" ", 3);
      final String missing = filesNote.isEmpty() ? "" : "<br><br>(" + filesNote + ". " + t("report.logs.kept", savedFolder().getPath()) + ")";
      javax.swing.JOptionPane.showMessageDialog(w, wrap(t(sentKey, p[1], p.length > 2 ? p[2] : "") + missing), t("report.sent.title"),
        javax.swing.JOptionPane.INFORMATION_MESSAGE);
    } else {
      final String file = outcome.substring(6).split("\n", 2)[0];
      javax.swing.JOptionPane.showMessageDialog(w, wrap(t("report.saved", file)), t("report.saved.title"), javax.swing.JOptionPane.WARNING_MESSAGE);
    }
  }

  // ---- the service: a little HTTP and JSON (as Weimar XE's ReportForm) ----
  static String call(String url, String body, String token) throws java.io.IOException {
    final HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    try {
      c.setRequestMethod("POST");
      c.setConnectTimeout(10000); c.setReadTimeout(30000);
      c.setRequestProperty("content-type", "application/json");
      c.setRequestProperty("user-agent", host.prefix() + " report client");
      if (token != null) c.setRequestProperty("x-upload-token", token);
      c.setDoOutput(true);
      final byte[] b = body.getBytes(StandardCharsets.UTF_8);
      c.setFixedLengthStreamingMode(b.length);
      try (OutputStream o = c.getOutputStream()) { o.write(b); }
      final int st = c.getResponseCode();
      final String reply = read(st >= 400 ? c.getErrorStream() : c.getInputStream());
      if (st >= 400) { final String err = str(reply, "error"); throw new java.io.IOException(err != null ? err : "HTTP " + st); }
      return reply;
    } finally { c.disconnect(); }
  }

  /** Uploads one file to the address the service gave for it. */
  static void put(String url, byte[] data, String token) throws java.io.IOException {
    final HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    try {
      c.setRequestMethod("PUT");
      c.setConnectTimeout(10000); c.setReadTimeout(60000);
      c.setRequestProperty("content-type", "application/zip");
      c.setRequestProperty("user-agent", host.prefix() + " report client");
      c.setRequestProperty("x-upload-token", token);
      c.setDoOutput(true);
      c.setFixedLengthStreamingMode(data.length);
      try (OutputStream o = c.getOutputStream()) { o.write(data); }
      final int st = c.getResponseCode();
      final String reply = read(st >= 400 ? c.getErrorStream() : c.getInputStream());
      if (st >= 400) { final String err = str(reply, "error"); throw new java.io.IOException(err != null ? err : "HTTP " + st); }
    } finally { c.disconnect(); }
  }

  static String read(InputStream in) throws java.io.IOException {
    if (in == null) return "";
    try (InputStream i = in) { final ByteArrayOutputStream b = new ByteArrayOutputStream(); i.transferTo(b); return b.toString("UTF-8"); }
  }

  static String str(String json, String key) {
    final Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json == null ? "" : json);
    return m.find() ? m.group(1).replace("\\/", "/").replace("\\\"", "\"") : null;
  }

  static int num(String json, String key) {
    final Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(\\d+)").matcher(json == null ? "" : json);
    return m.find() ? Integer.parseInt(m.group(1)) : 0;
  }

  static String q(String s) {
    final StringBuilder b = new StringBuilder("\"");
    for (char ch : s.toCharArray()) {
      switch (ch) {
        case '"': b.append("\\\""); break;
        case '\\': b.append("\\\\"); break;
        case '\n': b.append("\\n"); break;
        case '\r': b.append("\\r"); break;
        case '\t': b.append("\\t"); break;
        default: if (ch < 0x20) b.append(String.format("\\u%04x", (int) ch)); else b.append(ch);
      }
    }
    return b.append('"').toString();
  }
}
