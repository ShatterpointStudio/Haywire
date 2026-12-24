# Haywire — Barn Escape V1 Plan (Finalised)

**Project name:** Haywire
**Status:** Planning finalised 2026-12-09 — no code, no building yet. This is the final V1 plan from the Hytale planning chat. Next step is GitHub setup, then development.
**Hytale version:** 0.8.3 (pinned; 0.7.7 → 0.8.0 2026-12-10 → 0.8.1 2026-12-11 → 0.8.2 2026-12-14 → 0.8.3 2026-12-23)
**Project order:** Hytale first for now. Minecraft is parked. If Hytale takes longer than expected, you may park Hytale and go back to Minecraft first. This side chat is for Hytale; Minecraft will be a new side chat.
**GitHub:** Not made yet. Repo name will probably be just `haywire`. You will make it after planning is complete and share the info then.
**Test server:** Run locally, hosted by you, including port forwarding.

---

## 1. The game in one paragraph

Haywire — Barn Escape is an asymmetrical, Dead by Daylight-style minigame. 3–8 animals try to escape a farm by causing chaos and damage as a tiny wrecking crew, while 1 farmer grabs animals one at a time and walks them back to their pens. Animals win if over half of them escape. The farmer wins if the timer runs out with under half escaped, or if all animals are penned at the same time. No one is ever out forever — penned animals can be rescued.

## 2. Players and roles

- Minimum to start: 1 farmer + 3 animals = 4 total
- Maximum: 1 farmer + 8 animals = 9 total
- Scaled down from 10 animals — 10 would make escape too easy.
- Flexible player counts — confirmed. Fixed player count was considered as a simpler alternative, but the trade-offs were not worth it.

### V1 animal
- **Chicken only.** Chosen because it needs the least custom content and can be done quickly.
- Final version: players can pick a preferred animal in the lobby; if they don't pick, or their pick is taken, one is assigned at random.
- Multiple players may pick the same animal — fine for now, may change after playtesting.
- Future animals (not V1, abilities parked for later): Pig, Cow, Sheep, Goat.
  - Chicken: fast, small, can slip through fence gaps, short flutter jump
  - Pig: charge dash that can knock the farmer back a step
  - Cow: slow, but heavy — farmer walks even slower carrying it
  - Sheep: can hide in hay, harder to spot
  - Goat: can jump onto hay bales / fences others can't

### Farmer V1
- No special ability. Just a normal player who moves slightly faster than a chicken, and slower while carrying one.
- Farmer speed numbers are drafts for now, revisit after playtesting. Drafts: chicken speed 1.0, farmer speed 1.15, carry speed multiplier 0.75.
- Farmer kits / abilities are a v2/v3 brainstorm for later, to add more gameplay variation.
- Farmer controls: left-click on an animal to pick them up, right-click to set them down.

## 3. The core loop — chaos and damage

The animals are a tiny wrecking crew. They escape by causing enough damage to the farm.

- Each task station is a different damage job, spread out across the farm — not all centred on the same door or space. Examples: peck the rusty barn latch, chew through the hay rope, pry the loose floorboard, crank the feed winch, topple the feed cart, peck the coop padlock, scratch under the fence.
- Completing a task adds 1 point to an on-screen GUI damage meter. The meter is visible to both teams.
- When the damage meter is full, both exit gates become ready.
- This same timed-press mechanic will be kept as one of the final version's escape tasks. Future post-V1 variations could include silly tasks like exploding a tractor or lighting something on fire.

### The V1 task — timed button press
- One task type only in V1. Stand at a task station, hold interact, and press at the right moment on a timing bar.
- A good hit = progress. A miss = lose a little progress and make noise that alerts the farmer.
- 3 good hits completes one task. Confirmed for now, may revisit if it feels bad in game.
- Task stations glow when animals approach, so they know it is a task. The glow does NOT start until after the farmer is on the hunt (after the scramble).
- Tasks are locked during the scramble.
- Completed task stations cannot be redone — except if the farmer fixes / repairs one (post-V1 repair, see below), then animals can break it again.

### Scaling — stations and tasks needed
Confirmed:
- 3–4 animals: 4 task stations on the map, need 3 completed
- 5–6 animals: 5 task stations, need 4 completed
- 7–8 animals: 6 task stations, need 5 completed
- Always one spare station, so the farmer can't just camp every station.
- Both the number of stations and the number of tasks needed scale with player count, so big games don't get too easy.

## 4. Farmer — grab, carry, struggle, pen

- Farmer patrols, grabs animals one at a time, and has to physically walk them back to a pen.
- Left-click to pick up, right-click to set down.
- Carried animals can struggle with a skill-check. Struggle is extremely punishing: it requires 4 successful skill-checks in a row to break free, and a failed check resets progress back to 0.
- Struggling also slows the farmer down, on top of the normal carry slowdown.
- Farmer repair is post-V1, not V1: repairing a damaged task should take a particularly long time, about 20 seconds. If the farmer repairs one, animals can break it again.

### Pens — no one is out forever
- Penned animals are NOT out for the round.
- Each animal type has its own pen, so the farmer cannot camp one pen area. For example, a chicken coop for chickens, a pig pen for pigs.
- V1 is just a coop, built with the framework for per-type pens later.
- The coop holds as many animals as you want (unlimited capacity).
- V1 rescue: a teammate walks up to the pen and holds interact for 5 seconds, and the pen opens.
- Final version: upgrade the rescue to a small task of its own, e.g. picking the pen lock with the same timed-press mechanic.

## 5. Lobby, intro, and match flow

### Lobby
- A physical barn you walk into to access the minigame. No commands to queue.
- Two standing zones / pads: Animal pad and Farmer pad. Standing on a pad = "I want that role."
- If more than one person wants farmer, pick one at random from the farmer pad; the others become animals. If nobody wants farmer, pick one at random, so a game can always start.
- Waiting minigames in the lobby: not a top priority, but a fun way to keep players engaged while waiting. Parked just after V1.
- Countdown (Roblox-style): once minimum players are queued, a 60-second countdown starts and more players can still join. Confirmed: if the lobby drops back below minimum, the countdown cancels; if the lobby fills to max, the countdown jumps down to 10 seconds.
- Physical in-game inputs as often as possible — levers, standing in specific zones, etc. Commands are OK during setup, but NOT during the gameplay loop.

### Match flow
1. Lobby fills → 60-second countdown
2. Teleport to the farm → logo splash + role card ("You are a Chicken" / "You are the Farmer"). Logo for now is a PNG of the name "Haywire".
3. 15-second scramble. Confirmed, adjustable later in config.
   - Animals scramble and hide. Tasks are locked.
   - Farmer is locked behind a fence and spawns in afterwards. He cannot chase yet.
   - Final version: the barn gate bursts open with animated block states, with a countdown before the farmer can chase. Possibly with a voice line for the farmer, e.g. "GET BACK HERE!"
4. Farmer is released, tasks unlock, task glow starts, damage meter appears.
5. Timer starts — 10 minutes, locked for V1 and probably final too. The 10 minutes starts after the scramble, so the scramble does not eat into it.
6. Animals do tasks to fill the damage meter, farmer grabs and pens them, teammates rescue them.
7. Game ends only when there are no free-roaming animals left, or the timer ends — see §6.

### Instances and map resets
- Lobby is one shared hub instance.
- Every match runs in its own separate instance / copy of the farm world, so multiple games can run at once. When a game ends, everyone goes back to the lobby and the instance is thrown away, so the map resets automatically after every session.
- Private rooms are just private instances of the same thing.

## 6. Winning, losing, and endgame

- Animals win if over half escape. Confirmed — easier for uneven numbers. For example, with 8 animals, 5 must escape; with 7 animals, 4 must escape.
- Bonus points for more teammates escaping beyond that half.
- Farmer wins if the timer runs out with under half escaped, or if all animals are penned at the same time — farmer wins on the spot in that case.
- The only condition that ends the game is no free-roaming animals left. The game keeps going after the win threshold is reached, so the remaining free animals can still try to escape for bonus points. It ends when there are no free animals left, or the timer ends.
- Escaped animals spectate the remaining players. Left-click cycles to the next remaining animal, right-click cycles back.
- If over half are penned, the exit gate is blocked.
  - V1: just a message pop-up.
  - Final version: an NPC animal blocks the door and says "your friends are still in there! Go help them!"
- If only one free-roaming animal is left while others are still in the pens and under half have escaped, that animal cannot escape — they must rescue first.

### Exit gates — one final task
- 2 exit gates, so animals can split up and the farmer can't just camp one door.
- When the damage meter is full, the gates are ready, but they do not just swing open. An animal has to go to a gate and do one final task to get out.
- V1: one last skill-check at the gate. 1 skill-check, not 3 hits. If the farmer grabs them mid-check, they lose that progress. That gives the farmer counterplay and makes the escape feel like a climax.
- Final version: a different, unique mechanic for the final gate — to brainstorm later, not V1.

## 7. Points — a reason to play even if you lose

- V1: track points on the scoreboard and save them. No shop yet.
- Points are bank-as-you-go: points are earned immediately when you do something, not only at the end. So a penned animal keeps the points they earned for tasks and rescues, they just miss the escape bonus.
- End screen: a recap of all the points you got.
- Small consolation for penned animals at the end, so losing sucks less and nobody ends on zero if they actually played.
- Draft point values for now, revisit later: +50 per task, +100 per escape, +100 per animal penned, plus a bonus for every teammate who escapes beyond the half needed to win.
- Later: points unlock cosmetics. Farmer gets points per animal penned; animals get points per task completed and per escape.

## 8. Physical setup — markers, not commands

- Spawn, pen, exit, task and other locations are assigned by placing a physical item in the world in setup mode. That way map design can be done in game without commands.
- The plugin saves that spot to the map file, the marker hides during the match, and it returns in setup mode so it can be moved / reused — it is NOT just removed when a player spawns there.
- Marker types for now: animal spawn, farmer spawn, pen, task station, exit gate.
- Each type is a different-looking item so you can tell them apart in the world.
- Setup mode is operator-only, entered via a command. Commands are OK during setup, but NOT during the gameplay loop.

### Map
- V1 map: a super basic flat test map built with in-game markers, just for testing the loop.
- You will make a custom map eventually, after V1.

### Morph
- NOT a morph potion. The chicken model is assigned to the player for the whole round and switched back when they return to the lobby.
- You already tested this in Creative Tools and confirmed you can become any animal in the game — that de-risks it a lot. The exact plugin method still needs digging into once development starts.

### Config file — you can tweak without touching code
- One main config file, plus separate config files for every different animal and for the farmer, not one big file.
- Each option is on its own line, with a comment above it explaining what it does and listing the default value.
- Example structure (values are the locked / draft numbers above):

```yaml
# config.yml

# How long a match lasts, in minutes.
# Default: 10
timer_minutes: 10

# How many animals are needed to start a game.
# Default: 3
min_animals: 3

# How many animals can be in a game at most.
# Default: 8
max_animals: 8

# How long the scramble lasts, in seconds, before the farmer is released.
# Default: 15
scramble_seconds: 15

# How long a teammate must hold interact on a pen to rescue a penned animal, in seconds.
# Default: 5
rescue_hold_seconds: 5
```

```yaml
# animals/chicken.yml

# How fast the chicken moves, compared to normal walking speed.
# Default: 1.0
speed: 1.0
```

```yaml
# farmer.yml

# How fast the farmer moves, compared to normal walking speed.
# Default: 1.15
speed: 1.15

# How much slower the farmer moves while carrying an animal.
# Default: 0.75
carry_speed_multiplier: 0.75
```

Change a number, restart the server, and the game plays differently. No code changes needed.

## 9. In for V1 / out for V1

**In for V1:**
- 1 farm map built with physical markers (flat test map)
- 1 animal type (Chicken), 1 farmer, 1 task type (timed skill-check), damage meter
- Lobby barn with Animal / Farmer pads, 60-second countdown, intro logo, 15-second scramble, 10-minute timer, win / lose screens, points tally and end-screen recap
- Farmer grab (left-click), carry, drop (right-click), struggle, pen, and rescue (5-second hold)
- 2 exit gates: hold F 5s opens one permanently, walk through + past to escape (simple version 2026-12-15, supersedes 1 final skill-check; group-play rework + door asset replacement later)
- Spectate for escaped animals

**Out for V1, for later:**
- Other animals and abilities, other task types, cosmetics shop, animations, lobby waiting minigames, private rooms, VIP door
- Destructible map elements (post-V1) — e.g. a breakable wall, resetting each session
- Farmer repair (20 seconds, post-V1)
- Farmer kits / abilities (v2/v3)
- Disconnect / rejoin mid-game (v2/v3, if not too hard to program)
- Final-version final-gate mechanic, gate-burst animation, farmer voice line, NPC gate blocker

## 10. Private rooms = VIP, no advantage

- Private rooms and VIP are the same thing: private lobbies for friends, plus cosmetics. No gameplay advantage.
- Cosmetics should mostly be unlockable by grinding points, not only by paying.
- Real-money purchases come much later, after a proper research phase into how Hytale handles them. One idea to revisit then: grinding points to unlock a week of VIP.
- Before building any VIP door, check Hytale's server monetisation rules.

## 11. Later list (parked, not V1)

- Animal abilities (see §2), farmer kits (v2/v3)
- Destructible map elements, farmer repair (20 seconds)
- More task types, including silly post-V1 variations like exploding a tractor or lighting something on fire
- Cosmetics shop, animations, lobby waiting minigames, private rooms, VIP door, grind-to-VIP-week
- Disconnect / rejoin (v2/v3)
- Second minigame — **parked, do NOT expand or work on until Barn Escape is semi-final:** Duck Hunt — one player hunts ducks, the other players play as ducks, sharks-and-minnows vibe. Logged here only so Glorp can remind you about it when Barn Escape is done.

## 12. Beginner-friendly development — how this will be built

As you asked:
- Detailed walkthroughs on what programs to download and how to view the code you have written
- Comments in all of the code, explaining what it does, so both you and Glorp can understand and change it later
- Small, clear commits and a simple folder layout, so it is easy for Glorp to update and easy for you to follow along and get hands-on with the code yourself
- Config files as described in §8, so you can tweak numbers without touching code

## 13. Next step

Planning is finalised. Next: you make the GitHub repo `haywire` and share the info, then development can start.

---
*Finalised 2026-12-09 from the Hytale planning side chat. Locked = you said it. Draft numbers = suggested in the chat, confirmed for now, revisit after playtesting.*
