package vmcore;

import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import VASSAL.build.module.GameComponent;
import VASSAL.build.module.GameState;
import VASSAL.command.Command;
import VASSAL.configure.BooleanConfigurer;
import VASSAL.configure.DirectoryConfigurer;
import java.io.File;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;
import javax.swing.Action;
import javax.swing.Timer;

/**
 * Every game logged without asking, as the C&amp;C Ultimate Edition modules do (cc-ue-core docs/standards.md, "Games
 * logged one folder each", "Chat index and saved chat", "Where games are kept"; Mark, 3 Dec 2026: "add UE logfile ...
 * functions"): a game started, or a saved game opened to go on with it, is logged to
 * {@code <logs folder>/<name>/<name>.vlog}, a standard Vassal log (File &gt; Load Saved Game steps through it), named
 * {@code <prefix>-<player 1>Vs<player 2>-<yymmdd><NN>} ({@link LogNames}). The log is rewritten in the background a
 * moment after each change ({@link LogSaver}), so it is whole whenever Vassal is closed, and at once when the game is
 * closed. The chat, each line indexed with the game's position, is saved beside it as {@code <name> chat.txt}
 * ({@link ChatLog}).
 *
 * <p>The logs folder is {@code Documents/<parent>/<game>} unless the player chose one in Preferences; the system
 * property {@code vmcore.logs} puts it elsewhere (the tests point it under out/, never the player's Documents). A
 * log being replayed is never logged again.
 *
 * <p>Vassal has no way to start a log on a given file without its file chooser, so this sets the logger's own fields
 * as its "Begin logfile" does (Vassal 3.8 {@code BasicLogger.beginOutput}), as CCN UE's AutoLog does. Nothing here
 * knows the game: the module gives its names, its players and its position.
 *
 * <pre>  GameLogs.install(new GameLogs.Setup("Waterloo 200", "W200", prefsTab, () -&gt; position, () -&gt; players));</pre>
 */
public final class GameLogs implements GameComponent {

  /** What the module tells the logs. */
  public static final class Setup {
    final String game, prefix, prefsTab;
    final Supplier<String> position;
    final Supplier<String[]> players;
    /**
     * @param game     the game's folder name ("Waterloo 200")
     * @param prefix   the start of each log's name and of the preference keys ("W200")
     * @param prefsTab the module's Preferences tab for "Log every game" and the logs folder
     * @param position the game's position for the chat index, "t&lt;a&gt;.&lt;b&gt;.&lt;c&gt;" (null before a game)
     * @param players  the two names for the log's name (either may be null: "Open")
     */
    public Setup(String game, String prefix, String prefsTab, Supplier<String> position, Supplier<String[]> players) {
      this.game = game; this.prefix = prefix; this.prefsTab = prefsTab; this.position = position; this.players = players;
    }
  }

  /**
   * The folder in Documents that holds a folder for each of Mark's modules, unless the player chooses another
   * (Mark, 3 Dec 2026: "Documents/Vassal Module Logs", for every module that is not C&amp;C).
   */
  public static String PARENT = "Vassal Module Logs";

  private static GameLogs installed;
  final Setup setup;
  /** The log being written, or null. */
  File current;
  /** The game as the log began, encoded: Vassal appends the moves to its starting state each time it writes, so a
   *  fresh copy is put back before every write (else the moves would be written again and again). */
  private String startState;
  private int retries;
  /** What the log held at its last write: its length and last command. */
  private int writtenSize = -1;
  private Command writtenLast;
  private final Timer watch = new Timer(700, e -> changed());
  private int failures;
  private boolean told;

  private GameLogs(Setup s) { setup = s; }

  /** Installs the logs for this module (once); call from the module's own addTo. */
  public static GameLogs install(Setup s) {
    if (installed != null) return installed;
    final GameLogs g = new GameLogs(s);
    installed = g;
    final GameModule gm = GameModule.getGameModule();
    gm.getPrefs().addOption(s.prefsTab, new BooleanConfigurer(s.prefix + "_LogEveryGame",
        "Log every game (a Vassal log of each game, with its chat, in the logs folder)", Boolean.TRUE));
    gm.getPrefs().addOption(s.prefsTab, new DirectoryConfigurer(s.prefix + "_LogsFolder",
        "Logs folder (empty: Documents/" + PARENT + "/" + s.game + ")"));
    first(gm.getGameState(), g);
    ChatLog.position = s.position;
    g.watch.setRepeats(true);
    return g;
  }

  public static GameLogs get() { return installed; }

  /** First among the game's components: on closing, the log is written before Vassal's logger lets it go. */
  @SuppressWarnings("unchecked")
  private static void first(GameState gs, GameComponent c) {
    try {
      Field f = GameState.class.getDeclaredField("gameComponents");
      f.setAccessible(true);
      ((List<GameComponent>) f.get(gs)).add(0, c);
    } catch (Exception | LinkageError e) {
      gs.addGameComponent(c);
    }
  }

  // ------------------------------------------------------------------ where

  /** On unless the player turned it off in Preferences. */
  public boolean on() {
    if (Boolean.getBoolean("vmcore.film")) return false;   // a film being made replays a log: nothing to log
    Object v = GameModule.getGameModule().getPrefs().getValue(setup.prefix + "_LogEveryGame");
    return !Boolean.FALSE.equals(v) && !"false".equals(String.valueOf(v));
  }

  /** The logs folder: the tests' own, the player's choice, or Documents/&lt;PARENT&gt;/&lt;game&gt;. */
  public File folder() {
    String t = System.getProperty("vmcore.logs");
    if (t != null && !t.isEmpty()) return new File(t, setup.game);
    Object v = GameModule.getGameModule().getPrefs().getValue(setup.prefix + "_LogsFolder");
    String chosen = v instanceof File ? ((File) v).getPath() : v == null ? "" : v.toString();
    if (!chosen.trim().isEmpty()) return new File(chosen);
    return new File(new File(documents(), PARENT), setup.game);
  }

  /** The player's own Documents folder, as each system has it (from cc-ue-core LogFolders.documents). */
  public static File documents() {
    File home = new File(System.getProperty("user.home")), plain = new File(home, "Documents");
    String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
    try {
      if (os.startsWith("windows")) {
        File d = javax.swing.filechooser.FileSystemView.getFileSystemView().getDefaultDirectory();
        if (d != null && d.isDirectory()) return d;
      }
    } catch (Exception | Error ignored) { }
    return plain;
  }

  /** The next game's file in the folder: its own folder, named for the players and the day. */
  File nextFile(File dir) {
    String[] p = null;
    try { p = setup.players.get(); } catch (RuntimeException ignored) { }
    String p1 = p != null && p.length > 0 ? p[0] : null, p2 = p != null && p.length > 1 ? p[1] : null;
    LocalDate day = LocalDate.now();
    // "<prefix>-<player 1>Vs<player 2>-<yymmdd><NN>": NN counts the games with the same players on the same day
    final String stem = setup.prefix + "-" + LogNames.part(p1) + "Vs" + LogNames.part(p2) + "-"
        + String.format("%02d%02d%02d", day.getYear() % 100, day.getMonthValue(), day.getDayOfMonth());
    final String name = stem + String.format("%02d", LogNames.nextFor(dir, stem));
    File game = new File(dir, name);
    if (!game.isDirectory() && !game.mkdirs()) return new File(dir, name + ".vlog");
    return new File(game, name + ".vlog");
  }

  /** The chat file beside a log. */
  public static File chatFile(File log) { return LogNames.beside(log, " chat.txt"); }

  // ------------------------------------------------------------------ the game

  @Override
  public void setup(boolean starting) {
    if (starting) {
      ChatLog.install(GameModule.getGameModule().getChatter());
      retries = 0;
      Timer t = new Timer(400, e -> begin());
      t.setRepeats(false);
      t.start();
    } else {
      end();
    }
  }

  @Override public Command getRestoreCommand() { return null; }

  /** Starts this game's log, unless it is off, a log is under way or a log is being replayed. */
  void begin() {
    final GameModule gm = GameModule.getGameModule();
    final BasicLogger bl = gm.getBasicLogger();
    if (!on() || current != null || bl == null || bl.isLogging() || bl.isReplaying()) return;
    if (!gm.getGameState().isGameStarted()) return;
    try {
      final Command start = gm.getGameState().getRestoreCommand();
      if (start == null) {   // a saved game still loading: again shortly
        if (retries++ < 20) { Timer t = new Timer(500, e -> begin()); t.setRepeats(false); t.start(); }
        return;
      }
      final File dir = folder();
      if (!dir.isDirectory() && !dir.mkdirs()) { gm.warn("The game cannot be logged: the folder " + dir.getPath() + " cannot be made."); return; }
      final File f = nextFile(dir);
      set(bl, "outputFile", f);
      ((List<?>) get(bl, "logOutput")).clear();
      set(bl, "nextUndo", -1);
      startState = gm.encode(start);
      set(bl, "beginningState", gm.decode(startState));
      set(bl, "dontUndoPast", 0);
      enable(bl, "undoAction", false);
      enable(bl, "endLogAction", false);   // the log ends and is saved by itself: no "save the log?" on closing
      enable(bl, "newLogAction", false);
      gm.setGameFile(f.getName(), GameModule.GameFileMode.LOGGING_GAME);
      final Object prompt = gm.getPrefs().getValue(BasicLogger.PROMPT_LOG_COMMENT);
      try { gm.getPrefs().setValue(BasicLogger.PROMPT_LOG_COMMENT, Boolean.FALSE); } catch (RuntimeException ignored) { }
      set(bl, "metadata", new VASSAL.build.module.metadata.SaveMetaData());
      try { if (prompt != null) gm.getPrefs().setValue(BasicLogger.PROMPT_LOG_COMMENT, prompt); } catch (RuntimeException ignored) { }
      current = f;
      writtenSize = -1; writtenLast = null; failures = 0; told = false;
      ChatLog.saveTo(chatFile(f).toPath());
      gm.warn("This game is logged to " + f.getPath() + " (" + vbase.ui.Settings.where() + " can turn this off or choose the folder).");
      watch.start();
    } catch (Exception | LinkageError e) {
      current = null;
      gm.warn("The game could not be logged: " + e.getMessage());
    }
  }

  /** Every so often: if the log has changed since its last write, it is written in the background. */
  private void changed() {
    if (current == null) { watch.stop(); return; }
    try {
      final BasicLogger bl = GameModule.getGameModule().getBasicLogger();
      if (bl == null || !current.equals(get(bl, "outputFile"))) { current = null; watch.stop(); ChatLog.saveTo(null); return; }
      final List<?> out = (List<?>) get(bl, "logOutput");
      final Command last = out.isEmpty() ? null : (Command) out.get(out.size() - 1);
      if (out.size() == writtenSize && last == writtenLast) return;
      writtenSize = out.size(); writtenLast = last;
      fresh(bl);
      LogSaver.write(bl, this::ok, this::failed);
    } catch (Exception e) { failed(e); }
  }

  /** Writes the log now (the game closing, a film made from it). */
  public void writeNow() {
    if (current == null) return;
    try {
      final BasicLogger bl = GameModule.getGameModule().getBasicLogger();
      if (bl == null || !current.equals(get(bl, "outputFile"))) return;
      if (((List<?>) get(bl, "logOutput")).isEmpty()) return;
      fresh(bl);
      LogSaver.writeNow(bl);
      ok();
    } catch (Exception e) { failed(e); }
  }

  /** The game's log is finished: written, and the logger let go, so the next game begins a log of its own. */
  void end() {
    watch.stop();
    if (current == null) { ChatLog.saveTo(null); return; }
    writeNow();
    current = null;
    ChatLog.saveTo(null);
  }

  /** The number of steps in this game's log so far (0 when none): the last part of a chat index. */
  public int steps() {
    try {
      final BasicLogger bl = GameModule.getGameModule().getBasicLogger();
      return current == null || bl == null ? 0 : ((List<?>) get(bl, "logOutput")).size();
    } catch (Exception e) { return 0; }
  }

  /** The log file being written now, or null. */
  public File current() { return current; }

  private void fresh(BasicLogger bl) throws Exception {
    if (startState != null) set(bl, "beginningState", GameModule.getGameModule().decode(startState));
  }

  private void ok() {
    if (failures > 0 && told) GameModule.getGameModule().warn("The game's log is being saved again.");
    failures = 0; told = false;
  }

  /** A write that failed: once in the chat, with where the log is; tried again at the next change. */
  private void failed(Exception e) {
    failures++;
    writtenSize = -1;
    if (!told) {
      told = true;
      GameModule.getGameModule().warn("The game's log could not be saved to " + (current == null ? "-" : current.getPath())
          + " (" + e.getMessage() + "). It is tried again after the next move.");
    }
  }

  // ------------------------------------------------------------------ the logger's own fields

  private static Field field(String n) throws NoSuchFieldException {
    Field f = BasicLogger.class.getDeclaredField(n);
    f.setAccessible(true);
    return f;
  }
  static void set(BasicLogger bl, String n, Object v) throws Exception { field(n).set(bl, v); }
  static Object get(BasicLogger bl, String n) throws Exception { return field(n).get(bl); }
  static void enable(BasicLogger bl, String n, boolean on) {
    try { Object a = get(bl, n); if (a instanceof Action) ((Action) a).setEnabled(on); } catch (Exception ignored) { }
  }
}
