// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What each power's bot wants in a six-power game (plan v0.8): its natural enemies and allies, when it sues for peace,
 * what a deal is worth to it, and its own best events. From the rules (9, 21) and the per-power strategy notes Mark
 * pointed to (project files hereistand/bot-notes, paraphrased; not shipped): the Ottoman and France are natural allies
 * against the Hapsburgs, the Hapsburgs and the Papacy against France and the Reformation; England keeps out of a war
 * with France and the Hapsburgs at once and goes for Scotland; France plays Patron of the Arts while Francis lives.
 * Bot.score calls this.
 * <p>Spite (Mark, 2026-12-09: a runner-up place is fine if the rivals who tried to profit at the bot's expense do worse):
 * a bot keeps a grudge against a power that declared war on it, broke its word, took its home spaces or excommunicated
 * its ruler. It won't ally with, pay or make an easy peace with that power, and when it is out of the running it goes
 * to war against the one it holds the worst grudge against. Deception (Mark, 2026-12-09: bots may deceive): in the
 * Negotiation Segment a bot may promise peace, which is not binding (9.1), to the power it means to attack.
 */
final class Policy {
  private Policy() { }

  /** The wars a power starts on its own (9.6): its natural enemies, majors and minors. */
  private static final Map<String, Set<String>> ENEMIES = Map.of(
    "Ottoman", Set.of("Hapsburg", "Hungary"),
    "Hapsburg", Set.of("France"),
    "France", Set.of("Hapsburg"),
    "England", Set.of("Scotland"),
    "Papacy", Set.of(),
    "Protestant", Set.of());

  /** Natural allies (an alliance for the turn is worth something to both). */
  private static final List<Set<String>> ALLIES = List.of(Set.of("Ottoman", "France"), Set.of("Hapsburg", "Papacy"), Set.of("England", "Papacy"));

  static boolean allies(String a, String b) { return ALLIES.stream().anyMatch(s -> s.contains(a) && s.contains(b)); }

  /** Majors the power is at war with now. */
  static int majorWars(String pw) {
    int n = 0;
    for (String o : Data.MAJORS) if (!o.equals(pw) && Land.atWar(pw, o)) n++;
    return n;
  }

  /** Whether the power declares war on the target now: a natural enemy, or a major it holds a grudge against (more
   *  readily once it is out of the running), and no more than one other major war. */
  static boolean wantsWar(String pw, String target) {
    if (Data.MAJORS.contains(target) && majorWars(pw) >= 2) return false;
    if (ENEMIES.getOrDefault(pw, Set.of()).contains(target)) return true;
    if (!Data.MAJORS.contains(target)) return false;
    // all against the leader, natural allies too, from turn 3: a Domination Victory needs only a 5 VP lead from the
    // end of turn 4 (23.3), so a 3 VP lead is already the danger
    // ... but only when it can strike the leader this turn, or the leader can't strike back at it (Fable review B3:
    // England and the Papacy declared war on the Ottoman with nothing in reach; the Ottoman took Ravenna and Rome)
    if (target.equals(leader()) && Engine.turn() >= 3 && VP.total(target) - VP.total(pw) >= 3)
      return canStrike(pw, target) || !canStrike(target, pw);
    if (allies(pw, target)) return false;
    final int g = grudge(pw, target);
    return g >= 6 || (g >= 3 && outOfRunning(pw) && target.equals(worstGrudge(pw)));
  }

  /** The power well ahead (3 VP or more over the next), or "": the others turn on it (a domination or standard
   *  victory is near, 23.3). */
  static String leader() {
    String top = "";
    int a = -99, b = -99;
    for (String o : Data.MAJORS) {
      final int v = VP.total(o);
      if (v > a) { b = a; a = v; top = o; } else if (v > b) b = v;
    }
    return a - b >= 3 ? top : "";
  }

  // ------------------------------------------------------------------ spite

  /** How much the power holds against the other: 3 for each declaration of war on it (and 3 more for each broken
   *  promise of peace), the home spaces the other holds (key 3, others 1), and 3 while the Papacy keeps its ruler
   *  excommunicated. */
  static int grudge(String pw, String other) {
    if (pw.equals(other) || other == null || other.isEmpty()) return 0;
    int n = lost(pw, other);
    for (String e : Segments.list("Grudges")) if (e.equals(pw + ">" + other)) n += 3;
    if ("Papacy".equals(other) && Data.MAJORS.contains(pw) && !"Papacy".equals(pw) && Segments.excommunicated(pw)) n += 3;
    return n;
  }

  /** The major the power holds the worst grudge against, or "". */
  static String worstGrudge(String pw) {
    String w = "";
    int top = 0;
    for (String o : Data.MAJORS) {
      final int g = grudge(pw, o);
      if (g > top) { top = g; w = o; }
    }
    return w;
  }

  /** Whether the power is well behind the leader (8 VP or more), so spoiling its exploiters is worth more than its own VP. */
  static boolean outOfRunning(String pw) {
    int top = 0;
    for (String o : Data.MAJORS) top = Math.max(top, VP.total(o));
    return top - VP.total(pw) >= 8;
  }

  // ------------------------------------------------------------------ deception (9.1: only the deal items bind)

  /** What the bot says in the Negotiation Segment: a promise of peace to the power it means to attack (a lie, about
   *  two times in three), and its word to its natural ally (kept: it never declares war on an ally). Nothing binds. */
  static List<String[]> promises(String pw, java.util.Random r) {
    final List<String[]> out = new ArrayList<>();
    for (String o : Data.MAJORS) {
      if (o.equals(pw) || Land.atWar(pw, o)) continue;
      if (wantsWar(pw, o) && r.nextInt(3) < 2) out.add(new String[] {o, "we have no quarrel with you this turn."});
      else if (allies(pw, o)) out.add(new String[] {o, "you have nothing to fear from us."});
    }
    return out;
  }

  /** Home spaces of a power that another controls. */
  static int lost(String pw, String to) {
    int n = 0;
    for (Data.Space s : Data.SPACES.values()) if (pw.equals(s.home) && to.equals(Engine.control(s))) n += s.key() ? 3 : 1;
    return n;
  }

  /** Whether the power is losing the war with the other: it has lost more home ground than it took. */
  static boolean losing(String pw, String other) { return other != null && !other.isEmpty() && lost(pw, other) > lost(other, pw); }

  /** Offers the bot floats as the Diplomacy Phase begins, before the Negotiation Segment (Mark, 2026-12-09: an offer
   *  made beforehand and then not made, or not accepted, in the round is a non-binding promise too). Each is {listener,
   *  "offer:ITEM" or "accept:ITEM", words}. An alliance to a natural ally and peace when losing are meant; peace to a
   *  power it is beating (one time in three) and acceptance of an alliance from the power it means to attack (one time
   *  in two) are lies. */
  static List<String[]> floats(String pw, java.util.Random r) {
    final List<String[]> out = new ArrayList<>();
    if (Engine.turn() == 1) return out;
    for (String o : Data.MAJORS) {
      if (o.equals(pw)) continue;
      final boolean we = Deals.mayPropose(pw, o);
      if (Land.atWar(pw, o)) {
        if (losing(pw, o) || r.nextInt(3) == 0) {
          out.add(we ? new String[] {o, "offer:peace", "we will offer you peace in the Negotiation Segment."}
                     : new String[] {o, "accept:peace", "we will accept peace if you offer it in the Negotiation Segment."});
        }
      } else if (!Land.allied(pw, o) && allies(pw, o) && grudge(pw, o) < 3) {
        out.add(we ? new String[] {o, "offer:ally", "we will offer you an alliance in the Negotiation Segment."}
                   : new String[] {o, "accept:ally", "we will accept an alliance if you offer it in the Negotiation Segment."});
      } else if (wantsWar(pw, o) && !allies(pw, o) && !we && r.nextInt(2) == 0) {
        out.add(new String[] {o, "accept:ally", "we will accept an alliance if you offer it in the Negotiation Segment."});
      }
    }
    return out;
  }

  // ------------------------------------------------------------------ the front (Spring Deployment, 10)

  /** Steps over land (connections and passes, 2.5) from the space to the nearest space an enemy at war controls or
   *  holds land units in; 99 when none within 6. */
  static int toFront(String pw, String from) {
    final java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(List.of(from));
    final Map<String, Integer> d = new java.util.HashMap<>(Map.of(from, 0));
    while (!q.isEmpty()) {
      final String n = q.poll();
      final Data.Space s = Data.SPACES.get(n);
      if (s == null) continue;
      if (enemyAt(pw, s)) return d.get(n);
      if (d.get(n) >= 6) continue;
      final List<String> next = new ArrayList<>(s.adjacent);
      next.addAll(s.passes);
      for (String m : next) if (!d.containsKey(m)) { d.put(m, d.get(n) + 1); q.add(m); }
    }
    return 99;
  }

  /** Whether an army of the power (2 units or more) stands within 3 steps over land of a space the other controls or
   *  holds units in, or 4 steps for a port (an army may cross by sea, 12.5, or the Adriatic by naval transport). */
  static boolean canStrike(String pw, String other) {
    for (Data.Space s : Data.SPACES.values()) {
      if (Land.units(Land.army(s, pw, null)) < 2) continue;
      final java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(List.of(s.name));
      final Map<String, Integer> d = new java.util.HashMap<>(Map.of(s.name, 0));
      final int max = s.seas.isEmpty() ? 3 : 4;
      while (!q.isEmpty()) {
        final String n = q.poll();
        final Data.Space t = Data.SPACES.get(n);
        if (t == null) continue;
        if (other.equals(Engine.control(t)) || Land.units(Land.army(t, other, null)) > 0) return true;
        if (d.get(n) >= max) continue;
        final List<String> next = new ArrayList<>(t.adjacent);
        next.addAll(t.passes);
        for (String m : next) if (!d.containsKey(m)) { d.put(m, d.get(n) + 1); q.add(m); }
      }
    }
    return false;
  }

  private static boolean enemyAt(String pw, Data.Space s) {
    final String c = Engine.control(s);
    if (c != null && !c.isEmpty() && !c.equals(pw) && Land.atWar(pw, c)) return true;
    for (String o : Land.powersIn(s, null)) if (!o.equals(pw) && Land.atWar(pw, o) && Land.units(Land.army(s, o, null)) > 0) return true;
    return false;
  }

  /** A spring deployment to this space: worth it when it brings the capital's army nearer a war, and the capital is not
   *  itself the front (2 steps or less from an enemy: keep the army home). Below 10 (no deployment) otherwise. */
  static double deployScore(String pw, String fromName, String toName) {
    if (toFront(pw, fromName) <= 2) return 4;
    final int now = toFront(pw, fromName), then = toFront(pw, toName);
    final double t = towardTarget(pw, fromName, toName);
    if ((then >= now || then == 99) && t <= 0) return 4;
    return 12 + Math.max(0, Math.min(now, 8) - then) + t;
  }

  // ------------------------------------------------------------------ targets (the strategy notes, per power)

  /** The spaces each power campaigns for when it is at war with their holder: the Ottoman up the Danube to Vienna and
   *  Rhodes, the Hapsburgs Metz and Milan, France Milan and Genoa, England the Scottish keys, the Papacy Florence by way
   *  of Modena, the Protestant the electorates (after the League). */
  static final Map<String, List<String>> TARGETS = Map.of(
    "Ottoman", List.of("Belgrade", "Buda", "Vienna", "Rhodes"),
    "Hapsburg", List.of("Metz", "Milan", "Florence"),
    "France", List.of("Milan", "Genoa", "Florence"),
    "England", List.of("Edinburgh", "Stirling", "Calais"),
    "Papacy", List.of("Modena", "Florence", "Ravenna"),
    "Protestant", List.of("Augsburg", "Mainz", "Trier", "Cologne", "Brandenburg", "Wittenberg"));

  /** The targets the power may campaign for now: held by a power it is at war with. */
  static List<String> openTargets(String pw) {
    final List<String> out = new ArrayList<>();
    for (String t : TARGETS.getOrDefault(pw, List.of())) {
      final Data.Space s = Data.SPACES.get(t);
      if (s == null) continue;
      final String c = Engine.control(s);
      if (c != null && !c.isEmpty() && !c.equals(pw) && Land.atWar(pw, c)) out.add(t);
    }
    // at war with the VP leader: its keys too, wherever they are (each is VP and cards to it, 23.2, 6.2)
    final String lead = leader();
    if (!lead.isEmpty() && !lead.equals(pw) && Land.atWar(pw, lead)) {
      for (Data.Space s : Data.SPACES.values()) if (s.key() && lead.equals(Engine.control(s)) && !out.contains(s.name)) out.add(s.name);
    }
    return out;
  }

  /** Land steps (connections and passes) from the space to the nearest of the spaces; 99 when none within 8. */
  static int steps(String from, List<String> to) {
    if (to.isEmpty()) return 99;
    final java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(List.of(from));
    final Map<String, Integer> d = new java.util.HashMap<>(Map.of(from, 0));
    while (!q.isEmpty()) {
      final String n = q.poll();
      if (to.contains(n)) return d.get(n);
      final Data.Space s = Data.SPACES.get(n);
      if (s == null || d.get(n) >= 8) continue;
      final List<String> next = new ArrayList<>(s.adjacent);
      next.addAll(s.passes);
      for (String m : next) if (!d.containsKey(m)) { d.put(m, d.get(n) + 1); q.add(m); }
    }
    return 99;
  }

  /** What a move or deployment from one space to another adds for the power's targets: 12 into a target, 5 for a step
   *  nearer one, 0 otherwise. */
  static double towardTarget(String pw, String from, String to) {
    final List<String> t = openTargets(pw);
    if (t.isEmpty()) return 0;
    if (t.contains(to)) return 12;
    final int a = steps(from, t), b = steps(to, t);
    return b < a && b < 99 ? 5 : 0;
  }

  // ------------------------------------------------------------------ the army (strategy notes: build at the front,
  // guard the capital, assault with the odds)

  /** Units each power keeps in a capital while an enemy is near (strategy notes: 4 in Vienna with a relief force near;
   *  never leave Paris bare; Istanbul likewise). */
  static final Map<String, Integer> GUARD = Map.of("Vienna", 4, "Paris", 2, "Istanbul", 2);

  /** Land units of the power in the space. */
  static int unitsAt(String pw, Data.Space s) { return Land.units(Land.army(s, pw, null)); }

  /** Whether the capital would be left short of its guard with an enemy 3 steps or less away. */
  static boolean guardShort(String pw, Data.Space s, int left) {
    final Integer g = GUARD.get(s.name);
    return g != null && pw.equals(s.home) && left < g && toFront(pw, s.name) <= 3;
  }

  /** Whether the space is a capital of the power (one in GUARD) that is besieged, or short of its guard with an enemy
   *  army at war two steps or less away (strategy notes: 4 in Vienna; Fable review B2). */
  static boolean capitalInDanger(String pw, Data.Space s) {
    if (s == null || !GUARD.containsKey(s.name) || !pw.equals(s.home) || !pw.equals(Engine.control(s))) return false;
    if (Land.besieged(s.name, pw)) return true;
    return unitsAt(pw, s) < GUARD.get(s.name) && toFront(pw, s.name) <= 2;
  }

  /** Whether any capital of the power is in danger (capitalInDanger). */
  static boolean anyCapitalInDanger(String pw) {
    for (String c : GUARD.keySet()) if (capitalInDanger(pw, Data.SPACES.get(c))) return true;
    return false;
  }

  /** Where to raise, buy or build a land unit (17.1, 17.3): with an army that has a leader, near the front and the
   *  power's targets, and in a capital short of its guard. 0 to about 14; Bot.spend adds it to the action's worth. */
  static double buildPlace(String pw, String where) {
    final Data.Space s = Data.SPACES.get(where);
    if (s == null) return 0;
    double v = 0;
    final int f = toFront(pw, where);
    if (f < 99) v += Math.max(0, 6 - f);
    for (VASSAL.counters.GamePiece g : Land.army(s, pw, null)) if (Land.isLeader(g)) { v += 3; break; }
    final int t = steps(where, openTargets(pw));
    if (t < 99) v += Math.max(0, 3 - t);
    if (guardShort(pw, s, unitsAt(pw, s))) v += 4;
    if (capitalInDanger(pw, s)) v += 10;                             // Fable review B2
    if (s.fortified()) v += 2;                                       // raise behind walls (review B1: 7 in open Berwick)
    return v;
  }

  /** An assault (15.1) on the space, by its dice: only with the odds, more for a key or a target. The attacker rolls
   *  half its units (rounded up) plus its best leader's battle rating; the defender its units, its leader and 1. */
  static double assaultScore(String pw, String where) {
    final Data.Space s = Data.SPACES.get(where);
    if (s == null) return 45;                                       // a foreign war (21.7)
    final String b = Land.besieger(pw, s), ctl = Engine.control(s);
    final List<VASSAL.counters.GamePiece> a = Land.formation(Land.army(s, b, false)), d = Land.army(s, ctl, true);
    final double v = (s.key() ? 8 : 0) + (TARGETS.getOrDefault(pw, List.of()).contains(where) ? 4 : 0);
    if (Land.units(d) == 0) return 50 + v;
    final int an = (Land.unitsNoCav(a) + 1) / 2 + Land.bestBattle(a), dn = Land.unitsNoCav(d) + Land.bestBattle(d) + 1;
    if (an >= dn + 2) return 48 + v;
    if (an >= dn) return 36 + v;
    if (an + 1 >= dn) return 18 + v / 2;
    return 6;
  }

  // ------------------------------------------------------------------ religion (18.3, 18.4)

  /** The share of n Reformation (or Counter Reformation) attempts in the language zone that should succeed now: the
   *  mean odds of the n best targets (Religion.odds, ties won in the target zone), 0 to 1. A zone with no Protestant
   *  space near it (the English or French zone before Cranmer or Calvin) is worth little, so the bots publish and
   *  translate where the attempts can land. */
  static double zoneRate(String zone, boolean reform, int n) {
    final String[] p = {reform ? "Reformation" : "Counter Reformation", zone, String.valueOf(n), ""};
    final List<Double> odds = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) {
      if (!(reform ? Religion.reformable(s) : Religion.counterable(s))) continue;
      odds.add(Religion.odds(s, p));
    }
    odds.sort(java.util.Collections.reverseOrder());
    double sum = 0;
    for (int i = 0; i < n && i < odds.size(); i++) sum += odds.get(i);
    return sum / n;
  }

  /** A debate's expected edge for the caller (18.5 steps 4 to 7): hits expected per round (5 or 6 hits, one die in three)
   *  of the caller's average uncommitted debater (value + 3 dice; Eck +1, Gardiner +1 in the English zone) less those
   *  of the average defender in the chosen pool (value + 2 dice uncommitted, + 1 committed). The attacker and defender
   *  are both drawn at random, so the average is the right measure (strategy notes: weak debaters lose). */
  static double debateEdge(String power, String arg) {
    final String[] a = arg.split("\\|");
    final String zone = a[0];
    final boolean papal = "Papacy".equals(power);
    final List<VASSAL.counters.GamePiece> att = Debate.pool(papal, zone, false);
    final List<String> pools = Debate.defenderPools(power, zone);
    final String which = a.length > 1 ? a[1] : pools.isEmpty() ? "uncommitted" : pools.get(0);
    final List<VASSAL.counters.GamePiece> def = Debate.pool(!papal, zone, "committed".equals(which));
    if (att.isEmpty() || def.isEmpty()) return 0;
    double an = 0, dn = 0;
    for (VASSAL.counters.GamePiece p : att) {
      final Data.Debater d = Debate.data(p);
      if (d == null) continue;
      an += d.value + 3 + ("Eck".equals(d.name) || ("Gardiner".equals(d.name) && "English".equals(zone)) ? 1 : 0);
    }
    for (VASSAL.counters.GamePiece p : def) {
      final Data.Debater d = Debate.data(p);
      if (d != null) dn += d.value + ("committed".equals(which) ? 1 : 2);
    }
    return (an / att.size() - dn / def.size()) / 3.0;
  }

  /** What a debater's bonus costs the Papacy's later debates (18.2: a committed debater no longer attacks, and defends
   *  with one die less): nothing for a weak one, more the stronger it is (strategy notes: use the bonuses, but don't
   *  spend the strong debaters). */
  static double bonusCost(String name) {
    final Data.Debater d = Data.DEBATERS.get(name);
    return d == null ? 0 : 6 * Math.max(0, d.value - 2);
  }

  /** Where a Jesuit university helps most (18.4: 2 Papal dice in its space, 1 in each neighbour): a Catholic space with
   *  Protestant neighbours it defends, and Protestant neighbours it can win back; 0 to 16. */
  static double jesuitPlace(String where) {
    final Data.Space s = Data.SPACES.get(where);
    if (s == null) return 0;
    int prot = 0;
    for (Data.Space a : Religion.counting(s)) if (Religion.protestant(a)) prot++;
    return Math.min(16, 4 * prot) + ("German".equals(s.language) ? 2 : 0);
  }

  // ------------------------------------------------------------------ piracy (16.4; strategy notes: the Ottoman's VP)

  /** A sea zone where the Ottoman may still initiate piracy this turn: a power's port on it, not yet pirated. */
  static boolean pirateSea(String zone) {
    return Data.SEAS.containsKey(zone) && !Piracy.zones().contains(zone) && Piracy.zones().size() < 4 && !Piracy.targets(zone).isEmpty();
  }

  /** Corsairs that a Naval Move could have in the zone: those there and those free in ports next to it (16.1). */
  static int gather(String zone) {
    int n = Piracy.corsairs(zone).size();
    for (VASSAL.counters.GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if (!"Ottoman corsair".equals(Engine.name(g))) continue;
      final String at = Naval.where(g);
      if (!at.isEmpty() && !Data.SEAS.containsKey(at) && Naval.adjacent(at).contains(zone)) n++;
    }
    return n;
  }

  /** The sea zone to gather the corsairs in: a zone it may pirate where the most can be (2 or more give 2 dice, 16.4 step 4),
   *  or "" when no corsair can reach one. Mark, 2026-12-16: the bot left a corsair behind in Algiers. */
  static String pirateZone() {
    String best = "";
    int most = 0;
    for (String z : Data.SEAS.keySet()) {
      if (!pirateSea(z)) continue;
      final int n = gather(z);
      if (n > most) { most = n; best = z; }
    }
    return best;
  }

  /** How many more corsairs a Naval Move would bring into the best zone (0: piracy now gains nothing by waiting). */
  static int corsairGain() {
    final String z = pirateZone();
    return z.isEmpty() ? 0 : gather(z) - Piracy.corsairs(z).size();
  }

  /** Corsairs in port next to such a sea zone: worth a Naval Move (16.1) to take them out to it. */
  static boolean corsairsToSail() {
    return Actions.cp() >= 3 && corsairGain() > 0;   // 1 CP for the move, 2 for the piracy
  }

  /** A naval unit move the Ottoman declares (16.1): corsairs out of port to a sea zone it may pirate, all of them (the
   *  bigger move scores more), into the zone where most can gather. */
  static double navalAdd(String pw, String from, String to, String power) { return navalAdd(pw, from, to, power, 1); }

  static double navalAdd(String pw, String from, String to, String power, int n) {
    if (!"Ottoman".equals(pw) || !"Ottoman".equals(power) || Data.SEAS.containsKey(from) || !pirateSea(to)) return 2;
    for (VASSAL.counters.GamePiece g : Naval.at(from)) {
      if ("Ottoman corsair".equals(Engine.name(g))) return 22 + 2 * Math.min(n, 6) + (to.equals(pirateZone()) ? 4 : 0);
    }
    return 2;
  }

  // ------------------------------------------------------------------ fleets (15.1, 16.1 to 16.4, 17.2; Mark,
  // 2026-12-16: every bot builds squadrons, moves its fleets and uses naval transport, not only the Ottoman corsairs)

  /** Naval combat dice of the powers at war with this one in a location (16.2; +1 for the defender of a port). */
  static int enemyDice(String pw, String loc) {
    final List<VASSAL.counters.GamePiece> e = new ArrayList<>();
    for (VASSAL.counters.GamePiece g : Naval.at(loc)) if (Naval.isNaval(g) || Naval.isNavalLeader(g)) if (Land.atWar(pw, Naval.owner(g))) e.add(g);
    return Naval.ships(e) == 0 ? 0 : Naval.dice(e) + (Naval.isPort(loc) ? 1 : 0);
  }

  /** The power's own naval combat dice in a location. */
  static int ownDice(String pw, String loc) {
    final List<VASSAL.counters.GamePiece> m = Naval.of(loc, pw);
    return Naval.ships(m) == 0 ? 0 : Naval.dice(m);
  }

  /** Dice the power could bring into a sea zone with one Naval Move: those there and those next to it (16.1). */
  static int reachDice(String pw, String zone) {
    int n = ownDice(pw, zone);
    for (String a : Naval.adjacent(zone)) n += ownDice(pw, a);
    return n;
  }

  /** Sea zones from a location to a sea zone, each next to the last (16.1), through zones free of a stronger enemy;
   *  empty when the location is the zone, null when there is no way within 4. */
  static List<String> seaPath(String pw, String from, String zone) {
    if (from.equals(zone)) return List.of();
    final Map<String, String> prev = new java.util.HashMap<>();
    final java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(List.of(from));
    final Map<String, Integer> d = new java.util.HashMap<>(Map.of(from, 0));
    while (!q.isEmpty()) {
      final String n = q.poll();
      if (d.get(n) >= 4) continue;
      for (String m : Naval.adjacent(n)) {
        if (!Data.SEAS.containsKey(m) || d.containsKey(m)) continue;
        d.put(m, d.get(n) + 1);
        prev.put(m, n);
        if (m.equals(zone)) {
          final java.util.LinkedList<String> out = new java.util.LinkedList<>();
          for (String x = m; !x.equals(from); x = prev.get(x)) out.addFirst(x);
          return out;
        }
        q.add(m);
      }
    }
    return null;
  }

  /** The fortified ports the power campaigns for by sea: its open targets, and any enemy port it stands outside. */
  static List<Data.Space> seaTargets(String pw) {
    final List<Data.Space> out = new ArrayList<>();
    final List<String> open = openTargets(pw);
    for (Data.Space s : Data.SPACES.values()) {
      if (s.seas.isEmpty() || !s.fortified()) continue;
      final String c = Engine.control(s);
      if (c == null || c.isEmpty() || c.equals(pw) || !Land.atWar(pw, c)) continue;
      if (open.contains(s.name) || Land.units(Land.army(s, pw, false)) > 0) out.add(s);
    }
    return out;
  }

  // ---- sea routes by cost and risk (Mark, 2026-12-16: "decide on whether a 1 2 or 3 sea zone crossing is effective,
  // and optimise risk and cost"; "do also weigh intercept risks and impacts")

  /** The chance of an interception with this battle rating: two dice plus the rating, 9 or more (13.2, 16.1 step 4). */
  static double pIntercept(int rating) {
    final int need = 9 - rating;                                    // on two dice
    if (need <= 2) return 1;
    int ways = 0;
    for (int a = 1; a <= 6; a++) for (int b = 1; b <= 6; b++) if (a + b >= need) ways++;
    return ways / 36.0;
  }

  /** Enemy naval units in a location, as combat dice with no port bonus, and their best naval leader's rating. */
  private static int[] enemyFleet(String pw, String loc) {
    final List<VASSAL.counters.GamePiece> e = new ArrayList<>();
    for (VASSAL.counters.GamePiece g : Naval.at(loc)) if ((Naval.isNaval(g) || Naval.isNavalLeader(g)) && Land.atWar(pw, Naval.owner(g))) e.add(g);
    return Naval.ships(e) == 0 ? new int[] {0, 0} : new int[] {Naval.dice(e), Naval.bestLeader(e)};
  }

  /** The strongest enemy fleet that could sail or intercept into the sea zone: in a location next to it (16.1). */
  static int threat(String pw, String zone) {
    int t = 0;
    for (String a : Naval.adjacent(zone)) t = Math.max(t, enemyFleet(pw, a)[0]);
    return t;
  }

  /** Naval units the power leaves to hold a sea zone of a crossing: one where no enemy fleet is near (16.3 asks for
   *  one), otherwise squadrons enough to roll as many dice as the strongest fleet next to the zone (2 dice each, 16.2),
   *  so the one unit left behind is not picked off and the army stranded without its line of communication (12.1). */
  static int holdUnits(String pw, String zone) {
    return Math.max(1, Math.min(4, (threat(pw, zone) + 1) / 2));
  }

  /** What an enemy interception is expected to cost dice moving into a sea zone where no friendly ship stands (16.1
   *  step 4: only such a stack may be intercepted): for each enemy fleet next to the zone, its chance of intercepting
   *  times the dice it would have over the mover (it defends, so ties are its win, 16.2), 6 a die. */
  static double interceptRisk(String pw, String from, String to, int dice) {
    if (!Data.SEAS.containsKey(to) || ownDice(pw, to) > 0) return 0;
    double risk = 0;
    for (String a : Naval.adjacent(to)) {
      if (a.equals(from)) continue;
      final int[] e = enemyFleet(pw, a);
      if (e[0] > 0) risk += pIntercept(e[1]) * Math.max(0, e[0] - dice + 1) * 6;
    }
    return risk;
  }

  /** Every way by sea from a port to a sea zone, 3 zones or fewer, never twice through a zone (16.1). */
  static List<List<String>> seaRoutes(String from, String zone) {
    final List<List<String>> out = new ArrayList<>();
    final Data.Space port = Data.SPACES.get(from);
    if (port == null) return out;
    final java.util.ArrayDeque<List<String>> q = new java.util.ArrayDeque<>();
    for (String z : port.seas) q.add(List.of(z));
    while (!q.isEmpty()) {
      final List<String> path = q.poll();
      final String last = path.get(path.size() - 1);
      if (last.equals(zone)) { out.add(path); continue; }
      if (path.size() >= 3) continue;
      for (String n : Data.SEA_ADJ.getOrDefault(last, Set.of())) {
        if (path.contains(n)) continue;
        final List<String> next = new ArrayList<>(path);
        next.add(n);
        q.add(next);
      }
    }
    return out;
  }

  /** What a crossing by this route costs the power: a CP for each sea zone and the landing (16.3), and a naval unit
   *  for each unit a zone takes to hold (holdUnits); -1 when a zone holds enemy ships it can't sail a transport
   *  through (it would have to beat them first), or it has too few naval units for the whole route. */
  static int routeCost(String pw, List<String> path, int ships) {
    int hold = 0;
    for (String z : path) {
      if (enemyFleet(pw, z)[0] > 0) return -1;
      hold += holdUnits(pw, z);
    }
    if (path.size() > 1 && ships < hold || path.size() == 1 && ships > 0 && ships < hold) return -1;
    return 2 * (path.size() + 1) + hold;
  }

  /** Naval units of the power on the map. */
  static int fleet(String pw) {
    int ships = 0;
    for (VASSAL.counters.GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) if (Naval.isNaval(g) && pw.equals(Naval.owner(g)) && !Naval.where(g).isEmpty()) ships++;
    return ships;
  }

  /** The port an army of the power would sail from for the target and the sea zones it would cross (16.3): the
   *  cheapest crossing of 3 sea zones or fewer (routeCost: CP and the ships each zone takes to hold, so a longer way
   *  round a waiting enemy fleet can beat the short one) from a port it controls holding 3 units or more, for a
   *  target no army of its own stands within 4 land steps of; null when the target is reached by land, no army is in
   *  such a port or every route is closed. minUnits 0: the supply line of an army already outside the target (12.1). */
  static String[] crossing(String pw, Data.Space target) { return crossing(pw, target, 3); }

  static String[] crossing(String pw, Data.Space target, int minUnits) {
    final List<String> t = List.of(target.name);
    String[] best = null;
    int bestCost = 0;
    if (minUnits > 0) for (Data.Space s : Data.SPACES.values()) {
      if (s == target || unitsAt(pw, s) < 2) continue;
      if (steps(s.name, t) <= 4) return null;
    }
    final int ships = fleet(pw);
    for (Data.Space s : Data.SPACES.values()) {
      if (s == target || s.seas.isEmpty() || !pw.equals(Engine.control(s)) || unitsAt(pw, s) < minUnits || Land.besieged(s.name, pw)) continue;
      if (!Land.loc(pw, s)) continue;                                  // the siege after the landing needs it (12.1, 15.1)
      for (String z : target.seas) {
        for (List<String> path : seaRoutes(s.name, z)) {
          final int cost = routeCost(pw, path, ships);
          if (cost < 0) continue;
          if (best == null || cost < bestCost) { best = new String[] {s.name, String.join(",", path)}; bestCost = cost; }
        }
      }
    }
    return best;
  }

  /** The sea zones the power wants its ships in now, each with its weight. A fleet in such a zone leaves one naval
   *  unit there when it moves on, so two wants never pull one fleet to and fro (seeded games: the Ottoman squadrons
   *  went Ionian Sea, Adriatic Sea and back all turn):
   *  - a blockade (15.1): it stands outside an enemy port whose squadrons in port stop the assault, so it needs more
   *    squadrons than those in the sea zones next to the port (weight 10; 11 once it has them);
   *  - a crossing (16.3): each sea zone between its army's port and a target that it can't reach by land (8);
   *  - a fight it should win (16.2): enemy ships at sea next to its ports or its siege, corsairs above all, when it
   *    can bring 2 dice more than they roll (6 to 9). */
  static Map<String, Integer> seaNeeds(String pw) {
    final Map<String, Integer> out = new java.util.LinkedHashMap<>();
    for (Data.Space s : seaTargets(pw)) {
      final String ctl = Engine.control(s);
      final boolean outside = Land.units(Land.army(s, pw, false)) > 0;
      if (outside && Land.squadrons(ctl, s, true) > 0) {
        String z = s.seas.iterator().next();
        for (String x : s.seas) if (ownDice(pw, x) > ownDice(pw, z)) z = x;   // join the squadrons already there
        out.merge(z, Land.squadrons(pw, s, false) <= Land.squadrons(ctl, s, true) ? 10 : 11, Math::max);
      }
      String[] c = crossing(pw, s);
      // landed with no way back by land: the sea zones stay held, or the assault has no line of communication (12.1, 15.1)
      if (c == null && outside && !Land.loc(pw, s)) c = crossing(pw, s, 0);
      if (c != null) for (String z : c[1].split(",")) out.merge(z, 8, Math::max);
    }
    for (String z : Data.SEAS.keySet()) {
      final int e = enemyDice(pw, z);
      if (e == 0) continue;
      boolean matters = false, corsairs = false;
      for (String a : Naval.adjacent(z)) {
        final Data.Space port = Data.SPACES.get(a);
        if (port == null) continue;
        if (pw.equals(Engine.control(port)) || Land.units(Land.army(port, pw, false)) > 0) matters = true;
      }
      for (VASSAL.counters.GamePiece g : Naval.at(z)) if ("Ottoman corsair".equals(Engine.name(g))) corsairs = true;
      if (matters && reachDice(pw, z) >= e + 2) out.merge(z, corsairs ? 9 : 6, Math::max);
      else out.remove(z);                                              // never into a fleet it would not beat
    }
    return out;
  }

  /** A naval unit move a bot declares (16.1): the whole stack into a sea zone it wants ships in or a step nearer
   *  one; never into enemy ships it would not beat, and never out of a zone it wants to hold. 16 or more is worth
   *  declaring ("make the declared moves" is 15). */
  static double fleetAdd(String pw, String from, String to, String power, int n) {
    if (!pw.equals(power)) return 2;
    final Map<String, Integer> needs = seaNeeds(pw);
    if (needs.isEmpty()) return 2;
    // a zone it wants keeps the naval units that hold it (holdUnits: one, or a match for the enemy fleet next to it);
    // the rest may go on to the next zone of a crossing (16.3 step 2). From anywhere else the whole stack moves
    final boolean hold = needs.containsKey(from);
    if (hold ? n < 1 || n != Naval.free(from, power) - holdUnits(pw, from) || ownDice(pw, from) == 0 || enemyDice(pw, from) > 0 || needs.get(from) >= 10
             : n < Naval.free(from, power)) return hold ? 1 : 2;
    if (enemyDice(pw, to) > 0 && !needs.containsKey(to)) return 1;
    if (hold && !(needs.containsKey(to) && needs.get(to) == 8 && ownDice(pw, to) == 0 && enemyDice(pw, to) == 0)) return 1;
    // an enemy fleet next to the zone may intercept a stack that arrives where no friendly ship stands (16.1 step 4)
    final int all = Naval.ships(Naval.of(from, pw));
    final double risk = interceptRisk(pw, from, to, all == 0 ? 0 : ownDice(pw, from) * n / all);
    if (needs.containsKey(to) && (ownDice(pw, to) == 0 || enemyDice(pw, to) > 0 || needs.get(to) == 10)) return Math.max(1, 24 + needs.get(to) + Math.min(n, 4) - risk);
    if (!Data.SEAS.containsKey(to)) return 2;                                // a port leads nowhere new
    double best = 2;
    for (Map.Entry<String, Integer> e : needs.entrySet()) {
      if (e.getValue() == 11 || ownDice(pw, e.getKey()) > 0 && enemyDice(pw, e.getKey()) == 0 && e.getValue() != 10) continue;
      final List<String> a = seaPath(pw, from, e.getKey()), b = seaPath(pw, to, e.getKey());
      if (a != null && b != null && b.size() < a.size()) best = Math.max(best, 18 + e.getValue() / 2.0 + Math.min(n, 4) - risk);
    }
    return best;
  }

  /** Whether a Naval Move action (1 CP) has a move worth declaring for the power. */
  static boolean fleetUseful(String pw) {
    if (seaNeeds(pw).isEmpty()) return false;
    final Set<String> locs = new java.util.LinkedHashSet<>();
    for (VASSAL.counters.GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) if (Naval.isNaval(g) && pw.equals(Naval.owner(g))) locs.add(Naval.where(g));
    for (String from : locs) {
      if (from.isEmpty()) continue;
      final int all = Naval.ships(Naval.of(from, pw));
      for (String to : Naval.adjacent(from)) {
        for (int n = all; n >= 1; n--) {
          if (!Naval.moveBlock(pw, from, to, n, pw).isEmpty()) continue;
          if (fleetAdd(pw, from, to, pw, n) >= 16) return true;
        }
      }
    }
    return false;
  }

  /** Naval transport (16.3) for a bot: only where walking is no answer (the land way is longer than the CP spent, or
   *  there is none), into an enemy's space it can take or besiege, or home to a capital in danger. A lost field battle
   *  on landing eliminates every unit carried (16.3 step 4), so it lands on enemy units only with 3 more. */
  static double transport(String pw, String fromName, String seas, String toName, String ids) {
    final Data.Space from = Data.SPACES.get(fromName), to = Data.SPACES.get(toName);
    if (from == null || to == null) return 3;
    final List<VASSAL.counters.GamePiece> f = Land.byIds(ids);
    final String mover = f.isEmpty() ? pw : Land.owner(f.get(0));
    final int cost = seas.split(",").length + 1, ours = Land.units(f);
    if (steps(fromName, List.of(toName)) <= cost + 1) return 3;
    int enemy = 0;
    for (String o : Land.powersIn(to, null)) if (Land.atWar(mover, o)) enemy += Land.units(Land.army(to, o, null));
    final String ctl = Engine.control(to);
    final boolean short_ = guardShort(mover, from, unitsAt(mover, from) - ours);
    final double landing = landingRisk(mover, to, ours, enemy);
    if (ctl != null && !ctl.isEmpty() && Land.atWar(mover, ctl)) {
      if (ours < enemy + 3 || short_) return 3;
      if (!Land.loc(mover, from)) return 3;   // no line of communication after landing: no assault, no control (12.1)
      return Math.max(3, (to.fortified() ? 32 : 30) + (openTargets(mover).contains(toName) ? 12 : to.key() ? 6 : 0) - (cost - 2) - landing);
    }
    if (enemy > 0) return 3;
    return capitalInDanger(mover, to) && !short_ ? Math.max(3, 34 - cost - landing) : 3;
  }

  /** What an interception on landing is expected to cost (16.3 step 3: the move into the port is a Move action, so
   *  enemy stacks next to it may intercept, 13.2; step 4: a lost field battle there eliminates every unit carried and
   *  captures the leaders). The chance that any enemy army next to the port intercepts (its best battle rating, +1
   *  for Ottoman cavalry), times 30 when the biggest of them with the units already there would match the landing
   *  force, 10 when it would come within 2. */
  static double landingRisk(String mover, Data.Space to, int ours, int there) {
    double none = 1;
    int worst = 0;
    for (String n : to.adjacent) {
      if (to.passes.contains(n)) continue;                           // never across a pass (13.2)
      final Data.Space s = Data.SPACES.get(n);
      for (String o : Land.ORDER) {
        if (!Land.atWar(o, mover) || Land.besieged(n, o)) continue;
        final List<VASSAL.counters.GamePiece> a = Land.army(s, o, false);
        if (Land.units(a) == 0) continue;
        none *= 1 - pIntercept(Land.bestBattle(a) + ("Ottoman".equals(o) && Land.cavalry(a) ? 1 : 0));
        worst = Math.max(worst, Land.units(a));
      }
    }
    if (worst == 0) return 0;
    return (1 - none) * (ours <= there + worst ? 30 : ours <= there + worst + 2 ? 10 : 0);
  }

  /** What an interception is expected to cost a land move (13.2; Mark, 2026-12-16: "crack on with land too"). Each
   *  enemy stack next to the destination may try: two dice plus its best battle rating, +1 for Ottoman cavalry with
   *  it, -1 against a formation with Ottoman cavalry, 9 or more. Never into a friendly fortified space not under
   *  siege, never across a pass, never by a besieged stack, never where units of a power not its ally already stand.
   *  Once one power succeeds no other may try, so the worst case is the most units one power can bring. The
   *  interceptors count as there before the formation arrives and may not avoid battle (step 5), and the bot fights
   *  only with 2 units more (Bot.move): the chance that any stack succeeds, times 24 when the enemy would then match
   *  the formation, 10 when it would come within 2 units, nothing when the formation still has its margin. */
  static double moveRisk(String mover, Data.Space from, Data.Space to, List<VASSAL.counters.GamePiece> f) {
    if (to == null || to.fortified() && Land.friendly(mover, to) && Land.powersIn(to, true).isEmpty()) return 0;
    final int ours = Land.units(f);
    int there = 0;
    final Set<String> present = Land.powersIn(to, false);
    present.remove(mover);
    for (String o : present) if (Land.atWar(mover, o)) there += Land.units(Land.army(to, o, false));
    final String ctl = Engine.control(to);
    double none = 1;
    int worst = 0;
    for (String o : Land.ORDER) {
      if (!Land.atWar(o, mover)) continue;
      if (!present.isEmpty() && !present.stream().allMatch(x -> Land.allied(o, x))) continue;
      if (ctl != null && !Land.allied(o, ctl) && !Land.atWar(o, ctl) && !"Independent".equals(ctl)) continue;
      int units = 0;
      for (String n : to.adjacent) {
        if (to.passes.contains(n) || Land.besieged(n, o)) continue;
        final Data.Space s = Data.SPACES.get(n);
        final List<VASSAL.counters.GamePiece> a = new ArrayList<>(Land.army(s, o, false));
        if (Land.units(a) == 0) continue;
        final int mod = Land.bestBattle(a) + ("Ottoman".equals(o) && Land.cavalry(a) ? 1 : 0) - (!"Ottoman".equals(o) && Land.cavalry(f) ? 1 : 0);
        none *= 1 - pIntercept(mod);
        units += Land.units(a);
      }
      worst = Math.max(worst, units);
    }
    if (worst == 0) return 0;
    return (1 - none) * (ours <= there + worst ? 24 : ours < there + worst + 2 ? 10 : 0);
  }

  /** Building a squadron in the port (17.2, 2 CP): when a blockade or a crossing wants ships the power can't bring
   *  (40 or 34: it opens an assault or a landing), or against piracy (16.4 step 2: each squadron of the targeted power next to the zone rolls a die
   *  against the corsairs, at war with the Ottoman or not; strategy notes: "a strong navy against piracy"), 2 a zone at most (30, 25: above a regular away from the front, 22).
   *  Otherwise 8, as before. Nearer the zone is better. */
  static double squadron(String pw, String where) {
    final Data.Space s = Data.SPACES.get(where.contains("~") ? where.split("~")[0] : where);
    if (s == null || s.seas.isEmpty()) return 8;
    double best = 8;
    for (Map.Entry<String, Integer> e : seaNeeds(pw).entrySet()) {
      final String z = e.getKey();
      if (e.getValue() < 8 || e.getValue() == 11 || e.getValue() == 8 && ownDice(pw, z) > 0) continue;
      // ships that can come: none within 2 moves of the zone, or too few squadrons for the blockade
      boolean near = false;
      for (VASSAL.counters.GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
        if (!Naval.isNaval(g) || !pw.equals(Naval.owner(g)) || Naval.where(g).isEmpty()) continue;
        final List<String> p = seaPath(pw, Naval.where(g), z);
        if (p != null && p.size() <= 2 && ownDice(pw, z) == 0) near = true;
      }
      if (near && e.getValue() != 10) continue;
      final List<String> p = seaPath(pw, s.name, z);
      if (p == null) continue;
      best = Math.max(best, (e.getValue() == 10 ? 40 : 34) + 3 - p.size());
    }
    if (!"Ottoman".equals(pw) && Rulers.barbary()) {
      for (String z : s.seas) {
        if (!Piracy.targets(z).contains(pw) || gather(z) == 0) continue;
        int have = 0;
        for (String a : Naval.adjacent(z)) for (VASSAL.counters.GamePiece g : Naval.of(a, pw)) if (Engine.name(g).endsWith(" squadron")) have++;
        for (VASSAL.counters.GamePiece g : Naval.of(z, pw)) if (Engine.name(g).endsWith(" squadron")) have++;
        if (have < 2) best = Math.max(best, have == 0 ? 30 : 25);
      }
    }
    return best;
  }

  /** A naval interception (16.1 step 4) or avoiding battle at sea, by the dice: intercept or stay with as many dice
   *  as the enemy rolls, otherwise let it pass or slip away. */
  static double navalAnswer(String who, String what, String from, String to) {
    switch (what) {
      case "try": return ownDice(who, from) >= enemyDice(who, to) && ownDice(who, from) > 0 ? 12 : 3;
      case "none": return 8;
      default: return 5;
    }
  }

  // ------------------------------------------------------------------ Response cards (6.1)

  /** Whether the power is set against the other: at war, or the other is the runaway VP leader. */
  static boolean against(String pw, String other) {
    return !pw.equals(other) && (Land.atWar(pw, other) || (other.equals(leader()) && grudge(pw, other) >= 0 && Engine.turn() >= 3));
  }

  /** Whether the space is the power's, its ally's, or holds its units. */
  static boolean ours(String pw, Data.Space s) {
    if (s == null) return false;
    final String c = Engine.control(s);
    return pw.equals(c) || (c != null && !c.isEmpty() && Land.allied(pw, c)) || unitsAt(pw, s) > 0;
  }

  /** Playing a Response card against the announced action (Response.window): Foul Weather or Gout against an enemy's
   *  assault on the power's space or a move onto its ground or towards one of its keys; The Wartburg against a strong
   *  Papal event. "Let it go on" is worth 10, so 11 or more plays the card. */
  static double respondScore(String pw, String card) {
    final String[] w = Response.window();
    if (w == null || "pass".equals(card)) return 10;
    final String act = w[1];
    final String[] a = w[2].split("~", -1);
    switch (w[0]) {
      case "event": {
        final java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)").matcher(a[0]);
        final int n = m.find() ? Integer.parseInt(m.group(1)) : 0;
        return Bot.eventValue(act, n) >= 50 ? 16 : 4;
      }
      case "hre": return against(pw, "Hapsburg") ? 13 : 4;
      case "bull": return 16;
      case "rebels": return pw.equals(Engine.control(Data.SPACES.get(a[0]))) ? 14 : 4;   // mercenaries before the rebels' dice
      case "piracy": {   // Foul Weather against piracy on a zone where we hold a port (card 31)
        final String[] z = a.length > 1 ? a[1].split(">", -1) : new String[] {""};
        return z.length > 1 && pw.equals(z[1]) ? 14 : 4;
      }   // Thomas Cromwell keeps Cranmer on the map
      case "assault": return against(pw, act) && ours(pw, Data.SPACES.get(a.length > 1 ? a[1] : "")) ? 16 : 4;
      case "move": case "transport": {
        if (!against(pw, act)) return 4;
        final Data.Space to = Data.SPACES.get("move".equals(w[0]) ? a[1] : a.length > 2 ? a[2] : "");
        if (to == null) return 4;
        if (ours(pw, to)) return 15;
        for (String n : to.adjacent) {                                 // next to one of its keys
          final Data.Space k = Data.SPACES.get(n);
          if (k != null && k.key() && pw.equals(Engine.control(k))) return 12;
        }
        return 4;
      }
      default: return 4;
    }
  }

  // ------------------------------------------------------------------ deals (9.1)

  /** What a space is worth to hold. */
  private static int spaceValue(String name) {
    final Data.Space s = Data.SPACES.get(name);
    if (s == null) return 1;
    return s.key() ? 6 : "electorate".equals(s.type) ? 4 : s.home.isEmpty() ? 1 : 2;
  }

  /** What one deal item is worth to the power, between a and b (the power is one of them). */
  static int itemValue(String pw, String a, String b, String it) {
    final String other = pw.equals(a) ? b : a;
    final String[] f = it.split(":");
    switch (f[0]) {
      case "peace": return (lost(pw, other) - lost(other, pw)) * 2 + (majorWars(pw) >= 2 ? 3 : -1) - (losing(pw, other) ? 0 : grudge(pw, other) / 2 + (other.equals(leader()) ? 3 : 0));
      case "ally": return grudge(pw, other) >= 3 ? -grudge(pw, other) : other.equals(leader()) ? -3 : allies(pw, other) ? 4 : -1;
      case "yield": return (f[2].equals(pw) ? -1 : 1) * spaceValue(f[1]);
      case "cards": return (f[2].equals(pw) ? -2 - grudge(pw, other) / 2 : 2) * Integer.parseInt(f[1]);
      case "mercs": return (f[3].equals(pw) ? -1 - grudge(pw, other) / 2 : 1) * Integer.parseInt(f[1]);
      case "loan": return f[3].equals(pw) ? -1 - grudge(pw, other) : 1;
      case "rescind": return "Papacy".equals(pw) ? -2 : 5;
      case "divorce": return "England".equals(pw) ? 6 : "Papacy".equals(pw) ? -1 : 0;
      case "leader": return 3;
      default: return 0;
    }
  }

  static int value(String pw, String a, String b, List<String> items) {
    int v = 0;
    for (String it : items) if (!it.isEmpty()) v += itemValue(pw, a, b, it);
    return v;
  }

  /** The deal announced by the proposer, to this power: what it is worth to it (confirm when 0 or more). */
  static int dealFor(String pw, String proposer) {
    for (String[] e : Deals.announced()) {
      if (!e[0].equals(proposer) || !e[1].equals(pw)) continue;
      final List<String> items = Arrays.asList(e[2].split(","));
      return Deals.check(proposer, pw, items).isEmpty() ? value(pw, proposer, pw, items) : -1;
    }
    return -1;
  }

  /** What a bot offers on its own: these first; cards only as a sweetener (a space or a loan never, yet). */
  private static final Set<String> OFFERS = Set.of("peace", "ally", "divorce", "rescind");

  /** Partners each power has offered a deal this turn: one offer to each partner a turn. */
  private static final java.util.Map<String, Set<String>> offered = new java.util.HashMap<>();

  private static Set<String> offeredNow(String pw) {
    return offered.computeIfAbsent(Engine.turn() + "|" + pw, k -> new java.util.HashSet<>());
  }

  /** Adding this item to the draft with that partner: worth it when the bot gains, or when it buys the partner's yes. */
  static double draftScore(String pw, String partner, String it) {
    // a deal agreed in talks with a person (Talks): exactly that deal, before any other with that partner
    final List<String> agreed = it == null ? null : Talks.toAnnounce(pw, partner);
    if (agreed != null) {
      // once announced, set aside, or no longer legal (9.1: e.g. an alliance confirmed since makes a term void), the
      // agreed deal is not drafted again: drafting it and setting it aside looped for ever (Claude trial, seed 1, Turn 6)
      if (agreedDead(pw, partner, agreed)) return -5;
      if (!Deals.draftPartner().isEmpty() && !partner.equals(Deals.draftPartner())) return -5;
      return agreed.contains(it) && !(partner.equals(Deals.draftPartner()) && Deals.draft().contains(it)) ? 30 : -5;
    }
    if (it == null || offeredNow(pw).contains(partner)) return -5;
    final String kind = it.split(":")[0];
    if (!OFFERS.contains(kind) && !"cards".equals(kind)) return -5;
    final List<String> cur = partner.equals(Deals.draftPartner()) ? Deals.draft() : new ArrayList<>();
    if (!Deals.draftPartner().isEmpty() && !partner.equals(Deals.draftPartner())) return -5;
    final List<String> next = new ArrayList<>(cur);
    next.add(it);
    if (!Deals.check(pw, partner, next).isEmpty()) return -5;                    // a deal the rules would refuse (9.1)
    final int selfNow = value(pw, pw, partner, cur), selfNext = value(pw, pw, partner, next);
    final int theirNow = value(partner, pw, partner, cur), theirNext = value(partner, pw, partner, next);
    if (OFFERS.contains(kind)) {
      if (selfNext > selfNow && theirNext >= 0) return 20;                       // good for us, and they should say yes
      if (selfNext > selfNow && cur.isEmpty() && selfNext >= 4) return 16;          // worth a sweetener after
      return -5;
    }
    if (theirNow < 0 && theirNext > theirNow && selfNext > 0 && !it.endsWith(":" + partner)) return 18;   // a sweetener from us
    return -5;
  }

  /** The deal agreed in talks can't or needn't be drafted now: already announced to that partner, already set aside or
   *  announced this turn, or the rules refuse it as it stands (9.1). */
  static boolean agreedDead(String pw, String partner, List<String> agreed) {
    if (offeredNow(pw).contains(partner)) return true;
    for (String[] e : Deals.announced()) if (e.length > 1 && pw.equals(e[0]) && partner.equals(e[1])) return true;
    return !Deals.check(pw, partner, agreed).isEmpty();
  }

  /** Announcing the draft: when it is good for the bot and the partner should take it (then no other offer to it this turn). */
  static double proposeScore(String pw) {
    final String b = Deals.draftPartner();
    if (b.isEmpty()) return -5;
    final List<String> d = Deals.draft();
    final List<String> agreed = Talks.toAnnounce(pw, b);
    if (agreed != null) return new java.util.HashSet<>(agreed).equals(new java.util.HashSet<>(d)) && Deals.check(pw, b, d).isEmpty() ? 40 : -5;
    return value(pw, pw, b, d) > 0 && value(b, pw, b, d) >= 0 && Deals.check(pw, b, d).isEmpty() ? 25 : -5;
  }

  /** The bot announced a deal to this partner (Bot, after the act): no other offer to it this turn. */
  static void offeredTo(String pw, String partner) { offeredNow(pw).add(partner); }

  /** Setting a draft aside: when it can't be announced. */
  static double clearScore(String pw) { return Deals.draftPartner().isEmpty() || proposeScore0(pw) > 0 ? -5 : 15; }

  private static double proposeScore0(String pw) {
    final String b = Deals.draftPartner();
    final List<String> d = Deals.draft();
    return value(pw, pw, b, d) > 0 && value(b, pw, b, d) >= 0 && Deals.check(pw, b, d).isEmpty() ? 1 : -1;
  }

  // ------------------------------------------------------------------ events (six-power cards, as card text says)

  // ------------------------------------------------------------------ event targets (Fable review 2026-12-16, B1 to B4)

  /** The major power a space's controller answers to: the power itself, or an active minor's ally (22.3); "" if none. */
  static String master(Data.Space s) {
    final String c = Engine.control(s);
    if (c == null || c.isEmpty()) return "";
    return Data.MAJORS.contains(c) ? c : Minor.ally(c);
  }

  /** Harm done to a space's controller: 1 an enemy at war, 0.25 a neutral or independent, -1 ourselves or an ally. */
  static double harm(String pw, Data.Space s) {
    final String m = master(s);
    return m.isEmpty() ? 0.25 : Bot.foe(pw, m);
  }

  /** Unrest in this space (12.4: its key earns no VP, it gives no line of communication and costs 1 CP to clear): an
   *  enemy's key first, then its other spaces; a neutral's a little; never the bot's own or an ally's. */
  static double unrestValue(String pw, Data.Space s) {
    final double h = harm(pw, s);
    return 6 * h + (h > 0.5 && s.key() ? 3 : 0);
  }

  /** How many of a card's unrest markers would land on powers at war with this one (cards 64, 82, 88). */
  static int unrestOnEnemies(String pw, String kind, int most) {
    int n = 0;
    for (Data.Space s : Events.unrestChoices(kind)) if (harm(pw, s) >= 1) n++;
    return Math.min(n, most);
  }

  /** Halley's Comet (38) on this power: the runaway leader or an enemy at war, never the bot itself or an ally. */
  static double halley(String pw, String what, String target) {
    if (pw.equals(target) || Bot.foe(pw, target) < 0) return -10;
    final boolean worth = target.equals(leader()) || Land.atWar(pw, target);
    return worth ? ("discard".equals(what) ? 9 : 8) : 2;
  }

  /**
   * The bot's choice in an event step that names a space or a power, on the scale of Bot.score's event steps (5 is
   * "no view"; "done" is 5): what a person would weigh. Null: no view, the caller's default stands.
   * Before this every such pick was 5 plus the random tie-break, so France gave Plantations to England, the
   * Janissaries' four regulars went to four spaces away from the army, and unrest fell on friend and foe alike.
   */
  static Double pick(String pw, String[] st, String[] o) {
    final String verb = o.length > 3 ? o[3] : "";
    final boolean all = "all".equals(verb);                       // "All N units in X" (Events.allHere)
    final String a = o.length > (all ? 5 : 4) ? o[all ? 5 : 4] : "";
    final Data.Space sp = Data.SPACES.get(a);
    switch (st[0]) {
      case "unrest":
        return sp == null ? null : 5 + unrestValue(pw, sp);
      // new units go where the army will use them (buildPlace: the front, a leader, a target, a capital short of its
      // guard), and together: a person puts the Janissaries with Suleiman, not one each in four quiet towns
      case "janissaries": case "mercs": case "auld": case "clothunits": case "bourbon":
        return sp == null ? null : 5 + buildPlace(st[1], a) / 2 + (all ? 1 : 0);
      case "jesuit": return sp == null ? null : 5 + jesuitPlace(a) / 2;
      // a marker for "a power": the bot's own (cards 48, 49, 50, 53, 54), else an ally's, else whoever trails
      case "galleons": case "raiders": case "mercator": case "plantations": case "potosi":
        return "power".equals(verb) ? 5 + benefit(pw, a) : null;
      case "governor":   // Colonial Governor helps its power, Native Uprising hurts it (card 111)
        return "power".equals(verb) ? 5 + (o[1].startsWith("Native Uprising") ? -benefit(pw, a) : benefit(pw, a)) : null;
      case "halley": return 5 + halley(pw, verb, a);
      // ---- the Two-Player Diplomatic Deck (Fable review B8; Mark, 2026-12-16)
      // Corsair Raid (203): the Protestant's hits fall on French, Ottoman or Hapsburg squadrons, which cost it nothing;
      // the Papacy gives up a squadron before a card, as for piracy (16.4's example)
      case "corsair": return "squadron".equals(verb) ? ("Protestant".equals(pw) ? 9.0 : 6.0) : "card".equals(verb) ? 4.0 : null;
      // Plague (209): an enemy's units, never the bot's own or an ally's
      case "plague": return "unit".equals(verb) && o.length > 5 ? 5 + 8 * Bot.foe(pw, unitPower(o[5])) : null;
      // Siege of Vienna (218): Hapsburg or Hungarian units; regulars from an enemy, mercenaries from a friend
      case "vienna": return "unit".equals(verb) && o.length > 5 ? 5 + (o[5].endsWith("mercenary") ? -1 : 1) * Bot.foe(pw, "Hapsburg") : null;
      // Shipbuilding (210): both squadrons together; the Protestant builds for a power at war with the Papacy
      case "ships": {
        if ("done".equals(verb)) return 3.0;
        if (!"build".equals(verb) && !"buildall".equals(verb)) return null;
        return 7.0 + ("buildall".equals(verb) ? 1 : 0) + ("Protestant".equals(pw) && Land.atWar(a, "Papacy") ? 4 : 0);
      }
      // Diplomatic Marriage (204): a minor for its own side first, then one taken from the other side
      case "marriage": {
        if ("activate".equals(verb)) return o.length > 5 && pw.equals(o[5]) ? 12.0 : Land.atWar(o.length > 5 ? o[5] : "", "Papacy") == "Protestant".equals(pw) ? 9.0 : 3.0;
        return "deactivate".equals(verb) ? 5 + 5 * Bot.foe(pw, Minor.ally(a).isEmpty() ? a : Minor.ally(a)) : null;
      }
      // Henry Petitions for Divorce (207): granted gives the Papacy a card and a debate where it is strongest; the
      // Protestant's Hapsburg mercenaries go near Rome when the Hapsburgs are at war with the Papacy; the Papacy's
      // Hapsburg regulars go where that army builds, or far from Rome when it is the enemy
      case "henry": return "granted".equals(verb) ? 8.0 : 4.0;
      case "henryzone": return 5 + 16 * debateEdge(pw, a);
      case "henrymercs": return sp == null ? null : 5.0 + (Land.atWar("Hapsburg", "Papacy") ? 1 : -1) * Math.max(0, 6 - steps(a, List.of("Rome")));
      case "henryregs": return sp == null ? null : Land.atWar("Hapsburg", "Papacy") ? 5.0 - Math.max(0, 6 - steps(a, List.of("Rome"))) : 5 + buildPlace("Hapsburg", a) / 2;
      case "mercpay": case "informant": case "akinji":           // the power that suffers: an enemy first
        return "power".equals(verb) ? 5 + 6 * Bot.foe(pw, a) : null;
      case "overture2":                                           // the card given away: to an ally, never to an enemy at war
        return "power".equals(verb) ? 5 - 6 * Bot.foe(pw, a) : null;
      case "prince": return "power".equals(verb) ? (wantsWar(pw, a) ? 14.0 : 2.0) : null;   // 9.6
      case "rebels": return sp == null ? null : 5 + 8 * harm(pw, sp);                       // an enemy's captured key (card 71)
      // Trace Italienne (104): a fortress and a regular for the space's controller, so one of the bot's own, near the front
      case "trace": return sp == null ? null : 5 - 6 * harm(pw, sp) + (harm(pw, sp) < 0 ? buildPlace(pw, a) / 2 : 0);
      // Treachery! (105): the besieger takes the space: the bot's own siege or an ally's, never an enemy's
      case "treachery": return o.length > 5 ? 5 - 8 * Bot.foe(pw, o[5]) : null;
      // a foreign war (cards 92, 93, 110): send the units the front can spare, never a capital's guard
      case "fwunits": {
        final Data.Space from = Data.SPACES.get(o.length > 4 ? o[4] : "");
        if (from == null) return null;
        return 5 - buildPlace(pw, from.name) / 2 - (guardShort(pw, from, unitsAt(pw, from) - 1) ? 8 : 0);
      }
      default: return null;
    }
  }

  /** The major power a unit counter fights for, from its name ("Venice regular" for Venice's ally, 22.3). */
  static String unitPower(String counter) {
    final String p = counter.contains(" ") ? counter.substring(0, counter.lastIndexOf(' ')) : counter;
    final String a = Minor.MINORS.contains(p) ? Minor.ally(p) : "";
    return a.isEmpty() ? p : a;
  }

  /** What a favour to this power is worth to the bot: its own most, an ally's some, an enemy's a loss; a neutral's
   *  less the nearer it is to winning (23). */
  static double benefit(String pw, String to) {
    if (pw.equals(to) || Engine.samePlayer(pw, to)) return 12;
    final double f = Bot.foe(pw, to);
    if (f < 0) return 5;
    if (f >= 1) return -6;
    return -VP.total(to) / 10.0;
  }

  static double sixEvent(String pw, int n) {
    final int turn = Engine.turn();
    final boolean nw = Set.of("Hapsburg", "England", "France").contains(pw);
    switch (n) {
      case 1: return "Ottoman".equals(pw) ? 70 : 0;                                        // Janissaries: about 8 CP of regulars
      case 2: return "Hapsburg".equals(pw) ? 40 : 0;                                       // Holy Roman Emperor: Charles where needed
      // Six Wives as the event (21.3): a marriage roll towards a healthy heir, worth up to 5 VP (strategy notes: start
      // early, from Turn 2); its CP otherwise
      case 3: return "England".equals(pw) && Henry.eventBlock().isEmpty() ? 66 : 0;
      case 4: return "France".equals(pw) && "Francis I".equals(Engine.ruler("France").name) ? 80 : 0;   // Patron of the Arts: chateaux VP
      case 9: return "Ottoman".equals(pw) ? 90 : 0;                                        // Barbary Pirates: piracy opens
      case 42: return "Ottoman".equals(pw) ? 55 : 0;                                       // Roxelana
      case 66: return "Ottoman".equals(pw) ? 55 : 0;                                       // Akinji Raiders
      case 83: return "Ottoman".equals(pw) ? 40 : 0;                                       // John Zapolya
      // New World cards: only when the marker can go to the bot's own power (it went to a rival: review B1)
      case 48: return WorldEvents.galleonPowers().contains(pw) ? 42 : 0;
      case 50: return WorldEvents.mercatorPowers().contains(pw) ? 42 : 0;
      case 53: return WorldEvents.plantationPowers().contains(pw) ? 42 : 0;
      case 54: return WorldEvents.potosiPowers().contains(pw) ? 42 : 0;
      // unrest on an enemy at war (12.4): each marker is worth about a CP and a half to it, as each lost mercenary is
      case 64: { final int u = unrestOnEnemies(pw, "pilgrimage", 5); return u >= 2 ? 20 + 9 * u : 0; }   // Pilgrimage of Grace
      case 88: { final int u = unrestOnEnemies(pw, "peasants", 5); return u >= 3 ? 20 + 9 * u : 0; }     // Peasants' War
      case 82: { final int u = unrestOnEnemies(pw, "janrebel", majorWars("Ottoman") == 0 ? 4 : 2); return u >= 2 ? 20 + 9 * u : 0; }   // Janissaries Rebel
      case 89: return "Ottoman".equals(pw) ? 60 : 0;                                       // Pirate Haven: corsairs and a new base (16.4)
      case 99: return nw ? 40 : 0;                                                         // Cabot: a voyage at no CP (20.2)
      // Ransom: the bot's own captured leader comes home (card 91)
      case 91: for (VASSAL.counters.GamePiece g : Military.captured()) { final Data.Leader l = Data.LEADERS.get(Engine.name(g)); if (l != null && pw.equals(l.power)) return 50; } return 0;
      case 101: return "Hapsburg".equals(pw) ? 50 : 0;                                     // Smallpox
      case 69: case 97: return "France".equals(pw) ? 42 : 0;                               // Auld Alliance, Scots Raid
      case 93: return "France".equals(pw) ? 40 : 0;                                        // Revolt in Ireland
      case 92: case 110: return "Ottoman".equals(pw) ? 0 : Land.atWar(pw, "Ottoman") ? 45 : 20;   // Revolt in Egypt, War in Persia
      case 94: return "France".equals(pw) ? 45 : 0;                                        // Revolt of the Communeros
      case 80: return Set.of("Hapsburg", "England").contains(pw) ? 40 : 0;                 // Gabelle Revolt
      case 113: return "Hapsburg".equals(pw) ? 55 : 0;                                     // Imperial Coronation
      case 114: return Set.of("France", "Ottoman").contains(pw) ? 40 : 0;                  // La Foret's Embassy
      case 115: case 116: return "England".equals(pw) ? 45 : 0;                            // Thomas Cromwell, Rough Wooing
      case 105: return 35;                                                                 // Treachery!
      default: return turn > 0 ? 6 : 6;
    }
  }
}
