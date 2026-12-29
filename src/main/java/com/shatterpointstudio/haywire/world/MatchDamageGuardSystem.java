package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.function.Consumer;

// MatchDamageGuardSystem — nobody dies in Haywire.
// =====================================================
// There is no death design in Barn Escape: no health
// loss, no respawn, no default-player body in the farm.
// Match invulnerability alone was not enough — the
// Invulnerable component is lost in the world transfer
// into the farm copy (Adventure carries over, the
// component does not), so Alayna took fall damage and
// died in the instance on 2026-12-28, respawning as a
// default human with the morph cleared by the engine's
// respawn systems. WorldBridge re-asserts Invulnerable
// on arrival; this guard is the hard guarantee behind
// it: every Damage event aimed at a match player (or
// one still locked by a match on the return trip) is
// cancelled outright, whatever the cause — fall, fire,
// drowning, a stray weapon hit. Lobby/editor players
// are untouched.
public final class MatchDamageGuardSystem
        extends EntityEventSystem<EntityStore, Damage> {

    private final MatchRegistry registry;
    private final Consumer<String> log;
    private int failuresLogged;

    public MatchDamageGuardSystem(MatchRegistry registry, Consumer<String> log) {
        super(Damage.class);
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
                       @Nonnull Damage event) {
        try {
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player != null && registry.isDamageProtected(
                    player.getUuid().toString())) {
                event.setCancelled(true);
            }
        } catch (RuntimeException error) {
            if (failuresLogged < 5) {
                failuresLogged++;
                log.accept("Haywire: match damage guard failed: " + error);
            }
        }
    }
}
