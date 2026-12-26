package com.shatterpointstudio.haywire.game;

import com.shatterpointstudio.haywire.config.AnimalConfig;
import com.shatterpointstudio.haywire.config.ChickenConfig;
import com.shatterpointstudio.haywire.config.FarmerConfig;
import com.shatterpointstudio.haywire.config.GameConfig;

import java.util.List;
import java.util.Random;
import java.util.Set;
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
    private final AnimalConfig chickenConfig;
    // Every animal's config by type id (chicken entry IS
    // chickenConfig). Missing entries fall back to defaults.
    private final java.util.Map<String, AnimalConfig> animalConfigs;
    // This match's animal types: animal id -> type id.
    private java.util.Map<String, String> animalTypes = java.util.Map.of();
    private final FarmerConfig farmerConfig;

    // The lobby queue and countdown. Created here (not passed in),
    // because a game owns exactly one lobby.
    private final LobbyManager lobby;

    // The task stations and the damage meter for this match.
    // Created here (not passed in), because a game owns exactly
    // one set of stations. See TaskManager for the rules.
    private final TaskManager taskManager;

    // The pens: who is free, carried, or penned, and the
    // struggle / rescue rules. Created here, like the task
    // manager, because a game owns exactly one coop. See
    // PenManager for the rules.
    private final PenManager penManager;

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

    // The live match session (see MatchSession), or null in the
    // lobby. Generation guards every async/delayed callback.
    private MatchSession session = null;
    private long nextGeneration = 1;
    private List<LobbyManager.LobbyEntry> pendingEntries = List.of();
    private int consecutiveSpawnFailures = 0;
    private int preparingSeconds = 0;

    // End screen recap state (Alayna, 2026-12-16).
    private boolean endScreenAnimalsWon = false;
    private String endScreenReason = "";
    private int endScreenElapsedSeconds = 0;
    private final java.util.Set<String> endScreenSkipped = new java.util.HashSet<>();

    public synchronized MatchSession getSession() { return session; }
    public synchronized int getConsecutiveSpawnFailures() { return consecutiveSpawnFailures; }

    // An optional listener for match moments (teleport, dummy
    // bodies). See MatchListener: the Hytale side (WorldBridge)
    // registers itself here, and this class calls it when the
    // scramble starts and when the match ends. Null means nobody
    // is listening — the match still runs, it just does not
    // teleport anyone. Set once by HaywirePlugin.setup().
    // Volatile, not just synchronized: the lobby's countdown
    // listener reads this field from the lobby's lock (a join can
    // fire a countdown event from the pad-poll thread), not from
    // this class's lock — so the field must be safely visible
    // across threads on its own. (setMatchListener is still
    // synchronized, for the same reason as everything else here.)
    private volatile MatchListener matchListener = null;

    // Register (or clear, with null) the match listener. Called by
    // HaywirePlugin.setup() after the game is created.
    public synchronized void setMatchListener(MatchListener listener) {
        this.matchListener = listener;
    }

    // ---- CONCURRENT MATCHES (MatchRegistry) ----
    // One HaywireGame is the permanent LOBBY game: it owns the
    // shared queue and never leaves LOBBY. Every running match
    // gets its OWN HaywireGame (a "match context"), created when
    // the lobby countdown finishes and thrown away when the match
    // ends. The two hooks below are how the registry plugs in
    // without this class importing any world/registry code:
    //
    // LaunchHandler — set on the LOBBY game only. When its
    // countdown finishes (tick or skip), launchMatch() runs
    // INSTEAD of this game turning itself into the match: the
    // registry assigns roles from the shared queue, builds a
    // fresh match game + bridge + dummy spawner, and the queue
    // reopens immediately for the next match.
    public interface LaunchHandler {
        void launchMatch();
    }

    // LifecycleHandler — set on each MATCH game only. The
    // registry hears about the moments where ownership changes:
    // the farm copy is ready (forget lobby pads/dummy bodies),
    // preparation failed (requeue-or-unqueue the cohort into the
    // SHARED queue, free the slot), and the match finished
    // (free the slot and the players). A match game never touches
    // the shared queue itself.
    public interface LifecycleHandler {
        default void onInstanceReady(HaywireGame game) { }
        default void onPrepareFailed(HaywireGame game,
                                     List<LobbyManager.LobbyEntry> pendingEntries,
                                     boolean requeued, String reason,
                                     List<String> realPlayerIds) { }
        default void onMatchFinished(HaywireGame game) { }
    }

    private volatile LaunchHandler launchHandler = null;
    private volatile LifecycleHandler lifecycleHandler = null;

    // True for a per-match game created by MatchRegistry. Such a
    // game has no lobby of its own (its private LobbyManager is
    // never opened), never reopens a lobby when it ends, and
    // reports its ending through the lifecycle handler instead.
    private volatile boolean matchContext = false;

    public void setLaunchHandler(LaunchHandler handler) {
        this.launchHandler = handler;
    }

    public void setLifecycleHandler(LifecycleHandler handler) {
        this.lifecycleHandler = handler;
    }

    public void markAsMatchContext() {
        this.matchContext = true;
    }

    public boolean isMatchContext() {
        return matchContext;
    }

    // Seed the consecutive-spawn-failure count. The registry owns
    // the running total across match contexts (first failure
    // requeues, second unqueues — MatchSession policy), so each
    // fresh match game starts from the registry's number instead
    // of forgetting a failure just because it is a new object.
    public synchronized void setConsecutiveSpawnFailures(int failures) {
        this.consecutiveSpawnFailures = Math.max(0, failures);
    }

    // The cohort waiting on farm-copy preparation (empty outside
    // PREPARING). The registry reads it for ownership/status.
    public synchronized List<LobbyManager.LobbyEntry> getPendingEntries() {
        return List.copyOf(pendingEntries);
    }

    // Seconds left in the current stage's timer. Only meaningful in
    // SCRAMBLE (the 15-second head start) and PLAYING (the match
    // timer). Set when the stage starts, counted down by tickOneSecond().
    private int stageSecondsRemaining = 0;

    // Is the scramble's big on-screen countdown showing right
    // now? Tracked so the hide event fires exactly once per
    // showing (release, skip, or match end during scramble),
    // and never for a scramble that never entered its display
    // window.
    private boolean scrambleCountdownShowing = false;

    // Creates a new match. Nothing has started yet — the constructor
    // only remembers the settings and creates the lobby. Opening the
    // lobby is startLobby()'s job.
    public HaywireGame(GameConfig gameConfig, AnimalConfig chickenConfig, FarmerConfig farmerConfig,
                       Random random, Consumer<String> log) {
        this(gameConfig, chickenConfig, farmerConfig, random, log, null);
    }

    public HaywireGame(GameConfig gameConfig, AnimalConfig chickenConfig, FarmerConfig farmerConfig,
                       Random random, Consumer<String> log,
                       java.util.Map<String, AnimalConfig> animalConfigs) {
        this.gameConfig = gameConfig;
        this.chickenConfig = chickenConfig;
        this.animalConfigs = new java.util.HashMap<>();
        if (animalConfigs != null) {
            this.animalConfigs.putAll(animalConfigs);
        }
        if (chickenConfig != null) {
            this.animalConfigs.put(AnimalType.CHICKEN.id(), chickenConfig);
        }
        this.farmerConfig = farmerConfig;
        this.log = log;
        this.lobby = new LobbyManager(gameConfig, random, log);
        this.taskManager = new TaskManager(gameConfig, log);
        this.penManager = new PenManager(gameConfig, log);
        // The lobby tells the world side about its countdown
        // moments (started / 10 seconds left / finished /
        // cancelled) through this listener. It is registered here,
        // in the constructor, so it is in place before the lobby
        // ever opens — a countdown that starts in the first second
        // of the server must not miss its STARTED message because
        // the listener was not wired up yet. The closure reads the
        // matchListener field when an event arrives (not when the
        // listener is registered), because HaywirePlugin registers
        // the real listener later, in setup(). If nobody is
        // listening yet, the moment is just logged by the lobby.
        // A listener error must never break the lobby: it is
        // caught and logged, and the countdown carries on.
        this.lobby.setCountdownListener(event -> {
            MatchListener listener = matchListener;
            if (listener != null) {
                try {
                    listener.onLobbyCountdown(event);
                } catch (RuntimeException error) {
                    log.accept("HaywireGame: lobby-countdown hook failed (countdown still running): " + error);
                }
            }
        });
    }

    // Convenience constructor for production use: a normal Random.
    public HaywireGame(GameConfig gameConfig, AnimalConfig chickenConfig, FarmerConfig farmerConfig,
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

    // The task stations and damage meter for this match. The world
    // side (WorldBridge) reads the stations to check positions and
    // calls pressTask() below when an animal presses. The task
    // manager is pure logic, so tests can drive it directly too.
    public TaskManager getTaskManager() {
        return taskManager;
    }

    // The pens for this match: who is free, carried, or penned.
    // The world side reads this to move carried bodies with the
    // farmer, to check pen arrivals, and to run rescue holds.
    public PenManager getPenManager() {
        return penManager;
    }

    // Points one player has banked this match (0 if none). The
    // end-screen recap (a later piece) will read the whole tally.
    public synchronized int pointsFor(String playerId) {
        return taskManager.pointsFor(playerId);
    }

    public synchronized boolean isEndScreenAnimalsWon() { return endScreenAnimalsWon; }
    public synchronized int getEndScreenElapsedSeconds() { return endScreenElapsedSeconds; }
    public synchronized boolean isEndScreenSkipAvailable() {
        return state == GameState.END_SCREEN
                && endScreenElapsedSeconds >= gameConfig.endScreenSkipAfterSeconds;
    }
    public synchronized java.util.List<PointsLedger.Breakdown> rankedPoints() {
        java.util.List<String> roster = new java.util.ArrayList<>();
        if (farmerId != null) roster.add(farmerId);
        roster.addAll(animalIds);
        return taskManager.pointsLedger().ranked(roster);
    }

    public GameConfig getGameConfig() {
        return gameConfig;
    }

    public AnimalConfig getChickenConfig() {
        return chickenConfig;
    }

    // One animal type's config (defaults when not loaded).
    public AnimalConfig animalConfig(String typeId) {
        AnimalType type = AnimalType.byIdOrDefault(typeId);
        AnimalConfig config = animalConfigs.get(type.id());
        return config != null ? config : AnimalConfig.defaultsFor(type);
    }

    public java.util.Map<String, AnimalConfig> animalConfigs() {
        return java.util.Map.copyOf(animalConfigs);
    }

    // This animal's type in the current match (chicken default).
    public synchronized AnimalType animalTypeOf(String animalId) {
        return AnimalType.byIdOrDefault(animalTypes.get(animalId));
    }

    public synchronized java.util.Map<String, String> animalTypes() {
        return java.util.Map.copyOf(animalTypes);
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
        if (matchContext) {
            // A per-match game must never open a lobby: the one
            // shared queue lives on the permanent lobby game.
            log.accept("HaywireGame: match-context game refused to open a lobby.");
            return;
        }
        if (state != GameState.LOBBY && state != GameState.ENDED) {
            log.accept("HaywireGame: cannot open the lobby while the match is in " + state + ".");
            return;
        }
        state = GameState.LOBBY;
        session = null;
        pendingEntries = List.of();
        preparingSeconds = 0;
        farmerId = null;
        animalIds = List.of();
        testMatch = false;
        dummyIds = List.of();
        stageSecondsRemaining = 0;
        endScreenElapsedSeconds = 0;
        endScreenSkipped.clear();
        lobby.setOpen(true);
        // A new lobby means the last match is fully over: forget
        // its stations. The POINTS stay, though: the end screen
        // (a later piece) reads them after the match ends, and
        // the next match's activate() clears them when it starts.
        // (resetAll() would wipe them here, in the same call
        // chain as endMatch — the tally would never survive long
        // enough to be shown. That was a real bug, caught by the
        // test harness: points must live until the next match.)
        taskManager.reset();
        penManager.reset();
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
                if (matchContext) {
                    // Match games never rest in LOBBY (a failed
                    // preparation ends them); nothing to tick.
                    break;
                }
                LobbyManager.TickResult result = lobby.tickOneSecond();
                if (result == LobbyManager.TickResult.COUNTDOWN_FINISHED) {
                    if (launchHandler != null) {
                        launchHandler.launchMatch();
                    } else {
                        beginPreparing();
                    }
                }
            }
            case PREPARING -> {
                preparingSeconds++;
                if (preparingSeconds > 60 && session != null) {
                    prepareFailed(session.generation(),
                            "spawning the farm copy timed out after 60 seconds");
                }
            }
            case SCRAMBLE -> {
                stageSecondsRemaining--;
                if (stageSecondsRemaining <= 0) {
                    startPlaying();
                } else {
                    // Each second inside the display window
                    // updates the big number (entering the
                    // window mid-scramble included, when the
                    // window is shorter than the scramble).
                    emitScrambleCountdown();
                }
            }
            case PLAYING -> {
                stageSecondsRemaining--;
                if (stageSecondsRemaining <= 0) {
                    log.accept("HaywireGame: time is up — the 10-minute timer ran out.");
                    endMatch("timer ended — " + winnerText());
                } else {
                    // Tasks run while PLAYING: advance every worked
                    // station's skill-check cycle, and hand any
                    // events (a window opening) to the world side
                    // so it can prompt the animals. A listener
                    // error must never break the tick — the match
                    // timer matters more than a prompt.
                    List<TaskEvent> events = taskManager.tick();
                    if (!events.isEmpty() && matchListener != null) {
                        try {
                            matchListener.onTaskEvents(events);
                        } catch (RuntimeException error) {
                            log.accept("HaywireGame: task-event hook failed (match still running): " + error);
                        }
                    }
                    // Struggle windows run on the same clock: a
                    // carried animal's window opens and closes
                    // here, and the world side prompts them.
                    List<PenManager.PenEvent> penEvents = penManager.tick();
                    emitPenEvents(penEvents);
                }
            }
            case END_SCREEN -> {
                endScreenElapsedSeconds++;
                stageSecondsRemaining--;
                if (stageSecondsRemaining <= 0) {
                    finishEndScreen();
                } else if (matchListener != null) {
                    try {
                        matchListener.onEndScreenTick(stageSecondsRemaining,
                                isEndScreenSkipAvailable());
                    } catch (RuntimeException error) {
                        log.accept("HaywireGame: end-screen tick hook failed: " + error);
                    }
                }
            }
            case ENDED -> {
                // Nothing to do. The match is over.
            }
        }
    }

    // What /haywireskip did (or did not do). The command shows
    // the matching message in chat, so the operator knows exactly
    // which stage was skipped — or that there was nothing to skip.
    public enum SkipResult {
        // The lobby countdown was running; it was finished early
        // and the match started (scramble).
        SKIPPED_COUNTDOWN,
        // The scramble was running; the farmer was released and
        // the match timer started.
        SKIPPED_SCRAMBLE,
        // The match timer was running; the match ended.
        SKIPPED_TIMER,
        SKIPPED_END_SCREEN,
        // Nothing was running to skip: no countdown in the lobby,
        // and no match in progress.
        NOTHING_TO_SKIP
    }

    // Skip the timed stage that is running right now — the test
    // command /haywireskip (operator only, test only). This is
    // how Alayna tests the end of a match without waiting out the
    // full 10-minute timer, or the start of a match without
    // waiting out the 60-second countdown. It reuses the exact
    // transitions the tick would have made on its own — finishing
    // the countdown (which fires the FINISHED chat message),
    // releasing the farmer, or ending the match — so skipping can
    // never put the match in a state the tick could not have
    // reached. Every skip is logged, with (TEST) in the line, so
    // a skipped match is never mistaken for a natural one in the
    // log. Skipping is NOT a gameplay feature: it is operator-only
    // (the command enforces that), and it only ever skips the
    // CURRENT stage — there is no way to set an arbitrary timer.
    public synchronized SkipResult skipCurrentStage() {
        switch (state) {
            case LOBBY -> {
                if (matchContext || !lobby.isCountdownRunning()) {
                    return SkipResult.NOTHING_TO_SKIP;
                }
                // finishCountdownNow() fires the FINISHED event
                // (the "match starting!" chat message) while the
                // players are still queued, then startScramble()
                // assigns roles and clears the queue — the same
                // order as a natural countdown finish. It refuses
                // (false) while the countdown is HELD by the
                // concurrent-match gate: skipping must never
                // launch over the cap.
                if (!lobby.finishCountdownNow()) {
                    log.accept("HaywireGame: skip refused — the countdown is held "
                            + "waiting for a free farm slot.");
                    return SkipResult.NOTHING_TO_SKIP;
                }
                log.accept("HaywireGame: lobby countdown skipped by operator (TEST) — preparing the farm copy.");
                if (launchHandler != null) {
                    launchHandler.launchMatch();
                } else {
                    beginPreparing();
                }
                return SkipResult.SKIPPED_COUNTDOWN;
            }
            case PREPARING -> {
                log.accept("HaywireGame: skip ignored — the farm copy is still spawning.");
                return SkipResult.NOTHING_TO_SKIP;
            }
            case SCRAMBLE -> {
                log.accept("HaywireGame: scramble skipped by operator (TEST) — releasing the farmer.");
                startPlaying();
                return SkipResult.SKIPPED_SCRAMBLE;
            }
            case PLAYING -> {
                log.accept("HaywireGame: match timer skipped by operator (TEST) — ending the match.");
                endMatch("skipped by operator (test)");
                return SkipResult.SKIPPED_TIMER;
            }
            case END_SCREEN -> {
                log.accept("HaywireGame: end screen skipped by operator (TEST) — returning everyone.");
                finishEndScreen();
                return SkipResult.SKIPPED_END_SCREEN;
            }
            default -> {
                // ENDED is only ever momentary (endMatch reopens
                // the lobby immediately), so this is unreachable
                // in practice — but returning NOTHING is safer
                // than throwing if the state machine ever rests
                // here.
                return SkipResult.NOTHING_TO_SKIP;
            }
        }
    }

    // Are tasks locked right now? Yes in every stage except PLAYING.
    // pressTask() asks this before letting an animal press — tasks
    // are locked during the scramble, and task glow does not start
    // until the farmer is released (PLAYING).
    public synchronized boolean areTasksLocked() {
        return state != GameState.PLAYING;
    }

    // Has the farmer been released to chase yet? Only in PLAYING.
    // During SCRAMBLE the farmer is held behind the fence.
    public synchronized boolean isFarmerReleased() {
        return state == GameState.PLAYING;
    }

    // An animal pressed the skill-check (interact, or the
    // /haywirepress test command — see WorldBridge). This is the
    // ONE gate for presses: it checks the match state, the role
    // and the dummy rule, and only then lets TaskManager judge
    // the press against the station's window. Every other caller
    // must come through here — a press that skips these checks
    // could let the farmer do tasks, or a dummy earn points.
    // Returns what happened (see TaskManager.PressResult). A press
    // that is refused here never reaches the TaskManager, so it
    // can never change a station, the meter or the points.
    public synchronized TaskManager.PressResult pressTask(String playerId) {
        if (playerId == null) {
            return new TaskManager.PressResult(TaskManager.PressOutcome.NOT_IN_MATCH, -1, "",
                    0, gameConfig.taskHitsToComplete, 0,
                    taskManager.completedCount(), taskManager.neededCount());
        }
        if (isDummy(playerId)) {
            // Dummies do nothing in-game and earn no points — ever.
            log.accept("HaywireGame: dummy " + playerId + " cannot press a task.");
            return new TaskManager.PressResult(TaskManager.PressOutcome.DUMMY, -1, "",
                    0, gameConfig.taskHitsToComplete, 0,
                    taskManager.completedCount(), taskManager.neededCount());
        }
        if (playerId.equals(farmerId)) {
            // Only animals do tasks. The farmer cannot fill the
            // meter for the animals (or for themself).
            log.accept("HaywireGame: the farmer cannot do tasks.");
            return new TaskManager.PressResult(TaskManager.PressOutcome.FARMER, -1, "",
                    0, gameConfig.taskHitsToComplete, 0,
                    taskManager.completedCount(), taskManager.neededCount());
        }
        if (!animalIds.contains(playerId)) {
            // Not an animal in this match (a spectator, or someone
            // who joined after roles were assigned).
            return new TaskManager.PressResult(TaskManager.PressOutcome.NOT_IN_MATCH, -1, "",
                    0, gameConfig.taskHitsToComplete, 0,
                    taskManager.completedCount(), taskManager.neededCount());
        }
        if (state != GameState.PLAYING) {
            // Tasks are locked: in LOBBY, in SCRAMBLE, after the
            // match ends. The press is ignored, with no penalty.
            // This check comes AFTER the dummy/farmer/not-in-match
            // checks on purpose (Alayna's live test, 2026-12-11):
            // F is also the vanilla interact key, so a player who
            // is not an animal in this match pressing F on a door
            // must never be told "tasks are locked" — they are
            // simply not in the match. WorldBridge additionally
            // stays silent unless the press is near a station.
            log.accept("HaywireGame: " + playerId + " pressed, but tasks are locked (state " + state + ").");
            return new TaskManager.PressResult(TaskManager.PressOutcome.NOT_PLAYING, -1, "",
                    0, gameConfig.taskHitsToComplete, 0,
                    taskManager.completedCount(), taskManager.neededCount());
        }
        if (penManager.isPenned(playerId) || penManager.isEscaped(playerId)) {
            return new TaskManager.PressResult(TaskManager.PressOutcome.PENNED, -1, "",
                    0, gameConfig.taskHitsToComplete, 0,
                    taskManager.completedCount(), taskManager.neededCount());
        }
        if (penManager.isCarried(playerId)) {
            // A carried animal's F press is a struggle press, not
            // a task press — WorldBridge routes it before it ever
            // gets here, but refuse it here too, so no path can
            // turn a struggle into a task hit by mistake.
            return new TaskManager.PressResult(TaskManager.PressOutcome.NOT_AT_STATION, -1, "",
                    0, gameConfig.taskHitsToComplete, 0,
                    taskManager.completedCount(), taskManager.neededCount());
        }
        return taskManager.press(playerId);
    }

    // An animal right-clicked a station sign to START working
    // it (DbD-style, Alayna 2026-12-11). Same one-gate rule as
    // pressTask: state, role and dummy checks live here, the
    // station rules live in TaskManager.
    public synchronized TaskManager.StartResult startTaskWork(String playerId, int stationIndex) {
        TaskManager.StationView view = taskManager.stationByIndex(stationIndex);
        String name = view == null ? "" : view.name();
        int hits = view == null ? 0 : view.hits();
        if (playerId == null) {
            return new TaskManager.StartResult(TaskManager.StartOutcome.NOT_IN_MATCH,
                    stationIndex, name, hits, gameConfig.taskHitsToComplete, 0);
        }
        if (isDummy(playerId)) {
            return new TaskManager.StartResult(TaskManager.StartOutcome.DUMMY,
                    stationIndex, name, hits, gameConfig.taskHitsToComplete, 0);
        }
        if (playerId.equals(farmerId)) {
            return new TaskManager.StartResult(TaskManager.StartOutcome.FARMER,
                    stationIndex, name, hits, gameConfig.taskHitsToComplete, 0);
        }
        if (!animalIds.contains(playerId)) {
            return new TaskManager.StartResult(TaskManager.StartOutcome.NOT_IN_MATCH,
                    stationIndex, name, hits, gameConfig.taskHitsToComplete, 0);
        }
        if (state != GameState.PLAYING) {
            return new TaskManager.StartResult(TaskManager.StartOutcome.NOT_PLAYING,
                    stationIndex, name, hits, gameConfig.taskHitsToComplete, 0);
        }
        if (penManager.isPenned(playerId) || penManager.isEscaped(playerId)) {
            return new TaskManager.StartResult(TaskManager.StartOutcome.PENNED,
                    stationIndex, name, hits, gameConfig.taskHitsToComplete, 0);
        }
        if (penManager.isCarried(playerId)) {
            return new TaskManager.StartResult(TaskManager.StartOutcome.CARRIED,
                    stationIndex, name, hits, gameConfig.taskHitsToComplete, 0);
        }
        return taskManager.startWork(playerId, stationIndex);
    }

    // The farmer right-clicked a station to mess it up while
    // nobody is working it (Alayna, 2026-12-11). One gate,
    // like everything else.
    public synchronized TaskManager.RegressResult regressTask(String playerId, int stationIndex) {
        TaskManager.StationView view = taskManager.stationByIndex(stationIndex);
        String name = view == null ? "" : view.name();
        int hits = view == null ? 0 : view.hits();
        if (playerId == null || !animalIds.contains(playerId) && !playerId.equals(farmerId)) {
            return new TaskManager.RegressResult(TaskManager.RegressOutcome.NOT_IN_MATCH,
                    stationIndex, name, hits, hits, gameConfig.taskHitsToComplete, 0);
        }
        if (isDummy(playerId)) {
            return new TaskManager.RegressResult(TaskManager.RegressOutcome.DUMMY,
                    stationIndex, name, hits, hits, gameConfig.taskHitsToComplete, 0);
        }
        if (!playerId.equals(farmerId)) {
            return new TaskManager.RegressResult(TaskManager.RegressOutcome.NOT_FARMER,
                    stationIndex, name, hits, hits, gameConfig.taskHitsToComplete, 0);
        }
        if (state != GameState.PLAYING) {
            return new TaskManager.RegressResult(TaskManager.RegressOutcome.NOT_PLAYING,
                    stationIndex, name, hits, hits, gameConfig.taskHitsToComplete, 0);
        }
        TaskManager.RegressResult result = taskManager.regress(stationIndex);
        if (result.outcome() == TaskManager.RegressOutcome.REGRESSED) {
            log.accept("Haywire tasks: the farmer messed up station " + stationIndex
                    + " \"" + result.stationName() + "\" (" + result.hitsBefore()
                    + " -> " + result.hitsAfter() + " hits).");
        }
        return result;
    }

    // Stop working whatever station this player was on (walked
    // away, grabbed, penned). Progress stays. Returns slot/-1.
    public synchronized int stopTaskWork(String playerId) {
        return taskManager.stopWork(playerId);
    }

    // PENS / GRAB / CARRY / STRUGGLE / RESCUE — the farmer's half
    // of the game (see PenManager for the rules). Every method
    // below is the ONE gate for its action: it checks the match
    // state, the roles and the dummy rule, and only then lets
    // PenManager judge it. WorldBridge and HaywireGrabSystem call
    // these — never PenManager directly — so the checks can never
    // be skipped by a new caller.

    // Hand pen events to the world side (chat, effects, dummy
    // bodies). Empty lists are never sent. A listener error must
    // never break the game: it is caught and logged, and the
    // match carries on.
    private void emitPenEvents(List<PenManager.PenEvent> events) {
        if (events == null || events.isEmpty() || matchListener == null) {
            return;
        }
        try {
            matchListener.onPenEvents(events);
        } catch (RuntimeException error) {
            log.accept("HaywireGame: pen-event hook failed (match still running): " + error);
        }
    }

    // The farmer picked an animal up — left-click (through the
    // damage pipeline, see HaywireGrabSystem) or F near one (see
    // WorldBridge). Returns true when the grab landed. A dummy
    // animal can be grabbed (that is how Alayna tests pens alone);
    // a dummy farmer never grabs (WorldBridge never asks for one).
    public synchronized boolean grabAnimal(String farmerId, String animalId) {
        if (state != GameState.PLAYING) {
            return false;
        }
        if (farmerId == null || !farmerId.equals(this.farmerId) || isDummy(farmerId)) {
            return false;
        }
        PenManager.GrabResult result = penManager.grab(farmerId, animalId);
        if (result.outcome() != PenManager.GrabOutcome.OK) {
            return false;
        }
        taskManager.stopWork(animalId);
        log.accept("Haywire pens: the farmer grabbed " + animalId + ".");
        emitPenEvents(List.of(new PenManager.PenEvent(PenManager.PenEventKind.GRABBED,
                animalId, farmerId, List.of(), 0, penManager.struggleNeededFor(animalId),
                penManager.pennedCount(), penManager.animalCount())));
        return true;
    }

    // The farmer set the carried animal down (F again). Returns
    // true when something was actually dropped.
    public synchronized boolean dropCarried(String farmerId) {
        if (state != GameState.PLAYING) {
            return false;
        }
        if (farmerId == null || !farmerId.equals(this.farmerId)) {
            return false;
        }
        String dropped = penManager.drop(farmerId);
        if (dropped == null) {
            return false;
        }
        log.accept("Haywire pens: the farmer set " + dropped + " down.");
        emitPenEvents(List.of(new PenManager.PenEvent(PenManager.PenEventKind.DROPPED,
                dropped, farmerId, List.of(), 0, gameConfig.struggleHitsToBreakFree,
                penManager.pennedCount(), penManager.animalCount())));
        return true;
    }

    // The farmer walked a carried animal into the coop: pen them.
    // The farmer banks PointsPerPen immediately (real farmer
    // only — a dummy farmer never carries, so this cannot bank
    // points for a dummy). If that was the last free animal, the
    // farmer wins on the spot and the match ends.
    public synchronized boolean penCarried(String farmerId) {
        String carried = penManager.carriedAnimalId();
        return penCarriedAt(farmerId,
                carried == null ? null : animalTypeOf(carried).id())
                == PenManager.PenOutcome.PENNED;
    }

    // The farmer walked into the pen of type penTypeId carrying
    // someone. Only that animal type pens there; a wrong pen
    // leaves the animal carried (WRONG_PEN) and the world side
    // tells the farmer which pen it needs.
    public synchronized PenManager.PenOutcome penCarriedAt(
            String farmerId, String penTypeId) {
        if (state != GameState.PLAYING) {
            return PenManager.PenOutcome.NOT_CARRYING;
        }
        if (farmerId == null || !farmerId.equals(this.farmerId)) {
            return PenManager.PenOutcome.NOT_CARRYING;
        }
        PenManager.PenAttempt attempt = penManager.penAttempt(farmerId, penTypeId);
        if (attempt.outcome() != PenManager.PenOutcome.PENNED) {
            return attempt.outcome();
        }
        String penned = attempt.animalId();
        taskManager.stopWork(penned);
        if (!isDummy(farmerId)) {
            taskManager.bankPoints(farmerId, PointsLedger.Category.PEN, gameConfig.pointsPerPen);
        }
        log.accept("Haywire pens: " + penned + " was penned by the farmer (+"
                + gameConfig.pointsPerPen + " points). " + penManager.pennedCount() + "/"
                + penManager.animalCount() + " animals penned.");
        emitPenEvents(List.of(new PenManager.PenEvent(PenManager.PenEventKind.PENNED,
                penned, farmerId, List.of(), 0, penManager.struggleNeededFor(penned),
                penManager.pennedCount(), penManager.animalCount(),
                animalTypeOf(penned).id())));
        checkNoFreeAnimalsEnd();
        return PenManager.PenOutcome.PENNED;
    }

    // A carried animal pressed the struggle skill-check (F). The
    // result goes to the world side as pen events, so the animal
    // gets their prompt and chat. Breaking free happens here, in
    // the result — the animal is FREE again on the spot.
    public synchronized boolean strugglePress(String playerId) {
        if (state != GameState.PLAYING) {
            return false;
        }
        PenManager.StruggleResult result = penManager.strugglePress(playerId);
        switch (result.outcome()) {
            case HIT -> emitPenEvents(List.of(new PenManager.PenEvent(
                    PenManager.PenEventKind.STRUGGLE_HIT, playerId, farmerId, List.of(),
                    result.hits(), result.hitsNeeded(), penManager.pennedCount(), penManager.animalCount())));
            case BROKE_FREE -> {
                log.accept("Haywire pens: " + playerId + " broke free from the farmer!");
                emitPenEvents(List.of(new PenManager.PenEvent(
                        PenManager.PenEventKind.BROKE_FREE, playerId, farmerId, List.of(),
                        result.hits(), result.hitsNeeded(), penManager.pennedCount(), penManager.animalCount())));
            }
            case MISS -> emitPenEvents(List.of(new PenManager.PenEvent(
                    PenManager.PenEventKind.STRUGGLE_MISS, playerId, farmerId, List.of(),
                    0, result.hitsNeeded(), penManager.pennedCount(), penManager.animalCount())));
            case NOT_CARRIED -> {
                return false;
            }
        }
        return result.outcome() != PenManager.StruggleOutcome.NOT_CARRIED;
    }

    // One second of rescue-hold, from the world side's pen poll:
    // the free animals holding F inside the coop's circle right
    // now. When the hold finishes, every penned animal is freed.
    public synchronized void rescueTick(Set<String> holders) {
        // Old shape: same holders at every pen. WorldBridge uses
        // the per-pen shape below.
        java.util.Map<String, Set<String>> byType = new java.util.HashMap<>();
        for (AnimalType type : AnimalType.ALL) {
            byType.put(type.id(), holders);
        }
        rescueTickByPen(byType);
    }

    // One second of rescue holds, per pen: holdersByType maps a
    // pen's animal type to the free animals holding F at THAT
    // gate. Rescuers bank points only for the pen they opened.
    public synchronized void rescueTickByPen(
            java.util.Map<String, Set<String>> holdersByType) {
        if (state != GameState.PLAYING) {
            return;
        }
        java.util.Map<String, Set<String>> real = new java.util.HashMap<>();
        if (holdersByType != null) {
            holdersByType.forEach((typeId, holders) -> {
                java.util.Set<String> free = new java.util.HashSet<>();
                if (holders != null) {
                    for (String holderId : holders) {
                        if (holderId != null && animalIds.contains(holderId)
                                && !isDummy(holderId)
                                && penManager.stateOf(holderId)
                                        == PenManager.AnimalState.FREE) {
                            free.add(holderId);
                        }
                    }
                }
                real.put(typeId, free);
            });
        }
        List<PenManager.PenEvent> events = penManager.tickRescueByPen(real);
        for (PenManager.PenEvent event : events) {
            if (event.kind() == PenManager.PenEventKind.RESCUED) {
                Set<String> rescuers = real.getOrDefault(
                        event.animalType(), Set.of());
                for (String rescuerId : rescuers) {
                    taskManager.bankPoints(rescuerId, PointsLedger.Category.RESCUE,
                            gameConfig.pointsPerRescue);
                }
                log.accept("Haywire pens: rescuer(s) " + rescuers + " banked +"
                        + gameConfig.pointsPerRescue + " rescue points each.");
            }
        }
        emitPenEvents(events);
    }

    // Exit gates: one second of opening holds (world poll).
    public synchronized void exitTick(java.util.Map<String,Integer> holders) {
        if (state != GameState.PLAYING || !taskManager.isMeterFull() || penManager.exitBlocked()) {
            penManager.tickExit(java.util.Map.of());
            return;
        }
        java.util.Map<String,Integer> real = new java.util.HashMap<>();
        if (holders != null) holders.forEach((id,slot)->{
            if (!isDummy(id) && animalIds.contains(id)) real.put(id,slot);
        });
        emitPenEvents(penManager.tickExit(real));
    }
    public synchronized boolean isExitBlocked() { return penManager.exitBlocked(); }
    public synchronized boolean isMeterFull() { return taskManager.isMeterFull(); }
    // Crossing past open gate. Banks escape + bonus points.
    public synchronized boolean escapeAnimal(String animalId, int slot) {
        if (state != GameState.PLAYING || penManager.exitBlocked()) return false;
        int escapedBefore = penManager.escapedCount();
        PenManager.PenEvent event = penManager.escape(animalId, slot);
        if (event == null) return false;
        taskManager.stopWork(animalId);
        if (!isDummy(animalId)) {
            int points = gameConfig.pointsPerEscape;
            taskManager.bankPoints(animalId, PointsLedger.Category.ESCAPE, points);
            if (escapedBefore >= gameConfig.escapesNeededToWin(penManager.animalCount())) {
                points += gameConfig.pointsEscapeBonusBeyondThreshold;
                taskManager.bankPoints(animalId, PointsLedger.Category.ESCAPE_BONUS,
                        gameConfig.pointsEscapeBonusBeyondThreshold);
            }
            log.accept("Haywire exit: " + animalId + " banked +" + points + " escape points.");
        }
        emitPenEvents(java.util.List.of(event));
        checkNoFreeAnimalsEnd();
        return true;
    }
    // TEST ONLY — escape one FREE dummy animal (solo
    // animals-win testing: dummies never walk out alone).
    // Returns a chat-ready result naming exactly what
    // happened. Live bug 2026-12-16: this called
    // penManager.escape(dummy, 1), which refuses when gate
    // 1 is closed — Alayna had opened gate 2, so it failed
    // twice with a misleading "no free dummy" message even
    // though both dummy animals were FREE. escapeForTest
    // bypasses the gate-open check (test only); refusal
    // now lists every dummy animal's state, like testpen.
    public synchronized String testEscapeDummy() {
        if (state != GameState.PLAYING) {
            return "Haywire: testescape needs a match in PLAYING (now " + state
                    + ") — start a match, /haywireskip past the scramble, then retry.";
        }
        StringBuilder states = new StringBuilder();
        for (String animalId : animalIds) {
            if (!isDummy(animalId)) continue;
            PenManager.AnimalState animalState = penManager.stateOf(animalId);
            if (states.length() > 0) states.append(", ");
            states.append(animalId).append("=").append(animalState);
            if (animalState == PenManager.AnimalState.FREE) {
                PenManager.PenEvent event = penManager.escapeForTest(animalId);
                if (event == null) continue;
                taskManager.stopWork(animalId);
                emitPenEvents(List.of(event));
                String result = "Haywire: " + animalId + " escaped (TEST) — "
                        + penManager.escapedCount() + "/" + penManager.animalCount()
                        + " animals escaped"
                        + (animalsWon() ? ", animals have won — /haywireskip to see the recap."
                                        : ".");
                checkNoFreeAnimalsEnd();
                return result;
            }
        }
        return "Haywire: no FREE dummy animal to escape. Dummy animals: "
                + (states.length() == 0 ? "(none in this match — add /haywiredummy add --role=animal --count=2 before queueing)"
                                         : states.toString())
                + ". Escaped so far: " + penManager.escapedCount() + "/"
                + penManager.animalCount() + ".";
    }

    // TEST ONLY fill damage meter.
    public synchronized boolean fillDamageForTest() {
        if (state != GameState.PLAYING) return false;
        if (!taskManager.fillMeterForTest()) return false;
        log.accept("Haywire: damage meter filled by operator test action (TEST) — exit gates ready.");
        if (matchListener != null) {
            try { matchListener.onTaskEvents(java.util.List.of(
                TaskEvent.meterFull(taskManager.completedCount(), taskManager.neededCount()))); }
            catch (RuntimeException e) { log.accept("HaywireGame: meter-full hook failed: " + e); }
        }
        return true;
    }
    public synchronized boolean animalsWon() {
        int n = penManager.animalCount();
        return n > 0 && penManager.escapedCount() >= gameConfig.escapesNeededToWin(n);
    }
    public synchronized String winnerText() {
        int n = penManager.animalCount();
        if (n > 0 && penManager.escapedCount() >= gameConfig.escapesNeededToWin(n)) {
            return "Animals win — " + penManager.escapedCount() + "/" + n + " escaped!";
        }
        return "Farmer wins — only " + penManager.escapedCount() + "/" + n + " escaped.";
    }
    private void checkNoFreeAnimalsEnd() {
        if (state == GameState.PLAYING && penManager.animalCount() > 0
                && penManager.freeCount() == 0 && !penManager.isCarrying()) {
            endMatch(winnerText());
        }
    }

    // TEST ONLY — force one FREE animal straight into the coop,
    // with no farmer carrying them. Behind the operator-only
    // /haywirepen testpen action (see HaywirePenCommand): with a
    // dummy farmer, Alayna-as-animal cannot get a dummy penned
    // any other way, so she cannot test the rescue hold alone.
    // A real match never calls this. Returns true when the animal
    // was actually penned.
    public synchronized boolean testPenAnimal(String animalId) {
        if (state != GameState.PLAYING) {
            return false;
        }
        if (!penManager.forcePen(animalId)) {
            return false;
        }
        taskManager.stopWork(animalId);
        log.accept("Haywire pens: " + animalId + " was penned by the operator test action (TEST). "
                + penManager.pennedCount() + "/" + penManager.animalCount() + " animals penned.");
        emitPenEvents(List.of(new PenManager.PenEvent(PenManager.PenEventKind.PENNED,
                animalId, farmerId, List.of(), 0, gameConfig.struggleHitsToBreakFree,
                penManager.pennedCount(), penManager.animalCount())));
        checkNoFreeAnimalsEnd();
        return true;
    }

    // End the match now, with a reason for the log. Later pieces
    // will call this when the last free-roaming animal is penned or
    // has escaped ("no free-roaming animals left"), which is the
    // other way a match ends besides the timer. The end-screen recap
    // is still a later piece; the return to the lobby is done (the
    // listener above teleports the real players back — see
    // WorldBridge.onMatchEnded). For now, ending logs the reason,
    // resets the lobby queue, and reopens the lobby straight away
    // (bug 3 fix, 2026-12-10: the game used to stop in ENDED, the
    // tick did nothing there, and the pads never worked again until
    // a server restart).
    public synchronized void endMatch(String reason) {
        if (state == GameState.ENDED) {
            return;
        }
        // Ending during the scramble (all disconnected, farm
        // died, operator skip of the timer path): the big
        // number comes off before the recap or the return, so
        // it never hangs over the end screen or the lobby.
        if (state == GameState.SCRAMBLE) {
            emitScrambleCountdownHidden();
        }
        if (state == GameState.END_SCREEN) {
            // Farm died / everyone gone during the recap:
            // finish now, cleanup still runs.
            finishEndScreen();
            return;
        }
        boolean anyReal = (farmerId != null && !isDummy(farmerId))
                || animalIds.stream().anyMatch(id -> !isDummy(id));
        boolean recap = (state == GameState.PLAYING || state == GameState.SCRAMBLE)
                && gameConfig.endScreenSeconds > 0 && anyReal
                && farmerId != null && !animalIds.isEmpty()
                && !"farm world crashed".equals(reason)
                && !"all real players disconnected".equals(reason);
        if (!recap) {
            finishMatch(reason);
            return;
        }
        // Consolation for penned real animals, banked before
        // the ranking is read so it shows in the breakdown.
        for (String pennedId : penManager.pennedIds()) {
            if (!isDummy(pennedId)) {
                taskManager.bankPoints(pennedId, PointsLedger.Category.CONSOLATION,
                        gameConfig.pointsConsolationPenned);
            }
        }
        endScreenAnimalsWon = animalsWon();
        endScreenReason = reason;
        endScreenElapsedSeconds = 0;
        endScreenSkipped.clear();
        state = GameState.END_SCREEN;
        stageSecondsRemaining = gameConfig.endScreenSeconds;
        log.accept("HaywireGame: match ended (" + reason + ") — end screen recap for "
                + gameConfig.endScreenSeconds + "s, F skips after "
                + gameConfig.endScreenSkipAfterSeconds + "s."
                + (testMatch ? " (TEST MATCH)" : ""));
        if (matchListener != null) {
            try {
                matchListener.onEndScreenStarted(reason, farmerId, List.copyOf(animalIds),
                        List.copyOf(dummyIds), endScreenAnimalsWon, rankedPoints());
            } catch (RuntimeException error) {
                log.accept("HaywireGame: end-screen hook failed (recap still runs): " + error);
            }
        }
    }

    public enum EndScreenSkip {
        SKIPPED, TOO_EARLY, ALREADY_SKIPPED, NOT_IN_MATCH, NOT_END_SCREEN
    }

    // One player pressed F on the end screen. Individual skip:
    // they return to the lobby, everyone else keeps watching.
    // When every real player has skipped, the recap finishes
    // early (instance ends, lobby reopens).
    public synchronized EndScreenSkip skipEndScreen(String playerId) {
        if (state != GameState.END_SCREEN) return EndScreenSkip.NOT_END_SCREEN;
        boolean inMatch = playerId != null && !isDummy(playerId)
                && (playerId.equals(farmerId) || animalIds.contains(playerId));
        if (!inMatch) return EndScreenSkip.NOT_IN_MATCH;
        if (endScreenSkipped.contains(playerId)) return EndScreenSkip.ALREADY_SKIPPED;
        if (!isEndScreenSkipAvailable()) return EndScreenSkip.TOO_EARLY;
        endScreenSkipped.add(playerId);
        log.accept("HaywireGame: " + playerId + " skipped the end screen.");
        java.util.Set<String> real = new java.util.HashSet<>();
        if (farmerId != null && !isDummy(farmerId)) real.add(farmerId);
        for (String id : animalIds) if (!isDummy(id)) real.add(id);
        if (!real.isEmpty() && endScreenSkipped.containsAll(real)) {
            finishEndScreen();
        }
        return EndScreenSkip.SKIPPED;
    }

    public synchronized boolean hasSkippedEndScreen(String playerId) {
        return endScreenSkipped.contains(playerId);
    }

    // Recap over (timer / everyone skipped / operator): run
    // the normal match-end cleanup + lobby return.
    public synchronized void finishEndScreen() {
        if (state != GameState.END_SCREEN) return;
        finishMatch(endScreenReason);
    }

    private void finishMatch(String reason) {
        // Safety net: a showing scramble countdown never
        // survives the match, whatever path finished it.
        emitScrambleCountdownHidden();
        state = GameState.ENDED;
        stageSecondsRemaining = 0;
        log.accept("HaywireGame: match finished (" + reason + ")."
                + (testMatch ? " (TEST MATCH — dummies did nothing and earned no points.)" : ""));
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
        consecutiveSpawnFailures = 0;
        taskManager.reset();
        penManager.reset();
        // The session is over either way: clearing it makes any
        // late async farm-copy callback stale, so a copy that
        // finishes spawning after a crash-end is discarded and
        // removed instead of teleporting anyone.
        session = null;
        pendingEntries = List.of();
        if (matchContext) {
            // Concurrent matches: this game is thrown away now.
            // The shared queue was never closed and may already
            // hold the next match's players — touching it here
            // (the old lobby.clear() + startLobby()) would wipe
            // them. Just tell the registry the slot is free.
            if (lifecycleHandler != null) {
                try {
                    lifecycleHandler.onMatchFinished(this);
                } catch (RuntimeException error) {
                    log.accept("HaywireGame: match-finished lifecycle hook failed: " + error);
                }
            }
            return;
        }
        lobby.clear();
        startLobby();
    }

    // The lobby countdown finished: assign roles, snapshot the
    // layout, and ask the world side to spawn a fresh farm copy.
    // Nobody teleports until instanceReady() — a spawn failure
    // requeues once, then unqueues (MatchSession policy).
    private void beginPreparing() {
        // Single-game path (no registry — harness): this game
        // turns itself into the match and closes its lobby until
        // the match ends, exactly as before concurrent matches.
        lobby.setOpen(false);
        List<LobbyManager.LobbyEntry> pending = lobby.queuedEntries();
        LobbyManager.RoleAssignment assignment = lobby.assignRoles();
        beginAssignedMatch(pending, assignment, nextGeneration++);
    }

    // Concurrent-match entry point: MatchRegistry assigned roles
    // from the SHARED lobby queue and built this fresh match
    // game for the cohort. Snapshot the layout and ask the world
    // side (this match's own WorldBridge) to spawn a fresh farm
    // copy. Nobody teleports until instanceReady() — a spawn
    // failure requeues once, then unqueues (MatchSession policy,
    // applied by the registry into the shared queue). The
    // generation is the registry's, unique across all matches,
    // so logs and stale-callback guards can never confuse two
    // matches' copies.
    public synchronized void beginAssignedMatch(List<LobbyManager.LobbyEntry> pending,
                                                LobbyManager.RoleAssignment assignment,
                                                long generation) {
        pendingEntries = pending == null ? List.of() : List.copyOf(pending);
        farmerId = assignment.farmerId();
        animalIds = assignment.animalIds();
        animalTypes = assignment.animalTypes();
        testMatch = assignment.isTestMatch();
        dummyIds = assignment.dummyIds();
        MatchSession.LayoutSnapshot layout = new MatchSession.LayoutSnapshot(
                gameConfig.templateAnimalSpawnSet, gameConfig.templateFarmerSpawnSet,
                gameConfig.definedTemplateTaskStationCount(),
                gameConfig.taskStationsForAnimalCount(animalIds.size()),
                java.util.stream.Stream.of(GameConfig.ANIMAL_IDS)
                        .allMatch(gameConfig::isPenSet),
                gameConfig.lobbyReturnSpawnSet, gameConfig.definedExitGateCount());
        session = new MatchSession(generation, farmerId, animalIds, dummyIds, testMatch, layout);
        state = GameState.PREPARING;
        preparingSeconds = 0;
        log.accept("HaywireGame: preparing match session " + session.generation()
                + " — spawning a fresh farm copy from template '"
                + gameConfig.farmTemplateName() + "' for " + animalIds.size() + " animal(s).");
        boolean started = false;
        if (matchListener != null) {
            try {
                started = matchListener.onPrepareMatch(session);
            } catch (RuntimeException error) {
                log.accept("HaywireGame: prepare hook failed: " + error);
            }
        }
        if (!started && state == GameState.PREPARING) {
            // No world side (harness) or it declined synchronously
            // without reporting failure: proceed to scramble.
            startScramble();
        }
    }

    // World side: the farm copy is ready. Stale generations
    // (an old match's late callback) are ignored.
    public synchronized void instanceReady(long generation) {
        if (state != GameState.PREPARING || session == null
                || session.generation() != generation) {
            log.accept("HaywireGame: ignoring stale instanceReady for generation " + generation + ".");
            return;
        }
        consecutiveSpawnFailures = 0;
        if (lifecycleHandler != null) {
            try {
                lifecycleHandler.onInstanceReady(this);
            } catch (RuntimeException error) {
                log.accept("HaywireGame: instance-ready lifecycle hook failed: " + error);
            }
        }
        startScramble();
    }

    // World side: the farm copy could not be prepared.
    public synchronized void prepareFailed(long generation, String reason) {
        if (state != GameState.PREPARING || session == null
                || session.generation() != generation) {
            log.accept("HaywireGame: ignoring stale prepareFailed for generation " + generation + ".");
            return;
        }
        consecutiveSpawnFailures++;
        boolean requeue = MatchSession.failureAction(consecutiveSpawnFailures)
                == MatchSession.FailureAction.REQUEUE;
        List<String> realIds = pendingEntries.stream()
                .filter(e -> !e.isDummy()).map(LobbyManager.LobbyEntry::playerId).toList();
        log.accept("HaywireGame: farm copy preparation failed (" + reason + ") — "
                + (requeue ? "requeueing everyone (first failure)."
                           : "unqueuing everyone (second failure)."));
        session = null;
        farmerId = null;
        animalIds = List.of();
        testMatch = false;
        dummyIds = List.of();
        List<LobbyManager.LobbyEntry> pending = pendingEntries;
        pendingEntries = List.of();
        if (matchContext) {
            // This match game ends here. The cohort goes back
            // into the SHARED queue (or not) through the
            // registry — never through this game's private,
            // never-opened lobby. Chat first (the bridge explains
            // the failure), then the lifecycle hook restores the
            // queue, so a restarted countdown's STARTED message
            // lands after the explanation, not before it.
            state = GameState.ENDED;
            if (matchListener != null) {
                try {
                    matchListener.onPrepareFailed(reason, requeue, realIds);
                } catch (RuntimeException error) {
                    log.accept("HaywireGame: prepare-failed hook failed: " + error);
                }
            }
            if (lifecycleHandler != null) {
                try {
                    lifecycleHandler.onPrepareFailed(this, pending, requeue, reason, realIds);
                } catch (RuntimeException error) {
                    log.accept("HaywireGame: prepare-failed lifecycle hook failed: " + error);
                }
            }
            return;
        }
        state = GameState.LOBBY;
        if (requeue) {
            lobby.restoreQueue(pending);
        } else {
            lobby.clear();
            lobby.setOpen(true);
            consecutiveSpawnFailures = 0;
        }
        if (matchListener != null) {
            try {
                matchListener.onPrepareFailed(reason, requeue, realIds);
            } catch (RuntimeException error) {
                log.accept("HaywireGame: prepare-failed hook failed: " + error);
            }
        }
    }

    // Farm copy ready (or no world side): start the scramble.
    private void startScramble() {
        state = GameState.SCRAMBLE;
        stageSecondsRemaining = gameConfig.scrambleSeconds;
        // Tasks: decide which stations are live this match, from
        // the scaling table and the stations defined in the config
        // (see TaskManager.activate). They are LOCKED during the
        // scramble — the windows do not run and presses are refused
        // — until startPlaying() releases them.
        taskManager.activate(animalIds.size());
        // Pens: every animal is FREE, the farmer's arms are empty.
        // Grabs, pens and struggle presses are refused until
        // startPlaying() — they need state == PLAYING, and the
        // scramble is still running.
        java.util.Map<String, Integer> struggleHits = new java.util.HashMap<>();
        for (String animalId : animalIds) {
            struggleHits.put(animalId,
                    animalConfig(animalTypeOf(animalId).id()).struggleHitsToBreakFree);
        }
        penManager.activate(animalIds, farmerId, animalTypes, struggleHits);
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
                String role = dummyId.equals(farmerId) ? "Farmer"
                        : animalTypeOf(dummyId).displayName();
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
        // The scramble's big on-screen countdown starts here,
        // AFTER onScrambleStarted: the world side has just added
        // each real player's HUD, and it remembers this number
        // as the desired countdown so the HUD shows it the
        // moment the add lands (no missing first second). A
        // scramble longer than its display window shows nothing
        // yet — the tick emits when the window is entered.
        emitScrambleCountdown();
        // Morph is handled by the world side too: WorldBridge
        // turns every real animal into a chicken for the round
        // when onScrambleStarted fires, and turns them back at
        // match end. It skips dummy ids — there is no real player
        // behind them to morph — and never morphs the farmer.
        // (Done 2026-12-10: entity effect with ModelChange — see
        // WorldBridge.)
    }

    // Show/update the scramble's big on-screen countdown if
    // the scramble is inside its display window right now.
    // Listener errors never break the scramble.
    private void emitScrambleCountdown() {
        if (state != GameState.SCRAMBLE || matchListener == null
                || !CountdownDisplay.shouldShow(stageSecondsRemaining,
                        gameConfig.scrambleCountdownDisplayWindow())) {
            return;
        }
        scrambleCountdownShowing = true;
        try {
            matchListener.onScrambleCountdown(stageSecondsRemaining,
                    farmerId, List.copyOf(animalIds), List.copyOf(dummyIds));
        } catch (RuntimeException error) {
            log.accept("HaywireGame: scramble-countdown hook failed (scramble still running): " + error);
        }
    }

    // Take the scramble countdown off screen, once per showing.
    private void emitScrambleCountdownHidden() {
        if (!scrambleCountdownShowing) {
            return;
        }
        scrambleCountdownShowing = false;
        if (matchListener == null) {
            return;
        }
        try {
            matchListener.onScrambleCountdownHidden(farmerId,
                    List.copyOf(animalIds), List.copyOf(dummyIds));
        } catch (RuntimeException error) {
            log.accept("HaywireGame: scramble-countdown hide hook failed: " + error);
        }
    }

    // The scramble is over: release the farmer and start the match timer.
    // Private, because only tickOneSecond() may trigger it.
    private void startPlaying() {
        // Farmer released: the scramble countdown comes off
        // screen before the damage meter appears.
        emitScrambleCountdownHidden();
        state = GameState.PLAYING;
        stageSecondsRemaining = gameConfig.timerMinutes * 60;
        log.accept("HaywireGame: the farmer is released — tasks are unlocked, task glow starts, "
                + "the damage meter appears. Match timer: " + gameConfig.timerMinutes + " minutes.");
        // Tell the world side the meter has started (0 completed
        // out of the number needed), so it can show both teams the
        // starting numbers in chat AND on the on-screen HUD
        // (see WorldBridge / HaywireHud).
        if (matchListener != null) {
            try {
                matchListener.onTaskEvents(List.of(
                        TaskEvent.meterStarted(taskManager.neededCount())));
            } catch (RuntimeException error) {
                log.accept("HaywireGame: task-event hook failed (match still running): " + error);
            }
        }
    }

    // TASKS / DAMAGE METER / POINTS — done, see TaskManager:
    // when an animal finishes a task station (TaskHitsToComplete
    // good timed hits), TaskManager adds 1 to the damage meter and
    // banks PointsPerTask to that animal immediately, and tells
    // the world side through TaskEvents (see tickOneSecond and
    // pressTask). The meter is shown to both teams in chat and on
    // the on-screen HUD (see WorldBridge / HaywireHud). A
    // completed station cannot be redone (farmer repair, post-V1,
    // is the only exception, and there is no repair code here).
    // The end-screen recap is still a later piece: the points
    // tally already exists (taskManager.pointsSnapshot()), but
    // nothing shows it to players yet.

    // PENS / GRAB / CARRY / STRUGGLE / RESCUE — done, see
    // PenManager and the grabAnimal / dropCarried / penCarried /
    // strugglePress / rescueTick methods above: the farmer picks
    // up with left-click (through the damage pipeline — see
    // HaywireGrabSystem) or F near an animal, sets down with F,
    // pens by walking into the coop. A carried animal struggles
    // with skill-checks: 4 in a row to break free
    // (gameConfig.struggleHitsToBreakFree), a failed check resets
    // progress to 0, and struggling slows the farmer. V1 has one
    // coop, unlimited capacity; each animal type gets its own pen
    // in a later piece. A teammate holds F at the coop for
    // gameConfig.rescueHoldSeconds (5) to free every penned
    // animal. No one is ever out forever: all animals penned at
    // once ends the match with the farmer winning.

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

    // POINTS — partly done: task points are banked by TaskManager
    // (see above), and pen points (PointsPerPen) are banked by
    // penCarried() in the same tally. Escape points
    // (PointsPerEscape) belong to the gates piece, which is not
    // built yet. Dummies must NEVER earn points: pressTask()
    // refuses dummy presses before they reach the TaskManager, and
    // penCarried() only banks points for a real farmer. V1 only
    // tracks and saves points; there is no cosmetics shop yet.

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
