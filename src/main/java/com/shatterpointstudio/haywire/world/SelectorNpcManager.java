package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.AnimalType;
import it.unimi.dsi.fastutil.Pair;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

// SelectorNpcManager — the lobby animal-picker animals.
// ======================================================
// BEGINNER NOTE — what is this file?
// Five animals stand in the lobby (one per type) at spots Alayna
// sets with /haywire animal set --animal=pig. F or right-click
// one and that animal becomes your pick for the next match
// (WorldBridge.selectorUse / the F-press aim fallback). They are
// real NPCs with Haywire_Selector_<Animal> roles: Idle state,
// BodyMotion Nothing, so they stand still and never wander, and
// Invulnerable so clicks cannot hurt or shove them.
//
// LIFECYCLE — ensure() runs from the lobby pad poll (once a
// second): every set spot should hold exactly one selector body.
//   - Spot set, no body -> spawn one.
//   - Spot moved (setup command) -> remove the old body, spawn
//     at the new spot (respawn() forces this immediately too).
//   - Body missing/dead (section reload, manual kill) ->
//     respawn at the spot.
//   - Duplicates: NPC bodies can persist in the lobby world save
//     across a restart (NPCComponent has a save codec — the same
//     limit dummy bodies have). The first ensure() after boot
//     scans the lobby world for selector-role NPCs Haywire does
//     not track and removes them, so a restart can never leave
//     two pigs standing on the pig spot. The scan runs once per
//     world, not every second.
//   - Shutdown removes every tracked body (queued on the world
//     thread; the boot scan is the backstop if the world stops
//     first).
public final class SelectorNpcManager {

    private record Body(Ref<EntityStore> ref, World world, UUID uuid,
                        double x, double y, double z) {
    }

    private final GameConfig config;
    private final Consumer<String> log;
    private final Map<String, Body> bodies = new HashMap<>();
    private final Set<String> scannedWorlds = new HashSet<>();
    private final Set<String> warnedSpawnFailure = new HashSet<>();

    public SelectorNpcManager(GameConfig config, Consumer<String> log) {
        this.config = config;
        this.log = log;
    }

    // Which animal type is this entity UUID, or null when it is
    // not a tracked selector body. The UseEntity click path asks
    // this; the F-press fallback uses positions instead.
    public synchronized String typeOfBody(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        for (Map.Entry<String, Body> entry : bodies.entrySet()) {
            if (uuid.equals(entry.getValue().uuid())) {
                return entry.getKey();
            }
        }
        return null;
    }

    public synchronized int bodyCount() {
        return bodies.size();
    }

    // Make the lobby match the saved selector spots. Called once
    // a second from WorldBridge.pollPads (lobby bridge only).
    public void ensure() {
        World lobby = WorldBridge.resolveLobbyWorld(config, log);
        if (lobby == null || !lobby.isAlive()) {
            return;
        }
        boolean firstScan;
        synchronized (this) {
            firstScan = scannedWorlds.add(lobby.getName());
        }
        if (firstScan) {
            removeUntrackedSelectors(lobby);
        }
        for (AnimalType type : AnimalType.ALL) {
            GameConfig.SelectorSpot spot = config.selectorSpot(type.id());
            Body body;
            synchronized (this) {
                body = bodies.get(type.id());
            }
            if (spot == null) {
                if (body != null) {
                    remove(type.id());
                }
                continue;
            }
            boolean wrongPlace = body != null
                    && (body.world() != lobby
                            || Math.abs(body.x() - spot.x) > 0.01
                            || Math.abs(body.y() - spot.y) > 0.01
                            || Math.abs(body.z() - spot.z) > 0.01);
            if (wrongPlace) {
                remove(type.id());
                body = null;
            }
            if (body == null) {
                spawn(type, lobby, spot);
            } else {
                verifyAlive(type, lobby, spot, body);
            }
        }
    }

    // Force one selector to respawn at its saved spot (setup
    // command just moved it, so the change shows immediately
    // instead of within a second).
    public void respawn(String typeId) {
        remove(typeId);
        ensure();
    }

    // Remove every selector body (shutdown).
    public void clearAll() {
        for (String typeId : new HashSet<>(bodies.keySet())) {
            remove(typeId);
        }
    }

    private void spawn(AnimalType type, World lobby, GameConfig.SelectorSpot spot) {
        safeExecute(lobby, () -> {
            synchronized (this) {
                if (bodies.containsKey(type.id())) {
                    return; // Another ensure() beat us to it.
                }
            }
            try {
                Store<EntityStore> store = lobby.getEntityStore().getStore();
                Rotation3f rotation = new Rotation3f(0.0f, (float) spot.yaw, 0.0f);
                Pair<Ref<EntityStore>, ?> spawned = NPCPlugin.get().spawnNPC(
                        store, type.selectorRoleId(), null,
                        new Vector3d(spot.x, spot.y, spot.z), rotation);
                Ref<EntityStore> ref = spawned == null ? null : spawned.first();
                if (ref == null || !ref.isValid()) {
                    warnOnce(type, "did not spawn — check the startup log for [NPC] FAIL lines");
                    return;
                }
                store.putComponent(ref, Invulnerable.getComponentType(),
                        Invulnerable.INSTANCE);
                NPCComponent npc = store.getComponent(ref, NPCComponent.getComponentType());
                if (npc != null) {
                    npc.setLeashPoint(new Vector3d(spot.x, spot.y, spot.z));
                }
                UUIDComponent uuid = store.getComponent(ref, UUIDComponent.getComponentType());
                if (uuid == null) {
                    uuid = UUIDComponent.randomUUID();
                    store.putComponent(ref, UUIDComponent.getComponentType(), uuid);
                }
                synchronized (this) {
                    bodies.put(type.id(), new Body(ref, lobby, uuid.getUuid(),
                            spot.x, spot.y, spot.z));
                }
                warnedSpawnFailure.remove(type.id());
                log.accept("Haywire: " + type.displayName()
                        + " selector standing in the lobby at ("
                        + spot.x + ", " + spot.y + ", " + spot.z
                        + ") — F or right-click it to pick the "
                        + type.displayName() + ".");
            } catch (RuntimeException error) {
                warnOnce(type, "spawn failed (" + error + ")");
            }
        });
    }

    // A tracked body whose entity vanished (reload/kill) is
    // forgotten so the next ensure() respawns it.
    private void verifyAlive(AnimalType type, World lobby,
                             GameConfig.SelectorSpot spot, Body body) {
        safeExecute(lobby, () -> {
            try {
                Ref<EntityStore> ref = body.ref();
                if (ref != null && ref.isValid()) {
                    UUIDComponent uuid = ref.getStore().getComponent(
                            ref, UUIDComponent.getComponentType());
                    if (uuid != null && body.uuid().equals(uuid.getUuid())) {
                        return; // Still standing there.
                    }
                }
                // Stale ref: re-resolve by UUID (section reload
                // gives a new Ref, same UUID — dummy bodies hit
                // exactly this live).
                Ref<EntityStore> fresh = lobby.getEntityStore()
                        .getRefFromUUID(body.uuid());
                if (fresh != null && fresh.isValid()) {
                    synchronized (this) {
                        bodies.put(type.id(), new Body(fresh, lobby,
                                body.uuid(), body.x(), body.y(), body.z()));
                    }
                    return;
                }
                synchronized (this) {
                    bodies.remove(type.id());
                }
                log.accept("Haywire: " + type.displayName()
                        + " selector body vanished — respawning at its spot.");
                spawn(type, lobby, spot);
            } catch (RuntimeException ignored) {
                // Next ensure() retries.
            }
        });
    }

    private void remove(String typeId) {
        Body body;
        synchronized (this) {
            body = bodies.remove(typeId);
        }
        if (body == null) {
            return;
        }
        safeExecute(body.world(), () -> {
            try {
                Ref<EntityStore> ref = body.ref();
                if (ref == null || !ref.isValid()) {
                    ref = body.world().getEntityStore().getRefFromUUID(body.uuid());
                }
                if (ref != null && ref.isValid()) {
                    ref.getStore().removeEntity(ref, RemoveReason.REMOVE);
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: could not remove a selector body: " + error);
            }
        });
    }

    // Boot cleanup: selector-role NPCs in the lobby that this
    // run does not track are leftovers persisted in the world
    // save. Remove them so spots never double up.
    private void removeUntrackedSelectors(World lobby) {
        safeExecute(lobby, () -> {
            try {
                Set<UUID> tracked = new HashSet<>();
                synchronized (this) {
                    bodies.values().forEach(body -> tracked.add(body.uuid()));
                }
                Store<EntityStore> store = lobby.getEntityStore().getStore();
                java.util.List<Ref<EntityStore>> leftovers = new java.util.ArrayList<>();
                store.forEachChunk(Query.and(NPCComponent.getComponentType(),
                        UUIDComponent.getComponentType()), (chunk, commandBuffer) -> {
                    for (int i = 0; i < chunk.size(); i++) {
                        NPCComponent npc = chunk.getComponent(i, NPCComponent.getComponentType());
                        UUIDComponent uuid = chunk.getComponent(i, UUIDComponent.getComponentType());
                        if (npc == null || npc.getRole() == null || uuid == null) {
                            continue;
                        }
                        String role = npc.getRole().getRoleName();
                        if (role != null && role.startsWith("Haywire_Selector_")
                                && !tracked.contains(uuid.getUuid())) {
                            leftovers.add(chunk.getReferenceTo(i));
                        }
                    }
                });
                for (Ref<EntityStore> ref : leftovers) {
                    if (ref != null && ref.isValid()) {
                        ref.getStore().removeEntity(ref, RemoveReason.REMOVE);
                    }
                }
                if (!leftovers.isEmpty()) {
                    log.accept("Haywire: removed " + leftovers.size()
                            + " leftover selector animal(s) persisted in the lobby"
                            + " world save — fresh ones spawn at the saved spots.");
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: selector leftover scan failed (" + error
                        + ") — selectors still spawn; duplicates, if any, can be"
                        + " removed in game and will not reappear after a clean stop.");
            }
        });
    }

    private void warnOnce(AnimalType type, String problem) {
        if (warnedSpawnFailure.add(type.id())) {
            log.accept("Haywire: the " + type.displayName() + " selector " + problem
                    + ". Picking still works with /haywire animal select --animal="
                    + type.id() + " until it stands.");
        }
    }

    private void safeExecute(World world, Runnable work) {
        if (world == null) {
            return;
        }
        try {
            if (world.isAlive()) {
                world.execute(work);
            }
        } catch (RuntimeException ignored) {
            // Dead world: next ensure() on a live one retries.
        }
    }
}
