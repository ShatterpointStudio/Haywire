package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shatterpointstudio.haywire.config.GameConfig;
import com.shatterpointstudio.haywire.game.GameState;
import com.shatterpointstudio.haywire.game.HaywireGame;
import com.shatterpointstudio.haywire.game.MatchListener;
import com.shatterpointstudio.haywire.game.PadZone;
import com.shatterpointstudio.haywire.game.RolePreference;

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
// APIs on behalf of the match, and it does three jobs:
//   1. PADS (pollPads, once a second): watch where every online
//      player is standing, and queue / unqueue them when they step
//      on / off the animal or farmer pad in the lobby barn. The
//      player is also told in chat when they join, switch pads, or
//      leave the queue (added 2026-12-10, at Alayna's request —
//      before that, joining only showed up in the console log, so
//      the player had no idea they were queued).
//   2. TELEPORT (onScrambleStarted): when the countdown finishes,
//      move every REAL player to their farm spawn and send them
//      their role card in chat. Dummies are skipped — there is no
//      real player behind a dummy id.
//   3. CLEANUP + RETURN (onMatchEnded): despawn dummy bodies,
//      forget who was on which pad, and teleport every REAL player
//      back to the lobby return point, so the next match starts
//      clean and nobody is left standing on the farm. Dummies are
//      skipped here too.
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
    // and forget who was on which pad (the lobby is over).
    @Override
    public void onScrambleStarted(String farmerId, List<String> animalIds, List<String> dummyIds) {
        lastPad.clear();
        for (String animalId : animalIds) {
            teleportPlayer(animalId, false);
        }
        teleportPlayer(farmerId, true);
        dummySpawner.moveBodiesToFarmSpawn();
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
        dummySpawner.clearAll();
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
            returnPlayerToLobby(playerId);
        }
    }

    // The match ended, without a player list (an old-style listener
    // call). Same cleanup, but with nobody to send back — the
    // players were never passed along. WorldBridge itself is never
    // called this way by HaywireGame (it calls the version above),
    // but the method has to exist for the MatchListener interface.
    @Override
    public void onMatchEnded(String reason) {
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
