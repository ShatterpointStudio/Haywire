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
  that the teleport step *would* have happened for them. (By default
  the dummy's Cactee body does move to the farm spawn when the match
  starts — the body is just a visible stand-in, the dummy still does
  nothing.)

What a dummy never does:
- Earns points, or affects a real player's points.
- Plays a task, gets penned, rescues anyone, or escapes.
- Survives into the next match. Dummies are cleared when a match
  ends, so a test match can never leak into a real game.

A match that contains any dummy is labelled **TEST MATCH** in the
server log, so it can never be mistaken for a real game.

## The command (operator only)

```
/haywiredummy add --role=animal --count=3     — add 3 dummy animals
/haywiredummy add --role=farmer --count=1     — add 1 dummy farmer
/haywiredummy remove --role=animal --count=1  — remove 1 dummy animal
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
- **Why `--role=` and `--count=`?** Hytale parses arguments by shape:
  the action (`add`) has no default, so it stays positional — but
  `role` and `count` have defaults, so Hytale treats them as *named*
  arguments. Writing `/haywiredummy add animal 3` silently runs with
  the defaults instead of the values you typed (that was a real bug
  found in the live test on 2026-12-10). Always use the named form.

## Setting up the lobby pads (operator only)

The pads are physical circles in the lobby barn. A player standing
on the animal pad queues as an animal; standing on the farmer pad
queues as the farmer; stepping off unqueues them. The plugin checks
positions once a second, so there is a tiny delay (under a second)
between stepping on a pad and joining the queue.

To place the pads, stand where the pad should be in-game and run:

```
/haywirepad set --role=animal   — put the animal pad where you stand
/haywirepad set --role=farmer   — put the farmer pad where you stand
/haywirepad where               — show where the pads are now
```

- This is setup only, like the dummy command — it never runs during
  a match. It also only works in-game (the console has nowhere to
  stand). Only operators can run it.
- Setting a pad saves it into `config.json` straight away (and
  records which world the barn is in), so it survives a restart.
  You can also type the numbers into `config.json` by hand — see
  `LobbyPadWorld`, `LobbyAnimalPadX/Y/Z`, `LobbyFarmerPadX/Y/Z` and
  `LobbyPadRadius` in docs/CONFIG.md.
- The default radius is 2 blocks (a 4-block-wide circle). If your
  barn floor has a pattern, build the pads that wide so players can
  see where to stand.
- Until the pads are set, they sit at 0, 0, 0 in the default world —
  roughly the spawn area. Good enough to test that pads work, not
  good enough for a real barn.
- Marker-based pad setup (placing a physical item to set a pad,
  instead of this command) is the next step after this piece.

## Teleporting to the farm

When the countdown finishes, every real player is teleported to
their farm spawn and sent their role card in chat ("you are a
Chicken!" / "you are the Farmer!"). Dummies are skipped — there is
no real player behind a dummy id.

- The farm spawns are `FarmAnimalSpawnX/Y/Z` and
  `FarmFarmerSpawnX/Y/Z` in `config.json` (see docs/CONFIG.md).
  Until they are set, they are also 0, 0, 0 — so for a first test,
  stand in an open area and the teleport will land you roughly
  where you already are. For a real test, pick two spots on the
  farm and type the numbers in.
- `FarmWorld` is empty by default, which means "the same world the
  player is already in" — a test farm can just be a fenced-off area
  of the lobby world. Set it to a world name only once there is a
  separate farm world to teleport into.
- If a farm world name does not exist, the player is teleported
  inside their current world instead, and the log says so.

## Dummy bodies — the Training Dummy problem

By default, dummies now have a **Cactee body**: `DummyModelAsset`
in `config.json` defaults to `"Cactee"`. That is deliberate, because of
something found while building this piece:

**The Training Dummy is a decoration block, not a mob.** In Hytale
it is the item `Tinkering_Target_Dummy`, crafted at the Workbench —
you place it like furniture. There is no "TrainingDummy" entry in
Hytale's model list, so there is no model id we can spawn that *is*
a Training Dummy. Inventing one would just fail silently.

"Cactee" was chosen instead (2026-12-10, at Alayna's request): it is
a real model asset id, listed in the Hytale models catalog and in
the hytalemodding.dev Entities / AssetMap list. Set `DummyModelAsset`
to `""` (empty) in `config.json` to go back to invisible, queue-only
dummies, or to another real model asset id to change the body.
Then a dummy gets a visible body:

- It appears at its pad when you add it.
- It moves to the farm spawn when the match starts.
- It despawns when the match ends, or when you remove / clear it.

If the id does not exist, the dummy gets no body and the log says
so (once per id) — the match still works fine. A future piece could
place the actual Training Dummy *block* at a pad instead; that is a
block-placement job, not an entity job, and it is not in this piece.
One more honesty note: no manifest dependency was added for entity
spawning in this piece. The spawning code only uses core classes
from the server JAR, but if dummy bodies fail to appear with an
error about a missing module, the first thing to try is adding
`Hytale:EntityModule` to the manifest's `Dependencies` — the exact
JSON shape for that was not verified, so it was left out rather
than guessed.

## Solo test walkthrough

1. Start the server with the plugin loaded. The lobby opens
   automatically (look for "Haywire started — lobby is open" in the log).
   The log line also says which timer the tick runs on — "Tick runs on
   Hytale's TaskRegistry" or "runs on a plain Java timer instead".
   Either one is fine; note which one you see.
2. Set the pads: stand where the animal pad should be and run
   `/haywirepad set --role=animal`, then stand where the farmer pad
   should be and run `/haywirepad set --role=farmer`. Check with
   `/haywirepad where` — the reply should appear in chat.
3. Test the pads: step onto the animal pad. The log should say you
   joined the queue, and `/haywiredummy list` should show your UUID
   queued as an animal. Step off: the log should say you left the
   queue. (If you are testing alone, you can also just use dummies
   for the rest of this walkthrough.)
4. In-game, run `/haywiredummy add --role=animal --count=3` and then
   `/haywiredummy add --role=farmer --count=1` — that is 4 dummies in total (3 animals
   + 1 farmer), exactly the minimum to start a match. **The replies
   should now appear in chat** — that was a bug in the last test
   (replies only showed in the console log). If a reply shows twice,
   or still shows nothing, note it down: that tells Glorp which of
   the two reply paths is actually working on the live server.
5. Watch the log: the countdown should start at 60 seconds.
   (For a quicker test, you can temporarily set `LobbyCountdownSeconds`
   to something small like 10 in `config.json` — see docs/CONFIG.md —
   and restart the server first.)
6. Wait for the countdown. The log should show role assignment, then
   "scramble started — 15 seconds", then "the farmer is released",
   then the match timer running. If you queued on a pad, you should
   have been teleported to the farm spawn and seen your role card
   in chat. Dummies are skipped at teleport time — the log says so
   for each dummy.
7. When the timer ends, the log should say the match ended, and
   `/haywiredummy list` should show an empty queue — the dummies are
   gone, and the lobby is clean for a real game. Any dummy bodies
   should be gone too.
8. Console colour: Haywire's log lines should now be cyan in the
   console (the log file stays plain text). If they are not, note
   it — the colour depends on the console supporting ANSI codes.

## What is still simulation-only

Dummies have a visible Cactee body by default (see "Dummy bodies"
above). Set `DummyModelAsset` to `""` (empty) to go back to
queue-only, invisible dummies — then they test the lobby, the
countdown, the roles and the timers, not the visuals. Marker-based
pad setup (placing a physical item to set a pad) is also still to
come — for now pads are set with `/haywirepad`, which is a setup
command, not a gameplay command.

The role card is currently a chat message ("you are a Chicken!"),
not a title / logo splash on screen — the splash is a later piece.
