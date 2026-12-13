// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.counters.GamePiece;

import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.JButton;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * The hand buttons on the toolbar (Mark, 2026-12-12): one per power, in full faction colour whoever looks, with the cards
 * in its hand, the Home cards among them, and a mark for passing (11): a green tick when the power may pass now, a
 * ring once it has passed in this run of passes. Other powers' marks use public facts only (Home card held, cards
 * against the ruler's admin rating), never a held Mandatory Event. Vassal's own hand buttons are hidden: theirs are
 * greyed out for hands this player can't open. Also gives every toolbar button one height and even spacing.
 */
final class HandBar {
  private HandBar() { }

  /** The faction colours of the hand icons (Ottoman green, Hapsburg yellow, English red, French blue, Papal purple,
   *  Protestant brown). */
  static final java.util.Map<String, Color> COLOR = new LinkedHashMap<>();
  static {
    COLOR.put("Ottoman", new Color(0x01, 0x9d, 0x4c));
    COLOR.put("Hapsburg", new Color(0xfc, 0xe7, 0x5a));
    COLOR.put("England", new Color(0xe5, 0x46, 0x40));
    COLOR.put("France", new Color(0x00, 0x90, 0xcf));
    COLOR.put("Papacy", new Color(0x7b, 0x4d, 0x96));
    COLOR.put("Protestant", new Color(0xa2, 0x58, 0x3d));
  }

  /** Every toolbar button's height, and the gap between buttons. */
  static final int HEIGHT = 36, GAP = 6;   // two lines of text fit (Mark, 2026-12-12)

  private static final java.util.Map<String, JButton> BUTTONS = new LinkedHashMap<>();
  private static final java.util.Map<String, String> SHOWN = new java.util.HashMap<>();

  static void install() {
    if (!BUTTONS.isEmpty()) return;
    final Container bar = GameModule.getGameModule().getToolBar();
    for (String pw : Data.MAJORS) {
      final JButton b = new JButton();
      b.setFocusable(false);
      b.setVisible(false);   // shown by refresh once a game is on, with its face: never an empty button
      b.setToolTipText("The " + pw + " hand of cards");
      b.addActionListener(e -> open(pw));
      BUTTONS.put(pw, b);
      bar.add(b);
      SHOWN.put(pw, "");
    }
    javax.swing.SwingUtilities.invokeLater(HandBar::standardise);
    if (bar instanceof Container) {
      bar.addContainerListener(new java.awt.event.ContainerAdapter() {
        @Override public void componentAdded(java.awt.event.ContainerEvent e) { javax.swing.SwingUtilities.invokeLater(HandBar::standardise); }
      });
    }
  }

  static void uninstall() {
    final Container bar = GameModule.getGameModule().getToolBar();
    for (JButton b : BUTTONS.values()) bar.remove(b);
    BUTTONS.clear();
    if (more != null) bar.remove(more);
    for (AbstractButton b : MORE.keySet()) b.setVisible(true);
    MORE.clear();
    more = null;
    SHOWN.clear();
  }

  private static Map handMap(String pw) { return Map.getMapById(pw + " hand") != null ? Map.getMapById(pw + " hand") : Engine.map(pw + " hand"); }

  /** Opens the hand if this player may see it; else says so, with what is public. */
  private static void open(String pw) {
    final Map m = handMap(pw);
    if (m != null && m.getLaunchButton() != null && m.getLaunchButton().isEnabled()) { m.getLaunchButton().doClick(); return; }
    // a seat that holds two powers (Scenario Book, Games with 3 to 5 players: "Ottoman and France") opens both hands,
    // even when Vassal set the hand's button before this player took the seat (Mark, 2026-12-13)
    if (m != null && m.getLaunchButton() != null && mayOpen(pw)) { m.getLaunchButton().setEnabled(true); m.getLaunchButton().doClick(); return; }
    Guide.hint("The " + pw + " hand is seen only by its player (6.2): " + state(pw)[0] + ".");   // not in the log (U7)
  }

  /** This player's seat holds the power (its own, or one of a combined seat's two). */
  static boolean mayOpen(String pw) { return Engine.myPowers().contains(pw); }

  /** {tooltip summary, cards, home, pass mark ("may", "passed", "")}. */
  static String[] state(String pw) {
    final List<GamePiece> h = new ArrayList<>(Cards.hand(pw));
    h.removeIf(p -> "Diplomacy".equals(Cards.type(p)));   // a separate hand (Two-Player 6.2)
    int home = 0;
    for (GamePiece p : h) if (Data.HOME.containsKey(Engine.cardNumber(p))) home++;
    final boolean mine = Engine.myPowers().contains(pw);
    final Data.Ruler r = Engine.ruler(pw);
    String mark = "";
    String why;
    if (passed(pw)) { mark = "passed"; why = Data.The(pw) + " has passed (11)"; }
    else if (!"Action".equals(Engine.phase())) why = "passing comes in the Action Phase (11)";   // no "may pass" at set-up or the deal (Mark: "initial hand buttons look dodgy")
    else {
      final String block = mine ? Engine.passBlock(pw) : home > 0 ? pw + " may not pass with a Home card in hand (11)"
                         : h.size() > r.admin ? pw + " may not pass holding more cards than " + r.name + "'s admin rating of " + r.admin + " (11)" : "";
      if (block.isEmpty()) { mark = "may"; why = mine ? pw + " may pass (11)" : pw + " may pass, unless it holds a Mandatory Event (11)"; }
      else why = block;
    }
    final String sum = h.size() + " card" + (h.size() == 1 ? "" : "s") + (home > 0 ? ", " + home + " of them Home" : "") + "; " + why;
    return new String[] {sum, String.valueOf(h.size()), String.valueOf(home), mark};
  }

  /** Whether the power is one of the last ones to pass in a row this Action Phase (11). */
  static boolean passed(String pw) {
    if (!"Action".equals(Engine.phase())) return false;
    final List<String> order = Engine.players();
    final int n = Engine.intProp("Passes", 0), at = order.indexOf(Engine.prop("Impulse"));
    if (n <= 0 || at < 0) return false;
    for (int k = 1; k <= Math.min(n, order.size()); k++) if (order.get(((at - k) % order.size() + order.size()) % order.size()).equals(pw)) return true;
    return false;
  }

  /** Called by the turn guide twice a second: repaints a button only when its numbers change. */
  static void refresh() {
    if (BUTTONS.isEmpty()) return;
    hideMore();
    final boolean on = GameModule.getGameModule().getGameState().isGameStarted();
    for (java.util.Map.Entry<String, JButton> e : BUTTONS.entrySet()) {
      final String pw = e.getKey();
      final JButton b = e.getValue();
      // no hand buttons until a scenario is set up: before that every count reads 0 (Mark, 2026-12-13)
      final boolean show = on && !Engine.prop("ScenarioKey").isEmpty() && Engine.players().contains(pw);
      if (!show && b.isVisible()) b.setVisible(false);
      if (show && !b.isVisible() && b.getIcon() != null) b.setVisible(true);
      final Map m = handMap(pw);
      if (m != null && m.getLaunchButton() != null && m.getLaunchButton().isVisible()) m.getLaunchButton().setVisible(false);
      if (!show) continue;
      final String[] st;
      try { st = state(pw); } catch (RuntimeException x) { continue; }
      String adm = "";
      if (!Engine.prop("Ruler " + pw).isEmpty()) adm = String.valueOf(Engine.ruler(pw).admin);   // blank until set-up names the ruler
      final String key = String.join("|", st) + "|" + adm;
      if (key.equals(SHOWN.get(pw))) continue;
      SHOWN.put(pw, key);
      b.setIcon(new HandIcon(pw, st[1], st[2], st[3]));
      if (!b.isVisible()) b.setVisible(true);
      // the figures spelled out (Fable review U10): "Ottoman: 6 cards, 0 Home cards, admin rating 2"
      b.setToolTipText("<html><b>" + pw + ": " + st[1] + " card" + ("1".equals(st[1]) ? "" : "s") + ", " + st[2] + " Home card" + ("1".equals(st[2]) ? "" : "s")
                       + (adm.isEmpty() ? "" : ", admin rating " + adm) + "</b><br>" + st[0] + ".</html>");
    }
  }

  /** The tooltips of the windows' buttons that show an icon alone (Mark, 2026-12-12: no text where the icon says it). */
  static final java.util.Map<String, String> TIPS = java.util.Map.of(
      "Power Cards", "The six power cards: keys held, VP, rulers, Home cards played",
      "Religious Struggle", "The Religious Struggle card: Protestant spaces, translations, St Peter's",
      "Force Pool", "The force pool: the units and leaders not on the map (5)",
      "Cards", "The card table: the deck, the discard pile and cards out of play");

  /** The less used buttons, moved into the "More" menu so the toolbar fits one row of a 13" laptop (Mark, 2026-12-12):
   *  the charts, the piece palette, notes, dice, retire, the Victory record and turn-based play. */
  private static JButton more;
  private static final java.util.Map<AbstractButton, String> MORE = new LinkedHashMap<>();

  /** The launch button of a Vassal toolbar component, if it has one. */
  private static AbstractButton launch(Object o) {
    for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
      for (String f : new String[] {"launch", "retireButton", "launchButton"}) {
        try {
          final java.lang.reflect.Field fd = c.getDeclaredField(f);
          fd.setAccessible(true);
          if (fd.get(o) instanceof AbstractButton) return (AbstractButton) fd.get(o);
        }
        catch (ReflectiveOperationException | RuntimeException e) { /* not this one */ }
      }
    }
    return null;
  }

  private static void gatherMore(Container bar) {
    final GameModule gm = GameModule.getGameModule();
    final java.util.Map<AbstractButton, String> found = new LinkedHashMap<>();
    for (VASSAL.build.module.ChartWindow w : gm.getAllDescendantComponentsOf(VASSAL.build.module.ChartWindow.class)) { final AbstractButton b = launch(w); if (b != null) found.put(b, "Reference Card"); fit(w); }
    for (VASSAL.build.module.PieceWindow w : gm.getAllDescendantComponentsOf(VASSAL.build.module.PieceWindow.class)) { final AbstractButton b = launch(w); if (b != null && b.getParent() == bar) found.put(b, "Pieces: the counter palette"); }
    if (VictoryRecord.button() != null) found.put(VictoryRecord.button(), "Victory record and luck");
    for (VASSAL.build.module.NotesWindow w : gm.getAllDescendantComponentsOf(VASSAL.build.module.NotesWindow.class)) { final AbstractButton b = launch(w); if (b != null) found.put(b, "Notes"); }
    for (VASSAL.build.module.DiceButton w : gm.getAllDescendantComponentsOf(VASSAL.build.module.DiceButton.class)) { final AbstractButton b = launch(w); if (b != null) found.put(b, "Roll dice (outside the rules)"); }
    for (Component c : bar.getComponents()) {
      if (!(c instanceof AbstractButton)) continue;
      for (java.awt.event.ActionListener l : ((AbstractButton) c).getActionListeners())
        if (l.getClass().getName().startsWith("vbase.room.")) found.put((AbstractButton) c, null);   // its own text: "Turn-based…"
    }
    for (VASSAL.build.module.PlayerRoster w : gm.getAllDescendantComponentsOf(VASSAL.build.module.PlayerRoster.class)) { final AbstractButton b = launch(w); if (b != null) found.put(b, null); }
    MORE.clear();
    MORE.putAll(found);
  }

  /** The Reference Card window opens as wide as the card, as tall as the screen allows (Mark, 2026-12-12). */
  private static final java.util.Set<Object> FITTED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

  private static void fit(VASSAL.build.module.ChartWindow w) {
    if (!FITTED.add(w)) return;
    try {
      final java.lang.reflect.Field f = VASSAL.build.module.ChartWindow.class.getDeclaredField("frame");
      f.setAccessible(true);
      final java.awt.Window frame = (java.awt.Window) f.get(w);
      if (frame == null) return;
      frame.addComponentListener(new java.awt.event.ComponentAdapter() {
        @Override public void componentShown(java.awt.event.ComponentEvent e) {
          javax.swing.SwingUtilities.invokeLater(() -> {
            frame.pack();
            final java.awt.Rectangle screen = frame.getGraphicsConfiguration() != null
              ? frame.getGraphicsConfiguration().getBounds() : new java.awt.Rectangle(java.awt.Toolkit.getDefaultToolkit().getScreenSize());
            final Dimension d = frame.getSize();
            final int bar = javax.swing.UIManager.getInt("ScrollBar.width") > 0 ? javax.swing.UIManager.getInt("ScrollBar.width") : 16;
            final boolean tall = d.height > screen.height - 60;
            frame.setSize(Math.min(d.width + (tall ? bar + 2 : 0), screen.width), Math.min(d.height, screen.height - 60));
            if (frame.getY() + frame.getHeight() > screen.y + screen.height) frame.setLocation(frame.getX(), screen.y + 30);
          });
        }
      });
    }
    catch (ReflectiveOperationException | RuntimeException e) { /* Vassal's own size then */ }
  }

  private static void showMore() {
    final javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
    for (java.util.Map.Entry<AbstractButton, String> e : MORE.entrySet()) {
      final AbstractButton b = e.getKey();
      String text = e.getValue() != null ? e.getValue() : b.getText();
      if (text == null || text.isEmpty()) text = b.getToolTipText();
      if (text == null || text.isEmpty()) continue;
      final javax.swing.JMenuItem it = new javax.swing.JMenuItem(text.replaceAll("<[^>]*>", " ").trim(), b.getIcon());
      it.setToolTipText(b.getToolTipText());
      it.setEnabled(b.isEnabled());
      it.addActionListener(a -> b.doClick());
      m.add(it);
    }
    m.show(more, 0, more.getHeight());
  }

  /** Keeps the less used buttons off the bar (Vassal shows them again now and then). */
  static void hideMore() {
    for (AbstractButton b : MORE.keySet()) if (b.isVisible()) b.setVisible(false);
  }

  /** One height and even gaps for every button on the toolbar (Mark, 2026-12-12). */
  static void standardise() {
    final Container bar = GameModule.getGameModule().getToolBar();
    if (more == null && !BUTTONS.isEmpty()) {
      more = new JButton("More \u25BE");
      more.setFocusable(false);
      more.setToolTipText("The less used windows and tools: charts, pieces, notes, dice, the Victory record, retire");
      more.addActionListener(e -> showMore());
      bar.add(more);
    }
    if (more != null) { gatherMore(bar); hideMore(); }
    for (java.util.Map.Entry<String, String> t : TIPS.entrySet()) {
      final Map m = Map.getMapById(t.getKey()) != null ? Map.getMapById(t.getKey()) : Engine.map(t.getKey());
      if (m != null && m.getLaunchButton() != null) m.getLaunchButton().setToolTipText(t.getValue());
    }
    if (bar.getLayout() instanceof java.awt.FlowLayout) ((java.awt.FlowLayout) bar.getLayout()).setHgap(GAP);
    for (Component c : bar.getComponents()) size(c);
    bar.revalidate();
    final javax.swing.JPanel row = Guide.statusRow();
    if (row != null) { for (Component c : row.getComponents()) size(c); row.revalidate(); }
  }

  private static void size(Component c) {
    if (c instanceof AbstractButton) {
      final AbstractButton b = (AbstractButton) c;
      b.setMargin(new java.awt.Insets(2, 6, 2, 6));
      b.setPreferredSize(null);
      final Dimension d = b.getPreferredSize();
      // a button whose text changes keeps one width (Mark, 2026-12-12: no buttons jumping about)
      final Object fixed = b.getClientProperty("his.fixedWidth");
      final Dimension want = new Dimension(fixed instanceof Integer ? (Integer) fixed : Math.max(d.width, HEIGHT), HEIGHT);
      b.setPreferredSize(want);
      b.setMinimumSize(want);
      b.setMaximumSize(want);
    }
    else if (c instanceof javax.swing.JPanel) for (Component k : ((Container) c).getComponents()) size(k);
  }

  /** A power's key at a height, drawn sharp on high-density screens (the picture is made at twice the size). */
  static Icon keyIcon(String pw, int height) {
    final java.awt.Image im = key(pw, height * 2);
    return new Icon() {
      @Override public int getIconWidth() { return im == null ? height : Math.max(1, im.getWidth(null) / 2); }
      @Override public int getIconHeight() { return height; }
      @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
        if (im == null) return;
        final Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(im, x, y, getIconWidth(), height, null);
        g.dispose();
      }
    };
  }

  /** The key pictures of the powers (the Protestant has no key: the Luther rose of its hand marker), at a height. */
  private static final java.util.Map<String, java.awt.Image> KEYS = new java.util.HashMap<>();

  static java.awt.Image key(String pw, int height) {
    return KEYS.computeIfAbsent(pw + "@" + height, k -> {
      try {
        // the hand marker's picture: the key's motif, larger, with the power's colour round it (Mark, 2026-12-12:
        // "as large as possible whilst retaining a visible border"); Protestant always used it
        final String name = pw + "_hand.svg";
        final VASSAL.tools.imageop.ImageOp src = VASSAL.tools.imageop.Op.load(name);
        final int h0 = src.getHeight();
        if (h0 <= 0) return null;
        return VASSAL.tools.imageop.Op.scale(src, height / (double) h0).getImage();
      }
      catch (Exception e) { return null; }
    });
  }

  /** The button face: the faction's colour, its name, the cards in hand, the Home cards, the pass mark. */
  static final class HandIcon implements Icon {
    private final String pw, cards, home, mark;

    private final String admin;

    HandIcon(String pw, String cards, String home, String mark) {
      this.pw = pw; this.cards = cards; this.home = home; this.mark = mark;
      this.admin = Engine.prop("Ruler " + pw).isEmpty() ? "" : String.valueOf(Engine.ruler(pw).admin);   // blank before set-up
    }

    @Override public int getIconWidth() { return 98; }
    @Override public int getIconHeight() { return HEIGHT - 8; }

    @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
      final Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      final Color bg = COLOR.getOrDefault(pw, Color.GRAY);
      final Color fg = (bg.getRed() * 299 + bg.getGreen() * 587 + bg.getBlue() * 114) / 1000 > 150 ? Color.BLACK : Color.WHITE;
      final int w = getIconWidth(), h = getIconHeight();
      g.setColor(bg);
      g.fillRoundRect(x, y, w, h, 6, 6);
      g.setColor(bg.darker());
      g.drawRoundRect(x, y, w - 1, h - 1, 6, 6);
      // the power's picture (Mark, 2026-12-12: its picture, not its name; as large as the button allows), sharp
      final java.awt.Image key = key(pw, 2 * h);
      int kw = h;
      if (key != null) {
        kw = key.getWidth(null) / 2;
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(key, x, y, kw, h, null);
      }
      else {
        g.setColor(fg);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
        g.drawString(pw.length() > 4 ? pw.substring(0, 4) : pw, x + 2, y + h / 2 + 4);
      }
      // key | cards | a column: a house and the Home cards over "A:" and the ruler's admin rating; "may pass" (two
      // lines) once the power may pass, "passed" once it has (Mark, 2026-12-12)
      g.setColor(fg);
      final int base = y + h - 4;
      int tx = x + kw + 4;
      g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
      g.drawString(cards, tx, base);
      tx += g.getFontMetrics().stringWidth(cards) + 5;
      final Font small = new Font(Font.SANS_SERIF, Font.BOLD, 10);
      g.setFont(small);
      final int top = y + 11, bottom = y + h - 2;
      if ("may".equals(mark) || "passed".equals(mark)) {
        g.drawString("may".equals(mark) ? "may" : "has", tx, top);
        g.drawString("may".equals(mark) ? "pass" : "passed", tx, bottom);
      }
      else {
        // a house (Home cards)
        final int hx = tx, hy = top - 8;
        g.setStroke(new BasicStroke(1.3f));
        g.drawPolyline(new int[] {hx, hx + 4, hx + 8}, new int[] {hy + 4, hy, hy + 4}, 3);
        g.drawRect(hx + 1, hy + 4, 6, 5);
        g.drawString(home, hx + 11, top);
        if (!admin.isEmpty()) g.drawString("A:" + admin, tx, bottom);
      }
      g.dispose();
    }
  }
}
