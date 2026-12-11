package com.shatterpointstudio.haywire.game;

import com.shatterpointstudio.haywire.config.ChickenConfig;
import com.shatterpointstudio.haywire.config.FarmerConfig;
import com.shatterpointstudio.haywire.config.GameConfig;

import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

// HaywireGame — the match manager.
// ===============================
// BEGINNER NOTE — what is this file?
// This class runs one match of Barn Escape. It keeps track of who is
// playing, what stage the match is in, and how much time is left.
//
// A match moves through these stages, in order (see GameState):
//   LOBBY    -> players queue in the barn (LobbyManager).
//   SCRAMBLE -> the 15-second head start: animals run and hide,
//               tasks are locked, the farmer is behind the fence.
//   PLAYING  -> the farmer is released, the 10-minute timer runs,
//               tasks, pens, rescues and escapes all happen here.
//   ENDED    -> no free-roaming animals are left, or the timer ran
//               out. Points are totalled and shown on the end screen.
//               endMatch() reopens the lobby immediately, so ENDED
//               is only a momentary stage — the game never rests
//               in it, and the pads work again straight away.
//
// HOW TIME WORKS HERE:
// This class does NOT run its own clock. HaywirePlugin calls
// tickOneSecond() once per second (from a plain Java timer — see
// HaywirePlugin). That one method is the heartbeat of the whole
// match: it counts down the lobby countdown, then the scramble,
// then the match timer, and moves the match to the next stage when
// a timer reaches 0. Keeping all the timing in one place means
// there is only one place to look when a timer behaves oddly.
//
// WHY is there no Hytale code in this class?
// Same reason as LobbyManager: the match rules are pure logic and
// can be tested without a Hytale server. Players are known here
// only by String ids. The Hytale-specific work — teleporting real
// players to the farm, sending them a role card, watching the
// lobby pads, spawning dummy bodies — is done by WorldBridge /
// DummySpawner, which this class talks to through the
// MatchListener hook (see setMatchListener below). When a new
// world piece lands, it plugs into that hook, and nothing in here
// needs to change except the listener. The one world job still
// outstanding is morph (assigning the chicken model to each
// animal for the whole round) — that is a marked TODO below.
//
// The numbers in this file come from the finalised V1 plan
// (docs/Barn-Escape-V1-Plan.md). If a number here and a number in
// the plan disagree, the plan wins — fix this file, not the plan.
public class HaywireGame {

    // The settings for this match. Passed in when the game is created.
    // WHY store them? So every method below reads the same numbers,
    // and changing config.yml changes the whole match at once.
    private final GameConfig gameConfig;
    private final ChickenConfig chickenConfig;
    private final FarmerConfig farmerConfig;

    // The lobby queue and countdown. Created here (not passed in),
    // because a game owns exactly one lobby.
    private final LobbyManager lobby;

    // Where log messages go. In production this is the Hytale logger
    // (passed in by HaywirePlugin); in a test it can be a list that
    // collects the messages, so the test can check what was logged.
    // This class never touches Hytale's logger directly, so it stays
    // testable without a server.
    private final Consumer<String> log;

    // What stage the match is in right now. Starts in LOBBY.
    private GameState state = GameState.LOBBY;

    // Who is playing this match, once roles have been assigned.
    // Null / empty until the lobby countdown finishes.
    private String farmerId = null;
    private List<String> animalIds = List.of();

    // True if this match contains at least one test dummy. A test
    // match is for testing the lobby / countdown / teleport flow
    // only: dummies do nothing in-game, earn no points, and the
    // match is labelled TEST in every log line so it can never be
    // mistaken for a real game. Set in startScramble(), cleared in
    // startLobby() and endMatch(). See LobbyManager for how a match
    // becomes a test match (a dummy in the queue at role assignment).
    private boolean testMatch = false;
    private List<String> dummyIds = List.of();

    // An optional listener for match moments (teleport, dummy
    // bodies). See MatchListener: the Hytale side (WorldBridge)
    // registers itself here, and this class calls it when the
    // scramble starts and when the match ends. Null means nobody
    // is listening — the match still runs, it just does not
    // teleport anyone. Set once by HaywirePlugin.setup().
    private MatchListener matchListener = null;

    // Register (or clear, with null) the match listener. Called by
    // HaywirePlugin.setup() after the game is created.
    public synchronized void setMatchListener(MatchListener listener) {
        this.matchListener = listener;
    }

    // Seconds left in the current stage's timer. Only meaningful in
    // SCRAMBLE (the 15-second head start) and PLAYING (the match
    // timer). Set when the stage starts, counted down by tickOneSecond().
    private int stageSecondsRemaining = 0;

    // Creates a new match. Nothing has started yet — the constructor
    // only remembers the settings and creates the lobby. Opening the
    // lobby is startLobby()'s job.
    public HaywireGame(GameConfig gameConfig, ChickenConfig chickenConfig, FarmerConfig farmerConfig,
                       Random random, Consumer<String> log) {
        this.gameConfig = gameConfig;
        this.chickenConfig = chickenConfig;
        this.farmerConfig = farmerConfig;
        this.log = log;
        this.lobby = new LobbyManager(gameConfig, random, log);
    }

    // Convenience constructor for production use: a normal Random.
    public HaywireGame(GameConfig gameConfig, ChickenConfig chickenConfig, FarmerConfig farmerConfig,
                       Consumer<String> log) {
        this(gameConfig, chickenConfig, farmerConfig, new Random(), log);
    }

    // Returns the current stage, so other code can ask "are we in the
    // lobby, or is the match already playing?"
    public synchronized GameState getState() {
        return state;
    }

    // The lobby manager for this match. The pad-detection code (a
    // later piece) will call lobby.join() / lobby.leave() on this.
    public LobbyManager getLobby() {
        return lobby;
    }

    public GameConfig getGameConfig() {
        return gameConfig;
    }

    public ChickenConfig getChickenConfig() {
        return chickenConfig;
    }

    public FarmerConfig getFarmerConfig() {
        return farmerConfig;
    }

    // The farmer's player id for this match, or null before roles
    // have been assigned.
    public synchronized String getFarmerId() {
        return farmerId;
    }

    // The animals' player ids for this match, in join order.
    // Empty before roles have been assigned. A copy, so callers
    // cannot change the match's player list by accident.
    public synchronized List<String> getAnimalIds() {
        return List.copyOf(animalIds);
    }

    // Is this match a test match (it contains at least one dummy)?
    // Test matches are for lobby / teleport testing only — see the
    // testMatch field above. Real matches always return false here.
    public synchronized boolean isTestMatch() {
        return testMatch;
    }

    // The dummy ids in this match, or an empty list for a real match.
    public synchronized List<String> getDummyIds() {
        return List.copyOf(dummyIds);
    }

    // Is this id a test dummy in the current match? False for real
    // players, and false before roles have been assigned.
    public synchronized boolean isDummy(String playerId) {
        return playerId != null && dummyIds.contains(playerId);
    }

    // Seconds left in the scramble or the match timer (0 in LOBBY/ENDED).
    public synchronized int getStageSecondsRemaining() {
        return stageSecondsRemaining;
    }

    // Open the lobby: the match is now accepting queued players.
    // Called by HaywirePlugin.start() when the server starts, and
    // by endMatch() when a match finishes (bug 3 fix, 2026-12-10:
    // the lobby used to stay in ENDED forever, so the pads never
    // worked again until a server restart). If the game is already
    // past the lobby (a match is running), this does nothing —
    // opening a second lobby on top of a running match would be a bug.
    public synchronized void startLobby() {
        if (state != GameState.LOBBY && state != GameState.ENDED) {
            log.accept("HaywireGame: cannot open the lobby while the match is in " + state + ".");
            return;
        }
        state = GameState.LOBBY;
        farmerId = null;
        animalIds = List.of();
        testMatch = false;
        dummyIds = List.of();
        stageSecondsRemaining = 0;
        lobby.setOpen(true);
        log.accept("HaywireGame: lobby is open. Queue " + gameConfig.minTotalPlayers() + "-"
                + gameConfig.maxTotalPlayers() + " players to start a match.");
    }

    // One second passes. This is the heartbeat of the match — called
    // once per second by HaywirePlugin. It does exactly one thing per
    // stage, so the timing is easy to follow:
    //   LOBBY    -> tick the lobby countdown. If it finishes, assign
    //               roles and start the scramble.
    //   SCRAMBLE -> count the scramble down. At 0, release the farmer
    //               and start the match timer.
    //   PLAYING  -> count the match timer down. At 0, end the match.
    //   ENDED    -> nothing. endMatch() reopens the lobby
    //               immediately (see there), so ENDED is only ever a
    //               momentary stage on the way back to LOBBY — the
    //               game never rests in ENDED, and the pads never
    //               stay dead after a match ends.
    // Synchronized, for the same reason as LobbyManager: the tick
    // runs on a timer thread, while joins/leaves may come from
    // Hytale's threads.
    public synchronized void tickOneSecond() {
        switch (state) {
            case LOBBY -> {
                LobbyManager.TickResult result = lobby.tickOneSecond();
                if (result == LobbyManager.TickResult.COUNTDOWN_FINISHED) {
                    startScramble();
                }
            }
            case SCRAMBLE -> {
                stageSecondsRemaining--;
                if (stageSecondsRemaining <= 0) {
                    startPlaying();
                }
            }
            case PLAYING -> {
                stageSecondsRemaining--;
                if (stageSecondsRemaining <= 0) {
                    log.accept("HaywireGame: time is up — the 10-minute timer ran out.");
                    endMatch("timer ended");
                }
            }
            case ENDED -> {
                // Nothing to do. The match is over.
            }
        }
    }

    // Are tasks locked right now? Yes in every stage except PLAYING.
    // The task system (a later piece) must ask this before letting
    // an animal work on a task station — tasks are locked during the
    // scramble, and task glow does not start until the farmer is
    // released (PLAYING).
    public synchronized boolean areTasksLocked() {
        return state != GameState.PLAYING;
    }

    // Has the farmer been released to chase yet? Only in PLAYING.
    // During SCRAMBLE the farmer is held behind the fence.
    public synchronized boolean isFarmerReleased() {
        return state == GameState.PLAYING;
    }

    // End the match now, with a reason for the log. Later pieces
    // will call this when the last free-roaming animal is penned or
    // has escaped ("no free-roaming animals left"), which is the
    // other way a match ends besides the timer. The end-screen recap
    // and the return to the lobby are later pieces too — for now,
    // ending logs the reason, resets the lobby queue, and reopens
    // the lobby straight away (bug 3 fix, 2026-12-10: the game
    // used to stop in ENDED, the tick did nothing there, and the
    // pads never worked again until a server restart).
    public synchronized void endMatch(String reason) {
        if (state == GameState.ENDED) {
            return;
        }
        state = GameState.ENDED;
        stageSecondsRemaining = 0;
        log.accept("HaywireGame: match ended (" + reason + ")."
                + (testMatch ? " (TEST MATCH — dummies did nothing and earned no points.)" : ""));
        // Tell the world side the match is over, so it can clean up
        // anything it created for the match (dummy bodies) and send
        // the real players back to the lobby. The player ids are
        // captured here, BEFORE the match fields are cleared below:
        // startLobby() (called at the end of this method) resets
        // farmerId / animalIds to empty, so a listener that asked
        // for them afterwards would get nothing. Passing them with
        // the call means the listener can never read a cleared list.
        // (The listener gets the reason, but not the dummy ids —
        // it tracks its own bodies and removes all of them, and it
        // skips dummy ids when teleporting players back.)
        // The try/catch is there so a world error can never break the
        // state machine: ending the match matters more than cleanup.
        if (matchListener != null) {
            String endedFarmerId = farmerId;
            List<String> endedAnimalIds = List.copyOf(animalIds);
            try {
                matchListener.onMatchEnded(reason, endedFarmerId, endedAnimalIds);
            } catch (RuntimeException error) {
                log.accept("HaywireGame: match-end hook failed (match still ended): " + error);
            }
        }
        testMatch = false;
        dummyIds = List.of();
        // TODO (end screen / points recap): show every player the
        // end screen with a recap of all points earned, plus the
        // small consolation for penned animals
        // (gameConfig.pointsConsolationPenned). Points tracking is a
        // later piece — nothing is tallied yet.
        // (Returning to the lobby is done: the listener above
        // teleports the real players back to the lobby return point
        // — see WorldBridge.onMatchEnded. Players whose return
        // point was never set stay where they are; the lobby queue
        // is simply cleared and the lobby reopens, so they can walk
        // back to the barn themselves.)
        lobby.clear();
        // Reopen the lobby for the next match. startLobby() is
        // allowed from ENDED (see there), resets the match fields
        // again, and opens the lobby for joins — so the pads work
        // for the next match without a server restart.
        startLobby();
    }

    // The lobby countdown finished: assign roles and start the
    // scramble. Private, because only tickOneSecond() may trigger it.
    private void startScramble() {
        // Close the lobby first: from here on, nobody may join —
        // not by pad, not by dummy command. (Bug 4 fix: joins
        // used to keep working mid-match, so a second lobby could
        // queue on top of a running match.)
        lobby.setOpen(false);
        LobbyManager.RoleAssignment assignment = lobby.assignRoles();
        farmerId = assignment.farmerId();
        animalIds = assignment.animalIds();
        testMatch = assignment.isTestMatch();
        dummyIds = assignment.dummyIds();
        state = GameState.SCRAMBLE;
        stageSecondsRemaining = gameConfig.scrambleSeconds;
        log.accept("HaywireGame: scramble started — " + stageSecondsRemaining
                + " seconds. Animals hide; tasks are locked; the farmer is held behind the fence."
                + (testMatch ? " (TEST MATCH — dummies present.)" : ""));
        log.accept("HaywireGame: this match has " + animalIds.size() + " animal(s), "
                + gameConfig.taskStationsForAnimalCount(animalIds.size()) + " task station(s), need "
                + gameConfig.tasksNeededForAnimalCount(animalIds.size()) + " completed to fill the damage meter.");
        if (testMatch) {
            // Dummies get a role, and then they do nothing. There is
            // no real player behind a dummy id, so there is nobody
            // to teleport, no model to change, and no points to give
            // them. Logging each one here is what lets a solo tester
            // check that the teleport step WOULD have happened for
            // them — when the real teleport lands, it must skip
            // dummy ids (isDummy(id)) instead of trying to find a
            // player that does not exist.
            for (String dummyId : dummyIds) {
                String role = dummyId.equals(farmerId) ? "Farmer" : "Chicken";
                log.accept("HaywireGame: test dummy " + dummyId + " was assigned " + role
                        + " — it does nothing in-game (no teleport, no model, no points).");
            }
        }
        // Teleport and role cards are handled by the world side:
        // WorldBridge (registered as the match listener) teleports
        // the real players to their farm spawns and sends each one
        // their role card in chat. It skips dummy ids — there is no
        // real player behind them to teleport. The try/catch is
        // there so a world error can never break the state machine:
        // the scramble still starts, even if a teleport fails.
        if (matchListener != null) {
            try {
                matchListener.onScrambleStarted(farmerId, animalIds, dummyIds);
            } catch (RuntimeException error) {
                log.accept("HaywireGame: teleport hook failed (scramble still started): " + error);
            }
        }
        // TODO (morph): assign the chicken model to each animal for
        // the whole round (not a morph potion). The exact plugin
        // method still needs verification against 0.8.0.
    }

    // The scramble is over: release the farmer and start the match timer.
    // Private, because only tickOneSecond() may trigger it.
    private void startPlaying() {
        state = GameState.PLAYING;
        stageSecondsRemaining = gameConfig.timerMinutes * 60;
        log.accept("HaywireGame: the farmer is released — tasks are unlocked, task glow starts, "
                + "the damage meter appears. Match timer: " + gameConfig.timerMinutes + " minutes.");
        // TODO (damage meter): show the on-screen GUI damage meter
        // to both teams now that PLAYING has started. The meter
        // itself is a later piece.
    }

    // TODO (tasks / damage meter): when an animal finishes a task
    // station (gameConfig.taskHitsToComplete good timed hits), add 1
    // to the damage meter and give them gameConfig.pointsPerTask
    // points, banked immediately. Show the meter to both teams.
    // Task stations needed scales with lobby size: 3-4 animals need
    // 3 completed, 5-6 need 4, 7-8 need 5 (see
    // GameConfig.taskStationsForAnimalCount() /
    // tasksNeededForAnimalCount()). A completed station cannot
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

    // TODO (winning / losing): animals win if OVER half escape
    // (gameConfig.escapesNeededToWin(animalCount)). The game ends
    // only when no free-roaming animals are left, or the timer
    // (gameConfig.timerMinutes, 10) runs out. Escaped animals
    // spectate the rest (left-click / right-click to cycle).
    // The end screen shows a recap of all points earned, plus a
    // small consolation (gameConfig.pointsConsolationPenned) for
    // penned animals.

    // TODO (points): bank points as they are earned — per task
    // (gameConfig.pointsPerTask), per escape
    // (gameConfig.pointsPerEscape), per pen for the farmer
    // (gameConfig.pointsPerPen). V1 only tracks and saves them;
    // there is no cosmetics shop yet. Dummies must NEVER earn
    // points: any points code must skip ids where isDummy(id) is
    // true, and test matches must not write points at all.

    // LOBBY PADS — physical input, handled by the world side:
    // WorldBridge.pollPads() (called once a second by the tick)
    // checks every online player against the two pad circles in
    // GameConfig and calls lobby.join(playerId, RolePreference)
    // when they step on a pad, lobby.leave(playerId) when they
    // step off. The pad maths itself (PadZone.contains) is pure
    // Java and tested in the harness. Marker-based pads (placing
    // a physical marker item to set a pad, instead of typing
    // coordinates) are the next integration after this piece.
}
