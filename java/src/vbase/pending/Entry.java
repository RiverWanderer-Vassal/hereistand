// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.pending;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One game waiting on the player: what the helper lists and counts. Made by a module ({@link Pending#report}), by a
 * game server the helper asks, or by the helper itself from a new move file in a watched folder.
 */
public final class Entry {
  /** Unique within its source, e.g. the server's game id or the save file's name. */
  public final String id;
  /** The game's name, e.g. "Waterloo 200". */
  public final String game;
  /** This game's own label, e.g. a scenario or room name; may be null. */
  public final String title;
  /** Who is waiting for the player; may be null. */
  public final String opponent;
  /** Since when it waits, epoch milliseconds; 0 when unknown. */
  public final long since;
  /** What opens it: a file (a save, log or module) or an https or vassal URL; may be null. */
  public final String open;

  public Entry(String id, String game, String title, String opponent, long since, String open) {
    this.id = id == null ? "" : id;
    this.game = game == null ? "" : game;
    this.title = title;
    this.opponent = opponent;
    this.since = since;
    this.open = open;
  }

  /** As the files carry it. */
  public Map<String, Object> toMap() {
    final Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", id);
    m.put("game", game);
    if (title != null) m.put("title", title);
    if (opponent != null) m.put("opponent", opponent);
    if (since > 0) m.put("since", since);
    if (open != null) m.put("open", open);
    return m;
  }

  /** From a file's or a server's map; null when it is not an entry. */
  public static Entry fromMap(Object o) {
    if (!(o instanceof Map)) return null;
    final Map<?, ?> m = (Map<?, ?>) o;
    final String id = Json.str(m, "id");
    if (id == null) return null;
    return new Entry(id, Json.str(m, "game"), Json.str(m, "title"), Json.str(m, "opponent"), Json.num(m, "since", 0),
      Json.str(m, "open"));
  }

  /** One line for the helper's menu: game, title and opponent. */
  public String label() {
    final StringBuilder b = new StringBuilder(game.isEmpty() ? id : game);
    if (title != null && !title.isEmpty()) b.append(": ").append(title);
    if (opponent != null && !opponent.isEmpty()) b.append(" (").append(opponent).append(')');
    return b.toString();
  }

  @Override public String toString() { return label(); }
}
