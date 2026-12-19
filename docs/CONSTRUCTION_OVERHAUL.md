# Create: Roads 3.0.0-dev5-construction.1

Development checkpoint based on Merge 5.10. Target is Minecraft 1.21.1, Java 21 and stock NeoForge 21.1.248. The project retains its optional Create integration. Dedicated clients and servers must use the same JAR. The road edit protocol is 33.

## Construction

1. Place two Road Anchors. Use a Magnetic Road Anchor for floor, wall, or ceiling orientation where the deck should support magnetic adhesion.
2. Right-click A, then B with the Road Hammer. The Hammer shows the green construction preview. Sneak-right-click during anchor selection cancels the pending connection.
3. **Road Shape** contains the start and end lane counts, width, taper length and accessible anchor settings. Drag the inset to orbit and scroll over it to zoom. Scroll over the control column for more settings. Standard spline tools retain a 3.5-block default per lane.
4. **Road Customization** contains the standard road's physical surface selector, visual Copycat picker, surface palette and marking controls. Pick a block from the inventory, then apply. The inventory item stays in the player's inventory. **Reset texture** restores the material's default visual surface. For markings, select the median, either edge, or a particular divider.
5. **Roadside Décor** contains an edge preset picker. Add a layer, then set its side and coverage. Existing structural attachments are carried through a geometry or paint edit. Use separate layers for a rail and streetlights. Magnetic presets include barriers, guardrails, railings, streetlights, panels, ribs and LED strips.
6. Click **Apply**. Standard construction uses the existing footprint review and commit dialog. Magnetic construction sends the chosen span on Apply. To edit a built span, aim at it and use the Hammer properties key, **R** by default. Select the relevant segment before using **Delete segment**. Magnetic deletion requires removing dependent docked links first.

### Wrench stretch

In Creative, right-click near a decoration along the road edge with a Create wrench or a compatible tagged wrench. Right-click one of its blue 3D endpoint arrows. Aim along the same edge to move that end, then right-click to confirm. Sneak-right-click cancels. You can aim at the start or end of the road to reach full coverage. A layer on both sides shares its interval. Use separate left and right layers for independent intervals.

The server receives an attachment ID, revision and new interval. It checks the wrench, owner, build permissions, valid coverage, and attachment ownership before it applies the edit. Preview geometry updates locally and does not commit until confirmation.

## Changelog

- Standard and magnetic spans share the cubic evaluator, distance-based lane cross-section calculations, Hammer layout, attachment data model, and wrench interval edit. The transport-frame, upright road surface, and world intersection solvers keep their existing specialized geometry.
- Removed the voxel spline render path and its two client settings. Standard spline sections use their smooth meshes and retain the existing chunk culling, dirty mesh publication, and distance LOD. Magnetic surfaces retain their oriented frame meshes. Vehicle models and block-road prefabs retain their existing render modes.
- Standard spline validation, painting, artwork and lane attachments accept up to 16 lanes. Existing taper interpolation remains compatible with older saves. Taper controls support centered distribution and left/right lane retention. Wider standard splines use a larger, still bounded mesh budget.
- Magnetic start/end lane profiles feed the deck, vertical sidewalls, boost coverage, rails, cyan bands, steering target, projection, camera ray tests, and ordinary-road overlap. Junction mouths and turnout width use the local width. Magnetic edge décor follows the same transported frame, including inverted lamp orientation.
- Kept the two-click Hammer entry point for both anchor types. The magnetic draft now opens the same three-tab Hammer layout for review. Inset previews draw geometry and marking colors from the road or magnetic mesh. They are simplified shaded views.
- Standard Copycat art remains independent of physical Asphalt, Concrete and Dirt. The cached surface layer accepts a supported opaque block top sprite. Missing, animated, translucent and unsupported model outputs fall back to the base surface.
- The base standard renderer still publishes cached geometry by road and chunk. Magnetic draw geometry is cached by revision and junction state, including layered décor. Wrench preview regeneration is limited to changed intervals. The legacy standard and magnetic draw stages still differ, which leaves shader-specific lighting and shadow behavior to verify. No comparative FPS benchmark was collected.

## Save compatibility

Make a world and configuration backup before installing any development build. Test a copy first. Existing standard road, anchor, paint, junction and module IDs use the original save representation. Magnetic style stores optional end-lane, taper and decoration fields. Older styles restore their original uniform lane count, 32-block default taper setting and zero new layers. Old voxel settings are ignored, and the obsolete keys are omitted the next time client preferences are saved. There is no destructive world migration step.

New 11–16 lane spans and magnetic attachment fields require this checkpoint. Restore the backup together with the prior JAR if you need to roll back. Opening an edited copy in Merge 5.10 may lose new fields or reject widened roads.

## Verification scope

The packaged build passed **403 unit tests and 96 required dedicated-server GameTests** on stock NeoForge. The mod archive verification passed, including nested JTS and file integrity. Existing GameTests cover stock server construction, collision, standard junctions, magnetic grip and junction travel, ambient traffic, buses, scheduled dispatch, trailer docking and freight. The new unit tests exercise all 256 start/end count pairs under four lane-slot allocations, a wide standard taper through the geometry and paint builders, magnetic profile persistence and inverted attachments, and interval validation.

The 16 Blender fixtures include the 8→16 standard taper, 2→4 magnetic barrel roll, inverted lane reduction, both décor families, and the actual wrench arrow geometry. The sheets show exported meshes with studio lighting. They do not establish collision, routing, shader or native UI behavior. The optional Create runtime, exact Youer server, remote joins and dimension changes, and Complementary Reimagined are outside the verified environments for this checkpoint. The available display path could not start a usable native Minecraft client. The three tabs and wrench selection remain without native interaction captures.

## Remaining implementation

- Standard and magnetic centerline and cross-section math is shared. Full convergence of world topology, collision, AI navigation, and road construction storage is still open. Existing vehicle schedules run on the current standard network; autonomous magnetic bus and freight routing are still pending.
- Standard aligned connections can infer a taper in the section under construction. Other layouts, including magnetic links, use explicit end-lane settings. Automatic retapering of previously built neighbors, arbitrary manual lane mapping, and end-to-end merge behavior for all vehicles and junction layouts remain open.
- Copycat texture and independent marking controls currently cover standard roads. Magnetic physical surface selection, texture copying, independent magnetic marking variants and independent junction arrow, stop-line and crosswalk colors remain open. Native texture appearance, stretch-free one-block UVs for all magnetic surfaces and shader shadows/PBR still require work.
- The visual assets use solid studio materials for the inset and final Blender styling. The inset does not currently show atlas texture detail or full junction topology. Per-anchor grade/roll options are surface-specific, and whole-segment road-type conversion is unavailable.
- Hedges, a separately animated magnetic décor panel preset, standard secondary décor color, magnetic décor collision, and shared junction edge blending for magnetic décor remain open. Magnetic décor uses cached oriented meshes outside junction mouths.
- The prior short, steep standard ramp shoulder seam may still appear. Comprehensive native camera, inverted collision, material and GUI interaction testing remains open.
