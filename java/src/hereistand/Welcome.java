// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.AbstractConfigurable;
import VASSAL.build.Buildable;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.build.module.documentation.HelpFile;
import VASSAL.command.Command;

/**
 * Here I Stand's custom component: offers the Scenario Book's set-ups when a new game starts (Setup).
 * build.py adds {@code <hereistand.Welcome/>} to the buildFile only when this code is compiled, so the
 * module also builds and loads as plain VASSAL. Rules for custom code (see CLAUDE.md):
 * standard Java and Vassal's public API only (no sun.*, jdk.internal.*, com.sun.*), nothing Vassal marks
 * deprecated, nothing newer than the moduledata VassalVersion. build.sh checks the first two.
 */
public class Welcome extends AbstractConfigurable implements GameComponent {

  @Override public String[] getAttributeNames() { return new String[0]; }
  @Override public String[] getAttributeDescriptions() { return new String[0]; }
  @Override public Class<?>[] getAttributeTypes() { return new Class<?>[0]; }
  @Override public void setAttribute(String key, Object value) { }
  @Override public String getAttributeValueString(String key) { return null; }
  @Override public Class<?>[] getAllowableConfigureComponents() { return new Class<?>[0]; }
  @Override public HelpFile getHelpFile() { return null; }

  @Override
  public void addTo(Buildable parent) {
    GameModule.getGameModule().getGameState().addGameComponent(this);
    // VASSAL FIX, to be removed (core-rules, "Vassal fixes"): About, Mac Dock icon and name. First: on a Mac the
    // Player may restart itself under the module's name, and then nothing else is set up here.
    if (vbase.vassalfix.VassalFix.install(HisAbout::show)) return;   // the About in the C&C UE format (HisAbout)
    GameReports.install();   // every game logged; Help > Report and the test report (core-rules, "Reporting")
    Guide.install();         // the turn guide in the toolbar (Engine)
    Bot.install();           // the bots, on the computer that switched them on
    Training.install();      // the Training button: play the bots, the coach
    ClaudeSettings.install();   // Tools > Claude diplomacy: the optional Claude talks (Talks)
    TableTalk.install();        // "@France ..." in the chat: Claude bots answer in public (9.1)
    HisDiscord.install();    // Discord status: the Discord app on this computer only, no server
    // sealed choices: the Diet of Worms cards (core-rules, "Sealed choices"; 18.1)
    vbase.sealed.Sealed.start(Worms.HOST);
    if (SERVICES) startServices();
  }

  /**
   * The Fair Play service's features (dice, hidden hands, turn-based rooms, Discord sign-in, the pending-moves badge's
   * server check) are off in this module for now (Mark, 2026-12-13: "I'm removing the cloudflare services from this
   * module for now - the focus is training"). The code stays; true here brings them back.
   */
  static final boolean SERVICES = false;

  private static void startServices() {
    vbase.badge.PendingBadge.start(() -> "hereistand");   // the pending-moves badge (core-rules, "Pending-moves badge")
    // Fair Play dice in games between people on different computers (core-rules, "Fair Play dice")
    vbase.fair.FairPlay.start(new vbase.fair.FairPlay.Host() {
      @Override public String serviceModule() { return "HereIStand"; }
      @Override public String label() { final String s = Engine.prop("Scenario"); return s.isEmpty() ? "Here I Stand" : s; }
      @Override public String prefsTab() { return "Here I Stand"; }
    });
    HisHands.install();      // hidden hands: the Fair Play service holds the Main Deck (core-rules, "Hidden hands")
    // turn-based play through the Fair Play service's rooms (core-rules, "Turn-based play")
    vbase.room.TurnBased.start(new vbase.room.TurnBased.Host() {
      @Override public String serviceModule() { return "HereIStand"; }
      @Override public String awaiting() { return Welcome.awaiting(); }
      @Override public String label() { final String s = Engine.prop("Scenario"); return s.isEmpty() ? "Here I Stand" : s; }
      @Override public java.util.List<String> sides() { return Engine.players(); }
      @Override public String turn() { return String.valueOf(Engine.turn()); }
      @Override public boolean bot() { return !Bot.bots().isEmpty(); }
    });
  }

  /** The power whose decision comes next: the first, from the impulse power on, with a choice on the turn guide;
   *  else the impulse power, or the first power to move the phase on; null once the game is over. */
  static String awaiting() {
    if ("Over".equals(Engine.phase()) || Engine.prop("ScenarioKey").isEmpty()) return null;
    final java.util.List<String> order = new java.util.ArrayList<>(Engine.players());
    final String imp = Engine.prop("Impulse");
    if (order.remove(imp)) order.add(0, imp);
    for (String p : order) if (!Bot.options(p).isEmpty()) return p;
    return order.isEmpty() ? null : order.get(0);
  }

  @Override
  public void removeFrom(Buildable parent) {
    GameModule.getGameModule().getGameState().removeGameComponent(this);
    vmcore.Reports.uninstall();
    Guide.uninstall();
    Bot.uninstall();
    Training.uninstall();
    if (SERVICES) vbase.badge.PendingBadge.stop();
  }

  @Override
  public void setup(boolean gameStarting) {
    Steps.STEPS.clear();      // a new, loaded or closed game: nothing to undo or redo
    if (gameStarting) {
      // a new game: offer the Scenario Book's set-ups once the table is drawn (a loaded game has pieces: no offer)
      if (!java.awt.GraphicsEnvironment.isHeadless() && !Boolean.getBoolean("vmcore.test") && !Boolean.getBoolean("vbase.test")) {
        javax.swing.SwingUtilities.invokeLater(Setup::offer);
      }
    }
  }

  @Override
  public Command getRestoreCommand() { return null; }
}
