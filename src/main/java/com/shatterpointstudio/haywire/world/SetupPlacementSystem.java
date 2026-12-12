package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.ArchetypeChunk;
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
import com.hypixel.hytale.server.core.util.Config;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;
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
// Setup only: placing either piece while a match runs is
// refused (placement cancelled, chat explains) — moving the
// coop or a station mid-match would change the game under
// the animals' feet. The vanilla hardwood gate / sign count
// too (fallback if a Haywire copy ever fails to load), so
// in the lobby, placing one of those IS setup — the chat
// message says what just registered, every time.
public final class SetupPlacementSystem extends EntityEventSystem<EntityStore, PlaceBlockEvent> {

    private final HaywireGame game;
    private final Config<GameConfig> gameConfigFile;
    private final Consumer<String> log;

    public SetupPlacementSystem(HaywireGame game, Config<GameConfig> gameConfigFile,
                                Consumer<String> log) {
        super(PlaceBlockEvent.class);
        this.game = game;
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
            if (!penGate && !taskSign) {
                return;
            }
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            World world = commandBuffer.getExternalData().getWorld();
            Vector3i target = event.getTargetBlock();
            if (target == null) {
                return;
            }
            if (game.getState() != GameState.LOBBY) {
                event.setCancelled(true);
                tell(player, "Haywire: setup pieces can only be placed in the lobby — "
                        + "a match is running, so that placement was refused.");
                return;
            }
            // Block centre: the coop/station circle is around
            // the middle of the placed block, at its base.
            double x = target.x() + 0.5;
            double y = target.y();
            double z = target.z() + 0.5;
            GameConfig config = game.getGameConfig();
            if (penGate) {
                config.penX = x;
                config.penY = y;
                config.penZ = z;
                config.penSet = true;
                config.farmWorld = world.getName();
                gameConfigFile.save();
                tell(player, "Haywire: pen gate placed — coop set to (" + x + ", " + y + ", " + z
                        + ") and saved. Animals hold F at this gate to rescue; "
                        + "the farmer pens by carrying an animal into its circle.");
                log.accept("Haywire: pen gate placed by "
                        + (player == null ? "?" : player.getUsername())
                        + " — coop set to (" + x + ", " + y + ", " + z + ").");
                return;
            }
            int slot = config.firstEmptyTaskStationSlot();
            if (slot < 0) {
                event.setCancelled(true);
                tell(player, "Haywire: all 6 task station slots are full — that sign was not placed. "
                        + "Use /haywiretask clear to start over.");
                return;
            }
            String name = TaskManager.DEFAULT_NAMES[
                    Math.min(slot - 1, TaskManager.DEFAULT_NAMES.length - 1)];
            for (int other = 1; other <= TaskManager.MAX_STATIONS; other++) {
                if (config.isTaskStationSet(other) && config.taskStationName(other).equalsIgnoreCase(name)) {
                    name = name + " " + slot;
                    break;
                }
            }
            config.setTaskStation(slot, name, x, y, z);
            config.setTaskStationHasSign(slot, true);
            config.farmWorld = world.getName();
            gameConfigFile.save();
            tell(player, "Haywire: task sign placed — station " + slot + " \"" + name
                    + "\" registered at (" + x + ", " + y + ", " + z + ") and saved. "
                    + config.definedTaskStationCount() + " station(s) defined. "
                    + "Run /haywiretask sign again for the next sign.");
            log.accept("Haywire: task sign placed by "
                    + (player == null ? "?" : player.getUsername())
                    + " — station " + slot + " \"" + name + "\" at (" + x + ", " + y + ", " + z + ").");
        } catch (RuntimeException error) {
            log.accept("Haywire: registering a placed setup piece failed: " + error);
        }
    }

    private static void tell(PlayerRef player, String text) {
        if (player != null) {
            player.sendMessage(Message.raw(text));
        }
    }
}
