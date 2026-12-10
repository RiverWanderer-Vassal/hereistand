// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.undo;

import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import VASSAL.build.module.Chatter;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.Action;

/**
 * Undo and Redo for a module whose steps are Vassal commands (vassal-base docs/undo.md). The module records each
 * step after it has made it (executed and sent): who made it, and whether it showed hidden information (rolled dice,
 * drew cards, revealed a hidden piece). {@link Undo}'s rules say how far back the player may go; an undo is sent to the
 * other players as the step's own undo without its chat lines (no "UNDO:" line: an undo is never logged), and Redo puts
 * the step back exactly as it was played. Vassal's own Undo (toolbar button and key) is taken over by
 * {@link #claimVassalUndo()}, so it can never go past the limit.
 * <pre>
 *   steps = new VassalSteps(() -> mySide());           // null: solo or hot-seat, no limit
 *   ... the module makes a step:  c.execute(); gm.sendAndLog(c); steps.record(c, "moves the 1st Inf", side, rolled);
 *   panel.add(new UndoRedo(steps, Texts.or(myTranslations)).pair());   // and steps.claimVassalUndo() once
 * </pre>
 * Call {@link #clear()} when a game starts or is loaded. Steps are kept only while the game is open (not in a save).
 */
public final class VassalSteps implements UndoRedo.Host {
  /** One recorded step. */
  static final class Step {
    final Command done; final String label; final Object side; final boolean revealed;
    Step(Command done, String label, Object side, boolean revealed) {
      this.done = done; this.label = label; this.side = side; this.revealed = revealed;
    }
  }

  private final Supplier<Object> me;
  private final List<Step> steps = new ArrayList<>();
  private final Deque<Step> undone = new ArrayDeque<>();
  private Consumer<Command> send = c -> GameModule.getGameModule().sendAndLog(c);
  private final List<Runnable> listeners = new ArrayList<>();
  private final Runnable changed = () -> { for (Runnable r : listeners) r.run(); };
  private Texts texts = Texts.EN;
  private Supplier<Boolean> watching = () -> false;

  /** @param me this player's side, or null (the supplier or its answer) for solo and hot-seat: no limit */
  public VassalSteps(Supplier<Object> me) { this.me = me == null ? () -> null : me; }

  /** How an undo or redo reaches the other players (default: the module's sendAndLog). For tests. */
  public VassalSteps send(Consumer<Command> s) { this.send = s; return this; }
  /** Called after every record, undo, redo and clear: refresh the buttons there (UndoRedo.refresh). */
  public VassalSteps onChange(Runnable r) { if (r != null) listeners.add(r); return this; }
  /** The module's texts for the refusals (English for any it lacks). */
  public VassalSteps texts(Texts t) { this.texts = Texts.or(t); return this; }
  /** Whether this player only watches (an observer may never undo). */
  public VassalSteps watching(Supplier<Boolean> w) { this.watching = w == null ? () -> false : w; return this; }

  /**
   * A step the module has just made (executed and sent). Clears Redo.
   * @param done     the step's command
   * @param label    the step as the log says it, for Undo's hover
   * @param side     whose decision it was (null: a note, not anyone's step)
   * @param revealed it rolled dice, drew cards or showed hidden information
   */
  public void record(Command done, String label, Object side, boolean revealed) {
    if (done == null || done.isNull()) return;
    steps.add(new Step(done, label, side, revealed));
    undone.clear();
    blockVassalUndo();
    changed.run();
  }

  /** A new game, a loaded game or the end of one: nothing to undo or redo. */
  public void clear() { steps.clear(); undone.clear(); changed.run(); }

  /** Steps recorded (for tests and the game's own checks). */
  public int size() { return steps.size(); }

  /** The last step's label, or null. */
  public String lastLabel() { return steps.isEmpty() ? null : steps.get(steps.size() - 1).label; }

  // Undo's rules index steps from 1 (0 is the start)
  private int recordSize() { return steps.size() + 1; }
  private boolean revealed(int i) { return i >= 1 && steps.get(i - 1).revealed; }
  private Object sideOf(int i) { return i >= 1 ? steps.get(i - 1).side : null; }

  @Override public boolean canUndo() {
    return !Boolean.TRUE.equals(watching.get()) && Undo.canUndo(recordSize(), this::revealed, this::sideOf, me.get());
  }

  /** The reason Undo can't be used now, as a text key ({@link Texts}), or null. */
  public String refusal() {
    return Undo.refusal(false, false, Boolean.TRUE.equals(watching.get()), false, recordSize(), this::revealed, this::sideOf, me.get());
  }

  @Override public String undoWhyNot() {
    final String k = refusal();
    return k == null || k.isEmpty() ? null : texts.t(k);
  }

  @Override public void requestUndo() {
    if (!canUndo()) return;
    final Step s = steps.remove(steps.size() - 1);
    final Command u = quietUndo(s.done);
    u.execute();
    send.accept(u);
    undone.push(s);
    blockVassalUndo();
    changed.run();
  }

  @Override public boolean canRedo() { return !undone.isEmpty(); }
  @Override public int redoSteps() { return undone.size(); }

  @Override public void requestRedo() {
    if (undone.isEmpty()) return;
    final Step s = undone.pop();
    s.done.execute();
    send.accept(s.done);
    steps.add(s);
    blockVassalUndo();
    changed.run();
  }

  /**
   * The command's undo without its chat lines (their undo would print "UNDO: ..." in the chat): each part's own undo,
   * last part first. From the 2nd Fleet module (Mark, 2026-12-05).
   */
  public static Command quietUndo(Command c) {
    final List<Command> parts = new ArrayList<>();
    flatten(c, parts);
    Command u = new NullCommand();
    for (int i = parts.size() - 1; i >= 0; i--) {
      final Command one = own(parts.get(i));
      if (one != null && !one.isNull()) u = u.append(one);
    }
    return u;
  }

  private static void flatten(Command c, List<Command> out) {
    out.add(c);
    for (Command s : c.getSubCommands()) flatten(s, out);
  }

  private static Command own(Command c) {
    if (c instanceof Chatter.DisplayText || c.isNull()) return null;
    try {
      final java.lang.reflect.Method m = Command.class.getDeclaredMethod("myUndoCommand");
      m.setAccessible(true);
      return (Command) m.invoke(c);
    }
    catch (ReflectiveOperationException | RuntimeException e) { return null; }
  }

  // ------------------------------------------------------------------ Vassal's own Undo

  /**
   * Vassal's own Undo button now uses this Undo (under its limit), and Vassal's own undo stack is blocked, so its key
   * can't take back a step past the limit either. Call once the module's toolbar is built (e.g. in invokeLater from
   * addTo). Returns whether the toolbar button was found.
   */
  public boolean claimVassalUndo() {
    blockVassalUndo();
    final GameModule gm = GameModule.getGameModule();
    final Action vassal = vassalUndoAction();
    if (gm == null || vassal == null) return false;
    final Action ours = new AbstractAction() {
      @Override public void actionPerformed(java.awt.event.ActionEvent e) { requestUndo(); }
    };
    ours.putValue(Action.SMALL_ICON, vassal.getValue(Action.SMALL_ICON));
    ours.putValue(Action.SHORT_DESCRIPTION, vassal.getValue(Action.SHORT_DESCRIPTION));
    ours.putValue(Action.NAME, vassal.getValue(Action.NAME));
    final boolean[] found = { false };
    replace(gm.getToolBar(), vassal, ours, found);
    onChange(() -> ours.setEnabled(canUndo()));
    ours.setEnabled(canUndo());
    return found[0];
  }

  private static void replace(Container c, Action from, Action to, boolean[] found) {
    if (c == null) return;
    for (Component k : c.getComponents()) {
      if (k instanceof AbstractButton && ((AbstractButton) k).getAction() == from) {
        ((AbstractButton) k).setAction(to);
        found[0] = true;
      }
      if (k instanceof Container) replace((Container) k, from, to, found);
    }
  }

  /** Vassal's logger never undoes on its own (its key and menu): only this Undo, under its limit. */
  static void blockVassalUndo() {
    try {
      final GameModule gm = GameModule.getGameModule();
      final BasicLogger bl = gm == null ? null : gm.getBasicLogger();
      if (bl != null) bl.blockUndo(Integer.MAX_VALUE / 2);
    }
    catch (RuntimeException ignored) { /* no logger yet */ }
  }

  static Action vassalUndoAction() {
    try {
      final GameModule gm = GameModule.getGameModule();
      final BasicLogger bl = gm == null ? null : gm.getBasicLogger();
      if (bl == null) return null;
      final java.lang.reflect.Field f = BasicLogger.class.getDeclaredField("undoAction");
      f.setAccessible(true);
      return (Action) f.get(bl);
    }
    catch (ReflectiveOperationException | RuntimeException e) { return null; }
  }
}
