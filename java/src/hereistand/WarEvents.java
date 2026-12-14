// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.command.RemovePiece;
import VASSAL.counters.GamePiece;

/**
 * Six-power events about units, cards and spaces: Akinji Raiders (66), Cloth Prices Fluctuate (72), John Zapolya (83),
 * Knights of St. John (86), Mercenaries Demand Pay (87), Pirate Haven (89) and Threat to Power (103), each as its card
 * text and FAQ say. Fortresses lists the spaces a Fortress marker has made fortified (Trace Italienne, Knights of
 * St. John, Pirate Haven); LeadersOut the army leaders out of play until the next Card Draw Phase (Threat to Power).
 */
final class WarEvents {
  private WarEvents() { }

  static final List<String> MINOR_LEADERS = List.of("Charles Brandon", "Duke of Alva", "Montmorency", "Ibrahim Pasha");
  static final List<String> CLOTH_SPACES = List.of("Antwerp", "Brussels", "Amsterdam");

  static Command fortress(Data.Space s) {
    final String f = Engine.prop("Fortresses");
    return Arrays.asList(f.split(",")).contains(s.name) ? new NullCommand() : Engine.set("Fortresses", f.isEmpty() ? s.name : f + "," + s.name);
  }

  // ------------------------------------------------------------------ conditions

  /** Akinji Raiders (66): powers at war with the Ottoman with a space they control within 2 spaces of Ottoman cavalry,
   *  any space between controlled by the Ottoman. */
  static List<String> akinjiTargets() {
    final List<String> out = new ArrayList<>();
    for (String t : Land.ORDER) {
      if ("Ottoman".equals(t) || !Engine.players().contains(t) || !Land.atWar("Ottoman", t)) continue;
      boolean ok = false;
      for (Data.Space s : Data.SPACES.values()) {
        boolean cav = false;
        for (GamePiece g : Religion.at(s)) if (Engine.name(g).startsWith("Ottoman cavalry")) cav = true;
        if (!cav) continue;
        for (String a : s.adjacent) {
          final Data.Space x = Data.SPACES.get(a);
          if (x == null) continue;
          if (t.equals(Engine.control(x))) ok = true;
          if (!"Ottoman".equals(Engine.control(x))) continue;
          for (String b : x.adjacent) { final Data.Space y = Data.SPACES.get(b); if (y != null && t.equals(Engine.control(y))) ok = true; }
        }
      }
      if (ok) out.add(t);
    }
    return out;
  }

  static boolean clothTop() {
    return "England".equals(Engine.control(Data.SPACES.get("Calais"))) && "Hapsburg".equals(Engine.control(Data.SPACES.get("Antwerp")));
  }

  /** Friendly home spaces not under siege for Cloth Prices' 2 mercenaries (2 cavalry for the Ottoman). */
  static List<Data.Space> clothSpaces(String pw) {
    final List<Data.Space> out = new ArrayList<>();
    if ("Protestant".equals(pw) && !"true".equals(Engine.prop("Schmalkaldic"))) return out;   // FAQ: no Protestant mercenaries before it
    for (Data.Space s : Data.SPACES.values()) {
      if (!pw.equals(s.home) || !Land.allied(pw, Engine.control(s)) || Military.underSiege(s) || Religion.unrest(s)) continue;
      out.add(s);
    }
    return out;
  }

  static GamePiece knights() {
    for (GamePiece g : Engine.pieces(Engine.map(Religion.EUROPE))) if ("Knights of St. John".equals(Engine.name(g))) return g;
    return null;
  }

  static Data.Space spaceOf(GamePiece g) {
    for (Data.Space s : Data.SPACES.values()) if (Religion.at(s).contains(g)) return s;
    return null;
  }

  /** Knights of St. John's top half: on the map, not under siege, one sea zone from an Ottoman-controlled port. */
  static boolean knightsTop() {
    final GamePiece k = knights();
    final Data.Space s = k == null ? null : spaceOf(k);
    if (s == null || Military.underSiege(s)) return false;
    for (Data.Space o : Data.SPACES.values()) {
      if (!"Ottoman".equals(Engine.control(o))) continue;
      for (String z : o.seas) if (s.seas.contains(z)) return true;
    }
    return false;
  }

  /** Knights of St. John's bottom half: Hapsburg-controlled home ports, unoccupied (FAQ). */
  static List<Data.Space> knightsPorts() {
    final List<Data.Space> out = new ArrayList<>();
    if (knights() != null) return out;
    for (Data.Space s : Data.SPACES.values()) {
      if (!"Hapsburg".equals(s.home) || s.seas.isEmpty() || !"Hapsburg".equals(Engine.control(s)) || Events.occupied(s)) continue;
      out.add(s);
    }
    return out;
  }

  /** Powers with mercenaries on the map (Mercenaries Demand Pay targets). */
  static List<String> mercPowers() {
    final List<String> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) for (GamePiece g : Land.army(s, null, null)) {
      if ("mercenary".equals(Land.kind(g))) { final String o = Engine.name(g).substring(0, Engine.name(g).indexOf(' ')); if (!out.contains(o)) out.add(o); }
    }
    return out;
  }

  static int mercs(String pw) {
    int n = 0;
    for (Data.Space s : Data.SPACES.values()) for (GamePiece g : Land.army(s, null, null)) if (Engine.name(g).startsWith(pw + " mercenary")) n += Land.strength(g);
    return n;
  }

  /** Mercenaries kept for a discarded card's CP (card 87). */
  static int kept(int cp) { return cp >= 5 ? Integer.MAX_VALUE : new int[] {0, 2, 4, 6, 10}[Math.max(0, cp)]; }

  /** Pirate Haven (89): Oran or Tripoli, unoccupied, held by a power at war with the Ottoman, on a sea zone next to an
   *  Ottoman-controlled fortified space. */
  /** Why neither Oran nor Tripoli may be targeted now, space by space (Mark, 2026-12-11: "why is it not letting me
   *  play Pirate Haven??"). */
  static String havenWhy() {
    if (!Rulers.barbary()) return "Barbary Pirates (card 9) has not been played yet";
    final List<String> out = new ArrayList<>();
    for (String n : List.of("Oran", "Tripoli")) {
      final Data.Space s = Data.SPACES.get(n);
      if (s == null) continue;
      final String ctl = Engine.control(s);
      String why;
      if (MoreEvents.haven(s)) why = "already a Pirate Haven";
      else if (Events.occupied(s)) why = "it holds units";
      else if (!Land.ORDER.contains(ctl)) why = "it is held by " + Land.the(ctl) + ", not a major power";
      else if (!Land.atWar("Ottoman", ctl)) why = "it is held by " + ctl + ", which you are not at war with";
      else why = "it is not on a sea zone next to a fortified space you control";
      out.add(n + ": " + why);
    }
    return "neither Oran nor Tripoli may be targeted (" + String.join("; ", out) + ")";
  }

  static List<Data.Space> havenTargets() {
    final List<Data.Space> out = new ArrayList<>();
    if (!Rulers.barbary()) return out;
    for (String n : List.of("Oran", "Tripoli")) {
      final Data.Space s = Data.SPACES.get(n);
      if (s == null || MoreEvents.haven(s) || Events.occupied(s)) continue;
      final String ctl = Engine.control(s);
      if (!Land.ORDER.contains(ctl) || !Land.atWar("Ottoman", ctl)) continue;
      boolean ok = false;
      for (Data.Space f : Data.SPACES.values()) {
        if (!f.fortified() || !"Ottoman".equals(Engine.control(f))) continue;
        for (String z : f.seas) if (s.seas.contains(z)) ok = true;
      }
      if (ok) out.add(s);
    }
    return out;
  }

  static List<GamePiece> threatTargets() {
    final List<GamePiece> out = new ArrayList<>();
    for (Data.Space s : Data.SPACES.values()) for (GamePiece g : Religion.at(s)) if (MINOR_LEADERS.contains(Engine.name(g))) out.add(g);
    return out;
  }

  static String block(int n, String pw) {
    switch (n) {
      case 66: return akinjiTargets().isEmpty() ? "Akinji Raiders needs Ottoman cavalry within 2 spaces of a space held by a power at war with the Ottoman, any space between Ottoman (card 66)." : "";
      case 83: return Military.underSiege(Data.SPACES.get("Buda")) ? "Buda is under siege: John Zapolya has no effect (card 83)." : "";
      case 86: return knightsTop() || !knightsPorts().isEmpty() ? "" : "Knights of St. John: the Knights must be one sea zone from an Ottoman port, or off the map with an unoccupied Hapsburg home port for them (card 86).";
      case 87: return mercPowers().isEmpty() ? "No power has mercenaries on the map (card 87)." : "";
      case 89:
        // any power may play it: the Ottoman, named on the card, resolves it (6.1: "the player listed on the card
        // resolves the action, not the active player"; Mark, 2026-12-14)
        return havenTargets().isEmpty() ? "Pirate Haven: " + havenWhy() + " (card 89)." : "";
      case 103: return threatTargets().isEmpty() ? "No minor army leader (Brandon, Alva, Montmorency, Ibrahim) is on the map (card 103; FAQ)." : "";
      default: return WorldEvents.block(n, pw);
    }
  }

  // ------------------------------------------------------------------ the events

  static Command start(int n, String pw, Random rng) {
    switch (n) {
      case 66: {
        final List<String> t = akinjiTargets();
        if (t.size() == 1) return akinji(t.get(0));
        return Events.set("akinji", pw, "1", "").append(Setup.say("Akinji Raiders: " + pw + " picks the power the Ottoman raids (card 66)."));
      }
      case 72: {
        if (clothTop()) return Events.set("cloth", pw, "1", "").append(Setup.say("Cloth Prices Fluctuate: " + pw + " chooses which half of the card to play (card 72)."));
        return clothBottom(pw);
      }
      case 83: return zapolya();
      case 86: {
        if (knightsTop()) return knightsDraw(rng);
        return Events.set("knights", "Hapsburg", "1", "").append(Setup.say("Knights of St. John: the Hapsburgs place the Knights in an unoccupied Hapsburg home port they control (card 86)."));
      }
      case 87: return Events.set("mercpay", pw, "1", "").append(Setup.say("Mercenaries Demand Pay: " + pw + " picks the power whose mercenaries demand pay (card 87)."));
      case 89: {
        final List<Data.Space> t = havenTargets();
        if (t.size() == 1) return haven(t.get(0));
        return Events.set("haven", "Ottoman", "1", "").append(Setup.say("Pirate Haven: the Ottoman targets Oran or Tripoli (card 89)."));
      }
      case 103: {
        final List<GamePiece> t = threatTargets();
        if (t.size() == 1) return threat(Engine.name(t.get(0)), rng);
        return Events.set("threat", pw, "1", "").append(Setup.say("Threat to Power: " + pw + " targets a minor army leader (card 103)."));
      }
      default: return WorldEvents.start(n, pw, rng);
    }
  }

  static Command akinji(String target) {
    final List<GamePiece> h = Events.drawable(target);
    if (h.isEmpty()) return Setup.say("Akinji Raiders: " + Data.the(target) + " has no card that can be drawn (card 66).");
    final GamePiece p = h.get(Engine.rng().nextInt(h.size()));
    return Events.toHand("Ottoman", p).append(Setup.say("Akinji Raiders: the Ottoman draws a card at random from " + Data.the(target) + "'s hand and keeps it (card 66)."));
  }

  static Command clothBottom(String pw) {
    final String ctl = Engine.control(Data.SPACES.get("Antwerp"));
    Command c = Land.ORDER.contains(ctl) ? Events.randomDiscard(ctl, "Cloth Prices Fluctuate") : new NullCommand();
    return c.append(Events.unrestStep(pw, "cloth", 2, "Cloth Prices Fluctuate: unrest on up to 2 unoccupied spaces among Antwerp, Brussels, Amsterdam and the German- and Italian-speaking Hapsburg home spaces (card 72)."));
  }

  static Command clothTopNow(String pw) {
    Command c = Diplo.drawMain("England").append(Diplo.drawMain("Hapsburg"))
                     .append(Setup.say("Cloth Prices Fluctuate: England and the Hapsburgs each draw a card (card 72)."));
    if (clothSpaces(pw).isEmpty()) return c.append(Setup.say(pw + " has no friendly home space free of siege for the units (card 72)."));
    return c.append(Events.set("clothunits", pw, "1", ""));
  }

  static Command zapolya() {
    final Data.Space b = Data.SPACES.get("Buda");
    final String ctl = Engine.control(b);
    final String type = ("Hungary".equals(ctl) ? "Hungary" : ctl) + " regular";
    return Diplo.units(type, 4, b).append(Setup.say("John Zapolya: 4 " + Diplo.adj(ctl) + " regulars are added in Buda (card 83)."));
  }

  static Command knightsDraw(Random rng) {
    final List<GamePiece> h = Events.drawable("Ottoman");
    if (h.isEmpty()) return Setup.say("Knights of St. John: the Ottoman has no card that can be drawn (card 86).");
    final GamePiece[] p = {h.get(rng.nextInt(h.size()))};
    Command c = Cards.discardShown(p[0], p);
    final int cp = Worms.cp(p[0]);
    c = c.append(Setup.say("Knights of St. John: " + Engine.name(p[0]) + " is drawn from the Ottoman hand: " + cp + " CP to St. Peter's (card 86)."));
    for (int i = 0; i < cp; i++) c = c.append(Actions.stPeters());
    return c;
  }

  static Command knightsPlace(Data.Space s) {
    Command c = new NullCommand();
    final GamePiece k = Religion.clone("Knights of St. John");
    if (k != null) c = c.append(Land.place(k, s));
    for (GamePiece g : Religion.at(s)) if (Engine.name(g).endsWith(" control")) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    final GamePiece m = Religion.clone("Independent" + (s.key() ? " key control" : " control"));
    if (m != null) c = c.append(Land.place(m, s));
    if (!s.fortified()) {
      final GamePiece f = Religion.clone("Fortress");
      if (f != null) c = c.append(Land.place(f, s));
      c = c.append(fortress(s));
    }
    return c.append(Setup.say("Knights of St. John: the Knights take " + s.name + ", now independent and fortified (card 86)."));
  }

  static Command haven(Data.Space s) {
    final String h = Engine.prop("PirateHavens");
    Command c = Engine.set("PirateHavens", h.isEmpty() ? s.name : h + "," + s.name).append(fortress(s));
    for (GamePiece g : Religion.at(s)) if (Engine.name(g).endsWith(" control")) { final Command r = new RemovePiece(g); r.execute(); c = c.append(r); }
    final GamePiece m = Religion.clone("Ottoman control");
    if (m != null) c = c.append(Land.place(m, s));
    final GamePiece ph = Religion.clone("Pirate Haven");
    if (ph != null) c = c.append(Land.place(ph, s));
    c = c.append(Diplo.units("Ottoman regular", 1, s));
    int built = 0;
    for (int i = 0; i < 2 && Counters.navalRoom("Ottoman"); i++) { final GamePiece g = Religion.clone("Ottoman corsair"); if (g != null) { c = c.append(Land.place(g, s)); built++; } }
    return c.append(Setup.say("Pirate Haven: " + s.name + " becomes an Ottoman pirate haven with 1 regular and " + built + " corsair" + (built == 1 ? "" : "s")
                              + (built < 2 ? " (no more corsair counters; FAQ)" : "") + "; the Ottoman may build corsairs there (card 89; 21.1)."));
  }

  static Command threat(String name, Random rng) {
    GamePiece l = null;
    for (GamePiece g : threatTargets()) if (name.equals(Engine.name(g))) l = g;
    if (l == null) return Setup.say("Threat to Power: " + name + " is not on the map (card 103).");
    final int d = Religion.die(rng, "Threat to Power, " + name);
    final Command r = new RemovePiece(l);
    r.execute();
    if (d >= 4) return r.append(Setup.say("Threat to Power: " + name + " rolls " + d + " and is removed for the rest of the game (card 103)."));
    final String o = Engine.prop("LeadersOut");
    return r.append(Engine.set("LeadersOut", o.isEmpty() ? name : o + "," + name))
            .append(Setup.say("Threat to Power: " + name + " rolls " + d + " and is removed for the rest of this turn (card 103)."));
  }

  /** Card Draw Phase: leaders out for a turn come back to their capital, or else a friendly home key (card 103). */
  static Command returnLeaders() {
    final String out = Engine.prop("LeadersOut");
    if (out.isEmpty()) return new NullCommand();
    Command c = Engine.set("LeadersOut", "");
    for (String n : out.split(",")) {
      final Data.Leader l = Data.LEADERS.get(n);
      final Data.Space to = l == null ? null : ForeignWar.home(l.power);
      final GamePiece g = Religion.clone(n);
      if (g == null || to == null) { c = c.append(Setup.say(n + " has no friendly capital or home key to return to (card 103).")); continue; }
      c = c.append(Land.place(g, to)).append(Setup.say(n + " returns to " + to.name + " (card 103)."));
    }
    return c;
  }

  // ------------------------------------------------------------------ steps

  static final List<String> STEPS = List.of("akinji", "cloth", "clothunits", "knights", "mercpay", "mercdemand", "merclose", "haven", "threat");

  static String title(String[] st) {
    if (!STEPS.contains(st[0])) return WorldEvents.title(st);
    switch (st[0]) {
      case "akinji": return st[1] + ": Akinji Raiders, raid which power?";
      case "cloth": return st[1] + ": Cloth Prices Fluctuate, which half?";
      case "clothunits": return st[1] + ": Cloth Prices Fluctuate, where do the " + ("Ottoman".equals(st[1]) ? "2 cavalry" : "2 mercenaries") + " go?";
      case "knights": return "Hapsburg: Knights of St. John, which port?";
      case "mercpay": return st[1] + ": Mercenaries Demand Pay, which power?";
      case "mercdemand": return st[1] + ": Mercenaries Demand Pay, discard a card to keep some?";
      case "merclose": return st[1] + ": Mercenaries Demand Pay, " + st[2] + " more to lose";
      case "haven": return "Ottoman: Pirate Haven, Oran or Tripoli?";
      default: return st[1] + ": Threat to Power, which leader?";
    }
  }

  static boolean choices(String[] st, List<String[]> out) {
    if (!STEPS.contains(st[0])) return WorldEvents.choices(st, out);
    switch (st[0]) {
      case "akinji": for (String t : akinjiTargets()) out.add(new String[] {"Raid the " + t, "estep", "power", t}); break;
      case "cloth":
        out.add(new String[] {"England and the Hapsburgs draw; 2 units for " + st[1], "estep", "top"});
        out.add(new String[] {"Antwerp's power discards; unrest", "estep", "bottom"});
        break;
      case "clothunits": for (Data.Space s : clothSpaces(st[1])) out.add(new String[] {"In " + s.name, "estep", "space", s.name}); break;
      case "knights": for (Data.Space s : knightsPorts()) out.add(new String[] {"In " + s.name, "estep", "space", s.name}); break;
      case "mercpay": for (String p : mercPowers()) out.add(new String[] {"The " + p, "estep", "power", p}); break;
      case "mercdemand":
        for (GamePiece p : DiploEvents.mainHand(st[1])) {
          if ("Mandatory".equals(Cards.type(p))) continue;   // card 87; FAQ: Home cards may be used
          final int k = kept(Worms.cp(p));
          out.add(new String[] {"Discard " + Engine.name(p) + " (keep " + (k == Integer.MAX_VALUE ? "all" : String.valueOf(k)) + ")", "estep", "card", Engine.name(p)});
        }
        out.add(new String[] {"Discard nothing: lose every mercenary", "estep", "none"});
        break;
      case "merclose":
        for (Data.Space s : Data.SPACES.values()) for (GamePiece g : Land.army(s, null, null)) {
          if (Engine.name(g).startsWith(st[1] + " mercenary")) { out.add(new String[] {"Lose 1 in " + s.name, "estep", "space", s.name}); break; }
        }
        break;
      case "haven": for (Data.Space s : havenTargets()) out.add(new String[] {s.name, "estep", "space", s.name}); break;
      default: for (GamePiece g : threatTargets()) out.add(new String[] {Engine.name(g), "estep", "leader", Engine.name(g)});
    }
    return true;
  }

  static Command act(String[] st, String[] a, Random rng) {
    if (!STEPS.contains(st[0])) return WorldEvents.act(st, a, rng);
    final String what = a.length > 0 ? a[0] : "", arg = a.length > 1 ? a[1] : "";
    final Data.Space s = Data.SPACES.get(arg);
    switch (st[0]) {
      case "akinji":
        if (!"power".equals(what) || !akinjiTargets().contains(arg)) return Engine.refuse("Choose a power the Ottoman may raid (card 66).");
        return Events.done().append(akinji(arg));
      case "cloth":
        if ("top".equals(what)) return Events.done().append(clothTopNow(st[1]));
        if ("bottom".equals(what)) return Events.done().append(clothBottom(st[1]));
        return Engine.refuse("Choose a half of the card (card 72).");
      case "clothunits": {
        if (!"space".equals(what) || s == null || !clothSpaces(st[1]).contains(s)) return Engine.refuse("Choose a friendly home space not under siege (card 72).");
        final String type = st[1] + ("Ottoman".equals(st[1]) ? " cavalry" : " mercenary");
        return Events.done().append(Diplo.units(type, 2, s)).append(Setup.say("Cloth Prices Fluctuate: 2 " + type.replace(st[1] + " ", "") + " for " + st[1] + " in " + s.name + " (card 72)."));
      }
      case "knights":
        if (!"space".equals(what) || s == null || !knightsPorts().contains(s)) return Engine.refuse("Choose an unoccupied Hapsburg home port under Hapsburg control (card 86; FAQ).");
        return Events.done().append(knightsPlace(s));
      case "mercpay":
        if (!"power".equals(what) || !mercPowers().contains(arg)) return Engine.refuse("Choose a power with mercenaries (card 87).");
        return Events.set("mercdemand", arg, "1", "").append(Setup.say("Mercenaries Demand Pay: " + Data.the(arg) + "'s " + mercs(arg) + " mercenaries demand pay (card 87)."));
      case "mercdemand": {
        final int have = mercs(st[1]);
        if ("none".equals(what)) return loseMercs(st[1], have).append(Events.done());
        GamePiece card = null;
        for (GamePiece p : DiploEvents.mainHand(st[1])) if (arg.equals(Engine.name(p)) && !"Mandatory".equals(Cards.type(p))) card = p;
        if (!"card".equals(what) || card == null) return Engine.refuse("Discard a card from your hand (not a Mandatory Event), or none (card 87; FAQ).");
        final int keep = kept(Worms.cp(card)), lose = Math.max(0, have - keep);
        Command c = Response.discard(card).append(Setup.say("Mercenaries Demand Pay: " + Data.the(st[1]) + " discards " + Engine.name(card) + " (" + Worms.cp(card) + " CP) and keeps "
                                                             + Math.min(have, keep) + " of " + have + " mercenaries (card 87)."));
        return c.append(lose > 0 ? Events.set("merclose", st[1], String.valueOf(lose), "") : Events.done());
      }
      case "merclose": {
        if (!"space".equals(what) || s == null) return Engine.refuse("Choose a space with your mercenaries (card 87).");
        final List<GamePiece> here = new ArrayList<>();
        for (GamePiece g : Land.army(s, null, null)) if (Engine.name(g).startsWith(st[1] + " mercenary")) here.add(g);
        if (here.isEmpty()) return Engine.refuse("No " + st[1] + " mercenaries in " + s.name + " (card 87).");
        final int left = Integer.parseInt(st[2]) - 1;
        final Command c = Land.rebuild(here, st[1] + " mercenary", Land.units(here) - 1).append(Setup.say("Mercenaries Demand Pay: 1 " + st[1] + " mercenary leaves " + s.name + " (card 87)."));
        return c.append(left > 0 && mercs(st[1]) > 0 ? Events.set("merclose", st[1], String.valueOf(left), "") : Events.done());
      }
      case "haven":
        if (!"space".equals(what) || s == null || !havenTargets().contains(s)) return Engine.refuse("Choose Oran or Tripoli as the card allows (card 89).");
        return Events.done().append(haven(s));
      default: {
        if (!"leader".equals(what) || threatTargets().stream().noneMatch(g -> arg.equals(Engine.name(g)))) return Engine.refuse("Choose a minor army leader on the map (card 103).");
        return Events.done().append(threat(arg, rng));
      }
    }
  }

  static Command loseMercs(String pw, int have) {
    Command c = Setup.say("Mercenaries Demand Pay: " + Data.the(pw) + " pays nothing and loses all " + have + " mercenaries (card 87).");
    for (Data.Space s : Data.SPACES.values()) {
      final List<GamePiece> here = new ArrayList<>();
      for (GamePiece g : Land.army(s, null, null)) if (Engine.name(g).startsWith(pw + " mercenary")) here.add(g);
      if (!here.isEmpty()) c = c.append(Land.rebuild(here, pw + " mercenary", 0));
    }
    return c;
  }
}
