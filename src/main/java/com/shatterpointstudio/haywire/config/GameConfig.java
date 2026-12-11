package com.shatterpointstudio.haywire.config;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;

import org.joml.Vector3d;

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
// HOW THE LIVE CONFIG WORKS (verified against the real 0.8.0 JAR):
// Hytale does NOT read config.yml directly. Hytale's own config
// system reads and writes JSON files, through the CODEC below.
//   - CODEC is a BuilderCodec: a list that tells Hytale, for every
//     field, "the JSON key is X, the type is Y, here is how to read
//     it into this field and how to write it back out".
//   - Keys must start with a capital letter in Hytale 0.8.0 —
//     "TimerMinutes", not "timer_minutes". A lowercase key throws
//     an error when the file loads. That is why the JSON keys look
//     different from the snake_case keys in config.yml.
//   - HaywirePlugin registers this codec with Hytale's withConfig()
//     (verified: PluginBase.withConfig(String, BuilderCodec) exists
//     in 0.8.0, and it only works before setup()). Hytale then loads
//     the file during preLoad(), and creates it from these defaults
//     if it does not exist yet.
//   - The live file on the server is config.json, in the plugin's
//     data folder. The commented config.yml in this repo is the
//     human-readable master list of the same numbers — see
//     docs/CONFIG.md for the full explanation and the key-by-key
//     mapping. If you change a number, change it in the live JSON
//     file on the server (and keep config.yml in sync in the repo).
//   - The same pattern is used for ChickenConfig (chicken.json) and
//     FarmerConfig (farmer.json).
//
// The fields below are public on purpose, so the CODEC lambdas and
// the game code can read and write them directly. A beginner reading
// the code can see every setting in one place.
public final class GameConfig {

    // The codec Hytale uses to load and save this config as JSON.
    // Each .append() adds one setting: its JSON key, its type, a
    // "setter" (how to put the loaded value into the field) and a
    // "getter" (how to read the field back out when saving).
    // .add() finishes one field; .build() finishes the whole codec.
    // The field values below are the defaults Hytale uses when the
    // JSON file does not exist yet — they match config.yml exactly.
    public static final BuilderCodec<GameConfig> CODEC = BuilderCodec.builder(GameConfig.class, GameConfig::new)
            .append(new KeyedCodec<>("TimerMinutes", Codec.INTEGER),
                    (config, value) -> config.timerMinutes = value,
                    config -> config.timerMinutes)
            .add()
            .append(new KeyedCodec<>("MinAnimals", Codec.INTEGER),
                    (config, value) -> config.minAnimals = value,
                    config -> config.minAnimals)
            .add()
            .append(new KeyedCodec<>("MaxAnimals", Codec.INTEGER),
                    (config, value) -> config.maxAnimals = value,
                    config -> config.maxAnimals)
            .add()
            .append(new KeyedCodec<>("ScrambleSeconds", Codec.INTEGER),
                    (config, value) -> config.scrambleSeconds = value,
                    config -> config.scrambleSeconds)
            .add()
            .append(new KeyedCodec<>("RescueHoldSeconds", Codec.INTEGER),
                    (config, value) -> config.rescueHoldSeconds = value,
                    config -> config.rescueHoldSeconds)
            .add()
            .append(new KeyedCodec<>("LobbyCountdownSeconds", Codec.INTEGER),
                    (config, value) -> config.lobbyCountdownSeconds = value,
                    config -> config.lobbyCountdownSeconds)
            .add()
            .append(new KeyedCodec<>("LobbyCountdownFullSeconds", Codec.INTEGER),
                    (config, value) -> config.lobbyCountdownFullSeconds = value,
                    config -> config.lobbyCountdownFullSeconds)
            .add()
            .append(new KeyedCodec<>("TaskStations3To4Animals", Codec.INTEGER),
                    (config, value) -> config.taskStations3To4Animals = value,
                    config -> config.taskStations3To4Animals)
            .add()
            .append(new KeyedCodec<>("TasksNeeded3To4Animals", Codec.INTEGER),
                    (config, value) -> config.tasksNeeded3To4Animals = value,
                    config -> config.tasksNeeded3To4Animals)
            .add()
            .append(new KeyedCodec<>("TaskStations5To6Animals", Codec.INTEGER),
                    (config, value) -> config.taskStations5To6Animals = value,
                    config -> config.taskStations5To6Animals)
            .add()
            .append(new KeyedCodec<>("TasksNeeded5To6Animals", Codec.INTEGER),
                    (config, value) -> config.tasksNeeded5To6Animals = value,
                    config -> config.tasksNeeded5To6Animals)
            .add()
            .append(new KeyedCodec<>("TaskStations7To8Animals", Codec.INTEGER),
                    (config, value) -> config.taskStations7To8Animals = value,
                    config -> config.taskStations7To8Animals)
            .add()
            .append(new KeyedCodec<>("TasksNeeded7To8Animals", Codec.INTEGER),
                    (config, value) -> config.tasksNeeded7To8Animals = value,
                    config -> config.tasksNeeded7To8Animals)
            .add()
            .append(new KeyedCodec<>("TaskHitsToComplete", Codec.INTEGER),
                    (config, value) -> config.taskHitsToComplete = value,
                    config -> config.taskHitsToComplete)
            .add()
            .append(new KeyedCodec<>("StruggleHitsToBreakFree", Codec.INTEGER),
                    (config, value) -> config.struggleHitsToBreakFree = value,
                    config -> config.struggleHitsToBreakFree)
            .add()
            .append(new KeyedCodec<>("PointsPerTask", Codec.INTEGER),
                    (config, value) -> config.pointsPerTask = value,
                    config -> config.pointsPerTask)
            .add()
            .append(new KeyedCodec<>("PointsPerEscape", Codec.INTEGER),
                    (config, value) -> config.pointsPerEscape = value,
                    config -> config.pointsPerEscape)
            .add()
            .append(new KeyedCodec<>("PointsPerPen", Codec.INTEGER),
                    (config, value) -> config.pointsPerPen = value,
                    config -> config.pointsPerPen)
            .add()
            .append(new KeyedCodec<>("PointsConsolationPenned", Codec.INTEGER),
                    (config, value) -> config.pointsConsolationPenned = value,
                    config -> config.pointsConsolationPenned)
            .add()
            .append(new KeyedCodec<>("LobbyPadWorld", Codec.STRING),
                    (config, value) -> config.lobbyPadWorld = value,
                    config -> config.lobbyPadWorld)
            .add()
            .append(new KeyedCodec<>("LobbyAnimalPadX", Codec.DOUBLE),
                    (config, value) -> config.lobbyAnimalPadX = value,
                    config -> config.lobbyAnimalPadX)
            .add()
            .append(new KeyedCodec<>("LobbyAnimalPadY", Codec.DOUBLE),
                    (config, value) -> config.lobbyAnimalPadY = value,
                    config -> config.lobbyAnimalPadY)
            .add()
            .append(new KeyedCodec<>("LobbyAnimalPadZ", Codec.DOUBLE),
                    (config, value) -> config.lobbyAnimalPadZ = value,
                    config -> config.lobbyAnimalPadZ)
            .add()
            .append(new KeyedCodec<>("LobbyFarmerPadX", Codec.DOUBLE),
                    (config, value) -> config.lobbyFarmerPadX = value,
                    config -> config.lobbyFarmerPadX)
            .add()
            .append(new KeyedCodec<>("LobbyFarmerPadY", Codec.DOUBLE),
                    (config, value) -> config.lobbyFarmerPadY = value,
                    config -> config.lobbyFarmerPadY)
            .add()
            .append(new KeyedCodec<>("LobbyFarmerPadZ", Codec.DOUBLE),
                    (config, value) -> config.lobbyFarmerPadZ = value,
                    config -> config.lobbyFarmerPadZ)
            .add()
            .append(new KeyedCodec<>("LobbyPadRadius", Codec.DOUBLE),
                    (config, value) -> config.lobbyPadRadius = value,
                    config -> config.lobbyPadRadius)
            .add()
            .append(new KeyedCodec<>("FarmWorld", Codec.STRING),
                    (config, value) -> config.farmWorld = value,
                    config -> config.farmWorld)
            .add()
            .append(new KeyedCodec<>("FarmAnimalSpawnX", Codec.DOUBLE),
                    (config, value) -> config.farmAnimalSpawnX = value,
                    config -> config.farmAnimalSpawnX)
            .add()
            .append(new KeyedCodec<>("FarmAnimalSpawnY", Codec.DOUBLE),
                    (config, value) -> config.farmAnimalSpawnY = value,
                    config -> config.farmAnimalSpawnY)
            .add()
            .append(new KeyedCodec<>("FarmAnimalSpawnZ", Codec.DOUBLE),
                    (config, value) -> config.farmAnimalSpawnZ = value,
                    config -> config.farmAnimalSpawnZ)
            .add()
            .append(new KeyedCodec<>("FarmFarmerSpawnX", Codec.DOUBLE),
                    (config, value) -> config.farmFarmerSpawnX = value,
                    config -> config.farmFarmerSpawnX)
            .add()
            .append(new KeyedCodec<>("FarmFarmerSpawnY", Codec.DOUBLE),
                    (config, value) -> config.farmFarmerSpawnY = value,
                    config -> config.farmFarmerSpawnY)
            .add()
            .append(new KeyedCodec<>("FarmFarmerSpawnZ", Codec.DOUBLE),
                    (config, value) -> config.farmFarmerSpawnZ = value,
                    config -> config.farmFarmerSpawnZ)
            .add()
            // Has an operator actually set this farm spawn in-game
            // yet? False until /haywirespawn set runs (or the flags
            // are typed into config.json by hand). See the fields
            // below — this is what stops the plugin teleporting a
            // player to the 0, 0, 0 placeholder and killing them.
            .append(new KeyedCodec<>("FarmAnimalSpawnSet", Codec.BOOLEAN),
                    (config, value) -> config.farmAnimalSpawnSet = value,
                    config -> config.farmAnimalSpawnSet)
            .add()
            .append(new KeyedCodec<>("FarmFarmerSpawnSet", Codec.BOOLEAN),
                    (config, value) -> config.farmFarmerSpawnSet = value,
                    config -> config.farmFarmerSpawnSet)
            .add()
            .append(new KeyedCodec<>("DummyModelAsset", Codec.STRING),
                    (config, value) -> config.dummyModelAsset = value,
                    config -> config.dummyModelAsset)
            .add()
            // Where players come back to when a match ends: the
            // lobby return point (see the fields below). Same
            // "only counts once set" rule as the farm spawns.
            .append(new KeyedCodec<>("LobbyReturnSpawnX", Codec.DOUBLE),
                    (config, value) -> config.lobbyReturnSpawnX = value,
                    config -> config.lobbyReturnSpawnX)
            .add()
            .append(new KeyedCodec<>("LobbyReturnSpawnY", Codec.DOUBLE),
                    (config, value) -> config.lobbyReturnSpawnY = value,
                    config -> config.lobbyReturnSpawnY)
            .add()
            .append(new KeyedCodec<>("LobbyReturnSpawnZ", Codec.DOUBLE),
                    (config, value) -> config.lobbyReturnSpawnZ = value,
                    config -> config.lobbyReturnSpawnZ)
            .add()
            .append(new KeyedCodec<>("LobbyReturnSpawnSet", Codec.BOOLEAN),
                    (config, value) -> config.lobbyReturnSpawnSet = value,
                    config -> config.lobbyReturnSpawnSet)
            .add()
            .build();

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
    // The plan agreed on a small consolation but never picked a number —
    // 25 is a starting guess, not a locked value.
    public int pointsConsolationPenned = 25;

    // Where the lobby pads live, and where the farm spawns are.
    // From config.yml: lobby_pad_world, lobby_animal_pad_x/y/z,
    // lobby_farmer_pad_x/y/z, lobby_pad_radius, farm_world,
    // farm_animal_spawn_x/y/z, farm_farmer_spawn_x/y/z.
    //
    // The pads are PLACEHOLDERS until they are set properly
    // in-game: stand where the pad should be and run
    //   /haywirepad set --role=animal
    //   /haywirepad set --role=farmer
    // (operator only), which writes the real position into
    // config.json. Until then, pads sit at 0, 0, 0, which is roughly
    // the default world's spawn area — good enough to test that
    // pads work at all, not good enough for a real barn.
    //
    // The farm spawns are DIFFERENT: they are UNSET, not
    // placeholders. Their X/Y/Z numbers are still 0, 0, 0 by
    // default, but 0, 0, 0 is Y=0 — underground / out of the world
    // — and teleporting a player there KILLED them in the live test
    // on 2026-12-10. So a spawn only counts once an operator has
    // set it in-game with
    //   /haywirespawn set --role=animal
    //   /haywirespawn set --role=farmer
    // (operator only), which also flips the matching
    // farmAnimalSpawnSet / farmFarmerSpawnSet flag below to true
    // and records the world as FarmWorld. Until a spawn is set,
    // WorldBridge refuses that teleport (the player stays where
    // they are and gets a chat message saying so) and DummySpawner
    // leaves the bodies on their pads. Never teleport to an unset
    // spawn — a default config must never be able to kill a player.
    // See docs/TESTING.md for the setup walkthrough.
    //
    // An empty world name ("") means "the server's default world":
    // LobbyPadWorld "" = the pads are in the default world;
    // FarmWorld "" = the farm is in the same world the player is
    // already standing in (so a test farm can just be a fenced-off
    // area of the lobby world). /haywirespawn set writes the world
    // you are standing in into FarmWorld, so the two agree.
    public String lobbyPadWorld = "";
    public double lobbyAnimalPadX = 0.0;
    public double lobbyAnimalPadY = 0.0;
    public double lobbyAnimalPadZ = 0.0;
    public double lobbyFarmerPadX = 0.0;
    public double lobbyFarmerPadY = 0.0;
    public double lobbyFarmerPadZ = 0.0;

    // How far from a pad's centre a player can stand and still
    // count as "on the pad", in blocks. From config.yml:
    // lobby_pad_radius. Default: 2.0 (so a pad is a 4-block-wide
    // circle). Clamped to 0.5-10 below.
    public double lobbyPadRadius = 2.0;

    public String farmWorld = "";
    public double farmAnimalSpawnX = 0.0;
    public double farmAnimalSpawnY = 0.0;
    public double farmAnimalSpawnZ = 0.0;
    public double farmFarmerSpawnX = 0.0;
    public double farmFarmerSpawnY = 0.0;
    public double farmFarmerSpawnZ = 0.0;

    // Has the farm spawn for animals / the farmer been set in-game
    // yet? From config.yml: farm_animal_spawn_set /
    // farm_farmer_spawn_set. Default: false (unset). /haywirespawn
    // set flips the matching one to true. An old config.json that
    // was created before these flags existed loads them as false,
    // which is the safe answer: a spawn that was never set must
    // never be treated as set.
    public boolean farmAnimalSpawnSet = false;
    public boolean farmFarmerSpawnSet = false;

    // Is the farm spawn for this role set yet? True only when an
    // operator has set it (see above). WorldBridge and DummySpawner
    // both ask this before moving anyone or anything to the farm.
    public boolean isFarmSpawnSet(boolean farmer) {
        return farmer ? farmFarmerSpawnSet : farmAnimalSpawnSet;
    }

    // Where this role's farm spawn is, or null if it has not been
    // set yet. Callers must check for null — a null means "do not
    // teleport, do not move bodies", never "teleport to 0, 0, 0".
    public Vector3d farmSpawnPosition(boolean farmer) {
        if (!isFarmSpawnSet(farmer)) {
            return null;
        }
        if (farmer) {
            return new Vector3d(farmFarmerSpawnX, farmFarmerSpawnY, farmFarmerSpawnZ);
        }
        return new Vector3d(farmAnimalSpawnX, farmAnimalSpawnY, farmAnimalSpawnZ);
    }

    // Where players come back to when a match ends: the lobby
    // return point. From config.yml: lobby_return_spawn_x/y/z and
    // lobby_return_spawn_set. Default: 0, 0, 0 and false (unset).
    //
    // WHY a separate point, and WHY "only counts once set"?
    // When a match ends, WorldBridge teleports every real player
    // back to the lobby (see there). Before this existed, players
    // just stayed on the farm after the match ended (live test,
    // 2026-12-10) and had to walk back to the barn themselves.
    // The return point is set in-game with /haywirelobby set
    // (operator only): stand where players should land and run it.
    // Two rules, both for the same reason as the farm spawns:
    //   - The numbers are still 0, 0, 0 by default, and Y=0 is
    //     underground — so until the point has been set, the flag
    //     below is false and nobody is teleported back at all.
    //     They stay where they are and get a chat message saying
    //     how to set it. A default config must never be able to
    //     kill a player by teleporting them to 0, 0, 0.
    //   - Do NOT set the return point ON a lobby pad. The pads are
    //     polled once a second, so a player who lands on a pad is
    //     instantly re-queued for the next match. Stand a few
    //     blocks away from both pads, in the barn, when you set it.
    // The return point lives in the lobby world (LobbyPadWorld):
    // /haywirelobby set records the world you are standing in as
    // LobbyPadWorld, the same way /haywirepad set does.
    public double lobbyReturnSpawnX = 0.0;
    public double lobbyReturnSpawnY = 0.0;
    public double lobbyReturnSpawnZ = 0.0;

    // Has the lobby return point been set in-game yet? From
    // config.yml: lobby_return_spawn_set. Default: false (unset).
    // /haywirelobby set flips it to true. An old
    // config.json that was created before this flag existed loads
    // it as false, which is the safe answer: a return point that
    // was never set must never be treated as set.
    public boolean lobbyReturnSpawnSet = false;

    // Where the lobby return point is, or null if it has not been
    // set yet. Callers must check for null — a null means "do not
    // teleport anyone back", never "teleport to 0, 0, 0".
    public Vector3d lobbyReturnSpawnPosition() {
        if (!lobbyReturnSpawnSet) {
            return null;
        }
        return new Vector3d(lobbyReturnSpawnX, lobbyReturnSpawnY, lobbyReturnSpawnZ);
    }

    // Which model a test dummy's visible body uses, as a Hytale
    // model asset id. Default: "Cactee" (changed from "" on
    // 2026-12-10 at Alayna's request, after the Training Dummy
    // turned out to be a decoration block, not a model).
    // "Cactee" was verified as a real model asset id: it is in the
    // Hytale models catalog (436 entries, OpenHytale) and in the
    // hytalemodding.dev Entities / AssetMap list, alongside
    // "Chicken" — the same lists that were used to rule out a
    // "TrainingDummy" model id. Caveat, stated honestly: those
    // lists are community-maintained and the asset names do not
    // appear in the Server 0.8.0 JAR itself (assets live in the
    // separate asset pack), so the live server is still the final
    // check. If the id does not exist on the server, the dummy
    // simply gets no body and the log says so — the match still
    // works. Set this to "" (empty) for no body, or to another
    // real model asset id to change the body. See docs/TESTING.md.
    public String dummyModelAsset = "Cactee";

    // How many task stations the map should have for this many animals.
    // This is the scaling table from the plan, in code form, so the
    // task system (a later piece) and the match-start log can ask for
    // it instead of copying the numbers in three different places.
    // 3-4 animals -> 4 stations, 5-6 -> 5, 7-8 -> 6.
    public int taskStationsForAnimalCount(int animalCount) {
        if (animalCount <= 4) {
            return taskStations3To4Animals;
        }
        if (animalCount <= 6) {
            return taskStations5To6Animals;
        }
        return taskStations7To8Animals;
    }

    // How many completed tasks fill the damage meter for this many animals.
    // Same scaling table: 3-4 animals -> need 3, 5-6 -> need 4, 7-8 -> need 5.
    // There is always one spare station, so the farmer cannot camp them all.
    public int tasksNeededForAnimalCount(int animalCount) {
        if (animalCount <= 4) {
            return tasksNeeded3To4Animals;
        }
        if (animalCount <= 6) {
            return tasksNeeded5To6Animals;
        }
        return tasksNeeded7To8Animals;
    }

    // Total players in a full match: 1 farmer + maxAnimals animals.
    // From the plan: maximum 9 total (8 animals + 1 farmer).
    public int maxTotalPlayers() {
        return maxAnimals + 1;
    }

    // Total players needed to start a match: 1 farmer + minAnimals animals.
    // From the plan: minimum 4 total (3 animals + 1 farmer).
    public int minTotalPlayers() {
        return minAnimals + 1;
    }

    // How many animals must escape for the animals to win: OVER half.
    // From the plan: 8 animals need 5 escapes, 7 animals need 4.
    // (animalCount / 2) + 1 gives exactly that for both even and odd counts.
    public int escapesNeededToWin(int animalCount) {
        return animalCount / 2 + 1;
    }

    // Clamp every number into a range that cannot break the game, in
    // case someone types a silly value into the JSON config file
    // (for example, a 0-second timer, or a negative number of animals).
    // This runs once in HaywirePlugin.setup(), right after loading.
    // It does NOT fix the file on disk — it only fixes the values in
    // memory for this run, so a bad edit cannot crash a match. The
    // file itself should be corrected by hand (see docs/CONFIG.md).
    public void clampToSaneRanges() {
        if (timerMinutes < 1) {
            timerMinutes = 1;
        }
        if (timerMinutes > 60) {
            timerMinutes = 60;
        }
        if (minAnimals < 1) {
            minAnimals = 1;
        }
        if (minAnimals > 8) {
            minAnimals = 8;
        }
        if (maxAnimals < minAnimals) {
            maxAnimals = minAnimals;
        }
        if (maxAnimals > 8) {
            maxAnimals = 8;
        }
        if (scrambleSeconds < 0) {
            scrambleSeconds = 0;
        }
        if (scrambleSeconds > 120) {
            scrambleSeconds = 120;
        }
        if (rescueHoldSeconds < 1) {
            rescueHoldSeconds = 1;
        }
        if (lobbyCountdownSeconds < 5) {
            lobbyCountdownSeconds = 5;
        }
        if (lobbyCountdownFullSeconds < 1) {
            lobbyCountdownFullSeconds = 1;
        }
        if (lobbyCountdownFullSeconds > lobbyCountdownSeconds) {
            lobbyCountdownFullSeconds = lobbyCountdownSeconds;
        }
        if (taskStations3To4Animals < 1) {
            taskStations3To4Animals = 1;
        }
        if (tasksNeeded3To4Animals < 1) {
            tasksNeeded3To4Animals = 1;
        }
        if (tasksNeeded3To4Animals > taskStations3To4Animals) {
            tasksNeeded3To4Animals = taskStations3To4Animals;
        }
        if (taskStations5To6Animals < 1) {
            taskStations5To6Animals = 1;
        }
        if (tasksNeeded5To6Animals < 1) {
            tasksNeeded5To6Animals = 1;
        }
        if (tasksNeeded5To6Animals > taskStations5To6Animals) {
            tasksNeeded5To6Animals = taskStations5To6Animals;
        }
        if (taskStations7To8Animals < 1) {
            taskStations7To8Animals = 1;
        }
        if (tasksNeeded7To8Animals < 1) {
            tasksNeeded7To8Animals = 1;
        }
        if (tasksNeeded7To8Animals > taskStations7To8Animals) {
            tasksNeeded7To8Animals = taskStations7To8Animals;
        }
        if (taskHitsToComplete < 1) {
            taskHitsToComplete = 1;
        }
        if (struggleHitsToBreakFree < 1) {
            struggleHitsToBreakFree = 1;
        }
        if (pointsPerTask < 0) {
            pointsPerTask = 0;
        }
        if (pointsPerEscape < 0) {
            pointsPerEscape = 0;
        }
        if (pointsPerPen < 0) {
            pointsPerPen = 0;
        }
        if (pointsConsolationPenned < 0) {
            pointsConsolationPenned = 0;
        }
        if (lobbyPadRadius < 0.5) {
            lobbyPadRadius = 0.5;
        }
        if (lobbyPadRadius > 10) {
            lobbyPadRadius = 10;
        }
        // Pad / spawn coordinates and world names are not clamped:
        // any position in any world can be a pad or a spawn, and an
        // empty world name ("") is a real setting (default world).
        // DummyModelAsset is not clamped either: "" is still a valid
        // "no physical body" setting if someone clears it by hand,
        // and any other string is looked up as a model asset id
        // when a dummy is added. The default is "Cactee".
    }
}
