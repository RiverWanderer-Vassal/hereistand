// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Main-deck events played in an impulse (11), each carried out as the card's text says (card texts from the
 * 500th Anniversary cards, checked against the card manifest; Two-Player changes from the Scenario Book). Religious
 * attempts go through the Attempts property (Religion), space flips through its Flip kinds, and a step that needs a
 * choice is held in the global property EventStep: kind|who|count|extra, offered on the Turn menu.
 * Events not listed here are still made on the board by the players, as the log says.
 */
final class Events {
  private Events() { }

  static final String ALL_ZONES = "German,French,English,Italian,Spanish";

  static String[] step() {
    final String p = Engine.prop("EventStep");
    return p.isEmpty() ? null : p.split("\\|", -1);
  }

  static Command set(String... f) { return Engine.set("EventStep", String.join("|", f)); }

  static Command done() {
    final Command c = Engine.set("EventStep", "");
    // a Response card's event (Landsknechts, Swiss Mercenaries) played into a window: the window goes on (Response.resume)
    final String r = Engine.prop("ResumeRespond");
    if (r.isEmpty()) return c;
    return c.append(Engine.set("ResumeRespond", "")).append(Response.resume(r));
  }

  // ------------------------------------------------------------------ helpers

  /** A debater in play by name, or null. */
  static GamePiece debater(String name) {
    for (GamePiece p : Debate.inGame()) if (name.equals(Debate.who(p))) return p;
    return null;
  }

  static boolean uncommitted(String name) {
    final GamePiece p = debater(name);
    return p != null && !Debate.committed(p) && !isOffMap(name);
  }

  /** Reformers and debaters off the map for the rest of the turn (Calvin Expelled, card 45; excommunication, 21.5). */
  static boolean isOffMap(String name) { return Arrays.asList(Engine.prop("OffMap").split(",")).contains(name); }

  static Command offMap(String name) {
    Command c = commit(name);
    for (GamePiece p : Engine.pieces(Engine.map(Religion.EUROPE))) if ((name + " (reformer)").equals(Engine.name(p))) { final Command r = new RemovePiece(p); r.execute(); c = c.append(r); }
    final String o = Engine.prop("OffMap");
    return c.append(Engine.set("OffMap", o.isEmpty() ? name : o + "," + name));
  }

  /** At the next Card Draw Phase they come back, each reformer to his home space (8.2; card 45; 21.5). */
  static Command returnOffMap() {
    if (Engine.prop("OffMap").isEmpty()) return new NullCommand();
    Command c = new NullCommand();
    for (String n : Engine.prop("OffMap").split(",")) {
      final Data.Space g = Data.SPACES.get(Military.REFORMER_HOME.getOrDefault(n, ""));
      final GamePiece r = Religion.clone(n + " (reformer)");
      if (r != null && g != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(r, new Point(g.x, g.y)));
      c = c.append(Setup.say(n + " returns: his reformer to " + (g == null ? "the map" : g.name) + ", his debater to play (8.2)."));
    }
    return c.append(Engine.set("OffMap", ""));
  }

  static Command commit(String name) {
    final GamePiece p = debater(name);
    return p == null || Debate.committed(p) ? new NullCommand() : Debate.commit(p).append(Setup.say(name + " is committed."));
  }

  /** Main-deck cards that may be drawn at random from a hand: never a Home card (6.1; FAQ). */
  static List<GamePiece> drawable(String pw) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece p : DiploEvents.mainHand(pw)) if (!Data.HOME.containsKey(Engine.cardNumber(p))) out.add(p);
    return out;
  }

  /** Cards a player may choose to discard from that hand: never a Home card or a Mandatory Event (6.1; card review E11). */
  static List<GamePiece> discardable(String pw) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece p : drawable(pw)) if (HisHands.isHidden(p) || !"Mandatory".equals(Cards.type(p))) out.add(p);
    return out;
  }

  /** A card at random from that hand to the discard pile (a Mandatory Event drawn this way is not triggered, 6.1). */
  static Command randomDiscard(String from, String why) {
    final List<GamePiece> h = drawable(from);
    if (h.isEmpty()) return Setup.say(why + ": " + Data.the(from) + " has no card that can be drawn.");
    final GamePiece[] p = {h.get(Engine.rng().nextInt(h.size()))};
    final Command c = Cards.discardShown(p[0], p);
    return c.append(Setup.say(why + ": " + Engine.name(p[0]) + " is drawn at random from " + Data.the(from) + "'s hand and discarded."));
  }

  static Command vp(String pw, int n, String why) {
    return Engine.set("EventVP " + pw, String.valueOf(Engine.intProp("EventVP " + pw, 0) + n))
                 .append(Setup.say(pw + " gains " + n + " VP (" + why + ")."));
  }

  static Command attempts(String kind, String zones, int n, String flags, String text) {
    return Engine.set("Attempts", kind + "|" + zones + "|" + n + "|" + flags).append(Setup.say(text));
  }

  /** Spaces with land or naval units (12.4: unrest goes only in an unoccupied space). */
  static boolean occupied(Data.Space s) {
    for (GamePiece p : Religion.at(s)) {
      final String n = Engine.name(p);
      if (Land.isUnit(p) || n.endsWith(" squadron") || n.endsWith(" corsair") || "Knights of St. John".equals(n)) return true;
      if (Land.isLeader(p) || Naval.isNavalLeader(p)) return true;   // 12.4: "(or leaders)"
    }
    return false;
  }

  static Command unrest(Data.Space s) {
    final GamePiece u = Religion.clone("Unrest");
    return u == null ? new NullCommand() : Engine.map(Religion.EUROPE).placeOrMerge(u, new Point(s.x, s.y));
  }

  /** Steps from a space over land connections (passes included). */
  static Map<String, Integer> distances(String from) {
    final Map<String, Integer> d = new HashMap<>();
    final ArrayDeque<String> q = new ArrayDeque<>();
    d.put(from, 0);
    q.add(from);
    while (!q.isEmpty()) {
      final String x = q.poll();
      for (String n : Data.SPACES.get(x).adjacent) if (Data.SPACES.containsKey(n) && !d.containsKey(n)) { d.put(n, d.get(x) + 1); q.add(n); }
    }
    return d;
  }

  /** Records a card a power played as an Event, Response or Combat card this turn (6.2: it may not be retrieved). */
  static Command record(String pw, int card) {
    final String s = Engine.prop("PlayedThisTurn");
    return Engine.set("PlayedThisTurn", (s.isEmpty() ? "" : s + ",") + pw + ":" + card);
  }

  /** Cards this power may take from the discard pile (6.2): no Mandatory Event, none it played this turn. */
  static List<GamePiece> retrievable(String pw) {
    final List<GamePiece> out = new ArrayList<>();
    final List<String> mine = Arrays.asList(Engine.prop("PlayedThisTurn").split(","));
    for (GamePiece p : Cards.pile("Discard Pile")) {
      if ("Mandatory".equals(Cards.type(p))) continue;
      if (Data.HOME.containsKey(Engine.cardNumber(p))) continue;   // Home cards go back to their power, never retrieved (6.1)
      if (mine.contains(pw + ":" + Engine.cardNumber(p))) continue;
      out.add(p);
    }
    return out;
  }

  static Command toHand(String pw, GamePiece p) { return Cards.toHand(pw, p); }

  // ------------------------------------------------------------------ playing

  /** Why this event can't be played now, or "" (the card's condition; 18.3: "only playable if" the debater is uncommitted). */
  static String block(int n, String pw) {
    switch (n) {
      case 39: return uncommitted("Melanchthon") ? "" : "Augsburg Confession needs Melanchthon uncommitted (card 39).";
      case 41:
        return (uncommitted("Luther") || uncommitted("Melanchthon")) && (uncommitted("Zwingli") || uncommitted("Oekolampadius")) ? ""
               : "Marburg Colloquy needs Luther or Melanchthon and Zwingli or Oekolampadius uncommitted (card 41).";
      case 44: return uncommitted("Cop") ? "" : "Affair of the Placards needs Cop uncommitted (card 44).";
      case 45: return debater("Calvin") != null && !isOffMap("Calvin") ? "" : "Calvin is not in play (card 45).";
      case 46: return uncommitted("Calvin") ? "" : "Calvin's Institutes needs Calvin uncommitted (card 46).";
      case 55: return "true".equals(Engine.prop("SocietyOfJesus")) ? "" : "Jesuit Education needs the Society of Jesus played first (card 55).";
      case 62: return uncommitted("Cranmer") ? "" : "Book of Common Prayer needs Cranmer uncommitted (card 62).";
      case 65: return uncommitted("Luther") ? "" : "A Mighty Fortress needs Luther uncommitted (card 65).";
      case 85: return uncommitted("Luther") ? "" : "Katherina Bora needs Luther uncommitted (card 85).";
      default: return Military.block(n, pw);
    }
  }

  /** Carries out the event; null if it is not one of these (the players make it on the board). */
  static Command start(int n, String pw, Random rng) {
    switch (n) {
      case 11:
        // "If played by England, English player draws 1 extra card after the Counter Reformation attempts." (card review E6)
        return attempts("Counter Reformation", ALL_ZONES, 3, "England".equals(pw) && !Engine.twoPlayer() ? "defender" : "",
                        "Defender of the Faith: the Papacy makes 3 Counter Reformation attempts in all language zones" + ("England".equals(pw) ? "; then England draws 1 card" : "") + " (card 11).");
      case 15:
        return Engine.set("SocietyOfJesus", "true").append(jesuitStep("Society of Jesus: the Papacy places 2 Jesuit universities in Catholic spaces; it may now found more (card 15)."));
      case 17:
        return set("trent", "Papacy", "4", "").append(Setup.say("Council of Trent: the Papacy chooses up to 4 uncommitted debaters, then the Protestant up to 2 (card 17)."))
               .append(skipIfStuck());
      case 39:
        return commit("Melanchthon").append(Engine.set("Augsburg", "true")).append(turnEffect("Augsburg Confession active"))
               .append(Setup.say("Augsburg Confession: for the rest of the turn, -1 to each Papal roll in Counter Reformation attempts,"
                                 + " and 1 less die when the Papacy calls a debate (card 39)."));
      case 41: return set("marburg", "Protestant", "0", "").append(Setup.say("Marburg Colloquy: the Protestant commits 1 debater from each pair (card 41).")).append(marburgAuto());
      case 43: return zwingli();
      case 44:
        return commit("Cop").append(attempts("Reformation", "French", 4, "", "Affair of the Placards: 4 Reformation attempts in the French language zone (card 44)."));
      case 45: return calvinExpelled();
      case 46:
        return commit("Calvin").append(attempts("Reformation", "French", 5, "plus1",
                "Calvin's Institutes: 5 Reformation attempts in the French language zone, +1 to each Protestant die there (card 46)."));
      case 47: return copernicus(pw);
      case 51: return vp(pw, 1, "Michael Servetus, card 51").append(randomDiscard("Protestant", "Michael Servetus"));
      case 52: {
        final int[] r = Religion.roll(rng, 2);
        final int t = r[0] + r[1];
        Command c = Setup.say("Michelangelo: the Papacy rolls " + Arrays.toString(r) + ", " + t + " CP to St. Peter's (card 52).");
        for (int i = 0; i < t; i++) c = c.append(Actions.stPeters());
        return c;
      }
      case 55: return jesuitStep("Jesuit Education: the Papacy places 2 Jesuit universities in Catholic spaces (card 55).");
      case 56: return inquisition();
      case 57: {
        if (leaderOnMap("Philip of Hesse") == null) return randomDiscard("Protestant", "Philip of Hesse's Bigamy (Philip is not in play)");
        if (drawable("Protestant").isEmpty()) return removePhilip();
        return set("philip", "Protestant", "1", "").append(Setup.say("Philip of Hesse's Bigamy: the Protestant removes Philip of Hesse or discards a card at random (card 57)."));
      }
      case 61:
        return attempts("Counter Reformation", "English", 3, "", "Mary Defies Council: the Papacy makes 3 Counter Reformation attempts in the English language zone (card 61).");
      case 62:
        return commit("Cranmer").append(attempts("Reformation", "English", 4, "englishhome,bcp-" + pw,
                "Book of Common Prayer: 4 Reformation attempts in English home spaces, Calais included (card 62)."));
      case 63:
        if (!Engine.twoPlayer())   // the six-player card: England draws 2, then 3 attempts (card review E1)
          return Diplo.drawMain("England", 2).append(Setup.say("Dissolution of the Monasteries: England draws 2 cards (card 63)."))
                 .append(attempts("Reformation", "English", 3, "", "Dissolution of the Monasteries: 3 Reformation attempts in the English language zone (card 63)."));
        return randomDiscard("Papacy", "Dissolution of the Monasteries")
               .append(attempts("Reformation", "English", 3, "", "Dissolution of the Monasteries: 3 Reformation attempts in the English language zone (card 63; Two-Player)."));
      case 64: return unrestStep(pw, "pilgrimage", 5, "Pilgrimage of Grace: unrest on up to 5 unoccupied English home spaces (card 64).");
      case 65:
        return commit("Luther").append(attempts("Reformation", "German", 6, "", "A Mighty Fortress: 6 Reformation attempts in the German language zone (card 65)."));
      case 67: return flips("anabaptists", "Catholic", 2, "Anabaptists: the Papacy converts 2 unoccupied Protestant spaces that are not electorates (card 67).");
      case 75:
        return Engine.turn() <= 2
          ? attempts("Reformation", ALL_ZONES, 4, "", "Erasmus (Turn 1 or 2): 4 Reformation attempts in all language zones (card 75).")
          : attempts("Counter Reformation", ALL_ZONES, 4, "", "Erasmus (Turn 3 or later): the Papacy makes 4 Counter Reformation attempts in all language zones (card 75).");
      case 78: return frederick();
      case 79: {
        final String f = Engine.prop("Fuggers");
        return Engine.set("Fuggers", f.isEmpty() ? pw : f + "," + pw).append(Diplo.drawMain(pw, 2))
               .append(Setup.say("Fuggers: " + pw + " draws 1 card less next turn (card 79)."));
      }
      case 81: {
        final List<GamePiece> h = drawable("Protestant");
        if (h.isEmpty()) return Setup.say("Indulgence Vendor: the Protestant has no card that can be drawn (card 81).");
        final GamePiece[] p = {h.get(rng.nextInt(h.size()))};
        Command c = Cards.discardShown(p[0], p);
        final int cp = Worms.cp(p[0]);
        c = c.append(Setup.say("Indulgence Vendor: " + Engine.name(p[0]) + " is drawn from the Protestant hand: "
                                                          + cp + " CP to St. Peter's; the card is discarded (card 81)."));
        for (int i = 0; i < cp; i++) c = c.append(Actions.stPeters());
        return c;
      }
      case 85:
        return commit("Luther").append(attempts("Reformation", ALL_ZONES, 5, "", "Katherina Bora: 5 Reformation attempts in all language zones (card 85)."));
      case 88: return unrestStep(pw, "peasants", 5, "Peasants' War: unrest on up to 5 unoccupied German-speaking spaces (card 88).");
      case 90:
        return Engine.set("PrintingPress", "true").append(turnEffect("Printing Press active"))
               .append(attempts("Reformation", ALL_ZONES, 3, "", "Printing Press: 1 extra die in Reformation attempts for the rest of the turn;"
                                + " 3 Reformation attempts in all language zones now (card 90)."));
      default: return Military.start(n, pw, rng);
    }
  }

  // ------------------------------------------------------------------ the events with steps

  static Command jesuitStep(String text) {
    return set("jesuit", "Papacy", "2", "").append(Setup.say(text)).append(skipIfStuck());
  }

  static List<Data.Space> jesuitChoices() {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if (!Religion.protestant(s) && !Religion.jesuit(s)) out.add(s);
    return out;
  }

  static Command unrestStep(String pw, String kind, int n, String text) {
    return set("unrest", pw, String.valueOf(n), kind).append(Setup.say(text)).append(skipIfStuck());
  }

  /** Spaces that may take unrest for this kind: Peasants' War, Pilgrimage of Grace, or Book of Common Prayer. */
  static List<Data.Space> unrestChoices(String kind) {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (Religion.unrest(s)) continue;
      switch (kind) {
        case "peasants": if ("German".equals(s.language) && !occupied(s)) out.add(s); break;
        case "pilgrimage": if ("England".equals(s.home) && !occupied(s)) out.add(s); break;
        case "bcp": if ("England".equals(s.home) && !Religion.protestant(s)) out.add(s); break;   // may be occupied (12.4; FAQ)
        case "gabelle": if ("France".equals(s.home) && !occupied(s)) out.add(s); break;           // card 80
        case "janrebel": if ("Ottoman".equals(s.home) && !occupied(s)) out.add(s); break;         // card 82
        case "communeros": if ("Spanish".equals(s.language) && !occupied(s)) out.add(s); break;   // card 94
        case "cloth":                                                                               // card 72
          if ((WarEvents.CLOTH_SPACES.contains(s.name) || "Hapsburg".equals(s.home) && List.of("German", "Italian").contains(s.language)) && !occupied(s)) out.add(s);
          break;
        default:
          if (kind.startsWith("bull ") && kind.substring(5).equals(s.home) && !Religion.protestant(s) && !occupied(s)) out.add(s);   // Papal Bull, 21.5
          break;
      }
    }
    return out;
  }

  /** Book of Common Prayer, after its attempts: 1-2 nothing, 3-4 one space, 5 two, 6 every Catholic English home space. */
  static Command afterAttempts(String flags) {
    for (String f : flags.split(",")) {
      if ("marydebate".equals(f)) return Rulers.maryDebate(Engine.rng());
      if ("defender".equals(f)) return Diplo.drawMain("England", 1).append(Setup.say("Defender of the Faith: England draws 1 card (card 11)."));
      if (!f.startsWith("bcp-")) continue;
      final String pw = f.substring(4);
      final int r = Religion.die(Engine.rng(), "event");
      final int n = r <= 2 ? 0 : r <= 4 ? 1 : r == 5 ? 2 : 99;
      Command c = Setup.say("Book of Common Prayer: the die is " + r + (n == 0 ? ", no further effect." : n == 99
        ? ": unrest in every Catholic English home space." : ": unrest in " + n + " Catholic English home space" + (n > 1 ? "s" : "") + ", chosen by " + pw + ".") + " (card 62)");
      if (n == 0) return c;
      if (n == 99) { for (Data.Space s : unrestChoices("bcp")) c = c.append(unrest(s)); return c; }
      return c.append(set("unrest", pw, String.valueOf(n), "bcp")).append(skipIfStuck());
    }
    return new NullCommand();
  }

  /** Space flips by an event, through Religion's Flip kinds; made at once when there is no choice. */
  static Command flips(String kind, String side, int n, String text) {
    Command c = Setup.say(text);
    c = c.append(Engine.set("Attempts", "Flip|" + ALL_ZONES + "|" + n + "|" + side + "|" + kind));
    final List<Data.Space> t = Religion.targets();
    if (t.isEmpty()) return c.append(Engine.set("Attempts", "")).append(Setup.say("No space can be converted."));
    if (t.size() <= n) {
      c = c.append(Engine.set("Attempts", ""));
      for (Data.Space s : t) c = c.append(Religion.flip(s, "Protestant".equals(side))).append(Setup.say(s.name + " becomes " + side + "."));
    }
    return c;
  }

  /** Frederick the Wise (78): the two Catholic German-speaking spaces nearest Wittenberg; the Protestant picks between equals. */
  static Command frederick() {
    Command c = Setup.say("Frederick the Wise: the 2 Catholic German-speaking spaces nearest Wittenberg become Protestant (card 78).");
    int left = 2;
    while (left > 0) {
      final List<Data.Space> near = fredNearest();
      if (near.isEmpty()) break;
      if (near.size() > left) {
        c = c.append(Engine.set("Attempts", "Flip|German|" + left + "|Protestant|frederick"));
        c = c.append(Setup.say("The Protestant chooses between " + near.size() + " spaces as near: " + names(near) + "."));
        left = 0;
        break;
      }
      for (Data.Space s : near) c = c.append(Religion.flip(s, true));   // Religion.flip says it (Fable review L3)
      left -= near.size();
    }
    return c.append(wartburgBack());
  }

  static Command wartburgBack() {
    final GamePiece w = Engine.findCard(37);
    if (!Cards.inPile(w, "Discard Pile")) return new NullCommand();
    if (Arrays.asList(Engine.prop("PlayedThisTurn").split(",")).contains("Protestant:37")) {
      return Setup.say("Wartburg is in the discard pile, but the Protestant played it this turn, so it stays there (card 78; 6.2).");
    }
    return toHand("Protestant", w).append(Setup.say("The Protestant takes Wartburg from the discard pile into his hand (card 78)."));
  }

  static List<Data.Space> fredNearest() {
    final Map<String, Integer> d = distances("Wittenberg");
    int best = Integer.MAX_VALUE;
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (!"German".equals(s.language) || Religion.protestant(s) || !d.containsKey(s.name)) continue;
      final int v = d.get(s.name);
      if (v < best) { best = v; out.clear(); }
      if (v == best) out.add(s);
    }
    return out;
  }

  static String names(List<Data.Space> ss) {
    final List<String> n = new ArrayList<>();
    for (Data.Space s : ss) n.add(s.name);
    return String.join(", ", n);
  }

  /** Copernicus (47): 2 VP if half or more of the player's home spaces are Protestant (unrest counts, FAQ); else 1 VP and a choice. */
  static Command copernicus(String pw) {
    int home = 0, prot = 0;
    if (Cards.originalEdition()) return vp(pw, 2, "Copernicus, card 47, original edition");   // 2010 card: 2 VP
    for (Data.Space s : Data.SPACES.values()) if (pw.equals(s.home)) { home++; if (Religion.protestant(s)) prot++; }
    if (home > 0 && 2 * prot >= home) return vp(pw, 2, "Copernicus: " + prot + " of " + home + " home spaces Protestant, card 47");
    return vp(pw, 1, "Copernicus, card 47").append(set("copernicus", pw, "1", ""))
           .append(Setup.say(pw + " draws a card or makes the Protestant discard one at random (card 47)."));
  }

  static GamePiece leaderOnMap(String name) {
    for (GamePiece p : Engine.pieces(Engine.map(Religion.EUROPE))) if (name.equals(Engine.name(p))) return p;
    return null;
  }

  static Command removePhilip() {
    final GamePiece p = leaderOnMap("Philip of Hesse");
    if (p == null) return new NullCommand();
    final Command r = new RemovePiece(p);
    r.execute();
    return r.append(Setup.say("Philip of Hesse's Bigamy: Philip of Hesse is removed from the game (card 57)."));
  }

  /** Zwingli Dons Armor (43): one Catholic land unit within 3 spaces of Zurich is eliminated; Zwingli leaves the game. */
  static Command zwingli() {
    Command c = Setup.say("Zwingli Dons Armor: the Protestant eliminates 1 Catholic land unit within 3 spaces of Zurich (card 43).");
    final List<String> ch = zwingliChoices();
    if (ch.isEmpty()) return c.append(Setup.say("There is none.")).append(zwingliGone());
    if (ch.size() == 1) { final String[] f = ch.get(0).split("\\|"); return c.append(zwingliKill(f[0], f[1])); }
    return c.append(set("zwingli", "Protestant", "1", ""));
  }

  static List<String> zwingliChoices() {
    final List<String> out = new ArrayList<>();
    final Map<String, Integer> d = distances("Zürich");
    for (Data.Space s : Data.SPACES.values()) {
      if (!d.containsKey(s.name) || d.get(s.name) > 3) continue;
      for (GamePiece g : Land.army(s, null, null)) {
        if (!Land.isUnit(g) || "cavalry".equals(Land.kind(g))) continue;
        final String power = Engine.name(g).substring(0, Engine.name(g).indexOf(' '));
        if ("mercenary".equals(Land.kind(g)) && !List.of("Papacy", "Hapsburg", "France", "England").contains(power)) continue;
        if (!"C".equals(Religion.leaning(power))) continue;
        final String k = s.name + "|" + Engine.name(g);
        if (!out.contains(k)) out.add(k);
      }
    }
    return out;
  }

  static Command zwingliKill(String space, String counter) {
    return DiploEvents.lose(Data.SPACES.get(space), counter)
           .append(Setup.say("Zwingli Dons Armor: 1 unit of " + counter + " in " + space + " is eliminated (card 43).")).append(zwingliGone());
  }

  static Command zwingliGone() {
    Command c = new NullCommand();
    for (GamePiece p : Engine.pieces(Engine.map(Religion.EUROPE))) if ("Zwingli (reformer)".equals(Engine.name(p))) { final Command r = new RemovePiece(p); r.execute(); c = c.append(r); }
    final GamePiece d = debater("Zwingli");
    if (d != null) { final Command r = new RemovePiece(d); r.execute(); c = c.append(r); }
    return c.append(Engine.set("ZwingliGone", "true"))   // he never reenters play (8.2 note)
            .append(Setup.say("The Zwingli reformer and debater are removed from the game (card 43)."));
  }

  /** Calvin Expelled (45): Calvin's reformer and debater leave the map for the turn and come back next turn. */
  static Command calvinExpelled() {
    return Setup.say("Calvin Expelled: the Calvin reformer and debater leave the map for the rest of the turn; both return,"
                     + " the reformer in Geneva, at the start of the next turn (card 45).").append(offMap("Calvin"));
  }

  // Marburg Colloquy (41): Luther or Melanchthon, and Zwingli or Oekolampadius.
  static final String[][] PAIRS = {{"Luther", "Melanchthon"}, {"Zwingli", "Oekolampadius"}};

  static Command marburgAuto() {
    final String[] st = step();
    if (st == null || !"marburg".equals(st[0])) return new NullCommand();
    final int i = Integer.parseInt(st[2]);
    if (i >= 2) {
      int sum = 0;
      for (String nm : st[3].split(",")) sum += Data.DEBATERS.get(nm).value;
      return done().append(attempts("Reformation", ALL_ZONES, sum, "", "Marburg Colloquy: " + st[3].replace(",", " and ")
                                    + " give " + sum + " Reformation attempts in all language zones (card 41)."));
    }
    final List<String> can = new ArrayList<>();
    for (String nm : PAIRS[i]) if (uncommitted(nm)) can.add(nm);
    if (can.size() == 1) return marburgPick(can.get(0));
    return new NullCommand();
  }

  static Command marburgPick(String nm) {
    final String[] st = step();
    final String chosen = st[3].isEmpty() ? nm : st[3] + "," + nm;
    return commit(nm).append(set("marburg", "Protestant", String.valueOf(Integer.parseInt(st[2]) + 1), chosen)).append(marburgAuto());
  }

  /** Papal Inquisition (56): with Caraffa uncommitted, 2 Protestant Italian spaces back to Catholic, Caraffa committed;
   *  then the Papacy reviews the Protestant hand and draws from it, takes a card from the discard pile, or calls a debate
   *  with 2 extra dice (Two-Player: England is not a power, so the Protestant is the target). */
  static Command inquisition() {
    Command c = new NullCommand();
    if (uncommitted("Caraffa")) {
      c = c.append(commit("Caraffa"));
      c = c.append(flips("inquisition", "Catholic", 2, "Papal Inquisition: 2 Protestant spaces in the Italian language zone back to Catholic (card 56)."));
    }
    if (!Engine.twoPlayer())   // "targets either England or Protestant" (card review E2)
      return c.append(set("inquisition", "Papacy", "1", "")).append(Setup.say("Papal Inquisition: the Papacy chooses England or the Protestant, reviews that hand, then draws a card from it at random, takes a card"
                                                                       + " from the discard pile, or calls a debate with 2 extra dice (card 56)."));
    return c.append(inquisitionTarget("Protestant"))
            .append(Setup.say("Papal Inquisition: the Papacy reviews the Protestant hand, then draws a card from it at random, takes a card"
                              + " from the discard pile, or calls a debate with 2 extra dice (card 56)."));
  }

  static Command inquisitionTarget(String target) {
    return HisHands.show(target, "Papacy", "Papal Inquisition (card 56)")   // hidden hands: only the Papacy sees them
             .append(set("inquisition", "Papacy", "1", target));
  }

  // ------------------------------------------------------------------ Council of Trent (17)

  static List<GamePiece> trentChoices(String side, String chosen) {
    final List<GamePiece> out = new ArrayList<>();
    final List<String> ch = Arrays.asList(chosen.split(","));
    final boolean papal = "Papacy".equals(side);
    for (GamePiece p : Debate.inGame()) {
      final Data.Debater d = Debate.data(p);
      if (d == null || Debate.committed(p) || ch.contains(side + ":" + Debate.who(p))) continue;
      if (papal != d.papal()) continue;
      if (isOffMap(Debate.who(p))) continue;
      out.add(p);
    }
    return out;
  }

  static Command trentNext(String[] st, String chosen) {
    if ("Papacy".equals(st[1])) {
      return set("trent", "Protestant", "2", chosen).append(Setup.say("Council of Trent: the Protestant chooses up to 2 uncommitted debaters.")).append(skipIfStuck());
    }
    // both have chosen: commit them all and roll (card 17)
    int pv = 0, rv = 0;
    Command c = done();
    final List<String> pn = new ArrayList<>(), rn = new ArrayList<>();
    for (String e : chosen.split(",")) {
      if (e.isEmpty()) continue;
      final String[] f = e.split(":");
      final GamePiece g = debater(f[1]);
      if (g == null) continue;
      if ("Papacy".equals(f[0])) { pv += Debate.data(g).value; pn.add(f[1]); } else { rv += Debate.data(g).value; rn.add(f[1]); }
      c = c.append(Debate.commit(g));
    }
    if (pn.contains("Pole")) { pv++; c = c.append(Setup.say("Pole is at the Council: +1 die for the Papacy (his bonus, 18.2).")); }
    final Random rng = Engine.rng();
    final int[] pr = Religion.roll(rng, pv), rr = Religion.roll(rng, rv);
    final int ph = Debate.hits(pr), rh = Debate.hits(rr);
    c = c.append(Setup.say("Council of Trent: the Papacy (" + (pn.isEmpty() ? "no debaters" : String.join(", ", pn)) + ") rolls " + pv + " dice "
      + Arrays.toString(pr) + ": " + ph + " hits; the Protestant (" + (rn.isEmpty() ? "no debaters" : String.join(", ", rn)) + ") rolls " + rv
      + " dice " + Arrays.toString(rr) + ": " + rh + " hits (card 17)."));
    if (ph == rh) return c.append(Setup.say("Equal hits: no spaces change."));
    final boolean papacy = ph > rh;
    final int diff = Math.abs(ph - rh);
    return c.append(flips("trent", papacy ? "Catholic" : "Protestant", diff, (papacy ? "The Papacy" : "The Protestant") + " converts " + diff
                          + " space" + (diff > 1 ? "s" : "") + " open to a " + (papacy ? "Counter Reformation" : "Reformation") + " attempt (card 17)."));
  }

  // ------------------------------------------------------------------ the step's choices

  /** Ends a step with nothing left to choose. */
  static Command skipIfStuck() {
    final String[] st = step();
    if (st == null) return new NullCommand();
    switch (st[0]) {
      case "jesuit": if (jesuitChoices().isEmpty()) return done().append(Setup.say("No Catholic space is left for a Jesuit university.")); break;
      case "unrest": if (unrestChoices(st[3]).isEmpty()) return done().append(Setup.say("No space is left for unrest.")); break;
      case "trent":
        if (trentChoices(st[1], st[3]).isEmpty() || "0".equals(st[2])) return trentNext(st, st[3]);
        break;
      default: break;
    }
    return new NullCommand();
  }

  static String title() {
    final String[] st = step();
    if (st == null) return "";
    switch (st[0]) {
      case "jesuit": return "Papacy: place a Jesuit university (" + st[2] + " left)";
      case "unrest": return st[1] + ": place unrest (" + ("bcp".equals(st[3]) ? st[2] : "up to " + st[2]) + " left)";
      case "trent": return st[1] + ": Council of Trent debaters (up to " + st[2] + " more)";
      case "marburg": return "Protestant: Marburg Colloquy, commit " + String.join(" or ", PAIRS[Integer.parseInt(st[2])]);
      case "copernicus": return st[1] + ": Copernicus";
      case "philip": return "Protestant: Philip of Hesse's Bigamy";
      case "zwingli": return "Protestant: Zwingli Dons Armor";
      case "inquisition": return "Papacy: Papal Inquisition";
      default: { final String t = Military.title(st); return t == null ? "Event" : t; }
    }
  }

  /** Event steps that place one unit per choice, several in all: a first choice may place them all in one space (Mark, 2026-12-12). */
  static final List<String> PLACE_STEPS = List.of("janissaries", "mercs", "auld", "ships");

  /**
   * "All N units in X" for each one-unit placement offered, when more than one unit is still to place (Mark, 2026-12-12:
   * "if there is a choice to place in 1 location or multiple, on the first offer the option to place all at one").
   * The cards let the units go to any of the spaces offered, so all in one is one of the legal choices.
   */
  static List<String[]> allHere(String[] st, List<String[]> single) {
    final List<String[]> out = new ArrayList<>();
    if (!PLACE_STEPS.contains(st[0]) || Integer.parseInt(st[2]) < 2) return out;
    final int n = Integer.parseInt(st[2]);
    for (String[] o : single) {
      final int in = o[0].indexOf(" in ");
      if (!o[0].startsWith("1 ") || in < 0 || o.length < 4) continue;
      final String unit = o[0].substring(2, in);
      final String units = unit.endsWith("y") ? unit.substring(0, unit.length() - 1) + "ies" : unit + "s";
      final String[] all = new String[o.length + 1];
      all[0] = "All " + n + " " + units + o[0].substring(in);
      all[1] = o[1];
      all[2] = "all";
      System.arraycopy(o, 2, all, 3, o.length - 2);
      out.add(all);
    }
    return out;
  }

  /** Places the step's units one by one in the same space until none are left, the step ends, or one is refused. */
  static Command placeAll(String[] st, String[] a, Random rng) {
    if (!PLACE_STEPS.contains(st[0]) || a.length < 3) return Engine.refuse("Choose one of the places offered.");
    final String[] one = Arrays.copyOfRange(a, 1, a.length);
    Command c = new NullCommand();
    int placed = 0;
    for (int i = Integer.parseInt(st[2]); i > 0; i--) {
      final String[] now = step();
      if (now == null || !now[0].equals(st[0]) || !now[1].equals(st[1])) break;   // the step ended (the counter mix ran out)
      final Command d = act(one, rng);
      if (!Engine.refused.isEmpty()) {
        if (placed == 0) return d;
        Engine.refused = "";   // the space can take no more: the rest stay to be placed elsewhere
        break;
      }
      c = c.append(d);
      placed++;
    }
    return c;
  }

  /** The Turn menu's entries: {label, "estep", args...}. */
  static List<String[]> choices() {
    final List<String[]> out = new ArrayList<>();
    final String[] st = step();
    if (st == null) return out;
    switch (st[0]) {
      case "jesuit": for (Data.Space s : jesuitChoices()) out.add(new String[] {"Jesuit university in " + s.name, "estep", "space", s.name}); break;
      case "unrest":
        for (Data.Space s : unrestChoices(st[3])) out.add(new String[] {"Unrest in " + s.name, "estep", "space", s.name});
        if (!"bcp".equals(st[3])) out.add(new String[] {"Place no more", "estep", "done"});
        break;
      case "trent":
        for (GamePiece p : trentChoices(st[1], st[3])) out.add(new String[] {Debate.who(p) + " (" + Debate.data(p).value + ")", "estep", "debater", Debate.who(p)});
        out.add(new String[] {"Choose no more", "estep", "done"});
        break;
      case "marburg":
        for (String nm : PAIRS[Integer.parseInt(st[2])]) if (uncommitted(nm)) out.add(new String[] {"Commit " + nm + " (" + Data.DEBATERS.get(nm).value + ")", "estep", "debater", nm});
        break;
      case "copernicus":
        out.add(new String[] {"Draw a card", "estep", "draw"});
        out.add(new String[] {"The Protestant discards a card at random", "estep", "discard"});
        break;
      case "philip":
        out.add(new String[] {"Remove Philip of Hesse from the game", "estep", "remove"});
        out.add(new String[] {"Discard a card at random", "estep", "discard"});
        break;
      case "zwingli":
        for (String k : zwingliChoices()) { final String[] f = k.split("\\|"); out.add(new String[] {f[1] + " in " + f[0], "estep", "unit", f[0], f[1]}); }
        break;
      case "inquisition":
        if (st[3].isEmpty()) {
          for (String t : List.of("England", "Protestant")) out.add(new String[] {"Target " + Data.the(t) + " and review its hand", "estep", "target", t});
          break;
        }
        if (!drawable(st[3]).isEmpty()) out.add(new String[] {"Draw a card at random from " + Data.the(st[3]) + "'s hand", "estep", "draw"});
        for (GamePiece p : retrievable("Papacy")) out.add(new String[] {"Take " + Engine.name(p) + " from the discard pile", "estep", "take", Engine.name(p)});
        for (String z : Debate.ZONES) if (Debate.block("Papacy", z).isEmpty()) out.add(new String[] {"Debate in the " + z + " zone, 2 extra dice", "estep", "debate", z});
        out.add(new String[] {"None of these", "estep", "done"});
        break;
      default: Military.choices(st, out); break;
    }
    out.addAll(0, allHere(st, out));
    // a step whose choices have all gone (the hand emptied meanwhile, say by a Response card) ends, never a dead end
    if (out.isEmpty()) out.add(new String[] {"Nothing can be done now: go on", "estep", "nothing"});
    return out;
  }

  /** The answers: "estep space|debater|unit|take|debate|draw|discard|remove|done ...". */
  static Command act(String[] a, Random rng) {
    final String[] st = step();
    if (st == null) return Engine.refuse("No event is waiting for a choice.");
    if (!Engine.mayAct(st[1])) return Engine.refuse(Data.The(st[1]) + " chooses now.");
    final String what = a.length > 0 ? a[0] : "";
    if ("nothing".equals(what)) {
      final List<String[]> ch = choices();
      if (ch.size() != 1 || !"nothing".equals(ch.get(0)[2])) return Engine.refuse("There is still a choice to make: " + title() + ".");
      return done().append(Setup.say(title() + ": nothing can be done now; the event ends."));
    }
    final int n = Integer.parseInt(st[2]);
    if ("all".equals(what)) return placeAll(st, a, rng);
    switch (st[0]) {
      case "jesuit": {
        final Data.Space s = a.length > 1 ? Data.SPACES.get(a[1]) : null;
        if (!"space".equals(what) || s == null || !jesuitChoices().contains(s)) return Engine.refuse("Choose a Catholic space without a Jesuit university.");
        Command c = Actions.jesuit(s.name);
        return c.append(n > 1 ? set("jesuit", "Papacy", String.valueOf(n - 1), "") : done()).append(skipIfStuck());
      }
      case "unrest": {
        if ("done".equals(what) && !"bcp".equals(st[3])) return done().append(Setup.say(st[1] + " places no more unrest."));
        final Data.Space s = a.length > 1 ? Data.SPACES.get(a[1]) : null;
        if (!"space".equals(what) || s == null || !unrestChoices(st[3]).contains(s)) return Engine.refuse("Choose one of the spaces offered for unrest.");
        Command c = unrest(s).append(Setup.say(s.name + " goes into unrest."));
        return c.append(n > 1 ? set("unrest", st[1], String.valueOf(n - 1), st[3]) : done()).append(skipIfStuck());
      }
      case "trent": {
        if ("done".equals(what)) return trentNext(st, st[3]);
        GamePiece p = null;
        for (GamePiece g : trentChoices(st[1], st[3])) if (a.length > 1 && a[1].equals(Debate.who(g))) p = g;
        if (!"debater".equals(what) || p == null) return Engine.refuse("Choose one of your uncommitted debaters (card 17).");
        final String chosen = (st[3].isEmpty() ? "" : st[3] + ",") + st[1] + ":" + Debate.who(p);
        Command c = Setup.say("Council of Trent: " + st[1] + " chooses " + Debate.who(p) + ".");
        return c.append(set("trent", st[1], String.valueOf(n - 1), chosen)).append(skipIfStuck());
      }
      case "marburg": {
        final int i = n;
        if (!"debater".equals(what) || a.length < 2 || !Arrays.asList(PAIRS[i]).contains(a[1]) || !uncommitted(a[1])) {
          return Engine.refuse("Commit " + String.join(" or ", PAIRS[i]) + " (card 41).");
        }
        return marburgPick(a[1]);
      }
      case "copernicus":
        if ("draw".equals(what)) return done().append(Diplo.drawMain(st[1]));
        if ("discard".equals(what)) return done().append(randomDiscard("Protestant", "Copernicus"));
        return Engine.refuse("Draw a card, or make the Protestant discard one at random (card 47).");
      case "philip":
        if ("remove".equals(what)) return done().append(removePhilip());
        if ("discard".equals(what)) return done().append(randomDiscard("Protestant", "Philip of Hesse's Bigamy"));
        return Engine.refuse("Remove Philip of Hesse, or discard a card at random (card 57).");
      case "zwingli":
        if (!"unit".equals(what) || a.length < 3 || !zwingliChoices().contains(a[1] + "|" + a[2])) {
          return Engine.refuse("Choose a Catholic land unit within 3 spaces of Zurich (card 43).");
        }
        return done().append(zwingliKill(a[1], a[2]));
      case "inquisition":
        switch (what) {
          case "target": {
            if (!st[3].isEmpty() || a.length < 2 || !List.of("England", "Protestant").contains(a[1])) return Engine.refuse("Target England or the Protestant (card 56).");
            return inquisitionTarget(a[1]).append(Setup.say("Papal Inquisition: the Papacy targets " + Data.the(a[1]) + " and reviews its hand (card 56)."));
          }
          case "done": return done().append(Setup.say("Papal Inquisition: the Papacy takes nothing more."));
          case "draw": {
            final String t = st[3].isEmpty() ? "Protestant" : st[3];
            final List<GamePiece> h = drawable(t);
            if (h.isEmpty()) return Engine.refuse(Data.The(t) + " has no card that can be drawn.");
            final GamePiece p = h.get(rng.nextInt(h.size()));
            return done().append(toHand("Papacy", p)).append(Setup.say("Papal Inquisition: the Papacy draws a card at random from " + Data.the(t) + "'s hand (card 56)."));
          }
          case "take": {
            for (GamePiece p : retrievable("Papacy")) {
              if (a.length > 1 && a[1].equals(Engine.name(p))) {
                return done().append(toHand("Papacy", p)).append(Setup.say("Papal Inquisition: the Papacy takes " + Engine.name(p) + " from the discard pile (card 56; 6.2)."));
              }
            }
            return Engine.refuse("That card can't be taken from the discard pile (6.2: no Mandatory Event, none the Papacy played this turn).");
          }
          case "debate": {
            if (a.length < 2) return Engine.refuse("Name the zone.");
            Debate.extra = 2;
            final Command d = Debate.call("Papacy", a[1], rng);
            Debate.extra = 0;
            if (!Engine.refused.isEmpty()) return d;
            return done().append(d);
          }
          default: return Engine.refuse("Choose one of the Papal Inquisition options (card 56).");
        }
      default: {
        final Command m = Military.act(st, a, rng);
        return m != null ? m : Engine.refuse("No event is waiting for a choice.");
      }
    }
  }

  /** Augsburg Confession, Printing Press and The Wartburg last to the end of the turn: their marker goes on the Turn
   *  Track box of this turn while it holds, and comes off in the next Card Draw Phase (6.1; Mark, 2026-12-16). */
  static final List<String> TURN_EFFECTS = List.of("Printing Press active", "Augsburg Confession active", "Wartburg played");

  static Command turnEffect(String marker) {
    final VASSAL.build.module.Map m = Engine.map(Religion.EUROPE);
    final int[] at = Setup.region(Religion.EUROPE, "Turn " + Engine.turn());
    if (m == null || at == null) return new NullCommand();
    for (GamePiece g : Engine.pieces(m)) if (marker.equals(Engine.name(g))) return new NullCommand();   // already there
    final GamePiece g = Religion.clone(marker);
    if (g == null) return new NullCommand();
    // below the Turn marker, one row each, clear of Thomas More (+30)
    return m.placeOrMerge(g, new java.awt.Point(at[0], at[1] + 80 + 50 * TURN_EFFECTS.indexOf(marker)));
  }

  static Command clearTurnEffects() {
    Command c = new NullCommand();
    for (String n : TURN_EFFECTS) c = c.append(Rulers.removeNamed(n));
    return c;
  }
}
