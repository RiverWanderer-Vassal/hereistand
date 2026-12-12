// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

import java.awt.Point;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

/**
 * Debater bonuses (18.2, the counters): the player commits an uncommitted debater of his side for the action under way.
 * One bonus a power a impulse for attempts and translation (18.2 restrictions); a bonus lasts for that one action
 * (global property Bonus, cleared when the next action starts or the impulse ends). Debate bonuses are in Debate.
 */
final class Bonus {
  private Bonus() { }

  static String active() { return Engine.prop("Bonus"); }

  /** Spaces within n of a space, counting every connection (passes too). */
  static boolean within(Data.Space s, String centre, int n) {
    final Data.Space c = Data.SPACES.get(centre);
    if (c == null) return false;
    final java.util.Map<String, Integer> d = new HashMap<>();
    final Deque<Data.Space> q = new ArrayDeque<>();
    d.put(c.name, 0);
    q.add(c);
    while (!q.isEmpty()) {
      final Data.Space x = q.poll();
      if (x == s) return true;
      if (d.get(x.name) >= n) continue;
      for (String a : x.adjacent) {
        if (!d.containsKey(a)) { d.put(a, d.get(x.name) + 1); q.add(Data.SPACES.get(a)); }
      }
    }
    return false;
  }

  /** Where a leader stands, by name (for Contarini: Charles V). */
  static Data.Space where(String piece) {
    for (GamePiece p : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if (piece.equals(Engine.name(p))) {
        final Point pt = p.getPosition();
        for (Data.Space s : Data.SPACES.values()) if (Math.abs(pt.x - s.x) <= 45 && Math.abs(pt.y - s.y) <= 45) return s;
      }
    }
    return null;
  }

  /** Extra dice the active bonus gives an attempt against this space (18.2, the counters). */
  static int dice(Data.Space s, boolean reform) {
    final String b = active();
    if (b.isEmpty()) return 0;
    if (reform) {
      switch (b) {
        case "Bucer": return within(s, "Strasburg", 2) ? 1 : 0;
        case "Oekolampadius": return within(s, "Basel", 2) ? 1 : 0;
        case "Zwingli": return within(s, "Zürich", 2) ? 1 : 0;
        case "Cop": return within(s, "Paris", 2) ? 1 : 0;
        case "Farel": return within(s, "Geneva", 2) ? 1 : 0;
        case "Cranmer": return within(s, "London", 2) ? 1 : 0;
        case "Knox": return "England".equals(s.home) || "Scotland".equals(s.home) ? 1 : 0;
        case "Latimer": return "England".equals(s.home) ? 1 : 0;
        case "Wishart": return "Scotland".equals(s.home) ? 1 : 0;
        default: return 0;
      }
    }
    switch (b) {
      case "Canisius": return within(s, "Regensburg", 2) ? 1 : 0;
      case "Contarini": {
        final Data.Space cv = where("Charles V");
        return cv != null && within(s, cv.name, 2) ? 1 : 0;
      }
      case "Faber": return Data.ELECTORATES.contains(s.name) ? 2 : 0;
      default: return 0;
    }
  }

  /** The debaters this power may commit for a bonus now, with what they would do; empty when none applies. */
  static List<String> offers(String power) {
    final List<String> out = new java.util.ArrayList<>();
    for (GamePiece p : Debate.inGame()) {
      final Data.Debater d = Debate.data(p);
      if (d == null || Debate.committed(p)) continue;
      if (block(power, d.name).isEmpty()) out.add(d.name);
    }
    return out;
  }

  private static final Set<String> ENGLISH_TREATISE = Set.of("Cranmer", "Latimer", "Wishart", "Knox");

  /** Why this debater's bonus can't be used now, or "". */
  static String block(String power, String name) {
    final Data.Debater d = Data.DEBATERS.get(name);
    if (d == null) return "No debater " + name + ".";
    GamePiece piece = null;
    for (GamePiece p : Debate.inGame()) if (name.equals(Debate.who(p))) piece = p;
    if (piece == null) return name + " is not in the game.";
    if (Debate.committed(piece)) return name + " is committed: a committed debater gives no bonus (18.2).";
    if (!active().isEmpty()) return active() + "'s bonus is already in use for this action (18.2).";
    if (d.papal() != "Papacy".equals(power)) return name + " is not a " + power + " debater.";
    if ("England".equals(power) && !ENGLISH_TREATISE.contains(name)) return "England may use only Cranmer, Latimer, Wishart and Knox (18.2).";
    if ("true".equals(Engine.prop("BonusUsed " + side(power)))) return "One debater bonus a power each impulse (18.2).";
    final String[] p = Religion.pending();
    final boolean reform = p != null && "Reformation".equals(p[0]);
    final boolean counter = p != null && "Counter Reformation".equals(p[0]);
    final java.util.Set<String> flags = p == null ? Set.of() : new java.util.HashSet<>(java.util.Arrays.asList(p[3].split(",")));
    final boolean fresh = Religion.targeted().isEmpty();
    switch (name) {
      case "Bucer": case "Oekolampadius": case "Zwingli": case "Cop": case "Farel": case "Cranmer": case "Knox": case "Latimer": case "Wishart":
        return reform ? "" : name + "'s bonus helps Reformation attempts (18.2).";
      case "Canisius": case "Contarini": case "Faber":
        return counter ? "" : name + "'s bonus helps Counter Reformation attempts (18.2).";
      case "Carlstadt":
        return reform && flags.contains("treatise") && fresh && p[1].equals("German") ? "" : "Carlstadt is committed before the first attempt of a German treatise (18.2).";
      case "Calvin":
        return reform && flags.contains("treatise") && fresh && p[1].equals("French") ? "" : "Calvin is committed before the first attempt of a French treatise (18.2).";
      case "Cajetan": case "Caraffa": case "Tetzel":
        return counter && flags.contains("burn") && fresh ? "" : name + " is committed before the first attempt of a Burn Books action (18.2).";
      case "Luther": case "Melanchthon": case "Olivetan": case "Coverdale": case "Tyndale": {
        final String zone = "Olivetan".equals(name) ? "French" : d.zone.equals("English") ? "English" : "German";
        if (!"Action".equals(Engine.phase()) || !"Protestant".equals(Actions.active())) return name + " gives a translation bonus in a Protestant impulse (18.2).";
        if (Engine.intProp("Translated " + zone, 0) == 0) return name + "'s bonus needs CP spent translating in the " + zone + " zone this impulse (18.2).";
        if (!Actions.translatable(zone).isEmpty()) return Actions.translatable(zone);
        return "";
      }
      case "Loyola":
        return "Action".equals(Engine.phase()) && "Papacy".equals(Actions.active()) && "true".equals(Engine.prop("SocietyOfJesus"))
          ? "" : "Loyola's bonus is for the Found Jesuit University action (18.2).";
      default:
        return name + "'s bonus applies in debates or at the Council of Trent; it is applied there (18.2).";
    }
  }

  static String side(String power) { return "Papacy".equals(power) ? "Papacy" : "Protestant".equals(power) ? "Protestant" : power; }

  /** Commits the debater and applies the bonus (act "bonus" debater). The acting power is the one with the attempts
   *  or the impulse. */
  static Command use(String name) {
    final String power = actor();
    if (!Engine.mayAct(power)) return Engine.refuse("You don't play " + Data.the(power) + ".");
    final String err = block(power, name);
    if (!err.isEmpty()) return Engine.refuse(err);
    GamePiece piece = null;
    for (GamePiece p : Debate.inGame()) if (name.equals(Debate.who(p))) piece = p;
    final Data.Debater d = Data.DEBATERS.get(name);
    Command c = Setup.say(power + " commits " + name + " for his bonus: " + d.bonus + " (18.2).");
    c = c.append(Debate.commit(piece));
    c = c.append(Engine.set("BonusUsed " + side(power), "true"));
    final String[] p = Religion.pending();
    switch (name) {
      case "Carlstadt": case "Calvin": case "Cajetan": case "Caraffa": {
        final String[] q = p.clone();
        q[2] = String.valueOf(Integer.parseInt(q[2]) + 1);
        if ("Carlstadt".equals(name)) q[3] = q[3] + ",carlstadt";
        c = c.append(Engine.set("Attempts", String.join("|", q)));
        c = c.append(Setup.say(q[2] + " " + q[0] + " attempts now (18.2)."));
        break;
      }
      case "Tetzel":
        c = c.append(Actions.stPetersFree());
        break;
      case "Luther": case "Melanchthon": case "Olivetan": case "Coverdale": case "Tyndale": {
        final String zone = "Olivetan".equals(name) ? "French" : d.zone.equals("English") ? "English" : "German";
        c = c.append(Actions.translate(zone));
        break;
      }
      default:
        c = c.append(Engine.set("Bonus", name));
    }
    return c;
  }

  /** The power taking the action: the impulse power, or the Protestant/Papacy for attempts outside the Action Phase. */
  static String actor() {
    final String[] p = Religion.pending();
    if (p != null && "Counter Reformation".equals(p[0])) return "Papacy";   // "the Papal power picks a target space" (18.4), whoever played the event (Erasmus...)
    if (!"Action".equals(Engine.phase()) && p != null) return "Reformation".equals(p[0]) ? "Protestant" : "Papacy";
    if (p != null && "Reformation".equals(p[0]) && !List.of("Protestant", "England").contains(Actions.active())) return "Protestant";   // 18.3: the attempting power
    return Actions.active();
  }

  /** Carlstadt: a failed attempt from his treatise leaves the space in unrest (18.2, his counter). */
  static Command carlstadtFail(Data.Space s) {
    final GamePiece u = Religion.clone("Unrest");
    Command c = Setup.say("Carlstadt's treatise fails in " + s.name + ": the space goes into unrest (18.2).");
    if (u != null) c = c.append(Engine.map(Religion.EUROPE).placeOrMerge(u, new Point(s.x, s.y)));
    return c;
  }

  static Command clear() {
    return Engine.set("Bonus", "");
  }

  static Command newImpulse() {
    return Engine.set("Bonus", "").append(Engine.set("BonusUsed Protestant", "")).append(Engine.set("BonusUsed Papacy", ""))
      .append(Engine.set("BonusUsed England", "")).append(Engine.set("Translated German", "0"))
      .append(Engine.set("Translated English", "0")).append(Engine.set("Translated French", "0"));
  }

  static NullCommand none() { return new NullCommand(); }
}
