// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.pending;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The copies of Vassal installed on this computer, for the helper's "Open Vassal" items (Mark, 9 Dec 2026: "offer
 * the option to start the vassal MM or select from differently installed versions"). Looks in Applications (and the
 * user's own) on a Mac for apps named VASSAL..., in Program Files on Windows for VASSAL-x.y.z folders, and on Linux
 * in the home folder, /opt, /usr/share (the distribution packages' /usr/share/vassal) and Flatpak's app folders
 * (Mark, 18 Dec 2026: "make ... Vassal+ tools cross-platform"). Newest version first.
 */
public final class Installs {
  private Installs() { }

  /** One copy of Vassal. */
  public static final class Copy {
    /** What starts it: the .app on a Mac, VASSAL.exe on Windows, VASSAL.sh on Linux. */
    public final Path start;
    /** Its version, e.g. "3.8.4"; "" when unknown. */
    public final String version;
    /** Its name for the menu, e.g. "VASSAL 3.7.30" or "VASSAL BigMac". */
    public final String name;
    /** Whether it is a development build rather than a published Vassal release ({@link #dev(String, String)}). */
    public final boolean dev;
    /** Whether its Module Manager is running now (the helper greys out its "Open" item; Mark, 9 Dec 2026). */
    public boolean running;
    /** The process ids of its running Module Manager (where known), for the helper's "Quit this Vassal". */
    public final List<Long> managers = new ArrayList<>();
    /** Whether a game (a Player) of this copy is open. */
    public boolean playing;
    /** The process ids of its games, modules or editors (Players, Editors). */
    public final List<Long> games = new ArrayList<>();
    /** On a Mac, whether every one of its games is also not a Dock app (restored by macOS with nothing to see). */
    public boolean gamesNoDock;
    /** The process to bring to the front for "Bring to front": its Module Manager in the Dock, else a game in the Dock. */
    public long frontPid;
    /**
     * Whether its running Module Manager has no visible presence: on a Mac, not in the Dock as a shown app (Mark, 11
     * Dec 2026: one reopened after a restart ran with "no app open" as far as he could see). False where unknown.
     */
    public boolean hidden;
    /** On a Mac, whether its Module Manager is not a Dock app at all (an app hidden with Command-H still is one). */
    public boolean noDock;
    /** On Linux, the Flatpak app id when this copy is a Flatpak ({@link #FLATPAK_ID}), else null. */
    public final String flatpak;

    Copy(Path start, String version, String name) { this(start, version, name, null); }

    Copy(Path start, String version, String name, String flatpak) {
      this.flatpak = flatpak;
      this.start = start;
      this.version = version == null ? "" : version;
      this.name = name;
      this.dev = dev(this.version, name, snapshot(engine(start)));
    }

    /** "Vassal 3.8.4", with the copy's own name when that says more (e.g. "Vassal 3.8.4 (VASSAL BigMac)"). */
    public String label() {
      final String v = "Vassal" + (version.isEmpty() ? "" : " " + version);
      final String plain = name.replaceAll("(?i)^vassal[ -]*", "").trim();
      // the copy's own name, with "VASSAL" written "Vassal" (project rule), e.g. "Vassal 3.8.4 (Vassal 2)"
      return plain.isEmpty() || plain.equals(version) ? v : v + " (" + name.replaceAll("(?i)\\bvassal\\b", "Vassal") + ")";
    }

    /** The folder it lives in: the .app on a Mac, the install folder elsewhere; a Flatpak's processes see it as /app. */
    Path root() {
      if (flatpak != null) return Path.of("/app");
      return start.getFileName() != null && start.getFileName().toString().toLowerCase().endsWith(".app")
        ? start : start.getParent();
    }

    @Override public String toString() {
      return label() + (dev ? " [dev]" : "") + (running ? hidden ? " (running, no window)" : " (running)" : "");
    }
  }

  /**
   * Whether a copy is a development build, not a published release (Mark, 10 Dec 2026: the helper's Open items and
   * its update notice must tell them apart). A build from source names a "-SNAPSHOT" library in its Vengine.jar's
   * Class-Path, whatever its version says (on a Mac: "3.8.3" and "3.8.5" builds beside the 3.8.4 release, 10 Dec
   * 2026); a version with more than numbers ("3.9.0-beta2") is one too. Where Vengine.jar cannot be read, a copy
   * renamed to something other than "VASSAL" and its version (e.g. "VASSAL BigMac") is taken as a development build.
   *
   * @param snapshot whether Vengine.jar names a snapshot; null when it cannot be read
   */
  static boolean dev(String version, String name, Boolean snapshot) {
    if (!version.isEmpty() && !version.matches("\\d+(\\.\\d+)*")) return true;
    if (snapshot != null) return snapshot;
    return !name.matches("(?i)vassal(?:[ -]*v?\\d+(?:\\.\\d+)*)?");
  }

  /** Where a copy's Vengine.jar is: in the .app (both Mac layouts), or lib beside VASSAL.exe and VASSAL.sh. */
  static Path engine(Path start) {
    final String n = start.getFileName() == null ? "" : start.getFileName().toString().toLowerCase();
    if (n.endsWith(".app")) {
      final Path classic = start.resolve("Contents").resolve("Resources").resolve("Java").resolve("Vengine.jar");
      return Files.isRegularFile(classic) ? classic : start.resolve("Contents").resolve("app").resolve("Vengine.jar");
    }
    return start.getParent() == null ? start : start.getParent().resolve("lib").resolve("Vengine.jar");
  }

  private static final java.util.Map<String, Boolean> SNAPSHOTS = new java.util.concurrent.ConcurrentHashMap<>();

  /** Whether a Vengine.jar's Class-Path names a -SNAPSHOT library; null when it cannot be read. Kept per file and time. */
  static Boolean snapshot(Path jar) {
    try {
      if (!Files.isRegularFile(jar)) return null;
      final String key = jar + "|" + Files.getLastModifiedTime(jar).toMillis();
      final Boolean known = SNAPSHOTS.get(key);
      if (known != null) return known;
      try (java.util.jar.JarFile jf = new java.util.jar.JarFile(jar.toFile(), false)) {
        final java.util.jar.Manifest m = jf.getManifest();
        final String cp = m == null ? null : m.getMainAttributes().getValue("Class-Path");
        final boolean snap = cp != null && cp.contains("-SNAPSHOT");
        SNAPSHOTS.put(key, snap);
        return snap;
      }
    } catch (IOException | RuntimeException x) {
      return null;
    }
  }

  /** The newest published release among the copies, or null (the copies come newest first). */
  public static Copy newestRelease(List<Copy> copies) {
    for (Copy c : copies) if (!c.dev) return c;
    return null;
  }

  /** The copies on this computer, newest first. */
  public static List<Copy> find() {
    final String os = Install.os();
    final Path home = Install.home();
    final List<Path> roots = new ArrayList<>();
    if (os.equals("mac")) {
      roots.add(Path.of("/Applications"));
      roots.add(home.resolve("Applications"));
    } else if (os.equals("win")) {
      for (String v : new String[] {"ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"}) {
        final String p = System.getenv(v);
        if (p != null) roots.add(Path.of(p));
      }
    } else {
      roots.add(home);
      roots.add(Path.of("/opt"));
      roots.add(Path.of("/usr/share"));   // the .deb and .rpm packages: /usr/share/vassal
    }
    final List<Copy> out = find(roots, os);
    if (os.equals("other")) {
      for (Path base : new Path[] {Path.of("/var/lib/flatpak/app"), home.resolve(".local/share/flatpak/app")}) {
        final Copy f = flatpak(base);
        if (f != null) out.add(f);
      }
      sort(out);
    }
    markRunning(out, processes());
    if (os.equals("mac") && out.stream().anyMatch(c -> c.running && !c.managers.isEmpty())) {
      markHidden(out, lsappinfo("list"), lsappinfo("visibleProcessList"));
    }
    return out;
  }

  /** What this user's processes are: each one's program and, where the system tells, its command line. */
  static List<String[]> processes() {
    final List<String[]> out = new ArrayList<>();
    try {
      final long me = ProcessHandle.current().pid();
      ProcessHandle.allProcesses().forEach(ph -> {
        if (ph.pid() == me || !ph.isAlive()) return;   // the helper runs a Vassal's Java too: never count itself
        final ProcessHandle.Info i = ph.info();
        out.add(new String[] {i.command().orElse(""), i.commandLine().orElse(""), String.valueOf(ph.pid())});
      });
    } catch (RuntimeException x) {
      // not allowed: nothing is shown as running
    }
    return out;
  }

  /**
   * Marks the copies whose Module Manager runs. A process belongs to a copy when its program or command line is in
   * the copy's folder; it is the Module Manager when its command line names VASSAL.launch.ModuleManager. Where the
   * system hides the command line (Windows, often), a Java program from inside the copy's folder counts: a copy's
   * Players run only while its Module Manager does.
   */
  static void markRunning(List<Copy> copies, List<String[]> procs) {
    markRunning(copies, procs, Install.os());
  }

  static void markRunning(List<Copy> copies, List<String[]> procs, String os) {
    for (Copy c : copies) {
      final String root = c.root().toString();
      for (String[] p : procs) {
        final String cmd = p[0];
        final String line = p[1];
        if (line.contains(Install.JAR_PREFIX)) continue;   // a pending-moves helper, this one or another
        // only Windows hides command lines; elsewhere a process without one is not taken for a Module Manager
        if (line.isEmpty() && !os.equals("win")) continue;
        // a jpackage-built app (Contents/app, Contents/runtime) runs the Module Manager inside its own launcher
        final boolean launcher = within(cmd, root) && cmd.endsWith("/Contents/MacOS/VASSAL");
        final boolean manager = line.isEmpty() ? within(cmd, root) && cmd.toLowerCase().contains("java")
          : line.contains("VASSAL.launch.ModuleManager") && (within(cmd, root) || line.contains(root + java.io.File.separator)
            || line.contains(root + "/"));
        if (launcher || manager) {
          c.running = true;
          if (p.length > 2) c.managers.add(Long.valueOf(p[2]));
        } else if ((line.contains("VASSAL.launch.Player") || line.contains("VASSAL.launch.Editor")) && (within(cmd, root) || line.contains(root + "/")
          || line.contains(root + java.io.File.separator))) {
          c.playing = true;
          if (p.length > 2) c.games.add(Long.valueOf(p[2]));
        }
      }
    }
  }

  private static boolean within(String path, String root) {
    return path.startsWith(root + java.io.File.separator) || path.startsWith(root + "/");
  }

  static List<Copy> find(List<Path> roots, String os) {
    final List<Copy> out = new ArrayList<>();
    for (Path r : roots) {
      if (!Files.isDirectory(r)) continue;
      try (DirectoryStream<Path> ds = Files.newDirectoryStream(r)) {
        for (Path p : ds) {
          final String n = p.getFileName().toString();
          if (!n.toLowerCase().startsWith("vassal")) continue;
          final Copy c = os.equals("mac") ? mac(p, n) : os.equals("win") ? win(p, n) : linux(p, n);
          if (c != null) out.add(c);
        }
      } catch (IOException | RuntimeException x) {
        // not readable: skip
      }
    }
    sort(out);
    return out;
  }

  /** Newest version first, then by name. */
  static void sort(List<Copy> out) {
    out.sort((a, b) -> {
      final int v = Install.compare(b.version, a.version);
      return v != 0 ? v : a.name.compareToIgnoreCase(b.name);
    });
  }

  private static Copy mac(Path p, String n) {
    if (!n.toLowerCase().endsWith(".app") || !Files.isDirectory(p)) return null;
    final Path plist = p.resolve("Contents").resolve("Info.plist");
    if (!Files.isRegularFile(plist)) return null;
    String v = "";
    try {
      final String t = new String(Files.readAllBytes(plist), StandardCharsets.UTF_8);
      final Matcher m = Pattern.compile("<key>CFBundleShortVersionString</key>\\s*<string>([^<]*)</string>").matcher(t);
      if (m.find()) v = m.group(1).trim();
    } catch (IOException x) {
      // version unknown
    }
    return new Copy(p, v, n.substring(0, n.length() - 4));
  }

  private static Copy win(Path p, String n) {
    final Path exe = p.resolve("VASSAL.exe");
    return Files.isRegularFile(exe) ? new Copy(exe, versionFromName(n), n) : null;
  }

  private static Copy linux(Path p, String n) {
    final Path sh = p.resolve("VASSAL.sh");
    if (!Files.isRegularFile(sh)) return null;
    final String v = versionFromName(n);
    return new Copy(sh, v.isEmpty() ? versionFromJar(engine(sh)) : v, n);   // /usr/share/vassal has no version in its name
  }

  /** Vassal's Flatpak app id (vassalengine/vassal dist/linux). */
  static final String FLATPAK_ID = "org.vassalengine.vassal";

  /** The Flatpak copy under one of Flatpak's app folders (system or the user's), or null. */
  static Copy flatpak(Path base) {
    try {
      final Path files = base.resolve(FLATPAK_ID).resolve("current").resolve("active").resolve("files");
      final Path sh = files.resolve("VASSAL.sh");
      return Files.isRegularFile(sh) ? new Copy(sh, versionFromJar(files.resolve("lib").resolve("Vengine.jar")), "Flatpak", FLATPAK_ID) : null;
    } catch (RuntimeException x) {
      return null;
    }
  }

  /** The version a Vengine.jar was built as (its git.properties), "" when it cannot be read. */
  static String versionFromJar(Path jar) {
    if (!Files.isRegularFile(jar)) return "";
    try (java.util.jar.JarFile jf = new java.util.jar.JarFile(jar.toFile(), false)) {
      final java.util.zip.ZipEntry e = jf.getEntry("git.properties");
      if (e != null) {
        final java.util.Properties p = new java.util.Properties();
        try (java.io.InputStream in = jf.getInputStream(e)) { p.load(in); }
        final String v = p.getProperty("git.version");
        if (v != null && !v.trim().isEmpty()) return v.trim();
      }
      final java.util.jar.Manifest m = jf.getManifest();
      final String v = m == null ? null : m.getMainAttributes().getValue("Implementation-Version");
      return v == null ? "" : v.trim();
    } catch (IOException | RuntimeException x) {
      return "";
    }
  }

  static String versionFromName(String n) {
    final Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)+)").matcher(n);
    return m.find() ? m.group(1) : "";
  }

  /** The output of macOS's lsappinfo (the apps the Dock and the window server know), or "" when it cannot be run. */
  static String lsappinfo(String what) {
    try {
      final Process p = new ProcessBuilder("/usr/bin/lsappinfo", what).redirectErrorStream(true).start();
      final byte[] b = p.getInputStream().readNBytes(1 << 20);
      if (!p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
        p.destroy();
        return "";
      }
      return new String(b, StandardCharsets.UTF_8);
    } catch (IOException | InterruptedException | RuntimeException x) {
      return "";
    }
  }

  /**
   * Marks running copies whose Module Manager the player cannot see: not a Dock app ("Foreground") in lsappinfo's list,
   * or one that is not in its visible list. Unknown (either output empty) marks nothing.
   */
  static void markHidden(List<Copy> copies, String list, String visible) {
    if (list.isEmpty() || visible.isEmpty()) return;
    final java.util.Map<Long, String> asnOfPid = new java.util.HashMap<>();
    final java.util.Map<Long, String> typeOfPid = new java.util.HashMap<>();
    String asn = null;
    final Pattern asnP = Pattern.compile("ASN:(0x[0-9a-fA-F]+-0x[0-9a-fA-F]+)");
    final Pattern pidP = Pattern.compile("pid = (\\d+) type=\"([A-Za-z]+)\"");
    for (String line : list.split("\\R")) {
      final Matcher pm = pidP.matcher(line);
      if (pm.find() && asn != null) {
        asnOfPid.put(Long.valueOf(pm.group(1)), asn);
        typeOfPid.put(Long.valueOf(pm.group(1)), pm.group(2));
        continue;
      }
      final Matcher am = asnP.matcher(line);
      if (am.find() && line.trim().matches("^(\\d+\\) )?\".*")) asn = am.group(1);
    }
    final java.util.Set<String> shown = new java.util.HashSet<>();
    final Matcher vm = asnP.matcher(visible);
    while (vm.find()) shown.add(vm.group(1));
    for (Copy c : copies) {
      if (!c.running || c.managers.isEmpty()) continue;
      boolean seen = false, docked = false;
      for (Long pid : c.managers) {
        final String a = asnOfPid.get(pid);
        if (a != null && "Foreground".equals(typeOfPid.get(pid))) {
          docked = true;
          if (shown.contains(a)) seen = true;
        }
      }
      c.hidden = !seen;
      c.noDock = !docked;
      boolean anyGameDocked = false;
      for (Long pid : c.games) if ("Foreground".equals(typeOfPid.get(pid))) anyGameDocked = true;
      c.gamesNoDock = !c.games.isEmpty() && !anyGameDocked;
      c.frontPid = 0;
      for (Long pid : c.managers) if (c.frontPid == 0 && "Foreground".equals(typeOfPid.get(pid))) c.frontPid = pid;
      for (Long pid : c.games) if (c.frontPid == 0 && "Foreground".equals(typeOfPid.get(pid))) c.frontPid = pid;
    }
  }

  /**
   * Quits a copy's Module Manager, one left running with no window (Mark, 11 Dec 2026: after a crash a windowless
   * Module Manager kept "(running)" on and could not be found in the Dock). Asks it to end as a normal quit would.
   */
  static int quit(Copy c) {
    int n = 0;
    for (Long pid : c.managers) {
      final java.util.Optional<ProcessHandle> ph = ProcessHandle.of(pid);
      final String cl = ph.isPresent() ? ph.get().info().commandLine().orElse("") : "";
      if (ph.isPresent() && (cl.contains("VASSAL.launch.ModuleManager") || cl.contains("VASSAL.launch.Player")
        || cl.contains("VASSAL.launch.Editor"))
        || ph.isPresent() && ph.get().info().command().orElse("").endsWith("/Contents/MacOS/VASSAL")) {
        if (ph.get().destroy()) n++;
      }
    }
    return n;
  }

  /**
   * Brings a running copy's windows to the front (Mark, 11 Dec 2026: "ability to bring that program to the foreground
   * could be useful"). On a Mac, asks AppKit to activate that process with all its windows; needs no permission.
   * False when there is nothing in the Dock to bring forward, or it could not be asked.
   */
  static boolean front(Copy c) {
    if (c.frontPid <= 0 || !Install.os().equals("mac")) return false;
    try {
      final Process p = new ProcessBuilder(frontCommand(c.frontPid)).redirectErrorStream(true).start();
      p.getInputStream().readNBytes(1 << 16);
      if (!p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) {
        p.destroy();
        return false;
      }
      boolean ok = p.exitValue() == 0;
      // its Module Manager: Launch Services as well, by that copy's app, which goes to the running one (tried on macOS 26:
      // no second Vassal started)
      if (c.managers.contains(c.frontPid) && c.start.toString().endsWith(".app")) {
        final Process o = new ProcessBuilder("/usr/bin/open", "-a", c.start.toString()).redirectErrorStream(true).start();
        o.getInputStream().readNBytes(1 << 16);
        if (o.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) ok |= o.exitValue() == 0;
        else o.destroy();
      }
      return ok;
    } catch (IOException | InterruptedException | RuntimeException x) {
      return false;
    }
  }

  /** The command that activates process pid on a Mac. */
  static List<String> frontCommand(long pid) {
    return java.util.Arrays.asList("/usr/bin/osascript", "-l", "JavaScript", "-e",
      "ObjC.import('AppKit'); const a = $.NSRunningApplication.runningApplicationWithProcessIdentifier(" + pid
        + "); if (!a || a.isNil()) { throw new Error('gone'); } a.unhide; a.activateWithOptions(3);");
  }

  /** Starts that copy's Module Manager. */
  static void start(Copy c) throws IOException {
    final String os = Install.os();
    final List<String> cmd = new ArrayList<>();
    if (os.equals("mac")) {
      cmd.add("open");
      cmd.add("-n");                // a new one even if another copy of Vassal is open
      cmd.add(c.start.toString());
    } else if (os.equals("win")) {
      cmd.add(c.start.toString());
    } else if (c.flatpak != null) {
      cmd.add(Install.tool("flatpak"));
      cmd.add("run");
      cmd.add(c.flatpak);
    } else {
      cmd.add("/bin/sh");
      cmd.add(c.start.toString());
    }
    new ProcessBuilder(cmd).directory(c.start.getParent().toFile()).redirectErrorStream(true)
      .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
  }
}
