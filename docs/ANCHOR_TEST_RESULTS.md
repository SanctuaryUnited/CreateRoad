# Anchor rewrite test results — 2026-10-18

Build: **0.4.0-dev1+anchors.1**, Java 21.0.9, Minecraft 1.21.1, NeoForge compile target **21.1.248**, schema **9**, protocol **12**. The original source checkpoint was preserved. This is an extension of the existing project, not a replacement of the Paint Roller/network/module engine.

## Results

| Check | Actual result |
| --- | --- |
| `build runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar` | BUILD SUCCESSFUL; 172 unit tests, zero failures/errors/skips; all 47 required dedicated GameTests passed with IV installed. |
| Gradle `verifyModArchive`, included in `check` | Passed: all ZIP entry CRCs, anchor resources and nested JTS present, no native QA classes. |
| Exact Youer e3158632 / bundled NeoForge 21.1.252 + IV 24.0.0 | Normal startup without QA agent passed. Final packaged JAR: all 47 required GameTests passed with the opt-in registration/logging agent, server exit 0. No user plugins installed. |
| Native Minecraft client / vanilla rendering | Automated controller/UI/network fixture PASSED, including normal player join, Overworld → Nether → Overworld snapshots. Captures inspected. |
| Dedicated save/load | Anchor/sloped profiles, junction overrides, graph connections, exact legacy conversion and existing module persistence covered by unit and server tests. This is synthetic test data, not a conversion of the user's live world. |
| CPU mesh fixtures | Completed with checksum 864660; timings and scope in PERFORMANCE.md. |

The final JAR is **3,541,523 bytes**, SHA-256 **`dcac3eda2872d12e0a72f974e6c39ba68779db7c40278d85c7163490433ba8a9`**. Native-client compiled production classes were compared byte-for-byte with this tested packaged JAR; no differences. External Minecraft/Youer/IV binaries and host-only Java tooling are not shipped.

## New regression coverage

- Defaults: 3.5-block lanes, 1.0-block shoulders per side, right-hand traffic, 15° yaw wrapping/grid cooperation.
- Explicit vertical easing: monotonic flat-ended climbs, exact endpoints, independent horizontal curves and unaffected flat neighbors.
- Lane child paths/directions for 1/2/4/6/8 lanes.
- Exact legacy cubic conversion, stable original ID, split decoration/stencil placement, persistence, and explicit rejection of unsupported ramp/group conversion.
- Actual placed anchor references, ownership validation and server-authoritative queued edits.
- Per-approach crosswalk/stop-line positions saved and committed, with unchanged physical pavement identity.
- Confirmed vegetation preview/clearing, terrain preservation, height-aware sampling and a canceled actual break event.
- Painted connected-road/shoulder collision independent of rendered asphalt color.
- Tight/folded crossing plus a grid-snapped child branch: reproduced a JTS topology exception before the fix, passes after repairing invalid zero-area marking faces. `fold-reproduction.log` intentionally records the original failing test; the final suite is green.

Existing movement-packet tests use a registered player and actual `ServerGamePacketListenerImpl`; the collision checks are not limited to FakePlayer movement. Existing world-query, slope, rail gap/deletion, tunnel, streetlight, floating support and optional IV wrapper contacts remain covered.

## Native fixture scope

The opt-in client fixture invokes actual AnchorController clicks, the Road Section and Intersection native widgets, and normal server payload handling. It builds flat and sloped sections, changes decoration side settings, checks generated modules, skips then confirms flower clearing while preserving a stone obstruction, edits slope tension, makes a crossing and child-lane branch, edits/synchronizes stop/crosswalk distances, then changes dimensions and returns to the same four roads and saved overrides.

`tools/native-qa/output/anchors.status` must begin with PASSED. A successful Gradle exit alone would not prove this, because the QA driver closes the game after either success or failure. Captures are in that directory; the slope image intentionally shows an uncleared flower and a stone obstruction from the safety fixture.

The stress fixture deliberately uses a reversed heading on its crossing. Extremely tight or folded curves can still produce overlapping pavement and crowded paint. The topology repair prevents the failed edit; it is not an automatic visual redesign of those curves. Adjust endpoint headings or separate anchors to avoid folding. Complex multi-branch junction appearance needs further visual refinement.

## Limits and unavailable tests

- No Complementary Reimagined/shader-enabled run for this update; existing rendering support is retained.
- No user's full plugin/mod pack, live dedicated multiplayer session, arbitrary IV content packs or complete vehicle driving/crash validation. Real IV wrapper/contact tests are narrower than that.
- Native client QA is an automated disposable integrated-world run using software OpenGL, not prolonged manual playtesting or FPS benchmarking. Nether generation caused a temporary server catch-up warning; no sustained-load performance certification is made.
- Japanese IME composition was not retested; prior committed Unicode/clipboard behavior is retained.
- No multi-anchor movement/group undo, full-network anchor conversion or conversion of active ramp/group/transition topology in this build.
- Collision remains conservative half-block raster/structural bounds. Read ANCHOR_REWRITE.md before converting existing worlds.

## Reproduce

Use Java 21 and the included Gradle wrapper:

```sh
./gradlew build
./gradlew runGameTestServer
./gradlew runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar
./gradlew meshBenchmark
./gradlew runClient -I tools/native-qa/anchors.gradle
```

Do not run the two server-test commands simultaneously. The optional IV JAR must be obtained separately. Native QA needs a display/OpenGL context and creates a disposable world. Exact Youer QA instructions are in `tools/youer-qa/README.md`. Build warnings include existing deprecated NeoForge event-bus APIs and Gradle 10 deprecations; compilation targets the pinned Java/Gradle/NeoForge versions.

Raw final logs and JUnit XML are under `docs/anchor-validation/`. Historical reports elsewhere retain their own older versions/results.
