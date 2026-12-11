/*
 * Here I Stand module. LGPL 2.1 code; see LICENSE.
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

  /** The board as it stood when each of this computer's powers last ended an impulse. */
  private static final Map<String, Map<String, String>> SNAP = new HashMap<>();
  /** The power whose impulse it was at the last look, and the summary worked out for the impulse now under way. */
  private static String lastImpulse = "";
  private static final Map<String, String> SHOWN_FOR = new HashMap<>();
  private static final Map<String, List<String>> TEXT = new HashMap<>();

  /** Called by the "Your choice" window twice a second: takes a power's picture when its impulse ends. */
  static void track(List<String> mine) {
    final String now = "Action".equals(Engine.phase()) ? Engine.prop("Impulse") : "";
    if (!now.equals(lastImpulse)) {
      if (mine.contains(lastImpulse)) SNAP.put(lastImpulse, snapshot(lastImpulse));
      lastImpulse = now;
    }
    for (String p : mine) if (!SNAP.containsKey(p)) SNAP.put(p, snapshot(p));   // first look after opening a game: no summary
  }

  /** The summary lines for the power's impulse now starting (worked out once per impulse), or null when none. */
  static List<String> lines(String me) {
    if (!"Action".equals(Engine.phase()) || !me.equals(Engine.prop("Impulse"))) return null;
    if (SNAP.get(me) == null) return null;
    final String key = Engine.prop("Turn") + "#" + System.identityHashCode(SNAP.get(me));
    if (!key.equals(SHOWN_FOR.get(me))) {
      SHOWN_FOR.put(me, key);
      TEXT.put(me, diff(me, SNAP.get(me), snapshot(me)));
    }
    return TEXT.get(me);
  }

  // ------------------------------------------------------------------ the picture

  static Map<String, String> snapshot(String me) {
    final Map<String, String> m = new LinkedHashMap<>();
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
      else if (Naval.isNaval(g) && me.equals(Naval.printed(g))) naval += Engine.name(g).endsWith(" squadron") ? 1 : 0;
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
    for (String e : Engine.prop("Besieged").split(";")) {
      final String[] f = e.split(":");
      if (f.length == 2) {
        final Data.Space s = Data.SPACES.get(f[0]);
        if (s != null && me.equals(Engine.control(s))) m.put("siege:" + f[0], f[1]);
      }
    }
    m.put("prot", String.valueOf(VP.protestantSpaces(true)));
    return m;
  }

  // ------------------------------------------------------------------ what changed

  static List<String> diff(String me, Map<String, String> a, Map<String, String> b) {
    final List<String> out = new ArrayList<>();
    if (a == null) return out;
    final List<String> lost = new ArrayList<>(), taken = new ArrayList<>(), unrest = new ArrayList<>(), calm = new ArrayList<>();
    final List<String> besieged = new ArrayList<>(), lifted = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      final String was = a.get("ctl:" + s.name), is = b.get("ctl:" + s.name);
      if (was == null || was.equals(is)) { /* same */ }
      else if (me.equals(was)) lost.add(s.name + " (to " + Land.the(is) + ")");
      else if (me.equals(is)) taken.add(s.name);
      final boolean u0 = a.containsKey("unrest:" + s.name), u1 = b.containsKey("unrest:" + s.name);
      if (!u0 && u1) unrest.add(s.name);
      if (u0 && !u1 && me.equals(is)) calm.add(s.name);
      final String s0 = a.get("siege:" + s.name), s1 = b.get("siege:" + s.name);
      if (s1 != null && !s1.equals(s0)) besieged.add(s.name + " (by " + Land.the(s1) + ")");
      if (s0 != null && s1 == null && me.equals(is)) lifted.add(s.name);
    }
    if (!lost.isEmpty()) out.add("Lost control of " + list(lost) + ".");
    if (!taken.isEmpty()) out.add("Now control " + list(taken) + ".");
    if (!unrest.isEmpty()) out.add("Unrest in " + list(unrest) + ".");
    if (!calm.isEmpty()) out.add("Unrest gone from " + list(calm) + ".");
    if (!besieged.isEmpty()) out.add("Under siege: " + list(besieged) + ".");
    if (!lifted.isEmpty()) out.add("Siege lifted: " + list(lifted) + ".");
    final int l0 = Integer.parseInt(a.get("land")), l1 = Integer.parseInt(b.get("land"));
    if (l0 != l1) out.add("Land units: " + l0 + " to " + l1 + (l1 < l0 ? " (" + (l0 - l1) + " lost)." : "."));
    final int n0 = Integer.parseInt(a.get("naval")), n1 = Integer.parseInt(b.get("naval"));
    if (n0 != n1) out.add("Squadrons: " + n0 + " to " + n1 + (n1 < n0 ? " (" + (n0 - n1) + " lost)." : "."));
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
    if (!war.isEmpty()) out.add("Now at war with " + list(war) + ".");
    if (!peace.isEmpty()) out.add("No longer at war with " + list(peace) + ".");
    if (!ally.isEmpty()) out.add("Now allied with " + list(ally) + ".");
    if (!split.isEmpty()) out.add("Alliance ended with " + list(split) + ".");
    final String m0 = a.get("vp:" + me), m1 = b.get("vp:" + me);
    if (m0 != null && !m0.equals(m1)) out.add("Your victory points: " + m0 + " to " + m1 + ".");
    if (!vp.isEmpty()) out.add("Other powers' victory points: " + String.join("; ", vp) + ".");
    if (!a.get("prot").equals(b.get("prot"))) out.add("Spaces under Protestant influence: " + a.get("prot") + " to " + b.get("prot") + ".");
    if (out.isEmpty()) out.add("Nothing has changed for you since your last impulse.");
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
