package com.shatterpointstudio.haywire;

import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;

import javax.annotation.Nonnull;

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
//   2. setup() — the server is waking up. This is where we WILL
//      register things later (events, commands, systems). In this
//      scaffold it only logs a message, because there is no game
//      logic yet.
//   3. start() — the server is ready for players. This is where we
//      WILL start the game loop later. In this scaffold it only logs.
//   4. shutdown() — the server is stopping. This is where we WILL
//      save data and clean up later. In this scaffold it only logs.
//
// WHY only logging for now? This step is a scaffold: it proves the
// project builds and loads, without pretending any game logic exists.
// Real logic (lobby, tasks, damage meter, pens, and so on) will be
// added in small steps after this, in the HaywireGame class.
//
// NOTE ON METHOD VISIBILITY (verified against the real 0.7.7 server
// JAR): the Hytale base class PluginBase declares setup(), start()
// and shutdown() as protected, so we override them as protected too.
// Matching the base class exactly keeps the code honest and avoids
// surprises if Hytale ever changes these methods.
//
// NOTE ON LOGGING (also verified against the real 0.7.7 JAR):
// getLogger() returns a HytaleLogger, which is a Flogger logger. It
// does NOT have an .info("...") method — some older guides show that,
// but it does not compile against 0.7.7. The correct call is
//   getLogger().at(Level.INFO).log("...");
// That is why every log line below uses .at(Level.INFO).log(...).
public class HaywirePlugin extends JavaPlugin {

    // TODO (next step): hold the loaded config objects here.
    // For example, a GameConfig, a ChickenConfig and a FarmerConfig.
    // They do not exist as loaded objects yet — the config holder
    // classes in the config/ folder are plain data holders for now.

    // TODO (next step): hold the game manager here.
    // For example: private HaywireGame game;
    // It will be created in setup() and started in start().

    // The constructor. Hytale calls this once, when it loads the plugin.
    // The @Nonnull annotation is Hytale's way of saying "init will never
    // be null — you can rely on it". We must pass it to super(init).
    public HaywirePlugin(@Nonnull JavaPluginInit init) {
        super(init);
        getLogger().at(Level.INFO).log("Haywire constructed — Barn Escape V1 scaffold.");
    }

    // setup() runs during server start-up, before players can join.
    // Later, this is where we will load the config files and create
    // the HaywireGame manager. For now it only logs, so we can prove
    // the plugin loads without any game code running.
    @Override
    protected void setup() {
        getLogger().at(Level.INFO).log("Haywire setup complete — no game logic yet (scaffold only).");
    }

    // start() runs after every plugin has finished setup, when the
    // server is ready for players. Later, this is where the lobby
    // will open. For now it only logs.
    @Override
    protected void start() {
        getLogger().at(Level.INFO).log("Haywire started — Barn Escape V1 scaffold. Lobby not implemented yet.");
    }

    // shutdown() runs when the server stops (or the plugin is reloaded).
    // Later, this is where we will save any points / game data and stop
    // any running tasks. For now it only logs.
    @Override
    protected void shutdown() {
        getLogger().at(Level.INFO).log("Haywire shutting down — nothing to save yet (scaffold only).");
    }
}
