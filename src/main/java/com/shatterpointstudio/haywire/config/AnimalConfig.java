package com.shatterpointstudio.haywire.config;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.shatterpointstudio.haywire.game.AnimalType;

// AnimalConfig — one animal's numbers, in code form.
// ===================================================
// BEGINNER NOTE — what is this file?
// Every animal gets its OWN config file (chicken.json, pig.json,
// cow.json, sheep.json, goat.json in the plugin data folder), and
// this one class is the shape they all share. The commented master
// list for each animal is animals/<animal>.yml in this repo; the
// live JSON file is what Hytale reads (see docs/CONFIG.md for why
// both exist). ChickenConfig is now just the chicken-flavoured
// name for this class, kept so old code/tests keep working.
//
// DEFAULTS differ per animal (defaultsFor below): the chicken is
// fast and small, the cow is slow, big and heavy to carry, and
// pig/sheep/goat sit in the middle. A saved value in an animal's
// JSON always wins over these defaults — defaults only fill in a
// fresh file or a missing key, so the existing chicken.json (which
// only has "Speed") loads with its saved speed untouched and picks
// up the new keys at chicken defaults.
//
// TWO NUMBERS LIVE IN ASSET FILES TOO (the known wart, same as the
// farmer's speed): Speed is baked into the morph effect asset
// (Server/Entity/Effects/Haywire/Haywire_<Animal>.json,
// HorizontalSpeedMultiplier) and CarrySpeedMultiplier into the
// carry-slow effect asset, because effect JSONs are static files.
// Change one here and you must change its asset to match, or the
// config will lie. docs/CONFIG.md says this per animal.
//
// Scale applies to NPC bodies (test dummies + lobby selectors)
// through Model.createScaledModel. A morphed PLAYER's size comes
// from the vanilla model asset itself — the morph effect has no
// scale field in 0.8.3 (ApplicationEffects checked in the JAR) —
// so Scale does not resize players. It is still per-animal config
// so dummy/selector sizes can be tuned without code.
public class AnimalConfig {

    // The codec Hytale uses to load/save one animal's JSON.
    // Built per animal so a fresh file starts from THAT animal's
    // defaults, not the chicken's.
    public static BuilderCodec<AnimalConfig> codecFor(AnimalType type) {
        return BuilderCodec.builder(AnimalConfig.class, () -> defaultsFor(type))
                .append(new KeyedCodec<>("Speed", Codec.DOUBLE),
                        (config, value) -> config.speed = value,
                        config -> config.speed).add()
                .append(new KeyedCodec<>("Scale", Codec.DOUBLE),
                        (config, value) -> config.scale = value,
                        config -> config.scale).add()
                .append(new KeyedCodec<>("CarryHeight", Codec.DOUBLE),
                        (config, value) -> config.carryHeight = value,
                        config -> config.carryHeight).add()
                .append(new KeyedCodec<>("CarryForwardDistance", Codec.DOUBLE),
                        (config, value) -> config.carryForwardDistance = value,
                        config -> config.carryForwardDistance).add()
                .append(new KeyedCodec<>("CarrySpeedMultiplier", Codec.DOUBLE),
                        (config, value) -> config.carrySpeedMultiplier = value,
                        config -> config.carrySpeedMultiplier).add()
                .append(new KeyedCodec<>("GrabHalfWidth", Codec.DOUBLE),
                        (config, value) -> config.grabHalfWidth = value,
                        config -> config.grabHalfWidth).add()
                .append(new KeyedCodec<>("GrabHalfHeight", Codec.DOUBLE),
                        (config, value) -> config.grabHalfHeight = value,
                        config -> config.grabHalfHeight).add()
                .append(new KeyedCodec<>("GrabCentreHeight", Codec.DOUBLE),
                        (config, value) -> config.grabCentreHeight = value,
                        config -> config.grabCentreHeight).add()
                .append(new KeyedCodec<>("SelectorNameplateOffset", Codec.DOUBLE),
                        (config, value) -> config.selectorNameplateOffset = value,
                        config -> config.selectorNameplateOffset).add()
                .append(new KeyedCodec<>("StruggleHitsToBreakFree", Codec.INTEGER),
                        (config, value) -> config.struggleHitsToBreakFree = value,
                        config -> config.struggleHitsToBreakFree).add()
                .append(new KeyedCodec<>("VaultingEnabled", Codec.BOOLEAN),
                        (config, value) -> config.vaultingEnabled = value,
                        config -> config.vaultingEnabled).add()
                .build();
    }

    // This animal's starting numbers. Chicken values are the
    // live-proven ones (speed 1.0, carry 0.58 up / 0.45 forward,
    // grab box from AimMath) — do not retune them here.
    public static AnimalConfig defaultsFor(AnimalType type) {
        AnimalConfig config = new AnimalConfig();
        if (type == null) {
            return config;
        }
        switch (type.id()) {
            case "pig" -> {
                config.speed = 0.93;
                config.carryHeight = 0.50;
                config.carryForwardDistance = 0.55;
                config.carrySpeedMultiplier = 0.68;
                config.grabHalfWidth = 0.50;
                config.grabHalfHeight = 0.50;
                config.grabCentreHeight = 0.50;
            }
            case "cow" -> {
                config.speed = 0.82;
                config.carryHeight = 0.45;
                config.carryForwardDistance = 0.70;
                config.carrySpeedMultiplier = 0.58;
                config.grabHalfWidth = 0.65;
                config.grabHalfHeight = 0.75;
                config.grabCentreHeight = 0.80;
                config.struggleHitsToBreakFree = 3;
                config.selectorNameplateOffset = 0.15;
            }
            case "sheep" -> {
                config.speed = 0.93;
                config.carryHeight = 0.52;
                config.carryForwardDistance = 0.55;
                config.carrySpeedMultiplier = 0.70;
                config.grabHalfWidth = 0.50;
                config.grabHalfHeight = 0.60;
                config.grabCentreHeight = 0.60;
                config.selectorNameplateOffset = 0.10;
            }
            case "goat" -> {
                config.speed = 0.98;
                config.carryHeight = 0.55;
                config.carryForwardDistance = 0.50;
                config.carrySpeedMultiplier = 0.72;
                config.grabHalfWidth = 0.45;
                config.grabHalfHeight = 0.60;
                config.grabCentreHeight = 0.60;
                config.selectorNameplateOffset = 0.15;
            }
            default -> {
                // Chicken (and any future animal until it gets
                // its own row): the field defaults below.
            }
        }
        return config;
    }

    // How fast this animal moves, compared to normal walking.
    // Baked into the morph effect asset too — keep in step.
    public double speed = 1.0;

    // NPC body size multiplier (dummies + selectors only; see
    // the header note). 1.0 = the vanilla model's own size.
    public double scale = 1.0;

    // Where a carried animal of this type rides in the farmer's
    // hands: blocks above the farmer's feet / in front of them.
    // Bigger animals ride lower and further out. Draft values for
    // pig/cow/sheep/goat — first live carry decides.
    public double carryHeight = 0.58;
    public double carryForwardDistance = 0.45;

    // How much carrying THIS animal slows the farmer (its
    // weight): 0.75 = farmer at 75% speed. Baked into the
    // per-animal carry-slow effect asset too — keep in step.
    public double carrySpeedMultiplier = 0.75;

    // The box the farmer must point at to grab this animal:
    // half-width, half-height, and centre height above its feet.
    // Bigger animal, bigger box. Chicken values are AimMath's
    // live-proven box.
    public double grabHalfWidth = 0.32;
    public double grabHalfHeight = 0.42;
    public double grabCentreHeight = 0.40;

    // Good struggle presses in a row to break free while carried.
    // Per animal now (the cow is strong: 3); match.json's
    // StruggleHitsToBreakFree is the legacy global this replaced.
    public int struggleHitsToBreakFree = 4;

    // Extra blocks to raise BOTH floating selector lines (name +
    // "F / click to pick") above this animal's model top in the
    // lobby. 0 = just above the head; raise it if ears/horns
    // poke into the text, lower it (negative) if the text floats
    // too high. Per animal because model heights differ.
    public double selectorNameplateOffset = 0.0;

    // Can this animal vault/mantle over ledges and fences
    // during a match? Default false for every animal
    // (Alayna, 2026-12-26: disable vaulting for mobs) — set
    // true in one animal's JSON to give only that animal
    // vaulting back (a future goat ability, say). The farmer
    // and the lobby are never affected: WorldBridge sends the
    // Mantling client feature per player (off for animals in
    // play, on again in the lobby / for the farmer).
    public boolean vaultingEnabled = false;

    // Clamp into ranges that cannot break the game, in case a
    // silly value lands in the JSON. Runs after loading; fixes
    // memory for this run, not the file.
    public void clampToSaneRanges() {
        speed = clamp(speed, 0.1, 5.0);
        scale = clamp(scale, 0.25, 4.0);
        carryHeight = clamp(carryHeight, 0.0, 2.0);
        carryForwardDistance = clamp(carryForwardDistance, 0.0, 2.0);
        carrySpeedMultiplier = clamp(carrySpeedMultiplier, 0.1, 1.0);
        grabHalfWidth = clamp(grabHalfWidth, 0.05, 2.0);
        grabHalfHeight = clamp(grabHalfHeight, 0.05, 2.0);
        grabCentreHeight = clamp(grabCentreHeight, 0.0, 3.0);
        selectorNameplateOffset = clamp(selectorNameplateOffset, -1.0, 3.0);
        if (struggleHitsToBreakFree < 1) {
            struggleHitsToBreakFree = 1;
        }
        if (struggleHitsToBreakFree > 20) {
            struggleHitsToBreakFree = 20;
        }
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) {
            return min;
        }
        return Math.min(max, Math.max(min, value));
    }
}
