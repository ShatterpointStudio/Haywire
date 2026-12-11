package com.shatterpointstudio.haywire.game;

import com.shatterpointstudio.haywire.config.GameConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

// TaskManager — the pure rules of task stations and the damage meter.
// ================================================================
// BEGINNER NOTE — what is this file?
// This class knows everything about HOW tasks work, and nothing
// about Hytale. Players are String ids, stations are positions
// from the config, and time is counted in ticks (one tick = one
// second, driven by HaywireGame.tickOneSecond). The world side
// (WorldBridge) tells this class who is standing where and when
// someone presses, and this class hands back TaskEvents for the
// world side to turn into chat messages. Keeping it pure means the
// test harness can play whole matches against it without a server.
//
// THE V1 TASK, from the finalised plan:
//   - One task type only: a Dead by Daylight-style timed press.
//   - A station needs TaskHitsToComplete good hits (3 by default).
//   - A good hit adds progress; a MISS loses a little progress
//     (one hit, never below 0) and makes noise that alerts the
//     farmer. A completed station cannot be redone. Farmer repair
//     is POST-V1 — there is no repair code here, on purpose.
//   - Each completed station adds 1 to the damage meter. When the
//     completed count reaches the number needed for this lobby
//     size, the meter is full. The gates are NOT built here — the
//     meter-full event only means the meter condition is met.
//
// HOW THE TIMED PRESS WORKS IN V1 (read this before changing it):
// The timing is shown ON SCREEN now (see WorldBridge / HaywireHud:
// a "PRESS NOW!" prompt and a damage-meter number), with the same
// chat prompt alongside it as a fallback. While an animal stands
// at an active station, that station runs a cycle: it waits
// WINDOW_IDLE_TICKS seconds (3), then opens a PRESS NOW window for
// WINDOW_OPEN_TICKS seconds (2) and tells the animals working on
// it — on screen AND in chat. Pressing while the window is open
// is a GOOD hit; pressing while it is closed is a MISS. A press
// (good or miss) closes the window and the cycle starts again.
// A window nobody presses closes on its own and sends a
// WINDOW_CLOSED event, so the on-screen prompt is hidden again.
// That is a real timed press — the window really does open and
// close on a clock — shown on screen instead of only in chat.
// The logic below (window open / closed, hits, misses) is written
// so the display can plug into the same press() call.
//
// SCALING — which stations are live this match:
// Up to MAX_STATIONS (6) stations can be defined in the config
// (see GameConfig TaskStation1..6). At match start, activate()
// takes the first N defined stations, where N is the scaling
// table for this lobby size (3-4 animals: 4 stations, need 3;
// 5-6: 5, need 4; 7-8: 6, need 5). The rest stay INACTIVE that
// match — an animal standing at one is told it is not active.
// If FEWER stations are defined than the table wants, the match
// still starts with what exists (and the log says so loudly):
// refusing to start would block every test until all 6 stations
// are placed, and the meter-full number is still the table's
// number — so with too few stations the meter can never fill.
// That is a setup problem, not a crash: define all 6 stations.
//
// POINTS:
// A completed station banks PointsPerTask (50) to the animal who
// landed the finishing hit, immediately — bank-as-you-go, as the
// plan says. Points live in a per-match map, cleared by the next
// activate(). The end-screen recap is a later piece; it will
// read pointsSnapshot(). Dummies never get here: HaywireGame
// refuses dummy presses before they reach this class, and
// WorldBridge never reports a dummy standing at a station.
//
// THREADING:
// Every method here is synchronized. The tick runs on the timer
// thread, presses come from command / event threads, and station
// presence is updated by the world poll — all three can happen at
// once, and a half-updated station would be a confusing bug.
public final class TaskManager {

    // How many stations can be defined at most: 6, the number the
    // scaling table wants for the biggest lobby (7-8 animals).
    // GameConfig has six TaskStation slots to match — if one of
    // these two numbers ever changes, change the other too.
    public static final int MAX_STATIONS = 6;

    // Suggested flavour names for stations, in slot order. The
    // setup command (/haywiretask add) uses these as the automatic
    // name when the operator does not give one — they are the
    // examples from the plan, so a test farm can be built without
    // inventing names. An operator can always give their own name
    // with --name= instead.
    public static final String[] DEFAULT_NAMES = {
            "rusty barn latch",
            "chew through hay rope",
            "pry loose floorboard",
            "crank feed winch",
            "topple feed cart",
            "peck coop padlock",
            "scratch under fence"
    };

    // The skill-check cycle, in ticks (seconds). A station waits
    // this long after work starts (or after a press) before the
    // window opens, and the window then stays open this long.
    // 3 idle + 2 open means a press is possible about every 5
    // seconds per station — fast enough to feel responsive, slow
    // enough that the chat prompt can be read. These are constants,
    // not config: changing the feel of the skill-check is a code
    // decision for now, not a server-owner tweak.
    public static final int WINDOW_IDLE_TICKS = 3;
    public static final int WINDOW_OPEN_TICKS = 2;

    // What a press did. WorldBridge turns each one into the right
    // chat message for the player who pressed.
    public enum PressOutcome {
        // The window was open: a good hit. hits is the station's
        // new hit count; the station may also have completed.
        GOOD_HIT,
        // The window was open and this hit finished the station.
        // The animal earned PointsPerTask, banked immediately.
        COMPLETED,
        // The window was open, this hit finished the station, and
        // that filled the damage meter. Same as COMPLETED, plus
        // the meter is now full.
        METER_FULL,
        // The window was closed: a miss. The station lost one hit
        // (never below 0) and the farmer was alerted.
        MISS,
        // This press was ignored because the player pressed twice
        // in the same tick (faster than the clock can tell apart).
        // No penalty, no message — the first press already counted.
        TOO_SOON,
        // The player is not standing at any active station.
        NOT_AT_STATION,
        // The player is standing at a station that is not active
        // in this match (defined, but beyond the scaling table).
        STATION_INACTIVE,
        // The station is already finished — completed stations
        // cannot be redone in V1.
        STATION_COMPLETED,
        // The match is not PLAYING, so tasks are locked (LOBBY,
        // SCRAMBLE, or after the match ended). No penalty.
        NOT_PLAYING,
        // The presser is the farmer — only animals do tasks.
        FARMER,
        // The presser is penned — penned animals wait for a rescue,
        // they cannot do tasks.
        PENNED,
        // The presser is a test dummy — dummies do nothing
        // in-game and earn no points, ever.
        DUMMY,
        // The presser is not an animal in this match.
        NOT_IN_MATCH
    }

    // What press() returns: the outcome, plus the numbers the chat
    // message needs. stationName is "" when there is no station
    // (NOT_AT_STATION). points is the points just earned (0 except
    // on COMPLETED / METER_FULL). completed / needed are the
    // damage-meter numbers after this press.
    public record PressResult(PressOutcome outcome, int stationIndex, String stationName,
                              int hits, int hitsNeeded, int points,
                              int completed, int needed) {
    }

    // What kind of task a station runs. V1 has exactly one:
    // the timed press. Final release (Alayna, 2026-12-11):
    // different task types, each with its own custom model,
    // and interacting with the model triggers that type's
    // minigame. Adding a type = a new value here + its press
    // handling + its model id; station scaling does not change.
    public enum TaskType {
        TIMED_PRESS
    }

    // What WorldBridge needs to know about a station to draw it in
    // chat and to check positions: its slot, its name, whether it
    // is live this match, whether it is finished, and its hits.
    // x / y / z are the station's position on the farm.
    public record StationView(int index, String name, double x, double y, double z,
                              boolean active, boolean completed, int hits, int hitsNeeded,
                              boolean windowOpen, TaskType type, boolean hasSign) {
    }

    // One station's live state. name / x / y / z come from the
    // config at activate(); everything else is this match only.
    private static final class Station {
        final int index;
        final String name;
        final double x;
        final double y;
        final double z;
        boolean active;
        int hits;
        boolean completed;
        // Who is standing at this station right now (player ids).
        // Replaced whole by setWorkers() on every world poll.
        Set<String> workers = new HashSet<>();
        // Skill-check cycle: ticks since the current phase started,
        // and whether the window is open right now. The cycle only
        // advances while someone is working the station — an empty
        // station sits idle with its window closed.
        int phaseTicks;
        boolean windowOpen;
        // The last tick anyone pressed at this station. Two presses
        // in the same tick are the same press to the clock — the
        // second one is ignored instead of counted as a miss.
        // (This is per-STATION, not per-player: two animals can
        // work one station together, and the second animal
        // pressing in the same second as the first must not be
        // punished for a window the first press just closed.)
        long lastPressTick = -1;

        Station(int index, String name, double x, double y, double z) {
            this.index = index;
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private final GameConfig config;
    private final Consumer<String> log;

    // The stations defined in the config, in slot order. Empty
    // until activate() runs at match start; cleared by reset().
    private final List<Station> stations = new ArrayList<>();

    // How many completed stations fill the meter this match (the
    // scaling table's "need" number), and how many are completed.
    private int needed;
    private int completedCount;
    private boolean meterFull;

    // Points banked this match, player id -> points. Cleared by
    // the next activate(). Only ever grows by PointsPerTask, on a
    // completed station, for the animal who landed the last hit.
    private final Map<String, Integer> points = new HashMap<>();

    // The match clock, in ticks (seconds) since activate(). Only
    // used for the per-station double-press guard (each station
    // keeps its own lastPressTick).
    private long tickCount;

    public TaskManager(GameConfig config, Consumer<String> log) {
        this.config = config;
        this.log = log;
    }

    // Match start: build the stations from the config and decide
    // which ones are live. animalCount is the number of animals
    // in this match (not counting the farmer). Points are cleared:
    // a new match means a new points tally.
    public synchronized void activate(int animalCount) {
        stations.clear();
        points.clear();
        tickCount = 0;
        completedCount = 0;
        meterFull = false;
        int wantActive = config.taskStationsForAnimalCount(animalCount);
        needed = config.tasksNeededForAnimalCount(animalCount);
        int defined = config.definedTaskStationCount();
        for (int slot = 1; slot <= MAX_STATIONS; slot++) {
            if (!config.isTaskStationSet(slot)) {
                continue;
            }
            org.joml.Vector3d at = config.taskStationPosition(slot);
            Station station = new Station(slot, config.taskStationName(slot),
                    at.x(), at.y(), at.z());
            // Live stations are the FIRST N defined ones, in slot
            // order. A station past N is defined but inactive.
            station.active = stations.size() < wantActive;
            stations.add(station);
        }
        if (defined < wantActive) {
            log.accept("Haywire tasks: only " + defined + " station(s) defined, but "
                    + wantActive + " are wanted for " + animalCount
                    + " animals — define more with /haywiretask add, or the damage meter can never fill.");
        }
        long active = stations.stream().filter(station -> station.active).count();
        log.accept("Haywire tasks: " + active + " station(s) active, need " + needed
                + " completed to fill the damage meter.");
        for (Station station : stations) {
            if (station.active) {
                log.accept("Haywire tasks: station " + station.index + " \"" + station.name + "\" is active.");
            }
        }
    }

    // Match end: forget the stations (their windows, hits and
    // workers), but KEEP the points — the end screen (a later
    // piece) still needs to read them after the match ends.
    // The next activate() clears the points when a new match starts.
    public synchronized void reset() {
        stations.clear();
        needed = 0;
        completedCount = 0;
        meterFull = false;
    }

    // A FULL reset: forget everything, points included. Used
    // when the whole task system needs to start from nothing
    // (for example, if a future piece adds a manual reset).
    // NOTE: startLobby() deliberately does NOT call this — the
    // points tally must survive the match end so the end screen
    // can read it, and the next activate() clears it instead.
    public synchronized void resetAll() {
        reset();
        points.clear();
    }

    // How many stations are defined in the config right now
    // (regardless of whether a match is running).
    public synchronized int definedStationCount() {
        return config.definedTaskStationCount();
    }

    // A read-only view of this match's stations, for the world
    // side (position checks, chat messages) and for /haywiretask
    // list. A copy, so callers cannot change a station by accident.
    public synchronized List<StationView> stations() {
        List<StationView> views = new ArrayList<>();
        for (Station station : stations) {
            views.add(new StationView(station.index, station.name, station.x, station.y, station.z,
                    station.active, station.completed, station.hits,
                    config.taskHitsToComplete, station.windowOpen,
                    TaskType.TIMED_PRESS, config.taskStationHasSign(station.index)));
        }
        return views;
    }

    // The station at this slot (1-based), or null if no station is
    // defined there. Used by the world poll to find a station by
    // the index it already knows.
    public synchronized StationView stationByIndex(int index) {
        for (Station station : stations) {
            if (station.index == index) {
                return new StationView(station.index, station.name, station.x, station.y, station.z,
                        station.active, station.completed, station.hits,
                        config.taskHitsToComplete, station.windowOpen,
                        TaskType.TIMED_PRESS, config.taskStationHasSign(station.index));
            }
        }
        return null;
    }

    // How many stations are completed, how many are needed, and
    // whether the meter is full — the damage-meter numbers.
    public synchronized int completedCount() {
        return completedCount;
    }

    public synchronized int neededCount() {
        return needed;
    }

    public synchronized boolean isMeterFull() {
        return meterFull;
    }

    // Points one player has banked this match (0 if none), and the
    // whole tally, for the end screen (a later piece).
    public synchronized int pointsFor(String playerId) {
        return points.getOrDefault(playerId, 0);
    }

    public synchronized Map<String, Integer> pointsSnapshot() {
        return Map.copyOf(points);
    }

    // Bank points for a player right now, for something that is
    // not a task — penning an animal (+PointsPerPen, banked by
    // HaywireGame when a pen lands). The end screen (a later
    // piece) reads the same tally, so pen points and task points
    // live in one place. Dummies must never get here: the caller
    // checks isDummy() first, exactly like pressTask() does for
    // task points.
    public synchronized void bankPoints(String playerId, int amount) {
        if (playerId == null || amount <= 0) {
            return;
        }
        points.merge(playerId, amount, Integer::sum);
    }

    // The world poll calls this once a second for every active
    // station, with the players standing at it right now (possibly
    // empty). The set is REPLACED whole — the poll is the truth
    // about who is there, so a stale entry can never linger.
    public synchronized void setWorkers(int stationIndex, Set<String> playerIds) {
        for (Station station : stations) {
            if (station.index != stationIndex) {
                continue;
            }
            boolean wasEmpty = station.workers.isEmpty();
            station.workers = new HashSet<>(playerIds);
            if (!station.workers.isEmpty() && wasEmpty && !station.completed) {
                // Work just started: restart the cycle from idle,
                // so the first window opens after the idle wait
                // instead of instantly.
                station.phaseTicks = 0;
                station.windowOpen = false;
            }
            if (station.workers.isEmpty()) {
                // Nobody is working it any more: the window closes
                // and the cycle resets, so the next animal starts
                // from the idle wait again.
                station.phaseTicks = 0;
                station.windowOpen = false;
            }
            return;
        }
    }

    // One second passes, in PLAYING only (HaywireGame only calls
    // this while PLAYING — tasks are locked in every other state).
    // Advances every worked station's skill-check cycle and returns
    // the events the world side needs to show: a window opening
    // (show the prompt) and a window closing unpressed (hide it).
    public synchronized List<TaskEvent> tick() {
        tickCount++;
        List<TaskEvent> events = new ArrayList<>();
        for (Station station : stations) {
            if (!station.active || station.completed || station.workers.isEmpty()) {
                continue;
            }
            station.phaseTicks++;
            if (!station.windowOpen && station.phaseTicks >= WINDOW_IDLE_TICKS) {
                // The idle wait is over: the window opens.
                station.windowOpen = true;
                station.phaseTicks = 0;
                events.add(TaskEvent.windowOpened(station.index, station.name,
                        completedCount, needed));
            } else if (station.windowOpen && station.phaseTicks >= WINDOW_OPEN_TICKS) {
                // The window's time is up and nobody pressed: it
                // closes with no penalty. A miss only happens when
                // someone actually presses at the wrong moment.
                // The event tells the world side to hide the
                // on-screen prompt for this station's workers.
                station.windowOpen = false;
                station.phaseTicks = 0;
                events.add(TaskEvent.windowClosed(station.index, station.name,
                        completedCount, needed));
            }
        }
        return events;
    }

    // A player pressed the skill-check. Returns what happened, so
    // the world side can message the player (and, on a miss, the
    // farmer). The caller (HaywireGame) has already checked that
    // the match is PLAYING, the presser is an animal in this match,
    // and the presser is not a dummy — this method only judges
    // the press against the station the player is working.
    public synchronized PressResult press(String playerId) {
        // Which station is this player working? The first active
        // one they are standing at. (A player can only stand at
        // one station at a time — the zones do not overlap in any
        // sane map, and if they did, the lowest slot wins.)
        Station at = null;
        for (Station station : stations) {
            if (station.workers.contains(playerId)) {
                at = station;
                break;
            }
        }
        if (at == null) {
            return new PressResult(PressOutcome.NOT_AT_STATION, -1, "",
                    0, config.taskHitsToComplete, 0, completedCount, needed);
        }
        if (!at.active) {
            return new PressResult(PressOutcome.STATION_INACTIVE, at.index, at.name,
                    at.hits, config.taskHitsToComplete, 0, completedCount, needed);
        }
        if (at.completed) {
            return new PressResult(PressOutcome.STATION_COMPLETED, at.index, at.name,
                    at.hits, config.taskHitsToComplete, 0, completedCount, needed);
        }
        // Double-press guard: two presses at the same station in
        // the same tick are the same press to the clock. Ignore the
        // second one entirely — no hit, no miss, no penalty. This
        // is per-STATION, not per-player: two animals can work one
        // station together, and the second animal pressing in the
        // same second as the first must not be punished for a
        // window the first press just closed.
        if (at.lastPressTick == tickCount) {
            return new PressResult(PressOutcome.TOO_SOON, at.index, at.name,
                    at.hits, config.taskHitsToComplete, 0, completedCount, needed);
        }
        at.lastPressTick = tickCount;
        // Judge the press against the window as it was BEFORE this
        // press: read it first, THEN close the window and restart
        // the cycle. (One press per window, good or bad — and
        // reading the flag after closing it would make every press
        // look like a miss, which is exactly the bug this order
        // avoids. The test harness covers it: a press in an open
        // window must come back GOOD_HIT.)
        boolean wasWindowOpen = at.windowOpen;
        at.windowOpen = false;
        at.phaseTicks = 0;
        if (!wasWindowOpen) {
            // MISS: pressed at the wrong moment. Lose one hit,
            // never below 0, and the farmer hears the noise.
            at.hits = Math.max(0, at.hits - 1);
            return new PressResult(PressOutcome.MISS, at.index, at.name,
                    at.hits, config.taskHitsToComplete, 0, completedCount, needed);
        }
        // GOOD HIT: one more hit towards finishing this station.
        at.hits++;
        if (at.hits < config.taskHitsToComplete) {
            return new PressResult(PressOutcome.GOOD_HIT, at.index, at.name,
                    at.hits, config.taskHitsToComplete, 0, completedCount, needed);
        }
        // STATION COMPLETE: it cannot be redone, and the animal
        // who landed the last hit banks PointsPerTask right now.
        at.completed = true;
        completedCount++;
        int earned = config.pointsPerTask;
        points.merge(playerId, earned, Integer::sum);
        if (completedCount >= needed) {
            meterFull = true;
            return new PressResult(PressOutcome.METER_FULL, at.index, at.name,
                    at.hits, config.taskHitsToComplete, earned, completedCount, needed);
        }
        return new PressResult(PressOutcome.COMPLETED, at.index, at.name,
                at.hits, config.taskHitsToComplete, earned, completedCount, needed);
    }
}
