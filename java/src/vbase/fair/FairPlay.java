// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.fair;

import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.build.module.PlayerRoster;
import VASSAL.command.Command;
import VASSAL.command.CommandEncoder;
import VASSAL.command.NullCommand;
import VASSAL.configure.BooleanConfigurer;
import VASSAL.tools.SequenceEncoder;

import java.awt.Cursor;
import java.text.MessageFormat;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * Fair Play dice for any module (docs/fair-play.md): in a game between players on different computers, every roll
 * comes from the Fair Play service, signed, bound to what it is for, numbered, and checked on every other computer as
 * it arrives (online, by email, or when a log is stepped through). Solo, hot-seat and bot games roll here as before.
 *
 * <pre>  FairPlay.start(host);                                   // once, from the module's addTo
 *  FairPlay.Roll r = FairPlay.roll("Combat at Hougoumont, turn 3: 4 blocks", 4, 6);
 *  command = command.append(r.command);                   // before the step's own commands: others check it
 *  log(... r.faces ... r.note ...);                       // "Fair Play roll 12", or why it wasn't secured</pre>
 *
 * <p>What is checked on every other computer: the service's signature over (module, game, number, the roll's
 * description, seed); that the dice are the ones the seed gives; that the numbers follow on (a gap means rolls were
 * asked for and not played: they are listed on the game's record). A roll made here without the service (no network,
 * the service full, or the option turned off) is played as made, and every computer logs that it was not secured.
 * Nothing is ever refused: a warning is written in the chat log, which every player sees. A Fair Play roll is a
 * reveal for Undo (vbase.undo): it is never taken back.
 *
 * <p>Privacy: the label sent to the service names the scenario only; never a player's name or Vassal password
 * ({@code getUserId()}). Each computer is told apart by a random id made for the session.
 */
public final class FairPlay implements GameComponent, CommandEncoder {
  /** What the module tells Fair Play. Only {@link #serviceModule()} is required. */
  public interface Host {
    /** The module's label on the service (one of its MODULES), e.g. "Waterloo200". */
    String serviceModule();
    /** The label the service shows on the game's record: the scenario, never a player's name. */
    default String label() { return GameModule.getGameModule().getGameName(); }
    /** Whether this game's rolls should be secured: by default, when two or more people hold sides. */
    default boolean secure() { return multiplayer(); }
    /** The preferences tab for the option (default: the module's name). */
    default String prefsTab() { return GameModule.getGameModule().getGameName(); }
    /** The game's own words for a key (translations), or null for the English built in. */
    default String text(String key, Object... args) { return null; }
  }

  /** A roll: its dice, the command to send with the step, and the note for the log line. */
  public static final class Roll {
    /** The dice, each 1..sides. */
    public final int[] faces;
    /** True when the service secured it. */
    public final boolean secured;
    /** Send this with the step (append it before the step's own commands); never null. */
    public final Command command;
    /** For the log line: "Fair Play roll 12", or why it was not secured; empty for a game that needs none. */
    public final String note;
    private final Draws more;

    Roll(int[] faces, boolean secured, Command command, String note, Draws more) {
      this.faces = faces; this.secured = secured; this.command = command; this.note = note; this.more = more;
    }

    /** More numbers from the same seed, after the dice (e.g. to pick at random); the other computers can't check these. */
    public Draws more() { return more; }

    /** The dice added up. */
    public int total() { int t = 0; for (int f : faces) t += f; return t; }
  }

  public static final String PREF_KEY = "vbase.fairPlay";
  static final String PREFIX = "vbase.fair\t";
  static final String SESSION = Fair.nonce().substring(0, 16);

  private static FairPlay running;

  private final Host host;
  private BooleanConfigurer pref;
  /** This game's id on the service (null until its first secured roll), and the last roll number seen. */
  String game;
  int last;
  final Set<Integer> seen = new HashSet<>();

  FairPlay(Host host) { this.host = host; }

  /** Starts Fair Play, once. Nothing in the Editor. */
  public static void start(Host host) {
    if (running != null || host == null) return;
    final GameModule gm = GameModule.getGameModule();
    if (gm == null) return;
    final FairPlay f = new FairPlay(host);
    gm.addCommandEncoder(f);
    gm.getGameState().addGameComponent(f);
    if (!gm.isEditorOpen() && gm.getPrefs().getOption(PREF_KEY) == null) {
      f.pref = new BooleanConfigurer(PREF_KEY, f.t("fair.pref"), Boolean.TRUE);
      gm.getPrefs().addOption(host.prefsTab(), f.pref);
    }
    running = f;
  }

  /** Whether Fair Play is started. */
  public static boolean started() { return running != null; }

  /** This game's id on the service, or null (no secured roll yet). */
  public static String gameId() { return running == null ? null : running.game; }

  /** The address of this game's record on the service (every roll asked for), or null. */
  public static String auditUrl() { final String g = gameId(); return g == null ? null : DiceService.auditUrl(g); }

  /** Whether two or more people hold sides in this game (their Vassal ids differ; the ids are only compared). */
  public static boolean multiplayer() {
    final GameModule gm = GameModule.getGameModule();
    final PlayerRoster r = gm == null ? null : gm.getPlayerRoster();
    if (r == null) return gm != null && gm.isMultiplayerConnected();
    final Set<String> ids = new HashSet<>();
    for (PlayerRoster.PlayerInfo p : r.getPlayers()) {
      if (p == null || p.playerId == null || p.isObserver() || PlayerRoster.isSoloSide(p.getSide())) continue;
      ids.add(p.playerId);
    }
    return ids.size() > 1;
  }

  /**
   * Rolls count dice of the given sides for what the description says (public text, e.g. "Combat at Hougoumont,
   * turn 3: 4 blocks"). Secured when the game needs it; here otherwise. On the event thread it waits for the service
   * (a few seconds at most) with the wait cursor.
   */
  public static Roll roll(String what, int count, int sides) {
    final FairPlay f = running;
    if (f == null || !f.wanted()) return local(what, count, sides, false, null);
    return f.secure(what, count, sides);
  }

  private boolean wanted() {
    try { return host.secure() || also.getAsBoolean(); } catch (RuntimeException e) { return false; }
  }

  private static java.util.function.BooleanSupplier also = () -> false;

  /** Another reason to secure this game's rolls (a turn-based game on the server: vbase.room). */
  public static void alsoSecure(java.util.function.BooleanSupplier s) { if (s != null) also = s; }

  /** Uses this game record on the service (a turn-based game's room shares its id); from the next roll on. */
  public static void useGame(String id) {
    final FairPlay f = running;
    if (f != null && id != null && !id.equals(f.game)) { f.game = id; f.last = 0; f.seen.clear(); }
  }

  private boolean on() { return pref == null || !Boolean.FALSE.equals(pref.getValue()); }

  static Roll local(String what, int count, int sides, boolean secureGame, String why) {
    final String seed = Fair.nonce();
    final int[] faces = Draws.dice(seed, count, sides);
    final Draws more = new Draws(seed);
    for (int i = 0; i < count; i++) more.next(sides);
    if (!secureGame || running == null) return new Roll(faces, false, new NullCommand(), "", more);
    final RollCommand c = new RollCommand(SESSION, running.game, 0, what, count, sides, faces, "", "", why);
    return new Roll(faces, false, c, running.t("fair.note.local", running.t(why)), more);
  }

  /**
   * Why this session's rolls are made here for now (the service said sign in, or the account is banned), or null; with
   * when, so a refusal to sign in is asked again after a while. {@link #retry} clears it (the player signed in).
   */
  private String blocked;
  private long blockedAt;
  private boolean offered, toldBanned;

  /** The player signed in (or something else changed): the next roll asks the service again. */
  public static void retry() { final FairPlay f = running; if (f != null) f.blocked = null; }

  private Roll secure(String what, int count, int sides) {
    if (!on()) return local(what, count, sides, true, "fair.why.off");
    if (blocked != null && ("fair.why.banned".equals(blocked) || System.currentTimeMillis() - blockedAt < 10 * 60_000L)) {
      return local(what, count, sides, true, blocked);
    }
    final JFrame frame = GameModule.getGameModule().getPlayerWindow();
    final boolean edt = SwingUtilities.isEventDispatchThread();
    if (edt && frame != null) frame.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
    try {
      final String module = host.serviceModule();
      String g = game;
      if (g == null) g = DiceService.newGame(module, label());
      final String hash = Fair.actionHash(RollCommand.core(what, count, sides));
      final DiceService.Roll r = DiceService.roll(g, last + 1, hash, edt ? 1 : 4);
      if (!Fair.signed(Fair.message(module, g, r.n, hash, r.seed), r.sig)) return local(what, count, sides, true, "fair.why.badSignature");
      final int[] faces = Draws.dice(r.seed, count, sides);
      final Draws more = new Draws(r.seed);
      for (int i = 0; i < count; i++) more.next(sides);
      final RollCommand c = new RollCommand(SESSION, g, r.n, what, count, sides, faces, r.seed, r.sig, "");
      c.execute();   // this computer's record: the game id and the number
      return new Roll(faces, true, c, t("fair.note.secured", r.n), more);
    }
    catch (DiceService.Refused e) {
      if (e.banned()) {
        blocked = "fair.why.banned"; blockedAt = System.currentTimeMillis();
        if (!toldBanned) { toldBanned = true; SwingUtilities.invokeLater(() -> warn(t("fair.warn.banned"))); }
        return local(what, count, sides, true, blocked);
      }
      if (e.signIn()) {
        blocked = "fair.why.signIn"; blockedAt = System.currentTimeMillis();
        offerSignIn();
        return local(what, count, sides, true, blocked);
      }
      return local(what, count, sides, true, e.capacity() ? "fair.why.full" : "fair.why.refused");
    }
    catch (Exception e) {
      return local(what, count, sides, true, "fair.why.offline");
    }
    finally {
      if (edt && frame != null) frame.setCursor(Cursor.getDefaultCursor());
    }
  }

  /**
   * The service needs this player signed in with Discord: offers the sign-in window, once a session, after this roll
   * (made here, not secured, and said so in the log). Declining keeps rolls here, with the usual warning.
   */
  private void offerSignIn() {
    if (offered) return;
    offered = true;
    SwingUtilities.invokeLater(() -> {
      final Runnable w = DiceService.signInWindow;
      final GameModule gm = GameModule.getGameModule();
      final java.awt.Component parent = gm == null ? null : gm.getPlayerWindow();
      if (w == null) {
        javax.swing.JOptionPane.showMessageDialog(parent, t("fair.signIn.ask"), t("fair.signIn.title"), javax.swing.JOptionPane.INFORMATION_MESSAGE);
        return;
      }
      final Object[] options = { t("fair.signIn.yes"), t("fair.signIn.no") };
      final int a = javax.swing.JOptionPane.showOptionDialog(parent, t("fair.signIn.ask"), t("fair.signIn.title"),
        javax.swing.JOptionPane.YES_NO_OPTION, javax.swing.JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
      if (a == 0) w.run();
    });
  }

  private String label() {
    String l;
    try { l = host.label(); } catch (RuntimeException e) { l = null; }
    return l == null || l.trim().isEmpty() ? host.serviceModule() : l.trim();
  }

  /** A roll arrived (or was made here): note the game and number; check it when another computer made it. */
  void arrived(RollCommand c) {
    if (game == null && c.game != null && !c.game.isEmpty()) game = c.game;
    if (SESSION.equals(c.session)) {
      if (c.n > 0) { seen.add(c.n); last = Math.max(last, c.n); }
      return;
    }
    final String problem = check(c, host.serviceModule());
    if (problem != null) { warn(t("fair.warn.check", c.what, t(problem))); return; }
    if (c.n == 0) { warn(t("fair.warn.local", c.what, t(c.why.isEmpty() ? "fair.why.offline" : c.why))); return; }
    if (c.game != null && game != null && !c.game.equals(game)) warn(t("fair.warn.otherGame", c.what));
    if (seen.contains(c.n)) warn(t("fair.warn.again", c.what, c.n));
    else if (c.n > last + 1 && last > 0) warn(t("fair.warn.gap", last + 1, c.n - 1));
    seen.add(c.n);
    last = Math.max(last, c.n);
  }

  /** What is wrong with a roll, as a text key, or null when it checks out. Pure: no Vassal, no network. */
  static String check(RollCommand c, String module) {
    if (c.n == 0) return null;   // made here without the service: nothing to check, it is reported as such
    if (c.count <= 0 || c.sides <= 0 || c.faces.length != c.count) return "fair.why.malformed";
    final String hash = Fair.actionHash(RollCommand.core(c.what, c.count, c.sides));
    if (!Fair.signed(Fair.message(module, c.game, c.n, hash, c.seed), c.sig)) return "fair.why.badSignature";
    final int[] want = Draws.dice(c.seed, c.count, c.sides);
    for (int i = 0; i < want.length; i++) if (want[i] != c.faces[i]) return "fair.why.wrongDice";
    return null;
  }

  private static void warn(String s) {
    final GameModule gm = GameModule.getGameModule();
    if (gm != null && gm.getChatter() != null) gm.warn("⚠ " + s);
  }

  // ---- the game's state: its id and the last number, saved with the game

  @Override public void setup(boolean gameStarting) {
    if (!gameStarting) { game = null; last = 0; seen.clear(); }
  }

  @Override public Command getRestoreCommand() {
    return game == null ? null : new StateCommand(game, last);
  }

  @Override public Command decode(String s) {
    if (!s.startsWith(PREFIX)) return null;
    final SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(s.substring(PREFIX.length()), '\t');
    final String kind = d.nextToken("");
    if ("state".equals(kind)) return new StateCommand(d.nextToken(""), d.nextInt(0));
    if ("roll".equals(kind)) return RollCommand.decode(d);
    return null;
  }

  @Override public String encode(Command c) {
    if (c instanceof StateCommand) {
      final StateCommand s = (StateCommand) c;
      return PREFIX + new SequenceEncoder("state", '\t').append(s.game).append(s.last).getValue();
    }
    if (c instanceof RollCommand) return PREFIX + ((RollCommand) c).encodeFields();
    return null;
  }

  /** A saved game's Fair Play state. */
  static final class StateCommand extends Command {
    final String game; final int last;
    StateCommand(String game, int last) { this.game = game; this.last = last; }
    @Override protected void executeCommand() {
      final FairPlay f = running;
      if (f == null) return;
      f.game = game.isEmpty() ? null : game;
      f.last = last;
      f.seen.clear();
      for (int i = 1; i <= last; i++) f.seen.add(i);
    }
    @Override protected Command myUndoCommand() { return null; }
  }

  /** One roll, as every computer receives it. n = 0: made on the roller's computer without the service. */
  static final class RollCommand extends Command {
    final String session, game, what, seed, sig, why;
    final int n, count, sides;
    final int[] faces;

    RollCommand(String session, String game, int n, String what, int count, int sides, int[] faces, String seed, String sig, String why) {
      this.session = session; this.game = game == null ? "" : game; this.n = n; this.what = what; this.count = count;
      this.sides = sides; this.faces = faces; this.seed = seed; this.sig = sig; this.why = why == null ? "" : why;
    }

    /** What the seed is bound to: the description and the dice. */
    static String core(String what, int count, int sides) { return what + "|" + count + "d" + sides; }

    String encodeFields() {
      final StringBuilder f = new StringBuilder();
      for (int i = 0; i < faces.length; i++) f.append(i == 0 ? "" : ",").append(faces[i]);
      return new SequenceEncoder("roll", '\t').append(session).append(game).append(n).append(what).append(count)
        .append(sides).append(f.toString()).append(seed).append(sig).append(why).getValue();
    }

    static RollCommand decode(SequenceEncoder.Decoder d) {
      final String session = d.nextToken(""), game = d.nextToken("");
      final int n = d.nextInt(0);
      final String what = d.nextToken("");
      final int count = d.nextInt(0), sides = d.nextInt(0);
      final String fs = d.nextToken("");
      int[] faces;
      try {
        final String[] p = fs.isEmpty() ? new String[0] : fs.split(",");
        faces = new int[p.length];
        for (int i = 0; i < p.length; i++) faces[i] = Integer.parseInt(p[i].trim());
      }
      catch (NumberFormatException e) { faces = new int[0]; }
      return new RollCommand(session, game, n, what, count, sides, faces, d.nextToken(""), d.nextToken(""), d.nextToken(""));
    }

    @Override protected void executeCommand() { if (running != null) running.arrived(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return true; }
  }

  // ---- texts: English built in; Host.text first

  static final Map<String, String> ENGLISH = new HashMap<>();
  static {
    ENGLISH.put("fair.pref", "Fair Play dice in games against other players (secure rolls, checked on every computer)");
    ENGLISH.put("fair.note.secured", "Fair Play roll {0}");
    ENGLISH.put("fair.note.local", "rolled here, not secured: {0}");
    ENGLISH.put("fair.why.off", "Fair Play is turned off in this player's preferences");
    ENGLISH.put("fair.why.offline", "the Fair Play service could not be reached");
    ENGLISH.put("fair.why.full", "the Fair Play service is at its daily limit");
    ENGLISH.put("fair.why.refused", "the Fair Play service refused the roll");
    ENGLISH.put("fair.why.signIn", "this player has not signed in with Discord, which Fair Play needs in this module");
    ENGLISH.put("fair.why.banned", "this player's account is banned from Fair Play");
    ENGLISH.put("fair.warn.banned", "Fair Play: your account is banned from the Fair Play service, so your rolls are made on this computer and marked as not secured. Ask the module's maintainer if you think this is a mistake.");
    ENGLISH.put("fair.signIn.title", "Fair Play dice");
    ENGLISH.put("fair.signIn.ask", "Fair Play dice in this module need you to sign in with Discord (Tools > Sign in with Discord…). That roll was made on this computer and marked as not secured. Sign in now, and your next rolls are secured.");
    ENGLISH.put("fair.signIn.yes", "Sign in with Discord…");
    ENGLISH.put("fair.signIn.no", "Not now (roll here, not secured)");
    ENGLISH.put("fair.why.badSignature", "its signature does not match the Fair Play service's");
    ENGLISH.put("fair.why.wrongDice", "the dice are not the ones its seed gives");
    ENGLISH.put("fair.why.malformed", "it arrived incomplete");
    ENGLISH.put("fair.warn.check", "Fair Play: the roll for \"{0}\" failed its check: {1}. It stands as played; the game''s record on the Fair Play service lists every roll.");
    ENGLISH.put("fair.warn.local", "Fair Play: the roll for \"{0}\" was made on the other player''s computer, not secured: {1}.");
    ENGLISH.put("fair.warn.otherGame", "Fair Play: the roll for \"{0}\" belongs to another game record on the Fair Play service.");
    ENGLISH.put("fair.warn.again", "Fair Play: the roll for \"{0}\" reuses roll number {1}.");
    ENGLISH.put("fair.warn.gap", "Fair Play: rolls {0} to {1} were asked for and not played; the game''s record on the Fair Play service shows them.");
  }

  String t(String key, Object... args) { return t(host, key, args); }

  static String t(Host h, String key, Object... args) {
    String s = null;
    try { s = h == null ? null : h.text(key, args); } catch (RuntimeException ignored) { /* English */ }
    if (s != null && !s.isEmpty() && !s.equals(key)) return s;
    final String p = ENGLISH.getOrDefault(key, key);
    return args.length == 0 ? p.replace("''", "'") : MessageFormat.format(p, args);
  }
}
