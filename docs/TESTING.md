# Haywire — Solo Testing with Dummies

You do not need 3 friends online to test the lobby. This page explains
how to test it alone, using test dummies.

## Latest retest — flutter layer vs client velocity (2026-12-30)

Alayna: flutter shot almost directly down. Her log:
actualVel (-1.1,-1.8,4) then (0.2,-2.7,1.2), delta
(0.53,0,2.34) / (0.25,0,2.39), target 11, fall cap 2.
Cause: split velocity is a layer ON TOP of client
velocity and each instruction replaces that layer, so
Add deltas never accumulated; computing the delta
against actual velocity (already including the layer)
double-counted, the layer stayed ~2.4, forward decayed,
and Y delta was 0 while client fall ran unchecked.
Normal third-person look also counted as a dive,
raising the fall cap. Fix: layer = scrap target MINUS
client velocity, Set-refreshed every 50ms; pitch
deadband 0.35 both ways; release/wall cancels the
layer. No item, exact scrap keys unchanged. Log now
shows actualVel, clientVel, pitch and layer. Pull,
mvn package, replace jar, restart, boot FIRST, join
lobby FIRST, chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Risks first: (1) From a height hold Space — forward
glide builds toward 11, fall slows to cap 2, flap
sound; send the flutter actualVel/clientVel/layer
console line either way. (2) Steep look down dive,
steep up slow/climb, release normal fall at once.
(3) Wall hold slides down; double jump then hold
flows in.

## Previous retest — flutter correction layers were dying at once (2026-12-30)

Alayna: rebuilt flutter fell very quickly, no forward
glide. Cause: flutter corrections used VelocityConfig
threshold 0 with the default AirResistanceMax 0.
Threshold is the speed where resistance transitions to
the Max values, so every correction layer was fully at
resistance 0 and died immediately. Vanilla jump/dash
assets always use Threshold 3-5 with AirResistanceMax
near AirResistance (0.96-0.98), never 0. Corrections
now use the exact vanilla shape (Air 0.97/0.96, Ground
0.94/0.82, Threshold 3, Exp), and feedback now uses
ACTUAL velocity sampled from position change, which
includes the split-velocity layers client velocity
excludes, so layers can neither die unseen nor stack
unseen. Exact scrap values stay individual chicken.json
keys, no item. Console logs actual velocity/target/
delta every 2s while fluttering. Pull, mvn package,
replace jar, restart, boot FIRST, join lobby FIRST,
chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Risks first: (1) From a height hold Space — forward
glide builds toward scrap speed, fall slows to the
cap, flap sound; send the flutter actualVel console
line either way. (2) Look down dive, look up slow/
climb, release normal fall. (3) Wall hold slides
down, no upward fling; double jump then hold flows in.

## Previous retest — flexible exact-scrap server flutter (2026-12-29)

Alayna's log proved it: scrap values printed, nothing
happened in game. No-item ToggleGlider does nothing
without a held glider, and its 500ms wait ate the fall
before the fallback started. Toggle experiment removed.
Flutter is server-side again, engages IMMEDIATELY after
the 0.1s hold, no item, nothing equipped, and every
scrap value is now its own flexible chicken.json key
at the exact logged defaults: FlutterGlideSpeed 10,
FlutterDiveSpeed 20, FlutterTerminalVelocity -2,
FlutterDiveTerminalVelocity -6,
FlutterFallSpeedMultiplier 6,
FlutterHorizontalSpeedMultiplier 1.1,
FlutterDiveFallSpeedMultiplier 15,
FlutterDiveHorizontalSpeedMultiplier 0.7,
FlutterEnergyClimbRate 30,
FlutterDiveSpeedToEnergyRatio 2.5. Forward target =
10 x 1.1, dive = 20 x 0.7, fall caps 2 / 6, diving
banks energy, looking up spends it to climb. Old
GlideSpeed/FlutterFallSpeed are retired (custom saved
values seed the new keys once). Pull, mvn package,
replace jar, restart, boot FIRST, join lobby FIRST,
chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Risks first: (1) From a height hold Space — flutter
engages at once, travels far, flap sound, no item,
hotbar unchanged. (2) Look down dive faster, then
look up — brief climb from banked energy, then slow
descent. (3) Release/land stops, wall hold slides
down, double jump then hold flows in. Check
chicken.json shows the ten Flutter keys above.

## Previous retest — NO invisible item: no-item ToggleGlider, FAILED live (2026-12-29)

Alayna rejected the invisible held glider item
outright (inflexible). Removed completely: flutter
equips/gives NOTHING, hotbar untouched. Alternative
being tested: vanilla gliding is a client movement
state toggled by the ToggleGlider interaction, so
holding Space 0.1s while falling now sends only that
toggle, with nothing in hand. Honest limit checked
in the 0.8.3 JAR: glider physics normally come from
the held item's Glider config — no glider fields
exist on the model, entity effect or
MovementSettings, and SetMovementStates only carries
flying. So the client may refuse to engage, or
engage with zero/default physics. If client gliding
is still false 500ms after the toggle, the
scrap-tuned server-correction flutter automatically
carries that hold (never left falling) and console
logs "no-item ToggleGlider did not engage". Pull,
mvn package, replace jar, restart, boot FIRST,
join lobby FIRST, chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Risks first: (1) From a height hold Space — watch
console: "no-item glider engaged, client
gliding=true" plus scrap-like distance/dive/climb
means client glide works item-free; "did not engage"
means the fallback flutter is what you feel (send
that line either way). (2) Hotbar/slot never changes,
no item appears. (3) Release/land stops cleanly,
double jump then hold flows in, flap sound plays.

## Previous retest — exact scrap-glider flutter, SUPERSEDED no invisible item (2026-12-29)

Alayna: glide still not behaving like the regular
scrap glider; examine how it works and copy the
mechanics. Found in the 0.8.3 JAR: vanilla gliding is
a CLIENT movement state (MovementStates.gliding)
toggled by the ToggleGlider interaction, physics from
the held item's Glider config. Flutter now copies that
exactly: holding Space 0.1s while falling equips the
invisible Haywire_ChickenGlider (parents Glider_Scrap,
model scaled 0.01) in an empty hotbar slot and toggles
gliding on; releasing Space, landing or rising toggles
it off and restores your previous hotbar slot. Server
velocity corrections are fallback only if equipping
fails (hotbar full). Pull, mvn package, replace jar,
restart, boot FIRST (new item + interaction assets;
if boot fails send validation lines), join lobby
FIRST, chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Risks first: (1) From a height hold Space — glide
behaves like the scrap glider (far, dive/climb by
look), no visible glider model, flap sound plays.
Console logs "glider engaged, client gliding=true" —
if false, send that line. (2) Release Space mid-glide
and land — gliding stops, previous hotbar slot back,
no glider item left in hotbar. (3) Double jump then
hold through the top — flows into glide, no slam.

## Previous retest — chicken flutter flap sound (2026-12-29)

Alayna asked for a chicken flutter/flap (or wind)
sound. Flutter now plays vanilla `SFX_Chicken_Flee`
on the chicken entity when it engages and repeats
every `FlutterSoundIntervalSeconds` (0.6) while
flutter stays active; releasing Space, landing or
rising stops the repeats. Config in chicken.json:
`FlutterSoundId` ("none" = off, e.g.
`SFX_Chicken_Run` to swap), `FlutterSoundVolume` 1,
`FlutterSoundPitch` 1. Unknown or looping sound ids
are skipped and logged once (no stop-sound packet in
0.8.3, so a looping layer could never turn off).
No scrap-glider sound. Pull, mvn package, replace
jar, restart, boot FIRST, join lobby FIRST, chicken
run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Risks first: (1) From a height, hold Space —
chicken flap sound while gliding, stops when you
release or land, nothing stuck looping. (2) Glide
distance/feel unchanged. Console logs
"flutter sound playing: SFX_Chicken_Flee" once; if
it says unknown/loops instead, send that line.
Check chicken.json shows the four FlutterSound keys.

## Previous retest — scrap-glider glide distance, no sound (2026-12-29)

Alayna: the glide does not go anywhere near as far as
the scrap glider, and wants its feeling too (sound
scrapped by Alayna — no glider sound plays).
Cause: base target was only GlideSpeed 6 with a 1.2
nudge every 100ms decaying under air resistance, so
speed never built. Now forward/dive speeds are the
scrap glider's exact Speed/DiveSpeed (and dive fall
its DiveTerminalVelocity) read from the vanilla
Glider_Scrap item asset at runtime — console logs the
exact values once — scaled by GlideSpeed/6 (6.0 in
chicken.json = scrap exactly), with a 2.4 nudge every
50ms so speed builds in about half a second, momentum
kept, look down dive / look up slower descent. No glider sound plays. Pull, mvn package,
replace jar, restart, boot FIRST, join lobby FIRST,
chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Risks first: (1) From a height, hold Space: glide
travels far like the scrap glider, and no glider
sound plays on engage or after landing/release.
(2) Look down = dive faster, look up = slower descent,
level = fast gentle glide; wall hold still slides
down, no upward fling. Send the console line starting
"scrap glider exact values" either way.

## Previous retest — flutter delay 0.1, slower fall (2026-12-29)

Alayna: flutter engages after a 0.1s hold (was 0.2s)
and the fall is a little slower (`FlutterFallSpeed`
1.4 -> 1.1). Untouched saved values migrate once;
custom values in chicken.json win. Pull, mvn package,
replace jar, restart, boot FIRST, join lobby FIRST,
chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Jump/ledge, hold Space: flutter engages almost at
once and the descent is a touch slower; look down =
dive, look up = slower still, release = normal fall.
Check chicken.json shows `FlutterHoldDelaySeconds`
0.1 and `FlutterFallSpeed` 1.1.

## Previous retest — glide fix (2026-12-29)

The scrap-glider flutter did not engage at all. Three
causes, all ours: the hold clock required the falling
movement flag, which holding Space can keep off (the
client stays in a jumping state), resetting the clock
every poll; the upward correction was capped at 1.0
per 100ms, too weak to hold the fall cap against
gravity; and the wall check read client velocity,
which excludes flutter's own split-velocity layers,
so it paused corrections permanently after 400ms.
Now the hold clock runs on actual fall velocity, the
correction cap is 3.0, small corrections use a zero
velocity threshold, and the wall check samples real
sideways movement. Pull, mvn package, replace jar,
restart, boot FIRST, join lobby FIRST, chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Risks first: (1) Jump/ledge, hold Space — brief fall
(0.2s), then flutter/glide engages and keeps going;
look down = dive, look up = slower descent, level =
gentle glide; release = normal fall. (2) Double-press
Space and keep holding through the top — flows into
flutter, no slam. (3) Hold Space against a wall while
falling — slide down, no upward fling.

## Previous retest — scrap-glider flutter, hold to activate (2026-12-29)

Flutter now copies the scrap glider feel: momentum is
kept, looking down dives (faster fall, faster forward),
looking up trades speed for a slower descent, level is
the gentle base glide, and no height is gained. Space
must be held 0.3s while falling before flutter engages
(`FlutterHoldDelaySeconds` in chicken.json) — a tap or
the double-jump press alone does not snap into a glide.
Corrections are capped so holding Space against a wall
slides down instead of flinging up the wall. Double
jump is a touch lower (Force 14, was 15). Pull,
mvn package, replace jar, restart, boot FIRST, join
lobby FIRST, chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Risks first: (1) hold Space against a wall while
falling — slide down, no upward fling. (2) Double jump
height a touch lower, still clean. (3) Jump/ledge,
hold Space: brief fall, then flutter engages; look
down = dive faster, look up = slower descent, level =
gentle glide; release Space = normal fall. New key
`FlutterHoldDelaySeconds` should appear in chicken.json.

## Previous retest — hold Space flutter, no fall damage (2026-12-28)

Holding Space after a double jump flung the chicken at
the ground and dealt damage. Two causes: flutter Set
the full velocity every poll tick, and repeated Set
instructions stack as downward split-velocity layers;
and match invulnerability was lost in the world
transfer into the farm copy (Adventure carried over,
the Invulnerable component did not). Now flutter only
corrects when falling faster than FlutterFallSpeed, at
most every 100ms, with an upward-only Add delta for
exactly the excess fall plus a clamped glide nudge —
at the apex nothing fires, gravity reaches the cap,
then gentle corrections hold it. Invulnerability is
re-asserted on arrival in the copy (transfer ready
event, morph/camera settle, reconnect settle). Pull,
mvn package, replace jar, restart, boot FIRST, join
lobby FIRST, chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Jump, double-press Space and KEEP HOLDING through the
top: flutter/glide down slowly, no slam, no damage.
Also hold Space from a plain jump and from a ledge
walk-off; fall from height without Space: no damage
either. Console may log invulnerability re-asserted
once after transfer. Death is now impossible in a
match: all damage to match players is cancelled by a
guard system (fall/fire/drowning/hits), behind the
re-asserted invulnerability. If a death ever slips
through, respawn restores role spawn, morph and camera
instead of a default human body — watch for the
"respawned mid-match" console line, which should never
appear.

## Previous retest — double jump push, spike message gone (2026-12-28)

Double jump threw the chicken downwards: a bare server
velocity set at 8.5, then flutter took over 250ms later.
Now the second press runs a client ApplyForce chain
(Haywire_DoubleJump, Force 15 up, vanilla jump shape —
the reference mod's vertical boost), flutter waits
700ms and only starts once actually falling, and the
config velocity is fallback only. The spike return chat
("returning you to the lobby in third person") is
removed. Map: M still opens the unknown-location screen
in matches — no proven server mechanism blocks the key
itself (no map client feature/HUD component; an M input
action would coexist like Space does and would also
threaten the operator lobby map), so that stays.
Pull, mvn package, replace jar, restart, boot FIRST
(new interaction assets validate at boot), join lobby
FIRST, chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Jump + Space again early/at top/while falling, holding
and tapping: one strong upward double jump each time,
no downward throw; hold Space after apex: flutter.
Then instance edit + return: no spike chat line, and all five selectors + labels back in the lobby (retries now start on actual arrival, not teleport time).

## Previous retest — Adventure, no block edits, no map (2026-12-28)

Match play is now Adventure for everyone, operator
included: block damage/breaking/placing are refused
(no cracks build up), and the world map is disabled
(M does nothing; the compass stays). No current task
allows breaking — a future specific task must allow
only its own player/target/window. Operators still
build in the lobby and the farm template editor and
keep the map there; non-operators are Adventure with
no map in the lobby too. Match invulnerability is
kept (nobody takes damage in Haywire). Pull,
mvn package, replace jar, restart, boot FIRST, join
lobby FIRST: as operator you should still be Creative
(if you were), map opens, blocks break/place. Then:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
In the match (try as animal AND as farmer across two
runs): Adventure, M opens no map, holding left-click
on a block makes no cracks and breaks nothing,
placing a held block does nothing, task sign/F,
pen gate, exit gate and Q/E/R still work, a fall
does not hurt. Finish/skip to the lobby: operator
Creative + map + building back. Then instance edit:
```
/haywire instance edit
/haywire instance return
```
Building and map work in the editor; back in the
lobby they still work. Double jump retest below is
still pending in the same run.

## Previous retest — chicken double jump + lobby damage bar hidden (2026-12-28)

Double jump was inconsistent because the press was
polled from the jumping movement state and an early
second press was eaten by the old 300ms gate. Now the
press comes from a Space input action (Haywire_Jump,
same proven path as Q/E/R), following the reference
double-jump mod's mechanism: ground press starts a
0.15s takeoff delay, air press after it jumps at once,
landing resets. A press inside the delay is buffered
and fires when the delay ends. Flutter no longer
fights the double jump's rise. New chicken.json keys:
DoubleJumpTakeoffDelaySeconds 0.15,
DoubleJumpBufferSeconds 0.25 (restart to apply).
Also: the damage bar at the top no longer shows in
the lobby during the countdown (its group now starts
hidden like every other HUD group; it appears when
the match shows damage). Pull, mvn package, replace
jar, restart, boot FIRST (new input action asset),
join lobby, stand on a pad through the final
countdown seconds — countdown number only, no damage
bar at the top. Then chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Jump, then press Space again: early (right after
takeoff), at the top, and while falling — every
second press should double-jump exactly once, same
height each time. Walk off a ledge and press Space —
should double-jump. Hold Space after the double jump
while falling — flutter/glide. Land and repeat —
works again. Console logs each double jump.

## Previous retest — per-element spin colours (2026-12-28)

Each spin particle element now has its own colour
selector in chicken.json: SpinParticleRingColor
(main ring, default "#754c2b"), SpinParticleSoftRingColor
(soft glow ring, "#71492a"), SpinParticleSparkColor
(flying sparks, "#6c4628"). Also the teal fix below:
grayscale _GS ring textures, colour on every frame,
vanilla whirlwind entity effect removed from the chain.
Pull, mvn package, replace jar, restart, boot FIRST,
check the three keys are in chicken.json, join lobby,
chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Complete a task, press Q — all brown, no teal rings
or dark-blue edges. Then set e.g. SpinParticleSparkColor
"#ff66cc", restart, Q again — only sparks pink.

## Previous retest — spin teal rings gone (2026-12-28)

Only some particles recoloured: brown sparks, but teal
rings with dark-blue edges remained. Cause: the ring
spawners used the coloured Signature_Spin7/5 textures
(teal artwork itself; brown frame colours multiplied
into olive/teal) and several frames had no Color at
all. Fixed: grayscale Signature_Spin7_GS / Spin5_GS
textures (same ones vanilla Gobliterator spin trails
recolour), Color on every frame including initial, and
the vanilla Battleaxe_Whirlwind entity effect removed
from the Haywire chain (its own particles are vanilla
coloured). Pull, mvn package, replace jar, restart,
boot FIRST, join lobby, chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Complete a task, press Q — all spin particles brown,
no teal rings or dark-blue edges, nothing lingering.

## Previous retest — spin particles brown #754c2b (2026-12-28)

SpinParticleColor #754c2b still showed blue/yellow:
the spawn-packet tint does not apply, and the copied
interaction chain was still spawning the vanilla
Battleaxe_Signature_Whirlwind system. Both fixed: the
Haywire spawner assets now hold shades of #754c2b
directly, the chain points at Haywire_Chicken_Spin,
no tint is sent, and any other SpinParticleColor
recolours the spawners at startup. Pull, mvn package,
replace jar, restart, boot FIRST (particle assets
validate), join lobby, chicken run:
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```
Complete a task, press Q — spin particles brown,
nothing blue/yellow, nothing lingering. Console
should log spin particles baked #754c2b.

## Previous retest
SpinParticleSystemId and SpinParticleColor were missing
from the saved chicken.json: their empty-string defaults
are omitted when Hytale saves config. They now default
to "Haywire_Chicken_Spin" and "#ffffff" (white = no
tint, exact vanilla), and a one-time migration adds
them to an existing file, preserving every saved value
(custom system id / colour kept). Pull, mvn package,
replace jar, restart, boot FIRST, then open chicken.json:
both keys should now be there. Set SpinParticleColor
"#ff66cc", restart, join lobby, chicken run, complete a
task, press Q — particles tinted pink, nothing lingering.

## Previous retest — Q spin particle recolour (2026-12-28)

Exact vanilla whirlwind particles copied into Haywire
assets (Particles.zip): Haywire_Chicken_Spin system +
Spin/Spin_Soft/Sparks spawners, renamed only, colours
unchanged. Spin defaults to that copy. Recolour two
ways: SpinParticleColor "#rrggbb" in chicken config
(empty = exact vanilla), or edit Color values in the
Haywire_Chicken_Spin_* spawner files. Pull, mvn
package, replace jar, restart, boot FIRST (new
particle assets validate at boot; if boot fails send
validation lines), join lobby, chicken run: complete
a task, press Q — spin + particles as before; then
set SpinParticleColor "#ff66cc", restart, Q again —
particles tinted pink.

## Previous retest — Q spin particle colour choice (2026-12-28)

Particle colour lives inside the vanilla spawner's
animation frame, so recolouring the axe particles
themselves needs a Haywire copy of that spawner file
(from Assets.zip Server/Particles) — not guessed.
Meanwhile SpinParticleSystemId in chicken config
chooses which particle system the spin shows: empty
keeps vanilla Battleaxe_Signature_Whirlwind; set
another system id for a different colour/look;
unknown ids fall back to vanilla and log once.
Restart to apply. Pull, mvn package, replace jar,
restart, boot FIRST, join lobby, chicken run:
complete a task, press Q — spin + particles as
before with empty setting.

## Previous retest — Q spin particles recipients (2026-12-28)

Animation worked, particles did not. ParticleUtil
bytecode: its List argument is the recipients who
receive the particle packet and its Ref argument
is an excluded entity. We passed null recipients
(threw every repeat, caught) and the chicken as
excluded. Now particles go to every player in the
match world, nobody excluded, same id
(Battleaxe_Signature_Whirlwind), Y+1.0 position,
0.15s cap per 87ms repeat. Spin length is
SpinDurationSeconds in chicken config (default
1.8, clamp 0.2-3.0); clip/particle repeats run
until it ends. Pull, mvn package, replace jar,
restart, boot FIRST, join lobby, chicken run:
complete a task, press Q, walk away — spin +
particles, nothing lingering on the floor.

## Previous retest — Q spin direct exact clips (2026-12-28)

Log proved chain queues (originalItem=none, held
axe in memory, vars=null) yet renders nothing:
chain effects are client-simulated against the
synced held slot, empty on the chicken. Direct
AnimationUtils play is proven on the morph, so Q
now also drives exact vanilla clips at exact chain
timings: WhirlwindCharging windup, then
WhirlwindChargedSpin + whirlwind particles every
87ms at current position (capped 0.15s, no floor
linger), WhirlwindCharged at end. Pull, mvn
package, replace jar, restart, boot FIRST, join
lobby, chicken run: complete a task, press Q,
walk away — looping spin + particles, nothing
lingering. If a clip name is missing, console
logs the Battleaxe set names.

## Previous retest — Q spin animation/particles context fix (2026-12-28)

Exact chain rendered nothing: client resolves
ItemAnimationId against the item actually in hand
(chicken holds no axe), and particles targeted
Hip/Handle nodes the chicken morph lacks. Copied
effects now pin ItemPlayerAnimationsId Battleaxe,
particles have no node target, trail removed, and
axe interaction vars no longer override the Haywire
Replace defaults. Console logs spin chain queued
with original/held item and vars each Q. Pull,
mvn package, replace jar, restart, boot FIRST,
join lobby, chicken run: complete a task, press
Q — looping spin + particles, nothing lingering.
If still nothing, send the spin chain queued line.

## Previous retest — Q spin exact Weapons.zip chain (2026-12-28)

Exact copy of vanilla battleaxe whirlwind chain
from Weapons.zip into Haywire_Chicken_Spin*
(Interactions/Haywire/), tweakable: windup
WhirlwindCharging, Repeat 10x fork spin effect
(WhirlwindChargedSpin + Battleaxe_Signature_
Whirlwind particles at Hip + trail/sounds) and
selector, end WhirlwindCharged. Gates removed:
StatsCondition SignatureEnergy cost and ChangeStat
-100 gone; selector HitBlock/HitEntity removed so
no block breaking/damage (Java farmer knockback
unchanged). Pull, mvn package, replace jar,
restart, boot FIRST (new interaction assets
validate at boot; if boot fails send validation
lines), join lobby, chicken run: complete a task,
press Q — looping spin + particles like axe,
nothing lingering on floor.

## Previous retest — Q spin chain crash fix (2026-12-28)

Boot crashed: ApplyEffect Entity "Self" is not a
valid value (valid: User/Owner/Target). Fixed to
"User". Pull, mvn package, replace jar, restart,
boot FIRST, then the chain-copy retest below.

## Previous retest — Q spin Haywire chain copy (2026-12-28)

Vanilla chain still produced no spin/particles even
with SignatureEnergy filled — likely its animation/
trail need a held axe the chicken does not have.
Now Q runs Haywire's own copy,
Haywire_Chicken_Spin (Server/Item/Interactions/
Haywire/), tweakable JSON with no gates: ApplyEffect
Battleaxe_Whirlwind + Simple 1.8s Battleaxe
Whirlwind animation + Battleaxe_Signature_Whirlwind
particles. Direct clip play also fires as visual
guarantee. Pull, mvn package, replace jar, restart,
boot FIRST (new interaction assets validate at boot;
if boot fails send the validation lines), join lobby,
chicken run: complete a task, press Q — spin +
particles, nothing lingering on the floor.

## Previous retest — Q spin SignatureEnergy gate (2026-12-28)

Vanilla chain produced no spin: it checks/consumes
SignatureEnergy and a chicken has none. Now filled
to max before running the chain (console logs the
value). Pull, mvn package, replace jar, restart,
boot, join lobby FIRST. Chicken run: complete a
task, press Q — spin + particles like the axe,
nothing lingering. If still nothing, send the
console lines naming SignatureEnergy and the root
interaction ids.

## Previous retest — Q spin runs vanilla axe interaction (2026-12-28)

Q now runs vanilla's exact
Root_Weapon_Battleaxe_Signature_Whirlwind chain:
its animation, effect, particles, trails, sounds
and cleanup, no manual clip replay or particle
spawn. Pull, mvn package, replace jar, restart,
boot, join lobby FIRST. Chicken run: complete a
task, press Q, walk away — spin loops like the
axe, no particles left on the floor. Console logs
the root interaction ids once. Watch whether the
vanilla chain damages anyone or needs signature
energy; report either.

## Previous retest — Q spin clip replay + capped particles (2026-12-28)

Clip does not loop on the chicken morph, so it
replays every 450ms through the spin and stops at
the spin end. Particles spawn once but capped at
the spin length (maxDuration) — uncapped ground
spawners lingered on the floor. Pull, mvn package,
replace jar, restart, boot, join lobby FIRST.
Chicken run: complete a task, press Q, walk away
— spin keeps turning, no particles left behind.

## Previous retest — Q spin vanilla channel, particles once (2026-12-28)

Root cause found: vanilla's whirlwind is one ~2s
channel — the effect applies its particle system
ONCE and the system's own lifeSpan runs the channel;
the clip is one channel-length pass, not a loop.
Ours re-spawned particles every 0.15s (~12 stacked
systems, tails persisted) and stopped the clip at
the 1.8s gameplay end, cutting its tail. Now:
particles spawn once at spin start, clip plays its
full pass (stop sent at 2.1s). Console logs each
particle system's exact lifeSpan and the clip's
looping/speed/blending flags once — send that line
if it still feels off. Pull, mvn package, replace
jar, restart, boot, join lobby FIRST. Chicken run:
complete a task, press Q — one smooth spin like the
axe, particles gone when it ends.

## Previous retest — Q spin near axe length + swing particles (2026-12-28)

Q spin now lasts 1.8s, just under the ~2s axe
whirlwind (saved 0.6/1.2 in chicken.json migrates
once, edit SpinDurationSeconds to tune), whirlwind
clip replays every 0.6s, and the vanilla
Battleaxe_Signature_Whirlwind swing particles
re-spawn every
SpinParticleIntervalSeconds (0.15, 0 = off) through
the spin. Farmer stepping into radius mid-spin is
knocked back once. Pull, mvn package, replace jar,
restart, boot — console should log the spin duration
migration once. Join lobby FIRST. Chicken run:
complete a task, press Q — longer spin with axe
particles around the chicken, no disconnect. Console
logs the particle system ids found (or none found).
Also: chicken size is now pinned (MinScale=MaxScale
1.0, hitbox 0.55x0.85) — vanilla random scale made
morphed chickens vary and sometimes miss 1-block
gaps. In the chicken run, slip through a 1-block-tall
gap several times / across matches; size should be
identical every morph.

## Previous retest — red error pulse restored (2026-12-28)

The red flash is back as a smooth pulsing fade
(vanilla alpha 1.0<->0.4, ~850ms, fading out at
the end instead of popping off) in 8 alpha steps.
Pull, mvn package, replace jar, restart, boot,
join lobby FIRST. Chicken run: press Q uncharged
and E/R on cooldown — that slot should pulse red
and fade away smoothly, no disconnect.

## Previous retest — Q fade-out + no Q number (2026-12-28)

The colored (gold) background now fades away at
vanilla's disc crossfade rate (5/s, from the client
binary) on its own clock after using Q, instead of
tracking the fast gauge sweep which cut it off
early. Q also no longer shows a number countdown
after activating — vanilla's signature slot has
none (E/R keep theirs). Pull, mvn package, replace
jar, restart, boot, join lobby FIRST. Chicken run:
complete a task, press Q — gold background should
fade out smoothly and no number should appear on Q.

## Previous retest — gold meter fade + gauge ease-out (2026-12-28)

Better, but the yellow/gold ChargeMeter stuttered
while overlaying the gauge and popped in
aggressively at the end: it appeared instantly at
full alpha while the linear gauge swept under it.
Now the gauge sweeps ease-out (fast start, gentle
arrival) and the meter fades in over the last
stretch of the sweep in 8 alpha steps, fading out
the same way on deplete. The darker gold ready
disc background fades in over the not-ready disc
the same way instead of swapping instantly. Pull, mvn package, replace
jar, restart, boot, join lobby FIRST. Chicken run:
complete a task (gold effect should ease in, no
pop at the end), press Q (fades out, sweep down).

## Previous retest — simplified ability animation (2026-12-28)

Still clunky overall, so the server-side simulation
of vanilla's client tween is gone: no disc pulse, no
crossfade, no layered alpha (314 predefined layers
removed from HaywireAbilities.ui). Q charge/deplete
is one 400ms gauge sweep ending on the exact value,
disc swaps instantly, error flash is a single red
overlay on for 350ms then off. Pull, mvn package,
replace jar, restart, boot, join lobby FIRST.
Chicken run: complete a task (quick gauge sweep,
gold ring), press Q (sweep down, no blue line),
press Q uncharged and E/R on cooldown (single red
flash, no stutter at the end).

## Previous retest — animation smoothness + end stutter (2026-12-28)

Less smooth than vanilla, stutter at the end. Causes
found: the 25ms HUD throttle equalled the 25ms tick
period, so jitter dropped every other frame (~20Hz
irregular); each frame re-sent ~34 static fields;
1% dedupe rounding swallowed slow end values then
jumped; the final settled frame waited out the idle
250ms throttle; error flash hid instantly at ~0.5
alpha; pulse snapped 130 -> 128. Now: 12ms throttle
while animating (every tick sends), only changed
fields per frame, 0.1% gauge dedupe, forced final
settle frame + 200ms settle tail, error fades to
zero, 129 pulse layer. No Transition/Animation/
Opacity tween exists in server CustomUI (checked all
166 gallery .ui files); Sprite is the one proven
client-side animation, held as next experiment if
this still feels off. Pull, mvn package, replace jar,
restart, boot, join lobby FIRST. Chicken run:
complete a task (charge smoothness + end), press Q
(deplete + end), press Q uncharged (error pulse end).

## Previous retest — animation speed + blue line (2026-12-28)

Speed felt much different and a blue line sat on
the sword top. Causes: every animation update sent
~313 layer commands at 40Hz (client lag), the gauge
formula is frame-rate dependent but ran in 25ms
steps, and a residual cyan shadow arc stayed
visible once depleted. Now: only changed layers are
sent, simulation substeps at 240Hz like a client
frame loop, lerps clamp, shadow snaps and the gauge
hides at rest. Pull, mvn package, replace jar,
restart, boot, join lobby FIRST. Chicken run:
complete a task (charge speed vs vanilla), press Q
(deplete, no blue line left on sword), press Q
uncharged (error pulse).

## Previous retest — exact native animation constants (2026-12-28)

Read from HytaleClient.exe disassembly: Q gauge
1s timer, cyan shadow lerp 5/s past 85%, ready at
shadow >0.99, disc crossfade 5/s, disc scale 20/s
128->256->128; error alpha lerp 10/s between 1.0
and 0.4, flips at 0.9/0.5, hides after 5 flips
(Q/E/R same). Pull, mvn package, replace jar,
restart, boot, join lobby FIRST. Chicken run:
complete a task (charge), press Q (deplete),
press Q uncharged + E/R on cooldown (error pulse)
— should now match vanilla timing exactly, no
disconnect.

## Previous retest — finer animation steps (2026-12-28)

Native .ui files carry no tween durations (client
code drives them; only @ErrorSoundIntervalS 0.5 is
in the files), and server CustomUI has no client
tween field, so ours replicates at the 25ms tick.
Now finer: error/meter alpha in 2% steps (50
layers, was 5%), Q pulse in 2-unit sizes (was 4),
dedupe at 1% steps. Pull, mvn package, replace
jar, restart, boot, join lobby FIRST. Chicken run:
complete a task (charge), press Q (deplete), press
Q uncharged (error flash) — all should feel closer
to vanilla, no disconnect. If timing still feels
off, a short screen recording of vanilla vs ours
would let us measure durations frame by frame.

## Previous retest — Q deplete animation on use (2026-12-28)

Vanilla plays a deplete animation when Q is used
and the charge runs out; ours just flipped state.
Now the charge animation in reverse over 700ms at
25ms tick: gauge drains, meter fades, ready disc
pulses and settles into not-ready. Pull, mvn
package, replace jar, restart, boot, join lobby
FIRST. Chicken run: complete a task (charge
animation), press Q — deplete animation should
play smoothly like vanilla, no disconnect.

## Previous retest — smooth Q charge animation (2026-12-28)

Q charge now replicates vanilla client tween at
25ms tick: ease-out gauge fill, cyan shadow trailing,
charge meter sine fade in 5% layers, ready disc
sine pulse in 4-unit size layers (was coarse 25%
meter + 3 pulse sizes). Pull, mvn package, replace
jar, restart, boot, join lobby FIRST. Chicken run:
complete a task — Q charge animation should sweep,
fade and pulse smoothly like vanilla, no disconnect.

## Previous retest — smooth error flash (2026-12-28)

Vanilla error flash is a smooth client fade; ours
stepped through 4 alpha layers at 50ms and read
choppy. Now 20 alpha layers (5% steps) toggled
every 25ms tick, same 500ms sine fade in/out,
proven .Visible commands only (no setObject).
Pull, mvn package, replace jar, restart, boot,
join lobby FIRST. Chicken run: press Q uncharged
and E/R on cooldown — red flash should fade
smoothly like vanilla, no disconnect.

## Previous retest — CustomUI disconnect fix (2026-12-28)

Dynamic setObject Background/Anchor updates crashed
the client on task completion ("Failed to apply
CustomUI HUD commands"). Removed: error fade, charge
meter fade and Q pulse now toggle predefined alpha/
size layers with .Visible only; gauge uses .Value.
Pull, mvn package, replace jar, restart, boot, join
lobby FIRST. Riskiest: complete a task (Q charge
animation, no disconnect), press Q uncharged and
E/R on cooldown (red flash fades), chips 40x36px.

## Previous retest — chip height + charge/error animation (2026-12-28)

Upload haywire-charge-textures.zip Assets folder to
src/main/resources/Common/UI/Custom/Haywire/ first
(SignatureEnergyGaugeMask.png +
ChargeMeterSignatureEnergyGain.png), then pull,
mvn package, replace jar, restart, boot, join lobby
FIRST. Chicken run: chips 40x36px like vanilla
(measured ours 40x34 vs vanilla 40x36, Height 29);
complete a task = Q charge animation (gauge sweep,
charge meter, ready disc pulse); press Q uncharged
= red flash fading in and out, same E/R on cooldown.

## Previous retest — chip construction + unavailable letter (2026-12-28)

Audit answer: vanilla chip positions were used
(parent Bottom -6/-37, Height 21, Center), but
server ActionButton ignores Anchor size (internal
fixed Height 24, width text+12) and Disabled does
not dim the letter. Chips are now InputBinding
Label construction, Width 32 Height 27, letter
#ccd8e8 ready / #ccd8e8(0.4) unavailable.
Pull, mvn package, replace jar, restart, boot,
join lobby FIRST, chicken run, axe screenshot:
chips 40x34px centred under slots like vanilla,
Q letter dim until charged, E/R letters dim on
cooldown, red flash still works.

## Previous retest — chip size + error flash + sword opacity (2026-12-28)

Upload haywire-error-textures.zip Assets folder to
src/main/resources/Common/UI/Custom/Haywire/ first
(OverlaySignatureAbilityErrorState.png +
OverlayAbilityErrorState.png), then pull, mvn package,
replace jar, restart, boot, join lobby FIRST.
Chicken run: chips 40x36px like vanilla; sword
transparent/dim when Q uncharged, bright when charged;
press Q uncharged = red flash on Q; press E/R, then
press again on cooldown = red flash on that slot.

## Previous retest — chip size 32x29 (2026-12-28)

Letters/alignment right, chips measured ours 28x30px
vs vanilla 40x36px: server ActionButton defaults to
text-width x 24 units, native chip is 32x29 units
(InputBinding MinWidth 32). Chips now Anchor
Width 32 Height 29, nothing else moved. Pull, mvn
package, replace jar, restart, boot, join lobby
FIRST, chicken run, axe screenshot: chips same
40x36px as vanilla, letters unchanged.

## Previous retest — native ActionButton chips (2026-12-28)

Side-by-side measured: icons/alignment perfect, but
Label-copy chips were 40x26px bright white vs native
40x36px muted, Q letter far dimmer when uncharged.
Chips are now the native ActionButton element
(Disabled + KeyBindingLabel); Disabled toggles with
ready state, sword is native white in both states.
Geometry untouched. Join lobby FIRST (parse check),
then chicken run, axe screenshot: chips tall/muted
like vanilla, Q chip dim until charged, E/R chips
dim on cooldown, sword bright. Hints back in lobby.

## Previous retest — overlay verbatim native structure (2026-12-28)

No more inching: HaywireAbilities.ui is now the native
AbilitiesHud/SignatureAbility/Ability/InputBinding
structure copied verbatim (LayoutModes, anchors, sizes,
fonts, chip), only IDs, texture paths and state layers
adapted. Experiment risk: this exact nesting is unproven
in server CustomUI, so join the lobby FIRST — if
connecting fails with a CustomUI error, that is this
file; report it and we revert.
Pull, mvn package, replace jar, restart, boot check.
Join lobby first (hints visible), pick chicken, Animal
pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Hold battle axe in scramble, screenshot bottom-right:
ours should sit exactly on native Q/E/R, Q disc level
with E/R, chip letters matching vanilla size/colour.
Press E/R: grey symbol, cooldown sweep + seconds.
Finish a task: Q gold ring + bright sword.
No Inventory/Map hints over R; hints back in lobby.

## Previous retest — overlay final alignment + native letters (2026-12-28)

Pixel-measured from the both/ours/vanilla screenshots:
E/R slots sat 1px right of native, chips 1-2px right
and 2px too tall, Q centre 2px right. Root Right
50->51, chip height 30->29. Letters were 10x14px
bright white vs native 8x12px muted: now native
InputBinding style exactly (FontName Secondary,
FontSize 12, bold, uppercase, #ccd8e8 tint).
Pull, mvn package, replace jar, restart, boot check.
Join lobby first (hints visible), pick chicken, Animal
pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Hold battle axe in scramble, screenshot bottom-right:
ours should sit exactly on native Q/E/R and chips,
letters same size and muted colour as vanilla.
No Inventory/Map hints over R; hints back in lobby.

## Previous retest — overlay root restored, Q lowered (2026-12-28)

Measured centres from the both/ours-only/vanilla-only
screenshots: E/R slots and chips sat 16px right and
15px down from native, Q disc 16px right but 7px up,
Q chip 11px up. So the parent-inset correction went
the wrong way: root is back to genuine Right 50 /
Bottom 40, and Q alone moves down 18 units inside
the container (group Top -18, chip Top 108) — the
native Signature group has no explicit size, so its
Bottom 15 never meant background top -36.
Pull, mvn package, replace jar, restart, boot check.
Join lobby first (hints visible), pick chicken, Animal
pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Hold battle axe in scramble, screenshot bottom-right:
ours should sit exactly on native Q/E/R and chips,
Q disc bottom level with E/R. No Inventory/Map hints
over R; hints back in lobby.

## Previous retest — overlay parent-inset offset (2026-12-28)

Pixel measurement vs native (axe held): genuine
sizes already matched; ours sat 15px left/up because
native root lives in the client Hud parent inset
~12 units, CustomUI root is full-screen. Root now
Right 38 Bottom 28 (genuine 50/40 minus inset),
1.08 scale reverted, chips 32x30, letter 17.
Pull, mvn package, replace jar, restart, boot check.
Join lobby first (hints visible), pick chicken, Animal
pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Hold battle axe in scramble, screenshot bottom-right:
ours should sit exactly on native Q/E/R and chips.
No Inventory/Map hints over R; hints back in lobby.

## Previous retest — overlay scale, chips, hints (2026-12-28)

CustomUI rendered ~8% smaller and lower than native:
cluster scaled (Q 138, E/R 71, root Right 42 Bottom
52), chips genuine 32x24 Border 6 with larger letter.
Inventory/Map hints: hide now retries every tick until
it lands (scramble transfer poisoned it before).
Pull, mvn package, replace jar, restart, boot check.
Join lobby first (hints visible), pick chicken, Animal
pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

During scramble countdown: no Inventory/Map hints over
R. Hold battle axe, screenshot: ours on native, chips
square with matching letters. Hints back in lobby.

## Previous retest — native cooldown sweep texture (2026-12-28)

Cooldown textures uploaded and wired: E/R sweep now
uses native FillAbilityCooldown.png fill +
LineAbilityCooldown.png edge line (Ability.ui #Cooldown).
Pull, mvn package, replace jar, restart, boot check.
Join lobby first, pick chicken, Animal pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Press E and R: grey symbol, dark native sweep with
bright edge line drains over the slot with seconds,
bright again at ready. Q grey uncharged, gold ring +
bright sword after a task. Compare holding battle axe.

## Previous retest — native ability dimming (2026-12-28)

Pull, mvn package, replace jar, restart, boot check.
Join lobby first (connecting must succeed), pick chicken,
Animal pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Q starts uncharged: dark disc AND grey sword (not lit).
Finish a task: gold ring, bright sword. Press E and R:
symbol greys, dark cooldown sweep drains over the slot
with seconds, bright again at ready. Compare holding
battle axe. (Sweep texture since uploaded and wired — see top.)

## Previous retest — genuine native overlay geometry (2026-12-28)

Pull, mvn package, replace jar, restart, boot check.
Join lobby first (connecting must succeed), pick chicken,
Animal pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Hold battle axe and screenshot bottom-right: Haywire
cluster should sit exactly on native (root Right 50 /
Bottom 40, Q disc 128, E/R 66). Finish a task: Q gold
ring. Then selector edit/return check below.

## Previous retest — selector props after instance edit (2026-12-28)

After the overlay check below: in the lobby confirm all five
selector animals + labels stand. Then:

```
/haywire instance edit
/haywire instance return
```

Wait a few seconds in the lobby: all five selectors and labels
must be back, exactly one of each (no duplicates). Repeat
edit/return once more to confirm it stays one set. Also confirm
selectors still stand after a match ends and returns you.

## Previous retest — overlay placement + Q texture fix (2026-12-28)

FIRST upload 4 renamed PNGs (snapshot push cannot carry
binary; @2x filenames render red-X in CustomUI, proven
live): unzip haywire-ability-textures-renamed.zip, GitHub
ShatterpointStudio/Haywire, open
src/main/resources/Common/UI/Custom/Haywire, Add file >
Upload files, drag Assets folder so paths land as
Haywire/Assets/BackgroundSignatureAbilityNotReady.png,
BackgroundSignatureAbilityReady.png, StructureRight.png
and Haywire/Assets/Icons/SignatureAbility.png. Commit.
Then pull, mvn package, replace jar, restart, boot check.
Join lobby first, pick chicken, Animal pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Screenshot bottom-right holding battle axe too: ours should
sit on native cluster — Q dark disc + sword (no red X),
shadow gradient behind, E/R segmented, chips aligned.
Finish task: Q gold ring/blue halo.

## Previous retest — exact native ability textures (2026-12-27)

FIRST upload the 6 PNGs (snapshot push cannot carry
binary): GitHub repo ShatterpointStudio/Haywire, open
src/main/resources/Common/UI/Custom/Haywire, Add file >
Upload files, drag the Assets folder (with Icons inside)
so paths land as Haywire/Assets/*.png and
Haywire/Assets/Icons/SignatureAbility@2x.png. Commit.
Then Glorp pushes the held .ui/Java, pull, mvn package,
replace jar, restart, boot check first.
Join lobby first: connecting must succeed, Inventory/Map
hints visible in lobby. Pick chicken, Animal pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Screenshot bottom-right vs battle axe: Q dark disc +
signature sword, gold ring/blue halo after finishing a
task; E/R dark segmented radial + frame, warm glow when
ready, plain dark on cooldown with seconds. Hints hidden
in match, back in lobby.

## Previous retest — ability overlay vanilla textures (2026-12-27)

Pull, `mvn package`, replace jar, restart, boot check first.
Join lobby first: connecting must succeed, Inventory/Map
hints visible in lobby. Pick chicken, Animal pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Screenshot bottom-right, compare holding a battle axe.
From Alayna's UI.zip: no weapon-HUD .ui document exists
(native client overlay), so the overlay now references
the exact vanilla Common/UI textures directly — Q is a
CircularProgressBar ring (CircularProgressBarMask), E/R
are IngredientSlot frames, key chips are InputBinding.
No hand-drawn squares, no PNG upload needed for slots.
Symbols @ / >> / O remain icon placeholders. Q dimmed
with no charge, gold ring after finishing a task; E dims
with 15s countdown. Inventory/Map hints hidden in match,
back in lobby.

## Previous retest — ability overlay placement + hint hiding (2026-12-27)

Pull, `mvn package`, replace jar, restart, boot check first.
Join lobby first: connecting must succeed, Inventory/Map
hints visible in lobby. Pick chicken, Animal pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Screenshot bottom-right, compare holding a battle axe:
cluster smaller and lower than before (260 wide, Q round
96, E/R square 66, chips under), generic symbols in slots
(@ / >> / O placeholders until Alayna's PNGs), and
Inventory/Map hints hidden while the overlay is up.
Return to lobby: hints back. Vanilla slot/icon textures
are client Assets.zip only — extraction steps in the
ability-icons bundle README.

## Previous retest — vanilla-exact ability overlay (2026-12-27)

Pull, `mvn package`, replace jar, restart, boot check first.
Join lobby first: connecting must succeed. Pick chicken,
Animal pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Screenshot bottom-right and compare with holding a battle
axe: big round Q slot, square E/R slots, blue Q/E/R chips
under each, icon-only (placeholder colour icons until
Alayna's PNGs land at
`Common/UI/Custom/Haywire/Icons/AbilitySpin.png`,
`AbilityBurst.png`, `AbilityEgg.png`). Q dimmed with no
charge, bright after finishing a task. Press E: slot dims
with cooldown seconds counting down, bright again at 0.

## Previous retest — cow hold-F animation (2026-12-27)

Pull, `mvn package`, replace jar, restart, boot check first.
Pick cow, Animal pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

Hold F on anything for the full hold — pen gate (rescue),
exit gate, task sign: the cow should keep playing its hurt
flinch the whole hold, never the vanilla punch. Dig and
right-click likewise. Log once: `cow hold-F animation
replaced with Hurt`. Other animals unchanged.

## Previous retest — ability overlay, then chicken kit (2026-12-27)

Pull, `mvn package`, replace jar, restart, boot check first.
Join the lobby first: connecting must succeed. Pick chicken,
Animal pad, dummy farmer + 7 dummy animals, `/haywire skip`
(commands below). Screenshot the bottom-right corner: three
slots like the vanilla weapon overlay — big Q SPIN slot,
smaller E BURST and R EGG slots, blue Q/E/R key chip under
each, clear of the hotbar. Q starts dimmed "NO CHARGE";
finish a task and Q glows "CHARGED". Press E: E slot dims
and counts down from 15, then glows "READY". R likewise
against a real farmer (solo dummy does not eat it).

## Previous retest — CustomUI load fix, then chicken kit (2026-12-26)

Pull, `mvn package`, replace jar, restart, boot check first.
**Join the lobby first**: connecting must succeed with no
"Failed to load CustomUI documents". The ability bar used an
invalid `HorizontalAlignment: Right` (proven values are
Start/Center/End) and packed two root groups into one .ui
document; the egg splat is now its own document, matching
every proven HUD file exactly. Then the chicken kit below.
Pick chicken, Animal pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

1. Ability overlay bottom-right: Q SPIN dimmed NO CHARGE,
   E BURST and R EGG glowing READY (start with no charge).
2. Press Q with no charge: chat says complete a task. Finish a task station: chat + HUD `[Q] Spin CHARGED`. Press Q: chicken plays the battleaxe whirlwind spin
   animation (no axe visible — animation only, log line
   names the Battleaxe clip chosen); Q slot back to dimmed
   NO CHARGE. Screenshot mid-spin if you can.
3. Jump off a height and HOLD space while falling: flutter
   caps the fall and glides forward — no toggle anymore.
   Double jump still works on a fresh mid-air space press.
4. Spin knockback needs a real farmer standing within 2.5
   blocks (dummy farmer cannot be knocked back); solo, Q
   still spins and eats the cooldown.
5. Q/E/R do nothing while carried or penned.
6. Cooldowns (2026-12-26): E speed burst and R egg blind both
   default to 15 seconds, customizable via
   `SpeedBurstCooldownSeconds` / `EggCooldownSeconds` in
   `chicken.json`. A saved 12s speed cooldown migrates to 15s
   once at boot (log line, `ChickenCooldownVersion: 1`); after
   that, editing either value in chicken.json and restarting
   wins. Press E: E slot counts down from 15. R aimed at a real
   farmer: same 15s countdown (solo dummy farmer does not eat
   the egg cooldown).

## First: the server must boot and stay up

After replacing the jar, start the server and check the log before
anything else: Haywire loads, `carry rotation: ECS in-phase sync
registered` appears, and there is **no** `Failed to validate asset`,
no `Asset pack ShatterpointStudio:Haywire failed to load`, and no
`Asset validation FAILED` shutdown. (That shutdown happened on
2026-12-11: a task-sign *model* asset referenced the sign's `Blocks/`
files, which model assets may not do. Stations now use the real
sign block.) If the server shuts itself down, send the log — do not
try to test around it.


## Block asset checklist (Alayna, 2026-12-24)

Every block added so far has had an issue (sign model
validation, exit-gate offset/hitbox, wheat parent naming
a state not an asset, corn State null decode). Before
shipping any new block:

1. Parent id exists as an actual asset, not a block
   state or member inside another asset.
2. Null-clear only fields proven nullable in a working
   Haywire asset (Farming, Harvest/Soft/Physics, Use).
   Never null State or BlockEntity.
3. State definitions complete: every state the parent
   has is redeclared with animation, sound AND hitbox,
   or inherit the parent's states untouched.
4. Hitbox, interaction, model, texture and icon ids
   exist in vanilla data; model/texture roots valid.
5. Prefer parenting a proven working block and swapping
   only the look over parenting the thematic crop.
6. Boot validation is the first retest step, before any
   placement or gameplay check.

## Retest: chicken kit (2026-12-26)

Boot check first (new model asset Haywire_Chicken_Small +
speed-burst effect + ability input actions). Pick chicken at
the selector, Animal pad, then:

```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=7
/haywire skip
```

1. Ability bar bottom-right: [Q] Burst ready, [E] Egg ready,
   [R] Flutter off. Screenshot.
2. Q: speed burst ~3s, cooldown counts down on the bar.
3. Jump, press jump again mid-air: double jump (log
   "double jump"). If nothing, send log — client may not
   report the second press.
4. R on, jump off something tall: slow flutter fall +
   forward glide. R off: normal fall.
5. Walk through a 1-block-tall gap: chicken fits. Block
   breaking/targeting still crosshair-true (eye untouched).
6. E aimed at dummy farmer: chat says egg needs a real
   farmer (solo limit). Real-farmer blind needs a second
   player: E aimed at farmer = EGG splat HUD 3s.
7. Carried/penned chicken: Q/E/R do nothing.

## Retest: bigger pig (2026-12-26)

Alayna: increase the size of the pig. Pig is now 1.35x
vanilla everywhere: selector prop and dummy bodies via
`pig.json` `Scale: 1.35` (existing pig.json migrated once,
`SizeVersion: 1`, log line at boot), morphed player via the
new `Haywire_Pig_Big` model asset (Parent Pig, fixed scale)
named by the morph effect. Grab box scaled to 0.68, carry
rides lower/further out (0.42 / 0.65). Selector label height
follows the scaled model top automatically.

1. Pull, `mvn package`, replace jar, restart. **Boot check
   first**: server stays up, no asset validation failure
   (new model asset), boot log shows the pig-size migration
   line once.
2. Lobby: pig selector noticeably bigger than before, label
   clear above its head, pick still registers once.
3. Pig run (pick Pig, Animal pad):
   `/haywire dummy add --role=farmer --count=1` and
   `/haywire dummy add --role=animal --count=7`. In the
   farm you are a big pig; compare against dummy pigs and
   the other animals. Screenshot beside a sheep/goat.
4. Farmer run (Farmer pad +
   `/haywire dummy add --role=animal --count=8`): grab a
   dummy pig — aim box fits the bigger body, carried pig
   sits right in the hands, pen it in the pig pen.
5. Restart once more: no second migration line, pig stays
   big (saved values win after the one-time bump).

## Retest: vaulting off for animals (2026-12-26)

Alayna: disable vaulting for mobs. Vaulting is Hytale's
Mantling client feature; Haywire now sends it per player —
off for animals in a match (per-animal `VaultingEnabled`,
default false for all five), on for the farmer, on again in
the lobby. Sent at morph and again at the camera-lock step
so the world-transfer feature broadcast cannot overwrite it.

1. Pull, `mvn package`, replace jar, restart. **Boot check
   first**: server stays up, no asset validation failure.
   New `VaultingEnabled: false` appears in each animal JSON.
2. Lobby: vault/mantle over a fence or ledge as yourself —
   works normally.
3. Each animal in turn (pick at selector, queue as Animal):
   `/haywire dummy add --role=farmer --count=1` and
   `/haywire dummy add --role=animal --count=7`. In the
   farm, run at a fence/ledge and try to vault it: no
   mantle climb (normal jump still works). Log shows
   `vaulting disabled for <you> (<animal>)`.
4. Farmer run (Farmer pad +
   `/haywire dummy add --role=animal --count=8`): vaulting
   still works. Log shows `vaulting enabled for <you>
   (farmer)`.
5. Return to lobby after a match: vaulting works again.
   Disconnect/reconnect mid-match as an animal: still no
   vaulting after rejoining.
6. Optional config check: set `"VaultingEnabled": true` in
   `goat.json`, restart, goat can vault, others still cannot.
   Restore it to `false` afterwards.

## Retest: selector image labels rollout + back fix (2026-12-26)

Image labels replace nameplate lines on all five selectors,
fixed facing at each selector's saved yaw (Alayna: fixed angle
is cleanest). The label quad's back is now a copy of the front
rotated 180 degrees, so the same image reads normally from
behind — the first back quad (-Z normal, mirrored UV) showed
as an edge-on sliver in Alayna's screenshot. Generic
placeholder art; human artists replace the PNGs later.

**Upload order matters.** Chicken/cow/sheep/goat label PNGs are
not in the repo yet (snapshot pushes are text-only), so those
four selectors stand unlabelled and log once until Alayna
uploads the PNGs and Glorp pushes the held asset JSONs. Pig
label is complete. No nameplate fallback by design.

1. Pull, `mvn package`, replace jar, restart. **Boot check
   first**: server stays up, no asset validation failure.
2. Join lobby: pig label above the pig, NO nameplate lines on
   any selector, other four unlabelled with one log line each
   naming the pending PNG. Walk behind the pig: same label
   image, readable normally (not mirrored, not a sliver).
   Screenshot front and back.
3. F / right-click each selector: pick still registers once.
4. Return from a match: still one of each selector, pig label
   back. Restart/join: same.
5. After PNG upload + asset push: all five labelled, readable
   front and back, clear of heads/horns/ears (raise
   `SelectorNameplateOffset` per animal if a label touches).

## Retest: cow dig/use/activate animation (2026-12-26)

Per Alayna: the player
dig/use/activate swing whips the cow model, so a cow in play
now plays its own Hurt animation on Primary (dig), Secondary
(right-click activate) and Use (F) chain starts. Cow only;
other animals and the farmer unchanged.

1. Pick Cow at the selector, queue as Animal with a dummy
   farmer + animals to fill:
   `/haywire dummy add --role=farmer --count=1` and
   `/haywire dummy add --role=animal --count=7`
2. As the cow: left-click dig a block, right-click a task
   sign, press F at a sign/gate. Each should show the cow
   hurt flinch, not the body-whip swing. Log shows
   `cow Primary/Secondary/Use animation replaced with Hurt`
   (first five only).
3. Repeat as chicken/pig and as farmer: animations unchanged.
4. If the whip still shows, send the log — it names the set
   played, or lists the cow's sets if Hurt is missing.

## Retest: selector nameplate heights (2026-12-26)

Screenshot showed the coloured name missing on sheep/goat/cow
(hidden inside the model — it sat at a fixed +0.45) and below
the "F / click to pick" line on pig/chicken. Both lines now
ride tiny props anchored to each model's bounding-box top:
coloured NAME on top, "F / click to pick" under it, both
above the head. Per-animal `SelectorNameplateOffset` in each
animal JSON raises/lowers both lines (cow/goat 0.15, sheep
0.10, chicken/pig 0).

1. Pull, `mvn package`, replace jar, restart. Boot check first.
2. Join lobby, screenshot all five selectors: NAME above
   "F / click to pick", both clear of heads/horns/ears on
   chicken, pig, cow, sheep, goat.
3. If a line still touches a model, raise that animal's
   `SelectorNameplateOffset` by 0.1 in its JSON, restart,
   screenshot again — tell Glorp the value that looks right.
4. Return from a match: still one of each, lines up, pick
   still one message.

## Retest: dummy mix, countdown middle, selector nameplates (2026-12-26)

Fix batch after the prop-selector build (verified perfect):
dummy animals drew pure-random and could streak sheep/chickens
only; countdown sat low; selector text was one long line;
selectors vanished after a match (lobby chunk unload drops the
non-persistent props, and the return entry check could fire
while the player's world still read as the farm copy).

1. **Boot check first**: server stays up, no asset validation
   failure. Join lobby: exactly ONE of each selector, idle
   moving, two text lines above each — coloured upper-case
   animal name, then "F / click to pick" under it. Screenshot
   the nameplates (nameplate has no size/bold setting in
   0.8.3, so upper-case + colour is the emphasis; spacing of
   the two lines is the thing to judge).
2. **Dummy mix, several matches** — stand on Farmer pad:
   ```
   /haywire dummy add --role=animal --count=8
   ```
   Expected: all five animals among the eight (shuffled bag:
   every set of five dummy animals contains each animal once;
   console queue lines name each dummy's animal, and
   "Lobby: animal types" logs the match mix). End with
   `/haywire skip` twice, repeat once — mix again, no
   sheep/chicken-only match.
3. **Countdown middle** — animal run:
   ```
   /haywire dummy add --role=farmer --count=1
   /haywire dummy add --role=animal --count=7
   ```
   Big 5-1 on the pads and scramble 15-1 now sit at screen
   middle. Screenshot one number to judge exact height.
4. **Selectors after a match**: return to lobby from step 2/3
   — exactly one of each selector standing again, nameplates
   up, F/right-click pick still one message. Restart server,
   join: still one of each. Two players joining/returning at
   once must not double them (global manager + reservations).

## Retest: on-screen countdowns (2026-12-26)

Big centre-screen number, own HUD group: lobby final 5
seconds on the pads (queued real players only), scramble
whole 15 seconds ("Hide! Farmer released in" for animals,
"Farmer released in" for the farmer). Config:
`LobbyCountdownDisplaySeconds` in lobby.json (default 5,
0 = off), `ScrambleCountdownDisplaySeconds` in match.json
(default 0 = whole scramble, -1 = off). Chat countdown
messages unchanged.

1. **Boot check first** (new HUD layout file): server stays
   up, no asset validation failure. After boot, lobby.json
   has `LobbyCountdownDisplaySeconds: 5` and match.json has
   `ScrambleCountdownDisplaySeconds: 0`; your saved values
   elsewhere are unchanged.
2. **Animal run** — stand on the Animal pad, then paste:
   ```
   /haywire dummy add --role=farmer --count=1
   /haywire dummy add --role=animal --count=7
   ```
   Lobby fills, countdown jumps to 10 (chat). Expected: NO
   big number at 10-6; big "Match starting in" 5-4-3-2-1
   centre screen; number gone while the farm copy prepares;
   in the farm, "Hide! Farmer released in" 15 down to 1;
   at release the number disappears and the damage meter
   appears. Work a station: PRESS NOW / task bar / approach
   hint all still show normally.
3. **Step off / back on** — repeat step 2's queue. When the
   big 5 appears, step off the pad: number gone at once
   (countdown keeps running for the dummies). Step back on:
   number returns at the current second. Optional cancel:
   with the number showing, paste
   `/haywire dummy remove --role=animal --count=6`
   — below minimum, cancel chat, number gone.
4. **Farmer run + scramble skip** — stand on the Farmer pad:
   ```
   /haywire dummy add --role=animal --count=8
   ```
   Expected: lobby 5-1, then "Farmer released in" 15-1.
   Mid-scramble paste `/haywire skip`: number gone at once,
   damage meter appears, tasks unlock.
5. **Lobby skip** — queue minimum only (you on a pad plus):
   ```
   /haywire dummy add --role=animal --count=2
   /haywire dummy add --role=farmer --count=1
   /haywire skip
   ```
   Expected: no stuck lobby number; scramble countdown
   still shows 15-1.
6. **Not queued = no number** — stand OFF both pads:
   ```
   /haywire dummy add --role=animal --count=8
   /haywire dummy add --role=farmer --count=1
   ```
   Expected: no big number for you in the final 5, and none
   during their scramble. Cleanup:
   ```
   /haywire skip
   /haywire skip
   ```
7. Optional: disconnect mid-scramble, reconnect within a
   few seconds — number shows the current second, not 15.

## Retest: chat colours (2026-12-26)

All Haywire chat: gold bold "Haywire:" prefix, green body
for good news, red body for warnings, plain otherwise.
Console logging unchanged.

1. Pick a selector animal: gold prefix, green pick message,
   exactly once.
2. Run a command wrong (e.g. `/haywire dummy add --role=cat`):
   gold prefix, red warning.
3. `/haywire dummy` usage: gold first line, plain indented
   detail lines.
4. Step on/off a pad: joined queue green, left queue red.

## Retest: selector props + idle + nameplate (2026-12-26)

Selectors are now prop display animals (no NPC behaviour):
non-persistent, spawned/verified only when a player enters
the lobby (no per-second check), idle animation playing,
floating "Pig — F / click to pick" nameplate above each.
First lobby entry removes the old duplicated NPC selectors
(~50 per spot) — watch the log line counting them.

1. Boot clean, join lobby: exactly ONE of each selector,
   nameplate above each, idle animation moving (not statues).
   Log lists each model's animation sets + chosen idle set.
2. F once / right-click once: exactly one pick message each.
3. Run a match, return to lobby: still exactly one of each.
4. Restart server, join: still one of each (props do not
   persist; entry respawns them).

## Retest: selector pick message once (2026-12-26)

One F press fired both the entity-use event and the press
aim fallback, so "you picked the Chicken!" arrived twice.
Same player + same animal within 1 second is now one pick.

1. F on a selector animal once: exactly one pick message.
2. Right-click a selector animal once: exactly one message.
3. Pick a different animal straight after: message shows.
4. Pick the same animal again after a second: message shows.

## Retest: frozen-at-spawn recovery (2026-12-26)

The end screen freezes bodies with the infinite carry-freeze
effect, which is saved with the player — disconnecting or
stopping the server during the recap could leave you frozen
at spawn next launch (camera rotates, movement dead, painterly
Stun wash). Entering the lobby world (join or transfer) now checks once
for stale Haywire effects (freeze/slows/morph/ghost) on
anyone not in a match, with two bounded retries if still
loading — no per-second poll.

1. **Boot check**, replace jar, join frozen: on entering the
   lobby you should unfreeze, wash gone, and **no chat
   message** — the clear is logged to console only. Walk + V
   to confirm. Standing in the lobby afterwards: no repeated
   checks/messages.
2. **Normal match + end screen**: recap still freezes the
   shot, F skip returns you moving normally.
3. **Disconnect during recap, reconnect**: you rejoin the
   recap frozen in the shot, not freed in the lobby.

## Retest: all five animals (2026-12-24)

Chicken, pig, cow, sheep and goat are all playable now (no
abilities yet). Each animal has its own lobby selector, its
own pen, and its own config file. **Setup needed before a
match will start** (matches refuse with a message naming
what is missing — your existing coop is already the chicken
pen, nothing to re-place there):

1. **Boot check first** (riskiest): server stays up, no
   `Failed to validate asset` / `[NPC] FAIL` lines. New
   assets: 4 morph effects, 4 carry-slow effects, 9 NPC
   roles (dummy + selector per animal), 8 pen-gate blocks.
2. **Place the four new pen gates** in the template editor
   (`/haywire instance edit`), standing OUTSIDE each pen
   facing in with two blocks of clear fence line, exactly
   like the coop:
   ```
   /haywire pen gate --animal=pig
   /haywire pen gate --animal=cow
   /haywire pen gate --animal=sheep
   /haywire pen gate --animal=goat
   /haywire pen where
   ```
   Expected: each gives that animal's double gate; placing
   sets that pen; `where` lists all five pens SET. Wrong
   interior side? `/haywire pen flip --animal=pig` etc.
3. **Place the five lobby selectors**: stand in the Lobby
   where each animal should stand, facing the way it should
   face, then:
   ```
   /haywire animal set --animal=chicken
   /haywire animal set --animal=pig
   /haywire animal set --animal=cow
   /haywire animal set --animal=sheep
   /haywire animal set --animal=goat
   /haywire animal where
   ```
   Expected: one animal appears at each spot within a
   second and stands still (no wandering, clicks cannot
   hurt it). Restart the server once: still exactly one of
   each (no duplicates).
4. **Pick each animal**: press F on each selector, then
   right-click each selector. Expected: chat + HUD confirm
   "you picked the Pig!" etc. Fallback if a click does
   nothing: `/haywire animal select --animal=pig`.
   No pick at all = Chicken (by design, predictable).
   Several players may pick the same animal.
5. **Dummy mix + morph**: queue as Animal with a pick (try
   Cow), add dummies and a farmer dummy, start a match:
   ```
   /haywire dummy add --role=animal --count=3
   /haywire dummy add --role=farmer --count=1
   ```
   (or `--animal=pig` on the dummy command for specific
   dummy pigs). Expected: dummy animals are a random mix
   of the five, wandering; you morph into your pick, role
   title names it ("You are a Cow"), cow feels slower.
6. **Correct / wrong pen** (as farmer, or dummy farmer +
   `/haywire pen testpen --animal=pig`): grab a pig dummy
   (look directly at it, left-click — bigger animals have
   bigger grab boxes), carry it to the CHICKEN coop.
   Expected: "wrong pen" message + hover prompt, you keep
   carrying. Carry to the pig pen: penned there, pig gate
   shuts. Carry height/speed differ per animal (cow lowest
   and slowest — draft numbers, say what feels wrong).
7. **Rescue per pen**: pen a pig and a cow (testpen per
   type works), then hold F aiming at the pig gate for 5s.
   Expected: only the pig pen opens and only pigs run out;
   cow stays penned. Approach/hover prompts name the
   animal ("Hold F at the pig pen gate to rescue the pigs").
8. **End screen**: ranked lines name each player's animal
   ("Name (Pig) — N points").

Unverified until this retest: pig/cow/sheep/goat model ids
(listed in vanilla data, never live-morphed), selector
click events (F-aim fallback + select command cover it),
dummy/selector NPC roles for the new animals, carry
offsets and grab boxes per animal.

## Retest: Haywire Corn (2026-12-24)

Pull, `mvn package`, replace jar, restart. Boot check
first: server stays up, no `Failed to find parent` /
`Asset validation FAILED` (Haywire Corn is a new asset;
there is no burnt corn in vanilla, so it parents the
corn parents burnt wheat like Haywire Wheat, mature
corn look swapped in; the first attempt parented the
corn crop and null-cleared State, which failed decode
and shut the server down — State cannot be null).

**Haywire Corn:** creative library, Haywire > Decoration >
Haywire Corn. Place beside Haywire Wheat on grass/dirt/
farmland: mature corn look (tall stalk with cobs), same
soil-only placement as wheat, refused on stone/planks/
slabs. F on it: no harvest, no prompt. It should not
grow or change over time. Break support underneath: no
drop. Place in template, run a match, confirm it persists
and cannot be harvested in-match.

## Retest: Haywire Wheat parent fix (2026-12-24)

Boot check first: server stays up, no `Failed to find
parent` / `Asset validation FAILED` (the previous build
shut down: `Plant_Crop_Wheat_StageFinal` is a block state,
not an asset). Then the wheat + concurrent checks below.

## Retest: concurrent matches + commands + Haywire Wheat (2026-12-23)

Pull, `mvn package`, replace jar, restart. Boot check first
(no asset validation failure — Haywire Wheat is a new asset).

**Two concurrent dummy matches (solo):** queue match 1 with
yourself as farmer:
```
/haywire dummy add --role=animal --count=3
```
Farmer pad, then:
```
/haywire skip
```
Once in the farm, return to lobby is NOT needed: from the
match, queue match 2 dummies (console or chat):
```
/haywire dummy add --role=farmer --count=1
/haywire dummy add --role=animal --count=3
```
That cohort queues on the pads and its countdown runs while
match 1 plays; skip it with `/haywire skip` (it should skip
the lobby countdown, not your match). Expect a second farm
copy with wandering dummy chickens, match 1 unaffected:
grab/carry/pen in match 1, chat stays in your match, end
match 1 with `/haywire skip` twice (timer, then recap) and
confirm match 2 keeps running. Old forms (`/haywiredummy`,
`/haywireskip`) still work. `/haywire` alone lists areas.

**Haywire Wheat:** creative library, Haywire > Decoration >
Haywire Wheat. Its parent is burnt wheat, so placement
matches burnt wheat exactly: soil-type blocks only (grass,
dirt, farmland), refused on stone/planks/slabs just like
burnt wheat. Look should match mature wheat. F on it: no
harvest. Break support underneath: no drop. Place in
template, run a match, confirm it persists and cannot be
harvested in-match.

## Retest: Hytale 0.8.3 (2026-12-23)

Hytale updated to 0.8.3. The 0.8.3 Server JAR is
byte-identical to 0.8.2 except its manifest and Sentry
metadata, and every class Haywire uses diffed unchanged,
so this is a version-pin bump only (pom.xml, manifest
`ServerVersion >=0.8.3`, docs). No code or config changes.
Your existing HaywireMaps pack (`>=0.8.2`) still loads on
0.8.3 — no need to edit it. Pull, `mvn package`, replace
jar, restart on Hytale 0.8.3.

1. **Boot check first:** server stays up, Haywire loads,
   `carry rotation: ECS in-phase sync registered`, no
   `Failed to validate asset` / asset-pack shutdown.
2. **Pending end-screen retest:** animals-win recap and
   straight-to-lobby exit, exactly as in the next section
   below (F skip, timeout/operator, reconnect).
3. **Quick match sanity:** one farmer match — grab, carry,
   pen a dummy; one task station works.

## Retest: end screen exit transition (2026-12-16)

Alayna: leaving the recap took her back to spawn as a
human in third person before the lobby — sloppy. Cause:
the lobby camera was reset while bodies were still in
the farm, half a second before the return teleport (and
individual F skip waited 700ms after landing). Now the
fixed shot stays up through the transfer and the lobby
camera lands the moment you arrive in the lobby world.
Pull, `mvn package`, replace jar, restart, boot check.

1. **F skip:** animals-win recap as below, wait 5s, press
   F. Expect: recap shot, then straight to the lobby
   return point in the configured view. No farm spawn,
   no human third-person flash in the farm.
   ```
   /haywiredummy add --role=farmer --count=1
   /haywiredummy add --role=animal --count=2
   ```
   Animal pad, then:
   ```
   /haywireskip
   /haywireexit filldamage
   ```
   Hold F open a gate, walk through, then:
   ```
   /haywireexit testescape
   /haywireskip
   ```
   Recap shows; after 5s press F and watch the transition.
2. **Timeout/operator:** same recap, either wait out the
   90s or run `/haywireskip` during the recap. Same
   straight-to-lobby transition, V works on arrival.
3. **Reconnect:** disconnect during the recap, reconnect.
   Expect the recap shot, no farm-spawn flash. Then F
   skip as in step 1.

## Retest: end screen camera effect config (2026-12-16)

Alayna spotted a painterly wash / soft edges on the recap
shot and asked to keep it subtle with config options.
Haywire previously sent no depth-of-field/FOV (client chose
the look; not a Haywire overlay, not the ghost effect).
Now `camera.json` sends an explicit subtle focus band by
default (sharp 6-45 blocks, blur caps 0.3, FOV untouched).
Pull, `mvn package`, replace jar, restart, boot check.
New keys appear in `camera.json` on save; old values kept.

1. **Preview compare (template editor):**
   ```
   /haywireinstance edit
   /haywireendscreen preview --winner=animals
   ```
   Screenshot: farm sharp, only very near foreground /
   distant background soft. Then:
   ```
   /haywireendscreen exit
   /haywireendscreen preview --winner=farmer
   /haywireendscreen exit
   ```
2. **Tune/off check:** stop server, set
   `"EndScreenDepthOfFieldEnabled": false` in `camera.json`,
   restart, preview again — back to the old client look.
   Restore `true` afterwards (and any FOV/blur you changed
   for the test) so the subtle default is what ships.
   Optional: `"EndScreenFov": 55` preview = tighter shot;
   restore `0.0` after.
3. **Recap still works:** one animals-win recap (below)
   shows the same subtle shot, F skip returns to lobby
   normal camera/V.

## Retest: end screen recap (2026-12-16)

Fix first: `/haywireexit testescape` hardcoded gate 1, so
it refused whenever you had opened gate 2 — message
wrongly said no free dummy. Now it escapes a free dummy
regardless of which gate is open, reports the escaped
count, and refusal lists each dummy animal's state.

New: match end shows a recap in the farm copy for 90s —
fixed farm shot (separate animals-win / farmer-win camera),
headline, everyone's total points ranked most-first, your
own breakdown (tasks/pens/escape/bonus/rescue/consolation).
F skips YOU to the lobby after 5s; farm copy ends when
everyone skipped or 90s runs out. Chat still works.
Unset shot never blocks: text over current view + warning.
Pull, `mvn package`, replace jar, restart, boot check.

1. **Set both shots (template editor):** fly/stand where the
   camera should be, look at the farm, copyable:
   ```
   /haywireinstance edit
   /haywireendscreen set --winner=animals
   /haywireendscreen preview --winner=animals
   ```
   Check framing (screenshot). Then:
   ```
   /haywireendscreen exit
   ```
   Move to the farmer-win viewpoint, look at farm/coop:
   ```
   /haywireendscreen set --winner=farmer
   /haywireendscreen preview --winner=farmer
   /haywireendscreen exit
   /haywireendscreen where
   ```
   Both SET. Return to lobby.
2. **Animals-win recap:** animal match, you escape, one
   dummy escapes by test command (2/3 out = animals win):
   ```
   /haywiredummy add --role=farmer --count=1
   /haywiredummy add --role=animal --count=2
   ```
   Animal pad, then:
   ```
   /haywireskip
   /haywireexit filldamage
   ```
   Hold F open gate, walk through: escaped ghost. Then:
   ```
   /haywireexit testescape
   /haywireskip
   ```
   Recap: animals-win fixed shot, "THE ANIMALS ESCAPED!",
   ranked points (you +100 escape, dummies labelled 0),
   your breakdown, skip hint counting. F before 5s: told
   to wait. F after 5s: you return to lobby alone, camera
   normal, V works.
3. **Farmer-win recap:** farmer match, pen all three:
   ```
   /haywiredummy add --role=animal --count=3
   ```
   Farmer pad, then:
   ```
   /haywireskip
   ```
   Grab/pen all 3 dummy chickens: recap on farmer-win shot,
   "THE FARMER WINS!", you ranked first (+300 pens),
   breakdown shows Pens +300. Wait the full 90s once OR
   F-skip: lobby return normal. Disconnect/reconnect during
   recap once: back into the shot + recap.
4. **Second match normal:** queue again, morph/camera/tasks
   normal, no recap HUD left. Report: shot framing both
   winners (screenshots), ranked/breakdown numbers, skip
   timing, reconnect, lobby landing, any SEVERE/NPE.

## Retest: escaped ghost freecam (2026-12-16)

Escaped spectate is real freecam now (custom `Haywire_Escaped`
gamemode type: fly + no-clip), and the ghost should be slightly
transparent to everyone (opacity 0.55 asset value — steady
transparency is the main unverified piece; screenshot it).
Pull, `mvn package`, replace jar, restart, boot check first
(above — especially no asset validation failure for the new
GameMode / Effects / ModelVFX assets). Copyable:

1. **Escape into freecam:** animal match, escape through a gate:
   ```
   /haywiredummy add --role=farmer --count=1
   /haywiredummy add --role=animal --count=2
   ```
   Step on ANIMAL pad, then:
   ```
   /haywireskip
   /haywireexit filldamage
   ```
   Hold F 5s at a gate, walk through and keep going: morph off,
   chat says you are a ghost with fly controls. Fly UP, fly
   THROUGH the gate and through a farm wall/fence, WASD +
   jump/sneak up/down. V toggles camera; third person should
   show your own slightly transparent ghost — screenshot.
   Console: `is now an escaped ghost in freecam`.
2. **Ghost cannot play:** while ghosting, right-click a task
   sign, hold F at the coop (pen a dummy first if you want
   someone penned: `/haywirepen testpen`), tap F on gates,
   left-click blocks, try to open inventory / drop an item:
   nothing should happen, no prompts, no rescue progress.
   (Farmer-cannot-grab needs a real farmer — solo dummy farmer
   cannot try; parked for a second player. The ghost is
   intangible/invulnerable in the type, and grab only targets
   FREE animals.)
3. **Disconnect / reconnect escaped:** disconnect while ghosting,
   rejoin: back in the farm copy, ghost freecam again (chat:
   already escaped / back to spectating as a ghost), still
   transparent, still flying. Not re-morphed as a chicken.
4. **Match end lands normal:** end the match:
   ```
   /haywireskip
   ```
   Back in the lobby: normal walking (no fly, no no-clip),
   solid (not transparent), camera unlocked and V works,
   inventory opens, block breaking normal. Console:
   `left escaped freecam (match ended)`.
5. **Second match normal:** queue again (step 1 commands),
   skip: you morph into a chicken, camera locks third person,
   no ghost/fly. Report: transparency look (screenshot), fly
   toggle feel + controls, prompts while ghosting, reconnect,
   lobby landing, second match, any SEVERE/NPE.

## Retest: exit gate hitbox fix (2026-12-16)

Open states now carry vanilla Door_Large_Open_In/Out hitboxes;
missing hitboxes left an invisible closed wall in the opening
(right panel, live screenshot). Pull, `mvn package`, replace
jar, restart, boot check. No need to re-place gates.
Animal match, filldamage, hold F open EACH gate, walk through
the FULL 4-block width (left, centre, right) both ways — no
invisible wall anywhere. Setup tap in template editor too.

## Retest: simple exit gates (2026-12-15)

New: two exit gates. Each is a mirrored pair of large Lost
Civilization doors — pair 4 wide x 4 tall, each panel 2 wide.
Damage full = ready. Hold F 5s opens a gate permanently for
everyone; other gate stays shut; farmer cannot close it. Walk
through + a couple blocks past = escaped (+100, +25 bonus
beyond over-half). Blocked if over half penned / last-free
leaving penned teammates: rescue first, crossing sends you
back inside. Escaped = freecam spectate, morph off, V works.
Match ends no free/carried, timer, or all penned; winner named.

Pull, `mvn package`, replace jar, restart. Boot check first
(no asset validation failure). Copyable:

1. **Place both gates (template editor):** first break/remove
   the broken single door left by the previous build and
   clear the full 4 wide x 4 tall footprint — placement now
   refuses if any footprint cell is occupied, overwriting
   nothing.
   ```
   /haywireinstance edit
   /haywireexit gate --gate=1
   ```
   Stand INSIDE farm facing OUT, 4 wide x 4 tall clear, place
   door. Partner should auto-place beside it, mirrored — pair spans 4 blocks wide, both doors visible, neither overwriting the other.
   Screenshot the footprint and tap F on each panel in the
   editor to check both swing. Console should log panel A
   origin footprint steps 0/+1 and panel B origin steps
   +2/+3. Then:
   ```
   /haywireexit gate --gate=2
   ```
   Place gate 2 elsewhere, same way. Then:
   ```
   /haywireexit where
   ```
   Both SET. If escape side is wrong later:
   ```
   /haywireexit flip --gate=1
   ```
   Return to lobby (leave edit world) before queueing.
2. **Animal match + open + escape:**
   ```
   /haywiredummy add --role=farmer --count=1
   /haywiredummy add --role=animal --count=2
   ```
   Step on ANIMAL pad, then:
   ```
   /haywireskip
   ```
   Approach a gate: "fill damage meter first". Hover: not-ready
   prompt. Then:
   ```
   /haywireexit filldamage
   ```
   Approach/hover now ready. Aim at gate, HOLD F 5s (release
   once mid-hold: progress resets). Gate swings open, stays
   open. Walk through and keep going a couple blocks: escaped,
   morph off, freecam, V toggles, +100 banked in log. Other
   gate still shut. Dummy chickens cannot escape alone — match
   continues; end with:
   ```
   /haywireskip
   ```
   Winner message should say farmer wins (1/3 escaped).
3. **Blocked + rescue:** animal match as step 2, then:
   ```
   /haywirepen testpen
   /haywirepen testpen
   ```
   (2 of 3 penned = over half.) Fill damage, try hold F at
   gate: blocked prompt/message, gate will not open. Rescue
   at coop (hold F 5s), then gate opens normally.
4. **Farmer cannot close / grab cancels:** farmer match:
   ```
   /haywiredummy add --role=animal --count=3
   ```
   Farmer pad, skip, filldamage. Tap F on gate: nothing.
   (Grab-cancels-hold needs a second real player — parked.)
5. **Second match:** gates shut again, fresh copy, no
   NPE/SEVERE. Report: placement footprint/partner, swing,
   hover/approach words, hold/bar, escape depth feel,
   blocked, spectate, winner text.

## Retest: dummy spawn NPE + reconnect (2026-12-15)

Fix for: only 1 of 3 dummy chickens spawning (engine state
check NPE on a null sub-state aborted the spawn loop; penned
sweep then spammed the same NPE every second), and disconnect
killing the farm copy instantly (remove-when-empty was set at
spawn, so reconnect landed in the lobby). Now: null-safe state
reads, per-dummy spawn isolation, capped sweep logs, no
removal conditions while a match is live (removal is set at
match end), silent dummy return.

Pull, `mvn package`, replace jar, restart. Copyable:

1. **Farmer match, 3 chickens (riskiest first):**
   ```
   /haywiredummy add --role=animal --count=3
   ```
   Step on the FARMER pad, then:
   ```
   /haywireskip
   ```
   ALL THREE dummy chickens appear near animal spawn and
   WANDER. Console: three dummy state lines, no NPE, no
   "failed partway". Then:
   ```
   /haywireskip
   ```
2. **Grab/pen all three:** left-click grab each wandering
   chicken, carry to coop, pen it. Penned chickens wander
   the pen; console has NO repeating "could not ensure
   state Penned" lines. After the third, match should end
   (all penned) or:
   ```
   /haywireskip
   ```
   Land lobby third person, V toggles, no dummy UUID lines.
3. **Disconnect/reconnect:** start another match (step 1),
   disconnect mid-match, reconnect within 60 seconds — you
   should be put BACK IN the farm copy, not the lobby, and
   the match continues. Console: seat kept / rejoining, no
   "farm copy died".
4. **Second match:** repeat step 1 — 3 chickens wander,
   grab works, fresh copy.

Report: chicken count, wander yes/no, pen all yes/no,
reconnect result, any NPE/SEVERE/repeating lines.

## Retest: world-crash fix + dummy wander/grab (2026-12-15)

Fix for: the farm world crashing with StackOverflowError in
DummySpawner.resolveRef on dummy spawn (it called itself), then
SEVERE fast-tick spam against the dead world. resolveRef now
starts from the cached body ref; a dead farm copy ends the match
cleanly once and reopens the lobby; tick/glow failures log capped,
never per-tick. Dummies still spawn after a real player is in the
farm copy, Wander verified, mount invariant repaired.

Pull, `mvn package`, replace jar, restart. Copyable:

1. **Farmer match (riskiest first):**
   ```
   /haywiredummy add --role=animal --count=3
   ```
   Step on the FARMER pad, then:
   ```
   /haywireskip
   ```
   In the farm copy, dummy chickens should appear near animal
   spawn within a couple of seconds and WANDER (not stand still).
   Console should log copy config inherited values, dummy state=
   Wander, and no stale-ref spam. Then:
   ```
   /haywireskip
   ```
2. **Grab/carry/drop:** look directly at a wandering chicken,
   left-click grab — chicken must be IN your hands, wiggling,
   following smoothly while you walk/turn. Right-click drop,
   grab again.
3. **Pen/rescue:** carry a chicken to the coop (penned, wanders
   pen, gate shuts). As farmer you cannot rescue your own pen;
   check penned chicken wanders, then:
   ```
   /haywireskip
   ```
   Land lobby third person, V toggles.
4. **Animal match + rescue:** dummy farmer + step on animal pad:
   ```
   /haywiredummy add --role=farmer --count=1
   /haywiredummy add --role=animal --count=2
   /haywireskip
   /haywireskip
   ```
   Task sign + F works; if a dummy gets penned
   (`/haywirepen testpen` pens a free dummy), hold F at gate 5s
   to rescue — freed chicken runs out and wanders.
5. **Disconnect/reconnect:** mid-match, disconnect and reconnect
   within a minute — you should rejoin the farm copy (seat kept).
   Or stay disconnected over 60 seconds: the match ends cleanly
   and the lobby reopens, with NO repeating SEVERE lines.
6. **Second match:** repeat step 1 — chickens wander and grab
   works again, fresh copy, no crash on dummy spawn.

Report: wander yes/no, chicken in hands yes/no, disconnect
result, any Haywire mount/ref/state or SEVERE log lines.

## Retest: match into farm instance, legacy deleted (2026-12-14)

Every match now spawns a **fresh copy** of the HaywireFarm template
and runs there. Lobby world is `lobby` (`LobbyPadWorld` default;
saved `default`/`Default Flat` migrate). No `FarmWorld`, no legacy
layout. Farm setup only in the template editor
(`/haywireinstance edit`); lobby farm setup refuses with directions.
Spawn failure: first attempt requeues you with the reason, second
unqueues you with the reason.

Pull, `mvn package`, replace jar, restart. Copyable:

1. **Boot + status:**
   ```
   /haywireinstance status
   /haywirepad where
   /haywirespawn where
   /haywiretask list
   /haywirepen where
   ```
   Template layout set, lobby world `lobby`, no match copy yet.
   Farm setup in lobby must refuse:
   ```
   /haywirespawn set --role=animal
   ```
2. **Dummy match in instance:**
   ```
   /haywiredummy add --role=animal --count=3
   ```
   Step on animal pad, then:
   ```
   /haywireskip
   ```
   Wait for transfer into the farm copy (scramble). Dummy chickens
   should be in the copy with you. Then:
   ```
   /haywireskip
   ```
   Targeting far from spawn, task sign right-click + F, grab/pen
   if farmer, rescue hold at gate.
3. **End + return + cleanup:**
   ```
   /haywireskip
   ```
   Land at lobby return in third person, V toggles. Status shows
   no farm copy after a few seconds:
   ```
   /haywireinstance status
   ```
4. **Second match fresh:** repeat step 2; break a block in match 1
   first — match 2 must have it back (fresh copy).
5. **Failure path (optional):** rename template in `instance.json`
   to a missing name, restart, queue + skip twice: first failure
   requeues with reason, second unqueues with reason. Restore name.
6. **Reconnect (needs care):** mid-match disconnect/reconnect —
   you should rejoin the farm copy, re-morphed if animal.

## Retest: Hytale 0.8.2 + final camera + split config (2026-12-14)

V-tracking/join forcing/camera modes are scrapped. Final camera:
transfer in queued view -> morph -> unlocked third -> settle ->
lock. Lobby return puts everyone in `LobbyReturnCameraView`
(`camera.json`, default `"third"`, unlocked, V works).
Config is split (live JSON comments were tested and rejected):
`lobby/match/tasks/camera/instance/testing.json` + chicken/farmer.
Old `split config files (see docs/CONFIG.md)` migrates on first boot, then is ignored.

Pull, `mvn package`, replace jar, restart on Hytale 0.8.2. Copyable:

1. **Boot + migration:** log shows Haywire loaded, no asset
   validation failure, and a migration line if `split config files (see docs/CONFIG.md)`
   existed. In the plugin data folder, split files exist:
   `lobby.json match.json tasks.json camera.json instance.json
   testing.json chicken.json farmer.json`. Pads/spawns/stations/
   coop/template layout preserved (`/haywirepad where`,
   `/haywirespawn where`, `/haywiretask list`, `/haywirepen where`,
   `/haywireinstance status`).
2. **Dummy match targeting:**
   ```
   /haywiredummy add --role=animal --count=3
   ```
   Step on animal pad, then:
   ```
   /haywireskip
   /haywireskip
   ```
   As chicken, walk far from spawn: outline/break/place where you
   stand, right-click a task sign (prompt + work), F PRESS NOW.
3. **Return third + V:** end match:
   ```
   /haywireskip
   ```
   Land in lobby **third person**, press V -> first, V -> third.
4. **Config first:** set `"LobbyReturnCameraView": "first"` in
   `camera.json`, restart, run a dummy match to return (steps
   2-3) — land **first person**, V toggles. Set back to
   `"third"` after if third should stay default.
5. **Spike final camera:**
   ```
   /haywireinstance status
   /haywireinstance start
   ```
   Targeting check far from arrival, V does nothing while locked,
   then:
   ```
   /haywireinstance return
   ```
   Land in configured return view, V works. Start again = fresh copy.
6. **Second match:** repeat dummy match once; grab/pen a dummy
   as farmer if testing that role.

Report: boot/migration, targeting, return views, V, spike.

## Retest: reset-order camera spike (2026-12-14) — done live, superseded above

Deep-dive results live: lobbylock anchored at the lock spot
(teleport irrelevant), lockaftermove anchored at cameralock,
readygated only worked starting third, microteleport no change,
gamemode anchored at spawn — but **unlockthenlock targeting
WORKS** before and after locking. Return always lands third.
New candidate entry, automated (no manual cameralock): transfer
in queued view, morph, UNLOCKED third, settle, lock. The
returnpref variants share that entry; ONLY the return camera
packet differs, testing whether Camera Preference (On Spawn)
(Settings -> Gameplay -> Camera) reapplies on joining the lobby
world. Join camera forcing is still HELD; if this spike fails,
fallback is vtrack + join override (default view configurable).

For each mode: set the spawn preference, queue in the stated
view, start, quick targeting check far from arrival, return,
record landing view WITHOUT touching V, then press V once
(does it toggle?). Full matrix per mode: preference First /
Third / Remember Last Used x queued first / third. Start with
preference First + queued first (the native-restore hope), then
preference First + queued third, then preference Third.

1. **unlocklockauto** (candidate control, expect land third):
   `/haywireinstance camera --mode=unlocklockauto`,
   `/haywireinstance start`, check targeting, `/haywireinstance return`.
2. **returnpref-noreset** (no camera packet at all; may land
   still locked — release with `/haywireinstance cameraunlock`):
   `--mode=returnpref-noreset`, start, return, record, V?, cameraunlock.
3. **returnpref-customafter**: `--mode=returnpref-customafter`, start, return, record, V?
4. **returnpref-custombefore** (current-behaviour control, expect third):
   `--mode=returnpref-custombefore`, start, return, record, V?
5. **returnpref-unlockafter** (expect third): `--mode=returnpref-unlockafter`, start, return, record, V?
6. **returnpref-firstafter** (expect first): `--mode=returnpref-firstafter`, start, return, record, V?
7. **Sanity + regression:** `--mode=vtrack` restore; `--mode=proven`;
   normal dummy match (`/haywiredummy add --role=animal --count=3`,
   `/haywireskip`, task, grab/pen, return), second match.

Report per run: preference, queued view, landing view, V toggles?

## Retest: deep-dive camera spike (2026-12-14) — done live, superseded above

V-tracking works and vtrack restores third (live). Relock and
lockmorph anchored; morphfirst targeting worked, no restore.
Native-fix hunt continues; join camera forcing is HELD until
vtrack is chosen. Ordered by information per test — each from
first person unless said, targeting = outline/break/place/F
prompt exactly at crosshair far from arrival/lock spot:

1. **lobbylock:** `/haywireinstance camera --mode=lobbylock`,
   `/haywireinstance start` (locks third in the lobby, no
   transfer/morph). Walk 10+ blocks, turn 180°, check outline.
   Anchored at the lock spot = lock alone anchors targeting.
   `/haywireinstance return` unlocks; check your view.
2. **unlockthenlock:** `--mode=unlockthenlock`, start. In the
   copy you are a chicken in UNLOCKED third: walk/check first,
   then `/haywireinstance cameralock`, walk/check again.
   Return, check view.
3. **lockaftermove:** `--mode=lockaftermove`, start. Chicken,
   camera untouched: walk 20 blocks, turn 180°,
   `/haywireinstance cameralock`, walk/check. Anchored at lock
   spot vs arrival is the tell. Return, check view.
4. **readygated:** `--mode=readygated`, start. Morph+lock wait
   for PlayerReadyEvent (log line gives the wait; 10s timeout
   fallback says so in chat). Walk/check, return, check view.
5. **microteleport:** `--mode=delayed`, start (known anchored).
   `/haywireinstance microteleport --distance=0`, check outline;
   then `--distance=2`, check again. Return.
6. **gamemode:** `--mode=gamemode`, start. Engine GameModeType
   applies morph + locked camera after arrival. Walk/check,
   return (engine exit should unmorph + restore view), check.
   ForcePerspective was NOT built: no clean server-side trigger
   verified in 0.8.1 (interaction-chain only) — skipped, not faked.
   Custom chicken model deferred.
7. **Sanity + regression:** `--mode=vtrack` start/return restore;
   `--mode=proven` start/return; normal dummy match end to end
   (`/haywiredummy add --role=animal --count=3`, `/haywireskip`,
   task, grab/pen, return), second match.

Report per mode: targeting clean or anchored (where), return view.

## Retest: V-tracking + camera diagnostics (2026-12-14) — done live, superseded above

Modes A/B FAILED live: outlines anchored at the teleport
location, facing-dependent. Only the unlocked prime targets
correctly, so the default mode is back to `proven` (a saved
custom/delayed migrates to proven once; both stay selectable,
labelled failed). Two new things to try, riskiest first:

1. **Does V-tracking hear the key?** In the lobby, first
   person: `/haywireinstance cameracalibrate --view=first`,
   then press V (view should toggle to third — if it does
   NOT toggle, the declared action shadows vanilla; report
   that first). `/haywireinstance camerastate` should say
   tracked third, 1 V heard. V again, camerastate flips to
   first. Also try: V while chat is open / in a menu (does
   it count?), and check Settings -> Controls shows
   "Haywire Camera Watch" bound to V. Disconnect/reconnect too:
   tracking is not yet cleared on disconnect, so note whether
   camerastate is stale after rejoin (known limitation).
2. **vtrack restore:** `/haywireinstance camera --mode=vtrack`.
   Calibrate first, start, targeting far from arrival,
   return — view should restore first. Then V to third in
   the lobby (camerastate: third), start, return — view
   should restore THIRD without touching V. Press V inside
   the copy too: it must do nothing and not flip tracking
   (camerastate after return still matches).
3. **Diagnostics** (targeting only, each from first person):
   `--mode=relock`, `--mode=morphfirst` (brief chicken in
   the lobby is expected), `--mode=lockmorph`. Each: start,
   walk 10+ blocks, turn 180°, outline/break/place/F prompt
   at pitch down/level/up, return, check view.
4. **Proven sanity + regression:** `--mode=proven` start/
   return first person; normal dummy match end to end
   (`/haywiredummy add --role=animal --count=3`,
   `/haywireskip`, task, grab/pen, return), second match.

Report: V toggle shadowed or not, camerastate flips,
vtrack return view both ways, diagnostic targeting per mode.

## Retest: camera Modes A/B (2026-12-14) — FAILED LIVE, superseded above

Locked prime failed live (targeting anchored wrong across the
transfer) and is removed/ignored — a saved
`InstanceCameraLockedPrime: true` can no longer activate it.
Two new spike-only sequences, neither primes in the lobby, so
the view you start in should be the view you return to.
Normal matches are unchanged (proven unlocked prime).
`/haywireinstance status` shows the mode; change it with
`/haywireinstance camera --mode=custom|delayed|proven`
(saved, no restart). Pass for a mode = targeting exactly at
the crosshair everywhere AND return view = starting view,
both starting views. Riskiest first:

1. **Mode A custom overlay:** `/haywireinstance camera
   --mode=custom`. Run twice — once starting FIRST PERSON
   (no V), once starting THIRD (V in the lobby). Each run:
   `/haywireinstance start`; aim at a block at arrival; walk
   10+ blocks, turn 180°; outline + break + place + F prompt
   on a task sign / pen gate at pitch about -45 / 0 / +45;
   press V in the copy (must do nothing);
   `/haywireinstance return` and check your view WITHOUT
   touching V; then V once to confirm the toggle still works.
2. **Mode B delayed vanilla lock:** `/haywireinstance camera
   --mode=delayed`, then the same two runs and checks.
3. **Proven sanity:** `/haywireinstance camera --mode=proven`,
   start first person, targeting far from arrival, return
   first person (queued-third restore is NOT expected here).
4. **Regression:** normal dummy match end to end (farmer pad
   + `/haywiredummy add --role=animal --count=3`,
   `/haywireskip`, task, grab/pen, return), second match.

Report per mode: targeting at crosshair or anchored/diverged
(where, which pitch), V-in-copy behaviour, and return view
for each starting view.

## Retest: Slice 1 world guards + camera experiment (2026-12-13)

Slice 0 passed live (fresh copy, transfer targeting, first-person
return, fresh second copy, normal dummy match intact). Slice 1
teaches Haywire which world everything belongs to. Matches still
run in the lobby/default world (LEGACY layout); farm setup inside
the template edit world now writes a separate TEMPLATE layout and
cannot clobber the working game. Riskiest first:

1. **Camera experiment (SUPERSEDED by Modes A/B above —
   locked prime failed live):** `InstanceCameraLockedPrime`
   defaulted true in that build. Start in FIRST PERSON, no V, in
   the lobby: `/haywireinstance start`. In the copy, walk far from
   arrival: block outline/break/place must track the chicken in
   all directions. `/haywireinstance return`: your view should
   restore to first person. Then press V (third person) in the
   lobby, `/haywireinstance start` again, targeting check again,
   return: view should restore to THIRD person. If targeting is
   anchored/wrong in either run, set `InstanceCameraLockedPrime`
   to false in split config files (see docs/CONFIG.md), restart, and confirm the proven
   sequence is back (unlocked prime, first-person return).
2. **Wrong-world refusals:** in the template edit world
   (`/haywireinstance edit`): `/haywirepad set --role=animal`,
   `/haywirelobby set`, and
   `/haywiredummy add --role=animal --count=3` must all refuse,
   naming expected lobby vs actual template edit world, changing
   nothing. In a live spike copy: `/haywirespawn set --role=animal`
   and placing a task sign / pen gate must refuse (setup never
   registers in a copy).
3. **Template layout without clobbering:** in the template edit
   world set `/haywirespawn set --role=animal`,
   `/haywirespawn set --role=farmer`, place one task sign
   (`/haywiretask sign`) and the pen gate (`/haywirepen gate`).
   Each reply must say TEMPLATE layout. `/haywirespawn where`,
   `/haywiretask list`, `/haywirepen where` show LEGACY and
   TEMPLATE separately; legacy values must be unchanged.
4. **LOCK guard:** return to the lobby WITHOUT restarting after
   editing (edit world still loaded), then
   `/haywireinstance start`. Expect "unloading it first" then a
   normal fresh copy — no LOCK stack trace, no hang.
5. **Status labels:** `/haywireinstance status` shows template
   WorldGen type, camera experiment mode, template layout summary,
   and which kind of world you are in.
6. **Regression:** normal dummy match end to end in the default
   world (farmer pad + `/haywiredummy add --role=animal --count=3`,
   `/haywireskip` countdown/scramble, task, grab/pen, return),
   then a second match. Legacy setup in the lobby still works.

## Retest: Slice 0 separate-worlds spike (2026-12-13)

Slice 0 is a throwaway mechanism test, not a match: prove a
fresh farm-template copy spawns, transfers you in as a chicken
with working targeting, returns you to the lobby in first
person, and is removed — twice, with the second copy fresh.
No match flow changes yet. Decisions baked in: template lives
on this server (never packed into the plugin, never
distributed), farm rebuilt from scratch in the template,
Haywire owns the lobby return (never the engine return point,
which is the pad you left from).

**One-time template setup (beginner walkthrough):**

1. Fresh reboot, boot-check as above. Make sure the lobby
   return point is set: stand in the lobby barn, NOT on a pad,
   `/haywirelobby set`. (The spike refuses to start without it,
   so you can never be stranded in a copy.)
2. Create the template in the WRITABLE HaywireMaps folder pack
   (SETUP.md Step 6c — bare `edit new` fails "Cannot edit
   instances when using launcher assets"):
   `/instances edit new HaywireFarm --pack=ShatterpointStudio:HaywireMaps`
   Then set WorldGen to Flat in its instance.bson and restart.
   This only creates the template asset — it does not take you
   there.
3. `/haywireinstance edit` — loads the template in edit mode
   and sends you there. Build a small test farm from scratch:
   flat ground, a few blocks you can break/place, something to
   outline far from where you arrive. (Full farm, signs, gate,
   and spawns come in later slices — keep this tiny.)
4. Stand where animals should arrive in a fresh copy and run
   `/haywireinstance setarrival`. It only works in the template
   edit world; anywhere else it refuses and says where you are.
5. `/haywireinstance return` — back to the lobby return point.
6. `/haywireinstance status` — template exists, arrival set,
   lobby return set, no spike copy live.

**The spike test (start in FIRST PERSON, do not press V):**

1. In the lobby, `/haywireinstance start`. Expect chat/log:
   spawning fresh copy, copy ready with its world name, camera
   primed unlocked, transfer after ~1 second, chicken + locked
   third person ~500ms after transfer.
2. **Targeting (riskiest):** walk far from arrival. Block
   outline, break, and place must track the chicken facing
   north/south/east/west — NOT anchored at arrival. Break a
   block and place one somewhere obvious; you will check the
   next copy is fresh.
3. `/haywireinstance return`. Expect: unmorph, first person,
   lobby return point (NOT a pad, no instant re-queue), log
   "verified empty and marked for removal".
4. `/haywireinstance status` — no spike copy live.
5. **Fresh-copy proof:** `/haywireinstance start` again. The
   block you broke/placed in step 2 must be back to template
   state. Return again.
6. **Refusals:** try `/haywireinstance setarrival` in the
   lobby (must refuse, wrong world) and `/haywireinstance
   start` twice without returning (second must refuse).
7. **Regression:** normal dummy match still works end to end —
   pads, countdown, scramble camera, tasks, grab/penned,
   return to lobby, second match.

If anything fails, send the log lines starting
"Haywire spike:" plus which step and which world you were in.

## Retest: ancient-torch spark glow + seam wedge (2026-12-12)

Fresh reboot, boot-check as above (new
`Haywire_StationSpark` particle spawner must validate —
watch for unknown-parent/spawner errors naming it).
No re-place needed.

1. **Station glow (riskiest):** no glow in scramble; at
   farmer release active signs get magical amber sparks
   in a roughly one-block halo around the sign, slow
   rising, visible in daylight, NO light pool (chickens
   at the sign keep normal lighting); completed station
   stops; match end clears. If sparks appear in one
   quadrant only or look washed out, screenshot it.
2. **Penned chicken seam:** `/haywirepen testpen` (at
   least 2 dummy animals): lands just inside the gate
   OFF the centre seam, walks deeper into the pen and
   wanders there without pressing into the gate seam;
   rescue still runs out through the open gate.
3. **Regression:** hover name prompts, approach lines,
   rescue/damage/task bars, grab perfect, mirrored
   gate, first-person camera, second match correct.

## Retest: emissive sparkle glow + penned wander (2026-12-12)

Fresh reboot, boot-check as above (new particle system asset
must validate). No re-place needed.

1. **Station glow (riskiest):** no glow in scramble; at
   farmer release active signs sparkle faint amber around
   the sign itself (a block or two, no light pool — chickens
   standing by a sign keep normal entity lighting);
   completed station stops sparkling; match end clears it.
   Log: "station glow on — N active sign(s) sparkling".
2. **Gate prompt:** hover gate with someone penned:
   "Hold [F] to rescue" with blue keycap, NO "(N penned)".
3. **Gate approach:** approach the gate with nobody penned:
   no approach line. With someone penned: rescue approach
   line shows.
4. **Penned chicken:** pen a dummy (`/haywirepen testpen`
   with at least 2 dummy animals): it lands just over half
   a block inside the double-gate centre, facing into the
   pen, and WANDERS the pen (log "is in Penned state").
   Rescue: gate opens, chicken runs out.
5. **Regression:** hover name prompts, rescue/damage/task
   bars, grab perfect, mirrored gate, first-person camera,
   second match correct again.

## Retest: hover delivery + bars + softer glow (2026-12-12)

Fresh reboot, boot-check as above. No re-place needed.

1. **Hover prompt delivery (riskiest):** in a match as a
   chicken, hover an ACTIVE sign: vanilla crosshair prompt
   shows just its name, exactly with the outline; inactive
   and completed signs show no prompt. Hover the gate with
   someone penned: "Hold [F] to rescue (N penned)" with the
   blue keycap — NOT the default "Press [F] to open" (that
   text is lobby-only). Right-click start still works.
2. **Approach HUD position:** approach a station/gate: the
   styled line sits ABOVE the health bar/hotbar, fully
   readable, below the task/rescue bar slot.
3. **Rescue bar:** hold F at the gate with someone penned:
   bottom-centre "Rescuing" bar fills over the hold
   seconds; letting go hides it; finishing hides it.
4. **Damage bar:** top centre label plus fill bar; fill
   grows as stations complete, both teams see it, full
   when the meter fills.
5. **Softer glow:** active signs glow soft amber radius 6
   at farmer release; chickens near a sign no longer get
   strange entity lighting; still visible in daylight.
6. **Regression:** task bar + PRESS NOW unchanged, grab/
   penned perfect, mirrored gate, first-person camera,
   second match prompts/bars correct again.

## Retest: approach HUD + hover name + repair bar + sign glow (2026-12-12)

Fresh reboot, boot-check as above (six per-station sign
variants with On/Off glow states must validate). No sign
re-place needed: placed legacy signs migrate to their slot
variant at scramble (log "migrated station N sign").

1. **Hover = name only, never flips:** in a match as a
   chicken, rotate around an INACTIVE station sign: no
   prompt at all, and never a neighbouring station's name.
   Hover an ACTIVE sign: vanilla crosshair prompt with just
   its name ("Crank feed winch"), exactly with the outline.
   Completed station: no prompt.
2. **Approach HUD:** walk toward an active station — styled
   HUD line "Right-click the crank feed winch to start"
   (keep-breaking/full variants by state). Approach the
   gate: rescue line when someone is penned, coop line
   otherwise. Farmer: mess-it-up / busy / carry-to-coop
   lines. Approach line hides when you walk away and never
   hides PRESS NOW or the damage meter.
3. **Gate keycap:** hover the gate with someone penned:
   "Hold [F] to rescue (N penned)" with the big blue keycap
   for your real interact key, like vanilla "Press [F] to
   open". Lobby gate hover reads "Press [F] to open".
4. **Repair bar:** right-click a station to start working:
   bottom-centre bar shows station name + hits and fills
   0/3 -> 3/3 as hits land; PRESS NOW shows above it
   separately; leaving/completing hides the bar.
5. **Glow on the sign:** no glow in scramble; at farmer
   release active signs glow amber radius 6 (softened; radius 10 made entity lighting look strange) (log "station
   glow on — N active sign(s) lit"); check daylight
   visibility. Completing stops that sign; match end turns
   all off. No invisible block above signs any more.
6. **Regression:** grab/penned perfect, mirrored double
   gate flawless, camera first-person no-V, regular
   gate/sign building only, second match prompts/glow/bar
   correct again.

## Retest: mirrored double gate + instant hover prompt (2026-12-12)

Fresh reboot, boot-check as above. **Re-place the pen gate
once** (`/haywirepen gate`, stand OUTSIDE the coop facing in,
two blocks of clear fence line): panel B now auto-places
MIRRORED — facing the opposite way to panel A, exactly how
vanilla double gates pair (one facing north, the other
south). Chat/log say "mirrored"; `/haywirepen where` shows
"DOUBLE gate (mirrored panels, vanilla pairing)". An old
double gate keeps its identical-panel swing until re-placed.
Separate lobby/farm worlds are the NEXT focused update, not
this one.

1. **Mirrored swing:** lobby F on either panel — both panels
   swing OUTWARDS as one solid gate, large pathway in the
   middle, posts solid, walk through the centre. F again
   shuts both. In a match: rescue opens both and they stay
   open; penning a chicken shuts both; penned chicken lands
   half a block inside the centre (unchanged, perfect).
2. **Instant hover prompt:** in a match, slide the cursor
   onto/off the gate (either panel, edges/posts/top/bottom,
   open panel too) and a task sign. Prompt appears the
   MOMENT the cursor hovers the hitbox, like vanilla, and
   disappears off it — no quarter-second lag, not only the
   middle, not before hovering. One prompt only.
3. **Regression:** camera from first person no V (unlocked
   prime, outlines far from spawn, first person after
   match), grab perfect, task right-click + PRESS NOW,
   regular hardwood gate still just building, second match
   clean, farmer view never changes.

## Retest: unlocked prime revert + whole-hitbox prompt (2026-12-12)

Fresh reboot, boot-check as above. No gate re-place needed.
The polish round's LOCKED camera prime broke block outlines
again (only visible when starting in third person), and the
gate prompt only fired in the very middle of the block. Both
reverted/fixed; grab and penned untouched.

1. **Outlines from first person:** start in FIRST person, do
   NOT press V. Queue as animal + dummies, `/haywireskip`.
   Log order: "primed into third person (unlocked, before
   teleport)" -> teleport ~1s later -> "is now a chicken" +
   "locked for the match" ~0.5s after that. Far from spawn,
   block outline/break/place track the chicken N/S/E/W.
2. **Camera hand-back:** end the match (`/haywireskip` in
   PLAYING). You should be back in FIRST person in the lobby.
   Honest tradeoff: the server cannot read your pre-game
   view, and the locked prime that could restore it breaks
   targeting — so if you queued in third person you will end
   in first and press V. Targeting correctness wins.
3. **Whole-hitbox prompt:** in a match, slide the cursor
   across the whole pen gate (edges, posts, top/bottom) and
   a task sign. Prompt shows anywhere on the hitbox outline,
   like vanilla — not only the very middle — and disappears
   off it. Open gate panel too. One prompt only.
3b. **Double gate (re-place once):** the pen gate is now a
   DOUBLE gate. In the lobby, `/haywirepen gate`, stand
   OUTSIDE the coop facing in with two blocks of clear fence
   line, place it: second panel auto-places to your right,
   chat/log confirm both panels + centre. Occupied right
   block = placement refused with explanation. In a match:
   rescue opens BOTH panels together (animation/sound,
   posts solid), walk through the wide opening, prompt on
   either panel; penning shuts both; penned chicken lands
   half a block inside the CENTRE. `/haywirepen where`
   shows DOUBLE gate + panel cells. Old single gate keeps
   working until re-placed. Regular hardwood gates are
   still just building.
4. **Regression:** regular hardwood gate/sign still just
   building (no message, pen unchanged), gate opening
   flawless, grab perfect, penned half-block perfect,
   right-click task + PRESS NOW, rescue stays open until
   penned, second match clean, farmer view never changes.

## Retest: hover-hitbox prompts, regular gates, camera restore, polish (2026-12-12)
(Superseded for camera: locked prime broke outlines; see section above.)

Fresh reboot, boot-check as above. No gate re-place needed.

1. **Regular gate/sign are just building:** in the lobby place a
   regular hardwood gate and a regular construction sign. No
   Haywire chat message, `/haywirepen where` unchanged, no new
   station in `/haywiretask list`. Then `/haywirepen gate` +
   place the Haywire gate: coop sets with the usual message.
2. **Hover = actual hitbox:** in a match as chicken, slide the
   cursor onto a task sign and the pen gate. Prompt appears
   exactly when the cursor is on the sign/gate hitbox outline
   (compare with the vanilla outline), disappears off it —
   including the swung-open gate panel. One prompt only, with
   station name/hits. Grab prompt on a chicken unchanged.
3. **Camera restore, first person:** start in FIRST person, do
   NOT press V. Queue as animal + dummies, `/haywireskip`.
   Transition should feel snappy: third person in lobby, teleport
   ~0.4s later (everyone together), chicken ~0.5s after that.
   Block outline/break/place far from spawn still track you
   (N/S/E/W) — if they anchor at the pad/spawn again, send the
   log sequence; that is the locked-prime risk. End the match
   (`/haywireskip` in PLAYING): you should be back in FIRST
   person in the lobby.
4. **Camera restore, third person:** press V into third person
   BEFORE queueing, play/end a match: lobby view stays third.
5. **Regression:** gate opening flawless, grab perfect, penned
   half-block perfect, right-click task + PRESS NOW, rescue
   stays open until penned, second match clean, farmer view
   never changes.

## Retest: camera prime, gate animation/F, prompt range (2026-12-12 round)

Fresh reboot, boot-check as above. Re-place the pen gate once with
`/haywirepen gate` standing outside the coop (state animations changed).
**Start in FIRST person and do NOT press V** — that is the whole test.

1. **Gate animation + F in lobby:** aim at the gate, press F. Log should
   say "pen gate Use seen #1", the panel should visibly swing open with
   sound, post still solid, walk through. F again swings it shut.
   If no "Use seen" log, F never reached Haywire — send that.
2. **Camera prime:** queue as animal (dummy farmer + 2 dummy animals),
   `/haywireskip`. In the lobby your view should flip to third person
   (unlocked prime) about a second before you teleport to the farm,
   morph about a second after arrival, then lock. Log order:
   "priming third-person camera ... BEFORE the farm teleport",
   "teleporting ... to the farm", "is now a chicken",
   "now in third person (locked for the match)".
3. **Block origin from first person:** walk FAR from farm spawn.
   Block outline follows cursor; break/place where you point,
   facing N/S/E/W. If view never flipped in the lobby, the unlocked
   prime was ignored — send the log sequence.
4. **Prompt range/boundary:** sign/gate prompts should show from
   further away (range 6) and line up with the model boundary,
   not only at really close range. Grab feel unchanged — do not
   re-tune it; report only if it regressed. Penned half-block
   location unchanged.
5. **Regression:** right-click task + PRESS NOW, rescue gate stays
   open until penned, second match, lobby camera normal after match,
   farmer view never changes.

## Retest: real gate, model-sized prompts, half-block pen, block origin (2026-12-11 night round)

Fresh server reboot first. Boot-check as above — especially no
asset validation failure (the pen gate now redeclares its door
states). If the gate was placed before this build, re-place it
once with `/haywirepen gate` standing outside the coop, so the
real gate block is in the cell. Then, in order:

1. **Real gate in the lobby:** aim at the pen gate and press F —
   it should swing open like a vanilla gate, post still solid,
   walk through the opening. F again swings it shut. Log should
   say "pen gate swung open (real gate state ...)". If it says
   "no door states ... walk-through fallback", send that log
   line with the state list.
2. **Prompt = hover the model:** as chicken in a match, slide
   your cursor toward a task sign and the gate. The prompt
   should appear only when the cursor is on the sign/gate
   itself — not half a block early. Same for the farmer grab
   prompt on a chicken.
3. **Grab = look at the model:** as farmer, miss a chicken by
   half its width and left-click/Q — no grab. Look straight at
   the chicken model — grab works, prompt and grab agree.
4. **Half-block pen:** pen a chicken (carry or
   `/haywirepen testpen` with at least 2 dummy animals). It
   should land half a block over the gate, right on the other
   side, not stuck in the gate, and wander the pen. Gate swings
   shut behind it. Rescue: gate swings open, stays open, walk
   through; pen another chicken and it shuts.
5. **Second match testpen:** finish the match, start a second
   one the same way, run `/haywirepen testpen` again — it
   should pen a free dummy. If it refuses, the chat now lists
   every animal's dummy/real + state — send that line.
6. **Block origin:** as chicken, walk FAR from the farm animal
   spawn. Block outline should follow your cursor, and
   breaking/placing should happen where you point, facing
   north/south/east/west. Log should show "re-anchored ...
   after morph" about 2 seconds into the scramble. If breaks
   still land around spawn, they will cancel + log — send
   those lines. Note: clicks/morph/camera now land in stages
   over ~2 seconds at scramble start; that sequencing is the
   fix being tested.
7. **Regression:** right-click task start + PRESS NOW on screen,
   F doors in lobby, carry height/pose/rotation, rescue hold,
   lobby right-click normal after match.

## Retest: right-click/coop/grab/block-origin fixes (2026-12-11 late round)

Fresh server reboot first (the block-breaking bug returned after a
reboot, so test from a cold start). Boot-check as above, then:

1. **Coop set:** `/haywirepen where` and `/haywirepen` help should
   both say the coop is SET at your gate (a placed gate now counts
   even if the saved flag was lost). If NOT SET, re-place the gate
   or `/haywirepen set` at it, then check again.
2. **One prompt only:** in a match as chicken, point at a task
   sign — only the bottom prompt ("Right-click to start: ...")
   shows, no middle "RIGHT-CLICK TO BREAK IT". Same at the gate:
   only "Hold F to rescue".
3. **Right-click starts the task:** right-click the sign while
   pointing at it. Chat confirms you started, log shows
   "task sign right-click seen #1". PRESS NOW appears mid-screen;
   F in the window scores. Leave/come back: progress stays.
4. **Grab = prompt:** as farmer, whenever "Left-click to grab"
   shows, left-click AND Q should both grab (still or walking
   dummy, 0-3 blocks). Log "grab attempt" lines show what the
   server saw if one fails — send them.
5. **Penning:** carry a chicken to the gate — it pens right
   inside, gate shuts behind it. Rescue: gate opens and stays
   open, walk through both ways.
6. **Block-breaking/placing origin (the pad bug):** morph +
   camera now land ~1 second AFTER the farm teleport (you may
   briefly be human at the farm spawn — that delay is the fix
   being tested), and the lobby return is similarly delayed
   after unmorphing. as chicken in
   a match, FAR from the animal pad, break and place blocks
   facing north, south, east, west in turn. Blocks should break/
   place where you point, every time. Then repeat NEAR the pad.
   If anything breaks offset near the pad, it should be cancelled
   and logged "block-break CANCELLED (too far)" with entity/ref
   positions — send those log lines; they show whether the server
   thinks you are standing on the pad. In the lobby, building is
   untouched.
7. **Regression:** F doors, carry height/pose/rotation, second
   match clean, right-click in lobby normal after match ends.

## Retest: DbD stations, aim prompts, gate, grab (2026-12-11 round)

Build/replace the jar, boot-check as above, then in order. Solo
setup: you as animal + `/haywiredummy add --role=animal --count=2`
+ `/haywiredummy add --role=farmer --count=1` (or farmer tests:
you as farmer + 3 dummy animals). `/haywireskip` past countdown
and scramble.

1. **Aim-only prompt (third person chicken):** walk near a task
   sign but do NOT point at it — no prompt. Point your crosshair
   at the sign — "Right-click to start: <station name> (0/3 hits)"
   appears below the crosshair. Look away — it disappears.
2. **Right-click start + PRESS NOW on screen:** right-click the
   sign. Chat confirms you started. Within ~3s "PRESS NOW!" shows
   mid-screen (damage meter stays at top, aim prompt stays) —
   press F in the window: good hit 1/3. Let one window pass
   unpressed: prompt hides, no penalty.
3. **Leave and resume:** walk away mid-progress — chat says
   progress stays. Come back, aim, prompt shows (1/3); right-click
   resumes. Finish it: +50, damage meter updates on screen.
4. **Farmer messes it up:** as farmer, get a station to 1-2 hits
   (animal test first, or accept the dummy-farmer limit), walk
   away, then as farmer aim at the sign — prompt offers
   right-click to mess it up. Right-click: -1 hit, animals are
   told, immediate second right-click is refused (10s cooldown).
   While an animal is working it, farmer right-click is refused.
5. **Two workers:** needs a second real player — both right-click
   the same sign, each gets their own PRESS NOW windows, hits are
   shared; a third animal is told the station is full.
6. **Gate stays open + walk through:** pen a dummy, rescue it
   (aim at gate, hold F 5s — prompt only while pointing at the
   gate). Gate stands open rotated; walk through it both ways;
   it does NOT auto-close. Pen another chicken: gate closes
   behind it, exact gate restored.
7. **Penned right inside + wander:** penned chicken is set down
   just inside the gate (~1 block), dummy wanders the pen, real
   penned player can walk around the pen but not out the shut gate.
8. **Farmer grab by looking:** as farmer, stand near a chicken
   but look away — left-click/Q refuses with "look directly at a
   chicken". Point at the chicken — prompt "Left-click to grab";
   left-click grabs. Right-click while carrying still drops;
   right-click a sign while not carrying messes it up.
9. **Block-breaking:** as chicken in a match, face the ground and
   try to break: near blocks break normally; far offset breaks
   are cancelled and logged "block-break CANCELLED (offset)".
   In the lobby (setup), building/breaking is untouched.
10. **Regression checks:** F on doors still silent/works; carry
    height/hold pose/rotation unchanged; second match starts
    clean (gate shut, stations reset).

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
  the dummy's body does move to the farm spawn when the match
  starts — the body is just a visible stand-in, the dummy still does
  nothing.)

What a dummy never does:
- Earns points, or affects a real player's points.
- Plays a task, rescues anyone, or escapes. (A dummy CAN be
  grabbed, carried and penned — that is how you test pens solo —
  and a carried dummy struggles a little on its own, so you can
  see a break-free live. But a dummy never rescues, never does a
  task, and never earns points for any of it.)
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
- Setting a pad saves it into `split config files (see docs/CONFIG.md)` straight away (and
  records which world the barn is in), so it survives a restart.
  You can also type the numbers into `split config files (see docs/CONFIG.md)` by hand — see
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
- Setting a spawn saves it into `split config files (see docs/CONFIG.md)` straight away (and
  records which world the farm is in), so it survives a restart.
  You can also type the numbers into `split config files (see docs/CONFIG.md)` by hand — see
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
- Setting the return point saves it into `split config files (see docs/CONFIG.md)` straight
  away (and records which world the lobby is in), so it survives
  a restart. You can also type the numbers into `split config files (see docs/CONFIG.md)` by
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
countdown for the final seconds was added 2026-12-26 — see the
retest script at the top of this file.)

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
  like 10 in `split config files (see docs/CONFIG.md)` and restart instead (see step 8 of the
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
    split config files (see docs/CONFIG.md)). The station cannot be redone afterwards.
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
1. **The F key (the real way).** Press **F** while standing at a
   station. The plugin declares a server input action
   ("Haywire Press", F by default) and listens for its press
   event — this replaced the old interact event, which is dead in
   Hytale 0.8.0 and never fired in the live test. The plugin logs
   the first 5 F presses it sees ("Haywire: input action
   'Haywire_Press' seen #1 from ..."), so check the log: if
   those lines never appear, the action is not firing on this
   server and only way 2 below works. You can also check in
   Settings → Controls: "Haywire Press" should be listed there,
   bound to F — if it is missing entirely, the plugin's asset
   pack did not load. Rebind it there if F does not suit you.
   Note: F is also Hytale's own Interact key (doors and so
   on). Haywire only answers an F press that could be a task
   or struggle press: in a match, standing at a task station
   (or carried/penned). Pressing F on a door — in the lobby,
   not in the match, or away from any station — is ignored
   silently and the door works normally. During the scramble,
   pressing F AT a station still gets one "tasks are locked"
   hint; pressing it anywhere else does not. (Before this fix,
   any F press outside PLAYING answered "tasks are locked
   right now" — Alayna's 2026-12-11 live test.)
2. **`/haywirepress` (the test harness, always works).** Type it
   in chat while standing at a station. It calls the exact same
   press as the F key. It is open to every player (not just
   operators) because every animal must be able to press — the
   game still refuses farmers, dummies, and locked tasks. This
   is a fallback, clearly labelled TEST in the command's
   description: when the F key is confirmed working live, this
   command can be deleted and nothing else changes.

**Task signs you can aim at (new):** each active task station
now shows an **under-construction sign** (Alayna's choice,
2026-12-11). Aim your crosshair at the sign and a vanilla-style
prompt shows under the crosshair — **"BREAK IT [F]"** — with
your real interact key in the brackets. **Pressing F on the
sign counts as one skill-check press**, exactly like pressing
F standing at the station, and exactly once (F is both the
vanilla Use key and the Haywire Press key, so Haywire drops
the duplicate). Signs are up from the scramble (find stations
while hiding; F then still gets the "tasks are locked" hint)
until the station is finished or the match ends. Inactive
stations (beyond the scaling table) get no temporary sign, and
the farmer sees the signs too. Honest limits: the bracket key
is your vanilla Interact binding, so if you rebind Interact
and Haywire Press to different keys the prompt names the
Interact one; a sign you placed yourself (below) stays in the
world after its station finishes, as decoration, while a
temporary sign block is removed; a temporary sign is only
placed into an empty spot — if a station spot already holds
another block, nothing is overwritten, the log says so, and
that station has no sign (it still works by standing there);
and this is live-unverified — the previous invisible-marker
prompt never appeared (nothing to aim at), and the sign
*model* version failed asset validation and shut the server
down (2026-12-11: model assets may not reference the sign's
`Blocks/` files), so stations now use the real sign block.
Check the sign itself is visible and the prompt shows. The
log should say "task signs going up at N active station(s)"
and, for the first few sign presses, "task sign Use seen #N".

**What is on screen now (new):**
- A **damage meter number at the top of the screen** ("Damage
  0/3", "Damage 2/3"), visible to both teams for the whole
  match, updated live whenever a station is completed.
- A **"PRESS NOW!" prompt in the middle of the screen** while a
  skill-check window is open at the station you are working on,
  with the station name and hits ("rusty barn latch — 1/3
  hits"). It hides when the window closes, whether you pressed
  or not, or when you walk away from the station.
- A **big centre-screen title** at match start ("You are a
  Chicken" / "You are the Farmer") and when the damage meter
  fills ("Damage meter FULL! — The gates are ready!").
- Chat still says all of the same things alongside the screen —
  if the on-screen elements ever fail, the chat is the fallback,
  and the game still works.

**What is NOT real yet (honest list):**
- The HUD itself crashed the client once (2026-12-10/11): the
  first damage update at the farmer's release booted the player
  with "Failed to apply CustomUI HUD commands". Fixed by copying
  the EntitysRealm reference plugin's pattern — every Label in
  the .ui files has an Anchor, and label Text is set with plain
  Strings, never Message.raw. If it ever disconnects that way
  again, say so with the exact message — the HUD is the suspect.
- There is **no fill bar** for the damage meter yet — only the
  number ("Damage 2/3"). A ProgressBar needs a PNG fill
  texture, and Haywire ships no PNG assets yet. The number
  carries the same information, so the bar is a later step.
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
/haywiretask sign                          — get a construction sign, then place it
/haywiretask add --name=rusty_barn_latch   — put a station where you stand (no spaces!)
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
  Names with spaces do NOT survive the parser (proven live
  2026-12-10) — use one word or underscores
  (--name=rusty_barn_latch), or leave the name off.
- Setting a station saves it into `split config files (see docs/CONFIG.md)` straight away
  (and records which world the farm is in), so it survives a
  restart. You can also type a name and numbers into `split config files (see docs/CONFIG.md)`
  by hand — see `TaskStation1Name` / `TaskStation1X/Y/Z` (up to 6)
  and `TaskStationRadius` in docs/CONFIG.md. An empty name ("")
  means "no station in this slot".
- **Placing signs yourself (new):** `/haywiretask sign` puts an
  under-construction sign in your hand. Place it where the
  station belongs — placing it registers that station (next
  free slot, automatic name), saves it, and says so in chat.
  Run the command again for each sign, up to 6. Placed signs
  are the station signs during matches (no second sign spawns
  there) and stay in the world between matches. Placing a sign
  while a match runs is refused. `/haywiretask clear` removes
  the station registrations but NOT placed sign blocks — break
  those by hand if you do not want them. Stations added with
  `/haywiretask add` instead get a temporary sign block during
  matches (placed at scramble, removed when the station
  finishes or the match ends; only into an empty spot). Note: a REGULAR vanilla construction sign does NOT register
  anything — only the Haywire sign from `/haywiretask sign` does.

## Pens, rescue and struggle

This is the farmer's half of the game: grab an animal, carry it
to the coop, pen it — and the animal's fight back. It also ends
matches: if **all** animals are penned at the same time, the
farmer wins on the spot.

**How it works (V1):**
- **Grab.** The farmer picks an animal up, one at a time. Two
  ways, and they do exactly the same thing:
  1. **Left-click near the animal.** The farmer's own entity
     carries Haywire grab/drop interactions for the match, so
     a left click grabs the nearest FREE animal within 3
     blocks — real or dummy, **no PvP needed**. (The old
     damage-event left-click needed farm-world PvP on and
     could never grab a dummy; the log line "Haywire:
     left-click grab interaction seen #1" proves clicks are
     reaching Haywire.)
  2. **Press Q near an animal** ("Haywire Pickup", Q by default,
     rebindable) — the same grab, kept as a fallback. If the
     farmer is already carrying someone, grabbing says so —
     one animal at a time.
- **Carry.** The carried animal rides **in the farmer's hands**
  as a passenger, using Hytale's own mount system — the client
  positions the chicken from the farmer every frame, so it is
  smooth (no teleport stepping) and visible in first person,
  0.45 blocks in front and 0.58 blocks above the farmer's
  feet — lowered twice and brought closer after live testing
  found the old 0.7 / 1.2 offset far too high and strange in
  first person, and 0.72 still a bit high. Both numbers are
  tunable in `farmer.json`
  (`CarryMountForwardDistance` / `CarryMountHeight`, see
  docs/CONFIG.md); restart after changing them. **Saved-config
  note:** the new 0.58 is only the *default* — if your
  `farmer.json` already has `"CarryMountHeight": 0.72` saved
  in it, that saved value wins when the plugin loads, and the
  chicken will stay at the old height. Edit that line in
  `farmer.json` to `0.58` yourself (or delete the
  `CarryMountHeight` line so the default applies), then
  restart. The same goes for any future default change. A carried real
  animal is also frozen (an effect) so they cannot run away;
  pressing the dismount key does not free them — struggle is
  the way out. **The farmer's arms play Haywire's own carry
  pose** (both arms out in front, hands meeting under the
  chicken) for the whole carry, in first person and third
  person: the `Haywire_Carry` animation set — pointing at
  the game's own Dual_Handed/Block hold clips — is played
  directly on the farmer — **no item is put in their
  inventory at all**, and no block is visible, just the
  chicken in their hands. (Earlier versions handed them an
  invisible item — it showed in the inventory — and then
  played the vanilla "Block" set directly, which showed no
  pose at all live; both were scrapped.) When the carry
  ends — drop, pen, break-free, match end, or shutdown —
  the pose stops and their arms return to normal; their
  inventory was never touched. The log should say "farmer
  hold pose playing ('Haywire_Carry' / 'Carry', no item in
  inventory)" once. If the arms still do not come up, or
  the chicken sits too high/low or too far/close, say so —
  the height and distance are the `farmer.json` numbers
  above and are easy to tune.
  **The chicken faces the way the farmer faces** and turns
  with them — no free spinning in their hands. (The mount
  system carries position only and has no rotation lock, so
  Haywire syncs the carried animal's rotation to the farmer's
  facing on its fast tick; position is never touched, so the
  ride stays smooth. It syncs to the farmer's BODY
  direction. A head/look-direction version was tried to
  remove a slight lag while turning and Alayna reported it
  much worse live ("doesnt even match the player rotation
  anymore", 2026-12-11), so this is a deliberate revert to
  the body-direction version she liked, slight lag and all.
  The lag's cause was then found: the 25 ms timer write was
  consumed before the world tick, so the chicken was always
  exactly one world tick (~33 ms) behind the farmer's body
  yaw. The sync now runs inside the tick, after player input
  and before the tracker sends updates, so chicken and farmer
  yaw go out in the same tick. The log should say "carry
  rotation: ECS in-phase sync registered" — if it instead says
  it fell back to the timer, the old slight lag is back.
  Compare: turn slowly, then fast, standing and walking,
  first and third person. The chicken should stay solid in
  your arms and track your body with no visible trailing;
  looking around (head only) must NOT swivel it.) That sync used to run 40 times a second
  instead of 20, and the hold pose is re-played every few
  seconds instead of every second (each re-play restarts the
  looping arm clip, which hitched the farmer's arms) — both
  changes are for the "a bit choppy" carry feel. Turn in a
  full circle while carrying, walk and turn, in first person
  and third person (V): the chicken should keep facing
  forward with you the whole way round, sitting lower in
  your hands than before, and turning should feel smoother,
  with no once-a-second arm hitch. If it still feels choppy,
  say when exactly: while turning, while walking straight,
  or a regular hitch every few seconds — each points at a
  different cause. Punching things
  should also no longer log "Haywire grab: damage event #N
  seen" lines — that leftover diagnostic has been removed.
  The farmer moves slower while carrying (0.75 by default,
  `CarrySpeedMultiplier` in `farmer.json`) — and slower still
  while the animal struggles (another 0.8 on top). The farmer's
  base speed is 1.15 (`Speed` in `farmer.json`), applied for
  the whole match.
  **Honest note:** the speeds are effect files, not live config
  reads — the numbers in `Haywire_Carry_Slow.json` (0.75),
  `Haywire_Farmer_Speed.json` (1.15) and
  `Haywire_Struggle_Slow.json` (0.8) must be kept in step with
  `farmer.json` BY HAND. See docs/CONFIG.md.
- **Drop.** **Right-click** (or press **G**, "Haywire Drop",
  rebindable — the same drop, kept as a fallback). The animal
  is free again, where they stand.
- **Pen.** The farmer walks a carried animal into the coop, and
  penning is **automatic on arrival** — no extra key. The penned
  animal ends up **inside the pen, behind the gate** (never
  inside the gate model), spread sideways if several are penned.
  The coop holds as many animals as you want (unlimited). The
  farmer banks **+100 points** per pen, immediately. A penned
  animal cannot do tasks — pressing F while penned says so in
  chat — and waits for a rescue. If a penned player walks or
  jumps out while the gate is shut, they are put back inside.
- **Struggle.** A carried animal gets a skill-check, on the same
  clock as the task stations: 3 seconds idle, then a 2-second
  **STRUGGLE!** window (chat + the same on-screen "PRESS NOW!"
  element, labelled "STRUGGLE!"). Press **F** in the window for
  a good hit. **4 good hits IN A ROW break the animal free** —
  and a press at the wrong moment resets progress to 0. Letting
  a window pass unpressed costs nothing. Struggling slows the
  farmer further (see Carry, above).
- **Rescue.** A teammate stands at the coop and **holds F for 5
  seconds** (`RescueHoldSeconds`) to free EVERY penned animal at
  once — **the gate block swings open** (for `PenGateOpenSeconds`,
  4 by default, then it shuts again), real players run out
  themselves, and dummy chickens **run out through the gate** on
  their own movement. Nobody teleports on rescue. A free animal
  standing at the pen while someone is penned sees **"HOLD TO
  RESCUE [F]"** on the HUD (within `PenGatePromptRadius`, 1.5
  blocks by default), and at a task sign **"BREAK IT [F]"** —
  in the scramble too, so stations can be found before the
  farmer is released. Animals get these proximity prompts
  because a morphed chicken
  in locked third person cannot reliably aim at the block hover
  prompt the farmer sees. The holders see "rescuing... 2/5
  seconds" in chat while they hold. Letting go resets the hold
  to 0. Only FREE animals can rescue: the farmer holding F at the
  coop does nothing, and neither does a carried or penned animal.
  F does double duty in V1 — a tap is a task/struggle press,
  holding it at the coop is a rescue — and the two never clash,
  because the rescue only counts while a free animal holds F
  inside the coop's circle with someone penned.
- **All penned = farmer wins.** The moment the last free animal
  is penned, the match ends on the spot ("all animals penned —
  farmer wins") and the lobby reopens.

**Setting up the coop (operator only):**

The coop is set up before any match, standing on the farm:

```
/haywirepen gate     — get the hardwood pen gate, then place it
/haywirepen set      — put the coop where you stand
/haywirepen where    — show where the coop is now, and whether it is set
/haywirepen flip     — swap which side of the gate is the coop interior
/haywirepen testpen  — pen one free dummy animal (TEST ONLY, during a match)
```

- This is setup only, like the pad and spawn commands — it never
  runs during a match (except `testpen`, which is a test action).
  Until the coop is set, the farmer can grab animals but cannot
  pen them: they stay carried, and the log + chat say the coop is
  not set yet. Nobody is ever penned at the 0, 0, 0 placeholder.
- The coop's pen-arrival circle is 2 blocks by default
  (`PenRadius` in split config files (see docs/CONFIG.md)). The gate rescue prompt/hold
  radius is a little lower: 1.5 blocks (`PenGatePromptRadius`).
- **Retest (2026-12-11 fix):** as a free animal, stand at a
  task sign in the scramble and again in PLAYING — "BREAK IT
  [F]" must show both times (PRESS NOW! replaces it while its
  window is open). Pen a dummy with `/haywirepen testpen` and
  by carrying one in as farmer: both times the chicken must
  sit clearly behind the gate inside the pen, not in the gate
  block; the log says "placed behind the pen gate at (...)".
  Rescue: the gate must visibly open (swing, or rotate open
  along the fence if the gate copy has no door states — the
  log says which), the dummy flees out, and the gate closes
  again after about 4 seconds. In the lobby, break blocks
  near the animal pad: exactly the aimed block should break;
  the log's first 20 "block-break diagnostic" lines near the
  pad show target/player/item if anything else breaks.
- **Placing the gate yourself (new):** `/haywirepen gate` puts a
  hardwood gate in your hand (looks exactly like the vanilla
  one). Place it where the coop gate belongs — placing it sets
  the coop position to the gate block and saves it, and chat
  confirms. Place it **from outside the coop**: the interior is
  taken as the side behind the gate from where you stood, so
  penned animals sit in the pen and the gate opens on rescue. If
  they end up on the wrong side, run `/haywirepen flip`. Aiming
  at the gate shows **"HOLD TO RESCUE [F]"**; rescue is still
  holding F at the gate for 5 seconds (tapping F does nothing
  and does not swing the gate — only a finished rescue opens
  it). `/haywirepen set` still works and overrides the gate
  position if you use it after (penned animals then go to that
  spot itself and no gate opens). Placing a gate while a match
  runs is refused. **Gate placed before this build? Re-place it
  once** so its facing/interior side are captured.
  Note: a REGULAR vanilla hardwood gate does NOT set the coop
  and sends no message — only the Haywire pen gate from
  `/haywirepen gate` does.
- **`testpen` exists because a solo tester cannot otherwise get a
  dummy penned:** a dummy farmer never grabs, so no dummy is ever
  carried into the coop, so there is never anyone to rescue — and
  the rescue hold can never be tested. `testpen` pens one FREE
  dummy animal directly, with no farmer involved, so you-as-animal
  can then rescue it by holding F at the coop. It refuses unless
  the coop is set and a match is PLAYING, it never pens a real
  player, and `/haywirepen testpen --dummy=<id>` pens that dummy
  instead (see `/haywiredummy list` for the ids). If it pens the
  LAST free animal, the farmer wins on the spot — so test it with
  at least two dummy animals if you want to rescue instead of
  ending the match. A real match never pens anyone this way.

**What is NOT real yet (honest list):**
- Mouse clicks are new and unverified live: if left/right
  click do nothing, check the log for "left-click grab
  interaction seen" — and Q/G always work as fallbacks.
- There is **no per-animal pen yet** — V1 has just the one coop.
  Each animal type gets its own pen in a later piece.
- The struggle slow (0.8) has **no config entry yet** — it is a
  judgement call, not a plan-locked number. See docs/CONFIG.md.

## Dummy bodies — the Training Dummy problem

By default, dummy animals now have a **Chicken body** and dummy
farmers have a **Cactee body**: `DummyAnimalModelAsset` in
`split config files (see docs/CONFIG.md)` defaults to `"Chicken"`, `DummyFarmerModelAsset` to
`"Cactee"`. (The old single `DummyModelAsset` key is kept in the
code only so old split config files (see docs/CONFIG.md) files still load — it is no longer
read.) That is deliberate, because of something found while
building this piece:

**The Training Dummy is a decoration block, not a mob.** In Hytale
it is the item `Tinkering_Target_Dummy`, crafted at the Workbench —
you place it like furniture. There is no "TrainingDummy" entry in
Hytale's model list, so there is no model id we can spawn that *is*
a Training Dummy. Inventing one would just fail silently.

"Cactee" was chosen for the farmer dummy instead (2026-12-10, at Alayna's request): it is
a real model asset id, listed in the Hytale models catalog and in
the hytalemodding.dev Entities / AssetMap list. Dummy animals use
"Chicken" instead (2026-12-10, with the pens piece, at Alayna's
request — the dummies had not been transforming, and dummy animals
should look like the animals they stand in for. The Chicken model
id is proven live: real animal players morph into it every match.)
Set a per-role key to `""` (empty) in `split config files (see docs/CONFIG.md)` to go back to
invisible, queue-only dummies for that role, or to another real
model asset id to change the body. A farmer dummy must never look
like a chicken.
Then a dummy gets a visible body:

- It appears at its pad when you add it.
- It moves to the farm spawn when the match starts — using the
  server's own Teleport system, the same one real players use.
  (The first version just changed the body's stored position, and
  the bodies stayed visibly on their pads — the server only tells
  clients about a move when a Teleport is added. That was fixed
  in the 2026-12-10 bug-fix push; the live server is still the
  final check that the bodies visibly move.)
- **Dummy chickens are real NPCs (new):** a dummy animal is
  spawned as an actual chicken mob (Haywire's own NPC role),
  so it walks, turns to face where it is going, and animates
  its legs like a regular mob — no more teleport gliding or
  sliding around facing one way. It stands still on the pad,
  wanders in a circle around the farm animal spawn during a
  match, and stands still while carried or penned. That is
  ALL the behaviour there is: no task-doing, no escaping, no
  rescuing, no points. A dummy farmer never wanders. If the
  log says the NPC did not spawn (check for [NPC] FAIL lines
  at startup), the dummy falls back to a prop body that steps
  smoothly and faces its walk direction, but glides without
  leg animation. Honest note: an NPC left standing when the
  server stops mid-match may persist in the world save —
  remove a leftover chicken in game if one appears.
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
   Either one is fine; note which one you see. There is a second
   log line for the fast tick — "Haywire fast tick started — ..." —
   which drives the smooth carry and the dummy walking; note which
   timer that one runs on too.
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
   one place — and run `/haywiretask sign`, place the sign, then
   repeat until you have 6 (or stand at each spot and run
   `/haywiretask add`, which gets an automatic name). Check
   with `/haywiretask list` — it should show 6 defined stations.
   With 3–4 animals only the first 4 are live in a match; the
   other 2 are spares for bigger lobbies.
   Set the coop too (do this before any match, or the farmer can
   grab but never pen): run `/haywirepen gate` and place the
   gate where the coop gate belongs (or stand there and run
   `/haywirepen set`). Check with `/haywirepen
   where` — it should say SET. If it is not set, a grabbed
   animal stays carried, and the log + chat say so.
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
   to something small like 10 in `split config files (see docs/CONFIG.md)` — see docs/CONFIG.md —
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
   the log says why. **Morph — new:** if you were picked as an
   animal, you should now BE a chicken for the whole round — the
   log should say "<your name> is now a chicken." (If it instead
   says "<your name> was already wearing the morph effect —
   re-applying it." and then "is now a chicken.", that is the
   stale-effect fix working — you had the effect left over from an
   earlier match, and it was stripped and put on again properly.)**Camera — new:**
   your view should switch to third person on its own, so you can
   SEE yourself as a chicken — no need to press V. While the match
   runs, pressing V should do nothing: the camera is locked for
   the round. If you were picked as the farmer, you should stay
   human, and the log should not say you were morphed — and your
   view should stay first person, untouched. The dummy animals are
   chickens now and the dummy farmer stays a Cactee — dummies are
   never morphed. If the animals stay human, check the
   log for "the morph effect 'Haywire_Chicken' is missing" (that
   means the effect file did not load — say so). Also note what the
   game feels like as a chicken: how the third-person view feels
   (is the camera too close, or clipping through walls?),
   whether you can still jump and walk through gaps normally,
   and whether anything feels stuck — the chicken model brings
   its own small hitbox and low eye height with it, so say if
   that feels wrong. To try a different animal model, change
   `"ModelChange": "Chicken"` in
   `src/main/resources/Server/Entity/Effects/Haywire/Haywire_Chicken.json`
   to another model id (for example `"Pig"`), rebuild, and test again.
10. Test a task (you need to be an animal for this — if you were
    picked as the farmer, let the timer run out and try again, or
    queue as an animal next time). During PLAYING, walk to a task
    station: you should get a chat message ("you found a task
    station — ..."). Stand there and wait: after about 3 seconds
    you should get a **"PRESS NOW!"** prompt — on screen in the
    middle, and in chat too. Press **F** while the prompt is up
    — or type `/haywirepress` — and you should get "good hit!
    ... 1/3 hits". Wait for the next prompt and press again,
    twice more: the third good hit should finish the station
    ("... is finished! +50 points. Damage meter: 1/3.") and the
    whole match (both teams) should see "task complete" in chat
    and the damage number at the top of the screen should change
    to "Damage 1/3". Press once WITHOUT waiting for the prompt:
    that should be a miss ("miss! You lost a little progress...")
    and the farmer should get a "you hear a loud clatter..."
    message. **Check the log for the F-key diagnostic:** the
    first 5 F presses are logged ("Haywire: input action
    'Haywire_Press' seen #1 from ..."). If those lines never
    appear, the F-key action is not firing on this server — say
    so, and keep using `/haywirepress` (that is what it is for).
    Also check Settings → Controls: "Haywire Press" should be
    listed there, bound to F. **Check the screen too:** the
    damage number should be at the top from match start
    ("Damage 0/3"), and the "PRESS NOW!" prompt should appear
    and disappear with the windows. If the screen stays empty
    but chat works, say so — the HUD part needs a closer look.
11. Test the pens (you need to be the farmer for this — if you
    were picked as an animal, let the timer run out and queue as
    farmer next time, or use `/haywireskip` to end the match and
    try again). During PLAYING, walk up to a wandering dummy
    chicken — the dummy animals roam around the farm animal spawn
    now, so you have to chase one — and **left-click** near it.
    The log should show "Haywire: left-click grab interaction
    seen #1" and chat should say "you grabbed ...". No PvP
    needed. If clicks do nothing, use **Q** instead (stand
    within 3 blocks and press Q — the same grab) and say so.
    Either way the chicken should ride in your hands as you
    walk, and you should feel slower (the carry slow). **Check the new carry look, too:** while you
    carry, your arms should be out in front in the carry
    pose with NO visible block — just the chicken riding low
    in your hands in front of you (0.45 blocks out, 0.58 up —
    if it still sits at the old height, your saved
    `farmer.json` still has 0.72 in it; see the saved-config
    note under Pens, rescue and struggle above),
    visible in first person without filling the view, and
    arms-forward in third person too. Walk, turn, and run:
    the chicken should ride smoothly with you, turning when
    you turn. If the arms do not come up, or the chicken is
    still too high, too far, or behind you, say so. **Check your inventory while
    carrying: there should be NO Haywire item in it** — the
    pose is played as an animation, not given as an item.
    **Check the log while carrying: it should NOT repeat
    "dismounted itself"** — that line may appear at most once
    per carry, and the chicken should follow you the whole
    time. When you pen the chicken (or right-click / press
    G), your arms should be back to normal and your inventory
    exactly as it was. Dropping a dummy should set it down
    at your feet, not snap it back to where you grabbed it. **Check the mouse clicks:**
    left-click near a dummy chicken should grab it, and
    right-click while carrying should set it down (Q/G are
    fallbacks). **Check the dummy walking, too:** before you
    grab one, watch a free dummy chicken for a few seconds —
    it should walk like a regular mob, legs animating, turning
    to face where it is going, pausing between walks. Carry it to the coop: walking into the coop's
    circle should pen it automatically ("... was penned! 1/3
    animals penned.") and you should bank +100 points, and the
    dummy chicken's body should be standing in the coop. Right-click (or press
    **G**) while carrying instead: that sets the animal down where
    it stands, free again. If the coop was never set, the animal
    stays carried and chat says the coop is not set yet — set it
    with `/haywirepen set` (step 6) and try again. Watch for the
    dummy struggling on its own: a carried dummy chicken has a
    small chance each second to land a struggle hit, so after a
    few seconds it may break free by itself ("... broke free!") —
    that is the dummy struggle simulation working, not a bug.
12. Test the rescue (you need to be an animal for this — the
    dummy farmer never grabs, so use `/haywirepen testpen` to get
    a dummy penned). During PLAYING, run `/haywirepen testpen`:
    it should pen one free dummy animal ("dummy ... was penned
    (TEST)"). Now walk to the coop and **hold F for 5 seconds**:
    you should see "rescuing... 1/5 seconds", "2/5 seconds", and
    so on in chat, and then "the pen is open — ... is free!" and
    the dummy chicken's body should go back to the farm animal
    spawn. Let go of F halfway: the count should reset, and you
    have to start the 5 seconds over. (If `testpen` refuses with
    "the coop is not set yet", set it first — step 6. If it
    refuses with "no free dummy animal", add more dummy animals
    — and remember, if it pens the LAST free animal, the farmer
    wins on the spot and the match ends.)
13. When the timer ends — or when you skip it with `/haywireskip`
    in PLAYING — the log should say the match ended, and
    `/haywiredummy list` should show an empty queue — the dummies are
    gone, and the lobby is clean for a real game. Any dummy bodies
    should be gone too. **You should be human again** — the log
    should say "<your name> is human again", and your character
    model should be back to normal in the lobby. If you are still
    a chicken after the match ends, say so: that is a bug, the
    morph should always come off at match end. **Your view should
    be back to normal too** — first person again, and V should work
    normally. If you are still locked in third person after the
    match ends, say so: that is a bug, the camera should always
    unlock at match end. **You should be teleported back to the lobby
    return point** (if you set it in step 5) and see "the match is
    over — welcome back to the lobby!" in chat. **The lobby reopens
    on its own when a match ends** — the pads should work again for
    the next match, with no server restart, and you should NOT be
    re-queued just by landing back in the lobby (unless your return
    point is on a pad — move it if that happens). (That was a real
    bug found in the live test on 2026-12-10: the lobby used to stay
    closed after a match, so the pads never worked again.)
13. Console colour: Haywire's log lines should now be cyan in the
    console (the log file stays plain text). If they are not, note
    it — the colour depends on the console supporting ANSI codes.

## What is still simulation-only

Dummies have visible bodies by default — chickens for dummy
animals, a Cactee for the dummy farmer (see "Dummy bodies"
above). Set a per-role key (`DummyAnimalModelAsset` /
`DummyFarmerModelAsset`) to `""` (empty) to go back to queue-only,
invisible dummies for that role — then they test the lobby, the
countdown, the roles and the timers, not the visuals. Marker-based
pad setup (placing a physical item to set a pad) is also still to
come — for now pads are set with `/haywirepad`, which is a setup
command, not a gameplay command.

The role card is a chat message ("you are a Chicken!") AND a big
on-screen title at match start — the logo splash is still a later
piece.

The damage meter and the skill-check timing are shown in chat AND
on screen now (see "Task stations and the damage meter" above):
the meter number at the top and the "PRESS NOW!" prompt in the
middle. There is still no fill bar for the meter and no verified
glow for stations — the chat prompt, the on-screen meter number
and the "you found a task station" message are the V1 stand-ins.
`/haywirepress` is a test harness for the skill-check press, not
the final gameplay input: the final input is the F key, once it
is confirmed working live.

**Carry wiggle check:** while carried, the chicken should flap
(FlyIdle animation — Alayna asked to try it first to
compare with the FleePAssive flap; the log line "carried
animal wiggle playing (...)" says which one was chosen).
The log prints the carried animal's
animation set names once ("carried animal animation sets: ...")
and which wiggle is playing. If it rides still, send that log
line — there is no entity-tool grab animation server-side, so
the exact set name comes from that list.
