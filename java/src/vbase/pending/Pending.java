// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.pending;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pending moves: what a module tells the pending-moves helper, a small program that runs on its own (outside Vassal,
 * started at login) and shows how many games wait on the player, in the Mac menu bar or the Windows tray, after every
 * module has closed. Mark, 9 Dec 2026: a "generic one-stop persistent display" of pending moves, "independent of
 * vassal".
 * <p>
 * Each module ("source") owns one file, {@code <folder>/sources/<source>.json}, and writes it whole. The file holds:
 * <ul>
 * <li>{@code waiting}: the games the module knows wait on the player now, and when it said so ({@code reported})
 * ({@link #report});</li>
 * <li>{@code server}: a game server the helper asks itself, every few minutes, while no module is open
 * ({@link #server}); it answers {@code {"waiting": [entries]}};</li>
 * <li>{@code watch}: folders the helper watches for opponents' move files (play by email or a shared folder): a file
 * that matches and is newer than {@code seen} is a game waiting ({@link #watch}).</li>
 * </ul>
 * The folder is {@code ~/Library/Application Support/Vassal Modules/pending} on a Mac, {@code %APPDATA%\Vassal
 * Modules\pending} on Windows and {@code ~/.local/share/Vassal Modules/pending} elsewhere; the system property
 * {@code vbase.pending.folder} moves it, and {@code vbase.pending.appData} moves the whole app data folder (tests).
 * The files are the player's alone (owner read and write only, where the system has POSIX permissions), as a
 * server's headers may hold a player token. Writing works whether the helper runs or not. Never throws: a module
 * must not fail because its report could not be written; the methods return false then.
 */
public final class Pending {
  private Pending() { }

  /** The clock (the tests set their own). */
  static java.util.function.LongSupplier clock = System::currentTimeMillis;

  /** The file format; a helper ignores a file with a newer one. */
  public static final int FORMAT = 1;

  /** The pending folder. */
  public static Path folder() {
    final String p = System.getProperty("vbase.pending.folder");
    if (p != null && !p.isEmpty()) return Path.of(p);
    return appData().resolve("Vassal Modules").resolve("pending");
  }

  /** The per-user application data folder of this system. */
  static Path appData() {
    final String o = System.getProperty("vbase.pending.appData");
    if (o != null && !o.isEmpty()) return Path.of(o);
    final String os = System.getProperty("os.name", "").toLowerCase();
    final Path home = Path.of(System.getProperty("user.home"));
    if (os.contains("mac")) return home.resolve("Library").resolve("Application Support");
    if (os.contains("win")) {
      final String a = System.getenv("APPDATA");
      return a != null ? Path.of(a) : home.resolve("AppData").resolve("Roaming");
    }
    // inside Vassal's Flatpak XDG_DATA_HOME is the sandbox's own (~/.var/app/...): use the player's real one, which
    // the Flatpak can reach (it shares the home folder), so every module and the helper see one pending folder
    final String x = inFlatpak() ? null : System.getenv("XDG_DATA_HOME");
    return x != null && !x.isEmpty() ? Path.of(x) : home.resolve(".local").resolve("share");
  }

  /** Whether this Java runs inside a Flatpak sandbox (Linux: Vassal's Flatpak, org.vassalengine.vassal). */
  static boolean inFlatpak() {
    if (System.getProperty("vbase.pending.flatpak") != null) return Boolean.getBoolean("vbase.pending.flatpak");
    final String id = System.getenv("FLATPAK_ID");
    return id != null && !id.isEmpty() || java.nio.file.Files.exists(Path.of("/.flatpak-info"));
  }

  /** A source's file. The id keeps letters, digits, '-' and '_' only. */
  public static Path file(String source) {
    return folder().resolve("sources").resolve(safe(source) + ".json");
  }

  static String safe(String s) {
    final String t = s == null ? "" : s.trim().replaceAll("[^A-Za-z0-9_-]+", "-").replaceAll("^-+|-+$", "");
    return t.isEmpty() ? "module" : t;
  }

  /**
   * Says which of this source's games wait on the player now, replacing what it said before (an empty list clears
   * them). Keeps the source's server and watched folders.
   *
   * @param source the module's id, e.g. "waterloo200"
   * @param label the module's name for people, e.g. "Waterloo 200"
   */
  public static boolean report(String source, String label, List<Entry> waiting) {
    return edit(source, m -> {
    m.put("label", label);
    final List<Object> l = new ArrayList<>();
    if (waiting != null) for (Entry e : waiting) if (e != null) l.add(e.toMap());
    m.put("waiting", l);
    m.put("reported", clock.getAsLong());
    });
  }

  /**
   * Gives the helper a game server to ask while the module is closed: an https URL answering
   * {@code {"waiting": [entries]}} for this player. Null url removes it.
   *
   * @param everySeconds how often to ask (at least 60)
   * @param headers extra request headers (e.g. a player token), or null
   */
  public static boolean server(String source, String label, String url, int everySeconds, Map<String, String> headers) {
    return edit(source, m -> {
    m.put("label", label);
    if (url == null) m.remove("server");
    else {
      final Map<String, Object> s = new LinkedHashMap<>();
      s.put("url", url);
      s.put("every", (long) Math.max(60, everySeconds));
      s.put("refresh", clock.getAsLong());   // a new or changed server is asked at once
      if (headers != null && !headers.isEmpty()) s.put("headers", new LinkedHashMap<>(headers));
      m.put("server", s);
    }
    });
  }

  /**
   * Has the helper watch a folder for opponents' move files: each file whose name matches the glob (e.g.
   * {@code *.vlog}) and that changed after {@code seen} (epoch ms) is a game waiting. Call again with a new
   * {@code seen} when the player has dealt with them (e.g. as the module closes). Replaces a watch of the same folder;
   * a null pattern removes it.
   *
   * @param game the game's name for the helper's list
   */
  public static boolean watch(String source, String label, String game, Path dir, String pattern, long seen) {
    return edit(source, m -> {
    m.put("label", label);
    final List<Object> ws = new ArrayList<>();
    final String d = dir.toAbsolutePath().normalize().toString();
    for (Object o : Json.list(m, "watch")) {
      if (o instanceof Map && !d.equals(Json.str((Map<?, ?>) o, "folder"))) ws.add(o);
    }
    if (pattern != null) {
      final Map<String, Object> w = new LinkedHashMap<>();
      w.put("folder", d);
      w.put("pattern", pattern);
      w.put("game", game);
      w.put("seen", seen);
      ws.add(w);
    }
    if (ws.isEmpty()) m.remove("watch"); else m.put("watch", ws);
    });
  }

  /**
   * Says which version of the module the player has and where its full releases are published, for the helper's
   * update line: a GitHub repository (e.g. "RiverWanderer-Vassal/vassal-module-issues") whose release tags are
   * {@code <tag>-vX.Y.Z}. Pre-releases there are never shown. A null repository removes it.
   */
  public static boolean module(String source, String label, String version, String releasesRepo, String tag) {
    return edit(source, m -> {
    m.put("label", label);
    if (releasesRepo == null || version == null || tag == null) m.remove("module");
    else {
      final Map<String, Object> mod = new LinkedHashMap<>();
      mod.put("version", version);
      mod.put("releases", releasesRepo);
      mod.put("tag", tag);
      m.put("module", mod);
    }
    });
  }

  /** How many recent games a source keeps. */
  static final int RECENT = 8;

  /**
   * Adds a game file (a save or log the player opened or saved) to the source's recent games, newest first, for the
   * helper's Recent games menu.
   *
   * @param title what the menu says, e.g. "Here I Stand: turn 4"
   */
  public static boolean recent(String source, String label, String title, Path file) {
    if (!Helper.GAME_FILE.matcher(String.valueOf(file.getFileName())).matches()) return false;   // saves and logs only
    return edit(source, m -> {
    m.put("label", label);
    final String p = file.toAbsolutePath().normalize().toString();
    final List<Object> l = new ArrayList<>();
    final Map<String, Object> e = new LinkedHashMap<>();
    e.put("title", title);
    e.put("open", p);
    e.put("when", clock.getAsLong());
    l.add(e);
    for (Object o : Json.list(m, "recent")) {
      if (o instanceof Map && !p.equals(Json.str((Map<?, ?>) o, "open")) && l.size() < RECENT) l.add(o);
    }
    m.put("recent", l);
    });
  }

  /**
   * Has the helper ask this source's server at its next look (within seconds), whatever its interval: a module that
   * starts or learns of a move calls it. Nothing when the source has no server.
   */
  @SuppressWarnings("unchecked")
  public static boolean refresh(String source) {
    return edit(source, m -> {
      final Object s = m.get("server");
      if (s instanceof Map) ((Map<String, Object>) s).put("refresh", clock.getAsLong());
    });
  }

  /**
   * Whether the source has a server whose key still works, as far as the helper knows: false when there is none, or
   * the server last refused its key (signed out, or another key replaced it). A module then gives it a new key.
   */
  public static boolean serverWorks(String source) {
    final Object s = read(source).get("server");
    if (!(s instanceof Map)) return false;
    try {
      final Path c = folder().resolve("cache").resolve(safe(source) + ".json");
      if (!Files.isRegularFile(c)) return true;
      final Object o = Json.parse(new String(Files.readAllBytes(c), StandardCharsets.UTF_8));
      return !(o instanceof Map && Boolean.TRUE.equals(((Map<?, ?>) o).get("refused")));
    } catch (IOException | RuntimeException x) {
      return true;
    }
  }

  /** Forgets the source altogether (e.g. the player turned the badge off for this module). */
  public static boolean remove(String source) {
    try {
      Files.deleteIfExists(file(source));
      return true;
    } catch (IOException | RuntimeException x) {
      return false;
    }
  }

  /**
   * Changes a source's file under a lock, so two writers (two Vassal windows, or a report and a recent game at once)
   * never lose each other's changes.
   */
  static synchronized boolean edit(String source, java.util.function.Consumer<Map<String, Object>> change) {
    final Path lockPath = folder().resolve("sources").resolve(safe(source) + ".lock");
    try {
      Files.createDirectories(lockPath.getParent());
      try (java.nio.channels.FileChannel ch = java.nio.channels.FileChannel.open(lockPath,
        java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE);
        java.nio.channels.FileLock l = ch.lock()) {
        final Map<String, Object> m = read(source);
        change.accept(m);
        return write(source, m);
      }
    } catch (IOException | RuntimeException x) {
      return false;
    }
  }

  /** The source's file as a map; empty when missing or unreadable. */
  @SuppressWarnings("unchecked")
  static Map<String, Object> read(String source) {
    try {
      final Path f = file(source);
      if (Files.isRegularFile(f)) {
        final Object o = Json.parse(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
        if (o instanceof Map) return (Map<String, Object>) o;
      }
    } catch (IOException | RuntimeException x) {
      // unreadable: start again
    }
    return new LinkedHashMap<>();
  }

  static boolean write(String source, Map<String, Object> m) {
    try {
      final Map<String, Object> out = new LinkedHashMap<>();
      out.put("format", (long) FORMAT);
      out.put("source", safe(source));
      for (Map.Entry<String, Object> e : m.entrySet()) out.putIfAbsent(e.getKey(), e.getValue());
      out.put("updated", clock.getAsLong());
      writeAtomically(file(source), Json.write(out));
      return true;
    } catch (IOException | RuntimeException x) {
      return false;
    }
  }

  private static boolean posix(Path p) {
    try {
      return Files.getFileStore(p).supportsFileAttributeView("posix");
    } catch (IOException | RuntimeException x) {
      return false;
    }
  }

  /** The pending folders are the player's alone (rwx------) where POSIX. */
  static void ownerOnlyDir(Path d) {
    try {
      if (posix(d)) Files.setPosixFilePermissions(d, java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"));
    } catch (IOException | RuntimeException x) {
      // left as it was
    }
  }

  /** Owner read and write only, where the file system has POSIX permissions (not on Windows, where a user's
   * AppData is already the user's own). */
  static void ownerOnly(Path f) {
    try {
      if (Files.getFileStore(f).supportsFileAttributeView("posix")) {
        Files.setPosixFilePermissions(f, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
      }
    } catch (IOException | RuntimeException x) {
      // left as the system made it
    }
  }

  /** Writes through a temporary file and a rename, so the helper never reads half a file. */
  static void writeAtomically(Path f, String text) throws IOException { writeAtomically(f, text, true); }

  static void writeAtomically(Path f, String text, boolean ownFolder) throws IOException {
    Files.createDirectories(f.getParent());
    if (ownFolder) ownerOnlyDir(f.getParent());
    final Path tmp = posix(f.getParent())
      ? Files.createTempFile(f.getParent(), f.getFileName().toString(), ".tmp",
        java.nio.file.attribute.PosixFilePermissions.asFileAttribute(java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")))
      : Files.createTempFile(f.getParent(), f.getFileName().toString(), ".tmp");   // never a world-readable moment
    Files.write(tmp, text.getBytes(StandardCharsets.UTF_8));
    try {
      Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (AtomicMoveNotSupportedException x) {
      Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
    }
  }
}
