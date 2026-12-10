// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.room;

import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import VASSAL.command.Command;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Sees every command Vassal logs: this player's moves (by the module's own code, Vassal's drags and menus, chat,
 * rolls) and the commands that arrive from other players. Vassal has no listener for this, and its logger can't be
 * replaced, so the logger's list of logged commands (BasicLogger.logOutput, filled by BasicLogger.log) is wrapped
 * once: the list still works as Vassal's own, and each command added to it is also handed to the listeners.
 * A list wrapped before (a module's own hook) keeps receiving its commands too. One tap for every user: turn-based
 * play here, and a module's Undo record (vbase.undo) can listen too instead of wrapping the list again.
 */
public final class LogTap {
  private LogTap() {}

  private static final List<Consumer<Command>> listeners = new CopyOnWriteArrayList<>();

  /** Adds a listener for every logged command (on the thread that logs it, usually the event thread). */
  public static void listen(Consumer<Command> l) {
    if (l != null && !listeners.contains(l)) listeners.add(l);
    ensure();
  }

  /** Puts the tap in place, or back in place if a module's own hook replaced it since. True when it is in place. */
  @SuppressWarnings("unchecked")
  public static boolean ensure() {
    try {
      final GameModule gm = GameModule.getGameModule();
      final BasicLogger bl = gm == null ? null : gm.getBasicLogger();
      if (bl == null) return false;
      final java.lang.reflect.Field f = BasicLogger.class.getDeclaredField("logOutput");
      f.setAccessible(true);
      final List<Command> was = (List<Command>) f.get(bl);
      if (was instanceof Tap) return true;
      f.set(bl, new Tap(was));
      return true;
    }
    catch (ReflectiveOperationException | RuntimeException e) {
      return false;
    }
  }

  /** Vassal's list of logged commands, which also tells the listeners (and an earlier hook) of each one added. */
  static final class Tap extends ArrayList<Command> {
    private static final long serialVersionUID = 1L;
    /** An earlier hook's list (a subclass that does something on add), told of each add; null for Vassal's own. */
    private final transient List<Command> earlier;

    Tap(List<Command> was) {
      super(was);
      earlier = was != null && was.getClass() != ArrayList.class ? was : null;
    }

    @Override public boolean add(Command c) {
      final boolean r = super.add(c);
      if (earlier != null) try { earlier.add(c); } catch (RuntimeException ignored) { }
      for (Consumer<Command> l : listeners) {
        try { l.accept(c); } catch (RuntimeException e) { e.printStackTrace(); }
      }
      return r;
    }
  }
}
