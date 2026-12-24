package com.shatterpointstudio.haywire.commands;

import com.shatterpointstudio.haywire.config.GameConfigStore;

import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.world.MatchRegistry;
import com.shatterpointstudio.haywire.world.WorldIdentity;

// HaywireLobbyCommand — the operator-only setup command for the lobby return point.
// =================================================================================
// BEGINNER NOTE — what is this file?
// When a match ends, every real player is teleported back to the
// lobby (see WorldBridge.returnPlayerToLobby). But the plugin has
// to know WHERE in the lobby they should land. This command is how
// you tell it, by standing in the right spot in-game:
//
//   /haywirelobby set    — put the lobby return point where you stand
//   /haywirelobby where  — show where the return point is now
//
// WHY does this command exist? Because of the live test on
// 2026-12-10: after the 10-minute timer ended, the match ended,
// the dummy bodies were removed and the lobby reopened — but the
// player was NOT teleported back. They just stayed on the farm.
// There was no code to send anyone back, and no spot recorded to
// send them to. This command records the spot; WorldBridge does
// the sending.
//
// WHY a command, when the plan says "physical inputs, not commands"?
// The plan bans commands during the GAMEPLAY loop. This command is
// SETUP, not gameplay: it runs once, while building the barn, and
// players never touch it during a match. (The marker system —
// placing a physical item to set a spawn — is the next step after
// this; this command is the simple, working version until then.)
//
// WHY AbstractPlayerCommand, not CommandBase?
// Same as HaywirePadCommand / HaywireSpawnCommand: this command
// needs the player's position in the world, and
// AbstractPlayerCommand hands it over directly (verified in the
// 0.8.0 JAR). The trade-off is the same too: it only works
// in-game, never from the server console — which is correct,
// because the console has nowhere to stand.
//
// DO NOT STAND ON A PAD when you run /haywirelobby set.
// The pads are polled once a second, so a player who lands on a
// pad is instantly re-queued for the next match. Stand a few
// blocks away from both pads, in the barn, when you set the return
// point — otherwise every match end drops everyone straight back
// into the queue, and the lobby never really empties.
//
// ARGUMENT SHAPES — the lesson from /haywiredummy:
// The action ("set" / "where") is a RequiredArg, so it stays
// positional: /haywirelobby set. There is no role argument here —
// there is only one return point, shared by the farmer and the
// animals, so there is nothing to choose between.
//
// OPERATOR-ONLY — HOW:
// Same as HaywirePadCommand: Hytale gives the command its own
// permission automatically (openToEveryone is false by default),
// and execute() checks it again before doing anything.
//
// WHERE THE NUMBERS GO:
// Setting the return point writes the position into the live
// GameConfig in memory (so it works immediately) AND saves
// config.json, so it survives a restart, and it flips the
// LobbyReturnSpawnSet flag to true. It also records the world you
// are standing in as LobbyPadWorld — the return point lives in the
// lobby world, so the teleport looks for it in the right world.
// Until the point has been set, the flag is false and
// WorldBridge refuses the return teleport: players stay where
// they are and get a chat message saying how to set it. A default
// config can never teleport a player to 0, 0, 0 by mistake — the
// numbers are still 0, 0, 0 until set, and Y=0 is underground.
// The save runs in the background (no .join()): blocking the world
// thread on a file write would freeze the game for a beat, and a
// return point is not worth that.
public class HaywireLobbyCommand extends AbstractPlayerCommand {

    // How this command is written in usage and reply text:
    // "/haywirelobby" for the old top-level command, "/haywire lobby"
    // for the subcommand under /haywire (HaywireRootCommand).
    // The name given to super(...) is the matching registered
    // name ("haywirelobby" or "lobby").
    private final String displayPrefix;

    private final HaywireGame game;
    private final GameConfigStore gameConfigFile;
    // Concurrent matches: setup writes are locked while any
    // match is live (registry.setupRefusal). Null in old wiring.
    private final MatchRegistry registry;

    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "set or where", ArgTypes.STRING);

    // name/displayPrefix let this same class run in two places:
    // as the old top-level /haywirelobby and as /haywire lobby
    // (HaywireRootCommand builds the second instance). Only the
    // registered name and the wording of usage/replies differ.
    public HaywireLobbyCommand(String name, String displayPrefix, HaywireGame game,
                               GameConfigStore gameConfigFile, MatchRegistry registry) {
        super(name, "Haywire setup: set the lobby return point or show where it is (operator only).");
        this.displayPrefix = displayPrefix;
        this.game = game;
        this.gameConfigFile = gameConfigFile;
        this.registry = registry;
    }

    public HaywireLobbyCommand(String name, String displayPrefix, HaywireGame game, GameConfigStore gameConfigFile) {
        this(name, displayPrefix, game, gameConfigFile, null);
    }

    public HaywireLobbyCommand(HaywireGame game, GameConfigStore gameConfigFile, MatchRegistry registry) {
        this("haywirelobby", "/haywirelobby", game, gameConfigFile, registry);
    }

    // Old constructor: the original top-level /haywirelobby command,
    // kept so existing registration and tests do not change.
    public HaywireLobbyCommand(HaywireGame game, GameConfigStore gameConfigFile) {
        this("haywirelobby", "/haywirelobby", game, gameConfigFile);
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
            case "set" -> setReturnPoint(context, playerRef, world);
            case "where" -> showReturnPoint(context);
            default -> sendUsage(context);
        }
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire lobby return point — usage (stand where players should land, NOT on a pad):");
        CommandReplies.reply(context, "  " + displayPrefix + " set    — put the lobby return point where you stand");
        CommandReplies.reply(context, "  " + displayPrefix + " where  — show where the return point is now, and whether it is set");
        CommandReplies.reply(context, "The return point is setup only. Until it is set, players are NOT teleported back "
                + "when a match ends — they stay where they are, so nobody is ever teleported to 0, 0, 0 by mistake.");
    }

    private void setReturnPoint(CommandContext context, PlayerRef playerRef, World world) {
        if (refuseSetup(context)) return;
        // Slice 1 wrong-world guard: the return point lives
        // in the lobby world only.
        String refusal = WorldIdentity.requireLobby(world, game.getGameConfig(), "Setting the lobby return point");
        if (refusal != null) {
            CommandReplies.reply(context, refusal);
            return;
        }
        // The player's feet: getTransform().getPosition() is where
        // they are standing right now (verified in the 0.8.0 JAR).
        // Stand in the barn, a few blocks away from both pads —
        // landing on a pad would instantly re-queue the player.
        org.joml.Vector3d position = playerRef.getTransform().getPosition();
        GameConfig config = game.getGameConfig();
        config.lobbyReturnSpawnX = position.x();
        config.lobbyReturnSpawnY = position.y();
        config.lobbyReturnSpawnZ = position.z();
        config.lobbyReturnSpawnSet = true;
        // Remember which world this lobby is in, so WorldBridge
        // looks for the return point in the right place (see
        // resolveLobbyWorld). Same rule as /haywirepad set.
        config.lobbyPadWorld = world.getName();
        // Save in the background — see the class comment for why
        // there is no .join() here.
        gameConfigFile.save();
        CommandReplies.reply(context, "Haywire: lobby return point set to "
                + formatPosition(position) + " in world '" + world.getName()
                + "' — saved to lobby.json. Players will now be teleported back here when a match ends. "
                + "Make sure this spot is NOT on a pad, or players will be re-queued the moment they land.");
    }

    private void showReturnPoint(CommandContext context) {
        GameConfig config = game.getGameConfig();
        CommandReplies.reply(context, "Haywire lobby return point (LOBBY world: '"
                + config.lobbyWorldName() + "'):");
        CommandReplies.reply(context, "  return point: " + formatPosition(config.lobbyReturnSpawnX, config.lobbyReturnSpawnY, config.lobbyReturnSpawnZ)
                + (config.lobbyReturnSpawnSet ? " — SET" : " — NOT SET (players will not be teleported back when a match ends)"));
        CommandReplies.reply(context, "  lobby state: " + game.getState()
                + ". Set it with " + displayPrefix + " set, standing in the lobby — not on a pad.");
    }

    private static String formatPosition(org.joml.Vector3d position) {
        return formatPosition(position.x(), position.y(), position.z());
    }

    private static String formatPosition(double x, double y, double z) {
        return "(" + Math.round(x * 10.0) / 10.0 + ", " + Math.round(y * 10.0) / 10.0 + ", " + Math.round(z * 10.0) / 10.0 + ")";
    }
}
