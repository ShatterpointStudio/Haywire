package com.shatterpointstudio.haywire.world;

import com.shatterpointstudio.haywire.config.GameConfigStore;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.TaskManager;
import org.joml.Vector3i;

import javax.annotation.Nonnull;
import java.util.function.Consumer;

// SetupPlacementSystem — placing a gate/sign registers it.
// ==========================================================
// BEGINNER NOTE — what is this file?
// Physical setup, as the plan always wanted: Alayna types
// /haywirepen gate or /haywiretask sign, gets the piece in
// hand, and PLACES it where it belongs. This system hears
// the placement (PlaceBlockEvent, verified in the 0.8.0
// JAR; the EntitysRealm reference uses the same event for
// its generator poles) and writes the location into the
// config, exactly like /haywirepen set / /haywiretask add:
//
//   pen gate placed  -> coop position = gate block centre
//   task sign placed -> next free station slot, flavour
//                       name, HasSign = true (so no temporary
//                       sign block is placed there in a match)
//
// Setup only: placing either Haywire piece while a match
// runs is refused (placement cancelled, chat explains) —
// moving the coop or a station mid-match would change the
// game under the animals' feet. Regular vanilla hardwood
// gates and construction signs are NOT setup pieces
// (Alayna, 2026-12-12): placing them is ordinary building,
// never registers anything, and never sends a message.
public final class SetupPlacementSystem extends EntityEventSystem<EntityStore, PlaceBlockEvent> {

    // Concurrent matches: setup placement is refused while ANY
    // match session is live (registry gate), not just while one
    // particular game is out of LOBBY.
    private final MatchRegistry registry;
    private final GameConfigStore gameConfigFile;
    private final Consumer<String> log;

    public SetupPlacementSystem(MatchRegistry registry, GameConfigStore gameConfigFile,
                                Consumer<String> log) {
        super(PlaceBlockEvent.class);
        this.registry = registry;
        this.gameConfigFile = gameConfigFile;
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
            ItemStack item = event.getItemInHand();
            if (item == null) {
                return;
            }
            String itemId = item.getItemId();
            boolean penGate = SetupItems.isPenGate(itemId);
            boolean taskSign = SetupItems.isTaskSign(itemId);
            boolean exitGate = SetupItems.isExitGate(itemId);
            if (!penGate && !taskSign && !exitGate) {
                return;
            }
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            World world = commandBuffer.getExternalData().getWorld();
            Vector3i target = event.getTargetBlock();
            if (target == null) {
                return;
            }
            String setupRefusal = registry.setupRefusal();
            if (setupRefusal != null) {
                event.setCancelled(true);
                tell(player, setupRefusal);
                return;
            }
            // Slice 1 layout routing: lobby writes the LEGACY
            // layout, template edit writes the TEMPLATE layout,
            // a live copy / other world registers NOTHING.
            GameConfig config = registry.config();
            WorldIdentity.Layout layout = WorldIdentity.farmLayout(world, config);
            if (layout == WorldIdentity.Layout.NONE) {
                event.setCancelled(true);
                tell(player, WorldIdentity.refusalForFarmSetup(world, config,
                        "Placing Haywire setup pieces"));
                return;
            }
            boolean template = layout == WorldIdentity.Layout.TEMPLATE;
            // Block centre: the coop/station circle is around
            // the middle of the placed block, at its base.
            double x = target.x() + 0.5;
            double y = target.y();
            double z = target.z() + 0.5;
            if (penGate) {
                // DOUBLE GATE (Alayna, 2026-12-12: single gate
                // too narrow): the placed block is panel A;
                // panel B is auto-placed one block to the
                // placer's RIGHT as they face the coop,
                // MIRRORED — facing the opposite way (yaw +
                // 180), exactly how vanilla double gates pair
                // (place one facing north, the other south;
                // DoorInteraction.getDoubleDoor looks for the
                // partner at yaw.flip(), 0.8.1 JAR). Mirrored
                // panels swing OUTWARDS as one solid gate,
                // leaving the large centre pathway; two
                // identical panels (the first double-gate
                // build) hinged the same way and felt wrong
                // live. Stand OUTSIDE the coop facing in, with
                // two blocks of clear fence line.
                int yawDegrees = event.getRotation() == null ? -1
                        : event.getRotation().yaw().getDegrees();
                int interiorSide = interiorSideFor(yawDegrees, x, z,
                        player == null ? null : player.getTransform().getPosition());
                int[] right = yawDegrees >= 0 && interiorSide != 0
                        ? GameConfig.doubleGateRightOffset(yawDegrees, interiorSide)
                        : new int[]{1, 0};
                int panelBX = target.x() + right[0];
                int panelBZ = target.z() + right[1];
                if (!secondPanelCellFree(world, panelBX, target.y(), panelBZ, SetupItems.PEN_GATE_ITEM)) {
                    event.setCancelled(true);
                    tell(player, "Haywire: the pen gate is a DOUBLE gate now — it needs two "
                            + "blocks of clear fence line. The block to your right (as you face "
                            + "the coop) at (" + panelBX + ", " + target.y() + ", " + panelBZ
                            + ") is occupied, so nothing was placed. Clear it, or place the "
                            + "gate one block the other way.");
                    return;
                }
                double centreX = (target.x() + panelBX) / 2.0 + 0.5;
                double centreZ = (target.z() + panelBZ) / 2.0 + 0.5;
                if (template) {
                    config.templatePenGateDouble = true;
                    config.templatePenGateMirrored = true;
                    config.templatePenGatePanelAX = target.x();
                    config.templatePenGatePanelAY = target.y();
                    config.templatePenGatePanelAZ = target.z();
                    config.templatePenGatePanelBX = panelBX;
                    config.templatePenGatePanelBY = target.y();
                    config.templatePenGatePanelBZ = panelBZ;
                    config.templatePenX = centreX;
                    config.templatePenY = y;
                    config.templatePenZ = centreZ;
                    config.templatePenSet = true;
                    config.templatePenHasGateBlock = true;
                    config.templatePenGateYawDegrees = yawDegrees;
                    config.templatePenInteriorSide = interiorSide;
                } else {
                    config.templatePenGateDouble = true;
                    config.templatePenGateMirrored = true;
                    config.templatePenGatePanelAX = target.x();
                    config.templatePenGatePanelAY = target.y();
                    config.templatePenGatePanelAZ = target.z();
                    config.templatePenGatePanelBX = panelBX;
                    config.templatePenGatePanelBY = target.y();
                    config.templatePenGatePanelBZ = panelBZ;
                    // Coop point = centre between the panels.
                    config.templatePenX = centreX;
                    config.templatePenY = y;
                    config.templatePenZ = centreZ;
                    config.templatePenSet = true;
                    config.templatePenHasGateBlock = true;
                    // Interior = side OPPOSITE where the placer
                    // stood (place from outside). /haywirepen
                    // flip swaps it if that was wrong.
                    config.templatePenGateYawDegrees = yawDegrees;
                    config.templatePenInteriorSide = interiorSide;
                }
                placeSecondPanel(world, panelBX, target.y(), panelBZ, event.getRotation(), yawDegrees, SetupItems.PEN_GATE_ITEM);
                gameConfigFile.save().whenComplete((ignored, error) -> {
                    if (error != null) {
                        log.accept("Haywire: saving placed setup piece failed: " + error);
                    }
                });
                tell(player, "Haywire: DOUBLE pen gate placed in the "
                        + "FARM" + " layout — panels at ("
                        + target.x() + ", " + target.y() + ", " + target.z() + ") and ("
                        + panelBX + ", " + target.y() + ", " + panelBZ + "), coop centre ("
                        + centreX + ", " + y + ", " + centreZ + ") saved. "
                        + "Panel B is mirrored (faces the opposite way, like a vanilla double gate), "
                        + "so both panels swing outwards together on rescue, leaving the wide centre "
                        + "pathway, and shut when a chicken is penned. "
                        + "The coop interior is behind the gate from where you stood; "
                        + "if that is the wrong side, run /haywirepen flip.");
                log.accept("Haywire: double pen gate placed (" + "FARM"
                        + " layout) by " + (player == null ? "?" : player.getUsername())
                        + " — panels (" + target.x() + "," + target.y() + "," + target.z()
                        + ") + (" + panelBX + "," + target.y() + "," + panelBZ
                        + "), centre (" + centreX + ", " + y + ", " + centreZ
                        + "), gate yaw " + yawDegrees + ", interior side " + interiorSide + ".");
                return;
            }
            if (exitGate) {
                int slot = SetupItems.exitGateSlot(itemId);
                if (config.isExitGateSet(slot)) {
                    // Re-placing same slot is allowed (move it).
                }
                int yawDegrees = event.getRotation() == null ? -1
                        : event.getRotation().yaw().getDegrees();
                // Stand INSIDE farm facing OUT: exterior is
                // opposite placer, same maths as pen interior.
                int exteriorSide = interiorSideFor(yawDegrees, x, z,
                        player == null ? null : player.getTransform().getPosition());
                int[] right = yawDegrees >= 0 && exteriorSide != 0
                        ? GameConfig.doubleGateRightOffset(yawDegrees, exteriorSide)
                        : new int[]{1, 0};
                // Each large panel is 2 blocks wide. Panel A
                // occupies the placed cell and one to the
                // right; the MIRRORED partner's filler extends
                // back toward A, so its origin is 3 cells to
                // the right (occupying +2/+3). Origin at +2
                // overwrote A's filler live. Pair spans 4x4.
                int panelBX = target.x() + right[0] * GameConfig.EXIT_GATE_PARTNER_RIGHT_STEPS;
                int panelBZ = target.z() + right[1] * GameConfig.EXIT_GATE_PARTNER_RIGHT_STEPS;
                int[] blocked = exitGateFootprintBlockedCell(world, target, right, itemId);
                if (blocked != null) {
                    event.setCancelled(true);
                    tell(player, "Haywire: exit gate " + slot + " is a mirrored pair 4 blocks wide x 4 tall "
                            + "(each door 2 wide). Cell (" + blocked[0] + ", " + blocked[1] + ", " + blocked[2]
                            + ") in that footprint is occupied/unloaded, so nothing was placed "
                            + "and nothing was overwritten. "
                            + "Stand inside the farm facing out with 4 clear blocks.");
                    return;
                }
                double centreX = target.x() + right[0] * 1.5 + 0.5;
                double centreZ = target.z() + right[1] * 1.5 + 0.5;
                config.setExitGate(slot, centreX, y, centreZ, yawDegrees,
                        target.x(), target.y(), target.z(),
                        panelBX, target.y(), panelBZ, exteriorSide);
                placeSecondPanel(world, panelBX, target.y(), panelBZ, event.getRotation(), yawDegrees, itemId);
                gameConfigFile.save().whenComplete((ignored, error) -> {
                    if (error != null) log.accept("Haywire: saving placed setup piece failed: " + error);
                });
                tell(player, "Haywire: exit gate " + slot + " placed — panels at ("
                        + target.x() + ", " + target.y() + ", " + target.z() + ") and ("
                        + panelBX + ", " + target.y() + ", " + panelBZ + "), centre ("
                        + centreX + ", " + y + ", " + centreZ + ") saved. Outside is the way you faced; "
                        + "if wrong, /haywireexit flip --gate=" + slot + ". "
                        + config.definedExitGateCount() + "/2 exit gates set.");
                log.accept("Haywire: exit gate " + slot + " placed by "
                        + (player == null ? "?" : player.getUsername())
                        + " — panel A origin (" + target.x() + "," + target.y() + "," + target.z()
                        + ") footprint steps 0/+1, panel B origin (" + panelBX + "," + target.y() + "," + panelBZ
                        + ") footprint steps +2/+3, centre (" + centreX + "," + y + "," + centreZ
                        + "), yaw " + yawDegrees + " exterior side " + exteriorSide + ".");
                return;
            }
            // Per-station variant: the sign itself names its
            // slot. A legacy sign (held from before variants)
            // fills the first empty slot and migrates at
            // scramble. Placing a variant whose slot is taken
            // is refused rather than silently registering a
            // different station than the sign says.
            int variantSlot = SetupItems.taskSignSlot(itemId);
            int slot = variantSlot > 0 ? variantSlot
                    : template ? config.firstEmptyTemplateTaskStationSlot()
                            : config.firstEmptyTemplateTaskStationSlot();
            if (slot < 0) {
                event.setCancelled(true);
                tell(player, "Haywire: all 6 " + "FARM"
                        + " task station slots are full — that sign was not placed. "
                        + "Use /haywiretask clear in this world to start over.");
                return;
            }
            boolean slotTaken = template ? config.isTemplateTaskStationSet(slot)
                    : config.isTemplateTaskStationSet(slot);
            if (variantSlot > 0 && slotTaken) {
                event.setCancelled(true);
                tell(player, "Haywire: that sign belongs to " + "FARM"
                        + " station " + slot
                        + ", which is already registered — that sign was not placed. "
                        + "Run /haywiretask sign for the next free station's sign, "
                        + "or /haywiretask clear in this world to start over.");
                return;
            }
            String name = TaskManager.DEFAULT_NAMES[
                    Math.min(slot - 1, TaskManager.DEFAULT_NAMES.length - 1)];
            for (int other = 1; other <= TaskManager.MAX_STATIONS; other++) {
                boolean set = template ? config.isTemplateTaskStationSet(other)
                        : config.isTemplateTaskStationSet(other);
                String otherName = template ? config.templateTaskStationName(other)
                        : config.templateTaskStationName(other);
                if (set && otherName.equalsIgnoreCase(name)) {
                    name = name + " " + slot;
                    break;
                }
            }
            if (template) {
                config.setTemplateTaskStation(slot, name, x, y, z);
                config.setTemplateTaskStationHasSign(slot, true);
            } else {
                config.setTemplateTaskStation(slot, name, x, y, z);
                config.setTemplateTaskStationHasSign(slot, true);
            }
            gameConfigFile.save().whenComplete((ignored, error) -> {
                    if (error != null) {
                        log.accept("Haywire: saving placed setup piece failed: " + error);
                    }
                });
            tell(player, "Haywire: task sign placed — " + "FARM"
                    + " station " + slot + " \"" + name
                    + "\" registered at (" + x + ", " + y + ", " + z + ") and saved. "
                    + (template ? config.definedTemplateTaskStationCount()
                            : config.definedTemplateTaskStationCount())
                    + " station(s) defined there. Run /haywiretask sign again for the next sign.");
            log.accept("Haywire: task sign placed (" + "FARM" + " layout) by "
                    + (player == null ? "?" : player.getUsername())
                    + " — station " + slot + " \"" + name + "\" at (" + x + ", " + y + ", " + z + ").");
        } catch (RuntimeException error) {
            log.accept("Haywire: registering a placed setup piece failed: " + error);
        }
    }

    // First blocked cell in an exit gate's 4-wide x 4-tall
    // footprint, or null when clear. Columns are right-steps
    // 0..3 from panel A's origin (A fills 0/+1, mirrored B
    // fills +2/+3); rows are base y..y+3. The placed origin
    // cell itself is skipped (the engine is placing there).
    // Air or the same Haywire gate id (re-placing/moving a
    // gate over its old spot) counts as clear; anything
    // else, including unloaded, refuses — never overwrite.
    private int[] exitGateFootprintBlockedCell(World world, Vector3i target,
                                               int[] right, String itemId) {
        for (int step : GameConfig.exitGateFootprintRightSteps()) {
            int blockX = target.x() + right[0] * step;
            int blockZ = target.z() + right[1] * step;
            for (int dy = 0; dy < 4; dy++) {
                if (step == 0 && dy == 0) continue;
                int blockY = target.y() + dy;
                if (!secondPanelCellFree(world, blockX, blockY, blockZ, itemId)) {
                    return new int[]{blockX, blockY, blockZ};
                }
            }
        }
        return null;
    }

    // Is the second panel's cell free (air, or an old Haywire
    // gate panel being re-placed over)? Unknown/unloaded
    // counts as occupied: never overwrite her map blind.
    private boolean secondPanelCellFree(World world, int blockX, int blockY, int blockZ, String itemId) {
        try {
            ChunkStore chunks = world.getChunkStore();
            Ref<ChunkStore> section = chunks.getChunkSectionReferenceAtBlock(blockX, blockY, blockZ);
            if (section == null || !section.isValid()) {
                return false;
            }
            BlockSection cells = chunks.getStore().getComponent(section, BlockSection.getComponentType());
            if (cells == null) {
                return false;
            }
            int index = cells.get(blockX, blockY, blockZ);
            if (index == BlockType.EMPTY_ID) {
                return true;
            }
            BlockType type = BlockType.getAssetMap().getAsset(index);
            return type != null && itemId.equals(type.getId());
        } catch (RuntimeException error) {
            return false;
        }
    }

    // Place panel B: same Haywire gate block, MIRRORED
    // rotation (yaw flipped 180 degrees from panel A, the
    // vanilla double-gate pairing), quiet flags (no
    // neighbour updates, so the fence line does not
    // re-rotate either panel). Async chunk load, world
    // thread — the PenGate pattern.
    private void placeSecondPanel(World world, int blockX, int blockY, int blockZ,
                                  RotationTuple rotation, int panelAYawDegrees, String itemId) {
        int rotationIndex = rotation == null ? 0
                : RotationTuple.index(
                        com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation
                                .ofDegrees(GameConfig.mirroredGateYawDegrees(panelAYawDegrees)),
                        rotation.pitch(), rotation.roll());
        try {
            ChunkStore chunks = world.getChunkStore();
            chunks.getChunkSectionReferenceAtBlockAsync(blockX, blockY, blockZ)
                    .thenAccept(section -> { if (!world.isAlive()) return; world.execute(() -> {
                        try {
                            int index = BlockType.getAssetMap().getIndex(itemId);
                            BlockType type = index < 0 ? null
                                    : BlockType.getAssetMap().getAsset(index);
                            if (type == null || section == null) {
                                log.accept("Haywire: could not place second gate panel at ("
                                        + blockX + "," + blockY + "," + blockZ + ") — gate asset/section missing.");
                                return;
                            }
                            // Quiet combo, same as PenGate.
                            int quiet = 2 | 64 | 128 | 4 | 1024 | 2048 | 4096;
                            BlockOperations.setBlock(chunks, section, blockX, blockY, blockZ,
                                    index, type, rotationIndex, 0, quiet);
                            log.accept("Haywire: second gate panel placed MIRRORED (yaw "
                                    + GameConfig.mirroredGateYawDegrees(panelAYawDegrees)
                                    + ") at ("
                                    + blockX + "," + blockY + "," + blockZ + ").");
                        } catch (RuntimeException error) {
                            log.accept("Haywire: placing second gate panel failed: " + error);
                        }
                    }); })
                    .exceptionally(error -> {
                        log.accept("Haywire: placing second gate panel failed: " + error);
                        return null;
                    });
        } catch (RuntimeException error) {
            log.accept("Haywire: placing second gate panel failed: " + error);
        }
    }

    // Which side of the gate is the coop interior, as the
    // sign GameConfig.templatePenInteriorSide stores: the interior
    // direction is side * (sin(yaw), cos(yaw)) — the engine's
    // door-front convention (DoorBlockUtils.isInFrontOfDoor,
    // verified in the 0.8.1 JAR) — and the interior is the
    // side opposite the placer. Pure maths, harness-tested.
    // Unknown yaw or no placer position: 0 (unknown), and
    // penning falls back to the coop point itself.
    public static int interiorSideFor(int yawDegrees, double gateX, double gateZ,
                               org.joml.Vector3d placerPosition) {
        if (yawDegrees < 0 || placerPosition == null) {
            return 0;
        }
        double yawRadians = Math.toRadians(yawDegrees);
        double frontX = Math.sin(yawRadians);
        double frontZ = Math.cos(yawRadians);
        double placerDotFront = (placerPosition.x() - gateX) * frontX
                + (placerPosition.z() - gateZ) * frontZ;
        return placerDotFront > 0 ? -1 : 1;
    }

    private static void tell(PlayerRef player, String text) {
        if (player != null) {
            player.sendMessage(Message.raw(text));
        }
    }
}
