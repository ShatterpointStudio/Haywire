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
//     .yml files; docs/CONFIG.md explains migration from the
//     old single config.json. CODEC below is legacy-migration
//     only; section codecs further down are the live files.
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
            // DbD-style stations (Alayna, 2026-12-11): right-click
            // to start, at most TaskMaxWorkers animals at once,
            // progress stays when they leave, and the farmer can
            // mess a station up while nobody is working it.
            .append(new KeyedCodec<>("TaskMaxWorkers", Codec.INTEGER),
                    (config, value) -> config.taskMaxWorkers = value,
                    config -> config.taskMaxWorkers)
            .add()
            .append(new KeyedCodec<>("TaskFarmerRegressHits", Codec.INTEGER),
                    (config, value) -> config.taskFarmerRegressHits = value,
                    config -> config.taskFarmerRegressHits)
            .add()
            .append(new KeyedCodec<>("TaskFarmerRegressCooldownSeconds", Codec.INTEGER),
                    (config, value) -> config.taskFarmerRegressCooldownSeconds = value,
                    config -> config.taskFarmerRegressCooldownSeconds)
            .add()
            .append(new KeyedCodec<>("StationGlowEnabled", Codec.BOOLEAN),
                    (config, value) -> config.stationGlowEnabled = value,
                    config -> config.stationGlowEnabled)
            .add()
            .append(new KeyedCodec<>("AimPromptRange", Codec.DOUBLE),
                    (config, value) -> config.aimPromptRange = value,
                    config -> config.aimPromptRange)
            .add()
            .append(new KeyedCodec<>("ApproachPromptRange", Codec.DOUBLE),
                    (config, value) -> config.approachPromptRange = value,
                    config -> config.approachPromptRange)
            .add()
            .append(new KeyedCodec<>("RescueRange", Codec.DOUBLE),
                    (config, value) -> config.rescueRange = value,
                    config -> config.rescueRange)
            .add()
            .append(new KeyedCodec<>("FarmerGrabRange", Codec.DOUBLE),
                    (config, value) -> config.farmerGrabRange = value,
                    config -> config.farmerGrabRange)
            .add()
            .append(new KeyedCodec<>("MaxBlockBreakReach", Codec.DOUBLE),
                    (config, value) -> config.maxBlockBreakReach = value,
                    config -> config.maxBlockBreakReach)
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
            // How far from a station's centre a player can stand
            // and still count as working on it, in blocks.
            .append(new KeyedCodec<>("TaskStationRadius", Codec.DOUBLE),
                    (config, value) -> config.taskStationRadius = value,
                    config -> config.taskStationRadius)
            .add()
            // The six task-station slots. A slot is EMPTY until an
            // operator sets it with /haywiretask add (or types a
            // name and numbers into config.json by hand): an empty
            // name ("") means "no station here". See the fields
            // below for what each slot means.
            .append(new KeyedCodec<>("TaskStation1Name", Codec.STRING),
                    (config, value) -> config.taskStation1Name = value,
                    config -> config.taskStation1Name)
            .add()
            .append(new KeyedCodec<>("TaskStation1X", Codec.DOUBLE),
                    (config, value) -> config.taskStation1X = value,
                    config -> config.taskStation1X)
            .add()
            .append(new KeyedCodec<>("TaskStation1Y", Codec.DOUBLE),
                    (config, value) -> config.taskStation1Y = value,
                    config -> config.taskStation1Y)
            .add()
            .append(new KeyedCodec<>("TaskStation1Z", Codec.DOUBLE),
                    (config, value) -> config.taskStation1Z = value,
                    config -> config.taskStation1Z)
            .add()
            .append(new KeyedCodec<>("TaskStation2Name", Codec.STRING),
                    (config, value) -> config.taskStation2Name = value,
                    config -> config.taskStation2Name)
            .add()
            .append(new KeyedCodec<>("TaskStation2X", Codec.DOUBLE),
                    (config, value) -> config.taskStation2X = value,
                    config -> config.taskStation2X)
            .add()
            .append(new KeyedCodec<>("TaskStation2Y", Codec.DOUBLE),
                    (config, value) -> config.taskStation2Y = value,
                    config -> config.taskStation2Y)
            .add()
            .append(new KeyedCodec<>("TaskStation2Z", Codec.DOUBLE),
                    (config, value) -> config.taskStation2Z = value,
                    config -> config.taskStation2Z)
            .add()
            .append(new KeyedCodec<>("TaskStation3Name", Codec.STRING),
                    (config, value) -> config.taskStation3Name = value,
                    config -> config.taskStation3Name)
            .add()
            .append(new KeyedCodec<>("TaskStation3X", Codec.DOUBLE),
                    (config, value) -> config.taskStation3X = value,
                    config -> config.taskStation3X)
            .add()
            .append(new KeyedCodec<>("TaskStation3Y", Codec.DOUBLE),
                    (config, value) -> config.taskStation3Y = value,
                    config -> config.taskStation3Y)
            .add()
            .append(new KeyedCodec<>("TaskStation3Z", Codec.DOUBLE),
                    (config, value) -> config.taskStation3Z = value,
                    config -> config.taskStation3Z)
            .add()
            .append(new KeyedCodec<>("TaskStation4Name", Codec.STRING),
                    (config, value) -> config.taskStation4Name = value,
                    config -> config.taskStation4Name)
            .add()
            .append(new KeyedCodec<>("TaskStation4X", Codec.DOUBLE),
                    (config, value) -> config.taskStation4X = value,
                    config -> config.taskStation4X)
            .add()
            .append(new KeyedCodec<>("TaskStation4Y", Codec.DOUBLE),
                    (config, value) -> config.taskStation4Y = value,
                    config -> config.taskStation4Y)
            .add()
            .append(new KeyedCodec<>("TaskStation4Z", Codec.DOUBLE),
                    (config, value) -> config.taskStation4Z = value,
                    config -> config.taskStation4Z)
            .add()
            .append(new KeyedCodec<>("TaskStation5Name", Codec.STRING),
                    (config, value) -> config.taskStation5Name = value,
                    config -> config.taskStation5Name)
            .add()
            .append(new KeyedCodec<>("TaskStation5X", Codec.DOUBLE),
                    (config, value) -> config.taskStation5X = value,
                    config -> config.taskStation5X)
            .add()
            .append(new KeyedCodec<>("TaskStation5Y", Codec.DOUBLE),
                    (config, value) -> config.taskStation5Y = value,
                    config -> config.taskStation5Y)
            .add()
            .append(new KeyedCodec<>("TaskStation5Z", Codec.DOUBLE),
                    (config, value) -> config.taskStation5Z = value,
                    config -> config.taskStation5Z)
            .add()
            .append(new KeyedCodec<>("TaskStation6Name", Codec.STRING),
                    (config, value) -> config.taskStation6Name = value,
                    config -> config.taskStation6Name)
            .add()
            .append(new KeyedCodec<>("TaskStation6X", Codec.DOUBLE),
                    (config, value) -> config.taskStation6X = value,
                    config -> config.taskStation6X)
            .add()
            .append(new KeyedCodec<>("TaskStation6Y", Codec.DOUBLE),
                    (config, value) -> config.taskStation6Y = value,
                    config -> config.taskStation6Y)
            .add()
            .append(new KeyedCodec<>("TaskStation6Z", Codec.DOUBLE),
                    (config, value) -> config.taskStation6Z = value,
                    config -> config.taskStation6Z)
            .add()
            // Did an operator PLACE a construction sign for this
            // station (/haywiretask sign, then place it)? True
            // means the sign block is already in the world, so
            // the match does not place a temporary sign there.
            .append(new KeyedCodec<>("TaskStation1HasSign", Codec.BOOLEAN),
                    (config, value) -> config.taskStation1HasSign = value,
                    config -> config.taskStation1HasSign)
            .add()
            .append(new KeyedCodec<>("TaskStation2HasSign", Codec.BOOLEAN),
                    (config, value) -> config.taskStation2HasSign = value,
                    config -> config.taskStation2HasSign)
            .add()
            .append(new KeyedCodec<>("TaskStation3HasSign", Codec.BOOLEAN),
                    (config, value) -> config.taskStation3HasSign = value,
                    config -> config.taskStation3HasSign)
            .add()
            .append(new KeyedCodec<>("TaskStation4HasSign", Codec.BOOLEAN),
                    (config, value) -> config.taskStation4HasSign = value,
                    config -> config.taskStation4HasSign)
            .add()
            .append(new KeyedCodec<>("TaskStation5HasSign", Codec.BOOLEAN),
                    (config, value) -> config.taskStation5HasSign = value,
                    config -> config.taskStation5HasSign)
            .add()
            .append(new KeyedCodec<>("TaskStation6HasSign", Codec.BOOLEAN),
                    (config, value) -> config.taskStation6HasSign = value,
                    config -> config.taskStation6HasSign)
            .add()
            // UNUSED since the 2026-12-11 asset-validation fix:
            // stations with no placed sign get a temporary
            // under-construction sign BLOCK (StationMarkers),
            // because a model asset may not reference the
            // sign's Blocks/ model/texture files — that shut
            // the server down. Kept so old config.json files
            // still load; final-release custom models per task
            // type may use it again.
            .append(new KeyedCodec<>("TaskStationModelAsset", Codec.STRING),
                    (config, value) -> config.taskStationModelAsset = value,
                    config -> config.taskStationModelAsset)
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
            // Separate-worlds Slice 0 spike (2026-12-13): the farm
            // template's instance-asset name on THIS server (never
            // packed into the plugin — Alayna hosts it herself and
            // iterates fast), plus where a player arrives inside a
            // fresh copy. Arrival follows the same "only counts
            // once set" rule as every spawn: unset = refuse, never
            // teleport to 0, 0, 0.
            .append(new KeyedCodec<>("FarmTemplateName", Codec.STRING),
                    (config, value) -> config.farmTemplateName = value,
                    config -> config.farmTemplateName)
            .add()
            .append(new KeyedCodec<>("InstanceArrivalX", Codec.DOUBLE),
                    (config, value) -> config.instanceArrivalX = value,
                    config -> config.instanceArrivalX)
            .add()
            .append(new KeyedCodec<>("InstanceArrivalY", Codec.DOUBLE),
                    (config, value) -> config.instanceArrivalY = value,
                    config -> config.instanceArrivalY)
            .add()
            .append(new KeyedCodec<>("InstanceArrivalZ", Codec.DOUBLE),
                    (config, value) -> config.instanceArrivalZ = value,
                    config -> config.instanceArrivalZ)
            .add()
            .append(new KeyedCodec<>("InstanceArrivalSet", Codec.BOOLEAN),
                    (config, value) -> config.instanceArrivalSet = value,
                    config -> config.instanceArrivalSet)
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
            // The chicken coop: where penned animals are kept (X, Y,
            // Z) and whether it has been set yet. Same "only counts
            // once set" rule as the farm spawns: until
            // /haywirepen set runs, the farmer cannot pen anyone
            // (the grab still works — the farmer just has nowhere
            // to take them, and the log + chat say so).
            .append(new KeyedCodec<>("PenX", Codec.DOUBLE),
                    (config, value) -> config.penX = value,
                    config -> config.penX)
            .add()
            .append(new KeyedCodec<>("PenY", Codec.DOUBLE),
                    (config, value) -> config.penY = value,
                    config -> config.penY)
            .add()
            .append(new KeyedCodec<>("PenZ", Codec.DOUBLE),
                    (config, value) -> config.penZ = value,
                    config -> config.penZ)
            .add()
            .append(new KeyedCodec<>("PenSet", Codec.BOOLEAN),
                    (config, value) -> config.penSet = value,
                    config -> config.penSet)
            .add()
            // How far from the coop's centre a player counts as "at
            // the pen" — for penning (farmer carrying) and for
            // rescue holds (a teammate holding F). Same size as a
            // pad / task station by default.
            .append(new KeyedCodec<>("PenRadius", Codec.DOUBLE),
                    (config, value) -> config.penRadius = value,
                    config -> config.penRadius)
            .add()
            // The pen GATE (placed with /haywirepen gate): which
            // way it faces, which side is the coop interior, and
            // how far behind the gate penned animals sit. See
            // the fields below. Old config.json files without
            // these keys load as "no gate known" — penning then
            // behaves exactly as before (at the coop point).
            .append(new KeyedCodec<>("PenGateYawDegrees", Codec.INTEGER),
                    (config, value) -> config.penGateYawDegrees = value,
                    config -> config.penGateYawDegrees)
            .add()
            .append(new KeyedCodec<>("PenInteriorSide", Codec.INTEGER),
                    (config, value) -> config.penInteriorSide = value,
                    config -> config.penInteriorSide)
            .add()
            .append(new KeyedCodec<>("PenHasGateBlock", Codec.BOOLEAN),
                    (config, value) -> config.penHasGateBlock = value,
                    config -> config.penHasGateBlock)
            .add()
            .append(new KeyedCodec<>("PenInteriorOffset", Codec.DOUBLE),
                    (config, value) -> config.penInteriorOffset = value,
                    config -> config.penInteriorOffset)
            .add()
            // Penned dummy wander centre: deeper inside the
            // pen than the set-down point, so its wander
            // circle never reaches back into the gate seam.
            .append(new KeyedCodec<>("PenWanderDepth", Codec.DOUBLE),
                    (config, value) -> config.penWanderDepth = value,
                    config -> config.penWanderDepth)
            .add()
            .append(new KeyedCodec<>("PenWanderLateral", Codec.DOUBLE),
                    (config, value) -> config.penWanderLateral = value,
                    config -> config.penWanderLateral)
            .add()
            .append(new KeyedCodec<>("PenGatePromptRadius", Codec.DOUBLE),
                    (config, value) -> config.penGatePromptRadius = value,
                    config -> config.penGatePromptRadius)
            .add()
            .append(new KeyedCodec<>("PenGateOpenSeconds", Codec.INTEGER),
                    (config, value) -> config.penGateOpenSeconds = value,
                    config -> config.penGateOpenSeconds)
            .add()
            // DOUBLE pen gate (Alayna, 2026-12-12: single gate
            // too narrow): two panels side by side. PenX/Z is
            // the CENTRE between panels; these are the exact
            // panel cells. Old configs load double=false and
            // keep working as a single gate until re-placed.
            .append(new KeyedCodec<>("PenGateDouble", Codec.BOOLEAN),
                    (config, value) -> config.penGateDouble = value,
                    config -> config.penGateDouble)
            .add()
            .append(new KeyedCodec<>("PenGatePanelAX", Codec.INTEGER),
                    (config, value) -> config.penGatePanelAX = value,
                    config -> config.penGatePanelAX)
            .add()
            .append(new KeyedCodec<>("PenGatePanelAY", Codec.INTEGER),
                    (config, value) -> config.penGatePanelAY = value,
                    config -> config.penGatePanelAY)
            .add()
            .append(new KeyedCodec<>("PenGatePanelAZ", Codec.INTEGER),
                    (config, value) -> config.penGatePanelAZ = value,
                    config -> config.penGatePanelAZ)
            .add()
            .append(new KeyedCodec<>("PenGatePanelBX", Codec.INTEGER),
                    (config, value) -> config.penGatePanelBX = value,
                    config -> config.penGatePanelBX)
            .add()
            .append(new KeyedCodec<>("PenGatePanelBY", Codec.INTEGER),
                    (config, value) -> config.penGatePanelBY = value,
                    config -> config.penGatePanelBY)
            .add()
            .append(new KeyedCodec<>("PenGatePanelBZ", Codec.INTEGER),
                    (config, value) -> config.penGatePanelBZ = value,
                    config -> config.penGatePanelBZ)
            .add()
            // MIRRORED double gate (Alayna, 2026-12-12): panel
            // B faces the OPPOSITE way to panel A (yaw + 180),
            // exactly how vanilla pairs double gates
            // (DoorInteraction.getDoubleDoor looks for the
            // partner at yaw.flip(), verified in the 0.8.1
            // JAR), so the panels swing outwards as one solid
            // gate leaving the wide centre pathway. Old
            // double gates load mirrored=false (two identical
            // panels) and keep their old swing until re-placed.
            .append(new KeyedCodec<>("PenGateMirrored", Codec.BOOLEAN),
                    (config, value) -> config.penGateMirrored = value,
                    config -> config.penGateMirrored)
            .add()
            // Which model a test dummy's visible body uses, per
            // role. Dummy animals are chickens now (the Chicken
            // model id is proven live for player morphs), dummy
            // farmers stay Cactees — a farmer dummy must never
            // look like a chicken. See DummySpawner.
            .append(new KeyedCodec<>("DummyAnimalModelAsset", Codec.STRING),
                    (config, value) -> config.dummyAnimalModelAsset = value,
                    config -> config.dummyAnimalModelAsset)
            .add()
            .append(new KeyedCodec<>("DummyFarmerModelAsset", Codec.STRING),
                    (config, value) -> config.dummyFarmerModelAsset = value,
                    config -> config.dummyFarmerModelAsset)
            .add()
            // How far a wandering dummy chicken roams from the farm
            // animal spawn, in blocks (see DummySpawner).
            .append(new KeyedCodec<>("DummyWanderRadius", Codec.DOUBLE),
                    (config, value) -> config.dummyWanderRadius = value,
                    config -> config.dummyWanderRadius)
            .add()
            // Slice 1 (2026-12-13): camera-between-worlds
            // experiment flag + the TEMPLATE farm layout.
            // Template* mirrors the legacy farm layout (spawns,
            // six task stations, pen gate) but is written ONLY
            // by setup inside the template edit world, so
            // building the new farm can never clobber the
            // legacy layout the current match still runs on.
            // Slice 3 reads Template* when matches move into
            // fresh instance copies.
            // Retired locked-prime experiment (failed live
            // 2026-12-13: targeting anchored wrong even across
            // a world transfer). The key is still read so old
            // config.json files load, but the value is IGNORED
            // and always saved back false — a saved true can
            // never reactivate it. See InstanceCameraMode.
            .append(new KeyedCodec<>("InstanceCameraLockedPrime", Codec.BOOLEAN),
                    (config, value) -> config.instanceCameraLockedPrime = false,
                    config -> false)
            .add()
            .append(new KeyedCodec<>("InstanceCameraMode", Codec.STRING),
                    (config, value) -> config.instanceCameraMode = value,
                    config -> config.instanceCameraMode)
            .add()
            // One-time migration marker: Modes A/B (custom/
            // delayed) failed live 2026-12-14, so a saved
            // custom/delayed migrates to proven ONCE in
            // clampToSaneRanges. After that the operator may
            // pick them again by hand for comparison.
            .append(new KeyedCodec<>("InstanceCameraModeMigrated", Codec.BOOLEAN),
                    (config, value) -> config.instanceCameraModeMigrated = value,
                    config -> config.instanceCameraModeMigrated)
            .add()
            // vtrackjoin candidate (2026-12-14): join camera
            // override. JoinCameraView is the view forced on a
            // fresh lobby join ("first" default, "third" if
            // Alayna changes her mind) so V-tracking starts
            // from a KNOWN view. The override only runs when
            // BOTH this flag is true AND the spike mode is
            // vtrackjoin; picking vtrackjoin sets it true,
            // picking any other mode sets it false.
            .append(new KeyedCodec<>("JoinCameraOverrideEnabled", Codec.BOOLEAN),
                    (config, value) -> config.joinCameraOverrideEnabled = value,
                    config -> config.joinCameraOverrideEnabled)
            .add()
            .append(new KeyedCodec<>("JoinCameraView", Codec.STRING),
                    (config, value) -> config.joinCameraView = value,
                    config -> config.joinCameraView)
            .add()
            .append(new KeyedCodec<>("TemplateAnimalSpawnX", Codec.DOUBLE),
                    (config, value) -> config.templateAnimalSpawnX = value,
                    config -> config.templateAnimalSpawnX)
            .add()
            .append(new KeyedCodec<>("TemplateAnimalSpawnY", Codec.DOUBLE),
                    (config, value) -> config.templateAnimalSpawnY = value,
                    config -> config.templateAnimalSpawnY)
            .add()
            .append(new KeyedCodec<>("TemplateAnimalSpawnZ", Codec.DOUBLE),
                    (config, value) -> config.templateAnimalSpawnZ = value,
                    config -> config.templateAnimalSpawnZ)
            .add()
            .append(new KeyedCodec<>("TemplateAnimalSpawnSet", Codec.BOOLEAN),
                    (config, value) -> config.templateAnimalSpawnSet = value,
                    config -> config.templateAnimalSpawnSet)
            .add()
            .append(new KeyedCodec<>("TemplateFarmerSpawnX", Codec.DOUBLE),
                    (config, value) -> config.templateFarmerSpawnX = value,
                    config -> config.templateFarmerSpawnX)
            .add()
            .append(new KeyedCodec<>("TemplateFarmerSpawnY", Codec.DOUBLE),
                    (config, value) -> config.templateFarmerSpawnY = value,
                    config -> config.templateFarmerSpawnY)
            .add()
            .append(new KeyedCodec<>("TemplateFarmerSpawnZ", Codec.DOUBLE),
                    (config, value) -> config.templateFarmerSpawnZ = value,
                    config -> config.templateFarmerSpawnZ)
            .add()
            .append(new KeyedCodec<>("TemplateFarmerSpawnSet", Codec.BOOLEAN),
                    (config, value) -> config.templateFarmerSpawnSet = value,
                    config -> config.templateFarmerSpawnSet)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation1Name", Codec.STRING),
                    (config, value) -> config.templateTaskStation1Name = value,
                    config -> config.templateTaskStation1Name)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation1X", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation1X = value,
                    config -> config.templateTaskStation1X)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation1Y", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation1Y = value,
                    config -> config.templateTaskStation1Y)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation1Z", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation1Z = value,
                    config -> config.templateTaskStation1Z)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation1HasSign", Codec.BOOLEAN),
                    (config, value) -> config.templateTaskStation1HasSign = value,
                    config -> config.templateTaskStation1HasSign)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation2Name", Codec.STRING),
                    (config, value) -> config.templateTaskStation2Name = value,
                    config -> config.templateTaskStation2Name)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation2X", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation2X = value,
                    config -> config.templateTaskStation2X)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation2Y", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation2Y = value,
                    config -> config.templateTaskStation2Y)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation2Z", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation2Z = value,
                    config -> config.templateTaskStation2Z)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation2HasSign", Codec.BOOLEAN),
                    (config, value) -> config.templateTaskStation2HasSign = value,
                    config -> config.templateTaskStation2HasSign)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation3Name", Codec.STRING),
                    (config, value) -> config.templateTaskStation3Name = value,
                    config -> config.templateTaskStation3Name)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation3X", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation3X = value,
                    config -> config.templateTaskStation3X)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation3Y", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation3Y = value,
                    config -> config.templateTaskStation3Y)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation3Z", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation3Z = value,
                    config -> config.templateTaskStation3Z)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation3HasSign", Codec.BOOLEAN),
                    (config, value) -> config.templateTaskStation3HasSign = value,
                    config -> config.templateTaskStation3HasSign)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation4Name", Codec.STRING),
                    (config, value) -> config.templateTaskStation4Name = value,
                    config -> config.templateTaskStation4Name)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation4X", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation4X = value,
                    config -> config.templateTaskStation4X)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation4Y", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation4Y = value,
                    config -> config.templateTaskStation4Y)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation4Z", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation4Z = value,
                    config -> config.templateTaskStation4Z)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation4HasSign", Codec.BOOLEAN),
                    (config, value) -> config.templateTaskStation4HasSign = value,
                    config -> config.templateTaskStation4HasSign)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation5Name", Codec.STRING),
                    (config, value) -> config.templateTaskStation5Name = value,
                    config -> config.templateTaskStation5Name)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation5X", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation5X = value,
                    config -> config.templateTaskStation5X)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation5Y", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation5Y = value,
                    config -> config.templateTaskStation5Y)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation5Z", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation5Z = value,
                    config -> config.templateTaskStation5Z)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation5HasSign", Codec.BOOLEAN),
                    (config, value) -> config.templateTaskStation5HasSign = value,
                    config -> config.templateTaskStation5HasSign)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation6Name", Codec.STRING),
                    (config, value) -> config.templateTaskStation6Name = value,
                    config -> config.templateTaskStation6Name)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation6X", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation6X = value,
                    config -> config.templateTaskStation6X)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation6Y", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation6Y = value,
                    config -> config.templateTaskStation6Y)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation6Z", Codec.DOUBLE),
                    (config, value) -> config.templateTaskStation6Z = value,
                    config -> config.templateTaskStation6Z)
            .add()
            .append(new KeyedCodec<>("TemplateTaskStation6HasSign", Codec.BOOLEAN),
                    (config, value) -> config.templateTaskStation6HasSign = value,
                    config -> config.templateTaskStation6HasSign)
            .add()
            .append(new KeyedCodec<>("TemplatePenX", Codec.DOUBLE),
                    (config, value) -> config.templatePenX = value,
                    config -> config.templatePenX)
            .add()
            .append(new KeyedCodec<>("TemplatePenY", Codec.DOUBLE),
                    (config, value) -> config.templatePenY = value,
                    config -> config.templatePenY)
            .add()
            .append(new KeyedCodec<>("TemplatePenZ", Codec.DOUBLE),
                    (config, value) -> config.templatePenZ = value,
                    config -> config.templatePenZ)
            .add()
            .append(new KeyedCodec<>("TemplatePenSet", Codec.BOOLEAN),
                    (config, value) -> config.templatePenSet = value,
                    config -> config.templatePenSet)
            .add()
            .append(new KeyedCodec<>("TemplatePenGateYawDegrees", Codec.INTEGER),
                    (config, value) -> config.templatePenGateYawDegrees = value,
                    config -> config.templatePenGateYawDegrees)
            .add()
            .append(new KeyedCodec<>("TemplatePenInteriorSide", Codec.INTEGER),
                    (config, value) -> config.templatePenInteriorSide = value,
                    config -> config.templatePenInteriorSide)
            .add()
            .append(new KeyedCodec<>("TemplatePenHasGateBlock", Codec.BOOLEAN),
                    (config, value) -> config.templatePenHasGateBlock = value,
                    config -> config.templatePenHasGateBlock)
            .add()
            .append(new KeyedCodec<>("TemplatePenGateDouble", Codec.BOOLEAN),
                    (config, value) -> config.templatePenGateDouble = value,
                    config -> config.templatePenGateDouble)
            .add()
            .append(new KeyedCodec<>("TemplatePenGatePanelAX", Codec.INTEGER),
                    (config, value) -> config.templatePenGatePanelAX = value,
                    config -> config.templatePenGatePanelAX)
            .add()
            .append(new KeyedCodec<>("TemplatePenGatePanelAY", Codec.INTEGER),
                    (config, value) -> config.templatePenGatePanelAY = value,
                    config -> config.templatePenGatePanelAY)
            .add()
            .append(new KeyedCodec<>("TemplatePenGatePanelAZ", Codec.INTEGER),
                    (config, value) -> config.templatePenGatePanelAZ = value,
                    config -> config.templatePenGatePanelAZ)
            .add()
            .append(new KeyedCodec<>("TemplatePenGatePanelBX", Codec.INTEGER),
                    (config, value) -> config.templatePenGatePanelBX = value,
                    config -> config.templatePenGatePanelBX)
            .add()
            .append(new KeyedCodec<>("TemplatePenGatePanelBY", Codec.INTEGER),
                    (config, value) -> config.templatePenGatePanelBY = value,
                    config -> config.templatePenGatePanelBY)
            .add()
            .append(new KeyedCodec<>("TemplatePenGatePanelBZ", Codec.INTEGER),
                    (config, value) -> config.templatePenGatePanelBZ = value,
                    config -> config.templatePenGatePanelBZ)
            .add()
            .append(new KeyedCodec<>("TemplatePenGateMirrored", Codec.BOOLEAN),
                    (config, value) -> config.templatePenGateMirrored = value,
                    config -> config.templatePenGateMirrored)
            .add()
                        .append(new KeyedCodec<>("LobbyReturnCameraView", Codec.STRING),
                    (config, value) -> config.lobbyReturnCameraView = value,
                    config -> config.lobbyReturnCameraView)
            .add()
.build();

    // Split live config files (2026-12-14): Hytale JSON parser
    // rejects // comments (verified live in codec test), so
    // settings live in smaller files: lobby/match/tasks/camera/
    // instance/testing.json plus chicken/farmer.json. Each codec
    // below encodes only its section of this same object;
    // GameConfigStore merges/syncs them. Legacy CODEC above is
    // only for migrating an old config.json once.

    public static final BuilderCodec<GameConfig> LOBBY_CODEC = BuilderCodec.builder(GameConfig.class, GameConfig::new)
            .append(new KeyedCodec<>("LobbyCountdownSeconds", Codec.INTEGER), (config, value) -> config.lobbyCountdownSeconds = value, config -> config.lobbyCountdownSeconds).add()
            .append(new KeyedCodec<>("LobbyCountdownFullSeconds", Codec.INTEGER), (config, value) -> config.lobbyCountdownFullSeconds = value, config -> config.lobbyCountdownFullSeconds).add()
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
            .build();
    public void copyLobbyFrom(GameConfig other) {
        this.lobbyCountdownSeconds = other.lobbyCountdownSeconds;
        this.lobbyCountdownFullSeconds = other.lobbyCountdownFullSeconds;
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
    }
    public static final BuilderCodec<GameConfig> MATCH_CODEC = BuilderCodec.builder(GameConfig.class, GameConfig::new)
            .append(new KeyedCodec<>("TimerMinutes", Codec.INTEGER), (config, value) -> config.timerMinutes = value, config -> config.timerMinutes).add()
            .append(new KeyedCodec<>("MinAnimals", Codec.INTEGER), (config, value) -> config.minAnimals = value, config -> config.minAnimals).add()
            .append(new KeyedCodec<>("MaxAnimals", Codec.INTEGER), (config, value) -> config.maxAnimals = value, config -> config.maxAnimals).add()
            .append(new KeyedCodec<>("ScrambleSeconds", Codec.INTEGER), (config, value) -> config.scrambleSeconds = value, config -> config.scrambleSeconds).add()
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
            .append(new KeyedCodec<>("FarmWorld", Codec.STRING), (config, value) -> config.farmWorld = value, config -> config.farmWorld).add()
            .append(new KeyedCodec<>("FarmAnimalSpawnX", Codec.DOUBLE), (config, value) -> config.farmAnimalSpawnX = value, config -> config.farmAnimalSpawnX).add()
            .append(new KeyedCodec<>("FarmAnimalSpawnY", Codec.DOUBLE), (config, value) -> config.farmAnimalSpawnY = value, config -> config.farmAnimalSpawnY).add()
            .append(new KeyedCodec<>("FarmAnimalSpawnZ", Codec.DOUBLE), (config, value) -> config.farmAnimalSpawnZ = value, config -> config.farmAnimalSpawnZ).add()
            .append(new KeyedCodec<>("FarmFarmerSpawnX", Codec.DOUBLE), (config, value) -> config.farmFarmerSpawnX = value, config -> config.farmFarmerSpawnX).add()
            .append(new KeyedCodec<>("FarmFarmerSpawnY", Codec.DOUBLE), (config, value) -> config.farmFarmerSpawnY = value, config -> config.farmFarmerSpawnY).add()
            .append(new KeyedCodec<>("FarmFarmerSpawnZ", Codec.DOUBLE), (config, value) -> config.farmFarmerSpawnZ = value, config -> config.farmFarmerSpawnZ).add()
            .append(new KeyedCodec<>("FarmAnimalSpawnSet", Codec.BOOLEAN), (config, value) -> config.farmAnimalSpawnSet = value, config -> config.farmAnimalSpawnSet).add()
            .append(new KeyedCodec<>("FarmFarmerSpawnSet", Codec.BOOLEAN), (config, value) -> config.farmFarmerSpawnSet = value, config -> config.farmFarmerSpawnSet).add()
            .append(new KeyedCodec<>("PenX", Codec.DOUBLE), (config, value) -> config.penX = value, config -> config.penX).add()
            .append(new KeyedCodec<>("PenY", Codec.DOUBLE), (config, value) -> config.penY = value, config -> config.penY).add()
            .append(new KeyedCodec<>("PenZ", Codec.DOUBLE), (config, value) -> config.penZ = value, config -> config.penZ).add()
            .append(new KeyedCodec<>("PenSet", Codec.BOOLEAN), (config, value) -> config.penSet = value, config -> config.penSet).add()
            .append(new KeyedCodec<>("PenRadius", Codec.DOUBLE), (config, value) -> config.penRadius = value, config -> config.penRadius).add()
            .append(new KeyedCodec<>("PenGateYawDegrees", Codec.INTEGER), (config, value) -> config.penGateYawDegrees = value, config -> config.penGateYawDegrees).add()
            .append(new KeyedCodec<>("PenInteriorSide", Codec.INTEGER), (config, value) -> config.penInteriorSide = value, config -> config.penInteriorSide).add()
            .append(new KeyedCodec<>("PenHasGateBlock", Codec.BOOLEAN), (config, value) -> config.penHasGateBlock = value, config -> config.penHasGateBlock).add()
            .append(new KeyedCodec<>("PenInteriorOffset", Codec.DOUBLE), (config, value) -> config.penInteriorOffset = value, config -> config.penInteriorOffset).add()
            .append(new KeyedCodec<>("PenWanderDepth", Codec.DOUBLE), (config, value) -> config.penWanderDepth = value, config -> config.penWanderDepth).add()
            .append(new KeyedCodec<>("PenWanderLateral", Codec.DOUBLE), (config, value) -> config.penWanderLateral = value, config -> config.penWanderLateral).add()
            .append(new KeyedCodec<>("PenGatePromptRadius", Codec.DOUBLE), (config, value) -> config.penGatePromptRadius = value, config -> config.penGatePromptRadius).add()
            .append(new KeyedCodec<>("PenGateOpenSeconds", Codec.INTEGER), (config, value) -> config.penGateOpenSeconds = value, config -> config.penGateOpenSeconds).add()
            .append(new KeyedCodec<>("PenGateDouble", Codec.BOOLEAN), (config, value) -> config.penGateDouble = value, config -> config.penGateDouble).add()
            .append(new KeyedCodec<>("PenGatePanelAX", Codec.INTEGER), (config, value) -> config.penGatePanelAX = value, config -> config.penGatePanelAX).add()
            .append(new KeyedCodec<>("PenGatePanelAY", Codec.INTEGER), (config, value) -> config.penGatePanelAY = value, config -> config.penGatePanelAY).add()
            .append(new KeyedCodec<>("PenGatePanelAZ", Codec.INTEGER), (config, value) -> config.penGatePanelAZ = value, config -> config.penGatePanelAZ).add()
            .append(new KeyedCodec<>("PenGatePanelBX", Codec.INTEGER), (config, value) -> config.penGatePanelBX = value, config -> config.penGatePanelBX).add()
            .append(new KeyedCodec<>("PenGatePanelBY", Codec.INTEGER), (config, value) -> config.penGatePanelBY = value, config -> config.penGatePanelBY).add()
            .append(new KeyedCodec<>("PenGatePanelBZ", Codec.INTEGER), (config, value) -> config.penGatePanelBZ = value, config -> config.penGatePanelBZ).add()
            .append(new KeyedCodec<>("PenGateMirrored", Codec.BOOLEAN), (config, value) -> config.penGateMirrored = value, config -> config.penGateMirrored).add()
            .build();
    public void copyMatchFrom(GameConfig other) {
        this.timerMinutes = other.timerMinutes;
        this.minAnimals = other.minAnimals;
        this.maxAnimals = other.maxAnimals;
        this.scrambleSeconds = other.scrambleSeconds;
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
        this.farmWorld = other.farmWorld;
        this.farmAnimalSpawnX = other.farmAnimalSpawnX;
        this.farmAnimalSpawnY = other.farmAnimalSpawnY;
        this.farmAnimalSpawnZ = other.farmAnimalSpawnZ;
        this.farmFarmerSpawnX = other.farmFarmerSpawnX;
        this.farmFarmerSpawnY = other.farmFarmerSpawnY;
        this.farmFarmerSpawnZ = other.farmFarmerSpawnZ;
        this.farmAnimalSpawnSet = other.farmAnimalSpawnSet;
        this.farmFarmerSpawnSet = other.farmFarmerSpawnSet;
        this.penX = other.penX;
        this.penY = other.penY;
        this.penZ = other.penZ;
        this.penSet = other.penSet;
        this.penRadius = other.penRadius;
        this.penGateYawDegrees = other.penGateYawDegrees;
        this.penInteriorSide = other.penInteriorSide;
        this.penHasGateBlock = other.penHasGateBlock;
        this.penInteriorOffset = other.penInteriorOffset;
        this.penWanderDepth = other.penWanderDepth;
        this.penWanderLateral = other.penWanderLateral;
        this.penGatePromptRadius = other.penGatePromptRadius;
        this.penGateOpenSeconds = other.penGateOpenSeconds;
        this.penGateDouble = other.penGateDouble;
        this.penGatePanelAX = other.penGatePanelAX;
        this.penGatePanelAY = other.penGatePanelAY;
        this.penGatePanelAZ = other.penGatePanelAZ;
        this.penGatePanelBX = other.penGatePanelBX;
        this.penGatePanelBY = other.penGatePanelBY;
        this.penGatePanelBZ = other.penGatePanelBZ;
        this.penGateMirrored = other.penGateMirrored;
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
            .append(new KeyedCodec<>("TaskStation1Name", Codec.STRING), (config, value) -> config.taskStation1Name = value, config -> config.taskStation1Name).add()
            .append(new KeyedCodec<>("TaskStation1X", Codec.DOUBLE), (config, value) -> config.taskStation1X = value, config -> config.taskStation1X).add()
            .append(new KeyedCodec<>("TaskStation1Y", Codec.DOUBLE), (config, value) -> config.taskStation1Y = value, config -> config.taskStation1Y).add()
            .append(new KeyedCodec<>("TaskStation1Z", Codec.DOUBLE), (config, value) -> config.taskStation1Z = value, config -> config.taskStation1Z).add()
            .append(new KeyedCodec<>("TaskStation2Name", Codec.STRING), (config, value) -> config.taskStation2Name = value, config -> config.taskStation2Name).add()
            .append(new KeyedCodec<>("TaskStation2X", Codec.DOUBLE), (config, value) -> config.taskStation2X = value, config -> config.taskStation2X).add()
            .append(new KeyedCodec<>("TaskStation2Y", Codec.DOUBLE), (config, value) -> config.taskStation2Y = value, config -> config.taskStation2Y).add()
            .append(new KeyedCodec<>("TaskStation2Z", Codec.DOUBLE), (config, value) -> config.taskStation2Z = value, config -> config.taskStation2Z).add()
            .append(new KeyedCodec<>("TaskStation3Name", Codec.STRING), (config, value) -> config.taskStation3Name = value, config -> config.taskStation3Name).add()
            .append(new KeyedCodec<>("TaskStation3X", Codec.DOUBLE), (config, value) -> config.taskStation3X = value, config -> config.taskStation3X).add()
            .append(new KeyedCodec<>("TaskStation3Y", Codec.DOUBLE), (config, value) -> config.taskStation3Y = value, config -> config.taskStation3Y).add()
            .append(new KeyedCodec<>("TaskStation3Z", Codec.DOUBLE), (config, value) -> config.taskStation3Z = value, config -> config.taskStation3Z).add()
            .append(new KeyedCodec<>("TaskStation4Name", Codec.STRING), (config, value) -> config.taskStation4Name = value, config -> config.taskStation4Name).add()
            .append(new KeyedCodec<>("TaskStation4X", Codec.DOUBLE), (config, value) -> config.taskStation4X = value, config -> config.taskStation4X).add()
            .append(new KeyedCodec<>("TaskStation4Y", Codec.DOUBLE), (config, value) -> config.taskStation4Y = value, config -> config.taskStation4Y).add()
            .append(new KeyedCodec<>("TaskStation4Z", Codec.DOUBLE), (config, value) -> config.taskStation4Z = value, config -> config.taskStation4Z).add()
            .append(new KeyedCodec<>("TaskStation5Name", Codec.STRING), (config, value) -> config.taskStation5Name = value, config -> config.taskStation5Name).add()
            .append(new KeyedCodec<>("TaskStation5X", Codec.DOUBLE), (config, value) -> config.taskStation5X = value, config -> config.taskStation5X).add()
            .append(new KeyedCodec<>("TaskStation5Y", Codec.DOUBLE), (config, value) -> config.taskStation5Y = value, config -> config.taskStation5Y).add()
            .append(new KeyedCodec<>("TaskStation5Z", Codec.DOUBLE), (config, value) -> config.taskStation5Z = value, config -> config.taskStation5Z).add()
            .append(new KeyedCodec<>("TaskStation6Name", Codec.STRING), (config, value) -> config.taskStation6Name = value, config -> config.taskStation6Name).add()
            .append(new KeyedCodec<>("TaskStation6X", Codec.DOUBLE), (config, value) -> config.taskStation6X = value, config -> config.taskStation6X).add()
            .append(new KeyedCodec<>("TaskStation6Y", Codec.DOUBLE), (config, value) -> config.taskStation6Y = value, config -> config.taskStation6Y).add()
            .append(new KeyedCodec<>("TaskStation6Z", Codec.DOUBLE), (config, value) -> config.taskStation6Z = value, config -> config.taskStation6Z).add()
            .append(new KeyedCodec<>("TaskStation1HasSign", Codec.BOOLEAN), (config, value) -> config.taskStation1HasSign = value, config -> config.taskStation1HasSign).add()
            .append(new KeyedCodec<>("TaskStation2HasSign", Codec.BOOLEAN), (config, value) -> config.taskStation2HasSign = value, config -> config.taskStation2HasSign).add()
            .append(new KeyedCodec<>("TaskStation3HasSign", Codec.BOOLEAN), (config, value) -> config.taskStation3HasSign = value, config -> config.taskStation3HasSign).add()
            .append(new KeyedCodec<>("TaskStation4HasSign", Codec.BOOLEAN), (config, value) -> config.taskStation4HasSign = value, config -> config.taskStation4HasSign).add()
            .append(new KeyedCodec<>("TaskStation5HasSign", Codec.BOOLEAN), (config, value) -> config.taskStation5HasSign = value, config -> config.taskStation5HasSign).add()
            .append(new KeyedCodec<>("TaskStation6HasSign", Codec.BOOLEAN), (config, value) -> config.taskStation6HasSign = value, config -> config.taskStation6HasSign).add()
            .append(new KeyedCodec<>("TaskStationModelAsset", Codec.STRING), (config, value) -> config.taskStationModelAsset = value, config -> config.taskStationModelAsset).add()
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
        this.taskStation1Name = other.taskStation1Name;
        this.taskStation1X = other.taskStation1X;
        this.taskStation1Y = other.taskStation1Y;
        this.taskStation1Z = other.taskStation1Z;
        this.taskStation2Name = other.taskStation2Name;
        this.taskStation2X = other.taskStation2X;
        this.taskStation2Y = other.taskStation2Y;
        this.taskStation2Z = other.taskStation2Z;
        this.taskStation3Name = other.taskStation3Name;
        this.taskStation3X = other.taskStation3X;
        this.taskStation3Y = other.taskStation3Y;
        this.taskStation3Z = other.taskStation3Z;
        this.taskStation4Name = other.taskStation4Name;
        this.taskStation4X = other.taskStation4X;
        this.taskStation4Y = other.taskStation4Y;
        this.taskStation4Z = other.taskStation4Z;
        this.taskStation5Name = other.taskStation5Name;
        this.taskStation5X = other.taskStation5X;
        this.taskStation5Y = other.taskStation5Y;
        this.taskStation5Z = other.taskStation5Z;
        this.taskStation6Name = other.taskStation6Name;
        this.taskStation6X = other.taskStation6X;
        this.taskStation6Y = other.taskStation6Y;
        this.taskStation6Z = other.taskStation6Z;
        this.taskStation1HasSign = other.taskStation1HasSign;
        this.taskStation2HasSign = other.taskStation2HasSign;
        this.taskStation3HasSign = other.taskStation3HasSign;
        this.taskStation4HasSign = other.taskStation4HasSign;
        this.taskStation5HasSign = other.taskStation5HasSign;
        this.taskStation6HasSign = other.taskStation6HasSign;
        this.taskStationModelAsset = other.taskStationModelAsset;
    }
    public static final BuilderCodec<GameConfig> CAMERA_CODEC = BuilderCodec.builder(GameConfig.class, GameConfig::new)
            .append(new KeyedCodec<>("LobbyReturnCameraView", Codec.STRING), (config, value) -> config.lobbyReturnCameraView = value, config -> config.lobbyReturnCameraView).add()
            .build();
    public void copyCameraFrom(GameConfig other) {
        this.lobbyReturnCameraView = other.lobbyReturnCameraView;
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
    public String taskStation1Name = "";
    public double taskStation1X = 0.0;
    public double taskStation1Y = 0.0;
    public double taskStation1Z = 0.0;
    public String taskStation2Name = "";
    public double taskStation2X = 0.0;
    public double taskStation2Y = 0.0;
    public double taskStation2Z = 0.0;
    public String taskStation3Name = "";
    public double taskStation3X = 0.0;
    public double taskStation3Y = 0.0;
    public double taskStation3Z = 0.0;
    public String taskStation4Name = "";
    public double taskStation4X = 0.0;
    public double taskStation4Y = 0.0;
    public double taskStation4Z = 0.0;
    public String taskStation5Name = "";
    public double taskStation5X = 0.0;
    public double taskStation5Y = 0.0;
    public double taskStation5Z = 0.0;
    public String taskStation6Name = "";
    public double taskStation6X = 0.0;
    public double taskStation6Y = 0.0;
    public double taskStation6Z = 0.0;
    public boolean taskStation1HasSign = false;
    public boolean taskStation2HasSign = false;
    public boolean taskStation3HasSign = false;
    public boolean taskStation4HasSign = false;
    public boolean taskStation5HasSign = false;
    public boolean taskStation6HasSign = false;

    // Unused (see the codec comment above). Empty by default;
    // a saved "Haywire_TaskSign" value is ignored.
    public String taskStationModelAsset = "";

    // Is there a station in this slot (1-6)? True only when its
    // name is not blank. TaskManager and the setup command both
    // ask this — it is the one place that decides "set or not".
    public boolean isTaskStationSet(int slot) {
        String name = taskStationName(slot);
        return name != null && !name.isBlank();
    }

    // The name of the station in this slot (1-6), or "" if the
    // slot is empty. An out-of-range slot also returns "" — a
    // caller asking for slot 7 gets "no station", not a crash.
    public String taskStationName(int slot) {
        return switch (slot) {
            case 1 -> taskStation1Name;
            case 2 -> taskStation2Name;
            case 3 -> taskStation3Name;
            case 4 -> taskStation4Name;
            case 5 -> taskStation5Name;
            case 6 -> taskStation6Name;
            default -> "";
        };
    }

    // Where the station in this slot is, or null if the slot is
    // empty (or out of range). Callers must check for null — a
    // null means "no station here", never "the station is at
    // 0, 0, 0".
    public Vector3d taskStationPosition(int slot) {
        if (!isTaskStationSet(slot)) {
            return null;
        }
        return switch (slot) {
            case 1 -> new Vector3d(taskStation1X, taskStation1Y, taskStation1Z);
            case 2 -> new Vector3d(taskStation2X, taskStation2Y, taskStation2Z);
            case 3 -> new Vector3d(taskStation3X, taskStation3Y, taskStation3Z);
            case 4 -> new Vector3d(taskStation4X, taskStation4Y, taskStation4Z);
            case 5 -> new Vector3d(taskStation5X, taskStation5Y, taskStation5Z);
            case 6 -> new Vector3d(taskStation6X, taskStation6Y, taskStation6Z);
            default -> null;
        };
    }

    // Write a station into a slot (1-6): its name and position.
    // Used by /haywiretask add. An out-of-range slot does nothing
    // — the command checks the slot first, so this is just a
    // backstop. Pass "" as the name to clear a slot.
    public void setTaskStation(int slot, String name, double x, double y, double z) {
        switch (slot) {
            case 1 -> { taskStation1Name = name; taskStation1X = x; taskStation1Y = y; taskStation1Z = z; taskStation1HasSign = false; }
            case 2 -> { taskStation2Name = name; taskStation2X = x; taskStation2Y = y; taskStation2Z = z; taskStation2HasSign = false; }
            case 3 -> { taskStation3Name = name; taskStation3X = x; taskStation3Y = y; taskStation3Z = z; taskStation3HasSign = false; }
            case 4 -> { taskStation4Name = name; taskStation4X = x; taskStation4Y = y; taskStation4Z = z; taskStation4HasSign = false; }
            case 5 -> { taskStation5Name = name; taskStation5X = x; taskStation5Y = y; taskStation5Z = z; taskStation5HasSign = false; }
            case 6 -> { taskStation6Name = name; taskStation6X = x; taskStation6Y = y; taskStation6Z = z; taskStation6HasSign = false; }
            default -> { /* no such slot — do nothing */ }
        }
    }

    // Was a construction sign placed for this slot? See the
    // HasSign fields above.
    public boolean taskStationHasSign(int slot) {
        return switch (slot) {
            case 1 -> taskStation1HasSign;
            case 2 -> taskStation2HasSign;
            case 3 -> taskStation3HasSign;
            case 4 -> taskStation4HasSign;
            case 5 -> taskStation5HasSign;
            case 6 -> taskStation6HasSign;
            default -> false;
        };
    }

    public void setTaskStationHasSign(int slot, boolean hasSign) {
        switch (slot) {
            case 1 -> taskStation1HasSign = hasSign;
            case 2 -> taskStation2HasSign = hasSign;
            case 3 -> taskStation3HasSign = hasSign;
            case 4 -> taskStation4HasSign = hasSign;
            case 5 -> taskStation5HasSign = hasSign;
            case 6 -> taskStation6HasSign = hasSign;
            default -> { /* no such slot — do nothing */ }
        }
    }

    // How many stations are defined right now (slots with a name).
    public int definedTaskStationCount() {
        int count = 0;
        for (int slot = 1; slot <= 6; slot++) {
            if (isTaskStationSet(slot)) {
                count++;
            }
        }
        return count;
    }

    // The first empty station slot (1-6), or -1 when all six are
    // full. /haywiretask add fills this slot.
    public int firstEmptyTaskStationSlot() {
        for (int slot = 1; slot <= 6; slot++) {
            if (!isTaskStationSet(slot)) {
                return slot;
            }
        }
        return -1;
    }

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
    public String lobbyPadWorld = "default";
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

    // The lobby world name (Slice 1): LobbyPadWorld in
    // config.json, default "default". A blank saved value also
    // means "default" (old configs). Setup commands refuse
    // outside this world instead of redefining it from wherever
    // the operator stands (see WorldIdentity).
    public String lobbyWorldName() {
        return lobbyPadWorld == null || lobbyPadWorld.isBlank()
                ? "default" : lobbyPadWorld.trim();
    }

    // The farm template name, trimmed, never null.
    public String farmTemplateName() {
        return farmTemplateName == null ? "" : farmTemplateName.trim();
    }

    // Retired locked-prime experiment flag. Kept only so old
    // config.json files still load; the codec ignores any
    // saved value and always saves false (see CODEC above).
    // It failed live 2026-12-13 and must never reactivate.
    public boolean instanceCameraLockedPrime = false;

    // Retired camera-mode/join-override keys, kept only so an
    // old config.json migrates without error. Never read.
    public String instanceCameraMode = "proven";
    public boolean instanceCameraModeMigrated = false;
    public boolean joinCameraOverrideEnabled = false;
    public String joinCameraView = "first";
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
    public double penX = 0.0;
    public double penY = 0.0;
    public double penZ = 0.0;

    // Has the coop been set in-game yet? From config.yml: pen_set.
    // Default: false (unset). /haywirepen set flips it to true.
    // An old config.json without this key loads as false, which
    // is the safe answer: an unset pen means the farmer cannot
    // pen anyone (they can still grab — they just have nowhere
    // to take the animal, and the log + chat say so), never a
    // pen at the 0, 0, 0 placeholder.
    public boolean penSet = false;

    // Is the coop set yet? True only when an operator has set it.
    public boolean isPenSet() {
        // Self-heal (live 2026-12-11): gate placed + confirmed
        // + where showed location, yet penning said not set.
        // A placed gate block at real coordinates is proof
        // the coop was set, even if the PenSet flag was lost
        // across a restart (async save racing shutdown).
        return penSet || (penHasGateBlock && (penX != 0.0 || penY != 0.0 || penZ != 0.0));
    }

    // Where the coop is, or null if it has not been set yet.
    // Callers must check for null — a null means "do not pen",
    // never "pen at 0, 0, 0".
    public Vector3d penPosition() {
        if (!isPenSet()) {
            return null;
        }
        return new Vector3d(penX, penY, penZ);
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
    //   penGateYawDegrees — the placed gate's yaw (0/90/180/270),
    //     -1 = unknown (gate placed before this existed, or the
    //     coop was set with /haywirepen set instead).
    //   penInteriorSide — +1 or -1: which side of the gate is
    //     the coop interior, captured at placement as the side
    //     OPPOSITE where the placer stood (you place a gate from
    //     outside the coop). 0 = unknown. /haywirepen flip swaps
    //     it if a gate was placed from inside.
    //   penHasGateBlock — true only when the coop was set by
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
    public int penGateYawDegrees = -1;
    public int penInteriorSide = 0;
    public boolean penHasGateBlock = false;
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
    public double penGatePromptRadius = 1.5;
    public int penGateOpenSeconds = 4;
    // Double gate panels (see codec note). Panel A is the
    // block the operator placed; panel B is auto-placed to
    // their right as they face the coop. PenX/Z is the
    // centre between them, so penned animals sit just over
    // half a block inside the CENTRE of the wide opening.
    public boolean penGateDouble = false;
    public int penGatePanelAX = 0;
    public int penGatePanelAY = 0;
    public int penGatePanelAZ = 0;
    public int penGatePanelBX = 0;
    public int penGatePanelBY = 0;
    public int penGatePanelBZ = 0;
    // True when panel B was placed mirrored (yaw + 180, the
    // vanilla double-gate pairing). See codec note.
    public boolean penGateMirrored = false;

    // The gate panel cells to open/close/prompt: both panels
    // for a double gate, the single placed cell for a legacy
    // gate, empty when no gate block is placed.
    public java.util.List<int[]> penGatePanelCells() {
        if (!penHasGateBlock) {
            return java.util.List.of();
        }
        if (penGateDouble) {
            return java.util.List.of(
                    new int[]{penGatePanelAX, penGatePanelAY, penGatePanelAZ},
                    new int[]{penGatePanelBX, penGatePanelBY, penGatePanelBZ});
        }
        return java.util.List.of(new int[]{
                (int) Math.floor(penX), (int) Math.floor(penY), (int) Math.floor(penZ)});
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
        return isPenSet() && penHasGateBlock && penGateYawDegrees >= 0 && penInteriorSide != 0;
    }

    // Unit vector pointing from the gate INTO the coop, or
    // null when the direction is unknown. The gate's front
    // vector is (sin(yaw), 0, cos(yaw)) — the same convention
    // the engine's DoorBlockUtils.isInFrontOfDoor uses
    // (verified in the 0.8.1 JAR) — and penInteriorSide says
    // whether the interior is along it or against it. Yaw is a
    // multiple of 90 degrees, so this is axis-aligned; snap
    // the tiny floating-point leftovers to exact 0 / ±1.
    public Vector3d penInteriorDirection() {
        if (!hasPenGateDirection()) {
            return null;
        }
        double yawRadians = Math.toRadians(penGateYawDegrees);
        double x = Math.sin(yawRadians) * penInteriorSide;
        double z = Math.cos(yawRadians) * penInteriorSide;
        return new Vector3d(Math.round(x), 0.0, Math.round(z));
    }

    // Where a penned animal sits: behind the gate, inside the
    // pen — never inside the gate model. spreadIndex spreads
    // several penned animals sideways along the fence line
    // (0, +0.7, -0.7, +1.4, ...) so they do not stack in one
    // seam. Without a known gate direction this is just the
    // coop point (the old behaviour). Null when unset.
    public Vector3d penInteriorPosition(int spreadIndex) {
        return penInteriorPosition(spreadIndex, null);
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
        Vector3d gate = penPosition();
        if (gate == null) {
            return null;
        }
        Vector3d direction = penInteriorDirection();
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
        Vector3d gate = penPosition();
        Vector3d direction = penInteriorDirection();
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
        Vector3d gate = penPosition();
        Vector3d direction = penInteriorDirection();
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
        Vector3d gate = penPosition();
        Vector3d direction = penInteriorDirection();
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

    public void clampToSaneRanges() {
        // Normalise lobby return view: only exact "first"
        // means first; anything else (incl. typos) is third.
        lobbyReturnCameraView = lobbyReturnCameraViewName();
        if (!penSet && penHasGateBlock && (penX != 0.0 || penY != 0.0 || penZ != 0.0)) {
            penSet = true;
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
        if (penGatePromptRadius < 0.5) {
            penGatePromptRadius = 0.5;
        }
        if (penGatePromptRadius > 10) {
            penGatePromptRadius = 10;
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
        if (penGateOpenSeconds < 1) {
            penGateOpenSeconds = 1;
        }
        if (penGateOpenSeconds > 15) {
            penGateOpenSeconds = 15;
        }
        // Gate yaw/side are captured at placement, not typed by
        // hand: keep them to the values placement can produce.
        if (penGateYawDegrees < -1 || penGateYawDegrees > 270
                || (penGateYawDegrees >= 0 && penGateYawDegrees % 90 != 0)) {
            penGateYawDegrees = -1;
        }
        if (penInteriorSide < -1 || penInteriorSide > 1) {
            penInteriorSide = 0;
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
