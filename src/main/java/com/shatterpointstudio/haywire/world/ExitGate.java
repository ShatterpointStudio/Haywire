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

// ExitGate — swinging the two exit door pairs open.
// Mirrored panel B takes opposite door state, like PenGate.
// Opened gates stay open for the match; closeAll at match
// start/end resets template-copy doors shut. Only touches
// exact Haywire exit gate cells from config.
public final class ExitGate {
    private final Consumer<String> log;
    public ExitGate(Consumer<String> log) { this.log = log; }

    public void open(World world, GameConfig config, int slot) { setOpen(world, config, slot, true); }
    public void closeAll(World world, GameConfig config) {
        setOpen(world, config, 1, false);
        setOpen(world, config, 2, false);
    }
    private void setOpen(World world, GameConfig config, int slot, boolean wantOpen) {
        if (world == null || !world.isAlive() || config == null || !config.isExitGateSet(slot)) return;
        var cells = config.exitGatePanelCells(slot);
        for (int panel = 0; panel < cells.size(); panel++) {
            int[] cell = cells.get(panel);
            boolean mirrored = panel == 1;
            try {
                ChunkStore chunks = world.getChunkStore();
                chunks.getChunkSectionReferenceAtBlockAsync(cell[0], cell[1], cell[2])
                    .thenAccept(section -> { if (!world.isAlive()) return; world.execute(() -> {
                        try { apply(chunks, section, cell, wantOpen, mirrored, slot); }
                        catch (RuntimeException e) { log.accept("Haywire: exit gate " + slot + " swing failed: " + e); }
                    }); })
                    .exceptionally(e -> { log.accept("Haywire: exit gate " + slot + " swing failed: " + e); return null; });
            } catch (RuntimeException e) {
                log.accept("Haywire: exit gate " + slot + " swing failed: " + e);
            }
        }
    }
    private void apply(ChunkStore chunks, Ref<ChunkStore> section, int[] cell,
                       boolean wantOpen, boolean mirrored, int slot) {
        if (section == null) return;
        BlockSection cells = chunks.getStore().getComponent(section, BlockSection.getComponentType());
        if (cells == null) return;
        int index = cells.get(cell[0], cell[1], cell[2]);
        if (index == BlockType.EMPTY_ID) {
            log.accept("Haywire: exit gate " + slot + " panel cell empty — re-place with /haywireexit gate in template editor.");
            return;
        }
        BlockType current = BlockType.getAssetMap().getAsset(index);
        if (current == null || !SetupItems.isExitGate(current.getId())
                && current.getBlockForState(DoorBlockUtils.OPEN_DOOR_OUT) == null) {
            log.accept("Haywire: exit gate " + slot + " cell holds '" + (current==null?"?":current.getId()) + "', not a Haywire exit gate — leaving it.");
            return;
        }
        DoorBlockUtils.DoorState from = DoorBlockUtils.DoorState.fromBlockState(current.getCurrentInteractionState());
        if (wantOpen) {
            if (from != DoorBlockUtils.DoorState.CLOSED) return;
            var preferred = mirrored ? DoorBlockUtils.DoorState.OPENED_IN : DoorBlockUtils.DoorState.OPENED_OUT;
            var other = mirrored ? DoorBlockUtils.DoorState.OPENED_OUT : DoorBlockUtils.DoorState.OPENED_IN;
            for (var to : new DoorBlockUtils.DoorState[]{preferred, other}) {
                String state = DoorBlockUtils.getInteractionState(from, to);
                if (current.getBlockForState(state) != null
                        && DoorBlockUtils.canOpenDoor(chunks, new org.joml.Vector3i(cell[0],cell[1],cell[2]), state)) {
                    BlockOperations.setBlockInteractionState(chunks, section, cell[0],cell[1],cell[2], current, state, false);
                    log.accept("Haywire: exit gate " + slot + " swung open (state '" + state + "').");
                    return;
                }
            }
            log.accept("Haywire: exit gate " + slot + " swing blocked both ways — clear blocks beside it.");
        } else {
            if (from == DoorBlockUtils.DoorState.CLOSED) return;
            String state = DoorBlockUtils.getInteractionState(from, DoorBlockUtils.DoorState.CLOSED);
            if (current.getBlockForState(state) != null) {
                BlockOperations.setBlockInteractionState(chunks, section, cell[0],cell[1],cell[2], current, state, false);
            }
        }
    }
}
