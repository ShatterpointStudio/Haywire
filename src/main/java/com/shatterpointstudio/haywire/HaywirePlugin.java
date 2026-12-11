package com.shatterpointstudio.haywire;

import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.util.Config;
import com.shatterpointstudio.haywire.commands.HaywireDummyCommand;
import com.shatterpointstudio.haywire.config.ChickenConfig;
import com.shatterpointstudio.haywire.config.FarmerConfig;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.HaywireGame;

import javax.annotation.Nonnull;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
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
    private final Config<GameConfig> gameConfigFile = withConfig("config", GameConfig.CODEC);
    private final Config<ChickenConfig> chickenConfigFile = withConfig("chicken", ChickenConfig.CODEC);
    private final Config<FarmerConfig> farmerConfigFile = withConfig("farmer", FarmerConfig.CODEC);

    // The loaded config values, filled in by setup().
    private GameConfig gameConfig;
    private ChickenConfig chickenConfig;
    private FarmerConfig farmerConfig;

    // The match manager. Created in setup(), opened in start().
    private HaywireGame game;

    // The once-a-second timer that drives the match. Created in
    // start(), stopped in shutdown(). See start() for why a plain
    // Java timer is used here (and what its limits are).
    private ScheduledExecutorService tickExecutor;

    // A shortcut so the game code can log through Hytale's logger
    // without importing any Hytale classes itself. HaywireGame and
    // LobbyManager take a Consumer<String> for logging — this one
    // forwards every message to getLogger().at(Level.INFO).log(...).
    private final Consumer<String> log = message -> getLogger().at(Level.INFO).log(message);

    // The constructor. Hytale calls this once, when it loads the plugin.
    // The @Nonnull annotation is Hytale's way of saying "init will never
    // be null — you can rely on it". We must pass it to super(init).
    public HaywirePlugin(@Nonnull JavaPluginInit init) {
        super(init);
        getLogger().at(Level.INFO).log("Haywire constructed — Barn Escape V1.");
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
        gameConfig = gameConfigFile.load().join();
        chickenConfig = chickenConfigFile.load().join();
        farmerConfig = farmerConfigFile.load().join();
        gameConfigFile.save().join();
        chickenConfigFile.save().join();
        farmerConfigFile.save().join();

        // Clamp the loaded numbers into sane ranges, in case someone
        // typed a silly value into a JSON file. See GameConfig for
        // what "sane" means for each number.
        gameConfig.clampToSaneRanges();
        chickenConfig.clampToSaneRanges();
        farmerConfig.clampToSaneRanges();

        getLogger().at(Level.INFO).log("Haywire config loaded from " + getDataDirectory()
                + " — timer " + gameConfig.timerMinutes + " min, min " + gameConfig.minAnimals
                + " animals, max " + gameConfig.maxAnimals + " animals, scramble " + gameConfig.scrambleSeconds
                + "s, lobby countdown " + gameConfig.lobbyCountdownSeconds + "s, chicken speed "
                + chickenConfig.speed + ", farmer speed " + farmerConfig.speed + ".");
        getLogger().at(Level.INFO).log("Haywire: to change these numbers, edit config.json, chicken.json and "
                + "farmer.json in the folder above (see docs/CONFIG.md), then restart the server.");

        // Create the match manager. It starts in LOBBY with an empty
        // queue; start() opens the lobby for real.
        game = new HaywireGame(gameConfig, chickenConfig, farmerConfig, log);

        // Register the operator-only test command for lobby dummies.
        // Verified in the 0.8.0 JAR: getCommandRegistry() returns a
        // CommandRegistry, and registerCommand(AbstractCommand) is
        // how a plugin adds a command. See HaywireDummyCommand for
        // what it does and how it stays operator-only.
        getCommandRegistry().registerCommand(new HaywireDummyCommand(game));

        getLogger().at(Level.INFO).log("Haywire setup complete — lobby and game state ready. "
                + "Test dummies: /haywiredummy add animal 3 and /haywiredummy add farmer 1 (operator only).");
    }

    // start() runs after every plugin has finished setup, when the
    // server is ready for players. It opens the lobby and starts the
    // once-a-second tick that drives the lobby countdown, the
    // scramble, and the match timer (see HaywireGame.tickOneSecond()).
    //
    // WHY A PLAIN JAVA TIMER?
    // Hytale 0.8.0 DOES have a scheduler now: TaskRegistry gained
    // scheduleAtFixedRate(Runnable, long, long, TimeUnit) in Update 8
    // (verified in the real 0.8.0 JAR with javap — that method did
    // not exist in 0.7.7, which is why the plain Java timer was used
    // then). The tick still uses
    // java.util.concurrent.ScheduledExecutorService in this
    // version-bump commit, on purpose: the plain Java timer is
    // proven (it runs on Alayna's machine), while the new
    // TaskRegistry call's runtime behaviour — which thread it runs
    // on, and when its registry is enabled — cannot be checked from
    // the JAR alone and has not been tested on a live server yet.
    // Moving the tick to TaskRegistry is a deliberate follow-up for
    // the next phase, when teleport / world work lands and the
    // thread the tick runs on starts to matter. Until then, the tick
    // only changes lobby / game state and logs; it never touches the
    // Hytale world directly. When teleport / role-card work lands
    // (a later piece), that work must run on Hytale's server thread,
    // not on this timer thread — that is marked as a TODO in
    // HaywireGame.
    @Override
    protected void start() {
        game.startLobby();
        tickExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "haywire-tick");
            thread.setDaemon(true);
            return thread;
        });
        tickExecutor.scheduleAtFixedRate(() -> {
            try {
                game.tickOneSecond();
            } catch (RuntimeException error) {
                // A tick must never kill the timer: if one tick
                // throws, log it and keep ticking next second.
                // (Without this, one bug in a tick would silently
                // stop every countdown and timer in the game.)
                getLogger().at(Level.SEVERE).log("Haywire tick failed: " + error);
            }
        }, 1, 1, TimeUnit.SECONDS);
        getLogger().at(Level.INFO).log("Haywire started — lobby is open. Stand on a pad to queue (pad detection is a later piece); "
                + "for solo testing, use /haywiredummy add animal 3 and /haywiredummy add farmer 1 (operator only).");
    }

    // shutdown() runs when the server stops (or the plugin is reloaded).
    // Stop the tick timer first, so no tick can run while the game is
    // being torn down, then log. There is no points data to save yet
    // (points tracking is a later piece).
    @Override
    protected void shutdown() {
        if (tickExecutor != null) {
            tickExecutor.shutdownNow();
            tickExecutor = null;
        }
        getLogger().at(Level.INFO).log("Haywire shutting down — tick stopped, nothing to save yet.");
    }

    // Getters, so later pieces (pad detection, tasks, pens) can reach
    // the game and its configs without going through static state.
    public HaywireGame getGame() {
        return game;
    }

    public GameConfig getGameConfig() {
        return gameConfig;
    }

    public ChickenConfig getChickenConfig() {
        return chickenConfig;
    }

    public FarmerConfig getFarmerConfig() {
        return farmerConfig;
    }
}
