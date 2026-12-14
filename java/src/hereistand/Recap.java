// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
/*
 * Here I Stand module. Game code under the Fan Module Source Licence 1.0; see LICENSE.
 */
package hereistand;

import VASSAL.counters.GamePiece;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Start-of-impulse summary (Mark, 2026-12-11): what changed for the player's power since the end of its last impulse:
 * spaces lost or taken, unrest, units, squadrons and leaders lost or back, cards in and out of hand, victory points,
 * wars, peace and alliances, sieges, and the Protestant spaces. Kept on this computer only (it reads the board and the
 * player's own hand, which only this computer sees); nothing goes into the game or the log, so undo is unaffected.
 */
final class Recap {
  private Recap() { }

  /** The board as it stood when each of this computer's powers last finished a step of its own. */
  private static final Map<String, Map<String, String>> SNAP = new HashMap<>();
  /** Whether each power had a step of its own at the last look, and the summary for the step now under way. */
  private static final Map<String, Boolean> OWN = new HashMap<>();
  private static final Map<String, List<String>> TEXT = new HashMap<>();

  /**
   * Called by the "Your choice" window twice a second with this computer's powers and whether each has a step of its
   * own now (its impulse, its turn in a Diplomacy segment, its Spring Deployment, its Winter). When a power's own step
   * ends, the board is pictured; when its next one starts, the summary lists what changed in between (Mark,
   * 2026-12-11: peace terms before your own declarations of war, others' declarations before Spring Deployment).
   */
  static void track(Map<String, Boolean> own) {
    for (Map.Entry<String, Boolean> e : own.entrySet()) {
      final String p = e.getKey();
      final boolean was = OWN.getOrDefault(p, false), is = e.getValue();
      if (!SNAP.containsKey(p)) { SNAP.put(p, snapshot(p)); OWN.put(p, is); continue; }   // first look: no summary
      if (was && !is) { SNAP.put(p, snapshot(p)); TEXT.remove(p); if (RINGS.remove(p) != null) repaint(); }
      if (!was && is) { TEXT.put(p, diff(p, SNAP.get(p), snapshot(p))); repaint(); }
      OWN.put(p, is);
    }
  }

  /** The spaces whose control changed since the power's last own step: ringed on the map during its step. */
  private static final Map<String, java.util.Set<String>> RINGS = new HashMap<>();

  static java.util.Set<String> ringed() {
    final java.util.Set<String> out = new java.util.TreeSet<>();
    for (Map.Entry<String, Boolean> e : OWN.entrySet()) if (Boolean.TRUE.equals(e.getValue()) && RINGS.containsKey(e.getKey())) out.addAll(RINGS.get(e.getKey()));
    return out;
  }

  private static void repaint() {
    final VASSAL.build.module.Map eu = Engine.map(Religion.EUROPE);
    if (eu != null && eu.getView() != null) eu.getView().repaint();
  }

  /** The rings on the Europe map. */
  static final class Rings implements VASSAL.build.module.map.Drawable {
    @Override public boolean drawAboveCounters() { return true; }
    @Override public void draw(java.awt.Graphics g0, VASSAL.build.module.Map m) {
      final java.util.Set<String> r = ringed();
      if (r.isEmpty()) return;
      final java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
      try {
        final double os = g.getDeviceConfiguration().getDefaultTransform().getScaleX();
        final double z = m.getZoom() * os;
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        final int rad = (int) Math.round(62 * z);
        for (String n : r) {
          final Data.Space s = Data.SPACES.get(n);
          if (s == null) continue;
          final java.awt.Point p = m.mapToDrawing(new java.awt.Point(s.x, s.y), os);
          g.setColor(new java.awt.Color(0, 0, 0, 150));
          g.setStroke(new java.awt.BasicStroke((float) Math.max(3, 9 * z)));
          g.drawOval(p.x - rad, p.y - rad, 2 * rad, 2 * rad);
          g.setColor(new java.awt.Color(0xff, 0x8c, 0x00));
          g.setStroke(new java.awt.BasicStroke((float) Math.max(2, 6 * z), java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND, 1f,
                                               new float[] {(float) (18 * z), (float) (10 * z)}, 0f));
          g.drawOval(p.x - rad, p.y - rad, 2 * rad, 2 * rad);
        }
      }
      finally { g.dispose(); }
    }
  }

  /** The summary for the power's own step now under way, or null. */
  static List<String> lines(String me) { return Boolean.TRUE.equals(OWN.get(me)) ? TEXT.get(me) : null; }

  // ------------------------------------------------------------------ the picture

  static Map<String, String> snapshot(String me) {
    final Map<String, String> m = new LinkedHashMap<>();
    m.put("scenario", Engine.prop("ScenarioKey"));   // empty before the set-up
    m.put("events", Engine.prop("PlayedThisTurn"));  // events, Response and Combat cards played this turn, by power
    for (Data.Space s : Data.SPACES.values()) {
      final String c = Engine.control(s);
      m.put("ctl:" + s.name, c);
      if (me.equals(c) && Religion.unrest(s)) m.put("unrest:" + s.name, "1");
    }
    int land = 0, naval = 0;
    final TreeSet<String> leaders = new TreeSet<>();
    final VASSAL.build.module.Map eu = Engine.map(Religion.EUROPE);
    if (eu != null) for (GamePiece g : Engine.pieces(eu)) {
      if (Land.isUnit(g) && me.equals(Land.owner(g))) land += Land.strength(g);
      else if (Naval.isNaval(g) && me.equals(Naval.owner(g))) naval++;   // squadrons and corsairs
      else if (Land.isLeader(g) && me.equals(Data.LEADERS.get(Engine.name(g)).power)) leaders.add(Engine.name(g));
    }
    m.put("land", String.valueOf(land));
    m.put("naval", String.valueOf(naval));
    m.put("leaders", String.join(",", leaders));
    final TreeSet<String> hand = new TreeSet<>();
    try { for (GamePiece g : Cards.hand(me)) hand.add(Engine.name(g)); } catch (RuntimeException e) { /* no hand window */ }
    m.put("hand", String.join("\u0001", hand));
    for (String p : Data.MAJORS) {
      m.put("vp:" + p, String.valueOf(VP.total(p)));
      if (p.equals(me)) continue;
      m.put("war:" + p, String.valueOf(Land.atWar(me, p)));
      m.put("ally:" + p, String.valueOf(Land.allied(me, p)));
    }
    for (String x : Minor.MINORS) {                        // minor powers' allies and wars (22.2, 22.4; Mark: "when there's an intervention, I need to know")
      m.put("minor:" + x, Minor.ally(x));
      m.put("mwar:" + x, String.valueOf(Land.atWar(me, x)));
    }
    for (String e : Engine.prop("Besieged").split(";")) {
      final String[] f = e.split(":");
      if (f.length == 2) {
        final Data.Space s = Data.SPACES.get(f[0]);
        if (s != null && me.equals(Engine.control(s))) m.put("siege:" + f[0], f[1]);
      }
    }
    for (String x : Data.MAJORS) for (String y : Data.MAJORS) {   // wars between the other powers
      if (x.compareTo(y) >= 0 || x.equals(me) || y.equals(me)) continue;
      m.put("owar:" + x + "|" + y, String.valueOf(Land.atWar(x, y)));
    }
    m.put("prot", String.valueOf(VP.protestantSpaces(true)));
    return m;
  }

  // ------------------------------------------------------------------ what changed

  static List<String> diff(String me, Map<String, String> a, Map<String, String> b) {
    final List<String> out = new ArrayList<>();
    if (a == null) return out;
    if (a.getOrDefault("scenario", "").isEmpty() && !b.getOrDefault("scenario", "").isEmpty()) {
      // the first summary after the set-up: the scenario and the cards dealt, not the whole set-up as changes (Mark)
      out.add("New game: " + Engine.prop("Scenario") + " (Scenario Book).");
      final String h = b.getOrDefault("hand", "");
      out.add(h.isEmpty() ? "No cards in your hand yet." : "Your cards: " + list(List.of(h.split("\u0001", -1))) + ".");
      return out;
    }
    final List<String> lost = new ArrayList<>(), taken = new ArrayList<>(), unrest = new ArrayList<>(), calm = new ArrayList<>();
    final List<String> besieged = new ArrayList<>(), lifted = new ArrayList<>(), elsewhere = new ArrayList<>();
    final java.util.Set<String> ringed = new java.util.TreeSet<>();
    for (Data.Space s : Data.SPACES.values()) {
      final String was = a.get("ctl:" + s.name), is = b.get("ctl:" + s.name);
      if (was == null || was.equals(is)) { /* same */ }
      else if (me.equals(was)) lost.add(s.name + " (to " + Land.the(is) + ")");
      else if (me.equals(is)) taken.add(s.name);
      else elsewhere.add(s.name + " (" + (was.isEmpty() ? "none" : was) + " to " + (is.isEmpty() ? "none" : is) + ")");
      if (was != null && !was.equals(is)) ringed.add(s.name);   // ringed on the map (Mark, 2026-12-12: changes at peace are easy to miss)
      final boolean u0 = a.containsKey("unrest:" + s.name), u1 = b.containsKey("unrest:" + s.name);
      if (!u0 && u1) unrest.add(s.name);
      if (u0 && !u1 && me.equals(is)) calm.add(s.name);
      final String s0 = a.get("siege:" + s.name), s1 = b.get("siege:" + s.name);
      if (s1 != null && !s1.equals(s0)) besieged.add(s.name + " (by " + Land.the(s1) + ")");
      if (s0 != null && s1 == null && me.equals(is)) lifted.add(s.name);
    }
    // cards played by the others as events (Mark, 2026-12-11: "just name BP as played and by which side")
    final List<String> e0 = new ArrayList<>(List.of(a.getOrDefault("events", "").split(","))), played = new ArrayList<>();
    final String[] e1 = b.getOrDefault("events", "").split(",");
    final boolean newTurn = !b.getOrDefault("events", "").startsWith(a.getOrDefault("events", ""));
    for (String e : e1) {
      if (e.isEmpty() || !newTurn && e0.remove(e)) continue;
      final String[] f = e.split(":");
      if (f.length < 2 || f[0].equals(me)) continue;
      String name = f[1];
      for (Data.Card c : Data.CARDS.values()) if (String.valueOf(c.number).equals(f[1])) name = c.number + " " + c.title;
      played.add(name + " (" + f[0] + ")");
    }
    if (!played.isEmpty()) out.add("Cards played: " + String.join("; ", played) + ".");
    if (!lost.isEmpty()) out.add("Lost control of " + list(lost) + ".");
    if (!taken.isEmpty()) out.add("Now control " + list(taken) + ".");
    if (!elsewhere.isEmpty()) out.add("Control changed elsewhere: " + list(elsewhere) + ".");
    if (!ringed.isEmpty()) out.add("Every space whose control changed is ringed in orange on the map until your step ends.");
    RINGS.put(me, ringed);
    if (!unrest.isEmpty()) out.add("Unrest in " + list(unrest) + ".");
    if (!calm.isEmpty()) out.add("Unrest gone from " + list(calm) + ".");
    if (!besieged.isEmpty()) out.add("Under siege: " + list(besieged) + ".");
    if (!lifted.isEmpty()) out.add("Siege lifted: " + list(lifted) + ".");
    final int l0 = Integer.parseInt(a.get("land")), l1 = Integer.parseInt(b.get("land"));
    if (l0 != l1) out.add("Land units: " + l0 + " to " + l1 + (l1 < l0 ? " (" + (l0 - l1) + " lost)." : "."));
    final int n0 = Integer.parseInt(a.get("naval")), n1 = Integer.parseInt(b.get("naval"));
    if (n0 != n1) out.add("Squadrons and corsairs: " + n0 + " to " + n1 + (n1 < n0 ? " (" + (n0 - n1) + " lost)." : "."));
    final List<String> gone = minus(a.get("leaders"), b.get("leaders"), ","), back = minus(b.get("leaders"), a.get("leaders"), ",");
    if (!gone.isEmpty()) out.add("Leaders off the map (captured or removed): " + list(gone) + ".");
    if (!back.isEmpty()) out.add("Leaders now on the map: " + list(back) + ".");
    final List<String> cin = minus(b.get("hand"), a.get("hand"), "\u0001"), cout = minus(a.get("hand"), b.get("hand"), "\u0001");
    if (!cin.isEmpty()) out.add("Cards gained: " + list(cin) + ".");
    if (!cout.isEmpty()) out.add("Cards gone from your hand: " + list(cout) + ".");
    final List<String> war = new ArrayList<>(), peace = new ArrayList<>(), ally = new ArrayList<>(), split = new ArrayList<>(), vp = new ArrayList<>();
    for (String p : Data.MAJORS) {
      final String v0 = a.get("vp:" + p), v1 = b.get("vp:" + p);
      if (v0 != null && !v0.equals(v1) && !p.equals(me)) vp.add(p + " " + v0 + " to " + v1);
      if (p.equals(me)) continue;
      if ("false".equals(a.get("war:" + p)) && "true".equals(b.get("war:" + p))) war.add(p);
      if ("true".equals(a.get("war:" + p)) && "false".equals(b.get("war:" + p))) peace.add(p);
      if ("false".equals(a.get("ally:" + p)) && "true".equals(b.get("ally:" + p))) ally.add(p);
      if ("true".equals(a.get("ally:" + p)) && "false".equals(b.get("ally:" + p))) split.add(p);
    }
    for (String x : Minor.MINORS) {
      final String m0 = a.get("minor:" + x), m1 = b.get("minor:" + x);
      if (m0 != null && m1 != null && !m0.equals(m1)) {
        if (!m1.isEmpty()) out.add(x + " is now " + (me.equals(m1) ? "your ally" : Diplo.anAlly(m1))
            + (Segments.intervened(x, m1) ? ": " + Data.the(m1) + " intervened after a declaration of war on " + x + " (9.6)" : "")
            + (!me.equals(m1) && Land.atWar(me, m1) ? "; you are at war with " + Data.the(m1) : "") + " (22.2).");
        else out.add(x + " is no longer " + (me.equals(m0) ? "your ally" : Diplo.anAlly(m0)) + ": it is inactive again"
            + (Land.atWar(me, x) ? "" : ", and you are not at war with it") + " (22.4).");
      }
      final String w0 = a.get("mwar:" + x), w1 = b.get("mwar:" + x);
      if ("false".equals(w0) && "true".equals(w1) && b.getOrDefault("minor:" + x, "").isEmpty()) out.add("Now at war with " + x + ".");
    }
    if (!war.isEmpty()) out.add("Now at war with " + list(war) + ".");
    if (!peace.isEmpty()) out.add("No longer at war with " + list(peace) + ".");
    if (!ally.isEmpty()) out.add("Now allied with " + list(ally) + ".");
    if (!split.isEmpty()) out.add("Alliance ended with " + list(split) + ".");
    final List<String> owar = new ArrayList<>(), opeace = new ArrayList<>();
    for (String k : b.keySet()) {
      if (!k.startsWith("owar:")) continue;
      final String pair = k.substring(5).replace("|", " and ");
      if ("false".equals(a.get(k)) && "true".equals(b.get(k))) owar.add(pair);
      if ("true".equals(a.get(k)) && "false".equals(b.get(k))) opeace.add(pair);
    }
    if (!owar.isEmpty()) out.add("Now at war elsewhere: " + String.join("; ", owar) + ".");
    if (!opeace.isEmpty()) out.add("Peace elsewhere: " + String.join("; ", opeace) + ".");
    final String m0 = a.get("vp:" + me), m1 = b.get("vp:" + me);
    if (m0 != null && !m0.equals(m1)) out.add("Your victory points: " + m0 + " to " + m1 + ".");
    if (!vp.isEmpty()) out.add("Other powers' victory points: " + String.join("; ", vp) + ".");
    // a player with two powers: how victory really stands (Scenario Book, Controlling 2 Powers; Mark, issue 121)
    boolean two = false;
    for (String o : Engine.players()) if (Engine.samePlayer(me, o)) two = true;
    if (two && (m0 != null && !m0.equals(m1) || !vp.isEmpty())) out.add(VP.standing());
    if (!a.get("prot").equals(b.get("prot"))) out.add("Spaces under Protestant influence: " + a.get("prot") + " to " + b.get("prot") + ".");
    if (out.isEmpty()) out.add("Nothing has changed for you since your last turn to act.");
    return out;
  }

  private static List<String> minus(String x, String y, String sep) {
    final List<String> out = new ArrayList<>();
    final List<String> ys = new ArrayList<>(List.of(y.isEmpty() ? new String[0] : y.split(sep, -1)));
    for (String s : x.isEmpty() ? new String[0] : x.split(sep, -1)) if (!ys.remove(s)) out.add(s);
    return out;
  }

  private static String list(List<String> l) {
    if (l.size() <= 1) return String.join("", l);
    return String.join(", ", l.subList(0, l.size() - 1)) + " and " + l.get(l.size() - 1);
  }
}
