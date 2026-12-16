// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.Timer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The bots (docs/plan.md, v0.5): a bot plays a power through the same entry point and the same choices as a player.
 * Each step it looks at what the Guide offers that power now (Guide.options, with Engine.botSide set so every rules
 * check sees the bot's side), scores each choice with the power's policy plus a little randomness, and makes the best
 * one the rules accept (Engine.act). Which powers the bots play is the global property Bots; only the computer that
 * switched them on (BotHost) runs them, one action every {@link #PACE} ms.
 *
 * Policy (Two-Player Variant, Papacy and Protestant): from the rules' victory paths (23: VP from Protestant spaces,
 * translations, debaters, St Peter's): the Protestant spreads the Reformation (treatises and translations in the
 * German zone first, debates), the Papacy fights it (book burning, St Peter's, Jesuit universities, debates); cards
 * go for CP unless they are Mandatory Events; attempts go to the best odds; combat cards and responses are kept for
 * now. The phases a person may still need (Spring Deployment, Winter, New World, Victory) wait for a person unless
 * every power is a bot.
 */
final class Bot {
  private Bot() { }

  static final int PACE = 600;
  /** This computer's id for BotHost: a random id kept in this computer's Java preferences, so a saved game reopened
   *  here goes on with its bots. Never GameModule.getUserId(), which is the player's Vassal password and would go to
   *  every player in the game file. */
  static final String HOST = hostId();

  private static String hostId() {
    try {
      final java.util.prefs.Preferences p = java.util.prefs.Preferences.userNodeForPackage(Bot.class);
      String id = p.get("botHost", "");
      if (id.isEmpty()) { id = java.util.UUID.randomUUID().toString(); p.put("botHost", id); }
      return id;
    }
    catch (RuntimeException e) { return java.util.UUID.randomUUID().toString(); }
  }
  static Random random = new Random();
  private static Timer timer;
  private static boolean busy;
  private static String stepKey = "";
  private static int steps;
  private static final List<String> recent = new ArrayList<>();
  /** The last thing the bots could not do, for the tests and the log. */
  static String stuck = "";

  /** Phases where nothing is done by hand, so a bot may move the game on when no person has a choice left. */
  private static final Set<String> AUTO = Set.of("Luther", "Card Draw", "Diplomacy", "Diet of Worms", "Spring Deployment", "Action", "Winter",
                                                    "New World", "Victory");   // the phase moves on once no person has a step (the Fable review, U1)

  static List<String> bots() {
    final List<String> out = new ArrayList<>();
    for (String s : Engine.prop("Bots").split(",")) if (!s.isBlank()) out.add(s.trim());
    return out;
  }

  static boolean plays(String power) { return bots().contains(power); }

  /** act("bots", "Papacy,Protestant"): the powers the bots play from now on ("" stops them), run on this computer. */
  static Command choose(String list) {
    final Set<String> ps = new LinkedHashSet<>();
    for (String s : list.split(",")) {
      if (s.isBlank()) continue;
      if (!Engine.players().contains(s.trim())) return Engine.refuse(s.trim() + " is not a player in this game.");
      ps.add(s.trim());
    }
    final String now = String.join(",", ps);
    return Engine.set("Bots", now).append(Engine.set("BotHost", HOST))
      .append(Setup.say(ps.isEmpty() ? "No bots now: people play every power (" + Engine.who() + ")."
                                     : "Bots now play the " + String.join(" and the ", ps) + " (" + Engine.who() + ")."));
  }

  interface Item { JMenuItem make(String text, String action, String... args); }

  /** The Guide's Bots menu: a bot for each player power, on or off. */
  static JMenu menu(Item item) {
    final JMenu m = new JMenu("Bots");
    final List<String> on = bots();
    for (String p : Engine.players()) {
      final List<String> next = new ArrayList<>(on);
      if (on.contains(p)) next.remove(p); else next.add(p);
      m.add(item.make(on.contains(p) ? "Stop the " + p + " bot" : "A bot plays " + Data.the(p), "bots", String.join(",", next)));
    }
    m.addSeparator();
    for (String p : Engine.players()) {                                    // one click: you play one power, bots the rest
      final List<String> rest = new ArrayList<>(Engine.players());
      rest.remove(p);
      m.add(item.make("I play " + Data.the(p) + "; bots play the rest", "bots", String.join(",", rest)));
    }
    if (!on.isEmpty()) m.add(item.make("No bots: people play every power", "bots", ""));
    return m;
  }

  // ------------------------------------------------------------------ running

  static void install() {
    if (timer != null) return;
    timer = new Timer(PACE, e -> tick());
    timer.start();
  }

  static void uninstall() {
    if (timer != null) timer.stop();
    timer = null;
  }

  private static void tick() {
    if (busy || bots().isEmpty() || "true".equals(System.getProperty("vbase.test"))) return;   // the tests drive step() themselves
    final GameModule gm = GameModule.getGameModule();
    if (!gm.getGameState().isGameStarted() || !HOST.equals(Engine.prop("BotHost"))) return;
    busy = true;
    try {
      final Command c = step();
      if (c != null && !c.isNull()) {
        idle = 0;
        gm.sendAndLog(c);
        Steps.record(c, true);
        Guide.refresh();
      }
      else waiting(gm);
    }
    catch (RuntimeException ex) {
      stuck = "error: " + ex;
      final StackTraceElement[] st = ex.getStackTrace();
      final StringBuilder where = new StringBuilder();
      for (int i = 0; i < st.length && where.length() < 300; i++) {
        if (st[i].getClassName().startsWith("hereistand.")) where.append(where.length() == 0 ? "" : " < ").append(st[i].getClassName().substring(11)).append('.').append(st[i].getMethodName()).append(':').append(st[i].getLineNumber());
      }
      // in the game log too, so a test report carries it; the bots stop, and their powers are open to players again
      gm.sendAndLog(Engine.set("Bots", "").append(Setup.say("The bots hit an error and stop (" + ex + (where.length() > 0 ? " at " + where : "")
                    + "). Their powers are now open to players. Please send a report (Help > Report).")));
    }
    finally { busy = false; }
  }

  private static int idle;
  private static String told = "";

  /** A bot's own impulse with nothing it can do: after about 20 seconds, say so once in the log, with the last refusal,
   *  so a stalled game is reported with what the bot was stuck on (Mark's game, 2026-12-10: the Hapsburg bot stopped). */
  private static void waiting(GameModule gm) {
    final String imp = Engine.prop("Impulse");
    if (!"Action".equals(Engine.phase()) || !plays(imp)) { idle = 0; return; }
    if (++idle % 10 != 0) return;   // look about every 6 seconds
    for (String p : Engine.players()) if (!plays(p) && !options(p).isEmpty()) { idle = 0; return; }   // waiting on a person
    final String key = Engine.prop("Turn") + "|" + imp + "|" + Engine.prop("Played");
    if (idle * PACE < 20_000 || key.equals(told)) return;
    told = key;
    final Command c = Setup.say("The " + imp + " bot can't find a step it may take (" + (stuck.isEmpty() ? "no choice offered" : stuck)
                                + "; land: " + Engine.prop("Land") + "; event step: " + Engine.prop("EventStep") + "; combat cards: "
                                + Engine.prop("Window") + "; response: " + Engine.prop("Respond") + "). Please send a report (Help > Report).");
    gm.sendAndLog(c);
  }

  /** One bot action, executed here and returned to send, or null when no bot has anything to do. */
  static Command step() {
    Data.load();
    if (bots().isEmpty() || Engine.prop("ScenarioKey").isEmpty() || "Over".equals(Engine.phase())) return null;
    final String key = Engine.prop("Turn") + "|" + Engine.phase() + "|" + Engine.prop("Impulse");
    if (!key.equals(stepKey)) { stepKey = key; steps = 0; }
    // a loop guard: only actions count, not the twice-a-second looks while a person thinks (issue 109: the bots
    // stopped about four minutes into a person's impulse, because every idle look was counted)
    if (steps >= 400) {
      stuck = "more than 400 actions in " + key + "; last: " + String.join(" ; ", recent);
      return Engine.set("Bots", "").append(Setup.say("The bots stop: more than 400 bot actions in one impulse (the last: "
                                                     + String.join("; ", recent) + "). Please report it (Help > Report)."));
    }
    for (String b : bots()) {
      if (Talks.holding()) break;   // people are talking with the bots (Claude diplomacy): the bots wait for "Talks are over"
      // Turn 1 (8.1): the partner confirms England's deal "now", so England waits for the answer before it is done (the
      // bot England ended at once and a person's France never got to confirm: Claude trial, seed 1)
      if (Engine.turn() == 1 && "Negotiation".equals(Segments.seg()) && Deals.announced().stream().anyMatch(e -> e[0].equals(b))) continue;
      final List<String[]> opts = options(b);
      if (opts.isEmpty()) continue;
      final Command c = best(b, opts);
      if (c != null) { steps++; return c; }
    }
    if (mayAdvance()) {
      final Command c = Engine.act("next");
      if (Engine.refused.isEmpty()) { steps++; return c; }
      stuck = "next: " + Engine.refused;
    }
    return null;
  }

  /** The defender's chance in percent of not losing the field battle now pending (13.3; ties go to the defender). */
  static int defenderOdds() {
    final String[] p = Land.pending();
    if (p == null || p.length < 6) return 50;
    final Data.Space at = Data.SPACES.get(p[3]);
    if (at == null) return 50;
    final List<VASSAL.counters.GamePiece> att = Land.byIds(p[4]), def = Land.army(at, p[5], false);
    final int an = Land.units(att) + Land.bestBattle(att), dn = Land.units(def) + Land.bestBattle(def) + 1;
    return 100 - Land.winChance(an, dn);
  }

  static List<String[]> options(String side) {
    Engine.botSide = side;
    try { return Guide.options(); }
    finally { Engine.botSide = null; }
  }

  /** Bots move the phase on when every player is a bot, or in a phase with nothing by hand when no person has a choice. */
  private static boolean mayAdvance() {
    final List<String> people = new ArrayList<>(Engine.players());
    people.removeAll(bots());
    if (people.isEmpty()) return true;
    if (!AUTO.contains(Engine.phase()) || !Engine.enforced()) return false;
    for (String p : people) if (!options(p).isEmpty()) return false;
    return true;
  }

  private static Command best(String side, List<String[]> opts) {
    final List<double[]> order = new ArrayList<>();
    for (int i = 0; i < opts.size(); i++) order.add(new double[] {score(side, opts.get(i)) + random.nextDouble() * 3, i});
    order.sort(Comparator.comparingDouble((double[] d) -> -d[0]));
    Engine.botSide = side;
    try {
      for (double[] d : order) {
        final String[] o = opts.get((int) d[1]);
        // a step open at any time is not owed: Halley's Comet stays in hand until a target is worth it (review B2: it
        // was played at the first chance on a power picked at random)
        if ("halley".equals(o[2]) && score(side, o) < 10) continue;
        final String drafting = Deals.draftPartner();   // a draft set aside: no other offer to that partner this turn
        final boolean talks = "dseg".equals(o[2]) && "Negotiation".equals(Segments.seg()) && side.equals(Segments.turnOf());
        // the word comes before "X is done" in the log: Segments.done may not refuse the power whose turn it is here
        final Command word = talks && Engine.mayAct(side) && Engine.prop("Intervene").isEmpty() && Sue.pending() == null
                             ? promise(side) : null;
        Command c = Engine.act(o[2], Arrays.copyOfRange(o, 3, o.length));
        if (word != null) c = word.append(c);
        if (Engine.refused.isEmpty() && "draft".equals(o[2]) && o.length > 3 && "clear".equals(o[3]) && !drafting.isEmpty()) Policy.offeredTo(side, drafting);
        if (Engine.refused.isEmpty()) {
          if ("propose".equals(o[2])) Policy.offeredTo(side, Deals.lastPartner);
          if ("move".equals(o[2]) && o.length > 4) LAST_MOVE.put(side, o[3] + ">" + o[4]);
          recent.add(side + ": " + o[1]);
          if (recent.size() > 8) recent.remove(0);
          return c;
        }
        stuck = side + " " + o[1] + ": " + Engine.refused;
      }
    }
    finally { Engine.botSide = null; }
    return null;
  }

  /** The bot's word at the end of its negotiations (not binding, 9.1; Policy.promises): said in the log and remembered,
   *  so that breaking it adds to the grudge of the power it lied to. */
  private static Command promise(String side) {
    Command c = new NullCommand();
    // one word a turn, and only to a power a person plays: the bots' words to each other were noise (Fable review B5, L6)
    for (String[] p : Policy.promises(side, random)) {
      if (plays(p[0])) continue;
      c = c.append(Segments.add("Promises", side + ">" + p[0]))
           .append(Setup.say(side + " to " + p[0] + ": \u201c" + p[1].substring(0, 1).toUpperCase() + p[1].substring(1) + "\u201d (a promise, not binding, 9.1)."));
      break;
    }
    return c;
  }

  /** The bots' offers floated as the Diplomacy Phase begins (Policy.floats; not binding, 9.1). Kept in Floated as
   *  speaker>listener>offer:ITEM; Deals strikes one off when it is kept, and Segments turns the rest into grudges. */
  static Command floatOffers() {
    Command c = new NullCommand();
    for (String side : bots()) {
      if (!Data.MAJORS.contains(side)) continue;
      for (String[] f : Policy.floats(side, random)) {
        c = c.append(Segments.add("Floated", side + ">" + f[0] + ">" + f[1]))
             .append(Setup.say(side + " to " + f[0] + ": \u201c" + f[2].substring(0, 1).toUpperCase() + f[2].substring(1) + "\u201d (an offer, not binding, 9.1)."));
      }
    }
    return c;
  }

  // ------------------------------------------------------------------ policy

  private static final Pattern CP = Pattern.compile("\\((\\d) CP\\)");
  private static final Pattern PCT = Pattern.compile("\\((\\d+)%\\)");

  private static int num(Pattern p, String s, int dflt) {
    final Matcher m = p.matcher(s);
    return m.find() ? Integer.parseInt(m.group(1)) : dflt;
  }

  private static Data.Card card(String name) { return Data.CARDS.get(name); }

  /** Cards each power keeps back late in the turn (strategy notes: the Ottoman and the Protestant hold 2, France 1;
   *  the others 1, but the Papacy none: it has few cards and every CP goes to the religious struggle), for a Combat or Response card in the enemy's impulse and a stronger hand next turn. */
  private static final java.util.Map<String, Integer> KEEP = java.util.Map.of("Ottoman", 2, "Protestant", 2, "Papacy", 0);

  /** Whether the power should pass now rather than play its weakest card: the rules let it pass (11: no Home card or
   *  Mandatory Event left, no more cards than its ruler's admin rating) and it holds no more than it keeps back. A pass
   *  (30) beats a 1-CP card (28) and a kept Combat or Response card, not a 2-CP card or a good event. */
  static boolean keepBack(String side) {
    if (!"Action".equals(Engine.phase()) || !Engine.passBlock(side).isEmpty()) return false;
    return Engine.hand(side).size() <= KEEP.getOrDefault(side, 1);
  }

  /** Minor powers the power is at war with. */
  private static int minorWars(String pw) {
    int n = 0;
    for (String m : Minor.MINORS) if (Land.atWar(pw, m)) n++;   // 22
    return n;
  }

  /** How much the power wants this choice; higher is better. */
  static double score(String side, String[] o) {
    final String label = o[1], action = o[2];
    final String a1 = o.length > 3 ? o[3] : "", a2 = o.length > 4 ? o[4] : "";
    switch (action) {
      case "theses": return 100;
      case "worms": return num(CP, label, 1) * 10;                                // the Diet of Worms: the best card (18.1)
      case "cp": {
        final Data.Card c = card(a1);
        if (c != null && "Mandatory".equals(c.type())) return 0;                     // Mandatory Events are played as events (6.1)
        // Combat and Response cards are kept for the fight they change (6.1; strategy notes: keep a card back for the
        // enemy's attack): played for CP last while the power is at war
        final boolean keep = c != null && ("Combat".equals(c.type()) || "Response".equals(c.type())) && Policy.majorWars(side) + minorWars(side) > 0;
        return 20 + 8 * num(CP, label, 1) - (keep ? 16 : 0);
      }
      case "event": {
        final Data.Card c = card(a1);
        if (c == null) return 6;
        if ("Mandatory".equals(c.type())) return 200;
        return eventValue(side, c.number);
      }
      case "spend": return spend(side, a1, a2);
      case "newworld": return "circumnavigate".equals(a1) ? 9 : "Amazon River".equals(a1) ? 8 : 6;   // the most VP (20.2)
      case "attempt": return 50 + num(PCT, label, 50) / 2.0;                    // the best odds (18.3, 18.4)
      case "flip": return 10;
      case "bonus": return 40 - Policy.bonusCost(a1);                           // a weak debater's bonus is free (18.2)
      case "move": return move(side, a1, a2, o.length > 5 ? o[5] : "");
      case "transport": return Policy.transport(side, a1, a2, o.length > 5 ? o[5] : "", o.length > 6 ? o[6] : "");   // 16.3
      case "naval": {
        if ("add".equals(a1) && o.length > 7) {                                 // corsairs to their zone, fleets where wanted (16.1)
          return Math.max(Policy.navalAdd(side, a2, o[5], o[7], intOr(o[6], 1)), Policy.fleetAdd(side, a2, o[5], o[7], intOr(o[6], 1)));
        }
        if ("try".equals(a1) || "none".equals(a1)) return Policy.navalAnswer(label.split(":")[0], a1, a2, o.length > 5 ? o[5] : "");
        return "go".equals(a1) ? 15 : 5;
      }
      case "intercept": return "none".equals(a1) ? 10 : 6;
      // 13.3, 13.4: by the odds, so the random tie-break can't send a lone unit into a hopeless battle (Mark: the
      // Papacy's 1 unit fought 6 Ottoman dice at Ravenna instead of withdrawing into the fortifications)
      case "avoid": return 6 + (defenderOdds() < 40 ? 4 : 0);
      case "withdraw": return defenderOdds() < 60 ? 14 : 6;
      case "fight": return 4 + defenderOdds() / 8.0;
      case "retreat": return "inside".equals(a1) ? 9 + Integer.parseInt(a2) : 5;   // 14.1: hold the fortress with as many as may go in
      case "loss": return "cheapest".equals(a1) ? 10 : 2;                    // the cheapest units go first
      case "respond": return Policy.respondScore(side, a1);                     // Foul Weather, Gout, The Wartburg (6.1)
      case "combat": {
        if ("done".equals(a1)) return 10;
        final Data.Card c = card(a1);
        return c != null && "Combat".equals(c.type()) ? 12 : 4;              // extra dice now beat 1 or 2 CP later
      }
      // Six Wives as a declaration of war (21.3, 9.6): on Scotland on Turn 1, if not at war with it (strategy notes)
      case "sixwives": return "Scotland".equals(a1) && Engine.turn() == 1 && !Land.atWar(side, "Scotland") ? 64 : 3;
      case "janissaries": return "play".equals(a1) ? 9 : 8;                    // more dice now; the event can wait
      case "artillery": return "pass".equals(a1) ? 8 : 6;
      case "rowers": return rowers(side, a1);
      case "winter": return "done".equals(a1) ? 50 : 5;                           // the rules' choices keep the most units (19.3)
      case "deploy": return "none".equals(a1) ? 10 : Policy.deployScore(side, a1, a2);   // towards a war, or keep the army home (10)
      // the Diplomacy Phase (9): wars on natural enemies only, peace when losing, deals that pay (Policy)
      case "dow": return Policy.wantsWar(side, a1) ? 14 : -5;
      case "sue": {
        if (o.length == 4) return Policy.losing(side, a1) ? 12 : -3;
        // 9.3 steps 5 to 7: what to regain, paying the winner a War Winner VP or a card draw. A VP is a step to the
        // winner's victory (23.3), so the bot pays with a card while it holds one; non-key spaces score no VP, so they
        // are not worth a VP marker (strategy notes: don't feed the leader).
        final String pay = o[o.length - 1];
        final boolean card = "card".equals(pay) && !Engine.hand(side).isEmpty();
        switch (a1) {
          case "key": return card ? 11 : "vp".equals(pay) ? 9 : 5;
          case "leader": return card ? 9 : "vp".equals(pay) ? 7 : 5;
          case "spaces": return card ? 7 : "vp".equals(pay) ? 3 : 5;
          case "marriage": return 13;
          case "done": return 6;
          default: return 5;
        }
      }
      case "peace": return "sue".equals(a1) ? (Policy.losing(side, a2) ? 12 : -3) : "bull".equals(a1) ? 9 : 5;
      case "intervene": return "yes".equals(a1) ? 8 : 6;
      case "ransom": return 9;
      case "unexcommunicate": return 7;
      case "dseg": return 6;
      case "draft": return "clear".equals(a1) ? Policy.clearScore(side) : "ownpowers".equals(a2) ? -1 : Policy.draftScore(side, a1, a2);
      case "propose": return Policy.proposeScore(side);
      // a deal agreed in talks with a person is confirmed: the bot keeps its word (Talks)
      case "confirm": return Talks.agreedFrom(side, a1) ? 30 : Policy.dealFor(side, a1) >= 0 ? 12 : 4;
      case "decline": return Talks.agreedFrom(side, a1) ? 1 : Policy.dealFor(side, a1) >= 0 ? 4 : 12;
      case "done": return 1;
      case "talk": return -50;       // a private talk is a person's window (Talks), never a bot's step
      case "talksdone": return 2;
      // never pass while an own capital is besieged or short of its guard with an enemy near (Fable review B2: the
      // Hapsburgs passed six impulses while Vienna fell); a card spent for CP can raise, move or relieve
      // a piracy hit to pay for (16.4 step 5; the rules' own example gives up a squadron and a VP "to avoid giving the
      // Ottoman a card draw"): a VP while the Ottoman is far from winning, then a squadron (2 CP), a card last
      case "piracy": {
        final boolean near = VP.total("Ottoman") >= 20 || "Ottoman".equals(Policy.leader());
        return "vp".equals(a1) ? (near ? 3 : 8) : "squadron".equals(a1) ? 6 : 4;
      }
      // Halley's Comet as a response (card 38): on the leader or an enemy at war, else kept (best() skips it below 5)
      case "halley": return 5 + Policy.halley(side, a1, a2);
      case "pass": return Policy.anyCapitalInDanger(side) ? 0.1 : keepBack(side) ? 30 : 0.5;
      case "estep": case "dstep":
        if ("dstep".equals(action) && DiploEvents.step() != null && "corsair".equals(DiploEvents.step()[0])) {   // Corsair Raid: card or squadron
          final Double v = Policy.pick(side, DiploEvents.step(), o);
          if (v != null) return v;
        }
        if ("card".equals(a1) && !a2.isEmpty()) return cardChoice(side, label, a2);
        // Unpaid Mercenaries / Unsanitary Camp: the enemy's biggest loss, never our own (Mark, 2026-12-14)
        if ("unit".equals(a1) && o.length > 5 && label.contains("mercenaries in")) return 5 + 10 * Military.unitsAt(a2, o[5], true) * foe(side, o[5]);
        if ("unit".equals(a1) && o.length > 5 && label.contains(" stack in ")) return 5 + 10 * ((Military.unitsAt(a2, o[5], false) + 2) / 3) * foe(side, o[5]);
        if ("dstep".equals(action)) {
          final String[] ds = DiploEvents.step();
          final Double v = ds == null ? null : Policy.pick(side, ds, o);
          return v == null ? 5 : v;
        }
      {
        // an event's "which space" or "which power": as a person would weigh it (Policy.pick), not at random
        final String[] st = Events.step();
        final Double pv = st == null ? null : Policy.pick(side, st, o);
        if (pv != null) return pv;
        // Leipzig Debate (card 6, 18.5): name the best uncommitted Papal debater, or bar the strongest Protestant when
        // that is worth more; never leave it to chance (Fable review B4: Tetzel drawn at random against Luther)
        final Data.Debater d = Data.DEBATERS.get(a2);
        if ("papal".equals(a1)) return 10 + (d == null ? 0 : 3 * d.value + (d.bonus.isEmpty() ? 0 : 1));
        if ("ban".equals(a1)) return 8 + (d == null ? 0 : 2 * d.value);
        if ("go".equals(a1) && "Neither: debaters at random".equals(label)) return 2;
        return "all".equals(a1) ? 4.5 : 5;                                     // the bots spread their placements as before
      }
      default: return 5;                                                         // event steps, Diplomatic cards, peace, invasions
    }
  }

  /**
   * What playing this card as an event is worth to the power, on the same scale as a CP play (20 + 8 per CP): a
   * strong event for the power beats its CP; an event that helps the other side is worth nothing. From each card's
   * text (rozzwell manifest, src/data/cards.json); events not listed are worth 6, so the card goes for CP.
   */
  /** Professional Rowers (card 34): for its own side or a friend's when that side is not ahead on hits; else keep it. */
  static double rowers(String side, String a1) {
    final String[] rr = Naval.rollPending();
    if (rr != null) {   // an interception or avoid battle roll: help a friend over 9, or an enemy under it
      if ("pass".equals(a1)) return 8;
      final int t = Integer.parseInt(rr[4]);
      final boolean f = rr[1].equals(side) || Policy.allies(side, rr[1]), e = Land.atWar(side, rr[1]);
      if ("+2".equals(a1)) return f && t < 9 && t + 2 >= 9 ? 9 : 1;
      return e && t >= 9 && t - 2 < 9 ? 9 : 1;
    }
    final String[] r = Combat.rowersPending();
    if (r == null || "pass".equals(a1)) return 8;
    final String for_ = "A".equals(a1) ? r[0] : r[1], other = "A".equals(a1) ? r[1] : r[0];
    final int mine = Debate.hits(Combat.ints("A".equals(a1) ? r[5] : r[6])), theirs = Debate.hits(Combat.ints("A".equals(a1) ? r[6] : r[5]));
    final boolean friend = for_.equals(side) || Policy.allies(side, for_) || (Land.atWar(side, other) && !Land.atWar(side, for_));
    return friend && mine <= theirs ? 9 : 1;
  }

  /** A card chosen from a hand in an event step (discard, give, play): the bots and the coach keep their best card and
   *  discard the least (Mark, 2026-12-14: the coach told France to discard Andrea Doria for Patron of the Arts, every
   *  card scored alike). A card's worth: its event to its holder or its CP, whichever is more. */
  static double cardChoice(String side, String label, String name) {
    GamePiece g = null;
    String holder = side;
    for (String pw : Data.MAJORS) for (GamePiece p : Engine.hand(pw)) if (name.equals(Engine.name(p))) { g = p; holder = pw; }
    final double worth = worth(holder, name, g);
    if (label.startsWith("Play ")) return worth;                                   // Machiavelli: play the best
    final boolean own = holder.equals(side) || Policy.allies(side, holder);
    if (label.contains("must play")) return own ? worth : 100 - worth;            // a forced play: the enemy's worst
    return own ? 100 - worth : worth;                                              // discard or give: our worst, the enemy's best
  }

  static double worth(String pw, String name, GamePiece g) {
    final Data.Card c = card(name);
    final int cp = g != null ? Cards.cp(g) : num(CP, name, 1);
    return Math.max(c == null ? 0 : eventValue(pw, c.number), 20 + 8 * cp);
  }

  /** How much harm to this power helps us: an enemy at war 1, a neutral a little, ourselves or an ally a loss. */
  static double foe(String side, String pw) {
    if (side.equals(pw) || Policy.allies(side, pw) || Engine.samePlayer(side, pw)) return -1;
    return Land.atWar(side, pw) ? 1 : 0.25;
  }

  /** Unpaid Mercenaries (106): the most enemy mercenaries in one place, weighed by foe(). */
  static double bestMercs(String side) {
    double best = 0;
    for (String k : Military.mercChoices()) { final String[] f = k.split("\\|"); best = Math.max(best, Military.unitsAt(f[0], f[1], true) * foe(side, f[1])); }
    return best;
  }

  /** Unsanitary Camp (107): the most enemy units lost from one stack (a third, rounded up), weighed by foe(). */
  static double bestCamp(String side) {
    double best = 0;
    for (String k : Military.campChoices()) { final String[] f = k.split("\\|"); best = Math.max(best, ((Military.unitsAt(f[0], f[1], false) + 2) / 3) * foe(side, f[1])); }
    return best;
  }

  static double eventValue(String side, int n) {
    final boolean prot = "Protestant".equals(side);
    final int turn = Engine.turn();
    switch (n) {
      // the Protestant's Reformation events
      case 65: return prot ? 95 : 0;                                    // A Mighty Fortress: 6 attempts, German
      case 90: return prot ? 90 : 0;                                    // Printing Press: +1 die all turn, 3 attempts
      case 85: return prot ? 85 : 0;                                    // Katherina Bora: 5 attempts, all zones
      case 46: return prot ? 80 : 0;                                    // Calvin's Institutes: 5 attempts, French, +1
      case 78: return prot ? 75 : 0;                                    // Frederick the Wise
      case 44: return prot ? 70 : 0;                                    // Affair of the Placards: 4 attempts, French
      case 62: return prot ? 62 : 0;                                    // Book of Common Prayer
      case 39: return prot ? 62 : 0;                                    // Augsburg Confession
      case 41: return prot ? 60 : 0;                                    // Marburg Colloquy
      case 63: return prot ? 55 : 0;                                    // Dissolution of the Monasteries
      case 75: return turn <= 2 ? (prot ? 65 : 0) : (prot ? 0 : 60);    // Erasmus: Protestant on Turns 1-2, Papacy after
      // the Papacy's Counter Reformation events
      case 56: return prot ? 0 : "Papacy".equals(side) ? 80 : 20;                                    // Papal Inquisition
      case 67: return prot ? 0 : "Papacy".equals(side) ? 72 : 18;                                    // Anabaptists
      case 55: return prot ? 0 : "Papacy".equals(side) ? 72 : 18;                                    // Jesuit Education
      case 58: return prot ? 0 : "Papacy".equals(side) ? 70 : "Hapsburg".equals(side) ? 60 : 17;                                    // Spanish Inquisition
      case 51: return prot ? 0 : "Papacy".equals(side) ? 66 : 16;                                    // Michael Servetus: 1 VP and a Protestant discard
      case 52: return prot ? 0 : "Papacy".equals(side) ? 64 : 16;                                    // Michelangelo: 2 dice of St Peter's CP
      case 81: return prot ? 0 : "Papacy".equals(side) ? 60 : 15;                                    // Indulgence Vendor
      case 61: return prot ? 0 : "Papacy".equals(side) ? 56 : 14;                                    // Mary Defies Council
      case 6: return prot ? 0 : 58;                                     // Leipzig Debate (Papal Home card)
      case 57: return prot ? 0 : "Papacy".equals(side) ? 50 : 12;                                    // Philip of Hesse's Bigamy
      case 43: return prot ? 0 : "Papacy".equals(side) ? 45 : 11;                                    // Zwingli Dons Armor
      case 45: return prot ? 0 : "Papacy".equals(side) ? 45 : 11;                                    // Calvin Expelled
      // the six-power cards (Policy.sixEvent)
      case 1: case 2: case 3: case 4: case 9: case 42: case 48: case 50: case 53: case 54: case 101: case 66: case 69: case 92: case 110:
      case 93: case 94: case 80: case 97: case 113: case 114: case 115: case 116: case 105: case 83:
      case 64: case 82: case 88: case 89: case 91: case 99:
        return Policy.sixEvent(side, n);
      // situational events (Mark, 2026-12-14: "bots make no effort to play events even when seemingly obvious - e.g.
      // unpaid mercs against an enemy with lots of mercs"): each mercenary removed is worth about a CP and a half
      case 106: { final double m = bestMercs(side); return m >= 2 ? 20 + 12 * m : 0; }
      case 107: { final double u = bestCamp(side); return u >= 2 ? 20 + 14 * u : 0; }
      // Andrea Doria: Genoa (and its key) becomes the player's ally, for France, the Hapsburgs or the Papacy (22.1)
      case 68: return ("France".equals(side) || "Hapsburg".equals(side) || "Papacy".equals(side)) && !side.equals(Minor.ally("Genoa")) ? 62 : 0;
      // either side
      case 47: return 58;                                               // Copernicus: VP
      case 79: return 42;                                               // Fuggers: 2 cards now
      case 7: return prot ? 55 : 0;                                     // Here I Stand (Protestant Home card)
      // Papal Bull against a reformer (21.5; strategy notes: usually the first impulse): only on Turn 1, while the
      // Papacy holds most of its hand; later its 4 CP of book burning keep the Papacy level (seeded games, v0.3.80)
      case 5: return "Papacy".equals(side) && Engine.turn() == 1 && Engine.hand(side).size() >= 4 ? 58 : 0;
      default: return 6;
    }
  }

  /** A move (13.1): toward a fight the formation should win, or onto an enemy's space; otherwise little. */
  /** Each bot side's last move, "from>to": a move that only undoes it is worth little (Fable review B1: England went
   *  Stirling, Glasgow, Stirling three impulses running, each return a new siege, so no assault was ever legal, 15.1). */
  static final Map<String, String> LAST_MOVE = new java.util.HashMap<>();

  private static double move(String side, String fromName, String toName, String ids) {
    final Data.Space to = Data.SPACES.get(toName), from = Data.SPACES.get(fromName);
    if (to == null) return 8;
    final List<VASSAL.counters.GamePiece> f = Land.byIds(ids);
    final String mover = f.isEmpty() ? side : Land.owner(f.get(0));
    int enemy = 0;
    for (String o : Land.powersIn(to, null)) if (Land.atWar(mover, o)) enemy += Land.units(Land.army(to, o, null));
    final int ours = Land.units(f);
    double aim = Policy.towardTarget(mover, fromName, toName)          // the power's campaign targets (Policy.TARGETS)
      - (from != null && Policy.guardShort(mover, from, Policy.unitsAt(mover, from) - ours) ? 14 : 0);   // a capital left short
    if ((toName + ">" + fromName).equals(LAST_MOVE.get(side))) aim -= 30;   // straight back where it came from
    // leaving its own siege undoes it (15.1: the assault needs the siege from an earlier impulse); stay and assault
    if (from != null && Arrays.asList(Engine.prop("Sieges").split(";")).contains(fromName + ":" + mover) && enemy == 0) aim -= 20;
    // a capital of its own besieged or short with an enemy near: bring the army home or relieve it (13.2, 15.2)
    if (Policy.capitalInDanger(mover, to)) aim += 24;
    // enemy stacks next to the destination may intercept and force a field battle there (13.2): the chance and the cost
    final double risk = Policy.moveRisk(mover, from, to, f);
    if (enemy > 0) return ours >= enemy + 2 ? 40 + aim - risk : 2;           // battle only with the odds (14)
    if (Land.atWar(mover, Engine.control(to))) return (to.fortified() ? 30 : 34) + aim - risk;   // siege or take control (12, 15)
    return 8 + aim - risk;
  }

  private static double spend(String side, String what, String where) {
    final boolean prot = "Protestant".equals(side);
    final String zone = where.contains("|") ? where.split("\\|")[0] : where;
    final double z = "German".equals(zone) ? 6 : "English".equals(zone) ? 3 : "French".equals(zone) ? 2 : 0;
    switch (what) {
      // attempts where they can land (Policy.zoneRate, 18.3 and 18.4): a treatise is 2 attempts for 2 CP; a translation
      // 6 attempts (the Full Bible's at +1, and 1 VP) when its CP are all in; book burning 2 Counter Reformation attempts
      case "Publish treatise": return (prot ? 36 : 20) + 44 * Policy.zoneRate(zone, true, 2) + z / 2;
      case "Translate scripture": return 36 + 40 * Policy.zoneRate(zone, true, 6) + z / 2;
      // with the odds (18.5); the Protestant scores by treatises and translations first, so it debates only with a big edge
      case "Call theological debate": return (prot ? 40 : 46) + z + 16 * Policy.debateEdge(side, where);
      // the more Protestant spaces, the more each one costs the Papacy on the track (23.2): burn books before St Peter's
      case "Burn books": return prot ? 0 : 42 + 44 * Policy.zoneRate(zone, false, 2) + z / 2 + Math.max(0, VP.protestantSpaces(true) - 15);
      // St Peter's (18): sure VP, 1 for every 5 CP up to 5; worth more the nearer the next VP (strategy notes: VP from
      // St Peter's), nothing once the 5 VP are in
      case "Build Saint Peter's": return Engine.intProp("StPetersVP", 0) >= 5 ? 1 : 58 + 3 * Engine.intProp("StPetersCP", 0);
      case "Found Jesuit university": return 50 + Policy.jesuitPlace(where);   // where the Reformation presses (18.4)
      case "Assault or foreign war": return Policy.assaultScore(side, where);   // with the odds only (15.1)
      // new units with the army that will use them: near the front or a target, or in a capital short of its guard
      case "Raise regular troop": return ("Ottoman".equals(side) ? 24 : 22) + Policy.buildPlace(side, where);
      case "Raise cavalry (Sipahi)": return 20 + Policy.buildPlace(side, where);   // cheap units, +1 to intercept and avoid (notes)
      case "Build corsair": return 21;                              // piracy after Barbary Pirates (21.1)
      // 2 corsairs or more roll 2 base dice (16.4 step 4): gather them first (Naval move below) when more can come
      case "Initiate piracy in sea zone": return 36 + 3 * Math.min(3, Piracy.corsairs(zone.split(">")[0]).size());
      case "Buy mercenary": return 18 + Policy.buildPlace(side, where);
      case "Control unfortified space": {
        final Data.Space s = Data.SPACES.get(where);
        return s != null && Land.atWar(side, Engine.control(s)) ? 38 : 10;   // take an enemy's space (12.2)
      }
      case "Build naval squadron": return Policy.squadron(side, where);   // for a blockade, a crossing or against piracy (17.2)
      // corsairs out to sea for piracy (16.1, 16.4; strategy notes: piracy is the Ottoman's VP once Barbary Pirates is in)
      case "Naval move": {
        if ("Ottoman".equals(side) && Policy.corsairsToSail()) return 39 + 4 * Math.min(2, Policy.corsairGain());
        return Policy.fleetUseful(side) ? 37 : 3;                    // a blockade, a crossing or a sea fight it should win
      }
      // the New World (strategy notes): the Hapsburgs colonise and aim for 5 VP or more; England conquers while the
      // Aztecs are left and explores every turn; French explorers are strong
      case "Conquer": return "England".equals(side) || "Hapsburg".equals(side) ? 28 : 24;   // VP now and cards later (20.3, 20.4)
      case "Explore": return "Hapsburg".equals(side) ? 18 : 24;      // VP for a discovery (20.2)
      case "Colonize": return "Hapsburg".equals(side) ? 26 : 14;     // a card most turns (20.1, 20.4)
      default: return 3;
    }
  }

  private static int intOr(String s, int or) {
    try { return Integer.parseInt(s); } catch (NumberFormatException e) { return or; }
  }
}
