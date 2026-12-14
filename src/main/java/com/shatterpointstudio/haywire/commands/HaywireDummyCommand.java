package com.shatterpointstudio.haywire.commands;

import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.DefaultArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.game.LobbyManager;
import com.shatterpointstudio.haywire.game.RolePreference;
import com.shatterpointstudio.haywire.world.DummySpawner;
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

    private final HaywireGame game;

    // Spawns / despawns the visible bodies for dummies, if bodies
    // are enabled (DummyModelAsset in config.json). May be null in
    // tests that construct this command without a world — every use
    // below checks for null first, so a missing spawner just means
    // no bodies, never a crash.
    private final DummySpawner dummySpawner;

    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "add, remove, clear, or list", ArgTypes.STRING);
    private final DefaultArg<String> roleArg =
            withDefaultArg("role", "animal or farmer (for add / remove)", ArgTypes.STRING, "animal", "animal");
    private final DefaultArg<Integer> countArg =
            withDefaultArg("count", "how many dummies (for add / remove)", ArgTypes.INTEGER, 1, "1");

    public HaywireDummyCommand(HaywireGame game, DummySpawner dummySpawner) {
        // The command name is "haywiredummy" and the second string
        // is its description, shown in Hytale's help.
        super("haywiredummy", "Haywire test command: add, remove, clear, or list lobby test dummies (operator only).");
        this.game = game;
        this.dummySpawner = dummySpawner;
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
            CommandReplies.reply(context, "Haywire: you do not have permission to use /haywiredummy (operator only).");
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
        CommandReplies.reply(context, "  /haywiredummy add --role=animal --count=3  — add dummy animals");
        CommandReplies.reply(context, "  /haywiredummy add --role=farmer --count=1  — add dummy farmers");
        CommandReplies.reply(context, "  /haywiredummy remove --role=animal --count=1  — remove dummy animals");
        CommandReplies.reply(context, "  /haywiredummy clear  — remove all dummies");
        CommandReplies.reply(context, "  /haywiredummy list  — show the lobby queue");
        CommandReplies.reply(context, "Dummies are test-only: they count toward the minimum, trigger the countdown, "
                + "and get a role — then do nothing in-game and earn no points.");
    }

    private void addDummies(CommandContext context) {
        // Bug 4 fix (live test, 2026-12-10): dummies used to queue
        // mid-match, because nothing here checked the game state —
        // a second lobby started on top of a running match, while
        // the pads correctly refused. Dummies may only be added
        // while the lobby is open (state LOBBY). Anything else gets
        // a clear refusal instead of a silent queue. (The lobby
        // itself is the backstop: LobbyManager refuses joins while
        // closed, so even a caller that forgets this check cannot
        // queue mid-match.) Remove / clear / list are NOT gated:
        // cleaning up and looking must always be possible.
        if (game.getState() != GameState.LOBBY) {
            CommandReplies.reply(context, "Haywire: a match is already running (state " + game.getState()
                    + ") — wait for it to end, then add dummies. The lobby reopens on its own when a match ends.");
            return;
        }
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
        int count = clampCount(context.get(countArg));
        LobbyManager lobby = game.getLobby();
        int added = 0;
        for (int i = 0; i < count; i++) {
            String dummyId = lobby.addDummy(preference);
            if (dummyId == null) {
                break;
            }
            added++;
            // Give the dummy a visible body at its pad, if bodies
            // are enabled (DummyModelAsset in config.json). If the
            // spawner is missing or bodies are off, this is a no-op
            // and the dummy is still queued exactly as before.
            if (dummySpawner != null) {
                dummySpawner.spawnDummy(dummyId, preference);
            }
        }
        if (added == 0) {
            CommandReplies.reply(context, "Haywire: lobby is full — no dummy added.");
            return;
        }
        CommandReplies.reply(context, "Haywire: added " + added + " test dummy "
                + (preference == RolePreference.FARMER ? "farmer(s)" : "animal(s)")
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
        int removed = game.getLobby().clearDummies();
        // Despawn every body too, so no test body is left standing
        // on a pad after the queue is cleared.
        if (dummySpawner != null) {
            dummySpawner.clearAll();
        }
        CommandReplies.reply(context, "Haywire: removed " + removed + " test dummy/dummies.");
    }

    private void listQueue(CommandContext context) {
        LobbyManager lobby = game.getLobby();
        List<LobbyManager.LobbyEntry> entries = lobby.queuedEntries();
        CommandReplies.reply(context, "Haywire lobby: " + entries.size() + " queued, state " + game.getState()
                + (lobby.isCountdownRunning() ? ", countdown " + lobby.countdownSecondsRemaining() + "s" : ", no countdown")
                + (game.isTestMatch() ? ", TEST MATCH in progress" : "") + ".");
        if (entries.isEmpty()) {
            CommandReplies.reply(context, "  (queue is empty)");
            return;
        }
        for (LobbyManager.LobbyEntry entry : entries) {
            CommandReplies.reply(context, "  - " + entry.playerId() + " (" + entry.preference()
                    + (entry.isDummy() ? ", TEST DUMMY" : ", real player") + ")");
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
