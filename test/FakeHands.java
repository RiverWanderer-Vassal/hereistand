// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.NamedParameterSpec;
import java.security.spec.XECPrivateKeySpec;
import java.security.spec.XECPublicKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * A stand-in for the Fair Play service's hidden hands (format cchand1, as vbase.hands.Hands and HandService read it),
 * in this test's JVM: the module points vbase.fair.DiceService.url at it and adds its signing key with Fair.addKey.
 * It deals, locks, passes, shows, reveals and takes back cards as the service does, signed with its own Ed25519 key.
 * Game file of this module's tests (not a core file).
 */
final class FakeHands {
  private static final String V = "cchand1";
  private static final SecureRandom RND = new SecureRandom();

  final HttpServer server;
  final KeyPair sign;
  final String pubHex;
  final String url;

  /** One game: its deck (card names by number k), where each card is, the seats and their keys. */
  static final class Game {
    String module;
    final Map<Integer, String> names = new LinkedHashMap<>();
    final List<Integer> deck = new ArrayList<>();
    final List<Integer> aside = new ArrayList<>();
    final Map<Integer, String> holder = new HashMap<>();   // k -> seat ("*" table, "-" played)
    final Map<Integer, String> salt = new HashMap<>();
    final Map<String, String> pub = new HashMap<>();       // seat -> claimed public key
    final Map<Integer, String> dealHash = new HashMap<>(); // d -> action hash
    final Map<Integer, String> dealBody = new HashMap<>();
    final List<String> record = new ArrayList<>();
    int lastDeal;
  }
  final Map<String, Game> games = new HashMap<>();
  int nextGame = 1;

  FakeHands() throws Exception {
    sign = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    final byte[] x509 = sign.getPublic().getEncoded();
    pubHex = hex(java.util.Arrays.copyOfRange(x509, x509.length - 32, x509.length));
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", this::handle);
    server.start();
    url = "http://127.0.0.1:" + server.getAddress().getPort();
  }

  void stop() { server.stop(0); }

  private void handle(HttpExchange x) {
    String out; int status = 200;
    try {
      final String body = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      out = route(x.getRequestMethod(), x.getRequestURI().getPath(), body);
    }
    catch (Refused e) { status = e.status; out = "{\"error\":" + q(e.getMessage()) + "}"; }
    catch (Exception e) { status = 500; out = "{\"error\":" + q(String.valueOf(e)) + "}"; }
    try {
      final byte[] b = out.getBytes(StandardCharsets.UTF_8);
      x.getResponseHeaders().add("content-type", "application/json");
      x.sendResponseHeaders(status, b.length);
      x.getResponseBody().write(b);
    }
    catch (Exception ignored) { /* the client went away */ }
    finally { x.close(); }
  }

  static final class Refused extends Exception {
    private static final long serialVersionUID = 1L;
    final int status;
    Refused(int status, String msg) { super(msg); this.status = status; }
  }

  private synchronized String route(String method, String path, String body) throws Exception {
    if ("POST".equals(method) && "/games".equals(path)) {
      final Game g = new Game();
      g.module = str(body, "module");
      final String id = "fake" + (nextGame++);
      games.put(id, g);
      return "{\"gameId\":" + q(id) + "}";
    }
    final Matcher m = Pattern.compile("^/games/([^/]+)/hands(?:/(.*))?$").matcher(path);
    if (!m.find()) throw new Refused(404, "no such path " + path);
    final Game g = games.get(m.group(1));
    if (g == null) throw new Refused(404, "no such game");
    final String id = m.group(1), op = m.group(2) == null ? "" : m.group(2);
    if ("GET".equals(method)) {
      if (op.isEmpty()) return "{\"deals\":[" + String.join(",", g.record) + "]}";
      if (op.startsWith("seat/")) {
        final String seat = java.net.URLDecoder.decode(op.substring(5), StandardCharsets.UTF_8);
        final List<String> held = new ArrayList<>();
        for (Map.Entry<Integer, String> e : g.holder.entrySet()) if (seat.equals(e.getValue())) held.add(slot(g, id, e.getKey(), seat, seat));
        return "{\"held\":[" + String.join(",", held) + "]}";
      }
      throw new Refused(404, "no such path");
    }
    switch (op) {
      case "": {
        int k = 1;
        for (String n : strs(body, "deck")) { g.names.put(k, n); g.deck.add(k); k++; }
        for (String n : strs(body, "aside")) { g.names.put(k, n); g.aside.add(k); k++; }
        return "{}";
      }
      case "claim": {
        final String seat = str(body, "seat"), pub = str(body, "pub");
        if (g.pub.containsKey(seat) && !g.pub.get(seat).equals(pub)) throw new Refused(409, "seat already claimed");
        g.pub.put(seat, pub);
        final List<String> held = new ArrayList<>();
        for (Map.Entry<Integer, String> e : g.holder.entrySet()) if (seat.equals(e.getValue())) held.add(slot(g, id, e.getKey(), seat, seat));
        return "{\"seat\":" + q(seat) + ",\"pub\":" + q(pub) + ",\"sig\":" + q(sig(V + "c|" + g.module + "|" + id + "|" + seat + "|" + pub))
               + ",\"held\":[" + String.join(",", held) + "]}";
      }
      case "deal": {
        final int d = num(body, "d"), count = num(body, "count");
        final String hash = str(body, "actionHash"), seat = str(body, "seat");
        if (g.dealHash.containsKey(d)) {
          if (g.dealHash.get(d).equals(hash)) return g.dealBody.get(d).replace("{\"d\"", "{\"repeat\":true,\"d\"");
          throw new Refused(409, "deal " + d + " was made for a different action");
        }
        if (d != g.lastDeal + 1) throw new Refused(409, "expected deal " + (g.lastDeal + 1));
        Collections.shuffle(g.deck, RND);
        final List<String> cards = new ArrayList<>(), fps = new ArrayList<>();
        for (int i = 0; i < count && !g.deck.isEmpty(); i++) {
          final int k = g.deck.remove(g.deck.size() - 1);
          g.holder.put(k, seat);
          g.salt.put(k, hex(rnd(16)));
          final String ctx = g.module + "|" + id + "|" + k + "|" + seat;
          final String fp = fp(ctx, g.names.get(k), g.salt.get(k));
          fps.add(k + ":" + fp);
          cards.add("*".equals(seat)
            ? "{\"k\":" + k + ",\"fp\":" + q(fp) + ",\"locked\":null,\"card\":" + q(g.names.get(k)) + ",\"salt\":" + q(g.salt.get(k)) + "}"
            : slot(g, id, k, seat, seat));
        }
        final String msg = V + "|" + g.module + "|" + id + "|" + d + "|" + hash + "|" + seat + "|" + String.join(",", fps);
        final String out = "{\"d\":" + d + ",\"seat\":" + q(seat) + ",\"sig\":" + q(sig(msg)) + ",\"left\":" + g.deck.size()
                           + ",\"cards\":[" + String.join(",", cards) + "]}";
        g.lastDeal = d;
        g.dealHash.put(d, hash);
        g.dealBody.put(d, out);
        g.record.add("{\"d\":" + d + ",\"seat\":" + q(seat) + "}");
        return out;
      }
      case "pass": {
        final int k = num(body, "k");
        final String to = str(body, "to"), hash = str(body, "actionHash"), from = g.holder.get(k);
        if (from == null || "-".equals(from) || "*".equals(from)) throw new Refused(409, "card " + k + " is not in a hand");
        g.holder.put(k, to);
        g.salt.put(k, hex(rnd(16)));
        final String ctx = g.module + "|" + id + "|" + k + "|" + to;
        final String fp = fp(ctx, g.names.get(k), g.salt.get(k));
        final String locked = g.pub.containsKey(to) ? lock(g.pub.get(to), ctx, g.names.get(k) + "|" + g.salt.get(k)) : null;
        final String msg = V + "p|" + g.module + "|" + id + "|" + hash + "|" + from + "|" + to + "|" + k + ":" + fp;
        return "{\"from\":" + q(from) + ",\"to\":" + q(to) + ",\"sig\":" + q(sig(msg)) + ",\"k\":" + k + ",\"fp\":" + q(fp)
               + ",\"locked\":" + (locked == null ? "null" : q(locked)) + "}";
      }
      case "show": {
        final String owner = str(body, "owner"), viewer = str(body, "viewer");
        final List<String> shown = new ArrayList<>();
        for (Map.Entry<Integer, String> e : g.holder.entrySet()) if (owner.equals(e.getValue())) shown.add(slot(g, id, e.getKey(), owner, viewer));
        return "{\"cards\":[" + String.join(",", shown) + "]}";
      }
      case "deck": {
        for (String n : strs(body, "add")) {
          for (int k : new ArrayList<>(g.aside)) if (n.equals(g.names.get(k))) { g.aside.remove((Integer) k); g.deck.add(k); break; }
        }
        for (String n : strs(body, "aside")) {
          for (int k : new ArrayList<>(g.deck)) if (n.equals(g.names.get(k))) { g.deck.remove((Integer) k); g.aside.add(k); break; }
        }
        return "{\"left\":" + g.deck.size() + "}";
      }
      case "reveal": {
        final int k = num(body, "k");
        if (!g.holder.containsKey(k)) throw new Refused(409, "card " + k + " is not in a hand");
        g.holder.put(k, "-");
        return "{\"k\":" + k + ",\"card\":" + q(g.names.get(k)) + ",\"salt\":" + q(g.salt.get(k)) + "}";
      }
      case "return": {
        final Matcher c = Pattern.compile("\\{\"k\":(\\d+),\"card\":\"([^\"]*)\",\"salt\":\"([^\"]*)\"\\}").matcher(body);
        while (c.find()) {
          final int k = Integer.parseInt(c.group(1));
          if (!g.names.get(k).equals(c.group(2)) || !g.salt.get(k).equals(c.group(3))) throw new Refused(409, "card " + k + " does not match");
          g.holder.remove(k);
          g.deck.add(k);
        }
        return "{}";
      }
      case "finish": return "{\"finished\":false}";
      default: throw new Refused(404, "no such operation " + op);
    }
  }

  /** Marks played cards: the module played them (its play is checked on every computer); here they leave the hands. */
  synchronized void played(String game, int k) { final Game g = games.get(game); if (g != null) g.holder.put(k, "-"); }

  /** The cards a seat holds now (for the tests). */
  synchronized List<String> held(String game, String seat) {
    final Game g = games.get(game);
    final List<String> out = new ArrayList<>();
    if (g != null) for (Map.Entry<Integer, String> e : g.holder.entrySet()) if (seat.equals(e.getValue())) out.add(g.names.get(e.getKey()));
    return out;
  }

  synchronized int deckSize(String game) { final Game g = games.get(game); return g == null ? -1 : g.deck.size(); }

  // ------------------------------------------------------------------ slots and crypto

  /** A slot of card k held by owner (its context), locked to viewer's key when the viewer has claimed. */
  private String slot(Game g, String id, int k, String owner, String viewer) throws Exception {
    final String ctx = g.module + "|" + id + "|" + k + "|" + owner;
    final String fp = fp(ctx, g.names.get(k), g.salt.get(k));
    final String locked = g.pub.containsKey(viewer) ? lock(g.pub.get(viewer), ctx, g.names.get(k) + "|" + g.salt.get(k)) : null;
    return "{\"k\":" + k + ",\"fp\":" + q(fp) + ",\"locked\":" + (locked == null ? "null" : q(locked)) + "}";
  }

  private static String fp(String ctx, String card, String salt) throws Exception {
    return hex(MessageDigest.getInstance("SHA-256").digest((V + "|" + ctx + "|" + card + "|" + salt).getBytes(StandardCharsets.UTF_8)));
  }

  private static String lock(String seatPubB64, String ctx, String plain) throws Exception {
    final byte[] seatPub = Base64.getDecoder().decode(seatPubB64);
    final byte[] eScalar = rnd(32);
    final byte[] base = new byte[32]; base[0] = 9;
    final byte[] eph = x25519(eScalar, base);
    final byte[] salt = new byte[64];
    System.arraycopy(eph, 0, salt, 0, 32); System.arraycopy(seatPub, 0, salt, 32, 32);
    final byte[] aes = hkdf(x25519(eScalar, seatPub), salt, (V + "|" + ctx).getBytes(StandardCharsets.UTF_8), 32);
    final byte[] iv = rnd(12);
    final Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aes, "AES"), new GCMParameterSpec(128, iv));
    c.updateAAD(ctx.getBytes(StandardCharsets.UTF_8));
    final byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
    final byte[] all = new byte[32 + 12 + ct.length];
    System.arraycopy(eph, 0, all, 0, 32); System.arraycopy(iv, 0, all, 32, 12); System.arraycopy(ct, 0, all, 44, ct.length);
    return Base64.getEncoder().encodeToString(all);
  }

  private static byte[] hkdf(byte[] ikm, byte[] salt, byte[] info, int n) throws Exception {
    final Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(salt.length == 0 ? new byte[32] : salt, "HmacSHA256"));
    final byte[] prk = mac.doFinal(ikm), out = new byte[n];
    byte[] t = new byte[0];
    mac.init(new SecretKeySpec(prk, "HmacSHA256"));
    for (int i = 1, pos = 0; pos < n; i++) {
      mac.update(t); mac.update(info); mac.update((byte) i); t = mac.doFinal();
      final int c = Math.min(t.length, n - pos); System.arraycopy(t, 0, out, pos, c); pos += c;
    }
    return out;
  }

  /** X25519(scalar, point), raw little-endian, as vbase.hands.Hands does it. */
  private static byte[] x25519(byte[] scalar, byte[] point) throws Exception {
    final KeyFactory f = KeyFactory.getInstance("XDH");
    final KeyAgreement ka = KeyAgreement.getInstance("XDH");
    ka.init(f.generatePrivate(new XECPrivateKeySpec(NamedParameterSpec.X25519, scalar)));
    final byte[] be = new byte[33];
    for (int i = 0; i < 32; i++) be[32 - i] = point[i];
    be[1] &= 0x7f;
    ka.doPhase(f.generatePublic(new XECPublicKeySpec(NamedParameterSpec.X25519, new BigInteger(be))), true);
    return ka.generateSecret();
  }

  private String sig(String msg) throws Exception {
    final Signature s = Signature.getInstance("Ed25519");
    s.initSign(sign.getPrivate());
    s.update(msg.getBytes(StandardCharsets.UTF_8));
    return Base64.getEncoder().encodeToString(s.sign());
  }

  // ------------------------------------------------------------------ JSON, just enough

  private static byte[] rnd(int n) { final byte[] b = new byte[n]; RND.nextBytes(b); return b; }

  static String hex(byte[] b) {
    final StringBuilder s = new StringBuilder();
    for (byte x : b) s.append(String.format("%02x", x));
    return s.toString();
  }

  private static String q(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }

  private static String str(String json, String name) {
    final Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
    return m.find() ? m.group(1).replace("\\\"", "\"").replace("\\\\", "\\") : "";
  }

  private static int num(String json, String name) {
    final Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*(-?\\d+)").matcher(json);
    return m.find() ? Integer.parseInt(m.group(1)) : 0;
  }

  private static List<String> strs(String json, String name) {
    final List<String> out = new ArrayList<>();
    final Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(json);
    if (!m.find()) return out;
    final Matcher s = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(m.group(1));
    while (s.find()) out.add(s.group(1).replace("\\\"", "\"").replace("\\\\", "\\"));
    return out;
  }
}
