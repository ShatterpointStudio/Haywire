package com.shatterpointstudio.haywire.game;

// MatchListener — a hook for "something happened in the match".
// ============================================================
// BEGINNER NOTE — what is this file?
// HaywireGame is pure logic: it knows the rules, but it cannot touch
// the Hytale world (teleport players, spawn things). This interface
// is the bridge between the two halves. It says: "when the match
// reaches one of these moments, call this method". The Hytale side
// (WorldBridge) implements it and does the world work — teleporting
// players, moving dummy bodies — while HaywireGame stays testable
// without a server.
//
// WHY an interface, not a direct call? Because HaywireGame must not
// import Hytale classes (that would make it untestable), and because
// the listener is optional: if nobody registers one, the match still
// runs, it just does not teleport anyone. In the tests, a fake
// listener can record what happened, so the test can check that the
// match fired the right event at the right time.
//
// The methods are called while HaywireGame holds its own lock
// (synchronized), so a listener must be quick and must never call
// back into HaywireGame methods that also take the lock — it would
// deadlock. WorldBridge only queues work on Hytale's world thread
// (World.execute), so it never blocks here.
public interface MatchListener {

    // The lobby countdown finished, roles were assigned, and the
    // scramble just started. The farmer and animal ids are the real
    // player ids (UUID strings) plus any dummy ids; dummyIds lists
    // just the dummies. A listener must skip dummy ids — there is
    // no real player behind them to teleport.
    // Countdown finished and a session exists: spawn a fresh
    // farm copy, then call game.instanceReady(generation) or
    // game.prepareFailed(generation, reason). Return true when
    // preparation started (async). Default: no world side, the
    // game proceeds straight to scramble (harness).
    default boolean onPrepareMatch(MatchSession session) {
        return false;
    }

    // Farm copy could not be prepared. requeued=true: everyone
    // is back in the queue and the countdown restarted.
    // requeued=false: everyone was unqueued. Tell real players
    // why, in chat. Default: nothing.
    default void onPrepareFailed(String reason, boolean requeued,
                                 java.util.List<String> realPlayerIds) {
    }

    void onScrambleStarted(String farmerId, java.util.List<String> animalIds, java.util.List<String> dummyIds);

    // The match ended, with a short reason ("timer ended", "no
    // free-roaming animals left"). A listener uses this to clean up
    // anything it created for the match — for example, despawning
    // dummy bodies.
    void onMatchEnded(String reason);

    // Task events from the task system: a skill-check window
    // opened, a station was completed, the damage meter filled or
    // started, or an animal missed and made noise. A listener
    // turns these into chat messages for the right players (see
    // WorldBridge). The default does nothing, so a listener that
    // does not care about tasks can ignore them — HaywireGame
    // only calls this while PLAYING, and only when there is at
    // least one event, so an empty call never happens.
    default void onTaskEvents(java.util.List<TaskEvent> events) {
    }

    // Pen events from the pen system: a grab, a drop, a pen, a
    // break-free, a struggle window opening or closing, or a
    // rescue finishing. A listener turns these into chat messages,
    // effects and teleports for the right players (see
    // WorldBridge). The default does nothing, so a listener that
    // does not care about pens can ignore them. HaywireGame only
    // calls this while PLAYING, and only when there is at least
    // one event.
    default void onPenEvents(java.util.List<PenManager.PenEvent> events) {
    }

    // A lobby-countdown moment: the countdown started, 10 seconds
    // are left, it finished, or it was cancelled. A listener turns
    // these into chat messages for the queued real players (see
    // WorldBridge). The default does nothing, so a listener that
    // does not care about the countdown can ignore them. The
    // event already carries only the REAL queued player ids —
    // dummies are left out by LobbyManager, so a listener never
    // has to filter them. DISPLAY / DISPLAY_HIDDEN are the big
    // centre-screen number for the final seconds on the pads.
    default void onLobbyCountdown(LobbyManager.CountdownEvent event) {
    }

    // The scramble's big centre-screen countdown: show/update
    // the number (secondsRemaining, inside the configured
    // display window — the whole scramble by default). Fires
    // once at scramble start if the scramble starts inside the
    // window, then on each second inside it. Farmer and animal
    // ids include dummies (dummyIds lists them); a listener
    // must skip dummies and word the line per role. Default:
    // nothing (harness listeners that do not care).
    default void onScrambleCountdown(int secondsRemaining, String farmerId,
                                     java.util.List<String> animalIds,
                                     java.util.List<String> dummyIds) {
    }

    // The scramble countdown comes off screen: the farmer was
    // released (timer or operator skip), or the match ended
    // during the scramble. Fires at most once per showing.
    default void onScrambleCountdownHidden(String farmerId,
                                           java.util.List<String> animalIds,
                                           java.util.List<String> dummyIds) {
    }

    // The same moment, but with the match's players attached: who
    // was the farmer, and who were the animals (real player UUID
    // strings plus any dummy ids). HaywireGame calls THIS version
    // when a match ends; a listener that only cares about the
    // reason can ignore it and just implement onMatchEnded(reason)
    // — this default forwards to that method, so old listeners
    // keep working unchanged. A listener that needs the players
    // (WorldBridge, to teleport them back to the lobby) overrides
    // this one instead.
    // WHY pass the ids instead of letting the listener ask the
    // game? The ids are captured before the match's player list is
    // cleared (endMatch clears it when it reopens the lobby), so
    // the listener can never read a list that is already empty.
    // The ids are a copy, so the listener cannot change the match
    // by changing the list. Dummy ids are included in the lists;
    // a listener must skip them (game.isDummy(id)) — there is no
    // real player behind a dummy to teleport.
    default void onMatchEnded(String reason, String farmerId, java.util.List<String> animalIds) {
        onMatchEnded(reason);
    }

    // End screen recap started: show the winner's fixed farm
    // shot + ranked points. Farm copy stays alive; onMatchEnded
    // fires later when the recap finishes (timer, everyone
    // skipped, or operator skip). Default: nothing (harness).
    default void onEndScreenStarted(String reason, String farmerId,
                                    java.util.List<String> animalIds,
                                    java.util.List<String> dummyIds,
                                    boolean animalsWon,
                                    java.util.List<PointsLedger.Breakdown> ranked) {
    }

    // One second of end screen: update the skip hint.
    default void onEndScreenTick(int secondsRemaining, boolean skipAvailable) {
    }
}
