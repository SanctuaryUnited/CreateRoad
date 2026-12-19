# Create: Roads 3.0.0-dev6-universal.16

## Tunnel roof supports

Open **Road Hammer → Roadside Décor → Tunnel and Retaining Walls**. Turn on **Roof Supports**, then set the spacing and color. Standard Tunnel ribs follow the arch. Cubed Tunnel gets flat crossbeams. Wall Cut uses its placed piers as beam stations and skips a bay if the two open-side piers cannot be paired. The 3-block setting recesses the supports and preserves collision clearance. Existing tunnels keep supports off until enabled.

Standard Tunnel uses a finer arch and blended normals at its panel edges. Wall Cut joins the roof slices without drawing internal end caps, and curb ends sit behind the pier face at portals. Cubed Tunnel keeps its flat ceiling.

## Excavation and retaining walls

Excavation reserves ground-support cells under each sampled cross-section, including both shoulders. The reserved roadbed wins where nearby slices overlap on a bend or a grade. A conventional cut clears the bore above it. The restraint uses full Minecraft cells.

The retaining survey looks at both ends of the selected span and probes alongside the center sample where terrain changes block columns. It also preserves the part of a panel where one endpoint reaches road level. Open air and real branch openings can still leave gaps. For an existing retaining wall, choose **Apply → Build Only → Confirm Preview & Build** to refresh the survey without cutting blocks. The change preserves existing world data and does not fill a trench that was already dug.

## PlotSquared

PlotSquared v7 is optional on Bukkit hybrid servers. Road work uses the current plot membership and PlotSquared administrative build and destroy permissions. Plot roads and unclaimed plots require the relevant permission. Preview highlights denied space, and the server checks the actual changed footprint before applying block or network changes. Terrain undo and redo check current claims again. The integration uses PlotSquared's API and needs a live hybrid-server acceptance check with the server's actual configuration.

Use the new build on both client and server for packet protocol 45.

## Verification

The Java 21 build completed against Minecraft 1.21.1 and NeoForge 21.1.248. All 439 unit tests and 112 dedicated-server GameTests passed. The tests cover curved roadbed protection, the three roof support profiles, internal Wall Cut cap suppression and a retaining wall save-load round trip.

All three tunnel profiles were captured in a native Minecraft client with Iris 1.8.6, Sodium 0.6.5 and Complementary Reimagined r5.10. The isolated fixture checks these profiles and does not cover every tunnel join or shader setting. The exact Youer server and its PlotSquared permission setup still need verification.
