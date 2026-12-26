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
//   - Live files are split by topic (lobby/match/tasks/camera/
//     instance/testing.json) because live JSON comments were
//     tested and rejected. Commented masters are the matching
//     .yml files. Legacy same-world farm layout was deleted
//     2026-12-14: matches run in a fresh farm-template copy,
//     and the Template* layout in instance.json is the only
//     farm layout.
//   - The same pattern is used for ChickenConfig (chicken.json) and
//     FarmerConfig (farmer.json).
//
// The fields below are public on purpose, so the CODEC lambdas and
// the game code can read and write them directly. A beginner reading
// the code can see every setting in one place.
public final class GameConfig {

    // Split live config files (2026-12-14): Hytale JSON parser
    // rejects // comments (verified live in codec test), so
    // settings live in smaller files: lobby/match/tasks/camera/
    // instance/testing.json plus chicken/farmer.json. Each codec
    // below encodes only its section of this same object;
    // GameConfigStore merges/syncs them. Unknown keys in old
    // split files (deleted legacy layout) are ignored on load
    // and dropped on the next save.

    public static final BuilderCodec<GameConfig> LOBBY_CODEC = BuilderCodec.builder(GameConfig.class, GameConfig::new)
            .append(new KeyedCodec<>("LobbyCountdownSeconds", Codec.INTEGER), (config, value) -> config.lobbyCountdownSeconds = value, config -> config.lobbyCountdownSeconds).add()
            .append(new KeyedCodec<>("LobbyCountdownFullSeconds", Codec.INTEGER), (config, value) -> config.lobbyCountdownFullSeconds = value, config -> config.lobbyCountdownFullSeconds).add()
            .append(new KeyedCodec<>("LobbyCountdownDisplaySeconds", Codec.INTEGER), (config, value) -> config.lobbyCountdownDisplaySeconds = value, config -> config.lobbyCountdownDisplaySeconds).add()
            .append(new KeyedCodec<>("LobbyPadWorld", Codec.STRING), (config, value) -> config.lobbyPadWorld = value, config -> config.lobbyPadWorld).add()
            .append(new KeyedCodec<>("LobbyAnimalPadX", Codec.DOUBLE), (config, value) -> config.lobbyAnimalPadX = value, config -> config.lobbyAnimalPadX).add()
            .append(new KeyedCodec<>("LobbyAnimalPadY", Codec.DOUBLE), (config, value) -> config.lobbyAnimalPadY = value, config -> config.lobbyAnimalPadY).add()
            .append(new KeyedCodec<>("LobbyAnimalPadZ", Codec.DOUBLE), (config, value) -> config.lobbyAnimalPadZ = value, config -> config.lobbyAnimalPadZ).add()
            .append(new KeyedCodec<>("LobbyFarmerPadX", Codec.DOUBLE), (config, value) -> config.lobbyFarmerPadX = value, config -> config.lobbyFarmerPadX).add()
            .append(new KeyedCodec<>("LobbyFarmerPadY", Codec.DOUBLE), (config, value) -> config.lobbyFarmerPadY = value, config -> config.lobbyFarmerPadY).add()
            .append(new KeyedCodec<>("LobbyFarmerPadZ", Codec.DOUBLE), (config, value) -> config.lobbyFarmerPadZ = value, config -> config.lobbyFarmerPadZ).add()
            .append(new KeyedCodec<>("LobbyPadRadius", Codec.DOUBLE), (config, value) -> config.lobbyPadRadius = value, config -> config.lobbyPadRadius).add()
            .append(new KeyedCodec<>("LobbyReturnSpawnX", Codec.DOUBLE), (config, value) -> config.lobbyReturnSpawnX = value, config -> config.lobbyReturnSpawnX).add()
            .append(new KeyedCodec<>("LobbyReturnSpawnY", Codec.DOUBLE), (config, value) -> config.lobbyReturnSpawnY = value, config -> config.lobbyReturnSpawnY).add()
            .append(new KeyedCodec<>("LobbyReturnSpawnZ", Codec.DOUBLE), (config, value) -> config.lobbyReturnSpawnZ = value, config -> config.lobbyReturnSpawnZ).add()
            .append(new KeyedCodec<>("LobbyReturnSpawnSet", Codec.BOOLEAN), (config, value) -> config.lobbyReturnSpawnSet = value, config -> config.lobbyReturnSpawnSet).add()
            .append(new KeyedCodec<>("LobbySelectorChickenX", Codec.DOUBLE), (config, value) -> config.selectorSpots[0].x = value, config -> config.selectorSpots[0].x).add()
            .append(new KeyedCodec<>("LobbySelectorChickenY", Codec.DOUBLE), (config, value) -> config.selectorSpots[0].y = value, config -> config.selectorSpots[0].y).add()
            .append(new KeyedCodec<>("LobbySelectorChickenZ", Codec.DOUBLE), (config, value) -> config.selectorSpots[0].z = value, config -> config.selectorSpots[0].z).add()
            .append(new KeyedCodec<>("LobbySelectorChickenYaw", Codec.DOUBLE), (config, value) -> config.selectorSpots[0].yaw = value, config -> config.selectorSpots[0].yaw).add()
            .append(new KeyedCodec<>("LobbySelectorChickenSet", Codec.BOOLEAN), (config, value) -> config.selectorSpots[0].set = value, config -> config.selectorSpots[0].set).add()
            .append(new KeyedCodec<>("LobbySelectorPigX", Codec.DOUBLE), (config, value) -> config.selectorSpots[1].x = value, config -> config.selectorSpots[1].x).add()
            .append(new KeyedCodec<>("LobbySelectorPigY", Codec.DOUBLE), (config, value) -> config.selectorSpots[1].y = value, config -> config.selectorSpots[1].y).add()
            .append(new KeyedCodec<>("LobbySelectorPigZ", Codec.DOUBLE), (config, value) -> config.selectorSpots[1].z = value, config -> config.selectorSpots[1].z).add()
            .append(new KeyedCodec<>("LobbySelectorPigYaw", Codec.DOUBLE), (config, value) -> config.selectorSpots[1].yaw = value, config -> config.selectorSpots[1].yaw).add()
            .append(new KeyedCodec<>("LobbySelectorPigSet", Codec.BOOLEAN), (config, value) -> config.selectorSpots[1].set = value, config -> config.selectorSpots[1].set).add()
            .append(new KeyedCodec<>("LobbySelectorCowX", Codec.DOUBLE), (config, value) -> config.selectorSpots[2].x = value, config -> config.selectorSpots[2].x).add()
            .append(new KeyedCodec<>("LobbySelectorCowY", Codec.DOUBLE), (config, value) -> config.selectorSpots[2].y = value, config -> config.selectorSpots[2].y).add()
            .append(new KeyedCodec<>("LobbySelectorCowZ", Codec.DOUBLE), (config, value) -> config.selectorSpots[2].z = value, config -> config.selectorSpots[2].z).add()
            .append(new KeyedCodec<>("LobbySelectorCowYaw", Codec.DOUBLE), (config, value) -> config.selectorSpots[2].yaw = value, config -> config.selectorSpots[2].yaw).add()
            .append(new KeyedCodec<>("LobbySelectorCowSet", Codec.BOOLEAN), (config, value) -> config.selectorSpots[2].set = value, config -> config.selectorSpots[2].set).add()
            .append(new KeyedCodec<>("LobbySelectorSheepX", Codec.DOUBLE), (config, value) -> config.selectorSpots[3].x = value, config -> config.selectorSpots[3].x).add()
            .append(new KeyedCodec<>("LobbySelectorSheepY", Codec.DOUBLE), (config, value) -> config.selectorSpots[3].y = value, config -> config.selectorSpots[3].y).add()
            .append(new KeyedCodec<>("LobbySelectorSheepZ", Codec.DOUBLE), (config, value) -> config.selectorSpots[3].z = value, config -> config.selectorSpots[3].z).add()
            .append(new KeyedCodec<>("LobbySelectorSheepYaw", Codec.DOUBLE), (config, value) -> config.selectorSpots[3].yaw = value, config -> config.selectorSpots[3].yaw).add()
            .append(new KeyedCodec<>("LobbySelectorSheepSet", Codec.BOOLEAN), (config, value) -> config.selectorSpots[3].set = value, config -> config.selectorSpots[3].set).add()
            .append(new KeyedCodec<>("LobbySelectorGoatX", Codec.DOUBLE), (config, value) -> config.selectorSpots[4].x = value, config -> config.selectorSpots[4].x).add()
            .append(new KeyedCodec<>("LobbySelectorGoatY", Codec.DOUBLE), (config, value) -> config.selectorSpots[4].y = value, config -> config.selectorSpots[4].y).add()
            .append(new KeyedCodec<>("LobbySelectorGoatZ", Codec.DOUBLE), (config, value) -> config.selectorSpots[4].z = value, config -> config.selectorSpots[4].z).add()
            .append(new KeyedCodec<>("LobbySelectorGoatYaw", Codec.DOUBLE), (config, value) -> config.selectorSpots[4].yaw = value, config -> config.selectorSpots[4].yaw).add()
            .append(new KeyedCodec<>("LobbySelectorGoatSet", Codec.BOOLEAN), (config, value) -> config.selectorSpots[4].set = value, config -> config.selectorSpots[4].set).add()
            .build();
    public void copyLobbyFrom(GameConfig other) {
        this.lobbyCountdownSeconds = other.lobbyCountdownSeconds;
        this.lobbyCountdownFullSeconds = other.lobbyCountdownFullSeconds;
        this.lobbyCountdownDisplaySeconds = other.lobbyCountdownDisplaySeconds;
        this.lobbyPadWorld = other.lobbyPadWorld;
        this.lobbyAnimalPadX = other.lobbyAnimalPadX;
        this.lobbyAnimalPadY = other.lobbyAnimalPadY;
        this.lobbyAnimalPadZ = other.lobbyAnimalPadZ;
        this.lobbyFarmerPadX = other.lobbyFarmerPadX;
        this.lobbyFarmerPadY = other.lobbyFarmerPadY;
        this.lobbyFarmerPadZ = other.lobbyFarmerPadZ;
        this.lobbyPadRadius = other.lobbyPadRadius;
        this.lobbyReturnSpawnX = other.lobbyReturnSpawnX;
        this.lobbyReturnSpawnY = other.lobbyReturnSpawnY;
        this.lobbyReturnSpawnZ = other.lobbyReturnSpawnZ;
        this.lobbyReturnSpawnSet = other.lobbyReturnSpawnSet;
            for (int i = 0; i < selectorSpots.length; i++) {
            selectorSpots[i].copyFrom(other.selectorSpots[i]);
        }
    }
public static final BuilderCodec<GameConfig> MATCH_CODEC = BuilderCodec.builder(GameConfig.class, GameConfig::new)
            .append(new KeyedCodec<>("MaxConcurrentMatches", Codec.INTEGER), (config, value) -> config.maxConcurrentMatches = value, config -> config.maxConcurrentMatches).add()
            .append(new KeyedCodec<>("TimerMinutes", Codec.INTEGER), (config, value) -> config.timerMinutes = value, config -> config.timerMinutes).add()
            .append(new KeyedCodec<>("MinAnimals", Codec.INTEGER), (config, value) -> config.minAnimals = value, config -> config.minAnimals).add()
            .append(new KeyedCodec<>("MaxAnimals", Codec.INTEGER), (config, value) -> config.maxAnimals = value, config -> config.maxAnimals).add()
            .append(new KeyedCodec<>("ScrambleSeconds", Codec.INTEGER), (config, value) -> config.scrambleSeconds = value, config -> config.scrambleSeconds).add()
            .append(new KeyedCodec<>("ScrambleCountdownDisplaySeconds", Codec.INTEGER), (config, value) -> config.scrambleCountdownDisplaySeconds = value, config -> config.scrambleCountdownDisplaySeconds).add()
            .append(new KeyedCodec<>("RescueHoldSeconds", Codec.INTEGER), (config, value) -> config.rescueHoldSeconds = value, config -> config.rescueHoldSeconds).add()
            .append(new KeyedCodec<>("AimPromptRange", Codec.DOUBLE), (config, value) -> config.aimPromptRange = value, config -> config.aimPromptRange).add()
            .append(new KeyedCodec<>("ApproachPromptRange", Codec.DOUBLE), (config, value) -> config.approachPromptRange = value, config -> config.approachPromptRange).add()
            .append(new KeyedCodec<>("RescueRange", Codec.DOUBLE), (config, value) -> config.rescueRange = value, config -> config.rescueRange).add()
            .append(new KeyedCodec<>("FarmerGrabRange", Codec.DOUBLE), (config, value) -> config.farmerGrabRange = value, config -> config.farmerGrabRange).add()
            .append(new KeyedCodec<>("MaxBlockBreakReach", Codec.DOUBLE), (config, value) -> config.maxBlockBreakReach = value, config -> config.maxBlockBreakReach).add()
            .append(new KeyedCodec<>("StruggleHitsToBreakFree", Codec.INTEGER), (config, value) -> config.struggleHitsToBreakFree = value, config -> config.struggleHitsToBreakFree).add()
            .append(new KeyedCodec<>("PointsPerTask", Codec.INTEGER), (config, value) -> config.pointsPerTask = value, config -> config.pointsPerTask).add()
            .append(new KeyedCodec<>("PointsPerEscape", Codec.INTEGER), (config, value) -> config.pointsPerEscape = value, config -> config.pointsPerEscape).add()
            .append(new KeyedCodec<>("PointsPerPen", Codec.INTEGER), (config, value) -> config.pointsPerPen = value, config -> config.pointsPerPen).add()
            .append(new KeyedCodec<>("PointsConsolationPenned", Codec.INTEGER), (config, value) -> config.pointsConsolationPenned = value, config -> config.pointsConsolationPenned).add()
            .append(new KeyedCodec<>("ExitGateHoldSeconds", Codec.INTEGER), (config, value) -> config.exitGateHoldSeconds = value, config -> config.exitGateHoldSeconds).add()
            .append(new KeyedCodec<>("ExitGateRange", Codec.DOUBLE), (config, value) -> config.exitGateRange = value, config -> config.exitGateRange).add()
            .append(new KeyedCodec<>("ExitGateEscapeDepth", Codec.DOUBLE), (config, value) -> config.exitGateEscapeDepth = value, config -> config.exitGateEscapeDepth).add()
            .append(new KeyedCodec<>("PointsEscapeBonusBeyondThreshold", Codec.INTEGER), (config, value) -> config.pointsEscapeBonusBeyondThreshold = value, config -> config.pointsEscapeBonusBeyondThreshold).add()
            .append(new KeyedCodec<>("PenRadius", Codec.DOUBLE), (config, value) -> config.penRadius = value, config -> config.penRadius).add()
            .append(new KeyedCodec<>("PenInteriorOffset", Codec.DOUBLE), (config, value) -> config.penInteriorOffset = value, config -> config.penInteriorOffset).add()
            .append(new KeyedCodec<>("PenWanderDepth", Codec.DOUBLE), (config, value) -> config.penWanderDepth = value, config -> config.penWanderDepth).add()
            .append(new KeyedCodec<>("PenWanderLateral", Codec.DOUBLE), (config, value) -> config.penWanderLateral = value, config -> config.penWanderLateral).add()
            .append(new KeyedCodec<>("PointsPerRescue", Codec.INTEGER), (config, value) -> config.pointsPerRescue = value, config -> config.pointsPerRescue).add()
            .append(new KeyedCodec<>("EndScreenSeconds", Codec.INTEGER), (config, value) -> config.endScreenSeconds = value, config -> config.endScreenSeconds).add()
            .append(new KeyedCodec<>("EndScreenSkipAfterSeconds", Codec.INTEGER), (config, value) -> config.endScreenSkipAfterSeconds = value, config -> config.endScreenSkipAfterSeconds).add()
            .append(new KeyedCodec<>("EndScreenAnimalsWinText", Codec.STRING), (config, value) -> config.endScreenAnimalsWinText = value, config -> config.endScreenAnimalsWinText).add()
            .append(new KeyedCodec<>("EndScreenFarmerWinText", Codec.STRING), (config, value) -> config.endScreenFarmerWinText = value, config -> config.endScreenFarmerWinText).add()
            .build();
    public void copyMatchFrom(GameConfig other) {
        this.maxConcurrentMatches = other.maxConcurrentMatches;
        this.timerMinutes = other.timerMinutes;
        this.minAnimals = other.minAnimals;
        this.maxAnimals = other.maxAnimals;
        this.scrambleSeconds = other.scrambleSeconds;
        this.scrambleCountdownDisplaySeconds = other.scrambleCountdownDisplaySeconds;
        this.rescueHoldSeconds = other.rescueHoldSeconds;
        this.aimPromptRange = other.aimPromptRange;
        this.approachPromptRange = other.approachPromptRange;
        this.rescueRange = other.rescueRange;
        this.farmerGrabRange = other.farmerGrabRange;
        this.maxBlockBreakReach = other.maxBlockBreakReach;
        this.struggleHitsToBreakFree = other.struggleHitsToBreakFree;
        this.pointsPerTask = other.pointsPerTask;
        this.pointsPerEscape = other.pointsPerEscape;
        this.pointsPerPen = other.pointsPerPen;
        this.pointsConsolationPenned = other.pointsConsolationPenned;
        this.exitGateHoldSeconds = other.exitGateHoldSeconds;
        this.exitGateRange = other.exitGateRange;
        this.exitGateEscapeDepth = other.exitGateEscapeDepth;
        this.pointsEscapeBonusBeyondThreshold = other.pointsEscapeBonusBeyondThreshold;
        this.penRadius = other.penRadius;
        this.penInteriorOffset = other.penInteriorOffset;
        this.penWanderDepth = other.penWanderDepth;
        this.penWanderLateral = other.penWanderLateral;
        this.pointsPerRescue = other.pointsPerRescue;
        this.endScreenSeconds = other.endScreenSeconds;
        this.endScreenSkipAfterSeconds = other.endScreenSkipAfterSeconds;
        this.endScreenAnimalsWinText = other.endScreenAnimalsWinText;
        this.endScreenFarmerWinText = other.endScreenFarmerWinText;
    }
    public static final BuilderCodec<GameConfig> TASKS_CODEC = BuilderCodec.builder(GameConfig.class, GameConfig::new)
            .append(new KeyedCodec<>("TaskStations3To4Animals", Codec.INTEGER), (config, value) -> config.taskStations3To4Animals = value, config -> config.taskStations3To4Animals).add()
            .append(new KeyedCodec<>("TasksNeeded3To4Animals", Codec.INTEGER), (config, value) -> config.tasksNeeded3To4Animals = value, config -> config.tasksNeeded3To4Animals).add()
            .append(new KeyedCodec<>("TaskStations5To6Animals", Codec.INTEGER), (config, value) -> config.taskStations5To6Animals = value, config -> config.taskStations5To6Animals).add()
            .append(new KeyedCodec<>("TasksNeeded5To6Animals", Codec.INTEGER), (config, value) -> config.tasksNeeded5To6Animals = value, config -> config.tasksNeeded5To6Animals).add()
            .append(new KeyedCodec<>("TaskStations7To8Animals", Codec.INTEGER), (config, value) -> config.taskStations7To8Animals = value, config -> config.taskStations7To8Animals).add()
            .append(new KeyedCodec<>("TasksNeeded7To8Animals", Codec.INTEGER), (config, value) -> config.tasksNeeded7To8Animals = value, config -> config.tasksNeeded7To8Animals).add()
            .append(new KeyedCodec<>("TaskHitsToComplete", Codec.INTEGER), (config, value) -> config.taskHitsToComplete = value, config -> config.taskHitsToComplete).add()
            .append(new KeyedCodec<>("TaskMaxWorkers", Codec.INTEGER), (config, value) -> config.taskMaxWorkers = value, config -> config.taskMaxWorkers).add()
            .append(new KeyedCodec<>("TaskFarmerRegressHits", Codec.INTEGER), (config, value) -> config.taskFarmerRegressHits = value, config -> config.taskFarmerRegressHits).add()
            .append(new KeyedCodec<>("TaskFarmerRegressCooldownSeconds", Codec.INTEGER), (config, value) -> config.taskFarmerRegressCooldownSeconds = value, config -> config.taskFarmerRegressCooldownSeconds).add()
            .append(new KeyedCodec<>("StationGlowEnabled", Codec.BOOLEAN), (config, value) -> config.stationGlowEnabled = value, config -> config.stationGlowEnabled).add()
            .append(new KeyedCodec<>("TaskStationRadius", Codec.DOUBLE), (config, value) -> config.taskStationRadius = value, config -> config.taskStationRadius).add()
            .build();
    public void copyTasksFrom(GameConfig other) {
        this.taskStations3To4Animals = other.taskStations3To4Animals;
        this.tasksNeeded3To4Animals = other.tasksNeeded3To4Animals;
        this.taskStations5To6Animals = other.taskStations5To6Animals;
        this.tasksNeeded5To6Animals = other.tasksNeeded5To6Animals;
        this.taskStations7To8Animals = other.taskStations7To8Animals;
        this.tasksNeeded7To8Animals = other.tasksNeeded7To8Animals;
        this.taskHitsToComplete = other.taskHitsToComplete;
        this.taskMaxWorkers = other.taskMaxWorkers;
        this.taskFarmerRegressHits = other.taskFarmerRegressHits;
        this.taskFarmerRegressCooldownSeconds = other.taskFarmerRegressCooldownSeconds;
        this.stationGlowEnabled = other.stationGlowEnabled;
        this.taskStationRadius = other.taskStationRadius;
    }
    public static final BuilderCodec<GameConfig> CAMERA_CODEC = BuilderCodec.builder(GameConfig.class, GameConfig::new)
            .append(new KeyedCodec<>("LobbyReturnCameraView", Codec.STRING), (config, value) -> config.lobbyReturnCameraView = value, config -> config.lobbyReturnCameraView).add()
            .append(new KeyedCodec<>("EndScreenDepthOfFieldEnabled", Codec.BOOLEAN), (config, value) -> config.endScreenDepthOfFieldEnabled = value, config -> config.endScreenDepthOfFieldEnabled).add()
            .append(new KeyedCodec<>("EndScreenDepthOfFieldNearBlurryDistance", Codec.DOUBLE), (config, value) -> config.endScreenDepthOfFieldNearBlurryDistance = value, config -> config.endScreenDepthOfFieldNearBlurryDistance).add()
            .append(new KeyedCodec<>("EndScreenDepthOfFieldNearSharpDistance", Codec.DOUBLE), (config, value) -> config.endScreenDepthOfFieldNearSharpDistance = value, config -> config.endScreenDepthOfFieldNearSharpDistance).add()
            .append(new KeyedCodec<>("EndScreenDepthOfFieldFarSharpDistance", Codec.DOUBLE), (config, value) -> config.endScreenDepthOfFieldFarSharpDistance = value, config -> config.endScreenDepthOfFieldFarSharpDistance).add()
            .append(new KeyedCodec<>("EndScreenDepthOfFieldFarBlurryDistance", Codec.DOUBLE), (config, value) -> config.endScreenDepthOfFieldFarBlurryDistance = value, config -> config.endScreenDepthOfFieldFarBlurryDistance).add()
            .append(new KeyedCodec<>("EndScreenDepthOfFieldNearBlurMax", Codec.DOUBLE), (config, value) -> config.endScreenDepthOfFieldNearBlurMax = value, config -> config.endScreenDepthOfFieldNearBlurMax).add()
            .append(new KeyedCodec<>("EndScreenDepthOfFieldFarBlurMax", Codec.DOUBLE), (config, value) -> config.endScreenDepthOfFieldFarBlurMax = value, config -> config.endScreenDepthOfFieldFarBlurMax).add()
            .append(new KeyedCodec<>("EndScreenFov", Codec.DOUBLE), (config, value) -> config.endScreenFov = value, config -> config.endScreenFov).add()
            .build();
    public void copyCameraFrom(GameConfig other) {
        this.lobbyReturnCameraView = other.lobbyReturnCameraView;
        this.endScreenDepthOfFieldEnabled = other.endScreenDepthOfFieldEnabled;
        this.endScreenDepthOfFieldNearBlurryDistance = other.endScreenDepthOfFieldNearBlurryDistance;
        this.endScreenDepthOfFieldNearSharpDistance = other.endScreenDepthOfFieldNearSharpDistance;
        this.endScreenDepthOfFieldFarSharpDistance = other.endScreenDepthOfFieldFarSharpDistance;
        this.endScreenDepthOfFieldFarBlurryDistance = other.endScreenDepthOfFieldFarBlurryDistance;
        this.endScreenDepthOfFieldNearBlurMax = other.endScreenDepthOfFieldNearBlurMax;
        this.endScreenDepthOfFieldFarBlurMax = other.endScreenDepthOfFieldFarBlurMax;
        this.endScreenFov = other.endScreenFov;
    }
    public static final BuilderCodec<GameConfig> INSTANCE_CODEC = BuilderCodec.builder(GameConfig.class, GameConfig::new)
            .append(new KeyedCodec<>("FarmTemplateName", Codec.STRING), (config, value) -> config.farmTemplateName = value, config -> config.farmTemplateName).add()
            .append(new KeyedCodec<>("InstanceArrivalX", Codec.DOUBLE), (config, value) -> config.instanceArrivalX = value, config -> config.instanceArrivalX).add()
            .append(new KeyedCodec<>("InstanceArrivalY", Codec.DOUBLE), (config, value) -> config.instanceArrivalY = value, config -> config.instanceArrivalY).add()
            .append(new KeyedCodec<>("InstanceArrivalZ", Codec.DOUBLE), (config, value) -> config.instanceArrivalZ = value, config -> config.instanceArrivalZ).add()
            .append(new KeyedCodec<>("InstanceArrivalSet", Codec.BOOLEAN), (config, value) -> config.instanceArrivalSet = value, config -> config.instanceArrivalSet).add()
            .append(new KeyedCodec<>("TemplateAnimalSpawnX", Codec.DOUBLE), (config, value) -> config.templateAnimalSpawnX = value, config -> config.templateAnimalSpawnX).add()
            .append(new KeyedCodec<>("TemplateAnimalSpawnY", Codec.DOUBLE), (config, value) -> config.templateAnimalSpawnY = value, config -> config.templateAnimalSpawnY).add()
            .append(new KeyedCodec<>("TemplateAnimalSpawnZ", Codec.DOUBLE), (config, value) -> config.templateAnimalSpawnZ = value, config -> config.templateAnimalSpawnZ).add()
            .append(new KeyedCodec<>("TemplateAnimalSpawnSet", Codec.BOOLEAN), (config, value) -> config.templateAnimalSpawnSet = value, config -> config.templateAnimalSpawnSet).add()
            .append(new KeyedCodec<>("TemplateFarmerSpawnX", Codec.DOUBLE), (config, value) -> config.templateFarmerSpawnX = value, config -> config.templateFarmerSpawnX).add()
            .append(new KeyedCodec<>("TemplateFarmerSpawnY", Codec.DOUBLE), (config, value) -> config.templateFarmerSpawnY = value, config -> config.templateFarmerSpawnY).add()
            .append(new KeyedCodec<>("TemplateFarmerSpawnZ", Codec.DOUBLE), (config, value) -> config.templateFarmerSpawnZ = value, config -> config.templateFarmerSpawnZ).add()
            .append(new KeyedCodec<>("TemplateFarmerSpawnSet", Codec.BOOLEAN), (config, value) -> config.templateFarmerSpawnSet = value, config -> config.templateFarmerSpawnSet).add()
            .append(new KeyedCodec<>("TemplateTaskStation1Name", Codec.STRING), (config, value) -> config.templateTaskStation1Name = value, config -> config.templateTaskStation1Name).add()
            .append(new KeyedCodec<>("TemplateTaskStation1X", Codec.DOUBLE), (config, value) -> config.templateTaskStation1X = value, config -> config.templateTaskStation1X).add()
            .append(new KeyedCodec<>("TemplateTaskStation1Y", Codec.DOUBLE), (config, value) -> config.templateTaskStation1Y = value, config -> config.templateTaskStation1Y).add()
            .append(new KeyedCodec<>("TemplateTaskStation1Z", Codec.DOUBLE), (config, value) -> config.templateTaskStation1Z = value, config -> config.templateTaskStation1Z).add()
            .append(new KeyedCodec<>("TemplateTaskStation1HasSign", Codec.BOOLEAN), (config, value) -> config.templateTaskStation1HasSign = value, config -> config.templateTaskStation1HasSign).add()
            .append(new KeyedCodec<>("TemplateTaskStation2Name", Codec.STRING), (config, value) -> config.templateTaskStation2Name = value, config -> config.templateTaskStation2Name).add()
            .append(new KeyedCodec<>("TemplateTaskStation2X", Codec.DOUBLE), (config, value) -> config.templateTaskStation2X = value, config -> config.templateTaskStation2X).add()
            .append(new KeyedCodec<>("TemplateTaskStation2Y", Codec.DOUBLE), (config, value) -> config.templateTaskStation2Y = value, config -> config.templateTaskStation2Y).add()
            .append(new KeyedCodec<>("TemplateTaskStation2Z", Codec.DOUBLE), (config, value) -> config.templateTaskStation2Z = value, config -> config.templateTaskStation2Z).add()
            .append(new KeyedCodec<>("TemplateTaskStation2HasSign", Codec.BOOLEAN), (config, value) -> config.templateTaskStation2HasSign = value, config -> config.templateTaskStation2HasSign).add()
            .append(new KeyedCodec<>("TemplateTaskStation3Name", Codec.STRING), (config, value) -> config.templateTaskStation3Name = value, config -> config.templateTaskStation3Name).add()
            .append(new KeyedCodec<>("TemplateTaskStation3X", Codec.DOUBLE), (config, value) -> config.templateTaskStation3X = value, config -> config.templateTaskStation3X).add()
            .append(new KeyedCodec<>("TemplateTaskStation3Y", Codec.DOUBLE), (config, value) -> config.templateTaskStation3Y = value, config -> config.templateTaskStation3Y).add()
            .append(new KeyedCodec<>("TemplateTaskStation3Z", Codec.DOUBLE), (config, value) -> config.templateTaskStation3Z = value, config -> config.templateTaskStation3Z).add()
            .append(new KeyedCodec<>("TemplateTaskStation3HasSign", Codec.BOOLEAN), (config, value) -> config.templateTaskStation3HasSign = value, config -> config.templateTaskStation3HasSign).add()
            .append(new KeyedCodec<>("TemplateTaskStation4Name", Codec.STRING), (config, value) -> config.templateTaskStation4Name = value, config -> config.templateTaskStation4Name).add()
            .append(new KeyedCodec<>("TemplateTaskStation4X", Codec.DOUBLE), (config, value) -> config.templateTaskStation4X = value, config -> config.templateTaskStation4X).add()
            .append(new KeyedCodec<>("TemplateTaskStation4Y", Codec.DOUBLE), (config, value) -> config.templateTaskStation4Y = value, config -> config.templateTaskStation4Y).add()
            .append(new KeyedCodec<>("TemplateTaskStation4Z", Codec.DOUBLE), (config, value) -> config.templateTaskStation4Z = value, config -> config.templateTaskStation4Z).add()
            .append(new KeyedCodec<>("TemplateTaskStation4HasSign", Codec.BOOLEAN), (config, value) -> config.templateTaskStation4HasSign = value, config -> config.templateTaskStation4HasSign).add()
            .append(new KeyedCodec<>("TemplateTaskStation5Name", Codec.STRING), (config, value) -> config.templateTaskStation5Name = value, config -> config.templateTaskStation5Name).add()
            .append(new KeyedCodec<>("TemplateTaskStation5X", Codec.DOUBLE), (config, value) -> config.templateTaskStation5X = value, config -> config.templateTaskStation5X).add()
            .append(new KeyedCodec<>("TemplateTaskStation5Y", Codec.DOUBLE), (config, value) -> config.templateTaskStation5Y = value, config -> config.templateTaskStation5Y).add()
            .append(new KeyedCodec<>("TemplateTaskStation5Z", Codec.DOUBLE), (config, value) -> config.templateTaskStation5Z = value, config -> config.templateTaskStation5Z).add()
            .append(new KeyedCodec<>("TemplateTaskStation5HasSign", Codec.BOOLEAN), (config, value) -> config.templateTaskStation5HasSign = value, config -> config.templateTaskStation5HasSign).add()
            .append(new KeyedCodec<>("TemplateTaskStation6Name", Codec.STRING), (config, value) -> config.templateTaskStation6Name = value, config -> config.templateTaskStation6Name).add()
            .append(new KeyedCodec<>("TemplateTaskStation6X", Codec.DOUBLE), (config, value) -> config.templateTaskStation6X = value, config -> config.templateTaskStation6X).add()
            .append(new KeyedCodec<>("TemplateTaskStation6Y", Codec.DOUBLE), (config, value) -> config.templateTaskStation6Y = value, config -> config.templateTaskStation6Y).add()
            .append(new KeyedCodec<>("TemplateTaskStation6Z", Codec.DOUBLE), (config, value) -> config.templateTaskStation6Z = value, config -> config.templateTaskStation6Z).add()
            .append(new KeyedCodec<>("TemplateTaskStation6HasSign", Codec.BOOLEAN), (config, value) -> config.templateTaskStation6HasSign = value, config -> config.templateTaskStation6HasSign).add()
            .append(new KeyedCodec<>("TemplatePenX", Codec.DOUBLE), (config, value) -> config.templatePenX = value, config -> config.templatePenX).add()
            .append(new KeyedCodec<>("TemplatePenY", Codec.DOUBLE), (config, value) -> config.templatePenY = value, config -> config.templatePenY).add()
            .append(new KeyedCodec<>("TemplatePenZ", Codec.DOUBLE), (config, value) -> config.templatePenZ = value, config -> config.templatePenZ).add()
            .append(new KeyedCodec<>("TemplatePenSet", Codec.BOOLEAN), (config, value) -> config.templatePenSet = value, config -> config.templatePenSet).add()
            .append(new KeyedCodec<>("TemplatePenGateYawDegrees", Codec.INTEGER), (config, value) -> config.templatePenGateYawDegrees = value, config -> config.templatePenGateYawDegrees).add()
            .append(new KeyedCodec<>("TemplatePenInteriorSide", Codec.INTEGER), (config, value) -> config.templatePenInteriorSide = value, config -> config.templatePenInteriorSide).add()
            .append(new KeyedCodec<>("TemplatePenHasGateBlock", Codec.BOOLEAN), (config, value) -> config.templatePenHasGateBlock = value, config -> config.templatePenHasGateBlock).add()
            .append(new KeyedCodec<>("TemplatePenGateDouble", Codec.BOOLEAN), (config, value) -> config.templatePenGateDouble = value, config -> config.templatePenGateDouble).add()
            .append(new KeyedCodec<>("TemplatePenGatePanelAX", Codec.INTEGER), (config, value) -> config.templatePenGatePanelAX = value, config -> config.templatePenGatePanelAX).add()
            .append(new KeyedCodec<>("TemplatePenGatePanelAY", Codec.INTEGER), (config, value) -> config.templatePenGatePanelAY = value, config -> config.templatePenGatePanelAY).add()
            .append(new KeyedCodec<>("TemplatePenGatePanelAZ", Codec.INTEGER), (config, value) -> config.templatePenGatePanelAZ = value, config -> config.templatePenGatePanelAZ).add()
            .append(new KeyedCodec<>("TemplatePenGatePanelBX", Codec.INTEGER), (config, value) -> config.templatePenGatePanelBX = value, config -> config.templatePenGatePanelBX).add()
            .append(new KeyedCodec<>("TemplatePenGatePanelBY", Codec.INTEGER), (config, value) -> config.templatePenGatePanelBY = value, config -> config.templatePenGatePanelBY).add()
            .append(new KeyedCodec<>("TemplatePenGatePanelBZ", Codec.INTEGER), (config, value) -> config.templatePenGatePanelBZ = value, config -> config.templatePenGatePanelBZ).add()
            .append(new KeyedCodec<>("TemplatePenGateMirrored", Codec.BOOLEAN), (config, value) -> config.templatePenGateMirrored = value, config -> config.templatePenGateMirrored).add()
            .append(new KeyedCodec<>("TemplateExitGate1X", Codec.DOUBLE), (config, value) -> config.templateExitGate1X = value, config -> config.templateExitGate1X).add()
            .append(new KeyedCodec<>("TemplateExitGate1Y", Codec.DOUBLE), (config, value) -> config.templateExitGate1Y = value, config -> config.templateExitGate1Y).add()
            .append(new KeyedCodec<>("TemplateExitGate1Z", Codec.DOUBLE), (config, value) -> config.templateExitGate1Z = value, config -> config.templateExitGate1Z).add()
            .append(new KeyedCodec<>("TemplateExitGate1Set", Codec.BOOLEAN), (config, value) -> config.templateExitGate1Set = value, config -> config.templateExitGate1Set).add()
            .append(new KeyedCodec<>("TemplateExitGate1YawDegrees", Codec.INTEGER), (config, value) -> config.templateExitGate1YawDegrees = value, config -> config.templateExitGate1YawDegrees).add()
            .append(new KeyedCodec<>("TemplateExitGate1PanelAX", Codec.INTEGER), (config, value) -> config.templateExitGate1PanelAX = value, config -> config.templateExitGate1PanelAX).add()
            .append(new KeyedCodec<>("TemplateExitGate1PanelAY", Codec.INTEGER), (config, value) -> config.templateExitGate1PanelAY = value, config -> config.templateExitGate1PanelAY).add()
            .append(new KeyedCodec<>("TemplateExitGate1PanelAZ", Codec.INTEGER), (config, value) -> config.templateExitGate1PanelAZ = value, config -> config.templateExitGate1PanelAZ).add()
            .append(new KeyedCodec<>("TemplateExitGate1PanelBX", Codec.INTEGER), (config, value) -> config.templateExitGate1PanelBX = value, config -> config.templateExitGate1PanelBX).add()
            .append(new KeyedCodec<>("TemplateExitGate1PanelBY", Codec.INTEGER), (config, value) -> config.templateExitGate1PanelBY = value, config -> config.templateExitGate1PanelBY).add()
            .append(new KeyedCodec<>("TemplateExitGate1PanelBZ", Codec.INTEGER), (config, value) -> config.templateExitGate1PanelBZ = value, config -> config.templateExitGate1PanelBZ).add()
            .append(new KeyedCodec<>("TemplateExitGate1ExteriorSide", Codec.INTEGER), (config, value) -> config.templateExitGate1ExteriorSide = value, config -> config.templateExitGate1ExteriorSide).add()
            .append(new KeyedCodec<>("TemplateExitGate2X", Codec.DOUBLE), (config, value) -> config.templateExitGate2X = value, config -> config.templateExitGate2X).add()
            .append(new KeyedCodec<>("TemplateExitGate2Y", Codec.DOUBLE), (config, value) -> config.templateExitGate2Y = value, config -> config.templateExitGate2Y).add()
            .append(new KeyedCodec<>("TemplateExitGate2Z", Codec.DOUBLE), (config, value) -> config.templateExitGate2Z = value, config -> config.templateExitGate2Z).add()
            .append(new KeyedCodec<>("TemplateExitGate2Set", Codec.BOOLEAN), (config, value) -> config.templateExitGate2Set = value, config -> config.templateExitGate2Set).add()
            .append(new KeyedCodec<>("TemplateExitGate2YawDegrees", Codec.INTEGER), (config, value) -> config.templateExitGate2YawDegrees = value, config -> config.templateExitGate2YawDegrees).add()
            .append(new KeyedCodec<>("TemplateExitGate2PanelAX", Codec.INTEGER), (config, value) -> config.templateExitGate2PanelAX = value, config -> config.templateExitGate2PanelAX).add()
            .append(new KeyedCodec<>("TemplateExitGate2PanelAY", Codec.INTEGER), (config, value) -> config.templateExitGate2PanelAY = value, config -> config.templateExitGate2PanelAY).add()
            .append(new KeyedCodec<>("TemplateExitGate2PanelAZ", Codec.INTEGER), (config, value) -> config.templateExitGate2PanelAZ = value, config -> config.templateExitGate2PanelAZ).add()
            .append(new KeyedCodec<>("TemplateExitGate2PanelBX", Codec.INTEGER), (config, value) -> config.templateExitGate2PanelBX = value, config -> config.templateExitGate2PanelBX).add()
            .append(new KeyedCodec<>("TemplateExitGate2PanelBY", Codec.INTEGER), (config, value) -> config.templateExitGate2PanelBY = value, config -> config.templateExitGate2PanelBY).add()
            .append(new KeyedCodec<>("TemplateExitGate2PanelBZ", Codec.INTEGER), (config, value) -> config.templateExitGate2PanelBZ = value, config -> config.templateExitGate2PanelBZ).add()
            .append(new KeyedCodec<>("TemplateExitGate2ExteriorSide", Codec.INTEGER), (config, value) -> config.templateExitGate2ExteriorSide = value, config -> config.templateExitGate2ExteriorSide).add()
            .append(new KeyedCodec<>("TemplateEndScreenAnimalsX", Codec.DOUBLE), (config, value) -> config.templateEndScreenAnimalsX = value, config -> config.templateEndScreenAnimalsX).add()
            .append(new KeyedCodec<>("TemplateEndScreenAnimalsY", Codec.DOUBLE), (config, value) -> config.templateEndScreenAnimalsY = value, config -> config.templateEndScreenAnimalsY).add()
            .append(new KeyedCodec<>("TemplateEndScreenAnimalsZ", Codec.DOUBLE), (config, value) -> config.templateEndScreenAnimalsZ = value, config -> config.templateEndScreenAnimalsZ).add()
            .append(new KeyedCodec<>("TemplateEndScreenAnimalsYaw", Codec.DOUBLE), (config, value) -> config.templateEndScreenAnimalsYaw = value, config -> config.templateEndScreenAnimalsYaw).add()
            .append(new KeyedCodec<>("TemplateEndScreenAnimalsPitch", Codec.DOUBLE), (config, value) -> config.templateEndScreenAnimalsPitch = value, config -> config.templateEndScreenAnimalsPitch).add()
            .append(new KeyedCodec<>("TemplateEndScreenAnimalsSet", Codec.BOOLEAN), (config, value) -> config.templateEndScreenAnimalsSet = value, config -> config.templateEndScreenAnimalsSet).add()
            .append(new KeyedCodec<>("TemplateEndScreenFarmerX", Codec.DOUBLE), (config, value) -> config.templateEndScreenFarmerX = value, config -> config.templateEndScreenFarmerX).add()
            .append(new KeyedCodec<>("TemplateEndScreenFarmerY", Codec.DOUBLE), (config, value) -> config.templateEndScreenFarmerY = value, config -> config.templateEndScreenFarmerY).add()
            .append(new KeyedCodec<>("TemplateEndScreenFarmerZ", Codec.DOUBLE), (config, value) -> config.templateEndScreenFarmerZ = value, config -> config.templateEndScreenFarmerZ).add()
            .append(new KeyedCodec<>("TemplateEndScreenFarmerYaw", Codec.DOUBLE), (config, value) -> config.templateEndScreenFarmerYaw = value, config -> config.templateEndScreenFarmerYaw).add()
            .append(new KeyedCodec<>("TemplateEndScreenFarmerPitch", Codec.DOUBLE), (config, value) -> config.templateEndScreenFarmerPitch = value, config -> config.templateEndScreenFarmerPitch).add()
            .append(new KeyedCodec<>("TemplateEndScreenFarmerSet", Codec.BOOLEAN), (config, value) -> config.templateEndScreenFarmerSet = value, config -> config.templateEndScreenFarmerSet).add()
            .append(new KeyedCodec<>("TemplatePenPigX", Codec.DOUBLE), (config, value) -> config.animalPens[0].x = value, config -> config.animalPens[0].x).add()
            .append(new KeyedCodec<>("TemplatePenPigY", Codec.DOUBLE), (config, value) -> config.animalPens[0].y = value, config -> config.animalPens[0].y).add()
            .append(new KeyedCodec<>("TemplatePenPigZ", Codec.DOUBLE), (config, value) -> config.animalPens[0].z = value, config -> config.animalPens[0].z).add()
            .append(new KeyedCodec<>("TemplatePenPigSet", Codec.BOOLEAN), (config, value) -> config.animalPens[0].set = value, config -> config.animalPens[0].set).add()
            .append(new KeyedCodec<>("TemplatePenPigGateYawDegrees", Codec.INTEGER), (config, value) -> config.animalPens[0].gateYawDegrees = value, config -> config.animalPens[0].gateYawDegrees).add()
            .append(new KeyedCodec<>("TemplatePenPigInteriorSide", Codec.INTEGER), (config, value) -> config.animalPens[0].interiorSide = value, config -> config.animalPens[0].interiorSide).add()
            .append(new KeyedCodec<>("TemplatePenPigHasGateBlock", Codec.BOOLEAN), (config, value) -> config.animalPens[0].hasGateBlock = value, config -> config.animalPens[0].hasGateBlock).add()
            .append(new KeyedCodec<>("TemplatePenPigGateDouble", Codec.BOOLEAN), (config, value) -> config.animalPens[0].gateDouble = value, config -> config.animalPens[0].gateDouble).add()
            .append(new KeyedCodec<>("TemplatePenPigGatePanelAX", Codec.INTEGER), (config, value) -> config.animalPens[0].panelAX = value, config -> config.animalPens[0].panelAX).add()
            .append(new KeyedCodec<>("TemplatePenPigGatePanelAY", Codec.INTEGER), (config, value) -> config.animalPens[0].panelAY = value, config -> config.animalPens[0].panelAY).add()
            .append(new KeyedCodec<>("TemplatePenPigGatePanelAZ", Codec.INTEGER), (config, value) -> config.animalPens[0].panelAZ = value, config -> config.animalPens[0].panelAZ).add()
            .append(new KeyedCodec<>("TemplatePenPigGatePanelBX", Codec.INTEGER), (config, value) -> config.animalPens[0].panelBX = value, config -> config.animalPens[0].panelBX).add()
            .append(new KeyedCodec<>("TemplatePenPigGatePanelBY", Codec.INTEGER), (config, value) -> config.animalPens[0].panelBY = value, config -> config.animalPens[0].panelBY).add()
            .append(new KeyedCodec<>("TemplatePenPigGatePanelBZ", Codec.INTEGER), (config, value) -> config.animalPens[0].panelBZ = value, config -> config.animalPens[0].panelBZ).add()
            .append(new KeyedCodec<>("TemplatePenPigGateMirrored", Codec.BOOLEAN), (config, value) -> config.animalPens[0].gateMirrored = value, config -> config.animalPens[0].gateMirrored).add()
            .append(new KeyedCodec<>("TemplatePenCowX", Codec.DOUBLE), (config, value) -> config.animalPens[1].x = value, config -> config.animalPens[1].x).add()
            .append(new KeyedCodec<>("TemplatePenCowY", Codec.DOUBLE), (config, value) -> config.animalPens[1].y = value, config -> config.animalPens[1].y).add()
            .append(new KeyedCodec<>("TemplatePenCowZ", Codec.DOUBLE), (config, value) -> config.animalPens[1].z = value, config -> config.animalPens[1].z).add()
            .append(new KeyedCodec<>("TemplatePenCowSet", Codec.BOOLEAN), (config, value) -> config.animalPens[1].set = value, config -> config.animalPens[1].set).add()
            .append(new KeyedCodec<>("TemplatePenCowGateYawDegrees", Codec.INTEGER), (config, value) -> config.animalPens[1].gateYawDegrees = value, config -> config.animalPens[1].gateYawDegrees).add()
            .append(new KeyedCodec<>("TemplatePenCowInteriorSide", Codec.INTEGER), (config, value) -> config.animalPens[1].interiorSide = value, config -> config.animalPens[1].interiorSide).add()
            .append(new KeyedCodec<>("TemplatePenCowHasGateBlock", Codec.BOOLEAN), (config, value) -> config.animalPens[1].hasGateBlock = value, config -> config.animalPens[1].hasGateBlock).add()
            .append(new KeyedCodec<>("TemplatePenCowGateDouble", Codec.BOOLEAN), (config, value) -> config.animalPens[1].gateDouble = value, config -> config.animalPens[1].gateDouble).add()
            .append(new KeyedCodec<>("TemplatePenCowGatePanelAX", Codec.INTEGER), (config, value) -> config.animalPens[1].panelAX = value, config -> config.animalPens[1].panelAX).add()
            .append(new KeyedCodec<>("TemplatePenCowGatePanelAY", Codec.INTEGER), (config, value) -> config.animalPens[1].panelAY = value, config -> config.animalPens[1].panelAY).add()
            .append(new KeyedCodec<>("TemplatePenCowGatePanelAZ", Codec.INTEGER), (config, value) -> config.animalPens[1].panelAZ = value, config -> config.animalPens[1].panelAZ).add()
            .append(new KeyedCodec<>("TemplatePenCowGatePanelBX", Codec.INTEGER), (config, value) -> config.animalPens[1].panelBX = value, config -> config.animalPens[1].panelBX).add()
            .append(new KeyedCodec<>("TemplatePenCowGatePanelBY", Codec.INTEGER), (config, value) -> config.animalPens[1].panelBY = value, config -> config.animalPens[1].panelBY).add()
            .append(new KeyedCodec<>("TemplatePenCowGatePanelBZ", Codec.INTEGER), (config, value) -> config.animalPens[1].panelBZ = value, config -> config.animalPens[1].panelBZ).add()
            .append(new KeyedCodec<>("TemplatePenCowGateMirrored", Codec.BOOLEAN), (config, value) -> config.animalPens[1].gateMirrored = value, config -> config.animalPens[1].gateMirrored).add()
            .append(new KeyedCodec<>("TemplatePenSheepX", Codec.DOUBLE), (config, value) -> config.animalPens[2].x = value, config -> config.animalPens[2].x).add()
            .append(new KeyedCodec<>("TemplatePenSheepY", Codec.DOUBLE), (config, value) -> config.animalPens[2].y = value, config -> config.animalPens[2].y).add()
            .append(new KeyedCodec<>("TemplatePenSheepZ", Codec.DOUBLE), (config, value) -> config.animalPens[2].z = value, config -> config.animalPens[2].z).add()
            .append(new KeyedCodec<>("TemplatePenSheepSet", Codec.BOOLEAN), (config, value) -> config.animalPens[2].set = value, config -> config.animalPens[2].set).add()
            .append(new KeyedCodec<>("TemplatePenSheepGateYawDegrees", Codec.INTEGER), (config, value) -> config.animalPens[2].gateYawDegrees = value, config -> config.animalPens[2].gateYawDegrees).add()
            .append(new KeyedCodec<>("TemplatePenSheepInteriorSide", Codec.INTEGER), (config, value) -> config.animalPens[2].interiorSide = value, config -> config.animalPens[2].interiorSide).add()
            .append(new KeyedCodec<>("TemplatePenSheepHasGateBlock", Codec.BOOLEAN), (config, value) -> config.animalPens[2].hasGateBlock = value, config -> config.animalPens[2].hasGateBlock).add()
            .append(new KeyedCodec<>("TemplatePenSheepGateDouble", Codec.BOOLEAN), (config, value) -> config.animalPens[2].gateDouble = value, config -> config.animalPens[2].gateDouble).add()
            .append(new KeyedCodec<>("TemplatePenSheepGatePanelAX", Codec.INTEGER), (config, value) -> config.animalPens[2].panelAX = value, config -> config.animalPens[2].panelAX).add()
            .append(new KeyedCodec<>("TemplatePenSheepGatePanelAY", Codec.INTEGER), (config, value) -> config.animalPens[2].panelAY = value, config -> config.animalPens[2].panelAY).add()
            .append(new KeyedCodec<>("TemplatePenSheepGatePanelAZ", Codec.INTEGER), (config, value) -> config.animalPens[2].panelAZ = value, config -> config.animalPens[2].panelAZ).add()
            .append(new KeyedCodec<>("TemplatePenSheepGatePanelBX", Codec.INTEGER), (config, value) -> config.animalPens[2].panelBX = value, config -> config.animalPens[2].panelBX).add()
            .append(new KeyedCodec<>("TemplatePenSheepGatePanelBY", Codec.INTEGER), (config, value) -> config.animalPens[2].panelBY = value, config -> config.animalPens[2].panelBY).add()
            .append(new KeyedCodec<>("TemplatePenSheepGatePanelBZ", Codec.INTEGER), (config, value) -> config.animalPens[2].panelBZ = value, config -> config.animalPens[2].panelBZ).add()
            .append(new KeyedCodec<>("TemplatePenSheepGateMirrored", Codec.BOOLEAN), (config, value) -> config.animalPens[2].gateMirrored = value, config -> config.animalPens[2].gateMirrored).add()
            .append(new KeyedCodec<>("TemplatePenGoatX", Codec.DOUBLE), (config, value) -> config.animalPens[3].x = value, config -> config.animalPens[3].x).add()
            .append(new KeyedCodec<>("TemplatePenGoatY", Codec.DOUBLE), (config, value) -> config.animalPens[3].y = value, config -> config.animalPens[3].y).add()
            .append(new KeyedCodec<>("TemplatePenGoatZ", Codec.DOUBLE), (config, value) -> config.animalPens[3].z = value, config -> config.animalPens[3].z).add()
            .append(new KeyedCodec<>("TemplatePenGoatSet", Codec.BOOLEAN), (config, value) -> config.animalPens[3].set = value, config -> config.animalPens[3].set).add()
            .append(new KeyedCodec<>("TemplatePenGoatGateYawDegrees", Codec.INTEGER), (config, value) -> config.animalPens[3].gateYawDegrees = value, config -> config.animalPens[3].gateYawDegrees).add()
            .append(new KeyedCodec<>("TemplatePenGoatInteriorSide", Codec.INTEGER), (config, value) -> config.animalPens[3].interiorSide = value, config -> config.animalPens[3].interiorSide).add()
            .append(new KeyedCodec<>("TemplatePenGoatHasGateBlock", Codec.BOOLEAN), (config, value) -> config.animalPens[3].hasGateBlock = value, config -> config.animalPens[3].hasGateBlock).add()
            .append(new KeyedCodec<>("TemplatePenGoatGateDouble", Codec.BOOLEAN), (config, value) -> config.animalPens[3].gateDouble = value, config -> config.animalPens[3].gateDouble).add()
            .append(new KeyedCodec<>("TemplatePenGoatGatePanelAX", Codec.INTEGER), (config, value) -> config.animalPens[3].panelAX = value, config -> config.animalPens[3].panelAX).add()
            .append(new KeyedCodec<>("TemplatePenGoatGatePanelAY", Codec.INTEGER), (config, value) -> config.animalPens[3].panelAY = value, config -> config.animalPens[3].panelAY).add()
            .append(new KeyedCodec<>("TemplatePenGoatGatePanelAZ", Codec.INTEGER), (config, value) -> config.animalPens[3].panelAZ = value, config -> config.animalPens[3].panelAZ).add()
            .append(new KeyedCodec<>("TemplatePenGoatGatePanelBX", Codec.INTEGER), (config, value) -> config.animalPens[3].panelBX = value, config -> config.animalPens[3].panelBX).add()
            .append(new KeyedCodec<>("TemplatePenGoatGatePanelBY", Codec.INTEGER), (config, value) -> config.animalPens[3].panelBY = value, config -> config.animalPens[3].panelBY).add()
            .append(new KeyedCodec<>("TemplatePenGoatGatePanelBZ", Codec.INTEGER), (config, value) -> config.animalPens[3].panelBZ = value, config -> config.animalPens[3].panelBZ).add()
            .append(new KeyedCodec<>("TemplatePenGoatGateMirrored", Codec.BOOLEAN), (config, value) -> config.animalPens[3].gateMirrored = value, config -> config.animalPens[3].gateMirrored).add()
            .build();
    public void copyInstanceFrom(GameConfig other) {
        this.farmTemplateName = other.farmTemplateName;
        this.instanceArrivalX = other.instanceArrivalX;
        this.instanceArrivalY = other.instanceArrivalY;
        this.instanceArrivalZ = other.instanceArrivalZ;
        this.instanceArrivalSet = other.instanceArrivalSet;
        this.templateAnimalSpawnX = other.templateAnimalSpawnX;
        this.templateAnimalSpawnY = other.templateAnimalSpawnY;
        this.templateAnimalSpawnZ = other.templateAnimalSpawnZ;
        this.templateAnimalSpawnSet = other.templateAnimalSpawnSet;
        this.templateFarmerSpawnX = other.templateFarmerSpawnX;
        this.templateFarmerSpawnY = other.templateFarmerSpawnY;
        this.templateFarmerSpawnZ = other.templateFarmerSpawnZ;
        this.templateFarmerSpawnSet = other.templateFarmerSpawnSet;
        this.templateTaskStation1Name = other.templateTaskStation1Name;
        this.templateTaskStation1X = other.templateTaskStation1X;
        this.templateTaskStation1Y = other.templateTaskStation1Y;
        this.templateTaskStation1Z = other.templateTaskStation1Z;
        this.templateTaskStation1HasSign = other.templateTaskStation1HasSign;
        this.templateTaskStation2Name = other.templateTaskStation2Name;
        this.templateTaskStation2X = other.templateTaskStation2X;
        this.templateTaskStation2Y = other.templateTaskStation2Y;
        this.templateTaskStation2Z = other.templateTaskStation2Z;
        this.templateTaskStation2HasSign = other.templateTaskStation2HasSign;
        this.templateTaskStation3Name = other.templateTaskStation3Name;
        this.templateTaskStation3X = other.templateTaskStation3X;
        this.templateTaskStation3Y = other.templateTaskStation3Y;
        this.templateTaskStation3Z = other.templateTaskStation3Z;
        this.templateTaskStation3HasSign = other.templateTaskStation3HasSign;
        this.templateTaskStation4Name = other.templateTaskStation4Name;
        this.templateTaskStation4X = other.templateTaskStation4X;
        this.templateTaskStation4Y = other.templateTaskStation4Y;
        this.templateTaskStation4Z = other.templateTaskStation4Z;
        this.templateTaskStation4HasSign = other.templateTaskStation4HasSign;
        this.templateTaskStation5Name = other.templateTaskStation5Name;
        this.templateTaskStation5X = other.templateTaskStation5X;
        this.templateTaskStation5Y = other.templateTaskStation5Y;
        this.templateTaskStation5Z = other.templateTaskStation5Z;
        this.templateTaskStation5HasSign = other.templateTaskStation5HasSign;
        this.templateTaskStation6Name = other.templateTaskStation6Name;
        this.templateTaskStation6X = other.templateTaskStation6X;
        this.templateTaskStation6Y = other.templateTaskStation6Y;
        this.templateTaskStation6Z = other.templateTaskStation6Z;
        this.templateTaskStation6HasSign = other.templateTaskStation6HasSign;
        this.templatePenX = other.templatePenX;
        this.templatePenY = other.templatePenY;
        this.templatePenZ = other.templatePenZ;
        this.templatePenSet = other.templatePenSet;
        this.templatePenGateYawDegrees = other.templatePenGateYawDegrees;
        this.templatePenInteriorSide = other.templatePenInteriorSide;
        this.templatePenHasGateBlock = other.templatePenHasGateBlock;
        this.templatePenGateDouble = other.templatePenGateDouble;
        this.templatePenGatePanelAX = other.templatePenGatePanelAX;
        this.templatePenGatePanelAY = other.templatePenGatePanelAY;
        this.templatePenGatePanelAZ = other.templatePenGatePanelAZ;
        this.templatePenGatePanelBX = other.templatePenGatePanelBX;
        this.templatePenGatePanelBY = other.templatePenGatePanelBY;
        this.templatePenGatePanelBZ = other.templatePenGatePanelBZ;
        this.templatePenGateMirrored = other.templatePenGateMirrored;
        this.templateExitGate1X = other.templateExitGate1X;
        this.templateExitGate1Y = other.templateExitGate1Y;
        this.templateExitGate1Z = other.templateExitGate1Z;
        this.templateExitGate1Set = other.templateExitGate1Set;
        this.templateExitGate1YawDegrees = other.templateExitGate1YawDegrees;
        this.templateExitGate1PanelAX = other.templateExitGate1PanelAX;
        this.templateExitGate1PanelAY = other.templateExitGate1PanelAY;
        this.templateExitGate1PanelAZ = other.templateExitGate1PanelAZ;
        this.templateExitGate1PanelBX = other.templateExitGate1PanelBX;
        this.templateExitGate1PanelBY = other.templateExitGate1PanelBY;
        this.templateExitGate1PanelBZ = other.templateExitGate1PanelBZ;
        this.templateExitGate1ExteriorSide = other.templateExitGate1ExteriorSide;
        this.templateExitGate2X = other.templateExitGate2X;
        this.templateExitGate2Y = other.templateExitGate2Y;
        this.templateExitGate2Z = other.templateExitGate2Z;
        this.templateExitGate2Set = other.templateExitGate2Set;
        this.templateExitGate2YawDegrees = other.templateExitGate2YawDegrees;
        this.templateExitGate2PanelAX = other.templateExitGate2PanelAX;
        this.templateExitGate2PanelAY = other.templateExitGate2PanelAY;
        this.templateExitGate2PanelAZ = other.templateExitGate2PanelAZ;
        this.templateExitGate2PanelBX = other.templateExitGate2PanelBX;
        this.templateExitGate2PanelBY = other.templateExitGate2PanelBY;
        this.templateExitGate2PanelBZ = other.templateExitGate2PanelBZ;
        this.templateExitGate2ExteriorSide = other.templateExitGate2ExteriorSide;
        this.templateEndScreenAnimalsX = other.templateEndScreenAnimalsX;
        this.templateEndScreenAnimalsY = other.templateEndScreenAnimalsY;
        this.templateEndScreenAnimalsZ = other.templateEndScreenAnimalsZ;
        this.templateEndScreenAnimalsYaw = other.templateEndScreenAnimalsYaw;
        this.templateEndScreenAnimalsPitch = other.templateEndScreenAnimalsPitch;
        this.templateEndScreenAnimalsSet = other.templateEndScreenAnimalsSet;
        this.templateEndScreenFarmerX = other.templateEndScreenFarmerX;
        this.templateEndScreenFarmerY = other.templateEndScreenFarmerY;
        this.templateEndScreenFarmerZ = other.templateEndScreenFarmerZ;
        this.templateEndScreenFarmerYaw = other.templateEndScreenFarmerYaw;
        this.templateEndScreenFarmerPitch = other.templateEndScreenFarmerPitch;
        this.templateEndScreenFarmerSet = other.templateEndScreenFarmerSet;
            for (int i = 0; i < animalPens.length; i++) {
            animalPens[i].copyFrom(other.animalPens[i]);
        }
    }
public static final BuilderCodec<GameConfig> TESTING_CODEC = BuilderCodec.builder(GameConfig.class, GameConfig::new)
            .append(new KeyedCodec<>("DummyModelAsset", Codec.STRING), (config, value) -> config.dummyModelAsset = value, config -> config.dummyModelAsset).add()
            .append(new KeyedCodec<>("DummyAnimalModelAsset", Codec.STRING), (config, value) -> config.dummyAnimalModelAsset = value, config -> config.dummyAnimalModelAsset).add()
            .append(new KeyedCodec<>("DummyFarmerModelAsset", Codec.STRING), (config, value) -> config.dummyFarmerModelAsset = value, config -> config.dummyFarmerModelAsset).add()
            .append(new KeyedCodec<>("DummyWanderRadius", Codec.DOUBLE), (config, value) -> config.dummyWanderRadius = value, config -> config.dummyWanderRadius).add()
            .build();
    public void copyTestingFrom(GameConfig other) {
        this.dummyModelAsset = other.dummyModelAsset;
        this.dummyAnimalModelAsset = other.dummyAnimalModelAsset;
        this.dummyFarmerModelAsset = other.dummyFarmerModelAsset;
        this.dummyWanderRadius = other.dummyWanderRadius;
    }

    // How many Barn Escape matches may run at the same time
    // (concurrent matches, each in its own farm-template copy).
    // The shared lobby queue reopens as soon as a match launches;
    // its countdown only runs while a match slot is free and no
    // farm copy is being prepared. match.json key:
    // MaxConcurrentMatches. Default: 5, clamped 1-20. Set 1 for
    // the old one-match-at-a-time behaviour.
    public int maxConcurrentMatches = 5;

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

    // Big centre-screen scramble countdown: show it for the
    // final this-many seconds of the scramble. 0 (the default)
    // means the WHOLE scramble, however long scrambleSeconds
    // is — so tuning the scramble length never silently cuts
    // the countdown short. A positive number shows only that
    // final stretch; -1 turns the on-screen scramble countdown
    // off. Live key: ScrambleCountdownDisplaySeconds in
    // match.json. Clamped to -1..120, and never wider than
    // the scramble itself (see scrambleCountdownDisplayWindow).
    public int scrambleCountdownDisplaySeconds = 0;

    // How long a teammate must hold interact on a pen to rescue a penned animal, in seconds.
    // From config.yml: rescue_hold_seconds. Default: 5.
    public int rescueHoldSeconds = 5;

    // How long the lobby countdown lasts, in seconds, once enough players are queued.
    // From config.yml: lobby_countdown_seconds. Default: 60.
    public int lobbyCountdownSeconds = 60;

    // How many seconds the lobby countdown jumps to when the lobby fills to max players.
    // From config.yml: lobby_countdown_full_seconds. Default: 10.
    public int lobbyCountdownFullSeconds = 10;

    // Big centre-screen lobby countdown: show it for the final
    // this-many seconds while queued players stand on the pads
    // (default 5, so 5-4-3-2-1). 0 turns the on-screen lobby
    // countdown off; chat messages are unaffected. Live key:
    // LobbyCountdownDisplaySeconds in lobby.json. Clamped to
    // 0..lobbyCountdownSeconds — a window wider than the
    // countdown itself would just mean "the whole countdown".
    public int lobbyCountdownDisplaySeconds = 5;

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

    // DbD-style task stations (Alayna, 2026-12-11). Default: 2
    // animals may work one station at the same time; a third is
    // told the station is full. Progress is shared and stays
    // when workers leave.
    public int taskMaxWorkers = 2;
    // Farmer messing a station up while nobody works it: each
    // right-click removes this many hits (default 1), then that
    // station cannot be messed up again for the cooldown
    // (default 10 seconds). Completed stations are safe.
    public int taskFarmerRegressHits = 1;
    public int taskFarmerRegressCooldownSeconds = 10;
    // Aim-only prompts: how far away (blocks) a sign/gate/chicken
    // can be and still show its prompt when pointed at. The
    // server checks the look ray itself, so this works in
    // locked third person. Default 6 (raised from 4.5 on
    // 2026-12-12: prompts only showed at really close range;
    // a saved 4.5 migrates to 6 in clamp() below).
    public double aimPromptRange = 6.0;
    // Approach HUD (Alayna, 2026-12-12): approaching a station
    // or the gate shows a styled HUD hint ("Right-click the
    // crank feed winch to start") within this many blocks.
    // Proximity is fine for a hint; the hover prompt itself is
    // the vanilla crosshair prompt with just the station name.
    // Default 4.5, clamped 2-8.
    public double approachPromptRange = 4.5;
    // Station glow (Alayna, 2026-12-12): active task signs
    // sparkle faint amber while PLAYING (particles on the
    // sign On state, no Light — light pools made entity
    // lighting look strange, Alayna 2026-12-12; the invisible
    // block above was not visible in
    // daylight), completed stations stop. Everyone sees it,
    // farmer included — it marks live stations. Default: true.
    public boolean stationGlowEnabled = true;
    // Rescue hold: aim at the gate and hold F within this many
    // blocks of it. Default 3.5 (third-person friendly).
    public double rescueRange = 3.5;
    // Farmer grab: the farmer must look directly at a free
    // chicken within this many blocks. Default 3.
    public double farmerGrabRange = 3.0;
    // Block-breaking guard: during a match, a break whose target
    // is farther than this from the player is cancelled (the
    // offset-break bug broke blocks several blocks away).
    // Setup building outside a match is untouched. Default 5.
    public double maxBlockBreakReach = 5.0;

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

    // Exit gates (simple version, 2026-12-15; dramatic rework
    // later): hold F at a ready exit gate this long to escape.
    // From match.yml: exit_gate_hold_seconds. Default: 5.
    public int exitGateHoldSeconds = 5;

    // Aim at an exit gate and hold F within this distance.
    // From match.yml: exit_gate_range. Default: 3.5.
    public double exitGateRange = 3.5;
    // Walk this far past an open exit gate to count escaped.
    // From match.yml: exit_gate_escape_depth. Default: 2.5.
    public double exitGateEscapeDepth = 2.5;

    // Draft bonus per escape BEYOND the over-half win
    // threshold, so rescuing everyone still pays.
    // From match.yml: points_escape_bonus_beyond_threshold.
    // Default: 25. All point values revisited in points phase.
    public int pointsEscapeBonusBeyondThreshold = 25;

    // Draft points for the animal who completes a rescue
    // (frees the penned animals). From match.yml:
    // points_per_rescue. Default: 25. Points phase revisits.
    public int pointsPerRescue = 25;

    // End screen recap (Alayna, 2026-12-16): players stay in
    // the farm copy this long after the match, watching the
    // fixed farm shot + points. F skips to the lobby after
    // the skip delay. From match.yml. Defaults: 90 / 5.
    public int endScreenSeconds = 90;
    public int endScreenSkipAfterSeconds = 5;
    // Headline text per winner, customisable in match.json.
    public String endScreenAnimalsWinText = "THE ANIMALS ESCAPED!";
    public String endScreenFarmerWinText = "THE FARMER WINS!";

    // How far from a task station's centre a player can stand and
    // still count as working on it, in blocks. From config.yml:
    // task_station_radius. Default: 2.0 (the same as a lobby pad,
    // so a station is a 4-block-wide circle). Clamped to 0.5-10 below.
    public double taskStationRadius = 2.0;

    // The six task-station slots. One slot is one place on the farm
    // where animals do the timed-press task. From config.yml:
    // task_station_1_name / _x / _y / _z, and so on up to 6.
    //
    // A slot is EMPTY until it is set: its name is "" (empty) and
    // its numbers are 0, 0, 0. An empty name is what "not set"
    // means here — there is no separate "set" flag, because a
    // station at 0, 0, 0 is harmless (nobody works on it; it just
    // is not a station), unlike a teleport spawn at 0, 0, 0, which
    // killed a player in the live test on 2026-12-10. The safe
    // rule for stations is the opposite one: a slot with no name
    // is ignored entirely.
    //
    // Set a slot in-game with /haywiretask add --name=<name>
    // (operator only): stand where the station should be and run
    // it — the command fills the first empty slot and saves
    // config.json. Or type a name and numbers into config.json
    // by hand. Up to 6 stations can be defined (the scaling table
    // wants 6 for the biggest lobby); a match only uses the first
    // N defined stations, where N is the table's number for that
    // lobby size (see TaskManager.activate). Marker-based station
    // setup (placing a physical item) is a LATER piece — this
    // command is the simple, working version until then.

    // Unused (see the codec comment above). Empty by default;
    // a saved "Haywire_TaskSign" value is ignored.

    // Is there a station in this slot (1-6)? True only when its
    // name is not blank. TaskManager and the setup command both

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
    public String lobbyPadWorld = "lobby";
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


    // Separate-worlds Slice 0 spike: name of the farm template
    // instance asset on this server (created with the built-in
    // /instances edit new HaywireFarm --pack=ShatterpointStudio:HaywireMaps,
    // edited via /haywireinstance edit). Default matches the
    // docs walkthrough. Blank = spike refuses with a message.
    public String farmTemplateName = "HaywireFarm";

    // Where a player arrives inside a fresh farm copy (Slice 0
    // spike; later slices use per-role farm spawns in the
    // template). Set standing in the template edit world with
    // /haywireinstance setarrival. Only counts once set.
    public double instanceArrivalX = 0.0;
    public double instanceArrivalY = 0.0;
    public double instanceArrivalZ = 0.0;
    public boolean instanceArrivalSet = false;

    // Arrival point inside a fresh copy, or null if unset —
    // callers must refuse, never teleport to 0, 0, 0.
    public Vector3d instanceArrivalPosition() {
        if (!instanceArrivalSet) {
            return null;
        }
        return new Vector3d(instanceArrivalX, instanceArrivalY, instanceArrivalZ);
    }

    // End screen camera shots (Alayna, 2026-12-16): TWO fixed
    // shots in the farm template, one per winner, set standing
    // in the template editor looking at the farm with
    //   /haywireendscreen set --winner=animals
    //   /haywireendscreen set --winner=farmer
    // Position is the camera (eye) point; yaw/pitch are the
    // look direction in radians, as captured. Unset shot =
    // end screen keeps the player's current view (text only);
    // it never blocks a match. Final version dresses the
    // scene (cosmetics/animals, smoke/fire) around this shot.
    public double templateEndScreenAnimalsX = 0.0;
    public double templateEndScreenAnimalsY = 0.0;
    public double templateEndScreenAnimalsZ = 0.0;
    public double templateEndScreenAnimalsYaw = 0.0;
    public double templateEndScreenAnimalsPitch = 0.0;
    public boolean templateEndScreenAnimalsSet = false;
    public double templateEndScreenFarmerX = 0.0;
    public double templateEndScreenFarmerY = 0.0;
    public double templateEndScreenFarmerZ = 0.0;
    public double templateEndScreenFarmerYaw = 0.0;
    public double templateEndScreenFarmerPitch = 0.0;
    public boolean templateEndScreenFarmerSet = false;

    // One saved end screen shot. Null when unset.
    public record EndScreenShot(Vector3d position, double yawRadians, double pitchRadians) {}

    public EndScreenShot endScreenShot(boolean animalsWon) {
        if (animalsWon) {
            if (!templateEndScreenAnimalsSet) return null;
            return new EndScreenShot(new Vector3d(templateEndScreenAnimalsX,
                    templateEndScreenAnimalsY, templateEndScreenAnimalsZ),
                    templateEndScreenAnimalsYaw, templateEndScreenAnimalsPitch);
        }
        if (!templateEndScreenFarmerSet) return null;
        return new EndScreenShot(new Vector3d(templateEndScreenFarmerX,
                templateEndScreenFarmerY, templateEndScreenFarmerZ),
                templateEndScreenFarmerYaw, templateEndScreenFarmerPitch);
    }

    public void setEndScreenShot(boolean animalsWon, Vector3d position,
                                 double yawRadians, double pitchRadians) {
        if (animalsWon) {
            templateEndScreenAnimalsX = position.x();
            templateEndScreenAnimalsY = position.y();
            templateEndScreenAnimalsZ = position.z();
            templateEndScreenAnimalsYaw = yawRadians;
            templateEndScreenAnimalsPitch = pitchRadians;
            templateEndScreenAnimalsSet = true;
        } else {
            templateEndScreenFarmerX = position.x();
            templateEndScreenFarmerY = position.y();
            templateEndScreenFarmerZ = position.z();
            templateEndScreenFarmerYaw = yawRadians;
            templateEndScreenFarmerPitch = pitchRadians;
            templateEndScreenFarmerSet = true;
        }
    }

    // The lobby world name (Slice 1): LobbyPadWorld in
    // config.json, default "default". A blank saved value also
    // means "default" (old configs). Setup commands refuse
    // outside this world instead of redefining it from wherever
    // the operator stands (see WorldIdentity).
    public String lobbyWorldName() {
        return lobbyPadWorld == null || lobbyPadWorld.isBlank()
                ? "lobby" : lobbyPadWorld.trim();
    }

    // The farm template name, trimmed, never null.
    public String farmTemplateName() {
        return farmTemplateName == null ? "" : farmTemplateName.trim();
    }

    // Retired locked-prime experiment flag. Kept only so old
    // config.json files still load; the codec ignores any
    // saved value and always saves false (see CODEC above).
    // It failed live 2026-12-13 and must never reactivate.

    // Retired camera-mode/join-override keys, kept only so an
    // old config.json migrates without error. Never read.
    // Lobby return camera: "third" (default) or "first".
    // Applied unlocked to everyone returning to lobby.
    public String lobbyReturnCameraView = "third";

    // True unless LobbyReturnCameraView is exactly "first"
    // (any typo falls back to third, the chosen default).
    public boolean lobbyReturnThirdPerson() {
        return lobbyReturnCameraView == null
                || !lobbyReturnCameraView.trim().equalsIgnoreCase("first");
    }
    public String lobbyReturnCameraViewName() {
        return lobbyReturnThirdPerson() ? "third" : "first";
    }

    // End screen camera effect (Alayna, 2026-12-16): she
    // noticed a painterly wash / soft edges on the fixed
    // recap shot and asked to keep it subtle with options
    // in config. Honest mechanism note: Haywire previously
    // sent NO depth-of-field or FOV (both null in
    // ServerCameraSettings defaults, verified in the 0.8.2
    // JAR), so that look was the client's own custom-camera
    // treatment (plus farm lighting), not a Haywire overlay
    // and not the escaped ghost effect (ghosts exit before
    // the recap). Sending an explicit subtle focus band now
    // makes the effect ours to tune: things between the
    // near-sharp and far-sharp distances stay sharp, nearer
    // than near-blurry / farther than far-blurry blur up to
    // the blur-max caps. Defaults keep the whole farm sharp
    // with only very near foreground and distant background
    // softening. Blur-max scale is not documented in 0.8.2;
    // 0.3 is a deliberately small starting value to judge
    // from a preview screenshot, clamped 0-4 for tuning.
    public boolean endScreenDepthOfFieldEnabled = true;
    public double endScreenDepthOfFieldNearBlurryDistance = 2.0;
    public double endScreenDepthOfFieldNearSharpDistance = 6.0;
    public double endScreenDepthOfFieldFarSharpDistance = 45.0;
    public double endScreenDepthOfFieldFarBlurryDistance = 100.0;
    public double endScreenDepthOfFieldNearBlurMax = 0.3;
    public double endScreenDepthOfFieldFarBlurMax = 0.3;
    // 0 = leave client FOV alone (previous behaviour).
    // Set e.g. 55 for a tighter cinematic shot, 90 wider.
    public double endScreenFov = 0.0;

    // TEMPLATE farm layout (Slice 1): written only by setup in
    // the template edit world. Same shapes and same "only
    // counts once set" rules as the legacy layout above.
    public double templateAnimalSpawnX = 0.0;
    public double templateAnimalSpawnY = 0.0;
    public double templateAnimalSpawnZ = 0.0;
    public boolean templateAnimalSpawnSet = false;
    public double templateFarmerSpawnX = 0.0;
    public double templateFarmerSpawnY = 0.0;
    public double templateFarmerSpawnZ = 0.0;
    public boolean templateFarmerSpawnSet = false;
    public String templateTaskStation1Name = "";
    public double templateTaskStation1X = 0.0;
    public double templateTaskStation1Y = 0.0;
    public double templateTaskStation1Z = 0.0;
    public boolean templateTaskStation1HasSign = false;
    public String templateTaskStation2Name = "";
    public double templateTaskStation2X = 0.0;
    public double templateTaskStation2Y = 0.0;
    public double templateTaskStation2Z = 0.0;
    public boolean templateTaskStation2HasSign = false;
    public String templateTaskStation3Name = "";
    public double templateTaskStation3X = 0.0;
    public double templateTaskStation3Y = 0.0;
    public double templateTaskStation3Z = 0.0;
    public boolean templateTaskStation3HasSign = false;
    public String templateTaskStation4Name = "";
    public double templateTaskStation4X = 0.0;
    public double templateTaskStation4Y = 0.0;
    public double templateTaskStation4Z = 0.0;
    public boolean templateTaskStation4HasSign = false;
    public String templateTaskStation5Name = "";
    public double templateTaskStation5X = 0.0;
    public double templateTaskStation5Y = 0.0;
    public double templateTaskStation5Z = 0.0;
    public boolean templateTaskStation5HasSign = false;
    public String templateTaskStation6Name = "";
    public double templateTaskStation6X = 0.0;
    public double templateTaskStation6Y = 0.0;
    public double templateTaskStation6Z = 0.0;
    public boolean templateTaskStation6HasSign = false;
    public double templatePenX = 0.0;
    public double templatePenY = 0.0;
    public double templatePenZ = 0.0;
    public boolean templatePenSet = false;
    public int templatePenGateYawDegrees = -1;
    public int templatePenInteriorSide = 0;
    public boolean templatePenHasGateBlock = false;
    public boolean templatePenGateDouble = false;
    public int templatePenGatePanelAX = 0;
    public int templatePenGatePanelAY = 0;
    public int templatePenGatePanelAZ = 0;
    public int templatePenGatePanelBX = 0;
    public int templatePenGatePanelBY = 0;
    public int templatePenGatePanelBZ = 0;
    public boolean templatePenGateMirrored = false;

    // PER-TYPE PENS (2026-12-24): the fields above are the
    // CHICKEN coop exactly as before — an existing farm template
    // migrates by simply becoming the chicken pen, nothing to
    // re-place. Pig/cow/sheep/goat pens live in animalPens
    // (registry order minus chicken) with the same shape, saved
    // in instance.json as TemplatePenPig*, TemplatePenCow*, ...
    // penLayout(typeId) reads any pen uniformly; setPenLayout
    // writes it back to the right place.
    public static final class PenLayout {
        public double x = 0.0, y = 0.0, z = 0.0;
        public boolean set = false;
        public int gateYawDegrees = -1;
        public int interiorSide = 0;
        public boolean hasGateBlock = false;
        public boolean gateDouble = false;
        public int panelAX = 0, panelAY = 0, panelAZ = 0;
        public int panelBX = 0, panelBY = 0, panelBZ = 0;
        public boolean gateMirrored = false;
        public PenLayout copy() { PenLayout c = new PenLayout(); c.copyFrom(this); return c; }
        public void copyFrom(PenLayout o) {
            x=o.x; y=o.y; z=o.z; set=o.set; gateYawDegrees=o.gateYawDegrees;
            interiorSide=o.interiorSide; hasGateBlock=o.hasGateBlock;
            gateDouble=o.gateDouble; panelAX=o.panelAX; panelAY=o.panelAY;
            panelAZ=o.panelAZ; panelBX=o.panelBX; panelBY=o.panelBY;
            panelBZ=o.panelBZ; gateMirrored=o.gateMirrored;
        }
        public boolean isSet() {
            return set || (hasGateBlock && (x != 0.0 || y != 0.0 || z != 0.0));
        }
    }
    // Pig, cow, sheep, goat pens (chicken = legacy fields above).
    public final PenLayout[] animalPens = {
            new PenLayout(), new PenLayout(), new PenLayout(), new PenLayout()};

    // LOBBY SELECTOR SPOTS (2026-12-24): where each animal's
    // selector NPC stands in the lobby, registry order
    // (chicken, pig, cow, sheep, goat), saved in lobby.json as
    // LobbySelector<Animal>*. Set in game with
    // /haywire animal set --animal=pig (standing on the spot).
    public static final class SelectorSpot {
        public double x = 0.0, y = 0.0, z = 0.0, yaw = 0.0;
        public boolean set = false;
        public SelectorSpot copy() { SelectorSpot c = new SelectorSpot(); c.copyFrom(this); return c; }
        public void copyFrom(SelectorSpot o) { x=o.x; y=o.y; z=o.z; yaw=o.yaw; set=o.set; }
    }
    public final SelectorSpot[] selectorSpots = {
            new SelectorSpot(), new SelectorSpot(), new SelectorSpot(),
            new SelectorSpot(), new SelectorSpot()};

    // Registry index of an animal type id, or -1. Kept as plain
    // strings here so config never imports the game package.
    public static int animalIndex(String typeId) {
        if (typeId == null) return -1;
        return switch (typeId.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "chicken" -> 0;
            case "pig" -> 1;
            case "cow" -> 2;
            case "sheep" -> 3;
            case "goat" -> 4;
            default -> -1;
        };
    }
    public static final String[] ANIMAL_IDS = {"chicken", "pig", "cow", "sheep", "goat"};
    public static final String[] ANIMAL_DISPLAY = {"Chicken", "Pig", "Cow", "Sheep", "Goat"};

    // One pen's layout as a copy (chicken reads the legacy coop
    // fields). Unknown type = chicken layout.
    public PenLayout penLayout(String typeId) {
        int index = animalIndex(typeId);
        if (index <= 0) {
            PenLayout layout = new PenLayout();
            layout.x = templatePenX; layout.y = templatePenY; layout.z = templatePenZ;
            layout.set = templatePenSet;
            layout.gateYawDegrees = templatePenGateYawDegrees;
            layout.interiorSide = templatePenInteriorSide;
            layout.hasGateBlock = templatePenHasGateBlock;
            layout.gateDouble = templatePenGateDouble;
            layout.panelAX = templatePenGatePanelAX;
            layout.panelAY = templatePenGatePanelAY;
            layout.panelAZ = templatePenGatePanelAZ;
            layout.panelBX = templatePenGatePanelBX;
            layout.panelBY = templatePenGatePanelBY;
            layout.panelBZ = templatePenGatePanelBZ;
            layout.gateMirrored = templatePenGateMirrored;
            return layout;
        }
        return animalPens[index - 1].copy();
    }

    // Write a pen layout back (chicken writes the legacy fields).
    public void setPenLayout(String typeId, PenLayout layout) {
        int index = animalIndex(typeId);
        if (index <= 0) {
            templatePenX = layout.x; templatePenY = layout.y; templatePenZ = layout.z;
            templatePenSet = layout.set;
            templatePenGateYawDegrees = layout.gateYawDegrees;
            templatePenInteriorSide = layout.interiorSide;
            templatePenHasGateBlock = layout.hasGateBlock;
            templatePenGateDouble = layout.gateDouble;
            templatePenGatePanelAX = layout.panelAX;
            templatePenGatePanelAY = layout.panelAY;
            templatePenGatePanelAZ = layout.panelAZ;
            templatePenGatePanelBX = layout.panelBX;
            templatePenGatePanelBY = layout.panelBY;
            templatePenGatePanelBZ = layout.panelBZ;
            templatePenGateMirrored = layout.gateMirrored;
            return;
        }
        animalPens[index - 1].copyFrom(layout);
    }

    public boolean isPenSet(String typeId) {
        return penLayout(typeId).isSet();
    }

    // Selector spot for a type (copy), or null when unset/unknown.
    public SelectorSpot selectorSpot(String typeId) {
        int index = animalIndex(typeId);
        if (index < 0 || !selectorSpots[index].set) return null;
        return selectorSpots[index].copy();
    }

    public void setSelectorSpot(String typeId, double x, double y, double z, double yaw) {
        int index = animalIndex(typeId);
        if (index < 0) return;
        SelectorSpot spot = selectorSpots[index];
        spot.x = x; spot.y = y; spot.z = z; spot.yaw = yaw; spot.set = true;
    }

    // Exit gates in the farm template: TWO gates, each made
    // of two large Lost Civilization doors (each door two
    // blocks wide), mirrored opposite directions like the
    // pen gate. Panel A is the placed door, panel B auto-
    // places two blocks to the placer's right, mirrored.
    // Written by placing Haywire_ExitGate1/2 in the template
    // editor (/haywireexit gate, /haywireexit where).
    public double templateExitGate1X = 0;
    public double templateExitGate1Y = 0;
    public double templateExitGate1Z = 0;
    public boolean templateExitGate1Set = false;
    public int templateExitGate1YawDegrees = -1;
    public int templateExitGate1PanelAX = 0;
    public int templateExitGate1PanelAY = 0;
    public int templateExitGate1PanelAZ = 0;
    public int templateExitGate1PanelBX = 0;
    public int templateExitGate1PanelBY = 0;
    public int templateExitGate1PanelBZ = 0;
    public int templateExitGate1ExteriorSide = 0;
    public double templateExitGate2X = 0;
    public double templateExitGate2Y = 0;
    public double templateExitGate2Z = 0;
    public boolean templateExitGate2Set = false;
    public int templateExitGate2YawDegrees = -1;
    public int templateExitGate2PanelAX = 0;
    public int templateExitGate2PanelAY = 0;
    public int templateExitGate2PanelAZ = 0;
    public int templateExitGate2PanelBX = 0;
    public int templateExitGate2PanelBY = 0;
    public int templateExitGate2PanelBZ = 0;
    public int templateExitGate2ExteriorSide = 0;

    public boolean isExitGateSet(int slot) {
        return slot == 1 ? templateExitGate1Set
                : slot == 2 ? templateExitGate2Set : false;
    }

    public int definedExitGateCount() {
        return (templateExitGate1Set ? 1 : 0) + (templateExitGate2Set ? 1 : 0);
    }

    public int firstEmptyExitGateSlot() {
        if (!templateExitGate1Set) return 1;
        if (!templateExitGate2Set) return 2;
        return -1;
    }

    // Centre of an exit gate, or null when not set.
    public Vector3d exitGatePosition(int slot) {
        if (slot == 1 && templateExitGate1Set) {
            return new Vector3d(templateExitGate1X, templateExitGate1Y, templateExitGate1Z);
        }
        if (slot == 2 && templateExitGate2Set) {
            return new Vector3d(templateExitGate2X, templateExitGate2Y, templateExitGate2Z);
        }
        return null;
    }

    // The two door panel cells of an exit gate (A placed,
    // B mirrored), for swing/hover. Empty when not set.
    public java.util.List<int[]> exitGatePanelCells(int slot) {
        if (slot == 1 && templateExitGate1Set) {
            return java.util.List.of(
                    new int[]{templateExitGate1PanelAX, templateExitGate1PanelAY, templateExitGate1PanelAZ},
                    new int[]{templateExitGate1PanelBX, templateExitGate1PanelBY, templateExitGate1PanelBZ});
        }
        if (slot == 2 && templateExitGate2Set) {
            return java.util.List.of(
                    new int[]{templateExitGate2PanelAX, templateExitGate2PanelAY, templateExitGate2PanelAZ},
                    new int[]{templateExitGate2PanelBX, templateExitGate2PanelBY, templateExitGate2PanelBZ});
        }
        return java.util.List.of();
    }

    public void setExitGate(int slot, double x, double y, double z, int yawDegrees,
                            int panelAX, int panelAY, int panelAZ,
                            int panelBX, int panelBY, int panelBZ, int exteriorSide) {
        if (slot == 1) {
            templateExitGate1X = x; templateExitGate1Y = y; templateExitGate1Z = z;
            templateExitGate1Set = true; templateExitGate1YawDegrees = yawDegrees;
            templateExitGate1PanelAX = panelAX; templateExitGate1PanelAY = panelAY; templateExitGate1PanelAZ = panelAZ;
            templateExitGate1PanelBX = panelBX; templateExitGate1PanelBY = panelBY; templateExitGate1PanelBZ = panelBZ; templateExitGate1ExteriorSide = exteriorSide;
        } else if (slot == 2) {
            templateExitGate2X = x; templateExitGate2Y = y; templateExitGate2Z = z;
            templateExitGate2Set = true; templateExitGate2YawDegrees = yawDegrees;
            templateExitGate2PanelAX = panelAX; templateExitGate2PanelAY = panelAY; templateExitGate2PanelAZ = panelAZ;
            templateExitGate2PanelBX = panelBX; templateExitGate2PanelBY = panelBY; templateExitGate2PanelBZ = panelBZ; templateExitGate2ExteriorSide = exteriorSide;
        }
    }


    public int exitGateYawDegrees(int slot) {
        return slot == 1 ? templateExitGate1YawDegrees : slot == 2 ? templateExitGate2YawDegrees : -1;
    }
    public int exitGateExteriorSide(int slot) {
        return slot == 1 ? templateExitGate1ExteriorSide : slot == 2 ? templateExitGate2ExteriorSide : 0;
    }
    // Unit vector from gate centre OUT of the farm, or null.
    public Vector3d exitGateExteriorDirection(int slot) {
        int yaw = exitGateYawDegrees(slot); int side = exitGateExteriorSide(slot);
        if (!isExitGateSet(slot) || yaw < 0 || side == 0) return null;
        double r = Math.toRadians(yaw);
        return new Vector3d(Math.round(Math.sin(r) * side), 0.0, Math.round(Math.cos(r) * side));
    }
    public void flipExitGate(int slot) {
        if (slot == 1) templateExitGate1ExteriorSide = -templateExitGate1ExteriorSide;
        if (slot == 2) templateExitGate2ExteriorSide = -templateExitGate2ExteriorSide;
    }
    // Signed distance past gate plane: positive outside farm.
    public double signedExitDistance(int slot, Vector3d position) {
        Vector3d gate = exitGatePosition(slot); Vector3d dir = exitGateExteriorDirection(slot);
        if (gate == null || dir == null || position == null) return Double.NaN;
        return (position.x() - gate.x()) * dir.x() + (position.z() - gate.z()) * dir.z();
    }
    public double exitGateLateral(int slot, Vector3d position) {
        Vector3d gate = exitGatePosition(slot); Vector3d dir = exitGateExteriorDirection(slot);
        if (gate == null || dir == null || position == null) return Double.NaN;
        return (position.x() - gate.x()) * -dir.z() + (position.z() - gate.z()) * dir.x();
    }
    public Vector3d exitGateInsidePosition(int slot, double depth) {
        Vector3d gate = exitGatePosition(slot); Vector3d dir = exitGateExteriorDirection(slot);
        if (gate == null || dir == null) return gate;
        return new Vector3d(gate.x() - dir.x() * depth, gate.y(), gate.z() - dir.z() * depth);
    }
    public void clearExitGates() {
        templateExitGate1Set = false;
        templateExitGate2Set = false;
    }

    // Template-layout spawn helpers, mirroring the legacy ones.
    public boolean isTemplateFarmSpawnSet(boolean farmer) {
        return farmer ? templateFarmerSpawnSet : templateAnimalSpawnSet;
    }

    public Vector3d templateFarmSpawnPosition(boolean farmer) {
        if (!isTemplateFarmSpawnSet(farmer)) {
            return null;
        }
        return farmer
                ? new Vector3d(templateFarmerSpawnX, templateFarmerSpawnY, templateFarmerSpawnZ)
                : new Vector3d(templateAnimalSpawnX, templateAnimalSpawnY, templateAnimalSpawnZ);
    }

    public void setTemplateFarmSpawn(boolean farmer, double x, double y, double z) {
        if (farmer) {
            templateFarmerSpawnX = x; templateFarmerSpawnY = y; templateFarmerSpawnZ = z;
            templateFarmerSpawnSet = true;
        } else {
            templateAnimalSpawnX = x; templateAnimalSpawnY = y; templateAnimalSpawnZ = z;
            templateAnimalSpawnSet = true;
        }
    }

    // Template task-station helpers, mirroring the legacy slot
    // helpers (empty name = empty slot).
    public boolean isTemplateTaskStationSet(int slot) {
        String name = templateTaskStationName(slot);
        return name != null && !name.isBlank();
    }

    public String templateTaskStationName(int slot) {
        return switch (slot) {
            case 1 -> templateTaskStation1Name;
            case 2 -> templateTaskStation2Name;
            case 3 -> templateTaskStation3Name;
            case 4 -> templateTaskStation4Name;
            case 5 -> templateTaskStation5Name;
            case 6 -> templateTaskStation6Name;
            default -> "";
        };
    }

    public Vector3d templateTaskStationPosition(int slot) {
        if (!isTemplateTaskStationSet(slot)) {
            return null;
        }
        return switch (slot) {
            case 1 -> new Vector3d(templateTaskStation1X, templateTaskStation1Y, templateTaskStation1Z);
            case 2 -> new Vector3d(templateTaskStation2X, templateTaskStation2Y, templateTaskStation2Z);
            case 3 -> new Vector3d(templateTaskStation3X, templateTaskStation3Y, templateTaskStation3Z);
            case 4 -> new Vector3d(templateTaskStation4X, templateTaskStation4Y, templateTaskStation4Z);
            case 5 -> new Vector3d(templateTaskStation5X, templateTaskStation5Y, templateTaskStation5Z);
            case 6 -> new Vector3d(templateTaskStation6X, templateTaskStation6Y, templateTaskStation6Z);
            default -> null;
        };
    }

    public void setTemplateTaskStation(int slot, String name, double x, double y, double z) {
        switch (slot) {
            case 1 -> { templateTaskStation1Name = name; templateTaskStation1X = x; templateTaskStation1Y = y; templateTaskStation1Z = z; templateTaskStation1HasSign = false; }
            case 2 -> { templateTaskStation2Name = name; templateTaskStation2X = x; templateTaskStation2Y = y; templateTaskStation2Z = z; templateTaskStation2HasSign = false; }
            case 3 -> { templateTaskStation3Name = name; templateTaskStation3X = x; templateTaskStation3Y = y; templateTaskStation3Z = z; templateTaskStation3HasSign = false; }
            case 4 -> { templateTaskStation4Name = name; templateTaskStation4X = x; templateTaskStation4Y = y; templateTaskStation4Z = z; templateTaskStation4HasSign = false; }
            case 5 -> { templateTaskStation5Name = name; templateTaskStation5X = x; templateTaskStation5Y = y; templateTaskStation5Z = z; templateTaskStation5HasSign = false; }
            case 6 -> { templateTaskStation6Name = name; templateTaskStation6X = x; templateTaskStation6Y = y; templateTaskStation6Z = z; templateTaskStation6HasSign = false; }
            default -> { /* no such slot */ }
        }
    }

    public boolean templateTaskStationHasSign(int slot) {
        return switch (slot) {
            case 1 -> templateTaskStation1HasSign;
            case 2 -> templateTaskStation2HasSign;
            case 3 -> templateTaskStation3HasSign;
            case 4 -> templateTaskStation4HasSign;
            case 5 -> templateTaskStation5HasSign;
            case 6 -> templateTaskStation6HasSign;
            default -> false;
        };
    }

    public void setTemplateTaskStationHasSign(int slot, boolean hasSign) {
        switch (slot) {
            case 1 -> templateTaskStation1HasSign = hasSign;
            case 2 -> templateTaskStation2HasSign = hasSign;
            case 3 -> templateTaskStation3HasSign = hasSign;
            case 4 -> templateTaskStation4HasSign = hasSign;
            case 5 -> templateTaskStation5HasSign = hasSign;
            case 6 -> templateTaskStation6HasSign = hasSign;
            default -> { /* no such slot */ }
        }
    }

    public int definedTemplateTaskStationCount() {
        int count = 0;
        for (int slot = 1; slot <= 6; slot++) {
            if (isTemplateTaskStationSet(slot)) {
                count++;
            }
        }
        return count;
    }

    public int firstEmptyTemplateTaskStationSlot() {
        for (int slot = 1; slot <= 6; slot++) {
            if (!isTemplateTaskStationSet(slot)) {
                return slot;
            }
        }
        return -1;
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
    //
    // DEPRECATED — kept only so old config.json files that still
    // carry this key load without error. DummySpawner no longer
    // reads it: use DummyAnimalModelAsset / DummyFarmerModelAsset
    // below (per-role models, added with the pens piece).
    public String dummyModelAsset = "Cactee";

    // Which model a test dummy ANIMAL's visible body uses.
    // Default: "Chicken" — dummy chickens look like the animals
    // they stand in for (and the Chicken model id is proven live:
    // real animal players morph into it every match). Same
    // verification caveat as DummyModelAsset above. Empty ("") =
    // no body for dummy animals.
    public String dummyAnimalModelAsset = "Chicken";

    // Which model a test dummy FARMER's visible body uses.
    // Default: "Cactee" — the farmer dummy must never look like a
    // chicken. Empty ("") = no body for the dummy farmer.
    public String dummyFarmerModelAsset = "Cactee";

    // How far a wandering dummy chicken roams from the farm animal
    // spawn, in blocks. From config.yml: dummy_wander_radius.
    // Default: 8.0. See DummySpawner.
    public double dummyWanderRadius = 8.0;

    // The chicken coop: where penned animals are kept (X, Y, Z).
    // From config.yml: pen_x / pen_y / pen_z. Default: 0, 0, 0
    // and UNSET — see PenSet below. Set it in-game with
    // /haywirepen set (operator only): stand where the coop
    // should be and run it. V1 has just this one coop; later
    // animal types get their own pens (see PenManager).

    // Has the coop been set in-game yet? From config.yml: pen_set.
    // Default: false (unset). /haywirepen set flips it to true.
    // An old config.json without this key loads as false, which
    // is the safe answer: an unset pen means the farmer cannot
    // pen anyone (they can still grab — they just have nowhere
    // to take the animal, and the log + chat say so), never a
    // pen at the 0, 0, 0 placeholder.

    // Is the coop set yet? True only when an operator has set it.
    public boolean isPenSet() {
        // Self-heal (live 2026-12-11): gate placed + confirmed
        // + where showed location, yet penning said not set.
        // A placed gate block at real coordinates is proof
        // the coop was set, even if the PenSet flag was lost
        // across a restart (async save racing shutdown).
        return templatePenSet || (templatePenHasGateBlock && (templatePenX != 0.0 || templatePenY != 0.0 || templatePenZ != 0.0));
    }

    // Where the coop is, or null if it has not been set yet.
    // Callers must check for null — a null means "do not pen",
    // never "pen at 0, 0, 0".
    public Vector3d penPosition() {
        return penPosition("chicken");
    }

    // Where one animal type's pen gate centre is, or null unset.
    public Vector3d penPosition(String typeId) {
        PenLayout layout = penLayout(typeId);
        if (!layout.isSet()) {
            return null;
        }
        return new Vector3d(layout.x, layout.y, layout.z);
    }

    // How far from the coop's centre a player counts as "at the
    // pen", in blocks — for penning (farmer carrying an animal)
    // and for rescue holds (a teammate holding F). From
    // config.yml: pen_radius. Default: 2.0 (same size as a pad /
    // task station). Clamped to 0.5-10 below.
    public double penRadius = 2.0;

    // THE PEN GATE (Alayna, 2026-12-11: a penned chicken was
    // put "directly inside the gate model", and on rescue it
    // teleported — she wants the gate to open and the chickens
    // to run out). When the gate is placed (/haywirepen gate),
    // the coop point above is the GATE BLOCK centre, so penned
    // animals must sit BEHIND it, inside the pen. These fields
    // remember how:
    //   templatePenGateYawDegrees — the placed gate's yaw (0/90/180/270),
    //     -1 = unknown (gate placed before this existed, or the
    //     coop was set with /haywirepen set instead).
    //   templatePenInteriorSide — +1 or -1: which side of the gate is
    //     the coop interior, captured at placement as the side
    //     OPPOSITE where the placer stood (you place a gate from
    //     outside the coop). 0 = unknown. /haywirepen flip swaps
    //     it if a gate was placed from inside.
    //   templatePenHasGateBlock — true only when the coop was set by
    //     placing a gate block, so gate open/close only ever
    //     touches a real gate cell.
    //   penInteriorOffset — how far behind the gate penned
    //     animals are set down, in blocks: just over half a
    //     block past the gate centre, falling directly on the
    //     other side (Alayna, 2026-12-12: with the double
    //     gate 0.5 felt too close, so 10% farther back).
    //     Default 0.55, clamped 0.45-0.7. A saved 0.5 (the
    //     old default) and old 0.75-1.25 values migrate to
    //     0.55 on load.
    //   penGateOpenSeconds — LEGACY, unused since 2026-12-11:
    //     the gate now stays open until a new chicken is
    //     penned. Kept so old config files still load.
    public double penInteriorOffset = 0.55;
    // Penned dummy wander centre (Alayna, 2026-12-12: the
    // chicken kept wedging in the double-gate seam). The
    // set-down point stays just inside the gate, but the
    // leash/wander centre sits this far inside the pen and
    // this far sideways off the seam, so the Penned wander
    // circle (radius 1.0 in the NPC role) never reaches
    // the gate plane: depth - radius = 0.8 blocks clear.
    // Tune depth down if a coop is shallower than ~3
    // blocks, keeping depth - radius >= 0.8.
    public double penWanderDepth = 1.8;
    public double penWanderLateral = 0.35;
    // Rescue prompt/hold radius at the gate. Alayna asked for
    // this a little lower than the 2.0 pen-arrival radius, so
    // the prompt only appears when really at the gate. A new
    // key, so her saved config (which has no such key yet)
    // picks up 1.5 instead of keeping the old 2.0.
    // Double gate panels (see codec note). Panel A is the
    // block the operator placed; panel B is auto-placed to
    // their right as they face the coop. PenX/Z is the
    // centre between them, so penned animals sit just over
    // half a block inside the CENTRE of the wide opening.
    // True when panel B was placed mirrored (yaw + 180, the
    // vanilla double-gate pairing). See codec note.

    // The gate panel cells to open/close/prompt: both panels
    // for a double gate, the single placed cell for a legacy
    // gate, empty when no gate block is placed.
    public java.util.List<int[]> penGatePanelCells() {
        return penGatePanelCells("chicken");
    }

    public java.util.List<int[]> penGatePanelCells(String typeId) {
        PenLayout layout = penLayout(typeId);
        if (!layout.hasGateBlock) {
            return java.util.List.of();
        }
        if (layout.gateDouble) {
            return java.util.List.of(
                    new int[]{layout.panelAX, layout.panelAY, layout.panelAZ},
                    new int[]{layout.panelBX, layout.panelBY, layout.panelBZ});
        }
        return java.util.List.of(new int[]{
                (int) Math.floor(layout.x), (int) Math.floor(layout.y),
                (int) Math.floor(layout.z)});
    }

    // Offset from panel A to panel B: one block to the
    // placer's RIGHT as they face the coop interior.
    // Interior direction d = side*(sin(yaw), cos(yaw));
    // facing d, right is (-d.z, d.x) in world axes (facing
    // +z/south, right is -x/west). Pure, harness-tested.
    public static int[] doubleGateRightOffset(int yawDegrees, int interiorSide) {
        double yawRadians = Math.toRadians(yawDegrees);
        double dx = Math.round(Math.sin(yawRadians) * interiorSide);
        double dz = Math.round(Math.cos(yawRadians) * interiorSide);
        return new int[]{(int) -dz, (int) dx};
    }

    // Exit-gate partner origin offset, in right-steps from
    // panel A's origin. Each large door panel is 2 cells
    // wide: panel A occupies steps 0 and +1. Panel B is
    // MIRRORED (yaw + 180), so its filler extends BACK
    // toward panel A from its origin: an origin at +2
    // occupies +1 and +2 and overwrites panel A's filler
    // (live, 2026-12-15 — only the right door survived).
    // The partner origin therefore sits at +3, occupying
    // +2 and +3; the pair spans steps 0..3, 4 wide total.
    public static final int EXIT_GATE_PARTNER_RIGHT_STEPS = 3;

    // Footprint columns of an exit-gate pair as right-steps
    // from panel A's origin: A = {0,1}, B = {2,3}. Pure,
    // harness-tested for every yaw.
    public static int[] exitGateFootprintRightSteps() {
        return new int[]{0, 1, 2, 3};
    }

    // Panel B's yaw for a mirrored double gate: panel A's
    // yaw flipped 180 degrees (Rotation.flip() in the
    // engine; vanilla places double gates facing opposite
    // ways — north for one, south for the other — and they
    // pair and swing outwards as one solid gate, Alayna
    // 2026-12-12). Pure, harness-tested.
    public static int mirroredGateYawDegrees(int panelAYawDegrees) {
        return ((panelAYawDegrees % 360) + 540) % 360;
    }

    // Do we know which way the pen interior is? Only when a
    // gate was placed (yaw + side captured). Without it, penned
    // animals go to the coop point itself, as before.
    public boolean hasPenGateDirection() {
        return hasPenGateDirection("chicken");
    }

    public boolean hasPenGateDirection(String typeId) {
        PenLayout layout = penLayout(typeId);
        return layout.isSet() && layout.hasGateBlock
                && layout.gateYawDegrees >= 0 && layout.interiorSide != 0;
    }

    // Unit vector pointing from the gate INTO the coop, or
    // null when the direction is unknown. The gate's front
    // vector is (sin(yaw), 0, cos(yaw)) — the same convention
    // the engine's DoorBlockUtils.isInFrontOfDoor uses
    // (verified in the 0.8.1 JAR) — and templatePenInteriorSide says
    // whether the interior is along it or against it. Yaw is a
    // multiple of 90 degrees, so this is axis-aligned; snap
    // the tiny floating-point leftovers to exact 0 / ±1.
    public Vector3d penInteriorDirection() {
        return penInteriorDirection("chicken");
    }

    public Vector3d penInteriorDirection(String typeId) {
        if (!hasPenGateDirection(typeId)) {
            return null;
        }
        PenLayout layout = penLayout(typeId);
        double yawRadians = Math.toRadians(layout.gateYawDegrees);
        double x = Math.sin(yawRadians) * layout.interiorSide;
        double z = Math.cos(yawRadians) * layout.interiorSide;
        return new Vector3d(Math.round(x), 0.0, Math.round(z));
    }

    // Where a penned animal sits: behind the gate, inside the
    // pen — never inside the gate model. spreadIndex spreads
    // several penned animals sideways along the fence line
    // (0, +0.7, -0.7, +1.4, ...) so they do not stack in one
    // seam. Without a known gate direction this is just the
    // coop point (the old behaviour). Null when unset.
    public Vector3d penInteriorPosition(int spreadIndex) {
        return penInteriorPosition("chicken", spreadIndex, null);
    }

    public Vector3d penInteriorPosition(String typeId, int spreadIndex) {
        return penInteriorPosition(typeId, spreadIndex, null);
    }

    // Interior point, with an approach position (where the
    // farmer/operator came from) as a fallback direction when
    // the gate facing was never captured (legacy gate): the
    // interior is then opposite the approach, so a penned
    // chicken still lands BEHIND the gate instead of inside
    // its block. Effective offset is clamped to 0.45-0.7
    // blocks: just over half a block past the gate centre,
    // falling directly on the other side, clear of the
    // gate panel but not deep into the pen.
    public Vector3d penInteriorPosition(int spreadIndex, Vector3d approachPosition) {
        return penInteriorPosition("chicken", spreadIndex, approachPosition);
    }

    public Vector3d penInteriorPosition(String typeId, int spreadIndex,
                                        Vector3d approachPosition) {
        Vector3d gate = penPosition(typeId);
        if (gate == null) {
            return null;
        }
        Vector3d direction = penInteriorDirection(typeId);
        if (direction == null && approachPosition != null) {
            double dx = gate.x() - approachPosition.x();
            double dz = gate.z() - approachPosition.z();
            double length = Math.sqrt(dx * dx + dz * dz);
            if (length > 0.5) {
                // Snap to the dominant axis: half a block along
                // a diagonal would still be inside the gate
                // cell (the offset is measured from its centre).
                direction = Math.abs(dx) >= Math.abs(dz)
                        ? new Vector3d(Math.signum(dx), 0.0, 0.0)
                        : new Vector3d(0.0, 0.0, Math.signum(dz));
            }
        }
        if (direction == null) {
            direction = new Vector3d(0.0, 0.0, 1.0);
        }
        double offset = Math.min(0.7, Math.max(0.45, penInteriorOffset));
        double spread = spreadOffset(spreadIndex);
        // Sideways = perpendicular to the interior direction.
        double sideX = -direction.z();
        double sideZ = direction.x();
        return new Vector3d(
                gate.x() + direction.x() * offset + sideX * spread,
                gate.y(),
                gate.z() + direction.z() * offset + sideZ * spread);
    }

    // Wander centre for a penned dummy: deeper inside the
    // pen than the set-down point, on the same side of the
    // seam, so walking there heads straight into the pen
    // and wandering never pulls the chicken back into the
    // double-gate seam. Null without a known gate.
    public Vector3d penWanderPosition(int spreadIndex) {
        return penWanderPosition("chicken", spreadIndex);
    }

    public Vector3d penWanderPosition(String typeId, int spreadIndex) {
        Vector3d gate = penPosition(typeId);
        Vector3d direction = penInteriorDirection(typeId);
        if (gate == null || direction == null) {
            return null;
        }
        double depth = Math.min(4.0, Math.max(1.2, penWanderDepth));
        double lateral = Math.min(0.6, Math.max(0.0, penWanderLateral));
        double spread = spreadOffset(spreadIndex) < 0 ? -lateral : lateral;
        double sideX = -direction.z();
        double sideZ = direction.x();
        return new Vector3d(
                gate.x() + direction.x() * depth + sideX * spread,
                gate.y(),
                gate.z() + direction.z() * depth + sideZ * spread);
    }

    // A point OUTSIDE the pen, in front of the gate — where a
    // rescued dummy chicken runs to. Null without a gate.
    public Vector3d penExteriorPosition(double distance) {
        return penExteriorPosition("chicken", distance);
    }

    public Vector3d penExteriorPosition(String typeId, double distance) {
        Vector3d gate = penPosition(typeId);
        Vector3d direction = penInteriorDirection(typeId);
        if (gate == null || direction == null) {
            return null;
        }
        return new Vector3d(
                gate.x() - direction.x() * distance,
                gate.y(),
                gate.z() - direction.z() * distance);
    }

    // Signed distance of a position from the gate plane:
    // positive = inside the pen, negative = outside, 0 = in
    // the gate itself. NaN when the direction is unknown.
    public double signedPenDistance(Vector3d position) {
        return signedPenDistance("chicken", position);
    }

    public double signedPenDistance(String typeId, Vector3d position) {
        Vector3d gate = penPosition(typeId);
        Vector3d direction = penInteriorDirection(typeId);
        if (gate == null || direction == null || position == null) {
            return Double.NaN;
        }
        return (position.x() - gate.x()) * direction.x()
                + (position.z() - gate.z()) * direction.z();
    }

    // Sideways spread for the nth penned animal: alternate
    // either side of the double-gate seam, never ON it
    // (Alayna, 2026-12-12: seam set-down wedged chickens
    // in the gate junction), and bounded inside the wide
    // opening instead of spreading into the posts.
    static double spreadOffset(int spreadIndex) {
        return spreadIndex % 2 == 0 ? 0.35 : -0.35;
    }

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

    // The lobby countdown's on-screen window, after clamping:
    // show the big number while this many seconds or fewer
    // remain. 0 = never show. Safe to call before clamping
    // (the harness sets fields directly), so it re-applies the
    // same bounds clampToSaneRanges() does.
    public int lobbyCountdownDisplayWindow() {
        if (lobbyCountdownDisplaySeconds <= 0) {
            return 0;
        }
        return Math.min(lobbyCountdownDisplaySeconds,
                Math.max(0, lobbyCountdownSeconds));
    }

    // The scramble countdown's on-screen window: the configured
    // final stretch, where 0 means the whole scramble and -1
    // (or any negative) means off. Never wider than the
    // scramble itself, and a 0-second scramble shows nothing.
    public int scrambleCountdownDisplayWindow() {
        if (scrambleSeconds <= 0 || scrambleCountdownDisplaySeconds < 0) {
            return 0;
        }
        if (scrambleCountdownDisplaySeconds == 0) {
            return scrambleSeconds;
        }
        return Math.min(scrambleCountdownDisplaySeconds, scrambleSeconds);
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
    private static double clampRange(double value, double min, double max) {
        if (!Double.isFinite(value)) {
            return min;
        }
        return Math.min(max, Math.max(min, value));
    }


    // Is the farm layout complete enough to start a match?
    // Returns "" when complete, else plain words naming what
    // is missing (setup commands in template edit world).
    public String farmLayoutProblem(int animalCount) {
        java.util.List<String> missing = new java.util.ArrayList<>();
        if (!templateAnimalSpawnSet) missing.add("animal spawn (/haywirespawn set --role=animal in template editor)");
        if (!templateFarmerSpawnSet) missing.add("farmer spawn (/haywirespawn set --role=farmer in template editor)");
        int stations = taskStationsForAnimalCount(animalCount);
        if (definedTemplateTaskStationCount() < stations) {
            missing.add(stations + " task stations (only " + definedTemplateTaskStationCount()
                    + " set — place signs with /haywiretask sign in template editor)");
        }
        // All five pens required (2026-12-24): each animal pens
        // only in its own pen, so a missing pen would strand that
        // animal unpennable. The old coop counts as the chicken
        // pen — only the new four need placing.
        for (int i = 0; i < ANIMAL_IDS.length; i++) {
            if (!isPenSet(ANIMAL_IDS[i])) {
                missing.add(ANIMAL_DISPLAY[i].toLowerCase() + " pen gate (/haywire pen gate --animal="
                        + ANIMAL_IDS[i] + " in template editor"
                        + (i == 0 ? "; your existing coop is the chicken pen" : "") + ")");
            }
        }
        if (definedExitGateCount() < 2) missing.add("2 exit gates (only " + definedExitGateCount() + " set — place both with /haywireexit gate in template editor)");
        if (!lobbyReturnSpawnSet) missing.add("lobby return point (/haywirelobby set in lobby, not on a pad)");
        return String.join("; ", missing);
    }

    public void clampToSaneRanges() {
        // Lobby world renamed to "lobby" (2026-12-14): saved old
        // names migrate so pads/return keep working.
        if (lobbyPadWorld != null && (lobbyPadWorld.trim().equals("default")
                || lobbyPadWorld.trim().equals("Default Flat"))) {
            lobbyPadWorld = "lobby";
        }
        // Normalise lobby return view: only exact "first"
        // means first; anything else (incl. typos) is third.
        lobbyReturnCameraView = lobbyReturnCameraViewName();
        // End screen focus band must stay ordered
        // near-blurry <= near-sharp <= far-sharp <=
        // far-blurry or the client gets a nonsense band.
        endScreenDepthOfFieldNearBlurryDistance = clampRange(endScreenDepthOfFieldNearBlurryDistance, 0.0, 200.0);
        endScreenDepthOfFieldNearSharpDistance = clampRange(endScreenDepthOfFieldNearSharpDistance, endScreenDepthOfFieldNearBlurryDistance, 300.0);
        endScreenDepthOfFieldFarSharpDistance = clampRange(endScreenDepthOfFieldFarSharpDistance, endScreenDepthOfFieldNearSharpDistance, 500.0);
        endScreenDepthOfFieldFarBlurryDistance = clampRange(endScreenDepthOfFieldFarBlurryDistance, endScreenDepthOfFieldFarSharpDistance, 1000.0);
        endScreenDepthOfFieldNearBlurMax = clampRange(endScreenDepthOfFieldNearBlurMax, 0.0, 4.0);
        endScreenDepthOfFieldFarBlurMax = clampRange(endScreenDepthOfFieldFarBlurMax, 0.0, 4.0);
        // FOV: 0 means unset; any positive value clamps to a
        // sane lens range.
        endScreenFov = endScreenFov <= 0.0 ? 0.0 : clampRange(endScreenFov, 30.0, 120.0);
        if (!templatePenSet && templatePenHasGateBlock && (templatePenX != 0.0 || templatePenY != 0.0 || templatePenZ != 0.0)) {
            templatePenSet = true;
        }
        for (PenLayout layout : animalPens) {
            if (!layout.set && layout.hasGateBlock
                    && (layout.x != 0.0 || layout.y != 0.0 || layout.z != 0.0)) {
                layout.set = true;
            }
            if (layout.gateYawDegrees < -1 || layout.gateYawDegrees > 270
                    || (layout.gateYawDegrees >= 0 && layout.gateYawDegrees % 90 != 0)) {
                layout.gateYawDegrees = -1;
            }
            if (layout.interiorSide < -1 || layout.interiorSide > 1) {
                layout.interiorSide = 0;
            }
        }
        if (maxConcurrentMatches < 1) {
            maxConcurrentMatches = 1;
        }
        if (maxConcurrentMatches > 20) {
            maxConcurrentMatches = 20;
        }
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
        // On-screen countdown windows (see the field comments):
        // lobby 0 = off, never wider than the countdown;
        // scramble 0 = whole scramble, -1 = off, capped at the
        // same 120s ceiling as the scramble itself.
        if (lobbyCountdownDisplaySeconds < 0) {
            lobbyCountdownDisplaySeconds = 0;
        }
        if (lobbyCountdownDisplaySeconds > lobbyCountdownSeconds) {
            lobbyCountdownDisplaySeconds = lobbyCountdownSeconds;
        }
        if (scrambleCountdownDisplaySeconds < -1) {
            scrambleCountdownDisplaySeconds = -1;
        }
        if (scrambleCountdownDisplaySeconds > 120) {
            scrambleCountdownDisplaySeconds = 120;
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
        exitGateHoldSeconds = Math.max(1, Math.min(30, exitGateHoldSeconds));
        exitGateRange = Math.max(1.0, Math.min(10.0, exitGateRange));
        exitGateEscapeDepth = clampRange(exitGateEscapeDepth, 1.0, 6.0);
        for (int slot = 1; slot <= 2; slot++) {
            int yaw = exitGateYawDegrees(slot);
            if (yaw < -1 || yaw > 270 || (yaw >= 0 && yaw % 90 != 0)) {
                if (slot == 1) templateExitGate1YawDegrees = -1; else templateExitGate2YawDegrees = -1;
            }
            int side = exitGateExteriorSide(slot);
            if (side < -1 || side > 1) {
                if (slot == 1) templateExitGate1ExteriorSide = 0; else templateExitGate2ExteriorSide = 0;
            }
        }
        if (pointsEscapeBonusBeyondThreshold < 0) {
            pointsEscapeBonusBeyondThreshold = 0;
        }
        if (pointsPerRescue < 0) {
            pointsPerRescue = 0;
        }
        endScreenSeconds = Math.max(0, Math.min(600, endScreenSeconds));
        endScreenSkipAfterSeconds = Math.max(0,
                Math.min(Math.max(0, endScreenSeconds), endScreenSkipAfterSeconds));
        if (endScreenAnimalsWinText == null || endScreenAnimalsWinText.isBlank()) {
            endScreenAnimalsWinText = "THE ANIMALS ESCAPED!";
        }
        if (endScreenFarmerWinText == null || endScreenFarmerWinText.isBlank()) {
            endScreenFarmerWinText = "THE FARMER WINS!";
        }
        if (lobbyPadRadius < 0.5) {
            lobbyPadRadius = 0.5;
        }
        if (lobbyPadRadius > 10) {
            lobbyPadRadius = 10;
        }
        if (taskStationRadius < 0.5) {
            taskStationRadius = 0.5;
        }
        if (taskStationRadius > 10) {
            taskStationRadius = 10;
        }
        if (penRadius < 0.5) {
            penRadius = 0.5;
        }
        if (penRadius > 10) {
            penRadius = 10;
        }
        // Migration: the old default 0.5 felt too close to
        // the double gate (Alayna, 2026-12-12: 10% farther
        // back), and every value the older range allowed
        // (0.75-1.25, and older 1.5) meant "too far into the
        // pen" — both become the new 0.55 default instead of
        // silently keeping the old distance. A deliberately
        // customised value in between is left alone.
        if (penInteriorOffset >= 0.75
                || Math.abs(penInteriorOffset - 0.5) < 1e-9) {
            penInteriorOffset = 0.55;
        }
        if (penInteriorOffset < 0.45) {
            penInteriorOffset = 0.45;
        }
        if (penInteriorOffset > 0.7) {
            penInteriorOffset = 0.7;
        }
        if (penWanderDepth < 1.2) {
            penWanderDepth = 1.2;
        }
        if (penWanderDepth > 4.0) {
            penWanderDepth = 4.0;
        }
        if (penWanderLateral < 0.0) {
            penWanderLateral = 0.0;
        }
        if (penWanderLateral > 0.6) {
            penWanderLateral = 0.6;
        }
        if (taskMaxWorkers < 1) {
            taskMaxWorkers = 1;
        }
        if (taskMaxWorkers > 4) {
            taskMaxWorkers = 4;
        }
        if (taskFarmerRegressHits < 1) {
            taskFarmerRegressHits = 1;
        }
        if (taskFarmerRegressCooldownSeconds < 0) {
            taskFarmerRegressCooldownSeconds = 0;
        }
        if (taskFarmerRegressCooldownSeconds > 120) {
            taskFarmerRegressCooldownSeconds = 120;
        }
        // Old default migration: a saved 4.5 was the shipped
        // default, not a choice — move it to the new 6 so the
        // prompt-range fix reaches existing configs. Any other
        // value is a deliberate choice and stays.
        if (aimPromptRange == 4.5) {
            aimPromptRange = 6.0;
        }
        aimPromptRange = clampRange(aimPromptRange, 2.0, 8.0);
        approachPromptRange = clampRange(approachPromptRange, 2.0, 8.0);
        rescueRange = clampRange(rescueRange, 1.5, 6.0);
        farmerGrabRange = clampRange(farmerGrabRange, 1.0, 6.0);
        maxBlockBreakReach = clampRange(maxBlockBreakReach, 3.0, 8.0);
        // Gate yaw/side are captured at placement, not typed by
        // hand: keep them to the values placement can produce.
        if (templatePenGateYawDegrees < -1 || templatePenGateYawDegrees > 270
                || (templatePenGateYawDegrees >= 0 && templatePenGateYawDegrees % 90 != 0)) {
            templatePenGateYawDegrees = -1;
        }
        if (templatePenInteriorSide < -1 || templatePenInteriorSide > 1) {
            templatePenInteriorSide = 0;
        }
        if (dummyWanderRadius < 2) {
            dummyWanderRadius = 2;
        }
        if (dummyWanderRadius > 20) {
            dummyWanderRadius = 20;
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
