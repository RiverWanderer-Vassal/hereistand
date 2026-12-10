// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.discord;

import VASSAL.Info;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Player;
import VASSAL.chat.Room;
import VASSAL.command.Command;
import VASSAL.configure.StringEnumConfigurer;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The player's Discord status for any module: "Playing Vassal", then the game's name (or its scenario) and a line
 * such as "Online vs Anna · Turn 3", with the module's picture and the Vassal logo as its badge (docs/discord.md).
 *
 * <p>One shared Discord application, "Vassal" ({@link #APPLICATION_ID}); each module has its own picture in it, keyed by
 * {@link Host#asset()}. The module preference "Show on my Discord status" has four levels: nothing, the game only, the
 * game and the turn (the default), everything including the other players' names.
 *
 * <p>Rules: the Player only, never the Editor; never {@code GameModule.getUserId()} (it is the player's Vassal
 * password: other players' names come from the server room); the window last brought to the front wins when several
 * modules are open; failures are silent; {@code -DVASSAL.discord=false} turns it off; with no Discord app running there
 * is simply no status.
 *
 * <pre>  DiscordStatus.start(host);   // once, from the module's addTo
 *  DiscordStatus.changed();      // when the turn, phase or scenario changes (any thread)
 *  DiscordStatus.stop();         // when the module closes (optional)</pre>
 */
public final class DiscordStatus implements GameComponent {
  /** Vassal's Discord application, "Vassal". The id is public: every module ships it. */
  public static final String APPLICATION_ID = "1575791165649715240";
  /** The Vassal logo in the application's Rich Presence art assets. */
  public static final String VASSAL_IMAGE = "vassal";

  public static final String PREF_KEY = "DiscordStatus";
  /** The stored levels. The turn level is stored as "battle", as the C&amp;C modules store it: keep it, so a player's setting
   *  carries over between modules. */
  public static final String NOTHING = "nothing", GAME = "game", TURN = "battle", EVERYTHING = "everything";
  static final String[] LEVELS = {NOTHING, GAME, TURN, EVERYTHING};
  public static final String SYSTEM_PROPERTY = "VASSAL.discord";
  private static final int REFRESH_MILLIS = 15_000;

  /** What the module tells the status. Only {@link #name()} and {@link #asset()} are required. */
  public interface Host {
    /** The game's name as players know it, e.g. "Waterloo 200". */
    String name();
    /** The module's picture in the "Vassal" Discord application's art assets, e.g. "waterloo200". */
    String asset();
    /** The preferences tab for the option (default: the module's name). */
    default String prefsTab() { return name(); }
    /** The first line: the game, or the game and its scenario (default: the name). */
    default String details() { return name(); }
    /** True before the game proper starts (deployment, set-up). */
    default boolean settingUp() { return false; }
    /** True when a computer player (bot) plays a side on this computer. */
    default boolean bot() { return false; }
    /** True once the game has ended. */
    default boolean over() { return false; }
    /** Where the game stands, shown at the turn level and above, e.g. "Turn 3 (15:00 to 17:00)"; null for nothing. */
    default String turn() { return null; }
    /** A turn-based game on the server: "Turn-based" replaces "Online"/"Solo" (vbase.room); null when not one. */
    default String turnBased() { return null; }
    /** The game's own words for a key (translations), or null for the English built in. */
    default String text(String key, Object... args) { return null; }
  }

  private static DiscordStatus running;

  private final GameModule module;
  private final Host host;
  private StringEnumConfigurer pref;
  private DiscordPresence presence;
  private final long moduleStart = System.currentTimeMillis() / 1000;
  private long gameStart = moduleStart;

  /** Starts the status, once. Nothing in the Editor, under test, with -DVASSAL.discord=false, or on any trouble. */
  public static void start(Host host) {
    if ("false".equalsIgnoreCase(System.getProperty(SYSTEM_PROPERTY)) || Boolean.getBoolean("vbase.test")
        || running != null || host == null) return;
    try {
      final GameModule gm = GameModule.getGameModule();
      if (gm == null || gm.isEditorOpen()) return;
      running = new DiscordStatus(gm, host);
    }
    catch (RuntimeException | LinkageError e) {
      running = null;
    }
  }

  /** Something the status shows has changed (turn, phase, a log opened): works it out again. Any thread. */
  public static void changed() {
    final DiscordStatus s = running;
    if (s == null) return;
    if (SwingUtilities.isEventDispatchThread()) s.refresh(false);
    else SwingUtilities.invokeLater(() -> s.refresh(false));
  }

  /** Clears the status and stops (the module is closing). */
  public static void stop() {
    final DiscordStatus s = running;
    running = null;
    if (s != null && s.presence != null) { s.presence.clear(); s.presence.stop(); }
  }

  private DiscordStatus(GameModule gm, Host host) {
    module = gm;
    this.host = host;
    if (gm.getPrefs().getOption(PREF_KEY) == null) {
      final String[] labels = labels(host);
      pref = new StringEnumConfigurer(PREF_KEY, t(host, "discord.pref"), labels);
      gm.getPrefs().addOption(host.prefsTab(), pref);
      if (pref.getValueString() == null || pref.getValueString().isEmpty()) pref.setValue(labels[2]);
      pref.addPropertyChangeListener(e -> refresh(false));
    }
    gm.getGameState().addGameComponent(this);
    final JFrame frame = gm.getPlayerWindow();
    if (frame != null) frame.addWindowListener(new WindowAdapter() {
      @Override public void windowActivated(WindowEvent e) { refresh(true); }
    });
    // picks up what nothing tells us about, such as a turn ending or players joining the room
    final Timer timer = new Timer(REFRESH_MILLIS, e -> refresh(false));
    timer.setRepeats(true);
    timer.start();
    refresh(false);
  }

  @Override public void setup(boolean gameStarting) {
    gameStart = System.currentTimeMillis() / 1000;
    refresh(false);
  }

  @Override public Command getRestoreCommand() { return null; }

  static String[] labels(Host h) {
    return new String[] {t(h, "discord.level.nothing"), t(h, "discord.level.game"), t(h, "discord.level.turn"),
                         t(h, "discord.level.everything")};
  }

  /** The stored level as one of LEVELS (its label in any language here, or the level itself); default the turn level. */
  static String levelOf(String v, Host h) {
    final String[] labels = labels(h);
    for (int i = 0; i < LEVELS.length; i++) {
      if (LEVELS[i].equalsIgnoreCase(String.valueOf(v)) || labels[i].equals(v) || ENGLISH.get(KEYS[i]).equals(v)) return LEVELS[i];
    }
    return TURN;
  }

  private void refresh(boolean reassert) {
    try {
      final String level = levelOf(pref == null ? null : pref.getValueString(), host);
      if (NOTHING.equals(level)) {
        if (presence != null) { presence.clear(); presence.stop(); presence = null; }
        return;
      }
      final DiscordActivity a = facts(level).toActivity();
      if (presence == null) presence = new DiscordPresence(APPLICATION_ID);
      if (reassert) presence.reassert(a); else presence.set(a);
    }
    catch (RuntimeException | LinkageError e) {
      // never trouble the player with the status
    }
  }

  private Facts facts(String level) {
    final Facts f = new Facts(host);
    f.level = level;
    f.version = module.getGameVersion();
    f.vassalVersion = Info.getVersion();
    f.open = module.getGameState().isGameStarted();
    if (f.open) {
      f.settingUp = host.settingUp();
      f.turn = host.turn();
      f.over = host.over();
      f.bot = host.bot();
      f.turnBased = host.turnBased();
    }
    f.details = host.details();
    f.reviewing = module.getGameFileMode() == GameModule.GameFileMode.REPLAYING_GAME;
    f.online = module.isMultiplayerConnected();
    f.otherPlayers = otherPlayers();
    f.start = f.open ? gameStart : moduleStart;
    return f;
  }

  /** The other players' names in our server room, or null when not in one. Never getUserId(). */
  private List<String> otherPlayers() {
    if (!(module.getServer() instanceof ChatServerConnection)) return null;
    final ChatServerConnection server = (ChatServerConnection) module.getServer();
    if (!server.isConnected()) return null;
    final Room room = server.getRoom();
    if (room == null) return null;
    final Player me = server.getUserInfo();
    final List<String> names = new ArrayList<>();
    for (Player p : room.getPlayerList()) if (me == null || !p.equals(me)) names.add(p.getName());
    return names;
  }

  /** Everything the status is made from, apart from Vassal, so the lines can be tested on their own. */
  static final class Facts {
    final Host host;
    String level = TURN;
    String version, vassalVersion, details, turn, turnBased;
    boolean open, settingUp, over, bot, reviewing, online;
    List<String> otherPlayers;
    long start;

    Facts(Host host) { this.host = host; }

    String state() {
      final boolean turnLevel = TURN.equals(level) || EVERYTHING.equals(level);
      final boolean everything = EVERYTHING.equals(level);
      if (reviewing) return t(host, "discord.reviewing");
      if (!open) return t(host, "discord.opening");
      if (settingUp) return t(host, "discord.settingUp");
      final int others = otherPlayers == null ? 0 : otherPlayers.size();
      String state;
      if (turnBased != null) state = turnLevel ? turnBased : t(host, "discord.turnBased");
      else if (online) {
        if (everything && others > 0) state = t(host, "discord.onlineVs", String.join(", ", otherPlayers));
        else if (others > 0) state = t(host, "discord.onlinePlayers", others + 1);
        else state = t(host, "discord.online");
      }
      else state = turnLevel && bot ? t(host, "discord.soloBot") : t(host, "discord.solo");
      if (turnLevel) {
        if (over) state += " · " + t(host, "discord.over");
        else if (turn != null && !turn.trim().isEmpty()) state += " · " + turn.trim();
      }
      return state;
    }

    DiscordActivity toActivity() {
      final String name = host.name();
      final String moduleText = version == null || version.trim().isEmpty() ? name : name + " " + version;
      final String first = GAME.equals(level) || details == null || details.trim().isEmpty() ? name : details;
      return DiscordActivity.builder().details(first).state(state()).startTimestamp(start)
                            .largeImage(host.asset(), moduleText).smallImage(VASSAL_IMAGE, "Vassal " + vassalVersion).build();
    }
  }

  // ---- texts: English built in; Host.text first

  static final String[] KEYS = {"discord.level.nothing", "discord.level.game", "discord.level.turn", "discord.level.everything"};
  static final Map<String, String> ENGLISH = new HashMap<>();
  static {
    ENGLISH.put("discord.pref", "Show on my Discord status");
    ENGLISH.put("discord.level.nothing", "Nothing");
    ENGLISH.put("discord.level.game", "The game only");
    ENGLISH.put("discord.level.turn", "The game and the turn");
    ENGLISH.put("discord.level.everything", "Everything, including other players’ names");
    ENGLISH.put("discord.reviewing", "Reviewing a log");
    ENGLISH.put("discord.opening", "Opening a game");
    ENGLISH.put("discord.settingUp", "Setting up");
    ENGLISH.put("discord.online", "Online");
    ENGLISH.put("discord.onlineVs", "Online vs {0}");
    ENGLISH.put("discord.onlinePlayers", "Online · {0} players");
    ENGLISH.put("discord.solo", "Solo");
    ENGLISH.put("discord.soloBot", "Solo vs the bot");
    ENGLISH.put("discord.turnBased", "Turn-based");
    ENGLISH.put("discord.over", "Game over");
  }

  static String t(Host h, String key, Object... args) {
    String s = null;
    try { s = h == null ? null : h.text(key, args); } catch (RuntimeException ignored) { /* English */ }
    if (s != null && !s.isEmpty() && !s.equals(key)) return s;
    final String p = ENGLISH.getOrDefault(key, key);
    return args.length == 0 ? p : MessageFormat.format(p.replace("'", "''"), args);
  }
}
