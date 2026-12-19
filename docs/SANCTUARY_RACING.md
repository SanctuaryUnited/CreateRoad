# Sanctuary Racing · Create: Roads 3.0.0-dev6-universal.31

Requires Minecraft 1.21.1, Java 21 and NeoForge 21.1.248 or a compatible 21.1.x build. Install .31 on the client and server. The release uses network protocol 51. Existing worlds and conventional roads retain their save data. Race layouts and personal bests use separate per-dimension saved data.

## Build a race

1. In the Road Hammer, select **Racetrack Asphalt** or **Racetrack Dirt / Sand** under Surface material. Select the lane width and count as usual. These two surfaces are one-way. Use **Travel direction** to choose A → B or B → A for a dedicated segment. Racetrack Dirt / Sand uses the existing loose-surface handling. Branch road splines as usual.
2. Start a route with `/race edit Clearwater Sprint`. Keep the Road Hammer in your main hand. Right-click each visible road anchor in the order racers will visit. At a fork, select the anchor on the chosen branch. Sneak-right-click an anchor to remove the last selection, or use `/race clearroute` to start over.
3. Mix dedicated asphalt, dirt, magnetic, and regular roads in the same layout. Regular roads follow the race order for participants while keeping their regular traffic rules. A route step requires a direct connection. Put a shared anchor at a transition between magnetic and standard roads. Two identical endpoint connections require a distinct intermediate anchor to disambiguate.
4. Set options before saving. Save a sprint with `/race save sprint`. Close a circuit by selecting its start again, or use `/race save circuit`. Use `/race discard` to exit editing. Use `/race edit <saved name>` to revise a course.

| Option | Example |
|---|---|
| Laps and car count | `/race set laps 3` and `/race set capacity 8` |
| Allowed race classes | `/race set class street,rally,motogp,racing` or `any` |
| Specific cars | `/race set vehicles corvette_c8_convertible,alpha_gp` or `any` |
| Grid pattern | `/race set grid paired`, `staggered`, or `single` |
| Adjust an individual slot | `/race slot 2 1.8 13` sets lateral offset and distance along the approach, in blocks |
| Magnetic boost and racing line | `/race set boost off` and `/race set line on` |
| Visual race sky | `/race set sky 13000` and `/race set speed 4`. Speed 0 holds the sky. Use `sky world` for the normal clock. |
| Ambient road traffic | `/race set closed on` for an operator-authored closure, or `off` for open roads |

The default grid starts a few blocks along the first link. Use a straight that fits the number and length of cars before the first timed checkpoint. Place each car in its assigned slot. Drivers receive the slot number and in-world markers. The start checks grid width, overlap, and alignment with the first checkpoint.

## Join and drive

- Run `/race` to open the race cards. Hover to orbit a 3D view of the saved route, or select a card and choose **Join Race**. The first join opens a lobby and makes that player its host. A one-driver lobby works as a time trial.
- The host uses `/race assign <player> <slot>` if needed, then `/race start` once everyone is staged. Cars hold during the countdown. Conventional lane assistance releases during a race so a regular street's usual lane directions do not override the course.
- Pass each checkpoint in order and in the correct direction. Lap and time progress appear in the action bar. The quick route arrows appear at selected junction openings. Use `/race line full`, `/race line braking`, or `/race line off` to choose driving guidance. The line is a visual aid. Hosts can disable it for a course.
- `/race leave` leaves a lobby or active event. A host can end it with `/race cancel`. Finishing or leaving restores the visible world sky. The world clock and scoring clock are independent.

## Grand Prix

```text
/race series save "Clearwater Cup" Clearwater Sprint | Quarry Loop | Sky Circuit; grid=standings; swaps=on; points=15,12,10,8,6; sky=13000; speed=2
```

Use two to six saved layouts. The grid order can be `finish`, `standings`, or `reverse`. The points list starts at first place. DNFs earn zero. Points ties compare wins, second places, and finishing order in the final round. Car swaps are off by default. Explicit round sky settings override the series sky. Click a selected Grand Prix card again to advance its track preview. The host stages and starts each round. Active lobbies and series sessions are in memory and end on server restart.

## Décor and maps

The Road Hammer roadside catalog includes a crash barrier, a stepped tire-barrier style, two-color painted and rumble curbs, and single and banked floodlamps. Standard barrier/junction clipping keeps openings clear. The race crash barrier also has a magnetic preset. Floodlamps can follow world daylight, remain always on, or follow the participant's race sky for the visible lamp glow. Actual block lighting remains shared on the server.

`/race waypoints <course>` offers clickable checkpoint coordinates and Xaero waypoint-share strings for vanilla dimensions. Treat the strings as a manual import path. Direct drawing and live minimap updates inside Xaero's UI are outside this checkpoint and require a compatible bridge and pack testing. The built-in browser preview and track arrows work independently of Xaero.

## Verification boundaries

See SERVER_COMPATIBILITY.md for the test results. The in-game client renderer, the exact Youer build, and Xaero import behavior were not exercised. Provisional features include live multiplayer race visual QA, multiplayer Grand Prix play-throughs, private floodlamp block illumination, and redstone-controlled race floodlamps. Ambient traffic closures prevent new spawns and stop approaching ambient drivers. They leave vehicles already inside and scheduled services alone.
