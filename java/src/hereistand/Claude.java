// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * The Claude API, for the optional Claude diplomacy (Talks). The player's own key, model and spending cap live in this
 * computer's Java preferences only: never in a save, the log, a test report or a game room. Standard Java only (the
 * module runs inside Vassal, so no SDK jar): one POST to /v1/messages with a JSON-schema answer.
 * <p>A candidate for vassal-base once a second module wants it (the core thread owns that move).
 */
final class Claude {
  private Claude() { }

  /** Model ids and prices in dollars per million tokens: input, cache read, cache write (5 minutes), output
   *  (platform.claude.com pricing, 2026-12-14). */
  static final Map<String, double[]> MODELS = new LinkedHashMap<>();
  static {
    MODELS.put("claude-sonnet-5-5", new double[] {2.0, 0.10, 2.5, 10.0});
    MODELS.put("claude-haiku-5-5", new double[] {0.10, 0.01, 0.125, 0.50});
    MODELS.put("claude-opus-5-5", new double[] {4.0, 0.20, 5.0, 20.0});
  }
  static final Map<String, String> MODEL_NAMES = Map.of("claude-sonnet-5-5", "Claude Sonnet 5.5 (about ten times the cost)",
      "claude-haiku-5-5", "Claude Haiku 5.5 (recommended, cheapest)", "claude-opus-5-5", "Claude Opus 5.5 (strongest)");

  private static final String URL = "https://api.anthropic.com/v1/messages";
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

  /** Tests and the trial put a stand-in here: request JSON in, response JSON out. */
  static UnaryOperator<String> backend = null;
  /** A key given for this run only (the trial reads ANTHROPIC_API_KEY); never stored. */
  static String runKey = "";

  private static java.util.prefs.Preferences prefs() { return java.util.prefs.Preferences.userNodeForPackage(Claude.class); }

  static String key() {
    if (!runKey.isEmpty()) return runKey;
    try { return prefs().get("claudeKey", ""); } catch (RuntimeException e) { return ""; }
  }
  static void setKey(String k) { prefs().put("claudeKey", k == null ? "" : k.trim()); }
  static String model() {
    final String m = System.getProperty("claude.model", "");
    if (MODELS.containsKey(m)) return m;
    try { final String p = prefs().get("claudeModel", ""); return MODELS.containsKey(p) ? p : "claude-haiku-5-5"; } catch (RuntimeException e) { return "claude-haiku-5-5"; }   // trial 2026-12-14: Haiku as fast at a tenth of the cost
  }
  static void setModel(String m) { if (MODELS.containsKey(m)) prefs().put("claudeModel", m); }
  /** The most one game may spend, in dollars (default 5). */
  static double cap() { try { return prefs().getDouble("claudeCap", 5.0); } catch (RuntimeException e) { return 5.0; } }
  static void setCap(double d) { prefs().putDouble("claudeCap", Math.max(0.5, d)); }
  static boolean enabled() {
    if (backend != null || !runKey.isEmpty()) return true;
    try { return prefs().getBoolean("claudeOn", false) && !key().isEmpty(); } catch (RuntimeException e) { return false; }
  }
  static void setEnabled(boolean on) { prefs().putBoolean("claudeOn", on); }

  /** One answer: the parsed JSON object Claude wrote, its cost in dollars and the token counts. */
  static final class Answer {
    Map<?, ?> json;
    double dollars;
    long in, cached, written, out;
    String error = "";
    long millis;
  }

  /**
   * Asks Claude. system: the stable instructions (cached); context: the board and limits now; turns: the talk so far,
   * alternating "user" and "assistant" texts, ending with "user"; schema: the JSON schema of the answer.
   */
  static Answer ask(String system, String context, List<String[]> turns, Map<String, Object> schema) {
    final Answer a = new Answer();
    final long t0 = System.currentTimeMillis();
    final String model = model();
    final Map<String, Object> req = new LinkedHashMap<>();
    req.put("model", model);
    req.put("max_tokens", 4000);
    req.put("cache_control", Map.of("type", "ephemeral"));
    req.put("system", system);
    final Map<String, Object> oc = new LinkedHashMap<>();
    oc.put("effort", "low");   // a short reply in character: low effort is enough, and cheapest
    oc.put("format", Map.of("type", "json_schema", "schema", schema));
    req.put("output_config", oc);
    if (!model.startsWith("claude-haiku")) req.put("fallbacks", "default");   // a declined reply is rerun on a fallback model
    final List<Object> msgs = new ArrayList<>();
    boolean first = true;
    for (String[] t : turns) {
      final String text = first && "user".equals(t[0]) ? context + "\n\n" + t[1] : t[1];
      first = false;
      msgs.add(Map.of("role", t[0], "content", text));
    }
    req.put("messages", msgs);
    final String body = vbase.pending.Json.write(req);
    String res;
    try {
      if (backend != null) res = backend.apply(body);
      else {
        final String key = key();
        if (key.isEmpty()) { a.error = "No Claude API key (Tools > Claude diplomacy)."; return a; }
        final HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(90))
          .header("content-type", "application/json").header("x-api-key", key).header("anthropic-version", "2026-10-21");
        if (!model.startsWith("claude-haiku")) b.header("anthropic-beta", "server-side-fallback-2026-07-01");
        final HttpResponse<String> r = HTTP.send(b.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        res = r.body();
        if (r.statusCode() != 200) { a.error = "Claude API error " + r.statusCode() + errorText(res); return a; }
      }
    }
    catch (Exception e) { a.error = "Claude API not reached: " + e.getClass().getSimpleName(); return a; }
    finally { a.millis = System.currentTimeMillis() - t0; }
    try {
      final Map<?, ?> m = (Map<?, ?>) vbase.pending.Json.parse(res);
      final Map<?, ?> u = m.get("usage") instanceof Map ? (Map<?, ?>) m.get("usage") : Map.of();
      a.in = num(u.get("input_tokens"));
      a.cached = num(u.get("cache_read_input_tokens"));
      a.written = num(u.get("cache_creation_input_tokens"));
      a.out = num(u.get("output_tokens"));
      final double[] p = MODELS.get(String.valueOf(m.get("model")).startsWith("claude-") && MODELS.containsKey(String.valueOf(m.get("model"))) ? String.valueOf(m.get("model")) : model);
      a.dollars = (a.in * p[0] + a.cached * p[1] + a.written * p[2] + a.out * p[3]) / 1_000_000.0;
      if ("refusal".equals(m.get("stop_reason"))) { a.error = "Claude declined to answer."; return a; }
      if ("max_tokens".equals(m.get("stop_reason"))) { a.error = "Claude's answer was cut off."; return a; }
      String text = "";
      if (m.get("content") instanceof List) for (Object o : (List<?>) m.get("content")) {
        if (o instanceof Map && "text".equals(((Map<?, ?>) o).get("type"))) text += String.valueOf(((Map<?, ?>) o).get("text"));
      }
      a.json = (Map<?, ?>) vbase.pending.Json.parse(text.trim());
    }
    catch (RuntimeException e) { a.error = "Claude's answer could not be read."; }
    return a;
  }

  private static long num(Object o) { return o instanceof Number ? ((Number) o).longValue() : 0; }

  private static String errorText(String res) {
    try {
      final Map<?, ?> m = (Map<?, ?>) vbase.pending.Json.parse(res);
      final Object e = m.get("error");
      return e instanceof Map ? ": " + ((Map<?, ?>) e).get("message") : "";
    }
    catch (RuntimeException ex) { return ""; }
  }
}
