# Create: Roads 2.2.0-dev1 — Parking and placement test report

Continued from the preserved **2.1.0-dev4** source in a separate checkpoint. Minecraft **1.21.1**, Java **21**, NeoForge compile target **21.1.248**. No mandatory new mod dependency; IV and Create remain optional.

## Implemented

- **Vertical text and complete numbers**: upright character stacks along lane travel, adjustable spacing/scale, reverse alignment, horizontal alternative, persistence/presets and selected-gallery preview. Existing licensed Noto Sans JP supplies Japanese glyphs. Old decal data defaults to horizontal and keeps clipping behavior.
- **Sticker placement**: gallery selection, lane-locked in-world ghost, 0.5/1/free arc-distance snapping, click to stage and menu Apply/Cancel, R return, Backspace deselect, numeric rotation/side-offset/position, whole-footprint picking/highlighting, duplicate and all-lane alignment. New stickers validate their entire footprint, red invalid borders and an explicit Allow clipping override. Accepted paint edits retain server ownership/revision validation and undo.
- **Simple parking lots**: a creative Parking Lot Anchor block; A/B defines the frontage, Flip chooses the back side. Adjustable depth 17–32 and stall width 2–4; default depth 18, stall width 2.5. Two perpendicular rows around a two-way aisle with 3.5-wide lanes. Paved overlays leave existing terrain in place.
- **Real aisle connectivity**: automatic cyan Parking Aisle Subanchor models and stable intermediate parent/lane ports. Aisles use ordinary road IDs, lane directions and junction topology; parent/child branches use the normal Hammer workflow. Intermediate parent requests are now emitted correctly. Parking pavement/stripes trim against aisle junctions.
- **Editing, saves and collision**: frontage reopens the lot editor; stall-width edits preserve paint. Depth/side edits protect connected aisle points. Queued worker geometry, cached module/chunk sections, authoritative collision, synchronization, save/reload and undo reuse the existing system. The complete lot participates in optional grass/flower confirmation. No per-space ticking block entity.
- Unsupported parking frontage Wand transforms/import and generic aisle geometry changes are explicitly rejected to avoid orphaning physical frontage blocks. Ordinary-road Wand/Axe behavior remains.

## Verification

| Check | Result |
| --- | --- |
| Full Java unit suite | **327 passed**, zero failures/errors/skips; 14 new parking/layout/selection/snapping/migration/geometry cases |
| Dedicated NeoForge 21.1.248 + IV 24.0.0 | **All 58 required GameTests passed** |
| Exact Youer build 920 / 1.21.1-e3158632 / NeoForge 21.1.252 + IV 24.0.0 | **All 58 required GameTests passed**, no additional plugins |
| Agent-free Youer final JAR | Normal startup and clean shutdown passed |
| Native Minecraft 1920×1080 | Actual Hammer A/B, lot review, grass/flower confirmation, build/sync, Roller vertical-number widgets/Apply, lane-targeted live ghost/Cancel, existing lot editing/Undo passed |
| Actual saved-world reopen | Parking and vertical number retained; Nether isolation and Overworld resynchronization passed; explicit save and normal shutdown completed |
| Parking collision | World collision queries see a parking space outside the aisle; entity movement lands on the rendered surface height; deleting the lot removes collision |
| Branch and paint persistence | Queued child-to-parent parking branch creates junction topology and preserves the lot; vertical number commits/persists; Roller undo preserves branch/lot |
| Archive checks | CRC, embedded version/resources and production class-byte matching passed; opt-in native QA drivers excluded |

Native QA uses scripted actual Minecraft widgets/controllers, an integrated server, software OpenGL and vanilla rendering. It is not a human playtest. Native screenshots under docs/parking-validation are actual game frames. Japanese vertical glyph generation is covered by unit tests; OS IME composition and physical clipboard entry were not tested. The stock/Youer suites also retain prior real movement-packet, IV bridge, road, junction and decoration regressions; they do not constitute autonomous-vehicle testing.

One early native run aimed its ray at the opposite aisle lane; the QA target was corrected to derive its position from the actual lane basis. The first new standing assertion omitted the existing 0.0625 road surface offset; the assertion was corrected to match the rendered surface. One immediate shutdown after dimension travel stalled and was interrupted; a repeat allowed pending dimension work to settle, explicitly saved, and shut down cleanly. No production change is claimed to fix a Minecraft shutdown issue.

## Limits and remaining work

- Initial parking is rectangular, level frontage, one aisle/two perpendicular rows. Angled spaces, arbitrary shapes, back slopes, multiple aisle layouts, street parking, occupied-space simulation and vehicle spawning remain future work.
- Automatic aisle ports are provided at ends and intermediate nodes at most 24 blocks apart. A manual arbitrary-position parking-port UI is not included.
- Wand parking frontage transforms/import, continuous sticker dragging/gizmos and a rapid-stamping mode are not finished. Use the documented frontage editor and staged/numeric sticker workflow.
- Independently overlapping lots are not automatically merged. Complex/crowded parking junctions need further visual testing. The inherited steep short ramp seam, conservative half-block collision and crowded dashed junction guide limits remain.
- Complementary Reimagined, the complete user mod/plugin pack, physical IME and real IV vehicle parking/driving were not certified by these checks.

## Performance findings

Parking uses a separate cached module mesh, chunk sections and collision broad phase; existing paint updates reuse physical geometry. Build/edit/vegetation preparation use existing bounded workers and authoritative main-thread commits. A stationary ghost does not rebuild its paint mesh. There are no per-road/per-space ticking entities. No controlled large-network FPS, latency or stutter benchmark was performed, so this release makes no percentage speedup claim.

## Installation, build and migration

Back up first. Replace the previous Roads JAR on server and clients, leaving one version. This release writes **schema 13** and uses **protocol 16**; install matching builds. Older schemas 1–12 load; old new-style artwork stays horizontal/clipped by default; retired legacy sticker payloads remain retired. New parking data has no supported downgrade; restore a backup to return to an older mod.

Use Java 21: `./gradlew build --max-workers=1 -Dorg.gradle.parallel=false` (Windows: `gradlew.bat`). Output: `build/libs/create_roads-2.2.0-dev1.jar`. Native QA instructions are in tools/parking-qa/README.md; exact server evidence is in docs/parking-validation. Build-host Java metadata adaptation and Xvfb/QA agents were testing aids and are not mod dependencies or included runtime agents.

See PARKING_AND_PLACEMENT.md for complete usage and actual limits. Older validation folders/reports are retained as historical records.

Final JAR SHA-256: **874c4c4884bb30a2ffe9d0444a08e54f7c30f4246628daf9c4f51e4790528563**.
