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
// THE FIX — a walk-through open variant:
// Haywire_PenGate_Open is the exact same hardwood gate copy,
// except BlockType Material is "Empty". Material is the
// walk-through switch (verified in the 0.8.1 JAR and the
// EntitysRealm reference assets: their bear trap renders as a
// model with Material Empty and players walk into it; an
// invisible Material Solid volume blocks). Opening swaps the
// cell to the open variant rotated a quarter turn (visibly
// open along the fence line, no collision); closing swaps
// back the EXACT saved gate (id, rotation, filler). A lock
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

    public PenGate(Consumer<String> log) {
        this.log = log;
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
        if (world == null || config == null || !config.isPenSet()) {
            return;
        }
        int blockX = (int) Math.floor(config.penX);
        int blockY = (int) Math.floor(config.penY);
        int blockZ = (int) Math.floor(config.penZ);
        try {
            ChunkStore chunks = world.getChunkStore();
            chunks.getChunkSectionReferenceAtBlockAsync(blockX, blockY, blockZ)
                    .thenAccept(section -> world.execute(() -> {
                        try {
                            applyGateState(chunks, section, blockX, blockY, blockZ, wantOpen);
                        } catch (RuntimeException error) {
                            log.accept("Haywire: could not " + (wantOpen ? "open" : "close")
                                    + " the pen gate: " + error);
                        }
                    }))
                    .exceptionally(error -> {
                        log.accept("Haywire: could not " + (wantOpen ? "open" : "close")
                                + " the pen gate: " + error);
                        return null;
                    });
        } catch (RuntimeException error) {
            log.accept("Haywire: could not " + (wantOpen ? "open" : "close")
                    + " the pen gate: " + error);
        }
    }

    private void applyGateState(ChunkStore chunks, Ref<ChunkStore> section,
                                int blockX, int blockY, int blockZ, boolean wantOpen) {
        if (section == null) {
            return;
        }
        BlockSection cells = chunks.getStore().getComponent(section, BlockSection.getComponentType());
        BlockType current = blockTypeAt(cells, blockX, blockY, blockZ);
        if (current == null || !looksLikeGate(current)) {
            log.accept("Haywire: pen gate cell holds "
                    + (current == null ? "nothing" : "'" + current.getId() + "'")
                    + ", not a gate — leaving it alone. Re-place the gate with "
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
        if (wantOpen) {
            openGate(chunks, section, blockX, blockY, blockZ, current, rotationIndex, filler);
        } else {
            closeGate(chunks, section, blockX, blockY, blockZ, current, rotationIndex);
        }
    }

    private void openGate(ChunkStore chunks, Ref<ChunkStore> section,
                          int blockX, int blockY, int blockZ,
                          BlockType current, int rotationIndex, int filler) {
        if (OPEN_GATE_ID.equals(current.getId())) {
            return; // Already standing open.
        }
        int openIndex = BlockType.getAssetMap().getIndex(OPEN_GATE_ID);
        BlockType openType = openIndex < 0 ? null : BlockType.getAssetMap().getAsset(openIndex);
        if (openType == null) {
            log.accept("Haywire: open-gate block '" + OPEN_GATE_ID
                    + "' is missing from the asset pack — gate left shut visually.");
            return;
        }
        savedBlockId = current.getId();
        savedRotationIndex = rotationIndex;
        savedFiller = filler;
        RotationTuple rotation = RotationTuple.get(rotationIndex);
        int openYaw = (rotation.yaw().getDegrees() + 90) % 360;
        int openRotation = RotationTuple.index(
                Rotation.ofDegrees(openYaw), rotation.pitch(), rotation.roll());
        BlockOperations.setBlock(chunks, section, blockX, blockY, blockZ,
                openIndex, openType, openRotation, 0, QUIET_SETTINGS);
        log.accept("Haywire: pen gate opened (walk-through open variant; "
                + "stays open until a new chicken is penned).");
    }

    private void closeGate(ChunkStore chunks, Ref<ChunkStore> section,
                           int blockX, int blockY, int blockZ,
                           BlockType current, int rotationIndex) {
        if (!OPEN_GATE_ID.equals(current.getId())) {
            return; // Already the normal (shut) gate.
        }
        String restoreId = savedBlockId;
        int restoreRotation = savedRotationIndex;
        int restoreFiller = savedFiller;
        if (restoreId == null) {
            // Leftover open gate from a previous run: restore
            // the normal Haywire gate, turned back a quarter.
            restoreId = SetupItems.PEN_GATE_ITEM;
            RotationTuple rotation = RotationTuple.get(rotationIndex);
            int shutYaw = (rotation.yaw().getDegrees() + 270) % 360;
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
        if (SetupItems.PEN_GATE_ITEM.equals(id) || SetupItems.PEN_GATE_VANILLA.equals(id)
                || OPEN_GATE_ID.equals(id)) {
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
