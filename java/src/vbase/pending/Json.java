// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.pending;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The little JSON the pending-moves files need, with no library: objects (as LinkedHashMap), arrays (as List),
 * strings, numbers (as Long or Double), true, false and null. Used by the modules that report and by the helper,
 * which runs on its own outside Vassal.
 */
public final class Json {
  private Json() { }

  /** Parses text; throws IllegalArgumentException with the place it failed. */
  public static Object parse(String s) {
    final Json.P p = new Json.P(s);
    p.ws();
    final Object v = p.value();
    p.ws();
    if (p.i != s.length()) throw p.err("text after the value");
    return v;
  }

  /** Writes a value (Map, Collection, array, String, Number, Boolean or null), indented for people. */
  public static String write(Object v) {
    final StringBuilder b = new StringBuilder();
    write(b, v, "");
    return b.append('\n').toString();
  }

  private static void write(StringBuilder b, Object v, String ind) {
    if (v == null) b.append("null");
    else if (v instanceof String) str(b, (String) v);
    else if (v instanceof Boolean || v instanceof Long || v instanceof Integer || v instanceof Short) b.append(v);
    else if (v instanceof Number) {
      final double d = ((Number) v).doubleValue();
      if (Double.isNaN(d) || Double.isInfinite(d)) b.append("null"); else b.append(v);
    } else if (v instanceof Map) {
      final Map<?, ?> m = (Map<?, ?>) v;
      if (m.isEmpty()) { b.append("{}"); return; }
      b.append("{\n");
      int n = 0;
      for (Map.Entry<?, ?> e : m.entrySet()) {
        b.append(ind).append("  ");
        str(b, String.valueOf(e.getKey()));
        b.append(": ");
        write(b, e.getValue(), ind + "  ");
        if (++n < m.size()) b.append(',');
        b.append('\n');
      }
      b.append(ind).append('}');
    } else if (v instanceof Iterable || v instanceof Object[]) {
      final List<Object> l = new ArrayList<>();
      if (v instanceof Object[]) for (Object o : (Object[]) v) l.add(o); else for (Object o : (Iterable<?>) v) l.add(o);
      if (l.isEmpty()) { b.append("[]"); return; }
      b.append("[\n");
      for (int k = 0; k < l.size(); k++) {
        b.append(ind).append("  ");
        write(b, l.get(k), ind + "  ");
        if (k + 1 < l.size()) b.append(',');
        b.append('\n');
      }
      b.append(ind).append(']');
    } else str(b, v.toString());
  }

  private static void str(StringBuilder b, String s) {
    b.append('"');
    for (int k = 0; k < s.length(); k++) {
      final char c = s.charAt(k);
      switch (c) {
        case '"': b.append("\\\""); break;
        case '\\': b.append("\\\\"); break;
        case '\n': b.append("\\n"); break;
        case '\r': b.append("\\r"); break;
        case '\t': b.append("\\t"); break;
        default:
          if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
      }
    }
    b.append('"');
  }

  /** The deepest nesting accepted: deeper text is refused, never a stack overflow. */
  static final int MAX_DEPTH = 64;

  private static final class P {
    final String s;
    int i;
    int depth;
    P(String s) { this.s = s; }

    IllegalArgumentException err(String what) { return new IllegalArgumentException("JSON: " + what + " at " + i); }

    void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

    Object value() {
      if (i >= s.length()) throw err("no value");
      final char c = s.charAt(i);
      if (c == '{' || c == '[') {
        if (++depth > MAX_DEPTH) throw err("nested too deep");
        try {
          return c == '{' ? obj() : arr();
        } finally {
          depth--;
        }
      }
      if (c == '"') return string();
      if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
      if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
      if (s.startsWith("null", i)) { i += 4; return null; }
      return num();
    }

    Map<String, Object> obj() {
      final Map<String, Object> m = new LinkedHashMap<>();
      i++; ws();
      if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
      while (true) {
        ws();
        if (i >= s.length() || s.charAt(i) != '"') throw err("a name");
        final String k = string();
        ws();
        if (i >= s.length() || s.charAt(i) != ':') throw err("':'");
        i++; ws();
        m.put(k, value());
        ws();
        if (i >= s.length()) throw err("'}'");
        if (s.charAt(i) == ',') { i++; continue; }
        if (s.charAt(i) == '}') { i++; return m; }
        throw err("',' or '}'");
      }
    }

    List<Object> arr() {
      final List<Object> l = new ArrayList<>();
      i++; ws();
      if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
      while (true) {
        ws();
        l.add(value());
        ws();
        if (i >= s.length()) throw err("']'");
        if (s.charAt(i) == ',') { i++; continue; }
        if (s.charAt(i) == ']') { i++; return l; }
        throw err("',' or ']'");
      }
    }

    String string() {
      final StringBuilder b = new StringBuilder();
      i++;
      while (true) {
        if (i >= s.length()) throw err("end of string");
        final char c = s.charAt(i++);
        if (c == '"') return b.toString();
        if (c != '\\') { b.append(c); continue; }
        if (i >= s.length()) throw err("escape");
        final char e = s.charAt(i++);
        switch (e) {
          case 'n': b.append('\n'); break;
          case 'r': b.append('\r'); break;
          case 't': b.append('\t'); break;
          case 'b': b.append('\b'); break;
          case 'f': b.append('\f'); break;
          case 'u':
            if (i + 4 > s.length()) throw err("\\u escape");
            b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
            i += 4;
            break;
          default: b.append(e);
        }
      }
    }

    Number num() {
      final int st = i;
      while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
      final String t = s.substring(st, i);
      if (t.isEmpty()) throw err("a value");
      try {
        if (t.matches("-?\\d+")) return Long.parseLong(t);
        return Double.parseDouble(t);
      } catch (NumberFormatException x) {
        throw err("a number");
      }
    }
  }

  // small readers for maps from parse()
  static String str(Map<?, ?> m, String k) {
    final Object v = m.get(k);
    return v == null ? null : String.valueOf(v);
  }

  static long num(Map<?, ?> m, String k, long dflt) {
    final Object v = m.get(k);
    if (v instanceof Number) return ((Number) v).longValue();
    try { return v == null ? dflt : Long.parseLong(String.valueOf(v)); } catch (NumberFormatException x) { return dflt; }
  }

  @SuppressWarnings("unchecked")
  static List<Object> list(Map<?, ?> m, String k) {
    final Object v = m.get(k);
    return v instanceof List ? (List<Object>) v : new ArrayList<>();
  }
}
