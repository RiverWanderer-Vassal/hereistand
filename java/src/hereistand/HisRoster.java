// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.module.PlayerRoster;

import java.util.ArrayList;
import java.util.List;

/**
 * The player roster: a power a bot plays is taken, so it isn't offered when a player joins or switches sides
 * (Mark, 2026-12-10). To play it yourself, stop its bot first. Sides for one player with two powers (Scenario Book,
 * Games with 3 to 5 players) and the single sides they hold exclude each other.
 */
public class HisRoster extends PlayerRoster {
  @Override
  public List<String> getAvailableSides() {
    final List<String> out = new ArrayList<>(super.getAvailableSides());
    try { out.removeAll(Bot.bots()); }
    catch (RuntimeException e) { /* no game open yet */ }
    // the powers already held, alone or in a combined side, or by a bot
    final java.util.Set<String> held = new java.util.HashSet<>();
    for (PlayerInfo i : getPlayers()) if (i.getSide() != null) held.addAll(Engine.powersOf(i.getSide()));
    try { held.addAll(Bot.bots()); }
    catch (RuntimeException e) { /* no game open yet */ }
    boolean two = false;
    try { two = Engine.twoPlayer(); }
    catch (RuntimeException e) { /* no game open yet */ }
    final boolean twoP = two;
    // the seats of the game's player count only, when the New game window set it (Scenario Book)
    final List<String> seats = new ArrayList<>();
    try { seats.addAll(Setup.seats(Engine.intProp("Players", 0))); }
    catch (RuntimeException e) { /* no game open yet */ }
    if (!seats.isEmpty()) out.removeIf(side -> !seats.contains(side));
    out.removeIf(side -> (twoP && Engine.COMBINED.containsKey(side))
                         || Engine.powersOf(side).stream().anyMatch(held::contains) && !"Solitaire".equals(side));
    return out;
  }

  /** Vassal's side prompt (join, switch) starts from this list and takes away the sides people hold. */
  @Override
  public List<String> getSides() {
    final List<String> out = new ArrayList<>(super.getSides());
    try { out.removeIf(HisRoster::botHeld); }
    catch (RuntimeException e) { /* no game open yet: nothing to take away */ }
    return out;
  }

  /** A side holding a power a bot plays, alone or in a combined side. */
  static boolean botHeld(String side) {
    final List<String> bots = Bot.bots();
    return Engine.powersOf(side).stream().anyMatch(bots::contains);
  }

  /** Switching sides (Mark, 2026-12-11: "I can still switch into a bot side"): Vassal's switch prompt doesn't always
   *  go through getSides, so a side a bot plays is refused here as well. To play it, stop its bot first (Turn menu). */
  @Override
  protected String promptForSide(String newSide) {
    while (true) {
      final String s = super.promptForSide(newSide);
      boolean bot = false;
      try { bot = s != null && botHeld(s); }
      catch (RuntimeException e) { /* no game open yet */ }
      if (!bot) return s;
      javax.swing.JOptionPane.showMessageDialog(VASSAL.build.GameModule.getGameModule().getPlayerWindow(),
        s + " is played by a bot. To play it yourself, stop its bot first (Turn menu, Bots).", "Here I Stand",
        javax.swing.JOptionPane.INFORMATION_MESSAGE);
      newSide = null;
    }
  }

  /** The side the New game window gave this player, taken by Vassal's own side change (launch). */
  private static String preset;

  /** A new game is set up from the New game window, which asks for the side too: Vassal's own side step is skipped.
   *  A loaded or joined game (pieces on the table) asks as before. */
  @Override
  public boolean isFinished() {
    try { if (getMySide() == null && Setup.tableEmpty() && !java.awt.GraphicsEnvironment.isHeadless()) return true; }
    catch (RuntimeException e) { /* no map yet: Vassal decides */ }
    return super.isFinished();
  }

  @Override
  protected String promptForSide() {
    if (preset != null) { final String s = preset; preset = null; return s; }
    return super.promptForSide();
  }

  private static HisRoster instance() {
    for (HisRoster r : VASSAL.build.GameModule.getGameModule().getAllDescendantComponentsOf(HisRoster.class)) return r;
    return null;
  }

  /** Takes a side for this player, logged as Vassal logs a change of side. */
  static void claim(String side) {
    final HisRoster r = instance();
    if (r == null || side.equals(getMySide())) return;
    preset = side;
    r.launch();
    preset = null;
  }

  /** Vassal's own side prompt (when the New game window is cancelled). */
  static void prompt() {
    final HisRoster r = instance();
    if (r != null && getMySide() == null) r.launch();
  }
}
