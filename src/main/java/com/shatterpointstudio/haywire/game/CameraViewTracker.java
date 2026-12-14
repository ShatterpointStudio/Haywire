package com.shatterpointstudio.haywire.game;

import java.util.HashMap;
import java.util.Map;

// CameraViewTracker — pure logic for "which view is this
// player probably in", learned from their V presses.
// ===========================================================
// BEGINNER NOTE: the server cannot read a client's camera
// view — no packet carries it (verified in the 0.8.1 JAR,
// 2026-12-14). But Haywire can DECLARE an input action bound
// to V (Haywire_CameraWatch) and hear every press, the same
// way it hears F for skill-checks. If the action fires
// alongside the vanilla toggle (to be proven live), counting
// presses tells us the view — once we know where it started.
//
// States per player:
//   UNKNOWN          never calibrated, no V heard yet.
//   UNKNOWN_PARITY   V heard, but the starting view was never
//                    known, so we know it flipped, not to what.
//   FIRST / THIRD    calibrated (operator command for the
//                    spike; later maybe a known reset point),
//                    then flipped by each unlocked V press.
//
// Rules:
//   - V while Haywire has the camera LOCKED does not flip:
//     vanilla ignores the toggle then, so counting it would
//     corrupt parity. It is still counted/logged separately.
//   - Calibrating sets a known view and clears parity doubt.
//   - Forgetting (disconnect) returns to UNKNOWN: a rejoining
//     client's view is its own spawn preference, unknowable.
public final class CameraViewTracker {

    public enum View {
        UNKNOWN("unknown (never calibrated, no V heard)"),
        UNKNOWN_PARITY("unknown parity (V heard, starting view never known)"),
        FIRST("first person"),
        THIRD("third person");

        private final String description;

        View(String description) {
            this.description = description;
        }

        public String description() {
            return description;
        }

        public boolean isKnown() {
            return this == FIRST || this == THIRD;
        }
    }

    private static final class Entry {
        View view = View.UNKNOWN;
        int vPresses;
        int lockedVPresses;
        long lastVMillis = -1;
    }

    private final Map<String, Entry> entries = new HashMap<>();

    private Entry entry(String playerId) {
        return entries.computeIfAbsent(playerId, id -> new Entry());
    }

    // One V press. Returns the tracked view AFTER the press.
    // Locked presses are recorded but never flip parity.
    public synchronized View onVPressed(String playerId, boolean lockedByHaywire,
                                        long nowMillis) {
        if (playerId == null || playerId.isBlank()) {
            return View.UNKNOWN;
        }
        Entry entry = entry(playerId);
        entry.lastVMillis = nowMillis;
        if (lockedByHaywire) {
            entry.lockedVPresses++;
            return entry.view;
        }
        entry.vPresses++;
        entry.view = switch (entry.view) {
            case FIRST -> View.THIRD;
            case THIRD -> View.FIRST;
            case UNKNOWN, UNKNOWN_PARITY -> View.UNKNOWN_PARITY;
        };
        return entry.view;
    }

    // Operator calibration: "I am looking at my screen and I
    // am in THIS view right now." The only way parity becomes
    // knowledge instead of a coin flip.
    public synchronized void calibrate(String playerId, boolean thirdPerson) {
        if (playerId == null || playerId.isBlank()) {
            return;
        }
        entry(playerId).view = thirdPerson ? View.THIRD : View.FIRST;
    }

    public synchronized View view(String playerId) {
        Entry entry = playerId == null ? null : entries.get(playerId);
        return entry == null ? View.UNKNOWN : entry.view;
    }

    public synchronized int vPresses(String playerId) {
        Entry entry = playerId == null ? null : entries.get(playerId);
        return entry == null ? 0 : entry.vPresses;
    }

    public synchronized int lockedVPresses(String playerId) {
        Entry entry = playerId == null ? null : entries.get(playerId);
        return entry == null ? 0 : entry.lockedVPresses;
    }

    public synchronized long lastVMillis(String playerId) {
        Entry entry = playerId == null ? null : entries.get(playerId);
        return entry == null ? -1 : entry.lastVMillis;
    }

    // Disconnect/reconnect: the returning client's view is
    // unknowable again, so forget everything.
    public synchronized void forget(String playerId) {
        if (playerId != null) {
            entries.remove(playerId);
        }
    }

    // One chat/log line describing what we think and why.
    public synchronized String describe(String playerId, boolean lockedByHaywire,
                                        long nowMillis) {
        Entry entry = playerId == null ? null : entries.get(playerId);
        if (entry == null) {
            return "tracked view: unknown (no V heard, never calibrated); "
                    + "camera locked by Haywire: " + (lockedByHaywire ? "yes" : "no");
        }
        String last = entry.lastVMillis < 0 ? "never"
                : Math.max(0, (nowMillis - entry.lastVMillis) / 1000) + "s ago";
        return "tracked view: " + entry.view.description()
                + "; V presses heard: " + entry.vPresses
                + " (" + entry.lockedVPresses + " while locked, not counted)"
                + "; last V: " + last
                + "; camera locked by Haywire: " + (lockedByHaywire ? "yes" : "no");
    }
}
