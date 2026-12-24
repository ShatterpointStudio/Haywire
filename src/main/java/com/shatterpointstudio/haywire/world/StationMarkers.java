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
// Alayna chose the under-construction sign as the station model:
// aim at the sign, see its name in the vanilla crosshair prompt,
// right-click to start working it, F for PRESS NOW.
//
// PER-STATION VARIANTS (Alayna, 2026-12-12): each station slot
// has its OWN sign block type (Haywire_TaskSign1..6). With one
// shared sign type, the per-player prompt text had to guess the
// nearest station and flipped names while rotating around an
// inactive sign. A variant's prompt identity is exact: active
// shows that station's name, inactive/completed shows nothing.
// Already-placed legacy Haywire_TaskSign blocks are migrated to
// their slot variant at scramble, preserving rotation — same
// look, same cell, only the block id changes. Final release:
// stations spawn as prefab structures per task type, so these
// variants are the interim identity system.
//
// GLOW ON THE SIGN ITSELF (Alayna, 2026-12-12): the first glow
// was an invisible light block above the sign and she could not
// see it in daylight. Each variant now has On/Off block states
// (the EntitysRealm Generator_Light mechanism, learned not
// copied): On carries faint amber sparkle particles around
// the sign (Haywire_StationGlow system, no Light — light
// pools lit entities strangely, Alayna 2026-12-12; there is
// no emissive/outline field for blocks in 0.8.1, particles
// are the faint-outline feel), Off carries none. Farmer release switches active signs
// On; completion and match end switch them Off. Leftover legacy
// glow blocks above signs are removed during cleanup.
//
// SAFETY (never damage Alayna's map):
//   - A temporary sign is only placed into an EMPTY cell, or
//     adopted if a Haywire sign is already there.
//   - Migration only swaps a Haywire sign (legacy or wrong
//     slot) for the correct variant, preserving rotation.
//   - Anything else in a cell is left alone and logged; the
//     station still works by proximity/right-click fallbacks.
//   - Removal only removes Haywire signs/glow leftovers.
//
// THREADING: chunk sections load asynchronously; block changes
// run on the world thread via world.execute(). A generation
// counter stops queued work landing after the match ended.
public final class StationMarkers {

    // Legacy single sign id (already-placed signs migrate).
    static final String SIGN_BLOCK_ID = SetupItems.TASK_SIGN_ITEM;

    // Legacy invisible glow block: no longer placed, only
    // removed when found above a sign during cleanup.
    static final String GLOW_BLOCK_ID = "Haywire_StationGlow";

    // Block state names on every sign variant.
    static final String STATE_ON = "On";
    static final String STATE_OFF = "Off";

    public record SignBlockPos(int x, int y, int z) {
    }

    private final Consumer<String> log;
    private int sectionFailuresLogged = 0;

    // Stations of THIS bridge's match, for mapping a sign block
    // interaction back to its station (HaywireTaskInteraction,
    // routed by MatchRegistry to the clicker's own match).
    // Per-instance, never static: with concurrent matches a
    // shared list would let one match's scramble/cleanup rewrite
    // another match's sign mapping mid-game.
    private volatile List<TaskManager.StationView> knownStations = List.of();

    // station slot -> temporary sign block we placed/adopted.
    private final Map<Integer, SignBlockPos> signs = new HashMap<>();
    private World signWorld;

    // Bumped on every spawn/clear, so queued work that runs
    // after a clear does not leak into the lobby.
    private int generation;

    public StationMarkers(Consumer<String> log) {
        this.log = log;
    }

    public static SignBlockPos signBlockPos(double x, double y, double z) {
        return new SignBlockPos(
                (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    // Is this block id one of ours (legacy, variant, or a
    // generated state variant like *Haywire_TaskSign4_On)?
    public static boolean isHaywireSign(String blockId) {
        if (blockId == null) {
            return false;
        }
        String id = blockId.startsWith("*") ? blockId.substring(1) : blockId;
        return SIGN_BLOCK_ID.equals(id)
                || SetupItems.isTaskSignVariant(id)
                || id.startsWith(SIGN_BLOCK_ID + "_")
                || (id.length() > SIGN_BLOCK_ID.length() + 1
                        && SetupItems.isTaskSignVariant(
                                id.substring(0, SIGN_BLOCK_ID.length() + 1)));
    }

    // May a temporary sign go into a cell holding this block?
    public static boolean canPlaceSign(String currentBlockId) {
        return currentBlockId == null
                || currentBlockId.isEmpty()
                || BlockType.EMPTY_KEY.equals(currentBlockId)
                || isHaywireSign(currentBlockId);
    }

    // Which station a sign block belongs to: nearest known
    // station to the block centre within 2 blocks, else -1.
    public int stationIndexNearBlock(int blockX, int blockY, int blockZ) {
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

    // Scramble start: migrate placed signs to their slot
    // variant (inactive included, so their prompt is none),
    // place temporary variant signs at active stations with
    // no placed sign, and make sure every sign starts Off.
    public void spawnAll(World world, List<TaskManager.StationView> stations) {
        clearAll();
        sectionFailuresLogged = 0;
        if (world == null || stations == null || !world.isAlive()) {
            if (world != null) logSectionFailure("place task signs",
                    new IllegalStateException("world '" + world.getName() + "' is not alive"));
            return;
        }
        knownStations = List.copyOf(stations);
        signWorld = world;
        int spawnGeneration = ++generation;
        int temporary = 0;
        int placed = 0;
        for (TaskManager.StationView station : stations) {
            SignBlockPos pos = signBlockPos(station.x(), station.y(), station.z());
            removeLegacyGlow(world, pos, spawnGeneration);
            if (station.hasSign()) {
                placed++;
                migratePlacedSign(world, station, pos, spawnGeneration);
            } else if (station.active()) {
                temporary++;
                signs.put(station.index(), pos);
                placeSign(world, station, pos, spawnGeneration);
            }
        }
        log.accept("Haywire: task signs ready — " + placed
                + " placed sign(s) migrated to per-station variants, "
                + temporary + " temporary sign(s) going up. "
                + "Hover a sign for its name; approach for the action hint.");
    }

    private void placeSign(World world, TaskManager.StationView station,
                           SignBlockPos pos, int spawnGeneration) {
        String variantId = SetupItems.taskSignItemForSlot(station.index());
        withSection(world, pos, spawnGeneration, (chunks, section) -> {
            if (!pos.equals(signs.get(station.index()))) {
                return;
            }
            String currentId = currentBlockId(chunks, section, pos);
            if (!canPlaceSign(currentId)) {
                signs.remove(station.index(), pos);
                log.accept("Haywire: no task sign at station " + station.index()
                        + " \"" + station.name() + "\" — that spot already holds "
                        + currentId + ", so nothing was overwritten. "
                        + "The station still works by standing there.");
                return;
            }
            if (!variantId.equals(currentId)) {
                setBlock(chunks, section, pos, variantId,
                        rotationIndex(chunks, section, pos), filler(chunks, section, pos));
            }
            applyState(chunks, section, station, pos, false);
        }, "place the sign for task station " + station.index());
    }

    // Swap a placed legacy/wrong-slot sign for this slot's
    // variant, preserving rotation and filler. A cell holding
    // anything else is Alayna's map: log and leave it.
    private void migratePlacedSign(World world, TaskManager.StationView station,
                                   SignBlockPos pos, int spawnGeneration) {
        String variantId = SetupItems.taskSignItemForSlot(station.index());
        withSection(world, pos, spawnGeneration, (chunks, section) -> {
            String currentId = currentBlockId(chunks, section, pos);
            if (BlockType.EMPTY_KEY.equals(currentId)) {
                log.accept("Haywire: station " + station.index() + " \"" + station.name()
                        + "\" is marked as having a placed sign, but its cell is empty — "
                        + "re-place it with /haywiretask sign in the lobby.");
                return;
            }
            if (!isHaywireSign(currentId)) {
                log.accept("Haywire: station " + station.index() + " \"" + station.name()
                        + "\" sign cell holds " + currentId
                        + ", not a Haywire sign — leaving it alone.");
                return;
            }
            if (!variantId.equals(currentId)) {
                setBlock(chunks, section, pos, variantId,
                        rotationIndex(chunks, section, pos), filler(chunks, section, pos));
                log.accept("Haywire: migrated station " + station.index()
                        + " sign " + currentId + " -> " + variantId
                        + " (per-station prompt identity).");
            }
            applyState(chunks, section, station, pos, false);
        }, "migrate the sign for task station " + station.index());
    }

    // Farmer released: active incomplete signs sparkle amber
    // (On state particles, no Light on entities).
    // Inactive/completed signs are switched Off. Daylight
    // visibility is the live check — log says exactly what
    // was lit so a dark sign can be pinpointed.
    public void spawnGlowAll(World world, List<TaskManager.StationView> stations,
                             boolean enabled) {
        if (world == null || stations == null || !world.isAlive()) {
            if (world != null) logSectionFailure("light task stations",
                    new IllegalStateException("world '" + world.getName() + "' is not alive"));
            return;
        }
        signWorld = world;
        knownStations = List.copyOf(stations);
        int glowGeneration = generation;
        int lit = 0;
        for (TaskManager.StationView station : stations) {
            SignBlockPos pos = signBlockPos(station.x(), station.y(), station.z());
            removeLegacyGlow(world, pos, glowGeneration);
            boolean on = enabled && station.active() && !station.completed();
            if (on) {
                lit++;
            }
            setSignGlow(world, station, pos, on, glowGeneration);
        }
        log.accept("Haywire: station glow " + (enabled ? "on" : "disabled")
                + " — " + lit + " active sign(s) sparkling faint amber (particles, no light).");
    }

    private void setSignGlow(World world, TaskManager.StationView station,
                             SignBlockPos pos, boolean on, int glowGeneration) {
        withSection(world, pos, glowGeneration, (chunks, section) -> {
            String currentId = currentBlockId(chunks, section, pos);
            if (!isHaywireSign(currentId)) {
                if (on) {
                    log.accept("Haywire: no station glow at station " + station.index()
                            + " \"" + station.name() + "\" — sign cell holds "
                            + currentId + ", not a Haywire sign.");
                }
                return;
            }
            applyState(chunks, section, station, pos, on);
        }, "light task station " + station.index());
    }

    // Switch one sign block to its On/Off state. Pass the
    // BASE variant type (EntitysRealm MapBlocks pattern):
    // the already-in-state check compares against the passed
    // type, so the base always proceeds. Rotation is kept by
    // setBlockInteractionState itself.
    private void applyState(ChunkStore chunks, Ref<ChunkStore> section,
                            TaskManager.StationView station, SignBlockPos pos,
                            boolean on) {
        String variantId = SetupItems.taskSignItemForSlot(station.index());
        int index = BlockType.getAssetMap().getIndex(variantId);
        BlockType base = index < 0 ? null : BlockType.getAssetMap().getAsset(index);
        if (base == null) {
            log.accept("Haywire: task sign variant '" + variantId
                    + "' does not exist — station " + station.index()
                    + " has no sign glow/prompt identity.");
            return;
        }
        if (base.getBlockForState(on ? STATE_ON : STATE_OFF) == null) {
            log.accept("Haywire: task sign variant '" + variantId + "' has no '"
                    + (on ? STATE_ON : STATE_OFF) + "' state (states="
                    + (base.getState() == null ? "none" : base.getState().getStateNames())
                    + ") — glow state not applied.");
            return;
        }
        BlockOperations.setBlockInteractionState(chunks, section,
                pos.x(), pos.y(), pos.z(), base, on ? STATE_ON : STATE_OFF, true);
    }

    // One station completed: glow off, temporary sign removed
    // (placed signs stay, prompt becomes none via hints).
    public void remove(int stationIndex) {
        World world = signWorld;
        TaskManager.StationView station = null;
        for (TaskManager.StationView view : knownStations) {
            if (view.index() == stationIndex) {
                station = view;
                break;
            }
        }
        SignBlockPos temporaryPos = signs.get(stationIndex);
        if (world != null && station != null) {
            SignBlockPos pos = signBlockPos(station.x(), station.y(), station.z());
            // Temporary signs are removed below: do not queue
            // an Off state change that could land after the
            // removal and resurrect a sign in the empty cell.
            if (temporaryPos == null) {
                setSignGlow(world, station, pos, false, generation);
            }
            removeLegacyGlow(world, pos, generation);
        }
        SignBlockPos pos = signs.remove(stationIndex);
        if (pos == null || world == null) {
            return;
        }
        removeBlock(world, pos);
    }

    // Match end / shutdown: every known sign Off, temporary
    // signs removed, legacy glow leftovers removed.
    public void clearAll() {
        generation++;
        World world = signWorld;
        List<TaskManager.StationView> known = knownStations;
        knownStations = List.of();
        Map<Integer, SignBlockPos> temporary = new HashMap<>(signs);
        signs.clear();
        if (world == null) {
            return;
        }
        int clearGeneration = generation;
        for (TaskManager.StationView station : known) {
            SignBlockPos pos = signBlockPos(station.x(), station.y(), station.z());
            removeLegacyGlow(world, pos, clearGeneration);
            if (!temporary.containsKey(station.index())) {
                setSignGlow(world, station, pos, false, clearGeneration);
            }
        }
        for (SignBlockPos pos : temporary.values()) {
            removeBlock(world, pos);
        }
        if (!temporary.isEmpty()) {
            log.accept("Haywire: removed " + temporary.size() + " temporary task sign(s).");
        }
    }

    private void removeLegacyGlow(World world, SignBlockPos signPos, int workGeneration) {
        SignBlockPos glow = new SignBlockPos(signPos.x(), signPos.y() + 1, signPos.z());
        withSection(world, glow, workGeneration, (chunks, section) -> {
            if (GLOW_BLOCK_ID.equals(currentBlockId(chunks, section, glow))) {
                setBlock(chunks, section, glow, BlockType.EMPTY_KEY, 0, 0);
                log.accept("Haywire: removed leftover legacy station glow above ("
                        + glow.x() + "," + glow.y() + "," + glow.z() + ").");
            }
        }, "remove a leftover station glow");
    }

    private void removeBlock(World world, SignBlockPos pos) {
        int removeGeneration = generation;
        withSection(world, pos, removeGeneration, (chunks, section) -> {
            if (isHaywireSign(currentBlockId(chunks, section, pos))) {
                setBlock(chunks, section, pos, BlockType.EMPTY_KEY, 0, 0);
            }
        }, "remove a temporary task sign");
    }


    // Section work failures (dead world, chunk load) log at
    // most 3 times total: a crashed farm copy used to log
    // one line per station per glow pass (2026-12-15).
    private void logSectionFailure(String what, Throwable error) {
        if (sectionFailuresLogged < 3) {
            sectionFailuresLogged++;
            log.accept("Haywire: could not " + what + ": " + error
                    + (sectionFailuresLogged == 3 ? " (further station failures suppressed)" : ""));
        }
    }

    private interface SectionWork {
        void run(ChunkStore chunks, Ref<ChunkStore> section);
    }

    // Async chunk load, then world-thread work, generation
    // guarded. Failures log and never break the match.
    private void withSection(World world, SignBlockPos pos, int workGeneration,
                             SectionWork work, String what) {
        if (world == null || !world.isAlive()) {
            logSectionFailure(what, new IllegalStateException(
                    "world '" + (world == null ? "null" : world.getName()) + "' is not alive"));
            return;
        }
        try {
            ChunkStore chunks = world.getChunkStore();
            chunks.getChunkSectionReferenceAtBlockAsync(pos.x(), pos.y(), pos.z())
                    .thenAccept(section -> { if (!world.isAlive()) return; world.execute(() -> {
                        if (workGeneration != generation || section == null) {
                            return;
                        }
                        try {
                            work.run(chunks, section);
                        } catch (RuntimeException error) {
                            logSectionFailure(what, error);
                        }
                    }); })
                    .exceptionally(error -> {
                        logSectionFailure(what, error);
                        return null;
                    });
        } catch (RuntimeException error) {
            logSectionFailure(what, error);
        }
    }

    private BlockSection cells(ChunkStore chunks, Ref<ChunkStore> section) {
        return chunks.getStore().getComponent(section, BlockSection.getComponentType());
    }

    private int rotationIndex(ChunkStore chunks, Ref<ChunkStore> section, SignBlockPos pos) {
        BlockSection cells = cells(chunks, section);
        return cells == null ? 0 : cells.getRotationIndex(pos.x(), pos.y(), pos.z());
    }

    private int filler(ChunkStore chunks, Ref<ChunkStore> section, SignBlockPos pos) {
        BlockSection cells = cells(chunks, section);
        return cells == null ? 0 : cells.getFiller(pos.x(), pos.y(), pos.z());
    }

    private String currentBlockId(ChunkStore chunks, Ref<ChunkStore> section, SignBlockPos pos) {
        BlockSection cells = cells(chunks, section);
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
                          SignBlockPos pos, String blockId,
                          int rotationIndex, int filler) {
        int index = BlockType.getAssetMap().getIndex(blockId);
        BlockType type = index < 0 ? null : BlockType.getAssetMap().getAsset(index);
        if (type == null) {
            log.accept("Haywire: task sign block '" + blockId + "' does not exist — "
                    + "stations still work, they just have no sign.");
            return;
        }
        BlockOperations.setBlock(chunks, section, pos.x(), pos.y(), pos.z(),
                index, type, rotationIndex, filler, 0);
    }
}
