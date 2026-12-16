package com.shatterpointstudio.haywire.game;

import com.shatterpointstudio.haywire.config.GameConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
// (WorldBridge) tells this class who right-clicked a sign, who
// walked away and when someone presses, and this class hands
// back TaskEvents for the world side to turn into chat/HUD.
// Keeping it pure means the test harness can play whole matches
// against it without a server.
//
// THE TASK, DbD-style (Alayna, 2026-12-11):
//   - Right-click a station sign to START working on it. Then
//     PRESS NOW skill-check windows open for you: press F in
//     the window for a good hit. 3 good hits (config) finish
//     the station. A miss loses one hit (never below 0) and
//     makes noise that alerts the farmer.
//   - Leave and come back: progress STAYS on the station.
//     Walking away frees your worker slot; right-click again
//     later to resume where the station left off.
//   - Two animals can work one station at the same time
//     (config TaskMaxWorkers, default 2), like Dead by
//     Daylight generators. Progress is SHARED, but each
//     worker gets their OWN skill-check windows, staggered so
//     they do not open in the same second. A third animal is
//     told the station is full. One animal cannot work two
//     stations at once.
//   - The farmer can mess a station up while nobody is working
//     it: right-click it to knock hits off (config
//     TaskFarmerRegressHits, default 1), with a per-station
//     cooldown (default 10s). A completed station is safe.
//   - Each completed station adds 1 to the damage meter. When
//     the completed count reaches the number needed for this
//     lobby size, the meter is full and the exit gates become
//     ready (gates themselves are a later piece).
//
// SCALING — which stations are live this match:
// Up to MAX_STATIONS (6) stations can be defined in the config.
// At match start, activate() takes the first N defined
// stations, where N is the scaling table for this lobby size
// (3-4 animals: 4 stations, need 3; 5-6: 5, need 4; 7-8: 6,
// need 5). The rest stay INACTIVE that match. If FEWER
// stations are defined than the table wants, the match still
// starts with what exists (and the log says so loudly).
//
// POINTS:
// A completed station banks PointsPerTask (50) to the animal
// who landed the finishing hit, immediately. Points live in a
// per-match map, cleared by the next activate(). Dummies never
// get here: HaywireGame refuses dummy actions before they
// reach this class.
//
// THREADING:
// Every method here is synchronized. The tick runs on the timer
// thread, presses/right-clicks come from event threads, and
// the world poll reports who walked away — all three can
// happen at once, and a half-updated station would be a
// confusing bug.
public final class TaskManager {

    public static final int MAX_STATIONS = 6;

    // Suggested flavour names for stations, in slot order (the
    // plan's examples). /haywiretask add uses these when the
    // operator does not give a name with --name=.
    public static final String[] DEFAULT_NAMES = {
            "rusty barn latch",
            "chew through hay rope",
            "pry loose floorboard",
            "crank feed winch",
            "topple feed cart",
            "peck coop padlock",
            "scratch under fence"
    };

    // The skill-check cycle, in ticks (seconds), per worker:
    // wait this long after starting (or after a press) before
    // the window opens, and the window stays open this long.
    public static final int WINDOW_IDLE_TICKS = 3;
    public static final int WINDOW_OPEN_TICKS = 2;

    // What a press did. WorldBridge turns each one into the
    // right chat message for the player who pressed.
    public enum PressOutcome {
        GOOD_HIT, COMPLETED, METER_FULL, MISS, TOO_SOON,
        NOT_AT_STATION, STATION_INACTIVE, STATION_COMPLETED,
        NOT_PLAYING, FARMER, PENNED, DUMMY, NOT_IN_MATCH
    }

    public record PressResult(PressOutcome outcome, int stationIndex, String stationName,
                              int hits, int hitsNeeded, int points,
                              int completed, int needed) {
    }

    // What a right-click "start working" did.
    public enum StartOutcome {
        STARTED, ALREADY_WORKING, STATION_FULL, WORKING_ELSEWHERE,
        STATION_INACTIVE, STATION_COMPLETED, NOT_FOUND,
        NOT_PLAYING, FARMER, PENNED, CARRIED, DUMMY, NOT_IN_MATCH
    }

    public record StartResult(StartOutcome outcome, int stationIndex, String stationName,
                              int hits, int hitsNeeded, int workerCount) {
    }

    // What a farmer right-click "mess it up" did.
    public enum RegressOutcome {
        REGRESSED, NO_PROGRESS, WORKERS_PRESENT, ON_COOLDOWN,
        STATION_INACTIVE, STATION_COMPLETED, NOT_FOUND,
        NOT_PLAYING, NOT_FARMER, DUMMY, NOT_IN_MATCH
    }

    public record RegressResult(RegressOutcome outcome, int stationIndex, String stationName,
                                int hitsBefore, int hitsAfter, int hitsNeeded,
                                int cooldownSecondsLeft) {
    }

    // What kind of task a station runs. V1: the timed press.
    // Final release: different types, each with its own model.
    public enum TaskType {
        TIMED_PRESS
    }

    // What WorldBridge needs about a station. windowOpen means
    // at least one worker's window is open right now.
    public record StationView(int index, String name, double x, double y, double z,
                              boolean active, boolean completed, int hits, int hitsNeeded,
                              boolean windowOpen, TaskType type, boolean hasSign,
                              int workerCount) {
    }

    // One worker's own skill-check cycle at a station.
    private static final class Worker {
        int phaseTicks;
        boolean windowOpen;
        long lastPressTick = -1;

        Worker(int startPhaseTicks) {
            this.phaseTicks = startPhaseTicks;
        }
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
        // Who is working this station right now (right-clicked
        // and still here), in join order. Capped by config.
        final Map<String, Worker> workers = new LinkedHashMap<>();
        // Tick when the farmer last messed this station up, for
        // the regress cooldown. -1 = never.
        long lastRegressTick = -1;

        Station(int index, String name, double x, double y, double z) {
            this.index = index;
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        boolean anyWindowOpen() {
            for (Worker worker : workers.values()) {
                if (worker.windowOpen) {
                    return true;
                }
            }
            return false;
        }
    }

    private final GameConfig config;
    private final Consumer<String> log;
    private final List<Station> stations = new ArrayList<>();
    private int needed;
    private int completedCount;
    private boolean meterFull;
    private final PointsLedger points = new PointsLedger();
    private long tickCount;

    public TaskManager(GameConfig config, Consumer<String> log) {
        this.config = config;
        this.log = log;
    }

    // Match start: build the stations from the config and decide
    // which ones are live. Points are cleared for the new match.
    public synchronized void activate(int animalCount) {
        stations.clear();
        points.clear();
        tickCount = 0;
        completedCount = 0;
        meterFull = false;
        int wantActive = config.taskStationsForAnimalCount(animalCount);
        needed = config.tasksNeededForAnimalCount(animalCount);
        int defined = config.definedTemplateTaskStationCount();
        for (int slot = 1; slot <= MAX_STATIONS; slot++) {
            if (!config.isTemplateTaskStationSet(slot)) {
                continue;
            }
            org.joml.Vector3d at = config.templateTaskStationPosition(slot);
            Station station = new Station(slot, config.templateTaskStationName(slot),
                    at.x(), at.y(), at.z());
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

    // Match end: forget the stations, KEEP the points for the
    // end screen. The next activate() clears the points.
    public synchronized void reset() {
        stations.clear();
        needed = 0;
        completedCount = 0;
        meterFull = false;
    }

    public synchronized void resetAll() {
        reset();
        points.clear();
    }

    public synchronized int definedStationCount() {
        return config.definedTemplateTaskStationCount();
    }

    private StationView viewOf(Station station) {
        return new StationView(station.index, station.name, station.x, station.y, station.z,
                station.active, station.completed, station.hits,
                config.taskHitsToComplete, station.anyWindowOpen(),
                TaskType.TIMED_PRESS, config.templateTaskStationHasSign(station.index),
                station.workers.size());
    }

    public synchronized List<StationView> stations() {
        List<StationView> views = new ArrayList<>();
        for (Station station : stations) {
            views.add(viewOf(station));
        }
        return views;
    }

    public synchronized StationView stationByIndex(int index) {
        Station station = find(index);
        return station == null ? null : viewOf(station);
    }

    private Station find(int index) {
        for (Station station : stations) {
            if (station.index == index) {
                return station;
            }
        }
        return null;
    }

    public synchronized int completedCount() {
        return completedCount;
    }

    public synchronized int neededCount() {
        return needed;
    }

    public synchronized boolean isMeterFull() {
        return meterFull;
    }
    // TEST ONLY: fill meter instantly. Returns true if changed.
    public synchronized boolean fillMeterForTest() {
        if (meterFull || needed <= 0) return false;
        completedCount = needed; meterFull = true;
        for (Station st : stations) { st.completed = true; st.workers.clear(); }
        return true;
    }

    public synchronized int pointsFor(String playerId) {
        return points.totalFor(playerId);
    }

    public synchronized Map<String, Integer> pointsSnapshot() {
        return points.totalsSnapshot();
    }

    public PointsLedger pointsLedger() {
        return points;
    }

    // Bank points by category (pen, escape, rescue, ...).
    // Dummies must never earn: caller checks, ledger refuses.
    public synchronized void bankPoints(String playerId,
                                        PointsLedger.Category category, int amount) {
        if (amount > 0) {
            points.bank(playerId, category, amount);
        }
    }

    // --- Working a station (right-click to start) ---

    public synchronized boolean isWorking(String playerId) {
        return workingStationIndex(playerId) > 0;
    }

    // Slot of the station this player is working, or -1.
    public synchronized int workingStationIndex(String playerId) {
        if (playerId == null) {
            return -1;
        }
        for (Station station : stations) {
            if (station.workers.containsKey(playerId)) {
                return station.index;
            }
        }
        return -1;
    }

    public synchronized Set<String> workersOf(int stationIndex) {
        Station station = find(stationIndex);
        return station == null ? Set.of() : Set.copyOf(station.workers.keySet());
    }

    // Right-click start. HaywireGame has already checked role /
    // state / dummy; this judges the station itself. The second
    // worker's cycle is staggered by one tick so the two
    // PRESS NOW windows do not land in the same second.
    public synchronized StartResult startWork(String playerId, int stationIndex) {
        Station station = find(stationIndex);
        if (station == null) {
            return new StartResult(StartOutcome.NOT_FOUND, stationIndex, "",
                    0, config.taskHitsToComplete, 0);
        }
        StartResult base = new StartResult(StartOutcome.STARTED, station.index, station.name,
                station.hits, config.taskHitsToComplete, station.workers.size());
        if (!station.active) {
            return withOutcome(base, StartOutcome.STATION_INACTIVE);
        }
        if (station.completed) {
            return withOutcome(base, StartOutcome.STATION_COMPLETED);
        }
        if (station.workers.containsKey(playerId)) {
            return withOutcome(base, StartOutcome.ALREADY_WORKING);
        }
        if (isWorking(playerId)) {
            return withOutcome(base, StartOutcome.WORKING_ELSEWHERE);
        }
        if (station.workers.size() >= config.taskMaxWorkers) {
            return withOutcome(base, StartOutcome.STATION_FULL);
        }
        int stagger = Math.min(station.workers.size(), WINDOW_IDLE_TICKS - 1);
        station.workers.put(playerId, new Worker(stagger));
        return new StartResult(StartOutcome.STARTED, station.index, station.name,
                station.hits, config.taskHitsToComplete, station.workers.size());
    }

    private StartResult withOutcome(StartResult base, StartOutcome outcome) {
        return new StartResult(outcome, base.stationIndex(), base.stationName(),
                base.hits(), base.hitsNeeded(), base.workerCount());
    }

    // Stop working (walked away, grabbed, penned, match end).
    // Progress stays on the station. Returns the slot left, -1.
    public synchronized int stopWork(String playerId) {
        if (playerId == null) {
            return -1;
        }
        for (Station station : stations) {
            if (station.workers.remove(playerId) != null) {
                return station.index;
            }
        }
        return -1;
    }

    public synchronized void stopAllWorkers() {
        for (Station station : stations) {
            station.workers.clear();
        }
    }

    // Farmer messes a station up (right-click while nobody is
    // working it). Knocks hits off, starts the cooldown.
    public synchronized RegressResult regress(int stationIndex) {
        Station station = find(stationIndex);
        if (station == null) {
            return new RegressResult(RegressOutcome.NOT_FOUND, stationIndex, "",
                    0, 0, config.taskHitsToComplete, 0);
        }
        int before = station.hits;
        if (!station.active) {
            return new RegressResult(RegressOutcome.STATION_INACTIVE, station.index, station.name,
                    before, before, config.taskHitsToComplete, 0);
        }
        if (station.completed) {
            return new RegressResult(RegressOutcome.STATION_COMPLETED, station.index, station.name,
                    before, before, config.taskHitsToComplete, 0);
        }
        if (!station.workers.isEmpty()) {
            return new RegressResult(RegressOutcome.WORKERS_PRESENT, station.index, station.name,
                    before, before, config.taskHitsToComplete, 0);
        }
        if (before <= 0) {
            return new RegressResult(RegressOutcome.NO_PROGRESS, station.index, station.name,
                    before, before, config.taskHitsToComplete, 0);
        }
        long cooldown = config.taskFarmerRegressCooldownSeconds;
        if (station.lastRegressTick >= 0 && tickCount - station.lastRegressTick < cooldown) {
            int left = (int) (cooldown - (tickCount - station.lastRegressTick));
            return new RegressResult(RegressOutcome.ON_COOLDOWN, station.index, station.name,
                    before, before, config.taskHitsToComplete, left);
        }
        station.hits = Math.max(0, before - config.taskFarmerRegressHits);
        station.lastRegressTick = tickCount;
        return new RegressResult(RegressOutcome.REGRESSED, station.index, station.name,
                before, station.hits, config.taskHitsToComplete, 0);
    }

    // One second passes, in PLAYING only. Advances every
    // worker's own skill-check cycle; events name the worker.
    public synchronized List<TaskEvent> tick() {
        tickCount++;
        List<TaskEvent> events = new ArrayList<>();
        for (Station station : stations) {
            if (!station.active || station.completed) {
                continue;
            }
            for (Map.Entry<String, Worker> entry : station.workers.entrySet()) {
                Worker worker = entry.getValue();
                worker.phaseTicks++;
                if (!worker.windowOpen && worker.phaseTicks >= WINDOW_IDLE_TICKS) {
                    worker.windowOpen = true;
                    worker.phaseTicks = 0;
                    events.add(TaskEvent.windowOpened(station.index, station.name,
                            entry.getKey(), completedCount, needed, station.hits));
                } else if (worker.windowOpen && worker.phaseTicks >= WINDOW_OPEN_TICKS) {
                    // Unpressed window closes, no penalty.
                    worker.windowOpen = false;
                    worker.phaseTicks = 0;
                    events.add(TaskEvent.windowClosed(station.index, station.name,
                            entry.getKey(), completedCount, needed, station.hits));
                }
            }
        }
        return events;
    }

    // A worker pressed F. Judged against THEIR OWN window.
    // HaywireGame checked state/role/dummy already.
    public synchronized PressResult press(String playerId) {
        Station at = null;
        Worker worker = null;
        for (Station station : stations) {
            Worker found = station.workers.get(playerId);
            if (found != null) {
                at = station;
                worker = found;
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
        // Double-press guard, per worker: F is both vanilla Use
        // and the Haywire_Press action, so one physical press
        // can arrive twice. The second arrival in the same tick
        // is ignored, never a miss. (A teammate's press is a
        // different worker with their own window — no clash.)
        if (worker.lastPressTick == tickCount) {
            return new PressResult(PressOutcome.TOO_SOON, at.index, at.name,
                    at.hits, config.taskHitsToComplete, 0, completedCount, needed);
        }
        worker.lastPressTick = tickCount;
        boolean wasWindowOpen = worker.windowOpen;
        worker.windowOpen = false;
        worker.phaseTicks = 0;
        if (!wasWindowOpen) {
            at.hits = Math.max(0, at.hits - 1);
            return new PressResult(PressOutcome.MISS, at.index, at.name,
                    at.hits, config.taskHitsToComplete, 0, completedCount, needed);
        }
        at.hits++;
        if (at.hits < config.taskHitsToComplete) {
            return new PressResult(PressOutcome.GOOD_HIT, at.index, at.name,
                    at.hits, config.taskHitsToComplete, 0, completedCount, needed);
        }
        // Complete: everybody stops working it, finisher banks.
        at.completed = true;
        at.workers.clear();
        completedCount++;
        int earned = config.pointsPerTask;
        points.bank(playerId, PointsLedger.Category.TASK, earned);
        if (completedCount >= needed) {
            meterFull = true;
            return new PressResult(PressOutcome.METER_FULL, at.index, at.name,
                    at.hits, config.taskHitsToComplete, earned, completedCount, needed);
        }
        return new PressResult(PressOutcome.COMPLETED, at.index, at.name,
                at.hits, config.taskHitsToComplete, earned, completedCount, needed);
    }
}
