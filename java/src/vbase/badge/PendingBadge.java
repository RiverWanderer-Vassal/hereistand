// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.badge;

import VASSAL.build.GameModule;
import VASSAL.configure.BooleanConfigurer;

import java.beans.PropertyChangeListener;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The pending-moves badge switch, standard in every module (docs/pending-moves.md, "In a module"; Mark, 10 Dec
 * 2026: "The widget is good. Promote it to standard."). One call from the module's addTo:
 *
 * <pre>  PendingBadge.start(() -> "waterloo200");   // the module's release key, as its release tags</pre>
 *
 * <p>It adds a preference (General tab). The helper starts at login, so it needs the player's yes, asked once for all
 * their modules (Mark, 10 Dec 2026: "if the badge is already installed, turn it on per module. If first time for any
 * module prompt, otherwise take the last answer"): a module new to this computer turns the badge on by itself when the
 * helper is installed, else takes the player's last answer in any module (a shared file beside the helper), and asks
 * only when there is none. A change of the preference in any module becomes the last answer. While the switch is on the module
 * installs or updates the helper ({@code Install.ensure}), says which version it is and where its full releases are
 * ({@code Pending.module}, for the helper's update line) and feeds its turn-based games ({@code TurnBased.badge}).
 * Turned off, it takes only this module's line away ({@code Pending.remove}): other modules may still use the helper,
 * which the player stops from its own Settings or Quit.
 *
 * <p>In tests ({@code vbase.test}) there is no question and nothing starts at login.
 */
public final class PendingBadge {
  /** What the module says. Only {@link #source()} is required. */
  public interface Host {
    /** The module's key, as in its release tags and Discord picture: "waterloo200". */
    String source();
    /** The module's name in the helper's menu. */
    default String label() { return GameModule.getGameModule().getGameName(); }
    /** The module's version, for the helper's update line. */
    default String version() { return GameModule.getGameModule().getGameVersion(); }
    /** Where the module's full releases are published (tags {@code <source>-vX.Y.Z}); null: no update line. */
    default String releases() { return "RiverWanderer-Vassal/vassal-module-issues"; }
    /** True: ask the player once as the module opens (the standard); false: off until they turn it on. */
    default boolean ask() { return true; }
    /** The preferences tab for the switch (default: General). */
    default String prefsTab() { return VASSAL.i18n.Resources.getString("Prefs.general_tab"); }
    /** The game's own words for a key (translations), or null for the English built in. */
    default String text(String key, Object... args) { return null; }
  }

  public static final String PREF = "vbase.pendingBadge";
  public static final String ASKED = "vbase.pendingBadge.asked";
  static final Map<String, String> ENGLISH = new HashMap<>();
  static {
    ENGLISH.put("badge.pref", "Show my waiting games in the menu bar or system tray (a small helper that starts at login)");
    ENGLISH.put("badge.ask.title", "Waiting games");
    ENGLISH.put("badge.ask", "Show the games waiting for your move in the menu bar (Mac) or system tray?\n\n"
      + "A small helper starts at login and counts your waiting games, from this module and any other that uses it,\n"
      + "and says when a new version of {0} is out. It sends nothing about you.\n"
      + "You can change this in " + vbase.ui.Settings.where() + ", and stop the helper from its own menu.");
    ENGLISH.put("badge.noTray", "This desktop has no system tray, so the waiting-games helper cannot show here.\n\n"
      + "Many Linux desktops have one; on GNOME it takes the AppIndicator extension. Once your desktop has a tray,\n"
      + "turn this on again in " + vbase.ui.Settings.where() + ".");
  }

  /** Tests set this: whether the system has a tray (else the real answer; under test, yes). */
  static Boolean trayOverride;

  /**
   * Whether the helper can show its mark here: always on a Mac (the menu bar); on Windows and Linux only with a
   * system tray. Plain GNOME (Fedora, Debian) has none, and the helper would only quit (Mark, 18 Dec 2026:
   * cross-platform), so the module neither asks nor installs it there, and says why if the player turns it on.
   */
  static boolean trayAvailable() {
    if (trayOverride != null) return trayOverride;
    if (Boolean.getBoolean("vbase.test")) return true;
    if (System.getProperty("os.name", "").toLowerCase().contains("mac")) return true;
    try { return !java.awt.GraphicsEnvironment.isHeadless() && java.awt.SystemTray.isSupported(); }
    catch (RuntimeException | LinkageError e) { return true; }
  }

  private static PendingBadge running;
  /** Where the work happens (tests replace it); installing and file writing stay off the event thread. */
  static Consumer<Runnable> worker;
  private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
    final Thread t = new Thread(r, "vbase pending badge"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t;
  });

  final Host host;
  BooleanConfigurer pref;
  BooleanConfigurer asked;
  volatile boolean on;

  PendingBadge(Host host) { this.host = host; }

  /** Starts the switch, once. Nothing in the Editor. */
  public static void start(Host host) {
    if (running != null || host == null || host.source() == null) return;
    final GameModule gm = GameModule.getGameModule();
    if (gm == null || gm.isEditorOpen()) return;
    final PendingBadge b = new PendingBadge(host);
    running = b;
    b.pref = new BooleanConfigurer(PREF, b.t("badge.pref"), Boolean.FALSE);
    gm.getPrefs().addOption(host.prefsTab(), b.pref);
    b.asked = new BooleanConfigurer(ASKED, null, Boolean.FALSE);
    gm.getPrefs().addOption(null, b.asked);   // hidden: whether the player has been asked
    if (!trayAvailable()) {
      if (Boolean.TRUE.equals(b.pref.getValue())) b.pref.setValue(Boolean.FALSE);
      b.pref.addPropertyChangeListener(e -> {
        if (!Boolean.TRUE.equals(b.pref.getValue())) return;
        b.pref.setValue(Boolean.FALSE);
        SwingUtilities.invokeLater(() -> {
          final GameModule g = GameModule.getGameModule();
          JOptionPane.showMessageDialog(g == null ? null : g.getPlayerWindow(), b.t("badge.noTray"), b.t("badge.ask.title"),
            JOptionPane.INFORMATION_MESSAGE);
        });
      });
      return;
    }
    if (!Boolean.TRUE.equals(b.asked.getValue())) {
      final Boolean last = lastAnswer();
      if (helperInstalled()) b.answer(true);                         // the helper is here: this module joins it
      else if (last != null) b.answer(last);                         // the player's last answer, in any module
      else if (host.ask() && !Boolean.getBoolean("vbase.test")) b.askLater();
    }
    final PropertyChangeListener l = e -> {
      final boolean v = Boolean.TRUE.equals(b.pref.getValue());
      b.asked.setValue(Boolean.TRUE);
      saveAnswer(v);
      b.apply(v);
    };
    b.pref.addPropertyChangeListener(l);
    b.apply(Boolean.TRUE.equals(b.pref.getValue()));
  }

  /** Stops it (the module closed): stops feeding the badge; the helper and this module's line stay. */
  public static void stop() {
    final PendingBadge b = running;
    running = null;
    if (b != null && b.on) vbase.room.TurnBased.badge(null, null);
  }

  /** Whether the switch is on in this module. */
  public static boolean isOn() { final PendingBadge b = running; return b != null && b.on; }

  /** Records the player's answer (or the join), which turns the switch on or off. */
  void answer(boolean yes) {
    asked.setValue(Boolean.TRUE);
    saveAnswer(yes);
    pref.setValue(yes);
    apply(yes);
  }

  /** Asks once the module's window is up. */
  private void askLater() {
    final Timer t = new Timer(2500, e -> {
      if (running != this || Boolean.TRUE.equals(asked.getValue())) return;
      final GameModule gm = GameModule.getGameModule();
      final int a = JOptionPane.showConfirmDialog(gm == null ? null : gm.getPlayerWindow(),
        t("badge.ask", host.label()), t("badge.ask.title"), JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
      if (a == JOptionPane.YES_OPTION || a == JOptionPane.NO_OPTION) answer(a == JOptionPane.YES_OPTION);
    });
    t.setRepeats(false);
    SwingUtilities.invokeLater(t::start);
  }

  /** Turns this module's part on or off (idempotent). */
  synchronized void apply(boolean want) {
    if (want == on) return;
    on = want;
    final String source = host.source(), label = host.label(), version = host.version(), repo = host.releases();
    if (want) {
      run(() -> {
        vbase.pending.Install.ensure(true);
        vbase.pending.Pending.module(source, label, version, repo, source);
      });
      vbase.room.TurnBased.badge(source, label);
    } else {
      vbase.room.TurnBased.badge(null, null);
      run(() -> vbase.pending.Pending.remove(source));
    }
  }

  private static void run(Runnable r) {
    if (worker != null) worker.accept(r); else POOL.execute(r);
  }

  /** Whether the helper is already installed on this computer (the player said yes in another module). */
  static boolean helperInstalled() {
    try { return Files.isRegularFile(vbase.pending.Install.dir().resolve("current.txt")); }
    catch (RuntimeException x) { return false; }
  }

  /** The shared last answer, beside the helper's folder: "yes", "no", or none (never asked on this computer). */
  static java.nio.file.Path answerFile() {
    return vbase.pending.Install.dir().getParent().resolve("pending-badge-answer.txt");
  }

  static Boolean lastAnswer() {
    try {
      final String a = Files.readString(answerFile()).trim();
      return "yes".equals(a) ? Boolean.TRUE : "no".equals(a) ? Boolean.FALSE : null;
    } catch (java.io.IOException | RuntimeException x) {
      return null;
    }
  }

  static void saveAnswer(boolean yes) {
    run(() -> {
      try {
        final java.nio.file.Path f = answerFile();
        Files.createDirectories(f.getParent());
        Files.writeString(f, yes ? "yes\n" : "no\n");
      } catch (java.io.IOException | RuntimeException ignored) { }
    });
  }

  String t(String key, Object... args) {
    final String g = host.text(key, args);
    if (g != null) return g;
    final String e = ENGLISH.getOrDefault(key, key);
    return args.length == 0 ? e : java.text.MessageFormat.format(e.replace("'", "''"), args);
  }

  /** For the tests. */
  static void reset() { running = null; }
}
