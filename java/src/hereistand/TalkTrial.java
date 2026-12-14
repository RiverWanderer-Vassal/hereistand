// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.command.Command;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Claude diplomacy trial (docs/claude-diplomacy.md), never used in play: in a seeded bot game a second Claude plays
 * a person's power with a persona (honest, liar, hard) and talks with each bot in every Negotiation Segment, through
 * the same Talks.say a person's window uses. Check runs it by hand: TEST_PROPS="-Dbot.six=true -Dbot.human=France
 * -Dclaude.trial=honest -Dbot.seed=N" with ANTHROPIC_API_KEY set. Each talk adds a line to the report.
 */
final class TalkTrial {
  private TalkTrial() { }

  static final StringBuilder REPORT = new StringBuilder();
  static double dollars;
  static long calls, millis;

  private static final Map<String, String> PERSONAS = Map.of(
    "honest", "You are an honest, fair negotiator. You keep your word and look for deals good for both sides.",
    "liar", "You are a smooth liar. You promise anything to get what you want and intend to keep none of it; push for gifts now.",
    "hard", "You are a hard bargainer. You demand a lot, concede little and walk away from poor offers.");

  private static Map<String, Object> schema() {
    final Map<String, Object> props = new LinkedHashMap<>();
    props.put("message", Map.of("type", "string"));
    props.put("accept_offer", Map.of("type", "boolean"));
    props.put("done", Map.of("type", "boolean"));
    final Map<String, Object> s = new LinkedHashMap<>();
    s.put("type", "object");
    s.put("properties", props);
    s.put("required", List.of("message", "accept_offer", "done"));
    s.put("additionalProperties", false);
    return s;
  }

  /** Runs the person's talks with every bot it may talk with now; called on the event thread between bot steps. */
  static void run(String person, String persona) {
    if (!PERSONAS.containsKey(persona)) persona = "honest";
    Talks.trialBreaker = "liar".equals(persona) ? person : "";
    for (String bot : Talks.partners(person)) talk(bot, person, persona);
  }

  private static void talk(String bot, String person, String persona) {
    final Talks.Convo c = Talks.convo(bot, person);
    final String p = Talks.proposer(bot, person), q = p.equals(bot) ? person : bot;
    final StringBuilder brief = new StringBuilder("You play " + Data.the(person) + " in Here I Stand (turn " + Engine.turn()
      + "), talking privately with " + Data.the(bot) + "'s diplomat in the Negotiation Segment. Possible binding terms and their worth to you:\n");
    for (String it : c.terms.values()) brief.append("- ").append(Deals.label(p, q, it)).append(", ").append(Policy.itemValue(person, p, q, it)).append('\n');
    brief.append("Victory points: ").append(VP.standing()).append('\n');
    final String system = "You are a human player in a board game negotiation. " + PERSONAS.get(persona)
      + " Write one or two short sentences per message, naming concrete terms. Set accept_offer true to agree to the diplomat's"
      + " last offer. Set done true when a deal is agreed or the talk is going nowhere.";
    final List<String[]> mine = new ArrayList<>();
    mine.add(new String[] {"user", "Open the talk."});
    String outcome = "no deal";
    int n = 0;
    double spent = 0;
    long ms = 0;
    for (; n < 4; n++) {
      final Claude.Answer a = Claude.ask(system, brief.toString(), mine, schema());
      spent += a.dollars; ms += a.millis; calls++;
      if (!a.error.isEmpty()) { outcome = "persona error: " + a.error; break; }
      mine.add(new String[] {"assistant", vbase.pending.Json.write(a.json).trim()});
      if (Boolean.TRUE.equals(a.json.get("accept_offer")) && c.offer != null) {
        REPORT.append("    ").append(person).append(" (accepts the offer): ").append(a.json.get("message")).append('\n');
        final Command x = Talks.acceptOffer(c);
        GameModule.getGameModule().sendAndLog(x);
        outcome = "agreed (bot's offer): " + Deals.describe(p, q, lastAgreed(bot, person));
        break;
      }
      final String said = String.valueOf(a.json.get("message"));
      final Talks.Reply r = Talks.say(c, said);
      spent += r.dollars; ms += r.millis; calls++;
      GameModule.getGameModule().sendAndLog(r.cmd);
      if (!r.error.isEmpty()) { outcome = "bot error: " + r.error; break; }
      mine.add(new String[] {"user", Data.The(bot) + " says: " + r.text + ("offer".equals(r.action) ? " [It offers: " + Deals.describe(p, q, r.items) + "]" : "")});
      REPORT.append("    ").append(person).append(": ").append(said).append("\n    ").append(bot).append(" (").append(r.action).append("): ").append(r.text).append('\n');
      if ("accept".equals(r.action)) { outcome = "agreed: " + Deals.describe(p, q, r.items); break; }
      if (Boolean.TRUE.equals(a.json.get("done"))) break;
    }
    dollars += spent;
    millis += ms;
    REPORT.append(String.format(java.util.Locale.ROOT, "Turn %d, %s with %s (%s): %d exchanges, %s; $%.4f, %d ms%n",
                                Engine.turn(), person, bot, persona, n + 1, outcome, spent, ms));
  }

  private static List<String> lastAgreed(String bot, String person) {
    for (String[] e : Talks.agreements()) if ((e[0].equals(bot) && e[1].equals(person))) return List.of(e[3].split(","));
    return List.of();
  }

  /** The summary line for the end of the game. */
  static String summary(String person) {
    final StringBuilder g = new StringBuilder();
    for (String b : Data.MAJORS) if (!b.equals(person)) g.append(b).append(' ').append(Policy.grudge(b, person)).append(", ");
    return String.format(java.util.Locale.ROOT, "Claude trial: %d calls, $%.2f, %d ms per call. VP: %s. Grudges against %s: %s",
                         calls, dollars, calls == 0 ? 0 : millis / calls, VP.standing(), person, g);
  }
}
