// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Properties;
import VASSAL.counters.PropertyExporter;

import javax.swing.KeyStroke;
import java.awt.Point;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The Mandatory Events (6.1, 19.8): new rulers (cards 10, 14, 16, 19 to 23), Schmalkaldic League (13, 21.6) and
 * Master of Italy (12); the Winter Phase due dates (19.8; Two-Player 19 adds Edward VI and Mary I); the English
 * succession cards entering the deck in the Two-Player game (Two-Player 21.3); and the Mary I procedure after each
 * Protestant impulse (Two-Player 21.3). Global property Occurred lists the Mandatory Events that have happened.
 */
final class Rulers {
  private Rulers() { }

  static boolean occurred(int n) {
    for (String s : Engine.prop("Occurred").split(",")) if (s.equals(String.valueOf(n))) return true;
    return false;
  }

  /** Barbary Pirates (card 9) has happened: marked as occurred, or its effects are on the board (Barbarossa or an
   *  Ottoman control marker in Algiers), as in a game where the mark was missed (Mark, 2026-12-11: "I have been doing
   *  piracy with Barbarossa since turn 1", yet Pirate Haven said Barbary Pirates had not been played). */
  static boolean barbary() {
    if (occurred(9)) return true;
    final Data.Space a = Data.SPACES.get("Algiers");
    if (a == null) return false;
    for (GamePiece g : Religion.at(a)) {
      final String n = Engine.name(g);
      if ("Barbarossa".equals(n) || n.startsWith("Ottoman") && n.endsWith("control")) return true;
    }
    return false;
  }

  static Command mark(int n) {
    final String o = Engine.prop("Occurred");
    return occurred(n) ? new NullCommand() : Engine.set("Occurred", (o.isEmpty() ? "" : o + ",") + n);
  }

  /** Is this Mandatory Event triggered when played now? Schmalkaldic League needs Turn 2 or later and 12 Protestant
   *  spaces, unrest included, or the Winter Phase of Turn 4 (21.6; FAQ); Master of Italy needs a power with 3 of its
   *  keys (FAQ). An event not triggered goes to the discard pile and still gives 2 CP. */
  static boolean triggered(int n) {
    switch (n) {
      case 13:
        return Engine.turn() >= 2 && (VP.protestantSpaces(true) >= 12 || ("Winter".equals(Engine.phase()) && Engine.turn() >= 4));
      case 12: return !italyOwners(3).isEmpty();
      default: { final Boolean b = MoreEvents.triggered(n); return b == null || b; }
    }
  }

  static Command ruler(String power, String name, String died, int card) {
    final String was = Engine.prop("Ruler " + power);
    Command c = Engine.set("Ruler " + power, name).append(mark(card));
    if ("England".equals(power)) c = c.append(Engine.set("EnglishRulerTurn", String.valueOf(Engine.turn())));
    return c.append(Setup.say((died.isEmpty() ? (was.isEmpty() ? "The ruler" : was) : died) + " dies. " + name + " now rules "
                              + ("Papacy".equals(power) ? "the Papacy" : "Protestant".equals(power) ? "the Protestant" : power) + " (card " + card + ")."));
  }

  static Command removeNamed(String name) {
    Command c = new NullCommand();
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      for (GamePiece p : Engine.pieces(m)) if (name.equals(Engine.name(p))) { final Command r = new RemovePiece(p); r.execute(); c = c.append(r); }
    }
    return c;
  }

  /** A new leader takes the old one's place: Dudley "in London or the same space as Henry", Henry II "in Paris or the
   *  same space as Francis"; the owner chooses (FAQ). A captured old leader leaves the game and the new one goes to the
   *  capital (card review E7). Two-Player: the same space, or none when the old one is off the map. */
  static Command swapLeader(String old, String now) {
    for (GamePiece p : Engine.pieces(Engine.map(Religion.EUROPE))) if (now.equals(Engine.name(p))) return removeNamed(old);   // already in play (Dudley after Edward VI)
    GamePiece o = null;
    for (GamePiece p : Engine.pieces(Engine.map(Religion.EUROPE))) if (old.equals(Engine.name(p))) o = p;
    final String pw = "Henry II".equals(now) ? "France" : "England";
    final Data.Space cap = Data.SPACES.get("France".equals(pw) ? "Paris" : "London");
    if (o == null) {
      if (Engine.twoPlayer()) return new NullCommand();
      boolean held = false;
      for (GamePiece g : Military.captured()) if (old.equals(Engine.name(g))) held = true;
      if (!held) return new NullCommand();
      return removeNamed(old).append(Diplo.leader(now, cap))
             .append(Setup.say(old + " is a captive and leaves the game; " + now + " enters in " + cap.name + " (FAQ)."));
    }
    final String at = String.valueOf(o.getProperty("LocationName"));
    final Data.Space s = Data.SPACES.get(at);
    if (s == null) return removeNamed(old);
    if (Engine.twoPlayer() || s == cap) return removeNamed(old).append(Diplo.leader(now, s)).append(Setup.say(now + " takes " + old + "'s place in " + at + "."));
    return removeNamed(old).append(Events.set("newleader", pw, "1", now + "~" + old + "~" + s.name))
                 .append(Setup.say(Data.The(pw) + " places " + now + " in " + cap.name + " or in " + s.name + ", where " + old + " stands (FAQ: the owner chooses)."));
  }

  /** The newleader step's answer: "space <name>". */
  static Command placeNew(String[] st, String where) {
    final String[] f = st[3].split("~");
    final Data.Space cap = Data.SPACES.get("France".equals(st[1]) ? "Paris" : "London");
    final Data.Space s = Data.SPACES.get(where);
    if (s == null || s != cap && !s.name.equals(f[2])) return Engine.refuse("Choose " + cap.name + " or " + f[2] + ".");
    return Events.done().append(removeNamed(f[1])).append(Diplo.leader(f[0], s)).append(Setup.say(f[0] + " takes " + f[1] + "'s place in " + s.name + "."));
  }

  /** Carries out a Mandatory Event; null if it is not one of these. */
  static Command start(int n, String pw, Random rng) {
    switch (n) {
      case 10: return ruler("Papacy", "Clement VII", "Leo X", 10);
      case 14: return ruler("Papacy", "Paul III", "Clement VII", 14).append(Setup.say("The Papacy now wins ties in Counter Reformation attempts in the target zone (card 14)."));
      case 22: return ruler("Papacy", "Julius III", "Paul III", 22);
      case 16:
        return ruler("Protestant", "Calvin", "Luther", 16).append(removeNamed("Luther (reformer)")).append(removeNamed("Luther (debater)"))
               .append(Setup.say("The Luther reformer and debater leave the game (card 16)."));
      case 20: return ruler("France", "Henry II", "Francis I", 20).append(swapLeader("Francis I", "Henry II"));
      case 19:
        return ruler("England", "Edward VI", "Henry VIII", 19).append(swapLeader("Henry VIII", "Dudley")).append(removeNamed("Henry VIII"))
               .append(Setup.say("English armies are now Protestant (card 19)."));
      case 21:
        return ruler("England", "Mary I", Engine.prop("Ruler England"), 21).append(swapLeader("Henry VIII", "Dudley")).append(removeNamed("Henry VIII"))
               .append(Setup.say(Engine.twoPlayer() ? "English armies are now Catholic; after each Protestant impulse the Papacy may act in England (card 21; Two-Player 21.3)."
                                                     : "English armies are now Catholic; each English card is shown and a die rolled, and on 1-3 the Papacy uses it in England (card 21; 21.3)."));
      case 23:
        return ruler("England", "Elizabeth I", "Mary I", 23).append(Setup.say("English armies are Protestant again (card 23)."));
      case 13: return triggered(13) ? league() : Setup.say("Schmalkaldic League is not triggered yet: it needs Turn 2 or later and 12 Protestant spaces (21.6; FAQ). The card goes to the discard pile.");
      case 12: return italy();
      case 3: return Engine.twoPlayer() ? null : Henry.advance("Six Wives of Henry VIII, card 3", rng);
      default: return null;
    }
  }

  // ------------------------------------------------------------------ Master of Italy (12)

  static final List<String> ITALY = List.of("Genoa", "Milan", "Venice", "Florence", "Naples");

  static Map<String, Integer> italyCount() {
    final Map<String, Integer> n = new java.util.LinkedHashMap<>();
    for (String k : ITALY) {
      final Data.Space s = Data.SPACES.get(k);
      if (s != null) n.merge(Engine.control(s), 1, Integer::sum);
    }
    return n;
  }

  static List<String> italyOwners(int min) {
    final List<String> out = new ArrayList<>();
    for (Map.Entry<String, Integer> e : italyCount().entrySet()) if (e.getValue() >= min && Data.MAJORS.contains(e.getKey())) out.add(e.getKey());
    return out;
  }

  static Command italy() {
    if (!triggered(12)) return Setup.say("Master of Italy: no power controls 3 of Genoa, Milan, Venice, Florence and Naples, so nothing happens (card 12; FAQ).");
    Command c = new NullCommand();
    for (Map.Entry<String, Integer> e : italyCount().entrySet()) {
      final String pw = e.getKey();
      if (!Data.MAJORS.contains(pw)) continue;
      final int k = e.getValue();
      if (k >= 3) {
        final int vp = k >= 4 ? 2 : 1;
        c = c.append(Engine.players().contains(pw) ? Events.vp(pw, vp, "Master of Italy, " + k + " keys, card 12")
                     : Setup.say(pw + " controls " + k + " of the Italian keys: " + vp + " VP (card 12; not scored in this game)."));
      }
      if (k == 2 && !Cards.originalEdition()) c = c.append(Engine.players().contains(pw) ? Diplo.drawMain(pw).append(Setup.say(pw + " controls exactly 2 of the keys and draws a card (card 12)."))
                               : Setup.say(pw + " controls exactly 2 of the keys (card 12; no hand in this game)."));
    }
    return c;
  }

  // ------------------------------------------------------------------ Schmalkaldic League (13; 21.6)

  static Command league() {
    Command c = Engine.set("Schmalkaldic", "true").append(mark(13));
    c = c.append(Setup.say("The Schmalkaldic League is formed (card 13; 21.6)."));
    c = c.append(leaderNear("John Frederick", "Wittenberg")).append(leaderNear("Philip of Hesse", "Kassel"));
    // Protestant home spaces under Protestant influence become Protestant-controlled, unless they hold a Fortress
    final List<String> took = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (!"Protestant".equals(s.home) || !Religion.protestant(s) || Religion.has(s, "Fortress")) continue;
      final GamePiece now = Religion.controlMarker(s);
      if (now != null && Engine.name(now).startsWith("Protestant ")) continue;
      for (GamePiece g : Religion.at(s)) if (Engine.name(g).endsWith(" control")) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
      c = c.append(Religion.protestantMarker(s));
      took.add(s.name);
    }
    if (!took.isEmpty()) c = c.append(Setup.say("Protestant political control: " + String.join(", ", took) + " (21.6)."));
    // wars and the Two-Player alliance
    c = c.append(Diplo.war("Hapsburg", "Protestant", false)).append(Diplo.war("Papacy", "Protestant", false));
    c = c.append(Setup.say("The Hapsburgs and the Papacy are at war with the Protestant for the rest of the game (21.6)."));
    if (Engine.twoPlayer()) {
      c = c.append(Peace.endWar("Hapsburg")).append(Diplo.ally("Hapsburg", "Papacy"));
      c = c.append(Setup.say("The Hapsburgs and the Papacy are allied for the rest of the game; the Papacy may now take actions with"
                             + " Hapsburg units; Rome and Ravenna stay Hapsburg if Hapsburg-controlled (Two-Player Modified Cards)."));
    }
    c = c.append(displaceProtestants());
    c = c.append(Setup.say("The Protestant's restrictions before the League are lifted (21.6)."));
    return c;
  }

  /** Puts a leader with the Protestant regular stack nearest the named space (21.6). */
  static Command leaderNear(String leader, String from) {
    final Map<String, Integer> d = Events.distances(from);
    Data.Space best = null;
    int bd = Integer.MAX_VALUE;
    for (Data.Space s : Data.SPACES.values()) {
      if (!d.containsKey(s.name) || d.get(s.name) >= bd) continue;
      boolean regs = false;
      for (GamePiece g : Land.army(s, null, null)) if (Engine.name(g).startsWith("Protestant regular")) regs = true;
      if (regs) { best = s; bd = d.get(s.name); }
    }
    if (best == null) {
      // 21.6 is silent when no Protestant regulars are on the map: he enters in the Protestant-controlled space nearest
      // the named space (the rule's own measure), so the game never waits on a hand placement (docs/handover.md)
      for (Data.Space s : Data.SPACES.values()) {
        if (!d.containsKey(s.name) || !"Protestant".equals(Engine.control(s)) || Land.hasEnemy("Protestant", s)) continue;
        if (best == null || d.get(s.name) < bd || (d.get(s.name) == bd && s.name.compareTo(best.name) < 0)) { best = s; bd = d.get(s.name); }
      }
      if (best == null) return Setup.say(leader + ": no Protestant regulars and no Protestant-controlled space on the map; he stays out of play (21.6).");
      return Diplo.leader(leader, best).append(Setup.say(leader + ": no Protestant regulars on the map, so he enters in " + best.name
                                                         + ", the Protestant-controlled space nearest " + from + " (21.6 is silent here)."));
    }
    return Diplo.leader(leader, best).append(Setup.say(leader + " joins the Protestant regulars in " + best.name + " (21.6)."));
  }

  /** Protestant regulars and leaders in an electorate under Catholic influence go to the nearest Protestant-controlled
   *  electorate under Protestant influence (21.6). */
  static Command displaceProtestants() {
    Command c = new NullCommand();
    for (String e : Data.ELECTORATES) {
      final Data.Space s = Data.SPACES.get(e);
      if (s == null || Religion.protestant(s)) continue;
      final List<GamePiece> mine = new ArrayList<>();
      for (GamePiece g : Land.army(s, null, null)) if ("Protestant".equals(Land.owner(g))) mine.add(g);
      if (mine.isEmpty()) continue;
      final Map<String, Integer> d = Events.distances(e);
      Data.Space to = null;
      for (String o : Data.ELECTORATES) {
        final Data.Space t = Data.SPACES.get(o);
        if (t == null || o.equals(e) || !Religion.protestant(t) || !"Protestant".equals(Engine.control(t))) continue;
        if (to == null || d.getOrDefault(o, 99) < d.getOrDefault(to.name, 99)) to = t;
      }
      if (to == null) { c = c.append(Setup.say("No Protestant electorate to take the Protestant units in " + e + ": move them by hand (21.6).")); continue; }
      for (GamePiece g : mine) c = c.append(Land.place(g, to));
      c = c.append(Setup.say("The Protestant units in " + e + " (Catholic) go to " + to.name + " (21.6)."));
    }
    return c;
  }

  // ------------------------------------------------------------------ due dates (19.8) and the English succession

  /** Mandatory Events due by this turn's Winter Phase, in order: card number and turn (19.8; Two-Player 19). */
  static int[][] due() {
    return Engine.twoPlayer() ? new int[][] {{10, 2}, {13, 4}, {14, 4}, {15, 6}, {19, 7}, {21, 8}}
                              : new int[][] {{10, 2}, {9, 3}, {13, 4}, {14, 4}, {15, 6}};
  }

  /** In the Winter Phase: each event due and not yet occurred is resolved now, its card removed, no CP (19.8). */
  static Command winter() {
    Command c = new NullCommand();
    final int t = Engine.turn();
    for (int[] d : due()) {
      if (t < d[1] || occurred(d[0])) continue;
      final GamePiece card = Engine.findCard(d[0]);
      final DrawPile out = DrawPile.findDrawPile("Removed From Game");
      c = c.append(Setup.say("Winter: " + (card == null ? "card " + d[0] : Engine.name(card)) + " is due by now and happens (19.8)."));
      if (card != null && out != null) c = c.append(Cards.toPile(card, out));
      Command e = start(d[0], "Papacy", Engine.rng());
      if (e == null) e = Events.start(d[0], "Papacy", Engine.rng());
      if (d[0] == 15) e = mark(15).append(e);
      c = c.append(e == null ? Setup.say("Carry out its text on the board.").append(mark(d[0])) : mark(d[0]).append(e));   // 19.8: it has occurred
    }
    return c;
  }

  /** Two-Player 21.3: Edward VI enters the deck on Turn 6; Mary I, then Elizabeth I, on the turn after the ruler before
   *  them went into play. Returns the card numbers to add now. */
  static List<Integer> succession(int t) {
    final List<Integer> out = new ArrayList<>();
    if (!Engine.twoPlayer()) return Henry.succession(t);
    final String r = Engine.prop("Ruler England");
    final int since = Engine.intProp("EnglishRulerTurn", 0);
    if (t >= 6 && !occurred(19) && !"Mary I".equals(r) && !"Elizabeth I".equals(r)) out.add(19);
    if (t >= 6 && "Edward VI".equals(r) && since < t) out.add(21);
    if ("Mary I".equals(r) && since < t) out.add(23);
    return out;
  }

  // ------------------------------------------------------------------ Mary I (Two-Player 21.3)

  /** After each Protestant impulse while Mary I rules: 5-6 and the Papacy draws a card and acts in England by its CP. */
  static Command mary(Random rng) {
    if (!Engine.twoPlayer() || !"Mary I".equals(Engine.prop("Ruler England"))) return new NullCommand();
    boolean anyProt = false;
    for (Data.Space s : Data.SPACES.values()) if ("England".equals(s.home) && Religion.protestant(s)) anyProt = true;
    if (!anyProt) return new NullCommand();
    final int r = Religion.die(rng, "event");
    if (r <= 4) return Setup.say("Mary I: the Papacy rolls " + r + ", nothing happens in England (Two-Player 21.3).");
    final GamePiece top = Cards.reveal("Main Deck");
    if (top == null) return Setup.say("Mary I: the Papacy rolls " + r + ", but the deck is empty.");
    final int cp = Worms.cp(top);
    Command c = Setup.say("Mary I: the Papacy rolls " + r + " and draws a card from the deck (" + cp + " CP) (Two-Player 21.3).");
    c = c.append(Cards.toHand("Papacy", top));
    if (cp == 3) return c.append(maryDebate(rng));
    c = c.append(Setup.say("The Papacy burns books in England: 2 Counter Reformation attempts in the English language zone.")).append(Engine.set("Targeted", ""));
    return c.append(Engine.set("Attempts", "Counter Reformation|English|2|burn" + (cp >= 4 ? ",marydebate" : "")));
  }

  /** Six-player: Mary I rules England. */
  static boolean maryRules() { return !Engine.twoPlayer() && "Mary I".equals(Engine.prop("Ruler England")); }

  /** 21.3 English Impulses Under Mary I: the card England plays (not a Mandatory Event) is shown and a die rolled; on 1-3
   *  the card is spent, the Papacy acts in England by its CP (1-2 burn books, 3 a debate, 4+ both) and the English impulse
   *  ends. Returns that, or null to play on (a 4-6 roll goes into roll[0] for the log). Skipped when every English home
   *  space in the English language zone is Catholic. */
  static Command maryImpulse(String pw, GamePiece card, Command[] roll) {
    if (!"England".equals(pw) || !maryRules() || "Mandatory".equals(Cards.type(card)) || !Engine.enforced()) return null;
    boolean anyProt = false;
    for (Data.Space s : Data.SPACES.values()) if ("England".equals(s.home) && "English".equals(s.language) && Religion.protestant(s)) anyProt = true;
    if (!anyProt) return null;
    final String name = Engine.name(card);
    final int r = Religion.die(Engine.rng(), "event");
    if (r >= 4) {
      roll[0] = Setup.say("Mary I: England shows " + name + " and rolls " + r + ": the card is played as normal (21.3).");
      return null;
    }
    final int cp = Worms.cp(card);
    final DrawPile d = DrawPile.findDrawPile("Discard Pile");
    Command c = Setup.say("Mary I: England shows " + name + " (" + cp + " CP) and rolls " + r + ": the Papacy acts in England with it, and the English impulse is over (21.3).");
    if (d != null) c = c.append(Cards.toPile(card, d));
    c = c.append(Engine.set("Played", name)).append(Engine.set("CP", "0")).append(Engine.set("Passes", "0"));
    if (cp == 3) return c.append(maryDebate(Engine.rng()));
    c = c.append(Setup.say("The Papacy burns books in England: 2 Counter Reformation attempts in the English language zone.")).append(Engine.set("Targeted", ""));
    return c.append(Engine.set("Attempts", "Counter Reformation|English|2|burn" + (cp >= 4 ? ",marydebate" : "")));
  }

  static Command maryDebate(Random rng) {
    final String was = Engine.refused;
    final Command d = Debate.call("Papacy", "English", rng);
    if (!Engine.refused.isEmpty() && !Engine.refused.equals(was)) {
      final String why = Engine.refused;
      Engine.refused = was;
      return Setup.say("Mary I: no debate in England (" + why + ").");
    }
    return Setup.say("Mary I: the Papacy calls a debate in England (" + (Engine.twoPlayer() ? "Two-Player " : "") + "21.3).").append(d);
  }
}
