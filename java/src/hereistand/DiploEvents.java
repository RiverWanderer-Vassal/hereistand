// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Diplomatic events of the Two-Player Variant (Scenario Book, Two-Player 9) that ask a player to choose, each carried
 * out as the card's text says. The step under way is held in the global property DiploStep: kind|who|count|extra.
 * <ul>
 *   <li>203 Corsair Raid: four dice, a hit on 5 or 6; each hit costs the other player a card or a squadron.</li>
 *   <li>207 Henry Petitions for Divorce: the Papacy picks Divorce Granted or Divorce Refused.</li>
 *   <li>209 Plague: 3 units removed, no more than 1 a space, only from spaces holding more than 1; then a random card.</li>
 *   <li>210 Shipbuilding: the Papacy, then the Protestant, build up to 2 squadrons.</li>
 *   <li>218 Siege of Vienna: 2 Hapsburg or Hungarian land units within 2 spaces of Vienna removed; the units there
 *       may not move this turn (ViennaFrozen).</li>
 * </ul>
 */
final class DiploEvents {
  private DiploEvents() { }

  static String[] step() {
    final String p = Engine.prop("DiploStep");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  static String other(String pw) { return "Papacy".equals(pw) ? "Protestant" : "Papacy"; }

  static Command set(String... f) { return Engine.set("DiploStep", String.join("|", f)); }

  static Command done() { return Engine.set("DiploStep", ""); }

  /** Starts the event; null if this card is not one of these. */
  static Command start(int n, String pw, Random rng) {
    switch (n) {
      case 203: {
        final int[] r = Religion.roll(rng, 4);
        int hits = 0;
        for (int v : r) if (v >= 5) hits++;
        final String victim = other(pw);
        Command c = Setup.say("Corsair Raid: " + Arrays.toString(r) + ", " + hits + " hit" + (hits == 1 ? "" : "s") + " on " + victim + " (card 203).");
        if (hits == 0) return c;
        return c.append(set("corsair", victim, String.valueOf(hits), ""))
                .append(Setup.say(victim + " discards a card or eliminates a squadron for each hit."))
                .append(skipIfStuck());
      }
      case 207:
        return set("henry", "Papacy", "1", "").append(Setup.say("Henry Petitions for Divorce: the Papacy chooses Divorce Granted or Divorce Refused (card 207)."));
      case 209:
        return set("plague", pw, "3", "").append(Setup.say("Plague: " + pw + " removes 3 units, no more than 1 a space, each from a space holding more than 1 (card 209)."))
               .append(skipIfStuck());
      case 210:
        return set("ships", "Papacy", "2", "").append(Setup.say("Shipbuilding: the Papacy builds up to 2 squadrons, then the Protestant up to 2 (card 210)."));
      case 218: {
        final List<String> ids = new ArrayList<>();
        for (Data.Space s : viennaSpaces()) for (GamePiece g : Land.army(s, null, null)) if (Land.isUnit(g) && viennaPower(g)) ids.add(g.getId());
        return Engine.set("ViennaFrozen", String.join(",", ids))
               .append(set("vienna", pw, "2", ""))
               .append(Setup.say("Siege of Vienna: " + pw + " removes 2 Hapsburg or Hungarian land units within 2 spaces of Vienna;"
                                 + " those units there now may not move this turn (card 218)."))
               .append(skipIfStuck());
      }
      case 201: {
        final String major = "Papacy".equals(pw) ? "Papacy" : "France";
        if (major.equals(Minor.ally("Genoa"))) {
          return set("doria", pw, "4", major).append(Setup.say("Andrea Doria: Genoa is already " + (major.equals("France") ? "a French" : "a Papal")
                                                               + " ally, so " + pw + " adds 4 CP of Genoese units (2 CP each) to Genoese home spaces under " + major + " control (card 201)."))
                 .append(skipIfStuck());
        }
        Command c = Minor.ally("Genoa").isEmpty() ? new NullCommand() : Minor.deactivate("Genoa", "Andrea Doria");
        return c.append(Minor.activate("Genoa", major, "Andrea Doria"));
      }
      case 212: {
        final String a = Minor.ally("Venice");
        if (a.isEmpty()) return Minor.activate("Venice", "Papacy", "Venetian Alliance");
        if ("Hapsburg".equals(a)) return Minor.deactivate("Venice", "Venetian Alliance");
        if ("Papacy".equals(a)) {
          return set("venice", "Papacy", "1", "").append(Setup.say("Venetian Alliance: Venice is already a Papal ally, so the Papacy adds"
                                                                   + " 1 Venetian regular and 2 Venetian squadrons in a Papal-controlled port not under siege (card 212)."))
                 .append(skipIfStuck());
        }
        return Setup.say("Venetian Alliance: Venice is a " + Diplo.adj(a) + " ally, which the card does not change (card 212).");
      }
      case 215: {
        final int me = VP.total(pw), them = VP.total(other(pw));
        final String chooser = me == them ? pw : me < them ? pw : other(pw);
        return set("machiavelli", chooser, "1", "").append(Setup.say("Machiavelli: " + chooser + " (" + VP.total(chooser) + " VP to "
                   + VP.total(other(chooser)) + ") chooses an invasion card from the Diplomatic Deck or its discards and plays it (card 215)."))
               .append(skipIfStuck());
      }
      case 204:
        return set("marriage", pw, "1", "").append(Setup.say("Diplomatic Marriage: " + pw + " activates or deactivates a minor power (card 204, 22.2, 22.4)."))
               .append(skipIfStuck());
      case 205: {
        final String opp = other(pw);
        final List<String> names = new ArrayList<>();
        for (GamePiece p : Diplo.cards(opp)) names.add(Engine.name(p));
        Command c = Setup.say("Diplomatic Pressure: " + pw + " looks at " + Data.the(opp) + "'s Diplomatic cards: "
                              + (names.isEmpty() ? "none" : String.join(", ", names)) + " (card 205).");
        if (names.isEmpty()) return c;
        return c.append(set("pressure", pw, "1", "")).append(Setup.say("Papacy".equals(pw)
          ? "The Papacy chooses which one the Protestant plays this turn."
          : "The Protestant chooses: the Papacy discards its card and draws a new one, or the two swap their remaining Diplomatic cards."));
      }
      case 219: {
        if ("Protestant".equals(pw)) {
          final List<String> names = new ArrayList<>();
          for (GamePiece p : mainHand("Protestant")) names.add(Engine.name(p));
          return Setup.say("Spanish Inquisition: the Protestant reveals his hand: " + (names.isEmpty() ? "no cards" : String.join(", ", names)) + " (card 219).");
        }
        final List<String> names = new ArrayList<>();
        for (GamePiece p : Diplo.cards("Protestant")) names.add(Engine.name(p));
        Command c = Setup.say("Spanish Inquisition: the Papacy looks at the Protestant Diplomatic cards: "
                              + (names.isEmpty() ? "none" : String.join(", ", names)) + " (card 219).");
        if (names.isEmpty()) return c;
        return c.append(set("inquisition", "Papacy", "1", "")).append(Setup.say("The Papacy picks one for the Protestant to discard."));
      }
      default: return null;
    }
  }

  /** Genoese home spaces for Andrea Doria's units: "regular|space" or "squadron|port", under the major's control. */
  static List<String> doriaChoices(String major) {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (!"Genoa".equals(s.home) || !major.equals(Engine.control(s))) continue;
      out.add("regular|" + s.name);
      if (!s.seas.isEmpty()) out.add("squadron|" + s.name);
    }
    return out;
  }

  static List<Data.Space> venicePorts() {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if (!s.seas.isEmpty() && "Papacy".equals(Engine.control(s)) && !Land.besieged(s.name, "Papacy")) out.add(s);
    return out;
  }

  /** Diplomatic Marriage's choices for this player: "activate|minor|major" or "deactivate|minor" (card 204, 22.2, 22.4). */
  static List<String> marriageChoices(String pw) {
    final List<String> out = new ArrayList<>();
    for (String m : Minor.MINORS) {
      final String a = Minor.ally(m);
      if (a.isEmpty()) {
        if ("Papacy".equals(pw) && Minor.mayActivate("Papacy", m)) out.add("activate|" + m + "|Papacy");
        if ("Protestant".equals(pw) && List.of("Genoa", "Venice").contains(m)) out.add("activate|" + m + "|Hapsburg");
      }
      else if (List.of("Genoa", "Scotland", "Venice").contains(m)) out.add("deactivate|" + m);
    }
    return out;
  }

  static final List<Integer> INVASIONS = List.of(202, 206, 211, 213, 214, 216);

  /** Machiavelli: invasion cards in the Diplomatic Deck or its discards, not played earlier this turn (card 215). */
  static List<GamePiece> machiavelliChoices() {
    final List<GamePiece> out = new ArrayList<>();
    final List<String> thisTurn = Arrays.asList(Engine.prop("DiploTurnCards").split(","));
    for (String pile : List.of("Diplomatic Deck", "Diplomatic Discards")) {
      for (GamePiece p : Cards.pile(pile)) {
        final int n = Engine.cardNumber(p);
        if (INVASIONS.contains(n) && !thisTurn.contains(String.valueOf(n))) out.add(p);
      }
    }
    return out;
  }

  /** After Machiavelli: the discards (Machiavelli and the invasion card among them) shuffled into the Diplomatic Deck. */
  static Command reshuffleDiplo(GamePiece extra) {
    if (DrawPile.findDrawPile("Diplomatic Deck") == null) return new NullCommand();
    Command c = new NullCommand();
    if (extra != null) c = c.append(Cards.toPile(extra, "Diplomatic Deck"));
    c = c.append(Cards.moveAll("Diplomatic Discards", "Diplomatic Deck", null, null));
    c = c.append(Cards.shuffle("Diplomatic Deck"));
    return c.append(Setup.say("The Diplomatic Deck is reshuffled with its discards (card 215)."));
  }

  static boolean viennaPower(GamePiece g) { return List.of("Hapsburg", "Hungary").contains(Land.UNIT.matcher(Engine.name(g)).replaceAll("$1")); }

  static List<Data.Space> viennaSpaces() {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if (Bonus.within(s, "Vienna", 2)) out.add(s);
    return out;
  }

  /** Main-deck cards in a hand: never Diplomatic cards (Two-Player 6.2). */
  static List<GamePiece> mainHand(String pw) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece p : Engine.hand(pw)) if (!"Diplomacy".equals(Cards.type(p))) out.add(p);
    return out;
  }

  /** Squadrons that may take Corsair Raid hits, as "Power|place". */
  static List<String> squadronChoices(String victim) {
    final List<String> powers = new ArrayList<>();
    if ("Papacy".equals(victim)) {
      powers.add("Papacy");
      for (String m : List.of("Genoa", "Venice", "Scotland")) if (Land.allied("Papacy", m)) powers.add(m);
    }
    else {
      powers.addAll(List.of("France", "Ottoman"));
      if (Land.atWar("Hapsburg", "Papacy")) powers.add("Hapsburg");
    }
    final List<String> out = new ArrayList<>();
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      for (String pw : powers) {
        if (!(pw + " squadron").equals(Engine.name(g))) continue;
        final String k = pw + "|" + g.getProperty("LocationName");
        if (!out.contains(k)) out.add(k);
      }
    }
    return out;
  }

  /** Spaces a Plague unit may come from: holding more than 1 unit, not yet used; as "space|counter". */
  static List<String> plagueChoices() {
    final String[] st = step();
    final List<String> used = st == null || st[3].isEmpty() ? List.of() : List.of(st[3].split(","));
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (used.contains(s.name)) continue;
      int n = 0;
      final List<String> here = new ArrayList<>();
      for (GamePiece g : Minor.forces(s)) {
        if (Land.isUnit(g)) { n += Land.strength(g); if (!here.contains(Engine.name(g))) here.add(Engine.name(g)); }
        else if (Engine.name(g).endsWith(" squadron")) { n++; if (!here.contains(Engine.name(g))) here.add(Engine.name(g)); }
      }
      if (n > 1) for (String h : here) out.add(s.name + "|" + h);
    }
    return out;
  }

  static List<String> viennaChoices() {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : viennaSpaces()) {
      for (GamePiece g : Land.army(s, null, null)) if (Land.isUnit(g) && viennaPower(g) && !out.contains(s.name + "|" + Engine.name(g))) out.add(s.name + "|" + Engine.name(g));
    }
    return out;
  }

  /** Where this power may build a squadron for Shipbuilding (card 210). */
  static List<String> buildChoices(String who) {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (s.seas.isEmpty() || Land.besieged(s.name, Engine.control(s))) continue;
      final String ctl = Engine.control(s);
      if ("Papacy".equals(who)) {
        if ("Papacy".equals(s.home) && "Papacy".equals(ctl)) out.add("Papacy|" + s.name);
        for (String m : List.of("Genoa", "Venice")) if (m.equals(s.home) && m.equals(ctl) && Land.allied("Papacy", m)) out.add(m + "|" + s.name);
      }
      else {
        if ("Marseille".equals(s.name) && "France".equals(ctl)) out.add("France|" + s.name);
        if ("Naples".equals(s.name) && "Hapsburg".equals(ctl)) out.add("Hapsburg|" + s.name);
        if ("Ottoman".equals(s.home) && "Ottoman".equals(ctl)) out.add("Ottoman|" + s.name);
      }
    }
    return out;
  }

  /** Ends the step when nothing is left to choose. */
  static Command skipIfStuck() {
    final String[] st = step();
    if (st == null) return new NullCommand();
    switch (st[0]) {
      case "corsair":
        if (Events.drawable(st[1]).isEmpty() && squadronChoices(st[1]).isEmpty()) return done().append(Setup.say(st[1] + " has no card or squadron to lose: the other hits are lost."));
        return new NullCommand();
      case "plague":
        if (plagueChoices().isEmpty()) return done().append(Setup.say("No more spaces hold more than 1 unit.")).append(plagueCard(st[1]));
        return new NullCommand();
      case "doria":
        if (doriaChoices(st[3]).isEmpty()) return done().append(Setup.say("No Genoese home space is under " + st[3] + " control: no units added."));
        return new NullCommand();
      case "venice":
        if (venicePorts().isEmpty()) return done().append(Setup.say("No Papal-controlled port is free of siege: no Venetian units added."));
        return new NullCommand();
      case "machiavelli":
        if (machiavelliChoices().isEmpty()) return done().append(Setup.say("No invasion card can be chosen.")).append(reshuffleDiplo(null));
        return new NullCommand();
      case "marriage":
        if (marriageChoices(st[1]).isEmpty()) return done().append(Setup.say("No minor power may be activated or deactivated: no effect."));
        return new NullCommand();
      case "vienna":
        if (viennaChoices().isEmpty()) return done().append(Setup.say("No more Hapsburg or Hungarian land units within 2 spaces of Vienna."));
        return new NullCommand();
      default: return new NullCommand();
    }
  }

  /** Plague's last step: a random main-deck card from the other player's hand, never a Home card (card 209). */
  static Command plagueCard(String pw) {
    final List<GamePiece> h = new ArrayList<>();
    for (GamePiece p : mainHand(other(pw))) if (!Data.HOME.containsKey(Engine.cardNumber(p))) h.add(p);
    if (h.isEmpty()) return Setup.say(other(pw) + " has no card that Plague may take.");
    final GamePiece p = h.get(Engine.rng().nextInt(h.size()));
    return discard(p).append(Setup.say("Plague: " + Engine.name(p) + " is drawn at random from " + Data.the(other(pw)) + "'s hand and discarded."));
  }

  static Command discard(GamePiece p) {
    final DrawPile d = DrawPile.findDrawPile("Discard Pile");
    return d == null ? new NullCommand() : Cards.toPile(p, d);
  }

  /** One land unit of this counter's type in this space lost (5.2), or the squadron removed. */
  static Command lose(Data.Space s, String counter) {
    for (GamePiece g : Minor.forces(s)) {
      if (!counter.equals(Engine.name(g))) continue;
      if (counter.endsWith(" squadron")) { final Command r = new RemovePiece(g); r.execute(); return r; }
      final String type = Land.UNIT.matcher(counter).replaceAll("$1 $2");
      final List<GamePiece> of = new ArrayList<>();
      for (GamePiece o : Land.army(s, null, null)) if (Land.isUnit(o) && type.equals(Land.UNIT.matcher(Engine.name(o)).replaceAll("$1 $2"))) of.add(o);
      return Land.rebuild(of, type, Land.units(of) - 1);
    }
    return new NullCommand();
  }

  /** The DiploStep answers: "dstep card <name>", "dstep squadron <power> <place>", "dstep unit <space> <counter>",
   *  "dstep build <power> <space>", "dstep granted|refused", "dstep zone <zone>", "dstep mercs <space>",
   *  "dstep regular <space>", "dstep done". */
  static Command act(String[] a, Random rng) {
    final String[] st = step();
    if (st == null) return Engine.refuse("No Diplomatic event is waiting for a choice.");
    if (!Engine.mayAct(st[1])) return Engine.refuse(Data.The(st[1]) + " chooses now.");
    final String what = a.length > 0 ? a[0] : "";
    final int n = Integer.parseInt(st[2]);
    switch (st[0]) {
      case "corsair": {
        Command c;
        if ("card".equals(what)) {   // manifest FAQ: a card drawn at random, never a Home card (card review S8)
          final List<GamePiece> h = Events.drawable(st[1]);
          if (h.isEmpty()) return Engine.refuse(Data.The(st[1]) + " has no card that can be drawn (Home cards never are).");
          final GamePiece p = h.get(rng.nextInt(h.size()));
          c = discard(p).append(Setup.say(Engine.name(p) + " is drawn at random from " + Data.the(st[1]) + "'s hand and discarded (Corsair Raid; FAQ: never a Home card)."));
        }
        else if ("squadron".equals(what) && a.length > 2 && squadronChoices(st[1]).contains(a[1] + "|" + a[2])) {
          c = new NullCommand();
          for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
            if ((a[1] + " squadron").equals(Engine.name(g)) && a[2].equals(String.valueOf(g.getProperty("LocationName")))) {
              final Command r = new RemovePiece(g);
              r.execute();
              c = r;
              break;
            }
          }
          c = c.append(Setup.say(st[1] + " loses a " + a[1] + " squadron in " + a[2] + " (Corsair Raid)."));
        }
        else return Engine.refuse("Discard a card or eliminate one of the squadrons offered (Corsair Raid).");
        return c.append(n > 1 ? set("corsair", st[1], String.valueOf(n - 1), "") : done()).append(skipIfStuck());
      }
      case "plague":
      case "vienna": {
        final boolean plague = "plague".equals(st[0]);
        if (!"unit".equals(what) || a.length < 3 || !(plague ? plagueChoices() : viennaChoices()).contains(a[1] + "|" + a[2])) {
          return Engine.refuse(plague ? "Choose a unit in a space holding more than 1 unit, not one already chosen (Plague)."
                                      : "Choose a Hapsburg or Hungarian land unit within 2 spaces of Vienna (Siege of Vienna).");
        }
        Command c = lose(Data.SPACES.get(a[1]), a[2]).append(Setup.say(st[1] + " removes 1 unit of " + a[2] + " in " + a[1]
                                                                         + (plague ? " (Plague)." : " (Siege of Vienna).")));
        if (n > 1) {
          c = c.append(set(st[0], st[1], String.valueOf(n - 1), plague ? (st[3].isEmpty() ? a[1] : st[3] + "," + a[1]) : ""));
          return c.append(skipIfStuck());
        }
        c = c.append(done());
        return plague ? c.append(plagueCard(st[1])) : c;
      }
      case "ships": {
        if ("done".equals(what)) return nextBuilder(st[1]);
        if ("buildall".equals(what) && n >= 2 && a.length >= 3 && buildChoices(st[1]).contains(a[1] + "|" + a[2])) {
          Command c = new NullCommand();
          int built = 0;
          for (int i = 0; i < n; i++) {
            final GamePiece g = Religion.clone(a[1] + " squadron");
            if (g == null) break;
            c = c.append(Land.place(g, Data.SPACES.get(a[2])));
            built++;
          }
          c = c.append(Setup.say(st[1] + " builds " + built + " " + Diplo.adj(a[1]) + " squadron" + (built == 1 ? "" : "s") + " in " + a[2]
                                 + (built < n ? " (no more in the counter mix)" : "") + " (Shipbuilding)."));
          return c.append(nextBuilder(st[1]));
        }
        if (!"build".equals(what) || a.length < 3 || !buildChoices(st[1]).contains(a[1] + "|" + a[2])) {
          return Engine.refuse("Build in one of the ports offered (Shipbuilding).");
        }
        final GamePiece g = Religion.clone(a[1] + " squadron");
        Command c = g == null ? new NullCommand() : Land.place(g, Data.SPACES.get(a[2]));
        c = c.append(Setup.say(st[1] + " builds a " + Diplo.adj(a[1]) + " squadron in " + a[2] + " (Shipbuilding)."));
        return n > 1 ? c.append(set("ships", st[1], String.valueOf(n - 1), "")) : c.append(nextBuilder(st[1]));
      }
      case "henry": {
        if ("granted".equals(what)) {
          Command c = Setup.say("Divorce Granted: the Papacy draws 1 card; the Protestant adds 4 Hapsburg mercenaries in an Italian"
                                + " Hapsburg-controlled space; the Papacy then calls a debate, Campeggio its debater if in the game (card 207).");
          c = c.append(Diplo.drawMain("Papacy"));
          if (henryMercSpaces().isEmpty()) return c.append(set("henryzone", "Papacy", "1", "")).append(Setup.say("No Italian space is Hapsburg-controlled: no mercenaries."));
          return c.append(set("henrymercs", "Protestant", "1", ""));
        }
        if ("refused".equals(what)) {
          return Setup.say("Divorce Refused: the Papacy adds 3 Hapsburg regulars to Hapsburg-controlled spaces (card 207).")
                 .append(set("henryregs", "Papacy", "3", ""));
        }
        return Engine.refuse("Choose Divorce Granted or Divorce Refused (card 207).");
      }
      case "henrymercs": {
        final Data.Space s = a.length > 1 ? Data.SPACES.get(a[1]) : null;
        if (!"mercs".equals(what) || s == null || !henryMercSpaces().contains(s)) return Engine.refuse("Choose a Hapsburg-controlled space in the Italian language zone (card 207).");
        return Diplo.units("Hapsburg mercenary", 4, s).append(Setup.say("Protestant adds 4 Hapsburg mercenaries in " + s.name + " (card 207)."))
               .append(set("henryzone", "Papacy", "1", ""));
      }
      case "henryzone": {
        if (!"zone".equals(what) || a.length < 2) return Engine.refuse("Choose the language zone of the debate (card 207).");
        Debate.forced = "Campeggio";
        final Command c = Debate.call("Papacy", a[1], rng);
        if (!Engine.refused.isEmpty()) return c;
        return done().append(c);
      }
      case "henryregs": {
        final Data.Space s = a.length > 1 ? Data.SPACES.get(a[1]) : null;
        if (!"regular".equals(what) || s == null || !"Hapsburg".equals(Engine.control(s))) return Engine.refuse("Choose a Hapsburg-controlled space (card 207).");
        final Command c = Diplo.units("Hapsburg regular", 1, s).append(Setup.say("Papacy adds 1 Hapsburg regular in " + s.name + " (card 207)."));
        return c.append(n > 1 ? set("henryregs", "Papacy", String.valueOf(n - 1), "") : done());
      }
      case "doria": {
        if (a.length < 2 || !List.of("regular", "squadron").contains(what) || !doriaChoices(st[3]).contains(what + "|" + a[1])) {
          return Engine.refuse("Choose a Genoese regular or squadron in a Genoese home space under " + st[3] + " control (card 201).");
        }
        final Data.Space s = Data.SPACES.get(a[1]);
        final Command c = ("regular".equals(what) ? Diplo.units("Genoa regular", 1, s) : Diplo.squadron("Genoa", s))
                          .append(Setup.say(st[1] + " adds a Genoese " + what + " in " + s.name + " (Andrea Doria, 2 CP)."));
        return n > 2 ? c.append(set("doria", st[1], String.valueOf(n - 2), st[3])).append(skipIfStuck()) : c.append(done());
      }
      case "venice": {
        final Data.Space s = a.length > 1 ? Data.SPACES.get(a[1]) : null;
        if (!"port".equals(what) || s == null || !venicePorts().contains(s)) return Engine.refuse("Choose a Papal-controlled port not under siege (card 212).");
        return Diplo.units("Venice regular", 1, s).append(Diplo.squadron("Venice", s)).append(Diplo.squadron("Venice", s))
               .append(Setup.say("Papacy adds 1 Venetian regular and 2 Venetian squadrons in " + s.name + " (Venetian Alliance).")).append(done());
      }
      case "marriage": {
        final String key = "activate".equals(what) && a.length > 2 ? "activate|" + a[1] + "|" + a[2] : "deactivate".equals(what) && a.length > 1 ? "deactivate|" + a[1] : "";
        if (!marriageChoices(st[1]).contains(key)) return Engine.refuse("That minor power may not be " + (what.isEmpty() ? "changed" : what + "d") + " by " + st[1] + " (card 204, 22.2, 22.4).");
        return done().append("activate".equals(what) ? Minor.activate(a[1], a[2], "Diplomatic Marriage") : Minor.deactivate(a[1], "Diplomatic Marriage"));
      }
      case "machiavelli": {
        GamePiece p = null;
        for (GamePiece g : machiavelliChoices()) if (a.length > 1 && a[1].equals(Engine.name(g))) p = g;
        if (!"card".equals(what) || p == null) return Engine.refuse("Choose an invasion card from the Diplomatic Deck or its discards, not one played this turn (card 215).");
        final int num = Engine.cardNumber(p);
        Command c = done().append(Setup.say(st[1] + " plays " + Engine.name(p) + " through Machiavelli (card 215)."));
        c = c.append(Diplo.effect(num, st[1], rng));
        return c.append(reshuffleDiplo(p));
      }
      case "pressure": {
        if ("Papacy".equals(st[1])) {
          if (!"card".equals(what) || a.length < 2 || Diplo.cards("Protestant").stream().noneMatch(p -> a[1].equals(Engine.name(p)))) {
            return Engine.refuse("Choose one of the Protestant Diplomatic cards (card 205).");
          }
          return done().append(Engine.set("DiploForced", a[1])).append(Setup.say("Diplomatic Pressure: the Protestant must play " + a[1] + " this turn."));
        }
        final List<GamePiece> theirs = Diplo.cards("Papacy"), mine = Diplo.cards("Protestant");
        if ("discard".equals(what)) {
          Command c = done();
          for (GamePiece p : theirs) c = c.append(Diplo.toDiscards(p)).append(Setup.say("Diplomatic Pressure: the Papacy discards " + Engine.name(p) + " and draws a new Diplomatic card."));
          return c.append(Diplo.drawDiplo("Papacy"));
        }
        if ("swap".equals(what)) {
          Command c = done();
          for (GamePiece p : theirs) c = c.append(Cards.toHand("Protestant", p));
          for (GamePiece p : mine) c = c.append(Cards.toHand("Papacy", p));
          return c.append(Setup.say("Diplomatic Pressure: the Protestant and the Papacy swap their remaining Diplomatic cards."));
        }
        return Engine.refuse("Choose: the Papacy discards its card, or the two swap (card 205).");
      }
      case "inquisition": {
        GamePiece p = null;
        for (GamePiece g : Diplo.cards("Protestant")) if (a.length > 1 && a[1].equals(Engine.name(g))) p = g;
        if (!"card".equals(what) || p == null) return Engine.refuse("Choose one of the Protestant Diplomatic cards (card 219).");
        Command c = done().append(Diplo.toDiscards(p)).append(Setup.say("Spanish Inquisition: the Protestant discards " + Engine.name(p) + "."));
        String rest = "";
        for (GamePiece g : Diplo.cards("Protestant")) if (g != p) rest = Engine.name(g);
        c = c.append(Diplo.drawDiplo("Protestant"));
        if (!rest.isEmpty()) c = c.append(Engine.set("DiploForced", rest)).append(Setup.say("The Protestant draws a Diplomatic card and must play " + rest + " this turn."));
        return c;
      }
      default: return Engine.refuse("Nothing to choose.");
    }
  }

  private static Command nextBuilder(String who) {
    if ("Papacy".equals(who)) return set("ships", "Protestant", "2", "").append(Setup.say("The Protestant may now build up to 2 squadrons (Shipbuilding)."));
    return done();
  }

  static List<Data.Space> henryMercSpaces() {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if ("Italian".equals(s.language) && "Hapsburg".equals(Engine.control(s))) out.add(s);
    return out;
  }

  /** Card 218: units that were within 2 spaces of Vienna may not move this turn. */
  static boolean frozen(GamePiece g) {
    final String f = Engine.prop("ViennaFrozen");
    return !f.isEmpty() && Arrays.asList(f.split(",")).contains(g.getId());
  }

  /** The Turn menu's entries for the step under way. */
  static void menu(javax.swing.JMenu into, java.util.function.Function<String[], javax.swing.JMenuItem> item) {
    final String[] st = step();
    if (st == null) return;
    switch (st[0]) {
      case "corsair":
        if (!Events.drawable(st[1]).isEmpty()) into.add(item.apply(new String[] {"Discard a card drawn at random (not a Home card)", "dstep", "card", "random"}));
        for (String q : squadronChoices(st[1])) {
          final String[] f = q.split("\\|");
          into.add(item.apply(new String[] {"Lose the " + Diplo.adj(f[0]) + " squadron in " + f[1], "dstep", "squadron", f[0], f[1]}));
        }
        break;
      case "plague":
        for (String q : plagueChoices()) { final String[] f = q.split("\\|"); into.add(item.apply(new String[] {f[1] + " in " + f[0], "dstep", "unit", f[0], f[1]})); }
        break;
      case "vienna":
        for (String q : viennaChoices()) { final String[] f = q.split("\\|"); into.add(item.apply(new String[] {f[1] + " in " + f[0], "dstep", "unit", f[0], f[1]})); }
        break;
      case "ships":
        // Both in one port first (Mark, 2026-12-12: on the first offer, the option to place all at one); card 210 lets each
        // squadron go to any port offered, so both in one is a legal choice.
        if (Integer.parseInt(st[2]) >= 2) {
          for (String q : buildChoices(st[1])) { final String[] f = q.split("\\|"); into.add(item.apply(new String[] {"Both squadrons in " + f[1] + " (" + Diplo.adj(f[0]) + ")", "dstep", "buildall", f[0], f[1]})); }
        }
        for (String q : buildChoices(st[1])) { final String[] f = q.split("\\|"); into.add(item.apply(new String[] {Diplo.adj(f[0]) + " squadron in " + f[1], "dstep", "build", f[0], f[1]})); }
        into.add(item.apply(new String[] {"Build no more", "dstep", "done"}));
        break;
      case "doria":
        for (String q : doriaChoices(st[3])) { final String[] f = q.split("\\|"); into.add(item.apply(new String[] {"Genoese " + f[0] + " in " + f[1], "dstep", f[0], f[1]})); }
        break;
      case "venice":
        for (Data.Space s : venicePorts()) into.add(item.apply(new String[] {"Venetian units in " + s.name, "dstep", "port", s.name}));
        break;
      case "marriage":
        for (String q : marriageChoices(st[1])) {
          final String[] f = q.split("\\|");
          if ("activate".equals(f[0])) into.add(item.apply(new String[] {"Activate " + f[1] + " as " + ("Papacy".equals(f[2]) ? "a Papal" : "a Hapsburg") + " ally", "dstep", "activate", f[1], f[2]}));
          else into.add(item.apply(new String[] {"Deactivate " + f[1], "dstep", "deactivate", f[1]}));
        }
        break;
      case "pressure":
        if ("Papacy".equals(st[1])) for (GamePiece g : Diplo.cards("Protestant")) into.add(item.apply(new String[] {"The Protestant must play " + Engine.name(g), "dstep", "card", Engine.name(g)}));
        else {
          into.add(item.apply(new String[] {"The Papacy discards its card and draws another", "dstep", "discard"}));
          into.add(item.apply(new String[] {"Swap the remaining Diplomatic cards", "dstep", "swap"}));
        }
        break;
      case "machiavelli":
        for (GamePiece g : machiavelliChoices()) into.add(item.apply(new String[] {"Play " + Engine.name(g), "dstep", "card", Engine.name(g)}));
        break;
      case "inquisition":
        for (GamePiece g : Diplo.cards("Protestant")) into.add(item.apply(new String[] {"The Protestant discards " + Engine.name(g), "dstep", "card", Engine.name(g)}));
        break;
      case "henry":
        into.add(item.apply(new String[] {"Divorce Granted", "dstep", "granted"}));
        into.add(item.apply(new String[] {"Divorce Refused", "dstep", "refused"}));
        break;
      case "henrymercs":
        for (Data.Space s : henryMercSpaces()) into.add(item.apply(new String[] {"4 Hapsburg mercenaries in " + s.name, "dstep", "mercs", s.name}));
        break;
      case "henryzone":
        for (String z : Debate.ZONES) into.add(item.apply(new String[] {"Debate in the " + z + " zone", "dstep", "zone", z}));
        break;
      case "henryregs":
        for (Data.Space s : Data.SPACES.values()) if ("Hapsburg".equals(Engine.control(s))) into.add(item.apply(new String[] {"1 Hapsburg regular in " + s.name, "dstep", "regular", s.name}));
        break;
      default: break;
    }
  }

  static String title() {
    final String[] st = step();
    if (st == null) return "";
    switch (st[0]) {
      case "corsair": return st[1] + ": Corsair Raid, " + st[2] + " hit" + ("1".equals(st[2]) ? "" : "s") + " to take";
      case "plague": return st[1] + ": Plague, remove " + st[2] + " more unit" + ("1".equals(st[2]) ? "" : "s");
      case "vienna": return st[1] + ": Siege of Vienna, remove " + st[2] + " more unit" + ("1".equals(st[2]) ? "" : "s");
      case "ships": return st[1] + ": Shipbuilding, up to " + st[2] + " more squadron" + ("1".equals(st[2]) ? "" : "s");
      case "henry": return "Papacy: Henry Petitions for Divorce";
      case "doria": return st[1] + ": Andrea Doria, " + st[2] + " CP of Genoese units";
      case "venice": return "Papacy: Venetian Alliance, the port";
      case "marriage": return st[1] + ": Diplomatic Marriage";
      case "pressure": return st[1] + ": Diplomatic Pressure";
      case "inquisition": return "Papacy: Spanish Inquisition";
      case "machiavelli": return st[1] + ": Machiavelli, choose an invasion card";
      case "henrymercs": return "Protestant: 4 Hapsburg mercenaries in Italy";
      case "henryzone": return "Papacy: the debate's language zone";
      case "henryregs": return "Papacy: " + st[2] + " more Hapsburg regular" + ("1".equals(st[2]) ? "" : "s");
      default: return st[0];
    }
  }
}
