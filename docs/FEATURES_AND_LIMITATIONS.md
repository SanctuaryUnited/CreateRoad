# 2.3.1-dev1 current scope

Automatic optional Create standard-track crossing panels, road/track lifecycle updates, sampled curves, server collision, persistence and synchronization are implemented. Existing road/decor/parking tools are retained. Gates, signals, AI and tunnel revamp are future work. See AUTOMATIC_CROSSINGS.md and CROSSING_TEST_RESULTS.md for exact supported geometry, performance/resource caps, migration and actual test results. Previous notes below are historical.

---

# Anchor rewrite — current feature status

Use [ANCHOR_REWRITE.md](ANCHOR_REWRITE.md) for the current implemented features, controls and remaining limitations, and [ANCHOR_TEST_RESULTS.md](ANCHOR_TEST_RESULTS.md) for tested environments. Historical checkpoint details follow.

---

# Decoration / lighting checkpoint

Implemented: independent roadside/light side buttons; three streetlight styles; three tunnel light styles; tunnel/overpass editor relocation; staged built-road/draft editing; real server-authoritative illumination; shared-cell cleanup; chunk deferral; separate cached fixture/emission geometry; preserved manual decoration ranges.

Current limits: lights are always on and use white/warm-white geometry with vanilla uncolored block light. No time-of-day switching, redstone or colored world illumination. A light node cannot be created inside a terrain/fluid/player block; clear tunnel interiors yourself. Shader bloom and colored emission vary by shader pack. Tunnel lights use the existing Box, Arched and Circular profiles and omit junction openings rather than adding central suspended fixtures. New-road attachment defaults last for the current client session. The gallery edits one built road at a time; the future Multiselection Wand is still outside this checkpoint. Manual streetlight/tunnel-light span splitting is not exposed in the section editor yet. Guardrail/barrier/bollard sections remain independently editable.

See [DECOR_LIGHTING_REPORT.md](DECOR_LIGHTING_REPORT.md) for verification and scope.

---

# dev2 Phase 2 status

Phase 1 remains included. Phase 2 adds functional independent marking sets, visual stencil selection/search/presets, full-number and combined-arrow stencils, expanded licensed Japanese bitmap coverage, staged paint placement and manual guardrail/barrier/bollard sections. Asphalt, paint and decorations have separate cache identities.

See PHASE2_REPORT.md for controls and complete implemented scope. The main remaining limits are unverified native IME composition; finite bitmap/font coverage; generated junction paint controlled per road rather than individually selectable records; midpoint split/gap controls with numeric range adjustment; approximate deck/shell collision; and untested vehicle-pack driving. Custom edge overrides stop at the junction clear zone. Manually overlapping sections can still overlap visually.

Multiselection Wand, named saved groups, Save/Load/Delete/Export/Import, group transformations/undo and multi-deck generation remain Phase 3. This build does not include placeholder Wand functionality.

The notes below are **historical Phase 1/dev1 status**, superseded by this section and PHASE2_REPORT.md.

---

# dev2 Phase 1 status

Implemented in this checkpoint: mesh caches and robust simple-ribbon fast path; 16-block GPU origins; adjacent asphalt/shoulder geometry and stable asphalt color; one-way 1/2/4/6/8-lane flow; reversible stored lane direction; eased end lane-count transitions; Merge / Split settings with in-world preview/cancel/apply; longer adjustable curve/slope-aware ramp seeds; partial tunnel-span junction clipping with arm/elevation filtering.

Remaining limits:

- This is Phase 1 of the requested update. Independent marking sets, the visual gallery/text overhaul and manual-only decoration sections are Phase 2. The Multiselection Wand, named groups, Save/Load/Delete, Export/Import, group undo and multi-deck generator are Phase 3. See UPDATE_PLAN.md for every requested category.
- Tapers occupy the last configured part of a road and keep its parent centerline. The current editor does not choose a separate left/right widening policy or provide a dedicated arbitrary mid-road topology split command.
- Added/dropped lane guides converge at the transition edge; a new branch requires a fully available lane at its attachment. Existing child-lane junctions are protected from edits that move their attachment.
- Ramp modules remain single-lane. The auxiliary-section preset supplies an editable parallel/taper approach; full multi-lane weaving and lane-to-lane traffic routing remain future work.
- Ramp controls expose 8–64-block merge lengths and 5–45-degree departure handles. Width-transition controls expose 8–128 blocks. Other existing per-road point/area budgets remain enforced.
- Junction perimeter unions, fillets, triangulation and dense paint can still take noticeable CPU time on wide/complex intersections. The benchmark measures pure geometry fixtures, not server TPS, GPU upload latency or FPS in a populated modpack.
- Geometry generation remains on worker threads, with bounded main-thread publication/uploads. Replacements can still appear after several upload frames. Extremely dense or overlapping user-created roads need further testing in the actual world.
- Existing explicit overpass modules still generate their legacy decorative rails in Phase 1. Removing that automatic generation and migrating decorations to individually editable sections belongs to Phase 2.
- Collision remains a half-block deck approximation and conservative shell-face boxes. It is server authoritative, but is not mathematically smooth wheel collision. Actual IV vehicle-pack driving is not established by query/GameTests.
- Native rendering checks cover the fixture and available software GPU. They do not establish that every reported flicker in the user's world/modpack is fixed, or certify all shader packs, reload/toggle scenarios or hardware drivers.

Prior-version notes below are historical. Use VALIDATION.md for this checkpoint's tests.

---

# Features and limits — 0.3.0-dev1

## Implemented

- NeoForge 21.1.248 / Minecraft 1.21.1 / Java 21 standalone mod and complete Gradle source.
- Editable cubic Bézier overlay roads; independent grid/yaw/height snapping; curved/sloping/banked deck data; real indexed collision; save/load and authoritative synchronization.
- Parent/child lane groups on all 2/4/6/8-lane roads, explicit child-lane graph attachments, grid-aligned branch anchors, stable lane/road IDs.
- Shared junction pavement plus junction-aware tunnel/overpass/solid barrier meshes and matching collision. Connected mouths and junction center stay open; exposed edges receive walls/barriers. Open/enclosed tunnel junction roofs.
- Merge-first on/off ramps, editable taper/heading/auxiliary section, correct one-way entrance direction, saved module references, reconfiguration and repositioning without replacing highway control points.
- Independent stacked roads and collision layers, K ray-based deck cycling, focused lower-deck paint selection, advisory clearance preview, support-column obstruction checks.
- Paint Roller item and native gallery: 16 colors; asphalt/shoulder tint; solid/dashed/double/default/none separators; custom lane-relative arrows/bars/crosswalks/chevrons/text; subset of Japanese lettering; select/edit/remove custom stencils.
- Dotted through-lane/fork guidance, ramp separation chevrons where footprint permits, independent road switches, traffic-aware automatic approach arrows/stops/crosswalks.
- Separate background conversion job and ordinary edit identities. Apply/menu closing/item switches retain conversion; progress HUD; explicit conversion-only cancellation; metadata-only queued Apply rebase.
- Bounded workers, immutable geometry snapshots, atomic graph/collision publication, cached GPU meshes, prepared shell clip masks, bounded uploads/relighting, culling, unconnected-road LOD and collision broad phase.
- Retained optional IV 24.0.0 query bridge, no mandatory Create/Traffic Simulator/IV/rendering dependency.

## Current limits

- Development build, Creative-only construction and paint; no crafting, costs or traffic AI.
- Half-block deck contact and conservative wall bounds approximate smooth geometry. Steep slopes, very tight bends and arbitrary vehicle suspension need further work. Full IV content-pack driving was not tested.
- The shared tunnel chamber uses a simple roof with maximum participating height; straight bores keep their profile. Mixed styles may have visible transition steps. No automatic tunnel lighting, terrain excavation, portals or structural engineering.
- Solid barriers are concrete-like beams; no metal rail styles. Junction boundary routing is shared by participating modules, so mixed-style boundary ownership is deterministic rather than manually styled edge by edge. Left/Right refer to spline-forward geometry, not each lane's travel direction.
- Acute/near-coincident approaches can still yield large junction footprints. Self-junctions and parallel-road merges are not generally solved. Ramp chevrons are clipped to available shared pavement and may be sparse on very narrow/tangent merges.
- Ramp modules currently use a single one-way lane. Ramp merge reconfiguration requires its sole junction to be the highway connection. Additional connected branches must be disconnected first. Remaining ramp points are retained; invalid long/short segments reject the whole edit. Changes moving existing child attachments are rejected.
- Clearance is a sampled deck warning, not full vehicle/tunnel-envelope validation. K only cycles decks intersected by the aim ray. Previewing paint on a lower deck can be occluded by an upper deck. Supports may be omitted; automatic relocation/cantilever structures are not implemented.
- Paint separators are styled per road, not per individual boundary. Auto paint has per-road switches/colors rather than individually editable generated objects. Custom crosswalk stencils span one lane. Arbitrary Unicode, Korean presets, arbitrary free-position decals, repaint brushes across partial road lengths and paint undo history remain future work.
- Lettering uses a longitudinal column of glyphs; horizontal text layout is future work.
- Custom stencils store lane + segment/parameter. They follow moved control points, but changing segment count/lanes can hide invalid references; roads are not automatically remapped to preserve every stencil after topology edits.
- Changed roads rebuild whole-road geometry. Snapshot allocation, initial save loading, legacy direct API refreshes and main-thread terrain support sampling remain potential costs. CPU/GPU caches have no global memory cap. Soft upload budgets can be exceeded by an indivisible upload. More small buffers can add draw calls.
- Dimension snapshots include all roads; tracking-chunk subscriptions, huge-network streaming and two-client playtesting remain outstanding. Background jobs end on dimension/world exit/shutdown and do not resume after restart.
- The client was checked with vanilla and one Iris/Sodium/Complementary combination on software graphics. No FPS improvement, zero-freeze guarantee, city-scale benchmark, hardware GPU result, other shader-pack compatibility or rich PBR asphalt material is claimed.
- Protocol 8 needs this version on both sides. Save schema 5 reads 1–4; downgrading is unsupported for new fields.

See README.md for controls and VALIDATION.md for exact test coverage. Historical feature documents in docs/ describe older versions only.
