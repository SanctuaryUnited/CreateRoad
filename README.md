# Create: Roads 3.0.0

## Shared magnetic junctions

Place a Magnetic Road Anchor at the junction. For a wall fork, mount B on the
wall, put A on the inverted approach, and place the exit anchors on the floor,
ceiling, or wall as needed. With the Road Hammer, build A → B, then build
B → C, B → D, and any additional branches from the same B. Each link uses the
normal Hammer preview and confirmation.

Three or more links at a shared anchor form a junction automatically. The
shared deck follows the wall or ceiling frame, and each exit follows its
own track. The preview shows the junction when the approaching tracks meet
cleanly in a shared surface. Existing shared anchors generate their junctions
when loaded.

Use Z or X to queue a turn with Steering Assist and Junction Assist enabled.
Tap the same key again before entering the junction to cycle the available
exits.

---

# Create: Roads 3.0.0-dev4-merge5.1

Fixed overlapping surfaces where a magnetic spline meets an ordinary road
at the same height. The ordinary road's rendered surface and markings now
stop at the magnetic deck footprint. Copied materials and snow follow the
same boundary. Existing links update when the world loads.

---

# Create: Roads 3.0.0-dev4-merge5

Minecraft 1.21.1, NeoForge 21.1.248 and Java 21. Install the same merge5 JAR
on the client and server. The road save schema and vehicle IDs carry forward
from merge4.1.

## Assisted driving

Tap A or D to pick an adjacent lane when Steering Assist is enabled. Regular
roads respect lane direction. Magnetic tracks with more than one lane center
the vehicle in the selected lane. On both road types, a queued junction turn
uses a continuous curve into the exit. The normal brake assist and posted
stop lines still apply on asphalt. Use Z for left or X for right with
Steering Assist and Junction Assist enabled. If several magnetic exits share a
junction, tap the same turn key again before entering to cycle the choices.

## Magnetic construction and tools

- Aim the Road Hammer at a magnetic deck and right-click or press R to edit it.
  **Shape** sets width, lanes and endpoint angles. Use **Connections → Start
  junction link here** to connect the highlighted station to a road anchor or
  a station on another magnetic deck. Click the destination to preview and
  click it again to build. Shared physical anchors also form junctions.
- T, X, Y, merges and multi-arm junctions use the same attachment system. Join
  floor, banked, wall and ceiling sections with enough room to bend and roll.
  Overlapping decks only connect when you add a link. As with earlier builds,
  the endpoints of a single new magnetic span must be 2.5–96 blocks apart.
  Use several spans for tighter or more complex layouts.
- Open the Hammer's **Boost** tab, choose **Full width** or a lane, then pick
  the start and end on the deck and apply. Choose **Full segment** if you want
  the entire span. Gold marks the active area. Enter it under forward throttle
  to trigger the temporary boost. Existing links with the legacy save format
  keep their automatic boost bands until you assign a new mode.
- Aim the Wand, Axe, or Roller at the deck to highlight it and open its menu.
  The Wand copies and pastes styles. The Axe trims free ends or deletes a link.
  The Roller sets divider lines and deck tint. Deleting a parent link also removes
  dependent branch links.

See `docs/SERVER_COMPATIBILITY.md` for verification details. Older instructions
below describe the behavior of their named release.

---

# Create: Roads 3.0.0-dev4-merge4.1

The Ford Focus has a Blender-authored interior in the Street and Rally
configurations, with separate smooth and voxel models. The cabin includes the
instrument panel, radio display, console, front and rear seats, pedals, door
cards and cargo area. Exterior revisions include the spoiler, splitter and
diffuser. Rally adds front auxiliary lamps and red seat harnesses.

To regenerate the game assets, run `python3 tools/focus/generate_focus.py`
with NumPy and SciPy available, then run
`blender -b --python tools/focus/model_focus.py -- /absolute/output/directory`
with Blender 4.3. The Blender project opens on Street Smooth. Its Outliner
has four vehicle collections, including both versions of the Rally setup.

---

# Create: Roads 3.0.0-dev4-merge4

This build merges dev4 with the 0.8.8-m8 rebuild. Use the same build on the
client and server.

- The RXR Demon and Cyber Cycle are 60% of their prior size in smooth and voxel
  modes. Their collision bounds, axles, saddle attachment and dismount spacing
  use the smaller dimensions. Existing bikes use the new size when loaded.

- Select an asphalt spline with the Paint Roller. Open its pavement page and
  choose **Copy Material**. Pick a block from your main inventory, hotbar or
  offhand, then select **Apply** in the Paint Roller. Copying leaves the stack
  in your inventory. The copied top sprite uses one repeat per world block.
  **Reset material** restores the standard spline asphalt. Junctions with
  a common copied asphalt material use it across the shared deck.
- Snow blocks and layers next to the spline produce a visual edge or patch
  layer. Snow on both verges can cover the span between them. Rendering reads
  loaded blocks and adds no snow blocks or collision.
- Magnetic track uses the transported spline frame for its steel deck, bands,
  side strips, vehicle grip and player movement.
- All 14 rebuild vehicle entries are registered under their original item
  IDs and share the original vehicle entity ID. Use the Construction Tools
  tab to get a vehicle, place it on available ground, and right-click to
  board. Drive with W/A/S/D, use Space for the handbrake, and press R for
  the vehicle menu. C toggles cruise, L toggles headlights, and Z/X request
  junction turns when junction assist is active. The relevant road-tool
  bindings serve the vehicle while riding. Use `/roads vehicle_settings`
  for smooth/voxel vehicle style and camera settings.
- The standard spline adapter uses dev4's lane widths, one-way rules,
  junction attachments and generated stop-line layout. The original
  rebuild braking, drift and gearbox tuning are used.
- For this pass, on-foot player movement skips the vehicle's rectangular
  hull while retaining interaction and terrain collision. This uses the
  requested fallback pending an oriented body collision implementation.
## Build a magnetic link

1. Put two purple **Magnetic Road Anchors** from the Construction Tools tab
   on floor, wall, or ceiling faces. For a first test, place them 12–20 blocks
   apart on a level floor and point their arrows along the track.
2. In Creative, use the **Road Hammer** in **Anchor Mode**. Right-click A,
   right-click B to preview, and right-click B again to build. The Hammer's
   road width sets the link width. Backspace or crouch-right-click cancels.
3. Aim at a magnetic anchor and use **H** for heading, **Page Up / Page Down**
   for pitch, and **[ / ]** for roll. Controls move in 15-degree steps. Set
   the second anchor to 360 degrees relative to the first for a barrel roll.
   Reconfirm a link to apply new anchor angles to an existing span.
4. Use a standard Road Anchor at one end for an asphalt transition. Share a
   magnetic anchor between consecutive links and line up the incoming and
   outgoing track surfaces. Stack two magnetic anchors on the same wall face
   for a straight climb. A vertical loop uses multiple connected spans.
5. Drive onto the deck and look for **MAG GRIP**. Yellow bands boost a
   forward-accelerating vehicle. On foot, walk with the normal movement keys
   and jump to detach.

Magnetic links use a separate per-dimension save. Breaking either anchor deletes
its magnetic links. Existing roads and vehicles load using their existing IDs.

The standalone geometry checks cover one-block UV alignment, clipping at a
negative world offset, a barrel roll, vertical travel and a full vertical
loop, and a corkscrew. The standalone dynamics checks cover acceleration,
steering, and braking. See `docs/SERVER_COMPATIBILITY.md` for runtime status.
The original dev4 archive contains the full historical visual QA captures.

---

# Create: Roads 3.0.0-dev4 — clean asphalt and varied grain

Minecraft 1.21.1 / Java 21 / NeoForge 21.1.248. Continues the experimental hybrid checkpoint and all seven segmented arrow pieces.

## What you see

- Asphalt and asphalt-shoulder blocks now use clean 32px texture exports derived from the approved neutral asphalt image. Eight different speckle layouts and four rotations provide 32 equally weighted visual choices.
- Minecraft selects the block model from its world position. Different positions can have different grain; the choice is stable across saves/rebuilds and shared by clients using the same assets. It does not animate or change each time you look. Breaking/replacing at the same position repeats that position's choice. It is visual variety, not a random value written into each block.
- Saved road dye colors remain separate from the neutral grain. The new material is brighter and less blotchy than the old texture; no color values are reset.
- **Clean Asphalt** is enabled by default for spline rendering. Open the **Road Prefab Tool** settings and use **Asphalt: Clean / Classic** beside the LOD control. This is a client-wide rendering preference for asphalt-tagged spline geometry, available in both voxel and smooth modes. It saves in config/create_roads-hybrid.json as cleanAsphalt.
- The spline toggle changes only the texture atlas and keeps cached road meshes. White paint, concrete and dirt atlas slots remain unchanged. Static asphalt blocks always use the new varied clean textures; the spline toggle does not change block resources.

## Install / build

Back up your world, replace the old Roads JAR with Create-Roads-3.0.0-dev4.jar on client/server, and use matching builds. Protocol 22, existing spline schema 16 and hybrid SavedData v1 are unchanged. No migration, block replacement or terrain modification. Full 3.0 overhaul limitations still apply; see docs/HYBRID_3_STATUS.md.

```sh
./gradlew build
./gradlew runGameTestServer
```

Build output: build/libs/create_roads-3.0.0-dev4.jar. Generated PNG/model assets are committed. Optional regeneration: python3 tools/generate_clean_asphalt.py (Pillow). The approved original neutral image is included under tools/asset_sources for reproducibility, outside runtime resources.

See docs/CLEAN_ASPHALT_PATCH.md for verification and limitations. docs/README-3.0.0-dev3.md and earlier reports contain the retained arrow/hybrid workflows; their release-specific install references are historical.

## Traffic and freight

Use the Construction Tools tab to find the Vehicle Spawn, Vehicle Stop,
Vehicle Despawn, Trailer Loader, and Trailer Unloader blocks. Ordinary
spline lanes supply travel direction. Attach roads using normal junctions
and leave space at station approaches for longer vehicles.

1. Place a Vehicle Spawn Block in the center of a lane. It dispatches mixed
   ambient traffic when a player is nearby and there is space. Right-click
   it with a vehicle item to select a model. Right-click it with a trailer
   item to add or remove that trailer from a semi's dispatch setup.
2. Place Stop Blocks in the lanes where vehicles should pull up. Use a
   renamed name tag to name a stop. Crouch and right-click with an empty hand
   to cycle the dwell time. A redstone torch toggles redstone release mode.
3. Right-click the stops in visit order using the same writable Book and
   Quill, then use that book on the Spawn Block. If the book has a custom
   name, that name is used as the route label. Use paper on the Spawn Block
   to switch between one trip and a repeating route. Crouch and right-click
   the Spawn Block with an empty hand to pause or resume dispatch.
4. Put a Despawn Block on a reachable lane. Ambient traffic begins looking
   for an exit after 90 seconds. A vehicle on a one-trip schedule seeks an
   exit after the final stop. An occupied vehicle or a trailer with cargo
   waits at the exit. A repeating route needs a connection from its last
   stop back to its first.
5. Right-click a stopped traffic vehicle to ride. The AI retains control.
   Scheduled buses display the route and final stop outside and show the
   next stop or current boarding stop inside.

### Load and unload a trailer

Put a Trailer Loader or Trailer Unloader one block below the road on a
straight section where the trailer should stop. Leave enough lane beyond
the block for the tractor. Feed the loader from a Create belt through a
funnel that inserts into the loader, or use another NeoForge item handler.
Extract from the unloader into storage. Crouch and right-click the loader
with an empty hand to cycle its target quantity.

A parked, hitched trailer transfers cargo while centered over the loader
or unloader. Add the freight blocks to a schedule with the same book
workflow as Stop Blocks. The scheduled truck pulls forward until its
trailer is centered over the bay. It waits for the configured load
quantity or an empty trailer before moving on.

A logging trailer holds one exact wood item type at a time. Item tags
allow logs, stripped logs, and planks from compatible packs. The visible
load uses the installed block models and textures. A box trailer carries
mixed cargo in an enclosed inventory.

### Dispatch menus and Vehicle Schedules

1. Place a Vehicle Spawn, Bus Spawner, or Truck Spawner in the lane center.
   Right-click it to configure the models, spawn interval, loaded active
   vehicle limit, and speed cap. Truck choices include the trailer pairing.
2. Take a Vehicle Schedule from Construction Tools. Right-click it in the air
   to edit it, or place it into the dedicated Schedule slot and use the
   Schedule tab. Add a named stop from the selector or right-click a Stop
   Block, Loader, or Unloader while holding the schedule. Rename the item
   in an anvil to give buses a route label.
3. Use Drive To, Max Speed, and Return Home steps. The stop settings apply
   when using Stop Default. A Drive To step can use a timer, a condition,
   or Both/Either. Set Home in the spawner menu for any schedule that uses
   Return Home. A one-shot trip ending at Home parks there. A repeating
   trip needs a drivable path back to its first stop.
4. Insert the schedule item into the spawner. Removing the item affects
   future departures. Trips already on the road retain their instructions.
   Previously assigned Book and Quill routes remain available.

AI approach control is automatic at connected spline intersections. One
incoming approach is admitted at a time. Long rigs retain their reservation
until they have cleared. Traffic tries to move into the correct lane upstream.
Paint-enabled ambient vehicles use independently randomized colors by default.

Stuck cleanup waits 60 seconds of attempted movement without progress, with
a reroute attempt halfway through. Intentional waits do not count. Occupied
or loaded vehicles remain in the world. Server startup property
`-Dcreate_roads.trafficStuckSeconds=60` sets the timeout in seconds (15–600).

## Contributing and license

Create: Roads is open source under the [MIT License](LICENSE). See
[CONTRIBUTING.md](CONTRIBUTING.md) for building, the pull-request workflow and
releases, and [SECURITY.md](SECURITY.md) to report vulnerabilities privately.
The bundled Noto Sans JP font is under the SIL Open Font License; see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
