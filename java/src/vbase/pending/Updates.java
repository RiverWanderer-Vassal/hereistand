// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.pending;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Update checks for the helper: a newer Vassal than any copy installed, and a newer release of each module a player
 * has (each module says its version and where its releases are, {@link Pending#module}). Full releases only: a
 * GitHub pre-release or draft never counts (Mark, 9 Dec 2026: "dev releases should not appear in the V+ widget").
 * Each line opens the release's page, never a download. Asks GitHub at most once a day, and only when the player has
 * online checks on; the answers are kept in {@code <pending folder>/cache/updates.json}.
 */
final class Updates {
  /** Vassal's own releases. */
  static final String VASSAL_REPO = "vassalengine/vassal";
  static final long EVERY = 24L * 3600_000L;

  /** One update. */
  static final class Update {
    final String id;
    final String label;
    final String version;
    final String page;
    Update(String id, String label, String version, String page) {
      this.id = id;
      this.label = label;
      this.version = version;
      this.page = page;
    }
    /** "Here I Stand 0.3.44 is out". */
    String text() { return label + " " + version + " is out"; }
    /** The key that "Don't remind me" stores. */
    String key() { return id + " " + version; }
    @Override public String toString() { return key(); }
  }

  private final Path folder;
  private final Collector.Fetch fetch;

  Updates(Path folder, Collector.Fetch fetch) {
    this.folder = folder;
    this.fetch = fetch;
  }

  /**
   * The updates to show now.
   *
   * @param ask whether to ask GitHub (when online checks are on and a day has passed); false uses the kept answers
   * @param installedVassal the newest installed Vassal's version, "" when none found
   */
  List<Update> find(long now, boolean ask, String installedVassal, Settings s) {
    final List<Update> out = new ArrayList<>();
    final Map<String, Object> cache = readCache();
    // Vassal
    if (!installedVassal.isEmpty()) {
      final Map<?, ?> r = latest(cache, "vassal", VASSAL_REPO, "", now, ask);
      if (r != null) {
        final String v = Json.str(r, "version");
        if (v != null && Install.compare(v, installedVassal) > 0) out.add(new Update("vassal", "Vassal", v, Json.str(r, "page")));
      }
    }
    // each module the player has
    final Path dir = folder.resolve("sources");
    if (Files.isDirectory(dir)) {
      try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) {
        for (Path f : ds) {
          final Object o;
          try {
            if (Files.size(f) > Collector.MAX_FILE) continue;
            o = Json.parse(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
          } catch (Throwable x) {
            continue;
          }
          if (!(o instanceof Map) || !(((Map<?, ?>) o).get("module") instanceof Map)) continue;
          final Map<?, ?> mod = (Map<?, ?>) ((Map<?, ?>) o).get("module");
          final String have = Json.str(mod, "version"), repo = Json.str(mod, "releases"), tag = Json.str(mod, "tag");
          final String label = Json.str((Map<?, ?>) o, "label");
          if (have == null || repo == null || tag == null) continue;
          final Map<?, ?> r = latest(cache, "module " + repo + " " + tag, repo, tag, now, ask);
          if (r == null) continue;
          final String v = Json.str(r, "version");
          if (v != null && Install.compare(v, have) > 0) out.add(new Update(tag, label != null ? label : tag, v, Json.str(r, "page")));
        }
      } catch (IOException x) {
        // nothing to say
      }
    }
    if (ask) writeCache(cache);
    out.removeIf(u -> s.skipped.contains(u.key()) || u.page == null);
    return out;
  }

  /** The latest full release, from the cache or (when due) from GitHub: {version, page}. */
  @SuppressWarnings("unchecked")
  private Map<?, ?> latest(Map<String, Object> cache, String key, String repo, String tag, long now, boolean ask) {
    final Object c = cache.get(key);
    final Map<?, ?> old = c instanceof Map ? (Map<?, ?>) c : null;
    final long tried = old == null ? 0 : Json.num(old, "tried", 0);
    // an answer kept by another helper version is asked again at once: an older helper may have kept a failure this
    // one would not have (Mark, 10 Dec 2026: 0.11.2's "answer too long" held back 0.12.2's Vassal notice for an hour)
    final boolean mine = old != null && Helper.VERSION.equals(Json.str(old, "helper"));
    if (!ask || (mine && now - tried < EVERY && tried <= now)) return old;
    final Map<String, Object> m = new LinkedHashMap<>();
    m.put("tried", now);
    m.put("helper", Helper.VERSION);
    try {
      if (!repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) throw new IOException("not a GitHub repository: " + repo);
      final List<Object> all = new ArrayList<>();
      // Vassal's own: GitHub's latest full release alone. Its full list, with long release notes, runs past the 1 MB
      // an answer may be, so the check never got an answer (Mark, 10 Dec 2026: no notice with 3.8.2 installed).
      if (tag.isEmpty()) {
        final Object o = Json.parse(fetch.get("https://api.github.com/repos/" + repo + "/releases/latest",
          Map.of("Accept", "application/vnd.github+json")));
        if (o instanceof Map) all.add(o);
      }
      // a module's: every page (a shared releases repository holds many modules), at most 5 x 100 releases
      for (int page = 1; page <= 5 && !tag.isEmpty(); page++) {
        final Object o = Json.parse(fetch.get("https://api.github.com/repos/" + repo + "/releases?per_page=100&page=" + page,
          Map.of("Accept", "application/vnd.github+json")));
        if (!(o instanceof List)) break;
        all.addAll((List<?>) o);
        if (((List<?>) o).size() < 100) break;
      }
      final Map<?, ?> best = pick(all, tag);
      if (best != null) {
        m.put("version", versionOf(Json.str(best, "tag_name"), tag));
        // the page is built here from the repository and the tag, never taken from the answer
        m.put("page", "https://github.com/" + repo + "/releases/tag/"
          + java.net.URLEncoder.encode(Json.str(best, "tag_name"), java.nio.charset.StandardCharsets.UTF_8));
      }
    } catch (IOException | RuntimeException x) {
      if (old != null) {
        if (old.get("version") != null) m.put("version", old.get("version"));
        if (old.get("page") != null) m.put("page", old.get("page"));
      }
      m.put("error", String.valueOf(x.getMessage()));
      m.put("tried", now - EVERY + 3600_000L);   // a failed check is tried again in an hour, not a day
    }
    cache.put(key, m);
    return m;
  }

  /**
   * The newest full release in a GitHub release list whose tag belongs to the module: "TAG-vX.Y.Z" (or, with no tag
   * prefix, any "X.Y.Z" or "vX.Y.Z", as Vassal's own). Pre-releases and drafts never count.
   */
  static Map<?, ?> pick(Object list, String tag) {
    if (!(list instanceof List)) return null;
    Map<?, ?> best = null;
    String bestV = null;
    for (Object o : (List<?>) list) {
      if (!(o instanceof Map)) continue;
      final Map<?, ?> r = (Map<?, ?>) o;
      if (Boolean.TRUE.equals(r.get("prerelease")) || Boolean.TRUE.equals(r.get("draft"))) continue;
      final String v = versionOf(Json.str(r, "tag_name"), tag);
      if (v == null) continue;
      if (bestV == null || Install.compare(v, bestV) > 0) {
        best = r;
        bestV = v;
      }
    }
    return best;
  }

  /** The version in a release tag, or null when the tag is not this module's (or not a plain version). */
  static String versionOf(String tagName, String tag) {
    if (tagName == null) return null;
    String t = tagName;
    if (!tag.isEmpty()) {
      if (!t.toLowerCase().startsWith(tag.toLowerCase() + "-")) return null;
      t = t.substring(tag.length() + 1);
    }
    if (t.startsWith("v") || t.startsWith("V")) t = t.substring(1);
    return t.matches("\\d+(\\.\\d+)*") ? t : null;
  }

  private Path cacheFile() { return folder.resolve("cache").resolve("updates.json"); }

  @SuppressWarnings("unchecked")
  private Map<String, Object> readCache() {
    try {
      if (Files.isRegularFile(cacheFile())) {
        final Object o = Json.parse(new String(Files.readAllBytes(cacheFile()), StandardCharsets.UTF_8));
        if (o instanceof Map) return (Map<String, Object>) o;
      }
    } catch (IOException | RuntimeException x) {
      // start again
    }
    return new LinkedHashMap<>();
  }

  private void writeCache(Map<String, Object> cache) {
    try {
      Pending.writeAtomically(cacheFile(), Json.write(cache));
    } catch (IOException x) {
      // asked again next time
    }
  }
}
