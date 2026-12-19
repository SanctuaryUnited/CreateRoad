# Create: Roads 2.2.0-dev1 — parking and paint placement

Minecraft 1.21.1, Java 21, compile target NeoForge 21.1.248. Optional IV remains optional. Install the same build on clients and server.

## Paint Roller

1. Select a lane with the new Paint Roller; open **Lane Stickers** and choose a gallery card.
2. For lettering/numbers choose **Text layout: VERTICAL** to stack upright characters along the lane. Horizontal remains available. Enter a whole number, for example `2026`, or Japanese text such as `止まれ`. Vertical text follows the lane's travel direction; Reverse travel alignment reverses it.
3. **Place / move on road…** closes the menu and shows a lane-locked ghost. Aim along that same lane, click to stage the position, then Apply. R returns to the editor. Backspace discards the local selection. Position snaps by arc distance: 0.5 block, 1 block or Free. Numeric position, side offset, scale, rotation and spacing remain available.
4. Existing stickers can be selected across their whole rectangular footprint, including long vertical text. The white outline covers the entire selectable footprint.
5. Duplicate a sticker to stage another independent copy; **Align copies across all lanes** adds copies at the same arc position with each lane's travel direction. These remain local until Apply. Cancel leaves the world unchanged. Roller undo/redo works for accepted edits.
6. New gallery stickers require their complete footprint to fit their lane and road. Invalid ghosts have a red border; the editor explains why Apply is blocked. **Allow clipping** is an explicit override. Older saved stickers retain their prior horizontal layout and clipping behavior.

Vertical means upright character stacking, not rotating a horizontal word sideways. The licensed existing Noto Sans JP font is retained. This is not a complete traditional Japanese vertical typography/shaping engine. The gallery previews the selected lettering layout.

## Simple parking lots

1. Get **Parking Lot Anchor** from the creative tab. Place two at the same elevation, **8–96 blocks apart**. They define the front edge, from A to B.
2. With the Road Hammer, click A then B. The preview extends behind that edge. **Back of lot** flips the side.
3. Choose a depth of **17–32 blocks** and space width of **2–4 blocks**. Initial defaults: depth 18, spaces 2.5, two opposing 3.5-wide aisle lanes, no shoulders. This initial layout has two perpendicular parking rows.
4. Apply opens the grass/flower confirmation. It checks the whole parking footprint, including parking spaces. Choose Clear & Build, Build Without Clearing or Cancel. Terrain, trees, crops and structures are not excavated.
5. The aisle is an actual road spline. Automatic cyan Parking Aisle Subanchor models expose parent and lane ports at its ends and at intermediate points no more than 24 blocks apart. Use the normal Hammer parent/child workflow to attach entrances, exits and service roads. Parking pavement and stripes are trimmed at connected aisle junctions.
6. Hammer-click either frontage anchor again to edit the lot. Space width can change independently. Depth/side changes move the aisle and require its entrances to be disconnected first. Paint survives layout editing. Hammer Undo restores layout changes.
7. Delete the aisle through the existing road deletion workflow to remove the lot's pavement, stripes and collision. Breaking an authorized frontage marker also removes its lot through the queued road transaction. Existing road ownership rules apply.

Parking surfaces have cached server-authoritative collision, using the same conservative raster as roads. No per-space ticking block entities, vehicle AI, occupied-space simulation or spawn/despawn system is added.

## Current limits / next work

- Rectangular, level frontage; two perpendicular rows and one internal aisle. No custom polygons, angled spaces, back-slope controls, street parking, multiple aisle layouts, occupied-space reservations or vehicle spawning.
- The initial parking foundation does not move/copy physical frontage blocks with Wand transformations/import. Those operations reject parking lots instead of orphaning their frontage. Existing ordinary-road Wand behavior is retained. Build a new lot with frontage anchors.
- Geometry/style edits to the parking aisle go through its frontage editor; normal Hammer geometry and Axe rotations are blocked to protect the lot layout. Lane paint and road connections remain available.
- Parking stripes/pavement trim against junction patches; highly crowded junctions and overlapping independently placed lots still require visual review. Placement does not automatically connect visually intersecting parking pavement or prevent all overlapping lots.
- Sticker drag gizmos, continuous mouse-drag editing, a dedicated rapid-stamping mode and multi-lane selection UI are not included. Use the staged ghost, numeric controls, Duplicate and all-lane alignment.
- Conservative half-block collision and the previously documented short/steep ramp shoulder seam remain. No claim of per-triangle vehicle physics, automated driving or shader-pack certification.

## Save and installation

Back up the world before updating. Preserve the original mod JAR/source checkpoint. Remove the previous Roads JAR and install this one on every client and the server; leave one Roads JAR per mods directory.

This build writes **schema 13**, reading older schemas 1–12; network protocol **16** requires a matching build at both ends. New paint fields default safely when absent. Legacy retired sticker payloads remain retired; the current new paint artwork is retained. No terrain or existing road positions are migrated automatically. Downgrading after saving new parking data is unsupported; restore the backup to return to an older build.

Build: `./gradlew build --max-workers=1 -Dorg.gradle.parallel=false` with Java 21. Windows: `gradlew.bat build --max-workers=1 -Dorg.gradle.parallel=false`. Output: `build/libs/create_roads-2.2.0-dev1.jar`.

Run stock server tests with `./gradlew runGameTestServer --max-workers=1 -Dorg.gradle.parallel=false`. For optional IV regression coverage pass `-PivTestJar=/absolute/path/immersive-vehicles-24.0.0.jar`; it is never bundled.
