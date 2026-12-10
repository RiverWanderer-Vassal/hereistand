// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.room;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * This computer's player identity for turn-based games: a random root secret made once and kept in a file only its
 * owner can read, shared by every module that uses vassal-base. Seat tokens and the Discord-notes secret are made from
 * it ({@link #secret}), so the same player opens the game again from any save on this computer. Never Vassal's
 * password ({@code getUserId()}), and nothing here leaves the computer: the service sees only hashes and HMACs.
 */
public final class Identity {
  private final byte[] root;

  Identity(byte[] root) { this.root = root.clone(); }

  /** The identity kept in this folder (made on first use). */
  private static Identity local;
  /** This player's identity on this computer: in Vassal's settings folder (-Dvbase.identityDir for tests: two players on one computer). */
  public static synchronized Identity local() {
    if (local == null) {
      final String dir = System.getProperty("vbase.identityDir");
      try { local = in(dir != null ? java.nio.file.Paths.get(dir) : VASSAL.Info.getConfDir().toPath()); }
      catch (IOException e) { throw new IllegalStateException(e); }
    }
    return local;
  }

  public static Identity in(Path folder) throws IOException {
    final Path f = folder.resolve("vbase-identity");
    if (Files.isRegularFile(f)) {
      final String hex = new String(Files.readAllBytes(f), StandardCharsets.US_ASCII).trim();
      if (hex.matches("[0-9a-f]{64}")) return new Identity(unhex(hex));
    }
    final byte[] r = new byte[32];
    new SecureRandom().nextBytes(r);
    Files.createDirectories(folder);
    final Path tmp = Files.createTempFile(folder, "vbase-identity", ".tmp");
    try { Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------")); }
    catch (UnsupportedOperationException | IOException e) { /* Windows: the user's own profile folder */ }
    Files.write(tmp, vbase.fair.Fair.hex(r).getBytes(StandardCharsets.US_ASCII));
    Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    return new Identity(r);
  }

  /** A secret for one purpose (HMAC-SHA256 of the purpose under the root). */
  public byte[] secret(String purpose) {
    try {
      final Mac m = Mac.getInstance("HmacSHA256");
      m.init(new SecretKeySpec(root, "HmacSHA256"));
      return m.doFinal(purpose.getBytes(StandardCharsets.UTF_8));
    }
    catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }

  /** This computer's token for a seat in a game. */
  public RoomLink.SeatToken seatToken(String game) { return RoomLink.token(secret(RoomLink.PURPOSE), game); }

  /** The secret the service knows this player by, for Discord notes. */
  public String notesSecret() { return RoomLink.Notes.secret(secret(RoomLink.Notes.PURPOSE)); }

  static byte[] unhex(String s) {
    final byte[] b = new byte[s.length() / 2];
    for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
    return b;
  }
}
