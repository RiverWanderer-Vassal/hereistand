// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.build.module.properties.MutableProperty;

/**
 * The player's Discord status (core-rules "Discord status"; vassal-base docs/discord.md): "Here I Stand", the
 * scenario, and the turn with its years as the Turn Track and Scenario Book give them (Turn 1 1517-1523 ... Turn 9
 * 1552-1555). The picture is the asset "hereistand" in the shared "Vassal" Discord application.
 */
final class HisDiscord {
  private HisDiscord() { }

  /** The years of each turn (Scenario Book, the turn summaries). */
  static final String[] YEARS = {"", "1517-1523", "1524-1527", "1528-1531", "1532-1535", "1536-1539", "1540-1543",
                                 "1544-1547", "1548-1551", "1552-1555"};

  static void install() {
    vbase.discord.DiscordStatus.start(new vbase.discord.DiscordStatus.Host() {
      @Override public String name() { return "Here I Stand"; }
      @Override public String asset() { return "hereistand"; }
      @Override public String details() {
        final String s = Engine.prop("Scenario");
        return s.isEmpty() ? name() : name() + ": " + s.replace(" Scenario", "");
      }
      @Override public boolean settingUp() { return "Start".equals(Engine.phase()); }
      @Override public boolean bot() { return !Bot.bots().isEmpty() && Bot.HOST.equals(Engine.prop("BotHost")); }
      @Override public boolean over() { return "Over".equals(Engine.phase()); }
      @Override public String turnBased() { return vbase.room.TurnBased.status(); }
      @Override public String turn() {
        final int t = Engine.turn();
        return "Turn " + t + (t >= 1 && t < YEARS.length ? " (" + YEARS[t] + ")" : "");
      }
    });
    // any change of turn, phase, scenario or bots, here or from another player, refreshes the status
    final GameModule gm = GameModule.getGameModule();
    for (String n : new String[] {"Turn", "Phase", "Scenario", "Bots"}) {
      final MutableProperty p = gm.getMutableProperty(n);
      if (p != null) p.addMutablePropertyChangeListener(e -> vbase.discord.DiscordStatus.changed());
    }
  }
}
