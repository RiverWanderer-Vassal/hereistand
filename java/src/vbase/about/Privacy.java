// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.about;

import java.util.EnumSet;
import java.util.Set;

/**
 * The module's Privacy page (About &gt; Privacy; docs/about.md, "Privacy page"), as Mark settled it for the C&amp;C UE
 * modules on 2026-12-13: short and plain, only the sections for features the module really has, in a fixed order.
 * Every statement must match what the service does (fairplay-service): when a retention period changes there, this
 * text changes in the same release.
 */
public final class Privacy {
  private Privacy() { }

  /** The features a module may have; each brings its own section. */
  public enum Feature {
    /** Fair Play dice rolled on the service (vbase.fair). */
    SECURE_DICE,
    /** Help &gt; Report an issue and feedback: a public GitHub issue through the service. */
    REPORTS,
    /** Test reports and game files sent privately for support. */
    TEST_REPORTS,
    /** Turn-based games on the service, with Discord sign-in and notes (vbase.room). */
    TURN_BASED,
    /** The player's Discord status (vbase.discord). */
    DISCORD_STATUS
  }

  /** Every feature (the standard core module). */
  public static Set<Feature> all() { return EnumSet.allOf(Feature.class); }

  /**
   * The page as HTML (no &lt;html&gt; wrapper), headings and paragraphs only.
   *
   * @param maker who makes and runs the modules ("Mark Benson")
   * @param features the module's features
   * @param updated "Last updated" date, e.g. "13 December 2026"
   */
  public static String html(String maker, Set<Feature> features, String updated) {
    final Set<Feature> f = features == null || features.isEmpty() ? EnumSet.noneOf(Feature.class) : EnumSet.copyOf(features);
    final boolean server = f.contains(Feature.SECURE_DICE) || f.contains(Feature.REPORTS) || f.contains(Feature.TEST_REPORTS)
      || f.contains(Feature.TURN_BASED);
    final StringBuilder b = new StringBuilder();
    p(b, "These modules are made and run by " + esc(maker) + ". They send information only for the features below, and "
      + "anything you choose to send to improve the software. Where something is kept on our server, the section says "
      + "what and for how long.");
    if (f.contains(Feature.SECURE_DICE)) {
      section(b, "Secure dice", "When a game uses secure dice, the dice are rolled on our server so neither player can "
        + "change them. The server keeps each game's rolls, without your name, for 12 months, so the players can check them.");
    }
    if (f.contains(Feature.REPORTS)) {
      section(b, "Reporting a problem or sending feedback", "This opens a public issue on GitHub with what you write, your "
        + "computer's details and the game files and picture the module adds. An email you give stays private and is used "
        + "only to reply to you.");
    }
    if (f.contains(Feature.TEST_REPORTS)) {
      section(b, "Game files sent for support (test reports and help)", "The module can send a game's files privately for "
        + "support: a test report when you choose to send one (the game's logs and your comments), and a game's files when "
        + "you agree to send them to help with a problem. They are used only to find and fix faults in the modules. Any "
        + "issue opened is public, but these files (which hold the players' Vassal names and chat) are kept privately and "
        + "seen only by those fixing the modules. You can turn test reports off in " + vbase.ui.Settings.where() + ".");
    }
    section(b, "How it is used", "Nothing is ever sold. What the modules send or keep is used only to run the features on "
      + "this page, to improve the modules and to help you. What we learn may be shared with players, with no names.");
    if (server) {
      section(b, "Server records", "Our server, on Cloudflare, sees your internet address when the module contacts it. It "
        + "uses it only to stop floods of requests and forgets it within 3 days.");
    }
    final StringBuilder d = new StringBuilder();
    if (f.contains(Feature.TURN_BASED)) {
      d.append("Turn-based games are kept on our server, with the players' names and moves, until 60 days after the last "
        + "move. You sign in with Discord to play them, and the server keeps your Discord name and account number so it "
        + "knows your seats and can send your game notes, and forgets them once you have not used turn-based games for a "
        + "year. Notes come by Discord message, or in a game channel on our Discord server where its members can see the "
        + "players' names, the battle and whose turn it is. The channel closes 48 hours after the game ends.");
    }
    if (f.contains(Feature.DISCORD_STATUS)) {
      if (d.length() > 0) d.append(' ');
      d.append("Your Discord status can also show the game and battle you are playing. The module tells the Discord app on "
        + "your own computer, not our server, and Discord shows it to others unless you hide it in Discord's settings.");
    }
    if (d.length() > 0) {
      String text = d.toString();
      if (!f.contains(Feature.TURN_BASED)) text = text.replace("can also show", "can show");
      section(b, f.contains(Feature.TURN_BASED) ? "Turn-based games and Discord" : "Discord status", text);
    }
    section(b, "Your data", "Questions about information held about you? Ask through Help &gt; Report an issue (choose "
      + "\"Request\"). This is a contact point only, with no promise to remove data: requesters can't be verified, and "
      + "game records are shared between players.");
    b.append("<p><i>Last updated: ").append(esc(updated)).append(".</i></p>");
    return b.toString();
  }

  private static void section(StringBuilder b, String heading, String text) {
    b.append("<h3 style='margin:12px 0 2px 0'>").append(heading).append("</h3>");
    p(b, text);
  }

  private static void p(StringBuilder b, String text) { b.append("<p style='margin:0'>").append(text).append("</p>"); }

  static String esc(String s) {
    return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
