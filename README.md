# Haywire

**A Hytale chaotic minigame where farm animals try to escape while a farmer tries to keep them all in their pens.**

Haywire is an asymmetrical, Dead by Daylight-style minigame for Hytale 0.7.7. Three to eight animals (in V1, chickens) cause chaos and damage around a farm to fill a damage meter and escape through one of two exit gates. One farmer grabs animals one at a time — left-click to pick up, right-click to set down — and walks them back to their pen. Penned animals are never out forever: a teammate can rescue them. Animals win if over half escape. The farmer wins if the timer runs out with under half escaped, or if all animals are penned at the same time.

This repository is the plugin that makes that game happen. It is a Hytale server plugin, written in Java.

**If you are brand new here, start with [SETUP.md](SETUP.md).** It walks through every program to download, how to open the code, and how to build and run the plugin, step by step. You do not need to know how to program to follow it.

## Status: V1 scaffold

This is the first commit: a scaffold, not a finished game. The project builds (or is meant to build — see the honest build note below), the plugin loads and logs messages, and the config files are in place. There is no lobby logic, no tasks, no damage meter, no pens, and no morph yet. Those are added in small steps after this, one system at a time.

### Honest build note

What was actually verified when this scaffold was created, and what was not:

- **Verified:** Java 25 (OpenJDK 25.0.5.1) and Maven 3.8.7 were installed on the build machine. The real Hytale Server 0.7.7 JAR was downloaded from https://maven.hytale.com/release (108 MB, matching the published 0.7.7 build), and all 7 Java files in this project were compiled against it with `javac --release 25` — they compile cleanly. That check caught two real mistakes in the first draft (see below), which were fixed before pushing.
- **Verified:** the Maven metadata at https://maven.hytale.com/release/com/hypixel/hytale/Server/maven-metadata.xml lists `0.7.7` as both latest and release, so the `0.7.7` dependency in `pom.xml` is a real published version.
- **NOT verified:** a full `mvn package` run. In the build machine, Maven could not download its own plugins from Maven Central — the machine's network proxy rejected Maven's requests (curl to the same URLs worked fine, so this is a quirk of that machine, not of this project). A successful `mvn package` on a normal machine with JDK 25 and Maven is still the first thing to verify after cloning — see SETUP.md, step 5. If it fails, the error message is the next clue, not a reason to panic.

Two mistakes the compile check caught (so you can see the process working): (1) the first draft of `manifest.json` had `//` comments in it, which are not valid JSON — Hytale would have rejected the plugin. It is now pure JSON, with the explanation moved here. (2) The first draft used `getLogger().info("...")`, which some Hytale guides show but which does **not** exist in the real 0.7.7 API — `getLogger()` returns a Flogger `HytaleLogger`, whose correct call is `getLogger().at(Level.INFO).log("...")`. The code now uses that, and the lifecycle methods match the real base class (`protected setup()` / `start()` / `shutdown()`).

## The V1 plan

The full finalised V1 plan lives in this repo at [docs/Barn-Escape-V1-Plan.md](docs/Barn-Escape-V1-Plan.md). It is the source of truth for every number in this project. If a number in the code and a number in the plan disagree, the plan wins.

Short version of V1 scope:

- **One animal:** Chicken only. **One farmer.** One task type: a Dead by Daylight-style timed button press (3 good hits finish a task).
- **Damage meter:** each finished task adds 1 to an on-screen meter, visible to both teams. When it is full, the 2 exit gates are ready, and escaping needs one final skill-check at a gate.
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
│   └── Barn-Escape-V1-Plan.md The full finalised V1 plan.
└── src/main/
    ├── java/com/shatterpointstudio/haywire/
    │   ├── HaywirePlugin.java  The front door. Hytale runs this first.
    │   ├── config/             Java versions of the config files.
    │   │   ├── GameConfig.java    Main game numbers.
    │   │   ├── ChickenConfig.java Chicken numbers.
    │   │   └── FarmerConfig.java  Farmer numbers.
    │   ├── game/               The match itself (scaffold only for now).
    │   │   ├── GameState.java     LOBBY, SCRAMBLE, PLAYING, ENDED.
    │   │   └── HaywireGame.java   Match manager. TODOs only, no logic yet.
    │   └── setup/              Map building.
    │       └── MarkerType.java    Kinds of physical map markers.
    └── resources/              Files that go INTO the JAR, unchanged.
        ├── manifest.json       The plugin's ID card. Must stay pure JSON
        │                       (no comments) — Hytale parses it as JSON.
        ├── config.yml          Main game numbers. Edit these, not code.
        ├── animals/chicken.yml Chicken numbers.
        └── farmer.yml          Farmer numbers.
```

### The manifest.json rule

`manifest.json` is the one file in this project that must **not** contain comments. It is real JSON, and Hytale's parser will reject it if it has `//` comments in it. That is why the explanation of each field lives here and in SETUP.md, not inside the file itself:

- `Group`: `ShatterpointStudio` — who made the plugin.
- `Name`: `Haywire` — the plugin's name.
- `Version`: `0.1.0` — our version.
- `Description`: one sentence about the game.
- `Main`: `com.shatterpointstudio.haywire.HaywirePlugin` — the main class, package name included. This must match `HaywirePlugin.java` exactly, or the plugin will not load.
- `ServerVersion`: `>=0.7.7` — needs Hytale 0.7.7 or newer. This field is part of the documented Hytale manifest format.

## How to build and run (short version)

Full steps are in [SETUP.md](SETUP.md). Short version:

1. Install Git, JDK 25, and Maven.
2. Clone this repo.
3. Run `mvn package` in the repo folder.
4. Copy `target/haywire-0.1.0-SNAPSHOT.jar` into your Hytale server's `Mods` folder.
5. Start the server. You should see "Haywire started" in the server log.

## How to change the game without touching code

Edit the numbers in `src/main/resources/config.yml`, `src/main/resources/animals/chicken.yml`, or `src/main/resources/farmer.yml`. Every option is on its own line, with a comment above it explaining what it does and listing its default value. Save, restart the server, done.

## Contributing

Small, clear commits, one change at a time. Every Java file should have comments that explain *why* something is done, not just *what* it does — a total beginner should be able to read the code and follow it. If you add a new Hytale API call, check it against the Hytale docs first and say in the commit where you verified it.
