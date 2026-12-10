// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.hands;

import java.util.ArrayList;
import java.util.List;
import vbase.room.Identity;

/**
 * One game's hidden hands as a module's rules code uses them (docs/hands.md): this player's seat key, opening the cards
 * dealt to a seat of theirs, and the checks every computer makes on a deal or a play. The network calls are
 * {@link HandService}'s, made off the UI thread. Holds no card: the module keeps the cards it opens in memory only.
 */
public final class HiddenHands {
  public final String module, game;

  /** module: the module's Fair Play service id; game: the Fair Play game (DiceService.newGame, or the turn-based room's game). */
  public HiddenHands(String module, String game) { this.module = module; this.game = game; }

  /** This player's root secret for hidden hands, from their identity on this computer (never Vassal's getUserId()). */
  public static byte[] root() { return Identity.local().secret(Hands.VERSION); }

  /** This player's key in this game (the same on every run on this computer). */
  public Hands.SeatKey key() { return Hands.seatKey(root(), module, game); }

  /** The lock context of card k held by a seat. */
  public String context(int k, String seat) { return Hands.context(module, game, k, seat); }

  /** Opens the cards of one of this player's seats; a slot that does not open (not sent yet, another seat's) is left out. */
  public List<Hands.Card> open(String seat, List<Hands.Slot> slots) {
    final Hands.SeatKey key = key();
    final List<Hands.Card> out = new ArrayList<>();
    for (Hands.Slot s : slots) {
      try { out.add(Hands.unlock(key, s, context(s.k, seat))); }
      catch (java.security.GeneralSecurityException e) { /* not this seat's, or not sent yet: fetch HandService.held */ }
    }
    return out;
  }

  /** Whether the service made this deal to this seat for this action: every computer checks it, replays included. */
  public boolean dealOk(int d, String actionHash, String seat, List<Hands.Slot> slots, String sig) {
    return Hands.dealSigned(module, game, d, actionHash, seat, slots, sig);
  }

  /** Whether the service passed this card from one seat to another for this action (the slot then belongs to seat to). */
  public boolean passOk(String actionHash, String from, String to, Hands.Slot slot, String sig) {
    return Hands.passSigned(module, game, actionHash, from, to, slot, sig);
  }

  /** Whether the cards of a public draw are the ones the service drew (its deal to the table, checked as any deal). */
  public boolean drawOk(int d, String actionHash, List<Hands.Slot> slots, List<Hands.Card> cards, String sig) {
    if (!dealOk(d, actionHash, Hands.TABLE, slots, sig) || slots.size() != cards.size()) return false;
    for (int i = 0; i < slots.size(); i++) if (!playOk(slots.get(i), Hands.TABLE, cards.get(i))) return false;
    return true;
  }

  /** Opens the cards of another seat shown to this player (HandService.show): each checked against the owner's slot. */
  public List<Hands.Card> openShown(String owner, List<Hands.Slot> shown) { return open(owner, shown); }

  /** Whether a card played from a seat's hand is the one dealt in that slot. */
  public boolean playOk(Hands.Slot slot, String seat, Hands.Card card) { return Hands.matches(slot, context(card.k, seat), card); }
}
