// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
package hereistand;

import VASSAL.build.GameModule;
import VASSAL.build.module.map.DrawPile;
import VASSAL.build.widget.PieceSlot;
import VASSAL.command.Command;
import VASSAL.command.CommandEncoder;
import VASSAL.command.NullCommand;
import VASSAL.counters.BasicPiece;
import VASSAL.counters.GamePiece;
import VASSAL.counters.PieceCloner;
import VASSAL.tools.SequenceEncoder;

import java.awt.Graphics;
import java.awt.Point;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import vbase.fair.Fair;
import vbase.hands.HandService;
import vbase.hands.Hands;
import vbase.hands.HiddenHands;

/**
 * Hidden hands (core-rules "Hidden hands"; vassal-base vbase.hands; docs/hidden-hands.md). In a six-power game between
 * people on different computers the Main Deck is held by the Fair Play service: each card dealt is locked to the seat
 * (power) that holds it, and no computer, save, log or Synchronize holds another power's cards. Cards.java calls this
 * class; the rules code sees a hidden card as a piece: on its holder's computer the card itself (made here, never in
 * the game's state), elsewhere a "Hidden card". A card leaves a hand only by being played, revealed or passed, and
 * every computer checks it against the service's fingerprint (a failed check is reported in the chat log, never
 * blocked). Home cards and cards taken from the discard pile stay public pieces in the hand.
 *
 * <p>Game state, in global properties: HH (the service's game id; empty when hands are not hidden), "HH power" (the
 * slots of that power's hidden cards: k:fingerprint:locked), HHDeal (the last deal number), HHLeft (cards left in the
 * deck), HHOut (cards played or revealed, k:card:salt, to give back at the reshuffle, 6.2).
 */
final class HisHands implements CommandEncoder {
  static final String MODULE = "HereIStand";
  static final String HIDDEN = "Hidden card";
  static final String PREF = "his.hiddenHands";

  /** Another reason to hide hands (the tests); and, for the tests, this computer holds every seat. */
  static BooleanSupplier also = () -> false;
  static boolean allHere;

  private static String cacheGame = "";
  /** Opened cards by fingerprint; the pieces made for them (stable while the slot stands). */
  private static final Map<String, Hands.Card> opened = new HashMap<>();
  private static final Map<String, GamePiece> made = new HashMap<>();
  /** What each piece made here stands for: {seat, k, fp} (fp empty for the top of the deck). */
  private static final Map<GamePiece, String[]> slotOf = new IdentityHashMap<>();
  private static final Map<String, Boolean> claimed = new HashMap<>();
  /** The top of the Main Deck while hidden (Cards.top): moving it into a hand deals a card. */
  static final GamePiece DECK_TOP = placeholder("Main Deck card");

  private HisHands() { }

  private static GamePiece placeholder(String name) { return new BasicPiece(BasicPiece.ID + ";;;" + name); }

  // ------------------------------------------------------------------ state

  static boolean on() { return !Engine.prop("HH").isEmpty(); }
  static String game() { return Engine.prop("HH"); }

  static List<Hands.Slot> slots(String seat) {
    try { return Hands.unwire(Engine.prop("HH " + seat)); } catch (RuntimeException e) { return new ArrayList<>(); }
  }

  private static Command setSlots(String seat, List<Hands.Slot> s) { return Engine.set("HH " + seat, Hands.wire(s)); }

  private static HiddenHands hh() { return new HiddenHands(MODULE, game()); }

  private static String hash(String what) { return Fair.actionHash("HIS|" + what + "|" + Engine.turn() + "|" + Fair.nonce()); }

  /** Whether hands are hidden in a game that starts now: six powers, two or more people on different computers. */
  static boolean wanted() {
    if (Engine.twoPlayer()) return false;   // Two-Player: its own Diplomatic deck too (docs/hidden-hands.md: later)
    final Object pref = GameModule.getGameModule().getPrefs().getValue(PREF);
    if (Boolean.FALSE.equals(pref)) return false;
    try { return also.getAsBoolean() || Welcome.SERVICES && (vbase.fair.FairPlay.multiplayer() || vbase.room.TurnBased.active()); }
    catch (RuntimeException e) { return false; }
  }

  /** The seats this computer holds: its side, and the bots' seats when it runs them. */
  static boolean here(String seat) {
    if (allHere) return true;
    if (Engine.myPowers().contains(seat)) return true;
    return Bot.plays(seat) && Bot.HOST.equals(Engine.prop("BotHost"));
  }

  // ------------------------------------------------------------------ start

  /**
   * Hides the hands from now on (the first Card Draw Phase, 6.2): registers the Main Deck and the cards still to come
   * with the service, takes the Main Deck's pieces out of the game, and claims this computer's seats.
   */
  static Command start() {
    if (on() || !wanted()) return new NullCommand();
    final List<String> deck = new ArrayList<>(), aside = new ArrayList<>();
    for (GamePiece p : Cards.pile("Main Deck")) deck.add(Engine.name(p));
    for (GamePiece p : Cards.pile("Cards Not Yet In Play")) aside.add(Engine.name(p));
    final List<HandService.Seat> seats = new ArrayList<>();
    for (String pw : Engine.players()) seats.add(new HandService.Seat(pw, pw, Bot.plays(pw)));
    String g = vbase.fair.FairPlay.gameId();
    try {
      if (g == null) {
        g = vbase.fair.DiceService.newGame(MODULE, Engine.prop("Scenario"));
        vbase.fair.FairPlay.useGame(g);
      }
      HandService.register(g, deck, aside, seats);
    }
    catch (vbase.fair.DiceService.Refused e) {
      // the service's refusals the player can act on (core b8e0ae8): never a dead end, the hands stay on every computer
      if (e.banned()) {
        return Setup.say("⚠ Your account is banned from Fair Play, so the service will not hold the hands: every computer holds them,"
                         + " as in a game on one computer.");
      }
      if (e.signIn()) {
        offerSignIn();
        return Setup.say("⚠ Hidden hands need you signed in with Discord (Tools > Sign in with Discord…): every computer holds the hands"
                         + " for now; they are hidden from the next Card Draw Phase once you are signed in.");
      }
      return Setup.say("⚠ The Fair Play service could not hold the hands (" + e.getMessage() + "): every computer holds them, as in a game on one computer.");
    }
    catch (Exception e) {
      return Setup.say("⚠ The Fair Play service could not hold the hands (" + e.getMessage() + "): every computer holds them, as in a game on one computer.");
    }
    Command c = new NullCommand();
    for (GamePiece p : Cards.pile("Main Deck")) c = c.append(remove(p));
    c = c.append(Engine.set("HH", g)).append(Engine.set("HHDeal", "0")).append(Engine.set("HHLeft", String.valueOf(deck.size())));
    c = c.append(Setup.say("Hidden hands: the Fair Play service holds the Main Deck (" + deck.size()
                           + " cards); each power's cards are locked to its seat until played (core-rules, hidden hands)."));
    for (String pw : Engine.players()) if (here(pw)) claim(pw);
    return c;
  }

  private static boolean offered;

  /** Offers Discord sign-in, once a session, when the service needs it for hidden hands (DiceService.Refused.signIn). */
  private static void offerSignIn() {
    if (offered) return;
    offered = true;
    javax.swing.SwingUtilities.invokeLater(() -> {
      final Runnable w = vbase.fair.DiceService.signInWindow;
      final java.awt.Component parent = GameModule.getGameModule() == null ? null : GameModule.getGameModule().getPlayerWindow();
      final String ask = "Hidden hands in games between computers need you signed in with Discord. Sign in now?";
      if (w == null) {
        javax.swing.JOptionPane.showMessageDialog(parent, "Hidden hands in games between computers need you signed in with Discord"
                                                  + " (Tools > Sign in with Discord…).", "Sign in with Discord", javax.swing.JOptionPane.INFORMATION_MESSAGE);
        return;
      }
      final Object[] options = { "Sign in", "Not now" };
      if (javax.swing.JOptionPane.showOptionDialog(parent, ask, "Sign in with Discord", javax.swing.JOptionPane.YES_NO_OPTION,
            javax.swing.JOptionPane.QUESTION_MESSAGE, null, options, options[0]) == 0) w.run();
    });
  }

  private static Command remove(GamePiece p) {
    final Command r = new VASSAL.command.RemovePiece(p);
    r.execute();
    return r;
  }

  /** Claims a seat for this computer, once per game; true when it holds it. */
  static boolean claim(String seat) {
    final String key = game() + "|" + seat;
    final Boolean done = claimed.get(key);
    if (done != null) return done;
    boolean ok;
    try { HandService.claim(game(), seat, hh().key()); ok = true; }
    catch (vbase.fair.DiceService.Refused e) {
      ok = false;
      if (e.status == 409) GameModule.getGameModule().warn("Another computer has already claimed " + Data.the(seat) + "'s hand.");
    }
    catch (Exception e) { return false; }   // offline: try again next time
    claimed.put(key, ok);
    return ok;
  }

  // ------------------------------------------------------------------ the hands, as pieces

  private static void cache() {
    if (!cacheGame.equals(game())) { cacheGame = game(); opened.clear(); made.clear(); slotOf.clear(); }
  }

  /** A power's hidden cards as pieces: the cards on this computer when it holds the seat, else "Hidden card"s. */
  static List<GamePiece> hidden(String seat) {
    cache();
    final List<GamePiece> out = new ArrayList<>();
    final List<Hands.Slot> s = slots(seat);
    final boolean mine = here(seat);
    if (mine) openAll(seat, s);
    for (Hands.Slot x : s) {
      final String id = seat + "|" + x.k + "|" + x.fp + "|" + mine;
      GamePiece p = made.get(id);
      if (p == null) {
        final Hands.Card card = mine ? opened.get(x.fp) : null;
        p = card == null ? placeholder(HIDDEN) : cardPiece(card.card);
        if (p == null) p = placeholder(HIDDEN);
        made.put(id, p);
        slotOf.put(p, new String[] {seat, String.valueOf(x.k), x.fp});
      }
      out.add(p);
    }
    return out;
  }

  /** Opens the seat's cards not opened yet: from the slots, or freshly locked from the service after a claim. */
  private static void openAll(String seat, List<Hands.Slot> s) {
    final List<Hands.Slot> todo = new ArrayList<>();
    for (Hands.Slot x : s) if (!opened.containsKey(x.fp)) todo.add(x);
    if (todo.isEmpty()) return;
    for (Hands.Card c : hh().open(seat, todo)) opened.put(fpOf(todo, c.k), c);
    todo.removeIf(x -> opened.containsKey(x.fp));
    if (todo.isEmpty() || !claim(seat)) return;
    try {
      final List<Hands.Slot> fresh = HandService.held(game(), seat);
      for (Hands.Card c : hh().open(seat, fresh)) opened.put(fpOf(fresh, c.k), c);
    }
    catch (Exception e) { /* offline: they stay hidden until the next look */ }
  }

  private static String fpOf(List<Hands.Slot> s, int k) {
    for (Hands.Slot x : s) if (x.k == k) return x.fp;
    return "";
  }

  /** The seat, card number and fingerprint a piece stands for, or null when it is a public piece. */
  static String[] slot(GamePiece p) { return p == null ? null : slotOf.get(p); }

  static boolean isHidden(GamePiece p) { return slot(p) != null; }

  /** A new piece of the card with this name (from its slot in the module), not in the game. */
  static GamePiece cardPiece(String name) {
    for (PieceSlot s : GameModule.getGameModule().getAllDescendantComponentsOf(PieceSlot.class)) {
      final GamePiece p = s.getPiece();
      if (p != null && name.equals(Engine.name(p)) && !"true".equals(String.valueOf(p.getProperty("TwoPlayer")))) {
        return PieceCloner.getInstance().clonePiece(p);
      }
    }
    return null;
  }

  // ------------------------------------------------------------------ moves

  /** Deals count cards from the Main Deck to a power (6.2); null when the deck is empty. */
  static Command deal(String seat, int count) {
    final int left = Engine.intProp("HHLeft", 0);
    if (left <= 0) return null;
    final String h = hash("deal " + seat + " " + count);
    final HandService.Deal d;
    try { d = HandService.deal(game(), Engine.intProp("HHDeal", 0) + 1, h, seat, count); }
    catch (Exception e) {
      return Setup.say("⚠ The Fair Play service did not deal " + Data.the(seat) + "'s cards (" + e.getMessage() + "): try again.");
    }
    if (d.cards.isEmpty()) return Engine.set("HHLeft", "0");
    final List<Hands.Slot> s = slots(seat);
    s.addAll(d.cards);
    Command c = check(new Check("deal", seat, String.valueOf(d.d), h, Hands.wire(d.cards), d.sig));
    c = c.append(setSlots(seat, s)).append(Engine.set("HHDeal", String.valueOf(d.d))).append(Engine.set("HHLeft", String.valueOf(d.left)));
    return c;
  }

  /** A hidden card out of its hand onto a pile, face up: played or discarded by its holder, or revealed by the service
   *  when this computer cannot open it (a random discard). */
  static Command toPile(GamePiece card, String pile) { return toPile(card, pile, null); }

  static Command toPile(GamePiece card, String pile, GamePiece[] shown) {
    final String[] s = slot(card);
    final Hands.Card known = here(s[0]) || "known".equals(s.length > 3 ? s[3] : "") ? opened.get(s[2]) : null;
    Hands.Card c = known;
    if (c == null) {
      try { c = HandService.reveal(game(), Integer.parseInt(s[1]), hash("reveal " + s[1]), "Here I Stand: a card from " + Data.the(s[0]) + "'s hand"); }
      catch (Exception e) { return Setup.say("⚠ The Fair Play service did not reveal the card (" + e.getMessage() + ")."); }
    }
    return out(s, c, pile, shown);
  }

  /** The card leaves the seat's slots: checked on every computer, then a public piece on the pile. */
  private static Command out(String[] s, Hands.Card card, String pile, GamePiece[] piece) {
    final List<Hands.Slot> left = slots(s[0]);
    left.removeIf(x -> x.k == card.k);
    Command c = check(new Check("play", s[0], s[1] + ":" + s[2], Hands.wire(card), "", ""));
    c = c.append(setSlots(s[0], left)).append(addOut(card));
    final GamePiece p = cardPiece(card.card);
    if (p == null) return c.append(Setup.say("⚠ No piece for the card " + card.card + "."));
    if (piece != null) piece[0] = p;
    final DrawPile d = DrawPile.findDrawPile(pile);
    if (d != null) {
      c = c.append(d.getMap().placeAt(p, d.getPosition()));
      c = c.append(Cards.toPile(p, d));
    }
    return c;
  }

  /** The card leaves the hand of the seat to another seat's hand, unseen by the others (a gift, a random draw). */
  static Command pass(GamePiece card, String to) {
    final String[] s = slot(card);
    if (s[0].equals(to)) return new NullCommand();
    final String h = hash("pass " + s[1] + " " + to);
    final HandService.Pass p;
    try { p = HandService.pass(game(), Integer.parseInt(s[1]), to, h); }
    catch (Exception e) { return Setup.say("⚠ The Fair Play service did not pass the card (" + e.getMessage() + ")."); }
    final List<Hands.Slot> from = slots(s[0]), into = slots(to);
    from.removeIf(x -> x.k == p.slot.k);
    into.add(p.slot);
    return check(new Check("pass", p.from, p.to, h, Hands.wire(List.of(p.slot)), p.sig)).append(setSlots(s[0], from)).append(setSlots(to, into));
  }

  /** The top card of the Main Deck, face up for all (a rule reads its CP): a public piece on the deck's spot, or null. */
  static GamePiece draw(Command[] cmd) {
    if (Engine.intProp("HHLeft", 0) <= 0) return null;
    final String h = hash("draw");
    final HandService.Draw d;
    try { d = HandService.draw(game(), Engine.intProp("HHDeal", 0) + 1, h, 1); }
    catch (Exception e) { cmd[0] = Setup.say("⚠ The Fair Play service did not draw a card (" + e.getMessage() + ")."); return null; }
    if (d.cards.isEmpty()) { cmd[0] = Engine.set("HHLeft", "0"); return null; }
    final Hands.Card card = d.cards.get(0);
    final StringBuilder cards = new StringBuilder();
    for (Hands.Card x : d.cards) cards.append(cards.length() > 0 ? ";" : "").append(Hands.wire(x));
    Command c = check(new Check("draw", String.valueOf(d.deal.d), h, Hands.wire(d.deal.cards), cards.toString(), d.deal.sig));
    c = c.append(Engine.set("HHDeal", String.valueOf(d.deal.d))).append(Engine.set("HHLeft", String.valueOf(d.deal.left))).append(addOut(card));
    final GamePiece p = cardPiece(card.card);
    final DrawPile main = DrawPile.findDrawPile("Main Deck");
    if (p != null && main != null) c = c.append(main.getMap().placeAt(p, new Point(main.getPosition().x + 160, main.getPosition().y)));
    cmd[0] = c;
    return p;
  }

  /** Public cards (from the discard pile, or cards entering this turn) into the hidden Main Deck (6.2): the played
   *  ones are given back to the service, the new ones join it from the cards set aside; their pieces leave the game. */
  static Command intoDeck(List<GamePiece> cards) {
    final List<Hands.Card> back = new ArrayList<>();
    final List<String> add = new ArrayList<>();
    final Map<String, String> out = outs();
    Command c = new NullCommand();
    for (GamePiece p : cards) {
      final String n = Engine.name(p);
      final String w = out.remove(n);
      if (w != null) back.add(Hands.unwireCard(w)); else add.add(n);
      c = c.append(remove(p));
    }
    try {
      if (!back.isEmpty()) HandService.giveBack(game(), hash("return"), back);
      int left = Engine.intProp("HHLeft", 0) + back.size();
      if (!add.isEmpty()) left = HandService.deck(game(), hash("deck"), add, List.of());
      c = c.append(Engine.set("HHLeft", String.valueOf(left)));
    }
    catch (Exception e) { return Setup.say("⚠ The Fair Play service did not take the cards back (" + e.getMessage() + "): try again."); }
    return c.append(Engine.set("HHOut", String.join(";", out.values())));
  }

  /** A card taken out of the hidden Main Deck by a rule (set aside by the service); its piece goes onto the pile. */
  static Command outOfDeck(String name, String pile) {
    try {
      final int left = HandService.deck(game(), hash("aside"), List.of(), List.of(name));
      Command c = Engine.set("HHLeft", String.valueOf(left));
      final GamePiece p = cardPiece(name);
      final DrawPile d = DrawPile.findDrawPile(pile);
      if (p != null && d != null) c = c.append(d.getMap().placeAt(p, d.getPosition())).append(Cards.toPile(p, d));
      return c;
    }
    catch (Exception e) { return Setup.say("⚠ The Fair Play service did not set " + name + " aside (" + e.getMessage() + ")."); }
  }

  private static Map<String, String> outs() {
    final Map<String, String> m = new LinkedHashMap<>();
    for (String w : Engine.prop("HHOut").split(";")) {
      if (w.isEmpty()) continue;
      try { m.put(Hands.unwireCard(w).card, w); } catch (RuntimeException e) { /* skip */ }
    }
    return m;
  }

  private static Command addOut(Hands.Card card) {
    final Map<String, String> m = outs();
    m.put(card.card, Hands.wire(card));
    return Engine.set("HHOut", String.join(";", m.values()));
  }

  /** A card this computer knows of another seat (sealed for the Diet of Worms, 18.1): a piece that plays it. */
  static GamePiece known(String seat, String cardWire) {
    cache();
    final Hands.Card c;
    try { c = Hands.unwireCard(cardWire); } catch (RuntimeException e) { return null; }
    for (Hands.Slot x : slots(seat)) {
      if (x.k != c.k) continue;
      opened.put(x.fp, c);
      final GamePiece p = cardPiece(c.card);
      if (p == null) return null;
      slotOf.put(p, new String[] {seat, String.valueOf(x.k), x.fp, "known"});
      return p;
    }
    return null;
  }

  /** The wire text of a hidden card this computer holds (k:card:salt), or "". */
  static String wireOf(GamePiece p) {
    final String[] s = slot(p);
    final Hands.Card c = s == null ? null : opened.get(s[2]);
    return c == null ? "" : Hands.wire(c);
  }

  /** End game for this computer's seats (off the UI thread). */
  static void finish() {
    final String g = game();
    final List<String> seats = new ArrayList<>();
    for (String pw : Engine.players()) if (here(pw)) seats.add(pw);
    if (seats.isEmpty()) return;
    final Thread t = new Thread(() -> {
      for (String pw : seats) { try { HandService.finish(g, pw, new HiddenHands(MODULE, g).key()); } catch (Exception ignored) { /* offline */ } }
    }, "his-hands-finish");
    t.setDaemon(true);
    t.start();
  }

  // ------------------------------------------------------------------ a hand shown to another power

  /** An event lets the viewer review the owner's hand (Spanish Inquisition, Papal Inquisition): the service locks the
   *  owner's cards to the viewer; only the viewer's computer opens them. The review is on the public record. */
  static Command show(String owner, String viewer, String reason) {
    if (!on() || slots(owner).isEmpty()) return new NullCommand();
    final String h = hash("show " + owner + " " + viewer);
    final List<Hands.Slot> s;
    try { s = HandService.show(game(), owner, viewer, h, reason); }
    catch (Exception e) { return Setup.say("⚠ The Fair Play service did not show " + Data.the(owner) + "'s hand (" + e.getMessage() + ")."); }
    final List<String> keep = new ArrayList<>();
    for (String e : Engine.prop("HHShown").split("!")) if (!e.isEmpty() && !e.startsWith(owner + "|" + viewer + "|")) keep.add(e);
    keep.add(owner + "|" + viewer + "|" + Hands.wire(s));
    return check(new Check("show", owner, viewer, h, Hands.wire(s), reason)).append(Engine.set("HHShown", String.join("!", keep)));
  }

  /** The owner's cards as the viewer saw them (refs "#k" with their names where this computer is the viewer's). */
  static List<String[]> shown(String owner, String viewer) {
    final List<String[]> out = new ArrayList<>();
    for (String e : Engine.prop("HHShown").split("!")) {
      if (!e.startsWith(owner + "|" + viewer + "|")) continue;
      final List<Hands.Slot> s;
      try { s = Hands.unwire(e.substring(owner.length() + viewer.length() + 2)); } catch (RuntimeException x) { continue; }
      final Map<Integer, String> names = new HashMap<>();
      if (here(viewer)) for (Hands.Card c : hh().openShown(owner, s)) names.put(c.k, c.card);
      for (Hands.Slot x : s) {
        boolean still = false;
        for (Hands.Slot y : slots(owner)) if (y.k == x.k) still = true;
        if (still) out.add(new String[] {"#" + x.k, names.getOrDefault(x.k, "a card")});
      }
    }
    return out;
  }

  static Command clearShown() { return Engine.set("HHShown", ""); }

  // ------------------------------------------------------------------ the checks every computer makes

  /** A deal, a play, a pass or a public draw: checked where it is executed (every computer, replays too). */
  static final class Check extends Command {
    final String kind, a, b, c, d, e;
    Check(String kind, String a, String b, String c, String d, String e) {
      this.kind = kind; this.a = a; this.b = b; this.c = c; this.d = d; this.e = e;
    }
    @Override protected void executeCommand() {
      if (!on()) return;
      boolean ok;
      try {
        switch (kind) {
          case "deal": ok = hh().dealOk(Integer.parseInt(b), c, a, Hands.unwire(d), e); break;
          case "play": {
            final String[] kf = b.split(":", 2);
            final Hands.Slot s = new Hands.Slot(Integer.parseInt(kf[0]), kf[1], null);
            boolean held = false;
            for (Hands.Slot x : slots(a)) if (x.k == s.k && x.fp.equals(s.fp)) held = true;
            ok = held && hh().playOk(s, a, Hands.unwireCard(c));
            break;
          }
          case "pass": ok = hh().passOk(c, a, b, Hands.unwire(d).get(0), e); break;
          case "draw": {
            final List<Hands.Card> cards = new ArrayList<>();
            for (String w : d.split(";")) cards.add(Hands.unwireCard(w));
            ok = hh().drawOk(Integer.parseInt(a), b, Hands.unwire(c), cards, e);
            break;
          }
          case "show": {   // the viewer's computer shows the player the cards; nobody else can open them
            ok = true;
            if (here(b)) {
              final List<String> n = new ArrayList<>();
              for (Hands.Card x : hh().openShown(a, Hands.unwire(d))) n.add(x.card);
              GameModule.getGameModule().getChatter().show("(only you see this) " + Data.The(a) + "'s hand: " + (n.isEmpty() ? "no card" : String.join(", ", n)) + ".");
            }
            break;
          }
          default: ok = true;
        }
      }
      catch (RuntimeException ex) { ok = false; }
      if (!ok) {
        final String what = "play".equals(kind) ? "the card played from the " + a + " hand" : "deal".equals(kind) ? "the cards dealt to the " + a
                            : "pass".equals(kind) ? "the card passed from " + Data.the(a) + "'s hand" : "the card drawn from the deck";
        GameModule.getGameModule().getChatter().show("* ⚠ Hidden hands: " + what + " does not match the Fair Play service's record.");
      }
    }
    @Override protected Command myUndoCommand() { return null; }
  }

  private static Command check(Check c) { c.execute(); return c; }

  static final String PREFIX = "his.hands\t";

  @Override public Command decode(String s) {
    if (!s.startsWith(PREFIX)) return null;
    final SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(s.substring(PREFIX.length()), '\t');
    return new Check(d.nextToken(""), d.nextToken(""), d.nextToken(""), d.nextToken(""), d.nextToken(""), d.nextToken(""));
  }

  @Override public String encode(Command c) {
    if (!(c instanceof Check)) return null;
    final Check x = (Check) c;
    return PREFIX + new SequenceEncoder(x.kind, '\t').append(x.a).append(x.b).append(x.c).append(x.d).append(x.e).getValue();
  }

  /** Whether a step holds a hidden-hand move (a reveal for Undo). */
  /** Whether the step shows hidden hand information for Undo (Steps): any hidden-hand move, save the player's own card
   *  played from its hand ({@code ownPlay}), which may be taken back (Mark, 2026-12-10). */
  static boolean reveals(Command c, boolean ownPlay) {
    if (c instanceof Check) return !(ownPlay && "play".equals(((Check) c).kind));
    for (Command s : c.getSubCommands()) if (reveals(s, ownPlay)) return true;
    return false;
  }

  static boolean inStep(Command c) {
    if (c instanceof Check) return true;
    for (Command s : c.getSubCommands()) if (inStep(s)) return true;
    return false;
  }

  // ------------------------------------------------------------------ install: encoder, preference, the hand windows

  private static boolean installed;

  static void install() {
    if (installed) return;
    installed = true;
    final GameModule gm = GameModule.getGameModule();
    gm.addCommandEncoder(new HisHands());
    if (!gm.isEditorOpen() && gm.getPrefs().getOption(PREF) == null) {
      gm.getPrefs().addOption("Here I Stand", new VASSAL.configure.BooleanConfigurer(PREF,
        "Hide each power's cards in games between people on different computers (Fair Play service)", Boolean.TRUE));
    }
    // game over: this computer presses End game for its seats, so the service publishes every card (replays, reports)
    final VASSAL.build.module.properties.MutableProperty phase = gm.getMutableProperty("Phase");
    if (phase != null) phase.addMutablePropertyChangeListener(e -> { if ("Over".equals(e.getNewValue()) && on()) finish(); });
    for (String pw : Data.MAJORS) {
      final VASSAL.build.module.Map m = Engine.map(pw + " hand");
      if (m == null) continue;
      m.addDrawComponent(new VASSAL.build.module.map.Drawable() {
        @Override public void draw(Graphics g, VASSAL.build.module.Map map) {
          if (!on() || !here(pw)) return;
          int k = 0;
          for (GamePiece p : hidden(pw)) {
            final Point at = map.mapToComponent(Cards.hiddenSlot(pw, k++));
            final java.awt.GraphicsConfiguration gc = map.getView().getGraphicsConfiguration();
            p.draw(g, at.x, at.y, map.getView(), map.getZoom() * (gc == null ? 1.0 : gc.getDefaultTransform().getScaleX()));
          }
        }
        @Override public boolean drawAboveCounters() { return true; }
      });
    }
  }
}
