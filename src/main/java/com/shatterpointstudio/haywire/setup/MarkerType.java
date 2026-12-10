package com.shatterpointstudio.haywire.setup;

// MarkerType — the kinds of physical markers used to build a map.
// ===============================================================
// BEGINNER NOTE — what is this file?
// In Haywire, a map is built by walking around in the world and
// placing physical marker items — not by typing commands or editing
// a text file. Each marker says "something important goes here".
//
// This enum is the list of marker kinds that exist. When the setup
// code (a later step) saves a marker, it saves which kind it is, so
// the game knows what to do with that spot when a match starts.
//
// The kinds, from the finalised V1 plan:
//   ANIMAL_SPAWN — where animals appear at the start of a match.
//   FARMER_SPAWN — where the farmer appears after the scramble.
//   PEN          — a pen zone. V1 has one kind of pen, the chicken
//                  coop. Later, each animal type gets its own pen,
//                  so this kind will need to remember WHICH animal
//                  it is for (that is a later change, not a V1 one).
//   TASK_STATION — where a timed skill-check task happens.
//   EXIT_GATE    — one of the 2 exit gates.
//
// WHY an enum? Same reason as GameState: it makes it impossible to
// save a marker with a misspelled kind like "taks_station". The
// compiler catches that mistake before the game ever runs.
//
// HOW markers are reused (from the plan): the plugin saves a marker's
// spot to the map file, the marker hides during a match, and it comes
// back in setup mode so it can be moved. It is NOT deleted when a
// player spawns there.
public enum MarkerType {
    // Where animals appear at the start of a match.
    ANIMAL_SPAWN,

    // Where the farmer appears after the 15-second scramble.
    FARMER_SPAWN,

    // A pen zone (V1: the chicken coop).
    PEN,

    // Where a timed skill-check task happens.
    TASK_STATION,

    // One of the 2 exit gates.
    EXIT_GATE
}
