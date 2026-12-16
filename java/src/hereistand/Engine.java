// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.build.module.PlayerRoster;
import VASSAL.build.module.map.DrawPile;
import VASSAL.build.module.properties.MutableProperty;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.BasicPiece;
import VASSAL.counters.Deck;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Stack;

import java.awt.Point;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * The turn engine (rule 7 and the sequence of play, PAC-2): phases in order, the Card Draw Phase done for the players
 * (6.2), impulses in order with passing checked (11), base VP from the power cards (4, 22). All state is in global
 * properties (Turn, Phase, Impulse, Passes, Ruler &lt;power&gt;, Mode), so it is saved with the game and sent to the
 * other players, and every step is logged. Players and bots act through {@link #act}.
 * Enforced mode refuses an action the rules forbid and says why; Free mode lets it through and logs a rules check.
 */
final class Engine {
  private Engine() { }

  static final List<String> PHASES = List.of("Start", "Luther", "Card Draw", "Diplomacy", "Diet of Worms",
                                             "Spring Deployment", "Action", "Winter", "New World", "Victory", "Over");
  static final java.util.Map<String, String> PHASE_NAME = new LinkedHashMap<>();
  static {
    PHASE_NAME.put("Start", "Set-up");
    PHASE_NAME.put("Luther", "Luther's 95 Theses Phase (18.1)");
    PHASE_NAME.put("Card Draw", "Card Draw Phase (6.2)");
    PHASE_NAME.put("Diplomacy", "Diplomacy Phase (9)");
    PHASE_NAME.put("Diet of Worms", "Diet of Worms Phase (18.1)");
    PHASE_NAME.put("Spring Deployment", "Spring Deployment Phase (10)");
    PHASE_NAME.put("Action", "Action Phase (11)");
    PHASE_NAME.put("Winter", "Winter Phase (19)");
    PHASE_NAME.put("New World", "New World Phase (20)");
    PHASE_NAME.put("Victory", "Victory Determination Phase (23)");
    PHASE_NAME.put("Over", "Game over");
  }

  /** The last refusal, for the guide and the tests ("" when the last action went through). */
  static String refused = "";

  // ------------------------------------------------------------------ state

  static String prop(String name) {
    final MutableProperty p = GameModule.getGameModule().getMutableProperty(name);
    return p == null || p.getPropertyValue() == null ? "" : p.getPropertyValue();
  }

  static int intProp(String name, int dflt) {
    try { return Integer.parseInt(prop(name).trim()); } catch (NumberFormatException e) { return dflt; }
  }

  static Command set(String name, String value) {
    final MutableProperty p = GameModule.getGameModule().getMutableProperty(name);
    if (p == null || value.equals(p.getPropertyValue())) return new NullCommand();
    return p.setPropertyValue(value);
  }

  static boolean twoPlayer() { return "TwoPlayer".equals(prop("ScenarioKey")); }
  static boolean enforced() { return !"Free".equals(prop("Mode")); }
  static int turn() { return intProp("Turn", 1); }
  static String phase() { return prop("Phase").isEmpty() ? "Start" : prop("Phase"); }

  /** The powers that take impulses, in order (11; Two-Player Variant: only the Papacy and the Protestant). */
  static List<String> players() {
    return twoPlayer() ? List.of("Papacy", "Protestant") : Data.MAJORS;
  }

  static Data.Ruler ruler(String power) {
    final Data.Ruler r = Data.RULERS.get(prop("Ruler " + power));
    return r != null ? r : new Data.Ruler(new String[] {"R", "?", power, "0", "0"});
  }

  // ------------------------------------------------------------------ the board, read

  private static final java.util.Map<String, Map> MAPS = new java.util.HashMap<>();

  /** A map by name, remembered (the module's maps live as long as the module; a missing one is looked up again). */
  static Map map(String name) {
    final Map m = MAPS.get(name);
    if (m != null && Map.getMapList().contains(m)) return m;
    final Map f = Setup.findMap(name);
    if (f != null) MAPS.put(name, f); else MAPS.remove(name);
    return f;
  }

  static List<GamePiece> pieces(Map m) {
    final List<GamePiece> out = new ArrayList<>();
    if (m == null) return out;
    for (GamePiece p : m.getPieces()) {
      if (p instanceof Stack) out.addAll(((Stack) p).asList()); else out.add(p);
    }
    return out;
  }

  /** Turns a two-sided piece over for the rules code, without the piece's own "flips" report: the code logs the
   *  step in its own words (Mark's test report, 2026-12-10: "Ottoman flips X to X" for every flip, by any power). */
  static Command flip(GamePiece p) {
    // the side layer turned directly: a key press would fire the piece's report trait, which shows "Ottoman flips X"
    // on this computer at once whatever quiet() strips from the command (Mark's game, 2026-12-11: "Ottoman flips
    // England control to England control (Protestant)" for each Protestant win)
    final GamePiece outer = VASSAL.counters.Decorator.getOutermost(p);
    for (GamePiece g = outer; g instanceof VASSAL.counters.Decorator; g = ((VASSAL.counters.Decorator) g).getInner()) {
      if (!(g instanceof VASSAL.counters.Embellishment) || !"Side".equals(((VASSAL.counters.Embellishment) g).getLayerName())) continue;
      try {
        final java.lang.reflect.Field nf = VASSAL.counters.Embellishment.class.getDeclaredField("nValues");
        nf.setAccessible(true);
        final int n = nf.getInt(g);
        if (n < 2) break;
        final VASSAL.command.ChangeTracker t = new VASSAL.command.ChangeTracker(outer);
        final VASSAL.counters.Embellishment e = (VASSAL.counters.Embellishment) g;
        e.setValue((e.getValue() + 1) % n);
        return t.getChangeCommand();
      }
      catch (ReflectiveOperationException | RuntimeException x) { break; }
    }
    return quiet(p.keyEvent(javax.swing.KeyStroke.getKeyStroke('F', java.awt.event.InputEvent.CTRL_DOWN_MASK)));
  }

  private static Command quiet(Command x) {
    if (x == null) return new NullCommand();
    if (x instanceof VASSAL.build.module.Chatter.DisplayText) return new NullCommand();
    final Command[] subs = x.getSubCommands();
    x.stripSubCommands();
    Command out = x;
    for (Command sub : subs) out = out.append(quiet(sub));
    return out;
  }

  static String name(GamePiece p) { return String.valueOf(p.getProperty(BasicPiece.BASIC_NAME)); }

  static List<GamePiece> hand(String power) { return Cards.hand(power); }

  static int cardNumber(GamePiece p) {
    try { return Integer.parseInt(String.valueOf(p.getProperty("Number"))); } catch (NumberFormatException e) { return -1; }
  }

  /** The power with political control of a space (2.4): the control marker there, else its home power. */
  static String control(Data.Space s) {
    String indep = null;
    for (GamePiece p : Religion.at(s)) {
      final String n = name(p);
      String c = null;
      if (n.endsWith(" key control")) c = n.substring(0, n.length() - " key control".length());
      else if (n.endsWith(" control")) c = n.substring(0, n.length() - " control".length());
      if (c == null) continue;
      // an independent marker on a minor power's home space only shows its religion (Religion.flip, 18.3 note): the
      // minor still controls it (Mark, 2026-12-11: Venice treated as an enemy of the Ottoman; the Fable review). A major
      // power's marker beside it, such as the ally's after an activation (22.2 steps 3, 4), wins whatever the stacking order.
      if ("Independent".equals(c)) { if (indep == null) indep = Minor.MINORS.contains(s.home) ? s.home : c; continue; }
      return c;
    }
    return indep != null ? indep : s.home;
  }

  /** Key boxes covered on a power card (4, 6.2): every square marker not on the map is on the card, so the
   *  uncovered boxes are the keys the power controls (a minor ally's keys included, 22.3), less one for each of those
   *  keys in unrest (12.4). Counted from the map, so the card can never drift; syncKeys keeps the card's markers in step. */
  static int covered(String power) {
    final int boxes = Data.BOXES.getOrDefault(power, List.of()).size();
    final int[] k = keys(power);
    return Math.min(boxes, Math.max(0, boxes - k[0]) + Math.min(k[1], k[0]));
  }

  /** Keys the power controls on the map, and how many of them are in unrest (4, 12.4). */
  static int[] keys(String power) {
    int n = 0, u = 0;
    for (Data.Space s : Data.SPACES.values()) {
      if (!s.key() || !power.equals(control(s))) continue;
      if ("Algiers".equals(s.name) && !Rulers.barbary()) continue;   // out of play until Barbary Pirates (21.1)
      n++;
      if (Religion.unrest(s)) u++;
    }
    return new int[] {n, u};
  }

  /** The power cards' square markers and Unrest markers moved to match the map (4 rules 1 and 2; 12.4): the boxes
   *  from the right are covered by the markers not on the map, then by one Unrest marker for each key in unrest. */
  static Command syncKeys() {
    Command c = new NullCommand();
    // a major power's home key it holds carries its square marker (2.4 rule 1); restores ones left bare (older saves)
    final Map eu = map(Religion.EUROPE);
    if (eu != null) for (Data.Space s : Data.SPACES.values()) {
      if (!s.key() || !Land.ownKey(s.home, s) || !s.home.equals(control(s)) || Religion.controlMarker(s) != null) continue;
      final GamePiece g = Religion.clone(s.home + " key control");
      if (g != null) c = c.append(eu.placeOrMerge(g, new Point(s.x, s.y)));
    }
    final Map m = map("Power Cards");
    if (m == null) return c;
    for (java.util.Map.Entry<String, List<Data.Box>> e : Data.BOXES.entrySet()) {
      final String pw = e.getKey();
      final List<Data.Box> boxes = e.getValue();
      final int[] k = keys(pw);
      final int wantK = Math.max(0, boxes.size() - k[0]), wantU = Math.min(k[1], boxes.size() - wantK);
      final List<GamePiece> haveK = new ArrayList<>(), haveU = new ArrayList<>();
      for (GamePiece p : pieces(m)) {
        final boolean onBox = boxes.stream().anyMatch(b -> Math.abs(p.getPosition().x - b.x) <= 45 && Math.abs(p.getPosition().y - b.y) <= 45);
        if (!onBox) continue;
        if ((pw + " key control").equals(name(p))) haveK.add(p);
        else if ("Unrest".equals(name(p))) haveU.add(p);
      }
      if (haveK.size() == wantK && haveU.size() == wantU) continue;
      for (GamePiece p : haveK) { final Command r = new RemovePiece(p); r.execute(); c = c.append(r); }
      for (GamePiece p : haveU) { final Command r = new RemovePiece(p); r.execute(); c = c.append(r); }
      for (int i = 0; i < wantK + wantU; i++) {
        final Data.Box b = boxes.get(boxes.size() - 1 - i);
        final GamePiece g = Religion.clone(i < wantK ? pw + " key control" : "Unrest");
        if (g != null) c = c.append(m.placeOrMerge(g, new Point(b.x, b.y)));
      }
    }
    return c;
  }

  /** The last uncovered key box (6.2), or null if all are covered. */
  static Data.Box lastUncovered(String power) {
    final List<Data.Box> boxes = Data.BOXES.get(power);
    if (boxes == null) return null;
    final int open = boxes.size() - covered(power);
    if (open <= 0) return null;
    // The last box is Auto Win (23.1), printed with no cards and no VP: an open Auto Win box keeps the values of the
    // box before it, it doesn't drop the power to 0 VP and 1 card (trial seed 4: "France 21 to 1").
    final int i = Math.min(open, boxes.size()) - 1;
    final Data.Box b = boxes.get(i);
    return i > 0 && i == boxes.size() - 1 && b.vp == 0 && b.cards == 0 ? boxes.get(i - 1) : b;
  }

  static int electorates(String power) {
    int n = 0;
    for (String e : Data.ELECTORATES) {
      final Data.Space s = Data.SPACES.get(e);
      if (s != null && power.equals(control(s))) n++;
    }
    return n;
  }

  /** Cards dealt to a power this turn and why (6.2): base from the power card, the ruler's bonus, -1 Card markers. */
  static int deal(String power, StringBuilder why) {
    int base;
    if ("Protestant".equals(power)) {
      final int e = electorates("Protestant");
      base = e >= 4 ? 5 : 4;
      why.append(base).append(" (").append(e).append(" electorates)");
    }
    else {
      final Data.Box b = lastUncovered(power);
      base = b == null ? 1 : Math.max(1, b.cards);
      why.append(base).append(b == null ? " (every key box covered)" : " (keys)");
    }
    final Data.Ruler r = ruler(power);
    int n = base;
    if (r.bonus > 0) { n += r.bonus; why.append(" + ").append(r.bonus).append(" (").append(r.name).append(")"); }
    int minus = 0;
    for (GamePiece p : pieces(map("Power Cards"))) {
      if ("-1 Card".equals(name(p)) && near(p, power)) minus++;
    }
    for (String f : prop("Fuggers").split(",")) if (power.equals(f)) minus++;   // Fuggers (79): 1 card less next turn
    if (minus > 0) { n -= minus; why.append(" - ").append(minus).append(" (-1 Card)"); }
    if (scenarioExtra(power)) { n++; why.append(" + 1 (scenario)"); }
    return Math.max(0, n);
  }

  /** Is the piece on this power's card? (nearest power card by its key boxes) */
  static boolean near(GamePiece p, String power) {
    String best = null;
    double bd = Double.MAX_VALUE;
    for (java.util.Map.Entry<String, List<Data.Box>> e : Data.BOXES.entrySet()) {
      for (Data.Box b : e.getValue()) {
        final double d = p.getPosition().distance(b.x, b.y);
        if (d < bd) { bd = d; best = e.getKey(); }
      }
    }
    return power.equals(best);
  }

  /** 1532 set-up: England and France get 1 extra card on Turn 4; Tournament: all six do (Scenario Book). */
  static boolean scenarioExtra(String power) {
    if (turn() != 4) return false;
    final String k = prop("ScenarioKey");
    if ("Tournament".equals(k)) return true;
    return "1532".equals(k) && ("England".equals(power) || "France".equals(power));
  }

  /** Base VP from keys (power card, 22.?): the last uncovered box's VP; Protestant: 2 per Protestant electorate. */
  static int baseVP(String power) {
    if ("Protestant".equals(power)) return 2 * electorates("Protestant");
    final Data.Box b = lastUncovered(power);
    return b == null ? 0 : b.vp;
  }

  // ------------------------------------------------------------------ actions

  /** Who may act now: the power whose impulse it is, or anyone outside the Action Phase. */
  /** The power a bot is choosing for, while it looks at the Guide's choices and acts (Bot.step); null otherwise. */
  static String botSide = null;

  /** Tests only: the side this computer's player holds, in place of Vassal's roster (a game against bots, Check). */
  static String sideOverride = null;

  static String mySide() {
    if (botSide != null) return botSide;
    if (sideOverride != null) return sideOverride;
    final String s = PlayerRoster.getMySide();
    return s == null ? "" : s;
  }

  /** While an announced action is carried out after the Response window, the power that announced it acts, whoever
   *  let it go on (Response.carryOn). */
  static String actingFor = null;

  /** While true, a bot's power is not this player's to act for: the "Your choice" window and the map menus offer a
   *  person only their own steps (the Turn menu still lets them step in for a bot). */
  static boolean personView;

  /** Whether the person at this computer may act for this power from the map and the "Your choice" window (no bot's power). */
  static boolean mine(String power) {
    final boolean was = personView;
    personView = true;
    try { return mayAct(power); }
    finally { personView = was; }
  }

  /** Sides for one player holding two powers (Scenario Book, Games with 3 to 5 players). */
  static final java.util.Map<String, List<String>> COMBINED = java.util.Map.of(
    "Ottoman and France", List.of("Ottoman", "France"), "Hapsburg and Papacy", List.of("Hapsburg", "Papacy"),
    "England and Protestant", List.of("England", "Protestant"));

  /** The powers a side holds: two for a combined side, else the side itself. */
  static List<String> powersOf(String side) {
    if (side == null || side.isEmpty()) return List.of();
    return COMBINED.getOrDefault(side, List.of(side));
  }

  /** The powers this computer's player holds. */
  static List<String> myPowers() { return powersOf(mySide()); }

  /** Tests only: combined sides held, in place of Vassal's roster. */
  static java.util.Set<String> combinedOverride = null;

  /** Do one player's two powers a and b sit together (a combined side someone holds)? Scenario Book, Controlling 2
   *  Powers: no war between them, no card draws or mercenaries given between them, no space yielded (bar a home
   *  space returned), no piracy against the other. */
  static boolean samePlayer(String a, String b) {
    if (a == null || b == null || a.equals(b)) return false;
    for (java.util.Map.Entry<String, List<String>> e : COMBINED.entrySet()) {
      if (e.getValue().contains(a) && e.getValue().contains(b) && held(e.getKey())) return true;
    }
    return false;
  }

  private static boolean held(String side) {
    if (combinedOverride != null) return combinedOverride.contains(side);
    // a seat of the game's player count holds both powers, whoever sits there: a person or the bots (Scenario Book)
    if (Setup.seats(intProp("Players", 0)).contains(side)) return true;
    final GameModule gm = GameModule.getGameModule();
    final PlayerRoster r = gm == null ? null : gm.getPlayerRoster();
    if (r == null) return false;
    for (PlayerRoster.PlayerInfo i : r.getPlayers()) if (side.equals(i.getSide())) return true;
    return false;
  }

  static boolean mayAct(String power) {
    if (power != null && power.equals(actingFor)) return true;
    final String me = mySide();
    // Two-Player 11: the Papacy or the Protestant answers for a power at war with the other
    return me.isEmpty() || "Solitaire".equals(me) || powersOf(me).contains(power) || (botSide == null && !personView && Bot.plays(power))
        || (twoPlayer() && Land.controls(me, power));
  }

  /**
   * The one entry point for players, bots and tests. Actions: "next" (finish this phase, go to the next),
   * "pass" (the impulse power passes), "done" (the impulse power ends its impulse), "mode" Free|Enforced.
   * Returns the Command to send (already executed here), or a NullCommand with {@link #refused} set.
   */
  static Command act(String action, String... args) {
    Data.load();
    refused = "";
    rolled = false;
    lastAction = action;
    lastArgs = args == null ? new String[0] : args.clone();
    lastActor = botSide;
    diceCmd = new NullCommand();
    diceNotes.clear();
    // a formation named by unit counts ("@from|leaders|type:n"): the counters are broken down first, and put back as they
    // were if the step is refused (Land.resolve; Mark, 2026-12-10: "break the units down!!!")
    Command split = new NullCommand();
    for (int i = 0; i < args.length; i++) {
      if (args[i] == null || !args[i].startsWith("@")) continue;
      final Command[] x = new Command[1];
      final String ids = Land.resolve(args[i], x);
      split = split.append(x[0]);
      if (ids == null) { undo(split); return refuse("The counter mix can't make up that many units here (5.2)."); }
      args = args.clone();
      args[i] = ids;
    }
    Command c = act0(action, args);
    if (!refused.isEmpty()) undo(split);
    else c = split.append(c);
    if (!diceNotes.isEmpty() && refused.isEmpty()) c = c.append(Setup.say("Dice: " + String.join("; ", diceNotes) + "."));
    c = diceCmd.append(c);   // Fair Play rolls go with the step, ahead of its own commands (vbase.fair)
    diceCmd = new NullCommand();
    diceNotes.clear();
    if (refused.isEmpty()) c = c.append(Religion.noTargets()).append(syncKeys()).append(WorldEvents.raidCheck()).append(Religion.electorates()).append(Pool.sync()).append(VP.sync()).append(VP.turnMarker());
    // 23.1: a Religious Victory ends the game at once in the Action Phase
    return refused.isEmpty() && "Action".equals(phase()) ? c.append(VP.religiousVictory()).append(VP.militaryVictory()) : c;
  }

  /** Takes back commands already executed here and never sent. */
  private static void undo(Command c) {
    final Command u = c == null ? null : c.getUndoCommand();
    if (u != null) u.execute();
  }

  /** Actions open while an announced action waits for a Response card: nothing else goes on until it is answered. */
  private static final java.util.Set<String> WHILE_MINORWAR = java.util.Set.of("minorwar", "mode", "bots");
  private static final java.util.Set<String> WHILE_JANISSARIES = java.util.Set.of("janissaries", "mode", "bots");
  private static final java.util.Set<String> WHILE_ROWERS = java.util.Set.of("rowers", "mode", "bots");
  private static final java.util.Set<String> WHILE_PIRACY = java.util.Set.of("piracy", "mode", "bots");
  private static final java.util.Set<String> WHILE_INTERVENE = java.util.Set.of("intervene", "mode", "bots");
  private static final java.util.Set<String> WHILE_RESPOND = java.util.Set.of("respond", "next", "mode", "bots");

  private static Command act0(String action, String... args) {
    if (enforced() && Response.window() != null && !WHILE_RESPOND.contains(action)) return refuse("A Response card may answer first.");
    if (enforced() && Land.pending() != null && "losses".equals(Land.pending()[0]) && !java.util.Set.of("loss", "mode", "bots").contains(action))
      return refuse(Data.The(Land.pending()[1]) + " first chooses its losses in " + Land.pending()[2] + " (14 step 9).");
    if (Debate.waiting() != null && !java.util.Set.of("debatesub", "mode", "bots").contains(action)) return refuse("The Protestant first decides whether to change its debater (card 7; Bullinger).");
    if (Combat.garrisonPending() != null && !java.util.Set.of("garrison", "mode", "bots").contains(action))
      return refuse("A relief battle waits for " + Data.the(Combat.garrisonPending()[1]) + " to decide about its garrison (15.2).");
    if (Combat.janissaryPending() != null && !WHILE_JANISSARIES.contains(action)) return refuse("A battle waits for the Ottoman to decide on Janissaries (card 1).");
    if (Combat.rowersPending() != null && !WHILE_ROWERS.contains(action))
      return refuse("A naval combat waits for " + Data.the(Combat.rowersPending()[7]) + " to decide on Professional Rowers (card 34).");
    if (Naval.rollPending() != null && !WHILE_ROWERS.contains(action))
      return refuse("A naval roll waits for " + Data.the(Naval.rollPending()[5]) + " to decide on Professional Rowers (card 34).");
    if (enforced() && Piracy.pending() != null && !WHILE_PIRACY.contains(action))
      return refuse(Data.The(Piracy.pending()[0]) + " first chooses what the piracy hits cost (16.4).");
    if (enforced() && !prop("MinorWar").isEmpty() && !WHILE_MINORWAR.contains(action))
      return refuse(Data.The(prop("MinorWar").split("\\|")[2].split(",")[0]) + " first decides on war after the activation (22.2 step 2).");
    if (enforced() && !prop("Intervene").isEmpty() && !"Diplomacy".equals(phase()) && !WHILE_INTERVENE.contains(action))
      return refuse("France decides first whether to intervene for Scotland (card 3; 9.6).");
    if (enforced() && "true".equals(prop("BuildOnly")) && java.util.Set.of("move", "transport", "naval").contains(action)) {
      // Foreign Recruits (card 76): "Spend 4 CP on building new military units" (Mark, 2026-12-11: other actions were allowed)
      return refuse("Foreign Recruits CP are spent only on building military units (card 76).");
    }
    switch (action) {
      case "next": return next();
      case "pass": return pass();
      case "done": return endImpulse();
      case "theses": return Religion.theses();
      case "cp": return args.length == 0 ? refuse("Name the card.") : Actions.playForCP(args[0]);
      case "newworld": return NewWorld.act(args);
      case "janissaries": return Combat.janissaryAct(args);
      case "garrison": return Combat.garrisonAct(args);
      case "rowers": return Naval.rollPending() != null ? Naval.rowersRollAct(args) : Combat.rowersAct(args);
      case "piracy": return Piracy.act(args);
      case "minorwar": return Minor.minorWar(args);
      case "sixwives": return args.length == 0 ? refuse("Name France, Hapsburg or Scotland.") : Actions.sixWivesWar(args[0]);
      case "event": return args.length == 0 ? refuse("Name the card.") : Actions.playEvent(args[0]);
      case "spend": return args.length == 0 ? refuse("Name the action.") : Actions.spend(args[0], args.length > 1 ? args[1] : "");
      case "bonus": return args.length == 0 ? refuse("Name the debater.") : Bonus.use(args[0]);
      case "move": return args.length < 2 ? refuse("Name the spaces.") : Land.move(args[0], args[1], args.length > 2 ? args[2] : "all");
      case "intercept": return Land.intercept(args.length > 0 ? args[0] : "none", rng());
      case "avoid": return Land.respond("avoid", args.length > 0 ? args[0] : "", rng());
      case "withdraw": return Land.respond("withdraw", "", rng());
      case "fight": return Land.respond("fight", "", rng());
      case "retreat": return args.length == 0 ? refuse("Name the space.") : Land.retreat(args[0], args.length > 1 ? args[1] : null);
      case "loss": return args.length == 0 ? refuse("Name the kind of unit, or cheapest.") : Land.loss(args[0]);
      case "transport": return args.length < 3 ? refuse("Name the port, the sea zones and the destination.")
                               : Land.transport(args[0], args[1], args[2], args.length > 3 ? args[3] : "all");
      case "respond": return Response.act(args);
      case "halley": return Response.halley(args);
      case "artillery": return Land.artillery(args.length > 0 ? args[0] : "pass", rng());
      case "combat": return Combat.act(args);
      case "naval": return Naval.act(args, rng());
      case "dstep": return DiploEvents.act(args, rng());
      case "estep": return Events.act(args, rng());
      case "raid": return WorldEvents.raidAct(args);
      case "debatesub": return Debate.substitute(args);
      case "peace": return Peace.act(args);
      case "invade": return Diplo.invadeAct(args);
      case "diplo": return args.length == 0 ? refuse("Name the card.") : Diplo.play(args[0], rng());
      case "wormsresolve": return Worms.resolveOpened();
      case "worms": return args.length < 2 ? refuse("Name the power and the card.") : Worms.commit(args[0], args[1]);
      case "flip": return args.length == 0 ? refuse("Name the space.") : Religion.flipChosen(args[0]);
      case "attempt": return args.length == 0 ? refuse("Name the target space.") : Religion.attempt(args[0], rng());
      case "mode": return set("Mode", args.length > 0 ? args[0] : "Enforced")
                     .append(Setup.say((args.length > 0 && "Free".equals(args[0]) ? "Free play: the rules are no longer checked"
                                       : "Rules enforced again") + " (" + who() + ")."));
      case "deploy": return Spring.deploy(args);
      case "winter": return Winter.act(args);
      case "bots": return Bot.choose(args.length > 0 ? args[0] : "");
      case "dseg": return Segments.done();
      case "talksdone": return Talks.done();
      case "sue": return Sue.act(args);
      case "draft": return Deals.draftAct(args);
      case "propose": return Deals.propose();
      case "confirm": return Deals.answer(true, args);
      case "decline": return Deals.answer(false, args);
      case "ransom": return Segments.ransom(args);
      case "unexcommunicate": return Segments.unexcommunicate();
      case "dow": return Segments.dow(args);
      case "intervene": return Segments.intervene(args);
      case "dowpay": return Segments.pay(args);
      default: return refuse("Unknown action " + action);
    }
  }

  /** The dice: Vassal's own random numbers, or a seeded one for the tests. */
  static java.util.Random seeded;

  /** The last act's action and the bot that made it (null: a person), for Undo (Steps). */
  static String lastAction = "";
  /** The arguments of the last act (Steps: a "no" answer is told from a choice). */
  static String[] lastArgs = new String[0];
  static String lastActor;

  /** Whether the current act has rolled dice or drawn at random (Undo's limit: Steps). */
  static boolean rolled;

  /** The dice, flagging {@link #rolled} when any number is drawn (the same sequence as the source's own). In play
   *  (not seeded), dice rolled through {@link Religion#roll} come from Fair Play (core-rules "Fair Play dice"); the
   *  random picks (a card at random, an explorer) stay on this computer. */
  static java.util.Random rng() {
    if (seeded != null) {
      final java.util.Random r = seeded;
      return new java.util.Random() {
        @Override protected int next(int bits) { rolled = true; return r.nextInt() >>> (32 - bits); }
      };
    }
    return new LiveRng();
  }

  /** The RNG of a game in play: its dice go to Fair Play. */
  static final class LiveRng extends java.util.Random {
    /** A pick at random among n (a card, an explorer): a Fair Play roll of one n-sided die (core-rules). */
    @Override public int nextInt(int bound) {
      if (bound <= 1) return 0;
      return fairRoll("a pick at random among " + bound + " (" + lastAction + ")", 1, bound)[0] - 1;
    }
    @Override protected int next(int bits) { rolled = true; return GameModule.getGameModule().getRNG().nextInt() >>> (32 - bits); }
  }

  /** The Fair Play rolls of the current act: their commands go ahead of the act's own, their notes in the log. */
  static Command diceCmd = new NullCommand();
  static final List<String> diceNotes = new ArrayList<>();

  /** n dice for this description (public text: what is rolled for, and the turn), from Fair Play. */
  static int[] fairDice(String what, int n) { return fairRoll(what, n, 6); }

  static int[] fairRoll(String what, int n, int sides) {
    rolled = true;
    final vbase.fair.FairPlay.Roll r = vbase.fair.FairPlay.roll("Here I Stand, turn " + turn() + ": " + what, n, sides);
    diceCmd = diceCmd.append(r.command);
    if (!r.note.isEmpty()) diceNotes.add(r.note);
    return r.faces.clone();
  }

  static String who() {
    final String s = mySide();
    if (!s.isEmpty()) return s;
    // never GameModule.getUserId(): that is the player's Vassal password (vassal-base docs/discord.md)
    final Object n = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME);
    return n == null || n.toString().isBlank() ? "a player with no side" : n.toString();
  }

  static Command refuse(String why) {
    refused = why;
    return new NullCommand();
  }

  /** Why the phase can't end now (the first thing still to do), or "" when it can. No side effects: the Turn menu
   *  asks it to show "Finish this phase" plain with the reason, or bold at the top when nothing is pending. */
  static String nextBlock() {
    final String ph = phase();
    if ("Over".equals(ph)) return "The game is over.";
    if ("Start".equals(ph) && prop("ScenarioKey").isEmpty() && enforced()) return "No scenario is set up: start one from File, New Game.";
    if ("Action".equals(ph) && enforced() && intProp("Passes", 0) < players().size()) {
      return ("The Action Phase goes on until every power has passed in consecutive impulses (11): "
                    + prop("Impulse") + " to play.");
    }
    if ("Luther".equals(ph) && enforced() && !"true".equals(prop("ThesesPlayed"))) {
      return ("The Protestant plays Luther's 95 Theses first (18.1).");
    }
    if (Segments.on() && !Segments.seg().isEmpty()) return (Segments.TITLE.get(Segments.seg()) + ": " + Segments.turnOf() + " to finish first (9).");
    if (Combat.window() != null) return ("A battle waits for Combat cards first (14, 15, 16).");
    if (Combat.janissaryPending() != null) return ("A battle waits for the Ottoman to decide on Janissaries (card 1).");
    if (Combat.garrisonPending() != null) return ("A relief battle waits for the garrison decision (15.2).");
    if (Combat.rowersPending() != null || Naval.rollPending() != null) return ("A naval combat or roll waits for Professional Rowers first (card 34).");
    if (Response.window() != null) return ("A Response card may answer first.");
    if (!prop("Artillery").isEmpty()) return ("An assault waits for Siege Artillery first (15.1).");
    if (enforced() && DiploEvents.step() != null) return (DiploEvents.title() + ": choose first (Two-Player 9).");
    if (Events.step() != null) return (Events.title() + ": choose first.");
    if (NewWorld.choice() != null) return (Data.The(NewWorld.choice()[0]) + " chooses what " + NewWorld.choice()[1] + " does first (20.2).");
    if (enforced() && Peace.pending() != null) return ("Finish the peace under way first (Two-Player 9).");
    if (enforced() && Diplo.invasion() != null) {
      return (Data.The(Diplo.invasion()[2]) + " places the invasion force first (" + Diplo.invasion()[8] + ").");
    }
    if (Diplo.due() && enforced() && !Diplo.next().isEmpty()) {
      return (Data.The(Diplo.next()) + " plays a Diplomatic card first (Two-Player 9).");
    }
    if ("Diet of Worms".equals(ph) && enforced() && !"true".equals(prop("WormsDone"))) {
      final List<String> wait = new ArrayList<>();
      for (String pw : Worms.POWERS) if (Worms.chosen(pw).isEmpty()) wait.add(pw);
      return ("The Diet of Worms waits for a card from: " + String.join(", ", wait) + " (18.1).");
    }
    if (enforced() && !prop("Attempts").isEmpty()) {
      final String[] p = Religion.pending();
      return ("Flip".equals(p[0]) ? "Flip the " + p[2] + " space" + ("1".equals(p[2]) ? "" : "s") + " won first (" + (p.length > 4 ? "18.5" : "18.1") + ")."
                    : "Make the " + p[2] + " " + p[0] + " attempts first (18).");
    }
    return "";
  }

  private static Command next() {
    final String ph = phase();
    final String block = nextBlock();
    if (!block.isEmpty()) return refuse(block);
    Command c = new NullCommand();
    if ("Winter".equals(ph) && !"all".equals(prop("WinterDone"))) {
      // the phase ends before every power chose: the rest go home by the rules, then 19.4 to 19.8 (19.3)
      if (!Winter.next().isEmpty()) c = c.append(Setup.say("Winter: the land units not yet home go home by the rules (19.3)."));
      c = c.append(Winter.finishAll()).append(Winter.rest());
    }
    if ("Action".equals(ph) && !enforced() && intProp("Passes", 0) < players().size()) {
      c = c.append(Setup.say("Rules check (11): the Action Phase ended before every power passed (Free play)."));
    }
    String nx;
    int t = turn();
    if ("Victory".equals(ph)) {
      c = c.append(victory());
      if ("Over".equals(phase())) return c;
      if (t >= intProp("LastTurn", 9)) {
        c = c.append(set("Phase", "Over"));
        return c.append(Setup.say("End of the last turn: the power with the most VP wins (23).")).append(Luck.report("at the end of the game"));
      }
      t++;
      c = c.append(set("Turn", String.valueOf(t)));
      nx = "Card Draw";
    }
    else {
      nx = PHASES.get(PHASES.indexOf(ph) + 1);
      // Luther's 95 Theses and the Diet of Worms only on Turn 1 (7)
      while (t != 1 && ("Luther".equals(nx) || "Diet of Worms".equals(nx))) nx = PHASES.get(PHASES.indexOf(nx) + 1);
      if (twoPlayer() && "New World".equals(nx)) nx = "Victory";   // Two-Player Variant sequence (PAC-2): no New World Phase
    }
    c = c.append(set("Phase", nx));
    c = c.append(set("Targeted", ""));   // 18.3, 18.4: once per impulse; each phase starts afresh
    c = c.append(Setup.say("Turn " + t + ": " + PHASE_NAME.get(nx) + "."));
    switch (nx) {
      case "Luther": c = c.append(Setup.say("The Protestant's turn to play Luther's 95 Theses (card 8).")); break;
      case "Card Draw":
        // effects "for the rest of the turn" end: Printing Press, Augsburg Confession (6.1); Calvin Expelled ends (card 45)
        c = c.append(set("ViennaFrozen", "")).append(set("Deployed", "")).append(set("WinterDone", "")).append(set("WinterLeft", "")).append(set("SpringPrep", "")).append(set("NoProtestantDebates", "")).append(set("PrintingPress", "")).append(set("Augsburg", ""))
             .append(set("PlayedThisTurn", "")).append(set("DivorceGranted", "")).append(set("Flirt", "")).append(Events.returnOffMap()).append(Diplo.addLaterCards()).append(cardDraw())
             .append(set("Fuggers", "")).append(set("Julia", "")).append(set("SkipImpulse", ""))   // Halley's Comet: a skip not used this turn lapses (card review S3).append(WarEvents.returnLeaders())
             .append(Rulers.removeNamed("Thomas More")).append(Events.clearTurnEffects());   // their markers come off the Turn Track (6.1)
        break;
      case "Diplomacy":
        // Turn 1: Segments.start says it once ("only England negotiates ...", 8.1; Fable review L18)
        if (twoPlayer() || t != 1) c = c.append(Setup.say(twoPlayer()
          ? "Two-Player Variant: the Papacy may end a war by Papal Bull or suing for peace; each power draws 1 Diplomatic card"
            + (t >= 2 ? ", then the Papacy and then the Protestant play 1 each." : ".")
          : "Negotiation, Peace, Ransom, Excommunication and War segments (9.1 to 9.6)."));
        if (!twoPlayer()) c = c.append(Segments.start());
        if (twoPlayer()) c = c.append(set("DiploPlayed", "")).append(set("DiploForced", "")).append(set("DiploTurnCards", "")).append(diplomaticDraw());
        break;
      case "Diet of Worms":
        c = c.append(Setup.say("The Hapsburg, Papacy and Protestant each commit 1 card in secret, not a Mandatory Event;"
                               + " the Diet is resolved when the third is in (18.1)."));
        if (twoPlayer()) c = c.append(Worms.drawHapsburg());
        break;
      case "Spring Deployment": c = c.append(Setup.say("Each power may move one formation from its capital to a controlled space (10).")); break;
      case "Action":
        c = c.append(set("Passes", "0")).append(set("Impulse", players().get(0))).append(Bonus.newImpulse());
        c = c.append(Setup.say(players().get(0) + " impulse."));
        break;
      case "Winter":
        c = c.append(set("Impulse", ""));
        c = c.append(Setup.say("Winter (19): loaned squadrons back, the Renegade Leader out, naval units to port, land units"
          + " to fortified spaces, alliances end, 1 regular to each capital, piracy markers off, debaters uncommitted."));
        c = c.append(Loans.winter());                                      // 19.1
        c = c.append(Rulers.removeNamed("Renegade leader")).append(set("Renegade", ""));   // 19.2
        c = c.append(Diplo.winterLeaders());                               // Two-Player 19
        c = c.append(Winter.naval());                                      // 19.3: naval units first
        c = c.append(Winter.begin());                                      // 19.3: land units, power by power
        if (Winter.next().isEmpty()) c = c.append(Winter.rest());          // 19.4 to 19.8 once all are home
        break;
      case "New World": c = c.append(Setup.say("Resolve voyages of exploration, then voyages of conquest (20).")).append(NewWorld.phase(rng())); break;
      case "Victory": c = c.append(Setup.say("Check for a winner (23).")); break;
      default: break;
    }
    return c;
  }

  /** The Card Draw Phase (6.2): new cards, the discard pile back into the deck, Home cards back, shuffle, deal. */
  static Command cardDraw() {
    Command c = HisHands.start();   // hidden hands from the first Card Draw Phase, in games between computers
    final int t = turn();
    c = c.append(Arrivals.cardDraw(t));   // reformers, debaters, Maurice, naval units and leaders back (8.2)
    // 1. cards entering this turn: those with this turn number and no condition (6.2)
    final List<String> added = new ArrayList<>(), conditional = new ArrayList<>();
    GamePiece tournament63 = null;
    {
      for (GamePiece p : Cards.pile("Cards Not Yet In Play")) {
        final Data.Card d = Data.CARDS.get(name(p));
        if (d == null) continue;
        if (d.number == 63 && "Tournament".equals(prop("ScenarioKey")) && !Cards.originalEdition() && Henry.reformationCard(63, t)) {
          tournament63 = p;   // Tournament special rule 4: dealt straight to England as its first card (below)
          continue;
        }
        if (d.entry().equals(String.valueOf(t)) || Rulers.succession(t).contains(d.number) || Henry.reformationCard(d.number, t)) {
          c = c.append(Cards.toPile(p, "Main Deck"));
          added.add(d.title);
        }
        else if (!d.entry().matches("\\d+") && !d.entry().isEmpty() && (!d.entry().endsWith("*") || entryTurn(d.entry()) <= t)
                 && !List.of(19, 21, 23, 62, 63, 64).contains(d.number)) {
          conditional.add(d.title + " (" + d.entry() + ")");
        }
      }
    }
    if (!added.isEmpty()) c = c.append(Setup.say("New cards for Turn " + t + " added to the deck: " + String.join(", ", added) + "."));
    if (!conditional.isEmpty()) {
      c = c.append(Setup.say("Add to the deck by hand if their condition is met (6.2): " + String.join(", ", conditional) + "."));
    }
    // 2. the discard pile back into the deck (6.2)
    final int[] moved = {0};
    c = c.append(Cards.moveAll("Discard Pile", "Main Deck", p -> Data.HOME.containsKey(cardNumber(p)), moved));
    final int back = moved[0];
    if (back > 0) c = c.append(Setup.say(back + " discards shuffled back into the deck."));
    // 3. Home cards back to their powers (6.1)
    for (java.util.Map.Entry<Integer, String> h : Data.HOME.entrySet()) {
      if (!players().contains(h.getValue())) continue;
      final GamePiece card = findCard(h.getKey());
      final Map hand = map(h.getValue() + " hand");
      if (card == null || hand == null || card.getMap() == hand || Cards.inPile(card, "Removed From Game")) continue;
      c = c.append(Cards.toHand(h.getValue(), card));
    }
    // 4. shuffle and deal
    c = c.append(Cards.shuffle("Main Deck"));
    // 5. New World riches, before the deal (PAC-2; 20.4)
    if (!twoPlayer()) c = c.append(NewWorld.riches(rng()));
    final List<String> dealt = new ArrayList<>();
    for (String pw : players()) {
      final StringBuilder why = new StringBuilder();
      final int n = deal(pw, why);
      int got = 0;
      if (tournament63 != null && "England".equals(pw)) {   // Tournament scenario, special rule 4 (Scenario Book)
        c = c.append(Cards.toHand("England", tournament63))
             .append(Setup.say("Dissolution of the Monasteries goes straight to England as its first card (Tournament scenario, rule 4)."));
        got++;
      }
      for (int i = got; i < n; i++) {
        final Command one = Cards.drawTo(pw, "Main Deck");
        if (one == null) break;
        c = c.append(one);
        got++;
      }
      dealt.add(pw + " " + got + (got < n ? " of " + n + " (deck empty)" : "") + " = " + why);
    }
    c = c.append(Setup.say("Cards dealt (6.2): " + String.join("; ", dealt) + "."));
    return c;
  }

  static int entryTurn(String entry) {
    try { return Integer.parseInt(entry.replaceAll("\\D", "")); } catch (NumberFormatException e) { return 99; }
  }

  /** Two-Player Variant: each player draws 1 Diplomatic card in the Diplomacy Phase. */
  static Command diplomaticDraw() {
    Command c = new NullCommand();
    if (DrawPile.findDrawPile("Diplomatic Deck") == null) return c;
    for (String pw : players()) {
      final Command one = Cards.drawTo(pw, "Diplomatic Deck");
      if (one == null) break;
      c = c.append(one);
    }
    return c.append(Setup.say("The Papacy and the Protestant each draw 1 Diplomatic card."));
  }

  static boolean inPile(GamePiece p, String pile) { return Cards.inPile(p, pile); }

  static GamePiece findCard(int number) {
    for (Map m : Map.getMapList()) {
      for (GamePiece p : pieces(m)) {
        if (cardNumber(p) == number && !"true".equals(String.valueOf(p.getProperty("TwoPlayer")))) return p;
      }
    }
    for (DrawPile d : GameModule.getGameModule().getAllDescendantComponentsOf(DrawPile.class)) {
      if (d.getDeck() == null) continue;
      for (GamePiece p : d.getDeck().asList()) {
        if (cardNumber(p) == number && !"true".equals(String.valueOf(p.getProperty("TwoPlayer")))) return p;
      }
    }
    return null;
  }

  /** Why this power may not pass now (11), or "" if it may. */
  static String passBlock(String power) {
    final List<GamePiece> h = new ArrayList<>(hand(power));
    h.removeIf(p -> "Diplomacy".equals(Cards.type(p)));   // a separate hand (Two-Player 6.2)
    for (GamePiece p : h) {
      final int n = cardNumber(p);
      if (Data.HOME.containsKey(n)) return power + " may not pass with a Home card in hand (" + name(p) + ") (11)";
      if ("Mandatory".equals(Cards.type(p))) {
        return power + " may not pass with a Mandatory Event in hand (" + name(p) + ") (11)";
      }
    }
    final Data.Ruler r = ruler(power);
    if (h.size() > r.admin) {
      return power + " may not pass holding " + h.size() + " cards, more than " + r.name + "'s admin rating of "
             + r.admin + " (11)";
    }
    return "";
  }

  private static Command pass() {
    if (!"Action".equals(phase())) return refuse("Powers pass only in the Action Phase (11).");
    final String pw = prop("Impulse");
    if (!mayAct(pw)) return refuse("It is " + Data.the(pw) + "'s impulse.");
    if (!Actions.played().isEmpty()) return refuse(pw + " has played " + Actions.played() + " this impulse: end the impulse instead (11).");
    final String block = passBlock(pw);
    Command c = new NullCommand();
    if (!block.isEmpty()) {
      if (enforced()) return refuse(block + ".");
      c = c.append(Setup.say("Rules check: " + block + " (Free play)."));
    }
    final int passes = intProp("Passes", 0) + 1;
    c = c.append(set("Passes", String.valueOf(passes)));
    c = c.append(Setup.say(pw + " passes.")).append(Bonus.newImpulse()).append(Henry.onPass(pw, rng()));
    if (passes >= players().size()) {
      c = c.append(Setup.say("Every power has passed in consecutive impulses: the Action Phase is over (11)."));
      return c.append(next());
    }
    return c.append(nextImpulse(pw));
  }

  private static Command endImpulse() {
    if (!"Action".equals(phase())) return refuse("Impulses are taken in the Action Phase (11).");
    final String pw = prop("Impulse");
    if (!mayAct(pw)) return refuse("It is " + Data.the(pw) + "'s impulse.");
    if (!Land.state().isEmpty()) return refuse("Finish the move or battle under way first (13, 14).");
    if (Naval.pending() != null) return refuse("Finish the naval move under way first (16).");
    if (Segments.on() && !Segments.seg().isEmpty()) return refuse(Segments.TITLE.get(Segments.seg()) + ": " + Segments.turnOf() + " to finish first (9).");
    if (Combat.window() != null) return refuse("A battle waits for Combat cards first (14, 15, 16).");
    if (Response.window() != null) return refuse("A Response card may answer first.");
    if (!prop("Artillery").isEmpty()) return refuse("An assault waits for Siege Artillery first (15.1).");
    if (Events.step() != null) return refuse(Events.title() + ": choose first.");
    if (WorldEvents.raid()) return refuse("France finishes the Scots Raid first (card 97).");
    if (enforced() && !prop("Attempts").isEmpty()) {
      final String[] p = Religion.pending();
      return refuse("Flip".equals(p[0]) ? "Flip the " + p[2] + " space" + ("1".equals(p[2]) ? "" : "s") + " won first (" + (p.length > 4 ? "18.5" : "18.1") + ")."
                    : "Make the " + p[2] + " " + p[0] + " attempts first (18).");
    }
    Command c = new NullCommand();
    if (Actions.played().isEmpty()) {
      if (enforced()) return refuse(pw + " plays a card, for CP or as an event, or passes (11).");
      c = c.append(Setup.say("Rules check (11): " + pw + " ends its impulse without playing a card (Free play)."));
    }
    return c.append(Actions.endOfImpulse()).append(set("Targeted", "")).append(Setup.say(pw + " ends its impulse."))   // luck once a turn (L1)
            .append(nextImpulse(pw));
  }

  private static Command nextImpulse(String pw) {
    final List<String> order = players();
    String nx = order.get((order.indexOf(pw) + 1) % order.size());
    Command c = new NullCommand();
    // Halley's Comet (38): a power skips its next impulse, which is not a pass
    final List<String> skip = new ArrayList<>(prop("SkipImpulse").isEmpty() ? List.of() : List.of(prop("SkipImpulse").split(",")));
    for (int i = 0; i < order.size() && skip.contains(nx); i++) {
      skip.remove(nx);
      c = c.append(Setup.say(nx + " skips this impulse (Halley's Comet)."));
      nx = order.get((order.indexOf(nx) + 1) % order.size());
    }
    if ("Protestant".equals(pw)) c = c.append(Rulers.mary(rng()));   // Two-Player 21.3: Mary I
    return c.append(set("SkipImpulse", String.join(",", skip))).append(set("Impulse", nx));   // no "X impulse." line: each play or pass names its power (Fable review L4)
  }

  /** Victory Determination (23.3; Two-Player 19): each power's VP, then Standard, Domination and Time Limit wins. */
  static Command victory() {
    final List<String> vp = new ArrayList<>();
    for (String pw : players()) vp.add(VP.line(pw));
    Command c = Setup.say("Victory points (23.2): " + String.join("; ", vp) + ".");
    // a player's two powers: the higher counts at most the lower + 5 for victory (Scenario Book, Games with 3 to 5
    // players); say so, else a 25 looks like a win (Mark, 2026-12-14)
    final List<String> capped = new ArrayList<>();
    for (String pw : players()) {
      final int full = VP.total(pw), counts = VP.forVictory(pw);
      if (counts < full) capped.add(pw + " " + full + " counts as " + counts);
    }
    if (!capped.isEmpty()) c = c.append(Setup.say("For victory, " + String.join("; ", capped)
                                                  + " (a player's higher power counts at most its other power + 5; Scenario Book, Games with 3 to 5 players)."));
    final StringBuilder why = new StringBuilder();
    final String w = VP.decide(why);
    c = c.append(VP.record());
    if (!w.isEmpty()) c = c.append(Setup.say(why.toString())).append(set("Phase", "Over")).append(Luck.report("at the end of the game"));
    else c = c.append(Luck.report("after Turn " + turn()));   // once a turn, not after every impulse (Fable review L1)
    return c;
  }

  /** A short line for the guide: where the game stands and what is next. */
  static String status() {
    if (prop("ScenarioKey").isEmpty()) return "No scenario set up yet";
    final String ph = phase();
    final StringBuilder s = new StringBuilder("Turn ").append(turn()).append(" · ").append(PHASE_NAME.getOrDefault(ph, ph));
    if ("Action".equals(ph)) {
      s.append(" · ").append(prop("Impulse")).append(" impulse");
      if (!Actions.played().isEmpty()) s.append(" · ").append(Actions.cp()).append(" CP left");
    }
    final String[] at = Religion.pending();
    if (at != null && "Flip".equals(at[0])) s.append(" · ").append(at[3]).append(" flips ").append(at[2]).append(" space").append("1".equals(at[2]) ? "" : "s");
    else if (at != null) s.append(" · ").append(at[2]).append(" ").append(at[0]).append(" attempt").append("1".equals(at[2]) ? "" : "s");
    if ("Diet of Worms".equals(ph) && !"true".equals(prop("WormsDone"))) {
      int in = 0;
      for (String pw : Worms.POWERS) if (!Worms.chosen(pw).isEmpty()) in++;
      s.append(" · ").append(in).append(" of 3 cards in");
    }
    if (!enforced()) s.append(" · Free play");
    return s.toString();
  }
}
