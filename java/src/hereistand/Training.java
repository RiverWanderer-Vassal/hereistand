// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
/*
 * Here I Stand module. Game code under the Fan Module Source Licence 1.0; see LICENSE.
 */
package hereistand;

import VASSAL.build.GameModule;

import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;

/**
 * The Training button (Mark, 2026-12-13: "the focus is training"): play the bots, with the coach (Coach).
 * Lessons as you play (Lessons). Strategy walkthroughs per scenario and power (Walkthroughs).
 */
final class Training {
  private Training() { }

  private static JButton button;

  static void install() {
    final GameModule gm = GameModule.getGameModule();
    if (gm == null || button != null) return;
    Coach.install();
    Lessons.install();
    button = new JButton("Training ▾");
    button.setFocusable(false);
    button.setToolTipText("Play the bots, the coach, lessons");
    button.addActionListener(e -> show());
    gm.getToolBar().add(button);
  }

  static void uninstall() {
    if (button != null && button.getParent() != null) button.getParent().remove(button);
    button = null;
  }

  private static void show() {
    final JPopupMenu m = new JPopupMenu();
    final JMenuItem bots = new JMenuItem("Play the bots: new game…");
    bots.setToolTipText("Pick your power and the scenario; bots take the other seats.");
    bots.addActionListener(e -> playBots());
    m.add(bots);
    final JCheckBoxMenuItem coach = new JCheckBoxMenuItem("Coach: suggest a play and review each turn", Coach.on());
    coach.setToolTipText("The play the bots would make for you, marked ★ in the choice window and ringed green on the map.");
    coach.addActionListener(e -> { Coach.set(coach.isSelected()); Prompt.refreshNow(); });
    m.add(coach);
    m.addSeparator();
    final JMenuItem strat = new JMenuItem("Strategy: each power's opening\u2026");
    strat.setToolTipText("Per scenario and power: wars and VP at the start, where VP come from, a plan, spaces on the map.");
    strat.addActionListener(e -> Walkthroughs.show());
    m.add(strat);
    final JMenuItem guide = new JMenuItem("Strategy by power\u2026");
    guide.setToolTipText("Each power's tips, openings, cards to want, and what differs between the editions.");
    guide.addActionListener(e -> StrategyGuide.show());
    m.add(guide);
    m.addSeparator();
    final JCheckBoxMenuItem les = new JCheckBoxMenuItem("Lessons as you play", Lessons.on());
    les.setToolTipText("A short lesson in the choice window the first time each kind of step comes up.");
    les.addActionListener(e -> { Lessons.set(les.isSelected()); Prompt.refreshNow(); });
    m.add(les);
    final JMenuItem all = new JMenuItem("Lessons: read them all\u2026");
    all.addActionListener(e -> Lessons.showAll());
    m.add(all);
    final JMenuItem again = new JMenuItem("Start the lessons again");
    again.addActionListener(e -> { Lessons.reset(); Prompt.refreshNow(); });
    m.add(again);
    m.show(button, 0, button.getHeight());
  }

  private static void playBots() {
    if (Setup.tableEmpty() && GameModule.getGameModule().getGameState().isGameStarted()) { Setup.offer(); return; }
    JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(),
      "<html><body style='width:320px'>" + (GameModule.getGameModule().getGameState().isGameStarted() ? "A game is open. To play the bots: File &gt; Close Game, then File &gt; New Game." : "To play the bots: File &gt; New Game.")
      + " In the New game window, set yourself in one seat and Bot in the others.</body></html>",
      "Here I Stand: training", JOptionPane.INFORMATION_MESSAGE);
  }
}
