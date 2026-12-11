package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.player.PlayerInputActionEvent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.EventTitleUtil;
import com.hypixel.hytale.protocol.ClientCameraView;
import com.hypixel.hytale.protocol.packets.camera.SetServerCamera;
import com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.CameraTracker;
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.game.LobbyManager;
import com.shatterpointstudio.haywire.game.MatchListener;
import com.shatterpointstudio.haywire.game.MorphTracker;
import com.shatterpointstudio.haywire.game.PadZone;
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
//   4. TASKS (pollStations, once a second, plus pressForPlayer):
//      watch where every animal is standing on the farm, tell the
//      task system who is working on which station, show the
//      damage meter in chat, and turn skill-check presses into
//      game logic (see the honesty note below).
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
//     station per match. Same deal: a real glow is a later piece.
//   - The OTHER verified interaction path, NOT used here, is a
//     custom ChargingInteraction (EntitysRealm's HoldCharge):
//     a block's JSON maps Use to a custom interaction type
//     registered with getCodecRegistry(Interaction.CODEC), and
//     tick0 runs on the server every tick while Use is held
//     (chargeValue == -1). That fits a HOLD-to-fill task, not
//     Haywire's timed PRESS, so it is documented here for a
//     future hold-based task variant, not built.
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
//     currentWorld.execute(...) — "run this on the world thread".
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
    private final GameConfig config;
    private final DummySpawner dummySpawner;
    private final Consumer<String> log;

    // Player UUID string -> the pad they were standing on last tick
    // (null means "not on a pad"). Remembered so stepping off a pad
    // unqueues the player, and so a player who stays on a pad is not
    // re-queued every second. Cleared when a match starts and ends.
    private final Map<String, RolePreference> lastPad = new HashMap<>();

    // Player UUID string -> the task station slot (1-6) they were
    // standing at last poll, or null when they were at no station.
    // Remembered for the same reason as lastPad: so an animal gets
    // one "you found a station" message when they arrive, and one
    // "you left" message when they go, instead of one every second.
    // Cleared when a match starts and ends.
    private final Map<String, Integer> lastStation = new HashMap<>();

    // "playerId:stationIndex" pairs that already got their
    // "you found a task station" message this match. A station's
    // glow fallback message is sent ONCE per animal per station
    // per match — walking away and back must not repeat it.
    // Cleared when a match starts and ends.
    private final Set<String> foundStations = new HashSet<>();

    // Player UUID string -> that player's on-screen HUD (see
    // HaywireHud). One HUD per real player, added at scramble
    // start and removed at match end. Dummies have no HUD: there
    // is no real player behind a dummy id to show one to.
    // Cleared when a match starts and ends.
    private final Map<String, HaywireHud> huds = new HashMap<>();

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

    // Have we already warned that the morph effect asset is
    // missing? A bad or missing effect must log ONCE (like a bad
    // dummy model id in DummySpawner), not once per animal per
    // match, and the match must still work — the animals just
    // stay human.
    private boolean warnedMissingEffect;

    // Lobby world names we already warned about, so a missing world
    // logs once instead of once a second, every second, forever.
    private static final Set<String> warnedMissingWorlds = new HashSet<>();

    public WorldBridge(HaywireGame game, GameConfig config, DummySpawner dummySpawner, Consumer<String> log) {
        this.game = game;
        this.config = config;
        this.dummySpawner = dummySpawner;
        this.log = log;
    }

    // Which world the lobby pads are in. Empty LobbyPadWorld ("") in
    // config means the server's default world. A named world that
    // does not exist returns null (and logs once) — the pads are
    // off until that world exists. Also used by DummySpawner, so the
    // pads and the dummy bodies always agree about the lobby world.
    public static World resolveLobbyWorld(GameConfig config, Consumer<String> log) {
        Universe universe = Universe.get();
        if (universe == null) {
            return null;
        }
        String name = config.lobbyPadWorld == null ? "" : config.lobbyPadWorld.trim();
        if (name.isEmpty()) {
            return universe.getDefaultWorld();
        }
        World world = universe.getWorld(name);
        if (world == null && warnedMissingWorlds.add(name)) {
            log.accept("Haywire: lobby world '" + name + "' was not found — pads are off until it exists "
                    + "(see LobbyPadWorld in config.json).");
        }
        return world;
    }

    // Which world the farm spawns are in. FarmWorld "" in config
    // means "the world the player is already in", so this returns
    // null for that case — the caller keeps the player's current
    // world. A named world that does not exist also returns null
    // (and logs once), and the caller falls back the same way.
    public static World resolveFarmWorld(GameConfig config, Consumer<String> log) {
        Universe universe = Universe.get();
        if (universe == null) {
            return null;
        }
        String name = config.farmWorld == null ? "" : config.farmWorld.trim();
        if (name.isEmpty()) {
            return null;
        }
        World world = universe.getWorld(name);
        if (world == null && warnedMissingWorlds.add(name)) {
            log.accept("Haywire: farm world '" + name + "' was not found — teleporting "
                    + "inside the player's current world instead (see FarmWorld in config.json).");
        }
        return world;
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
        Set<String> seenOnline = new HashSet<>();
        for (PlayerRef playerRef : universe.getPlayers()) {
            if (playerRef == null) {
                continue;
            }
            String playerId = playerRef.getUuid().toString();
            seenOnline.add(playerId);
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
                                + " (" + game.getLobby().queuedCount() + "/" + game.getGameConfig().maxTotalPlayers() + " queued).");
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
            if (!seenOnline.contains(playerId)) {
                game.getLobby().leave(playerId);
                lastPad.remove(playerId);
            }
        }
    }

    // Check every online animal against the task stations. Called
    // once a second by the tick (HaywirePlugin), after pollPads.
    // Does nothing unless the match is PLAYING — stations are
    // locked in LOBBY and during the SCRAMBLE, and there is nobody
    // working on them after the match ends.
    //
    // WHAT IT DOES, in order:
    //   1. For each real animal in this match, find the active
    //      station they are standing in (if any), using the same
    //      circle maths as the pads (PadZone.contains) with
    //      TaskStationRadius. Only ACTIVE stations count — an
    //      animal at an inactive station is not working on it.
    //   2. Tell the animal once when they arrive at a station
    //      (the glow fallback: "You found a task station..."),
    //      and once when they leave it.
    //   3. Hand the whole workers map to the TaskManager, so its
    //      skill-check windows only run while someone is actually
    //      working a station.
    //
    // The farmer is never a worker: they cannot do tasks, so their
    // position is not checked here at all. Dummies have no
    // PlayerRef, so they never appear in this poll either.
    public void pollStations() {
        if (game.getState() != GameState.PLAYING) {
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        // Stations live on the farm. If FarmWorld names a world,
        // only players in that world can be working a station;
        // if it is empty, the farm is wherever the player is
        // (same fallback as the farm teleport).
        World farmWorld = resolveFarmWorld(config, log);
        // Workers per station slot, rebuilt from scratch every
        // poll: the poll is the truth about who is where.
        Map<Integer, Set<String>> workers = new HashMap<>();
        for (TaskManager.StationView station : game.getTaskManager().stations()) {
            if (station.active()) {
                workers.put(station.index(), new HashSet<>());
            }
        }
        for (PlayerRef playerRef : universe.getPlayers()) {
            if (playerRef == null) {
                continue;
            }
            String playerId = playerRef.getUuid().toString();
            if (!game.getAnimalIds().contains(playerId) || game.isDummy(playerId)) {
                continue;
            }
            World playerWorld = universe.getWorld(playerRef.getWorldUuid());
            if (playerWorld == null) {
                stepOffStation(playerId);
                continue;
            }
            if (farmWorld != null && !playerWorld.getName().equals(farmWorld.getName())) {
                // Not on the farm: if they were working a station,
                // they have effectively stepped off it.
                stepOffStation(playerId);
                continue;
            }
            org.joml.Vector3d position = playerRef.getTransform().getPosition();
            Integer stationNow = stationAt(position.x(), position.z());
            Integer stationBefore = lastStation.get(playerId);
            if (stationNow != null && stationNow.equals(stationBefore)) {
                // No change: still working the same station.
                workers.get(stationNow).add(playerId);
                continue;
            }
            if (stationBefore != null) {
                TaskManager.StationView before = game.getTaskManager().stationByIndex(stationBefore);
                if (before != null) {
                    sendChat(playerRef, "Haywire: you left \"" + before.name() + "\".");
                }
                lastStation.remove(playerId);
                // Walking away closes the prompt too: the window
                // may still be open, but this player is not
                // working the station any more.
                hideHudPrompt(playerRef);
            }
            if (stationNow == null) {
                continue;
            }
            lastStation.put(playerId, stationNow);
            workers.get(stationNow).add(playerId);
            TaskManager.StationView view = game.getTaskManager().stationByIndex(stationNow);
            if (view == null) {
                continue;
            }
            // The glow fallback (see the honesty note at the top
            // of this file): there is no verified glow call in
            // 0.8.0, so the first time an animal gets close to a
            // station this match, chat tells them what it is and
            // how the skill-check works. Once per animal per
            // station per match — walking away and back does not
            // repeat it.
            String foundKey = playerId + ":" + stationNow;
            if (foundStations.add(foundKey)) {
                log.accept("Haywire: player " + playerRef.getUsername() + " found task station "
                        + stationNow + " \"" + view.name() + "\".");
                sendChat(playerRef, "Haywire: you found a task station — \"" + view.name() + "\"! "
                        + "Stand here and wait for the PRESS NOW! prompt, then press F "
                        + "(or type /haywirepress) at the right moment. "
                        + view.hitsNeeded() + " good hits finish it.");
            } else {
                sendChat(playerRef, "Haywire: you are working on \"" + view.name() + "\" ("
                        + view.hits() + "/" + view.hitsNeeded() + " hits).");
            }
        }
        // Hand the workers to the task system, including the empty
        // sets: a station with no workers stops its skill-check
        // cycle until someone comes back.
        for (Map.Entry<Integer, Set<String>> entry : workers.entrySet()) {
            game.getTaskManager().setWorkers(entry.getKey(), entry.getValue());
        }
    }

    // Which ACTIVE station (if any) is the point (x, z) standing
    // in? Stations are checked in slot order, lowest first — the
    // same "first match wins" rule as the pads, for the same
    // reason (zones should never overlap, but if they do, the
    // answer must not flip randomly).
    private Integer stationAt(double x, double z) {
        double radius = config.taskStationRadius;
        for (TaskManager.StationView station : game.getTaskManager().stations()) {
            if (!station.active()) {
                continue;
            }
            if (PadZone.contains(x, z, station.x(), station.z(), radius)) {
                return station.index();
            }
        }
        return null;
    }

    // An animal left the farm world (or logged out, or the match
    // left PLAYING): if they were working a station, forget it.
    // The "you left" chat message is sent by the main poll loop,
    // not here — this helper is for the cases where the player
    // cannot be messaged about it anyway, or where the message
    // was already sent.
    private void stepOffStation(String playerId) {
        lastStation.remove(playerId);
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
    // happened. No message every second, and no big on-screen
    // countdown: that is a FINAL-version piece, not V1.
    // The message goes out on the direct path (sendChat, below),
    // the same one the pad messages and the role card use.
    @Override
    public void onLobbyCountdown(LobbyManager.CountdownEvent event) {
        String text = switch (event.kind()) {
            case STARTED -> "Haywire: match starting in " + event.secondsRemaining() + " seconds!";
            case TEN_SECONDS_LEFT -> "Haywire: 10 seconds left!";
            case FINISHED -> "Haywire: match starting!";
            case CANCELLED -> "Haywire: countdown cancelled — not enough players. Queue up again to start a match!";
        };
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        for (String playerId : event.realPlayerIds()) {
            try {
                PlayerRef playerRef = universe.getPlayer(UUID.fromString(playerId));
                if (playerRef != null) {
                    sendChat(playerRef, text);
                }
            } catch (IllegalArgumentException notAUuid) {
                // A bad id: skip it, so one bad id never blocks
                // the message for the rest of the queue.
            }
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
                    // The prompt goes only to the animals working
                    // this station right now (sendWindowPrompt
                    // finds them from the last poll) — nobody else
                    // needs it, and the farmer must not be told
                    // exactly when to look.
                    sendWindowPrompt(event.stationIndex(), event.stationName());
                }
                case WINDOW_CLOSED -> {
                    // The window ran out unpressed: hide the
                    // prompt for the animals working this station.
                    hideWindowPrompt(event.stationIndex());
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
                }
            }
        }
    }

    // Send the PRESS NOW prompt to the animals working a station:
    // in chat AND on screen (see HaywireHud). The workers are the
    // players the last poll found at that station (see pollStations
    // / lastStation).
    private void sendWindowPrompt(int stationIndex, String stationName) {
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        TaskManager.StationView view = game.getTaskManager().stationByIndex(stationIndex);
        int hits = view == null ? 0 : view.hits();
        int hitsNeeded = view == null ? 3 : view.hitsNeeded();
        for (Map.Entry<String, Integer> entry : lastStation.entrySet()) {
            if (entry.getValue() == null || entry.getValue() != stationIndex) {
                continue;
            }
            try {
                UUID uuid = UUID.fromString(entry.getKey());
                PlayerRef playerRef = universe.getPlayer(uuid);
                if (playerRef != null) {
                    sendChat(playerRef, "Haywire: PRESS NOW! — press F at \"" + stationName
                            + "\"! (or type /haywirepress)");
                    withHud(playerRef, hud -> hud.showPressPrompt(stationName, hits, hitsNeeded));
                }
            } catch (IllegalArgumentException notAUuid) {
                // A dummy id or a bad id in lastStation: skip it.
                // (Only real animals are ever put in lastStation,
                // so this should not happen — but a bad id must
                // never break the prompt for everyone else.)
            }
        }
    }

    // Hide the PRESS NOW prompt for the animals working a station:
    // the window closed without a press, so the prompt must not
    // linger into the next idle wait. Same worker lookup as
    // sendWindowPrompt, above.
    private void hideWindowPrompt(int stationIndex) {
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        for (Map.Entry<String, Integer> entry : lastStation.entrySet()) {
            if (entry.getValue() == null || entry.getValue() != stationIndex) {
                continue;
            }
            try {
                UUID uuid = UUID.fromString(entry.getKey());
                PlayerRef playerRef = universe.getPlayer(uuid);
                if (playerRef != null) {
                    hideHudPrompt(playerRef);
                }
            } catch (IllegalArgumentException notAUuid) {
                // A dummy id or a bad id: skip it.
            }
        }
    }

    // A player pressed the skill-check — from the F key (the
    // Haywire_Press input action) or from the /haywirepress test
    // harness. Both paths call this same method, so the game
    // logic never knows (or cares) which one the press came from.
    // Returns nothing: the result is shown to the player (and,
    // on a miss, to the farmer) in chat and on the HUD, and logged.
    public void pressForPlayer(PlayerRef playerRef) {
        if (playerRef == null) {
            return;
        }
        String playerId = playerRef.getUuid().toString();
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
    // same path /haywirepress uses — and unlike the old event,
    // there is nothing to cancel here: an input action is just a
    // key press, it does not also trigger a block use.
    public void onHaywirePress(PlayerInputActionEvent.Started event) {
        if (event == null || event.getPlayerRefComponent() == null) {
            return;
        }
        // Diagnostic, capped at 5 presses: who pressed, and that
        // the action fired. (After 5, the log stays quiet — a
        // busy server would otherwise log one line per F press.)
        if (inputActionPressesLogged < 5) {
            inputActionPressesLogged++;
            log.accept("Haywire: input action 'Haywire_Press' seen #" + inputActionPressesLogged
                    + " from " + event.getPlayerRefComponent().getUsername()
                    + " (if this never appears, the F-key action is not firing on this server).");
        }
        pressForPlayer(event.getPlayerRefComponent());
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
            case NOT_AT_STATION -> sendChat(playerRef, "Haywire: you need to stand at an active "
                    + "task station first — then wait for the PRESS NOW! prompt.");
            case STATION_INACTIVE -> sendChat(playerRef, "Haywire: \"" + result.stationName()
                    + "\" is not active in this match — try another station.");
            case STATION_COMPLETED -> sendChat(playerRef, "Haywire: \"" + result.stationName()
                    + "\" is already finished — pick another station.");
            case NOT_PLAYING -> sendChat(playerRef, "Haywire: tasks are locked right now — "
                    + "they only work once the farmer is released.");
            case FARMER -> sendChat(playerRef, "Haywire: only animals do tasks — you are the farmer.");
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
    private List<PlayerRef> matchPlayerRefs() {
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
    // world.execute() — the same rule as teleports: entity work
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
        world.execute(() -> {
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                Store<EntityStore> store = ref.getStore();
                Player player = store.getComponent(ref, Player.getComponentType());
                if (player == null) {
                    log.accept("Haywire: could not show the HUD to " + playerRef.getUsername()
                            + " — no Player component.");
                    return;
                }
                HaywireHud hud = new HaywireHud(playerRef);
                huds.put(playerId, hud);
                player.getHudManager().addCustomHud(playerRef, hud);
            } catch (RuntimeException error) {
                log.accept("Haywire: could not show the HUD to " + playerRef.getUsername() + ": " + error);
            }
        });
    }

    // Take the on-screen HUD away from one player (match end).
    // The map entry is forgotten first, so a second call for the
    // same player is a no-op; the removal itself runs on the
    // player's world thread, like the add.
    private void hideHud(String playerId) {
        if (playerId == null || huds.remove(playerId) == null) {
            return;
        }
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
            world.execute(() -> {
                try {
                    Ref<EntityStore> ref = playerRef.getReference();
                    Store<EntityStore> store = ref.getStore();
                    Player player = store.getComponent(ref, Player.getComponentType());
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
    private void withHud(PlayerRef playerRef, java.util.function.Consumer<HaywireHud> work) {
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
        world.execute(() -> {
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
                    return playerRef.getUsername();
                }
            } catch (IllegalArgumentException notAUuid) {
                // Not a UUID (a dummy id): fall through to the id.
            }
        }
        return playerId;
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
    private void sendChat(PlayerRef playerRef, String text) {
        try {
            playerRef.sendMessage(Message.raw(text));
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
        lastStation.clear();
        foundStations.clear();
        huds.clear();
        inputActionPressesLogged = 0;
        for (String animalId : animalIds) {
            teleportPlayer(animalId, false);
        }
        teleportPlayer(farmerId, true);
        // Morph: every REAL animal becomes a chicken for the whole
        // round (see morphAnimal). The farmer is never morphed.
        // This runs even if a farm spawn was never set and the
        // teleport above was refused — the morph is about what the
        // player LOOKS like, not where they stand.
        for (String animalId : animalIds) {
            morphAnimal(animalId);
        }
        dummySpawner.moveBodiesToFarmSpawn();
        Universe universe = Universe.get();
        if (universe != null) {
            for (String animalId : animalIds) {
                showHudAndRoleTitle(universe, animalId, false);
            }
            showHudAndRoleTitle(universe, farmerId, true);
        }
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
                        Message.raw("You are a Chicken"),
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
    private static final String MORPH_EFFECT_ID = "Haywire_Chicken";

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
        world.execute(() -> {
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
                    return;
                }
                EntityEffect effect = EntityEffect.getAssetMap().getAsset(MORPH_EFFECT_ID);
                if (effect == null) {
                    if (!warnedMissingEffect) {
                        warnedMissingEffect = true;
                        log.accept("Haywire: the morph effect '" + MORPH_EFFECT_ID + "' is missing — animals "
                                + "will stay human this match. Check Server/Entity/Effects/Haywire/"
                                + MORPH_EFFECT_ID + ".json in the plugin jar.");
                    }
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
                    int index = EntityEffect.getAssetMap().getIndex(MORPH_EFFECT_ID);
                    if (index != Integer.MIN_VALUE) {
                        effects.removeEffect(ref, index, store);
                    }
                    log.accept("Haywire: " + playerRef.getUsername()
                            + " was already wearing the morph effect — re-applying it.");
                }
                if (effects.addEffect(ref, effect, store)) {
                    morphTracker.markMorphed(playerId);
                    log.accept("Haywire: " + playerRef.getUsername() + " is now a chicken.");
                    // The chicken needs to be SEEN: lock their
                    // camera into third person now that the morph
                    // is really on (see forceThirdPersonCamera).
                    // If the packet fails, they stay a chicken in
                    // first person — the match still works.
                    forceThirdPersonCamera(playerRef, playerId);
                } else {
                    log.accept("Haywire: could not morph " + playerRef.getUsername()
                            + " — the effect would not apply. They stay human; the match still works.");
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
        world.execute(() -> {
            // Strip the morph effect. This block has its own
            // try/catch and never returns early past the camera
            // reset below: even if the effect will not come off,
            // or was never there, the player must still get their
            // normal camera back (see resetThirdPersonCamera).
            // A missing effect controller or a never-loaded
            // effect just means there is nothing to strip.
            try {
                Ref<EntityStore> ref = playerRef.getReference();
                Store<EntityStore> store = ref != null && ref.isValid() ? ref.getStore() : null;
                EffectControllerComponent effects = store != null
                        ? store.getComponent(ref, EffectControllerComponent.getComponentType())
                        : null;
                if (effects != null) {
                    int index = EntityEffect.getAssetMap().getIndex(MORPH_EFFECT_ID);
                    if (index != Integer.MIN_VALUE && effects.hasEffect(index)) {
                        effects.removeEffect(ref, index, store);
                        log.accept("Haywire: " + playerRef.getUsername() + " is human again.");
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
            resetThirdPersonCamera(playerRef, playerId);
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
    // the morph/unmorph world.execute() blocks, next to the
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
    //   - RESET (at match end and on shutdown): Custom, locked
    //     = false, settings = null. That is byte-for-byte what
    //     Hytale's own CameraManager.resetCamera() sends, and
    //     what the vanilla /camera reset command sends — it
    //     hands the camera back to the player, so their view in
    //     the lobby is whatever they had before the match.
    // WHAT IT DOES NOT DO: no distance tuning — the default
    // third-person framing is used, and the camera can clip
    // through walls by default (a later piece could send a
    // ServerCameraSettings with DistanceOffsetRaycast instead
    // of null, if the framing feels wrong live). The farmer's
    // camera is never touched, and neither is a dummy's.
    // WHEN: force right after the morph effect goes on
    // (morphAnimal — only when the morph really applied, so a
    // failed morph never locks a human in third person), reset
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

    // Hand one player's camera back to them: send the reset
    // packet and forget the lock. Only call it with a PlayerRef
    // that is already known to be online (unmorphPlayer does
    // that). A no-op for a player whose camera was never locked.
    private void resetThirdPersonCamera(PlayerRef playerRef, String playerId) {
        if (!cameraTracker.isLocked(playerId)) {
            return;
        }
        try {
            playerRef.getPacketHandler().writeNoCache(
                    new SetServerCamera(ClientCameraView.Custom, false, null));
            cameraTracker.markUnlocked(playerId);
            log.accept("Haywire: " + playerRef.getUsername() + "'s camera is back to normal.");
        } catch (RuntimeException error) {
            // The reset failed, so the lock MIGHT still be on —
            // keep the tracker entry, so match end and shutdown
            // try again instead of forgetting about it.
            log.accept("Haywire: could not reset the camera for " + playerRef.getUsername()
                    + " — they may still be locked in third person: " + error);
        }
    }

    // Reset one player's camera by id: look them up, and if they
    // are online send the reset packet directly (a network send,
    // not an ECS change, so no world thread is needed). Used by
    // resetAllCameras. An offline player is dropped from the
    // tracker — on rejoin, their camera starts in its default
    // view, so there is nothing left to reset.
    private void resetCameraPlayer(String playerId) {
        if (playerId == null || !cameraTracker.isLocked(playerId)) {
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
        resetThirdPersonCamera(playerRef, playerId);
    }

    // Reset every camera that is still locked. Called at match
    // end (onMatchEnded, as a safety net after the unmorphs —
    // a camera locked for a player the unmorph list missed is
    // still caught here) and on shutdown (HaywirePlugin), so a
    // server stop or plugin reload mid-match can never leave a
    // player locked in third person in the lobby.
    public void resetAllCameras() {
        for (String playerId : cameraTracker.lockedSnapshot()) {
            resetCameraPlayer(playerId);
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
    @Override
    public void onMatchEnded(String reason, String farmerId, List<String> animalIds) {
        lastPad.clear();
        lastStation.clear();
        foundStations.clear();
        dummySpawner.clearAll();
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
        // Safety net: reset every camera that is still locked,
        // even for a player the unmorph list above missed (the
        // morph and the camera are tracked separately, so one
        // can outlive the other). unmorphPlayer already resets
        // the camera for everyone it unmorphs, so this is
        // normally a no-op.
        resetAllCameras();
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
            // The HUD goes away with the match, before the player
            // is sent back to the lobby.
            hideHud(playerId);
            returnPlayerToLobby(playerId);
        }
        huds.clear();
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
    //   - The teleport itself runs inside currentWorld.execute(),
    //     on the world thread, with a Teleport component — the only
    //     trigger Hytale's move system listens for.
    //   - The return point lives in the lobby world (LobbyPadWorld,
    //     resolved the same way the pads are). A named lobby world
    //     that does not exist falls back to the player's current
    //     world, with a log line, so a missing world never strands
    //     a player.
    private void returnPlayerToLobby(String playerId) {
        if (playerId == null || game.isDummy(playerId)) {
            return;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(playerId);
        } catch (IllegalArgumentException notAUuid) {
            log.accept("Haywire: cannot return '" + playerId + "' to the lobby — that is not a player UUID.");
            return;
        }
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        PlayerRef playerRef = universe.getPlayer(uuid);
        if (playerRef == null) {
            log.accept("Haywire: player " + playerId + " is not online — skipped their return to the lobby.");
            return;
        }
        World currentWorld = universe.getWorld(playerRef.getWorldUuid());
        if (currentWorld == null) {
            log.accept("Haywire: player " + playerId + " has no world — skipped their return to the lobby.");
            return;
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
            return;
        }
        World targetWorld = currentWorld;
        World lobbyWorld = resolveLobbyWorld(config, log);
        if (lobbyWorld != null) {
            targetWorld = lobbyWorld;
        }
        Transform target = new Transform(returnPoint.x(), returnPoint.y(), returnPoint.z());
        World finalTargetWorld = targetWorld;
        currentWorld.execute(() -> {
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
                playerRef.sendMessage(Message.raw("Haywire: the match is over — welcome back to the lobby!"));
            } catch (RuntimeException error) {
                log.accept("Haywire: return to the lobby failed for " + playerRef.getUsername() + ": " + error);
            }
        });
        log.accept("Haywire: returning " + playerRef.getUsername() + " to the lobby.");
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
        if (!config.isFarmSpawnSet(isFarmer)) {
            log.accept("Haywire: farm spawn for " + (isFarmer ? "the farmer" : "animals")
                    + " is NOT set yet — " + playerRef.getUsername() + " was NOT teleported. "
                    + "Set it with /haywirespawn set --role=" + (isFarmer ? "farmer" : "animal") + " (operator only).");
            playerRef.sendMessage(Message.raw("Haywire: you are " + roleName + "! "
                    + (isFarmer
                            ? "Catch the animals and walk them back to the coop."
                            : "Break things, fill the damage meter, and escape!")));
            playerRef.sendMessage(Message.raw("Haywire: the farm spawn for "
                    + (isFarmer ? "the farmer" : "animals")
                    + " has not been set yet, so you were not teleported. An operator needs to set it with "
                    + "/haywirespawn set --role=" + (isFarmer ? "farmer" : "animal") + "."));
            return;
        }
        // Where they are going. FarmWorld "" means "stay in the
        // world you are already in" (a test farm can just be a
        // fenced-off area of the lobby world). A named farm world
        // that does not exist falls back the same way, with a log.
        World targetWorld = currentWorld;
        World namedWorld = resolveFarmWorld(config, log);
        if (namedWorld != null) {
            targetWorld = namedWorld;
        }
        org.joml.Vector3d spawn = config.farmSpawnPosition(isFarmer);
        Transform target = new Transform(spawn.x(), spawn.y(), spawn.z());
        World finalTargetWorld = targetWorld;
        currentWorld.execute(() -> {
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
                // Role card, sent directly to the player (see
                // CommandReplies for why the direct path is used:
                // context.sendMessage() replies were not reaching
                // players in the live test).
                playerRef.sendMessage(Message.raw("Haywire: you are " + roleName + "! "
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
