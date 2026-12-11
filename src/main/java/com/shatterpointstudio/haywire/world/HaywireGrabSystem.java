package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.SystemGroup;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageEventSystem;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.game.GameState;

import java.util.function.Consumer;

// HaywireGrabSystem — the farmer's left-click grab.
//
// BEGINNER NOTE — what is this file?
// When a player swings at something in Hytale, the game creates a
// "Damage" event: "this attacker hurt that target". Haywire
// intercepts that event, BEFORE the hurt is applied, and asks:
// "was the attacker the farmer, and the target a free animal?"
// If yes, the hurt is cancelled (nobody takes damage in Haywire
// — the farmer grabs, they do not hurt) and the grab happens
// instead. If no, the hurt is cancelled anyway while a match is
// running (animals cannot hurt the farmer or each other), and
// left alone while no match is running (so normal survival
// punching in the lobby world still works).
//
// WHY damage, and not a mouse-click event? There is no mouse
// event that works in normal play — PlayerInteractEvent is dead
// (nothing constructs it in 0.8.0, and the live test was
// completely silent), and PlayerMouseButtonEvent only fires with
// a visible cursor (HytaleDocs says so, and only
// InteractionModule constructs it). The damage pipeline is the
// ONLY verified server-side way to see a left-click in 0.8.0:
// EntitysRealm's KillerHitSystem (from the reference source
// Alayna shared, a live, working plugin) uses exactly this
// pattern for the killer's melee hits. This file reimplements
// that pattern in Haywire's own code — it does not copy
// EntitysRealm's code. Every class used here was verified to
// exist in the real 0.8.0 Server JAR:
//   - DamageEventSystem (abstract, handle(int, ArchetypeChunk,
//     Store, CommandBuffer, Damage)) — verified in the JAR.
//   - DamageModule.get().getFilterDamageGroup() — verified in
//     the JAR, and it is the group this system runs in (see
//     getGroup() below).
//   - UUIDComponent.getComponentType() — verified in the JAR,
//     and it is the query (see getQuery()): this system only
//     runs for entities that have a UUID, which is players and
//     NPCs — never blocks or props.
//   - Damage extends CancellableEcsEvent, with
//     setCancelled(boolean) — verified in the JAR.
//   - Damage.EntitySource.getRef() — the attacker entity ref,
//     verified in the JAR (it is the source type EntitysRealm
//     uses for player killers).
//   - PlayerRef.getComponentType() + getUuid() — verified in
//     the JAR. The TARGET is the chunk row (chunk.getComponent
//     (index, PlayerRef.getComponentType())), exactly as
//     EntitysRealm reads it; the ATTACKER is looked up from the
//     store by their entity ref (store.getComponent(ref,
//     PlayerRef.getComponentType())), with the same "same store"
//     guard EntitysRealm uses.
//
// ONE CATCH, verified from the EntitysRealm source: this only
// works when the farm world's PvP is ON (EntitysRealm's trial
// maps have WorldConfig.IsPvpEnabled: true, and without it no
// damage events are created at all). The world side logs the
// first few damage events as a diagnostic — if the farmer
// left-clicks an animal and NOTHING is logged, PvP is off in
// the farm world and the grab can never fire. The fallback is
// the pickup action (Q): it needs no damage event at all, so it
// works even with PvP off. Both paths call the same
// HaywireGame.grabAnimal(), so a grab is a grab either way.
//
// ONE MORE LIMIT, same source: a left-click on a DUMMY chicken
// can never grab it through this system. A dummy body is a prop
// entity, not a player, so the target row has no PlayerRef —
// there is no player id to grab. That is WHY the pickup action
// (Q) exists: it grabs the nearest animal, real or dummy, by
// position. Left-click grabs real animals; Q grabs anyone.
//
// HOW IT IS WIRED UP: HaywirePlugin registers this system once
// at startup with
//   getEntityStoreRegistry().registerSystem(
//       new HaywireGrabSystem(game, log));
// (EntitysRealm registers its KillerHitSystem the same way.)
// The system declares its own group and query (getGroup /
// getQuery below), so registration needs no extra arguments.
// The system is created once and lives for the life of the
// plugin — it asks the game "is a match running?" on every
// event, so it needs no enabling or disabling.
//
// THREADING: this runs on the entity store's worker thread, NOT
// on a world thread. Everything it does must be safe from any
// thread: it only reads ids and calls HaywireGame methods (which
// are synchronized). It NEVER touches a world, a component, or
// a player directly — the grab's effects and teleports happen
// on the world thread through WorldBridge.onPenEvents, which
// HaywireGame fires after grabAnimal() lands.
public final class HaywireGrabSystem extends DamageEventSystem {

    // How many damage events to describe in the log, then stop
    // (the diagnostic is only useful while the grab is being
    // tested — after that it would just be noise, one line per
    // punch). 5, like the other "first few" diagnostics.
    private static final int DIAGNOSTIC_EVENTS = 5;

    private final com.shatterpointstudio.haywire.game.HaywireGame game;
    private final Consumer<String> log;

    // How many damage events have been described so far.
    private int diagnosticLogged = 0;

    public HaywireGrabSystem(com.shatterpointstudio.haywire.game.HaywireGame game,
                             Consumer<String> log) {
        this.game = game;
        this.log = log;
    }

    // The group this system runs in: the damage filter group,
    // which runs BEFORE any damage is applied — so cancelling
    // here means nobody ever takes the hit.
    @Override
    public SystemGroup<EntityStore> getGroup() {
        return DamageModule.get().getFilterDamageGroup();
    }

    // The entities this system runs for: every entity with a
    // UUID — players, and the NPCs among which EntitysRealm's
    // survivor dummies sit. Blocks and props never match.
    @Override
    public Query<EntityStore> getQuery() {
        return UUIDComponent.getComponentType();
    }

    @Override
    public void handle(int index, ArchetypeChunk<EntityStore> chunk, Store<EntityStore> store,
                       CommandBuffer<EntityStore> commandBuffer, Damage damage) {
        // A handler failure must never break the damage pipeline:
        // EntitysRealm wraps its whole handle() in the same
        // try/catch, and so do we. The worst a bug here can do
        // is log a warning — never crash a punch.
        try {
            handleDamage(index, chunk, store, damage);
        } catch (RuntimeException error) {
            log.accept("Haywire grab: handling a hit failed (damage was left alone): " + error);
        }
    }

    private void handleDamage(int index, ArchetypeChunk<EntityStore> chunk, Store<EntityStore> store,
                              Damage damage) {
        // The first few damage events, whatever they are, are
        // logged: "damage event #N seen: attacker=..., target=...".
        // If the farmer left-clicks an animal and NO such line
        // ever appears, PvP is off in the farm world — that is the
        // diagnostic the operator needs (see the class comment).
        if (diagnosticLogged < DIAGNOSTIC_EVENTS) {
            diagnosticLogged++;
            log.accept("Haywire grab: damage event #" + diagnosticLogged
                    + " seen (attacker=" + describeSource(damage)
                    + ", target=" + describeTarget(chunk, index) + ").");
        }
        // No match running: leave the damage alone. Normal
        // survival punching in the lobby world still works.
        if (game.getState() != GameState.PLAYING) {
            return;
        }
        // A match IS running: nobody takes damage in Haywire —
        // cancel the hurt first, then ask whether it was a grab.
        damage.setCancelled(true);
        // Who was hit? The target is the entity this event row is
        // about: the same chunk row, read as a PlayerRef. If the
        // target is not a player (a block, a mob, a dummy body —
        // dummies are props, not players), this is not an animal
        // grab. See the class comment for why Q exists.
        PlayerRef target = chunk.getComponent(index, PlayerRef.getComponentType());
        if (target == null) {
            return;
        }
        String targetId = target.getUuid().toString();
        // Who attacked? Only an EntitySource (a living thing) can
        // be the farmer — a falling block or a fire cannot grab.
        // getRef() is the attacker's entity ref.
        if (!(damage.getSource() instanceof Damage.EntitySource entitySource)) {
            return;
        }
        Ref<EntityStore> attackerRef = entitySource.getRef();
        // The attacker must be a player in THIS world (the same
        // "same store" guard EntitysRealm uses), so look their
        // PlayerRef up in the store by their entity ref. If the
        // attacker is not a player at all (a mob, a dummy body),
        // there is no PlayerRef and this is not a farmer grab.
        if (attackerRef == null || !attackerRef.isValid() || attackerRef.getStore() != store) {
            return;
        }
        PlayerRef attacker = store.getComponent(attackerRef, PlayerRef.getComponentType());
        if (attacker == null) {
            return;
        }
        String attackerId = attacker.getUuid().toString();
        // Only the farmer can grab, and only while PLAYING (the
        // game checks that too — this is a belt-and-braces check
        // so a stray event can never grab during the scramble).
        if (!attackerId.equals(game.getFarmerId())) {
            return;
        }
        // The grab itself: HaywireGame.grabAnimal() judges it
        // (free animal? farmer's arms empty?) and, when it lands,
        // the world side freezes the animal, slows the farmer and
        // glues the carried animal to the farmer (see
        // WorldBridge.onPenEvents). A failed grab (already
        // carrying, target not free) is silently ignored here —
        // the farmer just punched air, and the damage was already
        // cancelled, so nothing bad happened.
        game.grabAnimal(attackerId, targetId);
    }

    // A short description of a damage source for the diagnostic
    // log: what kind of source it was, and the attacker ref when
    // there is one. Never throws — a diagnostic must never break
    // the game.
    private static String describeSource(Damage damage) {
        try {
            Object source = damage.getSource();
            if (source instanceof Damage.EntitySource entitySource) {
                Ref<EntityStore> ref = entitySource.getRef();
                return "entity " + (ref == null ? "null" : ref.toString());
            }
            return source == null ? "null" : source.getClass().getSimpleName();
        } catch (RuntimeException error) {
            return "unknown (" + error + ")";
        }
    }

    // A short description of a damage target for the diagnostic
    // log: the target player's UUID when it has one, else the row
    // index. Never throws — a diagnostic must never break the
    // game.
    private static String describeTarget(ArchetypeChunk<EntityStore> chunk, int index) {
        try {
            PlayerRef target = chunk.getComponent(index, PlayerRef.getComponentType());
            if (target != null) {
                return "player " + target.getUuid();
            }
            return "row " + index;
        } catch (RuntimeException error) {
            return "unknown (" + error + ")";
        }
    }
}
