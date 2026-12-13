// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.fair;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Client of the Fair Play service (docs/fair-play.md): a game id, and a signed seed for each roll.
 * POST /games {module, label, secret?} -&gt; {gameId}; POST /games/{id}/rolls {n, actionHash} -&gt; {n, seed, sig};
 * GET /games/{id}/audit (?format=json). Numbers run 1, 2, 3 ... per game and each is bound to one roll.
 * The same calls as the C&amp;C UE modules' ccue.vassal.DiceService.
 */
public final class DiceService {
  private DiceService() {}

  /** The service's address. Released modules use it, so it stays; -Dvbase.diceUrl points tests at a local copy. */
  public static final String HOME = "https://dice.commandsandcolors.workers.dev";
  public static volatile String url = System.getProperty("vbase.diceUrl", HOME);
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  /** A signed seed. */
  public static final class Roll { public int n; public String seed, sig; }

  /** A refusal (status and the service's message). */
  public static final class Refused extends Exception {
    private static final long serialVersionUID = 1L;
    public final int status;
    public Refused(int status, String msg) { super(msg); this.status = status; }
    /** The module's games need the player signed in with Discord (Tools > Sign in with Discord…); they are not. */
    public boolean signIn() { return status == 401; }
    /** The player's account is banned from Fair Play (Mark bans through his Discord server). */
    public boolean banned() { return status == 403 && String.valueOf(getMessage()).toLowerCase().contains("banned"); }
    /** A capacity limit, not cheating: the roll may be made here, unsecured. */
    public boolean capacity() { return status == 503 || (status == 409 && String.valueOf(getMessage()).contains("limit")); }
  }

  /**
   * The player's secret for the service (the one /players/* take: vbase.room's Identity notes secret), sent with a new
   * game so the service knows who started it; null when there is none. Modules whose games need Discord sign-in
   * are refused without a signed-in player (Refused.signIn).
   */
  public static volatile java.util.function.Supplier<String> player = () -> {
    try { return vbase.room.Identity.local().notesSecret(); } catch (Throwable t) { return null; }
  };

  /** Opens the module's "Sign in with Discord" window (set by vbase.room's TurnBased); null when there is none. */
  public static volatile Runnable signInWindow;

  private static String base() { return url.replaceAll("/+$", ""); }

  private static HttpResponse<String> send(HttpRequest.Builder b) throws Exception {
    return HTTP.send(b.timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofString());
  }

  static String post(String path, String body) throws Exception {
    final HttpResponse<String> res = send(HttpRequest.newBuilder(URI.create(base() + path))
      .header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)));
    if (res.statusCode() != 200 && res.statusCode() != 201) throw new Refused(res.statusCode(), error(res.body()));
    return res.body();
  }

  private static String error(String json) {
    try { return field(json, "error"); } catch (RuntimeException e) { return json; }
  }

  static String field(String json, String name) {
    final Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*(\"((?:[^\"\\\\]|\\\\.)*)\"|(-?\\d+))").matcher(json);
    if (!m.find()) throw new IllegalStateException("Fair Play service: no " + name);
    return m.group(2) != null ? m.group(2) : m.group(3);
  }

  static String quote(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }

  /**
   * A new game. The label (up to 200 characters, shown on the audit page) names the scenario only: never a player's
   * name, Vassal password or any other personal detail.
   */
  public static String newGame(String module, String label) throws Exception {
    final String l = label == null ? "" : label.length() > 200 ? label.substring(0, 200) : label;
    String secret = null;
    try { secret = player.get(); } catch (RuntimeException ignored) { }
    return field(post("/games", "{\"module\":" + quote(module) + ",\"label\":" + quote(l)
      + (secret != null && secret.matches("[0-9a-f]{32,128}") ? ",\"secret\":" + quote(secret) : "") + "}"), "gameId");
  }

  /**
   * The signed seed for roll n of a game, or for the number the service expects next (after an undo the numbers the
   * undone rolls took stay used). A rate limit is waited out up to {@code waits} times, with the same number.
   * Throws Refused for anything else.
   */
  public static Roll roll(String game, int n, String hash, int waits) throws Exception {
    hash = hash.toLowerCase();
    final Map<Integer, String> mine = issued.get(game);
    if (mine != null && !mine.isEmpty()) {
      final int last = mine.keySet().stream().mapToInt(Integer::intValue).max().getAsInt();
      if (n <= last && !hash.equals(mine.get(n))) n = last + 1;
    }
    int tries = 0;
    while (true) {
      try {
        final String b = post("/games/" + game + "/rolls", "{\"n\":" + n + ",\"actionHash\":\"" + hash + "\"}");
        final Roll r = new Roll();
        r.n = Integer.parseInt(field(b, "n")); r.seed = field(b, "seed"); r.sig = field(b, "sig");
        issued.computeIfAbsent(game, g -> new ConcurrentHashMap<>()).put(r.n, hash);
        return r;
      }
      catch (Refused e) {
        if (e.status == 429 && tries++ < waits) { Thread.sleep(2000L * tries); continue; }
        if (e.status == 409 && !e.capacity() && tries++ < 2) {
          final int last = lastIssued(game);   // behind (another computer rolled, or rolls were undone)
          if (last + 1 != n) { n = last + 1; continue; }
        }
        throw e;
      }
    }
  }

  private static final Map<String, Map<Integer, String>> issued = new ConcurrentHashMap<>();

  /** The highest number the service has issued for a game (from its audit record), or 0. */
  public static int lastIssued(String game) throws Exception {
    final HttpResponse<String> res = send(HttpRequest.newBuilder(URI.create(base() + "/games/" + game + "/audit?format=json")).GET());
    if (res.statusCode() != 200) throw new Refused(res.statusCode(), error(res.body()));
    int max = 0;
    final Matcher m = Pattern.compile("\\{[^{}]*\"n\"\\s*:\\s*(\\d+)[^{}]*\"outcome\"\\s*:\\s*\"issued\"[^{}]*\\}").matcher(res.body());
    while (m.find()) max = Math.max(max, Integer.parseInt(m.group(1)));
    return max;
  }

  /** The audit page of a game: every request, refusals highlighted. */
  public static String auditUrl(String game) { return base() + "/games/" + game + "/audit"; }
}
