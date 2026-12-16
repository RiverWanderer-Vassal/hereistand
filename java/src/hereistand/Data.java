// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The game's data, read from the module (build.py writes data/map.txt and data/powers.txt from src/data): spaces,
 * connections, passes, ports and sea zones (2.1, 2.5), the power cards' key boxes (4, 6.2), rulers (3.3) and cards.
 */
final class Data {
  private Data() { }

  /** A power in a sentence: "the Ottoman", "the Papacy", but "England", "France" (no article for a country's name). */
  static String the(String pw) { return Set.of("England", "France").contains(pw) ? pw : "the " + pw; }

  static String The(String pw) { return Set.of("England", "France").contains(pw) ? pw : "The " + pw; }

  static final List<String> MAJORS = List.of("Ottoman", "Hapsburg", "England", "France", "Papacy", "Protestant");
  /** Home cards by number (6.1): the Papacy has two. */
  static final Map<Integer, String> HOME = Map.of(1, "Ottoman", 2, "Hapsburg", 3, "England", 4, "France",
                                                  5, "Papacy", 6, "Papacy", 7, "Protestant");
  static final List<String> ELECTORATES = List.of("Augsburg", "Mainz", "Trier", "Cologne", "Wittenberg", "Brandenburg");

  static final class Space {
    final String name, home, type, language;
    final int x, y;
    final Set<String> adjacent = new LinkedHashSet<>(), passes = new LinkedHashSet<>(), seas = new LinkedHashSet<>();
    Space(String[] f) {
      name = f[1]; x = Integer.parseInt(f[2]); y = Integer.parseInt(f[3]); home = f[4]; type = f[5];
      language = f.length > 6 ? f[6] : "";
    }
    boolean key() { return "key".equals(type) || "capital".equals(type); }
    /** Fortified as printed, or by a Fortress marker (Trace Italienne, Knights of St. John, Pirate Haven: Fortresses). */
    // Stirling is a fortress in the 500th (Upgrade Kit, Scenario Book); the original map has it unfortified
    boolean fortified() { return (!"unfortified".equals(type) && !("Stirling".equals(name) && Cards.originalEdition())) || fortress(name); }
  }

  static boolean fortress(String name) {
    try {
      final String f = Engine.prop("Fortresses");
      return !f.isEmpty() && java.util.Arrays.asList(f.split(",")).contains(name);
    }
    catch (RuntimeException e) { return false; }   // no game loaded
  }

  static final class Box {
    final int cards, vp, x, y;
    Box(String[] f) { cards = Integer.parseInt(f[3]); vp = Integer.parseInt(f[4]); x = Integer.parseInt(f[5]); y = Integer.parseInt(f[6]); }
  }

  /** A debater as printed on his counter (18.2, PAC-3): zone Papacy, German, French or English. */
  static final class Debater {
    final String name, zone, bonus;
    final int value, turn;          // turn of entry, printed on the counter's back (8.2)
    final boolean afterCranmer;     // printed "T:4?": waits for the reformer Cranmer (8.2)
    Debater(String[] f) {
      name = f[1]; zone = f[2]; value = Integer.parseInt(f[3]); bonus = f[4];
      turn = f.length > 5 && !f[5].isEmpty() ? Integer.parseInt(f[5]) : 1;
      afterCranmer = f.length > 6 && "C".equals(f[6]);
    }
    boolean papal() { return "Papacy".equals(zone); }
  }

  /** An army leader as printed on his counter (5.1). */
  static final class Leader {
    final String name, power;
    final int battle, command;
    Leader(String[] f) { name = f[1]; power = f[2]; battle = Integer.parseInt(f[3]); command = Integer.parseInt(f[4]); }
  }

  static final class Ruler {
    final String name, power;
    final int admin, bonus;
    Ruler(String[] f) { name = f[1]; power = f[2]; admin = Integer.parseInt(f[3]); bonus = Integer.parseInt(f[4]); }
  }

  static final class Card {
    final String title, text;
    private final String type, entry;
    final int number;
    final boolean twoPlayer, removed;
    Card(String[] f) {
      title = f[1]; number = Integer.parseInt(f[2]); type = f[3]; entry = f[4]; twoPlayer = f.length > 5 && "2P".equals(f[5]);
      removed = f.length > 6 && f[6].startsWith("Yes");   // "Remove from deck if played as event" (6.2)
      text = f.length > 7 ? f[7] : "";
    }
    /** The card's type in the edition this game follows (Cards.ORIGINAL: the 2010 deck differs on a few cards). */
    String type() { final String[] o = Cards.original(number); return o != null && o[1] != null ? o[1] : type; }
    /** The card's turn of entry in the edition this game follows. */
    String entry() { final String[] o = Cards.original(number); return o != null && o[2] != null ? o[2] : entry; }
  }

  static final Map<String, Space> SPACES = new LinkedHashMap<>();
  static final Map<String, int[]> SEAS = new LinkedHashMap<>();
  /** Where each sea zone's Piracy marker goes: beside its ships, inside the zone (build.py sea_marker_point; 16.4). */
  static final Map<String, int[]> SEA_MARK = new LinkedHashMap<>();
  static final Map<String, Set<String>> SEA_ADJ = new HashMap<>();
  static final Map<String, List<Box>> BOXES = new LinkedHashMap<>();
  static final Map<String, Ruler> RULERS = new LinkedHashMap<>();
  static final Map<String, Card> CARDS = new LinkedHashMap<>();
  static final Map<String, Debater> DEBATERS = new LinkedHashMap<>();
  static final Map<String, Leader> LEADERS = new LinkedHashMap<>();
  private static boolean loaded;

  static synchronized void load() {
    if (loaded) return;
    for (String l : Setup.read("data/map.txt")) {
      final String[] f = l.split("\\|", -1);
      switch (f[0]) {
        case "S": SPACES.put(f[1], new Space(f)); break;
        case "C": SPACES.get(f[1]).adjacent.add(f[2]); SPACES.get(f[2]).adjacent.add(f[1]); break;
        case "P":
          SPACES.get(f[1]).adjacent.add(f[2]); SPACES.get(f[2]).adjacent.add(f[1]);
          SPACES.get(f[1]).passes.add(f[2]); SPACES.get(f[2]).passes.add(f[1]);
          break;
        case "O": for (String s : f[2].split(",")) SPACES.get(f[1]).seas.add(s); break;
        case "A":
          SEA_ADJ.computeIfAbsent(f[1], k -> new LinkedHashSet<>()).add(f[2]);
          SEA_ADJ.computeIfAbsent(f[2], k -> new LinkedHashSet<>()).add(f[1]);
          break;
        case "Z":
          SEAS.put(f[1], new int[] {Integer.parseInt(f[2]), Integer.parseInt(f[3])});
          if (f.length > 5) SEA_MARK.put(f[1], new int[] {Integer.parseInt(f[4]), Integer.parseInt(f[5])});
          break;
        default: break;
      }
    }
    for (String l : Setup.read("data/powers.txt")) {
      final String[] f = l.split("\\|", -1);
      switch (f[0]) {
        case "B": BOXES.computeIfAbsent(f[1], k -> new ArrayList<>()).add(new Box(f)); break;
        case "R": RULERS.put(f[1], new Ruler(f)); break;
        case "K": CARDS.put(f[1], new Card(f)); break;
        case "D": DEBATERS.put(f[1], new Debater(f)); break;
        case "L": LEADERS.put(f[1], new Leader(f)); break;
        default: break;
      }
    }
    loaded = true;
  }
}
