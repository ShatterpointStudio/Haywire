package com.shatterpointstudio.haywire.chat;

import com.hypixel.hytale.server.core.Message;

import java.util.Locale;

// HaywireChat — the one place Haywire chat gets its colours.
// ===========================================================
// Alayna's scheme (2026-12-26): gold "Haywire:" prefix, green
// for good news, red for warnings, plain body otherwise.
// Every player-facing chat line goes through here (command
// replies, pad/match chat, setup placement, instance spike);
// console logging is untouched and stays plain/cyan as before.
//
// HOW IT WORKS: Message.raw(text).color(hex) colours a segment
// and .insert(child) appends a differently-coloured segment
// (verified in the 0.8.3 JAR). So a line is built as a gold
// bold prefix segment with the body inserted after it.
//
// TONE: callers pass plain text, as they always have. The tone
// is picked from the wording — warning markers win over good
// markers, so "the farm copy is not ready" is red even though
// it contains "ready". Anything unmarked stays plain, which
// keeps usage/help blocks readable. Indented continuation
// lines (usage details) get no prefix and no colour.
public final class HaywireChat {

    public enum Tone { NEUTRAL, GOOD, WARNING }

    // Farm palette: harvest gold, grass green, barn red.
    static final String GOLD = "#f2c14e";
    static final String GREEN = "#7ec850";
    static final String RED = "#e5533d";

    private static final String[] WARNING_MARKERS = {
            "cannot", "can't", "could not", "not set", "not ready",
            "not teleported", "not found", "refused", "failed",
            "blocked", "wrong", "unknown", "missing", "permission",
            "must be", "needs to", "operator needs", "is full",
            "already", "nothing to", "no dummy", "no match",
            "left the queue", "cancelled", "locked until",
            "get closer", "too far", "too many", "penned!",
            "grabbed", "caught you", "still in there",
    };

    private static final String[] GOOD_MARKERS = {
            "picked", "escaped", "welcome", "joined the queue",
            "switched to", "saved", "added", "removed", "opened",
            "ready", "rescued", "freed", "complete", "finished",
            "starting", "started", "released", "placed",
            "registered", "cleared", "you are the", "you are a ",
            "spot set", "set at", "set to", "wins", "won",
            "damage meter is full", "press now",
    };

    private HaywireChat() {
        // No instances — static helper only.
    }

    // Pick a tone from the message wording. Pure text in, tone
    // out, so the harness can test it without a server.
    public static Tone classify(String text) {
        if (text == null) {
            return Tone.NEUTRAL;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String marker : WARNING_MARKERS) {
            if (lower.contains(marker)) {
                return Tone.WARNING;
            }
        }
        for (String marker : GOOD_MARKERS) {
            if (lower.contains(marker)) {
                return Tone.GOOD;
            }
        }
        return Tone.NEUTRAL;
    }

    // Build the coloured chat Message for one line of text.
    public static Message message(String text) {
        if (text == null || text.isEmpty()) {
            return Message.raw(text == null ? "" : text);
        }
        // Indented continuation lines (usage details) stay plain.
        if (Character.isWhitespace(text.charAt(0))) {
            return Message.raw(text);
        }
        Tone tone = classify(text);
        String bodyColor = tone == Tone.GOOD ? GREEN
                : tone == Tone.WARNING ? RED : null;

        // Gold prefix: "Haywire:" when present, else the leading
        // "Haywire" word ("Haywire lobby: ..."), else no prefix
        // is invented — the whole line is the body.
        int prefixEnd = 0;
        if (text.startsWith("Haywire:")) {
            prefixEnd = "Haywire:".length();
        } else if (text.startsWith("Haywire ")) {
            prefixEnd = "Haywire".length();
        }
        if (prefixEnd == 0) {
            Message body = Message.raw(text);
            return bodyColor == null ? body : body.color(bodyColor);
        }
        Message body = Message.raw(text.substring(prefixEnd));
        if (bodyColor != null) {
            body = body.color(bodyColor);
        }
        return Message.raw(text.substring(0, prefixEnd))
                .color(GOLD).bold(true).insert(body);
    }
}
