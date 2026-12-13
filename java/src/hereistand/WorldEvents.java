// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

/**
 * The last six-power events: the New World cards (Galleons 48, Huguenot Raiders 49, Mercator's Map 50, Plantations
 * 53, Potosi Silver Mines 54, Fountain of Youth 77, Search for Cibola 98, Sebastian Cabot 99, Smallpox 101, Colonial
 * Governor/Native Uprising 111), and Roxelana (42), Spanish Inquisition (58), Lady Jane Grey (59), Scots Raid (97) and
 * Thomas More (112), each as its card text and the card manifest's FAQ say.
 *
 * Properties: NWCancelled ("power:kind:turn;..." voyages cancelled by cards 77 and 98: no voyage of that kind until
 * the next turn), NWCabot (powers that have played Sebastian Cabot), Raid ("power|cp" while France spends the Scots Raid
 * CP; the impulse power's 2 CP for the Mandatory Event follow), NoEnglishDebates (the turn Thomas More was executed).
 */
final class WorldEvents {
  private WorldEvents() { }

  /** Scots Raid (97): the spaces the 6 CP may be spent in; land moves stay among them (FAQ). */
  static final List<String> RAID_SPACES = List.of("Stirling", "Glasgow", "Edinburgh", "Berwick", "Carlisle", "York");
  static final List<String> RAID_ACTIONS = List.of("Buy mercenary", "Raise regular troop", "Control unfortified space", "Assault or foreign war");

  // ------------------------------------------------------------------ New World helpers

  static boolean cancelled(String pw, String kind) {
    for (String e : NewWorld.list("NWCancelled", ";")) {
      final String[] f = e.split(":");
      if (f.length == 3 && f[0].equals(pw) && f[1].equals(kind) && f[2].equals(String.valueOf(Engine.turn()))) return true;
    }
    return false;
  }

  /** Why the power may not launch this kind of voyage now because a card cancelled one this turn, or "". */
  static String cancelBlock(String pw, String kind) {
    if (!cancelled(pw, kind)) return "";
    return Data.The(pw) + "'s voyage of " + ("explore".equals(kind) ? "exploration" : "conquest") + " was cancelled this turn: no other until next turn (cards 77, 98).";
  }

  static List<String> eligible(java.util.function.Predicate<String> ok) {
    final List<String> out = new ArrayList<>();
    for (String pw : NewWorld.POWERS) if (ok.test(pw)) out.add(pw);
    return out;
  }

  static List<String> galleonPowers() { return eligible(p -> !NewWorld.has("NWGalleons", p)); }
  static List<String> plantationPowers() { return eligible(p -> !NewWorld.has("NWPlantations", p)); }
  static List<String> mercatorPowers() { return eligible(p -> NewWorld.block(p, "Explore").isEmpty()); }
  static List<String> potosiPowers() {
    return eligible(p -> !NewWorld.colonies().stream().anyMatch(c -> "Potosi".equals(c[1]))
                         && NewWorld.colonies(p).size() < ("Hapsburg".equals(p) ? 3 : 2) && NewWorld.freeColony(p) != null);
  }

  /** Huguenot Raiders (49): England, France or the Protestant with a home port under Protestant influence and no Raider. */
  static List<String> raiderPowers() {
    final List<String> out = new ArrayList<>();
    for (String pw : List.of("England", "France", "Protestant")) {
      if (NewWorld.has("NWRaiders", pw)) continue;
      for (Data.Space s : Data.SPACES.values()) if (pw.equals(s.home) && !s.seas.isEmpty() && Religion.protestant(s)) { out.add(pw); break; }
    }
    return out;
  }

  /** Voyages underway that cards 77 and 98 may cancel: "power:kind[:flag]". */
  static List<String> voyages(boolean conquestsToo) {
    final List<String> out = new ArrayList<>();
    for (String u : NewWorld.underway()) {
      final String[] f = u.split(":");
      if ("explore".equals(f[1]) || (conquestsToo && "conquer".equals(f[1]))) out.add(u);
    }
    return out;
  }

  static String voyageLabel(String u) {
    final String[] f = (u + ":").split(":", -1);
    if ("cabot".equals(f[2])) return "Sebastian Cabot's exploration (" + f[0] + ")";
    return "The " + Diplo.adj(f[0]) + " voyage of " + ("explore".equals(f[1]) ? "exploration" : "conquest");
  }

  /** A fresh copy of a marker (one per power) next to that power's colonies. */
  static Command besideColonies(String marker, String pw) {
    final int[] at = Setup.region(Religion.EUROPE, "Galleons: " + Diplo.adj(pw));
    final GamePiece p = Religion.clone(marker);
    if (at == null || p == null) return new NullCommand();
    return Engine.map(Religion.EUROPE).placeOrMerge(p, new Point(at[0] + 18, at[1] + 18));
  }

  static Command toTurnTrack(String marker) {
    final int[] at = Setup.region(Religion.EUROPE, "Turn " + Math.min(9, Engine.turn() + 1));
    final GamePiece p = NewWorld.find(marker);
    if (at == null || p == null) return new NullCommand();
    return Engine.map(Religion.EUROPE).placeOrMerge(p, new Point(at[0], at[1]));
  }

  static String underwayMarker(String pw, String kind) { return Diplo.adj(pw) + ("explore".equals(kind) ? " Exploration Underway" : " Conquest Underway"); }

  // ------------------------------------------------------------------ Scots Raid (97)

  static boolean raid() { return !Engine.prop("Raid").isEmpty(); }

  static boolean raidSpace(Data.Space s) { return raid() && s != null && RAID_SPACES.contains(s.name); }

  static boolean scotsTriggered() { return "France".equals(Minor.ally("Scotland")); }

  static String raidSpendBlock(String action, String arg) {
    if (!raid()) return "";
    if (!RAID_ACTIONS.contains(action)) return "The Scots Raid CP are spent only on building units, moving, controlling spaces or assaulting (card 97; FAQ: no naval moves).";
    if (!RAID_SPACES.contains(arg)) return "The Scots Raid CP are spent only in Scottish home spaces, Berwick, Carlisle or York (card 97).";
    return "";
  }

  static String raidMoveBlock(Data.Space from, Data.Space to) {
    if (!raid()) return "";
    if (!RAID_SPACES.contains(from.name) || !RAID_SPACES.contains(to.name)) return "Scots Raid moves stay within the Scottish home spaces, Berwick, Carlisle and York (card 97; FAQ).";
    return "";
  }

  /** French leaders that may go to Scotland: not captured, not besieged (FAQ). */
  static List<GamePiece> raidLeaders() {
    final List<GamePiece> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      for (GamePiece g : Religion.at(s)) {
        if (!Land.isLeader(g) || !"France".equals(Data.LEADERS.get(Engine.name(g)).power)) continue;
        if (Land.besieged(s.name, "France") || (Military.underSiege(s) && Land.allied("France", Engine.control(s)))) continue;
        if (RAID_SPACES.contains(s.name) && "Scotland".equals(s.home)) continue;
        out.add(g);
      }
    }
    return out;
  }

  static List<Data.Space> scottishHomes() {
    final List<Data.Space> out = new ArrayList<>();
    for (String n : List.of("Stirling", "Glasgow", "Edinburgh")) {
      final Data.Space s = Data.SPACES.get(n);
      if (s != null && Land.allied("France", Engine.control(s))) out.add(s);
    }
    return out;
  }

  static Command scotsRaid() {
    final Data.Space st = Data.SPACES.get("Stirling");
    Command c = Setup.say("Scots Raid: Scotland is allied to France (card 97).");
    if (st != null && !"France".equals(Engine.control(st))) {
      c = c.append(Land.control("France", st)).append(Setup.say("Stirling switches to French control (card 97)."));
      for (GamePiece g : Minor.forces(st)) {
        final String pw = Minor.unitPower(g);
        if (!"France".equals(pw) && !"Scotland".equals(pw)) c = c.append(Minor.displace(g, st, Land.isUnit(g) ? Land.owner(g) : pw));
      }
    }
    if (raidLeaders().isEmpty() || scottishHomes().isEmpty()) return c.append(startRaid(6));
    return c.append(Events.set("scots", "France", "1", "")).append(Setup.say("Scots Raid: France may first move a French leader to a Scottish home space, and then has 3 CP instead of 6 (card 97)."));
  }

  /** Scots Raid on the 2010 card: why it can't be played now, or "". */
  static String scotsBlock2010() {
    if ("England".equals(Minor.ally("Scotland"))) return "Scotland is allied with England (card 97, original edition).";
    final Data.Space ed = Data.SPACES.get("Edinburgh");
    final String ctl = Engine.control(ed);
    if (Data.MAJORS.contains(ctl) && !ctl.equals(Minor.ally("Scotland"))) return "Edinburgh has been captured by " + ctl + " (card 97, original edition).";
    return "";
  }

  /** Scots Raid on the 2010 card (2010 card manifest): a die + the Scottish units on the map - the English land units in
   *  Edinburgh, Berwick, Carlisle and York; 4 or more: a card at random from England's hand pays for Scottish regulars
   *  in Edinburgh, 2 CP each, and goes to the discard pile. */
  static Command scotsRaid2010(String pw, Random rng) {
    int scots = 0, english = 0;
    for (Data.Space s : Data.SPACES.values()) {
      for (GamePiece g : Religion.at(s)) {
        if (Land.isUnit(g) && "Scotland".equals(Minor.unitPower(g))) scots += Land.units(List.of(g));
        if (Engine.name(g).equals("Scotland squadron")) scots++;
        if (Land.isUnit(g) && "England".equals(Minor.unitPower(g)) && List.of("Edinburgh", "Berwick", "Carlisle", "York").contains(s.name)) english += Land.units(List.of(g));
      }
    }
    final int die = Religion.die(rng, "Scots Raid");
    final int r = die + scots - english;
    Command c = Setup.say("Scots Raid: " + pw + " rolls " + die + " + " + scots + " Scottish units - " + english
                          + " English land units in Edinburgh, Berwick, Carlisle and York = " + r + (r >= 4 ? ", 4 or more" : ", under 4: no raid") + " (card 97, original edition).");
    if (r < 4) return c;
    final List<GamePiece> h = Events.drawable("England");
    if (h.isEmpty()) return c.append(Setup.say("England has no card that can be drawn: no Scottish units are built (card 97)."));
    final GamePiece[] p = {h.get(rng.nextInt(h.size()))};
    c = c.append(Cards.discardShown(p[0], p));
    final int cp = Worms.cp(p[0]), n = cp / 2;
    c = c.append(Setup.say(Engine.name(p[0]) + " is drawn from England's hand (" + cp + " CP) and discarded: " + n + " Scottish regular" + (n == 1 ? "" : "s")
                           + " in Edinburgh, 2 CP each (card 97, original edition)."));
    return n > 0 ? c.append(Diplo.units("Scotland regular", n, Data.SPACES.get("Edinburgh"))) : c;
  }

  static Command startRaid(int cp) {
    return Engine.set("Raid", "France|" + Actions.cp()).append(Engine.set("CP", String.valueOf(cp)))
           .append(Setup.say("Scots Raid: France has " + cp + " CP to build, move, control or assault in the Scottish home spaces, Berwick, Carlisle and York;"
                             + " assaults there need no siege from the start of the impulse (card 97)."));
  }

  /** France is done with the raid: the impulse power has its Mandatory Event CP (6.1). */
  static Command endRaid() {
    final String[] r = (Engine.prop("Raid") + "|0").split("\\|");
    final String left = r[1];
    Command c = Actions.cp() > 0 ? Setup.say("Scots Raid: France's " + Actions.cp() + " CP left are lost (card 97).") : new NullCommand();
    c = c.append(Engine.set("Raid", "")).append(Engine.set("CP", left));
    return c.append(Setup.say("The Scots Raid is over; " + Engine.prop("Impulse") + " has " + left + " CP (6.1)."));
  }

  static Command raidAct(String[] a) {
    if (!raid()) return Engine.refuse("No Scots Raid is under way.");
    if (!Engine.mayAct("France")) return Engine.refuse("France ends the Scots Raid.");
    if (!Land.state().isEmpty() || Combat.window() != null || Response.window() != null || Events.step() != null) return Engine.refuse("Finish the move or battle under way first.");
    return endRaid();
  }

  /** After each action: the raid ends by itself once its CP are spent and nothing is under way. */
  static Command raidCheck() {
    if (!raid() || Actions.cp() > 0) return new NullCommand();
    if (!Land.state().isEmpty() || Combat.window() != null || Response.window() != null || Events.step() != null) return new NullCommand();
    if (!Engine.prop("Artillery").isEmpty() || Naval.pending() != null) return new NullCommand();
    return endRaid();
  }

  // ------------------------------------------------------------------ Roxelana (42)

  static GamePiece suleiman() {
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) for (GamePiece g : Engine.pieces(m)) if ("Suleiman".equals(Engine.name(g))) return g;
    return null;
  }

  /** Spaces Suleiman's formation may assault for free: fortified, besieged, as 15.1 allows, siege begun this impulse too. */
  static List<Data.Space> roxelanaTargets() {
    final List<Data.Space> out = new ArrayList<>();
    final GamePiece s = suleiman();
    final Data.Space at = s == null ? null : WarEvents.spaceOf(s);
    if (at != null && Land.assaultBlock("Ottoman", at, true).isEmpty()) out.add(at);
    return out;
  }

  static boolean suleimanReturnable() {
    final Data.Space ist = Data.SPACES.get("Istanbul");
    final GamePiece s = suleiman();
    if (ist == null || s == null || !"Ottoman".equals(Engine.control(ist))) return false;   // FAQ
    return WarEvents.spaceOf(s) != ist;
  }

  // ------------------------------------------------------------------ Lady Jane Grey (59)

  static boolean janeGrey() {
    return String.valueOf(Engine.turn()).equals(Engine.prop("EnglishRulerTurn")) && !Events.drawable("England").isEmpty();
  }

  static GamePiece topCard() {
    return Cards.top("Main Deck");
  }

  static GamePiece inHand(String pw, String name) {
    for (GamePiece p : Engine.hand(pw)) if (name.equals(Engine.name(p))) return p;
    return name.startsWith("#") ? Cards.byRef(pw, name) : null;
  }

  // ------------------------------------------------------------------ playability

  static String block(int n, String pw) {
    switch (n) {
      case 42:
        if ("Ottoman".equals(pw) && roxelanaTargets().isEmpty()) return "Roxelana: Suleiman's formation has no space it may assault now (card 42).";
        return "";
      case 48: return galleonPowers().isEmpty() ? "Every power already has Galleons (card 48)." : "";
      case 49: return raiderPowers().isEmpty() ? "No power may place a Raider: England, France or the Protestant needs a home port under Protestant influence and no Raider in play (card 49)." : "";
      case 50: return mercatorPowers().isEmpty() ? "No power may launch a voyage of exploration now (card 50; 20.2)." : "";
      case 53: return plantationPowers().isEmpty() ? "Every power already has Plantations (card 53)." : "";
      case 54: return potosiPowers().isEmpty() ? "No power has an open colony box and a colony marker to give up (card 54)." : "";
      case 58: return "";
      case 59: return janeGrey() ? "" : "Lady Jane Grey: England has not changed rulers this turn, or has no card but its Home card (card 59).";
      case 77: return voyages(false).isEmpty() ? "No voyage of exploration is under way (card 77)." : "";
      case 97: return Cards.originalEdition() ? scotsBlock2010() : null;
      case 98: return voyages(true).isEmpty() ? "No voyage of exploration or conquest is under way (card 98)." : "";
      case 99:
        if (!NewWorld.POWERS.contains(pw)) return "Only England, France and the Hapsburgs play Sebastian Cabot (card 99).";
        if (NewWorld.has("NWCabot", pw)) return Data.The(pw) + " has already played Sebastian Cabot: once a game for each power (card 99).";
        return Engine.twoPlayer() ? "There is no New World in the Two-Player Variant." : "";
      case 101:
        if (!NewWorld.POWERS.contains(pw)) return "Only England, France and the Hapsburgs play Smallpox (card 101).";
        if ("Hapsburg".equals(pw) && Engine.turn() == 1) return "The Hapsburgs may not play Smallpox on Turn 1 (card 101; FAQ).";
        return NewWorld.block(pw, "Conquer");
      case 111: return "";
      case 112: return "";
      default: return null;
    }
  }

  // ------------------------------------------------------------------ the events

  static Command start(int n, String pw, Random rng) {
    switch (n) {
      case 42:
        if ("Ottoman".equals(pw)) {
          return Events.set("roxelana", "Ottoman", "1", "").append(Setup.say("Roxelana: Suleiman's formation may make one free assault, even on a space put under siege this impulse (card 42; FAQ)."));
        }
        {
          final Command c = Engine.set("CP", "4").append(Setup.say("Roxelana: " + pw + " has 4 CP and may spend 2 of them to send Suleiman to Istanbul (card 42)."));
          if (!suleimanReturnable()) return c.append(Setup.say("Suleiman can't go to Istanbul now (card 42; FAQ: Istanbul must be under Ottoman control)."));
          return c.append(Events.set("roxelana2", pw, "1", ""));
        }
      case 48: return pick("galleons", pw, galleonPowers(), "Galleons: " + pw + " gives a power the Galleons marker (card 48).");
      case 49: return pick("raiders", pw, raiderPowers(), "Huguenot Raiders: " + pw + " places a Raider for England, France or the Protestant (card 49).");
      case 50: return pick("mercator", pw, mercatorPowers(), "Mercator's Map: " + pw + " launches a voyage of exploration for a power, at no CP cost (card 50).");
      case 53: return pick("plantations", pw, plantationPowers(), "Plantations: " + pw + " gives a power the Plantations marker (card 53).");
      case 54: return pick("potosi", pw, potosiPowers(), "Potosi Silver Mines: " + pw + " places the Potosi marker in a power's open colony box (card 54).");
      case 58: return spanishInquisition();
      case 59: return ladyJaneGrey(pw, rng);
      case 77: return Events.set("fountain", pw, "1", "").append(Setup.say("Fountain of Youth: " + pw + " cancels a voyage of exploration (card 77)."));
      case 98: return Events.set("cibola", pw, "1", "").append(Setup.say("Search for Cibola: " + pw + " cancels a voyage of exploration or conquest (card 98)."));
      case 99: return cabot(pw);
      case 101: return smallpox(pw);
      case 111: return Events.set("governor", pw, "1", "").append(Setup.say("Colonial Governor/Native Uprising: " + pw + " places the marker beside a power's colonies (card 111)."));
      case 112: return thomasMore(pw);
      case 97:
        if (Cards.originalEdition()) return scotsRaid2010(pw, rng);
        return scotsTriggered() ? scotsRaid() : Setup.say("Scots Raid: Scotland is not allied to France, so the event is ignored (card 97).");
      default: return null;
    }
  }

  static Command pick(String step, String pw, List<String> powers, String text) {
    if (powers.size() == 1) return Setup.say(text).append(apply(step, pw, powers.get(0)));
    return Events.set(step, pw, "1", "").append(Setup.say(text));
  }

  static Command apply(String step, String pw, String target) {
    switch (step) {
      case "galleons": {
        final List<String> l = NewWorld.list("NWGalleons", ",");
        l.add(target);
        return NewWorld.setList("NWGalleons", l, ",").append(besideColonies("Galleons", target))
               .append(Setup.say("Galleons for " + Data.the(target) + ": its Galleon results on the New World Riches Table now give a card (card 48)."));
      }
      case "plantations": {
        final List<String> l = NewWorld.list("NWPlantations", ",");
        l.add(target);
        return NewWorld.setList("NWPlantations", l, ",").append(besideColonies("Plantations", target))
               .append(Setup.say("Plantations for " + Data.the(target) + ": +1 on its Colony and Potosi rolls for the rest of the game (card 53)."));
      }
      case "raiders": {
        final List<String> l = NewWorld.list("NWRaiders", ",");
        l.add(target);
        return NewWorld.setList("NWRaiders", l, ",").append(besideColonies(Diplo.adj(target) + " raider", "Hapsburg"))
               .append(Setup.say("A " + Diplo.adj(target) + " Raider goes beside the Hapsburg colonies: it may steal Hapsburg New World cards (card 49; 20.4)."));
      }
      case "mercator":
        return NewWorld.launch(target, "Explore", "mercator").append(NewWorld.place("Mercator's Map", "Crossing Atlantic", false))
               .append(Setup.say("Mercator's Map: +2 on " + Data.the(target) + "'s voyage of exploration (card 50)."));
      default: {   // potosi
        final List<String> cols = NewWorld.list("NWColonies", ";");
        cols.add(target + ":Potosi");
        if (Cards.originalEdition()) {   // the 2010 card takes no colony out of the game
          return NewWorld.setList("NWColonies", cols, ";").append(NewWorld.arrangeColonies())
                 .append(Setup.say("Potosi Silver Mines go to an open " + target + " colony box (card 54, original edition)."));
        }
        final String gone = NewWorld.freeColony(target);
        final List<String> g = NewWorld.list("NWColoniesGone", ",");
        g.add(gone);
        return NewWorld.setList("NWColonies", cols, ";").append(NewWorld.setList("NWColoniesGone", g, ",")).append(NewWorld.arrangeColonies())
               .append(Setup.say("Potosi Silver Mines go to an open " + target + " colony box; the colony of " + gone + " leaves the game (card 54)."));
      }
    }
  }

  static Command cabot(String pw) {
    final List<String> l = NewWorld.list("NWCabot", ",");
    l.add(pw);
    final List<String> u = NewWorld.underway();
    u.add(pw + ":explore:cabot");
    return NewWorld.setList("NWCabot", l, ",").append(NewWorld.setList("NWUnderway", u, ";"))
           .append(Setup.say("Sebastian Cabot (explorer rating 1) sets out for " + Data.the(pw) + ", resolved in the New World Phase: no -1 for Uncharted,"
                             + " and the Exploration Underway marker is not flipped (card 99)."));
  }

  static Command smallpox(String pw) {
    return NewWorld.launch(pw, "Conquer", "smallpox").append(NewWorld.place("Smallpox", "Crossing Atlantic", false))
           .append(Setup.say("Smallpox: +2 on " + Data.the(pw) + "'s voyage of conquest (card 101)."));
  }

  /** Fountain of Youth (77) and Search for Cibola (98): the voyage is cancelled; its marker waits on the Turn Track. */
  static Command cancel(String u, boolean fountain, Random rng) {
    final String[] f = (u + ":").split(":", -1);
    final String pw = f[0], kind = f[1], flag = f[2];
    final List<String> l = NewWorld.underway();
    l.remove(u);
    final List<String> cx = NewWorld.list("NWCancelled", ";");
    cx.add(pw + ":" + kind + ":" + Engine.turn());
    final String card = fountain ? "Fountain of Youth (card 77)" : "Search for Cibola (card 98)";
    Command c = NewWorld.setList("NWUnderway", l, ";").append(NewWorld.setList("NWCancelled", cx, ";"));
    c = c.append(Setup.say(card + ": " + voyageLabel(u) + " is cancelled; no other " + ("explore".equals(kind) ? "exploration" : "conquest") + " for " + Data.the(pw) + " until next turn."));
    if ("mercator".equals(flag)) c = c.append(Rulers.removeNamed("Mercator's Map"));
    if ("smallpox".equals(flag)) c = c.append(Rulers.removeNamed("Smallpox"));
    if (!"cabot".equals(flag)) c = c.append(toTurnTrack(underwayMarker(pw, kind)));
    if (!fountain) return c;
    final int d = Religion.die(rng, "Fountain of Youth");
    if (d <= 3) return c.append(Setup.say("Fountain of Youth: the die is " + d + "; no explorer is lost (card 77)."));
    if ("cabot".equals(flag)) {
      return c.append(Setup.say("Fountain of Youth: the die is " + d + "; Sebastian Cabot dies and his card leaves the game (card 77; FAQ)."))
              .append(NewWorld.gone("Cabot (" + Diplo.adj(pw) + ")")).append(Henry.removeCard(99));
    }
    final List<String> pool = NewWorld.explorerPool(pw);
    if (pool.isEmpty()) return c.append(Setup.say("Fountain of Youth: the die is " + d + ", but the " + pw + " has no explorer left (card 77)."));
    final String who = pool.get(rng.nextInt(pool.size()));
    return c.append(Setup.say("Fountain of Youth: the die is " + d + "; " + who + " (" + pw + "), chosen at random, leaves the game (card 77).")).append(NewWorld.gone(who));
  }

  static Command spanishInquisition() {
    Command c = Events.flips("spanish", "Catholic", 2, "Spanish Inquisition: 2 Protestant spaces in the Spanish language zone back to Catholic (card 58).");
    if (spanishCards().isEmpty()) {
      c = c.append(Setup.say("Spanish Inquisition: England and the Protestant have no card the Hapsburgs may discard (card 58; FAQ: never a Home card)."));
      return c.append(afterSpanishDiscard());
    }
    c = c.append(HisHands.show("England", "Hapsburg", "Spanish Inquisition (card 58)")).append(HisHands.show("Protestant", "Hapsburg", "Spanish Inquisition (card 58)"));
    return c.append(Events.set("spaninq", "Hapsburg", "1", "")).append(Setup.say("Spanish Inquisition: the Hapsburgs review the English and Protestant hands and pick a card to discard (card 58)."));
  }

  /** "power~card" the Hapsburgs may discard: never a Home card (FAQ). */
  static List<String[]> spanishCards() {
    final List<String[]> out = new ArrayList<>();
    for (String pw : List.of("England", "Protestant")) {
      for (GamePiece p : Events.drawable(pw)) if (!HisHands.isHidden(p)) out.add(new String[] {pw, Engine.name(p), Engine.name(p)});
      // hidden hands: the cards the service showed the Hapsburgs (HisHands.show)
      for (String[] k : HisHands.shown(pw, "Hapsburg")) out.add(new String[] {pw, k[0], k[1]});
      if (HisHands.on() && HisHands.slots(pw).size() > 0 && HisHands.shown(pw, "Hapsburg").isEmpty()) {
        for (GamePiece p : Events.drawable(pw)) if (HisHands.isHidden(p)) out.add(new String[] {pw, Cards.ref(p), "a card"});
      }
    }
    return out;
  }

  static Command afterSpanishDiscard() {
    Command c = Diplo.drawMain("Hapsburg");
    return c.append(papalDebate("spandebate", "Spanish Inquisition: the Papacy calls a theological debate, in any language zone (card 58)."));
  }

  static List<String[]> debateChoices() {
    final List<String[]> out = new ArrayList<>();
    for (String z : Debate.ZONES) {
      if (!Debate.block("Papacy", z).isEmpty()) continue;
      for (String pool : Debate.defenderPools("Papacy", z)) out.add(new String[] {z, pool});
    }
    return out;
  }

  static Command papalDebate(String step, String text) {
    if (debateChoices().isEmpty()) return Setup.say(text.replace("calls", "can't call").replaceAll(",.*\\(", " (") + " No debate is held: no Papal debater is uncommitted, or no zone has a debate open (18.5; FAQ).");
    return Events.set(step, "Papacy", "1", "").append(Setup.say(text));
  }

  static Command ladyJaneGrey(String pw, Random rng) {
    final List<GamePiece> h = Events.drawable("England");
    final GamePiece a = h.get(rng.nextInt(h.size()));
    final GamePiece b = topCard();
    Command c = Events.toHand(pw, a);
    final String ra = HisHands.isHidden(a) ? Cards.lastRef(pw) : Engine.name(a);
    c = c.append(Setup.say("Lady Jane Grey: " + pw + " draws a card at random from the English hand" + (b == null ? "; the Main Deck is empty" : " and one from the deck") + " (card 59)."));
    String rb = "";
    if (b != null) { c = c.append(Events.toHand(pw, b)); rb = HisHands.on() ? Cards.lastRef(pw) : Engine.name(b); }
    final String names = ra + (b == null ? "" : "~" + rb);
    return c.append(Events.set("janegrey", pw, "1", names));
  }

  static Command thomasMore(String pw) {
    final boolean executed = "England".equals(pw) || "Protestant".equals(pw);
    if (executed) {
      Command c = Setup.say("Thomas More is executed: no debates in the English language zone this turn; England draws a card, then discards one (card 112).");
      c = c.append(Engine.set("NoEnglishDebates", String.valueOf(Engine.turn()))).append(Henry.removeCard(112));
      final int[] at = Setup.region(Religion.EUROPE, "Turn " + Engine.turn());
      final GamePiece m = Religion.clone("Thomas More");
      if (at != null && m != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(m, new Point(at[0], at[1] + 30)));
      c = c.append(Diplo.drawMain("England"));
      return c.append(Events.set("morediscard", "England", "1", ""));
    }
    Command c = Setup.say("Thomas More: the Papacy calls a debate with 1 extra die each round, 3 if it is in England (card 112).");
    if (Henry.status() >= 2) c = c.append(Henry.removeCard(112)).append(Setup.say("Henry has married Anne Boleyn: Thomas More leaves the game (card 112)."));
    return c.append(papalDebate("moredebate", "Thomas More: the Papacy must call a debate if an uncommitted Papal debater is available (card 112; FAQ)."));
  }

  // ------------------------------------------------------------------ steps

  static final List<String> STEPS = List.of("roxelana", "roxelana2", "galleons", "raiders", "mercator", "plantations", "potosi", "fountain", "cibola",
                                            "governor", "spaninq", "spandebate", "janegrey", "morediscard", "moredebate", "scots");

  static String title(String[] st) {
    if (!STEPS.contains(st[0])) return null;
    switch (st[0]) {
      case "roxelana": return "Ottoman: Roxelana, a free assault?";
      case "roxelana2": return st[1] + ": Roxelana, send Suleiman to Istanbul for 2 CP?";
      case "galleons": return st[1] + ": Galleons, for which power?";
      case "raiders": return st[1] + ": Huguenot Raiders, for which power?";
      case "mercator": return st[1] + ": Mercator's Map, for which power?";
      case "plantations": return st[1] + ": Plantations, for which power?";
      case "potosi": return st[1] + ": Potosi Silver Mines, for which power?";
      case "fountain": return st[1] + ": Fountain of Youth, which voyage?";
      case "cibola": return st[1] + ": Search for Cibola, which voyage?";
      case "governor": return st[1] + ": Colonial Governor or Native Uprising, for which power?";
      case "spaninq": return "Hapsburg: Spanish Inquisition, discard which card?";
      case "spandebate": return "Papacy: Spanish Inquisition, debate where?";
      case "janegrey": return st[1] + ": Lady Jane Grey, keep one card, give the other";
      case "morediscard": return "England: Thomas More, discard which card?";
      case "moredebate": return "Papacy: Thomas More, debate where?";
      default: return "France: Scots Raid, move a leader to Scotland?";
    }
  }

  static void powers(List<String> pws, String verb, List<String[]> out) { for (String p : pws) out.add(new String[] {verb + " " + Data.the(p), "estep", "power", p}); }

  static boolean choices(String[] st, List<String[]> out) {
    if (!STEPS.contains(st[0])) return false;
    switch (st[0]) {
      case "roxelana":
        for (Data.Space s : roxelanaTargets()) out.add(new String[] {"Assault " + s.name + " (no CP)", "estep", "space", s.name});
        out.add(new String[] {"No assault", "estep", "none"});
        break;
      case "roxelana2":
        out.add(new String[] {"Send Suleiman to Istanbul (2 of the 4 CP)", "estep", "send"});
        out.add(new String[] {"Keep all 4 CP", "estep", "none"});
        break;
      case "galleons": powers(galleonPowers(), "Galleons for", out); break;
      case "raiders": powers(raiderPowers(), "A Raider for", out); break;
      case "mercator": powers(mercatorPowers(), "Explore for", out); break;
      case "plantations": powers(plantationPowers(), "Plantations for", out); break;
      case "potosi": powers(potosiPowers(), "Potosi for", out); break;
      case "fountain": for (String u : voyages(false)) out.add(new String[] {"Cancel " + voyageLabel(u).replace("The ", "the "), "estep", "voyage", u}); break;
      case "cibola": for (String u : voyages(true)) out.add(new String[] {"Cancel " + voyageLabel(u).replace("The ", "the "), "estep", "voyage", u}); break;
      case "governor":
        for (String p : NewWorld.POWERS) {
          out.add(new String[] {"Colonial Governor for " + Data.the(p), "estep", "power", p, "Colonial Governor"});
          out.add(new String[] {"Native Uprising for " + Data.the(p), "estep", "power", p, "Native Uprising"});
        }
        break;
      case "spaninq": for (String[] k : spanishCards()) out.add(new String[] {"Discard " + k[2] + " (" + k[0] + ")", "estep", "card", k[0], k[1]}); break;
      case "spandebate": case "moredebate":
        for (String[] k : debateChoices()) out.add(new String[] {k[0] + " zone, against a " + k[1] + " debater", "estep", "debate", k[0] + "|" + k[1]});
        break;
      case "janegrey": {
        final String[] n = st[3].split("~");
        for (String keep : n) {
          final String give = n.length > 1 ? (keep.equals(n[0]) ? n[1] : n[0]) : "";
          for (String to : List.of("Protestant", "Papacy")) {
            final String k = Cards.label(st[1], keep), g = Cards.label(st[1], give);
            out.add(new String[] {give.isEmpty() ? "Give " + k + " to the " + to : "Keep " + k + ", give " + g + " to the " + to, "estep", "keep", give.isEmpty() ? "" : keep, to});
            if (give.isEmpty()) break;
          }
          if (give.isEmpty()) {
            out.add(new String[] {"Keep " + keep, "estep", "keep", keep, ""});
            out.add(new String[] {"Give " + Cards.label(st[1], keep) + " to the Papacy", "estep", "keep", "", "Papacy"});
          }
        }
        break;
      }
      case "morediscard": for (GamePiece p : Events.drawable("England")) out.add(new String[] {"Discard " + Engine.name(p), "estep", "card", Engine.name(p)}); break;
      default:
        for (GamePiece g : raidLeaders()) for (Data.Space s : scottishHomes()) {
          out.add(new String[] {Engine.name(g) + " to " + s.name + ", then 3 CP", "estep", "leader", Engine.name(g), s.name});
        }
        out.add(new String[] {"No leader: 6 CP", "estep", "none"});
    }
    return true;
  }

  static Command act(String[] st, String[] a, Random rng) {
    if (!STEPS.contains(st[0])) return null;
    final String what = a.length > 0 ? a[0] : "", arg = a.length > 1 ? a[1] : "";
    final List<String[]> ch = new ArrayList<>();
    choices(st, ch);
    boolean ok = false;
    for (String[] o : ch) if (Arrays.equals(Arrays.copyOfRange(o, 2, o.length), a)) ok = true;
    if (!ok) return Engine.refuse(title(st) + ": choose one of the options offered.");
    switch (st[0]) {
      case "roxelana": {
        if ("none".equals(what)) return Events.done().append(Setup.say("Roxelana: no assault (card 42)."));
        final Data.Space s = Data.SPACES.get(arg);
        return Events.done().append(Setup.say("Roxelana: Suleiman's formation assaults " + s.name + " at no CP cost (card 42).")).append(Land.assault("Ottoman", s, rng));
      }
      case "roxelana2": {
        if ("none".equals(what)) return Events.done().append(Setup.say("Roxelana: " + st[1] + " keeps all 4 CP (card 42)."));
        final Data.Space ist = Data.SPACES.get("Istanbul");
        final GamePiece s = suleiman();
        return Events.done().append(Engine.set("CP", String.valueOf(Math.max(0, Actions.cp() - 2)))).append(Land.place(s, ist))
               .append(Setup.say("Roxelana: Suleiman goes to Istanbul" + (Military.captured().contains(s) ? ", released from captivity" : "") + "; " + st[1] + " has 2 CP left (card 42; FAQ)."));
      }
      case "galleons": case "raiders": case "mercator": case "plantations": case "potosi":
        return Events.done().append(apply(st[0], st[1], arg));
      case "fountain": case "cibola": return Events.done().append(cancel(arg, "fountain".equals(st[0]), rng));
      case "governor": {
        final String side = a[2];
        final String[] old = (Engine.prop("NWGovernor") + "|").split("\\|", -1);
        Command c = Events.done().append(Engine.set("NWGovernor", arg + "|" + side));
        final GamePiece m = NewWorld.find("Colonial Governor");
        final boolean flipNow = m == null ? "Native Uprising".equals(side) : !side.equals(old[1].isEmpty() ? "Colonial Governor" : old[1]);
        final int[] at = Setup.region(Religion.EUROPE, "Galleons: " + Diplo.adj(arg));
        GamePiece p = m == null ? Religion.clone("Colonial Governor") : m;
        if (p != null && at != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(p, new Point(at[0] - 18, at[1] + 18)));
        if (p != null && flipNow) c = c.append(NewWorld.flipPiece(p));
        return c.append(Setup.say(side + " beside the " + Diplo.adj(arg) + " colonies: its next No Effect on the New World Riches Table becomes "
                                  + ("Native Uprising".equals(side) ? "Eliminated" : "a card") + " (card 111; FAQ: conquests and Potosi too)."));
      }
      case "spaninq": {
        final GamePiece[] p = {inHand(arg, a[2])};
        if (p[0] == null) return Engine.refuse("That card is not in the " + arg + " hand (card 58).");
        final Command d = Cards.discardShown(p[0], p);
        return Events.done().append(d).append(HisHands.clearShown()).append(Setup.say("Spanish Inquisition: the Hapsburgs discard " + Engine.name(p[0]) + " from the " + arg + " hand (card 58; FAQ: their choice)."))
               .append(afterSpanishDiscard());
      }
      case "spandebate": case "moredebate": {
        final boolean more = "moredebate".equals(st[0]);
        if (more) { Debate.extraEach = "English".equals(arg.split("\\|")[0]) ? 3 : 1; }
        final Command d = Debate.call("Papacy", arg, rng);
        Debate.extraEach = 0;
        if (!Engine.refused.isEmpty()) return d;
        return Events.done().append(d);
      }
      case "janegrey": {
        final String keep = arg, to = a[2];
        final String[] n = st[3].split("~");
        Command c = Events.done();
        for (String name : n) {
          if (name.equals(keep)) { c = c.append(Setup.say("Lady Jane Grey: " + st[1] + " keeps a card (card 59).")); continue; }
          final GamePiece p = inHand(st[1], name);
          if (p != null && !to.isEmpty()) c = c.append(Events.toHand(to, p)).append(Setup.say("Lady Jane Grey: " + st[1] + " gives a card to the " + to + " (card 59; FAQ: a Mandatory Event may be given)."));
        }
        return c;
      }
      case "morediscard": {
        final GamePiece p = inHand("England", arg);
        return Events.done().append(Response.discard(p)).append(Setup.say("Thomas More: England discards " + arg + " (card 112)."));
      }
      default: {
        if ("none".equals(what)) return Events.done().append(startRaid(6));
        GamePiece g = null;
        for (GamePiece x : raidLeaders()) if (arg.equals(Engine.name(x))) g = x;
        final Data.Space s = Data.SPACES.get(a[2]);
        return Events.done().append(Land.place(g, s)).append(Setup.say("Scots Raid: " + arg + " goes to " + s.name + " (card 97).")).append(startRaid(3));
      }
    }
  }
}
