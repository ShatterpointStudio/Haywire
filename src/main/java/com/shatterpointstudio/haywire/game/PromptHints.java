package com.shatterpointstudio.haywire.game;

import java.util.Locale;
import java.util.Set;

// PromptHints — which vanilla prompt text a player should see.
// ============================================================
// BEGINNER NOTE — what is this file?
// The sign/gate hover prompt is drawn by the CLIENT from the
// block type's InteractionHint (a translation key), anchored
// to the crosshair in the middle of the screen — exactly like
// a vanilla gate (Alayna, 2026-12-12: our old server head-ray
// HUD prompt felt anchored to the chicken instead). The server
// cannot detect hover, but it CAN send each player their own
// copy of the sign/gate block type with a different hint key
// (UpdateBlockTypes, the EntitysRealm RoleBlockHints pattern),
// so the text can still say the station name and hits.
//
// Hint text is a translation KEY, not free text, so every
// combination we can show is pre-generated in
// Server/Languages/en-US/server.lang (keys there get the
// "server." prefix from the file name). This class only picks
// the key; WorldBridge sends the packet when it changes.
//
// Flavour names are the fixed TaskManager.DEFAULT_NAMES list.
// A custom --name= station, or a hits-to-complete config other
// than the default 3, falls back to generic text (still
// crosshair-anchored, just without the name/hits detail).
public final class PromptHints {

    // No prompt at all (zero-width space in the lang file).
    public static final String NONE = "server.haywire.hint.none";
    // Base asset hints: what anyone sees outside a match, and
    // what match-end restore puts back.
    public static final String SIGN_BASE = "server.haywire.hint.task.generic.start.0";
    public static final String GATE_BASE = "server.haywire.hint.gate.lobby";

    // Gate states (see server.lang for the words).
    public static final String GATE_LOBBY = GATE_BASE;
    public static final String GATE_FARMER = "server.haywire.hint.gate.farmer";
    public static final String GATE_NOBODY_PENNED = "server.haywire.hint.gate.nobody";
    public static final String GATE_RESCUE = "server.haywire.hint.gate.rescue";

    // The flavour slugs, matching TaskManager.DEFAULT_NAMES.
    private static final Set<String> FLAVOUR_SLUGS = Set.of(
            "rusty_barn_latch", "chew_through_hay_rope",
            "pry_loose_floorboard", "crank_feed_winch",
            "topple_feed_cart", "peck_coop_padlock",
            "scratch_under_fence");

    // Station prompt states. START/WORKING/REGRESS carry the
    // hit count; the rest are one text per station.
    public enum StationState {
        START, WORKING, FULL, COMPLETED, LOCKED,
        REGRESS, BUSY, IDLE
    }

    private PromptHints() {
    }

    // "pry loose floorboard" -> "pry_loose_floorboard", or null
    // when the name is not a known flavour (custom/numeric).
    public static String flavourSlug(String stationName) {
        if (stationName == null) {
            return null;
        }
        String slug = stationName.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        return FLAVOUR_SLUGS.contains(slug) ? slug : null;
    }

    // The hint key for one station in one state. Numeric saved
    // names ("1".."6") get "task station N" text; custom names
    // get generic text. Hits text only exists for the default
    // 3-hits-to-complete — other configs get the no-hits
    // generic variant of the state where one exists, else the
    // plain generic start text.
    public static String stationKey(String stationName, int stationIndex,
                                    StationState state, int hits, int hitsNeeded) {
        String who = flavourSlug(stationName);
        if (who == null) {
            String name = stationName == null ? "" : stationName.trim();
            boolean numeric = !name.isEmpty()
                    && name.chars().allMatch(Character::isDigit);
            who = numeric && stationIndex >= 1 && stationIndex <= 6
                    ? "station" + stationIndex : "generic";
        }
        String stateName = state.name().toLowerCase(Locale.ROOT);
        boolean carriesHits = state == StationState.START
                || state == StationState.WORKING
                || state == StationState.REGRESS;
        if (carriesHits) {
            if (hitsNeeded == 3 && hits >= 0 && hits <= 3) {
                return "server.haywire.hint.task." + who + "." + stateName + "." + hits;
            }
            // Non-default hits config: generic text, no numbers.
            return "server.haywire.hint.task.generic." + stateName + ".plain";
        }
        return "server.haywire.hint.task." + who + "." + stateName;
    }

    // Gate rescue text with the penned count (1..8 animals).
    public static String gateRescueKey(int pennedCount) {
        if (pennedCount >= 1 && pennedCount <= 8) {
            return GATE_RESCUE + "." + pennedCount;
        }
        return GATE_RESCUE;
    }
}
