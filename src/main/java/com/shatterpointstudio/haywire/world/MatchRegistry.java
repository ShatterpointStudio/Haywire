package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.builtin.instances.InstancesPlugin;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.event.events.player.PlayerChatEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerInputActionEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.config.AnimalConfig;
import com.shatterpointstudio.haywire.config.FarmerConfig;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.AnimalType;
import com.shatterpointstudio.haywire.game.BlockEditPolicy;
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.game.LobbyManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

// MatchRegistry — concurrent Barn Escape matches.
// ===============================================
// BEGINNER NOTE — what is this file?
// Haywire used to have exactly one HaywireGame + WorldBridge +
// DummySpawner, so exactly one match could run at a time and
// the lobby queue stayed shut until it ended. This registry is
// the concurrent-matches core:
//
//   - ONE permanent LOBBY context: a HaywireGame that never
//     leaves LOBBY and owns the shared queue/countdown, a
//     WorldBridge that polls the pads and announces the
//     countdown, and a DummySpawner for the dummy bodies
//     standing on the pads.
//   - ONE MATCH context per running match, created the moment
//     the lobby countdown finishes: its own HaywireGame (rules,
//     tasks, pens, points), its own WorldBridge (farm copy,
//     morphs, cameras, HUDs, carry, gates, station signs) and
//     its own DummySpawner (farm dummy bodies). Nothing match-
//     scoped is shared between contexts, so matches cannot
//     rewrite each other's state.
//   - The queue REOPENS immediately after a launch: the next
//     cohort queues while earlier matches play. Its countdown
//     only runs while a match slot is free (MaxConcurrentMatches
//     in match.json, default 5), no farm copy is PREPARING
//     (instance spawning is serialised — template copies are
//     never spawned two at a time), and no instance spike is
//     live. While held, queued players are told why (throttled).
//   - A player OWNERSHIP map (player/dummy id -> match) is the
//     single answer to "whose match is this?": pads and queue
//     joins refuse owned players, input actions / clicks /
//     task-sign interactions / ECS systems dispatch to the
//     owner's bridge/game, reconnect polls only ever rejoin a
//     player to their OWN match, chat is scoped per match, and
//     cleanup sweeps skip other matches' players and copies.
//
// THREADING: registry state is guarded by synchronizing on the
// registry, but game/bridge calls are always made OUTSIDE that
// lock (snapshot first), because match games call back into
// the registry from their lifecycle hooks while holding their
// own lock. Launch runs under the lobby game's lock (countdown
// tick / skip) and only takes the registry lock briefly to
// register the new context before preparing it.
public final class MatchRegistry {

    // One running (or preparing / end-screen) match.
    public static final class MatchContext {
        private final long id;
        private final HaywireGame game;
        private final WorldBridge bridge;
        private final DummySpawner dummySpawner;
        private final List<LobbyManager.LobbyEntry> pendingEntries;
        private final String farmerId;
        private final List<String> animalIds;
        private final List<String> dummyIds;
        private final Set<String> rosterIds;

        private MatchContext(long id, HaywireGame game, WorldBridge bridge,
                             DummySpawner dummySpawner,
                             List<LobbyManager.LobbyEntry> pendingEntries,
                             LobbyManager.RoleAssignment assignment) {
            this.id = id;
            this.game = game;
            this.bridge = bridge;
            this.dummySpawner = dummySpawner;
            this.pendingEntries = List.copyOf(pendingEntries);
            this.farmerId = assignment.farmerId();
            this.animalIds = assignment.animalIds();
            this.dummyIds = assignment.dummyIds();
            Set<String> roster = new LinkedHashSet<>();
            if (farmerId != null) roster.add(farmerId);
            roster.addAll(animalIds);
            this.rosterIds = Set.copyOf(roster);
        }

        // Match number = session generation, unique per match.
        public long id() { return id; }
        public HaywireGame game() { return game; }
        public WorldBridge bridge() { return bridge; }
        public DummySpawner dummySpawner() { return dummySpawner; }
        public String farmerId() { return farmerId; }
        public List<String> animalIds() { return animalIds; }
        public List<String> dummyIds() { return dummyIds; }
        public Set<String> rosterIds() { return rosterIds; }
        public List<LobbyManager.LobbyEntry> pendingEntries() { return pendingEntries; }
        public boolean isTestMatch() { return !dummyIds.isEmpty(); }

        // One human line naming this match, for status output
        // and ambiguous-command refusals.
        public String describe() {
            World copy = bridge.sessionWorldForStatus();
            return "match #" + id + " (" + game.getState()
                    + ", " + animalIds.size() + " animal(s)"
                    + (dummyIds.isEmpty() ? "" : ", " + dummyIds.size() + " dummy/dummies")
                    + (copy == null ? ", farm copy not ready"
                                    : ", farm copy '" + copy.getName() + "'")
                    + ")";
        }
    }

    // Result of resolving "which match does this command mean?"
    // Exactly one of these holds: context != null (that match),
    // lobbyCountdown (the shared queue countdown — skip only),
    // or error != null (chat-ready refusal naming the matches).
    public record Resolution(MatchContext context, boolean lobbyCountdown, String error) {
        public boolean resolved() { return error == null; }
    }

    private final GameConfig config;
    private final AnimalConfig chickenConfig;
    private final java.util.Map<String, AnimalConfig> animalConfigs;
    private final FarmerConfig farmerConfig;
    private final Consumer<String> log;
    // Permission that marks an operator for building (the
    // instance-edit command node): operators build in the
    // lobby / template editor and keep their map there;
    // everyone else is adventure, no block edits, no map.
    // Null (harness / not wired) = nobody is an operator,
    // the safe default.
    private final String operatorPermission;

    // The permanent lobby context.
    private final HaywireGame lobbyGame;
    private final WorldBridge lobbyBridge;
    private final DummySpawner lobbyDummySpawner;
    // Global selector lifecycle: ONE manager for the lobby
    // world, shared by every bridge (see WorldBridge).
    private final SelectorPropManager selectorProps;

    // Live match contexts by id, in launch order, plus the
    // player ownership map. Guarded by synchronizing on this.
    private final Map<Long, MatchContext> contexts = new LinkedHashMap<>();
    private final Map<String, MatchContext> ownerByPlayerId = new LinkedHashMap<>();
    // Players locked out of block edits by a match: roster
    // from launch until they are back in the lobby. Kept
    // past context removal (match end starts the return
    // teleport, then frees the slot) so the brief farm-copy
    // return window cannot be used to break blocks, and past
    // a disconnect so rejoining elsewhere stays locked until
    // a lobby entry. Guarded by synchronizing on this.
    private final Set<String> blockEditLockedPlayerIds = new LinkedHashSet<>();

    private long nextGeneration = 1;
    private int consecutiveSpawnFailures = 0;
    private boolean ecsRotationActive = false;
    private InstanceSpike spike = null;

    // Held-countdown message throttle: one explanation a minute
    // to the queued players while the gate stays shut for the
    // same reason, never one per second.
    private long lastHeldMessageMs = 0;
    private String lastHeldReason = null;
    private int tickFailuresLogged = 0;

    public MatchRegistry(GameConfig config, AnimalConfig chickenConfig,
                         FarmerConfig farmerConfig, Consumer<String> log) {
        this(config, chickenConfig, farmerConfig, log, null);
    }

    public MatchRegistry(GameConfig config, AnimalConfig chickenConfig,
                         FarmerConfig farmerConfig, Consumer<String> log,
                         java.util.Map<String, AnimalConfig> animalConfigs) {
        this(config, chickenConfig, farmerConfig, log, animalConfigs, null);
    }

    public MatchRegistry(GameConfig config, AnimalConfig chickenConfig,
                         FarmerConfig farmerConfig, Consumer<String> log,
                         java.util.Map<String, AnimalConfig> animalConfigs,
                         String operatorPermission) {
        this.operatorPermission = operatorPermission;
        this.config = config;
        this.chickenConfig = chickenConfig;
        this.animalConfigs = animalConfigs == null
                ? java.util.Map.of() : java.util.Map.copyOf(animalConfigs);
        this.farmerConfig = farmerConfig;
        this.log = log;
        this.lobbyGame = new HaywireGame(config, chickenConfig, farmerConfig,
                new java.util.Random(), log, animalConfigs);
        this.lobbyDummySpawner = new DummySpawner(config, log, animalConfigs);
        this.selectorProps = new SelectorPropManager(config, log,
                typeId -> lobbyGame.animalConfig(typeId).scale,
                        typeId -> lobbyGame.animalConfig(typeId).selectorNameplateOffset);
        this.lobbyBridge = new WorldBridge(lobbyGame, config, lobbyDummySpawner, log, selectorProps);
        lobbyGame.setMatchListener(lobbyBridge);
        lobbyGame.setLaunchHandler(this::launchMatch);
        lobbyGame.getLobby().setCountdownGate(this::countdownGateOpen);
        lobbyGame.getLobby().setJoinBlocker(this::isInMatch);
        wireBridgeGuards(lobbyBridge);
    }

    // The lobby trio. HaywirePlugin passes these to the existing
    // commands as a facade until they are rewired to the
    // registry: queue/pad/setup reads stay correct, match-scoped
    // command actions must resolve through this registry instead
    // (see resolveMatchForCommand / resolveSkipTarget).
    public HaywireGame lobbyGame() { return lobbyGame; }
    public WorldBridge lobbyBridge() { return lobbyBridge; }
    public DummySpawner lobbyDummySpawner() { return lobbyDummySpawner; }
    public LobbyManager lobby() { return lobbyGame.getLobby(); }
    public GameConfig config() { return config; }

    public void setSpike(InstanceSpike spike) {
        synchronized (this) {
            this.spike = spike;
        }
    }

    // Carry-rotation ECS availability, applied to the lobby
    // bridge and every match bridge created from now on.
    public void setEcsRotationActive(boolean active) {
        List<WorldBridge> bridges = new ArrayList<>();
        synchronized (this) {
            ecsRotationActive = active;
            bridges.add(lobbyBridge);
            for (MatchContext context : contexts.values()) {
                bridges.add(context.bridge());
            }
        }
        bridges.forEach(bridge -> bridge.setEcsRotationActive(active));
    }

    // PlayerReadyEvent (join + every world transfer): run the
    // lobby-entry stale-effect check once, bounded retries if
    // still loading. Never a per-second poll.
    public void onPlayerReady(com.hypixel.hytale.server.core.universe.PlayerRef playerRef) {
        lobbyBridge.onLobbyEntryCheck(playerRef);
    }

    public void startLobby() {
        lobbyGame.startLobby();
    }

    // ---- gate / capacity ----

    public int maxConcurrentMatches() {
        return Math.max(1, config.maxConcurrentMatches);
    }

    public synchronized int activeMatchCount() {
        return contexts.size();
    }

    public synchronized boolean hasActiveSessions() {
        return !contexts.isEmpty();
    }

    public synchronized List<MatchContext> activeMatches() {
        return List.copyOf(contexts.values());
    }

    public boolean isPreparing() {
        for (MatchContext context : activeMatches()) {
            if (context.game().getState() == GameState.PREPARING) {
                return true;
            }
        }
        return false;
    }

    private boolean spikeActive() {
        InstanceSpike current;
        synchronized (this) {
            current = spike;
        }
        return current != null && current.isActive();
    }

    // Why the next countdown is held, or null when it may run.
    // Preparing is a seconds-long hold and stays silent in chat;
    // cap-full and spike holds are explained to queued players.
    public String heldReason() {
        if (activeMatchCount() >= maxConcurrentMatches()) {
            return "cap";
        }
        if (isPreparing()) {
            return "preparing";
        }
        if (spikeActive()) {
            return "spike";
        }
        if (templateEditorOccupied()) {
            return "editor";
        }
        return null;
    }

    // Someone is inside the farm template EDIT world: spawning a
    // copy now would hit its database lock (and the prepare path
    // would burn a spawn-failure strike requeueing). Hold the
    // countdown instead, with an explanation, until they leave.
    // An EMPTY loaded editor does not hold anything — the
    // prepare path unloads it before spawning, as before.
    private boolean templateEditorOccupied() {
        String template = config.farmTemplateName();
        if (template == null || template.isEmpty()) return false;
        Universe universe = Universe.get();
        if (universe == null) return false;
        World editWorld = universe.getWorld(
                "instance-edit-" + InstancesPlugin.safeName(template));
        return editWorld != null && editWorld.getPlayerCount() > 0;
    }

    public boolean countdownGateOpen() {
        return heldReason() == null;
    }

    // Setup/spike gate: farm setup and the instance spike must
    // never run while any match session is live (they rewrite
    // the template/config every live copy was built from).
    // Null = allowed; otherwise a chat-ready refusal.
    public String setupRefusal() {
        List<MatchContext> active = activeMatches();
        if (active.isEmpty()) {
            return null;
        }
        return "Haywire: setup is locked while " + active.size()
                + " match(es) are running (" + describeAll(active)
                + ") — wait for them to finish, then set up. Nothing was changed.";
    }

    private static String describeAll(List<MatchContext> matches) {
        List<String> parts = new ArrayList<>();
        for (MatchContext context : matches) {
            parts.add(context.describe());
        }
        return String.join("; ", parts);
    }

    // ---- ownership ----

    public synchronized MatchContext contextForPlayer(String playerId) {
        return playerId == null ? null : ownerByPlayerId.get(playerId);
    }

    public boolean isInMatch(String playerId) {
        return contextForPlayer(playerId) != null;
    }

    // Nobody takes damage in Haywire: match roster, plus
    // anyone still locked by a match on the end-screen /
    // return-to-lobby trip (same lock as block edits).
    public boolean isDamageProtected(String playerId) {
        return playerId != null
                && (isInMatch(playerId) || isBlockEditLocked(playerId));
    }

    // A match player respawned (death slipped through):
    // their own bridge restores role spawn/morph/camera.
    // Non-match respawns are none of Haywire's business.
    public void onMatchRespawn(String playerId) {
        MatchContext context = contextForPlayer(playerId);
        if (context != null) {
            context.bridge().onRespawnRestore(playerId);
        }
    }

    // Is this player an operator for building purposes?
    // Permission checks can throw for a half-loaded player;
    // a failure means "not an operator" (adventure rules),
    // never a crash in a block-edit event.
    public boolean isOperator(PlayerRef playerRef) {
        if (playerRef == null || operatorPermission == null) {
            return false;
        }
        try {
            return playerRef.hasPermission(operatorPermission);
        } catch (RuntimeException error) {
            return false;
        }
    }

    public synchronized boolean isBlockEditLocked(String playerId) {
        return playerId != null && blockEditLockedPlayerIds.contains(playerId);
    }

    // The one block-edit judgement every damage/break/place
    // system uses (see BlockEditPolicy). taskAllows is for a
    // future specific task that needs breaking: it must be
    // true only for that task's exact player/target/window.
    // No current task allows it, so callers pass false.
    public boolean mayEditBlocks(PlayerRef playerRef, boolean taskAllows) {
        if (playerRef == null) {
            return false;
        }
        String playerId = playerRef.getUuid().toString();
        boolean matchLocked = isInMatch(playerId) || isBlockEditLocked(playerId);
        return BlockEditPolicy.mayEditBlocks(
                isOperator(playerRef), matchLocked, taskAllows);
    }

    // A match player is back in the lobby: block edits follow
    // the normal operator rule again. Called by the bridges
    // on confirmed lobby arrival / lobby entry only.
    public synchronized void unlockBlockEdits(String playerId) {
        if (playerId != null) {
            blockEditLockedPlayerIds.remove(playerId);
        }
    }

    // Is this player a COW animal in a live match right now
    // (scramble or playing)? Used by CowActionAnimationSystem
    // to swap the cow's dig/use/activate swing for its hurt
    // animation. The animal-list check matters: animalTypeOf
    // defaults to chicken for anyone not recorded, so the
    // farmer must be excluded by list membership, not by type.
    // Lobby/end-screen cows are not morphed in play, so they
    // keep normal animations.
    public boolean isCowInPlay(String playerId) {
        MatchContext context = contextForPlayer(playerId);
        if (context == null) {
            return false;
        }
        HaywireGame game = context.game();
        GameState state = game.getState();
        if (state != GameState.SCRAMBLE && state != GameState.PLAYING) {
            return false;
        }
        return game.getAnimalIds().contains(playerId)
                && game.animalTypeOf(playerId) == AnimalType.COW;
    }

    // Bridge guards: a bridge may only touch its own match's
    // players (the lobby bridge: only players in no match), and
    // partial-copy cleanup may never remove a live copy owned
    // by another context or the spike.
    private void wireBridgeGuards(WorldBridge bridge) {
        bridge.setOwnedElsewhereGuard(playerId -> {
            MatchContext owner = contextForPlayer(playerId);
            return owner != null && owner.bridge() != bridge;
        });
        bridge.setProtectedWorldGuard(this::isProtectedWorld);
        bridge.setOperatorGuard(this::isOperator);
        bridge.setLobbyArrivalHandler(this::unlockBlockEdits);
    }

    // Is this world a live farm copy owned by a match context
    // (or the spike)? Partial-copy cleanup anywhere must skip
    // protected worlds — an owned copy can be momentarily empty
    // before its players teleport in or just after they leave.
    public boolean isProtectedWorld(World world) {
        if (world == null) return false;
        for (MatchContext context : activeMatches()) {
            if (context.bridge().sessionWorldForStatus() == world) {
                return true;
            }
        }
        InstanceSpike current;
        synchronized (this) {
            current = spike;
        }
        return current != null && current.spikeWorldForProtection() == world;
    }

    // ---- launch ----

    // Lobby countdown finished: assign roles from the shared
    // queue, build a fresh match context, register ownership,
    // and start preparing its farm copy. The queue stays OPEN —
    // the next cohort can queue straight away; only its
    // countdown waits for a free slot / finished preparation.
    private void launchMatch() {
        String held = heldReason();
        if (held != null) {
            // Gate shut in the same moment the countdown finished
            // (spike started, last slot taken): hold the cohort
            // at a short countdown instead of launching over the
            // cap or dropping their queue.
            lobby().rearmCountdown(10);
            log.accept("Haywire: match launch held (" + held + ") — countdown re-armed at 10s.");
            announceHeld(held, true);
            return;
        }
        List<LobbyManager.LobbyEntry> pending = lobby().queuedEntries();
        LobbyManager.RoleAssignment assignment;
        try {
            assignment = lobby().assignRoles();
        } catch (IllegalStateException belowMinimum) {
            // Someone stepped off in the same second the countdown
            // finished. Nobody launches; the queue keeps whoever
            // is left and a fresh countdown starts when the
            // minimum is met again.
            log.accept("Haywire: match launch aborted — " + belowMinimum.getMessage());
            lobbyBridge.messagePlayers(realIds(pending),
                    "Haywire: the match could not start — not enough players queued. "
                            + "Queue up again to start a match!");
            return;
        }
        long generation;
        int failures;
        boolean ecsActive;
        synchronized (this) {
            generation = nextGeneration++;
            failures = consecutiveSpawnFailures;
            ecsActive = ecsRotationActive;
        }
        HaywireGame matchGame = new HaywireGame(config, chickenConfig, farmerConfig,
                new java.util.Random(), log, animalConfigs);
        DummySpawner matchSpawner = new DummySpawner(config, log, animalConfigs);
        WorldBridge matchBridge = new WorldBridge(matchGame, config, matchSpawner, log, selectorProps);
        matchGame.markAsMatchContext();
        matchGame.setMatchListener(matchBridge);
        matchGame.setConsecutiveSpawnFailures(failures);
        matchBridge.setEcsRotationActive(ecsActive);
        wireBridgeGuards(matchBridge);
        MatchContext context = new MatchContext(generation, matchGame, matchBridge,
                matchSpawner, pending, assignment);
        matchGame.setLifecycleHandler(new HaywireGame.LifecycleHandler() {
            @Override public void onInstanceReady(HaywireGame game) {
                handleInstanceReady(context);
            }
            @Override public void onPrepareFailed(HaywireGame game,
                    List<LobbyManager.LobbyEntry> pendingEntries, boolean requeued,
                    String reason, List<String> realPlayerIds) {
                handlePrepareFailed(context, pendingEntries, requeued);
            }
            @Override public void onMatchFinished(HaywireGame game) {
                handleMatchFinished(context);
            }
        });
        synchronized (this) {
            contexts.put(context.id(), context);
            for (String playerId : context.rosterIds()) {
                ownerByPlayerId.put(playerId, context);
                blockEditLockedPlayerIds.add(playerId);
            }
        }
        log.accept("Haywire: match #" + generation + " launched ("
                + activeMatchCount() + "/" + maxConcurrentMatches()
                + " farm slot(s) in use) — queue reopened for the next match.");
        // Preparing may fail synchronously (bad layout/template):
        // the lifecycle hook then removes this context again
        // before this call returns. That is expected.
        matchGame.beginAssignedMatch(pending, assignment, generation);
    }

    private static List<String> realIds(List<LobbyManager.LobbyEntry> entries) {
        List<String> ids = new ArrayList<>();
        for (LobbyManager.LobbyEntry entry : entries) {
            if (!entry.isDummy()) ids.add(entry.playerId());
        }
        return ids;
    }

    // Farm copy ready, scramble about to start: the cohort's
    // lobby pad entries and pad dummy bodies have done their
    // job. Removing them now (not at launch) is what lets a
    // preparation failure requeue everyone exactly where they
    // stand, with no pad churn and bodies still on the pads.
    private void handleInstanceReady(MatchContext context) {
        synchronized (this) {
            consecutiveSpawnFailures = 0;
        }
        lobbyBridge.forgetPadEntries(context.rosterIds());
        for (String dummyId : context.dummyIds()) {
            lobbyDummySpawner.removeDummy(dummyId);
        }
    }

    // Farm copy could not be prepared. Free the slot and the
    // players first, then requeue the cohort into the shared
    // queue (merge — new queuers keep their seats; overflow is
    // told honestly) or unqueue them (second failure), removing
    // pad dummy bodies only when they truly leave the queue.
    private void handlePrepareFailed(MatchContext context,
                                     List<LobbyManager.LobbyEntry> pendingEntries,
                                     boolean requeued) {
        removeContext(context);
        // Never left the lobby: no block-edit lock to keep.
        synchronized (this) {
            blockEditLockedPlayerIds.removeAll(context.rosterIds());
        }
        synchronized (this) {
            consecutiveSpawnFailures = requeued
                    ? context.game().getConsecutiveSpawnFailures() : 0;
        }
        if (!requeued) {
            for (String dummyId : context.dummyIds()) {
                lobbyDummySpawner.removeDummy(dummyId);
            }
            log.accept("Haywire: match #" + context.id()
                    + " preparation failed twice — cohort unqueued, slot freed ("
                    + activeMatchCount() + "/" + maxConcurrentMatches() + " in use).");
            return;
        }
        List<LobbyManager.LobbyEntry> overflow = lobby().restoreQueue(pendingEntries);
        if (!overflow.isEmpty()) {
            for (LobbyManager.LobbyEntry entry : overflow) {
                if (entry.isDummy()) {
                    lobbyDummySpawner.removeDummy(entry.playerId());
                }
            }
            lobbyBridge.messagePlayers(realIds(overflow),
                    "Haywire: the queue filled up while your match was preparing, "
                            + "so you could not be put back in it. Step off the pad "
                            + "and back on to queue again.");
            log.accept("Haywire: match #" + context.id() + " requeue overflow: "
                    + overflow.size() + " entr(ies) did not fit the shared queue.");
        }
        log.accept("Haywire: match #" + context.id()
                + " preparation failed — cohort requeued, slot freed ("
                + activeMatchCount() + "/" + maxConcurrentMatches() + " in use).");
    }

    private void handleMatchFinished(MatchContext context) {
        removeContext(context);
        // Returning players must not look like they stepped off
        // a pad (covers matches that ended during PREPARING,
        // before instance-ready forgot the pads), and their
        // stale click/freecam sweeps must run again on return.
        lobbyBridge.forgetPadEntries(context.rosterIds());
        lobbyBridge.forgetStaleChecks(context.rosterIds());
        log.accept("Haywire: match #" + context.id() + " finished — slot freed ("
                + activeMatchCount() + "/" + maxConcurrentMatches() + " in use).");
    }

    private void removeContext(MatchContext context) {
        synchronized (this) {
            contexts.remove(context.id(), context);
            ownerByPlayerId.values().removeIf(owner -> owner == context);
        }
    }

    // ---- ticking ----

    // Once a second (HaywirePlugin): every match ticks in
    // isolation, then the lobby countdown and pads. A dead farm
    // copy ends only its own match; one match throwing never
    // stops the others or the lobby.
    public void tickOneSecond() {
        for (MatchContext context : activeMatches()) {
            try {
                if (!context.bridge().checkFarmWorldHealth()) {
                    context.game().tickOneSecond();
                    context.bridge().pollStations();
                    context.bridge().pollPens();
                }
                context.bridge().pollReconnects();
            } catch (RuntimeException error) {
                logTickFailure("match #" + context.id(), error);
            }
        }
        try {
            lobbyGame.tickOneSecond();
            lobbyBridge.pollPads();
            // A slot may have freed (match finished) or a copy
            // finished preparing since the last join: start the
            // held countdown now instead of waiting for a join.
            lobby().refreshCountdown();
            announceHeldIfNeeded();
        } catch (RuntimeException error) {
            logTickFailure("lobby", error);
        }
    }

    // 25 ms fast tick: carry rotation / mount / aim per match.
    public void fastTick() {
        for (MatchContext context : activeMatches()) {
            try {
                context.bridge().carryTick();
            } catch (RuntimeException error) {
                logTickFailure("match #" + context.id() + " fast tick", error);
            }
        }
    }

    private void logTickFailure(String where, RuntimeException error) {
        if (tickFailuresLogged < 10) {
            tickFailuresLogged++;
            log.accept("Haywire: tick failed in " + where + ": " + error
                    + (tickFailuresLogged == 10 ? " (further tick failures suppressed)" : ""));
        }
    }

    // Tell queued real players why their countdown is held —
    // cap-full or spike, at most once a minute per reason.
    private void announceHeldIfNeeded() {
        if (lobby().queuedCount() < config.minTotalPlayers()) {
            lastHeldReason = null;
            return;
        }
        String held = heldReason();
        if (held == null || "preparing".equals(held)) {
            if (held == null) lastHeldReason = null;
            return;
        }
        announceHeld(held, false);
    }

    private void announceHeld(String held, boolean force) {
        long now = System.currentTimeMillis();
        if (!force && held.equals(lastHeldReason)
                && now - lastHeldMessageMs < 60_000) {
            return;
        }
        lastHeldReason = held;
        lastHeldMessageMs = now;
        String text = switch (held) {
            case "cap" -> "Haywire: all " + maxConcurrentMatches()
                    + " farm match(es) are running — you keep your place in the queue, "
                    + "and your countdown starts as soon as a farm frees up.";
            case "spike" -> "Haywire: an operator farm-instance test is running — "
                    + "you keep your place in the queue, and your countdown starts "
                    + "when it finishes.";
            case "editor" -> "Haywire: someone is building in the farm template editor — "
                    + "you keep your place in the queue, and your countdown starts "
                    + "when they leave it.";
            default -> null;
        };
        if (text == null) return;
        List<String> queuedReal = new ArrayList<>();
        for (LobbyManager.LobbyEntry entry : lobby().queuedEntries()) {
            if (!entry.isDummy()) queuedReal.add(entry.playerId());
        }
        lobbyBridge.messagePlayers(queuedReal, text);
    }

    // ---- shutdown ----

    // Every context's cleanup, each step isolated so one dead
    // world never skips the rest (plugin shutdown delegates).
    public void shutdownAll() {
        List<WorldBridge> bridges = new ArrayList<>();
        List<DummySpawner> spawners = new ArrayList<>();
        bridges.add(lobbyBridge);
        spawners.add(lobbyDummySpawner);
        for (MatchContext context : activeMatches()) {
            bridges.add(context.bridge());
            spawners.add(context.dummySpawner());
        }
        for (DummySpawner spawner : spawners) {
            try { spawner.clearAll(); }
            catch (RuntimeException e) { log.accept("Haywire shutdown: dummy clear failed: " + e); }
        }
        for (WorldBridge bridge : bridges) {
            try { bridge.exitAllFreecam("server shutting down"); } catch (RuntimeException e) { log.accept("Haywire shutdown: freecam exit failed: " + e); }
            try { bridge.unmorphAllPlayers(); } catch (RuntimeException e) { log.accept("Haywire shutdown: unmorph failed: " + e); }
            try { bridge.resetAllCameras(); } catch (RuntimeException e) { log.accept("Haywire shutdown: camera reset failed: " + e); }
            try { bridge.releaseAllCarryEffects(); } catch (RuntimeException e) { log.accept("Haywire shutdown: carry release failed: " + e); }
            try { bridge.clearStationMarkers(); } catch (RuntimeException e) { log.accept("Haywire shutdown: marker clear failed: " + e); }
            try { bridge.shutdownInstance(); } catch (RuntimeException e) { log.accept("Haywire shutdown: instance cleanup failed: " + e); }
            try { bridge.restoreAllGameModes(); } catch (RuntimeException e) { log.accept("Haywire shutdown: gamemode restore failed: " + e); }
        }
        synchronized (this) {
            blockEditLockedPlayerIds.clear();
        }
    }

    // ---- command resolution helpers ----
    // Operator test commands (skip / testpen / testescape /
    // testfill / press) must act on ONE match. Resolution order:
    // the sender's own match, else the sole running match, else
    // an honest ambiguous/none refusal naming every match — a
    // test action must never silently hit the wrong farm.

    public Resolution resolveMatchForCommand(String senderId) {
        MatchContext own = contextForPlayer(senderId);
        if (own != null) {
            return new Resolution(own, false, null);
        }
        List<MatchContext> active = activeMatches();
        if (active.size() == 1) {
            return new Resolution(active.get(0), false, null);
        }
        if (active.isEmpty()) {
            return new Resolution(null, false,
                    "Haywire: no match is running right now — queue on a pad first "
                            + "(test dummies: /haywiredummy add --role=animal --count=3 and "
                            + "/haywiredummy add --role=farmer --count=1).");
        }
        return new Resolution(null, false,
                "Haywire: " + active.size() + " matches are running (" + describeAll(active)
                        + ") and you are not in one of them, so this test action does not "
                        + "know which farm you mean. Run it from inside the match you mean.");
    }

    // Skip resolution: sender's match first; then a running (or
    // held) lobby countdown; then the sole match; else ambiguous.
    public Resolution resolveSkipTarget(String senderId) {
        MatchContext own = contextForPlayer(senderId);
        if (own != null) {
            return new Resolution(own, false, null);
        }
        if (lobby().isCountdownRunning()) {
            return new Resolution(null, true, null);
        }
        if (lobby().queuedCount() >= config.minTotalPlayers() && heldReason() != null) {
            return new Resolution(null, false,
                    "Haywire: the lobby countdown is held — " + heldExplanation()
                            + " Skipping cannot launch over that.");
        }
        return resolveMatchForCommand(senderId);
    }

    private String heldExplanation() {
        String held = heldReason();
        if (held == null) return "a farm slot is free.";
        return switch (held) {
            case "cap" -> "all " + maxConcurrentMatches() + " farm match(es) are running.";
            case "preparing" -> "a farm copy is still being prepared.";
            case "spike" -> "an operator farm-instance test is running.";
            case "editor" -> "someone is inside the farm template editor.";
            default -> "waiting for a free farm slot.";
        };
    }

    // Status lines for /haywireinstance status and friends.
    public List<String> statusLines() {
        List<String> lines = new ArrayList<>();
        List<MatchContext> active = activeMatches();
        lines.add("  matches: " + active.size() + "/" + maxConcurrentMatches()
                + " farm slot(s) in use"
                + (heldReason() == null ? "" : ", next countdown held: " + heldExplanation()));
        for (MatchContext context : active) {
            lines.add("    " + context.describe());
        }
        lines.add("  lobby queue: " + lobby().queuedCount() + " queued"
                + (lobby().isCountdownRunning()
                        ? ", countdown " + lobby().countdownSecondsRemaining() + "s"
                                + (countdownGateOpen() ? "" : " (held)")
                        : ", no countdown running") + ".");
        return lines;
    }

    // ---- chat scoping ----

    // Per-match chat: a sender in a match is heard only by that
    // match's roster; a sender outside any match (lobby, queue,
    // setup) is heard only by players outside matches. Verified
    // against the 0.8.3 JAR: GamePacketHandler dispatches
    // PlayerChatEvent async-globally with every online player as
    // targets, then sends to event.getTargets() — so filtering
    // the target list here is exactly the delivery list. The
    // existing list is filtered (not rebuilt) so vanilla
    // hidden-player filtering is preserved.
    public void onPlayerChat(PlayerChatEvent event) {
        if (event == null || event.getSender() == null || event.getTargets() == null) {
            return;
        }
        String senderId = event.getSender().getUuid().toString();
        MatchContext senderMatch = contextForPlayer(senderId);
        List<PlayerRef> scoped = new ArrayList<>();
        for (PlayerRef target : event.getTargets()) {
            if (target == null) continue;
            String targetId = target.getUuid().toString();
            boolean keep = senderMatch != null
                    ? senderMatch.rosterIds().contains(targetId)
                    : !isInMatch(targetId);
            if (keep) scoped.add(target);
        }
        event.setTargets(scoped);
    }

    // ---- input / interaction dispatch ----
    // Every path resolves the actor's own match bridge first.
    // Setup-world interactions (pen/exit gate swing in the
    // template editor, stale clicks) fall back to the lobby
    // bridge, preserving the old single-bridge behaviour there.

    private WorldBridge bridgeFor(String playerId) {
        MatchContext context = contextForPlayer(playerId);
        return context == null ? lobbyBridge : context.bridge();
    }

    public void onHaywirePress(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        bridgeFor(event.getPlayerRefComponent().getUuid().toString()).onHaywirePress(event);
    }

    public void onHaywirePickup(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        bridgeFor(event.getPlayerRefComponent().getUuid().toString()).onHaywirePickup(event);
    }

    public void onHaywireDrop(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        bridgeFor(event.getPlayerRefComponent().getUuid().toString()).onHaywireDrop(event);
    }

    public void onHaywireHoldStarted(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        bridgeFor(event.getPlayerRefComponent().getUuid().toString()).onHaywireHoldStarted(event);
    }

    public void onHaywireHoldCompleted(PlayerInputActionEvent event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        bridgeFor(event.getPlayerRefComponent().getUuid().toString()).onHaywireHoldCompleted(event);
    }

    public void onAbility1(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        bridgeFor(event.getPlayerRefComponent().getUuid().toString()).onAbility1(event);
    }
    public void onAbility2(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        bridgeFor(event.getPlayerRefComponent().getUuid().toString()).onAbility2(event);
    }
    public void onHaywireJumpStarted(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        bridgeFor(event.getPlayerRefComponent().getUuid().toString()).onHaywireJumpStarted(event);
    }
    public void onHaywireJumpReleased(PlayerInputActionEvent event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        bridgeFor(event.getPlayerRefComponent().getUuid().toString()).onHaywireJumpReleased(event);
    }
    public void onAbility3(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        bridgeFor(event.getPlayerRefComponent().getUuid().toString()).onAbility3(event);
    }

    public void clickGrab(UUID playerId) {
        if (playerId == null) return;
        bridgeFor(playerId.toString()).clickGrab(playerId);
    }

    public void clickDrop(UUID playerId) {
        if (playerId == null) return;
        bridgeFor(playerId.toString()).clickDrop(playerId);
    }

    public void pressFromStationUse(UUID playerId, boolean hasTargetBlock,
                                    int blockX, int blockY, int blockZ) {
        if (playerId == null) return;
        bridgeFor(playerId.toString())
                .pressFromStationUseAtBlock(playerId, hasTargetBlock, blockX, blockY, blockZ);
    }

    public void activateFromStationRightClick(UUID playerId, boolean hasTargetBlock,
                                              int blockX, int blockY, int blockZ) {
        if (playerId == null) return;
        bridgeFor(playerId.toString())
                .activateFromStationRightClickAtBlock(playerId, hasTargetBlock, blockX, blockY, blockZ);
    }

    // Lobby selector NPC clicked (F or right-click): only the
    // lobby bridge owns selectors.
    public void selectorUse(UUID playerId, UUID targetUuid) {
        lobbyBridge.selectorUse(playerId, targetUuid);
    }

    public void penGateUse(UUID playerId) {
        if (playerId == null) return;
        bridgeFor(playerId.toString()).penGateUse(playerId);
    }

    public void exitGateUse(UUID playerId) {
        if (playerId == null) return;
        bridgeFor(playerId.toString()).exitGateUse(playerId);
    }

    // Explicit /haywirepress: the sender's own match bridge, or
    // the lobby bridge (which answers "not in a match" exactly
    // as the single bridge used to).
    public void pressForPlayer(PlayerRef playerRef) {
        if (playerRef == null) return;
        bridgeFor(playerRef.getUuid().toString()).pressForPlayer(playerRef);
    }

    // ECS carry rotation: each match bridge recognises only its
    // own mounted farmer+animal pair (sameEntity guard), so
    // offering the pair to every live bridge is safe and only
    // the owning match syncs. Mounted entities are rare (one
    // carried animal per match), so this stays cheap.
    public void ecsSyncCarryRotation(Store<EntityStore> store,
                                     Ref<EntityStore> farmerEntity,
                                     Ref<EntityStore> animalEntity) {
        for (MatchContext context : activeMatches()) {
            context.bridge().ecsSyncCarryRotation(store, farmerEntity, animalEntity);
        }
    }
}
