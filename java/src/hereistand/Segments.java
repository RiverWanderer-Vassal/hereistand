// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The six-power Diplomacy Phase (9), segment by segment, each power in Impulse Order (3.2):
 * Negotiation (9.1), Peace (9.3), Ransom (9.4), Excommunication (9.5), War (9.6) and then paying for the declarations.
 * Turn 1 has only the English negotiations (8.1, "Diplomacy Phase (Limited on Turn 1)").
 * <p>State (global properties): DSeg the segment; DTurn the power whose turn it is in it; DOWs the declarations made
 * this phase, "declarer>target" (an intervention is "declarer>target>intervener"); DOWPaid the powers that have paid;
 * Intervene "minor|declarer" while France or the Papacy decides whether to intervene; PeaceMade pairs "a>b" that made
 * peace this phase; AlliedNow pairs allied this phase (9.6 restrictions).
 */
final class Segments {
  private Segments() { }

  static final List<String> SEGS = List.of("Negotiation", "Peace", "Ransom", "Excommunication", "War", "Pay");

  static final Map<String, String> TITLE = Map.of("Negotiation", "Negotiation Segment (9.1)", "Peace", "Peace Segment (9.3)",
    "Ransom", "Ransom Segment (9.4)", "Excommunication", "Excommunication Segment (9.5)", "War", "War Segment (9.6)",
    "Pay", "War Segment: paying for declarations of war (9.6)");

  /** DOW costs, as printed in the boxes of the map's Diplomatic Status Display (9.6 step 2, 3). A pair not listed
   *  can't be declared on in the War Segment (N/A boxes, natural allies, Hungary, automatic wars). */
  static final Map<String, Integer> COST = new LinkedHashMap<>();
  static {
    cost("Ottoman", "Hapsburg", 2); cost("Ottoman", "England", 2); cost("Ottoman", "France", 2); cost("Ottoman", "Papacy", 2);
    cost("Ottoman", "Protestant", 2); cost("Ottoman", "Genoa", 1); cost("Ottoman", "Venice", 1);
    cost("Hapsburg", "England", 3); cost("Hapsburg", "France", 3); cost("Hapsburg", "Papacy", 4);
    cost("Hapsburg", "Genoa", 2); cost("Hapsburg", "Scotland", 1); cost("Hapsburg", "Venice", 2);
    cost("England", "France", 3); cost("England", "Papacy", 3); cost("England", "Protestant", 2);
    cost("England", "Genoa", 1); cost("England", "Scotland", 1);
    cost("France", "Papacy", 3); cost("France", "Protestant", 2); cost("France", "Genoa", 1); cost("France", "Venice", 1);
    cost("Papacy", "Genoa", 2);
    cost("Protestant", "Genoa", 1); cost("Protestant", "Venice", 1);
  }

  private static void cost(String a, String b, int n) { COST.put(a + ">" + b, n); COST.put(b + ">" + a, n); }

  static boolean on() { return "Diplomacy".equals(Engine.phase()) && !Engine.twoPlayer() && Engine.enforced(); }
  static String seg() { return Engine.prop("DSeg"); }
  static String turnOf() { return Engine.prop("DTurn"); }

  static List<String> list(String prop) {
    final String p = Engine.prop(prop);
    return p.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(p.split(",")));
  }

  static Command add(String prop, String item) {
    final List<String> l = list(prop);
    l.add(item);
    return Engine.set(prop, String.join(",", l));
  }

  static String title() {
    final String i = Engine.prop("Intervene");
    if (!i.isEmpty()) return ("Scotland".equals(i.split("\\|")[0]) ? "France" : "Papacy") + ": intervene for " + i.split("\\|")[0] + "? (9.6)";
    return turnOf() + ": " + TITLE.get(seg());
  }

  /** The Guide's choices for the player who decides now: {label, action, args...}. */
  /** The segment's menu. Deal items are nested, by partner and then by kind (Mark's test report, 2026-12-10:
   *  "Negotiations need to be nested, too many options"). */
  static void menu(javax.swing.JMenu m, java.util.function.Function<String[], javax.swing.JMenuItem> item) {
    final java.util.Map<String, javax.swing.JMenu> partners = new java.util.LinkedHashMap<>();
    final java.util.Map<String, javax.swing.JMenu> kinds = new java.util.HashMap<>();
    final java.util.Map<javax.swing.JMenu, java.util.Map<Data.Space, String[]>> yields = new java.util.LinkedHashMap<>();
    final java.util.Map<String, javax.swing.JMenu> removes = new java.util.LinkedHashMap<>();
    for (String[] f : choices()) {
      if ("sue".equals(f[1]) && f.length >= 5 && "lose".equals(f[2])) {   // 9.3 step 4: by kind of unit, then the space
        final String kind = f[4];
        final String[] g = f.clone();
        g[0] = f[3];
        removes.computeIfAbsent(kind, k -> {
          final javax.swing.JMenu x = new javax.swing.JMenu("Remove 1 " + k + " (9.3 step 4)");
          m.add(x);
          return x;
        }).add(item.apply(g));
        continue;
      }
      if (!"draft".equals(f[1]) || f.length < 4) { m.add(item.apply(f)); continue; }
      final String b = f[2], it = f[3];
      final javax.swing.JMenu pm = partners.computeIfAbsent(b, k -> {
        final javax.swing.JMenu x = new javax.swing.JMenu("Deal with " + k);
        m.add(x);
        return x;
      });
      final String text = f[0].startsWith("Deal with " + b + ": ") ? f[0].substring(("Deal with " + b + ": ").length()) : f[0];
      final String[] parts = it.split(":");
      final String verb = KIND.get(parts[0]);
      // by giver, so each list holds one side's offers (Mark, 2026-12-10: poor UI): "Hapsburg gives a space"
      final String kind = verb == null || "leader".equals(parts[0]) || parts.length < 3 ? verb : parts[parts.length - 1] + " " + verb;
      final String[] g = f.clone();
      g[0] = text;
      if (kind == null) { pm.add(item.apply(g)); continue; }
      final javax.swing.JMenu km = kinds.computeIfAbsent(b + "|" + kind, k -> {
        final javax.swing.JMenu x = new javax.swing.JMenu(kind);
        pm.add(x);
        return x;
      });
      if ("yield".equals(parts[0]) && Data.SPACES.containsKey(parts[1])) {   // spaces are grouped by language zone below
        yields.computeIfAbsent(km, k -> new java.util.LinkedHashMap<>()).put(Data.SPACES.get(parts[1]), g);
        continue;
      }
      km.add(item.apply(g));
    }
    for (java.util.Map.Entry<javax.swing.JMenu, java.util.Map<Data.Space, String[]>> e : yields.entrySet()) {
      final java.util.Map<Data.Space, String[]> by = e.getValue();
      Guide.fill(e.getKey(), new ArrayList<>(by.keySet()), s -> item.apply(by.get(s)));
    }
  }

  private static final java.util.Map<String, String> KIND = java.util.Map.of("yield", "gives a space", "mercs",
    "gives mercenaries", "loan", "loans squadrons", "cards", "gives cards", "leader", "Return a captured leader");

  static List<String[]> choices() {
    final List<String[]> out = new ArrayList<>();
    final String i = Engine.prop("Intervene");
    if (!i.isEmpty()) {
      final String minor = i.split("\\|")[0], ally = "Scotland".equals(minor) ? "France" : "Papacy";
      if (!Engine.mayAct(ally)) return out;
      out.add(new String[] {"Intervene for " + minor + (on() ? ", 2 CP" : "") + " (war with " + Data.the(i.split("\\|")[1]) + ")", "intervene", "yes"});
      out.add(new String[] {"Don't intervene", "intervene", "no"});
      return out;
    }
    final String pw = turnOf();
    if ("Negotiation".equals(seg())) {
      out.addAll(Talks.choices());   // private talks with Claude bots, for any person here (9.1)
      out.addAll(Deals.choices(pw));
      if (!Engine.mayAct(pw)) return out;
    }
    if (!Engine.mayAct(pw)) return out;
    switch (seg()) {
      case "Peace":
        out.addAll(Sue.choices(pw));
        if (Sue.pending() != null) return out;
        break;
      case "Ransom":
        for (GamePiece g : ransomable(pw)) {
          final String n = Engine.name(g);
          final List<Data.Space> to = homes(pw);
          if (to.size() == 1) out.add(new String[] {"Ransom " + n + " from " + Data.the(captor(g)) + " (1 card drawn)", "ransom", n});
          else for (Data.Space s : to) out.add(new String[] {"Ransom " + n + " to " + s.name + " (1 card to the " + captor(g) + ")", "ransom", n, s.name});
        }
        break;
      case "Excommunication":
        out.add(new String[] {"End " + Engine.ruler(pw).name + "'s excommunication (the Papacy draws 1 card)", "unexcommunicate"});
        break;
      case "War":
        for (String t : targets(pw)) out.add(new String[] {"Declare war on " + t + ", " + cost(pw, t) + " CP", "dow", t});
        break;
      case "Pay": {
        final int owe = owed(pw);
        final List<GamePiece> h = new ArrayList<>();
        for (GamePiece g : DiploEvents.mainHand(pw)) {
          final Data.Card d = Data.CARDS.get(Engine.name(g));
          if (d == null || !d.type().startsWith("Mandatory")) h.add(g);
        }
        h.sort((x, y) -> Worms.cp(x) - Worms.cp(y));
        for (GamePiece g : h) if (Worms.cp(g) >= owe) out.add(new String[] {"Pay with " + Engine.name(g) + " (" + Worms.cp(g) + " CP)", "dowpay", Engine.name(g)});
        if (out.isEmpty()) {
          final List<String> pick = new ArrayList<>();
          int cp = 0;
          for (int k = h.size() - 1; k >= 0 && cp < owe; k--) { pick.add(Engine.name(h.get(k))); cp += Worms.cp(h.get(k)); }
          if (cp >= owe) {
            final List<String> f = new ArrayList<>(List.of("Pay with " + String.join(", ", pick) + " (" + cp + " CP)", "dowpay"));
            f.addAll(pick);
            out.add(f.toArray(new String[0]));
          }
        }
        return out;
      }
      default: break;
    }
    out.add(new String[] {"Negotiation".equals(seg()) && Engine.turn() == 1 ? "England is done negotiating" : "Done (" + TITLE.get(seg()) + ")", "dseg"});
    return out;
  }

  /** The Diplomacy Phase begins (six powers). */
  static Command start() {
    Command c = Engine.set("DOWs", "").append(Engine.set("DOWPaid", "")).append(Engine.set("Ceded", "")).append(Engine.set("Sue", ""))
                      .append(Engine.set("Gifts", "")).append(Engine.set("Deals", "")).append(Engine.set("DealDraft", "")).append(Engine.set("Intervene", ""))
                      .append(Engine.set("PeaceMade", "")).append(Engine.set("AlliedNow", "")).append(Engine.set("Promises", ""))
                      .append(unkept()).append(Bot.floatOffers());
    if (Engine.turn() == 1) {
      return c.append(Engine.set("DSeg", "Negotiation")).append(Engine.set("DTurn", "England"))
              .append(Setup.say("Turn 1: only England negotiates, with France and the Hapsburgs; no other segment (8.1).")).append(Talks.open());
    }
    return c.append(enter("Negotiation")).append(Talks.open());
  }

  /** Enters a segment, with its first power. */
  static Command enter(String s) {
    if (!"Negotiation".equals(s) && !Engine.prop("Floated").isEmpty()) return unkept().append(enter(s));
    final List<String> who = powers(s);
    if (who.isEmpty()) {
      final int i = SEGS.indexOf(s);
      if (i + 1 < SEGS.size()) return Setup.say(TITLE.get(s) + ": nothing to do.").append(enter(SEGS.get(i + 1)));
      return Engine.set("DSeg", "").append(Engine.set("DTurn", "")).append(Setup.say("The Diplomacy Phase is over (9)."));
    }
    return Engine.set("DSeg", s).append(Engine.set("DTurn", who.get(0)))
                 .append(Setup.say(TITLE.get(s) + ": " + who.get(0) + " first."));
  }

  /** Offers floated before the round and not made in it: a broken word for each listener to remember (Policy.grudge). */
  static Command unkept() {
    Command c = new NullCommand();
    for (String f : list("Floated")) {
      final String[] p = f.split(">");
      if (p.length == 3 && p[2].startsWith("offer:")) c = c.append(add("Grudges", p[1] + ">" + p[0]));
    }
    return c.append(Engine.set("Floated", ""));
  }

  /** The powers that take a turn in the segment, in Impulse Order. */
  static List<String> powers(String s) {
    final List<String> out = new ArrayList<>();
    for (String pw : Land.ORDER) {
      switch (s) {
        case "Peace": if (!wars(pw).isEmpty()) out.add(pw); break;
        case "Ransom": if (!ransomable(pw).isEmpty()) out.add(pw); break;
        case "Excommunication": if (excommunicated(pw)) out.add(pw); break;
        case "Pay": if (owed(pw) > 0) out.add(pw); break;
        default: out.add(pw);
      }
    }
    return out;
  }

  /** The power whose turn it is ends its part of the segment; after the last one, the next segment. */
  static Command done() {
    if (!on() || seg().isEmpty()) return Engine.refuse("No Diplomacy segment is under way (9).");
    final String pw = turnOf();
    if (!Engine.mayAct(pw)) return Engine.refuse("It is the " + pw + "'s turn in the " + TITLE.get(seg()) + ".");
    if (!Engine.prop("Intervene").isEmpty()) return Engine.refuse(Engine.prop("Intervene").split("\\|")[0] + "'s natural ally decides first (9.6).");
    if (Sue.pending() != null) return Engine.refuse("Finish the peace with the " + Sue.pending()[2] + " first (9.3).");
    if ("Pay".equals(seg()) && owed(pw) > 0) return Engine.refuse(pw + " still owes " + owed(pw) + " CP for its declarations (9.6).");
    // Turn 1 (8.1): the partner confirms England's deal "now", so England is not done while one waits for an answer;
    // the bot England ended at once and a person's France or Hapsburg never had the chance (Claude trial, seed 1)
    if (Engine.turn() == 1 && !Deals.announced().isEmpty())
      return Engine.refuse(Deals.announced().get(0)[1] + " answers England's deal first (9.1).");
    if (Engine.turn() == 1) return Deals.lapse().append(Engine.set("DSeg", "")).append(Engine.set("DTurn", ""))
                                         .append(Setup.say("England is done negotiating; the Diplomacy Phase is over (8.1)."));
    // the next power after this one in Impulse Order that still has a turn in the segment
    String next = "";
    for (String o : powers(seg())) if (Land.ORDER.indexOf(o) > Land.ORDER.indexOf(pw)) { next = o; break; }
    // no "X is done" / "Y next" lines: the log names a power only when it acts (Fable review L5); the status row says
    // whose turn it is
    Command c = new NullCommand();
    if (!next.isEmpty()) return c.append(Engine.set("DealDraft", "")).append(Engine.set("DTurn", next));
    final int s = SEGS.indexOf(seg());
    if ("Negotiation".equals(seg())) c = c.append(Deals.lapse());
    if (s + 1 < SEGS.size()) {
      // the Peace Segment is skipped on the last turn (9.3)
      String nx = SEGS.get(s + 1);
      if ("Peace".equals(nx) && Engine.turn() >= Engine.intProp("LastTurn", 9)) {
        c = c.append(Setup.say("No Peace Segment on the last turn (9.3)."));
        nx = "Ransom";
      }
      return c.append(enter(nx));
    }
    return c.append(Engine.set("DSeg", "")).append(Engine.set("DTurn", "")).append(Setup.say("The Diplomacy Phase is over (9)."));
  }

  // ------------------------------------------------------------------ Peace (9.3): the wars a power is fighting

  static List<String> wars(String pw) {
    final List<String> out = new ArrayList<>();
    for (String o : Land.ORDER) if (Land.atWar(pw, o)) out.add(o);
    return out;
  }

  // ------------------------------------------------------------------ Ransom (9.4)

  /** The power's army leaders held captive by another power, by name. */
  static List<GamePiece> ransomable(String pw) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : Military.captured()) {
      final Data.Leader l = Data.LEADERS.get(Engine.name(g));
      if (l != null && pw.equals(l.power) && !captor(g).isEmpty()) out.add(g);
    }
    return out;
  }

  /** The power whose card holds the captive. */
  static String captor(GamePiece g) {
    final VASSAL.build.module.Map m = Engine.map("Power Cards");
    if (m == null) return "";
    final String loc = m.locationName(g.getPosition());
    final int i = loc == null ? -1 : loc.lastIndexOf(": ");
    return i < 0 ? "" : loc.substring(i + 2);
  }

  /** Where a returned army leader goes: his capital if possible, otherwise a friendly home key (9.1, 9.4). */
  static List<Data.Space> homes(String pw) {
    final List<Data.Space> caps = new ArrayList<>(), keys = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (!pw.equals(s.home) || !Land.friendly(pw, s) || Land.hasEnemy(pw, s)) continue;
      if ("capital".equals(s.type)) caps.add(s); else if (s.key()) keys.add(s);
    }
    return caps.isEmpty() ? keys : caps;
  }

  /** act("ransom", leader[, space]): the captor draws 1 card at random from the ransoming power's hand (9.4). */
  static Command ransom(String[] a) {
    if (!on() || !"Ransom".equals(seg())) return Engine.refuse("Leaders are ransomed in the Ransom Segment (9.4).");
    final String pw = turnOf();
    if (!Engine.mayAct(pw)) return Engine.refuse("It is the " + pw + "'s turn in the Ransom Segment (9.4).");
    GamePiece g = null;
    for (GamePiece x : ransomable(pw)) if (a.length > 0 && a[0].equals(Engine.name(x))) g = x;
    if (g == null) return Engine.refuse("Name one of the " + pw + "'s captured army leaders (9.4).");
    final List<Data.Space> to = homes(pw);
    if (to.isEmpty()) return Engine.refuse(Data.The(pw) + " has no capital or friendly home key for him to return to (9.4).");
    Data.Space s = to.size() == 1 ? to.get(0) : null;
    if (a.length > 1) for (Data.Space x : to) if (x.name.equals(a[1])) s = x;
    if (s == null) return Engine.refuse("Choose where " + a[0] + " returns: " + names(to) + " (9.4).");
    final String by = captor(g);
    return draw(pw, by, "the ransom of " + a[0] + " (9.4)").append(Land.place(g, s))
           .append(Setup.say(a[0] + " is ransomed from " + Data.the(by) + " and returns to " + s.name + " (9.4)."));
  }

  /** One card at random from one hand to another (never a Home card, 6.1). */
  static Command draw(String from, String to, String why) {
    final List<GamePiece> h = Events.drawable(from);
    if (h.isEmpty()) return Setup.say(why + ": " + Data.the(from) + " has no card that can be drawn.");
    final GamePiece p = h.get(Engine.rng().nextInt(h.size()));
    return Cards.toHand(to, p)
           .append(Setup.say(to + " draws 1 card at random from " + Data.the(from) + "'s hand: " + why + "."));
  }

  static String names(List<Data.Space> l) {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : l) out.add(s.name);
    return String.join(", ", out);
  }

  // ------------------------------------------------------------------ Excommunication (9.5)

  static boolean excommunicated(String pw) { return Peace.excommunicated().contains(Engine.ruler(pw).name); }

  /** act("unexcommunicate"): the Papacy draws 1 card from the power's hand, its CP go to St Peter's, then the discard
   *  pile; the -1 Card marker goes (9.5). */
  static Command unexcommunicate() {
    if (!on() || !"Excommunication".equals(seg())) return Engine.refuse("Excommunication is removed in the Excommunication Segment (9.5).");
    final String pw = turnOf();
    if (!Engine.mayAct(pw)) return Engine.refuse("It is the " + pw + "'s turn in the Excommunication Segment (9.5).");
    final List<String> ex = new ArrayList<>(Peace.excommunicated());
    ex.remove(Engine.ruler(pw).name);
    Command c = Engine.set("Excommunicated", String.join(",", ex)).append(removeExcommunication(pw));
    final List<GamePiece> h = Events.drawable(pw);
    if (h.isEmpty()) return c.append(Setup.say(Data.The(pw) + " ends its ruler's excommunication; it has no card the Papacy can draw (9.5)."));
    final GamePiece[] p = {h.get(Engine.rng().nextInt(h.size()))};
    c = c.append(Cards.discardShown(p[0], p));
    final int cp = Worms.cp(p[0]);
    c = c.append(Setup.say(Data.The(pw) + " ends " + Engine.ruler(pw).name + "'s excommunication: the Papacy draws " + Engine.name(p[0])
                           + " from its hand, " + cp + " CP to St Peter's, then to the discard pile (9.5)."));
    for (int i = 0; i < cp; i++) c = c.append(Actions.stPeters());
    return c;
  }

  /** Removes the At War marker between two powers (9.3 step 8). */
  static Command endWar(String a, String b) {
    Command c = Phony.peace(a, b);
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if (!"At War".equals(Engine.name(g))) continue;
      final String at = String.valueOf(g.getProperty("LocationName"));
      if (at.contains(Diplo.PAIR_NAME.get(a)) && at.contains(Diplo.PAIR_NAME.get(b))) {
        final Command r = new VASSAL.command.RemovePiece(g);
        r.execute();
        c = c.append(r);
      }
    }
    return c;
  }

  /** The excommunication marker (-1 Card, or the Two-Player Excommunicated marker) off the power's card. */
  static Command removeExcommunication(String pw) {
    Command c = new NullCommand();
    for (GamePiece p : Engine.pieces(Engine.map("Power Cards"))) {
      final String n = Engine.name(p);
      if (("-1 Card".equals(n) || "Excommunicated".equals(n)) && Engine.near(p, pw)) {
        final Command r = new VASSAL.command.RemovePiece(p);
        r.execute();
        return c.append(r);
      }
    }
    return c;
  }

  // ------------------------------------------------------------------ War (9.6)

  static List<String> dows() { return list("DOWs"); }

  /** Why pw may not declare war on target now, or "" (9.6 restrictions). */
  static String dowBlock(String pw, String target) { return dowBlock(pw, target, true); }

  /** Why pw can't declare war on target, or ""; the restrictions during the Diplomacy Phase only when diplomacy (9.6). */
  static String dowBlock(String pw, String target, boolean diplomacy) {
    if (pw.equals(target)) return "A power can't declare war on itself.";
    if (Engine.samePlayer(pw, target)) return "One player holds " + Data.the(pw) + " and " + Data.the(target) + ": they may never go to war with each other (Scenario Book, Controlling 2 Powers).";
    if (Land.atWar(pw, target)) return pw + " is already at war with " + target + " (9.6).";
    if ("Hungary".equals(target)) return "Only the Ottomans are at war with Hungary-Bohemia (9.6).";
    if ("Scotland".equals(target) && (List.of("Ottoman", "Papacy", "Protestant").contains(pw) || Land.allied(pw, "France")))
      return pw + " can't declare war on Scotland (9.6).";
    if ("Venice".equals(target) && "England".equals(pw)) return "England can't declare war on Venice (9.6).";
    if (Minor.MINORS.contains(target) && !Minor.ally(target).isEmpty())
      return target + " is " + Diplo.anAlly(Minor.ally(target)) + ": declare war on the " + Minor.ally(target) + " instead (9.6).";
    if (Land.allied(pw, target) || list("AlliedNow").contains(pair(pw, target))) return pw + " and " + target + " are allies (9.6).";
    final boolean league = "true".equals(Engine.prop("Schmalkaldic"));
    if ("Protestant".equals(target) && !league) return "No war on the Protestant before the Schmalkaldic League (9.6).";
    if ("Protestant".equals(pw) && !league) return "The Protestant declares no war before the Schmalkaldic League (9.6).";
    if (!diplomacy) return COST.containsKey(pw + ">" + target) || Minor.MINORS.contains(target) ? "" : "The Diplomatic Status Display gives no declaration of war between " + pw + " and " + target + " (9.6).";
    if (list("PeaceMade").contains(pair(pw, target))) return pw + " made peace with " + target + " this Diplomacy Phase (9.6).";
    if ("Scotland".equals(target) && list("PeaceMade").contains(pair(pw, "France"))) return pw + " made peace with France this Diplomacy Phase (9.6).";
    if ("Venice".equals(target) && list("PeaceMade").contains(pair(pw, "Papacy"))) return pw + " made peace with the Papacy this Diplomacy Phase (9.6).";
    if ("Scotland".equals(target) && Land.allied(pw, "France")) return pw + " is allied with France (9.6).";
    if ("Venice".equals(target) && Land.allied(pw, "Papacy")) return pw + " is allied with the Papacy (9.6).";
    if (!COST.containsKey(pw + ">" + target)) return "The Diplomatic Status Display gives no declaration of war between " + pw + " and " + target + " (9.6).";
    return "";
  }

  static String pair(String a, String b) { return Land.ORDER.indexOf(a) <= Land.ORDER.indexOf(b) || Land.ORDER.indexOf(b) < 0 ? a + ">" + b : b + ">" + a; }

  /** The CP cost of a declaration: the box's number, 2 less for the Hapsburgs' first on England after Anne Boleyn (9.6, 21.3). */
  static int cost(String pw, String target) {
    int n = COST.getOrDefault(pw + ">" + target, 0);
    if ("Hapsburg".equals(pw) && "England".equals(target) && "true".equals(Engine.prop("AnneBoleyn")) && !"true".equals(Engine.prop("HapsburgEnglandDOW"))) n -= 2;
    return n;
  }

  /** The declarations and interventions the power must pay for, less what it has paid. */
  static int owed(String pw) {
    if (list("DOWPaid").contains(pw)) return 0;
    int n = 0;
    for (String d : dows()) {
      final String[] f = d.split(">");
      if (f.length == 3 && f[2].equals(pw)) n += 2;
      else if (f.length == 2 && f[0].equals(pw)) n += cost(f[0], f[1]);
    }
    return n;
  }

  /** The targets the power may declare war on now. */
  static List<String> targets(String pw) {
    final List<String> out = new ArrayList<>();
    for (String t : Land.ORDER) if (dowBlock(pw, t).isEmpty()) out.add(t);
    for (String t : Minor.MINORS) if (dowBlock(pw, t).isEmpty()) out.add(t);
    return out;
  }

  /** act("dow", target): a declaration of war in the War Segment (9.6). */
  static Command dow(String[] a) {
    if (!on() || !"War".equals(seg())) return Engine.refuse("War is declared in the War Segment (9.6).");
    final String pw = turnOf();
    if (!Engine.mayAct(pw)) return Engine.refuse("It is the " + pw + "'s turn in the War Segment (9.6).");
    if (!Engine.prop("Intervene").isEmpty()) return Engine.refuse("The natural ally decides first (9.6).");
    final String t = a.length > 0 ? a[0] : "";
    final String why = dowBlock(pw, t);
    if (!why.isEmpty()) return Engine.refuse(why);
    final int n = cost(pw, t);
    Command c = add("DOWs", pw + ">" + t);
    if (Data.MAJORS.contains(t)) {                                         // the bots remember who attacked them (Policy.grudge)
      c = c.append(add("Grudges", t + ">" + pw));
      if (list("Promises").contains(pw + ">" + t)) c = c.append(add("Grudges", t + ">" + pw));   // and a broken word too
    }
    if ("Hapsburg".equals(pw) && "England".equals(t)) c = c.append(Engine.set("HapsburgEnglandDOW", "true"));
    c = c.append(Minor.MINORS.contains(t) ? Minor.marker("At War", pw, t) : Diplo.warMarker(pw, t))
         .append(Setup.say(pw + " declares war on " + t + ", " + n + " CP (9.6 step " + (Minor.MINORS.contains(t) ? 3 : 2) + ")."));
    final String ally = "Scotland".equals(t) ? "France" : "Venice".equals(t) ? "Papacy" : "";
    if (!ally.isEmpty() && !Land.atWar(ally, pw)) {
      c = c.append(Engine.set("Intervene", t + "|" + pw))
           .append(Setup.say((("France".equals(ally)) ? "France" : "The Papacy") + " may spend 2 CP to intervene for " + t + " (9.6 step " + ("Scotland".equals(t) ? 4 : 5) + ")."));
    }
    return c;
  }

  /** act("intervene", "yes"|"no"): France for Scotland, the Papacy for Venice (9.6 steps 4 to 6). */
  static Command intervene(String[] a) {
    final String p = Engine.prop("Intervene");
    if (p.isEmpty()) return Engine.refuse("No intervention is open (9.6).");
    final String[] f = p.split("\\|");
    final String minor = f[0], by = f[1], ally = "Scotland".equals(minor) ? "France" : "Papacy";
    if (!Engine.mayAct(ally)) return Engine.refuse(Data.The(ally) + " decides whether to intervene (9.6).");
    if (a.length == 0 || !"yes".equals(a[0])) return Engine.set("Intervene", "").append(Setup.say(Data.The(ally) + " does not intervene for " + minor + " (9.6)."));
    Command c = Engine.set("Intervene", "").append(on() ? add("DOWs", by + ">" + minor + ">" + ally) : new NullCommand())
                      .append(add("Grudges", by + ">" + ally))
                      .append(Diplo.warMarker(ally, by))
                      .append(Minor.activate(minor, ally, "intervention, 9.6"))
                      .append(Setup.say(Data.The(ally) + " intervenes for " + minor + (on() ? ", 2 CP: " : " without a card (card 3, 21.3): ") + minor + " becomes its ally and " + Data.the(ally)
                                        + " is at war with " + Data.the(by) + " (9.6)."));
    if (Cards.originalEdition()) return on() ? c : c.append(Naval.atWar(by, ally));   // the 2010 rules have no Phony War
    // 9.6 step 6: Phony War for the declarer
    final GamePiece m = Religion.clone(minor + " phony war -1 VP");
    final int[] at = Setup.region("Power Cards", (by.equals("England") ? "English" : by.equals("France") ? "French" : by) + " Bonus VP: " + by);
    if (m != null && at != null) c = c.append(Engine.map("Power Cards").placeOrMerge(m, new java.awt.Point(at[0], at[1])));
    c = c.append(add("PhonyWars", by + ":" + minor + ":" + ally))
         .append(Setup.say(Data.The(by) + " takes a Phony War -1 VP marker until it fights " + minor + " or " + Data.the(ally) + " (9.6 step 6)."));
    return on() ? c : c.append(Naval.atWar(by, ally));
  }

  /** Whether this ally intervened for this minor power in this War Segment (9.6). */
  static boolean intervened(String minor, String ally) {
    for (String e : list("DOWs")) if (e.endsWith(">" + minor + ">" + ally)) return true;
    return false;
  }

  /** act("dowpay", card...): the power whose turn it is pays with cards from its hand, CP at least its total, never a
   *  Mandatory Event; the cards go to the discard pile as if played for CP (9.6). */
  static Command pay(String[] a) {
    if (!on() || !"Pay".equals(seg())) return Engine.refuse("Declarations of war are paid at the end of the War Segment (9.6).");
    final String pw = turnOf();
    if (!Engine.mayAct(pw)) return Engine.refuse("It is the " + pw + "'s turn to pay (9.6).");
    final int owe = owed(pw);
    int cp = 0;
    final List<GamePiece> cards = new ArrayList<>();
    for (String n : a) {
      GamePiece g = null;
      for (GamePiece p : DiploEvents.mainHand(pw)) if (n.equals(Engine.name(p)) && !cards.contains(p)) g = p;
      if (g == null) return Engine.refuse(n + " is not in the " + pw + " hand.");
      final Data.Card d = Data.CARDS.get(n);
      if (d != null && d.type().startsWith("Mandatory")) return Engine.refuse("A Mandatory Event can't pay for a declaration of war (9.6).");
      cards.add(g);
      cp += Worms.cp(g);
    }
    if (cp < owe) return Engine.refuse("Those cards give " + cp + " CP; the " + pw + " owes " + owe + " (9.6).");
    Command c = add("DOWPaid", pw);
    final DrawPile d = DrawPile.findDrawPile("Discard Pile");
    final List<String> shown = new ArrayList<>();
    for (GamePiece g : cards) { shown.add(Engine.name(g)); if (d != null) c = c.append(Cards.toPile(g, d)); }
    c = c.append(Setup.say(Data.The(pw) + " pays " + owe + " CP for its declarations with " + String.join(", ", shown) + " (9.6).")).append(done());
    // Auld Alliance and Venetian Alliance as the payment for an intervention: their reinforcements too (cards 69, 108)
    for (GamePiece g : cards) {
      final int n = Engine.cardNumber(g);
      if (n == 69 && "France".equals(pw) && intervened("Scotland", "France") && !MinorEvents.auldSpaces().isEmpty()) {
        c = c.append(Events.record(pw, n)).append(Events.set("auld", "France", "3", ""))
             .append(Setup.say("Auld Alliance paid for the intervention: France adds up to 3 new regulars in Scottish home spaces it controls, not under siege (card 69)."));
      }
      if (n == 108 && "Papacy".equals(pw) && intervened("Venice", "Papacy")) {
        c = c.append(Events.record(pw, n)).append(Events.set("venice6", "Papacy", "1", ""))
             .append(Setup.say("Venetian Alliance paid for the intervention: the Papacy adds 1 Venetian regular and 2 Venetian squadrons in a Papal-controlled port not under siege (card 108)."));
      }
    }
    return c;
  }
}
