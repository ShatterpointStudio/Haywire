package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.builtin.instances.InstancesPlugin;
import com.hypixel.hytale.builtin.instances.config.InstanceWorldConfig;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.config.InstanceCameraMode;
import com.shatterpointstudio.haywire.game.CameraViewTracker;
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

// InstanceSpike — Slice 0 of the separate-worlds update.
// ======================================================
// BEGINNER NOTE — what is this file, and why "Slice 0"?
// Slices 1-5 build the real separate-worlds system (lobby in
// this world, farm as a template, fresh copy per match,
// concurrent matches, hardening + docs). Slice 0 is a throwaway
// test BEFORE that work: it proves Hytale's built-in instances
// mechanism works on Alayna's server, with our camera sequence,
// before any match flow is refactored around it. If this spike
// fails live, we learn exactly why cheaply. The operator command
// is /haywireinstance (see HaywireInstanceCommand); this class is
// the machinery behind it. Delete both when Slice 3 wires
// instances into real matches.
//
// THE SEQUENCE (the proven live camera order, 2026-12-12):
//   1. Spawn a fresh copy of the farm template FIRST, while the
//      player is still in the lobby in first person. No fixed
//      instance key is passed — a fixed key would REUSE an old
//      copy instead of making a fresh one.
//   2. Prime the player into UNLOCKED third person in the lobby
//      (the server mimic of pressing V before the pad). A locked
//      prime broke vanilla targeting live — never lock the prime.
//   3. Settle 1 second, then transfer into the copy at the
//      arrival point (/haywireinstance setarrival, set standing
//      in the template edit world).
//   4. Morph into a chicken 500ms after transfer; the morph code
//      locks third person after the morph, when the view does
//      not change.
//   5. Return: unmorph (which also resets to first person), then
//      Haywire's OWN lobby return teleport — never the engine's
//      instance return point, which is where you left from (the
//      pad — landing there would instantly re-queue you), and
//      never both racing.
//   6. Once the copy is verified empty, safeRemoveInstance marks
//      it remove-when-empty and its copied folder is deleted.
//      The template itself is never touched by a spike run.
//
// FAILURE RULES: every refusal is a chat message + log line, and
// nobody is ever teleported on a failure path. A failed spawn
// removes any half-made copy and resets the camera if primed.
// (The requeue-then-unqueue rule Alayna chose applies to real
// matches in Slice 3; the spike has no queue to protect.)
//
// ONE AT A TIME: the spike tracks a single operator + copy.
// Starting a second spike while one is live is refused —
// concurrent instances are Slice 4, after match sessions exist.
public final class InstanceSpike {

    private final HaywireGame game;
    private final GameConfig config;
    private final WorldBridge worldBridge;
    private final Consumer<String> log;

    // The one live spike copy, or null. Guarded by synchronizing
    // on this instance — command, async spawn callback, and
    // delayed return checks can all touch it from different
    // threads.
    private World spikeWorld;
    private String spikePlayerId;
    private boolean spikeBusy;
    // Camera mode captured at start, so changing the config
    // mid-run can never change how THIS run hands the camera
    // back on return.
    private InstanceCameraMode spikeCameraMode = InstanceCameraMode.PROVEN;
    // V-tracked view captured at start, before any prime —
    // vtrack restores exactly this on return.
    private CameraViewTracker.View spikeCapturedView = CameraViewTracker.View.UNKNOWN;
    // Deep-dive lobbylock: locked third in the lobby, no copy.
    private boolean lobbyLockActive;
    // Deep-dive readygated: waiting for PlayerReadyEvent in
    // the copy before morph+lock (timeout fallback in start).
    private boolean readyPending;
    private long readyWaitStartedMillis;
    // vtrackjoin: players already seen this session, so the
    // join override fires ONCE per connection — on the first
    // PlayerReadyEvent — never on return-to-lobby or transfer
    // ready events. Disconnect removes the entry, so a rejoin
    // is forced (and calibrated) again.
    private final java.util.Set<String> joinOverrideSeen =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    public InstanceSpike(HaywireGame game, GameConfig config,
                         WorldBridge worldBridge, Consumer<String> log) {
        this.game = game;
        this.config = config;
        this.worldBridge = worldBridge;
        this.log = log;
    }

    private void chat(PlayerRef playerRef, String text) {
        if (playerRef != null) {
            playerRef.sendMessage(Message.raw(text));
        }
    }

    private String templateName() {
        return config.farmTemplateName == null ? "" : config.farmTemplateName.trim();
    }

    // /haywireinstance status — where things stand, in chat.
    public synchronized void status(PlayerRef playerRef, World world) {
        String template = templateName();
        chat(playerRef, "Haywire instance spike (Slice 0 mechanism, Slice 1 guards):");
        chat(playerRef, "  template: " + (template.isEmpty() ? "(blank — set FarmTemplateName in config.json)" : "'" + template + "'")
                + (template.isEmpty() ? "" : InstancesPlugin.doesInstanceAssetExist(template)
                        ? " — asset exists on this server, WorldGen: " + templateWorldGen(template)
                        : " — NOT FOUND (create it in the writable HaywireMaps pack: "
                                + "/instances edit new " + template + " --pack=ShatterpointStudio:HaywireMaps)"));
        org.joml.Vector3d arrival = config.instanceArrivalPosition();
        chat(playerRef, "  arrival: " + (arrival == null
                ? "NOT SET (stand in the template edit world, /haywireinstance setarrival)"
                : "(" + arrival.x() + ", " + arrival.y() + ", " + arrival.z() + ")"));
        chat(playerRef, "  lobby return: " + (config.lobbyReturnSpawnPosition() == null
                ? "NOT SET (/haywirelobby set in the lobby, not on a pad)" : "set"));
        chat(playerRef, "  you are in world '" + world.getName() + "' — "
                + WorldIdentity.describe(WorldIdentity.of(world, config), config) + ".");
        chat(playerRef, "  camera mode: " + config.instanceCameraMode().configValue()
                + " — " + config.instanceCameraMode().description()
                + ". Change with /haywireinstance camera --mode=<mode> (proven|vtrack|vtrackjoin|unlocklockauto|returnpref-noreset|returnpref-customafter|returnpref-unlockafter|returnpref-custombefore|returnpref-firstafter|lobbylock|unlockthenlock|lockaftermove|readygated|gamemode|relock|morphfirst|lockmorph|custom|delayed)");
        chat(playerRef, "  join camera override: " + (config.joinCameraOverrideActive()
                ? "ACTIVE (vtrackjoin) — fresh lobby joins forced to "
                        + config.joinCameraViewName() + " person (JoinCameraView)"
                : "off (select --mode=vtrackjoin to enable; JoinCameraView="
                        + config.joinCameraViewName() + ")"));
        chat(playerRef, "  " + worldBridge.cameraStateDescribe(playerRef.getUuid().toString())
                + " (/haywireinstance camerastate, cameracalibrate --view=first|third)");
        chat(playerRef, "  template layout: animal spawn " + (config.templateAnimalSpawnSet ? "set" : "NOT SET")
                + ", farmer spawn " + (config.templateFarmerSpawnSet ? "set" : "NOT SET")
                + ", task stations " + config.definedTemplateTaskStationCount() + "/6"
                + ", pen " + (config.templatePenSet ? "set" : "NOT SET")
                + " (legacy layout untouched: " + config.definedTaskStationCount() + " station(s))");
        chat(playerRef, "  spike copy: " + (spikeWorld == null ? "none live"
                : "'" + spikeWorld.getName() + "' (" + spikeWorld.getPlayerCount() + " player(s) inside)"));
    }

    // Human words for what kind of world this is, for status and
    // wrong-world refusals. A live match copy and the template
    // edit world share the template name; editMode tells them
    // apart (edit = setup writes back to the template).
    static String describeWorld(World world) {
        InstanceWorldConfig instance = InstanceWorldConfig.get(world.getWorldConfig());
        if (instance == null || (!instance.isEditMode() && instance.getInstanceName() == null)) {
            return " (not an instance world)";
        }
        // Edit worlds carry NO instanceName (loadInstanceAssetForEdit
        // does not set it — verified in the 0.8.1 JAR); they are
        // identified by editMode + the "instance-edit-<name>" world
        // name. Live copies carry the template name, editMode false.
        return instance.isEditMode()
                ? " (template EDIT world — setup here writes to the template)"
                : " (live copy of template '" + instance.getInstanceName() + "')";
    }

    // /haywireinstance camera --mode=<mode> (see InstanceCameraMode)
    // Pick which camera sequence the next spike start uses.
    // Saved to config.json so it survives restart; refused
    // while a spike is live so a run never changes meaning
    // halfway (return uses the mode captured at start anyway).
    public synchronized void setCameraMode(PlayerRef playerRef, String value,
                                           Runnable saveConfig) {
        InstanceCameraMode mode = InstanceCameraMode.parseStrict(value);
        if (mode == null) {
            chat(playerRef, "Haywire: unknown camera mode '" + value
                    + "'. Use --mode=proven, vtrack, vtrackjoin, unlocklockauto, "
                    + "returnpref-noreset, returnpref-customafter, "
                    + "returnpref-unlockafter, returnpref-custombefore, "
                    + "returnpref-firstafter, lobbylock, unlockthenlock, "
                    + "lockaftermove, readygated, gamemode, relock, morphfirst, "
                    + "lockmorph, custom or delayed (last two FAILED live). "
                    + "Nothing was changed.");
            return;
        }
        if (spikeBusy || spikeWorld != null) {
            chat(playerRef, "Haywire: a spike copy is live — return from it before "
                    + "changing camera mode. Nothing was changed.");
            return;
        }
        config.instanceCameraMode = mode.configValue();
        // Join override is part of the candidate system only:
        // selecting vtrackjoin enables it (persisted), any
        // other mode disables it, so normal/proven play is
        // never surprised by a forced join camera.
        config.joinCameraOverrideEnabled = mode.usesJoinOverride();
        if (mode.usesJoinOverride()) {
            // Everyone already online counts as seen: the
            // override must not fire on their next return /
            // transfer ready event. It fires on their NEXT
            // fresh join (disconnect clears the entry).
            Universe universe = Universe.get();
            if (universe != null) {
                for (PlayerRef online : universe.getPlayers()) {
                    joinOverrideSeen.add(online.getUuid().toString());
                }
            }
            joinOverrideSeen.add(playerRef.getUuid().toString());
        }
        saveConfig.run();
        log.accept("Haywire spike: camera mode set to " + mode.configValue()
                + " by " + playerRef.getUsername() + ".");
        chat(playerRef, "Haywire spike: camera mode is now " + mode.configValue()
                + " — " + mode.description() + ". Saved. "
                + (mode.usesJoinOverride()
                        ? "Join override ON: disconnect/reconnect to be forced to "
                                + config.joinCameraViewName()
                                + " person and calibrated, then start. "
                        : "Join override off. ")
                + "Next: /haywireinstance start.");
    }

    // /haywireinstance camerastate — what V-tracking thinks.
    public void cameraState(PlayerRef playerRef) {
        chat(playerRef, "Haywire camera watch: "
                + worldBridge.cameraStateDescribe(playerRef.getUuid().toString()) + ".");
        chat(playerRef, "Calibrate while looking at your screen: "
                + "/haywireinstance cameracalibrate --view=first (or --view=third). "
                + "Then each V press should flip the tracked view.");
    }

    // /haywireinstance cameracalibrate --view=first|third
    public void cameraCalibrate(PlayerRef playerRef, String value) {
        String view = value == null ? "" : value.trim().toLowerCase();
        if (!view.equals("first") && !view.equals("third")) {
            chat(playerRef, "Haywire: use /haywireinstance cameracalibrate --view=first "
                    + "or --view=third, matching the view on your screen right now. "
                    + "Nothing was changed.");
            return;
        }
        worldBridge.calibrateCameraView(playerRef.getUuid().toString(),
                view.equals("third"));
        log.accept("Haywire camera watch: " + playerRef.getUsername()
                + " calibrated tracked view to " + view + " person.");
        chat(playerRef, "Haywire camera watch: tracked view calibrated to "
                + view + " person. Press V and check /haywireinstance camerastate flips.");
    }

    // /haywireinstance edit — load the template in edit mode and
    // send the operator there to build. This is the ONLY way
    // setup should touch the template; a live copy must never be
    // edited as if it were the template.
    public void edit(PlayerRef playerRef, World world) {
        String refusal = WorldIdentity.requireLobby(world, config, "Going to the template editor");
        if (refusal != null) {
            chat(playerRef, refusal + " Return first with /haywireinstance return.");
            return;
        }
        String template = templateName();
        if (template.isEmpty()) {
            chat(playerRef, "Haywire: FarmTemplateName is blank in config.json — set it (default HaywireFarm) and restart.");
            return;
        }
        if (!InstancesPlugin.doesInstanceAssetExist(template)) {
            chat(playerRef, "Haywire: template '" + template + "' does not exist yet. It must live in the");
            chat(playerRef, "writable folder pack ShatterpointStudio:HaywireMaps (the plugin jar and the");
            chat(playerRef, "launcher assets are read-only — bare edit new fails with 'Cannot edit instances");
            chat(playerRef, "when using launcher assets'). Create it with:");
            chat(playerRef, "  /instances edit new " + template + " --pack=ShatterpointStudio:HaywireMaps");
            chat(playerRef, "then set its WorldGen to Flat in instance.bson (docs/SETUP.md), restart,");
            chat(playerRef, "and run /haywireinstance edit again to go build in it.");
            return;
        }
        chat(playerRef, "Haywire: loading template '" + template + "' in edit mode…");
        InstancesPlugin.loadInstanceAssetForEdit(template).whenComplete((editWorld, error) -> {
            if (error != null || editWorld == null) {
                log.accept("Haywire spike: loading template '" + template + "' for edit failed: " + error);
                chat(playerRef, "Haywire: could not load template '" + template + "' for edit — see the server log.");
                return;
            }
            log.accept("Haywire spike: template '" + template + "' edit world ready ('"
                    + editWorld.getName() + "'), sending " + playerRef.getUsername() + " there.");
            // Plain cross-world Teleport component, same mechanism
            // as the lobby return. Arrival is the template's own
            // arrival point if set, else where the operator stands
            // now — building starts wherever they land; setarrival
            // records the real spot once the farm exists.
            org.joml.Vector3d arrival = config.instanceArrivalPosition();
            org.joml.Vector3d here = playerRef.getTransform().getPosition();
            Transform target = arrival != null
                    ? new Transform(arrival.x(), arrival.y(), arrival.z())
                    : new Transform(here.x(), here.y(), here.z());
            world.execute(() -> {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid() || ref.getStore() == null) {
                    return;
                }
                ref.getStore().addComponent(ref, Teleport.getComponentType(),
                        Teleport.createForPlayer(editWorld, target));
                chat(playerRef, "Haywire: you are in the '" + template + "' template EDIT world. "
                        + "Build the farm here, stand where animals should arrive, then /haywireinstance setarrival. "
                        + "Return with /haywireinstance return.");
            });
        });
    }

    // /haywireinstance setarrival — record where players arrive
    // inside a fresh copy. Only in the template EDIT world:
    // recording it in the lobby or a live copy would bake wrong
    // coordinates into every future match (Slice 1 generalises
    // this wrong-world refusal to all setup commands).
    public void setArrival(PlayerRef playerRef, World world, Runnable saveConfig) {
        if (WorldIdentity.of(world, config) != WorldIdentity.Kind.TEMPLATE_EDIT) {
            chat(playerRef, "Haywire: setarrival only works in "
                    + WorldIdentity.describe(WorldIdentity.Kind.TEMPLATE_EDIT, config)
                    + ". You are in '" + world.getName() + "' — "
                    + WorldIdentity.describe(WorldIdentity.of(world, config), config)
                    + ". Go there with /haywireinstance edit first. Nothing was changed.");
            return;
        }
        org.joml.Vector3d position = playerRef.getTransform().getPosition();
        config.instanceArrivalX = position.x();
        config.instanceArrivalY = position.y();
        config.instanceArrivalZ = position.z();
        config.instanceArrivalSet = true;
        saveConfig.run();
        chat(playerRef, "Haywire: instance arrival set to (" + position.x() + ", " + position.y()
                + ", " + position.z() + ") in template '" + templateName() + "' — saved to config.json.");
    }

    // /haywireinstance start — the spike itself. See the class
    // comment for the sequence and why each step is ordered so.
    public void start(PlayerRef playerRef, World world) {
        String playerId = playerRef.getUuid().toString();
        synchronized (this) {
            if (spikeBusy || spikeWorld != null) {
                chat(playerRef, "Haywire: a spike copy is already live"
                        + (spikeWorld == null ? " (starting…)" : " ('" + spikeWorld.getName() + "')")
                        + ". Return from it first with /haywireinstance return.");
                return;
            }
            spikeBusy = true;
            spikePlayerId = playerId;
            spikeCameraMode = config.instanceCameraMode();
            spikeCapturedView = worldBridge.trackedCameraView(playerId);
        }
        try {
            startChecked(playerRef, world, playerId);
        } catch (RuntimeException error) {
            failStart(playerRef, playerId, "unexpected error: " + error);
        }
    }

    private void startChecked(PlayerRef playerRef, World world, String playerId) {
        String template = templateName();
        if (game.getState() != GameState.LOBBY) {
            failStart(playerRef, playerId, "a match is running (" + game.getState()
                    + ") — the spike only runs from the lobby so it can never disturb a match.");
            return;
        }
        if (spikeCameraMode == InstanceCameraMode.LOBBYLOCK) {
            // Deep-dive: lock third HERE, no copy/transfer/morph.
            if (WorldIdentity.of(world, config) != WorldIdentity.Kind.LOBBY) {
                failStart(playerRef, playerId, "lobbylock only works in the lobby.");
                return;
            }
            synchronized (this) { lobbyLockActive = true; }
            worldBridge.spikeLockCamera(playerId);
            org.joml.Vector3d at = playerRef.getTransform().getPosition();
            log.accept("Haywire spike: camera lobbylock — locked third in lobby at ("
                    + at.x() + ", " + at.y() + ", " + at.z() + ") for " + playerRef.getUsername() + ".");
            chat(playerRef, "Haywire spike: camera lobbylock — third person LOCKED here in the lobby, "
                    + "no transfer, no morph. Walk 10+ blocks, turn 180, check outline/break/place. "
                    + "Anchored at this spot = lock alone anchors targeting. "
                    + "Unlock with /haywireinstance return.");
            return;
        }
        World lobbyWorld = WorldBridge.resolveLobbyWorld(config, log);
        if (lobbyWorld == null) {
            failStart(playerRef, playerId, "lobby world '" + config.lobbyWorldName()
                    + "' was not found — check LobbyPadWorld in config.json.");
            return;
        }
        if (WorldIdentity.of(world, config) != WorldIdentity.Kind.LOBBY) {
            failStart(playerRef, playerId, "start only works in "
                    + WorldIdentity.describe(WorldIdentity.Kind.LOBBY, config)
                    + ". You are in '" + world.getName() + "' — "
                    + WorldIdentity.describe(WorldIdentity.of(world, config), config) + ".");
            return;
        }
        if (template.isEmpty() || !InstancesPlugin.doesInstanceAssetExist(template)) {
            failStart(playerRef, playerId, "template '" + template + "' not found. Create it in the "
                    + "writable HaywireMaps pack: /instances edit new " + template
                    + " --pack=ShatterpointStudio:HaywireMaps, build in it via /haywireinstance edit, then retry.");
            return;
        }
        org.joml.Vector3d arrival = config.instanceArrivalPosition();
        if (arrival == null) {
            failStart(playerRef, playerId, "arrival point is not set. /haywireinstance edit, stand where "
                    + "animals should arrive, /haywireinstance setarrival, return, then start.");
            return;
        }
        org.joml.Vector3d returnPoint = config.lobbyReturnSpawnPosition();
        if (returnPoint == null) {
            failStart(playerRef, playerId, "lobby return point is not set (/haywirelobby set in the "
                    + "lobby, not on a pad) — refusing to strand you in a copy with no way back.");
            return;
        }
        InstancesPlugin plugin = InstancesPlugin.get();
        if (plugin == null) {
            failStart(playerRef, playerId, "the built-in Instances plugin is not available on this server.");
            return;
        }
        // LOCK FIX (live 2026-12-13): while the template EDIT
        // world is loaded it holds the template database lock
        // (db/LOCK), and copying the template on Windows fails
        // with a FileSystemException — then the half-copied
        // world wedged the server. So: if the edit world is
        // loaded and EMPTY, unload it first (world shutdown
        // saves its chunks back into the template folder);
        // if someone is inside it, refuse clearly instead of
        // yanking it or crashing into the lock.
        String editWorldName = "instance-edit-" + InstancesPlugin.safeName(template);
        Universe universe = Universe.get();
        World editWorld = universe == null ? null : universe.getWorld(editWorldName);
        if (editWorld != null) {
            if (editWorld.getPlayerCount() > 0) {
                failStart(playerRef, playerId, "the template edit world is open with "
                        + editWorld.getPlayerCount() + " player(s) inside — copying the template "
                        + "now would hit its database lock. Everyone must leave the editor "
                        + "(/haywireinstance return) before start.");
                return;
            }
            chat(playerRef, "Haywire spike: template edit world is still loaded — unloading it "
                    + "first (it holds the template database lock)…");
            log.accept("Haywire spike: unloading empty template edit world '" + editWorldName
                    + "' before spawn (LOCK fix).");
            universe.removeWorldAsync(editWorldName).whenComplete((removed, error) -> {
                if (error != null || !Boolean.TRUE.equals(removed)) {
                    failStart(playerRef, playerId, "could not unload the template edit world ("
                            + error + ") — restart the server, do not enter edit, then start again.");
                    return;
                }
                log.accept("Haywire spike: template edit world unloaded; spawning the copy.");
                spawnCopy(playerRef, world, playerId, template, lobbyWorld, arrival, returnPoint, plugin);
            });
            return;
        }
        spawnCopy(playerRef, world, playerId, template, lobbyWorld, arrival, returnPoint, plugin);
    }

    private void spawnCopy(PlayerRef playerRef, World world, String playerId, String template,
                           World lobbyWorld, org.joml.Vector3d arrival,
                           org.joml.Vector3d returnPoint, InstancesPlugin plugin) {
        // The edit-world unload is async: re-check the operator
        // is still in the lobby before spawning/priming.
        Universe universe = Universe.get();
        PlayerRef current = universe == null ? null
                : universe.getPlayer(UUID.fromString(playerId));
        World currentWorld = current == null ? null : universe.getWorld(current.getWorldUuid());
        if (currentWorld == null
                || WorldIdentity.of(currentWorld, config) != WorldIdentity.Kind.LOBBY) {
            failStart(playerRef, playerId, "you left the lobby while the template editor "
                    + "was unloading — start again from the lobby.");
            return;
        }
        chat(playerRef, "Haywire spike: spawning a fresh copy of template '" + template + "'…");
        log.accept("Haywire spike: spawning fresh copy of template '" + template + "' for "
                + playerRef.getUsername() + " (no instance key — fresh copy every time).");
        // Return point handed to the engine is OUR lobby return
        // point, never the pad the operator is standing near —
        // and Haywire still owns the actual return teleport.
        Transform engineReturn = new Transform(returnPoint.x(), returnPoint.y(), returnPoint.z());
        // FLAT DEFAULT (Alayna, 2026-12-13): a brand-new farm
        // instance with no saved chunks generates FLAT (dirt
        // 76-79, grass 79-80, surface Y=80). A template that
        // already has saved chunks — Alayna's swapped-in flat
        // world file — is NEVER overridden.
        boolean flatDefault = !templateHasSavedChunks(template);
        if (flatDefault) {
            log.accept("Haywire spike: template '" + template + "' has no saved chunks — "
                    + "new copy will generate Flat (dirt 76-79, grass 79-80).");
        }
        CompletableFuture<World> spawned;
        try {
            spawned = plugin.spawnInstance(template, null, lobbyWorld, engineReturn,
                    cfg -> {
                        InstanceWorldConfig.ensureAndGet(cfg).setRemovalConditions(
                                com.hypixel.hytale.builtin.instances.removal.WorldEmptyCondition.REMOVE_WHEN_EMPTY);
                        if (flatDefault) {
                            cfg.setWorldGenProvider(flatGrassProvider());
                        }
                    });
        } catch (RuntimeException error) {
            failStart(playerRef, playerId, cleanSpawnFailure(template, error));
            return;
        }
        spawned.whenComplete((copy, error) -> {
            if (error != null || copy == null) {
                cleanupPartialCopies(template);
                failStart(playerRef, playerId, cleanSpawnFailure(template, error));
                return;
            }
            synchronized (this) {
                spikeWorld = copy;
            }
            InstanceCameraMode mode;
            synchronized (this) {
                mode = spikeCameraMode;
            }
            log.accept("Haywire spike: copy ready — world '" + copy.getName() + "'"
                    + describeWorld(copy) + ". Camera mode " + mode.configValue()
                    + " (" + mode.description() + ").");
            // Camera sequences per mode (see InstanceCameraMode).
            // Only proven/vtrack are known-good targeting; the
            // rest are diagnostics or failed-live comparisons.
            switch (mode) {
                case PROVEN, VTRACK -> {
                    // Proven: prime unlocked in the lobby, 1s
                    // settle, transfer, morph + lock 500ms later.
                    // vtrack captured the tracked view at start
                    // and restores it on return.
                    chat(playerRef, "Haywire spike: copy ready ('" + copy.getName()
                            + "'). Camera " + mode.configValue()
                            + ": priming unlocked third person, transferring in 1 second…");
                    worldBridge.spikePrimeCamera(playerRef, playerId);
                    delayed(1000, playerId, copy, () -> {
                        transferIn(playerRef, playerId, copy, arrival);
                        delayed(500, playerId, copy, () -> {
                            worldBridge.spikeMorph(playerId, mode);
                            chatChicken(playerRef);
                        });
                    });
                }
                case MORPHFIRST -> {
                    // Diagnostic: morph in the LOBBY first (brief
                    // chicken in the lobby), then unlocked prime,
                    // settle, transfer, lock after arrival.
                    chat(playerRef, "Haywire spike: copy ready. Camera morphfirst: "
                            + "morphing here in the lobby first, then priming…");
                    worldBridge.spikeMorphNoLock(playerId);
                    delayed(500, playerId, copy, () -> {
                        worldBridge.spikePrimeCamera(playerRef, playerId);
                        delayed(1000, playerId, copy, () -> {
                            transferIn(playerRef, playerId, copy, arrival);
                            delayed(500, playerId, copy, () -> {
                                worldBridge.spikeLockCamera(playerId);
                                chatChicken(playerRef);
                            });
                        });
                    });
                }
                case RELOCK -> {
                    // Diagnostic: locked prime, settle, transfer,
                    // morph, Custom unlock, settle, vanilla lock.
                    chat(playerRef, "Haywire spike: copy ready. Camera relock: "
                            + "locked prime, transferring in 1 second…");
                    worldBridge.spikeLockedPrimeCamera(playerRef, playerId);
                    delayed(1000, playerId, copy, () -> {
                        transferIn(playerRef, playerId, copy, arrival);
                        delayed(500, playerId, copy, () -> {
                            worldBridge.spikeMorph(playerId, mode);
                            delayed(500, playerId, copy, () -> {
                                worldBridge.spikeUnlockCamera(playerId);
                                delayed(500, playerId, copy, () -> {
                                    worldBridge.spikeLockCamera(playerId);
                                    chatChicken(playerRef);
                                });
                            });
                        });
                    });
                }
                case LOCKMORPH -> {
                    // Diagnostic: transfer in queued view, lock
                    // third person, settle, then morph.
                    chat(playerRef, "Haywire spike: copy ready. Camera lockmorph: "
                            + "transferring in your current view, locking, then morphing…");
                    transferIn(playerRef, playerId, copy, arrival);
                    delayed(500, playerId, copy, () -> {
                        worldBridge.spikeLockCamera(playerId);
                        delayed(500, playerId, copy, () -> {
                            worldBridge.spikeMorphNoLock(playerId);
                            chatChicken(playerRef);
                        });
                    });
                }
                case UNLOCKTHENLOCK, LOCKAFTERMOVE -> {
                    // Deep-dive two-step: transfer + morph, then
                    // (unlockthenlock) unlocked third or
                    // (lockaftermove) no camera at all. Operator
                    // walks/checks, then cameralock locks in place.
                    chat(playerRef, "Haywire spike: copy ready. Camera " + mode.configValue()
                            + ": transferring in your current view, morphing"
                            + (mode == InstanceCameraMode.UNLOCKTHENLOCK
                                    ? ", then UNLOCKED third person…" : ", no camera change…"));
                    transferIn(playerRef, playerId, copy, arrival);
                    delayed(500, playerId, copy, () -> {
                        worldBridge.spikeMorphNoLock(playerId);
                        delayed(500, playerId, copy, () -> {
                            if (mode == InstanceCameraMode.UNLOCKTHENLOCK) {
                                worldBridge.spikeUnlockedThirdCamera(playerId);
                                chat(playerRef, "Haywire spike: unlocked third person in the copy. "
                                        + "Walk 10+ blocks, turn 180, check outline NOW (unlocked), "
                                        + "then /haywireinstance cameralock and check again (locked).");
                            } else {
                                chat(playerRef, "Haywire spike: chicken, camera untouched. "
                                        + "Walk 20 blocks, turn 180, then /haywireinstance cameralock. "
                                        + "Anchor at lock spot vs arrival tells us when the snapshot happens.");
                            }
                        });
                    });
                }
                case UNLOCKLOCKAUTO, VTRACKJOIN, RETURNPREF_NORESET, RETURNPREF_CUSTOMAFTER,
                        RETURNPREF_UNLOCKAFTER, RETURNPREF_CUSTOMBEFORE,
                        RETURNPREF_FIRSTAFTER -> {
                    // Candidate entry, automated (unlockthenlock
                    // proven live 2026-12-14): transfer in queued
                    // view, morph, UNLOCKED third, settle, lock.
                    // No lobby prime, no manual cameralock. The
                    // returnpref variants differ ONLY in the
                    // return camera packet (see returnToLobby).
                    chat(playerRef, "Haywire spike: copy ready. Camera " + mode.configValue()
                            + ": transferring in your current view (tracked: "
                            + spikeCapturedView.description()
                            + "), morphing, unlocked third, then auto-lock…");
                    transferIn(playerRef, playerId, copy, arrival);
                    delayed(500, playerId, copy, () -> {
                        worldBridge.spikeMorphNoLock(playerId);
                        delayed(500, playerId, copy, () -> {
                            worldBridge.spikeUnlockedThirdCamera(playerId);
                            delayed(500, playerId, copy, () -> {
                                worldBridge.spikeLockCamera(playerId);
                                chatChicken(playerRef);
                            });
                        });
                    });
                }
                case READYGATED -> {
                    // Deep-dive: morph+lock wait for the client's
                    // PlayerReadyEvent in the copy (join handshake
                    // done), not fixed delays. 10s timeout fallback.
                    chat(playerRef, "Haywire spike: copy ready. Camera readygated: transferring, "
                            + "morph+lock wait for PlayerReadyEvent…");
                    synchronized (this) {
                        readyPending = true;
                        readyWaitStartedMillis = System.currentTimeMillis();
                    }
                    transferIn(playerRef, playerId, copy, arrival);
                    delayed(10000, playerId, copy, () -> {
                        boolean still;
                        synchronized (this) { still = readyPending; readyPending = false; }
                        if (still) {
                            log.accept("Haywire spike: camera readygated — PlayerReadyEvent "
                                    + "did not arrive in 10s, falling back to morph+lock now.");
                            chat(playerRef, "Haywire spike: readygated timed out waiting for "
                                    + "PlayerReadyEvent — morphing+locking now (fallback).");
                            worldBridge.spikeMorphNoLock(playerId);
                            delayed(500, playerId, copy, () -> {
                                worldBridge.spikeLockCamera(playerId);
                                chatChicken(playerRef);
                            });
                        }
                    });
                }
                case GAMEMODE -> {
                    // Deep-dive: engine GameModeType composes
                    // morph + locked camera after arrival.
                    chat(playerRef, "Haywire spike: copy ready. Camera gamemode: transferring, "
                            + "then engine GameModeType " + WorldBridge.SPIKE_GAMEMODE_ID + "…");
                    transferIn(playerRef, playerId, copy, arrival);
                    delayed(500, playerId, copy, () -> {
                        worldBridge.spikeEnterGameMode(playerId);
                        delayed(500, playerId, copy, () -> chatChicken(playerRef));
                    });
                }
                case LOBBYLOCK -> {
                    // Unreachable: lobbylock never spawns a copy.
                    failStart(playerRef, playerId, "lobbylock does not spawn a copy.");
                }
                case CUSTOM, DELAYED -> {
                    // FAILED LIVE 2026-12-14, comparison only:
                    // no prime, transfer, morph, settle, camera.
                    chat(playerRef, "Haywire spike: copy ready ('" + copy.getName()
                            + "'). Camera " + mode.configValue()
                            + " (failed live, comparison): no prime, transferring…");
                    transferIn(playerRef, playerId, copy, arrival);
                    delayed(500, playerId, copy, () -> {
                        worldBridge.spikeMorph(playerId, mode);
                        delayed(500, playerId, copy, () -> {
                            worldBridge.spikeApplyCamera(playerId, mode);
                            chatChicken(playerRef);
                        });
                    });
                }
            }
        });
    }

    // Delayed spike step, dropped if this run already ended.
    private void delayed(long millis, String playerId, World copy, Runnable step) {
        CompletableFuture.delayedExecutor(millis, TimeUnit.MILLISECONDS).execute(() -> {
            if (stillSpike(playerId, copy)) {
                step.run();
            }
        });
    }

    private void chatChicken(PlayerRef playerRef) {
        chat(playerRef, "Haywire spike: you are a chicken in a fresh copy. Check block "
                + "outlines/break/place FAR from arrival in all directions, then "
                + "/haywireinstance return. Break a block too — the next start must be fresh.");
    }

    private void transferIn(PlayerRef playerRef, String playerId, World copy,
                            org.joml.Vector3d arrival) {
        Universe universe = Universe.get();
        PlayerRef current = universe == null ? null : universe.getPlayer(UUID.fromString(playerId));
        if (current == null) {
            log.accept("Haywire spike: " + playerId + " went offline before transfer — removing the copy.");
            cleanupCopy(copy);
            return;
        }
        World from = universe.getWorld(current.getWorldUuid());
        if (from == null) {
            failStart(current, playerId, "you have no world to transfer from.");
            cleanupCopy(copy);
            return;
        }
        Transform target = new Transform(arrival.x(), arrival.y(), arrival.z());
        org.joml.Vector3d returnPoint = config.lobbyReturnSpawnPosition();
        Transform overrideReturn = returnPoint == null ? null
                : new Transform(returnPoint.x(), returnPoint.y(), returnPoint.z());
        from.execute(() -> {
            Ref<EntityStore> ref = current.getReference();
            if (ref == null || !ref.isValid() || ref.getStore() == null) {
                log.accept("Haywire spike: transfer ref invalid for " + current.getUsername() + ".");
                return;
            }
            Store<EntityStore> store = ref.getStore();
            // NOT teleportPlayerToInstance: its Transform is the
            // return override, arrival comes from the template
            // spawn provider (and throws if there is none). The
            // loading variant takes an explicit arrival — pass an
            // already-completed future since the copy is ready.
            InstancesPlugin.teleportPlayerToLoadingInstance(ref, store,
                    CompletableFuture.completedFuture(copy), overrideReturn, target);
            log.accept("Haywire spike: transferred " + current.getUsername()
                    + " into copy '" + copy.getName() + "' at arrival ("
                    + arrival.x() + ", " + arrival.y() + ", " + arrival.z() + ").");
        });
    }

    // /haywireinstance cameralock — deep-dive two-step modes:
    // lock third person HERE, wherever the operator now stands.
    public void cameraLock(PlayerRef playerRef, World world) {
        String playerId = playerRef.getUuid().toString();
        synchronized (this) {
            if (spikeWorld == null || !playerId.equals(spikePlayerId)) {
                chat(playerRef, "Haywire: cameralock only works inside a live spike copy "
                        + "(unlockthenlock / lockaftermove). Nothing changed.");
                return;
            }
        }
        org.joml.Vector3d at = playerRef.getTransform().getPosition();
        worldBridge.spikeLockCamera(playerId);
        log.accept("Haywire spike: cameralock at (" + at.x() + ", " + at.y() + ", " + at.z()
                + ") mode " + spikeCameraMode.configValue() + " for " + playerRef.getUsername() + ".");
        chat(playerRef, "Haywire spike: third person LOCKED here. Walk away, turn 180, "
                + "check outline/break/place — anchored here, at arrival, or correct?");
    }

    // /haywireinstance cameraunlock — safety release: Custom
    // reset wherever you stand. Needed after a
    // returnpref-noreset return, which deliberately sends no
    // camera packet and may land still locked in third.
    public void cameraUnlock(PlayerRef playerRef, World world) {
        String playerId = playerRef.getUuid().toString();
        worldBridge.spikeReturnCamera(playerId, "custom");
        log.accept("Haywire spike: cameraunlock (Custom reset) for "
                + playerRef.getUsername() + " in world '" + world.getName() + "'.");
        chat(playerRef, "Haywire spike: camera released (Custom reset). "
                + "Check your view and that V toggles again.");
    }

    // /haywireinstance microteleport --distance=0|2 — same-world
    // teleport re-sync test after lock (any spike mode).
    public void microTeleport(PlayerRef playerRef, World world, String distanceValue) {
        String playerId = playerRef.getUuid().toString();
        double distance;
        try {
            distance = Double.parseDouble(distanceValue == null ? "" : distanceValue.trim());
        } catch (NumberFormatException bad) {
            chat(playerRef, "Haywire: use /haywireinstance microteleport --distance=0 or --distance=2.");
            return;
        }
        if (distance != 0 && distance != 2) {
            chat(playerRef, "Haywire: microteleport distance must be 0 or 2. Nothing changed.");
            return;
        }
        synchronized (this) {
            if (spikeWorld == null || !playerId.equals(spikePlayerId)) {
                chat(playerRef, "Haywire: microteleport only works inside a live spike copy.");
                return;
            }
        }
        String desc = worldBridge.spikeMicroTeleport(playerId, distance);
        chat(playerRef, "Haywire spike: " + desc + ". Check the outline now — unfrozen or still anchored?");
    }

    // PlayerReadyEvent hook (registered in HaywirePlugin):
    // readygated morph+lock fire here, in the destination
    // world, once the client says it is ready.
    public void onPlayerReady(String playerId, java.util.UUID worldUuid) {
        maybeJoinCameraOverride(playerId, worldUuid);
        World copy;
        synchronized (this) {
            if (!readyPending || spikeWorld == null || !playerId.equals(spikePlayerId)) {
                return;
            }
            copy = spikeWorld;
        }
        if (worldUuid == null || !worldUuid.equals(copy.getWorldConfig().getUuid())) {
            log.accept("Haywire spike: readygated ignoring PlayerReadyEvent in another world.");
            return;
        }
        synchronized (this) { readyPending = false; }
        long waited = System.currentTimeMillis() - readyWaitStartedMillis;
        log.accept("Haywire spike: camera readygated — PlayerReadyEvent in copy after "
                + waited + "ms; morphing, settle 500ms, locking.");
        worldBridge.spikeMorphNoLock(playerId);
        delayed(500, playerId, copy, () -> {
            worldBridge.spikeLockCamera(playerId);
            Universe universe = Universe.get();
            PlayerRef current = universe == null ? null
                    : universe.getPlayer(java.util.UUID.fromString(playerId));
            if (current != null) {
                chatChicken(current);
            }
        });
    }

    // vtrackjoin join override: on a player's FIRST ready
    // event this connection, if they land in the lobby, force
    // JoinCameraView after a settle (so it lands after the
    // client's spawn preference) and calibrate tracking.
    // First ready anywhere else (reconnect into a match/copy)
    // only marks them seen — never force mid-match, and never
    // force on the later return-to-lobby ready event.
    private void maybeJoinCameraOverride(String playerId, java.util.UUID worldUuid) {
        if (!config.joinCameraOverrideActive()) {
            return;
        }
        if (!joinOverrideSeen.add(playerId)) {
            return; // already seen this connection
        }
        Universe universe = Universe.get();
        World world = universe == null || worldUuid == null
                ? null : universe.getWorld(worldUuid);
        if (world == null || WorldIdentity.of(world, config) != WorldIdentity.Kind.LOBBY) {
            log.accept("Haywire camera join override: first ready for " + playerId
                    + " was not in the lobby — not forcing (reconnect into match/copy?).");
            return;
        }
        boolean third = config.joinCameraThirdPerson();
        CompletableFuture.delayedExecutor(700, TimeUnit.MILLISECONDS).execute(() -> {
            if (!config.joinCameraOverrideActive()
                    || !joinOverrideSeen.contains(playerId)) {
                return; // mode changed or disconnected meanwhile
            }
            Universe u = Universe.get();
            PlayerRef current = u == null ? null
                    : u.getPlayer(java.util.UUID.fromString(playerId));
            World now = current == null ? null : u.getWorld(current.getWorldUuid());
            if (now == null || WorldIdentity.of(now, config) != WorldIdentity.Kind.LOBBY) {
                log.accept("Haywire camera join override: " + playerId
                        + " left the lobby before the settle — not forcing.");
                return;
            }
            worldBridge.applyJoinCameraView(playerId, third);
        });
    }

    // PlayerDisconnectEvent hook: forget tracked view and the
    // seen entry, so the next join is forced + calibrated
    // fresh instead of trusting stale parity.
    public void onPlayerDisconnect(String playerId) {
        joinOverrideSeen.remove(playerId);
        worldBridge.forgetCameraView(playerId);
        log.accept("Haywire camera watch: " + playerId
                + " disconnected — tracked view forgotten.");
    }

    // /haywireinstance return — unmorph + first person, Haywire
    // lobby return teleport, then remove the copy once empty.
    // Also the way back from the template EDIT world (no copy to
    // remove there; the template must never be safe-removed).
    public void returnToLobby(PlayerRef playerRef, World world) {
        String playerId = playerRef.getUuid().toString();
        World copy;
        synchronized (this) {
            copy = spikeWorld;
        }
        InstanceWorldConfig instance = InstanceWorldConfig.get(world.getWorldConfig());
        boolean inEdit = instance != null && instance.isEditMode();
        boolean lobbyLock;
        synchronized (this) { lobbyLock = lobbyLockActive; }
        if (lobbyLock && copy == null) {
            synchronized (this) {
                lobbyLockActive = false;
                spikeBusy = false;
                spikePlayerId = null;
            }
            worldBridge.spikeUnlockCamera(playerId);
            log.accept("Haywire spike: camera lobbylock — unlocked via return for "
                    + playerRef.getUsername() + ".");
            chat(playerRef, "Haywire spike: lobbylock unlocked (Custom reset — check your view).");
            return;
        }
        if (copy == null && !inEdit) {
            chat(playerRef, "Haywire: no spike copy is live and you are not in a template edit world — nothing to return from.");
            return;
        }
        if (config.lobbyReturnSpawnPosition() == null) {
            chat(playerRef, "Haywire: lobby return point is not set, so I will not teleport you "
                    + "(never to 0, 0, 0). An operator in the lobby can /haywirelobby set first.");
            return;
        }
        // Unmorph first, return teleport 500ms later — same
        // order as match end. Camera hand-back follows the
        // mode captured at start: Modes A/B release the
        // overlay with vanilla's Custom reset (queued view
        // should restore); proven mode explicit first person.
        // Returning from the EDIT world always first person
        // (no camera sequence happened there).
        InstanceCameraMode mode;
        synchronized (this) {
            mode = spikeCameraMode;
        }
        boolean restoreCustom = copy != null && mode.usesCustomReset();
        // Reset-order spike: these variants unmorph with NO
        // camera packet, teleport, and only then (except
        // NORESET) send one packet after landing — testing
        // whether Camera Preference (On Spawn) reapplies on
        // joining the lobby world when nothing suppresses it.
        boolean skipPreCamera = copy != null && mode.returnSkipsPreTeleportCamera();
        synchronized (this) { readyPending = false; }
        if (copy != null && mode == InstanceCameraMode.GAMEMODE) {
            // Engine exit removes morph effect + camera lock.
            worldBridge.spikeExitGameMode(playerId);
        }
        if (skipPreCamera) {
            worldBridge.spikeUnmorphNoCamera(playerId);
        } else {
            worldBridge.spikeUnmorph(playerId, restoreCustom);
        }
        CameraViewTracker.View captured;
        synchronized (this) {
            captured = spikeCapturedView;
        }
        boolean vtrackRestore = copy != null && mode.usesVtrackRestore();
        CompletableFuture.delayedExecutor(500, TimeUnit.MILLISECONDS).execute(() -> {
            worldBridge.spikeReturnToLobby(playerId);
            if (skipPreCamera && !vtrackRestore && mode != InstanceCameraMode.RETURNPREF_NORESET) {
                // One packet AFTER landing (700ms settle, same
                // as vtrack restore): which packet, if any,
                // lets the spawn preference win is the test.
                String variant = switch (mode) {
                    case RETURNPREF_UNLOCKAFTER -> "third";
                    case RETURNPREF_FIRSTAFTER -> "first";
                    default -> "custom";
                };
                CompletableFuture.delayedExecutor(700, TimeUnit.MILLISECONDS).execute(
                        () -> worldBridge.spikeReturnCamera(playerId, variant));
            }
            if (vtrackRestore) {
                // Let the return teleport land, then explicitly
                // restore the tracked pre-start view. Unknown
                // parity restores first person (the safe default).
                CompletableFuture.delayedExecutor(700, TimeUnit.MILLISECONDS).execute(
                        () -> worldBridge.spikeRestoreView(playerId,
                                captured == CameraViewTracker.View.THIRD));
            }
            if (copy != null) {
                // Give the transfer time to land, then verify the
                // copy is empty before marking it for removal.
                // safeRemoveInstance is remove-when-empty, but we
                // still check: never remove a populated copy.
                CompletableFuture.delayedExecutor(2000, TimeUnit.MILLISECONDS).execute(
                        () -> cleanupCopyWhenEmpty(copy, 0));
            } else {
                synchronized (this) {
                    spikeBusy = false;
                    spikePlayerId = null;
                }
            }
        });
        chat(playerRef, "Haywire spike: returning you to the lobby ("
                + (vtrackRestore ? "camera " + mode.configValue()
                        + " — restoring tracked view: "
                        + captured.description() + ", check it"
                        : skipPreCamera ? "camera mode " + mode.configValue()
                        + " — NO camera packet before teleport"
                        + (mode == InstanceCameraMode.RETURNPREF_NORESET
                                ? " and none after: record landing view, V works?, "
                                        + "release with /haywireinstance cameraunlock if stuck locked"
                                : ", one packet after landing: record landing view, V works?")
                        : restoreCustom ? "camera mode " + mode.configValue()
                                + " — record landing view (expect third), V works?"
                        : "first person") + ")"
                + (copy == null ? "." : " and removing the copy once it is empty."));
    }

    private void cleanupCopyWhenEmpty(World copy, int attempt) {
        int players = copy.getPlayerCount();
        if (players > 0 && attempt < 10) {
            log.accept("Haywire spike: copy '" + copy.getName() + "' still has " + players
                    + " player(s) — waiting before removal (attempt " + (attempt + 1) + ").");
            CompletableFuture.delayedExecutor(2000, TimeUnit.MILLISECONDS).execute(
                    () -> cleanupCopyWhenEmpty(copy, attempt + 1));
            return;
        }
        if (players > 0) {
            log.accept("Haywire spike: copy '" + copy.getName() + "' still populated after waiting — "
                    + "NOT removing it. It stays live; /haywireinstance status shows it.");
            synchronized (this) {
                spikeBusy = false;
            }
            return;
        }
        cleanupCopy(copy);
    }

    private void cleanupCopy(World copy) {
        synchronized (this) {
            if (spikeWorld == copy) {
                spikeWorld = null;
            }
            spikeBusy = false;
            spikePlayerId = null;
        }
        InstancesPlugin.safeRemoveInstance(copy);
        log.accept("Haywire spike: copy '" + copy.getName()
                + "' verified empty and marked for removal (safeRemoveInstance). "
                + "Template '" + templateName() + "' untouched. Start again to prove the next copy is fresh.");
    }

    private synchronized boolean stillSpike(String playerId, World copy) {
        return spikeBusy && spikeWorld == copy && playerId.equals(spikePlayerId);
    }

    private void failStart(PlayerRef playerRef, String playerId, String reason) {
        synchronized (this) {
            spikeBusy = false;
            spikePlayerId = null;
            lobbyLockActive = false;
            readyPending = false;
        }
        // If a prime/camera already landed, hand it back the
        // same way this run's mode would have. Before any
        // camera packet the tracker is empty and this no-ops,
        // so a queued view is never overwritten on failure.
        InstanceCameraMode mode;
        synchronized (this) {
            mode = spikeCameraMode;
        }
        if (mode == InstanceCameraMode.GAMEMODE) {
            worldBridge.spikeExitGameMode(playerId);
        }
        worldBridge.spikeUnmorph(playerId, mode.usesCustomReset());
        if (mode.usesVtrackRestore()) {
            // Failure after lock must still hand back the
            // tracked queued view, not explicit first.
            CameraViewTracker.View captured;
            synchronized (this) { captured = spikeCapturedView; }
            CompletableFuture.delayedExecutor(700, TimeUnit.MILLISECONDS).execute(
                    () -> worldBridge.spikeRestoreView(playerId,
                            captured == CameraViewTracker.View.THIRD));
        }
        log.accept("Haywire spike: start refused/failed for " + playerRef.getUsername() + " — " + reason);
        chat(playerRef, "Haywire spike: " + reason);
    }

    // Flat grass generator for a brand-new farm instance:
    // dirt layers 76-79, grass 79-80 (surface Y=80, stand
    // Y=81). Same layers as the instance.bson Flat JSON in
    // docs/SETUP.md.
    static com.hypixel.hytale.server.core.universe.world.worldgen.provider.FlatWorldGenProvider
            flatGrassProvider() {
        return new com.hypixel.hytale.server.core.universe.world.worldgen.provider.FlatWorldGenProvider(
                com.hypixel.hytale.server.core.universe.world.worldgen.provider.FlatWorldGenProvider.DEFAULT_TINT,
                new com.hypixel.hytale.server.core.universe.world.worldgen.provider.FlatWorldGenProvider.Layer[]{
                        new com.hypixel.hytale.server.core.universe.world.worldgen.provider.FlatWorldGenProvider.Layer(
                                76, 79, null, "Soil_Dirt"),
                        new com.hypixel.hytale.server.core.universe.world.worldgen.provider.FlatWorldGenProvider.Layer(
                                79, 80, null, "Soil_Grass")});
    }

    // Does the template already contain saved chunks? If yes
    // its world is real (built or swapped in) and Haywire must
    // never override its generator. Best-effort file check:
    // a db/ or chunks/ folder with anything in it.
    static boolean templateHasSavedChunks(String template) {
        try {
            Path asset = InstancesPlugin.getInstanceAssetPath(template);
            if (asset == null) {
                return true; // unknown — never override blind
            }
            for (String sub : new String[]{"db", "chunks"}) {
                Path dir = asset.resolve(sub);
                if (Files.isDirectory(dir)) {
                    try (var stream = Files.list(dir)) {
                        if (stream.findAny().isPresent()) {
                            return true;
                        }
                    }
                }
            }
            return false;
        } catch (RuntimeException | java.io.IOException error) {
            return true; // unknown — never override blind
        }
    }

    // Template WorldGen type from its instance.bson, for
    // status. Plain-text read of a JSON-shaped file; "unknown"
    // when unreadable. Never throws into chat.
    static String templateWorldGen(String template) {
        try {
            Path asset = InstancesPlugin.getInstanceAssetPath(template);
            if (asset == null) {
                return "unknown";
            }
            Path bson = asset.resolve(InstancesPlugin.CONFIG_FILENAME);
            if (!Files.isRegularFile(bson)) {
                return "unknown (no instance.bson)";
            }
            String text = Files.readString(bson);
            java.util.regex.Matcher type = java.util.regex.Pattern
                    .compile("\"WorldGen\"\s*:\s*\\{[^}]*\"Type\"\s*:\s*\"([^\"]+)\"")
                    .matcher(text);
            if (!type.find()) {
                return "unknown";
            }
            java.util.regex.Matcher cfg = java.util.regex.Pattern
                    .compile("\"WorldGen\"\s*:\s*\\{[^}]*\"Config\"\s*:\s*\"([^\"]+)\"")
                    .matcher(text);
            return type.group(1) + (cfg.find() ? " (Config: " + cfg.group(1) + ")" : "");
        } catch (RuntimeException | java.io.IOException error) {
            return "unknown";
        }
    }

    // Clean, human spawn-failure message — never a raw stack
    // trace in chat (the log keeps the detail).
    private String cleanSpawnFailure(String template, Throwable error) {
        Throwable cause = error;
        while (cause != null && cause.getCause() != null
                && cause instanceof java.util.concurrent.CompletionException) {
            cause = cause.getCause();
        }
        String detail = cause == null ? "unknown error" : String.valueOf(cause.getMessage());
        log.accept("Haywire spike: spawning copy of '" + template + "' failed: " + error);
        if (detail != null && (detail.contains("LOCK") || detail.contains("being used by another process"))) {
            return "the template database is locked — the template edit world is probably "
                    + "still loaded. Restart the server, do not enter edit, then start again.";
        }
        return "spawning the copy failed (" + detail + "). Nobody was teleported; "
                + "see the server log lines starting 'Haywire spike:'.";
    }

    // Best-effort cleanup of a half-copied instance world
    // after a failed spawn: any empty live copy of this
    // template that is not our tracked spike copy gets marked
    // for removal, so it cannot wedge the next boot.
    private void cleanupPartialCopies(String template) {
        try {
            Universe universe = Universe.get();
            if (universe == null) {
                return;
            }
            for (World candidate : universe.getWorlds().values()) {
                InstanceWorldConfig instance =
                        InstanceWorldConfig.get(candidate.getWorldConfig());
                if (instance != null && !instance.isEditMode()
                        && template.equals(instance.getInstanceName())
                        && candidate.getPlayerCount() == 0
                        && candidate != spikeWorld) {
                    InstancesPlugin.safeRemoveInstance(candidate);
                    log.accept("Haywire spike: marked partial copy '" + candidate.getName()
                            + "' for removal after failed spawn.");
                }
            }
        } catch (RuntimeException error) {
            log.accept("Haywire spike: partial-copy cleanup failed: " + error);
        }
    }

    // Shutdown: never leave a spike copy marked live in our
    // records. Players are unmorphed/camera-reset by the normal
    // shutdown path; an empty copy is marked for removal, a
    // populated one is left for the engine's own removal rules
    // (never yank a world from under a player on shutdown).
    public synchronized void shutdown() {
        if (spikeWorld != null && spikeWorld.getPlayerCount() == 0) {
            InstancesPlugin.safeRemoveInstance(spikeWorld);
            log.accept("Haywire spike: empty copy '" + spikeWorld.getName() + "' marked for removal on shutdown.");
        }
        spikeWorld = null;
        spikeBusy = false;
        spikePlayerId = null;
    }
}
