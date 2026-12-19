# Changelog

All notable changes to Create: Roads are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). From 3.0.0 on, this project follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html):

- **MAJOR**: breaking changes, including a new network protocol that requires matching client and server builds, a save-schema change older builds cannot read, removed items, blocks, commands or permissions, or changed defaults that alter behaviour.
- **MINOR**: backward-compatible features.
- **PATCH**: backward-compatible bug fixes.

Releases are tagged `vX.Y.Z`. Versions before 3.0.0 used development labels (`-devN`, `-phase1`, `-universal.N` and similar) and did not follow these rules. Their entries are kept below as history. Each section is grouped as Added, Changed, Removed, Fixed, Security and Breaking. Notes list compatibility, test results and further documentation. The original wording of these entries, before they were regrouped for 3.0.0, is preserved in [CHANGELOG.pre-3.0.0.md](docs/CHANGELOG.pre-3.0.0.md).

## [Unreleased]

### Changed

- The mod is now open source under the MIT License (`LICENSE`). The mod metadata reports `MIT` instead of All Rights Reserved. The bundled Noto Sans JP font keeps its SIL Open Font License; see `THIRD_PARTY_NOTICES.md`.
- Design notes, test reports and older READMEs moved from the repository root into `docs/`. Links were updated; `docs/CHANGELOG.pre-3.0.0.md` keeps the original changelog wording unchanged.

## [3.0.0] - 2026-12-18

First stable release. It contains every change up to 3.0.0-dev6-universal.31, plus the fixes below.

### Security

- Limited magnetic network resync requests to one per 40 ticks per player, unless the player changed dimension. Previously any player could repeatedly force the server to serialize and send every magnetic track in the dimension.
- Breaking a road anchor no longer deletes magnetic tracks that belong to another player. Non-operators cannot break an anchor used by someone else's magnetic track.
- Blueprint paste now applies the same per-road attachment limits as the editors: at most 72 attachments, 8 lighting modules, and one tunnel, overpass or structural support layer of each type.
- Every committed magnetic track change and every magnetic anchor rotation now checks PlotSquared plot permissions on Bukkit hybrid servers such as Youer, for both the old and new track. Previously only some magnetic paths were checked.
- An empty road edit packet is now ignored instead of throwing an exception on the server.

### Fixed

- Road data that this build cannot read is no longer deleted. Entries that fail to load or validate are logged and written back to the save unchanged.
- A road save written by a newer, unknown schema is no longer overwritten by an older build. The dimension's roads load read-only, edits are refused with an explanation, and the original save data is written back unchanged.
- Cancelling a prefab rollback or undo while it is running no longer reduces the survival refund. An error while rolling back a prefab now skips that block instead of restarting the rollback indefinitely. A failed final refund is logged and never retried.
- Connecting a prefab road to a spline with the prefab adapter no longer fails on custom-coloured prefab blocks.

### Changed

- Adopted Semantic Versioning and restructured this changelog in Keep a Changelog format.

### Breaking

- Magnetic tracks are no longer deleted when their anchor disappears without an authorized player break, such as from an explosion, a piston or a `/setblock` command. They now remain, as conventional roads already did.
  - **Upgrade step:** to remove a magnetic track, have its owner or an operator break the anchor in Creative mode. If the anchor is already gone, select the track and delete it with the Road Hammer, Axe or Wand. Scripts or datapacks that used `/setblock … air` to clear magnetic tracks must use one of these instead.
- Non-operators can no longer break an anchor that carries another player's magnetic track.

### Notes

- Save schema 17 and network protocol 51 are unchanged, so 3.0.0-dev6-universal.31 clients and servers can connect to each other. Both sides should still run the same build.
- Tested on stock NeoForge 21.1.248 with Java 21. All 453 unit tests passed. Three of four dedicated-server GameTest runs passed all 128 required tests. The fourth failed two tests that have failed intermittently in earlier releases. See SERVER_COMPATIBILITY.md for details and for the environments that were not tested.

## [3.0.0-dev6-universal.31]

### Added

- One-way Racetrack Asphalt and Dirt / Sand surfaces, editable through the Road Hammer.
- Anchor-based branching routes, circuits, sprints, mixed surface races, race cards with orbiting route previews, and Grand Prix rounds.
- Participant starting grids, category and vehicle rules, checkpoint timing, personal bests, race sky controls, junction arrows, and a speed-sensitive racing line.
- Racing décor presets and a manual checkpoint waypoint export. See SANCTUARY_RACING.md for commands and current compatibility boundaries.

### Changed

- Race layouts and records are stored separately from the road network.

### Breaking

- Network protocol 51 requires matching clients and servers.

## [3.0.0-dev6-universal.30]

### Changed

- Refined the C8 Convertible in Smooth and Voxel. Both models have more tapered bumpers, rounder fender shoulders, a curved windshield frame, swept mirrors, and a slimmer rear spoiler.
- Updated the bumper insets, diffuser, lights, and inventory icon to match the revised body shape.

### Notes

- The existing C8 item ID, color slots, wheel pivots, model dimensions, seating, and left-hand/right-hand-drive controls carry forward. Save format and protocol 50 are unchanged.

## [3.0.0-dev6-universal.29]

### Added

- The two-seat Chevrolet Corvette C8 Convertible as a Street vehicle, with Smooth and Voxel models built in Blender, animated wheel pivots, an open cockpit, and shared V8 audio.
- A C8 inventory item and icon. The vehicle uses the existing independent 16-dye primary and secondary controls, orange-and-black original finish, and parked left-hand/right-hand-drive control. The cockpit, driver camera, and passenger swap sides together.

### Notes

- The existing save schema and network protocol 50 are unchanged. The C8 has its own item and model ID. See C8_CONVERTIBLE.md for setup.

## [3.0.0-dev6-universal.28]

### Added

- A separate curbside warning head with hooded round lamps and an optional 2 Tracks plaque. Overhead lamps use the same red lenses.
- Buried crossing conduit to connect the independent curb and overhead assemblies to the same controller. The search budget counts connected assembly blocks.

### Changed

- Reworked the modular railway crossing into a cantilever layout with separate twin-mast, footing, bracket and end blocks. Existing Hood Extenders use open truss geometry with a grated walkway.
- Restyled the modular gate motor housings and pole base.

### Notes

- Existing crossing and traffic signal IDs are preserved. See CANTILEVER_CROSSING.md for setup and SERVER_COMPATIBILITY.md for verification.

## [3.0.0-dev6-universal.27]

### Added

- Modular railway crossing poles, bases, overhead extenders, flashing roof lights, and gates with and without emissive arm lights. Railroad Crossing crossbucks have legible lettering. Connected parts share the base's warning and release cycle. Crossing bases support left- and right-hand layouts and two single-note bell patterns.
- Modular traffic signal controllers, poles, mast arms, signal heads and reversible turn arrows. The existing junction signal phases drive the heads and arrows.
- Derived road infill and flangeways for parallel at-grade Create track in conventional roads. Nearby trains hold signalized road approaches red where the street-running track passes through a junction.
- Separate local road defaults for standard and magnetic roads plus named décor presets and editable layer organization.

### Changed

- Trusses are opt-in on new roads. New magnetic roads place guardrails with one shared Both layer.

### Breaking

- Connection protocol 50 is required for the new client/server behavior.

### Notes

- The save data uses additive optional fields and keeps existing block identifiers. See CROSSINGS_AND_PRESETS.md for workflows and SERVER_COMPATIBILITY.md for test results.

## [3.0.0-dev6-universal.26]

### Added

- Paired stacked bridge piers and lower-deck guardrail setback. The survey accepts sufficiently parallel lower bridge spans with clear space on both outer ledges and at least four blocks of clearance.
- Optional underside light panels in the Bridge Deck editor, with spacing and light level controls. Fixtures use the existing world-light ownership and cleanup system.

### Changed

- Extended client Voxel rendering to generated road structures, attachments and fixture lights in addition to the existing road and vehicle options.

### Breaking

- Updated the connection protocol to 49 for the new bridge parameters.

### Notes

- Existing world data retains its format and existing bridges retain their saved options.

## [3.0.0-dev6-universal.25]

### Added

- Stop lines on both approaches of the two-lane road at each terminal in the classic and inverted diamond blueprints. Applies to all highway widths, with a stop line before each approaching lane's crosswalk.

## [3.0.0-dev6-universal.24]

### Added

- Optional Road Embankment and Use Surface Layers checkboxes in conventional road and blueprint construction. Preview block placement and excavation together, then confirm or undo them with the road edit.
- Built-in roundabout, diamond, inverted diamond and cloverleaf blueprints in the Road Wand. The highway layouts provide authored 4-, 6- and 8-lane variants, with adapted ramps and pier placement.
- Crosswalks across all four approaches at both ramp terminals of each diamond. The arriving off-ramp has a stop line before its crosswalk. The two-lane road retains priority. Freeway merge and diverge markings remain separate.

### Changed

- Embankment surveying respects protected plots and existing road clearance. Bridge decks, tunnel sections and magnetic roads are excluded from grading.

### Breaking

- Dedicated clients and servers use protocol 48.

### Notes

- Existing road saves retain their data format.

## [3.0.0-dev6-universal.23]

### Fixed

- Restored authored lane-divider and median paint on through roads at shallow merges and splits. Ordinary crossing paint and gore edge clipping continue to use their existing clearances.

## [3.0.0-dev6-universal.22]

### Fixed

- Restored the conventional Bridge Deck preset to Road Hammer → Structures, with deck extension, thickness and pier controls. The existing server terrain survey generates pier foundations.

## [3.0.0-dev6-universal.21]

### Changed

- Inversion presets now go directly to build confirmation and place the exit anchor automatically with the correct mounting face and rotation.
- Confirmation requires clear exit space. Undo and redo track the generated anchor together with the spline.

### Breaking

- Client and server use protocol 47.

### Notes

- Existing magnetic and inversion saves retain their format.

## [3.0.0-dev6-universal.20]

### Added

- An Inversions tab when opening the Road Hammer on a magnetic anchor with no road connections.
- Eight scalable presets with a live spline preview, mirrored layouts, and a suggested second anchor.
- Each preset builds as one magnetic segment with the normal build confirmation and undo workflow.

### Changed

- Saved inversions preserve their authored route across appearance edits, sync, and reload.

### Breaking

- Client and server now use protocol 46.

## [3.0.0-dev6-universal.19]

### Removed

- The “Start junction link here” button from the magnetic Road Hammer editor. Build magnetic junctions by connecting branches to the same anchor.

## [3.0.0-dev6-universal.18]

### Added

- Separate marking and decoration pickers and a three-mode construction confirmation.
- Writable per-connection lane-guide visibility for conventional junctions and quarter-block wrench movement for conventional approach paint.
- Dedicated client rendering preferences at /roads client settings.

### Changed

- Rebuilt the Road Hammer with six sections, a responsive spline preview, and numeric stepper fields.

### Notes

- Preserved the server-authored road and traffic network and the .17 crossing and streetlight systems.

## [3.0.0-dev6-universal.17]

### Added

- Dusk-to-dawn streetlights on conventional and magnetic splines. Both visible lenses and block light follow dimension time.
- Placeable Traffic Signals, Railway Crossing Gates, and Railway Crossbucks.
- Double-track train detection, redstone activation, animated gates, alternate red warning lamps, and two pitches of the vanilla Note Block Bell.
- Paired opposing greens, crossing coordination, and braking for routed and assisted traffic.

## [3.0.0-dev6-universal.16]

### Added

- Optional roof beams and arch ribs with spacing and color controls.
- Optional PlotSquared v7 checks for build previews, commits and terrain history.

### Changed

- Smoothed Standard Tunnel arch normals and removed internal Wall Cut roof cap faces.
- Preserve support blocks under the road deck and shoulders during excavation.
- Check both ends of retaining cuts and preserve short wall sections as terrain meets the roadway.

## [3.0.0-dev6-universal.15]

### Changed

- Apply a small shadow-pass depth offset to reduce self-shadowing on thin attachments.
- Recess Wall Cut curb caps where they share a portal with a pier to avoid visible overlap.

### Fixed

- Keep off-screen tunnel posts, railings, and shells eligible to cast shadows into view. Applies to Standard Tunnel, Wall Cut, and Cubed Tunnel.

## [3.0.0-dev6-universal.14]

### Added

- A shared junction light panel and an emissive pass for fixture lenses.
- Optional vehicle reverb for tunnels and retaining cuts through Sound Physics Remastered.

### Changed

- Join matching flat-roof tunnels at covered intersections and clear junction shoulders and crosswalk landings.
- Improved tunnel block-light sampling.
- Give magnetic streetlights real, adjustable block light.

### Fixed

- Corrected magnetic-road shadow culling.

### Notes

- See [tunnel junction, lighting, and audio update notes](TUNNEL_JUNCTION_LIGHT_AUDIO_UPDATE.md).

## [3.0.0-dev6-universal.13]

### Added

- The enclosed, flat-roof Cubed Tunnel profile.
- Profile-specific tunnel lights in the Road Hammer.

### Changed

- Keep Wall Cut piers and retaining walls on clear shoulders through connected road sections.
- Survey retaining terrain across the selected span and slope the visible cap below terrain block tops.
- Measure Standard Tunnel height to the inside crown.

### Notes

- See [tunnel connection update notes](docs/TUNNEL_CONNECTION_UPDATE.md).

## [3.0.0-dev6-universal.12]

### Added

- A shoulder-aligned Standard Tunnel, Wall Cut with one or both sides open, and terrain-height Wall Retained.
- White Concrete and Copycat textures, 3–16 block wall controls, and tunnel backing at the excavation edge.
- Shared Build Options and conflict-aware undo and redo of cleared terrain.

### Notes

- See [tunnel update notes](docs/TUNNEL_UPDATE.md).

## [3.0.0-dev6-universal.11]

### Added

- Staged Copy Appearance for colors, décor, and supports.
- Magnetic routes for scheduled and ambient traffic.

### Changed

- Share steel and LED edges on magnetic barriers and guardrails while retaining the mixed transition taper.
- Allow assisted vehicles to pass through route obstructions and carry linked trailers on magnetic roads.

### Notes

- See [the magnetic traffic update](docs/MAGNETIC_TRAFFIC_UPDATE.md).

## [3.0.0-dev6-universal.10]

### Added

- Dual-sided local-normal support placement in the shared Road Hammer.
- Independent support styles, sizes, spacing, range up to 128 blocks, colors, mounts and cross-bracing.

### Changed

- Extend matching guardrails and full barriers through mixed asphalt approaches.
- Narrow the magnetic surface clipping tolerance and apply conventional pavement shadow-map depth bias.

### Notes

- Existing truss behavior is preserved on saved magnetic layers until converted in the editor. See [dual-sided supports and verification](docs/DUAL_SIDED_SUPPORTS.md).

## [3.0.0-dev6-universal.9]

### Added

- Colorable steel grating and solid marking bands on magnetic spans.
- A separate X Underdeck Truss preset with underside and side bracing.
- Full-width upper and lower crossbeams on both truss styles.

### Changed

- Extended magnetic truss mounting searches to 128 blocks.

## [3.0.0-dev6-universal.8]

### Fixed

- A Road Hammer crash when choosing a decoration color. Minecraft dye colors are converted to RGB before saving decoration parameters.
- Applied the same conversion to conventional road marking colors.

### Notes

- Keeps the magnetic shoulder and barrier features from universal.7.

## [3.0.0-dev6-universal.7]

### Added

- Separate lighting at the outside of the magnetic shoulder, in addition to the lane edge lighting at the driving deck.
- Independent palette choices for both strips and the shoulder steel.

### Changed

- Magnetic barriers have a continuous steel wall, recessed colorable LEDs, and collision under magnetic grip.

### Notes

- Existing magnetic road colors are preserved when adding the shoulder palette fields. See the [magnetic shoulder and barrier notes](docs/MAGNETIC_SHOULDERS.md).

## [3.0.0-dev6-universal.6]

### Added

- Magnetic surface palette controls for deck, edge LEDs, median and lane dividers.
- A solid steel threshold, with lane paint cleared from it, and terminal posts capping exposed magnetic guardrails.
- Independently colorable underdeck trusses and mounts with ground, underwater, wall and overhead terrain searches.

### Changed

- New magnetic links use yellow double-solid medians, white lane dividers, cyan edge LEDs and both guardrails.

### Notes

- See the [Magnetic Truss update notes](docs/MAGNETIC_TRUSS_UPDATE.md).

## [3.0.0-dev6-universal.5]

### Added

- Builders can assign the extra lane on constant-width odd-lane magnetic tracks.

### Changed

- Skip roadside obstacle collision for vehicles with conventional Steering Assist locked onto a lane.
- Enforce two-way magnetic traffic and permit assisted lane changes within the current direction.

### Notes

- See the [driving assist update notes](docs/DRIVING_ASSIST_UPDATE.md).

## [3.0.0-dev6-universal.4]

### Added

- Separate magnetic median and divider patterns in the shared Hammer.

### Changed

- Keep mixed conventional-to-magnetic branches asphalt through the connected, same-grade overlap. The amber transition and steel track start beyond the joined shoulders.
- End magnetic trim and decorations at the asphalt approach. Keep the junction overlap free of magnetic deck hardware and markings.
- Use double-solid default medians on magnetic and conventional roads and retain explicit styles.
- Render physical road surfaces in Iris shadow passes while skipping raised lane-paint layers and visual surface overlays that can cast their own small shadows.

### Breaking

- Magnetic marking choices sync with protocol 36.

### Notes

- See [mixed junction and marking notes](docs/MIXED_JUNCTIONS.md).

## [3.0.0-dev6-universal.3]

### Added

- The shared conventional and magnetic Hammer editor and décor palette.

### Changed

- Light magnetic lane dividers with the same full-bright path as the edge inlays.
- Draw opaque magnetic track geometry in the solid-terrain stage.

### Notes

- See the [lighting and editor notes](docs/MAGNETIC_LIGHTING.md).

## [3.0.0-dev6-universal.2]

### Added

- Applying a preset to an existing layer while retaining its identity and coverage.

### Changed

- One Road Hammer screen for conventional and magnetic spline construction and editing.
- Shared décor catalog, layer controls and color palette, with compatible road-specific preset models.

### Notes

- See the [unified editor guide](docs/UNIFIED_ROAD_EDITOR.md).

## [3.0.0-dev6-universal.1]

### Added

- Conventional and Magnetic construction modes on the Universal Road Anchor, retaining the legacy anchor save ID.
- In-world wrench rings for yaw, pitch and roll with 15-degree steps and guide previews.
- Adjustable magnetic shoulders and tapered perimeter bands through shared junctions.

### Notes

- See [the construction and wrench guide](docs/UNIVERSAL_ANCHORS.md).

## [3.0.0-dev6-branch.4]

### Changed

- Continue authored magnetic roadside décor along the shared junction perimeter.
- Preserve open branch entrances and reuse existing decoration presets and geometry.

### Notes

- See the [fork décor notes](docs/MAGNETIC_FORK_DECOR.md).

## [3.0.0-dev6-branch.3]

### Changed

- Apply the existing magnetic steel texture and owning road tint to shared magnetic junction driving surfaces.
- Tile the texture in the local junction frame at one block per tile, retaining the existing deck shape and side finish.

### Notes

- See the [texture notes](docs/MAGNETIC_FORK_TEXTURE.md).

## [3.0.0-dev6-branch.2]

### Added

- A shared magnetic fork deck when two branches leave the same anchor.
- Preview and build the fork using the normal A → B, A → C Hammer sequence. An approach can join later.

### Notes

- See the [shared-anchor guide](docs/MAGNETIC_SHARED_ANCHOR.md).

## [3.0.0-dev6-branch.1]

### Added

- Hover previews of magnetic anchor links and deck branches, confirmed with one destination click.

### Changed

- Keep the three-tab Hammer editor available on a magnetic anchor draft using R.
- Validate aimed branch geometry before enabling confirmation.

### Notes

- See the [branch workflow guide](docs/ROAD_BRANCH_WORKFLOW.md).

## [3.0.0-dev5-magnetic.4]

### Fixed

- Restored on-foot magnetic grip in integrated singleplayer and smooth walking and sprinting along magnetic deck sections.
- Keep direct wall seams continuous for players.

### Notes

- See the [magnetic walking guide](docs/MAGNETIC_WALKING.md).

## [3.0.0-dev5-magnetic.3]

### Fixed

- Keep magnetic guardrails continuous through compatible two-arm connections on steep bends.
- Suppress redundant turnout surfaces at direct magnetic seams and sample actual branch openings exactly.

### Notes

- See the [wall seam guide](docs/MAGNETIC_WALL_SEAM.md) for the mesh comparison and update instructions.

## [3.0.0-dev5-magnetic.2]

### Added

- Connected magnetic arms and their shared deck in the Road Hammer preview.

### Changed

- Clip the draped junction deck at the outgoing arms and triangulate the constrained footprint.

### Notes

- The three Hammer tabs were captured in a native Minecraft client. See the [magnetic junction guide](docs/MAGNETIC_JUNCTION.md) for installation and test results.

## [3.0.0-dev5-magnetic.1]

### Added

- Graphite magnetic deck with a 0.42-block box section, integrated cyan inlays and block-scale driving-surface UVs.
- Adaptive transported frames, eased roll, aligned endpoint profiles and an inside-edge fold check.
- Paired amber transition warnings, pulsing boost strips and selected boost lanes.
- Extended draped wall hubs, oriented roadside mounts and section culling for cached geometry.

### Breaking

- Protocol 34.

### Notes

- See [magnetic road geometry](docs/MAGNETIC_ROAD_GEOMETRY.md) for construction, verification and migration.

## [3.0.0-dev5-construction.1]

### Added

- Shared three-tab Hammer layout and orbitable construction preview.
- Smooth spline surfaces, shared 1–16 lane cross-section math, and editable magnetic tapers.
- Inventory-based visual surface selection and standard road paint controls.
- Traditional and magnetic edge presets plus wrench-operated interval handles.

### Breaking

- Protocol 33.

### Notes

- See [construction guide](docs/CONSTRUCTION_OVERHAUL.md) for migration and remaining scope.

## [3.0.0-dev4] - 2026-10-26 — Clean asphalt / varied grain

### Added

- Eight equally bright grain layouts with position-seeded weighted rotations.
- A default-on spline Clean/Classic texture preference, persisted client-side and switched without rebuilding geometry.

### Changed

- Applied clean dye-neutral 32px asphalt to static asphalt and shoulder blocks.

### Notes

- All paint, data, collision and arrow systems are preserved. No protocol or schema change.
- 393 unit tests and 78 stock server GameTests passed. Native, shader, Youer and IV appearance remain unverified.

## [3.0.0-dev3] - 2026-10-26 — Three-way static arrow branch

### Added

- One neck-to-three-head connector for straight + left + right arrows, with a new texture, model, item variant and Roller selection.

### Changed

- Expanded connector and placement checks to cover the new part.

### Breaking

- Protocol 22.

### Notes

- All previous pieces and spline artwork are preserved. Existing save schemas are unchanged.

## [3.0.0-dev2] - 2026-10-26 — Segmented static arrows

### Added

- Six real marking blockstate pieces: head, neck, corner, left branch, right branch and fork. Shared four-pixel edge ports support grid-aligned assemblies with independent rotation/dye/removal.
- Configured creative-tab piece stacks and individual inventory sprites. The existing marking block/loot/persistence system is retained; no block entities are added.
- Pixel-port/mirror tests and actual server tests for piece placement and prefab assembly orientation.

### Changed

- New prefab arrows place separate heads/necks, respecting section bounds, rotation and existing RHT/LHT/one-way settings.

### Notes

- Old compact arrows stay readable in existing worlds. Spline arrow geometry and galleries are unchanged. The overall 3.0 limitations from dev1 remain.

## [3.0.0-dev1] - 2026-10-26 — Experimental, partial overhaul

### Added

- Six actual modular road material blocks and fourteen thin marking patterns, blockstate dye channels/custom flag, recipes, loot state copying, pixel assets, tint handlers and organized creative tabs.
- Road Prefab Tool with straight/intersection/parking plans, traffic/material options, staged ghost previews and reusable configuration presets. Server-authoritative, bounded background placement with survival material payment, progress/cancel, conditional queued undo/refunds and temporary loaded-chunk tickets.
- Native modular Paint Roller controls: independent surface/marking channels, sixteen-color palette, pattern/rotation, family conversion, connected-family paint, eyedropper and copied channel presets. Original spline Roller behavior is preserved.
- Default voxel visual geometry conversion with cell rasterization, exposed stepped sides and structural cubes. Actual spline paths and physical geometry are preserved. Smooth option, detail/range/LOD preferences and textured surface atlas using actual Gray/Light Gray dye defaults.
- A limited exact-width Creative prefab-to-spline adapter and separately saved connection ports.
- Directed hybrid route calculation and Road Map guide highlight, with loaded/bounded static capture and explicit spline/adapter topology.

### Breaking

- Protocol 20 requires a matching client/server build.

### Notes

- Continues the existing 2.3.1-dev4 source; preserves legacy tools, road identities, schema 16 and optional integrations.
- Full universal customization, all adapter cases, full modular Wand editing, lane-level traffic and native acceptance remain unfinished. See HYBRID_3_STATUS.md and the test report.

## [2.3.1-dev4]

### Fixed

- Island shoulder clipping, continuous matching solid perimeter markings and closed guardrail seams.

### Notes

- See ISLAND_BOUNDARY_FIX.md for tests, install instructions and actual limitations.
- 379 unit tests and 69 stock NeoForge GameTests with/without Create passed. Exact Youer/native/shader/IV tests were not repeated.
- Schema 16 / protocol 19 unchanged. Lithium remains incompatible in the reported setup.

## [2.3.1-dev3] — Decoration exterior/join fix

### Added

- Four geometry regressions and a server world-collision/clear-center/deletion regression.

### Changed

- Share corner frames/inset, deterministic ownership and post stations; retain vertical clipped supports and actual final-face collision.

### Fixed

- Replaced overlapping matching junction arm rails with a shared exterior path and complementary inside/outside clips.

### Notes

- Effective style/color/side/span restrictions and independent behavior are preserved where no matching junction section exists.
- The dev2 crossing fix, worlds, presets, schema 16/protocol 19 and pinned dependencies are preserved. Current results and limits: DECORATION_BOUNDARY_FIX.md.

## [2.3.1-dev2] — Full-width crossing fix

### Added

- Five coverage unit tests and a real Create segmented-graph/eight-lane server regression.

### Changed

- Retain actual Create graph/node identities in immutable discovery snapshots; traverse connected candidates before existing exact road clipping.

### Fixed

- Crossing detection dropping connected railway graph edges that do not themselves cross the road centerline.
- Crossings cover all lanes and visible shoulders on wide, angled and curved crossings, preserving separate carriageways/medians and disconnected-track boundaries.

### Notes

- Existing roads, paint, track blocks, navigation, module IDs, schema 16 and protocol 19 are preserved. Current verification: CROSSING_WIDTH_FIX.md.
- No client/shader/actual train-traversal certification from automated tests.

## [2.3.1-dev1] — Automatic Create level crossings

### Added

- Optional, signature-checked Create railway graph discovery, including sampled curved track spans between blocks.
- Automatically derived road-clipped crossing infill, recessed wheel channels and outer approaches from actual at-grade transverse intersections; road points, paint, terrain and track blocks are preserved.
- Server-authoritative overlay collision through the existing module/world collision path; no per-panel block entities.
- Support for shallow crossing angles and multiple nearby standard tracks without duplicate panel area.

### Changed

- Refresh on track graph changes and road geometry changes, coalesce work and publish immutable worker results atomically after user edits.
- Keep stacked decks separate.
- Exclude derived crossings from authored undo/export; retain stable module identities and clean up deleted/removed-track panels.

### Fixed

- Mixed polygon/line boundary contacts discovered by real Create GameTests before release.

### Breaking

- Writes schema 16 / protocol 19 and reads previous supported world data.

### Notes

- Java 21 and NeoForge 21.1.248 stay pinned. All existing Phase 3 decoration/overpass features are retained. No automatic gates, warning signals, traffic AI or tunnel revamp in this scope.
- Current verification and limits: CROSSING_TEST_RESULTS.md and AUTOMATIC_CROSSINGS.md.

## [2.3.0-dev1] — Phase 3: roadside structures

### Added

- A decoration gallery in the current Paint Roller, with drawn icons and independent left/right toggles. Existing paint, stickers, crosswalks and presets remain.
- Section start/end/length/move controls, snapped Point A → Point B ghost placement, split/gap/delete/reset and staged Apply/Cancel.
- Graph-connected decoration routes across up to 16 road sections, with physical-side reversal and atomic server validation/undo. Visual overlap alone creates no connection.
- Concrete barriers and steel guardrails with brown wooden posts; the steel-post style and saved attachments are retained.
- Single-arm, double-arm and curved-arm streetlights. Pole heights start at 1 block and are limited by the current world's build height. Legacy LED/lantern data still loads. Fixtures have physical collision, emissive faces and owned vanilla light nodes.
- Configurable overpass deck extensions/thickness and support spacing/width/length. New decks default to 2 extra blocks per edge; saved decks retain their footprint until edited.
- Automatic foundations through water to a solid top face; manual support length remains available. Clear loaded columns only, with obstruction checks and no block replacement.
- Parking-branch stress coverage.

### Changed

- Foundation work is limited to 8 candidate columns per server tick. New bridge previews show at most 8 representative candidate columns; full measurements are server-owned.
- Bridge-relative light bases fit within the deck. Widened junction envelopes share matching decks, avoid duplicate asphalt tops and carry their exterior structural sides.
- Decoration edits retain the existing asphalt/junction cache; changing a bridge envelope invalidates dependent fixture meshes.

### Fixed

- A JTS prepared-line predicate failure found by Youer's legacy parking-branch test: near-collinear vertical caps now use robust overlay clipping.

### Breaking

- Save schema 15 reads existing worlds; protocol 18 requires matching clients/server.

### Notes

- No new required mods or libraries.

## [2.2.0-dev2] — Parking expansion and connected lane colors

### Added

- Typed parking dimensions, automatic/manual multiple aisles, one-block minimums and world-bound frontage/depth instead of fixed lot size caps.
- Bounded pavement cells and connected short aisle sections generated in server-owned background jobs with progress, cancellation and one-operation undo.
- Parking entrance/exit direction presets, affected-stall preview and cached parking port lookup for tool indicators.
- A persisted frontage identity ledger for distant endpoints.

### Changed

- Continue equal painted lane colors through actual connected junction regions; preserve exact neighboring colors and exterior edge customization.
- Preserve retained aisle paint and connected ports; delete associated lot geometry together; keep unsupported Wand parking transforms/import blocked.

### Breaking

- Writes schema 14, matching protocol 17.

### Notes

- Older parking modules and world data are preserved. No roadside decoration or vehicle AI additions. Details and practical limits: PARKING_EXPANSION.md.

## [2.2.0-dev1] — Parking and placement

### Added

- Persisted horizontal/vertical lettering and number layouts, upright per-character stacking and selected-gallery previews. The existing licensed Japanese font is retained.
- Lane-locked world placement with staged previews, 0.5/1/free arc-distance snapping, whole-footprint selection/highlighting, duplication and all-lane alignment.
- Validation of complete new sticker footprints with invalid placement borders; an Allow clipping option that preserves existing clipped artwork.
- Creative Parking Lot Anchor and derived cyan Parking Aisle Subanchor blocks/models. Frontage A/B creates a previewed rectangular paved lot with adjustable back side, depth and stall width.
- Actual two-lane road aisles, stable automatic ports, branch topology, cached parking meshes, world-query collision and persistent synchronized module data.
- Existing lot layout editing, queued authoritative commits and undo.

### Changed

- Include the whole lot in optional grass/flower clearing confirmation. Keep all other terrain.
- Protect connected aisle positions and block unsupported parking frontage transforms/import.

### Fixed

- Parent attachment request generation for intermediate control points, supporting automatic aisle parents as well as lane children.

### Breaking

- Reads previous save schemas and writes schema 13. Protocol 16 must match on both ends.

### Notes

- No mandatory new dependency. Previous road, junction, collision and gallery fixes are kept. The initial parking version is limited to the scope documented in PARKING_AND_PLACEMENT.md.

## [2.1.0-dev4] — Lane Sticker Gallery Fix

### Added

- 12 layout regressions and native scale 3/4 gallery selection/Apply tests.

### Changed

- Move paging above the cards and compact lane/category/search controls.

### Fixed

- Fit sticker cards to GUI scale instead of hiding the entire gallery at 1080p / scale 4.

### Notes

- All 16 stickers, dev3 arrow assets, road data and paint settings are preserved.
- 313 unit tests; 56 required server tests each on NeoForge/IV and Youer/IV; full native paint/save/reopen workflow passed.

## [2.1.0-dev3] — Arrow correction patch

### Fixed

- Replaced eight arrow silhouettes with continuous outlines and triangulated road meshes.
- Corrected mirrored driver-relative left/right artwork and lettering.
- Clip rotated/large arrows at lane edges instead of squeezing their vertices.

### Notes

- Saved sticker identities/settings and existing paint/transition functionality are preserved.
- 301 unit tests, 56 required server tests each on NeoForge/IV and Youer e3158632/IV; native forward/reverse captures and save/reopen checks.
- Shader-pack verification and the short steep ramp seam remain outstanding.

## [2.1.0-dev2] — Paint & Lane Transition Stabilization

Includes all 2.1.0-dev1 paint and lane-transition features.

### Added

- 12 taper regressions, a queued build/persistence/undo server test and native editor regressions.

### Changed

- Allow explicit two-way tapers; enable the profile when only start lane count changes.

### Fixed

- Reset shoulder target and copied RGB override when selecting a different lane.
- Handle invalid unfinished gallery input as an editable error.

### Notes

- 292 unit tests; 56 required server tests each on stock NeoForge/IV and Youer e3158632/IV; native painting/save/reopen/dimension tests.
- Known short steep ramp seam and unverified shaders/full user pack/OS IME documented in PAINT_UPDATE_TEST_RESULTS.md.

## [2.1.0-dev1] — Paint & Lane Transitions

### Added

- New paint-only Roller creative item and current-style editor; separate Crosswalks and Lane Stickers tabs.
- Hard per-lane color regions, exact paint ranges, no RGB blending in junctions; neutral junction cores.
- Independent line styles/colors/dimensions, fresh arrows/symbols, number strings and Japanese glyph rendering.
- Editable crosswalks and approach stop bars, paint-line clearance, previews, local presets, Copy Style, Cancel and Undo/Redo.
- Hammer lane transitions with odd-side choice, balanced even differences, length validation, working child slots and connected-child protection.

### Changed

- Paint uses its own cache; accepted Roller transactions retain authorization across tool changes.

### Breaking

- Reads schemas 1–11, writes schema 12 / protocol 15.

### Notes

- Legacy sticker retirement and original checkpoints are kept.
- 280 unit tests; 55 required server tests each on stock NeoForge/IV and Youer e3158632/IV; native painting/save/reopen/dimension tests.
- Known short steep ramp seam and unverified shaders/full user pack/OS IME documented in PAINT_UPDATE_TEST_RESULTS.md.

## [2.0.4-phase1-fix3]

### Changed

- Limit default original-edge restoration to open profile cuts.
- Clip explicitly customized outer edge patterns to the actual merged lane exterior; retain saved styling.

### Fixed

- Removed stray white strips inside shared junction asphalt.
- Corrected supporting-plane height interpolation for thin triangular faces, including far-coordinate draping regressions.

### Notes

- Save schema 11/protocol 14, NeoForge target 21.1.248 and current tool behavior are preserved.
- 236 unit tests; 53 required GameTests each on stock NeoForge/IV and exact Youer/IV; native workflow/save/reopen and day/night diagnostic captures.
- Exact screenshot worlds, Complementary shaders and full user pack unverified; very short steep ramp seams remain. Phase 2 not started.

## [2.0.3-phase1-fix2]

### Changed

- Separate different-height ramp endpoint patches while retaining through-road hillside grouping.
- Partition shared-ramp arc ownership and track neighbouring attachment limits in geometry cache keys.

### Removed

- Generated transverse white caps and exposed end-cut fascia.

### Fixed

- Bound shared shoulders to the exterior width; fixed excessive brown gore fill at default lane/shoulder dimensions.
- Restored longitudinal stripes and union same-color paint.

### Notes

- Schema 11/protocol 14, tool workflows, Deselect and NeoForge target 21.1.248 are preserved.
- 220 unit tests; 53 required GameTests on stock NeoForge/IV and exact Youer/IV; native workflow/save/reopen checks.
- Known limitation: very short steep ramps can still have a shoulder/height seam. See PHASE1_FIX2_TEST_RESULTS.md before installation.

## [2.0.2-phase1-fix1]

### Added

- Shared Deselect button and Backspace action for Hammer/Wand/Axe, preserving clipboard/presets and submitted jobs.

### Changed

- Publish connected road/asphalt/paint/junction GPU buffers together; retain the old connected scene until ready.
- Clip explicitly styled branch edge stripes against the connected parent's drivable lanes while retaining saved styles and elevation separation.
- Return settings navigation to the Hammer.

### Removed

- The legacy construction screen and its entry links.

### Notes

- Schema 11/protocol 14 and NeoForge target 21.1.248 are kept. See PHASE1_FIX1_TEST_RESULTS.md for all measured checks and limitations.

## [2.0.1-phase1] — Anchor reliability and Roller retirement

### Added

- Construction-only settings copy/paste and independent endpoint tangent controls; earlier sections are preserved when branching.
- Bright-green Hammer and light-blue Wand fills/borders.

### Changed

- Unified parent/child selection, clear rejection feedback and 96-block physical-parent targeting.
- Retain Wand/Axe operations; restrict vegetation removal to grass/flowers.

### Removed

- Branch Mode controls.
- The old Roller UI/inputs and sticker rendering/assets; placed stickers are migrated out of saved roads without resetting other fields.
- Inventory control hints.

### Fixed

- Duplicate shared-parent connection requests; actual shared nodes are coalesced and all road references updated atomically.
- Anchor model orientation and reserved-NBT-key identity loss, with conservative legacy identity recovery.
- Stale invalid-preview state after valid targeting/cancel.
- Converging junction median clipping, while preserving ordinary continuation stripes and saved line settings.

### Breaking

- Protocol 14, schema 11.

### Notes

- See PHASE1_TEST_RESULTS.md for actual checks and limitations; later Roller/decor/tunnel/UI phases remain pending.

## [2.0.0-dev1] — Four-tool workflow and decoration correction

Continues `0.4.0-dev1+stripe-joins.1`; compile target remains NeoForge 21.1.248 / Java 21 / Minecraft 1.21.1.

### Added

- Shared native tool panel style and Road Hammer, Paint Roller, Road Wand and Road Axe workflows. The old construction item registry ID is retained while its display/texture is renamed.
- Every lane count 1–10, explicit forward/reverse distributions, right/left traffic and 15° new-road/anchor defaults. Saved old settings are preserved.
- Persisted per-lane dye colors and independent physical-side shoulder appearance. These fields are preserved when editing stencils/boundaries or copying legacy section styles.
- Independent left/right edge editing without mutating the opposite side of a former BOTH attachment. Actual fence, curb, sidewalk and roadside sign-panel meshes/collision; configurable light spacing, height and brightness.
- Left-or-right/U-turn, yield, parking, bus and bicycle stickers plus parallel/ladder/continental crossing patterns using the same polygons for thumbnails and world paint.
- Inert road/anchor multi-selection, drag-box selection, connected selection, clipboard transformations, staged cut/move, duplication and named portable blueprints. Fresh IDs on paste; unselected connected roads are protected.
- Server-authoritative 15° anchor yaw rotation/reset/undo, preserving positions/elevations. Bounded interior attachments are reprojected; changes that would detach a lane branch are rejected.
- Bounded conflict-aware per-tool undo/redo, atomic server queue integration and background blueprint I/O.

### Changed

- Build compatible authored decoration connectors along rounded exterior boundaries; require real topology, matching effective style, side, elevation and authored span. Preserve original parent presets and independent manual gaps. Do not grow overpass undersides across an undecorated road.
- Keep mismatched tunnel profiles independent at openings; retain exterior fixtures while clearing actual tunnel junction mouths.
- Delete only selected edges and their dependent modules; preserve surviving multi-road junction participants. Real parent-block destruction removes incoming and outgoing incident edges.
- Cache repeated junction vertex heights with a bounded thread-safe map; reuse full-coverage overpass footprints, skip polygon construction outside clip envelopes and avoid redundant solid-color blend searches.
- Marker synchronization uses one anchor index and skips appearance-only edits.

### Fixed

- Vertical-face junction clipping, including matching collision. Crossing/ramp mouths are cleared instead of leaving X-shaped or floating rail faces.
- Parent → Child UI selection, so the destination becomes an actual lane attachment and the original starting parent remains selected.
- Tapered-shoulder geometry cache invalidation.

### Breaking

- Schema 10 reads previous schema 1–9 data; network protocol 13 requires matching clients/server.

### Notes

- No Create or IV dependency added. Actual test scope and unresolved behavior are recorded in ROADS_2_TEST_RESULTS.md and ROADS_2_LIMITATIONS.md.

## [0.4.0-dev1+stripe-joins.1] — Connected stripe mesh

### Added

- Seven end-mesh geometry regressions and an opt-in native shared-anchor client fixture. QA classes are kept out of distribution JARs.

### Changed

- Keep intersection paint clearing for true branches, ramps and crossings with three or more arms.
- Derive the paint clearing area from each graph node's actual participating roads, so a nearby intersection sharing a cached patch does not cut a continuation seam.
- Cache the paint mask alongside unchanged pavement geometry; preserve stripe colors, widths, configured dash gaps and cosmetic deck reuse.

### Fixed

- Stopped erasing median/divider/custom-edge stripes at ordinary two-arm endpoint connections.

### Notes

- Road/world data and physical geometry are preserved; schema 9, protocol 12 and NeoForge 21.1.248 unchanged. See STRIPE_JOIN_FIX.md for actual validation results and remaining limitations.

## [0.4.0-dev1+anchors.1] — Anchor construction rewrite

### Added

- Placed, non-ticking Road Anchors and automatically derived lane subanchor models.
- Independent anchor-to-anchor road sections that share one asphalt ribbon across child lanes.
- Simple Road / Markings / Decorations pages, scrollable Advanced controls, Copy/Paste Style, Reset and deliberate deletion.
- Independent vertical grade ramps, level endpoints, slope tension and transition lengths without changing horizontal curves or neighboring roads.
- Branching from a clicked lane subanchor or any aimed child lane, preserving lane travel heading, grid alignment and actual connection topology.
- Saved independent per-approach crosswalk/stop-line offsets and appearance, with live previews, numeric/step/drag-track controls and validation.
- Server-confirmed vegetation previews, terrain penetration indicators and protected, bounded clearing after road commit.
- Explicit legacy section conversion retaining exact cubic geometry, stencil positions and module spans; unsupported ramp/group/transition conversions are rejected.
- Verification of mod archive resources, nested JTS and entry CRCs during Gradle check; native QA drivers are kept out of the distributed JAR.

### Changed

- New-road lanes default to 3.5 blocks and shoulders to 1.0 block per side; existing saved dimensions are retained. 15° yaw and all existing snapping modes are exposed.
- Automatic same-level intersections and grade-separated roads are retained.

### Fixed

- Painted connected-road/shoulder collision now uses physical surface geometry instead of render-color filtering.
- Zero-area self-crossing marking faces are repaired before junction clipping; tight-curve child branches no longer fail with a topology exception.

### Breaking

- Schema 9 / protocol 12.

### Notes

- Existing Paint Roller, ramp, tunnel, overpass, lighting, collision and optional IV foundations are preserved. See ANCHOR_REWRITE.md for remaining scope and ANCHOR_TEST_RESULTS.md for verified environments.

## [0.3.0-dev2+server-collision.1] — Dedicated-server collision

### Added

- Optional signature-gated hybrid-server validation hook and read-only operator diagnostics.

### Fixed

- Overlay collision missing from world queries used by movement-packet validation.
- Overlay support is recognized in floating-player checks.

### Notes

- Slope/step-up collision, solid/steel guardrails, authored gaps and deletion are preserved.
- Youer is recorded as a future patch compatibility target; exact Youer runtime remains unverified.
- Save schema 8 / protocol 11 and existing geometry/data are preserved. See SERVER_COLLISION_FIX.md for tests, installation and limits.

## [0.3.0-dev2] - 2026-10-16 — Tunnel exit shell hotfix

### Added

- Lined, physically open exit apertures without copying a tunnel onto an uncovered ramp.
- Seven unit regressions, four actual-player server movement tests and opt-in vanilla/Complementary native client validation.

### Changed

- Retained Box/Arched/Circular shell profiles through on/off ramps and regular exits.
- Joined connected tunnel skins directly; retained explicit Open junction roofs, partial spans, grades and banks.

### Removed

- Generated box-shaped tunnel junction chambers and broad flat roofs.

### Notes

- Road/module data and the ramp decoration hotfix are preserved; schema 8 / protocol 11 unchanged. See TUNNEL_EXIT_FIX.md for exact scope and limits.

## [0.3.0-dev2] — Ramp decoration hotfix

### Added

- Seven regression tests and an opt-in native create/reconfigure/delete ramp fixture.

### Changed

- Cache prepared decoration clipping footprints once per junction profile.

### Fixed

- Generic junction boundary beams replacing parent guardrail/barrier geometry after adding on/off ramps.
- Parent presets are kept off undecorated child ramps. Only the actual overlapping connected-road mouth is opened, with matching collision.
- Exterior streetlights are kept by testing pole positions instead of broad junction-center inclusion.

### Notes

- Original steel posts, bollards, section ranges, colors, sides and banked/sloped placement are preserved. Schema 8 / protocol 11 / NeoForge 21.1.248 remain unchanged.

## [0.3.0-dev2] — Decoration and lighting checkpoint

### Added

- Native Paint Roller attachment gallery with voxel icons, independent left/right buttons, staged previews, Apply/Cancel and reset.
- Support for existing roads, in-progress road drafts and session defaults for future roads.
- LED, curved-arm and lantern streetlight fixtures with height, spacing and brightness settings.
- Wall-strip, industrial bulkhead and ceiling-strip tunnel lighting, independently configurable on either or both sides.
- Server-owned, non-ticking vanilla light nodes, shared-cell ownership, air-only placement, bounded updates, loaded-chunk reconciliation and cleanup. Terrain and unowned light blocks are preserved.
- Lighting unit tests, dedicated-server GameTests and opt-in native gallery/night-lighting QA.

### Changed

- Moved tunnel profile, height, roof and span controls and overpass span/pier spacing controls out of Road Details into the Paint Roller. Ordinary road settings preserve all attachments.
- Fixtures are generated along curved, sloped and banked spline geometry; interior lights are limited to actual tunnel spans and leave junction openings clear.
- Light fixtures and emissive sections are cached separately from asphalt. GPU asphalt buffers are retained during attachment-only edits, and unchanged tunnel/overpass geometry and server-measured piers are reused.

### Breaking

- Schema 8 module persistence and packet protocol 11.

### Notes

- The manual decoration section/gap editor and Phase 2 marking/stencil/Japanese text features are preserved. NeoForge 21.1.248 and Java 21 are kept.

## [0.3.0-dev2] — Phase 2 checkpoint

### Added

- Persisted independent edge, median and interior-divider marking sets with seven patterns, visibility, pair direction, RGB colors and precise widths/dash/gap/stripe spacing. Whole-set hover/click selection and multi-set property editing preserve unrelated values.
- Straight+left/right arrows, horizontal STOP and complete numeric stencils, plus character spacing, rotation, lane-relative position and scale controls. New placements require explicit Apply; Cancel does not change the road.
- Manual steel guardrails, concrete barriers and bollards in Paint Roller decoration editing: independent ranges/IDs, sides, lengths, move, extend/shorten, split, gaps, color and deletion. Sections are preserved through Road Details Apply; deleted section collision is removed.

### Changed

- Replaced the basic stencil chooser with a scrollable visual gallery using actual mesh silhouettes, categories, search and local saved presets.
- Expanded Japanese/Unicode glyph coverage using OFL-licensed Noto CJK JP bitmap data; existing glyph appearance and travel alignment are retained. Native committed Unicode and clipboard paste are tested; IME composition remains unverified.
- Stopped decorative guardrail generation in new overpasses and their junction boundaries. Old rails migrate into editable saved sections without silently removing existing decorations.
- Separated asphalt and paint render caches. Paint/stencil changes retain unaffected asphalt buffers; decoration edits rebuild their module meshes independently. Preview geometry is coalesced on workers.
- Isolated asynchronous GameTest fixtures into separate named batches to avoid cross-fixture network snapshot churn.

### Fixed

- Independent edge overrides are respected at junction approaches, avoiding both a continuous border and duplicate per-road edge stripes.

### Security

- Revisions, ownership, distance, ranges, identities and geometry limits are validated on the server. Decoration IDs cannot collide with road/junction/render-layer identities or overwrite another road’s module.

### Breaking

- Save schema 7 / network protocol 10; clients and server require the same checkpoint.

### Notes

- See PHASE2_REPORT.md and VALIDATION.md for final test results and limitations.

## [0.3.0-dev2] — Phase 1 checkpoint

Minecraft 1.21.1 · NeoForge 21.1.248 · Java 21. Based on the existing 0.3.0-dev1 project.

### Added

- Persisted one-way flow for 1, 2, 4, 6 and 8 lanes, reverse flow, white one-way dividers and lane direction guide arrows.
- Merge / Split Workshop: staged flow settings, end lane count, taper length, cancellable in-world preview and Apply.
- The opt-in `meshBenchmark` task and reproducible fixtures. See PERFORMANCE.md for measured results and limits.

### Changed

- Calculate each junction arm's clipping mask once, then use prepared containment/disjoint tests before robust boundary clipping.
- Index junction deck triangles for paint draping; combine contiguous same-color glyph strips while retaining color layer order.
- Index sampled spans for junction heights, preserving nearest-span tie ordering and bank interpolation.
- Reuse physical junction foundations on traffic/paint edits; traffic-only edits also reuse existing asphalt deck faces.
- Build simple ribbon footprints directly from their exact perimeter, retaining robust per-cell union for folded or self-intersecting ribbons.
- Reuse tunnel/overpass/barrier meshes and their sections across traffic/paint revisions with unchanged physical boundaries.
- Precompute Bezier handles and invariant tunnel profiles; share arc lookups and avoid stream allocations in collision bounds.
- Partition ordinary asphalt and shoulder surfaces into adjacent ribbons instead of placing asphalt underneath a nearly coplanar shoulder layer.
- Ease lane additions/drops over an adjustable final stretch of a spline. Pavement, shoulders, dividers, collision, tunnel/overpass widths, supports and lane references use the changing profile.
- Extend ramp controls to 8–64-block merge lengths and 5–45-degree departure angles. Explicit ramp handles retain the selected angle even with 45-degree construction yaw snapping.
- Follow the parent curve and slope when seeding ramps, including a parallel auxiliary section. Existing ramp reconfiguration remains supported.

### Removed

- Per-segment hashed color bands, so changing LOD does not change the asphalt grain pattern.

### Fixed

- GPU section origins corrected from 64-block to 16-block units, matching the actual section grouping and reducing large-coordinate float precision loss.
- Shell spans that overlap a junction are detected even if the module does not cover the junction's origin. The corresponding parametric arm is clipped, other elevations are retained, and exterior walls stay within applicable module spans.
- Mixed-dimension touching paint is normalized before planar overlay, preventing a junction build failure exposed by one-way markings.

### Breaking

- Save schema 6 reads schemas 1–5. Packet protocol 9 requires dev2 on both client and server.

### Notes

- Old roads retain their prior flow and width; no automatic world-wide conversion.
- The original dev1 archive remains unchanged; this is a separate Phase 1 project/build.
- Phase 2 Paint Roller overhaul and manual-only decorations, and Phase 3 group/multi-deck tools, are not included yet. See UPDATE_PLAN.md.

## [0.3.0-dev1] — Junctions, ramps and Paint Roller

### Added

- Restrained dotted lane guides and ramp chevron treatment.
- Ground barrier sides and open/enclosed shared tunnel roofs.
- Merge-first on/off ramps with taper/heading/auxiliary-lane controls, saved module links and independent one-way direction. Existing merges can be reconfigured/repositioned while retaining highway points and ramp identity.
- Stacked-deck selection/focus (K), sampled clearance warnings and retained obstruction-aware piers.
- Paint Roller item/native 16-color gallery: asphalt/shoulder tint, separator designs, lane/grid-snapped custom stencils, Japanese/Latin lettering, and select/edit/remove operations.

### Changed

- Clip tunnel/overpass/solid barrier shells and collision to shared junction boundaries. Cache prepared shell masks.
- Blend road tint through shared pavement and retain colored approach paint.
- Extend parent/child lane groups to two-lane roads; preserve explicit child-lane branch references and grid anchors.

### Fixed

- Background traffic conversion surviving settings Apply, menu closing and held-item changes. Separate job IDs/progress/cancellation; a settings edit queues behind conversion and rebases unchanged geometry.

### Breaking

- Save schema 5 reads 1–4; protocol 8 requires matching clients/server.

### Notes

- NeoForge remains 21.1.248.
- Validation: 102 unit tests, 23 dedicated GameTests with actual optional IV, standalone checks, and native vanilla/Complementary client workflows. Full-city performance and full vehicle-pack driving remain unverified.

## [0.2.3-dev1] - 2026-10-16

### Added

- Persisted Right-hand / Left-hand traffic with right-hand defaults, physical compass-correct lane directions, traffic-aware inner/outer turn lanes and outgoing one-way exit filtering.
- Details → Traffic with a single-road setting and queued nearby conversion: 16/32/64/128-block radii, whole-spline selection, owner/operator validation, eight-road batches, progress and cancellation retaining completed batches.
- Coalesced asynchronous client geometry, crossing previews, road previews and road LOD preparation. Old GPU meshes remain during replacement preparation.
- Physical-direction, migration, snapshot-isolation, stale-work, section-budget and queued server regressions.

### Changed

- Server connection plans, junctions, module meshes and collision are prepared on immutable worker snapshots. Epochs/permissions are revalidated at commit, and authoritative geometry/collision installed together. Affected overpass terrain sampling is bounded to two modules per tick.
- A soft 2 ms / 2,048-quad upload/relighting budget is shared across roads, junctions, modules and shader passes; sections are split into at most 512 quads. Shader/native pipeline state is preserved and conservative spline-hull visibility bounds are used.
- Collision shapes are reused for traffic-only changes.

### Fixed

- Corrected left/right turn classification.

### Breaking

- Schema 4 reads schemas 1–3. Packet protocol 7 requires matching clients/server.

### Notes

- Old worlds stay left-hand until explicitly converted. The optional IV 24.0.0 adapter is retained.
- Passed 86 unit tests, 19 GameTests with IV, and native client workflows with vanilla rendering and Complementary Reimagined. See VALIDATION.md for scope and limits.

## [0.2.2-dev-iv1] - 2026-10-16

### Added

- Optional Immersive Vehicles 24.0.0 collision queries for overlay roads, junctions and module colliders. Wheel contacts merge with IV’s native collision depths; overlap checks also see newly placed roads despite IV’s block-air cache.
- Version-sensitive wrapper signature checks, six adapter regressions, and three optional tests calling the actual IV wrapper on a dedicated GameTest server.

### Changed

- Synthetic road contacts are marked by object identity so IV treats them as unbreakable solids, without reclassifying or breaking terrain/water at the same coordinates.

### Notes

- IV’s signed motion corrections, clamping and native block contacts are preserved.
- NeoForge 21.1.248, save schema 3, protocol 6 and the 0.2.1 shader fix are retained. This is a collision development build, with full vehicle-pack driving still unverified.

## [0.2.1] - 2026-10-15

### Changed

- Kept the lit vanilla road shader as the no-pack fallback, preserving day/night lighting and correct camera-relative fog for cached section-local vertices.
- Keyed GPU cache invalidation to the active vertex layout. Compatible shadow/main programs share buffers; shader on/off toggles refresh them. Draws resolve the active program each time instead of holding a stale shader after a reload.
- Added six geometry regressions for slopes, banking, large-coordinate junctions, tunnel profiles, shoulders, overpass faces and degenerate normals.

### Fixed

- Roads disappearing with Iris and Complementary Reimagined. With a shader pack active, cached road, junction and module meshes now use Minecraft's standard entity-cutout shader pipeline, white albedo texture, full lightmap/texture coordinates and surface normals. No shader loader or pack is required or bundled.
- Framebuffer, texture units, shader selection and color are restored after rendering so enclosing terrain/shadow passes retain their state.
- Corrected triangle/side-wall/tunnel/deck face orientation for shader lighting.

### Notes

- Kept NeoForge **21.1.248**, saved-data schema 3 and packet protocol 6. Existing 0.2.0 roads need no migration.
- Exact shader setup, graphical checks and remaining limits are recorded in `VALIDATION.md`.

## [0.2.0] - 2026-10-15

### Added

- Topology-derived turn-arrow paint, incoming white stop bars and zebra crosswalks, with independent road-approach switches.
- Editable Box, Arched and Circular tunnel shells, configurable height/span, open bores and physical shell collision.
- Editable overpass deck undersides, physical guardrails, configurable spans/spacing and server-measured piers that avoid roads below.
- Parent/lane-child spline groups for roads wider than two lanes, deterministic child IDs, bank-aware lane curves and cached editing guides.
- The native Details editor with staged Paint/Tunnel/Overpass/Lane group controls and one atomic Apply operation.
- Module snapshots/deltas, deletion cleanup and cached module geometry/collision.

### Changed

- Extended collision indexing to all sectors touched by larger module shapes.

### Fixed

- Stale tool-use cooldowns when changing worlds and duplicate native-menu background blur.

### Breaking

- Saved-data schema 3 reads schema 1/2; packet protocol 6 requires matching clients and server.

### Notes

- Kept Minecraft 1.21.1 / NeoForge 21.1.248 / Java 21.
- Passed 65 unit tests and 13 dedicated-server GameTests. In-game checks covered module Apply/Cancel, paint toggles/Reset, lane guides and save/reload; actual captures are included. See VALIDATION.md.

## [0.1.4] - 2026-10-15

### Added

- Automatic intersections when new/edited road splines cross at the same height, including interior curved spans.
- Adaptive cubic bounds, cached spatial search and exact parameter refinement; overpasses, parallel/coincident roads and self-crossings remain separate.
- Persistent intersection graph nodes and shared junction surfaces without moving control points or replacing terrain.
- Cyan crossing guides, an INTERSECTION preview count and ownership warnings, controlled by the existing Connect toggle.
- Crossing geometry, persistence, shared-mesh and dedicated-server collision/permission regressions.

### Changed

- F1 now also hides the custom tool HUD.
- Edits are limited to 64 connections; atomic permission validation and deduplication of existing point/interior junctions are preserved.

### Fixed

- Construction overlays are drawn after cutout/transparent terrain, so grass no longer overwrites previews.

### Breaking

- Bumped packet protocol to 5. Install matching 0.1.4 clients/server.

### Notes

- Kept Minecraft 1.21.1 / NeoForge 21.1.248 / Java 21 and saved-data schema 2.
- All 48 unit tests and 9 dedicated-server GameTests passed. Verified actual tool placement, crossing preview, Enter submission, saved graph, world reopening, draft cancellation and F1 hiding in Minecraft; in-game captures included. See VALIDATION.md for actual results.

## [0.1.3] - 2026-10-15

### Added

- A road shader with integer lightmap coordinates, smooth vertex-light interpolation and vanilla fog; surfaces and paint respond to night, sky occlusion and block lights.
- Automatic nearby connections for new/moved control points, preview/HUD feedback and an Apply/Cancel-aware Workshop toggle.
- Schema 2 attachment offsets with schema-1 loading.

### Changed

- Cached light refresh updates at most two visible sections per frame without rebuilding spline geometry.
- Branch anchors now obey horizontal and vertical snapping; bounded graph offsets connect to the original curve without moving it.
- The server snaps new/moved points, validates all connection revisions/ownership/proximity, then commits the road and junctions together.

### Breaking

- Bumped packet protocol to 4.

### Notes

- Kept Minecraft 1.21.1 / NeoForge 21.1.248 / Java 21.
- All 35 unit tests and 5 dedicated-server GameTests passed. Graphical checks verified day/night/block lighting, automatic joins, B branching and the Workshop connection toggle; an actual Minecraft lighting comparison is included.

## [0.1.2] - 2026-10-15 — NeoForge 21.1.248 build

### Changed

- Retargeted compilation and the loader dependency minimum from NeoForge 21.1.259 to 21.1.248, as requested.

### Notes

- Kept mod version 0.1.2, saved-data schema 1 and packet protocol 3.
- Verified compilation, 26 unit tests, 3 dedicated-server movement GameTests and graphical client startup on 21.1.248.

## [0.1.2] - 2026-10-15

### Added

- Four regression tests.

### Changed

- Smoothed profile-height blending at road edges.
- Expanded junction regions for acute fork angles and merged neighboring connections on the same hill.

### Fixed

- Missing asphalt on steep branch approaches, by collecting profiles along spline distance and trimming against the corresponding road arm.
- Markings and shoulders are draped over the actual junction deck triangles, fixing floating or submerged overlays on slopes.
- Invalid projected polygons are repaired before clipping.

### Breaking

- Bumped road packet protocol to 3 so both sides use matching geometry/collision prediction. Install 0.1.2 on client and server.

### Notes

- Existing schema-1 worlds require no migration.
- Graphical single-player smoke test rendered saved sloped and acute junctions; actual Minecraft screenshots included. All 26 unit tests and 3 dedicated-server movement GameTests pass.

## [0.1.1] - 2026-10-15

### Added

- Matching collision for clipped roads and corner infill, with cached invalidation on road/junction changes.
- Bundled JTS Core 1.20.0 using NeoForge Jar-in-Jar with retained upstream licenses.

### Changed

- Replaced overlapping connected road meshes with a shared, triangulated junction surface.
- Trimmed incoming ribbons and internal side walls; rounded concave corners and rebuilt outer edge lines.
- Interrupted center/lane markings through the connection core.
- Merged neighboring junction regions sharing a road to avoid duplicate junction surfaces.

### Breaking

- Bumped road packet protocol to 2: install 0.1.1 on both sides.

### Notes

- Control points, spline curves, road IDs and graph topology are preserved; schema-1 worlds need no migration.
- Passed 22 unit tests and 3 dedicated-server movement GameTests, including standing on corner infill outside both original ribbons.
- Connected roads temporarily use fixed 0.5-block tessellation across LODs for stable seams. Client GPU inspection and two-client play testing remain pending.

## [0.1.0] - 2026-10-15

First development implementation of Create: Roads for Minecraft 1.21.1, NeoForge 21.1.259 and Java 21.

### Added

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

### Notes

- Experimental limitations: stepped collision, overlapping junction surfaces, dimension-wide snapshots, synchronous rebuilds, and no implemented tunnel/module shells or traffic adapter. Client visual and multiplayer validation is tracked separately.
