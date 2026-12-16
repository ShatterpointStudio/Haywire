package com.shatterpointstudio.haywire.commands;

import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.shatterpointstudio.haywire.game.HaywireGame;

// HaywireSkipCommand — the operator-only TEST command for skipping time.
// ========================================================================
// BEGINNER NOTE — what is this file?
// This is a Hytale command: something an operator types in chat or
// in the server console to skip the timed stage that is running
// right now:
//
//   /haywireskip   — skip the current stage (no arguments at all)
//
// WHAT it skips depends on where the match is:
//   LOBBY, countdown running  -> the countdown finishes early and
//                                 the match starts (scramble)
//   SCRAMBLE                   -> the farmer is released and the
//                                 match timer starts (PLAYING)
//   PLAYING                    -> the match ends, as if the timer
//                                 had run out
//   LOBBY, no countdown        -> nothing to skip; the command
//                                 says so and does nothing
//
// WHY does this exist? Testing a match end-to-end used to mean
// waiting out the whole thing: a 60-second countdown, a 15-second
// scramble, and a 10-minute timer, every single test. Alayna
// asked for a skip-time option on 2026-12-10 so she can check
// that things work — the return teleport, the lobby reopening,
// the task flow — without waiting 10 minutes for each check. One
// /haywireskip in PLAYING ends the match in seconds.
//
// WHY no arguments? There is nothing to choose: "skip whatever is
// running" is the whole job. No --seconds= argument, no stage
// name — adding one would only add a way to mistype it. (That is
// also why there is no RequiredArg here, unlike /haywiredummy:
// a command with no arguments is fine, exactly like
// /haywirepress, which also takes none.)
//
// OPERATOR-ONLY — HOW:
// Same as HaywireDummyCommand: Hytale gives the command its own
// permission automatically (openToEveryone is false by default),
// and executeSync() checks it again before doing anything.
// Console senders (isPlayer() == false) are always allowed: the
// console is the server operator. A normal player who tries it
// gets "you do not have permission" and nothing is skipped.
//
// IS THIS SAFE IN A REAL MATCH?
// The only guard is operator-only — the same guard as the dummy
// command. An operator who runs it during a real match WILL skip
// that match's stage, so it must only be run while testing. That
// is why the command, its description, every reply and every log
// line all say TEST, and why the game logs every skip: a skipped
// match is never mistaken for a natural one in the log. There is
// no way to skip by accident from a pad or a task station —
// skipping only ever happens when an operator types the command.
//
// HOW THE SKIP WORKS (the game side):
// HaywireGame.skipCurrentStage() does the skipping, and it reuses
// the exact transitions the once-a-second tick would have made on
// its own — finishing the countdown, releasing the farmer, or
// ending the match — so skipping can never put the match in a
// state the tick could not have reached. Skipping the countdown
// also fires the lobby's FINISHED event, so the queued players
// still get their "match starting!" chat message before roles
// are assigned.
//
// COMMANDS ARE OK HERE — and only here:
// The plan says commands are OK during setup / testing, but NEVER
// during the gameplay loop. This command is a test tool. It does
// not play the game, it does not give points, and it cannot be
// used by a player mid-match to change anything.
public class HaywireSkipCommand extends CommandBase {

    private final HaywireGame game;

    public HaywireSkipCommand(HaywireGame game) {
        // The command name is "haywireskip" and the second string
        // is its description, shown in Hytale's help. It says TEST
        // right in the description, so nobody mistakes it for a
        // gameplay command.
        super("haywireskip", "Haywire TEST: skip the current timed stage — countdown, scramble, or match timer (operator only).");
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
            CommandReplies.reply(context, "Haywire: you do not have permission to use /haywireskip (operator only, test only).");
            return;
        }

        // The game does the skipping and says what it skipped.
        // The reply tells the operator exactly which stage moved,
        // so a skip is never silent — and if there was nothing to
        // skip, that is said too, instead of pretending it worked.
        HaywireGame.SkipResult result = game.skipCurrentStage();
        switch (result) {
            case SKIPPED_COUNTDOWN -> CommandReplies.reply(context,
                    "Haywire: skipped the lobby countdown (TEST) — the match is starting now.");
            case SKIPPED_SCRAMBLE -> CommandReplies.reply(context,
                    "Haywire: skipped the scramble (TEST) — the farmer is released, the match timer is running.");
            case SKIPPED_TIMER -> CommandReplies.reply(context,
                    "Haywire: skipped the match timer (TEST) — end screen recap is showing. F skips it after a few seconds, or /haywireskip again to return everyone.");
            case SKIPPED_END_SCREEN -> CommandReplies.reply(context,
                    "Haywire: skipped the end screen (TEST) — everyone returns to the lobby.");
            case NOTHING_TO_SKIP -> CommandReplies.reply(context,
                    "Haywire: nothing to skip right now (state " + game.getState()
                            + (game.getLobby().isCountdownRunning()
                                    ? ", countdown " + game.getLobby().countdownSecondsRemaining() + "s"
                                    : ", no countdown running")
                            + "). Queue enough players to start a countdown, or start a match first.");
        }
    }
}
