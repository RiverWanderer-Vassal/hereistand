// CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
import VASSAL.build.GameModule;
import VASSAL.tools.menu.MenuItemProxy;
import VASSAL.tools.menu.MenuManager;

import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;

/**
 * VASSAL FIX, TO BE REMOVED with vassal-base vbase.vassalfix (docs/core-rules.md, "Vassal fixes"): checks the module's
 * About takes Vassal's single About entry, the About Screen's own Help item is hidden, the About box, and the Mac Dock
 * icon's drawing. Run by VassalTest after CheckReports. Writes out/vassalfix-about.png and out/vassalfix-icon*.png.
 */
final class CheckVassalFix extends VassalTest {
  private CheckVassalFix() { }

  static Method m(Class<?> c, String name, Class<?>... args) throws Exception {
    final Method x = c.getDeclaredMethod(name, args);
    x.setAccessible(true);
    return x;
  }

  static String field(Class<?> c, String name) throws Exception {
    final java.lang.reflect.Field f = c.getDeclaredField(name);
    f.setAccessible(true);
    return (String) f.get(null);
  }

  static void run(GameModule gm) throws Exception {
    final Class<?> fix;
    try { fix = gm.getDataArchive().loadClass("vbase.vassalfix.VassalFix"); }
    catch (ClassNotFoundException | LinkageError e) { expect("Vassal fix: vbase.vassalfix in the module", false, true); return; }
    final ClassLoader cl = fix.getClassLoader();
    SwingUtilities.invokeAndWait(() -> { });   // the install's later steps
    final Action act = (Action) m(fix, "action").invoke(null);
    expect("Vassal fix: the module installs it (vbase.vassalfix.VassalFix.install in its addTo)", act != null, true);
    if (act == null) return;
    final String name = gm.getLocalizedGameName();
    expect("Vassal fix: the About entry is named for the module", act.getValue(Action.NAME), "About " + name);

    final MenuManager mm = MenuManager.getInstance();
    final List<MenuItemProxy> mod = mm.getItems(field(fix, "MODULE_ABOUT_KEY"));
    boolean hidden = true;
    if (mod != null) for (MenuItemProxy i : mod) hidden &= i.getAction() == null;
    expect("Vassal fix: the About Screen's own Help item is hidden", hidden, true);
    final boolean mac = (Boolean) m(fix, "isMac").invoke(null);
    if (!mac) {
      final List<MenuItemProxy> vas = mm.getItems(field(fix, "VASSAL_ABOUT_KEY"));
      boolean ours = vas != null && !vas.isEmpty();
      if (vas != null) for (MenuItemProxy i : vas) ours &= i.getAction() == act;
      expect("Vassal fix: Vassal's About entry opens the module's About", ours, true);
      final List<String> abouts = new ArrayList<>();
      final String[] last = { null };
      SwingUtilities.invokeAndWait(() -> {
        final JFrame w = gm.getPlayerWindow();
        final JMenuBar bar = w == null ? null : w.getJMenuBar();
        if (bar == null) return;
        final JMenu help = bar.getMenu(bar.getMenuCount() - 1);
        for (Component c : help.getMenuComponents()) {
          if (!(c instanceof JMenuItem) || !c.isVisible()) continue;
          final String t = ((JMenuItem) c).getText();
          if (t != null && t.startsWith("About")) abouts.add(t);
          last[0] = t;
        }
      });
      expect("Vassal fix: Help has one About, the module's", String.join(", ", abouts), "About " + name);
      expect("Vassal fix: the module's About is the last item of Help", last[0], "About " + name);
    }

    @SuppressWarnings("unchecked") final List<String> lines = (List<String>) m(fix, "aboutLines", GameModule.class).invoke(null, gm);
    expect("Vassal fix: the About shows the module's version first", lines.get(0), "Version " + gm.getGameVersion());
    // the version itself, not the word: a module's own lines may say "Vassal" (e.g. a publisher notice: "Unofficial ...
    // Vassal module", 2026-12-12)
    final String joined = String.join(" ", lines);
    expect("Vassal fix: Vassal's version is on the badge, not among the lines",
      joined.contains("Vassal Engine") || joined.contains("Vassal " + VASSAL.Info.getVersion()) || joined.contains("VASSAL " + VASSAL.Info.getVersion()), false);
    final javax.swing.JLabel vb = (javax.swing.JLabel) m(fix, "vassalBadge", java.awt.Color.class).invoke(null, (Object) null);
    expect("Vassal fix: the badge says Vassal Engine and the version", vb.getText().matches("Vassal Engine \\d+(\\.\\d+)+.*"), true);
    expect("Vassal fix: the badge has Vassal's small logo", vb.getIcon() != null && vb.getIcon().getIconWidth() == 16, true);
    expect("Vassal fix: the badge opens that Vassal release's page", vb.getToolTipText(), "https://github.com/vassalengine/vassal/releases/tag/" + vb.getText().substring("Vassal Engine ".length()));

    final BufferedImage about = (BufferedImage) m(fix, "aboutImage", GameModule.class).invoke(null, gm);
    final boolean hasScreen = !gm.getAllDescendantComponentsOf(VASSAL.build.module.documentation.AboutScreen.class).isEmpty();
    expect("Vassal fix: the About picture is the About Screen's", about != null, hasScreen);

    // the Dock's name: on a Mac the Player restarts itself through a link named after the module (checked here: the
    // link's name, the copy's command, and no restart off a Mac)
    final Class<?> dn = Class.forName("vbase.vassalfix.DockName", true, cl);
    final Method ln = m(dn, "linkName", String.class);
    expect("Vassal fix: Dock link name trimmed", ln.invoke(null, "  Waterloo 200 "), "Waterloo 200");
    expect("Vassal fix: Dock link name without slash or colon", ln.invoke(null, "Fleet/Series:2"), "Fleet Series 2");
    expect("Vassal fix: Dock link name never hidden", ln.invoke(null, "..x"), "x");
    expect("Vassal fix: no Dock link name from nothing", ln.invoke(null, " / : "), null);
    expect("Vassal fix: the copy's command: the link, the mark, then the Player's own", m(dn, "command", String.class, String[].class)
      .invoke(null, "/L/W", new String[] {"-Xmx1G", "-cp", "a", "VASSAL.launch.Player", "--load", "--", "m v.vmod"}),
      "[/L/W, -Dvbase.dockNamed=1, -Xmx1G, -cp, a, VASSAL.launch.Player, --load, --, m v.vmod]");
    if (!mac) {
      final java.lang.reflect.Field oc = dn.getDeclaredField("outcome");
      oc.setAccessible(true);
      expect("Vassal fix: no Dock restart off a Mac", oc.get(null), "not a Mac");
    }

    // the Mac Dock icon's drawing (set only on a Mac; drawn and checked everywhere)
    final Class<?> icon = Class.forName("vbase.vassalfix.ModuleIcon", true, cl);
    final Class<?> badge = Class.forName("vbase.vassalfix.ModuleIcon$Badge", true, cl);
    final Object vassalBadge = badge.getEnumConstants()[1];
    final Method render = m(icon, "render", String.class, BufferedImage.class, int.class, badge);
    final Method stock = m(icon, "isStockSplash", BufferedImage.class);
    final BufferedImage splash = (BufferedImage) m(icon, "vassalImage", String.class).invoke(null, "/images/Splash.png");
    expect("Vassal fix: Vassal's splash found", splash != null, true);
    if (splash != null) expect("Vassal fix: a copy of Vassal's splash counts as no About picture", stock.invoke(null, splash), true);
    if (about != null) expect("Vassal fix: the module's About picture is not Vassal's splash", stock.invoke(null, about), false);
    expect("Vassal fix: Vassal's logo found for the badge", m(icon, "vassalImage", String.class).invoke(null, "/images/VASSAL-256x256.png") != null, true);
    final BufferedImage dock = (BufferedImage) render.invoke(null, name, about, 512, vassalBadge);
    final BufferedImage generic = (BufferedImage) render.invoke(null, name, null, 512, vassalBadge);
    expect("Vassal fix: the Dock icon is 512 px square", dock.getWidth() + "x" + dock.getHeight(), "512x512");
    expect("Vassal fix: the Dock icon has a clear margin (Apple's grid)", (dock.getRGB(2, 2) >>> 24) == 0, true);
    expect("Vassal fix: the Dock icon's tile is solid", (dock.getRGB(256, 256) >>> 24) == 255 && (generic.getRGB(256, 256) >>> 24) == 255, true);
    expect("Vassal fix: a module keeps its colour", m(icon, "colourFor", String.class).invoke(null, name), m(icon, "colourFor", String.class).invoke(null, " " + name + " "));
    // a landscape box cover is shown whole on the tile, never cropped at the sides (Waterloo 200's cover lost its W)
    final BufferedImage cover = new BufferedImage(525, 371, BufferedImage.TYPE_INT_RGB);
    final java.awt.Graphics2D cg = cover.createGraphics();
    cg.setColor(java.awt.Color.BLUE); cg.fillRect(0, 0, 525, 371);
    cg.setColor(java.awt.Color.RED); cg.fillRect(0, 0, 20, 371); cg.fillRect(505, 0, 20, 371);
    cg.dispose();
    final BufferedImage boxed = (BufferedImage) render.invoke(null, name, cover, 512, vassalBadge);
    final int edge = boxed.getRGB(56, 256);   // just inside the tile's left edge (inset 50 of 512)
    expect("Vassal fix: a landscape picture is shown whole, its left edge on the tile", ((edge >> 16) & 0xFF) > 150 && (edge & 0xFF) < 100, true);
    final File out = new File("out");
    if (out.isDirectory()) {
      ImageIO.write(dock, "png", new File(out, "vassalfix-icon.png"));
      ImageIO.write(generic, "png", new File(out, "vassalfix-icon-generic.png"));
      ImageIO.write(boxed, "png", new File(out, "vassalfix-icon-landscape.png"));
    }

    // a game's own About page (install(MyAbout::open)): the entry opens a window of its own; core's box is not checked
    final boolean own = (Boolean) m(fix, "ownAbout").invoke(null);
    if (own && !mac && !GraphicsEnvironment.isHeadless() && !System.getProperty("os.name", "").toLowerCase().startsWith("windows")) {
      final java.util.Set<java.awt.Window> before = new java.util.HashSet<>();
      SwingUtilities.invokeAndWait(() -> { for (java.awt.Window w : java.awt.Window.getWindows()) if (w.isVisible()) before.add(w); });
      SwingUtilities.invokeAndWait(() -> act.actionPerformed(null));
      final boolean[] opened = { false };
      SwingUtilities.invokeAndWait(() -> {
        for (java.awt.Window w : java.awt.Window.getWindows()) {
          if (w.isVisible() && !before.contains(w)) { opened[0] = true; w.setVisible(false); }
        }
      });
      expect("Vassal fix: the About entry opens the game's own About page", opened[0], true);
      // the standard About pattern (vbase.about, core-rules "About"): its parts, the badge at the bottom right, fits
      Class<?> std = null;
      try { std = Class.forName("vbase.about.About", true, cl); } catch (ClassNotFoundException e) { /* an older base */ }
      if (std != null) {
        final Class<?> stdAbout = std;
        SwingUtilities.invokeAndWait(() -> act.actionPerformed(null));
        final Object[] got = new Object[5];
        SwingUtilities.invokeAndWait(() -> {
          try {
            final JDialog d = (JDialog) m(stdAbout, "current").invoke(null);
            if (d == null) return;   // the game draws an About of its own, not the standard one
            got[0] = d.getTitle();
            got[1] = buttons(d.getContentPane());
            final BufferedImage img = new BufferedImage(d.getContentPane().getWidth(), d.getContentPane().getHeight(), BufferedImage.TYPE_INT_RGB);
            final java.awt.Graphics2D g = img.createGraphics();
            d.getContentPane().paint(g);
            g.dispose();
            if (out.isDirectory()) ImageIO.write(img, "png", new File(out, "about.png"));
            got[2] = d.getWidth() <= java.awt.Toolkit.getDefaultToolkit().getScreenSize().width;
            final java.awt.Component b = named(d.getContentPane(), "vassalBadge");
            if (b != null) {
              final java.awt.Point p = SwingUtilities.convertPoint(b.getParent(), b.getLocation(), d.getContentPane());
              got[3] = p.x + b.getWidth() > d.getContentPane().getWidth() - 40 && p.y + b.getHeight() > d.getContentPane().getHeight() - 30;
            }
            got[4] = named(d.getContentPane(), "aboutText") != null;
            d.dispose();
          }
          catch (Exception e) { got[0] = e.toString(); }
        });
        if (got[0] != null) {
          expect("About: titled for the module", got[0], "About " + name);
          expect("About: ends with Licence, Privacy and Close", String.valueOf(got[1]).endsWith("Licence,Privacy,Close"), true);
          expect("About: fits the screen", got[2], true);
          expect("About: Vassal's badge at the bottom right", got[3], true);
          expect("About: heading and notice text below the picture", got[4], true);
        }
      }
    }
    // the About box: on Linux a modeless "About <module>" with Close (Windows: modal with OK; Mac: no title or button)
    if (!own && !mac && !GraphicsEnvironment.isHeadless() && !System.getProperty("os.name", "").toLowerCase().startsWith("windows")) {
      SwingUtilities.invokeAndWait(() -> act.actionPerformed(null));
      final Class<?> box = Class.forName("vbase.vassalfix.AboutBox", true, cl);
      final Object[] got = new Object[4];
      SwingUtilities.invokeAndWait(() -> {
        try {
          final JDialog d = (JDialog) m(box, "current").invoke(null);
          if (d == null) return;
          got[0] = d.getTitle();
          got[1] = buttons(d.getContentPane());
          final BufferedImage img = new BufferedImage(d.getContentPane().getWidth(), d.getContentPane().getHeight(), BufferedImage.TYPE_INT_RGB);
          final java.awt.Graphics2D g = img.createGraphics();
          d.getContentPane().paint(g);
          g.dispose();
          if (out.isDirectory()) ImageIO.write(img, "png", new File(out, "vassalfix-about.png"));
          got[2] = d.getWidth() <= java.awt.Toolkit.getDefaultToolkit().getScreenSize().width;
          final java.awt.Component b = named(d.getContentPane(), "vassalBadge");
          if (b != null) {
            final java.awt.Point p = SwingUtilities.convertPoint(b.getParent(), b.getLocation(), d.getContentPane());
            final int cw = d.getContentPane().getWidth(), ch = d.getContentPane().getHeight();
            got[3] = p.x + b.getWidth() > cw - 40 && p.y + b.getHeight() > ch - 30;
          }
          d.dispose();
        }
        catch (Exception e) { got[0] = e.toString(); }
      });
      expect("Vassal fix: the About box is titled for the module", got[0], "About " + name);
      expect("Vassal fix: the About box closes with Close (Linux)", got[1], "Close");
      expect("Vassal fix: the About box fits the screen", got[2], true);
      expect("Vassal fix: Vassal's badge is at the About box's bottom right", got[3], true);
    }
  }

  private static java.awt.Component named(java.awt.Container c, String n) {
    for (Component k : c.getComponents()) {
      if (n.equals(k.getName())) return k;
      if (k instanceof java.awt.Container) { final java.awt.Component f = named((java.awt.Container) k, n); if (f != null) return f; }
    }
    return null;
  }

  private static String buttons(java.awt.Container c) {
    final StringBuilder sb = new StringBuilder();
    for (Component k : c.getComponents()) {
      if (k instanceof JButton) sb.append(sb.length() > 0 ? "," : "").append(((JButton) k).getText());
      else if (k instanceof java.awt.Container) { final String s = buttons((java.awt.Container) k); if (!s.isEmpty()) sb.append(sb.length() > 0 ? "," : "").append(s); }
    }
    return sb.toString();
  }
}
