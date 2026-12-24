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
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.world.MatchRegistry;
import com.shatterpointstudio.haywire.world.SetupItems;
import com.shatterpointstudio.haywire.world.WorldIdentity;

// HaywireExitCommand — operator setup for the two exit gates.
//   /haywireexit gate --gate=1   get exit gate 1 door, place it
//   /haywireexit gate --gate=2   get exit gate 2 door, place it
//   /haywireexit where           show both gates
//   /haywireexit flip --gate=1   swap inside/outside if wrong
//   /haywireexit clear           forget both registrations
//   /haywireexit filldamage      TEST ONLY fill damage meter
// Farm setup is template-editor only; filldamage is match test.
public class HaywireExitCommand extends AbstractPlayerCommand {

    // How this command is written in usage and reply text:
    // "/haywireexit" for the old top-level command, "/haywire exit"
    // for the subcommand under /haywire (HaywireRootCommand).
    // The name given to super(...) is the matching registered
    // name ("haywireexit" or "exit").
    private final String displayPrefix;
    private final HaywireGame game;
    private final GameConfigStore gameConfigFile;
    // Concurrent matches: setup writes (gate/flip/clear) lock
    // while any match is live; filldamage/testescape resolve
    // the sender's / sole match. game is the lobby game.
    private final MatchRegistry registry;
    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "gate, where, flip, clear or filldamage", ArgTypes.STRING);
    private final DefaultArg<Integer> gateArg =
            withDefaultArg("gate", "exit gate number 1 or 2", ArgTypes.INTEGER, 0, "0");

    // name/displayPrefix let this same class run in two places:
    // as the old top-level /haywireexit and as /haywire exit
    // (HaywireRootCommand builds the second instance). Only the
    // registered name and the wording of usage/replies differ.
    public HaywireExitCommand(String name, String displayPrefix, HaywireGame game,
                              GameConfigStore gameConfigFile, MatchRegistry registry) {
        super(name, "Haywire setup: place the two exit gates (operator only).");
        this.displayPrefix = displayPrefix;
        this.game = game;
        this.gameConfigFile = gameConfigFile;
        this.registry = registry;
    }

    public HaywireExitCommand(String name, String displayPrefix, HaywireGame game, GameConfigStore gameConfigFile) {
        this(name, displayPrefix, game, gameConfigFile, null);
    }

    public HaywireExitCommand(HaywireGame game, GameConfigStore gameConfigFile, MatchRegistry registry) {
        this("haywireexit", "/haywireexit", game, gameConfigFile, registry);
    }

    // Old constructor: the original top-level /haywireexit command,
    // kept so existing registration and tests do not change.
    public HaywireExitCommand(HaywireGame game, GameConfigStore gameConfigFile) {
        this("haywireexit", "/haywireexit", game, gameConfigFile);
    }

    private boolean refuseSetup(CommandContext context) {
        String refusal = registry == null ? null : registry.setupRefusal();
        if (refusal != null) {
            CommandReplies.reply(context, refusal);
            return true;
        }
        return false;
    }

    // Resolve the one match a test action means, or reply the
    // refusal (none running / ambiguous, matches named) and
    // return null.
    private HaywireGame resolveMatchGame(CommandContext context, PlayerRef playerRef) {
        if (registry == null) return game;
        MatchRegistry.Resolution resolution =
                registry.resolveMatchForCommand(playerRef.getUuid().toString());
        if (!resolution.resolved()) {
            CommandReplies.reply(context, resolution.error());
            return null;
        }
        return resolution.context().game();
    }

    @Override
    protected void execute(CommandContext context, Store<EntityStore> store,
                           Ref<EntityStore> ref, PlayerRef playerRef, World world) {
        String permission = getPermission();
        if (permission != null && !context.sender().hasPermission(permission)) {
            CommandReplies.reply(context, "Haywire: you do not have permission to use " + displayPrefix + " (operator only).");
            return;
        }
        String action = context.get(actionArg);
        int gate = context.get(gateArg) == null ? 0 : context.get(gateArg);
        if (action == null) { sendUsage(context); return; }
        switch (action.toLowerCase()) {
            case "gate" -> giveGate(context, store, ref, world, gate);
            case "where" -> showGates(context);
            case "flip" -> flipGate(context, world, gate);
            case "clear" -> clearGates(context, world);
            case "filldamage" -> fillDamage(context, playerRef);
            case "testescape" -> testEscape(context, playerRef);
            default -> sendUsage(context);
        }
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire exit gates — usage (template editor: " + CommandReplies.siblingPrefix(displayPrefix, "instance") + " edit):");
        CommandReplies.reply(context, "  " + displayPrefix + " gate --gate=1  — get exit gate 1; stand INSIDE the farm facing OUT, 4 blocks wide x 4 tall clear, place it (mirrored partner auto-places beside it, pair 4 wide)");
        CommandReplies.reply(context, "  " + displayPrefix + " gate --gate=2  — same for exit gate 2");
        CommandReplies.reply(context, "  " + displayPrefix + " where  — show both exit gates");
        CommandReplies.reply(context, "  " + displayPrefix + " flip --gate=1  — swap inside/outside for gate 1 if escape side is wrong");
        CommandReplies.reply(context, "  " + displayPrefix + " clear  — forget both gate registrations (placed doors stay)");
        CommandReplies.reply(context, "  " + displayPrefix + " filldamage  — TEST ONLY: fill the damage meter during a match so gates become ready");
        CommandReplies.reply(context, "  " + displayPrefix + " testescape  — TEST ONLY: escape one free dummy animal (solo animals-win testing)");
        showGates(context);
    }

    private boolean refuseWrongWorld(CommandContext context, World world, String what) {
        if (WorldIdentity.farmLayout(world, game.getGameConfig()) == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context, WorldIdentity.refusalForFarmSetup(world, game.getGameConfig(), what));
            return true;
        }
        return false;
    }

    private void giveGate(CommandContext context, Store<EntityStore> store,
                          Ref<EntityStore> ref, World world, int gate) {
        if (gate < 1 || gate > 2) {
            CommandReplies.reply(context, "Haywire: say which gate: " + displayPrefix + " gate --gate=1 or " + displayPrefix + " gate --gate=2");
            return;
        }
        if (refuseSetup(context)) return;
        if (refuseWrongWorld(context, world, "Getting exit gate " + gate)) return;
        String given = SetupItems.give(ref, store, SetupItems.exitGateItemForSlot(gate), SetupItems.EXIT_GATE_VANILLA);
        if (given == null) {
            CommandReplies.reply(context, "Haywire: could not give exit gate " + gate + " — hotbar may be full or item missing. Free a slot and retry.");
            return;
        }
        CommandReplies.reply(context, "Haywire: exit gate " + gate + " in hand (" + given + "). "
                + "Stand INSIDE the farm facing OUT where animals should escape, with 4 blocks wide x 4 tall clear "
                + "(each door panel is 2 wide), and place it — mirrored partner auto-places beside it so the pair spans 4 blocks "
                + "and placing saves gate " + gate + ". Repeat for the other gate.");
    }

    private void showGates(CommandContext context) {
        GameConfig config = game.getGameConfig();
        for (int slot = 1; slot <= 2; slot++) {
            if (!config.isExitGateSet(slot)) {
                CommandReplies.reply(context, "Exit gate " + slot + ": NOT SET — " + displayPrefix + " gate --gate=" + slot + " in template editor.");
            } else {
                var cells = config.exitGatePanelCells(slot);
                var pos = config.exitGatePosition(slot);
                CommandReplies.reply(context, "Exit gate " + slot + ": SET centre (" + pos.x() + ", " + pos.y() + ", " + pos.z()
                        + ") panels (" + cells.get(0)[0] + "," + cells.get(0)[1] + "," + cells.get(0)[2] + ") + ("
                        + cells.get(1)[0] + "," + cells.get(1)[1] + "," + cells.get(1)[2] + ") yaw "
                        + config.exitGateYawDegrees(slot) + " exterior side " + config.exitGateExteriorSide(slot) + ".");
            }
        }
    }

    private void flipGate(CommandContext context, World world, int gate) {
        if (refuseSetup(context)) return;
        if (gate < 1 || gate > 2) {
            CommandReplies.reply(context, "Haywire: " + displayPrefix + " flip --gate=1 or --gate=2");
            return;
        }
        if (refuseWrongWorld(context, world, "Flipping exit gate " + gate)) return;
        GameConfig config = game.getGameConfig();
        if (!config.isExitGateSet(gate)) {
            CommandReplies.reply(context, "Haywire: exit gate " + gate + " is not set yet.");
            return;
        }
        config.flipExitGate(gate);
        save(context);
        CommandReplies.reply(context, "Haywire: exit gate " + gate + " inside/outside swapped (exterior side now "
                + config.exitGateExteriorSide(gate) + ").");
    }

    private void clearGates(CommandContext context, World world) {
        if (refuseSetup(context)) return;
        if (refuseWrongWorld(context, world, "Clearing exit gates")) return;
        game.getGameConfig().clearExitGates();
        save(context);
        CommandReplies.reply(context, "Haywire: both exit gate registrations forgotten (placed doors stay — break them yourself). Place both again before a match.");
    }

    private void fillDamage(CommandContext context, PlayerRef playerRef) {
        HaywireGame matchGame = resolveMatchGame(context, playerRef);
        if (matchGame == null) return;
        if (matchGame.getState() != GameState.PLAYING) {
            CommandReplies.reply(context, "Haywire: filldamage is TEST ONLY during a match (state PLAYING, now "
                    + matchGame.getState() + ").");
            return;
        }
        if (matchGame.fillDamageForTest()) {
            CommandReplies.reply(context, "Haywire: damage meter filled (TEST) — exit gates are ready. Hold F at a gate to open it.");
        } else {
            CommandReplies.reply(context, "Haywire: damage meter already full (or no tasks needed).");
        }
    }

    private void testEscape(CommandContext context, PlayerRef playerRef) {
        HaywireGame matchGame = resolveMatchGame(context, playerRef);
        if (matchGame == null) return;
        CommandReplies.reply(context, matchGame.testEscapeDummy());
    }

    private void save(CommandContext context) {
        gameConfigFile.save().whenComplete((ignored, error) -> {
            if (error != null) CommandReplies.reply(context, "Haywire: saving exit gate setup failed: " + error);
        });
    }
}
