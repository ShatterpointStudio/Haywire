package com.shatterpointstudio.haywire.game;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// CameraTracker — pure logic for "whose camera is locked in
// third person right now".
// ==============================================================
// BEGINNER NOTE — what is this file?
// When an animal is morphed into a chicken, Haywire also locks
// their camera into third person, so they can SEE their chicken
// instead of staring at the farm from inside a chicken's head
// (first person). At match end the camera lock comes off again,
// so they are back to their normal view in the lobby. The Hytale
// work (sending the camera packet, and the reset packet) lives
// in WorldBridge, because only it can touch the world. This
// class is the part that needs NO Hytale at all, so the test
// harness can check it without a server:
//   - WHO gets the locked camera (the rule): exactly the same
//     players as the morph — real animal players only. The
//     farmer stays in their normal view, and test dummies are
//     never forced (there is no real player behind them).
//   - WHO is locked right now (the list): WorldBridge marks a
//     player here when the lock packet really went out, and
//     unmarks them when the reset packet went out. The list is
//     the safety net: if a match ends through a path that does
//     not pass the player list along, WorldBridge can still
//     reset every camera on this list, and on shutdown it can
//     reset every camera left over, so nobody can ever be left
//     locked in third person in the lobby.
//
// WHY track it here instead of just reusing MorphTracker? The
// camera and the morph are tied together in the normal case —
// a chicken is always in third person — but they are two
// different things that can fail separately: the morph effect
// can fail while the camera packet works, or the camera packet
// can fail while the morph works. If they shared one list, a
// failed morph would leave a player locked in third person
// with no record of it, or a failed camera send would claim a
// lock that never happened. Two lists, one rule each, and the
// reset is always attempted even if the unmorph fails — see
// WorldBridge.unmorphPlayer and resetAllCameras.
public final class CameraTracker {

    // The player ids (UUID strings) whose camera is currently
    // locked in third person.
    private final Set<String> locked = new HashSet<>();

    // Primed: put into UNLOCKED third person in the lobby
    // BEFORE the farm teleport (mimicking Alayna's V press,
    // 2026-12-12 — the configuration where vanilla targeting
    // works). A locked prime was tried for camera restore
    // and broke outlines again the same day; never lock the
    // prime. The lock lands after the morph (markLocked
    // moves the player out of this set). Primed is tracked
    // separately so a prime whose morph/lock never landed
    // still gets its camera handed back at match end.
    private final Set<String> primed = new HashSet<>();

    // Should this player's camera be locked? The whole rule in
    // one place, so WorldBridge and the tests can never disagree:
    // a real animal player, yes; the farmer, a dummy, or a
    // missing id, no. (Same rule as MorphTracker.shouldMorph —
    // the camera follows the morph, it never goes on its own.)
    public static boolean shouldForce(String playerId, boolean isFarmer, boolean isDummy) {
        return playerId != null && !playerId.isBlank() && !isFarmer && !isDummy;
    }

    // Remember that this player's camera is now locked. Only
    // call it after the lock packet really went out (WorldBridge
    // does that).
    public void markLocked(String playerId) {
        if (playerId != null) {
            locked.add(playerId);
            primed.remove(playerId);
        }
    }

    public void markPrimed(String playerId) {
        if (playerId != null && !locked.contains(playerId)) {
            primed.add(playerId);
        }
    }

    public boolean isPrimed(String playerId) {
        return playerId != null && primed.contains(playerId);
    }

    // Everyone needing a reset: primed or locked.
    public Set<String> resetSnapshot() {
        Set<String> all = new HashSet<>(locked);
        all.addAll(primed);
        return Collections.unmodifiableSet(all);
    }

    // Forget a player: the reset packet went out (or the attempt
    // to send it found them offline). Safe to call for someone
    // who was never locked.
    public void markUnlocked(String playerId) {
        locked.remove(playerId);
        primed.remove(playerId);
    }

    // Is this player's camera locked right now?
    public boolean isLocked(String playerId) {
        return playerId != null && locked.contains(playerId);
    }

    // How many cameras are locked right now.
    public int lockedCount() {
        return locked.size();
    }

    // Everyone currently locked, as a copy (so the caller cannot
    // change this list by changing theirs). Used at match end and
    // shutdown to reset every camera that is still locked.
    public Set<String> lockedSnapshot() {
        return Collections.unmodifiableSet(new HashSet<>(locked));
    }

    // The animals of a finished match, as the ids to reset:
    // the farmer is left out (their camera was never locked),
    // dummies are left out (no real player), and anyone already
    // unlocked is left out too. A null list means "no list was
    // passed" — fall back to everyone still marked locked.
    public List<String> toReset(String farmerId, List<String> animalIds) {
        if (animalIds == null) {
            return List.copyOf(lockedSnapshot());
        }
        return animalIds.stream()
                .filter(id -> id != null && !id.equals(farmerId) && locked.contains(id))
                .toList();
    }
}
