// CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
import VASSAL.build.GameModule;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Every module's logs and reports (docs/core-rules.md, "Reporting problems and test reports"; Mark, 6 Dec 2026: "no
 * github account required is the requirement", "give the player a one stop shop"), run by VassalTest after the game's
 * own checks. Knows no game: everything comes from the module's vmcore.Reports.Host. A local stand-in plays the report
 * service; nothing is sent anywhere and no window opens.
 */
final class CheckReports extends VassalTest {
  private CheckReports() { }

  static ClassLoader cl;
  static Method m(Class<?> c, String name, Class<?>... args) throws Exception {
    final Method x = c.getDeclaredMethod(name, args);
    x.setAccessible(true);
    return x;
  }

  static void run(GameModule gm) throws Exception {
    final Class<?> rep;
    try { rep = gm.getDataArchive().loadClass("vmcore.Reports"); cl = rep.getClassLoader(); }
    catch (ClassNotFoundException | LinkageError e) { expect("Reports: vmcore.Reports in the module (core-rules, Reporting)", false, true); return; }
    final Object host = m(rep, "host").invoke(null);
    expect("Reports: the module installs them (vmcore.Reports.install in its addTo)", host != null, true);
    if (host == null) return;
    final Class<?> hc = Class.forName("vmcore.Reports$Host", true, cl);
    final String prefix = (String) hc.getMethod("prefix").invoke(host), name = (String) hc.getMethod("name").invoke(host);
    final String relayProp = (String) hc.getMethod("relayProperty").invoke(host);
    System.out.println("reports: module " + hc.getMethod("module").invoke(host) + ", " + name);
    expect("Reports: no window under test", hc.getMethod("testing").invoke(host), true);
    logs(gm);

    final Class<?> form = Class.forName("vmcore.ReportForm", true, cl), test = Class.forName("vmcore.TestReport", true, cl);
    @SuppressWarnings("unchecked") final List<String> cats = (List<String>) hc.getMethod("categories").invoke(host);
    expect("Report: a request among the categories", cats.contains("request"), true);
    final Object prob = m(form, "of", String.class).invoke(null, cats.get(0)), req = m(form, "of", String.class).invoke(null, "request");
    final Method title = m(form, "title", prob.getClass(), String.class);
    final Method fields = m(form, "fields", prob.getClass(), String.class, String.class, String.class);
    final Method deliver = m(form, "deliver", prob.getClass(), String.class, String.class, String.class, String.class, File.class);
    expect("Report: the title starts with the module's tag", ((String) title.invoke(null, prob, "It moved twice\nmore")).startsWith("[" + prefix + "] "), true);
    @SuppressWarnings("unchecked") final Map<String, String> f = (Map<String, String>) fields.invoke(null, prob, "It moved twice.", "Turn 2", "env");
    expect("Report: a problem's fields", f.containsKey("what-happened") && f.containsKey("environment"), true);
    @SuppressWarnings("unchecked") final Map<String, String> q = (Map<String, String>) fields.invoke(null, req, "Hints please.", "No game open", "env");
    expect("Report: a request's fields", String.join(",", q.keySet()), "request,environment");

    // a game's log folder: the log and chat zipped, its pictures left out
    final String g = prefix + "-AVsB-abc123";
    final File game = Files.createTempDirectory("reportlogs").resolve(g).toFile();
    game.mkdirs();
    final File vlog = new File(game, g + ".vlog");
    Files.write(vlog.toPath(), new byte[] {1, 2, 3});
    Files.write(new File(game, g + " chat.txt").toPath(), "<A> hello\n#comment (A, Turn 2): the bar hid the map\n".getBytes(StandardCharsets.UTF_8));
    Files.write(new File(game, g + ".jpg").toPath(), new byte[] {9});
    expect("Report logs: the log and chat zipped, no picture", String.join(",", zipNames((byte[]) m(rep, "zipLogs", File.class).invoke(null, game))),
      g + " chat.txt," + g + ".vlog");

    // the test report: asked only for a game that saw play; once one player has sent it, nobody is asked again
    final Method worth = m(test, "worthAsking", int.class, int.class);
    expect("Test report: one game, one name", m(test, "gameName", File.class).invoke(null, new File(game, g + "-2.vlog")), g);
    expect("Test report: not asked for a game closed with no actions", worth.invoke(null, 0, -1), false);
    expect("Test report: asked for a game that saw play", worth.invoke(null, 12, -1), true);
    expect("Test report: not asked again when nothing happened since a crash's report", worth.invoke(null, 12, 12), false);
    expect("Test report: the #comment notes from the chat", m(test, "comments", File.class).invoke(null, game), "#comment (A, Turn 2): the bar hid the map");
    final java.lang.reflect.Field inst = test.getDeclaredField("installed");
    inst.setAccessible(true);
    final VASSAL.command.CommandEncoder ce = (VASSAL.command.CommandEncoder) inst.get(null);
    expect("Test report: installed, telling every player when one has sent it", ce != null, true);
    final Method reported = m(test, "reported", String.class);
    final String other = prefix + "-BVsA-test" + System.nanoTime();
    expect("Test report: a game not yet reported", reported.invoke(null, other), false);
    final VASSAL.command.Command told = ce == null ? null : ce.decode("vmcoreTestReport\t" + other + "\tB\t#9");
    expect("Test report: another player's notice read", told != null, true);
    if (told != null) told.execute();
    expect("Test report: once told, that game counts as reported here", reported.invoke(null, other), true);
    m(test, "forget", String.class).invoke(null, other);

    final String was = System.getProperty(relayProp);
    System.setProperty(relayProp, "off");
    try {
      final String out = (String) deliver.invoke(null, prob, "Test report from the build", "Turn 1", "env", "", null);
      expect("Report: saved on the computer when it can't be sent", out.startsWith("saved ") && out.contains("Reports"), true);
      if (out.startsWith("saved ")) new File(out.substring(6).split("\n", 2)[0]).delete();

      final List<Map<String, Object>> calls = new CopyOnWriteArrayList<>();
      final boolean[] refuse = { false };
      final com.sun.net.httpserver.HttpServer srv = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
      final String base = "http://127.0.0.1:" + srv.getAddress().getPort();
      srv.createContext("/", ex -> {
        final byte[] in = ex.getRequestBody().readAllBytes();
        final String path = ex.getRequestURI().getRawPath();
        final Map<String, Object> call = new HashMap<>();
        call.put("path", path); call.put("body", in); call.put("token", String.valueOf(ex.getRequestHeaders().getFirst("x-upload-token")));
        calls.add(call);
        String reply = "{}";
        if (path.equals("/reports")) {
          final String b = new String(in, StandardCharsets.UTF_8);
          final java.util.regex.Matcher fm = java.util.regex.Pattern.compile("\"files\":\\[\\{\"name\":\"([^\"]+)\"").matcher(b);
          reply = "{\"reportId\":\"r1\",\"uploadToken\":\"tok\",\"uploads\":[" + (fm.find()
            ? "{\"name\":\"" + fm.group(1) + "\",\"url\":\"" + base + "/reports/r1/files/logs.zip\"}" : "") + "]}";
        } else if (path.equals("/reports/r1/submit")) reply = "{\"issue\":7,\"url\":\"https://example.org/7\"}";
        final boolean no = refuse[0] && path.contains("/files/");
        if (no) reply = "{\"error\":\"zip refused\"}";
        final byte[] b = reply.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(no ? 400 : 201, b.length);
        ex.getResponseBody().write(b);
        ex.close();
      });
      srv.start();
      System.setProperty(relayProp, base);
      try {
        expect("Report: sent with the game's logs", deliver.invoke(null, prob, "It moved twice.", "Turn 2", "env", "", game), "sent #7 https://example.org/7");
        expect("Report: create, upload, submit", paths(calls), "/reports,/reports/r1/files/logs.zip,/reports/r1/submit");
        expect("Report: the logs uploaded with the report's token", calls.size() > 1 ? calls.get(1).get("token") : null, "tok");
        calls.clear();
        final String sent = (String) m(test, "deliver", String.class, String.class, File.class, String.class, int.class, Throwable.class)
          .invoke(null, "Good game.", "tester@example.org", vlog, "Turn 4", 37, new IllegalStateException("boom"));
        expect("Test report: sent", sent, "sent #7 https://example.org/7");
        final String made = calls.isEmpty() ? "" : new String((byte[]) calls.get(0).get("body"), StandardCharsets.UTF_8);
        expect("Test report: kind test", made.contains("\"kind\":\"test\""), true);
        expect("Test report: titled by the game, so every player's copy joins one issue", made.contains("Test report: " + g + "\""), true);
        expect("Test report: the player's summary", made.contains("Good game."), true);
        expect("Test report: the #comment notes", made.contains("the bar hid the map"), true);
        expect("Test report: the crash trace", made.contains("java.lang.IllegalStateException: boom"), true);
        expect("Test report: the email goes to the service privately", made.contains("\"email\":\"tester@example.org\""), true);
        expect("Test report: the game's logs uploaded", paths(calls).contains("/files/"), true);
        // the service refuses the zip: the report still goes, and the issue says why (the submit's note)
        calls.clear();
        refuse[0] = true;
        final String noLogs = (String) m(test, "deliver", String.class, String.class, File.class, String.class, int.class, Throwable.class)
          .invoke(null, "Good game.", "", vlog, "Turn 4", 37, null);
        refuse[0] = false;
        final java.lang.reflect.Field kept = rep.getDeclaredField("keptZip");
        kept.setAccessible(true);
        final File keptZip = (File) kept.get(null);
        expect("Test report: refused logs kept on the computer", keptZip != null && keptZip.isFile(), true);
        if (keptZip != null) keptZip.delete();
        expect("Test report: sent when the logs are refused", noLogs, "sent #7 https://example.org/7");
        final String submitted = calls.size() < 3 ? "" : new String((byte[]) calls.get(2).get("body"), StandardCharsets.UTF_8);
        expect("Test report: the issue says why the logs are missing", submitted, "{\"note\":\"(logs not attached: zip refused)\"}");
      } finally { srv.stop(0); }
    } finally {
      if (was == null) System.clearProperty(relayProp); else System.setProperty(relayProp, was);
    }
  }

  /** Every game logged in its own folder under the logs folder (vmcore.GameLogs; the tests' folder is out/logs). */
  static void logs(GameModule gm) throws Exception {
    final Class<?> gl = Class.forName("vmcore.GameLogs", true, cl);
    final Object logs = gl.getMethod("get").invoke(null);
    expect("Logs: every game logged (vmcore.GameLogs.install in the module's addTo)", logs != null, true);
    if (logs == null) return;
    final File folder = (File) gl.getMethod("folder").invoke(logs);
    expect("Logs: under the tests' own folder, never the player's Documents", folder.getPath().startsWith(System.getProperty("vmcore.logs")), true);
  }

  static String paths(List<Map<String, Object>> calls) {
    final List<String> out = new ArrayList<>();
    for (Map<String, Object> c : calls) out.add((String) c.get("path"));
    return String.join(",", out);
  }

  static List<String> zipNames(byte[] zip) throws java.io.IOException {
    final List<String> out = new ArrayList<>();
    try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip))) {
      for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null; ) out.add(e.getName());
    }
    Collections.sort(out);
    return out;
  }
}
