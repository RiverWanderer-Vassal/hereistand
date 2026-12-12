// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.map.DrawPile;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Henry VIII's wives and heirs (21.3) in the six-power game: the Marital Status marker on the map's track, the
 * Henry's Wives' Pregnancy Chart (as printed on the map), the marriage benefits and the English succession.
 * Global properties: PregResults the chart results so far ("4,5"), Flirt "true" while result 3 waits for England's
 * first pass this turn, BoleynTurn the turn Henry married Anne Boleyn, EdwardTurn the turn Edward was born,
 * AnneBoleyn "true" once married (the Hapsburgs' 2 CP discount on their next DOW on England, 9.6).
 */
final class Henry {
  private Henry() { }

  /** The track's spaces, left to right (map). */
  static final List<String> TRACK = List.of("married to Catherine of Aragon", "asks for a divorce", "marries Anne Boleyn",
    "marries Jane Seymour", "marries Anne of Cleves", "marries Kathryn Howard", "marries Katherine Parr");
  /** The wife markers' names, by track space (none for the first two). */
  static final List<String> WIFE = Arrays.asList(null, null, "Anne Boleyn", "Jane Seymour", "Anne Cleves", "Kathryn Howard", "Katherine Parr");

  /** The track is on the English power card. */
  static final String CARDS = "Power Cards";

  static GamePiece marker() {
    for (GamePiece g : Engine.pieces(Engine.map(CARDS))) if ("Henry's Marital Status".equals(Engine.name(g))) return g;
    return null;
  }

  /** Where the marker stands on the track (0 Catherine of Aragon ... 6 Katherine Parr). */
  static int status() {
    final GamePiece g = marker();
    if (g == null) return 0;
    final String at = Engine.map(CARDS).locationName(g.getPosition());
    final int i = at == null ? -1 : TRACK.indexOf(at.replace("Henry's Marital Status: ", ""));
    return i < 0 ? 0 : i;
  }

  static List<Integer> results() {
    final List<Integer> out = new ArrayList<>();
    for (String r : Engine.prop("PregResults").split(",")) if (!r.isEmpty()) out.add(Integer.parseInt(r));
    return out;
  }

  static int best() {
    int b = 0;
    for (int r : results()) b = Math.max(b, r);
    return b;
  }

  static boolean edwardBorn() { return best() >= 5; }
  static boolean elizabethBorn() { return results().contains(4); }

  /** Why the marker can't advance now, or "" (21.3). */
  static String block() {
    if (!"Henry VIII".equals(Engine.ruler("England").name)) return "Henry VIII no longer rules England (21.3).";
    for (GamePiece g : Military.captured()) if ("Henry VIII".equals(Engine.name(g))) return "Henry VIII is captured (21.3).";
    for (Data.Space s : Data.SPACES.values()) {
      for (GamePiece g : Land.army(s, null, null)) if ("Henry VIII".equals(Engine.name(g)) && Military.underSiege(s)) return "Henry VIII is under siege in " + s.name + " (21.3).";
    }
    if (edwardBorn() && elizabethBorn()) return "Edward and Elizabeth have both been born (21.3).";
    if (results().contains(6)) return "A healthy Edward was born: no more rolls on the chart (21.3).";
    if (status() >= TRACK.size() - 1) return "Henry is married to Katherine Parr, the last wife on the track (21.3).";
    return "";
  }

  /** Six Wives of Henry VIII as an event (card 3): Turn 2 or later, the marker one space to the right (21.3). */
  static String eventBlock() {
    if (Engine.turn() < 2) return "The Marital Status marker advances from Turn 2 on (21.3).";
    return block();
  }

  /** The marker moves one space right; a new wife means a roll on the Pregnancy Chart (21.3). */
  static Command advance(String why, Random rng) {
    final int to = status() + 1;
    final GamePiece g = marker();
    final int[] at = Setup.region(CARDS, "Henry's Marital Status: " + TRACK.get(to));
    Command c = g == null || at == null ? new NullCommand() : Engine.map(CARDS).placeOrMerge(g, new Point(at[0], at[1]));
    c = c.append(Setup.say("Henry VIII " + TRACK.get(to).replace("married to", "is married to") + " (" + why + ", 21.3)."));
    return WIFE.get(to) == null ? c : c.append(marry(to, rng));
  }

  static Command marry(int at, Random rng) {
    final String wife = WIFE.get(at);
    Command c = new NullCommand();
    if (at == 2) {
      c = c.append(Engine.set("AnneBoleyn", "true")).append(Engine.set("BoleynTurn", String.valueOf(Engine.turn())))
           .append(Setup.say("Catherine of Aragon's marker goes to the Hapsburgs: 2 CP off their next declaration of war on England (21.3, 9.6)."))
           .append(Setup.say("The Reformation starts in England next turn: Book of Common Prayer, Dissolution of the Monasteries and Pilgrimage of Grace enter the deck; Cranmer, Coverdale and Latimer enter play (21.3)."));
    }
    final int die = Religion.die(rng, "Pregnancy Chart");
    final int mod = die + (at == 3 ? 1 : 0);
    int r = Math.min(6, mod);
    final List<Integer> had = results();
    while (had.contains(r) && r < 6) r++;
    final List<String> all = new ArrayList<>();
    for (int x : had) all.add(String.valueOf(x));
    all.add(String.valueOf(r));
    c = c.append(Engine.set("PregResults", String.join(",", all)));
    c = c.append(Setup.say("Pregnancy Chart for " + wife + ": die " + die + (at == 3 ? " + 1 (Jane Seymour)" : "") + (r != Math.min(6, mod) ? ", already rolled, so " + r : "")
                           + ": " + RESULT[r] + " (21.3)."));
    // the wife's marker on the chart over the result
    GamePiece w = null;
    for (GamePiece p : Engine.pieces(Engine.map(Religion.EUROPE))) if (wife.equals(Engine.name(p))) w = p;
    if (w == null) w = Religion.clone(wife);
    final java.awt.Rectangle z = Peace.zone(Religion.EUROPE, "Pregnancy Chart " + r);
    if (w != null && z != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(w, new Point((int) z.getCenterX(), (int) z.getCenterY())));
    switch (r) {
      case 3: c = c.append(Engine.set("Flirt", "true")); break;
      case 5: case 6:
        if (!edwardBornBefore(had)) c = c.append(Engine.set("EdwardTurn", String.valueOf(Engine.turn())));
        if (r == 6) c = c.append(removeCard(21)).append(removeCard(23)).append(Setup.say("Mary I and Elizabeth I leave the game (21.3)."));
        break;
      default: break;
    }
    // marriage benefits (21.3)
    if (at == 4 && Land.allied("England", "Protestant")) {
      c = c.append(Diplo.drawMain("England")).append(Diplo.drawMain("Protestant")).append(Setup.say("Anne of Cleves: England and the Protestant, allies, each draw a card (21.3)."));
    }
    if (at == 5) c = c.append(Diplo.drawMain("England")).append(Setup.say("Kathryn Howard: England draws a card (21.3)."));
    return c;
  }

  private static boolean edwardBornBefore(List<Integer> had) { return had.contains(5) || had.contains(6); }

  static final String[] RESULT = {"", "the marriage is never consummated; divorce in 6 months",
    "a loving stepmother, but no child", "the young wife is beheaded; the marker advances again when England first passes this turn",
    "a girl: Elizabeth is born", "a sickly boy: Edward is born, and the queen dies", "a healthy Edward is born"};

  /** A card out of the game, wherever it is (21.3). */
  static Command removeCard(int number) {
    final DrawPile out = DrawPile.findDrawPile("Removed From Game");
    if (out == null) return new NullCommand();
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      for (GamePiece p : Engine.pieces(m)) if (Engine.cardNumber(p) == number) return Cards.toPile(p, out);
    }
    final GamePiece p = Cards.find(number, "Cards Not Yet In Play", "Main Deck", "Discard Pile");
    if (p == null && HisHands.on()) {   // in the hidden Main Deck: the service sets it aside (hidden hands)
      for (java.util.Map.Entry<String, Data.Card> e : Data.CARDS.entrySet()) {
        if (e.getValue().number == number && !e.getValue().twoPlayer) return HisHands.outOfDeck(e.getKey(), "Removed From Game");
      }
    }
    return p == null ? new NullCommand() : Cards.toPile(p, out);
  }

  /** Result 3: when England first passes this turn, the marker advances again and another roll follows (21.3). */
  static Command onPass(String pw, Random rng) {
    if (!"England".equals(pw) || !"true".equals(Engine.prop("Flirt"))) return new NullCommand();
    final Command c = Engine.set("Flirt", "");
    if (!block().isEmpty()) return c.append(Setup.say("Henry can't remarry now: " + block()));
    return c.append(advance("England passes after the beheading", rng));
  }

  /** The English succession cards entering the deck this turn, six-power game (21.3). */
  static List<Integer> succession(int t) {
    final List<Integer> out = new ArrayList<>();
    final String r = Engine.prop("Ruler England");
    final int since = Engine.intProp("EnglishRulerTurn", 0), b = best();
    if ((r.isEmpty() || "Henry VIII".equals(r)) && t >= 6) {
      if (b >= 5) { if (Engine.intProp("EdwardTurn", 0) < t) out.add(19); }
      else out.add(21);
    }
    if ("Edward VI".equals(r) && since < t && b == 5) out.add(21);
    if ("Mary I".equals(r) && since < t && elizabethBorn()) out.add(23);
    return out;
  }

  /** The cards of the English Reformation, from the turn after the marriage to Anne Boleyn (21.3). */
  static boolean reformationCard(int number, int t) {
    if (!List.of(62, 63, 64).contains(number)) return false;
    if (Engine.twoPlayer()) return t >= 5;   // Two-Player 21.3: Henry and Anne Boleyn are assumed married on Turn 4
    return "true".equals(Engine.prop("AnneBoleyn")) && Engine.intProp("BoleynTurn", 99) < t;
  }

  /** England's VP for a male heir: 5 for Edward, 2 for Elizabeth without Edward (23.2). */
  static int heirVP() { return edwardBorn() ? 5 : elizabethBorn() ? 2 : 0; }
}
