# Feature status — 0.2.3-dev1

“Implemented” describes code present in this release. It does not imply a manual in-game test. `VALIDATION.md` records actual checks.

| System | Implemented | Remaining work |
| --- | --- | --- |
| Project | Official MDK, Java 21, NeoForge, Gradle wrapper, standalone item/tab | Wider loader-version testing |
| Spline engine | Cubic Beziers, yaw handles, continuous tangent direction, slopes, bank data | Handle-length UI, curvature limits, better auto-heading tools |
| Grid/yaw | All requested grid modes, independent Y grid, all requested yaw modes, origin explicitly defined | Additional alignment tools |
| Tool | Place, preview, finish, select, move points, rotate heading, extend last end, cancel | More editing gestures, extend either end, committed undo/redo |
| Workshop | Native real settings, presets, lanes, width, surface, markings, snapping, placement elevation, apply/cancel/reset, delete confirmation | Rich material textures, precise typed numeric fields |
| Preview | Centerline, width, lanes, points, tangent direction, target, height guide, yaw HUD, invalid colors | Full server-budget validation in local preview; world-border/ownership feedback comes from server |
| Roads | Smooth rendered ribbon, shoulders, center/edge markings, lane counts 1/2/4/6/8 | Underside caps, ambient occlusion, material textures |
| Branches | Any parent parameter, exact attachment, stable graph junction, independent child, grid-aligned anchors, automatic nearby connections and interior curve intersections, cached crossing search, saved attachment offsets, trimmed shared surfaces, rounded corners, slope-draped markings and shoulders, acute-fork sizing | Dedicated merge UI, manual lane connections and signal rendering |
| Collision | Physical cached thin deck, slopes via vanilla stepping, client prediction + server authority | Fully smooth collision, steep-grade handling, third-party vehicle tests, pixel-exact edges |
| Persistence | Per-dimension SavedData, UUIDs, revisions, settings, graph, module parameters | Migration beyond schema 4, backup/recovery tools |
| Networking | Validated Creative/owner editing, revision conflicts, snapshots, deltas, rejection feedback | Tracking-chunk subscriptions, large-network streaming, multi-client validation |
| Performance | Worker geometry/preview preparation, queued atomic server edits, static GPU caches, bounded sections/shared upload budgets, chunk-area grouping, frustum/distance culling, LOD, collision sectors, no ticking block entities | City-scale frame-time benchmarks, per-segment rebuilds and memory caps; connected roads retain fixed tessellation to stabilize junction seams |
| Modules/tunnels | Editable spline-following Box/Arched/Circular shells; height/span; physical walls/ceiling; overpass undersides/guardrails; terrain-measured piers; snapshot/delta sync; cached rendering/collision | Automatic lighting/shadows, portal decoration, tunnel junction halls, bridge abutments/trusses, interchanges/roundabouts |
| Traffic | Right/left traffic, right-hand defaults, queued nearby conversion, parent/lane-child spline groups for 4/6/8 lanes, stable child IDs, bank-aware curves, lane direction, topology-derived arrows, stop bars/crosswalks, speed/turn/signal metadata | No traffic AI or Traffic Simulator adapter; its APIs have not been inspected or tested |
| Create | Optional future boundary; no required dependency | No Create integration implemented or claimed |

## Practical caveats

- Creative building only; there is no survival crafting or road-cost system.
- Terrain is never excavated. Hills/buildings may occlude a road if its spline runs through them.
- All new branch control points, including the anchor, use the selected grid. A coarse grid can leave no nearby valid connection: the preview turns red rather than moving the point off-grid.
- Connected attachment positions are fixed until the dependent connection is removed. An edit that would detach a junction is rejected in full.
- Preview is an overlay of your draft. Existing roads remain authoritative until the server accepts the edit. Rejected drafts remain available to cancel or retry.
- Collision uses 0.5-block cells and a thin slab per cell. Moderate grades are intended. Edge footprints are approximate, under-deck access is preserved, and external vehicle behavior is not guaranteed.
- Connected junctions use a local polygon union and trim incoming ribbons. Edge markings follow the shared outline; center and lane stripes stop before the overlapping core. Very tight bends, nearly coincident approaches, self-crossing roads and sharply different grades/banks still need more coverage. Junction material follows the first attached road. Automatic turn-arrow paint, white incoming stop bars and zebra crossings are implemented; dedicated turning-lane pavement and curvature repair remain future work.
- Road, junction and module meshes use sky/block light and flat colors. The Iris path supplies surface normals through the standard entity-cutout pipeline; vanilla retains the correctly lit/fogged road shader. Vertex-layout changes invalidate GPU meshes without clearing them between compatible main/shadow programs. Construction guides remain highlighted. See VALIDATION.md for the tested Iris/Complementary setup; other packs, ambient occlusion and rich material textures need follow-up work. Distant junction shadow aliasing was observed with the software graphics driver.
- Dimension snapshots load all roads. Road size limits protect individual requests but city-scale memory use still needs work.
- A selected road's placement-elevation offset does not shift its existing points. Move its control points to adjust existing elevations.
- Default shortcut text is shown in the HUD; actual bindings can be changed in Minecraft's Controls menu.

- Junctions are built only for explicit, complete graph attachments. Connect-enabled transverse crossings gain explicit graph nodes and shared meshes; overpasses and Connect-disabled crossings stay independent. Partial multiplayer snapshots wait for all referenced roads.
- Junction surface heights blend the attached profiles, with paint and shoulders draped over the same triangles. Abrupt grades and banking at an intersection remain experimental. Acute junction regions extend up to 128 blocks; nearly parallel or coincident roads still need dedicated merge geometry.
- The shared patch and clipped ribbons feed collision on both sides. Collision remains a half-block approximation.
- Shared junction geometry appears after branch/intersection acceptance; the construction draft remains a ribbon preview.

- Automatic connections act on newly placed or moved control points within 1.5 blocks horizontally / 0.6 vertically of an editable center spline. Same-height transverse crossings between control points now connect automatically; overpasses stay independent. Existing crossings are not connected just by loading a world or applying material settings. Parallel/coincident approaches, almost tangential touches and self-crossings are excluded. The Workshop Connect toggle is session-only.
- Schema 3 stores road-approach marking flags and module pier geometry, retaining attachment offsets, and loads schemas 1/2. Do not downgrade a world containing offset junctions to older mod builds. That was the schema/protocol used by 0.2.0/0.2.1; the current build writes schema 4 and uses protocol 7, preserving traffic side.

- Automatic crossings preserve all control points. Generated curve-intersection nodes can lie off-grid, without changing grid-snapped construction coordinates. The preview marks crossings; final shared meshes appear on acceptance. Up to 64 connections are allowed per request. All participants require edit permission.

## 0.2.0 details

- R → Details exposes Paint, Tunnel, Overpass and Lane group controls. Apply validates/saves settings and modules in one road edit; Cancel discards staged changes. Attach modules to a selected built road.
- Marking switches affect the selected road's approaches at all its junctions. Turn arrows follow connected exits; stop bars cover incoming lanes only and precede the crosswalk. Short arms and crowded links omit paint when there is insufficient room. Traffic control and lane-level navigation are not simulated.
- Wide-road children are constrained offset curves driven by one parent. IDs derive from the saved parent UUID/lane index. Children do not independently split, merge, or edit individual points yet. Road groups render as one surface.
- Tunnel profiles have conservative shell collision with open bores. Overpasses add physical guardrails and an underside slab. Shell/rail collision is an AABB approximation and needs more coverage on tight curves, banking and steep grades. Shells and guardrails do not automatically open at junction mouths; adjust module spans accordingly.
- Tunnel height is measured at the crown; clearance decreases toward curved side walls. Tunnels never excavate terrain. Modules do not add world blocks, ticking entities, automatic lights or lightmap shadows. Support bases are measured in loaded chunks on road/module edits; later terrain edits require reapplying the module. Supports up to 128 blocks tall are supported. Columns overlapping another road's collision are omitted.
- Three tunnel profiles are selectable. Previously stored future tunnel-style metadata is retained but unsupported profiles remain unrendered.

## 0.2.2-dev-iv1 optional IV adapter

- The published Immersive Vehicles 1.21.1 / 24.0.0 wrapper sees cached overlay collision through optional common-side mixins. No client classes, required IV dependency, terrain blocks, ticking collision entities or custom vehicle movement are added.
- Tested IV queries cover flat/sloped deck contact, motion clamping, overlap offsets, road creation/deletion after air caching, and solid/unbreakable synthetic contacts without changing native block classification.
- This does not add IV lane-following, traffic AI, tyre material mappings or a continuous smooth vehicle contact solver. Full content-pack vehicle driving, trailers, suspension, high-speed tunneling, banked/tight curves and multiplayer prediction remain unverified.
- Roads retain the existing half-block collision raster; shells/rails retain conservative AABB collision. Existing limitations above still apply. Install this development build on both clients and server.

## 0.2.3-dev1 traffic and performance limits

- Default new roads use right-hand traffic. Missing legacy traffic metadata loads as left-hand; users explicitly convert existing roads through Details → Traffic. One-way lane direction and geometric spline anchors are preserved.
- Nearby conversion uses a fixed request-position 3D radius and changes entire qualifying splines, not just the portion within the radius. Up to eight roads commit per batch; cancellation retains completed batches. Operators can edit others' roads; non-operators cannot.
- Normal packets use background preparation and main-thread atomic network/collision commits. A player can have one pending operation; each dimension executes one at a time with up to eight waiting requests. Conflicting snapshots retry up to three times. Legacy direct programmatic edits and initial saved-data loading can still refresh synchronously.
- GPU uploads have a shared soft 2 ms / 2,048-quad frame budget, including relighting and shader passes. Sections cap at 512 quads; one individual operation may exceed the time target. Replacement buffers appear after preparation; old buffers remain while possible. There is no frame-time guarantee or measured user-modpack FPS improvement.
- Work is incremental by affected roads/junctions/modules, not individual control-point segments. Collision-sector snapshots still allocate/copy maps; memory caps and global distance eviction remain future work. Smaller sections can increase draw calls. Connected ribbons keep fixed-detail seams.
- Graphical checks covered a small two-road intersection, the Traffic menu, real bulk conversion packets and queued deletion, with and without Complementary. They do not establish large-city, multi-client, high-speed vehicle, arbitrary-shader or all-module performance.
