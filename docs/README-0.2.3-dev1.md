# Create: Roads 0.2.3-dev1 — traffic and editing performance

A standalone Minecraft **1.21.1 / NeoForge 21.1.248+ (21.1 branch) / Java 21** mod. Create and Traffic Simulator are **not required**. This is an experimental first implementation, with no claim of compatibility with either mod.

## Install

1. Install Java 21 and NeoForge **21.1.248** for Minecraft **1.21.1**.
2. Replace the old Create: Roads JAR with `create_roads-0.2.3-dev1-neoforge-21.1.248.jar` in the `mods` folder on the client and dedicated server. Keep only one Create: Roads JAR installed.
3. Use a backed-up development world. All connected players need the same mod version.
4. Enter Creative mode, open the **Create: Roads** creative tab, and take the **Road Spline Tool**. It is also available with `/give @s create_roads:road_spline_tool`.

The source project uses the official NeoForge ModDevGradle MDK, ModDevGradle **2.0.148**, Gradle **9.2.1**, NeoForm **1.21.1-20240808.144430**, and Mojang's official mappings. No Parchment, Create, Traffic Simulator, or third-party rendering dependencies are required. JTS Core 1.20.0 is bundled inside the mod JAR for junction polygon operations; do not install it separately.

## Build and test

With a 64-bit **JDK 21** on your PATH / JAVA_HOME:

```sh
./gradlew build
./gradlew runGameTestServer
./gradlew runClient
./gradlew runServer
```

Windows: use `gradlew.bat`. On Unix, use `chmod +x gradlew` if extraction loses executable permissions. The first build downloads the development toolchain, Minecraft and assets; allow time and internet access. Outputs are `build/libs/create_roads-0.2.3-dev1.jar` and its sources JAR. `runServer` requires the normal Minecraft EULA setup. Game tests run in an isolated development test world.

`./gradlew test` runs JUnit geometry and persistence tests through NeoForge's supported unit-test launch configuration. `./gradlew runGameTestServer` runs actual server-side player movement tests against the collision mixin. See `VALIDATION.md` for the recorded results and what remains untested. Queued editing tests exercise the same server queue used by network requests.

## Immersive Vehicles collision compatibility

This development build adds optional collision support for **Immersive Vehicles 24.0.0 for Minecraft 1.21.1**. IV can query our road decks and module colliders without road blocks being placed. IV is not required, bundled, or downloaded by a normal build. Install IV and your chosen vehicle packs separately.

Dedicated-server tests against the published IV JAR passed. Full content-pack vehicle driving, braking, suspension and multiplayer prediction have not been playtested. Existing half-block collision approximations still apply. See `IV_COLLISION_PATCH_NOTES.md` and `VALIDATION.md` for the exact scope.

To rerun the optional server checks with your own IV JAR:

```sh
./gradlew runGameTestServer -PivTestJar="/absolute/path/Immersive Vehicles-1.21.1-24.0.0.jar"
```

The explicit test property adds the local JAR only to development runtime. The IV-specific checks fail if that JAR is requested but unavailable. Without the property, those checks report that IV is absent and the standalone checks still run.

## Right-hand traffic and nearby conversion

New road settings default to **Right-hand traffic**. The lane travel metadata, child-lane sampling, incoming intersection arrows, stop lines, and physical left/right turn classification respect each road's traffic side. Single-lane roads remain one-way in their spline direction.

Open **R → Details… → Traffic**. Choose Right-hand or Left-hand. **Apply** edits the selected road, or updates future construction settings when none is selected.

For existing roads, select **Radius: 16 / 32 / 64 / 128 blocks** (default 64), choose the desired traffic side, and press **Convert nearby splines**. No road selection is required. It converts whole spline roads whose centerlines come within the chosen 3D radius of your position when the request starts. A road can extend beyond that radius; it is still converted as one road. Control points, elevation, banking, widths, junction attachments and lane-child IDs remain unchanged.

The server scans and prepares changes on a geometry worker, committing at most eight selected roads per batch. Progress appears in the menu/HUD. **Cancel queued work** stops remaining work; completed batches stay applied. Creative mode and the Road Spline Tool are required. Players convert their own roads; server operators can convert other owners' eligible roads. Permissions, revisions and dimension are rechecked before commit. Leaving the dimension cancels pending work.

Old worlds lacking a saved traffic-side field retain their previous **Left-hand** layout until explicitly converted. Saves now use **schema 4**, reading schemas 1–3, and multiplayer uses **protocol 7**. Install this build on both sides; old protocol-6 clients are incompatible. Do not downgrade a schema-4 world and expect traffic settings to survive.

Actual Minecraft captures: [Traffic menu](docs/023-traffic-menu.png), [right-hand intersection](docs/023-right-hand-vanilla.png), [Complementary](docs/023-right-hand-complementary.png).

## Editing performance

Normal tool requests now use a server queue. Connection/intersection calculations, junction geometry, collision preparation and module meshes run on immutable snapshots in a bounded worker pool. The completed network and collision state commit together on the server thread; old roads remain usable until that commit. Nearby overpass support sampling stays on the server thread and processes at most two affected modules per tick.

Clients prepare geometry and previews in background queues, coalesce obsolete requests, and retain published geometry while replacements are prepared. Road LOD tessellation runs off the render thread. Road, intersection, module and relighting uploads share a **2 ms / 2,048-quad work budget per frame**, across shader passes. Each section contains at most **512 quads**. This is a scheduling target, not a hard frame-time guarantee: one upload cannot be interrupted. Existing GPU meshes remain until replacements are ready.

The update reduces large synchronous bursts; it does not guarantee a particular FPS or eliminate every freeze. Changed roads still rebuild as whole roads, initial world-data loading can be synchronous, cache snapshots allocate memory, and caches do not yet have a global memory cap. Connected roads retain fixed tessellation to preserve junction seams. Smaller buffers can add draw calls. Full-city benchmarks and profiling in your modpack remain future validation.

## Build your first road

1. Hold the tool in your **main hand** and aim at terrain or water.
2. Right click to place the first point. Move and right click again to place further points.
3. The translucent preview includes an extra point at the current aim position; that hover point is **not committed** until you right click.
4. Press **Enter** to submit the placed points to the server. A successful response commits the road.
5. Press **Backspace** to cancel an unsent draft. Press **Z** to remove the last point in a new-road draft.

No terrain is removed or replaced. A road may intersect a hill if you place it through terrain. Raise its points or prepare the terrain yourself. Shells and roads never excavate automatically.

The default road is two 3-block lanes with half-block shoulders, for **7 blocks total width**. Asphalt, concrete and dirt color treatments, 1/2/4/6/8 lanes, lane width, shoulders, lane markings and edge markings are functional settings. These are colored ribbon meshes rather than block roads.

## Snapping and height

Horizontal grid sizes are **1 (default), 2, 4, 8, 0.5**, and **Free**. Every enabled horizontal grid shares the world origin **X = 0.5, Z = 0.5**. A 1-block grid therefore uses block centers. A 2-block grid uses `..., -3.5, -1.5, 0.5, 2.5, ...`. The half-block grid uses the same origin, so no grid-mode-dependent offset is added. Ties round toward positive coordinates consistently, including negative coordinates.

Vertical placement uses an independent grid at **Y = 0**: **1 block (default)**, **0.5**, or **Free**. The road surface sits **1/16 block above** the spline elevation to avoid fighting with terrain faces. The workshop's height offset and Page Up / Page Down adjust placement elevation. Free vertical mode uses quarter-block keyboard adjustments and preserves precise ray-hit heights.

Yaw modes are **45° (default), 90°, 15°**, and **Free**. Minecraft's heading convention applies: **0° south, 90° west, 180° north, 270° east**. Angles wrap through 360°.

Yaw snapping changes tangent directions, **never the snapped position**. Cubic Bezier interpolation remains smooth between grid-aligned points. The first segment automatically faces its intended direction unless you manually set the first heading. **H** rotates the next point's heading (or the point currently being moved); in Free yaw mode that key rotates by 15°, while ordinary placement derives an unrestricted heading from your aim. The HUD displays yaw, grid, elevation, mode and server feedback.

Branch anchors now use the same horizontal and vertical grids as ordinary placement, including the first point. The junction joins that grid point to the nearby parent curve without moving the parent. If a coarse grid leaves no connection within reach, the preview turns red: aim farther along the road or choose a finer grid. Free placement remains available when snapping is disabled.

## Select, customize, edit and extend

**Shift + right click** the visible ribbon to select a road. Selection raycasts the road geometry, so elevated roads can be selected without a block beneath them. The selected centerline, width, control points and headings are highlighted.

**R** opens the native **Road Workshop**. Apply uses the staged settings; Cancel discards them; Reset stages the defaults. Applying settings with an existing road selected updates that road on the server. Width, lane count, shoulders, material and markings change its mesh and collision. The height-offset setting controls **placement**; use point editing to change existing elevations. Speed limits are stored as future traffic metadata.

- **V / Move points:** right click near a highlighted control point, move your aim to its new position, and right click to stage it. H rotates that point's tangent. Repeat for more points, then Enter applies the whole draft.
- **X / Extend:** append new points after the selected road's last endpoint, then Enter. The road keeps its UUID.
- **B / Branch:** aim along the selected parent spline and right click to lock the grid-aligned anchor. Place additional branch points, then Enter. The new road has an independent UUID and an explicit graph junction.
- **Delete road…** in the workshop asks for confirmation. Connected roads remain, and their removed junction references are cleaned up.
- **Backspace** cancels a staged edit or branch without changing the existing roads. An edit already sent to the server is allowed to complete before another action.

All tool keys can be rebound under **Options → Controls → Create: Roads**. On-screen shortcuts show the defaults. Vanilla right-click / crouch bindings control placement and selection. Editing currently requires Creative mode and the tool. A road can be edited by its owner or a permission-level-2 server operator.

Changes that would move an attached junction away from a connected road are rejected, rather than silently disconnecting it. Keep the attachment fixed, or delete the dependent branch before changing that part of the parent. A branch can be extended and edited independently while its attachment stays fixed.

## Automatic connections

**Connect: On** is the default in the Road Workshop. New or moved control points automatically join a nearby editable road when they are within **1.5 blocks horizontally and 0.6 blocks vertically** of its center spline. Both ends of a new road can connect in one operation. The HUD shows **CONNECT** and a guide before placement; Enter commits both the road and its graph junctions. Existing-road selection is not required for automatic connections. B remains available for an explicit branch from a selected parent.

Connections retain your snapped control-point position. A small saved attachment offset links it to the exact parameter on the parent curve; the shared surface covers the join. Roads at a different height remain separate. With Connect enabled, a same-height curve crossing between control points also creates an intersection automatically. Only roads you can edit are connection targets. Stale or unauthorized requests reject the whole operation.

Turn **Connect: Off** to build independent roads close to each other. Apply commits the Workshop toggle; Cancel discards it and Reset stages On. This tool preference lasts for the current client session. It does not change existing roads. Explicit B branches still connect when automatic connections are off.

## Automatic intersections

Leave **Connect: On** in the Road Workshop (R), place a road across an existing spline and press **Enter**. Same-height centerline crossings create a shared four-way intersection automatically, including between control points and along curved spans. A cyan square/cross and **INTERSECTION** count preview the connection. The final trimmed junction deck and opened markings appear after the server accepts the road.

The server refines intersections against both cubic curves, preserves every control point, adds exact segment/parameter graph attachments, and updates both roads together. Small elevation differences up to **0.6 block** blend through the shared deck. Crossings farther apart vertically remain overpasses. Generated intersection positions can lie between grid cells: the spline control points themselves stay on the selected grid.

Connect Off leaves crossings independent. Automatic intersections run when creating a road or changing its control-point geometry; loading an old world or applying material/width settings alone does not connect historical crossings. Existing intersections and nearby point connections are deduplicated. Owners/operators must be authorized to edit every connected road; otherwise the whole edit is rejected. Preview warnings identify unauthorized crossings. A request is limited to 64 connections.

Parallel/coincident roads, almost tangential contacts, and a road crossing itself do not receive automatic junctions. Those need a future merge/self-junction workflow. Traffic-light logic and lane-level navigation remain future work.

## Lighting

Road surfaces, shoulders, lane paint and shared junctions now use Minecraft's sky and block lightmap. Day/night changes update through the game's light texture. Torches, glowstone and opaque roofs affect nearby road vertices. Cached light values are checked for up to two visible sections per frame, at most once per section per second; only changed lighting uploads a new vertex buffer, without rebuilding the spline mesh. Changes in large visible networks may take longer to refresh.

Construction previews and tool guides remain highlighted for editing. Road surfaces use flat material colors. With Iris shaders enabled, roads, junctions and modules use the standard Minecraft entity-cutout pipeline with texture, lightmap and normal inputs, letting Iris supply the pack's own program and framebuffer. Vanilla rendering keeps the lit road shader to calculate fog correctly for cached section-local vertices. Geometry stays cached across compatible main/shadow passes. GPU buffers refresh when the vertex layout changes, including shader on/off toggles; switching packs does not require rebuilding roads. Ambient-occlusion baking and texture-pack materials remain future work.

Tested on NeoForge 21.1.248 with **Iris 1.8.12**, **Sodium 0.6.13** and **Complementary Reimagined r5.9.3**. See `VALIDATION.md` for the exact configuration and checks for this release. Shader loaders and packs are optional, separately installed client additions; none are bundled or required by Create: Roads.

Actual captures: [Complementary day](docs/021-complementary-day.png) · [night](docs/021-complementary-night.png) · [overpass](docs/021-complementary-overpass.png) · [tunnel](docs/021-complementary-tunnel.png).

## Shader update (0.2.1)

The shader fix was introduced in 0.2.1 and is retained in this development build. Install the current build named in the Install section; do not keep two Create: Roads JARs installed together. Your existing roads, settings, modules and junctions are retained. Iris, Sodium and the shader pack are optional client additions installed separately. The server needs only Create: Roads and NeoForge. Other shader packs/settings have not been verified.

## Collision

Roads have server-authoritative collision. The same cached collision index is rebuilt on clients for movement prediction. It includes the shared junction surface and rounded corner infill. No blocks, invisible entities, or ticking block entities are placed.

The collision foundation rasterizes the rendered ribbon to **0.5 × 0.5 block horizontal cells**, with a thin deck approximately **0.22 block** thick. A mixin adds those cached shapes to vanilla/NeoForge's normal collision collection **and its step-up pass**. A 4 × 4 × 4 spatial index filters the shapes queried for an entity movement.

The visuals are smooth; the collision is a stepped approximation. Moderate slopes are intended for walking. Abrupt slopes, tight curves, extreme banking, tiny entities, and third-party vehicle physics need further testing. Deck edges can differ from the visible outline by up to roughly half a cell. This does **not** claim polished vehicle driveability or Traffic Simulator integration.

## Data, multiplayer and performance

- Stable UUIDs, owner IDs, revisions, immutable control points, yaw/bank, lane width/count, shoulders, surface, markings, speed limit, construction settings and junction references are persisted.
- Per-dimension `SavedData` is stored as `data/create_roads_network.dat` inside the corresponding dimension directory. Schema version: **3**. Existing schema-1 worlds load with zero attachment offsets; the next road edit saves schema 3.
- Server validates Creative/tool permissions, ownership, revision, finite coordinates/settings, world bounds, edit distance, point count and mesh budget before mutation. Rejected changes leave the network unchanged.
- A client requests a dimension snapshot on joining/changing worlds. Subsequent changes are per-road / per-junction deltas sent to players in that dimension. Modules and terrain-measured piers are synchronized in snapshots and edit deltas. Snapshots use separate small payloads per road rather than one giant NBT packet.
- A world switch clears client road, GPU, draft and collision state. Client-only types are isolated in the client package and client-only event subscribers.
- Static GPU meshes are cached by road revision/geometry, grouped into chunk-area sections, culled by frustum and distance, and provided in three detail levels (0.5 / 1.5 / 4 block target spacing).
- A quad belongs to one section; its bounds include the complete quad across a chunk boundary. Roads are not rendered once per every touched chunk.
- At most two new roads upload their GPU buffers per frame after a snapshot. Geometry is recalculated on edits and snapped preview changes, rather than regenerating every built road each frame. There are no per-road ticks.

Development limits: **2–64 points per road**, **1–128 blocks between adjacent points**, **512 blocks maximum combined point distance**, **8192 square blocks maximum width × combined point distance**, **256-block edit radius**, **2048 roads per dimension**, and a short request cooldown. Build large projects as shorter connected roads. These bounds protect the synchronous first version's mesh, packet and collision work. This is not yet a streamed city-scale engine.

Junction meshes are derived from the existing graph and regenerate when an attached road changes. Nearby junction regions that share a road are merged into one patch. Unchanged patches are reused. Steep approaches retain their full local profile, acute forks expand the shared region, and paint/shoulders follow the actual deck triangles on slopes. Connected road ribbons currently retain 0.5-block tessellation at every distance to keep seams stable; isolated roads retain the three normal detail levels. Construction drafts still show the ordinary ribbon preview; the final shared junction appears after the server accepts the branch. Existing exact-anchor junctions remain connected and regenerate their mesh when loaded.

Install 0.2.1 on **both client and server** for a consistent release. This rendering patch retains packet protocol 6 and saved-data schema 3 from 0.2.0. Do not keep the old and new mod JAR installed together.

## Architecture and extensions

| Package | Responsibility |
| --- | --- |
| `math` | Shared dependency-free vectors, grid/yaw snapping |
| `road` | Immutable Bezier geometry, lane centerlines/directions, meshes, graph junctions, NBT codecs and SavedData |
| `network` | Versioned server-authoritative edit requests, snapshots, deltas, validation and acknowledgments |
| `client` | Native workshop, construction state, picking, preview, HUD and cached GPU renderer |
| `collision` | Shared ribbon rasterization, cached shapes and sector broad phase |
| `mixin` | Include road collision in normal and step-up entity movement |
| `module` | Immutable editable module records referring to existing road IDs |
| `gametest` | Development-only discovery of real dedicated-server movement tests |

Junctions attach roads by **road UUID + Bezier segment index + parameter t**, retaining the parent's exact shape. With Connect enabled, transverse same-height crossings create explicit **INTERSECTION** graph nodes; independent visual overlaps have no graph connection. Graph metadata can represent branch/fork/merge kinds, turn restrictions and signal metadata. Lane centerline and travel-direction APIs are present for a future optional adapter; there is no traffic AI.

Modules are now functional road attachments. Select a built road with **Shift + right click**, press **R**, then **Details…**. The Paint, Tunnel, Overpass and Lane group tabs stage changes; Apply commits one validated road/module edit, Cancel discards it, and Reset restores the detail defaults.

### Automatic intersection paint

Arrows, white stop lines and zebra crossings default to On. Each can be toggled separately in Details → Paint. These switches apply to the selected road's approaches at its connected junctions. Paint is generated only for real junctions with at least three arms; separate overpasses and straight two-arm joins get none. Turn arrows derive from available connected exits. On multi-lane approaches, median lanes favor left turns, outside lanes favor right turns, and through lanes retain straight arrows where available. Stop bars span incoming lanes only and sit before the zebra crossing. Markings are draped over the actual deck; longitudinal paint is cleared through crosswalk bands. Short links, road ends and crowded junction regions may omit paint when there is insufficient space. This is visual routing metadata, not vehicle traffic AI.

### Tunnel module

Details → Tunnel attaches an editable shell to the selected road. **Box, Arched and Circular** profiles, interior crown height **3–12 blocks**, and start/end percentages are functional. The span follows road distance; width, slopes and curves follow the parent road. Shell strips have server/client collision, leaving the bore open. Roads and terrain blocks are never replaced or excavated. Clear terrain manually before building underground. There are no automatic tunnel lights, lightmap occlusion/shadow casting, detailed portal decorations or underground junction halls yet. Keep shell spans clear of junction mouths. Future cut-and-cover, decorative and twin-bore metadata remains preserved, but those profiles are not selectable in this build.

### Overpass module

Build an elevated road first, then enable Details → Overpass. It adds a deck underside, physical guardrails and terrain-measured support piers. Start/end percentages and pier spacing **8/12/16/24/32 blocks** are editable. The server stores pier bases for identical client geometry. Columns intersecting another road/structure's collision are omitted, including when a lower road is added later. Piers are measured only in loaded chunks, extend at most 128 blocks, and do not excavate or replace terrain. Terrain edits alone do not refresh supports; Apply a road/module edit to recalculate them. There are no automatic abutments, trusses, grade changes or junction openings in guardrails yet. Choose module spans that leave junction mouths open.

### Parent and child spline groups

Roads with **4, 6 or 8 lanes** now expose one center parent and one constrained child spline per lane. Children have deterministic UUIDs derived from the persistent parent ID and lane index, lane offsets and travel directions. Moving points, changing yaw/bank, changing lane width, or extending the parent updates all children. Blue lane-center guides and child handles are visible on selected/draft wide roads. Children feed the lane-centerline API and remain part of one road deck and one network road, so they cannot accidentally create junctions with their own parent. Lane children are constrained offsets; independent divergence, individual child-point editing and lane-level merge routing are not implemented yet. Existing wide roads acquire the group model automatically on load.

Roundabouts, interchanges, automatic lighting and traffic adapters remain future work.

## In-game previews

[0.2.0 intersection markings](docs/020-intersection-preview.png) · [0.2.0 tunnel module](docs/020-tunnel-preview.png) · [0.2.0 overpass module](docs/020-overpass-preview.png) · [Lane-child editing guides](docs/020-lane-guides.png) — actual Minecraft captures.


[Automatic intersection in Minecraft](docs/automatic-intersection-in-game.png) — a road built across an existing spline with no control point at the crossing. [Construction guides](docs/automatic-intersection-preview.png) show another draft crossing before submission.

[Lighting and connections in Minecraft](docs/lighting-and-connections.png) — historical day, midnight and block-light captures from 0.1.3.

[Before / after junction mesh reference](docs/junction-preview.png) — exported from the geometry of the earlier junction patch.

[Sloped junction in Minecraft](docs/sloped-junction-in-game.png) · [Acute fork in Minecraft](docs/acute-fork-in-game.png) — captured during the earlier NeoForge 21.1.259 graphical single-player smoke test using software OpenGL. The 21.1.248 build keeps the same road geometry.

## Known limitations

Read `FEATURES_AND_LIMITATIONS.md` and `VALIDATION.md` before treating this as a production build. Connected junctions now trim their incoming road ribbons and generate one shared surface with rounded inside corners, continuous outer edge lines and interrupted lane markings in the intersection core. Automatic turn-arrow paint is implemented; dedicated turning-lane meshes and traffic control remain future work. Terrain remains visible when it intersects a road. There are no undo/redo commands for already committed roads, start-end reversal, tangent length handles, survival costs, recipe, automatic excavation, traffic simulation or Create dependency. The colored renderer uses Minecraft lighting and a standard shader-pack-compatible vertex format; see `VALIDATION.md` for the tested setup. Texture-pack materials and other rendering-mod combinations remain untested.

Dimension-wide synchronization and collision loading are deliberately a first-version foundation; very large networks need chunk subscription streaming, asynchronous rebuilds and additional profiling. Benchmark results and multiplayer client sessions must not be inferred from unit-test or dedicated-server startup results.

## Upstream references

- [Official NeoForge 1.21.1 MDK](https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle)
- [NeoForge 1.21.1 setup](https://docs.neoforged.net/docs/1.21.1/gettingstarted/)
- [Payload registration](https://docs.neoforged.net/docs/1.21.1/networking/payload/)
- [SavedData](https://docs.neoforged.net/docs/1.21.1/datastorage/saveddata/)

Bundled JTS is dual-licensed under EPL-2.0 / EDL-1.0, with license texts retained inside the JAR. See `THIRD_PARTY_NOTICES.md`.

Original mod code: all rights reserved. The upstream MDK license is retained in `TEMPLATE_LICENSE.txt`. Minecraft, NeoForge and Gradle remain subject to their own licenses.
