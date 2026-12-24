package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.modules.interaction.DoorBlockUtils;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.AnimalType;

import java.util.function.Consumer;

// PenGate — opening and closing the coop gate block.
// ====================================================
// BEGINNER NOTE — what is this file?
// Rescue opens the gate and the trapped chickens run out —
// no teleporting. Alayna (2026-12-11): "gate should remain
// open until a new chicken is penned" and players must
// "freely walk through gate while open".
//
// WHY THE OLD OPEN GATE BLOCKED WALKING:
// The previous version rotated the gate block 90 degrees in
// its cell. It LOOKED open, but collision comes from the
// block's material/hitbox, which rotated with it — the slab
// still filled the cell centre, so nobody could walk through.
//
// THE REAL GATE (Alayna, 2026-12-11: "Real gates open, and
// the collision box changes when they open. Also real gates
// post still has collision when the gate is opened"):
// Vanilla fence gates are doors (IsDoor): opening swaps the
// block STATE to OpenDoorIn/OpenDoorOut, whose hitbox is the
// panel swung along the fence line — opening walkable, post
// still solid, swing animation from the state definition.
// PenGate now does exactly what vanilla DoorInteraction and
// ControlDoorsEffect do (verified in the 0.8.1 JAR):
// BlockOperations.setBlockInteractionState with the state
// name from DoorBlockUtils.getInteractionState. The gate
// asset redeclares the five state definitions (vanilla gate
// children do the same; Parent alone may not carry them).
// FALLBACK: if the placed gate has no door states (old gate
// placed before this, or states did not generate), the old
// Haywire_PenGate_Open walk-through variant swap is used and
// the log says so with the state list — re-placing the gate
// with /haywirepen gate then gives the real swing. A lock
// animation on penning is a future cosmetic (Alayna).
//
// SAFETY:
//   - Only ever touches the one gate cell, and only when the
//     block there still looks like a gate (Haywire copy, open
//     variant, vanilla hardwood gate, or a door-state variant).
//     If the gate was broken/moved, this logs and does
//     nothing — her map is never overwritten.
//   - If the server stopped with the gate open, the leftover
//     open variant is recognised on close and restored to
//     the normal gate (rotation turned back a quarter turn).
//   - Quiet setBlock flags: no particles/audio/drops, no
//     neighbour updates (fences must not reconnect/re-rotate
//     the gate), force the change. Values verified in the
//     0.8.1 JAR (SetBlockSettings).
//   - Chunk sections load asynchronously; the block change
//     runs on the world thread via world.execute().
public final class PenGate {

    // The walk-through open variant's block id.
    public static final String OPEN_GATE_ID = "Haywire_PenGate_Open";

    // SetBlockSettings quiet combo (0.8.1 JAR):
    // NO_UPDATE_STATE 2 | FORCE_CHANGED 64 |
    // NO_UPDATE_NEIGHBOR_CONNECTIONS 128 | NO_SEND_PARTICLES 4 |
    // NO_SEND_AUDIO 1024 | NO_DROP_ITEMS 2048 |
    // NO_FIRE_ON_BREAK 4096.
    private static final int QUIET_SETTINGS = 2 | 64 | 128 | 4 | 1024 | 2048 | 4096;

    private final Consumer<String> log;
    private boolean diagnosticLogged;

    // True between open() and close(): the gate stands open
    // (walk-through) until a new chicken is penned, the match
    // ends, or shutdown — there is no auto-close timer.
    private volatile boolean open;

    // The exact gate to restore on close.
    private String savedBlockId;
    private int savedRotationIndex;
    private int savedFiller;

    // Which animal's pen this gate belongs to. One PenGate per
    // type in WorldBridge; the no-type constructor is the
    // chicken coop gate, as before.
    private final AnimalType animalType;

    public PenGate(Consumer<String> log) {
        this(log, AnimalType.CHICKEN);
    }

    public PenGate(Consumer<String> log, AnimalType animalType) {
        this.log = log;
        this.animalType = animalType == null ? AnimalType.CHICKEN : animalType;
    }

    public AnimalType animalType() {
        return animalType;
    }

    private String openGateId() {
        return animalType.penGateOpenItemId();
    }

    public boolean isOpen() {
        return open;
    }

    // Open the pen gate (rescue finished). Stays open.
    public void open(World world, GameConfig config) {
        open = true;
        setOpen(world, config, true);
    }

    // Close the pen gate (new chicken penned, match start/end,
    // shutdown).
    public void close(World world, GameConfig config) {
        open = false;
        setOpen(world, config, false);
    }

    private void setOpen(World world, GameConfig config, boolean wantOpen) {
        // Only a PLACED gate block may be opened/closed. After
        // the pen was deleted/reset (/haywirepen set zeroes the
        // gate flags), the old code still visited the stale
        // cell every match and logged "pen gate cell holds
        // nothing" (Alayna's log, 2026-12-11).
        GameConfig.PenLayout layout = config == null ? null
                : config.penLayout(animalType.id());
        if (world == null || !world.isAlive() || layout == null || !layout.isSet()
                || !layout.hasGateBlock) {
            log.accept("Haywire: " + animalType.displayName().toLowerCase()
                    + " pen gate " + (wantOpen ? "open" : "close")
                    + " skipped (world=" + (world != null)
                    + ", penSet=" + (layout != null && layout.isSet())
                    + ", gateBlock=" + (layout != null && layout.hasGateBlock) + ").");
            return;
        }
        // DOUBLE GATE (2026-12-12): swing BOTH panels
        // together; legacy single gate = one cell. Each
        // panel is applied independently — one panel missing
        // or blocked logs and leaves the other working.
        // MIRRORED panel B (faces opposite panel A, vanilla
        // pairing) takes the OPPOSITE door state, exactly
        // like vanilla DoorInteraction activates the partner
        // with getOppositeDoorState (0.8.1 JAR): opposite
        // state on a flipped panel swings it the same world
        // way as panel A, hinges at the outer posts, wide
        // centre pathway clear.
        java.util.List<int[]> panelCells = config.penGatePanelCells(animalType.id());
        for (int panel = 0; panel < panelCells.size(); panel++) {
            int[] cell = panelCells.get(panel);
            boolean mirroredPanel = layout.gateDouble && layout.gateMirrored && panel == 1;
            int blockX = cell[0];
            int blockY = cell[1];
            int blockZ = cell[2];
            try {
                ChunkStore chunks = world.getChunkStore();
                chunks.getChunkSectionReferenceAtBlockAsync(blockX, blockY, blockZ)
                        .thenAccept(section -> { if (!world.isAlive()) return; world.execute(() -> {
                            try {
                                applyGateState(chunks, section, blockX, blockY, blockZ, wantOpen, mirroredPanel);
                            } catch (RuntimeException error) {
                                log.accept("Haywire: could not " + (wantOpen ? "open" : "close")
                                        + " the pen gate panel at (" + blockX + "," + blockY
                                        + "," + blockZ + "): " + error);
                            }
                        }); })
                        .exceptionally(error -> {
                            log.accept("Haywire: could not " + (wantOpen ? "open" : "close")
                                    + " the pen gate panel at (" + blockX + "," + blockY
                                    + "," + blockZ + "): " + error);
                            return null;
                        });
            } catch (RuntimeException error) {
                log.accept("Haywire: could not " + (wantOpen ? "open" : "close")
                        + " the pen gate panel at (" + blockX + "," + blockY
                        + "," + blockZ + "): " + error);
            }
        }
    }

    private void applyGateState(ChunkStore chunks, Ref<ChunkStore> section,
                                int blockX, int blockY, int blockZ, boolean wantOpen,
                                boolean mirroredPanel) {
        if (section == null) {
            return;
        }
        BlockSection cells = chunks.getStore().getComponent(section, BlockSection.getComponentType());
        BlockType current = blockTypeAt(cells, blockX, blockY, blockZ);
        if (current == null || !looksLikeGate(current)) {
            savedBlockId = null;
            log.accept("Haywire: pen gate panel cell (" + blockX + "," + blockY + "," + blockZ
                    + ") holds " + (current == null ? "nothing" : "'" + current.getId() + "'")
                    + ", not a gate — leaving it alone. Re-place the double gate with "
                    + "/haywirepen gate in the lobby if it was moved.");
            return;
        }
        if (!diagnosticLogged) {
            diagnosticLogged = true;
            log.accept("Haywire: pen gate block '" + current.getId() + "' states="
                    + (current.getState() == null ? "none"
                            : current.getState().getStateNames())
                    + ", current state='" + current.getCurrentInteractionState() + "'.");
        }
        int rotationIndex = cells == null ? 0 : cells.getRotationIndex(blockX, blockY, blockZ);
        int filler = cells == null ? 0 : cells.getFiller(blockX, blockY, blockZ);
        if (tryRealGateState(chunks, section, blockX, blockY, blockZ, current, wantOpen, mirroredPanel)) {
            return;
        }
        if (wantOpen) {
            openGate(chunks, section, blockX, blockY, blockZ, current, rotationIndex, filler, mirroredPanel);
        } else {
            closeGate(chunks, section, blockX, blockY, blockZ, current, rotationIndex, mirroredPanel);
        }
    }

    // Swing the REAL gate via its door states. Returns false
    // when this gate block has no door states, so the caller
    // falls back to the walk-through variant swap.
    private boolean tryRealGateState(ChunkStore chunks, Ref<ChunkStore> section,
                                     int blockX, int blockY, int blockZ,
                                     BlockType current, boolean wantOpen, boolean mirroredPanel) {
        if (openGateId().equals(current.getId())) {
            return false; // Fallback variant standing open: restore path handles it.
        }
        String openIn = DoorBlockUtils.getInteractionState(
                DoorBlockUtils.DoorState.CLOSED, DoorBlockUtils.DoorState.OPENED_IN);
        String openOut = DoorBlockUtils.getInteractionState(
                DoorBlockUtils.DoorState.CLOSED, DoorBlockUtils.DoorState.OPENED_OUT);
        if (current.getBlockForState(openIn) == null
                && current.getBlockForState(openOut) == null) {
            log.accept("Haywire: pen gate '" + current.getId() + "' has no door states (states="
                    + (current.getState() == null ? "none" : current.getState().getStateNames())
                    + ") — using the walk-through fallback. Re-place it with "
                    + "/haywirepen gate for the real swing.");
            return false;
        }
        DoorBlockUtils.DoorState from =
                DoorBlockUtils.DoorState.fromBlockState(current.getCurrentInteractionState());
        if (wantOpen) {
            if (from != DoorBlockUtils.DoorState.CLOSED) {
                log.accept("Haywire: pen gate already open (state=" + from + ").");
                return true; // Already standing open.
            }
            // Prefer swinging out of the pen; if that swing is
            // blocked, try the other way, like vanilla does.
            // Mirrored panel B prefers the opposite state (see
            // setOpen): same world swing as panel A.
            DoorBlockUtils.DoorState preferred = mirroredPanel
                    ? DoorBlockUtils.DoorState.OPENED_IN : DoorBlockUtils.DoorState.OPENED_OUT;
            DoorBlockUtils.DoorState other = mirroredPanel
                    ? DoorBlockUtils.DoorState.OPENED_OUT : DoorBlockUtils.DoorState.OPENED_IN;
            for (DoorBlockUtils.DoorState to : new DoorBlockUtils.DoorState[]{preferred, other}) {
                String state = DoorBlockUtils.getInteractionState(from, to);
                if (current.getBlockForState(state) != null
                        && DoorBlockUtils.canOpenDoor(chunks, new org.joml.Vector3i(blockX, blockY, blockZ), state)) {
                    BlockOperations.setBlockInteractionState(
                            chunks, section, blockX, blockY, blockZ, current, state, false);
                    log.accept("Haywire: pen gate swung open (real gate state '" + state
                            + "'; stays open until a new chicken is penned).");
                    return true;
                }
            }
            log.accept("Haywire: pen gate swing is blocked both ways — gate left shut. "
                    + "Clear the blocks beside the gate.");
            return true;
        }
        if (from == DoorBlockUtils.DoorState.CLOSED) {
            log.accept("Haywire: pen gate already shut.");
            return true; // Already shut.
        }
        String state = DoorBlockUtils.getInteractionState(from, DoorBlockUtils.DoorState.CLOSED);
        BlockOperations.setBlockInteractionState(
                chunks, section, blockX, blockY, blockZ, current, state, false);
        log.accept("Haywire: pen gate swung shut (real gate state '" + state + "').");
        return true;
    }

    private void openGate(ChunkStore chunks, Ref<ChunkStore> section,
                          int blockX, int blockY, int blockZ,
                          BlockType current, int rotationIndex, int filler,
                          boolean mirroredPanel) {
        if (openGateId().equals(current.getId())) {
            return; // Already standing open.
        }
        int openIndex = BlockType.getAssetMap().getIndex(openGateId());
        BlockType openType = openIndex < 0 ? null : BlockType.getAssetMap().getAsset(openIndex);
        if (openType == null) {
            log.accept("Haywire: open-gate block '" + openGateId()
                    + "' is missing from the asset pack — gate left shut visually.");
            return;
        }
        savedBlockId = current.getId();
        savedRotationIndex = rotationIndex;
        savedFiller = filler;
        RotationTuple rotation = RotationTuple.get(rotationIndex);
        // Fallback variant only: mirrored panel turns the
        // other quarter so both panels lie along the fence
        // outwards, centre pathway clear.
        int openYaw = (rotation.yaw().getDegrees() + (mirroredPanel ? 270 : 90)) % 360;
        int openRotation = RotationTuple.index(
                Rotation.ofDegrees(openYaw), rotation.pitch(), rotation.roll());
        BlockOperations.setBlock(chunks, section, blockX, blockY, blockZ,
                openIndex, openType, openRotation, 0, QUIET_SETTINGS);
        log.accept("Haywire: pen gate opened (walk-through open variant; "
                + "stays open until a new chicken is penned).");
    }

    private void closeGate(ChunkStore chunks, Ref<ChunkStore> section,
                           int blockX, int blockY, int blockZ,
                           BlockType current, int rotationIndex, boolean mirroredPanel) {
        if (!openGateId().equals(current.getId())) {
            return; // Already the normal (shut) gate.
        }
        String restoreId = savedBlockId;
        int restoreRotation = savedRotationIndex;
        int restoreFiller = savedFiller;
        if (restoreId == null) {
            // Leftover open gate from a previous run: restore
            // the normal Haywire gate, turned back a quarter.
            restoreId = animalType.penGateItemId();
            RotationTuple rotation = RotationTuple.get(rotationIndex);
            int shutYaw = (rotation.yaw().getDegrees() + (mirroredPanel ? 90 : 270)) % 360;
            restoreRotation = RotationTuple.index(
                    Rotation.ofDegrees(shutYaw), rotation.pitch(), rotation.roll());
            restoreFiller = 0;
        }
        savedBlockId = null;
        int index = BlockType.getAssetMap().getIndex(restoreId);
        BlockType type = index < 0 ? null : BlockType.getAssetMap().getAsset(index);
        if (type == null) {
            log.accept("Haywire: could not restore pen gate '" + restoreId + "' — asset missing.");
            return;
        }
        BlockOperations.setBlock(chunks, section, blockX, blockY, blockZ,
                index, type, restoreRotation, restoreFiller, QUIET_SETTINGS);
        log.accept("Haywire: pen gate closed (exact gate restored).");
    }

    // Is this block our gate (or a state variant of it)?
    static boolean looksLikeGate(BlockType type) {
        String id = type.getId();
        if (SetupItems.isPenGate(id) || SetupItems.PEN_GATE_VANILLA.equals(id)
                || (id != null && id.startsWith("Haywire_PenGate")
                        && id.endsWith("_Open"))) {
            return true;
        }
        return type.getBlockForState(DoorBlockUtils.OPEN_DOOR_OUT) != null;
    }

    private BlockType blockTypeAt(BlockSection cells, int blockX, int blockY, int blockZ) {
        if (cells == null) {
            return null;
        }
        int index = cells.get(blockX, blockY, blockZ);
        if (index == BlockType.EMPTY_ID) {
            return null;
        }
        return BlockType.getAssetMap().getAsset(index);
    }
}
