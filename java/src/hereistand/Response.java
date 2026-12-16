// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Response cards (6.1 "Response Cards") that interrupt another power: Foul Weather (31) and Gout (32) just after a move,
 * assault, naval move or naval transport is announced; The Wartburg (37) when an event is declared; Siege Artillery
 * (35) after the dice of an assault; Halley's Comet (38) at any time in the Action Phase.
 * The window is held in the global property Respond: kind|active|args joined by "~"|players who have answered.
 * A window opens only when another player holds a card that could answer.
 * Effects for the rest of the impulse: FoulWeather (the power), Gout (the leader), MovedIds (units moved).
 */
final class Response {
  private Response() { }

  /** True while an announced action is carried out after the window closed, so it is not offered again. */
  static boolean resuming;

  static String[] window() {
    final String p = Engine.prop("Respond");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  static GamePiece held(String player, int card) {
    for (GamePiece p : Engine.hand(player)) if (Engine.cardNumber(p) == card) return p;
    return null;
  }

  static Command discard(GamePiece p) {
    final DrawPile d = DrawPile.findDrawPile("Discard Pile");
    return d == null ? new NullCommand() : Cards.toPile(p, d);
  }

  /** The cards this player could answer this window with. */
  static List<Integer> answers(String player, String[] w) {
    final List<Integer> out = new ArrayList<>();
    if (player.equals(w[1]) || !"Action".equals(Engine.phase())) return out;
    if (Rulers.maryRules() && "England".equals(player)) return out;   // under Mary I: Response cards only for CP (21.3)
    switch (w[0]) {
      case "move": case "transport": case "assault": case "naval": case "piracy":
        if (held(player, 31) != null) out.add(31);
        if (held(player, 32) != null && !leaders(w).isEmpty() && !"naval".equals(w[0]) && !"transport".equals(w[0]) && !"piracy".equals(w[0])) out.add(32);
        break;
      case "hre":   // Gout stops Charles V's Holy Roman Emperor move (card 32)
        if (held(player, 32) != null) out.add(32);
        break;
      case "event":
        if ("Protestant".equals(player) && held(player, 37) != null && lutherAlive()) out.add(37);
        break;
      case "bull":   // Thomas Cromwell cancels Papal Bull against Cranmer (card 115)
        if (held(player, 115) != null) out.add(115);
        break;
      default: break;
    }
    // Landsknechts and Swiss Mercenaries: in response to enemy movement, and before the dice of City State Rebels (FAQ;
    // card review S5); their event as in the player's own impulse
    if ("move".equals(w[0]) && Land.atWar(player, w[1]) || "rebels".equals(w[0])) {
      for (int n : new int[] {33, 36}) if (held(player, n) != null && Military.block(n, player).isEmpty()) out.add(n);
    }
    return out;
  }

  /** Army leaders in the announced formation (Gout, 32). */
  static List<String> leaders(String[] w) {
    final List<String> out = new ArrayList<>();
    if ("hre".equals(w[0])) { out.add("Charles V"); return out; }
    final String[] a = w[2].split("~", -1);
    List<GamePiece> f = List.of();
    if ("move".equals(w[0])) f = "all".equals(a[2]) ? Land.army(Data.SPACES.get(a[0]), Engine.prop("Impulse"), false) : Land.byIds(a[2]);
    if ("assault".equals(w[0]) && Data.SPACES.get(a[1]) != null) f = Land.formation(Land.army(Data.SPACES.get(a[1]), Land.besieger(w[1], Data.SPACES.get(a[1])), false));
    for (GamePiece g : f) if (Land.isLeader(g)) out.add(Engine.name(g));
    return out;
  }

  static boolean lutherAlive() {
    for (GamePiece g : Debate.inGame()) if ("Luther".equals(Debate.who(g))) return true;
    return false;
  }

  /** The next player who may answer, or "". */
  static String responder(String[] w) {
    final List<String> done = w[3].isEmpty() ? List.of() : Arrays.asList(w[3].split(","));
    for (String p : Engine.players()) if (!done.contains(p) && mayAnswer(p, w)) return p;
    return "";
  }

  /** Whether the player is asked: a card it holds answers, or (hidden hands) it holds cards nobody else can see, so it
   *  is asked whatever they are: nothing pauses or goes on because of a hidden card (core-rules, hidden hands). */
  static boolean mayAnswer(String player, String[] w) {
    if (!answers(player, w).isEmpty()) return true;
    if (!HisHands.on() || HisHands.slots(player).isEmpty() || player.equals(w[1]) || !"Action".equals(Engine.phase())) return false;
    switch (w[0]) {
      case "move": case "transport": case "assault": case "naval": case "piracy": case "hre": return true;
      case "event": return "Protestant".equals(player) && lutherAlive();
      default: return false;
    }
  }

  /** Called when an action is announced: opens the window, or returns null to go on at once. */
  static Command offer(String kind, String active, String... args) {
    if (resuming) return null;
    final String[] w = {kind, active, String.join("~", args), ""};
    final String r = responder(w);
    if (r.isEmpty()) return null;
    return Engine.set("Respond", String.join("|", w))
           .append(Setup.say(active + " announces " + describe(w) + "; " + r + " may answer with a Response card."));
  }

  static String describe(String[] w) {
    final String[] a = w[2].split("~", -1);
    switch (w[0]) {
      case "move": return "a move from " + a[0] + " to " + a[1];
      case "transport": return "a naval transport from " + a[0] + " to " + a[2];
      case "assault": return "an assault on " + a[1];
      case "naval": return "a Naval Move";
      case "event": return "the event " + a[0];
      case "hre": return "Charles V's move to " + a[0] + " (Holy Roman Emperor)";
      case "bull": return "Papal Bull against " + a[0];
      case "rebels": return "City State Rebels in " + a[0];
      case "piracy": return "piracy in " + (a.length > 1 ? a[1].split(">", -1)[0] : "a sea zone");
      default: return w[0];
    }
  }

  /** act("respond", "pass") or act("respond", card[, leader]). */
  static Command act(String[] a) {
    final String[] w = window();
    if (w == null) return Engine.refuse("Nothing to answer.");
    final String r = responder(w);
    if (r.isEmpty()) return carryOn(w);
    if (!Engine.mayAct(r)) return Engine.refuse(Data.The(r) + " may answer first.");
    final String what = a.length > 0 ? a[0] : "";
    if ("pass".equals(what)) {
      w[3] = w[3].isEmpty() ? r : w[3] + "," + r;
      Command c = Setup.say(r + " lets it go on.");
      final String next = responder(w);
      if (!next.isEmpty()) return c.append(Engine.set("Respond", String.join("|", w))).append(Setup.say(next + " may answer with a Response card."));
      return c.append(carryOn(w));
    }
    int card = -1;
    for (int n : answers(r, w)) { final GamePiece p = held(r, n); if (p != null && what.equals(Engine.name(p))) card = n; }
    if (card < 0) return Engine.refuse(what + " can't answer " + describe(w) + ".");
    final GamePiece p = held(r, card);
    Command c = Setup.say(r + " plays " + Engine.name(p) + " against " + describe(w) + ".").append(discard(p)).append(Events.record(r, card)).append(Engine.set("Respond", ""));
    switch (card) {
      case 31:
        return c.append(lose1(w)).append(Engine.set("FoulWeather", Engine.prop("Impulse")))
               .append(Setup.say("Foul Weather: " + w[1] + " loses 1 CP and may not go on with it; for the rest of the impulse its land units move"
                                 + " no more than 1 space, and no assault, piracy, naval move or naval transport (card 31)."));
      case 32: {
        if ("hre".equals(w[0])) {   // card 32: the transfer is stopped, no CP lost; the 5 CP stay
          return c.append(Events.done()).append(Engine.set("CP", "5")).append(Engine.set("Gout", "Charles V"))
                  .append(Setup.say("Gout: Charles V stays where he is and may not move or assault this impulse; the Hapsburgs still have 5 CP (card 32)."));
        }
        final String l = a.length > 1 && leaders(w).contains(a[1]) ? a[1] : leaders(w).get(0);
        return c.append(lose1(w)).append(Engine.set("Gout", l))
               .append(Setup.say("Gout: " + w[1] + " loses 1 CP and may not go on with it; " + l + " may not move or assault this impulse (card 32)."));
      }
      case 37: return c.append(wartburg(w));
      case 115: return c.append(Setup.say("Thomas Cromwell: Papal Bull against Cranmer is cancelled; Cranmer stays (card 115)."));
      case 33: case 36: {   // the event now; the window goes on once its mercenaries are placed (Events.done)
        w[3] = w[3].isEmpty() ? r : w[3] + "," + r;
        final Command ev = Military.start(card, r, Engine.rng());
        final String[] st = Events.step();
        if (st == null) return c.append(ev).append(resume(String.join("|", w)));
        return c.append(Engine.set("ResumeRespond", String.join("|", w))).append(ev);
      }
      default: return c;
    }
  }

  /** Foul Weather and Gout: 1 CP lost; the announced action does not happen (FAQ: the CP left may be spent freely). */
  static Command lose1(String[] w) {
    return Engine.set("CP", String.valueOf(Math.max(0, Actions.cp() - 1)));
  }

  /** The window again after a card's event played into it: the next player may answer, or the action goes on. */
  static Command resume(String win) {
    final String[] w = win.split("\\|", -1);
    final Command c = Engine.set("Respond", win);
    final String next = responder(w);
    if (!next.isEmpty()) return c.append(Setup.say(next + " may answer with a Response card."));
    return c.append(carryOn(w));
  }

  /** Everyone has let it go on: the announced action is carried out. */
  static Command carryOn(String[] w) {
    final String[] a = w[2].split("~", -1);
    Command c = Engine.set("Respond", "");
    resuming = true;
    Engine.actingFor = w[1];
    try {
      final Command r;
      switch (w[0]) {
        case "move": r = Land.move(a[0], a[1], a[2]); break;
        case "transport": r = Land.transport(a[0], a[1], a[2], a[3]); break;
        case "assault": case "naval": case "piracy": r = Actions.spend(a[0], a.length > 1 ? a[1] : ""); break;
        case "event": r = Actions.goesAhead(a[0]); break;
        case "bull": r = Military.excommunicateReformer(a[0]); break;
        case "rebels": r = Military.rebels(Data.SPACES.get(a[0]), w[1], Engine.rng()); break;
        case "hre": r = Events.act(a.length > 1 && !a[1].isEmpty() ? new String[] {"space", a[0], a[1]} : new String[] {"space", a[0]}, Engine.rng()); break;
        default: r = new NullCommand();
      }
      // refused now (the board changed): the window stays open, so nothing is left half done
      if (!Engine.refused.isEmpty()) { Engine.set("Respond", String.join("|", w)); return new NullCommand(); }
      return c.append(r);
    }
    finally { resuming = false; Engine.actingFor = null; }
  }

  /** The Wartburg (37): the event is cancelled and discarded, the player's impulse is over, no Protestant debates for
   *  the rest of the turn, and Luther is committed. */
  static Command wartburg(String[] w) {
    Command c = Setup.say("The Wartburg: " + w[2].split("~")[0] + " is cancelled; the " + w[1] + " impulse is over; the Protestant calls no"
                          + " more debates this turn and Luther is committed (card 37).");
    c = c.append(Engine.set("NoProtestantDebates", "true")).append(Events.turnEffect("Wartburg played"));
    for (GamePiece g : Debate.inGame()) if ("Luther".equals(Debate.who(g)) && !Debate.committed(g)) c = c.append(Debate.commit(g));
    return c.append(Engine.set("CP", "0"));
  }

  /** Halley's Comet (38): at any time in the Action Phase, (a) a random card from another power's hand is discarded,
   *  or (b) a power skips its next impulse. act("halley", "discard"|"skip", power). */
  static Command halley(String[] a) {
    if (!"Action".equals(Engine.phase())) return Engine.refuse("Halley's Comet is played in the Action Phase (card 38).");
    String player = "";
    final String[] hs = Events.step();
    if (hs != null && "halley".equals(hs[0])) player = hs[1];   // played as the impulse's event (Actions.playEvent)
    else for (String p : Engine.players()) if (held(p, 38) != null && Engine.mayAct(p)) { player = p; break; }
    if (player.isEmpty()) return Engine.refuse("You don't hold Halley's Comet.");
    if (a.length < 2 || !Engine.players().contains(a[1])) return Engine.refuse("Name the power (card 38).");
    final GamePiece p = held(player, 38);
    if (p == null) return Engine.refuse("You don't hold Halley's Comet.");
    if ("discard".equals(a[0]) && a[1].equals(player)) return Engine.refuse("Halley's Comet discards from another power's hand (card 38).");
    if ("discard".equals(a[0]) && Events.drawable(a[1]).isEmpty()) return Engine.refuse(a[1] + " has no card to lose.");
    Command c = Setup.say(player + " plays " + Engine.name(p) + " (card 38).");
    if (hs != null && "halley".equals(hs[0])) c = c.append(Events.done());
    // played in its own impulse, it is that impulse's card (card review S3)
    if (player.equals(Actions.active()) && Actions.played().isEmpty())
      c = c.append(Engine.set("Played", Engine.name(p))).append(Engine.set("CP", "0")).append(Engine.set("Passes", "0")).append(Events.record(player, 38));
    final DrawPile out = DrawPile.findDrawPile("Removed From Game");
    if (out != null) c = c.append(Cards.toPile(p, out));
    if ("discard".equals(a[0])) {
      if (a[1].equals(player)) return Engine.refuse("Halley's Comet discards from another power's hand (card 38).");
      final List<GamePiece> h = Events.drawable(a[1]);   // never a Home card (6.1; FAQ)
      if (h.isEmpty()) return Engine.refuse(a[1] + " has no card to lose.");
      final GamePiece[] lost = {h.get(Engine.rng().nextInt(h.size()))};
      c = c.append(Cards.discardShown(lost[0], lost));
      return c.append(Setup.say("Halley's Comet: " + Engine.name(lost[0]) + " is drawn at random from " + Data.the(a[1]) + "'s hand and discarded."));
    }
    if ("skip".equals(a[0])) {
      final String s = Engine.prop("SkipImpulse");
      return c.append(Engine.set("SkipImpulse", s.isEmpty() ? a[1] : s + "," + a[1]))
              .append(Setup.say("Halley's Comet: " + a[1] + " skips its next impulse (not a pass)."));
    }
    return Engine.refuse("Choose: discard a card at random, or skip an impulse (card 38).");
  }

  static void menu(javax.swing.JMenu into, java.util.function.Function<String[], javax.swing.JMenuItem> item) {
    final String[] w = window();
    if (w == null) return;
    final String r = responder(w);
    if (r.isEmpty() || !Engine.mayAct(r)) return;
    for (int n : answers(r, w)) {
      final GamePiece p = held(r, n);
      if (n == 32) for (String l : leaders(w)) into.add(item.apply(new String[] {"Play " + Engine.name(p) + " on " + l, "respond", Engine.name(p), l}));
      else into.add(item.apply(new String[] {"Play " + Engine.name(p), "respond", Engine.name(p)}));
    }
    into.add(item.apply(new String[] {"Let it go on", "respond", "pass"}));
  }

  static String title() {
    final String[] w = window();
    return w == null ? "" : responder(w) + ": answer " + describe(w) + "?";
  }

  // ------------------------------------------------------------------ Siege Artillery (35), after the dice of an assault

  /** Players who could play Siege Artillery for this assault: any power (15.1 step 8), when the attacker's LOC to a
   *  fortified home space is 4 land spaces or fewer (card 35). */
  static String siegeArtillery(String attacker, Data.Space s) { return siegeArtillery(attacker, s, ""); }

  /** The next player after the one named who may play it; with hidden hands every player holding hidden cards is
   *  asked in turn, whatever they hold (core-rules, hidden hands: decide on public information). */
  static String siegeArtillery(String attacker, Data.Space s, String after) {
    if (!Land.locWithin(attacker, s, 4)) return "";
    final List<String> ps = Engine.players();
    for (int i = after.isEmpty() ? 0 : ps.indexOf(after) + 1; i < ps.size(); i++) {
      final String p = ps.get(i);
      if (held(p, 35) != null || (HisHands.on() && !HisHands.slots(p).isEmpty())) return p;
    }
    return "";
  }

  static int artilleryHits(Random rng) {
    int h = 0;
    for (int v : Religion.roll(rng, 2)) if (v >= 3) h++;
    return h;
  }
}
