package com.shatterpointstudio.haywire.game;

// GameState — what stage a match is in right now.
// ===============================================
// BEGINNER NOTE — what is this file?
// An "enum" is a small list of named options that a variable can be.
// Instead of remembering that "stage 2" means "scramble", the code
// can say GameState.SCRAMBLE, which a human can actually read.
//
// A match moves through these stages in order:
//   LOBBY    -> players are in the barn, queuing on the pads.
//   SCRAMBLE -> the 15-second head start: animals run and hide,
//               tasks are locked, the farmer is behind the fence.
//   PLAYING  -> the farmer is released, the 10-minute timer runs,
//               tasks, pens, rescues and escapes all happen here.
//   ENDED    -> no free-roaming animals are left, or the timer ran
//               out. Points are totalled and shown on the end screen.
//
// WHY an enum instead of a true/false flag? Because a game has more
// than two stages, and an enum makes it impossible to accidentally
// set the stage to a nonsense value like 99. The compiler checks it.
public enum GameState {
    // Players are queuing in the lobby barn. No match is running yet.
    LOBBY,

    // Countdown finished; a fresh farm copy is spawning from the
    // template. Nobody has teleported yet. Spawn failure here
    // requeues (first) or unqueues (second) — see MatchSession.
    PREPARING,

    // The 15-second scramble. Animals hide, tasks are locked.
    SCRAMBLE,

    // The main match. Timer is running, tasks are live.
    PLAYING,

    // The match is over and the end screen recap is showing:
    // fixed farm shot + ranked points, 90s, F skips after 5s
    // (Alayna, 2026-12-16). Farm copy stays alive; lobby closed.
    END_SCREEN,

    // Recap finished: cleanup + return to lobby, then LOBBY.
    // Momentary, never a resting stage.
    ENDED
}
