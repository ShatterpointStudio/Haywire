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
import java.util.function.BiConsumer;
import java.util.function.Consumer;

// HaywireTaskInteraction — using a task sign / pen gate.
// ========================================================
// BEGINNER NOTE — what is this file?
// Task stations are under-construction signs now (Alayna,
// 2026-12-11), and the pen is a hardwood gate. Aiming at one
// shows a hover prompt ("BREAK IT [F]" / "HOLD TO RESCUE
// [F]"), and pressing F (Use) on it runs the interaction
// below — the same custom-interaction pattern as the
// farmer's mouse clicks (HaywireClickInteraction).
//
// TASK SIGN, right-click (Secondary, Haywire_TaskActivate):
// START working the station (animal) or mess it up (farmer),
// DbD-style (Alayna, 2026-12-11). Aiming at the sign is what
// fires it — that is the point: activatable things respond
// to pointing at them, not to standing near them.
//
// TASK SIGN, F (Use): counts as ONE skill-check press while
// working the station. Careful: F is
// both the vanilla Use key AND the Haywire_Press input
// action, so one physical press can fire BOTH paths.
// WorldBridge dedupes task presses per player (a second
// press within a fraction of a second is the same press),
// so aiming at the sign can never turn a good hit into a
// miss. Future task types plug in here: the handler gets
// the station index, so a different station sign can trigger
// a different minigame later (final release).
//
// PEN GATE: in a MATCH, Use deliberately does nothing —
// rescue is holding F at the coop for 5 seconds, and a Use
// tap must not reset/double-count that hold or swing the
// gate. In the LOBBY, Use toggles the gate open/shut like a
// vanilla gate (Alayna, 2026-12-11: "I cant open it like a
// normal gate. it does nothing when i interact with it" —
// our PenUse had replaced the vanilla Door interaction).
public abstract class HaywireTaskInteraction extends SimpleInstantInteraction {

    // (player, stationIndex or -1 when unknown) — set by
    // HaywirePlugin. Static because the engine creates
    // interaction instances itself from the asset JSON.
    private static volatile BiConsumer<UUID, Integer> taskUseHandler;
    private static volatile BiConsumer<UUID, Integer> taskActivateHandler;
    private static volatile Consumer<UUID> penUseHandler;
    private static volatile Consumer<UUID> exitUseHandler;
    private static volatile Consumer<String> log = message -> { };
    private static int taskUsesLogged = 0;
    private static int taskActivatesLogged = 0;
    private static int penUsesLogged = 0;

    protected HaywireTaskInteraction() {
    }

    public static void setHandlers(BiConsumer<UUID, Integer> taskUse,
                                   BiConsumer<UUID, Integer> taskActivate,
                                   Consumer<UUID> penUse,
                                   Consumer<UUID> exitUse,
                                   Consumer<String> logger) {
        taskUseHandler = taskUse;
        taskActivateHandler = taskActivate;
        penUseHandler = penUse;
        exitUseHandler = exitUse;
        if (logger != null) {
            log = logger;
        }
    }

    // Which station does this Use belong to? Task signs are
    // BLOCKS (placed by Alayna, or temporary ones placed by
    // StationMarkers for the match), so the target block
    // position maps to the nearest station. -1 = unknown, and
    // WorldBridge then falls back to "station the player is
    // standing at".
    private int stationIndexOf(InteractionContext context) {
        if (context.getTargetBlock() != null) {
            return StationMarkers.stationIndexNearBlock(
                    context.getTargetBlock().x, context.getTargetBlock().y, context.getTargetBlock().z);
        }
        return -1;
    }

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
        if (this instanceof PenUse || this instanceof ExitUse) {
            // Capped diagnostic (Alayna, 2026-12-12: F on the
            // lobby gate did nothing, no log at all — this
            // line proves whether PenUse fired; its absence
            // means the block Use never reached Haywire).
            if (penUsesLogged < 10) {
                penUsesLogged++;
                log.accept("Haywire: pen gate Use seen #" + penUsesLogged
                        + " from " + playerRef.getUsername()
                        + " (target block " + context.getTargetBlock() + ").");
            }
            Consumer<UUID> handler = this instanceof ExitUse ? exitUseHandler : penUseHandler;
            if (handler != null) {
                if (store.getExternalData().getWorld().isAlive()) store.getExternalData().getWorld().execute(() -> {
                    try {
                        handler.accept(playerId);
                    } catch (RuntimeException error) {
                        log.accept("Haywire: a pen gate interaction could not be handled: " + error);
                    }
                });
            }
            return;
        }
        int stationIndex = stationIndexOf(context);
        boolean activate = this instanceof TaskActivate;
        BiConsumer<UUID, Integer> handler = activate ? taskActivateHandler : taskUseHandler;
        if (handler == null) {
            return;
        }
        // Separate capped counters: five F/Use presses must
        // never hide whether right-click activation fired
        // (live, 2026-12-11: Use reached #5, right-click was
        // silent, and a shared counter would have hidden it).
        if (activate ? taskActivatesLogged < 10 : taskUsesLogged < 5) {
            int seen = activate ? ++taskActivatesLogged : ++taskUsesLogged;
            log.accept("Haywire: task sign " + (activate ? "right-click" : "Use")
                    + " seen #" + seen + " from "
                    + playerRef.getUsername() + " (station " + stationIndex + ").");
        }
        if (store.getExternalData().getWorld().isAlive()) store.getExternalData().getWorld().execute(() -> {
            try {
                handler.accept(playerId, stationIndex);
            } catch (RuntimeException error) {
                log.accept("Haywire: a task sign interaction could not be handled: " + error);
            }
        });
    }

    @Override
    protected void simulateFirstRun(@Nonnull InteractionType type, @Nonnull InteractionContext context,
                                    @Nonnull CooldownHandler cooldown) {
    }

    // F on a task sign: one skill-check press.
    public static final class TaskUse extends HaywireTaskInteraction {
        public static final String ID = "Haywire_TaskUse";
        public static final BuilderCodec<TaskUse> CODEC = BuilderCodec
                .builder(TaskUse.class, TaskUse::new, SimpleInstantInteraction.CODEC)
                .build();

        public TaskUse() {
        }
    }

    // Right-click on a task sign: start working / mess it up.
    public static final class TaskActivate extends HaywireTaskInteraction {
        public static final String ID = "Haywire_TaskActivate";
        public static final BuilderCodec<TaskActivate> CODEC = BuilderCodec
                .builder(TaskActivate.class, TaskActivate::new, SimpleInstantInteraction.CODEC)
                .build();

        public TaskActivate() {
        }
    }

    // F on exit gate: setup swing check only; match tap does
    // nothing (hold F opens permanently, farmer cannot close).
    public static final class ExitUse extends HaywireTaskInteraction {
        public static final String ID = "Haywire_ExitUse";
        public static final BuilderCodec<ExitUse> CODEC = BuilderCodec
                .builder(ExitUse.class, ExitUse::new, SimpleInstantInteraction.CODEC)
                .build();
        public ExitUse() {}
    }

    // F on the pen gate: lobby toggles it; match = rescue hold only.
    public static final class PenUse extends HaywireTaskInteraction {
        public static final String ID = "Haywire_PenUse";
        public static final BuilderCodec<PenUse> CODEC = BuilderCodec
                .builder(PenUse.class, PenUse::new, SimpleInstantInteraction.CODEC)
                .build();

        public PenUse() {
        }
    }
}
