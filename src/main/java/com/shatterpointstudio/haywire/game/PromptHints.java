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
// copy of a block type with a different hint key
// (UpdateBlockTypes, the EntitysRealm RoleBlockHints pattern).
//
// APPROACH + HOVER SPLIT (Alayna's idea, 2026-12-12):
//   - Approaching a station/gate shows a styled custom HUD
//     message ("Right-click the crank feed winch to start") —
//     proximity is fine for a hint. See WorldBridge.
//   - Hovering the hitbox shows the VANILLA prompt with just
//     the station name ("Crank feed winch"), crosshair-exact.
//   - Each station slot has its OWN sign block type
//     (Haywire_TaskSign1..6), so a sign's prompt identity can
//     never flip to a neighbouring station while rotating
//     around an inactive sign (the bug that prompted this).
//   - Inactive and completed stations show NO prompt at all
//     (hint.none), matching EntitysRealm's damaged-generator
//     behaviour and Alayna's preference.
//   - F actions use [{key}] in the lang text: the client
//     fills in the player's real interact key and draws the
//     big blue keycap, exactly like vanilla "Press [F] to
//     open" and EntitysRealm's "REPAIR [{key}]". Right-click
//     has no placeholder, so it stays words in the approach
//     HUD.
//
// Hint text is a translation KEY, not free text, so the name
// keys are pre-generated in Server/Languages/en-US/server.lang
// (keys there get the "server." prefix from the file name).
// This class only picks keys; VanillaHints sends packets.
public final class PromptHints {

    // No prompt at all (zero-width space in the lang file).
    public static final String NONE = "server.haywire.hint.none";
    // Base asset hints: what anyone sees outside a match, and
    // what match-end restore puts back. Signs show nothing in
    // the lobby (setup is operator work, not a prompt), the
    // gate shows the vanilla-style keycap line.
    public static final String SIGN_BASE = NONE;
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

    // The hover key for one ACTIVE station: just its name,
    // title-cased in the lang file ("Crank feed winch").
    // Numeric saved names ("1".."6") get "Task station N";
    // custom --name= stations get a generic name line (the
    // approach HUD still says their real name, because HUD
    // text is free text — only the vanilla prompt is keys).
    public static String stationNameKey(String stationName, int stationIndex) {
        String who = flavourSlug(stationName);
        if (who == null) {
            String name = stationName == null ? "" : stationName.trim();
            boolean numeric = !name.isEmpty()
                    && name.chars().allMatch(Character::isDigit);
            who = numeric && stationIndex >= 1 && stationIndex <= 6
                    ? "station" + stationIndex : "generic";
        }
        return "server.haywire.hint.task." + who + ".name";
    }

    // Gate rescue text: "Hold [{key}] to rescue" — no penned
    // count (Alayna, 2026-12-12). The client draws the blue
    // keycap for [{key}].
    public static final String EXIT_LOBBY = "server.haywire.hint.exit.lobby";
    public static final String EXIT_NOT_READY = "server.haywire.hint.exit.notready";
    public static final String EXIT_READY = "server.haywire.hint.exit.ready";
    public static final String EXIT_BLOCKED = "server.haywire.hint.exit.blocked";
    public static final String EXIT_OPEN = "server.haywire.hint.exit.open";
    public static final String EXIT_FARMER = "server.haywire.hint.exit.farmer";
    public static final String EXIT_ESCAPED = "server.haywire.hint.exit.escaped";
    public static String gateRescueKey() {
        return GATE_RESCUE;
    }

    // Per-animal pen gate keys (server.lang:
    // haywire.hint.gate.<animal>.lobby/farmer/nobody/rescue/
    // wrongpen) — hovering a pen names its animal, and a
    // farmer carrying another animal sees "Wrong pen".
    public static String gateLobbyKey(String typeId) {
        return "server.haywire.hint.gate." + typeId + ".lobby";
    }
    public static String gateFarmerKey(String typeId) {
        return "server.haywire.hint.gate." + typeId + ".farmer";
    }
    public static String gateNobodyKey(String typeId) {
        return "server.haywire.hint.gate." + typeId + ".nobody";
    }
    public static String gateRescueKey(String typeId) {
        return "server.haywire.hint.gate." + typeId + ".rescue";
    }
    public static String gateWrongPenKey(String typeId) {
        return "server.haywire.hint.gate." + typeId + ".wrongpen";
    }
}
