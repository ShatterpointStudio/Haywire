package com.shatterpointstudio.haywire.commands;

import com.shatterpointstudio.haywire.config.GameConfigStore;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.world.InstanceSpike;

// HaywireInstanceCommand — operator-only Slice 0 spike command.
// ==============================================================
// BEGINNER NOTE: this is a throwaway test command for the
// separate-worlds update (see InstanceSpike for the why). It is
// setup/testing only, never part of the gameplay loop, and it
// goes away when instances are wired into real matches.
//
//   /haywireinstance status      — template/arrival/copy state
//   /haywireinstance edit        — go build in the template
//   /haywireinstance setarrival  — record arrival (edit world)
//   /haywireinstance start       — fresh copy + chicken test
//   /haywireinstance return      — back to lobby, copy removed
//
// Creating the template itself uses Hytale's built-in command
// into the WRITABLE folder pack (live 2026-12-13: bare
// edit new and --pack=ShatterpointStudio:Haywire both fail
// "Cannot edit instances when using launcher assets" — the
// launcher assets and the plugin jar are read-only):
//   /instances edit new HaywireFarm --pack=ShatterpointStudio:HaywireMaps
// Full walkthrough: SETUP.md / docs/TESTING.md.
public class HaywireInstanceCommand extends AbstractPlayerCommand {

    // How this command is written in usage and reply text:
    // "/haywireinstance" for the old top-level command, "/haywire instance"
    // for the subcommand under /haywire (HaywireRootCommand).
    // The name given to super(...) is the matching registered
    // name ("haywireinstance" or "instance").
    private final String displayPrefix;

    private final InstanceSpike spike;
    private final GameConfigStore gameConfigFile;

    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "status, edit, setarrival, start, or return", ArgTypes.STRING);
    // name/displayPrefix let this same class run in two places:
    // as the old top-level /haywireinstance and as /haywire instance
    // (HaywireRootCommand builds the second instance). Only the
    // registered name and the wording of usage/replies differ.
    public HaywireInstanceCommand(String name, String displayPrefix, HaywireGame game, InstanceSpike spike, GameConfigStore gameConfigFile) {
        super(name, "Haywire instance test: fresh farm-template copy test (operator only).");
        this.displayPrefix = displayPrefix;
        this.spike = spike;
        this.gameConfigFile = gameConfigFile;
    }

    // Old constructor: the original top-level /haywireinstance command,
    // kept so existing registration and tests do not change.
    public HaywireInstanceCommand(HaywireGame game, InstanceSpike spike, GameConfigStore gameConfigFile) {
        this("haywireinstance", "/haywireinstance", game, spike, gameConfigFile);
    }

    @Override
    protected void execute(CommandContext context, Store<EntityStore> store,
                           Ref<EntityStore> ref, PlayerRef playerRef, World world) {
        String permission = getPermission();
        if (permission != null && !context.sender().hasPermission(permission)) {
            CommandReplies.reply(context,
                    "Haywire: you do not have permission to use " + displayPrefix + " (operator only).");
            return;
        }
        String action = context.get(actionArg);
        if (action == null) {
            sendUsage(context);
            return;
        }
        switch (action.toLowerCase()) {
            case "status" -> spike.status(playerRef, world);
            case "edit" -> spike.edit(playerRef, world);
            case "setarrival" -> spike.setArrival(playerRef, world, gameConfigFile::save);
            case "start" -> spike.start(playerRef, world);
            case "return" -> spike.returnToLobby(playerRef, world);
            default -> sendUsage(context);
        }
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire instance test (operator only) — usage:");
        CommandReplies.reply(context, "  " + displayPrefix + " status      — template, arrival, and live copy state");
        CommandReplies.reply(context, "  " + displayPrefix + " edit        — load the farm template and go build in it");
        CommandReplies.reply(context, "  " + displayPrefix + " setarrival  — in the template edit world, record where players arrive");
        CommandReplies.reply(context, "  " + displayPrefix + " start       — from the lobby, spawn a fresh copy and test as a chicken");
        CommandReplies.reply(context, "  " + displayPrefix + " return      — back to the lobby; the copy is removed once empty");
        CommandReplies.reply(context, "First time? Create the template in the writable HaywireMaps pack: "
                + "/instances edit new HaywireFarm --pack=ShatterpointStudio:HaywireMaps "
                + "— full walkthrough in SETUP.md.");
    }
}
