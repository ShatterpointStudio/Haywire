package com.shatterpointstudio.haywire.commands;

import com.shatterpointstudio.haywire.config.GameConfigStore;

import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.DefaultArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.game.RolePreference;
import com.shatterpointstudio.haywire.world.MatchRegistry;
import com.shatterpointstudio.haywire.world.WorldBridge;
import com.shatterpointstudio.haywire.world.WorldIdentity;

// HaywirePadCommand — the operator-only setup command for lobby pads.
// ====================================================================
// BEGINNER NOTE — what is this file?
// The lobby pads are physical circles in the barn: stand on the
// animal pad to queue as an animal, stand on the farmer pad to queue
// as the farmer (see WorldBridge.pollPads). But the plugin has to
// know WHERE those circles are. This command is how you tell it,
// by standing in the right spot in-game:
//
//   /haywirepad set --role=animal   — put the animal pad where you stand
//   /haywirepad set --role=farmer   — put the farmer pad where you stand
//   /haywirepad where               — show where the pads are now
//
// WHY a command, when the plan says "physical inputs, not commands"?
// The plan bans commands during the GAMEPLAY loop. This command is
// SETUP, not gameplay: it runs once, while building the barn, and
// players never touch it during a match. (The marker system —
// placing a physical item to set a pad — is the next step after
// this; this command is the simple, working version until then.)
//
// WHY AbstractPlayerCommand, not CommandBase?
// This command needs the player's position in the world, and
// AbstractPlayerCommand hands it over directly: execute(context,
// store, ref, playerRef, world) runs on the world thread with the
// player and their world already resolved (verified in the 0.8.0
// JAR). CommandBase would have to look the player up by hand.
// The trade-off: this command only works in-game, never from the
// server console — which is correct, because the console has no
// position to stand in.
//
// ARGUMENT SHAPES — the lesson from /haywiredummy:
// The action ("set" / "where") is a RequiredArg, so it stays
// positional: /haywirepad set ... The role is a DefaultArg (it has
// a default value), and Hytale parses those as NAMED arguments —
// that is why the form is --role=animal, not "animal" on its own.
// The dummy command had the same shape, and the same surprise.
//
// OPERATOR-ONLY — HOW:
// Same as HaywireDummyCommand: Hytale gives the command its own
// permission automatically (openToEveryone is false by default),
// and execute() checks it again before doing anything.
//
// WHERE THE NUMBERS GO:
// Setting a pad writes the position into the live GameConfig in
// memory (so it works immediately) AND saves config.json, so it
// survives a restart. It also records the world you are standing
// in as LobbyPadWorld, so the pads are looked for in the right
// world. The save runs in the background (no .join()): blocking
// the world thread on a file write would freeze the game for a
// beat, and a pad position is not worth that.
public class HaywirePadCommand extends AbstractPlayerCommand {

    // How this command is written in usage and reply text:
    // "/haywirepad" for the old top-level command, "/haywire pad"
    // for the subcommand under /haywire (HaywireRootCommand).
    // The name given to super(...) is the matching registered
    // name ("haywirepad" or "pad").
    private final String displayPrefix;

    private final HaywireGame game;
    private final GameConfigStore gameConfigFile;
    // Concurrent matches: setup writes are locked while any
    // match is live (registry.setupRefusal). Null in old wiring.
    private final MatchRegistry registry;

    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "set or where", ArgTypes.STRING);
    private final DefaultArg<String> roleArg =
            withDefaultArg("role", "animal or farmer (for set)", ArgTypes.STRING, "animal", "animal");

    // name/displayPrefix let this same class run in two places:
    // as the old top-level /haywirepad and as /haywire pad
    // (HaywireRootCommand builds the second instance). Only the
    // registered name and the wording of usage/replies differ.
    public HaywirePadCommand(String name, String displayPrefix, HaywireGame game,
                             GameConfigStore gameConfigFile, MatchRegistry registry) {
        super(name, "Haywire setup: set the lobby pad positions or show where they are (operator only).");
        this.displayPrefix = displayPrefix;
        this.game = game;
        this.gameConfigFile = gameConfigFile;
        this.registry = registry;
    }

    public HaywirePadCommand(String name, String displayPrefix, HaywireGame game, GameConfigStore gameConfigFile) {
        this(name, displayPrefix, game, gameConfigFile, null);
    }

    public HaywirePadCommand(HaywireGame game, GameConfigStore gameConfigFile, MatchRegistry registry) {
        this("haywirepad", "/haywirepad", game, gameConfigFile, registry);
    }

    // Old constructor: the original top-level /haywirepad command,
    // kept so existing registration and tests do not change.
    public HaywirePadCommand(HaywireGame game, GameConfigStore gameConfigFile) {
        this("haywirepad", "/haywirepad", game, gameConfigFile);
    }

    // Setup lock: refuse (and say which matches are running)
    // while any match session is live. Looking (where) is
    // never gated.
    private boolean refuseSetup(CommandContext context) {
        String refusal = registry == null ? null : registry.setupRefusal();
        if (refusal != null) {
            CommandReplies.reply(context, refusal);
            return true;
        }
        return false;
    }

    @Override
    protected void execute(CommandContext context, Store<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> store,
                           Ref<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> ref,
                           PlayerRef playerRef, World world) {
        // Belt and braces: Hytale's permission system should already
        // have blocked anyone without the permission, but check
        // again here so the rule is explicit in our own code too.
        String permission = getPermission();
        if (permission != null && !context.sender().hasPermission(permission)) {
            CommandReplies.reply(context, "Haywire: you do not have permission to use " + displayPrefix + " (operator only).");
            return;
        }

        String action = context.get(actionArg);
        if (action == null) {
            sendUsage(context);
            return;
        }
        switch (action.toLowerCase()) {
            case "set" -> setPad(context, playerRef, world);
            case "where" -> showPads(context);
            default -> sendUsage(context);
        }
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire pads — usage (stand where the pad should be):");
        CommandReplies.reply(context, "  " + displayPrefix + " set --role=animal  — put the animal pad where you stand");
        CommandReplies.reply(context, "  " + displayPrefix + " set --role=farmer  — put the farmer pad where you stand");
        CommandReplies.reply(context, "  " + displayPrefix + " where  — show where the pads are now");
        CommandReplies.reply(context, "Pads are setup only — players queue by standing on them, never by command.");
    }

    private void setPad(CommandContext context, PlayerRef playerRef, World world) {
        if (refuseSetup(context)) return;
        // Slice 1 wrong-world guard: pads live in the lobby.
        // Refuse elsewhere instead of redefining the lobby
        // world from wherever the operator stands.
        String refusal = WorldIdentity.requireLobby(world, game.getGameConfig(), "Setting lobby pads");
        if (refusal != null) {
            CommandReplies.reply(context, refusal);
            return;
        }
        RolePreference preference = parseRole(context.get(roleArg));
        if (preference == null) {
            CommandReplies.reply(context, "Haywire: role must be 'animal' or 'farmer' (--role=animal or --role=farmer).");
            return;
        }
        // The player's feet: getTransform().getPosition() is where
        // they are standing right now (verified in the 0.8.0 JAR).
        org.joml.Vector3d position = playerRef.getTransform().getPosition();
        GameConfig config = game.getGameConfig();
        boolean isFarmer = preference == RolePreference.FARMER;
        if (isFarmer) {
            config.lobbyFarmerPadX = position.x();
            config.lobbyFarmerPadY = position.y();
            config.lobbyFarmerPadZ = position.z();
        } else {
            config.lobbyAnimalPadX = position.x();
            config.lobbyAnimalPadY = position.y();
            config.lobbyAnimalPadZ = position.z();
        }
        // Remember which world this barn is in, so WorldBridge looks
        // for the pads in the right place (see resolveLobbyWorld).
        config.lobbyPadWorld = world.getName();
        // Save in the background — see the class comment for why
        // there is no .join() here.
        gameConfigFile.save();
        CommandReplies.reply(context, "Haywire: " + (isFarmer ? "farmer" : "animal") + " pad set to "
                + formatPosition(position) + " in world '" + world.getName()
                + "' (radius " + config.lobbyPadRadius + " blocks) — saved to lobby.json.");
    }

    private void showPads(CommandContext context) {
        GameConfig config = game.getGameConfig();
        World lobbyWorld = WorldBridge.resolveLobbyWorld(config, message -> {
            // The log consumer here is the command reply path: the
            // warning is shown to the operator, not just the log.
            CommandReplies.reply(context, message);
        });
        CommandReplies.reply(context, "Haywire pads (LOBBY world: "
                + (lobbyWorld == null ? "'" + config.lobbyWorldName() + "' NOT FOUND — see lobby.json LobbyPadWorld" : "'" + lobbyWorld.getName() + "'") + "):");
        CommandReplies.reply(context, "  animal pad: " + formatPosition(config.lobbyAnimalPadX, config.lobbyAnimalPadY, config.lobbyAnimalPadZ));
        CommandReplies.reply(context, "  farmer pad: " + formatPosition(config.lobbyFarmerPadX, config.lobbyFarmerPadY, config.lobbyFarmerPadZ));
        CommandReplies.reply(context, "  radius: " + config.lobbyPadRadius + " blocks — lobby state: " + game.getState()
                + ", queued: " + game.getLobby().queuedCount() + ".");
        CommandReplies.reply(context, "Stand on a pad to queue. Set a pad with " + displayPrefix + " set --role=animal (or --role=farmer).");
    }

    private static String formatPosition(org.joml.Vector3d position) {
        return formatPosition(position.x(), position.y(), position.z());
    }

    private static String formatPosition(double x, double y, double z) {
        return "(" + Math.round(x * 10.0) / 10.0 + ", " + Math.round(y * 10.0) / 10.0 + ", " + Math.round(z * 10.0) / 10.0 + ")";
    }

    // "animal" -> ANIMAL, "farmer" -> FARMER, anything else -> null.
    private RolePreference parseRole(String role) {
        if (role == null) {
            return RolePreference.ANIMAL;
        }
        return switch (role.toLowerCase()) {
            case "animal", "animals", "chicken" -> RolePreference.ANIMAL;
            case "farmer" -> RolePreference.FARMER;
            default -> null;
        };
    }
}
