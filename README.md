# Elytra Pilot v1.1.1 — Tesla LiDAR & FSD Autopilot (Minecraft Fabric 26.2)

Turn your Elytra into a full **glass-cockpit + Tesla FSD avionics suite** with real-time **3D LiDAR building/obstacle crash detection**, **Tesla-style Autopilot with active building avoidance**, 9 toggleable data boards, terrain radar, GPWS alerts, smooth cockpit banking, waypoint navigation, and flight logging — **100% client-side** (works in singleplayer and multiplayer servers!).

## Screenshots (Live Minecraft 26.2)

### Tesla LiDAR Building Crash Detection + Active FSD Auto-Evade (`TESLA FSD` Mode)
![Tesla LiDAR Building Crash Detection](docs/screenshots/01_tesla_lidar_crash_evade.png)

### Tesla FSD Blue Autopilot Cruise
![Tesla FSD Blue Cruise](docs/screenshots/02_tesla_fsd_cruise.png)

### Full Glass-Cockpit Mode + Integrated Tesla LiDAR Board (All 9 Boards)
![Full Mode with Tesla LiDAR](docs/screenshots/03_full_mode_with_tesla_lidar.png)

### Pilot Console (`[M]`)
![Pilot Console v1.1](docs/screenshots/04_console_tesla_fsd.png)

## Features
- **3D Tesla LiDAR Building & Obstacle Scanner:** Casts a forward 3D collision cone (76m) + 360° perimeter ring (46m) every tick, classifying **Buildings (`BLDG`), Walls (`WALL`), Trees (`TREE`), Ceilings (`ROOF`), Terrain, and nearby Entities**.
- **Forward Collision Warning (FCW):** Glowing **red 3D target-lock bracket** directly on approaching buildings, pulsing red screen-edge glow, **`CRASH! BLDG Xm (Xs)`** warning banner, and rapid Tesla FCW chime when about to crash.
- **Tesla FSD Autopilot (`[B]`):**
  - Iconic Tesla two-tone engage/disengage chimes and glowing **Tesla Autopilot Blue** steering wheel & curved flight rails.
  - **Active Building / Wall Auto-Evade (AEB):** Automatically solves the widest open escape corridor (left, right, or climb over) and smoothly banks around skyscrapers, walls, trees, and cliffs, then rejoins your heading/waypoint course.
  - **Smart Auto-Boost Cruise (optional):** Automatically fires hotbar/offhand Firework Rockets when speed drops too low or when climbing over a building.
- **5 HUD Layouts (`[H]`):** `FULL` (all 9 data boards), `TESLA FSD` (clean Tesla touchscreen layout), `COMPACT`, `MINIMAL`, and `OFF`.

## Controls (Options → Controls → Elytra Pilot)

| Key | Action |
|-----|--------|
| `B` | Toggle **Tesla FSD Autopilot** (Heading/Waypoint + LiDAR Building Auto-Evade + Auto-Boost) |
| `H` | Cycle HUD Layout (`FULL` → `TESLA FSD` → `COMPACT` → `MINIMAL` → `OFF`) |
| `M` | Open **Pilot Console** (toggle boards, LiDAR, Auto-Evade, Auto-Boost, waypoints, flight log) |
| `J` | Toggle **Auto-Level / Best-Glide** |
| `K` | Toggle **Waypoint Heading Hold** |
| `N` | Quick-save & target a waypoint at your current position |
| `V` | Toggle **Ground Preview HUD** |
| `U` | Toggle Pilot HUD on/off |

## Commands
- `/pilot fsd [on|off]` — Toggle Tesla FSD Autopilot
- `/pilot hud <full|tesla|compact|minimal|off>` — Switch HUD layout
- `/pilot evade <on|off>` — Toggle LiDAR building auto-avoidance
- `/pilot autoboost <on|off>` — Toggle automatic firework cruise boost
- `/pilot ui` — Open Pilot Console
- `/pilot preview` — Toggle Ground Preview HUD
- `/pilot wp <add|home|go|rm|list|clear>` — Manage waypoints
- `/pilot units <ms|kmh|kt>` — Switch speed units
- `/pilot log` — Print recent flight logs

## Download & Requirements
- **Latest Mod JAR:** [elytrapilot-1.1.1.jar](https://raw.githubusercontent.com/jonasleung119-boop/elytra-pilot/main/releases/elytrapilot-1.1.1.jar) (also on the [Releases page](https://github.com/jonasleung119-boop/elytra-pilot/releases/latest))
- **Minecraft:** `26.2`
- **Fabric Loader:** `>= 0.16.0`
- **Fabric API:** `0.161.2+26.2` (or latest for 26.2)
- **Java:** `25+`
