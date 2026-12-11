package com.shatterpointstudio.haywire.commands;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.DefaultArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.game.LobbyManager;
import com.shatterpointstudio.haywire.game.RolePreference;

import java.util.List;

// HaywireDummyCommand — the operator-only test command for lobby dummies.
// =========================================================================
// BEGINNER NOTE — what is this file?
// This is a Hytale command: something an operator types in chat or
// in the server console to make the plugin do a test-only job. It is
// the ONLY way test dummies get into the lobby (see LobbyManager).
//
//   /haywiredummy add animal 3     — add 3 dummy animals to the queue
//   /haywiredummy add farmer 1     — add 1 dummy farmer to the queue
//   /haywiredummy remove animal 1  — remove 1 dummy animal
//   /haywiredummy clear            — remove all dummies
//   /haywiredummy list             — show who is queued, dummies marked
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
//   - Replies go back with context.sendMessage(Message.raw(...)).
//     Message.raw() and CommandContext.sendMessage() are both
//     verified in the 0.8.0 JAR.
//   - HaywirePlugin registers this command in setup() with
//     getCommandRegistry().registerCommand(...).
public class HaywireDummyCommand extends CommandBase {

    private final HaywireGame game;

    private final RequiredArg<String> actionArg =
            withRequiredArg("action", "add, remove, clear, or list", ArgTypes.STRING);
    private final DefaultArg<String> roleArg =
            withDefaultArg("role", "animal or farmer (for add / remove)", ArgTypes.STRING, "animal", "animal");
    private final DefaultArg<Integer> countArg =
            withDefaultArg("count", "how many dummies (for add / remove)", ArgTypes.INTEGER, 1, "1");

    public HaywireDummyCommand(HaywireGame game) {
        // The command name is "haywiredummy" and the second string
        // is its description, shown in Hytale's help.
        super("haywiredummy", "Haywire test command: add, remove, clear, or list lobby test dummies (operator only).");
        this.game = game;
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
            context.sendMessage(Message.raw("Haywire: you do not have permission to use /haywiredummy (operator only)."));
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
        context.sendMessage(Message.raw("Haywire test dummies — usage:"));
        context.sendMessage(Message.raw("  /haywiredummy add animal [count]  — add dummy animals"));
        context.sendMessage(Message.raw("  /haywiredummy add farmer [count]  — add dummy farmers"));
        context.sendMessage(Message.raw("  /haywiredummy remove animal [count]  — remove dummy animals"));
        context.sendMessage(Message.raw("  /haywiredummy clear  — remove all dummies"));
        context.sendMessage(Message.raw("  /haywiredummy list  — show the lobby queue"));
        context.sendMessage(Message.raw("Dummies are test-only: they count toward the minimum, trigger the countdown, "
                + "and get a role — then do nothing in-game and earn no points."));
    }

    private void addDummies(CommandContext context) {
        RolePreference preference = parseRole(context.get(roleArg));
        if (preference == null) {
            context.sendMessage(Message.raw("Haywire: role must be 'animal' or 'farmer'."));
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
        }
        if (added == 0) {
            context.sendMessage(Message.raw("Haywire: lobby is full — no dummy added."));
            return;
        }
        context.sendMessage(Message.raw("Haywire: added " + added + " test dummy "
                + (preference == RolePreference.FARMER ? "farmer(s)" : "animal(s)")
                + " to the lobby (" + lobby.queuedCount() + " queued)."));
        if (lobby.isCountdownRunning()) {
            context.sendMessage(Message.raw("Haywire: countdown is running — " + lobby.countdownSecondsRemaining() + " seconds left."));
        }
    }

    private void removeDummies(CommandContext context) {
        RolePreference preference = parseRole(context.get(roleArg));
        if (preference == null) {
            context.sendMessage(Message.raw("Haywire: role must be 'animal' or 'farmer'."));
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
        }
        if (removed == 0) {
            context.sendMessage(Message.raw("Haywire: no dummy " + (preference == RolePreference.FARMER ? "farmer" : "animal") + " to remove."));
            return;
        }
        context.sendMessage(Message.raw("Haywire: removed " + removed + " test dummy "
                + (preference == RolePreference.FARMER ? "farmer(s)" : "animal(s)")
                + " (" + lobby.queuedCount() + " queued)."));
    }

    private void clearDummies(CommandContext context) {
        int removed = game.getLobby().clearDummies();
        context.sendMessage(Message.raw("Haywire: removed " + removed + " test dummy/dummies."));
    }

    private void listQueue(CommandContext context) {
        LobbyManager lobby = game.getLobby();
        List<LobbyManager.LobbyEntry> entries = lobby.queuedEntries();
        context.sendMessage(Message.raw("Haywire lobby: " + entries.size() + " queued, state " + game.getState()
                + (lobby.isCountdownRunning() ? ", countdown " + lobby.countdownSecondsRemaining() + "s" : ", no countdown")
                + (game.isTestMatch() ? ", TEST MATCH in progress" : "") + "."));
        if (entries.isEmpty()) {
            context.sendMessage(Message.raw("  (queue is empty)"));
            return;
        }
        for (LobbyManager.LobbyEntry entry : entries) {
            context.sendMessage(Message.raw("  - " + entry.playerId() + " (" + entry.preference()
                    + (entry.isDummy() ? ", TEST DUMMY" : ", real player") + ")"));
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
