# Haywire — Setup Walkthrough (for a total beginner)

This guide assumes you have never programmed before and have never used Git, Java, or Maven. Follow it in order, one step at a time. If a step fails, stop there and read the error message — it usually tells you exactly what is missing.

**What you are setting up:** a copy of the Haywire code on your computer, a way to turn that code into a file Hytale can run (a JAR file), and a local Hytale test server to try it on.

---

## Step 0 — What each program is for

| Program | What it does | Why you need it |
|---|---|---|
| Git | Downloads code from GitHub and uploads your changes back. | To get the Haywire code and to save your work. |
| GitHub Desktop (optional) | A friendly window for Git, instead of typing commands. | Makes cloning and committing much easier if you dislike the command line. |
| Java 25 JDK | The language Haywire is written in, plus the tools to compile it. You need the **JDK** (Development Kit), not just the JRE — the JRE can only *run* Java, the JDK can also *build* it. | Without it, nothing compiles. Hytale needs Java 25 specifically. |
| Maven | A build tool. It reads `pom.xml`, downloads Hytale's code, compiles ours, and makes the JAR file. | Without it, you would have to do all of that by hand. |
| IntelliJ IDEA Community (or VS Code) | A code editor that understands Java. It shows errors as you type and lets you jump between files. | You *can* edit code in Notepad, but you will be much slower and errors will be much harder to find. |

You do not need to install Hytale itself on this computer to *write* the code, but you do need Hytale (the game) and a Hytale server to *test* it — see Step 5.

---

## Step 1 — Install Git

**Windows:** go to https://git-scm.com/download/win and run the installer. Accept the defaults. When it asks about the default editor, any choice is fine.

**Mac:** open Terminal and run `git --version`. If Git is not there, macOS will offer to install it. Alternatively, install it from https://git-scm.com/download/mac.

**Linux (Ubuntu/Debian):** run `sudo apt install git`.

**Check it worked:** open a terminal / command prompt and type:

```
git --version
```

You should see something like `git version 2.43.0`. Any recent version is fine.

### Optional: GitHub Desktop

If you would rather click buttons than type Git commands, install GitHub Desktop from https://desktop.github.com. It is free. It does the same things as Git, just with a window. The rest of this guide uses typed commands, because they work the same on every computer — but every `git clone` / commit step below has an equivalent button in GitHub Desktop.

---

## Step 2 — Install Java 25 (JDK)

This is the step people get wrong most often, so read it carefully.

1. Go to https://adoptium.net/temurin/releases/ (Adoptium Temurin is the free, standard way to get Java).
2. Pick **Version 25**, **Operating System** = yours (Windows / macOS / Linux), **Architecture** = x64 (unless you know you have an ARM computer), **Package Type** = **JDK** (not JRE).
3. Download and run the installer. On Windows, tick the box that says "Set JAVA_HOME" if you see it — it saves you a step later.
4. Close and reopen your terminal / command prompt after installing. (This matters: a terminal that was already open will not see the new Java.)

**Check it worked:** in a fresh terminal, type:

```
java -version
```

You should see `25` somewhere in the output, for example `openjdk version "25.0.5"`. If you see 21, 17, 8, or "java is not recognized", Java 25 did not install correctly, or an older Java is being found first — go back and check the installer finished, and that you opened a *new* terminal.

**Linux (Ubuntu/Debian) shortcut:** `sudo apt install openjdk-25-jdk`, then check with `java -version` as above.

---

## Step 3 — Install Maven

**Windows:** go to https://maven.apache.org/download.cgi, download the binary zip, unzip it somewhere sensible (for example `C:\Program Files\Apache\maven`), and add its `bin` folder to your PATH. If that sentence meant nothing to you, the easier route is to install Maven through IntelliJ IDEA (Step 4): IntelliJ can download and manage Maven for you.

**Mac:** in Terminal, run `brew install maven` (this needs Homebrew — https://brew.sh — installed first).

**Linux (Ubuntu/Debian):** run `sudo apt install maven`.

**Check it worked:**

```
mvn -version
```

You should see a Maven version and a line saying `Java version: 25`. If Maven reports an older Java, your `JAVA_HOME` is pointing at the old one — fix that before going on, or Maven will try to compile Java 25 code with an old compiler and fail.

---

## Step 4 — Get the code and open it

### 4a. Clone the repo

In a terminal, go to the folder where you keep projects (for example `Documents` or `Desktop`), then run:

```
git clone https://github.com/ShatterpointStudio/Haywire.git
cd Haywire
```

That downloads the code into a new folder called `Haywire` and moves you into it. If you use GitHub Desktop instead: File → Clone Repository → paste the same URL.

### 4b. Open it in IntelliJ IDEA Community (recommended)

1. Download IntelliJ IDEA **Community Edition** (free) from https://www.jetbrains.com/idea/download/ — Community, not Ultimate.
2. Open IntelliJ, choose **Open**, and pick the `Haywire` folder you just cloned.
3. IntelliJ will notice `pom.xml` and ask to import it as a Maven project — say yes. It will download the Hytale server code in the background (this can take a few minutes the first time). Wait until that finishes before judging anything.
4. Set the project JDK to 25: File → Project Structure → Project → SDK → 25. If 25 is not in the list, point it at the JDK you installed in Step 2.

### 4b (alternative). Open it in VS Code

1. Install VS Code from https://code.visualstudio.com, plus the "Extension Pack for Java" from Microsoft in the Extensions tab.
2. Open the `Haywire` folder (File → Open Folder).
3. VS Code will also notice `pom.xml` and offer to import the Maven project — say yes.

### 4c. Look around

Open these files first, in this order — they are the map of the whole project:

1. `README.md` — what the project is.
2. `docs/Barn-Escape-V1-Plan.md` — the full V1 plan. Every number in the code comes from here.
3. `src/main/resources/config.yml` — the game numbers you can change without coding.
4. `src/main/java/com/shatterpointstudio/haywire/HaywirePlugin.java` — the front door. Read its comments.

---

## Step 5 — Build it (turn code into a JAR)

In a terminal, inside the `Haywire` folder, run:

```
mvn package
```

What this does, in plain English: Maven downloads Hytale's server code from https://maven.hytale.com/release, compiles our Java files with Java 25, and packages everything into one file:

```
target/haywire-0.1.0-SNAPSHOT.jar
```

**First-build honesty note:** when the scaffold was written, the Java code was verified by compiling all Java files directly against the real downloaded Hytale Server 0.8.1 JAR with `javac --release 25` — that passed cleanly. A full `mvn package` had *not* yet been run successfully in that build machine, because on that machine Maven could not download its own plugins from Maven Central (the machine's network proxy rejected Maven's requests, while curl to the same URLs worked). **That gap is now closed for the scaffold: Alayna ran `mvn package` on her own machine and it worked smoothly.** The same VM proxy problem still blocks `mvn package` in this build machine for the current commit, so if you pull the latest code, run `mvn package` on your machine again — it is the real check. If it fails, read the error: a "cannot find Java 25" error means Step 2 is wrong, a "could not download" error usually means no internet or a wrong version number in `pom.xml`.

If the build succeeds, you will see `BUILD SUCCESS` at the end. If it fails, do not edit random files to fix it — copy the error message and ask for help with it.

---

## Step 6 — Run it on a local test server

This is how you test the plugin the way the plan intends: a local Hytale server, hosted by you.

1. Install Hytale and start a Hytale server once, following Hytale's own server instructions, so the server creates its folders. (The exact server setup is Hytale's documentation, not this plugin's — it changes between Hytale versions, so follow the version for 0.8.3.)
2. Find the server's `Mods` folder. It is inside the server's folder — if you cannot find it, start the server once and look again, because Hytale creates it on first run.
3. Copy `target/haywire-0.1.0-SNAPSHOT.jar` into that `Mods` folder. Do not unzip it — Hytale reads the JAR file as it is.
4. Start (or restart) the server. In the server log you should see:
   - `Haywire constructed — Barn Escape V1.`
   - `Haywire config loaded from ... — timer 10 min, min 3 animals, max 8 animals, scramble 15s, ...`
   - `Haywire setup complete — lobby and game state ready.`
   - `Haywire started — lobby is open. ...`

   If you see those lines, the plugin loaded and the lobby is open. There is still no game to play yet in the sense of tasks and pens — but the lobby, countdown, roles and timers are real now (see Step 6b below).
5. To change the game numbers, edit the live JSON files — `lobby/match/tasks/camera/instance/testing.json`, `chicken.json`, `farmer.json` — in the plugin's data folder. The folder is printed in the "Haywire config loaded from ..." log line above. Then restart the server. **Do not edit the `.yml` files in the JAR to change the game** — Hytale reads the JSON files, not the YAML ones. The `.yml` files in the repo are the commented master list of the same numbers (see docs/CONFIG.md for the full explanation and the key-by-key mapping). You do not need to recompile just to change a number — but the number only takes effect after a restart.

### Step 6b — Test the lobby alone, with dummies

A match needs at least 4 players (3 animals + 1 farmer), and you are probably testing alone. Use test dummies to fill the empty seats (operator only — see docs/TESTING.md for the full walkthrough):

```
/haywire dummy add --role=animal --count=3
/haywire dummy add --role=farmer --count=1
```

That queues 4 dummies (3 animals + 1 farmer), which is exactly the minimum to start a match. You can also queue yourself now: stand on the animal pad or the farmer pad in the lobby barn (set the pads first with `/haywire pad set --role=animal` / `--role=farmer` — see docs/TESTING.md). **Before any match, set the farm spawns and the coop too** — stand on open, flat ground where the animals should appear and run `/haywire spawn set --role=animal`, then where the farmer should appear and run `/haywire spawn set --role=farmer`, then where the coop should be and run `/haywire pen set`. Until a spawn is set, that role is not teleported at match start (they stay where they are), so nobody is ever sent to the 0, 0, 0 default by mistake — and until the coop is set, the farmer can grab animals but cannot pen them. The countdown should start at 60 seconds in the log, then role assignment, then "scramble started — 15 seconds", then "the farmer is released" and the 10-minute timer. When the timer ends, the match ends, the dummies are cleared, and the lobby reopens on its own — walk back to the barn and the pads work again for the next match, with no server restart. Dummies do nothing in-game and earn no points — they only test the lobby flow.

To make the test quicker, you can temporarily set `LobbyCountdownSeconds` to 10 in `lobby.json` and `ScrambleSeconds` to 5 in `match.json` before restarting the server — and put them back afterwards.

**Port forwarding:** if you want friends to join your local test server from outside your house, that is a router setting (port forwarding), not a plugin setting. That is your setup to handle, and it is separate from this guide.

---

### Step 6c — Separate worlds: the farm template (HaywireMaps pack)

The farm is moving into its own template world: the lobby stays in the
default world, and each match will eventually run in a fresh copy of the
template. The template lives **on your server, never inside the plugin
jar** (you host Haywire yourself and rebuild the farm often, so fast
iteration beats packing it in).

**The writable pack (one-time):** templates can only be edited in a
*writable* asset pack. The launcher assets and the Haywire plugin jar are
read-only — creating a template there fails with *"Cannot edit instances
when using launcher assets"*. So the server needs a folder pack:

1. Stop the server.
2. In the server `mods` folder (the same folder the Haywire jar is in),
   create a folder `HaywireMaps` containing `manifest.json`:
   `{"Group": "ShatterpointStudio", "Name": "HaywireMaps", "Version": "1.0.0", "ServerVersion": ">=0.8.3", "IncludesAssetPack": true}`
   plus empty `Server/Instances/` and `Common/` folders. It must be a
   **folder**, not a zip — folder packs are writable, zip/jar packs are not.
3. Start the server and run `/packs list`. You should see
   `ShatterpointStudio:HaywireMaps` with a folder path.

**Create the template (flat by default):**

```
/instances edit new HaywireFarm --pack=ShatterpointStudio:HaywireMaps
```

Do not enter it yet. Open
`mods/HaywireMaps/Server/Instances/HaywireFarm/instance.bson` in Notepad
and replace the `WorldGen` block so a new farm is **flat grass**
(surface at Y=80, you stand at Y=81):

```json
"WorldGen": {
  "Type": "Flat",
  "Layers": [
    { "From": 76, "To": 79, "BlockType": "Soil_Dirt" },
    { "From": 79, "To": 80, "BlockType": "Soil_Grass" }
  ]
},
```

For an empty void instead, use `"WorldGen": { "Type": "Void" }`.
(`Default_Void` is a template *name*, not a generator config — putting it
in `Config` fails to load. Generator types are `Flat`, `Void`,
`HytaleAssets`.) Save, restart the server, then `/haywire instance edit`
takes you into the template to build. Stand where animals should arrive
and run `/haywire instance setarrival`; return with
`/haywire instance return`.

Haywire also defaults a brand-new farm instance to Flat itself: if the
template has **no saved chunks**, a fresh copy generates the same flat
grass layers. A template that already has saved chunks (for example a
flat world file you swapped in) is never overridden.

**Which world setup belongs where (wrong-world guards):**

- Lobby world (`LobbyPadWorld`, default `lobby`): pads
  (`/haywire pad set --role=animal|farmer`), lobby return
  (`/haywire lobby set`, not on a pad), test dummies
  (`/haywire dummy add --role=animal --count=3`).
- Farm setup — spawns (`/haywire spawn set --role=animal|farmer`), task
  signs (`/haywire task sign`, then place; or
  `/haywire task add --name=rusty_barn_latch`, underscores, no spaces),
  pen gate (`/haywire pen gate`, then place), exit gates
  (`/haywire exit gate --gate=1`, place; `/haywire exit gate --gate=2`,
  place — stand INSIDE the farm facing OUT, 4 blocks wide x 4 tall
  clear each, mirrored partner auto-places beside it, pair 4 wide;
  `/haywire exit where` checks both, `/haywire exit flip --gate=1`
  swaps inside/outside if wrong), end screen shots
  (`/haywire endscreen set --winner=animals` and
  `--winner=farmer`: stand/fly where the camera should be,
  look at the farm; `preview --winner=animals` checks framing,
  `exit` restores camera, `where` shows both; unset never
  blocks a match) — works **only** in the
  template edit world (`/haywire instance edit`). The legacy
  same-world farm is deleted: every match spawns a fresh copy of
  the template and uses this layout. In the lobby, a live copy, or
  any other world, farm setup refuses and says where you are.
- `/haywire instance edit` only from the lobby; `setarrival` only in the
  template edit world; `start` only from the lobby.
- Camera is final (no modes): transfer in queued view, morph,
  unlocked third, settle, lock. Lobby return view is
  `LobbyReturnCameraView` in `camera.json` (`"third"` default or
  `"first"`, unlocked, V works). No join forcing, no key tracking.

**The edit-world lock:** while the template edit world is loaded it holds
the template database lock (`db/LOCK`), and copying the template fails
on Windows. Match start (and `/haywire instance start`) unloads the empty edit world
itself first; if someone is inside it, start refuses with a clear
message instead of a stack trace. If you ever see the LOCK error anyway:
restart the server, do not enter edit, then start from the lobby.

---

### Step 6d — All five animals: selectors + pens (2026-12-24)

Chicken, pig, cow, sheep and goat are playable. Two one-time
setup jobs (matches refuse to start, naming what is missing,
until the pens exist; your existing coop is already the
chicken pen):

**Pen gates** — in the template editor, stand OUTSIDE each
new pen facing in with two blocks of clear fence line and
place its double gate, exactly like the coop:

```
/haywire pen gate --animal=pig
/haywire pen gate --animal=cow
/haywire pen gate --animal=sheep
/haywire pen gate --animal=goat
/haywire pen where
```

**Lobby selectors** — stand in the Lobby where each animal
should stand, facing the way it should face:

```
/haywire animal set --animal=chicken
/haywire animal set --animal=pig
/haywire animal set --animal=cow
/haywire animal set --animal=sheep
/haywire animal set --animal=goat
/haywire animal where
```

Players press F or right-click a selector to pick that
animal (several players may pick the same one; no pick =
Chicken). The farmer can only pen an animal in its own pen,
and rescuing at a pen gate frees only that pen's animals.
Per-animal numbers (speed, carry height/weight, grab box,
struggle hits) are in `animals/<animal>.yml` masters /
`<animal>.json` live files — see `docs/CONFIG.md`. Full
retest script: `docs/TESTING.md`, "all five animals".

## Step 7 — Make a change and save it (your first commit)

1. Edit one small thing — for example, change `timer_minutes` in `src/main/resources/match.yml` from `10` to `9`, then change it back. The point is to practise, not to keep the change.
2. In a terminal in the `Haywire` folder:
   ```
   git status
   git add <the file you changed>
   git commit -m "Practise change: explain what you did in one sentence"
   git push
   ```
   Or do the same with buttons in GitHub Desktop.
3. A good commit message says *what* changed and *why*, in one sentence. "Fix typo" is fine. "Changed stuff" is not — future you will not remember what "stuff" was.

---

## If something goes wrong

- **"java is not recognized" / "mvn is not recognized":** the program is not on your PATH, or you are in an old terminal. Close the terminal, open a new one, and try again.
- **"Unsupported class file major version" or a Java version error:** you are compiling with the wrong Java. Check `java -version` and `mvn -version` — both should say 25.
- **"Could not resolve dependencies" / download errors:** check your internet, and check the version `0.8.3` in `pom.xml` is still the Hytale release version.
- **The plugin does not appear in the server log:** check the JAR is in the `Mods` folder (not `mods` with different capitalisation, and not unzipped), check the server version is 0.8.3, and check `manifest.json` — its `Main` line must match `HaywirePlugin.java` exactly.
- **"manifest.json is invalid":** that file must stay pure JSON — no `//` comments in it. The explanations live in `README.md`, not in the file.
