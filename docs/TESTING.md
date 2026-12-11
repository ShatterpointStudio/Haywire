# Haywire — Solo Testing with Dummies

You do not need 3 friends online to test the lobby. This page explains
how to test it alone, using test dummies.

## What a dummy is

A dummy is a **test-only stand-in in the lobby queue**. It is not an
AI player, it does not play the game, and it never appears in a real
match unless you explicitly add it. It exists for one job: filling
empty seats so you can test the lobby, the countdown, role assignment
and the match timer by yourself.

What a dummy does:
- Counts toward the minimum (3 animals + 1 farmer = 4 total).
- Stands on a role pad, in the queue sense — it is queued with a
  preference for Animal or Farmer, exactly like a real player.
- Triggers the 60-second countdown when the minimum is reached.
- Gets a role assigned when the countdown finishes — a dummy can be
  picked as the farmer or as an animal, exactly like a real player.
- Then does nothing. There is no real player behind a dummy id, so
  there is nobody to teleport, no model to change, and no points to
  give them. The server log says so for each dummy, so you can check
  that the teleport step *would* have happened for them.

What a dummy never does:
- Earns points, or affects a real player's points.
- Plays a task, gets penned, rescues anyone, or escapes.
- Survives into the next match. Dummies are cleared when a match
  ends, so a test match can never leak into a real game.

A match that contains any dummy is labelled **TEST MATCH** in the
server log, so it can never be mistaken for a real game.

## The command (operator only)

```
/haywiredummy add animal 3     — add 3 dummy animals
/haywiredummy add farmer 1     — add 1 dummy farmer
/haywiredummy remove animal 1  — remove 1 dummy animal
/haywiredummy clear            — remove all dummies
/haywiredummy list             — show the lobby queue (dummies marked)
```

- Only server operators can run it. Hytale gives the command its own
  permission (`shatterpointstudio_haywire.haywiredummy`), and the
  command checks it again before doing anything. A normal player who
  tries it gets "you do not have permission" and nothing happens.
- You can run it from in-game chat or from the server console.
- This is a setup/test tool. Commands are never used during the
  gameplay loop itself — this one only touches the lobby queue.

## Solo test walkthrough

1. Start the server with the plugin loaded. The lobby opens
   automatically (look for "Haywire started — lobby is open" in the log).
2. In-game, run `/haywiredummy add animal 3` and then
   `/haywiredummy add farmer 1` — that is 4 dummies in total (3 animals
   + 1 farmer), exactly the minimum to start a match. (For now, dummies
   are the way to fill the queue, because physical pad detection —
   noticing a real player standing on a pad — is a later piece, so
   you cannot queue yourself yet.)
3. Watch the log: the countdown should start at 60 seconds.
   (For a quicker test, you can temporarily set `LobbyCountdownSeconds`
   to something small like 10 in `config.json` — see docs/CONFIG.md —
   and restart the server first.)
4. Wait for the countdown. The log should show role assignment, then
   "scramble started — 15 seconds", then "the farmer is released",
   then the match timer running.
5. When the timer ends, the log should say the match ended, and
   `/haywiredummy list` should show an empty queue — the dummies are
   gone, and the lobby is clean for a real game.

## What is still simulation-only

Dummies are **queue-only** in this piece. They test the lobby, the
countdown, the roles and the timers — not the visuals. There is no
visible NPC standing on a pad or at a spawn point yet, because Hytale
0.7.7 NPCs are asset-driven (NPC types are defined in asset packs and
spawned through spawners / the SpawnNPCInteraction system), and there
is no simple verified Java call to spawn one. That is a marked TODO
in `HaywireGame` for a later piece: define a simple NPC asset, spawn
it at the pad / spawn marker, and despawn it when the match ends.

Pad detection itself (noticing a real player standing on a physical
pad in the barn) is also a later piece — for now, the queue is filled
by this command, and the pads are the next integration point.
