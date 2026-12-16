package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.UUID;
import java.util.function.Consumer;

// HaywireClickInteraction — the farmer's left/right mouse clicks.
//
// BEGINNER NOTE — what is this file?
// Left-click (Primary) grabs, right-click (Secondary) drops.
// There is NO mouse-button keycode for server input actions in
// 0.8.0 (the InputKey enum has no mouse values — verified in
// the JAR), and PlayerMouseButtonEvent only fires with a
// visible cursor, so neither of those can see a click in
// normal play. What DOES work is an interaction: the farmer's
// own entity carries an Interactions component whose Primary
// and Secondary ids WorldBridge sets to Haywire_Grab /
// Haywire_Drop for the match (an entity's own Interactions
// override its held item's — the pattern EntitysRealm uses
// for its dying-survivor clicks and right-click item drop,
// reimplemented here). The engine then runs the matching
// interaction class below on each click, whatever the farmer
// holds, with no PvP needed — so dummy chickens can be
// click-grabbed too. Q/G stay as fallbacks.
//
// HOW IT IS WIRED UP: HaywirePlugin registers both classes
// with getCodecRegistry(Interaction.CODEC), and the asset pack
// carries the root-interaction + interaction JSON pairs under
// Server/Item/RootInteractions/Haywire/ and
// Server/Item/Interactions/Haywire/. The interaction classes
// are created by the engine from those assets, so they cannot
// take constructor arguments — the plugin hands them their
// callbacks through the static setters below instead.
public abstract class HaywireClickInteraction extends SimpleInstantInteraction {

    // Who to tell about a click. Set once by HaywirePlugin at
    // startup (WorldBridge.clickGrab / clickDrop). Static
    // because the engine creates interaction instances itself.
    private static volatile Consumer<UUID> grabHandler;
    private static volatile Consumer<UUID> dropHandler;

    // Diagnostic: log the first few clicks of each kind, so a
    // live test can prove the click path fires at all.
    private static int grabClicksLogged = 0;
    private static int dropClicksLogged = 0;
    private static Consumer<String> log = message -> { };

    protected HaywireClickInteraction() {
    }

    // Called by HaywirePlugin once the world bridge exists.
    public static void setHandlers(Consumer<UUID> grab, Consumer<UUID> drop, Consumer<String> logger) {
        grabHandler = grab;
        dropHandler = drop;
        if (logger != null) {
            log = logger;
        }
    }

    // A click happened. Work out who clicked, then defer the
    // real work to the world thread (the same deferral
    // EntitysRealm's drop interaction uses: an interaction
    // chain must never lose its item part-way through, and
    // world changes belong on the world thread).
    @Override
    protected void firstRun(@Nonnull InteractionType type, @Nonnull InteractionContext context,
                            @Nonnull CooldownHandler cooldown) {
        Ref<EntityStore> ref = context.getEntity();
        if (ref == null || !ref.isValid()) {
            return;
        }
        Store<EntityStore> store = ref.getStore();
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        if (playerRef == null) {
            return;
        }
        UUID playerId = playerRef.getUuid();
        boolean grab = type == InteractionType.Primary;
        if (grab && grabClicksLogged < 5) {
            grabClicksLogged++;
            log.accept("Haywire: left-click grab interaction seen #" + grabClicksLogged
                    + " from " + playerRef.getUsername()
                    + " (if this never appears, mouse clicks are not reaching Haywire).");
        }
        if (!grab && dropClicksLogged < 5) {
            dropClicksLogged++;
            log.accept("Haywire: right-click drop interaction seen #" + dropClicksLogged
                    + " from " + playerRef.getUsername() + ".");
        }
        Consumer<UUID> handler = grab ? grabHandler : dropHandler;
        if (handler == null) {
            return;
        }
        if (store.getExternalData().getWorld().isAlive()) store.getExternalData().getWorld().execute(() -> {
            try {
                handler.accept(playerId);
            } catch (RuntimeException error) {
                log.accept("Haywire: a mouse click could not be handled: " + error);
            }
        });
    }

    // Nothing for the client to predict: the server grabs/drops.
    @Override
    protected void simulateFirstRun(@Nonnull InteractionType type, @Nonnull InteractionContext context,
                                    @Nonnull CooldownHandler cooldown) {
    }

    // Left-click: grab the nearest free animal (same as Q).
    public static final class Grab extends HaywireClickInteraction {
        public static final String ID = "Haywire_Grab";
        public static final BuilderCodec<Grab> CODEC = BuilderCodec
                .builder(Grab.class, Grab::new, SimpleInstantInteraction.CODEC)
                .build();

        public Grab() {
        }
    }

    // Right-click: put the carried animal down (same as G).
    public static final class Drop extends HaywireClickInteraction {
        public static final String ID = "Haywire_Drop";
        public static final BuilderCodec<Drop> CODEC = BuilderCodec
                .builder(Drop.class, Drop::new, SimpleInstantInteraction.CODEC)
                .build();

        public Drop() {
        }
    }
}
