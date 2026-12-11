package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.entity.component.PropComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.modules.interaction.Interactions;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.game.TaskManager;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    // The hint text key (see Server/Languages/en-US/haywire.lang):
    // "BREAK IT [{key}]" — {key} becomes the player's interact
    // binding, F by default, matching Haywire_Press.
    static final String HINT_KEY = "server.haywire.hint.task";

    // The no-op Use root (Server/Item/RootInteractions/Haywire/
    // Haywire_TaskUse.json). It must exist so aiming + F has a
    // Use to run; it must do nothing so the skill-check press
    // (the input action) is the only thing that counts.
    static final String USE_ROOT = "Haywire_TaskUse";

    private final Consumer<String> log;

    // station slot -> its marker entity and world, for removal.
    private final Map<Integer, Ref<EntityStore>> markers = new HashMap<>();
    private World markerWorld;

    // Bumped on every spawn/clear, so a queued spawn that runs
    // after a clear (match ended very quickly) does not leak
    // markers into the lobby.
    private int generation;

    public StationMarkers(Consumer<String> log) {
        this.log = log;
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
            return;
        }
        markerWorld = world;
        int spawnGeneration = ++generation;
        List<TaskManager.StationView> active = stations.stream()
                .filter(TaskManager.StationView::active)
                .toList();
        world.execute(() -> {
            if (spawnGeneration != generation) {
                return;
            }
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
                    // A 1-block-wide, 1.6-tall column at the
                    // station centre: what the crosshair aims at.
                    // Station positions are feet on open ground,
                    // so the box rises from the ground.
                    holder.addComponent(BoundingBox.getComponentType(),
                            new BoundingBox(new Box(-0.5, 0, -0.5, 0.5, 1.6, 0.5)));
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
                    // Deliberately NO ModelComponent: invisible.
                    Ref<EntityStore> ref = store.addEntity(holder, AddReason.SPAWN);
                    markers.put(station.index(), ref);
                    spawned++;
                } catch (RuntimeException error) {
                    log.accept("Haywire: could not spawn the hover-prompt marker for task station "
                            + station.index() + " \"" + station.name() + "\": " + error
                            + " (the station still works without the prompt).");
                }
            }
            log.accept("Haywire: task hover prompts up at " + spawned
                    + " active station(s) — aim at a station centre to see the prompt.");
        });
    }

    // Remove one station's marker (it completed — aiming at a
    // finished station should not promise another task).
    // Idempotent: removing twice, or a station with no marker,
    // is a quiet no-op.
    public void remove(int stationIndex) {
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
        log.accept("Haywire: removed " + copy.size() + " task hover-prompt marker(s).");
    }

    private void removeNow(Ref<EntityStore> ref) {
        try {
            if (ref != null && ref.isValid()) {
                ref.getStore().removeEntity(ref, RemoveReason.REMOVE);
            }
        } catch (RuntimeException error) {
            log.accept("Haywire: could not remove a task hover-prompt marker: " + error);
        }
    }
}
