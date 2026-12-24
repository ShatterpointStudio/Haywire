package com.shatterpointstudio.haywire.commands;

import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.shatterpointstudio.haywire.world.MatchRegistry;
import com.shatterpointstudio.haywire.world.WorldBridge;

// HaywirePressCommand — the TEST HARNESS for pressing a skill-check.
// ===================================================================
// BEGINNER NOTE — what is this file, and why does it exist?
// In the final game, an animal presses the skill-check by pressing
// F while standing at a task station (the Haywire_Press input
// action — see WorldBridge.onHaywirePress). This command is NOT
// that — it is a test harness, a stand-in that lets Alayna test
// the skill-check logic on the live server even if the F-key
// action never fires:
//
//   /haywirepress   — press the skill-check at the station you are standing at
//
// WHY a harness at all? Two honest reasons, both verified while
// building this piece:
//   1. The FIRST press path tried, PlayerInteractEvent, is dead:
//      it is @Deprecated in 0.8.0, nothing in the JAR fires it,
//      and Alayna's live test on 2026-12-10 was completely
//      silent — no event lines at all. It was removed, and the
//      F-key input action replaced it. But the input action is
//      new and unproven live, so the harness stays until the
//      F key is confirmed working on the real server.
//   2. Even if F works, the harness is the fallback that always
//      works: a chat command needs no key binding, no asset
//      pack, and no client support, so it keeps tasks testable
//      on any server.
//
// So: this command does exactly what a real F press would do —
// it calls the same WorldBridge.pressForPlayer() with the same
// player — and the real press path calls the same method too.
// When the F key is confirmed working live, this command can be
// deleted and nothing else changes: the game logic never knew
// which path the press came from.
//
// WHY is it open to EVERYONE (not operator-only)?
// Every animal in a match must be able to press — not just the
// operator. requireNoPermission() (verified in the 0.8.0 JAR:
// it sets openToEveryone to true) makes the command usable by any
// player. The GAME still gates the press: HaywireGame.pressTask()
// refuses presses from the farmer, from dummies, from players
// who are not in the match, and whenever tasks are locked — so an
// open command can never let the wrong person do a task. Being
// able to TYPE the command is not the same as being able to DO
// the task.
//
// WHY AbstractPlayerCommand? It hands over the PlayerRef
// directly, and it only works in-game (the console has no player
// to press for) — which is correct, because a press is a player's
// action, in the world, at a station.
//
// This command is NEVER the final gameplay input, and it says so
// in its description and in docs/TESTING.md. Do not build other
// gameplay on top of it.
public class HaywirePressCommand extends AbstractPlayerCommand {

    // How this command is written in usage and reply text:
    // "/haywirepress" for the old top-level command, "/haywire press"
    // for the subcommand under /haywire (HaywireRootCommand).
    // The name given to super(...) is the matching registered
    // name ("haywirepress" or "press").
    private final String displayPrefix;

    private final WorldBridge worldBridge;

    // Concurrent matches: press dispatch goes through the
    // registry so it lands on the sender's OWN match bridge
    // (worldBridge is the lobby bridge, kept as the fallback
    // for old wiring / players in no match). Null in old wiring.
    private final MatchRegistry registry;

    // name/displayPrefix let this same class run in two places:
    // as the old top-level /haywirepress and as /haywire press
    // (HaywireRootCommand builds the second instance). Only the
    // registered name and the wording of usage/replies differ.
    public HaywirePressCommand(String name, String displayPrefix, WorldBridge worldBridge,
                               MatchRegistry registry) {
        super(name, "Haywire TEST: press the skill-check at the task station you are working (right-click a sign first).");
        this.displayPrefix = displayPrefix;
        this.worldBridge = worldBridge;
        this.registry = registry;
        // Open to everyone: any animal must be able to press.
        // The game gates the press itself (see the class comment).
        requireNoPermission();
    }

    public HaywirePressCommand(String name, String displayPrefix, WorldBridge worldBridge) {
        this(name, displayPrefix, worldBridge, null);
    }

    public HaywirePressCommand(WorldBridge worldBridge, MatchRegistry registry) {
        this("haywirepress", "/haywirepress", worldBridge, registry);
    }

    // Old constructor: the original top-level /haywirepress command,
    // kept so existing registration and tests do not change.
    public HaywirePressCommand(WorldBridge worldBridge) {
        this("haywirepress", "/haywirepress", worldBridge);
    }

    @Override
    protected void execute(CommandContext context, Store<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> store,
                           Ref<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> ref,
                           PlayerRef playerRef, World world) {
        // No permission check here on purpose (see above). The
        // press itself is judged by HaywireGame.pressTask(), which
        // refuses farmers, dummies, non-players and locked tasks.
        // Concurrent matches: route to the sender's own match
        // bridge via the registry; the lobby bridge answers
        // "not in a match" for everyone else, as before.
        if (registry != null) {
            registry.pressForPlayer(playerRef);
        } else {
            worldBridge.pressForPlayer(playerRef);
        }
    }
}
