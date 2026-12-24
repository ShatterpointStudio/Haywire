package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.event.events.ecs.UseEntityEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.UUID;
import java.util.function.Consumer;

// SelectorUseSystem — F / right-click on a lobby selector animal.
// ================================================================
// UseEntityEvent is the engine's "player used an entity" ECS
// event (verified in the 0.8.3 JAR: InteractionType + context +
// target entity, Pre is cancellable). When the target is one of
// Haywire's selector bodies, the pick is recorded and the event
// is cancelled so vanilla does nothing else with the click.
//
// HONEST LIMIT: whether F/right-click on an NPC with no
// interactions component actually raises UseEntityEvent is a
// live check (first selector test). That is why WorldBridge also
// has an F-press aim fallback (press F while pointing at a
// selector) and /haywire animal select exists — the pick works
// even if this event never fires, and the log line below proves
// which path fired.
public final class SelectorUseSystem
        extends EntityEventSystem<EntityStore, UseEntityEvent.Pre> {

    private final MatchRegistry registry;
    private final Consumer<String> log;
    private int clicksLogged = 0;

    public SelectorUseSystem(MatchRegistry registry, Consumer<String> log) {
        super(UseEntityEvent.Pre.class);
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
                       @Nonnull UseEntityEvent.Pre event) {
        try {
            InteractionType type = event.getInteractionType();
            if (type != InteractionType.Use && type != InteractionType.Secondary) {
                return;
            }
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            Ref<EntityStore> target = event.getTargetEntity();
            if (player == null || target == null || !target.isValid()) {
                return;
            }
            UUIDComponent uuid = target.getStore().getComponent(
                    target, UUIDComponent.getComponentType());
            if (uuid == null) {
                return;
            }
            UUID targetUuid = uuid.getUuid();
            if (registry.lobbyBridge().selectorTypeOf(targetUuid) == null) {
                return; // Not a selector animal: vanilla click, untouched.
            }
            event.setCancelled(true);
            if (clicksLogged < 5) {
                clicksLogged++;
                log.accept("Haywire: selector click seen via UseEntityEvent ("
                        + type + ") from " + player.getUsername() + ".");
            }
            registry.selectorUse(player.getUuid(), targetUuid);
        } catch (RuntimeException error) {
            log.accept("Haywire: selector click handling failed: " + error);
        }
    }
}
