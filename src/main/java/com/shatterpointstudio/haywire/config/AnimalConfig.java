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
// from the model asset the morph effect names — the morph effect
// has no scale field in 0.8.3 (ApplicationEffects checked in the
// JAR). The pig morph names Haywire_Pig_Big (Parent Pig, fixed
// Min/MaxScale 1.35), matching pig Scale 1.35; changing pig Scale
// alone resizes dummy/selector only, the asset must change too.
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
                .append(new KeyedCodec<>("SizeVersion", Codec.INTEGER),
                        (config, value) -> config.sizeVersion = value,
                        config -> config.sizeVersion).add()
                .append(new KeyedCodec<>("VaultingEnabled", Codec.BOOLEAN),
                        (config, value) -> config.vaultingEnabled = value,
                        config -> config.vaultingEnabled).add()
                .append(new KeyedCodec<>("ChickenCooldownVersion", Codec.INTEGER),
                        (config, value) -> config.chickenCooldownVersion = value,
                        config -> config.chickenCooldownVersion).add()
                .append(new KeyedCodec<>("SpeedBurstCooldownSeconds", Codec.DOUBLE),
                        (config, value) -> config.speedBurstCooldownSeconds = value,
                        config -> config.speedBurstCooldownSeconds).add()
                .append(new KeyedCodec<>("SpeedBurstDurationSeconds", Codec.DOUBLE),
                        (config, value) -> config.speedBurstDurationSeconds = value,
                        config -> config.speedBurstDurationSeconds).add()
                .append(new KeyedCodec<>("EggCooldownSeconds", Codec.DOUBLE),
                        (config, value) -> config.eggCooldownSeconds = value,
                        config -> config.eggCooldownSeconds).add()
                .append(new KeyedCodec<>("EggRange", Codec.DOUBLE),
                        (config, value) -> config.eggRange = value,
                        config -> config.eggRange).add()
                .append(new KeyedCodec<>("EggBlindSeconds", Codec.DOUBLE),
                        (config, value) -> config.eggBlindSeconds = value,
                        config -> config.eggBlindSeconds).add()
                .append(new KeyedCodec<>("FlutterFallSpeed", Codec.DOUBLE),
                        (config, value) -> config.flutterFallSpeed = value,
                        config -> config.flutterFallSpeed).add()
                .append(new KeyedCodec<>("GlideSpeed", Codec.DOUBLE),
                        (config, value) -> config.glideSpeed = value,
                        config -> config.glideSpeed).add()
                .append(new KeyedCodec<>("FlutterGlideSpeed", Codec.DOUBLE),
                        (config, value) -> config.flutterGlideSpeed = value,
                        config -> config.flutterGlideSpeed).add()
                .append(new KeyedCodec<>("FlutterDiveSpeed", Codec.DOUBLE),
                        (config, value) -> config.flutterDiveSpeed = value,
                        config -> config.flutterDiveSpeed).add()
                .append(new KeyedCodec<>("FlutterTerminalVelocity", Codec.DOUBLE),
                        (config, value) -> config.flutterTerminalVelocity = value,
                        config -> config.flutterTerminalVelocity).add()
                .append(new KeyedCodec<>("FlutterDiveTerminalVelocity", Codec.DOUBLE),
                        (config, value) -> config.flutterDiveTerminalVelocity = value,
                        config -> config.flutterDiveTerminalVelocity).add()
                .append(new KeyedCodec<>("FlutterFallSpeedMultiplier", Codec.DOUBLE),
                        (config, value) -> config.flutterFallSpeedMultiplier = value,
                        config -> config.flutterFallSpeedMultiplier).add()
                .append(new KeyedCodec<>("FlutterHorizontalSpeedMultiplier", Codec.DOUBLE),
                        (config, value) -> config.flutterHorizontalSpeedMultiplier = value,
                        config -> config.flutterHorizontalSpeedMultiplier).add()
                .append(new KeyedCodec<>("FlutterDiveFallSpeedMultiplier", Codec.DOUBLE),
                        (config, value) -> config.flutterDiveFallSpeedMultiplier = value,
                        config -> config.flutterDiveFallSpeedMultiplier).add()
                .append(new KeyedCodec<>("FlutterDiveHorizontalSpeedMultiplier", Codec.DOUBLE),
                        (config, value) -> config.flutterDiveHorizontalSpeedMultiplier = value,
                        config -> config.flutterDiveHorizontalSpeedMultiplier).add()
                .append(new KeyedCodec<>("FlutterEnergyClimbRate", Codec.DOUBLE),
                        (config, value) -> config.flutterEnergyClimbRate = value,
                        config -> config.flutterEnergyClimbRate).add()
                .append(new KeyedCodec<>("FlutterDiveSpeedToEnergyRatio", Codec.DOUBLE),
                        (config, value) -> config.flutterDiveSpeedToEnergyRatio = value,
                        config -> config.flutterDiveSpeedToEnergyRatio).add()
                .append(new KeyedCodec<>("FlutterHoldDelaySeconds", Codec.DOUBLE),
                        (config, value) -> config.flutterHoldDelaySeconds = value,
                        config -> config.flutterHoldDelaySeconds).add()
                .append(new KeyedCodec<>("FlutterSoundId", Codec.STRING),
                        (config, value) -> config.flutterSoundId = value,
                        config -> config.flutterSoundId).add()
                .append(new KeyedCodec<>("FlutterSoundVolume", Codec.DOUBLE),
                        (config, value) -> config.flutterSoundVolume = value,
                        config -> config.flutterSoundVolume).add()
                .append(new KeyedCodec<>("FlutterSoundPitch", Codec.DOUBLE),
                        (config, value) -> config.flutterSoundPitch = value,
                        config -> config.flutterSoundPitch).add()
                .append(new KeyedCodec<>("FlutterSoundIntervalSeconds", Codec.DOUBLE),
                        (config, value) -> config.flutterSoundIntervalSeconds = value,
                        config -> config.flutterSoundIntervalSeconds).add()
                .append(new KeyedCodec<>("DoubleJumpVelocity", Codec.DOUBLE),
                        (config, value) -> config.doubleJumpVelocity = value,
                        config -> config.doubleJumpVelocity).add()
                .append(new KeyedCodec<>("DoubleJumpTakeoffDelaySeconds", Codec.DOUBLE),
                        (config, value) -> config.doubleJumpTakeoffDelaySeconds = value,
                        config -> config.doubleJumpTakeoffDelaySeconds).add()
                .append(new KeyedCodec<>("DoubleJumpBufferSeconds", Codec.DOUBLE),
                        (config, value) -> config.doubleJumpBufferSeconds = value,
                        config -> config.doubleJumpBufferSeconds).add()
                .append(new KeyedCodec<>("SpinCooldownSeconds", Codec.DOUBLE),
                        (config, value) -> config.spinCooldownSeconds = value,
                        config -> config.spinCooldownSeconds).add()
                .append(new KeyedCodec<>("SpinRadius", Codec.DOUBLE),
                        (config, value) -> config.spinRadius = value,
                        config -> config.spinRadius).add()
                .append(new KeyedCodec<>("SpinKnockback", Codec.DOUBLE),
                        (config, value) -> config.spinKnockback = value,
                        config -> config.spinKnockback).add()
                .append(new KeyedCodec<>("SpinDurationSeconds", Codec.DOUBLE),
                        (config, value) -> config.spinDurationSeconds = value,
                        config -> config.spinDurationSeconds).add()
                .append(new KeyedCodec<>("SpinChargeCooldownSeconds", Codec.DOUBLE),
                        (config, value) -> config.spinChargeCooldownSeconds = value,
                        config -> config.spinChargeCooldownSeconds).add()
                .append(new KeyedCodec<>("SpinParticleIntervalSeconds", Codec.DOUBLE),
                        (config, value) -> config.spinParticleIntervalSeconds = value,
                        config -> config.spinParticleIntervalSeconds).add()
                .append(new KeyedCodec<>("SpinParticleSystemId", Codec.STRING),
                        (config, value) -> config.spinParticleSystemId = value,
                        config -> config.spinParticleSystemId).add()
                .append(new KeyedCodec<>("SpinParticleColor", Codec.STRING),
                        (config, value) -> config.spinParticleColor = value,
                        config -> config.spinParticleColor).add()
                .append(new KeyedCodec<>("SpinParticleRingColor", Codec.STRING),
                        (config, value) -> config.spinParticleRingColor = value,
                        config -> config.spinParticleRingColor).add()
                .append(new KeyedCodec<>("SpinParticleSoftRingColor", Codec.STRING),
                        (config, value) -> config.spinParticleSoftRingColor = value,
                        config -> config.spinParticleSoftRingColor).add()
                .append(new KeyedCodec<>("SpinParticleSparkColor", Codec.STRING),
                        (config, value) -> config.spinParticleSparkColor = value,
                        config -> config.spinParticleSparkColor).add()
                .append(new KeyedCodec<>("ChickenSpinVersion", Codec.INTEGER),
                        (config, value) -> config.chickenSpinVersion = value,
                        config -> config.chickenSpinVersion).add()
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
                // Noticeably bigger pig (Alayna, 2026-12-26):
                // 1.35x vanilla. Grab box scales with it; carry
                // rides lower/further out. Morph asset
                // Haywire_Pig_Big carries the same 1.35.
                config.speed = 0.93;
                config.scale = 1.35;
                config.carryHeight = 0.42;
                config.carryForwardDistance = 0.65;
                config.carrySpeedMultiplier = 0.68;
                config.grabHalfWidth = 0.68;
                config.grabHalfHeight = 0.68;
                config.grabCentreHeight = 0.68;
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

    // Chicken kit (2026-12-26, Alayna): Q spin, E speed burst, R egg
    // bomb blind, Q 360 spin attack, passive double jump +
    // hold-space flutter/glide, small
    // hitbox for 1-block gaps. Fields live on the shared shape
    // so chicken.json carries them; other animals ignore them
    // until their kits land. Burst multiplier itself is baked
    // into Haywire_Chicken_SpeedBurst.json (1.6) — keep in step.
    public double speedBurstCooldownSeconds = 15.0;
    public double speedBurstDurationSeconds = 3.0;
    public double eggCooldownSeconds = 15.0;
    public double eggRange = 18.0;
    public double eggBlindSeconds = 3.0;
    // Retired single-number flutter keys, kept so saved
    // files load; migration v5 seeds the flexible keys
    // below from them once, then they are ignored.
    public double flutterFallSpeed = 1.1;
    public double glideSpeed = 6.0;
    // Flexible flutter tuning (Alayna 2026-12-29: no
    // invisible item, behaviour must stay modifiable).
    // Defaults are the scrap glider's EXACT values from
    // her live log: Speed 10, DiveSpeed 20,
    // TerminalVelocity -2, DiveTerminalVelocity -6,
    // FallSpeedMultiplier 6, HorizontalSpeedMultiplier
    // 1.1, DiveFallSpeedMultiplier 15,
    // DiveHorizontalSpeedMultiplier 0.7,
    // EnergyClimbRate 30, DiveSpeedToEnergyRatio 2.5.
    // Server flutter uses them directly (no item, no
    // client ToggleGlider): forward target =
    // FlutterGlideSpeed x horizontal multiplier, dive
    // target likewise, fall caps are the terminal
    // velocities, fall multipliers set how hard each
    // correction pulls fall back to the cap. Energy:
    // diving banks energy, looking up spends it to
    // climb at up to FlutterEnergyClimbRate/10 blocks/s
    // (server scale; vanilla rate is client energy
    // units, not blocks). Restart to apply.
    public double flutterGlideSpeed = 10.0;
    public double flutterDiveSpeed = 20.0;
    public double flutterTerminalVelocity = -2.0;
    public double flutterDiveTerminalVelocity = -6.0;
    public double flutterFallSpeedMultiplier = 6.0;
    public double flutterHorizontalSpeedMultiplier = 1.1;
    public double flutterDiveFallSpeedMultiplier = 15.0;
    public double flutterDiveHorizontalSpeedMultiplier = 0.7;
    public double flutterEnergyClimbRate = 30.0;
    public double flutterDiveSpeedToEnergyRatio = 2.5;
    // Flutter activation (Alayna 2026-12-29): Space must be
    // held this long while falling before flutter engages,
    // so a tap / the double-jump press itself never snaps
    // straight into a glide. Slightly longer than instant.
    public double flutterHoldDelaySeconds = 0.1;
    // Flutter flap sound (Alayna 2026-12-29): vanilla
    // chicken flee sound, played on the chicken entity
    // when flutter engages and repeated while it stays
    // active. Set FlutterSoundId to "none" to turn it
    // off, or another sound event id (e.g.
    // SFX_Chicken_Run) to swap it. Unknown or looping
    // events are skipped and logged once — a looping
    // layer could never be stopped. Volume/pitch are
    // multipliers on the vanilla sound; interval is
    // seconds between repeats. Restart to apply.
    public String flutterSoundId = "SFX_Chicken_Flee";
    public double flutterSoundVolume = 1.0;
    public double flutterSoundPitch = 1.0;
    public double flutterSoundIntervalSeconds = 0.6;
    public double doubleJumpVelocity = 14.0; // fallback only; chain asset Force 14
    // Double-jump feel (2026-12-28): a second Space press
    // this soon after leaving the ground is ignored as the
    // takeoff itself (the reference double-jump mod uses
    // 0.15s); a press inside that window is buffered and
    // fires the moment the delay ends instead of being
    // eaten, as long as it is no older than the buffer.
    public double doubleJumpTakeoffDelaySeconds = 0.15;
    public double doubleJumpBufferSeconds = 0.25;
    public double spinCooldownSeconds = 10.0;
    public double spinRadius = 2.5;
    public double spinKnockback = 9.0;
    // Extended 2026-12-28 (Alayna): 0.6 felt too short;
    // clip replays halfway so the whirlwind fills it.
    public double spinDurationSeconds = 1.8;
    // How often the axe-swing particles re-spawn while
    // spinning. 0 turns the particles off.
    public double spinParticleIntervalSeconds = 0.15;
    // Which particle system the spin shows. Default is
    // Haywire_Chicken_Spin, an exact renamed copy of the
    // vanilla axe whirlwind (Server/Particles), so its
    // Color values can be edited. Set another system id
    // to swap the look entirely (validated against the
    // particle asset map; unknown ids fall back to the
    // Haywire copy and log once). Non-empty default on
    // purpose: Hytale omits empty strings when saving
    // config, so "" made this key invisible in the file.
    public String spinParticleSystemId = "Haywire_Chicken_Spin";
    // Colour for the spin particles, "#rrggbb". Default
    // "#754c2b" brown (Alayna 2026-12-28), baked as
    // shades into the Haywire spawner assets because the
    // spawn-packet tint did not apply live. Any other
    // colour recolours those spawners at startup;
    // invalid values log once and keep the baked brown.
    // Restart to apply. Non-empty default so the key
    // shows in the saved file (see above).
    public String spinParticleColor = "#754c2b";
    // Per-element spin colours (Alayna 2026-12-28): each
    // particle element has its own selector. Ring = the
    // main spinning ring, SoftRing = the softer glow ring
    // under it, Spark = the flying sparks. Defaults are
    // the shades baked into each spawner asset; any other
    // "#rrggbb" recolours that element at startup.
    // Restart to apply. SpinParticleColor above is the
    // old single colour, kept only so a saved custom
    // value seeds all three once (migration v5).
    public String spinParticleRingColor = "";
    public String spinParticleSoftRingColor = "";
    public String spinParticleSparkColor = "";
    // Short anti-double-tap gap only; the real gate is the
    // task-earned charge (SpinCooldownSeconds is retired).
    public double spinChargeCooldownSeconds = 1.0;

    // One-time chicken-cooldown migration marker. 0 = saved
    // values from before E/R cooldowns were both set to 15s;
    // applyChickenCooldownMigration() moves an untouched saved
    // 12s speed-burst cooldown to 15s once and sets this to 1,
    // after which saved chicken numbers win again as usual.
    // Other animals ignore it.
    public int chickenCooldownVersion = 0;
    // One-time spin-duration migration marker (0.6 -> 1.2).
    public int chickenSpinVersion = 0;

    // One-time size migration marker. 0 = pre-big-pig saved
    // values; applyPigSizeMigration() bumps pig to the 1.35
    // defaults once and sets this to 1, after which saved
    // pig numbers win again as usual. Other animals ignore it.
    public int sizeVersion = 0;

    // Chicken cooldown migration (2026-12-26): Alayna set both
    // E speed burst and R egg blind to a 15-second cooldown,
    // customizable in chicken.json. Egg already defaulted to
    // 15s; speed burst defaulted to 12s, and a saved chicken.json
    // from the first chicken-kit build holds that 12, which
    // would beat the new default. Move only that untouched old
    // default to 15, once (ChickenCooldownVersion), so a later
    // deliberate edit back to 12 — or any other value — wins.
    // A saved custom value is left alone. Returns true if it
    // changed the cooldown (for the log line).
    public boolean applyChickenCooldownMigration() {
        if (chickenCooldownVersion >= 5) {
            return false;
        }
        boolean changed = false;
        if (chickenCooldownVersion < 1
                && speedBurstCooldownSeconds == 12.0) {
            speedBurstCooldownSeconds = 15.0;
            changed = true;
        }
        // Version 2 (2026-12-29): flutter hold delay
        // 0.3 -> 0.2 (Alayna); a custom saved value wins.
        // Version 3 (2026-12-29): delay 0.2 -> 0.1 and
        // flutter fall a little slower, 1.4 -> 1.1
        // (Alayna); custom saved values win.
        if (flutterHoldDelaySeconds == 0.3
                || flutterHoldDelaySeconds == 0.2) {
            flutterHoldDelaySeconds = 0.1;
            changed = true;
        }
        if (flutterFallSpeed == 1.4) {
            flutterFallSpeed = 1.1;
            changed = true;
        }
        // Version 4 (2026-12-29): flutter flap sound
        // keys. A blank id (never saved / emptied)
        // becomes the chicken flee default so the key
        // shows in the file; "none" or a chosen id wins.
        if (flutterSoundId == null || flutterSoundId.isBlank()) {
            flutterSoundId = "SFX_Chicken_Flee";
            changed = true;
        }
        // Version 5 (2026-12-29): flexible flutter keys
        // at exact scrap defaults. A custom old
        // GlideSpeed (not 6) scales glide/dive speeds
        // once; a custom FlutterFallSpeed (not the 1.1
        // default) becomes the terminal velocity once.
        // Untouched files get exact scrap values.
        if (chickenCooldownVersion < 5) {
            if (glideSpeed > 0 && glideSpeed != 6.0) {
                flutterGlideSpeed = 10.0 * glideSpeed / 6.0;
                flutterDiveSpeed = 20.0 * glideSpeed / 6.0;
                changed = true;
            }
            if (flutterFallSpeed > 0 && flutterFallSpeed != 1.1) {
                flutterTerminalVelocity = -flutterFallSpeed;
                changed = true;
            }
        }
        chickenCooldownVersion = 5;
        return changed;
    }

    // Spin migration (2026-12-28): untouched saved
    // 0.6 -> 1.2 -> 1.8 (just under the ~2s axe whirlwind);
    // custom values win. Version 3 also fills the particle
    // keys: their old empty-string defaults were omitted
    // when Hytale saved chicken.json, so the keys never
    // appeared in the file for Alayna to edit. Blank values
    // become the visible defaults; a custom system id or
    // colour already saved is preserved untouched.
    public boolean applyChickenSpinMigration() {
        if (chickenSpinVersion >= 5) return false;
        boolean changed = false;
        if (chickenSpinVersion < 2
                && (spinDurationSeconds == 0.6
                        || spinDurationSeconds == 1.2)) {
            spinDurationSeconds = 1.8;
            changed = true;
        }
        if (spinParticleSystemId == null
                || spinParticleSystemId.isBlank()) {
            spinParticleSystemId = "Haywire_Chicken_Spin";
            changed = true;
        }
        if (spinParticleColor == null
                || spinParticleColor.isBlank()
                || spinParticleColor.trim()
                        .equalsIgnoreCase("#ffffff")) {
            // Version 4: white was the old no-tint
            // default; the tint never applied live, so
            // untouched files move to Alayna's baked
            // brown. A colour she chose (e.g. 754c2b)
            // is preserved, gaining its # if missing.
            spinParticleColor = "#754c2b";
            changed = true;
        } else if (!spinParticleColor.trim().startsWith("#")) {
            spinParticleColor = "#" + spinParticleColor.trim();
            changed = true;
        }
        // Version 5: per-element colours. A custom old
        // single SpinParticleColor seeds all three;
        // otherwise each element keeps its baked shade.
        // Blank element keys (never saved before) fill
        // with the seed/default so they show in the file.
        String seed = spinParticleColor != null
                && !spinParticleColor.isBlank()
                && !spinParticleColor.trim()
                        .equalsIgnoreCase("#754c2b")
                ? spinParticleColor.trim() : null;
        if (spinParticleRingColor == null
                || spinParticleRingColor.isBlank()) {
            spinParticleRingColor = seed != null ? seed : "#754c2b";
            changed = true;
        }
        if (spinParticleSoftRingColor == null
                || spinParticleSoftRingColor.isBlank()) {
            spinParticleSoftRingColor = seed != null ? seed : "#71492a";
            changed = true;
        }
        if (spinParticleSparkColor == null
                || spinParticleSparkColor.isBlank()) {
            spinParticleSparkColor = seed != null ? seed : "#6c4628";
            changed = true;
        }
        chickenSpinVersion = 5;
        return changed;
    }

    // Big-pig migration (2026-12-26): a saved pig.json from
    // before the size increase holds Scale 1.0 and the old
    // grab/carry numbers, and saved values beat new defaults —
    // so without this, only fresh installs would get the big
    // pig. Runs once (SizeVersion), then her edits win again.
    // Returns true if it changed anything (for the log line).
    public boolean applyPigSizeMigration() {
        if (sizeVersion >= 1) {
            return false;
        }
        AnimalConfig big = defaultsFor(AnimalType.PIG);
        scale = big.scale;
        carryHeight = big.carryHeight;
        carryForwardDistance = big.carryForwardDistance;
        grabHalfWidth = big.grabHalfWidth;
        grabHalfHeight = big.grabHalfHeight;
        grabCentreHeight = big.grabCentreHeight;
        sizeVersion = 1;
        return true;
    }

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
        speedBurstCooldownSeconds = clamp(speedBurstCooldownSeconds, 0.0, 120.0);
        speedBurstDurationSeconds = clamp(speedBurstDurationSeconds, 0.1, 30.0);
        eggCooldownSeconds = clamp(eggCooldownSeconds, 0.0, 120.0);
        eggRange = clamp(eggRange, 1.0, 64.0);
        eggBlindSeconds = clamp(eggBlindSeconds, 0.1, 30.0);
        flutterFallSpeed = clamp(flutterFallSpeed, 0.1, 10.0);
        glideSpeed = clamp(glideSpeed, 0.0, 20.0);
        flutterGlideSpeed = clamp(flutterGlideSpeed, 0.0, 40.0);
        flutterDiveSpeed = clamp(flutterDiveSpeed, 0.0, 60.0);
        flutterTerminalVelocity = clamp(flutterTerminalVelocity, -20.0, -0.1);
        flutterDiveTerminalVelocity = clamp(flutterDiveTerminalVelocity, -40.0, -0.1);
        flutterFallSpeedMultiplier = clamp(flutterFallSpeedMultiplier, 0.1, 50.0);
        flutterHorizontalSpeedMultiplier = clamp(flutterHorizontalSpeedMultiplier, 0.0, 5.0);
        flutterDiveFallSpeedMultiplier = clamp(flutterDiveFallSpeedMultiplier, 0.1, 50.0);
        flutterDiveHorizontalSpeedMultiplier = clamp(flutterDiveHorizontalSpeedMultiplier, 0.0, 5.0);
        flutterEnergyClimbRate = clamp(flutterEnergyClimbRate, 0.0, 200.0);
        flutterDiveSpeedToEnergyRatio = clamp(flutterDiveSpeedToEnergyRatio, 0.1, 50.0);
        flutterHoldDelaySeconds = clamp(flutterHoldDelaySeconds, 0.0, 2.0);
        flutterSoundVolume = clamp(flutterSoundVolume, 0.0, 2.0);
        flutterSoundPitch = clamp(flutterSoundPitch, 0.25, 2.0);
        flutterSoundIntervalSeconds = clamp(flutterSoundIntervalSeconds, 0.15, 5.0);
        flutterSoundId = flutterSoundId == null ? "" : flutterSoundId.trim();
        doubleJumpVelocity = clamp(doubleJumpVelocity, 1.0, 20.0);
        doubleJumpTakeoffDelaySeconds = clamp(doubleJumpTakeoffDelaySeconds, 0.0, 1.0);
        doubleJumpBufferSeconds = clamp(doubleJumpBufferSeconds, 0.0, 1.0);
        spinCooldownSeconds = clamp(spinCooldownSeconds, 0.0, 120.0);
        spinRadius = clamp(spinRadius, 0.5, 10.0);
        spinKnockback = clamp(spinKnockback, 0.0, 30.0);
        spinDurationSeconds = clamp(spinDurationSeconds, 0.2, 3.0);
        spinChargeCooldownSeconds = clamp(spinChargeCooldownSeconds, 0.0, 30.0);
        spinParticleIntervalSeconds = clamp(spinParticleIntervalSeconds, 0.0, 2.0);
        if (spinParticleSystemId == null) {
            spinParticleSystemId = "";
        }
        spinParticleSystemId = spinParticleSystemId.trim();
        if (spinParticleColor == null) {
            spinParticleColor = "";
        }
        spinParticleColor = spinParticleColor.trim();
        spinParticleRingColor = spinParticleRingColor == null
                ? "" : spinParticleRingColor.trim();
        spinParticleSoftRingColor = spinParticleSoftRingColor == null
                ? "" : spinParticleSoftRingColor.trim();
        spinParticleSparkColor = spinParticleSparkColor == null
                ? "" : spinParticleSparkColor.trim();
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
