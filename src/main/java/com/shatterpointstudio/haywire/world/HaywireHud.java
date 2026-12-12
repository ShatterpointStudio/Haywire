package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import javax.annotation.Nonnull;
import java.util.Objects;

// HaywireHud — Haywire's on-screen HUD for one player.
// =====================================================
// BEGINNER NOTE — what is this file?
// This is the on-screen part of Haywire: the damage meter at the
// top of the screen and the "PRESS NOW!" skill-check prompt in the
// middle. It is built on Hytale's CustomUIHud system — the same
// system the EntitysRealm reference plugin uses for its trial HUD
// (TrialHud), and the same one Hytale's own SpectatingHud uses.
//
// HOW IT WORKS (verified against the real 0.8.0 JAR):
//   - A CustomUIHud is created for one player with a key
//     ("Haywire_Trial") and added with
//     player.getHudManager().addCustomHud(playerRef, hud), then
//     removed with removeCustomHud(playerRef, KEY). WorldBridge
//     does the adding (at scramble start) and removing (at match
//     end); this class only knows what to show.
//   - build() runs once when the HUD is shown: it appends the
//     layout files (Common/UI/Custom/Haywire/*.ui, shipped in
//     this plugin's asset pack) into the full-screen root.
//   - After that, each method below builds a SMALL update — only
//     the values that changed — and sends it with
//     update(false, commands). The "false" means "this is an
//     incremental update, not the first build" (true is only used
//     by show() itself). Sending only changes keeps the network
//     quiet: the meter only sends when its number changes, and
//     the prompt only sends when it appears, changes, or hides.
//   - Element ids (#HaywireDamageLabel, #HaywirePressGroup, ...)
//     must match the .ui files exactly. If a .ui file is edited,
//     keep the ids. Every Label in the .ui files MUST also have
//     an Anchor, and label Text MUST be set with the plain
//     String overload — never Message.raw. Both rules come from
//     a real client crash on 2026-12-10/11: "Failed to apply
//     CustomUI HUD commands" at the first damage update, fixed
//     by copying the EntitysRealm reference plugin's pattern
//     (anchored labels, String Text). See showDamage.
//
// WHAT IT DOES NOT DO (honest limits):
//   - There is no fill BAR yet, only the meter number ("Damage
//     2/3") and the prompt text. A ProgressBar element exists in
//     the UI system and EntitysRealm uses one, but its fill is a
//     PNG texture, and Haywire ships no PNG assets yet (the
//     snapshot push only carries text files, and a fill texture
//     would have to be verified live anyway). The labels carry
//     the same information, so the bar is a later step, not a
//     blocker.
//   - It does NOT show the player's real key binding. Hytale's
//     HotkeyLabel draws nothing in a server HUD (tested by the
//     EntitysRealm author, 2026-11-02) — only the client's own
//     UIs fill it in. The prompt says "PRESS NOW!" and the chat
//     message next to it says which key (F by default, rebindable
//     in Settings -> Controls as "Haywire Press").
//
// THREADING:
// Every method here only builds commands and sends a packet to
// one player — it never touches the world. WorldBridge still
// calls these from the player's world thread (see withHud),
// because the HUD object itself is created and removed there
// and the calls should stay in the same place.
public final class HaywireHud extends CustomUIHud {

    // The HUD's key in the player's HUD manager. WorldBridge
    // removes it by this key when the match ends.
    static final String KEY = "Haywire_Trial";

    // The layout files, relative to Common/UI/Custom/. The
    // container first, then each element appended into the root.
    private static final String CONTAINER = "Haywire/HaywireHud.ui";
    private static final String ROOT = "#HaywireRoot";
    private static final String[] ELEMENTS = {
            "Haywire/HaywireDamage.ui",
            "Haywire/HaywirePress.ui"
    };

    // What the HUD last showed, so only changes are sent (the
    // EntitysRealm TrialHud does the same). -1 / null means
    // "nothing shown yet".
    private String damageShown;
    private boolean promptShown;
    private String promptDetailShown;

    // Creates one player's HUD. WorldBridge adds it with
    // HudManager.addCustomHud — this constructor alone does not
    // show anything.
    HaywireHud(PlayerRef player) {
        super(player, KEY);
    }

    // First build: append the container, then each element into
    // it. Runs once, inside show().
    @Override
    protected void build(@Nonnull UICommandBuilder commands) {
        commands.append(CONTAINER);
        for (String element : ELEMENTS) {
            commands.append(ROOT, element);
        }
    }

    // Show the damage meter number: "Damage 0/3", "Damage 2/3",
    // and so on. Called at match start (0/needed) and every time
    // a station is completed. Both teams get the same number.
    // CRASH FIX (2026-12-10/11): the Text is set with the plain
    // String overload, NOT Message.raw. The first version used
    // Message.raw, and the client disconnected with "Failed to
    // apply CustomUI HUD commands" the moment this first update
    // ran (at the farmer's release). The EntitysRealm reference
    // plugin sets every dynamic label Text with a plain String
    // (e.g. #ERGensLeft.Text = String.valueOf(gensLeft),
    // #Name.Text = row.name()) and only ever uses Message for
    // translation keys — never Message.raw. The .ui Label also
    // gained an Anchor in the same fix (see HaywireDamage.ui).
    void showDamage(int completed, int needed) {
        String text = "Damage " + completed + "/" + needed;
        if (Objects.equals(text, damageShown)) {
            return;
        }
        damageShown = text;
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireDamageLabel.Text", text);
        update(false, commands);
    }

    // Show the skill-check prompt: "PRESS NOW!" plus which
    // station and how many good hits it has. Called when a window
    // opens at a station the player is working on. The window is
    // only 2 seconds, so this must go out fast — it is sent the
    // moment the window opens (see WorldBridge.sendWindowPrompt).
    void showPressPrompt(String stationName, int hits, int hitsNeeded) {
        showPrompt("PRESS NOW!", stationName + " — " + hits + "/" + hitsNeeded + " hits");
    }

    // Show an interact prompt in the same element: "BREAK IT
    // [F]" at a task sign, "HOLD TO RESCUE [F]" at the pen
    // gate (Alayna, 2026-12-11: the farmer saw the block hover
    // prompt but the chickens did not — a morphed chicken in
    // locked third person cannot reliably aim its crosshair
    // ray at a thin sign/gate hitbox, so animals get this
    // proximity prompt on the HUD instead, driven by the
    // station/pen polls in WorldBridge). Only sends on change.
    void showPrompt(String title, String detail) {
        String shown = title + "|" + detail;
        UICommandBuilder commands = new UICommandBuilder();
        boolean changed = false;
        if (!promptShown) {
            promptShown = true;
            commands.set("#HaywirePressGroup.Visible", true);
            changed = true;
        }
        if (!Objects.equals(shown, promptDetailShown)) {
            promptDetailShown = shown;
            // Same crash fix as showDamage (see there): plain
            // Strings for label Text, never Message.raw.
            commands.set("#HaywirePressLabel.Text", title);
            commands.set("#HaywirePressDetail.Text", detail);
            changed = true;
        }
        if (changed) {
            update(false, commands);
        }
    }

    // Hide the skill-check prompt. Called when the window closes
    // (pressed or not) or the player walks away from the station.
    // A hidden prompt sends nothing twice.
    void hidePressPrompt() {
        if (!promptShown) {
            return;
        }
        promptShown = false;
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywirePressGroup.Visible", false);
        update(false, commands);
    }
}
