// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.sealed;

import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.command.Command;
import VASSAL.command.CommandEncoder;
import VASSAL.configure.BooleanConfigurer;
import VASSAL.tools.SequenceEncoder;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.text.MessageFormat;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import vbase.fair.Fair;
import vbase.fair.FairPlay;
import vbase.room.Identity;

/**
 * Sealed, then revealed (docs/sealed.md): a choice the rules make in secret and at the same time, such as both players
 * assigning air units, made on different computers without either seeing the other's first.
 *
 * <pre>  Sealed.start(host);                                        // once, from the module's addTo
 *  Command c = Sealed.seal("Turn 3: strategic air", "NATO", text);   // send and execute it: others learn only that NATO has sealed
 *  if (Sealed.allSealed("Turn 3: strategic air", "NATO", "Soviet")) c = c.append(Sealed.open(...)); // each side opens its own
 *  host.opened(what, side, text, ok)                          // on every computer: apply the choice</pre>
 *
 * <p>The seal carries a salted SHA-256 commitment to the choice, and the choice itself locked (AES-GCM) with a key
 * from this player's identity on this computer (vbase.room.Identity), so the choice survives a save, a log, a
 * turn-based room or a restart, and nobody else can read it. Opening publishes the choice and its salt; every computer
 * checks them against the commitment and reports a mismatch in the chat log (⚠), never blocking. Opening is a reveal
 * for Undo: never taken back.
 *
 * <p>On by default in a game between people on different computers (the option is in the game's preferences); in a
 * solo, hot-seat or bot game, or with the option off, {@link #seal} opens at once (nobody to hide it from).
 */
public final class Sealed implements GameComponent, CommandEncoder {
  /** What the module tells Sealed. */
  public interface Host {
    /** On every computer, when a side has sealed its choice (the choice is not known yet). */
    default void sealed(String what, String side) { }
    /** On every computer, when a side's choice is opened; ok is false when it does not match what was sealed. */
    void opened(String what, String side, String text, boolean ok);
    /** Whether to seal: by default, when two or more people hold sides. */
    default boolean wanted() { return FairPlay.multiplayer(); }
    /** The preferences tab for the option (default: the module's name). */
    default String prefsTab() { return GameModule.getGameModule().getGameName(); }
    /** The game's own words for a key (translations), or null for the English built in. */
    default String text(String key, Object... args) { return null; }
  }

  public static final String PREF_KEY = "vbase.sealed";
  static final String PREFIX = "vbase.sealed\t";
  static final String VERSION = "vbseal1";
  private static final SecureRandom RANDOM = new SecureRandom();

  private static Sealed running;
  private static BooleanSupplier also = () -> false;

  private final Host host;
  private BooleanConfigurer pref;
  /** what + "\n" + side: its seal (commitment and locked choice) and, once opened, the choice. */
  final Map<String, Seal> seals = new LinkedHashMap<>();

  static final class Seal {
    final String commitment, locked; String text; boolean ok;
    Seal(String commitment, String locked) { this.commitment = commitment; this.locked = locked; }
  }

  Sealed(Host host) { this.host = host; }

  /** Starts Sealed, once. Nothing in the Editor. */
  public static void start(Host host) {
    if (running != null || host == null) return;
    final GameModule gm = GameModule.getGameModule();
    if (gm == null) return;
    final Sealed s = new Sealed(host);
    gm.addCommandEncoder(s);
    gm.getGameState().addGameComponent(s);
    if (!gm.isEditorOpen() && gm.getPrefs().getOption(PREF_KEY) == null) {
      s.pref = new BooleanConfigurer(PREF_KEY, s.t("sealed.pref"), Boolean.TRUE);
      gm.getPrefs().addOption(host.prefsTab(), s.pref);
    }
    running = s;
  }

  /** Another reason to seal (a turn-based game on the server: vbase.room calls this). */
  public static void alsoWanted(BooleanSupplier s) { if (s != null) also = s; }

  /** Whether a choice made now would be sealed (the option is on and the game is between computers or in a room);
   *  false means {@link #seal} opens it at once. */
  public static boolean wanted() { final Sealed s = running; return s != null && s.wantedHere(); }

  private boolean wantedHere() {
    if (pref != null && Boolean.FALSE.equals(pref.getValue())) return false;
    try { return host.wanted() || also.getAsBoolean(); } catch (RuntimeException e) { return false; }
  }

  /**
   * Seals a side's choice (any text the module can read back). Send and execute the command it returns. When the game
   * needs no sealing, the command opens the choice at once.
   */
  public static Command seal(String what, String side, String text) {
    final Sealed s = running;
    if (s == null || !s.wantedHere()) return new OpenCommand(what, side, text, "");
    final String salt = Fair.nonce();
    final String commitment = commitment(what, side, text, salt);
    return new SealCommand(what, side, commitment, lock(Identity.local().secret(VERSION), what, side, commitment, text + "\n" + salt));
  }

  /** Opens a side's sealed choice: only the computer that sealed it can. Null when there is nothing here to open. */
  public static Command open(String what, String side) {
    final Sealed s = running;
    final Seal x = s == null ? null : s.seals.get(key(what, side));
    if (x == null || x.text != null) return null;
    final String plain;
    try { plain = unlock(Identity.local().secret(VERSION), what, side, x.commitment, x.locked); }
    catch (Exception e) { return null; }
    final int nl = plain.lastIndexOf('\n');
    return nl < 0 ? null : new OpenCommand(what, side, plain.substring(0, nl), plain.substring(nl + 1));
  }

  /** Whether this computer can open the side's seal (it sealed it). */
  public static boolean mine(String what, String side) { return open(what, side) != null; }

  /** Whether the side has sealed (or opened) its choice for what. */
  public static boolean sealed(String what, String side) { final Sealed s = running; return s != null && s.seals.containsKey(key(what, side)); }

  /** Whether every one of the sides has sealed (or opened) its choice: time to open. */
  public static boolean allSealed(String what, String... sides) {
    for (String side : sides) if (!sealed(what, side)) return false;
    return true;
  }

  /** The side's opened choice, or null while it is sealed or not made. */
  public static String opened(String what, String side) {
    final Sealed s = running;
    final Seal x = s == null ? null : s.seals.get(key(what, side));
    return x == null ? null : x.text;
  }

  // ---- pure parts (tests)

  static String key(String what, String side) { return what + "\n" + side; }

  /** SHA-256 hex of "vbseal1|what|side|text|salt". */
  static String commitment(String what, String side, String text, String salt) {
    return Fair.hex(Fair.sha((VERSION + "|" + what + "|" + side + "|" + text + "|" + salt).getBytes(StandardCharsets.UTF_8)));
  }

  /** Whether an opening matches its seal. The salt must be a seal's own (64 hex digits, no "|"), so a "|" in the
   *  choice cannot move the boundary between choice and salt. */
  static boolean checks(String commitment, String what, String side, String text, String salt) {
    return salt != null && salt.matches("[0-9a-f]{64}") && commitment.equals(commitment(what, side, text, salt));
  }

  static String lock(byte[] secret, String what, String side, String commitment, String plain) {
    try {
      final byte[] iv = new byte[12];
      RANDOM.nextBytes(iv);
      final Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(secret, what, side), "AES"), new GCMParameterSpec(128, iv));
      c.updateAAD(commitment.getBytes(StandardCharsets.UTF_8));
      final byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8)), all = new byte[12 + ct.length];
      System.arraycopy(iv, 0, all, 0, 12);
      System.arraycopy(ct, 0, all, 12, ct.length);
      return Base64.getEncoder().encodeToString(all);
    }
    catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
  }

  static String unlock(byte[] secret, String what, String side, String commitment, String locked) throws java.security.GeneralSecurityException {
    final byte[] all = Base64.getDecoder().decode(locked);
    if (all.length < 12 + 16) throw new java.security.GeneralSecurityException("too short");
    final Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(secret, what, side), "AES"), new GCMParameterSpec(128, all, 0, 12));
    c.updateAAD(commitment.getBytes(StandardCharsets.UTF_8));
    return new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
  }

  private static byte[] key(byte[] secret, String what, String side) throws java.security.GeneralSecurityException {
    final Mac m = Mac.getInstance("HmacSHA256");
    m.init(new SecretKeySpec(secret, "HmacSHA256"));
    return m.doFinal((VERSION + "|" + what + "|" + side).getBytes(StandardCharsets.UTF_8));
  }

  // ---- arriving commands, on every computer

  void sealedHere(SealCommand c) {
    final Seal old = seals.get(key(c.what, c.side));
    if (old != null && old.text != null) { warn(t("sealed.warn.again", c.side, c.what)); return; }
    seals.put(key(c.what, c.side), new Seal(c.commitment, c.locked));
    try { host.sealed(c.what, c.side); } catch (RuntimeException e) { warn(String.valueOf(e)); }
  }

  void openedHere(OpenCommand c) {
    Seal x = seals.get(key(c.what, c.side));
    boolean ok = true;
    if (x == null) x = new Seal("", "");   // never sealed: the game needed no sealing
    else if (!checks(x.commitment, c.what, c.side, c.text, c.salt)) { ok = false; warn(t("sealed.warn.mismatch", c.side, c.what)); }
    x.text = c.text; x.ok = ok;
    seals.put(key(c.what, c.side), x);
    try { host.opened(c.what, c.side, c.text, ok); } catch (RuntimeException e) { warn(String.valueOf(e)); }
  }

  private static void warn(String s) {
    final GameModule gm = GameModule.getGameModule();
    if (gm != null && gm.getChatter() != null) gm.warn("⚠ " + s);
  }

  // ---- the game's state, saved with the game

  @Override public void setup(boolean gameStarting) { if (!gameStarting) seals.clear(); }

  @Override public Command getRestoreCommand() {
    if (seals.isEmpty()) return null;
    final SequenceEncoder e = new SequenceEncoder("state", '\t');
    for (Map.Entry<String, Seal> x : seals.entrySet()) {
      final Seal s = x.getValue();
      e.append(x.getKey()).append(s.commitment).append(s.locked).append(s.text == null ? "\u0000" : s.text).append(s.ok);
    }
    return new StateCommand(e.getValue());
  }

  @Override public Command decode(String s) {
    if (!s.startsWith(PREFIX)) return null;
    final SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(s.substring(PREFIX.length()), '\t');
    final String kind = d.nextToken("");
    if ("seal".equals(kind)) return new SealCommand(d.nextToken(""), d.nextToken(""), d.nextToken(""), d.nextToken(""));
    if ("open".equals(kind)) return new OpenCommand(d.nextToken(""), d.nextToken(""), d.nextToken(""), d.nextToken(""));
    if ("state".equals(kind)) return new StateCommand(s.substring(PREFIX.length()));
    return null;
  }

  @Override public String encode(Command c) {
    if (c instanceof SealCommand) {
      final SealCommand x = (SealCommand) c;
      return PREFIX + new SequenceEncoder("seal", '\t').append(x.what).append(x.side).append(x.commitment).append(x.locked).getValue();
    }
    if (c instanceof OpenCommand) {
      final OpenCommand x = (OpenCommand) c;
      return PREFIX + new SequenceEncoder("open", '\t').append(x.what).append(x.side).append(x.text).append(x.salt).getValue();
    }
    if (c instanceof StateCommand) return PREFIX + ((StateCommand) c).fields;
    return null;
  }

  /** A side sealed its choice: the commitment and the locked choice, nothing readable. */
  public static final class SealCommand extends Command {
    final String what, side, commitment, locked;
    SealCommand(String what, String side, String commitment, String locked) { this.what = what; this.side = side; this.commitment = commitment; this.locked = locked; }
    @Override protected void executeCommand() { if (running != null) running.sealedHere(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return true; }
  }

  /** A side's choice opened: the choice and its salt (empty when it was never sealed). */
  public static final class OpenCommand extends Command {
    final String what, side, text, salt;
    OpenCommand(String what, String side, String text, String salt) { this.what = what; this.side = side; this.text = text; this.salt = salt; }
    @Override protected void executeCommand() { if (running != null) running.openedHere(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return true; }
  }

  /** A saved game's seals. */
  static final class StateCommand extends Command {
    final String fields;
    StateCommand(String fields) { this.fields = fields; }
    @Override protected void executeCommand() {
      final Sealed s = running;
      if (s == null) return;
      s.seals.clear();
      final SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(fields, '\t');
      d.nextToken("");   // "state"
      while (d.hasMoreTokens()) {
        final String k = d.nextToken(""), commitment = d.nextToken(""), locked = d.nextToken(""), text = d.nextToken("\u0000");
        final boolean ok = d.nextBoolean(true);
        final Seal x = new Seal(commitment, locked);
        x.text = "\u0000".equals(text) ? null : text; x.ok = ok;
        s.seals.put(k, x);
      }
    }
    @Override protected Command myUndoCommand() { return null; }
  }

  // ---- texts: English built in; Host.text first

  static final Map<String, String> ENGLISH = new HashMap<>();
  static {
    ENGLISH.put("sealed.pref", "Seal secret choices in games against other players (both choose, then both are shown)");
    ENGLISH.put("sealed.warn.mismatch", "Sealed choice: {0}''s choice for \"{1}\" does not match what was sealed. It stands as opened.");
    ENGLISH.put("sealed.warn.again", "Sealed choice: {0} sealed \"{1}\" again after it was opened; the second seal is ignored.");
  }

  String t(String key, Object... args) {
    String s = null;
    try { s = host.text(key, args); } catch (RuntimeException ignored) { /* English */ }
    if (s != null && !s.isEmpty() && !s.equals(key)) return s;
    final String p = ENGLISH.getOrDefault(key, key);
    return args.length == 0 ? p.replace("''", "'") : MessageFormat.format(p, args);
  }
}
