// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.vassalfix;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * VASSAL FIX, TO BE REMOVED with its package (see {@link VassalFix}): the module's name, not "java", when the player
 * points at it in the Mac Dock. Ported from cc-ue-core {@code ccue.vassal.DockName} (its PR 388; Mark, 8 Dec 2026:
 * "dock icon name only fixable in Vassal? How about module just restart itself with the fix?", and in this project:
 * "self-launching modules might be the answer here, as it seems that the Vassal Module Manager - as it stands - is what
 * is obstructing resolution of the issue").
 * <p>
 * Why: the Dock labels a Player, a bare java process, by its program file. Vassal's {@code -Xdock:name} already puts
 * the module's name in Launch Services, but the Dock ignores it (checked on macOS 26, 8 Dec 2026: LSDisplayName was
 * the module's, the bundle path {@code .../jre/bin/java}). So, as the module loads, its Player starts a copy of itself
 * through a link named after the module ({@code ~/Library/Application Support/Vassal Modules/dock/<name>/<name>},
 * pointing at the same java), with the same options, class path and arguments, and leaves once the copy is running.
 * The copy carries {@code -Dvbase.dockNamed=1} and never restarts again. Mark's Vassal branch module-dock-name-wip
 * does the same in the Module Manager.
 * <p>
 * Only on a Mac, only on a Vassal that does not do this itself (Mark's own build, which has
 * {@code VASSAL.launch.ModuleDockIcon}), never headless, and not when the player has turned it off (Preferences,
 * Compatibility: "Show the module's name in the Mac Dock"). The cost: the module opens a few seconds later (about 6 s on a
 * 2016 MacBook), and the Module Manager no longer knows the module is open (its warning about editing a module in use).
 * The Player that leaves waits past Vassal's one-second launch check until the copy is up, then halts without writing
 * preferences. The copy logs to Vassal's errorLog as any Player does; its console goes to {@code console.log} beside
 * the link. If anything fails (no link, the copy ends at once), the module carries on in this Player under "java", and
 * the restart is not tried again on this computer until the {@code failed} file beside the link is deleted. Never
 * throws.
 */
final class DockName {
  private DockName() { }

  /** The system property the restarted Player carries. */
  static final String MARK = "vbase.dockNamed";
  /** Set by a module's automated tests ({@code -Dvbase.test=true}, or in code before the module loads): never restart
   * under test, where the halted first process would end the run before its checks (Here I Stand, built on a Mac,
   * 9 Dec 2026: the tests stopped after the first check and still reported success). */
  public static final String TEST = "vbase.test";
  /** The module preference that turns the restart off (stored value "false"). */
  static final String PREF = "vassalfix.dockName";
  /** Vassal takes a Player that ends within a second of its start for a failed launch (AbstractLaunchAction). */
  static final Duration LAUNCH_CHECK = Duration.ofMillis(2500);
  /** How long the copy must stay up before this Player leaves. */
  static final Duration COPY_UP = Duration.ofMillis(1500);

  /** What happened, for the tests and the errorLog. */
  static volatile String outcome = "not tried";

  /**
   * Restarts this Player under the module's name, where that applies.
   *
   * @return true when the copy is running and this Player is about to halt (the caller stops setting up); false to
   * carry on here
   */
  static boolean restart(String name) {
    try {
      if (!VassalFix.isMac()) return skip("not a Mac");
      if (System.getProperty(MARK) != null) return skip("restarted already: the Dock names this Player \"" + name + "\"");
      if (engineNamesDock()) return skip("this Vassal names the Dock itself");
      if (java.awt.GraphicsEnvironment.isHeadless()) return skip("headless");
      if (Boolean.getBoolean(TEST)) return skip("under test");
      final VASSAL.build.GameModule gm = VASSAL.build.GameModule.getGameModule();
      if (gm != null && "false".equalsIgnoreCase(String.valueOf(gm.getPrefs().getStoredValue(PREF)))) return skip("turned off in " + vbase.ui.Settings.name());
      final String safe = linkName(name);
      if (safe == null) return skip("no name");
      final ProcessHandle.Info info = ProcessHandle.current().info();
      final Optional<String> cmd = info.command();
      final Optional<String[]> args = info.arguments();
      if (cmd.isEmpty() || args.isEmpty()) return skip("no command line");
      final Path jvm = Path.of(cmd.get()).toRealPath();
      if (safe.equals(jvm.getFileName().toString())) return skip("already named");
      final Path dir = Path.of(System.getProperty("user.home"), "Library", "Application Support", "Vassal Modules", "dock", safe);
      Files.createDirectories(dir);
      if (Files.exists(dir.resolve("failed"))) return skip("failed before (delete " + dir.resolve("failed") + " to try again)");
      final Path link = dir.resolve(safe);
      if (Files.exists(link, LinkOption.NOFOLLOW_LINKS)) {
        if (!Files.isSymbolicLink(link) || !Files.readSymbolicLink(link).equals(jvm)) Files.delete(link);
      }
      if (!Files.exists(link, LinkOption.NOFOLLOW_LINKS)) Files.createSymbolicLink(link, jvm);
      final ProcessBuilder pb = new ProcessBuilder(command(link.toString(), args.get()));
      pb.redirectOutput(dir.resolve("console.log").toFile()).redirectErrorStream(true)
        .redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")));
      final String cwd = System.getProperty("user.dir");
      if (cwd != null) pb.directory(new File(cwd));
      VassalFix.log("Dock name: restarting the Player as \"" + safe + "\"");
      final Process copy = pb.start();
      // stay until Vassal's launch check has passed and the copy is up
      final Instant started = info.startInstant().orElse(Instant.now());
      final long wait = Math.max(COPY_UP.toMillis(), Duration.between(Instant.now(), started.plus(LAUNCH_CHECK)).toMillis());
      if (copy.waitFor(wait, java.util.concurrent.TimeUnit.MILLISECONDS)) {
        Files.writeString(dir.resolve("failed"), "The copy ended at once (exit " + copy.exitValue() + "); see console.log. Delete this file to try again.\n");
        return skip("the copy ended at once (exit " + copy.exitValue() + "), see " + dir.resolve("console.log"));
      }
      outcome = "restarted as " + safe;
      Runtime.getRuntime().halt(0);   // no shutdown hooks: preferences stay as the copy reads them
      return true;
    }
    catch (Exception | LinkageError e) {
      return skip("error: " + e);
    }
  }

  /** Whether the restart applies on this computer (a Mac with a Vassal that does not name the Dock itself). */
  static boolean offered() {
    try { return VassalFix.isMac() && !engineNamesDock(); } catch (RuntimeException | LinkageError e) { return false; }
  }

  /** Mark's own Vassal build names the Dock and sets its icon itself (its VASSAL.launch.ModuleDockIcon). */
  static boolean engineNamesDock() {
    try { Class.forName("VASSAL.launch.ModuleDockIcon"); return true; }
    catch (ClassNotFoundException | LinkageError e) { return false; }
  }

  /** The command for the copy: the link, the restart mark, then this Player's own options and arguments. */
  static List<String> command(String link, String[] args) {
    final List<String> c = new ArrayList<>();
    c.add(link);
    c.add("-D" + MARK + "=1");
    for (final String a : args) c.add(a);
    return c;
  }

  /** A file name for the link: the name without "/", ":" and control characters, trimmed, at most 60 characters;
   *  null when nothing is left. */
  static String linkName(String name) {
    if (name == null) return null;
    String s = name.replaceAll("[/:\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
    if (s.startsWith(".")) s = s.replaceFirst("^\\.+", "").trim();
    if (s.length() > 60) s = s.substring(0, 60).trim();
    return s.isEmpty() ? null : s;
  }

  private static boolean skip(String why) {
    outcome = why;
    if (VassalFix.isMac()) VassalFix.log("Dock name: not restarted: " + why);
    return false;
  }
}
