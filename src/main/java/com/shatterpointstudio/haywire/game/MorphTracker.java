package com.shatterpointstudio.haywire.game;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// MorphTracker — pure logic for "who is a chicken right now".
// ==============================================================
// BEGINNER NOTE — what is this file?
// Morphing is the chicken costume: at the scramble, every animal
// player is turned into a chicken for the whole round, and at
// match end they are turned back into their normal human self.
// The Hytale work (putting the morph effect on, taking it off)
// lives in WorldBridge, because only it can touch the world.
// This class is the part that needs NO Hytale at all, so the
// test harness can check it without a server:
//   - WHO gets morphed (the rule): real animal players only.
//     The farmer stays human, and test dummies are never morphed
//     (they already have their own Cactee bodies — see
//     DummySpawner — and there is no real player behind them).
//   - WHO is morphed right now (the list): WorldBridge marks a
//     player here when the effect goes on, and unmarks them when
//     it comes off. The list is the safety net: if a match ends
//     through a path that does not pass the player list along,
//     WorldBridge can still unmorph everyone on this list, and
//     on shutdown it can strip every morph left over, so nobody
//     can ever be left as a chicken in the lobby.
//
// WHY track it here instead of just asking Hytale "who is wearing
// the effect"? Asking Hytale means touching a player's entity,
// which only works while they are online and on a world thread.
// This list is plain Java: always readable, even for a player
// who logged out mid-match (their entry is dropped when the
// unmorph attempt finds them offline).
public final class MorphTracker {

    // The player ids (UUID strings) currently morphed.
    private final Set<String> morphed = new HashSet<>();

    // Should this player be morphed? The whole rule in one
    // place, so WorldBridge and the tests can never disagree:
    // a real animal player, yes; the farmer, a dummy, or a
    // missing id, no.
    public static boolean shouldMorph(String playerId, boolean isFarmer, boolean isDummy) {
        return playerId != null && !playerId.isBlank() && !isFarmer && !isDummy;
    }

    // Remember that this player is now morphed. Only call it
    // after the effect really went on (WorldBridge does that).
    public void markMorphed(String playerId) {
        if (playerId != null) {
            morphed.add(playerId);
        }
    }

    // Forget a player: the effect came off (or the attempt to
    // take it off found them offline). Safe to call for someone
    // who was never morphed.
    public void markUnmorphed(String playerId) {
        morphed.remove(playerId);
    }

    // Is this player morphed right now?
    public boolean isMorphed(String playerId) {
        return playerId != null && morphed.contains(playerId);
    }

    // How many players are morphed right now.
    public int morphedCount() {
        return morphed.size();
    }

    // Everyone currently morphed, as a copy (so the caller cannot
    // change this list by changing theirs). Used at match end and
    // shutdown to strip every morph that is still on.
    public Set<String> morphedSnapshot() {
        return Collections.unmodifiableSet(new HashSet<>(morphed));
    }

    // The animals of a finished match, as the ids to unmorph:
    // the farmer is left out (they were never morphed), dummies
    // are left out (no real player), and anyone already
    // unmorphed is left out too. A null list means "no list was
    // passed" — fall back to everyone still marked morphed.
    public List<String> toUnmorph(String farmerId, List<String> animalIds) {
        if (animalIds == null) {
            return List.copyOf(morphedSnapshot());
        }
        return animalIds.stream()
                .filter(id -> id != null && !id.equals(farmerId) && morphed.contains(id))
                .toList();
    }
}
