# Validation record — Create: Roads 0.2.0

Recorded 2026-10-15. Minecraft 1.21.1, NeoForge **21.1.248**, JDK 21.0.12.1, ModDevGradle 2.0.148, Gradle 9.2.1 and official Mojang/NeoForm mappings. JTS Core 1.20.0 remains bundled with Jar-in-Jar.

## Automated verification

- Gradle compilation, resource processing and development JAR build succeeded.
- **65 unit tests passed:** the original 48 regressions plus 17 tests covering this update.
- **13 dedicated-server GameTests passed**, using the production packet handler and entity collision mixin. The server shut down cleanly.
- Saved-data schema **3** reads schemas 1/2. Packet protocol **6** requires matching 0.2.0 clients and server.

The 17 new unit tests cover stable lane-child identities/directions, parent movement and lane-width changes, curved/banked lane sampling, arc-distance lookup across segment boundaries, all three hollow tunnel profiles, editable tunnel span/height, open underpass space and physical rails/piers, module persistence/collision rebuild, cache reuse and removal, legacy marking defaults/future module metadata, malformed module parameters, collision sectors for larger module shapes, automatic paint generation/toggle invalidation, marking flag round-trip, incoming-lane stop/crosswalk ordering, suppressing paint at ordinary end-to-end road joins, and crosswalks on one-way exits without stop bars. The combined-arrow geometry is also checked for accidental holes.

The four added server tests send actual road/module edits and verify walkable decks, physical tunnel walls/guardrails, module save/load, atomic rejection of malformed module settings, and server-measured pier bases with columns omitted over a lower road. The pier fixture clears the GameTest harness's barrier ceiling above its test ground columns; production modules never clear or replace terrain blocks.

## Graphical verification

A Minecraft client on NeoForge 21.1.248 ran with Mesa software OpenGL.

- Existing 0.1.4/schema-2 intersections acquired automatic arrows, stop bars and zebra crosswalks without moving their original splines.
- Shift-selected a six-lane curved road, opened R → Details → Tunnel, enabled a tunnel and canceled. Reopening confirmed Off; then Apply created an Arched shell with height 6 along the entire road.
- Selected an elevated four-lane road, enabled Overpass with pier spacing 16, and applied. Its underside, guardrails and terrain-based piers rendered above the separate lower road. The saved network contains six piers, omitting the pair that would obstruct the crossing below.
- Selected an intersection approach, turned crosswalks Off, applied, and reopened Details to verify the saved switch. Reset plus Apply restored them.
- The selected wide-road view displayed the parent guide and blue lane children. Native Workshop and Details headings were verified after fixing duplicate background blur.
- Saving the QA world produced schema 3, five roads, one graph intersection and two module records, retaining the edited tunnel height/span, bridge spacing and six pier bases.

A fresh client session reopened the saved schema-3 QA world and rendered both modules again, including the stored pier layout and tunnel profile. The release client confirmed clean stop bars/crosswalks, solid recognizable combined arrows and no yellow paint stubs inside the crossings; its regression rejects accidental polygon holes. Longitudinal paint is cleared from the junction core through the crosswalk so isolated yellow stubs do not remain inside the crossing. Historical 0.1.4 graphical checks remain in docs/VALIDATION-0.1.4.md.

## Limits of these checks

Collision is a conservative approximation. Tunnel strips, guardrails and deck undersides use cached AABBs; roads retain half-block surface cells. Tight bends, strong banking, steep grades, tiny entities and third-party vehicles require further coverage. Modules do not excavate terrain, add world blocks or automatically place lights. Module shells do not occlude Minecraft's world lightmap. There are no automatic tunnel junction halls or branch openings in guardrails.

Lane children are constrained offsets of one parent, with deterministic IDs. Independent child control-point editing, lane divergence/merges and traffic AI are not implemented. Marking switches apply to a road's approaches at its junctions, rather than individual lane-turn routes. Short arms/crowded connections can omit paint. The topology supplies turn options; this is not a traffic simulation.

No remote two-client session, city-scale performance benchmark, shader-pack compatibility test or external vehicle integration run was performed. Network deltas, dedicated-server code and client rendering are tested separately. Road/module caches and bounded uploads are implemented, but this is not a city-scale performance claim.

## Environment

Build tools and dependency caches are isolated outside the source archive. A build-only Java agent supplies the Java executable path to NeoForm Runtime because ProcessHandle cannot discover it in this environment. It is neither shipped nor required on normal systems. Normal users build with JDK 21 and ./gradlew build. Development logs include nonfatal authentication-key and audio-device errors; the virtual-display client uses Mesa software OpenGL.
