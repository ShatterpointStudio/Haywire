package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.event.events.ecs.RespawnEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.function.Consumer;

// MatchRespawnSystem — respawn safety net.
// =====================================================
// Nobody should die in a match (MatchDamageGuardSystem
// cancels all match damage), but if a death ever slips
// through — a cause that bypasses the Damage event, a
// future mechanic — the engine respawn clears entity
// effects, which strips the animal morph and drops a
// default human body in the farm (live 2026-12-28).
// This system spots a match player's respawn and hands
// it to their match bridge, which puts them back at
// their role spawn, re-morphs animals, re-locks the
// camera, and re-asserts invulnerability. The respawn
// itself is never cancelled: a cancelled respawn could
// leave a dead body stuck in the match.
public final class MatchRespawnSystem
        extends EntityEventSystem<EntityStore, RespawnEvent> {

    private final MatchRegistry registry;
    private final Consumer<String> log;
    private int failuresLogged;

    public MatchRespawnSystem(MatchRegistry registry, Consumer<String> log) {
        super(RespawnEvent.class);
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
                       @Nonnull RespawnEvent event) {
        try {
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player != null) {
                registry.onMatchRespawn(player.getUuid().toString());
            }
        } catch (RuntimeException error) {
            if (failuresLogged < 5) {
                failuresLogged++;
                log.accept("Haywire: match respawn restore failed: " + error);
            }
        }
    }
}
