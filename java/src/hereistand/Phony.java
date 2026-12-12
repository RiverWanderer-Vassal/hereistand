// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

import java.util.ArrayList;
import java.util.List;

/**
 * Phony War markers (9.6 step 6): after an intervention for Scotland or Venice the declarer loses 1 VP until a land
 * combat or assault between it and the minor or the intervening power; peace with the intervener first makes the loss
 * permanent. Global property PhonyWars "declarer:minor:intervener[:fixed],...".
 */
final class Phony {
  private Phony() { }

  static List<String[]> all() {
    final List<String[]> out = new ArrayList<>();
    for (String e : Engine.prop("PhonyWars").split(",")) if (!e.isEmpty()) out.add(e.split(":", -1));
    return out;
  }

  static Command store(List<String[]> l) {
    final List<String> s = new ArrayList<>();
    for (String[] f : l) s.add(String.join(":", f));
    return Engine.set("PhonyWars", String.join(",", s));
  }

  /** The VP the power loses to Phony War markers. */
  static int vp(String power) {
    int n = 0;
    for (String[] f : all()) if (f[0].equals(power)) n++;
    return n;
  }

  /** A land combat or assault between the two: a Phony War marker of either against the other comes off (9.6). */
  static Command fight(String a, String b) {
    final List<String[]> keep = new ArrayList<>();
    Command c = new NullCommand();
    for (String[] f : all()) {
      final boolean fixed = f.length > 3 && "fixed".equals(f[3]);
      final boolean hit = !fixed && ((f[0].equals(a) && (f[1].equals(b) || f[2].equals(b))) || (f[0].equals(b) && (f[1].equals(a) || f[2].equals(a))));
      if (!hit) { keep.add(f); continue; }
      c = c.append(removeMarker(f[1])).append(Setup.say(Data.The(f[0]) + " fights " + (f[0].equals(a) ? b : a) + ": its Phony War marker for " + f[1] + " comes off (9.6)."));
    }
    return keep.size() == all().size() ? c : c.append(store(keep));
  }

  /** Peace with the intervening power before such a combat: the -1 VP is permanent (9.6). */
  static Command peace(String a, String b) {
    final List<String[]> l = all();
    boolean changed = false;
    Command c = new NullCommand();
    for (String[] f : l) {
      if (f.length > 3) continue;
      if ((f[0].equals(a) && f[2].equals(b)) || (f[0].equals(b) && f[2].equals(a))) {
        l.set(l.indexOf(f), new String[] {f[0], f[1], f[2], "fixed"});
        changed = true;
        c = c.append(Setup.say(Data.The(f[0]) + " made peace with " + Data.the(f[2]) + " before fighting: its Phony War -1 VP is permanent (9.6)."));
      }
    }
    return changed ? c.append(store(l)) : c;
  }

  static Command removeMarker(String minor) {
    for (GamePiece g : Engine.pieces(Engine.map("Power Cards"))) {
      if ((minor + " phony war -1 VP").equals(Engine.name(g))) { final Command r = new RemovePiece(g); r.execute(); return r; }
    }
    return new NullCommand();
  }
}
