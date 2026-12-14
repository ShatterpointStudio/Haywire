# Haywire — How Config Files Work

This page explains the one thing about Haywire's config that surprises
most people: **there are two sets of config files, and they are not the
same thing.** Read this before you change a number.

## The short version

| File | Where it lives | What it is for |
|---|---|---|
| `config.yml`, `animals/chicken.yml`, `farmer.yml` | In this repo, under `src/main/resources/` | The **human-readable master list**. Every option is on its own line, with a comment above it explaining what it does and listing its default value. This is where you look a number up. |
| `config.json`, `chicken.json`, `farmer.json` | On the server, in the plugin's data folder (see below) | The **live files Hytale actually reads**. Hytale's config system only understands JSON, not YAML. Change a number here, restart the server, and the game plays differently. |

**To change a number:** edit the JSON file on the server, restart the
server, done. Then, if the change is one you want to keep, make the
same change in the matching `.yml` file in this repo, so the two sets
do not drift apart.

## Why two sets?

Hytale's config system (verified against the real 0.8.0 server code, re-verified on 0.8.1)
works like this:

- A plugin defines its settings in Java with a `BuilderCodec` — a list
  that tells Hytale, for every setting, "the JSON key is X, the type
  is Y, here is how to read it and write it back". See `GameConfig.CODEC`
  in the code for the full list.
- Hytale loads the JSON file during `preLoad()`, and creates it from
  the defaults in the codec if it does not exist yet. Haywire also
  calls `load()` and `save()` in `setup()` to make sure the files exist.
- JSON keys **must start with a capital letter** in Hytale 0.8.1
  ("TimerMinutes", not "timer_minutes"). A lowercase key throws an
  error when the file loads. That is why the JSON keys look different
  from the `snake_case` keys in the `.yml` files.
- JSON **cannot contain comments**. That is the same reason
  `manifest.json` cannot contain comments. So the explanations and
  default values live in the `.yml` files instead — that is what they
  are for.

The `.yml` files are bundled into the JAR (in `src/main/resources`),
so they travel with the plugin, but Hytale never reads them as config.
They are documentation that happens to look like config. If you only
change a `.yml` file and rebuild, the game will **not** change — the
live JSON file on the server wins.

## Where are the live files?

In the plugin's data folder on the server. Haywire logs that folder
when it starts up — look for a line like:

```
Haywire config loaded from /path/to/.../ShatterpointStudio_Haywire — timer 10 min, ...
```

The three files in that folder are `config.json`, `chicken.json` and
`farmer.json`. If they are not there yet, start the server once with
the plugin loaded and Hytale will create them from the defaults.

## Key-by-key mapping

### `config.json` ← `config.yml`

| JSON key (live file) | YAML key (master list) | Default | What it does |
|---|---|---|---|
| `TimerMinutes` | `timer_minutes` | 10 | Match length, in minutes (starts after the scramble). |
| `MinAnimals` | `min_animals` | 3 | Animals needed to start. |
| `MaxAnimals` | `max_animals` | 8 | Most animals in a game. |
| `ScrambleSeconds` | `scramble_seconds` | 15 | Head start before the farmer is released. |
| `RescueHoldSeconds` | `rescue_hold_seconds` | 5 | Hold interact on a pen to rescue, in seconds. |
| `LobbyCountdownSeconds` | `lobby_countdown_seconds` | 60 | Lobby countdown once the minimum is queued. |
| `LobbyCountdownFullSeconds` | `lobby_countdown_full_seconds` | 10 | Countdown jumps to this when the lobby fills. |
| `TaskStations3To4Animals` | `task_stations_3_to_4_animals` | 4 | Stations on the map for 3–4 animals. |
| `TasksNeeded3To4Animals` | `tasks_needed_3_to_4_animals` | 3 | Tasks to complete for 3–4 animals. |
| `TaskStations5To6Animals` | `task_stations_5_to_6_animals` | 5 | Stations on the map for 5–6 animals. |
| `TasksNeeded5To6Animals` | `tasks_needed_5_to_6_animals` | 4 | Tasks to complete for 5–6 animals. |
| `TaskStations7To8Animals` | `task_stations_7_to_8_animals` | 6 | Stations on the map for 7–8 animals. |
| `TasksNeeded7To8Animals` | `tasks_needed_7_to_8_animals` | 5 | Tasks to complete for 7–8 animals. |
| `TaskHitsToComplete` | `task_hits_to_complete` | 3 | Good timed hits to finish one task. Draft. |
| `TaskStationRadius` | `task_station_radius` | 2.0 | Work circle: right-click a sign inside this distance to start; walking beyond it (+0.75) ends work, progress stays. Clamped to 0.5–10. |
| `TaskMaxWorkers` | `task_max_workers` | 2 | Animals that may work one station at once (DbD-style). Clamped to 1–4. |
| `TaskFarmerRegressHits` | `task_farmer_regress_hits` | 1 | Hits the farmer knocks off a station per right-click while nobody works it. |
| `TaskFarmerRegressCooldownSeconds` | `task_farmer_regress_cooldown_seconds` | 10 | Per-station cooldown between farmer mess-ups. Clamped to 0–120. |
| `AimPromptRange` | `aim_prompt_range` | 6.0 | Aim checks (grab/rescue): max distance to a sign/gate/chicken you point at. Clamped to 2–8. |
| `ApproachPromptRange` | `approach_prompt_range` | 4.5 | Approach HUD hint distance for stations/gate. Clamped to 2–8. |
| `StationGlowEnabled` | `station_glow_enabled` | true | Active task signs sparkle faint amber while PLAYING (particles on the sign On state, no Light — light pools made entity lighting look strange); completed stations stop. Everyone sees it. |
| `RescueRange` | `rescue_range` | 3.5 | Aim at the gate + hold F within this distance to rescue. Clamped to 1.5–6. |
| `FarmerGrabRange` | `farmer_grab_range` | 3.0 | Farmer must look directly at a chicken within this distance to grab. Clamped to 1–6. |
| `MaxBlockBreakReach` | `max_block_break_reach` | 5.0 | During a match, breaks landing farther than this from the player are cancelled (offset-break guard). Setup outside a match untouched. Clamped to 3–8. |
| `TaskStation1Name` … `TaskStation6Name` | `task_station_1_name` … `task_station_6_name` | "" | Name of the task station in slot 1 … 6. Empty = no station in that slot. Set with `/haywiretask add --name=<name>` (fills the first empty slot). |
| `TaskStation1X` / `TaskStation1Y` / `TaskStation1Z` … `TaskStation6X` / `TaskStation6Y` / `TaskStation6Z` | `task_station_1_x` / `_y` / `_z` … `task_station_6_x` / `_y` / `_z` | 0 | Position of the task station in slot 1 … 6. Only used when that slot has a name. Set with `/haywiretask add` (standing where the station should be). |
| `TaskStation1HasSign` … `TaskStation6HasSign` | `task_station_1_has_sign` … `task_station_6_has_sign` | false | True when a construction sign block was placed for that slot (`/haywiretask sign`, then place it), so matches do not place a temporary sign block there. Cleared by `/haywiretask add` / `clear`. |
| `TaskStationModelAsset` | `task_station_model_asset` | "" | **Unused.** Stations with no placed sign get a temporary under-construction sign *block* during matches. A model asset may not reference the sign's `Blocks/` model/texture files — that failed asset validation and shut the server down on 2026-12-11 — so this key is only kept so old `config.json` files still load. A saved `"Haywire_TaskSign"` value is ignored. |
| `StruggleHitsToBreakFree` | `struggle_hits_to_break_free` | 4 | Struggle skill-checks in a row to break free. |
| `PointsPerTask` | `points_per_task` | 50 | Points per finished task. Draft. |
| `PointsPerEscape` | `points_per_escape` | 100 | Points per escape. Draft. |
| `PointsPerPen` | `points_per_pen` | 100 | Points for the farmer per animal penned. Draft. |
| `PointsConsolationPenned` | `points_consolation_penned` | 25 | Consolation for penned animals at the end. Draft — the plan agreed on a small consolation but never picked a number; 25 is a starting guess. |
| `LobbyPadWorld` | `lobby_pad_world` | "default" | The lobby world name. Blank also means "default". Pads, lobby return and dummies only work here; setup elsewhere refuses (Slice 1 wrong-world guards). |
| `LobbyAnimalPadX` / `LobbyAnimalPadY` / `LobbyAnimalPadZ` | `lobby_animal_pad_x` / `_y` / `_z` | 0 | Centre of the animal pad. Set with `/haywirepad set --role=animal`. |
| `LobbyFarmerPadX` / `LobbyFarmerPadY` / `LobbyFarmerPadZ` | `lobby_farmer_pad_x` / `_y` / `_z` | 0 | Centre of the farmer pad. Set with `/haywirepad set --role=farmer`. |
| `LobbyPadRadius` | `lobby_pad_radius` | 2.0 | How far from a pad's centre still counts as "on the pad", in blocks. Clamped to 0.5–10. |
| `FarmWorld` | `farm_world` | (empty) | World the LEGACY farm layout is in. Empty or the lobby name = legacy farm shares the lobby world (current match). A named world that does not exist fails closed: no teleport, never the player's current world. |
| `FarmTemplateName` | `farm_template_name` | HaywireFarm | Separate-worlds Slice 0 spike: farm template instance-asset name on this server (never packed into the plugin). Create in the writable folder pack: `/instances edit new HaywireFarm --pack=ShatterpointStudio:HaywireMaps` (bare edit new fails 'Cannot edit instances when using launcher assets'), set WorldGen Flat in instance.bson, build via `/haywireinstance edit`. See SETUP.md Step 6c. |
| `InstanceArrivalX` / `InstanceArrivalY` / `InstanceArrivalZ` | `instance_arrival_x` / `_y` / `_z` | 0 | Where a player arrives inside a fresh farm copy. Only used once `InstanceArrivalSet` is true. Set with `/haywireinstance setarrival` in the template edit world. |
| `InstanceArrivalSet` | `instance_arrival_set` | false | Has the instance arrival been set? False = the instance test refuses to start. |
| `InstanceCameraLockedPrime` | `instance_camera_locked_prime` | false | RETIRED locked-prime experiment (failed live 2026-12-13). Ignored: any saved true loads as false and saves back false. |
| `InstanceCameraMode` | `instance_camera_mode` | "proven" | Instance-spike camera mode: `proven` unlocked prime / `vtrack` proven + V-tracked restore / `vtrackjoin` candidate: join override + auto unlock-lock entry + V-tracked restore / `unlocklockauto` automated unlock-then-lock candidate / `returnpref-noreset|customafter|unlockafter|custombefore|firstafter` reset-order spike / deep-dive `lobbylock`, `unlockthenlock`, `lockaftermove`, `readygated`, `gamemode`, diagnostics `relock`, `morphfirst`, `lockmorph` / `custom`, `delayed` FAILED LIVE 2026-12-14 (comparison only; saved value migrates to proven once). Set with `/haywireinstance camera --mode=proven` etc. Spike only; normal matches always proven. |
| `JoinCameraOverrideEnabled` | `join_camera_override_enabled` | false | vtrackjoin candidate: force `JoinCameraView` on a fresh lobby join so V-tracking starts known. Only active when true AND mode is `vtrackjoin`; selecting vtrackjoin sets it true, any other mode false. Never forces on return-to-lobby or reconnect-into-match. |
| `JoinCameraView` | `join_camera_view` | "first" | View forced on join: `first` or `third` (anything else = first). Change to `third` to make third the join default. |
| `TemplateAnimalSpawnX/Y/Z` + `TemplateAnimalSpawnSet`, `TemplateFarmerSpawnX/Y/Z` + `TemplateFarmerSpawnSet` | `template_animal_spawn_*`, `template_farmer_spawn_*` | 0 / false | TEMPLATE layout farm spawns, written only by `/haywirespawn set` inside the template edit world. Legacy spawns untouched. |
| `TemplateTaskStation1Name` … `TemplateTaskStation6HasSign` | `template_task_station_*` | "" / 0 / false | TEMPLATE layout task stations (name, position, placed-sign flag per slot), written only by task setup in the template edit world. |
| `TemplatePenX/Y/Z`, `TemplatePenSet`, `TemplatePenGate*` | `template_pen_*` | 0 / false / -1 | TEMPLATE layout coop + double gate (panels, yaw, interior side, mirrored), written only by pen setup in the template edit world. |
| `FarmAnimalSpawnX` / `FarmAnimalSpawnY` / `FarmAnimalSpawnZ` | `farm_animal_spawn_x` / `_y` / `_z` | 0 | Where animals appear on the farm when the match starts. Only used once `FarmAnimalSpawnSet` is true. |
| `FarmAnimalSpawnSet` | `farm_animal_spawn_set` | false | Has the animal farm spawn been set? False = animals are NOT teleported at match start. Set by `/haywirespawn set --role=animal`. |
| `FarmFarmerSpawnX` / `FarmFarmerSpawnY` / `FarmFarmerSpawnZ` | `farm_farmer_spawn_x` / `_y` / `_z` | 0 | Where the farmer appears on the farm when the match starts. Only used once `FarmFarmerSpawnSet` is true. |
| `FarmFarmerSpawnSet` | `farm_farmer_spawn_set` | false | Has the farmer farm spawn been set? False = the farmer is NOT teleported at match start. Set by `/haywirespawn set --role=farmer`. |
| `LobbyReturnSpawnX` / `LobbyReturnSpawnY` / `LobbyReturnSpawnZ` | `lobby_return_spawn_x` / `_y` / `_z` | 0 | Where players land in the lobby when a match ends. Only used once `LobbyReturnSpawnSet` is true. Set with `/haywirelobby set` — stand in the lobby, NOT on a pad, or players are instantly re-queued when they land. |
| `LobbyReturnSpawnSet` | `lobby_return_spawn_set` | false | Has the lobby return point been set? False = players are NOT teleported back when a match ends. Set by `/haywirelobby set`. |
| `PenX` / `PenY` / `PenZ` | `pen_x` / `_y` / `_z` | 0 | Where the chicken coop (pen) is. Only used once `PenSet` is true. Set with `/haywirepen gate` then placing the gate, or `/haywirepen set` (standing where the coop should be). |
| `PenSet` | `pen_set` | false | Has the coop been set? False = the farmer can grab animals but cannot pen them. Set by placing the pen gate or `/haywirepen set`. |
| `PenRadius` | `pen_radius` | 2.0 | How far from the coop's centre counts as pen arrival (farmer carrying an animal walks in), in blocks. Clamped to 0.5–10. |
| `PenGatePromptRadius` | `pen_gate_prompt_radius` | 1.5 | **Legacy, unused** since aim-only prompts (see `RescueRange`). Kept so old files load. |
| `PenGateYawDegrees` / `PenInteriorSide` / `PenHasGateBlock` | `pen_gate_yaw_degrees` / `pen_interior_side` / `pen_has_gate_block` | -1 / 0 / false | The placed pen gate's facing and which side is the coop interior, captured when you place the gate (interior = opposite where you stood; `/haywirepen flip` swaps it). Old configs load as "no gate known" — re-place the gate once. `PenGateDouble` + `PenGatePanelA/BX/Y/Z` record the double gate's two panel cells (PenX/Z is the centre between them); `PenGateMirrored` records panel B facing the opposite way to panel A (vanilla double-gate pairing, panels swing outwards leaving the wide centre pathway). Old single/identical-panel configs keep working until the gate is re-placed. |
| `PenInteriorOffset` | `pen_interior_offset` | 0.55 | How far behind the gate penned animals are set down — just over half a block past the gate centre, falling directly on the other side. Clamped to 0.45–0.7; a saved 0.5 (old default) or old 0.75–1.25 value migrates to 0.55 on load. |
| `PenWanderDepth` / `PenWanderLateral` | `pen_wander_depth` / `pen_wander_lateral` | 1.8 / 0.35 | Penned dummy wander centre: depth inside the pen and sideways off the double-gate seam. Wander radius is 1.0, keep depth − 1.0 ≥ 0.8 so chickens never wedge in the seam. |
| `PenGateOpenSeconds` | `pen_gate_open_seconds` | 4 | **Legacy, unused**: the gate now stays open (walk-through) until a new chicken is penned. Kept so old files load. |
| `DummyModelAsset` | `dummy_model_asset` | "Cactee" | **Deprecated** — kept only so old config.json files still load. Dummy bodies now use the per-role keys below; this key is no longer read. |
| `DummyAnimalModelAsset` | `dummy_animal_model_asset` | "Chicken" | Model asset id for a dummy ANIMAL's visible body. Empty = no body. Dummy animals are chickens now (the Chicken model is proven live for player morphs). |
| `DummyFarmerModelAsset` | `dummy_farmer_model_asset` | "Cactee" | Model asset id for a dummy FARMER's visible body. Empty = no body. The farmer dummy must never look like a chicken. |
| `DummyWanderRadius` | `dummy_wander_radius` | 8.0 | How far a wandering dummy chicken roams from the farm animal spawn, in blocks. Clamped to 2–20. Dummy farmers never wander. |

### `chicken.json` ← `animals/chicken.yml`

| JSON key | YAML key | Default | What it does |
|---|---|---|---|
| `Speed` | `speed` | 1.0 | Chicken speed, compared to normal walking. |

### `farmer.json` ← `farmer.yml`

| JSON key | YAML key | Default | What it does |
|---|---|---|---|
| `Speed` | `speed` | 1.15 | Farmer speed. Draft. |
| `CarrySpeedMultiplier` | `carry_speed_multiplier` | 0.75 | Farmer speed while carrying an animal. |
| `CarryMountHeight` | `carry_mount_height` | 0.58 | How high above the farmer's feet a carried animal rides, in blocks. Lowered from 1.2 to 0.72, then to 0.58, after live testing (too high in first person). Clamped to 0–2. A value already saved in `farmer.json` wins over this default — edit it there to change the height. |
| `CarryMountForwardDistance` | `carry_mount_forward_distance` | 0.45 | How far in front of the farmer a carried animal rides, in blocks (positive distance). Brought in from 0.7 after live testing. Clamped to 0–2. |
| `RepairSeconds` | `repair_seconds` | 20 | Farmer repair time. **Unused**: farmer station regress is instant right-click (see `TaskFarmerRegressHits`); a timed repair may return later. |

## Safety nets

- **Clamping:** after loading, Haywire clamps every number into a
  range that cannot break the game (see `clampToSaneRanges()` in each
  config class). A 0-minute timer becomes 1 minute, a negative number
  of animals becomes 1, and so on. This only fixes the values in
  memory for that run — it does not fix the file, so correct the file
  by hand afterwards.
- **Defaults:** if a key is missing from a JSON file, Hytale uses the
  default from the codec. Deleting a whole JSON file is safe: it is
  recreated from the defaults on the next start.
- **Effect files must match the config by hand:** the farmer's
  speeds are applied through entity effect files, not read from
  the config at runtime — so the numbers in the effect files and
  the numbers in `farmer.json` must be kept in step BY HAND:
  - `Haywire_Farmer_Speed.json` (1.15) must match `farmer.json`
    `Speed` (1.15).
  - `Haywire_Carry_Slow.json` (0.75) must match `farmer.json`
    `CarrySpeedMultiplier` (0.75).
  - `Haywire_Struggle_Slow.json` (0.8) has NO config entry — 0.8
    is a judgement call, not a plan-locked number. If it feels
    wrong in play, tune it in the effect file (and give it a
    config entry then).
  If you change one side and not the other, the game silently uses
  the effect file's number. See the comment in each effect file.
