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
import com.shatterpointstudio.haywire.world.WorldIdentity;

// HaywireSpawnCommand — the operator-only setup command for farm spawns.
// =======================================================================
// BEGINNER NOTE — what is this file?
// When a match starts, every real player is teleported to a farm
// spawn: animals to one spot, the farmer to another (see
// WorldBridge.teleportPlayer). But the plugin has to know WHERE
// those spots are. This command is how you tell it, by standing in
// the right spot in-game:
//
//   /haywirespawn set --role=animal   — put the animal spawn where you stand
//   /haywirespawn set --role=farmer   — put the farmer spawn where you stand
//   /haywirespawn where               — show where the spawns are now
//
// WHY does this command exist? Because of a real bug in the live
// test on 2026-12-10: the farm spawns defaulted to 0, 0, 0, and
// teleporting a player to Y=0 put them underground and KILLED them.
// The fix has two halves, and this command is one of them:
//   1. A spawn only counts once it has been SET. Until then, the
//      matching flag in GameConfig (templateAnimalSpawnSet /
//      templateFarmerSpawnSet) is false, and WorldBridge refuses that
//      teleport — the player stays where they are and gets a chat
//      message saying the spawn is not set yet. A default config
//      can never teleport a player to their death again.
//   2. This command is the safe way to set a spawn: stand on open
//      ground where the spawn should be and run it. It writes the
//      position into the live GameConfig in memory AND saves
//      config.json, so it survives a restart, and it flips the
//      matching "set" flag to true. It also records the world you
//      are standing in as FarmWorld, so the teleport looks for the
//      spawn in the right world.
//
// WHY a command, when the plan says "physical inputs, not commands"?
// The plan bans commands during the GAMEPLAY loop. This command is
// SETUP, not gameplay: it runs once, while building the farm, and
// players never touch it during a match. (The marker system —
// placing a physical item to set a spawn — is the next step after
// this; this command is the simple, working version until then.)
//
// WHY AbstractPlayerCommand, not CommandBase?
// Same as HaywirePadCommand: this command needs the player's
// position in the world, and AbstractPlayerCommand hands it over
// directly (verified in the 0.8.0 JAR). The trade-off is the same
// too: it only works in-game, never from the server console —
// which is correct, because the console has nowhere to stand.
//
// ARGUMENT SHAPES — the lesson from /haywiredummy:
// The action ("set" / "where") is a RequiredArg, so it stays
// positional: /haywirespawn set ... The role is a DefaultArg (it has
// a default value), and Hytale parses those as NAMED arguments —
// that is why the form is --role=animal, not "animal" on its own.
//
// OPERATOR-ONLY — HOW:
// Same as HaywirePadCommand: Hytale gives the command its own
// permission automatically (openToEveryone is false by default),
// and execute() checks it again before doing anything.
//
// WHERE THE NUMBERS GO:
// Setting a spawn writes the position into the live GameConfig in
// memory (so it works immediately) AND saves config.json, so it
// survives a restart. It also records the world you are standing
// in as FarmWorld. The save runs in the background (no .join()):
// blocking the world thread on a file write would freeze the game
// for a beat, and a spawn position is not worth that.
public class HaywireSpawnCommand extends AbstractPlayerCommand {

    // How this command is written in usage and reply text:
    // "/haywirespawn" for the old top-level command, "/haywire spawn"
    // for the subcommand under /haywire (HaywireRootCommand).
    // The name given to super(...) is the matching registered
    // name ("haywirespawn" or "spawn").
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
    // as the old top-level /haywirespawn and as /haywire spawn
    // (HaywireRootCommand builds the second instance). Only the
    // registered name and the wording of usage/replies differ.
    public HaywireSpawnCommand(String name, String displayPrefix, HaywireGame game,
                               GameConfigStore gameConfigFile, MatchRegistry registry) {
        super(name, "Haywire setup: set the farm spawn positions or show where they are (operator only).");
        this.displayPrefix = displayPrefix;
        this.game = game;
        this.gameConfigFile = gameConfigFile;
        this.registry = registry;
    }

    public HaywireSpawnCommand(String name, String displayPrefix, HaywireGame game, GameConfigStore gameConfigFile) {
        this(name, displayPrefix, game, gameConfigFile, null);
    }

    public HaywireSpawnCommand(HaywireGame game, GameConfigStore gameConfigFile, MatchRegistry registry) {
        this("haywirespawn", "/haywirespawn", game, gameConfigFile, registry);
    }

    // Old constructor: the original top-level /haywirespawn command,
    // kept so existing registration and tests do not change.
    public HaywireSpawnCommand(HaywireGame game, GameConfigStore gameConfigFile) {
        this("haywirespawn", "/haywirespawn", game, gameConfigFile);
    }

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
            case "set" -> setSpawn(context, playerRef, world);
            case "where" -> showSpawns(context);
            default -> sendUsage(context);
        }
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire farm spawns — usage (stand where the spawn should be, on open ground):");
        CommandReplies.reply(context, "  " + displayPrefix + " set --role=animal  — put the animal spawn where you stand");
        CommandReplies.reply(context, "  " + displayPrefix + " set --role=farmer  — put the farmer spawn where you stand");
        CommandReplies.reply(context, "  " + displayPrefix + " where  — show where the spawns are now, and whether they are set");
        CommandReplies.reply(context, "Spawns are setup only. Until a spawn is set, players for that role are NOT teleported "
                + "at match start — they stay where they are, so nobody is ever teleported to 0, 0, 0 by mistake.");
    }

    private void setSpawn(CommandContext context, PlayerRef playerRef, World world) {
        if (refuseSetup(context)) return;
        RolePreference preference = parseRole(context.get(roleArg));
        if (preference == null) {
            CommandReplies.reply(context, "Haywire: role must be 'animal' or 'farmer' (--role=animal or --role=farmer).");
            return;
        }
        // The player's feet: getTransform().getPosition() is where
        // they are standing right now (verified in the 0.8.0 JAR).
        // Stand on open, flat ground when you run this — the spawn
        // is where the match teleports players to, so a spot inside
        // a wall or over a drop will still hurt, just like any spawn.
        org.joml.Vector3d position = playerRef.getTransform().getPosition();
        GameConfig config = game.getGameConfig();
        boolean isFarmer = preference == RolePreference.FARMER;
        // Slice 1 layout routing: lobby = legacy layout (the
        // match still runs there), template edit = template
        // layout (never clobbers legacy), anywhere else refuse.
        WorldIdentity.Layout layout = WorldIdentity.farmLayout(world, config);
        if (layout == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context,
                    WorldIdentity.refusalForFarmSetup(world, config, "Setting farm spawns"));
            return;
        }
        config.setTemplateFarmSpawn(isFarmer, position.x(), position.y(), position.z());
        gameConfigFile.save();
        CommandReplies.reply(context, "Haywire: " + (isFarmer ? "farmer" : "animal") + " farm spawn set to "
                + formatPosition(position) + " in the "
                + (layout == WorldIdentity.Layout.TEMPLATE
                        ? "farm template layout"
                        : "farm template layout")
                + " — saved to instance.json.");
    }

    private void showSpawns(CommandContext context) {
        GameConfig config = game.getGameConfig();
        CommandReplies.reply(context, "Haywire farm spawns — template '"
                + config.farmTemplateName() + "' (every match copy uses these):");
        CommandReplies.reply(context, "  animal spawn: " + formatPosition(config.templateAnimalSpawnX, config.templateAnimalSpawnY, config.templateAnimalSpawnZ)
                + (config.templateAnimalSpawnSet ? " — SET" : " — NOT SET"));
        CommandReplies.reply(context, "  farmer spawn: " + formatPosition(config.templateFarmerSpawnX, config.templateFarmerSpawnY, config.templateFarmerSpawnZ)
                + (config.templateFarmerSpawnSet ? " — SET" : " — NOT SET"));
        CommandReplies.reply(context, "  state: " + game.getState()
                + ". Set spawns in the template editor (" + CommandReplies.siblingPrefix(displayPrefix, "instance") + " edit): "
                + displayPrefix + " set --role=animal / --role=farmer.");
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
