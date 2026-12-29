package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.protocol.packets.interface_.HudComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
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
//   - The task progress bar uses the vanilla Common progress
//     textures. A Haywire-owned fill PNG is a later step: the
//     snapshot push carries text files only, so no PNG can be
//     shipped that way yet. Structure/values are ours.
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
    // INDEPENDENT groups (damage / PRESS NOW / grab aim /
    // approach hint / task bar / countdown), like the EntitysRealm
    // TrialHud's separate element groups: updating or hiding
    // one can never hide another. The old build shared one
    // group between the proximity prompt and PRESS NOW, so
    // the once-a-second prompt poll hid PRESS NOW almost as
    // soon as it showed (Alayna, 2026-12-11: PRESS NOW only
    // in chat, all on-screen text disappears).
    private static final String[] ELEMENTS = {
            "Haywire/HaywireDamage.ui",
            "Haywire/HaywirePress.ui",
            "Haywire/HaywireAim.ui",
            "Haywire/HaywireApproach.ui",
            "Haywire/HaywireTaskBar.ui",
            "Haywire/HaywireRescueBar.ui",
            "Haywire/HaywireEndScreen.ui",
            "Haywire/HaywireCountdown.ui",
            "Haywire/HaywireAbilities.ui",
            "Haywire/HaywireEggSplat.ui"
    };

    // What the HUD last showed, so only changes are sent (the
    // EntitysRealm TrialHud does the same). -1 / null means
    // "nothing shown yet".
    private String damageShown;
    private boolean pressShown;
    private String pressDetailShown;
    private boolean aimShown;
    private String aimTextShown;
    private boolean approachShown;
    private String approachTextShown;
    private boolean taskShown;
    private String taskLabelShown;
    private float taskValueShown = -1.0f;
    private boolean rescueShown;
    private String rescueLabelShown;
    private float rescueValueShown = -1.0f;
    private float damageValueShown = -1.0f;
    private boolean countdownShown;
    private String countdownTextShown;
    private boolean abilitiesShown;
    private String abilitiesTextShown;
    // Last shown bucket per predefined-layer group, so an
    // animation update only sends the two layers that
    // changed instead of all ~313. Sending every layer
    // at 40Hz made the client apply hundreds of commands
    // per frame and the animation lagged behind vanilla
    // speed (Alayna, 2026-12-28).
    private final java.util.Map<String, Integer> layerBuckets =
            new java.util.HashMap<>();
    // Last sent value per ability-overlay field, so an
    // animation frame only sends fields that actually
    // changed (~6 commands) instead of re-sending all
    // ~34 static fields every tick. Smaller packets =
    // less client apply work per frame = smoother
    // (Alayna, 2026-12-28). Cleared on hide so the next
    // show re-asserts everything.
    private final java.util.Map<String, Object> abilityFields =
            new java.util.HashMap<>();
    private boolean inputBindingsHidden;
    private final PlayerRef playerRef;
    private boolean eggSplatShown;

    // Creates one player's HUD. WorldBridge adds it with
    // HudManager.addCustomHud — this constructor alone does not
    // show anything.
    HaywireHud(PlayerRef player) {
        super(player, KEY);
        this.playerRef = player;
    }

    // Hide / restore the vanilla Inventory + Map key hints
    // (HudComponent.InputBindings) while the ability overlay
    // is up, like holding a battle axe does (Alayna,
    // 2026-12-27). Verified in the 0.8.3 JAR: HudManager has
    // hideHudComponents/showHudComponents(PlayerRef,
    // HudComponent...) and InputBindings is a HudComponent.
    // Runs on the player's world thread via withHud, like
    // every other HUD update. Failure is swallowed: hints
    // staying visible must never break the overlay.
    private void setInputBindingsHidden(boolean hidden) {
        if (inputBindingsHidden == hidden) return;
        try {
            var ref = playerRef.getReference();
            Player player = ref.getStore().getComponent(ref, Player.getComponentType());
            if (player == null) return;
            if (hidden) {
                player.getHudManager().hideHudComponents(playerRef, HudComponent.InputBindings);
            } else {
                player.getHudManager().showHudComponents(playerRef, HudComponent.InputBindings);
            }
            // Only mark done after success: setting the flag
            // first poisoned it when the player component was
            // not ready during scramble transfer, leaving
            // Inventory/Map hints visible over R all match
            // (Alayna screenshot 2026-12-28).
            inputBindingsHidden = hidden;
        } catch (RuntimeException ignored) {
            // Hints are cosmetic; never break the match.
        }
    }

    // Restore hints before this HUD is removed (match end),
    // so they never stay hidden in the lobby.
    void restoreInputBindings() {
        setInputBindingsHidden(false);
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

    // Show the big centre-screen countdown: a detail line
    // ("Match starting in", "Hide! Farmer released in", ...)
    // over the huge number. Own group above PRESS NOW, so it
    // can never hide — or be hidden by — PRESS NOW, damage,
    // approach, task/rescue bars, aim, or the end screen.
    // Plain String Text, never Message.raw (crash fix above).
    void showCountdown(String detail, int secondsRemaining) {
        String shown = detail + "|" + secondsRemaining;
        UICommandBuilder commands = new UICommandBuilder();
        boolean changed = false;
        if (!countdownShown) {
            countdownShown = true;
            changed = true;
        }
        // Assert Visible on every update, not only the first:
        // a reconnect can leave the client unsure of the group
        // state while this object still thinks it is showing,
        // and one extra field once a second is cheap insurance.
        commands.set("#HaywireCountdownGroup.Visible", true);
        if (!Objects.equals(shown, countdownTextShown)) {
            countdownTextShown = shown;
            commands.set("#HaywireCountdownDetail.Text", detail);
            commands.set("#HaywireCountdownLabel.Text",
                    String.valueOf(secondsRemaining));
            changed = true;
        }
        if (changed) {
            update(false, commands);
        }
    }

    // Hide ONLY the countdown group.
    void hideCountdown() {
        if (!countdownShown) {
            return;
        }
        countdownShown = false;
        countdownTextShown = null;
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireCountdownGroup.Visible", false);
        update(false, commands);
    }

    // Chicken ability overlay (Q/E/R slots, bottom right,
    // vanilla weapon-cluster style). Each slot: state text,
    // exact vanilla ready texture when ready/charged,
    // not-ready texture on cooldown
    // or no charge. Plain String Text only (crash fix).
    // qChargeAnim: -1 idle, else 0..1 through the native
    // charge animation. *ErrorAlpha: 0 idle, else the
    // fading red overlay opacity (native fade in/out).
    void showAbilities(String qState, boolean qReady, float qErrorAlpha,
                       float qWhite, float qShadow, float qBgAlpha, int qSize,
                       String eState, boolean eReady, float eCooldown, float eErrorAlpha,
                       String rState, boolean rReady, float rCooldown, float rErrorAlpha) {
        // Finer dedupe on the continuous gauge values
        // (0.1% steps, was 1%): near the end of charge/
        // deplete the values move slowly, and 1% rounding
        // swallowed several ticks then jumped — part of
        // the end stutter.
        String shown = qState + "|" + qReady + "|" + Math.round(qErrorAlpha * 50)
                + "|" + Math.round(qWhite * 1000) + "|" + Math.round(qShadow * 1000)
                + "|" + Math.round(qBgAlpha * 50) + "|" + qSize
                + "|" + eState + "|" + eReady
                + "|" + Math.round(eCooldown * 200) + "|" + Math.round(eErrorAlpha * 50)
                + "|" + rState + "|" + rReady
                + "|" + Math.round(rCooldown * 200) + "|" + Math.round(rErrorAlpha * 50);
        // Re-assert hint hiding on every tick call, before
        // the dedupe return, so a failed first attempt
        // during scramble retries until it lands.
        setInputBindingsHidden(true);
        if (abilitiesShown && java.util.Objects.equals(shown, abilitiesTextShown)) return;
        abilitiesShown = true;
        abilitiesTextShown = shown;
        UICommandBuilder commands = new UICommandBuilder();
        setField(commands, "#HaywireAbilitiesGroup.Visible", true);
        setField(commands, "#HaywireAbilityQState.Text", qState);
        setField(commands, "#HaywireAbilityQStateShadow.Text", qState);
        // QReady/QNotReady discs are owned by
        // setChargeAnimation (crossfade/pulse), not here.
        setField(commands, "#HaywireAbilityQIcon.Visible", qReady);
        setField(commands, "#HaywireAbilityQIconDim.Visible", !qReady);
        setField(commands, "#HaywireAbilityQChip.Visible", qReady);
        setField(commands, "#HaywireAbilityQChipDim.Visible", !qReady);
        setErrorOverlay(commands, "#HaywireAbilityQError", qErrorAlpha);
        setChargeAnimation(commands, qWhite, qShadow, qBgAlpha, qSize, qReady);
        setField(commands, "#HaywireAbilityEState.Text", eState);
        setField(commands, "#HaywireAbilityEStateShadow.Text", eState);
        setField(commands, "#HaywireAbilityEReady.Visible", eReady);
        setField(commands, "#HaywireAbilityENotReady.Visible", !eReady);
        setField(commands, "#HaywireAbilityEIcon.Visible", eReady);
        setField(commands, "#HaywireAbilityEIconDim.Visible", !eReady);
        setField(commands, "#HaywireAbilityECooldown.Value", eCooldown);
        setField(commands, "#HaywireAbilityEChip.Visible", eReady);
        setField(commands, "#HaywireAbilityEChipDim.Visible", !eReady);
        setErrorOverlay(commands, "#HaywireAbilityEError", eErrorAlpha);
        setField(commands, "#HaywireAbilityRState.Text", rState);
        setField(commands, "#HaywireAbilityRStateShadow.Text", rState);
        setField(commands, "#HaywireAbilityRReady.Visible", rReady);
        setField(commands, "#HaywireAbilityRNotReady.Visible", !rReady);
        setField(commands, "#HaywireAbilityRIcon.Visible", rReady);
        setField(commands, "#HaywireAbilityRIconDim.Visible", !rReady);
        setField(commands, "#HaywireAbilityRCooldown.Value", rCooldown);
        setField(commands, "#HaywireAbilityRChip.Visible", rReady);
        setField(commands, "#HaywireAbilityRChipDim.Visible", !rReady);
        setErrorOverlay(commands, "#HaywireAbilityRError", rErrorAlpha);
        update(false, commands);
    }

    // Send one ability field only when its value changed
    // since the last frame (see abilityFields).
    private void setField(UICommandBuilder commands, String id, Object value) {
        if (java.util.Objects.equals(abilityFields.get(id), value)) return;
        abilityFields.put(id, value);
        if (value instanceof Boolean b) commands.set(id, b);
        else if (value instanceof Float f) commands.set(id, f);
        else commands.set(id, String.valueOf(value));
    }

    // Native error flash fades in and out. CRASH FIX
    // 2026-12-28: setObject(...Background) PatchStyle
    // updates disconnected the client ("Failed to apply
    // CustomUI HUD commands") when a task completed.
    // Only proven .Visible/.Text/.Value commands are
    // sent now: the .ui file predefines alpha layers
    // and we toggle the nearest one. Error flash uses
    // 2% steps (50 layers) updated every 25ms tick so
    // the sine fade reads smooth like vanilla's client
    // tween; 25% steps at 50ms read choppy (2026-12-28).
    private void setErrorOverlay(UICommandBuilder commands, String baseId,
                                 float alpha) {
        int bucket = alpha <= 0.0f ? 0
                : Math.min(100, Math.max(2, Math.round(alpha * 50) * 2));
        setLayer(commands, baseId, bucket);
    }

    // Toggle one predefined layer group to bucket (0 =
    // none), sending only the changed layers.
    private void setLayer(UICommandBuilder commands, String baseId,
                          int bucket) {
        int previous = layerBuckets.getOrDefault(baseId, 0);
        if (previous == bucket) return;
        if (previous > 0) {
            commands.set(baseId + previous + ".Visible", false);
        }
        if (bucket > 0) {
            commands.set(baseId + bucket + ".Visible", true);
        }
        layerBuckets.put(baseId, bucket);
    }

    // Exact native Q animation values simulated in
    // ChickenAbilities from HytaleClient.exe constants:
    // white/shadow gauge Values, ready-disc crossfade
    // alpha (not-ready = 1 - alpha), disc pulse size
    // 128 -> 256 -> 128. Predefined layers + .Visible
    // only (setObject crash fix 2026-12-28).
    private void setChargeAnimation(UICommandBuilder commands,
                                           float qWhite, float qShadow,
                                           float qBgAlpha, int qSize,
                                           boolean qReady) {
        // Hide once settled empty or full: a residual
        // shadow arc showed as a blue line on the sword
        // top (Alayna, 2026-12-28); vanilla shows no
        // gauge ring at rest either way.
        // Thresholds tightened (0.001/0.999, was
        // 0.005/0.995) so the ring finishes draining/
        // filling before it hides instead of vanishing
        // a visible step early at the end.
        boolean gaugeActive = (qWhite > 0.001f || qShadow > 0.001f)
                && !(qWhite > 0.999f && qShadow > 0.999f);
        setField(commands, "#HaywireAbilityQChargeBar.Visible", gaugeActive);
        setField(commands, "#HaywireAbilityQChargeShadow.Visible", gaugeActive);
        if (gaugeActive) {
            setField(commands, "#HaywireAbilityQChargeBar.Value", qWhite);
            setField(commands, "#HaywireAbilityQChargeShadow.Value", qShadow);
        }
        // ChargeMeter shows only while ready (native
        // SetVisible on ready toggle, no fade).
        setLayer(commands, "#HaywireAbilityQChargeMeter",
                qReady ? 100 : 0);
        // 129 layer included so the pulse settles
        // 130 -> 129 -> 128 instead of jumping 130 -> 128
        // in the final frame.
        int pulseSize = qSize <= 128 ? 0
                : qSize == 129 ? 129
                : Math.min(256, 128 + Math.round((qSize - 128) / 2.0f) * 2);
        setLayer(commands, "#HaywireAbilityQReadyPulse", pulseSize);
        // Crossfade: ready disc alpha layers by qBgAlpha,
        // base ready disc only at full alpha / no pulse.
        int bgBucket = Math.round(qBgAlpha * 50) * 2;
        setField(commands, "#HaywireAbilityQReady.Visible",
                pulseSize == 0 && bgBucket >= 100);
        setField(commands, "#HaywireAbilityQNotReady.Visible", bgBucket < 100);
        setLayer(commands, "#HaywireAbilityQReadyAlpha",
                pulseSize == 0 && bgBucket < 100 ? bgBucket : 0);
    }

    void hideAbilities() {
        setInputBindingsHidden(false);
        if (!abilitiesShown) return;
        abilitiesShown = false;
        abilitiesTextShown = null;
        abilityFields.clear();
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireAbilitiesGroup.Visible", false);
        update(false, commands);
    }

    // Egg splat blind on the farmer.
    void showEggSplat() {
        if (eggSplatShown) return;
        eggSplatShown = true;
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireEggSplatGroup.Visible", true);
        commands.set("#HaywireEggSplatLabel.Text", "EGG!");
        commands.set("#HaywireEggSplatDetail.Text", "You have egg on your face!");
        update(false, commands);
    }

    void hideEggSplat() {
        if (!eggSplatShown) return;
        eggSplatShown = false;
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireEggSplatGroup.Visible", false);
        update(false, commands);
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
        commands.set("#HaywireDamageGroup.Visible", true);
        commands.set("#HaywireDamageLabel.Text", text);
        // Fill bar under the number (Alayna, 2026-12-12).
        float value = needed <= 0 ? 0.0f
                : Math.max(0.0f, Math.min(1.0f, (float) completed / (float) needed));
        if (Math.abs(value - damageValueShown) >= 0.001f) {
            damageValueShown = value;
            commands.set("#HaywireDamageBar.Value", value);
        }
        update(false, commands);
    }

    // Show the skill-check prompt: "PRESS NOW!" plus which
    // station and how many good hits it has. Its own group:
    // nothing else may hide it.
    void showPressPrompt(String stationName, int hits, int hitsNeeded) {
        showPress("PRESS NOW!", stationName + " — " + hits + "/" + hitsNeeded + " hits");
    }

    // Struggle variant of the same centre prompt.
    void showStrugglePrompt(int hits, int hitsNeeded) {
        showPress("STRUGGLE!", "Press F in the window — " + hits + "/" + hitsNeeded + " in a row to break free");
    }

    private void showPress(String title, String detail) {
        String shown = title + "|" + detail;
        UICommandBuilder commands = new UICommandBuilder();
        boolean changed = false;
        if (!pressShown) {
            pressShown = true;
            commands.set("#HaywirePressGroup.Visible", true);
            changed = true;
        }
        if (!Objects.equals(shown, pressDetailShown)) {
            pressDetailShown = shown;
            // Plain Strings for label Text, never Message.raw
            // (client crash fix, 2026-12-10/11).
            commands.set("#HaywirePressLabel.Text", title);
            commands.set("#HaywirePressDetail.Text", detail);
            changed = true;
        }
        if (changed) {
            update(false, commands);
        }
    }

    // Hide ONLY the PRESS NOW / struggle prompt.
    void hidePressPrompt() {
        if (!pressShown) {
            return;
        }
        pressShown = false;
        pressDetailShown = null;
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywirePressGroup.Visible", false);
        update(false, commands);
    }

    // Show the aim prompt (pointing at a sign/gate/chicken).
    // Separate group below the crosshair: it can never hide
    // PRESS NOW or the damage meter, and they cannot hide it.
    void showAimPrompt(String text) {
        UICommandBuilder commands = new UICommandBuilder();
        boolean changed = false;
        if (!aimShown) {
            aimShown = true;
            commands.set("#HaywireAimGroup.Visible", true);
            changed = true;
        }
        if (!Objects.equals(text, aimTextShown)) {
            aimTextShown = text;
            commands.set("#HaywireAimLabel.Text", text);
            changed = true;
        }
        if (changed) {
            update(false, commands);
        }
    }

    void hideAimPrompt() {
        if (!aimShown) {
            return;
        }
        aimShown = false;
        aimTextShown = null;
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireAimGroup.Visible", false);
        update(false, commands);
    }

    // Show the approach hint (near a station/gate). Own
    // group below the task bar: proximity polling can never
    // hide PRESS NOW, damage, repair, or the grab prompt.
    void showApproach(String text) {
        UICommandBuilder commands = new UICommandBuilder();
        boolean changed = false;
        if (!approachShown) {
            approachShown = true;
            commands.set("#HaywireApproachGroup.Visible", true);
            changed = true;
        }
        if (!Objects.equals(text, approachTextShown)) {
            approachTextShown = text;
            commands.set("#HaywireApproachLabel.Text", text);
            changed = true;
        }
        if (changed) {
            update(false, commands);
        }
    }

    void hideApproach() {
        if (!approachShown) {
            return;
        }
        approachShown = false;
        approachTextShown = null;
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireApproachGroup.Visible", false);
        update(false, commands);
    }

    // Show the task progress bar while working a station:
    // station label plus hits / hits needed as the fill.
    // Own group; PRESS NOW shows above it separately.
    void showTaskBar(String label, float value) {
        float clamped = Math.max(0.0f, Math.min(1.0f, value));
        UICommandBuilder commands = new UICommandBuilder();
        boolean changed = false;
        if (!taskShown) {
            taskShown = true;
            commands.set("#HaywireTaskGroup.Visible", true);
            changed = true;
        }
        if (!Objects.equals(label, taskLabelShown)) {
            taskLabelShown = label;
            commands.set("#HaywireTaskLabel.Text", label);
            changed = true;
        }
        if (Math.abs(clamped - taskValueShown) >= 0.001f) {
            taskValueShown = clamped;
            commands.set("#HaywireTaskBar.Value", clamped);
            changed = true;
        }
        if (changed) {
            update(false, commands);
        }
    }

    void hideTaskBar() {
        if (!taskShown) {
            return;
        }
        taskShown = false;
        taskLabelShown = null;
        taskValueShown = -1.0f;
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireTaskGroup.Visible", false);
        update(false, commands);
    }

    // Show the rescue progress bar while holding F at the
    // coop gate (Alayna, 2026-12-12). Own group, same slot
    // as the task bar; neither can hide the other, PRESS
    // NOW, damage, approach, or grab.
    void showRescueBar(String label, float value) {
        float clamped = Math.max(0.0f, Math.min(1.0f, value));
        UICommandBuilder commands = new UICommandBuilder();
        boolean changed = false;
        if (!rescueShown) {
            rescueShown = true;
            commands.set("#HaywireRescueGroup.Visible", true);
            changed = true;
        }
        if (!Objects.equals(label, rescueLabelShown)) {
            rescueLabelShown = label;
            commands.set("#HaywireRescueLabel.Text", label);
            changed = true;
        }
        if (Math.abs(clamped - rescueValueShown) >= 0.001f) {
            rescueValueShown = clamped;
            commands.set("#HaywireRescueBar.Value", clamped);
            changed = true;
        }
        if (changed) {
            update(false, commands);
        }
    }

    // End screen recap over the fixed farm shot. rankedLines
    // is most-points-first, up to 9; breakdown is this
    // player's own categories; skipHint counts down / prompts.
    // Gameplay groups are hidden by hideGameplayForEndScreen.
    void showEndScreen(String title, java.util.List<String> rankedLines,
                       String breakdown, String skipHint) {
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireEndGroup.Visible", true);
        commands.set("#HaywireEndTitle.Text", title);
        for (int i = 1; i <= 9; i++) {
            String line = rankedLines != null && i <= rankedLines.size()
                    ? rankedLines.get(i - 1) : "";
            commands.set("#HaywireEndRank" + i + ".Text", line);
        }
        commands.set("#HaywireEndBreakdown.Text", breakdown);
        commands.set("#HaywireEndSkip.Text", skipHint);
        update(false, commands);
    }

    void updateEndScreenSkip(String skipHint) {
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireEndSkip.Text", skipHint);
        update(false, commands);
    }

    void hideEndScreen() {
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireEndGroup.Visible", false);
        update(false, commands);
    }

    // Hide every gameplay element for the end screen shot.
    void hideGameplayForEndScreen() {
        hideCountdown();
        hidePressPrompt();
        hideAimPrompt();
        hideApproach();
        hideTaskBar();
        hideRescueBar();
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireDamageGroup.Visible", false);
        update(false, commands);
        damageShown = null;
        damageValueShown = -1.0f;
    }

    void hideRescueBar() {
        if (!rescueShown) {
            return;
        }
        rescueShown = false;
        rescueLabelShown = null;
        rescueValueShown = -1.0f;
        UICommandBuilder commands = new UICommandBuilder();
        commands.set("#HaywireRescueGroup.Visible", false);
        update(false, commands);
    }
}
