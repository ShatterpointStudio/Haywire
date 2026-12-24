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
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.builtin.mounts.MountedComponent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.role.support.StateSupport;
import it.unimi.dsi.fastutil.Pair;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.config.AnimalConfig;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.AnimalType;
import com.shatterpointstudio.haywire.game.RolePreference;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
// DUMMY ANIMALS ARE REAL NPCS (2026-12-11): a dummy chicken is
// spawned through NPCPlugin with Haywire's own role
// (Server/NPC/Roles/Haywire/Haywire_Dummy_Chicken.json,
// Appearance "Chicken"), so it walks, turns and animates like
// a regular mob — steering, velocity, gravity and the walk
// cycle are the engine's, not ours. Idle on the pad, Wander
// around the farm spawn, Held while carried/penned. If the
// NPC spawn fails (role did not load), or the configured model
// is not Chicken, or the dummy is the farmer, the prop body
// below is the fallback. NPC bodies can persist in a world
// save if the server stops mid-match (NPCComponent has a save
// codec) — clearAll on match end/shutdown is the cleanup, and
// a leftover chicken can be removed in game.
//
// HOW A PROP BODY IS BUILT (all verified against the real 0.8.0 JAR):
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
// THREADING — why safeExecute(world, ) everywhere:
// Entity changes MUST happen on the world's own thread. This class
// is called from command threads (the dummy command) and from the
// tick thread, so every world change is wrapped in
// safeExecute(world, () -> ...) — "please run this on the world thread".
// That is the same rule as the teleport code in WorldBridge.
public final class DummySpawner {

    // One visible body: which world it lives in, which entity it
    // is, and which role it stands for (so it can be moved to the
    // right farm spawn when the match starts).
    private record Body(Ref<EntityStore> ref, World world, RolePreference role, boolean npc, UUID uuid,
                        String animalTypeId) {
    }

    // The NPC role dummy ANIMAL bodies use (see the header
    // comment): a real mob that walks, turns and animates like
    // a regular chicken. The role asset ships in the asset
    // pack at Server/NPC/Roles/Haywire/Haywire_Dummy_Chicken.json
    // — the role name is the file name, the same rule as the
    // morph effect and the input actions.
    static final String DUMMY_CHICKEN_ROLE = "Haywire_Dummy_Chicken";

    // The role's states (see the role JSON): Idle stands still
    // on the pad, Wander walks in a circle around the leash
    // point, Held stands still while carried or penned.
    public static final String STATE_IDLE = "Idle";
    public static final String STATE_WANDER = "Wander";
    public static final String STATE_HELD = "Held";
    // Escape: run to the leash point (set just outside the pen
    // gate on rescue), then WorldBridge puts the leash back on
    // the farm spawn and returns the dummy to Wander. Engine
    // movement the whole way — never a teleport (Alayna,
    // 2026-12-11: freed chickens run away from the pen).
    public static final String STATE_ESCAPE = "Escape";
    // Penned: wander slowly around the leash point just inside
    // the pen gate (Alayna, 2026-12-11: penned chickens freely
    // wander the pen while trapped, not stuck in one spot).
    public static final String STATE_PENNED = "Penned";

    private final GameConfig config;
    private final Consumer<String> log;
    private final Map<String, AnimalConfig> animalConfigs;

    // dummy id -> its body, for every dummy that currently has one.
    private final Map<String, Body> bodies = new HashMap<>();

    // dummy id -> where its body was last put (pad, farm spawn,
    // the coop), refreshed from the live transform for NPC
    // bodies (they move themselves — see refreshNpcPositions).
    // Used for the grab range check. Forgotten on removal.
    private final Map<String, Vector3d> bodyPositions = new HashMap<>();

    // Model asset ids we already warned about, so a bad id logs
    // once instead of once per dummy.
    private final Set<String> warnedBadAssets = new HashSet<>();
    private boolean warnedNoModel = false;

    // Spawn generation (second-match testpen bug, 2026-12-11):
    // spawnDummy QUEUES the spawn on the world thread. If the
    // match ended / dummies were cleared before that queued
    // spawn ran, the body still appeared afterwards — a free-
    // roaming chicken belonging to no match, which testpen
    // could never pen ("no free dummy" with 4 chickens loose).
    // Each queued spawn captures the generation; clearAll and
    // removeDummy bump it, and a stale spawn aborts.
    private volatile int spawnGeneration = 0;

    // Desired NPC state per dummy (Wander/Held/Penned/...).
    // A section unload/reload can re-add the NPC in its role
    // StartState (Idle) with a NEW entity Ref (live bug
    // 2026-12-15: chickens still at spawn, grab mount failed
    // on the stale cached Ref). The UUID survives that; the
    // Ref does not. resolveRef() re-finds the body by UUID,
    // and sweepDesiredStates() puts a free dummy back in
    // Wander if a reload dropped it to Idle.
    private final Map<String, String> desiredStates = new HashMap<>();
    private int refReresolutionsLogged = 0;
    private String deadWorldExecuteLogged = null;
    private int stateRestoresLogged = 0;
    private int ensureStateLogs = 0;
    private int setStateFailureLogs = 0;


    // Queue work on a world thread, safely: a crashed/removed
    // world throws IllegalThreadStateException ("World thread
    // is not accepting tasks") from execute(). That must never
    // escape into a tick or match-end cleanup, and must log
    // once per world, not once per dummy per tick.
    private void safeExecute(World world, Runnable work) {
        if (world == null) return;
        try {
            if (!world.isAlive()) {
                logDeadWorldOnce(world);
                return;
            }
            world.execute(work);
        } catch (RuntimeException error) {
            logDeadWorldOnce(world);
        }
    }

    private void logDeadWorldOnce(World world) {
        String name = world.getName();
        if (!name.equals(deadWorldExecuteLogged)) {
            deadWorldExecuteLogged = name;
            log.accept("Haywire: dummy body work skipped — world '" + name
                    + "' is no longer accepting tasks (crashed or removed).");
        }
    }

    public DummySpawner(GameConfig config, Consumer<String> log) {
        this(config, log, null);
    }

    public DummySpawner(GameConfig config, Consumer<String> log,
                        Map<String, AnimalConfig> animalConfigs) {
        this.config = config;
        this.log = log;
        this.animalConfigs = animalConfigs == null ? Map.of() : animalConfigs;
    }

    private double scaleFor(String typeId) {
        AnimalConfig config = animalConfigs.get(
                AnimalType.byIdOrDefault(typeId).id());
        return config == null ? 1.0 : config.scale;
    }

    // How many dummies currently have a visible body. Used by the
    // log and by tests on the live server — not by game logic.
    public int bodyCount() {
        return bodies.size();
    }

    // Does this dummy currently have a visible body? Used by
    // the testpen diagnostic when logic and bodies disagree.
    public boolean hasBody(String dummyId) {
        return bodies.containsKey(dummyId);
    }

    // Give a dummy a body at its role's pad, in the lobby world.
    // Called when a dummy is added (HaywireDummyCommand). If bodies
    // are disabled (no model configured) or the model id is bad,
    // this logs once and does nothing — the dummy still queues.
    public void spawnDummy(String dummyId, RolePreference preference) {
        spawnDummy(dummyId, preference, null);
    }

    // Spawn with the dummy's animal type (its lobby body already
    // looks like the animal it rolled).
    public void spawnDummy(String dummyId, RolePreference preference,
                           String animalTypeId) {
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
        int generation = spawnGeneration;
        safeExecute(lobbyWorld, () -> {
            if (generation != spawnGeneration) {
                log.accept("Haywire: skipped stale dummy spawn for " + dummyId
                        + " (dummies were cleared before it landed).");
                return;
            }
            spawnNow(dummyId, preference, lobbyWorld, new Vector3d(x, y, z), false, animalTypeId);
        });
    }

    // The actual spawn, on the world thread. Separated out so the
    // safeExecute(world, ) wrapper above stays readable.
    private void spawnNow(String dummyId, RolePreference preference, World world, Vector3d position) {
        spawnNow(dummyId, preference, world, position, false, null);
    }

    // requireNpc: in the farm copy a dummy animal MUST be a
    // real NPC chicken. A silent prop fallback there looks
    // exactly like the frozen-chicken bug and cannot wander
    // or be mount-carried properly, so failure is loud and
    // body-less instead of quietly wrong.
    private void spawnNow(String dummyId, RolePreference preference, World world, Vector3d position,
                          boolean requireNpc, String animalTypeId) {
        AnimalType animalType = AnimalType.byIdOrDefault(animalTypeId);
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
        // Per-type bodies (2026-12-24): the default
        // DummyAnimalModelAsset "Chicken" now means "the dummy's
        // own animal model" (pig dummy = Pig model, ...). Any
        // other value is an operator override used for every
        // dummy animal as a prop, exactly as before; empty still
        // means no body.
        boolean perTypeModel = preference != RolePreference.FARMER
                && "Chicken".equals(assetId);
        if (perTypeModel) {
            assetId = animalType.modelId();
        }
        if (assetId.isEmpty()) {
            if (!warnedNoModel) {
                warnedNoModel = true;
                log.accept("Haywire: test dummy " + dummyId + " has no visible body — " + configKey
                        + " is empty in testing.json. Set it to a real model asset id (for example \"Cactee\") "
                        + "to give dummies a body. (The Training Dummy is a decoration block, not a model — see "
                        + "docs/TESTING.md.)");
            }
            return;
        }
        ModelAsset asset = ModelAsset.getAssetMap().getAsset(assetId);
        if (asset == null) {
            if (warnedBadAssets.add(assetId)) {
                log.accept("Haywire: test dummy " + dummyId + " has no visible body — model asset '" + assetId
                        + "' does not exist. Check " + configKey + " in testing.json (for example \"Cactee\").");
            }
            return;
        }
        // Dummy ANIMALS with the Chicken model are real NPCs
        // (see the header comment): they walk, turn and animate
        // like regular mobs. Any other model, and the farmer,
        // keep the prop body below. If the NPC spawn fails
        // (role asset did not load — check the log for [NPC]
        // FAIL lines at startup), fall back to the prop body so
        // the dummy is still visible and testable.
        if (preference == RolePreference.ANIMAL && perTypeModel) {
            if (spawnNpcNow(dummyId, preference, world, position, animalType)) {
                return;
            }
            if (requireNpc) {
                log.accept("Haywire: dummy " + dummyId + " has NO body in the farm copy — "
                        + "the NPC " + animalType.displayName().toLowerCase()
                        + " spawn failed and Haywire will not silently "
                        + "substitute a prop. Check the startup log for [NPC] FAIL lines.");
                return;
            }
        }
        try {
            Model model = Model.createScaledModel(asset,
                    (float) (preference == RolePreference.FARMER ? 1.0 : scaleFor(animalType.id())));
            EntityStore entityStore = world.getEntityStore();
            Store<EntityStore> store = entityStore.getStore();
            Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
            holder.addComponent(TransformComponent.getComponentType(),
                    new TransformComponent(position, new Rotation3f()));
            holder.addComponent(ModelComponent.getComponentType(), new ModelComponent(model));
            holder.addComponent(BoundingBox.getComponentType(), new BoundingBox(model.getBoundingBox()));
            UUIDComponent uuidComponent = UUIDComponent.randomUUID();
            holder.addComponent(UUIDComponent.getComponentType(), uuidComponent);
            holder.addComponent(NetworkId.getComponentType(), new NetworkId(entityStore.takeNextNetworkId()));
            holder.addComponent(PropComponent.getComponentType(), PropComponent.get());
            Ref<EntityStore> ref = store.addEntity(holder, AddReason.SPAWN);
            bodies.put(dummyId, new Body(ref, world, preference, false, uuidComponent.getUuid(), animalType.id()));
            bodyPositions.put(dummyId, new Vector3d(position));
            // 40-100 ticks is 2-5 seconds of standing still.
            log.accept("Haywire: test dummy " + dummyId + " now has a visible body (" + assetId
                    + ") at the " + (preference == RolePreference.FARMER ? "farmer" : "animal") + " pad.");
        } catch (RuntimeException error) {
            // A body is a test aid, never a reason to break the
            // lobby: log it and carry on without a body.
            log.accept("Haywire: could not spawn a body for test dummy " + dummyId + ": " + error);
        }
    }

    // Spawn a dummy animal as a real NPC chicken, on the world
    // thread. Returns true when the NPC is in the world. The
    // NPC starts Idle (standing on the pad); WorldBridge
    // switches it to Wander at scramble and Held while carried
    // or penned (see setBodyState). Invulnerable + the role's
    // KnockbackScale 0 mean clicks and falls cannot hurt or
    // shove it — it is a test stand-in, not a mob to fight.
    private boolean spawnNpcNow(String dummyId, RolePreference preference, World world,
                                Vector3d position, AnimalType animalType) {
        try {
            Store<EntityStore> store = world.getEntityStore().getStore();
            Pair<Ref<EntityStore>, ?> spawned = NPCPlugin.get().spawnNPC(
                    store, animalType.dummyRoleId(), null, new Vector3d(position), new Rotation3f());
            Ref<EntityStore> ref = spawned == null ? null : spawned.first();
            if (ref == null || !ref.isValid()) {
                log.accept("Haywire: the dummy " + animalType.displayName().toLowerCase()
                        + " NPC (role " + animalType.dummyRoleId()
                        + ") did not spawn — falling back to a prop body. "
                        + "Check the startup log for [NPC] FAIL lines.");
                return false;
            }
            store.putComponent(ref, Invulnerable.getComponentType(), Invulnerable.INSTANCE);
            UUIDComponent uuidComponent = store.getComponent(ref, UUIDComponent.getComponentType());
            if (uuidComponent == null) {
                uuidComponent = UUIDComponent.randomUUID();
                store.putComponent(ref, UUIDComponent.getComponentType(), uuidComponent);
            }
            bodies.put(dummyId, new Body(ref, world, preference, true, uuidComponent.getUuid(), animalType.id()));
            bodyPositions.put(dummyId, new Vector3d(position));
            log.accept("Haywire: test dummy " + dummyId
                    + " now has a visible body (NPC "
                    + animalType.displayName().toLowerCase() + ") at the animal pad.");
            return true;
        } catch (RuntimeException error) {
            log.accept("Haywire: could not spawn an NPC body for test dummy " + dummyId
                    + " (" + error + ") — falling back to a prop body.");
            return false;
        }
    }

    // Is this dummy's body a real NPC (true) or a prop (false)?
    public boolean isNpcBody(String dummyId) {
        Body body = bodies.get(dummyId);
        return body != null && body.npc();
    }

    // The entity ref of a dummy's body, or null. Used by the
    // mount-carry in WorldBridge (a carried dummy rides the
    // farmer as a passenger, like a carried real player).
    public Ref<EntityStore> bodyRef(String dummyId) {
        Body body = bodies.get(dummyId);
        return body == null ? null : resolveRef(dummyId, body);
    }

    // The body's CURRENT entity ref. The cached Ref goes
    // stale when the engine unloads/reloads the entity's
    // section (it comes back with a new Ref, same UUID), so
    // a stale or wrong-entity Ref is re-resolved by UUID
    // through the body's world EntityStore and the cache is
    // updated. Callers run this on the body world's thread
    // (mount/state/move paths all do); the map update is
    // also safe from the fast tick.
    public Ref<EntityStore> resolveRef(String dummyId, Body body) {
        if (body == null) return null;
        // NEVER call resolveRef here: that was the 2026-12-15
        // infinite recursion that StackOverflow-crashed the
        // farm world thread on dummy spawn. Start from the
        // cached ref on the body record itself.
        Ref<EntityStore> ref = body.ref();
        if (ref != null && ref.isValid() && uuidMatches(ref, body.uuid())) {
            return ref;
        }
        if (body.uuid() == null || body.world() == null) {
            return ref != null && ref.isValid() ? ref : null;
        }
        if (!body.world().isAlive()) return null;
        try {
            Ref<EntityStore> fresh = body.world().getEntityStore().getRefFromUUID(body.uuid());
            if (fresh != null && fresh.isValid()) {
                if (fresh != ref) {
                    // Only refresh the cache if the body is still
                    // tracked — removeNow resolves after removal
                    // and must not resurrect the entry.
                    if (bodies.containsKey(dummyId)) {
                        bodies.put(dummyId, new Body(fresh, body.world(), body.role(), body.npc(), body.uuid(), body.animalTypeId()));
                    }
                    if (refReresolutionsLogged < 10) {
                        refReresolutionsLogged++;
                        log.accept("Haywire: dummy " + dummyId + " body ref was stale — "
                                + "re-resolved by UUID in '" + body.world().getName() + "'.");
                    }
                }
                return fresh;
            }
        } catch (RuntimeException ignored) {
            // Fall through: caller treats null as no body yet.
        }
        return null;
    }

    private boolean uuidMatches(Ref<EntityStore> ref, UUID uuid) {
        if (uuid == null) return true;
        try {
            UUIDComponent component = ref.getStore().getComponent(
                    ref, UUIDComponent.getComponentType());
            return component != null && uuid.equals(component.getUuid());
        } catch (RuntimeException error) {
            return false;
        }
    }

    // Null-safe NPC state read. Live 2026-12-15 root cause
    // (bytecode-verified): StateSupport's in-state check does
    // NOT substitute a default sub-state for a null argument
    // (setState does), so inState(state, null) NPEs inside the
    // engine on every call — aborting dummy spawn after
    // chicken 1 and spamming the penned sweep. Never call it
    // with null; compare names ourselves. getStateName()
    // returns "<state>.<substate>" e.g. "Wander.Default", so
    // match exact or dotted prefix, null = not in state yet.
    public static boolean stateMatches(String current, String wanted) {
        return wanted != null && current != null
                && (current.equals(wanted) || current.startsWith(wanted + "."));
    }
    private static String currentStateName(StateSupport support) {
        try { return support == null ? null : support.getStateName(); }
        catch (RuntimeException ignored) { return null; }
    }

    // Desired-state sweep (called about once a second from
    // the fast tick): any NPC dummy whose live state is not
    // the state Haywire last asked for — the section-reload
    // Idle drop — is put back. Only on mismatch, so a live
    // Wander is never restarted. Logs capped.
    public void sweepDesiredStates() {
        for (Map.Entry<String, Body> entry : new HashMap<>(bodies).entrySet()) {
            String dummyId = entry.getKey();
            Body body = entry.getValue();
            String wanted = desiredStates.get(dummyId);
            if (!body.npc() || wanted == null) continue;
            safeExecute(body.world(), () -> {
                try {
                    Ref<EntityStore> ref = resolveRef(dummyId, bodies.get(dummyId));
                    if (ref == null || !ref.isValid()) return;
                    Store<EntityStore> store = ref.getStore();
                    StateSupport support = store.getComponent(ref, StateSupport.getComponentType());
                    if (support != null && !stateMatches(currentStateName(support), wanted)) {
                        if (stateRestoresLogged < 10) {
                            stateRestoresLogged++;
                            log.accept("Haywire: dummy " + dummyId + " was in state "
                                    + currentStateName(support) + ", wanted " + wanted
                                    + " — restoring (section reload drop?).");
                        }
                        support.setState(ref, wanted, null, store);
                    }
                } catch (RuntimeException ignored) {
                    // Next sweep retries.
                }
            });
        }
    }

    // Switch an NPC dummy's state (Idle / Wander / Held — see
    // the role JSON). A prop body has no states, so this is a
    // no-op for props. Deferred to the world thread, like
    // every entity change here.
    public void setBodyState(String dummyId, String state) {
        if (state != null) desiredStates.put(dummyId, state);
        Body body = bodies.get(dummyId);
        if (body == null || !body.npc() || state == null) {
            return;
        }
        World world = body.world();
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = resolveRef(dummyId, bodies.get(dummyId));
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                StateSupport support = store.getComponent(ref, StateSupport.getComponentType());
                if (support == null) {
                    if (setStateFailureLogs < 3) { setStateFailureLogs++;
                    log.accept("Haywire: dummy " + dummyId + " has no state support — "
                            + "could not set state " + state + "."); }
                } else {
                    support.setState(ref, state, null, store);
                    if (STATE_PENNED.equals(state)) {
                        log.accept("Haywire: dummy " + dummyId
                                + " is in Penned state (wanders the pen).");
                    }
                }
            } catch (RuntimeException error) {
                if (setStateFailureLogs < 3) { setStateFailureLogs++;
                log.accept("Haywire: could not set dummy " + dummyId + " to state " + state + ": " + error); }
            }
        });
    }

    // Re-assert a state only when the body is not already in
    // it (pen containment sweep): re-setting Penned every
    // second would restart the wander search and could itself
    // stop the chicken walking, but a lost transition must
    // not leave it standing still forever.
    public void ensureBodyState(String dummyId, String state) {
        if (state != null) desiredStates.put(dummyId, state);
        Body body = bodies.get(dummyId);
        if (body == null || !body.npc() || state == null) {
            return;
        }
        World world = body.world();
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = resolveRef(dummyId, bodies.get(dummyId));
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                StateSupport support = store.getComponent(ref, StateSupport.getComponentType());
                if (support == null) {
                    if (ensureStateLogs < 3) { ensureStateLogs++;
                    log.accept("Haywire: dummy " + dummyId + " has no state support — "
                            + "could not ensure state " + state + "."); }
                } else if (!stateMatches(currentStateName(support), state)) {
                    if (ensureStateLogs < 3) { ensureStateLogs++;
                    log.accept("Haywire: dummy " + dummyId + " was in state "
                            + currentStateName(support) + " while penned — restoring "
                            + state + " so it wanders the pen."); }
                    support.setState(ref, state, null, store);
                }
            } catch (RuntimeException error) {
                if (ensureStateLogs < 3) { ensureStateLogs++;
                log.accept("Haywire: could not ensure dummy " + dummyId + " state " + state + ": " + error); }
            }
        });
    }

    // Point an NPC dummy's leash somewhere new (the Wander /
    // Escape states walk around the leash point). Used on
    // rescue: leash just outside the gate, Escape state, and
    // the chicken runs out through the open gate itself.
    public void setLeashPoint(String dummyId, Vector3d point) {
        Body body = bodies.get(dummyId);
        if (body == null || !body.npc() || point == null) {
            return;
        }
        Vector3d target = new Vector3d(point);
        World world = body.world();
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = resolveRef(dummyId, bodies.get(dummyId));
                if (ref == null || !ref.isValid()) {
                    return;
                }
                NPCComponent npc = ref.getStore().getComponent(
                        ref, NPCComponent.getComponentType());
                if (npc != null) {
                    npc.setLeashPoint(new Vector3d(target));
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: could not move dummy " + dummyId + "'s leash point: " + error);
            }
        });
    }

    // Refresh the tracked position of every NPC body from its
    // live transform. An NPC moves itself, so the map would
    // otherwise go stale and the Q/click grab range check
    // would aim at where the chicken WAS. Called on the fast
    // tick; the reads run on each body's world thread and
    // update the map for the next tick.
    public void refreshNpcPositions() {
        for (Map.Entry<String, Body> entry : new HashMap<>(bodies).entrySet()) {
            Body body = entry.getValue();
            if (!body.npc()) {
                continue;
            }
            String dummyId = entry.getKey();
            World world = body.world();
            safeExecute(world, () -> {
                try {
                    Ref<EntityStore> ref = resolveRef(dummyId, bodies.get(dummyId));
                    if (ref == null || !ref.isValid()) {
                        return;
                    }
                    TransformComponent transform = ref.getStore().getComponent(
                            ref, TransformComponent.getComponentType());
                    if (transform != null) {
                        bodyPositions.put(dummyId, new Vector3d(transform.getPosition()));
                    }
                } catch (RuntimeException ignored) {
                    // A stale position for one tick is harmless.
                }
            });
        }
    }

    // Remove one dummy's body, if it has one. Called when a dummy
    // is removed (HaywireDummyCommand).
    public void removeDummy(String dummyId) {
        spawnGeneration++;
        desiredStates.remove(dummyId);
        Body body = bodies.remove(dummyId);
        bodyPositions.remove(dummyId);
        if (body == null) {
            return;
        }
        safeExecute(body.world(), () -> removeNow(dummyId, body));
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
        spawnGeneration++;
        ensureStateLogs = 0;
        setStateFailureLogs = 0;
        stateRestoresLogged = 0;
        if (bodies.isEmpty()) {
            desiredStates.clear();
            bodyPositions.clear();
            return;
        }
        Map<String, Body> copy = new HashMap<>(bodies);
        desiredStates.clear();
        bodies.clear();
        bodyPositions.clear();
        for (Map.Entry<String, Body> entry : copy.entrySet()) {
            Body body = entry.getValue();
            String id = entry.getKey();
            safeExecute(body.world(), () -> removeNow(id, body));
        }
        log.accept("Haywire: removed " + copy.size() + " test dummy bod(ies).");
    }

    // The actual removal, on the world thread.
    private void removeNow(String dummyId, Body body) {
        try {
            Ref<EntityStore> ref = resolveRef(dummyId, body);
            if (ref != null && ref.isValid()) {
                // Unmount before removal so no passenger/mount
                // invariant is left dangling on the farmer.
                ref.getStore().tryRemoveComponent(ref, MountedComponent.getComponentType());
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
        return config.templateFarmSpawnPosition(role == RolePreference.FARMER);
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
        // Bodies live in the farm copy during a match (spawned
        // fresh there); moves stay in the body's own world.
        moveBodyNow(dummyId, body, target, body.world(), rotation == null ? new Rotation3f() : new Rotation3f(rotation));
    }

    // The actual Teleport-component move, on the body's world
    // thread. Shared by moveBodyTo (above) and
    // moveBodiesToFarmSpawn (below): same mechanism, same reason
    // (see the comment on moveBodiesToFarmSpawn — direct
    // TransformComponent writes never show, only a Teleport
    // component moves the body visibly).
    private void moveBodyNow(String dummyId, Body body, Vector3d target, World targetWorld,
                             Rotation3f rotation) {
        World sourceWorld = body.world();
        safeExecute(sourceWorld, () -> {
            try {
                Ref<EntityStore> ref = resolveRef(dummyId, bodies.get(dummyId));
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

    // Spawn FRESH dummy bodies inside the match farm copy at
    // role spawns (legacy deleted 2026-12-14: lobby pad bodies
    // are cleared, never cross-world moved — a stale body world
    // record would break carry/pen moves). NPC chickens wander
    // around the animal spawn leash.
    public void spawnBodiesInInstance(World copy, String farmerId,
                                      java.util.List<String> animalIds,
                                      java.util.List<String> dummyIds) {
        spawnBodiesInInstance(copy, farmerId, animalIds, dummyIds, null);
    }

    public void spawnBodiesInInstance(World copy, String farmerId,
                                      java.util.List<String> animalIds,
                                      java.util.List<String> dummyIds,
                                      Map<String, String> animalTypes) {
        clearAll();
        if (copy == null || dummyIds == null || dummyIds.isEmpty()) return;
        int generation = spawnGeneration;
        safeExecute(copy, () -> {
          try {
            if (generation != spawnGeneration) return;
            for (String dummyId : dummyIds) {
              // Per-dummy isolation: one dummy failing (e.g. the
              // null-state NPE) must never stop the rest spawning.
              try {
                boolean farmer = dummyId.equals(farmerId);
                RolePreference role = farmer ? RolePreference.FARMER : RolePreference.ANIMAL;
                Vector3d spawn = moveTarget(config, role);
                if (spawn == null) {
                    log.accept("Haywire: dummy " + dummyId + " has no body — farm spawn not set.");
                    continue;
                }
                spawnNow(dummyId, role, copy, new Vector3d(spawn), !farmer,
                        animalTypes == null ? null : animalTypes.get(dummyId));
                if (!farmer && bodies.containsKey(dummyId) && bodies.get(dummyId).npc()) {
                    desiredStates.put(dummyId, STATE_WANDER);
                    Body body = bodies.get(dummyId);
                    Ref<EntityStore> ref = resolveRef(dummyId, body);
                    if (ref != null && ref.isValid()) {
                        Store<EntityStore> store = ref.getStore();
                        try {
                            NPCComponent npc = store.getComponent(ref, NPCComponent.getComponentType());
                            if (npc != null) npc.setLeashPoint(new Vector3d(spawn));
                        } catch (RuntimeException ignored) { }
                        // Set + VERIFY Wander right here on the
                        // copy thread (not a queued hope): the
                        // live bug was chickens standing in
                        // Idle at spawn. One retry, then loud.
                        StateSupport support = store.getComponent(ref, StateSupport.getComponentType());
                        if (support == null) {
                            log.accept("Haywire: dummy " + dummyId
                                    + " spawned in farm copy with NO state support — it will not wander.");
                        } else {
                            support.setState(ref, STATE_WANDER, null, store);
                            if (!stateMatches(currentStateName(support), STATE_WANDER)) {
                                support.setState(ref, STATE_WANDER, null, store);
                            }
                            log.accept("Haywire: dummy " + dummyId + " in farm copy, state="
                                    + currentStateName(support) + " (wanted Wander), uuid="
                                    + body.uuid() + ".");
                        }
                    } else {
                        log.accept("Haywire: dummy " + dummyId
                                + " spawned in farm copy but its ref does not resolve — grab may fail.");
                    }
                }
              } catch (RuntimeException error) {
                log.accept("Haywire: dummy " + dummyId + " spawn in farm copy failed (continuing with the rest): " + error);
              }
            }
            log.accept("Haywire: dummy bodies spawned fresh in farm copy '" + copy.getName() + "'.");
          } catch (RuntimeException error) {
            log.accept("Haywire: dummy spawn in farm copy failed partway: " + error);
          }
        });
    }
}
