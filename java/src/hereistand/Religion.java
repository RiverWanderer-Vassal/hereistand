// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.build.widget.PieceSlot;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;
import VASSAL.counters.PieceCloner;
import VASSAL.counters.Properties;
import VASSAL.counters.PropertyExporter;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.swing.KeyStroke;

/**
 * The religious struggle (rule 18): which spaces are Protestant, the dice for Reformation and Counter Reformation
 * attempts (18.3, 18.4), the attempts themselves, Luther's 95 Theses (18.1) and the Protestant Spaces track.
 * A space is under Protestant religious influence if a control marker there shows its Protestant side (or is a
 * Protestant control marker); otherwise it is Catholic (2.3, 2.4).
 */
final class Religion {
  private Religion() { }

  static final String EUROPE = "Europe";

  // ------------------------------------------------------------------ the board

  static List<GamePiece> at(Data.Space s) {
    final List<GamePiece> out = new ArrayList<>();
    final VASSAL.build.module.Map m = Engine.map(EUROPE);
    if (m == null) return out;
    // the top-level pieces only: a stack's pieces share its position, so whole stacks are kept or skipped at once
    // (this is called very often: the bots' choices read the board thousands of times a turn)
    for (GamePiece p : m.getPieces()) {
      final Point pt = p.getPosition();
      if (Math.abs(pt.x - s.x) > 45 || Math.abs(pt.y - s.y) > 45) continue;
      if (p instanceof VASSAL.counters.Stack) out.addAll(((VASSAL.counters.Stack) p).asList()); else out.add(p);
    }
    return out;
  }

  static GamePiece controlMarker(Data.Space s) {
    for (GamePiece p : at(s)) {
      if (Engine.name(p).endsWith(" control")) return p;
    }
    return null;
  }

  static boolean protestant(Data.Space s) {
    final GamePiece m = controlMarker(s);
    if (m == null) return false;
    return Engine.name(m).startsWith("Protestant ") || String.valueOf(m.getName()).endsWith("(Protestant)");
  }

  static boolean has(Data.Space s, String suffix) {
    for (GamePiece p : at(s)) if (Engine.name(p).endsWith(suffix)) return true;
    return false;
  }

  static boolean unrest(Data.Space s) { return has(s, "Unrest"); }
  static boolean reformer(Data.Space s) { return has(s, "(reformer)"); }
  static boolean jesuit(Data.Space s) { return has(s, "Jesuit University"); }

  /** The religious leaning of the land units' power (18.2): "P", "C" or "" (unaligned). */
  static String leaning(String power) {
    switch (power) {
      case "Protestant": return "P";
      case "Papacy": case "Hapsburg": case "France": case "Genoa": case "Hungary": case "Scotland": case "Venice":
      case "Independent": return "C";
      case "England": {
        final String r = Engine.prop("Ruler England");
        if ("Edward VI".equals(r) || "Elizabeth I".equals(r)) return "P";
        return "Mary I".equals(r) ? "C" : "";
      }
      default: return "";
    }
  }

  /** Is there a stack of land units of this leaning in the space? (18.2: one stack counts once) */
  static boolean stack(Data.Space s, String lean) {
    for (GamePiece p : at(s)) {
      final String n = Engine.name(p);
      final boolean land = n.contains(" regular (") || n.contains(" mercenary (") || "Knights of St. John".equals(n);
      if (!land) continue;
      // Ottoman cavalry and regulars are unaligned; Scottish regulars count as English while Scotland is England's ally
      final String power = "Knights of St. John".equals(n) ? "Independent" : n.substring(0, n.indexOf(' '));
      if (n.contains(" mercenary (") && !Arrays.asList("Protestant", "Papacy", "Hapsburg", "France", "England").contains(power)) continue;
      if (lean.equals(leaning(power))) return true;
    }
    return false;
  }

  /** Neighbours that count for dice: not across a pass, not in unrest (18.3 step 2, 18.4 step 2). */
  static List<Data.Space> counting(Data.Space s) {
    final List<Data.Space> out = new ArrayList<>();
    for (String n : s.adjacent) {
      if (s.passes.contains(n)) continue;
      final Data.Space a = Data.SPACES.get(n);
      if (!unrest(a)) out.add(a);
    }
    return out;
  }

  /** The Protestant's base dice against a space (18.3 step 2; 18.4 step 6). */
  static int protestantDice(Data.Space s, StringBuilder why) {
    int adj = 0, ref = 0, stacks = 0;
    for (Data.Space a : counting(s)) {
      if (protestant(a)) adj++;
      if (reformer(a)) ref++;
      if (stack(a, "P")) stacks++;
    }
    final int inRef = reformer(s) ? 2 : 0, inStack = stack(s, "P") ? 2 : 0;
    final int n = adj + ref + stacks + inRef + inStack;
    if (why != null) why.append(parts(adj, "adjacent Protestant space", ref, "adjacent reformer", stacks, "adjacent Protestant stack",
                                      inRef, "reformer in the space", inStack, "Protestant stack in the space"));
    return Math.max(1, n);
  }

  /** The Papacy's base dice for a space (18.3 step 6; 18.4 step 2). */
  static int catholicDice(Data.Space s, StringBuilder why) {
    int adj = 0, uni = 0, stacks = 0;
    for (Data.Space a : counting(s)) {
      if (!protestant(a)) adj++;
      if (jesuit(a)) uni++;
      if (stack(a, "C")) stacks++;
    }
    final int inUni = jesuit(s) ? 2 : 0, inStack = stack(s, "C") ? 2 : 0;
    final int n = adj + uni + stacks + inUni + inStack;
    if (why != null) why.append(parts(adj, "adjacent Catholic space", uni, "adjacent Jesuit university", stacks, "adjacent Catholic stack",
                                      inUni, "Jesuit university in the space", inStack, "Catholic stack in the space"));
    return Math.max(1, n);
  }

  private static String parts(Object... a) {
    final List<String> out = new ArrayList<>();
    for (int i = 0; i < a.length; i += 2) {
      final int n = (Integer) a[i];
      if (n > 0) out.add(n + " " + a[i + 1] + (n > 1 && !String.valueOf(a[i + 1]).endsWith("space") ? "s" : n > 1 ? "s" : ""));
    }
    return out.isEmpty() ? "the minimum 1 die" : String.join(", ", out);
  }

  static boolean inZone(Data.Space s, Set<String> zones) { return !s.language.isEmpty() && zones.contains(s.language); }

  /** May this Catholic space be the target of a Reformation attempt? (18.3 step 1) */
  static boolean reformable(Data.Space s) {
    if (protestant(s)) return false;
    if (reformer(s)) return true;
    for (String n : s.adjacent) if (protestant(Data.SPACES.get(n))) return true;
    return portLink(s, true);
  }

  /** May this Protestant space be the target of a Counter Reformation attempt? (18.4 step 1) */
  static boolean counterable(Data.Space s) {
    if (!protestant(s)) return false;
    if (jesuit(s)) return true;
    for (String n : s.adjacent) if (!protestant(Data.SPACES.get(n))) return true;
    return portLink(s, false);
  }

  /** A port on a sea zone with another port of this religion (18.3, 18.4 step 1). */
  static boolean portLink(Data.Space s, boolean prot) {
    for (String sea : s.seas) {
      for (Data.Space o : Data.SPACES.values()) {
        if (o != s && o.seas.contains(sea) && protestant(o) == prot) return true;
      }
    }
    return false;
  }

  // ------------------------------------------------------------------ attempts

  /** Pending attempts, in the global property Attempts: kind|zones|count|flags (e.g. Reformation|German|5|theses). */
  static String[] pending() {
    final String a = Engine.prop("Attempts");
    return a.isEmpty() ? null : a.split("\\|", -1);
  }

  static Set<String> targeted() {
    final String t = Engine.prop("Targeted");
    return t.isEmpty() ? new LinkedHashSet<>() : new LinkedHashSet<>(Arrays.asList(t.split(",")));
  }

  /** The spaces the pending attempt may target now, best odds first. */
  static List<Data.Space> targets() {
    final String[] p = pending();
    if (p == null) return List.of();
    if ("Flip".equals(p[0])) return Data.SPACES.values().stream().filter(Religion::flippable).collect(Collectors.toList());
    final boolean reform = "Reformation".equals(p[0]);
    final Set<String> done = targeted();
    return Data.SPACES.values().stream()
      .filter(s -> !done.contains(s.name) && (reform ? reformable(s) : counterable(s)) && homeOk(s, p))
      .sorted((a, b) -> Double.compare(odds(b, p), odds(a, p)))
      .collect(Collectors.toList());
  }

  /** Attempts or flips that have no space left to go to are lost (18.1, 18.3, 18.4): never a dead end. Engine.act
   *  calls this after every action. */
  static Command noTargets() {
    final String[] p = pending();
    if (p == null || !targets().isEmpty()) return new VASSAL.command.NullCommand();
    final boolean flip = "Flip".equals(p[0]);
    final String what = flip ? "flip" : p[0] + " attempt";
    final int n = Integer.parseInt(p[2]);
    Command c = Engine.set("Attempts", "").append(Bonus.clear());
    if (!flip) c = c.append(Events.afterAttempts(p[3]));
    return c.append(Setup.say("No space can be chosen, so " + (n > 1 ? "the " + n + " " + what + "s are" : "the " + what + " is") + " lost ("
                              + (flip ? "18.1" : "18.3, 18.4") + ")."));
  }

  /** Book of Common Prayer allows only English home spaces, Calais included (18.3 step 1; card 62). */
  static boolean homeOk(Data.Space s, String[] p) {
    return !Arrays.asList(p[3].split(",")).contains("englishhome") || "England".equals(s.home);
  }

  /** The attempt's dice for both sides: [attacker, defender]. */
  static int[] dice(Data.Space s, String[] p) {
    final boolean reform = "Reformation".equals(p[0]);
    final Set<String> flags = new LinkedHashSet<>(Arrays.asList(p[3].split(",")));
    int att = (reform ? protestantDice(s, null) : catholicDice(s, null)) + Bonus.dice(s, reform);
    if (reform && flags.contains("theses")) att++;
    if (reform && "true".equals(Engine.prop("PrintingPress"))) att++;
    final int def = reform ? catholicDice(s, null) : protestantDice(s, null);
    return new int[] {att, def};
  }

  /** Does the attacker win ties here? (18.3 step 8; 18.4 step 8) */
  static boolean winsTies(Data.Space s, String[] p) {
    final Set<String> zones = new LinkedHashSet<>(Arrays.asList(p[1].split(",")));
    if ("Reformation".equals(p[0])) return inZone(s, zones);
    final String pope = Engine.prop("Ruler Papacy");
    return inZone(s, zones) && ("Paul III".equals(pope) || "Julius III".equals(pope));
  }

  /** Chance of success, for ordering the choices (exact, by summing over the attacker's best die). */
  static double odds(Data.Space s, String[] p) {
    final int[] d = dice(s, p);
    final boolean ties = winsTies(s, p);
    double win = 0;
    for (int a = 1; a <= 6; a++) {
      final double pa = Math.pow(a / 6.0, d[0]) - Math.pow((a - 1) / 6.0, d[0]);
      final int need = ties ? a : a - 1;     // the defender's best must be at most this
      win += pa * (need <= 0 ? 0 : Math.pow(need / 6.0, d[1]));
    }
    return win;
  }

  static String describe(Data.Space s) {
    final String[] p = pending();
    if ("Flip".equals(p[0])) return s.name;
    final int[] d = dice(s, p);
    return s.name + ": " + d[0] + (d[0] == 1 ? " die against " : " dice against ") + d[1] + (winsTies(s, p) ? ", ties won" : "")
           + " (" + Math.round(100 * odds(s, p)) + "%)";
  }

  /** Rolls the pending attempt against a space (18.3, 18.4), flips it on success, logs both sides' dice. */
  static Command attempt(String space, java.util.Random rng) {
    final String[] p = pending();
    final Data.Space s = Data.SPACES.get(space);
    if (p == null || "Flip".equals(p[0])) return Engine.refuse("There is no Reformation or Counter Reformation attempt to make.");
    if (s == null) return Engine.refuse("No space " + space + ".");
    final boolean reform = "Reformation".equals(p[0]);
    if (targeted().contains(space)) return Engine.refuse(space + " was already a target this impulse (18.3).");
    if (!homeOk(s, p)) return Engine.refuse(space + " is not an English home space: Book of Common Prayer targets only those (18.3; card 62).");
    if (!(reform ? reformable(s) : counterable(s))) {
      return Engine.refuse(space + " can't be the target: it must be " + (reform ? "Catholic" : "Protestant")
        + " and hold a " + (reform ? "reformer" : "Jesuit university") + ", be next to a " + (reform ? "Protestant" : "Catholic")
        + " space or be a port on a sea with one (" + (reform ? "18.3" : "18.4") + ").");
    }
    final Set<String> zones = new LinkedHashSet<>(Arrays.asList(p[1].split(",")));
    final Set<String> flags = new LinkedHashSet<>(Arrays.asList(p[3].split(",")));
    final int[] d = dice(s, p);
    // +1 for Calvin's Institutes in the target zone (18.3 step 4); -1 to Papal Counter Reformation rolls after Augsburg Confession (card 39)
    final int plus = reform && inZone(s, zones) && flags.contains("plus1") ? 1 : !reform && "true".equals(Engine.prop("Augsburg")) ? -1 : 0;
    final int[] att = roll(rng, d[0], p[0] + " attempt in " + space + ", " + (reform ? "Protestant" : "Papacy"));
    final int best = max(att) + plus;
    final String attacker = reform ? "Protestant" : "Papacy", defender = reform ? "Papacy" : "Protestant";
    final StringBuilder log = new StringBuilder(p[0] + " attempt in " + space + ": " + attacker + " rolls " + d[0]
      + " dice " + Arrays.toString(att) + (plus > 0 ? " +1" : plus < 0 ? " -1 (Augsburg Confession)" : "") + ", best " + best);
    boolean success;
    final boolean ties = winsTies(s, p);
    if (reform && best >= 6 && inZone(s, zones)) {
      success = true;
      log.append(": a 6 in the target zone wins at once (18.3)");
    }
    else if (!reform && best >= 6 && ties) {
      success = true;
      log.append(": a 6 in the target zone wins at once (18.4)");
    }
    else {
      final int[] def = roll(rng, d[1], p[0] + " attempt in " + space + ", defender");
      final int dbest = max(def);
      log.append("; ").append(defender).append(" rolls ").append(d[1]).append(" dice ").append(Arrays.toString(def))
         .append(", best ").append(dbest);
      success = best > dbest || (best == dbest && ties);
      if (best == dbest) log.append(ties ? " (a tie, won by " + Data.the(attacker) + ")" : " (a tie, won by " + Data.the(defender) + ")");
    }
    final double chance = Luck.attemptChance(d[0], plus, d[1], ties, reform ? inZone(s, zones) : ties);   // 18.3, 18.4
    final Command luck = Luck.contest(attacker, Luck.RELIGION, chance, success).append(Luck.contest(defender, Luck.RELIGION, 1 - chance, !success));
    final int bd = Bonus.dice(s, reform);
    if (bd > 0) log.insert(log.indexOf(" dice "), " (" + Bonus.active() + " +" + bd + ")");
    log.append(success ? ". " + space + " becomes " + (reform ? "Protestant" : "Catholic") + "." : ". It fails.");
    Command c = Setup.say(log.toString()).append(luck);
    if (!success && flags.contains("carlstadt")) c = c.append(Bonus.carlstadtFail(s));
    final Set<String> done = targeted();
    done.add(space);
    c = c.append(Engine.set("Targeted", String.join(",", done)));
    if (success) c = c.append(flip(s, reform));
    final int left = Integer.parseInt(p[2]) - 1;
    c = c.append(Engine.set("Attempts", left <= 0 ? "" : p[0] + "|" + p[1] + "|" + left + "|" + p[3]));
    // 18.3, 18.4: a space is a target once per impulse (Targeted is cleared at the impulse's end and each phase)
    if (left > 0 && targets().isEmpty()) {
      return c.append(Engine.set("Attempts", "")).append(Bonus.clear()).append(Events.afterAttempts(p[3]))
              .append(Setup.say("No space is left to target; the other " + left + " " + p[0] + " attempt" + (left > 1 ? "s are" : " is") + " lost (18.3, 18.4)."));
    }
    if (left <= 0) c = c.append(Bonus.clear()).append(Events.afterAttempts(p[3]));
    else c = c.append(Setup.say(left + " " + p[0] + " attempt" + (left > 1 ? "s" : "") + " left."));
    return c;
  }

  // ------------------------------------------------------------------ Diet of Worms flips (18.1 steps 5 and 6)

  /** May the winner of the Diet flip this space? German zone, the other religion, next to a space of the winner's
   *  (a space flipped in this step counts, as it now is the winner's). Pending state Flip|German|n|Protestant or Catholic. */
  static boolean flippable(Data.Space s) {
    final String[] p = pending();
    if (p == null || !"Flip".equals(p[0])) return false;
    final boolean toProt = "Protestant".equals(p[3]);
    if (p.length > 4 && "circle".equals(p[4])) {
      // Secret Protestant Circle (217): any Catholic space of a zone still owed a flip
      return !protestant(s) && Arrays.asList(p[1].split(",")).contains(s.language);
    }
    if (p.length > 4) {
      switch (p[4]) {
        case "trent": return toProt ? reformable(s) : counterable(s);            // card 17: eligible for an attempt
        case "inquisition": return protestant(s) && "Italian".equals(s.language);  // card 56
        case "spanish": return protestant(s) && "Spanish".equals(s.language);      // card 58
        case "anabaptists": return protestant(s) && !Data.ELECTORATES.contains(s.name) && !Events.occupied(s);  // card 67
        case "frederick": return Events.fredNearest().contains(s);              // card 78
        default: break;
      }
    }
    if (p.length > 4 && "debate".equals(p[4])) {
      // 18.5 step 7: spaces eligible for an attempt (18.3, 18.4 step 1), in the debate's zone while any there are
      if (!(toProt ? reformable(s) : counterable(s))) return false;
      if (s.language.equals(p[1])) return true;
      for (Data.Space o : Data.SPACES.values()) if (o.language.equals(p[1]) && (toProt ? reformable(o) : counterable(o))) return false;
      return true;
    }
    if (!s.language.equals(p[1])) return false;
    if (protestant(s) == toProt) return false;
    for (String n : s.adjacent) if (protestant(Data.SPACES.get(n)) == toProt) return true;
    for (String n : s.passes) if (protestant(Data.SPACES.get(n)) == toProt) return true;
    return false;
  }

  static Command flipChosen(String space) {
    final String[] p = pending();
    final Data.Space s = Data.SPACES.get(space);
    if (p == null || !"Flip".equals(p[0])) return Engine.refuse("There are no spaces to flip.");
    if (s == null) return Engine.refuse("No space " + space + ".");
    final String who = "Protestant".equals(p[3]) ? "Protestant" : "Papacy";
    if (Engine.enforced() && !Engine.mayAct(who)) return Engine.refuse("The " + who + " chooses the spaces (18.1).");
    if (!flippable(s) && p.length > 4 && java.util.List.of("trent", "inquisition", "spanish", "anabaptists", "frederick").contains(p[4])) {
      final List<String> ok = new ArrayList<>();
      for (Data.Space t : targets()) ok.add(t.name);
      return Engine.refuse(space + " can't be chosen: choose from " + String.join(", ", ok) + ".");
    }
    if (!flippable(s)) {
      return Engine.refuse(p.length > 4 ? space + " can't be flipped: it must be open to a " + ("Protestant".equals(p[3]) ? "Reformation" : "Counter Reformation")
        + " attempt, in the " + p[1] + " zone while any space there is (18.5)."
        : space + " can't be flipped: it must be a " + ("Protestant".equals(p[3]) ? "Catholic" : "Protestant")
        + " space in the German language zone next to a " + p[3] + " space (18.1).");
    }
    final boolean toProt = "Protestant".equals(p[3]);
    final java.util.Map<String, String[]> label = java.util.Map.of(
      "circle", new String[] {"Secret Protestant Circle: ", " (card 217)."}, "debate", new String[] {"Debate: ", " (18.5)."},
      "trent", new String[] {"Council of Trent: ", " (card 17)."}, "inquisition", new String[] {"Papal Inquisition: ", " (card 56)."},
      "spanish", new String[] {"Spanish Inquisition: ", " (card 58)."},
      "anabaptists", new String[] {"Anabaptists: ", " (card 67)."}, "frederick", new String[] {"Frederick the Wise: ", " (card 78)."});
    final String[] lb = p.length > 4 ? label.getOrDefault(p[4], new String[] {"", "."}) : new String[] {"Diet of Worms: ", " (18.1)."};
    final String why = lb[0], rule = lb[1];
    Command c = Setup.say(why + space + " becomes " + p[3] + rule);
    c = c.append(flip(s, toProt));
    final int left = Integer.parseInt(p[2]) - 1;
    final String[] rest = p.clone();
    rest[2] = String.valueOf(left);
    if (p.length > 4 && "circle".equals(p[4])) {
      final List<String> zs = new ArrayList<>(Arrays.asList(p[1].split(",")));
      zs.remove(s.language);
      rest[1] = String.join(",", zs);
    }
    c = c.append(Engine.set("Attempts", left <= 0 ? "" : String.join("|", rest)));
    if (left > 0 && targets().isEmpty()) {
      c = c.append(Engine.set("Attempts", ""));
      return c.append(Setup.say("No space is left to flip; the other " + left + " flip" + (left > 1 ? "s are" : " is") + " lost."));
    }
    return left > 0 ? c.append(Setup.say(left + " flip" + (left > 1 ? "s" : "") + " left.")) : c;
  }

  static int[] roll(java.util.Random rng, int n) { return roll(rng, n, Engine.lastAction); }

  /** n dice, sorted: from Fair Play in play, from the given RNG in the tests (core-rules "Fair Play dice"). */
  static int[] roll(java.util.Random rng, int n, String what) {
    if (n <= 0) return new int[0];
    final int[] r;
    if (rng instanceof Engine.LiveRng) r = Engine.fairDice(what + ": " + n + (n == 1 ? " die" : " dice"), n);
    else {
      r = new int[n];
      for (int i = 0; i < n; i++) r[i] = 1 + rng.nextInt(6);
    }
    Arrays.sort(r);
    return r;
  }

  /** One die. */
  static int die(java.util.Random rng, String what) { return roll(rng, 1, what)[0]; }

  static int max(int[] r) { int m = 0; for (int v : r) m = Math.max(m, v); return m; }

  // ------------------------------------------------------------------ changing the board

  /** Flips a space's religious influence, placing a marker if it has none (2.4; minor and independent homes take
   *  independent markers, 18.3 note), then keeps the Protestant Spaces track in step. */
  static Command flip(Data.Space s, boolean toProtestant) { return flip(s, toProtestant, true); }

  /** A new control marker keeps the space's Protestant influence: flipped quietly, as nothing changed for the player
   *  (Mark's game 26121402: "Liege turns Protestant" when the Hapsburg took an already Protestant Liege). */
  static Command keepProtestant(Data.Space s) { return flip(s, true, false); }

  private static Command flip(Data.Space s, boolean toProtestant, boolean say) {
    Command c = new NullCommand();
    GamePiece m = controlMarker(s);
    if (m == null) {
      // Germany is under Hapsburg markers (21.6); minor and independent homes take independent markers (18.3 note)
      final String owner = "Protestant".equals(s.home) ? "Hapsburg" : Data.MAJORS.contains(s.home) ? s.home : "Independent";
      final String marker = owner + (s.key() ? " key control" : " control");
      m = clone(marker);
      if (m == null) return Setup.say("No " + marker + " marker to place in " + s.name + ".");
      c = c.append(Engine.map(EUROPE).placeOrMerge(m, new Point(s.x, s.y)));
    }
    final boolean prot = protestant(s);
    if (prot != toProtestant && !Engine.name(m).startsWith("Protestant ")) {
      m.setProperty(Properties.SNAPSHOT, ((PropertyExporter) m).getProperties());
      c = c.append(Engine.flip(m));
      if (say) c = c.append(Setup.say(s.name + (toProtestant ? " turns Protestant" : " returns to Catholic") + " religious influence (2.4)."));
    }
    if (toProtestant && Data.ELECTORATES.contains(s.name)) c = c.append(electorate(s));
    return c.append(track());
  }

  /** A Protestant control marker, Protestant side up, in the space (21.6: Protestant political control of its home
   *  spaces after the Schmalkaldic League). The space's other control markers must be gone first. */
  static Command protestantMarker(Data.Space s) {
    final GamePiece m = clone("Protestant control");
    if (m == null) return new NullCommand();
    Command c = Engine.map(EUROPE).placeOrMerge(m, new Point(s.x, s.y));
    m.setProperty(Properties.SNAPSHOT, ((PropertyExporter) m).getProperties());
    return c.append(Engine.flip(m));
  }

  static GamePiece clone(String entry) {
    for (PieceSlot slot : GameModule.getGameModule().getAllDescendantComponentsOf(PieceSlot.class)) {
      if (entry.equals(slot.getConfigureName())) return PieceCloner.getInstance().clonePiece(slot.getPiece());
    }
    return null;
  }

  /** An electorate turning Protestant brings its regulars from the Electorate display onto the map (21.6). After the
   *  Schmalkaldic League only while it is also under Protestant political control and not under siege; until then
   *  they are withheld, and come on the moment both hold (electorates(), after every step; 21.6, FAQ). */
  static Command electorate(Data.Space s) {
    if ("true".equals(Engine.prop("Schmalkaldic"))
        && (!protestant(s) || !"Protestant".equals(Engine.control(s)) || Military.underSiege(s))) return new NullCommand();
    final Map m = Engine.map(EUROPE);
    final int[] box = Setup.region(EUROPE, "Electorate Display: " + s.name);
    if (box == null) return new NullCommand();
    Command c = new NullCommand();
    int n = 0;
    for (GamePiece p : Engine.pieces(m)) {
      final Point pt = p.getPosition();
      if (Math.abs(pt.x - box[0]) <= 50 && Math.abs(pt.y - box[1]) <= 50 && Engine.name(p).startsWith("Protestant regular")) {
        c = c.append(m.placeOrMerge(p, new Point(s.x, s.y)));
        n++;
      }
    }
    return n == 0 ? c : c.append(Setup.say("The Protestant regulars on the Electorate display join " + s.name + " (21.6)."));
  }

  /** After the Schmalkaldic League: withheld electorate regulars come on once their electorate is Protestant in
   *  religion and political control and not under siege (21.6; FAQ). */
  static Command electorates() {
    if (!"true".equals(Engine.prop("Schmalkaldic"))) return new NullCommand();
    Command c = new NullCommand();
    for (String e : Data.ELECTORATES) {
      final Data.Space s = Data.SPACES.get(e);
      if (s != null) c = c.append(electorate(s));
    }
    return c;
  }

  /** The Protestant Spaces and English Home Spaces markers on the Religious Struggle card (2.3, 21.3). */
  static Command track() {
    int all = 0, english = 0;
    for (Data.Space s : Data.SPACES.values()) {
      if (!protestant(s)) continue;
      all++;
      if ("England".equals(s.home)) english++;
    }
    Command c = Engine.set("ProtestantSpaces", String.valueOf(all));
    c = c.append(moveTo("Protestant Spaces", Math.min(all, 50)));
    return c.append(moveTo("English Home Spaces", english));
  }

  static Command moveTo(String marker, int n) {
    final Map m = Engine.map("Religious Struggle");
    final int[] at = Setup.region("Religious Struggle", "Protestant Spaces " + n);
    if (m == null || at == null) return new NullCommand();
    for (GamePiece p : Engine.pieces(m)) {
      if (marker.equals(Engine.name(p))) {
        if (p.getPosition().equals(new Point(at[0], at[1]))) return new NullCommand();
        return m.placeOrMerge(p, new Point(at[0], at[1]));
      }
    }
    return new NullCommand();
  }

  /** Luther's 95 Theses (18.1): Luther to Wittenberg, Wittenberg Protestant with its 2 regulars, then 5 Reformation
   *  attempts in the German zone, each with 1 extra die; the card leaves the game. */
  static Command theses() {
    if (!"Luther".equals(Engine.phase())) return Engine.refuse("Luther's 95 Theses is played in the first phase of Turn 1 (18.1).");
    if (!Engine.prop("Attempts").isEmpty() || "true".equals(Engine.prop("ThesesPlayed"))) {
      return Engine.refuse("Luther's 95 Theses has been played.");
    }
    final Data.Space w = Data.SPACES.get("Wittenberg");
    Command c = Setup.say("The Protestant plays Luther's 95 Theses (card 8, 18.1).");
    final GamePiece luther = clone("Luther (reformer)");
    if (luther != null) c = c.append(Engine.map(EUROPE).placeOrMerge(luther, new Point(w.x, w.y)));
    c = c.append(flip(w, true));
    final GamePiece card = Engine.findCard(8);
    final VASSAL.build.module.map.DrawPile out = VASSAL.build.module.map.DrawPile.findDrawPile("Removed From Game");
    if (card != null && out != null) c = c.append(Cards.toPile(card, out));
    c = c.append(Engine.set("ThesesPlayed", "true"));
    c = c.append(Engine.set("Targeted", ""));
    c = c.append(Engine.set("Attempts", "Reformation|German|5|theses"));
    return c.append(Setup.say("5 Reformation attempts in the German language zone, 1 extra die each (18.1)."));
  }
}
