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
    out.removeIf(side -> (twoP && Engine.COMBINED.containsKey(side))
                         || Engine.powersOf(side).stream().anyMatch(held::contains) && !"Solitaire".equals(side));
    return out;
  }

  /** Vassal's side prompt (join, switch) starts from this list and takes away the sides people hold. */
  @Override
  public List<String> getSides() {
    final List<String> out = new ArrayList<>(super.getSides());
    try { out.removeAll(Bot.bots()); }
    catch (RuntimeException e) { /* no game open yet: nothing to take away */ }
    return out;
  }
}
