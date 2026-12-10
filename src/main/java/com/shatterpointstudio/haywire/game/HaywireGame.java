package com.shatterpointstudio.haywire.game;

import com.shatterpointstudio.haywire.config.ChickenConfig;
import com.shatterpointstudio.haywire.config.FarmerConfig;
import com.shatterpointstudio.haywire.config.GameConfig;

// HaywireGame — the match manager (scaffold only, no logic yet).
// ==============================================================
// BEGINNER NOTE — what is this file?
// This class will eventually run one match of Barn Escape: it will
// keep track of who is playing, what stage the match is in, how much
// damage has been done, who is penned, and who has escaped.
//
// Right now it is only a skeleton. Every method below is a TODO —
// a note saying "this is where that piece will go". That is on
// purpose: this step is a scaffold, and writing fake game logic
// (for example, guessing at Hytale event names we have not verified)
// would be worse than writing nothing, because it would look finished
// when it is not, and it would not compile against the real server.
//
// HOW TO READ THIS FILE:
//   - The fields at the top are the things one match needs to remember.
//   - The methods below are the jobs one match needs to do, in the
//     order a match happens: lobby -> scramble -> playing -> ended.
//   - Each TODO says what the method must do, and which number from
//     the plan / config it must use. When we implement a method, we
//     delete its TODO and write the real code.
//
// The numbers in the TODOs come from the finalised V1 plan
// (docs/Barn-Escape-V1-Plan.md). If a number here and a number in
// the plan disagree, the plan wins — fix this file, not the plan.
public class HaywireGame {

    // The settings for this match. Passed in when the game is created.
    // WHY store them? So every method below reads the same numbers,
    // and changing config.yml changes the whole match at once.
    private final GameConfig gameConfig;
    private final ChickenConfig chickenConfig;
    private final FarmerConfig farmerConfig;

    // What stage the match is in right now. Starts in LOBBY.
    private GameState state = GameState.LOBBY;

    // Creates a new match. Nothing has started yet — the constructor
    // only remembers the settings. Starting the match is startLobby()'s
    // job, which does not exist yet (see the TODOs below).
    public HaywireGame(GameConfig gameConfig, ChickenConfig chickenConfig, FarmerConfig farmerConfig) {
        this.gameConfig = gameConfig;
        this.chickenConfig = chickenConfig;
        this.farmerConfig = farmerConfig;
    }

    // Returns the current stage, so other code can ask "are we in the
    // lobby, or is the match already playing?"
    public GameState getState() {
        return state;
    }

    // TODO (lobby): open the lobby in the barn. Players stand on the
    // Animal pad or the Farmer pad to queue. When at least
    // gameConfig.minAnimals animals and 1 farmer are queued, start the
    // 60-second countdown (gameConfig.lobbyCountdownSeconds). If the
    // lobby drops below the minimum, cancel the countdown. If the
    // lobby fills to maxAnimals, jump the countdown to 10 seconds.
    // No commands are used to queue — pads only.

    // TODO (scramble): after the lobby countdown, teleport the animals
    // to the farm and hold the farmer behind the fence for
    // gameConfig.scrambleSeconds (15). Tasks are locked during this
    // stage and task glow is off. Then release the farmer and move
    // to PLAYING.

    // TODO (tasks / damage meter): when an animal finishes a task
    // station (gameConfig.taskHitsToComplete good timed hits), add 1
    // to the damage meter and give them gameConfig.pointsPerTask
    // points, banked immediately. Show the meter to both teams.
    // Task stations needed scales with lobby size: 3-4 animals need
    // 3 completed, 5-6 need 4, 7-8 need 5. A completed station cannot
    // be redone (farmer repair, post-V1, is the only exception).

    // TODO (farmer grab / carry / struggle): farmer picks up with
    // left-click and sets down with right-click. A carried animal
    // struggles with skill-checks: 4 in a row to break free
    // (gameConfig.struggleHitsToBreakFree), a failed check resets
    // progress to 0, and struggling slows the farmer.

    // TODO (pens / rescue): each animal type has its own pen (V1: a
    // chicken coop, unlimited capacity). A teammate holds interact
    // for gameConfig.rescueHoldSeconds (5) to free a penned animal.
    // No one is ever out forever.

    // TODO (exit gates): there are 2 exit gates. When the damage
    // meter is full, a gate needs one final skill-check to escape
    // (V1). If over half the animals are penned, the gate is blocked
    // (V1: a message pop-up). If only one free animal is left, others
    // are penned, and under half have escaped, that animal cannot
    // escape — they must rescue first.

    // TODO (winning / losing): animals win if OVER half escape.
    // The game ends only when no free-roaming animals are left, or
    // the timer (gameConfig.timerMinutes, 10) runs out. Escaped
    // animals spectate the rest (left-click / right-click to cycle).
    // Show an end screen with a recap of all points earned, plus a
    // small consolation (gameConfig.pointsConsolationPenned) for
    // penned animals.

    // TODO (points): bank points as they are earned — per task
    // (gameConfig.pointsPerTask), per escape
    // (gameConfig.pointsPerEscape), per pen for the farmer
    // (gameConfig.pointsPerPen). V1 only tracks and saves them;
    // there is no cosmetics shop yet.
}
