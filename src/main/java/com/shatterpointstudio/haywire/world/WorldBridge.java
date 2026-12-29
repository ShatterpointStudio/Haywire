package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.builtin.instances.InstancesPlugin;
import com.hypixel.hytale.builtin.instances.config.InstanceWorldConfig;
import com.hypixel.hytale.builtin.mounts.MountedByComponent;
import com.hypixel.hytale.builtin.mounts.MountedComponent;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.Message;
import com.shatterpointstudio.haywire.chat.HaywireChat;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.player.PlayerInputActionEvent;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.gamemode.GameModeTypes;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.protocol.MovementControllerType;
import com.hypixel.hytale.protocol.packets.worldmap.ClearWorldMap;
import com.hypixel.hytale.protocol.packets.worldmap.UpdateWorldMapSettings;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.universe.world.worldmap.WorldMapSettings;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.interaction.Interactions;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.EventTitleUtil;
import com.hypixel.hytale.protocol.ClientCameraView;
import com.hypixel.hytale.protocol.packets.camera.SetServerCamera;
import com.hypixel.hytale.protocol.packets.setup.ClientFeature;
import com.hypixel.hytale.protocol.packets.setup.UpdateFeatures;
import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.server.core.asset.type.blockhitbox.BlockBoundingBoxes;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.config.AnimalConfig;
import com.shatterpointstudio.haywire.game.AnimalType;
import com.shatterpointstudio.haywire.game.AimMath;
import com.shatterpointstudio.haywire.game.CameraTracker;
import com.shatterpointstudio.haywire.game.CountdownDisplay;
import com.shatterpointstudio.haywire.game.FreecamTracker;
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.game.LobbyManager;
import com.shatterpointstudio.haywire.game.MatchListener;
import com.shatterpointstudio.haywire.game.MatchSession;
import com.shatterpointstudio.haywire.game.MorphTracker;
import com.shatterpointstudio.haywire.game.PadZone;
import com.shatterpointstudio.haywire.game.PenManager;
import com.shatterpointstudio.haywire.game.PointsLedger;
import com.shatterpointstudio.haywire.game.PromptHints;
import com.shatterpointstudio.haywire.game.RolePreference;
import com.shatterpointstudio.haywire.game.TaskEvent;
import com.shatterpointstudio.haywire.game.TaskManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

// WorldBridge — the Hytale side of the match.
// ==========================================
// BEGINNER NOTE — what is this file?
// HaywireGame knows the RULES; this class knows the WORLD. It is the
// only class that talks to Hytale's Universe / World / PlayerRef
// APIs on behalf of the match, and it does four jobs:
//   1. PADS (pollPads, once a second): watch where every online
//      player is standing, and queue / unqueue them when they step
//      on / off the animal or farmer pad in the lobby barn. The
//      player is also told in chat when they join, switch pads, or
//      leave the queue (added 2026-12-10, at Alayna's request —
//      before that, joining only showed up in the console log, so
//      the player had no idea they were queued). The lobby
//      countdown is announced in chat too (onLobbyCountdown):
//      when it starts, when 10 seconds are left, and when the
//      match starts — plus a message if it is cancelled.
//   2. TELEPORT + MORPH + CAMERA (onScrambleStarted): when the
//      countdown finishes, move every REAL player to their farm
//      spawn, turn every animal into a chicken for the round
//      (the farmer stays human), lock every animal's camera
//      into third person so they can SEE their chicken, and
//      send them their role card in chat. Dummies are skipped
//      — there is no real player behind a dummy id.
//   3. CLEANUP + RETURN (onMatchEnded): take the chicken morph
//      off every animal first, unlock every animal's camera
//      back to their normal view, despawn dummy bodies, forget
//      who was on which pad, and teleport every REAL player
//      back to the lobby return point, so the next match starts
//      clean and nobody is left standing on the farm — or left
//      as a chicken, or locked in third person, in the lobby.
//      Dummies are skipped here too.
//   4. TASKS (DbD-style, 2026-12-11): right-click a sign to
//      start working it (activateFromStationRightClick), F for
//      PRESS NOW windows, pollStations notices workers walking
//      away (progress stays), pollAim shows aim-only prompts,
//      and the farmer right-clicks a station to mess it up.
//   5. PENS (pollPens, once a second, plus onPenEvents): watch
//      the farmer carrying an animal into the coop (penning is
//      automatic on arrival), watch free animals holding F at
//      the coop to rescue penned teammates, and turn
//      pen events (grab, drop, pen, break-free, struggle
//      windows, rescue) into chat, HUD prompts and effects.
//      The grab itself arrives two ways — a left-click through
//      the damage pipeline (see HaywireGrabSystem) or the Q
//      pickup action (see onHaywirePickup) — and both call the
//      same HaywireGame.grabAnimal(), so a grab is a grab
//      either way. See the honesty note below for why the
//      plan's right-click is G in V1, and why the dummy
//      chickens wander (see DummySpawner).
//   6. ESCAPED FREECAM (enterFreecamSpectate, 2026-12-16):
//      an animal who escapes becomes a slightly transparent
//      ghost who flies through the farm watching the rest of
//      the round, via the custom Haywire_Escaped gamemode
//      type (flying + no-clip + ghost effect, Spectator flag
//      OFF so everyone can still see them). Match end,
//      shutdown and lobby stale cleanup exit the type, so
//      nobody ghosts around the lobby or the next match.
//
// HONESTY NOTE — TASKS, THE INTERACT KEY, THE METER, AND GLOW
// (verified against the real 0.8.0 JAR, December 2026, plus the
// EntitysRealm reference plugin's source, which Alayna shared):
//   - THE INTERACT KEY IS F NOW. PlayerInteractEvent is dead: it
//     is @Deprecated in 0.8.0, nothing in the JAR fires it, and
//     Alayna's live test was completely silent. The working path
//     is a SERVER INPUT ACTION: the asset
//     Server/InputActions/Haywire_Press.json declares an action
//     bound to F by default, and HaywirePlugin registers for it
//     with registerInputAction(PlayerInputActionEvent.Started,
//     "Haywire_Press", ...). The 0.8.0 JAR's
//     InputActionPacketHandler builds and dispatches the Started
//     event from the client's key press (repeats ignored), and
//     the action shows up in Settings -> Controls as "Haywire
//     Press", where the player can rebind it. Pressing F calls
//     the same pressForPlayer() as /haywirepress, so the game
//     logic never knows which path the press came from. The
//     /haywirepress command stays as the fallback that always
//     works. Live firing still needs Alayna's test — the first
//     few F presses are LOGGED (see onHaywirePress).
//   - THE DAMAGE METER AND SKILL-CHECK PROMPT ARE ON SCREEN NOW,
//     via HaywireHud (CustomUIHud): the meter number at the top
//     ("Damage 2/3") and a "PRESS NOW!" prompt in the middle
//     while a window is open. Verified in the 0.8.0 JAR
//     (CustomUIHud, HudManager.addCustomHud, UICommandBuilder)
//     and in EntitysRealm's TrialHud, which does exactly this
//     with a live progress bar. Chat messages stay alongside as
//     the fallback: if the HUD ever fails, the chat still says
//     the same thing. What is NOT on screen yet: a fill BAR for
//     the meter (a ProgressBar needs a PNG fill texture, and
//     Haywire ships no PNG assets yet), and the player's real key
//     binding (Hytale's HotkeyLabel draws nothing in a server
//     HUD — only the client's own UIs fill it in, tested by the
//     EntitysRealm author 2026-11-02).
//   - BIG TITLES use EventTitleUtil.showEventTitleToPlayer with
//     the non-deprecated EventTitleStyle overload (verified in
//     the 0.8.0 JAR; the boolean overloads are deprecated). Used
//     sparingly: the role title at match start and "damage meter
//     FULL". Titles queue on the client, so they are never used
//     for the fast skill-check prompt — that is the HUD's job.
//   - There is NO verified glow / highlight call for a station
//     either. Particle systems exist, but they are asset-pack
//     definitions (ParticleSystem assets), not a Java call a
//     plugin can make at a position. So the "glow" fallback in
//     V1 is a chat message when an animal first gets close to an
//     active station ("You found a task station: ..."), once per
//     station per match. (Superseded 2026-12-11 by aim-only
//     HUD prompts — see pollAim. A real glow is a later piece.)
//   - The OTHER verified interaction path, NOT used here, is a
//     custom ChargingInteraction (EntitysRealm's HoldCharge):
//     a block's JSON maps Use to a custom interaction type
//     registered with getCodecRegistry(Interaction.CODEC), and
//     tick0 runs on the server every tick while Use is held
//     (chargeValue == -1). That fits a HOLD-to-fill task, not
//     Haywire's timed PRESS, so it is documented here for a
//     future hold-based task variant, not built.
//
// HONESTY NOTE — PENS, THE GRAB, AND THE DROP KEY
// (verified against the real 0.8.0 JAR, December 2026, plus the
// EntitysRealm reference plugin's source, which Alayna shared):
//   - THE GRAB IS A LEFT-CLICK THROUGH THE DAMAGE PIPELINE.
//     There is no click event that works in normal play (see the
//     task note above: PlayerInteractEvent is dead, and
//     PlayerMouseButtonEvent only fires with a visible cursor).
//     What DOES reach the server is a melee swing: it creates a
//     Damage event. HaywireGrabSystem intercepts that event in
//     the damage filter group, cancels the hurt (nobody takes
//     damage in Haywire), and turns a farmer-on-animal hit into
//     a grab. Every class it uses was verified in the 0.8.0 JAR
//     and matches EntitysRealm's KillerHitSystem, which does
//     exactly this for its killer's melee hits. ONE CATCH: it
//     only works when the farm world's PvP is ON (EntitysRealm's
//     trial maps have WorldConfig.IsPvpEnabled: true). If the
//     farmer left-clicks through this path and nothing
//     happens, PvP is off. The Q fallback needs no damage
//     event at all, so it works with PvP off: see Q, below.
//   - Q PICKS UP, G PUTS DOWN. The plan says left-click to pick
//     up and right-click to set down — but right-click has no
//     server event in normal play (see above), so V1 uses two
//     more input actions instead, on the same proven pattern as
//     the F-key press: Haywire_Pickup (Q) grabs the free animal
//     the farmer is LOOKING directly at (FarmerGrabRange,
//     default 3 — same look-at rule as left-click since
//     2026-12-11), and Haywire_Drop (G)
//     sets a carried animal down. Q is also the ONLY way to grab
//     a dummy chicken: a dummy body is a prop entity, not a
//     player, so a left-click on one never produces a Damage
//     event with a player target. Both are rebindable in
//     Settings -> Controls ("Haywire Pickup", "Haywire Drop").
//   - THE RESCUE HOLD IS F, HELD. A teammate holds F at the coop
//     for 5 seconds (RescueHoldSeconds) to free every penned
//     animal. F is tracked with a second input action,
//     Haywire_Hold, whose Started event marks "holding" and
//     whose Completed event marks "let go" — the same
//     Started/Completed pair the F-key press already uses, so
//     no new mechanism was needed. Note F does double duty in
//     V1: a tap is a task/struggle press, holding it at the
//     coop is a rescue. The poll (pollPens) only counts a hold
//     while the holder is a FREE animal AIMING at the gate
//     within RescueRange with someone penned — holding F
//     anywhere else, or
//     as the farmer, or while carried, does nothing.
//   - SPEEDS ARE EFFECTS, not a stat. There is no movement-speed
//     stat in 0.8.0 (verified in the JAR: DefaultEntityStatTypes
//     has Health, Oxygen, Stamina, Mana and others, but no
//     speed), so the farmer's base speed (1.15), the carry slow
//     (0.75), the struggle slow (0.8) and the carried animal's
//     freeze (0) are all entity effects with
//     ApplicationEffects.HorizontalSpeedMultiplier — the same
//     mechanism EntitysRealm uses for its bear-trap hold and
//     its speed changes. The effect JSONs are static files, so
//     their multipliers must be kept in step with farmer.json
//     BY HAND (see the comments in each effect file, and
//     docs/CONFIG.md). If an effect asset ever fails to load,
//     the log says so once and the match still runs — and a
//     carried animal rides the farmer as a mount passenger
//     (see mountCarry), so a missing freeze never breaks the
//     carry — the mount lock holds them, not the freeze.
//   - THE STRUGGLE PROMPT REUSES THE TASK HUD. A carried
//     animal's skill-check windows run on the same clock as the
//     task stations (3s idle, 2s open), and the prompt is the
//     same on-screen "PRESS NOW!" element with "STRUGGLE!" as
//     its label, plus chat. No new HUD was built for this piece.
//
// HOW POSITION / ZONE DETECTION WORKS (verified in 0.8.0):
// There is no "player entered a zone" event to listen for, so the
// tick polls instead: once a second it asks Universe for every
// online player, reads their position with PlayerRef.getTransform(),
// and checks the two pad circles with PadZone.contains() (pure
// maths — see PadZone). Polling once a second is plenty for a pad:
// nobody queues and unqueues faster than that on purpose.
// The pad a player was on last tick is remembered (lastPad), so
// stepping off a pad unqueues them, and switching pads re-queues
// them with the new preference.
//
// HOW TELEPORT WORKS (verified against the real 0.8.0 JAR):
// Teleport is an ECS component. To teleport a player you create one
// with Teleport.createForPlayer(targetWorld, targetTransform) and
// add it to the player's entity with
// store.addComponent(ref, Teleport.getComponentType(), teleport).
// Two rules from Hytale's own teleporting guide, both followed here:
//   - You can only trigger a teleport from the world the player is
//     currently in, so the addComponent call runs inside
//     safeExecute(currentWorld, ...) — "run this on the world thread".
//   - All entity changes must run on the world thread, never on
//     the tick thread or a command thread. That is why the whole
//     teleport (and the role-card chat message, which also touches
//     the player) happens inside the execute() block.
// If the farm world (config FarmWorld) does not exist, the player
// is teleported inside their current world instead, and the log
// says so — a missing farm world must never strand a player.
// If a farm spawn has never been SET (config FarmAnimalSpawnSet /
// FarmFarmerSpawnSet, flipped by /haywirespawn set), the teleport
// is refused outright: the player stays where they are and gets a
// chat message. The spawn numbers are still 0, 0, 0 by default,
// and Y=0 killed a player in the live test on 2026-12-10 — so an
// unset spawn is never treated as a real position.
//
// PLAYER IDS — UUID strings:
// Real players are known to the lobby by their UUID string
// (PlayerRef.getUuid().toString()). UUIDs never change, even if a
// player renames themself, so they are the safe id to use. Dummy
// ids look like "dummy-animal-1" and are never UUIDs — that is one
// more reason teleportPlayer() refuses them (see there).
public final class WorldBridge implements MatchListener {

    private final HaywireGame game;
    private final ChickenAbilities chickenAbilities;
    private final GameConfig config;
    private final DummySpawner dummySpawner;
    private final Consumer<String> log;

    // Temporary under-construction sign BLOCKS at active task
    // stations (see StationMarkers), carrying the vanilla
    // "RIGHT-CLICK TO BREAK IT" crosshair prompt.
    private final StationMarkers stationMarkers;

    // The pen gate block opener/closer (see PenGate), plus the
    // rescue-release bookkeeping: seconds until the gate closes
    // again (-1 = not counting), how long closing has been
    // deferred for a chicken in the gate, dummy chickens
    // currently running out of the pen (id -> seconds left
    // before they give up and go back to wandering), and which
    // animals are showing a HUD proximity prompt right now.
    // One gate opener/closer per animal pen (chicken coop,
    // pig pen, ...), keyed by animal type id.
    private final Map<String, PenGate> penGates = new HashMap<>();
    // Lobby animal-picker NPC bodies (lobby bridge only in
    // practice; match bridges never poll pads).
    private final SelectorPropManager selectorProps;
    // Selector pick dedupe (player id -> "typeId@ms"): one F
    // press fires BOTH UseEntityEvent and the Haywire Press
    // aim fallback, so the same pick arrived twice (live
    // 2026-12-26: "you picked the Chicken!" x2). Same player +
    // same animal inside the window = one pick, one message.
    private final Map<String, String> lastSelectorPick = new HashMap<>();
    // Wrong-pen chat throttle (farmer id -> last warned ms).
    private final Map<String, Long> wrongPenWarned = new HashMap<>();
    private final ExitGate exitGate;
    private final Map<String, Integer> escapingDummies = new HashMap<>();

    // AIM STATE (Alayna, 2026-12-11): activatable prompts only
    // show while POINTING at the thing. The aim poll (see
    // pollAim) casts each player's server-side look ray at the
    // signs/gate/chickens a few times a second and remembers
    // what they are pointing at, so the prompt, the rescue
    // hold and the farmer's right-click all agree. Standing
    // near something shows nothing any more.
    private final Map<String, Integer> aimingStation = new HashMap<>();
    private final Map<String, String> aimingGate = new HashMap<>(); // player -> pen type aimed at
    private final Map<String, Integer> aimingExitGate = new HashMap<>();
    private final Map<String, String> exitBarShown = new HashMap<>();
    private final Map<String, Long> blockedExitWarned = new HashMap<>();
    private final Map<String, String> aimingAnimal = new HashMap<>();
    private final Map<String, String> aimPromptShown = new HashMap<>();
    // Approach HUD + task bar last shown per player, so the
    // 50 ms poll only queues a HUD update on change.
    private final Map<String, String> approachShown = new HashMap<>();
    private final Map<String, String> taskBarShown = new HashMap<>();
    private final Map<String, String> rescueBarShown = new HashMap<>();
    // Per-player vanilla crosshair prompt text for sign/gate
    // (see VanillaHints): the client draws it anchored to the
    // crosshair like a vanilla gate; we only pick the words.
    private final VanillaHints vanillaHints;
    // Right-click dedupe: the farmer's entity Secondary and the
    // sign's block Secondary can both fire for one click.
    private final Map<String, Long> lastActivateMillis = new HashMap<>();
    // Capped grab diagnostic (live 2026-12-11: prompt showed
    // but Q/left-click intermittently failed). First attempts
    // log cached aim, entity vs PlayerRef position, and hit.
    private int grabAttemptsLogged = 0;

    // True when CarryRotationSystem (ECS, in-phase) is doing
    // the carry rotation sync; the 25 ms timer then skips its
    // own sync. Set by HaywirePlugin; false = timer fallback
    // (the pre-2026-12-11 behaviour, one tick of lag).
    private volatile boolean ecsRotationActive;

    public void setEcsRotationActive(boolean active) {
        this.ecsRotationActive = active;
    }

    // CONCURRENT MATCHES ownership guards, supplied by
    // MatchRegistry. ownedElsewhere: this player belongs to a
    // DIFFERENT match (for the lobby bridge: to any match), so
    // this bridge must never queue them, clear their stale
    // freecam/clicks, or otherwise touch them. protectedWorld:
    // this world is another match's (or the spike's) live farm
    // copy, so partial-copy cleanup must never remove it.
    // Defaults (no registry — harness) touch nobody / protect
    // nothing beyond this bridge's own copy, as before.
    private volatile java.util.function.Predicate<String> ownedElsewhere = id -> false;
    private volatile java.util.function.Predicate<World> protectedWorld = world -> false;
    // Operator-for-building check + lobby-arrival unlock,
    // supplied by MatchRegistry (see BlockEditPolicy).
    private volatile java.util.function.Predicate<PlayerRef> operatorGuard = ref -> false;
    private volatile java.util.function.Consumer<String> lobbyArrivalHandler = id -> { };
    // Gamemode each match player had before Haywire put them
    // in Adventure, so an operator who was building in
    // Creative gets Creative back on lobby return. Captured
    // once per match (first apply wins; reconnect re-applies
    // Adventure without overwriting the captured mode).
    private final Map<String, GameMode> previousGameModes = new HashMap<>();

    public void setOwnedElsewhereGuard(java.util.function.Predicate<String> guard) {
        this.ownedElsewhere = guard == null ? id -> false : guard;
    }

    public void setProtectedWorldGuard(java.util.function.Predicate<World> guard) {
        this.protectedWorld = guard == null ? world -> false : guard;
    }

    public void setOperatorGuard(java.util.function.Predicate<PlayerRef> guard) {
        this.operatorGuard = guard == null ? ref -> false : guard;
    }

    public void setLobbyArrivalHandler(java.util.function.Consumer<String> handler) {
        this.lobbyArrivalHandler = handler == null ? id -> { } : handler;
    }

    private boolean isOperator(PlayerRef playerRef) {
        try {
            return playerRef != null && operatorGuard.test(playerRef);
        } catch (RuntimeException error) {
            return false;
        }
    }

    public HaywireGame game() {
        return game;
    }

    public DummySpawner dummySpawner() {
        return dummySpawner;
    }

    private PenGate penGate(String typeId) {
        PenGate gate = penGates.get(typeId);
        return gate != null ? gate : penGates.get(AnimalType.CHICKEN.id());
    }

    // ---- Lobby animal picker (selector props) ----
    // Which animal a selector body picks, or null.
    public AnimalType selectorTypeOf(UUID entityUuid) {
        String id = selectorProps.typeOfBody(entityUuid);
        return id == null ? null : AnimalType.byId(id);
    }

    // F / right-click on a selector body (SelectorUseSystem),
    // or the F-aim fallback in pressForPlayer: record the
    // pick and confirm in chat + HUD. Same picks allowed by
    // design; no pick at all = chicken (documented default).
    public void selectorUse(UUID playerUuid, UUID targetUuid) {
        String id = selectorProps.typeOfBody(targetUuid);
        AnimalType type = id == null ? null : AnimalType.byId(id);
        if (type != null) {
            selectAnimal(playerUuid, type);
        }
    }

    public void selectAnimal(UUID playerUuid, AnimalType type) {
        if (playerUuid == null || type == null) return;
        // Dedupe the double-fire (see lastSelectorPick): the
        // second arrival of the same pick within 1s is dropped
        // silently. A different animal, or the same one after
        // the window, picks (and messages) normally.
        synchronized (lastSelectorPick) {
            long now = System.currentTimeMillis();
            String previous = lastSelectorPick.get(playerUuid.toString());
            if (previous != null) {
                int at = previous.lastIndexOf('@');
                if (previous.substring(0, at).equals(type.id())
                        && now - Long.parseLong(previous.substring(at + 1)) < 1000) {
                    return;
                }
            }
            lastSelectorPick.put(playerUuid.toString(), type.id() + "@" + now);
        }
        PlayerRef ref = playerRefOf(playerUuid.toString());
        if (ref == null) return;
        if (ownedElsewhere.test(playerUuid.toString())) {
            sendChat(ref, "Haywire: you are in a match — pick your animal back in the lobby.");
            return;
        }
        game.getLobby().setAnimalPreference(playerUuid.toString(), type.id());
        sendChat(ref, "Haywire: you picked the " + type.displayName()
                + "! Queue as Animal and you will play as a "
                + type.displayName().toLowerCase()
                + " (several players may pick the same animal).");
        withHud(ref, hud -> hud.showApproach("Animal picked: " + type.displayName()));
        log.accept("Haywire: " + ref.getUsername() + " picked animal " + type.id() + ".");
    }

    public void respawnSelector(String typeId) {
        selectorProps.respawn(typeId);
    }

    public void clearSelectors() {
        selectorProps.clearAll();
    }

    // Forget these players' pad entries (lobby bridge, called by
    // the registry when their farm copy is ready and they are
    // about to teleport in). Without this, returning players
    // would look like they "stepped off the pad" and get a
    // spurious left-the-queue message. During PREPARING the
    // entries stay, so a spawn failure requeues them exactly
    // where they stand with no pad churn.
    public void forgetPadEntries(java.util.Collection<String> playerIds) {
        if (playerIds != null) {
            playerIds.forEach(lastPad::remove);
        }
    }

    // Forget the once-per-lobby-session stale click/freecam
    // checks for these players (lobby bridge, called when their
    // match finishes). Their next appearance on the pads then
    // re-runs the stale sweeps, so a farmer-click override or
    // escaped-ghost type that survived a crash/offline match end
    // is cleared on return — every match, not just the first.
    public void forgetStaleChecks(java.util.Collection<String> playerIds) {
        if (playerIds != null) {
            playerIds.forEach(staleClicksChecked::remove);
            playerIds.forEach(staleFreecamChecked::remove);
        }
    }

    // Send one chat line to each online real player in the list
    // (registry messages: match-cap held queue, overflow, ...).
    public void messagePlayers(java.util.Collection<String> playerIds, String text) {
        if (playerIds == null) return;
        for (String playerId : playerIds) {
            PlayerRef ref = playerRefOf(playerId);
            if (ref != null) {
                sendChat(ref, text);
            }
        }
    }

    // Which of THIS match's stations a sign block belongs to
    // (-1 = none). Per-bridge StationMarkers, never shared.
    public int stationIndexNearBlock(int blockX, int blockY, int blockZ) {
        return stationMarkers.stationIndexNearBlock(blockX, blockY, blockZ);
    }

    // Task-sign Use routed by block position (see
    // HaywireTaskInteraction): resolve against this match's own
    // stations, then the existing press path. No target block
    // keeps the old -1 fallback (working station decides).
    public void pressFromStationUseAtBlock(UUID playerId, boolean hasTargetBlock,
                                           int blockX, int blockY, int blockZ) {
        pressFromStationUse(playerId, hasTargetBlock
                ? stationIndexNearBlock(blockX, blockY, blockZ) : -1);
    }

    public void activateFromStationRightClickAtBlock(UUID playerId, boolean hasTargetBlock,
                                                     int blockX, int blockY, int blockZ) {
        activateFromStationRightClick(playerId, hasTargetBlock
                ? stationIndexNearBlock(blockX, blockY, blockZ) : -1);
    }

    // Task-press dedupe: F is both vanilla Use (on a sign)
    // and the Haywire_Press input action, so one physical
    // press can arrive twice. A second task press from the
    // same player inside this window is the same press.
    // Legit presses cannot usefully be this fast (a good hit
    // closes the window; the cycle is seconds long).
    // Struggle presses are exempt. Pure rule, harness-tested.
    public static final long TASK_PRESS_DEDUPE_MS = 300;
    private final Map<String, Long> lastTaskPressMillis = new HashMap<>();

    public static boolean shouldAcceptTaskPress(Long lastPressMillis, long nowMillis) {
        return lastPressMillis == null || nowMillis - lastPressMillis >= TASK_PRESS_DEDUPE_MS;
    }

    // Player UUID string -> the pad they were standing on last tick
    // (null means "not on a pad"). Remembered so stepping off a pad
    // unqueues the player, and so a player who stays on a pad is not
    // re-queued every second. Cleared when a match starts and ends.
    private final Map<String, RolePreference> lastPad = new HashMap<>();

    // Task workers are tracked by TaskManager (right-click to
    // start, DbD-style); this class only reports who walked
    // away (pollStations) and who is pointing where (pollAim).

    // Player UUID string -> that player's on-screen HUD (see
    // HaywireHud). One HUD per real player, added at scramble
    // start and removed at match end. Dummies have no HUD: there
    // is no real player behind a dummy id to show one to.
    // Cleared when a match starts and ends.
    private final Map<String, HaywireHud> huds = new HashMap<>();

    // Big centre-screen countdown, desired state per player
    // ("detail|seconds"): what their HUD should be showing
    // right now, lobby final seconds or scramble. Remembered
    // separately from the HUD object because the two race: the
    // scramble countdown's first number is decided in the same
    // breath as the HUD add (which runs later, on the player's
    // world thread), and a player can disconnect mid-scramble
    // and reconnect to a fresh client. showHud applies the
    // desired countdown the moment an add lands, and every
    // per-second update re-sends it, so neither race can lose
    // more than the current second. Cleared on hide, match
    // end, and scramble start. Dummies never get an entry.
    private final Map<String, String> countdownDesired = new HashMap<>();
    // Players whose HUD add is queued but has not run yet
    // (player id -> queued-at millis), so a second showHud in
    // the same second cannot queue a duplicate add, and a hide
    // in that gap still removes it. An entry older than a few
    // seconds is stale (its world died before running it) and
    // no longer blocks a fresh add.
    private final Map<String, Long> hudAddPending = new HashMap<>();

    // End screen recap (Alayna, 2026-12-16): ranked rows as
    // handed over at recap start, who already skipped back
    // to the lobby, and which winner's shot is showing.
    private boolean endScreenAnimalsWon = false;
    private List<PointsLedger.Breakdown> endScreenRanked = List.of();
    private final Set<String> endScreenReturned = new HashSet<>();
    private final Map<String, String> knownPlayerNames = new HashMap<>();

    // How many Haywire_Press input-action events have been logged
    // for diagnosis (see onHaywirePress). Capped, so a busy
    // server cannot flood the log with one line per F press.
    private int inputActionPressesLogged;

    // Who is a chicken right now (see MorphTracker): the pure-logic
    // list of morphed player ids. WorldBridge marks a player here
    // when the morph effect goes on, and unmarks them when it
    // comes off — so match end and shutdown can strip every morph
    // that is still on, even if the player list was never passed
    // along (see onMatchEnded and unmorphAllPlayers).
    private final MorphTracker morphTracker = new MorphTracker();

    // Whose camera is locked in third person right now (see
    // CameraTracker): the pure-logic list of locked player ids.
    // WorldBridge marks a player here when the lock packet
    // really went out, and unmarks them when the reset packet
    // went out — so match end and shutdown can reset every
    // camera that is still locked, even if the player list was
    // never passed along (see onMatchEnded and resetAllCameras).
    // It is a separate list from the morph list on purpose: the
    // morph and the camera can fail separately, so a failed
    // morph must never leave a player locked with no record of
    // it, and a failed camera send must never claim a lock that
    // never happened.
    private final CameraTracker cameraTracker = new CameraTracker();

    // Who is an escaped ghost spectating in freecam right now
    // (see FreecamTracker and enterFreecamSpectate): the
    // pure-logic list of player ids in the Haywire_Escaped
    // gamemode type. Marked only when the engine really
    // entered the type, unmarked when the exit really ran —
    // so match end and shutdown can exit every ghost still
    // flying, even if the player list was never passed along.
    // A separate list from morph/camera, same reason as
    // theirs: each piece can fail on its own, and each needs
    // its own record so cleanup never claims work that never
    // happened (or misses work that did).
    private final FreecamTracker freecamTracker = new FreecamTracker();
    // Players already checked this lobby session for a stale
    // Haywire_Escaped type (see clearStaleFreecam). Cleared at
    // scramble start and match end, like staleClicksChecked,
    // so a type that leaks past match end is re-checked when
    // its owner lands back in the lobby.
    private final Set<String> staleFreecamChecked = new HashSet<>();
    // Have we already warned the escaped-gamemode asset is
    // missing/invalid? Log once, never once per escape.
    private boolean warnedMissingEscapedType;


    // Have we already warned that the morph effect asset is
    // missing? A bad or missing effect must log ONCE (like a bad
    // dummy model id in DummySpawner), not once per animal per
    // match, and the match must still work — the animals just
    // stay human.
    private boolean warnedMissingEffect;

    // Effect asset ids we already warned are missing, so a bad
    // pen effect logs once instead of once per grab per match.
    // (The morph effect keeps its own single flag above, because
    // it predates this set — same rule, same reason.)
    private final Set<String> warnedMissingEffects = new HashSet<>();

    // Who is holding the rescue key (F) right now: player ids
    // whose Haywire_Hold Started event fired and whose Completed
    // event has not fired yet. The poll (pollPens) only counts a
    // holder who is a FREE animal standing in the coop's circle
    // with someone penned — holding F anywhere else does nothing.
    // Entries are forgotten at match end (onMatchEnded), so a
    // stale hold can never leak into the next match.
    private final Set<String> holdingRescue = new HashSet<>();

    // Last cow Hurt replay per holder (epoch ms), so holding F
    // replays the cow's hurt animation at most every 400 ms
    // instead of letting the vanilla punch clip take back over
    // (Alayna, 2026-12-27: holding F on anything punches).
    private final Map<String, Long> cowHoldAnimLastMs = new HashMap<>();
    private boolean cowHoldAnimLogged = false;

    // Have we already warned this match that the coop is not set
    // yet? The farmer is told in chat at grab time (see
    // onPenEvents), and the poll must not repeat the warning
    // every second. Reset at scramble start (onScrambleStarted).
    private boolean warnedPenUnset;

    // Mount-carry: the animal currently riding the farmer as a
    // passenger (see mountCarry), or null. While set, the
    // client positions the chicken from the farmer every
    // frame — no teleport glue, no choppiness. The fast tick
    // re-asserts the mount if the animal dismounts itself.
    private String mountedAnimalId = null;
    private String mountedFarmerId = null;

    // Mount re-assert guard (live bug 2026-12-11): if the
    // engine keeps removing the mount, re-asserting it on
    // every 50 ms fast tick spammed the log 1,044 times in
    // one carry and churned the client. So: the dismount log
    // fires at most ONCE per carry, re-asserts are capped,
    // and after the cap Haywire stops re-asserting for this
    // carry (the animal is still carried in game logic —
    // pen/drop/struggle all still work — it just is not
    // riding). A genuine dismount-key press costs one
    // re-assert, so the cap never bites in normal play.
    private int mountReasserts = 0;
    private boolean mountDismountLogged = false;
    private boolean mountGivenUp = false;
    private boolean mountFailureLogged = false;
    private int mountRetryCooldownTicks = 0;

    // Farmer click override: the farmer whose Primary/Secondary
    // interactions Haywire replaced for the match (see
    // setFarmerClicks), and what they were before, so match
    // end can put them back exactly. The Interactions
    // component is saved with the player, so restoring matters.
    private String clickFarmerId = null;
    private String previousPrimaryClick = null;
    private String previousSecondaryClick = null;
    private boolean clickComponentAdded = false;
    // Players already checked this lobby session for a stale
    // Haywire farmer-click override (see clearStaleFarmerClicks).
    private final Set<String> staleClicksChecked = new HashSet<>();
    // Animal right-click override: real animal -> previous
    // Secondary interaction id (null value = none), and
    // whether Haywire added the Interactions component.
    // Right-click is the held-item/entity Secondary, not a
    // block interaction like F/Use: an empty-handed morphed
    // chicken's click never reached the sign's BlockType
    // Secondary (live 2026-12-11, no log at all), so animals
    // get an entity Secondary = Haywire_TaskActivate for the
    // match, exactly like the farmer's click overrides.
    private final Map<String, String> animalPreviousSecondary = new HashMap<>();
    private final Set<String> animalClickComponentAdded = new HashSet<>();

    // Which real players are wearing pen effects right now
    // (carry freeze, carry slow, struggle slow, farmer speed),
    // so match end and shutdown can strip every one of them even
    // if the player list was never passed along (see
    // releaseAllCarryEffects). Dummy ids are never in here:
    // dummies are props, not players, and wear no effects.
    private final Set<String> carryEffectPlayers = new HashSet<>();

    // HOLD POSE — the farmer whose arms are in the hold pose
    // right now (see playHoldPose / stopHoldPose, by the pen
    // effects), or null. The pose is played directly as an
    // animation — NO item is put in the farmer's inventory
    // (Alayna, 2026-12-11: the invisible item showed in the
    // inventory and that is not acceptable). The fast tick
    // re-plays it every few seconds while a carry is active
    // (see HOLD_POSE_REPLAY_INTERVAL_MS), so players who walk
    // into view mid-carry see it too. Forgotten at match end
    // and shutdown (see releaseAllCarryEffects).
    private String holdPoseFarmerId = null;
    private long holdPoseLastPlayedMs = 0;

    // How often the hold pose is re-played during a carry.
    // playAnimation just sends a PlayAnimation packet to every
    // viewer (verified in the 0.8.0 JAR: AnimationUtils keeps
    // no server-side animation state and does no de-duplication),
    // so every re-play restarts the looping clip on each
    // client. Re-playing about once a second (the old 900 ms)
    // therefore hitched the farmer's arms every second — part
    // of the "a bit choppy" carry feel (Alayna, 2026-12-11).
    // The pose itself loops, so it does not need constant
    // re-playing; 3 seconds is a compromise: a player who
    // walks into view mid-carry, or a click animation that
    // cleared the pose, gets it back within 3 seconds instead
    // of 1, and the restart hitch happens a third as often.
    public static final long HOLD_POSE_REPLAY_INTERVAL_MS = 3000;

    private boolean warnedHoldPose = false;
    private boolean holdPoseLogged = false;

    // Lobby world names we already warned about, so a missing world
    // logs once instead of once a second, every second, forever.
    private static final Set<String> warnedMissingWorlds = new HashSet<>();

    // Live match farm copy + its session generation. Null in
    // the lobby. Every farm-scoped system resolves through
    // farmWorld() so a stale copy can never be used.
    private volatile World sessionWorld;
    private volatile long sessionGeneration = -1;
    private final Set<String> disconnectedInMatch = new HashSet<>();
    // Roster players seen inside the farm copy this session:
    // a reconnect faster than the 1s poll never lands in
    // disconnectedInMatch, but if they were in the copy and
    // are now online elsewhere mid-match, they need rejoining.
    private final Set<String> seenInFarmCopy = new HashSet<>();
    // Pending delayed dummy spawn (see scheduleDummySpawn):
    // session generation it belongs to, -1 = none.
    private volatile long pendingDummySpawnGeneration = -1;
    // Dead-world handling (2026-12-15 crash): generation whose
    // farm copy was found dead and already ended the match,
    // so the fast tick logs/ends once, never spams SEVERE.
    private volatile long deadWorldHandledGeneration = -1;
    private String deadExecuteLoggedWorld = null;
    // All-real-players-disconnected grace: epoch ms when the
    // last real roster player was first seen offline, 0 = not
    // all offline. Reconnect within the grace rejoins; after
    // it the match ends cleanly instead of holding a copy
    // nobody is in.
    private long allDisconnectedSinceMs = 0;
    private static final long ALL_DISCONNECTED_GRACE_MS = 60_000;

    public World farmWorld() {
        MatchSession session = game.getSession();
        if (session == null || session.generation() != sessionGeneration) return null;
        return sessionWorld;
    }
    public World sessionWorldForStatus() { return sessionWorld; }

    // Is this world still accepting tasks? A crashed instance
    // world thread dies and execute() then throws
    // IllegalThreadStateException ("World thread is not
    // accepting tasks") — the 2026-12-15 SEVERE spam. isAlive
    // is the thread check; the Universe lookup catches a
    // world already removed from the registry.
    public static boolean worldAlive(World world) {
        if (world == null || !world.isAlive()) return false;
        Universe universe = Universe.get();
        return universe == null || universe.getWorld(world.getName()) == world;
    }

    // Queue work on a world thread safely: dead worlds are
    // skipped with one log line per world, never an exception
    // escaping into a tick, interaction, or match-end cleanup.
    void safeExecute(World world, Runnable work) {
        if (world == null) return;
        try {
            if (!worldAlive(world)) {
                logDeadExecuteOnce(world);
                return;
            }
            world.execute(work);
        } catch (RuntimeException error) {
            logDeadExecuteOnce(world);
        }
    }

    private void logDeadExecuteOnce(World world) {
        String name = world.getName();
        if (!name.equals(deadExecuteLoggedWorld)) {
            deadExecuteLoggedWorld = name;
            log.accept("Haywire: work skipped — world '" + name
                    + "' is no longer accepting tasks (crashed or removed).");
        }
    }

    // Farm-copy health check, called from the 1-second tick
    // (before the game tick, so a dead copy never triggers
    // farmer release/glow) and the fast tick. If the live
    // session's copy died, end the match cleanly ONCE:
    // onMatchEnded returns anyone still online to the lobby
    // and reopens the queue. Returns true when it ended (or
    // had already handled) a dead copy.
    public synchronized boolean checkFarmWorldHealth() {
        MatchSession session = game.getSession();
        World copy = sessionWorld;
        if (session == null || copy == null
                || session.generation() != sessionGeneration) {
            return false;
        }
        GameState state = game.getState();
        if (state != GameState.SCRAMBLE && state != GameState.PLAYING
                && state != GameState.PREPARING && state != GameState.END_SCREEN) {
            return false;
        }
        if (worldAlive(copy)) return false;
        if (deadWorldHandledGeneration == sessionGeneration) return true;
        deadWorldHandledGeneration = sessionGeneration;
        pendingDummySpawnGeneration = -1;
        log.accept("Haywire: farm copy '" + copy.getName()
                + "' is no longer alive mid-match (crashed or removed) — ending "
                + "the match cleanly and reopening the lobby.");
        game.endMatch("farm world crashed");
        return true;
    }

    // Delayed match work guard: same session generation,
    // still in match, farm copy alive. Stops morph/camera/
    // clicks landing in the lobby after a crash ejection.
    private boolean sessionLive(long gen) {
        MatchSession session = game.getSession();
        GameState state = game.getState();
        return session != null && session.generation() == gen
                && (state == GameState.SCRAMBLE || state == GameState.PLAYING)
                && worldAlive(farmWorld());
    }

    // Shutdown: mark an empty farm copy for removal; never yank
    // a populated one (engine removal rules own it then).
    public void shutdownInstance() {
        if (sessionWorld != null && worldAlive(sessionWorld) && sessionWorld.getPlayerCount() == 0) {
            InstancesPlugin.safeRemoveInstance(sessionWorld);
            log.accept("Haywire: empty farm copy marked for removal on shutdown.");
        }
        sessionWorld = null;
        sessionGeneration = -1;
    }

    public WorldBridge(HaywireGame game, GameConfig config, DummySpawner dummySpawner, Consumer<String> log) {
        this(game, config, dummySpawner, log, null);
    }

    // selectorProps is GLOBAL: one manager per lobby world,
    // shared by the lobby bridge and every match bridge
    // (MatchRegistry owns it). Selector lifecycle must never be
    // per-player or per-match — multiple players joining or
    // returning run the same idempotent entry check against the
    // same tracked singleton per animal.
    public WorldBridge(HaywireGame game, GameConfig config, DummySpawner dummySpawner,
                       Consumer<String> log, SelectorPropManager selectorProps) {
        this.game = game;
        this.config = config;
        this.dummySpawner = dummySpawner;
        this.log = log;
        this.stationMarkers = new StationMarkers(log);
        for (AnimalType type : AnimalType.ALL) {
            penGates.put(type.id(), new PenGate(log, type));
        }
        this.selectorProps = selectorProps != null ? selectorProps
                : new SelectorPropManager(config, log,
                        typeId -> game.animalConfig(typeId).scale,
                        typeId -> game.animalConfig(typeId).selectorNameplateOffset);
        this.chickenAbilities = new ChickenAbilities(game, this, log);
        this.exitGate = new ExitGate(log);
        this.vanillaHints = new VanillaHints(log);
    }

    // Remove temporary station sign blocks (shutdown safety net,
    // alongside dummy bodies — see HaywirePlugin.shutdown).
    public void clearStationMarkers() {
        stationMarkers.clearAll();
        // Shutdown safety net: never leave the pen gate hanging
        // open (or a dummy mid-escape) after the plugin stops.
        escapingDummies.clear();
        clearAimState();
        vanillaHints.restoreAll();
        for (PenGate gate : penGates.values()) {
            gate.close(stationMarkerWorld(null), config);
        }
        selectorProps.clearAll();
        exitGate.closeAll(stationMarkerWorld(null), config);
    }

    // Which world the lobby is in (Slice 1): LobbyPadWorld in
    // config, default "default" (blank also means "default").
    // FAIL CLOSED: a named lobby world that does not exist
    // returns null (and logs once) — never some other world
    // the player happens to be in. Also used by DummySpawner,
    // so pads and dummy bodies always agree.
    public static World resolveLobbyWorld(GameConfig config, Consumer<String> log) {
        Universe universe = Universe.get();
        if (universe == null) {
            return null;
        }
        String name = config.lobbyWorldName();
        World world = universe.getWorld(name);
        if (world == null) {
            World fallback = universe.getDefaultWorld();
            if (fallback != null && name.equals(fallback.getName())) {
                return fallback;
            }
        }
        if (world == null && warnedMissingWorlds.add(name)) {
            log.accept("Haywire: lobby world '" + name + "' was not found — pads are off until it exists "
                    + "(see LobbyPadWorld in lobby.json).");
        }
        return world;
    }

    // ---- Match farm instance (legacy deleted 2026-12-14) ----
    // Countdown finished: validate layout, unload empty template
    // editor (db/LOCK), spawn a FRESH copy of the farm template,
    // then tell the game it may start the scramble. Any failure
    // goes through game.prepareFailed: requeue once, unqueue
    // second, with the reason in chat (onPrepareFailed).
    @Override
    public boolean onPrepareMatch(MatchSession session) {
        long gen = session.generation();
        String problem = config.farmLayoutProblem(session.animalIds().size());
        if (!problem.isEmpty()) {
            game.prepareFailed(gen, "farm setup is incomplete: " + problem);
            return true;
        }
        String template = config.farmTemplateName();
        if (template.isEmpty() || !InstancesPlugin.doesInstanceAssetExist(template)) {
            game.prepareFailed(gen, "farm template '" + template + "' was not found. "
                    + "Create it in the writable HaywireMaps pack: /instances edit new "
                    + template + " --pack=ShatterpointStudio:HaywireMaps");
            return true;
        }
        World lobbyWorld = resolveLobbyWorld(config, log);
        if (lobbyWorld == null) {
            game.prepareFailed(gen, "lobby world '" + config.lobbyWorldName()
                    + "' was not found — check LobbyPadWorld in lobby.json");
            return true;
        }
        InstancesPlugin plugin = InstancesPlugin.get();
        if (plugin == null) {
            game.prepareFailed(gen, "the built-in Instances plugin is not available");
            return true;
        }
        String editName = "instance-edit-" + InstancesPlugin.safeName(template);
        Universe universe = Universe.get();
        World editWorld = universe == null ? null : universe.getWorld(editName);
        if (editWorld != null) {
            if (editWorld.getPlayerCount() > 0) {
                game.prepareFailed(gen, "the template editor is open with "
                        + editWorld.getPlayerCount() + " player(s) inside — everyone must "
                        + "leave it (/haywireinstance return) before a match can start");
                return true;
            }
            log.accept("Haywire: unloading empty template edit world before match spawn (LOCK fix).");
            universe.removeWorldAsync(editName).whenComplete((removed, error) -> {
                if (error != null || !Boolean.TRUE.equals(removed)) {
                    game.prepareFailed(gen, "could not unload the template editor (" + error
                            + ") — restart the server, do not enter edit, then queue again");
                    return;
                }
                spawnMatchCopy(session, template, lobbyWorld, plugin);
            });
            return true;
        }
        spawnMatchCopy(session, template, lobbyWorld, plugin);
        return true;
    }

    private void spawnMatchCopy(MatchSession session, String template,
                                World lobbyWorld, InstancesPlugin plugin) {
        long gen = session.generation();
        if (game.getState() != GameState.PREPARING || game.getSession() == null
                || game.getSession().generation() != gen) {
            return; // stale: timed out / superseded
        }
        org.joml.Vector3d returnPoint = config.lobbyReturnSpawnPosition();
        Transform engineReturn = new Transform(returnPoint.x(), returnPoint.y(), returnPoint.z());
        boolean flatDefault = !InstanceSpike.templateHasSavedChunks(template);
        java.util.concurrent.CompletableFuture<World> spawned;
        try {
            spawned = plugin.spawnInstance(template, null, lobbyWorld, engineReturn, cfg -> {
                InstanceWorldConfig instanceCfg = InstanceWorldConfig.ensureAndGet(cfg);
                // NO removal conditions while the session is live:
                // WorldEmptyCondition removes the world the instant
                // the last player leaves (its timeout only covers
                // waiting for the FIRST player), which killed the
                // farm copy on disconnect and made reconnect
                // impossible (live 2026-12-15). Default is no
                // conditions; safeRemoveInstance at match end sets
                // REMOVE_WHEN_EMPTY then, when removal is wanted.
                instanceCfg.setRemovalConditions();
                // Crash orphan cleanup: delete copy folder on
                // remove / next universe start (RemovalSystem
                // sets these at removal anyway; early only
                // affects a server dying mid-match).
                cfg.setDeleteOnRemove(true);
                cfg.setDeleteOnUniverseStart(true);
                // A live match copy must tick and its NPCs must
                // not be frozen. The template EDIT world is
                // Creative with frozen NPCs; if those flags
                // ride into the copy, dummy chickens stand
                // still (live bug 2026-12-15). Log what was
                // inherited, then force the live values.
                log.accept("Haywire: farm copy config inherited ticking=" + cfg.isTicking()
                        + " blockTicking=" + cfg.isBlockTicking()
                        + " allNPCFrozen=" + cfg.isAllNPCFrozen()
                        + " editMode=" + instanceCfg.isEditMode()
                        + " preventReconnection=" + instanceCfg.shouldPreventReconnection()
                        + " — forcing ticking/unfrozen for the match.");
                instanceCfg.setEditMode(false);
                cfg.setTicking(true);
                cfg.setBlockTicking(true);
                cfg.setIsAllNPCFrozen(false);
                cfg.setSpawningNPC(true);
                if (flatDefault) cfg.setWorldGenProvider(InstanceSpike.flatGrassProvider());
            });
        } catch (RuntimeException error) {
            game.prepareFailed(gen, "spawning the farm copy failed (" + error.getMessage() + ")");
            return;
        }
        spawned.whenComplete((copy, error) -> {
            if (error != null || copy == null) {
                cleanupPartialCopies(template);
                game.prepareFailed(gen, "spawning the farm copy failed ("
                        + (error == null ? "no world returned" : rootMessage(error))
                        + "). Nobody was teleported; see the server log");
                return;
            }
            if (!worldAlive(copy)) {
                cleanupPartialCopies(template);
                game.prepareFailed(gen, "the farm copy died while spawning. "
                        + "Nobody was teleported; see the server log");
                return;
            }
            if (game.getState() != GameState.PREPARING || game.getSession() == null
                    || game.getSession().generation() != gen) {
                InstancesPlugin.safeRemoveInstance(copy);
                log.accept("Haywire: discarded stale farm copy '" + copy.getName() + "'.");
                return;
            }
            sessionWorld = copy;
            sessionGeneration = gen;
            deadExecuteLoggedWorld = null;
            disconnectedInMatch.clear();
            seenInFarmCopy.clear();
            allDisconnectedSinceMs = 0;
            log.accept("Haywire: farm copy ready — '" + copy.getName() + "' for session " + gen + ".");
            game.instanceReady(gen);
        });
    }

    private static String rootMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        return String.valueOf(cause.getMessage());
    }

    private void cleanupPartialCopies(String template) {
        try {
            Universe universe = Universe.get();
            if (universe == null) return;
            for (World candidate : universe.getWorlds().values()) {
              try {
                if (!worldAlive(candidate)) continue;
                InstanceWorldConfig instance = InstanceWorldConfig.get(candidate.getWorldConfig());
                if (instance != null && !instance.isEditMode()
                        && template.equals(instance.getInstanceName())
                        && candidate.getPlayerCount() == 0 && candidate != sessionWorld
                        && !protectedWorld.test(candidate)) {
                    // Scoped cleanup: a live copy belonging to
                    // another concurrent match (or the spike) is
                    // empty only because its players have not
                    // teleported in yet / just left — removing it
                    // here would kill that match. Only unowned
                    // partial copies are marked.
                    InstancesPlugin.safeRemoveInstance(candidate);
                    log.accept("Haywire: marked partial farm copy '" + candidate.getName() + "' for removal.");
                }
              } catch (RuntimeException ignored) { /* one dead candidate never blocks the rest */ }
            }
        } catch (RuntimeException error) {
            log.accept("Haywire: partial-copy cleanup failed: " + error);
        }
    }

    @Override
    public void onPrepareFailed(String reason, boolean requeued, List<String> realPlayerIds) {
        // No scramble ever started, and the lobby number came
        // off at countdown FINISHED (before preparing). Clear
        // any desired countdown anyway, so a requeue's fresh
        // countdown is the only thing that can show a number.
        for (String playerId : realPlayerIds) {
            countdownDesired.remove(playerId);
        }
        sessionWorld = null;
        sessionGeneration = -1;
        if (!requeued) {
            if (mountedAnimalId != null) unmountCarry(mountedAnimalId);
            pendingDummySpawnGeneration = -1;
            dummySpawner.clearAll();
        }
        for (String playerId : realPlayerIds) {
            PlayerRef ref = playerRefOf(playerId);
            if (ref == null) continue;
            sendChat(ref, "Haywire: the match could not start — " + reason + ".");
            sendChat(ref, requeued
                    ? "Haywire: you have been put back in the queue; the countdown restarted. "
                            + "Fix the problem and it will try again."
                    : "Haywire: you have been removed from the queue. Fix the problem, "
                            + "then step off the pad and back on to queue again.");
        }
    }

    // Reconnect (best effort, polled once a second): a roster
    // player who disconnected mid-match and is back online but
    // not in the farm copy gets transferred back in, re-morphed
    // and re-locked if an animal. If they rejoined inside the
    // copy, morph/camera/clicks are re-applied once.
    public void pollReconnects() {
        if (checkFarmWorldHealth()) return;
        MatchSession session = game.getSession();
        World copy = farmWorld();
        if (session == null || copy == null
                || (game.getState() != GameState.SCRAMBLE && game.getState() != GameState.PLAYING
                    && game.getState() != GameState.END_SCREEN)) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) return;
        List<String> roster = new ArrayList<>();
        if (session.farmerId() != null) roster.add(session.farmerId());
        roster.addAll(session.animalIds());
        // All real players gone: keep seats for a grace period
        // (reconnect rejoins), then end cleanly — never hold a
        // farm copy nobody is in, ticking forever.
        int realRoster = 0;
        int realOnline = 0;
        for (String playerId : roster) {
            if (session.isDummy(playerId)) continue;
            realRoster++;
            try {
                if (universe.getPlayer(UUID.fromString(playerId)) != null) realOnline++;
            } catch (IllegalArgumentException ignored) { }
        }
        if (realRoster > 0 && realOnline == 0 && game.getState() != GameState.END_SCREEN) {
            long now = System.currentTimeMillis();
            if (allDisconnectedSinceMs == 0) {
                allDisconnectedSinceMs = now;
                log.accept("Haywire: all real players disconnected mid-match — "
                        + "keeping their seats for " + (ALL_DISCONNECTED_GRACE_MS / 1000)
                        + "s for reconnect, then the match ends cleanly.");
            } else if (now - allDisconnectedSinceMs >= ALL_DISCONNECTED_GRACE_MS) {
                allDisconnectedSinceMs = 0;
                log.accept("Haywire: no real player reconnected within the grace "
                        + "period — ending the match cleanly.");
                game.endMatch("all real players disconnected");
                return;
            }
        } else {
            allDisconnectedSinceMs = 0;
        }
        for (String playerId : roster) {
            if (session.isDummy(playerId)) continue;
            PlayerRef ref;
            try { ref = universe.getPlayer(UUID.fromString(playerId)); }
            catch (IllegalArgumentException e) { continue; }
            if (ref == null) {
                // Drop only the tracker entry: the freecam type
                // persists on their saved player, and reconnect
                // below re-enters / re-tracks it (idempotent).
                freecamTracker.markExited(playerId);
                if (disconnectedInMatch.add(playerId)) {
                    log.accept("Haywire: " + playerId + " disconnected mid-match — "
                            + "their seat is kept; reconnect rejoins the farm copy.");
                }
                continue;
            }
            World playerWorld = universe.getWorld(ref.getWorldUuid());
            boolean inCopy = playerWorld != null
                    && playerWorld.getName().equals(copy.getName());
            if (inCopy) seenInFarmCopy.add(playerId);
            boolean wasDisconnected = disconnectedInMatch.remove(playerId);
            if (!wasDisconnected && !(seenInFarmCopy.contains(playerId) && !inCopy)) continue;
            boolean isFarmer = playerId.equals(session.farmerId());
            log.accept("Haywire: " + ref.getUsername() + " reconnected mid-match — rejoining.");
            if (game.getState() == GameState.END_SCREEN) {
                if (game.hasSkippedEndScreen(playerId) || endScreenReturned.contains(playerId)) {
                    returnFromEndScreen(playerId);
                    continue;
                }
                sendChat(ref, "Haywire: welcome back — the end screen recap is showing.");
                disableMap(ref);
                if (playerWorld == null || !playerWorld.getName().equals(copy.getName())) {
                    // Shot camera FIRST, before the transfer:
                    // the body lands at farm spawn, but the
                    // detached fixed shot is already what the
                    // player sees, so there is no spawn flash
                    // while the recap re-applies after settle.
                    GameConfig.EndScreenShot shot =
                            config.endScreenShot(endScreenAnimalsWon);
                    if (shot != null) applyEndScreenShot(ref, shot);
                    teleportPlayer(playerId, isFarmer);
                }
                showHud(ref);
                long recapGen = session.generation();
                java.util.concurrent.CompletableFuture.delayedExecutor(
                        700, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
                    if (game.getState() == GameState.END_SCREEN
                            && game.getSession() != null
                            && game.getSession().generation() == recapGen) {
                        showEndScreenFor(playerId);
                    }
                });
                continue;
            }
            sendChat(ref, "Haywire: welcome back — rejoining your match.");
            applyMatchAdventure(playerId, "reconnect");
            // Invulnerability is lost in the transfer back
            // into the copy (see ensureMatchInvulnerable):
            // re-assert once the transfer has landed.
            long invulnGen = session.generation();
            java.util.concurrent.CompletableFuture.delayedExecutor(
                    1000, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
                if (sessionLive(invulnGen)) ensureMatchInvulnerable(playerId);
            });
            if (playerWorld == null || !playerWorld.getName().equals(copy.getName())) {
                teleportPlayer(playerId, isFarmer);
            }
            if (!isFarmer && game.getPenManager().isEscaped(playerId)) {
                // Escaped reconnect: back into ghost freecam,
                // never re-morphed, no chicken role card (the
                // teleport above already sent one — known wart,
                // wording only). Delayed settle like the morph
                // path, generation + still-escaped + PLAYING
                // re-checked, and enter retries while the
                // transfer lands. Idempotent if the type
                // persisted through the disconnect.
                sendChat(ref, "Haywire: you already escaped — back to spectating.");
                long reconnectGen = session.generation();
                java.util.concurrent.CompletableFuture.delayedExecutor(
                        500, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
                    if (!sessionLive(reconnectGen)
                            || game.getState() != GameState.PLAYING
                            || !game.getPenManager().isEscaped(playerId)) {
                        return;
                    }
                    enterFreecamSpectate(playerId, false);
                });
            } else if (!isFarmer) {
                long reconnectGen = session.generation();
                java.util.concurrent.CompletableFuture.delayedExecutor(
                        500, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
                    if (!sessionLive(reconnectGen)) return;
                    morphAnimal(playerId);
                    java.util.concurrent.CompletableFuture.delayedExecutor(
                            500, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
                        if (!sessionLive(reconnectGen)) return;
                        PlayerRef current = playerRefOf(playerId);
                        if (current != null) forceThirdPersonCamera(current, playerId);
                        applyAnimalVaulting(playerId);
                        setAnimalClicks(playerId);
                    });
                });
            } else {
                setFarmerClicks(playerId);
            }
            showHud(ref);
        }
    }

    // Check every online player against the two lobby pads. Called
    // once a second by the tick (HaywirePlugin). Does nothing unless
    // the match is in LOBBY — once a match starts, pads stop mattering
    // until the next lobby opens.
    public void pollPads() {
        if (game.getState() != GameState.LOBBY) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        World lobbyWorld = resolveLobbyWorld(config, log);
        if (lobbyWorld == null) {
            return;
        }
        // Selector props are entry-only (2026-12-26): spawned/
        // verified when a player enters the lobby, never polled
        // here — the per-second NPC ensure duplicated ~50 bodies
        // per spot while the lobby chunk was unloaded.
        Set<String> seenOnline = new HashSet<>();
        for (PlayerRef playerRef : universe.getPlayers()) {
            if (playerRef == null) {
                continue;
            }
            String playerId = playerRef.getUuid().toString();
            seenOnline.add(playerId);
            if (ownedElsewhere.test(playerId)) {
                // In a running match (or preparing for one): pads
                // must never queue/unqueue them, and the stale
                // click/freecam sweeps below must never strip a
                // live match's state. Their own match bridge
                // owns them until it returns them to the lobby.
                continue;
            }
            // A farmer-click override must never leak into the
            // lobby: it replaces Primary (block breaking), so a
            // stale one left by a crash/relog would stop normal
            // breaking around the pads (Alayna, 2026-12-11).
            if (staleClicksChecked.add(playerId)) {
                clearStaleFarmerClicks(playerRef);
            }
            // Same for a stale escaped-freecam type: it
            // persists on the saved player, so a crash/relog
            // or a match ending while offline must never leave
            // someone ghosting around the lobby pads.
            if (staleFreecamChecked.add(playerId)) {
                clearStaleFreecam(playerRef);
            }
            World playerWorld = universe.getWorld(playerRef.getWorldUuid());
            if (playerWorld == null || !playerWorld.getName().equals(lobbyWorld.getName())) {
                // Not in the lobby world: if they were queued from a
                // pad, they have effectively stepped off it.
                stepOffPad(playerRef, playerId);
                continue;
            }
            org.joml.Vector3d position = playerRef.getTransform().getPosition();
            RolePreference padNow = padAt(position.x(), position.z());
            RolePreference padBefore = lastPad.get(playerId);
            if (padNow == padBefore) {
                // No change: still on the same pad, or still off both.
                continue;
            }
            // The pad changed. Whatever happened, the player gets
            // exactly ONE chat message about it (see below) — never
            // a "left" message followed by a "joined" message when
            // they just switched pads. The console log keeps its
            // own lines, as before.
            boolean wasQueued = padBefore != null;
            if (wasQueued) {
                game.getLobby().leave(playerId);
            }
            if (padNow == null) {
                lastPad.remove(playerId);
                log.accept("Haywire: player " + playerRef.getUsername() + " stepped off the pads and left the queue.");
                if (wasQueued) {
                    sendChat(playerRef, "Haywire: you stepped off the pad and left the queue.");
                }
            } else {
                boolean joined = game.getLobby().join(playerId, padNow);
                String roleWord = padNow == RolePreference.FARMER ? "Farmer" : "Animal";
                if (joined) {
                    lastPad.put(playerId, padNow);
                    log.accept("Haywire: player " + playerRef.getUsername() + " stepped on the "
                            + (padNow == RolePreference.FARMER ? "farmer" : "animal")
                            + " pad and joined the queue (" + game.getLobby().queuedCount() + " queued).");
                    if (wasQueued) {
                        // Switched pads: one message, with the new
                        // role — not a leave message plus a join
                        // message.
                        sendChat(playerRef, "Haywire: you switched to the " + roleWord
                                + " pad — you are now queued as " + roleWord
                                + " (" + game.getLobby().queuedCount() + "/" + game.getGameConfig().maxTotalPlayers() + " queued).");
                    } else {
                        sendChat(playerRef, "Haywire: you joined the queue as " + roleWord
                                + " (" + game.getLobby().queuedCount() + "/" + game.getGameConfig().maxTotalPlayers() + " queued)."
                                + (padNow == RolePreference.ANIMAL
                                        ? " Your animal: " + AnimalType.byIdOrDefault(
                                                game.getLobby().animalPreferenceOf(playerId)).displayName()
                                                + " — press F / right-click a lobby animal to change it"
                                                + " (no pick = Chicken)."
                                        : ""));
                    }
                } else {
                    // Lobby full: they are on the pad but could not
                    // queue. Forget the pad so stepping off and back
                    // on tries again instead of being ignored.
                    lastPad.remove(playerId);
                    log.accept("Haywire: player " + playerRef.getUsername() + " stepped on the "
                            + (padNow == RolePreference.FARMER ? "farmer" : "animal")
                            + " pad, but the lobby is full — they could not queue.");
                    sendChat(playerRef, "Haywire: the lobby is full — you could not join the queue. "
                            + "Step off and try again when a seat frees up.");
                }
            }
        }
        // Sweep: players who logged out while queued from a pad.
        // They are not online any more, so leave them from the queue
        // and forget their pad, or their seat would stay taken.
        for (String playerId : new HashSet<>(lastPad.keySet())) {
            if (!seenOnline.contains(playerId) && !ownedElsewhere.test(playerId)) {
                game.getLobby().leave(playerId);
                lastPad.remove(playerId);
            }
        }
        // Same sweep by queue entry, not just pad memory: a
        // cohort requeued after a farm-copy spawn failure can
        // hold queue seats for players who disconnected while
        // preparing (their pad entry is already gone). An
        // offline real player's seat frees exactly as if they
        // had logged out standing on the pad. Dummies exempt.
        for (LobbyManager.LobbyEntry entry : game.getLobby().queuedEntries()) {
            if (!entry.isDummy() && !seenOnline.contains(entry.playerId())
                    && !ownedElsewhere.test(entry.playerId())) {
                game.getLobby().leave(entry.playerId());
                lastPad.remove(entry.playerId());
            }
        }
    }

    // Worker presence, once a second in PLAYING. Working a
    // station is now an explicit right-click (DbD-style,
    // Alayna 2026-12-11), so this poll no longer decides who
    // is working from where they stand — it only notices when
    // a worker WALKS AWAY (or is grabbed/penned/offline):
    // their slot frees, the station keeps its progress, and
    // they can right-click again later to resume. A small
    // hysteresis (radius + 0.75) stops edge jitter ending work.
    public void pollStations() {
        if (game.getState() != GameState.PLAYING || !worldAlive(farmWorld())) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        World farmWorld = farmWorld();
        for (TaskManager.StationView station : game.getTaskManager().stations()) {
            for (String workerId : game.getTaskManager().workersOf(station.index())) {
                PlayerRef workerRef = playerRefOf(workerId);
                boolean gone = workerRef == null
                        || game.getPenManager().stateOf(workerId) != PenManager.AnimalState.FREE;
                if (!gone && farmWorld != null) {
                    World playerWorld = universe.getWorld(workerRef.getWorldUuid());
                    gone = playerWorld == null
                            || !playerWorld.getName().equals(farmWorld.getName());
                }
                if (!gone) {
                    org.joml.Vector3d position = workerRef.getTransform().getPosition();
                    double dx = position.x() - station.x();
                    double dz = position.z() - station.z();
                    double leaveRadius = config.taskStationRadius + 0.75;
                    gone = dx * dx + dz * dz > leaveRadius * leaveRadius;
                }
                if (gone) {
                    game.stopTaskWork(workerId);
                    if (workerRef != null) {
                        hideHudPrompt(workerRef);
                        sendChat(workerRef, "Haywire: you left \"" + station.name()
                                + "\" — its progress stays (" + station.hits() + "/"
                                + station.hitsNeeded() + " hits). Right-click the sign to resume.");
                    }
                }
            }
        }
    }

    private void clearAimState() {
        aimingStation.clear();
        aimingGate.clear();
        aimingExitGate.clear();
        exitBarShown.clear();
        blockedExitWarned.clear();
        aimingAnimal.clear();
        aimPromptShown.clear();
        approachShown.clear();
        taskBarShown.clear();
        rescueBarShown.clear();
        lastActivateMillis.clear();
    }

    // AIM POLL — a few times a second (from carryTick) in
    // SCRAMBLE and PLAYING. For every real player in the
    // match, cast their look ray (head position + head
    // direction, read on their world thread) at the things
    // they can interact with, and show the HUD aim prompt
    // ONLY for the thing they are pointing at (Alayna,
    // 2026-12-11). This is the third-person fix: the server
    // knows where the head points whatever the camera does,
    // while the vanilla hover prompt depends on the client
    // crosshair ray that morphed chickens could not land.
    // Boxes match the model (see AimMath): prompt only when
    // hovering the sign/gate/chicken itself, door-style.
    public void pollAim() {
        GameState state = game.getState();
        if (state != GameState.PLAYING && state != GameState.SCRAMBLE) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        for (PlayerRef playerRef : matchPlayerRefs()) {
            String playerId = playerRef.getUuid().toString();
            // Escaped ghosts point at nothing Haywire cares
            // about: no station/gate/exit prompts, no vanilla
            // hint updates (theirs were restored at escape).
            if (game.getPenManager().isEscaped(playerId)) {
                continue;
            }
            World world = universe.getWorld(playerRef.getWorldUuid());
            if (world == null) {
                continue;
            }
            safeExecute(world, () -> {
                try {
                    updateAimFor(world, playerRef, playerId);
                } catch (RuntimeException error) {
                    // A failed aim check just skips this tick.
                }
            });
        }
    }

    // One player's aim, on their world thread.
    private void updateAimFor(World world, PlayerRef playerRef, String playerId) {
        GameState state = game.getState();
        if (state != GameState.PLAYING && state != GameState.SCRAMBLE) {
            return;
        }
        if (game.getPenManager().isEscaped(playerId)) {
            return; // ghost: no prompts (see pollAim)
        }
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) {
            return;
        }
        Store<EntityStore> store = ref.getStore();
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
        if (transform == null || head == null) {
            return;
        }
        org.joml.Vector3d feet = transform.getPosition();
        boolean isFarmer = playerId.equals(game.getFarmerId());
        // Eye height: farmer human ~1.62, morphed chicken low.
        double eyeY = feet.y() + (isFarmer ? 1.62 : 0.6);
        org.joml.Vector3d look = head.getDirection();
        double range = config.aimPromptRange;

        Integer bestStation = null;
        double bestStationHit = Double.MAX_VALUE;
        for (TaskManager.StationView station : game.getTaskManager().stations()) {
            if (!station.active()) {
                continue;
            }
            // Hover the ACTUAL interaction hitbox (Alayna,
            // 2026-12-12), door-style: raycast the placed
            // sign block's own detail boxes, rotation and
            // all. Fallback box only when no sign block is
            // standing there (station added by command).
            Double hover = hoverHitboxHit(world,
                    (int) Math.floor(station.x()), (int) Math.floor(station.y()),
                    (int) Math.floor(station.z()),
                    feet.x(), eyeY, feet.z(), look, range);
            double hit = hover != null ? hover
                    : AimMath.rayBoxHit(feet.x(), eyeY, feet.z(),
                            look.x(), look.y(), look.z(),
                            station.x(), station.y() + 0.5, station.z(),
                            AimMath.SIGN_HALF, AimMath.SIGN_HALF, AimMath.SIGN_HALF, range);
            if (hit >= 0 && hit < bestStationHit) {
                bestStationHit = hit;
                bestStation = station.index();
            }
        }
        String atGateType = null;
        double bestGateHit = Double.MAX_VALUE;
        for (AnimalType gateType : AnimalType.ALL) {
            org.joml.Vector3d pen = config.penPosition(gateType.id());
            if (pen == null) continue;
            GameConfig.PenLayout layout = config.penLayout(gateType.id());
            org.joml.Vector3d interiorDir = config.penInteriorDirection(gateType.id());
            double gateHalfX = AimMath.SIGN_HALF;
            double gateHalfZ = AimMath.SIGN_HALF;
            if (interiorDir != null) {
                boolean normalIsX = Math.abs(interiorDir.x()) > 0.5;
                gateHalfX = normalIsX ? AimMath.GATE_HALF_DEPTH : AimMath.GATE_HALF_WIDTH;
                gateHalfZ = normalIsX ? AimMath.GATE_HALF_WIDTH : AimMath.GATE_HALF_DEPTH;
            }
            Double gateHover = null;
            if (layout.hasGateBlock) {
                for (int[] cell : config.penGatePanelCells(gateType.id())) {
                    Double hit = hoverHitboxHit(world, cell[0], cell[1], cell[2],
                            feet.x(), eyeY, feet.z(), look,
                            Math.max(range, config.rescueRange));
                    if (hit != null && hit >= 0) { gateHover = hit; break; }
                    if (hit != null && gateHover == null) gateHover = hit;
                }
            }
            double fallbackHalfX = gateHalfX;
            double fallbackHalfZ = gateHalfZ;
            if (layout.gateDouble) {
                if (fallbackHalfX > fallbackHalfZ) fallbackHalfX += 0.5;
                else fallbackHalfZ += 0.5;
            }
            boolean hitGate = gateHover != null ? gateHover >= 0
                    : AimMath.isAimingAt(feet.x(), eyeY, feet.z(),
                            look.x(), look.y(), look.z(),
                            pen.x(), pen.y() + 0.55, pen.z(),
                            fallbackHalfX, AimMath.GATE_HALF_HEIGHT, fallbackHalfZ,
                            Math.max(range, config.rescueRange));
            double hitDist = gateHover != null && gateHover >= 0 ? gateHover
                    : distance(feet, pen.x(), pen.y(), pen.z());
            if (hitGate && hitDist < bestGateHit) {
                bestGateHit = hitDist;
                atGateType = gateType.id();
            }
        }
        Integer bestExit = null;
        double bestExitHit = Double.MAX_VALUE;
        for (int slot = 1; slot <= 2; slot++) {
            if (!config.isExitGateSet(slot)) continue;
            for (int[] cell : config.exitGatePanelCells(slot)) {
                Double hit = hoverHitboxHit(world, cell[0], cell[1], cell[2],
                        feet.x(), eyeY, feet.z(), look,
                        Math.max(range, config.exitGateRange));
                double h = hit != null ? hit : -1;
                if (hit == null) {
                    org.joml.Vector3d c = config.exitGatePosition(slot);
                    h = AimMath.rayBoxHit(feet.x(), eyeY, feet.z(), look.x(), look.y(), look.z(),
                            c.x(), c.y() + 2.0, c.z(), 2.0, 2.0, 2.0,
                            Math.max(range, config.exitGateRange));
                }
                if (h >= 0 && h < bestExitHit) { bestExitHit = h; bestExit = slot; }
            }
        }
        String bestAnimal = null;
        double bestAnimalHit = Double.MAX_VALUE;
        if (isFarmer && state == GameState.PLAYING
                && !game.getPenManager().isCarrying()) {
            for (String animalId : game.getAnimalIds()) {
                if (game.getPenManager().stateOf(animalId) != PenManager.AnimalState.FREE) {
                    continue;
                }
                org.joml.Vector3d animalPos = game.isDummy(animalId)
                        ? dummySpawner.bodyPosition(animalId) : playerPosition(animalId);
                if (animalPos == null) {
                    continue;
                }
                AnimalConfig grab = game.animalConfig(game.animalTypeOf(animalId).id());
                double hit = AimMath.rayBoxHit(feet.x(), eyeY, feet.z(),
                        look.x(), look.y(), look.z(),
                        animalPos.x(), animalPos.y() + grab.grabCentreHeight, animalPos.z(),
                        grab.grabHalfWidth, grab.grabHalfHeight,
                        grab.grabHalfWidth, config.farmerGrabRange);
                if (hit >= 0 && hit < bestAnimalHit) {
                    bestAnimalHit = hit;
                    bestAnimal = animalId;
                }
            }
        }
        if (bestStation != null) {
            aimingStation.put(playerId, bestStation);
        } else {
            aimingStation.remove(playerId);
        }
        if (atGateType != null) {
            aimingGate.put(playerId, atGateType);
        } else {
            aimingGate.remove(playerId);
        }
        if (bestExit != null) aimingExitGate.put(playerId, bestExit);
        else aimingExitGate.remove(playerId);
        if (bestAnimal != null) {
            aimingAnimal.put(playerId, bestAnimal);
        } else {
            aimingAnimal.remove(playerId);
        }
        // APPROACH + HOVER SPLIT (Alayna's idea, 2026-12-12):
        // hovering a sign/gate shows the VANILLA crosshair
        // prompt (station name only / Hold [{key}] rescue),
        // per-station sign variants so identity never flips;
        // approaching shows the styled approach HUD with the
        // action. Working a station shows the task bar.
        updateVanillaHints(playerRef, playerId, isFarmer, state);
        updateApproachHud(playerRef, playerId, isFarmer, state, feet);
        updateTaskBarHud(playerRef, playerId, isFarmer, state, feet);
        // The HUD aim prompt keeps ONLY the farmer grab prompt
        // (perfect as-is; chickens are entities, not blocks,
        // so there is no vanilla block hint for them).
        String prompt = isFarmer && state == GameState.PLAYING && bestAnimal != null
                ? "Left-click to grab the "
                        + game.animalTypeOf(bestAnimal).displayName().toLowerCase() : null;
        if (prompt == null) {
            if (aimPromptShown.remove(playerId) != null) {
                withHud(playerRef, HaywireHud::hideAimPrompt);
            }
        } else if (!prompt.equals(aimPromptShown.get(playerId))) {
            aimPromptShown.put(playerId, prompt);
            withHud(playerRef, hud -> hud.showAimPrompt(prompt));
        }
    }

    // Raycast the REAL interaction hitbox of the block in a
    // cell — the same detail boxes the client outlines when
    // you hover a door/gate (BlockBoundingBoxes, verified in
    // the 0.8.1 JAR: BlockType.getInteractionHitboxType ->
    // asset -> get(rotationIndex).getDetailBoxes()). Returns
    // the hit distance, -1 for a clean miss on a real hitbox,
    // or null when there is no readable block/hitbox there
    // (caller falls back to its model box).
    // WHOLE hitbox (Alayna, 2026-12-12: gate prompt only
    // showed in the very middle of the block): the detail
    // boxes alone are the slats/posts with gaps between
    // them, and the server ray starts at the head while the
    // client crosshair is camera-based in third person, so
    // detail-only raycasting prompts only near the middle.
    // Vanilla prompts over the whole hitbox outline, so we
    // raycast the hitbox's BOUNDING box (the union extent:
    // full panel + posts) as well as every detail box, each
    // grown by AimMath.HOVER_TOLERANCE for the head/camera
    // parallax. Still the actual hitbox, not a radius.
    private Double hoverHitboxHit(World world, int blockX, int blockY, int blockZ,
                                  double ox, double oy, double oz,
                                  org.joml.Vector3d look, double range) {
        try {
            ChunkStore chunks = world.getChunkStore();
            Ref<ChunkStore> section =
                    chunks.getChunkSectionReferenceAtBlock(blockX, blockY, blockZ);
            if (section == null || !section.isValid()) {
                return null;
            }
            BlockSection cells = chunks.getStore().getComponent(
                    section, BlockSection.getComponentType());
            if (cells == null) {
                return null;
            }
            int index = cells.get(blockX, blockY, blockZ);
            if (index == BlockType.EMPTY_ID) {
                return null;
            }
            BlockType type = BlockType.getAssetMap().getAsset(index);
            if (type == null) {
                return null;
            }
            String hitboxId = type.getInteractionHitboxType();
            if (hitboxId == null || hitboxId.isBlank()) {
                hitboxId = type.getHitboxType();
            }
            BlockBoundingBoxes boxes = hitboxId == null ? null
                    : BlockBoundingBoxes.getAssetMap().getAsset(hitboxId);
            if (boxes == null) {
                return null;
            }
            BlockBoundingBoxes.RotatedVariantBoxes rotated =
                    boxes.get(cells.getRotationIndex(blockX, blockY, blockZ));
            Box[] detail = rotated == null ? null : rotated.getDetailBoxes();
            Box bounding = rotated == null ? null : rotated.getBoundingBox();
            if ((detail == null || detail.length == 0) && bounding == null) {
                return null;
            }
            // Bounding union first (whole panel/post extent),
            // then the detail boxes themselves.
            java.util.List<Box> all = new java.util.ArrayList<>();
            if (bounding != null) {
                all.add(bounding);
            }
            if (detail != null) {
                java.util.Collections.addAll(all, detail);
            }
            detail = all.toArray(new Box[0]);
            double best = -1;
            for (Box box : detail) {
                if (box == null || box.min == null || box.max == null) {
                    continue;
                }
                double hit = AimMath.rayBoxHit(ox, oy, oz,
                        look.x(), look.y(), look.z(),
                        blockX + (box.min.x() + box.max.x()) / 2.0,
                        blockY + (box.min.y() + box.max.y()) / 2.0,
                        blockZ + (box.min.z() + box.max.z()) / 2.0,
                        (box.max.x() - box.min.x()) / 2.0 + AimMath.HOVER_TOLERANCE,
                        (box.max.y() - box.min.y()) / 2.0 + AimMath.HOVER_TOLERANCE,
                        (box.max.z() - box.min.z()) / 2.0 + AimMath.HOVER_TOLERANCE,
                        range);
                if (hit >= 0 && (best < 0 || hit < best)) {
                    best = hit;
                }
            }
            return best;
        } catch (RuntimeException error) {
            return null;
        }
    }

    // Keep one player's vanilla sign/gate prompt words
    // current. Every station slot gets its OWN key for its
    // OWN sign variant: active = station name only, inactive
    // or completed = no prompt. No nearest-station guessing,
    // so rotating around an inactive sign can never flip the
    // name (Alayna, 2026-12-12). Packet only on change.
    private void updateVanillaHints(PlayerRef playerRef, String playerId,
                                    boolean isFarmer, GameState state) {
        PenManager penManager = game.getPenManager();
        boolean animalOut = !isFarmer
                && penManager.stateOf(playerId) != PenManager.AnimalState.FREE;
        Map<Integer, String> signKeys = new HashMap<>();
        for (TaskManager.StationView station : game.getTaskManager().stations()) {
            boolean showName = station.active() && !station.completed() && !animalOut;
            signKeys.put(station.index(), showName
                    ? PromptHints.stationNameKey(station.name(), station.index())
                    : PromptHints.NONE);
        }
        Map<String, String> gateKeys = new HashMap<>();
        String carriedType = penManager.carriedAnimalId() == null ? null
                : game.animalTypeOf(penManager.carriedAnimalId()).id();
        for (AnimalType type : AnimalType.ALL) {
            String key;
            if (animalOut) {
                key = PromptHints.NONE;
            } else if (isFarmer) {
                key = carriedType != null && !carriedType.equals(type.id())
                        ? PromptHints.gateWrongPenKey(type.id())
                        : PromptHints.gateFarmerKey(type.id());
            } else if (state == GameState.PLAYING && penManager.pennedCount(type.id()) > 0) {
                key = PromptHints.gateRescueKey(type.id());
            } else {
                key = PromptHints.gateNobodyKey(type.id());
            }
            gateKeys.put(type.id(), key);
        }
        vanillaHints.update(playerRef, signKeys, gateKeys,
                exitHintKey(playerId, isFarmer, state, 1),
                exitHintKey(playerId, isFarmer, state, 2));
    }

    private String exitHintKey(String playerId, boolean isFarmer, GameState state, int slot) {
        PenManager pm = game.getPenManager();
        if (!isFarmer && pm.isEscaped(playerId)) return PromptHints.EXIT_ESCAPED;
        if (isFarmer) return PromptHints.EXIT_FARMER;
        if (state != GameState.PLAYING || !game.isMeterFull()) return PromptHints.EXIT_NOT_READY;
        if (pm.exitBlocked()) return PromptHints.EXIT_BLOCKED;
        if (pm.isExitGateOpen(slot)) return PromptHints.EXIT_OPEN;
        return PromptHints.EXIT_READY;
    }
    private String exitApproachText(boolean isFarmer, GameState state, int slot) {
        PenManager pm = game.getPenManager();
        if (isFarmer) return "Exit gate " + slot + " — guard it! Animals must hold F to open it.";
        if (state != GameState.PLAYING || !game.isMeterFull()) return "Exit gate " + slot + " — fill the damage meter first";
        if (pm.exitBlocked()) return "Exit blocked — rescue your friends first!";
        if (pm.isExitGateOpen(slot)) return "Exit gate " + slot + " is open — run through and keep going!";
        return "Hold F at exit gate " + slot + " to open it (" + config.exitGateHoldSeconds + " seconds)";
    }

    // Approach HUD: styled proximity hint with the action,
    // while hover carries just the name (see above). Nearest
    // of station/gate wins; working animals get the task bar
    // instead of an approach line.
    private void updateApproachHud(PlayerRef playerRef, String playerId,
                                   boolean isFarmer, GameState state,
                                   org.joml.Vector3d feet) {
        String text = approachText(playerId, isFarmer, state, feet);
        if (text == null) {
            if (approachShown.remove(playerId) != null) {
                withHud(playerRef, HaywireHud::hideApproach);
            }
        } else if (!text.equals(approachShown.get(playerId))) {
            approachShown.put(playerId, text);
            withHud(playerRef, hud -> hud.showApproach(text));
        }
    }

    private String approachText(String playerId, boolean isFarmer,
                                GameState state, org.joml.Vector3d feet) {
        PenManager penManager = game.getPenManager();
        if (!isFarmer && penManager.stateOf(playerId) != PenManager.AnimalState.FREE) {
            return null; // Penned/carried: rescue/struggle own the screen.
        }
        int working = isFarmer ? -1
                : game.getTaskManager().workingStationIndex(playerId);
        if (working > 0) {
            return null; // Task bar + PRESS NOW own the screen.
        }
        double range = config.approachPromptRange;
        TaskManager.StationView nearStation = null;
        double stationDistance = range;
        for (TaskManager.StationView station : game.getTaskManager().stations()) {
            if (!station.active() || station.completed()) {
                continue;
            }
            double distance = distance(feet, station.x(), station.y(), station.z());
            if (distance <= stationDistance) {
                stationDistance = distance;
                nearStation = station;
            }
        }
        // Nearest pen gate that matters right now: one with
        // penned animals (rescue), or the carried animal's
        // pen for the farmer. Other pens stay silent.
        String nearGateType = null;
        double gateDistance = Double.MAX_VALUE;
        String carriedId = penManager.carriedAnimalId();
        for (AnimalType type : AnimalType.ALL) {
            org.joml.Vector3d pen = config.penPosition(type.id());
            if (pen == null) continue;
            boolean relevant = penManager.pennedCount(type.id()) > 0
                    || (isFarmer && carriedId != null
                            && game.animalTypeOf(carriedId).id().equals(type.id()));
            if (!relevant) continue;
            double d = distance(feet, pen.x(), pen.y(), pen.z());
            if (d < gateDistance) { gateDistance = d; nearGateType = type.id(); }
        }
        boolean nearGate = nearGateType != null && gateDistance <= range;
        int nearExit = -1; double exitDistance = range;
        for (int slot = 1; slot <= 2; slot++) {
            if (!config.isExitGateSet(slot)) continue;
            org.joml.Vector3d c = config.exitGatePosition(slot);
            double d = distance(feet, c.x(), c.y(), c.z());
            if (d <= exitDistance) { exitDistance = d; nearExit = slot; }
        }
        if (nearStation == null && !nearGate && nearExit < 0) {
            return null;
        }
        if (nearExit > 0 && (nearStation == null || exitDistance <= stationDistance)
                && (!nearGate || exitDistance <= gateDistance)) {
            return exitApproachText(isFarmer, state, nearExit);
        }
        if (nearGate && (nearStation == null || gateDistance <= stationDistance)) {
            return gateApproachText(isFarmer, state, penManager, nearGateType);
        }
        String label = stationLabel(nearStation);
        if (state != GameState.PLAYING) {
            return label + " — tasks unlock when the farmer is released";
        }
        if (isFarmer) {
            if (penManager.isCarrying()) {
                return null;
            }
            if (nearStation.workerCount() > 0) {
                return "Animals are working the " + label;
            }
            if (nearStation.hits() > 0) {
                return "Right-click the " + label + " to mess it up ("
                        + nearStation.hits() + "/" + nearStation.hitsNeeded() + " hits)";
            }
            return label + " — no progress to mess up yet";
        }
        if (nearStation.workerCount() >= config.taskMaxWorkers) {
            return label + " is full — animals already working it";
        }
        if (nearStation.hits() > 0) {
            return "Right-click the " + label + " to keep breaking it ("
                    + nearStation.hits() + "/" + nearStation.hitsNeeded() + " hits)";
        }
        return "Right-click the " + label + " to start";
    }

    private String gateApproachText(boolean isFarmer, GameState state,
                                    PenManager penManager, String typeId) {
        AnimalType type = AnimalType.byIdOrDefault(typeId);
        String name = type.displayName().toLowerCase();
        if (isFarmer) {
            if (penManager.isCarrying()) {
                return "Carry the " + name + " to the " + name + " pen gate to pen it";
            }
            return type.displayName() + " pen gate";
        }
        if (state == GameState.PLAYING && penManager.pennedCount(type.id()) > 0) {
            return "Hold F at the " + name + " pen gate to rescue the "
                    + name + (penManager.pennedCount(type.id()) == 1 ? "" : "s");
        }
        return null; // Nobody penned there: no gate approach line.
    }

    private static double distance(org.joml.Vector3d feet,
                                   double x, double y, double z) {
        double dx = x - feet.x();
        double dy = y - feet.y();
        double dz = z - feet.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // Task progress bar while working a station (label +
    // hits fill). The farmer sees it near a station with
    // progress, so regress decisions have the same readout.
    private void updateTaskBarHud(PlayerRef playerRef, String playerId,
                                  boolean isFarmer, GameState state,
                                  org.joml.Vector3d feet) {
        TaskManager.StationView view = null;
        if (state == GameState.PLAYING) {
            int working = isFarmer ? -1
                    : game.getTaskManager().workingStationIndex(playerId);
            if (working > 0) {
                view = game.getTaskManager().stationByIndex(working);
            } else if (isFarmer) {
                double best = config.approachPromptRange;
                for (TaskManager.StationView station : game.getTaskManager().stations()) {
                    if (!station.active() || station.completed() || station.hits() <= 0) {
                        continue;
                    }
                    double distance = distance(feet, station.x(), station.y(), station.z());
                    if (distance <= best) {
                        best = distance;
                        view = station;
                    }
                }
            }
        }
        if (view == null || view.completed()) {
            if (taskBarShown.remove(playerId) != null) {
                withHud(playerRef, HaywireHud::hideTaskBar);
            }
            return;
        }
        String label = stationLabel(view) + " — "
                + view.hits() + "/" + view.hitsNeeded() + " hits";
        float value = view.hitsNeeded() <= 0 ? 0.0f
                : (float) view.hits() / (float) view.hitsNeeded();
        String shown = label + "|" + value;
        if (!shown.equals(taskBarShown.get(playerId))) {
            taskBarShown.put(playerId, shown);
            withHud(playerRef, hud -> hud.showTaskBar(label, value));
        }
    }

    // A station's display label: its flavour name, or a plain
    // "task station N" when the saved name is just a number
    // (older setups named stations "1", "2", ...).
    static String stationLabel(TaskManager.StationView view) {
        String name = view.name() == null ? "" : view.name().trim();
        if (name.isEmpty() || name.chars().allMatch(Character::isDigit)) {
            return "task station " + view.index();
        }
        return name;
    }

    // Rescue progress bar for the holders (Alayna,
    // 2026-12-12): bottom-centre bar filling over the hold
    // seconds, shown only to animals actually holding at
    // the gate; hidden the moment they let go or the rescue
    // finishes (progress resets to 0 and holders empty out
    // next tick). Chat progress line stays as fallback.
    private void updateRescueBars(Universe universe, Set<String> holders,
                                  int progressAfter) {
        updateRescueBars(universe, holders, progressAfter, null);
    }

    private void updateRescueBars(Universe universe, Set<String> holders,
                                  int progressAfter, String typeId) {
        String label = "Rescuing"
                + (typeId == null ? ""
                        : " the " + AnimalType.byIdOrDefault(typeId).displayName().toLowerCase() + "s")
                + " — " + progressAfter + "/"
                + config.rescueHoldSeconds + " seconds";
        float value = config.rescueHoldSeconds <= 0 ? 0.0f
                : (float) progressAfter / (float) config.rescueHoldSeconds;
        String shown = label + "|" + value;
        for (String holderId : holders) {
            if (!shown.equals(rescueBarShown.get(holderId))) {
                rescueBarShown.put(holderId, shown);
                try {
                    PlayerRef holderRef = universe.getPlayer(UUID.fromString(holderId));
                    if (holderRef != null) {
                        withHud(holderRef, hud -> hud.showRescueBar(label, value));
                    }
                } catch (IllegalArgumentException notAUuid) {
                    // A bad id: skip it.
                }
            }
        }
        for (String previousId : new java.util.ArrayList<>(rescueBarShown.keySet())) {
            if (!holders.contains(previousId)) {
                rescueBarShown.remove(previousId);
                try {
                    PlayerRef previousRef = universe.getPlayer(UUID.fromString(previousId));
                    if (previousRef != null) {
                        withHud(previousRef, HaywireHud::hideRescueBar);
                    }
                } catch (IllegalArgumentException notAUuid) {
                    // A bad id: skip it.
                }
            }
        }
    }

    // PENS — poll once a second, in PLAYING only (called by the
    // tick in HaywirePlugin, after pollStations). Does nothing
    // unless the match is PLAYING — there is nothing to pen in
    // the LOBBY or during the SCRAMBLE, and nothing left to carry
    // after the match ends.
    //
    // WHAT IT DOES, in order (the carry itself is the mount
    // lock on the fast tick — see carryTick — never teleport
    // glue; Alayna scrapped nudging entirely):
    //   1. PEN ARRIVAL: if the farmer is carrying someone and is
    //      standing in the coop's circle, pen the animal (the
    //      penning is automatic on arrival — no extra key). If
    //      the coop was never set, nothing is penned, and the
    //      farmer is warned once per match (they were already
    //      told in chat at grab time).
    //   3. RESCUE HOLD: the free animals holding F inside the
    //      coop's circle right now are handed to
    //      HaywireGame.rescueTick, which counts the 5 seconds and
    //      frees every penned animal when the hold finishes. The
    //      holders are told their progress in chat while they
    //      hold. Dummies never hold — there is no player behind
    //      them to press F — so a dummy can never rescue.
    //   4. DUMMY STRUGGLE: a carried dummy chicken gets a small
    //      chance each second, while its struggle window is open,
    //      to land a struggle hit — so Alayna-as-farmer can see
    //      a break-free live, alone. Dummies only exist in test
    //      matches, so this never affects a real game.
    //
    // The farmer is never a rescue holder and never a struggle
    // presser, and penned animals are never holders either — the
    // filters below enforce all three.
    public void pollPens() {
        if (game.getState() != GameState.PLAYING || !worldAlive(farmWorld())) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        PenManager penManager = game.getPenManager();
        String farmerId = game.getFarmerId();
        String carriedId = penManager.carriedAnimalId();
        // The farmer's position, once — every step below needs it.
        // A missing farmer (logged out mid-match) means no pen
        // arrival, and no rescue progress is lost — the
        // rescue tick below still runs with whoever is holding.
        PlayerRef farmerRef = null;
        org.joml.Vector3d farmerPosition = null;
        if (farmerId != null && !game.isDummy(farmerId)) {
            try {
                farmerRef = universe.getPlayer(UUID.fromString(farmerId));
                if (farmerRef != null) {
                    farmerPosition = farmerRef.getTransform().getPosition();
                }
            } catch (IllegalArgumentException notAUuid) {
                // A bad id: no farmer position this tick.
            }
        }
        // 1. PEN ARRIVAL: the farmer walked a carried animal
        // into a pen. Correct pen pens it automatically;
        // wrong pen refuses with a throttled message and the
        // farmer keeps carrying (never pens in the wrong pen).
        if (carriedId != null && farmerPosition != null) {
            AnimalType carriedType = game.animalTypeOf(carriedId);
            org.joml.Vector3d correctPen = config.penPosition(carriedType.id());
            if (correctPen == null && !warnedPenUnset) {
                warnedPenUnset = true;
                log.accept("Haywire pens: the farmer is carrying " + carriedId
                        + " but the " + carriedType.id() + " pen is not set yet — place its gate with "
                        + "/haywire pen gate --animal=" + carriedType.id() + " (operator only).");
            }
            for (AnimalType type : AnimalType.ALL) {
                org.joml.Vector3d pen = config.penPosition(type.id());
                if (pen == null) continue;
                if (!PadZone.contains(farmerPosition.x(), farmerPosition.z(),
                        pen.x(), pen.z(), config.penRadius)) {
                    continue;
                }
                if (type.id().equals(carriedType.id())) {
                    game.penCarriedAt(farmerId, type.id());
                } else {
                    long now = System.currentTimeMillis();
                    if (now - wrongPenWarned.getOrDefault(farmerId, 0L) > 5000) {
                        wrongPenWarned.put(farmerId, now);
                        sendToPlayer(farmerId, "Haywire: wrong pen — this is the "
                                + type.displayName().toLowerCase() + " pen. The "
                                + carriedType.displayName().toLowerCase()
                                + " you are carrying goes in the "
                                + carriedType.displayName().toLowerCase() + " pen.");
                    }
                }
                break;
            }
        }
        // 2. RESCUE HOLD: free animals holding F while aiming
        // at a pen gate, grouped by that pen — each pen's
        // hold frees only that pen's animals.
        {
            Map<String, Set<String>> holdersByType = new HashMap<>();
            for (String holderId : holdingRescue) {
                if (!game.getAnimalIds().contains(holderId) || game.isDummy(holderId)) continue;
                if (penManager.stateOf(holderId) != PenManager.AnimalState.FREE) continue;
                String gateType = aimingGate.get(holderId);
                if (gateType == null || penManager.pennedCount(gateType) == 0) continue;
                org.joml.Vector3d pen = config.penPosition(gateType);
                if (pen == null) continue;
                org.joml.Vector3d holderPosition = playerPosition(holderId);
                if (holderPosition != null && PadZone.contains(
                        holderPosition.x(), holderPosition.z(),
                        pen.x(), pen.z(), config.rescueRange)) {
                    holdersByType.computeIfAbsent(gateType, k -> new HashSet<>()).add(holderId);
                }
            }
            Map<String, Integer> progressBefore = new HashMap<>();
            for (AnimalType type : AnimalType.ALL) {
                progressBefore.put(type.id(), penManager.rescueProgress(type.id()));
            }
            game.rescueTickByPen(holdersByType);
            Set<String> allHolders = new HashSet<>();
            holdersByType.values().forEach(allHolders::addAll);
            // Rescue bar per holder naming their pen's animal.
            for (Map.Entry<String, Set<String>> entry : holdersByType.entrySet()) {
                int after = penManager.rescueProgress(entry.getKey());
                updateRescueBars(universe, entry.getValue(), after, entry.getKey());
                if (after > progressBefore.getOrDefault(entry.getKey(), 0)) {
                    for (String holderId : entry.getValue()) {
                        PlayerRef holderRef = playerRefOf(holderId);
                        if (holderRef != null) {
                            sendChat(holderRef, "Haywire: rescuing the "
                                    + AnimalType.byIdOrDefault(entry.getKey())
                                            .displayName().toLowerCase()
                                    + "s... " + after + "/" + config.rescueHoldSeconds
                                    + " seconds — keep holding F!");
                        }
                    }
                }
            }
            if (!rescueBarShown.isEmpty()) {
                // Hide bars for anyone no longer holding.
                Set<String> stale = new HashSet<>(rescueBarShown.keySet());
                stale.removeAll(allHolders);
                if (!stale.isEmpty()) {
                    for (String staleId : stale) {
                        rescueBarShown.remove(staleId);
                        PlayerRef staleRef = playerRefOf(staleId);
                        if (staleRef != null) withHud(staleRef, HaywireHud::hideRescueBar);
                    }
                }
            }
        }
        // 3. (Rescue prompt is aim-only now — see pollAim.
        // No proximity prompts remain anywhere.)

        // 4. PEN CONTAINMENT + GATE + ESCAPING DUMMIES.
        // A penned real player who walks/jumps out of the coop
        // (the fence is map design; gaps happen) is put back
        // inside — one placement, with a chat line. Only while
        // the gate is shut: during a rescue release nobody is
        // penned any more, so this never fights the run-out.
        {
            Map<String, Integer> pennedIndexByType = new HashMap<>();
            for (String animalId : game.getAnimalIds()) {
                if (penManager.stateOf(animalId) != PenManager.AnimalState.PENNED) continue;
                AnimalType type = game.animalTypeOf(animalId);
                if (!config.hasPenGateDirection(type.id()) || penGate(type.id()).isOpen()) continue;
                int thisIndex = pennedIndexByType.merge(type.id(), 1, Integer::sum) - 1;
                org.joml.Vector3d interior = config.penInteriorPosition(type.id(), thisIndex);
                org.joml.Vector3d wanderCentre = config.penWanderPosition(type.id(), thisIndex);
                if (game.isDummy(animalId)) {
                    org.joml.Vector3d bodyPosition = dummySpawner.bodyPosition(animalId);
                    if (interior != null && bodyPosition != null
                            && config.signedPenDistance(type.id(), bodyPosition) < -0.25) {
                        org.joml.Vector3d putBack = wanderCentre != null ? wanderCentre : interior;
                        dummySpawner.moveBodyTo(animalId, putBack,
                                penFacingRotation(config.penInteriorDirection(type.id())));
                        dummySpawner.setLeashPoint(animalId, putBack);
                    }
                    dummySpawner.ensureBodyState(animalId, DummySpawner.STATE_PENNED);
                    continue;
                }
                org.joml.Vector3d animalPosition = playerPosition(animalId);
                if (animalPosition != null
                        && config.signedPenDistance(type.id(), animalPosition) < -0.5
                        && interior != null) {
                    teleportPlayerTo(animalId, interior);
                    sendToPlayer(animalId, "Haywire: the " + type.displayName().toLowerCase()
                            + " pen gate is shut — wait inside for a teammate to rescue you!");
                }
            }
        }
        // Dummy chickens running out after a rescue: once one
        // is clearly outside the gate (or its time runs out),
        // its leash goes back to the farm spawn and it wanders
        // as normal. Engine movement the whole way.
        if (!escapingDummies.isEmpty()) {
            org.joml.Vector3d farmSpawn = config.templateFarmSpawnPosition(false);
            for (String dummyId : new HashSet<>(escapingDummies.keySet())) {
                int secondsLeft = escapingDummies.getOrDefault(dummyId, 0) - 1;
                org.joml.Vector3d bodyPosition = dummySpawner.bodyPosition(dummyId);
                double signed = bodyPosition == null ? Double.NaN
                        : config.signedPenDistance(game.animalTypeOf(dummyId).id(), bodyPosition);
                boolean out = !Double.isNaN(signed) && signed < -1.0;
                if (out || secondsLeft <= 0) {
                    escapingDummies.remove(dummyId);
                    if (farmSpawn != null) {
                        dummySpawner.setLeashPoint(dummyId, farmSpawn);
                    }
                    dummySpawner.setBodyState(dummyId, DummySpawner.STATE_WANDER);
                    log.accept("Haywire: dummy " + dummyId + (out
                            ? " ran out of the pen — wandering again."
                            : " did not find its way out of the pen in time — wandering again."));
                } else {
                    escapingDummies.put(dummyId, secondsLeft);
                }
            }
        }
        // The gate stays open until a new chicken is penned
        // (Alayna, 2026-12-11) — no auto-close timer. Penning
        // closes it (onPenEvents PENNED); match end/shutdown
        // reset it shut.

        // EXIT GATES: opening holds + crossing escape.
        pollExitGates(universe, penManager);
        if (game.getState() != GameState.PLAYING) return;
        // 5. DUMMY STRUGGLE: a carried dummy chicken struggles a
        // little on its own, so a solo farmer can see a break-free.
        if (carriedId != null && game.isDummy(carriedId)
                && penManager.isStruggleWindowOpen(carriedId)) {
            // 1 in 4 per second, while the window is open — so a
            // dummy usually breaks free after a few windows, not
            // instantly, and not never. The window is 2 seconds,
            // so a dummy gets about 2 chances per window.
            if (Math.random() < 0.25) {
                game.strugglePress(carriedId);
            }
        }
    }

    private void pollExitGates(Universe universe, PenManager penManager) {
        // Opening holders: real FREE animals holding F, aiming
        // at a closed exit gate, within range. Release/move/
        // grab cancels via holder set changing (PenManager).
        Map<String,Integer> holders = new HashMap<>();
        if (game.isMeterFull() && !penManager.exitBlocked()) {
            for (String holderId : holdingRescue) {
                if (!game.getAnimalIds().contains(holderId) || game.isDummy(holderId)) continue;
                if (penManager.stateOf(holderId) != PenManager.AnimalState.FREE) continue;
                Integer slot = aimingExitGate.get(holderId);
                if (slot == null || penManager.isExitGateOpen(slot)) continue;
                org.joml.Vector3d pos = playerPosition(holderId);
                if (pos == null) continue;
                org.joml.Vector3d c = config.exitGatePosition(slot);
                if (c != null && distance(pos, c.x(), c.y(), c.z()) <= config.exitGateRange + 1.0) {
                    holders.put(holderId, slot);
                }
            }
        }
        game.exitTick(holders);
        // Opening progress bar (reuse rescue bar element).
        if (!holders.isEmpty()) {
            int slot = holders.values().iterator().next();
            int progress = penManager.exitProgressForGate(slot);
            String label = "Opening exit gate " + slot + " — " + progress + "/" + config.exitGateHoldSeconds + " seconds";
            float value = config.exitGateHoldSeconds <= 0 ? 0f : (float) progress / config.exitGateHoldSeconds;
            for (String holderId : holders.keySet()) {
                PlayerRef ref = playerRefOf(holderId);
                if (ref != null) { exitBarShown.put(holderId, label); withHud(ref, hud -> hud.showRescueBar(label, value)); }
            }
        }
        for (String prev : new java.util.ArrayList<>(exitBarShown.keySet())) {
            if (!holders.containsKey(prev)) {
                exitBarShown.remove(prev);
                PlayerRef ref = playerRefOf(prev);
                if (ref != null && rescueBarShown.get(prev) == null) withHud(ref, HaywireHud::hideRescueBar);
            }
        }
        // Crossing: FREE real/dummy animals past an open gate.
        for (String animalId : new java.util.ArrayList<>(game.getAnimalIds())) {
            if (penManager.stateOf(animalId) != PenManager.AnimalState.FREE) continue;
            org.joml.Vector3d pos = game.isDummy(animalId)
                    ? dummySpawner.bodyPosition(animalId) : playerPosition(animalId);
            if (pos == null) continue;
            for (int slot = 1; slot <= 2; slot++) {
                if (!config.isExitGateSet(slot)) continue;
                double signed = config.signedExitDistance(slot, pos);
                double lateral = config.exitGateLateral(slot, pos);
                if (Double.isNaN(signed) || Math.abs(lateral) > 2.5) continue;
                org.joml.Vector3d c = config.exitGatePosition(slot);
                if (Math.abs(pos.y() - c.y()) > 5) continue;
                if (penManager.exitBlocked() && signed > 0.5
                        && (penManager.isExitGateOpen(slot) || game.isMeterFull())) {
                    org.joml.Vector3d inside = config.exitGateInsidePosition(slot, 1.5);
                    if (inside != null && !game.isDummy(animalId)) {
                        teleportPlayerTo(animalId, inside);
                        long now = System.currentTimeMillis();
                        if (now - blockedExitWarned.getOrDefault(animalId, 0L) > 5000) {
                            blockedExitWarned.put(animalId, now);
                            sendToPlayer(animalId, "Haywire: exit blocked — your friends are still penned! Rescue them first.");
                        }
                    }
                    break;
                }
                if (penManager.isExitGateOpen(slot) && signed >= config.exitGateEscapeDepth) {
                    game.escapeAnimal(animalId, slot);
                    break;
                }
            }
            if (game.getState() != GameState.PLAYING) return;
        }
    }

    // F tap on exit gate: setup swing check in lobby/template;
    // match tap does nothing (hold opens, farmer cannot close).
    public void exitGateUse(UUID playerId) {
        if (game.getState() != GameState.LOBBY) return;
        PlayerRef clicker = playerRefOf(playerId.toString());
        Universe universe = Universe.get();
        World world = clicker == null || universe == null ? null
                : universe.getWorld(clicker.getWorldUuid());
        // Toggle both for setup check simplicity is wrong;
        // open both shut->open check via closeAll then open nearest is complex.
        // Setup check: open both, next tap closes both.
        if (exitSetupOpen) { exitGate.closeAll(world, config); exitSetupOpen = false; }
        else { exitGate.open(world, config, 1); exitGate.open(world, config, 2); exitSetupOpen = true; }
    }
    private boolean exitSetupOpen;

    // Counts fast ticks, so the tick's slower jobs can run
    // every other tick (see carryTick). Only touched by the
    // fast-tick thread.
    private long carryTickCount = 0;

    // Cow hold-F animation: while a cow animal holds F (rescue
    // gate, exit gate, task sign, struggle — any hold), replay
    // its Hurt animation throttled so the client's continuous
    // vanilla punch clip never takes back over. The chain-start
    // replacement in CowActionAnimationSystem only fires once
    // at press; a 5-second gate hold outlives that one play.
    private void replayCowHoldAnimation(GameState state) {
        if (holdingRescue.isEmpty()) {
            return;
        }
        boolean inPlay = state == GameState.SCRAMBLE || state == GameState.PLAYING;
        long now = System.currentTimeMillis();
        for (String holderId : holdingRescue) {
            boolean isAnimal = game.getAnimalIds().contains(holderId)
                    && !game.isDummy(holderId);
            boolean isCow = isAnimal && game.animalTypeOf(holderId) == AnimalType.COW;
            if (!CowActionAnimationSystem.shouldReplayHold(true, isAnimal, isCow, inPlay)) {
                continue;
            }
            if (!CowActionAnimationSystem.shouldPlay(cowHoldAnimLastMs.get(holderId), now)) {
                continue;
            }
            PlayerRef holderRef = playerRefOf(holderId);
            if (holderRef == null) {
                continue;
            }
            cowHoldAnimLastMs.put(holderId, now);
            safeExecute(farmWorld(), () -> {
                try {
                    String hurt = CowActionAnimationSystem.playHurt(holderRef);
                    if (hurt != null && !cowHoldAnimLogged) {
                        cowHoldAnimLogged = true;
                        log.accept("Haywire: cow hold-F animation replaced with "
                                + hurt + " for " + holderRef.getUsername() + ".");
                    }
                } catch (RuntimeException error) {
                    log.accept("Haywire: cow hold animation failed: " + error);
                }
            });
        }
    }

    // FAST TICK — forty times a second in PLAYING (25 ms,
    // see HaywirePlugin). NO teleport nudging lives here any
    // more (Alayna, 2026-12-11: "scrap the nudging entirely"
    // — Teleport has no interpolation, so nudging is choppy
    // at any rate). The carried animal rides as the farmer's
    // passenger (see mountCarry, the boat/minecart lock) and
    // dummy chickens are real NPCs that walk themselves.
    // This tick only:
    //   1. locks the carried animal's ROTATION to the farmer's
    //      facing (see syncCarryRotation) — rotation only,
    //      never position, so this is not nudging. This runs
    //      EVERY tick: at the old 50 ms period the chicken's
    //      yaw snapped in 20-steps-a-second increments while
    //      the farmer turned, which felt choppy in first
    //      person (Alayna, 2026-12-11). 25 ms halves each
    //      step. (Easing the yaw toward the farmer instead
    //      was rejected: it would make the chicken lag behind
    //      the farmer's facing, so it would no longer exactly
    //      face where they face.)
    //   2. every OTHER tick (the old 50 ms rate, so the faster
    //      tick does not double their cost): refreshes NPC
    //      dummy positions for grab range checks, and
    //      re-asserts the carry mount if the animal dismounted
    //      itself (struggle is the way out, not dismounting).
    public void carryTick() {
        if (checkFarmWorldHealth()) return;
        GameState state = game.getState();
        if (state != GameState.PLAYING && state != GameState.SCRAMBLE) {
            return;
        }
        carryTickCount++;
        // Aim prompts every other fast tick (50 ms), scramble
        // included so animals can find stations before the
        // farmer is released. Was every 10th tick (250 ms):
        // Alayna (2026-12-12) wants the prompt the MOMENT the
        // cursor hovers the hitbox, like vanilla — a quarter
        // second of lag is exactly what made the gate prompt
        // feel worse than vanilla. 50 ms is one server tick
        // pair; the raycasts are a handful of boxes per
        // player, cheap at match size (max 9).
        if (carryTickCount % 2 == 0) {
            pollAim();
        }
        chickenAbilities.tick();
        replayCowHoldAnimation(state);
        if (carryTickCount % 40 == 0) {
            dummySpawner.sweepDesiredStates();
        }
        if (state != GameState.PLAYING) {
            return;
        }
        boolean slowerJobsDue = carryTickCount % 2 == 0;
        if (slowerJobsDue) {
            dummySpawner.refreshNpcPositions();
        }
        String carriedId = game.getPenManager().carriedAnimalId();
        if (carriedId != null) {
            // Keep the farmer's hold pose alive (throttled to
            // every few seconds inside playHoldPose). This is
            // an animation packet, not movement nudging — it
            // never moves the chicken.
            playHoldPose(game.getFarmerId());
        }
        if (carriedId != null && carriedId.equals(mountedAnimalId)) {
            if (!ecsRotationActive) {
                syncCarryRotation();
            }
            if (slowerJobsDue && !mountGivenUp) {
                assertMount();
            }
        } else if (slowerJobsDue && carriedId != null && mountedAnimalId == null && !mountGivenUp) {
            // Mounting failed at grab time (logged once there):
            // retry about once a second (20 slower-job ticks at
            // 50 ms each) rather than every tick, and never by
            // nudging — a carried animal must ride smoothly or
            // not at all.
            if (mountRetryCooldownTicks > 0) {
                mountRetryCooldownTicks--;
            } else {
                mountRetryCooldownTicks = 20;
                mountCarry(game.getFarmerId(), carriedId);
            }
        }
    }

    // A lobby-countdown moment: turn it into a chat message for
    // every REAL player queued at that moment. The event already
    // carries only real player ids (LobbyManager leaves the
    // dummies out), so there is nobody to skip here — just nobody
    // to message if a queued id is not a UUID or is offline.
    // Alayna asked for exactly three moments (2026-12-10): the
    // countdown starting, 10 seconds left, and the match starting
    // — plus a cancellation message, so a cancelled countdown
    // does not leave queued players wondering why nothing
    // happened. No chat message every second; the final
    // seconds also get the big on-screen number (DISPLAY).
    // The message goes out on the direct path (sendChat, below),
    // the same one the pad messages and the role card use.
    @Override
    public void onLobbyCountdown(LobbyManager.CountdownEvent event) {
        // The big on-screen number (final seconds on the pads):
        // HUD only, no chat. Only the event's real queued
        // players are named — nobody else in the lobby, nobody
        // in a running match, and never a dummy.
        if (event.kind() == LobbyManager.CountdownKind.DISPLAY) {
            for (String playerId : event.realPlayerIds()) {
                showCountdownFor(playerId, CountdownDisplay.lobbyDetail(),
                        event.secondsRemaining());
            }
            return;
        }
        if (event.kind() == LobbyManager.CountdownKind.DISPLAY_HIDDEN) {
            for (String playerId : event.realPlayerIds()) {
                // The lobby HUD exists only for this countdown,
                // so hiding takes the whole HUD away — the match
                // bridge adds its own under the same key later.
                hideCountdownFor(playerId, true);
            }
            return;
        }
        String text = switch (event.kind()) {
            case STARTED -> "Haywire: match starting in " + event.secondsRemaining() + " seconds!";
            case TEN_SECONDS_LEFT -> "Haywire: 10 seconds left!";
            case FINISHED -> "Haywire: match starting!";
            case CANCELLED -> "Haywire: countdown cancelled — not enough players. Queue up again to start a match!";
            case DISPLAY, DISPLAY_HIDDEN -> null; // handled above
        };
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        for (String playerId : event.realPlayerIds()) {
            // Finished (match preparing) and cancelled both take
            // the big number away, whoever is still queued. A
            // player who stepped off and caused the cancel was
            // already hidden by their DISPLAY_HIDDEN.
            if (event.kind() == LobbyManager.CountdownKind.FINISHED
                    || event.kind() == LobbyManager.CountdownKind.CANCELLED) {
                hideCountdownFor(playerId, true);
            }
            try {
                PlayerRef playerRef = universe.getPlayer(UUID.fromString(playerId));
                if (playerRef != null && text != null) {
                    sendChat(playerRef, text);
                }
            } catch (IllegalArgumentException notAUuid) {
                // A bad id: skip it, so one bad id never blocks
                // the message for the rest of the queue.
            }
        }
    }

    // The scramble's big on-screen countdown, for THIS match's
    // real players only (concurrent matches each have their own
    // bridge, so numbers can never cross between farms). The
    // wording differs per role; dummies get nothing. An offline
    // player's desired number is still remembered, so a
    // reconnect mid-scramble shows the current second.
    @Override
    public void onScrambleCountdown(int secondsRemaining, String farmerId,
                                    List<String> animalIds, List<String> dummyIds) {
        if (farmerId != null && (dummyIds == null || !dummyIds.contains(farmerId))) {
            showCountdownFor(farmerId, CountdownDisplay.scrambleDetail(true),
                    secondsRemaining);
        }
        if (animalIds != null) {
            for (String animalId : animalIds) {
                if (dummyIds != null && dummyIds.contains(animalId)) {
                    continue;
                }
                showCountdownFor(animalId, CountdownDisplay.scrambleDetail(false),
                        secondsRemaining);
            }
        }
    }

    // Farmer released / scramble skipped / match ended during
    // the scramble: the number comes off, the match HUD stays.
    @Override
    public void onScrambleCountdownHidden(String farmerId,
                                          List<String> animalIds, List<String> dummyIds) {
        if (farmerId != null && (dummyIds == null || !dummyIds.contains(farmerId))) {
            hideCountdownFor(farmerId, false);
        }
        if (animalIds != null) {
            for (String animalId : animalIds) {
                if (dummyIds == null || !dummyIds.contains(animalId)) {
                    hideCountdownFor(animalId, false);
                }
            }
        }
    }

    // Remember + show one player's countdown number. Adds
    // their HUD first if this bridge has none for them (lobby
    // final seconds; scramble start races the add — see
    // countdownDesired).
    private void showCountdownFor(String playerId, String detail, int secondsRemaining) {
        if (playerId == null || playerId.startsWith("dummy-")) {
            return;
        }
        countdownDesired.put(playerId, detail + "|" + secondsRemaining);
        PlayerRef playerRef = playerRefOf(playerId);
        if (playerRef == null) {
            return; // offline: desired state applies on reconnect
        }
        if (huds.containsKey(playerId)) {
            withHud(playerRef, hud -> hud.showCountdown(detail, secondsRemaining));
        } else {
            showHud(playerRef);
        }
    }

    // Forget + hide one player's countdown number.
    // removeHud=true also takes the whole HUD away (lobby:
    // it existed only for the countdown).
    private void hideCountdownFor(String playerId, boolean removeHud) {
        if (playerId == null) {
            return;
        }
        countdownDesired.remove(playerId);
        PlayerRef playerRef = playerRefOf(playerId);
        if (playerRef != null && huds.containsKey(playerId)) {
            withHud(playerRef, HaywireHud::hideCountdown);
        }
        if (removeHud) {
            hideHud(playerId);
        }
    }

    // Task events from the game: turn each one into chat for the
    // right players, plus the on-screen HUD (see HaywireHud) and,
    // for the meter filling, a big centre-screen title. Called
    // from HaywireGame while PLAYING (and once when PLAYING
    // starts, for the meter-started event).
    // The damage meter is visible to BOTH teams, so completions
    // and the meter filling are broadcast to the whole match;
    // a window opening is only for the animals working that
    // station; a miss alert is only for the farmer.
    @Override
    public void onTaskEvents(List<TaskEvent> events) {
        for (TaskEvent event : events) {
            switch (event.kind()) {
                case WINDOW_OPENED -> {
                    // Each worker has their OWN window now; the
                    // event names the one animal it is for.
                    sendWindowPrompt(event);
                }
                case WINDOW_CLOSED -> {
                    hideWindowPrompt(event);
                }
                case STATION_COMPLETED -> {
                    // Completions normally arrive through the press
                    // path (showPressResult, below), not through
                    // events — but if one ever does, broadcast it
                    // the same way. Points are PointsPerTask, not
                    // the hit count (event.hits() is hits, 3).
                    String who = playerName(event.playerId());
                    broadcastToMatch("Haywire: task complete — \"" + event.stationName() + "\"! "
                            + "Damage meter: " + event.completed() + "/" + event.needed() + ". "
                            + who + " earned +" + game.getGameConfig().pointsPerTask + " points.");
                    broadcastHudDamage(event.completed(), event.needed());
                    stationMarkers.remove(event.stationIndex());
                    chickenAbilities.grantSpinCharge(event.playerId());
                }
                case METER_FULL -> {
                    broadcastToMatch("Haywire: the damage meter is FULL ("
                            + event.completed() + "/" + event.needed() + ") — the gates are ready!");
                    broadcastHudDamage(event.completed(), event.needed());
                    broadcastEventTitle("Damage meter FULL!",
                            "The gates are ready!");
                }
                case FARMER_ALERT -> {
                    // A miss is told to the farmer where the press
                    // happens (showPressResult, below) — this event
                    // is never produced by the tick, so if one ever
                    // arrives, log it rather than dropping it
                    // silently.
                    log.accept("Haywire: farmer alert for \"" + event.stationName()
                            + "\" arrived through the event path — the farmer was already told at press time.");
                }
                case METER_STARTED -> {
                    broadcastToMatch("Haywire: the damage meter is live — 0/"
                            + event.needed() + " tasks done. Break things at the task stations to fill it!");
                    broadcastHudDamage(0, event.needed());
                    // Farmer released: stations start glowing
                    // (never during scramble — Alayna's design).
                    if (!worldAlive(farmWorld())) break;
                    stationMarkers.spawnGlowAll(
                            stationMarkerWorld(game.getFarmerId()),
                            game.getTaskManager().stations(),
                            config.stationGlowEnabled);
                }
            }
        }
    }

    // Pen events from the game: turn each one into chat for the
    // right players, plus the on-screen HUD prompt (for struggle
    // windows — the same "PRESS NOW!" element the tasks use),
    // the carry effects (freeze the animal, slow the farmer),
    // and dummy body moves (a grabbed dummy travels with the
    // farmer, a penned dummy goes to the coop, a rescued dummy
    // goes back to the farm spawn). Called from HaywireGame
    // while PLAYING. A listener error must never break the game
    // — each event is handled in its own try/catch, so one bad
    // event never blocks the rest.
    @Override
    public void onPenEvents(List<PenManager.PenEvent> events) {
        for (PenManager.PenEvent event : events) {
            try {
                switch (event.kind()) {
                    case GRABBED -> {
                        escapingDummies.remove(event.animalId());
                        // The farmer picked an animal up. Freeze
                        // the animal (they cannot run away while
                        // carried) and slow the farmer (carrying
                        // is heavy). The animal is told to
                        // struggle; the farmer is told where to
                        // take them — or, if the coop was never
                        // set, that there is nowhere to take them
                        // yet (and how to set it).
                        String animalName = playerName(event.animalId());
                        AnimalType grabbedType = game.animalTypeOf(event.animalId());
                        sendToPlayer(event.farmerId(), "Haywire: you grabbed " + animalName
                                + " (" + grabbedType.displayName() + ")! Carry them to the "
                                + grabbedType.displayName().toLowerCase()
                                + " pen to pen them (or right-click / G to put them down).");
                        if (config.penPosition(grabbedType.id()) == null) {
                            sendToPlayer(event.farmerId(), "Haywire: the "
                                    + grabbedType.displayName().toLowerCase()
                                    + " pen is not set yet — place its gate with /haywire pen gate --animal="
                                    + grabbedType.id() + " (operator only, in the template editor).");
                        }
                        if (game.isDummy(event.animalId())) {
                            // A dummy body has no freeze effect to
                            // apply. Held state stops its wander;
                            // mountCarry below puts it in the
                            // farmer's hands. Do NOT teleport it
                            // to the farmer here: a Teleport
                            // component on a mounted entity makes
                            // the engine remove the mount. The
                            // farmer still slows down for carrying
                            // a dummy (below): a carry is a carry,
                            // test or not.
                            dummySpawner.setBodyState(event.animalId(), DummySpawner.STATE_HELD);
                        } else {
                            sendToPlayer(event.animalId(), "Haywire: the farmer grabbed you! "
                                    + "Struggle — press F when the STRUGGLE! prompt shows. "
                                    + event.struggleNeeded() + " good presses in a row break you free!");
                            applyEffect(event.animalId(), CARRY_FREEZE_EFFECT_ID);
                        }
                        applyEffect(event.farmerId(), carrySlowEffectId(game.animalTypeOf(event.animalId())));
                        // Hold pose: play the hold-a-block
                        // animation on the farmer while they
                        // carry (see playHoldPose) — directly,
                        // with no item in their inventory. The
                        // chicken is riding in their hands
                        // (mountCarry), so the pose and the
                        // chicken move together.
                        playHoldPose(event.farmerId());
                        // The chicken rides in the farmer's hands
                        // as a passenger (see mountCarry) — the
                        // client moves it with the farmer every
                        // frame, so it is smooth and visible in
                        // first person. There is no teleport
                        // fallback if mounting fails — the fast
                        // tick retries the mount instead.
                        mountCarry(event.farmerId(), event.animalId());
                    }
                    case DROPPED -> {
                        // The farmer set the animal down (G). The
                        // freeze and the slows come off — the
                        // animal is free again, where they stand.
                        // The slows come off even for a dummy
                        // carry: the farmer slowed down for it
                        // (see GRABBED), so the slow must come
                        // off too.
                        String animalName = playerName(event.animalId());
                        sendToPlayer(event.farmerId(), "Haywire: you set " + animalName + " down.");
                        if (!game.isDummy(event.animalId())) {
                            sendToPlayer(event.animalId(), "Haywire: the farmer set you down — run!");
                        }
                        if (game.isDummy(event.animalId())) {
                            dummySpawner.setBodyState(event.animalId(), DummySpawner.STATE_WANDER);
                        }
                        removeCarryEffects(event.farmerId(), event.animalId());
                        placeDummyAtFarmer(event.farmerId(), event.animalId());
                    }
                    case PENNED -> {
                        escapingDummies.remove(event.animalId());
                        // The farmer walked a carried animal into
                        // the coop. The freeze and the slows come
                        // off (the pen holds them now, not the
                        // farmer), the farmer banks +PointsPerPen
                        // (HaywireGame did that already — this is
                        // just the announcement), and the whole
                        // match is told how many are penned.
                        // The slows come off even for a dummy
                        // carry, for the same reason as DROPPED.
                        String animalName = playerName(event.animalId());
                        AnimalType pennedType = game.animalTypeOf(event.animalId());
                        broadcastToMatch("Haywire: " + animalName + " ("
                                + pennedType.displayName() + ") was penned in the "
                                + pennedType.displayName().toLowerCase() + " pen! "
                                + event.pennedCount() + "/" + event.animalCount() + " animals penned.");
                        // Inside the pen, BEHIND the gate — never
                        // inside the gate model (Alayna,
                        // 2026-12-11). ORDER MATTERS: unmount
                        // FIRST, then move. The old order queued
                        // the interior teleport while the chicken
                        // was still mounted on the farmer, and a
                        // Teleport on a mounted entity is undone
                        // by mount removal — the chicken ended
                        // up stuck in the gate block. Drop and
                        // break-free already unmounted first.
                        org.joml.Vector3d approach = playerPosition(event.farmerId());
                        if (approach == null) {
                            approach = dummySpawner.bodyPosition(event.farmerId());
                        }
                        // Set down just over half a block past
                        // the gate centre (config
                        // PenInteriorOffset, 0.55 since the
                        // double gate), falling directly on
                        // the other side, facing INTO the pen
                        // so its first wander headings point
                        // away from the gate panels.
                        int penIndex = Math.max(0,
                                game.getPenManager().pennedCount(pennedType.id()) - 1);
                        org.joml.Vector3d interior = config.penInteriorPosition(
                                pennedType.id(), penIndex, approach);
                        removeCarryEffects(event.farmerId(), event.animalId());
                        if (interior != null) {
                            log.accept("Haywire: penned " + event.animalId()
                                    + " set down just inside the pen gate at ("
                                    + interior.x() + ", " + interior.y() + ", "
                                    + interior.z() + ").");
                        }
                        if (game.isDummy(event.animalId())) {
                            if (interior != null) {
                                dummySpawner.moveBodyTo(event.animalId(), interior,
                                        penFacingRotation(config.penInteriorDirection(pennedType.id())));
                                // Leash at the wander centre deep
                                // inside the pen, off the seam —
                                // leashing at the set-down point
                                // pulled the chicken back into
                                // the double-gate seam.
                                org.joml.Vector3d wanderCentre = config.penWanderPosition(
                                        pennedType.id(), penIndex);
                                dummySpawner.setLeashPoint(event.animalId(),
                                        wanderCentre != null ? wanderCentre : interior);
                            }
                            // Wander the pen freely while trapped.
                            dummySpawner.setBodyState(event.animalId(), DummySpawner.STATE_PENNED);
                        } else {
                            sendToPlayer(event.animalId(), "Haywire: you are penned in the "
                                    + pennedType.displayName().toLowerCase() + " pen — "
                                    + "wander the pen and wait for a teammate to rescue you "
                                    + "(they aim at the gate and hold F for 5 seconds)!");
                            org.joml.Vector3d animalPosition = playerPosition(event.animalId());
                            double signed = animalPosition == null ? Double.NaN
                                    : config.signedPenDistance(pennedType.id(), animalPosition);
                            if (interior != null
                                    && (animalPosition == null
                                            || !config.hasPenGateDirection(pennedType.id())
                                            || Double.isNaN(signed) || signed < 0.35 || signed > 2.5)) {
                                teleportPlayerTo(event.animalId(), interior);
                            }
                        }
                        // A new chicken penned closes the gate
                        // behind it (it stood open since the
                        // last rescue). Lock animation: future.
                        penGate(pennedType.id()).close(stationMarkerWorld(event.farmerId()), config);
                    }
                    case BROKE_FREE -> {
                        // 4 struggle hits in a row: the animal is
                        // free again, on the spot. The freeze and
                        // the slows come off — including the
                        // farmer's slows for a dummy break-free
                        // (see DROPPED).
                        String animalName = playerName(event.animalId());
                        if (!game.isDummy(event.animalId())) {
                            sendToPlayer(event.animalId(), "Haywire: you broke free! Run!");
                        }
                        sendToPlayer(event.farmerId(), "Haywire: " + animalName + " broke free!");
                        if (game.isDummy(event.animalId())) {
                            dummySpawner.setBodyState(event.animalId(), DummySpawner.STATE_WANDER);
                        }
                        removeCarryEffects(event.farmerId(), event.animalId());
                        placeDummyAtFarmer(event.farmerId(), event.animalId());
                    }
                    case STRUGGLE_WINDOW_OPENED -> {
                        // The carried animal's skill-check window
                        // opened: show them the prompt, in chat
                        // AND on screen (the same "PRESS NOW!"
                        // element the tasks use, labelled
                        // "STRUGGLE!"). Dummies cannot see a
                        // prompt — their struggle is simulated
                        // by the poll (see pollPens).
                        if (!game.isDummy(event.animalId())) {
                            sendToPlayer(event.animalId(), "Haywire: STRUGGLE! Press F now! ("
                                    + event.struggleHits() + "/" + event.struggleNeeded() + " hits)");
                            PlayerRef animalRef = playerRefOf(event.animalId());
                            if (animalRef != null) {
                                withHud(animalRef, hud -> hud.showStrugglePrompt(
                                        event.struggleHits(), event.struggleNeeded()));
                            }
                        }
                    }
                    case STRUGGLE_WINDOW_CLOSED -> {
                        // The window ran out unpressed: hide the
                        // prompt so it does not linger into the
                        // next idle wait. No penalty for letting
                        // a window pass — only a press at the
                        // wrong moment resets progress.
                        if (!game.isDummy(event.animalId())) {
                            PlayerRef animalRef = playerRefOf(event.animalId());
                            if (animalRef != null) {
                                hideHudPrompt(animalRef);
                            }
                        }
                    }
                    case STRUGGLE_HIT -> {
                        // A good struggle press: progress +1. The
                        // farmer slows further while the animal
                        // has struggle progress (see
                        // Haywire_Struggle_Slow) — including for
                        // a dummy's simulated struggle, so the
                        // farmer feels the same slowdown solo.
                        // The prompt is hidden — the next window
                        // reopens it.
                        if (!game.isDummy(event.animalId())) {
                            sendToPlayer(event.animalId(), "Haywire: struggle hit! "
                                    + event.struggleHits() + "/" + event.struggleNeeded()
                                    + " — keep going!");
                            PlayerRef animalRef = playerRefOf(event.animalId());
                            if (animalRef != null) {
                                hideHudPrompt(animalRef);
                            }
                        }
                        applyEffect(event.farmerId(), STRUGGLE_SLOW_EFFECT_ID);
                    }
                    case STRUGGLE_MISS -> {
                        // A press at the wrong moment: progress
                        // back to 0, and the extra slow comes off
                        // the farmer (they are not struggling any
                        // more — until the next good hit).
                        // Same dummy rule as STRUGGLE_HIT: the
                        // slow comes off either way.
                        if (!game.isDummy(event.animalId())) {
                            sendToPlayer(event.animalId(), "Haywire: you struggled at the wrong "
                                    + "moment — progress reset to 0! Wait for the STRUGGLE! prompt.");
                            PlayerRef animalRef = playerRefOf(event.animalId());
                            if (animalRef != null) {
                                hideHudPrompt(animalRef);
                            }
                        }
                        removeEffect(event.farmerId(), STRUGGLE_SLOW_EFFECT_ID);
                    }
                    case RESCUED -> {
                        // The rescue hold finished: every penned
                        // animal is free at once. Alayna
                        // (2026-12-11): "the gate opens up and
                        // the trapped chickens run away from the
                        // pen" — NO teleporting. The gate block
                        // swings open, real players run out
                        // themselves from inside the pen, and
                        // dummy chickens run out through the
                        // gate on their own engine movement
                        // (Escape state, leash just outside the
                        // gate; pollPens returns them to Wander
                        // once they are out). The gate then STAYS
                        // open (walk-through) until a new chicken
                        // is penned.
                        List<String> rescued = event.rescuedIds();
                        String names = rescued.stream().map(this::playerName)
                                .collect(java.util.stream.Collectors.joining(", "));
                        AnimalType rescuedType = AnimalType.byIdOrDefault(event.animalType());
                        broadcastToMatch("Haywire: the " + rescuedType.displayName().toLowerCase()
                                + " pen is open — " + names + " "
                                + (rescued.size() == 1 ? "is" : "are") + " free!");
                        penGate(rescuedType.id()).open(stationMarkerWorld(game.getFarmerId()), config);
                        org.joml.Vector3d exitPoint = config.penExteriorPosition(rescuedType.id(), 3.5);
                        for (String rescuedId : rescued) {
                            if (game.isDummy(rescuedId)) {
                                if (exitPoint != null && dummySpawner.isNpcBody(rescuedId)) {
                                    dummySpawner.setLeashPoint(rescuedId, exitPoint);
                                    dummySpawner.setBodyState(rescuedId, DummySpawner.STATE_ESCAPE);
                                    escapingDummies.put(rescuedId, 8);
                                } else {
                                    // No placed gate direction (or a
                                    // prop body that cannot run):
                                    // wander from where it stands.
                                    // Still no teleport.
                                    dummySpawner.setBodyState(rescuedId, DummySpawner.STATE_WANDER);
                                    log.accept("Haywire: rescued dummy " + rescuedId
                                            + " cannot run out (no placed pen gate direction "
                                            + "or no NPC body) — wandering from the pen.");
                                }
                            } else {
                                sendToPlayer(rescuedId, "Haywire: you were rescued — "
                                        + "the gate is open, run!");
                            }
                        }
                    }
                    case GATE_OPENED -> {
                        int slot = event.struggleHits();
                        broadcastToMatch("Haywire: exit gate " + slot + " is OPEN — run through and keep going!");
                        exitGate.open(stationMarkerWorld(game.getFarmerId()), config, slot);
                    }
                    case ESCAPED -> {
                        int slot = event.struggleHits();
                        String name = playerName(event.animalId());
                        broadcastToMatch("Haywire: " + name + " escaped through exit gate " + slot + "! "
                                + game.getPenManager().escapedCount() + "/" + event.animalCount() + " escaped.");
                        if (game.isDummy(event.animalId())) {
                            dummySpawner.removeDummy(event.animalId());
                        } else {
                            // Real escaped animal: ghost freecam
                            // (unmorph + clicks back + Haywire_Escaped
                            // type + unlocked third camera, one
                            // world-thread block; chat with fly
                            // controls on success, normal-movement
                            // spectate fallback if the type cannot
                            // go on). If this escape ended the match
                            // (last free animal), the generation
                            // guard inside drops the enter and match
                            // end cleanup owns the player instead.
                            enterFreecamSpectate(event.animalId(), true);
                        }
                    }
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: a pen event (" + event.kind() + ") failed: " + error);
            }
        }
    }

    // Send one chat line to one player by id (real players only —
    // a dummy id is skipped silently, because there is no player
    // to message). Used by the pen events, where the recipient is
    // known by id rather than by PlayerRef.
    private void sendToPlayer(String playerId, String text) {
        if (playerId == null || game.isDummy(playerId)) {
            return;
        }
        PlayerRef playerRef = playerRefOf(playerId);
        if (playerRef != null) {
            sendChat(playerRef, text);
        }
    }

    // A real player's PlayerRef by id, or null when they are
    // offline or the id is not a UUID. Dummies never have one.
    PlayerRef playerRefOf(String playerId) {
        if (playerId == null) {
            return null;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return null;
        }
        try {
            return universe.getPlayer(UUID.fromString(playerId));
        } catch (IllegalArgumentException notAUuid) {
            return null;
        }
    }

    // A real player's position right now, or null when they are
    // offline or the id is not a UUID.
    private org.joml.Vector3d playerPosition(String playerId) {
        PlayerRef playerRef = playerRefOf(playerId);
        if (playerRef == null) {
            return null;
        }
        return playerRef.getTransform().getPosition();
    }

    // Send the PRESS NOW prompt to the ONE worker whose window
    // opened: on screen first (its own HUD group — nothing can
    // hide it but its own close), chat as fallback.
    private void sendWindowPrompt(TaskEvent event) {
        PlayerRef playerRef = playerRefOf(event.playerId());
        if (playerRef == null) {
            return;
        }
        TaskManager.StationView view = game.getTaskManager().stationByIndex(event.stationIndex());
        int hits = view == null ? event.hits() : view.hits();
        int hitsNeeded = view == null ? config.taskHitsToComplete : view.hitsNeeded();
        sendChat(playerRef, "Haywire: PRESS NOW! — press F at \"" + event.stationName() + "\"!");
        withHud(playerRef, hud -> hud.showPressPrompt(event.stationName(), hits, hitsNeeded));
    }

    private void hideWindowPrompt(TaskEvent event) {
        PlayerRef playerRef = playerRefOf(event.playerId());
        if (playerRef != null) {
            hideHudPrompt(playerRef);
        }
    }

    // A player pressed the skill-check — from the F key (the
    // Haywire_Press input action) or from the /haywirepress test
    // harness. Both paths call this same method, so the game
    // logic never knows (or cares) which one the press came from.
    // Returns nothing: the result is shown to the player (and,
    // on a miss, to the farmer) in chat and on the HUD, and logged.
    //
    // WHOSE PRESS IS IT? F does double duty in V1, and this is
    // the router: a CARRIED animal's F press is a STRUGGLE press
    // (see HaywireGame.strugglePress), never a task press — a
    // carried animal cannot work a station from the farmer's
    // arms. Everyone else's F press is a task press, exactly as
    // before (the farmer's is refused by pressTask with FARMER).
    public void pressForPlayer(PlayerRef playerRef) {
        // The /haywirepress command: an explicit press, so the
        // player always gets feedback about what it did.
        pressForPlayer(playerRef, true);
    }

    // Should Haywire handle this F press at all? Pure choice
    // (no world code), so the harness can check it.
    //
    // F is ALSO the vanilla interact key (doors). Haywire only
    // answers when the press could mean something:
    //   - a carried animal struggling (PLAYING), or
    //   - an animal WORKING a station (right-clicked it —
    //     the PRESS NOW skill-check), or
    //   - a penned animal pressing (told to wait).
    // Standing near a station is NOT working it any more, and
    // rescue is a hold, not a tap — everywhere else Haywire
    // stays silent and vanilla interaction is left alone.
    // The explicit /haywirepress command always gets feedback.
    public static boolean shouldHandlePress(GameState state, boolean inMatch,
            boolean isFarmer, boolean isPenned, boolean isCarried,
            boolean isWorking, boolean explicitCommand) {
        if (explicitCommand) {
            return true;
        }
        if (isCarried) {
            return state == GameState.PLAYING;
        }
        if (!inMatch || state == null || state != GameState.PLAYING) {
            return false;
        }
        return isWorking || (isPenned && !isFarmer);
    }

    // F pressed ON a task sign (Use interaction): one
    // skill-check press, but only while WORKING that station
    // (right-click starts work). F on a sign you are not
    // working is silent — the aim prompt already says
    // right-click to start.
    // F on the pen gate. Lobby: swing it open/shut like a
    // vanilla gate (setup/testing). Match: nothing — rescue
    // is the 5-second hold, and a tap must never swing it.
    public void penGateUse(UUID playerId) {
        if (game.getState() != GameState.LOBBY) {
            return;
        }
        // Lobby-state gate swing (template editor setup):
        // toggle the NEAREST pen gate to the clicker, so each
        // of the five gates can be checked where it stands.
        PlayerRef clicker = playerRefOf(playerId.toString());
        Universe universe = Universe.get();
        World world = clicker == null || universe == null ? null
                : universe.getWorld(clicker.getWorldUuid());
        org.joml.Vector3d at = clicker == null ? null
                : clicker.getTransform().getPosition();
        AnimalType nearest = AnimalType.CHICKEN;
        double best = Double.MAX_VALUE;
        if (at != null) {
            for (AnimalType type : AnimalType.ALL) {
                org.joml.Vector3d pen = config.penPosition(type.id());
                if (pen == null) continue;
                double d = distance(at, pen.x(), pen.y(), pen.z());
                if (d < best) { best = d; nearest = type; }
            }
        }
        PenGate gate = penGate(nearest.id());
        log.accept("Haywire: " + nearest.id() + " pen gate Use handled (state="
                + game.getState() + ", gateOpen=" + gate.isOpen() + ").");
        if (gate.isOpen()) {
            gate.close(world, config);
        } else {
            gate.open(world, config);
        }
    }

    public void pressFromStationUse(UUID playerId, int stationIndex) {
        if (playerId == null) {
            return;
        }
        int working = game.getTaskManager().workingStationIndex(playerId.toString());
        if (working < 0 || (stationIndex > 0 && stationIndex != working)) {
            return;
        }
        PlayerRef playerRef = playerRefOf(playerId.toString());
        if (playerRef != null) {
            pressForPlayer(playerRef, false, stationIndex);
        }
    }

    // Right-click ON a task sign (Secondary interaction):
    // animal starts working it, farmer messes it up. Aiming
    // at the sign is what fired this — no proximity rule.
    public void activateFromStationRightClick(UUID playerId, int stationIndex) {
        if (playerId == null) {
            return;
        }
        PlayerRef playerRef = playerRefOf(playerId.toString());
        if (playerRef == null) {
            return;
        }
        int index = stationIndex > 0 ? stationIndex
                : aimingStation.getOrDefault(playerId.toString(), -1);
        if (index < 0) {
            return;
        }
        activateStation(playerRef, index);
    }

    // Shared start/regress by role, with chat feedback.
    private void activateStation(PlayerRef playerRef, int stationIndex) {
        String playerId = playerRef.getUuid().toString();
        long now = System.currentTimeMillis();
        String dedupeKey = playerId + ":" + stationIndex;
        Long last = lastActivateMillis.get(dedupeKey);
        if (last != null && now - last < 500) {
            return;
        }
        lastActivateMillis.put(dedupeKey, now);
        if (game.getState() != GameState.PLAYING) {
            if (game.getState() == GameState.SCRAMBLE) {
                sendChat(playerRef, "Haywire: tasks are locked until the farmer is released.");
            }
            return;
        }
        if (playerId.equals(game.getFarmerId())) {
            showRegressResult(playerRef, game.regressTask(playerId, stationIndex));
        } else {
            // Starting work needs to be AT the sign (work
            // circle), even though the aim prompt shows from
            // further away — otherwise the presence poll would
            // end the work a second later for "leaving".
            TaskManager.StationView view = game.getTaskManager().stationByIndex(stationIndex);
            org.joml.Vector3d position = playerRef.getTransform().getPosition();
            if (view != null && position != null) {
                double dx = position.x() - view.x();
                double dz = position.z() - view.z();
                double reach = config.taskStationRadius + 0.75;
                if (dx * dx + dz * dz > reach * reach) {
                    sendChat(playerRef, "Haywire: get closer to the sign to start working on \""
                            + stationLabel(view) + "\".");
                    return;
                }
            }
            showStartResult(playerRef, game.startTaskWork(playerId, stationIndex));
        }
    }

    private void showStartResult(PlayerRef playerRef, TaskManager.StartResult result) {
        String label = result.stationName() == null || result.stationName().isBlank()
                ? "task station " + result.stationIndex() : result.stationName();
        switch (result.outcome()) {
            case STARTED -> sendChat(playerRef, "Haywire: you start working on \"" + label
                    + "\" (" + result.hits() + "/" + result.hitsNeeded()
                    + " hits) — press F when PRESS NOW! shows. Walk away any time; progress stays.");
            case ALREADY_WORKING -> sendChat(playerRef, "Haywire: you are already working on \""
                    + label + "\" — press F when PRESS NOW! shows.");
            case STATION_FULL -> sendChat(playerRef, "Haywire: \"" + label
                    + "\" is full — " + config.taskMaxWorkers + " animals are already working it.");
            case WORKING_ELSEWHERE -> sendChat(playerRef,
                    "Haywire: you are already working another station — leave it first.");
            case STATION_INACTIVE -> sendChat(playerRef, "Haywire: \"" + label
                    + "\" is not active in this match — try another station.");
            case STATION_COMPLETED -> sendChat(playerRef, "Haywire: \"" + label
                    + "\" is already finished — pick another station.");
            case NOT_PLAYING -> sendChat(playerRef,
                    "Haywire: tasks are locked until the farmer is released.");
            case PENNED -> sendChat(playerRef,
                    "Haywire: you are penned — wait for a teammate to rescue you!");
            case CARRIED -> sendChat(playerRef,
                    "Haywire: you are being carried — struggle with F!");
            case FARMER, DUMMY, NOT_IN_MATCH, NOT_FOUND -> {
                // Silent: not an animal task action.
            }
        }
    }

    private void showRegressResult(PlayerRef playerRef, TaskManager.RegressResult result) {
        String label = result.stationName() == null || result.stationName().isBlank()
                ? "task station " + result.stationIndex() : result.stationName();
        switch (result.outcome()) {
            case REGRESSED -> {
                sendChat(playerRef, "Haywire: you mess up \"" + label + "\" ("
                        + result.hitsBefore() + " -> " + result.hitsAfter() + "/"
                        + result.hitsNeeded() + " hits).");
                broadcastToAnimals("Haywire: the farmer messed up \"" + label + "\" ("
                        + result.hitsAfter() + "/" + result.hitsNeeded() + " hits left)!");
            }
            case NO_PROGRESS -> sendChat(playerRef, "Haywire: \"" + label
                    + "\" has no progress to mess up yet.");
            case WORKERS_PRESENT -> sendChat(playerRef, "Haywire: animals are working \""
                    + label + "\" right now — chase them off first!");
            case ON_COOLDOWN -> sendChat(playerRef, "Haywire: \"" + label
                    + "\" was just messed up — wait " + result.cooldownSecondsLeft() + "s.");
            case STATION_COMPLETED -> sendChat(playerRef, "Haywire: \"" + label
                    + "\" is already finished — too late to mess it up.");
            case STATION_INACTIVE -> sendChat(playerRef, "Haywire: \"" + label
                    + "\" is not active in this match.");
            case NOT_PLAYING, NOT_FARMER, DUMMY, NOT_IN_MATCH, NOT_FOUND -> {
            }
        }
    }

    private void broadcastToAnimals(String text) {
        for (String animalId : game.getAnimalIds()) {
            if (!game.isDummy(animalId)) {
                sendToPlayer(animalId, text);
            }
        }
    }


    // Raycast the five selector spots with each animal's
    // grab box; select on hit. Runs on the player's world
    // thread for head rotation, like the aim poll.
    private boolean trySelectorAim(PlayerRef playerRef) {
        Universe universe = Universe.get();
        if (universe == null) return false;
        World world = universe.getWorld(playerRef.getWorldUuid());
        World lobby = resolveLobbyWorld(config, log);
        if (world == null || lobby == null || !world.getName().equals(lobby.getName())) {
            return false;
        }
        // Cheap distance gate first (sync): only queue the
        // world-thread raycast when near a selector spot.
        org.joml.Vector3d feet = playerRef.getTransform().getPosition();
        boolean near = false;
        for (AnimalType type : AnimalType.ALL) {
            GameConfig.SelectorSpot spot = config.selectorSpot(type.id());
            if (spot != null && spot.set
                    && distance(feet, spot.x, spot.y, spot.z) <= 5.0) {
                near = true;
                break;
            }
        }
        if (!near) return false;
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                Store<EntityStore> store = ref != null && ref.isValid() ? ref.getStore() : null;
                if (store == null) return;
                TransformComponent transform = store.getComponent(ref,
                        TransformComponent.getComponentType());
                HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
                if (transform == null || head == null) return;
                org.joml.Vector3d pos = transform.getPosition();
                org.joml.Vector3d look = head.getDirection();
                AnimalType best = null;
                double bestHit = Double.MAX_VALUE;
                for (AnimalType type : AnimalType.ALL) {
                    GameConfig.SelectorSpot spot = config.selectorSpot(type.id());
                    if (spot == null || !spot.set) continue;
                    AnimalConfig box = game.animalConfig(type.id());
                    double hit = AimMath.rayBoxHit(pos.x(), pos.y() + 1.62, pos.z(),
                            look.x(), look.y(), look.z(),
                            spot.x, spot.y + box.grabCentreHeight, spot.z,
                            Math.max(box.grabHalfWidth, 0.45),
                            Math.max(box.grabHalfHeight, 0.55),
                            Math.max(box.grabHalfWidth, 0.45), 5.0);
                    if (hit >= 0 && hit < bestHit) { bestHit = hit; best = type; }
                }
                if (best != null) {
                    selectAnimal(playerRef.getUuid(), best);
                }
            } catch (RuntimeException ignored) {
                // Aim fallback is best-effort; command still works.
            }
        });
        return true; // near a selector: press consumed either way
    }

    private void pressForPlayer(PlayerRef playerRef, boolean explicitCommand) {
        pressForPlayer(playerRef, explicitCommand, -1);
    }

    private void pressForPlayer(PlayerRef playerRef, boolean explicitCommand, int stationIndex) {
        if (game.getState() == GameState.END_SCREEN && playerRef != null) {
            handleEndScreenSkipPress(playerRef);
            return;
        }
        if (playerRef == null) {
            return;
        }
        String playerId = playerRef.getUuid().toString();
        boolean isFarmer = playerId.equals(game.getFarmerId());
        boolean inMatch = isFarmer || game.getAnimalIds().contains(playerId);
        // Lobby animal picker fallback: F while looking at a
        // selector body picks that animal, even if the
        // entity Use event never fires for NPC bodies.
        // Silent when not aiming at one (vanilla F untouched).
        if (!explicitCommand && game.getState() == GameState.LOBBY
                && !ownedElsewhere.test(playerId) && trySelectorAim(playerRef)) {
            return;
        }
        if (!shouldHandlePress(game.getState(), inMatch, isFarmer,
                game.getPenManager().isPenned(playerId),
                game.getPenManager().isCarried(playerId),
                game.getTaskManager().isWorking(playerId), explicitCommand)) {
            // Not a Haywire press — probably a door. Stay silent.
            return;
        }
        if (!explicitCommand && inputActionPressesLogged < 5) {
            // Diagnostic, capped at 5 HANDLED presses (door
            // presses never reach here — see shouldHandlePress).
            inputActionPressesLogged++;
            log.accept("Haywire: input action 'Haywire_Press' seen #" + inputActionPressesLogged
                    + " from " + playerRef.getUsername()
                    + " (if this never appears, the F-key action is not firing on this server).");
        }
        if (game.getPenManager().isCarried(playerId)) {
            game.strugglePress(playerId);
            return;
        }
        // Exactly-once: drop the twin of a press that just
        // arrived via the other F path (see TASK_PRESS_DEDUPE_MS).
        long now = System.currentTimeMillis();
        if (!explicitCommand
                && !shouldAcceptTaskPress(lastTaskPressMillis.get(playerId), now)) {
            return;
        }
        lastTaskPressMillis.put(playerId, now);
        TaskManager.PressResult result = game.pressTask(playerId);
        // Show the result in chat and on the HUD (see
        // showPressResult, below).
        showPressResult(playerRef, result);
    }

    // The Haywire_Press input action fired: the player pressed F
    // (or their rebound key). Registered with
    // registerInputAction(...) in HaywirePlugin — see the honesty
    // note at the top of this file for why this replaced the dead
    // PlayerInteractEvent. The first few presses are LOGGED as a
    // diagnostic, so the live test can prove the action fires at
    // all. The press itself goes through pressForPlayer(), the
    // same path /haywirepress uses, except gated: F is also the
    // vanilla interact key, so a press that is not aimed at a
    // task/struggle is ignored silently (see shouldHandlePress).
    // The event has no cancel API, so Haywire cannot block a
    // door opening — it could only spam chat about it, which
    // is exactly the bug Alayna reported on 2026-12-11.
    public void onHaywirePress(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) {
            return;
        }
        pressForPlayer(event.getPlayerRefComponent(), false);
    }

    // The Haywire_Pickup input action fired: the farmer
    // pressed Q. Same look-at grab as left-click (below).
    public void onHaywirePickup(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) {
            return;
        }
        pickupLookedAt(event.getPlayerRefComponent());
    }

    // Animal ability keys Q/E/R (Haywire_Ability1/2/3).
    // Chicken kit only for now; free chickens only inside.
    public void onAbility1(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        chickenAbilities.ability1(event.getPlayerRefComponent().getUuid().toString());
    }
    public void onAbility2(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        chickenAbilities.ability2(event.getPlayerRefComponent().getUuid().toString());
    }
    public void onAbility3(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        chickenAbilities.ability3(event.getPlayerRefComponent().getUuid().toString());
    }
    // Space (Haywire_Jump): chicken double jump + flutter hold.
    public void onHaywireJumpStarted(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        chickenAbilities.jumpPressed(event.getPlayerRefComponent().getUuid().toString());
    }
    public void onHaywireJumpReleased(PlayerInputActionEvent event) {
        if (event == null || event.getPlayerRefComponent() == null) return;
        chickenAbilities.jumpReleased(event.getPlayerRefComponent().getUuid().toString());
    }

    // Left mouse click (Haywire_Grab interaction): grab the
    // chicken the farmer is LOOKING at. See
    // HaywireClickInteraction.
    public void clickGrab(UUID playerId) {
        PlayerRef farmerRef = playerId == null ? null : playerRefOf(playerId.toString());
        if (farmerRef != null) {
            pickupLookedAt(farmerRef);
        }
    }

    // Right mouse click (Haywire_Drop interaction), resolved
    // by context: carrying -> set the animal down; not
    // carrying but aiming at a task sign -> mess that station
    // up; otherwise silent (ordinary right-click). The sign's
    // own Secondary interaction may not fire for the farmer
    // because their entity Secondary override takes the click,
    // so the aim cache decides here.
    public void clickDrop(UUID playerId) {
        PlayerRef farmerRef = playerId == null ? null : playerRefOf(playerId.toString());
        if (farmerRef == null) {
            return;
        }
        String farmerId = farmerRef.getUuid().toString();
        if (game.getState() != GameState.PLAYING || !farmerId.equals(game.getFarmerId())) {
            return;
        }
        if (game.getPenManager().isCarrying()) {
            game.dropCarried(farmerId);
            return;
        }
        Integer station = aimingStation.get(farmerId);
        if (station != null) {
            showRegressResult(farmerRef, game.regressTask(farmerId, station));
        }
    }

    // Grab the free animal the farmer is LOOKING DIRECTLY at
    // (Alayna, 2026-12-11: "Farmer should have to look
    // directly at the chicken to be able to grab it" — no
    // nearest-in-radius grab any more). Server look ray vs
    // the chicken-model-sized box (AimMath), within
    // FarmerGrabRange. Shared by left-click and Q, same rule.
    // Alayna, 2026-12-11: the old 1.2-cube box grabbed when
    // missing by half a chicken width — too generous.
    private void pickupLookedAt(PlayerRef farmerRef) {
        String farmerId = farmerRef.getUuid().toString();
        if (game.getState() != GameState.PLAYING || !farmerId.equals(game.getFarmerId())) {
            return;
        }
        if (game.getPenManager().isCarrying()) {
            sendChat(farmerRef, "Haywire: you are already carrying someone — put them down (right-click / G) "
                    + "or pen them first.");
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        World world = universe.getWorld(farmerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        // Prompt and grab MUST agree (live bug 2026-12-11:
        // "Left-click to grab" prompt showed, Q and left-click
        // intermittently failed at 0-3 blocks, still or
        // walking). They used different position sources:
        // prompt = live entity TransformComponent +
        // HeadRotation.getDirection() on the world thread;
        // grab = PlayerRef.getTransform() copy +
        // pitch/yaw maths, off-thread. Now grab runs on the
        // world thread with the prompt's exact sources, and
        // the aim poll's cached animal (the one the prompt is
        // showing for) wins when it is still free and in
        // range — if the prompt shows, the grab works.
        safeExecute(world, () -> {
            try {
                pickupLookedAtOnWorld(farmerRef, farmerId);
            } catch (RuntimeException error) {
                log.accept("Haywire: grab check failed: " + error);
            }
        });
    }

    private void pickupLookedAtOnWorld(PlayerRef farmerRef, String farmerId) {
        if (game.getState() != GameState.PLAYING || !farmerId.equals(game.getFarmerId())
                || game.getPenManager().isCarrying()) {
            return;
        }
        Ref<EntityStore> ref = farmerRef.getReference();
        Store<EntityStore> store = ref != null && ref.isValid() ? ref.getStore() : null;
        TransformComponent transform = store == null ? null
                : store.getComponent(ref, TransformComponent.getComponentType());
        HeadRotation head = store == null ? null
                : store.getComponent(ref, HeadRotation.getComponentType());
        org.joml.Vector3d refPosition = farmerRef.getTransform().getPosition();
        org.joml.Vector3d feet = transform == null ? refPosition : transform.getPosition();
        org.joml.Vector3d look;
        if (head != null) {
            look = head.getDirection();
        } else {
            double[] fallback = AimMath.lookDirection(
                    farmerRef.getHeadRotation().pitch(), farmerRef.getHeadRotation().yaw());
            look = new org.joml.Vector3d(fallback[0], fallback[1], fallback[2]);
        }
        String cached = aimingAnimal.get(farmerId);
        String lookedAtId = null;
        double bestHit = Double.MAX_VALUE;
        String nearestId = null;
        double nearestDistance = Double.MAX_VALUE;
        for (String animalId : game.getAnimalIds()) {
            if (game.getPenManager().stateOf(animalId) != PenManager.AnimalState.FREE) {
                continue;
            }
            org.joml.Vector3d animalPosition = game.isDummy(animalId)
                    ? dummySpawner.bodyPosition(animalId) : playerPosition(animalId);
            if (animalPosition == null) {
                continue;
            }
            double dx = animalPosition.x() - feet.x();
            double dz = animalPosition.z() - feet.z();
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearestId = animalId;
            }
            AnimalConfig grabBox = game.animalConfig(game.animalTypeOf(animalId).id());
            double hit = AimMath.rayBoxHit(
                    feet.x(), feet.y() + 1.62, feet.z(),
                    look.x(), look.y(), look.z(),
                    animalPosition.x(), animalPosition.y() + grabBox.grabCentreHeight,
                    animalPosition.z(),
                    grabBox.grabHalfWidth, grabBox.grabHalfHeight,
                    grabBox.grabHalfWidth, config.farmerGrabRange);
            if (hit >= 0 && hit < bestHit) {
                bestHit = hit;
                lookedAtId = animalId;
            }
            // Cached prompt target: same box/range the prompt
            // used, still free — trust it only if the farmer
            // is still looking almost straight at it (head
            // moved a fraction between poll and click). The
            // old facing > 0.3 (~72 degrees off-axis) made the
            // grab far more generous than the prompt box.
            double facing = distance < 0.01 ? 1.0
                    : (look.x() * dx + look.z() * dz) / distance;
            if (animalId.equals(cached) && distance <= config.farmerGrabRange
                    && facing > 0.92) {
                lookedAtId = animalId;
                bestHit = Math.min(bestHit, distance);
            }
        }
        if (grabAttemptsLogged < 20) {
            grabAttemptsLogged++;
            log.accept("Haywire grab diagnostic #" + grabAttemptsLogged
                    + ": cached=" + cached + ", lookedAt=" + lookedAtId
                    + ", nearest=" + nearestId + " at "
                    + String.format("%.2f", nearestDistance) + " blocks"
                    + ", farmer entity (" + String.format("%.2f, %.2f, %.2f", feet.x(), feet.y(), feet.z()) + ")"
                    + ", PlayerRef (" + String.format("%.2f, %.2f, %.2f", refPosition.x(), refPosition.y(), refPosition.z()) + ")"
                    + ", look (" + String.format("%.2f, %.2f, %.2f", look.x(), look.y(), look.z()) + ").");
        }
        if (lookedAtId == null) {
            sendChat(farmerRef, "Haywire: look directly at an animal to grab it (within "
                    + trimNumber(config.farmerGrabRange) + " blocks).");
            return;
        }
        if (!game.grabAnimal(farmerId, lookedAtId)) {
            sendChat(farmerRef, "Haywire: you could not grab that animal — look directly at it and try again.");
        }
    }

    private static String trimNumber(double value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }

    // The Haywire_Drop input action fired: the farmer pressed
    // G. Explicit drop key, so it chats when not carrying.
    public void onHaywireDrop(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) {
            return;
        }
        dropCarriedBy(event.getPlayerRefComponent());
    }

    private void dropCarriedBy(PlayerRef farmerRef) {
        String farmerId = farmerRef.getUuid().toString();
        if (game.getState() != GameState.PLAYING || !farmerId.equals(game.getFarmerId())) {
            return;
        }
        if (!game.dropCarried(farmerId)) {
            sendChat(farmerRef, "Haywire: you are not carrying anyone.");
        }
    }

    // The Haywire_Hold input action STARTED: the player pressed F
    // (or their rebound key) and is still holding it. Registered
    // with registerInputAction(...) in HaywirePlugin, on the same
    // pattern as the F-key press — but for the Completed event
    // too (see onHaywireHoldCompleted, below). This only MARKS
    // the player as holding: the rescue itself is counted by the
    // once-a-second poll (pollPens), which only counts a holder
    // who is a FREE animal standing in the coop's circle with
    // someone penned. Holding F anywhere else does nothing.
    // Note F does double duty in V1: the same press also fires
    // Haywire_Press (a task/struggle tap). That is fine — a tap
    // and a hold are different things, and the poll is what
    // turns a hold into a rescue.
    public void onHaywireHoldStarted(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) {
            return;
        }
        holdingRescue.add(event.getPlayerRefComponent().getUuid().toString());
    }

    // The Haywire_Hold input action COMPLETED: the player let go
    // of F. Unmarks them as holding — the rescue progress resets
    // to 0 the next poll (see PenManager.tickRescue), so letting
    // go halfway means starting the 5 seconds over.
    // Canceled fires when the action is interrupted instead of
    // released cleanly (see HaywirePlugin: it registers the same
    // handler for Canceled, so an interrupted hold is also a
    // let-go — a stuck "holding" entry would otherwise count a
    // rescue for a player who is not holding anything).
    public void onHaywireHoldCompleted(PlayerInputActionEvent event) {
        if (event == null || event.getPlayerRefComponent() == null) {
            return;
        }
        holdingRescue.remove(event.getPlayerRefComponent().getUuid().toString());
    }

    // Show a press result in chat and on the HUD. Both press
    // paths (the F key and /haywirepress) come through here via
    // pressForPlayer(), so a press feels the same either way.
    // Every press closes the skill-check window, so the on-screen
    // prompt is hidden for the presser on every outcome that
    // had a window (good hit, completed, meter full, miss).
    private void showPressResult(PlayerRef playerRef, TaskManager.PressResult result) {
        switch (result.outcome()) {
            case GOOD_HIT -> {
                sendChat(playerRef, "Haywire: good hit! \"" + result.stationName()
                        + "\" — " + result.hits() + "/" + result.hitsNeeded() + " hits.");
                hideHudPrompt(playerRef);
            }
            case COMPLETED -> {
                sendChat(playerRef, "Haywire: \"" + result.stationName() + "\" is finished! +"
                        + result.points() + " points. Damage meter: "
                        + result.completed() + "/" + result.needed() + ".");
                broadcastToMatch("Haywire: task complete — \"" + result.stationName() + "\"! "
                        + "Damage meter: " + result.completed() + "/" + result.needed() + ". "
                        + playerRef.getUsername() + " earned +" + result.points() + " points.");
                hideHudPrompt(playerRef);
                broadcastHudDamage(result.completed(), result.needed());
                stationMarkers.remove(result.stationIndex());
                chickenAbilities.grantSpinCharge(playerRef.getUuid().toString());
            }
            case METER_FULL -> {
                sendChat(playerRef, "Haywire: \"" + result.stationName() + "\" is finished! +"
                        + result.points() + " points. Damage meter: "
                        + result.completed() + "/" + result.needed() + " — FULL!");
                broadcastToMatch("Haywire: task complete — \"" + result.stationName() + "\"! "
                        + "Damage meter: " + result.completed() + "/" + result.needed() + ". "
                        + playerRef.getUsername() + " earned +" + result.points() + " points.");
                broadcastToMatch("Haywire: the damage meter is FULL ("
                        + result.completed() + "/" + result.needed() + ") — the gates are ready!");
                hideHudPrompt(playerRef);
                broadcastHudDamage(result.completed(), result.needed());
                broadcastEventTitle("Damage meter FULL!",
                        "The gates are ready!");
                stationMarkers.remove(result.stationIndex());
                chickenAbilities.grantSpinCharge(playerRef.getUuid().toString());
            }
            case MISS -> {
                sendChat(playerRef, "Haywire: miss! You lost a little progress on \""
                        + result.stationName() + "\" (" + result.hits() + "/" + result.hitsNeeded()
                        + " hits) — and the farmer heard that!");
                log.accept("Haywire: " + playerRef.getUsername() + " missed a skill-check at \""
                        + result.stationName() + "\" — noise alerted the farmer.");
                sendToFarmer("Haywire: you hear a loud clatter from \"" + result.stationName()
                        + "\" — an animal missed a task there!");
                hideHudPrompt(playerRef);
            }
            case TOO_SOON -> {
                // Ignored, no penalty, no chat (see pressForPlayer).
            }
            case NOT_AT_STATION -> sendChat(playerRef, "Haywire: right-click a task sign to start "
                    + "working it first — then press F when PRESS NOW! shows.");
            case STATION_INACTIVE -> sendChat(playerRef, "Haywire: \"" + result.stationName()
                    + "\" is not active in this match — try another station.");
            case STATION_COMPLETED -> sendChat(playerRef, "Haywire: \"" + result.stationName()
                    + "\" is already finished — pick another station.");
            case NOT_PLAYING -> sendChat(playerRef, "Haywire: tasks are locked right now — "
                    + "they only work once the farmer is released.");
            case FARMER -> sendChat(playerRef, "Haywire: only animals do tasks — you are the farmer.");
            case PENNED -> sendChat(playerRef, "Haywire: you are penned in the coop — "
                    + "wait for a teammate to rescue you (they hold F at the coop for 5 seconds)!");
            case DUMMY, NOT_IN_MATCH -> {
                // Nothing to show (see pressForPlayer).
            }
        }
    }

    // Send one chat line to every REAL player in this match — the
    // farmer and all the animals, both teams. Dummies are skipped:
    // there is no real player behind a dummy id. A player who
    // cannot be messaged (logged out mid-match) is skipped quietly,
    // so one missing player never blocks the message for the rest.
    private void broadcastToMatch(String text) {
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        Set<String> players = new LinkedHashSet<>();
        if (game.getFarmerId() != null) {
            players.add(game.getFarmerId());
        }
        players.addAll(game.getAnimalIds());
        for (String playerId : players) {
            if (game.isDummy(playerId)) {
                continue;
            }
            try {
                PlayerRef playerRef = universe.getPlayer(UUID.fromString(playerId));
                if (playerRef != null) {
                    sendChat(playerRef, text);
                }
            } catch (IllegalArgumentException notAUuid) {
                // A dummy id or a bad id: skip it.
            }
        }
    }

    // The real players in this match (farmer + animals), as
    // PlayerRefs, for the HUD and title broadcasts. Dummies are
    // skipped: there is no real player behind a dummy id to show
    // anything to. A player who logged out mid-match is skipped
    // too (universe.getPlayer returns null for them).
    List<PlayerRef> matchPlayerRefs() {
        List<PlayerRef> refs = new ArrayList<>();
        Universe universe = Universe.get();
        if (universe == null) {
            return refs;
        }
        Set<String> players = new LinkedHashSet<>();
        if (game.getFarmerId() != null) {
            players.add(game.getFarmerId());
        }
        players.addAll(game.getAnimalIds());
        for (String playerId : players) {
            if (game.isDummy(playerId)) {
                continue;
            }
            try {
                PlayerRef playerRef = universe.getPlayer(UUID.fromString(playerId));
                if (playerRef != null) {
                    refs.add(playerRef);
                }
            } catch (IllegalArgumentException notAUuid) {
                // A dummy id or a bad id: skip it.
            }
        }
        return refs;
    }

    // Show the on-screen HUD to one real player (see HaywireHud).
    // The add runs on the player's world thread, inside
    // safeExecute(world, ) — the same rule as teleports: entity work
    // (here, the Player component's HudManager) never happens on
    // the tick thread or a command thread. A failure must never
    // break the match: it is caught and logged, and the chat
    // messages still carry the same information.
    private void showHud(PlayerRef playerRef) {
        if (playerRef == null) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        String playerId = playerRef.getUuid().toString();
        long queuedAt = System.currentTimeMillis();
        Long pendingSince = hudAddPending.get(playerId);
        if (pendingSince != null && queuedAt - pendingSince < 5000) {
            // An add is already queued; it applies the latest
            // desired countdown when it lands.
            return;
        }
        hudAddPending.put(playerId, queuedAt);
        safeExecute(world, () -> {
            HaywireHud hud = null;
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                Store<EntityStore> store = ref.getStore();
                Player player = store.getComponent(ref, Player.getComponentType());
                if (player == null) {
                    log.accept("Haywire: could not show the HUD to " + playerRef.getUsername()
                            + " — no Player component.");
                    return;
                }
                hud = new HaywireHud(playerRef);
                huds.put(playerId, hud);
                player.getHudManager().addCustomHud(playerRef, hud);
                // A countdown decided before this add landed
                // (scramble's first second, lobby display,
                // reconnect mid-scramble) shows immediately.
                String desired = countdownDesired.get(playerId);
                if (desired != null) {
                    int at = desired.lastIndexOf('|');
                    hud.showCountdown(desired.substring(0, at),
                            Integer.parseInt(desired.substring(at + 1)));
                }
            } catch (RuntimeException error) {
                // Never leave a half-added HUD in the map: a
                // later countdown update would write to a HUD
                // the client does not have.
                if (hud != null) {
                    huds.remove(playerId, hud);
                }
                log.accept("Haywire: could not show the HUD to " + playerRef.getUsername() + ": " + error);
            } finally {
                hudAddPending.remove(playerId, queuedAt);
            }
        });
    }

    // Take the on-screen HUD away from one player (match end).
    // The map entry is forgotten first, so a second call for the
    // same player is a no-op; the removal itself runs on the
    // player's world thread, like the add.
    private void hideHud(String playerId) {
        if (playerId == null) {
            return;
        }
        countdownDesired.remove(playerId);
        HaywireHud removedHud = huds.remove(playerId);
        boolean hadHud = removedHud != null;
        if (!hadHud && !hudAddPending.containsKey(playerId)) {
            return;
        }
        // Even with no HUD object yet, a queued add may land
        // after this call (stepped off the pad in the same
        // second the number appeared): queue the removal too,
        // so it runs after the add on the same world thread.
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        try {
            PlayerRef playerRef = universe.getPlayer(UUID.fromString(playerId));
            if (playerRef == null) {
                return;
            }
            World world = universe.getWorld(playerRef.getWorldUuid());
            if (world == null) {
                return;
            }
            safeExecute(world, () -> {
                try {
                    Ref<EntityStore> ref = playerRef.getReference();
                    Store<EntityStore> store = ref.getStore();
                    Player player = store.getComponent(ref, Player.getComponentType());
                    if (removedHud != null) {
                        // Restore Inventory/Map hints the ability
                        // overlay hid, before removing the HUD.
                        removedHud.restoreInputBindings();
                    }
                    if (player != null) {
                        player.getHudManager().removeCustomHud(playerRef, HaywireHud.KEY);
                    }
                } catch (RuntimeException error) {
                    log.accept("Haywire: could not remove the HUD from " + playerRef.getUsername() + ": " + error);
                }
            });
        } catch (IllegalArgumentException notAUuid) {
            // Not a UUID (a dummy id): nothing to remove.
        }
    }

    // Run one small HUD update for a player, on their world
    // thread. The HUD object lives in the huds map; if there is
    // no HUD for this player (not in a match, or the add failed),
    // the update is skipped silently — the chat message that
    // always goes with it still carries the information.
    void withHud(PlayerRef playerRef, java.util.function.Consumer<HaywireHud> work) {
        if (playerRef == null) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                HaywireHud hud = huds.get(playerRef.getUuid().toString());
                if (hud != null) {
                    work.accept(hud);
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: HUD update failed for " + playerRef.getUsername() + ": " + error);
            }
        });
    }

    // Hide one player's skill-check prompt (see HaywireHud).
    // Called when their window closes (pressed or not) or they
    // walk away from the station.
    private void hideHudPrompt(PlayerRef playerRef) {
        withHud(playerRef, HaywireHud::hidePressPrompt);
    }

    // Aim prompts live in pollAim/updateAimFor above and use
    // their own HUD group; proximity prompts were removed
    // 2026-12-11 (Alayna: prompts only when pointing at the
    // thing). PRESS NOW has its own group too, so no prompt
    // poll can hide it — that shared group was why PRESS NOW
    // vanished from screen.

    // Update the damage-meter number on every real player's HUD.
    // Both teams see the same number, like the chat broadcast.
    private void broadcastHudDamage(int completed, int needed) {
        for (PlayerRef playerRef : matchPlayerRefs()) {
            withHud(playerRef, hud -> hud.showDamage(completed, needed));
        }
    }

    // Show a big centre-screen title to every real player in the
    // match. Used sparingly — role titles at match start and the
    // meter filling — because titles queue on the client and must
    // never be used for the fast skill-check prompt (that is the
    // HUD's job). This is a direct packet send through
    // EventTitleUtil, the same path the built-in /eventtitle
    // command uses, so it is called directly (not inside
    // world.execute). The icon is "" (no icon).
    private void broadcastEventTitle(String title, String subtitle) {
        for (PlayerRef playerRef : matchPlayerRefs()) {
            try {
                EventTitleUtil.showEventTitleToPlayer(playerRef,
                        Message.raw(title), Message.raw(subtitle),
                        EventTitleStyle.Major, "", 3.0f, 0.5f, 0.5f);
            } catch (RuntimeException error) {
                log.accept("Haywire: could not show the title to " + playerRef.getUsername() + ": " + error);
            }
        }
    }

    // Send one chat line to the farmer of this match (if there is
    // one, and they are a real player online). Used for the miss
    // noise alert. A missing farmer is not an error — the log
    // line in the caller already recorded the miss.
    private void sendToFarmer(String text) {
        String farmerId = game.getFarmerId();
        if (farmerId == null || game.isDummy(farmerId)) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        try {
            PlayerRef farmer = universe.getPlayer(UUID.fromString(farmerId));
            if (farmer != null) {
                sendChat(farmer, text);
            }
        } catch (IllegalArgumentException notAUuid) {
            // Bad id: skip it.
        }
    }

    // A player's display name for chat messages ("Alayna" reads
    // better than a UUID). Falls back to the id itself when the
    // player cannot be found (logged out, or a dummy id).
    private String playerName(String playerId) {
        if (playerId == null || playerId.isBlank()) {
            return "someone";
        }
        Universe universe = Universe.get();
        if (universe != null) {
            try {
                PlayerRef playerRef = universe.getPlayer(UUID.fromString(playerId));
                if (playerRef != null) {
                    knownPlayerNames.put(playerId, playerRef.getUsername());
                    return playerRef.getUsername();
                }
            } catch (IllegalArgumentException notAUuid) {
                // Not a UUID (a dummy id): fall through to the id.
            }
        }
        return knownPlayerNames.getOrDefault(playerId, playerId);
    }

    // Which pad (if any) is the point (x, z) standing on? Animal is
    // checked first — the two pads should never overlap, but if a
    // map builder puts them on top of each other, animal wins and
    // the log will show the confusion, instead of flipping randomly.
    private RolePreference padAt(double x, double z) {
        double radius = config.lobbyPadRadius;
        if (PadZone.contains(x, z, config.lobbyAnimalPadX, config.lobbyAnimalPadZ, radius)) {
            return RolePreference.ANIMAL;
        }
        if (PadZone.contains(x, z, config.lobbyFarmerPadX, config.lobbyFarmerPadZ, radius)) {
            return RolePreference.FARMER;
        }
        return null;
    }

    // A player left the lobby world / logged out: if they were
    // queued from a pad, unqueue them and forget the pad. The
    // player gets the same "left the queue" chat message as
    // stepping off a pad — they are still online, just somewhere
    // else. (Logged-out players are handled by the sweep in
    // pollPads instead: they cannot read chat, so no message.)
    private void stepOffPad(PlayerRef playerRef, String playerId) {
        if (lastPad.remove(playerId) != null) {
            game.getLobby().leave(playerId);
            log.accept("Haywire: player " + playerRef.getUsername() + " left the lobby world and left the queue.");
            sendChat(playerRef, "Haywire: you left the lobby and left the queue.");
        }
    }

    // Send one chat line straight to a player. This is the direct
    // path (PlayerRef.sendMessage), the same one the role card uses:
    // command-context replies (context.sendMessage) were unreliable
    // in the live test on 2026-12-10 — replies vanished — so pad
    // messages never go through the context. A failure to send
    // must never break the tick: it is caught and logged, and the
    // queue change itself has already happened.
    void sendChat(PlayerRef playerRef, String text) {
        try {
            playerRef.sendMessage(HaywireChat.message(text));
        } catch (RuntimeException error) {
            log.accept("Haywire: could not send a chat message to " + playerRef.getUsername() + ": " + error);
        }
    }

    // The scramble started: roles are assigned. Teleport every REAL
    // player to their farm spawn, move dummy bodies to the farm,
    // show every real player their on-screen HUD and their big
    // role title, and forget who was on which pad (the lobby is over).
    @Override
    public void onScrambleStarted(String farmerId, List<String> animalIds, List<String> dummyIds) {
        lastPad.clear();
        clearAimState();
        vanillaHints.clear();
        huds.clear();
        countdownDesired.clear();
        hudAddPending.clear();
        inputActionPressesLogged = 0;
        holdingRescue.clear();
        lastTaskPressMillis.clear();
        warnedPenUnset = false;
        escapingDummies.clear();
        staleClicksChecked.clear();
        staleFreecamChecked.clear();
        // No ghost starts a round: exit any freecam left over
        // from a crashed/ended match before anyone teleports.
        // (Lobby stale cleanup is the other net, for a type
        // whose owner was offline at match end.)
        exitAllFreecam("new match starting");
        // Plus anyone online carrying the type untracked
        // (offline at the last match end, rejoined since):
        // the sweep queues on their current world ahead of
        // the farm teleport below, so the exit lands first.
        sweepStaleFreecamOnline();
        // The coop starts shut, whatever state the gate was
        // left in last match.
        for (PenGate gate : penGates.values()) gate.close(stationMarkerWorld(farmerId), config);
        exitGate.closeAll(stationMarkerWorld(farmerId), config);
        exitSetupOpen = false;
        // FINAL CAMERA SEQUENCE (live-proven 2026-12-14):
        // transfer in queued view -> morph -> UNLOCKED third
        // person -> settle -> lock. No lobby prime. A locked
        // view change activating snapshots targeting origin;
        // unlocked change then lock targets exactly at crosshair.
        // Farmer camera untouched during match.
        List<String> morphIds = List.copyOf(animalIds);
        String scrambleFarmerId = farmerId;
        MatchSession scrambleSession = game.getSession();
        long scrambleGen = scrambleSession == null ? -1 : scrambleSession.generation();
        log.accept("Haywire: scramble transition — teleport now, morph + unlocked third +500ms, lock +1000ms.");
        // Adventure + no map for the whole roster, operator
        // included, BEFORE teleport/morph/camera lock so the
        // gamemode switch never lands on a locked camera.
        applyMatchAdventure(scrambleFarmerId, "match start");
        for (String animalId : morphIds) {
            applyMatchAdventure(animalId, "match start");
        }
        teleportPlayer(scrambleFarmerId, true);
        for (String animalId : morphIds) {
            if (game.getAnimalIds().contains(animalId)) teleportPlayer(animalId, false);
        }
        java.util.concurrent.CompletableFuture.delayedExecutor(
                500, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
            if (sessionLive(scrambleGen)) {
                ensureMatchInvulnerable(scrambleFarmerId);
                for (String animalId : morphIds) {
                    if (game.getAnimalIds().contains(animalId)) {
                        ensureMatchInvulnerable(animalId);
                        morphAnimal(animalId);
                    }
                }
            }
        });
        java.util.concurrent.CompletableFuture.delayedExecutor(
                1000, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
            if (sessionLive(scrambleGen)) {
                for (String animalId : morphIds) {
                    if (game.getAnimalIds().contains(animalId)) {
                        PlayerRef ref = playerRefOf(animalId);
                        if (ref != null) forceThirdPersonCamera(ref, animalId);
                        applyAnimalVaulting(animalId);
                    }
                }
                // Farmer unchanged: vaulting explicitly ON, so a
                // player who was an animal last match can never
                // carry the disabled feature into the farmer role.
                ensureMatchInvulnerable(scrambleFarmerId);
                for (String animalId : morphIds) {
                    if (game.getAnimalIds().contains(animalId)) {
                        ensureMatchInvulnerable(animalId);
                    }
                }
                applyVaulting(scrambleFarmerId, true, "farmer");
                setFarmerClicks(scrambleFarmerId);
                for (String animalId : morphIds) setAnimalClicks(animalId);
            }
        });
        // Farmer speed: the farmer walks 15% faster than the
        // animals for the whole match (see applyFarmerSpeed).
        // Applied at scramble, removed at match end — the
        // farmer's speed is normal in the lobby.
        applyFarmerSpeed(farmerId);
        // Mouse clicks for the match are set with the morph,
        // ~1s after the teleport (see above) — never in the
        // teleport tick itself.
        scheduleDummySpawn(farmerId, animalIds, dummyIds);
        // Hover prompts at the active stations, so animals can
        // find them during the scramble (pressing F there gets
        // the "tasks are locked" hint until the farmer releases).
        stationMarkers.spawnAll(stationMarkerWorld(farmerId),
                game.getTaskManager().stations());
        Universe universe = Universe.get();
        if (universe != null) {
            for (String animalId : animalIds) {
                showHudAndRoleTitle(universe, animalId, false);
            }
            showHudAndRoleTitle(universe, farmerId, true);
        }
    }

    // Dummy bodies spawn AFTER a real player is actually in
    // the farm copy, plus a short settle — never in the same
    // breath as the transfer. Live bug 2026-12-15: dummies
    // spawned before the farmer arrived were unloaded with
    // their section and re-added in Idle with new entity
    // refs: chickens stood still at spawn and the grab mount
    // failed on the stale cached ref. Player-in-copy means
    // the spawn chunks/sections are loading and ticking.
    // Polls every 500 ms, gives up waiting after ~10 s (and
    // spawns anyway, loudly) so a transfer failure cannot
    // leave a match dummy-less forever. Generation/state
    // guarded: a stale schedule never spawns into a new match.
    private void scheduleDummySpawn(String farmerId, List<String> animalIds, List<String> dummyIds) {
        if (dummyIds == null || dummyIds.isEmpty()) return;
        MatchSession session = game.getSession();
        long gen = session == null ? -1 : session.generation();
        pendingDummySpawnGeneration = gen;
        List<String> animalsCopy = List.copyOf(animalIds);
        List<String> dummiesCopy = List.copyOf(dummyIds);
        log.accept("Haywire: dummy bodies will spawn once a real player is in the farm copy.");
        dummySpawnAttempt(farmerId, animalsCopy, dummiesCopy, gen, 0, false);
    }

    private void dummySpawnAttempt(String farmerId, List<String> animalIds, List<String> dummyIds,
                                   long gen, int attempt, boolean sawPlayerInCopy) {
        java.util.concurrent.CompletableFuture.delayedExecutor(
                500, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
            if (pendingDummySpawnGeneration != gen) return;
            GameState state = game.getState();
            MatchSession session = game.getSession();
            World copy = farmWorld();
            if (copy == null || session == null || session.generation() != gen
                    || (state != GameState.SCRAMBLE && state != GameState.PLAYING)
                    || !worldAlive(copy)) {
                pendingDummySpawnGeneration = -1;
                log.accept("Haywire: delayed dummy spawn dropped (match moved on or farm copy died).");
                return;
            }
            boolean playerInCopy = sawPlayerInCopy || realPlayerInCopy(farmerId, animalIds, copy);
            // Saw the player last poll -> one settle poll has
            // passed -> spawn now. ~10 s with nobody in copy:
            // spawn anyway so testing can proceed, loudly.
            if ((sawPlayerInCopy && playerInCopy) || attempt >= 20) {
                pendingDummySpawnGeneration = -1;
                if (attempt >= 20 && !playerInCopy) {
                    log.accept("Haywire: no real player seen in farm copy after ~10s — "
                            + "spawning dummy bodies anyway; they may stand still.");
                } else {
                    log.accept("Haywire: real player in farm copy — spawning dummy bodies now.");
                }
                dummySpawner.spawnBodiesInInstance(copy, farmerId, animalIds, dummyIds, game.animalTypes());
                return;
            }
            dummySpawnAttempt(farmerId, animalIds, dummyIds, gen, attempt + 1, playerInCopy);
        });
    }

    private boolean realPlayerInCopy(String farmerId, List<String> animalIds, World copy) {
        Universe universe = Universe.get();
        if (universe == null) return false;
        List<String> roster = new ArrayList<>();
        if (farmerId != null) roster.add(farmerId);
        roster.addAll(animalIds);
        for (String playerId : roster) {
            if (game.isDummy(playerId)) continue;
            PlayerRef ref = playerRefOf(playerId);
            if (ref == null) continue;
            World playerWorld = universe.getWorld(ref.getWorldUuid());
            if (playerWorld != null && playerWorld.getName().equals(copy.getName())) {
                return true;
            }
        }
        return false;
    }

    // Which world the station markers live in: the legacy farm
    // world, resolved fail-closed (Slice 1). No farmer-world
    // fallback — markers in the wrong world are worse than
    // none, and the log already said why.
    private World stationMarkerWorld(String farmerId) {
        return farmWorld();
    }

    // Show one real player their HUD and their role title at match
    // start. Dummies are skipped (no real player to show anything
    // to). The HUD is added on the player's world thread (see
    // showHud); the title is a direct packet send (see
    // broadcastEventTitle for why that is fine).
    private void showHudAndRoleTitle(Universe universe, String playerId, boolean isFarmer) {
        if (playerId == null || game.isDummy(playerId)) {
            return;
        }
        try {
            PlayerRef playerRef = universe.getPlayer(UUID.fromString(playerId));
            if (playerRef == null) {
                return;
            }
            showHud(playerRef);
            if (isFarmer) {
                EventTitleUtil.showEventTitleToPlayer(playerRef,
                        Message.raw("You are the Farmer"),
                        Message.raw("Catch every animal!"),
                        EventTitleStyle.Major, "", 3.0f, 0.5f, 0.5f);
            } else {
                EventTitleUtil.showEventTitleToPlayer(playerRef,
                        Message.raw("You are a " + game.animalTypeOf(playerId).displayName()),
                        Message.raw("Break things to escape!"),
                        EventTitleStyle.Major, "", 3.0f, 0.5f, 0.5f);
            }
        } catch (IllegalArgumentException notAUuid) {
            // Not a UUID: skip it.
        } catch (RuntimeException error) {
            log.accept("Haywire: could not show the HUD / role title to '" + playerId + "': " + error);
        }
    }

    // MORPH — turning animals into chickens for the round.
    // =======================================================
    // HOW IT WORKS (verified against the real 0.8.0 JAR, and
    // against the EntitysRealm reference plugin Alayna shared):
    // Hytale has its own morph mechanism — the one the vanilla
    // morph potions use. An ENTITY EFFECT asset can carry a
    // "ModelChange": while a player wears the effect, their model
    // is swapped for a fresh one built from the named model
    // asset, and when the effect comes off, their own model comes
    // back (the effect controller keeps the original model — see
    // EffectControllerComponent.originalModel in the JAR).
    // Haywire's effect is our own asset file, not a copy of
    // EntitysRealm's: Server/Entity/Effects/Haywire/
    // Haywire_Chicken.json, with ModelChange "Chicken". The id
    // "Haywire_Chicken" is the file's name, the same rule as the
    // Haywire_Press input action (Server/InputActions/
    // Haywire_Press.json -> "Haywire_Press").
    //   - Apply: EffectControllerComponent.addEffect(ref, effect,
    //     store) — the same call EntitysRealm's KillerKit uses to
    //     turn its killer into the killer's model for a trial.
    //   - Remove: effects.removeEffect(ref, index, store), where
    //     index is EntityEffect.getAssetMap().getIndex(id) — the
    //     same call KillerKit.strip uses. Taking it off puts the
    //     player's own model back; nothing has to be rebuilt from
    //     their skin by hand.
    //   - "Chicken" is a real vanilla model asset id (listed on
    //     hytalemodding.dev's Entities page, and Hylterium's model
    //     catalog lists Models/Livestock/Chicken.json). Asset
    //     names do NOT appear in the Server JAR itself — the
    //     assets live in a separate pack — so the live server is
    //     the final check that the chicken actually appears.
    // WHAT IT DOES NOT DO: no speed, stat or movement change —
    // the effect file carries no ApplicationEffects, so the
    // chicken is only a new LOOK. The chicken's own hitbox and
    // eye height DO come with the model (that is how ModelChange
    // works — EntitysRealm had to ship a custom player-sized
    // model for its killer because the mob's big hitbox stopped
    // the player mantling walls; a chicken's hitbox is SMALLER
    // than a player's, so it should not block movement the same
    // way, but the live server is the final check). First-person
    // view, hitbox and speed are all "check live" items — see
    // docs/TESTING.md.
    // WHEN: morph at scramble start (onScrambleStarted, animals
    // only — the farmer stays human), unmorph at match end
    // (onMatchEnded, before the return teleport) and on shutdown
    // (unmorphAllPlayers). A missing effect asset fails
    // gracefully: it logs ONCE and the match still works, with
    // the animals staying human — same rule as a bad dummy model
    // id in DummySpawner.
    // THREADING: effect work happens on the player's world thread
    // (world.execute), like teleports and the HUD — never on the
    // tick thread or a command thread.

    // The morph effect's asset id (the file name above).
    // Morph effect ids live on AnimalType (Haywire_Chicken,
    // Haywire_Pig, ...); chicken keeps its original asset.
    private static String morphEffectId(String playerId, HaywireGame game) {
        return game.animalTypeOf(playerId).morphEffectId();
    }

    // Escaped freecam (2026-12-16): the custom gamemode type
    // an escaped animal enters (Server/Entity/GameMode/
    // Haywire/Haywire_Escaped.json — flying + no-clip +
    // invulnerable + intangible, Spectator flag OFF so the
    // ghost stays visible to everyone) and the ghost effect
    // that type applies (Server/Entity/Effects/Haywire/
    // Haywire_EscapedGhost.json -> ModelVFX opacity 0.55).
    // Ids are file names, same rule as every Haywire asset.
    static final String ESCAPED_GAMEMODE_ID = "Haywire_Escaped";
    static final String ESCAPED_GHOST_EFFECT_ID = "Haywire_EscapedGhost";

    // The pen effects' asset ids (see Server/Entity/Effects/
    // Haywire/Haywire_Carry_Freeze.json, Haywire_Carry_Slow.json,
    // Haywire_Struggle_Slow.json, Haywire_Farmer_Speed.json):
    //   - CARRY_FREEZE: on a carried animal — they cannot move.
    //   - CARRY_SLOW: on the farmer while carrying — 0.75 speed.
    //   - STRUGGLE_SLOW: on the farmer while the carried animal
    //     has struggle progress — another 0.8 on top.
    //   - FARMER_SPEED: on the farmer for the whole match — 1.15.
    // The multipliers in the JSON files must be kept in step with
    // farmer.json BY HAND (see the honesty note at the top of
    // this file, and the comment in each effect file).
    private static final String CARRY_FREEZE_EFFECT_ID = "Haywire_Carry_Freeze";
    private static final String CARRY_SLOW_EFFECT_ID = "Haywire_Carry_Slow";
    private static final String STRUGGLE_SLOW_EFFECT_ID = "Haywire_Struggle_Slow";
    private static final String FARMER_SPEED_EFFECT_ID = "Haywire_Farmer_Speed";

    // HOLD POSE — Haywire's OWN item-animation set (see
    // Server/Item/Animations/Haywire_Carry.json and
    // Common/Characters/Animations/Haywire/Carry/). The
    // previous build played the vanilla "Block" set directly
    // and Alayna's live test (2026-12-11) showed no pose at
    // all: that set's idle/looping entry is the ordinary
    // held-item idle, not an arms-forward carry pose — the
    // arms-out look while holding cobblestone comes from
    // actually holding the item, not from that animation.
    // Alayna then found the real pose in the game files:
    // Common/Characters/Animations/Items/Dual_Handed/Block
    // (Idle.blockyanim + Idle_FPS.blockyanim) — "Block" IS
    // the set id items reference, so the direct play must
    // have missed on the entry name inside it. Haywire's
    // own set therefore points its looping "Carry" entry
    // straight at those vanilla Dual_Handed/Block clips and
    // plays that directly (see playHoldPose): the exact
    // hold-a-block pose, first and third person, and no
    // item is ever handed to the farmer, so nothing appears
    // in their inventory. (Haywire's own authored Hold
    // clips remain in the pack as a fallback.)
    static final String HOLD_POSE_ANIMATION_SET = "Haywire_Carry";
    static final String HOLD_POSE_ANIMATION_NAME = "Carry";

    // How many times the fast tick will put a dismounted
    // animal back in the farmer's hands during one carry
    // before giving up (see assertMount). A real player
    // pressing the dismount key costs one re-assert each, so
    // 30 is generous; an engine that keeps ejecting the
    // mount hits the cap in about a second and a half and
    // then stops — no log spam, no client churn.
    public static final int MAX_MOUNT_REASSERTS = 30;


    // Turn one animal player into a chicken for the round. Only
    // called for animals (onScrambleStarted) — the farmer is
    // never passed here — but the rule is checked anyway, so a
    // future caller cannot morph a farmer or a dummy by mistake.
    private void morphAnimal(String playerId) {
        if (!MorphTracker.shouldMorph(playerId, false, game.isDummy(playerId))) {
            return;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(playerId);
        } catch (IllegalArgumentException notAUuid) {
            log.accept("Haywire: cannot morph '" + playerId + "' — that is not a player UUID.");
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        PlayerRef playerRef = universe.getPlayer(uuid);
        if (playerRef == null) {
            log.accept("Haywire: player " + playerId + " is not online — skipped their morph.");
            return;
        }
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            log.accept("Haywire: player " + playerId + " has no world — skipped their morph.");
            return;
        }
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                if (store == null) {
                    return;
                }
                EffectControllerComponent effects = store.getComponent(ref,
                        EffectControllerComponent.getComponentType());
                if (effects == null) {
                    log.accept("Haywire: could not morph " + playerRef.getUsername()
                            + " — no effect controller on their entity.");
                    applyLobbyReturnCamera(playerRef, playerId);
                    return;
                }
                AnimalType morphType = game.animalTypeOf(playerId);
                String morphEffect = morphType.morphEffectId();
                EntityEffect effect = EntityEffect.getAssetMap().getAsset(morphEffect);
                if (effect == null) {
                    if (warnedMissingEffects.add(morphEffect)) {
                        log.accept("Haywire: the morph effect '" + morphEffect + "' is missing — "
                                + morphType.displayName().toLowerCase() + "s "
                                + "will stay human this match. Check Server/Entity/Effects/Haywire/"
                                + morphEffect + ".json in the plugin jar.");
                    }
                    applyLobbyReturnCamera(playerRef, playerId);
                    return;
                }
                if (effects.hasEffect(effect)) {
                    // Already wearing the morph effect — but do NOT
                    // trust that to mean "already a chicken". A
                    // stale effect from an earlier match can be
                    // active while the visible model is still
                    // human: Hytale's setModelChange does nothing
                    // when it already has an original model saved,
                    // so re-applying the effect on top never fixes
                    // the model. The only way back is to strip the
                    // old effect first (removeEffect restores the
                    // saved model), then fall through to the normal
                    // addEffect call below, which swaps the model
                    // for real and logs "is now a chicken."
                    int index = EntityEffect.getAssetMap().getIndex(morphEffect);
                    if (index != Integer.MIN_VALUE) {
                        effects.removeEffect(ref, index, store);
                    }
                    log.accept("Haywire: " + playerRef.getUsername()
                            + " was already wearing the morph effect — re-applying it.");
                }
                if (effects.addEffect(ref, effect, store)) {
                    morphTracker.markMorphed(playerId);
                    applyAnimalVaulting(playerId);
                    log.accept("Haywire: " + playerRef.getUsername() + " is now a " + morphType.displayName().toLowerCase() + ".");
                    // Unlocked third after morph; caller locks
                    // after settle (final camera sequence).
                    primeThirdPersonCamera(playerRef, playerId);
                } else {
                    log.accept("Haywire: could not morph " + playerRef.getUsername()
                            + " — the effect would not apply. They stay human; the match still works.");
                    applyLobbyReturnCamera(playerRef, playerId);
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: could not morph " + playerRef.getUsername() + ": " + error);
            }
        });
    }

    // Turn one player back into their normal human self: take the
    // morph effect off, which puts their own model back. Safe to
    // call on anyone — a player who was never morphed is left
    // alone (the hasEffect check), and a player who is offline
    // is simply dropped from the morph list (their entity is
    // gone, so there is nothing left to strip, and their model is
    // rebuilt from their skin when they rejoin anyway).
    private void unmorphPlayer(String playerId) {
        if (playerId == null) {
            return;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(playerId);
        } catch (IllegalArgumentException notAUuid) {
            morphTracker.markUnmorphed(playerId);
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        PlayerRef playerRef = universe.getPlayer(uuid);
        if (playerRef == null) {
            // Offline: nothing to strip. Drop the stale entries so
            // the trackers never claim they are still a chicken or
            // still locked in third person. There is no packet to
            // send while they are offline — on rejoin, their model
            // is rebuilt from their skin and their camera starts
            // in its default view anyway.
            morphTracker.markUnmorphed(playerId);
            cameraTracker.markUnlocked(playerId);
            return;
        }
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            log.accept("Haywire: player " + playerId + " has no world — their morph was not stripped yet.");
            return;
        }
        safeExecute(world, () -> {
            // Strip the morph effect. This block has its own
            // try/catch and never returns early past the camera
            // reset below: even if the effect will not come off,
            // or was never there, the player must still get their
            // normal camera back (see applyLobbyReturnCamera).
            // A missing effect controller or a never-loaded
            // effect just means there is nothing to strip.
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                Store<EntityStore> store = ref != null && ref.isValid() ? ref.getStore() : null;
                EffectControllerComponent effects = store != null
                        ? store.getComponent(ref, EffectControllerComponent.getComponentType())
                        : null;
                if (effects != null) {
                    // Strip whichever animal morph is on (all
                    // five checked; hasEffect guards each).
                    for (AnimalType type : AnimalType.ALL) {
                        int index = EntityEffect.getAssetMap().getIndex(type.morphEffectId());
                        if (index != Integer.MIN_VALUE && effects.hasEffect(index)) {
                            effects.removeEffect(ref, index, store);
                            log.accept("Haywire: " + playerRef.getUsername() + " is human again.");
                        }
                    }
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: could not unmorph " + playerRef.getUsername() + ": " + error);
            }
            // The camera reset runs even if the effect strip above
            // failed or found nothing to strip: a player whose
            // morph is gone must still get their normal view back,
            // and a player whose morph would not come off must not
            // ALSO be stuck in third person. It is a no-op for a
            // player whose camera was never locked.
            // Camera hand-back happens after lobby return
            // teleport (applyLobbyReturnCamera), for everyone.
            morphTracker.markUnmorphed(playerId);
        });
    }

    // Strip every morph that is still on. Called on shutdown
    // (HaywirePlugin), so a server stop or plugin reload mid-match
    // can never leave a player as a chicken in the lobby.
    public void unmorphAllPlayers() {
        for (String playerId : morphTracker.morphedSnapshot()) {
            unmorphPlayer(playerId);
        }
    }

    // VAULTING (mantling) — off for animals in play.
    // ==============================================
    // Vaulting is Hytale's Mantling client feature: the
    // builtin MantlingPlugin registers ClientFeature.Mantling
    // on every world, and World.broadcastFeatures sends an
    // UpdateFeatures packet to everyone in that world
    // (verified in the 0.8.3 JAR). The packet itself is
    // per-player, so Haywire sends its own UpdateFeatures
    // with only the Mantling entry: off for an animal whose
    // config has VaultingEnabled false (the default for all
    // five, Alayna 2026-12-26), on for the farmer and on
    // again when a player is back in the lobby. Sending only
    // the Mantling entry leaves the other client features
    // (SprintForce, CrouchSlide, SafetyRoll, SplitVelocity)
    // exactly as the world set them. A world feature
    // broadcast (join/transfer) can overwrite the per-player
    // value, so this is sent at morph time AND again at the
    // +1000ms camera-lock step / reconnect settle, after the
    // transfer has landed. Dummy NPCs never mantle (client
    // feature, real players only) and are skipped.
    // Pure decision for the harness: vaulting is on only
    // when the animal's config explicitly enables it.
    public static boolean vaultingForAnimal(AnimalConfig config) {
        return config != null && config.vaultingEnabled;
    }

    private void applyAnimalVaulting(String playerId) {
        if (playerId == null || game.isDummy(playerId)) return;
        AnimalType type = game.animalTypeOf(playerId);
        boolean enabled = vaultingForAnimal(game.animalConfig(type.id()));
        applyVaulting(playerId, enabled, type.displayName().toLowerCase());
    }

    private void applyVaulting(String playerId, boolean enabled, String who) {
        if (playerId == null || game.isDummy(playerId)) return;
        PlayerRef ref = playerRefOf(playerId);
        if (ref == null) return;
        try {
            ref.getPacketHandler().writeNoCache(new UpdateFeatures(
                    Map.of(ClientFeature.Mantling, enabled)));
            log.accept("Haywire: vaulting " + (enabled ? "enabled" : "disabled")
                    + " for " + ref.getUsername() + " (" + who + ").");
        } catch (RuntimeException error) {
            log.accept("Haywire: could not set vaulting for "
                    + ref.getUsername() + ": " + error);
        }
    }

    // ADVENTURE + NO MAP (Alayna, 2026-12-28): match play
    // is Adventure for everyone, operator included, with
    // block edits refused by BlockEditPolicy and the world
    // map disabled. Operators build (and keep the map) in
    // the lobby and the template editor; non-operators are
    // Adventure with no map there too.
    //
    // Player.setGameMode is the engine's own switch (0.8.3
    // JAR): it fires ChangeGameModeEvent, sends SetGameMode,
    // resets fly, and removes Invulnerable/RespondToHit for
    // Adventure. Nobody takes damage in Haywire (the grab
    // system cancels match hits; there is no death design),
    // so Invulnerable is put back for the match only and
    // removed again on restore when the restored mode is
    // Adventure. It also re-sends world-map settings from a
    // queued world task, which would re-enable the map after
    // our disable packet — so the disable is sent at once
    // AND once more after a short bounded delay, guarded to
    // a still-live match roster.
    private void applyMatchAdventure(String playerId, String reason) {
        if (playerId == null || game.isDummy(playerId)
                || playerId.startsWith("dummy-")) {
            return;
        }
        PlayerRef playerRef = playerRefOf(playerId);
        if (playerRef == null) {
            return; // offline: reconnect re-applies
        }
        Universe universe = Universe.get();
        World world = universe == null ? null
                : universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid() || ref.getStore() == null) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                Player player = store.getComponent(ref, Player.getComponentType());
                if (player == null) {
                    return;
                }
                GameMode before = player.getGameMode();
                if (before != null) {
                    previousGameModes.putIfAbsent(playerId, before);
                }
                Player.setGameMode(ref, GameMode.Adventure, store);
                store.putComponent(ref, Invulnerable.getComponentType(),
                        Invulnerable.INSTANCE);
                disableMap(playerRef);
                if (before != GameMode.Adventure) {
                    log.accept("Haywire: " + playerRef.getUsername()
                            + " set to Adventure (" + reason + ", was "
                            + before + "); map disabled, block edits locked.");
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: could not set Adventure for "
                        + playerRef.getUsername() + ": " + error);
            }
        });
        // Bounded re-assert after the engine's queued map
        // settings resend (see above). One shot, then stop;
        // guarded so a fast match end / lobby return can
        // never have its restored map disabled again.
        java.util.concurrent.CompletableFuture.delayedExecutor(
                700, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
            GameState state = game.getState();
            boolean roster = playerId.equals(game.getFarmerId())
                    || game.getAnimalIds().contains(playerId);
            if (roster && (state == GameState.SCRAMBLE
                    || state == GameState.PLAYING
                    || state == GameState.END_SCREEN)) {
                PlayerRef current = playerRefOf(playerId);
                if (current != null) {
                    disableMap(current);
                }
            }
        });
    }

    // Match invulnerability does not survive the world
    // transfer into the farm copy: applyMatchAdventure
    // runs in the lobby before teleport, the gamemode
    // carries over (Adventure verified live), but the
    // Invulnerable component does not — Alayna took fall
    // damage in a match on 2026-12-28. Re-assert it on
    // arrival (PlayerReady, morph/camera settle steps,
    // reconnect settle). Idempotent, silent, no gamemode
    // switch (that would reset fly/camera-adjacent state).
    void ensureMatchInvulnerable(String playerId) {
        if (playerId == null || game.isDummy(playerId)
                || playerId.startsWith("dummy-")) {
            return;
        }
        PlayerRef playerRef = playerRefOf(playerId);
        if (playerRef == null) return;
        Universe universe = Universe.get();
        World world = universe == null ? null
                : universe.getWorld(playerRef.getWorldUuid());
        if (world == null) return;
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid() || ref.getStore() == null) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                if (store.getComponent(ref,
                        Invulnerable.getComponentType()) == null) {
                    store.putComponent(ref,
                            Invulnerable.getComponentType(),
                            Invulnerable.INSTANCE);
                    log.accept("Haywire: match invulnerability re-asserted for "
                            + playerRef.getUsername()
                            + " (lost in world transfer).");
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: could not re-assert invulnerability for "
                        + playerRef.getUsername() + ": " + error);
            }
        });
    }

    // Respawn safety net (MatchRespawnSystem): a death
    // slipped through despite the damage guard, and the
    // engine respawn cleared entity effects — morph gone,
    // default human body at the world spawn. Put the
    // player back together: role spawn inside the copy,
    // invulnerability, re-morph + camera lock for animals
    // (escaped animals go back to ghost spectate instead),
    // farmer speed/clicks for the farmer. Delayed settle
    // like reconnect, generation-guarded, bounded retries
    // only via the two fixed steps.
    void onRespawnRestore(String playerId) {
        GameState state = game.getState();
        boolean isFarmer = playerId.equals(game.getFarmerId());
        if (!isFarmer && !game.getAnimalIds().contains(playerId)) return;
        if (state != GameState.SCRAMBLE && state != GameState.PLAYING) return;
        MatchSession session = game.getSession();
        long gen = session == null ? -1 : session.generation();
        log.accept("Haywire: " + playerId + " respawned mid-match — "
                + "restoring role spawn/morph/camera (death should "
                + "be impossible; damage guard + invulnerability).");
        java.util.concurrent.CompletableFuture.delayedExecutor(
                500, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
            if (!sessionLive(gen)) return;
            ensureMatchInvulnerable(playerId);
            if (config.isTemplateFarmSpawnSet(isFarmer)) {
                teleportPlayerTo(playerId,
                        config.templateFarmSpawnPosition(isFarmer));
            }
            if (isFarmer) {
                applyFarmerSpeed(playerId);
                applyVaulting(playerId, true, "farmer");
                setFarmerClicks(playerId);
            } else if (game.getPenManager().isEscaped(playerId)) {
                enterFreecamSpectate(playerId, false);
            } else {
                morphAnimal(playerId);
                java.util.concurrent.CompletableFuture.delayedExecutor(
                        500, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
                    if (!sessionLive(gen)) return;
                    PlayerRef current = playerRefOf(playerId);
                    if (current != null) forceThirdPersonCamera(current, playerId);
                    applyAnimalVaulting(playerId);
                    setAnimalClicks(playerId);
                    ensureMatchInvulnerable(playerId);
                });
            }
        });
    }

    // Back to lobby rules for one player: operators get
    // their pre-match gamemode back (Creative if none was
    // captured — building is their lobby/editor job) and
    // their map; everyone else stays Adventure, no map.
    // Block-edit lock is released by the caller on confirmed
    // lobby arrival (lobbyArrivalHandler), not here, so a
    // refused return teleport cannot unlock farm edits.
    private void restoreLobbyGameMode(String playerId) {
        if (playerId == null || game.isDummy(playerId)
                || playerId.startsWith("dummy-")) {
            return;
        }
        PlayerRef playerRef = playerRefOf(playerId);
        if (playerRef == null) {
            previousGameModes.remove(playerId);
            return;
        }
        Universe universe = Universe.get();
        World world = universe == null ? null
                : universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        boolean operator = isOperator(playerRef);
        GameMode previous = previousGameModes.remove(playerId);
        GameMode desired = operator
                ? (previous == null ? GameMode.Creative : previous)
                : GameMode.Adventure;
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid() || ref.getStore() == null) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                Player player = store.getComponent(ref, Player.getComponentType());
                if (player == null) {
                    return;
                }
                GameMode before = player.getGameMode();
                Player.setGameMode(ref, desired, store);
                if (desired == GameMode.Adventure) {
                    // Match-only invulnerability comes off;
                    // setGameMode already removed it, this is
                    // the belt-and-braces for a no-change call.
                    store.tryRemoveComponent(ref, Invulnerable.getComponentType());
                    disableMap(playerRef);
                } else {
                    restoreMap(playerRef, world);
                }
                if (before != desired) {
                    log.accept("Haywire: " + playerRef.getUsername()
                            + " gamemode restored to " + desired
                            + " for the lobby.");
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: could not restore gamemode for "
                        + playerRef.getUsername() + ": " + error);
            }
        });
    }

    // Shutdown safety net: nobody is left in match Adventure
    // because the server stopped mid-match. Online players
    // only; an offline operator can switch back by hand and
    // a non-operator is Adventure in the lobby anyway.
    public void restoreAllGameModes() {
        for (String playerId : List.copyOf(previousGameModes.keySet())) {
            restoreLobbyGameMode(playerId);
        }
    }

    // World entry outside a match (join / transfer): the
    // lobby and template editor are operator building
    // spaces; everyone else is Adventure with no map.
    // Operators are left exactly as they are (Creative to
    // build, or Adventure if they chose it) with the map
    // restored. Match-owned players are skipped — their
    // match bridge owns gamemode/map until lobby return.
    private void applyEntryGameMode(PlayerRef playerRef) {
        if (playerRef == null
                || ownedElsewhere.test(playerRef.getUuid().toString())) {
            return;
        }
        Universe universe = Universe.get();
        World world = universe == null ? null
                : universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        if (isOperator(playerRef)) {
            restoreMap(playerRef, world);
            return;
        }
        String playerId = playerRef.getUuid().toString();
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid() || ref.getStore() == null) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                Player player = store.getComponent(ref, Player.getComponentType());
                if (player == null) {
                    return;
                }
                if (player.getGameMode() != GameMode.Adventure) {
                    Player.setGameMode(ref, GameMode.Adventure, store);
                    log.accept("Haywire: " + playerRef.getUsername()
                            + " set to Adventure on entry (non-operator);"
                            + " map disabled, block edits locked.");
                }
                store.tryRemoveComponent(ref, Invulnerable.getComponentType());
                disableMap(playerRef);
            } catch (RuntimeException error) {
                log.accept("Haywire: could not set entry Adventure for "
                        + playerRef.getUsername() + ": " + error);
            }
        });
        // Same queued map-settings resend as the match path:
        // one bounded re-assert, skipped if they have since
        // been taken into a match (that path disables too)
        // or become an operator.
        java.util.concurrent.CompletableFuture.delayedExecutor(
                700, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
            if (!ownedElsewhere.test(playerId)) {
                PlayerRef current = playerRefOf(playerId);
                if (current != null && !isOperator(current)) {
                    disableMap(current);
                }
            }
        });
    }

    // Disable the world map for one player: the engine's
    // own DISABLED settings packet (enabled=false, every
    // allow flag false) plus ClearWorldMap so anything
    // already drawn goes away. A copy is sent, never the
    // shared DISABLED packet itself.
    private void disableMap(PlayerRef playerRef) {
        try {
            playerRef.getPacketHandler().writeNoCache(
                    new UpdateWorldMapSettings(
                            WorldMapSettings.DISABLED.getSettingsPacket()));
            playerRef.getPacketHandler().writeNoCache(new ClearWorldMap());
        } catch (RuntimeException error) {
            log.accept("Haywire: could not disable map for "
                    + playerRef.getUsername() + ": " + error);
        }
    }

    // Give the map back exactly as vanilla would for this
    // world (the tracker's own sendSettings, permission
    // adjustments included).
    private void restoreMap(PlayerRef playerRef, World world) {
        try {
            if (playerRef.getWorldMapTracker() != null && world != null) {
                playerRef.getWorldMapTracker().sendSettings(world);
            }
        } catch (RuntimeException error) {
            log.accept("Haywire: could not restore map for "
                    + playerRef.getUsername() + ": " + error);
        }
    }

    // Instance spike hooks: same final camera sequence as
    // normal matches (morph + unlocked third, caller locks
    // after settle; return view after lobby teleport).
    public void spikeMorph(String playerId) { morphAnimal(playerId); }
    public void spikeLockCamera(String playerId) {
        PlayerRef playerRef = playerRefOf(playerId);
        if (playerRef != null) forceThirdPersonCamera(playerRef, playerId);
    }
    public void spikeUnmorph(String playerId) { unmorphPlayer(playerId); }
    public void spikeApplyReturnCamera(String playerId) {
        PlayerRef playerRef = playerRefOf(playerId);
        if (playerRef != null) applyLobbyReturnCamera(playerRef, playerId);
    }
    public void spikeReturnToLobby(String playerId) { returnPlayerToLobby(playerId); }

    // PEN EFFECTS — putting a speed / freeze effect on a player,
    // and taking it off again. Same shape as the morph code
    // above (resolve the player, run on their world thread,
    // EffectControllerComponent.addEffect / removeEffect), and
    // the same graceful failure: a missing effect asset logs
    // ONCE per effect id and the match still runs.
    //
    // The four effects (see the constants at the top of the pen
    // section): CARRY_FREEZE on a carried animal, CARRY_SLOW on
    // the farmer while carrying, STRUGGLE_SLOW on the farmer
    // while the carried animal has struggle progress, and
    // FARMER_SPEED on the farmer for the whole match. All four
    // are Infinite / Ignore / Complete (see their JSON files:
    // "Infinite": true, "OverlapBehavior": "Ignore",
    // "RemovalBehavior": "Complete"):
    // they stay until removed, never stack, and undo themselves
    // cleanly — so applying one that is already on is harmless,
    // and removing one that was never applied is a no-op.
    // Every player an effect is applied to is remembered in
    // carryEffectPlayers, so releaseAllCarryEffects (match end,
    // shutdown) can strip them all.

    // Put one pen effect on one real player. Dummies and offline
    // players are skipped silently (dummies wear no effects).
    void applyEffect(String playerId, String effectId) {
        if (playerId == null || game.isDummy(playerId) || effectId == null) {
            return;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(playerId);
        } catch (IllegalArgumentException notAUuid) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        PlayerRef playerRef = universe.getPlayer(uuid);
        if (playerRef == null) {
            return;
        }
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                if (store == null) {
                    return;
                }
                EffectControllerComponent effects = store.getComponent(ref,
                        EffectControllerComponent.getComponentType());
                if (effects == null) {
                    log.accept("Haywire: could not apply the '" + effectId + "' effect to "
                            + playerRef.getUsername() + " — no effect controller on their entity.");
                    return;
                }
                EntityEffect effect = EntityEffect.getAssetMap().getAsset(effectId);
                if (effect == null) {
                    if (warnedMissingEffects.add(effectId)) {
                        log.accept("Haywire: the pen effect '" + effectId + "' is missing — "
                                + "the farmer / carried animal will not slow down or freeze this match. "
                                + "Check Server/Entity/Effects/Haywire/" + effectId + ".json in the plugin jar.");
                    }
                    return;
                }
                if (effects.addEffect(ref, effect, store)) {
                    carryEffectPlayers.add(playerId);
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: could not apply the '" + effectId + "' effect to "
                        + playerRef.getUsername() + ": " + error);
            }
        });
    }

    // Take one pen effect off one real player. Safe to call on
    // anyone — a player who never wore the effect is left alone
    // (the hasEffect check), and an offline player is simply
    // dropped from the tracked set. NOTE: this does NOT take the
    // player out of carryEffectPlayers — a player can wear more
    // than one pen effect at once (the farmer wears the carry
    // slow AND the base speed), so taking one off must never
    // hide the others from releaseAllCarryEffects. The set is
    // only cleared by releaseAllCarryEffects itself, after it
    // has tried to strip all four effects from that player.
    void removeEffect(String playerId, String effectId) {
        if (playerId == null || effectId == null) {
            return;
        }
        if (game.isDummy(playerId)) {
            return;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(playerId);
        } catch (IllegalArgumentException notAUuid) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        PlayerRef playerRef = universe.getPlayer(uuid);
        if (playerRef == null) {
            return;
        }
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                if (store == null) {
                    return;
                }
                EffectControllerComponent effects = store.getComponent(ref,
                        EffectControllerComponent.getComponentType());
                if (effects == null) {
                    return;
                }
                int index = EntityEffect.getAssetMap().getIndex(effectId);
                if (index != Integer.MIN_VALUE && effects.hasEffect(index)) {
                    effects.removeEffect(ref, index, store);
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: could not remove the '" + effectId + "' effect from "
                        + playerRef.getUsername() + ": " + error);
            }
        });
    }

    // Take every carry effect off a farmer / animal pair at once:
    // the freeze off the animal, the carry slow and the struggle
    // slow off the farmer. Called when the animal is dropped,
    // penned, or breaks free (see onPenEvents), and at match end.
    // The hold pose stops here too (see stopHoldPose): a
    // carry ending for any reason must give the farmer their
    // normal arms back. No inventory item was ever given.
    // (removeCarryEffects, below, does this plus unmounting.)

    // MOUNT-CARRY — the carried chicken rides in the farmer's
    // hands as a PASSENGER, using Hytale's own mount system
    // (the same mechanism as riding a horse or sitting in a
    // boat). Verified in the 0.8.0 JAR: MountedComponent
    // .forEntity(mount, seat, anchorNode, attachmentOffset,
    // Passenger) on the rider ONLY — the engine creates
    // MountedByComponent on the mount and adds the passenger
    // itself (see the warning in mountCarry); a null anchor
    // node with a raw offset is a
    // supported path, and the client then positions the rider
    // from the mount every frame. That is why this is smooth
    // where teleport glue never could be: Teleport has no
    // interpolation, so 10-20 teleports a second always look
    // steppy. Seat 1 is a passenger seat — seat 0 is the
    // driver, and a carried chicken must never steer.
    // Where a carried animal rides, from farmer.json
    // (CarryMountHeight / CarryMountForwardDistance — see
    // FarmerConfig; defaults 0.58 up, 0.45 in front, lowered
    // twice and brought closer after Alayna's 2026-12-11 live
    // tests found 1.2 / 0.7 far too high and strange in first
    // person, and 0.72 still a bit high). Forward is -Z in
    // the farmer's own frame, so
    // the configured positive distance is negated here.
    // Alayna can tune both numbers in farmer.json and
    // restart — no code change needed.
    private org.joml.Vector3f carryMountOffset() {
        // Per-animal carry position (animals/<type>.json
        // CarryHeight / CarryForwardDistance); a cow rides
        // lower and further out than a chicken. Farmer.json
        // values are the chicken-era defaults, kept in step
        // by hand for chicken only.
        String carried = mountedAnimalId != null ? mountedAnimalId
                : game.getPenManager().carriedAnimalId();
        AnimalConfig animal = game.animalConfig(
                carried == null ? AnimalType.CHICKEN.id()
                        : game.animalTypeOf(carried).id());
        return new org.joml.Vector3f(0f,
                (float) animal.carryHeight,
                (float) -animal.carryForwardDistance);
    }

    // Farmer carry-slow effect for this animal's weight
    // (chicken keeps the original Haywire_Carry_Slow).
    static String carrySlowEffectId(AnimalType type) {
        return type == AnimalType.CHICKEN ? CARRY_SLOW_EFFECT_ID
                : "Haywire_Carry_Slow_" + type.displayName();
    }

    // The rotation a carried animal should wear: the farmer's
    // yaw, with pitch and roll flat. Pure maths (no world
    // code), so the test harness can check it. Rotation3f is
    // (pitch, yaw, roll) — verified in the 0.8.0 JAR, where
    // pitch() reads x, yaw() reads y and roll() reads z.
    public static Rotation3f carryRotation(float farmerYaw) {
        return new Rotation3f(0f, farmerYaw, 0f);
    }

    // Yaw facing along a horizontal direction (into the pen
    // on set-down). Engine convention (AimMath.lookDirection):
    // yaw 0 faces -z, yaw pi faces +z, so yaw for direction
    // (x,z) is atan2(-x, -z). Null direction = identity.
    // Pure maths, harness-tested.
    public static Rotation3f penFacingRotation(org.joml.Vector3d direction) {
        if (direction == null) {
            return new Rotation3f();
        }
        float yaw = (float) Math.atan2(-direction.x(), -direction.z());
        if (yaw <= -Math.PI) {
            yaw = (float) Math.PI; // -pi and pi are the same facing
        }
        return new Rotation3f(0f, yaw, 0f);
    }

    // Which farmer yaw should the chicken wear: the BODY
    // yaw, and only the body yaw. Pure choice (no world
    // code), so the harness can check it.
    // History, so nobody "fixes" this again without testing:
    // body-locked is the version Alayna liked live
    // (2026-12-11, "height feels right, smoother, everything
    // else perfect") apart from a slight lag while turning.
    // A head/look-yaw version was tried next to remove that
    // lag and she reported it "so much worse... it doesnt
    // even match the player rotation anymore", then clarified:
    // "we dont want the rotation of the chicken tied to the
    // head at all, we want it to stay solid in the arms of
    // the farmer". Investigation (0.8.0 JAR bytecode) showed
    // head yaw is a true absolute look yaw in the same
    // convention as body yaw — it mismatched because the
    // head legitimately turns ahead of the body/arms holding
    // the chicken, not because of a sign/offset error. So
    // the head is not read here at all, not even as a
    // fallback: if body yaw is missing, skip the sync tick.
    public static Float farmerFacingYaw(Float bodyYaw) {
        if (bodyYaw != null && Float.isFinite(bodyYaw)) {
            return bodyYaw;
        }
        return null;
    }

    // Does this rotation need re-syncing to the farmer's yaw?
    // Pure maths for the harness. A tiny epsilon avoids
    // rewriting the same rotation forty times a second when
    // the farmer is standing still; pitch or roll creeping in
    // (an NPC look controller, say) also counts as needing a
    // sync, because a carried chicken should sit flat.
    public static boolean carryRotationNeedsSync(Rotation3f current, float farmerYaw) {
        if (current == null) {
            return true;
        }
        float yawDifference = current.yaw() - farmerYaw;
        // Wrap to -pi..pi so facing almost the same way across
        // the -pi/pi seam does not look like a huge turn.
        yawDifference = (float) Math.atan2(Math.sin(yawDifference), Math.cos(yawDifference));
        return Math.abs(yawDifference) > 0.001f
                || Math.abs(current.pitch()) > 0.001f
                || Math.abs(current.roll()) > 0.001f;
    }

    // ROTATION LOCK — a carried chicken faces the way the
    // farmer faces, turning with them, instead of free
    // spinning in their hands (Alayna's live test,
    // 2026-12-11). Why it spun: the mount system carries
    // POSITION only. Verified in the 0.8.0 JAR:
    // MountedComponent and the MountedUpdate packet have no
    // rotation field at all (mounted-to entity, seat, anchor
    // node, attachment offset, movement controller — that is
    // the whole list), so there is no seat rotation-lock to
    // switch on, for boats and minecarts either: a passenger
    // keeps their own facing. A dummy chicken is also an NPC
    // whose head/look can wander even in the Held state
    // (BodyMotion Nothing stops its feet, not its head).
    // So Haywire syncs rotation itself, on the 25 ms fast
    // tick, ROTATION ONLY: the animal's body
    // rotation (and, for a dummy NPC, its head rotation) is
    // set to the farmer's BODY yaw (see farmerFacingYaw for
    // why head-first was tried and reverted).
    // Position is never touched —
    // the mount still does all the moving, smoothly, with no
    // teleport nudging (scrapped for good, 2026-12-11).
    // Writing TransformComponent rotation DOES reach other
    // players: the engine's entity tracker
    // (TransformSystems$EntityTrackerUpdate, verified in the
    // JAR) compares body/head rotation against what it last
    // sent every tick and queues a TransformUpdate when it
    // changes — the same path that shows NPCs turning as
    // they walk. For a REAL carried animal only the body is
    // synced, never the head: their camera and look stay
    // theirs (locked third person and F-struggle untouched),
    // while everyone else sees their chicken body facing
    // with the farmer.
    private void syncCarryRotation() {
        String farmerId = mountedFarmerId;
        String animalId = mountedAnimalId;
        if (farmerId == null || animalId == null) {
            return;
        }
        PlayerRef farmerRef = playerRefOf(farmerId);
        if (farmerRef == null) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        World world = universe.getWorld(farmerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                if (!animalId.equals(mountedAnimalId)) {
                    return;
                }
                Ref<EntityStore> farmerEntity = farmerRef.getReference();
                Ref<EntityStore> animalEntity = carriedEntityRef(animalId);
                if (farmerEntity == null || !farmerEntity.isValid()
                        || animalEntity == null || !animalEntity.isValid()) {
                    return;
                }
                applyCarryRotation(animalEntity.getStore(), farmerEntity, animalEntity, animalId);
            } catch (RuntimeException ignored) {
                // Next tick tries again; a failed rotation
                // sync must never break the carry.
            }
        });
    }

    // ECS entry point (CarryRotationSystem): already on the
    // world thread, inside the tick, after player input and
    // before tracker replication — no world.execute hop, so
    // the chicken yaw sent this tick matches the farmer body
    // yaw sent this tick. Only Haywire's own mounted pair.
    public void ecsSyncCarryRotation(Store<EntityStore> store,
                                     Ref<EntityStore> farmerEntity,
                                     Ref<EntityStore> animalEntity) {
        String farmerId = mountedFarmerId;
        String animalId = mountedAnimalId;
        if (farmerId == null || animalId == null
                || game.getState() != GameState.PLAYING
                || farmerEntity == null || animalEntity == null
                || !farmerEntity.isValid() || !animalEntity.isValid()) {
            return;
        }
        PlayerRef farmerRef = playerRefOf(farmerId);
        Ref<EntityStore> wantedFarmer = farmerRef == null ? null : farmerRef.getReference();
        Ref<EntityStore> wantedAnimal = carriedEntityRef(animalId);
        if (!sameEntity(wantedFarmer, farmerEntity) || !sameEntity(wantedAnimal, animalEntity)) {
            return;
        }
        applyCarryRotation(store, farmerEntity, animalEntity, animalId);
    }

    private static boolean sameEntity(Ref<EntityStore> a, Ref<EntityStore> b) {
        return a != null && b != null && a.getStore() == b.getStore()
                && a.getIndex() == b.getIndex();
    }

    // The actual sync, shared by the timer fallback and the
    // ECS system: farmer BODY yaw only, solid in the arms
    // (see farmerFacingYaw — the head is not read at all).
    private void applyCarryRotation(Store<EntityStore> store,
                                    Ref<EntityStore> farmerEntity,
                                    Ref<EntityStore> animalEntity,
                                    String animalId) {
        TransformComponent farmerTransform = store.getComponent(
                farmerEntity, TransformComponent.getComponentType());
        Float farmerYaw = farmerFacingYaw(
                farmerTransform == null ? null
                        : farmerTransform.getRotation().yaw());
        if (farmerYaw == null) {
            return;
        }
        Rotation3f wanted = carryRotation(farmerYaw);
        TransformComponent animalTransform = store.getComponent(
                animalEntity, TransformComponent.getComponentType());
        if (animalTransform != null
                && carryRotationNeedsSync(animalTransform.getRotation(), farmerYaw)) {
            animalTransform.setRotation(wanted);
        }
        // Dummy NPCs only: lock the head too, or the NPC look
        // controller can still spin the chicken's head in the
        // farmer's hands. A real player's head is never
        // touched (camera and F-struggle stay theirs).
        if (game.isDummy(animalId)) {
            HeadRotation animalHead = store.getComponent(
                    animalEntity, HeadRotation.getComponentType());
            if (animalHead != null
                    && carryRotationNeedsSync(animalHead.getRotation(), farmerYaw)) {
                animalHead.setRotation(wanted);
            }
        }
    }

    // Put the carried animal on the farmer as a passenger
    // (see the MOUNT-CARRY note above). Engine owns the
    // passenger list — only MountedComponent is put here.
    private void mountCarry(String farmerId, String animalId) {
        // Guard reset on every fresh grab attempt: a previous
        // carry that gave up must never block this one.
        if (!animalId.equals(mountedAnimalId)) {
            mountGivenUp = false;
            mountFailureLogged = false;
            mountRetryCooldownTicks = 0;
            mountReasserts = 0;
            mountDismountLogged = false;
        }
        PlayerRef farmerRef = playerRefOf(farmerId);
        if (farmerRef == null) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        // Farm-copy scoped: the mount only ever happens in
        // the live match copy, with farmer and animal in the
        // SAME entity store. A farmer still in the lobby (or
        // an animal ref from another world) must not mount.
        World world = farmWorld();
        World farmerWorld = universe.getWorld(farmerRef.getWorldUuid());
        if (world == null || farmerWorld == null
                || !farmerWorld.getName().equals(world.getName())) {
            if (!mountFailureLogged) {
                mountFailureLogged = true;
                log.accept("Haywire: mount skipped — farmer is not in the farm copy yet; "
                        + "the fast tick will retry.");
            }
            return;
        }
        mountedAnimalId = animalId;
        mountedFarmerId = farmerId;
        mountReasserts = 0;
        mountDismountLogged = false;
        mountGivenUp = false;
        mountFailureLogged = false;
        mountRetryCooldownTicks = 0;
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> farmerEntity = farmerRef.getReference();
                Ref<EntityStore> animalEntity = carriedEntityRef(animalId);
                if (farmerEntity == null || !farmerEntity.isValid()
                        || animalEntity == null || !animalEntity.isValid()) {
                    if (!mountFailureLogged) {
                        mountFailureLogged = true;
                        log.accept("Haywire: could not mount the carried animal in the farmer's hands"
                                + " — the fast tick will retry mounting (about once a second).");
                    }
                    mountedAnimalId = null;
                    mountedFarmerId = null;
                    return;
                }
                Store<EntityStore> store = farmerEntity.getStore();
                if (animalEntity.getStore() != store) {
                    if (!mountFailureLogged) {
                        mountFailureLogged = true;
                        log.accept("Haywire: mount skipped — carried animal is in a "
                                + "different entity store than the farmer; will retry.");
                    }
                    mountedAnimalId = null;
                    mountedFarmerId = null;
                    return;
                }
                // Full invariant repair: a leftover Mounted
                // component pointing elsewhere (or a stale
                // passenger entry) makes the engine reject /
                // instantly remove a fresh mount. Remove the
                // old Mounted first and let the engine clean
                // its passenger list, then re-add on a short
                // delay — never edit the passenger list by
                // hand (the 2026-12-11 self-collision loop).
                MountedComponent existing = store.getComponent(
                        animalEntity, MountedComponent.getComponentType());
                if (existing != null && !mountInvariantOk(store, farmerEntity, animalEntity)) {
                    store.tryRemoveComponent(animalEntity, MountedComponent.getComponentType());
                    log.accept("Haywire: stale mount invariant on carried animal — "
                            + "removed it, re-mounting in a moment.");
                    mountedAnimalId = null;
                    mountedFarmerId = null;
                    java.util.concurrent.CompletableFuture.delayedExecutor(
                            250, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
                        if (animalId.equals(game.getPenManager().carriedAnimalId())) {
                            mountCarry(farmerId, animalId);
                        }
                    });
                    return;
                }
                // ONLY the MountedComponent goes on the animal.
                // Do NOT create MountedByComponent on the farmer
                // and do NOT addPassenger by hand: the engine's
                // mount-tracking system does both itself when
                // MountedComponent is added, and it first checks
                // whether the seat is already occupied by
                // scanning the farmer's passenger list. Haywire
                // used to pre-add the chicken to that list, so
                // the engine found the chicken itself in seat 1,
                // decided the seat was taken, and removed the
                // mount in the same tick — every tick, forever
                // (live log 2026-12-11: 1,044 "dismounted
                // itself" lines, chicken never followed). The
                // vanilla mount interaction only ever adds
                // MountedComponent; so do we.
                store.putComponent(animalEntity, MountedComponent.getComponentType(),
                        MountedComponent.forEntity(farmerEntity, 1, null,
                                carryMountOffset(),
                                MovementControllerType.Passenger));
                playCarryWiggle(store, animalEntity, animalId);
                log.accept("Haywire: carried animal is riding in the farmer's hands (mount).");
                scheduleMountVerify(farmerId, animalId);
            } catch (RuntimeException error) {
                if (!mountFailureLogged) {
                    mountFailureLogged = true;
                    log.accept("Haywire: mounting the carried animal failed (" + error
                            + ") — the fast tick will retry mounting (about once a second).");
                }
                mountedAnimalId = null;
                mountedFarmerId = null;
            }
        });
    }

    // The entity ref of a carried animal: a real player's
    // entity, or a dummy body's entity.
    private Ref<EntityStore> carriedEntityRef(String animalId) {
        if (game.isDummy(animalId)) {
            return dummySpawner.bodyRef(animalId);
        }
        PlayerRef animalRef = playerRefOf(animalId);
        return animalRef == null ? null : animalRef.getReference();
    }

    // CARRY WIGGLE — the carried animal flaps while held.
    // Honest note: there is NO entity-tool grab/wiggle
    // animation in the 0.8.0 server JAR or on the Chicken
    // model (checked: EntityToolAction is only Remove/Clone/
    // Freeze, no Grab/Held/Wiggle set exists) — what Alayna
    // sees in creative is client-side. Closest verified
    // candidate is the chicken's own FlyIdle set (Alayna
    // asked to try it first, 2026-12-11, to compare with the
    // FleePAssive flap that was confirmed working live;
    // FleePAssive stays as the first fallback. Exact
    // spellings from her live log's animation set list),
    // played on AnimationSlot.ServerAction (the slot vanilla
    // PlayAnimationEffect uses) via AnimationUtils, which
    // validates the id against the model's animation sets.
    // The set names are logged once at first grab so the live
    // log shows the exact 0.8.0 list if FlyIdle is absent.
    private boolean loggedAnimationSets = false;
    private static final String[] CARRY_WIGGLE_CANDIDATES = {"FlyIdle", "FleePAssive", "Flee", "RunPassive"};

    private void playCarryWiggle(Store<EntityStore> store, Ref<EntityStore> animalEntity, String animalId) {
        try {
            ModelComponent model = store.getComponent(animalEntity, ModelComponent.getComponentType());
            if (model == null || model.getModel() == null) {
                return;
            }
            java.util.Set<String> sets = model.getModel().getAnimationSetMap().keySet();
            if (!loggedAnimationSets) {
                loggedAnimationSets = true;
                log.accept("Haywire: carried animal animation sets: " + sets);
            }
            String chosen = null;
            for (String candidate : CARRY_WIGGLE_CANDIDATES) {
                if (sets.contains(candidate)) {
                    chosen = candidate;
                    break;
                }
            }
            if (chosen == null) {
                log.accept("Haywire: no carry wiggle animation set on this model — animal rides still.");
                return;
            }
            NPCComponent npc = store.getComponent(animalEntity, NPCComponent.getComponentType());
            if (npc != null) {
                npc.playAnimation(animalEntity, AnimationSlot.ServerAction, chosen, store);
            } else {
                AnimationUtils.playAnimation(animalEntity, AnimationSlot.ServerAction, chosen, true, store);
            }
            log.accept("Haywire: carried animal wiggle playing (" + chosen + ").");
        } catch (RuntimeException error) {
            log.accept("Haywire: carry wiggle failed: " + error);
        }
    }

    private void stopCarryWiggle(Store<EntityStore> store, Ref<EntityStore> animalEntity, String animalId) {
        try {
            NPCComponent npc = store.getComponent(animalEntity, NPCComponent.getComponentType());
            if (npc != null) {
                npc.playAnimation(animalEntity, AnimationSlot.ServerAction, null, store);
            } else {
                AnimationUtils.stopAnimation(animalEntity, AnimationSlot.ServerAction, true, store);
            }
        } catch (RuntimeException ignored) {
            // Wiggle stopping must never block unmounting.
        }
    }

    // Is the mount invariant whole? Mounted on the animal
    // points at THIS farmer in seat 1, and the farmer's
    // MountedBy passenger list contains the animal. Either
    // half alone is the broken state the engine silently
    // drops (chicken not in hands, no error).
    private boolean mountInvariantOk(Store<EntityStore> store,
                                     Ref<EntityStore> farmerEntity,
                                     Ref<EntityStore> animalEntity) {
        MountedComponent mounted = store.getComponent(
                animalEntity, MountedComponent.getComponentType());
        if (mounted == null || mounted.getSeatIndex() != 1
                || !sameEntity(mounted.getMountedToEntity(), farmerEntity)) {
            return false;
        }
        MountedByComponent mountedBy = store.getComponent(
                farmerEntity, MountedByComponent.getComponentType());
        if (mountedBy == null) return false;
        for (Ref<EntityStore> passenger : mountedBy.getPassengers()) {
            if (sameEntity(passenger, animalEntity)) return true;
        }
        return false;
    }

    // One verify ~750 ms after a mount: if the invariant is
    // broken, repair remove-then-add; if it is whole, re-put
    // the MountedComponent once so the engine resends the
    // MountedUpdate to clients (a chicken spawned before
    // the farmer arrived may never have been tracked by
    // their client, so the first update can be missed —
    // hands pose with no chicken, live 2026-12-15).
    private void scheduleMountVerify(String farmerId, String animalId) {
        java.util.concurrent.CompletableFuture.delayedExecutor(
                750, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
            if (!animalId.equals(mountedAnimalId) || !farmerId.equals(mountedFarmerId)) return;
            World world = farmWorld();
            PlayerRef farmerRef = playerRefOf(farmerId);
            if (world == null || farmerRef == null || !worldAlive(world)) return;
            safeExecute(world, () -> {
                try {
                    if (!animalId.equals(mountedAnimalId)) return;
                    Ref<EntityStore> farmerEntity = farmerRef.getReference();
                    Ref<EntityStore> animalEntity = carriedEntityRef(animalId);
                    if (farmerEntity == null || !farmerEntity.isValid()
                            || animalEntity == null || !animalEntity.isValid()
                            || animalEntity.getStore() != farmerEntity.getStore()) {
                        return;
                    }
                    Store<EntityStore> store = farmerEntity.getStore();
                    if (!mountInvariantOk(store, farmerEntity, animalEntity)) {
                        store.tryRemoveComponent(animalEntity, MountedComponent.getComponentType());
                        log.accept("Haywire: mount verify found a broken invariant — "
                                + "removed it; the fast tick will re-mount.");
                        return;
                    }
                    store.putComponent(animalEntity, MountedComponent.getComponentType(),
                            MountedComponent.forEntity(farmerEntity, 1, null,
                                    carryMountOffset(), MovementControllerType.Passenger));
                    log.accept("Haywire: mount verified whole; MountedUpdate resent.");
                } catch (RuntimeException ignored) {
                    // Assert tick remains the safety net.
                }
            });
        });
    }

    // Re-assert the mount on the fast tick: if the carried
    // animal pressed the dismount key, the engine removes
    // MountedComponent — put it straight back. Struggle (4 F
    // presses in a row) is the way out, not dismounting.
    private void assertMount() {
        String farmerId = mountedFarmerId;
        String animalId = mountedAnimalId;
        if (farmerId == null || animalId == null) {
            return;
        }
        PlayerRef farmerRef = playerRefOf(farmerId);
        if (farmerRef == null) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        World world = universe.getWorld(farmerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                if (!animalId.equals(mountedAnimalId)) {
                    return;
                }
                Ref<EntityStore> animalEntity = carriedEntityRef(animalId);
                Ref<EntityStore> farmerEntity = farmerRef.getReference();
                if (animalEntity == null || !animalEntity.isValid()
                        || farmerEntity == null || !farmerEntity.isValid()) {
                    return;
                }
                Store<EntityStore> store = animalEntity.getStore();
                if (animalEntity.getStore() != farmerEntity.getStore()) {
                    return;
                }
                MountedComponent current = store.getComponent(
                        animalEntity, MountedComponent.getComponentType());
                if (current != null && !mountInvariantOk(store, farmerEntity, animalEntity)) {
                    // Broken invariant (wrong mount/seat, or
                    // passenger list disagrees): remove, let
                    // the engine clean up, re-add next assert.
                    store.tryRemoveComponent(animalEntity, MountedComponent.getComponentType());
                    if (!mountDismountLogged) {
                        mountDismountLogged = true;
                        log.accept("Haywire: carried mount invariant was broken — "
                                + "removed it; re-mounting on the next tick.");
                    }
                    return;
                }
                if (current == null) {
                    // The mount is gone. Put it back — but
                    // bounded and quiet (see the guard fields):
                    // log at most once per carry, and after
                    // MAX_MOUNT_REASSERTS give up for this carry
                    // instead of looping forever. Only
                    // MountedComponent is re-added; the engine
                    // owns the passenger list (see mountCarry).
                    if (mountReasserts >= MAX_MOUNT_REASSERTS) {
                        mountGivenUp = true;
                        log.accept("Haywire: the carried animal keeps dismounting — giving up "
                                + "re-mounting for this carry. Pen, drop and struggle still work; "
                                + "please report this log.");
                        return;
                    }
                    mountReasserts++;
                    store.putComponent(animalEntity, MountedComponent.getComponentType(),
                            MountedComponent.forEntity(farmerEntity, 1, null,
                                    carryMountOffset(),
                                    MovementControllerType.Passenger));
                    if (!mountDismountLogged) {
                        mountDismountLogged = true;
                        log.accept("Haywire: the carried animal dismounted itself — put back in the farmer's hands."
                                + " (This logs at most once per carry.)");
                    }
                }
            } catch (RuntimeException ignored) {
                // Next tick tries again.
            }
        });
    }

    // Take the carried animal out of the farmer's hands
    // (drop, pen, break-free, match end). Safe to call when
    // nothing is mounted. The animal is left where the farmer
    // stands; pen/rescue moves happen in onPenEvents.
    private void unmountCarry(String animalId) {
        if (animalId == null || !animalId.equals(mountedAnimalId)) {
            return;
        }
        String farmerId = mountedFarmerId;
        mountedAnimalId = null;
        mountedFarmerId = null;
        mountReasserts = 0;
        mountDismountLogged = false;
        mountGivenUp = false;
        mountFailureLogged = false;
        mountRetryCooldownTicks = 0;
        PlayerRef farmerRef = playerRefOf(farmerId);
        Universe universe = Universe.get();
        if (farmerRef == null || universe == null) {
            return;
        }
        World world = universe.getWorld(farmerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> animalEntity = carriedEntityRef(animalId);
                Ref<EntityStore> farmerEntity = farmerRef.getReference();
                if (animalEntity != null && animalEntity.isValid()) {
                    Store<EntityStore> store = animalEntity.getStore();
                    stopCarryWiggle(store, animalEntity, animalId);
                    // Removing MountedComponent is enough: the
                    // engine's mount-removal handling takes the
                    // animal off the farmer's passenger list
                    // itself. Never edit that list by hand (see
                    // mountCarry for why).
                    store.tryRemoveComponent(animalEntity, MountedComponent.getComponentType());
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: unmounting the carried animal failed: " + error);
            }
        });
    }

    // FARMER CLICKS — left-click grabs, right-click drops.
    // There is no mouse keycode for input actions and
    // PlayerMouseButtonEvent needs a visible cursor, so the
    // clicks are interactions: the farmer entity's own
    // Interactions component overrides the held item's (the
    // EntitysRealm dying-survivor pattern). Previous values
    // are saved and restored at match end, because the
    // component is saved with the player — a crash mid-match
    // could otherwise leave Haywire clicks on them, which is
    // also why stale Haywire clicks are cleared here first.
    private void setFarmerClicks(String farmerId) {
        if (farmerId == null || game.isDummy(farmerId)) {
            return;
        }
        PlayerRef farmerRef = playerRefOf(farmerId);
        Universe universe = Universe.get();
        if (farmerRef == null || universe == null) {
            return;
        }
        World world = universe.getWorld(farmerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        clickFarmerId = farmerId;
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = farmerRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                Interactions interactions = store.getComponent(ref, Interactions.getComponentType());
                clickComponentAdded = interactions == null;
                if (interactions == null) {
                    interactions = new Interactions();
                    store.putComponent(ref, Interactions.getComponentType(), interactions);
                }
                String primary = interactions.getInteractionId(InteractionType.Primary);
                String secondary = interactions.getInteractionId(InteractionType.Secondary);
                previousPrimaryClick = HaywireClickInteraction.Grab.ID.equals(primary) ? null : primary;
                previousSecondaryClick = HaywireClickInteraction.Drop.ID.equals(secondary) ? null : secondary;
                interactions.setInteractionId(InteractionType.Primary, HaywireClickInteraction.Grab.ID);
                interactions.setInteractionId(InteractionType.Secondary, HaywireClickInteraction.Drop.ID);
                log.accept("Haywire: farmer mouse clicks set — left-click grabs, right-click drops.");
            } catch (RuntimeException error) {
                log.accept("Haywire: could not set farmer mouse clicks (" + error
                        + ") — Q/G still work.");
            }
        });
    }

    // Clear a STALE Haywire farmer-click override in the lobby.
    // The override replaces Primary, which is also block
    // breaking; it is restored at match end, but a crash or
    // relog mid-match can leave it saved on the player, and
    // then lobby clicks grab instead of breaking normally
    // (Alayna, 2026-12-11: breaking blocks around the chicken
    // pad behaved strangely). Only Haywire's own ids are
    // removed — anything else is left exactly as found.
    private void clearStaleFarmerClicks(PlayerRef playerRef) {
        if (playerRef == null || playerRef.getUuid().toString().equals(clickFarmerId)) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                Interactions interactions = store.getComponent(ref, Interactions.getComponentType());
                if (interactions == null) {
                    return;
                }
                boolean cleared = false;
                if (HaywireClickInteraction.Grab.ID.equals(
                        interactions.getInteractionId(InteractionType.Primary))) {
                    interactions.removeInteractionId(InteractionType.Primary);
                    cleared = true;
                }
                if (HaywireClickInteraction.Drop.ID.equals(
                        interactions.getInteractionId(InteractionType.Secondary))
                        || HaywireTaskInteraction.TaskActivate.ID.equals(
                        interactions.getInteractionId(InteractionType.Secondary))) {
                    interactions.removeInteractionId(InteractionType.Secondary);
                    cleared = true;
                }
                if (cleared) {
                    if (interactions.isEmpty()) {
                        store.tryRemoveComponent(ref, Interactions.getComponentType());
                    }
                    log.accept("Haywire: cleared a stale farmer-click override from "
                            + playerRef.getUsername() + " in the lobby — "
                            + "normal block breaking restored.");
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: clearing stale farmer clicks failed: " + error);
            }
        });
    }

    // Put the farmer's clicks back exactly as they were.
    private void restoreFarmerClicks() {
        String farmerId = clickFarmerId;
        clickFarmerId = null;
        if (farmerId == null) {
            return;
        }
        PlayerRef farmerRef = playerRefOf(farmerId);
        Universe universe = Universe.get();
        if (farmerRef == null || universe == null) {
            return;
        }
        World world = universe.getWorld(farmerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        String primary = previousPrimaryClick;
        String secondary = previousSecondaryClick;
        boolean added = clickComponentAdded;
        previousPrimaryClick = null;
        previousSecondaryClick = null;
        clickComponentAdded = false;
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = farmerRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                Interactions interactions = store.getComponent(ref, Interactions.getComponentType());
                if (interactions == null) {
                    return;
                }
                if (primary == null) {
                    interactions.removeInteractionId(InteractionType.Primary);
                } else {
                    interactions.setInteractionId(InteractionType.Primary, primary);
                }
                if (secondary == null) {
                    interactions.removeInteractionId(InteractionType.Secondary);
                } else {
                    interactions.setInteractionId(InteractionType.Secondary, secondary);
                }
                if (added && interactions.isEmpty()) {
                    store.tryRemoveComponent(ref, Interactions.getComponentType());
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: restoring farmer mouse clicks failed: " + error);
            }
        });
    }


    // Animal right-click: entity Secondary override so a
    // morphed chicken's right-click reaches Haywire at all
    // (see field note). Handler falls back to the aim cache
    // for the station, and activation dedupes, so the sign's
    // inline Secondary firing too cannot double-start.
    private void setAnimalClicks(String animalId) {
        if (animalId == null || game.isDummy(animalId)) {
            return;
        }
        PlayerRef animalRef = playerRefOf(animalId);
        Universe universe = Universe.get();
        if (animalRef == null || universe == null) {
            return;
        }
        World world = universe.getWorld(animalRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = animalRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                Interactions interactions = store.getComponent(ref, Interactions.getComponentType());
                if (interactions == null) {
                    interactions = new Interactions();
                    store.putComponent(ref, Interactions.getComponentType(), interactions);
                    animalClickComponentAdded.add(animalId);
                }
                String secondary = interactions.getInteractionId(InteractionType.Secondary);
                animalPreviousSecondary.put(animalId,
                        HaywireTaskInteraction.TaskActivate.ID.equals(secondary) ? null : secondary);
                interactions.setInteractionId(InteractionType.Secondary,
                        HaywireTaskInteraction.TaskActivate.ID);
                log.accept("Haywire: animal right-click set for " + animalRef.getUsername()
                        + " — right-click a task sign to start working it.");
            } catch (RuntimeException error) {
                log.accept("Haywire: could not set animal right-click (" + error + ").");
            }
        });
    }

    // Put every animal's right-click back (match end /
    // shutdown safety net). Per-player form below, so an
    // animal who ESCAPES gets their normal clicks back at
    // escape time, inside the same world-thread block that
    // enters freecam — a ghost must not keep the task-sign
    // right-click for the rest of the round.
    private void restoreAnimalClicks() {
        for (String animalId : new HashSet<>(animalPreviousSecondary.keySet())) {
            restoreAnimalClicksFor(animalId);
        }
    }

    // One animal's right-click back, on their world thread.
    // Safe when they never had the override (nothing recorded)
    // or are offline (the record is dropped either way; a
    // stale override left on a saved player is swept by
    // clearStaleFarmerClicks in the lobby).
    private void restoreAnimalClicksFor(String animalId) {
        if (animalId == null || !animalPreviousSecondary.containsKey(animalId)) {
            return;
        }
        String secondary = animalPreviousSecondary.remove(animalId);
        boolean wasAdded = animalClickComponentAdded.remove(animalId);
        PlayerRef animalRef = playerRefOf(animalId);
        Universe universe = Universe.get();
        if (animalRef == null || universe == null) {
            return;
        }
        World world = universe.getWorld(animalRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = animalRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                applyRestoreAnimalClicks(ref, ref.getStore(), secondary, wasAdded);
            } catch (RuntimeException error) {
                log.accept("Haywire: restoring animal right-click failed: " + error);
            }
        });
    }

    // The restore itself, for a caller already on the world
    // thread with the entity in hand (freecam enter). Takes
    // the recorded previous Secondary off the books first, so
    // the bulk restore at match end never redoes this player.
    private void restoreAnimalClicksInBlock(String animalId,
            Ref<EntityStore> ref, Store<EntityStore> store) {
        if (animalId == null || !animalPreviousSecondary.containsKey(animalId)) {
            return;
        }
        String secondary = animalPreviousSecondary.remove(animalId);
        boolean wasAdded = animalClickComponentAdded.remove(animalId);
        applyRestoreAnimalClicks(ref, store, secondary, wasAdded);
    }

    private void applyRestoreAnimalClicks(Ref<EntityStore> ref,
            Store<EntityStore> store, String secondary, boolean wasAdded) {
        if (ref == null || store == null) {
            return;
        }
        Interactions interactions = store.getComponent(ref, Interactions.getComponentType());
        if (interactions == null) {
            return;
        }
        // Only touch Secondary if it is still Haywire's
        // override: anything else was set after us (or the
        // restore already ran) and is left exactly as found.
        if (!HaywireTaskInteraction.TaskActivate.ID.equals(
                interactions.getInteractionId(InteractionType.Secondary))) {
            return;
        }
        if (secondary == null) {
            interactions.removeInteractionId(InteractionType.Secondary);
        } else {
            interactions.setInteractionId(InteractionType.Secondary, secondary);
        }
        if (wasAdded && interactions.isEmpty()) {
            store.tryRemoveComponent(ref, Interactions.getComponentType());
        }
    }

    private void removeCarryEffects(String farmerId, String animalId) {
        // Off the farmer's hands first, wherever the animal
        // ends up next (ground, coop, lobby).
        unmountCarry(animalId);
        if (farmerId != null) {
            for (AnimalType type : AnimalType.ALL) {
                removeEffect(farmerId, carrySlowEffectId(type));
            }
            removeEffect(farmerId, STRUGGLE_SLOW_EFFECT_ID);
            stopHoldPose(farmerId);
        }
        if (animalId != null) {
            removeEffect(animalId, CARRY_FREEZE_EFFECT_ID);
        }
    }

    // HOLD POSE — the farmer's arms out in front while they
    // carry an animal (Alayna's request, live tests
    // 2026-12-10/11).
    //
    // WHY HAYWIRE SHIPS ITS OWN ANIMATION: playing the
    // vanilla "Block" set directly showed NO pose live
    // (2026-12-11). That set's idle/looping entry is the
    // ordinary held-item idle; the arms-out look while
    // holding cobblestone comes from actually holding the
    // item, and handing the farmer an item is ruled out —
    // it shows in the inventory, which Alayna rejected.
    // CarryEverything (the mod Alayna shared) proves the
    // working structure: a custom ItemPlayerAnimations set
    // with a looping carry entry (third-person, moving and
    // first-person clips), played directly on
    // AnimationSlot.Action. Haywire follows that structure
    // with its own
    // original keyframes (Server/Item/Animations/
    // Haywire_Carry.json + Common/Characters/Animations/
    // Haywire/Carry/Hold*.blockyanim — both arms pitched
    // forward and angled in, forearms bent up, so the
    // hands meet in front where the chicken rides).
    // Nothing ever enters the farmer's inventory.
    //
    // Play (or re-play) the hold pose on the farmer. Called
    // on GRABBED and then throttled to every few seconds
    // (HOLD_POSE_REPLAY_INTERVAL_MS) by carryTick while a
    // carry is active, so players who walk into view
    // mid-carry see it too and a click animation cannot
    // clear it for long — without restarting the looping
    // clip every second, which hitched the farmer's arms.
    // Safe to call for
    // a dummy farmer (no-op). A failure logs once and moves
    // on: the carry still works, just without the pose.
    private void playHoldPose(String farmerId) {
        if (farmerId == null || game.isDummy(farmerId)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (farmerId.equals(holdPoseFarmerId) && now - holdPoseLastPlayedMs < HOLD_POSE_REPLAY_INTERVAL_MS) {
            return;
        }
        PlayerRef farmerRef = playerRefOf(farmerId);
        Universe universe = Universe.get();
        if (farmerRef == null || universe == null) {
            return;
        }
        World world = universe.getWorld(farmerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        holdPoseFarmerId = farmerId;
        holdPoseLastPlayedMs = now;
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = farmerRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                if (store == null) {
                    return;
                }
                AnimationUtils.playAnimation(ref, AnimationSlot.Action,
                        HOLD_POSE_ANIMATION_SET, HOLD_POSE_ANIMATION_NAME, true, store);
                if (!holdPoseLogged) {
                    holdPoseLogged = true;
                    log.accept("Haywire: farmer hold pose playing ('" + HOLD_POSE_ANIMATION_SET
                            + "' / '" + HOLD_POSE_ANIMATION_NAME + "', no item in inventory).");
                }
            } catch (RuntimeException error) {
                if (!warnedHoldPose) {
                    warnedHoldPose = true;
                    log.accept("Haywire: could not play the farmer hold pose: " + error
                            + " — they carry without the pose.");
                }
            }
        });
    }

    // Stop the farmer's hold pose (drop, pen, break-free,
    // match end, shutdown). Safe to call when no pose is
    // playing. The farmer's inventory was never touched, so
    // there is nothing to give back — arms just return to
    // normal.
    private void stopHoldPose(String farmerId) {
        if (farmerId == null) {
            farmerId = holdPoseFarmerId;
        }
        if (farmerId == null) {
            return;
        }
        if (farmerId.equals(holdPoseFarmerId)) {
            holdPoseFarmerId = null;
            holdPoseLastPlayedMs = 0;
        }
        PlayerRef farmerRef = playerRefOf(farmerId);
        Universe universe = Universe.get();
        if (farmerRef == null || universe == null) {
            return;
        }
        World world = universe.getWorld(farmerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = farmerRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                if (store != null) {
                    AnimationUtils.stopAnimation(ref, AnimationSlot.Action, true, store);
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: could not stop the farmer hold pose: " + error);
            }
        });
    }

    // Put a dropped / broken-free dummy chicken down at the
    // farmer's feet, ONCE. While mounted, the chicken's
    // position is client-side (the mount lock) and its
    // server-side transform stays where it was grabbed — so
    // without this single placement it would snap back to
    // the grab spot on drop. This is one placement after
    // unmounting, not movement nudging: the carry itself is
    // the mount lock, and the wander after drop is the NPC's
    // own engine movement. Queued after removeCarryEffects,
    // so the unmount runs first (a Teleport component on a
    // still-mounted entity would make the engine remove the
    // mount itself). Real players need no placement: their
    // client reports their movement while riding.
    // Is anyone standing in the pen gate cell itself? Used to
    // defer closing the gate on a chicken mid-exit.
    private boolean gateCellOccupied(org.joml.Vector3d penPosition) {
        if (penPosition == null) {
            return false;
        }
        for (String animalId : game.getAnimalIds()) {
            org.joml.Vector3d position = game.isDummy(animalId)
                    ? dummySpawner.bodyPosition(animalId) : playerPosition(animalId);
            if (position != null
                    && Math.abs(position.x() - penPosition.x()) < 1.2
                    && Math.abs(position.z() - penPosition.z()) < 1.2) {
                return true;
            }
        }
        return false;
    }

    // One placement of a real player to a point in their
    // current world (pen interior on penning/containment).
    // Same Teleport-component mechanism as the farm/lobby
    // teleports; dummies are refused (DummySpawner moves them).
    private void teleportPlayerTo(String playerId, org.joml.Vector3d target) {
        if (playerId == null || game.isDummy(playerId) || target == null) {
            return;
        }
        PlayerRef playerRef = playerRefOf(playerId);
        Universe universe = Universe.get();
        if (playerRef == null || universe == null) {
            return;
        }
        World currentWorld = universe.getWorld(playerRef.getWorldUuid());
        if (currentWorld == null) {
            return;
        }
        Transform transform = new Transform(target.x(), target.y(), target.z());
        safeExecute(currentWorld, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid() || ref.getStore() == null) {
                    return;
                }
                ref.getStore().addComponent(ref, Teleport.getComponentType(),
                        Teleport.createForPlayer(currentWorld, transform));
            } catch (RuntimeException error) {
                log.accept("Haywire: could not place " + playerRef.getUsername()
                        + " inside the pen: " + error);
            }
        });
    }

    private void placeDummyAtFarmer(String farmerId, String animalId) {
        if (animalId == null || !game.isDummy(animalId)) {
            return;
        }
        org.joml.Vector3d farmerPosition = playerPosition(farmerId);
        if (farmerPosition != null) {
            dummySpawner.moveBodyTo(animalId, farmerPosition);
        }
    }

    // The farmer's base speed for the match (1.15 by default — see
    // Haywire_Farmer_Speed.json and farmer.json). Applied at
    // scramble start, removed at match end. The farmer is the
    // only player who ever wears it.
    private void applyFarmerSpeed(String farmerId) {
        applyEffect(farmerId, FARMER_SPEED_EFFECT_ID);
    }

    private void removeFarmerSpeed(String farmerId) {
        removeEffect(farmerId, FARMER_SPEED_EFFECT_ID);
    }

    // Strip every pen effect still on anyone. Called at match end
    // (onMatchEnded, as a safety net after the per-event removals)
    // and on shutdown (HaywirePlugin), so a server stop or plugin
    // reload mid-match can never leave a player frozen or slowed
    // in the lobby. The tracked set is copied first, because each
    // player's entry is cleared only after all four effects have
    // been tried for them (see removeEffect for why the set is
    // not cleared one effect at a time).
    public void releaseAllCarryEffects() {
        chickenAbilities.clearAll();
        for (String playerId : new HashSet<>(carryEffectPlayers)) {
            removeEffect(playerId, CARRY_FREEZE_EFFECT_ID);
            for (AnimalType type : AnimalType.ALL) {
                removeEffect(playerId, carrySlowEffectId(type));
            }
            removeEffect(playerId, STRUGGLE_SLOW_EFFECT_ID);
            removeEffect(playerId, FARMER_SPEED_EFFECT_ID);
            // The hold pose stops here too (match end and
            // shutdown): a farmer whose carry ended with the
            // match must get their normal arms back.
            stopHoldPose(playerId);
            carryEffectPlayers.remove(playerId);
        }
        // Sweep a hold pose playing for a farmer who is not in
        // the tracked effect set (the pose plays on GRABBED
        // independently of the carry-slow effect): nobody
        // keeps the carry pose after the match.
        stopHoldPose(holdPoseFarmerId);
        // Nobody stays riding in anyone's hands after the
        // match, and the farmer's mouse clicks go back to
        // normal (both are also handled per-event; this is
        // the match-end / shutdown safety net).
        unmountCarry(mountedAnimalId);
        restoreFarmerClicks();
        restoreAnimalClicks();
    }

    // CAMERA — locking a chicken's view into third person.
    // =======================================================
    // HOW IT WORKS (verified against the real 0.8.0 JAR,
    // December 2026 — see the research before building this):
    // Hytale lets the SERVER tell a player's client which
    // camera to use, with a packet:
    //   playerRef.getPacketHandler().writeNoCache(
    //       new SetServerCamera(view, isLocked, settings))
    // That is a plain network send, not an ECS change, so it
    // needs no world thread of its own — it is sent from inside
    // the morph/unmorph safeExecute(world, ) blocks, next to the
    // effect work, so the camera and the morph stay in step.
    //   - FORCE (at scramble, animals only): ThirdPerson,
    //     locked = true, settings = null. Locked means the
    //     player CANNOT press V to change it during the match —
    //     that is the "force" Alayna asked for, so every animal
    //     sees their chicken for the whole round. Vanilla sends
    //     exactly this packet itself when a gamemode locks a
    //     camera view (GameModeTypeState.apply in the JAR), and
    //     EntitysRealm sends camera packets the same way
    //     (its camera shake), so the send pattern is proven.
    //   - RESET (at match end and on shutdown): FirstPerson,
    //     locked = false. The unlocked prime overwrites the
    //     client's underlying view to third, so vanilla's
    //     Custom reset would leave players in third person
    //     (live, 2026-12-12). The server cannot read the
    //     client's pre-game view (no packet carries it), and
    //     a locked prime — the only true overlay/restore —
    //     breaks vanilla targeting, so targeting wins: we
    //     explicitly hand back first person, the default
    //     most players start in. A player who queued in
    //     third person ends in first and presses V. Honest
    //     tradeoff, documented in TESTING.md.
    // WHAT IT DOES NOT DO: no distance tuning — the default
    // third-person framing is used, and the camera can clip
    // through walls by default (a later piece could send a
    // ServerCameraSettings with DistanceOffsetRaycast instead
    // of null, if the framing feels wrong live). The farmer's
    // camera is never touched, and neither is a dummy's.
    // WHEN: force in the LOBBY before the farm teleport
    // (onScrambleStarted — Alayna's V-before-pad breakthrough,
    // 2026-12-12), with a retry after the morph if that packet
    // failed (morphAnimal; normally a tracker no-op), reset
    // in unmorphPlayer (even if the effect strip failed — see
    // there) and again as a safety net at match end and on
    // shutdown (resetAllCameras). A packet failure logs and
    // moves on — a camera failure must never break the match,
    // the morph, or the return teleport.

    // Lock one animal player's camera into third person.
    // Only call it with a PlayerRef that is already known to be
    // online (morphAnimal does that). Safe to call twice — the
    // second call is a no-op once the tracker says they are
    // already locked.
    // Unlocked third person AFTER teleport + morph, then the
    // caller locks after a settle — final camera sequence,
    // targeting proven live 2026-12-14 (unlockthenlock).
    // Never lock before/without this unlocked step: a locked
    // view change anchors targeting at the wrong spot.
    private void primeThirdPersonCamera(PlayerRef playerRef, String playerId) {
        if (!CameraTracker.shouldForce(playerId, false, game.isDummy(playerId))) {
            return;
        }
        if (cameraTracker.isLocked(playerId) || cameraTracker.isPrimed(playerId)) {
            return;
        }
        try {
            playerRef.getPacketHandler().writeNoCache(
                    new SetServerCamera(ClientCameraView.ThirdPerson, false, null));
            cameraTracker.markPrimed(playerId);
            log.accept("Haywire: " + playerRef.getUsername()
                    + " unlocked third person after morph (lock after settle).");
        } catch (RuntimeException error) {
            log.accept("Haywire: could not set unlocked third camera for " + playerRef.getUsername()
                    + " — lock will still apply: " + error);
        }
    }

    private void forceThirdPersonCamera(PlayerRef playerRef, String playerId) {
        if (!CameraTracker.shouldForce(playerId, false, game.isDummy(playerId))) {
            return;
        }
        if (cameraTracker.isLocked(playerId)) {
            return;
        }
        try {
            playerRef.getPacketHandler().writeNoCache(
                    new SetServerCamera(ClientCameraView.ThirdPerson, true, null));
            cameraTracker.markLocked(playerId);
            log.accept("Haywire: " + playerRef.getUsername()
                    + " is now in third person (locked for the match).");
        } catch (RuntimeException error) {
            // A camera failure must never break the match: the
            // player stays a chicken in first person, and the
            // game goes on. The tracker stays unlocked, so a
            // later reset will not try to undo a lock that
            // never happened.
            log.accept("Haywire: could not lock the camera for " + playerRef.getUsername()
                    + " — they stay in first person this match: " + error);
        }
    }

    // Hand camera back: explicit unlocked LobbyReturnCameraView
    // (camera.json, default third) regardless of in-game view.
    // V works immediately after.
    public void applyLobbyReturnCamera(PlayerRef playerRef, String playerId) {
        boolean third = config.lobbyReturnThirdPerson();
        try {
            playerRef.getPacketHandler().writeNoCache(new SetServerCamera(
                    third ? ClientCameraView.ThirdPerson : ClientCameraView.FirstPerson,
                    false, null));
            cameraTracker.markUnlocked(playerId);
            log.accept("Haywire: " + playerRef.getUsername() + "'s camera set to "
                    + (third ? "third" : "first") + " person for the lobby (unlocked, V works).");
        } catch (RuntimeException error) {
            log.accept("Haywire: could not set lobby return camera for "
                    + playerRef.getUsername() + ": " + error);
        }
    }

    // Reset one player's camera by id: look them up, and if they
    // are online send the reset packet directly (a network send,
    // not an ECS change, so no world thread is needed). Used by
    // resetAllCameras. An offline player is dropped from the
    // tracker — on rejoin, their camera starts in its default
    // view, so there is nothing left to reset.
    private void resetCameraPlayer(String playerId) {
        if (playerId == null || (!cameraTracker.isLocked(playerId)
                && !cameraTracker.isPrimed(playerId))) {
            return;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(playerId);
        } catch (IllegalArgumentException notAUuid) {
            cameraTracker.markUnlocked(playerId);
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        PlayerRef playerRef = universe.getPlayer(uuid);
        if (playerRef == null) {
            cameraTracker.markUnlocked(playerId);
            return;
        }
        applyLobbyReturnCamera(playerRef, playerId);
    }

    // Reset every camera that is still locked. Called at match
    // end (onMatchEnded, as a safety net after the unmorphs —
    // a camera locked for a player the unmorph list missed is
    // still caught here) and on shutdown (HaywirePlugin), so a
    // server stop or plugin reload mid-match can never leave a
    // player locked in third person in the lobby.
    public void resetAllCameras() {
        for (String playerId : cameraTracker.resetSnapshot()) {
            resetCameraPlayer(playerId);
        }
    }

    // ESCAPED FREECAM — ghost spectate after escaping.
    // =======================================================
    // HOW IT WORKS (verified against the real 0.8.2 JAR,
    // 2026-12-16): Hytale's protocol GameMode only has
    // Adventure/Creative, but a custom gamemode TYPE asset
    // (Server/Entity/GameMode/Haywire/Haywire_Escaped.json)
    // layers flying, no-clip, invulnerable, intangible,
    // inventory/emote/item-drop/trigger blocks off, all
    // interactions overridden, and a ghost entity effect on
    // top of the player's normal mode. GameModeTypes.enter /
    // exit / getCurrentTypeId / isValidType drive it.
    // Spectator is deliberately FALSE in the asset: the
    // vanilla Spectator flag hides the player from
    // non-spectators and attaches a follow camera, and
    // Alayna wants the opposite — a visible, slightly
    // transparent ghost everyone can see, flying freely.
    // The transparency is the effect's ModelVFX opacity
    // (0.55, static asset value). Whether AlphaTransparency
    // + Loop + duration 0 holds a steady opacity is
    // UNVERIFIED live; if the ghost renders solid or
    // flickers, flip LoopOption/SwitchTo in the ModelVFX
    // asset (see its $Comment).
    // RULES (FreecamTracker): real escaped animals only —
    // never the farmer, never a dummy. Enter refuses while
    // ANY other type is active and never exits a type
    // Haywire did not apply. Exit at match end, shutdown,
    // scramble start (stale), and lobby stale cleanup, so
    // nobody ghosts into the lobby or the next match. The
    // type persists on a saved player across disconnect:
    // reconnect re-enters (idempotent), and if the match
    // ended while they were offline, lobby cleanup exits it
    // when they next appear there.
    // FALLBACK: if the asset is missing, another type
    // blocks, or the engine refuses, the player still gets
    // unmorphed with an unlocked camera and normal movement
    // (the pre-freecam spectate) — never stuck as a locked
    // chicken outside the gate.

    // Enter escaped freecam for one real escaped animal.
    // justEscaped picks the chat wording (escape moment vs
    // reconnect). Retries briefly while a reconnect transfer
    // is still landing the player in the farm copy.
    private void enterFreecamSpectate(String playerId, boolean justEscaped) {
        enterFreecamSpectate(playerId, justEscaped, 0);
    }

    private void enterFreecamSpectate(String playerId, boolean justEscaped, int attempt) {
        if (!FreecamTracker.shouldFreecam(playerId,
                playerId != null && playerId.equals(game.getFarmerId()),
                game.isDummy(playerId),
                playerId != null && game.getPenManager().isEscaped(playerId))) {
            return;
        }
        if (freecamTracker.isInFreecam(playerId)) {
            return; // already ghosting; enter is idempotent
        }
        MatchSession session = game.getSession();
        World copy = farmWorld();
        if (session == null || copy == null || game.getState() != GameState.PLAYING) {
            return;
        }
        long gen = session.generation();
        PlayerRef playerRef = playerRefOf(playerId);
        Universe universe = Universe.get();
        if (playerRef == null || universe == null) {
            return; // offline: reconnect poll re-enters them
        }
        World playerWorld = universe.getWorld(playerRef.getWorldUuid());
        if (playerWorld == null || !playerWorld.getName().equals(copy.getName())) {
            // Still transferring into the copy (reconnect), or
            // somehow elsewhere: wait a beat and try again,
            // generation/state re-checked on every attempt so
            // a retry can never land in the lobby or a later
            // match. Give up loudly after ~5 seconds; the
            // player spectates with normal movement meanwhile
            // and a disconnect/reconnect re-runs this.
            if (attempt < 10) {
                java.util.concurrent.CompletableFuture.delayedExecutor(
                        500, java.util.concurrent.TimeUnit.MILLISECONDS).execute(
                        () -> enterFreecamSpectate(playerId, justEscaped, attempt + 1));
            } else {
                log.accept("Haywire: escaped player " + playerRef.getUsername()
                        + " never arrived in the farm copy — freecam not entered; "
                        + "they spectate with normal movement.");
            }
            return;
        }
        safeExecute(copy, () -> {
            try {
                // Re-validate inside the block: the match may
                // have ended (last free animal escaping ends
                // it right after this event) or moved on while
                // this was queued. A stale enter must never
                // ghost someone in the lobby or a new match.
                if (!sessionLive(gen) || game.getState() != GameState.PLAYING
                        || !game.getPenManager().isEscaped(playerId)
                        || playerId.equals(game.getFarmerId())
                        || game.isDummy(playerId)
                        || freecamTracker.isInFreecam(playerId)) {
                    return;
                }
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid() || ref.getStore() == null) {
                    if (attempt < 10) {
                        java.util.concurrent.CompletableFuture.delayedExecutor(
                                500, java.util.concurrent.TimeUnit.MILLISECONDS).execute(
                                () -> enterFreecamSpectate(playerId, justEscaped, attempt + 1));
                    }
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                if (!GameModeTypes.isValidType(ESCAPED_GAMEMODE_ID)) {
                    // enter() THROWS on a missing asset, so this
                    // check is what keeps a bad pack graceful.
                    if (!warnedMissingEscapedType) {
                        warnedMissingEscapedType = true;
                        log.accept("Haywire: the escaped gamemode type '"
                                + ESCAPED_GAMEMODE_ID + "' is missing/invalid — escaped "
                                + "players spectate with normal movement. Check "
                                + "Server/Entity/GameMode/Haywire/"
                                + ESCAPED_GAMEMODE_ID + ".json in the plugin jar.");
                    }
                    fallbackSpectate(playerRef, playerId, ref, store, justEscaped);
                    return;
                }
                String currentType = GameModeTypes.getCurrentTypeId(ref, store);
                FreecamTracker.EnterDecision decision =
                        FreecamTracker.decideEnter(currentType, ESCAPED_GAMEMODE_ID);
                if (decision == FreecamTracker.EnterDecision.BLOCKED_BY_OTHER) {
                    // Never exit a type Haywire did not apply.
                    log.accept("Haywire: " + playerRef.getUsername()
                            + " escaped but is in gamemode type '" + currentType
                            + "' — freecam not entered and that type left alone; "
                            + "spectating with normal movement.");
                    fallbackSpectate(playerRef, playerId, ref, store, justEscaped);
                    return;
                }
                // Morph off, normal clicks back, aim/hold/prompts
                // cleared — all in this same block, before the
                // type goes on, so the ghost is human-shaped
                // and cannot work a station or rescue.
                stripMorphInBlock(playerRef, playerId, ref, store);
                restoreAnimalClicksInBlock(playerId, ref, store);
                clearAimFor(playerId);
                holdingRescue.remove(playerId);
                vanillaHints.restore(playerRef);
                hideHudPrompt(playerRef);
                boolean entered = decision == FreecamTracker.EnterDecision.ALREADY_OURS
                        || GameModeTypes.enter(ref, store, ESCAPED_GAMEMODE_ID);
                if (!entered) {
                    log.accept("Haywire: the engine refused freecam for "
                            + playerRef.getUsername()
                            + " (already in a type, dead, or cancelled) — "
                            + "spectating with normal movement.");
                    fallbackSpectate(playerRef, playerId, ref, store, justEscaped);
                    return;
                }
                freecamTracker.markEntered(playerId);
                applyFreecamCamera(playerRef, playerId);
                log.accept("Haywire: " + playerRef.getUsername()
                        + " is now an escaped ghost in freecam"
                        + (decision == FreecamTracker.EnterDecision.ALREADY_OURS
                                ? " (type was already active — reconnect)" : "") + ".");
                sendChat(playerRef, (justEscaped
                        ? "Haywire: you escaped! You are a ghost now — "
                        : "Haywire: back to spectating as a ghost — ")
                        + "fly around and watch the rest of the round. "
                        + "Use your fly controls (WASD to move, jump/sneak for up/down, "
                        + "through walls too). V changes camera.");
            } catch (RuntimeException error) {
                log.accept("Haywire: entering freecam for " + playerRef.getUsername()
                        + " failed: " + error
                        + " — spectating with normal movement.");
                try {
                    Ref<EntityStore> ref = playerRef.getReference();
                    if (ref != null && ref.isValid() && ref.getStore() != null) {
                        fallbackSpectate(playerRef, playerId, ref, ref.getStore(), justEscaped);
                    }
                } catch (RuntimeException ignored) {
                    // Fallback failed too; match end / lobby
                    // cleanup still unmorph and reset camera.
                }
            }
        });
    }

    // Pre-freecam spectate: morph off, clicks back, unlocked
    // lobby-return camera, normal movement. Used whenever the
    // ghost type cannot go on, so an escaped player is never
    // stuck as a camera-locked chicken outside the gate.
    private void fallbackSpectate(PlayerRef playerRef, String playerId,
            Ref<EntityStore> ref, Store<EntityStore> store, boolean justEscaped) {
        stripMorphInBlock(playerRef, playerId, ref, store);
        restoreAnimalClicksInBlock(playerId, ref, store);
        clearAimFor(playerId);
        holdingRescue.remove(playerId);
        vanillaHints.restore(playerRef);
        hideHudPrompt(playerRef);
        applyLobbyReturnCamera(playerRef, playerId);
        sendChat(playerRef, (justEscaped ? "Haywire: you escaped! " : "Haywire: ")
                + "Spectating with normal movement — V changes camera.");
    }

    // Morph effect off for a caller already on the world
    // thread (freecam enter / fallback). Same strip as
    // unmorphPlayer, without its own safeExecute hop, so the
    // morph and the gamemode type change in one block.
    private void stripMorphInBlock(PlayerRef playerRef, String playerId,
            Ref<EntityStore> ref, Store<EntityStore> store) {
        try {
            for (AnimalType type : AnimalType.ALL) {
                if (removeEffectFromEntity(ref, store, type.morphEffectId())) {
                    log.accept("Haywire: " + playerRef.getUsername() + " is human again.");
                }
            }
        } catch (RuntimeException error) {
            log.accept("Haywire: could not unmorph " + playerRef.getUsername()
                    + " for freecam: " + error);
        }
        morphTracker.markUnmorphed(playerId);
    }

    // One effect off one entity, caller on the world thread.
    // True when an effect was actually removed. A missing
    // asset / controller / effect is a quiet false.
    private boolean removeEffectFromEntity(Ref<EntityStore> ref,
            Store<EntityStore> store, String effectId) {
        if (ref == null || store == null || effectId == null) {
            return false;
        }
        EffectControllerComponent effects = store.getComponent(ref,
                EffectControllerComponent.getComponentType());
        if (effects == null) {
            return false;
        }
        int index = EntityEffect.getAssetMap().getIndex(effectId);
        if (index == Integer.MIN_VALUE || !effects.hasEffect(index)) {
            return false;
        }
        effects.removeEffect(ref, index, store);
        return true;
    }

    // Explicit unlocked third person for the ghost, so they
    // can SEE their transparent self; V works immediately.
    // Deliberately not the lobby-return view setting: that
    // may be first person, which hides the ghost entirely.
    private void applyFreecamCamera(PlayerRef playerRef, String playerId) {
        try {
            playerRef.getPacketHandler().writeNoCache(
                    new SetServerCamera(ClientCameraView.ThirdPerson, false, null));
            cameraTracker.markUnlocked(playerId);
            log.accept("Haywire: " + playerRef.getUsername()
                    + "'s camera set to third person for freecam (unlocked, V works).");
        } catch (RuntimeException error) {
            log.accept("Haywire: could not set freecam camera for "
                    + playerRef.getUsername() + ": " + error);
        }
    }

    // Forget one player's aim/prompt state (escape, freecam):
    // a ghost points at nothing Haywire cares about, and a
    // stale aiming entry must never let them rescue, open a
    // gate, or keep a prompt on screen. Damage meter stays —
    // spectating the meter is the point.
    private void clearAimFor(String playerId) {
        aimingStation.remove(playerId);
        aimingGate.remove(playerId);
        aimingExitGate.remove(playerId);
        aimingAnimal.remove(playerId);
        aimPromptShown.remove(playerId);
        approachShown.remove(playerId);
        taskBarShown.remove(playerId);
        rescueBarShown.remove(playerId);
        exitBarShown.remove(playerId);
        PlayerRef playerRef = playerRefOf(playerId);
        if (playerRef != null) {
            withHud(playerRef, hud -> {
                hud.hideAimPrompt();
                hud.hideApproach();
                hud.hideTaskBar();
                hud.hideRescueBar();
            });
        }
    }

    // Exit freecam for one player: only when the engine says
    // they are in Haywire's own type. The ghost effect is
    // stripped by hand afterwards as a safety net (exiting
    // the type should already remove it). Offline players
    // just drop off the tracker — the type persists on their
    // saved player and reconnect / lobby cleanup re-checks
    // the engine directly, so nothing is lost.
    private void exitFreecam(String playerId, String reason) {
        if (playerId == null) {
            return;
        }
        PlayerRef playerRef = playerRefOf(playerId);
        Universe universe = Universe.get();
        if (playerRef == null || universe == null) {
            freecamTracker.markExited(playerId);
            return;
        }
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            freecamTracker.markExited(playerId);
            return;
        }
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid() || ref.getStore() == null) {
                    freecamTracker.markExited(playerId);
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                String currentType = GameModeTypes.getCurrentTypeId(ref, store);
                if (FreecamTracker.mayExit(currentType, ESCAPED_GAMEMODE_ID)) {
                    GameModeTypes.exit(ref, store);
                    log.accept("Haywire: " + playerRef.getUsername()
                            + " left escaped freecam (" + reason + ").");
                } else if (currentType != null && !currentType.isBlank()) {
                    log.accept("Haywire: " + playerRef.getUsername()
                            + " is in gamemode type '" + currentType + "', not '"
                            + ESCAPED_GAMEMODE_ID + "' — left alone (" + reason + ").");
                }
                // Safety net: our ghost effect never outlives
                // the exit, even if the type was already gone.
                removeEffectFromEntity(ref, store, ESCAPED_GHOST_EFFECT_ID);
            } catch (RuntimeException error) {
                log.accept("Haywire: exiting freecam for " + playerRef.getUsername()
                        + " failed (" + reason + "): " + error
                        + " — lobby stale cleanup will retry.");
            } finally {
                freecamTracker.markExited(playerId);
            }
        });
    }

    // Exit every tracked ghost. Match end (before clicks /
    // unmorph / return teleport), shutdown, and scramble
    // start (a stale ghost from a crashed match must never
    // start the next round flying through walls).
    public void exitAllFreecam(String reason) {
        for (String playerId : freecamTracker.freecamSnapshot()) {
            try {
                exitFreecam(playerId, reason);
            } catch (RuntimeException error) {
                log.accept("Haywire: freecam exit for " + playerId
                        + " failed (" + reason + "): " + error);
                freecamTracker.markExited(playerId);
            }
        }
    }

    // Clear a STALE Haywire_Escaped type in the lobby, the
    // freecam twin of clearStaleFarmerClicks: the type
    // persists on a saved player, so a crash, a relog, or a
    // match that ended while they were offline can leave
    // someone ghosting around the pads — flying, no-clip,
    // transparent, inventory locked. Only Haywire's own type
    // (and ghost effect) is removed; anything else is left
    // exactly as found. Called from pollPads (LOBBY only, so
    // never during a live escaped spectate), once per player
    // per lobby session.
    private void clearStaleFreecam(PlayerRef playerRef) {
        if (playerRef == null) {
            return;
        }
        String playerId = playerRef.getUuid().toString();
        if (ownedElsewhere.test(playerId)) {
            return; // another match's live ghost — never stale to us
        }
        if (freecamTracker.isInFreecam(playerId)
                && game.getState() == GameState.PLAYING
                && game.getPenManager().isEscaped(playerId)) {
            return; // live ghost, not stale (defensive; pollPads is LOBBY-only)
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            return;
        }
        safeExecute(world, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid() || ref.getStore() == null) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                String currentType = GameModeTypes.getCurrentTypeId(ref, store);
                boolean cleared = false;
                if (FreecamTracker.mayExit(currentType, ESCAPED_GAMEMODE_ID)) {
                    GameModeTypes.exit(ref, store);
                    cleared = true;
                }
                if (removeEffectFromEntity(ref, store, ESCAPED_GHOST_EFFECT_ID)) {
                    cleared = true;
                }
                if (cleared) {
                    freecamTracker.markExited(playerId);
                    applyLobbyReturnCamera(playerRef, playerId);
                    log.accept("Haywire: cleared a stale escaped-freecam type from "
                            + playerRef.getUsername() + " in the lobby — "
                            + "normal movement and camera restored.");
                    sendChat(playerRef, "Haywire: your escaped-ghost freecam from "
                            + "the last match was cleared — you are back to normal.");
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: clearing stale freecam failed: " + error);
            }
        });
    }

    // Every Haywire effect that must never be worn in the
    // lobby. Pure list (no world code) so the harness can
    // assert the freeze/morph/ghost ids stay covered.
    public static List<String> staleLobbyEffectIds() {
        List<String> ids = new ArrayList<>();
        ids.add(CARRY_FREEZE_EFFECT_ID);
        for (AnimalType type : AnimalType.ALL) {
            ids.add(carrySlowEffectId(type));
            ids.add(type.morphEffectId());
        }
        ids.add(STRUGGLE_SLOW_EFFECT_ID);
        ids.add(FARMER_SPEED_EFFECT_ID);
        ids.add(ESCAPED_GHOST_EFFECT_ID);
        return ids;
    }

    // Lobby-entry stale-effect check (Alayna, 2026-12-26:
    // only when entering the world, never a per-second poll).
    // PlayerReadyEvent fires on join and on every world
    // transfer, so this covers fresh launch frozen at spawn
    // and return-to-lobby alike. A still-loading join can have
    // no valid ref/world yet, so retry a bounded few times
    // (0ms / 500ms / 1500ms) then stop — no standing poll.
    // Match-owned players are skipped inside the check, so
    // reconnect into a live match/end screen keeps its freeze.
    // Bounded loading retries only: initial check plus these
    // delays, then stop. Pure for harness.
    public static List<Long> lobbyEntryRetryDelaysMs() {
        return List.of(500L, 1000L);
    }

    // Selector props need a longer bounded window than the
    // stale-effect check: while the only player is in the
    // template EDIT world (or a match copy) the lobby chunk
    // unloads and the non-persistent props are dropped, and
    // the return transfer + lobby chunk reload can take
    // longer than 1.5s — Alayna returned from instance edit
    // to an empty lobby (2026-12-28). Checks at entry, then
    // +0.5s/+1.5s/+3.5s/+6.5s, then stop: still entry-only,
    // never a standing poll, and each check is the idempotent
    // global ensure (reservations stop duplicates; a body
    // spawned into a still-loading chunk that got dropped is
    // detected vanished and respawned by a later check).
    // Pure for harness.
    public static List<Long> selectorEntryRetryDelaysMs() {
        return List.of(500L, 1000L, 2000L, 3000L, 5000L);
    }

    public void onLobbyEntryCheck(PlayerRef playerRef) {
        // PlayerReady also fires on transfer INTO the farm
        // copy: a match roster player arriving there needs
        // invulnerability re-asserted (lost in transfer).
        if (playerRef != null) {
            String pid = playerRef.getUuid().toString();
            GameState st = game.getState();
            if ((pid.equals(game.getFarmerId())
                    || game.getAnimalIds().contains(pid))
                    && (st == GameState.SCRAMBLE || st == GameState.PLAYING
                            || st == GameState.END_SCREEN)) {
                ensureMatchInvulnerable(pid);
            }
        }
        // Reconnect (or transfer back) into the lobby while the
        // big lobby number should be showing for this queued
        // player: their client may have lost the HUD, so add it
        // fresh — showHud applies the desired countdown. Lobby
        // world only, and never for a match-owned player (their
        // own bridge owns their HUD).
        if (playerRef != null
                && countdownDesired.containsKey(playerRef.getUuid().toString())
                && !ownedElsewhere.test(playerRef.getUuid().toString())) {
            Universe universe = Universe.get();
            World lobbyWorld = resolveLobbyWorld(config, log);
            World world = universe == null ? null
                    : universe.getWorld(playerRef.getWorldUuid());
            if (lobbyWorld != null && world != null
                    && world.getName().equals(lobbyWorld.getName())) {
                showHud(playerRef);
            }
        }
        attemptLobbyEntryCheck(playerRef, 0);
        attemptEntryGameMode(playerRef, 0);
        // Selector props share the entry-only lifecycle: spawn/
        // verify/idle-reassert when someone enters the lobby,
        // never on a poll. Bounded retries ride the same loading
        // window as the stale-effect check.
        attemptSelectorEntry(playerRef, 0);
    }

    // Entry gamemode/map with the same bounded loading
    // retries as the stale-effect check: PlayerReady can
    // fire before the world/ref is readable. Entry-only,
    // never a poll; match-owned players stop at once.
    private void attemptEntryGameMode(PlayerRef playerRef, int attempt) {
        if (playerRef == null
                || ownedElsewhere.test(playerRef.getUuid().toString())) {
            return;
        }
        Universe universe = Universe.get();
        World world = universe == null ? null
                : universe.getWorld(playerRef.getWorldUuid());
        Ref<EntityStore> ref = playerRef.getReference();
        if (world != null && ref != null && ref.isValid()
                && ref.getStore() != null) {
            applyEntryGameMode(playerRef);
            return;
        }
        List<Long> retries = lobbyEntryRetryDelaysMs();
        if (attempt >= retries.size()) return;
        java.util.concurrent.CompletableFuture.delayedExecutor(
                retries.get(attempt), java.util.concurrent.TimeUnit.MILLISECONDS)
                .execute(() -> attemptEntryGameMode(playerRef, attempt + 1));
    }

    private void attemptSelectorEntry(PlayerRef playerRef, int attempt) {
        if (playerRef == null) return;
        World lobbyWorld = resolveLobbyWorld(config, log);
        Universe universe = Universe.get();
        World world = universe == null ? null
                : universe.getWorld(playerRef.getWorldUuid());
        if (lobbyWorld != null && world != null
                && world.getName().equals(lobbyWorld.getName())) {
            selectorProps.ensureOnLobbyEntry();
        }
        // Bounded retries even when the first check sees another
        // world: on return-from-match the ready event can fire
        // while the player's world still reads as the farm copy,
        // and no second ready fires after the transfer lands —
        // selectors then never respawned after a match (Alayna
        // 2026-12-26). Retrying the idempotent global check a
        // bounded few times covers the transfer window; it is
        // still entry-only, never a standing poll, and the
        // shared manager's reservations stop duplicates however
        // many players enter at once. The selector window is
        // longer than the stale-effect one (see
        // selectorEntryRetryDelaysMs): return from the template
        // editor outlasted the old 1.5s and the props, dropped
        // when the lobby chunk unloaded, never came back.
        List<Long> retries = selectorEntryRetryDelaysMs();
        if (attempt >= retries.size()) return;
        java.util.concurrent.CompletableFuture.delayedExecutor(
                retries.get(attempt), java.util.concurrent.TimeUnit.MILLISECONDS)
                .execute(() -> attemptSelectorEntry(playerRef, attempt + 1));
    }

    private void attemptLobbyEntryCheck(PlayerRef playerRef, int attempt) {
        if (playerRef == null) return;
        World lobbyWorld = resolveLobbyWorld(config, log);
        boolean checked = lobbyWorld != null
                && clearStaleHaywireEffects(playerRef, lobbyWorld.getName());
        List<Long> retries = lobbyEntryRetryDelaysMs();
        if (checked || attempt >= retries.size()) return;
        long delay = retries.get(attempt);
        java.util.concurrent.CompletableFuture.delayedExecutor(
                delay, java.util.concurrent.TimeUnit.MILLISECONDS)
                .execute(() -> attemptLobbyEntryCheck(playerRef, attempt + 1));
    }

    // Clear STALE Haywire effects from a lobby player (see
    // onLobbyEntryCheck). Lobby world only, so the instance
    // spike's deliberate morph in its farm copy is never
    // stripped, and match-owned players never reach here
    // (pollPads skips them; a reconnect into a live match or
    // end screen keeps its freeze until that match returns
    // them). Only Haywire's own effect ids are removed.
    // Returns true once the check has actually run (or the
    // player is match-owned / in another world, where a later
    // lobby entry will fire its own check); false only when
    // still loading, so the caller may retry bounded times.
    private boolean clearStaleHaywireEffects(PlayerRef playerRef, String lobbyWorldName) {
        if (playerRef == null) {
            return true;
        }
        String playerId = playerRef.getUuid().toString();
        if (ownedElsewhere.test(playerId)) {
            return true;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return false;
        }
        World world = universe.getWorld(playerRef.getWorldUuid());
        if (world == null) {
            return false;
        }
        if (!world.getName().equals(lobbyWorldName)) {
            return true;
        }
        // Confirmed back in the lobby and not match-owned:
        // any match block-edit lock is released (operator
        // building rules apply again from here).
        lobbyArrivalHandler.accept(playerId);
        Ref<EntityStore> entryRef = playerRef.getReference();
        if (entryRef == null || !entryRef.isValid() || entryRef.getStore() == null) {
            return false;
        }
        safeExecute(world, () -> {
            // Lobby is normal movement: vaulting back ON for
            // anyone not owned by a match, even if no stale
            // effect needed clearing (the disabled feature is
            // client state, not an effect, so the effect sweep
            // below would never see it).
            applyVaulting(playerId, true, "lobby");
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid() || ref.getStore() == null) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                List<String> cleared = new ArrayList<>();
                for (String effectId : staleLobbyEffectIds()) {
                    if (removeEffectFromEntity(ref, store, effectId)) {
                        cleared.add(effectId);
                    }
                }
                if (!cleared.isEmpty()) {
                    morphTracker.markUnmorphed(playerId);
                    carryEffectPlayers.remove(playerId);
                    // The freeze's Stun wash / end-screen shot
                    // may still be on the client: explicit
                    // unlocked lobby-return view clears it and
                    // V works at once.
                    applyLobbyReturnCamera(playerRef, playerId);
                    hideHud(playerId);
                    // Console log only, no player chat
                    // (Alayna, 2026-12-26: don't spam
                    // non-opped players with this).
                    log.accept("Haywire: cleared stale Haywire effect(s) " + cleared
                            + " from " + playerRef.getUsername()
                            + " in the lobby — movement and camera restored.");
                }
            } catch (RuntimeException error) {
                log.accept("Haywire: clearing stale Haywire effects failed: " + error);
            }
        });
        return true;
    }

    // Stale-freecam sweep over everyone online (scramble
    // start): tracked ghosts are exitAllFreecam's job; this
    // catches the untracked type persisted on a saved player.
    private void sweepStaleFreecamOnline() {
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        for (PlayerRef playerRef : universe.getPlayers()) {
            if (playerRef != null) {
                clearStaleFreecam(playerRef);
            }
        }
    }

    // The match ended: despawn every dummy body, forget the pads,
    // and send every REAL player back to the lobby return point, so
    // nobody is left standing on the farm. This is the version
    // HaywireGame calls — it passes the match's players along, so
    // the list is captured before endMatch clears it (see
    // MatchListener). Dummies are skipped: there is no real player
    // behind a dummy id to teleport. Nobody is re-queued on return:
    // the return point must not be on a pad (see GameConfig), and
    // the lobby queue was already cleared by endMatch.
    // =======================================================
    // END SCREEN RECAP (Alayna, 2026-12-16)
    // Fixed farm shot per winner + ranked points + own
    // breakdown, 90s in the farm copy, F skips individually
    // after 5s. V1 is text + shot only; final version dresses
    // the scene (player cosmetics/animals, smoke/fire
    // particles) around this same shot system, and the intro
    // splash reuses it with a moving camera.
    // =======================================================

    @Override
    public void onEndScreenStarted(String reason, String farmerId, List<String> animalIds,
                                   List<String> dummyIds, boolean animalsWon,
                                   List<PointsLedger.Breakdown> ranked) {
        endScreenAnimalsWon = animalsWon;
        endScreenRanked = ranked == null ? List.of() : List.copyOf(ranked);
        endScreenReturned.clear();
        // Land ghosts, drop any carry, restore clicks: the
        // recap is watching, not playing. Morphs come off so
        // nobody watches as a locked chicken; dummy bodies
        // stay in the scene (penned chickens in the shot).
        exitAllFreecam("end screen");
        if (mountedAnimalId != null) unmountCarry(mountedAnimalId);
        releaseAllCarryEffects();
        // Freeze real bodies in the composed shot; removed
        // on individual skip and by releaseAllCarryEffects
        // at finish/shutdown.
        if (farmerId != null && (dummyIds == null || !dummyIds.contains(farmerId))) {
            applyEffect(farmerId, CARRY_FREEZE_EFFECT_ID);
        }
        if (animalIds != null) {
            for (String animalId : animalIds) {
                if (dummyIds == null || !dummyIds.contains(animalId)) {
                    applyEffect(animalId, CARRY_FREEZE_EFFECT_ID);
                }
            }
        }
        restoreFarmerClicks();
        restoreAnimalClicks();
        holdingRescue.clear();
        clearAimState();
        vanillaHints.restoreAll();
        for (String playerId : morphTracker.toUnmorph(farmerId, animalIds)) {
            unmorphPlayer(playerId);
        }
        String title = animalsWon ? config.endScreenAnimalsWinText
                : config.endScreenFarmerWinText;
        GameConfig.EndScreenShot shot = config.endScreenShot(animalsWon);
        if (shot == null) {
            log.accept("Haywire: end screen " + (animalsWon ? "animals-win" : "farmer-win")
                    + " shot is NOT SET — recap shows text over current view. Set it in the "
                    + "template editor: /haywireendscreen set --winner="
                    + (animalsWon ? "animals" : "farmer"));
        }
        Set<String> players = new LinkedHashSet<>();
        if (farmerId != null) players.add(farmerId);
        if (animalIds != null) players.addAll(animalIds);
        for (String playerId : players) {
            if (dummyIds != null && dummyIds.contains(playerId)) continue;
            PlayerRef ref = playerRefOf(playerId);
            if (ref == null) continue;
            sendChat(ref, "Haywire: " + title);
            for (String line : endScreenRankedLines()) {
                sendChat(ref, "Haywire: " + line);
            }
            sendChat(ref, "Haywire: your points — " + endScreenBreakdownLine(playerId));
            if (shot == null) {
                sendChat(ref, "Haywire: (end screen camera shot not set yet — "
                        + "operator can set it in the template editor)");
            }
            showEndScreenFor(playerId);
        }
    }

    @Override
    public void onEndScreenTick(int secondsRemaining, boolean skipAvailable) {
        String hint = endScreenSkipHint(secondsRemaining, skipAvailable);
        for (PlayerRef ref : matchPlayerRefs()) {
            if (endScreenReturned.contains(ref.getUuid().toString())) continue;
            withHud(ref, hud -> hud.updateEndScreenSkip(hint));
        }
    }

    private String endScreenSkipHint(int secondsRemaining, boolean skipAvailable) {
        if (skipAvailable) {
            return "Press F to return to the lobby  (" + secondsRemaining + "s)";
        }
        int wait = Math.max(0, config.endScreenSkipAfterSeconds
                - game.getEndScreenElapsedSeconds());
        return "Returning to the lobby in " + secondsRemaining
                + "s — F to skip in " + wait + "s";
    }

    private List<String> endScreenRankedLines() {
        List<String> lines = new ArrayList<>();
        int rank = 1;
        for (PointsLedger.Breakdown row : endScreenRanked) {
            String name = playerName(row.playerId());
            if (row.playerId().startsWith("dummy-") || game.isDummy(row.playerId())) {
                name = name + " (dummy)";
            }
            String role = row.playerId().equals(game.getFarmerId()) ? "Farmer"
                    : game.animalTypeOf(row.playerId()).displayName();
            lines.add(rank + ". " + name + " (" + role + ") — " + row.total() + " points");
            rank++;
        }
        return lines;
    }

    private String endScreenBreakdownLine(String playerId) {
        PointsLedger.Breakdown mine = null;
        for (PointsLedger.Breakdown row : endScreenRanked) {
            if (row.playerId().equals(playerId)) mine = row;
        }
        if (mine == null) return "0 points";
        StringBuilder line = new StringBuilder();
        for (PointsLedger.Category category : PointsLedger.Category.values()) {
            int value = mine.of(category);
            if (value != 0) {
                if (line.length() > 0) line.append("  ·  ");
                line.append(category.label).append(" +").append(value);
            }
        }
        if (line.length() == 0) line.append("no points this match");
        line.append("  =  ").append(mine.total()).append(" points");
        return line.toString();
    }

    // Show shot + recap HUD to one player (start + reconnect).
    private void showEndScreenFor(String playerId) {
        PlayerRef ref = playerRefOf(playerId);
        if (ref == null) return;
        // Reconnect during the recap: the lobby stale-effect
        // sweep never touches match-owned players, but a body
        // saved without the freeze (disconnect before it was
        // applied) must still hold still for the shot. Applying
        // an effect already worn is a no-op (Ignore overlap).
        applyEffect(playerId, CARRY_FREEZE_EFFECT_ID);
        GameConfig.EndScreenShot shot = config.endScreenShot(endScreenAnimalsWon);
        if (shot != null) {
            applyEndScreenShot(ref, shot);
        }
        String title = endScreenAnimalsWon ? config.endScreenAnimalsWinText
                : config.endScreenFarmerWinText;
        List<String> lines = endScreenRankedLines();
        String breakdown = "Your points: " + endScreenBreakdownLine(playerId);
        String hint = endScreenSkipHint(game.getStageSecondsRemaining(),
                game.isEndScreenSkipAvailable());
        withHud(ref, hud -> {
            hud.hideGameplayForEndScreen();
            hud.showEndScreen(title, lines, breakdown, hint);
        });
    }

    // Fixed camera: Custom view, locked, custom position +
    // rotation, detached from the player, no reticle/cursor,
    // movement frozen. Body stays where the match ended;
    // chat still works. Unverified live until Alayna tests:
    // exact framing/eye height is what preview is for.
    public void applyEndScreenShot(PlayerRef playerRef, GameConfig.EndScreenShot shot) {
        try {
            com.hypixel.hytale.protocol.ServerCameraSettings settings =
                    new com.hypixel.hytale.protocol.ServerCameraSettings();
            settings.positionType = com.hypixel.hytale.protocol.PositionType.Custom;
            settings.position = new com.hypixel.hytale.protocol.Position(
                    shot.position().x(), shot.position().y(), shot.position().z());
            settings.rotationType = com.hypixel.hytale.protocol.RotationType.Custom;
            settings.rotation = new com.hypixel.hytale.protocol.Direction(
                    (float) shot.yawRadians(), (float) shot.pitchRadians(), 0.0f);
            settings.attachedToType = com.hypixel.hytale.protocol.AttachedToType.None;
            settings.followAttachedEntity = false;
            settings.eyeOffset = false;
            settings.isFirstPerson = false;
            settings.displayReticle = false;
            settings.displayCursor = false;
            settings.hideHeldItem = true;
            settings.allowPitchControls = false;
            settings.canMoveType = com.hypixel.hytale.protocol.CanMoveType.Always;
            settings.applyMovementType = com.hypixel.hytale.protocol.ApplyMovementType.Position;
            settings.movementMultiplier = new org.joml.Vector3f(0.0f, 0.0f, 0.0f);
            settings.applyLookType = com.hypixel.hytale.protocol.ApplyLookType.Rotation;
            settings.lookMultiplier = new org.joml.Vector2f(0.0f, 0.0f);
            settings.positionDistanceOffsetType =
                    com.hypixel.hytale.protocol.PositionDistanceOffsetType.None;
            settings.distance = 0.0f;
            settings.positionLerpSpeed = 1.0f;
            settings.rotationLerpSpeed = 1.0f;
            settings.mouseInputTargetType =
                    com.hypixel.hytale.protocol.MouseInputTargetType.None;
            // Subtle cinematic focus band (camera.json,
            // Alayna 2026-12-16). Previously depthOfField and
            // baseFov were left null, so the client chose
            // the look; now the band is explicit and tunable,
            // and preview uses this same path. Disabled =
            // send null again (client default look).
            if (config.endScreenDepthOfFieldEnabled) {
                settings.depthOfField =
                        new com.hypixel.hytale.protocol.DepthOfFieldSettings(
                                (float) config.endScreenDepthOfFieldNearBlurryDistance,
                                (float) config.endScreenDepthOfFieldNearSharpDistance,
                                (float) config.endScreenDepthOfFieldFarSharpDistance,
                                (float) config.endScreenDepthOfFieldFarBlurryDistance,
                                (float) config.endScreenDepthOfFieldNearBlurMax,
                                (float) config.endScreenDepthOfFieldFarBlurMax);
            }
            if (config.endScreenFov > 0.0) {
                settings.baseFov = (float) config.endScreenFov;
            }
            playerRef.getPacketHandler().writeNoCache(
                    new SetServerCamera(ClientCameraView.Custom, true, settings));
            cameraTracker.markLocked(playerRef.getUuid().toString());
            log.accept("Haywire: end screen shot camera applied for "
                    + playerRef.getUsername() + ".");
        } catch (RuntimeException error) {
            log.accept("Haywire: could not apply end screen shot for "
                    + playerRef.getUsername() + " — recap text still shows: " + error);
        }
    }

    public void previewEndScreenShot(PlayerRef playerRef, GameConfig.EndScreenShot shot) {
        applyEndScreenShot(playerRef, shot);
    }

    public void exitEndScreenPreview(PlayerRef playerRef) {
        if (playerRef != null) {
            applyLobbyReturnCamera(playerRef, playerRef.getUuid().toString());
        }
    }

    // F on the end screen: individual skip to the lobby.
    private void handleEndScreenSkipPress(PlayerRef playerRef) {
        String playerId = playerRef.getUuid().toString();
        HaywireGame.EndScreenSkip result = game.skipEndScreen(playerId);
        switch (result) {
            case TOO_EARLY -> {
                int wait = Math.max(0, config.endScreenSkipAfterSeconds
                        - game.getEndScreenElapsedSeconds());
                sendChat(playerRef, "Haywire: enjoy the recap a moment — F skips in "
                        + wait + "s.");
            }
            case SKIPPED -> {
                if (game.getState() != GameState.END_SCREEN) {
                    // Everyone skipped: finishEndScreen already
                    // ran onMatchEnded, which returns everyone.
                    return;
                }
                endScreenReturned.add(playerId);
                removeEffect(playerId, CARRY_FREEZE_EFFECT_ID);
                hideHud(playerId);
                sendChat(playerRef, "Haywire: returning to the lobby — "
                        + "the others are still watching the recap.");
                // Straight cutscene -> lobby: the fixed shot
                // stays up through the transfer, lobby camera
                // lands the moment they arrive (see
                // returnFromEndScreen). No farm spawn /
                // human third-person flash in between.
                returnFromEndScreen(playerId);
            }
            default -> {
                // Not in match / already skipped: silent.
            }
        }
    }

    @Override
    public void onMatchEnded(String reason, String farmerId, List<String> animalIds) {
        endScreenRanked = List.of();
        // Ghosts land first, before click restore / unmorph /
        // return teleport: nobody flies into the lobby, and
        // the exit (queued on their world) runs ahead of the
        // delayed return teleport below.
        exitAllFreecam("match ended");
        staleFreecamChecked.clear();
        lastPad.clear();
        clearAimState();
        // Vanilla prompt words back to the base lobby text.
        vanillaHints.restoreAll();
        holdingRescue.clear();
        warnedPenUnset = false;
        escapingDummies.clear();
        staleClicksChecked.clear();
        for (PenGate gate : penGates.values()) gate.close(stationMarkerWorld(farmerId), config);
        exitGate.closeAll(stationMarkerWorld(farmerId), config);
        // Unmount before bodies are removed, so no mount
        // invariant dangles on the farmer into the lobby.
        if (mountedAnimalId != null) unmountCarry(mountedAnimalId);
        pendingDummySpawnGeneration = -1;
        dummySpawner.clearAll();
        stationMarkers.clearAll();
        // Carry effects first, before anyone is sent back to the
        // lobby: a carried animal must never arrive in the lobby
        // frozen, and the farmer must never arrive slowed. The
        // per-event removals (onPenEvents) normally handle this,
        // but a match that ends while the farmer is mid-carry
        // (timer running out) never fires a drop or pen event —
        // so this safety net strips every pen effect still on
        // anyone, including the farmer's base speed.
        releaseAllCarryEffects();
        restoreFarmerClicks();
        restoreAnimalClicks();
        // Unmorph FIRST, before anyone is sent back to the lobby:
        // the animals go back to being human while they are still
        // on the farm, so nobody can ever arrive in the lobby as
        // a chicken. The farmer is never morphed, so they are not
        // in this list — but unmorphing is a safe no-op for anyone
        // not wearing the effect, so a stray morph would be
        // stripped here too if one ever happened.
        for (String playerId : morphTracker.toUnmorph(farmerId, animalIds)) {
            unmorphPlayer(playerId);
        }
        // NO camera reset here (Alayna 2026-12-16): resetting
        // to unlocked third person while bodies are still in
        // the farm showed a human at spawn before the lobby
        // transfer — sloppy. The end-screen shot (or locked
        // match camera on a crash path) stays up through the
        // transfer; returnFromEndScreen applies the lobby
        // camera the moment each player lands in the lobby.
        // Unmorph/ghost/carry cleanup above runs while the
        // camera is detached, so none of it is visible.
        // Farmer first, then animals — one set, so a player who
        // somehow appears in both lists (they cannot, but be safe)
        // is only teleported once.
        Set<String> players = new LinkedHashSet<>();
        if (farmerId != null) {
            players.add(farmerId);
        }
        if (animalIds != null) {
            players.addAll(animalIds);
        }
        for (String playerId : players) {
            hideHud(playerId);
        }
        // Return teleport immediately: cleanup above is queued
        // on the farm world ahead of the teleport (same world
        // queue), and the shot camera covers the transfer.
        // Filter dummies NOW, while isDummy still knows them:
        // endMatch clears the dummy list before the delayed
        // return runs, so a later guard misses them.
        Set<String> returning = new LinkedHashSet<>();
        for (String playerId : players) {
            if (!game.isDummy(playerId) && !playerId.startsWith("dummy-")
                    && !endScreenReturned.contains(playerId)) {
                returning.add(playerId);
            }
        }
        endScreenReturned.clear();
        for (String playerId : returning) {
            returnFromEndScreen(playerId);
        }
        huds.clear();
        countdownDesired.clear();
        hudAddPending.clear();
        // Remove the farm copy once everyone is back in the
        // lobby (verified empty first; never yank a populated
        // world). Generation guard: a new match's copy is a
        // different world object and is never touched here.
        World copy = sessionWorld;
        long gen = sessionGeneration;
        sessionWorld = null;
        sessionGeneration = -1;
        disconnectedInMatch.clear();
        seenInFarmCopy.clear();
        allDisconnectedSinceMs = 0;
        if (copy != null) {
            java.util.concurrent.CompletableFuture.delayedExecutor(
                    3000, java.util.concurrent.TimeUnit.MILLISECONDS).execute(
                    () -> removeCopyWhenEmpty(copy, gen, 0));
        }
    }

    private void removeCopyWhenEmpty(World copy, long gen, int attempt) {
        if (!worldAlive(copy)) {
            log.accept("Haywire: farm copy '" + copy.getName() + "' (session " + gen
                    + ") is already gone (crashed/removed) — nothing to remove.");
            return;
        }
        int players = copy.getPlayerCount();
        if (players > 0 && attempt < 15) {
            java.util.concurrent.CompletableFuture.delayedExecutor(
                    2000, java.util.concurrent.TimeUnit.MILLISECONDS).execute(
                    () -> removeCopyWhenEmpty(copy, gen, attempt + 1));
            return;
        }
        if (players > 0) {
            log.accept("Haywire: farm copy '" + copy.getName() + "' still has " + players
                    + " player(s) after match end — NOT removing it. "
                    + "They can return with /haywireinstance return.");
            return;
        }
        InstancesPlugin.safeRemoveInstance(copy);
        log.accept("Haywire: farm copy '" + copy.getName() + "' (session " + gen
                + ") verified empty and marked for removal. Next match gets a fresh copy.");
    }

    // The match ended, without a player list (an old-style listener
    // call). Same cleanup, but with nobody to send back — the
    // players were never passed along. WorldBridge itself is never
    // called this way by HaywireGame (it calls the version above),
    // but the method has to exist for the MatchListener interface.
    // The morphs are still stripped here: the tracker knows who is
    // a chicken even without a player list, so nobody can be left
    // morphed by a match that ended through this path.
    @Override
    public void onMatchEnded(String reason) {
        for (String playerId : morphTracker.morphedSnapshot()) {
            unmorphPlayer(playerId);
        }
        // The camera safety net lives in the version below, which
        // this delegates to — see resetAllCameras there.
        onMatchEnded(reason, null, List.of());
    }

    // Send one real player back to the lobby return point after a
    // match ends, and tell them in chat. Dummies are refused
    // outright, exactly like teleportPlayer at match start.
    // Same safety rules as the farm teleport (see teleportPlayer):
    //   - If the return point has never been SET
    //     (LobbyReturnSpawnSet, flipped by /haywirelobby set), the
    //     player stays exactly where they are — never teleported to
    //     the 0, 0, 0 default, which is Y=0 underground — and gets
    //     a chat message (and a log line) saying how to set it.
    //   - The teleport itself runs inside safeExecute(currentWorld, ),
    //     on the world thread, with a Teleport component — the only
    //     trigger Hytale's move system listens for.
    //   - The return point lives in the lobby world (LobbyPadWorld,
    //     resolved the same way the pads are). A named lobby world
    //     that does not exist falls back to the player's current
    //     world, with a log line, so a missing world never strands
    //     a player.
    private boolean returnPlayerToLobby(String playerId) {
        // Dummies silently skipped: by match end the session/
        // queue may already be cleared, so isDummy can miss
        // them and the old code logged a UUID complaint per
        // dummy (live noise 2026-12-15).
        if (playerId == null || game.isDummy(playerId)
                || playerId.startsWith("dummy-")) {
            return false;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(playerId);
        } catch (IllegalArgumentException notAUuid) {
            return false;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return false;
        }
        PlayerRef playerRef = universe.getPlayer(uuid);
        if (playerRef == null) {
            log.accept("Haywire: player " + playerId + " is not online — skipped their return to the lobby.");
            return false;
        }
        World currentWorld = universe.getWorld(playerRef.getWorldUuid());
        if (currentWorld == null) {
            log.accept("Haywire: player " + playerId + " has no world — skipped their return to the lobby.");
            return false;
        }
        // Unset return point: stay put, say so in chat and in the
        // log. This is the same refusal as the farm spawn (live
        // test, 2026-12-10): a default config must never teleport
        // a player to their death at 0, 0, 0.
        org.joml.Vector3d returnPoint = config.lobbyReturnSpawnPosition();
        if (returnPoint == null) {
            log.accept("Haywire: lobby return point is NOT set yet — " + playerRef.getUsername()
                    + " was NOT teleported back to the lobby. Set it with /haywirelobby set (operator only, "
                    + "standing in the lobby, not on a pad).");
            sendChat(playerRef, "Haywire: the match is over! The lobby return point has not been set yet, "
                    + "so you were not teleported back. An operator can set it with /haywirelobby set.");
            return false;
        }
        World lobbyWorld = resolveLobbyWorld(config, log);
        if (lobbyWorld == null) {
            // Fail closed (Slice 1): never teleport to lobby
            // coordinates inside whatever world they are in.
            log.accept("Haywire: lobby world '" + config.lobbyWorldName()
                    + "' not found — " + playerRef.getUsername() + " was NOT returned.");
            sendChat(playerRef, "Haywire: the lobby world could not be found, so you were "
                    + "not teleported back. An operator should check LobbyPadWorld in lobby.json.");
            return false;
        }
        World targetWorld = lobbyWorld;
        Transform target = new Transform(returnPoint.x(), returnPoint.y(), returnPoint.z());
        World finalTargetWorld = targetWorld;
        safeExecute(currentWorld, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                if (store == null) {
                    return;
                }
                store.addComponent(ref, Teleport.getComponentType(),
                        Teleport.createForPlayer(finalTargetWorld, target));
                // Sent directly to the player (see sendChat): the
                // context path was unreliable in the live test.
                // Sent inside execute(), like the role card, so it
                // runs on the world thread with the teleport.
                playerRef.sendMessage(HaywireChat.message("Haywire: the match is over — welcome back to the lobby!"));
            } catch (RuntimeException error) {
                log.accept("Haywire: return to the lobby failed for " + playerRef.getUsername() + ": " + error);
            }
        });
        log.accept("Haywire: returning " + playerRef.getUsername() + " to the lobby.");
        // Every Haywire-owned lobby return (match end, instance
        // spike, template-editor return — all funnel through
        // here) re-asserts the selector props with the bounded
        // entry retries, instead of relying only on
        // PlayerReadyEvent timing: the ready event can fire
        // before the transfer lands, and while this player was
        // away the lobby chunk may have unloaded and dropped
        // the non-persistent props (empty lobby after instance
        // edit, 2026-12-28). One global set: the shared
        // manager's reservations make overlapping returns
        // idempotent, never duplicates.
        // Wait for actual arrival before starting the bounded
        // selector retries: starting them at teleport time let
        // the whole 6.5s window expire during a slow edit-world
        // transfer / lobby chunk reload, leaving an empty lobby
        // (Alayna 2026-12-28, again after the first fix).
        attemptSelectorEntryAfterArrival(playerRef, 0);
        return true;
    }

    private void attemptSelectorEntryAfterArrival(PlayerRef playerRef, int attempt) {
        Universe universe = Universe.get();
        World world = universe == null ? null
                : universe.getWorld(playerRef.getWorldUuid());
        boolean inLobby = world != null
                && world.getName().equals(config.lobbyWorldName());
        if (inLobby || attempt >= 300) {
            if (!inLobby) {
                log.accept("Haywire: selector re-assert after return timed "
                        + "out waiting for lobby arrival — trying anyway.");
            }
            attemptSelectorEntry(playerRef, 0);
            return;
        }
        java.util.concurrent.CompletableFuture.delayedExecutor(
                50, java.util.concurrent.TimeUnit.MILLISECONDS)
                .execute(() -> attemptSelectorEntryAfterArrival(playerRef, attempt + 1));
    }

    // Straight cutscene -> lobby (Alayna 2026-12-16). The
    // fixed end-screen shot stays on screen through the
    // world transfer (JoinWorld carries the engine fade);
    // the unlocked lobby camera is applied the moment the
    // player is seen in the lobby world — polled every
    // 50ms, so there is no window showing a human in third
    // person at farm spawn, and no 700ms of shot-coordinates
    // view inside the lobby either. If the teleport was
    // refused (return point/lobby world unset), the lobby
    // camera goes on immediately instead: they are staying
    // in the farm and need normal control back. If arrival
    // is never seen (transfer wedged), the camera is still
    // handed back after ~3s as a safety net.
    private void returnFromEndScreen(String playerId) {
        if (!returnPlayerToLobby(playerId)) {
            // Staying where they are (return point/lobby
            // unset): hand gamemode/map back so they are not
            // stuck, but keep the block-edit lock until a
            // real lobby arrival releases it.
            restoreLobbyGameMode(playerId);
            spikeApplyReturnCamera(playerId);
            return;
        }
        applyLobbyCameraOnArrival(playerId, 0);
    }

    private void applyLobbyCameraOnArrival(String playerId, int attempt) {
        java.util.concurrent.CompletableFuture.delayedExecutor(
                50, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
            PlayerRef ref = playerRefOf(playerId);
            if (ref == null) {
                // Offline mid-transfer: tracker only, their
                // camera starts default on rejoin.
                cameraTracker.markUnlocked(playerId);
                return;
            }
            Universe universe = Universe.get();
            World world = universe == null ? null
                    : universe.getWorld(ref.getWorldUuid());
            boolean inLobby = world != null
                    && world.getName().equals(config.lobbyWorldName());
            if (inLobby || attempt >= 60) {
                if (!inLobby) {
                    log.accept("Haywire: " + ref.getUsername()
                            + " not seen in the lobby after match-end "
                            + "return — handing camera back anyway.");
                }
                applyLobbyReturnCamera(ref, playerId);
                if (inLobby) {
                    // Lobby rules again: operator gamemode/map
                    // restored, block-edit lock released.
                    restoreLobbyGameMode(playerId);
                    lobbyArrivalHandler.accept(playerId);
                    // Back in the lobby: selectors may have been
                    // dropped with the unloaded lobby chunk during
                    // the match. Idempotent global entry check.
                    selectorProps.ensureOnLobbyEntry();
                }
                return;
            }
            applyLobbyCameraOnArrival(playerId, attempt + 1);
        });
    }

    // Teleport one real player to their farm spawn and send them
    // their role card in chat. Dummies are refused outright: there
    // is no real player behind a dummy id, so there is nobody to
    // teleport, no model to change, and no points to give them.
    private void teleportPlayer(String playerId, boolean isFarmer) {
        if (playerId == null || game.isDummy(playerId)) {
            return;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(playerId);
        } catch (IllegalArgumentException notAUuid) {
            log.accept("Haywire: cannot teleport '" + playerId + "' — that is not a player UUID.");
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        PlayerRef playerRef = universe.getPlayer(uuid);
        if (playerRef == null) {
            log.accept("Haywire: player " + playerId + " is not online — skipped their teleport.");
            return;
        }
        World currentWorld = universe.getWorld(playerRef.getWorldUuid());
        if (currentWorld == null) {
            log.accept("Haywire: player " + playerId + " has no world — skipped their teleport.");
            return;
        }
        // Bug 1 fix (live test, 2026-12-10): a farm spawn that has
        // never been set must NEVER be teleported to. The numbers
        // are still 0, 0, 0 by default, and Y=0 is underground —
        // teleporting there killed Alayna. If this role's spawn is
        // not set yet, the player stays exactly where they are, and
        // gets a chat message (and a log line) saying how to set it.
        // The role card is still sent, so they know what they are.
        String roleName = isFarmer ? "the Farmer" : "a Chicken";
        if (!config.isTemplateFarmSpawnSet(isFarmer)) {
            log.accept("Haywire: farm spawn for " + (isFarmer ? "the farmer" : "animals")
                    + " is NOT set yet — " + playerRef.getUsername() + " was NOT teleported. "
                    + "Set it with /haywirespawn set --role=" + (isFarmer ? "farmer" : "animal") + " (operator only).");
            playerRef.sendMessage(HaywireChat.message("Haywire: you are " + roleName + "! "
                    + (isFarmer
                            ? "Catch the animals and walk them back to the coop."
                            : "Break things, fill the damage meter, and escape!")));
            playerRef.sendMessage(HaywireChat.message("Haywire: the farm spawn for "
                    + (isFarmer ? "the farmer" : "animals")
                    + " has not been set yet, so you were not teleported. An operator needs to set it with "
                    + "/haywirespawn set --role=" + (isFarmer ? "farmer" : "animal") + "."));
            return;
        }
        // Where they are going. FarmWorld "" means "stay in the
        // world you are already in" (a test farm can just be a
        // fenced-off area of the lobby world). A named farm world
        // that does not exist falls back the same way, with a log.
        World targetWorld = farmWorld();
        if (targetWorld == null) {
            log.accept("Haywire: no live farm copy — " + playerRef.getUsername()
                    + " was NOT teleported (fail closed).");
            playerRef.sendMessage(HaywireChat.message("Haywire: the farm copy is not ready, "
                    + "so you were not teleported. Tell an operator to check /haywireinstance status."));
            return;
        }
        org.joml.Vector3d spawn = config.templateFarmSpawnPosition(isFarmer);
        Transform target = new Transform(spawn.x(), spawn.y(), spawn.z());
        World finalTargetWorld = targetWorld;
        safeExecute(currentWorld, () -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                Store<EntityStore> store = ref.getStore();
                if (store == null) {
                    return;
                }
                // Cross-world into the farm copy: loading-instance
                // transfer with explicit arrival (role spawn) and
                // Haywire lobby return as engine backstop — never
                // the pad. Same mechanism the spike proved live.
                org.joml.Vector3d returnPoint = config.lobbyReturnSpawnPosition();
                Transform overrideReturn = returnPoint == null ? null
                        : new Transform(returnPoint.x(), returnPoint.y(), returnPoint.z());
                InstancesPlugin.teleportPlayerToLoadingInstance(ref, store,
                        java.util.concurrent.CompletableFuture.completedFuture(finalTargetWorld),
                        overrideReturn, target);
                // Role card, sent directly to the player (see
                // CommandReplies for why the direct path is used:
                // context.sendMessage() replies were not reaching
                // players in the live test).
                playerRef.sendMessage(HaywireChat.message("Haywire: you are " + roleName + "! "
                        + (isFarmer
                                ? "Catch the animals and walk them back to the coop."
                                : "Break things, fill the damage meter, and escape!")));
            } catch (RuntimeException error) {
                log.accept("Haywire: teleport failed for " + playerRef.getUsername() + ": " + error);
            }
        });
        log.accept("Haywire: teleporting " + playerRef.getUsername() + " to the farm ("
                + (isFarmer ? "farmer" : "animal") + " spawn).");
    }
}
