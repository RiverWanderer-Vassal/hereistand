// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;

/**
 * Six-power events that activate or deactivate minor powers (22.2, 22.4): Andrea Doria (68), Auld Alliance (69),
 * Diplomatic Marriage (73), Venetian Alliance (108) and Rough Wooing (116). Each "OR" half of a card stands alone
 * (FAQ, Diplomatic Marriage). Diplomatic Marriage's suing-for-peace half is in Sue ("marriage"); Auld Alliance and
 * Venetian Alliance as the payment for an intervention in Segments.pay.
 */
final class MinorEvents {
  private MinorEvents() { }

  // ------------------------------------------------------------------ what each card may do now

  /** Andrea Doria's top half: France, the Hapsburgs or the Papacy take Genoa as their ally. */
  static boolean doriaGenoa(String pw) {
    return List.of("France", "Hapsburg", "Papacy").contains(pw) && !pw.equals(Minor.ally("Genoa"));
  }

  /** Andrea Doria's bottom half: Doria at sea next to 2 Ottoman-controlled ports, his power at war with the Ottoman. */
  static GamePiece doriaAtSea() {
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) {
      if (!"Andrea Doria".equals(Engine.name(g))) continue;
      final String z = Naval.where(g), ctl = Naval.owner(g);
      if (!Naval.isSea(z) || !Land.ORDER.contains(ctl) || !Land.atWar(ctl, "Ottoman")) return null;
      int ports = 0;
      for (Data.Space s : Data.SPACES.values()) if (s.seas.contains(z) && "Ottoman".equals(Engine.control(s))) ports++;
      return ports >= 2 ? g : null;
    }
    return null;
  }

  /** Auld Alliance (69): what this power may do with Scotland, or "". */
  static String auld(String pw) {
    final String a = Minor.ally("Scotland");
    if ("France".equals(pw)) {
      if (a.isEmpty()) return "activate";
      if ("France".equals(a)) return auldSpaces().isEmpty() ? "" : "regulars";
      return "deactivate";
    }
    if ("England".equals(pw) && !a.isEmpty()) return "deactivate";
    return "";
  }

  /** Scottish home spaces under French control, not under siege (card 69). */
  static List<Data.Space> auldSpaces() {
    final List<Data.Space> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) if ("Scotland".equals(s.home) && "France".equals(Engine.control(s)) && !Military.underSiege(s)) out.add(s);
    return out;
  }

  /** Venetian Alliance (108): what this power may do with Venice, or "". */
  static String venice(String pw) {
    final String a = Minor.ally("Venice");
    if ("Papacy".equals(pw)) return a.isEmpty() ? "activate" : "Papacy".equals(a) ? (DiploEvents.venicePorts().isEmpty() ? "" : "units") : "deactivate";
    if ("Ottoman".equals(pw) && !a.isEmpty()) return "deactivate";
    return "";
  }

  /** Diplomatic Marriage (73): "activate|minor" or "deactivate|minor" (22.2 table; 22.4: Genoa, Scotland, Venice). */
  static List<String> marriage(String pw) {
    final List<String> out = new ArrayList<>();
    if ("Ottoman".equals(pw) || "Protestant".equals(pw)) return out;
    for (String m : Minor.MINORS) {
      final String a = Minor.ally(m);
      if (a.isEmpty() && Minor.mayActivate(pw, m)) out.add("activate|" + m);
      if (!a.isEmpty() && !"Hungary".equals(m)) out.add("deactivate|" + m);
    }
    return out;
  }

  static boolean edwardAlive() { return Henry.edwardBorn() && !Rulers.occurred(21); }

  static String block(int n, String pw) {
    switch (n) {
      case 68: return doriaGenoa(pw) || doriaAtSea() != null ? ""
        : "Andrea Doria: France, the Hapsburgs or the Papacy may take Genoa as an ally, or Doria must be at sea next to 2 Ottoman ports, his power at war with the Ottoman (card 68).";
      case 69: return auld(pw).isEmpty() ? "Auld Alliance: France activates an unaligned Scotland or reinforces its Scottish ally; England or France deactivates an aligned Scotland (card 69)." : "";
      case 73:
        if ("Ottoman".equals(pw) || "Protestant".equals(pw)) return "Diplomatic Marriage is not playable by the Ottoman or the Protestant (card 73).";
        return marriage(pw).isEmpty() ? "Diplomatic Marriage: no minor power may be activated or deactivated by " + pw + " (card 73; 22.2, 22.4)." : "";
      case 108: return venice(pw).isEmpty() ? "Venetian Alliance: the Papacy activates an unaligned Venice or reinforces its Venetian ally; the Ottoman or the Papacy deactivates an aligned Venice (card 108)." : "";
      case 116:
        if (!edwardAlive()) return "Rough Wooing needs Edward VI born and still alive (card 116).";
        return "France".equals(Minor.ally("Scotland")) ? "" : "Rough Wooing needs Scotland allied with France (card 116).";
      default: return null;
    }
  }

  // ------------------------------------------------------------------ the events

  static Command start(int n, String pw, Random rng) {
    switch (n) {
      case 68: {
        final boolean top = doriaGenoa(pw), bottom = doriaAtSea() != null;
        if (top && bottom) return Events.set("doria6", pw, "1", "").append(Setup.say("Andrea Doria: " + pw + " chooses which half of the card to play (card 68)."));
        return top ? doriaTake(pw) : doriaStrike(pw, rng);
      }
      case 69: {
        switch (auld(pw)) {
          case "activate": return Minor.activate("Scotland", "France", "Auld Alliance");
          case "deactivate": return Minor.deactivate("Scotland", "Auld Alliance");
          default:
            return Events.set("auld", "France", "3", "").append(Setup.say("Auld Alliance: Scotland is a French ally; France adds up to 3 new regulars in Scottish home spaces it controls, not under siege (card 69)."));
        }
      }
      case 73: return Events.set("marriage6", pw, "1", "").append(Setup.say("Diplomatic Marriage: " + pw + " activates or deactivates a minor power (card 73; 22.2, 22.4)."));
      case 108: {
        switch (venice(pw)) {
          case "activate": return Minor.activate("Venice", "Papacy", "Venetian Alliance");
          case "deactivate": return Minor.deactivate("Venice", "Venetian Alliance");
          default:
            return Events.set("venice6", "Papacy", "1", "").append(Setup.say("Venetian Alliance: Venice is a Papal ally; the Papacy adds 1 Venetian regular and 2 Venetian squadrons in a Papal-controlled port not under siege (card 108)."));
        }
      }
      case 116: return roughWooing(rng);
      default: return null;
    }
  }

  static Command doriaTake(String pw) {
    Command c = Minor.ally("Genoa").isEmpty() ? new NullCommand() : Minor.deactivate("Genoa", "Andrea Doria");
    return c.append(Minor.activate("Genoa", pw, "Andrea Doria"));
  }

  static Command doriaStrike(String pw, Random rng) {
    final GamePiece d = doriaAtSea();
    final String ctl = d == null ? pw : Naval.owner(d);
    Command c = Diplo.drawMain(pw);
    if (!ctl.equals(pw)) c = c.append(Diplo.drawMain(ctl));
    final int[] r = Religion.roll(rng, 3, "Andrea Doria");
    final int hits = Debate.hits(r), was = Engine.intProp("PiracyVP", 0), now = Math.max(0, was - hits);
    return c.append(Engine.set("PiracyVP", String.valueOf(now)))
            .append(Setup.say("Andrea Doria strikes back: " + pw + (ctl.equals(pw) ? "" : " and " + ctl) + " draw" + (ctl.equals(pw) ? "s" : "") + " 1 card; "
                              + Arrays.toString(r) + ", " + hits + " hit" + (hits == 1 ? "" : "s") + ": Ottoman Piracy VP " + was + " to " + now + " (card 68)."));
  }

  /** Rough Wooing (116): each rolls a die plus its land and naval units in Scottish home spaces; England by 2 more wins Scotland. */
  static Command roughWooing(Random rng) {
    int en = 0, fr = 0;
    for (Data.Space s : Data.SPACES.values()) {
      if (!"Scotland".equals(s.home)) continue;
      for (GamePiece g : Religion.at(s)) {
        final String o = Land.isUnit(g) ? Land.owner(g) : Naval.isNaval(g) ? Naval.owner(g) : "";
        final int k = Land.isUnit(g) ? Land.strength(g) : Naval.isNaval(g) ? 1 : 0;
        if ("England".equals(o)) en += k;
        if ("France".equals(o)) fr += k;
      }
    }
    final int er = Religion.die(rng, "Rough Wooing, England"), frr = Religion.die(rng, "Rough Wooing, France");
    final int et = er + en, ft = frr + fr;
    Command c = Setup.say("Rough Wooing: England rolls " + er + " + " + en + " units = " + et + "; France rolls " + frr + " + " + fr + " units = " + ft + " (card 116).");
    if (et < ft + 2) return c.append(Setup.say("England does not exceed France by 2: Scotland stays a French ally (card 116)."));
    c = c.append(Minor.deactivate("Scotland", "Rough Wooing")).append(Minor.activate("Scotland", "England", "Rough Wooing"));
    for (Data.Space s : Data.SPACES.values()) {
      if (!"Scotland".equals(s.home)) continue;
      for (GamePiece g : Minor.forces(s)) {
        final String o = Minor.unitPower(g);
        if (o.isEmpty() || "England".equals(o) || "Scotland".equals(o)) continue;
        c = c.append(Minor.displace(g, s, o));
      }
    }
    return c;
  }

  // ------------------------------------------------------------------ steps

  static boolean isStep(String[] st) { return List.of("doria6", "auld", "marriage6", "venice6").contains(st[0]); }

  static String title(String[] st) {
    if (!isStep(st)) return null;
    switch (st[0]) {
      case "doria6": return st[1] + ": Andrea Doria, which half?";
      case "auld": return "France: Auld Alliance, up to " + st[2] + " more regulars";
      case "marriage6": return st[1] + ": Diplomatic Marriage";
      default: return "Papacy: Venetian Alliance, which port?";
    }
  }

  static boolean choices(String[] st, List<String[]> out) {
    if (!isStep(st)) return false;
    switch (st[0]) {
      case "doria6":
        out.add(new String[] {"Take Genoa as an ally", "estep", "genoa"});
        out.add(new String[] {"Strike back at the Ottoman pirates", "estep", "strike"});
        break;
      case "auld":
        for (Data.Space s : auldSpaces()) out.add(new String[] {"1 regular in " + s.name, "estep", "space", s.name});
        out.add(new String[] {"Add no more", "estep", "done"});
        break;
      case "marriage6":
        for (String k : marriage(st[1])) { final String[] f = k.split("\\|"); out.add(new String[] {("activate".equals(f[0]) ? "Activate " : "Deactivate ") + f[1], "estep", f[0], f[1]}); }
        break;
      default:
        for (Data.Space s : DiploEvents.venicePorts()) out.add(new String[] {"In " + s.name, "estep", "port", s.name});
    }
    return true;
  }

  static Command act(String[] st, String[] a, Random rng) {
    if (!isStep(st)) return null;
    final String what = a.length > 0 ? a[0] : "";
    switch (st[0]) {
      case "doria6":
        if ("genoa".equals(what)) return Events.done().append(doriaTake(st[1]));
        if ("strike".equals(what)) return Events.done().append(doriaStrike(st[1], rng));
        return Engine.refuse("Choose a half of the card (card 68).");
      case "auld": {
        if ("done".equals(what)) return Events.done().append(Setup.say("Auld Alliance: France adds no more regulars (card 69)."));
        final Data.Space s = a.length > 1 ? Data.SPACES.get(a[1]) : null;
        if (!"space".equals(what) || s == null || !auldSpaces().contains(s)) return Engine.refuse("Choose a Scottish home space under French control, not under siege (card 69).");
        final int left = Integer.parseInt(st[2]) - 1;
        final Command c = Diplo.units("France regular", 1, s).append(Setup.say("Auld Alliance: France adds 1 regular in " + s.name + " (card 69)."));
        return c.append(left > 0 && !auldSpaces().isEmpty() ? Events.set("auld", "France", String.valueOf(left), "") : Events.done());
      }
      case "marriage6": {
        final String m = a.length > 1 ? a[1] : "";
        if (!marriage(st[1]).contains(what + "|" + m)) return Engine.refuse("That minor power may not be " + (what.isEmpty() ? "changed" : what + "d") + " by " + st[1] + " (card 73; 22.2, 22.4).");
        return Events.done().append("activate".equals(what) ? Minor.activate(m, st[1], "Diplomatic Marriage") : Minor.deactivate(m, "Diplomatic Marriage"));
      }
      default: {
        final Data.Space s = a.length > 1 ? Data.SPACES.get(a[1]) : null;
        if (!"port".equals(what) || s == null || !DiploEvents.venicePorts().contains(s)) return Engine.refuse("Choose a Papal-controlled port not under siege (card 108).");
        return Diplo.units("Venice regular", 1, s).append(Diplo.squadron("Venice", s)).append(Diplo.squadron("Venice", s))
               .append(Setup.say("Venetian Alliance: the Papacy adds 1 Venetian regular and 2 Venetian squadrons in " + s.name + " (card 108).")).append(Events.done());
      }
    }
  }
}
