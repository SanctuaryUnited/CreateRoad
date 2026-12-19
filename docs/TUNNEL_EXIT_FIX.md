# Tunnel exit shell fix — Create: Roads 0.3.0-dev2

Minecraft 1.21.1 · NeoForge 21.1.248 · Java 21 · 2026-10-16

## Result and cause

The previous junction generator clipped away each tunnel's selected profile, then constructed full-height vertical walls around the pavement union and a broad, flat roof across it. This made an arched/circular tunnel become a box near a merge. Even an uncovered ramp could inherit parts of that chamber.

This checkpoint removes that tunnel chamber generator. Existing spline shells now continue through junctions with their selected Box, Arched or Circular profiles. Connected tunnel bores trim each other's internal skins, leaving a shared opening and the exterior envelope. A connected road without a tunnel cuts an exit aperture through the existing tunnel rather than acquiring walls and a roof. Portal lining closes the exposed shell thickness around the aperture. Box remains an intentionally rectangular style on the actual tunnel spline.

## Implemented

- Profile-preserving tunnel exits for on-ramps, off-ramps and regular exits.
- Openings cut through both inner and outer skins; collision rebuilt from the remaining actual faces, including the portal lining.
- Direct joining of connected tunnel shells, including different profiles and heights, without forcing the whole junction to the largest height under one flat slab.
- Exact module span endpoints; no tunnel extension along a road that has no tunnel attachment.
- Curved, sloped and banked construction inputs retained.
- Topology and elevation filtering: unconnected stacked roads cannot cut the tunnel underneath.
- Stable ownership of coincident surfaces between connected tunnel modules.
- Existing explicit Open junction roofs preserved; they remove the vaulted roof within the existing junction footprint rather than constructing a chamber.
- Existing decoration-preservation hotfix retained, including manual rail styles/posts, sides, ranges and unaffected exterior streetlights.

## Implementation and performance

`ModuleMeshBuilder` delegates tunnel overlap trimming to `TunnelJunctionClipper`. It builds spatially indexed convex loft spans at the existing maximum 0.65-block longitudinal interval, with the selected 16-step curved profile. Half-space polygon clipping removes internal faces in 3D; portal lining is the aperture surface intersected with the actual tunnel shell thickness. All geometry is pure worker-side work. Only connected local junction arms participate. Intersection lookup is cached per source strip; unchanged faces retain their original quads. Tunnels without a junction take the original direct mesh path. Asphalt meshes, rendering stages and world light reconciliation are unchanged.

The existing module cache continues to reuse structural geometry on paint/traffic-only changes and invalidates when neighboring tunnel geometry changes. There is no per-road ticker and no client/server world access from the clipper. Collision and mesh publication retain the existing atomic geometry snapshot mechanism.

See `docs/tunnel-exit-validation/` for raw tests and native logs; benchmark results, if included, are CPU fixtures rather than FPS claims.

## Recorded shell CPU timings

Baseline is the separately compiled, unchanged Ramp-Decor-Fix checkpoint; candidate is this fix. Both execute the same current fixture class in separate sequential Java 21 JVMs on this host, with three warmups and seven measured executions per row. Logs record the actual loaded module-class location. Values include module geometry and its collision bounds, using prepared junction patches. No client/server was running during measurement. The generated geometry intentionally differs; checksums are not expected to match.

| Shell fixture | Baseline median ms (min–max) | Fixed median ms (min–max) | Median time change |
| --- | ---: | ---: | ---: |
| Two 140-block, four-lane arched tunnels at a crossing | 129.367 (126.591–136.493) | 43.336 (35.826–83.298) | -66.5% |
| 96-block four-lane tunnel with uncovered off-ramp | 116.164 (88.834–147.779) | 36.262 (32.288–59.162) | -68.8% |
| Curved, sloped, banked tunnel with uncovered on-ramp | 113.187 (96.123–133.163) | 60.031 (40.851–71.894) | -47.0% |

Negative change means less CPU time. These measure shell generation only, not full network conversion, total build latency, TPS, FPS or shader performance. Unmodified junction/asphalt timings in the raw logs vary between runs; those stages were not optimized here. The ramps require additional aperture/lining work, so their benefit differs from a fully tunneled crossing.

Reproduce candidate fixtures with `./gradlew meshBenchmark --args='--tunnel-only'` and `./gradlew meshBenchmark --args='--tunnel-exits'`. For a separately compiled baseline, add `-I tools/native-qa/benchmark-baseline.gradle -PbaselineClasses=/absolute/path/to/baseline/build/classes/java/main` before the task. Use unchanged baseline classes and run sequentially. Do not use these fixtures as a claim about the user's complete modpack.

## Verification

- `./gradlew clean build`: 159 unit tests, zero failures/errors/skips.
- `./gradlew runGameTestServer`: 39 required dedicated-server GameTests pass. Four new tests move an actual server player through an off-ramp, on-ramp, regular exit, and a connection between Arched/Circular tunnels; intact wall and ceiling collision remain solid.
- Native Minecraft client: actual create, off/on/regular-exit reconfiguration, deletion and synchronized module meshes. Preset IDs/parameters, rail supports and exterior lights remain intact. Ramp deletion restores the original tunnel mesh in the final vanilla fixture.
- Native Minecraft client with Iris 1.8.12, Sodium 0.6.13 and Complementary Reimagined r5.9.3: same ramp workflow passes; fixture confirms an active `IrisRenderingPipeline`. Actual captures are included in `docs/tunnel-exit-preview/`.
- Seven new regression tests cover profile envelopes, real aperture collision, connected vaulted crossings, partial spans, curved/banked/sloped inputs, unconnected decks, persistence and neighboring-shell cache invalidation. The existing Open junction regression remains green.
- Packaged JAR checked for correct loader metadata and bundled JTS; native QA drivers and host-specific build agents excluded.

These checks cover the recorded fixtures. They do not certify every shader setting, server modpack, vehicle or arbitrarily tight/self-intersecting tunnel arrangement. The supplied report/preview uses actual game captures, not concept art. Native rendering used a software Mesa GPU at 1280×800 with render distance 8; it is functional validation, not a hardware performance test.

## Installation and existing worlds

1. Close Minecraft/server and keep a backup of the development world.
2. Replace the old Create: Roads JAR in `mods/` with `Create-Roads-0.3.0-dev2-Tunnel-Exit-Fix-neoforge-21.1.248.jar`. Keep exactly one Create: Roads JAR on both clients and server.
3. Reopen the world. Module meshes and collision regenerate from existing roads. No repainting, spline conversion, or deleting/rebuilding tunnels is required.

Save schema remains **8**, networking protocol remains **11**, and the internal mod version remains **0.3.0-dev2**. No road, module ID, attachment setting, graph record, terrain block, or world migration is rewritten by this geometry fix. This remains standalone; Create, Traffic Simulator, Immersive Vehicles, Iris and Sodium are not required or redistributed.

Build with Java 21 using the existing Gradle wrapper: `./gradlew build`. Run automated server checks with `./gradlew runGameTestServer`. Launch development Minecraft using `./gradlew runClient`. The source includes the opt-in native fixture in `tools/native-qa/tunnel-exit.gradle`; it creates a new disposable flat test world and is never packaged into the mod.

## Remaining limitations

- Shells and cut borders are faceted at the existing curve resolution. This is a geometric union, not an architectural fillet/rib or customizable exit facade.
- Collision retains conservative face bounding boxes; curved surfaces have a small stepped approximation. The new server movement tests cover practical player passage, not high-speed vehicle behavior.
- Interior light fixtures retain the existing conservative junction-footprint skip behavior. This fix does not add automatic lights inside junctions or redesign lighting attachment placement.
- Explicit Open junction roofs use the existing junction footprint for their opening. They do not offer a manually drawn skylight boundary.
- Native visual validation used one arched highway/ramp fixture, flat terrain, vanilla plus the shader versions above. Curved/sloped/partial/mixed-profile cases have automated geometry coverage; they have not all been manually driven in a full modpack.
- Tunnels remain cosmetic spline structures with collision; they do not excavate terrain.


JAR SHA-256: `f0529b6be9a2157a8ffea43cd070a38f4dc3288fde51094935e9dd419a468fda`
