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
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;

/**
 * Strategy by power (Training; Mark, 2026-12-14: "That too would be handy as a standalone feature ... tailor for
 * original and 500th editions"): one tab per power with where its VP come from, the player guides' tips (in our words,
 * as Walkthroughs), both scenario openings, cards to want, and what differs for this power between the editions.
 * Edition notes come only from docs/editions.md items checked against both rule books and card manifests.
 */
final class StrategyGuide {
  private StrategyGuide() { }

  /** Cards only in the 500th Anniversary deck (111-116; 2010 card manifest). */
  static final List<String> ANNIV_ONLY = List.of("Colonial Governor/Native Uprising", "Thomas More", "Imperial Coronation",
    "La Forêt's Embassy in Istanbul", "Thomas Cromwell", "Rough Wooing");

  /** What differs for each power: {500th Anniversary, original (2010)}. */
  static final Map<String, String[]> EDITION = Map.of(
    "Ottoman", new String[] {
      "Piracy at most 4 times a turn; the target spreads the hits over different awards (16.4). Foreign wars carry War Winner VP and a -1 card (21.7). La Forêt's Embassy (Mandatory, Turn 3) is in the deck.",
      "No limit on piracy a turn, and each hit may take any award (16.4). Foreign wars give no War Winner VP and no -1 card (21.7). No La Forêt's Embassy."},
    "Hapsburg", new String[] {
      "Imperial Coronation (Mandatory, Turn 3) and Colonial Governor/Native Uprising are in the deck. A first voyage of exploration is Uncharted (-1) (20.2). Potosi Silver Mines takes a colony marker.",
      "No Imperial Coronation and no Colonial Governor. No Uncharted (-1) on exploration (20.2). Potosi Silver Mines removes no colony marker."},
    "England", new String[] {
      "Thomas More, Thomas Cromwell (Response: cancels Papal Bull against Cranmer) and Rough Wooing are in the deck. Scots Raid is a Mandatory Event (Turn 3). Stirling is fortified.",
      "No Thomas More, Thomas Cromwell or Rough Wooing. Scots Raid is an ordinary event from Turn 1. Stirling is unfortified; Scottish units winter in Edinburgh. The Irish foreign war gives no War Winner VP."},
    "France", new String[] {
      "Patron of the Arts builds chateaux: roll on the Chateau Table for VP and cards (21.4). Machiavelli (3 CP) is a declaration of war and then 2 CP of actions.",
      "Patron of the Arts is a die roll, 3-6 = 1 VP, and no roll while France holds Milan: no Chateau Table, no cards. Machiavelli is a 2 CP card: a free declaration of war only. No La Forêt's Embassy."},
    "Papacy", new String[] {
      "Phony War: a declaration on Venice that the Papacy answers by intervening adds a Phony War marker (9.6). Sack of Rome: leaders add dice. Trace Italienne can't go where another power has units.",
      "No Phony War (9.6). Sack of Rome: leaders add no dice. Trace Italienne may go where another power has units. 1532: you hold Rome and Ravenna, Florence and Siena start independent, 15 VP."},
    "Protestant", new String[] {
      "Thomas Cromwell (England's Response card) can save Cranmer from Papal Bull.",
      "No Thomas Cromwell: nothing saves Cranmer from Papal Bull."});

  /** For every power: domination and two-power victory (Scenario Book). */
  static final String[] ALL_POWERS = {
    "Copernicus enters on Turn 5 (2 VP, or 1 VP and a card). Tournament: Domination by 5 VP. A player with two powers: the higher counts at most the lower + 5.",
    "Copernicus enters on Turn 4 (2 VP). Tournament: Domination by 4 VP. A player with two powers: Domination compares the average of the two."};

  /** Where each power's VP come from, by edition (France's Patron of the Arts differs). */
  static String vp(String pw, boolean original) {
    if (original && "France".equals(pw)) return "Keys; Patron of the Arts (a die, 1 VP); New World voyages; war winners.";
    return Walkthroughs.VP.get(pw);
  }

  static String cardsToWant(String pw, boolean original) {
    final String s = Walkthroughs.SEEK.get(pw);
    if (s == null || !original) return s;
    final List<String> keep = new ArrayList<>();
    for (String c : s.replaceAll("\\.$", "").split(", ")) if (!ANNIV_ONLY.contains(c)) keep.add(c);
    return String.join(", ", keep) + ".";
  }

  /** The text of one power's tab. */
  static String text(String pw, boolean original) {
    final StringBuilder b = new StringBuilder();
    b.append("<b>Your VP:</b> ").append(vp(pw, original)).append(" (23.2)");
    b.append("<br><br><b>Tips:</b> ").append(Walkthroughs.TIPS.get(pw));
    final String want = cardsToWant(pw, original);
    if (want != null) b.append("<br><br><b>Cards to want:</b> ").append(want);
    b.append("<br><br><b>1517 opening:</b> ").append(Walkthroughs.P1517.get(pw));
    b.append("<br><br><b>1532 opening:</b> ").append(Walkthroughs.P1532.get(pw));
    b.append("<br><b>1532, Turns 4 and 5:</b> ").append(Walkthroughs.T1532.get(pw));
    b.append("<br><br><b>").append(original ? "Original edition (2010)" : "500th Anniversary Edition").append(":</b> ")
     .append(EDITION.get(pw)[original ? 1 : 0]).append(' ').append(ALL_POWERS[original ? 1 : 0]);
    return b.toString();
  }

  /** The window: the edition (the game's own first), a tab per power. */
  static void show() {
    final JComboBox<String> ed = new JComboBox<>(Setup.EDITIONS);
    ed.setSelectedIndex(Cards.originalEdition() ? 1 : 0);
    final JTabbedPane tabs = new JTabbedPane();
    final Runnable fill = () -> {
      final boolean original = ed.getSelectedIndex() == 1;
      final int was = tabs.getSelectedIndex();
      tabs.removeAll();
      for (String pw : Walkthroughs.POWERS) {
        final JLabel t = new JLabel("<html><body style='width:400px'>" + text(pw, original) + "</body></html>");
        t.setVerticalAlignment(JLabel.TOP);
        t.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        final JScrollPane sp = new JScrollPane(t);
        sp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        tabs.addTab(pw, HandBar.keyIcon(pw, 18), sp);
      }
      if (was >= 0 && was < tabs.getTabCount()) tabs.setSelectedIndex(was);
    };
    ed.addActionListener(e -> fill.run());
    fill.run();
    final JPanel top = new JPanel(new BorderLayout(6, 0));
    top.setBorder(BorderFactory.createEmptyBorder(6, 8, 0, 8));
    top.add(new JLabel("Edition"), BorderLayout.WEST);
    top.add(ed, BorderLayout.CENTER);
    final JDialog d = new JDialog(GameModule.getGameModule().getPlayerWindow(), "Here I Stand: strategy by power", false);
    d.getContentPane().add(top, BorderLayout.NORTH);
    d.getContentPane().add(tabs, BorderLayout.CENTER);
    final JLabel credit = new JLabel("<html><body style='width:440px'><i>" + Walkthroughs.CREDIT + "</i></body></html>");
    credit.setBorder(BorderFactory.createEmptyBorder(4, 8, 6, 8));
    d.getContentPane().add(credit, BorderLayout.SOUTH);
    d.setSize(560, 600);
    d.setLocationRelativeTo(GameModule.getGameModule().getPlayerWindow());
    d.setVisible(true);
  }
}
