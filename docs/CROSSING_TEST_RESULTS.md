# Create: Roads 2.3.1-dev1 — Automatic Create crossings

Implementation and validation report — 2026-10-20.

## Result and scope

Continued the actual 2.3.0-dev1 source in a separate working copy. The original source ZIP is preserved. Added functioning optional Create standard-track level crossings: detection from real server railway graphs, curved-track sampling, road-clipped crossing mesh, server collision, persistence and ordinary module synchronization. Existing anchors, lane paint, parking, overpasses, barriers, guardrails, lights, tools and controls remain.

When a standard Create track centerline crosses a road centerline at grade, the server derives rubber-style infill, outer approaches and recessed wheel channels. Either construction order works. Moving the road out of alignment or removing the track removes the panels after the queued refresh. The track and road navigation graphs remain distinct. There is no terrain replacement, anchor movement or track block replacement.

Create is optional. Its actual release 6.0.10-280 was inspected with release bytecode and exercised with its nested normal dependencies (Registrate, Flywheel and Ponder). No Create runtime is distributed here. Unsupported API signatures disable discovery and log a warning; absence removes derived crossing panels while preserving authored roads/decorations.

## Final verification

| Check | Actual result |
| --- | --- |
| Java 21 compilation, Gradle build and distributable archive checks | Passed |
| Unit tests, no Create required | **364 passed; 0 failures, 0 errors, 0 skipped** |
| Stock dedicated NeoForge 21.1.248 + Create 6.0.10 | **All 67 required GameTests passed**, including both real Create crossing fixtures |
| Stock dedicated NeoForge 21.1.248 without Create | All 67 required tests passed; the two Create fixtures intentionally short-circuit when Create is absent |
| Exact Youer 1.21.1-e3158632 / bundled NeoForge 21.1.252 + Create 6.0.10 | **All 67 required GameTests passed**, including both actual Create crossing fixtures; normal test shutdown exit 0 |
| Exact Youer without Create | All 67 required tests passed; two Create fixtures short-circuit; normal test shutdown exit 0 |
| Exact Youer, no QA agent, with and without Create | Saved QA-world reopen, startup to Done, save/flush and clean shutdown passed |
| Final archive integrity | All entries and nested JTS archive pass CRC; 270 shipped classes byte-identical to final compiler output |
| Native client/shaders/authenticated remote join and dimension round-trip | Not run for this update |
| Actual train traversal, IV vehicles, full user mod/plugin pack | Not run for this update |

The server test suite retains existing real movement-packet, world-query, ownership, anchors/branches, async job, paint, parking and Phase 3 decoration regressions. With Create absent, a successful integration-fixture guard is not evidence of Create behavior. With Create installed, both fixtures actually place registered `create:track` blocks and wait for the production automatic coordinator.

The straight-track fixture verifies crossing generation on a pre-existing road, no panel on a deck eight blocks above, nonempty mesh and collision, actual world collision queries, NBT save/load, preservation of road points/paint, removal when the road is raised, regeneration when its grade is restored and cleanup when track blocks are removed. The curved fixture creates actual Create BezierConnection/TrackBlockEntity connections and then builds a road through the curved span between endpoint blocks; sampled geometry must have more than two points.

Twelve new pure tests cover stable module identities, straight/angled/shallow crossings, native block-center and boundary-contact coordinates, height/near-miss/parallel rejection, sampled curves and multiple tracks, NBT, raised infill and wheel channels, collision, non-overlapping adjacent panel area, far-world positions, removal, derived-data-safe undo/export, input limits and stacked decks.

An initial actual Create run exposed JTS `Overlay input is mixed-dimension` failures on polygon/line boundary contact. The mesh now extracts polygonal area before subsequent overlays. That initial failed log is retained alongside the final passing evidence. Compilation alone was never used as proof of runtime behavior.

## Runtime identities and QA method

- Minecraft 1.21.1 / Java 21.0.9 / Gradle 9.2.1 / compile target NeoForge 21.1.248 remains pinned.
- Youer official build 920 / commit e3158632 / version 1.21.1-e3158632 (2026-09-28T08:27:33Z), bundled NeoForge 21.1.252. No extra Bukkit plugins and no IV runtime installed.
- Youer downloaded archive SHA-256: `3a5d26646cd2ebbbd9f5d257603640f383720e811907c36c3d809cadf7106873`.
- Create 6.0.10-280 runtime SHA-256: `192c7b0be13f523dcec9a7a2393bbc2614c3c9bd3edb1f7720a97bcd4f0b87a7`.
- Final Roads JAR SHA-256: `12ad7ae019dec94f946a7e433a12506b0b9761f73e410cd67ee888b38749bf5f`; 7,929,190 bytes.

Production Youer GameTests used the retained source-only QA agent to enable NeoForge registration and echo summaries. It does not alter movement, collision or mod logic. Separate agent-free runs check normal startup. Tests ran in disposable local flat QA worlds with offline authentication; expected external Mojang public-key/network warnings do not establish authenticated client connectivity. No test runtime, QA agent or driver is bundled in the mod JAR.

The executor's NeoForm process-command lookup could not generate Minecraft artifacts, so this environment reused already cached generated artifacts for the exact same pinned NeoForge 21.1.248 and asset properties, excluding only `createMinecraftArtifacts` and `downloadAssets` during Gradle invocation. No Minecraft/NeoForge target change or rewritten user build configuration was used. The supplied project retains its standard Gradle build and Java toolchain configuration.

Evidence is included in `docs/crossing-validation`: unit XML, final stock/Youer logs, initial failed Create log, archive verification, runtime/input hashes, changed-file hashes and the disposable-server monitor. Previous phase reports are historical and do not certify this release's client visuals.

## Performance findings

Discovery samples live Create objects only on the main thread, up to 64 graph nodes and 512 positions per tick. Immutable paths go to workers. Spatial indexing filters rail candidates, reverse edges are deduplicated and unchanged rail snapshots do not advance the geometry revision. Idle road epochs avoid rebuilding per-road signatures. Refresh decisions coalesce every ten ticks and wait for ordinary user edit jobs.

Mesh/collision generation runs through the existing geometry worker/cache infrastructure; results publish on the server thread only after an epoch guard verifies no intervening edit. Crossing bands subtract consumed panel area and wheel-channel masks. Shared junction decks have a single module owner. No per-panel block entities or per-road tick loops are added. Closing the editor has no cancellation effect on derived jobs.

No controlled frame-time/network-size benchmark or FPS improvement is claimed. Graph entry still shallow-copies node collections, railway edits can scan the network, and installing geometry/collision snapshots can have main-thread cost. Workers are bounded by data validation rather than a hard elapsed-time guarantee. At most 1024 samples / 60,000 encoded characters are stored per road crossing module. Over-limit/error transactions retain the previous committed geometry and log failure; a later road/track change triggers reconsideration.

## Installation, migration and building

Back up the world, replace the old Roads JAR with `Create-Roads-2.3.1-dev1.jar`, leave one installed Roads version, and use the same build on every client and the server. Keep Minecraft 1.21.1 / Java 21. Create is only needed to discover new railway crossings. Align standard track base and road surface within 0.2 block and make their centerlines cross. No Roller placement is necessary. Detailed alignment and limitations: AUTOMATIC_CROSSINGS.md.

Save schema is 16 and protocol is 19. Previous supported schemas, including 2.3.0-dev1/schema 15, remain readable; no manual conversion is required. Derived modules persist under stable road-based UUIDs. Undo history and Wand/template exports exclude derived railway data, which regenerates from tracks at the destination. Backups are necessary for rollback; downgrade after saving schema 16 is unsupported.

Build normally with Java 21: `./gradlew build --max-workers=1 -Dorg.gradle.parallel=false` (Windows `gradlew.bat`). Output: `build/libs/create_roads-2.3.1-dev1.jar`. Tests: `./gradlew runGameTestServer`. Optional real Create QA adds `-PcreateTestJar=/absolute/path/create.jar`; no external Create installation is required for normal compilation.

## Remaining limits

- No gates, warning lights, train detection, traffic AI or automated collision avoidance.
- Standard-gauge, near-upright, flat/shallow tracks only. Nonstandard gauges, portal edges, banked track and graph edges longer than 2048 blocks are skipped; crossing rail grade above 0.08 is skipped. Arbitrary add-ons are unverified.
- Genuine transverse centerline crossings only; parallel contact/nearby track does not trigger panels. Bad road/track elevation alignment is not auto-corrected.
- Existing conservative half-block collision raster remains; continuous tire physics and actual train passage are unverified.
- Native rendering/shader appearance and remote join/dimension behavior require in-game review. Server mesh/collision assertions do not certify visuals.
- Full user plugins, real IV vehicles and other Create versions are not certified.
- Earlier very short steep road-junction seams and the future tunnel revamp remain outside this scope.

Primary API sources and the exact tested release URL are listed in AUTOMATIC_CROSSINGS.md. No proprietary font or external mod/server binaries are added to the deliverables.
