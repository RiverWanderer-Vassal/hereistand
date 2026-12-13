// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.room;

import VASSAL.Info;
import VASSAL.build.GameModule;
import VASSAL.build.module.Chatter;
import VASSAL.build.module.GameComponent;
import VASSAL.build.module.GameState;
import VASSAL.build.module.GlobalOptions;
import VASSAL.build.module.PlayerRoster;
import VASSAL.command.Command;
import VASSAL.command.CommandEncoder;
import VASSAL.configure.StringConfigurer;
import VASSAL.tools.BrowserSupport;
import VASSAL.tools.SequenceEncoder;
import vbase.fair.DiceService;
import vbase.fair.FairPlay;

import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.net.http.WebSocket;
import java.text.MessageFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Turn-based play on the server for any module (docs/rooms.md): the game's moves are kept in a room on the Fair Play
 * service, so players take turns without swapping files, see each other's moves live when both are in, and get a
 * Discord note when it is their move.
 *
 * <p>What travels is Vassal's own commands: every command this player makes passes through the logger
 * ({@link LogTap}) and is sent to the room; every other computer applies it and logs it, as if it had come over
 * Vassal's server. The room starts from the game as it stood when it was opened (a saved game, its first actions).
 * The module only says whose decision comes next ({@link Host#awaiting()}); the room lets only that side move.
 *
 * <pre>  TurnBased.start(host);   // once, from addTo, after FairPlay.start (they share the game's record)</pre>
 *
 * Bot games are never turn-based: they stay on one computer.
 */
public final class TurnBased implements GameComponent, CommandEncoder {
  /** What the module tells turn-based play. */
  public interface Host {
    /** The module's label on the service (as for Fair Play), e.g. "Waterloo200". */
    String serviceModule();
    /** The side whose decision comes next (a roster side), or null when the game is over. */
    String awaiting();
    /** The scenario, for the room and the Discord notes; never a player's name. */
    default String label() { return GameModule.getGameModule().getGameName(); }
    /** The sides players take (default: the roster's sides other than solitaire and observers). */
    default List<String> sides() {
      final List<String> out = new ArrayList<>();
      final PlayerRoster r = GameModule.getGameModule().getPlayerRoster();
      if (r != null) for (String s : r.getUntranslatedSides()) if (!PlayerRoster.isSoloSide(s) && !"Observer".equalsIgnoreCase(s)) out.add(s);
      return out;
    }
    /** The turn as the game counts it (a turn-scoped answer lapses when it changes); null if none. */
    default String turn() { return null; }
    /** True when a bot plays a side here: such games can't be turn-based. */
    default boolean bot() { return false; }
    /** The game's own words for a key (translations), or null for the English built in. */
    default String text(String key, Object... args) { return null; }
  }

  static final String PREFIX = "vbase.room\t";
  static final String PREF_GAMES = "vbase.room.games";
  private static final int FLUSH_MILLIS = 1500;

  static TurnBased running;

  final Host host;
  private final ExecutorService net = Executors.newSingleThreadExecutor(r -> { final Thread t = new Thread(r, "vbase turn-based"); t.setDaemon(true); return t; });
  private StringConfigurer games;
  private Identity identity;

  /** The room game open now (null: none), this computer's seat in it, and how many of its actions are applied here. */
  String game, seat;
  int applied;
  /** The highest action number this computer has sent (its own actions come back live: they are skipped). */
  int sent;
  RoomLink link;
  RoomLink.SeatToken token;
  RoomLink.State last;
  volatile boolean applying;
  private volatile WebSocket socket;
  private final Frames.Assembler incoming = new Frames.Assembler();
  private final List<Command> outbox = new ArrayList<>();
  private final Deque<String> held = new ArrayDeque<>();
  private Timer flush;
  private JButton button;
  /** seat id to side, for this game's sides. */
  final Map<String, String> sideOf = new LinkedHashMap<>();

  TurnBased(Host host) { this.host = host; }

  /** Starts turn-based play, once: the toolbar button, the saved state, the logger hook. Nothing in the Editor. */
  public static void start(Host host) {
    if (running != null || host == null) return;
    final GameModule gm = GameModule.getGameModule();
    if (gm == null) return;
    final TurnBased t = new TurnBased(host);
    gm.addCommandEncoder(t);
    gm.getGameState().addGameComponent(t);
    running = t;
    FairPlay.alsoSecure(TurnBased::active);
    vbase.sealed.Sealed.alsoWanted(TurnBased::active);
    if (gm.isEditorOpen()) return;
    LogTap.listen(TurnBased::logged);
    t.games = new StringConfigurer(PREF_GAMES, null, "");
    gm.getPrefs().addOption(null, t.games);
    t.flush = new Timer(FLUSH_MILLIS, e -> t.flushNow());
    t.flush.setRepeats(false);
    t.button = new JButton(t.t("tb.button"));
    t.button.setToolTipText(t.t("tb.tip"));
    t.button.addActionListener(e -> t.menu().show(t.button, 0, t.button.getHeight()));
    if (gm.getToolBar() != null) gm.getToolBar().add(t.button);
    SwingUtilities.invokeLater(t::toolsMenu);
    DiceService.signInWindow = () -> SwingUtilities.invokeLater(t::discordNotes);
  }

  /** Tools > Turn-based games… and Sign in with Discord…, below Vassal's dividing line, as in the C&C UE modules. */
  void toolsMenu() {
    final JMenuItem games = new JMenuItem(t("tb.tools.games"));
    games.setToolTipText(t("tb.tools.gamesTip"));
    games.addActionListener(e -> {
      final java.awt.Component near = button != null && button.isShowing() ? button : GameModule.getGameModule().getPlayerWindow().getContentPane();
      menu().show(near, 0, near == button ? button.getHeight() : 0);
    });
    final JMenuItem notes = new JMenuItem(t("tb.tools.discord"));
    notes.setToolTipText(t("tb.tools.discordTip"));
    notes.addActionListener(e -> discordNotes());
    vbase.ui.ToolsMenu.add(java.util.Arrays.asList(games, notes));
  }

  /**
   * Starts the open game as turn-based without dialogs (a module's own start screen, tests): this player takes side,
   * days is the move timer (0: none); done gets the message for the player, on the event thread.
   */
  public static void startGame(String side, double days, java.util.function.Consumer<String> done) {
    final TurnBased t = running;
    if (t != null) t.start(side, days, done == null ? m -> { } : done);
  }

  /** Joins the game with this code on this side's seat without dialogs; done gets null when joined, or why not. */
  public static void joinGame(String code, String side, java.util.function.Consumer<String> done) {
    final TurnBased t = running;
    if (t != null) t.join(code, side == null ? null : seatId(side), done == null ? m -> { } : done);
  }

  /** The open turn-based game's code, or null. */
  public static String code() { final TurnBased t = running; return t == null ? null : t.game; }

  /** How many of the room's actions this computer has applied (tests). */
  public static int applied() { final TurnBased t = running; return t == null ? 0 : t.applied; }

  /** Sends what is waiting now rather than after the pause (tests; a module about to close). */
  public static void flushPending() { final TurnBased t = running; if (t != null) t.flushNow(); }

  /** Reads the room again (Fetch the latest moves). */
  public static void fetch() { final TurnBased t = running; if (t != null) t.resync(); }

  /** Whether the game open now is a turn-based game on the server. */
  public static boolean active() { final TurnBased t = running; return t != null && t.game != null; }
  /** Whether the commands being executed now came from the room (the opponent's moves, or the start when joining), not from this player: an Undo record, for one, leaves them out. */
  public static boolean applying() { final TurnBased t = running; return t != null && t.applying; }

  // ------------------------------------------------------------ the pending-moves badge (vbase.pending)

  private static volatile String badgeSource, badgeLabel;
  private static Timer badgeTimer;
  /** The helper's source for every module's turn-based games, from the service (one key per computer). */
  public static final String SHARED_SOURCE = "turnbased";
  static final String SHARED_LABEL = "Turn-based games";

  /**
   * Feeds the pending-moves badge with the player's turn-based games: the module calls it while the player has the
   * badge on (it is off by default), and with a null source when they turn it off (then {@code Pending.remove(source)}
   * clears the module's own list).
   * <p>Signed in with Discord, the helper asks the service for every module's games at once (source
   * {@link #SHARED_SOURCE}, one read-only key per computer, every five minutes while the player has unfinished games),
   * and this module only asks it to ask now: when it starts and after each move. Not signed in (or on a service without
   * the waiting list), the module reports the game open here under its own source, at once, after each move and every
   * five minutes. Built for the service's free plan (Cloudflare load review, 13 Dec 2026): no request per module per
   * five minutes.
   */
  public static synchronized void badge(String source, String label) {
    badgeSource = source; badgeLabel = label == null ? source : label;
    if (badgeTimer != null) { badgeTimer.stop(); badgeTimer = null; }
    if (source == null) return;
    badgeTimer = new Timer(5 * 60 * 1000, e -> { final TurnBased t = running; if (t != null && badgeSource != null) t.net.execute(() -> t.badgeNow(false)); });
    badgeTimer.start();
    badge();
  }

  /** Sends the badge list again (a game opened, a move); nothing unless the module turned the badge on. */
  static void badge() { final TurnBased t = running; if (t != null && badgeSource != null) t.net.execute(() -> t.badgeNow(true)); }

  /** On the network thread. ask: a move or a start (the helper asks the service now); false: the five-minute timer. */
  void badgeNow(boolean ask) {
    final String source = badgeSource, label = badgeLabel;
    if (source == null) return;
    final String base = DiceService.url.replaceAll("/+$", "");
    if (vbase.pending.Pending.serverWorks(SHARED_SOURCE)) {
      if (ask) vbase.pending.Pending.refresh(SHARED_SOURCE);
      vbase.pending.Pending.report(source, label, new ArrayList<>());   // the shared list holds this module's games
      return;
    }
    try {
      // signed in with Discord (the key needs it): the helper asks the service itself from now on
      final String key = RoomLink.Players.waitKey(DiceService.url, identity().notesSecret());
      vbase.pending.Pending.server(SHARED_SOURCE, SHARED_LABEL, base + "/players/waiting", 300, java.util.Map.of("Authorization", "Bearer " + key));
      vbase.pending.Pending.report(source, label, new ArrayList<>());
      return;
    }
    catch (Exception notSignedIn) {
      // not signed in, an older service or no network: the game open here, which this computer knows itself
    }
    final List<vbase.pending.Entry> out = new ArrayList<>();
    final String g = game, mine = sideOf.get(seat), next = host.awaiting();
    if (g != null && next != null && next.equals(mine)) {
      out.add(new vbase.pending.Entry(g, label, host.label(), "", System.currentTimeMillis(),
        base + "/turn-based?m=" + enc(host.serviceModule()) + "&g=" + enc(g)));
    }
    vbase.pending.Pending.report(source, label, out);
  }

  private static String enc(String s) { return java.net.URLEncoder.encode(s == null ? "" : s, java.nio.charset.StandardCharsets.UTF_8); }


  /** For the Discord status: "Turn-based · your move" or "Turn-based · waiting for French", or null when not one. */
  public static String status() {
    final TurnBased t = running;
    if (t == null || t.game == null) return null;
    final String next = t.host.awaiting();
    if (next == null) return t.t("tb.status.over");
    return next.equals(t.sideOf.get(t.seat)) ? t.t("tb.status.mine") : t.t("tb.status.waiting", next);
  }

  // ------------------------------------------------------------ the logger hook: this player's commands go to the room

  static void logged(Command c) {
    final TurnBased t = running;
    if (t == null || t.game == null || t.seat == null || t.applying || c == null || c.isNull()) return;
    final GameModule gm = GameModule.getGameModule();
    if (gm.getBasicLogger() != null && gm.getBasicLogger().isReplaying()) return;
    if (c instanceof StateCommand) return;
    t.outbox.add(c);
    if (t.flush != null) t.flush.restart();
  }

  /** Sends what this player has made since the last send, as one move (in parts if it is long). On the event thread. */
  void flushNow() {
    if (game == null || seat == null) { outbox.clear(); return; }
    if (!outbox.isEmpty()) {
      Command all = null;
      for (Command c : outbox) all = all == null ? c : all.append(c);
      outbox.clear();
      held.add(GameModule.getGameModule().encode(all));
    }
    if (held.isEmpty()) return;
    final String nextSide = host.awaiting();
    final RoomLink.Awaiting next = nextSide == null ? null : new RoomLink.Awaiting(seatId(nextSide), "turn", host.turn());
    final List<String> texts = new ArrayList<>(held);
    held.clear();
    final RoomLink l = link; final String s = seat; final RoomLink.SeatToken tk = token;
    net.execute(() -> {
      for (int i = 0; i < texts.size(); i++) {
        final List<String> parts = Frames.split(Frames.COMMANDS, texts.get(i));
        try {
          for (int p = 0; p < parts.size(); p++) {
            final boolean lastPart = i == texts.size() - 1 && p == parts.size() - 1;
            final int n = Math.max(applied, sent) + 1;
            l.send(s, tk, n, parts.get(p), false, lastPart ? next : new RoomLink.Awaiting(s, "turn", host.turn()));
            sent = n;
          }
          if (i == texts.size() - 1) badgeNow(true);
        }
        catch (Exception e) {
          // not this side's decision in the room (or no network): keep it for this player's next move
          final List<String> rest = texts.subList(i, texts.size());
          SwingUtilities.invokeLater(() -> { for (int j = rest.size() - 1; j >= 0; j--) held.addFirst(rest.get(j)); warnHeld(e); });
          return;
        }
      }
    });
  }

  private boolean warnedHeld;
  private void warnHeld(Exception e) {
    if (warnedHeld) return;
    warnedHeld = true;
    if (e instanceof DiceService.Refused && ((DiceService.Refused) e).banned()) { warn(t("tb.banned")); return; }
    warn(e instanceof DiceService.Refused && ((DiceService.Refused) e).status == 409 ? t("tb.warn.held") : t("tb.warn.offline"));
  }

  // ------------------------------------------------------------ the other players' moves

  /** Applies room actions after {@link #applied}, in order. On the event thread. */
  void apply(List<RoomLink.Action> actions) {
    for (RoomLink.Action a : actions) {
      if (a.n <= applied) continue;
      if (a.n != applied + 1) { resync(); return; }
      if (a.n <= sent && seat != null && seat.equals(a.seat)) { applied = a.n; continue; }   // our own, back from the room
      try {
        final Frames.Payload p = Frames.ours(a.action) ? incoming.add(a.action) : null;
        if (p != null && p.kind == Frames.COMMANDS) execute(p.text());
      }
      catch (RuntimeException e) {
        warn(t("tb.warn.bad", a.n));
      }
      applied = a.n;
      if (a.awaiting != null && seat != null && seat.equals(a.awaiting.seat)) { warnedHeld = false; if (!held.isEmpty()) flushNow(); }
    }
    refresh();
    if (!actions.isEmpty()) badge();
  }

  private void execute(String encoded) {
    final GameModule gm = GameModule.getGameModule();
    final Command c = gm.decode(encoded);
    if (c == null) return;
    applying = true;
    try { c.execute(); gm.getLogger().log(c); }
    finally { applying = false; }
  }

  /** Reads everything after what is applied here (after a gap, or on opening the game). */
  void resync() {
    final RoomLink l = link; final String s = seat; final RoomLink.SeatToken tk = token; final int from = applied;
    if (l == null) return;
    net.execute(() -> {
      try {
        final RoomLink.State st = l.state();
        final List<RoomLink.Action> as = s == null ? l.actions(from) : l.actions(from, s, tk);
        SwingUtilities.invokeLater(() -> { last = st; apply(as); });
      }
      catch (Exception e) { SwingUtilities.invokeLater(() -> warn(t("tb.warn.offline"))); }
    });
  }

  /** Follows the room live while the game is open. */
  void goLive() {
    final RoomLink l = link; final String s = seat; final RoomLink.SeatToken tk = token;
    if (l == null) return;
    net.execute(() -> {
      try {
        socket = l.live(s, tk, m -> SwingUtilities.invokeLater(() -> onLive(m)), err -> socket = null);
      }
      catch (Exception e) { socket = null; }
    });
  }

  void onLive(Map<?, ?> m) {
    final Object type = m.get("type");
    if ("action".equals(type)) {
      final RoomLink.Action a = RoomLink.actionOf(m);
      if (a.n == applied + 1) apply(java.util.Collections.singletonList(a)); else if (a.n > applied) resync();
    }
    else if ("state".equals(type)) { last = RoomLink.stateOf(m); refresh(); }
    else if ("takeback".equals(type)) resync();
  }

  private void stopLive() {
    final WebSocket w = socket;
    socket = null;
    if (w != null) try { w.sendClose(WebSocket.NORMAL_CLOSURE, "closed"); } catch (RuntimeException ignored) { }
  }

  // ------------------------------------------------------------ starting, joining and resuming

  /** Starts the open game as a turn-based game: a room, this player's seat, the game as it stands now. */
  void startRoom() {
    final GameModule gm = GameModule.getGameModule();
    if (!gm.getGameState().isGameStarted() || game != null) return;
    if (host.bot()) { info(t("tb.bot")); return; }
    final List<String> sides = host.sides();
    if (sides.size() < 2) { info(t("tb.fewSides")); return; }
    final JComboBox<String> mine = new JComboBox<>(sides.toArray(new String[0]));
    final String my = PlayerRoster.getMySide();
    if (my != null && sides.contains(my)) mine.setSelectedItem(my);
    final String[] timers = {t("tb.timer.none"), t("tb.timer.days", 1), t("tb.timer.days", 3), t("tb.timer.days", 7)};
    final JComboBox<String> timer = new JComboBox<>(timers);
    final JPanel p = new JPanel(new java.awt.GridLayout(0, 1, 4, 4));
    p.add(new javax.swing.JLabel(t("tb.start.side"))); p.add(mine);
    p.add(new javax.swing.JLabel(t("tb.start.timer"))); p.add(timer);
    if (JOptionPane.showConfirmDialog(window(), p, t("tb.start.title"), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
    final String side = (String) mine.getSelectedItem();
    final double days = new double[] {0, 1, 3, 7}[timer.getSelectedIndex()];
    start(side, days, this::info);
  }

  /**
   * Starts the open game as a turn-based game with this player on side, and a move timer of days (0: none). done gets
   * the message for the player (on the event thread). On the event thread.
   */
  void start(String side, double days, java.util.function.Consumer<String> done) {
    final GameModule gm = GameModule.getGameModule();
    if (!LogTap.ensure()) { done.accept(t("tb.warn.tap")); return; }
    final List<String> sides = host.sides();
    final Map<String, String> seats = new LinkedHashMap<>();
    sideOf.clear();
    for (String s : sides) { seats.put(seatId(s), seatId(s)); sideOf.put(seatId(s), s); }
    final String first = host.awaiting();
    final String mySeat = seatId(side);
    // the game as it stands, as Vassal sends it to a player who joins a live game (Synchronize); no save dialog
    final byte[] start;
    try { start = gm.encode(gm.getGameState().getRestoreCommand()).getBytes(java.nio.charset.StandardCharsets.UTF_8); }
    catch (RuntimeException e) { done.accept(t("tb.warn.save")); return; }
    final String engine = engine(), label = label();
    final String fairGame = FairPlay.gameId();
    net.execute(() -> {
      try {
        final String g = fairGame != null ? fairGame : DiceService.newGame(host.serviceModule(), label);
        final RoomLink l = new RoomLink(g);
        final RoomLink.SeatToken tk = identity().seatToken(g);
        // the starting position is the room's first actions, from this seat, so this seat moves first in the room
        l.open(engine, label, seats, mySeat, days);
        l.claim(mySeat, tk, playerName(), RoomLink.Notes.hash(identity().notesSecret()));
        final List<String> parts = Frames.split(Frames.START, start);
        final String nextSeat = first == null ? mySeat : seatId(first);
        for (int i = 0; i < parts.size(); i++) {
          l.send(mySeat, tk, i + 1, parts.get(i), false, new RoomLink.Awaiting(i == parts.size() - 1 ? nextSeat : mySeat, "turn", host.turn()));
        }
        SwingUtilities.invokeLater(() -> {
          game = g; seat = mySeat; link = l; token = tk; applied = parts.size(); sent = parts.size();
          remember(g, mySeat);
          FairPlay.useGame(g);
          goLive(); refresh(); badge();
          gm.warn(t("tb.started.log", side));
          try { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(g), null); }
          catch (RuntimeException ignored) { }
          done.accept(t("tb.started", g));
        });
      }
      catch (DiceService.Refused e) {
        SwingUtilities.invokeLater(() -> {
          if (e.banned()) done.accept(t("tb.banned"));
          else if (e.signIn()) { done.accept(t("tb.signIn.needed")); discordNotes(); }
          else done.accept(t("tb.warn.startFailed", e.getMessage()));
        });
      }
      catch (Exception e) { SwingUtilities.invokeLater(() -> done.accept(t("tb.warn.startFailed", e.getMessage()))); }
    });
  }

  /** Joins a turn-based game by its code: loads the game from the room, takes a free side. */
  void joinRoom() {
    final String code = JOptionPane.showInputDialog(window(), t("tb.join.ask"), t("tb.join.title"), JOptionPane.QUESTION_MESSAGE);
    if (code == null) return;
    join(code, null, this::info);
  }

  /** Joins the game with this code, on the given seat (null: ask, or the only free one). On the event thread. */
  void join(String code, String wanted, java.util.function.Consumer<String> say) {
    final String g = code.trim().toLowerCase();
    if (!g.matches("[0-9a-f]{32}")) { say.accept(t("tb.join.badCode")); return; }
    net.execute(() -> {
      try {
        final RoomLink l = new RoomLink(g);
        final RoomLink.State st = l.state();
        if (!st.open || st.removed) { SwingUtilities.invokeLater(() -> say.accept(t("tb.join.none"))); return; }
        final List<RoomLink.Action> all = l.actions(0);
        SwingUtilities.invokeLater(() -> joined(l, st, all, wanted, say));
      }
      catch (Exception e) { SwingUtilities.invokeLater(() -> say.accept(t("tb.join.failed", e.getMessage()))); }
    });
  }

  private void joined(RoomLink l, RoomLink.State st, List<RoomLink.Action> all, String wanted, java.util.function.Consumer<String> say) {
    if (wanted == null && !engine().equals(st.engine)) {
      if (JOptionPane.showConfirmDialog(window(), t("tb.join.version", st.engine, engine()), t("tb.join.title"), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
    }
    final String mine = remembered(l.game);
    final List<String> free = new ArrayList<>();
    for (RoomLink.Seat s : st.seats) if (!s.claimed || s.seat.equals(mine)) free.add(s.seat);
    String pick = mine != null ? mine : wanted != null && free.contains(wanted) ? wanted : null;
    if (pick == null) {
      if (free.isEmpty()) { say.accept(t("tb.join.full")); return; }
      pick = free.size() == 1 ? free.get(0)
        : (String) JOptionPane.showInputDialog(window(), t("tb.join.side"), t("tb.join.title"), JOptionPane.QUESTION_MESSAGE, null, free.toArray(), free.get(0));
      if (pick == null) return;
    }
    // the starting position
    final Frames.Assembler a = new Frames.Assembler();
    Frames.Payload startPos = null;
    int k = 0;
    for (RoomLink.Action x : all) {
      k = x.n;
      startPos = a.add(x.action);
      if (startPos != null) break;
    }
    if (startPos == null || startPos.kind != Frames.START) { say.accept(t("tb.join.noStart")); return; }
    final String mySeat = pick; final int startParts = k;
    try {
      // the starting position replaces any game open here, as Vassal's Synchronize does
      game = null;
      final GameModule gm = GameModule.getGameModule();
      final Command c = gm.decode(startPos.text());
      if (c == null) throw new IllegalStateException(t("tb.join.noStart"));
      applying = true;
      try { c.execute(); } finally { applying = false; }
    }
    catch (Exception e) { say.accept(t("tb.join.failed", e.getMessage())); return; }
    sideOf.clear();
    for (RoomLink.Seat s : st.seats) sideOf.put(s.seat, sideFor(s.seat));
    game = l.game; link = l; seat = mySeat; token = identity().seatToken(l.game); applied = startParts; sent = 0; last = st;
    remember(game, seat);
    FairPlay.useGame(game);
    final RoomLink.SeatToken tk = token; final String name = playerName();
    net.execute(() -> {
      try { l.claim(mySeat, tk, name, RoomLink.Notes.hash(identity().notesSecret())); }
      catch (Exception e) {
        final boolean banned = e instanceof DiceService.Refused && ((DiceService.Refused) e).banned();
        SwingUtilities.invokeLater(() -> warn(banned ? t("tb.banned") : t("tb.join.claim", e.getMessage())));
      }
    });
    apply(all);
    takeSide(sideOf.get(mySeat));
    goLive(); badge();
    GameModule.getGameModule().warn(t("tb.joined.log", sideOf.get(mySeat)));
    say.accept(null);
  }

  /** Opens again a turn-based game loaded from a save or log on a computer that holds a seat in it. */
  private void resume(String g, int at) {
    game = g; applied = at; sent = 0;
    seat = remembered(g);
    link = new RoomLink(g);
    token = seat == null ? null : identity().seatToken(g);
    sideOf.clear();
    for (String s : host.sides()) sideOf.put(seatId(s), s);
    FairPlay.useGame(g);
    resync();
    goLive(); badge();
    refresh();
  }

  /** This player takes the side in Vassal's roster too (Vassal's own use of its id; never sent anywhere by us). */
  private void takeSide(String side) {
    final PlayerRoster r = GameModule.getGameModule().getPlayerRoster();
    if (r == null || side == null || side.equals(PlayerRoster.getMySide())) return;
    try { r.add(GameModule.getUserId(), playerName(), side); } catch (RuntimeException ignored) { }
  }

  /** Hands the move to another side when the game can't tell (a note in the log, sent with the move). */
  void passMove() {
    if (game == null || seat == null) return;
    final List<String> others = new ArrayList<>();
    for (Map.Entry<String, String> e : sideOf.entrySet()) if (!e.getKey().equals(seat)) others.add(e.getValue());
    if (others.isEmpty()) return;
    final String to = (String) JOptionPane.showInputDialog(window(), t("tb.pass.ask"), t("tb.pass.title"), JOptionPane.QUESTION_MESSAGE, null, others.toArray(), others.get(0));
    if (to == null) return;
    final GameModule gm = GameModule.getGameModule();
    final Command note = new Chatter.DisplayText(gm.getChatter(), "* " + t("tb.pass.log", sideOf.get(seat), to));
    note.execute();
    gm.getLogger().log(note);   // reaches the outbox like any step
    if (flush != null) flush.stop();
    if (!outbox.isEmpty()) {
      Command all = null;
      for (Command c : outbox) all = all == null ? c : all.append(c);
      outbox.clear();
      held.add(gm.encode(all));
    }
    final List<String> texts = new ArrayList<>(held); held.clear();
    final RoomLink l = link; final String s = seat; final RoomLink.SeatToken tk = token;
    final RoomLink.Awaiting next = new RoomLink.Awaiting(seatId(to), "turn", host.turn());
    net.execute(() -> {
      try {
        for (int i = 0; i < texts.size(); i++) {
          final List<String> parts = Frames.split(Frames.COMMANDS, texts.get(i));
          for (int p = 0; p < parts.size(); p++) {
            final boolean lastPart = i == texts.size() - 1 && p == parts.size() - 1;
            final int n = Math.max(applied, sent) + 1;
            l.send(s, tk, n, parts.get(p), false, lastPart ? next : new RoomLink.Awaiting(s, "turn", host.turn()));
            sent = n;
          }
        }
      }
      catch (Exception e) { SwingUtilities.invokeLater(() -> warn(t("tb.warn.offline"))); }
    });
  }

  /**
   * Sign in with Discord… (the C&C UE modules' "Discord notes" window): this player's Discord sign-in, and whether new
   * games and this game ping them when it is their move. The server talks to Discord; this window only shows and sets
   * the choices. Everything over the network runs off the event thread.
   */
  void discordNotes() {
    final String url = DiceService.url, secret = identity().notesSecret();
    final JPanel p = new JPanel(new java.awt.GridBagLayout());
    final java.awt.GridBagConstraints c = new java.awt.GridBagConstraints();
    c.gridx = 0; c.gridy = 0; c.anchor = java.awt.GridBagConstraints.WEST; c.insets = new java.awt.Insets(4, 4, 4, 4); c.fill = java.awt.GridBagConstraints.HORIZONTAL;
    final javax.swing.JLabel status = new javax.swing.JLabel(t("tb.discord.checking"));
    final vbase.ui.ReadableButton signIn = new vbase.ui.ReadableButton(t("tb.discord.signIn")), unlink = new vbase.ui.ReadableButton(t("tb.discord.unlink")),
        again = new vbase.ui.ReadableButton(t("tb.discord.refresh"));
    final JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
    row.add(signIn); row.add(unlink); row.add(again);
    c.gridwidth = 2; p.add(status, c); c.gridy++; p.add(row, c); c.gridy++; c.gridwidth = 1;
    final String[] modes = { t("tb.discord.modeDm"), t("tb.discord.modeNone") };
    final JComboBox<String> def = new JComboBox<>(modes);
    p.add(new javax.swing.JLabel(t("tb.discord.newGames")), c); c.gridx = 1; p.add(def, c); c.gridx = 0; c.gridy++;
    final RoomLink l = this.link; final String st = seat; final RoomLink.SeatToken tk = token;
    final JComboBox<String> here = l != null && st != null ? new JComboBox<>(new String[] { t("tb.discord.modeDefault"), modes[0], modes[1] }) : null;
    if (here != null) { p.add(new javax.swing.JLabel(t("tb.discord.thisGame")), c); c.gridx = 1; p.add(here, c); c.gridx = 0; c.gridy++; }
    c.gridwidth = 2;
    p.add(new javax.swing.JLabel("<html><body style='width:420px;color:#555'>" + t("tb.discord.about") + "</body></html>"), c);
    final boolean[] loading = { true };
    final java.util.function.Consumer<String> saveMode = mode -> net.execute(() -> {
      try { RoomLink.Notes.defaultMode(url, secret, mode); }
      catch (Exception ex) { SwingUtilities.invokeLater(() -> status.setText(t("tb.discord.failed", ex.getMessage()))); }
    });
    final Runnable load = () -> net.execute(() -> {
      try {
        final RoomLink.Notes n = RoomLink.Notes.me(url, secret);
        SwingUtilities.invokeLater(() -> {
          loading[0] = true;
          status.setText(!n.enabled ? t("tb.discord.notSetUp") : n.linked ? t("tb.discord.signedInAs", n.name != null ? n.name : n.discordName) : t("tb.discord.notLinked"));
          if (n.linked) FairPlay.retry();   // signed in: Fair Play asks the service again
          signIn.setEnabled(n.enabled && !n.linked); unlink.setEnabled(n.linked);
          final boolean none = "none".equals(n.defaultMode);
          def.setSelectedIndex(none ? 1 : 0);
          loading[0] = false;
          if (n.linked && !none && !"dm".equals(n.defaultMode)) saveMode.accept("dm");
        });
      }
      catch (Exception e) { SwingUtilities.invokeLater(() -> { status.setText(t("tb.discord.failed", e.getMessage())); signIn.setEnabled(false); unlink.setEnabled(false); }); }
    });
    signIn.addActionListener(e -> net.execute(() -> {
      try { final String u = RoomLink.Notes.linkUrl(url, secret); SwingUtilities.invokeLater(() -> { BrowserSupport.openURL(u); status.setText(t("tb.discord.linkOpened")); }); }
      catch (Exception ex) { SwingUtilities.invokeLater(() -> status.setText(t("tb.discord.failed", ex.getMessage()))); }
    }));
    unlink.addActionListener(e -> net.execute(() -> { try { RoomLink.Notes.unlink(url, secret); } catch (Exception ignored) { } load.run(); }));
    again.addActionListener(e -> load.run());
    def.addActionListener(e -> { if (!loading[0]) saveMode.accept(def.getSelectedIndex() == 1 ? "none" : "dm"); });
    if (here != null) here.addActionListener(e -> {
      final int i = here.getSelectedIndex(); final String mode = i == 0 ? null : i == 1 ? "dm" : "none";
      net.execute(() -> { try { l.notify(st, tk, mode); } catch (Exception ex) { SwingUtilities.invokeLater(() -> status.setText(t("tb.discord.failed", ex.getMessage()))); } });
    });
    load.run();
    JOptionPane.showMessageDialog(window(), p, t("tb.discord.title"), JOptionPane.PLAIN_MESSAGE);
  }

  /** Claims the game when the side to move ran out of time on the move timer. */
  void claimOnTime() {
    final RoomLink l = link; final String s = seat; final RoomLink.SeatToken tk = token;
    if (l == null || s == null) return;
    net.execute(() -> {
      try { final RoomLink.State st = l.end(s, tk); SwingUtilities.invokeLater(() -> { last = st; GameModule.getGameModule().warn(t("tb.claimed")); refresh(); }); }
      catch (Exception e) { SwingUtilities.invokeLater(() -> info(t("tb.warn.claimFailed", e.getMessage()))); }
    });
  }

  JPopupMenu menu() {
    final JPopupMenu m = new JPopupMenu();
    final boolean open = GameModule.getGameModule().getGameState().isGameStarted();
    if (game != null) {
      final JMenuItem head = new JMenuItem(statusLine());
      head.setEnabled(false);
      m.add(head);
      final JMenuItem code = new JMenuItem(t("tb.menu.code"));
      code.addActionListener(e -> {
        try { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(game), null); } catch (RuntimeException ignored) { }
        info(t("tb.code", game));
      });
      m.add(code);
      final JMenuItem refresh = new JMenuItem(t("tb.menu.refresh"));
      refresh.addActionListener(e -> resync());
      m.add(refresh);
      if (seat != null) {
        final JMenuItem pass = new JMenuItem(t("tb.menu.pass"));
        pass.addActionListener(e -> passMove());
        m.add(pass);
        if (last != null && last.timedOutSeat != null && !last.timedOutSeat.equals(seat) && last.ended == null) {
          final JMenuItem claim = new JMenuItem(t("tb.menu.claim", sideFor(last.timedOutSeat)));
          claim.addActionListener(e -> claimOnTime());
          m.add(claim);
        }
      }
      final String audit = FairPlay.auditUrl();
      if (audit != null) {
        final JMenuItem rec = new JMenuItem(t("tb.menu.record"));
        rec.addActionListener(e -> BrowserSupport.openURL(audit));
        m.add(rec);
      }
    }
    else {
      final JMenuItem start = new JMenuItem(t("tb.menu.start"));
      start.setEnabled(open);
      start.addActionListener(e -> startRoom());
      m.add(start);
    }
    final JMenuItem join = new JMenuItem(t("tb.menu.join"));
    join.addActionListener(e -> joinRoom());
    m.add(join);
    m.addSeparator();
    final JMenuItem d = new JMenuItem(t("tb.tools.discord"));
    d.addActionListener(e -> discordNotes());
    m.add(d);
    return m;
  }

  String statusLine() {
    final String s = status();
    if (s == null) return "";
    if (last != null && last.ended != null) return t("tb.status.ended");
    if (last != null && last.moveDue != null && host.awaiting() != null) return s + " · " + t("tb.status.due", last.moveDue.replace('T', ' ').replaceAll("\\..*", "") + " UTC");
    return s;
  }

  private void refresh() {
    if (button != null) button.setText(game == null ? t("tb.button") : t("tb.button.in", status()));
    try { vbase.discord.DiscordStatus.changed(); } catch (LinkageError ignored) { }
  }

  // ------------------------------------------------------------ the game's state, saved with it

  @Override public void setup(boolean gameStarting) {
    LogTap.ensure();
    if (!gameStarting) {
      stopLive();
      if (flush != null) flush.stop();
      outbox.clear();
      game = null; seat = null; link = null; token = null; last = null; applied = 0; sent = 0;
      refresh();
    }
  }

  @Override public Command getRestoreCommand() { return game == null ? null : new StateCommand(game, applied); }

  @Override public Command decode(String s) {
    if (!s.startsWith(PREFIX)) return null;
    final SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(s.substring(PREFIX.length()), '\t');
    return new StateCommand(d.nextToken(""), d.nextInt(0));
  }

  @Override public String encode(Command c) {
    if (!(c instanceof StateCommand)) return null;
    final StateCommand s = (StateCommand) c;
    return PREFIX + new SequenceEncoder(s.game, '\t').append(s.applied).getValue();
  }

  /** A saved game's room: its code and how many of its actions it holds. */
  static final class StateCommand extends Command {
    final String game; final int applied;
    StateCommand(String game, int applied) { this.game = game; this.applied = applied; }
    @Override protected void executeCommand() {
      final TurnBased t = running;
      if (t == null || game.isEmpty() || GameModule.getGameModule().isEditorOpen()) return;
      // after a join, the join itself carries on; a save or log opened later picks the game up again
      if (game.equals(t.game)) return;
      SwingUtilities.invokeLater(() -> t.resume(game, applied));
    }
    @Override protected Command myUndoCommand() { return null; }
  }

  // ------------------------------------------------------------ helpers

  /** A side's seat id in the room (letters, digits, _ and -, up to 24). */
  static String seatId(String side) {
    String s = side == null ? "" : side.trim().replaceAll("[^A-Za-z0-9_\\-]+", "_");
    if (s.isEmpty()) s = "Side";
    return s.length() > 24 ? s.substring(0, 24) : s;
  }

  private String sideFor(String seatId) {
    for (String s : host.sides()) if (seatId(s).equals(seatId)) return s;
    return seatId;
  }

  private String engine() {
    final GameModule gm = GameModule.getGameModule();
    final String e = gm.getGameName() + " " + gm.getGameVersion();
    return e.length() > 60 ? e.substring(0, 60) : e;
  }

  private String label() {
    String l;
    try { l = host.label(); } catch (RuntimeException e) { l = null; }
    l = l == null || l.trim().isEmpty() ? host.serviceModule() : l.trim();
    return l.length() > 120 ? l.substring(0, 120) : l;
  }

  /** The player's name as they set it in Vassal's preferences (shown to the other players); never their password. */
  private static String playerName() {
    String n = null;
    try { n = GlobalOptions.getInstance().getPlayerId(); } catch (RuntimeException ignored) { }
    if (n == null || n.trim().isEmpty()) n = "Player";
    n = n.trim();
    return n.length() > 40 ? n.substring(0, 40) : n;
  }

  Identity identity() {
    if (identity == null) identity = Identity.local();
    return identity;
  }


  /** The seat this computer holds in a game, from the hidden preference. */
  String remembered(String g) {
    final Map<String, String> m = gamesMap();
    return m.get(g);
  }

  void remember(String g, String s) {
    final Map<String, String> m = gamesMap();
    m.remove(g);
    m.put(g, s);
    while (m.size() > 200) m.remove(m.keySet().iterator().next());
    final StringBuilder b = new StringBuilder();
    for (Map.Entry<String, String> e : m.entrySet()) b.append(b.length() == 0 ? "" : ",").append(e.getKey()).append('=').append(e.getValue());
    if (games != null) games.setValue(b.toString());
  }

  private Map<String, String> gamesMap() {
    final Map<String, String> m = new LinkedHashMap<>();
    final String v = games == null ? "" : games.getValueString();
    if (v != null) for (String e : v.split(",")) { final int i = e.indexOf('='); if (i > 0) m.put(e.substring(0, i), e.substring(i + 1)); }
    return m;
  }

  private static java.awt.Component window() { return GameModule.getGameModule().getPlayerWindow(); }

  private void info(String msg) {
    if (msg == null) return; JOptionPane.showMessageDialog(window(), msg, t("tb.title"), JOptionPane.INFORMATION_MESSAGE); }

  private static void warn(String s) {
    final GameModule gm = GameModule.getGameModule();
    if (gm != null && gm.getChatter() != null) gm.warn("⚠ " + s);
  }

  // ------------------------------------------------------------ texts: English built in; Host.text first

  static final Map<String, String> ENGLISH = new HashMap<>();
  static {
    ENGLISH.put("tb.title", "Turn-based play");
    ENGLISH.put("tb.button", "Turn-based");
    ENGLISH.put("tb.button.in", "Turn-based: {0}");
    ENGLISH.put("tb.tip", "Play this game turn by turn through the server: no files to swap, moves live when you are both in, a Discord note when it is your move.");
    ENGLISH.put("tb.status.mine", "your move");
    ENGLISH.put("tb.status.waiting", "waiting for {0}");
    ENGLISH.put("tb.status.over", "game over");
    ENGLISH.put("tb.status.ended", "The game was claimed on time.");
    ENGLISH.put("tb.status.due", "move due {0}");
    ENGLISH.put("tb.menu.start", "Start this game as turn-based…");
    ENGLISH.put("tb.menu.join", "Join a turn-based game…");
    ENGLISH.put("tb.menu.code", "Copy the game code");
    ENGLISH.put("tb.menu.refresh", "Fetch the latest moves");
    ENGLISH.put("tb.menu.pass", "Pass the move to…");
    ENGLISH.put("tb.menu.claim", "Claim the game: {0} ran out of time");
    ENGLISH.put("tb.menu.record", "The game's Fair Play record");
    ENGLISH.put("tb.start.title", "Start a turn-based game");
    ENGLISH.put("tb.start.side", "Your side:");
    ENGLISH.put("tb.start.timer", "Move timer (a reminder half way; when it runs out the other side may claim the game):");
    ENGLISH.put("tb.timer.none", "None");
    ENGLISH.put("tb.timer.days", "{0,choice,1#1 day|1<{0} days}");
    ENGLISH.put("tb.started", "The game is on the server. Its code is {0} (copied): send it to the other players. They open this module and choose Turn-based > Join a turn-based game.");
    ENGLISH.put("tb.started.log", "This game is now turn-based on the server; {0} is played on this computer.");
    ENGLISH.put("tb.joined.log", "Joined the turn-based game as {0}.");
    ENGLISH.put("tb.code", "This game's code is {0} (copied).");
    ENGLISH.put("tb.join.title", "Join a turn-based game");
    ENGLISH.put("tb.join.ask", "The game's code (from the player who started it):");
    ENGLISH.put("tb.join.badCode", "That is not a game code: it is 32 letters and digits.");
    ENGLISH.put("tb.join.none", "There is no game with that code on the server (games nobody joins go after 7 days, others 60 days after their last move).");
    ENGLISH.put("tb.join.failed", "Could not open the game: {0}");
    ENGLISH.put("tb.join.version", "The game was started with {0}; this is {1}. Join anyway?");
    ENGLISH.put("tb.join.full", "Every side of this game is taken.");
    ENGLISH.put("tb.join.side", "Your side:");
    ENGLISH.put("tb.join.noStart", "The game on the server has no starting position.");
    ENGLISH.put("tb.signIn.needed", "Turn-based games in this module need you to sign in with Discord first. Sign in in the window that opens, then start the turn-based game again.");
    ENGLISH.put("tb.banned", "Turn-based: your account is banned from the Fair Play service, so this game can't be played on it. Ask the module's maintainer if you think this is a mistake.");
    ENGLISH.put("tb.join.claim", "Turn-based: your side could not be claimed: {0}");
    ENGLISH.put("tb.pass.title", "Pass the move");
    ENGLISH.put("tb.pass.ask", "Pass the move to:");
    ENGLISH.put("tb.pass.log", "{0} passes the move to {1}.");
    // as the C&C UE modules word them (CCN UE ui.discord.*, ui.server.menu)
    ENGLISH.put("tb.tools.games", "Turn-based games…");
    ENGLISH.put("tb.tools.gamesTip", "Your turn-based games, held on the server, or a code from your opponent: open one and play your part. No files to swap.");
    ENGLISH.put("tb.tools.discord", "Sign in with Discord…");
    ENGLISH.put("tb.tools.discordTip", "Sign in with Discord: you are the same player on every computer, and when it is your move in a turn-based game you are pinged on the Vassal Integration Services Discord server.");
    ENGLISH.put("tb.discord.title", "Discord notes");
    ENGLISH.put("tb.discord.checking", "Asking the server…");
    ENGLISH.put("tb.discord.notLinked", "Discord is not linked.");
    ENGLISH.put("tb.discord.signedInAs", "Signed in with Discord as {0}.");
    ENGLISH.put("tb.discord.signIn", "Sign in with Discord");
    ENGLISH.put("tb.discord.unlink", "Unlink");
    ENGLISH.put("tb.discord.refresh", "Refresh");
    ENGLISH.put("tb.discord.newGames", "New games:");
    ENGLISH.put("tb.discord.thisGame", "This game:");
    ENGLISH.put("tb.discord.modeDm", "Notes on");
    ENGLISH.put("tb.discord.modeNone", "No notes");
    ENGLISH.put("tb.discord.modeDefault", "As for new games");
    ENGLISH.put("tb.discord.about", "Your sign-in and your notes go through the Vassal Integration Services Discord server: join it with the button on the page that opens when you sign in. Each turn-based game opens a channel there that names itself (the game, the scenario, the players and a game number). When it is your move, only you are pinged in it, with a button back into the game; others hear nothing unless they choose to follow the channel. A game with no channel sends you a direct message instead. The channel closes 48 hours after the game ends. Chatting there is optional.");
    ENGLISH.put("tb.discord.notSetUp", "Discord notes are not switched on on the server yet.");
    ENGLISH.put("tb.discord.linkOpened", "Approve in your browser, then press Refresh.");
    ENGLISH.put("tb.discord.failed", "The server could not be asked ({0}).");
    ENGLISH.put("tb.claimed", "The game was claimed on time.");
    ENGLISH.put("tb.bot", "A bot plays a side in this game, so it stays on this computer: bot games are never turn-based.");
    ENGLISH.put("tb.fewSides", "This game needs two or more sides for turn-based play.");
    ENGLISH.put("tb.warn.tap", "This version of Vassal does not let the module follow the game's moves, so it can't be played turn-based.");
    ENGLISH.put("tb.warn.save", "The game could not be saved for the server.");
    ENGLISH.put("tb.warn.startFailed", "Could not start the turn-based game: {0}");
    ENGLISH.put("tb.warn.claimFailed", "Could not claim the game: {0}");
    ENGLISH.put("tb.warn.held", "Turn-based: it is another side's move on the server, so your last change waits and goes with your next move.");
    ENGLISH.put("tb.warn.offline", "Turn-based: the server could not be reached; your moves wait here and go when it answers (Turn-based > Fetch the latest moves).");
    ENGLISH.put("tb.warn.bad", "Turn-based: move {0} from the server could not be played here.");
  }

  String t(String key, Object... args) {
    String s = null;
    try { s = host.text(key, args); } catch (RuntimeException ignored) { /* English */ }
    if (s != null && !s.isEmpty() && !s.equals(key)) return s;
    final String p = ENGLISH.getOrDefault(key, key);
    return args.length == 0 ? p : MessageFormat.format(p.replace("'", "''"), args);
  }
}
