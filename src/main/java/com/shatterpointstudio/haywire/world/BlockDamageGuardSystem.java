package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.function.Consumer;

// BlockDamageGuardSystem — no block-breaking progress.
// =====================================================
// Alayna (2026-12-28): adventure mode, block breaking
// disabled except specific tasks. Cancelling only the
// final BreakBlockEvent would still let cracks/progress
// build up and then snap back, so the damage step itself
// is cancelled for anyone BlockEditPolicy refuses: match
// players (operator included) and non-operators anywhere.
// Operators outside a match (lobby building, template
// instance edit) are untouched. No current task allows
// breaking; a future break-a-block task must wire its
// exact player/target/window allowance through
// MatchRegistry.mayEditBlocks(player, true) here and in
// the break/place systems — never a blanket match allow.
public final class BlockDamageGuardSystem
        extends EntityEventSystem<EntityStore, DamageBlockEvent> {

    private final MatchRegistry registry;
    private final Consumer<String> log;
    private int failuresLogged;

    public BlockDamageGuardSystem(MatchRegistry registry, Consumer<String> log) {
        super(DamageBlockEvent.class);
        this.registry = registry;
        this.log = log;
    }

    @Override
    public Query<EntityStore> getQuery() {
        return PlayerRef.getComponentType();
    }

    @Override
    public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                       @Nonnull Store<EntityStore> store,
                       @Nonnull CommandBuffer<EntityStore> commandBuffer,
                       @Nonnull DamageBlockEvent event) {
        try {
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player != null && !registry.mayEditBlocks(player, false)) {
                event.setCancelled(true);
            }
        } catch (RuntimeException error) {
            if (failuresLogged < 5) {
                failuresLogged++;
                log.accept("Haywire: block-damage guard failed: " + error);
            }
        }
    }
}
