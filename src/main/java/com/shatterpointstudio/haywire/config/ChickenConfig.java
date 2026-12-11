package com.shatterpointstudio.haywire.config;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;

// ChickenConfig — the chicken's settings, in code form.
// =====================================================
// BEGINNER NOTE — what is this file?
// Same idea as GameConfig, but for one animal only. The chicken's
// numbers live in animals/chicken.yml, and this class mirrors them
// in Java so the game code can read them.
//
// WHY one file per animal? The plan says each animal gets its own
// config file. That way, when we add the pig later, we add a
// animals/pig.yml and a PigConfig class, and we never have to untangle
// one giant file with every animal's numbers mixed together.
//
// HOW THE LIVE CONFIG WORKS (verified against the real 0.7.7 JAR):
// See the long explanation in GameConfig — the short version is:
// Hytale's config system reads and writes JSON, not YAML. The CODEC
// below tells Hytale how to load and save this config, the JSON key
// must start with a capital letter ("Speed", not "speed"), and the
// live file on the server is chicken.json in the plugin's data
// folder. The commented animals/chicken.yml in this repo is the
// human-readable master list of the same numbers — see docs/CONFIG.md.
public final class ChickenConfig {

    // The codec Hytale uses to load and save this config as JSON.
    // One setting only: "Speed", a decimal number (Codec.DOUBLE).
    // The default below (1.0) is used when chicken.json does not
    // exist yet, and it matches animals/chicken.yml exactly.
    public static final BuilderCodec<ChickenConfig> CODEC = BuilderCodec.builder(ChickenConfig.class, ChickenConfig::new)
            .append(new KeyedCodec<>("Speed", Codec.DOUBLE),
                    (config, value) -> config.speed = value,
                    config -> config.speed)
            .add()
            .build();

    // How fast the chicken moves, compared to normal walking speed.
    // 1.0 means "normal speed". Higher is faster, lower is slower.
    // From animals/chicken.yml: speed. Default: 1.0.
    public double speed = 1.0;

    // NOTE: task scaling (how many stations there are, and how many
    // tasks must be finished) does NOT live here. It depends on the
    // whole lobby, not on one animal, so it lives in config.yml and
    // in GameConfig. Do not add a copy of it here — two copies of the
    // same number will drift out of sync.

    // Clamp the speed into a range that cannot break the game, in
    // case someone types a silly value into the JSON config file.
    // Runs once in HaywirePlugin.setup(), right after loading.
    // It only fixes the value in memory for this run, not the file.
    public void clampToSaneRanges() {
        if (speed < 0.1) {
            speed = 0.1;
        }
        if (speed > 5.0) {
            speed = 5.0;
        }
    }
}
