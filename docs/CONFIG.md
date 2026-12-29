# Haywire — How Config Files Work

Haywire's settings are split into small files, one per topic, so each
file is easy to understand. There are two sets:

| Live file (server, edit this) | Commented master (repo) | What is in it |
|---|---|---|
| `lobby.json` | `src/main/resources/lobby.yml` | Countdown, role pads, lobby return point |
| `match.json` | `src/main/resources/match.yml` | Timer, player counts, rescue/grab/struggle, points, pen + exit-gate tuning, end screen recap (duration/skip/texts) |
| `tasks.json` | `src/main/resources/tasks.yml` | Task scaling, work rules, farmer regress, glow |
| `camera.json` | `src/main/resources/camera.yml` | Lobby return camera view |
| `instance.json` | `src/main/resources/instance.yml` | Farm template name, arrival, farm layout (spawns/stations/coop/exit gates/end screen shots) |
| `testing.json` | `src/main/resources/testing.yml` | Test dummy bodies |
| `chicken.json` | `src/main/resources/animals/chicken.yml` | Chicken numbers (below) |
| `pig.json` | `src/main/resources/animals/pig.yml` | Pig numbers |
| `cow.json` | `src/main/resources/animals/cow.yml` | Cow numbers |
| `sheep.json` | `src/main/resources/animals/sheep.yml` | Sheep numbers |
| `goat.json` | `src/main/resources/animals/goat.yml` | Goat numbers |
| `farmer.json` | `src/main/resources/farmer.yml` | Farmer speed/carry numbers |

`src/main/resources/config.yml` is now just an index pointing here.

## Animals (2026-12-24)

Five playable animals — chicken, pig, cow, sheep, goat — each
with its own live JSON + commented master above. Keys per
animal: `Speed`, `Scale` (NPC dummy/selector bodies; the
pig is 1.35 and its morph names the `Haywire_Pig_Big` model
asset at the same fixed 1.35, since the morph effect has no
scale setting — change both together), `CarryHeight`,
`CarryForwardDistance`, `CarrySpeedMultiplier` (how much
carrying this animal slows the farmer — its weight),
`GrabHalfWidth`, `GrabHalfHeight`, `GrabCentreHeight` (the
box the farmer must point at to grab it), and
`StruggleHitsToBreakFree`, and
`VaultingEnabled` (can this animal vault/mantle over
ledges and fences in a match; default `false` for all five
— vaulting off for animals in play, farmer and lobby
unaffected; set `true` in one animal's JSON to give only
that animal vaulting back), and
`SelectorNameplateOffset` (extra blocks raising the floating
lobby selector image label above that animal's model top; 0 = just
above the head, cow/goat default 0.15, sheep 0.10 for
 horns/ears). Defaults: chicken fast/small
(live-proven numbers), cow slow/big/heavy but breaks free
in 3 hits, pig/sheep/goat in the middle. An existing
`chicken.json` with only `Speed` keeps its saved speed and
picks up the new keys at chicken defaults.

Two numbers also live in asset files and must be kept in
step by hand: `Speed` is baked into the morph effect
(`Haywire_<Animal>.json`, chicken has none — 1.0 is normal)
and `CarrySpeedMultiplier` into the carry-slow effect
(`Haywire_Carry_Slow[_<Animal>].json`), both under
`Server/Entity/Effects/Haywire/` in the jar.

Chicken kit keys (`chicken.json` only, 2026-12-26):
`SpeedBurstCooldownSeconds` 15, `SpeedBurstDurationSeconds` 3
(multiplier 1.6 baked into `Haywire_Chicken_SpeedBurst.json`),
`EggCooldownSeconds` 15, `EggRange` 18, `EggBlindSeconds` 3,
`FlutterGlideSpeed` 10, `FlutterDiveSpeed` 20, `FlutterTerminalVelocity` -2, `FlutterDiveTerminalVelocity` -6, `FlutterFallSpeedMultiplier` 6, `FlutterHorizontalSpeedMultiplier` 1.1, `FlutterDiveFallSpeedMultiplier` 15, `FlutterDiveHorizontalSpeedMultiplier` 0.7, `FlutterEnergyClimbRate` 30, `FlutterDiveSpeedToEnergyRatio` 2.5 (flexible flutter tuning at the scrap glider's exact logged values; server-side, no item, engages immediately after the hold delay; forward = glide x horizontal multiplier, dive likewise, fall caps are the terminal velocities, diving banks energy and looking up spends it to climb; old FlutterFallSpeed/GlideSpeed retired, custom saved values seed once; no glider sound), `FlutterSoundId` "SFX_Chicken_Flee" (flap sound on the chicken while fluttering, repeated every `FlutterSoundIntervalSeconds` 0.6, stops on release/land; "none" = off, unknown/looping ids skipped and logged once), `FlutterSoundVolume` 1, `FlutterSoundPitch` 1, `FlutterHoldDelaySeconds` 0.1 (hold Space this long while falling before flutter engages), `DoubleJumpVelocity` 14 (fallback; main push is the Haywire_DoubleJump ApplyForce asset, Force 14), `DoubleJumpTakeoffDelaySeconds` 0.15 (second press sooner than this after leaving the ground is buffered, not eaten), `DoubleJumpBufferSeconds` 0.25 (how long that buffered press stays valid), `SpinChargeCooldownSeconds` 1 (spin itself needs a
charge earned by completing a task station, max one), `SpinRadius` 2.5, `SpinKnockback` 9, `SpinDurationSeconds`
1.8 (just under ~2s axe whirlwind, one ~2s channel clip played once; saved 0.6/1.2 migrated once), `SpinParticleIntervalSeconds` 0.15 (axe-swing particles; 0 = off), `SpinParticleSystemId` "Haywire_Chicken_Spin" (exact renamed copy exact renamed copy of vanilla axe whirlwind in Server/Particles — edit its spawners' `Color` values to recolour; set another system id to swap look, unknown ids fall back and log once), `SpinParticleRingColor` "#754c2b" / `SpinParticleSoftRingColor` "#71492a" / `SpinParticleSparkColor` "#6c4628" (per-element spin colours, baked brown shades; any other "#rrggbb" recolours that element at startup; restart to apply). Both keys are added to an existing chicken.json once by migration, preserving every saved value (Q 360 spin attack, E burst, R egg). Q/E/R rebindable as Haywire Ability 1/2/3. Small hitbox
0.6x0.9 is the `Haywire_Chicken_Small` model asset.

Lobby selector spots live in `lobby.json`
(`LobbySelector<Animal>*`, set with
`/haywire animal set --animal=<type>` in the Lobby).
Per-animal pen gates live in `instance.json`
(`TemplatePen<Animal>*`; the chicken coop keeps its original
`TemplatePen*` keys). All five pens are required before a
match starts. No animal pick in the lobby = Chicken.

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

We tested this against the real Hytale 0.8.3 config codec: a live
JSON file containing a `// comment` failed to load
(`Unexpected character: 2f, '/' expected '"'` — 2f is `/`).
So live JSON cannot carry comments. Instead, every section and every
option is commented in the matching `.yml` master: what it does and
its default value. That is why the config is split into small files.

## Legacy layout deleted (2026-12-14)

Matches run in a fresh copy of the farm template. There is no
same-world "legacy" farm any more and no `FarmWorld` setting.
Old legacy keys in `match.json`/`tasks.json` are ignored on load
and dropped on save; your template layout in `instance.json` and
lobby pads/return in `lobby.json` are preserved. An old single
`config.json` is ignored. Deleting one split file recreates only
that topic from defaults.

## Camera

`camera.json` settings:

| JSON key | YAML key | Default | What it does |
|---|---|---|---|
| `LobbyReturnCameraView` | `lobby_return_camera_view` | `"third"` | View every player is put into, unlocked, when returned to the lobby: `"third"` or `"first"`. Applies regardless of in-game camera; V works immediately after. A typo falls back to `"third"` and logs a warning. |

| `EndScreenDepthOfFieldEnabled` | `end_screen_depth_of_field_enabled` | `true` | Subtle focus band on the end screen farm shot. Off = client's default custom-camera look. |
| `EndScreenDepthOfFieldNearBlurryDistance` | `end_screen_depth_of_field_near_blurry_distance` | `2.0` | Foreground at/under this many blocks is fully soft. |
| `EndScreenDepthOfFieldNearSharpDistance` | `end_screen_depth_of_field_near_sharp_distance` | `6.0` | Farm is fully sharp from this distance. |
| `EndScreenDepthOfFieldFarSharpDistance` | `end_screen_depth_of_field_far_sharp_distance` | `45.0` | Everything stays sharp out to this distance. |
| `EndScreenDepthOfFieldFarBlurryDistance` | `end_screen_depth_of_field_far_blurry_distance` | `100.0` | Background beyond this is fully soft. |
| `EndScreenDepthOfFieldNearBlurMax` | `end_screen_depth_of_field_near_blur_max` | `0.3` | Foreground softening strength cap, clamped 0-4. Small = subtle. |
| `EndScreenDepthOfFieldFarBlurMax` | `end_screen_depth_of_field_far_blur_max` | `0.3` | Background softening strength cap, clamped 0-4. |
| `EndScreenFov` | `end_screen_fov` | `0.0` | End screen lens FOV degrees. `0` leaves client FOV alone; positive clamps 30-120 (55 tighter, 90 wider). |

The painterly wash Alayna spotted on the recap shot was not a
Haywire overlay: Haywire previously sent no depth-of-field/FOV,
so the client chose the custom-camera look (ghosts also exit
before the recap, so it was not the ghost effect). The explicit
band above makes it subtle and tunable; judge it with
`/haywireendscreen preview --winner=animals` and a screenshot.
Blur-max scale is undocumented in 0.8.3, hence the small default.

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
| `ScrambleCountdownDisplaySeconds` | 0 | Big centre-screen scramble countdown for the final this-many seconds. `0` = the whole scramble (15–1 by default, and it follows `ScrambleSeconds` if you change it); positive = only that final stretch; `-1` = off. Animals see "Hide! Farmer released in", the farmer sees "Farmer released in". In `match.json`. |
| `RescueHoldSeconds` | 5 | Hold interact on a pen to rescue, in seconds. |
| `LobbyCountdownSeconds` | 60 | Lobby countdown once the minimum is queued. |
| `LobbyCountdownFullSeconds` | 10 | Countdown jumps to this when the lobby fills. |
| `LobbyCountdownDisplaySeconds` | 5 | Big centre-screen lobby countdown for the final this-many seconds on the pads (5–1), queued real players only. `0` = off (chat stays). Clamped to 0..`LobbyCountdownSeconds`. In `lobby.json`. |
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
| `StruggleHitsToBreakFree` | 4 | Struggle skill-checks in a row to break free. |
| `PointsPerTask` | 50 | Points per finished task. Draft. |
| `PointsPerEscape` | 100 | Points per escape. Draft. |
| `PointsPerPen` | 100 | Points for the farmer per animal penned. Draft. |
| `PointsConsolationPenned` | 25 | Consolation for penned animals at the end. Draft — the plan agreed on a small consolation but never picked a number; 25 is a starting guess. |
| `LobbyPadWorld` | "lobby" | The lobby world name. Blank also means "lobby"; saved old names "default"/"Default Flat" migrate to "lobby". Pads, lobby return and dummies only work here; farm setup only in the template editor. |
| `LobbyAnimalPadX` / `LobbyAnimalPadY` / `LobbyAnimalPadZ` | 0 | Centre of the animal pad. Set with `/haywirepad set --role=animal`. |
| `LobbyFarmerPadX` / `LobbyFarmerPadY` / `LobbyFarmerPadZ` | 0 | Centre of the farmer pad. Set with `/haywirepad set --role=farmer`. |
| `LobbyPadRadius` | 2.0 | How far from a pad's centre still counts as "on the pad", in blocks. Clamped to 0.5–10. |
| `FarmTemplateName` | HaywireFarm | Farm template instance-asset name on this server (never packed into the plugin). Create in the writable folder pack: `/instances edit new HaywireFarm --pack=ShatterpointStudio:HaywireMaps` (bare edit new fails 'Cannot edit instances when using launcher assets'), set WorldGen Flat in instance.bson, build via `/haywireinstance edit`. See SETUP.md Step 6c. |
| `InstanceArrivalX` / `InstanceArrivalY` / `InstanceArrivalZ` | 0 | Where a player arrives inside a fresh farm copy. Only used once `InstanceArrivalSet` is true. Set with `/haywireinstance setarrival` in the template edit world. |
| `InstanceArrivalSet` | false | Has the instance arrival been set? False = the instance test refuses to start. |
| `TemplateAnimalSpawnX/Y/Z` + `TemplateAnimalSpawnSet`, `TemplateFarmerSpawnX/Y/Z` + `TemplateFarmerSpawnSet` | 0 / false | Farm spawns, written only by `/haywirespawn set` inside the template edit world. |
| `TemplateTaskStation1Name` … `TemplateTaskStation6HasSign` | "" / 0 / false | Farm task stations (name, position, placed-sign flag per slot), written only by task setup in the template edit world. |
| `TemplatePenX/Y/Z`, `TemplatePenSet`, `TemplatePenGate*` | 0 / false / -1 | Farm coop + double gate (panels, yaw, interior side, mirrored), written only by pen setup in the template edit world. |
| `LobbyReturnSpawnX` / `LobbyReturnSpawnY` / `LobbyReturnSpawnZ` | 0 | Where players land in the lobby when a match ends. Only used once `LobbyReturnSpawnSet` is true. Set with `/haywirelobby set` — stand in the lobby, NOT on a pad, or players are instantly re-queued when they land. |
| `LobbyReturnSpawnSet` | false | Has the lobby return point been set? False = players are NOT teleported back when a match ends. Set by `/haywirelobby set`. |
| `PenRadius` | 2.0 | How far from the coop's centre counts as pen arrival (farmer carrying an animal walks in), in blocks. Clamped to 0.5–10. |
| `PenInteriorOffset` | 0.55 | How far behind the gate penned animals are set down — just over half a block past the gate centre, falling directly on the other side. Clamped to 0.45–0.7; a saved 0.5 (old default) or old 0.75–1.25 value migrates to 0.55 on load. |
| `PenWanderDepth` / `PenWanderLateral` | 1.8 / 0.35 | Penned dummy wander centre: depth inside the pen and sideways off the double-gate seam. Wander radius is 1.0, keep depth − 1.0 ≥ 0.8 so chickens never wedge in the seam. |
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

| `MaxConcurrentMatches` | 5 | Matches running at once (match.json, clamped 1-20). Queue pads reopen after launch; at cap the next countdown waits. |
