// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.Map;
import VASSAL.counters.PropertyExporter;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Properties;

import javax.swing.KeyStroke;
import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Theological debates (18.5). The debaters are the counters on the Religious Struggle card: in the game when they are
 * there, committed when flipped to their grey side (the "Committed" boxes). The debate is rolled through in one go: the
 * attacker is picked at random, the defender at random from the pool the caller chose (committed or uncommitted), a
 * tied first round brings new debaters, and the winner flips the difference in spaces (pending state Flip|zone|n|side|debate).
 * Debater bonuses applied here: Eck and Gardiner (attack die), Aleander (an extra flip), Campeggio (a 5 or 6 ignores a
 * loss). Here I Stand (card 7) and Bullinger may change the Protestant debater before a round (DebateWait).
 */
final class Debate {
  private Debate() { }

  static final List<String> ZONES = List.of("German", "English", "French");
  static final String CARD = "Religious Struggle";

  static String box(String zone) {
    switch (zone) {
      case "German": return "Lutheran";
      case "French": return "Calvinist";
      case "English": return "Anglican";
      default: return "Catholic";
    }
  }

  /** The debater counters in the game on the Religious Struggle card. */
  static List<GamePiece> inGame() {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece p : Engine.pieces(Engine.map(CARD))) if (Engine.name(p).endsWith(" (debater)")) out.add(p);
    return out;
  }

  static String who(GamePiece p) { return Engine.name(p).replace(" (debater)", ""); }

  static Data.Debater data(GamePiece p) { return Data.DEBATERS.get(who(p)); }

  static boolean committed(GamePiece p) { return String.valueOf(p.getName()).endsWith("(committed)"); }

  /** A side's debaters for a zone (the Papacy's whole pool), committed or not. */
  static List<GamePiece> pool(boolean papal, String zone, Boolean isCommitted) {
    final List<GamePiece> out = new ArrayList<>();
    for (GamePiece p : inGame()) {
      final Data.Debater d = data(p);
      if (d == null || d.papal() != papal) continue;
      if (!papal && !d.zone.equals(zone)) continue;
      if (Events.isOffMap(d.name)) continue;   // off the map this turn (card 45; 21.5)
      if (isCommitted != null && committed(p) != isCommitted) continue;
      out.add(p);
    }
    return out;
  }

  /** Why the power may not call a debate in this zone, or "" (18.5 step 1; 18 Calling Theological Debates). */
  static String block(String power, String zone) {
    if ("Protestant".equals(power) && "true".equals(Engine.prop("NoProtestantDebates"))) return "After The Wartburg the Protestant calls no debates this turn (card 37).";
    if (!ZONES.contains(zone)) return "Debates are held in the German, English or French language zone (18).";
    if ("English".equals(zone) && String.valueOf(Engine.turn()).equals(Engine.prop("NoEnglishDebates"))) return "Thomas More was executed: no debates in England this turn (card 112).";
    if (pool(false, zone, null).isEmpty()) return "No " + zone + " Protestant debater is in the game: no debate there (18).";
    final boolean papal = "Papacy".equals(power);
    if (pool(papal, zone, false).isEmpty()) {
      return papal ? "Every Papal debater is committed (18)." : "Every " + zone + " Protestant debater is committed (18).";
    }
    return "";
  }

  /** The defender pools the caller may pick from (18.5 step 3): "committed", "uncommitted" or both. */
  static List<String> defenderPools(String power, String zone) {
    final boolean defPapal = !"Papacy".equals(power);
    final List<String> out = new ArrayList<>();
    if (!pool(defPapal, zone, false).isEmpty()) out.add("uncommitted");
    if (!pool(defPapal, zone, true).isEmpty()) out.add("committed");
    return out;
  }

  static int hits(int[] r) { int n = 0; for (int v : r) if (v >= 5) n++; return n; }

  private static GamePiece pick(List<GamePiece> from, Random rng) { return from.get(rng.nextInt(from.size())); }

  /** A debater the next debate must use as the caller's (Henry Petitions for Divorce, card 207: Campeggio). */
  static String forced = "";
  /** Extra dice for the attacker of the next debate called (Papal Inquisition, card 56). */
  static int extra = 0;
  /** Extra attack dice in every round (Thomas More, card 112). */
  static int extraEach = 0;
  /** A Protestant debater kept out of the first round (Leipzig Debate, card 6). */
  static String banned = "";
  /** A Protestant debater kept out of the second round (Leipzig Debate; FAQ: any one round); held in LeipzigBan. */
  static String banned2 = "";

  /** Calls the debate: arg is "zone" or "zone|committed" / "zone|uncommitted" (the defender's pool). */
  static Command call(String power, String arg, Random rng) {
    final String[] a = arg.split("\\|");
    final String zone = a[0];
    GamePiece forcedP = null;
    for (GamePiece p : inGame()) if (!forced.isEmpty() && forced.equals(who(p))) forcedP = p;
    forced = "";
    final String err = block(power, zone);
    if (!err.isEmpty() && !(forcedP != null && ZONES.contains(zone) && !pool(false, zone, null).isEmpty())) return Engine.refuse(err);
    final List<String> pools = defenderPools(power, zone);
    if (pools.isEmpty()) return Engine.refuse("The other side has no debater for a " + zone + " debate (18.5).");
    String which = a.length > 1 ? a[1] : pools.get(0);
    if (!pools.contains(which)) return Engine.refuse("No " + which + " debater to defend (18.5 step 3).");
    final boolean papal = "Papacy".equals(power);
    Command c = Setup.say(power + " calls a theological debate in the " + zone + " language zone (18.5).");
    c = c.append(Engine.set("LeipzigBan", banned2));   // every new debate starts without a stale ban
    banned2 = "";
    GamePiece att = forcedP != null ? forcedP : pick(pool(papal, zone, false), rng);
    List<GamePiece> defs = pool(!papal, zone, "committed".equals(which));
    if (!banned.isEmpty()) {
      // Leipzig Debate: the named debater is not available in the first round (card 6; FAQ: any one round)
      final List<GamePiece> keep = new ArrayList<>(defs);
      keep.removeIf(p -> banned.equals(who(p)));
      if (keep.isEmpty()) { keep.addAll(pool(!papal, zone, !"committed".equals(which))); keep.removeIf(p -> banned.equals(who(p))); }
      if (!keep.isEmpty()) { defs = keep; c = c.append(Setup.say(banned + " may not debate in the first round (Leipzig Debate).")); }
      banned = "";
    }
    GamePiece def = pick(defs, rng);
    return c.append(rounds(power, zone, 1, att, def, Debate.extra, Debate.extraEach, false, rng));
  }

  /** The rounds from this one on (18.5 steps 5 to 9). Before a round the Protestant may first put in Luther (Here I
   *  Stand, card 7: any round of a German debate) or, in the second round, Bullinger (his bonus, any zone): the debate
   *  then waits in DebateWait (power|zone|round|attacker|defender|extra dice round 1|extra dice each round). */
  static Command rounds(String power, String zone, int start, GamePiece att, GamePiece def, int x1, int xEach, boolean asked, Random rng) {
    Command c = new NullCommand();
    final boolean papal = "Papacy".equals(power);
    for (int round = start; round <= 2; round++) {
      if (!(asked && round == start) && !subs(papal ? def : att, zone, round).isEmpty()) {
        return c.append(Engine.set("DebateWait", String.join("|", power, zone, String.valueOf(round), who(att), who(def), String.valueOf(x1), String.valueOf(xEach))))
                .append(Setup.say("The Protestant may change its debater before round " + round + " (" + String.join("; ", subLabels(papal ? def : att, zone, round)) + ")."));
      }
      if (round == 2 && !Engine.prop("LeipzigBan").isEmpty()) c = c.append(Setup.say(Engine.prop("LeipzigBan") + " may not debate in the second round (Leipzig Debate).")).append(Engine.set("LeipzigBan", ""));
      final boolean attWasCommitted = committed(att), defWasCommitted = committed(def);
      final Data.Debater ad = data(att), dd = data(def);
      int an = ad.value + 3;
      final List<String> extra = new ArrayList<>();
      if ("Eck".equals(ad.name) && !attWasCommitted) { an++; extra.add("Eck +1"); }
      if ("Gardiner".equals(ad.name) && "English".equals(zone) && !attWasCommitted) { an++; extra.add("Gardiner +1"); }
      if (round == 1 && x1 > 0) { an += x1; extra.add("Papal Inquisition +" + x1); }
      if (xEach > 0) { an += xEach; extra.add("Thomas More +" + xEach); }
      if (papal && "true".equals(Engine.prop("Augsburg"))) { an--; extra.add("Augsburg Confession -1"); }
      final int dn = dd.value + (defWasCommitted ? 1 : 2);
      final int[] ar = Religion.roll(rng, an, "debate, attacker"), dr = Religion.roll(rng, dn, "debate, defender");
      final int ah = hits(ar), dh = hits(dr);
      c = c.append(Setup.say("Round " + round + ": " + ad.name + " (" + ad.value + ") attacks with " + an + " dice"
        + (extra.isEmpty() ? "" : " (" + String.join(", ", extra) + ")") + " " + Arrays.toString(ar) + ": " + ah + " hits; "
        + dd.name + " (" + dd.value + ", " + (defWasCommitted ? "committed" : "uncommitted") + ") defends with " + dn
        + " dice " + Arrays.toString(dr) + ": " + dh + " hits (18.5).")).append(Luck.hits(power, ar)).append(Luck.hits(papal ? "Protestant" : "Papacy", dr));
      c = c.append(commit(att)).append(commit(def));
      if (ah == dh) {
        if (round == 2) return c.append(Setup.say("Equal hits again: the debate is inconclusive (18.5 step 7)."));
        c = c.append(Setup.say("Equal hits: a second round with new debaters (18.5 step 7)."));
        att = second(papal, zone, att, rng);
        def = second(!papal, zone, def, rng);
        continue;
      }
      // a winner (18.5 steps 7 to 9)
      final boolean papacyWon = papal == (ah > dh);
      final GamePiece papalDeb = papal ? att : def, protDeb = papal ? def : att;
      final boolean papalDebWasCommitted = papal ? attWasCommitted : defWasCommitted;
      int diff = Math.abs(ah - dh);
      if (!papacyWon && "Campeggio".equals(who(papalDeb)) && !papalDebWasCommitted) {
        final int r = Religion.die(rng, "debate");
        c = c.append(Setup.say("Campeggio's bonus: he rolls " + r + (r >= 5 ? ", so the result is ignored (18.2)." : ", no effect (18.2).")));
        if (r >= 5) return c;
      }
      final String side = papacyWon ? "Catholic" : "Protestant";
      int flips = diff;
      if ("Aleander".equals(who(papalDeb)) && !papalDebWasCommitted) {
        flips++;
        c = c.append(Setup.say("Aleander concluded the debate: the winner flips 1 extra space (18.2)."));
      }
      c = c.append(Setup.say((papacyWon ? "The Papacy" : "The Protestant") + " wins by " + diff + " and flips " + flips
        + " space" + (flips > 1 ? "s" : "") + " to " + side + " influence, in the " + zone + " zone while it can (18.5)."));
      final GamePiece loser = papacyWon ? protDeb : papalDeb;
      if (diff > data(loser).value) c = c.append(papacyWon ? burn(loser) : disgrace(loser));
      c = c.append(Engine.set("Attempts", "Flip|" + zone + "|" + flips + "|" + side + "|debate"));
      if (Religion.targets().isEmpty()) {
        c = c.append(Engine.set("Attempts", ""));
        c = c.append(Setup.say("No space can be flipped (18.5)."));
      }
      return c;
    }
    return c;
  }

  /** The Protestant's ways to change its debater before this round: "luther" (Here I Stand, card 7, in a German
   *  debate, Luther in the game and not debating now) and "bullinger" (second round, any zone, Bullinger uncommitted). */
  static List<String> subs(GamePiece prot, String zone, int round) {
    final List<String> out = new ArrayList<>();
    if (!Engine.players().contains("Protestant")) return out;
    final GamePiece luther = named("Luther"), bull = named("Bullinger");
    // not after The Wartburg: Luther may not be used in debates for the rest of the turn (card 37; card review S2)
    if ("German".equals(zone) && luther != null && luther != prot && hereIStand() != null && !"true".equals(Engine.prop("NoProtestantDebates"))) out.add("luther");
    if (round == 2 && bull != null && bull != prot && !committed(bull)) out.add("bullinger");
    return out;
  }

  static List<String> subLabels(GamePiece prot, String zone, int round) {
    final List<String> out = new ArrayList<>();
    for (String k : subs(prot, zone, round)) {
      out.add("luther".equals(k) ? "Here I Stand: Luther for " + who(prot) + ", then draw a card (card 7)" : "Bullinger for " + who(prot) + " (his bonus)");
    }
    return out;
  }

  static GamePiece named(String debater) {
    for (GamePiece p : inGame()) if (debater.equals(who(p))) return p;
    return null;
  }

  static GamePiece hereIStand() {
    for (GamePiece p : Engine.hand("Protestant")) if (Engine.cardNumber(p) == 7) return p;
    return null;
  }

  static String[] waiting() {
    final String w = Engine.prop("DebateWait");
    return w.isEmpty() ? null : w.split("\\|", -1);
  }

  /** act("debatesub", luther|bullinger|none): the Protestant's answer before a debate round. */
  static Command substitute(String[] a) {
    final String[] w = waiting();
    if (w == null) return Engine.refuse("No debate waits for the Protestant.");
    if (!Engine.mayAct("Protestant")) return Engine.refuse("The Protestant decides whether to change its debater (card 7; Bullinger).");
    final String what = a.length > 0 ? a[0] : "";
    final String power = w[0], zone = w[1];
    final int round = Integer.parseInt(w[2]);
    GamePiece att = named(w[3]), def = named(w[4]);
    final boolean papal = "Papacy".equals(power);
    final GamePiece prot = papal ? def : att;
    if (!"none".equals(what) && !subs(prot, zone, round).contains(what)) return Engine.refuse("That change is not open now (card 7; Bullinger's bonus).");
    Command c = Engine.set("DebateWait", "");
    if (!"none".equals(what)) {
      final GamePiece in = named("luther".equals(what) ? "Luther" : "Bullinger");
      c = c.append(commit(prot));
      if ("luther".equals(what)) {
        c = c.append(Cards.discard(hereIStand())).append(Diplo.drawMain("Protestant"))
             .append(Setup.say("Here I Stand: Luther takes " + who(prot) + "'s place in round " + round + "; " + who(prot) + " is committed; the Protestant draws a card (card 7)."));
      }
      else c = c.append(Setup.say("Bullinger takes " + who(prot) + "'s place in round 2; " + who(prot) + " is committed (his bonus, 18.2)."));
      if (papal) def = in; else att = in;
    }
    else c = c.append(Setup.say("The Protestant keeps " + who(prot) + " in round " + round + "."));
    return c.append(rounds(power, zone, round, att, def, Integer.parseInt(w[5]), Integer.parseInt(w[6]), true, Engine.rng()));
  }

  /** A second-round debater: at random from the uncommitted in the zone, else from the committed (18.5 step 7). */
  private static GamePiece second(boolean papal, String zone, GamePiece first, Random rng) {
    final String ban = papal ? "" : Engine.prop("LeipzigBan");   // Leipzig Debate's ban in the second round (card 6; FAQ: any one round)
    List<GamePiece> from = pool(papal, zone, false);
    from.removeIf(p -> p == first || ban.equals(who(p)));
    if (from.isEmpty()) {
      from = pool(papal, zone, null);
      from.removeIf(p -> p == first || ban.equals(who(p)));
    }
    if (from.isEmpty()) from = List.of(first);
    return pick(from, rng);
  }

  /** Flips a debater to his committed side, into the zone's Committed box. */
  static Command commit(GamePiece p) {
    if (committed(p)) return new NullCommand();
    p.setProperty(Properties.SNAPSHOT, ((PropertyExporter) p).getProperties());
    Command c = Engine.flip(p);
    return c.append(moveTo(p, box(data(p).zone) + " Committed"));
  }

  static Command moveTo(GamePiece p, String region) {
    final Map m = Engine.map(CARD);
    final int[] at = Setup.region(CARD, region);
    return m == null || at == null ? new NullCommand() : m.placeOrMerge(p, new Point(at[0], at[1]));
  }

  /** Winter (19): every debater back to his uncommitted side. */
  static Command uncommitAll() {
    Command c = new NullCommand();
    int n = 0;
    for (GamePiece p : inGame()) {
      if (!committed(p)) continue;
      p.setProperty(Properties.SNAPSHOT, ((PropertyExporter) p).getProperties());
      c = c.append(Engine.flip(p));
      c = c.append(moveTo(p, box(data(p).zone) + " Uncommitted"));
      n++;
    }
    return n == 0 ? c : c.append(Setup.say(n + " debater" + (n > 1 ? "s" : "") + " flipped back to uncommitted (19)."));
  }

  /** Step 8: burnt at the stake, to the Papacy's Bonus VP box; a reformer of the same name leaves the map. */
  static Command burn(GamePiece p) {
    final Data.Debater d = data(p);
    Command c = Setup.say(d.name + " is burnt at the stake: " + d.value + " VP to the Papacy (18.5 step 8).");
    c = c.append(toBonus(p, "Papacy"));
    c = c.append(Engine.set("DebateVP Papacy", String.valueOf(Engine.intProp("DebateVP Papacy", 0) + d.value)));
    for (GamePiece r : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if ((d.name + " (reformer)").equals(Engine.name(r))) {
        c = c.append(Setup.say("The reformer " + d.name + " leaves the map (18.5 step 8)."));
        final Command rm = new VASSAL.command.RemovePiece(r);
        rm.execute();
        c = c.append(rm);
      }
    }
    return c;
  }

  /** Step 9: disgraced, to the Protestant's Bonus VP box. */
  static Command disgrace(GamePiece p) {
    final Data.Debater d = data(p);
    Command c = Setup.say(d.name + " is disgraced: " + d.value + " VP to the Protestant (18.5 step 9).");
    c = c.append(toBonus(p, "Protestant"));
    return c.append(Engine.set("DebateVP Protestant", String.valueOf(Engine.intProp("DebateVP Protestant", 0) + d.value)));
  }

  private static Command toBonus(GamePiece p, String power) {
    final Map m = Engine.map("Power Cards");
    final int[] at = Setup.region("Power Cards", power + " Bonus VP: " + ("Papacy".equals(power) ? "Papacy" : "Protestant"));
    return m == null || at == null ? new NullCommand() : m.placeOrMerge(p, new Point(at[0], at[1]));
  }
}
