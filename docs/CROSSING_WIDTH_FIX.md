# Create: Roads 2.3.1-dev2 — Full-width railway crossings

Bug-fix report, 2026-10-20. Continues the actual 2.3.1-dev1 source; original source ZIP retained.

## Reported issue and cause

Jonny's two in-game screenshots show straight crossing infill stopping partway across wide divided carriageways. The curved example also motivates checking complete sampled-curve coverage. Both uploaded images were inspected directly; their original Minecraft world and shader configuration were not loaded here.

The detector previously selected each Create railway graph edge only if that edge crossed the road centerline. An internal track node can divide a crossing into multiple edges. Only the edge containing the centerline survived, leaving its connected continuation over the remaining lanes without panels. This was an incomplete detection problem upstream of mesh clipping.

Two new regression tests failed on the unchanged dev1 source: full width across independently segmented straight edges and reversed angled edges. Both passed after the fix. The failed baseline XML/log are retained in docs/crossing-width-validation.

## Implemented fix

- Capture actual Create graph UUID/node identities alongside immutable rail geometry. These are discovery metadata only and do not enter world saves or network payloads.
- Seed a crossing from at-grade transverse centerline intersections, then follow connected graph edges inside the road's broad-phase envelope before clipping panels against the actual road surface.
- Preserve complete coverage across all lanes and visible shoulders, with no fixed two-lane panel width.
- Keep angled and sampled curved continuations. Independent graph node identities prevent coincident but disconnected live tracks from being treated as connected.
- Keep the grass median between separate carriageways open, and leave nearby disconnected or different-height tracks out of a crossing.
- Preserve existing panel/flangeway mesh generation, lane paint data, road geometry, traffic direction, terrain, track blocks and navigation. No new blocks, menus, gates or signals are introduced.

Geometry-only callers retain an endpoint-matching constructor for pure tests. The live Create adapter uses graph identities rather than guessing connections from proximity. All new graph traversal runs on immutable worker input; live Create objects are still sampled only on the server thread. Spatial querying and the existing module/mesh/collision caches remain in use. The added endpoint adjacency walk is linear in candidate endpoints plus visited continuations; no new per-road ticking is added. No measured FPS improvement is claimed.

## Final verification

| Check | Result |
| --- | --- |
| Java 21 compilation, Gradle build and archive checks | Passed |
| Full unit suite | **369 passed**, zero failures/errors/skipped |
| Stock NeoForge 21.1.248 + Create 6.0.10 | **All 68 required GameTests passed** |
| Stock NeoForge 21.1.248 without Create | All 68 required tests passed; three Create-dependent fixtures short-circuit |
| Exact Youer e3158632 / NeoForge 21.1.252 + Create 6.0.10 | **All 68 required GameTests passed** |
| Exact Youer without Create | All 68 required tests passed; three Create-dependent fixtures short-circuit |
| Youer normal startup, saved QA-world reopen, save/flush and clean shutdown, without QA agent | Passed with and without Create |
| Final archive | CRC including nested JTS passed; 271 shipped classes byte-identical to final compiler output |
| Native Minecraft client / exact uploaded scene / Complementary shaders / actual train traversal / IV | Not run for this patch |

Five new unit tests cover 2-, 4-, 6-, 8- and 10-lane road widths including shoulders, reversed angled edges, a sampled curved railway over two separated carriageways, graph-identity connection rules, grass-median preservation and rejection of unrelated tracks. These are real coverage assertions on generated panel polygons, not just checks that a mesh exists.

The new server integration fixture inserts a real Create TrackGraph with three connected standard TrackEdge segments across an eight-lane road, then waits for the production adapter/coordinator and asserts panel coverage at half-block intervals across all lanes and shoulders. This fixture exercises real Create graph APIs but does not construct a train. The existing actual straight track-block and BezierConnection fixtures remain and pass. The broader suite retains movement-packet/world-query collision, persistence, async edits, ownership, paint, parking, anchors and decoration regressions.

Production Youer testing uses a source-only agent solely to enable NeoForge GameTest registration and echo summaries. Separate normal runs use no agent. The QA setup has no extra Bukkit plugins and no IV runtime. Offline authentication/public-key-network warnings do not establish authenticated multiplayer compatibility. No test agent, Create, Youer or Minecraft runtime is bundled in the deliverables.

## Installation and existing worlds

Back up the world. Replace the old Roads JAR on the server and clients with **Create-Roads-2.3.1-dev2.jar**, leaving one installed Roads version. Restart the server: the automatic railway snapshot is rebuilt and existing derived crossings are recalculated. No road deletion or manual reconstruction is required by the fix.

Minecraft 1.21.1 / Java 21 / NeoForge build target **21.1.248** stay unchanged. Create remains optional; the inspected/tested runtime is Create **6.0.10-280**, with its normal nested dependencies. Exact Youer target: **1.21.1-e3158632**, dated 2026-09-28T08:27:33Z, bundled NeoForge **21.1.252**, official build 920. This does not certify arbitrary later versions or the user's complete mod/plugin pack.

World schema **16** and network protocol **19** are unchanged from dev1. Existing supported world data, road IDs, derived crossing IDs, paint and decorations are preserved. There is no new data migration. Use matching Roads builds for consistent behavior. Backups remain the rollback path.

To retest the reported scene: reopen the divided-highway crossing; check the panels reach both outer road edges including shoulders on each carriageway, the median remains uncovered, and rails/flangeways remain exposed. Repeat at the curved crossing. Test both vanilla and your shader setup, then drive/walk over the full width and run a Create train through it. The automated results above do not substitute for that visual/gameplay review.

## Build and evidence

Use Java 21: `./gradlew build --max-workers=1 -Dorg.gradle.parallel=false` (Windows: `gradlew.bat`). Output: `build/libs/create_roads-2.3.1-dev2.jar`. Server tests: `./gradlew runGameTestServer`; add `-PcreateTestJar=/absolute/path/create.jar` to exercise Create fixtures with a full compatible runtime. Normal compilation does not require Create.

This executor used the exact cached NeoForge 21.1.248 compiled artifact and corresponding sources, merging their entries locally after discovering the cached combined artifact was damaged. The compiled Minecraft/NeoForge classes were retained from that exact pinned artifact. Gradle skipped `createMinecraftArtifacts`/`downloadAssets` for this environment only; no target-version change or dependency workaround is introduced into the user's Gradle configuration.

Current evidence is in docs/crossing-width-validation: baseline failing tests, final unit XML, stock/Youer logs, runtime/input hashes, source change list and archive checks. Older crossing/phase reports are historical and do not replace this patch's test matrix.

JAR SHA-256: `684ba270ba03abd7f968c9aef9de80b04455cca42ebad217299b9e8ebd7c78a1` (7,934,827 bytes).

## Remaining limits

Native captures could not be produced: the graphics setup could not install its display packages because the package server returned HTTP 503. Neither this patch nor the earlier concept image establishes actual shader visuals. The uploaded screenshots remain the observed user evidence; no generated illustration is presented as a game capture.

Existing standard-gauge, at-grade alignment, maximum rail-grade/edge-length, data-size and conservative collision-raster limits from AUTOMATIC_CROSSINGS.md remain. Large connected railway areas can reach the existing 1024-sample / 60,000-character per-road crossing cap; an over-limit transaction retains prior geometry and logs the failure. Gates, signals, traffic AI, real IV certification, continuous tire physics and the earlier short steep road-junction seam remain outside this fix.
