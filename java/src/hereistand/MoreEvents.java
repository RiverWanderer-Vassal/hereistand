// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import java.awt.Point;
import java.util.ArrayList;
import java.util.List;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

/**
 * Six-power events of the main deck (v0.7), each as its card text and card FAQ say: Barbary Pirates (9), Dragut (18),
 * Diplomatic Overture (74), Gabelle Revolt (80), Janissaries Rebel (82), Julia Gonzaga (84), Revolt of the Communeros
 * (94), Sale of Moluccas (96), Shipbuilding (100), Imperial Coronation (113), La Forêt's Embassy in Istanbul (114).
 * PirateHavens lists the ports made pirate havens (Algiers counts once Barbary Pirates has occurred, 21.1);
 * Julia is set while Julia Gonzaga waits for a piracy hit in the Tyrrhenian Sea this turn.
 */
final class MoreEvents {
  private MoreEvents() { }

  // ------------------------------------------------------------------ pirate havens (21.1)

  /** Algiers (after Barbary Pirates) and the ports made pirate havens: Ottoman home spaces where only corsairs are built. */
  static boolean haven(Data.Space s) {
    if (s == null) return false;
    if ("Algiers".equals(s.name)) return Rulers.barbary();
    for (String h : Engine.prop("PirateHavens").split(",")) if (h.equals(s.name)) return true;
    return false;
  }

  /** Algiers is out of play until Barbary Pirates (21.1): no unit may enter it. */
  static String algiersBlock(Data.Space to) {
    return to != null && "Algiers".equals(to.name) && !Rulers.barbary() && !Engine.twoPlayer()
           ? "Algiers is out of play until the Barbary Pirates event (21.1)." : "";
  }

  // ------------------------------------------------------------------ the events

  static String block(int n, String pw) {
    switch (n) {
      case 100: return "Protestant".equals(pw) ? "The Protestant may not play Shipbuilding (card 100)." : "";
      case 84: return Rulers.barbary() ? "" : "Julia Gonzaga needs Barbary Pirates (card 9) to have been played (card 84).";
      case 115: return Actions.onMap("Cranmer (reformer)") ? "" : "Thomas Cromwell's event needs Cranmer on the map (card 115; FAQ).";
      default: {
        final String b = MinorEvents.block(n, pw);
        if (b != null) return b;
        final String w = WarEvents.block(n, pw);
        return w == null ? "" : w;
      }
    }
  }

  static Command start(int n, String pw) {
    switch (n) {
      case 9: return barbary();
      case 18: return dragut();
      case 74: {
        if (Cards.originalEdition()) {   // 2010 card: give a card first (not Home or Mandatory), then draw 2
          if (giveable(pw).isEmpty()) return Diplo.drawMain(pw, 2)
                                             .append(Setup.say("Diplomatic Overture: " + pw + " has no card to give and draws 2 cards (card 74, original edition)."));
          return Events.set("overture", pw, "1", "").append(Setup.say("Diplomatic Overture: " + pw + " gives a card to another power, then draws 2 cards (card 74, original edition)."));
        }
        final Command c = Diplo.drawMain(pw, 2);
        if (giveable(pw).isEmpty()) return c.append(Setup.say("Diplomatic Overture: " + pw + " has no card to give (card 74; FAQ)."));
        return c.append(Events.set("overture", pw, "1", "")).append(Setup.say("Diplomatic Overture: " + pw + " draws 2 cards, then gives a card to another power (card 74)."));
      }
      case 80: return Events.unrestStep(pw, "gabelle", 2, "Gabelle Revolt: unrest on up to 2 unoccupied French home spaces (card 80).");
      case 82: {
        boolean war = false;
        for (String o : Land.ORDER) if (!"Ottoman".equals(o) && Land.atWar("Ottoman", o)) war = true;
        final int k = war ? 2 : 4;
        return Events.unrestStep(pw, "janrebel", k, "Janissaries Rebel: unrest on up to " + k + " unoccupied Ottoman home spaces"
                                 + (war ? "" : " (4: the Ottoman is at war with no major power)") + " (card 82).");
      }
      case 84: return Engine.set("Julia", "true").append(Setup.say("Julia Gonzaga: the Ottoman gains 1 VP if piracy scores a hit in the Tyrrhenian Sea later this turn (card 84)."));
      case 94: return Events.unrestStep(pw, "communeros", 3, "Revolt of the Communeros: unrest on up to 3 unoccupied Spanish-speaking spaces (card 94).");
      case 96: {
        final String who = circumnavigator();
        if (who.isEmpty()) return Setup.say("Sale of Moluccas: no power has completed the circumnavigation; no effect (card 96).");
        return Diplo.drawMain(who, 2).append(Setup.say("Sale of Moluccas: " + who + ", who completed the circumnavigation, draws 2 cards (card 96)."));
      }
      case 100:
        return Events.set("ships", pw, "2", "").append(Setup.say("Shipbuilding: " + pw + " adds 2 squadrons in controlled home ports"
                                                                 + ("Ottoman".equals(pw) ? ", or 2 corsairs for each" : "") + " (card 100)."));
      case 115: {   // Thomas Cromwell: take Dissolution of the Monasteries back, or publish an English treatise (card 115)
        final GamePiece d = Cards.find(63, "Discard Pile");
        if (d == null) return cromwellTreatise();
        return Events.set("cromwell", "England", "1", "")
                     .append(Setup.say("Thomas Cromwell: England takes Dissolution of the Monasteries from the discard pile, or publishes a treatise in the English language zone (card 115)."));
      }
      case 113: {
        if (!Rulers.triggered(113)) return Setup.say("Imperial Coronation: Charles V is not in the Italian language zone; no cards (card 113).");
        Command c = Diplo.drawMain("Hapsburg");
        if (!"Hapsburg".equals(pw)) c = c.append(Diplo.drawMain(pw));
        return c.append(Setup.say("Imperial Coronation: Charles V is crowned in Italy; the Hapsburgs" + ("Hapsburg".equals(pw) ? "" : " and " + pw)
                                  + " draw 1 card (card 113)."));
      }
      case 114: {
        if (!Rulers.triggered(114)) return Setup.say("La Forêt's Embassy in Istanbul: France and the Ottoman are not allied; no cards (card 114).");
        return Diplo.drawMain("France").append(Diplo.drawMain("Ottoman"))
                    .append(Setup.say("La Forêt's Embassy in Istanbul: France and the Ottoman each draw and keep 1 card (card 114)."));
      }
      default: {
        final Command m = MinorEvents.start(n, pw, Engine.rng());
        return m != null ? m : WarEvents.start(n, pw, Engine.rng());
      }
    }
  }

  /** Imperial Coronation needs Charles V in the Italian language zone; La Forêt's Embassy a French-Ottoman alliance. */
  static Boolean triggered(int n) {
    switch (n) {
      case 113: {
        for (Data.Space s : Data.SPACES.values()) {
          if (!"Italian".equals(s.language)) continue;
          for (GamePiece g : Religion.at(s)) if ("Charles V".equals(Engine.name(g))) return true;
        }
        return false;
      }
      case 114: return Land.allied("France", "Ottoman");
      case 97: return WorldEvents.scotsTriggered();
      default: return null;
    }
  }

  static String circumnavigator() {
    for (String e : Engine.prop("NWClaims").split(";")) {
      if (e.startsWith("Circumnavigation=")) return e.substring("Circumnavigation=".length()).split(":")[0];
    }
    return "";
  }

  /** Barbary Pirates (9; 21.1): Algiers comes into play under Ottoman control with 2 regulars, 2 corsairs and Barbarossa. */
  static Command barbary() {
    final Data.Space a = Data.SPACES.get("Algiers");
    Command c = new NullCommand();
    final GamePiece m = Religion.clone("Ottoman key control");
    if (m != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(m, new Point(a.x, a.y)));
    c = c.append(Diplo.units("Ottoman regular", 2, a));
    int built = 0;
    for (int i = 0; i < 2; i++) {
      if (!Counters.navalRoom("Ottoman")) break;
      final GamePiece g = Religion.clone("Ottoman corsair");
      if (g != null) { c = c.append(Land.place(g, a)); built++; }
    }
    boolean barb = false;
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) if ("Barbarossa".equals(Engine.name(g))) barb = true;
    if (!barb) { final GamePiece b = Religion.clone("Barbarossa"); if (b != null) c = c.append(Land.place(b, a)); }
    return c.append(Setup.say("Barbary Pirates: Algiers comes into play under Ottoman control with 2 Ottoman regulars, " + built + " corsair"
                              + (built == 1 ? "" : "s") + (built < 2 ? " (no more corsair counters; FAQ)" : "") + " and Barbarossa. The Ottoman may now"
                              + " build corsairs and initiate piracy (card 9; 21.1)."));
  }

  /** Dragut (18): Barbarossa dies; Dragut takes his place at sea or in port, else goes on the Turn Track. */
  static Command dragut() {
    GamePiece barb = null;
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) if ("Barbarossa".equals(Engine.name(g))) barb = g;
    final String where = barb == null ? "" : Naval.where(barb);
    final GamePiece d = Religion.clone("Dragut");
    Command c = Rulers.removeNamed("Barbarossa");
    if (d == null) return c.append(Setup.say("Dragut: Barbarossa dies (card 18)."));
    if (!where.isEmpty()) return c.append(Naval.put(d, where)).append(Setup.say("Dragut: Barbarossa dies; Dragut takes his place in " + where + " (card 18)."));
    final int[] at = Setup.region(Religion.EUROPE, "Turn " + Math.min(9, Engine.turn() + 1));
    if (at != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(d, new Point(at[0], at[1])));
    return c.append(Setup.say("Dragut: Barbarossa dies; Dragut goes on the Turn Track for next turn (card 18)."));
  }

  /** Cards the power may give with Diplomatic Overture: not its Home card, nor a Mandatory Event unless that is all (card 74). */
  static List<GamePiece> giveable(String pw) {
    final List<GamePiece> out = new ArrayList<>(), mand = new ArrayList<>();
    for (GamePiece p : DiploEvents.mainHand(pw)) {
      if (Data.HOME.containsKey(Engine.cardNumber(p))) continue;
      if ("Mandatory".equals(Cards.type(p))) mand.add(p); else out.add(p);
    }
    return out.isEmpty() && !Cards.originalEdition() ? mand : out;   // the 2010 card never gives a Mandatory Event
  }

  /** Where Shipbuilding may add a ship: "space|what" (squadron, minor's squadron, or 2 corsairs). */
  static List<String> shipChoices(String pw) {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (s.seas.isEmpty() || !pw.equals(Engine.control(s)) || Military.underSiege(s)) continue;
      final boolean hv = haven(s);
      if (pw.equals(s.home) && !hv && Counters.navalRoom(pw)) out.add(s.name + "|" + pw + " squadron");
      if (Minor.MINORS.contains(s.home) && pw.equals(Minor.ally(s.home)) && Counters.navalRoom(s.home)) out.add(s.name + "|" + s.home + " squadron");   // FAQ
      if ("Ottoman".equals(pw) && Rulers.barbary() && (hv || "Ottoman".equals(s.home)) && Counters.navalRoom(pw)) out.add(s.name + "|2 Ottoman corsairs");
    }
    return out;
  }

  // ------------------------------------------------------------------ steps

  /** Shows the owner's cards on this computer only, when the viewer is played here (the act runs on the computer of the
   *  player who chose; the Command sent to the others carries no card names). */
  static void showHand(String viewer, String owner) {
    if (java.awt.GraphicsEnvironment.isHeadless() || !Engine.myPowers().contains(viewer)) return;
    final List<String> names = new java.util.ArrayList<>();
    for (GamePiece p : Cards.hand(owner)) names.add(Engine.name(p));
    final String text = names.isEmpty() ? Data.The(owner) + " holds no cards." : Data.The(owner) + " holds:\n" + String.join("\n", names);
    javax.swing.SwingUtilities.invokeLater(() -> javax.swing.JOptionPane.showMessageDialog(VASSAL.build.GameModule.getGameModule().getPlayerWindow(), text,
                                                                                            "Venetian Informant", javax.swing.JOptionPane.PLAIN_MESSAGE));
  }

  static boolean isStep(String[] st) { return List.of("overture", "overture2", "ships", "cromwell", "newleader", "halley", "informant").contains(st[0]); }

  /** Thomas Cromwell's treatise: England decides and targets the English language zone; English treatises cost 2 CP
   *  for the rest of the turn (card 115; FAQ). */
  static Command cromwellTreatise() {
    return Engine.set("CromwellTurn", String.valueOf(Engine.turn())).append(Actions.treatise("England", "English"))
                 .append(Setup.say("Thomas Cromwell: English treatises cost only 2 CP this turn (card 115)."));
  }

  static String title(String[] st) {
    if (!isStep(st)) { final String t = MinorEvents.title(st); return t != null ? t : WarEvents.title(st); }
    switch (st[0]) {
      case "overture": return st[1] + ": Diplomatic Overture, which card to give?";
      case "overture2": return st[1] + ": Diplomatic Overture, give " + st[3] + " to which power?";
      case "cromwell": return "England: Thomas Cromwell, which effect?";
      case "newleader": return st[1] + ": where does " + st[3].split("~")[0] + " enter?";
      case "halley": return st[1] + ": Halley's Comet";
      case "informant": return st[1] + ": Venetian Informant, whose hand?";
      default: return st[1] + ": Shipbuilding, " + st[2] + " more squadron" + ("1".equals(st[2]) ? "" : "s");
    }
  }

  static boolean choices(String[] st, List<String[]> out) {
    if (!isStep(st)) return MinorEvents.choices(st, out) || WarEvents.choices(st, out);
    switch (st[0]) {
      case "overture":
        for (GamePiece p : giveable(st[1])) out.add(new String[] {"Give " + Engine.name(p), "estep", "card", Engine.name(p)});
        break;
      case "overture2":
        for (String o : Engine.players()) if (!o.equals(st[1])) out.add(new String[] {"To " + o, "estep", "power", o});
        break;
      case "informant":
        for (String o : Engine.players()) if (!o.equals(st[1])) out.add(new String[] {"Review " + Data.the(o) + "'s hand", "estep", "power", o});
        break;
      case "halley":
        for (String o : Engine.players()) {
          if (!o.equals(st[1]) && !Events.drawable(o).isEmpty()) out.add(new String[] {Data.The(o) + " loses a card at random", "estep", "discard", o});
          if (!o.equals(st[1]) && !Engine.samePlayer(o, st[1])) out.add(new String[] {Data.The(o) + " skips its next impulse", "estep", "skip", o});   // never the player's own (Mark, 2026-12-16)
        }
        break;
      case "newleader": {
        final String[] f = st[3].split("~");
        out.add(new String[] {f[0] + " in " + ("France".equals(st[1]) ? "Paris" : "London"), "estep", "space", "France".equals(st[1]) ? "Paris" : "London"});
        out.add(new String[] {f[0] + " in " + f[2] + " (" + f[1] + "'s space)", "estep", "space", f[2]});
        break;
      }
      case "cromwell":
        out.add(new String[] {"Take Dissolution of the Monasteries from the discard pile", "estep", "take"});
        out.add(new String[] {"Publish a treatise in the English language zone", "estep", "treatise"});
        break;
      default:
        for (String k : shipChoices(st[1])) { final String[] f = k.split("\\|"); out.add(new String[] {(f[1].startsWith("2") ? f[1] : "1 " + f[1]) + " in " + f[0], "estep", "ship", f[0], f[1]}); }
        out.add(new String[] {"Build no more", "estep", "done"});
    }
    return true;
  }

  static Command act(String[] st, String[] a) {
    if (!isStep(st)) { final Command m = MinorEvents.act(st, a, Engine.rng()); return m != null ? m : WarEvents.act(st, a, Engine.rng()); }
    final String what = a.length > 0 ? a[0] : "";
    switch (st[0]) {
      case "overture": {
        GamePiece card = null;
        for (GamePiece p : giveable(st[1])) if (a.length > 1 && a[1].equals(Engine.name(p))) card = p;
        if (!"card".equals(what) || card == null) return Engine.refuse("Choose a card that is not your Home card (nor a Mandatory Event unless you have only those) (card 74).");
        return Events.set("overture2", st[1], "1", Engine.name(card));
      }
      case "newleader": return Rulers.placeNew(st, a.length > 1 ? a[1] : "");
      case "halley": return Response.halley(a);
      case "informant": {
        final String o = a.length > 1 ? a[1] : "";
        if (!"power".equals(what) || o.equals(st[1]) || !Engine.players().contains(o)) return Engine.refuse("Choose another power (card 109).");
        showHand(st[1], o);
        return Events.done().append(Setup.say("Venetian Informant: " + st[1] + " reviews " + Data.the(o) + "'s hand in secret (card 109)."));
      }
      case "cromwell": {
        if ("treatise".equals(what)) return Events.done().append(cromwellTreatise());
        final GamePiece d = Cards.find(63, "Discard Pile");
        if (!"take".equals(what) || d == null) return Engine.refuse("Take Dissolution of the Monasteries or publish a treatise (card 115).");
        return Events.done().append(Events.toHand("England", d))
                     .append(Setup.say("Thomas Cromwell: Dissolution of the Monasteries goes from the discard pile to England (card 115)."));
      }
      case "overture2": {
        final String to = a.length > 1 ? a[1] : "";
        if (!"power".equals(what) || to.equals(st[1]) || !Engine.players().contains(to)) return Engine.refuse("Choose another power (card 74).");
        GamePiece card = null;
        for (GamePiece p : DiploEvents.mainHand(st[1])) if (st[3].equals(Engine.name(p))) card = p;
        if (card == null) return Events.done();
        // the card given is not shown to the other players (FAQ): the log names only the powers
        final Command g = Events.toHand(to, card).append(Events.done()).append(Setup.say("Diplomatic Overture: " + st[1] + " gives a card to " + to + "; " + to + " now holds " + Engine.hand(to).size()
                     + " cards (card 74)."));
        return Cards.originalEdition() ? g.append(Diplo.drawMain(st[1])).append(Diplo.drawMain(st[1])) : g;
      }
      default: {
        if ("done".equals(what)) return Events.done().append(Setup.say("Shipbuilding: " + st[1] + " builds no more (card 100)."));
        if (!"ship".equals(what) || a.length < 3 || !shipChoices(st[1]).contains(a[1] + "|" + a[2])) return Engine.refuse("Choose a controlled home port (card 100).");
        final Data.Space s = Data.SPACES.get(a[1]);
        Command c;
        if (a[2].startsWith("2 ")) {
          c = new NullCommand();
          int n = 0;
          for (int i = 0; i < 2 && Counters.navalRoom("Ottoman"); i++) { final GamePiece g = Religion.clone("Ottoman corsair"); if (g != null) { c = c.append(Land.place(g, s)); n++; } }
          c = c.append(Setup.say("Shipbuilding: the Ottoman adds " + n + " corsair" + (n == 1 ? "" : "s") + " in " + s.name + " (card 100)."));
        }
        else c = Diplo.squadron(a[2].replace(" squadron", ""), s).append(Setup.say("Shipbuilding: " + st[1] + " adds 1 " + a[2] + " in " + s.name + " (card 100)."));
        final int left = Integer.parseInt(st[2]) - 1;
        return c.append(left > 0 && !shipChoices(st[1]).isEmpty() ? Events.set("ships", st[1], String.valueOf(left), "") : Events.done());
      }
    }
  }
}
