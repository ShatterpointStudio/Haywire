package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.protocol.UpdateType;
import com.hypixel.hytale.protocol.packets.assets.UpdateBlockTypes;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

// VanillaHints — per-player vanilla crosshair prompt text.
// =========================================================
// BEGINNER NOTE — what is this file?
// The hover prompt over a sign/gate is drawn by the CLIENT
// from the block type's InteractionHint translation key,
// anchored to the crosshair in the middle of the screen —
// exactly like a vanilla gate (Alayna, 2026-12-12). There is
// no server hover event, so Haywire cannot detect the prompt
// showing; instead it puts its own text INTO the vanilla
// prompt: each player is sent their own copy of the sign/gate
// block types with a different hint key (UpdateBlockTypes —
// the pattern the EntitysRealm reference plugin's
// RoleBlockHints uses for killer/survivor prompts, learned
// from it, not copied). Animals read "Hold F to rescue",
// the farmer reads the regress text, and the sign names the
// station nearest/working for that player (PromptHints picks
// the key; this class only sends packets).
//
// RULES:
//   - Send ONLY when a player's key pair changes (role,
//     state, nearest station, hits, penned count). The aim
//     poll runs every 50 ms; packets must not.
//   - Every variant gets the key: the sign, both gate
//     panels' block type, the open-gate fallback variant,
//     and every generated state variant (open/closed door
//     states are their own block types on the client —
//     updating only the base would revert the prompt the
//     moment the gate swings). State variants are enumerated
//     EXPLICITLY via getState().getStateNames() +
//     getBlockForState(name), the EntitysRealm RoleBlockHints
//     way. Do NOT use assetMap.getSubKeys here: in 0.8.1 its
//     sub-key map is never populated, so it returns only the
//     base id — that was the 2026-12-12 hover bug: placed
//     signs sit in their On/Off state variant (inherited
//     hint.none, no prompt) and gate panels in a door state
//     variant (inherited lobby "Press [{key}] to open"),
//     while the packet only updated base types nobody was
//     rendering.
//   - Restore the original block types at match end and
//     shutdown, so the lobby prompt is the base text again.
//   - A reconnected player is a new client with base assets:
//     if the PlayerRef object changes, resend even when the
//     keys look unchanged.
//   - Never mutate the asset's cached packet: copy it first
//     (protocol BlockType copy constructor), then set the
//     hint on the copy.
public final class VanillaHints {

    // Block ids whose hint we own. SetupItems holds the
    // sign/gate item ids (same ids as their blocks). The
    // legacy sign id is included with hint.none so an
    // unmigrated sign never shows a wrong station name.
    // Per-animal pen gate block ids, in AnimalType.ALL order
    // (closed + open variant each).
    private static String[] gateIdsFor(com.shatterpointstudio.haywire.game.AnimalType type) {
        return new String[]{type.penGateItemId(), type.penGateOpenItemId()};
    }

    private final Consumer<String> log;
    // playerId -> [sign1Key..sign6Key, gateKey] last sent,
    // plus the PlayerRef object it was sent to (reconnect
    // detection).
    private final Map<String, String[]> sentKeys = new HashMap<>();
    private final Map<String, PlayerRef> sentTo = new HashMap<>();
    private boolean warnedFailure;
    private boolean loggedFirstSend;

    public VanillaHints(Consumer<String> log) {
        this.log = log;
    }

    // Send this player their per-slot sign keys (index 1..6
    // in the map; missing slots mean no prompt) and gate key,
    // if anything changed.
    public synchronized void update(PlayerRef playerRef,
                                    Map<Integer, String> signKeysBySlot,
                                    Map<String, String> gateKeysByType,
                                    String exit1Key, String exit2Key) {
        if (playerRef == null || gateKeysByType == null) {
            return;
        }
        // [sign1..6, gate(chicken,pig,cow,sheep,goat), exit1, exit2]
        String[] keys = new String[13];
        for (int slot = 1; slot <= 6; slot++) {
            String key = signKeysBySlot == null ? null : signKeysBySlot.get(slot);
            keys[slot - 1] = key == null
                    ? com.shatterpointstudio.haywire.game.PromptHints.NONE : key;
        }
        int gateIndex = 6;
        for (com.shatterpointstudio.haywire.game.AnimalType type
                : com.shatterpointstudio.haywire.game.AnimalType.ALL) {
            String key = gateKeysByType.get(type.id());
            keys[gateIndex++] = key == null
                    ? com.shatterpointstudio.haywire.game.PromptHints.gateLobbyKey(type.id())
                    : key;
        }
        keys[11] = exit1Key == null ? com.shatterpointstudio.haywire.game.PromptHints.EXIT_LOBBY : exit1Key;
        keys[12] = exit2Key == null ? com.shatterpointstudio.haywire.game.PromptHints.EXIT_LOBBY : exit2Key;
        String playerId = playerRef.getUuid().toString();
        String[] previous = sentKeys.get(playerId);
        if (previous != null && sentTo.get(playerId) == playerRef
                && java.util.Arrays.equals(previous, keys)) {
            return; // Nothing changed: no packet churn.
        }
        if (send(playerRef, keys)) {
            sentKeys.put(playerId, keys);
            sentTo.put(playerId, playerRef);
        }
    }

    // Put one player's sign/gate block types back to the
    // shipped base hints (match end). No-op if we never sent
    // them anything.
    public synchronized void restore(PlayerRef playerRef) {
        if (playerRef == null) {
            return;
        }
        String playerId = playerRef.getUuid().toString();
        if (sentKeys.remove(playerId) == null) {
            sentTo.remove(playerId);
            return;
        }
        sentTo.remove(playerId);
        send(playerRef, null);
    }

    // Restore everyone we ever sent to (match end safety net
    // + shutdown). Players who logged out need nothing: their
    // next login starts from the base assets.
    public synchronized void restoreAll() {
        Universe universe = Universe.get();
        for (String playerId : new LinkedHashSet<>(sentKeys.keySet())) {
            PlayerRef playerRef = null;
            if (universe != null) {
                try {
                    playerRef = universe.getPlayer(UUID.fromString(playerId));
                } catch (IllegalArgumentException notAUuid) {
                    // Dummy id: never sent to, nothing to do.
                }
            }
            sentKeys.remove(playerId);
            sentTo.remove(playerId);
            if (playerRef != null) {
                send(playerRef, null);
            }
        }
    }

    // Forget match state without sending (scramble start: the
    // poll overwrites with match keys within 50 ms anyway).
    public synchronized void clear() {
        sentKeys.clear();
        sentTo.clear();
    }

    // Build and send one UpdateBlockTypes packet. Null keys
    // mean "restore the assets' own hints". Returns success.
    private boolean send(PlayerRef playerRef, String[] keys) {
        try {
            Map<Integer, com.hypixel.hytale.protocol.BlockType> updates =
                    new LinkedHashMap<>();
            if (keys == null) {
                collect(updates, new String[]{SetupItems.TASK_SIGN_ITEM}, null);
                for (int slot = 1; slot <= 6; slot++) {
                    collect(updates,
                            new String[]{SetupItems.taskSignItemForSlot(slot)}, null);
                }
                for (com.shatterpointstudio.haywire.game.AnimalType type
                        : com.shatterpointstudio.haywire.game.AnimalType.ALL) {
                    collect(updates, gateIdsFor(type), null);
                }
                collect(updates, new String[]{SetupItems.exitGateItemForSlot(1)}, null);
                collect(updates, new String[]{SetupItems.exitGateItemForSlot(2)}, null);
            } else {
                // Legacy sign: never a station name.
                collect(updates, new String[]{SetupItems.TASK_SIGN_ITEM},
                        com.shatterpointstudio.haywire.game.PromptHints.NONE);
                for (int slot = 1; slot <= 6; slot++) {
                    collect(updates,
                            new String[]{SetupItems.taskSignItemForSlot(slot)},
                            keys[slot - 1]);
                }
                int gateIndex = 6;
                for (com.shatterpointstudio.haywire.game.AnimalType type
                        : com.shatterpointstudio.haywire.game.AnimalType.ALL) {
                    collect(updates, gateIdsFor(type), keys[gateIndex++]);
                }
                collect(updates, new String[]{SetupItems.exitGateItemForSlot(1)}, keys[11]);
                collect(updates, new String[]{SetupItems.exitGateItemForSlot(2)}, keys[12]);
            }
            if (updates.isEmpty()) {
                return false;
            }
            playerRef.getPacketHandler().writeNoCache(new UpdateBlockTypes(
                    UpdateType.AddOrUpdate, updates, false, false, false, false));
            if (!loggedFirstSend) {
                loggedFirstSend = true;
                log.accept("Haywire: vanilla prompt update sent to "
                        + playerRef.getUsername() + " (" + updates.size()
                        + " block types incl. state variants, gate key "
                        + (keys == null ? "base/restore" : keys[6]) + ").");
            }
            return true;
        } catch (RuntimeException error) {
            if (!warnedFailure) {
                warnedFailure = true;
                log.accept("Haywire: could not send vanilla prompt update to "
                        + playerRef.getUsername() + ": " + error
                        + " (prompts fall back to the base sign/gate text).");
            }
            return false;
        }
    }

    // Add every variant of these block ids to the packet map:
    // the base type plus each generated state variant,
    // resolved explicitly per state name (see class comment
    // for why getSubKeys must not be used here).
    private void collect(Map<Integer, com.hypixel.hytale.protocol.BlockType> updates,
                         String[] baseIds, String hintKey) {
        var assetMap = BlockType.getAssetMap();
        for (String baseId : baseIds) {
            BlockType base = assetMap.getAsset(baseId);
            if (base == null) {
                continue;
            }
            addType(updates, assetMap.getIndex(base.getId()), base, hintKey);
            try {
                if (base.getState() != null
                        && base.getState().getStateNames() != null) {
                    for (String stateName : base.getState().getStateNames()) {
                        BlockType stateType = base.getBlockForState(stateName);
                        if (stateType != null) {
                            addType(updates, assetMap.getIndex(stateType.getId()), stateType, hintKey);
                        }
                    }
                }
            } catch (RuntimeException ignored) {
                // No readable states: base type already added.
            }
        }
    }

    // Add one block type (base or state variant) under its
    // own asset index, with this player's hint key on a copy.
    private void addType(Map<Integer, com.hypixel.hytale.protocol.BlockType> updates,
                         int index, BlockType type, String hintKey) {
        if (index < 0) {
            return;
        }
        // Copy before touching: toPacket may return a
        // cached packet shared with every other player.
        com.hypixel.hytale.protocol.BlockType copy =
                new com.hypixel.hytale.protocol.BlockType(type.toPacket());
        if (hintKey != null) {
            copy.interactionHint = hintKey;
        }
        updates.put(index, copy);
    }
}
