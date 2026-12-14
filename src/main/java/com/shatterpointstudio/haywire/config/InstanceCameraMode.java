package com.shatterpointstudio.haywire.config;

// InstanceCameraMode — camera sequence for the instance spike.
// ============================================================
// BEGINNER NOTE: ways to put the spike chicken into third
// person, so Alayna can compare them live. Normal matches
// always use the proven sequence; only /haywireinstance
// start reads this mode.
//
// PROVEN LIVE: only the unlocked prime keeps vanilla
// targeting anchored to the crosshair. Every camera change
// made AFTER the teleport anchored outlines at the arrival
// point instead (locked prime 2026-12-13; Mode A custom
// overlay and Mode B delayed lock 2026-12-14). The failed
// modes stay selectable for comparison, labelled as failed.
//
//   PROVEN     Unlocked prime in lobby, settle, transfer,
//              morph + lock, explicit first-person return.
//              Targeting proven; queued third view is lost.
//   VTRACK     Proven sequence, but return restores the
//              V-tracked pre-start view explicitly (see
//              CameraViewTracker). Targeting proven; restore
//              accuracy is the experiment.
//   RELOCK     Diagnostic: locked prime, transfer, morph,
//              Custom reset (unlock), settle, vanilla lock.
//              Tests whether an unlock/relock after arrival
//              re-anchors targeting correctly.
//   MORPHFIRST Diagnostic: morph in the lobby first, then
//              unlocked prime, settle, transfer, lock.
//              Tests whether model eye-height swap order is
//              part of the anchoring.
//   LOCKMORPH  Diagnostic: transfer, lock third person,
//              then morph. Tests lock-before-model-swap.
//   CUSTOM     FAILED LIVE 2026-12-14 (anchored outlines).
//              Mode A overlay, kept for comparison only.
//   DELAYED    FAILED LIVE 2026-12-14 (anchored outlines).
//              Mode B delayed lock, comparison only.
//
// Default is PROVEN. A saved custom/delayed from the A/B
// test migrates to proven once (GameConfig clamp), so the
// spike never silently starts in a known-broken mode; the
// modes can still be picked by hand afterwards.
public enum InstanceCameraMode {
    PROVEN("proven", "proven unlocked prime + first-person return"),
    VTRACK("vtrack", "proven prime + V-tracked view restore on return"),
    RELOCK("relock", "diagnostic: locked prime, transfer, morph, unlock, relock"),
    MORPHFIRST("morphfirst", "diagnostic: morph in lobby, then unlocked prime"),
    LOCKMORPH("lockmorph", "diagnostic: transfer, lock, then morph"),
    CUSTOM("custom", "Mode A custom overlay — FAILED LIVE 2026-12-14, comparison only"),
    DELAYED("delayed", "Mode B delayed lock — FAILED LIVE 2026-12-14, comparison only");

    private final String configValue;
    private final String description;

    InstanceCameraMode(String configValue, String description) {
        this.configValue = configValue;
        this.description = description;
    }

    public String configValue() {
        return configValue;
    }

    public String description() {
        return description;
    }

    // Modes whose return releases the camera with vanilla's
    // Custom reset (queued view should restore) instead of
    // explicit first person.
    public boolean usesCustomReset() {
        return this == CUSTOM || this == DELAYED
                || this == RELOCK || this == LOCKMORPH;
    }

    // Modes that failed live and must never be a default.
    public boolean failedLive() {
        return this == CUSTOM || this == DELAYED;
    }

    // Parse a config/command value. Unknown or blank values
    // fall back to PROVEN rather than failing — a typo in
    // config.json must never break boot or pick a broken
    // sequence. parseStrict is for the command, where a typo
    // should be told to the operator instead.
    public static InstanceCameraMode parse(String value) {
        InstanceCameraMode parsed = parseStrict(value);
        return parsed == null ? PROVEN : parsed;
    }

    public static InstanceCameraMode parseStrict(String value) {
        if (value == null) {
            return null;
        }
        switch (value.trim().toLowerCase()) {
            case "proven" -> {
                return PROVEN;
            }
            case "vtrack" -> {
                return VTRACK;
            }
            case "relock" -> {
                return RELOCK;
            }
            case "morphfirst" -> {
                return MORPHFIRST;
            }
            case "lockmorph" -> {
                return LOCKMORPH;
            }
            case "custom", "a" -> {
                return CUSTOM;
            }
            case "delayed", "b" -> {
                return DELAYED;
            }
            default -> {
                return null;
            }
        }
    }
}
