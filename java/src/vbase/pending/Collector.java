// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.pending;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The helper's view of the pending folder, with no screen: reads every source's file, asks the game servers that are
 * due, scans the watched folders, and gives the games waiting, oldest first. The helper's window code
 * ({@link Helper}) only shows what this returns, so all of it is tested headless.
 * <p>
 * For a source with a server, the newer of two says which games wait: the module's own report (written while it is
 * open) or the server's last answer (kept in {@code <folder>/cache/<source>.json}).
 */
public final class Collector {
  private final Path folder;
  /** Overridable for the tests: fetches a URL with headers, returns the body. */
  interface Fetch { String get(String url, Map<String, String> headers) throws IOException; }
  private final Fetch fetch;

  /** The largest source file read, and the most games one source may list. */
  static final long MAX_FILE = 256 * 1024;
  static final int MAX_ENTRIES = 50;
  /** The longest a server may take, all told. */
  static final long DEADLINE_MS = 20_000;

  /**
   * Ask every server on the next pass, whatever its interval says: set by the helper as it starts and by its menu's
   * Refresh (Mark, 13 Dec 2026), cleared after that pass.
   */
  public volatile boolean askAll;

  /** The last problem per source (unreadable file, server down), for the helper's menu; empty when all is well. */
  public final Map<String, String> problems = new LinkedHashMap<>();

  public Collector(Path folder) { this(folder, Collector::httpGet); }

  Collector(Path folder, Fetch fetch) {
    this.folder = folder;
    this.fetch = fetch;
  }

  /** A waiting game with the source it came from. */
  public static final class Item {
    public final String source;
    public final String sourceLabel;
    public final Entry entry;
    Item(String source, String sourceLabel, Entry entry) {
      this.source = source;
      this.sourceLabel = sourceLabel;
      this.entry = entry;
    }
    @Override public String toString() { return source + "/" + entry.id; }
  }

  /**
   * Everything waiting now.
   *
   * @param now epoch ms
   * @param askServers whether to ask the servers that are due (false: use their last answers)
   */
  public List<Item> collect(long now, boolean askServers) { return collect(now, askServers, null); }

  /**
   * As {@link #collect(long, boolean)}, adding the player's own watched folders from the helper's settings and leaving
   * out move files they have opened from the menu and that have not changed since.
   */
  List<Item> collect(long now, boolean askServers, Settings settings) {
    problems.clear();
    final List<Item> out = new ArrayList<>();
    final Path dir = folder.resolve("sources");
    if (Files.isDirectory(dir)) {
      try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) {
        for (Path f : ds) {
          try {
            collectSource(f, now, askServers, out);
          } catch (Throwable t) {   // one bad source never stops the others (a StackOverflowError included)
            problems.put(f.getFileName().toString(), "skipped: " + t);
          }
        }
      } catch (IOException x) {
        problems.put("", "cannot read " + dir + ": " + x.getMessage());
      }
    }
    if (settings != null) {
      for (Map.Entry<String, Long> fe : settings.folders.entrySet()) {
        final String f = fe.getKey();
        final Map<String, Object> w = new LinkedHashMap<>();
        w.put("folder", f);
        w.put("pattern", Settings.MOVE_FILES);
        w.put("game", Path.of(f).getFileName() == null ? f : Path.of(f).getFileName().toString());
        w.put("seen", 0L);   // what was there when added is in settings.opened (dealt with)
        scan("folder", "Watched folder", w, out);
      }
      out.removeIf(i -> i.entry.open != null && i.entry.since > 0 && settings.dealtWith(i.entry.open, i.entry.since));
      // the same file found twice (a module's watch and the player's) counts once
      final java.util.Set<String> seenPaths = new java.util.HashSet<>();
      out.removeIf(i -> i.entry.open != null && !seenPaths.add(i.entry.open));
    }
    if (askServers) askAll = false;
    out.sort(Comparator.comparingLong((Item i) -> i.entry.since == 0 ? Long.MAX_VALUE : i.entry.since)
      .thenComparing(i -> i.entry.label()));
    return out;
  }

  private void collectSource(Path f, long now, boolean askServers, List<Item> out) {
    final String name = f.getFileName().toString().replaceFirst("\\.json$", "");
    final Map<?, ?> m;
    try {
      if (Files.size(f) > MAX_FILE) throw new IOException("over " + MAX_FILE / 1024 + " KB");
      final Object o = Json.parse(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
      if (!(o instanceof Map)) throw new IllegalArgumentException("not an object");
      m = (Map<?, ?>) o;
    } catch (IOException | RuntimeException x) {
      problems.put(name, "unreadable: " + x.getMessage());
      return;
    }
    if (Json.num(m, "format", 1) > Pending.FORMAT) {
      problems.put(name, "written by a newer module: update the helper");
      return;
    }
    final String label = Json.str(m, "label") != null ? Json.str(m, "label") : name;
    final long reported = Json.num(m, "reported", 0);
    List<Object> waiting = Json.list(m, "waiting");

    final Object srv = m.get("server");
    if (srv instanceof Map) {
      final Map<?, ?> s = (Map<?, ?>) srv;
      long written = 0;
      try {
        written = Files.getLastModifiedTime(f).toMillis();
      } catch (IOException x) {
        // unknown: as if not written since
      }
      final Map<?, ?> cache = askServers ? askIfDue(name, s, now, written) : readCache(name);
      if (cache != null && Json.num(cache, "checked", 0) > reported) waiting = Json.list(cache, "waiting");
      if (cache != null && Json.str(cache, "error") != null) problems.put(name, "server: " + Json.str(cache, "error"));
    }
    int count = 0;
    for (Object o : waiting) {
      final Entry e = Entry.fromMap(o);
      if (e != null && count++ < MAX_ENTRIES) out.add(new Item(name, label, e));
    }
    for (Object o : Json.list(m, "watch")) if (o instanceof Map) scan(name, label, (Map<?, ?>) o, out);
  }

  /** A recent game: what the menu says and the file that opens it. */
  public static final class Recent {
    public final String title;
    public final String open;
    public final long when;
    Recent(String title, String open, long when) {
      this.title = title;
      this.open = open;
      this.when = when;
    }
    @Override public String toString() { return title; }
  }

  /** The recent games every source reported, newest first, only files that still exist, at most {@code max}. */
  public List<Recent> recent(int max) {
    final List<Recent> out = new ArrayList<>();
    final Path dir = folder.resolve("sources");
    if (!Files.isDirectory(dir)) return out;
    final java.util.Set<String> paths = new java.util.HashSet<>();
    try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) {
      for (Path f : ds) {
        try {
          if (Files.size(f) > MAX_FILE) continue;
          final Object o = Json.parse(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
          if (!(o instanceof Map)) continue;
          for (Object r : Json.list((Map<?, ?>) o, "recent")) {
            if (!(r instanceof Map)) continue;
            final String p = Json.str((Map<?, ?>) r, "open"), t = Json.str((Map<?, ?>) r, "title");
            if (!Helper.safeToOpen(p) || !paths.add(p)) continue;   // also never probes a network share
            out.add(new Recent(t != null ? t : Path.of(p).getFileName().toString(), p, Json.num((Map<?, ?>) r, "when", 0)));
          }
        } catch (IOException | RuntimeException x) {
          // skip that source
        }
      }
    } catch (IOException x) {
      return out;
    }
    out.sort((a, b) -> Long.compare(b.when, a.when));
    return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
  }

  /** New move files in one watched folder. */
  void scan(String source, String label, Map<?, ?> w, List<Item> out) {
    final String d = Json.str(w, "folder");
    final String pattern = Json.str(w, "pattern");
    if (d == null || pattern == null) return;
    if (Helper.networkPath(d)) {
      problems.put(source, "watched folder on a network share: not read");
      return;
    }
    final Path dir = Path.of(d);
    if (!Files.isDirectory(dir)) {
      problems.put(source, "watched folder not found: " + d);
      return;
    }
    final long seen = Json.num(w, "seen", 0);
    final String game = Json.str(w, "game") != null ? Json.str(w, "game") : label;
    final PathMatcher pm = FileSystems.getDefault().getPathMatcher("glob:" + pattern);
    try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
      for (Path p : ds) {
        if (!Files.isRegularFile(p, java.nio.file.LinkOption.NOFOLLOW_LINKS) || !pm.matches(p.getFileName())) continue;
        final long t = Files.getLastModifiedTime(p).toMillis();
        if (t <= seen) continue;
        final String fn = p.getFileName().toString();
        out.add(new Item(source, label, new Entry(fn, game, fn.replaceFirst("\\.[^.]+$", ""), null, t, p.toString())));
      }
    } catch (IOException x) {
      problems.put(source, "cannot read " + d + ": " + x.getMessage());
    }
  }

  private Path cacheFile(String source) { return folder.resolve("cache").resolve(source + ".json"); }

  private Map<?, ?> readCache(String source) {
    try {
      final Path c = cacheFile(source);
      if (!Files.isRegularFile(c)) return null;
      final Object o = Json.parse(new String(Files.readAllBytes(c), StandardCharsets.UTF_8));
      return o instanceof Map ? (Map<?, ?>) o : null;
    } catch (IOException | RuntimeException x) {
      return null;
    }
  }

  /**
   * Asks the server when it is due; keeps the answer (or the error) in the cache. Due: on {@link #askAll} (the helper
   * starting, its Refresh); else, when the last answer said the player has no unfinished games there ({@code active}
   * 0), only once the module has written its source file again (it started), at most once a minute; else when its
   * interval has passed (Mark, 13 Dec 2026: "it still needs to refresh every so often - 5 minutes seems ok").
   *
   * @param written when the module last wrote this source's file (epoch ms; 0 unknown)
   */
  private Map<?, ?> askIfDue(String source, Map<?, ?> s, long now, long written) {
    final Map<?, ?> old = readCache(source);
    final long every = Math.max(60, Json.num(s, "every", 300)) * 1000L;
    final long tried = old == null ? 0 : Json.num(old, "tried", 0);
    final boolean clockBack = tried > now;
    final boolean asked = Json.num(s, "refresh", 0) > tried;   // a module asked for it (Pending.refresh): it started, a move
    if (old != null && !askAll && !clockBack && !asked) {
      if (Boolean.TRUE.equals(old.get("idle"))) {
        if (written <= tried || now - tried < 60_000L) return old;
      } else if (now - tried < every) {
        return old;
      }
    }
    final String url = Json.str(s, "url");
    if (url == null) return old;
    final Map<String, String> headers = new LinkedHashMap<>();
    final Object h = s.get("headers");
    if (h instanceof Map) for (Map.Entry<?, ?> e : ((Map<?, ?>) h).entrySet()) headers.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
    final Map<String, Object> c = new LinkedHashMap<>();
    c.put("tried", now);
    try {
      final Object o = Json.parse(withDeadline(url, headers));
      if (!(o instanceof Map)) throw new IOException("the answer is not an object");
      final List<Object> l = new ArrayList<>();
      for (Object e : Json.list((Map<?, ?>) o, "waiting")) {
        final Entry en = Entry.fromMap(e);
        if (en != null) l.add(en.toMap());
      }
      c.put("checked", now);
      c.put("waiting", l);
      // no unfinished games there: no timed checks until the module starts again or Refresh
      if (Json.num((Map<?, ?>) o, "active", -1) == 0 && l.isEmpty()) c.put("idle", true);
    } catch (IOException | RuntimeException x) {
      final String why = String.valueOf(x.getMessage());
      if (why.startsWith("HTTP 401") || why.startsWith("HTTP 403")) {
        // the key no longer reads (signed out, or replaced): nothing waits from it, and no timed checks until the
        // module gives a new key (Pending.serverWorks says so) or the player presses Refresh
        c.put("checked", now);
        c.put("waiting", new ArrayList<>());
        c.put("idle", true);
        c.put("refused", true);
      } else if (old != null) {
        // keep the last good answer, say why this one failed
        c.put("checked", Json.num(old, "checked", 0));
        c.put("waiting", Json.list(old, "waiting"));
      }
      c.put("error", x.getMessage() == null ? x.getClass().getSimpleName() : x.getMessage());
    }
    try {
      Pending.writeAtomically(cacheFile(source), Json.write(c));
    } catch (IOException x) {
      problems.put(source, "cannot write the cache: " + x.getMessage());
    }
    return c;
  }

  /** Fetches on its own thread with a total deadline, so a server that drips bytes cannot hold the helper. */
  private String withDeadline(String url, Map<String, String> headers) throws IOException {
    final java.util.concurrent.ExecutorService ex = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
      final Thread t = new Thread(r, "pending-fetch");
      t.setDaemon(true);
      return t;
    });
    try {
      return ex.submit(() -> fetch.get(url, headers)).get(DEADLINE_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
    } catch (java.util.concurrent.TimeoutException x) {
      throw new IOException("no answer within " + DEADLINE_MS / 1000 + " s");
    } catch (java.util.concurrent.ExecutionException x) {
      final Throwable c = x.getCause();
      throw c instanceof IOException ? (IOException) c : new IOException(String.valueOf(c));
    } catch (InterruptedException x) {
      Thread.currentThread().interrupt();
      throw new IOException("interrupted");
    } finally {
      ex.shutdownNow();
    }
  }

  /**
   * Whether the helper may ask this address: https to any host, or plain http only to this computer itself (exact
   * host, no user part). Checked on the parsed address, never its spelling (Fable review: "http://localhost.evil.com"
   * passed a prefix test).
   */
  static boolean askable(String url) {
    try {
      final java.net.URI u = new java.net.URI(url);
      if (u.getHost() == null || u.getRawUserInfo() != null) return false;
      if ("https".equalsIgnoreCase(u.getScheme())) return true;
      final String h = u.getHost().toLowerCase();
      return "http".equalsIgnoreCase(u.getScheme()) && (h.equals("localhost") || h.equals("127.0.0.1") || h.equals("[::1]"));
    } catch (Exception x) {
      return false;
    }
  }

  static String httpGet(String url, Map<String, String> headers) throws IOException {
    if (!askable(url)) throw new IOException("only https servers are asked");
    final HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    c.setInstanceFollowRedirects(false);   // never carry a token to another address
    final long end = System.nanoTime() + DEADLINE_MS * 1_000_000L;
    c.setConnectTimeout(10000);
    c.setReadTimeout(5000);
    c.setRequestProperty("Accept", "application/json");
    c.setRequestProperty("User-Agent", "vbase-pending-helper/" + Helper.VERSION);
    for (Map.Entry<String, String> e : headers.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
    final int code = c.getResponseCode();
    if (code != 200) throw new IOException("HTTP " + code);
    try (InputStream in = c.getInputStream()) {
      final ByteArrayOutputStream b = new ByteArrayOutputStream();
      final byte[] buf = new byte[8192];
      int n;
      while ((n = in.read(buf)) > 0) {
        if (System.nanoTime() > end) throw new IOException("no full answer within " + DEADLINE_MS / 1000 + " s");
        b.write(buf, 0, n);
        if (b.size() > 1 << 20) throw new IOException("answer too long");
      }
      return new String(b.toByteArray(), StandardCharsets.UTF_8);
    } finally {
      c.disconnect();
    }
  }
}
