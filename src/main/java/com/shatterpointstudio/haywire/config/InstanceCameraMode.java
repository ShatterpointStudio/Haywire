package com.shatterpointstudio.haywire.config;

// InstanceCameraMode — camera sequence for the instance spike.
// ============================================================
// BEGINNER NOTE: three ways to put the spike chicken into
// third person, so Alayna can compare them live (2026-12-14).
// Normal matches always use PROVEN; only /haywireinstance
// start reads this mode.
//
//   CUSTOM  (Mode A) No prime. Transfer in whatever view you
//           queued in, morph, then a locked Custom camera
//           overlay replicating third person. Return releases
//           the overlay (Custom, false, null — vanilla's own
//           reset), which should restore the queued view.
//   DELAYED (Mode B) No prime. Transfer, morph, then lock
//           vanilla ThirdPerson in the farm. Return releases
//           with the same Custom reset.
//   PROVEN          Unlocked third-person prime in the lobby,
//           settle, transfer, morph + lock, explicit first
//           person on return. Targeting proven live
//           2026-12-12/13; queued third-person view is lost.
//
// The old locked-prime experiment is gone: it anchored
// targeting at the wrong spot even across a world transfer
// (live 2026-12-13) and must never come back.
public enum InstanceCameraMode {
    CUSTOM("custom", "Mode A custom overlay (no prime, Custom reset on return)"),
    DELAYED("delayed", "Mode B delayed vanilla lock (no prime, Custom reset on return)"),
    PROVEN("proven", "proven unlocked prime + first-person return");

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

    // Parse a config/command value. Unknown or blank values
    // fall back to CUSTOM (the default test mode) rather than
    // failing — a typo in config.json must never break boot.
    // parseStrict below is for the command, where a typo
    // should be told to the operator instead.
    public static InstanceCameraMode parse(String value) {
        InstanceCameraMode parsed = parseStrict(value);
        return parsed == null ? CUSTOM : parsed;
    }

    public static InstanceCameraMode parseStrict(String value) {
        if (value == null) {
            return null;
        }
        switch (value.trim().toLowerCase()) {
            case "custom", "a" -> {
                return CUSTOM;
            }
            case "delayed", "b" -> {
                return DELAYED;
            }
            case "proven" -> {
                return PROVEN;
            }
            default -> {
                return null;
            }
        }
    }
}
