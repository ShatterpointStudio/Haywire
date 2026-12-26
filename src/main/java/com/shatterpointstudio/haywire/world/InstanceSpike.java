package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.builtin.instances.InstancesPlugin;
import com.hypixel.hytale.builtin.instances.config.InstanceWorldConfig;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.Message;
import com.shatterpointstudio.haywire.chat.HaywireChat;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.config.GameConfig;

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

    // Concurrent matches: the spike/setup gate is "no active
    // match sessions" in the registry, and status lists every
    // live match. worldBridge is the LOBBY bridge (spike morph/
    // camera/return hooks) — spike players are never in a match.
    private final MatchRegistry registry;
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

    public InstanceSpike(MatchRegistry registry, GameConfig config,
                         WorldBridge worldBridge, Consumer<String> log) {
        this.registry = registry;
        this.config = config;
        this.worldBridge = worldBridge;
        this.log = log;
    }

    // A spike copy is live or being spawned. The registry holds
    // the next match countdown while this is true, so a spike
    // and a match launch never spawn template copies together.
    public synchronized boolean isActive() {
        return spikeBusy || spikeWorld != null;
    }

    public synchronized World spikeWorldForProtection() {
        return spikeWorld;
    }

    private void chat(PlayerRef playerRef, String text) {
        if (playerRef != null) {
            playerRef.sendMessage(HaywireChat.message(text));
        }
    }

    private String templateName() {
        return config.farmTemplateName == null ? "" : config.farmTemplateName.trim();
    }

    // /haywireinstance status — where things stand, in chat.
    public synchronized void status(PlayerRef playerRef, World world) {
        String template = templateName();
        chat(playerRef, "Haywire farm instance (matches run in a fresh template copy; legacy deleted):");
        chat(playerRef, "  template: " + (template.isEmpty() ? "(blank — set FarmTemplateName in instance.json)" : "'" + template + "'")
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
        chat(playerRef, "  camera: final sequence (transfer, morph, unlocked third, settle, lock); "
                + "lobby return view " + config.lobbyReturnCameraViewName()
                + " person (LobbyReturnCameraView in camera.json)");
        chat(playerRef, "  template layout: animal spawn " + (config.templateAnimalSpawnSet ? "set" : "NOT SET")
                + ", farmer spawn " + (config.templateFarmerSpawnSet ? "set" : "NOT SET")
                + ", task stations " + config.definedTemplateTaskStationCount() + "/6"
                + ", pen " + (config.templatePenSet ? "set" : "NOT SET"));
        chat(playerRef, "  spike copy: " + (spikeWorld == null ? "none live"
                : "'" + spikeWorld.getName() + "' (" + spikeWorld.getPlayerCount() + " player(s) inside)"));
        for (String line : registry.statusLines()) {
            chat(playerRef, line);
        }
        chat(playerRef, "  lobby world '" + config.lobbyWorldName() + "'");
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

    // /haywireinstance edit — load the template in edit mode and
    // send the operator there to build. This is the ONLY way
    // setup should touch the template; a live copy must never be
    // edited as if it were the template.
    public void edit(PlayerRef playerRef, World world) {
        String setupRefusal = registry.setupRefusal();
        if (setupRefusal != null) {
            chat(playerRef, setupRefusal);
            return;
        }
        String refusal = WorldIdentity.requireLobby(world, config, "Going to the template editor");
        if (refusal != null) {
            chat(playerRef, refusal + " Return first with /haywireinstance return.");
            return;
        }
        String template = templateName();
        if (template.isEmpty()) {
            chat(playerRef, "Haywire: FarmTemplateName is blank in instance.json — set it (default HaywireFarm) and restart.");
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
            if (!world.isAlive()) return;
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
        String setupRefusal = registry.setupRefusal();
        if (setupRefusal != null) {
            chat(playerRef, setupRefusal);
            return;
        }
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
                + ", " + position.z() + ") in template '" + templateName() + "' — saved to instance.json.");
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
        }
        try {
            startChecked(playerRef, world, playerId);
        } catch (RuntimeException error) {
            failStart(playerRef, playerId, "unexpected error: " + error);
        }
    }

    private void startChecked(PlayerRef playerRef, World world, String playerId) {
        String template = templateName();
        String setupRefusal = registry.setupRefusal();
        if (setupRefusal != null) {
            failStart(playerRef, playerId, setupRefusal
                    + " The spike only runs with no match sessions live, "
                    + "so it can never disturb a match.");
            return;
        }
        if (registry.isInMatch(playerId)) {
            failStart(playerRef, playerId, "you are in a running match — "
                    + "the spike cannot pull you out of it.");
            return;
        }
        World lobbyWorld = WorldBridge.resolveLobbyWorld(config, log);
        if (lobbyWorld == null) {
            failStart(playerRef, playerId, "lobby world '" + config.lobbyWorldName()
                    + "' was not found — check LobbyPadWorld in instance.json.");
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
                        InstanceWorldConfig instanceCfg = InstanceWorldConfig.ensureAndGet(cfg);
                        // NO removal conditions while the session is live:
                        // WorldEmptyCondition removes the world the instant
                        // the last player leaves (its timeout only covers
                        // waiting for the FIRST player), which killed the
                        // farm copy on disconnect and made reconnect
                        // impossible (live 2026-12-15). Default is no
                        // conditions; safeRemoveInstance at match end sets
                        // REMOVE_WHEN_EMPTY then, when removal is wanted.
                        instanceCfg.setRemovalConditions();
                        // Crash orphan cleanup: delete copy folder on
                        // remove / next universe start (RemovalSystem
                        // sets these at removal anyway; early only
                        // affects a server dying mid-match).
                        cfg.setDeleteOnRemove(true);
                        cfg.setDeleteOnUniverseStart(true);
                        // Live copy, not the editor: ticking on,
                        // NPCs unfrozen (see WorldBridge match
                        // spawn — frozen flags must not ride in).
                        log.accept("Haywire spike: copy config inherited ticking=" + cfg.isTicking()
                                + " allNPCFrozen=" + cfg.isAllNPCFrozen()
                                + " editMode=" + instanceCfg.isEditMode()
                                + " — forcing ticking/unfrozen.");
                        instanceCfg.setEditMode(false);
                        cfg.setTicking(true);
                        cfg.setBlockTicking(true);
                        cfg.setIsAllNPCFrozen(false);
                        cfg.setSpawningNPC(true);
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
            log.accept("Haywire spike: copy ready — world '" + copy.getName() + "'"
                    + describeWorld(copy) + ". Final camera sequence.");
            chat(playerRef, "Haywire spike: copy ready ('" + copy.getName()
                    + "'). Transferring in your current view, morphing, unlocked third, then lock…");
            transferIn(playerRef, playerId, copy, arrival);
            delayed(500, playerId, copy, () -> {
                worldBridge.spikeMorph(playerId);
                delayed(500, playerId, copy, () -> {
                    worldBridge.spikeLockCamera(playerId);
                    chatChicken(playerRef);
                });
            });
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
        if (!from.isAlive()) { cleanupCopy(copy); return; }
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

    // /haywireinstance return — unmorph + first person, Haywire
    // lobby return teleport, then remove the copy once empty.
    // Also the way back from the template EDIT world (no copy to
    // remove there; the template must never be safe-removed).
    public void returnToLobby(PlayerRef playerRef, World world) {
        String playerId = playerRef.getUuid().toString();
        World copy;
        synchronized (this) { copy = spikeWorld; }
        InstanceWorldConfig instance = InstanceWorldConfig.get(world.getWorldConfig());
        boolean inEdit = instance != null && instance.isEditMode();
        boolean inLiveCopy = instance != null && !instance.isEditMode()
                && instance.getInstanceName() != null;
        if (copy == null && !inEdit && !inLiveCopy) {
            chat(playerRef, "Haywire: you are not in a farm copy or template edit world — nothing to return from.");
            return;
        }
        if (copy == null && inLiveCopy
                && (registry.isInMatch(playerId) || registry.isProtectedWorld(world))) {
            chat(playerRef, "Haywire: a match is running in this farm copy — "
                    + "/haywireinstance return will not pull you out mid-match. "
                    + "Disconnect/reconnect rejoins; match end returns everyone.");
            return;
        }
        if (config.lobbyReturnSpawnPosition() == null) {
            chat(playerRef, "Haywire: lobby return point is not set, so I will not teleport you "
                    + "(never to 0, 0, 0). An operator in the lobby can /haywirelobby set first.");
            return;
        }
        worldBridge.spikeUnmorph(playerId);
        CompletableFuture.delayedExecutor(500, TimeUnit.MILLISECONDS).execute(() -> {
            worldBridge.spikeReturnToLobby(playerId);
            CompletableFuture.delayedExecutor(700, TimeUnit.MILLISECONDS).execute(
                    () -> worldBridge.spikeApplyReturnCamera(playerId));
            if (copy != null) {
                CompletableFuture.delayedExecutor(2000, TimeUnit.MILLISECONDS).execute(
                        () -> cleanupCopyWhenEmpty(copy, 0));
            } else {
                synchronized (this) { spikeBusy = false; spikePlayerId = null; }
            }
        });
        chat(playerRef, "Haywire spike: returning you to the lobby in "
                + config.lobbyReturnCameraViewName() + " person (unlocked, V works)"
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
        synchronized (this) { spikeBusy = false; spikePlayerId = null; }
        worldBridge.spikeUnmorph(playerId);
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
                        && candidate != spikeWorld
                        && !registry.isProtectedWorld(candidate)) {
                    // Scoped: never remove a concurrent match's
                    // live (momentarily empty) farm copy.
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
