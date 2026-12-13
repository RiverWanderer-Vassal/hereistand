// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
/*
 * Here I Stand module. Game code under the Fan Module Source Licence 1.0; see LICENSE.
 */
package hereistand;

import VASSAL.build.GameModule;

import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;

/**
 * Strategy walkthroughs (Training; Mark, 2026-12-13): per scenario and power, where the power stands at the start
 * (wars, VP), where its VP come from (23.2), and an opening plan. Written for this module from the rules, the Scenario
 * Book and the bots' own plans (Policy.TARGETS); "Show on the map" rings the plan's spaces green.
 */
final class Walkthroughs {
  private Walkthroughs() { }

  static final String[] POWERS = {"Ottoman", "Hapsburg", "England", "France", "Papacy", "Protestant"};

  /** Where each power's VP come from (23.2 and the power cards). */
  static final Map<String, String> VP = Map.of(
    "Ottoman", "Keys; piracy (up to 10); war winners.",
    "Hapsburg", "Keys; electorates once the Schmalkaldic League forms; New World voyages; war winners.",
    "England", "Keys; the heir (Edward 5, or Elizabeth 2); 1 per 2 Protestant English home spaces; New World voyages; war winners.",
    "France", "Keys; chateaux from Patron of the Arts; New World voyages; war winners.",
    "Papacy", "Keys; fewer Protestant spaces; St Peter's (1 per 5 CP); burnt debaters.",
    "Protestant", "Electorates (2 each, held and Protestant); Protestant spaces; Bibles; disgraced debaters.");

  /** The opening plans: 1517 (also the Two-Player Variant) and 1532 (also the Tournament Scenario). */
  static final Map<String, String> P1517 = Map.of(
    "Ottoman", "At war with Hungary: up the Danube, Belgrade then Buda (each key is VP and a card). Vienna once at war with the Hapsburgs. France is the natural friend.",
    "Hapsburg", "At war with France. Two fronts: Metz in the north, Milan in Italy. Keep Vienna strong for when the Ottoman comes. Colonise and explore in the New World.",
    "England", "No wars. Scotland (Edinburgh) is the nearest prize, after a declaration of war. Henry's marriages chase the heir's VP. Explore and conquer in the New World.",
    "France", "At war with the Hapsburgs and the Papacy: a quick peace with the Papacy frees you for Italy. Hold Milan and never leave Paris bare. Build chateaux every turn with your Home card.",
    "Papacy", "At war with France. Hold Rome and your keys. Fight the Reformation with debates and Counter Reformation attempts, and buy sure VP with St Peter's.",
    "Protestant", "Luther's 95 Theses opens the game. Spread in the German zone with treatises and translations; debate when your debater is stronger. The electorates pay once the Schmalkaldic League forms.");

  static final Map<String, String> P1532 = Map.of(
    "Ottoman", "At war with the Hapsburgs (Hungary is their ally): Vienna is the great prize. Piracy gives steady VP.",
    "Hapsburg", "At war with the Ottoman and the Protestant. Hold Vienna, take the electorates (VP now the League has formed). Metz and Milan if France fights.",
    "England", "Henry has asked for his divorce: bargain with the Papacy. Scotland and the New World for VP; your Protestant spaces pay too.",
    "France", "No wars at the start: pick your war. Milan and Genoa in Italy, or deals. Chateaux every turn.",
    "Papacy", "At war with the Protestant. Counter Reformation and debates where the Protestant is weak; St Peter's for sure VP.",
    "Protestant", "At war with the Hapsburgs and the Papacy, the League formed. Hold the electorates with troops; translations for Bible VP.");

  /** The walkthrough text for a scenario key and a power. */
  static String text(String key, String pw) {
    final boolean late = "1532".equals(key) || "Tournament".equals(key);
    final StringBuilder b = new StringBuilder();
    final List<String> wars = new ArrayList<>();
    for (String[] w : startWars(late ? "1532" : "1517")) {
      if (w[0].equals(pw)) wars.add(w[1]);
      else if (w[1].equals(pw)) wars.add(w[0]);
    }
    b.append("<b>At the start:</b> ").append(wars.isEmpty() ? "at peace" : "at war with " + String.join(" and ", wars));
    final Integer vp = startVP(late ? "1532" : "1517").get(pw);
    if (vp != null) b.append("; ").append(vp).append(" VP");
    b.append(".<br><br><b>Your VP:</b> ").append(VP.get(pw)).append(" (23.2)");
    b.append("<br><br><b>Plan:</b> ").append((late ? P1532 : P1517).get(pw));
    final List<String> t = Policy.TARGETS.getOrDefault(pw, List.of());
    if (!t.isEmpty()) b.append("<br><br><b>Spaces to watch:</b> ").append(String.join(", ", t)).append('.');
    return b.toString();
  }

  /** The wars and VP at the start (Scenario Book; as src/data/scenarios.json, "war" and "vp"). */
  private static List<String[]> startWars(String key) {
    return "1532".equals(key)
      ? List.of(new String[] {"Ottoman", "Hapsburg"}, new String[] {"Hapsburg", "Protestant"}, new String[] {"Papacy", "Protestant"})
      : List.of(new String[] {"Hapsburg", "France"}, new String[] {"France", "Papacy"}, new String[] {"Ottoman", "Hungary"});
  }

  private static Map<String, Integer> startVP(String key) {
    return "1532".equals(key)
      ? Map.of("Ottoman", 16, "Hapsburg", 18, "England", 9, "France", 12, "Papacy", 17, "Protestant", 13)
      : Map.of("Ottoman", 8, "Hapsburg", 9, "England", 9, "France", 12, "Papacy", 19, "Protestant", 0);
  }

  /** The window: a scenario, a tab per power, "Show on the map". */
  static void show() {
    final List<String[]> sc = Setup.scenarios();
    final JComboBox<String> box = new JComboBox<>();
    for (String[] s : sc) box.addItem(s[1]);
    final String now = Engine.prop("ScenarioKey");
    for (int i = 0; i < sc.size(); i++) if (now.startsWith(sc.get(i)[0])) box.setSelectedIndex(i);
    final JTabbedPane tabs = new JTabbedPane();
    final Runnable fill = () -> {
      final int at = Math.max(0, box.getSelectedIndex());
      final String key = sc.get(at)[0];
      final int was = tabs.getSelectedIndex();
      tabs.removeAll();
      for (String pw : POWERS) {
        if ("TwoPlayer".equals(key) && !"Papacy".equals(pw) && !"Protestant".equals(pw)) continue;
        final JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        p.add(new JLabel("<html><body style='width:380px'>" + text(key, pw) + "</body></html>"), BorderLayout.NORTH);
        final JButton map = new JButton("Show on the map");
        map.setToolTipText("Rings these spaces green on the map until the next choice.");
        map.addActionListener(e -> ChoiceLights.coach(Policy.TARGETS.getOrDefault(pw, List.of()).toArray(new String[0])));
        final JPanel row = new JPanel(new BorderLayout());
        row.add(map, BorderLayout.WEST);
        p.add(row, BorderLayout.SOUTH);
        tabs.addTab(pw, HandBar.keyIcon(pw, 18), p);
      }
      if (was >= 0 && was < tabs.getTabCount()) tabs.setSelectedIndex(was);
    };
    box.addActionListener(e -> fill.run());
    fill.run();
    final JPanel top = new JPanel(new BorderLayout(6, 0));
    top.setBorder(BorderFactory.createEmptyBorder(6, 8, 0, 8));
    top.add(new JLabel("Scenario"), BorderLayout.WEST);
    top.add(box, BorderLayout.CENTER);
    final JDialog d = new JDialog(GameModule.getGameModule().getPlayerWindow(), "Here I Stand: strategy", false);
    d.getContentPane().add(top, BorderLayout.NORTH);
    d.getContentPane().add(new JScrollPane(tabs), BorderLayout.CENTER);
    d.pack();
    d.setLocationRelativeTo(GameModule.getGameModule().getPlayerWindow());
    d.setVisible(true);
  }
}
