# 3.0.0-dev6-universal.31

- Added one-way Racetrack Asphalt and Dirt / Sand surfaces, editable through the Road Hammer.
- Added anchor-based branching routes, circuits, sprints, mixed surface races, race cards with orbiting route previews, and Grand Prix rounds.
- Added participant starting grids, category and vehicle rules, checkpoint timing, personal bests, race sky controls, junction arrows, and a speed-sensitive racing line.
- Added racing décor presets and a manual checkpoint waypoint export. See SANCTUARY_RACING.md for commands and current compatibility boundaries.
- Race layouts and records are stored separately from the road network. Network protocol 51 requires matching clients and servers.

# 3.0.0-dev6-universal.30

- Refined the C8 Convertible in Smooth and Voxel. Both models have more tapered bumpers, rounder fender shoulders, a curved windshield frame, swept mirrors, and a slimmer rear spoiler.
- Updated the bumper insets, diffuser, lights, and inventory icon to match the revised body shape.
- The existing C8 item ID, color slots, wheel pivots, model dimensions, seating, and left-hand/right-hand-drive controls carry forward. Save format and protocol 50 are unchanged.

# 3.0.0-dev6-universal.29

- Added the two-seat Chevrolet Corvette C8 Convertible as a Street vehicle, with Smooth and Voxel models built in Blender, animated wheel pivots, an open cockpit, and shared V8 audio.
- Added a C8 inventory item and icon. The vehicle uses the existing independent 16-dye primary and secondary controls, orange-and-black original finish, and parked left-hand/right-hand-drive control. The cockpit, driver camera, and passenger swap sides together.
- The existing save schema and network protocol 50 are unchanged. The C8 has its own item and model ID. See C8_CONVERTIBLE.md for setup.

# 3.0.0-dev6-universal.28

- Reworked the modular railway crossing into a cantilever layout with separate twin-mast, footing, bracket and end blocks. Existing Hood Extenders use open truss geometry with a grated walkway.
- Added a separate curbside warning head with hooded round lamps and an optional 2 Tracks plaque. Overhead lamps use the same red lenses. Restyled the modular gate motor housings and pole base.
- Added buried crossing conduit to connect the independent curb and overhead assemblies to the same controller. The search budget counts connected assembly blocks. Existing crossing and traffic signal IDs are preserved.
- See CANTILEVER_CROSSING.md for setup and SERVER_COMPATIBILITY.md for verification.

# 3.0.0-dev6-universal.27

- Added modular railway crossing poles, bases, overhead extenders, flashing roof lights, and gates with and without emissive arm lights. Railroad Crossing crossbucks have legible lettering. Connected parts share the base's warning and release cycle. Crossing bases support left- and right-hand layouts and two single-note bell patterns.
- Added modular traffic signal controllers, poles, mast arms, signal heads and reversible turn arrows. The existing junction signal phases drive the heads and arrows.
- Added derived road infill and flangeways for parallel at-grade Create track in conventional roads. Nearby trains hold signalized road approaches red where the street-running track passes through a junction.
- Added separate local road defaults for standard and magnetic roads plus named décor presets and editable layer organization. Trusses are opt-in on new roads. New magnetic roads place guardrails with one shared Both layer.
- Connection protocol 50 is required for the new client/server behavior. The save data uses additive optional fields and keeps existing block identifiers. See CROSSINGS_AND_PRESETS.md for workflows and SERVER_COMPATIBILITY.md for test results.

# 3.0.0-dev6-universal.26

- Added paired stacked bridge piers and lower-deck guardrail setback. The survey accepts sufficiently parallel lower bridge spans with clear space on both outer ledges and at least four blocks of clearance.
- Added optional underside light panels to the Bridge Deck editor, with spacing and light level controls. Fixtures use the existing world-light ownership and cleanup system.
- Extended client Voxel rendering to generated road structures, attachments and fixture lights in addition to the existing road and vehicle options.
- Updated the connection protocol to 49 for the new bridge parameters. Existing world data retains its format and existing bridges retain their saved options.

# 3.0.0-dev6-universal.25

- Added stop lines on both approaches of the two-lane road at each terminal in the classic and inverted diamond blueprints. Applies to all highway widths, with a stop line before each approaching lane's crosswalk.

# 3.0.0-dev6-universal.24

- Added optional Road Embankment and Use Surface Layers checkboxes to conventional road and blueprint construction. Preview block placement and excavation together, then confirm or undo them with the road edit.
- Added built-in roundabout, diamond, inverted diamond and cloverleaf blueprints to the Road Wand. The highway layouts provide authored 4-, 6- and 8-lane variants, with adapted ramps and pier placement.
- Both ramp terminals of each diamond now have crosswalks across all four approaches. The arriving off-ramp has a stop line before its crosswalk. The two-lane road retains priority. Freeway merge and diverge markings remain separate.
- Embankment surveying respects protected plots and existing road clearance. Bridge decks, tunnel sections and magnetic roads are excluded from grading.
- Dedicated clients and servers use protocol 48. Existing road saves retain their data format.

# 3.0.0-dev6-universal.23

- Restored authored lane-divider and median paint on through roads at shallow merges and splits. Ordinary crossing paint and gore edge clipping continue to use their existing clearances.

# 3.0.0-dev6-universal.22

- Restored the conventional Bridge Deck preset to Road Hammer → Structures, with deck extension, thickness and pier controls. The existing server terrain survey generates pier foundations.

# 3.0.0-dev6-universal.21

- Inversion presets now go directly to build confirmation and place the exit anchor automatically with the correct mounting face and rotation.
- Confirmation requires clear exit space. Undo and redo track the generated anchor together with the spline.
- Client and server use protocol 47. Existing magnetic and inversion saves retain their format.

# 3.0.0-dev6-universal.20

- Added an Inversions tab when opening the Road Hammer on a magnetic anchor with no road connections.
- Added eight scalable presets with a live spline preview, mirrored layouts, and a suggested second anchor.
- Builds each preset as one magnetic segment with the normal build confirmation and undo workflow.
- Saved inversions preserve their authored route across appearance edits, sync, and reload. Client and server now use protocol 46.

# 3.0.0-dev6-universal.19

- Removed the “Start junction link here” button from the magnetic Road Hammer editor. Build magnetic junctions by connecting branches to the same anchor.

# 3.0.0-dev6-universal.18

- Rebuilt the Road Hammer with six sections, a responsive spline preview, and numeric stepper fields.
- Added separate marking and decoration pickers and a three-mode construction confirmation.
- Added writable per-connection lane-guide visibility for conventional junctions and quarter-block wrench movement for conventional approach paint.
- Added dedicated client rendering preferences at /roads client settings.
- Preserved the server-authored road and traffic network and the .17 crossing and streetlight systems.

# 3.0.0-dev6-universal.17

- Added dusk-to-dawn streetlights on conventional and magnetic splines. Both visible lenses and block light follow dimension time.
- Added placeable Traffic Signals, Railway Crossing Gates, and Railway Crossbucks.
- Added double-track train detection, redstone activation, animated gates, alternate red warning lamps, and two pitches of the vanilla Note Block Bell.
- Added paired opposing greens, crossing coordination, and braking for routed and assisted traffic.

# 3.0.0-dev6-universal.16

- Add optional roof beams and arch ribs with spacing and color controls.
- Smooth Standard Tunnel arch normals and remove internal Wall Cut roof cap faces.
- Preserve support blocks under the road deck and shoulders during excavation.
- Check both ends of retaining cuts and preserve short wall sections as terrain meets the roadway.
- Add optional PlotSquared v7 checks for build previews, commits and terrain history.

---

# 3.0.0-dev6-universal.15

- Keep off-screen tunnel posts, railings, and shells eligible to cast shadows into view. Applies to Standard Tunnel, Wall Cut, and Cubed Tunnel.
- Apply a small shadow-pass depth offset to reduce self-shadowing on thin attachments.
- Recess Wall Cut curb caps where they share a portal with a pier to avoid visible overlap.

---

# 3.0.0-dev6-universal.14

- Join matching flat-roof tunnels at covered intersections and clear junction shoulders and crosswalk landings.
- Add a shared junction light panel, improve tunnel block-light sampling, and render fixture lenses in an emissive pass.
- Add optional vehicle reverb for tunnels and retaining cuts through Sound Physics Remastered.
- Correct magnetic-road shadow culling and give magnetic streetlights real, adjustable block light.
- See [tunnel junction, lighting, and audio update notes](TUNNEL_JUNCTION_LIGHT_AUDIO_UPDATE.md).

---

# 3.0.0-dev6-universal.13

- Keep Wall Cut piers and retaining walls on clear shoulders through connected road sections.
- Survey retaining terrain across the selected span and slope the visible cap below terrain block tops.
- Measure Standard Tunnel height to the inside crown and add the enclosed, flat-roof Cubed Tunnel profile.
- Add profile-specific tunnel lights to the Road Hammer.
- See [tunnel connection update notes](TUNNEL_CONNECTION_UPDATE.md).

---

# 3.0.0-dev6-universal.12

- Add a shoulder-aligned Standard Tunnel, Wall Cut with one or both sides open, and terrain-height Wall Retained.
- Add White Concrete and Copycat textures, 3–16 block wall controls, and tunnel backing at the excavation edge.
- Add shared Build Options and conflict-aware undo and redo of cleared terrain.
- See [tunnel update notes](TUNNEL_UPDATE.md).

---

# 3.0.0-dev6-universal.11

- Share steel and LED edges on magnetic barriers and guardrails while retaining the mixed transition taper.
- Add staged Copy Appearance for colors, décor, and supports.
- Add magnetic routes to scheduled and ambient traffic.
- Allow assisted vehicles to pass through route obstructions and carry linked trailers on magnetic roads.
- See [the magnetic traffic update](MAGNETIC_TRAFFIC_UPDATE.md).

---

# 3.0.0-dev6-universal.10

- Add dual-sided local-normal support placement to the shared Road Hammer.
- Allow independent styles, sizes, spacing, range up to 128 blocks, colors, mounts and cross-bracing.
- Extend matching guardrails and full barriers through mixed asphalt approaches.
- Narrow the magnetic surface clipping tolerance and apply conventional pavement shadow-map depth bias.
- Preserve existing truss behavior on saved magnetic layers until converted in the editor.
- See [dual-sided supports and verification](DUAL_SIDED_SUPPORTS.md).

---

# 3.0.0-dev6-universal.9

- Add colorable steel grating and solid marking bands to magnetic spans.
- Add a separate X Underdeck Truss preset with underside and side bracing.
- Add full-width upper and lower crossbeams to both truss styles.
- Extend magnetic truss mounting searches to 128 blocks.

---

# 3.0.0-dev6-universal.8

- Fix a Road Hammer crash when choosing a decoration color. Minecraft dye colors are converted to RGB before saving decoration parameters.
- Apply the same conversion to conventional road marking colors.
- Keep the magnetic shoulder and barrier features from universal.7.

---

# 3.0.0-dev6-universal.7

- Keep magnetic lane edge lighting at the driving deck and add separate lighting at the outside of the shoulder.
- Add independent palette choices for both strips and the shoulder steel.
- Give magnetic barriers a continuous steel wall, recessed colorable LEDs, and collision under magnetic grip.
- Preserve existing magnetic road colors when adding the shoulder palette fields.
- See the [magnetic shoulder and barrier notes](MAGNETIC_SHOULDERS.md).

---

# 3.0.0-dev6-universal.6

- Add magnetic surface palette controls for deck, edge LEDs, median and lane dividers.
- Place new magnetic links with yellow double-solid medians, white lane dividers, cyan edge LEDs and both guardrails.
- Add a solid steel threshold, clear lane paint from it, and cap exposed magnetic guardrails with terminal posts.
- Add independently colorable underdeck trusses and mounts with ground, underwater, wall and overhead terrain searches.
- See the [Magnetic Truss update notes](MAGNETIC_TRUSS_UPDATE.md).

---

# 3.0.0-dev6-universal.5

- Skip roadside obstacle collision for vehicles with conventional Steering Assist locked onto a lane.
- Enforce two-way magnetic traffic and permit assisted lane changes within the current direction.
- Allow builders to assign the extra lane on constant-width odd-lane magnetic tracks.
- See the [driving assist update notes](DRIVING_ASSIST_UPDATE.md).

---

# 3.0.0-dev6-universal.4

- Keep mixed conventional-to-magnetic branches asphalt through the connected, same-grade overlap. The amber transition and steel track start beyond the joined shoulders.
- End magnetic trim and decorations at the asphalt approach. Keep the junction overlap free of magnetic deck hardware and markings.
- Add separate magnetic median and divider patterns to the shared Hammer. Use double-solid default medians on magnetic and conventional roads and retain explicit styles.
- Render physical road surfaces in Iris shadow passes while skipping raised lane-paint layers and visual surface overlays that can cast their own small shadows.
- Sync magnetic marking choices with protocol 36. See [mixed junction and marking notes](MIXED_JUNCTIONS.md).

---

# 3.0.0-dev6-universal.3

- Light magnetic lane dividers with the same full-bright path as the edge inlays.
- Draw opaque magnetic track geometry in the solid-terrain stage.
- Include the shared conventional and magnetic Hammer editor and décor palette.
- See the [lighting and editor notes](MAGNETIC_LIGHTING.md).

---

# 3.0.0-dev6-universal.2

- Use one Road Hammer screen for conventional and magnetic spline construction and editing.
- Share the décor catalog, layer controls and color palette, with compatible road-specific preset models.
- Apply a preset to an existing layer while retaining its identity and coverage.
- See the [unified editor guide](UNIFIED_ROAD_EDITOR.md).

---

# 3.0.0-dev6-universal.1

- Put Conventional and Magnetic construction modes on the Universal Road Anchor, retaining the legacy anchor save ID.
- Add in-world wrench rings for yaw, pitch and roll with 15-degree steps and guide previews.
- Add adjustable magnetic shoulders and tapered perimeter bands through shared junctions.
- See [the construction and wrench guide](UNIVERSAL_ANCHORS.md).

---

# 3.0.0-dev6-branch.4

- Continue authored magnetic roadside décor along the shared junction perimeter.
- Preserve open branch entrances and reuse existing decoration presets and geometry.
- See the [fork décor notes](MAGNETIC_FORK_DECOR.md).

---

# 3.0.0-dev6-branch.3

- Apply the existing magnetic steel texture and owning road tint to shared magnetic junction driving surfaces.
- Tile the texture in the local junction frame at one block per tile, retaining the existing deck shape and side finish.
- See the [texture notes](MAGNETIC_FORK_TEXTURE.md).

---

# 3.0.0-dev6-branch.2

- Generate a shared magnetic fork deck when two branches leave the same anchor.
- Preview and build the fork using the normal A → B, A → C Hammer sequence. An approach can join later.
- See the [shared-anchor guide](MAGNETIC_SHARED_ANCHOR.md).

---

# 3.0.0-dev6-branch.1

- Preview magnetic anchor links and deck branches on hover, then confirm with one destination click.
- Keep the three-tab Hammer editor available on a magnetic anchor draft using R.
- Validate aimed branch geometry before enabling confirmation.
- See the [branch workflow guide](ROAD_BRANCH_WORKFLOW.md).

---

# 3.0.0-dev5-magnetic.4

- Restore on-foot magnetic grip in integrated singleplayer and smooth walking and sprinting along magnetic deck sections.
- Keep direct wall seams continuous for players. See the [magnetic walking guide](MAGNETIC_WALKING.md).

---

# 3.0.0-dev5-magnetic.3

- Keep magnetic guardrails continuous through compatible two-arm connections on steep bends.
- Suppress redundant turnout surfaces at direct magnetic seams and sample actual branch openings exactly.
- See the [wall seam guide](MAGNETIC_WALL_SEAM.md) for the mesh comparison and update instructions.

---

# 3.0.0-dev5-magnetic.2

- Clip the draped junction deck at the outgoing arms and triangulate the constrained footprint.
- Show connected magnetic arms and their shared deck in the Road Hammer preview.
- Capture the three Hammer tabs in a native Minecraft client.
- See the [magnetic junction guide](MAGNETIC_JUNCTION.md) for installation and test results.

---

# 3.0.0-dev5-magnetic.1

- Graphite magnetic deck with a 0.42-block box section, integrated cyan inlays and block-scale driving-surface UVs.
- Adaptive transported frames, eased roll, aligned endpoint profiles and an inside-edge fold check.
- Paired amber transition warnings, pulsing boost strips and selected boost lanes.
- Extended draped wall hubs, oriented roadside mounts and section culling for cached geometry.
- Protocol 34. See [magnetic road geometry](MAGNETIC_ROAD_GEOMETRY.md) for construction, verification and migration.

---

# 3.0.0-dev5-construction.1

- Shared three-tab Hammer layout and orbitable construction preview.
- Smooth spline surfaces, shared 1–16 lane cross-section math, and editable magnetic tapers.
- Inventory-based visual surface selection and standard road paint controls.
- Traditional and magnetic edge presets plus wrench-operated interval handles.
- Protocol 33. See [construction guide](CONSTRUCTION_OVERHAUL.md) for migration and remaining scope.

---

# 3.0.0-dev4 — Clean asphalt / varied grain (2026-10-26)

Apply clean dye-neutral32px asphalt to static asphalt and shoulder blocks. Add eight equally bright grain layouts with position-seeded weighted rotations. Add default-on spline Clean/Classic texture preference, persisted client-side and switched without rebuilding geometry. Preserve all paint/data/collision/arrow systems; no protocol or schema change.393 unit tests and78 stock server GameTests passed; native/shader/Youer/IV appearance remains unverified.

---

# 3.0.0-dev3 — Three-way static arrow branch (2026-10-26)

Add one neck-to-three-head connector for straight + left + right arrows; new texture/model/item variant and Roller selection. Preserve all previous pieces and spline artwork. Expand connector/placement checks to cover the new part. Protocol22; existing save schemas unchanged.

---

# 3.0.0-dev2 — Segmented static arrows (2026-10-26)

- Add six real marking blockstate pieces: head, neck, corner, left branch, right branch and fork. Shared four-pixel edge ports support grid-aligned assemblies with independent rotation/dye/removal.
- Add configured creative-tab piece stacks and individual inventory sprites. The existing marking block/loot/persistence system is retained; no block entities are added.
- New prefab arrows place separate heads/necks, respecting section bounds, rotation and existing RHT/LHT/one-way settings.
- Keep old compact arrows readable in existing worlds. Keep spline arrow geometry and galleries unchanged.
- Add pixel-port/mirror tests and actual server tests for piece placement and prefab assembly orientation. Overall3.0 limitations from dev1 remain.

---

# 3.0.0-dev1 — 2026-10-26 (experimental, partial overhaul)

- Continue existing 2.3.1-dev4 source; preserve legacy tools, road identities, schema16 and optional integrations.
- Add six actual modular road material blocks and fourteen thin marking patterns, blockstate dye channels/custom flag, recipes, loot state copying, pixel assets, tint handlers and organized creative tabs.
- Add Road Prefab Tool with straight/intersection/parking plans, traffic/material options, staged ghost previews and reusable configuration presets. Server-authoritative, bounded background placement with survival material payment, progress/cancel, conditional queued undo/refunds and temporary loaded-chunk tickets.
- Add native modular Paint Roller controls: independent surface/marking channels, sixteen-color palette, pattern/rotation, family conversion, connected-family paint, eyedropper and copied channel presets. Preserve original spline Roller behavior.
- Add default voxel visual geometry conversion with cell rasterization, exposed stepped sides and structural cubes. Preserve actual spline paths and physical geometry. Add smooth option, detail/range/LOD preferences and textured surface atlas using actual Gray/Light Gray dye defaults.
- Add a limited exact-width Creative prefab-to-spline adapter and separately saved connection ports.
- Add directed hybrid route calculation and Road Map guide highlight, with loaded/bounded static capture and explicit spline/adapter topology.
- Protocol20 requires matching client/server build. Full universal customization, all adapter cases, full modular Wand editing, lane-level traffic and native acceptance remain unfinished. See HYBRID_3_STATUS.md and the new test report; older release notes below are historical.

---

## 2.3.1-dev4

Island shoulder clipping, continuous matching solid perimeter markings and closed guardrail seams. See ISLAND_BOUNDARY_FIX.md for tests, install instructions and actual limitations. 379 unit tests and 69 stock NeoForge GameTests with/without Create passed. Exact Youer/native/shader/IV tests were not repeated. Schema 16 / protocol 19 unchanged. Lithium remains incompatible in the reported setup.

# 2.3.1-dev3 — Decoration exterior/join fix

- Replace overlapping matching junction arm rails with a shared exterior path and complementary inside/outside clips.
- Share corner frames/inset, deterministic ownership and post stations; retain vertical clipped supports and actual final-face collision.
- Preserve effective style/color/side/span restrictions and independent behavior where no matching junction section exists.
- Add four geometry regressions and a server world-collision/clear-center/deletion regression.
- Preserve the dev2 crossing fix, worlds, presets, schema 16/protocol 19 and pinned dependencies. Current results and limits: DECORATION_BOUNDARY_FIX.md.

---

# 2.3.1-dev2 — Full-width crossing fix

- Fix crossing detection dropping connected railway graph edges that do not themselves cross the road centerline.
- Retain actual Create graph/node identities in immutable discovery snapshots; traverse connected candidates before existing exact road clipping.
- Cover all lanes and visible shoulders on wide, angled and curved crossings; preserve separate carriageways/medians and disconnected-track boundaries.
- Preserve existing roads, paint, track blocks, navigation, module IDs, schema 16 and protocol 19.
- Add five coverage unit tests and a real Create segmented-graph/eight-lane server regression. Current verification: CROSSING_WIDTH_FIX.md.
- No client/shader/actual train-traversal certification from automated tests.

---

# 2.3.1-dev1 — Automatic Create level crossings

- Add optional, signature-checked Create railway graph discovery, including sampled curved track spans between blocks.
- Automatically derive road-clipped crossing infill, recessed wheel channels and outer approaches from actual at-grade transverse intersections; preserve road points, paint, terrain and track blocks.
- Add server-authoritative overlay collision through the existing module/world collision path; no per-panel block entities.
- Refresh on track graph changes and road geometry changes, coalesce work and publish immutable worker results atomically after user edits.
- Keep stacked decks separate; support shallow crossing angles and multiple nearby standard tracks without duplicate panel area.
- Fix mixed polygon/line boundary contacts discovered by real Create GameTests before release.
- Preserve authored undo/export behavior by excluding derived crossings; retain stable module identities and clean up deleted/removed-track panels.
- Write schema 16/protocol 19 and read previous supported world data. Keep Java 21 and NeoForge 21.1.248 pinned.
- Retain all existing Phase 3 decoration/overpass features. No automatic gates, warning signals, traffic AI or tunnel revamp in this scope.

Current verification and limits: CROSSING_TEST_RESULTS.md and AUTOMATIC_CROSSINGS.md.

---

# 2.3.0-dev1 — Phase 3: roadside structures

- Added a decoration gallery to the current Paint Roller, with drawn icons and independent left/right toggles. Existing paint, stickers, crosswalks and presets remain.
- Added section start/end/length/move controls, snapped Point A → Point B ghost placement, split/gap/delete/reset and staged Apply/Cancel.
- Added graph-connected decoration routes across up to 16 road sections, with physical-side reversal and atomic server validation/undo. Visual overlap alone creates no connection.
- Added concrete barriers and steel guardrails with brown wooden posts; retained steel-post style and saved attachments.
- Added single-arm, double-arm and curved-arm streetlights. Pole heights start at 1 block and are limited by the current world's build height. Legacy LED/lantern data still loads. Fixtures have physical collision, emissive faces and owned vanilla light nodes.
- Added configurable overpass deck extensions/thickness and support spacing/width/length. New decks default to 2 extra blocks per edge; saved decks retain their footprint until edited.
- Added automatic foundations through water to a solid top face; manual support length remains available. Clear loaded columns only, with obstruction checks and no block replacement.
- Foundation work is limited to 8 candidate columns per server tick. New bridge previews show at most 8 representative candidate columns; full measurements are server-owned.
- Bridge-relative light bases fit within the deck. Widened junction envelopes share matching decks, avoid duplicate asphalt tops and carry their exterior structural sides.
- Decoration edits retain the existing asphalt/junction cache; changing a bridge envelope invalidates dependent fixture meshes.
- Fixed a JTS prepared-line predicate failure found by Youer's legacy parking-branch test: near-collinear vertical caps now use robust overlay clipping. Added parking-branch stress coverage.
- Save schema 15 reads existing worlds; protocol 18 requires matching clients/server. No new required mods or libraries.

# 2.2.0-dev2 — Parking expansion and connected lane colors

- Continue equal painted lane colors through actual connected junction regions; preserve exact neighboring colors and exterior edge customization.
- Add typed parking dimensions, automatic/manual multiple aisles, one-block minimums and world-bound frontage/depth instead of fixed lot size caps.
- Generate bounded pavement cells and connected short aisle sections in server-owned background jobs with progress, cancellation and one-operation undo.
- Add parking entrance/exit direction presets, affected-stall preview and cached parking port lookup for tool indicators.
- Preserve retained aisle paint and connected ports; delete associated lot geometry together; keep unsupported Wand parking transforms/import blocked.
- Persist a frontage identity ledger for distant endpoints; preserve older parking modules and world data. Write schema 14, match protocol 17.
- No roadside decoration or vehicle AI additions. Details and practical limits: PARKING_EXPANSION.md.

# 2.2.0-dev1 — Parking and placement

- Add persisted horizontal/vertical lettering and number layouts, upright per-character stacking and selected-gallery previews. Retain the existing licensed Japanese font.
- Add lane-locked world placement with staged previews, 0.5/1/free arc-distance snapping, whole-footprint selection/highlighting, duplication and all-lane alignment.
- Validate complete new sticker footprints and show invalid placement borders; expose Allow clipping and preserve existing clipped artwork.
- Add creative Parking Lot Anchor and derived cyan Parking Aisle Subanchor blocks/models. Frontage A/B creates a previewed rectangular paved lot with adjustable back side, depth and stall width.
- Use actual two-lane road aisles, stable automatic ports, branch topology, cached parking meshes, world-query collision and persistent synchronized module data.
- Include the whole lot in optional grass/flower clearing confirmation. Keep all other terrain.
- Add existing lot layout editing, queued authoritative commits and undo. Protect connected aisle positions and block unsupported parking frontage transforms/import.
- Fix parent attachment request generation for intermediate control points, supporting automatic aisle parents as well as lane children.
- Read previous save schemas; write schema 13. Match protocol 16 on both ends. No mandatory new dependency.
- Keep previous road, junction, collision and gallery fixes. Limit the initial parking version to the scope documented in PARKING_AND_PLACEMENT.md.

# 2.1.0-dev4 — Lane Sticker Gallery Fix

- Fit sticker cards to GUI scale instead of hiding the entire gallery at 1080p / scale 4.
- Move paging above the cards and compact lane/category/search controls.
- Preserve all 16 stickers, dev3 arrow assets, road data and paint settings.
- Add 12 layout regressions and native scale 3/4 gallery selection/Apply tests.
- 313 unit tests; 56 required server tests each on NeoForge/IV and Youer/IV; full native paint/save/reopen workflow passed.

---

# 2.1.0-dev3 — Arrow correction patch

- Replace eight arrow silhouettes with continuous outlines and triangulated road meshes.
- Correct mirrored driver-relative left/right artwork and lettering.
- Clip rotated/large arrows at lane edges instead of squeezing their vertices.
- Preserve saved sticker identities/settings and existing paint/transition functionality.
- 301 unit tests, 56 required server tests each on NeoForge/IV and Youer e3158632/IV; native forward/reverse captures and save/reopen checks.
- Shader-pack verification and the short steep ramp seam remain outstanding.

---

# 2.1.0-dev2 — Paint & Lane Transition Stabilization

- Allow explicit two-way tapers; enable the profile when only start lane count changes.
- Reset shoulder target and copied RGB override when selecting a different lane.
- Handle invalid unfinished gallery input as an editable error.
- Add 12 taper regressions, a queued build/persistence/undo server test and native editor regressions.

- New paint-only Roller creative item and current-style editor; separate Crosswalks and Lane Stickers tabs.
- Hard per-lane color regions, exact paint ranges, no RGB blending in junctions; neutral junction cores.
- Independent line styles/colors/dimensions, fresh arrows/symbols, number strings and Japanese glyph rendering.
- Editable crosswalks and approach stop bars, paint-line clearance, previews, local presets, Copy Style, Cancel and Undo/Redo.
- Paint uses its own cache; accepted Roller transactions retain authorization across tool changes.
- Hammer lane transitions with odd-side choice, balanced even differences, length validation, working child slots and connected-child protection.
- Read schemas 1–11, write schema 12/protocol 15; keep legacy sticker retirement and original checkpoints.
- 292 unit tests; 56 required server tests each on stock NeoForge/IV and Youer e3158632/IV; native painting/save/reopen/dimension tests.
- Known short steep ramp seam and unverified shaders/full user pack/OS IME documented in PAINT_UPDATE_TEST_RESULTS.md.

---

# 2.1.0-dev1 — Paint & Lane Transitions

- New paint-only Roller creative item and current-style editor; separate Crosswalks and Lane Stickers tabs.
- Hard per-lane color regions, exact paint ranges, no RGB blending in junctions; neutral junction cores.
- Independent line styles/colors/dimensions, fresh arrows/symbols, number strings and Japanese glyph rendering.
- Editable crosswalks and approach stop bars, paint-line clearance, previews, local presets, Copy Style, Cancel and Undo/Redo.
- Paint uses its own cache; accepted Roller transactions retain authorization across tool changes.
- Hammer lane transitions with odd-side choice, balanced even differences, length validation, working child slots and connected-child protection.
- Read schemas 1–11, write schema 12/protocol 15; keep legacy sticker retirement and original checkpoints.
- 280 unit tests; 55 required server tests each on stock NeoForge/IV and Youer e3158632/IV; native painting/save/reopen/dimension tests.
- Known short steep ramp seam and unverified shaders/full user pack/OS IME documented in PAINT_UPDATE_TEST_RESULTS.md.

---

# 2.0.4-phase1-fix3

- Limit default original-edge restoration to open profile cuts; remove stray white strips inside shared junction asphalt.
- Clip explicitly customized outer edge patterns to the actual merged lane exterior; retain saved styling.
- Correct supporting-plane height interpolation for thin triangular faces, including far-coordinate draping regressions.
- Preserve save schema 11/protocol 14, NeoForge target 21.1.248 and current tool behavior.
- 236 unit tests; 53 required GameTests each on stock NeoForge/IV and exact Youer/IV; native workflow/save/reopen and day/night diagnostic captures.
- Exact screenshot worlds, Complementary shaders and full user pack unverified; very short steep ramp seams remain. Phase 2 not started.

---

# 2.0.3-phase1-fix2

- Separate different-height ramp endpoint patches while retaining through-road hillside grouping.
- Partition shared-ramp arc ownership and track neighbouring attachment limits in geometry cache keys.
- Bound shared shoulders to the exterior width; fix excessive brown gore fill at default lane/shoulder dimensions.
- Remove generated transverse white caps and exposed end-cut fascia; restore longitudinal stripes and union same-color paint.
- Preserve schema 11/protocol 14, tool workflows, Deselect and NeoForge target 21.1.248.
- 220 unit tests; 53 required GameTests on stock NeoForge/IV and exact Youer/IV; native workflow/save/reopen checks.
- Known limitation: very short steep ramps can still have a shoulder/height seam. See PHASE1_FIX2_TEST_RESULTS.md before installation.

---

# 2.0.2-phase1-fix1

- Publish connected road/asphalt/paint/junction GPU buffers together; retain the old connected scene until ready.
- Clip explicitly styled branch edge stripes against the connected parent's drivable lanes while retaining saved styles and elevation separation.
- Remove the legacy construction screen and its entry links; return settings navigation to the Hammer.
- Add shared Deselect button and Backspace action for Hammer/Wand/Axe, preserving clipboard/presets and submitted jobs.
- Keep schema 11/protocol 14 and NeoForge target 21.1.248. See PHASE1_FIX1_TEST_RESULTS.md for all measured checks and limitations.

---

# 2.0.1-phase1 — anchor reliability and Roller retirement

- Fix duplicate shared-parent connection requests; coalesce actual shared nodes and update all road references atomically.
- Unify parent/child selection, remove Branch Mode controls, add clear rejection feedback and 96-block physical-parent targeting.
- Correct anchor model orientation and reserved-NBT-key identity loss, with conservative legacy identity recovery.
- Add construction-only settings copy/paste and independent endpoint tangent controls; preserve earlier sections when branching.
- Add bright-green Hammer and light-blue Wand fills/borders; reset stale invalid-preview state after valid targeting/cancel.
- Correct converging junction median clipping while preserving ordinary continuation stripes and saved line settings.
- Retire the old Roller UI/inputs and sticker rendering/assets; migrate placed stickers out of saved roads without resetting other fields.
- Retain Wand/Axe operations, remove inventory control hints, and restrict vegetation removal to grass/flowers.
- Protocol 14, schema 11. See PHASE1_TEST_RESULTS.md for actual checks and limitations; later Roller/decor/tunnel/UI phases remain pending.

---

# 2.0.0-dev1 — four-tool workflow and decoration correction

Continues `0.4.0-dev1+stripe-joins.1`; compile target remains NeoForge 21.1.248 / Java 21 / Minecraft 1.21.1.

- Correct vertical-face junction clipping, including matching collision. Clear crossing/ramp mouths instead of leaving X-shaped or floating rail faces.
- Build compatible authored decoration connectors along rounded exterior boundaries; require real topology, matching effective style, side, elevation and authored span. Preserve original parent presets and independent manual gaps. Do not grow overpass undersides across an undecorated road.
- Keep mismatched tunnel profiles independent at openings; retain exterior fixtures while clearing actual tunnel junction mouths.
- Add shared native tool panel style and Road Hammer, Paint Roller, Road Wand and Road Axe workflows. Retain the old construction item registry ID while renaming its display/texture.
- Add every lane count 1–10, explicit forward/reverse distributions, right/left traffic and 15° new-road/anchor defaults. Preserve saved old settings.
- Add persisted per-lane dye colors and independent physical-side shoulder appearance. Preserve these fields when editing stencils/boundaries or copying legacy section styles.
- Add independent left/right edge editing without mutating the opposite side of a former BOTH attachment. Add actual fence, curb, sidewalk and roadside sign-panel meshes/collision; expose configurable light spacing, height and brightness.
- Add left-or-right/U-turn, yield, parking, bus and bicycle stickers plus parallel/ladder/continental crossing patterns using the same polygons for thumbnails and world paint.
- Fix Parent → Child UI selection so the destination becomes an actual lane attachment and the original starting parent remains selected.
- Add inert road/anchor multi-selection, drag-box selection, connected selection, clipboard transformations, staged cut/move, duplication and named portable blueprints. Fresh IDs on paste; protect unselected connected roads.
- Delete only selected edges and their dependent modules; preserve surviving multi-road junction participants. Real parent-block destruction removes incoming and outgoing incident edges.
- Cache repeated junction vertex heights with a bounded thread-safe map; reuse full-coverage overpass footprints, skip polygon construction outside clip envelopes and avoid redundant solid-color blend searches. Correct tapered-shoulder geometry cache invalidation.
- Add server-authoritative 15° anchor yaw rotation/reset/undo, preserving positions/elevations. Reproject bounded interior attachments; reject changes that would detach a lane branch.
- Add bounded conflict-aware per-tool undo/redo, atomic server queue integration and background blueprint I/O. Marker synchronization uses one anchor index and skips appearance-only edits.
- Schema 10 reads previous schema 1–9 data; network protocol 13 requires matching clients/server. No Create or IV dependency added.

Actual test scope and unresolved behavior are recorded in ROADS_2_TEST_RESULTS.md and ROADS_2_LIMITATIONS.md. Earlier changelog follows as history.

---

# 0.4.0-dev1+stripe-joins.1 — connected stripe mesh

- Stop erasing median/divider/custom-edge stripes at ordinary two-arm endpoint connections.
- Keep intersection paint clearing for true branches, ramps and crossings with three or more arms.
- Derive the paint clearing area from each graph node's actual participating roads, so a nearby intersection sharing a cached patch does not cut a continuation seam.
- Cache the paint mask alongside unchanged pavement geometry; preserve stripe colors, widths, configured dash gaps and cosmetic deck reuse.
- Add seven end-mesh geometry regressions and an opt-in native shared-anchor client fixture. Keep QA classes out of distribution JARs.
- Preserve road/world data and physical geometry; schema 9, protocol 12 and NeoForge 21.1.248 unchanged.
- See STRIPE_JOIN_FIX.md for actual validation results and remaining limitations.

# 0.4.0-dev1+anchors.1 — Anchor construction rewrite

- Add placed, non-ticking Road Anchors and automatically derived lane subanchor models.
- Build and edit independent anchor-to-anchor road sections; share one asphalt ribbon across child lanes.
- Add simple Road / Markings / Decorations pages, scrollable Advanced controls, Copy/Paste Style, Reset and deliberate deletion.
- Set new-road lanes to 3.5 blocks and shoulders to 1.0 block per side; retain existing saved dimensions. Expose 15° yaw and all existing snapping modes.
- Add independent vertical grade ramps, level endpoints, slope tension and transition lengths without changing horizontal curves or neighboring roads.
- Branch from a clicked lane subanchor or any aimed child lane; preserve lane travel heading, grid alignment and actual connection topology.
- Retain automatic same-level intersections and grade-separated roads.
- Save independent per-approach crosswalk/stop-line offsets and appearance, with live previews, numeric/step/drag-track controls and validation.
- Add server-confirmed vegetation previews, terrain penetration indicators and protected, bounded clearing after road commit.
- Add explicit legacy section conversion retaining exact cubic geometry, stencil positions and module spans; reject unsupported ramp/group/transition conversions.
- Fix painted connected-road/shoulder collision using physical surface geometry instead of render-color filtering.
- Repair zero-area self-crossing marking faces before junction clipping; prevent tight-curve child branches failing with a topology exception.
- Verify mod archive resources, nested JTS and entry CRCs during Gradle check; keep native QA drivers out of the distributed JAR.
- Preserve existing Paint Roller, ramp, tunnel, overpass, lighting, collision and optional IV foundations. Schema 9 / protocol 12.
- See ANCHOR_REWRITE.md for remaining scope and ANCHOR_TEST_RESULTS.md for verified environments.

# 0.3.0-dev2+server-collision.1 — dedicated-server collision

- Fix overlay collision missing from world queries used by movement-packet validation.
- Preserve slope/step-up collision, solid/steel guardrails, authored gaps and deletion.
- Recognize overlay support in floating-player checks.
- Add optional signature-gated hybrid-server validation hook and read-only operator diagnostics.
- Record Youer as a future patch compatibility target; exact Youer runtime remains unverified.
- Preserve save schema 8 / protocol 11 and existing geometry/data. See SERVER_COLLISION_FIX.md for tests, installation and limits.

# 0.3.0-dev2 — Tunnel exit shell hotfix (2026-10-16)

- Removed generated box-shaped tunnel junction chambers and broad flat roofs.
- Retained Box/Arched/Circular shell profiles through on/off ramps and regular exits.
- Added lined, physically open exit apertures without copying a tunnel onto an uncovered ramp.
- Joined connected tunnel skins directly; retained explicit Open junction roofs, partial spans, grades and banks.
- Preserved road/module data and the ramp decoration hotfix; schema 8 / protocol 11 unchanged.
- Added seven unit regressions, four actual-player server movement tests and opt-in vanilla/Complementary native client validation. See TUNNEL_EXIT_FIX.md for exact scope and limits.

---

# Ramp decoration hotfix — 0.3.0-dev2

- Fix generic junction boundary beams replacing parent guardrail/barrier geometry after adding on/off ramps.
- Preserve original steel posts, bollards, section ranges, colors, sides and banked/sloped placement.
- Keep parent presets off undecorated child ramps. Open only the actual overlapping connected-road mouth, with matching collision.
- Keep exterior streetlights by testing pole positions instead of broad junction-center inclusion.
- Cache prepared decoration clipping footprints once per junction profile.
- Add seven regression tests and an opt-in native create/reconfigure/delete ramp fixture. Schema 8 / protocol 11 / NeoForge 21.1.248 remain unchanged.

# Decoration and lighting checkpoint — 0.3.0-dev2

- Add the native Paint Roller attachment gallery with voxel icons, independent left/right buttons, staged previews, Apply/Cancel and reset.
- Support existing roads, in-progress road drafts and session defaults for future roads.
- Move tunnel profile, height, roof and span controls and overpass span/pier spacing controls out of Road Details into the Paint Roller. Ordinary road settings preserve all attachments.
- Add LED, curved-arm and lantern streetlight fixtures with height, spacing and brightness settings.
- Add wall-strip, industrial bulkhead and ceiling-strip tunnel lighting, independently configurable on either or both sides.
- Generate fixtures along curved, sloped and banked spline geometry; limit interior lights to actual tunnel spans and leave junction openings clear.
- Add server-owned, non-ticking vanilla light nodes, shared-cell ownership, air-only placement, bounded updates, loaded-chunk reconciliation and cleanup. Terrain and unowned light blocks are preserved.
- Cache light fixtures and emissive sections separately from asphalt. Retain GPU asphalt buffers during attachment-only edits and reuse unchanged tunnel/overpass geometry and server-measured piers.
- Preserve the manual decoration section/gap editor and Phase 2 marking/stencil/Japanese text features.
- Add schema 8 module persistence and packet protocol 11; keep NeoForge 21.1.248 and Java 21.
- Add lighting unit tests, dedicated-server GameTests and opt-in native gallery/night-lighting QA.

# 0.3.0-dev2 — Phase 2 checkpoint

- Persist independent edge, median and interior-divider marking sets with seven patterns, visibility, pair direction, RGB colors and precise widths/dash/gap/stripe spacing. Whole-set hover/click selection and multi-set property editing preserve unrelated values.
- Replace the basic stencil chooser with a scrollable visual gallery using actual mesh silhouettes, categories, search and local saved presets.
- Add straight+left/right arrows, horizontal STOP and complete numeric stencils, plus character spacing, rotation, lane-relative position and scale controls. New placements require explicit Apply; Cancel does not change the road.
- Expand Japanese/Unicode glyph coverage using OFL-licensed Noto CJK JP bitmap data; retain existing glyph appearance and travel alignment. Native committed Unicode and clipboard paste are tested; IME composition remains unverified.
- Stop decorative guardrail generation in new overpasses and their junction boundaries. Migrate old rails into editable saved sections without silently removing existing decorations.
- Add manual steel guardrails, concrete barriers and bollards to Paint Roller decoration editing: independent ranges/IDs, sides, lengths, move, extend/shorten, split, gaps, color and deletion. Preserve sections through Road Details Apply; remove deleted section collision.
- Separate asphalt and paint render caches. Paint/stencil changes retain unaffected asphalt buffers; decoration edits rebuild their module meshes independently. Coalesce preview geometry on workers.
- Respect independent edge overrides at junction approaches; avoid generating both a continuous border and duplicate per-road edge stripes.
- Validate revisions, ownership, distance, ranges, identities and geometry limits on the server. Decoration IDs cannot collide with road/junction/render-layer identities or overwrite another road’s module.
- Isolate asynchronous GameTest fixtures into separate named batches to avoid cross-fixture network snapshot churn. Save schema 7 / network protocol 10; clients and server require the same checkpoint.

See PHASE2_REPORT.md and VALIDATION.md for final test results and limitations. Phase 1 history follows.

---

# 0.3.0-dev2 — Phase 1 checkpoint

Minecraft 1.21.1 · NeoForge 21.1.248 · Java 21. Based on the existing 0.3.0-dev1 project.

## Performance

- Calculate each junction arm's clipping mask once, then use prepared containment/disjoint tests before robust boundary clipping.
- Index junction deck triangles for paint draping; combine contiguous same-color glyph strips while retaining color layer order.
- Index sampled spans for junction heights, preserving nearest-span tie ordering and bank interpolation.
- Reuse physical junction foundations on traffic/paint edits; traffic-only edits also reuse existing asphalt deck faces.
- Build simple ribbon footprints directly from their exact perimeter, retaining robust per-cell union for folded or self-intersecting ribbons.
- Reuse tunnel/overpass/barrier meshes and their sections across traffic/paint revisions with unchanged physical boundaries.
- Precompute Bezier handles and invariant tunnel profiles; share arc lookups and avoid stream allocations in collision bounds.
- Add the opt-in `meshBenchmark` task and reproducible fixtures. See PERFORMANCE.md for measured results and limits.

## Geometry and editing

- Correct GPU section origins from 64-block to 16-block units, matching the actual section grouping and reducing large-coordinate float precision loss.
- Remove per-segment hashed color bands so changing LOD does not change the asphalt grain pattern.
- Partition ordinary asphalt and shoulder surfaces into adjacent ribbons instead of placing asphalt underneath a nearly coplanar shoulder layer.
- Add persisted one-way flow for 1, 2, 4, 6 and 8 lanes, reverse flow, white one-way dividers and lane direction guide arrows.
- Add Merge / Split Workshop: staged flow settings, end lane count, taper length, cancellable in-world preview and Apply.
- Ease lane additions/drops over an adjustable final stretch of a spline. Pavement, shoulders, dividers, collision, tunnel/overpass widths, supports and lane references use the changing profile.
- Extend ramp controls to 8–64-block merge lengths and 5–45-degree departure angles. Explicit ramp handles retain the selected angle even with 45-degree construction yaw snapping.
- Follow the parent curve and slope when seeding ramps, including a parallel auxiliary section. Existing ramp reconfiguration remains supported.
- Detect shell spans that overlap a junction even if the module does not cover the junction's origin. Clip the corresponding parametric arm, retain other elevations, and keep exterior walls within applicable module spans.
- Normalize mixed-dimension touching paint before planar overlay to prevent a junction build failure exposed by one-way markings.

## Compatibility

- Save schema 6 reads schemas 1–5. Old roads retain their prior flow and width; no automatic world-wide conversion.
- Packet protocol 9 requires dev2 on both client and server.
- Original dev1 archive remains unchanged; this is a separate Phase 1 project/build.
- Phase 2 Paint Roller overhaul and manual-only decorations, and Phase 3 group/multi-deck tools, are not included yet. See UPDATE_PLAN.md.

---

# 0.3.0-dev1 — junctions, ramps and Paint Roller

- Fix background traffic conversion surviving settings Apply, menu closing and held-item changes. Separate job IDs/progress/cancellation; queue a settings edit behind conversion and rebase unchanged geometry.
- Clip tunnel/overpass/solid barrier shells and collision to shared junction boundaries. Add ground barrier sides and open/enclosed shared tunnel roofs. Cache prepared shell masks.
- Add restrained dotted lane guides and ramp chevron treatment. Blend road tint through shared pavement and retain colored approach paint.
- Extend parent/child lane groups to two-lane roads; preserve explicit child-lane branch references and grid anchors.
- Add merge-first on/off ramps with taper/heading/auxiliary-lane controls, saved module links and independent one-way direction. Reconfigure/reposition an existing merge while retaining highway points and ramp identity.
- Add stacked-deck selection/focus (K), sampled clearance warnings and retained obstruction-aware piers.
- Add Paint Roller item/native 16-color gallery: asphalt/shoulder tint, separator designs, lane/grid-snapped custom stencils, Japanese/Latin lettering, and select/edit/remove operations.
- Save schema 5 reads 1–4; protocol 8 requires matching clients/server. NeoForge remains 21.1.248.
- Validation: 102 unit tests, 23 dedicated GameTests with actual optional IV, standalone checks, and native vanilla/Complementary client workflows. Full-city performance and full vehicle-pack driving remain unverified.

# Changelog

## 0.2.3-dev1 — 2026-10-16

- Added persisted Right-hand / Left-hand traffic with right-hand defaults, physical compass-correct lane directions, corrected left/right turn classification, traffic-aware inner/outer turn lanes and outgoing one-way exit filtering.
- Kept old worlds left-hand until explicit conversion; schema 4 reads schemas 1–3. Packet protocol 7 requires matching clients/server.
- Added Details → Traffic with a single-road setting and queued nearby conversion: 16/32/64/128-block radii, whole-spline selection, owner/operator validation, eight-road batches, progress and cancellation retaining completed batches.
- Prepared server connection plans, junctions, module meshes and collision on immutable worker snapshots. Revalidated epochs/permissions at commit and installed authoritative geometry/collision together. Bounded affected overpass terrain sampling to two modules per tick.
- Added coalesced asynchronous client geometry, crossing previews, road previews and road LOD preparation. Old GPU meshes remain during replacement preparation.
- Shared a soft 2 ms / 2,048-quad upload/relighting budget across roads, junctions, modules and shader passes; split sections into at most 512 quads. Preserved shader/native pipeline state and used conservative spline-hull visibility bounds.
- Reused collision shapes for traffic-only changes. Added physical-direction, migration, snapshot-isolation, stale-work, section-budget and queued server regressions. Retained the optional IV 24.0.0 adapter.
- Passed 86 unit tests, 19 GameTests with IV, and native client workflows with vanilla rendering and Complementary Reimagined. See VALIDATION.md for scope and limits.

## 0.2.2-dev-iv1 — 2026-10-16

- Added optional Immersive Vehicles 24.0.0 collision queries for overlay roads, junctions and module colliders. Wheel contacts merge with IV’s native collision depths; overlap checks also see newly placed roads despite IV’s block-air cache.
- Preserved IV’s signed motion corrections, clamping and native block contacts.
- Marked synthetic road contacts by object identity so IV treats them as unbreakable solids, without reclassifying or breaking terrain/water at the same coordinates.
- Added version-sensitive wrapper signature checks, six adapter regressions, and three optional tests calling the actual IV wrapper on a dedicated GameTest server.
- Retained NeoForge 21.1.248, save schema 3, protocol 6 and the 0.2.1 shader fix. This is a collision development build, with full vehicle-pack driving still unverified.

## 0.2.1 — 2026-10-15

- Fixed roads disappearing with Iris and Complementary Reimagined. With a shader pack active, cached road, junction and module meshes now use Minecraft's standard entity-cutout shader pipeline, white albedo texture, full lightmap/texture coordinates and surface normals. No shader loader or pack is required or bundled.
- Retained the lit vanilla road shader as the no-pack fallback, preserving day/night lighting and correct camera-relative fog for cached section-local vertices.
- Keyed GPU cache invalidation to the active vertex layout. Compatible shadow/main programs share buffers; shader on/off toggles refresh them. Draws resolve the active program each time instead of holding a stale shader after a reload.
- Restore framebuffer, texture units, shader selection and color after rendering so enclosing terrain/shadow passes retain their state.
- Corrected triangle/side-wall/tunnel/deck face orientation for shader lighting. Added six geometry regressions for slopes, banking, large-coordinate junctions, tunnel profiles, shoulders, overpass faces and degenerate normals.
- Kept NeoForge **21.1.248**, saved-data schema 3 and packet protocol 6. Existing 0.2.0 roads need no migration.
- Exact shader setup, graphical checks and remaining limits are recorded in `VALIDATION.md`.

## 0.2.0 — 2026-10-15

- Kept Minecraft 1.21.1 / NeoForge 21.1.248 / Java 21.
- Added topology-derived turn-arrow paint, incoming white stop bars and zebra crosswalks, with independent road-approach switches.
- Added editable Box, Arched and Circular tunnel shells, configurable height/span, open bores and physical shell collision.
- Added editable overpass deck undersides, physical guardrails, configurable spans/spacing and server-measured piers that avoid roads below.
- Added parent/lane-child spline groups for roads wider than two lanes, deterministic child IDs, bank-aware lane curves and cached editing guides.
- Added the native Details editor with staged Paint/Tunnel/Overpass/Lane group controls and one atomic Apply operation.
- Added module snapshots/deltas, deletion cleanup and cached module geometry/collision. Extended collision indexing to all sectors touched by larger module shapes.
- Saved-data schema 3 reads schema 1/2; packet protocol 6 requires matching clients and server.
- Fixed stale tool-use cooldowns when changing worlds and duplicate native-menu background blur.
- Passed 65 unit tests and 13 dedicated-server GameTests. In-game checks covered module Apply/Cancel, paint toggles/Reset, lane guides and save/reload; actual captures are included. See VALIDATION.md.


## 0.1.4 — 2026-10-15

- Kept Minecraft 1.21.1 / NeoForge 21.1.248 / Java 21.
- Added automatic intersections when new/edited road splines cross at the same height, including interior curved spans.
- Added adaptive cubic bounds, cached spatial search and exact parameter refinement; overpasses, parallel/coincident roads and self-crossings remain separate.
- Created persistent intersection graph nodes and shared junction surfaces without moving control points or replacing terrain.
- Added cyan crossing guides, an INTERSECTION preview count and ownership warnings, controlled by the existing Connect toggle.
- Draw construction overlays after cutout/transparent terrain so grass no longer overwrites previews; F1 now also hides the custom tool HUD.
- Preserved atomic permission validation, deduplicated existing point/interior junctions, and limited edits to 64 connections.
- Kept saved-data schema 2; bumped packet protocol to 5. Install matching 0.1.4 clients/server.
- Added crossing geometry, persistence, shared-mesh and dedicated-server collision/permission regressions. All 48 unit tests and 9 dedicated-server GameTests passed.
- Verified actual tool placement, crossing preview, Enter submission, saved graph, world reopening, draft cancellation and F1 hiding in Minecraft; included in-game captures. See VALIDATION.md for actual results.

## 0.1.3 — 2026-10-15

- Kept Minecraft 1.21.1 / NeoForge 21.1.248 / Java 21.
- Added a road shader with integer lightmap coordinates, smooth vertex-light interpolation and vanilla fog; surfaces and paint respond to night, sky occlusion and block lights.
- Cached light refresh updates at most two visible sections per frame without rebuilding spline geometry.
- Added automatic nearby connections for new/moved control points, preview/HUD feedback and an Apply/Cancel-aware Workshop toggle.
- Branch anchors now obey horizontal and vertical snapping; bounded graph offsets connect to the original curve without moving it.
- Server snaps new/moved points, validates all connection revisions/ownership/proximity, then commits the road and junctions together.
- Added schema 2 attachment offsets with schema-1 loading, and bumped packet protocol to 4.
- All 35 unit tests and 5 dedicated-server GameTests passed.
- Graphical checks verified day/night/block lighting, automatic joins, B branching and the Workshop connection toggle. Included an actual Minecraft lighting comparison.

## 0.1.2 — NeoForge 21.1.248 build — 2026-10-15

- Retargeted compilation and the loader dependency minimum from NeoForge 21.1.259 to 21.1.248, as requested.
- Kept mod version 0.1.2, saved-data schema 1 and packet protocol 3.
- Verified compilation, 26 unit tests, 3 dedicated-server movement GameTests and graphical client startup on 21.1.248.

## 0.1.2 — 2026-10-15

- Fixed missing asphalt on steep branch approaches by collecting profiles along spline distance and trimming against the corresponding road arm.
- Draped markings and shoulders over the actual junction deck triangles, fixing floating or submerged overlays on slopes.
- Smoothed profile-height blending at road edges.
- Expanded junction regions for acute fork angles and merged neighboring connections on the same hill.
- Repaired invalid projected polygons before clipping.
- Graphical single-player smoke test rendered saved sloped and acute junctions; included actual Minecraft screenshots.
- Added four regression tests; all 26 unit tests and 3 dedicated-server movement GameTests pass.
- Bumped road packet protocol to 3 so both sides use matching geometry/collision prediction. Install 0.1.2 on client and server. Existing schema-1 worlds require no migration.

## 0.1.1 — 2026-10-15

- Replaced overlapping connected road meshes with a shared, triangulated junction surface.
- Trimmed incoming ribbons and internal side walls; rounded concave corners and rebuilt outer edge lines.
- Interrupted center/lane markings through the connection core.
- Merged neighboring junction regions sharing a road to avoid duplicate junction surfaces.
- Added matching collision for clipped roads and corner infill, with cached invalidation on road/junction changes.
- Preserved control points, spline curves, road IDs and graph topology; schema-1 worlds need no migration.
- Bundled JTS Core 1.20.0 using NeoForge Jar-in-Jar with retained upstream licenses.
- Bumped road packet protocol to 2: install 0.1.1 on both sides.
- Passed 22 unit tests and 3 dedicated-server movement GameTests, including standing on corner infill outside both original ribbons.
- Connected roads temporarily use fixed 0.5-block tessellation across LODs for stable seams. Client GPU inspection and two-client play testing remain pending.

## 0.1.0 — 2026-10-15

First development implementation of Create: Roads for Minecraft 1.21.1, NeoForge 21.1.259 and Java 21.

- Standalone mod entry point, creative tab and Road Spline Tool with custom item artwork.
- Immutable cubic Bezier road model with stable UUIDs, revisions, owners, elevation and bank metadata.
- Shared block-center horizontal grids (1, 2, 4, 8, 0.5, free), independent vertical grids and 45/90/15/free yaw snapping.
- Point placement, live preview, HUD, heading guides and configurable tool key bindings.
- Native dark Road Workshop with real settings, apply/cancel/reset, road selection, control-point movement, tangent rotation, endpoint extension and confirmed deletion.
- Colored asphalt/concrete/dirt ribbon geometry, shoulders, lane/edge markings, lane counts and widths, smooth visual curves and slopes.
- Arbitrary interior branch attachment and independently editable branch roads with explicit graph junctions.
- Per-dimension versioned SavedData for roads, junctions and module records.
- Validated server edit requests, optimistic revision checks, acknowledgments, per-road/junction updates and dimension snapshots.
- Cached chunk-area GPU meshes, three detail levels, frustum/distance culling and bounded uploads.
- Cached half-block collision raster with sector broad phase and normal/step-up entity collision integration.
- Lane centerlines, travel direction, speed/turn/signal metadata and cosmetic tunnel-module data extension points.
- Automated geometry, persistence and actual server-movement tests; see VALIDATION.md for results.

Experimental limitations: stepped collision, overlapping junction surfaces, dimension-wide snapshots, synchronous rebuilds, and no implemented tunnel/module shells or traffic adapter. Client visual and multiplayer validation is tracked separately.
