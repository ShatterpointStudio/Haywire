package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.nameplate.Nameplate;
import com.hypixel.hytale.server.core.modules.entity.component.ActiveAnimationComponent;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.PropComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.AnimalType;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;

// SelectorPropManager — the lobby animal-picker animals.
// =======================================================
// BEGINNER NOTE — what is this file?
// Five animals stand in the lobby (one per type) at spots Alayna
// sets with /haywire animal set --animal=pig. F or right-click
// one and that animal becomes your pick for the next match
// (WorldBridge.selectorUse / the F-press aim fallback). A
// floating image label above each reads e.g. "PIG / F / click
// to pick" (fixed facing at the selector's saved yaw — Alayna
// chose fixed angle over billboarding, 2026-12-26).
//
// WHY PROPS, NOT NPCS (2026-12-26): these used to be real NPCs
// kept standing by a once-a-second ensure() poll. While Alayna
// was in a match the lobby chunk unloaded, the poll could not
// resolve the tracked bodies, assumed they had vanished and
// spawned replacements — about 50 of each animal, persisted in
// the world save (NPCComponent has a save codec). Alayna: "we
// absolutely dont need npc behavior". A selector is now a PROP:
// the same bare entity dummy props use (Transform + Model +
// BoundingBox + UUID + NetworkId + PropComponent, no AI, no
// health, no motion, and crucially no PersistentModel, so the
// body cannot survive a restart — duplication across saves is
// structurally impossible, not just guarded against).
//
// IDLE ANIMATION WITHOUT AN NPC (verified in the 0.8.3 JAR):
// AnimationUtils.playAnimation only needs ModelComponent +
// NetworkId — no NPC, no motion controller. Better still,
// ActiveAnimationComponent is the engine's own "this entity is
// playing X" record: ModelSystems.AnimationEntityTrackerUpdate
// sends it to every viewer who newly sees the entity, so a
// player walking up later still sees the idle loop without
// Haywire re-sending anything. We set the model's idle set on
// AnimationSlot.Movement at spawn and re-assert it on lobby
// entry. The set is chosen from the model's real animation-set
// map at runtime (exact "Idle" first, then any set whose name
// contains "Idle"), and the full set list is logged once per
// animal so the live log shows the exact names if a model has
// no idle set — that animal then stands still, honestly.
//
// IMAGE LABELS (rolled out 2026-12-26 after the pig spike):
// a flat quad model + PNG typography (generic placeholder art,
// human artists replace the PNGs) floats above each selector,
// replacing the two nameplate lines — nameplates have no
// size/bold and billboard whether you want it or not. The quad
// faces the selector's saved yaw (fixed angle, Alayna's call);
// a second quad rotated 180 degrees carries the same texture
// so the back reads correctly too (the first attempt, a -Z
// normal quad with mirrored UV, rendered as an edge-on sliver
// from behind — live screenshot 2026-12-26). Label model
// assets ship only after their PNG is in the repo (snapshot
// pushes are text-only); a missing asset means NO label and an
// honest log line, never a silent nameplate fallback.
//
// LIFECYCLE — entry only, never a poll (Alayna, 2026-12-26:
// a per-second check "sounds like it would cause lag"):
//   - ensureOnLobbyEntry() runs when a player enters the lobby
//     world (PlayerReadyEvent via WorldBridge.onLobbyEntryCheck,
//     bounded retries up to ~6.5s so a slow return transfer
//     still lands a check), on every Haywire-owned lobby
//     return teleport (match end / instance spike / template
//     editor — WorldBridge.returnPlayerToLobby), and when a
//     selector spot is (re)set by command. While the only
//     player is in the editor the lobby chunk unloads and
//     drops these non-persistent props; the return checks
//     respawn the one global set (2026-12-28).
//   - First entry per world also scans for leftovers and
//     removes them: Haywire_Selector_* NPCs from the old design
//     (the ~250 duplicates) and untracked nameplated props from
//     the nameplate era. Tracked bodies are never touched.
//   - A tracked body that somehow died is respawned on the
//     next lobby entry — and only then. Nothing checks while
//     nobody is entering.
//   - Shutdown removes every tracked body; props do not
//     persist anyway, so a hard stop leaves nothing behind.
public final class SelectorPropManager {

    private record Body(Ref<EntityStore> ref, World world, UUID uuid,
                        Ref<EntityStore> labelRef, UUID labelUuid,
                        double x, double y, double z, String idleSet) {
    }

    // Idle animation-set candidates, best first. "Idle" is the
    // set NPC roles stand in; the rest cover models that name
    // their resting loop differently. Runtime fallback: any set
    // whose name contains "Idle" (see chooseIdleSet).
    static final List<String> IDLE_SET_CANDIDATES =
            List.of("Idle", "IdlePassive", "PassiveIdle", "Idle_Passive");

    private final GameConfig config;
    private final Consumer<String> log;
    private final ToDoubleFunction<String> scaleFor;
    private final ToDoubleFunction<String> nameplateOffsetFor;
    private final Map<String, Body> bodies = new HashMap<>();
    // Spawn reservations: entry checks are idempotent and global
    // (one manager per lobby world, shared by every bridge), but
    // spawns land async on the world thread — without a
    // reservation, two players entering together could both see
    // "no body" and spawn two. Reserved under this monitor.
    private final Set<String> pendingSpawns = new HashSet<>();
    private final Set<String> scannedWorlds = new HashSet<>();
    private final Set<String> warnedSpawnFailure = new HashSet<>();
    private final Set<String> warnedMissingLabel = new HashSet<>();
    private final Set<String> loggedAnimationSets = new HashSet<>();

    public SelectorPropManager(GameConfig config, Consumer<String> log,
                               ToDoubleFunction<String> scaleFor) {
        this(config, log, scaleFor, null);
    }

    public SelectorPropManager(GameConfig config, Consumer<String> log,
                               ToDoubleFunction<String> scaleFor,
                               ToDoubleFunction<String> nameplateOffsetFor) {
        this.config = config;
        this.log = log;
        this.scaleFor = scaleFor == null ? typeId -> 1.0 : scaleFor;
        this.nameplateOffsetFor = nameplateOffsetFor == null
                ? typeId -> 0.0 : nameplateOffsetFor;
    }

    // Where the image label sits: entity Y offset above the
    // selector spot, anchored to the model's bounding-box top
    // plus a small clearance and the per-animal config offset
    // (SelectorNameplateOffset key kept so saved configs keep
    // working). Pure, for the harness.
    static final double LABEL_HEAD_CLEARANCE = 0.30;

    public static double labelOffset(double modelTopY, double configOffset) {
        return modelTopY + LABEL_HEAD_CLEARANCE + configOffset;
    }

    // Image-label model asset id per animal, e.g.
    // "Haywire_Label_Pig". Pure, for the harness.
    public static String labelAssetId(AnimalType type) {
        return "Haywire_Label_" + type.displayName();
    }

    // Old nameplate texts, kept only so the leftover scan still
    // recognises nameplate-era selector props.
    public static String nameplateNameText(AnimalType type) {
        return type.displayName().toUpperCase(java.util.Locale.ROOT);
    }

    public static String nameplateHintText(AnimalType type) {
        return "F / click to pick";
    }

    public static String nameplateText(AnimalType type) {
        return type.displayName() + " — F / click to pick";
    }

    // Pick the idle set from a model's real set names. Pure, for
    // the harness. Null = this model has no idle-like set; the
    // prop then stands still (logged once at spawn).
    public static String chooseIdleSet(Set<String> setNames) {
        if (setNames == null || setNames.isEmpty()) {
            return null;
        }
        for (String candidate : IDLE_SET_CANDIDATES) {
            if (setNames.contains(candidate)) {
                return candidate;
            }
        }
        String best = null;
        for (String name : setNames) {
            if (name != null && name.contains("Idle")
                    && (best == null || name.length() < best.length())) {
                best = name;
            }
        }
        return best;
    }

    // Which animal type is this entity UUID, or null when it is
    // not a tracked selector body. The UseEntity click path asks
    // this; the F-press fallback uses positions instead.
    public synchronized String typeOfBody(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        for (Map.Entry<String, Body> entry : bodies.entrySet()) {
            if (uuid.equals(entry.getValue().uuid())) {
                return entry.getKey();
            }
        }
        return null;
    }

    public synchronized int bodyCount() {
        return bodies.size();
    }

    // Make the lobby match the saved selector spots. Called ONLY
    // on lobby entry and on selector setup commands — never on a
    // timer. Idempotent: tracked bodies at their spot are left
    // alone except for re-asserting their idle animation.
    public void ensureOnLobbyEntry() {
        World lobby = WorldBridge.resolveLobbyWorld(config, log);
        if (lobby == null || !lobby.isAlive()) {
            return;
        }
        boolean firstScan;
        synchronized (this) {
            firstScan = scannedWorlds.add(lobby.getName());
        }
        if (firstScan) {
            removeLeftovers(lobby);
        }
        for (AnimalType type : AnimalType.ALL) {
            GameConfig.SelectorSpot spot = config.selectorSpot(type.id());
            Body body;
            synchronized (this) {
                body = bodies.get(type.id());
            }
            if (spot == null || !spot.set) {
                if (body != null) {
                    remove(type.id());
                }
                continue;
            }
            boolean wrongPlace = body != null
                    && (body.world() != lobby
                            || Math.abs(body.x() - spot.x) > 0.01
                            || Math.abs(body.y() - spot.y) > 0.01
                            || Math.abs(body.z() - spot.z) > 0.01);
            if (wrongPlace) {
                remove(type.id());
                body = null;
            }
            boolean pending;
            synchronized (this) {
                pending = pendingSpawns.contains(type.id());
            }
            if (body == null && !pending) {
                spawn(type, lobby, spot);
            } else if (body != null) {
                verifyAndAnimate(type, lobby, spot, body);
            }
        }
    }

    // Force one selector to respawn at its saved spot (setup
    // command just moved it, so the change shows immediately).
    public void respawn(String typeId) {
        remove(typeId);
        ensureOnLobbyEntry();
    }

    // Remove every selector body (shutdown).
    public void clearAll() {
        for (String typeId : new HashSet<>(bodies.keySet())) {
            remove(typeId);
        }
    }

    private void spawn(AnimalType type, World lobby, GameConfig.SelectorSpot spot) {
        synchronized (this) {
            if (bodies.containsKey(type.id()) || !pendingSpawns.add(type.id())) {
                return; // Tracked, or another entry already reserved it.
            }
        }
        safeExecute(lobby, () -> {
          try {
            try {
                ModelAsset asset = ModelAsset.getAssetMap().getAsset(type.modelId());
                if (asset == null) {
                    warnOnce(type, "model asset '" + type.modelId() + "' does not exist");
                    return;
                }
                Model model = Model.createScaledModel(asset,
                        (float) scaleFor.applyAsDouble(type.id()));
                String idleSet = chooseIdleSet(model.getAnimationSetMap().keySet());
                if (loggedAnimationSets.add(type.id())) {
                    log.accept("Haywire: " + type.displayName() + " selector model '"
                            + type.modelId() + "' animation sets: "
                            + model.getAnimationSetMap().keySet()
                            + " — idle set chosen: " + idleSet + ".");
                }
                EntityStore entityStore = lobby.getEntityStore();
                Store<EntityStore> store = entityStore.getStore();
                Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
                holder.addComponent(TransformComponent.getComponentType(),
                        new TransformComponent(new Vector3d(spot.x, spot.y, spot.z),
                                new Rotation3f(0.0f, (float) spot.yaw, 0.0f)));
                holder.addComponent(ModelComponent.getComponentType(),
                        new ModelComponent(model));
                holder.addComponent(BoundingBox.getComponentType(),
                        new BoundingBox(model.getBoundingBox()));
                UUIDComponent uuidComponent = UUIDComponent.randomUUID();
                holder.addComponent(UUIDComponent.getComponentType(), uuidComponent);
                holder.addComponent(NetworkId.getComponentType(),
                        new NetworkId(entityStore.takeNextNetworkId()));
                holder.addComponent(PropComponent.getComponentType(), PropComponent.get());
                // Right-click / F entity-use path (SelectorUseSystem).
                // The F aim-ray fallback covers it if the event
                // never fires for a prop; dedupe handles both firing.
                holder.addComponent(Interactable.getComponentType(), Interactable.INSTANCE);
                if (idleSet != null) {
                    ActiveAnimationComponent animations = new ActiveAnimationComponent();
                    animations.setPlayingAnimation(AnimationSlot.Movement, idleSet);
                    holder.addComponent(ActiveAnimationComponent.getComponentType(),
                            animations);
                }
                Ref<EntityStore> ref = store.addEntity(holder, AddReason.SPAWN);
                if (ref == null || !ref.isValid()) {
                    warnOnce(type, "did not spawn");
                    return;
                }
                // Image label above the head, fixed facing at
                // the selector's saved yaw (Alayna: fixed angle
                // is cleanest; no engine billboard in 0.8.3).
                // Clean-room quad + PNG, generic placeholder art
                // for human artists to replace. The label model
                // asset ships only after its PNG is in the repo
                // (snapshot pushes are text-only), so until then
                // this selector honestly has NO label — logged
                // once, no nameplate fallback.
                double modelTop = model.getBoundingBox() == null ? 1.0
                        : model.getBoundingBox().max.y;
                Ref<EntityStore> labelRef = null;
                UUID labelUuid = null;
                try {
                    ModelAsset labelAsset = ModelAsset.getAssetMap()
                            .getAsset(labelAssetId(type));
                    if (labelAsset == null) {
                        if (warnedMissingLabel.add(type.id())) {
                            log.accept("Haywire: no image label for the "
                                    + type.displayName() + " selector yet (asset '"
                                    + labelAssetId(type) + "' not in the pack —"
                                    + " its PNG upload is still pending); the"
                                    + " animal stands unlabelled but pickable.");
                        }
                    } else {
                        Model labelModel = Model.createScaledModel(labelAsset, 1.0f);
                        Holder<EntityStore> labelHolder = EntityStore.REGISTRY.newHolder();
                        labelHolder.addComponent(TransformComponent.getComponentType(),
                                new TransformComponent(new Vector3d(spot.x,
                                        spot.y + labelOffset(modelTop,
                                                nameplateOffsetFor.applyAsDouble(type.id())),
                                        spot.z),
                                        new Rotation3f(0.0f, (float) spot.yaw, 0.0f)));
                        labelHolder.addComponent(ModelComponent.getComponentType(),
                                new ModelComponent(labelModel));
                        labelHolder.addComponent(BoundingBox.getComponentType(),
                                new BoundingBox(labelModel.getBoundingBox()));
                        UUIDComponent labelUuidComponent = UUIDComponent.randomUUID();
                        labelHolder.addComponent(UUIDComponent.getComponentType(),
                                labelUuidComponent);
                        labelHolder.addComponent(NetworkId.getComponentType(),
                                new NetworkId(entityStore.takeNextNetworkId()));
                        labelHolder.addComponent(PropComponent.getComponentType(),
                                PropComponent.get());
                        labelRef = store.addEntity(labelHolder, AddReason.SPAWN);
                        if (labelRef != null && labelRef.isValid()) {
                            labelUuid = labelUuidComponent.getUuid();
                        } else {
                            labelRef = null;
                        }
                    }
                } catch (RuntimeException labelError) {
                    log.accept("Haywire: " + type.displayName()
                            + " image label failed (" + labelError
                            + ") — animal still pickable.");
                }
                synchronized (this) {
                    bodies.put(type.id(), new Body(ref, lobby, uuidComponent.getUuid(),
                            labelRef, labelUuid,
                            spot.x, spot.y, spot.z, idleSet));
                }
                warnedSpawnFailure.remove(type.id());
                log.accept("Haywire: " + type.displayName()
                        + " selector standing in the lobby at ("
                        + spot.x + ", " + spot.y + ", " + spot.z + ")"
                        + (idleSet == null ? " (no idle set — standing still)"
                                : " (idle: " + idleSet + ")")
                        + " — F or right-click it to pick the "
                        + type.displayName() + ".");
            } catch (RuntimeException error) {
                warnOnce(type, "spawn failed (" + error + ")");
            } finally {
                synchronized (this) {
                    pendingSpawns.remove(type.id());
                }
            }
          } catch (RuntimeException ignored) {
            synchronized (this) {
                pendingSpawns.remove(type.id());
            }
          }
        });
    }

    // Entry check for a tracked body: still there -> re-assert
    // idle (cheap, entry-only); vanished -> respawn
    // once, here, instead of a poll noticing later.
    private void verifyAndAnimate(AnimalType type, World lobby,
                                  GameConfig.SelectorSpot spot, Body body) {
        safeExecute(lobby, () -> {
            try {
                Ref<EntityStore> ref = body.ref();
                Store<EntityStore> store = ref != null && ref.isValid() ? ref.getStore() : null;
                UUIDComponent uuid = store == null ? null
                        : store.getComponent(ref, UUIDComponent.getComponentType());
                if (uuid == null || !body.uuid().equals(uuid.getUuid())) {
                    // Stale ref: re-resolve by UUID (section reload
                    // gives a new Ref, same UUID).
                    Ref<EntityStore> fresh = lobby.getEntityStore()
                            .getRefFromUUID(body.uuid());
                    if (fresh == null || !fresh.isValid()) {
                        synchronized (this) {
                            bodies.remove(type.id());
                        }
                        log.accept("Haywire: " + type.displayName()
                                + " selector body vanished — respawning at its spot.");
                        spawn(type, lobby, spot);
                        return;
                    }
                    ref = fresh;
                    store = ref.getStore();
                    synchronized (this) {
                        bodies.put(type.id(), new Body(fresh, lobby, body.uuid(),
                                body.labelRef(), body.labelUuid(),
                                body.x(), body.y(), body.z(), body.idleSet()));
                    }
                }
                if (body.idleSet() != null && store != null) {
                    ActiveAnimationComponent animations = store.getComponent(
                            ref, ActiveAnimationComponent.getComponentType());
                    if (animations == null) {
                        animations = new ActiveAnimationComponent();
                        store.putComponent(ref,
                                ActiveAnimationComponent.getComponentType(), animations);
                    }
                    animations.setPlayingAnimation(AnimationSlot.Movement, body.idleSet());
                }
                if (store != null && body.labelUuid() != null
                        && lobby.getEntityStore().getRefFromUUID(body.labelUuid()) == null) {
                    // Label vanished (chunk unload drops
                    // non-persistent props): respawn the pair so
                    // exactly one of each stands. A selector whose
                    // label asset is still pending has labelUuid
                    // null and is left alone — no respawn loop.
                    synchronized (this) {
                        bodies.remove(type.id());
                    }
                    removeBody(lobby, ref, body.uuid());
                    removeBody(lobby, body.labelRef(), body.labelUuid());
                    log.accept("Haywire: " + type.displayName()
                            + " selector image label vanished — respawning selector.");
                    spawn(type, lobby, spot);
                }
            } catch (RuntimeException ignored) {
                // Next lobby entry retries.
            }
        });
    }

    private void remove(String typeId) {
        Body body;
        synchronized (this) {
            body = bodies.remove(typeId);
        }
        if (body == null) {
            return;
        }
        safeExecute(body.world(), () -> {
            removeBody(body.world(), body.ref(), body.uuid());
            removeBody(body.world(), body.labelRef(), body.labelUuid());
        });
    }

    private void removeBody(World world, Ref<EntityStore> ref, UUID uuid) {
        try {
            if ((ref == null || !ref.isValid()) && uuid != null) {
                ref = world.getEntityStore().getRefFromUUID(uuid);
            }
            if (ref != null && ref.isValid()) {
                ref.getStore().removeEntity(ref, RemoveReason.REMOVE);
            }
        } catch (RuntimeException error) {
            log.accept("Haywire: could not remove a selector body: " + error);
        }
    }

    // First-entry cleanup: remove everything selector-shaped that
    // this run does not track —
    //   - Haywire_Selector_* NPCs persisted by the old design
    //     (Alayna's ~50-per-spot duplicates, 2026-12-26), and
    //   - untracked props carrying a Haywire selector nameplate
    //     (a previous run's props, if any ever persisted).
    // Runs once per world per server run, on lobby entry only.
    private void removeLeftovers(World lobby) {
        safeExecute(lobby, () -> {
            try {
                Set<UUID> tracked = new HashSet<>();
                synchronized (this) {
                    bodies.values().forEach(body -> {
                        tracked.add(body.uuid());
                        if (body.labelUuid() != null) tracked.add(body.labelUuid());
                    });
                }
                Set<String> selectorTexts = new HashSet<>();
                for (AnimalType type : AnimalType.ALL) {
                    selectorTexts.add(nameplateText(type));
                    selectorTexts.add(nameplateNameText(type));
                    selectorTexts.add(nameplateHintText(type));
                }
                Store<EntityStore> store = lobby.getEntityStore().getStore();
                List<Ref<EntityStore>> leftovers = new ArrayList<>();
                store.forEachChunk(Query.and(UUIDComponent.getComponentType()),
                        (chunk, commandBuffer) -> {
                            for (int i = 0; i < chunk.size(); i++) {
                                UUIDComponent uuid = chunk.getComponent(
                                        i, UUIDComponent.getComponentType());
                                if (uuid == null || tracked.contains(uuid.getUuid())) {
                                    continue;
                                }
                                NPCComponent npc = chunk.getComponent(
                                        i, NPCComponent.getComponentType());
                                if (npc != null && npc.getRole() != null) {
                                    String role = npc.getRole().getRoleName();
                                    if (role != null && role.startsWith("Haywire_Selector_")) {
                                        leftovers.add(chunk.getReferenceTo(i));
                                        continue;
                                    }
                                }
                                Nameplate nameplate = chunk.getComponent(
                                        i, Nameplate.getComponentType());
                                if (nameplate != null
                                        && selectorTexts.contains(nameplate.getText())) {
                                    leftovers.add(chunk.getReferenceTo(i));
                                }
                            }
                        });
                for (Ref<EntityStore> ref : leftovers) {
                    if (ref != null && ref.isValid()) {
                        ref.getStore().removeEntity(ref, RemoveReason.REMOVE);
                    }
                }
                if (!leftovers.isEmpty()) {
                    log.accept("Haywire: removed " + leftovers.size()
                            + " leftover selector animal(s) from the lobby"
                            + " (old NPC selectors / untracked props) — fresh"
                            + " prop selectors stand at the saved spots.");
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: selector leftover scan failed (" + error
                        + ") — selectors still spawn; duplicates, if any, are"
                        + " old NPC bodies and can be removed in game.");
            }
        });
    }

    private void warnOnce(AnimalType type, String problem) {
        if (warnedSpawnFailure.add(type.id())) {
            log.accept("Haywire: the " + type.displayName() + " selector " + problem
                    + ". Picking still works with /haywire animal select --animal="
                    + type.id() + " until it stands.");
        }
    }

    private void safeExecute(World world, Runnable work) {
        if (world == null) {
            return;
        }
        try {
            if (world.isAlive()) {
                world.execute(work);
            }
        } catch (RuntimeException ignored) {
            // Dead world: next lobby entry on a live one retries.
        }
    }
}
