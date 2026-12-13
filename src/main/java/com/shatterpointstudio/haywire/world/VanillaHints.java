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
//     moment the gate swings).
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
    private static final String[] GATE_IDS = {
            SetupItems.PEN_GATE_ITEM, PenGate.OPEN_GATE_ID};

    private final Consumer<String> log;
    // playerId -> [sign1Key..sign6Key, gateKey] last sent,
    // plus the PlayerRef object it was sent to (reconnect
    // detection).
    private final Map<String, String[]> sentKeys = new HashMap<>();
    private final Map<String, PlayerRef> sentTo = new HashMap<>();
    private boolean warnedFailure;

    public VanillaHints(Consumer<String> log) {
        this.log = log;
    }

    // Send this player their per-slot sign keys (index 1..6
    // in the map; missing slots mean no prompt) and gate key,
    // if anything changed.
    public synchronized void update(PlayerRef playerRef,
                                    Map<Integer, String> signKeysBySlot,
                                    String gateKey) {
        if (playerRef == null || gateKey == null) {
            return;
        }
        String[] keys = new String[7];
        for (int slot = 1; slot <= 6; slot++) {
            String key = signKeysBySlot == null ? null : signKeysBySlot.get(slot);
            keys[slot - 1] = key == null
                    ? com.shatterpointstudio.haywire.game.PromptHints.NONE : key;
        }
        keys[6] = gateKey;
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
                collect(updates, GATE_IDS, null);
            } else {
                // Legacy sign: never a station name.
                collect(updates, new String[]{SetupItems.TASK_SIGN_ITEM},
                        com.shatterpointstudio.haywire.game.PromptHints.NONE);
                for (int slot = 1; slot <= 6; slot++) {
                    collect(updates,
                            new String[]{SetupItems.taskSignItemForSlot(slot)},
                            keys[slot - 1]);
                }
                collect(updates, GATE_IDS, keys[6]);
            }
            if (updates.isEmpty()) {
                return false;
            }
            playerRef.getPacketHandler().writeNoCache(new UpdateBlockTypes(
                    UpdateType.AddOrUpdate, updates, false, false, false, false));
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
    // the base id plus its generated state variants.
    private void collect(Map<Integer, com.hypixel.hytale.protocol.BlockType> updates,
                         String[] baseIds, String hintKey) {
        var assetMap = BlockType.getAssetMap();
        Set<String> ids = new LinkedHashSet<>();
        for (String baseId : baseIds) {
            ids.add(baseId);
            try {
                Set<String> subKeys = assetMap.getSubKeys(baseId);
                if (subKeys != null) {
                    ids.addAll(subKeys);
                }
            } catch (RuntimeException ignored) {
                // No variants registered: base id only.
            }
        }
        for (String id : ids) {
            int index = assetMap.getIndex(id);
            if (index < 0) {
                continue;
            }
            BlockType asset = assetMap.getAsset(index);
            if (asset == null) {
                continue;
            }
            // Copy before touching: toPacket may return a
            // cached packet shared with every other player.
            com.hypixel.hytale.protocol.BlockType copy =
                    new com.hypixel.hytale.protocol.BlockType(asset.toPacket());
            if (hintKey != null) {
                copy.interactionHint = hintKey;
            }
            updates.put(index, copy);
        }
    }
}
