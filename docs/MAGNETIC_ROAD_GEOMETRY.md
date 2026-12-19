# Create: Roads Magnetic Road Geometry

**Build 3.0.0-dev5-magnetic.1** · Minecraft 1.21.1 · Java 21 · NeoForge 21.1.248 · protocol 34

This update continues Construction.1. Magnetic decks use a graphite driving surface, a 0.42-block structural box section, and cyan inlays in the upper edge, outside wall and underside. Both road types retain the three-tab Hammer, the shared cubic evaluator and the distance-based lane layout.

## Changelog

- The magnetic renderer, construction inset and exporter use the same world-independent deck mesh builder. Top, underside, walls, inlays, warning bars and paint sample the same cross-sections. Camera picking and the standard-road overlap cutter use the revised shell thickness and sampled stations.
- Adaptive subdivision responds to tangent change, curvature and unwrapped roll. Parallel transport keeps the frame stable across vertical orientations. Roll eases in and out of each span. An inside-edge check rejects new or reshaped spans whose offset reverses along the centerline.
- The magnetic driving surface uses one-block longitudinal stations and lateral atlas tiles clipped to the deck outline. The junction patch and structural trim use solid materials. Standard Asphalt, Concrete, Dirt and Copycat still use the standard renderer.
- Asphalt transitions have two flashing amber warning bars. The structural inlays use the same warning stations. Boost pads use repeated pulsing gold inserts aligned to selected lanes. Existing single-lane and full-width selections keep their meanings. Multiple boost lanes can now be selected in the Hammer. Duration and acceleration use the existing vehicle code.
- The wall-junction builder drapes a shared deck farther along arms that leave the hub in a similar direction. Mouth underside geometry inherits the adjoining local normals. A cyan band follows the perimeter wall. The server validates whether a newly built shared-anchor junction can generate a deck.
- New spans can inherit endpoint counts from unambiguous aligned magnetic neighbors. Branches keep explicit settings. Existing anchor and road IDs remain in place.
- Magnetic streetlights have deck-mounted feet, lamp heads and a lens facing the driving side. Rail brackets use the swept road frames. Wrench endpoint edits keep the same spline-relative coverage model.
- Render faces are cached by link and grouped by section bounds for frustum culling. Camera-picking stations are cached separately. Visible magnetic faces still stream through the client renderer. One-block UV tiling increases face count.

## Root-cause analysis

| Asset | Finding and change |
| --- | --- |
| 09 Asphalt transition | The old transition used a single 0.22-block band over similarly tinted surfaces. Paired amber bars, edge inlays and distinct graphite and asphalt colors mark the entry. |
| 10 Lane-specific boost | The old pad covered the full selected lane continuously. Repeated gold inserts and dark mounts leave the white lane dividers visible. |
| 11 Wall to ceiling | The old view made a tapered ceiling look narrower than it is. The shell, road paint and lamp stations now use the same lane-width profile. The rendered lights extend away from the underside driving surface. |
| 12 Vertical drop | The old rail-opening rule suppressed lighting near ordinary end-to-end joins. Straight and curved spans now retain the edge lights at direct joins. Interior dock openings still clear the relevant edge. |
| 13 Barrel roll | The old roll advanced linearly in spline parameter and the thin silhouette read as a ribbon. The closed structural box, eased roll and common edge stations preserve the cross-section as the deck turns and intentionally widens. |
| 14 Rising corkscrew | The prior asset used two shallow-turn spans. The replacement uses four genuinely turning and climbing spans plus tangent approach and exit links built from regular mod anchors. The opposite-handed descending version is included in Blender. |
| 15 Vertical loop | Light gaps reproduced at older span joins. The inlays now continue through the quarters. The exported fixture uses 5-block decks with 8-block lateral center separation on the straight legs, giving 3 blocks of edge-to-edge clearance there. |
| 16 Wall junction | Two upward arms overlapped beyond the earlier cuts. The extended draped hub removes the detected arm-to-arm driving-surface contacts in this fixture. Two audit candidates remain at or within the shared-deck seams. |

## Construction

Use the existing Hammer and magnetic anchors. Click A then B, inspect the span in **Road Shape**, and apply. For a barrel roll, use a straight centerline and set the far anchor roll to 360 degrees. A shorter or tighter curve may fail the inside-edge check. For a corkscrew, turn and raise or lower successive anchors, incrementing their roll and maintaining compatible orientations where spans join. For a loop, offset the entry and exit for deck width and any décor overhang.

Under **Road Customization**, click the boost mode for off or full width. Use the lane cursor and toggle controls to select specific lanes, then pick the boost start and end stations on the road. Décor presets and the in-world wrench retain the existing side, spacing and interval controls.

## Verification

- The release build passed **407 unit tests and all 97 required dedicated-server GameTests** on stock NeoForge. A motorcycle completed an offset vertical loop, reached the inverted apex and exited on the far leg. Server tests also drove all three wall-junction exits and exercised inverted roll movement, vertical seams, schedules, buses and freight. Unit checks cover 1-, 2-, 4- and 6-lane rolls, tapering in both directions, bounds and UV scale, boost-mask persistence, and a folded span.
- The ten exported mesh fixtures were inspected in Blender. The inspection archive contains the face and UV audit and the precise scope of its triangle-contact test. The wall junction still has two contact candidates involving the shared-deck geometry. The check does not certify collision or watertight seams on arbitrary builds.
- The eight configurations have studio before-and-after views. The inspection archive has perspective, top, side, underside, close-up, wireframe and lane/turnout views. Blender studio materials and camera framing are for comparison. They do not reproduce Minecraft shaders.
- A preliminary server run failed the existing trailer-on-incline check before it passed the release suite. An intermediate strict hub check also rejected the multi-level wall fixture. The revised draped hub passed all three routes in the final server suite.
- No native camera-mode, Hammer or wrench session, remote multiplayer client, Create runtime, exact Youer server or Complementary Reimagined test was completed. Native darkness, windshield behavior and shader shadows remain unverified. Recorded mesh-generation timings are from the exporter process. They are not client frame-rate measurements.
- Standard topology and magnetic routing retain specialized paths. Manual lane mapping, retapering previously built neighbors, autonomous magnetic traffic, general deck-to-deck clearance validation and arbitrary 3D interior-dock stitching remain open. The rising and descending corkscrew fixtures passed mesh inspection. Actual vehicle driving through both corkscrews was not tested.

## World migration

Back up the world and configuration and try this build on a copy first. Use matching protocol-34 JARs on the client and dedicated server. The release does not require a destructive conversion, registry replacement or standard-road schema change. New magnetic boost pads may save an optional lane mask. Existing boost selection, anchors and road IDs are retained. Roll and shell geometry are recalculated from the saved anchor data. Near-clearance builds may look different with the new shell. Restore the backup if rolling back after authoring multi-lane pads or new junctions.
