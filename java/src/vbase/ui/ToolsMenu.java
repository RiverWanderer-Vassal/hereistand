// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.ui;

import VASSAL.build.GameModule;

import java.util.List;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JSeparator;

/**
 * The module's own items in Vassal's Tools menu, below Vassal's last dividing line, as the C&C UE modules place them
 * ("Turn-based games…", "Sign in with Discord…"). Each item is added once (by its text); tooltips are plain text, since
 * the Mac's own menu bar shows a tooltip's HTML as text.
 */
public final class ToolsMenu {
  private ToolsMenu() {}

  /** Adds the items to the Tools menu, once; false when there is no player window or Tools menu (the Editor, a test). */
  public static boolean add(List<JMenuItem> items) {
    final GameModule gm = GameModule.getGameModule();
    if (gm == null || gm.getPlayerWindow() == null) return false;
    final JMenuBar mb = gm.getPlayerWindow().getJMenuBar();
    if (mb == null) return false;
    final String toolsName = VASSAL.i18n.Resources.getString("General.tools");
    JMenu tools = null;
    for (int i = 0; i < mb.getMenuCount(); i++) { final JMenu m = mb.getMenu(i); if (m != null && toolsName.equals(m.getText())) tools = m; }
    if (tools == null) return false;
    int at = -1;
    for (int i = tools.getMenuComponentCount() - 1; i >= 0; i--) if (tools.getMenuComponent(i) instanceof JSeparator) { at = i + 1; break; }
    if (at < 0) { tools.addSeparator(); at = tools.getMenuComponentCount(); }
    for (JMenuItem it : items) {
      if (has(tools, it.getText())) continue;
      tools.insert(it, at++);
    }
    return true;
  }

  private static boolean has(JMenu m, String text) {
    for (int i = 0; i < m.getItemCount(); i++) if (m.getItem(i) != null && text.equals(m.getItem(i).getText())) return true;
    return false;
  }
}
