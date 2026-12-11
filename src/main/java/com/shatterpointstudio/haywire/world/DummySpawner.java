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
// the model id comes from config, PER ROLE (config.json):
//   - Dummy animals use DummyAnimalModelAsset — default "Chicken"
//     (changed 2026-12-10 with the pens piece, at Alayna's request:
//     the dummies had not been transforming, and dummy animals
//     should look like the animals they stand in for. The Chicken
//     model id is proven live — real animal players morph into it
//     every match — so it should work for a dummy body too, through
//     the same ModelComponent this class already uses).
//   - Dummy farmers use DummyFarmerModelAsset — default "Cactee":
//     a real model asset id, in the Hytale models catalog and the
//     hytalemodding.dev Entities / AssetMap list. A farmer dummy
//     must never look like a chicken.
//   - The old single DummyModelAsset key is kept in the code only
//     so old config.json files still load — DummySpawner no longer
//     reads it. (Live-server appearance is still the final check
//     for both ids — see GameConfig's comment on how "Cactee" was
//     verified.)
//   - Empty ("") = no body at all for that role. Dummies stay
//     queue-only and invisible. Set the per-role key to "" to go
//     back to that.
//   - If the id does not exist, the dummy gets no body and the log
//     says so, once per id — the match still works fine.
// A future piece could place the actual Training Dummy BLOCK at a
// pad instead; that is a block-placement job, not an entity job,
// and it is not in this piece.
//
// WANDERING — slight NPC behaviour, test-only (added 2026-12-10
// with the pens piece, at Alayna's request, so she can test
// grabbing/carrying/penning alone): during a match, a FREE dummy
// animal wanders slowly around the farm animal spawn — a random
// target within DummyWanderRadius (8 blocks by default), a walk
// there, then a pause of 2-5 seconds before the next target.
// That is ALL the behaviour there is: no task-doing, no escaping,
// no rescuing, no points, no chasing or fleeing. A dummy farmer
// never wanders — it stands still, as before. A carried or penned
// dummy never wanders either: it travels with the farmer (see
// WorldBridge.pollPens) or waits in the coop.
// HOW IT MOVES (changed 2026-12-10, after Alayna's live test:
// the first version blinked the body straight to each target
// with one big Teleport every few seconds, and she rightly said
// that is not walking like a normal NPC): the wander now runs
// on the 100-millisecond fast tick (see WorldBridge.carryTick),
// and each fast tick the body takes one SMALL step — at most
// 0.35 blocks — toward its current target, so it glides across
// the farm instead of blinking. The mechanism is still the
// Teleport component this class already uses (direct
// TransformComponent writes never show — see moveBodiesToFarmSpawn),
// just in much smaller, much more frequent steps. Honest limit:
// a prop body has no walk cycle, so the legs do not animate —
// the body glides smoothly instead of stepping. A chicken's legs
// are tiny, so at chicken scale that reads as walking, but it is
// not a true NPC walk.
// WHY NOT A REAL NPC? EntitysRealm's NPCPlugin.spawnNPC (role
// JSONs, leash-point pathfinding) was checked again for this
// piece and deliberately NOT used: it is verified to exist in
// the 0.8.0 JAR, but a chicken NPC role's Appearance id is
// unverified, NPCs bring health / damage / despawn complexity,
// and there is no verified way to HOLD an NPC at the farmer's
// hands (a leash point makes it walk TO the farmer, not be
// carried). Replacing the prop bodies with NPCs would also
// break the Q-grab range check and the pen/rescue body moves,
// which all read this class's bodyPositions map. Small-step
// Teleport walking reuses a mechanism already proven in this
// class, so it is the honest fix for a test aid.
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

    // dummy id -> where its body was last put (pad, farm spawn, a
    // wander target, the farmer's side, the coop). This is the
    // body's LAST KNOWN position, not a live read: a prop's
    // TransformComponent is only trustworthy on its world thread,
    // so the world side (WorldBridge) asks here instead — for the
    // Q-grab range check ("how far is that dummy chicken from
    // the farmer?") and for the carry glue ("is the carried dummy
    // still next to the farmer?"). Updated on every spawn and
    // every move. Forgotten when the body is removed.
    private final Map<String, Vector3d> bodyPositions = new HashMap<>();

    // dummy id -> seconds left to wait before its next wander
    // move. This counts FAST TICKS now (see wanderStep): the
    // fast tick runs every 100 milliseconds, so 10 ticks is one
    // second, and a pause of 20-50 fast ticks is 2-5 seconds.
    // While this is above 0 the dummy stands still; when it hits
    // 0 the dummy picks a new wander target (see wanderTargets)
    // and this is refilled. Only free dummy ANIMALS wander
    // (see wanderStep).
    private final Map<String, Integer> wanderPauses = new HashMap<>();

    // dummy id -> the spot it is currently walking to. A dummy
    // with no target (or one it has reached) picks a new random
    // target around the farm spawn; each fast tick it steps a
    // little closer, so the walk is smooth instead of one blink.
    // Forgotten when the body is removed or the match ends.
    private final Map<String, Vector3d> wanderTargets = new HashMap<>();

    // How far a wandering dummy steps in one fast tick (100 ms).
    // 0.35 blocks per tick is about 3.5 blocks a second — a
    // chicken's unhurried walk, a little slower than a player.
    // Pure maths, so the test harness can check it without a
    // server (see stepToward).
    static final double WANDER_STEP_BLOCKS = 0.35;

    // Random numbers for the wander: target direction, distance,
    // and pause length. One Random for the whole spawner, so the
    // wander is not re-seeded (and not identical) every tick.
    private final java.util.Random wanderRandom = new java.util.Random();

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
        // Per-role model (see the header comment): dummy animals
        // are chickens, dummy farmers are Cactees. The old single
        // DummyModelAsset key is no longer read here — it is kept
        // in the config only so old config.json files still load.
        String configKey = preference == RolePreference.FARMER
                ? "DummyFarmerModelAsset" : "DummyAnimalModelAsset";
        String rawAssetId = preference == RolePreference.FARMER
                ? config.dummyFarmerModelAsset : config.dummyAnimalModelAsset;
        String assetId = rawAssetId == null ? "" : rawAssetId.trim();
        if (assetId.isEmpty()) {
            if (!warnedNoModel) {
                warnedNoModel = true;
                log.accept("Haywire: test dummy " + dummyId + " has no visible body — " + configKey
                        + " is empty in config.json. Set it to a real model asset id (for example \"Cactee\") "
                        + "to give dummies a body. (The Training Dummy is a decoration block, not a model — see "
                        + "docs/TESTING.md.)");
            }
            return;
        }
        ModelAsset asset = ModelAsset.getAssetMap().getAsset(assetId);
        if (asset == null) {
            if (warnedBadAssets.add(assetId)) {
                log.accept("Haywire: test dummy " + dummyId + " has no visible body — model asset '" + assetId
                        + "' does not exist. Check " + configKey + " in config.json (for example \"Cactee\").");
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
            bodyPositions.put(dummyId, new Vector3d(position));
            // First wander pause, in fast ticks (100 ms each):
            // 20-50 ticks is 2-5 seconds of standing still.
            wanderPauses.put(dummyId, 20 + wanderRandom.nextInt(31));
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
        bodyPositions.remove(dummyId);
        wanderPauses.remove(dummyId);
        wanderTargets.remove(dummyId);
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
            bodyPositions.clear();
            wanderPauses.clear();
            wanderTargets.clear();
            return;
        }
        Map<String, Body> copy = new HashMap<>(bodies);
        bodies.clear();
        bodyPositions.clear();
        wanderPauses.clear();
        wanderTargets.clear();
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

    // Where a dummy's body was last put (see bodyPositions), or
    // null when the dummy has no body. A copy, so callers cannot
    // move the tracked position by accident. Used by the Q-grab
    // range check and the carry glue (see WorldBridge.pollPens).
    public Vector3d bodyPosition(String dummyId) {
        Vector3d position = bodyPositions.get(dummyId);
        return position == null ? null : new Vector3d(position);
    }

    // Move one dummy body to a position, right now (on its world
    // thread). Used by WorldBridge for the carry glue (a grabbed
    // dummy travels with the farmer), the pen (a penned dummy goes
    // to the coop), and the rescue (a rescued dummy goes back to
    // the farm spawn). The tracked position is updated at once,
    // so the next Q-grab range check uses the new spot even
    // before the world thread has run the Teleport.
    public void moveBodyTo(String dummyId, Vector3d position) {
        moveBodyTo(dummyId, position, new Rotation3f());
    }

    // Same move, but the body ends up facing a chosen rotation
    // (the farmer's yaw, while carried — see WorldBridge's
    // carryTick — so a carried chicken faces the way the farmer
    // faces instead of staring at the farm spawn).
    public void moveBodyTo(String dummyId, Vector3d position, Rotation3f rotation) {
        Body body = bodies.get(dummyId);
        if (body == null || position == null) {
            return;
        }
        Vector3d target = new Vector3d(position);
        bodyPositions.put(dummyId, new Vector3d(target));
        World targetWorld = body.world();
        World namedWorld = WorldBridge.resolveFarmWorld(config, log);
        if (namedWorld != null) {
            targetWorld = namedWorld;
        }
        moveBodyNow(body, target, targetWorld, rotation == null ? new Rotation3f() : new Rotation3f(rotation));
    }

    // The actual Teleport-component move, on the body's world
    // thread. Shared by moveBodyTo (above) and
    // moveBodiesToFarmSpawn (below): same mechanism, same reason
    // (see the comment on moveBodiesToFarmSpawn — direct
    // TransformComponent writes never show, only a Teleport
    // component moves the body visibly).
    private void moveBodyNow(Body body, Vector3d target, World targetWorld) {
        moveBodyNow(body, target, targetWorld, new Rotation3f());
    }

    private void moveBodyNow(Body body, Vector3d target, World targetWorld, Rotation3f rotation) {
        World sourceWorld = body.world();
        sourceWorld.execute(() -> {
            try {
                Ref<EntityStore> ref = body.ref();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                if (store == null) {
                    return;
                }
                Teleport teleport;
                if (targetWorld == sourceWorld) {
                    teleport = Teleport.createExact(target, rotation);
                } else {
                    teleport = new Teleport(targetWorld, target, rotation);
                }
                store.addComponent(ref, Teleport.getComponentType(), teleport);
            } catch (RuntimeException error) {
                log.accept("Haywire: could not move a test dummy body: " + error);
            }
        });
    }

    // One step toward a target: the position maxStep blocks
    // along the straight line from "from" to "to", or "to"
    // itself when it is closer than maxStep. Pure maths, so the
    // test harness can check it without a server: a step never
    // overshoots, a step from a spot to itself stays put, and a
    // step with a zero or negative maxStep stays put too. Public
    // on purpose: the harness lives outside this package.
    public static Vector3d stepToward(Vector3d from, Vector3d to, double maxStep) {
        if (from == null || to == null || maxStep <= 0) {
            return from == null ? null : new Vector3d(from);
        }
        double dx = to.x() - from.x();
        double dy = to.y() - from.y();
        double dz = to.z() - from.z();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= maxStep || distance == 0) {
            return new Vector3d(to);
        }
        double scale = maxStep / distance;
        return new Vector3d(from.x() + dx * scale, from.y() + dy * scale, from.z() + dz * scale);
    }

    // One fast tick (100 ms) of wandering, for the FREE dummy
    // animals in this match (passed in by WorldBridge.carryTick
    // — this class does not know the match state, so the caller
    // decides who is free). Called ten times a second, in
    // PLAYING only.
    //
    // Each wandering dummy either waits (its pause has not run
    // out yet), picks a new target (a random direction and a
    // random distance from 2 blocks out to DummyWanderRadius
    // from the farm animal spawn, at the spawn's height), or
    // takes one small step toward its target (at most
    // WANDER_STEP_BLOCKS — see stepToward). When it arrives
    // (within one step of the target) it waits 2-5 seconds
    // before the next target. The Y stays the spawn's Y — the
    // farm is flat in V1, and a dummy that wandered up or down
    // would sink or float. Dummies whose farm spawn was never
    // set do not wander (there is no centre to wander around,
    // and a body must never be sent to the 0, 0, 0 placeholder).
    // Dummy farmers are never passed in, so they never wander.
    public void wanderStep(Set<String> freeAnimalDummyIds) {
        if (freeAnimalDummyIds == null || freeAnimalDummyIds.isEmpty()) {
            return;
        }
        Vector3d spawn = config.farmSpawnPosition(false);
        if (spawn == null) {
            return;
        }
        double radius = config.dummyWanderRadius;
        for (String dummyId : freeAnimalDummyIds) {
            Body body = bodies.get(dummyId);
            if (body == null || body.role() != RolePreference.ANIMAL) {
                continue;
            }
            int pause = wanderPauses.getOrDefault(dummyId, 0);
            if (pause > 0) {
                wanderPauses.put(dummyId, pause - 1);
                continue;
            }
            Vector3d target = wanderTargets.get(dummyId);
            Vector3d current = bodyPositions.get(dummyId);
            if (current == null) {
                current = new Vector3d(spawn);
                bodyPositions.put(dummyId, new Vector3d(current));
            }
            if (target == null) {
                double angle = wanderRandom.nextDouble() * Math.PI * 2;
                double distance = 2 + wanderRandom.nextDouble() * Math.max(0, radius - 2);
                target = new Vector3d(
                        spawn.x() + Math.cos(angle) * distance,
                        spawn.y(),
                        spawn.z() + Math.sin(angle) * distance);
                wanderTargets.put(dummyId, target);
            }
            Vector3d next = stepToward(current, target, WANDER_STEP_BLOCKS);
            bodyPositions.put(dummyId, new Vector3d(next));
            World targetWorld = body.world();
            World namedWorld = WorldBridge.resolveFarmWorld(config, log);
            if (namedWorld != null) {
                targetWorld = namedWorld;
            }
            moveBodyNow(body, next, targetWorld);
            if (next.distance(target) < 0.01) {
                // Arrived: stand still for 2-5 seconds (20-50
                // fast ticks), then pick a new target.
                wanderTargets.remove(dummyId);
                wanderPauses.put(dummyId, 20 + wanderRandom.nextInt(31));
            }
        }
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
            Vector3d finalSpawn = new Vector3d(spawn);
            bodyPositions.put(dummyId, new Vector3d(finalSpawn));
            // Pause 2-5 seconds (20-50 fast ticks) before the
            // first wander, so the dummies stand at the spawn for
            // a moment instead of walking off the instant the
            // match starts. Same length as the pause after
            // arriving at a target (see wanderStep).
            wanderPauses.put(dummyId, 20 + wanderRandom.nextInt(31));
            moveBodyNow(body, finalSpawn, targetWorld);
            log.accept("Haywire: moving test dummy " + dummyId + " to the farm spawn ("
                    + Math.round(finalSpawn.x() * 10.0) / 10.0 + ", "
                    + Math.round(finalSpawn.y() * 10.0) / 10.0 + ", "
                    + Math.round(finalSpawn.z() * 10.0) / 10.0 + ") via Teleport.");
        }
    }
}
