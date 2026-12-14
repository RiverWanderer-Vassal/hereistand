// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.KeyEvent;
import java.util.HashMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

/** A private talk with a Claude bot (Talks), on this computer only: the talk, an offer to agree to, and a line to type. */
final class TalkWindow {
  private TalkWindow() { }

  private static final Map<String, JDialog> OPEN = new HashMap<>();

  static void open(Talks.Convo c) {
    final String key = c.bot + "|" + c.person;
    final JDialog old = OPEN.get(key);
    if (old != null && old.isDisplayable()) { old.toFront(); return; }
    final JDialog d = new JDialog(GameModule.getGameModule().getPlayerWindow(),
      "Private talk: " + c.person + " with " + Data.the(c.bot) + " (" + Claude.MODEL_NAMES.getOrDefault(Claude.model(), Claude.model()) + ")", false);
    OPEN.put(key, d);
    final JTextArea talk = area(false);
    for (String[] t : c.turns) talk.append(line(c, t));
    if (c.turns.isEmpty()) talk.append("Only you and " + Data.the(c.bot) + " see this talk (9.1). Deals agreed here are still announced and"
      + " confirmed in the Negotiation Segment; promises bind nobody.\n\n");
    final JTextArea in = area(true);
    in.setRows(3);
    final JButton send = new JButton("Send");
    final JLabel offer = new JLabel();
    final JButton agree = new JButton("Agree to this offer");
    final JLabel spend = new JLabel();
    final JPanel offerRow = new JPanel(new BorderLayout(8, 0));
    offerRow.add(offer, BorderLayout.CENTER);
    offerRow.add(agree, BorderLayout.EAST);
    final Runnable refresh = () -> {
      offerRow.setVisible(c.offer != null);
      if (c.offer != null) {
        final String p = Talks.proposer(c.bot, c.person);
        offer.setText("<html><body style='width:340px'><b>Offer:</b> " + Deals.describe(p, p.equals(c.bot) ? c.person : c.bot, c.offer) + "</body></html>");
      }
      spend.setText(String.format("This game: $%.2f spent on Claude, cap $%.2f", Talks.spent(), Claude.cap()));
    };
    final Runnable go = () -> {
      final String text = in.getText().trim();
      if (text.isEmpty() || !send.isEnabled()) return;
      in.setText("");
      send.setEnabled(false);
      talk.append("You: " + text + "\n\n");
      talk.append(Data.The(c.bot) + " is thinking...\n");
      final Thread th = new Thread(() -> {
        Talks.Reply r;
        try { r = Talks.say(c, text); }
        catch (RuntimeException ex) { r = new Talks.Reply(); r.error = "Error: " + ex; }
        final Talks.Reply fr = r;
        SwingUtilities.invokeLater(() -> {
          final String all = talk.getText();
          final int cut = all.lastIndexOf(Data.The(c.bot) + " is thinking...\n");
          if (cut >= 0) talk.setText(all.substring(0, cut));
          if (!fr.error.isEmpty()) talk.append("(" + fr.error + ")\n\n");
          else {
            talk.append(Data.The(c.bot) + ": " + fr.text + "\n");
            if ("accept".equals(fr.action)) {
              final String p = Talks.proposer(c.bot, c.person);
              talk.append("(Agreed: " + Deals.describe(p, p.equals(c.bot) ? c.person : c.bot, fr.items) + ". " + p + " announces it on its turn.)\n");
            }
            talk.append("\n");
          }
          Talks.send(fr.cmd);
          send.setEnabled(true);
          refresh.run();
          talk.setCaretPosition(talk.getDocument().getLength());
        });
      }, "his-talk");
      th.setDaemon(true);
      th.start();
    };
    send.addActionListener(e -> go.run());
    in.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "send");
    in.getActionMap().put("send", new javax.swing.AbstractAction() {
      @Override public void actionPerformed(java.awt.event.ActionEvent e) { go.run(); }
    });
    agree.addActionListener(e -> {
      final String p = Talks.proposer(c.bot, c.person);
      final String what = c.offer == null ? "" : Deals.describe(p, p.equals(c.bot) ? c.person : c.bot, c.offer);
      Talks.send(Talks.acceptOffer(c));
      talk.append("(You agree: " + what + ". " + p + " announces it on its turn.)\n\n");
      refresh.run();
    });
    final JPanel bottom = new JPanel(new BorderLayout(6, 6));
    bottom.add(offerRow, BorderLayout.NORTH);
    bottom.add(new JScrollPane(in), BorderLayout.CENTER);
    bottom.add(send, BorderLayout.EAST);
    bottom.add(spend, BorderLayout.SOUTH);
    final JPanel root = new JPanel(new BorderLayout(6, 6));
    root.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
    final JScrollPane sp = new JScrollPane(talk);
    sp.setPreferredSize(new Dimension(480, 360));
    root.add(sp, BorderLayout.CENTER);
    root.add(bottom, BorderLayout.SOUTH);
    d.setContentPane(root);
    refresh.run();
    d.pack();
    d.setLocationRelativeTo(GameModule.getGameModule().getPlayerWindow());
    d.setVisible(true);
    in.requestFocusInWindow();
  }

  private static JTextArea area(boolean editable) {
    final JTextArea a = new JTextArea();
    a.setLineWrap(true);       // wrap, never cut (core-rules)
    a.setWrapStyleWord(true);
    a.setEditable(editable);
    return a;
  }

  /** A stored turn as the window shows it: the person's words, or the bot's reply out of its JSON. */
  private static String line(Talks.Convo c, String[] t) {
    if ("user".equals(t[0])) {
      final int i = t[1].indexOf(" player says: ");
      return i < 0 ? "" : "You: " + t[1].substring(i + 14) + "\n\n";
    }
    try {
      final Object o = vbase.pending.Json.parse(t[1]);
      return Data.The(c.bot) + ": " + ((Map<?, ?>) o).get("reply") + "\n\n";
    }
    catch (RuntimeException e) { return ""; }
  }
}
