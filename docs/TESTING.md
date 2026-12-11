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
- **Dummies can only be added while the lobby is open.** If a match
  is already running, `/haywiredummy add` refuses with a chat
  message ("a match is already running — wait for it to end").
  That was a real bug found in the live test on 2026-12-10: dummies
  used to queue mid-match and start a second lobby on top of the
  running match. `remove`, `clear` and `list` still work any time —
  cleaning up and looking must always be possible.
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

**You are told in chat when it happens.** Stepping on a pad sends
you a chat message — "you joined the queue as Animal (1/9 queued)"
— switching pads sends one message with your new role (not a leave
message plus a join message), stepping off sends "you stepped off
the pad and left the queue", and if the lobby is full you are told
you could not join. The same joins and leaves are still logged to
the console, as before.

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

**Set the spawns first — this matters.** In the live test on
2026-12-10 the farm spawns were still at their 0, 0, 0 defaults,
and teleporting there put the player at Y=0 (underground) and
killed them. That cannot happen any more: a spawn only counts
once it has been set, and until then that role is NOT teleported
at all — they stay where they are and get a chat message saying
the spawn is not set yet. To set the spawns, stand on open, flat
ground where the spawn should be and run:

```
/haywirespawn set --role=animal   — put the animal spawn where you stand
/haywirespawn set --role=farmer   — put the farmer spawn where you stand
/haywirespawn where               — show where the spawns are now, and whether they are set
```

- This is setup only, like the pad command — it never runs during
  a match. It also only works in-game (the console has nowhere to
  stand). Only operators can run it.
- Setting a spawn saves it into `config.json` straight away (and
  records which world the farm is in), so it survives a restart.
  You can also type the numbers into `config.json` by hand — see
  `FarmAnimalSpawnX/Y/Z`, `FarmFarmerSpawnX/Y/Z`, and the
  `FarmAnimalSpawnSet` / `FarmFarmerSpawnSet` flags in docs/CONFIG.md.
  If you type numbers by hand, set the matching flag to `true`
  yourself, or the spawn still counts as unset.
- `FarmWorld` is empty by default, which means "the same world the
  player is already in" — a test farm can just be a fenced-off area
  of the lobby world. `/haywirespawn set` writes the world you are
  standing in into `FarmWorld`, so the two agree.
- If a farm world name does not exist, the player is teleported
  inside their current world instead, and the log says so.

## Coming back to the lobby when a match ends

When a match ends, every real player is teleported back to the
lobby and told so in chat ("the match is over — welcome back to
the lobby!"). Dummies are skipped — there is no real player behind
a dummy id. Nobody is re-queued on the way back: the lobby queue
was already cleared when the match ended.

**Set the return point first — this matters.** Until it is set,
players are NOT teleported back at all — they stay where they
were on the farm and get a chat message saying how to set it.
That is the same safety rule as the farm spawns: the numbers are
still 0, 0, 0 by default, and Y=0 is underground, so an unset
return point is never treated as a real position. To set it,
stand where players should land and run:

```
/haywirelobby set    — put the lobby return point where you stand
/haywirelobby where  — show where the return point is now, and whether it is set
```

- **Do NOT stand on a pad when you set it.** The pads are polled
  once a second, so a player who lands on a pad is instantly
  re-queued for the next match. Stand a few blocks away from both
  pads, in the barn.
- This is setup only, like the pad and spawn commands — it never
  runs during a match. It also only works in-game (the console has
  nowhere to stand). Only operators can run it.
- Setting the return point saves it into `config.json` straight
  away (and records which world the lobby is in), so it survives
  a restart. You can also type the numbers into `config.json` by
  hand — see `LobbyReturnSpawnX/Y/Z` and the `LobbyReturnSpawnSet`
  flag in docs/CONFIG.md. If you type numbers by hand, set the
  flag to `true` yourself, or the return point still counts as unset.
- If the lobby world name does not exist, the player is teleported
  back inside their current world instead, and the log says so.

## Skipping time while testing (operator only)

Testing a whole match used to mean waiting it out: a 60-second
countdown, a 15-second scramble, and a 10-minute timer, every
single test. Two things changed on 2026-12-10 so that is no
longer necessary:

**The countdown now talks to you in chat.** Every real player
queued gets a chat message at exactly three moments — when the
countdown starts ("match starting in 60 seconds!"), when 10
seconds are left ("10 seconds left!"), and when the match starts
("match starting!"). If the countdown is cancelled because the
queue dropped below the minimum, queued players are told that
too ("countdown cancelled — not enough players."). Dummies get
nothing — there is no real player behind a dummy id. The console
log lines for the countdown are unchanged. A player who joins
mid-countdown does not get a second "starting" message, and the
10-seconds message only ever fires once, even when the lobby
fills and the countdown jumps to 10 seconds. (The big on-screen
countdown in the middle of the screen is a final-version piece,
not V1 — chat is the V1 version.)

**You can skip the timed stage that is running.** Operator only,
test only:

```
/haywireskip   — skip the current stage (no arguments at all)
```

What it skips depends on where the match is:
- Lobby, countdown running — the countdown finishes early and the
  match starts. Queued players still get their "match starting!"
  chat message first.
- Scramble — the farmer is released and the match timer starts.
- Playing — the match ends, as if the timer had run out. Players
  are teleported back to the lobby return point (if you set it).
- Lobby, no countdown running — nothing to skip; the command says
  so and does nothing.

- You can run it from in-game chat or from the server console.
  Only operators can run it — a normal player gets "you do not
  have permission" and nothing is skipped.
- Every skip is logged with (TEST) in the line, so a skipped match
  is never mistaken for a natural one in the log.
- **Only use it while testing.** An operator who runs it during a
  real match WILL skip that match's stage — there is no other
  guard. It cannot be triggered from a pad or a task station; only
  by typing the command.
- There is no way to set an arbitrary timer — skipping the current
  stage is the whole job. If you want a shorter countdown for
  repeated tests, set `LobbyCountdownSeconds` to something small
  like 10 in `config.json` and restart instead (see step 8 of the
  walkthrough below).

## Task stations and the damage meter

This is the core of the game: animals cause chaos by finishing
tasks, and every finished task fills the damage meter by 1. When
the meter is full, the gates are ready (the gates themselves are
the next piece — for now, "full" just means the meter condition
is met, and the log + chat say so).

**How a task works (V1):**
- Stand at a task station — a circle on the farm, 2 blocks across
  by default (the same size as a lobby pad). You are told in chat
  the first time you get close to one in a match ("you found a
  task station — ...").
- While you stand there, the station runs a skill-check cycle:
  it waits 3 seconds, then opens a **PRESS NOW!** window for 2
  seconds and tells you in chat. Press at the right moment:
  - **Press while the window is open = a good hit.** 3 good hits
    finish the station (that number is `TaskHitsToComplete` in
    config.json). The station cannot be redone afterwards.
  - **Press while the window is closed = a miss.** You lose one
    hit of progress (never below 0), and the farmer is told in
    chat where the noise came from.
  - Pressing twice in the same second is ignored — the first
    press already counted, so the second one cannot cost you a hit.
- Each finished station adds 1 to the damage meter, and the animal
  who landed the finishing hit banks **+50 points** immediately
  (bank-as-you-go — the points are already yours even if you get
  penned later). The meter is shown in chat to **both teams**
  ("Damage meter: 2/3") whenever a station finishes, and when
  PLAYING starts ("the damage meter is live — 0/3 tasks done").
- How many stations are live, and how many tasks fill the meter,
  depends on the lobby size — the scaling table from the plan:
  3–4 animals: 4 stations, need 3. 5–6 animals: 5 stations,
  need 4. 7–8 animals: 6 stations, need 5. There is always one
  spare station, so the farmer cannot camp them all.
- Tasks only work in PLAYING. They are locked in the lobby and
  during the 15-second scramble, and only animals can do them —
  the farmer pressing gets "only animals do tasks". Dummies do
  nothing and earn no points, as always.

**How to press — read this, it matters:**
There are TWO ways to press, and they do exactly the same thing:
1. **The interact key (the real way, if it works).** Press
   interact while standing at a station. The plugin listens for
   Hytale's interact event — but that event is reported as
   non-functional in the current Hytale API, so the live server
   is the final check. The plugin logs the first 5 interact
   events it sees ("Haywire: interact event #1 seen: action=..."),
   so check the log: if those lines never appear, the event is
   not firing on this server and only way 2 below works. If they
   DO appear, note which action type they show — that tells Glorp
   which interact the server actually sends.
2. **`/haywirepress` (the test harness, always works).** Type it
   in chat while standing at a station. It calls the exact same
   press as the interact key. It is open to every player (not
   just operators) because every animal must be able to press —
   the game still refuses farmers, dummies, and locked tasks.
   This is a stand-in, clearly labelled TEST in the command's
   description: when the interact key is confirmed working live,
   this command can be deleted and nothing else changes.

**What is NOT real yet (honest list):**
- There is **no on-screen timing bar** and **no on-screen GUI
  damage meter** in V1. The serverside UI system in Hytale 0.8.0
  is demo-only — no simple, verified way to build a HUD from a
  plugin could be found in the server JAR — so the timing is a
  "PRESS NOW!" chat prompt and the meter is chat + log. The
  on-screen bar and meter are a later piece, once a verified way
  to build them is found. A guessed UI that fails live would be
  worse than an honest chat meter that works.
- There is **no glow** on stations either. Particle systems in
  Hytale are asset-pack definitions, not a Java call a plugin can
  make at a position — so the "you found a task station" chat
  message, once per station per match, is the V1 stand-in for
  glow. A real glow is a later piece.
- Farmer repair is **post-V1** and is not built: a finished
  station stays finished for the whole match.

**Setting up the stations (operator only):**

Stations are set up before any match, standing on the farm:

```
/haywiretask add --name=rusty barn latch   — put a station where you stand
/haywiretask add                           — same, with an automatic name
/haywiretask list                          — show all six station slots
/haywiretask clear                         — remove all stations
```

- This is setup only, like the pad and spawn commands — it never
  runs during a match. `add` and `clear` are refused while a match
  is running; `list` always works. It also only works in-game (the
  console has nowhere to stand). Only operators can run it.
- `add` fills the **first empty slot**, so stations are packed
  into slots 1, 2, 3... in the order you add them. That order
  matters: at match start, the FIRST N defined stations are the
  live ones (N from the scaling table above). So add the stations
  in the order you want them to matter — and define **all 6**,
  spread across the farm, or a big game can never fill its meter
  (with 3–4 animals, only the first 4 are live; the other 2 are
  spares for bigger lobbies).
- If you do not give a name, the station gets an automatic one
  from the plan's examples, in slot order: rusty barn latch,
  chew through hay rope, pry loose floorboard, crank feed winch,
  topple feed cart, peck coop padlock. ("Scratch under fence" is
  a seventh example from the plan — use it with --name= if you
  want it.) Names must be unique and 40 characters or fewer.
  One honesty note: whether a name with spaces survives
  Hytale's parser whole is untested — if the station comes out
  named just "rusty", the parser split at the space. Use one
  word or underscores then (for example --name=rusty_latch).
- Setting a station saves it into `config.json` straight away
  (and records which world the farm is in), so it survives a
  restart. You can also type a name and numbers into `config.json`
  by hand — see `TaskStation1Name` / `TaskStation1X/Y/Z` (up to 6)
  and `TaskStationRadius` in docs/CONFIG.md. An empty name ("")
  means "no station in this slot".
- Marker-based station setup (placing a physical item to set a
  station, instead of this command) is a later piece — for now
  stations are set with `/haywiretask`, which is a setup command,
  not a gameplay command.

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
- It moves to the farm spawn when the match starts — using the
  server's own Teleport system, the same one real players use.
  (The first version just changed the body's stored position, and
  the bodies stayed visibly on their pads — the server only tells
  clients about a move when a Teleport is added. That was fixed
  in the 2026-12-10 bug-fix push; the live server is still the
  final check that the bodies visibly move.)
- If that role's farm spawn has not been set yet (see "Teleporting
  to the farm" above), the body stays on its pad and the log says
  why — it is never sent to the 0, 0, 0 placeholder.
- It despawns when the match ends, or when you remove / clear it.

Dummy bodies are live-session props only: they deliberately do
**not** carry a `PersistentModel` component (the "this model
survives saves" component). That was a real bug found on
2026-12-10 — bodies from a previous test were still standing in
the world after a restart, because the removal is queued on the
world thread and a server stopped mid-match can save the world
before the queued removal runs. Without that component a body has
no saved model to come back with. Two honest limits: the
world-save trigger itself could not be proven from the Hytale JAR
alone, so the live server is the final check that new bodies no
longer persist — and bodies already saved into an old world file
are not cleaned up by this change; restarting the world (as was
done for the clean test on 2026-12-10) is the remedy for those.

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
3. Set the farm spawns (do this before any match, or nobody gets
   teleported): stand on open, flat ground where the animals should
   appear and run `/haywirespawn set --role=animal`, then stand
   where the farmer should appear (behind the fence) and run
   `/haywirespawn set --role=farmer`. Check with `/haywirespawn
   where` — both spawns should say SET. If a spawn is not set, that
   role stays where they are at match start, and the log says so.
4. Test the pads: step onto the animal pad. You should get a chat
   message ("you joined the queue as Animal"), the log should say
   you joined the queue, and `/haywiredummy list` should show your
   UUID queued as an animal. Step off: you should get a "left the
   queue" chat message, and the log should say you left the queue.
   Step from one pad straight to the other: you should get ONE
   chat message ("you switched to the Farmer pad"), not two.
   (If you are testing alone, you can also just use dummies for
   the rest of this walkthrough.)
5. Set the lobby return point (do this before any match, or
   nobody is teleported back when it ends): stand in the barn, a
   few blocks away from both pads, and run `/haywirelobby set`.
   Check with `/haywirelobby where` — it should say SET. If it is
   not set, players stay where they are when a match ends, and the
   log says so.
6. Set up the task stations (do this before any match, or there
   is nothing to do tasks on): go to the farm, stand where a
   station should be — spread them across the farm, not all in
   one place — and run `/haywiretask add --name=rusty barn latch`,
   then move to the next spot and run `/haywiretask add
   --name=chew through hay rope`, and so on until you have 6.
   (You can leave the name off and get an automatic one.) Check
   with `/haywiretask list` — it should show 6 defined stations.
   With 3–4 animals only the first 4 are live in a match; the
   other 2 are spares for bigger lobbies.
7. In-game, run `/haywiredummy add --role=animal --count=3` and then
   `/haywiredummy add --role=farmer --count=1` — that is 4 dummies in total (3 animals
   + 1 farmer), exactly the minimum to start a match. **The replies
   should now appear in chat** — that was a bug in the last test
   (replies only showed in the console log). If a reply shows twice,
   or still shows nothing, note it down: that tells Glorp which of
   the two reply paths is actually working on the live server.
8. Watch the log: the countdown should start at 60 seconds.
   You should also see it in chat — "match starting in 60
   seconds!" — then "10 seconds left!" when 10 seconds remain.
   (For a quicker test, you can temporarily set `LobbyCountdownSeconds`
   to something small like 10 in `config.json` — see docs/CONFIG.md —
   and restart the server first. Or, once the countdown is running,
   just type `/haywireskip` to finish it early — see "Skipping time
   while testing" above.)
9. Wait for the countdown — or skip it with `/haywireskip`. The log should show role assignment, then
   "scramble started — 15 seconds", then "the farmer is released",
   then the match timer running. If you queued on a pad, you should
   have been teleported to the farm spawn and seen your role card
   in chat. Dummies are skipped at teleport time — the log says so
   for each dummy. Dummy bodies should move to the farm spawn with
   you; if a spawn was not set, the bodies stay on their pads and
   the log says why.
10. Test a task (you need to be an animal for this — if you were
    picked as the farmer, let the timer run out and try again, or
    queue as an animal next time). During PLAYING, walk to a task
    station: you should get a chat message ("you found a task
    station — ..."). Stand there and wait: after about 3 seconds
    you should get a **"PRESS NOW!"** chat prompt. Press interact
    while the prompt is up — or type `/haywirepress` — and you
    should get "good hit! ... 1/3 hits". Wait for the next prompt
    and press again, twice more: the third good hit should finish
    the station ("... is finished! +50 points. Damage meter:
    1/3.") and the whole match (both teams) should see "task
    complete" in chat. Press once WITHOUT waiting for the prompt:
    that should be a miss ("miss! You lost a little progress...")
    and the farmer should get a "you hear a loud clatter..."
    message. **Check the log for the interact diagnostic:** the
    first 5 interact events are logged ("Haywire: interact event
    #1 seen: action=..."). If those lines never appear, the
    interact event is not firing on this server — say so, and
    keep using `/haywirepress` (that is what it is for). If they
    DO appear, note which action type they show.
11. When the timer ends — or when you skip it with `/haywireskip`
    in PLAYING — the log should say the match ended, and
    `/haywiredummy list` should show an empty queue — the dummies are
    gone, and the lobby is clean for a real game. Any dummy bodies
    should be gone too. **You should be teleported back to the lobby
    return point** (if you set it in step 5) and see "the match is
    over — welcome back to the lobby!" in chat. **The lobby reopens
    on its own when a match ends** — the pads should work again for
    the next match, with no server restart, and you should NOT be
    re-queued just by landing back in the lobby (unless your return
    point is on a pad — move it if that happens). (That was a real
    bug found in the live test on 2026-12-10: the lobby used to stay
    closed after a match, so the pads never worked again.)
12. Console colour: Haywire's log lines should now be cyan in the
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

The damage meter and the skill-check timing are currently shown
in chat, not on screen (see "Task stations and the damage meter"
above): there is no verified on-screen timing bar or GUI meter
in Hytale 0.8.0, and no verified glow for stations — the chat
prompt, the chat meter and the "you found a task station" message
are the V1 stand-ins. `/haywirepress` is a test harness for the
skill-check press, not the final gameplay input: the final input
is the interact key, once it is confirmed working live.
