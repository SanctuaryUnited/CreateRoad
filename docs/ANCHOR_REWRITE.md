# Create: Roads 0.4.0-dev1 — Anchor development build

Minecraft 1.21.1 • Java 21 • compiled against NeoForge 21.1.248.
Internal version: `0.4.0-dev1+anchors.1`. Network protocol 12. World schema 9.

## Build a road

1. Take **Road Anchor** and **Road Spline Tool** from the Create: Roads creative tab.
2. Place two Road Anchors. Their block positions determine the exact endpoint heights; centers are world X/Z + 0.5. Place them while facing the intended heading.
3. Hold the Road Spline Tool and right-click the first anchor, then the second. The **Road Section** editor opens with a live preview.
4. Set **Road**, **Markings**, and **Decorations**. New defaults are **3.5-block lanes**, **1.0-block shoulders on each side**, right-hand traffic, 1-block grid and 45° yaw. Choose **15°**, 90° or free yaw under Advanced; yaw is also accessible from the Road page. Grid supports 0.5/1/2/4/8/free, with separate vertical snapping.
5. Click **Apply**. Review vegetation highlighted green and solid deck obstructions highlighted red. Choose **Clear & Build**, **Build Without Clearing**, or **Cancel**. Terrain is never excavated automatically.

Each new anchor-to-anchor section is a separate road identity and can have its own lane count, surface, paint and attachments. Click a road to select it; **Shift + right-click** or **R** opens its editor. Scroll the menu if some controls do not fit your GUI scale. **Copy Style/Paste Style** stage appearance without copying another road's lettering placements. **Reset** stages the appearance defaults. Nothing is sent until Apply.

## Lane subanchors and branches

Child lane paths and small subanchor markers are generated automatically, including lane travel direction; they share one asphalt ribbon. There are no per-lane ticking block entities. They update when their parent section changes.

Click a visible lane subanchor to start a branch, then click a new parent Road Anchor. Alternatively aim anywhere along a road lane and press **B** to select that lane at the aimed parameter. The branch origin snaps to the selected construction grid, with a small explicit topology offset back to the exact lane path. Its initial heading follows that lane's travel direction. The resulting branch has its own editable identity.

Road centerlines crossing at compatible elevations still generate actual graph intersections. Grade-separated crossings remain separate. Parent/child guide curves do not create duplicate roads or intersections.

## Slope controls

**Advanced** has separate endpoint headings, banking, level connections, slope tension and transition length. New anchor connections default to level endpoints. Vertical easing is independent of horizontal Bézier geometry and holds exact endpoint elevations. Flat-ended climbs are monotonic, with a steady central grade when the transition lengths leave room. Transition length is based on horizontal endpoint separation, so curved-road travel distances are approximate.

Adjacent sections retain their own elevation profiles: building or adjusting a hill does not change a neighboring flat section. Existing topology validation protects attached branch origins. Connected anchor relocation is not offered as a group operation in this build; place anchors at the required heights before connecting them.

## Intersection markings

Open the section's **Markings → Move intersection crosswalks / stop lines**. Select an approach and use the **Crosswalks** or **Stop Lines** page. Controls include a numeric distance in blocks (`auto` restores automatic positioning), +/- steps, a draggable distance track, visibility, crosswalk depth and stripe spacing presets. Distances run outward from the intersection along the approach. Snapping options are 1, 0.5 and 0.25 blocks.

The pavement preview follows the road's curve/elevation. Apply saves the overrides; Cancel discards them. Reset restores the selected approach's automatic layout. Positions that extend beyond the current approach are rejected, rather than silently disappearing. Overrides survive world save/load. Cosmetic offsets reuse the physical junction boundary, keeping collision unchanged. A nearby shape change does not silently erase a stored override; reopen the editor to adjust/reset an invalid one.

This editor uses an on-screen drag track, not direct dragging of world-space paint handles. Existing Paint Roller boundary/stencil/text and individual decoration-section editors remain available through Advanced → Detailed Paint Roller controls.

## Decorations

Streetlights, guardrails, barriers and tunnel lights have independent Left/Right/Both/Off controls. Tunnels and overpasses have On/Off controls, because those structural profiles span the road. Choose steel/solid rails, tunnel profiles, streetlight styles and wall-strip/bulkhead/ceiling-strip tunnel lights. Enable a tunnel before its lights.

Manual decoration spans and gaps remain supported by the existing detailed Paint Roller editor. Source module identities and parameters are retained when merely editing a section. Decorative rails are not automatically added to new ramps or roads.

## Vegetation safety and workload

The scan uses the actual banked/sloped road ribbon at half-block resolution. It considers grass, ferns and flower blocks in the road's immediate vertical clearance. Trees, leaves, crops, solid terrain and structures are excluded. Elevated roads do not clear vegetation far below them. Solid geometry actually intersecting the sampled deck is highlighted red and remains in place.

Geometry preparation runs on the existing bounded worker. Server-world inspection is limited to 512 candidate reads per tick globally, at most 256 per scan; removal is limited to 64 candidate blocks per tick globally. A confirmation token is bound to the exact command, player and dimension, expires after 1,200 world ticks, and is consumed only after the road edit commits. Changed blocks are skipped. Clearing uses `ServerPlayerGameMode.destroyBlock`, including normal NeoForge/hybrid breaking protection. A canceled break leaves the plant in place. The menu can close while committed work continues; leaving the dimension stops remaining clearing.

## Existing worlds and legacy roads

Existing roads keep their saved widths, IDs and shapes; the new defaults do not resize them. To convert a legacy spline, select it and choose **Advanced → Convert legacy road to anchor sections**. Confirm the conversion. Each original cubic segment becomes a separate section. Exact cubic handles and grades, stencil parameters, bank and decoration spans are retained. The first section keeps the original road ID; additional section, anchor and continuation IDs are deterministic. Junction attachments are remapped to the matching section.

Conversion of active lane-count transitions and roads participating in multi-road ramp/group modules is explicitly rejected for now. Keep those roads in the retained legacy workflow; they remain usable. Overpass support planning runs again for split sections. Dashed marking phase can restart at section boundaries. Make a world backup before converting: this build has no conversion undo.

**Advanced → Legacy spline builder** retains the previous free-placement/edit/extend/ramp tools. The old settings screen has an **Anchor construction** button to switch back. Removing a physical construction anchor does not delete its roads; persisted road endpoints remain usable virtual ports. Use **Advanced → Delete selected section** to delete a road intentionally.

## Remaining scope

- No multi-anchor relocation/rotation or connected-network appearance batch command yet. Copy/Paste Style is section-by-section.
- No automatic conversion of an entire server network, conversion undo, or splitting of ramp/group topology during legacy conversion.
- Direct world-space dragging of crosswalk/stop-line geometry is not included; the numeric/step/drag-track editor works.
- Lane children remain constrained offsets of the parent; independent lateral reshaping of a child lane is not introduced.
- Extremely tight/reversed headings can fold pavement and crowd junction paint. The new regression prevents a topology exception, but does not automatically redesign such curves. Complex multi-branch junction appearance needs further refinement.
- Existing collision is a conservative half-block road raster and thin module bounds, not a continuous triangle physics solver. Actual IV wrapper tests cover road contacts; complete pack-specific vehicle driving/crash behavior is not certified.
- Shader rendering code is retained. This update's graphical QA uses vanilla rendering; Complementary Reimagined and the user's full mod/plugin pack need a separate visual/integration check.

See `ANCHOR_TEST_RESULTS.md` for the exact tests and environments exercised.

## Install/build

Use the same new JAR on the server and every client, replacing the old Create: Roads JAR. Keep one copy. Java 21, Minecraft 1.21.1 and NeoForge 21.1.248+ are required. Create and IV remain optional. Youer is a runtime target, not a required dependency. Do not downgrade a converted world to an older build that cannot read the new slope/anchor fields; restore the backup instead.

Build with `./gradlew build` (Windows: `gradlew.bat build`), run server tests with `./gradlew runGameTestServer`, and run the optional IV tests with `-PivTestJar=/absolute/path/to/IV.jar`. The optional native client fixture uses `./gradlew runClient -I tools/native-qa/anchors.gradle` in a graphical Java 21 environment. It creates a disposable test world and writes captures/status under `tools/native-qa/output`.
