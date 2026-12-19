# Create: Roads — 2.0.4-phase1-fix3

Minecraft **1.21.1**, Java **21**, NeoForge build target **21.1.248**. Separate development checkpoint of the existing Phase 1 project. Previous source and JAR are retained. No dependency, save-schema or protocol change. **Phase 2 has not started.**

## Implemented fixes

1. **Default white junction-edge remnants.** The shared junction exterior stripe was generated correctly, but original spline-edge strips were then restored across the entire junction. Some survived inside filled asphalt at acute merges. Restoration is now limited to the open profile cuts where longitudinal paint is needed. Generated transverse white caps remain removed; intentional stop-line markings are separate and unchanged.
2. **Customized edge remnants.** Explicit solid, dashed, double-solid, double-dashed and mixed solid/dashed outer boundary styles are clipped to a band around the actual merged lane exterior. Band width respects stroke width and double-line separation. Saved colors, widths, dashes, reverse flags and visibility are not rewritten. Invalid internal strips are removed; this does not redesign all custom marking curves around every fillet. Interior lane dividers and median styles retain their existing path.
3. **Thin-triangle height fallback.** A clipped vertex slightly outside a very thin triangular face could fall through to a degenerate second triangle and inherit the first vertex's height. Draping now continues the actual triangle's supporting plane. Valid small-area triangles are no longer discarded by an unrelated area epsilon. This corrects a reproduced spike-producing calculation; it is not a shader workaround or a blanket fix for all authored 3D junction seams.

Changes are in JunctionMeshBuilder. Splines, navigation connections, authored control points, decorations and tool workflows are preserved. No new UI, Roller, stickers, branch button, or Phase 2 feature is added.

## Reproduction evidence

The failing baselines and corrected results are included in source:

- Six default-edge angle cases (15/45/90/225/270/315 degrees). Before the fix, three acute cases each left **0.1382864131 square blocks** of original white paint inside the filled junction. All six now pass.
- Six explicitly customized outer-edge patterns. Five reproduced internal paint remnants before the custom-band fix (the single-dashed fixture happened to have a gap there); all six now pass and their saved styles remain equal.
- Thin sliver triangle: expected interpolated height **68.00002**, previous fallback **64.0**; corrected result passes.
- Sloped shoulder/edge draping at offsets **0, 1,000,000 and 29,000,000 blocks**. Prior far-coordinate fixtures exceeded the test's 0.01-block height-error bound; corrected cases pass.

These are **16 new regression cases**, not a claim to reproduce the exact uploaded world. The two screenshots' original world data/anchor coordinates were not supplied.

## Test results

| Check | Result |
| --- | --- |
| Gradle build, resource/archive verification | Passed; production JAR CRC, nested JTS, no retired construction menu or QA driver |
| Full automated unit suite | **236 passed**, zero failures/errors/skips |
| Dedicated NeoForge 21.1.248 + Immersive Vehicles 24.0.0 | **All 53 required GameTests passed** |
| Exact Youer 1.21.1-e3158632 (2026-09-28), bundled NeoForge 21.1.252 + IV 24.0.0 | **All 53 required GameTests passed**, no additional plugins |
| Exact Youer without QA agent | Normal startup and clean shutdown passed |
| Native Minecraft client | Scripted 19-road Hammer/Wand/Axe workflow, Deselect, queued requests and dimension round trip passed |
| Saved-world reopen | **19 road sections**, parent identities and topology preserved |
| Additional native rendering diagnostic | Seven seeded roads; separate crossing decks, branch end and acute merge day/night captures; final focused replay waits for relevant GPU buffers |

The same production JAR with SHA-256 **27a6d2a0836eedfc0b92a64b9d8169921a22005fe468500b31afedb8329b7dce** was used for both Youer checks. The opt-in Youer QA agent enables GameTests/summary, without replacing road or collision logic. Existing tests cover registered-player movement-packet handling and the actual IV collision wrapper. No collision behavior changed in this patch. Host-only process-metadata adapters/Xvfb are not shipped.

Native captures use the actual mod renderer with vanilla rendering and software OpenGL. The 19-road workflow uses actual tool controllers/screens and server requests. The additional seven-road diagnostic is seeded directly on the integrated server and synchronized to the client; it is not proof of constructing those seven roads by clicking. It is removed before the 19-road world is saved. A separate focus world is explicitly flushed before shutdown. Scripted checks do not replace the user's playtest.

## Remaining issues and unverified environments

- **The exact two screenshot scenes and Complementary Reimagined remain unverified.** Test this JAR on a copy of the affected world, with shaders off and on. If the tan face persists, the source world or exact road/anchor coordinates will be needed to distinguish another mesh defect from this reproduced height fallback.
- **Very short, steep ramps still have the documented shoulder/height seam.** The retained Fix2 diagnostic measures approximately 3.44 blocks of height-field difference at an extreme shoulder of its tight 8-block-rise fixture. This patch does not make arbitrary 3D merges watertight.
- Complete user mod/plugin packs and arbitrary IV vehicle packs have not been certified. The tested exact Youer/IV environment is listed above.
- Customized outer paint is clipped to the merged exterior. Complete custom-style reconstruction around every junction fillet is not included. Existing dashed junction guidance paths are unchanged and can still look crowded at tight merges.
- Existing collision remains a conservative half-block raster foundation; smooth per-triangle vehicle physics is not claimed.
- Paint Roller replacement, roadside decoration/tunnel overhaul and later confirmation-screen work remain later phases, pending Phase 1 review.

## Installation and data

Back up and test a copy of the world. Stop the game/server, replace the Create: Roads JAR on **both client and server**, and leave only one version installed. Use Java 21 / Minecraft 1.21.1. Target NeoForge remains 21.1.248; the exact Youer build above was also tested. Create and IV remain optional and are not bundled.

No new migration: save schema **11**, network protocol **14**. Stable road/module IDs, spline positions/tangents, lane configuration and paint data are preserved. Derived geometry rebuilds after loading. Existing pre-Phase-1 sticker retirement remains in effect for older worlds. Intentionally saved road connections are not removed by this geometry patch.

## Building and reproducing

```sh
./gradlew build
./gradlew runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar
./gradlew -I tools/native-qa/phase1.gradle runClient
./gradlew -I tools/native-qa/phase1.gradle runClient -PqaReopen=true
./gradlew -I tools/native-qa/phase1.gradle runClient -PqaFocus=true
```

On Windows use gradlew.bat. Build output: build/libs/create_roads-2.0.4-phase1-fix3.jar. Native QA needs an OpenGL display and creates disposable worlds. Exact Youer reproduction instructions and opt-in agent source are in tools/youer-qa. This host reused its verified cached dependencies, with the build cache disabled. Host wrappers are environment-specific and are not required for a normal build.

## Performance findings

This is a correctness patch within the existing cached mesh-worker pipeline. It introduces no per-road ticking or new per-frame rebuild. Custom-edge bands are memoized by width within each patch rebuild, avoiding repeated buffering of the same boundary. No measured FPS gain or universal mesh-generation speedup is claimed. The existing asynchronous editor job lifetime and atomic connected GPU publication remain.

## Phase 1 user test gate

Before moving to Phase 2, check the affected curves/overpass in the actual save; inspect white/yellow lines in daylight/night with shaders off/on; build parent-to-parent and both child-direction joins; branch and continue afterward; verify Backspace/Deselect, Wand/Axe, saving/reopening and the Youer server/vehicles. Report any remaining seam with the build version and, ideally, a small source-world reproduction. A compiled JAR and automated checks alone do not close this user test gate.

Current evidence: docs/phase1-fix3-validation and tools/fix3-qa/evidence. Earlier reports in source are historical.
