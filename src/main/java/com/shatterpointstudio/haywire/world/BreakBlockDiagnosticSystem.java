package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.game.HaywireGame;
import org.joml.Vector3i;

import javax.annotation.Nonnull;
import java.util.function.Consumer;

// BreakBlockDiagnosticSystem — capped log for a live bug.
// =======================================================
// Alayna (2026-12-11): "when i try to break blocks, that it
// seems to be breaking random blocks around the chicken pad."
// No Haywire code breaks blocks: the only block writes are
// temporary task signs (empty cell only, removed only if
// still the Haywire sign) and the pen gate state/rotation.
// The most evidenced suspect is a stale farmer Primary-click
// override replacing normal breaking in the lobby, which
// WorldBridge.clearStaleFarmerClicks now removes. This
// system only OBSERVES BreakBlockEvent (verified in the
// 0.8.1 JAR: getTargetBlock/getBlockType/getItemInHand) and
// logs the first few breaks near the animal pad, so a
// retest log shows exactly which block the engine broke,
// where the player stood, and what they held. It never
// cancels or retargets a break.
public final class BreakBlockDiagnosticSystem
        extends EntityEventSystem<EntityStore, BreakBlockEvent> {

    private static final int MAX_LOGGED = 20;
    private static final double NEAR_PAD_BLOCKS = 12.0;

    private final HaywireGame game;
    private final Consumer<String> log;
    private int logged;

    public BreakBlockDiagnosticSystem(HaywireGame game, Consumer<String> log) {
        super(BreakBlockEvent.class);
        this.game = game;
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
                       @Nonnull BreakBlockEvent event) {
        try {
            if (logged >= MAX_LOGGED) {
                return;
            }
            Vector3i target = event.getTargetBlock();
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (target == null || player == null) {
                return;
            }
            double padX = game.getGameConfig().lobbyAnimalPadX;
            double padZ = game.getGameConfig().lobbyAnimalPadZ;
            double dx = target.x() + 0.5 - padX;
            double dz = target.z() + 0.5 - padZ;
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance > NEAR_PAD_BLOCKS) {
                return;
            }
            logged++;
            org.joml.Vector3d pos = player.getTransform().getPosition();
            log.accept("Haywire block-break diagnostic #" + logged + ": "
                    + player.getUsername() + " broke '"
                    + (event.getBlockType() == null ? "?" : event.getBlockType().getId())
                    + "' at (" + target.x() + ", " + target.y() + ", " + target.z() + ")"
                    + ", player at (" + pos.x() + ", " + pos.y() + ", " + pos.z() + ")"
                    + ", holding " + (event.getItemInHand() == null
                            ? "nothing" : event.getItemInHand().getItemId())
                    + ", state " + game.getState()
                    + ", " + distance + " blocks from the animal pad.");
        } catch (RuntimeException error) {
            log.accept("Haywire: block-break diagnostic failed: " + error);
        }
    }
}
