// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
/*
 * Here I Stand module. Game code under the Fan Module Source Licence 1.0; see LICENSE.
 */
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.configure.BooleanConfigurer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.JOptionPane;

/**
 * The coach (Training; Mark, 2026-12-13: "the focus is training"): in the choice window it marks the play the bots
 * would make for you, with a short reason, and lights the spaces it names (green); after each turn a short review:
 * how often you took its pick, where you differed, and the VP. Uses the bots' own scoring (Bot.score, Policy), so
 * its advice is as good as the bots are. This computer only: nothing goes in the game or the log.
 */
final class Coach {
  private Coach() { }

  static final String PREF = "hisCoach";
  private static BooleanConfigurer pref;

  static void install() {
    final GameModule gm = GameModule.getGameModule();
    if (gm == null || pref != null) return;
    pref = new BooleanConfigurer(PREF, "Coach: suggest a play and review each turn (Training)", Boolean.TRUE);
    gm.getPrefs().addOption("Here I Stand", pref);
  }

  static boolean on() { return pref == null || pref.booleanValue(); }

  static void set(boolean v) { if (pref != null) pref.setValue(v); }

  /** The coach's pick among these options for this power: the bots' best, no random tie-break; null if nothing. */
  static String[] pick(String side, List<String[]> opts) {
    String[] best = null;
    double top = -1e9;
    for (String[] o : opts) {
      if (o.length < 3) continue;
      final double s;
      try { s = Bot.score(side, o); }
      catch (RuntimeException e) { continue; }
      if (s > top) { top = s; best = o; }
    }
    return best;
  }

  /** Why the coach picks it, in a few words (the rule or the strategy notes behind the bots' score), or "". */
  static String why(String side, String[] o) {
    final String action = o[2], a1 = o.length > 3 ? o[3] : "", a2 = o.length > 4 ? o[4] : "";
    switch (action) {
      case "event": {
        final Data.Card c = Data.CARDS.get(a1);
        if (c != null && "Mandatory".equals(c.type())) return "A Mandatory Event: play it as its event (6.1).";
        return "Its event is worth more to you now than its CP.";
      }
      case "cp": return "No event in your hand is worth more than these CP now.";
      case "pass": return "Keep a card back for the enemy's moves (Response and Combat cards).";
      case "attempt": return "The best odds of the attempts open to you.";
      case "avoid": case "withdraw": case "fight": return "Your chance of holding in a field battle here is about " + Bot.defenderOdds() + "%.";
      case "retreat": return "inside".equals(a1) ? "Hold the fortress with as many units as fit (14.1)." : "";
      case "loss": return "Lose the cheapest units first.";
      case "dow": return Policy.wantsWar(side, a1) ? a1 + " is a natural enemy you can beat now." : "";
      case "sue": case "peace": return "You are losing this war: cut your losses (9.3).";
      case "deploy": return "none".equals(a1) ? "Keep the army home this spring." : "Towards the war front (10).";
      case "winter": return "done".equals(a1) ? "The rules' choices keep the most units (19.3)." : "";
      case "move": {
        final List<String> t = Policy.openTargets(side);
        final String toward = t.isEmpty() ? "" : t.get(0);
        return toward.isEmpty() ? "" : Policy.towardTarget(side, a1, a2) > 0 ? "Towards " + toward + ", your next target." : "";
      }
      case "spend":
        switch (a1) {
          case "Assault or foreign war": return "The odds favour an assault on " + a2 + " (15.1).";
          case "Build Saint Peter's": return "Sure VP: 1 for every 5 CP (18).";
          case "Publish treatise": case "Translate scripture": case "Burn books": case "Call theological debate":
            return "Where your religious attempts land best.";
          case "Control unfortified space": return "Take an enemy space (12.2).";
          case "Initiate piracy in sea zone": return "Piracy VP and cards for the Ottoman (16.4).";
          case "Conquer": case "Explore": case "Colonize": return "New World VP and cards (20).";
          default:
            return a1.startsWith("Raise") || a1.startsWith("Buy") ? "New units where the army will use them." : "";
        }
      default: return "";
    }
  }

  // ---------------------------------------------------------------- the turn review

  private static final List<String[]> taken = new ArrayList<>();   // turn, power, yours, coach's
  private static String turnSeen = "";

  /** A choice made in the window: what was taken and what the coach picked. */
  static void chose(String side, String[] mine, String[] pick) {
    // the person's own last move, so the coach never advises straight back (Bot.move; Fable review T1)
    if (mine != null && mine.length > 4 && "move".equals(mine[2])) Bot.LAST_MOVE.put(side, mine[3] + ">" + mine[4]);
    if (pick == null || mine == null) return;
    taken.add(new String[] {Engine.prop("Turn"), side, mine[1], pick[1], String.valueOf(mine[2].equals(pick[2]) && mine[1].equals(pick[1]))});
  }

  /** The review of the turn just ended, once, when the next one starts; null when there is nothing to say. */
  static String review() {
    final String now = Engine.prop("Turn");
    if (turnSeen.isEmpty() || now.equals(turnSeen)) { turnSeen = now; return null; }
    final String ended = turnSeen;
    turnSeen = now;
    int n = 0, same = 0;
    final List<String> diff = new ArrayList<>();
    for (String[] t : taken) {
      if (!ended.equals(t[0])) continue;
      n++;
      if ("true".equals(t[4])) same++;
      else if (diff.size() < 3) diff.add(t[1] + ": you chose " + t[2] + "; the coach, " + t[3] + ".");
    }
    taken.removeIf(t -> ended.equals(t[0]));
    final StringBuilder b = new StringBuilder("Turn " + ended + " review (coach)\n");
    if (n > 0) b.append("You took the coach's pick in ").append(same).append(" of ").append(n).append(" choices.\n");
    for (String d : diff) b.append("- ").append(d).append('\n');
    final Map<String, Integer> vp = new LinkedHashMap<>();
    for (String p : Engine.players()) vp.put(p, VP.total(p));
    final String lead = Policy.leader();
    b.append("VP: ");
    final List<String> parts = new ArrayList<>();
    for (Map.Entry<String, Integer> e : vp.entrySet()) parts.add(e.getKey() + " " + e.getValue());
    b.append(String.join(", ", parts)).append(lead == null || lead.isEmpty() ? "." : "; leader " + lead + ".");
    return b.toString();
  }

  /** Shows the review of the turn just ended, if the coach is on and a person plays on this computer. */
  static void maybeReview(String me) {
    final String r = review();
    if (r == null || !on() || me == null || me.isEmpty()) return;
    javax.swing.SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(),
      r, "Here I Stand: coach", JOptionPane.INFORMATION_MESSAGE));
  }
}
