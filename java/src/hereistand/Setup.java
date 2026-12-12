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

  /** The editions a game can follow; only the first is playable until the original rule book is supplied. */
  static final String[] EDITIONS = {"500th Anniversary Edition", "Original edition (needs its rule book)"};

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

  /** The choices for each power in the New game window. */
  static final String ME = "Me", BOT = "Bot", OTHER = "Another player";

  /** The powers a scenario's players hold (Two-Player: the Papacy and the Protestant). */
  static List<String> powersOf(String key) {
    return "TwoPlayer".equals(key) ? List.of("Papacy", "Protestant") : Data.MAJORS;
  }

  /** The side for the powers one person plays: one power, a combined side (Games with 3 to 5 players), every power
   *  (Solitaire), or none (an observer: ""); null if no side holds just those powers. */
  static String sideFor(List<String> mine, List<String> all) {
    if (mine.isEmpty()) return "";
    if (mine.size() == 1) return mine.get(0);
    if (mine.size() == all.size() && mine.containsAll(all)) return "Solitaire";
    for (java.util.Map.Entry<String, List<String>> e : Engine.COMBINED.entrySet())
      if (all.size() == 6 && e.getValue().size() == mine.size() && e.getValue().containsAll(mine)) return e.getKey();
    return null;
  }

  /** The New game window (Mark, 2026-12-12: one window for the game type, the players and bots, and your side):
   *  the scenario, the edition, and for each of the scenario's powers Me, Bot or Another player. OK sets up the
   *  board, gives you your side and starts the bots; people who join later are offered only the powers left. */
  static void offer() {
    if (!tableEmpty()) return;
    final List<String[]> sc = scenarios();
    final String[] titles = sc.stream().map(s -> s[1]).toArray(String[]::new);
    final javax.swing.JComboBox<String> box = new javax.swing.JComboBox<>(titles);
    final javax.swing.JRadioButton anniv = new javax.swing.JRadioButton(EDITIONS[0], true);
    final javax.swing.JRadioButton orig = new javax.swing.JRadioButton(EDITIONS[1], false);
    orig.setEnabled(false);   // Mark, 2026-12-09: greyed out until the original rule book is in the module's sources
    orig.setToolTipText("Not available yet: the module needs the original rule book first.");
    final javax.swing.ButtonGroup g = new javax.swing.ButtonGroup();
    g.add(anniv);
    g.add(orig);
    final java.util.Map<String, javax.swing.JComboBox<String>> who = new java.util.LinkedHashMap<>();
    final javax.swing.JPanel powers = new javax.swing.JPanel(new java.awt.GridBagLayout());
    final Runnable fill = () -> {
      final String key = sc.get(Math.max(0, box.getSelectedIndex()))[0];
      final java.util.Map<String, String> was = new java.util.HashMap<>();
      for (java.util.Map.Entry<String, javax.swing.JComboBox<String>> e : who.entrySet()) was.put(e.getKey(), (String) e.getValue().getSelectedItem());
      who.clear();
      powers.removeAll();
      final java.awt.GridBagConstraints c = new java.awt.GridBagConstraints();
      c.anchor = java.awt.GridBagConstraints.WEST;
      c.insets = new java.awt.Insets(2, 0, 2, 10);
      int y = 0;
      for (String pw : powersOf(key)) {
        c.gridy = y++;
        c.gridx = 0;
        final java.awt.Image k = HandBar.key(pw, 22);
        final javax.swing.JLabel l = new javax.swing.JLabel(pw, k == null ? null : new javax.swing.ImageIcon(k), javax.swing.SwingConstants.LEFT);
        l.setIconTextGap(8);
        powers.add(l, c);
        c.gridx = 1;
        final javax.swing.JComboBox<String> cb = new javax.swing.JComboBox<>(new String[] {ME, BOT, OTHER});
        cb.setSelectedItem(was.getOrDefault(pw, y == 1 ? ME : BOT));
        who.put(pw, cb);
        powers.add(cb, c);
      }
      powers.revalidate();
      final java.awt.Window w = javax.swing.SwingUtilities.getWindowAncestor(powers);
      if (w != null) w.pack();
    };
    box.addActionListener(e -> fill.run());
    fill.run();
    final javax.swing.JPanel panel = new javax.swing.JPanel();
    panel.setLayout(new javax.swing.BoxLayout(panel, javax.swing.BoxLayout.Y_AXIS));
    for (javax.swing.JComponent jc : new javax.swing.JComponent[] {
           new javax.swing.JLabel("<html><b>Scenario</b> (Scenario Book)</html>"), box,
           new javax.swing.JLabel("<html><br><b>Edition</b></html>"), anniv, orig,
           new javax.swing.JLabel("<html><br><b>Who plays each power?</b><br>Me: you, on this computer. Bot: the computer."
                                  + "<br>Another player: someone who joins this game and picks it.</html>"), powers}) {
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
      final String key = sc.get(Math.max(0, box.getSelectedIndex()))[0];
      final List<String> all = powersOf(key), mine = new ArrayList<>(), bots = new ArrayList<>();
      for (String pw : all) {
        final Object v = who.get(pw).getSelectedItem();
        if (ME.equals(v)) mine.add(pw);
        else if (BOT.equals(v)) bots.add(pw);
      }
      final String side = sideFor(mine, all);
      if (side == null) {
        JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(),
          "One person plays one power, every power, or one of the pairs of Games with 3 to 5 players (Scenario Book): "
          + String.join("; ", Engine.COMBINED.keySet()) + ".", "Here I Stand", JOptionPane.INFORMATION_MESSAGE);
        continue;
      }
      final Command c = run(key).append(Engine.set("Edition", "500th"))
        .append(say("Edition: " + EDITIONS[0] + " (its counter mix and rules)."));
      GameModule.getGameModule().sendAndLog(c);
      if (!side.isEmpty()) HisRoster.claim(side);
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

  static Command say(String text) {
    final Chatter chat = GameModule.getGameModule().getChatter();
    text = ONE_HITS.matcher(ONE_DICE.matcher(text).replaceAll("1 die")).replaceAll("1 hit");   // "1 die", "1 hit"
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
