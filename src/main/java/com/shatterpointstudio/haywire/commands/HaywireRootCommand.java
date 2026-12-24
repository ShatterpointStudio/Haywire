package com.shatterpointstudio.haywire.commands;

import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.shatterpointstudio.haywire.config.GameConfigStore;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.world.DummySpawner;
import com.shatterpointstudio.haywire.world.InstanceSpike;
import com.shatterpointstudio.haywire.world.MatchRegistry;
import com.shatterpointstudio.haywire.world.WorldBridge;

// HaywireRootCommand — one front door for every Haywire command.
// ===============================================================
// BEGINNER NOTE — what is this file?
// Haywire's commands used to be eleven separate top-level
// commands with long names: /haywiredummy, /haywirepad,
// /haywirespawn, and so on. They still exist (nothing breaks),
// but this class adds a second, shorter spelling for each one
// under a single root:
//
//   /haywire dummy ...      (same as /haywiredummy ...)
//   /haywire pad ...        (same as /haywirepad ...)
//   /haywire spawn ...      /haywire lobby ...
//   /haywire task ...       /haywire press
//   /haywire skip           /haywire pen ...
//   /haywire exit ...       /haywire endscreen ...
//   /haywire instance ...
//
// Typing just /haywire lists the subcommands the sender is
// allowed to use. That listing is built in: this class extends
// AbstractCommandCollection, Hytale's base class for a command
// that only groups subcommands (verified against the 0.8.3 JAR:
// its constructor takes a name and a description, and running
// it with no subcommand prints the usage list).
//
// HOW THE TWO SPELLINGS SHARE CODE:
// Each command class takes a name and a display prefix, so the
// same class can be built twice — once as the old top-level
// command (its old constructor) and once here as a subcommand
// named just "dummy", "pad", ... with display prefix
// "/haywire dummy", "/haywire pad", ... so usage and reply text
// always shows the spelling the sender actually used. Both
// instances talk to the same game objects, so the two spellings
// can never disagree about state.
//
// CONCURRENT MATCHES: game/dummySpawner/worldBridge here are
// the LOBBY trio, and every subcommand also receives the same
// MatchRegistry the top-level commands received — setup gates,
// skip/test-action resolution and press dispatch must behave
// identically whichever spelling the operator types. The
// instance subcommand reaches the registry through the spike
// (its status already lists every running match).
//
// PERMISSIONS — READ THIS BEFORE CHANGING ANYTHING:
// The old top-level commands each got an automatic permission
// node from Hytale: the plugin's base permission plus the
// command name, e.g. "<base>.haywiredummy". Only operators (who
// hold those nodes) could run them. A subcommand named "dummy"
// would instead generate a DIFFERENT node, so each operator
// subcommand below pins its permission back to the old node
// with requirePermission(basePermission + ".haywiredummy") and
// friends, BEFORE addSubCommand(...). That keeps exactly the
// same people able to run exactly the same commands, whichever
// spelling they type. basePermission is the plugin's base
// permission (HaywirePlugin passes getBasePermission()).
//
// /haywire press is the one exception: it stays open to
// everyone, like /haywirepress always was, because any animal
// in a match must be able to press. Its own constructor calls
// requireNoPermission(), and the game still gates who may
// actually press.
//
// The root itself is open (requireNoPermission) on purpose.
// Hytale checks a subcommand's permission AND then its parent's
// (AbstractCommand.hasPermission walks up to the parent), so a
// permission on the root would become an extra node every
// operator also needs, on top of the old per-command nodes.
// With the root open, the per-subcommand nodes above are the
// only gate — same as before — and /haywire on its own just
// prints the list of subcommands the sender may use.
public class HaywireRootCommand extends AbstractCommandCollection {

    // Old constructor without the registry, kept for existing
    // callers/tests. Production registration passes the
    // registry so both spellings resolve matches identically.
    public HaywireRootCommand(HaywireGame game, DummySpawner dummySpawner,
                              GameConfigStore gameConfigFile, WorldBridge worldBridge,
                              InstanceSpike instanceSpike, String basePermission) {
        this(game, dummySpawner, gameConfigFile, worldBridge, instanceSpike, null, basePermission);
    }

    public HaywireRootCommand(HaywireGame game, DummySpawner dummySpawner,
                              GameConfigStore gameConfigFile, WorldBridge worldBridge,
                              InstanceSpike instanceSpike, MatchRegistry registry,
                              String basePermission) {
        super("haywire", "Haywire commands: setup and test tools (operator only, except press).");
        // Open root — see the PERMISSIONS note above. The
        // subcommands below carry the actual permission checks.
        requireNoPermission();

        HaywireDummyCommand dummy =
                new HaywireDummyCommand("dummy", "/haywire dummy", game, dummySpawner, registry);
        dummy.requirePermission(basePermission + ".haywiredummy");
        addSubCommand(dummy);

        HaywirePadCommand pad =
                new HaywirePadCommand("pad", "/haywire pad", game, gameConfigFile, registry);
        pad.requirePermission(basePermission + ".haywirepad");
        addSubCommand(pad);

        HaywireSpawnCommand spawn =
                new HaywireSpawnCommand("spawn", "/haywire spawn", game, gameConfigFile, registry);
        spawn.requirePermission(basePermission + ".haywirespawn");
        addSubCommand(spawn);

        HaywireLobbyCommand lobby =
                new HaywireLobbyCommand("lobby", "/haywire lobby", game, gameConfigFile, registry);
        lobby.requirePermission(basePermission + ".haywirelobby");
        addSubCommand(lobby);

        HaywireTaskCommand task =
                new HaywireTaskCommand("task", "/haywire task", game, gameConfigFile, registry);
        task.requirePermission(basePermission + ".haywiretask");
        addSubCommand(task);

        // Press is open to everyone (see above): no
        // requirePermission here, its constructor already calls
        // requireNoPermission().
        addSubCommand(new HaywirePressCommand("press", "/haywire press", worldBridge, registry));

        HaywireSkipCommand skip =
                new HaywireSkipCommand("skip", "/haywire skip", game, registry);
        skip.requirePermission(basePermission + ".haywireskip");
        addSubCommand(skip);

        HaywirePenCommand pen =
                new HaywirePenCommand("pen", "/haywire pen", game, gameConfigFile, registry);
        pen.requirePermission(basePermission + ".haywirepen");
        addSubCommand(pen);

        HaywireExitCommand exit =
                new HaywireExitCommand("exit", "/haywire exit", game, gameConfigFile, registry);
        exit.requirePermission(basePermission + ".haywireexit");
        addSubCommand(exit);

        HaywireEndScreenCommand endscreen = new HaywireEndScreenCommand(
                "endscreen", "/haywire endscreen", game, gameConfigFile, worldBridge, registry);
        endscreen.requirePermission(basePermission + ".haywireendscreen");
        addSubCommand(endscreen);

        // Animal selector spots/pick: open command (anyone may
        // select), set checks the operator node inside.
        addSubCommand(new HaywireAnimalCommand("animal", "/haywire animal",
                game, gameConfigFile, registry, worldBridge,
                basePermission + ".haywireanimal"));

        HaywireInstanceCommand instance = new HaywireInstanceCommand(
                "instance", "/haywire instance", game, instanceSpike, gameConfigFile);
        instance.requirePermission(basePermission + ".haywireinstance");
        addSubCommand(instance);
    }
}
