# Validation record — Create: Roads 0.1.4

Recorded 2026-10-15. Minecraft 1.21.1, NeoForge **21.1.248**, Java 21.0.12.1, ModDevGradle 2.0.148 and Gradle 9.2.1. Official Mojang / NeoForm `1.21.1-20240808.144430` mappings. JTS Core 1.20.0 is bundled with Jar-in-Jar and supplied through the supported additional development runtime classpath.

## Automated checks

- Gradle compilation, resource processing and build succeeded on 21.1.248.
- **48 unit tests passed:** 9 geometry, 4 persistence, 13 junction-mesh, 9 connection and 13 crossing tests.
- **9 required dedicated-server GameTests passed**, with the production mod, packet handler and entity collision mixin loaded. The test server shut down cleanly.
- The packaged loader minimum is 21.1.248, mod version is 0.1.4 and packet protocol is 5.

## Crossing regression coverage

- Straight interior/interior intersections create exact graph attachments while preserving both splines and revising each participant once.
- A curved cubic can cross a second spline twice; both crossings are found and refined against the actual curve.
- Separate elevations, nearby non-crossing ribbons, parallel/coincident roads and tangential touches remain independent.
- Small height differences create bounded attachment offsets and a shared deck.
- Sample/segment-boundary hits, existing point joins and existing interior intersections are deduplicated.
- Four-way junction asphalt has no duplicate projected area, corner infill exists, and paint opens through the intersection core.
- Intersection graph data round-trips, reloads its geometry/collision, and does not create additional nodes on load.
- Large negative world coordinates, cache updates/removal, self-exclusion and the 64-crossing edit limit are covered.

## Connection regression coverage

- An on-grid child connects to an off-grid parent through a bounded attachment offset, without changing either road's control points or the parent's samples.
- Newly placed or moved points snap on the server; unchanged legacy points retain their coordinates. Grids 0.5, 1, 2, 4 and 8 are covered; free placement remains available.
- Nearby search excludes the same road, unauthorized candidates, distant centerlines and different elevations.
- Stale revisions and malformed connection parameters reject the whole plan without mutating inputs.
- Both endpoints can connect to one parent, with a single revision increment for that parent.
- Disabling automatic connections leaves nearby roads separate.
- Schema-2 offset junctions and connection payloads round-trip; restored networks rebuild their mesh and collision.
- Schema-1 junctions without offset fields still load and regenerate their original connections.

The existing junction regressions also cover non-overlapping asphalt, rounded corner fill, opened branch mouths, interrupted centerlines, sloped paint/shoulder alignment, steep approach coverage, acute forks, world-border coordinates, partial snapshots, neighboring hill junctions, cache invalidation, widening and deletion.

## Dedicated-server tests

1. A FakePlayer lands on an elevated deck; terrain underneath remains air.
2. A FakePlayer lands on a slope, walks uphill using ordinary movement increments and passes through open space beneath the thin deck.
3. A FakePlayer lands on rounded corner infill outside both original road ribbons.
4. An actual CREATE request through `RoadServer.handle` snaps a new road, connects its first point to an off-grid parent, persists the offset graph and provides physical collision for a FakePlayer. The parent curve remains unchanged.
5. An actual request to connect to another owner's road is rejected without creating a child, revising the parent or leaving an orphan junction.

6. A CREATE request with endpoints on opposite sides of an existing road automatically connects both segment interiors, persists their graph, and supports a FakePlayer on rounded corner infill outside both original ribbons.
7. An enabled crossing above another road remains an independent overpass.
8. Connect Off accepts a same-height crossing without a junction.
9. An unauthorized interior crossing rejects the whole edit without revising the parent or leaving graph fragments.

These tests execute production server code and real `Entity.move`. They do not test external vehicle physics or a remote multiplayer client.

## Graphical checks

The following lighting and branching checks were performed for 0.1.3 and are retained as historical validation. The 0.1.4 intersection check is recorded separately below.

A Minecraft 1.21.1 / NeoForge 21.1.248 client ran with Mesa software OpenGL in a virtual display. The custom shader compiled and rendered the road ribbons, paint and shared junctions.

- Built a new road between two existing splines using the actual tool, preview and Enter submission. The resulting shared surfaces rendered correctly. Reading the saved schema-2 network confirmed that the new control points use block-center X/Z coordinates and integer Y values, while the original off-grid parent coordinates remain unchanged.
- Used explicit B branch mode, grid-aligned anchor placement and Enter submission in a second tool interaction.
- Exercised the Workshop connection toggle: Cancel retained On, Apply retained Off, and Reset plus Apply restored On.
- Captured the same camera at noon, midnight and midnight after adding a glowstone block. Asphalt and markings darken at night and brighten locally when the block light changes, with no road edit. In this scene the mean RGB value of the sampled asphalt pixels at midnight was about 37% of its noon value; over 6,000 road pixels brightened after adding the light. These image measurements describe this test scene, not a general lighting benchmark.
- The comparison image is `docs/lighting-and-connections.png`; its source captures are also included. Earlier sloped/acute junction screenshots are historical captures from 0.1.2 on NeoForge 21.1.259.
- A separate pure-geometry check confirmed that a minimum-width, two-block road still gets shared infill across the gap at the maximum 1.5-block connection offset.

## 0.1.4 graphical intersection check

A Minecraft 1.21.1 / NeoForge 21.1.248 client ran with Mesa software OpenGL. Using the actual Road Spline Tool, a first point was placed at (-23.5, 65, 0.5) and a second point at (24.5, 65, 0.5), across an existing north/south road. The HUD reported INTERSECTION × 1 before submission. Enter created a trimmed four-way deck with rounded corners, continuous exterior edges and center markings interrupted through its core.

After saving and quitting, reading the actual world data confirmed two roads with their original grid-aligned endpoints and one INTERSECTION node, attached at segment 0 / t = 0.5 on both roads. No control point was inserted or moved at the crossing. This was an integrated-server tool test; separate dedicated-server behavior is covered by the GameTests above.

The visual test found that cutout grass overwrote the earlier preview pass. Construction overlays were moved after translucent terrain, and the custom HUD now respects F1. The final graphical recheck showed the complete draft width, lane/center guides, target marker and cyan intersection square over grass, with INTERSECTION × 1 in the HUD. Canceling that second draft left the two saved roads and their single junction unchanged. F1 hid both editing guides and the custom HUD, and the previously saved four-way intersection rendered correctly after reopening the world. Captures are `docs/automatic-intersection-in-game.png` and `docs/automatic-intersection-preview.png`.

## Practical limits

Collision remains a thin, stepped approximation in 0.5-block cells. Automatic connections operate at new/moved control points, with a 1.5-block horizontal and 0.6-block vertical threshold; transverse centerline crossings between control points connect when Connect is enabled. Overpasses, parallel/coincident approaches, almost tangential touches and self-crossings remain independent. Historical crossings are not connected simply by loading a world or applying material settings. Coarse grids can leave no nearby branch anchor. The Workshop connection toggle is a client-session preference.

No two-client multiplayer session, FPS benchmark, shader-pack compatibility run, city-scale stress test or third-party vehicle test was performed. Ambient occlusion, material textures and fully smooth collision remain future work. Light changes are polled for a bounded number of visible sections, so large visible networks can take longer to relight.

## Build environment

The host originally provided Java 17, so JDK 21 was installed for the build. NeoForm Runtime cannot discover its executable using `ProcessHandle.info().command()` here; a temporary build-only Java agent supplies `java.home/bin/java` to that preparation tool. It is not included in the source project or mod JAR and is not a runtime dependency. Normal machines use `./gradlew build` with JDK 21.

The environment emits nonfatal external authentication-key lookup and missing-audio-device errors during development runs. Gradle reports a future Gradle-10 deprecation notice; the project pins Gradle 9.2.1. Client event-bus annotations produce deprecation warnings on the current loader and still register correctly.
