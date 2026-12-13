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
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;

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
        chat(playerRef, "Haywire instance spike (Slice 0):");
        chat(playerRef, "  template: " + (template.isEmpty() ? "(blank — set FarmTemplateName in config.json)" : "'" + template + "'")
                + (template.isEmpty() ? "" : InstancesPlugin.doesInstanceAssetExist(template)
                        ? " — asset exists on this server" : " — NOT FOUND (create it: /instances edit new " + template + ")"));
        org.joml.Vector3d arrival = config.instanceArrivalPosition();
        chat(playerRef, "  arrival: " + (arrival == null
                ? "NOT SET (stand in the template edit world, /haywireinstance setarrival)"
                : "(" + arrival.x() + ", " + arrival.y() + ", " + arrival.z() + ")"));
        chat(playerRef, "  lobby return: " + (config.lobbyReturnSpawnPosition() == null
                ? "NOT SET (/haywirelobby set in the lobby, not on a pad)" : "set"));
        chat(playerRef, "  you are in world '" + world.getName() + "'" + describeWorld(world));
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

    // /haywireinstance edit — load the template in edit mode and
    // send the operator there to build. This is the ONLY way
    // setup should touch the template; a live copy must never be
    // edited as if it were the template.
    public void edit(PlayerRef playerRef, World world) {
        String template = templateName();
        if (template.isEmpty()) {
            chat(playerRef, "Haywire: FarmTemplateName is blank in config.json — set it (default HaywireFarm) and restart.");
            return;
        }
        if (!InstancesPlugin.doesInstanceAssetExist(template)) {
            chat(playerRef, "Haywire: template '" + template + "' does not exist yet. Create it first with the built-in command:");
            chat(playerRef, "  /instances edit new " + template);
            chat(playerRef, "then run /haywireinstance edit again to go build in it.");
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
        InstanceWorldConfig instance = InstanceWorldConfig.get(world.getWorldConfig());
        // Edit worlds have no instanceName; the world name is
        // "instance-edit-" + safeName(template) (JAR-verified).
        String editWorldName = "instance-edit-" + InstancesPlugin.safeName(templateName());
        if (instance == null || !instance.isEditMode()
                || !editWorldName.equals(world.getName())) {
            chat(playerRef, "Haywire: setarrival only works in the '" + templateName()
                    + "' template EDIT world. You are in '" + world.getName() + "'" + describeWorld(world)
                    + ". Go there with /haywireinstance edit first.");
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
        World lobbyWorld = WorldBridge.resolveLobbyWorld(config, log);
        if (lobbyWorld == null || !lobbyWorld.getName().equals(world.getName())) {
            failStart(playerRef, playerId, "start from the lobby world. You are in '" + world.getName()
                    + "'" + describeWorld(world) + ".");
            return;
        }
        if (template.isEmpty() || !InstancesPlugin.doesInstanceAssetExist(template)) {
            failStart(playerRef, playerId, "template '" + template + "' not found. Create it with "
                    + "/instances edit new " + template + ", build in it via /haywireinstance edit, then retry.");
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
        chat(playerRef, "Haywire spike: spawning a fresh copy of template '" + template + "'…");
        log.accept("Haywire spike: spawning fresh copy of template '" + template + "' for "
                + playerRef.getUsername() + " (no instance key — fresh copy every time).");
        // Return point handed to the engine is OUR lobby return
        // point, never the pad the operator is standing near —
        // and Haywire still owns the actual return teleport.
        Transform engineReturn = new Transform(returnPoint.x(), returnPoint.y(), returnPoint.z());
        CompletableFuture<World> spawned;
        try {
            spawned = plugin.spawnInstance(template, null, lobbyWorld, engineReturn,
                    cfg -> InstanceWorldConfig.ensureAndGet(cfg).setRemovalConditions(
                            com.hypixel.hytale.builtin.instances.removal.WorldEmptyCondition.REMOVE_WHEN_EMPTY));
        } catch (RuntimeException error) {
            failStart(playerRef, playerId, "spawnInstance threw: " + error);
            return;
        }
        spawned.whenComplete((copy, error) -> {
            if (error != null || copy == null) {
                failStart(playerRef, playerId, "spawning the copy failed: " + error);
                return;
            }
            synchronized (this) {
                spikeWorld = copy;
            }
            log.accept("Haywire spike: copy ready — world '" + copy.getName() + "'"
                    + describeWorld(copy) + ". Priming camera (unlocked) in the lobby.");
            chat(playerRef, "Haywire spike: copy ready ('" + copy.getName()
                    + "'). Priming third person, transferring in 1 second…");
            // Proven order: unlocked prime in the lobby, 1s
            // settle, transfer, morph + lock 500ms after that.
            worldBridge.spikePrimeCamera(playerRef, playerId);
            CompletableFuture.delayedExecutor(1000, TimeUnit.MILLISECONDS).execute(() -> {
                if (!stillSpike(playerId, copy)) {
                    return;
                }
                transferIn(playerRef, playerId, copy, arrival);
                CompletableFuture.delayedExecutor(500, TimeUnit.MILLISECONDS).execute(() -> {
                    if (!stillSpike(playerId, copy)) {
                        return;
                    }
                    worldBridge.spikeMorph(playerId);
                    chat(playerRef, "Haywire spike: you are a chicken in a fresh copy. Check block "
                            + "outlines/break/place FAR from arrival in all directions, then "
                            + "/haywireinstance return. Break a block too — the next start must be fresh.");
                });
            });
        });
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
        if (copy == null && !inEdit) {
            chat(playerRef, "Haywire: no spike copy is live and you are not in a template edit world — nothing to return from.");
            return;
        }
        if (config.lobbyReturnSpawnPosition() == null) {
            chat(playerRef, "Haywire: lobby return point is not set, so I will not teleport you "
                    + "(never to 0, 0, 0). An operator in the lobby can /haywirelobby set first.");
            return;
        }
        // Unmorph first (resets camera to first person), return
        // teleport 500ms later — same order as match end.
        worldBridge.spikeUnmorph(playerId);
        CompletableFuture.delayedExecutor(500, TimeUnit.MILLISECONDS).execute(() -> {
            worldBridge.spikeReturnToLobby(playerId);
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
        chat(playerRef, "Haywire spike: returning you to the lobby (first person)"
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
        }
        // If the prime already landed, hand the camera back.
        worldBridge.spikeUnmorph(playerId);
        log.accept("Haywire spike: start refused/failed for " + playerRef.getUsername() + " — " + reason);
        chat(playerRef, "Haywire spike: " + reason);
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
