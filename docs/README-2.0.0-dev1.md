# Create: Roads 2.0.0-dev1

Minecraft 1.21.1 · Java 21 · NeoForge **21.1.248**. Continues the 0.4.0 Stripe Join checkpoint; Create and Immersive Vehicles remain optional.

## Install

Back up the world first. Replace the previous Create: Roads JAR with `Create-Roads-2.0.0-dev1-neoforge-21.1.248.jar` on **both client and server**. Keep only one Create: Roads JAR installed. Restart the server and client. This development build uses protocol 13 and save schema 10; older client versions cannot join it.

Existing schema 1–9 road data loads without a conversion. Road, parent-anchor and module IDs remain stable. New lane colors and custom traffic splits are optional saved fields. **Do not downgrade an edited schema-10 world to an older JAR. Restore the backup instead.** Existing lane widths, shoulders, headings and traffic settings remain as saved. New defaults: 3.5-block lane width, 1.0-block shoulders and 15° yaw snapping.

## Four tools

Find the tools and Road Anchor in the Create: Roads creative tab. Creative mode is required.

| Tool | Operation |
| --- | --- |
| Road Hammer | Place Road Anchors, right-click two parent/child ports to connect, or select a road and press R. Edit lane counts 1–10, custom direction splits, dimensions, snapping and slope shape. Apply opens the vegetation confirmation. |
| Paint Roller | Aim at a road, press R. Surface, Lane Lines, Lane Stickers and Roadside Decor tabs. Staged lane colors and independent physical edge settings apply together. The existing visual sticker and advanced section editors remain available. |
| Road Wand | Left-click selects a road or parent anchor and its incident edges; Shift-click adds/removes. Right-click/R opens selection, clipboard, blueprints and bulk controls. Drag-box selection is available from Select. |
| Road Axe | Left-click a parent rotates yaw +15°; Shift-left-click −15°. Right-click/R opens a rotation preview, reference reset and undo/redo. Position and elevation remain fixed. |

The existing `road_spline_tool` registry ID is retained and displayed as Road Hammer, so saved tools remain usable. Wand and Axe are new item IDs. Controls can be rebound in Minecraft settings: R properties, Delete selected road, Z undo, Y redo, B lane branch, K deck focus. Text fields retain normal Minecraft editing shortcuts.

Hammer Delete asks for confirmation. Breaking a real Parent Anchor with a normal mining tool removes its directly incident roads in both directions; unrelated roads remain. The Axe's attack action rotates rather than mines. Undo/redo keeps the last 20 transactions per tool/dimension for the current server session and refuses conflicting later edits.

## Appearance and decorations

Lane 1 is the road's physical rightmost lane; the highest lane index is physical left. These sides do not swap with traffic direction. Select an outside lane to edit its shoulder and roadside features. A single lane has an explicit side switch. The color palette contains all 16 Minecraft dye colors; asphalt uses the existing tinted material treatment.

Lane boundary IDs are physical left/right exterior or an individual interior divider. Solid, dashed, double and mixed patterns have independent color, thickness, dash length/gap and visibility. The advanced editor also exposes multiple boundary selection and detailed spacing.

Stickers include the existing gallery plus left-or-right/U-turn arrows, yield, parking, bus, bicycle and parallel/ladder/continental crossing patterns. Japanese road lettering continues using the existing licensed Noto-derived glyph resource. Stickers remain attached by lane and spline parameter. Select a gallery brush, close the menu, aim and right-click; the placement editor requires Apply.

Roadside controls include guardrails, barriers, bollards, fences, curbs, sidewalks, sign panels and street/tunnel lights. Highway lighting uses tall streetlight poles with configurable height/spacing. Tunnels and overpass structures are in the Roller. Structural modules affect physical enclosure but do not change road control points. Surface edits do not rebuild structural modules unnecessarily. The advanced manual decoration editor preserves existing independent section/gap controls.

Junction decorations follow authored spans, side, curve, bank and elevation. Compatible styles connect only through actual road topology. Unrelated nearby or vertically separated roads do not become decoration neighbors. Vertical rail faces and their collision are clipped out of open junction mouths. An overpass does not extend its slab onto an undecorated road.

## Wand clipboard and blueprints

Copy preserves selected internal topology, relative positions, appearance and modules. Paste creates fresh road, junction, module and parent IDs. Move requires the complete connected selection, protecting joined roads outside the selection. Pasted/moved parents can be virtual markers; no terrain is replaced to insert anchor blocks.

Save/export creates a named `.snbt` file in `<Minecraft game directory>/create_roads/blueprints/`. Copy these portable files to share them. Load/import reads files from that folder; click the blueprint selector to choose one, then Load/import preview. Adjust offsets/rotation before Apply. Deleting a saved blueprint does not delete placed roads. File I/O runs in a background worker. Limits: 128 roads, 256 junctions, 1024 modules per blueprint; 8 MiB import size. Use short sections for very wide roads.

## Build and verify

```sh
./gradlew build
./gradlew runGameTestServer
# Optional real IV runtime; never bundled:
./gradlew runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar
# Opt-in native UI fixture; requires a real OpenGL display:
./gradlew -I tools/native-qa/four-tools.gradle runClient
```

Windows uses `gradlew.bat`. First build downloads dependencies and Minecraft assets. Main output: `build/libs/create_roads-2.0.0-dev1.jar`; sources JAR is also generated. Native QA drivers are excluded from distribution and the archive check verifies this.

See [2.0 test results](ROADS_2_TEST_RESULTS.md), [performance findings](ROADS_2_PERFORMANCE.md), [remaining limits](ROADS_2_LIMITATIONS.md), [changelog](CHANGELOG.md) and [server targets](SERVER_COMPATIBILITY.md). Older [README](docs/README-pre-2.0.md) and validation reports are retained as historical records, not current-version verification.
