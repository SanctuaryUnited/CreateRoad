# Create: Roads 3.0.0-dev6-universal.18

Minecraft 1.21.1 · NeoForge 21.1.248 · Java 21. Install the same mod version on the client and server. Existing .17 roads and crossing equipment carry forward. The test world uses Create 6.0.10.

## Road Hammer

Hold the Hammer and press its properties key (R by default) while looking at a spline. The six sections are Road Shape, Surface, Markings, Decorations, Structures, and Traffic. Drag to orbit and scroll over the preview to zoom. Scroll over the options panel to reveal more settings. Controls reflow at larger GUI scales. Draft values stay in place when moving between tabs.

The numerical fields support clicking plus/minus, Shift-click for five increments, holding a button to repeat, and typing a value. Enter commits the field. Some remaining specialized options still use their original preset choices.

To select Asphalt or Magnetic, look at an unconnected Universal Road Anchor and open Road Shape. Attached segments show their road type. Use the in-world anchor wrench for orientation, pitch, and banking. Mixed connections use the existing automatic magnetic transition.

Decorations and Structures use separate inventory-style preset lists. Click an icon to select it or edit an existing matching attachment. Add the selected item as a layer and adjust its coverage, placement, or color. Existing streetlights still follow the dawn/dusk schedule.

In Markings, select the median, an edge, or an individual divider and choose the line pattern. Paint color uses the existing dye palette. Traffic opens connection-specific intersection paint and exposes the visibility switch for conventional junction guides. Navigation, crosswalks, and stop lines continue to use the existing routing and geometry.

To move generated paint, hold a supported wrench in Creative and right-click a conventional junction marking. Aim at a blue arrow and right-click to move the selected approach marking 0.25 blocks along its spline. Sneak-right-click clears the selection. A direction-arrow edit moves the approach's arrow bank. Depending on the original approach layout, arrows can be edited separately from crosswalks and stop lines.

## Build confirmation

Confirm a road draft to choose Build Only, Clear Grass and Vegetation, or Clear Terrain and Build. Minecraft's normal green world preview stays visible. The selected operation goes through the server footprint preflight before the final Confirm button. Cancel or Escape returns to the previous screen without changing blocks.

Vegetation uses the extensible create_roads:clearable_vegetation block tag with vanilla grass and flower fallback. Terrain excavation uses the existing protected roadbed and claim checks. A retained wall needs a retaining wall structure selected before cutting.

## Client settings

Open **/roads client settings**. **/roads settings** and **/roads vehicle_settings** are aliases. Roads and Vehicles have independent Smooth/Voxel preferences. Road visual conversion works on the render mesh and leaves road collision and route data alone. Large road meshes can fall back to Smooth when the voxel conversion exceeds its safety budget. Magnetic road voxel conversion retains the existing spline-based trim, paint, and emissive bands.

Vehicles exposes model style, the glow control for vehicle textures, and engine/tire audio. Driving exposes local camera follow and tilt, a default first-person or third-person view, and a link to supported server-validated driving assists when driving a vehicle. Performance exposes road frustum culling and detail reduction. Changes are stored on the current client.

## Current limits

- The in-world marking handles cover conventional generated approach markings. Per-lane arrow movement and inverted magnetic marking handles are pending.
- Per-junction guide visibility is wired to the conventional junction paint builder. The magnetic lane network is unchanged.
- The catalog reuses the existing modeled presets and Minecraft item icons. The specification's complete catalog of new models, freely placed special-marking icons, extra camera presets, and separate vehicle particle toggle are pending.
- Live PlotSquared and Complementary Reimagined were not verified for this checkpoint. Existing server permissions, saved roads, and rendering hooks were retained.
## Verification

- Java 21 build completed.
- 439 unit tests and 116 dedicated-server GameTests passed against Minecraft 1.21.1, NeoForge 21.1.248, and Create 6.0.10.
- Minecraft client fixture. all six tabs at Auto and 1–4, step controls, typed values, draft retention, build confirmation and Cancel, the /roads client settings command, and independent rendering toggles.
- The wrench screenshot shows the real in-world handle renderer at a selected conventional marking. Automated persistence coverage verifies quarter-block arrow offsets and conventional lane-guide visibility.
