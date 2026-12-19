# Create: Roads 2.3.0-dev1 — Phase 3 results

Validation completed 2026-10-20 UTC (October 19 Pacific). This is a development build extending the supplied 2.2.0-dev2 source, with the original source ZIP preserved.

## Delivered features

- Current Paint Roller now opens a roadside gallery with icons and independent left/right controls. Paint, lane lines, stickers, crosswalks and parking remain available.
- Independently editable solid barriers, steel-post rails and wooden-post guardrails. Section controls cover start, end, total length, movement, split, gaps, deletion and reset. Apply is the only server commit.
- Snapped A/B ghost placement and shortest connected-road routes, up to 16 road sections, with physical side reversal and atomic validation/undo. Projected intersections without topology do not create routes.
- Single-arm, double-arm and curved-arm streetlights, height starting at 1 block. Actual world bounds replace the previous 3–12 range. Legacy styles remain. Fixtures have body collision, emissive meshes and reference-counted vanilla illumination.
- Wide overpass decks: 2 extra blocks per edge by default for new modules, configurable width/thickness, and light bases within the structural deck. Saved decks retain their original width.
- Support spacing, width, manual length and automatic solid-bottom foundations through water. Piers are synchronized/server-owned; blocks and water are not replaced. Obstructed or unloaded columns are omitted.
- Incremental terrain planning: eight candidate columns per server tick, with representative support previews limited to eight candidates. Geometry work uses existing workers and client-only classes stay client-side.
- Matching-style junction boundaries, ramp openings and deck envelopes; no automatically generated decorative rails. Bridge shoulder tops exclude existing road asphalt; dependent decoration meshes react to deck-width edits.
- Save schema 15 / network protocol 18, stable identities, old-world reads, current Roller history, queue lifetime independent of editor visibility/tool switching.
- Fixed a near-collinear vertical-cap predicate failure detected by Youer's existing parking branch regression. The vertical clipping path uses robust overlay instead of fragile prepared line predicates.

## Verification

| Check | Actual result |
|---|---|
| Java 21 / pinned NeoForge 21.1.248 compile | Passed |
| Complete JUnit suite | **352 tests, 0 failures, 0 errors, 0 skips** |
| Stock NeoForge 21.1.248 server GameTests | **All 65 required tests passed**, clean shutdown |
| Exact Youer 1.21.1-e3158632, 2026-09-28T08:27:33Z, NeoForge 21.1.252 | **All 65 required tests passed** in a fresh disposable QA world, clean save/shutdown |
| Same final JAR on Youer without QA agent | Reopened saved QA world, reached Done, overlay collision enabled, normal save/shutdown, exit 0 |
| JAR integrity | CRC passed; all **254** distributed project classes byte-matched current compiled output; current version and required nested JTS/assets present; native QA classes excluded |
| Original source | Preserved; input ZIP SHA-256 e20d5869784630e85569b02ae89f02506c6ee5ab96daca524132c1a13eaa239a |

The exact official Youer artifact has SHA-256 `3a5d26646cd2ebbbd9f5d257603640f383720e811907c36c3d809cadf7106873` (MohistMC/Youer Actions artifact 10959565523). QA used the default disposable server configuration, localhost only, no plugins and **no IV runtime**. The existing QA-only agent enables production-disabled GameTests and echoes their summary; it does not change road collision or movement. A separate agent-free run passed. Youer/Minecraft binaries, compiled agents and QA worlds are not redistributed.

New unit coverage includes three light styles at heights 1, 32 and 200; world-bound rejection; submerged/tall support serialization; narrow/wide deck lamp bases; deck wings without an added asphalt surface; separate wood/steel colors; split/gap/span validation; topology routes and reversed physical sides; asphalt-cache retention; dependent fixture invalidation; widened junction finite geometry; and repeated near-collinear parking branches with varied identity ordering.

Four new server tests check underwater foundations without replacing water and with collision/NBT; Roller submission followed by switching to an empty hand, lamp collision/light output and one-operation undo; server rejection of out-of-height fixtures and untrusted client piers; and a sloped branch plus separate stacked road with atomic two-road decoration commit, persistence and undo. Existing tests retain real registered-player movement-packet validation, roads/guardrails/tunnels, stale edits, ownership, parking, clearing confirmation, background conversion, cancellation and old paint/anchor functionality.

### Investigation record

The first stock underwater fixture placed its floor below the flat world's minimum height. The fixture was raised; production foundation detection was not weakened. The final suite passes.

The initial Youer candidate rejected a legacy parking branch with a JTS side-location conflict in prepared line containment. Its diagnostic log is retained. Robust vertical clipping and new stress coverage were added; the final complete Youer suite passes, including that workflow. An early monitor only watched stdout, while Youer routed later messages into its own log. The final monitor watches the actual server logs and detected both completion and clean shutdown.

One intermediate archive was truncated and failed the existing archive verifier. It was rebuilt. Final CRC, class-byte parity, version/resources and tested-server JAR SHA matching all passed; the failed intermediate is not delivered.

The executor's NeoForm process-command lookup was unavailable. The build used already-present exact NeoForge 21.1.248 generated artifacts with artifact creation excluded, plus the project's existing asset properties for headless tests. No project dependencies or Gradle build configuration were replaced to bypass this. The user-facing build instructions remain the standard Java 21 Gradle commands with normal dependency access.

Offline QA logged an unreachable Minecraft public-key service and Youer's optional Create-mixin target warnings while Create was absent. These did not prevent normal startup, the required test suites or clean shutdown. They are retained in the logs; this is not certification of an authenticated remote client connection.

## Performance findings

The existing road cache retains the same junction patch objects when only a decoration section changes. A regression checks that the asphalt road ID is not included in affected geometry for that edit. A bridge-envelope change invalidates its dependent lights without regenerating an unrelated road's fixtures. These are cache/logic checks, not FPS measurements.

Foundation work is explicitly limited to eight candidate columns per dimension queue tick, instead of measuring a full bridge in one tick. Terrain and shape reads remain on the main thread; pure mesh/section/collision preparation remains on geometry workers; the network publishes the completed edit atomically. Closing the editor or changing the held tool does not cancel an accepted Roller edit, which is checked by an actual queue test.

Previews use the existing coalescing worker. New support previews measure at most eight candidate columns; large bridge previews therefore do not show every support. Validation, collision-index installation, network map copies and synchronization still have main-thread costs; tall/dense structures consume memory. No large-network benchmark or client-frame timing was performed, so no throughput/FPS improvement percentage is claimed. No ticking block entity is created per decoration, support or parking space. Vanilla light-node writes retain their existing bounded queue.

## Remaining limitations and unverified behavior

- **No Minecraft client was launched for this patch.** Native gallery usability, actual ghost/highlight appearance, precise user interchange scenes and normal real-client join/dimension-change behavior remain unverified. No in-game preview or shader screenshot is claimed.
- Complementary Reimagined and other shader packs were not tested.
- **IV was not installed.** Existing optional IV collision integration remains and optional-absence paths were exercised, but real IV vehicles/new pole or pier impact behavior is not certified. The user's complete mod/plugin pack was not tested.
- Tunnels retain their existing implementation; the tunnel visual overhaul remains a later update. The inherited short steep-ramp shoulder/height seam is not claimed resolved. Complex acute or uneven junctions need in-game inspection.
- Supports are measured only in loaded chunks, with clear footprints. Missing or obstructed columns are omitted, not force-loaded or excavated. Load the area and re-Apply to measure it later. There is no automatic per-tick terrain rescan.
- One overpass and one tunnel span per road; multiple disjoint structural spans require separate anchor-to-anchor roads. A maximum of 256 piers per module and existing attachment/lighting counts remain resource safeguards. There is no artificial streetlight/support height ceiling below actual world bounds.
- A/B routes choose the shortest topological path. They do not offer manual turn-by-turn routing or arbitrary module topology. After staging a route, individual road sections remain independent.
- Collision is cached/conservative, so diagonal/curved rail hitboxes can be slightly wider than visible surfaces. Foundations are rectangular piers, without adjustable cross-braces or specialized pile caps.
- Very tall lights obey vanilla block-light range; emission at the head does not illuminate arbitrarily distant ground.
- This release adds no automatic vehicles, IV traffic AI, new parking shapes, race course/timing integration or new tunnel styles.

## Recommended in-game acceptance

1. In a backed-up test world, add a wide overpass across water. Check deck wings, bottoms of supports, water preservation and walking collision.
2. Add single-arm, double-arm and curved-arm lights, left/right/both. Try heights 1, 8 and 20; verify bases sit on the deck and nighttime light behaves as expected.
3. Place wooden-post rails and barriers on curved/sloped sections. Split and gap a section; confirm remaining collision and deletion/undo.
4. Decorate a highway-to-ramp route through A/B placement. Compare matching/different styles at the junction; check the driving opening and the separate road above it.
5. Apply, close the screen and switch tools while generation runs. Check completion, one-operation undo, save/restart and an actual remote client/dimension change.

See PHASE3_GUIDE.md for installation, migration, controls and build commands.
