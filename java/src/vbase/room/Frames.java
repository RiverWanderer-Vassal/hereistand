// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.room;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * How a turn-based game's moves travel in a room: each payload (the starting position, or the Vassal commands of a
 * move) is compressed, written in base64 and cut into parts small enough for one room action each:
 * {@code vbr1|<kind>|<part>|<parts>|<data>}. Kinds: S, the starting position (a saved game); C, Vassal commands.
 */
public final class Frames {
  private Frames() {}

  public static final String TAG = "vbr1";
  /** Room actions hold at most 8,000 characters; the header takes a few. */
  static final int DATA = 7900;
  public static final char START = 'S', COMMANDS = 'C';

  /** A whole payload, once all its parts have arrived. */
  public static final class Payload {
    public final char kind;
    public final byte[] bytes;
    Payload(char kind, byte[] bytes) { this.kind = kind; this.bytes = bytes; }
    public String text() { return new String(bytes, StandardCharsets.UTF_8); }
  }

  /** The parts for a payload. */
  public static List<String> split(char kind, byte[] bytes) {
    final String data = Base64.getEncoder().encodeToString(deflate(bytes));
    final int parts = Math.max(1, (data.length() + DATA - 1) / DATA);
    final List<String> out = new ArrayList<>();
    for (int i = 0; i < parts; i++) {
      out.add(TAG + "|" + kind + "|" + (i + 1) + "|" + parts + "|" + data.substring(i * DATA, Math.min(data.length(), (i + 1) * DATA)));
    }
    return out;
  }

  public static List<String> split(char kind, String text) { return split(kind, text.getBytes(StandardCharsets.UTF_8)); }

  /** Puts parts back together, in order; a payload as soon as its last part arrives. */
  public static final class Assembler {
    private final StringBuilder data = new StringBuilder();
    private char kind;
    private int expect = 1, parts;

    /** Adds one action's text: the whole payload when this was its last part, null while waiting for more. */
    public Payload add(String action) {
      final String[] p = action.split("\\|", 5);
      if (p.length != 5 || !TAG.equals(p[0]) || p[1].length() != 1) throw new IllegalArgumentException("not a vassal-base room action");
      final int part = Integer.parseInt(p[2]), of = Integer.parseInt(p[3]);
      if (part == 1) { data.setLength(0); kind = p[1].charAt(0); parts = of; expect = 1; }
      if (part != expect || of != parts || p[1].charAt(0) != kind) throw new IllegalArgumentException("part " + part + " of " + of + " out of order");
      data.append(p[4]);
      expect++;
      if (part < of) return null;
      final Payload done = new Payload(kind, inflate(Base64.getDecoder().decode(data.toString())));
      data.setLength(0); expect = 1;
      return done;
    }

    /** True while a payload is part way through. */
    public boolean partial() { return expect > 1; }
  }

  /** Whether an action is one of ours. */
  public static boolean ours(String action) { return action != null && action.startsWith(TAG + "|"); }

  static byte[] deflate(byte[] in) {
    final Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
    d.setInput(in); d.finish();
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    final byte[] buf = new byte[8192];
    while (!d.finished()) out.write(buf, 0, d.deflate(buf));
    d.end();
    return out.toByteArray();
  }

  static byte[] inflate(byte[] in) {
    final Inflater i = new Inflater();
    i.setInput(in);
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    final byte[] buf = new byte[8192];
    try {
      while (!i.finished()) {
        final int n = i.inflate(buf);
        if (n == 0 && (i.needsInput() || i.needsDictionary())) throw new IllegalArgumentException("a room payload is cut short");
        out.write(buf, 0, n);
      }
    }
    catch (DataFormatException e) { throw new IllegalArgumentException("a room payload is damaged", e); }
    finally { i.end(); }
    return out.toByteArray();
  }
}
