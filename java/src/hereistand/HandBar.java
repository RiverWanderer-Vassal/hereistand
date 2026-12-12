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
    SHOWN.clear();
  }

  private static Map handMap(String pw) { return Map.getMapById(pw + " hand") != null ? Map.getMapById(pw + " hand") : Engine.map(pw + " hand"); }

  /** Opens the hand if this player may see it; else says so, with what is public. */
  private static void open(String pw) {
    final Map m = handMap(pw);
    if (m != null && m.getLaunchButton() != null && m.getLaunchButton().isEnabled()) { m.getLaunchButton().doClick(); return; }
    GameModule.getGameModule().warn("The " + pw + " hand is seen only by its player (6.2): " + state(pw)[0] + ".");
  }

  /** {tooltip summary, cards, home, pass mark ("may", "passed", "")}. */
  static String[] state(String pw) {
    final List<GamePiece> h = new ArrayList<>(Cards.hand(pw));
    h.removeIf(p -> "Diplomacy".equals(String.valueOf(p.getProperty("CardType"))));   // a separate hand (Two-Player 6.2)
    int home = 0;
    for (GamePiece p : h) if (Data.HOME.containsKey(Engine.cardNumber(p))) home++;
    final boolean mine = Engine.myPowers().contains(pw);
    final Data.Ruler r = Engine.ruler(pw);
    String mark = "";
    String why;
    if (passed(pw)) { mark = "passed"; why = Data.The(pw) + " has passed (11)"; }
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
    final boolean on = GameModule.getGameModule().getGameState().isGameStarted();
    for (java.util.Map.Entry<String, JButton> e : BUTTONS.entrySet()) {
      final String pw = e.getKey();
      final JButton b = e.getValue();
      final boolean show = on && Engine.players().contains(pw);
      if (b.isVisible() != show) b.setVisible(show);
      final Map m = handMap(pw);
      if (m != null && m.getLaunchButton() != null && m.getLaunchButton().isVisible()) m.getLaunchButton().setVisible(false);
      if (!show) continue;
      final String[] st;
      try { st = state(pw); } catch (RuntimeException x) { continue; }
      final String key = String.join("|", st);
      if (key.equals(SHOWN.get(pw))) continue;
      SHOWN.put(pw, key);
      b.setIcon(new HandIcon(pw, st[1], st[2], st[3]));
      b.setToolTipText("<html>The " + pw + " hand: " + st[0] + ".<br>Big number: cards in hand. H: Home cards still in hand."
                       + "<br>Green tick: may pass now. Ring: has passed.</html>");
    }
  }

  /** The tooltips of the windows' buttons that show an icon alone (Mark, 2026-12-12: no text where the icon says it). */
  static final java.util.Map<String, String> TIPS = java.util.Map.of(
      "Power Cards", "The six power cards: keys held, VP, rulers, Home cards played",
      "Religious Struggle", "The Religious Struggle card: Protestant spaces, translations, St Peter's",
      "Force Pool", "The force pool: the units and leaders not on the map (5)",
      "Cards", "The card table: the deck, the discard pile and cards out of play");

  /** One height and even gaps for every button on the toolbar (Mark, 2026-12-12). */
  static void standardise() {
    final Container bar = GameModule.getGameModule().getToolBar();
    for (java.util.Map.Entry<String, String> t : TIPS.entrySet()) {
      final Map m = Map.getMapById(t.getKey()) != null ? Map.getMapById(t.getKey()) : Engine.map(t.getKey());
      if (m != null && m.getLaunchButton() != null) m.getLaunchButton().setToolTipText(t.getValue());
    }
    if (bar.getLayout() instanceof java.awt.FlowLayout) ((java.awt.FlowLayout) bar.getLayout()).setHgap(GAP);
    for (Component c : bar.getComponents()) size(c);
    bar.revalidate();
  }

  private static void size(Component c) {
    if (c instanceof AbstractButton) {
      final AbstractButton b = (AbstractButton) c;
      b.setMargin(new java.awt.Insets(2, 6, 2, 6));
      b.setPreferredSize(null);
      final Dimension d = b.getPreferredSize();
      final Dimension want = new Dimension(Math.max(d.width, HEIGHT), HEIGHT);
      b.setPreferredSize(want);
      b.setMinimumSize(want);
      b.setMaximumSize(want);
    }
    else if (c instanceof javax.swing.JPanel) for (Component k : ((Container) c).getComponents()) size(k);
  }

  /** The button face: the faction's colour, its name, the cards in hand, the Home cards, the pass mark. */
  static final class HandIcon implements Icon {
    private final String pw, cards, home, mark;

    HandIcon(String pw, String cards, String home, String mark) { this.pw = pw; this.cards = cards; this.home = home; this.mark = mark; }

    @Override public int getIconWidth() { return 74; }
    @Override public int getIconHeight() { return HEIGHT - 10; }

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
      g.setColor(fg);
      g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
      g.drawString(pw.length() > 4 ? pw.substring(0, 4) : pw, x + 4, y + h / 2 + 4);
      g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
      final FontMetrics fm = g.getFontMetrics();
      g.drawString(cards, x + 34 - fm.stringWidth(cards) / 2, y + h / 2 + 5);
      if (!"0".equals(home)) {
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 9));
        g.drawString("H" + home, x + 44, y + h - 4);
      }
      final int r = 12, cx = x + w - r - 3, cy = y + (h - r) / 2;
      if ("may".equals(mark)) {
        g.setColor(Color.WHITE);
        g.fillOval(cx - 1, cy - 1, r + 2, r + 2);
        g.setColor(new Color(0x1b, 0x8a, 0x2e));
        g.fillOval(cx, cy, r, r);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(2f));
        g.drawPolyline(new int[] {cx + 3, cx + 5, cx + 9}, new int[] {cy + 6, cy + 9, cy + 3}, 3);
      }
      else if ("passed".equals(mark)) {
        g.setColor(fg);
        g.setStroke(new BasicStroke(2f));
        g.drawOval(cx, cy, r, r);
      }
      g.dispose();
    }
  }
}
