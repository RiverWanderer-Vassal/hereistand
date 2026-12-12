// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayList;
import java.util.List;

/**
 * The Two-Player Variant's two ways for the Papacy to end a war (Scenario Book, Two-Player 9, "Removing At War Status"),
 * at the start of the Diplomacy Phase, before the Diplomatic cards are played:
 * <ul>
 *   <li>Papal Bull, against France or the Hapsburgs whose ruler is not yet excommunicated: excommunicate the ruler,
 *       end the war, then regain one Papal home space held by that power or draw 1 card;</li>
 *   <li>sue for peace: end the war, 1 War Winner VP to the Protestant, the Papacy removes 2 of its units, then may give
 *       the Protestant 1 more War Winner VP for each Papal home space it regains from that power.</li>
 * </ul>
 * Global property Peace holds the step under way: stage|power|units still to remove (stages lose, reclaim, bull).
 * "Excommunicated" lists the rulers excommunicated so far.
 */
final class Peace {
  private Peace() { }

  static final List<String> FOES = List.of("France", "Hapsburg", "Ottoman");

  static String[] pending() {
    final String p = Engine.prop("Peace");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  /** Why the Papacy may not end a war now, or "". */
  static String block() {
    if (!Engine.twoPlayer()) return "Only the Two-Player Variant ends wars this way (Two-Player 9); use the Peace Segment (9.3).";
    if (!"Diplomacy".equals(Engine.phase())) return "The Papacy ends a war at the start of the Diplomacy Phase (Two-Player 9).";
    if (!Diplo.played().isEmpty()) return "Wars end at the start of the Diplomacy Phase, before the Diplomatic cards are played (Two-Player 9).";
    if (pending() != null) return "Finish the peace under way first (Two-Player 9).";
    if (!Engine.mayAct("Papacy")) return "Only the Papacy ends a war (Two-Player 9).";
    return "";
  }

  /** The powers the Papacy is at war with and may make peace with (never the Protestant, Two-Player 9). */
  static List<String> foes() {
    final List<String> out = new ArrayList<>();
    for (String f : FOES) if (Land.atWar("Papacy", f)) out.add(f);
    return out;
  }

  static List<String> excommunicated() {
    final String p = Engine.prop("Excommunicated");
    return p.isEmpty() ? List.of() : List.of(p.split(","));
  }

  static GamePiece bull() {
    for (GamePiece p : Engine.hand("Papacy")) if (Engine.cardNumber(p) == 5) return p;
    return null;
  }

  /** Why Papal Bull may not end this war, or "". */
  static String bullBlock(String power) {
    if (!List.of("France", "Hapsburg").contains(power)) return "Papal Bull ends a war with France or the Hapsburgs only (Two-Player 9).";
    if (bull() == null) return "Papal Bull is not in the Papacy hand (Two-Player 9).";
    final String ruler = Engine.ruler(power).name;
    if (excommunicated().contains(ruler)) return ruler + " has already been excommunicated (Two-Player 9).";
    return "";
  }

  /** Papal home spaces now controlled by this power. */
  static List<Data.Space> homes(String power) {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if ("Papacy".equals(s.home) && power.equals(Engine.control(s))) out.add(s);
    return out;
  }

  /** Papal units on the map (land and naval), as "space|kind" choices for the 2 units removed when suing for peace. */
  static List<String> papalUnits() {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      for (GamePiece g : Land.army(s, "Papacy", null)) {
        if (!Land.isUnit(g) || !"Papacy".equals(Land.owner(g))) continue;
        final String k = s.name + "|" + Land.kind(g);
        if (!out.contains(k)) out.add(k);
      }
      if (Land.squadrons("Papacy", s, true) > 0 && !out.contains(s.name + "|squadron")) out.add(s.name + "|squadron");
    }
    return out;
  }

  /** "peace sue|bull <power>", "peace lose <space> <kind>", "peace reclaim <space>", "peace draw", "peace done". */
  static Command act(String[] a) {
    if (a.length == 0) return Engine.refuse("Say how: sue, bull, lose, reclaim, draw or done.");
    final String[] p = pending();
    switch (a[0]) {
      case "sue":
      case "bull": {
        final String why = block();
        if (!why.isEmpty()) return Engine.refuse(why);
        final String power = a.length > 1 ? a[1] : "";
        if ("Protestant".equals(power)) return Engine.refuse("The Papacy ends wars with France, the Hapsburgs or the Ottomans only (Two-Player 9).");
        if (!foes().contains(power)) return Engine.refuse("The Papacy is not at war with " + (power.isEmpty() ? "that power" : power) + ".");
        if ("bull".equals(a[0])) {
          final String bw = bullBlock(power);
          if (!bw.isEmpty()) return Engine.refuse(bw);
          final String ruler = Engine.ruler(power).name;
          Command c = Setup.say("Papacy plays Papal Bull: " + ruler + " is excommunicated and the war with " + power + " ends (Two-Player 9).");
          c = c.append(endWar(power));
          c = c.append(Engine.set("Excommunicated", String.join(",", plus(excommunicated(), ruler))));
          final GamePiece m = Religion.clone("Excommunicated");
          final java.awt.Rectangle z = zone("Power Cards", "Excomms");
          if (m != null && z != null) c = c.append(Engine.map("Power Cards").placeOrMerge(m, new Point(z.x + 40 + 90 * excommunicated().size(), z.y + z.height / 2)));
          final DrawPile d = DrawPile.findDrawPile("Discard Pile");
          if (d != null) c = c.append(Cards.toPile(bull(), d));
          c = c.append(Engine.set("Peace", "bull|" + power + "|0"));
          return c.append(Setup.say("Papacy now regains one Papal home space held by " + power + ", or draws 1 card."));
        }
        Command c = Setup.say("Papacy sues for peace with " + power + ": the war ends, Protestant gains 1 War Winner VP (Two-Player 9).");
        c = c.append(endWar(power)).append(warWinner());
        if (papalUnits().isEmpty()) return c.append(reclaimOrDone(power));
        return c.append(Engine.set("Peace", "lose|" + power + "|2")).append(Setup.say("Papacy now removes 2 of its units from the map."));
      }
      case "lose": {
        if (p == null || !"lose".equals(p[0])) return Engine.refuse("No Papal units are owed (Two-Player 9).");
        final Data.Space s = a.length > 1 ? Data.SPACES.get(a[1]) : null;
        final String kind = a.length > 2 ? a[2] : "";
        if (s == null || !papalUnits().contains(s.name + "|" + kind)) return Engine.refuse("There is no Papal " + kind + " in " + (s == null ? "that space" : s.name) + ".");
        Command c = removeOne(s, kind);
        c = c.append(Setup.say("Papacy removes 1 " + kind + " from " + s.name + " (Two-Player 9)."));
        final int left = Integer.parseInt(p[2]) - 1;
        if (left > 0 && !papalUnits().isEmpty()) return c.append(Engine.set("Peace", "lose|" + p[1] + "|" + left));
        return c.append(reclaimOrDone(p[1]));
      }
      case "reclaim": {
        if (p == null || !List.of("reclaim", "bull").contains(p[0])) return Engine.refuse("No Papal home space may be regained now (Two-Player 9).");
        final Data.Space s = a.length > 1 ? Data.SPACES.get(a[1]) : null;
        if (s == null || !homes(p[1]).contains(s)) return Engine.refuse((s == null ? "That" : s.name) + " is not a Papal home space held by " + p[1] + " (Two-Player 9).");
        Command c = regain(s, p[1]);
        if ("bull".equals(p[0])) return c.append(Engine.set("Peace", ""));
        c = c.append(warWinner()).append(Setup.say("Protestant gains 1 more War Winner VP for " + s.name + " (Two-Player 9)."));
        return homes(p[1]).isEmpty() ? c.append(Engine.set("Peace", "")) : c;
      }
      case "draw": {
        if (p == null || !"bull".equals(p[0])) return Engine.refuse("Papacy draws a card only after Papal Bull ends a war (Two-Player 9).");
        return Diplo.drawMain("Papacy").append(Engine.set("Peace", ""));
      }
      case "done": {
        if (p == null || !"reclaim".equals(p[0])) return Engine.refuse(p != null && "bull".equals(p[0])
          ? "After Papal Bull the Papacy regains a home space or draws a card (Two-Player 9)." : "Nothing to finish.");
        return Engine.set("Peace", "").append(Setup.say("Papacy regains no more home spaces (Two-Player 9)."));
      }
      default: return Engine.refuse("Say how: sue, bull, lose, reclaim, draw or done.");
    }
  }

  private static Command reclaimOrDone(String power) {
    if (homes(power).isEmpty()) return Engine.set("Peace", "");
    return Engine.set("Peace", "reclaim|" + power + "|0")
           .append(Setup.say("Papacy may give the Protestant 1 War Winner VP for each Papal home space it regains from " + power + "."));
  }

  private static List<String> plus(List<String> a, String b) {
    final List<String> out = new ArrayList<>(a);
    out.add(b);
    return out;
  }

  /** Removes the At War marker between the Papacy and this power. */
  static Command endWar(String power) {
    Command c = new NullCommand();
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if (!"At War".equals(Engine.name(g))) continue;
      final String at = String.valueOf(g.getProperty("LocationName"));
      if (at.contains(Diplo.PAIR_NAME.get(power)) && at.contains("Papacy")) {
        final Command r = new RemovePiece(g);
        r.execute();
        c = c.append(r);
      }
    }
    return c;
  }

  static Command warWinner() {
    final GamePiece m = Religion.clone("War Winner 1 VP");
    final int[] at = Setup.region("Power Cards", "Protestant Bonus VP: Protestant");
    return m == null || at == null ? new NullCommand() : Engine.map("Power Cards").placeOrMerge(m, new Point(at[0], at[1]));
  }

  /** 9.3 step 3: the space returns to Papal control; the foe's units there leave the map. */
  static Command regain(Data.Space s, String from) {
    Command c = Setup.say("Papacy regains " + s.name + " from " + from + " (9.3).");
    for (GamePiece g : Land.army(s, null, null)) {
      if (!Land.isUnit(g) && !Land.isLeader(g)) continue;
      if (Land.isUnit(g) && !from.equals(Land.owner(g))) continue;
      if (Land.isLeader(g) && !from.equals(Data.LEADERS.get(Engine.name(g)).power)) continue;
      final Command r = new RemovePiece(g);
      r.execute();
      c = c.append(r);
    }
    for (GamePiece g : Religion.at(s)) {
      if (Engine.name(g).endsWith(" control")) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    }
    return c.append(Land.setBesieged(s.name, "Papacy", false)).append(Land.clearSiege(s.name));
  }

  /** One unit of this kind: a land counter loses 1 strength (5.2), a squadron goes. */
  static Command removeOne(Data.Space s, String kind) {
    if ("squadron".equals(kind)) {
      for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
        final Point pt = g.getPosition();
        if ("Papacy squadron".equals(Engine.name(g)) && Math.abs(pt.x - s.x) <= 45 && Math.abs(pt.y - s.y) <= 45) {
          final Command r = new RemovePiece(g);
          r.execute();
          return r;
        }
      }
      return new NullCommand();
    }
    final List<GamePiece> of = new ArrayList<>();
    for (GamePiece g : Land.army(s, "Papacy", null)) if (Land.isUnit(g) && "Papacy".equals(Land.owner(g)) && kind.equals(Land.kind(g))) of.add(g);
    return Land.rebuild(of, "Papacy " + kind, Land.units(of) - 1);
  }

  static java.awt.Rectangle zone(String mapName, String zoneName) {
    final VASSAL.build.module.Map m = Setup.findMap(mapName);
    if (m == null) return null;
    for (VASSAL.build.module.map.boardPicker.Board b : m.getBoards()) {
      if (!(b.getGrid() instanceof VASSAL.build.module.map.boardPicker.board.ZonedGrid)) continue;
      final VASSAL.build.module.map.boardPicker.board.mapgrid.Zone z =
        ((VASSAL.build.module.map.boardPicker.board.ZonedGrid) b.getGrid()).findZone(zoneName);
      if (z != null) {
        final java.awt.Rectangle r = z.getBounds();
        final java.awt.Rectangle br = b.bounds();
        return new java.awt.Rectangle(r.x + br.x, r.y + br.y, r.width, r.height);
      }
    }
    return null;
  }
}
