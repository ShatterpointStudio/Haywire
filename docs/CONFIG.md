# Haywire — How Config Files Work

Haywire's settings are split into small files, one per topic, so each
file is easy to understand. There are two sets:

| Live file (server, edit this) | Commented master (repo) | What is in it |
|---|---|---|
| `lobby.json` | `src/main/resources/lobby.yml` | Countdown, role pads, lobby return point |
| `match.json` | `src/main/resources/match.yml` | Timer, player counts, rescue/grab/struggle, points, legacy farm spawns + coop |
| `tasks.json` | `src/main/resources/tasks.yml` | Task scaling, work rules, farmer regress, glow, legacy station slots |
| `camera.json` | `src/main/resources/camera.yml` | Lobby return camera view |
| `instance.json` | `src/main/resources/instance.yml` | Farm template name, arrival, template layout |
| `testing.json` | `src/main/resources/testing.yml` | Test dummy bodies |
| `chicken.json` | `src/main/resources/animals/chicken.yml` | Chicken speed |
| `farmer.json` | `src/main/resources/farmer.yml` | Farmer speed/carry numbers |

`src/main/resources/config.yml` is now just an index pointing here.

## Changing a number

1. Find the topic above and open that live `.json` file in the plugin
   data folder on the server (Haywire logs the folder at startup).
2. Change the value. Keys start with a capital letter, e.g.
   `"LobbyReturnCameraView": "first"`.
3. Restart the server.
4. Mirror the change in the matching `.yml` master if you want to
   keep it, so the two do not drift.

Changing only a `.yml` file does not change the game: Hytale reads
JSON, not YAML.

## Why comments are not in the live files

We tested this against the real Hytale 0.8.2 config codec: a live
JSON file containing a `// comment` failed to load
(`Unexpected character: 2f, '/' expected '"'` — 2f is `/`).
So live JSON cannot carry comments. Instead, every section and every
option is commented in the matching `.yml` master: what it does and
its default value. That is why the config is split into small files.

## Migration from the old single config.json

On first boot with this version, if no split files exist yet and an
old `config.json` is present, Haywire loads it, copies every value
into the new split files, and logs the migration. Your pads, spawns,
stations, coop, template layout and numbers are preserved. After
that, `config.json` is ignored and harmless — you may delete it or
leave it. Obsolete camera-mode/join-override keys in the old file
are read and dropped; they do not come back.

If split files already exist, they win and `config.json` is never
read again. Deleting one split file recreates that topic from
defaults on next start (only that topic resets).

## Camera

`camera.json` has one setting:

| JSON key | YAML key | Default | What it does |
|---|---|---|---|
| `LobbyReturnCameraView` | `lobby_return_camera_view` | `"third"` | View every player is put into, unlocked, when returned to the lobby: `"third"` or `"first"`. Applies regardless of in-game camera; V works immediately after. A typo falls back to `"third"` and logs a warning. |

Match entry camera is fixed by design (proven live): transfer in
your current view, morph, unlocked third person, settle, then lock
third for animals. The farmer's camera is untouched during a match.
There is no join forcing and no key tracking.

## Key-by-key reference

Grouped by topic in the masters; defaults and explanations are in
the `.yml` file for each topic. Summary table:

| JSON key | Default | What it does |
|---|---|---|
| `TimerMinutes` | 10 | Match length, in minutes (starts after the scramble). |
| `MinAnimals` | 3 | Animals needed to start. |
| `MaxAnimals` | 8 | Most animals in a game. |
| `ScrambleSeconds` | 15 | Head start before the farmer is released. |
| `RescueHoldSeconds` | 5 | Hold interact on a pen to rescue, in seconds. |
| `LobbyCountdownSeconds` | 60 | Lobby countdown once the minimum is queued. |
| `LobbyCountdownFullSeconds` | 10 | Countdown jumps to this when the lobby fills. |
| `TaskStations3To4Animals` | 4 | Stations on the map for 3–4 animals. |
| `TasksNeeded3To4Animals` | 3 | Tasks to complete for 3–4 animals. |
| `TaskStations5To6Animals` | 5 | Stations on the map for 5–6 animals. |
| `TasksNeeded5To6Animals` | 4 | Tasks to complete for 5–6 animals. |
| `TaskStations7To8Animals` | 6 | Stations on the map for 7–8 animals. |
| `TasksNeeded7To8Animals` | 5 | Tasks to complete for 7–8 animals. |
| `TaskHitsToComplete` | 3 | Good timed hits to finish one task. Draft. |
| `TaskStationRadius` | 2.0 | Work circle: right-click a sign inside this distance to start; walking beyond it (+0.75) ends work, progress stays. Clamped to 0.5–10. |
| `TaskMaxWorkers` | 2 | Animals that may work one station at once (DbD-style). Clamped to 1–4. |
| `TaskFarmerRegressHits` | 1 | Hits the farmer knocks off a station per right-click while nobody works it. |
| `TaskFarmerRegressCooldownSeconds` | 10 | Per-station cooldown between farmer mess-ups. Clamped to 0–120. |
| `AimPromptRange` | 6.0 | Aim checks (grab/rescue): max distance to a sign/gate/chicken you point at. Clamped to 2–8. |
| `ApproachPromptRange` | 4.5 | Approach HUD hint distance for stations/gate. Clamped to 2–8. |
| `StationGlowEnabled` | true | Active task signs sparkle faint amber while PLAYING (particles on the sign On state, no Light — light pools made entity lighting look strange); completed stations stop. Everyone sees it. |
| `RescueRange` | 3.5 | Aim at the gate + hold F within this distance to rescue. Clamped to 1.5–6. |
| `FarmerGrabRange` | 3.0 | Farmer must look directly at a chicken within this distance to grab. Clamped to 1–6. |
| `MaxBlockBreakReach` | 5.0 | During a match, breaks landing farther than this from the player are cancelled (offset-break guard). Setup outside a match untouched. Clamped to 3–8. |
| `TaskStation1Name` … `TaskStation6Name` | "" | Name of the task station in slot 1 … 6. Empty = no station in that slot. Set with `/haywiretask add --name=<name>` (fills the first empty slot). |
| `TaskStation1X` / `TaskStation1Y` / `TaskStation1Z` … `TaskStation6X` / `TaskStation6Y` / `TaskStation6Z` | 0 | Position of the task station in slot 1 … 6. Only used when that slot has a name. Set with `/haywiretask add` (standing where the station should be). |
| `TaskStation1HasSign` … `TaskStation6HasSign` | false | True when a construction sign block was placed for that slot (`/haywiretask sign`, then place it), so matches do not place a temporary sign block there. Cleared by `/haywiretask add` / `clear`. |
| `TaskStationModelAsset` | "" | **Unused.** Stations with no placed sign get a temporary under-construction sign *block* during matches. A model asset may not reference the sign's `Blocks/` model/texture files — that failed asset validation and shut the server down on 2026-12-11 — so this key is only kept so old `config.json` files still load. A saved `"Haywire_TaskSign"` value is ignored. |
| `StruggleHitsToBreakFree` | 4 | Struggle skill-checks in a row to break free. |
| `PointsPerTask` | 50 | Points per finished task. Draft. |
| `PointsPerEscape` | 100 | Points per escape. Draft. |
| `PointsPerPen` | 100 | Points for the farmer per animal penned. Draft. |
| `PointsConsolationPenned` | 25 | Consolation for penned animals at the end. Draft — the plan agreed on a small consolation but never picked a number; 25 is a starting guess. |
| `LobbyPadWorld` | "default" | The lobby world name. Blank also means "default". Pads, lobby return and dummies only work here; setup elsewhere refuses (Slice 1 wrong-world guards). |
| `LobbyAnimalPadX` / `LobbyAnimalPadY` / `LobbyAnimalPadZ` | 0 | Centre of the animal pad. Set with `/haywirepad set --role=animal`. |
| `LobbyFarmerPadX` / `LobbyFarmerPadY` / `LobbyFarmerPadZ` | 0 | Centre of the farmer pad. Set with `/haywirepad set --role=farmer`. |
| `LobbyPadRadius` | 2.0 | How far from a pad's centre still counts as "on the pad", in blocks. Clamped to 0.5–10. |
| `FarmWorld` | (empty) | World the LEGACY farm layout is in. Empty or the lobby name = legacy farm shares the lobby world (current match). A named world that does not exist fails closed: no teleport, never the player's current world. |
| `FarmTemplateName` | HaywireFarm | Separate-worlds Slice 0 spike: farm template instance-asset name on this server (never packed into the plugin). Create in the writable folder pack: `/instances edit new HaywireFarm --pack=ShatterpointStudio:HaywireMaps` (bare edit new fails 'Cannot edit instances when using launcher assets'), set WorldGen Flat in instance.bson, build via `/haywireinstance edit`. See SETUP.md Step 6c. |
| `InstanceArrivalX` / `InstanceArrivalY` / `InstanceArrivalZ` | 0 | Where a player arrives inside a fresh farm copy. Only used once `InstanceArrivalSet` is true. Set with `/haywireinstance setarrival` in the template edit world. |
| `InstanceArrivalSet` | false | Has the instance arrival been set? False = the instance test refuses to start. |
| `TemplateAnimalSpawnX/Y/Z` + `TemplateAnimalSpawnSet`, `TemplateFarmerSpawnX/Y/Z` + `TemplateFarmerSpawnSet` | 0 / false | TEMPLATE layout farm spawns, written only by `/haywirespawn set` inside the template edit world. Legacy spawns untouched. |
| `TemplateTaskStation1Name` … `TemplateTaskStation6HasSign` | "" / 0 / false | TEMPLATE layout task stations (name, position, placed-sign flag per slot), written only by task setup in the template edit world. |
| `TemplatePenX/Y/Z`, `TemplatePenSet`, `TemplatePenGate*` | 0 / false / -1 | TEMPLATE layout coop + double gate (panels, yaw, interior side, mirrored), written only by pen setup in the template edit world. |
| `FarmAnimalSpawnX` / `FarmAnimalSpawnY` / `FarmAnimalSpawnZ` | 0 | Where animals appear on the farm when the match starts. Only used once `FarmAnimalSpawnSet` is true. |
| `FarmAnimalSpawnSet` | false | Has the animal farm spawn been set? False = animals are NOT teleported at match start. Set by `/haywirespawn set --role=animal`. |
| `FarmFarmerSpawnX` / `FarmFarmerSpawnY` / `FarmFarmerSpawnZ` | 0 | Where the farmer appears on the farm when the match starts. Only used once `FarmFarmerSpawnSet` is true. |
| `FarmFarmerSpawnSet` | false | Has the farmer farm spawn been set? False = the farmer is NOT teleported at match start. Set by `/haywirespawn set --role=farmer`. |
| `LobbyReturnSpawnX` / `LobbyReturnSpawnY` / `LobbyReturnSpawnZ` | 0 | Where players land in the lobby when a match ends. Only used once `LobbyReturnSpawnSet` is true. Set with `/haywirelobby set` — stand in the lobby, NOT on a pad, or players are instantly re-queued when they land. |
| `LobbyReturnSpawnSet` | false | Has the lobby return point been set? False = players are NOT teleported back when a match ends. Set by `/haywirelobby set`. |
| `PenX` / `PenY` / `PenZ` | 0 | Where the chicken coop (pen) is. Only used once `PenSet` is true. Set with `/haywirepen gate` then placing the gate, or `/haywirepen set` (standing where the coop should be). |
| `PenSet` | false | Has the coop been set? False = the farmer can grab animals but cannot pen them. Set by placing the pen gate or `/haywirepen set`. |
| `PenRadius` | 2.0 | How far from the coop's centre counts as pen arrival (farmer carrying an animal walks in), in blocks. Clamped to 0.5–10. |
| `PenGatePromptRadius` | 1.5 | **Legacy, unused** since aim-only prompts (see `RescueRange`). Kept so old files load. |
| `PenGateYawDegrees` / `PenInteriorSide` / `PenHasGateBlock` | -1 / 0 / false | The placed pen gate's facing and which side is the coop interior, captured when you place the gate (interior = opposite where you stood; `/haywirepen flip` swaps it). Old configs load as "no gate known" — re-place the gate once. `PenGateDouble` + `PenGatePanelA/BX/Y/Z` record the double gate's two panel cells (PenX/Z is the centre between them); `PenGateMirrored` records panel B facing the opposite way to panel A (vanilla double-gate pairing, panels swing outwards leaving the wide centre pathway). Old single/identical-panel configs keep working until the gate is re-placed. |
| `PenInteriorOffset` | 0.55 | How far behind the gate penned animals are set down — just over half a block past the gate centre, falling directly on the other side. Clamped to 0.45–0.7; a saved 0.5 (old default) or old 0.75–1.25 value migrates to 0.55 on load. |
| `PenWanderDepth` / `PenWanderLateral` | 1.8 / 0.35 | Penned dummy wander centre: depth inside the pen and sideways off the double-gate seam. Wander radius is 1.0, keep depth − 1.0 ≥ 0.8 so chickens never wedge in the seam. |
| `PenGateOpenSeconds` | 4 | **Legacy, unused**: the gate now stays open (walk-through) until a new chicken is penned. Kept so old files load. |
| `DummyModelAsset` | "Cactee" | **Deprecated** — kept only so old config.json files still load. Dummy bodies now use the per-role keys below; this key is no longer read. |
| `DummyAnimalModelAsset` | "Chicken" | Model asset id for a dummy ANIMAL's visible body. Empty = no body. Dummy animals are chickens now (the Chicken model is proven live for player morphs). |
| `DummyFarmerModelAsset` | "Cactee" | Model asset id for a dummy FARMER's visible body. Empty = no body. The farmer dummy must never look like a chicken. |
| `DummyWanderRadius` | 8.0 | How far a wandering dummy chicken roams from the farm animal spawn, in blocks. Clamped to 2–20. Dummy farmers never wander. |
| `Speed` | 1.0 | Chicken speed, compared to normal walking. |
| `Speed` | 1.15 | Farmer speed. Draft. |
| `CarrySpeedMultiplier` | 0.75 | Farmer speed while carrying an animal. |
| `CarryMountHeight` | 0.58 | How high above the farmer's feet a carried animal rides, in blocks. Lowered from 1.2 to 0.72, then to 0.58, after live testing (too high in first person). Clamped to 0–2. A value already saved in `farmer.json` wins over this default — edit it there to change the height. |
| `CarryMountForwardDistance` | 0.45 | How far in front of the farmer a carried animal rides, in blocks (positive distance). Brought in from 0.7 after live testing. Clamped to 0–2. |
| `RepairSeconds` | 20 | Farmer repair time. **Unused**: farmer station regress is instant right-click (see `TaskFarmerRegressHits`); a timed repair may return later. |

## Safety nets

- **Clamping:** after loading, Haywire clamps numbers into ranges
  that cannot break the game and saves the clamped split files.
  Correct silly values in the file by hand afterwards.
- **Defaults:** a missing key uses the codec default. Deleting a
  whole split JSON file recreates only that topic from defaults.
- **Saved values win:** a value already saved in a live JSON file
  beats a new default in code. Edit the live file to change it.
- **Farmer effect files must match by hand:** farmer speeds are
  applied through entity effect files, so keep them in step:
  `Haywire_Farmer_Speed.json` (1.15) = `farmer.json` `Speed`;
  `Haywire_Carry_Slow.json` (0.75) = `CarrySpeedMultiplier`;
  `Haywire_Struggle_Slow.json` (0.8) has no config entry yet.
