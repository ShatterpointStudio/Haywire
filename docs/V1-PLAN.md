# Haywire — V1 Plan (short summary)

The full finalised V1 plan is in this repo at [Barn-Escape-V1-Plan.md](Barn-Escape-V1-Plan.md). It is the source of truth for every number in this project. This file is only a short summary, so you can check the scope without reading the whole plan.

## What Haywire is

An asymmetrical, Dead by Daylight-style Hytale minigame (Barn Escape), for Hytale 0.8.2. Animals cause chaos and damage as a tiny wrecking crew to escape a farm; one farmer grabs them one at a time and walks them back to their pens. No one is ever out forever — penned animals can be rescued.

## V1 scope — in

- Chicken only (one animal), one farmer, one task type (timed skill-check, 3 good hits).
- Damage meter, visible to both teams. Each finished task adds 1. When full, the 2 exit gates are ready: hold F 5s opens one permanently for everyone (simple version 2026-12-15; dramatic group-play rework later), walk through and a couple blocks past to escape. Escaped spectate freecam for now.
- Scaling: 3–4 animals → 4 stations, need 3. 5–6 → 5 stations, need 4. 7–8 → 6 stations, need 5.
- Lobby barn with Animal / Farmer pads, 60-second countdown (cancel below minimum, jump to 10 seconds when full).
- 15-second scramble (farmer behind a fence, tasks locked), then a 10-minute timer.
- Farmer: left-click to pick up, right-click to set down. Struggle: 4 skill-checks in a row to break free, a fail resets to 0, struggling slows the farmer.
- Pens: one pen per animal type (V1: a chicken coop, unlimited capacity). Rescue: hold interact for 5 seconds.
- Win: over half escape. Game ends only when no free-roaming animals are left, or the timer ends. Escaped animals spectate (left/right-click to cycle).
- Gate blocked if over half are penned (V1: a message pop-up). A lone free animal cannot escape while teammates are penned and under half have escaped — they must rescue first.
- Points banked as you earn them (+50 per task, +100 per escape, +100 per pen — drafts), end-screen recap, small consolation for penned animals. No shop in V1.
- Physical map markers (animal spawn, farmer spawn, pen, task station, exit gate), saved to the map file, hidden during a match, back in setup mode. Setup is operator-only, via a command. Commands are OK in setup, never in the gameplay loop.
- Each match in its own instance/copy of the farm world, so multiple games can run at once and the map resets after every session.
- Config files: `config.yml`, `animals/chicken.yml`, `farmer.yml` — one option per line, comment above each one explaining it and listing its default.

## V1 scope — out (parked for later)

Other animals and abilities, other task types, cosmetics shop, animations, lobby waiting minigames, private rooms / VIP, destructible map, farmer repair (20 seconds), farmer kits (v2/v3), disconnect/rejoin (v2/v3), final-version final-gate mechanic, gate-burst animation, farmer voice line, NPC gate blocker.

## Parked entirely — do not expand until Barn Escape is semi-final

Second minigame: Duck Hunt — one player hunts ducks, the other players play as ducks, sharks-and-minnows vibe.
