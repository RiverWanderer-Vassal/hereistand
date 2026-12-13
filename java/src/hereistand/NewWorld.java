// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.Map;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Properties;
import VASSAL.counters.PropertyExporter;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;
import javax.swing.KeyStroke;

/**
 * The New World (20): England, France and the Hapsburgs colonize (20.1), explore (20.2) and conquer (20.3) with CP;
 * the voyages are resolved in the New World Phase and colonies and conquests yield cards in the Card Draw Phase
 * (20.4). The tables are those printed on the map (New World display, New World Riches Table) and on the player aid
 * card (Exploration, Circumnavigation and Conquests Tables); the explorer and conquistador ratings are those on the
 * counters.
 *
 * State, in global properties (the pieces on the map follow it):
 *  - NWUnderway: voyages and colonies under way this turn, "power:kind[:flag]" joined by ";" (kind explore, conquer,
 *    colony; flag mercator, smallpox or cabot, set by the events of v0.7, or the colony's name).
 *  - NWCharted: the powers whose Exploration Underway marker shows "0: Charts Available".
 *  - NWOut: explorers, conquistadors and conquest markers no longer in their power's pool (lost, killed, or left on
 *    the New World display), joined by ",".
 *  - NWClaims: discoveries and conquests made, "place=power:counter:state" joined by ";" (state "" for a discovery;
 *    active, depleted or eliminated for a conquest).
 *  - NWColonies: colonies in the colony boxes, "power:name" joined by ";".
 *  - NWQueue: the voyages still to resolve in this New World Phase; NWChoice: an explorer waiting for his power to
 *    choose what to do with a roll of 10 or more ("power|explorer|mercator").
 *  - NWGalleons, NWPlantations, NWRaiders: powers with those markers (events, v0.7); NWGovernor "power|side".
 */
final class NewWorld {
  private NewWorld() { }

  static final List<String> POWERS = List.of("England", "France", "Hapsburg");   // also the tie order (20.2)

  static final java.util.Map<String, Integer> RATING = new LinkedHashMap<>();
  static {
    // explorers (20.2): the number on the counter
    RATING.put("Magellan", 4); RATING.put("Orellana", 3); RATING.put("de Vaca", 0); RATING.put("de León", 1); RATING.put("Narvaez", -1);
    RATING.put("Willoughby", 0); RATING.put("Rut", 1); RATING.put("Chancellor", 1);
    RATING.put("Cartier", 3); RATING.put("Roberval", 0); RATING.put("Verrazano", 2);
    RATING.put("Cabot (Hapsburg)", 1); RATING.put("Cabot (English)", 1); RATING.put("Cabot (French)", 1);
    // conquistadors and conquest markers (20.3)
    RATING.put("Córdoba (conquistador)", 1); RATING.put("Coronado", 1); RATING.put("Cortés", 4); RATING.put("De Soto", 2);
    RATING.put("Montejo", 2); RATING.put("Pizarro", 3); RATING.put("English Conquest Underway", 0); RATING.put("French Conquest Underway", 0);
  }

  static final java.util.Map<String, List<String>> EXPLORERS = java.util.Map.of(
    "Hapsburg", List.of("Magellan", "Orellana", "de Vaca", "de León", "Narvaez"),
    "England", List.of("Willoughby", "Rut", "Chancellor"),
    "France", List.of("Cartier", "Roberval", "Verrazano"));
  static final java.util.Map<String, List<String>> CONQUERORS = java.util.Map.of(
    "Hapsburg", List.of("Córdoba (conquistador)", "Coronado", "Cortés", "De Soto", "Montejo", "Pizarro"),
    "England", List.of("English Conquest Underway"),
    "France", List.of("French Conquest Underway"));
  static final java.util.Map<String, List<String>> COLONIES = java.util.Map.of(
    "Hapsburg", List.of("Hispaniola", "Cuba", "Puerto Rico"),
    "England", List.of("Roanoke", "Jamestown"),
    "France", List.of("Charlesbourg", "Montreal"));

  /** The places of the New World display, their VP and their VP markers. */
  static final java.util.Map<String, Integer> VP = new LinkedHashMap<>();
  static final java.util.Map<String, String> MARKER = new LinkedHashMap<>();
  static {
    final Object[][] t = {
      {"St Lawrence River", 1, "St. Lawrence River 1 VP"}, {"Great Lakes", 1, "Great Lakes 1 VP"},
      {"Mississippi River", 1, "Mississippi River 1 VP"}, {"Amazon River", 2, "Amazon River 2 VP"},
      {"Pacific Strait", 1, "Pacific Strait 1 VP"}, {"Circumnavigation", 3, "Circumnavigation 3 VP"},
      {"Maya", 1, "Maya 1 VP"}, {"Aztec", 2, "Aztecs 2 VP"}, {"Inca", 2, "Inca 2 VP"}};
    for (Object[] r : t) { VP.put((String) r[0], (Integer) r[1]); MARKER.put((String) r[0], (String) r[2]); }
  }
  /** Exploration Table: 7, 8, 9; Conquests Table: 9, 10, 11 or more. */
  static final List<String> DISCOVERIES = List.of("St Lawrence River", "Great Lakes", "Mississippi River");
  static final List<String> CONQUESTS = List.of("Maya", "Aztec", "Inca");

  static final String[] ACTIONS = {"Explore", "Colonize", "Conquer"};

  static boolean isAction(String a) { return Arrays.asList(ACTIONS).contains(a); }

  // ------------------------------------------------------------------ state

  static List<String> list(String prop, String sep) {
    final List<String> out = new ArrayList<>();
    for (String s : Engine.prop(prop).split(sep)) if (!s.isBlank()) out.add(s.trim());
    return out;
  }

  static Command setList(String prop, List<String> v, String sep) { return Engine.set(prop, String.join(sep, v)); }

  static List<String> underway() { return list("NWUnderway", ";"); }

  /** Charts Available (20.2): no -1 Uncharted. The 2010 rules have no Uncharted penalty, so every power is charted there. */
  static boolean charted(String pw) { return Cards.originalEdition() || list("NWCharted", ",").contains(pw); }

  static List<String> out() { return list("NWOut", ","); }

  /** place -> {power, counter, state} */
  static java.util.Map<String, String[]> claims() {
    final java.util.Map<String, String[]> m = new LinkedHashMap<>();
    for (String e : list("NWClaims", ";")) {
      final String[] kv = e.split("=", 2);
      if (kv.length == 2) m.put(kv[0], (kv[1] + "::").split(":", -1));
    }
    return m;
  }

  static Command setClaim(String place, String pw, String counter, String state) {
    final List<String> l = new ArrayList<>();
    for (String e : list("NWClaims", ";")) if (!e.startsWith(place + "=")) l.add(e);
    l.add(place + "=" + pw + ":" + counter + ":" + state);
    return setList("NWClaims", l, ";");
  }

  static boolean claimed(String place) { return claims().containsKey(place); }

  /** [power, name] of each colony in the colony boxes (Potosi Silver Mines counts as one, card 54). */
  static List<String[]> colonies() {
    final List<String[]> out = new ArrayList<>();
    for (String e : list("NWColonies", ";")) out.add(e.split(":", 2));
    return out;
  }

  static List<String> colonies(String pw) {
    final List<String> out = new ArrayList<>();
    for (String[] c : colonies()) if (c[0].equals(pw)) out.add(c[1]);
    for (String u : underway()) { final String[] f = u.split(":"); if (f[0].equals(pw) && "colony".equals(f[1])) out.add(f[2]); }
    return out;
  }

  static int vp(String pw) {
    int n = 0;
    for (java.util.Map.Entry<String, String[]> e : claims().entrySet()) if (e.getValue()[0].equals(pw)) n += VP.getOrDefault(e.getKey(), 0);
    return n;
  }

  static List<String> explorerPool(String pw) {
    final List<String> out = new ArrayList<>(EXPLORERS.getOrDefault(pw, List.of()));
    out.removeAll(out());
    return out;
  }

  static List<String> conquerorPool(String pw) {
    final List<String> out = new ArrayList<>(CONQUERORS.getOrDefault(pw, List.of()));
    out.removeAll(out());
    return out;
  }

  static boolean has(String prop, String pw) { return list(prop, ",").contains(pw); }

  // ------------------------------------------------------------------ the actions (20.1 to 20.3)

  static String kind(String action) { return "Explore".equals(action) ? "explore" : "Conquer".equals(action) ? "conquer" : "colony"; }

  static String block(String pw, String action) {
    if (Engine.twoPlayer()) return "There is no New World in the Two-Player Variant (Two-Player 20).";
    if (!POWERS.contains(pw)) return "Only England, France and the Hapsburgs act in the New World (20).";
    final String k = kind(action);
    final String cx = WorldEvents.cancelBlock(pw, k);
    if (!cx.isEmpty()) return cx;
    for (String u : underway()) {
      final String[] f = u.split(":");
      if (f.length > 2 && "cabot".equals(f[2])) continue;   // Sebastian Cabot is a voyage of his own (card 99)
      if (f[0].equals(pw) && f[1].equals(k)) {
        return "explore".equals(k) ? Data.The(pw) + " already has a voyage of exploration under way this turn: once a turn (20.2)."
             : "conquer".equals(k) ? Data.The(pw) + " already has a voyage of conquest under way this turn: once a turn (20.3)."
             : Data.The(pw) + " already founded a colony this turn: once a turn (20.1).";
      }
    }
    switch (k) {
      case "explore":
        return explorerPool(pw).isEmpty() ? Data.The(pw) + " has no explorers left (20.2)." : "";
      case "conquer":
        return conquerorPool(pw).isEmpty() ? Data.The(pw) + " has no " + ("Hapsburg".equals(pw) ? "conquistadors" : "conquest marker") + " left (20.3)." : "";
      default: {
        final int limit = "Hapsburg".equals(pw) ? 3 : 2;
        if (colonies(pw).size() >= limit) return Data.The(pw) + " already has " + limit + " colonies, the most it may have (20.1).";
        return freeColony(pw) == null ? Data.The(pw) + " has no colony marker left (20.1)." : "";
      }
    }
  }

  static String freeColony(String pw) {
    final List<String> used = colonies(pw);
    final List<String> gone = list("NWColoniesGone", ",");   // Potosi Silver Mines (card 54)
    for (String n : COLONIES.getOrDefault(pw, List.of())) if (!used.contains(n) && !gone.contains(n)) return n;
    return null;
  }

  /** The action itself: a marker to the Crossing Atlantic box. */
  static Command launch(String pw, String action, String flag) {
    final String k = kind(action);
    final List<String> u = underway();
    Command c;
    if ("colony".equals(k)) {
      final String col = freeColony(pw);
      u.add(pw + ":colony:" + col);
      c = Setup.say(pw + " founds the colony of " + col + ": it crosses the Atlantic and takes its place in the New World Phase (20.1).");
      c = c.append(place(col, "Crossing Atlantic", false));
    }
    else if ("explore".equals(k)) {
      u.add(pw + ":explore" + (flag.isEmpty() ? "" : ":" + flag));
      c = Setup.say(pw + " launches a voyage of exploration, resolved in the New World Phase"
                    + (charted(pw) ? "" : " (Uncharted: -1 on the roll)") + " (20.2).");
      c = c.append(place(Diplo.adj(pw) + " Exploration Underway", "Crossing Atlantic", charted(pw)));
    }
    else {
      u.add(pw + ":conquer" + (flag.isEmpty() ? "" : ":" + flag));
      c = Setup.say(pw + " launches a voyage of conquest, resolved in the New World Phase (20.3).");
      c = c.append(place(Diplo.adj(pw) + " Conquest Underway", "Crossing Atlantic", false));
    }
    return c.append(setList("NWUnderway", u, ";"));
  }

  // ------------------------------------------------------------------ the New World Phase (20.2, 20.3)

  /** The phase begins: choose the explorers and conquistadors at random, order the voyages and resolve them. */
  static Command phase(Random rng) {
    Command c = new NullCommand();
    final List<String[]> ex = new ArrayList<>(), cq = new ArrayList<>();
    final List<String> taken = new ArrayList<>();
    for (String u : underway()) {
      final String[] f = (u + "::").split(":", -1);
      final String pw = f[0], flag = f[2];
      if ("explore".equals(f[1])) {
        String who;
        if ("cabot".equals(flag)) who = "Cabot (" + ("Hapsburg".equals(pw) ? "Hapsburg" : Diplo.adj(pw)) + ")";
        else {
          final List<String> pool = explorerPool(pw);
          pool.removeAll(taken);
          if (pool.isEmpty()) { c = c.append(Setup.say(pw + ": no explorer left for the voyage (20.2).")); continue; }
          who = pool.get(rng.nextInt(pool.size()));
        }
        taken.add(who);
        ex.add(new String[] {"explore", pw, who, flag});
      }
      else if ("conquer".equals(f[1])) {
        final List<String> pool = conquerorPool(pw);
        if (pool.isEmpty()) { c = c.append(Setup.say(pw + ": no conquistador left for the voyage (20.3).")); continue; }
        cq.add(new String[] {"conquer", pw, "Hapsburg".equals(pw) ? pool.get(rng.nextInt(pool.size())) : pool.get(0), flag});
      }
    }
    // explorations from the best explorer down; ties England, France, Hapsburg (20.2)
    ex.sort((a, b) -> RATING.get(a[2]).equals(RATING.get(b[2])) ? POWERS.indexOf(a[1]) - POWERS.indexOf(b[1]) : RATING.get(b[2]) - RATING.get(a[2]));
    // conquests: Hapsburg, then England, then France (20.3)
    final List<String> cqOrder = List.of("Hapsburg", "England", "France");
    cq.sort((a, b) -> cqOrder.indexOf(a[1]) - cqOrder.indexOf(b[1]));
    final List<String> q = new ArrayList<>();
    final List<String> shown = new ArrayList<>();
    for (String[] e : ex) { q.add(String.join("|", e)); shown.add((e[2].contains("(") ? e[2].replace(")", ", " + RATING.get(e[2]) + ")") : e[2] + " (" + e[1] + ", " + RATING.get(e[2]) + ")")); }
    for (String[] e : cq) {
      q.add(String.join("|", e));
      if ("Hapsburg".equals(e[1])) shown.add(e[2] + " (Hapsburg conquest, " + RATING.get(e[2]) + ")");
    }
    if (q.isEmpty() && underway().isEmpty()) return c.append(Setup.say("No voyages to the New World this turn (20)."));
    if (!shown.isEmpty()) c = c.append(Setup.say("New World Phase: the voyages, in order: " + String.join(", ", shown) + " (20.2, 20.3)."));
    c = c.append(Engine.set("NWQueue", String.join(";", q)));
    return c.append(run(rng));
  }

  /** Resolves voyages until one needs its power's choice; then the colonies land (20.1). */
  static Command run(Random rng) {
    Command c = new NullCommand();
    while (Engine.prop("NWChoice").isEmpty()) {
      final List<String> q = list("NWQueue", ";");
      if (q.isEmpty()) return c.append(finish());
      final String[] v = (q.remove(0) + "|").split("\\|", -1);
      c = c.append(setList("NWQueue", q, ";"));
      c = c.append("explore".equals(v[0]) ? explore(v[1], v[2], v[3], rng) : conquer(v[1], v[2], v[3], rng));
    }
    return c;
  }

  static boolean pending() { return !Engine.prop("NWChoice").isEmpty() || !Engine.prop("NWQueue").isEmpty(); }

  static int roll2(Random rng, String what) { final int[] d = Religion.roll(rng, 2, what); return d[0] + d[1]; }

  static Command explore(String pw, String who, String flag, Random rng) {
    final boolean cabot = "cabot".equals(flag), mercator = "mercator".equals(flag);
    final boolean uncharted = !charted(pw) && !cabot;   // Sebastian Cabot (card 99): no -1, the marker isn't flipped
    final int dice = roll2(rng, "exploration by " + who), rating = RATING.get(who);
    final int r = dice + rating + (mercator ? 2 : 0) - (uncharted ? 1 : 0);
    Command c = Setup.say((who.contains("(") ? who : who + " (" + pw + ")") + " explores: dice " + dice + ", " + signed(rating) + " rating" + (mercator ? ", +2 Mercator" : "")
                          + (uncharted ? ", -1 Uncharted" : "") + " = " + r + " (20.2).");
    if (!cabot && !charted(pw)) {
      final List<String> ch = list("NWCharted", ",");
      ch.add(pw);
      c = c.append(setList("NWCharted", ch, ",")).append(flip(Diplo.adj(pw) + " Exploration Underway"));
      c = c.append(Setup.say("The " + Diplo.adj(pw) + " Exploration Underway marker flips to \"0: Charts Available\" for the rest of the game (20.2)."));
    }
    if (r <= 4) {
      // one line for Cabot (Fable review L19): "Cabot is lost at sea; card 99 leaves the game."
      c = c.append(Setup.say((cabot ? "Cabot is lost at sea; card 99 leaves the game" : who + " is lost at sea and leaves the game") + " (Exploration Table).")).append(gone(who));
      return cabot ? c.append(Henry.removeCard(99)) : c;
    }
    if (r <= 6) return c.append(Setup.say(who + ": no new discovery; he returns to " + Data.the(pw) + " pool (Exploration Table).")).append(back(who));
    if (r <= 9) {
      final String place = below(DISCOVERIES, r - 7);
      if (place == null) return c.append(Setup.say(who + ": every discovery at or below " + r + " is already made; he returns to " + Data.the(pw) + " pool (20.2).")).append(back(who));
      return c.append(discover(pw, who, place, r - 7 != DISCOVERIES.indexOf(place)));
    }
    final List<String[]> opts = options(pw, who, flag);
    if (opts.isEmpty()) return c.append(Setup.say(who + " has nothing left to discover; he returns to " + Data.the(pw) + " pool (20.2).")).append(back(who));
    c = c.append(Setup.say(who + " penetrates deep into South America (10 or more): " + Data.the(pw) + " chooses (Exploration Table options)."));
    if (opts.size() == 1) return c.append(choose(pw, who, flag, opts.get(0)[1], rng));
    return c.append(Engine.set("NWChoice", pw + "|" + who + "|" + flag));
  }

  /** The choices for a roll of 10 or more: {label, act arg}. */
  static List<String[]> options(String pw, String who, String flag) {
    final List<String[]> o = new ArrayList<>();
    if (!claimed("Circumnavigation")) {
      o.add(new String[] {"Sail through the Pacific Strait and try to circumnavigate" + (claimed("Pacific Strait") ? "" : " (Pacific Strait, 1 VP)"), "circumnavigate"});
    }
    if (!claimed("Amazon River")) o.add(new String[] {"Claim the Amazon River (2 VP)", "Amazon River"});
    for (String d : DISCOVERIES) if (!claimed(d)) o.add(new String[] {"Claim the " + d + " (1 VP)", d});
    return o;
  }

  static String[] choice() {
    final String v = Engine.prop("NWChoice");
    return v.isEmpty() ? null : (v + "||").split("\\|", -1);
  }

  /** act("newworld", option): the power's choice for its explorer's 10 or more. */
  static Command act(String[] a) {
    final String[] ch = choice();
    if (ch == null) return Engine.refuse("No explorer waits for a choice (20.2).");
    if (!Engine.mayAct(ch[0])) return Engine.refuse("The " + ch[0] + " chooses for " + ch[1] + " (20.2).");
    final String opt = a.length > 0 ? a[0] : "";
    boolean ok = false;
    for (String[] o : options(ch[0], ch[1], ch[2])) if (o[1].equals(opt)) ok = true;
    if (!ok) return Engine.refuse("Choose one of the Exploration Table options still open (20.2).");
    final Random rng = Engine.rng();
    Command c = Engine.set("NWChoice", "").append(choose(ch[0], ch[1], ch[2], opt, rng));
    return c.append(run(rng));
  }

  static Command choose(String pw, String who, String flag, String opt, Random rng) {
    if (!"circumnavigate".equals(opt)) return discover(pw, who, opt, false);
    Command c = new NullCommand();
    final boolean strait = !claimed("Pacific Strait");
    if (strait) {
      c = c.append(Setup.say(who + " sails through the Pacific Strait: 1 VP to " + Data.the(pw) + " (20.2).")).append(setClaim("Pacific Strait", pw, who, ""));
      c = c.append(toBonus(pw, "Pacific Strait"));
    }
    final boolean mercator = "mercator".equals(flag);
    final int dice = roll2(rng, "circumnavigation by " + who), rating = RATING.get(who);
    final int r = dice + rating + (mercator ? 2 : 0);
    c = c.append(Setup.say(who + " tries to circumnavigate the world: dice " + dice + ", " + signed(rating) + " rating" + (mercator ? ", +2 Mercator" : "")
                           + " = " + r + " (Circumnavigation Table)."));
    if (r <= 9) {
      final String fate = r <= 3 ? "shipwrecked in the strait" : r == 4 ? "killed by mutineers" : r == 5 ? "sunk in a storm" : r == 6 ? "dead of scurvy"
                        : r == 7 ? "roasted by cannibals" : r == 8 ? "captured by the Portuguese" : "speared by islanders";
      final boolean cab = who.startsWith("Cabot");
      c = c.append(Setup.say((cab ? "Cabot" : who) + " is " + fate + " and leaves the game" + (cab ? "; so does card 99" : "") + (strait ? "; his counter stays on the Pacific Strait" : "") + " (20.2)."));
      if (cab) c = c.append(Henry.removeCard(99));
      if (strait) return c.append(gone(who)).append(place(who, "Pacific Strait", false));
      return c.append(gone(who));
    }
    c = c.append(Setup.say(who + " circumnavigates the world: 3 VP to " + Data.the(pw) + "; no one else may now (20.2).")).append(setClaim("Circumnavigation", pw, who, ""));
    c = c.append(gone(who)).append(place(who, "Circumnavigation", false)).append(toBonus(pw, "Circumnavigation"));
    if (r >= 12) c = c.append(Setup.say("He brings home a huge cargo of spice: " + Data.the(pw) + " draws 1 card (Circumnavigation Table).")).append(Diplo.drawMain(pw));
    return c;
  }

  static Command discover(String pw, String who, String place, boolean lower) {
    Command c = Setup.say(who + " discovers the " + place + (lower ? " (the next one open below the roll)" : "") + ": " + VP.get(place) + " VP to " + Data.the(pw) + " (20.2).");
    c = c.append(setClaim(place, pw, who, "")).append(gone(who)).append(place(who, place, false)).append(toBonus(pw, place));
    return c;
  }

  static Command conquer(String pw, String who, String flag, Random rng) {
    final boolean smallpox = "smallpox".equals(flag);
    final int dice = roll2(rng, "conquest by " + who), rating = RATING.get(who);
    final int r = dice + rating + (smallpox ? 2 : 0);
    final String what = "Hapsburg".equals(pw) ? who + " (Hapsburg)" : "The " + who.replace(" Underway", "");
    Command c = Setup.say(what + " sets out to conquer: dice " + dice + ", " + signed(rating) + " rating" + (smallpox ? ", +2 Smallpox" : "") + " = " + r + " (20.3).");
    if (r <= 6) return c.append(Setup.say(what + ": killed by natives; the counter leaves the game (Conquests Table).")).append(gone(who));
    if (r <= 8) return c.append(Setup.say(what + ": no conquest; back to " + Data.the(pw) + " pool (Conquests Table).")).append(back(who));
    final String place = below(CONQUESTS, Math.min(r, 11) - 9);
    if (place == null) return c.append(Setup.say(what + ": every conquest at or below " + r + " is already made; back to " + Data.the(pw) + " pool (20.3).")).append(back(who));
    c = c.append(Setup.say(what + " conquers the " + place + (Math.min(r, 11) - 9 != CONQUESTS.indexOf(place) ? " (the next one open below the roll)" : "")
                           + ": " + VP.get(place) + " VP to " + Data.the(pw) + " now; it yields riches from the next Card Draw Phase (20.3, 20.4)."));
    c = c.append(setClaim(place, pw, who, "active")).append(gone(who)).append(place(who, place, false));
    return c.append(toConquestBox(pw, place));
  }

  /** The place at index i of the table or, if claimed, the next one open below it. */
  static String below(List<String> table, int i) {
    for (int k = Math.min(i, table.size() - 1); k >= 0; k--) if (!claimed(table.get(k))) return table.get(k);
    return null;
  }

  /** Every voyage is resolved: colonies cross to their boxes; the markers leave the Crossing Atlantic box (20.1). */
  static Command finish() {
    Command c = new NullCommand();
    final List<String> cols = list("NWColonies", ";");
    for (String u : underway()) {
      final String[] f = u.split(":");
      if (!"colony".equals(f[1])) continue;
      cols.add(f[0] + ":" + f[2]);
      c = c.append(Setup.say("The colony of " + f[2] + " (" + f[0] + ") is founded (20.1)."));
    }
    c = c.append(setList("NWColonies", cols, ";")).append(Engine.set("NWUnderway", "")).append(Engine.set("NWQueue", ""));
    for (String pw : POWERS) {
      if (!WorldEvents.cancelled(pw, "explore")) c = c.append(Rulers.removeNamed(Diplo.adj(pw) + " Exploration Underway"));
      if (!WorldEvents.cancelled(pw, "conquer")) c = c.append(Rulers.removeNamed(Diplo.adj(pw) + " Conquest Underway"));
    }
    c = c.append(Rulers.removeNamed("Mercator's Map")).append(Rulers.removeNamed("Smallpox"));   // cards 50, 101
    return c.append(arrangeColonies());
  }

  // ------------------------------------------------------------------ New World riches (20.4)

  static String result(String column, int r) {
    r = Math.max(2, Math.min(12, r));
    switch (column) {
      case "Inca": return r <= 5 ? "Deplete" : r == 6 ? "Card" : r == 7 ? "Galleon" : "Card";
      case "Aztec": return r <= 5 ? "Deplete" : r == 6 ? "NE" : r == 7 ? "Galleon" : "Card";
      case "Maya": return r <= 6 ? "Deplete" : r == 7 ? "Galleon" : "Card";
      case "Potosi": return r <= 3 ? "Elim" : r <= 6 ? "NE" : r == 7 ? "Galleon" : "Card";
      default: return r <= 4 ? "Elim" : r <= 7 ? "NE" : r == 8 ? "Galleon" : "Card";
    }
  }

  /** Card Draw Phase, before the deal: each colony and conquest rolls on the New World Riches Table (20.4). */
  static Command riches(Random rng) {
    Command c = new NullCommand();
    final List<String[]> rolls = new ArrayList<>();
    for (String pw : List.of("Hapsburg", "England", "France")) {
      for (java.util.Map.Entry<String, String[]> e : claims().entrySet()) {
        if (e.getValue()[0].equals(pw) && "active".equals(e.getValue()[2])) rolls.add(new String[] {pw, e.getKey(), e.getKey()});
      }
      for (String[] col : colonies()) if (col[0].equals(pw)) rolls.add(new String[] {pw, col[1], "Potosi".equals(col[1]) ? "Potosi" : "Colony"});
    }
    if (rolls.isEmpty()) return c;
    final String[] gov = (Engine.prop("NWGovernor") + "|").split("\\|", -1);
    boolean govUsed = false;
    final List<String> cols = list("NWColonies", ";");
    for (String[] ro : rolls) {
      final String pw = ro[0], what = ro[1], column = ro[2];
      final boolean colony = "Colony".equals(column) || "Potosi".equals(column);
      final int dice = roll2(rng, "New World riches for " + what + " (" + pw + ")");
      final int plus = colony && has("NWPlantations", pw) ? 1 : 0;
      String res = result(column, dice + plus);
      String note = "";
      if ("NE".equals(res) && gov[0].equals(pw)) {   // Colonial Governor / Native Uprising (card 111; FAQ: conquests too)
        res = "Native Uprising".equals(gov[1]) ? "Elim" : "Card";
        note = " (" + gov[1] + ": No Effect becomes " + res + ")";
        govUsed = true;
      }
      if ("Galleon".equals(res)) {
        res = has("NWGalleons", pw) ? "Card" : "NE";
        note = has("NWGalleons", pw) ? " (Galleons: a card)" : " (Galleon: no Galleons marker, no card)";
      }
      c = c.append(Setup.say("New World riches: " + what + " (" + pw + ") rolls " + dice + (plus > 0 ? " +1 Plantations" : "") + " on the " + column
                             + " column: " + label(res) + note + " (20.4)."));
      if ("Deplete".equals(res) || "Card".equals(res)) c = c.append(richesCard(pw, rng));
      if ("Deplete".equals(res)) {
        c = c.append(setClaim(what, pw, claims().get(what)[1], "depleted")).append(toBonus(pw, what));
        c = c.append(Setup.say("The " + what + " conquest is depleted: its VP marker goes to the " + pw + " Bonus VP box (20.4)."));
      }
      if ("Elim".equals(res)) {
        if (colony) {
          cols.remove(pw + ":" + what);
          c = c.append(setList("NWColonies", cols, ";")).append(Rulers.removeNamed(counter(what)));
          c = c.append(Setup.say("The colony of " + what + " is wiped out; it may be founded again later (20.4)."));
        }
        else {
          c = c.append(setClaim(what, pw, claims().get(what)[1], "eliminated")).append(toBonus(pw, what));
          c = c.append(Setup.say("The " + what + " conquest is lost: its VP marker goes to the " + pw + " Bonus VP box (20.4)."));
        }
      }
    }
    if (govUsed) {
      c = c.append(Engine.set("NWGovernor", "")).append(Rulers.removeNamed("Colonial Governor"));
      c = c.append(Setup.say("The " + gov[1] + " marker leaves the colony display (card 111)."));
    }
    return c.append(arrangeColonies());
  }

  static String label(String res) {
    return "Deplete".equals(res) ? "Depleted 1, a card" : "NE".equals(res) ? "No Effect" : "Elim".equals(res) ? "Eliminated" : res;
  }

  /** A riches card; a Hapsburg one may be stolen by Raiders: French, then English, then Protestant (20.4). */
  static Command richesCard(String pw, Random rng) {
    if (!"Hapsburg".equals(pw)) return Diplo.drawMain(pw);
    Command c = new NullCommand();
    final List<String> raiders = list("NWRaiders", ",");
    for (String rp : List.of("France", "England", "Protestant")) {
      if (!raiders.contains(rp)) continue;
      final int d = Religion.die(rng, Diplo.adj(rp) + " Raider");
      final boolean galleons = has("NWGalleons", "Hapsburg");
      String what;
      boolean elim = false, stolen = false;
      if (d == 1) { what = "the Raider is eliminated"; elim = true; }
      else if (d == 2) { elim = galleons; what = galleons ? "the Raider is eliminated (Hapsburg Galleons)" : "no effect"; }
      else if (d <= 4) what = "no effect";
      else if (d == 5) { what = "the card is stolen and the Raider retires with the loot"; stolen = true; elim = true; }
      else { what = "the card is stolen; the Raider stays"; stolen = true; }
      c = c.append(Setup.say(Diplo.adj(rp) + " Raider rolls " + d + ": " + what + " (20.4)."));
      if (elim) {
        raiders.remove(rp);
        c = c.append(setList("NWRaiders", raiders, ",")).append(Rulers.removeNamed(Diplo.adj(rp) + " raider"));
      }
      if (stolen) return c.append(Diplo.drawMain(rp));
    }
    return c.append(Diplo.drawMain(pw));
  }

  // ------------------------------------------------------------------ the pieces

  static String signed(int n) { return n < 0 ? String.valueOf(n) : "+" + n; }

  static GamePiece find(String name) {
    for (Map m : Map.getMapList()) for (GamePiece p : Engine.pieces(m)) if (name.equals(Engine.name(p))) return p;
    return null;
  }

  /** Puts a counter on a place of the main map, taking a fresh one from the palette if it isn't out yet. */
  static Command place(String name, String region, boolean flipped) {
    final Map m = Engine.map(Religion.EUROPE);
    final int[] at = Setup.region(Religion.EUROPE, region);
    if (m == null || at == null) return new NullCommand();
    GamePiece p = find(name);
    final boolean fresh = p == null;
    if (fresh) p = Religion.clone(name);
    if (p == null) return new NullCommand();
    Command c = m.placeOrMerge(p, new Point(at[0], at[1]));
    if (fresh && flipped) c = c.append(flipPiece(p));
    return c;
  }

  static Command flip(String name) {
    final GamePiece p = find(name);
    return p == null ? new NullCommand() : flipPiece(p);
  }

  static Command flipPiece(GamePiece p) {
    p.setProperty(Properties.SNAPSHOT, ((PropertyExporter) p).getProperties());
    return Engine.flip(p);
  }

  /** An explorer, conquistador or conquest marker leaves its power's pool for good. */
  static Command gone(String who) {
    final List<String> o = out();
    if (!o.contains(who)) o.add(who);
    Command c = setList("NWOut", o, ",");
    if (who.endsWith("Conquest Underway") || who.startsWith("Cabot")) return c;
    return c.append(Rulers.removeNamed(who));   // off the map unless placed on a discovery or conquest right after
  }

  static Command back(String who) { return new NullCommand(); }   // the pool is off the map: nothing to move

  static Command toBonus(String pw, String place) {
    final String marker = MARKER.get(place);
    final int[] at = Setup.region("Power Cards", Diplo.adj(pw) + " Bonus VP: " + pw);
    final Map m = Engine.map("Power Cards");
    if (marker == null || at == null || m == null) return new NullCommand();
    GamePiece p = find(marker);
    if (p == null) p = Religion.clone(marker);
    return p == null ? new NullCommand() : m.placeOrMerge(p, new Point(at[0], at[1]));
  }

  /** A conquest's VP marker to a free conquest box of its power: England 1-2, France 3-4, Hapsburg 5-7 (20.3). */
  static Command toConquestBox(String pw, String place) {
    final int first = "England".equals(pw) ? 1 : "France".equals(pw) ? 3 : 5, n = "Hapsburg".equals(pw) ? 3 : 2;
    int i = 0;
    for (java.util.Map.Entry<String, String[]> e : claims().entrySet()) {
      if (e.getValue()[0].equals(pw) && "active".equals(e.getValue()[2]) && !e.getKey().equals(place)) i++;
    }
    final String marker = MARKER.get(place);
    return marker == null ? new NullCommand() : place(marker, "New World Conquests " + (first + Math.min(i, n - 1)), false);
  }

  /** Colony counters to their power's colony boxes, in order (20.1). */
  static Command arrangeColonies() {
    Command c = new NullCommand();
    for (String pw : POWERS) {
      int i = 1;
      for (String[] col : colonies()) if (col[0].equals(pw)) c = c.append(place(counter(col[1]), "Colonies: " + pw + " " + i++, false));
    }
    return c;
  }

  /** The counter of a colony: the Potosi Silver Mines marker for Potosi (card 54). */
  static String counter(String colony) { return "Potosi".equals(colony) ? "Potosi Silver Mines" : colony; }

  /** The New World part of a power's VP line, for the log. */
  static String summary(String pw) {
    final List<String> l = new ArrayList<>();
    for (java.util.Map.Entry<String, String[]> e : claims().entrySet()) if (e.getValue()[0].equals(pw)) l.add(e.getKey());
    return String.join(", ", l);
  }
}
