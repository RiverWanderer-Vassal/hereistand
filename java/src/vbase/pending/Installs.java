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
 * user's own) on a Mac for apps named VASSAL..., in Program Files on Windows for VASSAL-x.y.z folders, and in the
 * home folder and /opt on Linux. Newest version first.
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

    Copy(Path start, String version, String name) {
      this.start = start;
      this.version = version == null ? "" : version;
      this.name = name;
      this.dev = dev(this.version, name, snapshot(engine(start)));
    }

    /** "Vassal 3.8.4", with the copy's own name when that says more (e.g. "Vassal 3.8.4 (VASSAL BigMac)"). */
    public String label() {
      final String v = "Vassal" + (version.isEmpty() ? "" : " " + version);
      final String plain = name.replaceAll("(?i)^vassal[ -]*", "").trim();
      return plain.isEmpty() || plain.equals(version) ? v : v + " (" + name + ")";
    }

    /** The folder it lives in: the .app on a Mac, the install folder elsewhere. */
    Path root() {
      return start.getFileName() != null && start.getFileName().toString().toLowerCase().endsWith(".app")
        ? start : start.getParent();
    }

    @Override public String toString() { return label() + (dev ? " [dev]" : "") + (running ? " (running)" : ""); }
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
    }
    final List<Copy> out = find(roots, os);
    markRunning(out, processes());
    return out;
  }

  /** What this user's processes are: each one's program and, where the system tells, its command line. */
  static List<String[]> processes() {
    final List<String[]> out = new ArrayList<>();
    try {
      ProcessHandle.allProcesses().forEach(ph -> {
        final ProcessHandle.Info i = ph.info();
        out.add(new String[] {i.command().orElse(""), i.commandLine().orElse("")});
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
    for (Copy c : copies) {
      final String root = c.root().toString();
      for (String[] p : procs) {
        final String cmd = p[0];
        final String line = p[1];
        // a jpackage-built app (Contents/app, Contents/runtime) runs the Module Manager inside its own launcher
        final boolean launcher = within(cmd, root) && cmd.endsWith("/Contents/MacOS/VASSAL");
        final boolean manager = line.isEmpty() ? within(cmd, root) && cmd.toLowerCase().contains("java")
          : line.contains("VASSAL.launch.ModuleManager") && (within(cmd, root) || line.contains(root + java.io.File.separator)
            || line.contains(root + "/"));
        if (launcher || manager) {
          c.running = true;
          break;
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
    out.sort((a, b) -> {
      final int v = Install.compare(b.version, a.version);
      return v != 0 ? v : a.name.compareToIgnoreCase(b.name);
    });
    return out;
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
    return Files.isRegularFile(sh) ? new Copy(sh, versionFromName(n), n) : null;
  }

  static String versionFromName(String n) {
    final Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)+)").matcher(n);
    return m.find() ? m.group(1) : "";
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
    } else {
      cmd.add("/bin/sh");
      cmd.add(c.start.toString());
    }
    new ProcessBuilder(cmd).directory(c.start.getParent().toFile()).redirectErrorStream(true)
      .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
  }
}
