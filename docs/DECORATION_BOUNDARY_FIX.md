# Create: Roads 2.3.1-dev3 — Matching decoration boundary and join fix

2026-10-20. Continues 2.3.1-dev2 in an isolated copy. The previous release and its full-width railway crossing fix are preserved.

## Report and reproduced cause

Both of Jonny's uploaded in-game screenshots were inspected. One shows guardrails crossing the paved merge region, overlapping runs and an abrupt island-side termination. The second shows a visible notch/step between rail sections and apparently leaning supports. The exact world, module settings and shaders were not available as a runnable client scene.

The previous builder retained each original spline rail, clipped it against other arm profiles/rounding, and then appended separately framed rounded connectors. This could leave original rail fragments inside the merged pavement and produced independently framed junction pieces. A new banked curved-ramp regression failed on dev2: a rail face remained **4.015 blocks** from the actual exterior while still inside the junction footprint. This is direct geometric evidence of the road-interior intrusion, not proof that every pixel in the second screenshot has the same cause.

The original base beam builder already extrudes posts vertically in world space. No arbitrary post rotation was added. The patch preserves vertical extrusion through clipping and changes how matching junction sections share their frames and post placement. Clipped undersides also preserve their original face orientation, avoiding inverted normals. Native visual verification of the reported step/lean remains outstanding.

## Implemented behavior

- Matching authored sections reaching the same actual graph junction use the shared merged exterior instead of overlapping original arm ribbons and detached rounded connectors.
- Original ribbons are clipped outside one junction region. Replacement boundary prisms use the complementary inside clip. Vertical faces retain their actual height rather than being flattened into a top-down polygon.
- Boundary runs extend beyond the cut before clipping, and adjacent segments share corner cross-sections with bounded miters and the same 0.15-block edge inset. The rail follows the merged road elevation/banking at the join.
- Geometry ownership is deterministic, so both participating modules do not generate the same shared rail. Post stations are shared across ownership changes, and posts near retained outside supports are suppressed to avoid crowding.
- Effective type/style/color and side/span constraints are retained. Unrelated roads and different styles are not automatically joined. Rails, barriers, fences and similar continuous decorations use their existing profiles; lights and signs keep their separate paths.
- Sections that do not reach a matching junction retain their independent path. Isolated/undecorated ramps retain their established behavior; original unaffected-side preservation regressions still pass.
- Collision comes from the same final clipped faces. Removing sections removes their hitboxes. No terrain, road settings, lane paint, decoration presets or track data are rewritten.

The joined boundary cache is lazy and synchronized on its immutable patch; repeated modules reuse it. Road-path lookups are reused during eligibility/candidate selection. Geometry is generated on geometry changes through the existing workers, not every frame. No new per-road ticking or required dependencies are introduced. No controlled FPS/latency improvement is claimed.

## Actual final checks

| Check | Result |
| --- | --- |
| Java 21 compilation, distributable archive verification | Passed |
| Full unit suite | **373 passed**, no failures/errors/skips |
| Stock NeoForge 21.1.248 + Create 6.0.10 | **All 69 required GameTests passed** |
| Stock NeoForge 21.1.248 without Create | All 69 passed; three Create fixtures intentionally short-circuit |
| Exact Youer e3158632 / bundled NeoForge 21.1.252 + Create 6.0.10 | **All 69 required GameTests passed** |
| Exact Youer without Create | All 69 passed; three Create fixtures intentionally short-circuit |
| Agent-free Youer saved QA-world reopen/startup/save/shutdown | Passed with and without Create |
| Final archive and nested dependency CRC | Passed |
| Final compiler/archive byte parity | 272 shipped classes match |
| Exact screenshot scene, native client, shaders, authenticated remote join/dimension travel, real IV vehicles | Not run for this patch |

The four new unit regressions check a matched banked curved ramp against the true exterior (0.7-block envelope including the rail/post width), four continuous exterior steel-rail runs at a flat intersection, vertically paired wooden post vertices after clipping on a banked curved ramp, and preservation of downward-facing underside normals. The continuity assertion allows only 1e-7 block of overlay roundoff; an initial strict zero-tolerance assertion split a seam on floating-point roundoff. The baseline flat-intersection assertion already passed on dev2; only the curved-ramp intrusion was reproduced as a baseline failure.

The new server fixture creates actual connected roads and matching wooden-post guardrail modules. It checks cached module geometry exists, normal world collision queries see a rail, the intersection center is clear above the road, and deletion clears the rail collision. Existing movement-packet, slope/collision, manual section editing, ownership, asynchronous operation, paint, parking, overpass, style mismatch and railway crossing regressions remain in the full suite. The three Create integration fixtures still exercise actual track blocks, a Bezier connection and segmented wide-crossing graph geometry when Create is installed.

The production Youer QA agent only enables GameTest registration/summary; separate normal runs omit it. Exact target: Youer **1.21.1-e3158632**, 2026-09-28T08:27:33Z, official build 920, bundled NeoForge **21.1.252**. No additional Bukkit plugins or IV runtime installed. Offline QA networking warnings do not certify authenticated multiplayer or the complete user mod/plugin pack.

An initial generated JAR was incomplete (missing ZIP end header). Archive validation rejected it, and an attempted Youer start with that intermediate file exited before tests. That file was discarded. The archive was regenerated and independently checked before the passing final runtime tests. No rejected intermediate binary is delivered. The earlier aggregate build log ended without a complete result; the final explicit archive verification and both stock GameTest runs provide the final evidence instead.

## Installation and data

Back up the world, replace the Roads JAR on **both client and server**, leave one installed version, and restart. Existing roads and saved decorations regenerate their cached mesh; no manual data conversion or clearing is required. Use matching builds so rendering and collision agree.

Minecraft **1.21.1**, Java **21**, NeoForge build target **21.1.248** remain pinned. Save schema **16** and network protocol **19** are unchanged. Create remains optional and is not bundled. Its tested runtime is 6.0.10-280; other releases/add-ons and actual train traversal are not newly certified.

Build with Java 21: `./gradlew build --max-workers=1 -Dorg.gradle.parallel=false` (Windows `gradlew.bat`). Output: `build/libs/create_roads-2.3.1-dev3.jar`. Server tests: `./gradlew runGameTestServer`; add `-PcreateTestJar=/absolute/path/create.jar` for the installed-Create integration fixtures. Normal compilation does not require Create.

The executor reused the exact cached NeoForge 21.1.248 artifacts and skipped environment-only artifact/assets generation tasks, as documented in the preceding crossing patch. The user's Gradle configuration and version target are retained. QA/runtime binaries are not included in the source package or mod JAR.

JAR SHA-256: `04182b6ddee8daccd5c9451c40d1ace1e4afae02dd1b20af08d1e5f77d4065fc` (7,945,157 bytes).

## Review still needed

Retest both pictured locations with matching-style rails on each connected arm, then inspect the corner at road height and from above. Confirm no rail crosses a drivable arm, the notch/step is gone, posts look correct, and collision follows the rail. Repeat with shaders disabled to separate geometry from shading. These screenshots remain a user-side visual test; compilation and headless tests do not prove their appearance.

The shared exterior path is eligible only when matching authored sections reach a common actual junction. Unmatched styles and sections ending before the junction retain independent behavior; point signs/lights are outside this join change. Very complex overlapping partial sections, mixed bridge/tunnel boundaries, exact shader behavior and arbitrary 3D interchanges are not certified by the two geometric fixtures. Earlier short steep asphalt-junction seams and tunnel overhaul remain outside scope.

Current evidence: docs/decoration-boundary-validation. Prior phase/crossing reports are historical. No generated concept art is presented as a game screenshot.
