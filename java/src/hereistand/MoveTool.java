// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.build.module.map.Drawable;
import VASSAL.command.Command;
import VASSAL.counters.GamePiece;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Click-to-move (Mark, 2026-12-09: "select location with a military stack ... present a checklist to select the units
 * and leaders to be moved. then Move ... legal destinations highlighted"). From a space's right-click menu: a checklist
 * of the power's units and leaders there, then Move lights the spaces the formation may legally enter (Land.moveBlock,
 * the same test as the turn menu, drags and bots; 13.1) and the next click on a lit space makes the move through
 * Engine.act("move", ...). A click anywhere else, or Esc, cancels.
 */
final class MoveTool {
  private MoveTool() { }

  private static Data.Space from;
  private static String ids = "";
  private static String action = "move";   // "move" (13.1) or "deploy" (10)
  private static final java.util.Map<String, Integer> lit = new LinkedHashMap<>();   // space -> CP
  private static Picker picker;
  private static Lights lights;

  /** Whether the menu of a piece in this space should offer the checklist: the active power may move from it now. */
  static String mover(Data.Space s) {
    if (s != null && Engine.enforced() && "Winter".equals(Engine.prop("Phase"))) {
      // winter (19.3): the power going home, its turn, from this computer, its pieces in the space
      final String pw = Winter.next();
      if (pw.isEmpty() || !Engine.mine(pw) || Winter.pieces(pw, s).isEmpty()) return null;
      return pw;
    }
    if (s != null && Engine.enforced() && "Spring Deployment".equals(Engine.prop("Phase"))) {
      // spring deployment (10): the deploying power's capital, its turn, from this computer
      final String pw = Spring.next();
      if (pw.isEmpty() || !Engine.mine(pw) || !Spring.capitals(pw).contains(s) || Land.army(s, pw, null).isEmpty()) return null;
      return pw;
    }
    if (s == null || !Engine.enforced() || !"Action".equals(Engine.prop("Phase"))) return null;
    if (Actions.played().isEmpty() || Actions.cp() <= 0 || !Land.state().isEmpty()) return null;
    final String pw = Actions.active();
    if (!Engine.mine(pw)) return null;   // a bot's impulse is the bot's
    for (String m : Land.ORDER) {
      if (!Land.controls(pw, m)) continue;
      if (!Land.army(s, m, false).isEmpty()) return m;
    }
    return null;
  }

  /** The checklist of the mover's units and leaders in the space; Move then lights the legal destinations. */
  static void choose(Data.Space s, String mover) {
    final boolean spring = "Spring Deployment".equals(Engine.prop("Phase")), winter = "Winter".equals(Engine.prop("Phase"));
    final List<GamePiece> st = winter ? Winter.pieces(mover, s) : spring ? Land.army(s, mover, null) : Land.army(s, mover, false);
    if (st.isEmpty()) return;
    final List<GamePiece> best = winter ? st : Land.formation(st);
    final Component owner = GameModule.getGameModule().getPlayerWindow();
    final JDialog d = new JDialog(javax.swing.SwingUtilities.getWindowAncestor(owner), (winter ? "Winter: home from " : spring ? "Spring deployment from " : "Move from ") + s.name,
      java.awt.Dialog.ModalityType.APPLICATION_MODAL);
    final JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.setBorder(BorderFactory.createEmptyBorder(10, 12, 6, 12));
    p.add(new JLabel("<html><body style='width:280px'>" + (winter
      ? "Tick the units and leaders to send home (19.3), then Send and click one of the lit spaces: a capital, or the nearest"
        + " fortified space with room. What you leave goes home by the rules when you choose Done."
      : spring
      ? "Tick the units and leaders to deploy (10), then Deploy and click one of the lit spaces."
      : "Tick the units and leaders to move (13.1 step 1), then Move and click one of the lit spaces.") + "</body></html>"));
    // leaders ticked one by one; units by number for each kind, the counters broken down to suit (Mark, 2026-12-10:
    // "a simple UI to vary the number of units selected to move")
    final List<JCheckBox> boxes = new ArrayList<>();
    for (GamePiece g : st) {
      if (Land.isUnit(g)) continue;
      final JCheckBox b = new JCheckBox(Engine.name(g), best.contains(g));
      b.putClientProperty("piece", g);
      boxes.add(b);
      p.add(b);
    }
    final java.util.LinkedHashMap<String, Integer> have = Land.want(st, 999), chosen = new java.util.LinkedHashMap<>();
    for (GamePiece g : best) if (Land.isUnit(g)) chosen.merge(Engine.name(g).replaceFirst(" \\(\\d\\)$", ""), Land.strength(g), Integer::sum);
    if (spring) {   // the default leaves 1 unit in the capital (Mark, 2026-12-13); the spinners change it
      chosen.clear();
      final List<GamePiece> us = new ArrayList<>();
      for (GamePiece g : st) if (Land.isUnit(g)) us.add(g);
      chosen.putAll(Land.want(us, Spring.defaultUnits(st)));
    }
    final java.util.Map<String, javax.swing.JSpinner> spins = new LinkedHashMap<>();
    for (java.util.Map.Entry<String, Integer> e : have.entrySet()) {
      final javax.swing.JSpinner sp = new javax.swing.JSpinner(new javax.swing.SpinnerNumberModel((int) chosen.getOrDefault(e.getKey(), 0), 0, (int) e.getValue(), 1));
      final JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
      row.add(sp);
      row.add(new JLabel("of " + e.getValue() + " " + e.getKey().replaceFirst("^\\w+ ", "") + (e.getValue() > 1 ? "s" : "")));
      row.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
      spins.put(e.getKey(), sp);
      p.add(row);
    }
    final JLabel why = new JLabel(" ");
    why.setForeground(new Color(160, 30, 30));
    p.add(why);
    final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    final JButton move = new JButton(winter ? "Send" : spring ? "Deploy" : "Move");
    final JButton cancel = new JButton("Cancel");
    buttons.add(move);
    buttons.add(cancel);
    cancel.addActionListener(e -> d.dispose());
    move.addActionListener(e -> {
      final List<GamePiece> ls = new ArrayList<>();
      for (JCheckBox b : boxes) if (b.isSelected()) ls.add((GamePiece) b.getClientProperty("piece"));
      final java.util.LinkedHashMap<String, Integer> counts = new java.util.LinkedHashMap<>();
      for (java.util.Map.Entry<String, javax.swing.JSpinner> en : spins.entrySet()) {
        final int n = (Integer) en.getValue().getValue();
        if (n > 0) counts.put(en.getKey(), n);
      }
      // break the counters down now (the same units, other counters), so the lit spaces are worked out for these pieces
      final Command[] split = new Command[1];
      final String ids = Land.resolve(Land.spec(s, ls, counts), split);
      if (ids == null) {
        why.setText("<html><body style='width:280px'>The counter mix can't make up that many units here (5.2).</body></html>");
        d.pack();
        return;
      }
      if (!split[0].isNull()) {
        GameModule.getGameModule().sendAndLog(split[0]);
        Steps.STEPS.record(split[0], "counters made up again", Steps.side(null), false);
      }
      final List<GamePiece> f = Land.byIds(ids);
      final java.util.Map<String, Integer> to = new LinkedHashMap<>();
      if (winter) { if (Winter.block(mover, s, f).isEmpty()) for (String n : Winter.targets(mover, s, f).keySet()) to.put(n, 1); }
      else if (spring) for (String n : Spring.targets(mover, s, f).keySet()) to.put(n, 1);
      else to.putAll(destinations(mover, s, f));
      if (to.isEmpty()) {
        why.setText("<html><body style='width:280px'>" + (winter ? Winter.block(mover, s, f) : spring ? Spring.block(mover, s, f) : firstBlock(mover, s, f)) + "</body></html>");
        d.pack();
        return;
      }
      d.dispose();
      if (winter && !Winter.fullNote(mover, s, f).isEmpty()) Guide.hint(Winter.fullNote(mover, s, f));
      arm(s, Land.ids(f), to, winter ? "winter" : spring ? "deploy" : "move");
    });
    final JPanel all = new JPanel(new java.awt.BorderLayout());
    all.add(p, java.awt.BorderLayout.CENTER);
    all.add(buttons, java.awt.BorderLayout.SOUTH);
    d.setContentPane(all);
    d.pack();
    d.setLocationRelativeTo(owner);
    d.setVisible(true);
  }

  /** The spaces this formation may enter now, with their CP cost (13.1; passes 2 CP). */
  static java.util.Map<String, Integer> destinations(String mover, Data.Space s, List<GamePiece> f) {
    final java.util.Map<String, Integer> out = new LinkedHashMap<>();
    for (String n : s.adjacent) {
      final Data.Space to = Data.SPACES.get(n);
      final int cost = s.passes.contains(n) ? 2 : 1;
      if (to != null && cost <= Actions.cp() && Land.moveBlock(mover, s, to, f).isEmpty()) out.put(n, cost);
    }
    // naval transport from a port (16.3), as the bulk menu offers it (Mark: Coron to Corfu not lit for a chosen stack)
    sea.clear();
    if (!WorldEvents.raid() && !"true".equals(Engine.prop("BuildOnly"))) {
      for (java.util.Map.Entry<String, String> r : Land.transportRoutes(mover, s, Actions.cp()).entrySet()) {
        final Data.Space to = Data.SPACES.get(r.getKey());
        if (to == null || out.containsKey(r.getKey())) continue;
        final List<String> seas = java.util.Arrays.asList(r.getValue().split(","));
        if (!Land.transportBlock(mover, s, seas, to, f, Actions.cp()).isEmpty()) continue;
        out.put(r.getKey(), seas.size() + 1);
        sea.put(r.getKey(), r.getValue());
      }
    }
    return out;
  }

  /** Lit ports reached by naval transport: port -> sea zones crossed (16.3). */
  private static final java.util.Map<String, String> sea = new LinkedHashMap<>();
  private static final java.util.Map<String, String> armedSea = new LinkedHashMap<>();

  private static String firstBlock(String mover, Data.Space s, List<GamePiece> f) {
    for (String n : s.adjacent) {
      final Data.Space to = Data.SPACES.get(n);
      if (to == null) continue;
      if (s.passes.contains(n) && Actions.cp() < 2) continue;
      final String b = Land.moveBlock(mover, s, to, f);
      if (!b.isEmpty()) return "No legal move: " + b;
    }
    return "No legal move: not enough CP (13.1).";
  }

  static void arm(Data.Space s, String which, java.util.Map<String, Integer> to) { arm(s, which, to, "move"); }

  private static String springShown = "";

  /**
   * Spring deployment lit as Winter and movement are (Mark, 2026-12-12: "spring deployment could be shown by
   * highlighting"): when the person's own deployment comes up, the capital with the largest formation and every space
   * that formation may reach are lit at once; a click on a lit space deploys it there (10). Esc or a click elsewhere
   * puts the lights out; a click on the capital then gives the checklist of units, as before. Once per power a turn.
   */
  static void springPreview() {
    if (stale()) {   // Mark, 2026-12-14: the deployment lights stayed after the phase was over
      if (javax.swing.SwingUtilities.isEventDispatchThread()) disarm();
      else javax.swing.SwingUtilities.invokeLater(() -> { if (stale()) disarm(); });
      return;
    }
    if (!Engine.enforced() || !"Spring Deployment".equals(Engine.prop("Phase")) || armed()) return;
    final String pw = Spring.next();
    final String key = Engine.turn() + ":" + pw;
    if (pw.isEmpty() || key.equals(springShown) || !Engine.mine(pw) || (Bot.plays(pw) && !Engine.mine(pw))) return;
    final java.util.Map<String, java.util.Map<String, Integer>> byCap = new LinkedHashMap<>();
    for (String[] o : Spring.choices()) {
      if (o.length < 5 || !"deploy".equals(o[1]) || !Spring.BEST.equals(o[4])) continue;
      byCap.computeIfAbsent(o[2], k -> new LinkedHashMap<>()).put(o[3], 1);
    }
    springShown = key;
    Data.Space cap = null;
    int most = -1;
    for (String c : byCap.keySet()) {   // two capitals (the Hapsburgs): the one with the larger formation
      final Data.Space s = Data.SPACES.get(c);
      final int n = Land.formationUnits(Land.army(s, pw, null));
      if (n > most) { most = n; cap = s; }
    }
    if (cap == null) return;
    final Data.Space from = cap;
    final java.util.Map<String, Integer> to = byCap.get(cap.name);
    javax.swing.SwingUtilities.invokeLater(() -> { if (!armed()) arm(from, Spring.BEST, to, "deploy"); });
  }

  private static String armedFor = "";   // the power whose Spring Deployment is lit

  /** Lights left from a step that is over: a deployment once that power has deployed or the phase ended, Winter after Winter. */
  static boolean stale() {
    if (!armed()) return false;
    if ("deploy".equals(action)) return !"Spring Deployment".equals(Engine.phase()) || !Spring.next().equals(armedFor);
    if ("winter".equals(action)) return !"Winter".equals(Engine.phase());
    return false;
  }

  static void arm(Data.Space s, String which, java.util.Map<String, Integer> to, String act) {
    final Map m = Engine.map(Religion.EUROPE);
    if (m == null) return;
    disarm();
    from = s;
    ids = which;
    action = act;
    armedFor = "deploy".equals(act) ? Spring.next() : "";
    lit.putAll(to);
    armedSea.clear();
    if ("move".equals(act)) for (String n : to.keySet()) if (sea.containsKey(n)) armedSea.put(n, sea.get(n));
    picker = new Picker(m);
    lights = new Lights();
    m.pushMouseListener(picker);
    m.addDrawComponent(lights);
    m.getView().addKeyListener(picker.keys);
    m.getView().requestFocusInWindow();
    m.repaint();
    // a hint on the status row, not in the log: the lit spaces show the choice (Fable review U7)
    Guide.hint("Click a lit space to " + ("deploy".equals(act) ? "deploy" : "winter".equals(act) ? "send them" : "move") + " there; Esc cancels.");
  }

  static void disarm() {
    final Map m = Engine.map(Religion.EUROPE);
    if (m != null && picker != null) {
      m.popMouseListener();
      m.getView().removeKeyListener(picker.keys);
    }
    if (m != null && lights != null) m.removeDrawComponent(lights);
    picker = null;
    lights = null;
    lit.clear();
    from = null;
    if (m != null) m.repaint();
  }

  static boolean armed() { return picker != null; }

  static java.util.Set<String> lit() { return lit.keySet(); }

  /** The click that picks the destination (or cancels). */
  private static final class Picker extends MouseAdapter {
    final Map map;
    final java.awt.event.KeyAdapter keys = new java.awt.event.KeyAdapter() {
      @Override public void keyPressed(KeyEvent e) { if (e.getKeyCode() == KeyEvent.VK_ESCAPE) disarm(); }
    };
    Picker(Map m) { map = m; }

    @Override public void mouseReleased(MouseEvent e) {
      final Point pt = e.getPoint();     // pushed listeners get map coordinates
      final Data.Space to = HisMover.spaceAt(pt, 60);
      final Data.Space f = from;
      final String which = ids, act = action;
      final boolean ok = to != null && lit.containsKey(to.name);
      final String route = to == null ? null : armedSea.get(to.name);
      disarm();
      if (!ok) return;
      if ("move".equals(act) && route != null) Guide.run("transport", f.name, route, to.name, which);   // 16.3
      else Guide.run(act, f.name, to.name, which);
      // Mark, 2026-12-10: control should be easy: once the units are there, offer taking control of the space at once
      // (12.2, 1 CP), by the space, instead of the player looking for the marker
      if ("move".equals(act) && HisMenu.controlStep(to) != null)
        javax.swing.SwingUtilities.invokeLater(() -> HisMenu.spaceMenu(to, map.mapToComponent(new Point(to.x, to.y))));
    }
  }

  /** Rings round the lit spaces: a bright fill and a thick ring with a black edge, so they stand out on any part of the
   *  map (Mark, 2026-12-10: "more obvious highlighting colour"). Magenta: 1 CP; yellow: 2 CP (over a pass); cyan: from. */
  static final Color ONE = new Color(255, 0, 220), TWO = new Color(255, 230, 0), FROM = new Color(0, 220, 255);

  /** A ring round a space (MoveTool's lights and ChoiceLights). */
  static void ring(Graphics2D g2, Map map, Data.Space s, Color col, double z) {
    final Point c = map.mapToDrawing(new Point(s.x, s.y), map.getView().getGraphicsConfiguration().getDefaultTransform().getScaleX());
    final int r = (int) (72 * z);
    final float w = (float) Math.max(5, 14 * z);
    g2.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 80));
    g2.fillOval(c.x - r, c.y - r, 2 * r, 2 * r);
    g2.setStroke(new BasicStroke(w + (float) Math.max(3, 6 * z)));
    g2.setColor(Color.BLACK);
    g2.drawOval(c.x - r, c.y - r, 2 * r, 2 * r);
    g2.setStroke(new BasicStroke(w));
    g2.setColor(col);
    g2.drawOval(c.x - r, c.y - r, 2 * r, 2 * r);
  }

  private static final class Lights implements Drawable {
    @Override public void draw(Graphics g, Map map) {
      final Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      final double z = map.getZoom() * map.getView().getGraphicsConfiguration().getDefaultTransform().getScaleX();
      for (java.util.Map.Entry<String, Integer> e : lit.entrySet()) {
        final Data.Space s = Data.SPACES.get(e.getKey());
        if (s == null) continue;
        final boolean winter = "winter".equals(action);
        ring(g2, map, s, !winter && e.getValue() == 2 ? TWO : ONE, z);
        if (winter && e.getValue() < 99) {   // the room left in a fortress (Fable review U9): "room 3"
          final Point c = map.mapToDrawing(new Point(s.x, s.y), map.getView().getGraphicsConfiguration().getDefaultTransform().getScaleX());
          final String t = "room " + e.getValue();
          g2.setFont(g2.getFont().deriveFont(Font.BOLD, (float) Math.max(11, 40 * z)));
          final java.awt.FontMetrics fm = g2.getFontMetrics();
          final int tx = c.x - fm.stringWidth(t) / 2, ty = c.y + (int) (72 * z) + fm.getAscent();
          g2.setColor(Color.BLACK);
          g2.fillRect(tx - 3, ty - fm.getAscent(), fm.stringWidth(t) + 6, fm.getHeight());
          g2.setColor(Color.WHITE);
          g2.drawString(t, tx, ty);
        }
      }
      if (from != null) ring(g2, map, from, FROM, z);
      g2.dispose();
    }


    @Override public boolean drawAboveCounters() { return true; }
  }
}
