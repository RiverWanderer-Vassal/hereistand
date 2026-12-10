// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.undo;

import java.text.MessageFormat;
import java.util.HashMap;
import java.util.Map;

/**
 * The words of Undo and Redo (their hovers): English built in, from the C&amp;C UE modules' own wording, so every
 * module says the same. A module with translations passes its own lookup to {@link #or(Texts)}: any key it doesn't know
 * (it returns null, empty or the key itself) falls back to the English here.
 */
@FunctionalInterface
public interface Texts {
  /** The text for a key, with {0}-style arguments filled in. */
  String t(String key, Object... args);

  /** The English texts. */
  Map<String, String> ENGLISH = english();

  static Map<String, String> english() {
    final Map<String, String> m = new HashMap<>();
    m.put("ui.undo.name", "Undo");
    m.put("ui.undo.keys", "{0}+Z or Page Up");
    m.put("ui.undo.takesBack", "Takes back your last step: {0}");
    m.put("ui.undo.nothing", "Nothing to undo yet.");
    m.put("ui.undo.cannot", "Nothing more can be undone.");
    m.put("ui.undo.rule", "You can undo your own steps one at a time, back to the last one that rolled dice, drew cards or showed hidden information: those stay, so the game stays fair. Redo puts back what you undid.");
    m.put("ui.undo.revealed", "Your last step rolled dice, drew cards or showed hidden information, so it stays.");
    m.put("ui.undo.ownOnly", "The last step was your opponent's: you can only undo your own.");
    m.put("ui.undo.watching", "You are watching this game: only its players can undo.");
    m.put("ui.undo.touchMove", "Touch move is on: steps cannot be taken back.");
    m.put("ui.undo.correction", "A correction stays: put it right with another correction.");
    m.put("ui.redo.name", "Redo");
    m.put("ui.redo.one", "Puts back the step you undid, exactly as it was played.");
    m.put("ui.redo.many", "Puts back the steps you undid ({0}), one at a time, exactly as they were played.");
    m.put("ui.redo.none", "Nothing to put back.");
    m.put("ui.redo.rule", "Redo is there after an Undo until a new step is made; a new step clears it.");
    m.put("ui.redo.keys", "Ctrl+Y or Page Down");
    m.put("ui.redo.keysMac", "Cmd+Shift+Z or Page Down");
    return m;
  }

  /** The English texts as a lookup. */
  Texts EN = (key, args) -> {
    final String p = ENGLISH.get(key);
    if (p == null) return key;
    return args.length == 0 ? p : MessageFormat.format(p.replace("'", "''"), args);
  };

  /** The game's lookup first, English for any key it lacks. */
  static Texts or(Texts game) {
    if (game == null) return EN;
    return (key, args) -> {
      String s = null;
      try { s = game.t(key, args); } catch (RuntimeException ignored) { /* its lookup failed: English */ }
      return s == null || s.isEmpty() || s.equals(key) ? EN.t(key, args) : s;
    };
  }
}
