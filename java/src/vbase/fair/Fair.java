// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.fair;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * The Fair Play service's signatures and hashes, without Vassal or the network (docs/fair-play.md). The service signs
 * "ccdice1|module|gameId|n|actionHash|seed" with Ed25519; every computer checks it with the public key built in here.
 * The same format as the C&amp;C UE modules' ccue.engine.Fair: keep the tag and the key, or released modules break.
 */
public final class Fair {
  private Fair() {}

  private static final char[] HEX = "0123456789abcdef".toCharArray();

  /** The signed message's tag. */
  public static final String SERVICE_VERSION = "ccdice1";
  /** The live service's public key (raw Ed25519, base64). Public: every module ships it. */
  public static final String LIVE_KEY = "NoqoCJ6XguiZ/hQO1+SorgFJCoXHAH+rtwPMqTXtOv8=";
  /** The service's public keys (raw Ed25519, hex): the live key, and a test key from -Dvbase.diceKey. */
  private static final List<String> KEYS = new ArrayList<>();
  static {
    KEYS.add(keyHex(LIVE_KEY));
    addKey(System.getProperty("vbase.diceKey"));
  }

  /** Adds a test key of the service (hex or base64). */
  public static synchronized void addKey(String k) {
    if (k == null || k.trim().isEmpty()) return;
    final String h = keyHex(k.trim());
    if (!KEYS.contains(h)) KEYS.add(h);
  }

  static String keyHex(String k) {
    return k.matches("[0-9a-fA-F]{64}") ? k.toLowerCase() : hex(Base64.getDecoder().decode(k));
  }

  public static byte[] sha(byte[] b) {
    try { return MessageDigest.getInstance("SHA-256").digest(b); }
    catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }

  public static String hex(byte[] b) {
    final char[] c = new char[b.length * 2];
    for (int i = 0; i < b.length; i++) { c[2 * i] = HEX[(b[i] >> 4) & 15]; c[2 * i + 1] = HEX[b[i] & 15]; }
    return new String(c);
  }

  static byte[] unhex(String s) {
    final byte[] b = new byte[s.length() / 2];
    for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
    return b;
  }

  /** A fresh random value (hex): a session's id, or a local seed when the service can't be reached. */
  public static String nonce() {
    final byte[] b = new byte[32];
    new SecureRandom().nextBytes(b);
    return hex(b);
  }

  /** SHA-256 (lower-case hex) of what a roll is for: binds the seed to that roll. */
  public static String actionHash(String core) { return hex(sha(core.getBytes(StandardCharsets.UTF_8))); }

  /** The message the service signs for roll n of a game. */
  public static String message(String module, String game, int n, String hash, String seed) {
    return SERVICE_VERSION + "|" + module + "|" + game + "|" + n + "|" + hash.toLowerCase() + "|" + seed;
  }

  /** Whether one of the service's keys signed this message (base64 signature). Needs Java 15 or later (Vassal 3.8 ships 21). */
  public static synchronized boolean signed(String message, String sig) {
    for (String k : KEYS) {
      try {
        final java.security.PublicKey pk = java.security.KeyFactory.getInstance("Ed25519")
          .generatePublic(new java.security.spec.X509EncodedKeySpec(unhex("302a300506032b6570032100" + k)));
        final java.security.Signature s = java.security.Signature.getInstance("Ed25519");
        s.initVerify(pk);
        s.update(message.getBytes(StandardCharsets.UTF_8));
        if (s.verify(Base64.getDecoder().decode(sig))) return true;
      }
      catch (Exception | LinkageError e) { /* next key */ }
    }
    return false;
  }
}
