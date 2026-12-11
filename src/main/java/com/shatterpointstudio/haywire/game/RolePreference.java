package com.shatterpointstudio.haywire.game;

// RolePreference — which role a player wants in the lobby.
// ========================================================
// BEGINNER NOTE — what is this file?
// An "enum" is a small list of named options. In the lobby, a
// player stands on a pad to say which role they want:
//   ANIMAL — standing on the Animal pad: "I want to be an animal."
//   FARMER — standing on the Farmer pad: "I want to be the farmer."
//   ANY    — not standing on a pad, or no preference: "Put me where
//            I am needed." They become an animal unless the game
//            still needs a farmer (see LobbyManager.assignRoles()).
//
// WHY a separate enum instead of a true/false "wants farmer" flag?
// Because there are three answers, not two, and an enum makes it
// impossible to accidentally pass a nonsense value. The compiler
// checks it.
//
// NOTE: this is only a preference. The final role is decided by
// LobbyManager when the countdown finishes — if two people want to
// be the farmer, only one of them gets it, and the other becomes an
// animal. If nobody wants to be the farmer, one player is picked at
// random. That is the rule from the finalised V1 plan.
public enum RolePreference {
    // Wants to be an animal (a chicken in V1).
    ANIMAL,

    // Wants to be the farmer.
    FARMER,

    // No preference. Used when a player is queued but is not
    // standing on either pad.
    ANY
}
