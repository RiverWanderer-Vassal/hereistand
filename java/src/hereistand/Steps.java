package hereistand;

import VASSAL.build.GameModule;
import VASSAL.command.Command;

import java.awt.KeyboardFocusManager;
import java.awt.KeyEventDispatcher;
import java.util.Set;
import javax.swing.JPanel;

/**
 * Undo and Redo (core-rules "Undo and Redo"; vassal-base vbase.undo): every step made through {@link Engine#act} or a
 * drag on the Europe map is recorded with whose step it was and whether it showed hidden information. Undo goes back
 * over the player's own steps only, never past dice, a card draw or a card played from a hand (a reveal), nor past
 * another power's answer; solo and hot-seat (no bots) have no limit. An undo is never logged.
 */
final class Steps {
  private Steps() { }

  /** Actions that show a card from a hand, besides any that roll dice (Engine.rolled) or move a card into or out of a hand (handMove). */
  private static final Set<String> REVEAL = Set.of("cp", "event", "diplo", "worms", "combat", "respond", "halley", "theses");

  static final vbase.undo.VassalSteps STEPS = new vbase.undo.VassalSteps(() -> side(null));
  private static vbase.undo.UndoRedo buttons;
  private static KeyEventDispatcher keys;

  /** Whose step: the bot's power, the player's side, a person against bots ("person"), or null (solo, hot-seat). */
  static Object side(String bot) {
    if (bot != null) return bot;
    final String s = Engine.mySide();
    if (s.isEmpty() || "Solitaire".equals(s)) return Bot.bots().isEmpty() ? null : "person";
    return s;
  }

  /** The step Engine.act just made, now sent: record it for Undo (a bot's step is the bot's). */
  static void record(Command c, boolean byBot) {
    final String action = Engine.lastAction;
    final Object side = Engine.lastActor != null ? Engine.lastActor : byBot ? "bot" : side(null);
    STEPS.record(c, label(c, action), side, Engine.rolled || REVEAL.contains(action) || handMove(c) || HisHands.inStep(c));
  }

  /** A free drag on the map (no rules step): the player's own; a card from a hand is a reveal. */
  static void recordDrag(Command c) { STEPS.record(c, label(c, "a drag on the map"), side(null), handMove(c)); }

  /** Whether the step moves a piece into or out of a power's hand: a card drawn, dealt or played (hidden information). */
  static boolean handMove(Command c) {
    if (c instanceof VASSAL.command.MovePiece) {
      final VASSAL.command.MovePiece m = (VASSAL.command.MovePiece) c;
      if (hand(m.getNewMapId()) || hand(m.getOldMapId())) return true;
    }
    for (Command s : c.getSubCommands()) if (handMove(s)) return true;
    return false;
  }

  private static boolean hand(String mapId) {
    final VASSAL.build.module.Map m = mapId == null ? null : VASSAL.build.module.Map.getMapById(mapId);
    return m != null && m.getMapName().endsWith(" hand");
  }

  /** The step's first log line, for Undo's hover. */
  static String label(Command c, String action) {
    final String l = firstLine(c);
    return l == null ? action : l.replaceFirst("^\\*\\s*", "");
  }

  private static String firstLine(Command c) {
    if (c instanceof VASSAL.build.module.Chatter.DisplayText) return ((VASSAL.build.module.Chatter.DisplayText) c).getMessage();
    for (Command s : c.getSubCommands()) {
      final String l = firstLine(s);
      if (l != null) return l;
    }
    return null;
  }

  static JPanel install() {
    buttons = new vbase.undo.UndoRedo(STEPS, vbase.undo.Texts.EN);
    STEPS.onChange(Steps::refresh);
    refresh();
    keys = buttons.keys(GameModule.getGameModule().getPlayerWindow().getContentPane(),
                        () -> !GameModule.getGameModule().getGameState().isGameStarted(), w -> w != null, null);
    KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(keys);
    javax.swing.SwingUtilities.invokeLater(STEPS::claimVassalUndo);
    return buttons.pair();
  }

  static void uninstall() {
    if (keys != null) KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(keys);
    keys = null;
    buttons = null;
  }

  static void refresh() {
    if (buttons != null) buttons.refresh(STEPS.size() + 1, STEPS.lastLabel());
  }
}
