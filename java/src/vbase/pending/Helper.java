// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.pending;

import java.awt.AWTException;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.EventQueue;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.Taskbar;
import java.awt.TrayIcon;
import java.awt.image.BaseMultiResolutionImage;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.io.StringWriter;
import java.net.URI;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * The pending-moves helper: a small program of its own, outside Vassal, that shows in the Mac menu bar (the system
 * tray on Windows and Linux) how many games wait on the player, lists them, opens one when clicked, and says when a
 * new one arrives. It runs from its own jar, made and installed by a module ({@link Install}), and starts at login.
 * Every {@value #TICK_SECONDS} seconds it reads the pending folder ({@link Collector}); the game servers are asked
 * only as often as each source says.
 * <p>
 * One helper per user (a lock on {@code helper.lock}). It restarts itself when a module installs a newer jar, and
 * quits when the {@code quit} file appears (written by {@link Install#uninstall}). It writes {@code helper.log} in the
 * pending folder.
 */
public final class Helper {
  private Helper() { }

  /** This helper's version: vassal-base's, raised with each release that changes the helper. */
  public static final String VERSION = "0.16.0";
  static final int TICK_SECONDS = 20;

  private static Path folder;
  private static TrayIcon tray;
  private static Collector collector;
  private static Updates updates;
  private static Settings settings;
  private static final Set<String> known = new HashSet<>();
  private static boolean first = true;
  private static Path jar;

  public static void main(String[] args) throws Exception {
    folder = Pending.folder();
    Files.createDirectories(folder);
    final RandomAccessFile lockFile = new RandomAccessFile(folder.resolve("helper.lock").toFile(), "rw");
    FileLock lock = null;
    for (int k = 0; k < 20 && lock == null; k++) {   // a helper being replaced may still hold it for a moment
      lock = lockFile.getChannel().tryLock();
      if (lock == null) Thread.sleep(500);
    }
    if (lock == null) {
      log("another helper is running; leaving");
      return;
    }
    Files.deleteIfExists(folder.resolve("quit"));
    jar = ownJar();
    log("helper " + VERSION + " starting, folder " + folder + ", java " + System.getProperty("java.version"));
    if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) {
      log("no menu bar or tray on this system; leaving");
      return;
    }
    collector = new Collector(folder);
    collector.askAll = true;   // every server at once as the helper starts (Mark, 13 Dec 2026)
    updates = new Updates(folder, Collector::httpGet);
    settings = new Settings(folder).load();
    EventQueue.invokeAndWait(() -> {
      if (!Install.os().equals("mac")) {
        // Windows and Linux trays are square, 16 to 24 points: a wider or bigger picture is cut off or squeezed
        try { traySize = SystemTray.getSystemTray().getTrayIconSize().height; } catch (RuntimeException x) { traySize = 16; }
        if (traySize <= 0) traySize = 16;
      }
      tray = new TrayIcon(trayImage(0, false), tooltip(0, 0));
      tray.setImageAutoSize(false);
      try {
        SystemTray.getSystemTray().add(tray);
      } catch (AWTException x) {
        log("cannot add the tray icon: " + x);
        System.exit(1);
      }
    });
    final FileLock held = lock;
    final ScheduledExecutorService ex = Executors.newSingleThreadScheduledExecutor();
    ticker = ex;
    heldLock = held;
    ex.scheduleWithFixedDelay(() -> tick(held), 0, TICK_SECONDS, TimeUnit.SECONDS);
  }

  /** The timer that runs the ticks, and the lock they hold: a settings change asks for a tick at once. */
  private static ScheduledExecutorService ticker;
  private static FileLock heldLock;
  /** The last view shown, redrawn at once when a setting changes. */
  private static View last;

  /** Reads the folder and shows the result; restarts or quits when asked. Never throws (it would stop the timer). */
  private static void tick(FileLock lock) {
    try {
      if (Files.exists(folder.resolve("quit"))) {
        log("quit file found; leaving");
        Files.deleteIfExists(folder.resolve("quit"));
        System.exit(0);
      }
      // a module installed a newer helper: current.txt names another jar (on a Mac, Install restarts it through
      // launchd itself; elsewhere this helper starts the new one and leaves)
      final Path cur = Install.currentJar();
      if (jar != null && cur != null && !Install.os().equals("mac") && !sameFile(cur, jar)
        && Install.compare(String.valueOf(Install.installedVersion(cur)), VERSION) >= 0) {
        restart(lock, cur);
        return;
      }
      final int changesBefore = changes;
      final Settings snap = new Settings(folder).load();   // the tick's own copy: the menu's changes happen on the EDT
      final long now = System.currentTimeMillis();
      final List<Collector.Item> items = collector.collect(now, true, snap);
      final List<String> problems = new ArrayList<>();
      collector.problems.forEach((k, v) -> problems.add((k.isEmpty() ? "" : k + ": ") + v));
      final List<Installs.Copy> copies = Installs.find();
      closeStranded(copies, now);
      final List<Updates.Update> ups = updates.find(now, snap.checkUpdates,
        installedRelease(copies), snap);
      final List<Collector.Recent> recent = collector.recent(8);
      final List<Collector.Item> fresh = new ArrayList<>();
      final Set<String> seenNow = new HashSet<>();
      for (Collector.Item i : items) {
        seenNow.add(i.toString());
        if (!first && !known.contains(i.toString())) fresh.add(i);
      }
      known.clear();
      known.addAll(seenNow);
      first = false;
      EventQueue.invokeLater(() -> {
        if (changes == changesBefore) show(new View(items, problems, fresh, ups, recent, copies, snap));
        // else the player changed a setting meanwhile: this tick read the file before that; the next tick shows it
      });
    } catch (Throwable t) {
      log("tick failed: " + trace(t));
    }
  }

  /** What one tick found, for the menu. */
  static final class View {
    final List<Collector.Item> items;
    final List<String> problems;
    final List<Collector.Item> fresh;
    final List<Updates.Update> updates;
    final List<Collector.Recent> recent;
    final List<Installs.Copy> copies;
    final Settings settings;
    View(List<Collector.Item> items, List<String> problems, List<Collector.Item> fresh, List<Updates.Update> updates,
      List<Collector.Recent> recent, List<Installs.Copy> copies, Settings settings) {
      this.items = items;
      this.problems = problems;
      this.fresh = fresh;
      this.updates = updates;
      this.recent = recent;
      this.copies = copies;
      this.settings = settings;
    }

    /** What the menu shows, ages rounded to the hour: the menu is rebuilt only when this changes (rebuilding closes
     * an open menu). */
    String signature(long now) {
      final StringBuilder b = new StringBuilder();
      for (Collector.Item i : items) b.append(i).append('|').append(i.entry.label()).append('|').append(age(now - i.entry.since)).append(';');
      b.append(problems).append(updates).append(recent).append(copies).append(settings.folders.keySet())
        .append(settings.notify).append(settings.checkUpdates).append(closedNote);
      return b.toString();
    }
  }

  /** The mouseover: the helper and its version, then how things stand (Mark, 10 Dec 2026: as Dropbox shows it). */
  static String tooltip(int games, int ups) {
    return "Vassal Helper " + VERSION + "\n" + summary(games, ups);
  }

  /** The menu's first line and the tooltip: "3 games wait on you · 1 update". */
  static String summary(int games, int ups) {
    final String g = games == 0 ? "No games wait on you" : games + (games == 1 ? " game waits" : " games wait") + " on you";
    return ups == 0 ? g : g + "  \u00b7  " + ups + (ups == 1 ? " update" : " updates");
  }

  private static String shown = "";
  /** Settings changes made from the menu (EDT); a tick that read the settings before one is not shown. */
  private static volatile int changes;

  private static void show(View v) {
    last = v;
    settings = v.settings;
    final int n = v.items.size();
    final String sig = v.signature(System.currentTimeMillis());
    tray.setImage(trayImage(n, !v.updates.isEmpty()));
    tray.setToolTip(tooltip(n, v.updates.size()));
    notifyFresh(v);
    if (sig.equals(shown)) return;
    shown = sig;
    final PopupMenu menu = new PopupMenu();
    final MenuItem head = new MenuItem(summary(n, v.updates.size()));
    head.setEnabled(false);
    menu.add(head);
    if (closedNote != null) {
      final MenuItem note = new MenuItem(closedNote);
      note.setEnabled(false);
      menu.add(note);
    }
    // the waiting games
    if (n > 0) menu.addSeparator();
    final long t = System.currentTimeMillis();
    for (Collector.Item i : v.items) {
      final String age = i.entry.since > 0 ? "   " + age(t - i.entry.since) : "";
      final MenuItem mi = new MenuItem(i.entry.label() + age);
      if (i.entry.open == null) mi.setEnabled(false);
      else mi.addActionListener(e -> openGame(i.entry.open, i.entry.since));
      menu.add(mi);
    }
    if (!v.problems.isEmpty()) {
      menu.addSeparator();
      for (String p : v.problems) {
        final MenuItem mi = new MenuItem("Problem: " + p);
        mi.setEnabled(false);
        menu.add(mi);
      }
    }
    // updates: each opens its release page; "Don't remind me" forgets that version
    if (!v.updates.isEmpty()) {
      menu.addSeparator();
      for (Updates.Update u : v.updates) {
        final java.awt.Menu um = new java.awt.Menu("! " + u.text());
        final MenuItem page = new MenuItem("Open the release page");
        page.addActionListener(e -> open(u.page));
        um.add(page);
        final MenuItem skip = new MenuItem("Don't remind me about " + u.label + " " + u.version);
        skip.addActionListener(e -> change(() -> settings.skipped.add(u.key())));
        um.add(skip);
        menu.add(um);
      }
    }
    menu.addSeparator();
    // recent games
    if (!v.recent.isEmpty()) {
      final java.awt.Menu rm = new java.awt.Menu("Recent games");
      for (Collector.Recent r : v.recent) {
        final MenuItem mi = new MenuItem(r.title);
        mi.addActionListener(e -> open(r.open));
        rm.add(mi);
      }
      menu.add(rm);
    }
    // start Vassal's Module Manager: the newest release, other releases, and development builds apart (Mark, 10 Dec
    // 2026: "distinguish dev and prod builds")
    final Installs.Copy main = Installs.newestRelease(v.copies);
    if (main != null) menu.add(openItem("Open ", main));
    final java.awt.Menu other = new java.awt.Menu("Open another Vassal");
    final java.awt.Menu devs = new java.awt.Menu("Open a Vassal dev build");
    for (Installs.Copy c : v.copies) {
      if (c == main) continue;
      (c.dev ? devs : other).add(openItem("", c));
    }
    if (other.getItemCount() > 0) menu.add(other);
    if (devs.getItemCount() > 0) menu.add(devs);
    menu.add(settingsMenu(v));
    final MenuItem refresh = new MenuItem("Refresh");
    refresh.addActionListener(e -> refreshNow());
    menu.add(refresh);
    menu.addSeparator();
    final MenuItem quit = new MenuItem("Quit");
    quit.addActionListener(e -> {
      log("quit from the menu");
      System.exit(0);
    });
    menu.add(quit);
    tray.setPopupMenu(menu);
    badge(n);
  }

  /** "Your move", once per game that newly waits, when notices are on. */
  private static void notifyFresh(View v) {
    if (!v.fresh.isEmpty() && settings.notify) {
      final String what = v.fresh.size() == 1 ? v.fresh.get(0).entry.label() : v.fresh.size() + " games";
      tray.displayMessage("Your move", what + (v.fresh.size() == 1 ? " waits on you." : " wait on you."), TrayIcon.MessageType.INFO);
    }
  }

  /** Settings: notices, watched folders, online update checks, start at login. */
  private static java.awt.Menu settingsMenu(View v) {
    final java.awt.Menu sm = new java.awt.Menu("Settings");
    final java.awt.CheckboxMenuItem notify = new java.awt.CheckboxMenuItem("Notify me when a game waits", settings.notify);
    notify.addItemListener(e -> change(() -> settings.notify = notify.getState()));
    sm.add(notify);
    final java.awt.Menu wf = new java.awt.Menu("Watched folders");
    for (String f : new ArrayList<>(settings.folders.keySet())) {
      final java.awt.Menu one = new java.awt.Menu(f);
      final MenuItem stop = new MenuItem("Stop watching");
      stop.addActionListener(e -> change(() -> settings.folders.remove(f)));
      one.add(stop);
      wf.add(one);
    }
    if (!settings.folders.isEmpty()) wf.addSeparator();
    final MenuItem add = new MenuItem("Add a folder\u2026");
    add.addActionListener(e -> addFolder());
    wf.add(add);
    sm.add(wf);
    final java.awt.CheckboxMenuItem online = new java.awt.CheckboxMenuItem("Check online for updates", settings.checkUpdates);
    online.addItemListener(e -> change(() -> settings.checkUpdates = online.getState()));
    sm.add(online);
    final Path cur = Install.currentJar() != null ? Install.currentJar() : jar;
    final java.awt.CheckboxMenuItem login = new java.awt.CheckboxMenuItem("Start at login", Install.startsAtLogin());
    login.setEnabled(cur != null);
    login.addItemListener(e -> {
      final boolean on = login.getState();
      change(() -> settings.startAtLogin = on);
      log(Install.setStartAtLogin(on, cur));
    });
    sm.add(login);
    return sm;
  }

  /** Changes a setting, saves, and redraws at the next tick. */
  private static void change(Runnable r) {
    try {
      r.run();
      settings.save();
      changes++;
      shown = "";
      // redraw the menu now with the new settings (a folder added or dropped shows at once), then look again at
      // once rather than at the next tick, so the count follows too (Mark, 9 Dec 2026)
      if (last != null) show(new View(last.items, last.problems, java.util.Collections.emptyList(), last.updates,
        last.recent, last.copies, settings));
      if (ticker != null) ticker.execute(() -> tick(heldLock));
    } catch (IOException | RuntimeException x) {
      log("cannot save the settings: " + x);
    }
  }

  /** Asks for a folder where move files arrive (e.g. a shared iCloud, Dropbox or email-attachments folder). */
  private static void addFolder() {
    String chosen = null;
    if (Install.os().equals("mac")) {
      System.setProperty("apple.awt.fileDialogForDirectories", "true");
      final java.awt.FileDialog fd = new java.awt.FileDialog((java.awt.Frame) null, "Watch a folder for move files");
      fd.setVisible(true);
      System.setProperty("apple.awt.fileDialogForDirectories", "false");
      if (fd.getFile() != null) chosen = new File(fd.getDirectory(), fd.getFile()).getAbsolutePath();
    } else {
      final javax.swing.JFileChooser fc = new javax.swing.JFileChooser();
      fc.setDialogTitle("Watch a folder for move files");
      fc.setFileSelectionMode(javax.swing.JFileChooser.DIRECTORIES_ONLY);
      if (fc.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) chosen = fc.getSelectedFile().getAbsolutePath();
    }
    if (chosen != null) {
      final String c = chosen;
      change(() -> {
        try {
          settings.addFolder(c, System.currentTimeMillis());
        } catch (IOException x) {
          log("cannot list " + c + ": " + x);
        }
      });
      log("watching " + c);
    }
  }

  /** Opens a waiting game's file; a move file counts as dealt with until it changes again. */
  private static void openGame(String what, long modified) {
    open(what);
    if (modified > 0 && safeToOpen(what) && !what.regionMatches(true, 0, "https://", 0, 8)) {
      change(() -> settings.opened.put(what, modified));
    }
  }

  private static void startVassal(Installs.Copy c) {
    try {
      Installs.start(c);
      log("started " + c.label() + " from " + c.start);
      if (ticker != null) ticker.schedule(() -> tick(heldLock), 5, TimeUnit.SECONDS);   // grey it out soon
    } catch (IOException | RuntimeException x) {
      log("cannot start " + c.start + ": " + x);
    }
  }

  /**
   * The version a Vassal update is measured against: the newest published release installed, so a development build
   * never hides an update (Mark, 10 Dec 2026: 3.8.2 installed beside a dev build should still be told of 3.8.4). With
   * only development builds, the version they are built on.
   */
  static String installedRelease(List<Installs.Copy> copies) {
    final Installs.Copy r = Installs.newestRelease(copies);
    if (r != null) return r.version;
    for (Installs.Copy c : copies) {
      final java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+(?:\\.\\d+)*)").matcher(c.version);
      if (m.find()) return m.group(1);
    }
    return "";
  }

  /** When each stranded Module Manager (by process id) was first seen stranded, and on how many looks since. */
  private static final java.util.Map<Long, long[]> stranded = new java.util.HashMap<>();
  /** The menu's note after the helper closed one, e.g. "Closed a hidden Vassal 3.8.4 (Vassal 2) at 13:10". */
  private static volatile String closedNote;
  /** How long a Module Manager must stay stranded, on at least three looks, before the helper closes it. */
  static final long STRANDED_MS = 60_000L;
  /** What closes one (tests put a stand-in here). */
  static java.util.function.ToIntFunction<Installs.Copy> quitter = Installs::quit;

  /**
   * Closes a Vassal left running with nothing to show for it (Mark, 11 Dec 2026: "can't you just remove the process in
   * this situation?"): on a Mac, a Module Manager that is not a Dock app at all, and whose games (if any) are not Dock
   * apps either, seen so for a minute and on three looks or more; its unseen games are closed with it. Never one in the
   * Dock (even hidden with Command-H) or with a game the player can see; those keep the menu's "Quit this Vassal".
   */
  static List<Long> closeStranded(List<Installs.Copy> copies, long now) {
    final List<Long> closed = new ArrayList<>();
    final Set<Long> still = new HashSet<>();
    for (Installs.Copy c : copies) {
      // its games count only if the player can see one: macOS can restore a crashed Vassal's game with nothing shown
      // (Mark, 11 Dec 2026), and such a game is closed with it
      if (!c.running || !c.noDock || c.playing && !c.gamesNoDock || c.managers.isEmpty()) continue;
      for (Long pid : c.managers) {
        still.add(pid);
        final long[] seen = stranded.computeIfAbsent(pid, k -> new long[] {now, 0});
        seen[1]++;
        if (now - seen[0] >= STRANDED_MS && seen[1] >= 3) {
          final Installs.Copy one = new Installs.Copy(c.start, c.version, c.name);
          one.managers.add(pid);
          one.managers.addAll(c.games);   // only games no one can see reach here
          if (quitter.applyAsInt(one) > 0) {
            closed.add(pid);
            closedNote = "Closed a hidden " + c.label() + " at "
              + java.time.LocalTime.now().withSecond(0).withNano(0);
            log("closed a hidden " + c.label() + " (process " + pid + "): no Dock app, no game open, for "
              + (now - seen[0]) / 1000 + " s");
          }
          still.remove(pid);
        }
      }
    }
    stranded.keySet().retainAll(still);
    return closed;
  }

  /** The menu's Refresh: every game server, the folders and the running Vassals looked at now (Mark, 13 Dec 2026). */
  static void refreshNow() {
    log("refresh from the menu");
    if (collector != null) collector.askAll = true;
    if (ticker != null) ticker.execute(() -> tick(heldLock));
  }

  /** An item that starts a copy's Module Manager; greyed out while that copy runs (Mark, 9 Dec 2026). */
  private static MenuItem openItem(String prefix, Installs.Copy c) {
    if (c.running && !c.managers.isEmpty()) {
      // running: a submenu that can quit it, since one left after a crash may have no window (Mark, 11 Dec 2026)
      final java.awt.Menu m = new java.awt.Menu(prefix + c.label()
        + (c.hidden ? "  (running in the background, no window)" : "  (running)"));
      if (c.frontPid > 0) {
        final MenuItem f = new MenuItem("Bring to front");
        f.addActionListener(e -> {
          if (!Installs.front(c)) log("could not bring " + c.label() + " to the front");
        });
        m.add(f);
        m.addSeparator();
      }
      final MenuItem q = new MenuItem(c.frontPid > 0 ? "Quit this Vassal (if it is stuck)" : "Quit this Vassal");
      q.addActionListener(e -> {
        log("quit " + c.label() + " from the menu: " + Installs.quit(c) + " process(es)");
        if (ticker != null) ticker.schedule(() -> tick(heldLock), 3, TimeUnit.SECONDS);
      });
      m.add(q);
      return m;
    }
    final MenuItem mi = new MenuItem(prefix + c.label() + (c.running ? "  (running)" : ""));
    mi.setEnabled(!c.running);
    mi.addActionListener(e -> startVassal(c));
    return mi;
  }

  /** The Dock's badge too, where the helper has a Dock icon (started without apple.awt.UIElement). */
  private static void badge(int n) {
    try {
      if (Taskbar.isTaskbarSupported() && Taskbar.getTaskbar().isSupported(Taskbar.Feature.ICON_BADGE_NUMBER)
        && !Boolean.getBoolean("apple.awt.UIElement")) {
        Taskbar.getTaskbar().setIconBadge(n == 0 ? null : String.valueOf(n));
      }
    } catch (RuntimeException x) {
      // no Dock badge here
    }
  }

  /** "5 min", "3 h", "2 days". */
  static String age(long ms) {
    final Duration d = Duration.ofMillis(Math.max(0, ms));
    if (d.toMinutes() < 1) return "now";
    if (d.toHours() < 1) return d.toMinutes() + " min";
    if (d.toDays() < 1) return d.toHours() + " h";
    return d.toDays() + (d.toDays() == 1 ? " day" : " days");
  }

  /** The game files a click may open: Vassal saves and logs only (a module or any other file is never opened). */
  static final java.util.regex.Pattern GAME_FILE = java.util.regex.Pattern.compile("(?i).+\\.(vsav|vlog)$");

  /**
   * Whether a click may open this (Fable review, 9 Dec 2026: a source file or game server names what opens, so it
   * must never be a program, a network share or an odd link): an https address, or a Vassal save or log that is a
   * regular local file (not a link, not on a network share).
   */
  static boolean safeToOpen(String what) {
    if (what == null || what.isEmpty() || what.length() > 2048) return false;
    if (what.regionMatches(true, 0, "https://", 0, 8)) {
      try {
        final URI u = new URI(what);
        return "https".equalsIgnoreCase(u.getScheme()) && u.getHost() != null && u.getRawUserInfo() == null;
      } catch (Exception x) {
        return false;
      }
    }
    if (networkPath(what) || what.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:(?![\\\\/]).*")
      || what.matches("^[a-zA-Z][a-zA-Z0-9+.-]+://.*")) return false;   // UNC shares and any other scheme
    try {
      final Path p = Path.of(what);
      return p.isAbsolute() && GAME_FILE.matcher(p.getFileName().toString()).matches()
        && Files.isRegularFile(p, java.nio.file.LinkOption.NOFOLLOW_LINKS);
    } catch (RuntimeException x) {
      return false;
    }
  }

  /** A network path: any two slashes of either kind at the start (Windows reads "/\\host" as a share too), or a root
   * that is one. */
  static boolean networkPath(String p) {
    if (p.length() >= 2 && "/\\".indexOf(p.charAt(0)) >= 0 && "/\\".indexOf(p.charAt(1)) >= 0) return true;
    try {
      final Path root = Path.of(p).getRoot();
      return root != null && root.toString().length() > 3 && (root.toString().startsWith("\\\\") || root.toString().startsWith("//"));
    } catch (RuntimeException x) {
      return true;
    }
  }

  /** Opens a Vassal save or log with its program (Vassal) or an https page in the browser; nothing else. */
  static void open(String what) {
    if (!safeToOpen(what)) {
      log("refused to open " + what);
      return;
    }
    try {
      if (what.regionMatches(true, 0, "https://", 0, 8)) Desktop.getDesktop().browse(new URI(what));
      else Desktop.getDesktop().open(new File(what));
      log("opened " + what);
    } catch (Exception x) {
      log("cannot open " + what + ": " + x);
    }
  }

  /**
   * The menu bar picture: the Vassal Plus icon, so the mark reads as Vassal's (Mark, 9 Dec 2026: the plain red count
   * was "not obvious that it is a Vassal badge"); in full colour always (it also starts and finds Vassal), with the
   * count in white on a red pill on its right side when games wait, at the smallest size where the number still reads (Mark: "white on red,
   * imposed on the right hand side at the minimum size where the number is still readable"): 9 point bold in an
   * 11 point pill. Two digits and "99+" widen the picture rather than squeeze the number. Drawn at 1x and 2x for
   * Retina; the Mac menu bar is 22 points high.
   */
  static Image icon(int n) { return icon(n, false); }

  /** With updates waiting and no games, the pill shows "!" (Mark, 9 Dec 2026); games waiting always show the count. */
  static Image icon(int n, boolean updates) {
    return new BaseMultiResolutionImage(draw(n, updates, 1), draw(n, updates, 2));
  }

  /** The tray's icon size in points on Windows and Linux (square); 0 on a Mac, whose menu bar takes a wide picture. */
  static int traySize;

  /** The mark for this system: the Mac menu bar's ({@link #icon}), or a square one at the tray's size elsewhere. */
  static Image trayImage(int n, boolean updates) {
    if (traySize <= 0) return icon(n, updates);
    final int s = traySize;
    return new BaseMultiResolutionImage(drawSquare(n, updates, s), drawSquare(n, updates, (int) Math.round(s * 1.25)),
      drawSquare(n, updates, (int) Math.round(s * 1.5)), drawSquare(n, updates, s * 2));
  }

  /** What the pill says in a square tray icon: one digit, or "9+", as wider text would hide the whole mark. */
  static String squarePillText(int n, boolean updates) { return n > 9 ? "9+" : pillText(n, updates); }

  /**
   * The Windows and Linux tray mark, px square: the Vassal Plus icon filling it, the count in white on a red pill over
   * its top right (the tray has no room beside it, as the Mac menu bar has). The tooltip and menu give the exact count.
   */
  static BufferedImage drawSquare(int n, boolean updates, int px) {
    final String t = squarePillText(n, updates);
    final BufferedImage im = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    final BufferedImage logo = Icon.vassalPlus(px > 22 ? 2 : 1);
    if (logo != null) g.drawImage(logo, 0, 0, px, px, null);
    if (t != null) {
      final int ph = Math.max(9, (int) Math.round(px * 0.6));
      g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(8, (int) Math.round(ph * 0.85))));
      final FontMetrics fm = g.getFontMetrics();
      final int pw = Math.min(px, Math.max(ph, fm.stringWidth(t) + Math.max(2, ph / 4)));
      final int px0 = px - pw;
      g.setColor(Color.WHITE);
      g.fillRoundRect(px0, 0, pw, ph, ph, ph);
      g.setColor(new Color(214, 40, 40));
      g.fillRoundRect(px0 + 1, 1, pw - 2, ph - 2, ph - 2, ph - 2);
      g.setColor(Color.WHITE);
      g.drawString(t, px0 + (pw - fm.stringWidth(t)) / 2f, (ph - fm.getHeight()) / 2f + fm.getAscent());
    }
    g.dispose();
    return im;
  }

  /** The count as the badge shows it. */
  static String countText(int n) { return n > 99 ? "99+" : String.valueOf(n); }

  /** What the pill says: the count when games wait, "!" when only updates do, nothing otherwise. */
  static String pillText(int n, boolean updates) { return n > 0 ? countText(n) : updates ? "!" : null; }

  /** The picture's width in points: 22, more for a wide count. */
  static int width(int n) {
    final int len = n <= 0 ? 0 : countText(n).length();
    return widthFor(len);
  }

  private static int widthFor(int len) {
    return len <= 1 ? 22 : len == 2 ? 25 : 29;
  }

  static BufferedImage draw(int n, int scale) { return draw(n, false, scale); }

  static BufferedImage draw(int n, boolean updates, int scale) {
    final String t = pillText(n, updates);
    final int h = 22 * scale, w = widthFor(t == null ? 0 : t.length()) * scale;
    final BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    final BufferedImage logo = Icon.vassalPlus(scale);
    final int ls = 22 * scale, off = 0;   // the menu bar's full height (Mark, 9 Dec 2026: "slightly larger")
    if (logo != null) {
      g.drawImage(logo, off, off, ls, ls, null);   // always in full colour (Mark, 11 Dec 2026: no need to fade it now)
    } else {
      g.setColor(new Color(128, 128, 128));
      g.setStroke(new java.awt.BasicStroke(2f * scale));
      g.drawOval(off + scale, off + scale, ls - 2 * scale, ls - 2 * scale);
    }
    if (t != null) {
      g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 9 * scale));
      final FontMetrics fm = g.getFontMetrics();
      final int ph = 11 * scale;
      final int pw = Math.max(ph, fm.stringWidth(t) + 4 * scale);
      final int px = w - pw, py = 0;
      g.setColor(Color.WHITE);                                   // a thin ring, so the pill stands out on the logo
      g.fillRoundRect(px - scale, py, pw + scale, ph + scale, ph + scale, ph + scale);
      g.setColor(new Color(214, 40, 40));
      g.fillRoundRect(px, py + scale / 2, pw - scale / 2, ph, ph, ph);
      g.setColor(Color.WHITE);
      g.drawString(t, px + (pw - scale / 2 - fm.stringWidth(t)) / 2f, py + scale / 2 + (ph - fm.getHeight()) / 2f + fm.getAscent());
    }
    g.dispose();
    return im;
  }

  /** Starts the newer jar a module installed, with the same Java, then leaves; the new one waits for the lock. */
  private static void restart(FileLock lock, Path newJar) throws IOException {
    log("a newer helper was installed (" + newJar.getFileName() + "); restarting");
    new ProcessBuilder(Install.command(Install.javaCommand(), newJar)).redirectErrorStream(true)
      .redirectOutput(ProcessBuilder.Redirect.appendTo(folder.resolve("helper-console.log").toFile())).start();
    lock.release();   // only once the new one is on its way (it waits up to 10 s for the lock)
    System.exit(0);
  }

  private static boolean sameFile(Path a, Path b) {
    try {
      return Files.isSameFile(a, b);
    } catch (IOException x) {
      return true;   // unsure: never restart on a guess (a loop would be worse than a late update)
    }
  }

  private static Path ownJar() {
    try {
      final Path p = Path.of(Helper.class.getProtectionDomain().getCodeSource().getLocation().toURI());
      return Files.isRegularFile(p) ? p : null;
    } catch (Exception x) {
      return null;
    }
  }

  static synchronized void log(String s) {
    try {
      if (folder == null) return;
      final Path f = folder.resolve("helper.log");
      if (Files.isRegularFile(f) && Files.size(f) > 256 * 1024) Files.move(f, folder.resolve("helper.old.log"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
      Files.write(f, (LocalDateTime.now().withNano(0) + " " + s + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    } catch (IOException x) {
      // nowhere to say it
    }
  }

  private static String trace(Throwable t) {
    final StringWriter w = new StringWriter();
    t.printStackTrace(new PrintWriter(w));
    return w.toString();
  }
}
