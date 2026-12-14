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
import com.hypixel.hytale.server.core.util.Config;
import com.shatterpointstudio.haywire.config.GameConfig;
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
//   /haywireinstance camera --mode=<mode> (proven|vtrack|vtrackjoin|
//        unlocklockauto|returnpref-noreset|returnpref-customafter|
//        returnpref-unlockafter|returnpref-custombefore|
//        returnpref-firstafter|lobbylock|unlockthenlock|
//        lockaftermove|readygated|gamemode|relock|morphfirst|
//        lockmorph|custom|delayed)
//   /haywireinstance cameralock — lock third here (two-step modes)
//   /haywireinstance cameraunlock — Custom reset safety release
//   /haywireinstance microteleport --distance=0|2 — teleport re-sync test
//   /haywireinstance camerastate — V-tracked view state
//   /haywireinstance cameracalibrate --view=first|third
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

    private final InstanceSpike spike;
    private final Config<GameConfig> gameConfigFile;

    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "status, camera, camerastate, cameracalibrate, cameralock, cameraunlock, microteleport, edit, setarrival, start, or return", ArgTypes.STRING);
    // DefaultArg = named --mode=value form (Hytale parses
    // named args that way; a positional value would fail).
    private final DefaultArg<String> modeArg =
            withDefaultArg("mode", "camera mode (for camera): proven, vtrack, vtrackjoin, unlocklockauto, returnpref-noreset, returnpref-customafter, returnpref-unlockafter, returnpref-custombefore, returnpref-firstafter, lobbylock, unlockthenlock, lockaftermove, readygated, gamemode, relock, morphfirst, lockmorph, custom, delayed", ArgTypes.STRING, "", "");
    private final DefaultArg<String> distanceArg =
            withDefaultArg("distance", "0 or 2 (for microteleport)", ArgTypes.STRING, "", "");
    private final DefaultArg<String> viewArg =
            withDefaultArg("view", "first or third (for cameracalibrate)", ArgTypes.STRING, "", "");

    public HaywireInstanceCommand(HaywireGame game, InstanceSpike spike,
                                  Config<GameConfig> gameConfigFile) {
        super("haywireinstance",
                "Haywire instance test: fresh farm-template copy + camera experiment (operator only).");
        this.spike = spike;
        this.gameConfigFile = gameConfigFile;
    }

    @Override
    protected void execute(CommandContext context, Store<EntityStore> store,
                           Ref<EntityStore> ref, PlayerRef playerRef, World world) {
        String permission = getPermission();
        if (permission != null && !context.sender().hasPermission(permission)) {
            CommandReplies.reply(context,
                    "Haywire: you do not have permission to use /haywireinstance (operator only).");
            return;
        }
        String action = context.get(actionArg);
        if (action == null) {
            sendUsage(context);
            return;
        }
        switch (action.toLowerCase()) {
            case "status" -> spike.status(playerRef, world);
            case "camera" -> spike.setCameraMode(playerRef, context.get(modeArg),
                    gameConfigFile::save);
            case "camerastate" -> spike.cameraState(playerRef);
            case "cameracalibrate" -> spike.cameraCalibrate(playerRef, context.get(viewArg));
            case "cameralock" -> spike.cameraLock(playerRef, world);
            case "cameraunlock" -> spike.cameraUnlock(playerRef, world);
            case "microteleport" -> spike.microTeleport(playerRef, world, context.get(distanceArg));
            case "edit" -> spike.edit(playerRef, world);
            case "setarrival" -> spike.setArrival(playerRef, world, gameConfigFile::save);
            case "start" -> spike.start(playerRef, world);
            case "return" -> spike.returnToLobby(playerRef, world);
            default -> sendUsage(context);
        }
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire instance test (operator only) — usage:");
        CommandReplies.reply(context, "  /haywireinstance status      — template, arrival, camera mode, and live copy state");
        CommandReplies.reply(context, "  /haywireinstance camera --mode=proven|vtrack|vtrackjoin|unlocklockauto|lobbylock|unlockthenlock|lockaftermove|readygated|gamemode|relock|morphfirst|lockmorph|custom|delayed — pick the spike camera sequence (custom/delayed failed live)");
        CommandReplies.reply(context, "  /haywireinstance cameralock — lock third person here (unlockthenlock/lockaftermove)");
        CommandReplies.reply(context, "  /haywireinstance cameraunlock — Custom reset safety release (after returnpref-noreset)");
        CommandReplies.reply(context, "  /haywireinstance microteleport --distance=0|2 — same-world teleport re-sync test after lock");
        CommandReplies.reply(context, "  /haywireinstance camerastate — what V-tracking thinks your view is");
        CommandReplies.reply(context, "  /haywireinstance cameracalibrate --view=first|third — tell V-tracking your current view");
        CommandReplies.reply(context, "  /haywireinstance edit        — load the farm template and go build in it");
        CommandReplies.reply(context, "  /haywireinstance setarrival  — in the template edit world, record where players arrive");
        CommandReplies.reply(context, "  /haywireinstance start       — from the lobby, spawn a fresh copy and test as a chicken");
        CommandReplies.reply(context, "  /haywireinstance return      — back to the lobby; the copy is removed once empty");
        CommandReplies.reply(context, "First time? Create the template in the writable HaywireMaps pack: "
                + "/instances edit new HaywireFarm --pack=ShatterpointStudio:HaywireMaps "
                + "— full walkthrough in SETUP.md.");
    }
}
