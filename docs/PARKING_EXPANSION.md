# Create: Roads 2.2.0-dev2

Minecraft 1.21.1, Java 21, NeoForge build target **21.1.248**. This continues 2.2.0-dev1; it is not a rewrite. Install the same build on client and server.

## Included changes

- Matching lane paint continues through actual connected junction/merge areas instead of leaving the entire shared core neutral. Color regions form a partition: no RGB blending or duplicate asphalt layer. Other authored lane colors remain separate. Unconnected overlapping roads and different-height decks do not acquire graph connectivity. Internal edge strips are clipped from the new connecting color region; exterior markings remain.
- Parking supports multiple parallel aisles with automatic or explicit aisle count. Type lot depth, stall width, aisle width, stall depth and row spacing. All linear controls start at **1 block**. The default road lane width remains **3.5**, normal shoulders **1.0**, and the default parking aisle **7.0** wide. Aisle width currently spans 1–12 blocks; larger frontage/depth have no fixed editor cap beyond Minecraft world bounds.
- Draw A → B to define the frontage. Choose which side is the back. Automatic aisle ports use the existing parent/child Hammer workflow; nearby aisles show cyan lane guides and travel arrows with the Hammer held. Pointed ports keep the normal green Hammer highlight.
- For a draft entrance/exit connected to a parking aisle, Hammer → Connections offers **Two Way / Entrance Only / Exit Only**. Direction resolves relative to the parking end and is saved as ordinary road traffic direction. The preview marks portions of existing stall stripes that the proposed junction will remove in red. This is traffic metadata and geometry, not vehicle AI.
- Parking asphalt/stripes are cached in cells no larger than 16×16 blocks. Long aisles use connected ordinary road sections no longer than 96 blocks, sharing exact seam anchor identities. No per-space block entity or tick loop.
- Build jobs generate at most eight road/cell units per worker pass, then commit prepared data on the server thread. Accepted parking work survives closing the editor and changing the held item. Progress/status and explicit cancellation are available in the parking Background Job tab and Hammer Connections.
- Cancel keeps completed pieces. A completed or canceled build/edit has **one Hammer undo**, consisting only of its own committed deltas; unrelated changes stay. Leaving the dimension/disconnecting cancels active work. Undo history is session-based, while completed geometry persists.
- A server-owned frontage ledger supports validation of previously loaded distant frontage anchors without loading all intervening chunks. After upgrading an old world, load each old frontage anchor once before using a distant endpoint.
- Resizing preserves paint on retained aisle identities and existing entrance attachments at internal aisle-section seams. Generated identities are checked against unrelated road, module and junction data. Moving/removing an externally connected aisle or changing its width requires disconnecting that entrance. Selecting an aisle for deletion removes the entire associated lot; the confirmation highlights its sections.
- Generated parking sections do not consume the ordinary-road development count allowance. Ordinary road/import limits remain.

## Workflow

1. In Creative mode, place two Parking Lot Anchors at equal height, at least one block apart.
2. Hold the Road Hammer and click A then B. A → B is the front edge.
3. Enter dimensions and aisle count (0 = Auto). Review the full footprint and representative stalls/aisles. Apply opens vegetation confirmation.
4. Use Clear & Build for eligible loaded small areas, or Build Without Clearing. Neither option excavates terrain.
5. The job continues in the background. Use its status/cancel controls if needed. Hold the Hammer for aisle ports and arrows; connect a road to a parent/child port, choose access mode, review the affected stripes and Apply.
6. Click a frontage anchor to edit the lot. Hammer Undo reverses a completed/canceled lot operation; deleting a selected aisle deletes its lot.

## Installation and migration

Back up the world, stop the server, replace the old Roads JAR with `Create-Roads-2.2.0-dev2.jar`, and install that same JAR on clients. Leave only one Roads version installed. Create and Immersive Vehicles remain optional.

Writes save schema **14**, reads older supported schemas including dev1 schema 13. Network protocol **17** requires matching installations. Existing roads, lane paint, artwork and legacy five-parameter parking modules remain readable. Old lots convert to the expanded format when their layout is applied. No manual NBT migration is needed. Downgrading expanded lots is unsupported: restore the backup when returning to dev1.

## Building

Use Java 21 and the included Gradle wrapper:

```sh
./gradlew build --max-workers=1 -Dorg.gradle.parallel=false
./gradlew runGameTestServer --max-workers=1 -Dorg.gradle.parallel=false
```

Windows: use `gradlew.bat`. Output is `build/libs/create_roads-2.2.0-dev2.jar`. `verifyModArchive` is part of `check`: it checks required assets, nested JTS, archive CRCs, and absence of retired/native-QA classes.

## Limits

- Rectangular, flat-frontage lots with parallel aisles and perpendicular stalls. Angled spaces, free-form outlines, cross-aisle generators, street parking, decorations, occupancy, spawning and autonomous driving are not included.
- A one-block footprint is allowed even when it cannot fit any usable parking spaces. Dense rows can similarly leave no stall depth. The UI reports an upper space count before entrance trimming.
- Large-plan previews show the entire outer footprint, up to 16 rows × 4 road columns and 128 representative pavement cells, not every stall in an enormous plan.
- Optional grass/flower confirmation is limited to loaded footprints up to 8,192 square blocks and 256 layout units. Larger lots can still be built without clearing. Terrain, trees, crops and buildings remain.
- Cancellation/failure can leave a partial lot. Use Hammer Undo, or reopen its frontage and Apply to regenerate the layout. Jobs are not automatically resumed after server restart.
- No unlimited-size performance guarantee: world data, caches, synchronization and GPU memory still grow with built area. Generation is batched; world-map installation/diffing still scales with the network.
- Existing steep short-ramp seams and conservative half-block collision remain. Exact user shader scenes, physical vehicle behavior and UI usability need client playtesting; see the accompanying test report for what actually ran.
