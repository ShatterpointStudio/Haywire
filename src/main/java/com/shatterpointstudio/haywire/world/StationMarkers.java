package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.shatterpointstudio.haywire.game.TaskManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

// StationMarkers — the under-construction signs on task stations.
// =================================================================
// BEGINNER NOTE — what is this file?
// Alayna asked (2026-12-11) for a vanilla-style hover prompt on
// task locations, like "press F to close" on a door, and chose
// the under-construction sign as the station model: aim at the
// sign, see "BREAK IT [F]", press F for the skill-check.
//
// Two earlier attempts failed live, and both lessons are baked
// into this version:
//   1. An INVISIBLE marker entity showed no prompt — there was
//      nothing to aim at.
//   2. A Haywire_TaskSign MODEL asset pointing at the vanilla
//      sign's model/texture files failed asset validation and
//      shut the server down (2026-12-11, 0.8.1 log). Model
//      assets are character-style assets: their Model/Texture
//      paths must live under Characters/, NPC/, Items/ or VFX/,
//      and the sign's files live under Blocks/. Items/blocks
//      may reference Blocks/ — model assets may not.
//
// So stations now get the REAL sign BLOCK: the same
// Haywire_TaskSign block Alayna places herself with
// /haywiretask sign (it inherits the vanilla
// Furniture_Construction_Sign, plus Haywire's BREAK IT hint and
// task Use interaction — see the item JSON). At scramble start
// each active station with no placed sign gets a temporary
// sign block; it is removed when that station completes, and
// all of them are removed at match end and shutdown. Stations
// where Alayna placed a sign herself already have their sign
// in the world and are left completely alone.
//
// SAFETY (never damage Alayna's map):
//   - A temporary sign is only placed into an EMPTY cell, or
//     adopted if a Haywire sign is already there (a leftover
//     from a crashed match, which this then cleans up).
//   - If the cell holds anything else, nothing is overwritten:
//     the log says so and the station still works by standing
//     in its circle and pressing F, as before.
//   - Removal only ever removes a cell that still holds the
//     Haywire sign block, and restores it to empty — the cell
//     was empty before, so empty is the original state.
//   - A hard server crash mid-match can still leave temporary
//     signs standing; the next match adopts and removes them,
//     or they can be broken by hand.
//
// THREADING: chunk sections load asynchronously; the actual
// block change runs on the world thread via world.execute(),
// the same rule as the rest of Haywire's world changes. A
// generation counter stops a queued placement from landing
// after the match already ended.
public final class StationMarkers {

    // The sign block placed at stations with no placed sign.
    // Same id as the item /haywiretask sign gives (SetupItems).
    static final String SIGN_BLOCK_ID = SetupItems.TASK_SIGN_ITEM;

    // The invisible warm light block above an active sign
    // while PLAYING (station glow, Alayna 2026-12-12; pattern
    // learned from EntitysRealm's LeverGlow). Placed only
    // into an empty cell, removed on completion/match end.
    static final String GLOW_BLOCK_ID = "Haywire_StationGlow";

    // One temporary sign block's cell.
    public record SignBlockPos(int x, int y, int z) {
    }

    private final Consumer<String> log;

    // Stations of the current match, for mapping a sign block
    // Use back to its station (HaywireTaskInteraction).
    private static volatile List<TaskManager.StationView> knownStations = List.of();

    // station slot -> temporary sign block we placed/adopted.
    private final Map<Integer, SignBlockPos> signs = new HashMap<>();
    // station slot -> glow block cell we placed/adopted.
    private final Map<Integer, SignBlockPos> glows = new HashMap<>();
    private World signWorld;

    // Bumped on every spawn/clear, so a queued placement that
    // runs after a clear does not leak signs into the lobby.
    private int generation;

    public StationMarkers(Consumer<String> log) {
        this.log = log;
    }

    // The block cell a station's temporary sign belongs in:
    // the cell containing the station point. A placed sign
    // registers its block centre (x + 0.5, base y, z + 0.5) and
    // /haywiretask add registers where Alayna stood (her feet),
    // so flooring lands in the right cell either way.
    public static SignBlockPos signBlockPos(double x, double y, double z) {
        return new SignBlockPos(
                (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    // May a temporary sign go into a cell holding this block?
    // Only empty cells (place) or an existing Haywire sign
    // (adopt a leftover). Anything else is Alayna's map and is
    // never overwritten.
    public static boolean canPlaceSign(String currentBlockId) {
        return currentBlockId == null
                || currentBlockId.isEmpty()
                || BlockType.EMPTY_KEY.equals(currentBlockId)
                || SIGN_BLOCK_ID.equals(currentBlockId);
    }

    // Which station a sign block belongs to: nearest known
    // station to the block centre within 2 blocks, else -1.
    public static int stationIndexNearBlock(int blockX, int blockY, int blockZ) {
        double centreX = blockX + 0.5;
        double centreZ = blockZ + 0.5;
        int best = -1;
        double bestDistance = 2.0;
        for (TaskManager.StationView station : knownStations) {
            double dx = station.x() - centreX;
            double dy = station.y() - blockY;
            double dz = station.z() - centreZ;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = station.index();
            }
        }
        return best;
    }

    // Place a temporary sign at every ACTIVE station that has
    // no placed sign, on the farm world. Inactive stations
    // (beyond the scaling table) get none — aiming at one
    // should not promise a task that is not live. A sign that
    // fails to place must never break the match.
    public void spawnAll(World world, List<TaskManager.StationView> stations) {
        clearAll();
        if (world == null || stations == null) {
            return;
        }
        knownStations = List.copyOf(stations);
        signWorld = world;
        int spawnGeneration = ++generation;
        List<TaskManager.StationView> active = stations.stream()
                .filter(TaskManager.StationView::active)
                .filter(station -> !station.hasSign())
                .toList();
        long placedSigns = stations.stream()
                .filter(TaskManager.StationView::active)
                .filter(TaskManager.StationView::hasSign)
                .count();
        for (TaskManager.StationView station : active) {
            SignBlockPos pos = signBlockPos(station.x(), station.y(), station.z());
            signs.put(station.index(), pos);
            placeSign(world, station, pos, spawnGeneration);
        }
        log.accept("Haywire: task signs going up at " + active.size() + " active station(s)"
                + (placedSigns > 0
                        ? " (" + placedSigns + " station(s) already have a placed sign block)"
                        : "")
                + " — aim at a sign for its prompt, right-click to start, F for PRESS NOW.");
    }

    private void placeSign(World world, TaskManager.StationView station,
                           SignBlockPos pos, int spawnGeneration) {
        try {
            ChunkStore chunks = world.getChunkStore();
            chunks.getChunkSectionReferenceAtBlockAsync(pos.x(), pos.y(), pos.z())
                    .thenAccept(section -> world.execute(() -> {
                        // Generation + still-tracked checks: a
                        // station that completed (or a match that
                        // ended) before this queued placement ran
                        // must not get a leaked sign afterwards.
                        if (spawnGeneration != generation || section == null
                                || !pos.equals(signs.get(station.index()))) {
                            return;
                        }
                        try {
                            String currentId = currentBlockId(chunks, section, pos);
                            if (!canPlaceSign(currentId)) {
                                signs.remove(station.index(), pos);
                                log.accept("Haywire: no task sign at station " + station.index()
                                        + " \"" + station.name() + "\" — that spot already holds "
                                        + currentId + ", so nothing was overwritten. "
                                        + "The station still works by standing there and pressing F.");
                                return;
                            }
                            if (!SIGN_BLOCK_ID.equals(currentId)) {
                                setBlock(chunks, section, pos, SIGN_BLOCK_ID);
                            }
                        } catch (RuntimeException error) {
                            log.accept("Haywire: could not place the sign for task station "
                                    + station.index() + " \"" + station.name() + "\": " + error
                                    + " (the station still works without the sign).");
                        }
                    }))
                    .exceptionally(error -> {
                        log.accept("Haywire: could not place the sign for task station "
                                + station.index() + " \"" + station.name() + "\": " + error
                                + " (the station still works without the sign).");
                        return null;
                    });
        } catch (RuntimeException error) {
            log.accept("Haywire: could not place the sign for task station "
                    + station.index() + " \"" + station.name() + "\": " + error
                    + " (the station still works without the sign).");
        }
    }

    // Light every ACTIVE, incomplete station (farmer released,
    // PLAYING starts). Glow sits in the cell ABOVE the sign,
    // like EntitysRealm's lever glow above its bulbs: a light
    // on the sign itself would also shine from its own cell.
    // Only into an empty cell (or an adopted leftover glow) —
    // a blocked cell just means that station does not glow.
    public void spawnGlowAll(World world, List<TaskManager.StationView> stations,
                             boolean enabled) {
        clearGlow();
        if (!enabled || world == null || stations == null) {
            return;
        }
        signWorld = world;
        int glowGeneration = generation;
        int lit = 0;
        for (TaskManager.StationView station : stations) {
            if (!station.active() || station.completed()) {
                continue;
            }
            SignBlockPos sign = signBlockPos(station.x(), station.y(), station.z());
            SignBlockPos glow = new SignBlockPos(sign.x(), sign.y() + 1, sign.z());
            glows.put(station.index(), glow);
            placeGlow(world, station, glow, glowGeneration);
            lit++;
        }
        log.accept("Haywire: station glow on at " + lit
                + " active station(s) (warm light above each sign).");
    }

    private void placeGlow(World world, TaskManager.StationView station,
                           SignBlockPos pos, int glowGeneration) {
        try {
            ChunkStore chunks = world.getChunkStore();
            chunks.getChunkSectionReferenceAtBlockAsync(pos.x(), pos.y(), pos.z())
                    .thenAccept(section -> world.execute(() -> {
                        if (glowGeneration != generation || section == null
                                || !pos.equals(glows.get(station.index()))) {
                            return;
                        }
                        try {
                            String currentId = currentBlockId(chunks, section, pos);
                            boolean empty = currentId == null || currentId.isEmpty()
                                    || BlockType.EMPTY_KEY.equals(currentId);
                            if (!empty && !GLOW_BLOCK_ID.equals(currentId)) {
                                glows.remove(station.index(), pos);
                                log.accept("Haywire: no station glow at station "
                                        + station.index() + " \"" + station.name()
                                        + "\" — the cell above the sign holds "
                                        + currentId + ", so nothing was overwritten.");
                                return;
                            }
                            if (!GLOW_BLOCK_ID.equals(currentId)) {
                                setBlock(chunks, section, pos, GLOW_BLOCK_ID);
                            }
                        } catch (RuntimeException error) {
                            log.accept("Haywire: could not light station "
                                    + station.index() + ": " + error);
                        }
                    }))
                    .exceptionally(error -> {
                        log.accept("Haywire: could not light station "
                                + station.index() + ": " + error);
                        return null;
                    });
        } catch (RuntimeException error) {
            log.accept("Haywire: could not light station "
                    + station.index() + ": " + error);
        }
    }

    // Remove every glow block (match end / shutdown / re-light).
    public void clearGlow() {
        if (glows.isEmpty()) {
            return;
        }
        Map<Integer, SignBlockPos> copy = new HashMap<>(glows);
        glows.clear();
        World world = signWorld;
        if (world == null) {
            return;
        }
        for (SignBlockPos pos : copy.values()) {
            removeBlock(world, pos, GLOW_BLOCK_ID);
        }
    }

    // Remove one station's temporary sign (it completed —
    // aiming at a finished station should not promise another
    // task). Idempotent; a station with no temporary sign
    // (placed sign, or placement refused) is a quiet no-op.
    public void remove(int stationIndex) {
        // Completed stations stop glowing, sign or no sign.
        SignBlockPos glow = glows.remove(stationIndex);
        if (glow != null && signWorld != null) {
            removeBlock(signWorld, glow, GLOW_BLOCK_ID);
        }
        SignBlockPos pos = signs.remove(stationIndex);
        World world = signWorld;
        if (pos == null || world == null) {
            return;
        }
        removeSign(world, pos);
    }

    // Remove every temporary sign (match end / shutdown).
    public void clearAll() {
        generation++;
        clearGlow();
        knownStations = List.of();
        if (signs.isEmpty()) {
            return;
        }
        Map<Integer, SignBlockPos> copy = new HashMap<>(signs);
        signs.clear();
        World world = signWorld;
        if (world == null) {
            return;
        }
        for (SignBlockPos pos : copy.values()) {
            removeSign(world, pos);
        }
        log.accept("Haywire: removed " + copy.size() + " temporary task sign(s).");
    }

    private void removeSign(World world, SignBlockPos pos) {
        removeBlock(world, pos, SIGN_BLOCK_ID);
    }

    private void removeBlock(World world, SignBlockPos pos, String blockId) {
        try {
            ChunkStore chunks = world.getChunkStore();
            chunks.getChunkSectionReferenceAtBlockAsync(pos.x(), pos.y(), pos.z())
                    .thenAccept(section -> world.execute(() -> {
                        if (section == null) {
                            return;
                        }
                        try {
                            // Only ever remove our own sign, and
                            // restore the empty cell it came from.
                            if (blockId.equals(currentBlockId(chunks, section, pos))) {
                                setBlock(chunks, section, pos, BlockType.EMPTY_KEY);
                            }
                        } catch (RuntimeException error) {
                            log.accept("Haywire: could not remove a temporary task sign: " + error);
                        }
                    }))
                    .exceptionally(error -> {
                        log.accept("Haywire: could not remove a temporary task sign: " + error);
                        return null;
                    });
        } catch (RuntimeException error) {
            log.accept("Haywire: could not remove a temporary task sign: " + error);
        }
    }

    private String currentBlockId(ChunkStore chunks, Ref<ChunkStore> section, SignBlockPos pos) {
        BlockSection cells = chunks.getStore().getComponent(section, BlockSection.getComponentType());
        if (cells == null) {
            return BlockType.EMPTY_KEY;
        }
        int current = cells.get(pos.x(), pos.y(), pos.z());
        if (current == BlockType.EMPTY_ID) {
            return BlockType.EMPTY_KEY;
        }
        BlockType type = BlockType.getAssetMap().getAsset(current);
        return type == null ? "" : type.getId();
    }

    private void setBlock(ChunkStore chunks, Ref<ChunkStore> section,
                          SignBlockPos pos, String blockId) {
        int index = BlockType.getAssetMap().getIndex(blockId);
        BlockType type = index < 0 ? null : BlockType.getAssetMap().getAsset(index);
        if (type == null) {
            log.accept("Haywire: task sign block '" + blockId + "' does not exist — "
                    + "stations still work, they just have no sign.");
            return;
        }
        BlockOperations.setBlock(chunks, section, pos.x(), pos.y(), pos.z(),
                index, type, 0, 0, 0);
    }
}
