# Create: Roads 2.2.0-dev2 — implementation and verification

Minecraft **1.21.1**, Java **21**, compile target NeoForge **21.1.248**. Continued from the saved 2.2.0-dev1 source; the original release is retained.

Development JAR: `Create-Roads-2.2.0-dev2.jar` — **7,830,691 bytes**.

SHA-256: `9a530534de9adcc7d0490ee67c8f512f0ee48af35b7e2b1780bb0f372c3ac83c`.

## Implemented

- Continue equal painted lane colors through actual connected intersection/merge regions. The shared area is partitioned into exact colors, with neighboring colors kept sharp and internal edge strips clipped. No extra asphalt layer or RGB blending. Unconnected overlaps and stacked decks do not become connected. Existing lane paint data and customization stay.
- Multiple parallel parking aisles with automatic/manual count and typed depth, stall width, aisle width, stall depth and row spacing. Linear minimums are one block. No fixed frontage/depth editor cap beyond Minecraft world bounds. Aisle width currently supports 1–12 blocks; ordinary road defaults remain 3.5-block lanes and 1.0-block shoulders.
- A/B frontage, side flipping, stable automatic parent/child ports and cyan aisle travel guides. Hammer Connections provides Two Way, Entrance Only and Exit Only for parking connectors; traffic direction is persisted in ordinary road data. Proposed entrance previews show cut portions of parking stripes in red.
- Parking pavement/markings/collision in cells no larger than 16×16 blocks. Long aisles use connected sections no longer than 96 blocks, with shared seam anchor identities and real graph junctions.
- Server-owned background generation in passes of at most eight road/cell units. Closing the editor or changing tools does not cancel accepted parking work. Status and explicit cancellation controls are available. Cancellation retains completed pieces; a completed/canceled job has a single Hammer undo using only its own committed deltas.
- Preserve paint on retained aisle identities and external entrance attachments at internal section seams. Moving/removing a connected aisle or changing its width requires disconnection. Whole-lot deletion highlights and removes associated aisle/pavement pieces. Generated IDs are checked against unrelated road/module/junction data.
- Persisted authoritative frontage identity ledger allows previously loaded distant endpoints without loading the whole lot. Generated parking sections do not consume the ordinary-road development limit.
- Read older saves and legacy five-parameter parking modules. Write schema **14**, network protocol **17**. Matching client/server builds are required.

## Final verification

| Check | Result |
| --- | --- |
| Java compilation, Gradle build/check | Passed against exact NeoForge 21.1.248 artifacts |
| Full unit suite | **340 passed**, zero failures/errors/skips; 13 new cases beyond dev1 |
| Dedicated NeoForge 21.1.248 | **All 61 required GameTests passed** |
| Exact Youer official build 920, 1.21.1-e3158632, bundled NeoForge 21.1.252 | **All 61 required GameTests passed** in a fresh disposable flat QA world; zero additional plugins |
| Final JAR, normal Youer startup without QA agent | Reached Done, logged overlay world collision enabled, saved and shut down normally; exit 0 |
| Archive | Required resources/nested JTS and CRC checks passed; all **240** packaged project class files matched compiled output; native ClientQA drivers excluded |
| Original source | Preserved; recovered ZIP SHA-256 `cb7fce8d2f0af815524df7665168c0a1fdd02ab9fdd95f233f005117f2cfb489` |

The final Youer and packaged copies are byte-identical to the JAR above. Youer archive SHA-256 was `3a5d26646cd2ebbbd9f5d257603640f383720e811907c36c3d809cadf7106873`, from the same official artifact used in the previous compatibility record. No Youer/Minecraft binaries or compiled QA agent are redistributed.

New unit cases cover connected paint cores, Y merges, far-world coordinates, non-overlapping deck partitions, exact neighbor colors, one-block dimensions, large constant-size layout descriptions, multi-aisle/seam topology, bounded pavement/collision cells on either side, paint preservation, partial undo, unrelated-change isolation, full-lot deletion, entrance/exit direction, external branches at aisle seams and foreign-ID conflicts.

New server cases execute the actual queue: build after switching tools, partial cancellation/undo, expanded-lot and frontage-ledger NBT round trips, lane paint followed by layout edit, undo of that edit, and whole-lot deletion. Existing server regressions include road/decoration collision, registered-player movement packet checks, branches, vegetation, authorization and stale edits. The collision fixture checks parking spaces outside the ordinary road aisle and removal of their collision.

**IV was not installed in these final recovered-runtime checks.** Optional-absence paths ran, and the existing IV bridge remains; these results do not certify real IV vehicle parking/driving. Earlier dev1 reports describing IV/native client tests are historical.

## Investigation notes and limits of evidence

A reused Youer QA world produced a parking standing-test failure before an executor interruption. Inspection found stored vanilla `minecraft:barrier` blocks in that fixture's landing column. The complete final suite passed in a fresh QA world. This is evidence that reused test scenes can obstruct this fixture; no production collision fix is claimed from that rerun, and arbitrary existing-world/pack behavior is not certified. The interrupted log and inspection utility are retained with the source evidence.

During implementation, server tests exposed incorrect undo routing after switching tools and whole-snapshot history including unrelated edits. Parking now has an explicit Hammer history and a committed-delta journal. Review also found that regenerating a column seam could discard an attached entrance; existing junction objects are now preserved and regression-tested. Ordinary parking/road identity collisions are rejected before the affected batch commits.

The working executor reset during development. The patch was recovered, checkpointed and rebuilt; the final 340-unit/61-stock/61-Youer results above are from the recovered final code. An earlier archive integrity failure was followed by a rebuild and full final archive/class-byte verification. No unverified intermediate JAR is being delivered.

No Minecraft client was launched for this patch. Native widget interaction, visual ghost/highlight quality, the exact reported colored-highway scene, Complementary Reimagined/shaders, real client join/dimension transitions, physical Japanese IME, IV vehicles and the complete user mod/plugin pack remain **unverified**. Compilation and automated logic/server tests are not a gameplay certification.

## Performance findings

Generation descriptors are constant-size and enumerate only requested units; the large-layout test creates first/last pieces of a 1,000,000-by-100,000-block plan without allocating the full network. This does **not** prove that such a lot can be built quickly or fit available memory.

Geometry/collision generation runs on workers; world validation and installation stay on the server thread. Parking cells are cached separately from aisle asphalt. Parking modules skip irrelevant neighbor-style scans, and tool rendering caches parking-road membership by client data generation. Unpainted junctions bypass the added color-region work.

Built area still increases world data, collision/cache and GPU memory. Map copies, cache scans, final installation and sync diffing still scale with network size. There is no measured FPS gain or large-server throughput claim, and this update cannot promise all freezes are eliminated. Stock GameTestServer uses a different tick schedule from a normal Youer server, so their suite durations are not a speed comparison.

## Workflow, installation and migration

Back up the world and stop the server. Replace the prior Roads JAR, leaving exactly one version, and install this same development JAR on every client. Minecraft 1.21.1 / Java 21 / NeoForge 21.1.248 is the build target; the exact tested Youer runtime bundles 21.1.252. Create and IV remain optional.

Place two Parking Lot Anchors at equal elevation, at least one block apart. With the Hammer click A then B, enter dimensions/aisle count (0 = Auto), review and Apply. The confirmation offers eligible grass/flower clearing or building without clearing. Work then continues in the background. Use the job controls for status/cancel, and Hammer Undo for a completed/canceled operation. Connect ordinary roads to the aisle's parent/child ports and choose access direction in Connections.

Existing schema-13 roads/lots/paint remain readable. Legacy lots convert when their layout is applied. Load each old frontage anchor once before using a distant endpoint so the new identity ledger can record it. No manual NBT editing is required. Downgrading expanded lots is unsupported; restore the backup to return to dev1.

Build with Java 21:

```sh
./gradlew build --max-workers=1 -Dorg.gradle.parallel=false
./gradlew runGameTestServer --max-workers=1 -Dorg.gradle.parallel=false
```

Windows: `gradlew.bat`. Output: `build/libs/create_roads-2.2.0-dev2.jar`. This environment reused exact cached Minecraft/NeoForge artifacts and skipped artifact/asset download tasks; normal builds use the included wrapper and official dependency configuration. Evidence is under `docs/parking-expansion-validation` in the source ZIP.

## Remaining work

- Rectangular level-frontage lots and perpendicular stalls only. Angled/free-form lots, cross-aisle generators, street parking, decorations and vehicle spawning/AI are outside this update.
- Large previews show the whole footprint and representative aisles/cells, not every stall. One-block or densely packed layouts can have zero usable spaces. Stall depth is clipped to the available row band.
- Grass/flower confirmation supports loaded small layouts up to 8,192 square blocks and 256 layout units. Larger lots can still be built without clearing. Terrain, crops, trees and buildings remain.
- Cancellation/failure can leave a partial lot. Undo it or reopen the frontage and Apply. Active jobs are not resumed automatically after a server restart; history is session-based.
- Unsupported Wand frontage transforms/import remain blocked. Existing short steep-ramp seams and conservative half-block collision remain.

For client playtesting, check a same-color merge with shaders off/on, build a three-aisle lot, connect an entrance at an intermediate port/section seam, change stall width, close the editor during generation, cancel/undo a larger build, and save/reopen the world. Report any gap or failure with the internal version, server version and log.
