# Create: Roads 2.3.1-dev4 — Island edges and guardrail seams

Continues the complete 2.3.1-dev3 project; the original is preserved. Minecraft 1.21.1, Java 21 and NeoForge build target 21.1.248 are unchanged. Save schema 16 / protocol 19 remain unchanged. Create and Immersive Vehicles remain optional.

## Implemented

- Junction replacement surfaces clip participating arm faces against the complete merged footprint, after the existing per-arm elevation guard. Source shoulder triangles outside that arm's sampled footprint can no longer remain on top of the replacement surface. Existing grade separation and ramp partition tests are retained.
- Matching visible solid edge markings use the shared curved lane perimeter even when their defaults were explicitly saved in the Roller. The chosen color and stripe width are retained. Shared perimeter generation follows interior island rings as well as outer curves. Different/hidden/dashed or otherwise independently styled boundaries retain their separate authored path; this patch does not force them to match.
- Matching lane-color continuation clears original interior paint without deleting the shared exterior shoulder line. Intentional junction artwork clearance remains in effect.
- Closed decoration runs share one miter frame at the last/first vertex, removing the closing offset/notch. Closed-loop posts are distributed around the full run rather than leaving a short remainder at the seam. Post geometry keeps its full longitudinal thickness at a subdivision boundary. Retained original posts are checked against their original spacing, not the redistributed loop spacing.
- Inherits dev3's matched-style exterior routing and clipping, including its curved ramp fix. Authored gaps, styles, modules, identities and topology remain intact. No new guardrails are automatically added.

## Regressions and validation

| Check | Result |
| --- | --- |
| Full unit suite | 379 tests passed, no failures/errors/skips |
| Dedicated NeoForge 21.1.248 GameTests, Create absent | 69 required tests passed |
| Dedicated NeoForge 21.1.248 GameTests, Create 6.0.10-280 installed | 69 required tests passed |
| Gradle build and archive verification | Passed |
| Archive CRC and shipped-class parity with final compiler output | Passed |
| Exact Youer build, native client/shaders, actual IV gameplay | Not re-tested for this patch |

The six added unit tests cover explicit/default solid-style equivalence, matching lane colors preserving perimeter paint, removal of a residual shoulder face beneath the merged surface, shoulder-band limits/continuity and a closed decoration frame seam. Baseline regressions reproduced lost curved paint (about 1.19368 square blocks in the fixture), mismatched closing frames, and the surviving arm-face clipping contract. These fixtures establish the code defects; they are not a recreation of Jonny's exact world or screenshots. An early area-only ramp partition assertion hit JTS's mixed-dimensional union path on zero-area window-edge contacts. The test now excludes those line/point contacts while retaining its original area/duplicate-layer assertions; production partition logic was not relaxed.

The optional Create GameTests exercise actual Create graph/track APIs when Create is installed. Optional dependency fixtures can return early when their dependency is absent; IV was not installed for this QA run. The tested Create runtime is not bundled.

The previous exact Youer runtime was unavailable in the refreshed environment. Its official artifact download returned HTTP 401; no Youer verification is claimed for this patch. The documented compatibility target remains Youer 1.21.1-e3158632 / bundled NeoForge 21.1.252. Native client, Complementary shaders, authenticated remote joining/dimension travel, the full user mod/plugin pack and real IV vehicles were not exercised here.

The user independently confirmed ordinary walking and IV slope collision work after removing Lithium. That report is carried forward as user testing of the earlier installed build, not new dev4 verification. Lithium compatibility is still unresolved. This patch adds no blanket movement/anti-flight bypass or new vehicle integration.

## Install and review

Back up the world. Replace the Roads JAR on both the client and server with Create-Roads-2.3.1-dev4.jar; keep only one Roads JAR installed and restart. Existing roads regenerate cached geometry. No road deletion or manual data migration is required. Continue leaving Lithium removed for the working setup.

Revisit both reported scenes: inspect the island nose for residual tan wedges, follow the white line around the island and the long curved shoulder, and inspect rail seams/post spacing. Test with and without your shaders. Confirm intentional gaps and mismatched styles still remain separate, and walk/drive the road after rebuilding. Exact screenshot acceptance remains an in-game review item. Very short steep junction seams, a full tunnel revamp and Lithium integration remain separate outstanding work. Open-junction post placement retains dev3's spacing/suppression rules; only closed-loop spacing is redistributed here.

## Build

Use Java 21: ./gradlew build --max-workers=1 -Dorg.gradle.parallel=false (Windows: gradlew.bat). Output: build/libs/create_roads-2.3.1-dev4.jar. Run ./gradlew runGameTestServer for server fixtures; add -PcreateTestJar=/absolute/path/create.jar for optional real Create tests.

This executor rebuilt the official NeoForge 21.1.248 development artifacts. Its restricted process metadata required an external build-tool-only agent to supply the Java executable path to NeoForm Runtime; that helper is outside this project and not shipped. Final compilation/tests/server runs use no such agent and reuse the generated artifacts. The source project's Gradle dependencies/configuration remain standard. Compiler output includes existing deprecation warnings; no compile failure is hidden.

JAR SHA-256: 49445d72d686374664efd8807a69d006af10802251106679cfc26f68ecaeff2c
