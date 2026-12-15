package com.shatterpointstudio.haywire.commands;

import com.shatterpointstudio.haywire.config.GameConfigStore;

import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.DefaultArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.game.PenManager;
import com.shatterpointstudio.haywire.world.SetupItems;
import com.shatterpointstudio.haywire.world.WorldIdentity;

// HaywirePenCommand — the operator-only setup command for the coop.
// =================================================================
// BEGINNER NOTE — what is this file?
// When the farmer carries an animal into the coop, the animal is
// penned (see PenManager). But the plugin has to know WHERE the
// coop is. This command is how you tell it, by standing in the
// right spot in-game:
//
//   /haywirepen gate     — get the hardwood pen gate, place it
//   /haywirepen set      — put the coop where you stand
//   /haywirepen where    — show where the coop is now
//   /haywirepen testpen  — pen one free dummy animal (test only)
//
// WHY does this command exist? Same reason as /haywirespawn: a
// position that defaults to 0, 0, 0 must never be treated as real.
// The coop only counts once it has been SET. Until then, the flag
// in GameConfig (penSet) is false, and the farmer can grab animals
// but cannot pen them — the log and the chat say so, and nobody is
// ever penned at 0, 0, 0 by mistake. This command is the safe way
// to set the coop: stand where it should be and run it. It writes
// the position into the live GameConfig in memory AND saves
// config.json, so it survives a restart, and it flips penSet to
// true.
//
// WHY a command, when the plan says "physical inputs, not commands"?
// The plan bans commands during the GAMEPLAY loop. This command is
// SETUP, not gameplay: it runs once, while building the farm, and
// players never touch it during a match. (The marker system —
// placing a physical item to set the coop — is the next step after
// this; this command is the simple, working version until then.)
//
// WHY AbstractPlayerCommand, not CommandBase?
// Same as HaywireSpawnCommand: this command needs the player's
// position in the world, and AbstractPlayerCommand hands it over
// directly (verified in the 0.8.0 JAR). The trade-off is the same
// too: it only works in-game, never from the server console —
// which is correct, because the console has nowhere to stand.
//
// WHAT IS testpen, AND WHY DOES IT EXIST?
// A solo tester with a dummy farmer cannot get a dummy penned the
// normal way: the dummy farmer never grabs, so no dummy is ever
// carried into the coop, so there is never anyone to rescue — and
// the rescue hold (hold F at the coop for 5 seconds) can never be
// tested. testpen pens one FREE dummy animal directly, with no
// farmer involved, so Alayna-as-animal can then rescue it by
// holding F at the coop. It is TEST ONLY: a real match never pens
// anyone this way (pens only happen when the farmer walks a
// carried animal in — see HaywireGame.penCarried). It refuses
// unless a match is PLAYING and a free dummy animal exists, and
// it never pens a real player. If it pens the LAST free animal,
// the farmer wins on the spot (all animals penned), exactly as a
// real pen would — so test it with at least two dummy animals if
// you want to rescue instead of ending the match.
//
// OPERATOR-ONLY — HOW:
// Same as HaywireSpawnCommand: Hytale gives the command its own
// permission automatically (openToEveryone is false by default),
// and execute() checks it again before doing anything.
public class HaywirePenCommand extends AbstractPlayerCommand {

    private final HaywireGame game;
    private final GameConfigStore gameConfigFile;

    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "gate, set, where, flip or testpen", ArgTypes.STRING);
    private final DefaultArg<String> dummyArg =
            withDefaultArg("dummy", "dummy animal id to pen (for testpen)", ArgTypes.STRING, "", "");

    public HaywirePenCommand(HaywireGame game, GameConfigStore gameConfigFile) {
        // The command name is "haywirepen" and the second string
        // is its description, shown in Hytale's help.
        super("haywirepen", "Haywire setup: set the coop (pen) or show where it is, plus a test pen action (operator only).");
        this.game = game;
        this.gameConfigFile = gameConfigFile;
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
            CommandReplies.reply(context, "Haywire: you do not have permission to use /haywirepen (operator only).");
            return;
        }

        String action = context.get(actionArg);
        if (action == null) {
            sendUsage(context);
            return;
        }
        switch (action.toLowerCase()) {
            case "gate" -> giveGate(context, store, ref, world);
            case "set" -> setPen(context, playerRef, world);
            case "where" -> showPen(context, world);
            case "flip" -> flipPen(context, world);
            case "testpen" -> testPen(context);
            default -> sendUsage(context);
        }
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire coop (pen) — usage (stand where the coop should be, on open ground):");
        CommandReplies.reply(context, "  /haywirepen gate  — get the DOUBLE pen gate in hand; stand outside the coop facing in, with two blocks of clear fence line, and place it (second panel auto-places to your right; placing sets the coop)");
        CommandReplies.reply(context, "  /haywirepen set  — put the coop where you stand");
        CommandReplies.reply(context, "  /haywirepen where  — show where the coop is now, and whether it is set");
        CommandReplies.reply(context, "  /haywirepen flip  — swap which side of the placed gate is the coop interior (if penned animals end up on the wrong side)");
        CommandReplies.reply(context, "  /haywirepen testpen  — pen one free dummy animal (TEST ONLY, during a match)");
        CommandReplies.reply(context, "  /haywirepen testpen --dummy=<id>  — pen that dummy animal instead (see /haywiredummy list)");
        // Status-aware footer: the old static "until the coop
        // is set..." line read as a live failure even after
        // Alayna had placed the gate and got confirmation
        // (2026-12-11). Say what is true right now.
        GameConfig config = game.getGameConfig();
        CommandReplies.reply(context, "LEGACY coop (lobby world, current match): "
                + (config.penSet ? "SET at " + formatPosition(config.penX, config.penY, config.penZ)
                        : "NOT SET — the farmer can grab animals but cannot pen them."));
        CommandReplies.reply(context, "TEMPLATE coop ('" + config.farmTemplateName() + "' template): "
                + (config.templatePenSet
                        ? "SET at " + formatPosition(config.templatePenX, config.templatePenY, config.templatePenZ)
                        : "NOT SET — place the gate in the template edit world."));
    }

    // Give the pen gate (Alayna, 2026-12-11: "make a command
    // to spawn it in so i can type the command and then place
    // it"). Looks exactly like the vanilla hardwood gate;
    // placing it in the lobby sets the coop (SetupPlacementSystem).
    private void giveGate(CommandContext context,
                          Store<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> store,
                          Ref<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> ref,
                          World world) {
        if (WorldIdentity.farmLayout(world, game.getGameConfig()) == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context, WorldIdentity.refusalForFarmSetup(
                    world, game.getGameConfig(), "Getting the pen gate"));
            return;
        }
        if (game.getState() != GameState.LOBBY) {
            CommandReplies.reply(context, "Haywire: the pen gate is setup only — "
                    + "wait for the match to end, then place it in the lobby.");
            return;
        }
        String given = SetupItems.give(ref, store,
                SetupItems.PEN_GATE_ITEM, SetupItems.PEN_GATE_VANILLA);
        if (given == null) {
            CommandReplies.reply(context, "Haywire: could not give the pen gate — "
                    + "your hotbar may be full, or the gate item is missing. Free a hotbar slot and try again.");
            return;
        }
        CommandReplies.reply(context, "Haywire: double pen gate in hand (" + given + "). "
                + "Stand OUTSIDE the coop facing in, with two blocks of clear fence line, and place it — "
                + "the second panel auto-places to your right, both panels swing together, and placing "
                + "sets the coop centre and saves it. Animals hold F at either panel to rescue.");
    }

    private void setPen(CommandContext context, PlayerRef playerRef, World world) {
        WorldIdentity.Layout layout = WorldIdentity.farmLayout(world, game.getGameConfig());
        if (layout == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context, WorldIdentity.refusalForFarmSetup(
                    world, game.getGameConfig(), "Setting the coop"));
            return;
        }
        boolean template = layout == WorldIdentity.Layout.TEMPLATE;
        // The player's feet: getTransform().getPosition() is where
        // they are standing right now (verified in the 0.8.0 JAR).
        // Stand on open, flat ground where the coop should be —
        // the farmer walks a carried animal into this circle to
        // pen them, and teammates stand in it holding F to rescue.
        org.joml.Vector3d position = playerRef.getTransform().getPosition();
        GameConfig config = game.getGameConfig();
        // Standing-spot coop: no gate block, no known interior
        // direction. Written to the layout of THIS world only.
        if (template) {
            config.templatePenX = position.x();
            config.templatePenY = position.y();
            config.templatePenZ = position.z();
            config.templatePenSet = true;
            config.templatePenHasGateBlock = false;
            config.templatePenGateDouble = false;
            config.templatePenGateMirrored = false;
            config.templatePenGateYawDegrees = -1;
            config.templatePenInteriorSide = 0;
        } else {
            config.penX = position.x();
            config.penY = position.y();
            config.penZ = position.z();
            config.penSet = true;
            config.penHasGateBlock = false;
            config.penGateDouble = false;
            config.penGateMirrored = false;
            config.penGateYawDegrees = -1;
            config.penInteriorSide = 0;
        }
        gameConfigFile.save();
        CommandReplies.reply(context, "Haywire: " + (template ? "TEMPLATE" : "LEGACY")
                + " coop set to " + formatPosition(position) + " — saved to match/instance.json."
                + (template ? " Legacy coop untouched." : " The farmer can now pen animals there."));
    }

    private void showPen(CommandContext context, World world) {
        GameConfig config = game.getGameConfig();
        CommandReplies.reply(context, "You are in '" + world.getName() + "' — "
                + WorldIdentity.describe(WorldIdentity.of(world, config), config) + ".");
        CommandReplies.reply(context, "Haywire coop — LEGACY layout (lobby world '"
                + config.lobbyWorldName() + "', current match): "
                + formatPosition(config.penX, config.penY, config.penZ)
                + (config.penSet ? " — SET" : " — NOT SET (the farmer can grab but cannot pen)")
                + " (pen-arrival radius " + config.penRadius + " blocks, rescue aim range " + config.rescueRange + " blocks).");
        CommandReplies.reply(context, "  lobby state: " + game.getState()
                + ". Set the coop with /haywirepen set, standing on open ground where the coop should be.");
        if (config.hasPenGateDirection()) {
            org.joml.Vector3d interior = config.penInteriorPosition(0);
            CommandReplies.reply(context, "  pen gate: " + (config.penGateDouble
                    ? "DOUBLE gate" + (config.penGateMirrored
                            ? " (mirrored panels, vanilla pairing)"
                            : " (legacy identical panels — re-place with /haywirepen gate for the mirrored double gate)")
                            + ", panels (" + config.penGatePanelAX + "," + config.penGatePanelAY + "," + config.penGatePanelAZ
                            + ") + (" + config.penGatePanelBX + "," + config.penGatePanelBY + "," + config.penGatePanelBZ + ")"
                    : "single gate (legacy — re-place with /haywirepen gate for the double gate)")
                    + ", yaw " + config.penGateYawDegrees
                    + " — penned animals sit inside at " + formatPosition(interior)
                    + ", and the gate stays open (walk-through) on rescue until a new chicken is penned. Wrong side? /haywirepen flip.");
        } else if (config.penSet) {
            CommandReplies.reply(context, "  pen gate: no placed gate known — penned animals go to the coop point "
                    + "itself and no gate opens. Place one with /haywirepen gate in the lobby.");
        }
        CommandReplies.reply(context, "Haywire coop — TEMPLATE layout ('" + config.farmTemplateName()
                + "' template): " + formatPosition(config.templatePenX, config.templatePenY, config.templatePenZ)
                + (config.templatePenSet ? " — SET" : " — NOT SET")
                + (config.templatePenHasGateBlock
                        ? ", gate panels (" + config.templatePenGatePanelAX + "," + config.templatePenGatePanelAY
                                + "," + config.templatePenGatePanelAZ + ") + (" + config.templatePenGatePanelBX
                                + "," + config.templatePenGatePanelBY + "," + config.templatePenGatePanelBZ + ")"
                                + (config.templatePenGateMirrored ? " mirrored" : "")
                        : ", no placed gate known") + ".");
    }

    // Swap which side of the placed gate is the coop interior.
    // Placement assumes the gate was placed from OUTSIDE the
    // coop; if Alayna placed it from inside, penned animals
    // would sit on the wrong side — this fixes it without
    // re-placing the gate.
    private void flipPen(CommandContext context, World world) {
        GameConfig config = game.getGameConfig();
        WorldIdentity.Layout layout = WorldIdentity.farmLayout(world, config);
        if (layout == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context,
                    WorldIdentity.refusalForFarmSetup(world, config, "Flipping the pen interior"));
            return;
        }
        if (layout == WorldIdentity.Layout.TEMPLATE) {
            if (!config.templatePenHasGateBlock || config.templatePenInteriorSide == 0) {
                CommandReplies.reply(context, "Haywire: no placed TEMPLATE pen gate to flip — "
                        + "place one first with /haywirepen gate in the template edit world.");
                return;
            }
            config.templatePenInteriorSide = -config.templatePenInteriorSide;
            gameConfigFile.save();
            CommandReplies.reply(context, "Haywire: TEMPLATE pen interior flipped — saved. "
                    + "Legacy coop untouched.");
            return;
        }
        if (!config.penHasGateBlock || config.penInteriorSide == 0) {
            CommandReplies.reply(context, "Haywire: no placed pen gate to flip — "
                    + "place one first with /haywirepen gate in the lobby.");
            return;
        }
        config.penInteriorSide = -config.penInteriorSide;
        gameConfigFile.save();
        org.joml.Vector3d interior = config.penInteriorPosition(0);
        CommandReplies.reply(context, "Haywire: pen interior flipped — penned animals will now sit at "
                + (interior == null ? "the coop point" : formatPosition(interior)) + ", saved.");
    }

    private void testPen(CommandContext context) {
        if (!game.getGameConfig().isPenSet()) {
            CommandReplies.reply(context, "Haywire: the coop is not set yet — set it first with "
                    + "/haywirepen set (standing where the coop should be). Without a coop there is "
                    + "nowhere to stand to rescue the penned dummy.");
            return;
        }
        if (game.getState() != GameState.PLAYING) {
            CommandReplies.reply(context, "Haywire: testpen only works during a match — "
                    + "start a match first (queue dummies and yourself), then run it.");
            return;
        }
        // Which dummy? The --dummy=<id> argument when given, else
        // the first free dummy animal in the match. A real player
        // is never penned by this action, and a dummy that is
        // already carried or penned is never picked.
        String wanted = context.get(dummyArg);
        String target = null;
        if (wanted != null && !wanted.isBlank()) {
            if (!game.isDummy(wanted) || !game.getAnimalIds().contains(wanted)) {
                CommandReplies.reply(context, "Haywire: '" + wanted + "' is not a dummy animal in this match "
                        + "(see /haywiredummy list for the ids).");
                return;
            }
            target = wanted;
        } else {
            for (String animalId : game.getAnimalIds()) {
                if (game.isDummy(animalId)
                        && game.getPenManager().stateOf(animalId) == PenManager.AnimalState.FREE) {
                    target = animalId;
                    break;
                }
            }
            if (target == null) {
                // Say exactly what the match thinks, so a
                // logic-vs-body mismatch is visible in chat
                // instead of a mystery (2026-12-11: 4 chickens
                // free-roaming, testpen said none free).
                StringBuilder states = new StringBuilder();
                for (String animalId : game.getAnimalIds()) {
                    if (states.length() > 0) {
                        states.append(", ");
                    }
                    states.append(animalId).append("=")
                            .append(game.isDummy(animalId) ? "dummy/" : "real/")
                            .append(game.getPenManager().stateOf(animalId));
                }
                CommandReplies.reply(context, "Haywire: no free dummy animal to pen — "
                        + "match animals: [" + states + "]. Add dummy animals first "
                        + "(/haywiredummy add --role=animal --count=3) in the lobby, "
                        + "or wait for a carried/penned dummy to be freed.");
                return;
            }
        }
        if (game.getPenManager().stateOf(target) != PenManager.AnimalState.FREE) {
            CommandReplies.reply(context, "Haywire: dummy '" + target + "' is not free right now "
                    + "(it is carried or already penned) — pick another one.");
            return;
        }
        if (game.testPenAnimal(target)) {
            CommandReplies.reply(context, "Haywire: dummy '" + target + "' was penned (TEST). "
                    + game.getPenManager().pennedCount() + "/" + game.getPenManager().animalCount()
                    + " animals penned. Now aim at the gate and hold F for "
                    + game.getGameConfig().rescueHoldSeconds + " seconds to rescue them!");
        } else {
            CommandReplies.reply(context, "Haywire: could not pen dummy '" + target + "' — try again.");
        }
    }

    private static String formatPosition(org.joml.Vector3d position) {
        return formatPosition(position.x(), position.y(), position.z());
    }

    private static String formatPosition(double x, double y, double z) {
        return "(" + Math.round(x * 10.0) / 10.0 + ", " + Math.round(y * 10.0) / 10.0 + ", " + Math.round(z * 10.0) / 10.0 + ")";
    }
}
