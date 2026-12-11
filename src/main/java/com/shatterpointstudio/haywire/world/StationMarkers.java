package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.entity.component.PropComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.modules.interaction.Interactions;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.TaskManager;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

// StationMarkers — the vanilla-style hover prompt on task stations.
// =================================================================
// BEGINNER NOTE — what is this file?
// Alayna asked (2026-12-11): "In the default game when you mouse
// over something like a door it says 'press F to close' can we
// add that to all of our task locations?"
//
// That door prompt is an InteractionHint: text shown under the
// crosshair while you aim at a block, with {key} replaced by
// your real interact binding (verified in the 0.8.0 JAR: the
// BlockType codec documents exactly that, and doors get the
// default "server.interactionHints.open" hint).
//
// Haywire task stations are not blocks — they are positions in
// the config — so there is no block to hang a hint on. Instead
// each ACTIVE station gets an invisible marker ENTITY for the
// match, carrying the same hint machinery an entity can carry:
//   Interactions — what happens when someone uses it (a no-op
//                  root, Haywire_TaskUse) plus the hint text key.
//   Interactable — "players can aim at / use this entity".
// That pairing is how the EntitysRealm reference plugin puts a
// "HEAL [F]" prompt on an injured survivor; every API here was
// verified in the 0.8.0 JAR. The marker has NO model (invisible)
// and no PersistentModel. Pressing F while aiming at it still
// fires the Haywire_Press input action, which is what runs the
// skill-check — the marker's own Use is deliberately a no-op so
// the press can never double-fire.
//
// UPDATE (2026-12-11, second build): the invisible marker
// was confirmed dead live — no model, nothing to aim at.
// Each active station now gets a VISIBLE under-construction
// sign model (Alayna's choice; Haywire_TaskSign model asset
// pointing at the vanilla sign model/texture, swappable via
// config TaskStationModelAsset for final custom models per
// task type). F on the sign runs the task press exactly
// once (WorldBridge dedupes against the F input action).
// Stations where Alayna placed a sign block herself
// (/haywiretask sign) get no second model — the placed
// block carries the same hint + Use. A second bug hid
// underneath the first: the language file name is the key
// prefix, so haywire.lang entries never resolved the
// server.* hint key — see Server/Languages/en-US/server.lang.
//
// LIFECYCLE: spawn at scramble start (animals are on the farm
// and can find stations; pressing F there during scramble gets
// the "tasks are locked" hint), remove a station's marker when
// that station completes, remove all at match end and shutdown.
// Honest limit: some marker components have save codecs, so a
// hard server crash mid-match might leave an invisible marker
// in the world save at a station point (same class of risk as
// dummy NPC bodies). Normal match end / shutdown removes them.
//
// THREADING: entity changes run on the world thread via
// world.execute(), the same rule as DummySpawner.
public final class StationMarkers {

    // The hint text key (see Server/Languages/en-US/server.lang):
    // "BREAK IT [{key}]" — {key} becomes the player's interact
    // binding, F by default, matching Haywire_Press.
    static final String HINT_KEY = "server.haywire.hint.task";

    // The Use root (Server/Item/RootInteractions/Haywire/
    // Haywire_TaskUse.json) -> HaywireTaskInteraction.TaskUse:
    // F on the sign counts as one skill-check press.
    static final String USE_ROOT = "Haywire_TaskUse";

    private final GameConfig config;
    private final Consumer<String> log;
    private boolean warnedBadModel;

    // Static lookup for HaywireTaskInteraction (the engine
    // creates interaction instances itself): which station a
    // sign entity / placed sign block belongs to.
    private static final Map<Integer, Ref<EntityStore>> ENTITY_BY_STATION =
            new ConcurrentHashMap<>();
    private static volatile List<TaskManager.StationView> knownStations = List.of();

    // station slot -> its marker entity and world, for removal.
    private final Map<Integer, Ref<EntityStore>> markers = new HashMap<>();
    private World markerWorld;

    // Bumped on every spawn/clear, so a queued spawn that runs
    // after a clear (match ended very quickly) does not leak
    // markers into the lobby.
    private int generation;

    public StationMarkers(GameConfig config, Consumer<String> log) {
        this.config = config;
        this.log = log;
    }

    // Which station slot a sign entity belongs to, or -1.
    public static int stationIndexForEntity(Ref<EntityStore> ref) {
        if (ref == null) {
            return -1;
        }
        for (Map.Entry<Integer, Ref<EntityStore>> entry : ENTITY_BY_STATION.entrySet()) {
            Ref<EntityStore> known = entry.getValue();
            if (known != null && known.getStore() == ref.getStore()
                    && known.getIndex() == ref.getIndex()) {
                return entry.getKey();
            }
        }
        return -1;
    }

    // Which station a placed sign block belongs to: nearest
    // known station to the block centre within 2 blocks, else -1.
    public static int stationIndexNearBlock(int blockX, int blockY, int blockZ) {
        double centreX = blockX + 0.5;
        double centreZ = blockZ + 0.5;
        int best = -1;
        double bestDistance = 2.0;
        for (TaskManager.StationView station : knownStations) {
            double dx = station.x() - centreX;
            double dy = station.y() - blockY;
            double dz = station.z() - centreZ;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = station.index();
            }
        }
        return best;
    }

    // Spawn a marker at every ACTIVE station, on the farm world.
    // Inactive stations (beyond the scaling table) get none —
    // aiming at one should not promise a task that is not live.
    // A marker that fails to spawn must never break the match:
    // log it and carry on (the station still works by standing
    // in its circle and pressing F, as before).
    public void spawnAll(World world, List<TaskManager.StationView> stations) {
        clearAll();
        if (world == null || stations == null) {
            knownStations = List.of();
            return;
        }
        knownStations = List.copyOf(stations);
        markerWorld = world;
        int spawnGeneration = ++generation;
        // Active stations only; a station with a placed sign
        // block already has its sign in the world.
        List<TaskManager.StationView> active = stations.stream()
                .filter(TaskManager.StationView::active)
                .filter(station -> !station.hasSign())
                .toList();
        long placedSigns = stations.stream()
                .filter(TaskManager.StationView::active)
                .filter(TaskManager.StationView::hasSign)
                .count();
        world.execute(() -> {
            if (spawnGeneration != generation) {
                return;
            }
            Model model = stationModel();
            int spawned = 0;
            for (TaskManager.StationView station : active) {
                try {
                    EntityStore entityStore = world.getEntityStore();
                    Store<EntityStore> store = entityStore.getStore();
                    Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
                    holder.addComponent(TransformComponent.getComponentType(),
                            new TransformComponent(
                                    new Vector3d(station.x(), station.y(), station.z()),
                                    new Rotation3f()));
                    if (model != null) {
                        holder.addComponent(ModelComponent.getComponentType(),
                                new ModelComponent(model));
                    }
                    // Aim box: the model's own box, else a
                    // 1-wide 1.6-tall column from the ground.
                    Box box = model == null || model.getBoundingBox() == null
                            ? new Box(-0.5, 0, -0.5, 0.5, 1.6, 0.5)
                            : model.getBoundingBox();
                    holder.addComponent(BoundingBox.getComponentType(),
                            new BoundingBox(box));
                    holder.addComponent(UUIDComponent.getComponentType(),
                            UUIDComponent.randomUUID());
                    holder.addComponent(NetworkId.getComponentType(),
                            new NetworkId(entityStore.takeNextNetworkId()));
                    holder.addComponent(PropComponent.getComponentType(),
                            PropComponent.get());
                    Interactions interactions = new Interactions();
                    interactions.setInteractionId(InteractionType.Use, USE_ROOT);
                    interactions.setInteractionHint(HINT_KEY);
                    holder.addComponent(Interactions.getComponentType(), interactions);
                    holder.addComponent(Interactable.getComponentType(),
                            Interactable.INSTANCE);
                    Ref<EntityStore> ref = store.addEntity(holder, AddReason.SPAWN);
                    markers.put(station.index(), ref);
                    ENTITY_BY_STATION.put(station.index(), ref);
                    spawned++;
                } catch (RuntimeException error) {
                    log.accept("Haywire: could not spawn the sign for task station "
                            + station.index() + " \"" + station.name() + "\": " + error
                            + " (the station still works without the sign).");
                }
            }
            log.accept("Haywire: task signs up at " + spawned + " active station(s)"
                    + (placedSigns > 0
                            ? " (" + placedSigns + " station(s) already have a placed sign block)"
                            : "")
                    + " — aim at a sign to see the BREAK IT prompt, press F on it to press the skill-check.");
        });
    }

    // The sign model from config (default Haywire_TaskSign).
    // Null (logged once) when the id does not exist — signs
    // then spawn model-less rather than breaking the match.
    private Model stationModel() {
        String assetId = config.taskStationModelAsset == null
                ? "" : config.taskStationModelAsset.trim();
        if (assetId.isEmpty()) {
            return null;
        }
        try {
            ModelAsset asset = ModelAsset.getAssetMap().getAsset(assetId);
            if (asset == null) {
                if (!warnedBadModel) {
                    warnedBadModel = true;
                    log.accept("Haywire: task station model asset '" + assetId
                            + "' does not exist — check TaskStationModelAsset in config.json. "
                            + "Stations still work; they just have no sign model.");
                }
                return null;
            }
            return Model.createScaledModel(asset, 1.0f);
        } catch (RuntimeException error) {
            if (!warnedBadModel) {
                warnedBadModel = true;
                log.accept("Haywire: could not load task station model '" + assetId + "': " + error);
            }
            return null;
        }
    }

    // Remove one station's marker (it completed — aiming at a
    // finished station should not promise another task).
    // Idempotent: removing twice, or a station with no marker,
    // is a quiet no-op.
    public void remove(int stationIndex) {
        ENTITY_BY_STATION.remove(stationIndex);
        Ref<EntityStore> ref = markers.remove(stationIndex);
        World world = markerWorld;
        if (ref == null || world == null) {
            return;
        }
        world.execute(() -> removeNow(ref));
    }

    // Remove every marker (match end / shutdown). Removals are
    // queued on the world thread, like DummySpawner.clearAll.
    public void clearAll() {
        generation++;
        ENTITY_BY_STATION.clear();
        if (markers.isEmpty()) {
            return;
        }
        Map<Integer, Ref<EntityStore>> copy = new HashMap<>(markers);
        markers.clear();
        World world = markerWorld;
        if (world == null) {
            return;
        }
        for (Ref<EntityStore> ref : copy.values()) {
            world.execute(() -> removeNow(ref));
        }
        log.accept("Haywire: removed " + copy.size() + " task sign(s).");
    }

    private void removeNow(Ref<EntityStore> ref) {
        try {
            if (ref != null && ref.isValid()) {
                ref.getStore().removeEntity(ref, RemoveReason.REMOVE);
            }
        } catch (RuntimeException error) {
            log.accept("Haywire: could not remove a task sign: " + error);
        }
    }
}
