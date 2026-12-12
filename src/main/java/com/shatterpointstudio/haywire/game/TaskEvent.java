package com.shatterpointstudio.haywire.game;


// TaskEvent — one thing that happened in the task system, for the world side to show.
// ===================================================================================
// BEGINNER NOTE — what is this file?
// TaskManager (the pure-logic class) knows the RULES of tasks —
// when a skill-check window opens, when a station is finished,
// when the damage meter is full — but it cannot touch the Hytale
// world, so it cannot send a chat message itself. Instead, when
// something happens, it hands back one of these events, and the
// world side (WorldBridge) turns each event into chat messages
// and log lines for the right players.
//
// WHY a record? A record is Java's way of saying "this is just a
// small bundle of values, nothing more". Kind says WHAT happened;
// stationIndex / stationName say WHERE; playerId says WHO (the
// animal who pressed, or "" when nobody in particular did it);
// completed / needed are the damage-meter numbers AFTER this event
// happened, so a message can say "damage meter: 2/3" without
// asking anyone else; hits is how many good hits the station has
// now (for "good hit 2/3" messages).
//
// The kinds:
//   WINDOW_OPENED    — a station's skill-check window just opened
//                      for the animals working on it. WorldBridge
//                      tells those animals "PRESS NOW!".
//   WINDOW_CLOSED    — a station's skill-check window just closed
//                      WITHOUT being pressed (its time ran out).
//                      WorldBridge hides the on-screen prompt for
//                      the animals working it. (A pressed window
//                      closes through the press result instead, so
//                      it never sends this event.)
//   STATION_COMPLETED — a station reached its good hits and is
//                      finished. WorldBridge tells the whole match.
//   METER_FULL       — the completed count reached the number
//                      needed, so the damage meter is full. The
//                      gates are NOT built yet (next piece) — this
//                      event only means the meter condition is met.
//   FARMER_ALERT     — an animal MISSED a skill-check, made noise,
//                      and the farmer should be told where.
//   METER_STARTED    — PLAYING just started: the meter is at 0 and
//                      the stations are live. WorldBridge tells the
//                      whole match the starting numbers.
public record TaskEvent(Kind kind, int stationIndex, String stationName,
                        String playerId, int completed, int needed, int hits) {

    public enum Kind {
        WINDOW_OPENED,
        WINDOW_CLOSED,
        STATION_COMPLETED,
        METER_FULL,
        FARMER_ALERT,
        METER_STARTED
    }

    // Short helpers, so callers do not have to fill in every field
    // by hand for the simple events. An event with no station uses
    // index -1 and an empty name; an event with no player uses "".
    public static TaskEvent windowOpened(int stationIndex, String stationName,
                                         int completed, int needed) {
        return new TaskEvent(Kind.WINDOW_OPENED, stationIndex, stationName, "", completed, needed, 0);
    }

    public static TaskEvent windowClosed(int stationIndex, String stationName,
                                         int completed, int needed) {
        return new TaskEvent(Kind.WINDOW_CLOSED, stationIndex, stationName, "", completed, needed, 0);
    }

    // Per-worker windows (DbD-style stations, 2026-12-11): each
    // animal working a station gets their OWN skill-check
    // windows, so the event names the one animal it is for.
    // hits is the station's shared progress right now.
    public static TaskEvent windowOpened(int stationIndex, String stationName,
                                         String playerId, int completed, int needed, int hits) {
        return new TaskEvent(Kind.WINDOW_OPENED, stationIndex, stationName, playerId, completed, needed, hits);
    }

    public static TaskEvent windowClosed(int stationIndex, String stationName,
                                         String playerId, int completed, int needed, int hits) {
        return new TaskEvent(Kind.WINDOW_CLOSED, stationIndex, stationName, playerId, completed, needed, hits);
    }

    public static TaskEvent stationCompleted(int stationIndex, String stationName,
                                             String playerId, int completed, int needed, int hits) {
        return new TaskEvent(Kind.STATION_COMPLETED, stationIndex, stationName, playerId, completed, needed, hits);
    }

    public static TaskEvent meterFull(int completed, int needed) {
        return new TaskEvent(Kind.METER_FULL, -1, "", "", completed, needed, 0);
    }

    public static TaskEvent farmerAlert(int stationIndex, String stationName,
                                        String playerId, int completed, int needed) {
        return new TaskEvent(Kind.FARMER_ALERT, stationIndex, stationName, playerId, completed, needed, 0);
    }

    public static TaskEvent meterStarted(int needed) {
        return new TaskEvent(Kind.METER_STARTED, -1, "", "", 0, needed, 0);
    }

    // The whole-match events (meter started / meter full) carry the
    // meter numbers but no station, so WorldBridge can tell them
    // apart from station events at a glance.
    public boolean isMatchEvent() {
        return kind == Kind.METER_STARTED || kind == Kind.METER_FULL;
    }
}
