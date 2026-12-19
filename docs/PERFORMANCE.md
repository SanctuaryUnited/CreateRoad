# 3.0.0-dev1 — current findings

Prefab planning, route solving and voxel conversion are pure worker operations; world mutation remains server-thread bounded. Prefabs share256 cells/tick globally with64 per job and round-robin fairness. Already loaded chunks are retained only during active jobs. Geometry remains cached and chunk-section culled; client changes rebuild caches. Navigation snapshots capture bounded loaded tiles rather than scanning whole cities each tick.

Voxelization adds geometry and allocations, especially .25 detail and narrow paint masks; no measured FPS or large-network speedup is claimed. Current caps and unresolved costs are in HYBRID_3_STATUS.md. Keep .5 or1 detail for evaluation; compare smooth mode with identical worlds/settings. Native client/FPS benchmarks and end-to-end large-network conversion profiling remain outstanding. Older metrics below are historical.

---

# Anchor rewrite — 0.4.0-dev1

Road sections keep the existing asynchronous geometry pipeline and chunk-local render caches. Vertical sampling reuses each segment's cubic handles. Lane subanchors are derived guides, without per-lane ticking entities or duplicated asphalt. Cosmetic junction offsets reuse the physical junction boundary. The vegetation worker prepares geometry without reading the world; server-thread reads are bounded to 512 candidates per tick globally, and confirmed removal to 64 candidates per tick globally.

The following CPU measurements were recorded on this host with Java 21, three warmups and seven measured iterations per fixture. Historical fixture widths remain explicitly 3.0/0.5 so changing the new defaults does not silently change the workloads. These are standalone generation timings, not FPS, TPS, full conversion latency or a controlled improvement comparison. Raw results are in `docs/anchor-validation/mesh-benchmark.log`.

| Fixture | Median ms |
| --- | ---: |
| two_lane_junction | 102.686 |
| two_lane_road_mesh | 22.601 |
| two_lane_traffic_change | 59.486 |
| highway_junction | 522.966 |
| highway_road_mesh | 53.016 |
| highway_modules | 204.137 |
| highway_traffic_change | 290.417 |
| tunnel_junction | 223.862 |
| tunnel_road_mesh | 26.586 |
| tunnel_modules | 89.393 |
| tunnel_traffic_change | 139.512 |
| lettering_junction | 186.419 |
| lettering_road_mesh | 21.036 |
| lettering_traffic_change | 164.587 |

Large highway junctions remain the expensive stage. Background preparation prevents that CPU work from blocking the editor; publication, collision index updates and world changes still happen on the owning thread. No universal mesh-speed or shader-performance claim is made for this rewrite.

Historical results follow and apply only to their named checkpoints.

---

# Server collision checkpoint

This patch retains cached sector-based collision and existing mesh caches, moves common collision integration to world queries, and removes the duplicate Entity injection. It adds no per-road ticking or terrain placement. No new FPS, mesh-speed or player-count benchmark was run. Historical results below apply to their named checkpoints.

# Tunnel exit shell checkpoint

## Recorded shell CPU timings

Baseline is the separately compiled, unchanged Ramp-Decor-Fix checkpoint; candidate is this fix. Both execute the same current fixture class in separate sequential Java 21 JVMs on this host, with three warmups and seven measured executions per row. Logs record the actual loaded module-class location. Values include module geometry and its collision bounds, using prepared junction patches. No client/server was running during measurement. The generated geometry intentionally differs; checksums are not expected to match.

| Shell fixture | Baseline median ms (min–max) | Fixed median ms (min–max) | Median time change |
| --- | ---: | ---: | ---: |
| Two 140-block, four-lane arched tunnels at a crossing | 129.367 (126.591–136.493) | 43.336 (35.826–83.298) | -66.5% |
| 96-block four-lane tunnel with uncovered off-ramp | 116.164 (88.834–147.779) | 36.262 (32.288–59.162) | -68.8% |
| Curved, sloped, banked tunnel with uncovered on-ramp | 113.187 (96.123–133.163) | 60.031 (40.851–71.894) | -47.0% |

Negative change means less CPU time. These measure shell generation only, not full network conversion, total build latency, TPS, FPS or shader performance. Unmodified junction/asphalt timings in the raw logs vary between runs; those stages were not optimized here. The ramps require additional aperture/lining work, so their benefit differs from a fully tunneled crossing.

Reproduce candidate fixtures with `./gradlew meshBenchmark --args='--tunnel-only'` and `./gradlew meshBenchmark --args='--tunnel-exits'`. For a separately compiled baseline, add `-I tools/native-qa/benchmark-baseline.gradle -PbaselineClasses=/absolute/path/to/baseline/build/classes/java/main` before the task. Use unchanged baseline classes and run sequentially. Do not use these fixtures as a claim about the user's complete modpack.


Tunnel geometry remains on the existing background mesh workers. Loft spans are spatially indexed; junction applicability is cached per source strip. The old direct path is retained for tunnels without junctions. Portal/mesh collision is generated together; unchanged structural caches continue to survive paint/traffic changes. This fix does not claim an FPS improvement. Current CPU fixture measurements are recorded separately with the validation evidence; older tables below belong to their original checkpoints.

---

# Decoration / lighting performance

Fixtures are prepared by the existing background geometry workers. Normal and emissive section lists are cached independently from asphalt and carry chunk-local GPU origins, frustum/distance culling and the existing upload budget. Emissive buffers use full light without periodic relight uploads; non-emissive housings use actual world light. Painting or changing fixture settings does not regenerate asphalt geometry. Unchanged module meshes and light-node plans retain identity. Unchanged overpasses reuse the server's existing pier data instead of querying terrain again for a lighting-only edit.

Server light updates are limited to **32 candidate positions per dimension per tick**. They run on the server thread, never on geometry workers. Changes are reconciled after network epochs or relevant chunk loads, not through per-fixture tickers or block entities. Chunk lookups never intentionally force loads. Large attachment changes can take several ticks to illuminate fully. Up to eight independent lighting modules and 72 total attachments are accepted on one road.

No FPS improvement or universal shader-performance claim is made. See the new report for executed cache-reuse checks and test evidence.

---

# Phase 2 performance findings

Asphalt, road paint and decoration modules now have separate cache identities. Native client assertions verified that the **same asphalt GPU object** survives boundary recoloring, stencil editing, manual rail placement/gaps and multi-set width edits when road shape/material and junction boundary are unchanged. This is work avoidance, not an FPS claim. Decoration changes rebuild their module meshes/collision only. Paint previews are coalesced on workers and cache geometry between relevant edits; thumbnails cache their rasterized silhouettes.

In the Complementary native fixture, worker preparation took 0.64–3.17 ms for the three paint edits and 6.33 ms for a two-section decoration edit. The corresponding main-thread commits were 0.13–1.15 ms and 0.22 ms. These are a handful of fixture observations, not a large-world latency guarantee. Main-thread publication, collision/world queries and bounded uploads remain separate from CPU preparation.

The existing opt-in CPU benchmark was run after Phase 2. Each row uses three warmups and seven measurements. It constructs pure Java fixtures; it does not measure FPS, server TPS, shader cost, GPU upload latency or the user's modpack. Do not compare these numbers as a controlled speedup against a different host/session. The highway module no longer generates automatic rails, so that workload also changed intentionally.

| Fixture | Median ms | Min–max ms |
| --- | ---: | ---: |
| two_lane_junction | 127.767 | 117.229–153.39 |
| two_lane_road_mesh | 37.774 | 26.967–43.993 |
| two_lane_traffic_change | 77.232 | 68.098–94.369 |
| highway_junction | 511.454 | 495.536–595.225 |
| highway_road_mesh | 58.099 | 53.875–73.917 |
| highway_modules | 207.723 | 193.376–231.667 |
| highway_traffic_change | 315.856 | 305.186–330.809 |
| tunnel_junction | 250.234 | 229.248–265.286 |
| tunnel_road_mesh | 30.552 | 28.426–32.895 |
| tunnel_modules | 116.213 | 113.639–126.792 |
| tunnel_traffic_change | 142.13 | 136.122–158.269 |
| lettering_junction | 205.406 | 190.659–244.331 |
| lettering_road_mesh | 24.346 | 21.717–29.028 |
| lettering_traffic_change | 161.89 | 156.42–178.28 |

The Unicode bitmap resource adds about 1.4 MiB compressed. Road glyphs decode to compact row masks; expanded glyph-run geometry is cached with a 1,024-character bound. The gallery thumbnail cache is bounded to 128 entries. Road/paint/decor geometry still has per-road request limits, and very large intersection rebuilds remain more expensive than ordinary paint edits. Background work prevents a synchronous editor freeze but cannot make a large mesh instantaneous.

Historical Phase 1 investigation follows and retains its own measurement caveats.

---

# Mesh performance — dev2 Phase 1

The complete six-lane highway CPU mesh fixture measured **1409.0 ms → 794.6 ms**, or **43.6% less time** (about 1.77× as fast). This includes two road meshes, their shared junction and two overpass module meshes. It does not include GPU uploads, network delay or the complete server road-collision raster/publication job.

The connected highway road-mesh stage alone measured 500.4 → 50.9 ms. Its traffic-change junction/module refresh measured 827.8 → 307.7 ms.

## Method

Pristine dev1 source was compiled separately and placed first on the baseline classpath. Both versions ran the same `MeshBenchmark` fixture class and unchanged paint resources. Each measurement uses three warm-up executions and seven measured executions, reporting their median and range. Baseline and candidate JVMs ran sequentially with Java 21 and `-Xms256m -Xmx1g`, without a running client or server. The complete fixture uses a separate fresh JVM run. This is a development-container CPU comparison, not a prediction of FPS or the user's modpack latency.

Component fixtures use two connected crossing roads: two lanes/96 blocks, six lanes/160 blocks with overpasses, four lanes/140 blocks with arched tunnels, and two lanes/96 blocks with sixteen Japanese lettering stencils. Road-mesh timing uses already prepared junction patches. Module timing includes shell clipping and its collision bounds. Traffic-change timing includes junction refresh plus module-cache refresh, excluding subsequent road GPU uploads. Full timing includes fresh junction, pavement and module mesh builds together. Compare components separately; summing medians from distinct warmed runs is not the full-run median.

| CPU fixture | dev1 median ms | dev2 median ms | Change in time |
|---|---:|---:|---:|
| two_lane_junction | 124.490 | 136.432 | +9.6% |
| two_lane_road_mesh | 102.726 | 31.937 | -68.9% |
| two_lane_traffic_change | 92.525 | 63.536 | -31.3% |
| highway_junction | 539.804 | 535.806 | -0.7% |
| highway_road_mesh | 500.361 | 50.943 | -89.8% |
| highway_modules | 314.641 | 282.137 | -10.3% |
| highway_traffic_change | 827.757 | 307.724 | -62.8% |
| tunnel_junction | 241.572 | 229.014 | -5.2% |
| tunnel_road_mesh | 235.680 | 25.572 | -89.1% |
| tunnel_modules | 195.730 | 145.908 | -25.5% |
| tunnel_traffic_change | 377.118 | 151.173 | -59.9% |
| lettering_junction | 529.218 | 196.831 | -62.8% |
| lettering_road_mesh | 134.763 | 20.098 | -85.1% |
| lettering_traffic_change | 492.719 | 157.963 | -67.9% |
| highway_complete | 1408.971 | 794.563 | -43.6% |

Negative change means less time. Raw logs in `docs/performance/` include minima/maxima and checksums.

## Findings and remaining work

The largest gains come from reusing each arm's clipping mask, quickly accepting/rejecting fully inside/outside faces, indexing paint/deck intersections and avoiding repeated shell rebuilds on traffic changes. Contiguous glyph strips are unioned in color order. Physical junction foundations are retained when only paint/traffic changes. Bezier sampling and module bounds also avoid repeated work.

**Fresh junction generation is still expensive.** The six-lane junction median was essentially unchanged; the small two-lane junction median was about 10% higher, with overlapping measured ranges. This patch does not make every operation faster. Robust footprint unions, fillets, paint layouts, triangulation and allocations remain targets for a later optimization pass. Complex self-overlaps retain the robust fallback instead of assuming a simple ribbon perimeter.

The optimized checksum differs because paint strip union/triangulation and shared shell handling can change face counts. Geometry regressions instead check non-overlap, footprint/collision support, cached-versus-fresh equivalence, nearest-span height accuracy and real server/client behavior. The half-block collision approximation and per-frame upload budget remain unchanged.

Reproduce the candidate components with `./gradlew meshBenchmark`; reproduce the complete candidate with `./gradlew meshBenchmark --args='--complete-only'`. To compare dev1, compile its unmodified source and run this same fixture class against those classes. Never interpret only the road-mesh component as the entire build time.
