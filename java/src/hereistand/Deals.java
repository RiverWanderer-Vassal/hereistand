// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Deals in the Negotiation Segment (9.1): only the agreements that change the game state. In Impulse Order each power
 * announces its deals with powers later in the order; the later power confirms the whole deal on its own turn, or
 * none of it takes effect. Turn 1: England's deals with France and the Hapsburgs, confirmed at once (8.1).
 * <p>Items: peace (white peace), ally (one turn, 9.2), leader:NAME (a captured army leader returned), yield:SPACE:GIVER,
 * cards:N:GIVER (1 or 2 random draws), mercs:N:SPACE:GIVER (up to 4 mercenaries), rescind (the Papacy lifts an
 * excommunication). Global properties: DealDraft "partner~item,item" (the deal being put together), Deals the deals
 * announced "proposer~partner~items" separated by ";", Gifts the one-way exchanges made this turn ("cards:a>b").
 * divorce (the Papacy grants Henry VIII's divorce: the marker advances and the Pregnancy Chart is rolled, 21.3).
 * loan:N:PORT:GIVER (squadrons loaned with an alliance in the same deal, 9.2; Loans.java).
 */
final class Deals {
  private Deals() { }

  /** The partner of the last deal announced on this computer (for the bots). */
  static String lastPartner = "";

  static List<String> draft() {
    final String d = Engine.prop("DealDraft");
    return d.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(d.split("~", -1)[1].split(",")));
  }

  static String draftPartner() {
    final String d = Engine.prop("DealDraft");
    return d.isEmpty() ? "" : d.split("~", -1)[0];
  }

  static List<String[]> announced() {
    final List<String[]> out = new ArrayList<>();
    for (String e : Engine.prop("Deals").split(";")) if (!e.isEmpty()) out.add(e.split("~", -1));
    return out;
  }

  /** The partners the power may make deals with now (9.1; Turn 1, 8.1). */
  static List<String> partners(String pw) {
    final List<String> out = new ArrayList<>();
    if (Engine.turn() == 1) { if ("England".equals(pw)) { out.add("Hapsburg"); out.add("France"); } return out; }
    for (String o : Land.ORDER) if (Land.ORDER.indexOf(o) > Land.ORDER.indexOf(pw)) out.add(o);
    return out;
  }

  /** Who announces (proposes) and who confirms: the earlier power in Impulse Order proposes, except on Turn 1. */
  static boolean mayPropose(String pw, String partner) { return partners(pw).contains(partner); }

  // ------------------------------------------------------------------ checks

  /** Why the whole deal can't be made, or "". */
  static String check(String a, String b, List<String> items) {
    if (items.isEmpty()) return "The deal is empty.";
    final String twoWay = Loans.bothWays(items);
    if (!twoWay.isEmpty()) return twoWay;
    final boolean peace = items.contains("peace");
    for (String it : items) {
      final String why = check(a, b, it, peace, items.contains("ally"));
      if (!why.isEmpty()) return why;
    }
    return "";
  }

  static String check(String a, String b, String it, boolean peaceToo, boolean allyToo) {
    final String[] f = it.split(":");
    switch (f[0]) {
      case "peace":
        if (!Land.atWar(a, b)) return a + " and " + b + " are not at war (9.1).";
        if ("true".equals(Engine.prop("Schmalkaldic")) && List.of(a, b).contains("Protestant") && (List.of(a, b).contains("Hapsburg") || List.of(a, b).contains("Papacy")))
          return "The Protestant may never end the wars made by the Schmalkaldic League (9.1).";
        return "";
      case "ally":
        if (Land.allied(a, b)) return a + " and " + b + " are already allies (9.2).";
        if (Land.atWar(a, b) && !peaceToo) return a + " and " + b + " are at war: end the war in the same deal to ally (9.1).";
        if (List.of(a, b).containsAll(List.of("Papacy", "Ottoman"))) return "The Papacy and the Ottomans may never ally (9.2).";
        if (List.of(a, b).containsAll(List.of("Papacy", "Hapsburg")) && "true".equals(Engine.prop("DivorceGranted"))) return "The Papacy granted Henry VIII a divorce this turn and may not ally with the Hapsburgs (9.2).";
        return "";
      case "leader": {
        final String n = f.length > 1 ? f[1] : "";
        for (GamePiece g : Military.captured()) {
          if (!n.equals(Engine.name(g))) continue;
          final Data.Leader l = Data.LEADERS.get(n);
          final String by = Segments.captor(g);
          if (l != null && ((a.equals(l.power) && b.equals(by)) || (b.equals(l.power) && a.equals(by)))) {
            return Segments.homes(l.power).isEmpty() ? l.power + " has no capital or friendly home key for " + n + " (9.1)." : "";
          }
        }
        return n + " is not a captive of one of the two powers (9.1).";
      }
      case "yield": {
        final Data.Space s = f.length > 2 ? Data.SPACES.get(f[1]) : null;
        if (s == null) return "Name the space to yield.";
        final String giver = f[2], taker = giver.equals(a) ? b : a;
        if (!giver.equals(Engine.control(s))) return giver + " does not control " + s.name + " (9.1).";
        if (Engine.samePlayer(giver, taker) && !taker.equals(s.home))
          return "One player holds both powers: only a home space may be returned between them (Scenario Book, Controlling 2 Powers).";
        if ("capital".equals(s.type) && giver.equals(s.home)) return "A power may never yield its own capital (9.1).";
        if (Cards.originalEdition()) {   // 2010 9.1: any space but the giver's capital and an allied minor's home key
          final boolean minorKey = s.key() && Minor.MINORS.contains(s.home) && !Minor.ally(s.home).isEmpty();
          return minorKey ? s.name + " is the home key of an allied minor power and may not be granted (original 9.1)." : "";
        }
        final boolean ok = giver.equals(s.home) || taker.equals(s.home) || "Independent".equals(s.home)
                           || (Minor.MINORS.contains(s.home) && taker.equals(Minor.ally(s.home)));
        return ok ? "" : s.name + " is neither a home space of either power, an independent space, nor a minor power's space allied to " + Data.the(taker) + " (9.1).";
      }
      case "cards": {
        final String giver = f.length > 2 ? f[2] : "", taker = giver.equals(a) ? b : a;
        final int n = f.length > 1 ? Integer.parseInt(f[1]) : 0;
        if (n < 1 || n > 2) return "One or two random card draws (9.1).";
        if (Engine.samePlayer(giver, taker)) return "One player holds both powers: no card draws between them (Scenario Book, Controlling 2 Powers).";
        if (Segments.list("Gifts").contains("cards:" + taker + ">" + giver)) return taker + " already gave " + giver + " cards this turn: one direction only (9.1).";
        return "";
      }
      case "mercs": {
        final int n = Integer.parseInt(f[1]);
        final Data.Space s = Data.SPACES.get(f[2]);
        final String giver = f[3], taker = giver.equals(a) ? b : a;
        if ("Ottoman".equals(taker)) return "No mercenaries are given to the Ottoman (9.1).";
        if (Engine.samePlayer(giver, taker)) return "One player holds both powers: no mercenaries between them (Scenario Book, Controlling 2 Powers).";
        if (n < 1 || n > 4) return "Up to four mercenaries (9.1).";
        if (s == null || mercsIn(giver, s) < n) return giver + " has not " + n + " mercenaries in " + (s == null ? "that space" : s.name) + " (9.1).";
        if (Segments.list("Gifts").contains("mercs:" + taker + ">" + giver)) return taker + " already gave " + giver + " mercenaries this turn: one direction only (9.1).";
        if (mercsTo(taker) == null) return taker + (("Protestant".equals(taker)) ? " controls no electorate" : " does not control its capital") + " to receive them (9.1).";
        return "";
      }
      case "divorce":
        if (!List.of(a, b).containsAll(List.of("Papacy", "England"))) return "Only the Papacy grants Henry VIII a divorce (9.1).";
        if (Henry.status() != 1) return "Henry's Marital Status marker is not on Ask for Divorce (9.1).";
        if (Land.allied("Papacy", "Hapsburg") || Segments.list("AlliedNow").contains(Segments.pair("Hapsburg", "Papacy")))
          return "The Papacy is allied with the Hapsburgs this turn and may not grant the divorce (9.1).";
        return Henry.block();
      case "loan": return Loans.check(a, b, f, allyToo);
      case "rescind": {
        final String other = "Papacy".equals(a) ? b : "Papacy".equals(b) ? a : "";
        if (other.isEmpty()) return "Only the Papacy rescinds an excommunication (9.1).";
        return Segments.excommunicated(other) ? "" : Data.The(other) + "'s ruler is not excommunicated (9.1).";
      }
      default: return "Unknown deal item " + it + ".";
    }
  }

  static int mercsIn(String pw, Data.Space s) {
    int n = 0;
    for (GamePiece g : Land.army(s, pw, null)) if (Land.isUnit(g) && pw.equals(Land.owner(g)) && "mercenary".equals(Land.kind(g))) n += Land.strength(g);
    return n;
  }

  /** Where given mercenaries go: the capital (the Hapsburgs: the first one they control), the Protestant a controlled electorate (9.1). */
  static Data.Space mercsTo(String pw) {
    for (Data.Space s : Data.SPACES.values()) {
      if ("Protestant".equals(pw) ? Data.ELECTORATES.contains(s.name) && "Protestant".equals(Engine.control(s))
                                  : "capital".equals(s.type) && pw.equals(s.home) && pw.equals(Engine.control(s))) return s;
    }
    return null;
  }

  // ------------------------------------------------------------------ the deal's effects

  static Command apply(String a, String b, List<String> items) {
    Command c = Setup.say("Deal between " + a + " and " + b + " confirmed: " + describe(a, b, items) + " (9.1).");
    for (String it : items) {
      final String[] f = it.split(":");
      switch (f[0]) {
        case "peace":
          c = c.append(Segments.endWar(a, b)).append(Segments.add("PeaceMade", Segments.pair(a, b)))
               .append(Setup.say(a + " and " + b + " make a white peace: no War Winner VP (9.1)."));
          final String pope = "Papacy".equals(a) ? b : "Papacy".equals(b) ? a : "";
          if (!pope.isEmpty() && Segments.excommunicated(pope)) c = c.append(lift(pope, "9.3 step 8"));
          break;
        case "ally":
          c = c.append(Diplo.ally(a, b)).append(Segments.add("AlliedNow", Segments.pair(a, b)))
               .append(Setup.say(a + " and " + b + " are allies for this turn (9.2)."));
          break;
        case "leader": {
          for (GamePiece g : Military.captured()) {
            if (!f[1].equals(Engine.name(g))) continue;
            final Data.Space to = Segments.homes(Data.LEADERS.get(f[1]).power).get(0);
            c = c.append(Land.place(g, to)).append(Setup.say(f[1] + " is returned to " + to.name + " (9.1)."));
            break;
          }
          break;
        }
        case "yield": {
          final Data.Space s = Data.SPACES.get(f[1]);
          final String giver = f[2], taker = giver.equals(a) ? b : a;
          c = c.append(Land.control(taker, s, true)).append(Sue.displaceAll(s, giver));
          if (giver.equals(s.home)) c = c.append(Segments.add("Ceded", giver + ">" + taker));
          break;
        }
        case "cards": {
          final String giver = f[2], taker = giver.equals(a) ? b : a;
          c = c.append(Segments.add("Gifts", "cards:" + giver + ">" + taker));
          for (int i = 0; i < Integer.parseInt(f[1]); i++) c = c.append(Segments.draw(giver, taker, "a deal (9.1)"));
          break;
        }
        case "mercs": {
          final int n = Integer.parseInt(f[1]);
          final Data.Space s = Data.SPACES.get(f[2]);
          final String giver = f[3], taker = giver.equals(a) ? b : a;
          final List<GamePiece> m = new ArrayList<>();
          for (GamePiece g : Land.army(s, giver, null)) if (Land.isUnit(g) && giver.equals(Land.owner(g)) && "mercenary".equals(Land.kind(g))) m.add(g);
          final Data.Space to = mercsTo(taker);
          c = c.append(Segments.add("Gifts", "mercs:" + giver + ">" + taker)).append(Land.rebuild(m, giver + " mercenary", Land.units(m) - n))
               .append(Diplo.units(taker + " mercenary", n, to))
               .append(Setup.say(giver + " gives " + n + " mercenar" + (n > 1 ? "ies" : "y") + " from " + s.name + "; " + taker + " places them in " + to.name + " (9.1)."));
          break;
        }
        case "rescind": {
          final String other = "Papacy".equals(a) ? b : a;
          c = c.append(lift(other, "9.1"));
          break;
        }
        case "loan": c = c.append(Loans.apply(a, b, f)); break;
        case "divorce":
          c = c.append(Engine.set("DivorceGranted", "true")).append(Henry.advance("the Papacy grants the divorce, 9.1", Engine.rng()))
               .append(Setup.say("The Papacy may not ally with the Hapsburgs this turn (9.1)."));
          break;
        default: break;
      }
    }
    return c;
  }

  static Command lift(String pw, String rule) {
    final List<String> ex = new ArrayList<>(Peace.excommunicated());
    ex.remove(Engine.ruler(pw).name);
    return Engine.set("Excommunicated", String.join(",", ex)).append(Segments.removeExcommunication(pw))
                 .append(Setup.say(Engine.ruler(pw).name + "'s excommunication is lifted (" + rule + ")."));
  }

  static String describe(String a, String b, List<String> items) {
    final List<String> out = new ArrayList<>();
    for (String it : items) out.add(label(a, b, it));
    return String.join("; ", out);
  }

  static String label(String a, String b, String it) {
    final String[] f = it.split(":");
    switch (f[0]) {
      case "peace": return "white peace";
      case "ally": return "alliance for this turn";
      case "leader": return f[1] + " returned";
      case "yield": return f[2] + " yields " + f[1] + " to " + (f[2].equals(a) ? b : a);
      case "cards": return (f[2].equals(a) ? b : a) + " draws " + f[1] + " card" + ("1".equals(f[1]) ? "" : "s") + " at random from " + f[2];
      case "mercs": return f[3] + " gives " + f[1] + " mercenar" + ("1".equals(f[1]) ? "y" : "ies") + " from " + f[2];
      case "rescind": return "the Papacy rescinds the excommunication";
      case "divorce": return "the Papacy grants Henry VIII a divorce";
      case "loan": return f[3] + " loans " + f[1] + " squadron" + ("1".equals(f[1]) ? "" : "s") + (f.length > 4 && "leader".equals(f[4]) && Loans.leader(f[3], f[2]) != null ? " and " + Engine.name(Loans.leader(f[3], f[2])) : "") + " from " + f[2] + " to " + (f[3].equals(a) ? b : a);
      default: return it;
    }
  }

  // ------------------------------------------------------------------ actions

  /** act("draft", partner, item) adds an item; act("draft", "clear"). */
  static Command draftAct(String[] a) {
    final String pw = Segments.turnOf();
    if (!negotiating(pw)) return Engine.refuse("Deals are made in the Negotiation Segment, on the power's turn (9.1).");
    if (a.length == 1 && "clear".equals(a[0])) {
      if (!draftPartner().isEmpty()) Policy.offeredTo(pw, draftPartner());   // not drafted again this turn by the bots' scoring
      return Engine.set("DealDraft", "").append(Setup.say(pw + " sets the deal aside."));
    }
    if (a.length < 2) return Engine.refuse("Name the partner and the item.");
    final String partner = a[0], it = a[1];
    if ("ownpowers".equals(it)) return Engine.refuse("One player's two powers can't give each other card draws, mercenaries or spaces"
        + " (Scenario Book, Controlling 2 Powers); a card given by Diplomatic Overture is the exception.");
    if (!mayPropose(pw, partner)) return Engine.refuse(pw + " announces deals only with " + String.join(", ", partners(pw)) + " (9.1).");
    final List<String> d = partner.equals(draftPartner()) ? draft() : new ArrayList<>();
    if (d.contains(it)) return Engine.refuse("That is already in the deal.");
    final String why = check(pw, partner, it, d.contains("peace") || "peace".equals(it), d.contains("ally"));
    if (!why.isEmpty() && !it.startsWith("ally") && !(it.startsWith("loan:") && why.contains("alliance announced at the same time"))) return Engine.refuse(why);
    d.add(it);
    return Engine.set("DealDraft", partner + "~" + String.join(",", d));
  }

  /** act("propose"): the draft is announced to its partner. */
  static Command propose() {
    final String pw = Segments.turnOf();
    if (!negotiating(pw)) return Engine.refuse("Deals are made in the Negotiation Segment, on the power's turn (9.1).");
    final String partner = draftPartner();
    lastPartner = partner;
    final List<String> d = draft();
    String why = check(pw, partner, d);
    // a loan drafted after the alliance was already announced in another deal (Fable review U8, Mark's Turn 2: the
    // Ottoman announced "alliance + loan" to France, then drafted the loan again): say why plainly
    if (why.contains("alliance announced at the same time")) {
      why = "This deal loans squadrons but holds no alliance: add the alliance to it (9.2: a loan comes with an alliance in the same deal).";
      for (String[] e : announced()) if (e.length > 2 && pw.equals(e[0]) && partner.equals(e[1])) why += " The deal already announced with " + partner + " stands as it is.";
    }
    if (!why.isEmpty()) return Engine.refuse(why);
    final List<String> all = new ArrayList<>();
    for (String[] e : announced()) all.add(String.join("~", e));
    all.add(pw + "~" + partner + "~" + String.join(",", d));
    return kept(pw, partner, "offer", d).append(Engine.set("Deals", String.join(";", all))).append(Engine.set("DealDraft", ""))
                 .append(Setup.say(pw + " announces a deal with " + partner + ": " + describe(pw, partner, d) + ". " + partner + " confirms it "
                                   + (Engine.turn() == 1 ? "now" : "on its turn") + ", or none of it takes effect (9.1)."));
  }

  /** act("confirm"|"decline", proposer): the partner answers a deal announced to it, on its own turn (Turn 1: at once). */
  static Command answer(boolean yes, String[] a) {
    if (!Segments.on() || !"Negotiation".equals(Segments.seg())) return Engine.refuse("Deals are confirmed in the Negotiation Segment (9.1).");
    final String from = a.length > 0 ? a[0] : "";
    String[] deal = null;
    final List<String[]> all = announced();
    for (String[] e : all) if (e[0].equals(from)) {
      if (Engine.turn() == 1 || e[1].equals(Segments.turnOf())) { deal = e; break; }
    }
    if (deal == null) return Engine.refuse("No deal from " + from + " waits for an answer now (9.1).");
    if (!Engine.mayAct(deal[1])) return Engine.refuse(Data.The(deal[1]) + " answers this deal (9.1).");
    final List<String> rest = new ArrayList<>();
    for (String[] e : all) if (e != deal) rest.add(String.join("~", e));   // the same arrays: the answered deal leaves
    final Command c = Engine.set("Deals", String.join(";", rest));
    final List<String> items = Arrays.asList(deal[2].split(","));
    c.append(Talks.answered(deal[0], deal[1], items, yes));
    if (!yes) return c.append(broken(deal[1], deal[0], items))
                      .append(Setup.say(deal[1] + " does not confirm the deal with " + deal[0] + ": none of it takes effect (9.1)."));
    c.append(kept(deal[1], deal[0], "accept", items));
    final String why = check(deal[0], deal[1], items);
    if (!why.isEmpty()) return c.append(Setup.say("The deal between " + deal[0] + " and " + deal[1] + " can no longer be made: " + why));
    return c.append(apply(deal[0], deal[1], items));
  }

  /** Offers floated before the round (Bot.floatOffers) that this deal keeps: struck off Floated. */
  static Command kept(String speaker, String listener, String how, List<String> items) {
    final List<String> left = new ArrayList<>();
    for (String f : Segments.list("Floated")) {
      final String[] p = f.split(">");
      if (p.length == 3 && p[0].equals(speaker) && p[1].equals(listener) && p[2].startsWith(how + ":") && items.contains(p[2].substring(how.length() + 1))) continue;
      left.add(f);
    }
    return Engine.set("Floated", String.join(",", left));
  }

  /** A deal declined that the decliner had said it would accept: a broken word (a grudge for the proposer, Policy). */
  static Command broken(String speaker, String listener, List<String> items) {
    Command c = new NullCommand();
    for (String f : Segments.list("Floated")) {
      final String[] p = f.split(">");
      if (p.length == 3 && p[0].equals(speaker) && p[1].equals(listener) && p[2].startsWith("accept:") && items.contains(p[2].substring(7))) {
        c = c.append(Segments.add("Grudges", listener + ">" + speaker));
      }
    }
    return c.append(kept(speaker, listener, "accept", items));
  }

  static boolean negotiating(String pw) {
    return Segments.on() && "Negotiation".equals(Segments.seg()) && Engine.mayAct(pw);
  }

  /** Deals still unanswered when the segment ends lapse. */
  static Command lapse() {
    final Command t = Talks.close();   // agreements made in talks and not carried out (Talks)
    if (announced().isEmpty() && Engine.prop("DealDraft").isEmpty()) return t;
    Command c = t.append(Engine.set("DealDraft", ""));
    for (String[] e : announced()) c = c.append(Setup.say("The deal between " + e[0] + " and " + e[1] + " was not confirmed and lapses (9.1)."));
    return c.append(Engine.set("Deals", ""));
  }

  // ------------------------------------------------------------------ the Guide

  static List<String[]> choices(String pw) {
    final List<String[]> out = new ArrayList<>();
    // deals waiting for an answer from a power this player plays
    for (String[] e : announced()) {
      if (!Engine.mayAct(e[1]) || !(Engine.turn() == 1 || e[1].equals(Segments.turnOf()))) continue;
      final List<String> items = Arrays.asList(e[2].split(","));
      out.add(new String[] {"Confirm the deal with " + e[0] + ": " + describe(e[0], e[1], items), "confirm", e[0]});
      out.add(new String[] {"Don't confirm the deal with " + e[0], "decline", e[0]});
    }
    if (!Engine.mayAct(pw)) return out;
    final String dp = draftPartner();
    if (!dp.isEmpty()) {
      out.add(new String[] {"Announce the deal with " + dp + ": " + describe(pw, dp, draft()), "propose"});
      out.add(new String[] {"Set the deal aside", "draft", "clear"});
    }
    for (String b : partners(pw)) {
      if (!dp.isEmpty() && !dp.equals(b)) continue;
      if (announced().stream().anyMatch(e -> e[0].equals(pw) && e[1].equals(b))) continue;   // one deal at a time with each partner
      for (String it : items(pw, b)) {
        if (b.equals(dp) && draft().contains(it)) continue;
        out.add(new String[] {"Deal with " + b + ": " + label(pw, b, it), "draft", b, it});
      }
      // say why card draws and mercenaries are missing between one player's own powers (Mark, 2026-12-13: "what happened to
      // the cards the ottomans were supposed to give france?"): clicking it repeats the reason
      if (Engine.samePlayer(pw, b)) out.add(new String[] {"Deal with " + b + ": no card draws, mercenaries or spaces between your own two powers"
          + " (Scenario Book, Controlling 2 Powers; Diplomatic Overture's card is the exception)", "draft", b, "ownpowers"});
    }
    return out;
  }

  /** The items possible between the two now. */
  static List<String> items(String a, String b) {
    final List<String> out = new ArrayList<>();
    final List<String> cand = new ArrayList<>(List.of("peace", "ally", "rescind", "divorce", "cards:1:" + a, "cards:2:" + a, "cards:1:" + b, "cards:2:" + b));
    for (GamePiece g : Military.captured()) cand.add("leader:" + Engine.name(g));
    for (Data.Space s : Data.SPACES.values()) {
      for (String giver : new String[] {a, b}) {
        if (giver.equals(Engine.control(s))) cand.add("yield:" + s.name + ":" + giver);
        final int m = Math.min(4, mercsIn(giver, s));
        for (int n = 1; n <= m; n++) cand.add("mercs:" + n + ":" + s.name + ":" + giver);
        if (!s.seas.isEmpty()) for (int n = 1; n <= Loans.squadrons(giver, s.name).size(); n++) {
          cand.add("loan:" + n + ":" + s.name + ":" + giver);
          if (Loans.leader(giver, s.name) != null) cand.add("loan:" + n + ":" + s.name + ":" + giver + ":leader");   // 9.2
        }
      }
    }
    for (String it : cand) {
      final String why = check(a, b, it, Land.atWar(a, b), it.startsWith("loan:"));
      if (why.isEmpty() || (it.equals("ally") && Land.atWar(a, b) && check(a, b, it, true, false).isEmpty())) out.add(it);
    }
    return out;
  }
}
