package com.shatterpointstudio.haywire.world;

// SelectorNpcManager — RETIRED 2026-12-26, do not use.
// =====================================================
// Lobby selectors used to be NPCs kept standing by a
// once-a-second ensure() poll; while the lobby chunk was
// unloaded during a match it respawned them repeatedly
// (~50 per spot, persisted in the world save). Selectors are
// now non-persistent prop display entities with idle animation
// + nameplate, entry-only lifecycle — see SelectorPropManager.
// This stub remains only because the snapshot push route
// cannot delete files from GitHub; safe to delete by hand.
@Deprecated
public final class SelectorNpcManager {
    private SelectorNpcManager() {
    }
}
