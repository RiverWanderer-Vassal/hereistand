// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;

import VASSAL.build.module.map.MenuDisplayer;
import VASSAL.counters.GamePiece;
import VASSAL.counters.KeyBuffer;
import VASSAL.counters.Stack;
import VASSAL.tools.swing.SwingUtils;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The right-click menu of every map (in place of Vassal's MenuDisplayer): the legal steps for the piece clicked come
 * first, then the piece's own commands. A card offers its plays (for CP, as an event, as a response or combat card,
 * at the Diet of Worms, in the Diplomacy Phase); a unit or leader offers its moves and the actions in its space. The
 * steps are the turn guide's own choices (Guide.options), so the same legality test serves the guide, the bots, drags
 * and these menus (Mark, 2026-12-09: "It has to be easier to take actions in the legal order").
 */
public class HisMenu extends MenuDisplayer {

  /** On the Europe map: hovering over a control marker says whose it is and what the space was originally (Mark,
   *  2026-12-11: markers fixed in place, changed only by the rules, with a hover note). */
  @Override
  public void addTo(VASSAL.build.Buildable parent) {
    super.addTo(parent);
    if (!(parent instanceof VASSAL.build.module.Map)) return;
    final VASSAL.build.module.Map m = (VASSAL.build.module.Map) parent;
    if (m.getMapName().endsWith(" hand")) { EventGlow.install(m); PowerCardView.install(m); return; }
    if ("Power Cards".equals(m.getMapName()) || "Religious Struggle".equals(m.getMapName())) SlotPeek.install(m);
    if (!Religion.EUROPE.equals(m.getMapName()) && !"Power Cards".equals(m.getMapName())) return;
    if ("Power Cards".equals(m.getMapName())) m.addDrawComponent(new RulerCards());
    javax.swing.ToolTipManager.sharedInstance().registerComponent(m.getView());
    m.getView().addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
      @Override public void mouseMoved(MouseEvent e) {
        String tip = null;
        try { tip = noteAt(m, m.componentToMap(e.getPoint())); }
        catch (RuntimeException x) { tip = null; }
        if (!java.util.Objects.equals(tip, m.getView().getToolTipText())) m.getView().setToolTipText(tip);
      }
    });
  }

  /** In a hand, a green frame round each card the player may play as its event now (Mark, 2026-12-13); a click on a
   *  card then offers Event or CP (handClick). Rechecked once a second while the hand is showing. */
  static final class EventGlow implements VASSAL.build.module.map.Drawable {
    static final java.awt.Color GLOW = new java.awt.Color(0, 190, 80);
    private final VASSAL.build.module.Map m;
    private java.util.Set<String> names = new java.util.HashSet<>();

    private EventGlow(VASSAL.build.module.Map m) { this.m = m; }

    static void install(VASSAL.build.module.Map m) {
      final EventGlow g = new EventGlow(m);
      m.addDrawComponent(g);
      new javax.swing.Timer(1000, a -> g.refresh()).start();
    }

    private void refresh() {
      if (!m.getView().isShowing()) return;
      final java.util.Set<String> now = eventCards();
      if (!now.equals(names)) { names = now; m.repaint(); }
    }

    /** The cards a person here may play as their event now. */
    static java.util.Set<String> eventCards() {
      final java.util.Set<String> out = new java.util.HashSet<>();
      try {
        if (Engine.prop("ScenarioKey").isEmpty()) return out;
        for (String[] o : Guide.personOptions()) if (o.length > 3 && "event".equals(o[2])) out.addAll(Arrays.asList(o).subList(3, o.length));
      }
      catch (RuntimeException e) { /* no game yet */ }
      return out;
    }

    @Override public void draw(java.awt.Graphics g, VASSAL.build.module.Map map) {
      if (names.isEmpty()) return;
      final java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
      g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
      final double os = map.getView().getGraphicsConfiguration().getDefaultTransform().getScaleX(), z = map.getZoom() * os;
      for (GamePiece p : Engine.pieces(map)) {
        if (!names.contains(Engine.name(p)) || !"card".equals(String.valueOf(p.getProperty("Kind")))) continue;
        final java.awt.Rectangle r = p.boundingBox();
        r.translate(p.getPosition().x, p.getPosition().y);
        final java.awt.Rectangle d = map.mapToDrawing(r, os);
        final float w = (float) Math.max(4, 10 * z);
        g2.setStroke(new java.awt.BasicStroke(w + 3));
        g2.setColor(java.awt.Color.BLACK);
        g2.drawRoundRect(d.x - (int) w, d.y - (int) w, d.width + 2 * (int) w, d.height + 2 * (int) w, (int) (3 * w), (int) (3 * w));
        g2.setStroke(new java.awt.BasicStroke(w));
        g2.setColor(GLOW);
        g2.drawRoundRect(d.x - (int) w, d.y - (int) w, d.width + 2 * (int) w, d.height + 2 * (int) w, (int) (3 * w), (int) (3 * w));
      }
      g2.dispose();
    }

    @Override public boolean drawAboveCounters() { return true; }
  }

  /** The note of the control marker under this map point, or null. Looks at the markers themselves, not the top piece:
   *  a marker lies under the units in its space (Mark, 2026-12-11: no hover note on the key and control markers). */
  static String noteAt(VASSAL.build.module.Map m, Point pt) {
    GamePiece best = null;
    for (GamePiece g : Engine.pieces(m)) {
      if (!"control".equals(String.valueOf(g.getProperty("Kind")))) continue;
      final Point at = g.getPosition();
      final java.awt.Rectangle r = g.boundingBox();
      if (r.width <= 0 || r.height <= 0) r.setBounds(-38, -38, 76, 76);
      if (r.contains(pt.x - at.x, pt.y - at.y)) best = g;
    }
    if (best != null) return controlNote(best);
    // a space with no marker (a home space never taken, a Protestant home space gone Protestant): its facts all the same
    // (Mark, 2026-12-16: "Mouse over on locations does not show the religious side (when protestant)")
    final Data.Space s = Religion.EUROPE.equals(m.getMapName()) ? HisMover.spaceAt(pt, 45) : null;
    return s == null ? null : note(s, null);
  }

  /** A space's facts for the hover note: name, kind, home, controller, religious influence (2.2, 2.3). */
  static String note(Data.Space s, String img) {
    final StringBuilder b = new StringBuilder("<html><table cellpadding=0 cellspacing=4><tr>");
    if (img != null) b.append("<td valign=middle><img src='").append(img).append("'></td>");
    b.append("<td valign=middle>");
    final String kind = "key".equals(s.type) ? "key" : "capital".equals(s.type) ? "capital" : "electorate".equals(s.type) ? "electorate"
                      : "fortress".equals(s.type) ? "fortress" : "space";
    final String home = "Independent".equals(s.home) ? "Independent " + kind : Diplo.adj(s.home) + " home " + kind;
    // Ottoman home spaces never change religion (2.3): no influence shown
    final String faith = "Ottoman".equals(s.home) ? "" : Religion.protestant(s) ? ", Protestant" : ", Catholic";
    b.append("<b>").append(s.name).append("</b><br>").append(home).append("<br>").append(Engine.control(s)).append("-controlled").append(faith);
    // a Protestant home space turned Protestant stays under Hapsburg control until the Schmalkaldic League (21.6)
    if ("Protestant".equals(s.home) && Religion.protestant(s) && "Hapsburg".equals(Engine.control(s)) && !"true".equals(Engine.prop("Schmalkaldic")))
      b.append("<br><i>Hapsburg control until the Schmalkaldic League (21.6)</i>");
    return b.append("</td></tr></table></html>").toString();
  }

  /** "Hapsburg key control marker (Catholic side). Belgrade: an Ottoman home key, now Hapsburg-controlled." */
  static String controlNote(GamePiece p) {
    // the marker's own picture and the facts, no filler (Mark, 2026-12-12)
    final String n = Engine.name(p);
    final Data.Space s = Data.SPACES.get(String.valueOf(p.getProperty("LocationName")));
    final String img = picture(p);
    if (s != null) return note(s, img);   // religion from the board, not the marker's name (2.3, 2.4)
    final StringBuilder b = new StringBuilder("<html><table cellpadding=0 cellspacing=4><tr>");
    if (img != null) b.append("<td valign=middle><img src='").append(img).append("'></td>");
    b.append("<td valign=middle>");
    b.append(n.replace(" (Protestant)", "")).append(" marker, placed when this power takes a key");
    return b.append("</td></tr></table></html>").toString();
  }

  /** A file URL for a piece's picture as drawn on the map (cached per marker face). */
  private static final java.util.Map<String, String> PICS = new java.util.HashMap<>();

  private static String picture(GamePiece p) {
    // the face shown, not only the marker: a Hapsburg control marker's Protestant side is a different picture (Mark,
    // 2026-12-16: Brandenburg, Protestant, hovered with the Catholic side's picture)
    final String key = Engine.name(p) + "|" + p.getName();
    return PICS.computeIfAbsent(key, k -> {
      try {
        final java.awt.Rectangle r = p.boundingBox();
        if (r.width <= 0 || r.height <= 0) return null;
        final double sc = Math.min(1.0, 44.0 / Math.max(r.width, r.height));
        final java.awt.image.BufferedImage im = new java.awt.image.BufferedImage((int) Math.ceil(r.width * sc), (int) Math.ceil(r.height * sc),
                                                                                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        final java.awt.Graphics2D g = im.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        p.draw(g, (int) Math.round(-r.x * sc), (int) Math.round(-r.y * sc), null, sc);
        g.dispose();
        final java.io.File f = java.io.File.createTempFile("his-marker-", ".png");
        f.deleteOnExit();
        javax.imageio.ImageIO.write(im, "png", f);
        return f.toURI().toURL().toString();
      }
      catch (Exception e) { return null; }
    });
  }


  private Point pressedAt;

  @Override
  public void mousePressed(MouseEvent e) {
    pressedAt = e.getPoint();
    super.mousePressed(e);
  }

  /** A plain left click on a space with a stack the active power may move (Mark's test report, 2026-12-10: "Too hard
   *  to select and move a stack"): its other steps first if it has any, else the checklist of units to move straight
   *  away; then the lit destinations (MoveTool). A drag is not a click: the mover handles it. */
  @Override
  public void mouseReleased(MouseEvent e) {
    super.mouseReleased(e);
    if (e.isConsumed() || !javax.swing.SwingUtilities.isLeftMouseButton(e) || e.isShiftDown() || e.isControlDown() || e.isMetaDown()) return;
    if (pressedAt != null && pressedAt.distance(e.getPoint()) <= 4 && map.getMapName().endsWith(" hand")) {
      GamePiece c = map.findPiece(e.getPoint(), targetSelector);
      if (c instanceof Stack) c = ((Stack) c).topPiece();
      if (c != null && "card".equals(String.valueOf(c.getProperty("Kind")))) { e.consume(); handClick(c, e.getPoint()); }
      return;
    }
    if (pressedAt == null || pressedAt.distance(e.getPoint()) > 4 || !Religion.EUROPE.equals(map.getMapName()) || MoveTool.armed()) return;
    // a space lit as one to pick for the open step: its picks, whatever lies on it (an enemy's units, an unrest
    // marker or a reformer on top used to swallow the click)
    final Data.Space lit = HisMover.spaceAt(e.getPoint(), 45);
    if (ChoiceLights.picking(lit) && pickMenu(lit, map.mapToComponent(e.getPoint()))) { e.consume(); return; }
    GamePiece p = map.findPiece(e.getPoint(), targetSelector);
    if (p instanceof Stack) p = ((Stack) p).topPiece();
    if (p == null || "control".equals(String.valueOf(p.getProperty("Kind")))) {
      // a click on a control marker or an empty space: the steps that name the space (take control, remove unrest...),
      // so nobody has to drag a marker (Mark, 2026-12-10)
      final Data.Space at = p == null ? HisMover.spaceAt(e.getPoint(), 45) : Data.SPACES.get(String.valueOf(p.getProperty("LocationName")));
      if (at != null) spaceMenu(at, map.mapToComponent(e.getPoint()));
      return;
    }
    if (Naval.isNaval(p) || Naval.isNavalLeader(p)) {   // ships: their naval steps where they are (Mark, 2026-12-13: Istanbul)
      navalMenu(p, map.mapToComponent(e.getPoint()));
      return;
    }
    if (!(Land.isUnit(p) || Land.isLeader(p))) return;
    final Data.Space here = Data.SPACES.get(String.valueOf(p.getProperty("LocationName")));
    final String mover = MoveTool.mover(here);
    if (mover == null) return;
    final List<String[]> acts = new ArrayList<>(of(p));
    acts.removeIf(o -> "deploy".equals(o[2]));   // spring deployment: the checklist is the way to choose (10)
    if (acts.isEmpty()) { javax.swing.SwingUtilities.invokeLater(() -> MoveTool.choose(here, mover)); return; }
    final JPopupMenu pop = new JPopupMenu();
    final JMenuItem mv = new JMenuItem(moveLabel(here));
    mv.addActionListener(a -> MoveTool.choose(here, mover));
    pop.add(mv);
    pop.addSeparator();
    for (JMenuItem it : items(acts)) pop.add(it);
    final Point sp = map.mapToComponent(e.getPoint());
    pop.show(map.getView(), sp.x, sp.y);
  }

  private static String moveLabel(Data.Space here) {
    return ("Winter".equals(Engine.prop("Phase")) ? "Winter: send home from " : "Spring Deployment".equals(Engine.prop("Phase")) ? "Spring deployment from " : "Move from ") + here.name + "...";
  }

  @Override
  protected void maybePopup(MouseEvent e, boolean once) {
    if (!SwingUtils.isContextMouseButtonDown(e) && !e.isPopupTrigger()) { super.maybePopup(e, once); return; }
    GamePiece p = map.findPiece(e.getPoint(), targetSelector);
    if (p instanceof Stack) p = ((Stack) p).topPiece();
    if (p != null && Pool.inPool(p) && !Pool.otherSide(p).isEmpty()) {   // a force pool counter: turn it over (5.2)
      e.consume();
      if (e.getID() != MouseEvent.MOUSE_PRESSED) return;
      final GamePiece piece = p;
      final JPopupMenu pop = new JPopupMenu();
      final JMenuItem it = new JMenuItem("Turn over to " + Pool.otherSide(p));
      it.addActionListener(a -> GameModule.getGameModule().sendAndLog(Pool.flip(piece)));
      pop.add(it);
      final Point s = map.mapToComponent(e.getPoint());
      pop.show(map.getView(), s.x, s.y);
      return;
    }
    if (p == null && Religion.EUROPE.equals(map.getMapName())) {   // a space with no piece: the steps that name it
      final Data.Space at = HisMover.spaceAt(e.getPoint(), 45);
      final List<String[]> here = at == null ? new ArrayList<>() : ofSpace(at);
      final String mover = at == null ? null : MoveTool.mover(at);
      if (!here.isEmpty() || mover != null) {
        e.consume();
        if (e.getID() != MouseEvent.MOUSE_PRESSED) return;
        final JPopupMenu pop = new JPopupMenu(at.name);
        final JMenuItem title = new JMenuItem(at.name);
        title.setEnabled(false);
        pop.add(title);
        pop.addSeparator();
        if (mover != null) {
          final JMenuItem mv = new JMenuItem(moveLabel(at));
          mv.addActionListener(a -> MoveTool.choose(at, mover));
          pop.add(mv);
        }
        for (JMenuItem it : items(here)) pop.add(it);
        final Point sp = map.mapToComponent(e.getPoint());
        pop.show(map.getView(), sp.x, sp.y);
        return;
      }
    }
    if (p != null && Religion.EUROPE.equals(map.getMapName()) && (Naval.isNaval(p) || Naval.isNavalLeader(p)) && of(p).isEmpty()) {
      final String loc = Naval.where(p);
      if (!loc.isEmpty() && (!ofLoc(loc).isEmpty() || Guide.personOptions().stream().anyMatch(o -> o.length > 3 && "spend".equals(o[2]) && "Naval move".equals(o[3])))) {
        e.consume();
        if (e.getID() == MouseEvent.MOUSE_PRESSED) navalMenu(p, map.mapToComponent(e.getPoint()));
        return;
      }
    }
    final List<String[]> acts = p == null ? new ArrayList<>() : of(p);
    // click-to-move: the checklist of units and leaders in the space, then the lit destinations (MoveTool; 13.1)
    final Data.Space here = p == null || !Religion.EUROPE.equals(map.getMapName()) ? null
      : Data.SPACES.get(String.valueOf(p.getProperty("LocationName")));
    final String mover = (p != null && (Land.isUnit(p) || Land.isLeader(p))) ? MoveTool.mover(here) : null;
    if (acts.isEmpty() && mover == null) { super.maybePopup(e, once); return; }
    e.consume();
    if (e.getID() != MouseEvent.MOUSE_PRESSED) return;     // one menu a click (the release would open a second)
    JPopupMenu pop = MenuDisplayer.createPopup(p, true);
    if (pop == null) pop = new JPopupMenu();
    int i = 0;
    if (mover != null) {
      final JMenuItem mv = new JMenuItem(moveLabel(here));
      mv.addActionListener(a -> MoveTool.choose(here, mover));
      pop.insert(mv, i++);
    }
    i = cardPlays(pop, p, acts, i);
    for (JMenuItem it : items(acts)) pop.insert(it, i++);
    if (pop.getComponentCount() > i) pop.insert(new JPopupMenu.Separator(), i);
    if (!KeyBuffer.getBuffer().contains(p)) { KeyBuffer.getBuffer().clear(); KeyBuffer.getBuffer().add(p); }
    final Point s = map.mapToComponent(e.getPoint());
    pop.show(map.getView(), s.x, s.y);
  }

  /** A card's two plays side by side, Event and CP, at row i of the menu; the rows used are taken out of acts. */
  static int cardPlays(JPopupMenu pop, GamePiece p, List<String[]> acts, int i) {
    // a card's two plays side by side, Event and CP, each greyed with its reason when it can't be played (Fable review
    // U2: cards were played for CP, undone and replayed as events 17 times in one game)
    final String why = p == null ? "" : eventWhyNot(p, acts);
    // the event's plays: one, or Six Wives of Henry VIII's options (war on France, the Hapsburgs or Scotland, or the
    // marriage from Turn 2; card 3, 21.3), chosen from a list under the Event button
    final List<String[]> evs = new ArrayList<>();
    for (String[] o : acts) if (isEvent(o[1])) evs.add(o);
    final String[] ev = evs.isEmpty() ? null : evs.get(0),
                   cp = acts.stream().filter(o -> "cp".equals(o[1])).findFirst().orElse(null);
    if (p != null && "card".equals(String.valueOf(p.getProperty("Kind"))) && (ev != null || cp != null)) {
      final JPopupMenu menu = pop;
      final javax.swing.JPanel two = new javax.swing.JPanel(new java.awt.GridLayout(1, 2, 6, 0));
      two.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 6, 4, 6));
      final javax.swing.JButton eb = new javax.swing.JButton("<html><center><b>Event</b></center></html>");
      eb.setEnabled(ev != null);
      eb.setToolTipText(ev != null ? "Play " + Engine.name(p) + " as its event" : why.isEmpty() ? "Not playable as an event now" : why);
      if (evs.size() == 1) eb.addActionListener(a -> { menu.setVisible(false); Guide.run(ev[1], Arrays.copyOfRange(ev, 2, ev.length)); });
      else if (evs.size() > 1) {
        final List<JMenuItem> choices = items(evs);
        eb.addActionListener(a -> {
          final java.awt.Component inv = menu.getInvoker();
          final Point at = eb.getLocationOnScreen();
          menu.setVisible(false);
          final JPopupMenu which = new JPopupMenu();
          for (JMenuItem it : choices) which.add(it);
          javax.swing.SwingUtilities.convertPointFromScreen(at, inv);
          which.show(inv, at.x, at.y + eb.getHeight());
        });
      }
      final javax.swing.JButton cb = new javax.swing.JButton("<html><center><b>" + Worms.cp(p) + " CP</b></center></html>");
      cb.setEnabled(cp != null);
      cb.setToolTipText(cp != null ? cp[0] : "Not playable for CP now");
      if (cp != null) cb.addActionListener(a -> { menu.setVisible(false); Guide.run("cp", Arrays.copyOfRange(cp, 2, cp.length)); });
      two.add(eb);
      two.add(cb);
      pop.insert(two, i++);
      acts.removeIf(o -> evs.contains(o) || o == cp);
    }
    else if (!why.isEmpty()) {   // the event can't happen now: say so, greyed, with the reason on hover
      final JMenuItem no = new JMenuItem("Play as an event (not now)");
      no.setEnabled(false);
      no.setToolTipText(why);
      pop.insert(no, i++);
    }
    return i;
  }

  /** A plain left click on a card in a hand: the Event | CP choice at once (Mark, 2026-12-13: "highlight cards that can
   *  be used as Event, then prompt event or CP when the card is selected"). */
  private void handClick(GamePiece p, Point mapPt) {
    final List<String[]> acts = of(p);
    if (acts.isEmpty()) {
      final String why = eventWhyNot(p, acts);
      Guide.hint(why.isEmpty() ? Engine.name(p) + " can't be played now." : why);
      return;
    }
    final JPopupMenu pop = new JPopupMenu();
    final JMenuItem title = new JMenuItem(Engine.name(p));
    title.setEnabled(false);
    pop.add(title);
    int i = cardPlays(pop, p, acts, 1);
    for (JMenuItem it : items(acts)) pop.insert(it, i++);
    if (!KeyBuffer.getBuffer().contains(p)) { KeyBuffer.getBuffer().clear(); KeyBuffer.getBuffer().add(p); }
    final Point sp = map.mapToComponent(mapPt);
    pop.show(map.getView(), sp.x, sp.y);
  }

  /** The open step's picks that name this space ({label, action, args...}; ChoiceLights.pickSpaces), with the step's
   *  own wording ("Unrest in Mainz", "1 regular in Edirne", "Hapsburg mercenaries in Milan"). */
  static List<String[]> picksAt(Data.Space at) {
    final List<String[]> out = new ArrayList<>();
    for (String[] o : Guide.personOptions()) {
      if (!ChoiceLights.pickSpaces(o).contains(at.name)) continue;
      final String[] r = new String[o.length - 1];
      r[0] = "spend".equals(o[2]) ? "Remove unrest in " + at.name + " (1 CP)" : o[1];
      System.arraycopy(o, 2, r, 1, o.length - 2);
      out.add(r);
    }
    return out;
  }

  /** A click on a lit space: the picks it offers, as a menu by the pointer (false if it has none). */
  static boolean pickMenu(Data.Space at, Point where) {
    final List<String[]> here = picksAt(at);
    final VASSAL.build.module.Map m = Engine.map(Religion.EUROPE);
    if (here.isEmpty() || m == null) return false;
    final JPopupMenu pop = new JPopupMenu(at.name);
    final JMenuItem title = new JMenuItem(at.name);
    title.setEnabled(false);
    pop.add(title);
    pop.addSeparator();
    for (String[] a : here) pop.add(Guide.item(a[0], a[1], Arrays.copyOfRange(a, 2, a.length)));
    pop.add(new JMenuItem("Not now"));
    pop.show(m.getView(), where.x, where.y);
    return true;
  }

  /** The steps that name a space, as a menu at a point of the map view (nothing if there are none). */
  static void spaceMenu(Data.Space at, Point where) {
    final List<String[]> here = ofSpace(at);
    final String mover = MoveTool.mover(at);   // the space's own units and leaders too (Mark: none offered at Rhodes in Winter)
    if (here.isEmpty() && mover == null) return;
    final VASSAL.build.module.Map m = Engine.map(Religion.EUROPE);
    if (m == null) return;
    final JPopupMenu pop = new JPopupMenu(at.name);
    final JMenuItem title = new JMenuItem(at.name);
    title.setEnabled(false);
    pop.add(title);
    pop.addSeparator();
    if (mover != null) {
      final JMenuItem mv = new JMenuItem(moveLabel(at));
      mv.addActionListener(a -> MoveTool.choose(at, mover));
      pop.add(mv);
    }
    for (JMenuItem it : items(here)) pop.add(it);
    final JMenuItem no = new JMenuItem("Not now");
    pop.add(no);
    pop.show(m.getView(), where.x, where.y);
  }

  /**
   * A click on a naval unit or naval leader: the naval steps for its port or sea zone (16.1), found from where it is on
   * the map (Naval.where), not from the space name Vassal gives it: a ship in a port stack under or beside land units,
   * or in a sea zone, has no space of its own (Mark, 2026-12-13: "click method for designating a naval move does not
   * work on Istanbul"). With no Naval Move under way, offer to start one (1 CP), then the moves.
   */
  static void navalMenu(GamePiece p, Point where) {
    final String loc = Naval.where(p);
    final VASSAL.build.module.Map m = Engine.map(Religion.EUROPE);
    if (loc.isEmpty() || m == null) return;
    final List<String[]> here = ofLoc(loc);
    final boolean start = here.isEmpty() && Guide.personOptions().stream().anyMatch(o -> o.length > 3 && "spend".equals(o[2]) && "Naval move".equals(o[3]));
    if (here.isEmpty() && !start) return;
    final JPopupMenu pop = new JPopupMenu(loc);
    final JMenuItem title = new JMenuItem(loc);
    title.setEnabled(false);
    pop.add(title);
    pop.addSeparator();
    if (start) {
      final JMenuItem nm = new JMenuItem("Naval move from " + loc + " (1 CP)...");
      nm.addActionListener(a -> {
        Guide.run("spend", "Naval move");
        javax.swing.SwingUtilities.invokeLater(() -> { if (!ofLoc(loc).isEmpty()) navalMenu(p, where); });
      });
      pop.add(nm);
    }
    for (JMenuItem it : items(here)) pop.add(it);
    pop.add(new JMenuItem("Not now"));
    pop.show(m.getView(), where.x, where.y);
  }

  /** The guide's choices that name this port or sea zone (moves of land units left out). */
  static List<String[]> ofLoc(String loc) {
    final List<String[]> out = new ArrayList<>();
    for (String[] o : Guide.personOptions()) {
      if ("move".equals(o[2]) || !Arrays.asList(o).subList(3, o.length).contains(loc)) continue;
      final String[] r = new String[o.length - 1];
      r[0] = text(o, false);
      System.arraycopy(o, 2, r, 1, o.length - 2);
      out.add(r);
    }
    return out;
  }

  /** The person's "Control unfortified space" step for this space now (12.2), or null. */
  static String[] controlStep(Data.Space at) {
    for (String[] o : ofSpace(at)) if (o.length > 2 && "Control unfortified space".equals(o[2])) return o;
    return null;
  }

  /** The guide's choices that name this space (build, control, attempts...), moves left out: {menu text, action, args...}. */
  static List<String[]> ofSpace(Data.Space at) {
    final List<String[]> out = new ArrayList<>();
    for (String[] o : Guide.personOptions()) {
      if ("move".equals(o[2]) || !Arrays.asList(o).subList(3, o.length).contains(at.name)) continue;
      final String[] r = new String[o.length - 1];
      r[0] = text(o, false);
      System.arraycopy(o, 2, r, 1, o.length - 2);
      out.add(r);
    }
    return out;
  }

  /** The guide's choices that name this piece: {menu text, action, args...}. */
  static List<String[]> of(GamePiece p) {
    final String name = Engine.name(p), id = p.getId();
    final String kind = String.valueOf(p.getProperty("Kind"));
    final boolean card = "card".equals(kind);
    final Data.Space at = card ? null : Data.SPACES.get(String.valueOf(p.getProperty("LocationName")));
    final List<String[]> out = new ArrayList<>();
    for (String[] o : Guide.personOptions()) {
      final List<String> args = Arrays.asList(o).subList(3, o.length);
      boolean mine = false;
      for (String a : args) {
        if (card && a.equals(name)) mine = true;
        // Six Wives of Henry VIII's declaration of war names its target, not the card (card 3; Mark, 2026-12-16:
        // "England want to home card for DoW !!!!!! Module not allowing this")
        if (card && "sixwives".equals(o[2]) && name.startsWith("3 Six Wives")) mine = true;
        if (!card && id != null && Arrays.asList(a.split(",")).contains(id)) mine = true;
      }
      if (!mine && at != null && !card && (Land.isUnit(p) || "control".equals(kind)) && args.contains(at.name) && !"move".equals(o[2])) mine = true;
      if (!mine) continue;
      final String[] r = new String[o.length - 1];
      r[0] = text(o, card);
      System.arraycopy(o, 2, r, 1, o.length - 2);
      out.add(r);
    }
    return out;
  }

  /** Why this card in the active power's hand can't be played as an event now, when its other plays are offered; else "". */
  static String eventWhyNot(GamePiece p, List<String[]> acts) {
    if (!"card".equals(String.valueOf(p.getProperty("Kind"))) || !Engine.enforced()) return "";
    if (acts.stream().noneMatch(o -> "cp".equals(o[1])) || acts.stream().anyMatch(o -> isEvent(o[1]))) return "";
    final String pw = Actions.active();
    if (!Actions.eventCards(pw).contains(p)) return "";
    final int num = Engine.cardNumber(p);
    if (num == 102 || num == 109) return Engine.name(p) + " is played as an event only in the Spring Deployment Phase (6.1).";
    return Events.block(num, pw);
  }

  /** A play of the card as its event: "event", or Six Wives of Henry VIII's declaration of war (card 3, 21.3). */
  static boolean isEvent(String action) { return "event".equals(action) || "sixwives".equals(action); }

  private static String text(String[] o, boolean card) {
    if (card && "cp".equals(o[2])) return "Play for CP: " + o[1];
    if (card && "sixwives".equals(o[2])) return "Event: war on " + (o.length > 3 ? o[3] : "") + ", then 5 CP";
    if (card && "event".equals(o[2])) return o[1].startsWith("3 Six Wives") ? "Event: advance Henry's marriage" : "Play as an event";
    final String[] path = o[0].split(" > ");
    int k = path.length - 1;
    // "French language zone (17)" is only the long list's grouping (17 spaces), not the step: name the step itself,
    // "Raise regular troop in Paris" (Mark, 2026-12-13: the menu said neither that it builds a unit nor which)
    while (k > 0 && (path[k].matches(".* language zone \\(\\d+\\)") || path[k].matches("Spaces outside the language zones \\(\\d+\\)"))) k--;
    final String last = path[k].replaceFirst("^[A-Za-z]+: ", "");
    if (k < path.length - 1) {
      final java.util.regex.Matcher m = java.util.regex.Pattern.compile("(.*) \\((\\d+ CP)\\)$").matcher(last);
      return m.matches() ? m.group(1) + " in " + o[1] + " (" + m.group(2) + ")" : last + " in " + o[1];
    }
    return last.isEmpty() ? o[1] : last + ": " + o[1];
  }

  /** Long lists (a formation's moves) go in submenus by their first part. */
  private static List<JMenuItem> items(List<String[]> acts) {
    final Map<String, List<String[]>> groups = new LinkedHashMap<>();
    for (String[] a : acts) {
      final int c = a[0].indexOf(": ");
      groups.computeIfAbsent(acts.size() > 8 && c > 0 ? a[0].substring(0, c) : "", k -> new ArrayList<>()).add(a);
    }
    final List<JMenuItem> out = new ArrayList<>();
    for (Map.Entry<String, List<String[]>> g : groups.entrySet()) {
      if (g.getKey().isEmpty() || g.getValue().size() == 1) {
        for (String[] a : g.getValue()) out.add(Guide.item(a[0], a[1], Arrays.copyOfRange(a, 2, a.length)));
        continue;
      }
      final JMenu m = new JMenu(g.getKey());
      for (String[] a : g.getValue()) m.add(Guide.item(a[0].substring(g.getKey().length() + 2), a[1], Arrays.copyOfRange(a, 2, a.length)));
      out.add(m);
    }
    return out;
  }
}
