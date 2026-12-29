package com.shatterpointstudio.haywire;

import com.hypixel.hytale.server.core.util.Config;
import com.shatterpointstudio.haywire.config.GameConfigStore;

import com.hypixel.hytale.server.core.event.events.player.PlayerChatEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerInputActionEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.util.ConsoleColorUtil;
import com.shatterpointstudio.haywire.commands.HaywireDummyCommand;
import com.shatterpointstudio.haywire.commands.HaywireInstanceCommand;
import com.shatterpointstudio.haywire.commands.HaywireLobbyCommand;
import com.shatterpointstudio.haywire.commands.HaywirePadCommand;
import com.shatterpointstudio.haywire.commands.HaywirePenCommand;
import com.shatterpointstudio.haywire.commands.HaywireExitCommand;
import com.shatterpointstudio.haywire.commands.HaywireEndScreenCommand;
import com.shatterpointstudio.haywire.commands.HaywirePressCommand;
import com.shatterpointstudio.haywire.commands.HaywireRootCommand;
import com.shatterpointstudio.haywire.commands.HaywireSkipCommand;
import com.shatterpointstudio.haywire.commands.HaywireSpawnCommand;
import com.shatterpointstudio.haywire.commands.HaywireTaskCommand;
import com.shatterpointstudio.haywire.config.AnimalConfig;
import com.shatterpointstudio.haywire.config.ChickenConfig;
import com.shatterpointstudio.haywire.game.AnimalType;
import com.shatterpointstudio.haywire.config.FarmerConfig;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.world.DummySpawner;
import com.shatterpointstudio.haywire.world.BlockDamageGuardSystem;
import com.shatterpointstudio.haywire.world.BreakBlockDiagnosticSystem;
import com.shatterpointstudio.haywire.world.PlaceBlockDiagnosticSystem;
import com.shatterpointstudio.haywire.world.HaywireGrabSystem;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.shatterpointstudio.haywire.world.CarryRotationSystem;
import com.shatterpointstudio.haywire.world.ChickenAbilities;
import com.shatterpointstudio.haywire.world.HaywireClickInteraction;
import com.shatterpointstudio.haywire.world.HaywireTaskInteraction;
import com.shatterpointstudio.haywire.world.SetupPlacementSystem;
import com.shatterpointstudio.haywire.world.InstanceSpike;
import com.shatterpointstudio.haywire.world.MatchRegistry;
import com.shatterpointstudio.haywire.world.WorldBridge;

import javax.annotation.Nonnull;

import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;

// Haywire — the plugin's main class (entry point).
// =================================================
// BEGINNER NOTE — what is this file?
// This is the first class Hytale runs when it loads our plugin.
// Think of it like the front door of the project: Hytale finds it
// using the "Main" line in manifest.json, builds one copy of it,
// and then calls its methods in order as the server starts up.
//
// The four steps of a Hytale plugin's life are:
//   1. Constructor — the plugin object is created. Keep this light:
//      just save anything you need, and log a message. Do NOT try to
//      start the game or register things here yet — the server is not
//      ready for that.
//   2. setup() — the server is waking up. This is where we load the
//      config files, create the game manager, and register the
//      test command. (Events and pad detection come later.)
//   3. start() — the server is ready for players. This is where the
//      lobby opens and the once-a-second tick starts.
//   4. shutdown() — the server is stopping. This is where we stop
//      the tick timer and clean up.
//
// NOTE ON METHOD VISIBILITY (verified against the real 0.8.0 server
// JAR): the Hytale base class PluginBase declares setup(), start()
// and shutdown() as protected, so we override them as protected too.
// Matching the base class exactly keeps the code honest and avoids
// surprises if Hytale ever changes these methods.
//
// NOTE ON LOGGING (also verified against the real 0.8.0 JAR):
// getLogger() returns a HytaleLogger, which is a Flogger logger. It
// does NOT have an .info("...") method — some older guides show that,
// but it does not compile against 0.8.0. The correct call is
//   getLogger().at(Level.INFO).log("...");
// That is why every log line below uses .at(Level.INFO).log(...).
//
// NOTE ON COLOURED CONSOLE LINES (verified against the 0.8.0 JAR):
// Hytale's log formatter (HytaleLogFormatter) colours a line by its
// log LEVEL when ANSI is on (the console), and strips ANSI codes
// when it is off (the log file). It also has a stripAnsi() step for
// file output, so an ANSI code embedded in a message is safe: it
// colours the console line and never pollutes the log file. That is
// exactly what ConsoleColorUtil is for — its constants (CYAN,
// GREEN, YELLOW, ...) are the ANSI codes Hytale itself uses.
// logInfo() below wraps every Haywire INFO line in CYAN, so our
// lines stand out in the console the way Hytale's green
// "Hytale Server Booted!" line does, without touching the log file.
// SEVERE lines are left alone: the formatter already colours those
// red, and a red line should always mean "something went wrong".
//
// NOTE ON HYTALE VERSION: Haywire is pinned to Hytale 0.8.3
// (pom.xml dependency + manifest.json ServerVersion). It was
// bumped from 0.8.2 on 2026-12-23: the 0.8.3 Server JAR is
// byte-identical to 0.8.2 except its manifest and Sentry
// metadata, and every class Haywire uses diffed unchanged, so
// no code changes were needed. Earlier bump, 0.8.0 to 0.8.1 on
// 2026-12-11: every Hytale class Haywire uses was diffed
// between those JARs with javap and no public/protected API
// changed. Comments below and in other files that say "verified
// in the 0.8.0 JAR" are historical notes about when that check
// was first done — they stay accurate as history.
public class HaywirePlugin extends JavaPlugin {

    // The three config files, registered with Hytale's config system.
    // WHY as field initialisers, not in setup()? Because Hytale's
    // withConfig() only works before setup() starts — it throws
    // IllegalStateException ("Must be called before setup") if you
    // call it later. That rule is in the real 0.8.0 code
    // (PluginBase.withConfig checks that the plugin state is NONE),
    // and the Hytale docs say the same: register configs as field
    // initialisers. The names here ("config", "chicken", "farmer")
    // become the file names config.json, chicken.json and farmer.json
    // in the plugin's data folder. Hytale loads them during preLoad(),
    // and setup() below loads them explicitly as well (see there).
    private final Config<GameConfig> lobbyConfigFile = withConfig("lobby", GameConfig.LOBBY_CODEC);
    private final Config<GameConfig> matchConfigFile = withConfig("match", GameConfig.MATCH_CODEC);
    private final Config<GameConfig> tasksConfigFile = withConfig("tasks", GameConfig.TASKS_CODEC);
    private final Config<GameConfig> cameraConfigFile = withConfig("camera", GameConfig.CAMERA_CODEC);
    private final Config<GameConfig> instanceConfigFile = withConfig("instance", GameConfig.INSTANCE_CODEC);
    private final Config<GameConfig> testingConfigFile = withConfig("testing", GameConfig.TESTING_CODEC);
    private GameConfigStore gameConfigFile;
    private final Config<AnimalConfig> chickenConfigFile = withConfig("chicken", ChickenConfig.CODEC);
    // One config file per animal (2026-12-24): pig.json,
    // cow.json, sheep.json, goat.json beside chicken.json.
    private final Config<AnimalConfig> pigConfigFile =
            withConfig("pig", AnimalConfig.codecFor(AnimalType.PIG));
    private final Config<AnimalConfig> cowConfigFile =
            withConfig("cow", AnimalConfig.codecFor(AnimalType.COW));
    private final Config<AnimalConfig> sheepConfigFile =
            withConfig("sheep", AnimalConfig.codecFor(AnimalType.SHEEP));
    private final Config<AnimalConfig> goatConfigFile =
            withConfig("goat", AnimalConfig.codecFor(AnimalType.GOAT));
    private final Config<FarmerConfig> farmerConfigFile = withConfig("farmer", FarmerConfig.CODEC);

    // The loaded config values, filled in by setup().
    private GameConfig gameConfig;
    private AnimalConfig chickenConfig;
    private final java.util.Map<String, AnimalConfig> animalConfigs =
            new java.util.HashMap<>();
    private FarmerConfig farmerConfig;

    // Concurrent matches core (MatchRegistry): one permanent
    // lobby game/bridge/dummy-spawner for the shared queue, plus
    // a fresh game/bridge/spawner per running match (cap:
    // MaxConcurrentMatches in match.json, default 5). The three
    // fields below are the LOBBY trio, passed to the commands
    // alongside the registry: queue/pad/setup reads through them
    // stay correct, setup writes gate on registry.setupRefusal(),
    // and match-scoped command actions (skip, testpen,
    // filldamage, testescape, task meter, press) resolve the
    // sender's/sole match through the registry instead.
    private MatchRegistry matchRegistry;
    private HaywireGame game;
    private WorldBridge worldBridge;
    private DummySpawner dummySpawner;

    // Slice 0 separate-worlds spike (throwaway operator test).
    private InstanceSpike instanceSpike;

    // The once-a-second timer that drives the match. It runs on
    // Hytale's TaskRegistry if that accepts it (see start()), and
    // falls back to a plain Java timer if it does not. Only one of
    // the two is ever running: tickFuture when TaskRegistry is in
    // use, tickExecutor when the fallback is in use.
    private ScheduledFuture<?> tickFuture;
    private ScheduledExecutorService tickExecutor;

    // The 25-millisecond fast tick (40 times a second) that
    // keeps the carried animal's ROTATION locked to the
    // farmer's facing (see WorldBridge.carryTick). The carry
    // itself is the engine's mount lock — position is never
    // nudged (Alayna scrapped nudging entirely, 2026-12-11) —
    // but the mount carries no rotation, so Haywire syncs the
    // chicken's yaw itself. At the old 50 ms period that yaw
    // updated in 20-steps-a-second snaps while the farmer
    // turned, which felt choppy in first person (live test,
    // 2026-12-11); 25 ms halves each step. The tick's other
    // jobs (NPC position refresh, mount re-assert) still run
    // only every other tick, at their old 50 ms rate, so the
    // faster tick does not double their cost. Same
    // TaskRegistry-first, plain-Java-fallback pattern as the
    // 1-second tick above, and the same rule — only one of
    // the two is ever running.
    private static final long FAST_TICK_PERIOD_MILLIS = 25;
    private ScheduledFuture<?> fastTickFuture;
    private ScheduledExecutorService fastTickExecutor;

    // A shortcut so the game code can log through Hytale's logger
    // without importing any Hytale classes itself. HaywireGame and
    // LobbyManager take a Consumer<String> for logging — this one
    // forwards every message to logInfo(), so game logs get the
    // same cyan colour as the plugin's own lines.
    private final Consumer<String> log = this::logInfo;

    // Log one INFO line in cyan, so Haywire's lines are easy to
    // spot in the console (see the colour note at the top of this
    // file). "\u001b[m" is the ANSI reset code — the same one
    // Hytale's own formatter uses for INFO lines — so the colour
    // stops at the end of our message and does not bleed into the
    // next plugin's lines. In the log file the formatter strips
    // both codes, so the file stays plain text.
    private void logInfo(String message) {
        getLogger().at(Level.INFO).log(ConsoleColorUtil.CYAN + message + "\u001b[m");
    }

    // The constructor. Hytale calls this once, when it loads the plugin.
    // The @Nonnull annotation is Hytale's way of saying "init will never
    // be null — you can rely on it". We must pass it to super(init).
    public HaywirePlugin(@Nonnull JavaPluginInit init) {
        super(init);
        logInfo("Haywire constructed — Barn Escape V1.");
    }

    // setup() runs during server start-up, before players can join.
    // It does three things, in order:
    //   1. Load the three config files (and save them, so they are
    //      created on disk if this is the first run).
    //   2. Create the match manager (HaywireGame + its LobbyManager).
    //   3. Register the test-only /haywiredummy command.
    @Override
    protected void setup() {
        // Load each config. load() returns a CompletableFuture; .join()
        // waits for it, so by the next line the values are ready.
        // If a file does not exist yet, Hytale uses the defaults from
        // the CODEC (which match config.yml / chicken.yml / farmer.yml),
        // and save() below writes the file out so it can be edited.
        // Verified in the 0.8.0 JAR: Config.load(), Config.get() and
        // Config.save() all exist with exactly these signatures.
        gameConfigFile = new GameConfigStore(lobbyConfigFile, matchConfigFile,
                tasksConfigFile, cameraConfigFile, instanceConfigFile, testingConfigFile,
                getDataDirectory(), log);
        gameConfig = gameConfigFile.load();
        chickenConfig = chickenConfigFile.load().join();
        animalConfigs.put(AnimalType.CHICKEN.id(), chickenConfig);
        animalConfigs.put(AnimalType.PIG.id(), pigConfigFile.load().join());
        animalConfigs.put(AnimalType.COW.id(), cowConfigFile.load().join());
        animalConfigs.put(AnimalType.SHEEP.id(), sheepConfigFile.load().join());
        animalConfigs.put(AnimalType.GOAT.id(), goatConfigFile.load().join());
        farmerConfig = farmerConfigFile.load().join();
        // Clamp (and self-heal, e.g. a placed pen gate whose
        // PenSet flag was lost) BEFORE saving, so the healed
        // state is what lands on disk — saving first used to
        // cement a partial config across restarts.
        if (chickenConfig.applyChickenCooldownMigration()) {
            logInfo("Haywire: chicken speed-burst cooldown migrated once "
                    + "from 12s to 15s in chicken.json (egg blind is already "
                    + "15s; edit SpeedBurstCooldownSeconds / "
                    + "EggCooldownSeconds in chicken.json to tune).");
        }
        if (chickenConfig.applyChickenSpinMigration()) {
            logInfo("Haywire: chicken spin settings migrated once "
                    + "in chicken.json (SpinDurationSeconds, "
                    + "SpinParticleSystemId and the SpinParticle*Color keys "
                    + "are now in the file to edit).");
        }
        if (animalConfigs.get(AnimalType.PIG.id()).applyPigSizeMigration()) {
            logInfo("Haywire: pig size increased to 1.35x (Scale, grab box and "
                    + "carry offset migrated once in pig.json; edit pig.json to tune).");
        }
        animalConfigs.values().forEach(AnimalConfig::clampToSaneRanges);
        farmerConfig.clampToSaneRanges();
        chickenConfigFile.save().join();
        pigConfigFile.save().join();
        cowConfigFile.save().join();
        sheepConfigFile.save().join();
        goatConfigFile.save().join();
        farmerConfigFile.save().join();
        // Recolour the chicken spin spawners from config
        // before players join (baked #754c2b needs no
        // work; retried in start() if assets not loaded).
        ChickenAbilities.applySpinParticleColors(
                chickenConfig.spinParticleRingColor,
                chickenConfig.spinParticleSoftRingColor,
                chickenConfig.spinParticleSparkColor, log);

        logInfo("Haywire config loaded from " + getDataDirectory()
                + " — timer " + gameConfig.timerMinutes + " min, min " + gameConfig.minAnimals
                + " animals, max " + gameConfig.maxAnimals + " animals, scramble " + gameConfig.scrambleSeconds
                + "s, lobby countdown " + gameConfig.lobbyCountdownSeconds + "s, chicken speed "
                + chickenConfig.speed + ", farmer speed " + farmerConfig.speed + ".");
        logInfo("Haywire: to change these numbers, edit lobby.json, match.json, tasks.json, "
                + "camera.json, instance.json, testing.json, chicken.json, pig.json, "
                + "cow.json, sheep.json, goat.json and farmer.json "
                + "in the folder above (see docs/CONFIG.md), then restart the server.");

        // Create the concurrent-matches registry. It builds the
        // permanent lobby game/bridge/dummy-spawner (shared queue,
        // pads, countdown, pad dummy bodies) and creates a fresh
        // game/bridge/spawner per match at countdown finish. The
        // lobby starts closed; start() opens it for real. The
        // game/bridge/dummySpawner fields are the lobby trio —
        // see the facade note on the fields above.
        // Operator-for-building = the instance-edit command
        // permission: operators build/keep the map in the
        // lobby and template editor; match play is Adventure
        // with no block edits and no map for everyone.
        matchRegistry = new MatchRegistry(gameConfig, chickenConfig, farmerConfig, log,
                animalConfigs, getBasePermission() + ".haywireinstance");
        game = matchRegistry.lobbyGame();
        worldBridge = matchRegistry.lobbyBridge();
        dummySpawner = matchRegistry.lobbyDummySpawner();
        logInfo("Haywire: concurrent matches enabled — up to "
                + matchRegistry.maxConcurrentMatches()
                + " farm match(es) at once (MaxConcurrentMatches in match.json); "
                + "the queue reopens as soon as a match launches.");

        // Register the operator-only test command for lobby dummies.
        // Verified in the 0.8.0 JAR: getCommandRegistry() returns a
        // CommandRegistry, and registerCommand(AbstractCommand) is
        // how a plugin adds a command. See HaywireDummyCommand for
        // what it does and how it stays operator-only.
        getCommandRegistry().registerCommand(new HaywireDummyCommand(game, dummySpawner, matchRegistry));

        // Register the operator-only setup command for lobby pads.
        // See HaywirePadCommand: stand where a pad should be and run
        // /haywirepad set --role=animal (or --role=farmer).
        getCommandRegistry().registerCommand(new HaywirePadCommand(game, gameConfigFile, matchRegistry));

        // Register the operator-only setup command for farm spawns.
        // See HaywireSpawnCommand: stand where a spawn should be
        // and run /haywirespawn set --role=animal (or --role=farmer).
        // Until a spawn is set, that role is NOT teleported at match
        // start (see WorldBridge) — so this command is how a test
        // farm gets safe spawns instead of the deadly 0, 0, 0 default.
        getCommandRegistry().registerCommand(new HaywireSpawnCommand(game, gameConfigFile, matchRegistry));

        // Register the operator-only setup command for the lobby
        // return point. See HaywireLobbyCommand: stand in the lobby
        // (NOT on a pad) and run /haywirelobby set. Until it is set,
        // players are NOT teleported back when a match ends — they
        // stay where they are, so a default config can never send
        // anyone to the 0, 0, 0 placeholder.
        getCommandRegistry().registerCommand(new HaywireLobbyCommand(game, gameConfigFile, matchRegistry));

        // Register the operator-only setup command for task
        // stations. See HaywireTaskCommand: stand where a station
        // should be on the farm and run /haywiretask add
        // --name=<name>. Until stations are defined, there is
        // nothing to do tasks on — the match still runs, but the
        // damage meter can never fill.
        getCommandRegistry().registerCommand(new HaywireTaskCommand(game, gameConfigFile, matchRegistry));

        // Register the TEST HARNESS for pressing a skill-check.
        // See HaywirePressCommand: /haywirepress lets any animal
        // press the skill-check at the station they are standing
        // at. It is the fallback for the real press key (F, below)
        // — the harness always works, even if the input action
        // never fires on a server.
        getCommandRegistry().registerCommand(new HaywirePressCommand(worldBridge, matchRegistry));

        // Register the TEST command for skipping time. See
        // HaywireSkipCommand: /haywireskip skips the timed stage
        // that is running right now (lobby countdown, scramble,
        // or match timer), so a match can be tested end-to-end
        // without waiting out the full 10-minute timer.
        getCommandRegistry().registerCommand(new HaywireSkipCommand(game, matchRegistry));

        // Register the operator-only setup command for the coop
        // (pen). See HaywirePenCommand: stand where the coop
        // should be and run /haywirepen set. Until the coop is
        // set, the farmer can grab animals but cannot pen them —
        // so this command is how a test farm gets a working pen
        // instead of a 0, 0, 0 placeholder. It also carries the
        // TEST ONLY /haywirepen testpen action, which pens one
        // free dummy animal so the rescue hold can be tested solo.
        getCommandRegistry().registerCommand(new HaywirePenCommand(game, gameConfigFile, matchRegistry));
        getCommandRegistry().registerCommand(new com.shatterpointstudio.haywire.commands.HaywireAnimalCommand(
                "haywireanimal", "/haywireanimal", game, gameConfigFile,
                matchRegistry, worldBridge, getBasePermission() + ".haywireanimal"));
        getCommandRegistry().registerCommand(new HaywireExitCommand(game, gameConfigFile, matchRegistry));
        getCommandRegistry().registerCommand(new HaywireEndScreenCommand(game, gameConfigFile, worldBridge, matchRegistry));

        // Slice 0 separate-worlds spike: operator-only test that
        // a fresh farm-template copy spawns, transfers, morphs,
        // returns, and removes cleanly. No match flow involved.
        instanceSpike = new InstanceSpike(matchRegistry, gameConfig, worldBridge, log);
        matchRegistry.setSpike(instanceSpike);
        getCommandRegistry().registerCommand(
                new HaywireInstanceCommand(game, instanceSpike, gameConfigFile));

        // The /haywire root: second, shorter spelling of every
        // command above (/haywire dummy, /haywire pad, ...).
        // Registered AFTER the old top-level commands, which all
        // keep working unchanged. The root's subcommands are
        // second instances of the same classes, built with the
        // same lobby trio, the same registry and the same spike,
        // and each pins its permission back to the old top-level
        // node (base permission + old command name) — see
        // HaywireRootCommand for why the root itself stays open.
        getCommandRegistry().registerCommand(new HaywireRootCommand(
                game, dummySpawner, gameConfigFile, worldBridge,
                instanceSpike, matchRegistry, getBasePermission()));

        // The farmer's left-click grab: register the damage
        // system that turns a farmer's melee hit into a grab
        // (see HaywireGrabSystem). It declares its own group
        // (the damage filter group, which runs before any damage
        // is applied) and its own query (entities with a UUID),
        // so registration needs no extra arguments — exactly how
        // EntitysRealm registers its KillerHitSystem. The system
        // lives for the life of the plugin and asks the game
        // "is a match running?" on every hit, so it needs no
        // enabling or disabling. ONE CATCH (see HaywireGrabSystem):
        // left-click grabs only fire when the farm world's PvP is
        // ON — the Q pickup action below works with PvP off.
        getEntityStoreRegistry().registerSystem(new HaywireGrabSystem(matchRegistry, log));

        // The farmer's mouse clicks: left-click grab and
        // right-click drop are interactions, not input actions
        // (0.8.0 has no mouse keycode — see
        // HaywireClickInteraction). Register both interaction
        // types and hand them their callbacks; WorldBridge sets
        // them on the farmer's entity for each match.
        getCodecRegistry(Interaction.CODEC).register(
                HaywireClickInteraction.Grab.ID, HaywireClickInteraction.Grab.class,
                HaywireClickInteraction.Grab.CODEC);
        getCodecRegistry(Interaction.CODEC).register(
                HaywireClickInteraction.Drop.ID, HaywireClickInteraction.Drop.class,
                HaywireClickInteraction.Drop.CODEC);
        HaywireClickInteraction.setHandlers(matchRegistry::clickGrab, matchRegistry::clickDrop, log);

        // Task signs + pen gate: right-click a sign starts
        // working it (animal) / messes it up (farmer); F on a
        // sign is one skill-check press while working (deduped
        // against the F input action in WorldBridge); F on the
        // gate toggles it in the lobby, and in a match rescue
        // is the hold aimed at the gate. See HaywireTaskInteraction.
        getCodecRegistry(Interaction.CODEC).register(
                HaywireTaskInteraction.TaskUse.ID, HaywireTaskInteraction.TaskUse.class,
                HaywireTaskInteraction.TaskUse.CODEC);
        getCodecRegistry(Interaction.CODEC).register(
                HaywireTaskInteraction.PenUse.ID, HaywireTaskInteraction.PenUse.class,
                HaywireTaskInteraction.PenUse.CODEC);
        getCodecRegistry(Interaction.CODEC).register(
                HaywireTaskInteraction.ExitUse.ID, HaywireTaskInteraction.ExitUse.class,
                HaywireTaskInteraction.ExitUse.CODEC);
        getCodecRegistry(Interaction.CODEC).register(
                HaywireTaskInteraction.TaskActivate.ID, HaywireTaskInteraction.TaskActivate.class,
                HaywireTaskInteraction.TaskActivate.CODEC);
        HaywireTaskInteraction.setHandlers(matchRegistry::pressFromStationUse,
                matchRegistry::activateFromStationRightClick,
                matchRegistry::penGateUse, matchRegistry::exitGateUse, log);

        // Physical setup: placing a pen gate / task sign
        // registers the coop / station (lobby only). See
        // SetupPlacementSystem; commands are /haywirepen gate
        // and /haywiretask sign.
        getEntityStoreRegistry().registerSystem(
                new SetupPlacementSystem(matchRegistry, gameConfigFile, log));
        // Lobby selector animals: F / right-click on a selector
        // NPC picks that animal (UseEntityEvent). The F-press
        // aim fallback in WorldBridge covers a click that never
        // reaches this system.
        getEntityStoreRegistry().registerSystem(
                new com.shatterpointstudio.haywire.world.SelectorUseSystem(matchRegistry, log));
        // Cow dig/use/activate: the player swing whips the cow
        // model, so a cow in play gets its own Hurt animation
        // instead (Alayna, 2026-12-26). Cow only — see
        // CowActionAnimationSystem.
        getEntityStoreRegistry().registerSystem(
                new com.shatterpointstudio.haywire.world.CowActionAnimationSystem(matchRegistry, log));

        // Adventure block-edit guards (Alayna, 2026-12-28):
        // no block damage/break/place for match players or
        // non-operators; operators build in the lobby and
        // template editor. Break/place keep the capped
        // offset diagnostic + far-edit guard from 2026-12-11.
        getEntityStoreRegistry().registerSystem(
                new BlockDamageGuardSystem(matchRegistry, log));
        // No death in Haywire (Alayna, 2026-12-28): all
        // damage to match players is cancelled, and if a
        // death ever slips through, the respawn restores
        // role spawn/morph/camera instead of leaving a
        // default human body in the farm.
        getEntityStoreRegistry().registerSystem(
                new com.shatterpointstudio.haywire.world.MatchDamageGuardSystem(matchRegistry, log));
        getEntityStoreRegistry().registerSystem(
                new com.shatterpointstudio.haywire.world.MatchRespawnSystem(matchRegistry, log));
        getEntityStoreRegistry().registerSystem(
                new BreakBlockDiagnosticSystem(matchRegistry, log));
        getEntityStoreRegistry().registerSystem(
                new PlaceBlockDiagnosticSystem(matchRegistry, log));

        // Carry rotation in phase: an ECS system ordered after
        // player input, before tracker replication, so the
        // chicken yaw sent each tick matches the farmer body
        // yaw sent that tick (the 25 ms timer was exactly one
        // world tick stale — see CarryRotationSystem). If
        // registration ever fails, the timer sync stays on.
        try {
            getEntityStoreRegistry().registerSystem(new CarryRotationSystem(matchRegistry));
            matchRegistry.setEcsRotationActive(true);
            logInfo("Haywire carry rotation: ECS in-phase sync registered "
                    + "(chicken solid in the farmer's arms, body yaw only).");
        } catch (RuntimeException error) {
            matchRegistry.setEcsRotationActive(false);
            logInfo("Haywire carry rotation: ECS sync could not register (" + error
                    + ") — falling back to the 25 ms timer sync.");
        }

        // Listen for the real press key: the Haywire_Press server
        // input action (F by default). See WorldBridge for the
        // honesty note: the action is declared in the asset pack
        // (Server/InputActions/Haywire_Press.json, shipped because
        // the manifest sets IncludesAssetPack), and this registers
        // for its Started event — one event per key press, repeats
        // ignored by the engine. The first few presses are logged
        // as a diagnostic (see WorldBridge.onHaywirePress), and
        // /haywirepress above is the fallback that always works.
        // This REPLACES the old PlayerInteractEvent registration:
        // that event is deprecated in 0.8.0, nothing in the JAR
        // fires it, and Alayna's live test was completely silent.
        registerInputAction(PlayerInputActionEvent.Started.class,
                "Haywire_Press", matchRegistry::onHaywirePress);

        // The farmer's pickup and drop keys: the Haywire_Pickup
        // (Q) and Haywire_Drop (G) server input actions, on the
        // same pattern as the F-key press above (see WorldBridge
        // for why these exist: left-click grabs through the
        // damage pipeline, and right-click has no server event
        // in normal play). Both are rebindable in Settings ->
        // Controls ("Haywire Pickup", "Haywire Drop").


        registerInputAction(PlayerInputActionEvent.Started.class,
                "Haywire_Pickup", matchRegistry::onHaywirePickup);
        registerInputAction(PlayerInputActionEvent.Started.class,
                "Haywire_Drop", matchRegistry::onHaywireDrop);

        // Animal ability keys Q/E/R (dagger-style bottom-right,
        // Alayna 2026-12-26): chicken kit for now.
        registerInputAction(PlayerInputActionEvent.Started.class,
                "Haywire_Ability1", matchRegistry::onAbility1);
        registerInputAction(PlayerInputActionEvent.Started.class,
                "Haywire_Ability2", matchRegistry::onAbility2);
        registerInputAction(PlayerInputActionEvent.Started.class,
                "Haywire_Ability3", matchRegistry::onAbility3);

        // Chicken double jump / flutter: Haywire_Jump on
        // Space, the same key as vanilla jump. Started is
        // the press (ground press = takeoff, air press =
        // double jump), Completed/Canceled mark release
        // for hold-to-flutter. Event-driven like Q/E/R —
        // polling the jumping movement state ate presses.
        registerInputAction(PlayerInputActionEvent.Started.class,
                "Haywire_Jump", matchRegistry::onHaywireJumpStarted);
        registerInputAction(PlayerInputActionEvent.Completed.class,
                "Haywire_Jump", matchRegistry::onHaywireJumpReleased);
        registerInputAction(PlayerInputActionEvent.Canceled.class,
                "Haywire_Jump", matchRegistry::onHaywireJumpReleased);

        // The rescue hold: the Haywire_Hold server input action
        // (F, same key as the press). Started marks "holding",
        // Completed marks "let go", and Canceled marks "let go"
        // too (an interrupted hold must not count as a hold
        // forever). The poll (WorldBridge.pollPens) is what turns
        // a hold into rescue progress — only while a free animal
        // holds F inside the coop's circle with someone penned.
        registerInputAction(PlayerInputActionEvent.Started.class,
                "Haywire_Hold", matchRegistry::onHaywireHoldStarted);
        registerInputAction(PlayerInputActionEvent.Completed.class,
                "Haywire_Hold", matchRegistry::onHaywireHoldCompleted);
        registerInputAction(PlayerInputActionEvent.Canceled.class,
                "Haywire_Hold", matchRegistry::onHaywireHoldCompleted);

        // Per-match chat: PlayerChatEvent is dispatched
        // async-globally (verified in the 0.8.3 JAR:
        // GamePacketHandler builds it with every online player
        // as targets, then sends to event.getTargets()), so
        // filtering targets in MatchRegistry.onPlayerChat scopes
        // delivery to the sender's own match — or to non-match
        // players for lobby/queue/setup chat. Registration
        // failure must never break setup: chat then stays global
        // (the old behaviour) and the log says so plainly.
        try {
            getEventRegistry().registerAsyncGlobal(PlayerChatEvent.class,
                    future -> future.thenApply(event -> {
                        try {
                            matchRegistry.onPlayerChat(event);
                        } catch (RuntimeException error) {
                            logInfo("Haywire: chat scoping failed (message sent unscoped): " + error);
                        }
                        return event;
                    }));
            logInfo("Haywire: per-match chat scoping registered (match chat stays in its farm; lobby chat stays in the lobby).");
        } catch (RuntimeException error) {
            logInfo("Haywire: per-match chat scoping could NOT register (" + error
                    + ") — chat stays global for now.");
        }

        // Lobby-entry stale-effect check: PlayerReadyEvent
        // fires on join and world transfer (verified in the
        // 0.8.3 JAR). Only then — never a per-second poll
        // (Alayna, 2026-12-26). Match-owned players are skipped
        // inside, preserving reconnect into a live end screen.
        try {
            getEventRegistry().registerGlobal(PlayerReadyEvent.class, event -> {
                try {
                    com.hypixel.hytale.server.core.universe.Universe universe =
                            com.hypixel.hytale.server.core.universe.Universe.get();
                    if (universe != null) {
                        for (com.hypixel.hytale.server.core.universe.PlayerRef ref
                                : universe.getPlayers()) {
                            if (ref != null && event.getPlayerRef() != null
                                    && event.getPlayerRef().equals(ref.getReference())) {
                                matchRegistry.onPlayerReady(ref);
                                break;
                            }
                        }
                    }
                } catch (RuntimeException error) {
                    logInfo("Haywire: lobby-entry stale-effect check failed: " + error);
                }
            });
            logInfo("Haywire: lobby-entry stale-effect check registered (join/world-transfer only).");
        } catch (RuntimeException error) {
            logInfo("Haywire: lobby-entry stale-effect check could NOT register (" + error + ").");
        }

        logInfo("Haywire setup complete — lobby and game state ready. "
                + "Test dummies: /haywiredummy add --role=animal --count=3 and "
                + "/haywiredummy add --role=farmer --count=1 (operator only). "
                + "Set the pads with /haywirepad set --role=animal / --role=farmer, the farm spawns with "
                + "/haywirespawn set --role=animal / --role=farmer, the coop with /haywirepen set, "
                + "and the lobby return point with "
                + "/haywirelobby set (operator only, standing in the lobby — not on a pad). "
                + "Set task stations with /haywiretask add --name=<name> (operator only, standing on the farm), "
                + "or /haywiretask sign to get an under-construction sign and place it. "
                + "Get the pen gate with /haywirepen gate and place it where the coop gate belongs. "
                + "Press F at a task station to press the skill-check (rebindable in Settings -> Controls as 'Haywire Press'; "
                + "/haywirepress is the fallback that always works). "
                + "As the farmer, left-click near an animal (or press Q) to grab it, "
                + "carry it to the coop to pen it, right-click (or G) to put it down; a carried animal struggles with F. "
                + "Hold F at the coop for 5 seconds to rescue penned animals. "
                + "Skip the current timed stage while testing with /haywireskip (operator only, test only).");
    }

    // start() runs after every plugin has finished setup, when the
    // server is ready for players. It opens the lobby and starts the
    // once-a-second tick that drives the lobby countdown, the
    // scramble, and the match timer (see HaywireGame.tickOneSecond()),
    // and polls the lobby pads (see WorldBridge.pollPads()).
    //
    // WHY TaskRegistry FIRST, WITH A FALLBACK?
    // Hytale 0.8.0 has a scheduler: TaskRegistry.scheduleAtFixedRate
    // (verified in the real 0.8.0 JAR with javap). It is the right
    // home for the tick, because it is owned by the server: its
    // tasks are cancelled when the plugin shuts down, and it runs on
    // Hytale's own scheduler (a virtual-thread pool). But its
    // admit() method throws RejectedExecutionException if the plugin
    // is not enabled yet when the task is scheduled — and whether
    // the plugin counts as "enabled" during start() could not be
    // proven from the JAR alone. So start() tries TaskRegistry
    // first, and if it refuses, falls back to the plain Java timer
    // that is proven on Alayna's machine. Either way the tick runs,
    // the plugin still starts, and the log says which timer is in
    // use — that line is the thing to check on the live server.
    // The tick itself never touches the world directly: pads are
    // polled (reads only), and teleports / spawns go through
    // world.execute(), so the tick thread is safe either way.
    @Override
    protected void start() {
        ChickenAbilities.applySpinParticleColors(
                chickenConfig.spinParticleRingColor,
                chickenConfig.spinParticleSoftRingColor,
                chickenConfig.spinParticleSparkColor, log);
        matchRegistry.startLobby();
        tickFuture = null;
        tickExecutor = null;
        fastTickFuture = null;
        fastTickExecutor = null;
        try {
            tickFuture = getTaskRegistry().scheduleAtFixedRate(this::tickOnce, 1, 1, TimeUnit.SECONDS);
            logInfo("Haywire started — lobby is open. Tick runs on Hytale's TaskRegistry. "
                    + "Stand on a pad to queue; for solo testing, use /haywiredummy add --role=animal --count=3 "
                    + "and /haywiredummy add --role=farmer --count=1 (operator only).");
        } catch (RejectedExecutionException error) {
            // TaskRegistry refused (plugin not enabled yet, or the
            // registry is shut down): fall back to the plain Java
            // timer. Same tick, same behaviour, different owner.
            tickExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "haywire-tick");
                thread.setDaemon(true);
                return thread;
            });
            tickExecutor.scheduleAtFixedRate(this::tickOnce, 1, 1, TimeUnit.SECONDS);
            logInfo("Haywire started — lobby is open. TaskRegistry refused the tick (" + error.getMessage()
                    + "), so the tick runs on a plain Java timer instead. "
                    + "Stand on a pad to queue; for solo testing, use /haywiredummy add --role=animal --count=3 "
                    + "and /haywiredummy add --role=farmer --count=1 (operator only).");
        }
        // The fast tick (25 ms): carry rotation lock, mount re-assert, NPC position
        // refresh, fallback carry glue and prop dummy walking
        // dummy walking (see WorldBridge.carryTick). Same
        // TaskRegistry-first, plain-Java-fallback pattern as the
        // 1-second tick above, and the same promise — the plugin
        // still starts if the registry refuses, and the log says
        // which timer is in use. It runs in PLAYING only
        // (carryTick checks the state itself), so it costs
        // nothing while players are queueing in the lobby.
        try {
            fastTickFuture = getTaskRegistry().scheduleAtFixedRate(
                    this::fastTickOnce, FAST_TICK_PERIOD_MILLIS, FAST_TICK_PERIOD_MILLIS, TimeUnit.MILLISECONDS);
            logInfo("Haywire fast tick started — smooth carry and dummy walking run on Hytale's TaskRegistry.");
        } catch (RejectedExecutionException error) {
            fastTickExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "haywire-fast-tick");
                thread.setDaemon(true);
                return thread;
            });
            fastTickExecutor.scheduleAtFixedRate(
                    this::fastTickOnce, FAST_TICK_PERIOD_MILLIS, FAST_TICK_PERIOD_MILLIS, TimeUnit.MILLISECONDS);
            logInfo("Haywire fast tick started — TaskRegistry refused it (" + error.getMessage()
                    + "), so it runs on a plain Java timer instead.");
        }
    }

    // One tick: advance the match by one second, then poll the
    // lobby pads (pads only matter in LOBBY — WorldBridge checks
    // the state itself), the task stations (stations only matter
    // in PLAYING — WorldBridge checks that too), and the pens
    // (pen arrivals, rescue holds, carry glue and dummy wandering
    // only matter in PLAYING — WorldBridge checks that too). A tick
    // must never kill the timer: if one tick throws, log it and
    // keep ticking next second. (Without this, one bug in a tick
    // would silently stop every countdown and timer in the game.)
    private int tickFailuresLogged = 0;
    private int fastTickFailuresLogged = 0;

    private void tickOnce() {
        try {
            // The registry ticks every match in isolation (dead
            // farm copy ends only its own match, checked before
            // that match's game tick so nothing fires into a
            // crashed world — 2026-12-15 spam), then the shared
            // lobby countdown and pads.
            if (matchRegistry != null) {
                matchRegistry.tickOneSecond();
            }
        } catch (RuntimeException error) {
            if (tickFailuresLogged < 3) {
                tickFailuresLogged++;
                getLogger().at(Level.SEVERE).log("Haywire tick failed: " + error
                        + (tickFailuresLogged == 3 ? " (further tick failures suppressed)" : ""));
            }
        }
    }

    // One fast tick (25 ms): carry rotation lock and mount
    // re-assert (see WorldBridge.carryTick). Same rule as
    // tickOnce: a failure must never kill the timer — the
    // next 25 ms
    // tick still runs. carryTick already guards its own steps,
    // so this is the outer net.
    private void fastTickOnce() {
        try {
            if (matchRegistry != null) {
                matchRegistry.fastTick();
            }
        } catch (RuntimeException error) {
            if (fastTickFailuresLogged < 3) {
                fastTickFailuresLogged++;
                getLogger().at(Level.SEVERE).log("Haywire fast tick failed: " + error
                        + (fastTickFailuresLogged == 3 ? " (further fast tick failures suppressed)" : ""));
            }
        }
    }

    // shutdown() runs when the server stops (or the plugin is reloaded).
    // Stop the tick timer first, so no tick can run while the game is
    // being torn down, despawn any dummy bodies, strip any chicken
    // morphs still on, reset any cameras still locked in third
    // person, then log. There is no points data to save yet
    // (points tracking is a later piece).
    @Override
    protected void shutdown() {
        if (tickFuture != null) {
            tickFuture.cancel(false);
            tickFuture = null;
        }
        if (tickExecutor != null) {
            tickExecutor.shutdownNow();
            tickExecutor = null;
        }
        // Stop the fast tick first, alongside the 1-second tick,
        // so no carry glue or wander step can run while the game
        // is being torn down.
        if (fastTickFuture != null) {
            fastTickFuture.cancel(false);
            fastTickFuture = null;
        }
        if (fastTickExecutor != null) {
            fastTickExecutor.shutdownNow();
            fastTickExecutor = null;
        }
        // Each step isolated: one dead-world throw must never
        // skip the rest, especially the config save below. The
        // registry cleans up the lobby AND every live match
        // context (dummy bodies, freecam, morphs, cameras, carry
        // effects, station markers, empty farm copies).
        try { if (instanceSpike != null) instanceSpike.shutdown(); }
        catch (RuntimeException e) { logInfo("Haywire shutdown: spike cleanup failed: " + e); }
        try { if (matchRegistry != null) matchRegistry.shutdownAll(); }
        catch (RuntimeException e) { logInfo("Haywire shutdown: match registry cleanup failed: " + e); }
        // Save configs on shutdown and WAIT: setup saves are
        // async, and a restart racing one lost a placed pen
        // gate's PenSet flag live (2026-12-11).
        try {
            if (gameConfigFile != null) gameConfigFile.save().join();
            if (chickenConfigFile != null) chickenConfigFile.save().join();
            if (pigConfigFile != null) pigConfigFile.save().join();
            if (cowConfigFile != null) cowConfigFile.save().join();
            if (sheepConfigFile != null) sheepConfigFile.save().join();
            if (goatConfigFile != null) goatConfigFile.save().join();
            if (farmerConfigFile != null) farmerConfigFile.save().join();
        } catch (RuntimeException error) {
            logInfo("Haywire: saving config on shutdown failed: " + error);
        }
        logInfo("Haywire shutting down — ticks stopped, dummy bodies removed, morphs stripped, cameras reset, carry effects released, hold pose stopped, config saved.");
    }

    // Getters, so later pieces (pad detection, tasks, pens) can reach
    // the game and its configs without going through static state.
    // The LOBBY game (shared queue). Match-scoped callers must
    // resolve through getMatchRegistry() instead.
    public HaywireGame getGame() {
        return game;
    }

    public MatchRegistry getMatchRegistry() {
        return matchRegistry;
    }

    public GameConfig getGameConfig() {
        return gameConfig;
    }

    public AnimalConfig getChickenConfig() {
        return chickenConfig;
    }

    public FarmerConfig getFarmerConfig() {
        return farmerConfig;
    }
}
