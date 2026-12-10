package com.shatterpointstudio.haywire.config;

// GameConfig — the main game's settings, in code form.
// ====================================================
// BEGINNER NOTE — what is this file?
// The numbers that control the game live in a text file called
// config.yml (in src/main/resources). Players and server owners can
// change those numbers without touching any Java code.
//
// This class is the Java version of that file: one field (variable)
// per setting, so the rest of the code can read e.g.
//   config.timerMinutes
// instead of having to dig the number out of the text file itself.
//
// WHY a separate class? If a setting's name changes, we only have to
// change it in two places — here and in config.yml — instead of
// hunting through every game file. It also means a typo in a number
// is caught in one obvious place.
//
// STATUS: scaffold only. These fields hold the plan's locked numbers
// as defaults, but nothing loads config.yml into them yet. That
// loading step is a later task, and it will use Hytale's config API
// once we have verified exactly how it works in 0.7.7. We are NOT
// inventing a config-loading call here — that would be fake code.
public final class GameConfig {

    // How long a match lasts, in minutes.
    // From config.yml: timer_minutes. Default: 10. Locked in the plan.
    public int timerMinutes = 10;

    // How many animals are needed to start a game.
    // From config.yml: min_animals. Default: 3.
    public int minAnimals = 3;

    // How many animals can be in a game at most.
    // From config.yml: max_animals. Default: 8.
    public int maxAnimals = 8;

    // How long the scramble lasts, in seconds, before the farmer is released.
    // From config.yml: scramble_seconds. Default: 15.
    public int scrambleSeconds = 15;

    // How long a teammate must hold interact on a pen to rescue a penned animal, in seconds.
    // From config.yml: rescue_hold_seconds. Default: 5.
    public int rescueHoldSeconds = 5;

    // How long the lobby countdown lasts, in seconds, once enough players are queued.
    // From config.yml: lobby_countdown_seconds. Default: 60.
    public int lobbyCountdownSeconds = 60;

// How many seconds the lobby countdown jumps to when the lobby fills to max players.
    // From config.yml: lobby_countdown_full_seconds. Default: 10.
    public int lobbyCountdownFullSeconds = 10;

    // How many task stations are on the map, and how many tasks must be
    // completed to fill the damage meter, for each lobby size.
    // These six numbers are the scaling table from the plan:
    //   3-4 animals -> 4 stations, need 3 completed
    //   5-6 animals -> 5 stations, need 4 completed
    //   7-8 animals -> 6 stations, need 5 completed
    // They live here (not in ChickenConfig) because they depend on the
    // whole lobby, not on one animal.
    // From config.yml: task_stations_3_to_4_animals. Default: 4.
    public int taskStations3To4Animals = 4;
    // From config.yml: tasks_needed_3_to_4_animals. Default: 3.
    public int tasksNeeded3To4Animals = 3;
    // From config.yml: task_stations_5_to_6_animals. Default: 5.
    public int taskStations5To6Animals = 5;
    // From config.yml: tasks_needed_5_to_6_animals. Default: 4.
    public int tasksNeeded5To6Animals = 4;
    // From config.yml: task_stations_7_to_8_animals. Default: 6.
    public int taskStations7To8Animals = 6;
    // From config.yml: tasks_needed_7_to_8_animals. Default: 5.
    public int tasksNeeded7To8Animals = 5;

    // How many good timed hits it takes to finish one task station.
    // From config.yml: task_hits_to_complete. Default: 3.
    // (May be revisited if it feels bad in game — see the plan.)
    public int taskHitsToComplete = 3;

    // How many successful struggle skill-checks in a row it takes for a
    // carried animal to break free. A failed check resets progress to 0.
    // From config.yml: struggle_hits_to_break_free. Default: 4.
    public int struggleHitsToBreakFree = 4;

    // Points earned for finishing one task. Draft for now, revisit later.
    // From config.yml: points_per_task. Default: 50.
    public int pointsPerTask = 50;

    // Points earned for escaping through an exit gate. Draft for now.
    // From config.yml: points_per_escape. Default: 100.
    public int pointsPerEscape = 100;

    // Points earned by the farmer for penning one animal. Draft for now.
    // From config.yml: points_per_pen. Default: 100.
    public int pointsPerPen = 100;

    // Small consolation points for a penned animal at the end of a game,
    // so losing sucks less. Draft for now.
    // From config.yml: points_consolation_penned. Default: 25.
    public int pointsConsolationPenned = 25;
}
