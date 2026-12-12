package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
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
// Alayna (2026-12-11): when a chicken is freed from the pen,
// "the gate opens up and the trapped chickens run away from
// the pen" — no teleporting. The pen gate is a real hardwood
// fence gate block (placed with /haywirepen gate), and a
// fence gate is a horizontal DOOR in the engine: it has
// open/closed interaction states, exactly like a house door.
//
// HOW IT WORKS (verified in the 0.8.1 JAR):
// BlockOperations.setBlockInteractionState swaps the block
// in a cell for its open/closed variant, keeping the cell's
// rotation. DoorBlockUtils.getInteractionState(from, to)
// gives the right state name ("OpenDoorOut" and friends —
// the naming is inverted vs intuition, so never hardcode
// the strings). This is the same mechanism the engine's own
// ControlDoorsEffect uses to open doors programmatically:
// open to OPENED_IN first, and if the swing was blocked
// (still CLOSED afterwards), retry the opposite swing.
//
// SAFETY:
//   - Only ever touches the one gate cell, and only when the
//     block there still looks like a gate (Haywire copy,
//     vanilla hardwood gate, or a door-state variant of one).
//     If Alayna broke/moved the gate, this logs and does
//     nothing — a rescue must never fail because of a gate
//     animation, and her map is never overwritten.
//   - The first gate operation logs a one-time diagnostic
//     (block id, isDoor, state names): whether the Haywire
//     gate copy inherits the vanilla gate's open/closed
//     states through Parent cannot be proven from the JAR
//     (assets are not in it), so that log line is the proof
//     either way on the live server.
//   - Chunk sections load asynchronously; the block change
//     runs on the world thread via world.execute(), the same
//     pattern as StationMarkers' sign blocks.
public final class PenGate {

    private final Consumer<String> log;
    private boolean diagnosticLogged;

    public PenGate(Consumer<String> log) {
        this.log = log;
    }

    // Open the pen gate (rescue finished). No-op with a log
    // line when there is no placed gate to open.
    public void open(World world, GameConfig config) {
        setOpen(world, config, true);
    }

    // Close the pen gate (open time ran out, match start/end).
    public void close(World world, GameConfig config) {
        setOpen(world, config, false);
    }

    private void setOpen(World world, GameConfig config, boolean open) {
        if (world == null || config == null || !config.hasPenGateDirection()) {
            // No placed gate (coop set by standing there, or a
            // gate placed before facing was captured): nothing
            // to swing. Animals are still freed by the game —
            // the gate is presentation, never a lock on logic.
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
                            applyGateState(chunks, section, blockX, blockY, blockZ, open);
                        } catch (RuntimeException error) {
                            log.accept("Haywire: could not " + (open ? "open" : "close")
                                    + " the pen gate: " + error);
                        }
                    }))
                    .exceptionally(error -> {
                        log.accept("Haywire: could not " + (open ? "open" : "close")
                                + " the pen gate: " + error);
                        return null;
                    });
        } catch (RuntimeException error) {
            log.accept("Haywire: could not " + (open ? "open" : "close")
                    + " the pen gate: " + error);
        }
    }

    // The actual state swap, on the world thread.
    private void applyGateState(ChunkStore chunks, Ref<ChunkStore> section,
                                int blockX, int blockY, int blockZ, boolean open) {
        if (section == null) {
            return;
        }
        BlockType current = blockTypeAt(chunks, section, blockX, blockY, blockZ);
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
        DoorBlockUtils.DoorState from =
                DoorBlockUtils.DoorState.fromBlockState(current.getCurrentInteractionState());
        if (open && from != DoorBlockUtils.DoorState.CLOSED) {
            return; // Already open.
        }
        if (!open && from == DoorBlockUtils.DoorState.CLOSED) {
            return; // Already closed.
        }
        DoorBlockUtils.DoorState target = open
                ? DoorBlockUtils.DoorState.OPENED_IN
                : DoorBlockUtils.DoorState.CLOSED;
        String stateName = DoorBlockUtils.getInteractionState(from, target);
        BlockOperations.setBlockInteractionState(
                chunks, section, blockX, blockY, blockZ, current, stateName, false);
        if (open) {
            // Swing blocked (something in the way)? The engine's
            // own door control retries the opposite swing.
            BlockType after = blockTypeAt(chunks, section, blockX, blockY, blockZ);
            if (after != null && DoorBlockUtils.DoorState.fromBlockState(
                    after.getCurrentInteractionState()) == DoorBlockUtils.DoorState.CLOSED) {
                String opposite = DoorBlockUtils.getInteractionState(
                        DoorBlockUtils.DoorState.CLOSED,
                        DoorBlockUtils.getOppositeDoorState(target));
                BlockOperations.setBlockInteractionState(
                        chunks, section, blockX, blockY, blockZ, after, opposite, false);
            }
        }
        log.accept("Haywire: pen gate " + (open ? "opened" : "closed") + ".");
    }

    // Is this block our gate (or a state variant of it)? The
    // open/closed variants have their own block ids, so accept
    // the Haywire copy, the vanilla gate, and any block whose
    // state family includes the door states.
    static boolean looksLikeGate(BlockType type) {
        String id = type.getId();
        if (SetupItems.PEN_GATE_ITEM.equals(id) || SetupItems.PEN_GATE_VANILLA.equals(id)) {
            return true;
        }
        return type.getBlockForState(DoorBlockUtils.OPEN_DOOR_OUT) != null;
    }

    private BlockType blockTypeAt(ChunkStore chunks, Ref<ChunkStore> section,
                                  int blockX, int blockY, int blockZ) {
        BlockSection cells = chunks.getStore().getComponent(section, BlockSection.getComponentType());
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
