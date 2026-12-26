package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.interaction.event.InteractionChainStartEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

// CowActionAnimationSystem — cow dig/use/activate animation.
// ===========================================================
// Alayna, 2026-12-26: the vanilla player dig/use/activate
// animation does not transfer to the cow model — it whips the
// cow's whole body around. She asked for the cow's own hurt
// animation instead.
//
// WHY THIS SHAPE: animal models have no Dig/Use animation set
// (the chicken's set list logged live 2026-12-15 has Hurt,
// Idle, Walk, Eat... but no Dig/Use/Attack). The whip is the
// player item-animation clip (InteractionEffects
// ItemPlayerAnimationsId) applied to cow bones. Haywire's own
// interactions carry no Effects, so there is no asset field to
// swap — the replacement has to happen when the action starts.
//
// InteractionChainStartEvent (verified in the 0.8.3 JAR:
// chain + context + InteractionType + root id) fires for every
// interaction chain. Primary = dig/left-click, Secondary =
// right-click activate (task sign), Use = F. For a player who
// is a COW animal in a live match (scramble/playing only), we
// play the cow model's Hurt set on AnimationSlot.Action — the
// slot item animations use (the farmer hold pose plays there)
// — so the server-sent Hurt clip replaces the swing clip on
// that slot for every viewer.
//
// SCOPE: cow only. Other animals and the farmer are untouched:
// the registry check requires the player to be in the match's
// animal list with type cow, so the farmer (whose animalTypeOf
// would default to chicken) can never match.
//
// HONEST LIMITS (live check decides): whether the Action-slot
// Hurt packet actually overwrites the client-predicted swing,
// and whether the Cow model really has a Hurt set (the set
// list is logged once if it does not). Throttled per player so
// holding dig cannot restart the clip every chain fork.
public final class CowActionAnimationSystem
        extends EntityEventSystem<EntityStore, InteractionChainStartEvent> {

    // Minimum gap between Hurt replays for one cow. Holding dig
    // forks repeated chains; restarting the clip on every fork
    // would hitch. 400 ms is about one swing.
    static final long REPLAY_THROTTLE_MS = 400;

    private final MatchRegistry registry;
    private final Consumer<String> log;
    private final Map<UUID, Long> lastPlayedMs = new HashMap<>();
    private boolean loggedSets = false;
    private int playsLogged = 0;

    public CowActionAnimationSystem(MatchRegistry registry, Consumer<String> log) {
        super(InteractionChainStartEvent.class);
        this.registry = registry;
        this.log = log;
    }

    @Override
    public Query<EntityStore> getQuery() {
        return PlayerRef.getComponentType();
    }

    // The three action types Alayna named: dig (Primary),
    // activate (Secondary), use (Use). Everything else —
    // abilities, pickup, collision, swap — is left alone.
    public static boolean isActionType(InteractionType type) {
        return type == InteractionType.Primary
                || type == InteractionType.Secondary
                || type == InteractionType.Use;
    }

    // Pick the hurt set from a model's real set names: exact
    // "Hurt" first, then any set containing "Hurt". Null when
    // the model has none — the cow then keeps the vanilla
    // swing and the log says why, never a guessed id.
    public static String chooseHurtSet(Set<String> setNames) {
        if (setNames == null) {
            return null;
        }
        if (setNames.contains("Hurt")) {
            return "Hurt";
        }
        for (String name : setNames) {
            if (name != null && name.contains("Hurt")) {
                return name;
            }
        }
        return null;
    }

    // Throttle decision, split out for the harness: play only
    // when at least REPLAY_THROTTLE_MS passed since the last
    // play for this player (or there was none).
    public static boolean shouldPlay(Long lastMs, long nowMs) {
        return lastMs == null || nowMs - lastMs >= REPLAY_THROTTLE_MS;
    }

    @Override
    public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                       @Nonnull Store<EntityStore> store,
                       @Nonnull CommandBuffer<EntityStore> commandBuffer,
                       @Nonnull InteractionChainStartEvent event) {
        try {
            if (!isActionType(event.getType())) {
                return;
            }
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player == null || !registry.isCowInPlay(player.getUuid().toString())) {
                return; // Not a cow in a live match: untouched.
            }
            long now = System.currentTimeMillis();
            if (!shouldPlay(lastPlayedMs.get(player.getUuid()), now)) {
                return;
            }
            Ref<EntityStore> ref = player.getReference();
            if (ref == null || !ref.isValid()) {
                return;
            }
            ModelComponent model = store.getComponent(ref, ModelComponent.getComponentType());
            if (model == null || model.getModel() == null) {
                return;
            }
            Set<String> sets = model.getModel().getAnimationSetMap().keySet();
            String hurt = chooseHurtSet(sets);
            if (hurt == null) {
                if (!loggedSets) {
                    loggedSets = true;
                    log.accept("Haywire: cow model has no Hurt animation set — "
                            + "dig/use keeps the vanilla swing. Sets: " + sets);
                }
                return;
            }
            lastPlayedMs.put(player.getUuid(), now);
            AnimationUtils.playAnimation(ref, AnimationSlot.Action, hurt, true, store);
            if (playsLogged < 5) {
                playsLogged++;
                log.accept("Haywire: cow " + event.getType()
                        + " animation replaced with " + hurt + " for "
                        + player.getUsername() + ".");
            }
        } catch (RuntimeException error) {
            log.accept("Haywire: cow action animation failed: " + error);
        }
    }
}
