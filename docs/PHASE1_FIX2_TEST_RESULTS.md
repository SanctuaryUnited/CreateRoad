# Create: Roads — 2.0.3-phase1-fix2

Minecraft **1.21.1**, Java **21**, NeoForge build target **21.1.248**. Separate development checkpoint of 2.0.2-phase1-fix1; the original source and JAR are retained. No dependency or data-format change.

**Status: playable development test patch, with a known short/steep ramp seam. The entire 3D junction system is not finished.**

## Changes

- **Stacked crossings:** nearby junctions sharing a ramp previously clustered using horizontal distance alone. The planar union could mix upper and lower profiles and produce a hanging web. Different-height ramp endpoints now remain separate patches. Interior attachments on a shared through-road retain the existing hillside grouping behavior. This changes derived meshes, not navigation connections or authored control points.
- **Ramp ownership:** neighbouring patches divide a shared road by its arc distance; exact sample cuts prevent both patches from republishing the same ramp strip. Cache keys include neighbouring attachment limits so adding/removing/moving those nodes invalidates the affected partition. A dedicated test checks combined patch/original asphalt area at a longer-ramp seam for duplicates.
- **Oversized brown shoulder fill:** independently rounding the full and lane footprints left a broad brown gore at several angles. The drivable lane union now also includes the full footprint inset by the largest participating configured shoulder. All original drivable lanes are retained; new shoulder fill stays within that exterior band. Default 3.5-block lanes / 1.0-block shoulders reproduced five failures before this correction: approximately **7.5548 square blocks** of excessive shoulder at 45°/225°/315° and **2.2467** at 90°/270°. All six angle checks now pass. No saved dimensions are rewritten.
- **White caps:** the shared default edge stripe previously followed a closed polygon perimeter, including transverse end cuts. These caps are removed and legitimate longitudinal stripes restored through the cut area. Same-color strips are unioned before draping. Intentional stop-line/junction markings remain separate. Transverse profile cuts are also excluded from the exposed roadside fascia/boundary.
- Existing custom lane styles, spline identities, connected GPU-buffer publication and shared Deselect/Backspace behavior remain. The retired Roller/sticker menus remain removed. Phase 2 work is not included.

## Validation

| Check | Result |
| --- | --- |
| Final Gradle build and archive verification | Passed; resources, nested JTS, CRCs; no retired construction menu or native QA drivers |
| Full automated unit suite | **220 passed**, zero failures/errors/skips |
| New visual-join regression cases | **12 passed**; original failing baselines retained |
| Dedicated NeoForge 21.1.248 + IV 24.0.0 | **All 53 required GameTests passed** |
| Exact Youer 1.21.1-e3158632 (2026-09-28), bundled NeoForge 21.1.252 + IV 24.0.0 | **All 53 required GameTests passed**, zero additional plugins |
| Exact Youer without QA agent | Normal startup and clean shutdown passed with delivered JAR |
| Native Minecraft client | Scripted 19-road Hammer/Wand/Axe construction checks, Deselect, normal join and dimension round trip passed; focused fixture captures inspected |
| Saved-world reopen | **19 road sections**, parent identities and topology preserved; canceled copied-settings preview did not modify the network |

The new server regression queries actual world collision for both crossing decks, checks clearance between them, and verifies serialized road identities/rebuilt topology. Existing suites exercise actual registered-player movement-packet handling and the real IV wrapper. Passing these checks does not certify every vehicle pack or every authored merge.

Native focused captures use five additional disposable roads seeded directly on the integrated server, synchronized to the real renderer, then removed before saving the 19-road construction fixture. They are renderer tests, not proof of constructing those five roads through clicks. The original 19 roads are constructed through actual tool controllers/screens and queued server requests. A separate focused replay waits for both crossing-road and ramp GPU buffers before taking the final crossing captures. The first optional replay captured unloaded terrain and was interrupted during a prolonged shutdown; its log is retained. The final replay places the same geometry near loaded spawn chunks and flushes its disposable world before stopping. These are QA-driver corrections, with no renderer/runtime change. Captures use vanilla rendering and software OpenGL; no shaders. Scripted native testing is not a human playtest.

The exact Youer test uses the production JAR with SHA-256 **1f7730fff92dba3df4b83b85c70a5db55540e60266f9260bf3c9f47260661a83**. Its opt-in QA agent enables GameTest registration/summary only. No road/collision logic is replaced. Host build-cache packaging briefly failed on a transient file; rebuilding with the local build cache disabled succeeded. Host-only Java process-metadata/Xvfb adapters are not shipped in the mod.

## Important remaining issues

1. **Very short, steep 3D ramps can still have a shoulder/height seam between the two local patches.** This remains visible in the focused fixture. The diagnostic in `tools/fix2-qa/SeamProbe.java` measures approximately **3.44 blocks** of difference between the two height fields at one extreme shoulder of its tight 8-block-rise fixture. Centre and outer-edge behavior differ; this is not a blanket watertight-ramp fix. A full multi-layer junction solution is still required. Treat this build as a test patch and use a copy of your world first.
2. The exact world/anchor coordinates behind the uploaded screenshots were not supplied. Equivalent constructed cases were tested; the original saved scene has not been verified. A small rectangular shoulder fragment in a particular authored join may need that world data if it persists.
3. **Complementary Reimagined, the full user mod/plugin pack, and arbitrary IV vehicle packs remain unverified.** Stock and exact Youer tests are listed separately above.
4. The future Paint Roller, manual decorations, tunnel-boundary overhaul and confirmation UI restyling are unchanged later-phase work. This patch does not complete those systems.
5. Collision remains the existing conservative half-block raster foundation. Smooth per-triangle vehicle physics is not claimed.

## Installation and migration

Back up the world and test on a copy. Stop Minecraft/server. Replace the old Create: Roads JAR on **both client and server**, leaving only one version installed. Keep Minecraft 1.21.1 and Java 21. NeoForge target remains 21.1.248; the exact Youer runtime above was also exercised. Create and IV remain optional dependencies and are not bundled.

**No new data migration:** schema **11**, protocol **14**. Road positions, tangents, lane configuration, paint colors and module identities are preserved. Derived geometry rebuilds on load. The existing pre-Phase-1 lane-sticker retirement still applies when loading older worlds. Do not expect a mesh patch to remove an intentionally saved junction connection.

## Build and reproduce

```sh
./gradlew build
./gradlew runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar
./gradlew -I tools/native-qa/phase1.gradle runClient
./gradlew -I tools/native-qa/phase1.gradle runClient -PqaReopen=true
./gradlew -I tools/native-qa/phase1.gradle runClient -PqaFocus=true
```

Use `gradlew.bat` on Windows. Output: `build/libs/create_roads-2.0.3-phase1-fix2.jar`. Native QA needs an OpenGL display and creates a disposable local test world. Youer QA instructions and agent source remain under `tools/youer-qa`. A fresh build downloads normal Gradle/NeoForge dependencies; this host reused its verified offline cache.

## Performance findings

Mesh changes stay in the existing cached worker pipeline; there is no per-road tick or new per-frame rebuild. Neighbour-limit keys invalidate geometry only when relevant road/junction data changes. The shoulder inset and cap clipping add work during a changed patch rebuild. This patch is a correctness change: **no FPS gain or universal mesh-generation speedup was measured or claimed**. Large junctions and networks can still take time to prepare. Editor job lifetime/cancellation behavior is retained.

Full current evidence is under `docs/phase1-fix2-validation` and `tools/fix2-qa/evidence`. Older reports describe earlier checkpoints.
