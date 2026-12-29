package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.server.core.asset.type.itemanimation.config.ItemPlayerAnimations;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.modules.splitvelocity.VelocityConfig;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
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
//   The press itself comes from the Haywire_Jump input
//   action (Space Started event, same proven path as
//   Q/E/R) — NOT from polling MovementStates.jumping,
//   which ate presses: the old 300ms gate consumed the
//   jumping edge, so an early second press was lost, and
//   poll timing made the rest inconsistent (Alayna
//   2026-12-28). Mechanism follows the reference
//   Double-Jump mod (mechanism only, no code/assets): a
//   ground press only starts a short takeoff delay
//   (theirs 0.15s), an air press after it jumps, landing
//   resets. Ours also buffers a press inside the delay
//   so it fires the moment the delay ends. The poll now
//   only tracks grounded/airborne and runs flutter.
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
        long spinNextParticleMs;
        long spinNextClipMs;
        boolean spinAnimationStopped;
        boolean spinHitDone;
        float spinStartYaw;
        boolean spinYawKnown;
        boolean airborne;
        boolean doubleJumpUsed;
        boolean wasJumping;
        long airborneSinceMs;
        boolean jumpHeld;
        long bufferedJumpAtMs;
        long doubleJumpAtMs;
        long lastFlutterAtMs;
        long flutterHoldSinceMs;
        long flutterActiveSinceMs;
        long lastFlutterSoundAtMs;
        // Wall check sample: where flutter last saw the
        // chicken actually move (see pollMovement).
        double flutterSampleX;
        double flutterSampleZ;
        long flutterSampleAtMs;
        // Exact scrap-glider flutter (2026-12-29): the
        // client gliding state is toggled on/off and the
        // held Haywire_ChickenGlider (parent Glider_Scrap)
        // supplies vanilla physics. Slot bookkeeping so
        // her previous hotbar slot/stack is restored.
        boolean gliderOn;
        boolean gliderLogged;
        long gliderStartedAtMs;
        short gliderSlot = -1;
        byte gliderPrevSlot;
        long lastGroundPressAtMs;
        long lastHudMs;
        // Simplified ability animation (2026-12-28):
        // simulating vanilla's client tween server-side
        // at 40Hz read slow and choppy with an end
        // stutter, so Q is one short gauge sweep and the
        // error flash is a smooth red pulse.
        float qGauge;        // 0 empty .. 1 charged
        float qGaugeFrom;
        float qGaugeTo;
        long qGaugeStartMs;
        // Colored-background fade-out alpha (deplete):
        // decays at vanilla's disc crossfade rate
        // (5/s, from the client binary) instead of
        // tracking the fast gauge sweep, which cut
        // the gold off early (2026-12-28).
        float qFadeAlpha;
        long qFadeLastMs;
        final long[] errStartMs = new long[3];
        boolean wasAnimating;
    }

    private final Map<String, State> states = new HashMap<>();
    private long eggBlindEndsAtMs;
    private boolean eggBlindShown;
    private int velocityLogged;
    private boolean spinAnimationLogged;
    private java.util.List<String> spinParticleIds;
    private boolean spinParticlesLogged;
    private String flutterSoundLoggedId;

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
        setQEnergy(state, 0.0f, now); // deplete sweep on use
        AnimalConfig config = config();
        state.spinReadyAtMs = now + (long) (config.spinChargeCooldownSeconds * 1000);
        state.spinStartedAtMs = now;
        state.spinEndsAtMs = now + (long) (config.spinDurationSeconds * 1000);
        state.spinNextParticleMs = now + 145;
        state.spinNextClipMs = now + 145;
        state.spinAnimationStopped = false;
        state.spinHitDone = false;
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
        if (!already) setQEnergy(state, 1.0f, System.currentTimeMillis());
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
            boolean axeClipPlayed = runVanillaWhirlwind(ref, store);
            // Log 2026-12-28 proved the chain queues
            // (originalItem=none, held axe in memory,
            // vars=null) yet renders nothing: chain
            // effects are client-simulated against the
            // synced held slot, which is empty on the
            // chicken, so the client never plays them.
            // Direct AnimationUtils play IS proven on
            // the morph, so drive the exact vanilla
            // clips at the exact chain timings alongside
            // the chain: WhirlwindCharging windup now,
            // WhirlwindChargedSpin + particles every
            // 87ms repeat in spinTick, WhirlwindCharged
            // at the end.
            boolean directPlayed = playBattleaxeClip(ref, store,
                    "WhirlwindCharging");
            if (!directPlayed) axeClipPlayed = playBattleaxeSpin(ref, store);
            else axeClipPlayed = true;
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
            state.spinHitDone = true;
            setVelocity(store, farmerEntity, kx, 5.0, kz);
            bridge.sendChat(farmerRef, "Haywire: a chicken spin-attacked you!");
            bridge.sendChat(chickenRef, "Haywire: spin hit! Farmer knocked back.");
            log.accept("Haywire chicken: spin knocked farmer back at " + distance + " blocks");
        } catch (RuntimeException error) {
            log.accept("Haywire chicken: spin failed: " + error);
        }
    }

    // While spinning: knockback check only. Particles
    // spawn ONCE at spin start, exactly like vanilla —
    // the Battleaxe_Whirlwind effect applies its particle
    // system once and the system's own lifeSpan runs the
    // whole channel. Re-spawning every 0.15s stacked ~12
    // systems whose tails persisted after the spin
    // (Alayna, twice). The clip likewise plays once: it
    // is one ~2s channel clip, not a loop to restart.
    private void spinTick(PlayerRef playerRef, String playerId,
                          State state, long now) {
        boolean clipDue = now >= state.spinNextClipMs;
        if (state.spinHitDone && !clipDue) return;
        Universe universe = Universe.get();
        World world = universe == null ? null
                : universe.getWorld(playerRef.getWorldUuid());
        if (world == null) return;
        bridge.safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid()) return;
                Store<EntityStore> store = ref.getStore();
                TransformComponent transform = store.getComponent(ref,
                        TransformComponent.getComponentType());
                long tickNow = System.currentTimeMillis();
                // Exact vanilla repeat: WhirlwindChargedSpin
                // segment + whirlwind particles every 87ms
                // after the 145ms windup (Weapons.zip).
                if (tickNow >= state.spinNextClipMs
                        && tickNow < state.spinEndsAtMs) {
                    playBattleaxeClip(ref, store, "WhirlwindChargedSpin");
                    spawnSpinParticles(world, store, transform);
                    while (state.spinNextClipMs <= tickNow) {
                        state.spinNextClipMs += 87;
                    }
                    state.spinNextParticleMs = state.spinNextClipMs;
                }
                if (!state.spinHitDone && transform != null) {
                    spinKnockback(playerId, playerRef, state, transform, store);
                }
            } catch (RuntimeException error) {
                log.accept("Haywire chicken: spin tick failed: " + error);
            }
        });
    }

    // Spin end: exact vanilla end clip once.
    private void spinEnd(PlayerRef playerRef, State state) {
        Universe universe = Universe.get();
        World world = universe == null ? null
                : universe.getWorld(playerRef.getWorldUuid());
        if (world == null) return;
        bridge.safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid()) return;
                playBattleaxeClip(ref, ref.getStore(), "WhirlwindCharged");
            } catch (RuntimeException error) {
                log.accept("Haywire chicken: spin end failed: " + error);
            }
        });
    }

    // Farmer knockback if inside SpinRadius (once per spin).
    private void spinKnockback(String playerId, PlayerRef chickenRef,
                               State state, TransformComponent transform,
                               Store<EntityStore> store) {
        String farmerId = game.getFarmerId();
        if (farmerId == null || game.isDummy(farmerId)) return;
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
        double kz = horizontal > 0.01 ? dz / horizontal * config.spinKnockback
                : config.spinKnockback;
        Ref<EntityStore> farmerEntity = farmerRef.getReference();
        if (farmerEntity == null || !farmerEntity.isValid()) return;
        state.spinHitDone = true;
        setVelocity(store, farmerEntity, kx, 5.0, kz);
        bridge.sendChat(farmerRef, "Haywire: a chicken spin-attacked you!");
        bridge.sendChat(chickenRef, "Haywire: spin hit! Farmer knocked back.");
        log.accept("Haywire chicken: spin knocked farmer back at "
                + distance + " blocks");
    }


    // Exact vanilla axe copy: run the battleaxe Ability1
    // root interaction itself. Vanilla's chain owns the
    // animation looping/blending, Battleaxe_Whirlwind
    // effect, particles/trails, sounds and cleanup;
    // manually replaying its clip and spawning its particle
    // system separately never matched and left particles
    // behind (Alayna live, repeatedly). The context is
    // given a battleaxe stack + that item's interaction
    // vars in memory only — no axe is put in inventory or
    // shown. Same initChain/queueExecuteChain pattern as
    // vanilla RunRootInteractionEffect (0.8.3 JAR).
    private boolean runVanillaWhirlwind(Ref<EntityStore> ref,
                                        Store<EntityStore> store) {
        try {
            var root = com.hypixel.hytale.server.core.modules.interaction
                    .interaction.config.RootInteraction.getAssetMap()
                    .getAsset("Haywire_Chicken_Spin");
            var manager = store.getComponent(ref,
                    com.hypixel.hytale.server.core.modules.interaction
                            .InteractionModule.get()
                            .getInteractionManagerComponent());
            if (root == null || manager == null) {
                log.accept("Haywire chicken: vanilla whirlwind root/manager "
                        + "missing root=" + (root != null)
                        + " manager=" + (manager != null));
                return false;
            }
            if (!spinAnimationLogged) {
                spinAnimationLogged = true;
                log.accept("Haywire chicken: running "
                        + "Haywire_Chicken_Spin (Haywire copy, gates removed) "
                        + "interactions=" + java.util.Arrays.toString(
                                root.getInteractionIds()));
            }
            var context = com.hypixel.hytale.server.core.entity
                    .InteractionContext.forInteraction(manager, ref,
                            com.hypixel.hytale.protocol.InteractionType.Ability1,
                            store);
            // No axe interaction vars: Replace steps must
            // use the Haywire copy defaults, not axe vars
            // pointing back at vanilla interactions. The
            // copied effects pin ItemPlayerAnimationsId
            // Battleaxe, because the client otherwise
            // resolves ItemAnimationId against the item
            // actually in hand (not this in-memory stack)
            // and the chicken holds no axe — no animation
            // rendered live. Particles likewise dropped
            // their Hip/Handle node targets, which the
            // chicken morph does not have.
            context.setHeldItem(new com.hypixel.hytale.server.core
                    .inventory.ItemStack("Weapon_Battleaxe_Iron"));
            var chain = manager.initChain(
                    com.hypixel.hytale.protocol.InteractionType.Ability1,
                    context, root, false);
            manager.queueExecuteChain(chain);
            log.accept("Haywire chicken: spin chain queued root="
                    + root.getId()
                    + " originalItem=" + (context.getOriginalItemType() == null
                            ? "none" : context.getOriginalItemType().getId())
                    + " heldItem=" + context.getHeldItem()
                    + " vars=" + context.getInteractionVars());
            return true;
        } catch (RuntimeException error) {
            log.accept("Haywire chicken: vanilla whirlwind failed: " + error);
            return false;
        }
    }

    // The axe-swing particles: read the vanilla
    // Battleaxe_Whirlwind entity effect's own particle
    // systems from the asset map at runtime (never a
    // guessed id), cache the ids, log them once.
    private java.util.List<String> spinParticleIds() {
        if (spinParticleIds != null) return spinParticleIds;
        java.util.List<String> ids = new java.util.ArrayList<>();
        // Config-chosen system (colour/look swap): use it
        // alone when it really exists in the asset map,
        // otherwise fall back to vanilla below.
        String chosen = config().spinParticleSystemId;
        if (chosen != null && !chosen.isBlank()) {
            try {
                if (com.hypixel.hytale.server.core.asset.type.particle
                        .config.ParticleSystem.getAssetMap()
                        .getAsset(chosen) != null) {
                    ids.add(chosen);
                    spinParticleIds = ids;
                    log.accept("Haywire chicken: spin particles use "
                            + "configured system " + chosen);
                    return ids;
                }
                log.accept("Haywire chicken: SpinParticleSystemId '"
                        + chosen + "' not found; using Haywire "
                        + "spin particles");
            } catch (RuntimeException error) {
                log.accept("Haywire chicken: spin particle lookup "
                        + "failed: " + error);
            }
        }
        try {
            // Default: Haywire's exact renamed copy of the
            // vanilla whirlwind system (recolourable Color
            // values in Server/Particles/Haywire_Chicken_
            // Spin_*), verified in the asset map, never
            // spawned blind. Vanilla id is the fallback if
            // the copy failed to load.
            if (com.hypixel.hytale.server.core.asset.type.particle
                    .config.ParticleSystem.getAssetMap()
                    .getAsset("Haywire_Chicken_Spin") != null) {
                ids.add("Haywire_Chicken_Spin");
                spinParticleIds = ids;
                log.accept("Haywire chicken: spin particles use "
                        + "Haywire_Chicken_Spin (exact vanilla copy)");
                return ids;
            }
            if (com.hypixel.hytale.server.core.asset.type.particle
                    .config.ParticleSystem.getAssetMap()
                    .getAsset("Battleaxe_Signature_Whirlwind") != null) {
                ids.add("Battleaxe_Signature_Whirlwind");
            }
            var effect = com.hypixel.hytale.server.core.asset.type
                    .entityeffect.config.EntityEffect.getAssetMap()
                    .getAsset("Battleaxe_Whirlwind");
            if (effect != null && effect.getApplicationEffects() != null) {
                var packet = effect.getApplicationEffects().toPacket();
                if (packet.particles != null) {
                    for (var particle : packet.particles) {
                        if (particle != null && particle.systemId != null
                                && !ids.contains(particle.systemId)) {
                            ids.add(particle.systemId);
                        }
                    }
                }
            }
        } catch (RuntimeException error) {
            log.accept("Haywire chicken: spin particle lookup failed: " + error);
        }
        spinParticleIds = ids;
        if (!spinParticlesLogged) {
            spinParticlesLogged = true;
            // Exact lifeSpan per system (asset value, never
            // guessed) — proves the once-spawned system
            // dies with the ~2s channel.
            StringBuilder detail = new StringBuilder();
            for (String id : ids) {
                var system = com.hypixel.hytale.server.core.asset.type
                        .particle.config.ParticleSystem.getAssetMap()
                        .getAsset(id);
                detail.append(id).append(" lifeSpan=")
                        .append(system == null ? "?" : system.getLifeSpan())
                        .append("s; ");
            }
            log.accept("Haywire chicken: axe-swing particle systems "
                    + "spawned once per spin: " + detail
                    + (ids.isEmpty()
                            ? "none found, spin has no particles" : ""));
        }
        return ids;
    }

    // Spin particle colour (Alayna 2026-12-28): the
    // spawn packet's Color tint did NOT apply live
    // (set #754c2b, still vanilla blue/yellow), and the
    // copied interaction chain was also still spawning
    // the vanilla Battleaxe_Signature_Whirlwind system.
    // So the colour is baked directly into Haywire's
    // spawner assets as shades of #754c2b, the chain now
    // points at Haywire_Chicken_Spin, and no tint is
    // sent. Per-element SpinParticle*Color keys work for other
    // colours: at startup (before players join, so the
    // redefined spawners are what clients receive) each
    // frame colour in the three Haywire spawners is
    // rescaled from the baked brown to shades of the
    // configured colour, preserving the light/dark
    // gradient. ParticleAnimationFrame.color is
    // protected with no setter in 0.8.3 (javap), hence
    // reflection; any failure logs and leaves the baked
    // brown, never a crash. Returns true when done (or
    // nothing to do), false to retry later in start().
    private static boolean spinRecolourDone;

    public static boolean applySpinParticleColors(
            String ringHex, String softRingHex,
            String sparkHex, Consumer<String> log) {
        if (spinRecolourDone) return true;
        // Each element recolours independently from its
        // own baked shade (Alayna 2026-12-28).
        String[][] elements = {
            {"Haywire_Chicken_Spin_Spin", ringHex, "754c2b", "ring"},
            {"Haywire_Chicken_Spin_Spin_Soft", softRingHex, "71492a", "soft ring"},
            {"Haywire_Chicken_Spin_Sparks", sparkHex, "6c4628", "sparks"}};
        try {
            var map = com.hypixel.hytale.server.core.asset
                    .type.particle.config.ParticleSpawner
                    .getAssetMap();
            for (String[] element : elements) {
                if (map.getAsset(element[0]) == null) return false;
            }
            var colorField = com.hypixel.hytale.server.core
                    .asset.type.particle.config
                    .ParticleAnimationFrame.class
                    .getDeclaredField("color");
            colorField.setAccessible(true);
            for (String[] element : elements) {
                String digits = element[1] == null ? ""
                        : element[1].trim().replaceFirst("^#", "");
                int rgb;
                try {
                    if (digits.length() != 6) {
                        throw new NumberFormatException();
                    }
                    rgb = Integer.parseInt(digits, 16);
                } catch (NumberFormatException error) {
                    log.accept("Haywire chicken: spin "
                            + element[3] + " colour '"
                            + element[1] + "' is not #rrggbb; "
                            + "keeping baked #" + element[2]);
                    continue;
                }
                int baked = Integer.parseInt(element[2], 16);
                if (rgb == baked) continue;
                double baseLum = luminance(baked >> 16 & 0xff,
                        baked >> 8 & 0xff, baked & 0xff);
                var spawner = map.getAsset(element[0]);
                var particle = spawner.getParticle();
                java.util.List<com.hypixel.hytale.server.core
                        .asset.type.particle.config
                        .ParticleAnimationFrame> all =
                        new java.util.ArrayList<>();
                if (particle.getInitialAnimationFrame() != null) {
                    all.add(particle.getInitialAnimationFrame());
                }
                if (particle.getCollisionAnimationFrame() != null) {
                    all.add(particle.getCollisionAnimationFrame());
                }
                if (particle.getAnimation() != null) {
                    all.addAll(particle.getAnimation().values());
                }
                int frames = 0;
                for (var frame : all) {
                    var old = frame.getColor();
                    if (old == null) continue;
                    double scale = luminance(
                            old.red & 0xff, old.green & 0xff,
                            old.blue & 0xff) / baseLum;
                    colorField.set(frame,
                            new com.hypixel.hytale.protocol.Color(
                            (byte) shade(rgb >> 16, scale),
                            (byte) shade(rgb >> 8, scale),
                            (byte) shade(rgb, scale)));
                    frames++;
                }
                var cacheField = spawner.getClass()
                        .getDeclaredField("cachedPacket");
                cacheField.setAccessible(true);
                cacheField.set(spawner, null);
                log.accept("Haywire chicken: spin " + element[3]
                        + " recoloured to #" + digits + " ("
                        + frames + " spawner frames)");
            }
            spinRecolourDone = true;
            log.accept("Haywire chicken: spin particle colours "
                    + "ring=" + ringHex + " softRing=" + softRingHex
                    + " sparks=" + sparkHex);
            return true;
        } catch (ReflectiveOperationException
                | RuntimeException error) {
            spinRecolourDone = true;
            log.accept("Haywire chicken: spin particle "
                    + "recolour failed (" + error
                    + "); keeping baked shades");
            return true;
        }
    }

    private static double luminance(int r, int g, int b) {
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static int shade(int channel, double scale) {
        return Math.max(0, Math.min(255,
                (int) Math.round((channel & 0xff) * scale)));
    }

    private void spawnSpinParticles(World world,
                                    Store<EntityStore> store,
                                    TransformComponent transform) {
        if (transform == null) return;
        if (config().spinParticleIntervalSeconds <= 0) return;
        org.joml.Vector3d pos = transform.getPosition();
        // Vanilla particle offset is Y+1.0 at Hip.
        org.joml.Vector3d at = new org.joml.Vector3d(
                pos.x(), pos.y() + 1.0, pos.z());
        // ParticleUtil bytecode (0.8.3): the List is the
        // recipients who get the SpawnParticleSystem
        // packet, and the Ref is an EXCLUDED entity
        // skipped in that list. Passing null recipients
        // threw every repeat (caught below) and passing
        // the chicken ref would have hidden particles
        // from the chicken player — animation worked,
        // no particles (Alayna live). Send to every
        // player in the match world, exclude nobody.
        java.util.List<Ref<EntityStore>> recipients =
                new java.util.ArrayList<>();
        for (PlayerRef player : world.getPlayerRefs()) {
            Ref<EntityStore> recipient = player.getReference();
            if (recipient != null && recipient.isValid()) {
                recipients.add(recipient);
            }
        }
        if (recipients.isEmpty()) return;
        for (String id : spinParticleIds()) {
            try {
                // One spawn per 87ms repeat at the
                // chicken's current position, capped
                // short so ground spawners die with
                // the repeat instead of lingering on
                // the floor (Alayna live, repeatedly).
                ParticleUtil.spawnParticleEffect(id,
                        at.x(), at.y(), at.z(),
                        0f, 0f, 0f, 1f, null, null,
                        recipients, store, 0.15f);
            } catch (RuntimeException error) {
                log.accept("Haywire chicken: spin particle " + id
                        + " failed: " + error);
                break;
            }
        }
    }

    // Play one exact Battleaxe clip by name, only if the
    // set really contains it (Weapons.zip names:
    // WhirlwindCharging/ChargedSpin/Charged).
    private boolean playBattleaxeClip(Ref<EntityStore> ref,
                                      Store<EntityStore> store, String clip) {
        try {
            ItemPlayerAnimations battleaxe =
                    ItemPlayerAnimations.getAssetMap().getAsset("Battleaxe");
            if (battleaxe == null || battleaxe.getAnimations() == null
                    || !battleaxe.getAnimations().containsKey(clip)) {
                if (!spinAnimationLogged) {
                    spinAnimationLogged = true;
                    log.accept("Haywire chicken: Battleaxe clip " + clip
                            + " missing; set="
                            + (battleaxe == null ? "none"
                                    : battleaxe.getAnimations().keySet()));
                }
                return false;
            }
            AnimationUtils.playAnimation(ref, AnimationSlot.Action,
                    "Battleaxe", clip, true, store);
            return true;
        } catch (RuntimeException error) {
            log.accept("Haywire chicken: battleaxe clip " + clip
                    + " failed: " + error);
            return false;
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
                // Exact asset flags: looping/speed/blending
                // decide whether the client loops the clip
                // or plays one channel-length pass.
                var itemAnim = clip == null ? null
                        : battleaxe.getAnimations().get(clip);
                log.accept("Haywire chicken: Battleaxe animations " + names
                        + " — spin clip chosen: " + clip
                        + (itemAnim == null ? ""
                                : " looping=" + itemAnim.looping
                                        + " speed=" + itemAnim.speed
                                        + " blending=" + itemAnim.blendingDuration
                                        + " thirdPerson=" + itemAnim.thirdPerson));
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
                if (state != null && state.gliderOn) {
                    stopGliderFor(playerRef, state);
                }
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
            if (now < state.spinEndsAtMs) {
                spinTick(playerRef, playerId, state, now);
            } else if (state.spinEndsAtMs > 0 && !state.spinAnimationStopped) {
                state.spinAnimationStopped = true;
                spinEnd(playerRef, state);
            }
            pollMovement(playerRef, playerId, state, now);
        }
    }

    // Space pressed (Haywire_Jump Started). A ground press
    // is the vanilla jump — it only starts the takeoff
    // delay. An air press double-jumps at once, or is
    // buffered if it lands inside the takeoff delay.
    void jumpPressed(String playerId) {
        if (!isFreeChicken(game, playerId)) return;
        State state = state(playerId);
        state.jumpHeld = true;
        long now = System.currentTimeMillis();
        if (state.doubleJumpUsed) return;
        if (!state.airborne) {
            // Very fast second press, before the poll has
            // seen the chicken leave the ground: buffer it
            // instead of eating it. A first ground press
            // just marks takeoff.
            long bufferMs = (long) (config().doubleJumpBufferSeconds * 1000);
            if (state.lastGroundPressAtMs > 0
                    && now - state.lastGroundPressAtMs <= bufferMs) {
                state.bufferedJumpAtMs = now;
            } else {
                state.lastGroundPressAtMs = now;
            }
            return;
        }
        long delayMs = (long) (config().doubleJumpTakeoffDelaySeconds * 1000);
        if (now - state.airborneSinceMs >= delayMs) {
            fireDoubleJump(playerId, state, now);
        } else {
            state.bufferedJumpAtMs = now;
        }
    }

    void jumpReleased(String playerId) {
        State state = states.get(playerId);
        if (state != null) { state.jumpHeld = false; state.flutterHoldSinceMs = 0; state.flutterActiveSinceMs = 0; state.flutterSampleAtMs = 0; }
    }

    // Mark used before queueing so a second press (or the
    // poll fallback edge) can never fire it twice.
    private void fireDoubleJump(String playerId, State state, long now) {
        state.doubleJumpUsed = true;
        state.bufferedJumpAtMs = 0;
        state.doubleJumpAtMs = now;
        PlayerRef playerRef = bridge.playerRefOf(playerId);
        if (playerRef == null) return;
        Universe universe = Universe.get();
        World world = universe == null ? null
                : universe.getWorld(playerRef.getWorldUuid());
        if (world == null) return;
        bridge.safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid()) return;
                // Client ApplyForce chain (vanilla jump shape,
                // Force 14, a touch under the reference mod's 15
                // boost), not a bare server velocity instruction
                // at 8.5: that read as being thrown downwards
                // live (Alayna 2026-12-28) once flutter took
                // over 250ms later. Fallback keeps the config
                // velocity if the chain cannot run.
                if (!runDoubleJumpChain(ref, ref.getStore())) {
                    setVelocity(ref.getStore(), ref, null,
                            config().doubleJumpVelocity, null);
                }
                log.accept("Haywire chicken: double jump for " + playerId);
            } catch (RuntimeException error) {
                log.accept("Haywire chicken: double jump failed: " + error);
            }
        });
    }

    private boolean runDoubleJumpChain(Ref<EntityStore> ref,
                                       Store<EntityStore> store) {
        try {
            var root = com.hypixel.hytale.server.core.modules.interaction
                    .interaction.config.RootInteraction.getAssetMap()
                    .getAsset("Haywire_DoubleJump");
            var manager = store.getComponent(ref,
                    com.hypixel.hytale.server.core.modules.interaction
                            .InteractionModule.get()
                            .getInteractionManagerComponent());
            if (root == null || manager == null) return false;
            var context = com.hypixel.hytale.server.core.entity
                    .InteractionContext.forInteraction(manager, ref,
                            com.hypixel.hytale.protocol.InteractionType.Ability1,
                            store);
            var chain = manager.initChain(
                    com.hypixel.hytale.protocol.InteractionType.Ability1,
                    context, root, false);
            manager.queueExecuteChain(chain);
            return true;
        } catch (RuntimeException error) {
            log.accept("Haywire chicken: double jump chain failed: " + error);
            return false;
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
                if (statesNow.onGround || statesNow.inFluid
                        || statesNow.climbing) {
                    stopGlider(store, ref, state, statesNow.gliding);
                    state.airborne = false;
                    state.doubleJumpUsed = false;
                    state.flutterHoldSinceMs = 0;
                    state.flutterActiveSinceMs = 0;
                    state.lastFlutterSoundAtMs = 0;
                    state.flutterSampleAtMs = 0;
                    // Keep a fresh buffered press: the poll
                    // may still see ground for a tick after
                    // takeoff. Stale buffers expire here.
                    if (tickNow - state.bufferedJumpAtMs
                            > (long) (config().doubleJumpBufferSeconds * 1000)) {
                        state.bufferedJumpAtMs = 0;
                    }
                    state.wasJumping = statesNow.jumping;
                    return;
                }
                if (!state.airborne) {
                    state.airborne = true;
                    state.airborneSinceMs = tickNow;
                }
                // Buffered early press: fire the moment the
                // takeoff delay ends, unless it went stale.
                long delayMs = (long) (config()
                        .doubleJumpTakeoffDelaySeconds * 1000);
                if (state.bufferedJumpAtMs > 0 && !state.doubleJumpUsed
                        && tickNow - state.airborneSinceMs >= delayMs) {
                    if (tickNow - state.bufferedJumpAtMs
                            <= (long) (config().doubleJumpBufferSeconds * 1000)) {
                        fireDoubleJump(playerId, state, tickNow);
                    } else {
                        state.bufferedJumpAtMs = 0;
                    }
                }
                // Fallback only, if the Space input action
                // ever stops firing: a fresh jumping edge
                // mid-air past the takeoff delay. Deduped
                // by doubleJumpUsed, set at press time.
                boolean jumpEdge = statesNow.jumping && !state.wasJumping;
                state.wasJumping = statesNow.jumping;
                if (jumpEdge && !state.doubleJumpUsed && !state.jumpHeld
                        && tickNow - state.airborneSinceMs >= delayMs) {
                    fireDoubleJump(playerId, state, tickNow);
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
                // Flutter/glide PASSIVE (Alayna): hold Space
                // while falling. Feel copies the scrap glider
                // (2026-12-29): momentum is kept, looking down
                // dives (faster fall, faster forward), looking
                // up trades speed for a slower descent, level
                // is the gentle base glide. No height is ever
                // gained — climb only slows the fall.
                //
                // Activation needs a deliberate hold:
                // FlutterHoldDelaySeconds of held Space WHILE
                // FALLING before flutter engages, so the
                // double-jump press / a tap never snaps into
                // a glide (Alayna: hold ever so slightly
                // longer). Releasing, landing or rising
                // resets the hold clock.
                //
                // NEVER Set the full velocity here, and never
                // every poll tick: repeated Set instructions
                // stack as split-velocity layers (live
                // 2026-12-28 slam). Corrections are Add
                // deltas, at most every 100ms, Y upward-only
                // and CAPPED per correction — an uncapped
                // excess-fall delta repeated against a wall
                // stacked upward layers and flung the chicken
                // up the wall (live 2026-12-29). If forward
                // motion is blocked (wall) after a short
                // grace, flutter pauses and she slides down
                // instead of stacking corrections.
                Velocity velocityNow = store.getComponent(ref,
                        Velocity.getComponentType());
                org.joml.Vector3d clientVel = velocityNow == null
                        ? null : velocityNow.getClientVelocity();
                // Hold clock runs on actually falling
                // (client velocity), NOT the falling
                // movement flag: holding Space can keep
                // the client in a jumping state with the
                // falling flag off, which reset the clock
                // every poll and the glide never engaged
                // (live 2026-12-29). Rising or releasing
                // resets it.
                boolean holdingJump = state.jumpHeld || statesNow.jumping;
                boolean fallingNow = statesNow.falling
                        || (clientVel != null && clientVel.y() < -0.5);
                boolean risingNow = clientVel != null
                        && clientVel.y() > 1.0;
                if (!holdingJump || risingNow) {
                    stopGlider(store, ref, state, statesNow.gliding);
                    state.flutterHoldSinceMs = 0;
                    state.flutterActiveSinceMs = 0;
                    state.lastFlutterSoundAtMs = 0;
                    state.flutterSampleAtMs = 0;
                } else if (fallingNow && state.flutterHoldSinceMs == 0) {
                    state.flutterHoldSinceMs = tickNow;
                }
                long holdDelayMs = (long) (config()
                        .flutterHoldDelaySeconds * 1000);
                boolean flutterReady = state.flutterHoldSinceMs > 0
                        && tickNow - state.flutterHoldSinceMs >= holdDelayMs
                        && tickNow - state.airborneSinceMs >= delayMs;
                if (flutterReady && clientVel != null
                        && tickNow - state.lastFlutterAtMs >= 50) {
                    if (state.flutterActiveSinceMs == 0) {
                        state.flutterActiveSinceMs = tickNow;
                    }
                    // EXACT scrap-glider mechanics
                    // (Alayna 2026-12-29: examine how it
                    // works and copy it): vanilla gliding
                    // is a CLIENT movement state toggled
                    // by the ToggleGlider interaction,
                    // with physics from the held item's
                    // Glider config. So equip the
                    // Haywire copy (parent Glider_Scrap,
                    // model scaled near-invisible) and
                    // toggle gliding on; the client then
                    // flies her exactly like the scrap
                    // glider — dive, energy climb,
                    // momentum, terminal velocity. The
                    // server corrections below are now
                    // ONLY a fallback if equipping or
                    // the toggle chain fails.
                    if (!state.gliderOn) {
                        startGlider(store, ref, state, tickNow);
                    }
                    if (state.gliderOn) {
                        playFlutterSound(store, ref, state, tickNow);
                        if (!state.gliderLogged
                                && tickNow - state.gliderStartedAtMs >= 500) {
                            state.gliderLogged = true;
                            log.accept("Haywire chicken: glider "
                                    + "engaged, client gliding="
                                    + statesNow.gliding);
                        }
                        return;
                    }
                    HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
                    double dirX = 0;
                    double dirZ = 0;
                    double pitch = 0;
                    if (head != null) {
                        org.joml.Vector3d look = head.getDirection();
                        double horizontal = Math.hypot(look.x(), look.z());
                        if (horizontal > 0.01) {
                            dirX = look.x() / horizontal;
                            dirZ = look.z() / horizontal;
                        }
                        pitch = Math.max(-1.0, Math.min(1.0, look.y()));
                    }
                    // Wall check by actual movement, NOT
                    // client velocity along the glide:
                    // client velocity excludes the split-
                    // velocity layers flutter itself adds,
                    // so it stays near zero along the glide
                    // and the old check paused corrections
                    // permanently after 400ms — the glide
                    // simply stopped (live 2026-12-29).
                    // If the chicken barely moved sideways
                    // over a 300ms sample while gliding,
                    // a wall is blocking her: pause this
                    // correction and slide down.
                    boolean wallBlocked = false;
                    TransformComponent pos = store.getComponent(ref,
                            TransformComponent.getComponentType());
                    if (pos != null && (dirX != 0 || dirZ != 0)) {
                        var p = pos.getPosition();
                        if (state.flutterSampleAtMs == 0) {
                            state.flutterSampleX = p.x();
                            state.flutterSampleZ = p.z();
                            state.flutterSampleAtMs = tickNow;
                        } else if (tickNow
                                - state.flutterSampleAtMs >= 300) {
                            double moved = Math.hypot(
                                    p.x() - state.flutterSampleX,
                                    p.z() - state.flutterSampleZ);
                            wallBlocked = moved < 0.1;
                            state.flutterSampleX = p.x();
                            state.flutterSampleZ = p.z();
                            state.flutterSampleAtMs = tickNow;
                        }
                    }
                    if (!wallBlocked) {
                        playFlutterSound(store, ref, state, tickNow);
                        // Exact scrap-glider tuning read
                        // from the vanilla Glider_Scrap
                        // item asset at runtime (Speed /
                        // DiveSpeed / DiveTerminalVelocity),
                        // scaled by GlideSpeed/6 so the
                        // config still tunes it: 6.0 = the
                        // scrap glider exactly, higher =
                        // faster, lower = slower. Config
                        // values alone are the fallback if
                        // the asset is missing. Ours went
                        // nowhere near as far as the scrap
                        // glider live (Alayna 2026-12-29):
                        // base target was only 6 with a
                        // 1.2 nudge every 100ms decaying
                        // under air resistance.
                        ScrapGlider scrap = scrapGlider();
                        double scale = config().glideSpeed / 6.0;
                        double baseSpeed = scrap != null
                                && scrap.speed > 0
                                ? scrap.speed * scale
                                : config().glideSpeed;
                        double diveSpeed = scrap != null
                                && scrap.diveSpeed > 0
                                ? scrap.diveSpeed * scale
                                : baseSpeed + 6.0;
                        double diveFall = scrap != null
                                && scrap.diveTerminalVelocity != 0
                                ? Math.max(config().flutterFallSpeed,
                                        Math.abs(scrap.diveTerminalVelocity))
                                : config().flutterFallSpeed + 4.6;
                        double[] delta = flutterDelta(clientVel.x(),
                                clientVel.y(), clientVel.z(),
                                dirX, dirZ, pitch,
                                config().flutterFallSpeed,
                                baseSpeed, diveSpeed, diveFall);
                        if (delta != null) {
                            state.lastFlutterAtMs = tickNow;
                            addVelocityDelta(store, ref,
                                    delta[0], delta[1], delta[2]);
                        }
                    }
                }
            } catch (RuntimeException error) {
                if (velocityLogged < 3) {
                    velocityLogged++;
                    log.accept("Haywire chicken: movement poll failed: " + error);
                }
            }
        });
    }


    // Equip the invisible Haywire glider copy and toggle
    // the client gliding state on. Previous active slot is
    // remembered; the glider goes in an empty hotbar slot
    // only (never overwrites her items). False leaves the
    // server-correction fallback in charge.
    private boolean startGlider(Store<EntityStore> store,
                                Ref<EntityStore> ref,
                                State state, long tickNow) {
        try {
            var hotbar = store.getComponent(ref,
                    com.hypixel.hytale.server.core.inventory
                            .InventoryComponent.Hotbar.getComponentType());
            var slots = hotbar == null ? null : hotbar.getInventory();
            if (slots == null) return false;
            short slot = -1;
            for (short i = 0; i < slots.getCapacity(); i++) {
                var held = slots.getItemStack(i);
                if (held != null && !held.isEmpty()
                        && "Haywire_ChickenGlider".equals(held.getItemId())) {
                    slot = i;
                    break;
                }
            }
            if (slot < 0) {
                for (short i = 0; i < slots.getCapacity(); i++) {
                    var held = slots.getItemStack(i);
                    if ((held == null || held.isEmpty())
                            && slots.setItemStackForSlot(i,
                                    new com.hypixel.hytale.server.core
                                            .inventory.ItemStack(
                                                    "Haywire_ChickenGlider", 1))
                                    .succeeded()) {
                        slot = i;
                        break;
                    }
                }
            }
            if (slot < 0) {
                log.accept("Haywire chicken: glider equip failed "
                        + "(hotbar full), flutter fallback");
                return false;
            }
            state.gliderPrevSlot = hotbar.getActiveSlot();
            state.gliderSlot = slot;
            hotbar.setActiveSlot((byte) slot, ref, store);
            if (!runToggleGliderChain(ref, store)) {
                restoreGliderSlot(store, ref, state);
                return false;
            }
            state.gliderOn = true;
            state.gliderLogged = false;
            state.gliderStartedAtMs = tickNow;
            return true;
        } catch (RuntimeException error) {
            log.accept("Haywire chicken: glider start failed: " + error);
            return false;
        }
    }

    // Toggle gliding off (only if the client says she is
    // actually gliding — toggling blind could turn it ON)
    // and restore her hotbar.
    private void stopGlider(Store<EntityStore> store,
                            Ref<EntityStore> ref,
                            State state, boolean clientGliding) {
        if (!state.gliderOn) return;
        state.gliderOn = false;
        if (clientGliding) runToggleGliderChain(ref, store);
        restoreGliderSlot(store, ref, state);
    }

    private void restoreGliderSlot(Store<EntityStore> store,
                                   Ref<EntityStore> ref, State state) {
        try {
            var hotbar = store.getComponent(ref,
                    com.hypixel.hytale.server.core.inventory
                            .InventoryComponent.Hotbar.getComponentType());
            if (hotbar == null) return;
            var slots = hotbar.getInventory();
            if (slots != null && state.gliderSlot >= 0) {
                var held = slots.getItemStack(state.gliderSlot);
                if (held != null
                        && "Haywire_ChickenGlider".equals(held.getItemId())) {
                    slots.setItemStackForSlot(state.gliderSlot,
                            com.hypixel.hytale.server.core.inventory
                                    .ItemStack.EMPTY);
                }
            }
            hotbar.setActiveSlot(state.gliderPrevSlot, ref, store);
        } catch (RuntimeException error) {
            log.accept("Haywire chicken: glider restore failed: " + error);
        } finally {
            state.gliderSlot = -1;
        }
    }

    private void stopGliderFor(PlayerRef playerRef, State state) {
        Universe universe = Universe.get();
        if (universe == null) return;
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) return;
        bridge.safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid()) {
                    state.gliderOn = false;
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                MovementStatesComponent movement = store.getComponent(ref,
                        MovementStatesComponent.getComponentType());
                boolean gliding = movement != null
                        && movement.getMovementStates() != null
                        && movement.getMovementStates().gliding;
                stopGlider(store, ref, state, gliding);
            } catch (RuntimeException error) {
                state.gliderOn = false;
                log.accept("Haywire chicken: glider stop failed: " + error);
            }
        });
    }

    private boolean runToggleGliderChain(Ref<EntityStore> ref,
                                         Store<EntityStore> store) {
        try {
            var root = com.hypixel.hytale.server.core.modules.interaction
                    .interaction.config.RootInteraction.getAssetMap()
                    .getAsset("Haywire_ToggleGlider");
            var manager = store.getComponent(ref,
                    com.hypixel.hytale.server.core.modules.interaction
                            .InteractionModule.get()
                            .getInteractionManagerComponent());
            if (root == null || manager == null) return false;
            var context = com.hypixel.hytale.server.core.entity
                    .InteractionContext.forInteraction(manager, ref,
                            com.hypixel.hytale.protocol.InteractionType.Secondary,
                            store);
            var chain = manager.initChain(
                    com.hypixel.hytale.protocol.InteractionType.Secondary,
                    context, root, false);
            manager.queueExecuteChain(chain);
            return true;
        } catch (RuntimeException error) {
            log.accept("Haywire chicken: toggle glider chain failed: "
                    + error);
            return false;
        }
    }

    // Flutter flap sound (Alayna 2026-12-29): vanilla
    // SFX_Chicken_Flee on the chicken entity, so nearby
    // players hear the flapping too. Repeats every
    // FlutterSoundIntervalSeconds while flutter stays
    // active; releasing/landing/rising resets the timer
    // in pollMovement, so repeats stop at once. The id
    // is validated against the sound asset map: unknown
    // ids and events with a looping layer are skipped
    // (logged once) — 0.8.3 has no stop-sound packet,
    // so a looping layer could never be turned off.
    // "none" in config turns the sound off.
    private void playFlutterSound(Store<EntityStore> store,
                                  Ref<EntityStore> ref,
                                  State state, long tickNow) {
        AnimalConfig cfg = config();
        String id = cfg.flutterSoundId == null
                ? "" : cfg.flutterSoundId.trim();
        if (id.isEmpty() || id.equalsIgnoreCase("none")) return;
        long intervalMs = (long) (cfg.flutterSoundIntervalSeconds * 1000);
        if (state.lastFlutterSoundAtMs > 0
                && tickNow - state.lastFlutterSoundAtMs < intervalMs) {
            return;
        }
        try {
            var map = SoundEvent.getAssetMap();
            SoundEvent event = map.getAsset(id);
            int index = map.getIndex(id);
            if (event == null || index == 0
                    || index == Integer.MIN_VALUE) {
                logFlutterSoundOnce(id,
                        "unknown sound id, flutter sound skipped");
                return;
            }
            if (event.getLayers() != null) {
                for (var layer : event.getLayers()) {
                    if (layer != null && layer.isLooping()) {
                        logFlutterSoundOnce(id,
                                "sound loops, flutter sound skipped"
                                        + " (no stop-sound in 0.8.3)");
                        return;
                    }
                }
            }
            NetworkId networkId = store.getComponent(ref,
                    NetworkId.getComponentType());
            if (networkId == null) return;
            SoundUtil.playSoundEventEntity(index, networkId.getId(),
                    (float) cfg.flutterSoundVolume,
                    (float) cfg.flutterSoundPitch, store);
            state.lastFlutterSoundAtMs = tickNow;
            logFlutterSoundOnce(id, "flutter sound playing: " + id
                    + " volume " + cfg.flutterSoundVolume
                    + " pitch " + cfg.flutterSoundPitch
                    + " every " + cfg.flutterSoundIntervalSeconds + "s");
        } catch (RuntimeException error) {
            logFlutterSoundOnce(id, "flutter sound failed: " + error);
        }
    }

    private void logFlutterSoundOnce(String id, String message) {
        if (id.equals(flutterSoundLoggedId)) return;
        flutterSoundLoggedId = id;
        log.accept("Haywire chicken: " + message);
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

    // Exact scrap-glider tuning, read
    // once from the vanilla Glider_Scrap item asset in
    // the asset map at runtime — never guessed ids or
    // numbers (the asset JSON lives in her Assets.zip,
    // not the workspace). Logged once so the exact
    // values are on record. Null (retry next flutter)
    // if the asset is not loaded yet.
    private record ScrapGlider(double speed, double diveSpeed,
                               double terminalVelocity,
                               double diveTerminalVelocity) {
    }

    private ScrapGlider scrapGliderCache;
    private boolean scrapGliderLogged;

    private ScrapGlider scrapGlider() {
        if (scrapGliderCache != null) return scrapGliderCache;
        try {
            var item = com.hypixel.hytale.server.core.asset
                    .type.item.config.Item.getAssetMap()
                    .getAsset("Glider_Scrap");
            if (item == null || item.getGlider() == null) {
                if (!scrapGliderLogged) {
                    scrapGliderLogged = true;
                    log.accept("Haywire chicken: Glider_Scrap "
                            + "asset not found; flutter uses "
                            + "config GlideSpeed only");
                }
                return null;
            }
            var glider = item.getGlider();
            scrapGliderCache = new ScrapGlider(
                    glider.getSpeed(), glider.getDiveSpeed(),
                    glider.getTerminalVelocity(),
                    glider.getDiveTerminalVelocity());
            log.accept("Haywire chicken: scrap glider exact "
                    + "values Speed=" + glider.getSpeed()
                    + " DiveSpeed=" + glider.getDiveSpeed()
                    + " TerminalVelocity="
                    + glider.getTerminalVelocity()
                    + " DiveTerminalVelocity="
                    + glider.getDiveTerminalVelocity()
                    + " FallSpeedMultiplier="
                    + glider.getFallSpeedMultiplier()
                    + " HorizontalSpeedMultiplier="
                    + glider.getHorizontalSpeedMultiplier()
                    + " DiveFallSpeedMultiplier="
                    + glider.getDiveFallSpeedMultiplier()
                    + " DiveHorizontalSpeedMultiplier="
                    + glider.getDiveHorizontalSpeedMultiplier()
                    + " EnergyClimbRate="
                    + glider.getEnergyClimbRate()
                    + " DiveSpeedToEnergyRatio="
                    + glider.getDiveSpeedToEnergyRatio()
                    + " interactions=" + item.getInteractions());
            return scrapGliderCache;
        } catch (RuntimeException error) {
            if (!scrapGliderLogged) {
                scrapGliderLogged = true;
                log.accept("Haywire chicken: scrap glider "
                        + "lookup failed: " + error);
            }
            return null;
        }
    }


    // Pure flutter correction (harness-tested), scrap-
    // glider feel: pitch -1 (looking straight down) dives
    // — fall cap and forward target both rise; pitch +1
    // (looking up) trades forward speed for a slower
    // descent; pitch 0 is the base glide. Momentum is
    // preserved: a chicken already moving faster than the
    // target along her heading is never slowed, only
    // steered. Y delta is upward-only and capped per
    // correction so repeated corrections can never stack
    // into an upward fling (wall, 2026-12-29); horizontal
    // nudge is likewise small so speed builds gradually
    // like a glider instead of snapping. Null when
    // nothing needs correcting.
    public static double[] flutterDelta(double vx, double vy, double vz,
                                        double dirX, double dirZ,
                                        double pitch,
                                        double baseFallCap,
                                        double baseGlideSpeed) {
        return flutterDelta(vx, vy, vz, dirX, dirZ, pitch,
                baseFallCap, baseGlideSpeed,
                baseGlideSpeed + 6.0, baseFallCap + 4.6);
    }

    // Dive targets are the scrap glider's own DiveSpeed /
    // DiveTerminalVelocity when the asset is present.
    public static double[] flutterDelta(double vx, double vy, double vz,
                                        double dirX, double dirZ,
                                        double pitch,
                                        double baseFallCap,
                                        double baseGlideSpeed,
                                        double diveGlideSpeed,
                                        double diveFallCap) {
        double p = Math.max(-1.0, Math.min(1.0, pitch));
        double fallCap = p < 0
                ? baseFallCap + (-p)
                        * Math.max(0.0, diveFallCap - baseFallCap)
                : baseFallCap * (1.0 - 0.5 * p);
        double glideSpeed = p < 0
                ? baseGlideSpeed + (-p)
                        * Math.max(0.0, diveGlideSpeed - baseGlideSpeed)
                : baseGlideSpeed * (1.0 - 0.4 * p);
        // Cap is finite (wall stacking) but must beat
        // gravity between 100ms corrections: the 1.0
        // cap shipped 2026-12-29 could not hold the
        // fall cap and the glide never slowed her.
        double dy = vy < -fallCap
                ? Math.min(-fallCap - vy, 1.8) : 0.0;
        double along = vx * dirX + vz * dirZ;
        double targetSpeed = Math.max(glideSpeed, along);
        double dx = dirX * targetSpeed - vx;
        double dz = dirZ * targetSpeed - vz;
        double horizontal = Math.hypot(dx, dz);
        // Strong build-up like the scrap glider: the old
        // 1.2 cap every 100ms decayed under air
        // resistance before speed ever built, so the
        // glide went nowhere near as far (live
        // 2026-12-29). 2.4 every 50ms reaches the scrap
        // target in about half a second, momentum kept.
        double maxNudge = 2.4;
        if (horizontal > maxNudge) {
            dx = dx / horizontal * maxNudge;
            dz = dz / horizontal * maxNudge;
        }
        if (dy == 0.0 && horizontal < 0.05) return null;
        return new double[] {dx, dy, dz};
    }

    // Add a velocity delta (split-velocity layer) instead
    // of Setting the whole velocity. Flutter corrections
    // use this so they can only ever cancel excess fall.
    private void addVelocityDelta(Store<EntityStore> store, Ref<EntityStore> ref,
                                  double x, double y, double z) {
        Velocity velocity = store.getComponent(ref, Velocity.getComponentType());
        if (velocity == null) return;
        // Threshold 0: the default VelocityConfig
        // threshold is 1.0, at/above the size of a
        // gentle flutter correction, so small deltas
        // could be swallowed before they moved her.
        VelocityConfig config = new VelocityConfig();
        config.setThreshold(0.0f);
        velocity.addInstruction(new org.joml.Vector3d(x, y, z),
                config, ChangeVelocityType.Add);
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

    // Simplified Q gauge: one 400ms ease-out sweep on
    // charge/deplete, exact end value, then stop. The
    // gold ChargeMeter fades in over the last stretch
    // of the sweep (and out on deplete) instead of
    // popping in at full alpha over the moving gauge
    // (2026-12-28 — pop + overlay stutter). No pulse
    // or crossfade: server-side tween simulation felt
    // slow/choppy vs vanilla's client animation.
    private static final long Q_GAUGE_MS = 400;
    private static final long ERROR_FLASH_MS = 850;

    private void setQEnergy(State state, float target, long now) {
        // Starting a deplete: capture the gold alpha
        // currently on screen so it fades away from
        // there, vanilla-style, rather than snapping.
        if (target < state.qGaugeTo) {
            state.qFadeAlpha = meterAlpha(state);
            state.qFadeLastMs = now;
        }
        state.qGaugeFrom = state.qGauge;
        state.qGaugeTo = target;
        state.qGaugeStartMs = now;
    }

    // Vanilla disc crossfade rate (client binary):
    // alpha lerps toward target at 5/s.
    private static final float Q_FADE_RATE = 5.0f;

    private static void stepAnimations(State state, long now) {
        // Fade-out runs on its own clock so the gold
        // background eases away after the gauge sweep
        // finishes, mirroring vanilla's crossfade.
        if (state.qGaugeTo < 1.0f && state.qFadeAlpha > 0.0f) {
            float dt = Math.max(0.0f,
                    (now - state.qFadeLastMs) / 1000.0f);
            state.qFadeLastMs = now;
            state.qFadeAlpha *= (float) Math.exp(-Q_FADE_RATE * dt);
            if (state.qFadeAlpha < 0.02f) state.qFadeAlpha = 0.0f;
        }
        if (state.qGauge == state.qGaugeTo) return;
        float t = Math.min(1.0f,
                (now - state.qGaugeStartMs) / (float) Q_GAUGE_MS);
        // Ease-out cubic: fast start, gentle arrival, so
        // the end does not stop dead (aggressive pop).
        float eased = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
        state.qGauge = state.qGaugeFrom
                + (state.qGaugeTo - state.qGaugeFrom) * eased;
        if (t >= 1.0f) state.qGauge = state.qGaugeTo;
    }

    // Gold alpha on screen. Charging: 0 until the
    // gauge passes 55%, smoothstep to full at 100%.
    // Depleting: the captured fade-out alpha above,
    // decaying at vanilla's 5/s crossfade rate.
    private static float meterAlpha(State state) {
        if (state.qGaugeTo < 1.0f) return state.qFadeAlpha;
        float x = Math.max(0.0f, Math.min(1.0f,
                (state.qGauge - 0.55f) / 0.45f));
        return x * x * (3.0f - 2.0f * x);
    }

    private static boolean animating(State state, long now) {
        return state.qGauge != state.qGaugeTo
                || state.qFadeAlpha > 0.0f
                || errorAlpha(state, now, 0) > 0.0f
                || errorAlpha(state, now, 1) > 0.0f
                || errorAlpha(state, now, 2) > 0.0f;
    }

    // Red error pulse restored (2026-12-28): vanilla
    // alpha starts 1.0, pulses toward 0.4 and back
    // (lerp 10/s, flips >0.9/<0.5, ~0.85s total, from
    // the client binary). Simplified smooth version:
    // cosine pulse 1.0<->0.4 over 850ms, last 150ms
    // fades to zero so it never pops off.
    private static float errorAlpha(State state, long now, int slot) {
        long t = now - state.errStartMs[slot];
        if (state.errStartMs[slot] == 0 || t < 0 || t >= ERROR_FLASH_MS) return 0.0f;
        float alpha = 0.7f + 0.3f * (float) Math.cos(
                2.0 * Math.PI * t / 340.0);
        long fadeStart = ERROR_FLASH_MS - 150;
        if (t > fadeStart) alpha *= 1.0f - (t - fadeStart) / 150.0f;
        return alpha;
    }

    private void flashError(String playerId, State state, long now, int slot) {
        state.errStartMs[slot - 1] = now;
        updateHud(playerId, now, true);
    }

    private void updateHud(String playerId, long now, boolean force) {
        State state = state(playerId);
        stepAnimations(state, now);
        // 12ms throttle while animating so every 25ms
        // tick sends; 250ms idle. The settled frame is
        // forced so the exact end value never waits.
        boolean animatingNow = animating(state, now);
        boolean settleFrame = state.wasAnimating && !animatingNow;
        state.wasAnimating = animatingNow;
        long throttle = animatingNow ? 12 : 250;
        if (!force && !settleFrame && now - state.lastHudMs < throttle) return;
        state.lastHudMs = now;
        long burst = remainingSeconds(state.burstReadyAtMs, now);
        long egg = remainingSeconds(state.eggReadyAtMs, now);
        long spin = remainingSeconds(state.spinReadyAtMs, now);
        // No number on Q: vanilla signature slot shows
        // no countdown after use (2026-12-28). E/R keep
        // theirs, like vanilla ability cooldowns.
        String qState = "";
        boolean qReady = spin == 0 && state.spinCharged;
        String eState = burst == 0 ? "" : Long.toString(burst);
        String rState = egg == 0 ? "" : Long.toString(egg);
        float eCooldown = cooldownFraction(state.burstReadyAtMs, now,
                config().speedBurstCooldownSeconds);
        float rCooldown = cooldownFraction(state.eggReadyAtMs, now,
                config().eggCooldownSeconds);
        PlayerRef ref = bridge.playerRefOf(playerId);
        if (ref != null) bridge.withHud(ref, hud -> hud.showAbilities(
                qState, qReady, errorAlpha(state, now, 0), state.qGauge,
                meterAlpha(state),
                eState, burst == 0, eCooldown, errorAlpha(state, now, 1),
                rState, egg == 0, rCooldown, errorAlpha(state, now, 2)));
    }

    // Match end / shutdown: strip burst, hide HUDs, forget.
    void clearAll() {
        for (String playerId : states.keySet()) {
            State state = states.get(playerId);
            PlayerRef gliderRef = bridge.playerRefOf(playerId);
            if (state != null && state.gliderOn && gliderRef != null) {
                stopGliderFor(gliderRef, state);
            }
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
