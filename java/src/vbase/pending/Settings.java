// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.pending;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The helper's own settings (its Settings submenu), in {@code <pending folder>/settings.json}: notices on or off,
 * online update checks on or off, the player's own watched folders, the versions they asked not to be reminded of, and
 * the move files they have opened (each counts as dealt with until it changes again).
 */
final class Settings {
  final Path file;
  boolean notify = true;
  boolean checkUpdates = true;
  /** The player's choice in Settings; modules never turn it back on. */
  boolean startAtLogin = true;
  /** The player's own watched folders (absolute path to when it was added): each looks for Vassal saves and logs
   * that changed after that. */
  final Map<String, Long> folders = new LinkedHashMap<>();
  /** "id version" pairs not to remind about, e.g. "vassal 3.8.5", "hereistand 0.3.44". */
  final List<String> skipped = new ArrayList<>();
  /** Opened move files: path to the modified time it had when opened. */
  final Map<String, Long> opened = new LinkedHashMap<>();

  /** The glob the player's own watched folders use. */
  static final String MOVE_FILES = "*.{vsav,vlog}";

  Settings(Path folder) {
    file = folder.resolve("settings.json");
  }

  Settings load() {
    try {
      if (!Files.isRegularFile(file) || Files.size(file) > Collector.MAX_FILE) return this;
      final Object o = Json.parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
      if (!(o instanceof Map)) return this;
      final Map<?, ?> m = (Map<?, ?>) o;
      notify = !Boolean.FALSE.equals(m.get("notify"));
      checkUpdates = !Boolean.FALSE.equals(m.get("checkUpdates"));
      startAtLogin = !Boolean.FALSE.equals(m.get("startAtLogin"));
      folders.clear();
      final Object fo = m.get("folders");
      if (fo instanceof Map) for (Map.Entry<?, ?> e : ((Map<?, ?>) fo).entrySet()) {
        if (e.getValue() instanceof Number) folders.put(String.valueOf(e.getKey()), ((Number) e.getValue()).longValue());
      }
      skipped.clear();
      for (Object f : Json.list(m, "skipped")) if (f != null) skipped.add(String.valueOf(f));
      opened.clear();
      final Object op = m.get("opened");
      if (op instanceof Map) for (Map.Entry<?, ?> e : ((Map<?, ?>) op).entrySet()) {
        if (e.getValue() instanceof Number) opened.put(String.valueOf(e.getKey()), ((Number) e.getValue()).longValue());
      }
    } catch (IOException | RuntimeException x) {
      // unreadable: defaults
    }
    return this;
  }

  void save() throws IOException {
    final Map<String, Object> m = new LinkedHashMap<>();
    m.put("notify", notify);
    m.put("checkUpdates", checkUpdates);
    m.put("startAtLogin", startAtLogin);
    m.put("folders", folders);
    m.put("skipped", skipped);
    // forget opened files that are gone, so the file stays small
    opened.keySet().removeIf(p -> !Files.exists(Path.of(p)));
    m.put("opened", opened);
    Pending.writeAtomically(file, Json.write(m));
  }

  /**
   * Starts watching a folder. The move files already there are not new moves (they count as dealt with); anything that
   * arrives later counts, whatever its date (cloud sync keeps the sender's time; Fable review, 9 Dec 2026).
   */
  void addFolder(String dir, long now) throws IOException {
    folders.put(dir, now);
    try (java.nio.file.DirectoryStream<Path> ds = Files.newDirectoryStream(Path.of(dir), MOVE_FILES)) {
      for (Path p : ds) opened.put(p.toString(), Files.getLastModifiedTime(p).toMillis());
    }
  }

  /** Whether a move file was opened from the menu and has not changed since. */
  boolean dealtWith(String path, long modified) {
    final Long t = opened.get(path);
    return t != null && t == modified;   // any other time, older too, is a new file
  }
}
