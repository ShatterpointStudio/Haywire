package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.builtin.mounts.MountedComponent;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.dependency.SystemGroupDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSystems;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.Set;

// CarryRotationSystem — carried chicken rotation, in phase.
// ==========================================================
// BEGINNER NOTE — why does this file exist?
// The chicken used to get its rotation from a 25 ms timer
// (WorldBridge.carryTick). Alayna could feel a slight lag
// while turning, and the cause turned out to be PHASE, not
// rate: the world ticks 30 times a second, and a timer write
// queued with world.execute() is consumed BEFORE the tick's
// ECS systems run — so it read the farmer's body yaw from the
// END of the previous tick, then player input applied the
// farmer's newer yaw in the same tick, and the tracker sent
// the new farmer yaw alongside a one-tick-stale chicken.
// Exactly one world tick (~33 ms) behind, every tick, no
// matter how fast the timer ran.
//
// This system runs INSIDE the tick instead, ordered:
//   AFTER  PlayerSystems.ProcessPlayerInput
//          (farmer body yaw for this tick is now applied)
//   BEFORE EntityTrackerSystems.QUEUE_UPDATE_GROUP
//          (tracker has not queued this tick's updates yet)
// So the chicken yaw written here is queued and sent in the
// SAME tick and packet batch as the farmer's own new body
// yaw. Body yaw only — never head (Alayna, 2026-12-11: "we
// dont want the rotation of the chicken tied to the head at
// all, we want it to stay solid in the arms of the farmer").
// No prediction/lead: that would put the chicken AHEAD of
// the arms when a turn stops. No anchor node: unverifiable
// node names, and it would drop the tuned carry offset.
//
// Ordering APIs verified in the 0.8.0 JAR (ISystem
// getDependencies, SystemDependency, SystemGroupDependency;
// vanilla MountSystems.HandleMountInput orders itself BEFORE
// ProcessPlayerInput the same way). If registration fails
// (load-order surprise), HaywirePlugin catches it and the
// 25 ms timer sync stays on as the fallback — today's
// behaviour, slight lag and all, never a broken plugin.
public final class CarryRotationSystem extends EntityTickingSystem<EntityStore> {

    // Concurrent matches: the registry offers each mounted pair
    // to every live match bridge; only the owning match's bridge
    // recognises its own farmer+animal and syncs.
    private final MatchRegistry registry;

    public CarryRotationSystem(MatchRegistry registry) {
        this.registry = registry;
    }

    // Only mounted entities: in practice the carried animal
    // (plus any vanilla rider, which WorldBridge ignores —
    // it checks the pair is Haywire's farmer + animal).
    @Override
    public Query<EntityStore> getQuery() {
        return Query.and(MountedComponent.getComponentType(),
                TransformComponent.getComponentType());
    }

    @Override
    public Set<Dependency<EntityStore>> getDependencies() {
        return Set.of(
                new SystemDependency<>(Order.AFTER, PlayerSystems.ProcessPlayerInput.class),
                new SystemGroupDependency<>(Order.BEFORE, EntityTrackerSystems.QUEUE_UPDATE_GROUP));
    }

    @Override
    public void tick(float dt, int index, ArchetypeChunk<EntityStore> chunk,
                     Store<EntityStore> store, CommandBuffer<EntityStore> commandBuffer) {
        try {
            MountedComponent mounted = chunk.getComponent(index, MountedComponent.getComponentType());
            if (mounted == null || mounted.getMountedToEntity() == null) {
                return;
            }
            Ref<EntityStore> animalEntity = chunk.getReferenceTo(index);
            registry.ecsSyncCarryRotation(store, mounted.getMountedToEntity(), animalEntity);
        } catch (RuntimeException ignored) {
            // Next tick tries again; rotation must never break
            // the world tick.
        }
    }
}
