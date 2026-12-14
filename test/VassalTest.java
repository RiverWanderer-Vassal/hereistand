import VASSAL.Info;
import VASSAL.build.GameModule;
import VASSAL.build.module.Chatter;
import VASSAL.build.module.Map;
import VASSAL.build.module.PlayerRoster;
import VASSAL.command.Command;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Properties;
import VASSAL.counters.PropertyExporter;
import VASSAL.counters.Stack;
import VASSAL.tools.DataArchive;

import java.awt.event.InputEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.KeyStroke;

/**
 * CORE FILE (from the core repo, kept up to date by tools/sync-core.sh: change it in core, not here).
 * Shared helpers for headless tests: loads the .vmod the way Vassal does, starts a game from the setup stacks,
 * drives pieces by their key commands and reads what they write to the chat log. The game's own checks are in
 * Check.java, which calls {@link #main(String[], Body)}.
 * Usage: java -cp "out/test:$VASSAL_LIB/*" Check <module.vmod> [snapshot.png]
 * (Linux without a display: run under xvfb-run -a; build.sh does.)
 * The tests never touch the player's own Vassal folder (global prefs, module prefs, error log): Vassal's folders
 * are -DVASSAL.conf and -DVASSAL.cache if given (build.sh puts them under out/), else a throwaway temp folder.
 */
public class VassalTest {
  /** The game's checks, run once the module is loaded and a game started. */
  public interface Body { void run(GameModule gm) throws Exception; }

  protected static Map map;
  protected static int fails = 0;

  protected static List<GamePiece> all() {
    final List<GamePiece> l = new ArrayList<>();
    for (GamePiece p : map.getPieces()) {
      if (p instanceof Stack) l.addAll(((Stack) p).asList()); else l.add(p);
    }
    return l;
  }

  protected static GamePiece find(String name) {
    for (GamePiece p : all()) if (name.equals(p.getProperty("BasicName"))) return p;
    throw new RuntimeException("no piece " + name);
  }

  protected static String loc(GamePiece p) { return map.locationName(p.getPosition()); }

  /** Presses Ctrl+code on the piece; returns what it wrote to the chat log (the Report Action lines). */
  protected static String key(GamePiece p, int code) { return key(p, code, InputEvent.CTRL_DOWN_MASK); }

  protected static String key(GamePiece p, int code, int modifiers) {
    final StringBuilder log = new StringBuilder();
    // as Vassal does for a real key press: the snapshot lets Report Actions name the piece as it was
    p.setProperty(Properties.SNAPSHOT, ((PropertyExporter) p).getProperties());
    chat(p.keyEvent(KeyStroke.getKeyStroke(code, modifiers)), log);
    return log.toString().trim();
  }

  /** Moves the piece to p on its own map as a drag and drop does; returns the move report Vassal writes to the chat. */
  protected static String move(GamePiece piece, java.awt.Point p) {
    final Map m = piece.getMap();
    final Command c = new VASSAL.command.MovePiece(piece.getId(), m.getIdentifier(), p, null,
      m.getIdentifier(), piece.getPosition(), null, VASSAL.build.GameModule.getUserId());
    c.execute();
    final StringBuilder log = new StringBuilder();
    chat(new VASSAL.build.module.map.MovementReporter(c).getReportCommand(), log);
    return log.toString().trim();
  }

  /** Logs are essential: a move on a map must name where the piece came from and where it went. */
  static void checkMoveReports(GameModule gm) {
    for (Map m : Map.getMapList()) {
      expect(m.getMapName() + ": a move names where it came from",
             m.getMoveWithinFormat().contains("$previousLocation$") && m.getMoveWithinFormat().contains("$location$"), true);
      expect(m.getMapName() + ": a move within one place is not reported", m.isOnlyReportChangedLocation(), true);
    }
  }

  protected static void chat(Command c, StringBuilder log) {
    if (c == null) return;
    if (c instanceof Chatter.DisplayText) log.append(((Chatter.DisplayText) c).getMessage()).append('\n');
    for (Command s : c.getSubCommands()) chat(s, log);
  }

  protected static void expect(String what, Object got, Object want) {
    final boolean ok = String.valueOf(want).equals(String.valueOf(got));
    if (!ok) fails++;
    System.out.println((ok ? "ok   " : "FAIL ") + what + ": " + got + (ok ? "" : "   (want " + want + ")"));
  }

  /** Logs are essential: every action must say what it did in the chat log, with no grid coordinates. */
  protected static void logged(String what, String log, String want) {
    expect(what + " is logged", log.contains(want), true);
    expect(what + " log names no grid square", log.matches("(?s).*\\b[A-Z][0-9]{1,2}\\b.*"), false);
  }

  /** Vassal's own drawing of the map (boards and pieces) to a PNG, at the map's starting zoom. */
  protected static void snapshot(String file) throws Exception {
    final java.awt.Dimension d = map.getView().getPreferredSize();
    final java.awt.Rectangle r = new java.awt.Rectangle(0, 0, d.width, d.height);
    final java.awt.image.BufferedImage img =
      new java.awt.image.BufferedImage(d.width, d.height, java.awt.image.BufferedImage.TYPE_INT_RGB);
    final java.awt.Graphics2D g = img.createGraphics();
    for (int i = 0; i < 6; i++) {   // board tiles load asynchronously: repaint until they are in
      map.paintRegion(g, r, map.getView());
      Thread.sleep(1000);
    }
    map.paintRegion(g, r, map.getView());
    g.dispose();
    javax.imageio.ImageIO.write(img, "png", new java.io.File(file));
    System.out.println("snapshot " + file);
  }

  /** Loads the module, starts a game, runs the game's checks, writes the snapshot, exits 0 only if all passed. */
  public static void main(String[] a, Body body) {
    try {
      final GameModule gm = start(a[0]);
      checkHelp(gm);
      checkMoveReports(gm);
      body.run(gm);
      // every module's logs and reports (core-rules, "Reporting"); not in a build without custom code (--plain)
      if (!"false".equals(System.getProperty("expect.custom"))) CheckReports.run(gm);
      // VASSAL FIX, to be removed with vassal-base vbase.vassalfix (core-rules, "Vassal fixes")
      if (!"false".equals(System.getProperty("expect.custom"))) CheckVassalFix.run(gm);
      // turn-based play (core-rules, "Turn-based play"); the room itself only with a local service
      if (!"false".equals(System.getProperty("expect.custom"))) CheckTurnBased.run(gm);
      if (!"false".equals(System.getProperty("expect.custom"))) CheckSealed.run(gm);
      if (a.length > 1) snapshot(a[1]);
    }
    catch (Throwable t) {
      t.printStackTrace();
      System.out.println("FAIL " + t);
      System.exit(1);
    }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILURES");
    System.exit(fails == 0 ? 0 : 1);
  }

  /** Points Vassal's config and cache folders away from the player's own, unless the run already named them. */
  static void isolateVassalFolders() throws java.io.IOException {
    if (System.getProperty("VASSAL.conf") != null && System.getProperty("VASSAL.cache") != null) return;
    final java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("vassal-test-");
    if (System.getProperty("VASSAL.conf") == null) System.setProperty("VASSAL.conf", tmp.resolve("conf").toString());
    if (System.getProperty("VASSAL.cache") == null) System.setProperty("VASSAL.cache", tmp.resolve("cache").toString());
    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
      try (java.util.stream.Stream<java.nio.file.Path> w = java.nio.file.Files.walk(tmp)) {
        w.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
      }
      catch (java.io.IOException e) { /* a temp folder: the system clears it */ }
    }));
  }

  /** The folders Vassal uses for a real player: macOS, Windows, Linux. */
  static boolean isPlayersOwnFolder(java.nio.file.Path dir) {
    final String home = System.getProperty("user.home");
    final List<java.nio.file.Path> own = new ArrayList<>();
    own.add(java.nio.file.Path.of(home, "Library", "Application Support", "VASSAL"));
    own.add(java.nio.file.Path.of(home, ".VASSAL"));
    if (System.getenv("APPDATA") != null) own.add(java.nio.file.Path.of(System.getenv("APPDATA"), "VASSAL"));
    final java.nio.file.Path d = dir.toAbsolutePath().normalize();
    for (java.nio.file.Path p : own) if (d.startsWith(p.toAbsolutePath().normalize())) return true;
    return false;
  }

  /** Help menu: each Browser Help File must unpack its zip (help/<title, spaces as _>) and find its starting page,
   * else the menu item does nothing. vmod.pack() makes the zip from the loose pages in help/. */
  static void checkHelp(GameModule gm) throws Exception {
    final Class<VASSAL.build.module.documentation.BrowserHelpFile> c =
      VASSAL.build.module.documentation.BrowserHelpFile.class;
    final java.lang.reflect.Method extract = c.getDeclaredMethod("extractContents");
    final java.lang.reflect.Method url = c.getDeclaredMethod("regenerateUrl");
    extract.setAccessible(true);
    url.setAccessible(true);
    for (VASSAL.build.module.documentation.BrowserHelpFile h : gm.getAllDescendantComponentsOf(c)) {
      extract.invoke(h);
      final java.net.URL u = (java.net.URL) url.invoke(h);
      expect("Help > " + h.getConfigureName() + " opens its page",
             u != null && "file".equals(u.getProtocol()) && new java.io.File(u.toURI()).isFile(), true);
    }
  }

  static GameModule start(String vmod) throws Exception {
    // a modal dialog would hang a headless run: give up after two minutes, or -Dtest.watchdog.ms=<ms> for a long run
    // by hand (a six-bot game, a bot trial); 0 or less: no watchdog
    final long limit = Long.getLong("test.watchdog.ms", 120_000L);
    final Thread watchdog = new Thread(() -> {
      if (limit <= 0) return;
      try { Thread.sleep(limit); } catch (InterruptedException e) { return; }
      System.out.println("FAIL timed out (a dialog open?)");
      Runtime.getRuntime().halt(2);
    });
    watchdog.setDaemon(true);
    watchdog.start();
    isolateVassalFolders();
    // game logs and unsent reports go under out/, never into the player's Documents (core-rules, "Game logs folder")
    System.setProperty("vmcore.test", "true");   // vmcore never opens a window under test (Reports.Host.testing)
    // no Mac Dock-name restart under test: it would halt this process after the first check (vassal-base v0.1.1)
    System.setProperty("vbase.test", "true");
    if (System.getProperty("vmcore.logs") == null) System.setProperty("vmcore.logs", new java.io.File("out/logs").getAbsolutePath());
    Info.setConfig(new VASSAL.launch.StandardConfig());
    expect("Vassal prefs kept apart from the player's own", isPlayersOwnFolder(Info.getConfDir().toPath()), false);
    {   // the Player's menu manager, which module components expect to exist
      final java.lang.reflect.Constructor<?> c =
        Class.forName("VASSAL.launch.Player$PlayerMenuManager").getDeclaredConstructor();
      c.setAccessible(true);
      c.newInstance();
    }
    GameModule.init(new GameModule(new DataArchive(vmod)));
    final GameModule gm = GameModule.getGameModule();
    // no side-picking dialog, no new-game wizard
    for (PlayerRoster r : gm.getComponentsOf(PlayerRoster.class)) gm.getGameState().removeGameComponent(r);
    final java.lang.reflect.Field wf = GameModule.class.getDeclaredField("wizardSupport");
    wf.setAccessible(true);
    wf.set(gm, new VASSAL.build.module.WizardSupport() { @Override public void showGameSetupWizard() { } });
    // no "start a log file?" question (Vassal asks at game start if the player's preference says so)
    for (String pref : new String[] {VASSAL.build.module.BasicLogger.PROMPT_NEW_LOG_START,
                                     VASSAL.build.module.BasicLogger.PROMPT_NEW_LOG_END}) {
      if (gm.getPrefs().getOption(pref) != null) gm.getPrefs().setValue(pref, Boolean.FALSE);
    }
    // on the EDT: off it, setup can deadlock with the chat log
    javax.swing.SwingUtilities.invokeAndWait(() -> { gm.getGameState().setup(false); gm.getGameState().setup(true, false); });
    // setup leaves work queued on the EDT that regroups the pieces' stacks: a check reading a piece's place in the
    // first milliseconds could see it in another stack (CI, PR 16: a piece "in" a square it never left). Let it finish.
    for (int i = 0; i < 5; i++) { javax.swing.SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(50); }
    map = gm.getComponentsOf(Map.class).get(0);
    System.out.println("loaded " + gm.getGameName() + " v" + gm.getGameVersion());
    expect("game started", gm.getGameState().isGameStarted(), true);
    return gm;
  }
}
