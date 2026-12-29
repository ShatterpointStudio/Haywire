package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.server.core.asset.type.itemanimation.config.ItemPlayerAnimations;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.modules.splitvelocity.VelocityConfig;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.config.AnimalConfig;
import com.shatterpointstudio.haywire.game.AimMath;
import com.shatterpointstudio.haywire.game.AnimalType;
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.game.PenManager;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

// ChickenAbilities — the chicken kit (Alayna, 2026-12-26).
// =========================================================
// Q 360 spin attack, E speed burst, R egg bomb blind,
// passive double jump + hold-space flutter/glide while
// falling, small hitbox (asset-side, see
// Haywire_Chicken_Small). Keys are rebindable server input
// actions Haywire_Ability1/2/3 defaulting Q/E/R like the
// dagger keys bottom-right in her screenshot.
//
// FREE ONLY: every ability refuses while carried, penned,
// escaped, in the lobby, or for any non-chicken. Dummies get
// no abilities. Cooldowns live in chicken.json.
//
// MECHANISMS (verified in the 0.8.3 JAR):
// - Speed burst: entity effect HorizontalSpeedMultiplier 1.6
//   (Haywire_Chicken_SpeedBurst), same path as farmer speed.
// - Double jump / flutter: Velocity.addInstruction sends a
//   ChangeVelocity instruction to the client
//   (PlayerVelocityInstructionSystem). Set replaces velocity.
//   Airborne/jumping read from MovementStatesComponent
//   (onGround/jumping/falling fields). Whether the client
//   reports a second mid-air jump press as jumping=true is
//   UNVERIFIED live — first test decides; log lines mark it.
// - Spin (Q): Alayna tested holding a battle axe as a
//   chicken live (2026-12-26) — its whirlwind spin clip
//   transfers to chicken bones and looks right. The clip
//   lives in the vanilla "Battleaxe" ItemPlayerAnimations
//   set (PlayerAnimationsId on every battleaxe item; the
//   signature attack is Whirlwind). Haywire reads that
//   set's real animation names from the asset map at
//   runtime, picks the whirlwind/spin entry, and plays it
//   directly on AnimationSlot.Action — the same direct
//   play the farmer hold pose uses, so NO axe item is
//   given or shown. Only if the set/clip is missing does
//   it fall back to flap + server body-yaw turn. Farmer
//   inside SpinRadius gets a velocity knockback away+up.
// - Egg: aim ray (AimMath, same as grab) against the farmer
//   box within EggRange. Instant hit, no travelling visual:
//   ProjectileConfig asset format is unproven and a guessed
//   asset risks the boot-validation shutdown class. Blind =
//   egg splat HUD on the farmer for EggBlindSeconds.
public final class ChickenAbilities {

    static final String SPEED_BURST_EFFECT = "Haywire_Chicken_SpeedBurst";

    private final HaywireGame game;
    private final WorldBridge bridge;
    private final Consumer<String> log;

    private static final class State {
        long burstReadyAtMs;
        long burstEndsAtMs;
        long eggReadyAtMs;
        long spinReadyAtMs;
        boolean spinCharged;
        long spinEndsAtMs;
        long spinStartedAtMs;
        float spinStartYaw;
        boolean spinYawKnown;
        boolean airborne;
        boolean doubleJumpUsed;
        boolean wasJumping;
        long airborneSinceMs;
        long lastHudMs;
        long qErrorStartMs;
        long eErrorStartMs;
        long rErrorStartMs;
        long qChargeAnimStartMs;
        long qDepleteAnimStartMs;
    }

    private final Map<String, State> states = new HashMap<>();
    private long eggBlindEndsAtMs;
    private boolean eggBlindShown;
    private int velocityLogged;
    private boolean spinAnimationLogged;

    ChickenAbilities(HaywireGame game, WorldBridge bridge, Consumer<String> log) {
        this.game = game;
        this.bridge = bridge;
        this.log = log;
    }

    // Pure cooldown maths, harness-tested.
    public static long remainingSeconds(long readyAtMs, long nowMs) {
        if (readyAtMs <= nowMs) return 0;
        return (readyAtMs - nowMs + 999) / 1000;
    }

    static boolean isFreeChicken(HaywireGame game, String playerId) {
        if (game == null || playerId == null || game.isDummy(playerId)) return false;
        GameState state = game.getState();
        if (state != GameState.SCRAMBLE && state != GameState.PLAYING) return false;
        if (!game.getAnimalIds().contains(playerId)) return false;
        if (game.animalTypeOf(playerId) != AnimalType.CHICKEN) return false;
        return game.getPenManager().stateOf(playerId) == PenManager.AnimalState.FREE;
    }

    private AnimalConfig config() {
        return game.animalConfig(AnimalType.CHICKEN.id());
    }

    private State state(String playerId) {
        return states.computeIfAbsent(playerId, id -> new State());
    }

    // E — speed burst.
    void ability2(String playerId) {
        if (!isFreeChicken(game, playerId)) return;
        long now = System.currentTimeMillis();
        State state = state(playerId);
        if (now < state.burstReadyAtMs) { flashError(playerId, state, now, 2); return; }
        AnimalConfig config = config();
        state.burstReadyAtMs = now + (long) (config.speedBurstCooldownSeconds * 1000);
        state.burstEndsAtMs = now + (long) (config.speedBurstDurationSeconds * 1000);
        bridge.applyEffect(playerId, SPEED_BURST_EFFECT);
        log.accept("Haywire chicken: speed burst for " + playerId);
        updateHud(playerId, now, true);
    }

    // R — egg bomb: aim at the farmer within EggRange.
    void ability3(String playerId) {
        if (!isFreeChicken(game, playerId)) return;
        long now = System.currentTimeMillis();
        State state = state(playerId);
        if (now < state.eggReadyAtMs) { flashError(playerId, state, now, 3); return; }
        String farmerId = game.getFarmerId();
        if (farmerId == null || game.isDummy(farmerId)) {
            // Solo test: no real farmer to blind. Say so once
            // per press instead of silently eating the cooldown.
            PlayerRef ref = bridge.playerRefOf(playerId);
            if (ref != null) bridge.sendChat(ref,
                    "Haywire: egg bomb needs a real farmer to blind (dummy farmer cannot be blinded).");
            return;
        }
        PlayerRef chickenRef = bridge.playerRefOf(playerId);
        PlayerRef farmerRef = bridge.playerRefOf(farmerId);
        if (chickenRef == null || farmerRef == null) return;
        Universe universe = Universe.get();
        if (universe == null) return;
        World world = universe.getWorld(chickenRef.getWorldUuid());
        if (world == null) return;
        AnimalConfig config = config();
        state.eggReadyAtMs = now + (long) (config.eggCooldownSeconds * 1000);
        bridge.safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = chickenRef.getReference();
                if (ref == null || !ref.isValid()) return;
                Store<EntityStore> store = ref.getStore();
                TransformComponent transform = store.getComponent(ref,
                        TransformComponent.getComponentType());
                HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
                if (transform == null || head == null) return;
                org.joml.Vector3d feet = transform.getPosition();
                org.joml.Vector3d look = head.getDirection();
                org.joml.Vector3d farmerFeet = farmerRef.getTransform().getPosition();
                double hit = AimMath.rayBoxHit(feet.x(), feet.y() + 0.6, feet.z(),
                        look.x(), look.y(), look.z(),
                        farmerFeet.x(), farmerFeet.y() + 0.9, farmerFeet.z(),
                        0.45, 0.95, 0.45, config.eggRange);
                if (hit >= 0) {
                    eggBlindEndsAtMs = System.currentTimeMillis()
                            + (long) (config.eggBlindSeconds * 1000);
                    eggBlindShown = true;
                    bridge.withHud(farmerRef, HaywireHud::showEggSplat);
                    bridge.sendChat(farmerRef, "Haywire: a chicken egged you! Egg on your face!");
                    bridge.sendChat(chickenRef, "Haywire: egg hit! Farmer blinded.");
                    log.accept("Haywire chicken: egg hit farmer at " + hit + " blocks");
                } else {
                    bridge.sendChat(chickenRef, "Haywire: egg missed — aim at the farmer.");
                    log.accept("Haywire chicken: egg missed");
                }
            } catch (RuntimeException error) {
                log.accept("Haywire chicken: egg failed: " + error);
            }
        });
        updateHud(playerId, now, true);
    }

    // Q — 360 spin attack: battleaxe whirlwind clip on the
    // chicken (no axe shown), farmer in radius knocked
    // back. Free chickens only; needs a task-earned charge.
    void ability1(String playerId) {
        if (!isFreeChicken(game, playerId)) return;
        long now = System.currentTimeMillis();
        State state = state(playerId);
        if (now < state.spinReadyAtMs) { flashError(playerId, state, now, 1); return; }
        if (!state.spinCharged) {
            flashError(playerId, state, now, 1);
            PlayerRef ref = bridge.playerRefOf(playerId);
            if (ref != null) bridge.sendChat(ref,
                    "Haywire: no spin charge — complete a task station to earn one.");
            return;
        }
        state.spinCharged = false;
        state.qChargeAnimStartMs = 0;
        state.qDepleteAnimStartMs = now; // vanilla deplete animation on use
        AnimalConfig config = config();
        state.spinReadyAtMs = now + (long) (config.spinChargeCooldownSeconds * 1000);
        state.spinStartedAtMs = now;
        state.spinEndsAtMs = now + (long) (config.spinDurationSeconds * 1000);
        state.spinYawKnown = false;
        log.accept("Haywire chicken: spin attack for " + playerId);
        PlayerRef chickenRef = bridge.playerRefOf(playerId);
        if (chickenRef != null) {
            Universe universe = Universe.get();
            World world = universe == null ? null
                    : universe.getWorld(chickenRef.getWorldUuid());
            if (world != null) {
                bridge.safeExecute(world, () -> spinInWorld(playerId, chickenRef, state));
            }
        }
        updateHud(playerId, now, true);
    }

    // Completing a task station earns one spin charge
    // (Alayna). Cap one; start of match = no charge (state
    // defaults false, clearAll forgets). Chickens only.
    void grantSpinCharge(String playerId) {
        if (playerId == null || game.isDummy(playerId)) return;
        if (game.animalTypeOf(playerId) != AnimalType.CHICKEN) return;
        if (!game.getAnimalIds().contains(playerId)) return;
        State state = state(playerId);
        boolean already = state.spinCharged;
        state.spinCharged = true;
        if (!already) state.qChargeAnimStartMs = System.currentTimeMillis();
        PlayerRef ref = bridge.playerRefOf(playerId);
        if (ref != null) bridge.sendChat(ref, already
                ? "Haywire: spin charge already held (max one)."
                : "Haywire: spin charged! Press Q to spin-attack.");
        log.accept("Haywire chicken: spin charge granted to " + playerId);
        updateHud(playerId, System.currentTimeMillis(), true);
    }

    // Runs on the farm world thread: play the battleaxe
    // whirlwind clip on the chicken (no axe shown), knock
    // the farmer back if inside SpinRadius.
    private void spinInWorld(String playerId, PlayerRef chickenRef, State state) {
        try {
            Ref<EntityStore> ref = chickenRef.getReference();
            if (ref == null || !ref.isValid()) return;
            Store<EntityStore> store = ref.getStore();
            TransformComponent transform = store.getComponent(ref,
                    TransformComponent.getComponentType());
            boolean axeClipPlayed = playBattleaxeSpin(ref, store);
            if (!axeClipPlayed) {
                // Fallback only: flap + server body-yaw turn.
                if (transform != null) {
                    state.spinStartYaw = transform.getRotation().yaw();
                    state.spinYawKnown = true;
                }
                ModelComponent model = store.getComponent(ref,
                        ModelComponent.getComponentType());
                if (model != null && model.getModel() != null) {
                    String flap = chooseFlapSet(model.getModel().getAnimationSetMap().keySet());
                    if (flap != null) {
                        AnimationUtils.playAnimation(ref, AnimationSlot.Action, flap, true, store);
                    }
                }
            }
            String farmerId = game.getFarmerId();
            if (farmerId == null || game.isDummy(farmerId) || transform == null) return;
            PlayerRef farmerRef = bridge.playerRefOf(farmerId);
            if (farmerRef == null) return;
            org.joml.Vector3d chickenPos = transform.getPosition();
            org.joml.Vector3d farmerPos = farmerRef.getTransform().getPosition();
            double dx = farmerPos.x() - chickenPos.x();
            double dz = farmerPos.z() - chickenPos.z();
            double dy = farmerPos.y() - chickenPos.y();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            AnimalConfig config = config();
            if (distance > config.spinRadius) return;
            double horizontal = Math.hypot(dx, dz);
            double kx = horizontal > 0.01 ? dx / horizontal * config.spinKnockback : 0;
            double kz = horizontal > 0.01 ? dz / horizontal * config.spinKnockback : config.spinKnockback;
            Ref<EntityStore> farmerEntity = farmerRef.getReference();
            if (farmerEntity == null || !farmerEntity.isValid()) return;
            setVelocity(store, farmerEntity, kx, 5.0, kz);
            bridge.sendChat(farmerRef, "Haywire: a chicken spin-attacked you!");
            bridge.sendChat(chickenRef, "Haywire: spin hit! Farmer knocked back.");
            log.accept("Haywire chicken: spin knocked farmer back at " + distance + " blocks");
        } catch (RuntimeException error) {
            log.accept("Haywire chicken: spin failed: " + error);
        }
    }

    // Play the vanilla battleaxe whirlwind clip directly on
    // the chicken's Action slot. No item is given, so no axe
    // renders — only the animation packet, exactly like the
    // farmer hold pose. The clip name is chosen from the
    // Battleaxe set's REAL animation names (asset map), never
    // guessed; the full list + choice log once. Returns
    // false if the set or a whirlwind/spin clip is missing,
    // so the caller can fall back to flap + yaw turn.
    private boolean playBattleaxeSpin(Ref<EntityStore> ref, Store<EntityStore> store) {
        try {
            ItemPlayerAnimations battleaxe =
                    ItemPlayerAnimations.getAssetMap().getAsset("Battleaxe");
            if (battleaxe == null || battleaxe.getAnimations() == null) {
                if (!spinAnimationLogged) {
                    spinAnimationLogged = true;
                    log.accept("Haywire chicken: Battleaxe animation set not found; "
                            + "spin falls back to flap + yaw turn.");
                }
                return false;
            }
            java.util.Set<String> names = battleaxe.getAnimations().keySet();
            String clip = chooseBattleaxeSpinAnimation(names);
            if (!spinAnimationLogged) {
                spinAnimationLogged = true;
                log.accept("Haywire chicken: Battleaxe animations " + names
                        + " — spin clip chosen: " + clip);
            }
            if (clip == null) return false;
            AnimationUtils.playAnimation(ref, AnimationSlot.Action,
                    "Battleaxe", clip, true, store);
            return true;
        } catch (RuntimeException error) {
            log.accept("Haywire chicken: battleaxe spin clip failed: " + error
                    + " — falling back to flap + yaw turn.");
            return false;
        }
    }

    // Whirlwind/spin entry from the Battleaxe set's real
    // animation names. Exact known shapes first, then any
    // name containing Whirlwind, then any containing Spin.
    // Pure, harness-tested.
    public static String chooseBattleaxeSpinAnimation(java.util.Set<String> names) {
        if (names == null) return null;
        for (String wanted : new String[]{"Signature_Whirlwind", "Whirlwind",
                "Signature_Spin", "Spin", "Whirlwind_Spin"}) {
            if (names.contains(wanted)) return wanted;
        }
        for (String name : names) {
            if (name != null && name.toLowerCase(java.util.Locale.ROOT).contains("whirlwind")) {
                return name;
            }
        }
        for (String name : names) {
            if (name != null && name.toLowerCase(java.util.Locale.ROOT).contains("spin")) {
                return name;
            }
        }
        return null;
    }

    // Chicken flap set for the spin fallback, from the model's real
    // set names — never a guessed id.
    public static String chooseFlapSet(java.util.Set<String> setNames) {
        if (setNames == null) return null;
        for (String wanted : new String[]{"FlyIdle", "FleePAssive", "Flee", "RunPassive"}) {
            if (setNames.contains(wanted)) return wanted;
        }
        for (String name : setNames) {
            if (name != null && name.contains("Fly")) return name;
        }
        return null;
    }

    // Spin yaw at a moment: start yaw + one full turn spread
    // over the duration. Pure, harness-tested.
    public static float spinYaw(float startYaw, long startedAtMs, long endsAtMs, long nowMs) {
        if (endsAtMs <= startedAtMs) return startYaw;
        double progress = Math.min(1.0, Math.max(0.0,
                (double) (nowMs - startedAtMs) / (endsAtMs - startedAtMs)));
        return (float) (startYaw + progress * Math.PI * 2);
    }

    // Fast tick (25 ms from carryTick, scramble+playing).
    void tick() {
        long now = System.currentTimeMillis();
        if (eggBlindShown && now >= eggBlindEndsAtMs) {
            eggBlindShown = false;
            String farmerId = game.getFarmerId();
            PlayerRef farmerRef = farmerId == null ? null : bridge.playerRefOf(farmerId);
            if (farmerRef != null) bridge.withHud(farmerRef, HaywireHud::hideEggSplat);
        }
        for (PlayerRef playerRef : bridge.matchPlayerRefs()) {
            String playerId = playerRef.getUuid().toString();
            if (!isFreeChicken(game, playerId)) {
                State state = states.get(playerId);
                if (state != null && state.burstEndsAtMs > 0 && now >= state.burstEndsAtMs) {
                    state.burstEndsAtMs = 0;
                    bridge.removeEffect(playerId, SPEED_BURST_EFFECT);
                }
                continue;
            }
            State state = state(playerId);
            if (state.burstEndsAtMs > 0 && now >= state.burstEndsAtMs) {
                state.burstEndsAtMs = 0;
                bridge.removeEffect(playerId, SPEED_BURST_EFFECT);
            }
            updateHud(playerId, now, false);
            pollMovement(playerRef, playerId, state, now);
        }
    }

    private void pollMovement(PlayerRef playerRef, String playerId, State state, long now) {
        Universe universe = Universe.get();
        if (universe == null) return;
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) return;
        bridge.safeExecute(world, () -> {
            try {
                if (!isFreeChicken(game, playerId)) return;
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid()) return;
                Store<EntityStore> store = ref.getStore();
                MovementStatesComponent movement = store.getComponent(ref,
                        MovementStatesComponent.getComponentType());
                if (movement == null || movement.getMovementStates() == null) return;
                var statesNow = movement.getMovementStates();
                long tickNow = System.currentTimeMillis();
                if (statesNow.onGround) {
                    state.airborne = false;
                    state.doubleJumpUsed = false;
                    state.wasJumping = statesNow.jumping;
                    return;
                }
                if (!state.airborne) {
                    state.airborne = true;
                    state.airborneSinceMs = tickNow;
                }
                // Double jump: a fresh jumping edge mid-air,
                // at least 300 ms after leaving the ground (so
                // the first jump itself never counts).
                boolean jumpEdge = statesNow.jumping && !state.wasJumping;
                state.wasJumping = statesNow.jumping;
                if (jumpEdge && !state.doubleJumpUsed
                        && tickNow - state.airborneSinceMs > 300) {
                    state.doubleJumpUsed = true;
                    setVelocity(store, ref, null, config().doubleJumpVelocity, null);
                    log.accept("Haywire chicken: double jump for " + playerId);
                    return;
                }
                // Spin: one full body turn over the duration,
                // ending back at the start yaw.
                if (state.spinYawKnown && tickNow < state.spinEndsAtMs) {
                    TransformComponent transform = store.getComponent(ref,
                            TransformComponent.getComponentType());
                    if (transform != null) {
                        float yaw = spinYaw(state.spinStartYaw,
                                state.spinStartedAtMs, state.spinEndsAtMs, tickNow);
                        var rotation = transform.getRotation();
                        transform.setRotation(new com.hypixel.hytale.math.vector.Rotation3f(
                                rotation.pitch(), yaw, rotation.roll()));
                    }
                }
                // Flutter/glide PASSIVE (Alayna): hold space
                // while falling — cap the fall, push along look.
                if (statesNow.jumping && statesNow.falling
                        && tickNow - state.airborneSinceMs > 300) {
                    HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
                    double glideX = 0;
                    double glideZ = 0;
                    if (head != null) {
                        org.joml.Vector3d look = head.getDirection();
                        double horizontal = Math.hypot(look.x(), look.z());
                        if (horizontal > 0.01) {
                            glideX = look.x() / horizontal * config().glideSpeed;
                            glideZ = look.z() / horizontal * config().glideSpeed;
                        }
                    }
                    setVelocity(store, ref, glideX, -config().flutterFallSpeed, glideZ);
                }
            } catch (RuntimeException error) {
                if (velocityLogged < 3) {
                    velocityLogged++;
                    log.accept("Haywire chicken: movement poll failed: " + error);
                }
            }
        });
    }

    // Set velocity, preserving any axis passed as null from
    // the client's current velocity.
    private void setVelocity(Store<EntityStore> store, Ref<EntityStore> ref,
                             Double x, double y, Double z) {
        Velocity velocity = store.getComponent(ref, Velocity.getComponentType());
        if (velocity == null) return;
        org.joml.Vector3d client = velocity.getClientVelocity();
        double vx = x != null ? x : (client != null ? client.x() : 0);
        double vz = z != null ? z : (client != null ? client.z() : 0);
        velocity.addInstruction(new org.joml.Vector3d(vx, y, vz),
                new VelocityConfig(), ChangeVelocityType.Set);
        if (velocityLogged < 3) {
            velocityLogged++;
            log.accept("Haywire chicken: velocity instruction sent ("
                    + vx + ", " + y + ", " + vz + ")");
        }
    }

    // Fraction of cooldown still remaining, 1 just used
    // draining to 0 ready — native Ability.ui #Cooldown
    // ProgressBar Value.
    private static float cooldownFraction(long readyAtMs, long now,
                                          double totalSeconds) {
        if (totalSeconds <= 0 || readyAtMs <= now) return 0.0f;
        double fraction = (readyAtMs - now) / (totalSeconds * 1000.0);
        return (float) Math.max(0.0, Math.min(1.0, fraction));
    }

    // Native error flash fades in and out over ~500ms
    // (Ability.ui @ErrorSoundIntervalS 0.5); alpha is a
    // sine ramp, HUD tick drives it.
    private static final long ERROR_FLASH_MS = 500;
    private static final long CHARGE_ANIM_MS = 700;

    private static float errorAlpha(long startMs, long now) {
        if (startMs <= 0 || now - startMs >= ERROR_FLASH_MS) return 0.0f;
        return (float) Math.sin(Math.PI * (now - startMs) / (double) ERROR_FLASH_MS);
    }

    private void flashError(String playerId, State state, long now, int slot) {
        if (slot == 1) state.qErrorStartMs = now;
        else if (slot == 2) state.eErrorStartMs = now;
        else state.rErrorStartMs = now;
        updateHud(playerId, now, true);
    }

    private void updateHud(String playerId, long now, boolean force) {
        State state = state(playerId);
        boolean animating = errorAlpha(state.qErrorStartMs, now) > 0
                || errorAlpha(state.eErrorStartMs, now) > 0
                || errorAlpha(state.rErrorStartMs, now) > 0
                || (state.qChargeAnimStartMs > 0
                    && now - state.qChargeAnimStartMs < CHARGE_ANIM_MS + 100)
                || (state.qDepleteAnimStartMs > 0
                    && now - state.qDepleteAnimStartMs < CHARGE_ANIM_MS + 100);
        if (!force && now - state.lastHudMs < (animating ? 25 : 250)) return;
        state.lastHudMs = now;
        long burst = remainingSeconds(state.burstReadyAtMs, now);
        long egg = remainingSeconds(state.eggReadyAtMs, now);
        long spin = remainingSeconds(state.spinReadyAtMs, now);
        // Vanilla-style overlay: icon only, seconds while
        // cooling down, empty when ready / dimmed no-charge.
        String qState = spin > 0 ? Long.toString(spin) : "";
        boolean qReady = spin == 0 && state.spinCharged;
        String eState = burst == 0 ? "" : Long.toString(burst);
        String rState = egg == 0 ? "" : Long.toString(egg);
        float eCooldown = cooldownFraction(state.burstReadyAtMs, now,
                config().speedBurstCooldownSeconds);
        float rCooldown = cooldownFraction(state.eggReadyAtMs, now,
                config().eggCooldownSeconds);
        PlayerRef ref = bridge.playerRefOf(playerId);
        float qChargeAnim = state.qChargeAnimStartMs > 0
                && now - state.qChargeAnimStartMs < CHARGE_ANIM_MS
                ? (now - state.qChargeAnimStartMs) / (float) CHARGE_ANIM_MS : -1.0f;
        float qDepleteAnim = state.qDepleteAnimStartMs > 0
                && now - state.qDepleteAnimStartMs < CHARGE_ANIM_MS
                ? (now - state.qDepleteAnimStartMs) / (float) CHARGE_ANIM_MS : -1.0f;
        if (ref != null) bridge.withHud(ref, hud -> hud.showAbilities(
                qState, qReady, errorAlpha(state.qErrorStartMs, now), qChargeAnim, qDepleteAnim,
                eState, burst == 0, eCooldown, errorAlpha(state.eErrorStartMs, now),
                rState, egg == 0, rCooldown, errorAlpha(state.rErrorStartMs, now)));
    }

    // Match end / shutdown: strip burst, hide HUDs, forget.
    void clearAll() {
        for (String playerId : states.keySet()) {
            bridge.removeEffect(playerId, SPEED_BURST_EFFECT);
            PlayerRef ref = bridge.playerRefOf(playerId);
            if (ref != null) bridge.withHud(ref, HaywireHud::hideAbilities);
        }
        states.clear();
        if (eggBlindShown) {
            eggBlindShown = false;
            String farmerId = game.getFarmerId();
            PlayerRef farmerRef = farmerId == null ? null : bridge.playerRefOf(farmerId);
            if (farmerRef != null) bridge.withHud(farmerRef, HaywireHud::hideEggSplat);
        }
    }
}
