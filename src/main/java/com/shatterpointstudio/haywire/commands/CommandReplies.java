package com.shatterpointstudio.haywire.commands;

import com.hypixel.hytale.server.core.Message;
import com.shatterpointstudio.haywire.chat.HaywireChat;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;

// CommandReplies — one place that answers a command sender.
// ==========================================================
// BEGINNER NOTE — what is this file?
// Every Haywire command answers the person who ran it ("added 3
// dummies", "you do not have permission", ...). Those answers are
// called "replies". This class is the only place replies are sent,
// so if the reply path ever needs to change again, there is one
// place to change it instead of one per command.
//
// THE BUG THIS FIXES (found in Alayna's live test, 2026-12-10):
// The commands used context.sendMessage(Message.raw(...)) — the
// path every Hytale guide shows, and the path the 0.8.0 JAR
// confirms exists (CommandContext.sendMessage just passes the
// message to the sender). But in the live test, nothing appeared
// in chat or on screen: the replies vanished. The console log only
// showed the plugin's own logger lines, never a command reply.
// The cause could not be reproduced in this workspace (there is no
// live server here to test against), so the exact reason is still
// unknown — see the note at the bottom.
//
// THE FIX — send to the player directly:
// When the sender is a player, look them up with
// Universe.get().getPlayer(senderUuid) and send the message
// straight to them with PlayerRef.sendMessage(Message). That path
// is verified in the 0.8.0 JAR: PlayerRef.sendMessage writes a
// ServerMessage packet with ChatType.Chat — the packet the client
// shows in chat. When the sender is the console (not a player),
// there is no PlayerRef, so the context path is used instead —
// console replies go through ConsoleSender to the terminal, where
// they were already visible.
// Only ONE path is used per reply, never both: if the direct path
// worked, sending the same line again through the context would
// show it twice in chat. If the player cannot be found (they
// logged out between running the command and the reply), the
// context path is tried as a fallback.
// If replies now show up TWICE in chat, that means the context
// path works after all and both paths are firing — tell Glorp and
// the direct send will be removed. If replies still show nothing,
// neither path works on the live server and a different approach
// is needed — that is a live-server question, not a code guess.
public final class CommandReplies {

    private CommandReplies() {
        // No instances — this class is just one static helper.
    }

    // How to write a DIFFERENT Haywire command in a reply, matching
    // the form the sender just used. Every command now exists in
    // two forms: the old top-level one (/haywirepen, which points
    // at /haywireinstance) and the subcommand under /haywire
    // (/haywire pen, which points at /haywire instance). Given the
    // current command's display prefix and the other command's
    // area ("instance", "dummy", ...), this returns the matching
    // form, so a usage line never mixes the two spellings.
    public static String siblingPrefix(String displayPrefix, String area) {
        return displayPrefix.startsWith("/haywire ")
                ? "/haywire " + area
                : "/haywire" + area;
    }

    // Send one reply line to whoever ran the command.
    public static void reply(CommandContext context, String text) {
        if (context.isPlayer()) {
            try {
                Universe universe = Universe.get();
                if (universe != null) {
                    // The sender's UUID: CommandContext itself has
                    // no getUuid() — it lives on the sender
                    // (CommandSender.getUuid(), verified in 0.8.0).
                    PlayerRef playerRef = universe.getPlayer(context.sender().getUuid());
                    if (playerRef != null) {
                        playerRef.sendMessage(HaywireChat.message(text));
                        return;
                    }
                }
            } catch (RuntimeException ignored) {
                // The direct path failed — fall through to the
                // context path below instead of losing the reply.
            }
        }
        context.sendMessage(Message.raw(text));
    }
}
