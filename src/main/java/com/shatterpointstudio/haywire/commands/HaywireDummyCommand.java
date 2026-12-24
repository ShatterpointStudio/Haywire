package com.shatterpointstudio.haywire.commands;

import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.DefaultArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.shatterpointstudio.haywire.game.AnimalType;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.game.LobbyManager;
import com.shatterpointstudio.haywire.game.RolePreference;
import com.shatterpointstudio.haywire.world.DummySpawner;
import com.shatterpointstudio.haywire.world.MatchRegistry;
import com.shatterpointstudio.haywire.world.WorldIdentity;

import java.util.List;

// HaywireDummyCommand — the operator-only test command for lobby dummies.
// =========================================================================
// BEGINNER NOTE — what is this file?
// This is a Hytale command: something an operator types in chat or
// in the server console to make the plugin do a test-only job. It is
// the ONLY way test dummies get into the lobby (see LobbyManager).
//
//   /haywiredummy add --role=animal --count=3     — add 3 dummy animals to the queue
//   /haywiredummy add --role=farmer --count=1     — add 1 dummy farmer to the queue
//   /haywiredummy remove --role=animal --count=1  — remove 1 dummy animal
//   /haywiredummy clear            — remove all dummies
//   /haywiredummy list             — show who is queued, dummies marked
//
// WHY --role= / --count= and not "animal 3"?
// Hytale parses arguments by shape: the action ("add") is a
// RequiredArg, so it stays positional. But role and count are
// DefaultArgs — they have default values ("animal" and 1) — and
// Hytale treats those as NAMED arguments, so they must be written
// --role=animal --count=3. Writing "animal 3" after "add" is
// silently ignored by Hytale's parser, which is exactly the bug
// Alayna hit in the live test on 2026-12-10: the command ran with
// the defaults instead of the values she typed. The usage message
// below shows the named form, and so do the docs (README, SETUP,
// docs/TESTING.md) — all four were wrong before this fix.
//
// WHY does this exist? Alayna tests alone, and a match needs at
// least 4 players (3 animals + 1 farmer). Dummies fill the empty
// seats so she can test the lobby, the countdown, role assignment
// and the state machine by herself. They are NOT AI players and
// they never play the game — they just stand in the queue.
//
// OPERATOR-ONLY — HOW:
// Hytale gives every plugin command its own permission automatically
// (verified against the 0.8.0 JAR: AbstractCommand generates a
// permission from the plugin's base permission plus the command
// name, and openToEveryone is false by default). For this command
// that node is "shatterpointstudio_haywire.haywiredummy". Only
// players who have that permission — in practice, server operators
// — can run it. On top of that, executeSync() below checks the
// sender's permission again and refuses with a message if they do
// not have it, so the rule is enforced in two places, not one.
// A normal player who tries it gets "You do not have permission…"
// and no dummy is ever added.
//
// COMMANDS ARE OK HERE — and only here:
// The plan says commands are OK during setup / testing, but NEVER
// during the gameplay loop. This command is a setup/test tool. It
// does not play the game, it does not give points, and it cannot
// be used by a player mid-match to change anything.
//
// HOW THE COMMAND API WORKS (verified against the real 0.8.0 JAR):
//   - CommandBase is the simple synchronous command class:
//     super(name, description), then override executeSync(context).
//   - Arguments are declared in the constructor with withRequiredArg
//     / withDefaultArg and the ArgTypes helpers (STRING, INTEGER),
//     and read back in executeSync() with context.get(arg).
//     RequiredArgs stay positional; DefaultArgs become named
//     arguments (--role= / --count=) — see the note at the top.
//   - Replies go through CommandReplies.reply(context, ...) —
//     NOT context.sendMessage(...) directly. In Alayna's live test
//     the context.sendMessage replies never appeared in chat, so
//     replies now go straight to the player when the sender is a
//     player (see CommandReplies for the full story).
//   - HaywirePlugin registers this command in setup() with
//     getCommandRegistry().registerCommand(...).
public class HaywireDummyCommand extends CommandBase {

    // How this command is written in usage and reply text:
    // "/haywiredummy" for the old top-level command, "/haywire dummy"
    // for the subcommand under /haywire (HaywireRootCommand).
    // The name given to super(...) is the matching registered
    // name ("haywiredummy" or "dummy").
    private final String displayPrefix;

    private final HaywireGame game;

    // Spawns / despawns the visible bodies for dummies, if bodies
    // are enabled (DummyModelAsset in config.json). May be null in
    // tests that construct this command without a world — every use
    // below checks for null first, so a missing spawner just means
    // no bodies, never a crash.
    private final DummySpawner dummySpawner;

    // Concurrent matches registry (null in old/test wiring):
    // game/dummySpawner above are the LOBBY trio — the shared
    // queue and pad bodies — so add/remove/clear always act on
    // the queue for the NEXT match, never on a running match's
    // farm dummies. The registry is only read for list status.
    private final MatchRegistry registry;

    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "add, remove, clear, or list", ArgTypes.STRING);
    private final DefaultArg<String> roleArg =
            withDefaultArg("role", "animal or farmer (for add / remove)", ArgTypes.STRING, "animal", "animal");
    private final DefaultArg<String> animalArg =
            withDefaultArg("animal", "animal type for dummy animals (default: random mix)",
                    ArgTypes.STRING, "", "");
    private final DefaultArg<Integer> countArg =
            withDefaultArg("count", "how many dummies (for add / remove)", ArgTypes.INTEGER, 1, "1");

    // name/displayPrefix let this same class run in two places:
    // as the old top-level /haywiredummy and as /haywire dummy
    // (HaywireRootCommand builds the second instance). Only the
    // registered name and the wording of usage/replies differ.
    public HaywireDummyCommand(String name, String displayPrefix, HaywireGame game,
                               DummySpawner dummySpawner, MatchRegistry registry) {
        super(name, "Haywire test command: add, remove, clear, or list lobby test dummies (operator only).");
        this.displayPrefix = displayPrefix;
        this.game = game;
        this.dummySpawner = dummySpawner;
        this.registry = registry;
    }

    public HaywireDummyCommand(String name, String displayPrefix, HaywireGame game, DummySpawner dummySpawner) {
        this(name, displayPrefix, game, dummySpawner, null);
    }

    // Top-level /haywiredummy with the concurrent-matches registry.
    public HaywireDummyCommand(HaywireGame game, DummySpawner dummySpawner, MatchRegistry registry) {
        this("haywiredummy", "/haywiredummy", game, dummySpawner, registry);
    }

    // Old constructor: the original top-level /haywiredummy command,
    // kept so existing registration and tests do not change.
    public HaywireDummyCommand(HaywireGame game, DummySpawner dummySpawner) {
        this("haywiredummy", "/haywiredummy", game, dummySpawner);
    }

    // Old constructor, kept so existing tests / callers that build
    // this command without a spawner still compile: dummies work
    // exactly as before, just without visible bodies.
    public HaywireDummyCommand(HaywireGame game) {
        this(game, null);
    }

    @Override
    protected void executeSync(CommandContext context) {
        // Belt and braces: Hytale's permission system should already
        // have blocked anyone without the permission, but check
        // again here so the rule is explicit in our own code too.
        // Console senders (isPlayer() == false) are always allowed:
        // the console is the server operator.
        String permission = getPermission();
        if (permission != null && context.isPlayer()
                && !context.sender().hasPermission(permission)) {
            CommandReplies.reply(context, "Haywire: you do not have permission to use " + displayPrefix + " (operator only).");
            return;
        }

        String action = context.get(actionArg);
        if (action == null) {
            sendUsage(context);
            return;
        }
        switch (action.toLowerCase()) {
            case "add" -> addDummies(context);
            case "remove" -> removeDummies(context);
            case "clear" -> clearDummies(context);
            case "list" -> listQueue(context);
            default -> sendUsage(context);
        }
    }

    private void sendUsage(CommandContext context) {
        CommandReplies.reply(context, "Haywire test dummies — usage:");
        CommandReplies.reply(context, "  " + displayPrefix + " add --role=animal --count=3  — add dummy animals (random mix of chicken/pig/cow/sheep/goat)");
        CommandReplies.reply(context, "  " + displayPrefix + " add --role=animal --count=2 --animal=pig  — add dummy pigs specifically");
        CommandReplies.reply(context, "  " + displayPrefix + " add --role=farmer --count=1  — add dummy farmers");
        CommandReplies.reply(context, "  " + displayPrefix + " remove --role=animal --count=1  — remove dummy animals");
        CommandReplies.reply(context, "  " + displayPrefix + " clear  — remove all dummies");
        CommandReplies.reply(context, "  " + displayPrefix + " list  — show the lobby queue");
        CommandReplies.reply(context, "Dummies are test-only: they count toward the minimum, trigger the countdown, "
                + "and get a role — then do nothing in-game and earn no points.");
    }

    private void addDummies(CommandContext context) {
        // Concurrent matches: NO state gate here any more. The
        // queue belongs to the permanent lobby game and reopens
        // the moment a match launches, so dummies for the NEXT
        // match may be added while earlier matches are running
        // (the old LOBBY-state gate was the single-match rule —
        // bug 4, 2026-12-10 — and the lobby game now never
        // leaves LOBBY anyway). The countdown gate in
        // MatchRegistry still holds the launch while every farm
        // slot is busy, and LobbyManager's join blocker refuses
        // anyone already in a match. Remove / clear / list are
        // likewise ungated: cleaning up and looking must always
        // be possible.
        // Slice 1 wrong-world guard: dummies queue on the
        // lobby pads, so adding them from the template editor
        // or a live copy refuses. The server console has no
        // world and stays allowed (it is the operator).
        if (context.isPlayer()) {
            com.hypixel.hytale.server.core.universe.Universe universe =
                    com.hypixel.hytale.server.core.universe.Universe.get();
            com.hypixel.hytale.server.core.universe.PlayerRef sender = universe == null ? null
                    : universe.getPlayer(context.sender().getUuid());
            com.hypixel.hytale.server.core.universe.world.World senderWorld = sender == null ? null
                    : universe.getWorld(sender.getWorldUuid());
            String refusal = WorldIdentity.requireLobby(senderWorld, game.getGameConfig(),
                    "Adding test dummies");
            if (refusal != null) {
                CommandReplies.reply(context, refusal);
                return;
            }
        }
        RolePreference preference = parseRole(context.get(roleArg));
        if (preference == null) {
            CommandReplies.reply(context, "Haywire: role must be 'animal' or 'farmer'.");
            return;
        }
        String rawAnimal = context.get(animalArg);
        AnimalType animalType = rawAnimal == null || rawAnimal.isBlank()
                ? null : AnimalType.byId(rawAnimal);
        if (rawAnimal != null && !rawAnimal.isBlank() && animalType == null) {
            CommandReplies.reply(context, "Haywire: unknown animal '" + rawAnimal
                    + "' — use --animal=<" + AnimalType.idList() + ">.");
            return;
        }
        int count = clampCount(context.get(countArg));
        LobbyManager lobby = game.getLobby();
        int added = 0;
        java.util.List<String> addedTypes = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            String dummyId = lobby.addDummy(preference,
                    animalType == null ? null : animalType.id());
            if (dummyId == null) {
                break;
            }
            added++;
            String dummyType = null;
            for (LobbyManager.LobbyEntry entry : lobby.queuedEntries()) {
                if (entry.playerId().equals(dummyId)) {
                    dummyType = entry.animalTypeId();
                }
            }
            if (dummyType != null) {
                addedTypes.add(dummyType);
            }
            // Give the dummy a visible body at its pad, if bodies
            // are enabled (DummyModelAsset in config.json). If the
            // spawner is missing or bodies are off, this is a no-op
            // and the dummy is still queued exactly as before.
            if (dummySpawner != null) {
                dummySpawner.spawnDummy(dummyId, preference, dummyType);
            }
        }
        if (added == 0) {
            CommandReplies.reply(context, "Haywire: lobby is full — no dummy added.");
            return;
        }
        CommandReplies.reply(context, "Haywire: added " + added + " test dummy "
                + (preference == RolePreference.FARMER ? "farmer(s)"
                        : "animal(s) " + addedTypes)
                + " to the lobby (" + lobby.queuedCount() + " queued).");
        if (lobby.isCountdownRunning()) {
            CommandReplies.reply(context, "Haywire: countdown is running — " + lobby.countdownSecondsRemaining() + " seconds left.");
        }
    }

    private void removeDummies(CommandContext context) {
        RolePreference preference = parseRole(context.get(roleArg));
        if (preference == null) {
            CommandReplies.reply(context, "Haywire: role must be 'animal' or 'farmer'.");
            return;
        }
        int count = clampCount(context.get(countArg));
        LobbyManager lobby = game.getLobby();
        int removed = 0;
        for (int i = 0; i < count; i++) {
            String removedId = lobby.removeDummy(preference);
            if (removedId == null) {
                break;
            }
            removed++;
            // Despawn its body too, if it had one.
            if (dummySpawner != null) {
                dummySpawner.removeDummy(removedId);
            }
        }
        if (removed == 0) {
            CommandReplies.reply(context, "Haywire: no dummy " + (preference == RolePreference.FARMER ? "farmer" : "animal") + " to remove.");
            return;
        }
        CommandReplies.reply(context, "Haywire: removed " + removed + " test dummy "
                + (preference == RolePreference.FARMER ? "farmer(s)" : "animal(s)")
                + " (" + lobby.queuedCount() + " queued).");
    }

    private void clearDummies(CommandContext context) {
        // Scoped clear: capture exactly the QUEUED dummy ids
        // first, then despawn only those pad bodies. Never
        // clearAll() here — with concurrent matches that could
        // wipe bodies belonging to a running match (each match
        // has its own spawner, but the lobby spawner's queued
        // spawns must also not be invalidated for dummies that
        // were not removed).
        List<String> queuedDummyIds = game.getLobby().dummyIds();
        int removed = game.getLobby().clearDummies();
        if (dummySpawner != null) {
            for (String dummyId : queuedDummyIds) {
                dummySpawner.removeDummy(dummyId);
            }
        }
        CommandReplies.reply(context, "Haywire: removed " + removed + " test dummy/dummies from the lobby queue.");
    }

    private void listQueue(CommandContext context) {
        LobbyManager lobby = game.getLobby();
        List<LobbyManager.LobbyEntry> entries = lobby.queuedEntries();
        CommandReplies.reply(context, "Haywire lobby: " + entries.size() + " queued, state " + game.getState()
                + (lobby.isCountdownRunning() ? ", countdown " + lobby.countdownSecondsRemaining() + "s" : ", no countdown")
                + ".");
        if (entries.isEmpty()) {
            CommandReplies.reply(context, "  (queue is empty)");
        } else {
            for (LobbyManager.LobbyEntry entry : entries) {
                CommandReplies.reply(context, "  - " + entry.playerId() + " (" + entry.preference()
                        + (entry.animalTypeId() != null
                                ? ", " + AnimalType.byIdOrDefault(entry.animalTypeId()).displayName()
                                : "")
                        + (entry.isDummy() ? ", TEST DUMMY" : ", real player") + ")");
            }
        }
        // Concurrent matches: every running match + held
        // countdown reason, so list answers "what is running?"
        // as well as "who is queued?".
        if (registry != null) {
            for (String line : registry.statusLines()) {
                CommandReplies.reply(context, line);
            }
        }
    }

    // "animal" -> ANIMAL, "farmer" -> FARMER, anything else -> null.
    // A null return means the caller should send an error message.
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

    // Counts must be 1-8: never 0 or negative (which would do
    // nothing), and never more than a whole lobby's worth at once.
    private int clampCount(Integer count) {
        if (count == null) {
            return 1;
        }
        if (count < 1) {
            return 1;
        }
        if (count > 8) {
            return 8;
        }
        return count;
    }
}
