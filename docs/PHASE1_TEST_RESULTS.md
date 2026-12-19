# Phase 1 — final validation

Build **2.0.1-phase1**, Minecraft 1.21.1 / Java 21 / NeoForge compile target **21.1.248**. Network protocol **14**; road-save schema **11**.

| Check | Result |
| --- | --- |
| Clean Gradle build and archive verification | Passed; CRC/resources/nested JTS checked; retired runtime and native QA drivers excluded |
| Unit tests | **204 passed**, 0 failures/errors/skips |
| Dedicated NeoForge 21.1.248 + real IV 24.0.0 | **All 52 required GameTests passed**; strict IV checks enabled |
| Exact Youer 1.21.1-e3158632, bundled NeoForge 21.1.252, IV 24.0.0 | **All 52 required GameTests passed**; zero user plugins |
| Agent-free normal Youer startup/shutdown | Passed |
| Native Minecraft integrated world | Hammer branch/continuation, both child directions, Copy Road Settings, cancel/retry, Wand duplicate/undo, Axe rotate/undo and dimension round trip passed |
| Actual saved-world reopen in a second client launch | 19 sections retained; loaded physical parent IDs match road references; topology/sticker state retained |
| Reopened-client checks | No Roller in creative, copied preset applied to construction, no Branch Mode button, actual long-range physical-anchor targeting and valid green draft; Cancel preserves 19 sections |
| Artifact vs production compilation | 194 production class files byte-matched; no opt-in ClientQA classes in JAR |
| Tested Youer JAR vs deliverable | Byte-identical |

JAR: **1,788,182 bytes**. SHA-256: `7e7e7682a56056c4913c991de282bd1826f4f12918cba362534c542bcf7054ca`.

## Reproduced causes and regression coverage

The unchanged 2.0.0 source fails the new shared-parent test with `Invalid or duplicate connection control point.` The Hammer generated several existing-road references for one point, while the server prohibited that legitimate shared node. The planner now validates/coalesces shared ports and atomically updates all references. Tests cover repeated A→B/C/D, B→E/F, legacy pair-node consolidation, revision checks, duplicate-edge feedback, unrelated co-located roads and both lane-child endpoint directions.

Actual BlockItem placement and full block-entity NBT round trips exposed a second bug: saving an anchor UUID as `id` collided with vanilla's type metadata. The dedicated test now covers the new `anchorId` and unique-owned-reference repair of legacy saves. Existing road geometry is retained when recovering an identity.

The sticker migration test injects a malformed/unsupported old artwork tag and verifies the road still loads, every non-sticker appearance field and module survives, the migration is marked saved, and a second load is clean. Old blueprint payloads cannot reintroduce stickers. Seven asset-generation cases for the deliberately removed glyph/stencil renderer were retired; retained lane-boundary tests remain. New regression cases were added rather than treating old sticker rendering as a passing feature.

Centerline tests cover converging endpoint overlaps and legacy pairwise multi-arm junctions. Existing continuation-stripe regressions still pass. A pre-existing collision fixture was corrected to inspect its own road's patch instead of an arbitrary first patch from the whole network; its physical player-landing assertions remain. Async fixture timeouts allow the accelerated headless GameTest clock to wait for real worker completion.

## Actual previews and interchange

The native fixture creates a disposable flat world and uses real Minecraft screens/controllers plus synchronized, validated server edits. It constructs five shared-parent proof sections, six main highway sections and eight one-way ramp sections. The highways cross ten blocks apart vertically; their crossing sections share no direct junction. Four ramp routes retain real child-lane attachments. The script adjusts side-arm tangents through actual Hammer controls. No user world is used.

The fixture saves normally, exits and opens the saved world in a second Minecraft launch. Extra reopened-client previews are canceled without changing the 19-section demonstration. There are **17 actual screenshots** and a **20-second native flyover**. They are not generated concept art. Green/light-blue overlays and blue lane direction guides appear only while editing. The flyover is an interchange inspection, not a full narrated build tutorial.

## Practical limits and performance

This is a developer checkpoint for the user's Phase 1 review. Complex junctions and ramp surfaces still need visual review; the interchange proves the connection workflow, not the completion of the later merge/decoration/tunnel overhaul. Existing guardrail/base wedges remain a later-phase issue. The new Roller, new sticker artwork and confirmation UI redesign are not in this build.

Geometry still takes seconds for some larger junction edits in this fixture. Worker jobs, cached highlights and atomic server commits remain in use, but this update is not a new FPS or large-network performance benchmark. No universal freeze-free claim is made. Road collision retains the conservative half-block/structural-bounds foundation. Real IV wrapper/contact tests do not certify every vehicle pack or continuous tire physics.

The full user plugin/mod pack, Complementary Reimagined/shaders, prolonged multiplayer, every manually authored junction and every IV content pack are unverified. Native testing is scripted controller/menu automation in vanilla rendering/software OpenGL, not a human play session. User visual approval remains outstanding.

## Reproduce and evidence

`./gradlew clean build runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar`

`./gradlew -I tools/native-qa/phase1.gradle runClient`

`./gradlew -I tools/native-qa/phase1.gradle runClient -PqaReopen=true`

Native QA needs an OpenGL display; require PASSED status files as well as successful Gradle completion. The Youer agent source/instructions are in tools/youer-qa; it enables production-disabled GameTest registration and summary only, not road/collision logic. Exact server archive SHA-256: `3a5d26646cd2ebbbd9f5d257603640f383720e811907c36c3d809cadf7106873`. IV 24.0.0 JAR SHA-256: `1d2f7512604636265703b29fdf13d7f8ef2323694b6435f4392973da6e78d251`.

Host-only JDK process-command adaptation and Xvfb were needed in the container; they are not in the mod. Offline-cache bootstrap errors were resolved before the successful runs. The first native capture attempt was interrupted during shutdown and is not the saved-world verification; later runs used explicit normal saves and exited cleanly. An abandoned concurrent build timed out on a Gradle cache lock; final validation was run sequentially. Current evidence is in docs/phase1-validation. Older reports describe earlier builds.
