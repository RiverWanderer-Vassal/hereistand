// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Point;
import java.awt.Window;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "Your choice": a small window that opens by itself when the rules wait on this player for a step that isn't an
 * ordinary card play (an event's step, a retreat, a Combat card window, a response, a Diplomacy turn, Reformation
 * attempts, Spring Deployment, the start of the player's own impulse). It lists the same choices as the turn menu (Guide.options, the one legality test), so
 * nobody has to hunt for them (Mark, 2026-12-10: "not obvious how"). "Later" hides it until the step changes.
 */
final class Prompt {
  private Prompt() { }

  private static JDialog dialog;
  private static String shown = "";      // the step the window was built for
  private static String dismissed = "";  // the step the player put off with "Later"
  private static String drill = "";
  private static List<String> recap;
  private static String autoPassed = "";
  private static String recapFor = "";
  private static List<String> notNow = List.of();   // cards whose event can't be played now, with the reason    // the power the summary is for  // the impulse this computer passed for its player (no cards, 11)      // "Since your last impulse" lines, at the start of the player's impulse
  /** "Let it go on" for this player's Response windows on moves, assaults and naval moves, until this key changes: the
   *  impulse ("i#turn#impulse#card") or the turn ("t#turn"). Kept on this computer only: declining is always legal (6.1). */
  private static String autoPass = "";
  private static String[] coachPick;
  private static String[] lesson;
  private static String coachFor = "";      // the submenu the window shows ("a > b"), empty for the top level

  /** What the rules are waiting on, as one string: when it changes the window is rebuilt. */
  private static String step(String me) {
    final StringBuilder k = new StringBuilder(me).append('#').append(Engine.phase());
    for (String p : Guide.STEP_PROPS) k.append('#').append(Engine.prop(p));
    return k.toString();
  }

  /** A choice of the person's own that the game waits on: any step but the ones open at any time (Halley's Comet, a
   *  debater's bonus). The window opens for every one of them, whoever's impulse or phase it is: the target's piracy
   *  hits (16.4 step 5), a New World roll of 10 or more (20.2), a Diplomatic card's placements, the Diet of Worms card. */
  static boolean owes(List<String[]> opts) {
    for (String[] o : opts) if (!Guide.ANY_TIME.contains(o[2])) return true;
    return false;
  }

  /** Is the game waiting on the player at this computer for something other than an ordinary card play? */
  private static boolean waiting(String me) {
    if (!Engine.prop("EventStep").isEmpty() || !Engine.prop("Land").isEmpty() || !Engine.prop("Window").isEmpty()
        || !Engine.prop("Respond").isEmpty() || Religion.pending() != null || !Engine.prop("Sue").isEmpty()
        || !Engine.prop("Intervene").isEmpty()) return true;
    if (!Engine.prop("DSeg").isEmpty() && me.equals(Engine.prop("DTurn"))) return true;
    // the start of this player's impulse: which card to play, for CP or as an event, or pass (11)
    if ("Action".equals(Engine.phase()) && me.equals(Engine.prop("Impulse"))) return true;   // and the CP to spend (spending())
    if ("Winter".equals(Engine.phase()) && me.equals(Winter.next())) return true;
    return "Spring Deployment".equals(Engine.phase()) && me.equals(Spring.next());
  }

  /** The power this player acts for now: one of the side's powers that the game waits on, else its first (a side
   *  holding two powers, Scenario Book, Games with 3 to 5 players). */
  static String current() {
    final List<String> mine = Engine.myPowers();
    for (String p : mine) if (!Bot.plays(p) && ownStep(p)) return p;
    for (String p : mine) if (!Bot.plays(p) && waiting(p)) return p;
    return mine.isEmpty() ? "" : mine.get(0);
  }

  /** Is the step now this power's own (its impulse, its Diplomacy segment, its deployment, its response)? */
  private static boolean ownStep(String p) {
    if (p.equals(Engine.prop("Impulse")) && "Action".equals(Engine.phase())) return true;
    if (p.equals(Engine.prop("DTurn"))) return true;
    if ("Spring Deployment".equals(Engine.phase()) && p.equals(Spring.next())) return true;
    if ("Winter".equals(Engine.phase()) && p.equals(Winter.next())) return true;
    final String[] rw = Response.window();
    return rw != null && p.equals(Response.responder(rw));
  }

  /** Called twice a second by the turn guide. */
  /** Builds the window again now (the coach switched on or off). */
  static void refreshNow() { shown = ""; dismissed = ""; ChoiceLights.coach(null); refresh(); }

  static void refresh() {
    final GameModule gm = GameModule.getGameModule();
    if (java.awt.GraphicsEnvironment.isHeadless()) return;
    if (gm == null || !gm.getGameState().isGameStarted() || !Engine.enforced()) { hide(); return; }
    final List<String> people = new java.util.ArrayList<>();
    for (String p : Engine.myPowers()) if (!Bot.plays(p) && Engine.players().contains(p)) people.add(p);
    final Map<String, Boolean> own = new LinkedHashMap<>();
    for (String p : people) own.put(p, ownStep(p) && Engine.prop("Respond").isEmpty() && Engine.prop("Window").isEmpty());
    Recap.track(own);   // what changed since each of this player's powers last acted (impulse, Diplomacy, deployment)
    final String me = current();
    if (me.isEmpty() || !Engine.players().contains(me) || Bot.plays(me)) { hide(); return; }
    Coach.maybeReview(me);   // the turn just ended, reviewed (Training)
    // the player asked not to be asked again this impulse or turn: answer "let it go on" for them (6.1)
    final String[] rw = Response.window();
    if (rw != null && me.equals(Response.responder(rw)) && quiet(rw) && (autoPass.equals(impulseKey()) || autoPass.equals(turnKey()))) {
      javax.swing.SwingUtilities.invokeLater(() -> { if (Response.window() != null && me.equals(Response.responder(Response.window()))) Guide.run("respond", "pass"); });
      return;
    }
    final String now = step(me);
    // "Later" while spending CP holds for the rest of the impulse; otherwise until the step changes
    final String later = spending(me) ? "spend#" + Engine.prop("Turn") + "#" + Engine.prop("Impulse") + "#" + Engine.prop("Played") : now;
    if (now.equals(shown) || later.equals(dismissed)) return;
    shown = now;
    List<String[]> opts = Guide.personOptions();
    if (!waiting(me) && !owes(opts)) { hide(); return; }
    coachFor = me;
    coachPick = Coach.on() ? Coach.pick(me, opts) : null;   // from every option, the map's too
    String hint = "";
    if (spending(me)) {
      // spending CP: the steps that name a space are on the map (click a stack to move it; right-click a space or a
      // piece for its steps); the window keeps the rest (religious and New World actions, naval moves, ending the impulse)
      final java.util.List<String[]> rest = new java.util.ArrayList<>();
      for (String[] o : opts) if (!namesSpace(o)) rest.add(o);
      opts = rest;
      hint = me + " has " + Actions.cp() + " CP to spend. On the map: click a stack to move it; right-click a space or a piece for what you may do there.";
    }
    else if ("Winter".equals(Engine.phase()) && me.equals(Winter.next())) {
      hint = "Your land units go home (19.3): click a stack on the map to send units and leaders to a capital or the nearest fortified space with room. Then Done: the rest go home by the rules.";
    }
    else if ("Spring Deployment".equals(Engine.phase()) && me.equals(Spring.next())) {
      final java.util.List<String> caps = new java.util.ArrayList<>();
      for (Data.Space c : Spring.capitals(me)) caps.add(c.name);
      hint = "Spring deployment goes from your capital, " + String.join(" or ", caps) + " (ringed in cyan on the map; 10). The spaces it may reach are"
             + " lit: click one to send the formation shown here (1 unit stays to hold the capital), or click the capital's stack to choose the"
             + " units yourself.";
    }
    if (hint.isEmpty() && opts.stream().anyMatch(o -> !ChoiceLights.pickSpaces(o).isEmpty())) {
      hint = "The spaces you may choose are ringed in magenta on the map: click one to choose it there, or choose below.";
    }
    else if (hint.isEmpty() && opts.stream().filter(Prompt::namesSpace).count() > 12) {
      hint = "A long list: you can also right-click the space on the map to choose it there.";
    }
    if (opts.isEmpty() && hint.isEmpty()) { hide(); return; }
    // nothing to play: a power must pass when it has no cards left (11); pass for the player, once an impulse
    if ("Action".equals(Engine.phase()) && me.equals(Engine.prop("Impulse")) && Actions.played().isEmpty() && passOnly(opts)
        && !autoPassed.equals(impulseKey())) {
      autoPassed = impulseKey();
      javax.swing.SwingUtilities.invokeLater(() -> {
        if (me.equals(Engine.prop("Impulse")) && Actions.played().isEmpty()) {
          GameModule.getGameModule().warn(me + " has no cards to play: it passes (11).");
          Guide.run("pass");
        }
      });
      return;
    }
    recap = !"Action".equals(Engine.phase()) || Actions.played().isEmpty() ? Recap.lines(me) : null;
    notNow = "Action".equals(Engine.phase()) && me.equals(Engine.prop("Impulse")) && Actions.played().isEmpty()
             ? Guide.NOT_NOW.getOrDefault(me, List.of()) : List.of();
    recapFor = me;   // the start of this player's impulse (11)
    lesson = Lessons.next(Lessons.kinds(Engine.phase(), "Action".equals(Engine.phase()) && me.equals(Engine.prop("Impulse")) && Actions.played().isEmpty(),
                                        spending(me), Guide.personOptions()));
    show(opts, later, hint);
  }

  private static void hide() {
    ChoiceLights.clear();
    shown = "";
    drill = "";
    if (dialog != null) dialog.setVisible(false);
  }

  /** This player's impulse, a card played and CP left, nothing else pending. */
  private static boolean spending(String me) {
    return "Action".equals(Engine.phase()) && me.equals(Engine.prop("Impulse")) && !Actions.played().isEmpty() && Actions.cp() > 0
        && Engine.prop("EventStep").isEmpty() && Engine.prop("Land").isEmpty() && Engine.prop("Window").isEmpty()
        && Engine.prop("Respond").isEmpty() && Religion.pending() == null;
  }

  /** Only "pass" (or ending the impulse) is offered: the hand holds nothing to play. */
  static boolean passOnly(List<String[]> opts) {
    boolean pass = false;
    for (String[] o : opts) {
      if ("pass".equals(o[2])) pass = true;
      else if (!"done".equals(o[2])) return false;
    }
    return pass;
  }

  /** Sections of the window the player has opened (fold). */
  private static final java.util.Set<String> opened = new java.util.HashSet<>();

  /** One line that opens on a click to show the body below it (Fable review U1). */
  private static void fold(JPanel list, String key, String title, javax.swing.JComponent body) {
    final boolean open = opened.contains(key);
    final JButton t = new JButton("<html><body style='width:300px'>" + (open ? "&#9662; " : "&#9656; ") + "<b>" + title + "</b></body></html>");
    t.setBorderPainted(false);
    t.setContentAreaFilled(false);
    t.setFocusPainted(false);
    t.setMargin(new java.awt.Insets(0, 0, 0, 0));
    t.setHorizontalAlignment(JButton.LEFT);
    t.setAlignmentX(0f);
    t.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
    t.addActionListener(ev -> { if (!opened.remove(key)) opened.add(key); shown = ""; refresh(); });
    list.add(t);
    if (open) {
      body.setAlignmentX(0f);
      body.setMaximumSize(new Dimension(Integer.MAX_VALUE, body.getPreferredSize().height));
      list.add(body);
    }
    list.add(javax.swing.Box.createVerticalStrut(2));
  }

  private static boolean namesSpace(String[] o) {
    for (int i = 3; i < o.length; i++) if (Data.SPACES.containsKey(o[i])) return true;
    return false;
  }

  private static void show(List<String[]> opts, String now, String hint) {
    final Frame owner = GameModule.getGameModule().getPlayerWindow();
    ChoiceLights.context(opts);   // where the enemy move comes from and goes to, and the spaces to pick, lit on the map
    if (dialog == null) {
      dialog = new JDialog(owner, "Here I Stand: your choice", false);
      dialog.setFocusableWindowState(false);   // never takes the keyboard from the map or the chat
      dialog.setDefaultCloseOperation(JDialog.HIDE_ON_CLOSE);
    }
    dialog.setTitle("Here I Stand: " + (coachFor.isEmpty() ? "your choice" : coachFor + ", your choice"));   // the power of a two-power seat (U5)
    final JPanel list = new JPanel();
    list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
    list.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
    // the choices come first (Fable review U1): the summary, the events not playable now and the lesson are one line
    // each, opened by a click; what is open stays open from one step to the next
    if (recap != null && !recap.isEmpty()) {
      final StringBuilder r = new StringBuilder("<html><body style='width:300px'><ul style='margin-left:12px'>");
      for (String l : recap) r.append("<li>").append(esc(l)).append("</li>");
      fold(list, "recap", esc(recapFor) + ": since you last acted (" + recap.size() + ")", new JLabel(r.append("</ul></body></html>").toString()));
    }
    if (!notNow.isEmpty()) {   // Mark, 2026-12-11: "why is it not letting me play Pirate Haven??"
      final StringBuilder r = new StringBuilder("<html><body style='width:300px'><ul style='margin-left:12px'>");
      for (String l : notNow) r.append("<li>").append(esc(l)).append("</li>");
      fold(list, "notnow", notNow.size() + (notNow.size() == 1 ? " event" : " events") + " not playable now", new JLabel(r.append("</ul></body></html>").toString()));
    }
    if (lesson != null) {   // a lesson the first time this kind of step comes (Training, Lessons)
      final String[] l = lesson;
      final JPanel box = new JPanel(new BorderLayout(0, 4));
      box.setBackground(new java.awt.Color(0xE8F0FB));
      box.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new java.awt.Color(0x3A6EA5)),
                                                       BorderFactory.createEmptyBorder(4, 6, 4, 6)));
      box.add(new JLabel("<html><body style='width:290px'>" + esc(l[2]) + " (" + esc(l[3]) + ")</body></html>"), BorderLayout.CENTER);
      final JButton got = new JButton("Got it");
      got.addActionListener(ev -> { Lessons.markSeen(l[0]); lesson = null; shown = ""; refresh(); });
      final JPanel gp = new JPanel(new BorderLayout());
      gp.setOpaque(false);
      gp.add(got, BorderLayout.EAST);
      box.add(gp, BorderLayout.SOUTH);
      fold(list, "lesson", "<span style='color:#3A6EA5'>Lesson: " + esc(l[1]) + "</span>", box);
    }
    ChoiceLights.coach(coachPick == null ? null : java.util.Arrays.copyOfRange(coachPick, 3, coachPick.length));
    if (coachPick != null) {   // the coach's pick, with its reason (Training)
      final String why = Coach.why(coachFor, coachPick);
      final JLabel h = new JLabel("<html><body style='width:300px'><span style='color:#007a33'><b>Coach:</b> " + esc(coachPick[1])
                                  + (why.isEmpty() ? "" : ". " + esc(why)) + "</span></body></html>");
      h.setToolTipText("The play the bots would make for you; its spaces are ringed in green. Turn it off in the Training menu.");
      h.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
      list.add(h);
    }
    if (!hint.isEmpty()) {
      final JLabel h = new JLabel("<html><body style='width:300px'>" + esc(hint) + "</body></html>");
      h.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
      list.add(h);
    }
    // choices nested in submenus (deals, targets) open in this window one level at a time, so it never shows a wall
    // of buttons: a "Deal with France ..." button lists that deal's choices, and "Back" returns
    if (!drill.isEmpty() && opts.stream().noneMatch(o -> o[0].equals(drill) || o[0].startsWith(drill + " > "))) drill = "";
    final String at = drill;
    if (!at.isEmpty()) {
      final JButton back = new JButton("< Back");
      back.setAlignmentX(0f);
      back.addActionListener(ev -> { final int k = at.lastIndexOf(" > "); drill = k < 0 || at.indexOf(" > ") == k ? "" : at.substring(0, k); shown = ""; refresh(); });
      list.add(back);
    }
    final Map<String, java.util.List<String[]>> byGroup = new LinkedHashMap<>();
    final Map<String, java.util.Set<String>> subs = new LinkedHashMap<>();
    for (String[] o : opts) {
      final String g = o[0];
      if (at.isEmpty()) {
        final String[] parts = g.split(" > ");
        if (parts.length == 1) byGroup.computeIfAbsent(g, k -> new java.util.ArrayList<>()).add(o);
        else {
          byGroup.computeIfAbsent(parts[0], k -> new java.util.ArrayList<>());
          subs.computeIfAbsent(parts[0], k -> new java.util.LinkedHashSet<>()).add(parts[0] + " > " + parts[1]);
        }
      }
      else if (g.equals(at)) byGroup.computeIfAbsent(at, k -> new java.util.ArrayList<>()).add(o);
      else if (g.startsWith(at + " > ")) {
        byGroup.computeIfAbsent(at, k -> new java.util.ArrayList<>());
        subs.computeIfAbsent(at, k -> new java.util.LinkedHashSet<>()).add(at + " > " + g.substring(at.length() + 3).split(" > ")[0]);
      }
    }
    for (Map.Entry<String, java.util.List<String[]>> e : byGroup.entrySet()) {
      if (!e.getKey().isEmpty() || byGroup.size() > 1) {
        final String head = e.getKey().isEmpty() ? "Or" : e.getKey().replace(" > ", ": ");
        final JLabel h = new JLabel("<html><body style='width:300px'><b>" + esc(head) + "</b></body></html>");
        h.setBorder(BorderFactory.createEmptyBorder(6, 0, 2, 0));
        list.add(h);
      }
      for (String[] o : e.getValue()) {
        final boolean pick = coachPick != null && java.util.Arrays.equals(o, coachPick);
        final JButton b = new JButton("<html><body style='width:280px'>" + (pick ? "<span style='color:#007a33'>&#9733;</span> " : "") + esc(o[1]) + "</body></html>");
        b.setAlignmentX(0f);
        b.setHorizontalAlignment(JButton.LEFT);
        final String action = o[2];
        final String[] args = java.util.Arrays.copyOfRange(o, 3, o.length);
        final String tip = Guide.cardTip(args);   // the card's text on hover
        if (tip != null) b.setToolTipText(tip);
        b.addMouseListener(new java.awt.event.MouseAdapter() {   // light the spaces this option names (Mark, 2026-12-13)
          @Override public void mouseEntered(java.awt.event.MouseEvent ev) { ChoiceLights.hover(args); }
          @Override public void mouseExited(java.awt.event.MouseEvent ev) { ChoiceLights.hover(null); }
        });
        final String[] cp = coachPick;
        final String who = coachFor;
        b.addActionListener(ev -> { drill = ""; ChoiceLights.hover(null); Coach.chose(who, o, cp); Guide.run(action, args); shown = ""; refresh(); });
        list.add(b);
      }
      for (String sub : subs.getOrDefault(e.getKey(), java.util.Set.of())) {
        final String label = sub.substring(sub.lastIndexOf(" > ") + 3);
        final JButton b = new JButton("<html><body style='width:280px'>" + esc(label) + " &#9656;</body></html>");
        b.setAlignmentX(0f);
        b.setHorizontalAlignment(JButton.LEFT);
        b.addActionListener(ev -> { drill = sub; shown = ""; refresh(); });
        list.add(b);
      }
    }
    final String[] rwin = Response.window();
    if (rwin != null && quiet(rwin) && GameModule.getGameModule() != null && Engine.myPowers().contains(Response.responder(rwin))) {
      final JLabel h = new JLabel("<html><body style='width:300px'><b>Don't ask me again</b></body></html>");
      h.setBorder(BorderFactory.createEmptyBorder(6, 0, 2, 0));
      list.add(h);
      for (String[] q : new String[][] {{"Let every move go on for the rest of this impulse", "i"}, {"Let every move go on until the end of this turn", "t"}}) {
        final JButton b = new JButton("<html><body style='width:280px'>" + q[0] + "</body></html>");
        b.setAlignmentX(0f);
        b.setHorizontalAlignment(JButton.LEFT);
        b.addActionListener(ev -> { autoPass = "i".equals(q[1]) ? impulseKey() : turnKey(); drill = ""; Guide.run("respond", "pass"); shown = ""; refresh(); });
        list.add(b);
      }
    }
    final JButton later = new JButton("Later");
    later.setToolTipText("Hide this until the next step; the same choices are in the Turn menu and on the pieces.");
    later.addActionListener(ev -> { dismissed = now; ChoiceLights.clear(); dialog.setVisible(false); });
    final JPanel bottom = new JPanel(new BorderLayout());
    bottom.add(later, BorderLayout.EAST);
    final JScrollPane scroll = new JScrollPane(list);
    scroll.setBorder(null);
    scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);   // the text wraps; never scroll sideways
    scroll.getVerticalScrollBar().setUnitIncrement(16);
    dialog.getContentPane().removeAll();
    dialog.getContentPane().add(scroll, BorderLayout.CENTER);
    dialog.getContentPane().add(bottom, BorderLayout.SOUTH);
    dialog.pack();
    final Dimension d = dialog.getSize();
    dialog.setSize(new Dimension(Math.min(Math.max(d.width + 20, 360), 440), Math.min(d.height, 460)));
    if (!dialog.isVisible() && owner != null && owner.isShowing()) {
      final Point p = owner.getLocationOnScreen();
      dialog.setLocation(p.x + owner.getWidth() - dialog.getWidth() - 40, p.y + 90);   // the top right of the map
    }
    dialog.setVisible(true);
  }

  /** Response windows on moves, transports, assaults and naval moves (Foul Weather, Gout): the ones that come often. */
  private static boolean quiet(String[] w) { return java.util.Set.of("move", "transport", "assault", "naval").contains(w[0]); }

  private static String impulseKey() { return "i#" + Engine.prop("Turn") + "#" + Engine.prop("Impulse") + "#" + Engine.prop("Played"); }

  private static String turnKey() { return "t#" + Engine.prop("Turn"); }

  private static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  static void dispose() {
    if (dialog != null) { dialog.dispose(); dialog = null; }
    shown = "";
    drill = "";
    dismissed = "";
  }

  @SuppressWarnings("unused")
  private static Window window() { return dialog; }
}
