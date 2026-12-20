// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.pending;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

/**
 * Installs the pending-moves helper from inside a module: there is no separate download (Mark, 9 Dec 2026: ship it
 * "with any supporting module"). The module's own copy of this package becomes the helper's jar in
 * {@code <app data>/Vassal Modules/pending-helper}, the helper is set to start at login (a LaunchAgent on a Mac, the
 * Run key on Windows, an autostart entry on Linux) with the Java the module runs on, and it is started. A module
 * carrying an older or equal helper leaves a newer one alone; a newer one replaces it, and the running helper
 * restarts itself on seeing its jar change.
 * <p>
 * Installing puts a login item on the player's computer, so a module calls {@link #ensure} only after the player
 * has said yes (a preference, off until they turn it on, or asked once), and calls {@link #uninstall} when they turn
 * it off. Under test ({@code vbase.test}) it writes files only (moved by {@code vbase.pending.appData} and
 * {@code vbase.pending.home}): no registry, no launchctl, no start.
 * <p>
 * Never throws; returns what happened, for the module's errorLog.
 */
public final class Install {
  private Install() { }

  /** Every class of the helper. The tests check this against the compiled package. */
  static final List<String> CLASSES = Arrays.asList("Json", "Json$P", "Entry", "Pending", "Collector",
    "Collector$Fetch", "Collector$Item", "Helper", "Install", "Icon", "Installs", "Installs$Copy",
    "Settings", "Updates", "Updates$Update", "Collector$Recent", "Helper$View");

  /** The jars are named per version ({@code vassal-pending-helper-0.5.0.jar}): a running helper (Windows locks its
   * jar) is never overwritten, and {@code current.txt} names the one to run. */
  static final String JAR_PREFIX = "vassal-pending-helper";
  static final String JAR = JAR_PREFIX + ".jar";   // the name a hand-made test kit uses
  static final String CURRENT = "current.txt";
  static final String MAC_ID = "vbase.pending-helper";
  static final String NAME = "Vassal pending moves";

  /**
   * By hand, from any copy of the package (a module's classes or the helper's own jar):
   * {@code java -cp vassal-pending-helper.jar vbase.pending.Install install|uninstall|status}.
   */
  public static void main(String[] args) {
    final String a = args.length > 0 ? args[0] : "status";
    if (a.equals("install")) System.out.println(ensure(true, true));   // by hand: replace even the same version
    else if (a.equals("uninstall")) System.out.println(uninstall());
    else {
      final Path jar = currentJar();
      System.out.println("helper jar: " + jar + " (" + (jar == null || installedVersion(jar) == null ? "not installed" : installedVersion(jar)) + ")");
      System.out.println("pending folder: " + Pending.folder());
      final Collector c = new Collector(Pending.folder());
      for (Collector.Item i : c.collect(System.currentTimeMillis(), false)) System.out.println("waiting: " + i.entry.label());
      c.problems.forEach((k, v) -> System.out.println("problem: " + k + ": " + v));
    }
  }

  public static Path dir() { return Pending.appData().resolve("Vassal Modules").resolve("pending-helper"); }

  /** The installed helper jar that runs, or null. */
  static Path currentJar() {
    try {
      final Path c = dir().resolve(CURRENT);
      if (!Files.isRegularFile(c)) return null;
      final String n = new String(Files.readAllBytes(c), StandardCharsets.UTF_8).trim();
      if (!n.matches("[A-Za-z0-9._-]+\\.jar")) return null;
      final Path j = dir().resolve(n);
      return Files.isRegularFile(j) ? j : null;
    } catch (IOException | RuntimeException x) {
      return null;
    }
  }

  /** As a module calls it: installs or updates the helper (never to an older or the same version) and starts it. */
  public static String ensure(boolean start) { return ensure(start, false); }

  /**
   * Installs (or updates) the helper and makes sure it runs.
   *
   * @param start start it now (false: only at the next login)
   * @param sameVersion replace a helper of the same version too (by hand, for testing; modules never do, as two
   * modules' builds of one version differ byte for byte and would replace each other at every load)
   * @return a line for the log
   */
  static synchronized String ensure(boolean start, boolean sameVersion) {
    try {
      Path jar = currentJar();
      String what;
      final String have = jar == null ? null : installedVersion(jar);
      final int cmp = have == null ? -1 : compare(have, Helper.VERSION);
      if (cmp > 0 || (cmp == 0 && !sameVersion)) what = "helper " + have + " already installed";
      else {
        final String name = JAR_PREFIX + "-" + Helper.VERSION + (cmp == 0 ? "-" + System.currentTimeMillis() : "") + ".jar";
        jar = dir().resolve(name);
        writeJar(jar);
        Pending.writeAtomically(dir().resolve(CURRENT), name + "\n");
        removeOldJars(name);
        what = have == null ? "helper " + Helper.VERSION + " installed" : "helper updated " + have + " -> " + Helper.VERSION;
      }
      final String java = javaCommand();
      if (!new Settings(Pending.folder()).load().startAtLogin) {   // the player turned it off in the helper's Settings
        return what + "; not starting at login (turned off by the player)";
      }
      final String auto = autostart(java, jar);
      what += "; " + auto;
      if (start && !Boolean.getBoolean("vbase.test")) {
        startNow(java, jar, auto.contains("written"));
        what += "; started";
      }
      return what;
    } catch (Exception x) {
      return "helper not installed: " + x;
    }
  }

  /** Deletes the other versions' jars; one still running (locked on Windows) stays until next time. */
  private static void removeOldJars(String keep) {
    try (java.nio.file.DirectoryStream<Path> ds = Files.newDirectoryStream(dir(), JAR_PREFIX + "*.jar")) {
      for (Path p : ds) {
        if (!p.getFileName().toString().equals(keep)) {
          try {
            Files.deleteIfExists(p);
          } catch (IOException x) {
            // in use
          }
        }
      }
    } catch (IOException x) {
      // next time
    }
  }

  /** Stops the helper and its start at login; the pending folder stays. */
  public static String uninstall() {
    try {
      Files.createDirectories(Pending.folder());
      Files.write(Pending.folder().resolve("quit"), new byte[0]);
      final String os = os();
      if (Boolean.getBoolean("vbase.test")) {
        Files.deleteIfExists(macPlist());
        Files.deleteIfExists(linuxAutostart());
      } else if (os.equals("mac")) {
        final Path plist = macPlist();
        run("launchctl", "bootout", "gui/" + uid(), plist.toString());
        Files.deleteIfExists(plist);
      } else if (os.equals("win")) {
        run("reg", "delete", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run", "/v", NAME, "/f");
      } else {
        Files.deleteIfExists(linuxAutostart());
      }
      return "helper stopped and no longer starts at login";
    } catch (Exception x) {
      return "helper not removed: " + x;
    }
  }

  /** Whether the helper starts at login now. */
  static boolean startsAtLogin() {
    try {
      final String os = os();
      if (os.equals("mac")) return Files.isRegularFile(macPlist());
      if (os.equals("win")) return run("reg", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run", "/v", NAME) == 0;
      return Files.isRegularFile(linuxAutostart());
    } catch (Exception x) {
      return false;
    }
  }

  /** Turns starting at login on (for this jar, on this Java) or off; the running helper goes on running. The helper keeps
   * the player's choice in its settings, so a module's {@link #ensure} does not undo it. */
  static String setStartAtLogin(boolean on, Path jar) {
    try {
      if (on) return autostart(javaCommand(), jar);
      final String os = os();
      if (os.equals("mac")) Files.deleteIfExists(macPlist());   // launchd forgets it at the next login
      else if (os.equals("win")) {
        if (run("reg", "delete", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run", "/v", NAME, "/f") != 0 && startsAtLogin()) {
          return "start at login not changed: reg delete failed";
        }
      } else Files.deleteIfExists(linuxAutostart());
      return "no longer starts at login";
    } catch (Exception x) {
      return "start at login not changed: " + x;
    }
  }

  static String os() {
    final String o = System.getProperty("os.name", "").toLowerCase();
    return o.contains("mac") ? "mac" : o.contains("win") ? "win" : "other";
  }

  /** "0.2.0" against "0.10.1", by numbers. */
  static int compare(String a, String b) {
    final String[] x = a.split("\\."), y = b.split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      final int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
      if (p != q) return Integer.compare(p, q);
    }
    return 0;
  }

  private static int num(String s) {
    try { return Integer.parseInt(s.replaceAll("\\D.*", "")); } catch (NumberFormatException e) { return 0; }
  }

  static String installedVersion(Path jar) {
    if (!Files.isRegularFile(jar)) return null;
    try (JarFile j = new JarFile(jar.toFile())) {
      final Manifest m = j.getManifest();
      return m == null ? null : m.getMainAttributes().getValue("Helper-Version");
    } catch (IOException x) {
      return null;
    }
  }

  /** The helper's jar, from this package's classes as the module carries them; written whole, then renamed. */
  static void writeJar(Path jar) throws IOException {
    Files.createDirectories(jar.getParent());
    final Manifest mf = new Manifest();
    mf.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
    mf.getMainAttributes().put(Attributes.Name.MAIN_CLASS, Helper.class.getName());
    mf.getMainAttributes().putValue("Helper-Version", Helper.VERSION);
    final Path tmp = Files.createTempFile(jar.getParent(), JAR_PREFIX, ".tmp");
    try (OutputStream fo = Files.newOutputStream(tmp); JarOutputStream jo = new JarOutputStream(fo, mf)) {
      for (String c : CLASSES) {
        final String res = "vbase/pending/" + c + ".class";
        try (InputStream in = Install.class.getClassLoader().getResourceAsStream(res)) {
          if (in == null) throw new IOException("the module lacks " + res);
          jo.putNextEntry(new JarEntry(res));
          in.transferTo(jo);
          jo.closeEntry();
        }
      }
    }
    Files.move(tmp, jar, StandardCopyOption.REPLACE_EXISTING);
  }

  /**
   * The Java this module runs on (Vassal's own), from java.home: not the process's command, which on a Mac with the
   * Dock-name fix is a link named after a module (vbase.vassalfix.DockName). javaw on Windows, so no console shows.
   * Vassal's Java sits inside a versioned install, so {@link #ensure} rewrites the start at login whenever this
   * changes.
   */
  static String javaCommand() {
    final Path bin = Path.of(System.getProperty("java.home"), "bin");
    if (os().equals("win")) {
      final Path w = bin.resolve("javaw.exe");
      return (Files.isRegularFile(w) ? w : bin.resolve("java.exe")).toString();
    }
    return bin.resolve("java").toString();
  }

  static List<String> command(String java, Path jar) { return command(java, jar, os()); }

  static List<String> command(String java, Path jar, String os) {
    final List<String> c = new ArrayList<>();
    c.add(java);
    c.add("-Xmx64m");
    if (os.equals("mac")) {
      c.add("-Dapple.awt.UIElement=true");   // menu bar only, no Dock icon
      c.add("-Xdock:name=" + NAME);
    }
    c.add("-jar");
    c.add(jar.toString());
    return c;
  }

  /** The helper started from the desktop through Vassal's Flatpak (Linux), as {@link #command} runs it. */
  static List<String> flatpakCommand(Path jar) {
    final List<String> c = new ArrayList<>();
    c.add(tool("flatpak"));
    c.add("run");
    c.add("--command=java");
    c.add(Installs.FLATPAK_ID);
    c.add("-Xmx64m");
    c.add("-jar");
    c.add(jar.toString());
    return c;
  }

  /** The home folder; {@code vbase.pending.home} moves it (tests). */
  static Path home() {
    final String h = System.getProperty("vbase.pending.home");
    return Path.of(h != null && !h.isEmpty() ? h : System.getProperty("user.home"));
  }

  static Path macPlist() {
    return home().resolve("Library").resolve("LaunchAgents").resolve(MAC_ID + ".plist");
  }

  static Path linuxAutostart() {
    // in a Flatpak XDG_CONFIG_HOME is the sandbox's: the desktop reads ~/.config/autostart
    final String x = System.getProperty("vbase.pending.home") == null && !Pending.inFlatpak() ? System.getenv("XDG_CONFIG_HOME") : null;
    final Path cfg = x != null && !x.isEmpty() ? Path.of(x) : home().resolve(".config");
    return cfg.resolve("autostart").resolve("vassal-pending-helper.desktop");
  }

  /** Writes the start at login, if it changed (a Vassal update can move its Java). */
  static String autostart(String java, Path jar) throws IOException, InterruptedException {
    return autostart(java, jar, os());
  }

  static String autostart(String java, Path jar, String os) throws IOException, InterruptedException {
    if (Boolean.getBoolean("vbase.test") && System.getProperty("vbase.pending.home") == null) {
      return "start at login not written (under test with no vbase.pending.home)";
    }
    List<String> cmd = command(java, jar, os);
    if (os.equals("mac")) {
      final StringBuilder b = new StringBuilder();
      b.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        .append("<!DOCTYPE plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\" \"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">\n")
        .append("<plist version=\"1.0\">\n<dict>\n  <key>Label</key><string>").append(MAC_ID).append("</string>\n")
        .append("  <key>ProgramArguments</key>\n  <array>\n");
      for (String s : cmd) b.append("    <string>").append(xml(s)).append("</string>\n");
      b.append("  </array>\n  <key>RunAtLoad</key><true/>\n  <key>ProcessType</key><string>Interactive</string>\n</dict>\n</plist>\n");
      return writeIfChanged(macPlist(), b.toString()) ? "starts at login (LaunchAgent written)" : "starts at login";
    }
    if (os.equals("win")) {
      final StringBuilder v = new StringBuilder();
      for (String s : cmd) v.append(v.length() == 0 ? "" : " ").append('"').append(s).append('"');
      if (Boolean.getBoolean("vbase.test")) return "starts at login (Run key, not written under test)";
      // through a .reg file: reg add's /d with quotes inside is mangled on its way through Java's Windows command
      // line (Fable review, 9 Dec 2026)
      final Path reg = Files.createTempFile("vassal-pending", ".reg");
      try {
        Files.write(reg, regFile(v.toString()).getBytes(StandardCharsets.UTF_16LE));
        final int rc = run("reg", "import", reg.toString());
        if (rc != 0) throw new IOException("reg import ended " + rc);
      } finally {
        Files.deleteIfExists(reg);
      }
      return "starts at login (Run key)";
    }
    final StringBuilder e = new StringBuilder();
    // from Vassal's Flatpak the Java path is the sandbox's (/app/jre/bin/java), unknown to the desktop: start the
    // helper through flatpak run, on the Flatpak's own Java (the jar is in the shared home folder)
    if (Pending.inFlatpak()) cmd = flatpakCommand(jar);
    for (String s : cmd) e.append(e.length() == 0 ? "" : " ").append(execArg(s));
    final String desk = "[Desktop Entry]\nType=Application\nName=" + NAME + "\nExec=" + e + "\nX-GNOME-Autostart-enabled=true\n";
    return writeIfChanged(linuxAutostart(), desk) ? "starts at login (autostart entry written)" : "starts at login";
  }

  /** A .reg file setting the Run value (UTF-16 with its byte order mark, as regedit writes). */
  static String regFile(String value) {
    final String esc = value.replace("\\", "\\\\").replace("\"", "\\\"");
    return "\uFEFFWindows Registry Editor Version 5.00\r\n\r\n"
      + "[HKEY_CURRENT_USER\\Software\\Microsoft\\Windows\\CurrentVersion\\Run]\r\n"
      + "\"" + NAME + "\"=\"" + esc + "\"\r\n";
  }

  /** One argument of a .desktop Exec line: quoted, with the spec's escapes and the file's own backslash escape. */
  static String execArg(String s) {
    final StringBuilder b = new StringBuilder("\"");
    for (char c : s.toCharArray()) {
      if (c == '"' || c == '`' || c == '$') b.append("\\\\");   // shell escape, doubled for the file
      if (c == '\\') b.append("\\\\\\");                             // \\ for the shell, each doubled for the file
      if (c == '%') b.append('%');
      b.append(c);
    }
    return b.append('"').toString();
  }

  /** Starts the helper now, detached; a second one leaves at once (the lock), so this is safe to repeat. */
  static void startNow(String java, Path jar, boolean changed) throws IOException, InterruptedException {
    if (os().equals("mac")) {
      // through launchd, so it is not the module's child and outlives Vassal; kickstart (without -k) starts it only
      // when it is not running, e.g. after Quit
      final String gui = "gui/" + uid();
      final boolean loaded = run("launchctl", "print", gui + "/" + MAC_ID) == 0;
      if (loaded && changed) run("launchctl", "bootout", gui, macPlist().toString());
      if (loaded && !changed && run("launchctl", "kickstart", gui + "/" + MAC_ID) == 0) return;
      for (int k = 0; k < 5; k++) {   // launchd may still be removing the old job just after bootout
        if (run("launchctl", "bootstrap", gui, macPlist().toString()) == 0) return;
        Thread.sleep(1000);
      }
    }
    Files.createDirectories(Pending.folder());
    new ProcessBuilder(command(java, jar)).redirectErrorStream(true)
      .redirectOutput(ProcessBuilder.Redirect.appendTo(Pending.folder().resolve("helper-console.log").toFile())).start();
  }

  private static boolean writeIfChanged(Path f, String text) throws IOException {
    if (Files.isRegularFile(f) && new String(Files.readAllBytes(f), StandardCharsets.UTF_8).equals(text)) return false;
    Pending.writeAtomically(f, text, false);   // LaunchAgents or autostart: leave the folder's permissions alone
    return true;
  }

  private static String xml(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  private static String uid() throws IOException, InterruptedException {
    final Process p = new ProcessBuilder(tool("id"), "-u").redirectErrorStream(true).start();
    final String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
    p.waitFor();
    return out;
  }

  /** A system tool by its full path, never found through PATH or the current folder. */
  static String tool(String name) {
    if (name.equals("reg")) {
      final String root = System.getenv("SystemRoot");
      return (root != null ? root : "C:\\Windows") + "\\System32\\reg.exe";
    }
    if (name.equals("launchctl")) return "/bin/launchctl";
    if (name.equals("id")) return "/usr/bin/id";
    if (name.equals("flatpak")) return "/usr/bin/flatpak";
    return name;
  }

  private static int run(String... cmd) throws IOException, InterruptedException {
    cmd = cmd.clone();
    cmd[0] = tool(cmd[0]);
    final Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
    p.getInputStream().readAllBytes();
    return p.waitFor();
  }
}
