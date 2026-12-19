# 3.0.0

- Built for Minecraft 1.21.1 and stock NeoForge 21.1.248 with Java 21 (Temurin 21.0.6). The `create_roads-3.0.0.jar` archive passed the verifier, and its `neoforge.mods.toml` reports version 3.0.0. All 453 unit tests passed, including two new save-retention regressions.
- The dedicated GameTest server ran four times after the fixes. Three runs passed all 128 required tests. One run passed 126 of 128, failing `connectedramproutecommitsatomicallyandkeepsstackeddeckseparate` and `retainedcutandterrainreplaytogether`. Both have failed intermittently in earlier releases. `wandpastemovedeleteundokeepsoriginal`, which failed in every recent release, passed in all four runs after the test changes but failed in the run before them. The cause is unknown, so it is not counted as fixed.
- The run before the test changes failed four magnetic tests. They removed anchors with a raw `setBlock`, which deliberately no longer deletes magnetic tracks. All 27 anchor removals in `MagneticGameTests` now go through the real creative player break path. A new test, `onlyanauthorizedbreakremovesmagneticlinks`, covers four cases: another player cannot break the anchor, a non-player removal keeps the track, the owner's break removes it, and the owner can delete a track left without an anchor by sending `MAGNETIC_DELETE` as a Hammer holder.
- Save schema 17 and protocol 51 are unchanged. Use the same build on clients and servers.
- This run did not exercise a real Minecraft client, the exact Youer 1.21.1-e3158632 / NeoForge 21.1.252 server, PlotSquared, shader packs or Create. Fixtures that need Create return early when it is absent and are counted as passes.
- Player join and dimension changes were not tested with the new magnetic resync throttle. The throttle lets the first resync through and always allows one after a dimension change, but a live join and dimension-change check is still outstanding.
- No GameTest runs a save from a newer schema through a world load. The read-only path is covered only by unit tests.

# 3.0.0-dev6-universal.31

- Stock NeoForge 21.1.248 with Minecraft 1.21.1 and Java 21. The JAR archive verifier passed. All 451 unit tests passed.
- The final dedicated server run passed 126 of 127 required GameTests. Failures were `wandpastemovedeleteundokeepsoriginal`. The first run of this build passed 124 of 127 and reported `streetlightsfollowclockandtunnellightstayson`, `wandpastemovedeleteundokeepsoriginal`, `connectedramproutecommitsatomicallyandkeepsstackeddeckseparate`.
- The new server regression covered the selected dirt branch, junction marking, reverse travel on a normal road, and rejection of reverse travel on a dedicated racetrack. Unit tests covered forward and wrong-direction hits, wide gates, wall orientation, settings round-trip, and dedicated surface direction.
- Existing road data format carries forward. Race data is per dimension in a separate saved-data file. Network protocol 51 requires matching versions on clients and servers.
- This run did not exercise a real Minecraft client, an actual multi-driver Grand Prix, Youer, shader packs, or a Xaero install. The in-game race cards, sky overlay, light glow, world guides, and waypoint import still need interactive verification. Spatial race closure only applies to ambient drivers and spawns. Manual waypoint import is the available Xaero path.

# 3.0.0-dev6-universal.30

- Built for Minecraft 1.21.1, stock NeoForge 21.1.248 and Java 21. All 447 unit tests passed. The final dedicated-server run passed 125 of 126 required GameTests. Failures in the final run were `wandpastemovedeleteundokeepsoriginal`.
- The C8 GameTest passed item placement, both 16-color channels, switching the driver and passenger positions between left-hand and right-hand drive, and save/reload. The preceding run also reported a ramp transaction and a retaining-cut test failure.
- The revised Smooth and Voxel assets and inventory icon were verified in the JAR. The prior release and this release have identical wheel pivots and paint channel assignments. The Blender file reopened with both editable scenes.
- Model and item IDs, vehicle dimensions, and save and protocol formats carry forward. This verification used stock NeoForge. Minecraft client rendering, shader packs, live client join/dimension changes, and the exact Youer server build were outside this run.

# 3.0.0-dev6-universal.29

- Built for Minecraft 1.21.1, stock NeoForge 21.1.248 and Java 21. All 447 unit tests passed. The final dedicated-server run passed 125 of 126 required GameTests. The existing `wandpastemovedeleteundokeepsoriginal` test still fails. A streetlight test failed on the prior run and passed on the final run.
- The Corvette GameTest placed the registered item, exercised all 16 values in both paint channels, boarded the two seats, checked the cockpit coordinates in both drive configurations, and restored the model ID, colors and drive side from entity storage.
- Both meshes were verified in the JAR. They have the same four wheel pivots, with steering on the front axle. The Blender file reopened with editable Smooth and Voxel scenes and named paint materials.
- Network protocol 50 and the save format are unchanged. The C8 adds a vehicle item and model ID. Use matching builds on client and server.
- Interactive Minecraft client rendering, shaders, live client join/dimension changes and the exact Youer server build were outside this verification run.

# 3.0.0-dev6-universal.28

- Built for Minecraft 1.21.1, stock NeoForge 21.1.248 and Java 21. All 447 unit tests passed. The dedicated-server suite reported 124 of 125 required tests passing. The existing Road Wand undo regression `wandpastemovedeleteundokeepsoriginal` still fails.
- The expanded modular crossing test exercised a separate curb and gantry assembly, a buried conduit connection, a nine-block cantilever, synchronized roof and curb warning flashes, gate lowering and reset after power was removed.
- Existing crossing registry IDs and block state properties are preserved. New crossing blocks add registry entries. Protocol 50 is unchanged. Use matching releases on server and client.
- Live Create train runs, Minecraft client rendering, Complementary Reimagined and the exact Youer build were outside this run. The Blender scenes use the registered crossing models and textures, with staged track, road and gate pose. See CANTILEVER_CROSSING.md for setup.

# 3.0.0-dev6-universal.27

- Built with Java 21 for Minecraft 1.21.1 and stock NeoForge 21.1.248. The distribution JAR passed the archive verifier. All 447 unit tests passed.
- The final dedicated-server suite reported 124 passes out of 125 required GameTests. The earlier Road Wand regression `wandpastemovedeleteundokeepsoriginal`, already reported in .26, is the remaining failure. It fails on the assertion that undo restores the selection and preserves the original road. The passing regressions cover gate and roof-light synchronization and modular signal-head and turn-arrow phase inheritance. The unit suite tested in-grade parallel rail infill against transverse, elevated and off-road track, and verified that one Both guardrail layer produces rails on both edges.
- Connection protocol 50. Match the JAR on clients and servers. Existing signal registrations and road identities are preserved. Additional crossing, signal, and décor settings use optional save fields. Local construction profiles live in `config/create-roads-presets.snbt`.
- Blender reopened the asset file successfully. Its three scenes use the registered block models and their custom lens and crossbuck textures. The assembled road, rails, and gate pose are staged in Blender.
- The stock server run had no Create dependency installed. Create-only fixtures that return early on an absent dependency were counted as passes by the harness. Live moving Create trains, in-game UI, Complementary Reimagined and the exact Youer 1.21.1-e3158632 setup with NeoForge 21.1.252 remain unverified.

# 3.0.0-dev6-universal.26

- Minecraft 1.21.1, stock NeoForge 21.1.248 and Java 21. 446 unit tests and 122 of 124 required dedicated-server GameTests passed.
- Passed the paired-pier and lower guardrail clearance regression, road module save round-trip, and actual under-deck block-light placement and cleanup. The light regression also checks the voxel fixture and lens meshes.
- Full-suite failures: wandpastemovedeleteundokeepsoriginal, engagedassistskipsdecoronly.
- Baseline .25 rerun failures: hammerlinksformawalljunctionwiththreeroutableexits.
- The new bridge options are optional road-module data. Connection protocol is 49. Use matching client and server builds.
- The Blender render uses exported road, deck, pier, guardrail and light fixture meshes. Blender adds its own environment lighting using the emitted node positions. Live Minecraft client rendering, Complementary Reimagined and exact Youer 1.21.1-e3158632 were outside this verification run.

# 3.0.0-dev6-universal.25

- Minecraft 1.21.1, stock NeoForge 21.1.248, Java 21. Passed 445 unit tests and 122 required dedicated-server GameTests.
- The diamond regression checks rotated Wand placement, all four crosswalks at each terminal, and stop paint in both approaching crossroad lanes and the arriving off-ramp for every supported highway width.
- The change applies to the built-in layouts. Packet protocol 48 and the save format carry forward from .24. Live client play, exact Youer 1.21.1-e3158632 and native shaders were outside this test run.

# 3.0.0-dev6-universal.24

- Minecraft 1.21.1, stock NeoForge 21.1.248, Java 21. Passed 445 unit tests and 122 required dedicated-server GameTests.
- Dedicated-server regressions cover layered and manual fill, Hammer undo/redo, Road Wand paste and undo, bridge and lower-road clearance, rotated highway layouts, and all four rendered approaches at both diamond terminals.
- Network protocol is 48. Existing road and terrain save formats are unchanged. Use the matching client and server JAR.
- The terminal image uses exported junction meshes. Its terrain is a Blender visualization. Live client play, exact Youer 1.21.1-e3158632, live PlotSquared, native shaders and optional Create-specific integration were outside this verification run.

# 3.0.0-dev6-universal.23

- Minecraft 1.21.1, NeoForge 21.1.248 and Java 21. Passed 445 unit tests and 119 required dedicated-server GameTests, including the Inverted Diamond's Road Wand placement validation with a 90-degree rotation.
- A first server run recorded one intermittent failure in the existing magnetic wall-junction fixture. The complete follow-up run passed.
- The merge and split paint fix applies when loading existing saved roads. Game saves and packet protocol are unchanged from .22.
- In-game client rendering, Complementary Reimagined, Youer and optional Create-specific integration were outside this verification run. The Blender scene uses the mod's exported geometry.

# 3.0.0-dev6-universal.22

- Java 21, Minecraft 1.21.1, NeoForge 21.1.248. Passed 442 unit tests and 118 required stock dedicated-server GameTests.
- The roundabout, diamond and cloverleaf passed the Road Wand server placement validator with a 90-degree rotation. The follow-up suite reported one intermittent failure in the existing magnetic wall-junction test, which passed in the main release run.
- The Bridge Deck editor restores controls for the existing overpass, pier survey and collision pipeline. Game saves and packet protocol are unchanged from .21.
- Exact Youer, live PlotSquared and optional Create-specific integration were outside this run.

# 3.0.0-dev6-universal.21

- Passed 442 unit tests and 118 required dedicated-server GameTests on Minecraft 1.21.1, NeoForge 21.1.248 and Java 21. The automatic exit tests cover a ceiling anchor, a blocked placement, and undo/redo with a changed exit position.
- The integrated Minecraft client exercised direct confirmation, cancellation without placing an anchor, automatic placement and synchronization, and the resulting anchor and road after a Nether round trip.
- Create-specific integration, exact Youer and live PlotSquared were outside this verification run. Existing terrain and claim checks apply to the generated anchor.
- Install matching client and server JARs. Automatic anchor placement uses protocol 47. Saved magnetic roads retain the existing data format.

# 3.0.0-dev6-universal.20

- 442 unit tests and 117 dedicated-server GameTests passed on Minecraft 1.21.1, NeoForge 21.1.248, Java 21 and Create 6.0.10.
- The new server regression verifies an anchor-gated build, save/load, undo and redo, and a motorcycle traversing the half-loop-to-half-roll route.
- The integrated Minecraft client exercised R, live resizing, Auto and scales 1–4, server preview confirmation, synchronized delivery after build, and the preset surviving a Nether round trip. Exact Youer and live PlotSquared were unavailable for verification.
- An earlier run hit one intermittent failure in the existing wall-junction fixture. It passed on a clean server run.
- New optional magnetic inversion data is persisted on the link. Earlier saved geometry loads via the ordinary route. Install matching releases because .20 uses protocol 46.

# 3.0.0-dev6-universal.19

- Passed 439 unit tests and 116 dedicated-server GameTests on Minecraft 1.21.1, NeoForge 21.1.248 and Create 6.0.10. The suite includes shared-anchor magnetic forks and wall junctions.
- Checked the compiled magnetic editor for removal of the junction button. This checkpoint changes the client editor and version metadata. Saved roads and network protocol use the .18 format.
- Exact Youer 1.21.1-e3158632 and live PlotSquared were unavailable for verification.

# 3.0.0-dev6-universal.18

- 439 unit tests and 116 dedicated-server GameTests created with Minecraft 1.21.1, NeoForge 21.1.248 and Create 6.0.10 passed.
- Optional saved fields preserve earlier conventional junction paint. Existing roads and crossing states are compatible with .17 data.
- Install matching releases on server and client. Exact Youer and live PlotSquared remain unverified.

# 3.0.0-dev6-universal.17

- Dedicated Minecraft 1.21.1 / NeoForge 21.1.248 with Create 6.0.10 passed all 116 GameTests.
- Daylight light nodes and traffic signal aspects use ordinary server block updates. Match client and server mod versions.
- The exact Youer and PlotSquared deployment still requires a live check.

# 3.0.0-dev6-universal.16

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Install matching server and client builds for packet protocol 45. Road save schema 17 remains in use. PlotSquared v7 protection is optional on Bukkit hybrid servers.

---

# 3.0.0-dev6-universal.15

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Road save schema 17 and packet protocol 44 remain in use. The shadow pass runs on the client. Install the same build on server and clients to keep the revised Wall Cut portal geometry in sync.

---

# 3.0.0-dev6-universal.14

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Road save schema 17 and packet protocol 44. Update the server and clients together for matching visuals and light placement. Sound Physics Remastered is optional on clients.

---

# 3.0.0-dev6-universal.13

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Install matching client and server builds for protocol 44. Saved road schema stays at 17. See [tunnel connection update notes](TUNNEL_CONNECTION_UPDATE.md).

---

# 3.0.0-dev6-universal.12

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Client and server use protocol 43. See [tunnel update notes](TUNNEL_UPDATE.md) for compatibility and verification.

---

# 3.0.0-dev6-universal.11

Minecraft 1.21.1, Java 21 and stock NeoForge 21.1.248. Client and server use protocol 42. Exact Youer, remote multiplayer, and Complementary Reimagined remain unverified. See [the magnetic traffic update](MAGNETIC_TRAFFIC_UPDATE.md).

---

# 3.0.0-dev6-universal.10

Client and server use protocol 41. Verified with Minecraft 1.21.1, Java 21 and stock NeoForge 21.1.248. Remote multiplayer, Youer 1.21.1-e3158632, Create in the user's modpack, and Complementary Reimagined remain unverified. See [verification and limits](DUAL_SIDED_SUPPORTS.md).

---

# 3.0.0-dev6-universal.9

Client and server use protocol 40. The project targets Minecraft 1.21.1, Java 21 and stock NeoForge 21.1.248. The full user modpack, exact Youer deployment and Complementary Reimagined were unavailable.

---

# 3.0.0-dev6-universal.8

The palette hotfix retains protocol 39 and the existing save data. Verified against stock NeoForge 21.1.248. The supplied crash log was from a client running NeoForge 21.1.259. The full user modpack and the exact Youer deployment were unavailable.

---

# 3.0.0-dev6-universal.7

Clients and servers use protocol 39. The project targets Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Youer and Complementary Reimagined were unavailable for this checkpoint.

---

# 3.0.0-dev6-universal.6

Minecraft 1.21.1, Java 21 and stock NeoForge 21.1.248. Client and server use protocol 38. The exact Youer 1.21.1-e3158632 deployment and Complementary Reimagined were unavailable for this checkpoint. See the [Magnetic Truss update notes](MAGNETIC_TRUSS_UPDATE.md).

---

# 3.0.0-dev6-universal.5

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Both client and server must use protocol 37. Exact Youer, remote multiplayer and Complementary Reimagined were not exercised for this checkpoint.

---

# 3.0.0-dev6-universal.4 mixed junctions and markings

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Install the same protocol 36 build on both client and server. Existing road and magnetic track saves load in place. Youer 1.21.1-e3158632, remote multiplayer and Complementary Reimagined remain unverified for this checkpoint. See [the checkpoint notes](MIXED_JUNCTIONS.md) for verification results.

---

# 3.0.0-dev6-universal.3

Stock NeoForge 21.1.248, Minecraft 1.21.1 and Java 21. Passed 411 unit tests and all 99 dedicated GameTests. Protocol 35 carries forward. Exact Youer and the Iris/Sodium/Complementary Reimagined combination remain unverified.

---

# 3.0.0-dev6-universal.2

Stock NeoForge 21.1.248, Minecraft 1.21.1 and Java 21. Passed 410 unit tests and all 99 dedicated GameTests. Existing road edit packets and protocol 35 carry forward. Youer and remote multiplayer remain unverified for this checkpoint.

---

# 3.0.0-dev6-universal.1

Stock NeoForge 21.1.248, Minecraft 1.21.1 and Java 21. All 99 required dedicated GameTests passed. Match JARs on client and server for protocol 35. Exact Youer, remote multiplayer and Complementary Reimagined remain unverified.

---
# 3.0.0-dev6-branch.3

Stock NeoForge 21.1.248, Minecraft 1.21.1 and Java 21. All 99 required GameTests passed. The change is limited to junction surface rendering and retains protocol 34. Exact Youer and Complementary Reimagined were unverified.

---

# 3.0.0-dev6-branch.2

Stock NeoForge 21.1.248, Minecraft 1.21.1 and Java 21. All 408 unit tests and 99 required dedicated GameTests passed. The saved format and protocol 34 carry forward. Exact Youer e3158632 and remote multiplayer were unverified.

---

# 3.0.0-dev5-magnetic.4

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. See the [magnetic walking guide](MAGNETIC_WALKING.md) for verification. Use matching JARs and protocol 34. Exact Youer e3158632 / NeoForge 21.1.252, remote multiplayer and Complementary Reimagined remain unverified.

---

# 3.0.0-dev5-magnetic.3

Minecraft 1.21.1, Java 21, NeoForge 21.1.248. Passed 408 unit tests and
97 required dedicated-server GameTests. The patch changes derived magnetic
render geometry. Existing save formats and protocol 34 carry forward.
Use matching client and server builds. Exact Youer e3158632 with bundled
NeoForge 21.1.252 and Complementary Reimagined remain unverified.

---

# 3.0.0-dev5-magnetic.2

Minecraft 1.21.1, Java 21, NeoForge 21.1.248. Passed 407 unit tests
and 97 required dedicated-server GameTests. The wall-junction test verifies
server-side construction, driving all three exits, save/load round trip
and updating the network after one arm is removed. A native integrated
client opened the standard and magnetic Hammer menus.

Use matching client and server JARs. Protocol 34. Exact Youer e3158632
with bundled NeoForge 21.1.252, remote joins, optional Create runtime
and Complementary Reimagined remain unverified for this patch.

---

# 3.0.0-dev5-magnetic.1

Stock NeoForge 21.1.248, Minecraft 1.21.1 and Java 21.
407 unit tests and 97 required dedicated-server GameTests passed.
A motorcycle completed the full offset loop and the existing wall test
traversed all three exits. Optional Create runtime, exact Youer, remote
client sessions, camera modes and Complementary Reimagined remain unverified.

Use matching client and server JARs. Protocol 34. See
[the magnetic geometry guide](MAGNETIC_ROAD_GEOMETRY.md).

---

# 3.0.0-dev5-construction.1

Stock NeoForge 21.1.248, Minecraft 1.21.1, Java 21. 403 unit tests and
96 required dedicated-server GameTests passed. The mod archive check passed.

Use matching client and server JARs. Protocol 33. Ordinary road schema
unchanged. Magnetic links read optional taper and decoration data.
GameTests used stock NeoForge with optional integrations absent. Native menu
and wrench interactions, external joins, dimension changes, Create runtime,
Youer e3158632/NeoForge 21.1.252, and Complementary Reimagined were not verified.

See [the construction guide](CONSTRUCTION_OVERHAUL.md) for migration and scope.

---

# 3.0.0-dev4-merge5.10 schedule editor and stop naming

Minecraft 1.21.1, Java 21, stock NeoForge 21.1.248. Passed 399 unit
tests and 96 required dedicated-server GameTests. New coverage
exercises the placement naming entry point, name persistence and discovery,
schedule instruction replacement, duplicate stop names, and stale edit rejection.

Deploy merge5.10 on the client and server. Protocol 32 adds the stop naming
menu and the two serverbound editing packets. The existing schedule, spawner,
and stop formats are unchanged. Native client rendering and keyboard interaction,
remote joins, dimension changes, Complementary Reimagined, and Youer
1.21.1-e3158632 with NeoForge 21.1.252 remain unverified.

---

# 3.0.0-dev4-merge5.9 traffic control and dispatch

Minecraft 1.21.1, Java 21, stock NeoForge 21.1.248. Passed 399 unit
tests and 94 required server GameTests. Tests cover the
schedule inventory and settings round trip, direct multilane right-turn
routing, approach clearance, and stuck cleanup with a rider aboard.
Existing scheduled bus, freight transfer and trailer docking tests remain in
the suite.

Use merge5.9 on both client and server. Protocol 31 reserves this revision
for the new menu and registries. Existing Book and Quill routes are supported.
Native client screen interaction, remote joins and dimension changes,
Complementary Reimagined, and the exact Youer build remain unverified.

---

# 3.0.0-dev4-merge5.8 trailer docking and spline entry

Minecraft 1.21.1, Java 21, stock NeoForge 21.1.248. Passed 399 unit
tests and 91 required server GameTests. The docking test
uses driving input to back a Spear into a parked box trailer, hitch using
the normal interaction, and pull both vehicles onto an inclined spline.
The test verifies fifth-wheel alignment while climbing. The existing hitch
tests also cover the other truck and trailer pairings, misalignment and
obstructions. Existing world collision and movement-packet tests passed.

An aligned unhitched tractor can back under the trailer nose. Reverse
movement is limited at the kingpin. Hitched trailers sample road and block
support under their axle and use smaller pitched chassis clearance checks.

Client and server should both run merge5.8. Protocol 30 and the saved hitch
format are unchanged. Native client feel, Youer and shader testing remain
unverified.

---

# 3.0.0-dev4-merge5.7 road traffic and freight

Minecraft 1.21.1, Java 21, stock NeoForge 21.1.248. Passed 399 unit
tests and 90 required server GameTests. Traffic tests cover
ordered stops through a directed spline junction, refusing disconnected
crossings, passenger boarding without driver authority, occupied-vehicle
despawn protection, dispatching a coupled freight rig, NeoForge automation
handlers, logging product isolation, and unload item counts.

Use merge5.7 on both client and server. Protocol 30 adds AI and destination
metadata plus synchronized trailer cargo. Traffic block data, schedules, and
trailer cargo persist with the world. There is no new road save schema.
The server suite covers the item handlers used for Create integration.
An installed Create belt and funnel, third-party wood packs, native route
sign rendering, remote joins and dimension changes, Complementary Reimagined,
and exact Youer 1.21.1-e3158632 with bundled NeoForge 21.1.252 remain unverified.

---

# 3.0.0-dev4-merge5.6 freight vehicles

Minecraft 1.21.1, stock NeoForge 21.1.248 and Java 21. 399 unit tests
and all 87 required server GameTests passed. The freight tests
exercise every tractor and trailer pairing via the normal hitch interaction,
paint inheritance, reciprocal link data on save/load, independent turn
articulation, detachment, and rejection of obstructed or misaligned hookups.

Use merge5.6 on the client and server. Protocol 29 includes new vehicle entity
data and the driver-only horn action. Trailer links are stored by entity UUID
in each dimension. Hauling uses the existing road vehicle hull with a separate
trailer clearance check. This release includes the two trailer chassis.
Cargo loading and automated dispatch are pending. Native client visuals and
audio, live remote client join/dimension change, Complementary Reimagined,
and exact Youer 1.21.1-e3158632 with NeoForge 21.1.252 remain unverified.

---

# 3.0.0-dev4-merge5.5 SC Transit buses

Minecraft 1.21.1, stock NeoForge 21.1.248 and Java 21. All 399 unit tests
and 85 required server GameTests passed. The bus tests cover registered
item placement, model persistence, passenger boarding, the articulated
bus's 49 distinct seat positions, occupancy limits, and keeping passenger
assignments when the driver leaves. Articulation state survives serialization.

Use merge5.5 on the client and server. Protocol 28 synchronizes seat
assignments and articulation. Bus collision uses the existing vehicle
hull. Vehicle models have static destination signs in this build.
Native client visual checks, Complementary Reimagined and exact Youer
1.21.1-e3158632 with bundled NeoForge 21.1.252 remain unverified.

---

# 3.0.0-dev4-merge5.3 magnetic junction mesh

Merge5.3 rounds interior corners of the shared magnetic deck and gives it
priority over separate turnout overlays. It moves ordinary rails and bands
back from connected mouths. It is a visual change to magnetic junctions.

All 399 unit tests and 83 required stock NeoForge GameTests passed. The
actual wall junction mesh was exported for an independent Blender render.
Native Minecraft shader appearance remains unverified.

---

# 3.0.0-dev4-merge5.2 automatic magnetic junctions

Passed 399 unit tests and all 83 required GameTests on stock NeoForge
21.1.248 with Minecraft 1.21.1 and Java 21. The new server test builds the
inverted approach and three wall-junction exits with normal Hammer operations,
checks the derived wall deck, drives a bike through each exit, verifies
persistence and removes an arm to check that the junction updates. The fixture
runs above the stock test world's surrounding blocks.

The junction is derived from saved anchor links. Protocol 27 and road schema 17
are retained. Use merge5.2 on both sides so the client shows the new junction
deck and preview. Native Minecraft visuals, Complementary Reimagined and exact
Youer 1.21.1-e3158632 with NeoForge 21.1.252 remain unverified.

---

# 3.0.0-dev4-merge5.1 magnetic transition rendering

Passed 399 unit tests and all 82 required GameTests on stock NeoForge
21.1.248 with Minecraft 1.21.1 and Java 21. Four geometry regressions cover
the skewed approach, road markings, smooth and voxel surfaces, a ramp with
increasing clearance, grade separation, inverted decks and far-world coordinates.

The overlap mask only changes render geometry. Protocol 27, ordinary road
schema 17, magnetic saved data and collision behavior stay compatible with
merge5. Painting and snow use the clipped ordinary road mesh. The native
Minecraft render, Complementary Reimagined, and exact Youer 1.21.1-e3158632
with bundled NeoForge 21.1.252 remain unverified.

---

# 3.0.0-dev4-merge5 steering and magnetic junctions

The final build passed 395 unit tests and all 82 required GameTests on stock
NeoForge 21.1.248 with Minecraft 1.21.1 and Java 21. Network protocol 27
requires merge5 on the client and server. Ordinary road schema 17 and vehicle
IDs are retained. Magnetic link data remains dimension-local.

New tests cover a lane change and a queued asphalt junction turn at preserved
guided speed. The magnetic server test builds a multi-arm junction with the
same server edit operations as the Hammer. It verifies right-turn driving,
continuous floor-to-wall orientation, grade separation, lane-specific and
full-width boost, detection of a short zone crossed in a single physics step,
save/reload, undo and redo. Existing tests for vertical driving across an
anchor and walking through an inverted roll also pass.

The native Minecraft client, live player join and dimension-change sync,
Complementary Reimagined and exact Youer 1.21.1-e3158632 with bundled NeoForge
21.1.252 remain unverified. The workspace lacks a working native display and
the exact Youer build.

---

# 3.0.0-dev4-merge4.1 Ford Focus visual pass

All 393 unit tests and 81 required stock NeoForge GameTests passed on the
final asset build. A prior run during Blender rendering timed out in three
road-edit tests. The sequential rerun passed. The build uses protocol 26
and road schema 17. This is an asset update for the Focus variants.

The editable Blender project opens and the preview was rendered from its
geometry. All four game meshes retain the original wheel pivots and fit
the existing vehicle bounds. Minecraft client visuals, Complementary
Reimagined and the exact Youer server build remain unverified.

---

# 3.0.0-dev4-merge4 magnetic roads

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Protocol 26 synchronizes
magnetic tracks. Ordinary road schema 17 and vehicle IDs are retained.
Magnetic spans save independently by dimension.

All 393 unit tests and 81 required stock NeoForge GameTests passed. The
magnetic GameTests exercise oriented driving across a shared vertical
anchor, magnetic links after serialization and removal, walking through
an inverted barrel roll, and a motorcycle holding that same roll. The
standalone geometry check also covers a vertical loop and corkscrew.
A native display could not be started here. Shader visuals, camera feel,
authenticated multiplayer joins, and exact Youer 1.21.1-e3158632 / NeoForge
21.1.252 are unverified for this build.

---

# 3.0.0-dev4-merge3.1 motorcycle resize

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Protocol 25 keeps client and
server geometry matched. Existing vehicle IDs and road schema 17 are retained.
Passed 393 unit tests and 79 required NeoForge server GameTests. The motorcycle
GameTest exercises both bike models, rotated bounds, a mounted player on a
tilted saddle, and entity serialization and reload. Native client visuals,
authenticated multiplayer joins, Complementary Reimagined and exact Youer
1.21.1-e3158632 / NeoForge 21.1.252 were not exercised.

---

# 3.0.0-dev4-merge3 source checkpoint

Target versions remain Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Network
protocol 24 and road schema 17. Older saves default to the original asphalt
material. The inventory picker is client-side and uses the existing staged paint edit.
The merger has standalone Java 21 geometry and driving-physics checks. The stock NeoForge
build and GameTests were blocked at the Gradle distribution download and
the local artifacts lacked the full compile classpath. Native client,
Complementary, dedicated server join/save, Immersive Vehicles, and exact
Youer 1.21.1-e3158632 / NeoForge 21.1.252 remain unverified for this checkpoint.
Vehicle spawn, lane acquisition and junction handoffs, movement collision,
driver packets, save/reload, and mounted camera behavior require runtime QA.
Historical results below apply to the named earlier releases.

---

# 3.0.0-dev4 — current verification

Protocol22, schema16 + hybrid SavedData v1 unchanged.393 unit tests /78 required stock NeoForge21.1.248 server GameTests passed. Native client/shader/exact Youer/IV gameplay not repeated. Client rendering/resource patch; no new server world mutation. Earlier records below are historical.

---

# 3.0.0-dev3 — current verification

Protocol22; schema16 + hybrid SavedData v1.390 unit tests and78 required stock NeoForge21.1.248 GameTests passed, including configured placement of all seven arrow pieces. Native/shader/exactYouer/IV gameplay not retested. Earlier records below describe earlier builds.

---

#3.0.0-dev2 — segmented arrows

Protocol21, schema16 + hybrid SavedData v1.390 unit tests /78 required stock NeoForge21.1.248 server GameTests passed. New piece BlockItem placement and prefab directions exercised. No fresh native/Youer/shader/IV gameplay certification. See SEGMENTED_ARROW_PATCH.md. Older records below are historical.

---

# 3.0.0-dev1 — current verification

Target remains NeoForge21.1.248 / MC1.21.1 / Java21; protocol20, old spline schema16 plus additive hybrid SavedData v1. Fresh stock NeoForge server GameTests cover new blocks/dyes/prefab undo along with retained collisions. Exact Youer e3158632 / NF21.1.252, IV gameplay and shader-enabled client verification are not repeated for this build. No new IV/Lithium/Create requirement. See TEST_RESULTS_3.0.0-dev1.md and HYBRID_3_STATUS.md. Older results below describe older builds only.

---

## 2.3.1-dev4 validation

Island shoulder clipping, continuous matching solid perimeter markings and closed guardrail seams. See ISLAND_BOUNDARY_FIX.md for tests, install instructions and actual limitations. 379 unit tests and 69 stock NeoForge GameTests with/without Create passed. Exact Youer/native/shader/IV tests were not repeated. Schema 16 / protocol 19 unchanged. Lithium remains incompatible in the reported setup.

# 2.3.1-dev3 current verification

373 unit tests passed; all 69 required server GameTests passed on stock NeoForge 21.1.248 and exact Youer 1.21.1-e3158632 / bundled NeoForge 21.1.252, each with Create 6.0.10 and without it. Three Create-dependent fixtures short-circuit when absent. Agent-free Youer saved QA-world reopen/startup/save/shutdown passed with/without Create. Same final JAR, no extra Bukkit plugins or IV runtime.

Exact screenshots, native client/shaders, authenticated remote joins/dimension travel and actual IV vehicles remain unverified. See DECORATION_BOUNDARY_FIX.md and docs/decoration-boundary-validation. Older records below are historical.

---

# 2.3.1-dev2 current validation

369 unit tests passed. All 68 required GameTests passed on stock NeoForge 21.1.248 and exact Youer 1.21.1-e3158632 / bundled NeoForge 21.1.252, both with actual Create 6.0.10 and without Create. Three Create fixtures intentionally short-circuit in absent-Create runs. Installed-Create runs include real blocks/Bezier connections and the new segmented-graph/eight-lane width fixture. The same final JAR passed agent-free Youer startup, saved QA-world reopen and normal shutdown with/without Create. No extra plugins or IV runtime installed.

Native client/shader appearance, exact user scenes, authenticated remote client join/dimension travel, actual train traversal and IV gameplay remain unverified. See CROSSING_WIDTH_FIX.md and docs/crossing-width-validation. Earlier records below are historical.

---

# 2.3.1-dev1 current validation

364 unit tests passed. All 67 required GameTests passed on each of stock NeoForge 21.1.248 and exact Youer 1.21.1-e3158632 (2026-09-28T08:27:33Z), bundled NeoForge 21.1.252, both with actual Create 6.0.10 and without Create. The two Create-dependent fixtures short-circuit in absent-Create runs; the installed-Create runs exercise actual track/curve APIs. Same final production JAR passed agent-free Youer startup, saved QA-world reopen and normal shutdown with/without Create. No extra plugins or IV runtime were installed.

Native client/shaders, authenticated remote joins/dimension travel, actual train traversal and IV vehicle gameplay remain unverified for this update. See CROSSING_TEST_RESULTS.md and docs/crossing-validation for exact evidence and limits. Earlier records below are historical.

---

# 2.3.0-dev1 current validation

All 65 required server GameTests passed on stock NeoForge 21.1.248 and exact Youer 1.21.1-e3158632 (2026-09-28T08:27:33Z), bundled NeoForge 21.1.252. Same final JAR also passed agent-free Youer startup, saved QA-world reopen and normal shutdown. No plugins or IV runtime were installed. Client visuals, shaders, authenticated remote client join/dimension behavior and real IV vehicles remain unverified. See PHASE3_TEST_RESULTS.md and docs/phase3-validation for current evidence; older sections below are historical.

# 2.2.0-dev2 — Parking expansion

Final JAR SHA-256 **9a530534de9adcc7d0490ee67c8f512f0ee48af35b7e2b1780bb0f372c3ac83c**. Java 21 / Minecraft 1.21.1 / build target NeoForge 21.1.248. Schema 14, protocol 17.

340 unit tests, all 61 required stock NeoForge 21.1.248 GameTests, and all 61 required exact Youer build 920 / 1.21.1-e3158632 / NeoForge 21.1.252 tests passed. Final Youer tests used a fresh disposable flat QA world, no additional plugins and **no IV runtime installed**. The same final JAR reached Done and saved/shut down normally on Youer without a QA agent. Optional IV absence paths ran; real IV vehicles, full packs, native client UI, joins/dimension travel and shaders are not certified by these checks.

A reused QA-world standing assertion failed before an executor interruption; stored vanilla barrier blocks were found at its landing column. The clean-world final run passed. See PARKING_EXPANSION_TEST_RESULTS.md for exact scope, evidence, caveats and remaining work. Older compatibility records below are historical and do not establish dev2 native/IV verification.

---

# 2.2.0-dev1 — Parking and placement

Final JAR **874c4c4884bb30a2ffe9d0444a08e54f7c30f4246628daf9c4f51e4790528563**. Minecraft 1.21.1 / Java 21 / compile target NeoForge 21.1.248. Save schema 13; protocol 16; matching client/server builds required.

327 unit tests; 58 required GameTests passed on each of stock NeoForge 21.1.248 + IV 24.0.0 and exact Youer official build 920 / commit e315863237815205021e0255f3057cca22eb28a0 / 1.21.1-e3158632 (2026-09-28) / NeoForge 21.1.252 + IV 24.0.0, no extra plugins. Final JAR agent-free Youer startup/shutdown passed. Native integrated client join, saves, actual reopen and dimension isolation/resync passed. Full user plugins/modpack, shaders and physical vehicle gameplay remain unverified. See PARKING_TEST_RESULTS.md and docs/parking-validation.

Older records below are historical.

---

# 2.1.0-dev4 — Gallery UI fix

Final JAR 914c5de156902f1317643f15e66414fd1e4e164ec2979e7d5c10a1d159bef2ba: 313 unit tests; all 56 required GameTests on stock NeoForge 21.1.248 / IV 24.0.0 and Youer build 920 / 1.21.1-e3158632 / NeoForge 21.1.252 / IV 24.0.0, no extra plugins. Agent-free Youer startup/shutdown passed. No server data, networking or collision behavior changed. See GALLERY_FIX_TEST_RESULTS.md; older records below are historical.

---

# 2.1.0-dev3 — Arrow patch

Final production JAR e062ab0c0bdcdaa7c6f049b5addfa92cbf5cafef2ac87fadce22b8caf45614d5: normal Youer startup/shutdown plus all 56 required tests on Youer 1.21.1-e3158632 / NeoForge 21.1.252 and IV 24.0.0, no additional plugins. Stock NeoForge 21.1.248 / IV also passed 56 required tests. Full user pack and shaders unverified. See ARROW_UPDATE_TEST_RESULTS.md.

---

# 2.1.0-dev2 — Paint update

Java 21, Minecraft 1.21.1, NeoForge build target 21.1.248 unchanged. Final production JAR 21887f18ee5a24b8d1b1324d58abfb076fd0779859aafe16008b410e7422149f: 292 unit tests and all 56 required GameTests passed on stock NeoForge 21.1.248 + IV 24.0.0 and Youer official build 920 / 1.21.1-e3158632 / NeoForge 21.1.252 + IV 24.0.0, no additional plugins. Agent-free Youer startup/shutdown and native client painting/save/reopen/dimension round trip passed. Full user packs/shaders/OS IME unverified. See PAINT_UPDATE_TEST_RESULTS.md. Older records below are historical.

---

# 2.1.0-dev1 — Paint update

Java 21, Minecraft 1.21.1, NeoForge build target 21.1.248 unchanged. Final production JAR 4e2eb1e805513db9d94491398326360418ed16752aa44dace4c53a0937241efb: 280 unit tests and all 55 required GameTests passed on stock NeoForge 21.1.248 + IV 24.0.0 and Youer official build 920 / 1.21.1-e3158632 / NeoForge 21.1.252 + IV 24.0.0, no additional plugins. Agent-free Youer startup/shutdown and native client painting/save/reopen/dimension round trip passed. Full user packs/shaders/OS IME unverified. See PAINT_UPDATE_TEST_RESULTS.md. Older records below are historical.

---

# Phase 1 Fix 3 — 2.0.4-phase1-fix3

236 unit tests passed. All 53 required server tests passed on dedicated NeoForge 21.1.248 + IV 24.0.0 and exact Youer e3158632 (2026-09-28) / NeoForge 21.1.252 + IV 24.0.0, no additional plugins. Same production JAR used; agent-free Youer startup/shutdown and native client world-reopen passed. Complete user packs, shaders and arbitrary IV packs remain unverified. No collision behavior changed. See PHASE1_FIX3_TEST_RESULTS.md for evidence and known 3D ramp seam. Older records below are historical.

---

# Phase 1 Fix 2 — 2.0.3-phase1-fix2

Current development checkpoint: all 220 unit tests and all 53 required server tests on stock NeoForge 21.1.248 + IV 24.0.0 and exact Youer e3158632 / NeoForge 21.1.252 + IV 24.0.0 passed. Normal agent-free Youer startup/shutdown and native client save/reopen passed. Zero additional Youer plugins. Same production JAR verified by SHA-256. Full user pack, shaders and arbitrary IV packs unverified. Short steep ramp seams remain; consult PHASE1_FIX2_TEST_RESULTS.md. Older records below are historical.

---

# Phase 1 Fix 1 — 2.0.2-phase1-fix1

Current patch: 208 unit tests, all 52 required stock NeoForge 21.1.248 + IV checks, all 52 required exact Youer e3158632 (NeoForge 21.1.252) + IV checks, plus normal Youer startup/shutdown and native workflows/reopen. Same JAR on client/server. Full user pack, shaders and arbitrary IV packs remain unverified. Current evidence: PHASE1_FIX1_TEST_RESULTS.md and docs/phase1-fix1-validation. Older records below describe earlier builds.

---

# Phase 1 — current compatibility

Build 2.0.1-phase1; Minecraft 1.21.1 / Java 21 / NeoForge target 21.1.248. Protocol 14; schema 11. Same JAR on both ends.

| Runtime | Current result |
| --- | --- |
| Dedicated NeoForge 21.1.248 + IV 24.0.0 | All 52 required GameTests passed |
| Exact Youer 1.21.1-e3158632 (2026-09-28), bundled NeoForge 21.1.252 + IV 24.0.0 | All 52 required tests passed; zero plugins |
| Exact Youer, no QA agent | Normal startup and clean shutdown passed |
| Native vanilla Minecraft client | Branch/continuation, both child directions, tools, dimension round trip and actual saved-world reopen passed |
| Full user pack / arbitrary IV vehicles / shaders | Unverified |

The final tested server JAR is byte-identical to the deliverable. SHA-256: `7e7e7682a56056c4913c991de282bd1826f4f12918cba362534c542bcf7054ca`. See PHASE1_TEST_RESULTS.md. Existing server-authoritative world-query, movement validation, structural collision and optional IV/hybrid hooks remain. No global no-clip or disabled anti-flight checks are introduced. Earlier records below refer to earlier builds.

---

# 2.0.0-dev1 — current compatibility record

Minecraft 1.21.1 / Java 21 / compile target **NeoForge 21.1.248**. Protocol **13**, schema **10**. Install the same build on both ends; back up before editing worlds.

| Environment | Actual final verification |
| --- | --- |
| Stock dedicated NeoForge 21.1.248, IV 24.0.0 | All 51 required GameTests passed, including registered-player packet handling, structural collision and optional IV wrapper cases |
| Exact Youer 1.21.1-e3158632 (2026-09-28T08:27:33Z), bundled NeoForge 21.1.252, IV 24.0.0 | All 51 required tests passed; zero user plugins |
| Exact Youer, no QA agent | Normal startup reached Done, then clean shutdown |
| Native Minecraft 1.21.1 client | Actual four-tool fixture, parent-to-child branch, decoration preservation, normal join and dimension round trip passed; vanilla/software OpenGL |
| Full user plugin/mod pack, arbitrary IV vehicle packs | Not reproduced or certified |
| Complementary Reimagined / shaders | No shader-enabled check in this update |

The optional QA agent enables GameTest registration/summary only; it is not distributed in the mod and does not modify road or collision logic. The common world-query, registered-player movement validation and signature-gated hybrid hooks remain server-authoritative. Road collision is still a conservative half-block raster with structural/decorative bounds; the tests do not establish continuous tire physics or every content-pack vehicle's behavior.

See ROADS_2_TEST_RESULTS.md, ROADS_2_LIMITATIONS.md and docs/roads2-validation for this build. JAR SHA-256: `2d45add519b3590dd8fe36c41f7e7a7921d69938e8e37aebb8a31c480d45c4b7`. Earlier records below describe earlier builds and do not supersede this table.

---
<!-- historical-record -->
# Stripe Join Fix — 0.4.0-dev1+stripe-joins.1

The final patch passes all 47 required server GameTests on stock NeoForge 21.1.248 and exact Youer 1.21.1-e3158632 (bundled NeoForge 21.1.252), with real optional IV 24.0.0 installed and no user plugins. Separate normal Youer startup without the QA agent passed. The native client fixture passed normal join and synchronized shared-anchor stripe geometry. No collision/network changes were introduced. Shader/full-modpack checks remain unverified. See STRIPE_JOIN_FIX.md and docs/stripe-validation for exact scope and evidence.

The earlier anchor compatibility record follows as history.

---

# Anchor build — 0.4.0-dev1+anchors.1

Minecraft 1.21.1 / Java 21. The compile target remains **NeoForge 21.1.248**. Client/server protocol is **12**; install the same build on both ends.

| Environment | Scope |
| --- | --- |
| Stock NeoForge 21.1.248 | Unit tests and dedicated GameTests, with the real optional IV 24.0.0 runtime. Exact results: ANCHOR_TEST_RESULTS.md. |
| Youer 1.21.1-e3158632, 2026-09-28T08:27:33Z; bundled NeoForge 21.1.252 | Exact published server archive started successfully; dedicated GameTests executed with IV 24.0.0. No user plugins installed. Exact results: ANCHOR_TEST_RESULTS.md. |
| Native Minecraft client | Disposable offline integrated-world fixture, vanilla rendering. Anchor construction, UI, decorations, vegetation confirmation, slopes and intersection editing exercised. The grid-snapped child branch and dimension round-trip snapshot checks passed. |
| User's complete server/mod/plugin pack | Not reproduced. Plugin-specific protection, pack-specific vehicles and live multiplayer behavior require testing on a backup instance. |
| Complementary Reimagined | Existing shader rendering path retained; no shader-enabled test performed for this update. |

The common world-query/movement collision hooks and optional signature-gated hybrid support are retained. This build also fixes painted, connected roads losing deck/shoulder collision because the collision raster previously depended on asphalt render colors. Regression coverage includes actual world queries, registered-player movement packets, floating-player support, rail gaps/deletion, tunnel/streetlight bounds, and IV wrapper contact logic. Conservative half-block road rasterization remains; a complete continuous vehicle physics implementation is not claimed.

## Youer QA method

The official server artifact used is `MohistMC/Youer` commit/build **e3158632**, GitHub Actions run **36397380882**, artifact **10959565523**. Downloaded archive SHA-256: `3a5d26646cd2ebbbd9f5d257603640f383720e811907c36c3d809cadf7106873`.

Normal startup was checked without a QA agent. The opt-in testing run uses `tools/youer-qa/EnableGameTestsAgent.java` solely to allow NeoForge's production-disabled GameTest registration and print the test command summary to the console. It does not modify collision, movement checks, permissions or road logic. It is not included in the mod JAR. Neither IV nor the Youer/Minecraft server binaries are redistributed in this source package.

Read-only diagnosis remains `/create_roads collision`. Capture `/version`, the patch version, relevant mods/plugins and the server log at an affected road when reporting a pack-specific problem. Do not treat these checks as certification for arbitrary future Youer versions or plugins.

The previous patch's compatibility record below is historical, including its then-unavailable Youer/IV checks.

---

# Server compatibility target

Minecraft 1.21.1, Java 21. The distribution remains built against **NeoForge 21.1.248**. Jonny's production server uses **Youer**, which is now a standing project compatibility target; see AGENTS.md for future patch instructions.

| Environment | Verification |
| --- | --- |
| Stock NeoForge 21.1.248 | Final clean build and automated server checks; see SERVER_COLLISION_FIX.md and docs/server-collision-validation. |
| Stock NeoForge 21.1.262 | Additional automated build/server check, corresponding to the NeoForge version in inspected upstream Youer source. This is not an actual Youer run. |
| User's exact Youer build and plugins | Not yet supplied; unverified. Need /version output, server latest.log and relevant mod/plugin list to reproduce this installation. |
| Minecraft client with user's full modpack | Not exercised in this patch. Install the same patch client-side so prediction uses the new world hook. |
| Immersive Vehicles | Optional existing bridge retained unchanged; actual IV runtime not installed for this patch's tests. |

## Integration

WorldCollisionMixin adds cached overlay shapes to CollisionGetter.getBlockCollisions for actual Level instances. Vanilla/NeoForge entity movement, step-up, noCollision, getCollisions and ordinary player packet validation consequently see the same roads and modules. Vanilla's iterator is retained; no blocks or terrain are replaced. Removing the former Entity.collectColliders injector avoids appending the road geometry twice.

ServerRoadSupportMixin retains vanilla's air check but prevents an air-only support verdict when a physical overlay is nearby. It does not disable flight checks globally.

Some hybrid servers include Paper's alternate hasNewCollision(ServerLevel, Entity, AABB, AABB) path, which can query collision utilities directly. YouerMovementMixin is enabled only when that exact method signature is present in target bytecode. It adds overlay validation and keeps Paper's existing-contact exemption. Its predicate has unit coverage; that optional injector has not been exercised on an actual Youer server. Plain NeoForge omits this hook normally.

Upstream inspected: MohistMC/Youer branch 1.21.1, commit fff97b53747e2e11771453244b9000554610a103 (2026-10-16). Sources: https://github.com/MohistMC/Youer/tree/fff97b53747e2e11771453244b9000554610a103 and its Entity/ServerGamePacketListenerImpl patches and paper-patches/server/1039-Optimise-collision-checking-in-player-move-packet-ha.patch. Merely having a patch file in that repository does not establish that a given distributed Youer build applies it.

## Future release checks

Preserve the common collision path and actual packet regression. Keep world data, IDs and network compatibility documented. Record exact Youer and bundled NeoForge builds, plugins and reproduction when supplied. Test that server before marking it verified; explicitly identify unavailable checks. Keep Youer/Bukkit optional so the standalone NeoForge mod remains functional. Do not claim compatibility with all future Youer versions or arbitrary plugins.

## On-server diagnosis

After installing and restarting, an operator can stand beside a failing slope or guardrail and run `/create_roads collision`. The command is read-only and logs the patch version, server brand, detected Youer mod version, dimension, road/module totals, nearby overlay/world shape counts, position, noPhysics, flying and game mode. The detected Youer mod version may not include its exact build hash; also provide `/version` and latest.log. Run it at the affected road, not at distant empty ground.
