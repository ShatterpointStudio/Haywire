package com.shatterpointstudio.haywire.game;

import com.shatterpointstudio.haywire.config.GameConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

// PenManager — the pure rules of pens, carrying, rescue and struggle.
// ================================================================
// BEGINNER NOTE — what is this file?
// This class knows everything about HOW pens work, and nothing
// about Hytale. Players are String ids, the pen is a position from
// the config, and time is counted in ticks (one tick = one second,
// driven by HaywireGame.tickOneSecond). The world side
// (WorldBridge) tells this class who was grabbed, who is holding
// the rescue key, and when the farmer walks into the pen — and this
// class hands back PenEvents for the world side to turn into chat
// messages, effects and teleports. Keeping it pure means the test
// harness can play whole pen/rescue/struggle sequences without a
// server.
//
// THE V1 RULES, from the finalised plan:
//   - The farmer grabs ONE animal at a time (left-click in the
//     plan; F near an animal in the game, because a left-click
//     only reaches the server through the damage pipeline — see
//     HaywireGrabSystem — and right-click has no server event at
//     all in normal play, so F is also the drop key in V1).
//   - A carried animal is frozen in place (an effect, see
//     WorldBridge) and travels with the farmer. The farmer is
//     slower while carrying (an effect, 0.75 by default).
//   - The farmer pens the animal by walking into the coop with
//     them: penning is automatic on arrival, no extra key.
//     The coop holds as many animals as you want (unlimited).
//   - A penned animal is NOT out: a teammate stands at the coop
//     and holds F for rescueHoldSeconds (5) and the pen opens —
//     EVERY penned animal is freed at once, V1.
//   - A carried animal struggles with a skill-check: 4 good
//     presses IN A ROW break them free (struggleHitsToBreakFree),
//     and a press at the wrong moment resets progress to 0.
//     The skill-check windows run on the same clock as the task
//     stations: 3 seconds idle, then a 2-second window (see
//     TaskManager.WINDOW_IDLE_TICKS / WINDOW_OPEN_TICKS).
//   - The farmer wins on the spot when ALL animals are penned at
//     the same time. HaywireGame checks that after every pen.
//   - Farmer points: +100 per pen (PointsPerPen), banked
//     immediately by HaywireGame into the task points tally.
//   - Dummies are animals too, as far as this class is concerned:
//     a dummy can be grabbed, carried, penned and rescued, so
//     Alayna can test the whole loop alone. Dummies never earn
//     points — HaywireGame banks pen points only for a REAL
//     farmer, and the dummy farmer never grabs (WorldBridge
//     never calls grab for a dummy).
//
// STATES — one per animal in the match:
//   FREE    — roaming the farm, can do tasks, can be grabbed.
//   CARRIED — in the farmer's arms: frozen, travelling with the
//             farmer, struggling with skill-checks.
//   PENNED  — locked in the coop: cannot do tasks, waits for a
//             rescue (or for the match to end).
// The farmer can carry at most one animal: carriedAnimalId is
// null when their arms are empty.
//
// THREADING: every method here is synchronized, like TaskManager:
// the tick, grabs (damage thread / command thread) and presses
// can all happen at once.
public final class PenManager {

    // What an animal is doing right now (see the class comment).
    public enum AnimalState {
        FREE, CARRIED, PENNED, ESCAPED
    }

    // What happened, for the world side to turn into chat / effects.
    public enum PenEventKind {
        // The farmer picked an animal up.
        GRABBED,
        // The farmer set a carried animal down (F again).
        DROPPED,
        // The farmer walked a carried animal into the coop.
        PENNED,
        // A carried animal broke free with 4 struggle hits.
        BROKE_FREE,
        // A struggle skill-check window opened for a carried animal.
        STRUGGLE_WINDOW_OPENED,
        // A struggle window closed unpressed (no penalty).
        STRUGGLE_WINDOW_CLOSED,
        // A carried animal pressed in an open window: progress +1.
        STRUGGLE_HIT,
        // A carried animal pressed with the window closed: progress
        // back to 0.
        STRUGGLE_MISS,
        // A rescue hold finished: every penned animal is free.
        RESCUED,
        // An exit-gate hold finished: gate opened permanently.
        GATE_OPENED,
        // An animal crossed past an open gate: escaped.
        ESCAPED
    }

    // One pen moment, as handed to the listener: what happened,
    // who it happened to, and the numbers the chat message needs.
    // animalId is the animal grabbed / dropped / penned / freed /
    // struggling; farmerId is the farmer (null for a rescue, which
    // is a teammate's doing — the rescuer ids are in the log line
    // HaywireGame writes instead). rescuedIds is only filled for
    // RESCUED; struggleHits / struggleNeeded only for struggle
    // events; pennedCount / animalCount only for PENNED.
    public record PenEvent(PenEventKind kind, String animalId, String farmerId,
                           List<String> rescuedIds, int struggleHits, int struggleNeeded,
                           int pennedCount, int animalCount, String animalType) {
        // Old shape (no animal type): the type is looked up from
        // the match roster by the world side. RESCUED events use
        // the full shape — animalType is then the PEN that opened.
        public PenEvent(PenEventKind kind, String animalId, String farmerId,
                        List<String> rescuedIds, int struggleHits, int struggleNeeded,
                        int pennedCount, int animalCount) {
            this(kind, animalId, farmerId, rescuedIds, struggleHits,
                    struggleNeeded, pennedCount, animalCount, null);
        }
    }

    // What a pen attempt did. WRONG_PEN is the per-type rule
    // (2026-12-24): a pig only pens in the pig pen — the farmer
    // keeps carrying it and is told which pen it needs.
    public enum PenOutcome { PENNED, NOT_CARRYING, WRONG_PEN }
    public record PenAttempt(PenOutcome outcome, String animalId,
                             String carriedType, String penType) {
    }

    // What grab() returned: the outcome, plus the animal id when
    // there is one. WorldBridge turns each outcome into the right
    // chat message for the farmer.
    public enum GrabOutcome {
        // The farmer picked the animal up.
        OK,
        // The farmer is already carrying someone — one at a time.
        ALREADY_CARRYING,
        // That animal is not free right now (already carried, or
        // already penned) — there is nothing to pick up.
        NOT_FREE,
        // That id is not an animal in this match.
        NOT_IN_MATCH
    }

    public record GrabResult(GrabOutcome outcome, String animalId) {
    }

    // What a struggle press did. WorldBridge turns each one into
    // the right chat message / prompt for the carried animal.
    public enum StruggleOutcome {
        // Pressed in an open window: progress +1 (not free yet).
        HIT,
        // Pressed in an open window, and that was the last hit
        // needed: the animal broke free.
        BROKE_FREE,
        // Pressed with the window closed: progress back to 0.
        MISS,
        // That animal is not being carried right now.
        NOT_CARRIED
    }

    public record StruggleResult(StruggleOutcome outcome, String animalId, int hits, int hitsNeeded) {
    }

    private final GameConfig config;
    private final Consumer<String> log;

    // The animals of this match, and what state each one is in.
    // Empty until activate() runs at match start; cleared by reset().
    private final Map<String, AnimalState> states = new HashMap<>();
    // The farmer of this match (null until activate()).
    private String farmerId = null;
    // The animal the farmer is carrying right now, or null when
    // their arms are empty. At most one — see the class comment.
    private String carriedAnimalId = null;

    // Struggle state, per carried animal: how many good hits in a
    // row they have, and where their skill-check window is. The
    // cycle only runs while the animal is carried — the tick below
    // skips everyone else.
    private final Map<String, Integer> struggleHits = new HashMap<>();
    private final Map<String, Integer> strugglePhaseTicks = new HashMap<>();
    private final Map<String, Boolean> struggleWindowOpen = new HashMap<>();

    // Rescue-hold progress, in seconds (ticks) of holding F at
    // the coop while at least one animal is penned. Resets to 0
    // the moment nobody is holding any more.
    private int rescueProgress = 0;
    // Per-animal-type state (2026-12-24): each animal's type id
    // ("chicken"/"pig"/...), its struggle hits needed (from its
    // own config), and rescue-hold progress PER PEN — holding F
    // at the pig pen only frees penned pigs.
    private final Map<String, String> animalTypes = new HashMap<>();
    private final Map<String, Integer> struggleNeededByAnimal = new HashMap<>();
    private final Map<String, Integer> rescueProgressByType = new HashMap<>();

    // Exit-gate hold progress per animal (seconds holding F
    // at a ready gate). Reset the moment they stop holding,
    // move away, or get grabbed (grab cancels the escape).
    private final Map<String, Integer> exitProgress = new HashMap<>();
    private final Map<String, Integer> exitGateOf = new HashMap<>();
    private final boolean[] exitGateOpen = new boolean[3];

    public PenManager(GameConfig config, Consumer<String> log) {
        this.config = config;
        this.log = log;
    }

    // Match start: every animal is FREE, the farmer's arms are
    // empty, and all struggle / rescue progress is forgotten.
    public synchronized void activate(List<String> animalIds, String farmerId) {
        activate(animalIds, farmerId, null, null);
    }

    // Match start with animal types + per-animal struggle hits.
    // Missing entries fall back to chicken / the match config, so
    // an old caller can never produce a typeless animal.
    public synchronized void activate(List<String> animalIds, String farmerId,
                                      Map<String, String> types,
                                      Map<String, Integer> struggleHitsByAnimal) {
        states.clear();
        animalTypes.clear();
        struggleNeededByAnimal.clear();
        rescueProgressByType.clear();
        struggleHits.clear();
        strugglePhaseTicks.clear();
        struggleWindowOpen.clear();
        rescueProgress = 0;
        exitProgress.clear(); exitGateOf.clear(); exitGateOpen[1]=false; exitGateOpen[2]=false;
        carriedAnimalId = null;
        this.farmerId = farmerId;
        if (animalIds != null) {
            for (String animalId : animalIds) {
                if (animalId != null) {
                    states.put(animalId, AnimalState.FREE);
                    String type = types == null ? null : types.get(animalId);
                    animalTypes.put(animalId,
                            AnimalType.byIdOrDefault(type).id());
                    Integer hits = struggleHitsByAnimal == null ? null : struggleHitsByAnimal.get(animalId);
                    struggleNeededByAnimal.put(animalId,
                            hits == null || hits < 1 ? config.struggleHitsToBreakFree : hits);
                }
            }
        }
    }

    // This animal's type id, or "chicken" for an unknown id.
    public synchronized String typeOf(String animalId) {
        return animalTypes.getOrDefault(animalId, AnimalType.DEFAULT.id());
    }

    public synchronized Map<String, String> animalTypes() {
        return Map.copyOf(animalTypes);
    }

    // Struggle hits this animal needs (its own config value).
    public synchronized int struggleNeededFor(String animalId) {
        return struggleNeededByAnimal.getOrDefault(
                animalId, config.struggleHitsToBreakFree);
    }

    // Match end: forget everything. (Points live in TaskManager,
    // not here, so they survive the match end for the end screen.)
    public synchronized void reset() {
        states.clear();
        animalTypes.clear();
        struggleNeededByAnimal.clear();
        rescueProgressByType.clear();
        struggleHits.clear();
        strugglePhaseTicks.clear();
        struggleWindowOpen.clear();
        rescueProgress = 0;
        exitProgress.clear(); exitGateOf.clear(); exitGateOpen[1]=false; exitGateOpen[2]=false;
        carriedAnimalId = null;
        farmerId = null;
    }

    // What state is this animal in? FREE if they are not in this
    // match at all (a spectator, or a bad id) — callers that need
    // to know "in the match?" should ask isInMatch() instead.
    public synchronized AnimalState stateOf(String animalId) {
        return states.getOrDefault(animalId, AnimalState.FREE);
    }

    public synchronized boolean isInMatch(String animalId) {
        return animalId != null && states.containsKey(animalId);
    }

    public synchronized boolean isCarried(String animalId) {
        return stateOf(animalId) == AnimalState.CARRIED;
    }

    public synchronized boolean isPenned(String animalId) {
        return stateOf(animalId) == AnimalState.PENNED;
    }

    public synchronized boolean isEscaped(String animalId) {
        return stateOf(animalId) == AnimalState.ESCAPED;
    }

    public synchronized int escapedCount() {
        int count = 0;
        for (AnimalState state : states.values()) {
            if (state == AnimalState.ESCAPED) count++;
        }
        return count;
    }

    // Animals still roaming (not penned, carried or escaped).
    // Match ends when this and carried reach 0.
    public synchronized int freeCount() {
        int count = 0;
        for (AnimalState state : states.values()) {
            if (state == AnimalState.FREE) count++;
        }
        return count;
    }

    public synchronized int exitProgress(String animalId) {
        return exitProgress.getOrDefault(animalId, 0);
    }

    // Over half penned blocks exit (go rescue first). Also
    // lone-free protection: last free animal cannot escape
    // leaving penned teammates behind under the win threshold.
    public synchronized boolean exitBlocked() {
        if (animalCount() == 0) return false;
        if (pennedCount() * 2 > animalCount()) return true;
        return freeCount() == 1 && pennedCount() > 0
                && escapedCount() + 1 < config.escapesNeededToWin(animalCount());
    }
    public synchronized boolean isExitGateOpen(int slot) {
        return slot >= 1 && slot <= 2 && exitGateOpen[slot];
    }
    public synchronized int exitProgressForGate(int slot) {
        int best = 0;
        for (var e : exitProgress.entrySet()) {
            if (exitGateOf.getOrDefault(e.getKey(), -1) == slot) best = Math.max(best, e.getValue());
        }
        return best;
    }

    // The animal the farmer is carrying right now, or null.
    public synchronized String carriedAnimalId() {
        return carriedAnimalId;
    }

    // Is the farmer carrying anyone right now?
    public synchronized boolean isCarrying() {
        return carriedAnimalId != null;
    }

    // How many animals are penned right now, and how many animals
    // are in the match at all. HaywireGame compares the two after
    // every pen: all penned at once means the farmer wins.
    public synchronized int pennedCount() {
        int count = 0;
        for (AnimalState state : states.values()) {
            if (state == AnimalState.PENNED) {
                count++;
            }
        }
        return count;
    }

    public synchronized int animalCount() {
        return states.size();
    }

    // Every penned animal right now, in no particular order. Used
    // by the rescue (free them all) and by the world side (move
    // dummy bodies out of the coop).
    public synchronized int pennedCount(String typeId) {
        int count = 0;
        for (Map.Entry<String, AnimalState> entry : states.entrySet()) {
            if (entry.getValue() == AnimalState.PENNED
                    && typeOf(entry.getKey()).equals(typeId)) {
                count++;
            }
        }
        return count;
    }

    public synchronized List<String> pennedIds(String typeId) {
        List<String> penned = new ArrayList<>();
        for (Map.Entry<String, AnimalState> entry : states.entrySet()) {
            if (entry.getValue() == AnimalState.PENNED
                    && typeOf(entry.getKey()).equals(typeId)) {
                penned.add(entry.getKey());
            }
        }
        return penned;
    }

    public synchronized List<String> pennedIds() {
        List<String> penned = new ArrayList<>();
        for (Map.Entry<String, AnimalState> entry : states.entrySet()) {
            if (entry.getValue() == AnimalState.PENNED) {
                penned.add(entry.getKey());
            }
        }
        return penned;
    }

    // Is this animal's struggle skill-check window open right
    // now? The world side asks this for the dummy struggle
    // simulation: a carried dummy chicken only "presses" while
    // its window is open, so the simulation follows the same
    // timing a real player sees.
    public synchronized boolean isStruggleWindowOpen(String animalId) {
        return animalId != null && Boolean.TRUE.equals(struggleWindowOpen.get(animalId));
    }

    // How far into a rescue hold the rescuers are, in seconds.
    // WorldBridge shows this in chat while a hold is running.
    public synchronized int rescueProgress() {
        return rescueProgress;
    }

    // Rescue-hold progress at ONE pen (seconds held so far).
    public synchronized int rescueProgress(String typeId) {
        return rescueProgressByType.getOrDefault(typeId, 0);
    }

    // TEST ONLY — force one FREE animal straight into the coop,
    // with no farmer carrying them. This is the hook behind the
    // operator-only /haywirepen testpen action: with a dummy
    // farmer (who never grabs), Alayna-as-animal cannot get a
    // dummy penned any other way, so she cannot test the rescue
    // hold alone. A real match never calls this — pens only
    // happen through pen(), when the farmer walks a carried
    // animal in. Returns true when the animal was actually penned.
    public synchronized boolean forcePen(String animalId) {
        if (animalId == null || states.get(animalId) != AnimalState.FREE) {
            return false;
        }
        states.put(animalId, AnimalState.PENNED);
        return true;
    }

    // The farmer picks an animal up. The caller (HaywireGame) has
    // already checked that the match is PLAYING and that the
    // grabber really is the farmer — this method only judges the
    // grab against the animal's state and the farmer's arms.
    public synchronized GrabResult grab(String farmerId, String animalId) {
        if (animalId == null || !states.containsKey(animalId)) {
            return new GrabResult(GrabOutcome.NOT_IN_MATCH, animalId);
        }
        if (carriedAnimalId != null) {
            return new GrabResult(GrabOutcome.ALREADY_CARRYING, animalId);
        }
        if (states.get(animalId) != AnimalState.FREE) {
            return new GrabResult(GrabOutcome.NOT_FREE, animalId);
        }
        exitProgress.remove(animalId); exitGateOf.remove(animalId); // Grab cancels gate hold.
        states.put(animalId, AnimalState.CARRIED);
        carriedAnimalId = animalId;
        struggleHits.put(animalId, 0);
        strugglePhaseTicks.put(animalId, 0);
        struggleWindowOpen.put(animalId, false);
        return new GrabResult(GrabOutcome.OK, animalId);
    }

    // The farmer sets the carried animal down (F again). Returns
    // the animal that was dropped, or null when the farmer was not
    // carrying anyone. The animal is FREE again, where they stand.
    public synchronized String drop(String farmerId) {
        if (carriedAnimalId == null) {
            return null;
        }
        String dropped = carriedAnimalId;
        states.put(dropped, AnimalState.FREE);
        carriedAnimalId = null;
        clearStruggle(dropped);
        return dropped;
    }

    // The farmer walked a carried animal into the coop: pen them.
    // Returns the animal that was penned, or null when the farmer
    // was not carrying anyone. The coop is unlimited, so there is
    // never a "full" refusal — the only refusal is "not carrying".
    public synchronized String pen(String farmerId) {
        PenAttempt attempt = penAttempt(farmerId,
                carriedAnimalId == null ? null : typeOf(carriedAnimalId));
        return attempt.outcome() == PenOutcome.PENNED ? attempt.animalId() : null;
    }

    // The farmer walked a carried animal into a pen of type
    // penTypeId. Only the matching animal pens there; any other
    // animal stays carried (WRONG_PEN) so the farmer can walk it
    // to its own pen. The pen is unlimited, as before.
    public synchronized PenAttempt penAttempt(String farmerId, String penTypeId) {
        if (carriedAnimalId == null) {
            return new PenAttempt(PenOutcome.NOT_CARRYING, null, null, penTypeId);
        }
        String carriedType = typeOf(carriedAnimalId);
        if (penTypeId != null && !carriedType.equals(penTypeId)) {
            return new PenAttempt(PenOutcome.WRONG_PEN, carriedAnimalId,
                    carriedType, penTypeId);
        }
        String penned = carriedAnimalId;
        states.put(penned, AnimalState.PENNED);
        carriedAnimalId = null;
        clearStruggle(penned);
        return new PenAttempt(PenOutcome.PENNED, penned, carriedType, penTypeId);
    }

    // A carried animal pressed the struggle skill-check (F). The
    // window is judged as it was BEFORE this press (same order as
    // TaskManager.press — read the flag first, then close it).
    // A good hit adds progress; the last hit needed breaks them
    // free on the spot. A press with the window closed is a miss:
    // progress back to 0. Either way the window closes and the
    // cycle restarts, so there is one press per window at most.
    public synchronized StruggleResult strugglePress(String animalId) {
        int needed = struggleNeededFor(animalId);
        if (animalId == null || states.get(animalId) != AnimalState.CARRIED) {
            return new StruggleResult(StruggleOutcome.NOT_CARRIED, animalId, 0, needed);
        }
        boolean windowOpen = Boolean.TRUE.equals(struggleWindowOpen.get(animalId));
        struggleWindowOpen.put(animalId, false);
        strugglePhaseTicks.put(animalId, 0);
        if (!windowOpen) {
            struggleHits.put(animalId, 0);
            return new StruggleResult(StruggleOutcome.MISS, animalId, 0, needed);
        }
        int hits = struggleHits.getOrDefault(animalId, 0) + 1;
        if (hits < needed) {
            struggleHits.put(animalId, hits);
            return new StruggleResult(StruggleOutcome.HIT, animalId, hits, needed);
        }
        // Broke free: FREE again, arms empty, struggle forgotten.
        states.put(animalId, AnimalState.FREE);
        carriedAnimalId = null;
        clearStruggle(animalId);
        return new StruggleResult(StruggleOutcome.BROKE_FREE, animalId, hits, needed);
    }

    // One second passes, in PLAYING only (HaywireGame only calls
    // this while PLAYING). Advances every carried animal's
    // struggle skill-check cycle and returns the events the world
    // side needs to show: a window opening (show the prompt) and
    // a window closing unpressed (hide it). Same cycle as the task
    // stations: idle 3 seconds, window open 2 seconds.
    public synchronized List<PenEvent> tick() {
        List<PenEvent> events = new ArrayList<>();
        if (carriedAnimalId == null) {
            return events;
        }
        String animalId = carriedAnimalId;
        int needed = struggleNeededFor(animalId);
        int hits = struggleHits.getOrDefault(animalId, 0);
        int phase = strugglePhaseTicks.getOrDefault(animalId, 0) + 1;
        strugglePhaseTicks.put(animalId, phase);
        boolean windowOpen = Boolean.TRUE.equals(struggleWindowOpen.get(animalId));
        if (!windowOpen && phase >= TaskManager.WINDOW_IDLE_TICKS) {
            struggleWindowOpen.put(animalId, true);
            strugglePhaseTicks.put(animalId, 0);
            events.add(new PenEvent(PenEventKind.STRUGGLE_WINDOW_OPENED, animalId, farmerId,
                    List.of(), hits, needed, pennedCount(), animalCount()));
        } else if (windowOpen && phase >= TaskManager.WINDOW_OPEN_TICKS) {
            struggleWindowOpen.put(animalId, false);
            strugglePhaseTicks.put(animalId, 0);
            events.add(new PenEvent(PenEventKind.STRUGGLE_WINDOW_CLOSED, animalId, farmerId,
                    List.of(), hits, needed, pennedCount(), animalCount()));
        }
        return events;
    }

    // One second of rescue-hold: the world side calls this once a
    // second (from its pen poll) with the free animals who are
    // holding F inside the coop's circle right now. Returns the
    // events to show: RESCUED when the hold finishes (every penned
    // animal freed at once), otherwise nothing. Progress resets
    // the moment nobody is holding any more, or there is nobody
    // left to rescue.
    public synchronized List<PenEvent> tickRescue(Set<String> holders) {
        // Old shape: the same holders count at every pen that
        // has someone penned. WorldBridge uses the per-pen shape.
        Map<String, Set<String>> byType = new HashMap<>();
        for (AnimalType type : AnimalType.ALL) {
            if (pennedCount(type.id()) > 0) {
                byType.put(type.id(), holders);
            }
        }
        return tickRescueByPen(byType);
    }

    // One second of rescue holds, PER PEN: holdersByType maps a
    // pen's animal type to the free animals holding F at THAT
    // pen's gate. Each pen counts separately and frees only its
    // own animals — holding at the coop never frees pigs.
    public synchronized List<PenEvent> tickRescueByPen(
            Map<String, Set<String>> holdersByType) {
        List<PenEvent> events = new ArrayList<>();
        for (AnimalType type : AnimalType.ALL) {
            String typeId = type.id();
            Set<String> holders = holdersByType == null ? null
                    : holdersByType.get(typeId);
            // Only FREE animals count as holders, whatever the
            // caller passed (escaped ghosts, penned/carried
            // animals never advance a rescue).
            Set<String> free = new HashSet<>();
            if (holders != null) {
                for (String holderId : holders) {
                    if (states.get(holderId) == AnimalState.FREE) {
                        free.add(holderId);
                    }
                }
            }
            if (pennedCount(typeId) == 0 || free.isEmpty()) {
                rescueProgressByType.put(typeId, 0);
                continue;
            }
            int progress = rescueProgressByType.getOrDefault(typeId, 0) + 1;
            if (progress < config.rescueHoldSeconds) {
                rescueProgressByType.put(typeId, progress);
                continue;
            }
            List<String> rescued = pennedIds(typeId);
            for (String animalId : rescued) {
                states.put(animalId, AnimalState.FREE);
            }
            rescueProgressByType.put(typeId, 0);
            log.accept("Haywire pens: rescue hold finished at the "
                    + type.displayName().toLowerCase() + " pen — "
                    + rescued.size() + " animal(s) freed.");
            events.add(new PenEvent(PenEventKind.RESCUED, null, null,
                    rescued, 0, config.struggleHitsToBreakFree,
                    pennedCount(), animalCount(), typeId));
        }
        // Legacy single progress readout = furthest pen along.
        rescueProgress = rescueProgressByType.values().stream()
                .mapToInt(Integer::intValue).max().orElse(0);
        return events;
    }

    // One second of exit-gate opening holds: holders maps
    // animal id to gate slot for FREE animals holding F aimed
    // at that closed gate. Caller checked meter full + not
    // blocked. Finished hold opens gate PERMANENTLY (not
    // per-animal escape). Slot switch resets progress.
    public synchronized List<PenEvent> tickExit(Map<String, Integer> holders) {
        List<PenEvent> events = new ArrayList<>();
        if (holders == null || holders.isEmpty()) {
            exitProgress.clear(); exitGateOf.clear();
            return events;
        }
        exitProgress.keySet().retainAll(holders.keySet());
        exitGateOf.keySet().retainAll(holders.keySet());
        for (var entry : holders.entrySet()) {
            String animalId = entry.getKey(); int slot = entry.getValue();
            if (states.get(animalId) != AnimalState.FREE || slot < 1 || slot > 2 || exitGateOpen[slot]) {
                exitProgress.remove(animalId); exitGateOf.remove(animalId);
                continue;
            }
            if (exitGateOf.getOrDefault(animalId, slot) != slot) {
                exitProgress.remove(animalId);
            }
            exitGateOf.put(animalId, slot);
            int progress = exitProgress.getOrDefault(animalId, 0) + 1;
            if (progress < config.exitGateHoldSeconds) {
                exitProgress.put(animalId, progress);
                continue;
            }
            exitProgress.remove(animalId); exitGateOf.remove(animalId);
            exitGateOpen[slot] = true;
            log.accept("Haywire exit: " + animalId + " opened exit gate " + slot
                    + " — it stays open for the rest of the match.");
            events.add(new PenEvent(PenEventKind.GATE_OPENED, animalId, farmerId,
                    List.of(), slot, config.exitGateHoldSeconds,
                    pennedCount(), animalCount()));
        }
        return events;
    }

    // Animal crossed past an open gate: mark ESCAPED.
    // Caller checked blocked/depth. Returns event or null.
    public synchronized PenEvent escape(String animalId, int slot) {
        if (states.get(animalId) != AnimalState.FREE || !isExitGateOpen(slot)) return null;
        exitProgress.remove(animalId); exitGateOf.remove(animalId);
        states.put(animalId, AnimalState.ESCAPED);
        log.accept("Haywire exit: " + animalId + " escaped through exit gate " + slot
                + " (" + escapedCount() + "/" + animalCount() + " escaped).");
        return new PenEvent(PenEventKind.ESCAPED, animalId, farmerId,
                List.of(), slot, config.exitGateHoldSeconds,
                pennedCount(), animalCount());
    }

    // TEST ONLY — escape a FREE animal without requiring a
    // particular gate to be open. The operator test command
    // hardcoded gate 1, so it silently failed whenever the
    // tester had opened gate 2 instead (live 2026-12-16).
    // Slot is only for the event/chat wording: prefer an
    // open gate, else report gate 1. Real escapes still go
    // through escape() above and its open-gate check.
    public synchronized PenEvent escapeForTest(String animalId) {
        if (states.get(animalId) != AnimalState.FREE) return null;
        int slot = isExitGateOpen(2) && !isExitGateOpen(1) ? 2 : 1;
        exitProgress.remove(animalId); exitGateOf.remove(animalId);
        states.put(animalId, AnimalState.ESCAPED);
        log.accept("Haywire exit: " + animalId + " escaped by operator test action (TEST) ("
                + escapedCount() + "/" + animalCount() + " escaped).");
        return new PenEvent(PenEventKind.ESCAPED, animalId, farmerId,
                List.of(), slot, config.exitGateHoldSeconds,
                pennedCount(), animalCount());
    }

    // Forget one animal's struggle progress (dropped, penned, or
    // broke free). The window is closed too, so a prompt never
    // lingers for an animal who is no longer carried.
    private void clearStruggle(String animalId) {
        struggleHits.remove(animalId);
        strugglePhaseTicks.remove(animalId);
        struggleWindowOpen.remove(animalId);
    }
}
