package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.PropComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.RolePreference;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

// DummySpawner — gives test dummies a visible body in the world.
// ===============================================================
// BEGINNER NOTE — what is this file?
// A test dummy is just a name in the lobby queue (see LobbyManager).
// This class gives that name a body you can actually see: a
// model standing on a pad. When the match starts, the body moves
// to the farm spawn; when the match ends (or the dummy is removed),
// the body despawns. Dummies still do nothing and earn no points —
// the body is only there so a solo tester can SEE the flow
// (pad -> spawn) instead of only reading about it in the log.
//
// HOW A BODY IS BUILT (all verified against the real 0.8.0 JAR):
// Hytale's world is an ECS — an "entity component system". An
// entity is just a bag of components (small pieces of data), and
// the server's systems do things with entities that have the
// components they care about. To make a visible, non-moving dummy
// we build a Holder (an entity under construction), add these
// components, and hand it to the world's store:
//   TransformComponent — where it is (position + rotation).
//   ModelComponent     — what it looks like (the model). This is
//                        the component that makes the body visible:
//                        it holds the Model and drives the network
//                        sync to the client, and it has no save
//                        codec, so it only exists while the server
//                        is running.
//   BoundingBox        — how big it is, so the client can see it.
//   UUIDComponent      — a unique id, so the server can track it.
//   NetworkId          — a network id, so the client can see it.
//   PropComponent      — "this is a prop, not a creature": it does
//                        not move, think, or need AI.
// Every component type, constructor and method used here was
// checked with javap against Server-0.8.0.jar. Nothing is guessed.
//
// WHAT IS DELIBERATELY NOT HERE — PersistentModel (removed
// 2026-12-10, see below): the body used to carry a
// PersistentModel component too — "the model reference, so it
// survives saves". That is exactly what a TEST body must never
// do. Worlds save on a timer (World.SAVE_INTERVAL), and the
// removal of a body is queued on the world thread
// (world.execute in clearAll) — so if the server stops while a
// match is running, the queued removal may never run before the
// world saves, and a body that carries PersistentModel is written
// into the world save and comes back on the next start, with no
// entry left in this class's map to ever remove it. That is what
// Alayna saw on 2026-12-10: dummy bodies from a previous test
// were still standing in the world. A body without
// PersistentModel has no saved model reference to come back
// with — it is a live-session prop only, and it is gone when the
// server stops. (Two honest limits: the world-save trigger itself
// could not be proven from the JAR alone — the saver writes
// entities generically — so the live server is the final check
// that new bodies no longer persist; and bodies ALREADY saved
// into an old world file are not cleaned up by this change, they
// need the world restart Alayna already did for her clean test.)
//
// THE TRAINING DUMMY PROBLEM — read this before changing the model:
// Alayna asked for the body to use a Training Dummy as the model.
// In Hytale, the Training Dummy is a DECORATION BLOCK (item id
// Tinkering_Target_Dummy, crafted at the Workbench) — it is not a
// mob, and there is NO "TrainingDummy" entry in the ModelAsset list
// (checked against the asset list on hytalemodding.dev). So there
// is no model id we can spawn that IS a Training Dummy. Instead,
// the model id comes from config: DummyModelAsset (config.json).
//   - Default is "Cactee" (set 2026-12-10 at Alayna's request):
//     a real model asset id, in the Hytale models catalog and the
//     hytalemodding.dev Entities / AssetMap list. A dummy gets a
//     Cactee body at its pad, moves to the farm spawn when the
//     match starts (once that spawn has been set with
//     /haywirespawn set — until then the body stays on its pad,
//     so it is never sent to the 0, 0, 0 placeholder), and despawns
//     when the match ends or it is removed. (Live-server appearance
//     is still the final check — see GameConfig's comment on how
//     "Cactee" was verified.)
//   - Empty ("") = no body at all. Dummies stay queue-only and
//     invisible. Set DummyModelAsset to "" to go back to that.
//   - If the id does not exist, the dummy gets no body and the log
//     says so, once per id — the match still works fine.
// A future piece could place the actual Training Dummy BLOCK at a
// pad instead; that is a block-placement job, not an entity job,
// and it is not in this piece.
//
// THREADING — why world.execute() everywhere:
// Entity changes MUST happen on the world's own thread. This class
// is called from command threads (the dummy command) and from the
// tick thread, so every world change is wrapped in
// world.execute(() -> ...) — "please run this on the world thread".
// That is the same rule as the teleport code in WorldBridge.
public final class DummySpawner {

    // One visible body: which world it lives in, which entity it
    // is, and which role it stands for (so it can be moved to the
    // right farm spawn when the match starts).
    private record Body(Ref<EntityStore> ref, World world, RolePreference role) {
    }

    private final GameConfig config;
    private final Consumer<String> log;

    // dummy id -> its body, for every dummy that currently has one.
    private final Map<String, Body> bodies = new HashMap<>();

    // Model asset ids we already warned about, so a bad id logs
    // once instead of once per dummy.
    private final Set<String> warnedBadAssets = new HashSet<>();
    private boolean warnedNoModel = false;

    public DummySpawner(GameConfig config, Consumer<String> log) {
        this.config = config;
        this.log = log;
    }

    // How many dummies currently have a visible body. Used by the
    // log and by tests on the live server — not by game logic.
    public int bodyCount() {
        return bodies.size();
    }

    // Give a dummy a body at its role's pad, in the lobby world.
    // Called when a dummy is added (HaywireDummyCommand). If bodies
    // are disabled (no model configured) or the model id is bad,
    // this logs once and does nothing — the dummy still queues.
    public void spawnDummy(String dummyId, RolePreference preference) {
        if (dummyId == null || bodies.containsKey(dummyId)) {
            return;
        }
        World lobbyWorld = WorldBridge.resolveLobbyWorld(config, log);
        if (lobbyWorld == null) {
            return;
        }
        double x = preference == RolePreference.FARMER ? config.lobbyFarmerPadX : config.lobbyAnimalPadX;
        double y = preference == RolePreference.FARMER ? config.lobbyFarmerPadY : config.lobbyAnimalPadY;
        double z = preference == RolePreference.FARMER ? config.lobbyFarmerPadZ : config.lobbyAnimalPadZ;
        lobbyWorld.execute(() -> spawnNow(dummyId, preference, lobbyWorld, new Vector3d(x, y, z)));
    }

    // The actual spawn, on the world thread. Separated out so the
    // world.execute() wrapper above stays readable.
    private void spawnNow(String dummyId, RolePreference preference, World world, Vector3d position) {
        if (bodies.containsKey(dummyId)) {
            return;
        }
        String assetId = config.dummyModelAsset == null ? "" : config.dummyModelAsset.trim();
        if (assetId.isEmpty()) {
            if (!warnedNoModel) {
                warnedNoModel = true;
                log.accept("Haywire: test dummy " + dummyId + " has no visible body — DummyModelAsset is empty "
                        + "in config.json. Set it to a real model asset id (for example \"Cactee\") to give "
                        + "dummies a body. (The Training Dummy is a decoration block, not a model — see "
                        + "docs/TESTING.md.)");
            }
            return;
        }
        ModelAsset asset = ModelAsset.getAssetMap().getAsset(assetId);
        if (asset == null) {
            if (warnedBadAssets.add(assetId)) {
                log.accept("Haywire: test dummy " + dummyId + " has no visible body — model asset '" + assetId
                        + "' does not exist. Check DummyModelAsset in config.json (for example \"Cactee\").");
            }
            return;
        }
        try {
            Model model = Model.createScaledModel(asset, 1.0f);
            EntityStore entityStore = world.getEntityStore();
            Store<EntityStore> store = entityStore.getStore();
            Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
            holder.addComponent(TransformComponent.getComponentType(),
                    new TransformComponent(position, new Rotation3f()));
            holder.addComponent(ModelComponent.getComponentType(), new ModelComponent(model));
            holder.addComponent(BoundingBox.getComponentType(), new BoundingBox(model.getBoundingBox()));
            holder.addComponent(UUIDComponent.getComponentType(), UUIDComponent.randomUUID());
            holder.addComponent(NetworkId.getComponentType(), new NetworkId(entityStore.takeNextNetworkId()));
            holder.addComponent(PropComponent.getComponentType(), PropComponent.get());
            Ref<EntityStore> ref = store.addEntity(holder, AddReason.SPAWN);
            bodies.put(dummyId, new Body(ref, world, preference));
            log.accept("Haywire: test dummy " + dummyId + " now has a visible body (" + assetId
                    + ") at the " + (preference == RolePreference.FARMER ? "farmer" : "animal") + " pad.");
        } catch (RuntimeException error) {
            // A body is a test aid, never a reason to break the
            // lobby: log it and carry on without a body.
            log.accept("Haywire: could not spawn a body for test dummy " + dummyId + ": " + error);
        }
    }

    // Remove one dummy's body, if it has one. Called when a dummy
    // is removed (HaywireDummyCommand).
    public void removeDummy(String dummyId) {
        Body body = bodies.remove(dummyId);
        if (body == null) {
            return;
        }
        body.world().execute(() -> removeNow(body));
    }

    // Remove every dummy body. Called when the match ends
    // (WorldBridge.onMatchEnded) and on shutdown, so no test body
    // can ever survive into the next match or a real game.
    // NOTE — the removals are QUEUED on the world thread (see
    // removeNow), not done here: this method only asks for them,
    // and the log line below says so. On a normal match end the
    // world thread is alive and runs them straight away (the live
    // test on 2026-12-10 confirmed 8 bodies removed at match end).
    // On shutdown the world may stop before the queued removals
    // run — that is why bodies must not carry PersistentModel (see
    // the note at the top of this file): without it, a body that
    // is still standing when the world saves has no saved model
    // reference to come back with on the next start.
    public void clearAll() {
        if (bodies.isEmpty()) {
            return;
        }
        Map<String, Body> copy = new HashMap<>(bodies);
        bodies.clear();
        for (Body body : copy.values()) {
            body.world().execute(() -> removeNow(body));
        }
        log.accept("Haywire: removed " + copy.size() + " test dummy bod(ies).");
    }

    // The actual removal, on the world thread.
    private void removeNow(Body body) {
        try {
            Ref<EntityStore> ref = body.ref();
            if (ref != null && ref.isValid()) {
                ref.getStore().removeEntity(ref, RemoveReason.REMOVE);
            }
        } catch (RuntimeException error) {
            log.accept("Haywire: could not remove a test dummy body: " + error);
        }
    }

    // Where this role's dummy bodies should move to when the match
    // starts — the farm spawn for that role — or null if that spawn
    // has not been set yet. Pure maths / config only (no Hytale
    // world code), so the test harness can check it without a
    // server. A null means "stay on the pad": moveBodiesToFarmSpawn
    // must never move a body to the 0, 0, 0 placeholder, which is
    // what killed a real player in the live test on 2026-12-10.
    public static Vector3d moveTarget(GameConfig config, RolePreference role) {
        return config.farmSpawnPosition(role == RolePreference.FARMER);
    }

    // Move every dummy body to its farm spawn when the match starts,
    // so the bodies follow the same flow as real players (pad ->
    // farm). Called by WorldBridge.onScrambleStarted.
    //
    // HOW THE MOVE WORKS — and why it changed (bug 2, live test):
    // The first version changed the body's TransformComponent
    // directly (transform.teleportPosition(spawn)). The bodies
    // stayed visibly on their pads. The reason, verified against
    // the real 0.8.0 JAR: the server's teleport system
    // (TeleportSystems$MoveSystem) is a RefChangeSystem that only
    // runs when a Teleport COMPONENT is added to an entity — just
    // writing a new position into the TransformComponent does not
    // run it, so clients are never told the body moved. So this
    // version adds a Teleport component instead, exactly like a
    // real player's teleport in WorldBridge: Teleport.createExact
    // for a move inside the same world, or the Teleport(world,
    // position, rotation) constructor when the farm is in a
    // different world. Both forms were checked with javap against
    // Server-0.8.0.jar. The live server is still the final check
    // that the bodies visibly move — see docs/TESTING.md.
    public void moveBodiesToFarmSpawn() {
        if (bodies.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Body> entry : bodies.entrySet()) {
            String dummyId = entry.getKey();
            Body body = entry.getValue();
            Vector3d spawn = moveTarget(config, body.role());
            if (spawn == null) {
                // This role's farm spawn has not been set yet: the
                // body stays on its pad, and the log says why.
                // Moving it to 0, 0, 0 would hide it underground,
                // which is exactly what happened to the player.
                log.accept("Haywire: test dummy " + dummyId + " stays on its pad — the farm spawn for "
                        + (body.role() == RolePreference.FARMER ? "the farmer" : "animals")
                        + " is not set yet. Set it with /haywirespawn set --role="
                        + (body.role() == RolePreference.FARMER ? "farmer" : "animal") + " (operator only).");
                continue;
            }
            // Which world the body is going to: the farm world if
            // one is named and exists, otherwise the world the body
            // is already in (the same fallback as a player teleport).
            World targetWorld = body.world();
            World namedWorld = WorldBridge.resolveFarmWorld(config, log);
            if (namedWorld != null) {
                targetWorld = namedWorld;
            }
            World finalTargetWorld = targetWorld;
            Vector3d finalSpawn = new Vector3d(spawn);
            body.world().execute(() -> {
                try {
                    Ref<EntityStore> ref = body.ref();
                    if (ref == null || !ref.isValid()) {
                        return;
                    }
                    Store<EntityStore> store = ref.getStore();
                    if (store == null) {
                        return;
                    }
                    // The Teleport component is what makes the
                    // server actually move the entity and tell the
                    // clients — see the comment above.
                    Teleport teleport;
                    if (finalTargetWorld == body.world()) {
                        teleport = Teleport.createExact(finalSpawn, new Rotation3f());
                    } else {
                        teleport = new Teleport(finalTargetWorld, finalSpawn, new Rotation3f());
                    }
                    store.addComponent(ref, Teleport.getComponentType(), teleport);
                    log.accept("Haywire: moving test dummy " + dummyId + " to the farm spawn ("
                            + Math.round(finalSpawn.x() * 10.0) / 10.0 + ", "
                            + Math.round(finalSpawn.y() * 10.0) / 10.0 + ", "
                            + Math.round(finalSpawn.z() * 10.0) / 10.0 + ") via Teleport.");
                } catch (RuntimeException error) {
                    log.accept("Haywire: could not move a test dummy body to the farm spawn: " + error);
                }
            });
        }
    }
}
