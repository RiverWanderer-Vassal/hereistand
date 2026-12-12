// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayList;
import java.util.List;

/**
 * Suing for peace in the six-power Peace Segment (9.3). The power whose turn it is sues one power it is at war with;
 * global property Sue holds the step under way: stage|loser|winner|units still to remove (stages lose, regain).
 * <ol start="2">
 *   <li>the winner gains a War Winner VP marker (two when the Ottoman is one of the two);</li>
 *   <li>the loser gives up the winner's home spaces it controls; its units there are displaced (12.5);</li>
 *   <li>the loser removes 2 of its own units, land or naval;</li>
 *   <li>to 7. it may regain home keys, captured army leaders and pairs of non-key home spaces held by the winner, each for
 *       a War Winner VP marker or a random card draw from its hand to the winner;</li>
 *   <li>the At War marker goes; peace with the Papacy lifts an excommunication.</li>
 * </ol>
 */
final class Sue {
  private Sue() { }

  static String[] pending() {
    final String p = Engine.prop("Sue");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  /** Why pw may not sue the other power for peace now, or "" (9.3 step 1). */
  static String block(String pw, String other) {
    if (!Land.atWar(pw, other)) return pw + " is not at war with " + other + " (9.3).";
    if (Minor.MINORS.contains(other)) return "No peace is made with a minor power (9.6).";
    if (("Protestant".equals(pw) && List.of("Hapsburg", "Papacy").contains(other)) || ("Protestant".equals(other) && List.of("Hapsburg", "Papacy").contains(pw)))
      return "The Hapsburgs and the Papacy may not sue for peace with the Protestant, nor it with them (9.3).";
    if (Segments.list("Ceded").contains(pw + ">" + other)) return pw + " ceded one of its home spaces to " + other + " this turn and may not sue it for peace (9.3).";
    if (lost(pw, other).isEmpty()) return pw + " may sue only after " + other + " has captured one of its army leaders or home spaces (9.3).";
    return "";
  }

  /** What the other power holds of pw's: home spaces it controls and army leaders it holds captive. */
  static List<String> lost(String pw, String other) {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if (pw.equals(s.home) && other.equals(Engine.control(s))) out.add(s.name);
    for (GamePiece g : Segments.ransomable(pw)) if (other.equals(Segments.captor(g))) out.add(Engine.name(g));
    return out;
  }

  /** act("sue", other) to start; then act("sue", "lose", space, kind), act("sue", "key"|"spaces"|"leader", what..., "vp"|"card"), act("sue", "done"). */
  static Command act(String[] a) {
    if (!Segments.on() || !"Peace".equals(Segments.seg())) return Engine.refuse("Powers sue for peace in the Peace Segment (9.3).");
    final String pw = Segments.turnOf();
    if (!Engine.mayAct(pw)) return Engine.refuse("It is " + Data.the(pw) + "'s turn in the Peace Segment (9.3).");
    final String[] p = pending();
    final String what = a.length > 0 ? a[0] : "";
    if (p == null) {
      final String why = block(pw, what);
      if (!why.isEmpty()) return Engine.refuse(why);
      return start(pw, what);
    }
    final String winner = p[2];
    switch (what) {
      case "lose": {
        if (!"lose".equals(p[0])) return Engine.refuse("The 2 units have been removed (9.3 step 4).");
        final Data.Space s = a.length > 1 ? Data.SPACES.get(a[1]) : null;
        final String kind = a.length > 2 ? a[2] : "";
        if (s == null || !units(pw).contains(s.name + "|" + kind)) return Engine.refuse("There is no " + pw + " " + kind + " in " + (s == null ? "that space" : s.name) + " (9.3 step 4).");
        final int left = Integer.parseInt(p[3]) - 1;
        Command c = removeOne(pw, s, kind).append(Setup.say(pw + " removes 1 " + kind + " from " + s.name + " (9.3 step 4)."));
        if (left > 0 && !units(pw).isEmpty()) return c.append(Engine.set("Sue", "lose|" + pw + "|" + winner + "|" + left));
        return c.append(toRegain(pw, winner));
      }
      case "key": case "spaces": case "leader": {
        if (!"regain".equals(p[0])) return Engine.refuse("Remove the 2 units first (9.3 step 4).");
        final String pay = a.length > 1 ? a[a.length - 1] : "";
        if (!List.of("vp", "card").contains(pay)) return Engine.refuse("Pay with a War Winner VP (vp) or a card draw (card) (9.3).");
        final List<String> items = a.length > 2 ? List.of(a).subList(1, a.length - 1) : List.of();
        Command c;
        if ("key".equals(what)) {
          if (items.size() != 1 || !keys(pw, winner).contains(items.get(0))) return Engine.refuse("Name a home key of " + Data.the(pw) + " held by " + Data.the(winner) + " (9.3 step 5).");
          c = regain(pw, winner, Data.SPACES.get(items.get(0)), "9.3 step 5");
        }
        else if ("spaces".equals(what)) {
          final List<String> ok = others(pw, winner);
          if (items.isEmpty() || items.size() > 2 || !ok.containsAll(items) || (items.size() == 1 && ok.size() > 1) || (items.size() == 2 && items.get(0).equals(items.get(1))))
            return Engine.refuse("Name two non-key home spaces held by " + Data.the(winner) + " (one only if it is the last) (9.3 step 7).");
          c = new NullCommand();
          for (String n : items) c = c.append(regain(pw, winner, Data.SPACES.get(n), "9.3 step 7"));
        }
        else {
          GamePiece g = null;
          for (GamePiece x : Segments.ransomable(pw)) if (items.size() == 1 && items.get(0).equals(Engine.name(x)) && winner.equals(Segments.captor(x))) g = x;
          if (g == null) return Engine.refuse("Name an army leader of " + Data.the(pw) + " held by " + Data.the(winner) + " (9.3 step 6).");
          final List<Data.Space> to = Segments.homes(pw);
          if (to.isEmpty()) return Engine.refuse(Data.The(pw) + " has no capital or friendly home key for him (9.3 step 6).");
          c = Land.place(g, to.get(0)).append(Setup.say(Engine.name(g) + " returns to " + to.get(0).name + " (9.3 step 6)."));
        }
        c = c.append("vp".equals(pay) ? warWinner(winner, 1).append(Setup.say(Data.The(winner) + " gains 1 more War Winner VP for it (9.3)."))
                                      : Segments.draw(pw, winner, "the peace terms (9.3)"));
        return regainable(pw, winner) ? c : c.append(finish(pw, winner));
      }
      case "marriage": {
        if (!"regain".equals(p[0])) return Engine.refuse("Remove the 2 units first (9.3 step 4).");
        final GamePiece card = marriage(pw);
        if (card == null) return Engine.refuse(Data.The(pw) + " holds no Diplomatic Marriage it may play (card 73: not the Ottoman or the Protestant).");
        Command c = Cards.discard(card).append(Events.record(pw, 73))
                         .append(Setup.say(Data.The(pw) + " plays Diplomatic Marriage: it regains every home space and captured leader " + Data.the(winner) + " took, paying nothing (card 73)."));
        for (String k : keys(pw, winner)) c = c.append(regain(pw, winner, Data.SPACES.get(k), "card 73"));
        for (String k : others(pw, winner)) c = c.append(regain(pw, winner, Data.SPACES.get(k), "card 73"));
        final List<Data.Space> to = Segments.homes(pw);
        for (GamePiece g : Segments.ransomable(pw)) {
          if (winner.equals(Segments.captor(g)) && !to.isEmpty()) c = c.append(Land.place(g, to.get(0))).append(Setup.say(Engine.name(g) + " returns to " + to.get(0).name + " (card 73)."));
        }
        return c.append(finish(pw, winner));
      }
      case "done":
        if (!"regain".equals(p[0])) return Engine.refuse("Remove the 2 units first (9.3 step 4).");
        return Setup.say(Data.The(pw) + " regains nothing more (9.3).").append(finish(pw, winner));
      default: return Engine.refuse("Finish the peace with " + Data.the(winner) + " first (9.3).");
    }
  }

  static Command start(String pw, String winner) {
    final boolean ottoman = "Ottoman".equals(pw) || "Ottoman".equals(winner);
    Command c = Setup.say(pw + " sues for peace with " + winner + ": " + winner + " is the war winner, " + (ottoman ? 2 : 1)
                          + " War Winner VP (9.3 step 2).").append(warWinner(winner, ottoman ? 2 : 1));
    // step 3: the winner's home spaces held by the loser go back; the loser's units there are displaced
    for (Data.Space s : Data.SPACES.values()) {
      if (!winner.equals(s.home) || !pw.equals(Engine.control(s))) continue;
      c = c.append(Land.control(winner, s, true)).append(displaceAll(s, pw)).append(Land.setBesieged(s.name, winner, false)).append(Land.clearSiege(s.name));
    }
    if (units(pw).isEmpty()) return c.append(toRegain(pw, winner));
    return c.append(Engine.set("Sue", "lose|" + pw + "|" + winner + "|2")).append(Setup.say(pw + " now removes 2 of its units from the map (9.3 step 4)."));
  }

  static Command toRegain(String pw, String winner) {
    if (!regainable(pw, winner)) return finish(pw, winner);
    return Engine.set("Sue", "regain|" + pw + "|" + winner + "|0")
                 .append(Setup.say(pw + " may regain home keys, captured leaders and non-key home spaces held by the " + winner
                                   + ", each for 1 War Winner VP or 1 card drawn (9.3 steps 5 to 7)."));
  }

  static boolean regainable(String pw, String winner) {
    if (!keys(pw, winner).isEmpty() || !others(pw, winner).isEmpty()) return true;
    for (GamePiece g : Segments.ransomable(pw)) if (winner.equals(Segments.captor(g))) return true;
    return false;
  }

  /** Step 8: the war ends; peace between the Papacy and an excommunicated ruler's power lifts it. */
  static Command finish(String pw, String winner) {
    Command c = Engine.set("Sue", "").append(Segments.endWar(pw, winner)).append(Segments.add("PeaceMade", Segments.pair(pw, winner)))
                      .append(Setup.say("The war between " + pw + " and " + winner + " ends (9.3 step 8)."));
    final String other = "Papacy".equals(pw) ? winner : "Papacy".equals(winner) ? pw : "";
    if (!other.isEmpty() && Segments.excommunicated(other)) {
      final List<String> ex = new ArrayList<>(Peace.excommunicated());
      ex.remove(Engine.ruler(other).name);
      c = c.append(Engine.set("Excommunicated", String.join(",", ex))).append(Segments.removeExcommunication(other))
           .append(Setup.say(Engine.ruler(other).name + "'s excommunication is lifted (9.3 step 8)."));
    }
    return c;
  }

  /** Diplomatic Marriage's second half (card 73): the suing power's card, not the Ottoman's or the Protestant's. */
  static GamePiece marriage(String pw) {
    if ("Ottoman".equals(pw) || "Protestant".equals(pw)) return null;
    for (GamePiece g : Engine.hand(pw)) if (Engine.cardNumber(g) == 73) return g;
    return null;
  }

  static List<String> keys(String pw, String winner) {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if (pw.equals(s.home) && s.key() && winner.equals(Engine.control(s))) out.add(s.name);
    return out;
  }

  static List<String> others(String pw, String winner) {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if (pw.equals(s.home) && !s.key() && winner.equals(Engine.control(s))) out.add(s.name);
    return out;
  }

  /** The space back to the loser; the winner's units and leaders there are displaced (9.3 step 5). */
  static Command regain(String pw, String winner, Data.Space s, String rule) {
    return Land.control(pw, s, true).append(displaceAll(s, winner)).append(Land.setBesieged(s.name, pw, false)).append(Land.clearSiege(s.name))
               .append(Setup.say(pw + " regains " + s.name + " (" + rule + ")."));
  }

  static Command displaceAll(Data.Space s, String pw) {
    Command c = new NullCommand();
    for (GamePiece g : Land.army(s, null, null)) {
      final boolean mine = Land.isUnit(g) ? pw.equals(Land.owner(g)) : Land.isLeader(g) && Data.LEADERS.get(Engine.name(g)) != null && pw.equals(Data.LEADERS.get(Engine.name(g)).power);
      if (mine) c = c.append(Minor.displace(g, s, pw));
    }
    return c;
  }

  /** The power's units on the map, as "space|kind" (land kinds, squadron). */
  static List<String> units(String pw) {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      for (GamePiece g : Land.army(s, pw, null)) {
        if (!Land.isUnit(g) || !pw.equals(Land.owner(g))) continue;
        final String k = s.name + "|" + Land.kind(g);
        if (!out.contains(k)) out.add(k);
      }
      if (Land.squadrons(pw, s, true) > 0 && !out.contains(s.name + "|squadron")) out.add(s.name + "|squadron");
    }
    return out;
  }

  /** One unit of this kind: a land counter loses 1 strength (5.2), a squadron goes. */
  static Command removeOne(String pw, Data.Space s, String kind) {
    if ("squadron".equals(kind)) {
      for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
        final Point pt = g.getPosition();
        if ((pw + " squadron").equals(Engine.name(g)) && Math.abs(pt.x - s.x) <= 45 && Math.abs(pt.y - s.y) <= 45) {
          final Command r = new RemovePiece(g);
          r.execute();
          return r;
        }
      }
      return new NullCommand();
    }
    final List<GamePiece> of = new ArrayList<>();
    for (GamePiece g : Land.army(s, pw, null)) if (Land.isUnit(g) && pw.equals(Land.owner(g)) && kind.equals(Land.kind(g))) of.add(g);
    return Land.rebuild(of, pw + " " + kind, Land.units(of) - 1);
  }

  /** War Winner VP markers to the power's bonus VP box (9.3; from the counter mix). */
  static Command warWinner(String pw, int n) {
    Command c = new NullCommand();
    final int[] at = Setup.region("Power Cards", (pw.equals("England") ? "English" : pw.equals("France") ? "French" : pw) + " Bonus VP: " + pw);
    for (int i = 0; i < n; i++) {
      final GamePiece m = Religion.clone("War Winner 1 VP");
      if (m != null && at != null) c = c.append(Engine.map("Power Cards").placeOrMerge(m, new Point(at[0], at[1])));
    }
    return c;
  }

  /** The Guide's choices while a peace is under way. */
  static List<String[]> choices(String pw) {
    final List<String[]> out = new ArrayList<>();
    final String[] p = pending();
    if (p == null) {
      for (String o : Segments.wars(pw)) if (block(pw, o).isEmpty()) out.add(new String[] {"Sue for peace with " + o, "sue", o});
      return out;
    }
    final String winner = p[2];
    if ("lose".equals(p[0])) {
      for (String u : units(pw)) out.add(new String[] {"Remove 1 " + u.split("\\|")[1] + " in " + u.split("\\|")[0], "sue", "lose", u.split("\\|")[0], u.split("\\|")[1]});
      return out;
    }
    for (String pay : new String[] {"vp", "card"}) {
      final String how = "vp".equals(pay) ? " (1 War Winner VP to " + Data.the(winner) + ")" : " (1 card drawn by " + Data.the(winner) + ")";
      for (String k : keys(pw, winner)) out.add(new String[] {"Regain " + k + how, "sue", "key", k, pay});
      final List<String> o = others(pw, winner);
      for (int i = 0; i + 1 < o.size(); i += 2) out.add(new String[] {"Regain " + o.get(i) + " and " + o.get(i + 1) + how, "sue", "spaces", o.get(i), o.get(i + 1), pay});
      if (o.size() == 1) out.add(new String[] {"Regain " + o.get(0) + how, "sue", "spaces", o.get(0), pay});
      for (GamePiece g : Segments.ransomable(pw)) if (winner.equals(Segments.captor(g))) out.add(new String[] {"Regain " + Engine.name(g) + how, "sue", "leader", Engine.name(g), pay});
    }
    if (marriage(pw) != null) out.add(new String[] {"Play Diplomatic Marriage: regain everything from " + Data.the(winner) + ", paying nothing (card 73)", "sue", "marriage"});
    out.add(new String[] {"Regain nothing more", "sue", "done"});
    return out;
  }
}
