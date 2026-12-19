# 2.0.0-dev1 — mesh performance findings

The final side-by-side CPU fixture measured about **29.9% less median generation time** than the recovered Stripe Join baseline. This is one synthetic highway/intersection workload, not a frame-rate measurement or a promise for every network.

| Same host / Java 21 / 1 GiB heap | Median | Minimum | Maximum |
| --- | ---: | ---: | ---: |
| Recovered 0.4.0-dev1+stripe-joins.1 | 1,296.186 ms | 1,199.631 ms | 1,678.742 ms |
| Final 2.0.0-dev1 | 909.164 ms | 694.394 ms | 1,526.782 ms |

## Method

`MeshBenchmark --complete-only`: two crossing six-lane, 160-block roads with overpass modules; rebuild the junction, both asphalt/marking meshes and both module meshes. Three warm-ups followed by seven timed samples; report the middle sorted sample. Baseline and candidate ran sequentially in separate JVMs without a concurrent Minecraft/Gradle run. Identical fixture source and sampling were used. Raw logs are in `docs/roads2-validation/benchmark-baseline.log` and `benchmark-candidate.log`.

The checksum is a consumed quad count to prevent unused results. Baseline 213060 and candidate 198070 differ because the patch removes/restricts invalid overlapping junction/decor geometry. They are not visual-equivalence checksums. Correctness is checked separately by geometry and collision regressions. Timing ranges overlap and host scheduling/GC produce variability. Earlier individual measurements were noisier; this table is the final paired run, rather than selecting the fastest intermediate result.

`./gradlew meshBenchmark` runs the broader fixture set. For the exact complete-only case, run the `dev.jonny.createroads.MeshBenchmark` test main with `--complete-only` and the project's test runtime classpath; `tools/native-qa/benchmark-complete.gradle` supplies that argument. Use `./gradlew -I tools/native-qa/benchmark-complete.gradle meshBenchmark` in separate baseline/candidate checkouts. The unchanged baseline must also contain the identical benchmark source. This is opt-in, not a timing assertion in the unit suite.

## Changes responsible

- Cache repeated junction vertex heights by world X/Z in a bounded, thread-safe map, reused only when physical geometry matches. Once about 8192 entries are present, new positions are calculated without growing the map. Concurrent callers may briefly exceed that threshold.
- Reject faces outside the clip/grade envelope before polygon allocation; use a real vertical-face clipping path for rails and corresponding collision.
- Reuse the exact junction footprint for fully covered compatible overpass decks. Partial coverage still receives its own bounded shape.
- Skip expensive polygon overlay for wholly covered interior tiles and skip redundant blended color/nearest-span work for a uniform asphalt material. Mixed lane colors retain the full path.
- Invalidate cached geometry when lane-count taper/shoulder dimensions change, even when starting width matches.
- Index anchor markers once at commit and skip marker synchronization for appearance-only edits. Existing bounded worker queues and atomic server-thread world commits remain in use.

## Remaining work

Large, closely packed junctions can still take seconds to generate, and final collision/world commits have main-thread work. This patch does not make every conversion fully parallel or eliminate all pauses. Confirmed operations remain queued after the editor closes; explicit conversion cancellation is separate. Decorations retain their own geometry cache and need not rebuild unchanged asphalt. Full chunk rendering/FPS, shader packs, prolonged large-world load and every possible decoration combination were not benchmarked here.
