package com.shatterpointstudio.haywire.config;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;

// FarmerConfig — the farmer's settings, in code form.
// ===================================================
// BEGINNER NOTE — what is this file?
// Same idea as GameConfig and ChickenConfig, but for the farmer.
// The farmer's numbers live in farmer.yml, and this class mirrors
// them in Java so the game code can read them.
//
// WHY is the farmer separate? Because the farmer is not an animal:
// different speed, different controls, and later different kits /
// abilities (a v2/v3 idea). Keeping the farmer's numbers in their
// own file means changing the farmer never risks breaking an animal.
//
// HOW THE LIVE CONFIG WORKS (verified against the real 0.8.0 JAR):
// See the long explanation in GameConfig — the short version is:
// Hytale's config system reads and writes JSON, not YAML. The CODEC
// below tells Hytale how to load and save this config, the JSON keys
// must start with a capital letter, and the live file on the server
// is farmer.json in the plugin's data folder. The commented
// farmer.yml in this repo is the human-readable master list of the
// same numbers — see docs/CONFIG.md.
public final class FarmerConfig {

    // The codec Hytale uses to load and save this config as JSON.
    // "Speed", "CarrySpeedMultiplier", "CarryMountHeight" and
    // "CarryMountForwardDistance" are decimal numbers
    // (Codec.DOUBLE); "RepairSeconds" is a whole number
    // (Codec.INTEGER). The defaults match farmer.yml exactly.
    public static final BuilderCodec<FarmerConfig> CODEC = BuilderCodec.builder(FarmerConfig.class, FarmerConfig::new)
            .append(new KeyedCodec<>("Speed", Codec.DOUBLE),
                    (config, value) -> config.speed = value,
                    config -> config.speed)
            .add()
            .append(new KeyedCodec<>("CarrySpeedMultiplier", Codec.DOUBLE),
                    (config, value) -> config.carrySpeedMultiplier = value,
                    config -> config.carrySpeedMultiplier)
            .add()
            .append(new KeyedCodec<>("CarryMountHeight", Codec.DOUBLE),
                    (config, value) -> config.carryMountHeight = value,
                    config -> config.carryMountHeight)
            .add()
            .append(new KeyedCodec<>("CarryMountForwardDistance", Codec.DOUBLE),
                    (config, value) -> config.carryMountForwardDistance = value,
                    config -> config.carryMountForwardDistance)
            .add()
            .append(new KeyedCodec<>("RepairSeconds", Codec.INTEGER),
                    (config, value) -> config.repairSeconds = value,
                    config -> config.repairSeconds)
            .add()
            .build();

    // How fast the farmer moves, compared to normal walking speed.
    // 1.15 means "15% faster than normal walking". That is why the
    // farmer can catch a chicken, but only just — the chicken is
    // small and can slip away.
    // From farmer.yml: speed. Default: 1.15. Draft, revisit later.
    public double speed = 1.15;

    // How much slower the farmer moves while carrying an animal.
    // 0.75 means "75% of normal farmer speed while carrying".
    // From farmer.yml: carry_speed_multiplier. Default: 0.75.
    public double carrySpeedMultiplier = 0.75;

    // How high above the farmer's feet a carried animal rides
    // in their hands, in blocks. Lowered from 1.2 to 0.72, then
    // to 0.58, after live tests (2026-12-11): 1.2 floated far
    // too high in first person, and 0.72 was still a bit high.
    // Tune in farmer.json; restart to apply. NOTE: this default
    // only applies to a fresh farmer.json (or a missing key) —
    // a value already saved in farmer.json wins on load, so an
    // existing server must edit CarryMountHeight there to 0.58
    // to get the new height (see docs/TESTING.md).
    // From farmer.yml: carry_mount_height. Default: 0.58.
    public double carryMountHeight = 0.58;

    // How far in front of the farmer a carried animal rides,
    // in blocks (always a positive distance; the code turns it
    // into the mount system's forward direction). Brought in
    // from 0.7 to 0.45 after the same live test: closer sits
    // in the hands instead of floating out in the view.
    // From farmer.yml: carry_mount_forward_distance.
    // Default: 0.45.
    public double carryMountForwardDistance = 0.45;

    // How long it takes the farmer to repair a damaged task, in seconds.
    // This is a POST-V1 feature (farmer repair is not in V1 at all),
    // but the number is already in farmer.yml so it is ready when we
    // get there. 20 seconds is deliberately long — repairing should be
    // a risky choice, not something the farmer does for free.
    // From farmer.yml: repair_seconds. Default: 20.
    public int repairSeconds = 20;

    // Clamp the numbers into a range that cannot break the game, in
    // case someone types a silly value into the JSON config file.
    // Runs once in HaywirePlugin.setup(), right after loading.
    // It only fixes the values in memory for this run, not the file.
    public void clampToSaneRanges() {
        if (speed < 0.1) {
            speed = 0.1;
        }
        if (speed > 5.0) {
            speed = 5.0;
        }
        if (carrySpeedMultiplier < 0.1) {
            carrySpeedMultiplier = 0.1;
        }
        if (carrySpeedMultiplier > 1.0) {
            carrySpeedMultiplier = 1.0;
        }
        if (carryMountHeight < 0.0) {
            carryMountHeight = 0.0;
        }
        if (carryMountHeight > 2.0) {
            carryMountHeight = 2.0;
        }
        if (carryMountForwardDistance < 0.0) {
            carryMountForwardDistance = 0.0;
        }
        if (carryMountForwardDistance > 2.0) {
            carryMountForwardDistance = 2.0;
        }
        if (repairSeconds < 1) {
            repairSeconds = 1;
        }
    }
}
