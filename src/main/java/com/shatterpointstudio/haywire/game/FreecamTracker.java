package com.shatterpointstudio.haywire.game;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

// FreecamTracker — pure logic for "who is an escaped ghost
// spectating in freecam right now".
// =============================================================
// BEGINNER NOTE — what is this file?
// When an animal escapes, they do not leave the match: they
// become a slightly transparent ghost who can fly through the
// farm and watch the rest of the round (Alayna, 2026-12-16).
// The Hytale work (entering/exiting the Haywire_Escaped
// gamemode type, which carries flying + no-clip + the ghost
// effect) lives in WorldBridge, because only it can touch the
// world. This class is the part that needs NO Hytale at all,
// so the test harness can check it without a server:
//   - WHO may enter freecam (the rule): a real animal player
//     who has ESCAPED. Never the farmer, never a dummy, never
//     an animal still playing.
//   - WHO is in freecam right now (the list): WorldBridge
//     marks a player here only after the engine really
//     entered the type, and unmarks them when the exit really
//     ran (or the player was found offline — the type itself
//     persists on their saved player, and reconnect / lobby
//     stale cleanup re-checks it against the engine, so
//     dropping the tracker entry loses nothing).
//   - The ENTER / EXIT decisions given the type the engine
//     says the player is in right now. This matters because
//     the engine refuses to enter a type while ANY type is
//     active, and Haywire must never exit a type it did not
//     put the player in (another plugin's, or a vanilla one).
//
// WHY track it here instead of just asking Hytale? Same reason
// as MorphTracker / CameraTracker: asking Hytale means
// touching a player's entity on a world thread while they are
// online. This list is plain Java, always readable, and it is
// the safety net match end and shutdown use to exit everyone
// still ghosting, even if the player list was never passed
// along.
public final class FreecamTracker {

    // What WorldBridge should do about entering freecam, given
    // the gamemode type the engine reports for the player.
    public enum EnterDecision {
        // No type active: safe to enter Haywire_Escaped.
        ENTER,
        // Already in Haywire_Escaped (reconnect, double call):
        // just make sure the tracker knows; do not re-enter.
        ALREADY_OURS,
        // In some OTHER type: abort. Never exit a type Haywire
        // did not apply, and the engine would refuse the enter
        // anyway while another type is active.
        BLOCKED_BY_OTHER
    }

    // The player ids (UUID strings) currently in freecam.
    private final Set<String> inFreecam = new HashSet<>();

    // Should this player be put into escaped freecam? The whole
    // rule in one place, so WorldBridge and the tests can never
    // disagree: a real, escaped animal, yes; the farmer, a
    // dummy, an animal still playing, or a missing id, no.
    public static boolean shouldFreecam(String playerId, boolean isFarmer,
                                        boolean isDummy, boolean isEscaped) {
        return playerId != null && !playerId.isBlank()
                && !isFarmer && !isDummy && isEscaped;
    }

    // Decide an enter from the engine's current type id
    // (null = no type active). Pure, harness-tested.
    public static EnterDecision decideEnter(String currentTypeId, String ownTypeId) {
        if (currentTypeId == null || currentTypeId.isBlank()) {
            return EnterDecision.ENTER;
        }
        return currentTypeId.equals(ownTypeId)
                ? EnterDecision.ALREADY_OURS
                : EnterDecision.BLOCKED_BY_OTHER;
    }

    // May Haywire exit this player from freecam? Only when the
    // engine says they are in Haywire's own type — exiting any
    // other type would strip something Haywire never applied.
    public static boolean mayExit(String currentTypeId, String ownTypeId) {
        return ownTypeId != null && ownTypeId.equals(currentTypeId);
    }

    // Remember that this player is in freecam now. Only call it
    // after the engine really entered the type (WorldBridge
    // does that), or when the engine already reports our type.
    public void markEntered(String playerId) {
        if (playerId != null) {
            inFreecam.add(playerId);
        }
    }

    // Forget a player: the exit ran, or they were found offline
    // (the type persists on their saved player; reconnect and
    // lobby stale cleanup re-check the engine directly). Safe
    // to call for someone who was never in freecam.
    public void markExited(String playerId) {
        inFreecam.remove(playerId);
    }

    // Is this player in freecam right now?
    public boolean isInFreecam(String playerId) {
        return playerId != null && inFreecam.contains(playerId);
    }

    // How many players are in freecam right now.
    public int freecamCount() {
        return inFreecam.size();
    }

    // Everyone currently in freecam, as a copy (so the caller
    // cannot change this list by changing theirs). Used at
    // match end and shutdown to exit every ghost still flying.
    public Set<String> freecamSnapshot() {
        return Collections.unmodifiableSet(new HashSet<>(inFreecam));
    }
}
