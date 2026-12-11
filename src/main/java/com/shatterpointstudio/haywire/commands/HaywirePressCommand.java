package com.shatterpointstudio.haywire.commands;

import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.shatterpointstudio.haywire.world.WorldBridge;

// HaywirePressCommand — the TEST HARNESS for pressing a skill-check.
// ===================================================================
// BEGINNER NOTE — what is this file, and why does it exist?
// In the final game, an animal presses the skill-check by pressing
// the interact key while standing at a task station (see
// WorldBridge.onPlayerInteract). This command is NOT that — it is
// a test harness, a stand-in that lets Alayna test the skill-check
// logic on the live server even if the interact event never fires:
//
//   /haywirepress   — press the skill-check at the station you are standing at
//
// WHY a harness at all? Two honest reasons, both verified while
// building this piece:
//   1. PlayerInteractEvent exists in the 0.8.0 JAR and can be
//      registered with getEventRegistry().registerGlobal(...),
//      but the official docs mark it Deprecated, and a community
//      library (PlayerInteractLib) reports it as non-functional
//      in the current API — it had to restore the event itself.
//      So the interact path is registered AND logged, but the
//      live server is the final check that it ever fires. If it
//      does not fire, /haywirepress is the only way to press.
//   2. Even if the event DOES fire, its exact InteractionType for
//      "the player pressed interact" (Use? Secondary?) is
//      unverified — the first events are logged so the live test
//      can tell us which type actually arrives.
//
// So: this command does exactly what a real interact press would
// do — it calls the same WorldBridge.pressForPlayer() with the
// same player — and the real interact path calls the same method
// too. When the interact path is confirmed working live, this
// command can be deleted and nothing else changes: the game logic
// never knew which path the press came from.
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

    private final WorldBridge worldBridge;

    public HaywirePressCommand(WorldBridge worldBridge) {
        // The command name is "haywirepress" and the second string
        // is its description, shown in Hytale's help. It says TEST
        // right in the description, so nobody mistakes it for the
        // real interact input.
        super("haywirepress", "Haywire TEST: press the skill-check at the task station you are standing at (any player).");
        this.worldBridge = worldBridge;
        // Open to everyone: any animal must be able to press.
        // The game gates the press itself (see the class comment).
        requireNoPermission();
    }

    @Override
    protected void execute(CommandContext context, Store<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> store,
                           Ref<com.hypixel.hytale.server.core.universe.world.storage.EntityStore> ref,
                           PlayerRef playerRef, World world) {
        // No permission check here on purpose (see above). The
        // press itself is judged by HaywireGame.pressTask(), which
        // refuses farmers, dummies, non-players and locked tasks.
        worldBridge.pressForPlayer(playerRef);
    }
}
