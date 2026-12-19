# Create: Roads 2.0.0-dev1 — validation record

Minecraft 1.21.1; Java 21; unchanged Gradle/NeoForge project configuration; compile target NeoForge 21.1.248. This continues the recovered Stripe Join source rather than replacing the mod architecture.

## Verified to date

- 198 JUnit tests passed, zero failures/errors/skips. New coverage: all lane counts 1–10 and RHT/LHT custom distributions, paint/codec persistence, per-side attachment isolation, copied identities/modules, surviving multi-road junction participants, conflict-aware multi-step undo/redo, anchor yaw/position invariance, new stencil meshes and curved/banked roadside type meshes.
- All 51 required stock dedicated NeoForge GameTests passed. This includes real registered-player movement-packet regression, world collision queries, slope/guardrail/tunnel/light collision, queued atomic updates and existing persistence fixtures. New server cases cover Wand paste/move/delete/undo, Roller construction rejection/appearance commits, isolated Axe rotation/undo and real parent-block destruction in both incident directions. This final run included real IV 24.0.0 with strict IV test requirements enabled.
- Real Minecraft client workflow passed in a disposable offline integrated-server world with vanilla rendering/software OpenGL. Controller/menu actions built a five-lane road with 3 forward / 2 reverse traffic, independently colored lane 5, applied only the left guardrail, duplicated through the Wand, rotated/undid a parent, selected and committed Parent → Child lane topology, retained the parent's guardrail preset after branching, and verified normal join plus Overworld → Nether → Overworld snapshot separation/restoration. Actual screenshots and opt-in QA source accompany this project.
- Independent unchanged-baseline reproduction: `DecorClipReproductionTest.verticalRailCollisionMustLeaveTheCrossingOpen` fails against the recovered 0.4.0 Stripe Join source on phantom vertical rail collision. The equivalent expanded mesh-and-collision test passes in 2.0. This is a reproduced regression fix, not only an assertion of new code behavior.

Historical source reports remain in the project and are not substitutes for this record. The final artifact and runtime table below identifies this version explicitly.

## Test boundaries

The native client fixture uses actual Minecraft menus, geometry workers and synchronized integrated-server packets; it is not a human play session or a shader test. Full Complementary Reimagined, the user's plugin/mod pack, arbitrary IV vehicle packs, OS Japanese IME composition, prolonged multiplayer and every possible hand-authored junction arrangement are not verified. Native screenshots are actual captures, not generated concept art.

The exact Youer fixture uses the published e3158632 archive, bundled NeoForge 21.1.252, IV 24.0.0 and zero plugins. Normal startup is exercised without the GameTest-registration agent. The optional QA agent enables production-disabled test registration and prints the summary; it does not change road logic or collision. The initial general-world test fixture was stopped while waiting on lighting; the repeat uses a disposable flat arena so terrain cannot occupy fixture light locations. No pass is inferred from that interrupted attempt.

## Reproduce

```sh
./gradlew build
./gradlew runGameTestServer
./gradlew build runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar
./gradlew -I tools/native-qa/four-tools.gradle runClient
```

Native QA requires OpenGL/display and creates a disposable world. Exact Youer instructions are in tools/youer-qa/README.md; use a flat disposable world with tests positioned above terrain. External Minecraft, IV, Youer and host-only toolchain binaries are not distributed. Environment-only Java process-command adaptation was needed by this container's build launcher; it is not part of the mod. Temporary Gradle binary-store/cache resolution errors were retried with the already-downloaded dependencies; they were not Java source errors. Earlier compile/test failures were investigated and fixed before the recorded passes.

## Final artifact and runtime table

| Check | Final result |
| --- | --- |
| Gradle build / archive verification | Successful; mod resources, nested JTS and ZIP entry CRCs verified |
| JUnit | 198 passed; 0 failed, errors or skipped |
| Stock NeoForge 21.1.248 + IV 24.0.0 | All 51 required GameTests passed; strict IV checks enabled |
| Exact Youer e3158632 / NeoForge 21.1.252 + IV 24.0.0 | All 51 required GameTests passed; zero plugins |
| Same Youer, normal startup without QA agent | Reached Done; stopped normally |
| Native client, vanilla/software OpenGL | Four-tool workflow, branch preservation and dimension round-trip passed |
| Production JAR / compiled source comparison | All production class bytes matched; no native ClientQA classes shipped |
| Server installation comparison | Tested Youer mod JAR is byte-identical to the deliverable |
| Final paired CPU fixture | 1296.186 → 909.164 ms median; see ROADS_2_PERFORMANCE.md |

Mod JAR: 3,650,876 bytes. SHA-256: `2d45add519b3590dd8fe36c41f7e7a7921d69938e8e37aebb8a31c480d45c4b7`.

The host briefly produced an incomplete generated archive during an earlier attempt; archive verification caught it, and the generated JAR was rebuilt before final tests. The final JAR passed independent CRC and compiled-class comparisons. Source ZIP integrity is checked separately when packaged.

Evidence in `docs/roads2-validation/` includes the final build/runtime logs, test summary, baseline reproduction, benchmark logs and actual client captures. Developer QA and evidence are not runtime dependencies. External server/IV/Minecraft binaries are excluded.
