package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.AimMath;
import com.shatterpointstudio.haywire.game.GameState;
import org.joml.Vector3d;
import org.joml.Vector3i;

import javax.annotation.Nonnull;
import java.util.function.Consumer;

// PlaceBlockDiagnosticSystem — capped log + far-place guard.
// ===========================================================
// Alayna (2026-12-11): as a morphed chicken, breaking and
// placing blocks acts as if the chicken is standing on the
// animal pad — facing north breaks blocks on the north side
// of the pad, south on the south side. It stopped after
// some unknown variable during testing and came back after
// a server reboot. Human third-person (V) outside a match
// is normal.
//
// No Haywire code breaks blocks. The diagnostic therefore
// logs BOTH position sources — the live entity
// TransformComponent and the PlayerRef copy — plus head
// look direction, pad and farm-spawn locations, role and
// match state, for the first breaks in a match and any
// break near the pad. If the entity position is at the pad
// while PlayerRef is at the farm (or vice versa), that
// names the stale origin; if both agree at the farm while
// the target is at the pad, the client's interaction ray
// origin is the stale piece.
//
// BANDAGE, labelled as such: during a match, a placement
// landing further than MaxBlockBreakReach (default 5) from
// the player's entity position is cancelled — nobody can
// legitimately break a block that far away, and it stops
// the pad-area damage. Near breaks are untouched, so a
// future break-blocks task still works. This guard was
// documented last build but never actually wired to
// cancel; it is now. Root-cause fix depends on what the
// enriched log shows on the next live test.
// ADVENTURE RULE (2026-12-28): block edits are refused
// for match players (operator included) and non-operators
// anywhere, via MatchRegistry.mayEditBlocks /
// BlockEditPolicy; operators outside a match build in the
// lobby and template editor. No current task allows
// breaking/placing; a future specific task must pass its
// exact allowance there. The far-place guard below stays
// as a second net for operator setup near a live match.
public final class PlaceBlockDiagnosticSystem
        extends EntityEventSystem<EntityStore, PlaceBlockEvent> {

    private static final int MAX_LOGGED = 30;
    private static final double NEAR_PAD_BLOCKS = 12.0;

    // Concurrent matches: guards apply only to a player inside
    // their OWN match; lobby/setup edits are untouched even
    // while matches run elsewhere.
    private final MatchRegistry registry;
    private final Consumer<String> log;
    private int logged;

    public PlaceBlockDiagnosticSystem(MatchRegistry registry, Consumer<String> log) {
        super(PlaceBlockEvent.class);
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
                       @Nonnull PlaceBlockEvent event) {
        try {
            Vector3i target = event.getTargetBlock();
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (target == null || player == null) {
                return;
            }
            GameConfig config = registry.config();
            MatchRegistry.MatchContext context =
                    registry.contextForPlayer(player.getUuid().toString());
            GameState state = context == null ? GameState.LOBBY : context.game().getState();
            boolean inMatch = context != null
                    && (state == GameState.SCRAMBLE || state == GameState.PLAYING);
            TransformComponent transform = chunk.getComponent(index,
                    TransformComponent.getComponentType());
            HeadRotation head = chunk.getComponent(index, HeadRotation.getComponentType());
            Vector3d entityPos = transform == null ? null : transform.getPosition();
            Vector3d refPos = player.getTransform().getPosition();
            Vector3d pos = entityPos == null ? refPos : entityPos;

            // Escaped ghost: no block edits at all, near or
            // far. The Haywire_Escaped type overrides
            // interactions, but this explicit guard covers
            // the break/place pipeline even if that override
            // does not reach it. Setup in the lobby/template
            // is untouched (not in a match, not escaped).
            boolean escapedGhost = inMatch
                    && context.game().getPenManager().isEscaped(player.getUuid().toString());
            if (escapedGhost) {
                event.setCancelled(true);
            }
            boolean editRefused = !registry.mayEditBlocks(player, false);
            if (editRefused) {
                event.setCancelled(true);
            }
            boolean tooFar = inMatch && AimMath.isBreakTooFar(
                    pos.x(), pos.y(), pos.z(),
                    target.x(), target.y(), target.z(), config.maxBlockBreakReach);
            if (tooFar) {
                event.setCancelled(true);
            }

            double padDx = target.x() + 0.5 - config.lobbyAnimalPadX;
            double padDz = target.z() + 0.5 - config.lobbyAnimalPadZ;
            double padDistance = Math.sqrt(padDx * padDx + padDz * padDz);
            if (logged >= MAX_LOGGED
                    || (!inMatch && !editRefused && padDistance > NEAR_PAD_BLOCKS)) {
                return;
            }
            logged++;
            Vector3d look = head == null ? null : head.getDirection();
            String playerId = player.getUuid().toString();
            String role = context != null && playerId.equals(context.game().getFarmerId())
                    ? "farmer" : (context != null && context.game().getAnimalIds().contains(playerId)
                    ? "animal" : "not-in-match");
            log.accept("Haywire block-place diagnostic #" + logged + ": "
                    + player.getUsername() + " (" + role + ") placed '"
                    + (event.getItemInHand() == null ? "?" : event.getItemInHand().getItemId())
                    + "' at (" + target.x() + ", " + target.y() + ", " + target.z() + ")"
                    + (editRefused ? " CANCELLED (adventure: no block edits)"
                            : tooFar ? " CANCELLED (too far)" : "")
                    + ", entity at " + format(entityPos)
                    + ", PlayerRef at " + format(refPos)
                    + ", look " + format(look)
                    + ", animal pad (" + trim(config.lobbyAnimalPadX) + ", "
                    + trim(config.lobbyAnimalPadY) + ", " + trim(config.lobbyAnimalPadZ) + ")"
                    + ", farm animal spawn (" + trim(config.templateAnimalSpawnX) + ", "
                    + trim(config.templateAnimalSpawnY) + ", " + trim(config.templateAnimalSpawnZ) + ")"
                    + ", holding " + (event.getItemInHand() == null
                            ? "nothing" : event.getItemInHand().getItemId())
                    + ", state " + state
                    + ", " + String.format("%.2f", padDistance) + " blocks from the animal pad.");
        } catch (RuntimeException error) {
            log.accept("Haywire: block-place diagnostic failed: " + error);
        }
    }

    private static String format(Vector3d v) {
        return v == null ? "unknown"
                : "(" + String.format("%.2f, %.2f, %.2f", v.x(), v.y(), v.z()) + ")";
    }

    private static String trim(double value) {
        return String.format("%.1f", value);
    }
}
