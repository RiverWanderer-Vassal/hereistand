// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Combat cards, and the Response cards that add mercenaries, played before the dice of a field battle (14 step 4),
 * an assault (15.1) or a naval combat (16.2 steps 3 and 4): the attacker declares, then the defender.
 * The window is held in the global property Window: kind|attacker|place|entered|stage|mods|defender, where kind is
 * field, assault or naval, stage is att or def, and mods lists the cards played as "A:number" or "D:number".
 * The window opens only when the side's player holds a card that could be played there.
 */
final class Combat {
  private Combat() { }

  static String[] window() {
    final String p = Engine.prop("Window");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  /** The player who commands this power's units and plays cards for it: itself, or in the Two-Player game the
   *  Papacy or Protestant acting for it (Two-Player 11). */
  static String controller(String power) {
    if (Engine.players().contains(power)) return power;
    for (String p : Engine.players()) if (Land.controls(p, power)) return p;
    return "";
  }

  /** The power whose units fight on this side for this card's player: the attacker, or the first defender. */
  static String defender(String kind, String att, String place) {
    if ("naval".equals(kind)) {
      final String[] dw = Naval.dowBattle();
      if (dw != null && dw[0].equals(att)) return dw[1];
      for (String o : Naval.powersAt(place)) if (Land.atWar(att, o)) return o;
      return "";
    }
    if ("foreign".equals(kind)) return "Independent";   // the foreign units of a Foreign War card (21.7)
    if ("sack".equals(kind)) return "Papacy";           // Sack of Rome: the Papal regulars in Rome (21.5)
    final Data.Space s = Data.SPACES.get(place);
    if ("assault".equals(kind)) return Engine.control(s);
    for (GamePiece g : Land.army(s, null, false)) if (Land.isUnit(g) && Land.atWar(att, Land.owner(g))) return Land.owner(g);
    return "";
  }

  /** Whether the side's player is asked for Combat cards: it holds one, or (hidden hands) it holds cards nobody else
   *  can see, so it is asked whatever they are (core-rules, hidden hands: decide on public information). */
  static boolean mayPlay(String kind, String side, String att, String def, String place, String mods) {
    if (!playable(kind, side, att, def, place, mods).isEmpty()) return true;
    if (!HisHands.on() || ("foreign".equals(kind) && !"A".equals(side))) return false;
    final String player = controller("A".equals(side) ? att : def);
    return !player.isEmpty() && !HisHands.slots(player).isEmpty();
  }

  /** Cards in this player's hand playable for this side now. */
  static List<GamePiece> playable(String kind, String side, String att, String def, String place, String mods) {
    final String power = "A".equals(side) ? att : def, enemy = "A".equals(side) ? def : att;
    final String player = controller(power);
    final List<GamePiece> out = new ArrayList<>();
    if (player.isEmpty()) return out;
    for (GamePiece p : Engine.hand(player)) {
      final int n = Engine.cardNumber(p);
      if (Arrays.asList(mods.split(",")).contains(side + ":" + n)) continue;
      if (ok(n, kind, side, power, enemy, player, place)) out.add(p);
    }
    return out;
  }

  static boolean ok(int n, String kind, String side, String power, String enemy, String player, String place) {
    if (Rulers.maryRules() && "England".equals(player)) return false;   // under Mary I: Combat and Response cards only for CP (21.3)
    if ("sack".equals(kind)) {   // Sack of Rome: a field battle (21.5; card review S7); place is the sacking stack's space
      switch (n) {
        case 24: case 25: return true;                                                   // extra dice
        case 26: return "D".equals(side) && mercs(Data.SPACES.get(place), enemy) > 0;   // bribed: they leave the stack (FAQ: they don't defend)
        case 33: case 36: return "A".equals(side) && !"Ottoman".equals(player);          // more mercenaries in the stack; Papal ones are ignored
        default: return false;
      }
    }
    if ("foreign".equals(kind)) {   // a Foreign War is fought like a field battle (21.7); the foreign side plays no cards
      if (!"A".equals(side)) return false;
      return n == 24 || n == 25 || n == 29 || ((n == 33 || n == 36) && !"Ottoman".equals(player));
    }
    switch (n) {
      case 24: return "field".equals(kind) || "naval".equals(kind);                                    // Arquebusiers
      case 25: return "field".equals(kind);                                                             // Field Artillery
      case 26: return "field".equals(kind) && !"Ottoman".equals(power) && !"Ottoman".equals(enemy)      // Mercenaries Bribed
                      && mercs(Data.SPACES.get(place), enemy) > 0;
      case 27: return "assault".equals(kind) && "D".equals(side) && mercs(Data.SPACES.get(place), enemy) > 0;   // Restless
      case 28: return "assault".equals(kind) && "A".equals(side);                                       // Siege Mining
      case 29: return "field".equals(kind);                                                             // Surprise Attack
      // 2010 card: Hapsburgs only; the 500th adds its use against 3 or more Hapsburg regulars
      case 30: return "field".equals(kind) && ("Hapsburg".equals(power) || !Cards.originalEdition() && hapsburgRegulars(Data.SPACES.get(place), enemy) >= 3);
      case 33: case 36:                                                                                 // Landsknechts, Swiss
        if ("naval".equals(kind)) return false;
        if (n == 33 && "Ottoman".equals(player)) return mercs(Data.SPACES.get(place), enemy) > 0;
        // Two-Player 14: the Papacy and the Protestant add only their own units
        return Land.units(Land.army(Data.SPACES.get(place), player, "assault".equals(kind) && "D".equals(side))) > 0
               || player.equals(power);
      default: return false;
    }
  }

  static int mercs(Data.Space s, String power) {
    int n = 0;
    if (s == null) return 0;
    for (GamePiece g : Land.army(s, power, null)) if ("mercenary".equals(Land.kind(g))) n += Land.strength(g);
    return n;
  }

  static int hapsburgRegulars(Data.Space s, String enemy) {
    if (!"Hapsburg".equals(enemy) || s == null) return 0;
    int n = 0;
    for (GamePiece g : Land.army(s, "Hapsburg", null)) if ("regular".equals(Land.kind(g))) n += Land.strength(g);
    return n;
  }

  /** Opens the window if either side's player could play a card; otherwise resolves at once. */
  static Command start(String kind, String att, String place, String entered) {
    // 15.2: the units inside may join a relief force's battle or be withheld; a person decides, a bot always joins
    if ("field".equals(kind) && Engine.enforced() && !place.equals(Engine.prop("GarrisonAsked")) && !Bot.plays(att)) {
      final Data.Space s = Data.SPACES.get(place);
      final int n = s == null ? 0 : Land.units(Land.garrison(s, att));
      if (n > 0) return Engine.set("Garrison", String.join("|", kind, att, place, entered))
        .append(Setup.say(Data.The(att) + " decides whether the " + n + " unit" + (n == 1 ? "" : "s") + " inside " + place + " join the relief force's battle (15.2)."));
    }
    final String def = defender(kind, att, place);
    if (mayPlay(kind, "A", att, def, place, "")) {
      return Engine.set("Window", String.join("|", kind, att, place, entered, "att", "", def))
             .append(Setup.say(controller(att) + " may declare Combat cards for " + att + " (" + rule(kind) + ")."));
    }
    if (mayPlay(kind, "D", att, def, place, "")) {
      return Engine.set("Window", String.join("|", kind, att, place, entered, "def", "", def))
             .append(Setup.say(controller(def) + " may declare Combat cards for " + def + " (" + rule(kind) + ")."));
    }
    return resolve(kind, att, place, entered, "");
  }

  static String rule(String kind) { return "sack".equals(kind) ? "21.5" : "field".equals(kind) ? "14" : "assault".equals(kind) ? "15.1" : "foreign".equals(kind) ? "21.7" : "16.2"; }

  static Command resolve(String kind, String att, String place, String entered, String mods) {
    switch (kind) {
      case "field": {
        final Data.Space s = Data.SPACES.get(place);
        final java.util.Set<String> defs = new java.util.LinkedHashSet<>();
        for (GamePiece g : Land.army(s, null, false)) if (Land.atWar(att, Land.owner(g))) defs.add(Land.owner(g));
        Command c = Land.battle(att, s, entered, mods);
        if (!Engine.prop("Janissaries").isEmpty()) return c;   // waits for the Ottoman (card 1)
        for (String d : defs) c = c.append(Phony.fight(att, d));   // 9.6 step 6
        return c.append(Minor.hungaryCheck());
      }
      case "assault": {
        final Data.Space s = Data.SPACES.get(place);
        final String ctl = Engine.control(s);
        final boolean happens = Land.units(Land.formation(Land.army(s, att, false))) > 0
            && (Land.units(Land.army(s, ctl, true)) == 0 || java.util.Arrays.asList(Engine.prop("Sieges").split(";")).contains(s.name + ":" + att));
        final Command c = Land.assault(att, s, Engine.rng(), mods);
        return (happens ? c.append(Phony.fight(att, ctl)) : c).append(Minor.hungaryCheck());
      }
      case "foreign": return ForeignWar.fight(att, place, Engine.rng(), mods);
      case "sack": return Military.sack(place + "|" + att, Engine.rng(), mods);
      default: return Naval.resolveCombat(att, place, entered, mods);
    }
  }

  // ------------------------------------------------------------------ Janissaries (card 1), after the rolls

  /** Rolls already made, kept for the battle once the Ottoman has decided on Janissaries; read once. */
  private static String[] preset;

  static String[] takePreset() { final String[] p = preset; preset = null; return p; }

  static int[] ints(String csv) {
    if (csv.isEmpty()) return new int[0];
    return Arrays.stream(csv.split(",")).mapToInt(Integer::parseInt).toArray();
  }

  static String csv(int[] v) { return String.join(",", Arrays.stream(v).mapToObj(String::valueOf).toArray(String[]::new)); }

  static int[] concat(int[] a, int[] b) {
    final int[] o = Arrays.copyOf(a, a.length + b.length);
    System.arraycopy(b, 0, o, a.length, b.length);
    return o;
  }

  /** Janissaries may be played (card 1): the Ottoman fights in this field battle or naval combat and holds its Home
   *  card (14 step 7: after both sides roll, Surprise Attack too). */
  static boolean janissaries(String att, java.util.Collection<String> defs, String mods) {
    if (Engine.twoPlayer() || !Engine.players().contains("Ottoman")) return false;
    if (!"Ottoman".equals(att) && !defs.contains("Ottoman")) return false;
    return Response.held("Ottoman", 1) != null;
  }

  static Command janissaryWindow(String kind, String att, String place, String entered, String mods, int[] ar, int[] dr, int at, int dt, String rolls) {
    return Engine.set("Janissaries", String.join("|", kind, att, place, entered, mods, csv(ar), csv(dr), String.valueOf(at), String.valueOf(dt)))
           .append(Setup.say(rolls + " The Ottoman may now play Janissaries for " + ("field".equals(kind) ? "5" : "4") + " more dice (card 1)."));
  }

  static String[] garrisonPending() {
    final String p = Engine.prop("Garrison");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  /** act("garrison", "join"|"keep"): the besieged power's answer (15.2); then the battle goes on. */
  static Command garrisonAct(String[] a) {
    final String[] g = garrisonPending();
    if (g == null) return Engine.refuse("No relief battle waits for the garrison (15.2).");
    if (!Engine.mayAct(g[1])) return Engine.refuse(Data.The(g[1]) + " decides about its garrison (15.2).");
    final String what = a.length > 0 ? a[0] : "";
    if (!"join".equals(what) && !"keep".equals(what)) return Engine.refuse("The garrison joins or stays inside (15.2).");
    final Command c = Engine.set("Garrison", "").append(Engine.set("GarrisonAsked", g[2])).append(Engine.set("GarrisonKeep", "keep".equals(what) ? g[2] : ""))
      .append(Setup.say("keep".equals(what) ? "The garrison of " + g[2] + " stays inside (15.2)." : "The garrison of " + g[2] + " joins the battle (15.2)."));
    return c.append(start(g[0], g[1], g[2], g[3]));
  }

  static String[] janissaryPending() {
    final String p = Engine.prop("Janissaries");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  /** act("janissaries", "play"|"pass"): the Ottoman's answer; the battle then goes on with the same rolls. */
  static Command janissaryAct(String[] a) {
    final String[] j = janissaryPending();
    if (j == null) return Engine.refuse("No battle waits for Janissaries (card 1).");
    if (!Engine.mayAct("Ottoman")) return Engine.refuse("The Ottoman decides on Janissaries (card 1).");
    final String what = a.length > 0 ? a[0] : "";
    String mods = j[4];
    Command c = Engine.set("Janissaries", "");
    if ("play".equals(what)) {
      final GamePiece card = Response.held("Ottoman", 1);
      if (card == null) return Engine.refuse("The Ottoman no longer holds Janissaries (card 1).");
      final String side = "Ottoman".equals(j[1]) ? "A" : "D";
      mods = (mods.isEmpty() ? "" : mods + ",") + side + ":1";
      c = c.append(Setup.say("The Ottoman plays Janissaries: " + ("field".equals(j[0]) ? "5" : "4") + " more dice (card 1)."))
           .append(Response.discard(card)).append(Events.record("Ottoman", 1));
    }
    else if (!"pass".equals(what)) return Engine.refuse("Play Janissaries or not (card 1).");
    preset = new String[] {j[5], j[6], j[7], j[8]};
    try { return c.append(resolve(j[0], j[1], j[2], j[3], mods)); } finally { preset = null; }
  }

  // ------------------------------------------------------------------ Professional Rowers (card 34), after the naval rolls

  /** The next player after the one named who may play Professional Rowers in a naval combat (16.2 step 6: any power);
   *  with hidden hands every player holding hidden cards is asked in turn (core-rules, hidden hands). */
  static String rowers(String after) {
    final List<String> ps = Engine.players();
    for (int i = after.isEmpty() ? 0 : ps.indexOf(after) + 1; i < ps.size(); i++) {
      final String p = ps.get(i);
      if (Response.held(p, 34) != null || (HisHands.on() && !HisHands.slots(p).isEmpty())) return p;
    }
    return "";
  }

  /** Property Rowers: att|def|loc|context|mods|attack rolls|defence rolls|player asked. */
  static String[] rowersPending() {
    final String p = Engine.prop("Rowers");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  static Command rowersWindow(String att, String def, String loc, String context, String mods, int[] ar, int[] dr, String player, String rolls) {
    return Engine.set("Rowers", String.join("|", att, def, loc, context, mods, csv(ar), csv(dr), player))
           .append(Setup.say(rolls + " " + player + " may play Professional Rowers: 3 more dice for either side (card 34; 16.2 step 6)."));
  }

  /** act("rowers", "A"|"D"|"pass"): Professional Rowers for the attacker or the defender, or not; then the combat goes on. */
  static Command rowersAct(String[] a) {
    final String[] r = rowersPending();
    if (r == null) return Engine.refuse("No naval combat waits for Professional Rowers (card 34).");
    if (!Engine.mayAct(r[7])) return Engine.refuse(Data.The(r[7]) + " decides on Professional Rowers (card 34).");
    final String what = a.length > 0 ? a[0] : "";
    String mods = r[4];
    Command c = Engine.set("Rowers", "");
    if ("A".equals(what) || "D".equals(what)) {
      final GamePiece card = Response.held(r[7], 34);
      if (card == null) return Engine.refuse("Professional Rowers is not in " + Data.the(r[7]) + "'s hand (card 34).");
      mods = (mods.isEmpty() ? "" : mods + ",") + what + ":34";
      c = c.append(Setup.say(r[7] + " plays Professional Rowers: 3 more dice for " + ("A".equals(what) ? r[0] : r[1]) + " in " + r[2] + " (card 34; 16.2 step 6)."))
           .append(Response.discard(card)).append(Events.record(r[7], 34));
    }
    else if (!"pass".equals(what)) return Engine.refuse("Play Professional Rowers for one side, or not (card 34).");
    else {
      final String next = rowers(r[7]);
      c = c.append(Setup.say(r[7] + " does not play Professional Rowers."));
      if (!next.isEmpty()) {
        r[7] = next;
        return c.append(Engine.set("Rowers", String.join("|", r))).append(Setup.say(next + " may play Professional Rowers (card 34; 16.2 step 6)."));
      }
    }
    preset = new String[] {r[5], r[6], "0", "0", "rowers"};
    try { return c.append(resolve("naval", r[0], r[2], r[3], mods)); } finally { preset = null; }
  }

  /** act("combat", card) plays a card; act("combat", "done") ends this side's declarations. */
  static Command act(String[] a) {
    final String[] w = window();
    if (w == null) return Engine.refuse("No battle is waiting for Combat cards.");
    final String side = "att".equals(w[4]) ? "A" : "D";
    final String power = "A".equals(side) ? w[1] : w[6], player = controller(power);
    if (!Engine.mayAct(player)) return Engine.refuse(Data.The(player) + " declares Combat cards now (" + rule(w[0]) + ").");
    final String what = a.length > 0 ? a[0] : "";
    if ("done".equals(what)) {
      if ("att".equals(w[4]) && mayPlay(w[0], "D", w[1], w[6], w[2], w[5])) {
        w[4] = "def";
        return Engine.set("Window", String.join("|", w)).append(Setup.say(player + " declares no more Combat cards; "
                                                                           + controller(w[6]) + " may declare for " + w[6] + " (" + rule(w[0]) + ")."));
      }
      return Engine.set("Window", "").append(resolve(w[0], w[1], w[2], w[3], w[5]));
    }
    GamePiece card = null;
    for (GamePiece p : playable(w[0], side, w[1], w[6], w[2], w[5])) if (what.equals(Engine.name(p))) card = p;
    if (card == null) return Engine.refuse(what + " can't be played in this " + ("naval".equals(w[0]) ? "naval combat" : w[0] + " battle") + " (" + rule(w[0]) + ").");
    final int n = Engine.cardNumber(card);
    Command c = Setup.say(player + " plays " + Engine.name(card) + " for " + power + " (" + rule(w[0]) + ").");
    final DrawPile d = DrawPile.findDrawPile("Discard Pile");
    if (d != null) c = c.append(Cards.toPile(card, d));
    c = c.append(Events.record(player, n));
    c = c.append(immediate(n, w, side, power, player));
    w[5] = (w[5].isEmpty() ? "" : w[5] + ",") + side + ":" + n;
    return c.append(Engine.set("Window", String.join("|", w)));
  }

  /** Effects made at once when declared: mercenaries placed or removed. */
  static Command immediate(int n, String[] w, String side, String power, String player) {
    final Data.Space s = Data.SPACES.containsKey(w[2]) ? Data.SPACES.get(w[2]) : ForeignWar.spot(w[2]);
    final String enemy = "A".equals(side) ? w[6] : w[1];
    switch (n) {
      case 27: {                                                     // Mercenaries Grow Restless (27)
        final List<GamePiece> m = new ArrayList<>();
        for (GamePiece g : Land.army(s, enemy, false)) if ("mercenary".equals(Land.kind(g))) m.add(g);
        Command c = Setup.say("Mercenaries Grow Restless: " + Land.names(m) + " leave play.");
        for (GamePiece g : m) { final Command r = new VASSAL.command.RemovePiece(g); r.execute(); c = c.append(r); }
        return c.append(Land.checkSiege(s));
      }
      case 26: {                                                     // Mercenaries Bribed (26)
        final int half = (mercs(s, enemy) + 1) / 2;
        final List<GamePiece> m = new ArrayList<>();
        for (GamePiece g : Land.army(s, enemy, null)) if ("mercenary".equals(Land.kind(g))) m.add(g);
        Command c = Land.rebuild(m, Land.UNIT.matcher(Engine.name(m.get(0))).replaceAll("$1") + " mercenary", mercs(s, enemy) - half);
        c = c.append(Diplo.units(power + " mercenary", half, "sack".equals(w[0]) ? Data.SPACES.get("Rome") : s));
        return c.append(Setup.say("Mercenaries Bribed: " + half + " of " + enemy + "'s mercenaries change sides and join " + power + "."));
      }
      case 33: case 36: {                                            // Landsknechts (33), Swiss Mercenaries (36)
        if (n == 33 && "Ottoman".equals(player)) {
          final List<GamePiece> m = new ArrayList<>();
          for (GamePiece g : Land.army(s, enemy, null)) if ("mercenary".equals(Land.kind(g))) m.add(g);
          final int left = Math.max(0, mercs(s, enemy) - 2);
          return Land.rebuild(m, Land.UNIT.matcher(Engine.name(m.get(0))).replaceAll("$1") + " mercenary", left)
                 .append(Setup.say("Landsknechts: 2 of " + enemy + "'s mercenaries in " + s.name + " are eliminated."));
        }
        final boolean big = (n == 33 && "Hapsburg".equals(player)) || (n == 36 && ("France".equals(player) || "Ottoman".equals(player)));
        final String who = n == 36 && "Ottoman".equals(player) ? "France" : player;
        final int k = big ? 4 : 2;
        final int[] got = new int[1];
        final Command add = Counters.add(who + " mercenary", k, s, got);
        final String card = n == 33 ? "Landsknechts" : "Swiss Mercenaries";
        return add.append(Setup.say(card + ": " + got[0] + " " + Diplo.adj(who) + " mercenar" + (got[0] == 1 ? "y joins" : "ies join") + " the battle in " + s.name
                                    + (got[0] < k ? " (" + k + " due; the counter mix has no more, 5.2)" : "") + "."));
      }
      default: return new NullCommand();
    }
  }

  /** Extra dice from the cards declared for this side. */
  static int extra(String mods, String side, String power, String kind) {
    int n = 0;
    for (String m : mods.isEmpty() ? new String[0] : mods.split(",")) {
      if (!m.startsWith(side + ":")) continue;
      switch (Integer.parseInt(m.substring(2))) {
        case 24: n += 2; break;
        case 25: n += "France".equals(power) || "Ottoman".equals(power) ? 3 : 2; break;
        case 28: n += 3; break;
        default: break;
      }
    }
    return n;
  }

  static boolean has(String mods, String side, int card) { return Arrays.asList(mods.split(",")).contains(side + ":" + card); }

  static String guideTitle() {
    final String[] w = window();
    if (w == null) return "";
    final String power = "att".equals(w[4]) ? w[1] : w[6];
    return controller(power) + ": Combat cards for " + power + " in " + w[2];
  }

  static void menu(javax.swing.JMenu into, java.util.function.Function<String[], javax.swing.JMenuItem> item) {
    final String[] w = window();
    if (w == null) return;
    final String side = "att".equals(w[4]) ? "A" : "D";
    final String power = "A".equals(side) ? w[1] : w[6];
    if (!Engine.mayAct(controller(power))) return;
    for (GamePiece p : playable(w[0], side, w[1], w[6], w[2], w[5])) into.add(item.apply(new String[] {"Play " + Engine.name(p), "combat", Engine.name(p)}));
    into.add(item.apply(new String[] {"No more Combat cards", "combat", "done"}));
  }
}
