# Automatic Create level crossings — 2.3.1-dev2

Minecraft 1.21.1 / Java 21 / NeoForge build target 21.1.248. Install the same Roads JAR on clients and server. Create remains optional. This patch continues 2.3.1-dev1; existing anchors, paint, parking, overpasses, lights and tools are retained.

## Installation and use

1. Back up the world and replace the old Roads JAR, leaving one Roads version. Use matching Roads builds on all clients and the server.
2. To enable automatic crossings, install a compatible Create runtime. The inspected and server-tested release is Create 6.0.10 (official Maven 6.0.10-280). Install Create's normal required runtime dependencies for your distribution. Roads does not bundle Create.
3. Draw a road and build standard Create track across it, or build the track first and then the road. Straight and curved track paths are read from Create's actual server railway graph. Connected graph edges are followed across the road so internal track nodes do not truncate wide crossings.
4. Align the road's asphalt surface and the track's base elevation. Roads normally render 0.0625 block above their control-point elevation. The detection tolerance is 0.2 block between the road surface and the track base. There must be a transverse centerline intersection: nearby parallel track is not a crossing.
5. Crossing infill and outer approach panels appear automatically after the graph refresh and background geometry job. No Paint Roller action or separate crossing block is required. At busy networks this can take longer than a few ticks; do not expect an immediate per-frame response.
6. Editing/removing the road or track recalculates the panels. Elevated decks do not acquire panels from tracks underneath them. Existing paint is covered by the infill, retained in saved data, and exposed again when the crossing disappears.

The generated gray infill approaches the standard rail head and leaves recessed wheel channels. It is overlay geometry with server-authoritative raster collision. Track blocks, train navigation, road control points and terrain are not replaced. Trains and roads do not become one navigation graph. Gates, flashing signals, automatic road traffic control and train detection are not part of this release.

## Building and testing

Use Java 21, then `./gradlew build --max-workers=1 -Dorg.gradle.parallel=false` (Windows: `gradlew.bat`). The normal output is `build/libs/create_roads-2.3.1-dev2.jar`. Run `./gradlew runGameTestServer` for the stock dedicated tests.

The existing Gradle configuration is preserved. For optional Create QA, provide the full normal Create runtime JAR (including its normal nested dependencies) using `-PcreateTestJar=/absolute/path/create.jar`; for example `./gradlew runGameTestServer -PcreateTestJar=/absolute/path/create.jar`. This only adds a local runtime test dependency. It does not create a required dependency or bundle Create in the Roads JAR. When Create is absent, the three integration GameTests explicitly exit successfully without exercising Create; pure geometry tests and all other applicable regressions still run.

The production server QA agent source in `tools/youer-qa` only enables NeoForge GameTest registration/summary on Youer. It is a test tool, not a mod runtime requirement, and is excluded from the shipped JAR. See CROSSING_WIDTH_FIX.md for actual results and environment-specific build details.

## Persistence and migration

Writes save schema 16 and network protocol 19; previous supported schemas, including 2.3.0-dev1/schema 15, remain readable. No manual road conversion is needed. Back up before upgrading; downgrade after saving with the new schema is unsupported. Client/server Roads versions must match.

Automatic crossing modules use a stable identity derived from their parent road. They persist and synchronize through the existing module system, with no Create classes in saved road data or common signatures. They are regenerated from local track geometry rather than copied by Wand export/import, selection groups or template placement. They are excluded from authored undo snapshots so a background rail update does not invalidate ordinary paint undo. Road removal removes orphaned derived panels.

When Create is absent, saved derived panels are removed on the next automatic refresh while authored roads/decorations stay intact. If Create is present but its reflection signatures are unsupported, the adapter logs a warning and retains the last committed saved geometry. Restore a supported Create version to resume automatic updates.

## Performance and limits

Railway sampling runs on the server thread in bounded steps of up to 64 visited graph nodes and 512 sampled positions per tick. Worker threads receive immutable positions only. Spatial indexing filters nearby paths, curve sampling is approximately half a block, duplicate reverse graph edges are removed, and mesh bands are partitioned before triangulation. Shared junction panels have one owner. Geometry caches and the ordinary chunk render/collision paths are reused.

Idle worlds skip per-road signature construction when the road epoch and track revision are unchanged. Candidate road checks are coalesced every 10 ticks. User editing jobs take priority; automatic worker results commit atomically on the main thread only if their captured network epoch still matches. Closing an editor does not cancel this derived update.

This is bounded processing, not a measured FPS or latency guarantee. Entering a graph still shallow-copies its node collection; railway changes can trigger a network-wide scan. Applying a complete geometry/collision snapshot still has main-thread cost. Huge crossing workloads remain resource-limited: a module stores at most 1024 rail samples and 60,000 encoded characters. An over-limit derivation logs a failure and retains the previous committed geometry; split very large roads into shorter spline segments. Worker failure retries on a subsequent road/track change, not every tick.

Supported discovery is standard-gauge track, with upward normals (Y >= 0.98), rail slope at a centerline crossing <= 0.08, and graph edges no longer than 2048 blocks. Inter-dimensional/portal edges, nonstandard gauges and sharply banked/steep track are skipped. Exact parallel contact and mere near-misses are skipped. Shallow transverse angles are supported but may produce long crossing areas. Automatic panels do not excavate terrain, remove plants, move anchors, adjust track height or compensate for a badly aligned track bed.

Collision uses the existing conservative half-block raster, not continuous wheel/rail physics. Native appearance, actual train traversal, arbitrary Create add-ons, shaders, IV vehicles and the user's complete mod/plugin pack require in-game testing. Very short steep road-junction seams documented in earlier versions remain outside this crossing update.

## Inspected primary sources

- Create's NeoForge 1.21.1 dependency guide: https://wiki.createmod.net/developers/depend-on-create/neoforge-1.21.1
- Actual inspected/tested runtime: https://maven.createmod.net/com/simibubi/create/create-1.21.1/6.0.10-280/create-1.21.1-6.0.10-280.jar
- Create source repository: https://github.com/Creators-of-Create/Create (TrackGraph, TrackEdge, TrackNodeLocation, TrackBlock, TrackBlockEntity, BezierConnection).

Reflection signatures were checked against the actual 6.0.10-280 release bytecode; a newer development branch alone was not used as proof of runtime compatibility. No Create, Youer, Minecraft or proprietary third-party assets are redistributed in this source release.
