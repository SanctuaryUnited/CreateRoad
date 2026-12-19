# Create: Roads — Phase 1 Fix 1

**Version:** 2.0.2-phase1-fix1 · Minecraft 1.21.1 · Java 21 · NeoForge target **21.1.248**.

## Changes

### Child → Parent / Parent → Child joins

Two different paths were corrected:

1. **Mixed render generations.** The renderer previously kept drawing an old road buffer while its replacement uploaded, but could draw the new junction patch immediately. The old shoulder/paint and new asphalt could therefore coexist. Connected road surfaces, paint and junction buffers now stage as one publication. The old connected scene remains until its replacements are ready, then the family swaps before drawing. Work remains off-thread and GPU uploads retain the existing per-frame budget. Overlapping edits coalesce; staged buffers are discarded safely on world/shader-format changes. The barrier also accounts for an old paint buffer becoming visible before the road's asphalt buffer. A preparation failure keeps the previous scene and reports an error rather than publishing a partial family.

2. **Custom edge stripes across drivable lanes.** Default shared edges and explicitly saved boundary styles used different clipping paths. An angled child join could have no intersection paint-clear core, allowing the custom edge to run across the connected parent's lanes. Explicit edge stripes are now clipped against connected, nearby-height drivable profiles. Their saved colors, patterns, widths and dash settings remain unchanged. Unrelated roads are not included merely because they are nearby.

The custom-style regression failed before the fix in **both directions**: 1.0382715 and 0.2301587 square blocks of stripe intruded into the parent-lane test region. Both now pass at zero within 0.000001 tolerance. Separate tests verify original road surfaces do not remain under the shared deck. The original flat CPU surface tests already passed before the renderer change; they did not explain the screenshot alone. The uploaded image was inspected, but its exact world/coordinates were not supplied, so the tests use constructed equivalent connection cases.

### Legacy construction menu retired

Removed the actual `RoadEditorScreen` source/runtime class, the Hammer's legacy geometry/ramp entry and the old section editor's legacy-builder entry. Remaining workshop return/settings links now open the current Hammer. Archive validation rejects the retired class. Internal compatibility/ramp code and saved road/module data remain; this patch does not introduce the future ramp/decor UI overhaul.

### Deselect

A visible **Deselect [Backspace]** button is available in the shared Hammer/Wand/Axe panel, including when its property panel is collapsed. The displayed key follows the existing configurable cancel binding. The same action handles Backspace in these menus and while holding the tools in the world. It clears the active anchor, selected road/group, deck focus and uncommitted previews, then closes the panel. It retains copied presets/clipboard data and sends no world edit or server-job cancellation. Text boxes keep normal Backspace text editing while focused; use the visible button to deselect in that situation.

## Validation

| Check | Result |
| --- | --- |
| Final Gradle build, nested dependency/resource/CRC checks | Passed; legacy construction and native QA classes absent from JAR |
| Full unit suite | **208 passed**, 0 failed/errors/skipped |
| NeoForge 21.1.248 + real IV 24.0.0 | **All 52 required GameTests passed** |
| Exact Youer 1.21.1-e3158632 / bundled NeoForge 21.1.252 + IV 24.0.0 | **All 52 required GameTests passed**, zero plugins |
| Exact Youer without QA agent | Normal startup and clean shutdown passed |
| Native client fixture | 19 sections, both child directions, reusable parents, Wand duplicate/undo and Axe rotation/undo, dimension round trip; **16 atomic connected GPU publications** exercised |
| Deselect native checks | Real parent selection then button; Wand-menu Backspace; in-world Backspace; 19 roads unchanged |
| Saved-world reopen with final code | 19 sections, physical parent identities and topology preserved; copied-preset preview canceled without modifying save |

The Youer tests use the shipped production JAR; its SHA-256 matches the delivery. The native fixture uses actual Minecraft controllers/screens and server requests, with opt-in QA drivers excluded from the mod. Native process exit receipts and PASSED status files are included alongside logs. Captures use vanilla rendering/software OpenGL. The full construction fixture preceded the final custom-edge clipping correction; the final-code reopen and the complete common regression/server suites follow that correction. This is scripted testing, not a human playtest.

**JAR SHA-256:** `0345ac5d980bd420be2cc0b215607261fd3724cf4c494781eab34136bfc5dfb3`.

## Installation and migration

Back up your world. Replace the old Create: Roads JAR on **both client and server**, retaining only one version. Use Java 21 / Minecraft 1.21.1. The compile target remains NeoForge 21.1.248; the exact Youer runtime above is also tested. Create and IV remain optional, never bundled.

No new data migration is introduced: protocol **14** and schema **11** remain. Existing spline/control-point identities, dimensions, road geometry, lane styles and decorations are retained. The intentional Paint Roller/sticker retirement from 2.0.1-phase1 still applies if upgrading from an older pre-Phase-1 save. The replacement Roller, new decoration tools, tunnels and confirmation-screen redesign remain later work.

## Build and reproduce

```sh
./gradlew build
./gradlew runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar
./gradlew -I tools/native-qa/phase1.gradle runClient
./gradlew -I tools/native-qa/phase1.gradle runClient -PqaReopen=true
```

Use `gradlew.bat` on Windows. Build output is `build/libs/create_roads-2.0.2-phase1-fix1.jar`. Java 21 and a display/OpenGL context are needed for native QA. The Youer QA agent only enables GameTest registration/summary; it does not modify road/collision logic. Host-only process-metadata adaptation and Xvfb used here are not shipped in the mod.

## Remaining checks

- Re-test your original connection with **Complementary Reimagined and your full mod/plugin pack**. Those environments are unverified for this patch.
- Test both directions with your actual saved custom lane styles, curves, slopes and stacked roads. A screenshot cannot certify every authored merge.
- Complex merge lane guidance, decoration boundary quality, guardrails and tunnels still have the previously documented later-phase work. This patch does not claim to complete those systems.
- Staging prevents mixed join buffers; it does not eliminate geometry computation time. Large junctions can still take seconds to prepare. No FPS or universal latency improvement is claimed.
- Existing conservative road collision and IV foundation are retained; passing contact regressions does not certify every IV vehicle pack.

All current evidence is in `docs/phase1-fix1-validation`. Older reports/screenshots describe earlier checkpoints. The original 2.0.1-phase1 source archive was retained separately (SHA-256 `3045c80b3b9a09babc8624f4a5e211db6389349c01e05b5e305462e507357246`).
