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
import com.shatterpointstudio.haywire.game.AnimalType;
import com.shatterpointstudio.haywire.game.PenManager;
import com.shatterpointstudio.haywire.world.MatchRegistry;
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

    // How this command is written in usage and reply text:
    // "/haywirepen" for the old top-level command, "/haywire pen"
    // for the subcommand under /haywire (HaywireRootCommand).
    // The name given to super(...) is the matching registered
    // name ("haywirepen" or "pen").
    private final String displayPrefix;

    private final HaywireGame game;
    private final GameConfigStore gameConfigFile;
    // Concurrent matches: setup writes (gate/set/flip) lock
    // while any match is live; testpen resolves the sender's /
    // sole match. game is the lobby game (config reads).
    // Null in old wiring.
    private final MatchRegistry registry;

    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "gate, set, where, flip or testpen", ArgTypes.STRING);
    private final DefaultArg<String> dummyArg =
            withDefaultArg("dummy", "dummy animal id to pen (for testpen)", ArgTypes.STRING, "", "");
    // Which animal's pen (default chicken = the existing coop,
    // so old commands behave exactly as before).
    private final DefaultArg<String> animalArg =
            withDefaultArg("animal", "animal type: " + AnimalType.idList(),
                    ArgTypes.STRING, "", "");

    // name/displayPrefix let this same class run in two places:
    // as the old top-level /haywirepen and as /haywire pen
    // (HaywireRootCommand builds the second instance). Only the
    // registered name and the wording of usage/replies differ.
    public HaywirePenCommand(String name, String displayPrefix, HaywireGame game,
                             GameConfigStore gameConfigFile, MatchRegistry registry) {
        super(name, "Haywire setup: set the coop (pen) or show where it is, plus a test pen action (operator only).");
        this.displayPrefix = displayPrefix;
        this.game = game;
        this.gameConfigFile = gameConfigFile;
        this.registry = registry;
    }

    public HaywirePenCommand(String name, String displayPrefix, HaywireGame game, GameConfigStore gameConfigFile) {
        this(name, displayPrefix, game, gameConfigFile, null);
    }

    public HaywirePenCommand(HaywireGame game, GameConfigStore gameConfigFile, MatchRegistry registry) {
        this("haywirepen", "/haywirepen", game, gameConfigFile, registry);
    }

    // Old constructor: the original top-level /haywirepen command,
    // kept so existing registration and tests do not change.
    public HaywirePenCommand(HaywireGame game, GameConfigStore gameConfigFile) {
        this("haywirepen", "/haywirepen", game, gameConfigFile);
    }

    // --animal=<type>, defaulting to chicken (the coop) so every
    // old command form keeps its meaning. Unknown type = null,
    // and each action refuses naming the valid list.
    private AnimalType animalType(CommandContext context) {
        String raw = context.get(animalArg);
        if (raw == null || raw.isBlank()) {
            return AnimalType.CHICKEN;
        }
        return AnimalType.byId(raw);
    }

    private boolean refuseUnknownAnimal(CommandContext context, AnimalType type) {
        if (type != null) {
            return false;
        }
        CommandReplies.reply(context, "Haywire: unknown animal — use --animal=<"
                + AnimalType.idList() + ">, for example " + displayPrefix
                + " gate --animal=pig.");
        return true;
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
            case "gate" -> giveGate(context, store, ref, world, animalType(context));
            case "set" -> setPen(context, playerRef, world, animalType(context));
            case "where" -> showPen(context, world, animalType(context));
            case "flip" -> flipPen(context, world, animalType(context));
            case "testpen" -> testPen(context, playerRef, animalType(context));
            default -> sendUsage(context);
        }
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire coop (pen) — usage (stand where the coop should be, on open ground):");
        CommandReplies.reply(context, "  " + displayPrefix + " gate --animal=<" + AnimalType.idList() + ">  — get that animal's DOUBLE pen gate in hand (no --animal = chicken coop); stand outside its pen facing in, with two blocks of clear fence line, and place it (second panel auto-places to your right; placing sets that pen). All five pens are required; your existing coop is already the chicken pen.");
        CommandReplies.reply(context, "  " + displayPrefix + " set  — put the coop where you stand");
        CommandReplies.reply(context, "  " + displayPrefix + " where  — show where the coop is now, and whether it is set");
        CommandReplies.reply(context, "  " + displayPrefix + " flip  — swap which side of the placed gate is the coop interior (if penned animals end up on the wrong side)");
        CommandReplies.reply(context, "  " + displayPrefix + " testpen [--animal=<type>]  — pen one free dummy animal of that type in its pen (TEST ONLY, during a match)");
        CommandReplies.reply(context, "  " + displayPrefix + " testpen --dummy=<id>  — pen that dummy animal instead (see " + CommandReplies.siblingPrefix(displayPrefix, "dummy") + " list)");
        // Status-aware footer: the old static "until the coop
        // is set..." line read as a live failure even after
        // Alayna had placed the gate and got confirmation
        // (2026-12-11). Say what is true right now.
        GameConfig config = game.getGameConfig();
        StringBuilder pens = new StringBuilder();
        for (AnimalType each : AnimalType.ALL) {
            if (pens.length() > 0) pens.append(", ");
            pens.append(each.id()).append(config.isPenSet(each.id()) ? "=SET" : "=NOT SET");
        }
        CommandReplies.reply(context, "Farm pens (template '" + config.farmTemplateName()
                + "'): " + pens + ". Place missing gates in the template editor ("
                + CommandReplies.siblingPrefix(displayPrefix, "instance") + " edit).");
    }

    // Give the pen gate (Alayna, 2026-12-11: "make a command
    // to spawn it in so i can type the command and then place
    // it"). Looks exactly like the vanilla hardwood gate;
    // placing it in the lobby sets the coop (SetupPlacementSystem).
    private void giveGate(CommandContext context,
                          Store<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> store,
                          Ref<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> ref,
                          World world, AnimalType type) {
        if (refuseUnknownAnimal(context, type)) return;
        if (refuseSetup(context)) return;
        if (WorldIdentity.farmLayout(world, game.getGameConfig()) == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context, WorldIdentity.refusalForFarmSetup(
                    world, game.getGameConfig(), "Getting the pen gate"));
            return;
        }
        String given = SetupItems.give(ref, store,
                type.penGateItemId(), SetupItems.PEN_GATE_VANILLA);
        if (given == null) {
            CommandReplies.reply(context, "Haywire: could not give the pen gate — "
                    + "your hotbar may be full, or the gate item is missing. Free a hotbar slot and try again.");
            return;
        }
        CommandReplies.reply(context, "Haywire: double " + type.displayName().toLowerCase() + " pen gate in hand (" + given + "). "
                + "Stand OUTSIDE the coop facing in, with two blocks of clear fence line, and place it — "
                + "the second panel auto-places to your right, both panels swing together, and placing "
                + "sets the " + type.displayName().toLowerCase() + " pen centre and saves it. Only " + type.displayName().toLowerCase() + "s pen here; animals hold F at either panel to rescue them.");
    }

    private void setPen(CommandContext context, PlayerRef playerRef, World world, AnimalType type) {
        if (refuseUnknownAnimal(context, type)) return;
        if (refuseSetup(context)) return;
        WorldIdentity.Layout layout = WorldIdentity.farmLayout(world, game.getGameConfig());
        if (layout == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context, WorldIdentity.refusalForFarmSetup(
                    world, game.getGameConfig(), "Setting the coop"));
            return;
        }
        org.joml.Vector3d position = playerRef.getTransform().getPosition();
        GameConfig config = game.getGameConfig();
        GameConfig.PenLayout pen = new GameConfig.PenLayout();
        pen.x = position.x();
        pen.y = position.y();
        pen.z = position.z();
        pen.set = true;
        config.setPenLayout(type.id(), pen);
        gameConfigFile.save();
        CommandReplies.reply(context, "Haywire: " + type.displayName().toLowerCase()
                + " pen set to " + formatPosition(position) + " — saved to instance.json."
                + " The farmer can now pen " + type.displayName().toLowerCase() + "s there.");
    }

    private void showPen(CommandContext context, World world, AnimalType type) {
        if (refuseUnknownAnimal(context, type)) return;
        GameConfig config = game.getGameConfig();
        CommandReplies.reply(context, "You are in '" + world.getName() + "' — "
                + WorldIdentity.describe(WorldIdentity.of(world, config), config) + ".");
        CommandReplies.reply(context, "Haywire pens — farm template '"
                + config.farmTemplateName() + "' (all five required; "
                + "the existing coop is the chicken pen):");
        for (AnimalType each : AnimalType.ALL) {
            GameConfig.PenLayout pen = config.penLayout(each.id());
            CommandReplies.reply(context, "  " + each.displayName() + " pen: "
                    + (pen.isSet()
                            ? "SET at " + formatPosition(pen.x, pen.y, pen.z)
                                    + (pen.hasGateBlock
                                            ? (pen.gateDouble ? ", double gate" : ", single gate")
                                                    + (pen.gateMirrored ? " mirrored" : "")
                                                    + ", panels (" + pen.panelAX + "," + pen.panelAY + "," + pen.panelAZ
                                                    + ") + (" + pen.panelBX + "," + pen.panelBY + "," + pen.panelBZ + ")"
                                            : ", no placed gate known")
                            : "NOT SET — place its gate with " + displayPrefix
                                    + " gate --animal=" + each.id() + " in the template editor"));
        }
        GameConfig.PenLayout pen = config.penLayout(type.id());
        if (config.hasPenGateDirection(type.id())) {
            org.joml.Vector3d interior = config.penInteriorPosition(type.id(), 0);
            CommandReplies.reply(context, "  " + type.displayName().toLowerCase()
                    + " gate yaw " + pen.gateYawDegrees
                    + " — penned " + type.displayName().toLowerCase()
                    + "s sit inside at " + formatPosition(interior)
                    + ", gate stays open on rescue until a new "
                    + type.displayName().toLowerCase() + " is penned. Wrong side? "
                    + displayPrefix + " flip --animal=" + type.id() + ".");
        }
        CommandReplies.reply(context, "  pen-arrival radius " + config.penRadius
                + " blocks, rescue aim range " + config.rescueRange
                + " blocks; lobby state " + game.getState() + ".");
    }

    // Swap which side of the placed gate is the coop interior.
    // Placement assumes the gate was placed from OUTSIDE the
    // coop; if Alayna placed it from inside, penned animals
    // would sit on the wrong side — this fixes it without
    // re-placing the gate.
    private void flipPen(CommandContext context, World world, AnimalType type) {
        if (refuseUnknownAnimal(context, type)) return;
        if (refuseSetup(context)) return;
        GameConfig config = game.getGameConfig();
        WorldIdentity.Layout layout = WorldIdentity.farmLayout(world, config);
        if (layout == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context,
                    WorldIdentity.refusalForFarmSetup(world, config, "Flipping the pen interior"));
            return;
        }
        GameConfig.PenLayout pen = config.penLayout(type.id());
        if (!pen.hasGateBlock || pen.interiorSide == 0) {
            CommandReplies.reply(context, "Haywire: no placed " + type.displayName().toLowerCase()
                    + " pen gate to flip — place one first with " + displayPrefix
                    + " gate --animal=" + type.id() + " in the template edit world.");
            return;
        }
        pen.interiorSide = -pen.interiorSide;
        config.setPenLayout(type.id(), pen);
        gameConfigFile.save();
        org.joml.Vector3d interior = config.penInteriorPosition(type.id(), 0);
        CommandReplies.reply(context, "Haywire: " + type.displayName().toLowerCase()
                + " pen interior flipped — penned " + type.displayName().toLowerCase()
                + "s will now sit at "
                + (interior == null ? "the pen point" : formatPosition(interior)) + ", saved.");
    }

    private void testPen(CommandContext context, PlayerRef playerRef, AnimalType type) {
        if (refuseUnknownAnimal(context, type)) return;
        // Concurrent matches: testpen acts on ONE match — the
        // sender's own, else the sole running match, else an
        // ambiguous refusal naming every match. It must never
        // pen a dummy in a farm the sender did not mean.
        HaywireGame matchGame = game;
        String matchLabel = "";
        if (registry != null) {
            MatchRegistry.Resolution resolution =
                    registry.resolveMatchForCommand(playerRef.getUuid().toString());
            if (!resolution.resolved()) {
                CommandReplies.reply(context, resolution.error());
                return;
            }
            matchGame = resolution.context().game();
            matchLabel = " in match #" + resolution.context().id();
        }
        if (!matchGame.getGameConfig().isPenSet(type.id())) {
            CommandReplies.reply(context, "Haywire: the " + type.displayName().toLowerCase()
                    + " pen is not set yet — place its gate first with "
                    + displayPrefix + " gate --animal=" + type.id()
                    + " in the template editor. Without that pen there is "
                    + "nowhere to stand to rescue the penned dummy.");
            return;
        }
        if (matchGame.getState() != GameState.PLAYING) {
            CommandReplies.reply(context, "Haywire: testpen only works during a match"
                    + matchLabel + " (state " + matchGame.getState() + ") — "
                    + "start a match first (queue dummies and yourself), then run it.");
            return;
        }
        // Which dummy? The --dummy=<id> argument when given, else
        // the first free dummy animal in the match. A real player
        // is never penned by this action, and a dummy that is
        // already carried or penned is never picked.
        String wanted = context.get(dummyArg);
        String rawAnimal = context.get(animalArg);
        boolean typeChosen = rawAnimal != null && !rawAnimal.isBlank();
        String target = null;
        if (wanted != null && !wanted.isBlank()) {
            if (!matchGame.isDummy(wanted) || !matchGame.getAnimalIds().contains(wanted)) {
                CommandReplies.reply(context, "Haywire: '" + wanted + "' is not a dummy animal in this match"
                        + matchLabel + " (see " + CommandReplies.siblingPrefix(displayPrefix, "dummy") + " list for the ids).");
                return;
            }
            target = wanted;
        } else {
            for (String animalId : matchGame.getAnimalIds()) {
                if (matchGame.isDummy(animalId)
                        && matchGame.getPenManager().stateOf(animalId) == PenManager.AnimalState.FREE
                        && (!typeChosen
                                || matchGame.animalTypeOf(animalId).id().equals(type.id()))) {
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
                for (String animalId : matchGame.getAnimalIds()) {
                    if (states.length() > 0) {
                        states.append(", ");
                    }
                    states.append(animalId).append("=")
                            .append(matchGame.isDummy(animalId) ? "dummy/" : "real/")
                            .append(matchGame.animalTypeOf(animalId).id()).append("/")
                            .append(matchGame.getPenManager().stateOf(animalId));
                }
                CommandReplies.reply(context, "Haywire: no free dummy "
                        + (typeChosen ? type.displayName().toLowerCase() + " " : "")
                        + "animal to pen"
                        + matchLabel + " — match animals: [" + states + "]. Add dummy animals first "
                        + "(" + CommandReplies.siblingPrefix(displayPrefix, "dummy") + " add --role=animal --count=3) in the lobby, "
                        + "or wait for a carried/penned dummy to be freed.");
                return;
            }
        }
        if (matchGame.getPenManager().stateOf(target) != PenManager.AnimalState.FREE) {
            CommandReplies.reply(context, "Haywire: dummy '" + target + "' is not free right now "
                    + "(it is carried or already penned) — pick another one.");
            return;
        }
        if (matchGame.testPenAnimal(target)) {
            CommandReplies.reply(context, "Haywire: dummy '" + target + "' ("
                    + matchGame.animalTypeOf(target).displayName()
                    + ") was penned in the "
                    + matchGame.animalTypeOf(target).displayName().toLowerCase()
                    + " pen (TEST)"
                    + matchLabel + ". "
                    + matchGame.getPenManager().pennedCount() + "/" + matchGame.getPenManager().animalCount()
                    + " animals penned. Now aim at the gate and hold F for "
                    + matchGame.getGameConfig().rescueHoldSeconds + " seconds to rescue them!");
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
