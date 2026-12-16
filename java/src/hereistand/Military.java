// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Main-deck events about armies, leaders and Home cards (11), sharing Events' EventStep for their choices:
 * Papal Bull against a reformer (5; 21.5), Leipzig Debate (6), Here I Stand (7), Charles Bourbon (70, Two-Player
 * version), City State Rebels (71), Foreign Recruits (76), Ransom (91), Trace Italienne (104), Unpaid Mercenaries (106)
 * and Unsanitary Camp (107).
 */
final class Military {
  private Military() { }

  static final java.util.Map<String, String> REFORMER_HOME = java.util.Map.of("Luther", "Wittenberg", "Zwingli", "Zürich",
                                                                             "Calvin", "Geneva", "Cranmer", "London");
  static final java.util.Map<String, String> REFORMER_ZONE = java.util.Map.of("Luther", "German", "Zwingli", "German",
                                                                             "Calvin", "French", "Cranmer", "English");
  static final List<String> BUILDS = List.of("Buy mercenary", "Raise regular troop", "Raise cavalry (Sipahi)", "Build naval squadron", "Build corsair");

  /** Why this power may not build with this action in this space now, or "" (17, 17.1, 17.2; 21.6; Two-Player 14). */
  static String buildBlock(String pw, String action, Data.Space s) { return buildBlock(pw, action, s, null); }

  static final java.util.Set<String> OCEAN = java.util.Set.of("Atlantic Ocean", "Bay of Biscay", "English Channel", "Irish Sea", "North Sea", "Baltic Sea", "Black Sea");

  /** A port on the Mediterranean (Genoese and Venetian squadrons built with Foreign Recruits, FAQ). */
  static boolean mediterranean(Data.Space s) {
    for (String z : s.seas) if (!OCEAN.contains(z)) return true;
    return false;
  }

  /** The active minor allies whose units Foreign Recruits may build for this power (FAQ), in any space it controls. */
  static List<String> recruitMinors(String pw) {
    final List<String> out = new ArrayList<>();
    if (!"true".equals(Engine.prop("BuildOnly"))) return out;
    for (String m : Minor.MINORS) if (pw.equals(Minor.ally(m))) out.add(m);
    return out;
  }

  /** minor: with Foreign Recruits (card 76; FAQ), build that allied minor's regular or squadron in a space pw controls. */
  static String buildBlock(String pw, String action, Data.Space s, String minor) {
    if (s == null) return "Name the space to build in (17).";
    if (minor != null) {
      if (!recruitMinors(pw).contains(minor)) return "Foreign Recruits builds units of " + Data.the(pw) + "'s active minor allies only (card 76; FAQ).";
      if (!"Raise regular troop".equals(action) && !"Build naval squadron".equals(action)) return "A minor power has only regulars and squadrons (22.3).";
      if ("Build naval squadron".equals(action) && !Counters.NAVAL.containsKey(minor)) return Data.The(minor) + " has no squadrons (22.3).";
      if ("Build naval squadron".equals(action) && ("Genoa".equals(minor) || "Venice".equals(minor)) && !mediterranean(s))
        return Diplo.adj(minor) + " squadrons are built only in Mediterranean ports (card 76; FAQ).";
    }
    final boolean naval = action.startsWith("Build");
    // Foreign War cards (21.7): while short of the card's number, new land units go on the card, and only then
    final Integer fw = naval ? null : ForeignWar.shortOf(pw);
    if (ForeignWar.isSpot(s)) {
      if (fw == null || ForeignWar.SPOTS.get(fw) != s) return "New " + pw + " land units go on a foreign war card only while it has fewer units than the card calls for (21.7).";
      final String type = pw + ("Buy mercenary".equals(action) ? " mercenary" : action.startsWith("Raise cavalry") ? " cavalry" : " regular");
      return Counters.room(type, s) < 1 ? Counters.noRoom(pw, "land unit") : "";
    }
    // corsairs only after Barbary Pirates, and only corsairs (Ottoman) in Algiers and the pirate havens (21.1; 17.2)
    if ("Build corsair".equals(action) && !Rulers.barbary()) return "The Ottoman builds corsairs only once the Barbary Pirates event has occurred (21.1).";
    // Foreign Recruits (card 76): "also lets the Ottoman build units other than corsairs in Algiers or pirate havens"
    if (MoreEvents.haven(s) && !("true".equals(Engine.prop("BuildOnly")) && "Ottoman".equals(pw))) {
      if (!"Build corsair".equals(action)) return s.name + " is a pirate haven: only Ottoman corsairs are built there (21.1).";
      if (!"Ottoman".equals(Engine.control(s))) return s.name + " is not under Ottoman control (21.1).";
      if (Religion.unrest(s)) return s.name + " is in unrest: no units are built there (17).";
      for (String o : Land.powersIn(s, null)) if (Land.atWar(pw, o)) return s.name + " holds enemy units (17.1).";
      return Counters.navalRoom(pw) ? "" : Counters.noRoom(pw, "corsair");
    }
    if (fw != null) return "New " + pw + " land units go on " + ForeignWar.CARDS.get(fw)[0] + " until it has " + ForeignWar.need(fw) + " (card " + fw + "; 21.7).";
    if ("Protestant".equals(pw) && !"true".equals(Engine.prop("Schmalkaldic"))) {
      return "The Protestant can't build military units before the Schmalkaldic League (21.6).";
    }
    if (Engine.twoPlayer() && "Protestant".equals(pw) && naval) return "The Protestant builds only land units (Two-Player 14).";
    final boolean anyControlled = "true".equals(Engine.prop("BuildOnly"));   // Foreign Recruits (card 76)
    if (anyControlled) {
      if (!pw.equals(Engine.control(s))) return s.name + " is not controlled by " + Data.the(pw) + " (card 76).";
      if (underSiege(s)) return s.name + " is under siege (card 76).";
      if ("Hapsburg".equals(pw) && Data.ELECTORATES.contains(s.name) && !"true".equals(Engine.prop("Schmalkaldic")))
        return "The Hapsburgs may not build in an electorate before the Schmalkaldic League (card 76; card FAQ).";
    }
    else {
      final String home = minorBuild(pw, action, s);
      if (home == null && !pw.equals(s.home)) {
        if (Minor.MINORS.contains(s.home) && pw.equals(Minor.ally(s.home)))
          return "In " + s.home + "'s home spaces " + pw + " raises only " + Diplo.adj(s.home) + " regulars"
                 + ("Hungary".equals(s.home) ? "" : " or builds its squadrons") + " (22.3).";
        return s.name + " is not " + (pw.matches("[AEIOU].*") ? "an " : "a ") + pw + " home space (17).";
      }
      if (!Land.allied(pw, Engine.control(s))) return s.name + " is not under friendly control (17).";
    }
    final String who = minor != null ? minor : anyControlled ? pw : builder(pw, action, s);
    if (naval && s.seas.isEmpty()) return s.name + " is not a port (17.2).";
    if (naval && !who.equals(pw) && !Counters.NAVAL.containsKey(who)) return Data.The(who) + " has no squadrons (22.3).";
    if (Religion.unrest(s)) return s.name + " is in unrest: no units are built there (17).";
    for (String o : Land.powersIn(s, null)) if (Land.atWar(pw, o)) return s.name + " holds enemy units (17.1).";
    if (naval && !Counters.navalRoom(who)) return Counters.noRoom(who, action.endsWith("corsair") ? "corsair" : "squadron");
    if (!naval) {
      final String type = who + ("Buy mercenary".equals(action) ? " mercenary" : action.startsWith("Raise cavalry") ? " cavalry" : " regular");
      if (Counters.room(type, s) < 1) return Counters.noRoom(who, "land unit");
    }
    return "";
  }

  /** The active minor ally whose unit this build makes (22.3: a regular in one of its home spaces, a squadron in one
   *  of its home ports for Genoa, Venice or Scotland), or null. */
  static String minorBuild(String pw, String action, Data.Space s) {
    if (s == null || !Minor.MINORS.contains(s.home) || !pw.equals(Minor.ally(s.home))) return null;
    if ("Raise regular troop".equals(action)) return s.home;
    if ("Build naval squadron".equals(action) && !"Hungary".equals(s.home)) return s.home;
    return null;
  }

  /** The power whose unit a build makes: the minor ally's (22.3), else the builder's own. */
  static String builder(String pw, String action, Data.Space s) {
    if ("true".equals(Engine.prop("BuildOnly"))) return pw;
    final String m = minorBuild(pw, action, s);
    return m != null ? m : pw;
  }

  /** Builds one unit for the action (17.1, 17.2): a regular, a mercenary, cavalry, a squadron or a corsair. */
  static Command build(String pw, String action, Data.Space s) { return build(pw, action, s, null); }

  static Command build(String pw, String action, Data.Space s, String minor) {
    final String what;
    switch (action) {
      case "Buy mercenary": what = "mercenary"; break;
      case "Raise cavalry (Sipahi)": what = "cavalry"; break;
      case "Build naval squadron": what = "squadron"; break;
      case "Build corsair": what = "corsair"; break;
      default: what = "regular";
    }
    final String who = minor != null ? minor : builder(pw, action, s);
    if (!who.equals(pw)) {   // an active minor ally's unit (22.3)
      final Command c = "squadron".equals(what) ? Diplo.squadron(who, s) : Diplo.units(who + " regular", 1, s);
      return c.append(Setup.say(Data.The(pw) + ("squadron".equals(what) ? " builds 1 " : " raises 1 ") + Diplo.adj(who) + " " + what
                                + " in " + s.name + " (22.3)."));
    }
    final Command c;
    if ("squadron".equals(what)) c = Diplo.squadron(pw, s);
    else if ("corsair".equals(what)) {
      final GamePiece g = Religion.clone(pw + " corsair");
      c = g == null ? new NullCommand() : Land.place(g, s);
    }
    else c = Diplo.units(pw + " " + what, 1, s);
    return c.append(Setup.say(Data.The(pw) + " " + ("mercenary".equals(what) ? "buys" : "squadron".equals(what) || "corsair".equals(what) ? "builds" : "raises")
                              + " 1 " + what + " in " + s.name + " (" + (action.startsWith("Build") ? "17.2" : "17.1") + ")."));
  }

  /** Where the power may build with this action now. */
  static List<Data.Space> buildSpaces(String pw, String action) {
    final List<Data.Space> out = new java.util.ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if (buildBlock(pw, action, s).isEmpty()) out.add(s);
    for (Data.Space s : ForeignWar.SPOTS.values()) if (buildBlock(pw, action, s).isEmpty()) out.add(s);
    return out;
  }

  static boolean underSiege(Data.Space s) {
    for (String e : Engine.prop("Besieged").split(";")) if (e.startsWith(s.name + ":")) return true;
    return false;
  }

  /** Janissaries (card 1): Ottoman home spaces it controls, not Algiers (the Pirate Haven spaces are not home spaces). */
  static List<Data.Space> janissarySpaces() {
    final List<Data.Space> out = new ArrayList<>();
    // "controlled Ottoman home spaces and/or foreign war cards (but not in Algiers or a pirate haven)"; FAQ: not in unrest
    // (card review E8)
    for (Data.Space s : Data.SPACES.values()) {
      if ("Ottoman".equals(s.home) && !"Algiers".equals(s.name) && "Ottoman".equals(Engine.control(s)) && !Religion.unrest(s) && !MoreEvents.haven(s)) out.add(s);
    }
    for (int n : ForeignWar.active()) if ("Ottoman".equals(ForeignWar.power(n))) out.add(ForeignWar.SPOTS.get(n));
    return out;
  }

  /** Holy Roman Emperor (card 2): Charles V on the map, not captured or under siege. */
  static String hreBlock() {
    final Data.Space at = Bonus.where("Charles V");
    if (at == null) return "Charles V is not on the map (card 2).";
    if (Military.underSiege(at) && Land.besieged(at.name, "Hapsburg")) return "Charles V is under siege in " + at.name + " (card 2).";
    return hreSpaces().isEmpty() ? "No Hapsburg home space can take Charles V (card 2)." : "";
  }

  static List<Data.Space> hreSpaces() {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (!"Hapsburg".equals(s.home) || !"Hapsburg".equals(Engine.control(s)) || Land.unrest(s)) continue;
      boolean enemy = false;
      for (GamePiece g : Land.army(s, null, null)) if (Land.isUnit(g) && Land.atWar("Hapsburg", Land.owner(g))) enemy = true;
      if (!enemy) out.add(s);
    }
    return out;
  }

  static String block(int n, String pw) {
    switch (n) {
      case 3: return Engine.twoPlayer() ? "" : Henry.eventBlock();
      case 4: return Chateaux.block();
      case 1: return Engine.twoPlayer() ? "" : (janissarySpaces().isEmpty() ? "The Ottoman controls no home space for new regulars (card 1)." : "");
      case 2: return Engine.twoPlayer() ? "" : hreBlock();
      case 40: return Engine.twoPlayer() || !princeTargets(pw).isEmpty() ? "" : "There is no major power " + pw + " may declare war on now (card 40; 9.6).";
      case 5: return bullReformers().isEmpty() && bullRulers().isEmpty() ? "No reformer is on the map to excommunicate, and the Papacy has no grounds against a ruler (21.5)." : "";
      case 6: {
        for (String z : Debate.ZONES) if (Debate.block("Papacy", z).isEmpty()) return "";
        return "The Papacy can't call a debate in any zone now (18.5).";
      }
      case 7: return Rulers.occurred(16) ? "Here I Stand needs Luther alive (card 7)." : "";
      case 70:
        if ("Protestant".equals(pw) && !"true".equals(Engine.prop("Schmalkaldic"))) return "The Protestant may not gain mercenaries before the Schmalkaldic League (21.6; FAQ).";
        return bourbonSpaces(pw).isEmpty() ? "Charles Bourbon needs " + bourbonWhere().substring("Choose ".length()) : "";
      case 71: return rebelTargets().isEmpty() ? "No captured key can be targeted (card 71)." : "";
      case 91: return captured().isEmpty() ? "No leader is captured (card 91)." : "";
      case 60: {
        final String side = mauriceSide();
        if (side.isEmpty()) return "Maurice of Saxony is not in play yet (card 60).";
        // "Playable by Hapsburg or Protestant." (card review P1)
        if (!Engine.twoPlayer() && !"Hapsburg".equals(pw) && !"Protestant".equals(pw)) return "Only the Hapsburgs or the Protestant play Maurice of Saxony (card 60).";
        if (Engine.twoPlayer() && "Papacy".equals(pw) && !"Protestant".equals(side)) return "The Papacy plays Maurice of Saxony only to bring him to the Hapsburgs (Two-Player Modified Cards).";
        return "";
      }
      case 95: return sackStacks().isEmpty() ? "Sack of Rome needs a stack in an Italian-speaking space with more non-Papal mercenaries than Papal regulars in Rome (21.5)." : "";
      case 105: return treacheryTargets().isEmpty() ? "No fortified space is under siege (card 105)." : "";
      case 104: return traceSpaces().isEmpty() ? "No space can take a fortress (card 104)." : "";
      case 106: return mercChoices().isEmpty() ? "No mercenaries are on the map (card 106)." : "";
      case 34: return "Professional Rowers is played in a naval combat after the rolls, or on an interception or avoid battle roll (card 34; 16.2 step 6).";
      // Response cards that only answer another power's step: the module offers them when that step comes (6.1; Response.java)
      case 31: return "Foul Weather answers another power's move, naval move or assault when it is announced (card 31).";
      case 32: return "Gout answers another power's move or assault led by an army leader when it is announced (card 32).";
      case 35: return "Siege Artillery is played after the dice of an assault (card 35; 15.1 step 8).";
      case 37: return "The Wartburg answers another power's event when it is played (card 37).";
      case 33: case 36: {                                    // Landsknechts, Swiss Mercenaries as events in the player's own impulse
        if (n == 33 && "Ottoman".equals(pw)) return mercChoices().isEmpty() ? "No mercenaries are on the map to eliminate (card 33)." : "";
        final String who = mercPlacer(n, pw);
        if ("Protestant".equals(who) && !"true".equals(Engine.prop("Schmalkaldic"))) return "The Protestant may not gain mercenaries before the Schmalkaldic League (21.6; FAQ).";
        return mercSpaces(who).isEmpty() ? "No space holds " + Diplo.adj(who) + " land units, not under siege or in unrest, with room for new mercenaries (card " + n + "; 17)." : "";
      }
      case 107: return campChoices().isEmpty() ? "No stack of land units is on the map (card 107)." : "";
      case 92: case 93: case 110: return Engine.players().contains(ForeignWar.power(n)) ? "" : "The " + ForeignWar.power(n) + " is not in this game (21.7).";
      default: return MoreEvents.block(n, pw);
    }
  }

  /** Machiavelli: The Prince (card 40): the major powers this power may declare war on, under 9.6's restrictions. */
  static List<String> princeTargets(String pw) {
    final List<String> out = new ArrayList<>();
    for (String t : Engine.players()) if (!t.equals(pw) && Segments.dowBlock(pw, t, false).isEmpty()) out.add(t);
    return out;
  }

  static Command start(int n, String pw, Random rng) {
    switch (n) {
      case 4: return Chateaux.roll(rng);
      case 1: return Engine.twoPlayer() ? null : Events.set("janissaries", "Ottoman", "4", "").append(Setup.say("Janissaries: the Ottoman adds 4 regulars to its controlled home spaces (card 1)."));
      case 40: return Engine.twoPlayer() ? null : Events.set("prince", pw, "1", "").append(Setup.say("Machiavelli: The Prince: " + pw + " declares war on a major power at no cost"
                                                                                            + (Cards.originalEdition() ? " (card 40, original edition)." : ", then has 2 CP (card 40).")));
      case 2: return Engine.twoPlayer() ? null : Events.set("hre", "Hapsburg", "1", "").append(Setup.say("Holy Roman Emperor: Charles V moves to a Hapsburg home space, then the Hapsburgs have 5 CP (card 2)."));
      case 5: return Events.set("bull", "Papacy", "1", "").append(Setup.say("Papal Bull: the Papacy excommunicates a reformer"
                                                                                + (Engine.twoPlayer() ? "" : ", or a ruler it has grounds against") + " (card 5; 21.5)."));
      case 6: return Events.set("leipzig", "Papacy", "1", "").append(Setup.say("Leipzig Debate: the Papacy calls a debate (card 6)."));
      case 7: return Events.set("hereistand", "Protestant", "1", "").append(Setup.say("Here I Stand: the Protestant takes a card from the discard pile (card 7)."));
      case 70: return Events.set("bourbon", pw, "1", "").append(Setup.say("Charles Bourbon: " + pw + " adds the Renegade leader and 3 "
                                                                       + ("Ottoman".equals(pw) ? "cavalry" : "mercenaries")
                                                                       + (Engine.twoPlayer() ? " in a German or Italian space it controls (card 70; Two-Player)."
                                                                          : " in a space it controls" + (Land.atWar(pw, "France") ? ", or an empty space next to Lyon" : "") + " (card 70).")));
      case 71: return Events.set("rebels", pw, "1", "").append(Setup.say("City State Rebels: " + pw + " picks a captured key (card 71)."));
      case 76:
        return Engine.set("CP", "4").append(Engine.set("BuildOnly", "true"))
               .append(Setup.say("Foreign Recruits: " + pw + " spends 4 CP on new military units, in any space it controls not under siege (card 76)."));
      case 91: return Events.set("ransom", pw, "1", "").append(Setup.say("Ransom: a captured leader goes home (card 91)."));
      case 104: return Events.set("trace", pw, "1", "").append(Setup.say("Trace Italienne: " + pw + " adds a fortress to an unfortified space (card 104)."));
      case 33: case 36: {
        final String name = n == 33 ? "Landsknechts" : "Swiss Mercenaries";
        if (n == 33 && "Ottoman".equals(pw)) {
          return Events.set("mercelim", pw, "2", "").append(Setup.say("Landsknechts: the Ottoman eliminates 2 mercenaries anywhere on the map (card 33)."));
        }
        final String who = mercPlacer(n, pw);
        final int k = mercCount(n, pw);
        return Events.set("mercs", who, String.valueOf(k), String.valueOf(n))
               .append(Setup.say(name + ": " + who + " places " + k + " new " + Diplo.adj(who) + " mercenaries in spaces already holding its land units,"
                                 + " not under siege (card " + n + "; FAQ)."));
      }
      case 106: {
        final List<String> ch = mercChoices();
        if (ch.size() == 1) return unpaid(ch.get(0));
        return Events.set("unpaid", pw, "1", "").append(Setup.say("Unpaid Mercenaries: " + pw + " picks the mercenaries of one power in one space (card 106)."));
      }
      case 60: return maurice(pw);
      case 95: {
        final List<String> st = sackStacks();
        if (st.size() == 1) return sack(st.get(0), rng);
        return Events.set("sack", pw, "1", "").append(Setup.say("Sack of Rome: " + pw + " picks the stack (21.5)."));
      }
      case 105: return Events.set("treachery", pw, "1", "").append(Setup.say("Treachery!: " + pw + " picks a space under siege (card 105)."));
      case 102: {
        // 1 regular to the power's capital, to each of them for the Hapsburgs, where it still controls it (card 102)
        Command c = Engine.set("SpringPrep", pw);
        final List<String> names = new java.util.ArrayList<>();
        for (Data.Space cap : Spring.capitals(pw)) {
          if (!pw.equals(Engine.control(cap))) continue;
          c = c.append(Diplo.units(pw + " regular", 1, cap));
          names.add(cap.name);
        }
        return c.append(Setup.say("Spring Preparations: 1 " + Diplo.adj(pw) + " regular added to " + String.join(" and ", names)
               + "; a formation deploying this spring may cross passes, move more than 5 units by sea and cross a sea zone holding other powers' fleets (card 102; FAQ: still one sea zone)."));
      }
      case 109:   // a power's hand reviewed in secret (card 109; card review S6)
        return Events.set("informant", pw, "1", "").append(Setup.say("Venetian Informant: " + pw + " chooses a power whose hand it reviews in secret (card 109)."));
      case 107: return Events.set("camp", pw, "1", "").append(Setup.say("Unsanitary Camp: " + pw + " picks a stack of land units (card 107)."));
      case 92: case 93: case 110: return ForeignWar.start(n, pw);   // Foreign War cards (21.7)
      default: return MoreEvents.start(n, pw);
    }
  }

  // ------------------------------------------------------------------ choices

  // ------------------------------------------------------------------ Papal Bull (card 5; 21.5 Excommunication)

  /** Reformers and rulers excommunicated so far in the game: none may be excommunicated again on a later turn (21.5). */
  static List<String> everExcommunicated() {
    final List<String> out = new ArrayList<>();
    for (String n : Engine.prop("ExcomEver").split(",")) if (!n.isEmpty()) out.add(n);
    final String sk = Engine.prop("ScenarioKey");
    if ((sk.startsWith("1532") || sk.startsWith("Tournament")) && !out.contains("Luther")) out.add("Luther");   // Scenario Book: "Excommunicated: Luther"
    return out;
  }

  static Command markExcommunicated(String who) {
    final List<String> l = new ArrayList<>(everExcommunicated());
    if (!l.contains(who)) l.add(who);
    return Engine.set("ExcomEver", String.join(",", l));
  }

  static List<String> bullReformers() {
    final List<String> out = new ArrayList<>(reformers());
    out.removeAll(everExcommunicated());
    return out;
  }

  static final List<String> HEIRS = List.of("Edward VI", "Mary I", "Elizabeth I");

  /** Powers whose ruler the Papacy has grounds to excommunicate (21.5): at war with the Papacy, allied to the Ottoman, or
   *  Henry VIII with an English home space Protestant; never Henry's heirs, never a ruler again, one French ruler only. */
  static List<String> bullRulers() {
    final List<String> out = new ArrayList<>();
    if (Engine.twoPlayer()) return out;   // Two-Player: rulers only through Papal Bull at peace (Two-Player 9)
    final List<String> ever = everExcommunicated();
    for (String pw : List.of("England", "France", "Hapsburg")) {
      final String r = Engine.ruler(pw).name;
      if (HEIRS.contains(r) || ever.contains(r) || Peace.excommunicated().contains(r)) continue;
      if ("France".equals(pw) && (ever.contains("Francis I") || ever.contains("Henry II"))) continue;
      boolean grounds = Land.atWar(pw, "Papacy") || Land.allied(pw, "Ottoman");
      if ("Henry VIII".equals(r)) for (Data.Space s : Data.SPACES.values()) if ("England".equals(s.home) && Religion.protestant(s)) grounds = true;
      if (grounds) out.add(pw);
    }
    return out;
  }

  /** The reformer leaves the map for the turn; the Papacy may then debate in his zone (21.5). */
  static Command excommunicateReformer(String who) {
    Command c = Events.done().append(Events.offMap(who)).append(markExcommunicated(who))
                      .append(Setup.say("Papal Bull: " + who + " is excommunicated: his reformer and debater leave the map for the rest of the turn (21.5)."));
    return c.append(Events.set("bulldebate", "Papacy", "1", REFORMER_ZONE.get(who)));
  }

  /** A ruler excommunicated: -1 Card marker on the power card, unrest on up to 2 unoccupied Catholic home spaces (21.5). */
  static Command excommunicateRuler(String pw) {
    final String r = Engine.ruler(pw).name;
    final List<String> now = new ArrayList<>(Peace.excommunicated());
    now.add(r);
    Command c = Events.done().append(Engine.set("Excommunicated", String.join(",", now))).append(markExcommunicated(r));
    final GamePiece minus = Religion.clone("-1 Card");
    if (minus != null) c = c.append(Engine.map("Power Cards").placeOrMerge(minus, ForeignWar.minusPoint(pw)));
    return c.append(Events.unrestStep("Papacy", "bull " + pw, 2, "Papal Bull: " + r + " is excommunicated: " + Data.the(pw) + " gets a -1 Card marker, and the Papacy"
                                      + " puts unrest on up to 2 of its unoccupied Catholic home spaces (21.5)."));
  }

  static List<String> reformers() {
    final List<String> out = new ArrayList<>();
    for (GamePiece p : Engine.pieces(Engine.map(Religion.EUROPE))) {
      final String n = Engine.name(p);
      if (n.endsWith(" (reformer)") && REFORMER_ZONE.containsKey(n.replace(" (reformer)", ""))) out.add(n.replace(" (reformer)", ""));
    }
    return out;
  }

  /** Charles Bourbon (card 70): a space the power controls, not under siege, in unrest or held by an enemy (FAQ); in the
   *  Two-Player game a German or Italian one. Six-power card: or, at war with France, an unoccupied space next to
   *  Lyon, which the power then controls (Mark, 2026-12-11: only Vienna had been offered to the Ottoman). */
  static String bourbonWhere() {
    return "Choose " + (Engine.twoPlayer() ? "a German or Italian space you control" : "a space you control") + ", not under siege, in unrest or held by an enemy"
      + (Engine.twoPlayer() ? "" : " (or, at war with France, an empty space next to Lyon)") + " (card 70; FAQ).";
  }

  static List<Data.Space> bourbonSpaces(String pw) {
    final List<Data.Space> out = new ArrayList<>();
    final boolean two = Engine.twoPlayer();
    if (!two && Land.atWar(pw, "France") && !"France".equals(pw)) {
      final Data.Space lyon = Data.SPACES.get("Lyon");
      final List<String> near = new ArrayList<>();
      if (lyon != null) { near.addAll(lyon.adjacent); near.addAll(lyon.passes); }
      for (String n : near) {
        final Data.Space s = Data.SPACES.get(n);
        if (s != null && !pw.equals(Engine.control(s)) && Land.army(s, null, null).stream().noneMatch(Land::isUnit)) out.add(s);
      }
    }
    for (Data.Space s : Data.SPACES.values()) {
      if (two && !"German".equals(s.language) && !"Italian".equals(s.language)) continue;
      if (!pw.equals(Engine.control(s)) || underSiege(s) || Religion.unrest(s)) continue;
      boolean enemy = false;
      for (GamePiece g : Land.army(s, null, null)) if (Land.isUnit(g) && Land.atWar(pw, Land.owner(g))) enemy = true;
      if (!enemy) out.add(s);
    }
    return out;
  }

  /** Captured keys: an independent key held by a major power, or a home key held by a major power not allied to its
   *  home power, not under siege (card 71); in the Two-Player game also a Hapsburg-held electorate after the League. */
  static List<Data.Space> rebelTargets() {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      final String c = Engine.control(s);
      if (!Data.MAJORS.contains(c) || underSiege(s)) continue;
      if (s.key() && !c.equals(s.home) && ("Independent".equals(s.home) || !Land.allied(c, s.home))) out.add(s);
      else if (Engine.twoPlayer() && "true".equals(Engine.prop("Schmalkaldic")) && Data.ELECTORATES.contains(s.name) && "Hapsburg".equals(c)) out.add(s);
    }
    return out;
  }

  static List<GamePiece> captured() {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece p : Engine.pieces(Engine.map("Power Cards"))) if (Land.isLeader(p)) out.add(p);
    return out;
  }

  static List<Data.Space> ransomSpaces(String power) {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (Cards.originalEdition()) {   // 2010 card: any home fortified space the power holds, a besieged one too
        if (power.equals(s.home) && s.fortified() && power.equals(Engine.control(s))) out.add(s);
        continue;
      }
      if (!power.equals(s.home) || !s.fortified() || underSiege(s) || Religion.unrest(s)) continue;
      boolean enemy = false;
      for (GamePiece g : Land.army(s, null, null)) if (Land.isUnit(g) && Land.atWar(power, Land.owner(g))) enemy = true;
      if (!enemy) out.add(s);
    }
    return out;
  }

  static List<Data.Space> traceSpaces() {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (s.fortified() || Religion.has(s, "Fortress")) continue;
      final String c = Engine.control(s);
      boolean other = false;
      for (GamePiece g : Land.army(s, null, null)) if (Land.isUnit(g) && !c.equals(Land.owner(g))) other = true;
      if (!other || Cards.originalEdition()) out.add(s);   // the 2010 card allows another power's units there
    }
    return out;
  }

  /** "space|power" for each power's mercenaries in a space. */
  /** A space by name, or a Foreign War card in play (21.7; FAQ: Unpaid Mercenaries and Unsanitary Camp reach them). */
  static Data.Space where(String name) { return Data.SPACES.containsKey(name) ? Data.SPACES.get(name) : ForeignWar.spot(name); }

  static List<Data.Space> spacesAndWars() {
    final List<Data.Space> out = new ArrayList<>(Data.SPACES.values());
    for (int n : ForeignWar.active()) out.add(ForeignWar.SPOTS.get(n));
    return out;
  }

  static List<String> mercChoices() {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : spacesAndWars()) {
      for (GamePiece g : Land.army(s, null, null)) {
        if (!"mercenary".equals(Land.kind(g))) continue;
        final String k = s.name + "|" + Engine.name(g).substring(0, Engine.name(g).indexOf(' '));
        if (!out.contains(k)) out.add(k);
      }
    }
    return out;
  }

  /** Who places the new mercenaries: France for Swiss Mercenaries played by the Ottoman, else the playing power (cards 33, 36; FAQ). */
  static String mercPlacer(int n, String pw) { return n == 36 && "Ottoman".equals(pw) ? "France" : pw; }

  /** How many: 4 for Landsknechts played by the Hapsburgs and for Swiss Mercenaries played by France or the Ottoman, else 2 (cards 33, 36). */
  static int mercCount(int n, String pw) {
    return (n == 33 && "Hapsburg".equals(pw)) || (n == 36 && ("France".equals(pw) || "Ottoman".equals(pw))) ? 4 : 2;
  }

  /** Spaces for this power's new mercenaries: holding land units it controls (its own, or an active minor ally's), not
   *  under siege, not in unrest, with room in the counter mix (cards 33, 36; FAQ; 17). */
  static List<Data.Space> mercSpaces(String who) {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (Religion.unrest(s)) continue;
      boolean ok = false;
      for (GamePiece g : Land.army(s, null, null)) {
        if (!Land.isUnit(g)) continue;
        final String o = Land.owner(g);
        if ((o.equals(who) || (Minor.MINORS.contains(o) && who.equals(Minor.ally(o)))) && !Land.besieged(s.name, o)) ok = true;
      }
      if (ok && Counters.room(who + " mercenary", s) > 0) out.add(s);
    }
    return out;
  }

  /** One of this power's mercenaries in the space is eliminated (card 33). */
  static Command mercLose(Data.Space s, String power) {
    final List<GamePiece> m = new ArrayList<>();
    for (GamePiece g : Land.army(s, power, null)) if ("mercenary".equals(Land.kind(g))) m.add(g);
    if (m.isEmpty()) return new NullCommand();
    return Land.rebuild(m, power + " mercenary", Math.max(0, Land.units(m) - 1));
  }

  /** "space|power" for each major power's stack of land units (allied minors count with it). */
  /** A power's land units (or only its mercenaries) in a space or Foreign War card, as counted for the bots. */
  static int unitsAt(String space, String pw, boolean mercOnly) {
    int n = 0;
    for (Data.Space s : spacesAndWars()) {
      if (!s.name.equals(space)) continue;
      for (GamePiece g : Land.army(s, pw, null)) if (Land.isUnit(g) && (!mercOnly || "mercenary".equals(Land.kind(g)))) n += Land.strength(g);
    }
    return n;
  }

  static List<String> campChoices() {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : spacesAndWars()) {
      for (GamePiece g : Land.army(s, null, null)) {
        if (!Land.isUnit(g)) continue;
        final String k = s.name + "|" + Land.owner(g);
        if (!out.contains(k) && Data.MAJORS.contains(Land.owner(g))) out.add(k);
      }
    }
    return out;
  }

  static List<GamePiece> stack(String space, String power) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece g : Land.army(where(space), power, null)) if (Land.isUnit(g)) out.add(g);
    return out;
  }

  static int regulars(List<GamePiece> l) {
    int n = 0;
    for (GamePiece g : l) if ("regular".equals(Land.kind(g))) n += Land.strength(g);
    return n;
  }

  /** Maurice of Saxony's side now: from his counter wherever it is, else the side he was on when he left play. */
  static String mauriceSide() {
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      for (GamePiece p : Engine.pieces(m)) {
        final String n = Engine.name(p);
        if (n.startsWith("Maurice of Saxony (")) return n.substring(19, n.length() - 1);
      }
    }
    return Engine.prop("Maurice");
  }

  static GamePiece maurice() {
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) for (GamePiece p : Engine.pieces(m)) if (Engine.name(p).startsWith("Maurice of Saxony (")) return p;
    return null;
  }

  /** Spaces controlled by (or allied to) the power with no land units, nearest the given space first. */
  static Data.Space nearestFree(String power, String from) {
    final java.util.Map<String, Integer> d = Events.distances(from);
    Data.Space best = null;
    for (Data.Space s : Data.SPACES.values()) {
      if (!d.containsKey(s.name) || !Land.friendly(power, s) || Religion.unrest(s)) continue;
      boolean occ = false;
      for (GamePiece g : Land.army(s, null, null)) if (Land.isUnit(g)) occ = true;
      if (occ) continue;
      if (best == null || d.get(s.name) < d.get(best.name)) best = s;
    }
    return best;
  }

  static List<Data.Space> fortifiedOf(String power) {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if (s.fortified() && power.equals(Engine.control(s)) && !underSiege(s)) out.add(s);
    return out;
  }

  /** Maurice of Saxony (60): he changes sides; on the map his mercenaries change with him and they go to the nearest
   *  unoccupied friendly space; captured or off the map (removed in Winter), he comes back in a fortified space of his
   *  new side (Two-Player version). */
  static Command maurice(String pw) {
    final String was = mauriceSide(), now = "Protestant".equals(was) ? "Hapsburg" : "Protestant";
    final GamePiece p = maurice();
    Command c = Engine.set("Maurice", now).append(Setup.say("Maurice of Saxony changes sides: now " + Diplo.adj(now) + " (card 60)."));
    if (p != null && p.getMap() == Engine.map(Religion.EUROPE)) {
      final String at = String.valueOf(p.getProperty("LocationName"));
      final Data.Space s = Data.SPACES.get(at);
      int mercs = 0;
      if (s != null) {
        for (GamePiece g : Land.army(s, null, null)) {
          if (!"mercenary".equals(Land.kind(g)) || !Engine.name(g).startsWith(was + " ")) continue;
          mercs += Land.strength(g);
          final Command r = new RemovePiece(g);
          r.execute();
          c = c.append(r);
        }
      }
      c = c.append(Rulers.removeNamed(Engine.name(p)));
      final Data.Space to = s == null ? null : nearestFree(now, s.name);
      if (to == null) return c.append(Setup.say("No unoccupied " + Diplo.adj(now) + " space to go to: place Maurice by hand (card 60)."));
      c = c.append(Diplo.leader("Maurice of Saxony (" + now + ")", to)).append(Diplo.units(now + " mercenary", mercs, to));
      return c.append(Setup.say("Maurice" + (mercs > 0 ? " and " + mercs + " " + Diplo.adj(now) + " mercenaries" : "") + " go to " + to.name + " (card 60)."));
    }
    if (p != null) c = c.append(Rulers.removeNamed(Engine.name(p)));
    final List<Data.Space> f = fortifiedOf(now);
    if (f.isEmpty()) return c.append(Setup.say("No fortified " + Diplo.adj(now) + " space for Maurice: he stays off the map (card 60)."));
    if (f.size() == 1) return c.append(Diplo.leader("Maurice of Saxony (" + now + ")", f.get(0))).append(Setup.say("Maurice enters " + f.get(0).name + " (card 60)."));
    return c.append(Events.set("maurice", answerer(now, pw), "1", now));
  }

  /** "space" of each stack in an Italian-speaking space with more non-Papal mercenaries than Papal regulars in Rome (21.5). */
  static List<String> sackStacks() {
    final List<String> out = new ArrayList<>();
    final Data.Space rome = Data.SPACES.get("Rome");
    final int regs = regsOf(Land.army(rome, null, null), "Papacy");
    for (Data.Space s : Data.SPACES.values()) {
      if (!"Italian".equals(s.language) || s == rome) continue;
      final java.util.Map<String, Integer> m = new java.util.HashMap<>();
      for (GamePiece g : Land.army(s, null, false)) {
        if (!"mercenary".equals(Land.kind(g))) continue;
        final String o = Land.owner(g);
        if (!"Papacy".equals(o)) m.merge(o, Land.strength(g), Integer::sum);
      }
      for (java.util.Map.Entry<String, Integer> e : m.entrySet()) if (e.getValue() > regs) out.add(s.name + "|" + e.getKey());
    }
    return out;
  }

  static int regsOf(List<GamePiece> l, String power) {
    int n = 0;
    for (GamePiece g : l) if ("regular".equals(Land.kind(g)) && Engine.name(g).startsWith(power + " ")) n += Land.strength(g);
    return n;
  }

  /** Sack of Rome (95; 21.5): the stack fights the Papal regulars in Rome, no formation limit, the Papacy defending
   *  (1 extra die, wins ties), then goes home. Combat cards are not offered in this battle yet. */
  static Command sack(String k, Random rng) { return sack(k, rng, ""); }

  /** mods: the Combat cards declared (Combat window kind "sack"; card review S7). */
  static Command sack(String k, Random rng, String mods) {
    final String[] f = k.split("\\|");
    final Data.Space from = Data.SPACES.get(f[0]), rome = Data.SPACES.get("Rome");
    final String owner = f[1];
    final List<GamePiece> stack = Land.army(from, owner, false);
    final List<GamePiece> papal = new ArrayList<>();
    for (GamePiece g : Land.army(rome, null, null)) if ("regular".equals(Land.kind(g)) && Engine.name(g).startsWith("Papacy ")) papal.add(g);
    // the 2010 rules roll 1 die a unit only; the 500th adds the best leader's Battle Rating (21.5 step 2)
    final int au = Land.units(stack), pr = Land.units(papal), lead = Cards.originalEdition() ? 0 : Land.bestBattle(stack);
    final int xa = Combat.extra(mods, "A", owner, "field"), xd = Combat.extra(mods, "D", "Papacy", "field");
    final int ad = au + lead + xa, dd = (pr == 0 ? 1 : pr + 1) + xd;
    final int[] ar = Religion.roll(rng, ad, "Sack of Rome, attacker"), dr = Religion.roll(rng, dd, "Sack of Rome, Papal regulars");
    final int ah = Debate.hits(ar), dh = Debate.hits(dr);
    Command c = Setup.say("Sack of Rome: " + Diplo.adj(owner) + " stack from " + from.name + " attacks the Papal regulars in Rome (21.5): "
      + ad + " dice" + (lead > 0 ? " (leader +" + lead + ")" : "") + (xa > 0 ? " (cards +" + xa + ")" : "") + " " + java.util.Arrays.toString(ar) + ", " + ah + " hits; Papacy " + dd + " dice" + (xd > 0 ? " (cards +" + xd + ")" : "") + " "
      + java.util.Arrays.toString(dr) + ", " + dh + " hits.");
    // Papal hits fall as evenly as possible on the attacker's mercenaries and regulars (21.5 step 3)
    int left = Math.min(dh, au);
    final List<GamePiece> mercs = new ArrayList<>(), regs = new ArrayList<>();
    for (GamePiece g : stack) if ("mercenary".equals(Land.kind(g))) mercs.add(g); else if (Land.isUnit(g)) regs.add(g);
    final int lm = Math.min(Land.units(mercs), Math.max(left - Land.units(regs), (left + 1) / 2));
    if (lm > 0) c = c.append(Land.lose(mercs, lm, owner));
    if (left - lm > 0) c = c.append(Land.lose(regs, left - lm, owner));
    // hits on the Papacy: regulars first, then Papal mercenaries
    int ph = Math.min(ah, pr);
    if (ph > 0) c = c.append(Land.lose(papal, ph, "Papacy"));
    final int extra = ah - ph;
    if (extra > 0) {
      final List<GamePiece> pm = new ArrayList<>();
      for (GamePiece g : Land.army(rome, null, null)) if ("mercenary".equals(Land.kind(g)) && Engine.name(g).startsWith("Papacy ")) pm.add(g);
      if (!pm.isEmpty()) c = c.append(Land.lose(pm, Math.min(extra, Land.units(pm)), "Papacy"));
    }
    final boolean papacyWins = dh >= ah;
    if (papacyWins) return c.append(Setup.say("The Papacy holds Rome; the stack stays in " + from.name + " and the card goes to the discard pile (21.5 steps 4, 5)."));
    // Papal defeat (21.5 step 6)
    final int was = Engine.intProp("StPetersCP", 0), now = Math.max(0, was - 5);
    c = c.append(Engine.set("StPetersCP", String.valueOf(now))).append(Actions.track("St. Peter's CP", "Papacy St Peter's: " + now + " SPCP"));
    c = c.append(Setup.say("Rome is sacked: St. Peter's loses 5 of its accumulated CP, " + was + " to " + now + " (21.5 step 6)."));
    final GamePiece sack = Cards.find(95, "Discard Pile");
    if (sack != null) c = c.append(Cards.remove(sack));
    final List<GamePiece> h = Events.drawable("Papacy");
    java.util.Collections.shuffle(h, rng);
    final List<GamePiece> two = h.subList(0, Math.min(2, h.size()));
    if (two.isEmpty()) return c.append(Setup.say("The Papal hand has no card to draw."));
    if (!Engine.players().contains(owner) || two.size() == 1 && !Engine.players().contains(owner)) {
      for (GamePiece g : two) c = c.append(Response.discard(g));
      return c.append(Setup.say(two.size() + " card" + (two.size() > 1 ? "s" : "") + " drawn from the Papal hand and discarded: " + Diplo.adj(owner)
                                + " mercenaries take no card in this game (Two-Player Modified Cards)."));
    }
    final List<String> ids = new ArrayList<>();
    for (GamePiece g : two) { c = c.append(Events.toHand(owner, g)); ids.add(HisHands.isHidden(g) ? Cards.lastRef(owner) : Engine.name(g)); }
    c = c.append(Setup.say(owner + " draws " + two.size() + " card" + (two.size() > 1 ? "s" : "") + " from the Papal hand (21.5 step 6)."));
    if (two.size() == 1) return c;
    // 6.1: a Mandatory Event is never the card chosen for discard (card review E11)
    final List<GamePiece> may = new ArrayList<>();
    for (GamePiece g : two) if (!"Mandatory".equals(Cards.type(g))) may.add(g);
    if (may.size() == 2) return c.append(Events.set("sackkeep", owner, "1", String.join("~", ids)));
    if (may.isEmpty()) return c.append(Setup.say("Both cards are Mandatory Events: " + owner + " keeps both (6.1)."));
    return c.append(Response.discard(may.get(0))).append(Setup.say(owner + " keeps the Mandatory Event and discards the other card (21.5 step 6; 6.1)."));
  }

  /** Spaces under siege, as "space|besieger" (card 105). */
  static List<String> treacheryTargets() {
    final List<String> out = new ArrayList<>();
    for (String e : Engine.prop("Sieges").split(";")) {
      final String[] f = e.split(":");
      // a siege of a space the besieger already controls is over (an old entry): not a target (Mark, 2026-12-11: Buda)
      if (f.length == 2 && Data.SPACES.containsKey(f[0]) && !f[1].equals(Engine.control(Data.SPACES.get(f[0])))
          && !out.contains(f[0] + "|" + f[1])) out.add(f[0] + "|" + f[1]);
    }
    return out;
  }

  // ------------------------------------------------------------------ effects

  static Command unpaid(String k) {
    final String[] f = k.split("\\|");
    Command c = new NullCommand();
    int n = 0;
    for (GamePiece g : Land.army(where(f[0]), null, null)) {
      if (!"mercenary".equals(Land.kind(g)) || !Engine.name(g).startsWith(f[1] + " ")) continue;
      n += Land.strength(g);
      final Command r = new RemovePiece(g);
      r.execute();
      c = c.append(r);
    }
    return c.append(Setup.say("Unpaid Mercenaries: " + n + " " + Diplo.adj(f[1]) + " mercenar" + (n == 1 ? "y" : "ies") + " in " + f[0] + " leave play (card 106)."));
  }

  /** Who answers for a power: the power if it is a player's, else the player controlling it this turn, else the card's player. */
  static String answerer(String power, String fallback) {
    if (Engine.players().contains(power)) return power;
    for (String p : Engine.players()) if (Land.controls(p, power)) return p;
    return fallback;
  }

  static Command rebels(Data.Space s, String pw, Random rng) {
    final int[] r = Religion.roll(rng, 5);
    final int hits = Debate.hits(r);
    final String owner = Engine.control(s);
    Command c = Setup.say("City State Rebels in " + s.name + ": 5 dice " + java.util.Arrays.toString(r) + ", " + hits + " hit" + (hits == 1 ? "" : "s") + " (card 71).");
    final List<GamePiece> army = Land.army(s, null, null);
    final List<GamePiece> units = new ArrayList<>();
    for (GamePiece g : army) if (Land.isUnit(g)) units.add(g);
    final List<GamePiece> ships = new ArrayList<>();
    for (GamePiece g : Religion.at(s)) if (Engine.name(g).endsWith(" squadron") || Engine.name(g).endsWith(" corsair")) ships.add(g);
    int left = hits;
    final int land = Land.units(units);
    if (left > 0 && land > 0) { final int k = Math.min(left, land); c = c.append(Land.lose(units, k, owner)); left -= k; }
    for (GamePiece g : ships) { if (left <= 0) break; final Command rm = new RemovePiece(g); rm.execute(); c = c.append(rm).append(Setup.say(Engine.name(g) + " is eliminated.")); left--; }
    if (hits < land + ships.size()) return c.append(Setup.say(s.name + " holds out (card 71)."));
    // nothing left: leaders captured, control back to the home power (or its ally), 1 home regular (card 71; FAQ)
    for (GamePiece g : Land.army(s, null, null)) if (Land.isLeader(g)) c = c.append(Setup.say(Engine.name(g) + " is captured by " + pw + " (card 71).")).append(Land.toCard(g, pw));
    final boolean prot = Religion.protestant(s);
    for (GamePiece g : Religion.at(s)) if (Engine.name(g).endsWith(" control")) { final Command rm = new RemovePiece(g); rm.execute(); c = c.append(rm); }
    final String ally = Data.MAJORS.contains(s.home) ? "" : Minor.ally(s.home);
    final String now = "Independent".equals(s.home) ? "Independent" : ally.isEmpty() ? s.home : ally;
    if (!now.equals(s.home) || Land.ownKey(now, s)) {
      final GamePiece m = Religion.clone(now + (s.key() ? " key control" : " control"));
      if (m != null) c = c.append(Land.place(m, s));
    }
    if (prot) c = c.append(Religion.keepProtestant(s));
    c = c.append(Diplo.units(s.home + " regular", 1, s));
    return c.append(Setup.say(s.name + " rebels: control goes back to " + now + ", with 1 " + Diplo.adj(s.home) + " regular (card 71)."));
  }

  static Command trace(Data.Space s) {
    final GamePiece f = Religion.clone("Fortress");
    Command c = (f == null ? new NullCommand() : Land.place(f, s)).append(WarEvents.fortress(s));
    final String ctl = Engine.control(s);
    c = c.append(Setup.say("Trace Italienne: a fortress in " + s.name + " (card 104)."));
    if (!"Independent".equals(ctl) && !Religion.unrest(s)) c = c.append(Diplo.units(ctl + " regular", 1, s)).append(Setup.say("1 " + Diplo.adj(ctl) + " regular added."));
    return c;
  }

  // ------------------------------------------------------------------ the step

  static String title(String[] st) {
    switch (st[0]) {
      case "chateau": return "France: Patron of the Arts, discard a card";
      case "janissaries": return "Ottoman: Janissaries, " + st[2] + " regulars to place";
      case "hre": return "Hapsburg: Holy Roman Emperor, where does Charles V go?";
      case "prince": return st[1] + ": Machiavelli: The Prince, war on which power?";
      case "bull": return "Papacy: Papal Bull";
      case "bulldebate": return "Papacy: debate after the excommunication?";
      case "leipzig": return "Papacy: Leipzig Debate" + (st[3].isEmpty() ? ", zone" : " in the " + st[3] + " zone");
      case "hereistand": return "Protestant: Here I Stand, take a card";
      case "hisplay": return "Protestant: play " + st[3] + " now?";
      case "bourbon": return st[1] + ": Charles Bourbon, where?";
      case "rebels": return st[1] + ": City State Rebels, which key?";
      case "ransom": return st[1] + ": Ransom" + (st[3].isEmpty() ? ", which leader?" : ", where does " + st[3] + " go?");
      case "trace": return st[1] + ": Trace Italienne, where?";
      case "unpaid": return st[1] + ": Unpaid Mercenaries, which?";
      case "mercs": return st[1] + ": " + ("33".equals(st[3]) ? "Landsknechts" : "Swiss Mercenaries") + ", " + st[2] + " mercenar" + ("1".equals(st[2]) ? "y" : "ies") + " to place";
      case "mercelim": return st[1] + ": Landsknechts, eliminate " + st[2] + " mercenar" + ("1".equals(st[2]) ? "y" : "ies");
      case "maurice": return st[1] + ": where does Maurice of Saxony enter?";
      case "sack": return st[1] + ": Sack of Rome, which stack?";
      case "sackkeep": return st[1] + ": keep which card from the Papal hand?";
      case "treachery": return st[1] + ": Treachery!, which siege?";
      case "camp": return st[1] + ": Unsanitary Camp" + (st[3].isEmpty() ? ", which stack?" : ", lose " + st[2] + " more");
      default: {
        final String t = ForeignWar.title(st);
        if (t != null) return t;
        final String a = Arrivals.title(st);
        return a != null ? a : MoreEvents.title(st);
      }
    }
  }

  static boolean choices(String[] st, List<String[]> out) {
    switch (st[0]) {
      case "chateau":
        for (GamePiece p : Chateaux.discardable()) out.add(new String[] {"Discard " + Engine.name(p), "estep", "card", Engine.name(p)});
        return true;
      case "janissaries":
        for (Data.Space s : janissarySpaces()) out.add(new String[] {"1 regular in " + s.name, "estep", "space", s.name});
        return true;
      case "prince":
        for (String t : princeTargets(st[1])) out.add(new String[] {"War on " + t + (Cards.originalEdition() ? "" : ", then 2 CP"), "estep", "power", t});
        return true;
      case "hre": {
        final Data.Space from = Bonus.where("Charles V");
        final boolean alva = from != null && from == Bonus.where("Duke of Alva");
        for (Data.Space s : hreSpaces()) {
          out.add(new String[] {"Charles V to " + s.name, "estep", "space", s.name});
          if (alva && s != from) out.add(new String[] {"Charles V and the Duke of Alva to " + s.name, "estep", "space", s.name, "alva"});
        }
        return true;
      }
      case "bull":
        for (String r : bullReformers()) out.add(new String[] {"Excommunicate " + r, "estep", "reformer", r});
        for (String pw : bullRulers()) out.add(new String[] {"Excommunicate " + Engine.ruler(pw).name + " (" + pw + ")", "estep", "ruler", pw});
        return true;
      case "bulldebate":
        if (Debate.block("Papacy", st[3]).isEmpty()) out.add(new String[] {"Debate in the " + st[3] + " zone", "estep", "debate"});
        out.add(new String[] {"No debate", "estep", "done"});
        return true;
      case "leipzig":
        if (st[3].isEmpty()) {
          for (String z : Debate.ZONES) if (Debate.block("Papacy", z).isEmpty()) out.add(new String[] {"Debate in the " + z + " zone", "estep", "zone", z});
        }
        else {
          for (GamePiece p : Debate.pool(true, st[3], false)) out.add(new String[] {Debate.who(p) + " debates for the Papacy", "estep", "papal", Debate.who(p)});
          for (GamePiece p : Debate.pool(false, st[3], null)) {   // FAQ: the ban covers any one round (card review S4)
            out.add(new String[] {Debate.who(p) + " may not debate in the first round", "estep", "ban", Debate.who(p)});
            out.add(new String[] {Debate.who(p) + " may not debate in the second round", "estep", "ban2", Debate.who(p)});
          }
          out.add(new String[] {"Neither: debaters at random", "estep", "go"});
        }
        return true;
      case "hereistand":
        for (GamePiece p : Events.retrievable("Protestant")) out.add(new String[] {"Take " + Engine.name(p), "estep", "take", Engine.name(p)});
        out.add(new String[] {"Take nothing", "estep", "done"});
        return true;
      case "hisplay":
        out.add(new String[] {"Play it now (this impulse)", "estep", "play"});
        out.add(new String[] {"Hold it", "estep", "done"});
        return true;
      case "bourbon":
        for (Data.Space s : bourbonSpaces(st[1])) out.add(new String[] {"In " + s.name, "estep", "space", s.name});
        return true;
      case "rebels":
        for (Data.Space s : rebelTargets()) out.add(new String[] {s.name + " (held by " + Engine.control(s) + ")", "estep", "space", s.name});
        return true;
      case "ransom":
        if (st[3].isEmpty()) for (GamePiece g : captured()) out.add(new String[] {Engine.name(g), "estep", "leader", Engine.name(g)});
        else for (Data.Space s : ransomSpaces(Data.LEADERS.get(st[3]).power)) out.add(new String[] {"To " + s.name, "estep", "space", s.name});
        return true;
      case "trace":
        for (Data.Space s : traceSpaces()) out.add(new String[] {"Fortress in " + s.name, "estep", "space", s.name});
        return true;
      case "mercs":
        for (Data.Space s : mercSpaces(st[1])) out.add(new String[] {"1 " + Diplo.adj(st[1]) + " mercenary in " + s.name, "estep", "space", s.name});
        return true;
      case "mercelim":
        for (String k : mercChoices()) { final String[] f = k.split("\\|"); out.add(new String[] {"Eliminate 1 " + Diplo.adj(f[1]) + " mercenary in " + f[0], "estep", "unit", f[0], f[1]}); }
        return true;
      case "unpaid":
        for (String k : mercChoices()) { final String[] f = k.split("\\|"); out.add(new String[] {Diplo.adj(f[1]) + " mercenaries in " + f[0], "estep", "unit", f[0], f[1]}); }
        return true;
      case "maurice":
        for (Data.Space s : fortifiedOf(st[3])) out.add(new String[] {"In " + s.name, "estep", "space", s.name});
        return true;
      case "sack":
        for (String k : sackStacks()) { final String[] f = k.split("\\|"); out.add(new String[] {Diplo.adj(f[1]) + " stack in " + f[0], "estep", "unit", f[0], f[1]}); }
        return true;
      case "sackkeep":
        for (String n : st[3].split("~")) out.add(new String[] {"Keep " + Cards.label(st[1], n) + ", discard the other", "estep", "keep", n});
        return true;
      case "treachery":
        for (String k : treacheryTargets()) { final String[] f = k.split("\\|"); out.add(new String[] {f[0] + " (besieged by " + f[1] + ")", "estep", "unit", f[0], f[1]}); }
        return true;
      case "camp":
        if (st[3].isEmpty()) for (String k : campChoices()) { final String[] f = k.split("\\|"); out.add(new String[] {f[1] + " stack in " + f[0], "estep", "unit", f[0], f[1]}); }
        else for (String u : campLosses(st)) out.add(new String[] {"Lose 1 of " + u, "estep", "lose", u});
        return true;
      default: return ForeignWar.choices(st, out) || Arrivals.choices(st, out) || MoreEvents.choices(st, out);
    }
  }

  /** The counters the owner may take the next loss from: regulars while losses left equal the regulars still owed. */
  static List<String> campLosses(String[] st) {
    final String[] f = st[3].split(":");
    final int owed = Integer.parseInt(f[2]), left = Integer.parseInt(st[2]);
    final List<String> out = new ArrayList<>();
    for (GamePiece g : stack(f[0], f[1])) {
      if (left <= owed && !"regular".equals(Land.kind(g))) continue;
      if (!out.contains(Engine.name(g))) out.add(Engine.name(g));
    }
    return out;
  }

  /** Answers to these steps; null if the step is not one of these. */
  static Command act(String[] st, String[] a, Random rng) {
    final String what = a.length > 0 ? a[0] : "";
    final String arg = a.length > 1 ? a[1] : "";
    switch (st[0]) {
      case "chateau": return Chateaux.discard(arg);
      case "janissaries": {
        Data.Space s = Data.SPACES.get(arg);
        for (Data.Space w : janissarySpaces()) if (w.name.equals(arg)) s = w;   // a foreign war card's spot too
        if (!"space".equals(what) || s == null || !janissarySpaces().contains(s)) return Engine.refuse("Choose an Ottoman home space the Ottoman controls and not in unrest (not Algiers or a pirate haven), or an Ottoman foreign war card (card 1; FAQ).");
        final int left = Integer.parseInt(st[2]) - 1;
        if (Counters.room("Ottoman regular", s) < 1) {   // the counter mix is used up: nothing more can be placed (5)
          return Events.done().append(Setup.say("Janissaries: no Ottoman regulars are left in the counter mix; the rest are not placed (5; card 1)."));
        }
        Command c = Diplo.units("Ottoman regular", 1, s).append(Setup.say("Janissaries: 1 Ottoman regular in " + s.name + " (card 1)."));
        boolean more = false;
        for (Data.Space t : janissarySpaces()) if (Counters.room("Ottoman regular", t) > 0) { more = true; break; }
        if (left > 0 && !more) return c.append(Events.done()).append(Setup.say("Janissaries: the counter mix is used up; the rest are not placed (5; card 1)."));
        return c.append(left > 0 ? Events.set("janissaries", "Ottoman", String.valueOf(left), "") : Events.done());
      }
      case "prince": {
        if (!"power".equals(what) || !princeTargets(st[1]).contains(arg)) return Engine.refuse("Choose a major power " + st[1] + " may declare war on (card 40; 9.6).");
        final boolean orig = Cards.originalEdition();   // the 2010 card: the free war only, no CP after it
        Command c = Events.done().append(Diplo.warMarker(st[1], arg)).append(Engine.set("CP", orig ? "0" : "2"))
                      .append(Setup.say("Machiavelli: The Prince: " + st[1] + " declares war on " + arg + " at no cost"
                                        + (orig ? " (card 40, original edition; 9.6)." : ", then has 2 CP (card 40; 9.6).")));
        return c.append(Naval.atWar(st[1], arg));   // squadrons in the same sea zone fight at once (9.6)
      }
      case "hre": {
        final Data.Space s = Data.SPACES.get(arg);
        if (!"space".equals(what) || s == null || !hreSpaces().contains(s)) return Engine.refuse("Choose a Hapsburg home space the Hapsburgs control, not in unrest and free of enemy units (card 2).");
        final Data.Space from = Bonus.where("Charles V");
        final Command gw = Response.offer("hre", "Hapsburg", s.name, a.length > 2 ? a[2] : "");   // Gout may stop the move (card 32)
        if (gw != null) return gw;
        Command c = Events.done();
        final List<String> moved = new ArrayList<>(List.of("Charles V"));
        for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
          final String n = Engine.name(g);
          if ("Charles V".equals(n)) c = c.append(Land.place(g, s));
          else if ("Duke of Alva".equals(n) && a.length > 2 && "alva".equals(a[2]) && from != null && from == Bonus.where("Duke of Alva")) { c = c.append(Land.place(g, s)); moved.add(n); }
        }
        return c.append(Engine.set("CP", "5")).append(Setup.say("Holy Roman Emperor: " + String.join(" and ", moved) + (from == s ? " stay in " : " move to ") + s.name + "; the Hapsburgs have 5 CP (card 2)."));
      }
      case "bull": {
        if ("ruler".equals(what) && bullRulers().contains(arg)) return excommunicateRuler(arg);
        if (!"reformer".equals(what) || !bullReformers().contains(arg)) return Engine.refuse("Choose a reformer on the map not excommunicated before, or a ruler the Papacy has grounds against (21.5).");
        if ("Cranmer".equals(arg)) {   // Thomas Cromwell may cancel it (card 115; card review E5)
          final Command o = Response.offer("bull", "Papacy", arg);
          if (o != null) return Events.done().append(o);
        }
        return excommunicateReformer(arg);
      }
      case "bulldebate": {
        if ("done".equals(what)) return Events.done().append(Setup.say("The Papacy calls no debate."));
        final Command d = Debate.call("Papacy", st[3], rng);
        return Engine.refused.isEmpty() ? Events.done().append(d) : d;
      }
      case "leipzig": {
        if (st[3].isEmpty()) {
          if (!"zone".equals(what) || !Debate.ZONES.contains(arg) || !Debate.block("Papacy", arg).isEmpty()) return Engine.refuse("Choose a zone where the Papacy may call a debate (18.5).");
          return Events.set("leipzig", "Papacy", "1", arg);
        }
        if ("papal".equals(what)) Debate.forced = arg;
        else if ("ban".equals(what)) Debate.banned = arg;
        else if ("ban2".equals(what)) Debate.banned2 = arg;
        else if (!"go".equals(what)) return Engine.refuse("Choose a Papal debater, a Protestant debater to keep out of the first round, or neither (card 6).");
        final Command d = Debate.call("Papacy", st[3], rng);
        Debate.forced = "";
        Debate.banned = "";
        Debate.banned2 = "";
        return Engine.refused.isEmpty() ? Events.done().append(d) : d;
      }
      case "hereistand": {
        if ("done".equals(what)) return Events.done().append(Setup.say("The Protestant takes nothing."));
        for (GamePiece p : Events.retrievable("Protestant")) {
          if (arg.equals(Engine.name(p))) {
            return Events.toHand("Protestant", p).append(Setup.say("Here I Stand: the Protestant takes " + arg + " from the discard pile (card 7; 6.2)."))
                         .append(Events.set("hisplay", "Protestant", "1", arg));
          }
        }
        return Engine.refuse("That card can't be taken (6.2: no Mandatory Event, none the Protestant played this turn).");
      }
      case "hisplay":
        if ("done".equals(what)) return Events.done().append(Setup.say("The Protestant holds " + st[3] + "."));
        if ("play".equals(what)) {
          return Events.done().append(Engine.set("Played", "")).append(Engine.set("CP", "0")).append(Engine.set("OnlyCard", st[3]))
                       .append(Setup.say("The Protestant plays " + st[3] + " this impulse, for CP or as its event (card 7)."));
        }
        return Engine.refuse("Play it now or hold it (card 7).");
      case "bourbon": {
        final Data.Space s = Data.SPACES.get(arg);
        if (!"space".equals(what) || s == null || !bourbonSpaces(st[1]).contains(s)) return Engine.refuse(bourbonWhere());
        final boolean cav = "Ottoman".equals(st[1]) && !Engine.twoPlayer();                       // the Ottoman gets cavalry (card 70)
        Command c = Events.done();
        if (!st[1].equals(Engine.control(s))) c = c.append(Land.control(st[1], s));                // next to Lyon: control comes with them
        // the Renegade leader is the playing power's until he leaves (card 70); Mark's game 26121602: as an independent he
        // made Calais "hold an enemy", so England had no line of communication to Brussels
        return c.append(Engine.set("Renegade", st[1])).append(Diplo.leader("Renegade leader", s)).append(Diplo.units(st[1] + (cav ? " cavalry" : " mercenary"), 3, s))
                .append(Setup.say("Charles Bourbon: the Renegade leader and 3 " + Diplo.adj(st[1]) + (cav ? " cavalry" : " mercenaries") + " enter " + s.name + "; he leaves at the end of the turn (card 70)."));
      }
      case "rebels": {
        final Data.Space s = Data.SPACES.get(arg);
        if (!"space".equals(what) || s == null || !rebelTargets().contains(s)) return Engine.refuse("Choose a captured key not under siege (card 71).");
        final Command o = Response.offer("rebels", st[1], s.name);   // Landsknechts, Swiss Mercenaries before the dice (FAQ)
        if (o != null) return Events.done().append(o);
        return Events.done().append(rebels(s, st[1], rng));
      }
      case "ransom": {
        if (st[3].isEmpty()) {
          GamePiece l = null;
          for (GamePiece g : captured()) if (arg.equals(Engine.name(g))) l = g;
          if (!"leader".equals(what) || l == null) return Engine.refuse("Choose a captured leader (card 91).");
          final String pw = Data.LEADERS.get(arg).power;
          if (ransomSpaces(pw).isEmpty()) return Events.done().append(Setup.say(arg + " has no home fortified space free to return to (card 91)."));
          return Events.set("ransom", answerer(pw, st[1]), "1", arg).append(Setup.say(arg + " is ransomed; " + answerer(pw, st[1]) + " chooses where he goes (card 91)."));
        }
        final Data.Space s = Data.SPACES.get(arg);
        if (!"space".equals(what) || s == null || !ransomSpaces(Data.LEADERS.get(st[3]).power).contains(s)) return Engine.refuse("Choose one of his home fortified spaces offered (card 91).");
        for (GamePiece g : captured()) if (st[3].equals(Engine.name(g))) return Events.done().append(Land.place(g, s)).append(Setup.say(st[3] + " returns to " + s.name + " (card 91)."));
        return Events.done();
      }
      case "trace": {
        final Data.Space s = Data.SPACES.get(arg);
        if (!"space".equals(what) || s == null || !traceSpaces().contains(s)) return Engine.refuse("Choose an unfortified space without another power's units (card 104).");
        return Events.done().append(trace(s));
      }
      case "mercs": {
        final Data.Space s = Data.SPACES.get(arg);
        final String card = "33".equals(st[3]) ? "Landsknechts" : "Swiss Mercenaries";
        if (!"space".equals(what) || s == null || !mercSpaces(st[1]).contains(s)) {
          return Engine.refuse("Choose a space already holding " + Diplo.adj(st[1]) + " land units, not under siege or in unrest (card " + st[3] + "; FAQ; 17).");
        }
        final int left = Integer.parseInt(st[2]) - 1;
        Command c = Diplo.units(st[1] + " mercenary", 1, s).append(Setup.say(card + ": 1 " + Diplo.adj(st[1]) + " mercenary in " + s.name + " (card " + st[3] + ")."));
        if (left > 0 && mercSpaces(st[1]).isEmpty()) {
          return c.append(Events.done()).append(Setup.say(card + ": the counter mix is used up; the rest are not placed (17; card " + st[3] + ")."));
        }
        return c.append(left > 0 ? Events.set("mercs", st[1], String.valueOf(left), st[3]) : Events.done());
      }
      case "mercelim": {
        if (!"unit".equals(what) || a.length < 3 || !mercChoices().contains(a[1] + "|" + a[2])) return Engine.refuse("Choose mercenaries on the map (card 33).");
        final int left = Integer.parseInt(st[2]) - 1;
        Command c = mercLose(where(a[1]), a[2]).append(Setup.say("Landsknechts: 1 " + Diplo.adj(a[2]) + " mercenary in " + a[1] + " is eliminated (card 33)."));
        if (left > 0 && mercChoices().isEmpty()) return c.append(Events.done()).append(Setup.say("Landsknechts: no other mercenaries are on the map (card 33)."));
        return c.append(left > 0 ? Events.set("mercelim", st[1], String.valueOf(left), "") : Events.done());
      }
      case "unpaid":
        if (!"unit".equals(what) || a.length < 3 || !mercChoices().contains(a[1] + "|" + a[2])) return Engine.refuse("Choose one power's mercenaries in one space (card 106).");
        return Events.done().append(unpaid(a[1] + "|" + a[2]));
      case "maurice": {
        final Data.Space s = Data.SPACES.get(arg);
        if (!"space".equals(what) || s == null || !fortifiedOf(st[3]).contains(s)) return Engine.refuse("Choose a fortified space of his side (card 60).");
        return Events.done().append(Diplo.leader("Maurice of Saxony (" + st[3] + ")", s)).append(Setup.say("Maurice enters " + s.name + " (card 60)."));
      }
      case "sack":
        if (!"unit".equals(what) || a.length < 3 || !sackStacks().contains(a[1] + "|" + a[2])) return Engine.refuse("Choose a stack offered (21.5).");
        return Events.done().append(Combat.start("sack", a[2], a[1], ""));   // Combat cards first (21.5: a field battle)
      case "sackkeep": {
        final List<String> two = java.util.Arrays.asList(st[3].split("~"));
        if (!"keep".equals(what) || !two.contains(arg)) return Engine.refuse("Keep one of the two cards (21.5).");
        Command c = Events.done();
        for (String r : two) {
          final GamePiece g = r.equals(arg) ? null : Cards.byRef(st[1], r);
          if (g != null) c = c.append(Response.discard(g));
        }
        return c.append(Setup.say(st[1] + " keeps one card and discards the other (21.5 step 6)."));
      }
      case "treachery": {
        if (!"unit".equals(what) || a.length < 3 || !treacheryTargets().contains(a[1] + "|" + a[2])) return Engine.refuse("Choose a space under siege (card 105).");
        return Events.done().append(Engine.set("Treachery", a[1])).append(Setup.say("Treachery!: " + a[2] + " assaults " + a[1] + " at once (card 105)."))
                     .append(Land.assault(a[2], Data.SPACES.get(a[1]), rng));
      }
      case "camp": {
        if (st[3].isEmpty()) {
          if (!"unit".equals(what) || a.length < 3 || !campChoices().contains(a[1] + "|" + a[2])) return Engine.refuse("Choose one power's stack (card 107).");
          final List<GamePiece> l = stack(a[1], a[2]);
          final int n = Land.units(l), loss = (n + 2) / 3, owed = Math.min((loss + 1) / 2, regulars(l));
          final String who = answerer(a[2], st[1]);
          return Events.set("camp", who, String.valueOf(loss), a[1] + ":" + a[2] + ":" + owed)
                       .append(Setup.say("Unsanitary Camp: " + a[2] + " in " + a[1] + " loses " + loss + " of " + n + " units, at least " + owed
                                         + " of them regulars; " + who + " chooses (card 107)."));
        }
        if (!"lose".equals(what) || !campLosses(st).contains(arg)) return Engine.refuse("Choose a unit offered: at least half the losses are regulars (card 107).");
        final String[] f = st[3].split(":");
        final int owed = Math.max(0, Integer.parseInt(f[2]) - (arg.contains(" regular ") ? 1 : 0)), left = Integer.parseInt(st[2]) - 1;
        Command c = DiploEvents.lose(where(f[0]), arg).append(Setup.say("Unsanitary Camp: 1 unit of " + arg + " in " + f[0] + " is lost."));
        if (left <= 0 || stack(f[0], f[1]).isEmpty()) return c.append(Events.done());
        return c.append(Events.set("camp", st[1], String.valueOf(left), f[0] + ":" + f[1] + ":" + owed));
      }
      default: {
        final Command m = ForeignWar.act(st, a);
        if (m != null) return m;
        final Command r = Arrivals.act(st, a);
        return r != null ? r : MoreEvents.act(st, a);
      }
    }
  }
}
