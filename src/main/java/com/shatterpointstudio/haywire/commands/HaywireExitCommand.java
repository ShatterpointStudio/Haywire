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
    private final HaywireGame game;
    private final GameConfigStore gameConfigFile;
    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "gate, where, flip, clear or filldamage", ArgTypes.STRING);
    private final DefaultArg<Integer> gateArg =
            withDefaultArg("gate", "exit gate number 1 or 2", ArgTypes.INTEGER, 0, "0");

    public HaywireExitCommand(HaywireGame game, GameConfigStore gameConfigFile) {
        super("haywireexit", "Haywire setup: place the two exit gates (operator only).");
        this.game = game;
        this.gameConfigFile = gameConfigFile;
    }

    @Override
    protected void execute(CommandContext context, Store<EntityStore> store,
                           Ref<EntityStore> ref, PlayerRef playerRef, World world) {
        String permission = getPermission();
        if (permission != null && !context.sender().hasPermission(permission)) {
            CommandReplies.reply(context, "Haywire: you do not have permission to use /haywireexit (operator only).");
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
            case "filldamage" -> fillDamage(context);
            case "testescape" -> testEscape(context);
            default -> sendUsage(context);
        }
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire exit gates — usage (template editor: /haywireinstance edit):");
        CommandReplies.reply(context, "  /haywireexit gate --gate=1  — get exit gate 1; stand INSIDE the farm facing OUT, 4 blocks wide x 4 tall clear, place it (mirrored partner auto-places beside it, pair 4 wide)");
        CommandReplies.reply(context, "  /haywireexit gate --gate=2  — same for exit gate 2");
        CommandReplies.reply(context, "  /haywireexit where  — show both exit gates");
        CommandReplies.reply(context, "  /haywireexit flip --gate=1  — swap inside/outside for gate 1 if escape side is wrong");
        CommandReplies.reply(context, "  /haywireexit clear  — forget both gate registrations (placed doors stay)");
        CommandReplies.reply(context, "  /haywireexit filldamage  — TEST ONLY: fill the damage meter during a match so gates become ready");
        CommandReplies.reply(context, "  /haywireexit testescape  — TEST ONLY: escape one free dummy animal (solo animals-win testing)");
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
            CommandReplies.reply(context, "Haywire: say which gate: /haywireexit gate --gate=1 or /haywireexit gate --gate=2");
            return;
        }
        if (refuseWrongWorld(context, world, "Getting exit gate " + gate)) return;
        if (game.getState() != GameState.LOBBY) {
            CommandReplies.reply(context, "Haywire: exit gates are setup only — wait for the match to end, then place in the template editor.");
            return;
        }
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
                CommandReplies.reply(context, "Exit gate " + slot + ": NOT SET — /haywireexit gate --gate=" + slot + " in template editor.");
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
        if (gate < 1 || gate > 2) {
            CommandReplies.reply(context, "Haywire: /haywireexit flip --gate=1 or --gate=2");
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
        if (refuseWrongWorld(context, world, "Clearing exit gates")) return;
        game.getGameConfig().clearExitGates();
        save(context);
        CommandReplies.reply(context, "Haywire: both exit gate registrations forgotten (placed doors stay — break them yourself). Place both again before a match.");
    }

    private void fillDamage(CommandContext context) {
        if (game.getState() != GameState.PLAYING) {
            CommandReplies.reply(context, "Haywire: filldamage is TEST ONLY during a match (state PLAYING).");
            return;
        }
        if (game.fillDamageForTest()) {
            CommandReplies.reply(context, "Haywire: damage meter filled (TEST) — exit gates are ready. Hold F at a gate to open it.");
        } else {
            CommandReplies.reply(context, "Haywire: damage meter already full (or no tasks needed).");
        }
    }

    private void testEscape(CommandContext context) {
        if (game.testEscapeDummy()) {
            CommandReplies.reply(context, "Haywire: one dummy animal escaped (TEST).");
        } else {
            CommandReplies.reply(context, "Haywire: no free dummy animal to escape (need a match in PLAYING with a free dummy).");
        }
    }

    private void save(CommandContext context) {
        gameConfigFile.save().whenComplete((ignored, error) -> {
            if (error != null) CommandReplies.reply(context, "Haywire: saving exit gate setup failed: " + error);
        });
    }
}
