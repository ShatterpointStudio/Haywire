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
import com.shatterpointstudio.haywire.config.GameConfigStore;
import com.shatterpointstudio.haywire.game.AnimalType;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.world.MatchRegistry;
import com.shatterpointstudio.haywire.world.WorldBridge;
import com.shatterpointstudio.haywire.world.WorldIdentity;

// HaywireAnimalCommand — lobby selector animals + picking yours.
// ===============================================================
//   /haywire animal set --animal=pig    (operator, in the lobby:
//                                        the pig selector stands
//                                        where you stand, facing
//                                        the way you face)
//   /haywire animal where               (show all five spots +
//                                        your current pick)
//   /haywire animal select --animal=cow (pick your animal; the
//                                        same thing F/right-click
//                                        on a selector animal does)
//
// The physical pick is the selector NPCs in the lobby. select is
// the fallback that always works (and the solo-test path), not
// the intended gameplay input. No pick = Chicken every match;
// same picks are allowed, there is no per-animal limit.
//
// PERMISSIONS: the command is open so anyone can select/where;
// set checks the operator permission node explicitly.
public class HaywireAnimalCommand extends AbstractPlayerCommand {

    private final String displayPrefix;
    private final HaywireGame game;
    private final GameConfigStore gameConfigFile;
    private final MatchRegistry registry;
    private final WorldBridge lobbyBridge;
    private final String operatorPermission;

    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "set, where or select", ArgTypes.STRING);
    private final DefaultArg<String> animalArg =
            withDefaultArg("animal", "animal type: " + AnimalType.idList(),
                    ArgTypes.STRING, "", "");

    public HaywireAnimalCommand(String name, String displayPrefix, HaywireGame game,
                                GameConfigStore gameConfigFile, MatchRegistry registry,
                                WorldBridge lobbyBridge, String operatorPermission) {
        super(name, "Haywire animals: set lobby selector spots (operator) or pick your animal.");
        this.displayPrefix = displayPrefix;
        this.game = game;
        this.gameConfigFile = gameConfigFile;
        this.registry = registry;
        this.lobbyBridge = lobbyBridge;
        this.operatorPermission = operatorPermission;
        requireNoPermission();
    }

    public HaywireAnimalCommand(HaywireGame game, GameConfigStore gameConfigFile,
                                MatchRegistry registry, WorldBridge lobbyBridge) {
        this("haywireanimal", "/haywireanimal", game, gameConfigFile,
                registry, lobbyBridge, null);
    }

    @Override
    protected void execute(CommandContext context, Store<EntityStore> store,
                           Ref<EntityStore> ref, PlayerRef playerRef, World world) {
        String action = context.get(actionArg);
        if (action == null) {
            sendUsage(context, playerRef);
            return;
        }
        switch (action.toLowerCase()) {
            case "set" -> setSpot(context, playerRef, world);
            case "where" -> showSpots(context, playerRef);
            case "select" -> select(context, playerRef);
            default -> sendUsage(context, playerRef);
        }
    }

    private AnimalType animalFromArg(CommandContext context) {
        String raw = context.get(animalArg);
        return raw == null || raw.isBlank() ? null : AnimalType.byId(raw);
    }

    private void setSpot(CommandContext context, PlayerRef playerRef, World world) {
        if (operatorPermission != null
                && !context.sender().hasPermission(operatorPermission)) {
            CommandReplies.reply(context, "Haywire: setting selector spots is "
                    + "operator only. To pick your animal: " + displayPrefix
                    + " select --animal=pig (or F/right-click a selector animal).");
            return;
        }
        AnimalType type = animalFromArg(context);
        if (type == null) {
            CommandReplies.reply(context, "Haywire: which animal? Use --animal=<"
                    + AnimalType.idList() + ">, for example " + displayPrefix
                    + " set --animal=pig standing where the pig should stand.");
            return;
        }
        GameConfig config = game.getGameConfig();
        if (!world.getName().equals(config.lobbyPadWorld)) {
            CommandReplies.reply(context, "Haywire: selector animals live in the lobby "
                    + "world '" + config.lobbyPadWorld + "' — you are in '"
                    + world.getName() + "'. Stand in the lobby where the "
                    + type.displayName() + " should stand, then run it again.");
            return;
        }
        org.joml.Vector3d position = playerRef.getTransform().getPosition();
        double yaw = playerRef.getHeadRotation().yaw();
        config.setSelectorSpot(type.id(), position.x(), position.y(), position.z(), yaw);
        gameConfigFile.save();
        if (lobbyBridge != null) {
            lobbyBridge.respawnSelector(type.id());
        }
        CommandReplies.reply(context, "Haywire: " + type.displayName()
                + " selector spot set at (" + round(position.x()) + ", "
                + round(position.y()) + ", " + round(position.z())
                + ") — saved to lobby.json. The " + type.displayName()
                + " should be standing there now; players F or right-click it "
                + "to pick the " + type.displayName() + ".");
    }

    private void showSpots(CommandContext context, PlayerRef playerRef) {
        GameConfig config = game.getGameConfig();
        CommandReplies.reply(context, "Haywire lobby selector animals (world '"
                + config.lobbyPadWorld + "'):");
        for (AnimalType type : AnimalType.ALL) {
            GameConfig.SelectorSpot spot = config.selectorSpot(type.id());
            CommandReplies.reply(context, "  " + type.displayName() + ": "
                    + (spot == null
                            ? "NOT SET — stand in the lobby and run " + displayPrefix
                                    + " set --animal=" + type.id()
                            : "standing at (" + round(spot.x) + ", " + round(spot.y)
                                    + ", " + round(spot.z) + ")"));
        }
        String pick = game.getLobby().animalPreferenceOf(
                playerRef.getUuid().toString());
        CommandReplies.reply(context, "Your pick: "
                + (pick == null ? "none — you will be a Chicken (the default)"
                        : AnimalType.byIdOrDefault(pick).displayName())
                + ". Change it with F/right-click on a selector animal, or "
                + displayPrefix + " select --animal=<" + AnimalType.idList() + ">.");
    }

    private void select(CommandContext context, PlayerRef playerRef) {
        AnimalType type = animalFromArg(context);
        if (type == null) {
            CommandReplies.reply(context, "Haywire: which animal? Use --animal=<"
                    + AnimalType.idList() + ">, for example " + displayPrefix
                    + " select --animal=cow.");
            return;
        }
        if (registry != null && registry.isInMatch(playerRef.getUuid().toString())) {
            CommandReplies.reply(context, "Haywire: you are in a match — "
                    + "pick your animal in the lobby before queueing.");
            return;
        }
        game.getLobby().setAnimalPreference(playerRef.getUuid().toString(), type.id());
        CommandReplies.reply(context, "Haywire: you picked the " + type.displayName()
                + "! Queue on the animal pad and you will play as a "
                + type.displayName() + " (same picks are allowed).");
    }

    private void sendUsage(CommandContext context, PlayerRef playerRef) {
        CommandReplies.reply(context, "Haywire animals — usage:");
        CommandReplies.reply(context, "  " + displayPrefix
                + " set --animal=<" + AnimalType.idList()
                + ">  — operator: that selector animal stands where you stand (in the lobby)");
        CommandReplies.reply(context, "  " + displayPrefix
                + " where  — show the five selector spots and your pick");
        CommandReplies.reply(context, "  " + displayPrefix
                + " select --animal=<" + AnimalType.idList()
                + ">  — pick your animal (or F/right-click a selector animal in the lobby)");
        CommandReplies.reply(context, "No pick = Chicken. Same picks are allowed.");
    }

    private static double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
