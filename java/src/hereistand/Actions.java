// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.Map;
import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * An impulse (11): the active power plays one card, for its CP or as an event, or passes. CP are spent on the actions
 * of the Action Summary (11.1, power cards); the religious ones (18) are carried out here, the rest are counted and
 * logged for the player to make on the map. Unspent CP are lost when the impulse ends. State: global properties
 * Played (the card played this impulse) and CP (the CP left).
 */
final class Actions {
  private Actions() { }

  static final List<String> POWERS = List.of("Ottoman", "Hapsburg", "England", "France", "Papacy", "Protestant");

  /** The Action Summary (11.1): cost by power, in the order of POWERS; 0 = not allowed. */
  static final java.util.Map<String, int[]> COST = new LinkedHashMap<>();
  static {
    COST.put("Move formation in clear", new int[] {1, 1, 1, 1, 1, 1});
    COST.put("Move formation over pass", new int[] {2, 2, 2, 2, 2, 2});
    COST.put("Naval move", new int[] {1, 1, 1, 1, 1, 0});
    COST.put("Buy mercenary", new int[] {0, 1, 1, 1, 1, 1});
    COST.put("Raise regular troop", new int[] {2, 2, 2, 2, 2, 2});
    COST.put("Raise cavalry (Sipahi)", new int[] {1, 0, 0, 0, 0, 0});
    COST.put("Build naval squadron", new int[] {2, 2, 2, 2, 2, 0});
    COST.put("Build corsair", new int[] {1, 0, 0, 0, 0, 0});
    COST.put("Assault or foreign war", new int[] {1, 1, 1, 1, 1, 1});
    COST.put("Control unfortified space", new int[] {1, 1, 1, 1, 1, 1});
    COST.put("Initiate piracy in sea zone", new int[] {2, 0, 0, 0, 0, 0});
    COST.put("Explore", new int[] {0, 2, 2, 2, 0, 0});
    COST.put("Colonize", new int[] {0, 2, 3, 3, 0, 0});
    COST.put("Conquer", new int[] {0, 4, 4, 4, 0, 0});
    COST.put("Translate scripture", new int[] {0, 0, 0, 0, 0, 1});
    COST.put("Publish treatise", new int[] {0, 0, 3, 0, 0, 2});
    COST.put("Call theological debate", new int[] {0, 0, 0, 0, 3, 3});
    COST.put("Build Saint Peter's", new int[] {0, 0, 0, 0, 1, 0});
    COST.put("Burn books", new int[] {0, 0, 0, 0, 2, 0});
    COST.put("Found Jesuit university", new int[] {0, 0, 0, 0, 3, 0});
  }

  /** Actions this module carries out itself; the others are counted and made on the map by the player. */
  static final List<String> RELIGIOUS = List.of("Translate scripture", "Publish treatise", "Build Saint Peter's", "Call theological debate",
                                                "Burn books", "Found Jesuit university");

  static final List<String> LANGUAGES = List.of("German", "English", "French", "Italian", "Spanish");
  static final List<String> BIBLE_LANGUAGES = List.of("German", "English", "French");

  static int cost(String action, String power) {
    final int[] c = COST.get(action);
    final int i = POWERS.indexOf(power);
    return c == null || i < 0 ? 0 : c[i];
  }

  /** The cost for this power now: Two-Player 11 lets the Protestant take naval moves for a power at war with the Papacy. */
  static int costFor(String action, String power) {
    final int n = cost(action, power);
    if ("Publish treatise".equals(action) && "England".equals(power) && Engine.intProp("CromwellTurn", 0) == Engine.turn()) return 2;   // card 115
    if (n == 0 && "Naval move".equals(action) && Engine.twoPlayer() && Naval.movers(power).size() > 1) return 1;
    return n;
  }

  static String played() { return Engine.prop("Played"); }

  static int cp() { return Engine.intProp("CP", 0); }

  /** The power acting now: the impulse power, or France while it spends the Scots Raid CP (card 97). */
  static String active() { return WorldEvents.raid() ? "France" : Engine.prop("Impulse"); }

  /** The cards the active power may play for CP: any but a Mandatory Event (11). */
  static List<GamePiece> cpCards(String power) {
    final List<GamePiece> out = new java.util.ArrayList<>();
    for (GamePiece p : Engine.hand(power)) {
      final String t = Cards.type(p);
      if (!"Mandatory".equals(t) && !"Diplomacy".equals(t)) out.add(p);
    }
    return out;
  }

  /** The cards the active power may play as an event: Mandatory, Home and Event cards, and Response cards (11). */
  static List<GamePiece> eventCards(String power) {
    final List<GamePiece> out = new java.util.ArrayList<>();
    for (GamePiece p : Engine.hand(power)) {
      final String t = Cards.type(p);
      if (!"Combat".equals(t) && !"Diplomacy".equals(t)) out.add(p);
    }
    return out;
  }

  private static String impulseBlock() {
    if (!"Action".equals(Engine.phase())) return "Cards are played in impulses in the Action Phase (11).";
    if (!Engine.mayAct(active())) return "It is " + Data.the(active()) + "'s impulse.";
    return "";
  }

  static boolean inHandNamed(String power, String card) { return inHand(power, card) != null; }

  private static GamePiece inHand(String power, String card) {
    for (GamePiece p : Engine.hand(power)) if (card.equals(Engine.name(p))) return p;
    return null;
  }

  private static Command discard(GamePiece card) {
    final DrawPile d = DrawPile.findDrawPile("Discard Pile");
    return d == null ? new NullCommand() : Cards.toPile(card, d);
  }

  /** The active power plays a card for its CP (11). */
  static Command playForCP(String card) {
    final String why = impulseBlock();
    if (!why.isEmpty()) return Engine.refuse(why);
    final String pw = active();
    if (!played().isEmpty()) return Engine.refuse(pw + " has already played " + played() + " this impulse (11).");
    final GamePiece p = inHand(pw, card);
    if (p == null) return Engine.refuse(card + " is not in " + Data.the(pw) + "'s hand.");
    if (!Engine.prop("OnlyCard").isEmpty() && !card.equals(Engine.prop("OnlyCard"))) return Engine.refuse("This impulse " + pw + " plays " + Engine.prop("OnlyCard") + " (card 7).");
    if ("Mandatory".equals(Cards.type(p))) {
      return Engine.refuse(card + " is a Mandatory Event: it is played as an event, never for CP (11).");
    }
    final Command[] roll = {null};
    final Command mary = Rulers.maryImpulse(pw, p, roll);
    if (mary != null) return mary;
    final int n = Worms.cp(p);
    Command c = Setup.say(pw + " plays " + card + " for " + n + " CP.");   // no "(11)" on every play (L17)
    if (roll[0] != null) c = roll[0].append(c);
    c = c.append(discard(p));
    c = c.append(Engine.set("Played", card)).append(Engine.set("CP", String.valueOf(n)));
    return c.append(Engine.set("Passes", "0"));
  }

  /** The active power plays a card as its event (11); the effects are made on the board by the players for now. */
  static Command playEvent(String card) {
    final Data.Card cd = Data.CARDS.get(card);
    if (cd != null && (cd.number == 102 || cd.number == 109)) return springEvent(card, cd.number);
    final String why = impulseBlock();
    if (!why.isEmpty()) return Engine.refuse(why);
    final String pw = active();
    if (!played().isEmpty()) return Engine.refuse(pw + " has already played " + played() + " this impulse (11).");
    final GamePiece p = inHand(pw, card);
    if (p == null) return Engine.refuse(card + " is not in " + Data.the(pw) + "'s hand.");
    if ("Combat".equals(Cards.type(p))) {
      return Engine.refuse(card + " is a Combat card: it is never played as an event in an impulse (11).");
    }
    if (!Engine.prop("OnlyCard").isEmpty() && !card.equals(Engine.prop("OnlyCard"))) return Engine.refuse("This impulse " + pw + " plays " + Engine.prop("OnlyCard") + " (card 7).");
    final int num = Engine.cardNumber(p);
    final String type = Cards.type(p);
    final String cond = Events.block(num, pw);
    if (!cond.isEmpty() && Engine.enforced()) return Engine.refuse(cond);
    final boolean mandatory = "Mandatory".equals(type);
    if ("Response".equals(type) && "England".equals(pw) && Rulers.maryRules() && Engine.enforced())
      return Engine.refuse("While Mary I rules, England plays Response and Combat cards only for CP (21.3).");
    final Command[] roll = {null};
    final Command mary = Rulers.maryImpulse(pw, p, roll);
    if (mary != null) return mary;
    if (num == 38) {   // Halley's Comet as the impulse's event: choose its effect (card 38; card review S3)
      final Command h = Events.set("halley", pw, "1", "").append(Setup.say(pw + " plays Halley's Comet: choose a power to lose a card at random, or to skip its next impulse (card 38)."));
      return roll[0] != null ? roll[0].append(h) : h;
    }
    Command c = Setup.say(pw + " plays " + card + " as an event" + (mandatory ? "; then 2 CP (6.1)." : "."));
    if (roll[0] != null) c = roll[0].append(c);
    c = c.append(discard(p)).append(Events.record(pw, num));
    // a Mandatory Event grants 2 CP once it is resolved (6.1)
    c = c.append(Engine.set("Played", card)).append(Engine.set("CP", mandatory ? "2" : "0")).append(Engine.set("Passes", "0"));
    // The Wartburg (37) may cancel it: not Mandatory, Combat or Response cards, nor Home cards but Papal Bull and Leipzig Debate
    final boolean cancellable = !"Mandatory".equals(type) && !"Response".equals(type) && !"Combat".equals(type)
                                && (!Data.HOME.containsKey(num) || num == 5 || num == 6);
    if (cancellable && !"Protestant".equals(pw)) {
      final Command w = Response.offer("event", pw, card);
      if (w != null) return c.append(w);
    }
    return c.append(goesAhead(card));
  }

  /** Six Wives of Henry VIII's other option: England declares war on France, the Hapsburgs or Scotland in the
   *  Action Phase, then has 5 CP; against Scotland France may intervene without a card (card 3; 21.3; 9.6). */
  static Command sixWivesWar(String target) {
    final String why = impulseBlock();
    if (!why.isEmpty()) return Engine.refuse(why);
    final String pw = active();
    if (Engine.twoPlayer() || !"England".equals(pw)) return Engine.refuse("Only England plays Six Wives of Henry VIII (card 3).");
    if (!played().isEmpty()) return Engine.refuse(pw + " has already played " + played() + " this impulse (11).");
    final String card = "3 Six Wives of Henry VIII";
    final GamePiece p = inHand(pw, card);
    if (p == null) return Engine.refuse(card + " is not in the England hand.");
    if (!Engine.prop("OnlyCard").isEmpty() && !card.equals(Engine.prop("OnlyCard"))) return Engine.refuse("This impulse " + pw + " plays " + Engine.prop("OnlyCard") + " (card 7).");
    if (!java.util.List.of("France", "Hapsburg", "Scotland").contains(target)) return Engine.refuse("Six Wives of Henry VIII declares war on France, the Hapsburgs or Scotland (card 3).");
    final String no = Segments.dowBlock(pw, target, false);
    if (!no.isEmpty() && Engine.enforced()) return Engine.refuse(no);
    Command c = Setup.say(pw + " plays " + card + " to declare war on " + target + ", then 5 CP (card 3, 21.3).")
                     .append(discard(p)).append(Events.record(pw, 3))
                     .append(Engine.set("Played", card)).append(Engine.set("CP", "5")).append(Engine.set("Passes", "0"));
    c = c.append(Minor.MINORS.contains(target) ? Minor.marker("At War", pw, target) : Diplo.warMarker(pw, target));
    if ("Scotland".equals(target) && !Land.atWar("France", pw) && !Land.allied("France", pw)) {
      c = c.append(Engine.set("Intervene", "Scotland|England"))
           .append(Setup.say("France may intervene for Scotland without playing a card (card 3; 9.6)."));
    }
    return Minor.MINORS.contains(target) ? c : c.append(Naval.atWar(pw, target));
  }

  /** Why this power can't play Spring Preparations (102) or Venetian Informant (109) as its event now, in the Spring
   *  Deployment Phase, or "" (6.1; the one test for the menus and the play). */
  static String springBlock(String pw, int num) {
    if (num == 102) {
      // any power but the Protestant that controls its own capital (card 102; the Hapsburgs: either of theirs)
      if ("Protestant".equals(pw) || Spring.capitals(pw).stream().noneMatch(s -> pw.equals(Engine.control(s))))
        return "Spring Preparations is not playable by the Protestant or by a power that does not control its own capital (card 102).";
      if (Spring.done().contains(pw)) return pw + " has already deployed this spring: Spring Preparations comes before its deployment (card 102).";
      if (pw.equals(Engine.prop("SpringPrep"))) return "Spring Preparations is already in effect for " + pw + " (card 102).";
      return "";
    }
    return Engine.prop("Deployed").isEmpty() ? "" : "Venetian Informant is played before any power deploys (card " + num + ").";
  }

  /** Spring Preparations and Venetian Informant are events only in the Spring Deployment Phase, before any
   *  deployment (6.1 table); in the Two-Player game only the Papacy spring deploys (Two-Player 10). */
  static Command springEvent(String card, int num) {
    if (!"Spring Deployment".equals(Engine.phase())) return Engine.refuse(card + " is played as an event only in the Spring Deployment Phase (6.1).");
    String pw = "";
    for (String p : Engine.players()) if (inHand(p, card) != null && Engine.mayAct(p)) pw = p;
    if (pw.isEmpty()) return Engine.refuse(card + " is not in your hand.");
    final String why = springBlock(pw, num);
    if (!why.isEmpty()) return Engine.refuse(why);
    final GamePiece p = inHand(pw, card);
    Command c = Setup.say(pw + " plays " + card + " as an event in the Spring Deployment Phase (6.1).").append(discard(p)).append(Events.record(pw, num));
    final Command e = Military.start(num, pw, Engine.rng());
    return e == null ? c : c.append(e);
  }

  /** The event takes effect (after any Response card window). */
  static Command goesAhead(String card) {
    final Data.Card d = Data.CARDS.get(card);
    final int num = d == null ? -1 : d.number;
    final boolean mandatory = d != null && "Mandatory".equals(d.type());
    final boolean happens = !mandatory || Rulers.triggered(num);
    Command c = new NullCommand();
    // a card that says "Remove from deck" leaves the game once its event happens (6.2); Mandatory Events do too,
    // except Master of Italy and Council of Trent, and one not triggered goes to the discard pile (6.1; FAQ)
    // Thomas Cromwell (115) leaves only once a Pregnancy Chart result of 3 or lower has occurred (card text)
    final boolean cromwellStays = num == 115 && Henry.results().stream().noneMatch(r -> r <= 3);
    if (d != null && d.removed && happens && num != 95 && num != 99 && num != 112 && !cromwellStays) {   // Cabot and Thomas More: see WorldEvents   // Sack of Rome leaves only if the Papacy loses (21.5)

      final GamePiece p = Cards.find(card, "Discard Pile");
      if (p != null) c = c.append(Cards.remove(p));
    }
    if (mandatory && happens) c = c.append(Rulers.mark(num));
    Command e = num < 0 ? null : Rulers.start(num, active(), Engine.rng());
    if (e == null && num >= 0) e = Events.start(num, active(), Engine.rng());
    return c.append(e != null ? e : Setup.say(card + ": carry out its text on the board."));
  }

  /** Why the active power can't pay for this action now, or "" (11, 11.1). */
  static String pay(String action) {
    final String why = impulseBlock();
    if (!why.isEmpty()) return why;
    final String pw = active();
    if (played().isEmpty()) return pw + " plays a card for CP first (11).";
    if (!Engine.prop("Attempts").isEmpty()) return "Finish the attempts under way first (18).";
    if (Events.step() != null) return Events.title() + ": choose first.";
    final int n = costFor(action, pw);
    if (n == 0) return pw + " can't take the " + action + " action (11.1, Action Summary).";
    if (n > cp()) return action + " costs " + n + " CP; " + pw + " has " + cp() + " left (11.1).";
    return "";
  }

  /** Spends CP on an action (11.1); a religious action is carried out (18). */
  static Command spend(String action, String arg) {
    final String why = impulseBlock();
    if (!why.isEmpty()) return Engine.refuse(why);
    final String pw = active();
    if (played().isEmpty()) return Engine.refuse(pw + " plays a card for CP first (11).");
    if (!COST.containsKey(action)) return Engine.refuse("No action " + action + " (11.1).");
    if (!Engine.prop("Attempts").isEmpty()) return Engine.refuse("Finish the attempts under way first (18).");
    if (Events.step() != null) return Engine.refuse(Events.title() + ": choose first.");
    if ("true".equals(Engine.prop("BuildOnly")) && !Military.BUILDS.contains(action)) return Engine.refuse("Foreign Recruits CP are spent only on building military units (card 76).");
    final String raid = WorldEvents.raidSpendBlock(action, arg);
    if (!raid.isEmpty()) return Engine.refuse(raid);
    final String bonus = Bonus.active();
    // Roxelana (card 42): Suleiman's formation makes one assault at no CP cost this impulse
    final boolean rox = "Assault or foreign war".equals(action) && "Ottoman".equals(pw) && "1".equals(Engine.prop("Roxelana")) && WorldEvents.suleimanAt(arg);
    int n = rox ? 0 : "Found Jesuit university".equals(action) && "Loyola".equals(bonus) ? 2 : costFor(action, pw);
    if (n == 0 && !rox) return Engine.refuse(pw + " can't take the " + action + " action (11.1, Action Summary).");
    if (n > cp()) return Engine.refuse(action + " costs " + n + " CP; " + pw + " has " + cp() + " left (11.1).");
    String err = "";
    Command eff;
    switch (action) {
      case "Translate scripture": err = translatable(arg); eff = err.isEmpty() ? translate(arg) : null; break;
      case "Publish treatise": err = treatiseBlock(pw, arg); eff = err.isEmpty() ? treatise(pw, arg) : null; break;
      case "Burn books": err = zoneBlock(arg); eff = err.isEmpty() ? burnBooks(arg) : null; break;
      case "Build Saint Peter's": eff = stPeters(); break;
      case "Naval move":
        err = Naval.startBlock(pw);
        if (err.isEmpty()) { final Command w = Response.offer("naval", pw, action); if (w != null) return w; }
        eff = err.isEmpty() ? Naval.start(pw) : null;
        break;
      case "Move formation in clear": case "Move formation over pass":
        return Engine.refuse("Moves are made with Move a formation on the Turn menu (13).");
      case "Control unfortified space": {
        final Data.Space s = Data.SPACES.get(arg);
        if (s == null) return Engine.refuse("Name the space (12.2).");
        String by = pw;
        err = Land.controlBlock(pw, s);
        for (String x : Land.ORDER) {
          if (!err.isEmpty() && !x.equals(pw) && Land.controls(pw, x) && Land.controlBlock(x, s).isEmpty()) { by = x; err = ""; }
        }
        eff = err.isEmpty() ? Land.control(by, s) : null;
        break;
      }
      case "Assault or foreign war": {
        if (ForeignWar.byName(arg) != null) {   // Fight Foreign War (21.7)
          err = ForeignWar.fightBlock(pw, arg);
          eff = err.isEmpty() ? Combat.start("foreign", pw, arg, "") : null;
          break;
        }
        final Data.Space s = Data.SPACES.get(arg);
        if (s == null) return Engine.refuse("Name the space to assault (15.1).");
        final String by = Land.besieger(pw, s);
        err = rox ? Land.assaultBlock(by, s, true) : Land.assaultBlock(by, s);
        if (err.isEmpty()) { final Command w = Response.offer("assault", pw, action, arg); if (w != null) return w; }
        eff = !err.isEmpty() ? null : rox
          ? Engine.set("Roxelana", "").append(Setup.say("Roxelana: Suleiman's formation assaults " + s.name + " at no CP cost (card 42).")).append(Land.assault(by, s, Engine.rng()))
          : Land.assault(by, s, Engine.rng());
        break;
      }
      case "Call theological debate":
        eff = Debate.call(pw, arg, Engine.rng());
        if (!Engine.refused.isEmpty()) return eff;
        break;
      case "Explore": case "Colonize": case "Conquer":
        err = NewWorld.block(pw, action);
        eff = err.isEmpty() ? NewWorld.launch(pw, action, "") : null;
        break;
      case Piracy.ACTION: {
        final String[] f = arg.split(">", -1);
        err = Piracy.block(pw, f[0], f.length > 1 ? f[1] : "");
        if (err.isEmpty()) { final Command w = Response.offer("piracy", pw, action, arg); if (w != null) return w; }   // Foul Weather (card 31)
        eff = err.isEmpty() ? Piracy.initiate(pw, arg, Engine.rng()) : null;
        break;
      }
      case "Found Jesuit university": err = jesuitBlock(arg); eff = err.isEmpty() ? jesuit(arg) : null; break;
      case "Buy mercenary": case "Raise regular troop": case "Raise cavalry (Sipahi)": case "Build naval squadron": case "Build corsair": {
        // "Space~Minor": Foreign Recruits building an allied minor's unit (card 76; FAQ)
        final String sn = arg.contains("~") ? arg.substring(0, arg.indexOf('~')) : arg, minor = arg.contains("~") ? arg.substring(arg.indexOf('~') + 1) : null;
        final Data.Space s = Data.SPACES.containsKey(sn) ? Data.SPACES.get(sn) : ForeignWar.spot(sn);
        err = Military.buildBlock(pw, action, s, minor);
        eff = err.isEmpty() ? Military.build(pw, action, s, minor) : null;
        break;
      }
      default:
        eff = Setup.say(pw + ": " + action + (arg.isEmpty() ? "" : " (" + arg + ")") + ", " + n + " CP. Make it on the map (11.1).");
    }
    if (!err.isEmpty()) return Engine.refuse(err);
    Command c = Bonus.clear().append(Engine.set("CP", String.valueOf(cp() - n)));
    if ("Translate scripture".equals(action)) c = c.append(Engine.set("Translated " + arg, String.valueOf(Engine.intProp("Translated " + arg, 0) + 1)));
    c = c.append(eff);
    return cp() > 0 ? c.append(Setup.say(cp() + " CP left.")) : c;   // short, and none once spent (Fable review L2)
  }

  // ------------------------------------------------------------------ the religious actions (18)

  private static String zoneBlock(String zone) {
    return LANGUAGES.contains(zone) ? "" : "Name a language zone: " + String.join(", ", LANGUAGES) + ".";
  }

  /** Publish treatise (18): the Protestant, 2 CP, any one zone; England, 3 CP, only with Cranmer on the map, English zone. */
  static String treatiseBlock(String pw, String zone) {
    if ("England".equals(pw)) {
      if (!onMap("Cranmer (reformer)")) return "England publishes treatises only once Cranmer is on the map (18).";
      if (!"English".equals(zone)) return "Treatises published by England always target the English language zone (18).";
      return "";
    }
    return zoneBlock(zone);
  }

  static Command treatise(String pw, String zone) {
    Command c = Setup.say(pw + " publishes a treatise: 2 Reformation attempts in the " + zone + " language zone (18).");
    return c.append(Engine.set("Attempts", "Reformation|" + zone + "|2|treatise"));
  }

  static Command burnBooks(String zone) {
    Command c = Setup.say("The Papacy burns books: 2 Counter Reformation attempts in the " + zone + " language zone (18).");
    return c.append(Engine.set("Attempts", "Counter Reformation|" + zone + "|2|burn"));
  }

  /** Translation tracks (18, Protestant power card): New Testament 6 spaces, then the Full Bible 10. */
  static int nt(String lang) { return Engine.intProp("NT " + lang, 0); }

  static int bible(String lang) { return Engine.intProp("Bible " + lang, 0); }

  static String translatable(String lang) {
    if (!BIBLE_LANGUAGES.contains(lang)) return "Scripture is translated into German, English or French (18).";
    if (bible(lang) >= 10) return "The " + lang + " Full Bible is complete; each translation happens once a game (18).";
    return "";
  }

  static Command translate(String lang) {
    Command c;
    if (nt(lang) < 6) {
      final int v = nt(lang) + 1;
      c = Engine.set("NT " + lang, String.valueOf(v)).append(track(lang + " New Testament", "New Testament: " + v));
      c = c.append(Setup.say("Protestant translates scripture: the " + lang + " New Testament " + v + " of 6 (18)."));
      if (v == 6) {
        c = c.append(Setup.say("The " + lang + " New Testament is complete: 6 Reformation attempts in the " + lang
                               + " language zone (18)."));
        c = c.append(Engine.set("Attempts", "Reformation|" + lang + "|6|"));
      }
      return c;
    }
    final int v = bible(lang) + 1;
    c = Engine.set("Bible " + lang, String.valueOf(v)).append(track(lang + " Bible", "Bibles: " + v));
    c = c.append(Setup.say("Protestant translates scripture: the " + lang + " Full Bible " + v + " of 10 (18)."));
    if (v == 10) {
      c = c.append(Setup.say("The " + lang + " Full Bible is complete: 1 VP to the Protestant, and 6 Reformation attempts in the "
                             + lang + " language zone with +1 on every Protestant die (18)."));
      c = c.append(Engine.set("BibleVP", String.valueOf(Engine.intProp("BibleVP", 0) + 1)));
      c = c.append(Engine.set("Attempts", "Reformation|" + lang + "|6|plus1"));
    }
    return c;
  }

  /** Tetzel's bonus: 1 CP to St Peter's with Burn Books (18.2). */
  static Command stPetersFree() { return stPeters(); }

  /** St Peter's (18): 1 CP a space; the fifth resets the CP marker and adds 1 VP, at most 5 VP a game. */
  static Command stPeters() {
    int cp = Engine.intProp("StPetersCP", 0) + 1, vp = Engine.intProp("StPetersVP", 0);
    String note = "";
    if (cp >= 5) {
      if (vp < 5) { vp++; note = "St Peter's complete: 1 VP (" + vp + " in all; 18)."; }
      else note = "St Peter's: the Papacy already has its 5 VP (18).";
      cp = 0;
    }
    Command c = Engine.set("StPetersCP", String.valueOf(cp)).append(Engine.set("StPetersVP", String.valueOf(vp)));
    c = c.append(track("St. Peter's CP", "Papacy St Peter's: " + cp + " SPCP"));
    c = c.append(track("St. Peter's VP", "Papacy St Peter's: " + vp + " SPVP"));
    return c.append(Setup.say(note.isEmpty() ? "St Peter's: " + cp + " of 5 (18)." : note));   // short lines (Fable review L14)
  }

  /** Found Jesuit university (18): after Society of Jesus; a Catholic space with none yet. */
  static String jesuitBlock(String space) {
    if (!"true".equals(Engine.prop("SocietyOfJesus"))) return "Jesuit universities are founded only after the Society of Jesus is played (18).";
    final Data.Space s = Data.SPACES.get(space);
    if (s == null) return "Name the space for the Jesuit university.";
    if (Religion.protestant(s)) return space + " is Protestant: a Jesuit university goes in a Catholic space (18).";
    if (Religion.jesuit(s)) return space + " already has a Jesuit university (18).";
    return "";
  }

  static Command jesuit(String space) {
    final Data.Space s = Data.SPACES.get(space);
    final GamePiece u = Religion.clone("Jesuit University");
    Command c = Setup.say("The Papacy founds a Jesuit university in " + space + " (18).");
    if (u != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(u, new Point(s.x, s.y)));
    return c;
  }

  static boolean onMap(String prefix) {
    for (GamePiece p : Engine.pieces(Engine.map(Religion.EUROPE))) if (Engine.name(p).startsWith(prefix)) return true;
    return false;
  }

  /** Moves a track marker on the power cards to the named place, taking a fresh one if it isn't out yet. */
  static Command track(String marker, String region) {
    final Map m = Engine.map("Power Cards");
    final int[] at = Setup.region("Power Cards", region);
    if (m == null || at == null) return new NullCommand();
    GamePiece p = null;
    for (GamePiece q : Engine.pieces(m)) if (marker.equals(Engine.name(q))) p = q;
    if (p == null) p = Religion.clone(marker);
    if (p == null) return new NullCommand();
    return m.placeOrMerge(p, new Point(at[0], at[1]));
  }

  /** At the end of an impulse: the card's unspent CP are lost (11). */
  static Command endOfImpulse() {
    Command c = new NullCommand();
    if (cp() > 0) c = c.append(Setup.say(cp() + " CP unspent and lost (11)."));
    c = c.append(Counters.tidy());   // the stacks made up with the fewest counters (5.2)
    return c.append(Engine.set("Played", "")).append(Engine.set("CP", "0")).append(Bonus.newImpulse()).append(Land.newImpulse())
            .append(Engine.set("NavalBeaten", "")).append(Engine.set("BuildOnly", "")).append(Engine.set("OnlyCard", ""));
  }
}
