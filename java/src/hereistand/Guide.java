// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.command.Command;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.Timer;

/**
 * The turn guide in the toolbar: where the game stands (turn, phase, whose impulse) and a menu of the steps the rules
 * allow now (Engine.act). A refused step says why in the chat, as a line only this player sees. It reads the game
 * twice a second, so it follows the other players' steps too.
 */
final class Guide {
  private Guide() { }

  private static JLabel label;
  private static JButton button;
  private static javax.swing.JComponent undo;
  private static Timer timer;
  private static javax.swing.JPanel row;
  private static JButton sail;   // the Naval Move's own button while moves are declared (Mark, 2026-12-13)
  private static javax.swing.Popup hint;
  private static Timer hintTimer;
  private static final String HOT = "<html><center><b><font color='#0b7a0b'>Turn \u25BE<br>\u25B6 finish the phase</font></b></center></html>";

  /** The status and action row under the toolbar (in the player window's control panel, at its top). */
  static javax.swing.JPanel statusRow() { return row; }

  private static java.awt.Container row() {
    final GameModule gm = GameModule.getGameModule();
    final VASSAL.launch.PlayerWindow w = gm.getPlayerWindow();
    if (w == null || w.getControlPanel() == null) return gm.getToolBar();
    row = new javax.swing.JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, HandBar.GAP, 3));
    row.setBorder(javax.swing.BorderFactory.createMatteBorder(0, 0, 1, 0, java.awt.Color.LIGHT_GRAY));
    w.getControlPanel().add(row, java.awt.BorderLayout.NORTH);
    w.getControlPanel().revalidate();
    return row;
  }

  /** A passing note for this player by the mouse pointer (by the piece or space just clicked), gone after 5 seconds or
   *  the next note; never in the log (Fable review U6, U7; Mark: prompts by the piece, not in the top bar). */
  static void hint(String text) {
    final java.awt.Window w = GameModule.getGameModule().getPlayerWindow();
    final java.awt.PointerInfo pi = java.awt.MouseInfo.getPointerInfo();
    if (w == null || !w.isShowing() || pi == null || java.awt.GraphicsEnvironment.isHeadless()) { GameModule.getGameModule().warn(text); return; }
    if (hint != null) hint.hide();
    if (hintTimer != null) hintTimer.stop();
    final JLabel l = new JLabel("<html><body style='width:260px'>" + text.replace("&", "&amp;").replace("<", "&lt;") + "</body></html>");
    l.setOpaque(true);
    l.setBackground(new java.awt.Color(0xFFF8D6));
    l.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(0x8A6D1F)),
                                                               javax.swing.BorderFactory.createEmptyBorder(3, 6, 3, 6)));
    final java.awt.Point at = pi.getLocation();
    hint = javax.swing.PopupFactory.getSharedInstance().getPopup(w, l, at.x + 14, at.y + 14);
    hint.show();
    hintTimer = new Timer(5000, e -> { if (hint != null) { hint.hide(); hint = null; } });
    hintTimer.setRepeats(false);
    hintTimer.start();
  }

  static void install() {
    if (label != null) return;
    label = new JLabel(" ");
    button = new JButton("Turn ▾");
    button.setToolTipText("The sequence of play: next phase, end the impulse, pass (PAC-2)");
    button.addActionListener(e -> menu().show(button, 0, button.getHeight()));
    // one width for both faces of the button, so nothing after it moves when it turns hot (Mark, 2026-12-12)
    button.setText(HOT);
    button.setMargin(new java.awt.Insets(2, 6, 2, 6));
    final int w = button.getPreferredSize().width;
    button.setText("Turn \u25BE");
    button.putClientProperty("his.fixedWidth", Math.max(w, button.getPreferredSize().width));
    undo = Steps.install();   // Undo and Redo (core-rules "Undo and Redo")
    // undo, redo, the Turn menu and the status on a row of their own under the toolbar, as in the C&C UE modules
    // (Mark, 2026-12-12: the toolbar must fit one row on a 13" laptop); the toolbar itself if there is no player window
    final java.awt.Container host = row();
    host.add(undo);
    host.add(button);
    host.add(label);
    sail = new JButton();
    sail.setVisible(false);
    sail.addActionListener(e -> run("naval", "go"));
    host.add(sail);
    label.setFont(label.getFont().deriveFont(java.awt.Font.BOLD, label.getFont().getSize2D() + 2f));
    VictoryRecord.install();   // the Victory Record Sheet, filled in by the rules (Mark, 2026-12-12)
    HandBar.install();   // the hand buttons, with counts and the pass mark (Mark, 2026-12-12)
    if (!Boolean.getBoolean("vbase.test") && !Boolean.getBoolean("vmcore.test")) javax.swing.SwingUtilities.invokeLater(MapButtons::install);   // the map's own buttons, as Waterloo 200
    timer = new Timer(500, e -> refresh());
    timer.start();
  }

  static void uninstall() {
    if (label == null) return;
    timer.stop();
    Prompt.dispose();
    final java.awt.Container host = undo.getParent();
    if (host != null) { host.remove(undo); host.remove(button); host.remove(label); if (sail != null) host.remove(sail); }
    sail = null;
    if (hintTimer != null) hintTimer.stop();
    if (hint != null) { hint.hide(); hint = null; }
    Steps.uninstall();
    if (row != null && row.getParent() != null) { final java.awt.Container p = row.getParent(); p.remove(row); p.revalidate(); }
    row = null;
    HandBar.uninstall();
    MapButtons.uninstall();
    VictoryRecord.uninstall();
    label = null;
  }

  static void refresh() {
    if (label == null) return;
    final boolean on = GameModule.getGameModule().getGameState().isGameStarted();
    String s = on ? Engine.status() : " ";
    if (on) {
      try { final String w = waitingOn(); if (!w.isEmpty()) s += " · " + w; }
      catch (RuntimeException e) { /* the label must never stop the turn guide */ }
    }
    final String ls = "<html>" + esc(s) + "</html>";
    if (!ls.equals(label.getText())) { label.setText(ls); label.setToolTipText(s.trim().isEmpty() ? null : s); }
    final boolean h = on && hot && !"Over".equals(Engine.phase());
    final String bt = h ? HOT : "Turn \u25BE";
    if (!bt.equals(button.getText())) {
      button.setText(bt);
      HandBar.standardise();   // its width follows the text, at the toolbar's one height
      button.setToolTipText(h ? "Nothing more to do in this phase: open the menu and finish it." : "The sequence of play: next phase, end the impulse, pass (PAC-2)");
    }
    try { sailRefresh(on); }
    catch (RuntimeException e) { /* the button must never stop the turn guide */ }
    try { VictoryRecord.refresh(); }
    catch (RuntimeException e) { /* the record must never stop the turn guide */ }
    try { HandBar.refresh(); }
    catch (RuntimeException e) { /* the hand buttons must never stop the turn guide */ }
    try { Prompt.refresh(); }
    catch (RuntimeException e) { /* the prompt must never stop the turn guide */ }
    try { MoveTool.springPreview(); }
    catch (RuntimeException e) { /* the lights must never stop the turn guide */ }
  }

  /** One fixed place to end a Naval Move: shown while the person declares moves, greyed until one is declared. */
  private static void sailRefresh(boolean on) {
    if (sail == null) return;
    final String[] p = on ? Naval.pending() : null;
    final boolean show = p != null && "declare".equals(p[0]) && Engine.mayAct(p[1]) && !Bot.plays(p[1]);
    if (!show) { if (sail.isVisible()) { sail.setVisible(false); sail.getParent().revalidate(); } return; }
    final int n = Naval.declared().size();
    final String t = n == 0 ? "<html><b>\u2693 Naval move:</b> drag ships, or click a port or sea zone</html>"
                            : "<html><b><font color='#0b4f9c'>\u2693 Make the naval move" + (n > 1 ? "s (" + n + " declared)" : " (1 declared)") + "</font></b></html>";
    if (!t.equals(sail.getText())) {
      sail.setText(t);
      sail.setEnabled(n > 0);
      sail.setToolTipText(n == 0 ? "Declare each move first (16.1); declaring the last unit that can move makes the moves at once."
                                 : "All declared moves are made together; interceptions follow (16.1).");
    }
    if (!sail.isVisible()) { sail.setVisible(true); sail.getParent().revalidate(); }
  }

  private static String waitKey = "", waitText = "";
  /** Nothing is pending in this phase and the rules let it end: the Turn button shows it (Mark, 2026-12-11). */
  private static boolean hot;

  /** Every property a waiting step lives in: when one changes, who is waited on and the "Your choice" window are worked
   *  out again. (The piracy award, the New World choice, the Diplomatic deck's steps and the rest were missing: a step
   *  kept only in one of those never opened the window.) */
  static final String[] STEP_PROPS = {"Turn", "Phase", "Impulse", "EventStep", "Land", "Window", "Respond", "Attempts", "DSeg", "DTurn",
    "Sue", "Intervene", "Deployed", "DealDraft", "Deals", "CP", "Played", "Bots", "Diplo", "WormsDone", "Passes", "Artillery", "ThesesPlayed",
    "WinterDone", "Mode", "Naval", "Piracy", "NWChoice", "Invade", "DiploStep", "Peace", "Garrison", "Janissaries", "Rowers", "RowersRoll",
    "DebateWait", "MinorWar", "TalkOpen"};
  /** Steps open at any time: they never mean the game waits on that power. */
  static final java.util.Set<String> ANY_TIME = java.util.Set.of("halley", "bonus");

  /** Who the game waits on now: "waiting for you", "waiting for the Hapsburg bot"... (Mark's game, 2026-12-10: a stalled
   *  bot was not visible). Each power's choices are worked out only when the game state changes. */
  static String waitingOn() {
    if ("Over".equals(Engine.phase()) || Engine.prop("ScenarioKey").isEmpty()) { hot = false; return ""; }
    final StringBuilder k = new StringBuilder();
    for (String p : STEP_PROPS) k.append(Engine.prop(p)).append('|');
    k.append(Engine.mySide());
    if (k.toString().equals(waitKey)) return waitText;
    waitKey = k.toString();
    final String me = Engine.mySide();
    final java.util.List<String> who = new java.util.ArrayList<>();
    for (String p : Engine.players()) {
      // steps open at any time (Halley's Comet, committing a debater) don't mean the game waits on that power
      if (Bot.options(p).stream().allMatch(o -> ANY_TIME.contains(o[2]))) continue;
      who.add(Engine.powersOf(me).contains(p) ? (Engine.powersOf(me).size() > 1 ? "you (" + p + ")" : "you") : Bot.plays(p) ? Data.the(p) + " bot" : Data.the(p));
    }
    waitText = who.isEmpty() ? "" : "waiting for " + String.join(", ", who);
    hot = who.isEmpty() && Engine.nextBlock().isEmpty();
    return waitText;
  }

  /** The Turn menu, "Finish this phase" shown as the state of the phase calls for. */
  static JPopupMenu menu() { return menu(true); }

  /** withFinish false: the options for a bot or the prompt, which leave "next" out (the timer asks them off the event
   *  thread too, so this is an argument, not a shared flag). */
  private static JPopupMenu menu(boolean withFinish) {
    Data.load();
    final JPopupMenu m = new JPopupMenu();
    final String ph = Engine.phase();
    final String[] p = Religion.pending();
    final boolean religionMine = p != null && Engine.mayAct("Flip".equals(p[0]) ? ("Protestant".equals(p[3]) ? "Protestant" : "Papacy") : Bonus.actor());
    if (p != null && "Flip".equals(p[0]) && religionMine) {
      m.add(bySpace((p.length > 4 ? ("circle".equals(p[4]) ? "Secret Protestant Circle" : "Debate") : "Diet of Worms") + ": choose a space to make " + p[3],
                    new java.util.ArrayList<>(Religion.targets()), s -> item(s.name, "flip", s.name)));
    }
    else if (p != null && religionMine) {
      m.add(bySpace(p[0] + " attempt: choose the space", new java.util.ArrayList<>(Religion.targets()),
                    s -> item(Religion.describe(s), "attempt", s.name)));
    }
    if ("Diet of Worms".equals(ph) && !"true".equals(Engine.prop("WormsDone"))) {
      for (String pw : Worms.POWERS) {
        if (!Worms.chosen(pw).isEmpty() || (Engine.twoPlayer() && "Hapsburg".equals(pw)) || !Engine.mayAct(pw)) continue;
        final javax.swing.JMenu cards = new javax.swing.JMenu("Diet of Worms: " + Data.the(pw) + " commits a card");
        for (VASSAL.counters.GamePiece c : Worms.choices(pw)) {
          final String n = Engine.name(c);
          cards.add(item(n + " (" + Worms.cp(c) + " CP)", "worms", pw, n));
        }
        m.add(cards);
      }
    }
    final String[] land = Land.pending();
    if (land != null) {
      switch (land[0]) {
        case "intercept": {
          final java.util.List<String> can = Land.interceptors();
          if (!can.isEmpty() && Engine.mayAct(can.get(0).split("@")[0])) {
            final String who = can.get(0).split("@")[0];
            final javax.swing.JMenu i = new javax.swing.JMenu(Data.The(who) + " may intercept into " + land[3]);
            final java.util.List<VASSAL.counters.GamePiece> movers = Land.byIds(land[4]);
            for (String k : can) if (k.startsWith(who + "@")) {
              // odds on the prompt (U4): 9 or more on 2 dice plus the bonus (13.2), and the battle that follows (14)
              final java.util.List<VASSAL.counters.GamePiece> f = Land.formation(Land.army(Data.SPACES.get(k.split("@")[1]), who, false));
              final int bonus = Land.bestBattle(f) + ("Ottoman".equals(who) && Land.cavalry(f) ? 1 : 0) - (!"Ottoman".equals(who) && Land.cavalry(movers) ? 1 : 0);
              i.add(item("Intercept from " + k.split("@")[1] + " with " + Land.names(f) + ": " + Land.chance9(bonus) + "% to succeed; then "
                + Land.interceptOdds(who, f, land[1], movers, Data.SPACES.get(land[3])), "intercept", k.split("@")[1]));
            }
            i.add(item("Don't intercept", "intercept", "none"));
            m.add(i);
          }
          break;
        }
        case "avoid": {
          if (!Engine.mayAct(land[5]) || Combat.window() != null) break;
          final Data.Space at = Data.SPACES.get(land[3]);
          final javax.swing.JMenu a = new javax.swing.JMenu(Data.The(land[5]) + " in " + land[3] + ": avoid battle, withdraw or fight");
          {   // the odds of the battle if they stay (U4)
            final javax.swing.JMenuItem odds = new javax.swing.JMenuItem("If you fight: " + Land.battleOdds(land[1], Land.byIds(land[4]), land[5], Land.army(at, land[5], false)));
            odds.setEnabled(false);
            a.add(odds);
          }
          for (Data.Space s : Land.avoidSpaces(land[5], at, Data.SPACES.get(land[2]))) a.add(item("Avoid battle into " + s.name, "avoid", s.name));
          if (Land.canWithdraw(land[5], at)) a.add(item("Withdraw into the fortifications", "withdraw"));
          a.add(item("Fight", "fight"));
          m.add(a);
          break;
        }
        case "retreat": {
          if (!Engine.mayAct(land[1])) break;
          final javax.swing.JMenu r = new javax.swing.JMenu(Data.The(land[1]) + " retreats from " + land[2]);
          if (land.length > 5 && "W".equals(land[5])) {
            // 14.1: up to 4 units and any army leaders may withdraw into the fortifications first
            final int most = Math.min(4, Land.units(Land.byIds(land[4])));
            for (int k = most; k >= 0; k--) r.add(item("Withdraw " + (k == 0 ? "only the leaders" : k + " unit" + (k > 1 ? "s" : "") + " and the leaders")
              + " into the fortifications of " + land[2] + (Land.units(Land.byIds(land[4])) > k ? ", the rest retreat" : ""), "retreat", "inside", String.valueOf(k)));
            r.add(new javax.swing.JMenuItem("Or no one withdraws; all retreat to:")).setEnabled(false);
          }
          for (Data.Space s : Land.retreatSpaces(land[1], Data.SPACES.get(land[2]), Data.SPACES.get(land[3]), false)) r.add(item(s.name, "retreat", s.name));
          m.add(r);
          break;
        }
        case "losses": {
          if (!Engine.mayAct(land[1])) break;
          final javax.swing.JMenu l = new javax.swing.JMenu(Land.lossTitle());
          for (String[] f : Land.lossChoices()) l.add(item(f[0], f[1], java.util.Arrays.copyOfRange(f, 2, f.length)));
          m.add(l);
          break;
        }
        default: break;
      }
    }
    final java.util.List<String> offers = Bonus.offers(Bonus.actor());
    if (!offers.isEmpty() && Engine.mayAct(Bonus.actor())) {
      final javax.swing.JMenu b = new javax.swing.JMenu("Commit a debater for his bonus");
      for (String n : offers) b.add(item(n + ": " + Data.DEBATERS.get(n).bonus, "bonus", n));
      m.add(b);
    }
    if (Response.window() != null) {
      final javax.swing.JMenu rm = new javax.swing.JMenu(Response.title());
      Response.menu(rm, f -> item(f[0], f[1], java.util.Arrays.copyOfRange(f, 2, f.length)));
      if (rm.getItemCount() > 0) m.add(rm);
    }
    if (!Engine.prop("Artillery").isEmpty()) {
      final String[] af = Engine.prop("Artillery").split("\\|");
      if (Engine.mayAct(af[4])) {
        final javax.swing.JMenu am = new javax.swing.JMenu(af[4] + ": Siege Artillery for " + af[0] + " at " + af[1] + "?");
        am.add(item("Play Siege Artillery", "artillery", "play"));
        am.add(item("Don't", "artillery", "pass"));
        m.add(am);
      }
    }
    if ("Action".equals(ph) && Response.window() == null) {
      for (String hp : Engine.players()) {
        if (Response.held(hp, 38) == null || !Engine.mayAct(hp)) continue;
        final javax.swing.JMenu hm = new javax.swing.JMenu(hp + ": play Halley's Comet");
        for (String o : Engine.players()) {
          if (!o.equals(hp) && !DiploEvents.mainHand(o).isEmpty()) hm.add(item(o + " discards a card at random", "halley", "discard", o));
          // "any power" (card 38) includes the player's own, but nobody skips their own impulse: not offered (Mark,
          // 2026-12-16; Engine.act still takes it)
          if (!o.equals(hp) && !Engine.samePlayer(o, hp)) hm.add(item(o + " skips its next impulse", "halley", "skip", o));
        }
        m.add(hm);
      }
    }
    if (Combat.window() != null) {
      final javax.swing.JMenu cm = new javax.swing.JMenu(Combat.guideTitle());
      Combat.menu(cm, f -> item(f[0], f[1], java.util.Arrays.copyOfRange(f, 2, f.length)));
      if (cm.getItemCount() > 0) m.add(cm);
    }
    if (Naval.pending() != null) {
      final javax.swing.JMenu nm = new javax.swing.JMenu(Naval.title());
      Naval.menu(nm, f -> item(f[0], f[1], java.util.Arrays.copyOfRange(f, 2, f.length)));
      if (nm.getItemCount() > 0) m.add(nm);
    }
    if (DiploEvents.step() != null && Engine.mayAct(DiploEvents.step()[1])) {
      final javax.swing.JMenu de = new javax.swing.JMenu(DiploEvents.title());
      DiploEvents.menu(de, f -> item(f[0], f[1], java.util.Arrays.copyOfRange(f, 2, f.length)));
      m.add(regroup(de));
    }
    if (Events.step() != null && Engine.mayAct(Events.step()[1])) {
      final javax.swing.JMenu ev = new javax.swing.JMenu(Events.title());
      for (String[] f : Events.choices()) ev.add(item(f[0], f[1], java.util.Arrays.copyOfRange(f, 2, f.length)));
      m.add(regroup(ev));
    }
    if (!Minor.minorWarChoices().isEmpty()) {
      final String[] mw = Engine.prop("MinorWar").split("\\|");
      final javax.swing.JMenu wm = new javax.swing.JMenu(mw[2].split(",")[0] + ": war on " + Data.the(mw[1]) + " after " + mw[0] + "'s activation? (22.2)");
      for (String[] f : Minor.minorWarChoices()) wm.add(item(f[0], f[1], java.util.Arrays.copyOfRange(f, 2, f.length)));
      m.add(wm);
    }
    final String[] gp = Combat.garrisonPending();
    if (gp != null && Engine.mayAct(gp[1])) {
      final javax.swing.JMenu gm = new javax.swing.JMenu(gp[1] + ": the garrison of " + gp[2] + " joins the relief battle? (15.2)");
      gm.add(item("The garrison joins the battle", "garrison", "join"));
      gm.add(item("The garrison stays inside", "garrison", "keep"));
      m.add(gm);
    }
    if (Combat.janissaryPending() != null && Engine.mayAct("Ottoman")) {
      final javax.swing.JMenu jm = new javax.swing.JMenu("Ottoman: play Janissaries after the rolls? (card 1)");
      jm.add(item("Play Janissaries: " + ("field".equals(Combat.janissaryPending()[0]) ? "5" : "4") + " more dice", "janissaries", "play"));
      jm.add(item("Don't", "janissaries", "pass"));
      m.add(jm);
    }
    final String[] rw = Combat.rowersPending();
    if (rw != null && Engine.mayAct(rw[7])) {
      final javax.swing.JMenu rm2 = new javax.swing.JMenu(rw[7] + ": play Professional Rowers in " + rw[2] + "? (card 34)");
      rm2.add(item("3 more dice for " + rw[0] + " (attacker)", "rowers", "A"));
      rm2.add(item("3 more dice for " + rw[1] + " (defender)", "rowers", "D"));
      rm2.add(item("Don't", "rowers", "pass"));
      m.add(rm2);
    }
    final String[] rr = Naval.rollPending();
    if (rr != null && Engine.mayAct(rr[5])) {
      final String what = "intercept".equals(rr[0]) ? "interception" : "avoid battle";
      final javax.swing.JMenu rm3 = new javax.swing.JMenu(rr[5] + ": Professional Rowers on " + Data.the(rr[1]) + "'s " + what + " roll of " + rr[4] + "? (card 34)");
      rm3.add(item("Add 2 (" + (Integer.parseInt(rr[4]) + 2 >= 9 ? "succeeds" : "fails") + ")", "rowers", "+2"));
      rm3.add(item("Take 2 (" + (Integer.parseInt(rr[4]) - 2 >= 9 ? "succeeds" : "fails") + ")", "rowers", "-2"));
      rm3.add(item("Don't (" + (Integer.parseInt(rr[4]) >= 9 ? "succeeds" : "fails") + ")", "rowers", "pass"));
      m.add(rm3);
    }
    final String[] nw = NewWorld.choice();
    if (nw != null && Engine.mayAct(nw[0])) {
      final javax.swing.JMenu xm = new javax.swing.JMenu(nw[0] + ": " + nw[1] + " rolled 10 or more (20.2)");
      for (String[] o : NewWorld.options(nw[0], nw[1], nw[2])) xm.add(item(o[0], "newworld", o[1]));
      m.add(xm);
    }
    if (Piracy.pending() != null && Engine.mayAct(Piracy.pending()[0])) {
      final javax.swing.JMenu pm = new javax.swing.JMenu(Piracy.pending()[0] + ": award a piracy hit (" + Piracy.pending()[2] + " left)");
      for (String[] f : Piracy.choices()) pm.add(item(f[0], "piracy", java.util.Arrays.copyOfRange(f, 1, f.length)));
      m.add(pm);
    }
    if (!Segments.on() && !Engine.prop("Intervene").isEmpty()) {
      final javax.swing.JMenu im = new javax.swing.JMenu(Segments.title());
      Segments.menu(im, f -> item(f[0], f[1], java.util.Arrays.copyOfRange(f, 2, f.length)));
      if (im.getItemCount() > 0) m.add(im);
    }
    if (Segments.on() && !Segments.seg().isEmpty()) {
      final javax.swing.JMenu dm = new javax.swing.JMenu(Segments.title());
      Segments.menu(dm, f -> item(f[0], f[1], java.util.Arrays.copyOfRange(f, 2, f.length)));
      if (dm.getItemCount() > 0) m.add(dm);
    }
    final String[] pc = Peace.pending();
    if (pc != null && Engine.mayAct("Papacy")) {
      final javax.swing.JMenu pm = new javax.swing.JMenu("Papacy: peace with " + pc[1]);
      if ("lose".equals(pc[0])) {
        for (String u : Peace.papalUnits()) pm.add(item("Remove 1 " + u.split("\\|")[1] + " in " + u.split("\\|")[0], "peace", "lose", u.split("\\|")[0], u.split("\\|")[1]));
      }
      else {
        for (Data.Space s : Peace.homes(pc[1])) pm.add(item("Regain " + s.name + ("bull".equals(pc[0]) ? "" : " (+1 VP to the Protestant)"), "peace", "reclaim", s.name));
        pm.add("bull".equals(pc[0]) ? item("Draw 1 card instead", "peace", "draw") : item("Regain no more", "peace", "done"));
      }
      m.add(pm);
    }
    else if (pc == null && Peace.block().isEmpty() && !Peace.foes().isEmpty() && Engine.mayAct("Papacy")) {
      final javax.swing.JMenu pm = new javax.swing.JMenu("Papacy: end a war (before the Diplomatic cards)");
      for (String f : Peace.foes()) {
        pm.add(item("Sue for peace with " + f, "peace", "sue", f));
        if (Peace.bullBlock(f).isEmpty()) pm.add(item("Papal Bull: excommunicate " + Engine.ruler(f).name, "peace", "bull", f));
      }
      m.add(pm);
    }
    final String[] inv = Diplo.invasion();
    if (inv != null && Engine.mayAct(inv[2])) {
      if ("place".equals(inv[0])) {
        final javax.swing.JMenu iv = new javax.swing.JMenu(inv[2] + ": place the " + Diplo.adj(inv[1]) + " invasion force (" + inv[8] + ")");
        for (Data.Space s : Diplo.invasionSpaces()) iv.add(item(s.name, "invade", s.name));
        m.add(regroup(iv));
      }
      else {
        final javax.swing.JMenu iv = new javax.swing.JMenu(inv[2] + ": a " + Diplo.adj(inv[1]) + " squadron or 2 more mercenaries (" + inv[8] + ")");
        for (Data.Space s : Diplo.homePorts()) iv.add(item("1 squadron in " + s.name, "invade", "port", s.name));
        iv.add(item("2 more mercenaries in " + inv[9], "invade", "mercenaries"));
        m.add(regroup(iv));
      }
    }
    if (Diplo.due() && !Diplo.next().isEmpty() && Engine.mayAct(Diplo.next())) {
      final javax.swing.JMenu d = new javax.swing.JMenu(Diplo.next() + ": play a Diplomatic card");
      for (VASSAL.counters.GamePiece c : Diplo.cards(Diplo.next())) d.add(item(Engine.name(c), "diplo", Engine.name(c)));
      m.add(d);
    }
    for (String[] f : Winter.choices()) m.add(item(f[0], f[1], java.util.Arrays.copyOfRange(f, 2, f.length)));   // 19.3
    if (!Spring.choices().isEmpty()) {
      final javax.swing.JMenu sd = new javax.swing.JMenu(Spring.title());
      // by capital, then the destinations (split by language zone when long)
      final java.util.Map<String, java.util.List<String[]>> byCap = new java.util.LinkedHashMap<>();
      for (String[] f : Spring.choices()) {
        if (f.length < 5) { sd.add(item(f[0], f[1], java.util.Arrays.copyOfRange(f, 2, f.length))); continue; }
        byCap.computeIfAbsent(f[2], k -> new java.util.ArrayList<>()).add(f);
      }
      for (java.util.Map.Entry<String, java.util.List<String[]>> e : byCap.entrySet()) {
        final java.util.Map<Data.Space, String[]> to = new java.util.LinkedHashMap<>();
        for (String[] f : e.getValue()) if (Data.SPACES.containsKey(f[3])) to.put(Data.SPACES.get(f[3]), f);
        final String units = e.getValue().get(0)[0].replaceFirst("^from .*? to .*?: ", "");
        // nearest the enemy first (Mark, 2026-12-12; Spring.nearestEnemyFirst)
        sd.add(bySpaceInOrder("From " + e.getKey() + " (" + units + ")", new java.util.ArrayList<>(to.keySet()),
                       x -> { final String[] f = to.get(x); return item("to " + x.name, f[1], java.util.Arrays.copyOfRange(f, 2, f.length)); }));
      }
      m.add(sd);
    }
    if ("Luther".equals(ph) && !"true".equals(Engine.prop("ThesesPlayed")) && Engine.mayAct("Protestant")) m.add(item("Play Luther's 95 Theses", "theses"));
    if (Debate.waiting() != null && Engine.mayAct("Protestant")) {
      final String[] w = Debate.waiting();
      final VASSAL.counters.GamePiece prot = Debate.named("Papacy".equals(w[0]) ? w[4] : w[3]);
      final java.util.List<String> keys = Debate.subs(prot, w[1], Integer.parseInt(w[2])), labels = Debate.subLabels(prot, w[1], Integer.parseInt(w[2]));
      for (int i = 0; i < keys.size(); i++) m.add(item("Protestant: " + labels.get(i), "debatesub", keys.get(i)));
      m.add(item("Protestant: keep " + w["Papacy".equals(w[0]) ? 4 : 3] + " in round " + w[2], "debatesub", "none"));
    }
    if ("Action".equals(ph) && WorldEvents.raid() && Engine.mayAct("France") && Events.step() == null && Land.state().isEmpty()) {
      m.add(item("France: end the Scots Raid (" + Actions.cp() + " CP left are lost)", "raid", "done"));
    }
    // the impulse's own steps wait while a move, battle, naval move, Combat card or Response window is under way: the
    // rules code refuses them then (Engine.endImpulse, Actions.spend), so they are not offered
    final boolean busy = !Land.state().isEmpty() || Naval.pending() != null || Combat.window() != null || Response.window() != null
                         || Events.step() != null || DiploEvents.step() != null || Combat.janissaryPending() != null || Combat.garrisonPending() != null
                         || Combat.rowersPending() != null || Naval.rollPending() != null || !Engine.prop("Artillery").isEmpty();
    if ("Action".equals(ph) && Engine.mayAct(Actions.active()) && !busy) {
      final String pw = Actions.active();
      if (Actions.played().isEmpty()) {
        final javax.swing.JMenu ev = new javax.swing.JMenu(pw + ": play a card as an event");
        final java.util.List<String> notNow = new java.util.ArrayList<>();
        NOT_NOW.put(pw, notNow);
        for (VASSAL.counters.GamePiece c : Actions.eventCards(pw)) {
          // a card whose event can't happen now is shown greyed, with the reason on hover (the same test as Actions.playEvent)
          final int num = Engine.cardNumber(c);
          final String why = !Engine.enforced() ? "" : num == 102 || num == 109 ? Engine.name(c) + " is played as an event only in the Spring Deployment Phase (6.1)."
                             : Events.block(num, pw);
          final Data.Card dc = Data.CARDS.get(Engine.name(c));
          final boolean mand = dc != null && "Mandatory".equals(dc.type());   // event first, then 2 CP (6.1)
          if (num == 3 && !Engine.twoPlayer()) {
            // Six Wives of Henry VIII is one event with two options (card 3 text, 21.3): the marriage from Turn 2 on, OR
            // war on France, the Hapsburgs or Scotland then 5 CP. Both are its event, side by side (Mark, 2026-12-16:
            // "1 event not playable now" listed it on Turn 1 while the war was open)
            final java.util.List<String> wars = new java.util.ArrayList<>();
            for (String t : new String[] {"France", "Hapsburg", "Scotland"}) {
              if (!Engine.enforced() || Segments.dowBlock(pw, t, false).isEmpty()) {
                ev.add(item(Engine.name(c) + ": war on " + t + ", then 5 CP", "sixwives", t));
                wars.add(t);
              }
            }
            final JMenuItem wed = item(Engine.name(c) + ": advance Henry's marriage" + (why.isEmpty() ? "" : " (not now)"), "event", Engine.name(c));
            if (!why.isEmpty()) { wed.setEnabled(false); wed.setToolTipText(why); }
            ev.add(wed);
            if (!why.isEmpty() && wars.isEmpty()) notNow.add(Engine.name(c) + ": " + why + " No declaration of war is open either (9.6).");
            continue;
          }
          final JMenuItem ei = item(Engine.name(c) + (mand ? " (Mandatory: event, then 2 CP)" : "") + (why.isEmpty() ? "" : " (not now)"), "event", Engine.name(c));
          if (!why.isEmpty()) { ei.setEnabled(false); ei.setToolTipText(why); notNow.add(Engine.name(c) + ": " + why); }
          ev.add(ei);
        }
        m.add(ev);
        // the events first, then the CP plays (Mark, 2026-12-10: valid event play above the CP choices)
        final javax.swing.JMenu cp = new javax.swing.JMenu(pw + ": play a card for CP");
        for (VASSAL.counters.GamePiece c : Actions.cpCards(pw)) {
          cp.add(item(Engine.name(c) + " (" + Worms.cp(c) + " CP)", "cp", Engine.name(c)));
        }
        m.add(cp);
      }
      else if (Actions.cp() > 0 && p == null) {
        final javax.swing.JMenu sp = new javax.swing.JMenu(pw + ": spend CP (" + Actions.cp() + " left)");
        for (String a : Actions.COST.keySet()) {
          final int n = Actions.costFor(a, pw);
          if (n == 0 || n > Actions.cp()) continue;
          if (WorldEvents.raid() && !WorldEvents.RAID_ACTIONS.contains(a)) continue;
          if ("true".equals(Engine.prop("BuildOnly")) && !Military.BUILDS.contains(a)) continue;   // Foreign Recruits (card 76)
          if (a.startsWith("Move formation") || "Control unfortified space".equals(a)) continue;   // their own menus
          if (NewWorld.isAction(a) && !NewWorld.block(pw, a).isEmpty()) continue;
          if ("Assault or foreign war".equals(a)) {
            final javax.swing.JMenu as = new javax.swing.JMenu(a + " (" + n + " CP)");
            for (Data.Space s : Data.SPACES.values()) if (Land.assaultBlock(Land.besieger(pw, s), s).isEmpty()) as.add(item(s.name, "spend", a, s.name));
            for (int fw : ForeignWar.active()) {
              final String t = ForeignWar.CARDS.get(fw)[0];
              if (ForeignWar.fightBlock(pw, t).isEmpty()) as.add(item("Fight foreign war: " + t, "spend", a, t));
            }
            sp.add(as);
            continue;
          }
          final String label = a + " (" + n + " CP)";
          switch (a) {
            case "Translate scripture": sp.add(zones(label, a, Actions.BIBLE_LANGUAGES)); break;
            case Piracy.ACTION: {
              final javax.swing.JMenu pm = new javax.swing.JMenu(label);
              for (String z : Data.SEAS.keySet()) for (String tg : Piracy.targets(z)) {
                if (Piracy.block(pw, z, tg).isEmpty()) pm.add(item(z + ": against the " + tg, "spend", a, z + ">" + tg));
              }
              if (pm.getItemCount() > 0) sp.add(pm);
              break;
            }
            case "Publish treatise":   // England only once Cranmer is on the map (18)
              if (!"England".equals(pw)) sp.add(zones(label, a, Actions.LANGUAGES));
              else if (Actions.treatiseBlock(pw, "English").isEmpty()) sp.add(item(label + ": English", "spend", a, "English"));
              break;
            case "Burn books": sp.add(zones(label, a, Actions.LANGUAGES)); break;
            case "Call theological debate": {
              final javax.swing.JMenu d = new javax.swing.JMenu(label);
              for (String z : Debate.ZONES) {
                if (!Debate.block(pw, z).isEmpty()) continue;
                for (String pool : Debate.defenderPools(pw, z)) {
                  d.add(item(z + " language zone, against a " + pool + " debater", "spend", a, z + "|" + pool));
                }
              }
              sp.add(d);
              break;
            }
            case "Found Jesuit university": {
              final java.util.List<Data.Space> js = new java.util.ArrayList<>();
              for (Data.Space s : Data.SPACES.values()) if (Actions.jesuitBlock(s.name).isEmpty()) js.add(s);
              sp.add(bySpace(label, js, s -> item(s.name, "spend", a, s.name)));
              break;
            }
            case "Buy mercenary": case "Raise regular troop": case "Raise cavalry (Sipahi)": case "Build naval squadron": case "Build corsair": {
              final java.util.List<Data.Space> bs = new java.util.ArrayList<>(Military.buildSpaces(pw, a));
              final javax.swing.JMenu bm = bySpace(label, bs, s -> {
                final String who = Military.builder(pw, a, s);   // a minor ally's unit in its home space (22.3)
                return item(who.equals(pw) ? s.name : s.name + " (" + Diplo.adj(who) + ")", "spend", a, s.name);
              });
              if (!bs.isEmpty()) sp.add(bm);
              for (String mn : Military.recruitMinors(pw)) {   // Foreign Recruits: an allied minor's units (card 76; FAQ)
                final java.util.List<Data.Space> ms = new java.util.ArrayList<>();
                for (Data.Space s : Data.SPACES.values()) if (Military.buildBlock(pw, a, s, mn).isEmpty()) ms.add(s);
                if (!ms.isEmpty()) sp.add(bySpace(label.replaceFirst("^(Raise regular troop|Build naval squadron)", "$1, " + Diplo.adj(mn)), ms, s -> item(s.name, "spend", a, s.name + "~" + mn)));
              }
              break;
            }
            default: sp.add(item(label, "spend", a));
          }
        }
        m.add(sp);
      }
      if (!Actions.played().isEmpty() && Actions.cp() > 0 && p == null && land == null && !"true".equals(Engine.prop("BuildOnly"))) {
        final javax.swing.JMenu mv = new javax.swing.JMenu(pw + ": move a formation");
        for (String mover : Land.ORDER) for (Data.Space from : Data.SPACES.values()) {
          if (!Land.controls(pw, mover)) continue;
          final java.util.List<VASSAL.counters.GamePiece> st = Land.army(from, mover, false);
          if (st.isEmpty()) continue;
          final javax.swing.JMenu f = new javax.swing.JMenu((mover.equals(pw) ? "" : mover + " in ") + from.name + " (" + Land.names(st) + ")");
          final java.util.List<VASSAL.counters.GamePiece> best = Land.formation(st);
          // the most units the leaders may command (13.1), and 5 by sea (16.3), counters broken down as needed
          final java.util.List<VASSAL.counters.GamePiece> ldrs = new java.util.ArrayList<>();
          for (VASSAL.counters.GamePiece g : best) if (Land.isLeader(g)) ldrs.add(g);
          final int lim = Land.formationLimit(ldrs);
          final String bestArg = Land.formationArg(from, st, ldrs, lim), carryArg = Land.formationArg(from, st, ldrs, Math.min(5, lim));
          for (String n : from.adjacent) {
            final Data.Space to = Data.SPACES.get(n);
            if (!Land.moveBlock(mover, from, to, best).isEmpty()) continue;
            final int cost = from.passes.contains(n) ? 2 : 1;
            if (cost > Actions.cp()) continue;
            f.add(item("to " + n + (cost == 2 ? " over the pass" : "") + ": " + Land.argNames(bestArg), "move", from.name, n, bestArg));
          }
          // naval transport (16.3) from a port, over sea zones holding this power's ships
          // a counter too big to carry whole (a 6) is broken down by carryArg, so check by the count it carries (Mark: 4 units
          // from a single Ottoman 6 in Coron were never offered Candia)
          final int carryN = Math.min(Math.min(5, lim), Land.units(st));
          for (java.util.Map.Entry<String, String> r : Land.transportRoutes(mover, from, Actions.cp()).entrySet()) {
            final java.util.List<String> seas = java.util.Arrays.asList(r.getValue().split(","));
            if (!Land.transportBlock(mover, from, seas, Data.SPACES.get(r.getKey()), st, Actions.cp(), carryN).isEmpty()) continue;
            f.add(item("by sea to " + r.getKey() + " across " + String.join(", ", seas) + " (" + (seas.size() + 1) + " CP): " + Land.argNames(carryArg),
                       "transport", from.name, r.getValue(), r.getKey(), carryArg));
          }
          if (f.getItemCount() > 0) mv.add(f);
        }
        if (mv.getItemCount() > 0) m.add(mv);
        // removing unrest has its own menu, and its spaces are lit on the map (12.4; Mark's game 26121602: "England not
        // able to suppress unrest (in an obvious way) by an adjacent land unit (though in a hidden away menu it was possible)")
        final javax.swing.JMenu un = new javax.swing.JMenu(pw + ": remove unrest (1 CP)");
        final javax.swing.JMenu ct = new javax.swing.JMenu(pw + ": control an unfortified space (1 CP)");
        for (Data.Space s : Data.SPACES.values()) {
          boolean ok = Land.controlBlock(pw, s).isEmpty();
          for (String x : Land.ORDER) ok |= !x.equals(pw) && Land.controls(pw, x) && Land.controlBlock(x, s).isEmpty();
          if (ok) (Land.unrest(s) ? un : ct).add(item(s.name, "spend", "Control unfortified space", s.name));
        }
        if (un.getItemCount() > 0) m.add(un);
        if (ct.getItemCount() > 0) m.add(ct);
      }
      if (!Actions.played().isEmpty()) m.add(item("End the " + pw + " impulse", "done"));   // no card yet: play one or pass (11; Mark refused 3 times)
      if (Actions.played().isEmpty()) m.add(item(pw + " passes", "pass"));
    }
    if (!"Over".equals(ph) && withFinish) addFinish(m);
    m.addSeparator();
    m.add(Engine.enforced() ? item("Free play (rules not checked)", "mode", "Free")
                            : item("Enforce the rules again", "mode", "Enforced"));
    m.add(Bot.menu(Guide::item));
    return m;
  }

  static final String FINISH = "Finish this phase: go to the next";

  /** "Finish this phase" (Mark, 2026-12-11: make it stand out only when nothing more is pending): bold and green at the top
   *  of the menu when no one has a step left and the rules let the phase end; plain at the bottom, saying what is still
   *  open, when someone still has a choice; greyed with the reason when the rules don't let the phase end yet. */
  private static void addFinish(JPopupMenu m) {
    final String block = Engine.nextBlock();
    if (!block.isEmpty()) {
      final JMenuItem i = item(wrap(FINISH + "<br><i>Not yet: " + esc(block) + "</i>"), "next");
      i.setEnabled(false);
      i.setToolTipText(block);
      m.add(i);
      return;
    }
    final int own = ownSteps(m.getSubElements());
    final String w = waitingOn();
    if (own > 0 || !w.isEmpty()) {
      final String open = own > 0 ? "You still have choices above" + (w.isEmpty() || w.equals("waiting for you") ? "" : "; " + w) : "Still " + w;
      final JMenuItem i = item(wrap(FINISH + "<br><i>" + esc(open) + ". Finishing now lets the rules decide what is left.</i>"), "next");
      i.putClientProperty("his.finish", "plain");
      m.add(i);
      return;
    }
    final JMenuItem i = item("<html><b><font color='#0b7a0b'>\u25B6 " + FINISH + "</font></b></html>", "next");
    i.setToolTipText("Nothing more to do in this phase.");
    i.putClientProperty("his.finish", "hot");
    m.insert(i, 0);
    m.insert(new javax.swing.JPopupMenu.Separator(), 1);
  }

  /** The person's own steps in a menu: every item but the switches and the steps open at any time. */
  private static int ownSteps(javax.swing.MenuElement[] els) {
    int n = 0;
    for (javax.swing.MenuElement e : els) {
      if (e instanceof javax.swing.JMenu) n += ownSteps(((javax.swing.JMenu) e).getPopupMenu().getSubElements());
      else if (e instanceof javax.swing.JPopupMenu) n += ownSteps(e.getSubElements());
      else if (e instanceof JMenuItem) {
        final Object a = ((JMenuItem) e).getClientProperty("his.action");
        if (a != null && !java.util.Set.of("mode", "bots", "next", "halley", "bonus").contains(a)) n++;
      }
    }
    return n;
  }

  private static String wrap(String html) { return "<html><body style='width:340px'>" + html + "</body></html>"; }


  private static javax.swing.JMenu zones(String label, String action, java.util.List<String> langs) {
    final javax.swing.JMenu z = new javax.swing.JMenu(label);
    for (String l : langs) z.add(item(l + " language zone", "spend", action, l));
    return z;
  }

  /** Every choice the Guide offers now to the side that is looking (Engine.mySide, or a bot's): {menu path, label,
   *  action, args...}, the Free play and bot switches and "next" left out. The bots choose from these. */
  static java.util.List<String[]> options() {
    final java.util.List<String[]> out = new java.util.ArrayList<>();
    collect(menu(false).getSubElements(), "", out);
    return out;
  }

  /** The options of the person at this computer only: none of a bot's steps (Engine.personView). */
  static java.util.List<String[]> personOptions() {
    final boolean was = Engine.personView;
    Engine.personView = true;
    try { return options(); }
    finally { Engine.personView = was; }
  }

  private static void collect(javax.swing.MenuElement[] els, String path, java.util.List<String[]> out) {
    for (javax.swing.MenuElement e : els) {
      if (e instanceof javax.swing.JMenu) {
        final javax.swing.JMenu j = (javax.swing.JMenu) e;
        collect(j.getPopupMenu().getSubElements(), path.isEmpty() ? j.getText() : path + " > " + j.getText(), out);
      }
      else if (e instanceof JMenuItem) {
        final JMenuItem i = (JMenuItem) e;
        if (!i.isEnabled()) continue;   // greyed: shown with its reason in the menu, never offered as a choice
        final String action = (String) i.getClientProperty("his.action");
        if (action == null || "mode".equals(action) || "bots".equals(action) || "next".equals(action)) continue;
        final String[] args = (String[]) i.getClientProperty("his.args");
        final String[] o = new String[3 + args.length];
        o[0] = path;
        o[1] = i.getText();
        o[2] = action;
        System.arraycopy(args, 0, o, 3, args.length);
        out.add(o);
      }
    }
  }

  /** The card text of the first card a choice names, for its tooltip (wrapped), or null. */
  static String cardTip(String... args) {
    for (String a : args) {
      final Data.Card c = Data.CARDS.get(a);
      if (c == null || c.text.isEmpty()) continue;
      return "<html><body style='width:320px'><b>" + esc(a) + "</b> (" + esc(c.type()) + ")<br>" + esc(c.text) + "</body></html>";
    }
    return null;
  }

  private static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  /** A menu of spaces, split by language zone when it is long (Mark, 2026-12-10: long flat lists are poor UI). */
  static javax.swing.JMenu bySpace(String label, java.util.List<Data.Space> spaces, java.util.function.Function<Data.Space, JMenuItem> make) {
    return fill(new javax.swing.JMenu(label), spaces, make);
  }

  /** As bySpace, keeping the given order (zones in the order of their first space, spaces as given). */
  static javax.swing.JMenu bySpaceInOrder(String label, java.util.List<Data.Space> spaces, java.util.function.Function<Data.Space, JMenuItem> make) {
    final javax.swing.JMenu m = new javax.swing.JMenu(label);
    if (spaces.size() <= LONG) {
      for (Data.Space s : spaces) m.add(make.apply(s));
      return m;
    }
    final java.util.Map<String, java.util.List<Data.Space>> by = new java.util.LinkedHashMap<>();
    for (Data.Space s : spaces) by.computeIfAbsent(zoneOf(s), k -> new java.util.ArrayList<>()).add(s);
    for (java.util.Map.Entry<String, java.util.List<Data.Space>> e : by.entrySet()) {
      final javax.swing.JMenu z = new javax.swing.JMenu(e.getKey() + " (" + e.getValue().size() + ")");
      for (Data.Space s : e.getValue()) z.add(make.apply(s));
      m.add(z);
    }
    return m;
  }

  static javax.swing.JMenu fill(javax.swing.JMenu m, java.util.List<Data.Space> spaces, java.util.function.Function<Data.Space, JMenuItem> make) {
    if (spaces.size() <= LONG) {
      for (Data.Space s : spaces) m.add(make.apply(s));
      return m;
    }
    final java.util.Map<String, java.util.List<Data.Space>> by = new java.util.TreeMap<>();
    for (Data.Space s : spaces) by.computeIfAbsent(zoneOf(s), k -> new java.util.ArrayList<>()).add(s);
    for (java.util.Map.Entry<String, java.util.List<Data.Space>> e : by.entrySet()) {
      final javax.swing.JMenu z = new javax.swing.JMenu(e.getKey() + " (" + e.getValue().size() + ")");
      e.getValue().sort(java.util.Comparator.comparing(x -> x.name));
      for (Data.Space s : e.getValue()) z.add(make.apply(s));
      m.add(z);
    }
    return m;
  }

  static final int LONG = 16;

  /** A long flat menu whose items each name a space: those items go into language-zone submenus, sorted by name; the
   *  rest (Done, None, ...) stay below them. Short menus are left alone. */
  static javax.swing.JMenu regroup(javax.swing.JMenu m) {
    final java.util.List<JMenuItem> spaced = new java.util.ArrayList<>(), rest = new java.util.ArrayList<>();
    final java.util.Map<JMenuItem, Data.Space> where = new java.util.HashMap<>();
    for (java.awt.Component c : m.getMenuComponents()) {
      if (!(c instanceof JMenuItem) || c instanceof javax.swing.JMenu) return m;   // already nested
      final JMenuItem i = (JMenuItem) c;
      final String[] args = (String[]) i.getClientProperty("his.args");
      Data.Space sp = null;
      if (args != null) for (String a : args) if (Data.SPACES.containsKey(a)) { sp = Data.SPACES.get(a); break; }
      if (sp == null) rest.add(i); else { spaced.add(i); where.put(i, sp); }
    }
    if (spaced.size() <= LONG) return m;
    m.removeAll();
    final java.util.Map<String, java.util.List<JMenuItem>> by = new java.util.TreeMap<>();
    for (JMenuItem i : spaced) by.computeIfAbsent(zoneOf(where.get(i)), k -> new java.util.ArrayList<>()).add(i);
    for (java.util.Map.Entry<String, java.util.List<JMenuItem>> e : by.entrySet()) {
      final javax.swing.JMenu z = new javax.swing.JMenu(e.getKey() + " (" + e.getValue().size() + ")");
      e.getValue().sort(java.util.Comparator.comparing(i -> where.get(i).name));
      for (JMenuItem i : e.getValue()) z.add(i);
      m.add(z);
    }
    for (JMenuItem i : rest) m.add(i);
    return m;
  }

  static String zoneOf(Data.Space s) {
    return s.language == null || s.language.isEmpty() || "None".equals(s.language) ? "Spaces outside the language zones"
         : s.language + " language zone";
  }

  /** The power's cards whose event can't be played now, each with its reason (for the "Your choice" window). */
  static final java.util.Map<String, java.util.List<String>> NOT_NOW = new java.util.HashMap<>();

  static JMenuItem item(String text, String action, String... args) {
    final JMenuItem i = new JMenuItem(text);
    final String tip = cardTip(args);
    if (tip != null) i.setToolTipText(tip);
    i.putClientProperty("his.action", action);
    i.putClientProperty("his.args", args);
    i.addActionListener(e -> run(action, args));
    return i;
  }

  static void run(String action, String... args) {
    if ("talk".equals(action) && args.length > 1) { Talks.show(args[0], args[1]); return; }   // a private talk: this computer only
    if ("event".equals(action) && args.length > 0 && !confirmEvent(args[0])) return;
    if ("done".equals(action) && !confirmEnd()) return;
    final Command c = Engine.act(action, args);
    if (!Engine.refused.isEmpty()) {
      hint("Not allowed: " + Engine.refused);   // by the pointer, not in the log (Fable review U6)
      return;
    }
    GameModule.getGameModule().sendAndLog(c);
    Steps.record(c, false);
    deselect();
    refresh();
  }

  /** A person confirms a card played as its event before it happens (Mark, 2026-12-10: "event plays are going to need
   *  to be confirmed"): the card's CP are gone once it is played, and the event may reveal what undo can't take back. */
  private static boolean confirmEvent(String card) {
    if (java.awt.GraphicsEnvironment.isHeadless() || Boolean.getBoolean("vmcore.test") || Boolean.getBoolean("vbase.test")) return true;
    final Data.Card cd = Data.CARDS.get(card);
    // a Mandatory Event has no CP-or-event choice: its event comes first, then 2 CP to spend (6.1, Mark 2026-12-11);
    // OK or Cancel still lets the player pick another card first
    final boolean mandatory = cd != null && "Mandatory".equals(cd.type());
    final String what = "<html><body style='width:320px'>Play <b>" + card + "</b>" + (mandatory ? " now?<br><br>It is a Mandatory Event: its"
      + " event happens first, then you have 2 CP to spend (6.1). " + (cd.removed ? "The card is then removed from the deck." : "")
      : " as an event?<br><br>" + (cd != null && cd.removed ? "The card is removed from the deck once played as an event (6.2). " : "")
      + "You can't use it for CP in this play.") + "</body></html>";
    return javax.swing.JOptionPane.showConfirmDialog(GameModule.getGameModule().getPlayerWindow(), what, mandatory ? "Mandatory Event" : "Play as an event",
      javax.swing.JOptionPane.OK_CANCEL_OPTION, javax.swing.JOptionPane.QUESTION_MESSAGE) == javax.swing.JOptionPane.OK_OPTION;
  }

  /** CP left at the end of an impulse are lost (11): the person says so once (Fable review U3: "3 CP unspent and lost"). */
  private static boolean confirmEnd() {
    if (java.awt.GraphicsEnvironment.isHeadless() || Boolean.getBoolean("vmcore.test") || Boolean.getBoolean("vbase.test")) return true;
    final int cp = Actions.cp();
    if (cp <= 0 || !"Action".equals(Engine.phase()) || Actions.played().isEmpty()) return true;
    return javax.swing.JOptionPane.showConfirmDialog(GameModule.getGameModule().getPlayerWindow(),
      "<html><body style='width:300px'>" + cp + " CP left. End the impulse anyway? Unspent CP are lost (11).</body></html>",
      "End impulse", javax.swing.JOptionPane.OK_CANCEL_OPTION, javax.swing.JOptionPane.QUESTION_MESSAGE) == javax.swing.JOptionPane.OK_OPTION;
  }

  /** After a step is taken the pieces it used are no longer selected (Mark, 2026-12-10: "deselect stacked pieces after
   *  use"), so the next click or key starts afresh. */
  static void deselect() {
    if (VASSAL.counters.KeyBuffer.getBuffer().isEmpty()) return;
    VASSAL.counters.KeyBuffer.getBuffer().clear();
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) m.repaint();
  }
}
