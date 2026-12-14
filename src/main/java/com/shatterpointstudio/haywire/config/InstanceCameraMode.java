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
//   VTRACKJOIN Candidate system (Alayna approved
//              2026-12-14 after reset-order failed live):
//              join override forces JoinCameraView (first
//              default, third configurable) so tracking starts
//              KNOWN, automated unlock-then-lock entry
//              (targeting proven), return restores tracked
//              queued view. Selecting it enables join
//              override; selecting any other mode disables it.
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
//   LOBBYLOCK  Deep-dive: lock third in the LOBBY, no
//              transfer/morph, walk and check. Isolates
//              whether lock alone anchors targeting.
//   UNLOCKTHENLOCK Transfer, morph, UNLOCKED third, walk/
//              check, then /haywireinstance cameralock.
//   LOCKAFTERMOVE  Transfer, morph, no camera, walk 20,
//              then cameralock. Anchor at lock spot or
//              arrival tells us when the snapshot happens.
//   READYGATED Transfer, wait PlayerReadyEvent, morph,
//              settle, lock. Tests join-handshake race vs
//              fixed 500/1000ms delays.
//   GAMEMODE   Engine GameModeType Haywire_AnimalCamera
//              (LockedCameraView + morph effect) entered
//              after arrival, exited on return.
//   UNLOCKLOCKAUTO Candidate (live unlockthenlock worked
//              2026-12-14): transfer in queued view, morph,
//              UNLOCKED third, settle, lock automatically.
//              Return Custom reset before teleport (lands
//              third — restore is the open question).
//   RETURNPREF-* Reset-order spike: same automated entry,
//              return camera packet varies to test whether
//              Camera Preference (On Spawn) reapplies on
//              joining the lobby world. NORESET sends no
//              camera packet at all; CUSTOMAFTER sends the
//              Custom reset after landing; UNLOCKAFTER /
//              FIRSTAFTER are explicit-view controls;
//              CUSTOMBEFORE is the current-behaviour control.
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
    VTRACKJOIN("vtrackjoin", "candidate: join camera override + auto unlock-lock entry + V-tracked restore"),
    RELOCK("relock", "diagnostic: locked prime, transfer, morph, unlock, relock"),
    MORPHFIRST("morphfirst", "diagnostic: morph in lobby, then unlocked prime"),
    LOCKMORPH("lockmorph", "diagnostic: transfer, lock, then morph"),
    LOBBYLOCK("lobbylock", "deep-dive: lock third in lobby, no transfer/morph, walk and check"),
    UNLOCKTHENLOCK("unlockthenlock", "deep-dive: transfer, morph, unlocked third, then cameralock"),
    LOCKAFTERMOVE("lockaftermove", "deep-dive: transfer, morph, walk 20 blocks, then cameralock"),
    READYGATED("readygated", "deep-dive: morph+lock gated on PlayerReadyEvent, not fixed delays"),
    GAMEMODE("gamemode", "deep-dive: engine GameModeType locked camera + morph after arrival"),
    UNLOCKLOCKAUTO("unlocklockauto", "candidate: transfer, morph, unlocked third, settle, auto-lock; Custom reset return"),
    RETURNPREF_NORESET("returnpref-noreset", "reset-order: auto entry, NO camera packet on return (preference reapply?)"),
    RETURNPREF_CUSTOMAFTER("returnpref-customafter", "reset-order: auto entry, Custom reset AFTER return teleport"),
    RETURNPREF_UNLOCKAFTER("returnpref-unlockafter", "reset-order control: auto entry, unlocked third AFTER return teleport"),
    RETURNPREF_CUSTOMBEFORE("returnpref-custombefore", "reset-order control: auto entry, Custom reset BEFORE return teleport (current)"),
    RETURNPREF_FIRSTAFTER("returnpref-firstafter", "reset-order control: auto entry, explicit first person AFTER return teleport"),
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
                || this == RELOCK || this == LOCKMORPH
                || this == LOBBYLOCK || this == UNLOCKTHENLOCK
                || this == LOCKAFTERMOVE || this == READYGATED
                || this == GAMEMODE || this == UNLOCKLOCKAUTO
                || this == RETURNPREF_CUSTOMBEFORE;
    }

    // Automated unlock-then-lock entry (live-proven targeting
    // 2026-12-14): transfer in queued view, morph, unlocked
    // third, settle, lock — no lobby prime, no manual
    // cameralock. All returnpref variants share this entry so
    // the ONLY variable between runs is the return packet.
    public boolean usesUnlockLockAutoEntry() {
        return this == UNLOCKLOCKAUTO
                || this == RETURNPREF_NORESET
                || this == RETURNPREF_CUSTOMAFTER
                || this == RETURNPREF_UNLOCKAFTER
                || this == RETURNPREF_CUSTOMBEFORE
                || this == RETURNPREF_FIRSTAFTER
                || this == VTRACKJOIN;
    }

    // Return restores the V-tracked queued view explicitly
    // after the lobby teleport settles (unknown -> first).
    public boolean usesVtrackRestore() {
        return this == VTRACK || this == VTRACKJOIN;
    }

    // Only the candidate mode may force the join camera.
    public boolean usesJoinOverride() {
        return this == VTRACKJOIN;
    }

    // Return sends NO camera packet before the teleport:
    // unmorph only, teleport, then (for the *AFTER variants)
    // one packet after landing. NORESET sends none at all —
    // the player may land still locked; cameraunlock is the
    // safety release.
    public boolean returnSkipsPreTeleportCamera() {
        return this == RETURNPREF_NORESET
                || this == RETURNPREF_CUSTOMAFTER
                || this == RETURNPREF_UNLOCKAFTER
                || this == RETURNPREF_FIRSTAFTER
                || this == VTRACKJOIN;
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
            case "vtrackjoin" -> {
                return VTRACKJOIN;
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
            case "lobbylock" -> {
                return LOBBYLOCK;
            }
            case "unlockthenlock" -> {
                return UNLOCKTHENLOCK;
            }
            case "lockaftermove" -> {
                return LOCKAFTERMOVE;
            }
            case "readygated" -> {
                return READYGATED;
            }
            case "gamemode" -> {
                return GAMEMODE;
            }
            case "unlocklockauto" -> {
                return UNLOCKLOCKAUTO;
            }
            case "returnpref-noreset" -> {
                return RETURNPREF_NORESET;
            }
            case "returnpref-customafter" -> {
                return RETURNPREF_CUSTOMAFTER;
            }
            case "returnpref-unlockafter" -> {
                return RETURNPREF_UNLOCKAFTER;
            }
            case "returnpref-custombefore" -> {
                return RETURNPREF_CUSTOMBEFORE;
            }
            case "returnpref-firstafter" -> {
                return RETURNPREF_FIRSTAFTER;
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
