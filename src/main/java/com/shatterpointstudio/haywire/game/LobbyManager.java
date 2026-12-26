package com.shatterpointstudio.haywire.game;

import com.shatterpointstudio.haywire.config.GameConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

// LobbyManager — who is queued, and when the match starts.
// =========================================================
// BEGINNER NOTE — what is this file?
// This class is the lobby's brain, and it is deliberately written
// in plain Java with NO Hytale code in it at all. That is on purpose:
//   - The lobby rules (how many players, who gets to be the farmer,
//     when the countdown starts, cancels, or jumps) are pure logic.
//     They can be tested on a normal computer, without a Hytale
//     server running, by calling join() / leave() / tickOneSecond()
//     and checking what happens.
//   - The Hytale-specific part — noticing that a real player is
//     standing on a physical pad in the barn — is a separate, later
//     integration point. When that lands, it will simply call
//     join(playerId, preference) and leave(playerId) on this class.
//     Nothing in here needs to change.
//
// HOW A PLAYER IS IDENTIFIED:
// Players are known here only by a String id (their UUID string, for
// example). This class never touches a Hytale Player object, so it
// cannot accidentally do something Hytale-only, like teleporting.
// The game code that DOES touch Hytale (HaywireGame, later pieces)
// maps these ids back to real players.
//
// TEST DUMMIES — the short version (see "Dummies" below for detail):
// A lobby entry can be a real player OR a test dummy. A dummy is
// just a queue entry with a "dummy-" id and a flag saying so. It
// counts toward the minimum, stands on a pad (in the queue sense),
// triggers the countdown, and gets a role assigned — and then it
// does nothing in-game. Dummies exist so one person alone can test
// the lobby, the countdown, role assignment and the state machine
// without needing 3 friends online. They are NOT AI players and
// they never play the game. See HaywireDummyCommand for the
// operator-only command that adds them, and docs/TESTING.md.
//
// THE RULES (from the finalised V1 plan):
//   - Minimum to start: 1 farmer + minAnimals animals
//     (config.minTotalPlayers(), default 4 total).
//   - Maximum: 1 farmer + maxAnimals animals
//     (config.maxTotalPlayers(), default 9 total).
//   - Once the minimum is queued, a countdown starts
//     (config.lobbyCountdownSeconds, default 60). More players can
//     still join during the countdown.
//   - If the lobby drops back below the minimum during the
//     countdown, the countdown cancels.
//   - If the lobby fills to the maximum during the countdown, the
//     countdown jumps down to config.lobbyCountdownFullSeconds
//     (default 10). It never jumps UP — if fewer than 10 seconds
//     are already left, it stays where it is.
//   - When the countdown reaches 0, the match starts: assignRoles()
//     picks the farmer, and the rest become animals.
//   - Role assignment: if several players want the farmer, one is
//     picked at random from them. If nobody wants the farmer, one
//     is picked at random from everyone queued. Everyone else is an
//     animal.
//
// THREAD SAFETY — WHY synchronized?
// Hytale will call join()/leave() from its own threads, while the
// once-a-second tick runs on a different thread (see HaywirePlugin).
// "synchronized" on every public method means only one thread can
// be inside this class at a time, so the queue can never be changed
// halfway through a countdown check. That is the simplest correct
// way to keep this class safe, and it costs nothing at this size.
public class LobbyManager {

    // The result of one tick of the lobby countdown. HaywireGame
    // asks tickOneSecond() what happened, instead of the lobby
    // trying to start the match itself — that keeps the lobby in
    // charge of the queue, and the game in charge of the match.
    public enum TickResult {
        // The countdown is not running, so nothing happened.
        IDLE,
        // The countdown is running and one second passed.
        TICKING,
        // The countdown just reached 0. Time to assign roles and
        // start the scramble.
        COUNTDOWN_FINISHED
    }

    // A lobby-countdown moment worth telling the players about.
    // The lobby itself only logs these moments — it cannot send
    // chat, because it has no Hytale code in it. So it hands the
    // moment to a listener instead (see CountdownListener below),
    // and the Hytale side (WorldBridge, via HaywireGame and the
    // MatchListener) turns it into a chat message. Alayna asked
    // for exactly three chat moments (2026-12-10): when the
    // countdown starts, when 10 seconds are left, and when it
    // ends. CANCELLED is a fourth, so a cancelled countdown does
    // not leave queued players wondering why nothing happened.
    // DISPLAY / DISPLAY_HIDDEN are the big centre-screen number
    // (final seconds on the pads, config
    // LobbyCountdownDisplaySeconds): show/update it, or take it
    // away. They carry no chat — WorldBridge only touches the HUD.
    public enum CountdownKind {
        // The countdown just started (minimum reached).
        STARTED,
        // 10 seconds are left — the last warning before the match.
        TEN_SECONDS_LEFT,
        // The countdown reached 0 — the match is starting.
        FINISHED,
        // The countdown was cancelled — the queue dropped below
        // the minimum while it was running.
        CANCELLED,
        // Show (or update) the big on-screen number: the
        // countdown is inside its display window. Fires when
        // the window is entered (ticking in, a full-lobby jump
        // landing inside it, a short countdown starting inside
        // it, joining while it is showing) and on each new
        // second inside it — never twice for the same number
        // and audience.
        DISPLAY,
        // Take the big on-screen number away from the listed
        // players: they left the queue while it was showing, or
        // it stopped showing without a FINISHED/CANCELLED (those
        // two hide it themselves). No chat goes with this.
        DISPLAY_HIDDEN
    }

    // One countdown moment, as handed to the listener: what
    // happened, how many seconds are left (the starting number
    // for STARTED, 10 for TEN_SECONDS_LEFT, 0 for FINISHED and
    // CANCELLED), and which REAL players were queued at that
    // moment. Dummies are left out of the list on purpose: there
    // is no real player behind a dummy id, so there is nobody
    // to send the chat message to.
    public record CountdownEvent(CountdownKind kind, int secondsRemaining, List<String> realPlayerIds) {
        // Copy the id list, so a listener can never change the
        // lobby's queue by changing the list it was given.
        public CountdownEvent {
            realPlayerIds = List.copyOf(realPlayerIds);
        }
    }

    // Whoever wants to hear about countdown moments. One listener
    // is enough: HaywireGame registers one that forwards the event
    // to the MatchListener, and WorldBridge turns it into chat.
    // The listener is called while the lobby holds its lock, so
    // it must be quick and must never call back into LobbyManager
    // or HaywireGame — it would deadlock. Sending a chat message
    // is quick and does not call back, so that is safe.
    public interface CountdownListener {
        void onCountdownEvent(CountdownEvent event);
    }

    // One entry in the lobby queue: a real player, or a test dummy.
    // A small holder class, so the queue can remember the extra
    // "is this a dummy?" fact alongside the id and the preference.
    public static final class LobbyEntry {
        private final String playerId;
        private final RolePreference preference;
        private final boolean dummy;
        // Preferred/assigned animal type id ("pig"), or null.
        // Real players: their selector pick (null = no pick =
        // chicken at assignment). Dummy animals: the type rolled
        // when the dummy was added, so its lobby body already
        // looks like the animal it will be in the match.
        private final String animalTypeId;

        public LobbyEntry(String playerId, RolePreference preference, boolean dummy) {
            this(playerId, preference, dummy, null);
        }

        public LobbyEntry(String playerId, RolePreference preference, boolean dummy,
                          String animalTypeId) {
            this.playerId = playerId;
            this.preference = preference;
            this.dummy = dummy;
            this.animalTypeId = animalTypeId;
        }

        public String animalTypeId() {
            return animalTypeId;
        }

        public String playerId() {
            return playerId;
        }

        public RolePreference preference() {
            return preference;
        }

        // True for a test dummy, false for a real player.
        public boolean isDummy() {
            return dummy;
        }
    }

    // The result of assigning roles: who is the farmer, and who are
    // the animals. A small holder class, so assignRoles() can return
    // everything at once without the caller having to guess.
    public static final class RoleAssignment {
        private final String farmerId;
        private final List<String> animalIds;
        // True if any queued entry was a dummy. HaywireGame uses
        // this to mark the match as a test match (see there).
        private final boolean testMatch;
        private final List<String> dummyIds;
        // Animal id -> animal type id for every animal in the
        // match (selector pick, dummy roll, or chicken default).
        private final Map<String, String> animalTypes;

        public RoleAssignment(String farmerId, List<String> animalIds, boolean testMatch, List<String> dummyIds) {
            this(farmerId, animalIds, testMatch, dummyIds, Map.of());
        }

        public RoleAssignment(String farmerId, List<String> animalIds, boolean testMatch,
                              List<String> dummyIds, Map<String, String> animalTypes) {
            this.farmerId = farmerId;
            // Copy the lists, so nobody can change our assignment
            // from outside after we hand it back.
            this.animalIds = List.copyOf(animalIds);
            this.testMatch = testMatch;
            this.dummyIds = List.copyOf(dummyIds);
            this.animalTypes = animalTypes == null ? Map.of() : Map.copyOf(animalTypes);
        }

        public Map<String, String> animalTypes() {
            return animalTypes;
        }

        public String animalTypeOf(String animalId) {
            return animalTypes.getOrDefault(animalId, AnimalType.DEFAULT.id());
        }

        public String farmerId() {
            return farmerId;
        }

        public List<String> animalIds() {
            return animalIds;
        }

        public boolean isTestMatch() {
            return testMatch;
        }

        public List<String> dummyIds() {
            return dummyIds;
        }
    }

    // The prefix every dummy id starts with. It makes dummies
    // obvious in logs ("dummy-animal-2") and makes it impossible to
    // mistake a dummy for a real player id, which is a UUID.
    public static final String DUMMY_ID_PREFIX = "dummy-";

    private final GameConfig config;
    private final Random random;
    private final Consumer<String> log;

    // The queue, in the order players joined. LinkedHashMap keeps
    // insertion order, so the order is predictable when we log it,
    // and a player can only be in the queue once — joining again
    // just updates their preference (see join()).
    private final Map<String, LobbyEntry> queued = new LinkedHashMap<>();

    // Selector picks, per real player id -> animal type id.
    // Kept outside the queue on purpose: picking an animal at a
    // lobby selector NPC is not queueing, and stepping off a pad
    // must not forget the pick. Same picks are allowed — there
    // is no limit per animal. A pick stays until the player
    // picks a different animal (predictable, no silent reset).
    private final Map<String, String> animalPreferences = new HashMap<>();

    // Record a selector pick. Returns the type picked, or null
    // for an unknown animal id (nothing is recorded then).
    public synchronized AnimalType setAnimalPreference(String playerId, String typeId) {
        AnimalType type = AnimalType.byId(typeId);
        if (playerId == null || type == null) {
            return null;
        }
        animalPreferences.put(playerId, type.id());
        // If they are already queued, update their entry too so
        // queue listings and a requeue keep the pick.
        LobbyEntry entry = queued.get(playerId);
        if (entry != null && !entry.isDummy()) {
            queued.put(playerId, new LobbyEntry(playerId, entry.preference(),
                    false, type.id()));
        }
        log.accept("Lobby: " + playerId + " picked the " + type.displayName()
                + " at the selector (same picks allowed; no pick = Chicken).");
        return type;
    }

    // A player's selector pick, or null when they never picked.
    public synchronized String animalPreferenceOf(String playerId) {
        return playerId == null ? null : animalPreferences.get(playerId);
    }

    // Shuffled bag of dummy animal types. Pure random rolls can
    // streak (Alayna saw only sheep + chickens in a match,
    // 2026-12-26); drawing from a shuffled bag of all five
    // guarantees every animal appears once in each set of five
    // dummy animals, equally weighted, order still random.
    private final Deque<AnimalType> dummyAnimalBag = new ArrayDeque<>();

    public synchronized AnimalType rollDummyAnimalType() {
        if (dummyAnimalBag.isEmpty()) {
            List<AnimalType> bag = new ArrayList<>(AnimalType.ALL);
            Collections.shuffle(bag, random);
            dummyAnimalBag.addAll(bag);
        }
        return dummyAnimalBag.removeFirst();
    }

    // Is the countdown running right now?
    private boolean countdownRunning = false;

    // How many seconds are left on the countdown. Only meaningful
    // while countdownRunning is true.
    private int countdownSecondsRemaining = 0;

    // Who hears about countdown moments (see CountdownListener).
    // Null means nobody is listening — the countdown still runs,
    // it just stays log-only. Set once by HaywireGame.
    private CountdownListener countdownListener = null;

    // Concurrent matches: may the countdown run right now?
    // MatchRegistry supplies this (a match slot must be free, no
    // farm copy may be preparing, no spike may be live). Null
    // (harness / single game) means always allowed, the old
    // behaviour. While the gate is shut the countdown does not
    // START, and a running countdown HOLDS (does not tick down)
    // instead of launching into a full server. Volatile: the
    // registry sets it once, joins/ticks read it on other threads.
    private volatile Supplier<Boolean> countdownGate = null;

    // Concurrent matches: ids that must never queue because they
    // already belong to a running match (MatchRegistry's player
    // ownership map). Null means nobody is blocked. This is the
    // one-gate backstop against double queue/match membership,
    // whoever the caller is (pads, dummy command, future code).
    private volatile Predicate<String> joinBlocker = null;

    public void setCountdownGate(Supplier<Boolean> gate) {
        this.countdownGate = gate;
    }

    public void setJoinBlocker(Predicate<String> blocker) {
        this.joinBlocker = blocker;
    }

    // True when the countdown may start / keep ticking.
    public boolean countdownGateOpen() {
        Supplier<Boolean> gate = countdownGate;
        return gate == null || Boolean.TRUE.equals(gate.get());
    }

    // Has the 10-seconds-left message already been sent for this
    // countdown? It must fire exactly once per countdown, even
    // though there are two ways to reach 10 seconds: ticking down
    // to it, and the lobby filling and jumping the countdown down
    // to it. Without this flag, a jump to 10 followed by the tick
    // that also sees 10 would send the message twice. The flag is
    // cleared whenever a countdown starts, finishes, or cancels.
    private boolean tenSecondAnnounced = false;

    // On-screen countdown tracking: is the big number showing
    // right now, with what seconds and to which real players?
    // Remembering all three is what stops duplicate DISPLAY
    // events (the registry refreshes the countdown every
    // second; a refresh that changed nothing must stay silent)
    // and lets a player who steps off a pad mid-display be
    // hidden individually while everyone else keeps counting.
    private boolean displayShowing = false;
    private int lastDisplaySeconds = 0;
    private List<String> lastDisplayAudience = List.of();

    // Register (or clear, with null) the countdown listener.
    // Called once by HaywireGame's constructor.
    public synchronized void setCountdownListener(CountdownListener listener) {
        this.countdownListener = listener;
    }

    // Counter for auto-named dummies, so each one gets a unique id
    // ("dummy-animal-1", "dummy-animal-2", ...). It only ever goes
    // up, so an id is never reused inside one server run.
    private int nextDummyNumber = 1;

    // Is the lobby open for joins right now? False until HaywireGame
    // opens it (startLobby), and false again while a match is
    // running (startScramble closes it) — see below. This is the
    // backstop for bug 4 from the live test on 2026-12-10:
    // /haywiredummy added dummies mid-match because nothing here
    // checked the game state, while the pads correctly refused.
    // Now NO caller can queue anyone — real player or dummy —
    // while the lobby is closed, however they try. Leaving,
    // removing dummies and clearing are NOT gated: cleaning up
    // must always be possible, even mid-match.
    private boolean open = false;

    // Open or close the lobby for joins. Called only by HaywireGame:
    // startLobby() opens it, startScramble() closes it. The lobby
    // starts closed, so a join before the first startLobby() is
    // refused instead of silently queuing into a match that has
    // not opened yet.
    public synchronized void setOpen(boolean open) {
        this.open = open;
    }

    // Is the lobby open for joins right now?
    public synchronized boolean isOpen() {
        return open;
    }

    // Main constructor. The Random is passed in (instead of being
    // created inside) so tests can pass a Random with a fixed seed
    // and get the same "random" farmer pick every time — that makes
    // the random choice testable instead of a coin flip.
    public LobbyManager(GameConfig config, Random random, Consumer<String> log) {
        this.config = config;
        this.random = random;
        this.log = log;
    }

    // Convenience constructor for production use: a normal Random.
    public LobbyManager(GameConfig config, Consumer<String> log) {
        this(config, new Random(), log);
    }

    // A real player joins (or re-joins) the lobby queue.
    //   playerId   — the player's id string. Must not be null/blank.
    //   preference — ANIMAL, FARMER, or ANY (see RolePreference).
    // Returns true if the player is now queued, false if the lobby
    // is already full (maxTotalPlayers) and they could not join.
    // If the player is already queued, their preference is updated
    // and this returns true — standing on a different pad changes
    // your mind, it does not put you in the queue twice.
    // Dummies are NOT added through this method — see addDummy().
    public synchronized boolean join(String playerId, RolePreference preference) {
        return joinEntry(playerId, preference, false);
    }

    // Add one test dummy to the queue, with an auto-generated id
    // ("dummy-animal-1", "dummy-farmer-1", ...). Returns the dummy's
    // id, or null if the lobby is already full.
    // Dummies are added ONLY through this method (and the
    // operator-only /haywiredummy command that calls it). There is
    // no way for a real player to become a dummy by accident, and
    // no way for a dummy to appear in a match unless someone
    // explicitly added it for testing.
    public synchronized String addDummy(RolePreference preference) {
        return addDummy(preference, null);
    }

    // Add a dummy, optionally as a specific animal
    // (--animal=pig). Without a type, a dummy animal rolls a
    // random type from the mix; a dummy farmer has no type.
    public synchronized String addDummy(RolePreference preference, String animalTypeId) {
        if (preference == null) {
            preference = RolePreference.ANY;
        }
        String roleWord = preference == RolePreference.FARMER ? "farmer" : "animal";
        String dummyId = DUMMY_ID_PREFIX + roleWord + "-" + nextDummyNumber;
        nextDummyNumber++;
        String typeId = preference == RolePreference.FARMER ? null
                : animalTypeId != null && AnimalType.byId(animalTypeId) != null
                        ? AnimalType.byId(animalTypeId).id()
                        : rollDummyAnimalType().id();
        boolean added = joinEntry(dummyId, preference, true, typeId);
        if (!added) {
            return null;
        }
        return dummyId;
    }

    // Add one test dummy with a specific id (used by tests, so they
    // can use a fixed, readable id). The id must start with
    // "dummy-", so a test cannot accidentally create a dummy that
    // looks like a real player. Returns true if it was added.
    public synchronized boolean addDummy(String dummyId, RolePreference preference) {
        if (dummyId == null || !dummyId.startsWith(DUMMY_ID_PREFIX)) {
            throw new IllegalArgumentException("Dummy ids must start with \"" + DUMMY_ID_PREFIX + "\"");
        }
        String typeId = preference == RolePreference.FARMER ? null
                : rollDummyAnimalType().id();
        return joinEntry(dummyId, preference, true, typeId);
    }

    // Shared join logic for real players and dummies. The only
    // difference is the dummy flag on the entry — a dummy counts
    // toward the minimum, triggers the countdown, and gets a role
    // exactly like a real player. That is the whole point: the
    // lobby code cannot tell (and does not care) whether an entry
    // is a dummy until role assignment, when the match is marked
    // as a test match.
    private boolean joinEntry(String playerId, RolePreference preference, boolean dummy) {
        return joinEntry(playerId, preference, dummy, null);
    }

    private boolean joinEntry(String playerId, RolePreference preference, boolean dummy,
                              String animalTypeId) {
        if (playerId == null || playerId.isBlank()) {
            throw new IllegalArgumentException("playerId must not be null or blank");
        }
        if (preference == null) {
            preference = RolePreference.ANY;
        }
        // The lobby is closed — a match is running, or it has not
        // opened yet. Refuse the join outright, so no caller can
        // queue a second match on top of a running one by accident.
        // (This is the backstop; the dummy command and the pads
        // also check the game state first, so they can give a
        // clearer message than this log line.)
        if (!open) {
            log.accept("Lobby is closed (a match is running or the lobby has not opened yet) — "
                    + playerId + " could not join.");
            return false;
        }
        Predicate<String> blocker = joinBlocker;
        if (blocker != null && blocker.test(playerId)) {
            log.accept("Lobby: " + playerId + " is already in a running match — "
                    + "they cannot queue for another one at the same time.");
            return false;
        }
        boolean alreadyQueued = queued.containsKey(playerId);
        if (!alreadyQueued && queued.size() >= config.maxTotalPlayers()) {
            log.accept("Lobby is full (" + config.maxTotalPlayers() + " players) — " + playerId + " could not join.");
            return false;
        }
        // If an entry with this id is already queued, keep its
        // original dummy flag — a real player can never turn into a
        // dummy (or the other way round) by re-joining.
        boolean keepDummy = alreadyQueued && queued.get(playerId).isDummy();
        // Keep the animal type across pad switches/rejoins: a
        // dummy keeps its rolled type, a real player keeps their
        // selector pick.
        String keepType = animalTypeId != null ? animalTypeId
                : alreadyQueued ? queued.get(playerId).animalTypeId()
                : animalPreferences.get(playerId);
        queued.put(playerId, new LobbyEntry(playerId, preference,
                dummy || keepDummy, keepType));
        log.accept("Lobby: " + playerId + (dummy ? " (test dummy)" : "") + " queued as " + preference
                + (keepType != null ? " (" + AnimalType.byIdOrDefault(keepType).displayName() + ")" : "")
                + " (" + queued.size() + "/" + config.maxTotalPlayers() + ").");

        // After every join, check whether the countdown should start
        // or jump. Starting and jumping live in one helper so join()
        // and leave() cannot drift apart.
        updateCountdownAfterQueueChange();
        // Joining inside the display window (or filling the
        // lobby so the jump lands inside it) shows the number
        // to the whole queue at once, joiner included.
        refreshCountdownDisplay();
        return true;
    }

    // A player leaves the lobby queue (walks off a pad, disconnects,
    // or is removed). Returns true if they were queued, false if
    // they were not in the queue at all.
    // If the lobby drops below the minimum while the countdown is
    // running, the countdown cancels — that is the rule from the plan.
    public synchronized boolean leave(String playerId) {
        if (playerId == null) {
            return false;
        }
        LobbyEntry removed = queued.remove(playerId);
        if (removed == null) {
            return false;
        }
        log.accept("Lobby: " + playerId + (removed.isDummy() ? " (test dummy)" : "") + " left the queue ("
                + queued.size() + "/" + config.maxTotalPlayers() + ").");
        // Stepping off a pad while the big number is showing
        // hides it for the leaver only — they are no longer
        // queued, so no later event would ever name them. The
        // rest of the queue keeps counting (or gets CANCELLED
        // below, which hides it for them).
        if (!removed.isDummy() && displayShowing) {
            List<String> audience = new ArrayList<>(lastDisplayAudience);
            audience.remove(playerId);
            lastDisplayAudience = List.copyOf(audience);
            fireCountdownEvent(CountdownKind.DISPLAY_HIDDEN, 0, List.of(playerId));
        }
        cancelCountdownIfBelowMinimum();
        return true;
    }

    // Remove one test dummy from the queue. Returns the removed
    // dummy's id, or null if there was no dummy to remove.
    // If a role is given, removes a dummy that wants that role;
    // otherwise removes any dummy. Used by /haywiredummy remove.
    public synchronized String removeDummy(RolePreference preference) {
        for (LobbyEntry entry : new ArrayList<>(queued.values())) {
            if (entry.isDummy() && (preference == null || preference == RolePreference.ANY
                    || entry.preference() == preference)) {
                queued.remove(entry.playerId());
                log.accept("Lobby: test dummy " + entry.playerId() + " removed ("
                        + queued.size() + "/" + config.maxTotalPlayers() + ").");
                cancelCountdownIfBelowMinimum();
                return entry.playerId();
            }
        }
        return null;
    }

    // Remove ALL test dummies from the queue. Returns how many were
    // removed. Used by /haywiredummy clear, and by HaywireGame when
    // a match ends — so dummies can never survive into the next
    // match's lobby. A dummy that is still queued when a match ends
    // is gone for good; the next match starts with a clean lobby.
    public synchronized int clearDummies() {
        int removed = 0;
        for (LobbyEntry entry : new ArrayList<>(queued.values())) {
            if (entry.isDummy()) {
                queued.remove(entry.playerId());
                removed++;
            }
        }
        if (removed > 0) {
            log.accept("Lobby: removed " + removed + " test dummy/dummies.");
            cancelCountdownIfBelowMinimum();
        }
        return removed;
    }

    // One second passes. Called once per second by HaywireGame (which
    // is called once per second by HaywirePlugin's timer).
    // Returns what happened, so the caller knows whether to start
    // the match. This method never starts the match itself.
    public synchronized TickResult tickOneSecond() {
        if (!countdownRunning) {
            return TickResult.IDLE;
        }
        if (!countdownGateOpen()) {
            // Held, not cancelled: every farm slot is busy (or a
            // copy is preparing). The queue keeps its place and
            // the countdown resumes where it left off when a
            // slot frees — see MatchRegistry's held message.
            return TickResult.TICKING;
        }
        countdownSecondsRemaining--;
        if (countdownSecondsRemaining <= 0) {
            countdownRunning = false;
            countdownSecondsRemaining = 0;
            tenSecondAnnounced = false;
            // FINISHED hides the big number (WorldBridge); just
            // forget it was showing so no DISPLAY_HIDDEN follows.
            clearDisplayTracking();
            log.accept("Lobby countdown finished — starting the match.");
            fireCountdownEvent(CountdownKind.FINISHED, 0);
            return TickResult.COUNTDOWN_FINISHED;
        }
        // The 10-seconds-left moment, reached by ticking down.
        // (Reached by a jump instead? updateCountdownAfterQueueChange
        // fires it there, and this flag stops a second copy.)
        // A countdown shorter than 10 seconds never reaches 10,
        // so it never fires — correctly, there is no 10-second
        // moment in a 5-second countdown.
        if (countdownSecondsRemaining == 10 && !tenSecondAnnounced) {
            tenSecondAnnounced = true;
            fireCountdownEvent(CountdownKind.TEN_SECONDS_LEFT, 10);
        }
        // Entering the display window, and each second inside
        // it, updates the big number. (A held countdown returns
        // above without ticking, so its number simply stays.)
        refreshCountdownDisplay();
        return TickResult.TICKING;
    }

    // End the countdown NOW, as if it had just ticked to 0 — used
    // by /haywireskip (the test-only skip command). Returns true
    // if a countdown was running and was finished, false if there
    // was nothing to finish. The FINISHED event fires here, so the
    // queued players still get their "match starting!" chat message
    // before HaywireGame assigns roles and clears the queue. The
    // caller (HaywireGame.skipCurrentStage) is responsible for
    // actually starting the match afterwards — this only ends the
    // countdown, it never assigns roles itself.
    public synchronized boolean finishCountdownNow() {
        if (!countdownRunning || !countdownGateOpen()) {
            // Held countdowns cannot be skipped into a launch
            // either — the gate is the gate, test command or not.
            return false;
        }
        countdownRunning = false;
        countdownSecondsRemaining = 0;
        tenSecondAnnounced = false;
        clearDisplayTracking();
        log.accept("Lobby countdown finished early (skipped by operator, test only) — starting the match.");
        fireCountdownEvent(CountdownKind.FINISHED, 0);
        return true;
    }

    // Pick the farmer and the animals from the current queue.
    // Call this only when the countdown has finished (and therefore
    // the minimum is met). If the queue is below the minimum, this
    // throws IllegalStateException — starting a match with too few
    // players would be a bug, and failing loudly here is better
    // than starting a broken match.
    //   - Farmer: if anyone wants FARMER, pick one of them at
    //     random. Otherwise pick one player at random from the
    //     whole queue, so a game can always start.
    //   - Animals: everyone else, in the order they joined.
    //   - Dummies: a dummy can be picked as the farmer or as an
    //     animal, exactly like a real player. The assignment says
    //     so (isTestMatch() is true, dummyIds() lists them), and
    //     HaywireGame marks the whole match as a test match.
    // The queue is cleared after assignment: those players are now
    // in a match, not in the lobby any more. A new lobby queue
    // starts empty for the next match.
    public synchronized RoleAssignment assignRoles() {
        if (queued.size() < config.minTotalPlayers()) {
            throw new IllegalStateException(
                    "Cannot assign roles: only " + queued.size() + " players queued, need at least " + config.minTotalPlayers() + ".");
        }
        List<String> farmerWanters = new ArrayList<>();
        List<String> everyone = new ArrayList<>(queued.keySet());
        List<String> dummyIds = new ArrayList<>();
        for (LobbyEntry entry : queued.values()) {
            if (entry.preference() == RolePreference.FARMER) {
                farmerWanters.add(entry.playerId());
            }
            if (entry.isDummy()) {
                dummyIds.add(entry.playerId());
            }
        }
        String farmerId;
        if (!farmerWanters.isEmpty()) {
            farmerId = farmerWanters.get(random.nextInt(farmerWanters.size()));
            log.accept("Lobby: " + farmerWanters.size() + " player(s) wanted to be the farmer; picked " + farmerId + " at random.");
        } else {
            farmerId = everyone.get(random.nextInt(everyone.size()));
            log.accept("Lobby: nobody wanted to be the farmer; picked " + farmerId + " at random.");
        }
        List<String> animalIds = new ArrayList<>();
        Map<String, String> animalTypes = new HashMap<>();
        for (String playerId : everyone) {
            if (!playerId.equals(farmerId)) {
                animalIds.add(playerId);
                LobbyEntry entry = queued.get(playerId);
                String typeId = entry == null ? null : entry.animalTypeId();
                if (typeId == null) {
                    typeId = animalPreferences.get(playerId);
                }
                // No pick = chicken, every time (see AnimalType).
                animalTypes.put(playerId,
                        AnimalType.byIdOrDefault(typeId).id());
            }
        }
        boolean testMatch = !dummyIds.isEmpty();
        if (testMatch) {
            log.accept("Lobby: TEST MATCH — " + dummyIds.size() + " test dummy/dummies in this match: " + dummyIds
                    + ". Dummies do nothing in-game and earn no points.");
        }
        log.accept("Lobby: match starting with farmer " + farmerId + " and " + animalIds.size() + " animal(s).");
        // Normally FINISHED already hid the big number; if
        // roles are ever assigned without it, hide it now while
        // the audience is still known.
        hideCountdownDisplayNow();
        queued.clear();
        countdownRunning = false;
        countdownSecondsRemaining = 0;
        tenSecondAnnounced = false;
        log.accept("Lobby: animal types " + animalTypes + ".");
        return new RoleAssignment(farmerId, animalIds, testMatch, dummyIds, animalTypes);
    }

    // How many players are queued right now (real players + dummies).
    public synchronized int queuedCount() {
        return queued.size();
    }

    // How many test dummies are queued right now.
    public synchronized int dummyCount() {
        int count = 0;
        for (LobbyEntry entry : queued.values()) {
            if (entry.isDummy()) {
                count++;
            }
        }
        return count;
    }

    // Is there at least one test dummy queued?
    public synchronized boolean hasDummies() {
        return dummyCount() > 0;
    }

    // Is this queued id a test dummy? False for real players and
    // for ids that are not queued at all.
    public synchronized boolean isDummy(String playerId) {
        LobbyEntry entry = queued.get(playerId);
        return entry != null && entry.isDummy();
    }

    // The queued dummy ids, in join order.
    public synchronized List<String> dummyIds() {
        List<String> ids = new ArrayList<>();
        for (LobbyEntry entry : queued.values()) {
            if (entry.isDummy()) {
                ids.add(entry.playerId());
            }
        }
        return ids;
    }

    // Is the countdown running right now?
    public synchronized boolean isCountdownRunning() {
        return countdownRunning;
    }

    // How many seconds are left on the countdown (0 if not running).
    public synchronized int countdownSecondsRemaining() {
        return countdownSecondsRemaining;
    }

    // Is the lobby full (maxTotalPlayers queued)?
    public synchronized boolean isFull() {
        return queued.size() >= config.maxTotalPlayers();
    }

    // Is the lobby at or above the minimum needed to start?
    public synchronized boolean hasMinimum() {
        return queued.size() >= config.minTotalPlayers();
    }

    // The queued player ids, in join order. A copy, so callers
    // cannot change the queue by accident.
    public synchronized List<String> queuedPlayerIds() {
        return List.copyOf(queued.keySet());
    }

    // What preference a queued player has, or null if they are not queued.
    public synchronized RolePreference preferenceOf(String playerId) {
        LobbyEntry entry = queued.get(playerId);
        return entry == null ? null : entry.preference();
    }

    // The queued entries, in join order. A copy, so callers cannot
    // change the queue by accident. Used by /haywiredummy list to
    // show which entries are dummies.
    public synchronized List<LobbyEntry> queuedEntries() {
        return List.copyOf(queued.values());
    }

    // Put a snapshot of entries back in the queue (farm-copy
    // spawn failed once — requeue with explanation). Countdown
    // restarts through the normal queue-change rule.
    //
    // CONCURRENT MATCHES: the shared queue REOPENS the moment a
    // match launches, so by the time a spawn fails, new players
    // may already be queued for the next match. Restoring must
    // therefore MERGE, never clear: existing queuers keep their
    // seats, returning entries are added while the queue has
    // room (maxTotalPlayers), and any returning entry that does
    // not fit is handed back to the caller as overflow so it can
    // be told honestly instead of silently vanishing. With an
    // empty queue (the old single-match flow) this is exactly
    // the old restore. Entries already queued are skipped, not
    // overflow — they never lost their seat.
    public synchronized List<LobbyEntry> restoreQueue(List<LobbyEntry> entries) {
        List<LobbyEntry> overflow = new ArrayList<>();
        if (entries != null) {
            for (LobbyEntry entry : entries) {
                if (queued.containsKey(entry.playerId())) {
                    continue;
                }
                if (queued.size() >= config.maxTotalPlayers()) {
                    overflow.add(entry);
                    continue;
                }
                queued.put(entry.playerId(), entry);
            }
        }
        open = true;
        updateCountdownAfterQueueChange();
        refreshCountdownDisplay();
        return overflow;
    }

    // Re-check whether the countdown should start (a match slot
    // just freed, a farm copy finished preparing). Called once a
    // second by MatchRegistry; joins already do this themselves.
    public synchronized void refreshCountdown() {
        updateCountdownAfterQueueChange();
        refreshCountdownDisplay();
    }

    // Put a finished countdown back on hold at the given seconds
    // WITHOUT firing STARTED again. Backstop for the launch
    // race: the countdown finished but the gate shut in the same
    // moment (a spike started, the last slot was taken), so the
    // cohort waits at a short held countdown instead of either
    // launching over the cap or losing its queue. The tick holds
    // it while the gate is shut, then counts it down normally.
    public synchronized void rearmCountdown(int seconds) {
        if (queued.size() < config.minTotalPlayers()) {
            return;
        }
        countdownRunning = true;
        countdownSecondsRemaining = Math.max(1, seconds);
        tenSecondAnnounced = countdownSecondsRemaining <= 10;
        log.accept("Lobby countdown held at " + countdownSecondsRemaining
                + "s — waiting for a free farm slot.");
        // Held inside the display window: the number shows and
        // stays until the gate opens and ticking resumes.
        refreshCountdownDisplay();
    }

    // Clear the whole queue and stop the countdown. Used when a
    // match ends and the lobby resets for the next match.
    public synchronized void clear() {
        hideCountdownDisplayNow();
        queued.clear();
        countdownRunning = false;
        countdownSecondsRemaining = 0;
        tenSecondAnnounced = false;
    }

    // If the countdown is running and the queue has dropped below
    // the minimum, cancel it. Shared by leave(), removeDummy() and
    // clearDummies(), so the rule lives in exactly one place.
    private void cancelCountdownIfBelowMinimum() {
        if (countdownRunning && queued.size() < config.minTotalPlayers()) {
            countdownRunning = false;
            countdownSecondsRemaining = 0;
            tenSecondAnnounced = false;
            clearDisplayTracking();
            log.accept("Lobby countdown cancelled — below the minimum of " + config.minTotalPlayers() + " players.");
            fireCountdownEvent(CountdownKind.CANCELLED, 0);
        }
    }

    // After the queue changes (a join), decide about the countdown:
    // start it if the minimum has just been reached, or jump it down
    // if the lobby has just filled. This is one helper so the rule
    // lives in exactly one place.
    private void updateCountdownAfterQueueChange() {
        if (!countdownRunning && queued.size() >= config.minTotalPlayers()
                && countdownGateOpen()) {
            countdownRunning = true;
            countdownSecondsRemaining = config.lobbyCountdownSeconds;
            tenSecondAnnounced = false;
            log.accept("Lobby countdown started: " + countdownSecondsRemaining + " seconds.");
            // A player who joins mid-countdown gets no second
            // STARTED event: this branch only runs when the
            // countdown was NOT already running. (And if the
            // countdown starts at 10 seconds or less — a short
            // test config — the STARTED message already says the
            // number, so no separate TEN_SECONDS_LEFT fires:
            // two messages in the same second would be worse.)
            fireCountdownEvent(CountdownKind.STARTED, countdownSecondsRemaining);
        }
        if (countdownRunning && queued.size() >= config.maxTotalPlayers()
                && countdownSecondsRemaining > config.lobbyCountdownFullSeconds) {
            countdownSecondsRemaining = config.lobbyCountdownFullSeconds;
            log.accept("Lobby is full — countdown jumped to " + countdownSecondsRemaining + " seconds.");
            // The jump can land exactly on the 10-second moment
            // (the default full-seconds value is 10). That IS the
            // 10-seconds-left message — fire it here, once, and
            // set the flag so the tick below does not fire it
            // again when it sees 10. If the jump lands below 10
            // (a custom full-seconds value), there is no 10-second
            // moment left to announce, so nothing fires here and
            // the tick will not fire it either — the FINISHED
            // message is only seconds away.
            if (countdownSecondsRemaining == 10 && !tenSecondAnnounced) {
                tenSecondAnnounced = true;
                fireCountdownEvent(CountdownKind.TEN_SECONDS_LEFT, 10);
            }
        }
    }

    // Show/update/hide the big on-screen number to match the
    // countdown right now. Called after every change that could
    // move the countdown into, through, or out of its display
    // window: a tick, a join (including the full-lobby jump), a
    // requeue, a held re-arm, the registry's per-second refresh.
    // Fires DISPLAY only when the number or the audience really
    // changed, and DISPLAY_HIDDEN only on the showing -> hidden
    // edge, so callers may refresh freely.
    private void refreshCountdownDisplay() {
        List<String> audience = realQueuedIds();
        if (countdownRunning && CountdownDisplay.shouldShow(
                countdownSecondsRemaining, config.lobbyCountdownDisplayWindow())) {
            if (!displayShowing
                    || lastDisplaySeconds != countdownSecondsRemaining
                    || !lastDisplayAudience.equals(audience)) {
                displayShowing = true;
                lastDisplaySeconds = countdownSecondsRemaining;
                lastDisplayAudience = audience;
                fireCountdownEvent(CountdownKind.DISPLAY,
                        countdownSecondsRemaining, audience);
            }
        } else if (displayShowing) {
            clearDisplayTracking();
            fireCountdownEvent(CountdownKind.DISPLAY_HIDDEN, 0, audience);
        }
    }

    // Hide the big number now, if it is showing, naming the
    // current real queue. For paths that clear the queue
    // without a FINISHED/CANCELLED (assignRoles, clear).
    private void hideCountdownDisplayNow() {
        if (displayShowing) {
            List<String> audience = realQueuedIds();
            clearDisplayTracking();
            fireCountdownEvent(CountdownKind.DISPLAY_HIDDEN, 0, audience);
        }
    }

    private void clearDisplayTracking() {
        displayShowing = false;
        lastDisplaySeconds = 0;
        lastDisplayAudience = List.of();
    }

    // Hand one countdown moment to the listener (if any). The ids
    // are the REAL players queued right now — dummies are left
    // out, because there is nobody to send the chat message to.
    // A listener error must never break the lobby: it is caught
    // and logged, and the countdown carries on. (The listener is
    // HaywireGame forwarding to WorldBridge's chat — sending a
    // chat message cannot call back into this class, but the
    // try/catch is cheap insurance against a future listener
    // that does something less careful.)
    private void fireCountdownEvent(CountdownKind kind, int secondsRemaining) {
        fireCountdownEvent(kind, secondsRemaining, realQueuedIds());
    }

    private void fireCountdownEvent(CountdownKind kind, int secondsRemaining,
                                    List<String> realPlayerIds) {
        if (countdownListener == null) {
            return;
        }
        try {
            countdownListener.onCountdownEvent(new CountdownEvent(kind, secondsRemaining, realPlayerIds));
        } catch (RuntimeException error) {
            log.accept("Lobby: countdown listener failed (" + kind + " not announced in chat): " + error);
        }
    }

    // The real player ids queued right now, in join order.
    // Dummies are excluded — see fireCountdownEvent.
    private List<String> realQueuedIds() {
        List<String> ids = new ArrayList<>();
        for (LobbyEntry entry : queued.values()) {
            if (!entry.isDummy()) {
                ids.add(entry.playerId());
            }
        }
        return ids;
    }

    // For tests / debugging: an unmodifiable snapshot of the queue.
    public synchronized Map<String, RolePreference> queuedSnapshot() {
        Map<String, RolePreference> snapshot = new LinkedHashMap<>();
        for (LobbyEntry entry : queued.values()) {
            snapshot.put(entry.playerId(), entry.preference());
        }
        return Collections.unmodifiableMap(snapshot);
    }
}
