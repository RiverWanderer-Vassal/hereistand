// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.build.module.Chatter;
import VASSAL.build.module.Map;
import VASSAL.build.module.map.DrawPile;
import VASSAL.build.module.properties.GlobalProperty;
import VASSAL.build.widget.PieceSlot;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.BasicPiece;
import VASSAL.counters.Deck;
import VASSAL.counters.GamePiece;
import VASSAL.counters.PieceCloner;
import VASSAL.counters.Stack;

import java.awt.Point;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import javax.swing.JOptionPane;
import javax.swing.KeyStroke;

/**
 * The Scenario Book's set-ups (1517, 1532, Tournament, Two-Player Variant). build.py writes each one, from
 * src/data/scenarios.json, as scenarios/&lt;key&gt;.txt in the module, one line per step:
 * <pre>
 *   P|map|x|y|piece|flip   a piece from the palette, at a point on a map (flip 1: its other side up)
 *   C|card|pile or hand    a card moved from the deck that holds it to a pile or a power's hand
 *   V|property|value       a global property
 *   L|text                 a line for the chat log
 * </pre>
 * Every step goes into one Command, so the set-up is logged, sent to the other players and kept in the game's log.
 */
final class Setup {
  private Setup() { }

  /** The editions a game can follow (property Edition: "500th" or "Original"). Original = the 2010 second printing:
   *  its deck (cards 1-110), Scenario Book set-ups and rules (docs/editions.md lists what differs and what is done). */
  static final String[] EDITIONS = {"500th Anniversary Edition", "Original edition (2010)"};

  /** [key, title] of each scenario, from scenarios/index.txt. */
  static List<String[]> scenarios() {
    final List<String[]> out = new ArrayList<>();
    for (String l : read("scenarios/index.txt")) {
      final String[] f = l.split("\\|", 2);
      if (f.length == 2) out.add(f);
    }
    return out;
  }

  /** True if nothing has been placed on the map yet (a new game). */
  static boolean tableEmpty() {
    final Map m = Map.getMapById("Europe") != null ? Map.getMapById("Europe") : findMap("Europe");
    return m == null || m.getPieces().length == 0;
  }

  /** The choices for each seat in the New game window. */
  static final String ME = "Me", BOT = "Bot", OTHER = "Another player";

  /** The seats for a number of players (Scenario Book, Games with 3 to 5 players; Two-Player Variant): each is a side,
   *  one power or two. Empty for any other number. */
  static List<String> seats(int players) {
    switch (players) {
      case 2: return List.of("Papacy", "Protestant");
      case 3: return List.of("Ottoman and France", "Hapsburg and Papacy", "England and Protestant");
      case 4: return List.of("Ottoman", "Hapsburg and Papacy", "England and Protestant", "France");
      case 5: return List.of("Ottoman", "Hapsburg", "England and Protestant", "France", "Papacy");
      case 6: return Data.MAJORS;
      default: return List.of();
    }
  }

  /** The New game window (Mark, 2026-12-12): the number of players (2 to 6), the scenarios for it, the edition, and
   *  each seat the Scenario Book sets for that number as Me, Bot or Another player. OK sets up the board, records the
   *  player count, gives you your seat and starts the bots; people who join later are offered only the seats left. */
  static void offer() {
    if (!tableEmpty()) return;
    final List<String[]> sc = scenarios();
    final javax.swing.JComboBox<String> count = new javax.swing.JComboBox<>(new String[] {
      "6 players", "5 players", "4 players", "3 players", "2 players (Two-Player Variant)"});
    final javax.swing.JComboBox<String> box = new javax.swing.JComboBox<>();
    final List<String[]> shown = new ArrayList<>();
    final javax.swing.JRadioButton anniv = new javax.swing.JRadioButton(EDITIONS[0], true);
    final javax.swing.JRadioButton orig = new javax.swing.JRadioButton(EDITIONS[1], false);
    orig.setToolTipText("<html>The 2010 printing: its deck (no cards 111-116), Scenario Book set-ups and rules.<br>"
                        + "Help, Rules Manual (original edition) has its rule book.</html>");
    final javax.swing.ButtonGroup g = new javax.swing.ButtonGroup();
    g.add(anniv);
    g.add(orig);
    final java.util.Map<String, javax.swing.JComboBox<String>> who = new java.util.LinkedHashMap<>();
    final javax.swing.JPanel rows = new javax.swing.JPanel(new java.awt.GridBagLayout());
    final int[] players = {6};
    final Runnable fill = () -> {
      players[0] = 6 - count.getSelectedIndex();
      // the scenarios for this number: the Two-Player Variant for 2, the others for 3 to 6
      final Object was = box.getSelectedItem();
      shown.clear();
      for (String[] x : sc) if ("TwoPlayer".equals(x[0]) == (players[0] == 2)) shown.add(x);
      final java.awt.event.ActionListener[] ls = box.getActionListeners();
      box.removeAllItems();
      for (String[] x : shown) box.addItem(x[1]);
      if (was != null) box.setSelectedItem(was);
      who.clear();
      rows.removeAll();
      final java.awt.GridBagConstraints c = new java.awt.GridBagConstraints();
      c.anchor = java.awt.GridBagConstraints.WEST;
      c.insets = new java.awt.Insets(2, 0, 2, 10);
      int y = 0;
      for (String seat : seats(players[0])) {
        c.gridy = y++;
        c.gridx = 0;
        final javax.swing.JPanel keys = new javax.swing.JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 2, 0));
        for (String pw : Engine.powersOf(seat)) keys.add(new javax.swing.JLabel(HandBar.keyIcon(pw, 24)));
        rows.add(keys, c);
        c.gridx = 1;
        rows.add(new javax.swing.JLabel("Player " + y + ": " + seat), c);
        c.gridx = 2;
        final javax.swing.JComboBox<String> cb = new javax.swing.JComboBox<>(new String[] {ME, BOT, OTHER});
        cb.setSelectedItem(y == 1 ? ME : BOT);
        who.put(seat, cb);
        rows.add(cb, c);
      }
      rows.revalidate();
      final java.awt.Window w = javax.swing.SwingUtilities.getWindowAncestor(rows);
      if (w != null) w.pack();
    };
    count.addActionListener(e -> fill.run());
    fill.run();
    final javax.swing.JPanel panel = new javax.swing.JPanel();
    panel.setLayout(new javax.swing.BoxLayout(panel, javax.swing.BoxLayout.Y_AXIS));
    for (javax.swing.JComponent jc : new javax.swing.JComponent[] {
           HisAbout.standardNote(new java.awt.Color(0x9a2a00)),
           new javax.swing.JLabel("<html><br><b>Players</b> (Scenario Book: Games with 3 to 5 players; Two-Player Variant)</html>"), count,
           new javax.swing.JLabel("<html><br><b>Scenario</b> (Scenario Book)</html>"), box,
           new javax.swing.JLabel("<html><br><b>Edition</b></html>"), anniv, orig,
           new javax.swing.JLabel("<html><br><b>Who sits in each seat?</b><br>Me: you, on this computer. Bot: the computer."
                                  + "<br>Another player: someone who joins this game and takes that seat.</html>"), rows}) {
      jc.setAlignmentX(0f);
      panel.add(jc);
    }
    while (true) {
      final int ok = JOptionPane.showConfirmDialog(GameModule.getGameModule().getPlayerWindow(), panel, "New game: Here I Stand",
        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
      if (ok != JOptionPane.OK_OPTION) {
        HisRoster.prompt();   // no set-up: Vassal's own side prompt, as before
        return;
      }
      final int at = box.getSelectedIndex();
      if (at < 0 || at >= shown.size()) continue;
      final String key = shown.get(at)[0];
      final List<String> mine = new ArrayList<>(), bots = new ArrayList<>();
      for (java.util.Map.Entry<String, javax.swing.JComboBox<String>> e : who.entrySet()) {
        final Object v = e.getValue().getSelectedItem();
        if (ME.equals(v)) mine.add(e.getKey());
        else if (BOT.equals(v)) bots.addAll(Engine.powersOf(e.getKey()));
      }
      if (mine.size() > 1) {
        JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(),
          "Take one seat (or none, to watch the bots). Each seat is one player (Scenario Book).", "Here I Stand", JOptionPane.INFORMATION_MESSAGE);
        continue;
      }
      final boolean original = orig.isSelected();
      final Command c = Engine.set("Edition", original ? "Original" : "500th")
        .append(run(key + (original ? "-Original" : "")))
        .append(say("Edition: " + EDITIONS[original ? 1 : 0] + (original ? " (its deck, set-ups and rules)." : " (its counter mix and rules).")))
        .append(Engine.set("Players", String.valueOf(players[0])))
        .append(say(players[0] + " players: " + String.join("; ", seats(players[0])) + " (Scenario Book"
                    + (players[0] == 2 ? ", Two-Player Variant" : players[0] < 6 ? ", Games with 3 to 5 players" : "") + ")."));
      GameModule.getGameModule().sendAndLog(c);
      if (!mine.isEmpty()) HisRoster.claim(mine.get(0));
      if (!bots.isEmpty()) {
        final Command b = Engine.act("bots", String.join(",", bots));
        if (Engine.refused.isEmpty()) GameModule.getGameModule().sendAndLog(b);
      }
      return;
    }
  }

  /** Sets up one scenario on this table and returns the Command that repeats it for the other players. */
  static Command run(String key) {
    final GameModule gm = GameModule.getGameModule();
    final java.util.Map<String, PieceSlot> slots = new HashMap<>();
    for (PieceSlot s : gm.getAllDescendantComponentsOf(PieceSlot.class)) {
      if (!(s instanceof VASSAL.build.widget.CardSlot)) slots.putIfAbsent(s.getConfigureName(), s);
    }
    Command c = new NullCommand();
    int placed = 0;
    int cards = 0;
    for (String line : read("scenarios/" + key + ".txt")) {
      final String[] f = line.split("\\|", -1);
      switch (f[0]) {
        case "L":
          c = c.append(say(line.substring(2)));
          break;
        case "P": {
          final Map m = findMap(f[1]);
          final PieceSlot slot = slots.get(f[4]);
          if (m == null || slot == null) throw new IllegalStateException("set-up: no " + (m == null ? "map " + f[1] : "piece " + f[4]));
          final GamePiece p = PieceCloner.getInstance().clonePiece(slot.getPiece());
          if ("1".equals(f[5])) p.keyEvent(KeyStroke.getKeyStroke('F', java.awt.event.InputEvent.CTRL_DOWN_MASK));
          c = c.append(m.placeOrMerge(p, new Point(Integer.parseInt(f[2]), Integer.parseInt(f[3]))));
          placed++;
          break;
        }
        case "C": {
          final GamePiece card = findCard(f[1]);
          if (card == null) throw new IllegalStateException("set-up: no card " + f[1]);
          c = c.append(moveCard(card, f[2]));
          cards++;
          break;
        }
        case "V":
          for (GlobalProperty g : gm.getAllDescendantComponentsOf(GlobalProperty.class)) {
            if (g.getConfigureName().equals(f[1])) c = c.append(g.setPropertyValue(f[2]));
          }
          break;
        default:
          break;
      }
    }
    for (String d : new String[] {"Main Deck", "Diplomatic Deck"}) c = c.append(Cards.shuffle(d));
    c = c.append(Pool.sync());                     // the force pool: the counters not set up (5)
    c = c.append(say("Set-up done: " + placed + " pieces placed, " + cards + " cards dealt to the decks and hands (6.2)."));
    return c;
  }

  /** Moves a card into a deck, or into a power's hand ("Papacy hand"). */
  private static Command moveCard(GamePiece card, String where) {
    final DrawPile pile = DrawPile.findDrawPile(where);
    if (pile != null) {
      final Deck to = pile.getDeck();
      if (card.getParent() == to) return new NullCommand();
      return Cards.toPile(card, pile);
    }
    final Map hand = findMap(where);
    if (hand == null) throw new IllegalStateException("set-up: no pile or hand " + where);
    return hand.placeOrMerge(card, Cards.freeSlot(where.replace(" hand", ""), Cards.diplo(card), card));
  }

  private static GamePiece findCard(String name) {
    for (DrawPile d : GameModule.getGameModule().getAllDescendantComponentsOf(DrawPile.class)) {
      final Deck deck = d.getDeck();
      if (deck == null) continue;
      for (GamePiece p : deck.asList()) {
        if (name.equals(p.getProperty(BasicPiece.BASIC_NAME))) return p;
      }
    }
    for (Map m : Map.getMapList()) {
      for (GamePiece p : m.getAllPieces()) {
        if (p instanceof Stack) {
          for (GamePiece q : ((Stack) p).asList()) {
            if (name.equals(q.getProperty(BasicPiece.BASIC_NAME))) return q;
          }
        }
        else if (name.equals(p.getProperty(BasicPiece.BASIC_NAME))) return p;
      }
    }
    return null;
  }

  /** The point of a named place (a Region of a zone's grid) on a map, or null. */
  static int[] region(String mapName, String region) {
    final Map m = findMap(mapName);
    if (m == null) return null;
    for (VASSAL.build.module.map.boardPicker.Board b : m.getBoards()) {
      if (!(b.getGrid() instanceof VASSAL.build.module.map.boardPicker.board.ZonedGrid)) continue;
      final java.util.Iterator<VASSAL.build.module.map.boardPicker.board.mapgrid.Zone> zs =
        ((VASSAL.build.module.map.boardPicker.board.ZonedGrid) b.getGrid()).getZones();
      while (zs.hasNext()) {
        final VASSAL.build.module.map.boardPicker.board.mapgrid.Zone z = zs.next();
        if (z.getGrid() instanceof VASSAL.build.module.map.boardPicker.board.RegionGrid) {
          final VASSAL.build.module.map.boardPicker.board.Region r =
            ((VASSAL.build.module.map.boardPicker.board.RegionGrid) z.getGrid()).findRegion(region);
          if (r != null) {
            final Point o = r.getOrigin();
            final java.awt.Rectangle br = b.bounds();
            return new int[] {o.x + br.x, o.y + br.y};
          }
        }
      }
    }
    return null;
  }

  static Map findMap(String name) {
    for (Map m : Map.getMapList()) {
      if (name.equals(m.getMapName())) return m;
    }
    return null;
  }

  private static final java.util.regex.Pattern ONE_DICE = java.util.regex.Pattern.compile("(?<![0-9])1 dice\\b");
  private static final java.util.regex.Pattern ONE_HITS = java.util.regex.Pattern.compile("(?<![0-9])1 hits\\b");
  /** Counter names read as English in the log (Fable review L16): "France squadron" -> "French squadron". The pieces
   *  keep their names; only the text changes. */
  private static final java.util.regex.Pattern ADJ = java.util.regex.Pattern.compile(
    "\\b(France|England|Papacy)(?= (regulars?|mercenar(?:y|ies)|squadrons?|cavalry|corsairs?|units?|leaders?|hand|Home card|control)\\b)");
  private static final java.util.Map<String, String> ADJECTIVE = java.util.Map.of("France", "French", "England", "English", "Papacy", "Papal");
  private static final java.util.regex.Pattern THE_POWER = java.util.regex.Pattern.compile("\\b([Tt]he) (France|England)\\b");

  static String english(String text) {
    final java.util.regex.Matcher m = ADJ.matcher(text);
    final StringBuffer b = new StringBuffer();
    while (m.find()) m.appendReplacement(b, ADJECTIVE.get(m.group(1)));
    m.appendTail(b);
    return THE_POWER.matcher(b.toString()).replaceAll("$2");
  }

  private static final java.util.regex.Pattern DICE_LIST = java.util.regex.Pattern.compile("\\[([1-6](?:, [1-6])*)\\]");
  private static final java.util.regex.Pattern DICE_SUM = java.util.regex.Pattern.compile("\\brolls ([1-6])\\+([1-6])\\b");
  private static final java.util.regex.Pattern OUTCOME = java.util.regex.Pattern.compile(
      "\\b(\\d+ hits?|no hits?|(?:the )?[A-Z][a-z]+(?: [A-Z][a-z]+)? wins(?: [^.;(]*)?|It fails|[Ff]ails|[Ss]ucceeds|becomes (?:Protestant|Catholic))");

  /**
   * Dice in the log as die faces, and what they decided in bold red (Mark, 2026-12-12: "Dice rolls need showing with
   * icons in the log. Results: highlight the outcome in bold red"). A roll line holds "[4, 5, 6]" or "rolls 3+4";
   * other lines are left alone. Needs the module's chat HTML (GlobalOptions chatterHTMLSupport, src/build.py).
   */
  static String dice(String text) {
    final boolean list = DICE_LIST.matcher(text).find(), sum = DICE_SUM.matcher(text).find();
    if (!list && !sum) return text;
    java.util.regex.Matcher m = OUTCOME.matcher(text);
    final StringBuffer b = new StringBuffer();
    while (m.find()) m.appendReplacement(b, java.util.regex.Matcher.quoteReplacement("<b><font color='#c00000'>" + m.group(1) + "</font></b>"));
    m.appendTail(b);
    text = b.toString();
    m = DICE_LIST.matcher(text);
    final StringBuffer l = new StringBuffer();
    // the numbers stay too, small and grey: the saved text copy of the log (vmcore.ChatLog reads the window's text,
    // where a picture is only a blank) keeps the dice (coordinator, 2026-12-12: the saved logs stay clean and whole)
    int set = 0;   // the game's red and blue dice: in a line, the first roll red, the next blue, and so on (attacker, then defender)
    while (m.find()) m.appendReplacement(l, java.util.regex.Matcher.quoteReplacement(faces(m.group(1).split(", "), set++ % 2 == 0 ? 'R' : 'B')
                                                     + " <font color='#777777'>[" + m.group(1) + "]</font>"));
    m.appendTail(l);
    m = DICE_SUM.matcher(l.toString());
    final StringBuffer s = new StringBuffer();
    while (m.find()) m.appendReplacement(s, java.util.regex.Matcher.quoteReplacement("rolls " + faces(new String[] {m.group(1), m.group(2)}, 'R') + " " + m.group(1) + "+" + m.group(2)));
    m.appendTail(s);
    return s.toString();
  }

  /** Die-face pictures, red (R) or blue (B) with white pips (images/dieR1.png ..., drawn by src/build.py). */
  static String faces(String[] d, char colour) {
    final StringBuilder b = new StringBuilder();
    for (String n : d) b.append("<img src='die").append(colour).append(n.trim()).append(".png'>");
    return b.toString();
  }

  static Command say(String text) {
    final Chatter chat = GameModule.getGameModule().getChatter();
    text = ONE_HITS.matcher(ONE_DICE.matcher(text).replaceAll("1 die")).replaceAll("1 hit");   // "1 die", "1 hit"
    text = dice(english(text));
    final Command c = new Chatter.DisplayText(chat, "* " + text);
    c.execute();
    return c;
  }

  static List<String> read(String entry) {
    final List<String> out = new ArrayList<>();
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream(entry);
         BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      String l;
      while ((l = r.readLine()) != null) {
        if (!l.isEmpty()) out.add(l);
      }
    }
    catch (java.io.IOException e) {
      throw new IllegalStateException("cannot read " + entry + " from the module", e);
    }
    return out;
  }
}
