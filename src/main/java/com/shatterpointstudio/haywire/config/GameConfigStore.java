package com.shatterpointstudio.haywire.config;

import com.hypixel.hytale.server.core.util.Config;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

// GameConfigStore — split live config files.
// ==========================================
// Hytale's JSON parser rejects // comments (verified
// 2026-12-14: "Unexpected character: 2f, '/'"), so one big
// commented config.json is impossible. Instead settings live
// in smaller files in the plugin data folder:
//   lobby.json    pads, countdown, lobby return point
//   match.json    timer, players, scramble, pen, points
//   tasks.json    task stations and damage-task settings
//   camera.json   lobby return camera view
//   instance.json farm template + template layout
//   testing.json  test dummy settings
//   chicken.json / farmer.json (separate, as before)
// Commented master lists: src/main/resources/*.yml and
// docs/CONFIG.md explain every file and option.
//
// Legacy same-world farm layout deleted 2026-12-14: old
// legacy keys in match.json/tasks.json are ignored on load
// and dropped on save; template layout + lobby values in
// instance.json/lobby.json are preserved. An old single
// config.json is ignored (split files are the live config).
public final class GameConfigStore {
    private final Config<GameConfig> lobby;
    private final Config<GameConfig> match;
    private final Config<GameConfig> tasks;
    private final Config<GameConfig> camera;
    private final Config<GameConfig> instance;
    private final Config<GameConfig> testing;
    private final Path dataDirectory;
    private final Consumer<String> log;
    private GameConfig config;

    public GameConfigStore(Config<GameConfig> lobby, Config<GameConfig> match,
                           Config<GameConfig> tasks, Config<GameConfig> camera,
                           Config<GameConfig> instance, Config<GameConfig> testing,
                           Path dataDirectory, Consumer<String> log) {
        this.lobby = lobby; this.match = match; this.tasks = tasks;
        this.camera = camera; this.instance = instance; this.testing = testing;
        this.dataDirectory = dataDirectory; this.log = log;
    }

    public GameConfig load() {
        GameConfig lobbyPart = lobby.load().join();
        GameConfig matchPart = match.load().join();
        GameConfig tasksPart = tasks.load().join();
        GameConfig cameraPart = camera.load().join();
        GameConfig instancePart = instance.load().join();
        GameConfig testingPart = testing.load().join();
        config = new GameConfig();
        config.copyLobbyFrom(lobbyPart);
        config.copyMatchFrom(matchPart);
        config.copyTasksFrom(tasksPart);
        config.copyCameraFrom(cameraPart);
        config.copyInstanceFrom(instancePart);
        config.copyTestingFrom(testingPart);
        if (config.lobbyReturnCameraView != null
                && !"first".equals(config.lobbyReturnCameraView)
                && !"third".equals(config.lobbyReturnCameraView)) {
            log.accept("Haywire config: LobbyReturnCameraView '"
                    + config.lobbyReturnCameraView
                    + "' is not first/third — falling back to third.");
        }
        config.clampToSaneRanges();
        save().join();
        return config;
    }

    public GameConfig get() { return config; }

    // Sync the one in-memory config into each section file's
    // loaded object, then save every file. Commands call this
    // exactly where they used to call gameConfigFile.save().
    public CompletableFuture<Void> save() {
        if (config == null) return CompletableFuture.completedFuture(null);
        config.clampToSaneRanges();
        if (lobby.get() != null) lobby.get().copyLobbyFrom(config);
        if (match.get() != null) match.get().copyMatchFrom(config);
        if (tasks.get() != null) tasks.get().copyTasksFrom(config);
        if (camera.get() != null) camera.get().copyCameraFrom(config);
        if (instance.get() != null) instance.get().copyInstanceFrom(config);
        if (testing.get() != null) testing.get().copyTestingFrom(config);
        return CompletableFuture.allOf(lobby.save(), match.save(), tasks.save(),
                camera.save(), instance.save(), testing.save());
    }
}
