<p align="center">
  <img src="haywire-logo-final.png" alt="Haywire" width="640">
</p>

# Haywire

**A Hytale chaotic minigame where farm animals try to escape while a farmer tries to keep them all in their pens.**

Haywire is an asymmetrical, Dead by Daylight-style minigame for Hytale 0.8.3. Three to eight animals (in V1, chickens) cause chaos and damage around a farm to fill a damage meter and escape through one of two exit gates. One farmer grabs animals one at a time — left-click to pick up, right-click to set down — and walks them back to their pen. Penned animals are never out forever: a teammate can rescue them. Animals win if over half escape. The farmer wins if the timer runs out with under half escaped, or if all animals are penned at the same time.

This repository is the plugin that makes that game happen. It is a Hytale server plugin, written in Java.

**If you are brand new here, start with [SETUP.md](SETUP.md).** It walks through every program to download, how to open the code, and how to build and run the plugin, step by step. You do not need to know how to program to follow it.

## Status: V1 task stations + damage meter, countdown chat + skip-time

**All five animals (2026-12-24, awaiting live retest):** chicken, pig, cow, sheep and goat are playable (no abilities yet) — lobby selector prop animals (idle animation + fixed-angle image label) to pick your animal (no pick = Chicken, same picks allowed), a pen gate per animal (existing coop = chicken pen; farmer pens only in the correct pen, rescue frees one pen at a time), per-animal config files (`animals/<animal>.yml` / `<animal>.json`: speed, scale for NPC bodies, carry height/weight, grab box, struggle hits), and random-mix dummy animals. Setup + retest: `docs/TESTING.md` "all five animals".

The scaffold is in, and it builds and loads (verified on Alayna's
machine: `mvn package` works and the plugin loads on her local test
server). This commit adds the lobby and game state on top of it:

- **Config loading, for real:** `config.yml` / `animals/chicken.yml` /
  `farmer.yml` are the commented master list of the numbers, and
  Hytale's own config system now loads them as split `lobby/match/tasks/camera/instance/testing.json` + `chicken.json` / `farmer.json` on the server, with the plan's defaults.
  See [docs/CONFIG.md](docs/CONFIG.md) — it explains the YAML/JSON
  split, where the live files are, and the key-by-key mapping.
- **Lobby queue + role assignment:** minimum 4 total (3 animals + 1
  farmer), maximum 9 total (8 animals + 1 farmer). If several players
  want the farmer, one is picked at random; if nobody wants the
  farmer, one is picked at random. The logic is pure Java
  (`LobbyManager`), with no Hytale code in it, so it can be tested
  without a server.
- **Lobby countdown:** 60 seconds once the minimum is queued, more
  players can still join, cancels if the lobby drops below the
  minimum, jumps to 10 seconds when the lobby fills.
- **Adventure rules:** match play is Adventure for everyone (operator
  included) with block damage/breaking/placing refused and the world
  map disabled; no current task allows breaking. Operators build and
  keep the map in the lobby and farm template editor; non-operators
  are Adventure with no map in the lobby too. Pre-match gamemode is
  restored on lobby return.
- **Concurrent matches:** up to `MaxConcurrentMatches` (default 5, match.json) matches run at once, each in its own farm copy with its own dummies, chat, points and end screen. The queue pads reopen as soon as a match launches; at cap the next countdown waits and queued players are told why. Commands are streamlined as `/haywire <area> <action> --named=args` (e.g. `/haywire dummy add --role=animal --count=3`); old forms like `/haywiredummy` still work. **Haywire Wheat** and **Haywire Corn** are creative-only decorative mature-crop blocks (Haywire > Decoration) that place on soil-type blocks like burnt wheat and cannot be harvested.
- **Game state machine:** LOBBY → SCRAMBLE (15 seconds, tasks locked,
  farmer held back) → PLAYING (10-minute timer) → ENDED, then the
  lobby reopens on its own for the next match, driven by a
  once-a-second tick, with every transition logged.
- **Test dummies (solo testing):** an operator-only command,
  `/haywire dummy add --role=animal --count=3` and `/haywire dummy add --role=farmer --count=1`, adds clearly-marked dummy queue
  entries so one person alone can test the lobby, countdown, roles
  and timers. Dummies do nothing in-game, earn no points, and are
  cleared when a match ends. See [docs/TESTING.md](docs/TESTING.md).
- **Physical lobby pads:** stand on the animal pad or the farmer
  pad in the lobby barn to queue (polled once a second); step off
  to leave the queue. Set the pad positions in-game with
  `/haywire pad set --role=animal` / `--role=farmer` (operator only).
- **Teleporting:** when the countdown finishes, real players are
  teleported to their farm spawn (animal / farmer) and sent their
  role card in chat. Dummies are skipped. Farm spawns are set in-game
  with `/haywire spawn set --role=animal` / `--role=farmer` (operator
  only) — a spawn only counts once it has been set, and until then
  that role is not teleported at all, so a default config can never
  teleport a player to the 0, 0, 0 placeholder and kill them.
- **Physical dummy bodies:** a dummy animal gets a visible Chicken
  body by default (`DummyAnimalModelAsset` in `testing.json`
  defaults to "Chicken") and a dummy farmer a Cactee body
  (`DummyFarmerModelAsset` defaults to "Cactee"), at its pad,
  moving to the farm spawn when the match starts, and despawning
  when the match ends. Set a per-role key to "" (empty)
  for no body, or to another real model asset id to change the
  body. The Training Dummy is a decoration block,
  not a model — see [docs/TESTING.md](docs/TESTING.md). Bodies are
  live-session props only: they deliberately do **not** carry a
  `PersistentModel` component, so a body can never be saved into
  the world and come back after a restart (a bug found live on
  2026-12-10). **Dummy chickens are real NPCs:** during a match
  a free dummy animal walks, turns and animates like a regular
  chicken mob, wandering around the farm animal spawn, so the
  farmer has a moving target to grab. Dummy farmers never wander.
- **Queue chat messages:** stepping on a pad tells you in chat
  ("you joined the queue as Animal (1/9 queued)"), switching pads
  sends one message with your new role, stepping off tells you
  that you left the queue, and a full lobby tells you that you
  could not join. The console log lines are unchanged.
- **Lobby countdown chat messages:** every real queued player is
  told in chat when the countdown starts ("match starting in 60
  seconds!"), when 10 seconds are left, and when the match starts
  — plus a message if the countdown is cancelled. Dummies get
  nothing. The 10-seconds message fires exactly once, even when
  the lobby fills and the countdown jumps to 10. Queued players also
  get a big centre-screen countdown for the final 5 seconds on
  the pads (`LobbyCountdownDisplaySeconds` in `lobby.json`, 0 =
  off), and everyone in the match gets one for the whole
  scramble (`ScrambleCountdownDisplaySeconds` in `match.json`,
  0 = whole scramble, -1 = off) — "Hide! Farmer released in"
  for animals, "Farmer released in" for the farmer.
- **Skip time while testing:** `/haywire skip` (operator only, test
  only, no arguments) skips the timed stage that is running — the
  lobby countdown, the scramble, or the match timer — so a match
  can be tested end-to-end without waiting out the full 10-minute
  timer. Every skip is logged with (TEST) in the line. See
  [docs/TESTING.md](docs/TESTING.md).
- **Return to the lobby:** when a match ends, every real player is
  teleported back to the lobby return point and told so in chat
  ("the match is over — welcome back to the lobby!"). Set the
  point in-game with `/haywire lobby set` (operator only, standing
  in the lobby — NOT on a pad, or players are instantly re-queued
  when they land). Until it is set, players stay where they are
  when a match ends, exactly like an unset farm spawn — never
  teleported to 0, 0, 0.
- **Task stations and the damage meter:** up to 6 stations on the
  farm, set in-game with `/haywire task add --name=<name>`
  (operator only; `/haywire task sign` gives the next station's
  sign to place). Approaching a station shows a HUD hint
  ("Right-click the crank feed winch to start"), hovering its
  sign shows just its name in the vanilla crosshair prompt, and
  working it shows a progress bar. Animals right-click to start,
  then press F when the "PRESS NOW!" prompt opens on screen
  (3-second idle,
  2-second window, chat prompt alongside); 3 good hits finish a
  station, a miss loses a hit and alerts the farmer. Each finished
  station adds 1 to the damage meter, shown at the top of the
  screen and in chat to both teams, and banks +50 points to the
  animal who finished it. How many stations are live and how many
  fill the meter scales with lobby size (4/need 3, 5/need 4, 6/need
  5). The F key is a server input action ("Haywire Press",
  rebindable in Settings → Controls); `/haywire press` stays as the
  test harness fallback (see [docs/TESTING.md](docs/TESTING.md)).

- **Pens, rescue and struggle:** the farmer grabs one animal at a
  time — left-click near one (or Q, "Haywire Pickup", rebindable;
  no PvP needed) — carries them in their hands (the animal rides
  as a passenger, like a boat/minecart seat, so it moves smoothly
  with the farmer; the farmer's arms play the hold pose with no
  visible block) to the coop (penning is automatic on arrival;
  the coop is set in-game with `/haywire pen set`, operator only)
  or sets them down with right-click (or G, "Haywire Drop"). A carried
  animal is frozen and struggles with a skill-check: 4 good F
  presses in a row break them free, a press at the wrong moment
  resets progress to 0, and struggling slows the farmer. A
  teammate holds F at the coop for 5 seconds to free every penned
  animal at once. The farmer banks +100 points per pen, and wins
  on the spot if all animals are penned at once. Dummies can be
  grabbed, carried and penned (so pens can be tested solo), and a
  carried dummy struggles a little on its own; `/haywire pen
  testpen` pens one free dummy directly so the rescue hold can be
  tested solo. See [docs/TESTING.md](docs/TESTING.md).

- **Exit gates (simple version, 2026-12-15):** two mirrored
  Lost Civilization door pairs (4 wide x 4 tall, each panel 2
  wide), placed in the template editor with `/haywire exit gate
  --gate=1` and `--gate=2` (stand inside facing out). Damage
  meter full makes them ready; hold F 5 seconds to open one —
  it stays open for every animal for the rest of the match, the
  other gate stays shut, and the farmer cannot close it. Walk
  through and a couple blocks past to escape (+100, +25 bonus
  beyond the over-half threshold). Blocked while over half are
  penned (or you are the last free animal who would leave penned
  teammates behind): rescue first. Escaped animals spectate as
  slightly transparent ghosts in freecam (2026-12-16: custom
  `Haywire_Escaped` gamemode type — fly + no-clip through walls,
  morph off, unlocked third-person camera, V works, cannot
  interact/rescue/be grabbed; opacity 0.55 is a static asset
  value in the `Haywire_EscapedGhost` ModelVFX, not config).
  Match end, shutdown and lobby cleanup exit the ghost type, so
  nobody ghosts into the lobby or the next match. Match ends when
  no free/carried animals remain, timer ends, or all are penned;
  winner is announced. TEST ONLY: `/haywire exit filldamage`
  fills the meter mid-match, `/haywire exit testescape` escapes
  one free dummy. A dramatic group-play gate rework and a
  different door asset come later.
- End screen recap: 90s in the farm copy over a fixed farm
  shot (separate animals-win / farmer-win cameras set in the
  template editor with `/haywire endscreen set --winner=animals`
  / `--winner=farmer`, preview/exit/where), headline from
  match.json, everyone's points ranked, your breakdown
  (tasks/pens/escape/bonus/rescue/consolation), F skips you
  to the lobby after 5s. Unset shot = text over current view.
  Final version dresses the scene (cosmetics/animals,
  smoke/fire); intro splash reuses the shot system.

Not in yet: the logo splash. Animals are morphed into chickens for the
whole round (an entity effect with ModelChange — see
`Server/Entity/Effects/Haywire/Haywire_Chicken.json` to try a
different animal model) and turned human again at match end; the
farmer stays human. The role title ("You are a Chicken" /
"You are the Farmer") is on screen at match start. Points are
partly in — task points (+50 per finished task) and pen points
(+100 per pen) are banked as you go; the end-screen recap is a later piece, one at a time.
Marker-based pad setup (placing a physical item to set a pad, instead of the command) is also still to come.
(Hytale 0.8.1 NPCs are asset-driven, with no simple verified Java
spawn call — see `HaywireGame`).

### Honest build note

What was actually verified for this version, and what was not:

- **Verified:** Java 25 (OpenJDK 25.0.5.1) and Maven 3.8.7 were installed on the build machine. The real Hytale Server 0.8.1 JAR was downloaded from https://maven.hytale.com/release (116 MB, matching the published 0.8.1 build), and all 35 Java files in this project were compiled against it with `javac --release 25` — they compile cleanly, with no warnings. Every Hytale class Haywire uses was also diffed between the 0.8.0 and 0.8.1 JARs with `javap` — no public/protected API changed, so the 0.8.1 bump needed no code changes. (The same compile check caught two real mistakes in the original scaffold draft — see below.)
- **Verified:** the Maven metadata at https://maven.hytale.com/release/com/hypixel/hytale/Server/maven-metadata.xml lists `0.8.1` as both latest and release, so the `0.8.1` dependency in `pom.xml` is a real published version.
- **Verified on Alayna's machine (2026-12-10, for the earlier scaffold build):** `mvn package` runs
  smoothly and the plugin loads on her local test server with the
  launch message in the console. The earlier "not verified" gap for
  the Maven build is now closed for that build — but see the next bullet: this 0.8.1 commit still needs its own `mvn package` on a normal machine.
- **NOT verified in this workspace:** a full `mvn package` run. In
  this build machine, Maven could not download its own plugins from
  Maven Central — the machine's network proxy rejected Maven's
  requests with an SSL error (curl to the same URLs works fine, so
  this is a quirk of that machine, not of this project). The same
  failure happened again for this commit. The Java code itself was
  verified by compiling all 35 Java files directly against the real
  downloaded Hytale Server 0.8.1 JAR with `javac --release 25` (clean
  pass, no warnings — the two old `Entity.getUuid()` deprecation
  warnings went away with the dead interact event), and the task /
  lobby / game-state logic was verified by a 448-check test harness
  (all passing), and the config JSON was verified by a real
  save-and-load round-trip through Hytale's codec (including the
  new task-station slots). But the first `mvn package` of *this*
  commit on a normal machine is still to be confirmed — see
  SETUP.md, step 5.

Two mistakes the compile check caught (so you can see the process working): (1) the first draft of `manifest.json` had `//` comments in it, which are not valid JSON — Hytale would have rejected the plugin. It is now pure JSON, with the explanation moved here. (2) The first draft used `getLogger().info("...")`, which some Hytale guides show but which does **not** exist in the real 0.8.1 API — `getLogger()` returns a Flogger `HytaleLogger`, whose correct call is `getLogger().at(Level.INFO).log("...")`. The code now uses that, and the lifecycle methods match the real base class (`protected setup()` / `start()` / `shutdown()`).

## The V1 plan

The full finalised V1 plan lives in this repo at [docs/Barn-Escape-V1-Plan.md](docs/Barn-Escape-V1-Plan.md). It is the source of truth for every number in this project. If a number in the code and a number in the plan disagree, the plan wins.

Short version of V1 scope:

- **One animal:** Chicken only. **One farmer.** One task type: a Dead by Daylight-style timed button press (3 good hits finish a task).
- **Damage meter:** each finished task adds 1 to an on-screen meter, visible to both teams. When it is full, the 2 exit gates are ready: hold F 5s to open one permanently, then walk through and past it to escape.
- **Scaling:** 3–4 animals → 4 stations, need 3. 5–6 animals → 5 stations, need 4. 7–8 animals → 6 stations, need 5.
- **Timer:** 10 minutes, after a 15-second scramble where the farmer is held behind a fence and tasks are locked.
- **Rescue:** hold interact on a pen for 5 seconds to free a penned animal.
- **Struggle:** 4 successful skill-checks in a row to break free while carried; a failed check resets progress to 0, and struggling slows the farmer.
- **Points:** banked as you earn them (+50 per task, +100 per escape, +100 per pen — drafts), with an end-screen recap and a small consolation for penned animals. No shop in V1.
- **No cosmetics, no animations, no lobby minigames, no private rooms, no VIP in V1.** Those are parked for later.

## Project structure, in plain English

```
haywire/
├── README.md                  You are here. Start here.
├── SETUP.md                   Step-by-step setup for a total beginner.
├── pom.xml                    Maven build file. Tells Maven what Java
│                              version to use and where to get Hytale's code.
├── .gitignore                 Files Git should not upload (build output, etc).
├── docs/
│   ├── V1-PLAN.md             Short summary of the V1 plan.
│   ├── Barn-Escape-V1-Plan.md The full finalised V1 plan.
│   ├── CONFIG.md              How config files work (YAML master list
│   │                          vs the live JSON files Hytale reads).
│   └── TESTING.md             Solo testing with dummies (/haywire dummy).
└── src/main/
    ├── java/com/shatterpointstudio/haywire/
    │   ├── HaywirePlugin.java  The front door. Hytale runs this first.
    │   │                       Loads configs, creates the game, opens
    │   │                       the lobby, runs the once-a-second tick.
    │   ├── commands/
    │   │   ├── HaywireDummyCommand.java  Operator-only test command:
    │   │   │                   /haywire dummy add/remove/clear/list.
    │   │   ├── HaywirePadCommand.java    Operator-only setup command:
    │   │   │                       /haywire pad set/where (pad positions).
    │   │   ├── HaywireSpawnCommand.java  Operator-only setup command:
    │   │   │                       /haywire spawn set/where (farm spawns).
    │   │   ├── HaywireLobbyCommand.java  Operator-only setup command:
    │   │   │                       /haywire lobby set/where (lobby return
    │   │   │                       point — where players land when a
    │   │   │                       match ends).
    │   │   ├── HaywireTaskCommand.java   Operator-only setup command:
    │   │   │                       /haywire task add/list/clear (task
    │   │   │                       stations on the farm).
    │   │   ├── HaywirePenCommand.java    Operator-only setup command:
    │   │   │                       /haywire pen set/where (the coop) and
    │   │   │                       /haywire pen testpen (TEST ONLY: pen
    │   │   │                       one free dummy animal, so the rescue
    │   │   │                       hold can be tested solo).
    │   │   └── HaywirePressCommand.java  TEST harness, any player:
    │   │                           /haywire press (press the skill-check
    │   │                           at the station you stand at — a
    │   │                           stand-in for the interact key).
    │   │   └── HaywireSkipCommand.java   Operator-only TEST command:
    │   │                           /haywire skip (skip the timed stage
    │   │                           that is running right now).
    │   ├── world/              The Hytale side of the match.
    │   │   ├── WorldBridge.java   Pads, teleports, role cards, task
    │   │   │                      stations (polling, prompts, presses,
    │   │   │                      damage-meter chat), pens (grabs,
    │   │   │                      carry effects, rescue holds).
    │   │   ├── HaywireGrabSystem.java  The farmer's left-click grab,
    │   │   │                      through the damage pipeline (farm
    │   │   │                      world PvP must be ON).
    │   │   └── DummySpawner.java  Visible bodies for test dummies
    │   │                          (chicken animals, Cactee farmer),
    │   │                          and the dummy-chicken wander.
    │   ├── config/             Java versions of the config files.
    │   │   ├── GameConfig.java    Main game numbers + Hytale codec.
    │   │   ├── ChickenConfig.java Chicken numbers + Hytale codec.
    │   │   └── FarmerConfig.java  Farmer numbers + Hytale codec.
    │   ├── game/               The match itself.
    │   │   ├── GameState.java     LOBBY, SCRAMBLE, PLAYING, ENDED.
    │   │   ├── HaywireGame.java   Match manager: state machine, timers,
    │   │   │                      task presses (gated by role/state).
    │   │   ├── LobbyManager.java  Lobby queue, countdown, role picks,
    │   │   │                      test dummies. Pure Java, no Hytale.
    │   │   ├── MatchListener.java Hook: "the scramble started" /
    │   │   │                      "the match ended" / task events /
    │   │   │                      lobby countdown moments, for
    │   │   │                      the world side.
    │   │   ├── PadZone.java       Pure maths: "is this point on a pad?"
    │   │   ├── TaskManager.java   Task stations, skill-check windows,
    │   │   │                      damage meter, task points. Pure Java.
    │   │   ├── PenManager.java    Pens, carrying, rescue holds and
    │   │   │                      struggle skill-checks. Pure Java.
    │   │   ├── TaskEvent.java     What happened in the task system, for
    │   │   │                      the world side to show in chat.
    │   │   └── RolePreference.java ANIMAL / FARMER / ANY.
    │   └── setup/              Map building.
    │       └── MarkerType.java    Kinds of physical map markers.
    └── resources/              Files that go INTO the JAR, unchanged.
        ├── manifest.json       The plugin's ID card. Must stay pure JSON
        │                       (no comments) — Hytale parses it as JSON.
        ├── config.yml          Main game numbers (commented master list).
        ├── animals/chicken.yml Chicken numbers (commented master list).
        └── farmer.yml          Farmer numbers (commented master list).
```

### The manifest.json rule

`manifest.json` is the one file in this project that must **not** contain comments. It is real JSON, and Hytale's parser will reject it if it has `//` comments in it. That is why the explanation of each field lives here and in SETUP.md, not inside the file itself:

- `Group`: `ShatterpointStudio` — who made the plugin.
- `Name`: `Haywire` — the plugin's name.
- `Version`: `0.1.0` — our version.
- `Description`: one sentence about the game.
- `Main`: `com.shatterpointstudio.haywire.HaywirePlugin` — the main class, package name included. This must match `HaywirePlugin.java` exactly, or the plugin will not load.
- `ServerVersion`: `>=0.8.3` — needs Hytale 0.8.3 or newer. This field is part of the documented Hytale manifest format.

## How to build and run (short version)

Full steps are in [SETUP.md](SETUP.md). Short version:

1. Install Git, JDK 25, and Maven.
2. Clone this repo.
3. Run `mvn package` in the repo folder.
4. Copy `target/haywire-0.1.0-SNAPSHOT.jar` into your Hytale server's `Mods` folder.
5. Start the server. You should see "Haywire started" in the server log.

## How to change the game without touching code

Edit the numbers in the **live JSON files on the server** —
`lobby/match/tasks/camera/instance/testing.json`, `chicken.json` and `farmer.json` in the plugin's data
folder (the folder is printed in the server log when Haywire starts).
Then restart the server. The full explanation, including the
key-by-key mapping and where the live files are, is in
[docs/CONFIG.md](docs/CONFIG.md).

The commented files in this repo — `src/main/resources/config.yml`,
`src/main/resources/animals/chicken.yml` and
`src/main/resources/farmer.yml` — are the human-readable master list
of the same numbers: every option on its own line, with a comment
above it explaining what it does and listing its default value. Keep
them in sync with any change you make to the live JSON files. Changing
only a `.yml` file does **not** change the game, because Hytale reads
the JSON files, not the YAML ones.

## Solo testing with dummies

Testing alone? The lobby needs 4 players to start, but you can fill
the empty seats with test dummies (operator only):

```
/haywire dummy add --role=animal --count=3
/haywire dummy add --role=farmer --count=1
```

Dummies count toward the minimum, trigger the countdown, and get a
role — then do nothing in-game and earn no points. Full walkthrough:
[docs/TESTING.md](docs/TESTING.md). You can also queue yourself now:
stand on the animal pad or the farmer pad in the lobby barn
(see [docs/TESTING.md](docs/TESTING.md) for how to set the pads up).

## Contributing

Small, clear commits, one change at a time. Every Java file should have comments that explain *why* something is done, not just *what* it does — a total beginner should be able to read the code and follow it. If you add a new Hytale API call, check it against the Hytale docs first and say in the commit where you verified it.
