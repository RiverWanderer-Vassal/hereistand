// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.vassalfix;

import java.awt.Desktop;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.SwingUtilities;

import VASSAL.build.GameModule;
import VASSAL.build.module.ModuleExtension;
import VASSAL.build.module.documentation.AboutScreen;
import VASSAL.tools.menu.MenuManager;

/**
 * VASSAL FIX, TO BE REMOVED (vassal-base docs/vassal-fixes.md; Mark, 2026-12-08: "include this custom fix to vassal
 * About... standards and mac desktop icons in our vassal module design as an isolated custom code fix - to be removed
 * if vassal ever implements it in core").
 * <p>
 * Does from the module what Mark's Vassal pull requests do in Vassal itself, until a Vassal release has them:
 * <ul>
 * <li><b>One About, where the system puts it</b> (vassalengine/vassal PR 15381, "About screen rationalisation"): on a
 * Mac the application menu's About opens the module's About, not Vassal's; on Windows and Linux "About &lt;module&gt;"
 * is the last item of Help. The module's own Help entry from its About Screen is hidden, so there is never a second
 * About for the module. The module's About shows Vassal's version, so the player has no separate About Vassal.</li>
 * <li><b>An About box that follows the system's conventions</b> ({@link AboutBox}, same PR): the module's About picture
 * above its name and versions; a Mac panel closed by its close button, a Windows OK dialog, a Linux Close dialog.</li>
 * <li><b>The module's own icon in the Mac Dock</b> ({@link ModuleIcon}, vassalengine/vassal PR 15385): the About
 * picture on a rounded tile with Vassal's badge, or a tile of game pieces in a colour of the module's own. On Windows
 * and Linux the same tile is set on the module's windows, which is where those systems take the taskbar's icon from
 * (Mark, 2026-12-18: "make the vassal icons (Mac Doc) and Vassal+ tools cross-platform").</li>
 * <li><b>The module's name in the Mac Dock</b> ({@link DockName}): the Player restarts itself once through a link named
 * after the module (cc-ue-core's method; Mark's Vassal branch module-dock-name-wip does it in the Module Manager).</li>
 * </ul>
 * The About window also carries Vassal's badge at its bottom right ({@link #vassalBadge}; Mark's own standard, not in
 * the Vassal PRs).
 * <p>
 * <b>To remove</b> (when Vassal has both PRs and the modules' oldest supported Vassal is at least that release): see
 * vassal-base docs/vassal-fixes.md. Nothing else uses this package. A module keeps its About Screen in the buildFile,
 * so without this code Vassal's own About works as before.
 * <p>
 * Usage, first thing in the game's {@code addTo}: {@code if (vbase.vassalfix.VassalFix.install(null)) return;} for the
 * standard About box, or {@code install(MyAbout::open)} for a game that draws its own About page (it still gets the
 * placement, the badge's standard and the Dock).
 */
public final class VassalFix {
  private VassalFix() { }

  /** Vassal's key for its About entry: the application menu's About on a Mac, the last item of Help elsewhere. */
  static final String VASSAL_ABOUT_KEY = "AboutScreen.about_vassal";
  /** The About Screen component's Help entry (Vassal 3.8's "About Module" item). */
  static final String MODULE_ABOUT_KEY = "Documentation.about_module";

  private static Action action;
  private static Runnable show;
  /** Whether the game passed its own About page to {@link #install} (for the tests). */
  private static boolean ownAbout;
  private static boolean dockIconSet;

  /**
   * Call first in the game's {@code addTo}: {@code if (vbase.vassalfix.VassalFix.install(null)) return;}
   * <p>
   * On a Mac, first restarts the Player under the module's name so that the Dock names it ({@link DockName}); then
   * true is returned, this Player is about to halt, and the caller sets nothing up. Otherwise puts the module's About
   * in its place and the module's icon in the Mac Dock, and returns false. Safe to call more than once; never throws
   * (a failure leaves Vassal's own About, icon and name).
   *
   * @param ownAbout the game's own About page, or null for the standard {@link AboutBox}
   * @return true when this Player is about to halt because a copy named after the module has taken over
   */
  public static boolean install(Runnable ownAbout) {
    final GameModule gm = GameModule.getGameModule();
    if (gm != null && DockName.restart(gm.getLocalizedGameName())) return true;
    VassalFix.ownAbout = ownAbout != null;
    show = ownAbout != null ? ownAbout : VassalFix::showStandard;
    if (action == null) {
      action = new AbstractAction(menuText()) {
        private static final long serialVersionUID = 1L;
        @Override public void actionPerformed(ActionEvent e) { show.run(); }
      };
      addDockNamePreference();
    }
    claim();
    try {   // tell deliveries this exact module is open (vbase.open.OpenMarker)
      if (gm != null && gm.getDataArchive() != null) vbase.open.OpenMarker.start(new java.io.File(gm.getDataArchive().getName()));
    }
    catch (RuntimeException | LinkageError e) { log("open marker: " + e); }
    SwingUtilities.invokeLater(() -> {   // after the build that is running now: the module's name and its components are known
      action.putValue(Action.NAME, menuText());
      claim();
      reclaimOnActivation();
      setDockIcon();
    });
    return false;
  }

  /** Preferences, Compatibility (beside Vassal's own Mac setting there; Mark, 2026-12-08): the Dock name's restart can be turned off (Macs where it applies only). */
  private static void addDockNamePreference() {
    try {
      if (!DockName.offered()) return;
      final GameModule gm = GameModule.getGameModule();
      gm.getPrefs().addOption(VASSAL.i18n.Resources.getString("Prefs.compatibility_tab"),
        new VASSAL.configure.BooleanConfigurer(DockName.PREF, "Show the module's name in the Mac Dock (restarts the module once as it opens)", Boolean.TRUE));
    }
    catch (RuntimeException | LinkageError e) { log("Dock name preference: " + e); }
  }

  /** Takes Vassal's About entry for the module's About and hides the About Screen's own Help item. Idempotent. */
  static void claim() {
    try {
      final MenuManager mm = MenuManager.getInstance();
      mm.addAction(VASSAL_ABOUT_KEY, action);   // on a Mac, Vassal's MacOSXMenuManager makes this the application menu's About
      mm.removeAction(MODULE_ABOUT_KEY);        // hides the item: one About for the module
    }
    catch (RuntimeException | LinkageError e) { /* Vassal's own stays */ }
    if (isMac()) {
      try { Desktop.getDesktop().setAboutHandler(e -> show.run()); }
      catch (RuntimeException | LinkageError e) { /* Vassal's own stays */ }
    }
  }

  /** Vassal may set its About again (some 3.8.x builds do once the module is built): take it back whenever the window
   *  opens or comes to the front (cheap, and idempotent). */
  private static void reclaimOnActivation() {
    try {
      final GameModule gm = GameModule.getGameModule();
      final Window w = gm == null ? null : gm.getPlayerWindow();
      if (w == null) return;
      w.addWindowListener(new WindowAdapter() {
        @Override public void windowOpened(WindowEvent e) { claim(); }
        @Override public void windowActivated(WindowEvent e) { claim(); }
      });
    }
    catch (RuntimeException | LinkageError e) { /* the claims made stand */ }
  }

  /** The module's icon: the Mac Dock's, or on Windows and Linux its windows' (taskbar, dock, Alt-Tab, title bars). */
  private static void setDockIcon() {
    if (dockIconSet || isMac() && DockName.engineNamesDock()) return;   // Mark's own Vassal build sets the Dock icon itself
    dockIconSet = true;
    final GameModule gm = GameModule.getGameModule();
    log("on " + System.getProperty("os.name") + " " + System.getProperty("os.version") + " " + System.getProperty("os.arch")
      + ", Java " + Runtime.version() + ", Vassal " + vassalVersion() + ", module " + (gm == null ? "none" : gm.getGameName()));
    if (gm == null) return;
    if (isMac()) ModuleIcon.setDockIcon(gm.getGameName(), aboutImage(gm));
    else ModuleIcon.setWindowIcons(gm.getGameName(), aboutImage(gm));
  }

  /** One line in Vassal's errorLog (Help > Show error log), "Vassal fix: ...": what the fix did on this computer. */
  static void log(String line) {
    try { org.slf4j.LoggerFactory.getLogger(VassalFix.class).info("Vassal fix: {}", line); }
    catch (Throwable e) { System.err.println("Vassal fix: " + line); }
  }

  static boolean isMac() {
    return System.getProperty("os.name", "").toLowerCase().startsWith("mac");
  }

  /** "About &lt;module&gt;". */
  static String menuText() {
    final GameModule gm = GameModule.getGameModule();
    final String name = gm == null ? "" : gm.getLocalizedGameName();
    return name == null || name.isEmpty() ? "About" : "About " + name;
  }

  /** Whether the game draws its own About page (for the tests). */
  static boolean ownAbout() { return ownAbout; }

  /** The menu entry's action (for the tests). */
  static Action action() { return action; }

  static void showStandard() {
    final GameModule gm = GameModule.getGameModule();
    if (gm == null) return;
    BufferedImage img = aboutImage(gm);
    if (img == null) img = ModuleIcon.vassalImage("/images/Splash.png");
    AboutBox.show(gm.getPlayerWindow(), gm.getLocalizedGameName(), img, aboutLines(gm));
  }

  /** The lines under the module's name: its version, Additional module info 1 and 2, extensions. Vassal's version is
   *  on the badge at the bottom right ({@link #vassalBadge}). */
  static List<String> aboutLines(GameModule gm) {
    final List<String> lines = new ArrayList<>();
    lines.add("Version " + gm.getGameVersion());
    final String o1 = gm.getModuleOther1();
    if (o1 != null && !o1.isEmpty()) lines.add(o1);
    final String o2 = gm.getModuleOther2();
    if (o2 != null && !o2.isEmpty()) lines.add(o2);
    for (final ModuleExtension ext : gm.getComponentsOf(ModuleExtension.class)) {
      lines.add("Extension " + ext.getName() + " version " + ext.getVersion());
    }
    return lines;
  }

  /**
   * Vassal's small logo and "Vassal Engine &lt;version&gt;" in small text, for the bottom right of every About window
   * (Mark, 2026-12-08: "the about standard should include a small Vassal icon and the small text Vassal Engine
   * (version) in the bottom right of the about window"). A click opens that Vassal release's page on GitHub. A game
   * that draws its own About page adds this at the bottom right of it.
   *
   * @param fg the text colour, or null for the look and feel's
   */
  public static javax.swing.JComponent vassalBadge(java.awt.Color fg) {
    final javax.swing.JLabel l = new javax.swing.JLabel(("Vassal Engine " + vassalVersion()).trim());
    final BufferedImage logo = ModuleIcon.vassalImage("/images/VASSAL-256x256.png");
    if (logo != null) l.setIcon(new javax.swing.ImageIcon(logo.getScaledInstance(16, 16, java.awt.Image.SCALE_SMOOTH)));
    if (fg != null) l.setForeground(fg);
    l.setFont(l.getFont().deriveFont(java.awt.Font.PLAIN, 10f));
    l.setIconTextGap(5);
    l.setName("vassalBadge");
    final String url = releaseUrl();
    l.setToolTipText(url);
    l.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
    l.addMouseListener(new java.awt.event.MouseAdapter() {
      @Override public void mouseClicked(java.awt.event.MouseEvent e) { VASSAL.tools.BrowserSupport.openURL(url); }
    });
    return l;
  }

  /** The running Vassal's release page on GitHub (tags are the bare version, "3.8.4"), or the list of releases. */
  static String releaseUrl() {
    final String v = vassalVersion();
    return v.matches("\\d+(\\.\\d+)+") ? "https://github.com/vassalengine/vassal/releases/tag/" + v
      : "https://github.com/vassalengine/vassal/releases";
  }

  /** Vassal's version, from its jar's git.properties (VASSAL.Info.getVersion() can say "1.2.3" outside its launcher). */
  static String vassalVersion() {
    try (InputStream in = VASSAL.Info.class.getResourceAsStream("/git.properties")) {
      if (in != null) {
        final java.util.Properties p = new java.util.Properties();
        p.load(in);
        final String v = p.getProperty("git.version");
        if (v != null && !v.isEmpty()) return v.trim();
      }
    }
    catch (java.io.IOException | RuntimeException e) { /* below */ }
    try { return VASSAL.Info.getVersion(); } catch (RuntimeException | LinkageError e) { return ""; }
  }

  /** The module's About picture (its About Screen's image), or null. The stream is closed: an open one holds the
   *  .vmod's lock and Vassal's quit then waits for ever. */
  static BufferedImage aboutImage(GameModule gm) {
    try {
      for (final AboutScreen a : gm.getAllDescendantComponentsOf(AboutScreen.class)) {
        final String f = a.getAttributeValueString(AboutScreen.FILE);
        if (f == null || f.trim().isEmpty()) continue;
        try (InputStream in = gm.getDataArchive().getInputStream("images/" + f.trim())) {
          final BufferedImage img = ImageIO.read(in);
          if (img != null) return img;
        }
      }
    }
    catch (java.io.IOException | RuntimeException e) { /* none */ }
    return null;
  }
}
