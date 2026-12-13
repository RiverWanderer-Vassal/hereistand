// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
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
 * over the player's own steps only, never past dice, a card drawn or taken into a hand, a hand looked at, nor past
 * another power's or a bot's answer (an interception, avoiding battle, a Response card); solo and hot-seat (no bots)
 * have no limit. A card the player plays from its own hand, for CP or as an event, can be taken back with the rest of
 * the impulse up to that point (Mark, 2026-12-10: "undo needs to be able to take back a card play unless hidden
 * information (e.g. another player's decision) has been revealed"). An undo is never logged; a refused one says why
 * in this player's own chat.
 */
final class Steps {
  private Steps() { }

  /** Actions that show hidden information besides any that roll dice (Engine.rolled) or move a card into a hand or out
   *  of another power's (handMove): the Diet of Worms' sealed cards, Combat and Response cards declared in answer to
   *  another power, Halley's Comet, Luther's 95 Theses. A card played in the player's own impulse ("cp", "event",
   *  "diplo") is not one: it can be taken back. */
  private static final Set<String> REVEAL = Set.of("worms", "combat", "respond", "halley", "theses");
  /** Answers that only say "no" (no interception, no Response card, no Janissaries, no Professional Rowers, no Siege
   *  Artillery): they show nothing hidden, so they don't stop Undo (Mark, 2026-12-10: "heartily sick of the undo
   *  button not working for no good reason"). A bot's "no" is taken back together with the step it answered, and the
   *  bot answers again; a person's own "no" (the Foul Weather auto-pass) is simply their step. */
  private static final Set<String> DECLINES = Set.of("intercept|none", "respond|pass", "janissaries|pass", "rowers|pass", "artillery|pass");
  /** Step counts (STEPS.size() after the step) of bots' "no" answers recorded as part of the person's step. */
  private static final java.util.Set<Integer> TAGS = new java.util.HashSet<>();

  /** Plays of a card from the impulse power's own hand. */
  private static final Set<String> PLAYS = Set.of("cp", "event", "diplo");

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
    final String own = PLAYS.contains(action) ? Engine.prop("Impulse") : null;
    final String[] a = Engine.lastArgs;
    final boolean decline = DECLINES.contains(action + "|" + (a.length > 0 ? a[0] : ""));
    final boolean revealed = Engine.rolled || (REVEAL.contains(action) && !decline) || handMove(c, own) || HisHands.reveals(c, own != null);
    TAGS.removeIf(n -> n > STEPS.size());
    if (byBot && decline && !revealed && Engine.lastActor != null) {
      final int n = STEPS.size();
      STEPS.record(c, label(c, action), side(null), false);   // the person's step and the bot's "no" go back together
      if (STEPS.size() > n) TAGS.add(STEPS.size());   // an empty step isn't recorded, so nothing to tag
      return;
    }
    STEPS.record(c, label(c, action), side, revealed);
  }

  /** Undo: a bot's "no" answers on top go back first, then the step they answered. */
  static void undo() {
    // logged, like every step (Mark's game, 2026-12-11: an undone naval move left two moves of the same ships in the log)
    final String what = STEPS.size() > 0 ? STEPS.lastLabel() : null;
    while (TAGS.contains(STEPS.size()) && STEPS.canUndo()) { TAGS.remove(STEPS.size()); STEPS.requestUndo(); }
    if (STEPS.canUndo()) STEPS.requestUndo();
    // one plain line (Fable review L7): "Undone: France buys 1 mercenary in Grenoble."
    if (what != null) GameModule.getGameModule().sendAndLog(Setup.say("Undone: " + what));
  }

  /** A free drag on the map (no rules step): the player's own; a card from a hand is a reveal. */
  static void recordDrag(Command c) { STEPS.record(c, label(c, "a drag on the map"), side(null), handMove(c, null)); }

  static boolean handMove(Command c) { return handMove(c, null); }

  /** Whether the step moves a card into a power's hand (drawn, dealt, taken) or out of one (hidden information), save
   *  out of the hand of {@code own}, the power playing its own card. */
  static boolean handMove(Command c, String own) {
    if (c instanceof VASSAL.command.MovePiece) {
      final VASSAL.command.MovePiece m = (VASSAL.command.MovePiece) c;
      if (hand(m.getNewMapId()) != null) return true;
      final String from = hand(m.getOldMapId());
      if (from != null && !from.equals(own)) return true;
    }
    for (Command s : c.getSubCommands()) if (handMove(s, own)) return true;
    return false;
  }

  /** The power whose hand the map is ("France" for "France hand"), or null. */
  private static String hand(String mapId) {
    final VASSAL.build.module.Map m = mapId == null ? null : VASSAL.build.module.Map.getMapById(mapId);
    return m != null && m.getMapName().endsWith(" hand") ? m.getMapName().substring(0, m.getMapName().length() - 5) : null;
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

  /** Undo's host: the recorded steps, and a refused undo (by key) says why in this player's chat, never sent. */
  static final vbase.undo.UndoRedo.Host HOST = new vbase.undo.UndoRedo.Host() {
    @Override public boolean canUndo() { return STEPS.canUndo(); }
    @Override public String undoWhyNot() { return STEPS.undoWhyNot(); }
    @Override public void requestUndo() {
      if (STEPS.canUndo()) { undo(); return; }
      final String why = refused();
      if (why != null) GameModule.getGameModule().getChatter().show("- Undo: " + why);
    }
    @Override public boolean canRedo() { return STEPS.canRedo(); }
    @Override public int redoSteps() { return STEPS.redoSteps(); }
    @Override public void requestRedo() {
      if (!STEPS.canRedo()) return;
      STEPS.requestRedo();
      GameModule.getGameModule().sendAndLog(Setup.say(Engine.mySide() + " redoes: " + STEPS.lastLabel()));
    }
  };

  /** Why Undo stops here, naming the step it stops at; null when there is nothing to undo. */
  static String refused() {
    final String why = STEPS.undoWhyNot();
    if (why == null || why.isEmpty() || STEPS.size() == 0) return null;
    return "it stops at \u201c" + STEPS.lastLabel() + "\u201d. " + why;
  }

  static JPanel install() {
    buttons = new vbase.undo.UndoRedo(HOST, vbase.undo.Texts.EN);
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
