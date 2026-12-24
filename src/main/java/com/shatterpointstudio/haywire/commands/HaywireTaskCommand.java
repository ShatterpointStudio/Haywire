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
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.game.TaskManager;
import com.shatterpointstudio.haywire.world.MatchRegistry;
import com.shatterpointstudio.haywire.world.SetupItems;
import com.shatterpointstudio.haywire.world.WorldIdentity;

// HaywireTaskCommand — the operator-only setup command for task stations.
// ========================================================================
// BEGINNER NOTE — what is this file?
// A match needs task stations on the farm: places where animals do
// the timed-press task to fill the damage meter (see TaskManager).
// But the plugin has to know WHERE those places are. This command
// is how you tell it, by standing in the right spot in-game:
//
//   /haywiretask add --name="rusty barn latch" — put a station where you stand
//   /haywiretask sign                          — get a construction sign, place it
//   /haywiretask add                           — same, with an automatic name
//   /haywiretask list                          — show all six station slots
//   /haywiretask clear                         — remove all stations
//
// WHY does this command exist? The final plan says stations are
// placed with physical markers (a later piece — placing a marker
// item in the world). Until that piece exists, this command is the
// simple, working version: stand at the spot, name the job, and
// the position is saved into config.json so it survives a restart.
//
// WHY a command, when the plan says "physical inputs, not commands"?
// The plan bans commands during the GAMEPLAY loop. This command is
// SETUP, not gameplay: it runs while building the farm, before any
// match, and players never touch it during a match. In fact it
// REFUSES to add or clear stations while a match is running —
// moving a station mid-match would change the game under the
// animals' feet. (Listing is always allowed: looking must always
// be possible.)
//
// WHY AbstractPlayerCommand, not CommandBase?
// Same as HaywirePadCommand / HaywireSpawnCommand: this command
// needs the player's position in the world, and
// AbstractPlayerCommand hands it over directly (verified in the
// 0.8.0 JAR). The trade-off is the same too: it only works
// in-game, never from the server console — which is correct,
// because the console has nowhere to stand.
//
// HOW THE SLOTS WORK:
// There are six station slots (see GameConfig TaskStation1..6,
// and TaskManager.MAX_STATIONS). A slot is EMPTY until it has a
// name — an empty name ("") means "no station here". /haywiretask
// add fills the FIRST empty slot, so stations are always packed
// into slots 1, 2, 3... in the order they were added. That order
// matters: at match start, the FIRST N defined stations are the
// live ones, where N is the scaling table for that lobby size
// (see TaskManager.activate). So add the stations in the order
// you want them to matter — the first ones are always live, the
// later ones are spares for bigger lobbies.
//
// ARGUMENT SHAPES — the lesson from /haywiredummy:
// The action ("add" / "list" / "clear") is a RequiredArg, so it
// stays positional: /haywiretask add ... The name is a DefaultArg
// (it has a default value), and Hytale parses those as NAMED
// arguments — that is why the form is --name="rusty barn latch",
// not "rusty barn latch" on its own. The quotes keep a name with
// spaces together as one value; without them the parser splits
// at the first space. A single word or underscores also work
// (for example --name=rusty_barn_latch).
//
// OPERATOR-ONLY — HOW:
// Same as the other setup commands: Hytale gives the command its
// own permission automatically (openToEveryone is false by
// default), and execute() checks it again before doing anything.
//
// WHERE THE NUMBERS GO:
// Adding a station writes the name and position into the live
// GameConfig in memory (so it works immediately) AND saves
// config.json, so it survives a restart. It also records the
// world you are standing in as FarmWorld, so the station checks
// look in the right world. The save runs in the background (no
// .join()): blocking the world thread on a file write would
// freeze the game for a beat, and a station position is not
// worth that.
public class HaywireTaskCommand extends AbstractPlayerCommand {

    // How this command is written in usage and reply text:
    // "/haywiretask" for the old top-level command, "/haywire task"
    // for the subcommand under /haywire (HaywireRootCommand).
    // The name given to super(...) is the matching registered
    // name ("haywiretask" or "task").
    private final String displayPrefix;

    private final HaywireGame game;
    private final GameConfigStore gameConfigFile;
    // Concurrent matches: setup writes (sign/add/clear) lock
    // while any match is live; the list meter/live station
    // state resolves the sender's / sole match. game is the
    // lobby game. Null in old wiring.
    private final MatchRegistry registry;

    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "sign, add, list, or clear", ArgTypes.STRING);
    private final DefaultArg<String> nameArg =
            withDefaultArg("name", "station name (for add)", ArgTypes.STRING, "", "");

    // name/displayPrefix let this same class run in two places:
    // as the old top-level /haywiretask and as /haywire task
    // (HaywireRootCommand builds the second instance). Only the
    // registered name and the wording of usage/replies differ.
    public HaywireTaskCommand(String name, String displayPrefix, HaywireGame game,
                              GameConfigStore gameConfigFile, MatchRegistry registry) {
        super(name, "Haywire setup: add, list, or clear task stations (operator only).");
        this.displayPrefix = displayPrefix;
        this.game = game;
        this.gameConfigFile = gameConfigFile;
        this.registry = registry;
    }

    public HaywireTaskCommand(String name, String displayPrefix, HaywireGame game, GameConfigStore gameConfigFile) {
        this(name, displayPrefix, game, gameConfigFile, null);
    }

    public HaywireTaskCommand(HaywireGame game, GameConfigStore gameConfigFile, MatchRegistry registry) {
        this("haywiretask", "/haywiretask", game, gameConfigFile, registry);
    }

    // Old constructor: the original top-level /haywiretask command,
    // kept so existing registration and tests do not change.
    public HaywireTaskCommand(HaywireGame game, GameConfigStore gameConfigFile) {
        this("haywiretask", "/haywiretask", game, gameConfigFile);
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
            case "sign" -> giveSign(context, store, ref, world);
            case "add" -> addStation(context, playerRef, world);
            case "list" -> listStations(context, playerRef, world);
            case "clear" -> clearStations(context, world);
            default -> sendUsage(context);
        }
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire task stations — usage (stand where the station should be, on the farm):");
        CommandReplies.reply(context, "  " + displayPrefix + " sign  — get an under-construction sign in hand, then place it where the station belongs (placing it registers the station; repeat for each sign)");
        CommandReplies.reply(context, "  " + displayPrefix + " add --name=\"rusty barn latch\"  — put a station where you stand (quotes keep the spaces; underscores like rusty_barn_latch also work)");
        CommandReplies.reply(context, "  " + displayPrefix + " add  — same, with an automatic name");
        CommandReplies.reply(context, "  " + displayPrefix + " list  — show all six station slots");
        CommandReplies.reply(context, "  " + displayPrefix + " clear  — remove all stations");
        CommandReplies.reply(context, "Stations are setup only. Add / clear are refused while a match is running — "
                + "define up to 6 stations before the match, spread across the farm.");
    }

    // Give a task sign (Alayna, 2026-12-11: "we should also
    // have a command for the task station construction
    // signs"). Placing it in the lobby registers the next
    // station slot (SetupPlacementSystem); run it again for
    // each sign. Stations added with /haywiretask add instead
    // get a temporary sign block during matches.
    private void giveSign(CommandContext context,
                          Store<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> store,
                          Ref<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> ref,
                          World world) {
        if (refuseSetup(context)) return;
        // Slice 1: the sign's slot comes from the layout of
        // the world you are standing in.
        WorldIdentity.Layout layout = WorldIdentity.farmLayout(world, game.getGameConfig());
        if (layout == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context, WorldIdentity.refusalForFarmSetup(
                    world, game.getGameConfig(), "Getting a task sign"));
            return;
        }
        boolean template = layout == WorldIdentity.Layout.TEMPLATE;
        int slot = template ? game.getGameConfig().firstEmptyTemplateTaskStationSlot()
                : game.getGameConfig().firstEmptyTemplateTaskStationSlot();
        if (slot < 0) {
            CommandReplies.reply(context, "Haywire: all 6 " + "FARM"
                    + " station slots are full — use " + displayPrefix + " clear in this world to start over.");
            return;
        }
        // Per-station variant for the next free slot, so the
        // placed sign's prompt identity is that station's.
        String given = SetupItems.give(ref, store,
                SetupItems.taskSignItemForSlot(slot), SetupItems.TASK_SIGN_VANILLA);
        if (given == null) {
            CommandReplies.reply(context, "Haywire: could not give a task sign — "
                    + "your hotbar may be full, or the sign item is missing. Free a hotbar slot and try again.");
            return;
        }
        CommandReplies.reply(context, "Haywire: construction sign in hand (" + given
                + ", station " + slot + "). "
                + "Place it where the task station belongs — placing it registers station "
                + slot + " and saves it. "
                + "Run " + displayPrefix + " sign again for the next sign ("
                + (template ? game.getGameConfig().definedTemplateTaskStationCount()
                        : game.getGameConfig().definedTemplateTaskStationCount())
                + " defined in the " + "FARM" + " layout so far).");
    }

    private void addStation(CommandContext context, PlayerRef playerRef, World world) {
        // Stations are part of every live match once it starts:
        // adding one mid-match would change the game under the
        // animals' feet. Setup locks while ANY match is live.
        if (refuseSetup(context)) return;
        GameConfig config = game.getGameConfig();
        WorldIdentity.Layout layout = WorldIdentity.farmLayout(world, config);
        if (layout == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context,
                    WorldIdentity.refusalForFarmSetup(world, config, "Adding task stations"));
            return;
        }
        boolean template = layout == WorldIdentity.Layout.TEMPLATE;
        int slot = template ? config.firstEmptyTemplateTaskStationSlot()
                : config.firstEmptyTemplateTaskStationSlot();
        if (slot < 0) {
            CommandReplies.reply(context, "Haywire: all 6 " + "FARM"
                    + " station slots are full — use " + displayPrefix + " clear in this world to start over.");
            return;
        }
        // The name: what the operator typed, or the automatic
        // flavour name for this slot. Names must be unique — two
        // stations called the same thing would be confusing in
        // every chat message and log line.
        String name = context.get(nameArg);
        if (name == null || name.isBlank()) {
            int flavour = Math.min(slot - 1, TaskManager.DEFAULT_NAMES.length - 1);
            name = TaskManager.DEFAULT_NAMES[flavour];
        } else {
            name = name.trim();
        }
        if (name.length() > 40) {
            CommandReplies.reply(context, "Haywire: station names must be 40 characters or fewer.");
            return;
        }
        for (int other = 1; other <= TaskManager.MAX_STATIONS; other++) {
            boolean set = template ? config.isTemplateTaskStationSet(other) : config.isTemplateTaskStationSet(other);
            String otherName = template ? config.templateTaskStationName(other) : config.templateTaskStationName(other);
            if (set && otherName.equalsIgnoreCase(name)) {
                CommandReplies.reply(context, "Haywire: a station called \"" + name + "\" already exists "
                        + "(slot " + other + ") — pick a different name.");
                return;
            }
        }
        // The player's feet: getTransform().getPosition() is where
        // they are standing right now (verified in the 0.8.0 JAR).
        // Stand on open, flat ground at the station — the station
        // zone is a circle around this point (TaskStationRadius),
        // so a spot inside a wall would be a station nobody can
        // stand in.
        org.joml.Vector3d position = playerRef.getTransform().getPosition();
        if (template) {
            config.setTemplateTaskStation(slot, name, position.x(), position.y(), position.z());
        } else {
            config.setTemplateTaskStation(slot, name, position.x(), position.y(), position.z());
        }
        // Save in the background — see the class comment for why
        // there is no .join() here.
        gameConfigFile.save();
        CommandReplies.reply(context, "Haywire: task station " + slot + " \"" + name + "\" set to "
                + formatPosition(position) + " in the " + "FARM"
                + " layout — saved to tasks/instance.json. "
                + (template ? config.definedTemplateTaskStationCount() : config.definedTemplateTaskStationCount())
                + " station(s) defined there (need 4 for 3-4 animals, 5 for 5-6, 6 for 7-8).");
    }

    private void listStations(CommandContext context, PlayerRef playerRef, World world) {
        GameConfig config = game.getGameConfig();
        CommandReplies.reply(context, "You are in '" + world.getName() + "' — "
                + WorldIdentity.describe(WorldIdentity.of(world, config), config) + ".");
        // Concurrent matches: live station state + the damage
        // meter belong to ONE match — the sender's own, else
        // the sole running match. No match running is fine
        // (setup listing, no meter); several matches with the
        // sender in none refuses the meter part, naming every
        // match, instead of showing the wrong farm's meter.
        HaywireGame matchGame = registry == null ? game : null;
        String matchLabel = "";
        String meterRefusal = null;
        if (registry != null && registry.hasActiveSessions()) {
            MatchRegistry.Resolution resolution =
                    registry.resolveMatchForCommand(playerRef.getUuid().toString());
            if (resolution.resolved()) {
                matchGame = resolution.context().game();
                matchLabel = " (match #" + resolution.context().id() + ")";
            } else {
                meterRefusal = resolution.error();
            }
        }
        listLayout(context, config, false, matchGame, matchLabel, meterRefusal);
        listLayout(context, config, true, matchGame, matchLabel, meterRefusal);
    }

    private void listLayout(CommandContext context, GameConfig config, boolean template,
                            HaywireGame matchGame, String matchLabel, String meterRefusal) {
        CommandReplies.reply(context, "Haywire task stations — " + "FARM"
                + " layout (" + (template ? config.definedTemplateTaskStationCount()
                        : config.definedTemplateTaskStationCount()) + " defined"
                + (template ? ", '" + config.farmTemplateName() + "' template"
                        : ", lobby world '" + config.lobbyWorldName() + "', current match") + "):");
        for (int slot = 1; slot <= TaskManager.MAX_STATIONS; slot++) {
            boolean set = template ? config.isTemplateTaskStationSet(slot) : config.isTemplateTaskStationSet(slot);
            if (!set) {
                CommandReplies.reply(context, "  " + slot + ". (empty)");
                continue;
            }
            org.joml.Vector3d at = template ? config.templateTaskStationPosition(slot)
                    : config.templateTaskStationPosition(slot);
            // If the resolved match is running, add its live
            // state: is this station active, finished, waiting?
            String live = "";
            if (!template && matchGame != null
                    && (matchGame.getState() == GameState.PLAYING
                        || matchGame.getState() == GameState.SCRAMBLE)) {
                TaskManager.StationView view = matchGame.getTaskManager().stationByIndex(slot);
                if (view != null) {
                    live = view.completed() ? " — COMPLETED"
                            : view.active() ? " — active (" + view.hits() + "/" + view.hitsNeeded() + " hits)"
                            : " — defined, but not active this match";
                }
            }
            CommandReplies.reply(context, "  " + slot + ". \""
                    + (template ? config.templateTaskStationName(slot) : config.templateTaskStationName(slot))
                    + "\" at " + formatPosition(at)
                    + ((template ? config.templateTaskStationHasSign(slot)
                            : config.templateTaskStationHasSign(slot)) ? " (placed sign)" : "") + live);
        }
        if (!template) {
            if (meterRefusal != null) {
                CommandReplies.reply(context, "  damage meter: not shown — " + meterRefusal);
            } else if (matchGame == null) {
                CommandReplies.reply(context, "  damage meter: no match is running.");
            } else {
                CommandReplies.reply(context, "  damage meter" + matchLabel + ": "
                        + matchGame.getTaskManager().completedCount()
                        + "/" + matchGame.getTaskManager().neededCount()
                        + (matchGame.getTaskManager().isMeterFull() ? " — FULL" : "") + ".");
            }
        }
    }

    private void clearStations(CommandContext context, World world) {
        // Same rule as add: setup locks while any match is live.
        if (refuseSetup(context)) return;
        GameConfig config = game.getGameConfig();
        WorldIdentity.Layout layout = WorldIdentity.farmLayout(world, config);
        if (layout == WorldIdentity.Layout.NONE) {
            CommandReplies.reply(context,
                    WorldIdentity.refusalForFarmSetup(world, config, "Clearing task stations"));
            return;
        }
        boolean template = layout == WorldIdentity.Layout.TEMPLATE;
        int removed = template ? config.definedTemplateTaskStationCount()
                : config.definedTemplateTaskStationCount();
        for (int slot = 1; slot <= TaskManager.MAX_STATIONS; slot++) {
            if (template) {
                config.setTemplateTaskStation(slot, "", 0.0, 0.0, 0.0);
            } else {
                config.setTemplateTaskStation(slot, "", 0.0, 0.0, 0.0);
            }
        }
        gameConfigFile.save();
        CommandReplies.reply(context, "Haywire: removed " + removed + " " + "FARM"
                + " task station(s) — all six slots there are empty now. The other layout was not touched. "
                + "Placed sign blocks stay in the world as decoration; break them by hand if you do not want them.");
    }

    private static String formatPosition(org.joml.Vector3d position) {
        return "(" + Math.round(position.x() * 10.0) / 10.0 + ", "
                + Math.round(position.y() * 10.0) / 10.0 + ", "
                + Math.round(position.z() * 10.0) / 10.0 + ")";
    }
}
