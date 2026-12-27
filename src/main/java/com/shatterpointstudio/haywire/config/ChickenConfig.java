package com.shatterpointstudio.haywire.config;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.shatterpointstudio.haywire.game.AnimalType;

// ChickenConfig — the chicken's settings (chicken.json).
// ======================================================
// Since all five animals landed (2026-12-24), every animal shares
// one config shape: AnimalConfig. This class stays as the
// chicken-flavoured name for it, so the existing chicken.json
// file, its saved Speed value, and older code/tests keep working
// unchanged. The chicken's numbers and defaults live in
// AnimalConfig.defaultsFor(CHICKEN) and animals/chicken.yml.
public final class ChickenConfig extends AnimalConfig {

    // The codec for chicken.json: AnimalConfig's shape with
    // chicken defaults for any missing key.
    public static final BuilderCodec<AnimalConfig> CODEC =
            AnimalConfig.codecFor(AnimalType.CHICKEN);

    public ChickenConfig() {
        AnimalConfig defaults = AnimalConfig.defaultsFor(AnimalType.CHICKEN);
        this.speed = defaults.speed;
        this.scale = defaults.scale;
        this.carryHeight = defaults.carryHeight;
        this.carryForwardDistance = defaults.carryForwardDistance;
        this.carrySpeedMultiplier = defaults.carrySpeedMultiplier;
        this.grabHalfWidth = defaults.grabHalfWidth;
        this.grabHalfHeight = defaults.grabHalfHeight;
        this.grabCentreHeight = defaults.grabCentreHeight;
        this.struggleHitsToBreakFree = defaults.struggleHitsToBreakFree;
        this.selectorNameplateOffset = defaults.selectorNameplateOffset;
        this.vaultingEnabled = defaults.vaultingEnabled;
    }
}
