# Elytra Pilot (Minecraft Fabric 26.2)

Turn your Elytra into a full **glass-cockpit avionics suite** with 8+ live data boards, terrain profile radar, GPWS alerts, smooth cockpit banking, waypoint navigation, flight logging, and pilot assists — **100% client-side** (works in singleplayer and multiplayer servers!).

## Features & Data Boards

1. **Heading / Compass Tape** — Scrolling degree tape with cardinal labels, boxed heading readout, and active waypoint bearing bug.
2. **Primary Flight Display (Artificial Horizon & Pitch Ladder)** — Bank-tilted horizon line, solid climb / dashed dive pitch rungs, optimal glide cue, **Flight Path Vector (FPV)** reticle showing your real velocity direction, and **Flight Director** crosshair toward your waypoint.
3. **Airspeed Tape** — Scrolling vertical speed tape (`m/s`, `km/h`, or `kt`) with color-coded stall, cruise, and overspeed bands plus `MACH`, Ground Speed (`GS`), and Angle of Attack (`AOA`).
4. **Altitude Tape & VSI** — Scrolling `MSL` altitude tape with surface elevation marker, `AGL` ground clearance warning, vertical speed indicator (`VSI`), and live glide ratio (`L:D`).
5. **Flight Telemetry & Sparklines Board** — Active flight mode (`GLIDE`, `CRUISE`, `BOOST`, `CLIMB`, `DIVE`, `FLARE`, `STALL!`, `PULL UP!`, `AUTO-LVL`, `WP-NAV`), autopilot pills, energy altitude, turn rate, and **3 live rolling sparkline graphs** (Speed, Altitude, VSI).
6. **Navigation / Flight Computer (FMC) Board** — Current coordinates, Nether/Overworld equivalent coords, biome, dimension, trip stats (`DIST`, `TIME`, `AVG / MAX`, `MAX ALT`, `RKT / EFF`), and active **Waypoint Tracker** with relative arrow, distance, bearing, altitude delta, `ETA`, and glide-slope check (`GLIDE OK` vs `BOOST REQ`).
7. **Airframe & Propulsion Board** — Live Elytra icon & durability bar, firework rocket count + hotbar count + flight duration tier, **live active rocket boost burn bar**, and **G-Force / Peak G meter**.
8. **Forward Terrain Profile Radar & Environment Board** — Real-time side-view vertical cross-section scanning 216 blocks ahead (solid terrain, water, lava, unloaded chunks), projected flight path line, impact point warning marker, weather (`WX`), world clock/day phase, light levels, chunk coords, and altitude band.

Plus:
- **Dynamic Camera Roll/Bank**: Smoothly leans the camera into turns via Blaze3D/Camera quaternion rotation (OpenGL & Vulkan compatible!).
- **GPWS Warnings & Audio Alerts**: `PULL UP! TERRAIN`, `STALL — NOSE DOWN`, `SINK RATE — FLARE`, `ELYTRA LOW`, `NO ROCKETS`, `LAVA BELOW`.
- **Post-Flight Debrief Toast & Flight Log**: Records touchdown vertical speed and rates your landing (`BUTTER!`, `SMOOTH`, `FIRM`, `HARD LDG`).
- **4 Layout Modes**: `FULL`, `COMPACT`, `MINIMAL`, `OFF`.

## Default Keybinds

All keybinds are rebindable in **Controls → Elytra Pilot**:

| Key | Action |
|-----|--------|
| `H` | Cycle HUD Layout (`FULL` → `COMPACT` → `MINIMAL` → `OFF`) |
| `M` | Open **Pilot Console** (toggle boards, waypoints, flight log) |
| `J` | Toggle **Auto-Level / Best-Glide** autopilot |
| `K` | Toggle **Waypoint Heading Hold** autopilot |
| `N` | Quick-save & target a waypoint at your current position |
| `V` | Toggle **Ground Preview HUD** (view boards while standing on ground) |
| `U` | Toggle Pilot HUD on/off |

## Commands

- `/pilot ui` — Open Pilot Console
- `/pilot hud [full|compact|minimal|off]` — Set or cycle HUD layout
- `/pilot preview` — Toggle HUD preview while on the ground
- `/pilot ap <level|off>` — Toggle Auto-Level glide
- `/pilot nav <on|off>` — Toggle Waypoint heading hold
- `/pilot wp add <name>` / `/pilot wp home` / `/pilot wp go <name>` / `/pilot wp rm <name>` / `/pilot wp list` / `/pilot wp clear`
- `/pilot units <ms|kmh|kt>` — Switch speed units
- `/pilot log` — Print recent flight summaries

## Installation

- **Minecraft:** 26.2
- **Fabric Loader:** `>= 0.20.1`
- **Fabric API:** `0.161.2+26.2` (or latest for 26.2)
- **Java:** 25+

Copy `build/libs/elytrapilot-1.0.0.jar` into your Minecraft `mods/` folder.
