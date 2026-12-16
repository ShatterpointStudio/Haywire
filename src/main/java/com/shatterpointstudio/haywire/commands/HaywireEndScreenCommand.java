package com.shatterpointstudio.haywire.commands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.DefaultArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.config.GameConfigStore;
import com.shatterpointstudio.haywire.world.WorldBridge;
import com.shatterpointstudio.haywire.world.WorldIdentity;

import org.joml.Vector3d;

// HaywireEndScreenCommand — operator setup for the two end
// screen camera shots (Alayna, 2026-12-16).
//   /haywireendscreen set --winner=animals
//   /haywireendscreen set --winner=farmer
//   /haywireendscreen where
//   /haywireendscreen preview --winner=animals
//   /haywireendscreen exit
// Stand/fly in the template editor where the camera should
// be, look at the farm, run set. Position + look direction
// are saved to instance.json. Unset shot never blocks a
// match: recap shows text over the player's current view.
public class HaywireEndScreenCommand extends AbstractPlayerCommand {
    private final HaywireGame game;
    private final GameConfigStore gameConfigFile;
    private final WorldBridge worldBridge;
    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "set, where, preview or exit", ArgTypes.STRING);
    private final DefaultArg<String> winnerArg =
            withDefaultArg("winner", "animals or farmer", ArgTypes.STRING, "", "none");

    public HaywireEndScreenCommand(HaywireGame game, GameConfigStore gameConfigFile,
                                   WorldBridge worldBridge) {
        super("haywireendscreen", "Haywire setup: end screen camera shots (operator only).");
        this.game = game;
        this.gameConfigFile = gameConfigFile;
        this.worldBridge = worldBridge;
    }

    @Override
    protected void execute(CommandContext context, Store<EntityStore> store,
                           Ref<EntityStore> ref, PlayerRef playerRef, World world) {
        String permission = getPermission();
        if (permission != null && !context.sender().hasPermission(permission)) {
            CommandReplies.reply(context, "Haywire: you do not have permission to use /haywireendscreen (operator only).");
            return;
        }
        String action = context.get(actionArg);
        if (action == null) { sendUsage(context); return; }
        switch (action.toLowerCase()) {
            case "set" -> setShot(context, playerRef, world);
            case "where" -> showShots(context);
            case "preview" -> preview(context, playerRef, world);
            case "exit" -> {
                worldBridge.exitEndScreenPreview(playerRef);
                CommandReplies.reply(context, "Haywire: end screen preview off — camera back to normal.");
            }
            default -> sendUsage(context);
        }
    }

    private Boolean parseWinner(CommandContext context) {
        String winner = context.get(winnerArg);
        if (winner == null) return null;
        return switch (winner.toLowerCase()) {
            case "animals", "animal", "chickens" -> Boolean.TRUE;
            case "farmer" -> Boolean.FALSE;
            default -> null;
        };
    }

    private boolean refuseWrongWorld(CommandContext context, World world, String what) {
        if (WorldIdentity.farmLayout(world, game.getGameConfig()) == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context, WorldIdentity.refusalForFarmSetup(world, game.getGameConfig(), what));
            return true;
        }
        return false;
    }

    private void setShot(CommandContext context, PlayerRef playerRef, World world) {
        Boolean animals = parseWinner(context);
        if (animals == null) {
            CommandReplies.reply(context, "Haywire: say which shot: /haywireendscreen set --winner=animals or --winner=farmer");
            return;
        }
        if (refuseWrongWorld(context, world, "Setting the end screen shot")) return;
        if (game.getState() != GameState.LOBBY) {
            CommandReplies.reply(context, "Haywire: end screen shots are setup only — wait for the match to finish.");
            return;
        }
        Vector3d feet = playerRef.getTransform().getPosition();
        // Camera sits at eye height above where you stand/fly.
        Vector3d eye = new Vector3d(feet.x(), feet.y() + 1.62, feet.z());
        double yaw = playerRef.getHeadRotation().yaw();
        double pitch = playerRef.getHeadRotation().pitch();
        game.getGameConfig().setEndScreenShot(animals, eye, yaw, pitch);
        gameConfigFile.save().whenComplete((ignored, error) -> {
            if (error != null) CommandReplies.reply(context, "Haywire: saving end screen shot failed: " + error);
        });
        CommandReplies.reply(context, "Haywire: " + (animals ? "animals-win" : "farmer-win")
                + " end screen shot set at (" + round(eye.x()) + ", " + round(eye.y()) + ", "
                + round(eye.z()) + ") looking yaw " + Math.round(Math.toDegrees(yaw))
                + " pitch " + Math.round(Math.toDegrees(pitch))
                + " — saved to instance.json. Preview it: /haywireendscreen preview --winner="
                + (animals ? "animals" : "farmer"));
    }

    private void preview(CommandContext context, PlayerRef playerRef, World world) {
        Boolean animals = parseWinner(context);
        if (animals == null) {
            CommandReplies.reply(context, "Haywire: /haywireendscreen preview --winner=animals or --winner=farmer");
            return;
        }
        if (refuseWrongWorld(context, world, "Previewing the end screen shot")) return;
        GameConfig.EndScreenShot shot = game.getGameConfig().endScreenShot(animals);
        if (shot == null) {
            CommandReplies.reply(context, "Haywire: " + (animals ? "animals-win" : "farmer-win")
                    + " shot is NOT SET — stand where the camera should be, look at the farm, then /haywireendscreen set --winner="
                    + (animals ? "animals" : "farmer"));
            return;
        }
        worldBridge.previewEndScreenShot(playerRef, shot);
        CommandReplies.reply(context, "Haywire: previewing the " + (animals ? "animals-win" : "farmer-win")
                + " shot. /haywireendscreen exit to get your camera back.");
    }

    private void showShots(CommandContext context) {
        GameConfig config = game.getGameConfig();
        for (boolean animals : new boolean[]{true, false}) {
            GameConfig.EndScreenShot shot = config.endScreenShot(animals);
            String name = animals ? "animals-win" : "farmer-win";
            if (shot == null) {
                CommandReplies.reply(context, "End screen " + name + " shot: NOT SET — in template editor, stand where the camera should be, look at the farm: /haywireendscreen set --winner="
                        + (animals ? "animals" : "farmer") + " (unset never blocks a match; recap is text over current view)");
            } else {
                CommandReplies.reply(context, "End screen " + name + " shot: SET at ("
                        + round(shot.position().x()) + ", " + round(shot.position().y()) + ", "
                        + round(shot.position().z()) + ") yaw "
                        + Math.round(Math.toDegrees(shot.yawRadians())) + " pitch "
                        + Math.round(Math.toDegrees(shot.pitchRadians())) + ".");
            }
        }
        CommandReplies.reply(context, "Recap: " + config.endScreenSeconds
                + "s, F skips after " + config.endScreenSkipAfterSeconds + "s (match.json).");
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire end screen shots — usage (template editor: /haywireinstance edit):");
        CommandReplies.reply(context, "  /haywireendscreen set --winner=animals — save camera where you stand/fly, looking at the farm");
        CommandReplies.reply(context, "  /haywireendscreen set --winner=farmer — same for the farmer-win shot");
        CommandReplies.reply(context, "  /haywireendscreen preview --winner=animals — see the saved shot");
        CommandReplies.reply(context, "  /haywireendscreen exit — end preview, camera back");
        CommandReplies.reply(context, "  /haywireendscreen where — show both shots");
        showShots(context);
    }

    private static double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
