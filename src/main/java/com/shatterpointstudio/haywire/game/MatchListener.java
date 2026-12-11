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
    void onScrambleStarted(String farmerId, java.util.List<String> animalIds, java.util.List<String> dummyIds);

    // The match ended, with a short reason ("timer ended", "no
    // free-roaming animals left"). A listener uses this to clean up
    // anything it created for the match — for example, despawning
    // dummy bodies.
    void onMatchEnded(String reason);
}
