# Validation — Create: Roads 0.2.3-dev1

Recorded 2026-10-16 UTC (2026-10-15 America/Los_Angeles). Minecraft 1.21.1, NeoForge 21.1.248, JDK 21.0.12.1, Gradle 9.2.1, ModDevGradle 2.0.148, official Mojang/NeoForm mappings. Save schema 4; packet protocol 7. Existing schemas 1–3 load with left-hand traffic when the field is absent.

## Automated checks

- `./gradlew build runGameTestServer`: 86 JUnit tests passed. The standalone server passed 16 functional checks; three optional IV checks explicitly reported that IV was absent (the framework reports all 19 successful).
- `./gradlew build runGameTestServer -PivTestJar="/absolute/path/Immersive Vehicles-1.21.1-24.0.0.jar"`: all 19 GameTests passed with the real IV mod loaded, including all three IV checks. No IV check was skipped.
- Final clean packaging uses the normal source set, without the isolated graphical QA helper or optional client mods. Normal builds do not require IV, Iris, Sodium, a shader pack, or any QA flag.

The nine new unit regressions cover physical right/left lane placement for all eight compass headings and 2/4/6/8 lanes; one-way/invalid-lane handling; legacy traffic migration/serialization; preservation of spline geometry/child IDs; physical turn labels; isolated snapshot preparation and traffic-only collision reuse; section limits; coalescing obsolete jobs; and shared frame budgets.

The three new server tests cover queued creation of a connected intersection followed by deletion with collision/topology already ready at commit; multi-batch nearby conversion of nine owned roads while retaining another owner's road and all anchors; and invalid-radius rejection/queued cancellation. Existing collision, persistence, permissions, module and IV regressions remain included. Queued GameTests allow 6,000 ticks because GameTestServer advances its tick clock without real-time pacing; a shorter 600-tick deadline intermittently expired before a completed worker result could be committed. This changes only the test deadline, not production scheduling.

## Native client checks

An isolated development client loaded a flat test world and created two intersecting roads through the server queue. The new Traffic menu rendered, stayed unpaused, and its actual Convert nearby button sent the network request. Both initially left-hand roads became right-hand. The client waited for geometry and replacement GPU buffers; the intersection rendered with arrows, stop lines, crosswalks and continuous pavement. A real queued deletion packet removed one road, cleared the junction mesh and left the surviving road visible.

The workflow completed with vanilla rendering, then again with published NeoForge Iris 1.8.12, Sodium 0.6.13 and Complementary Reimagined r5.9.3, HIGH profile. Optional downloads were verified against publisher SHA-512 metadata. Graphics: Mesa 25.2.8 llvmpipe / OpenGL 4.5 / virtual 1280×800 display. No road geometry/mesh/queue error was logged. The headless environment had nonfatal authentication, audio-device and optional integration warnings.

Actual captures: [Traffic menu](docs/023-traffic-menu.png), [vanilla intersection](docs/023-right-hand-vanilla.png), [Complementary intersection](docs/023-right-hand-complementary.png). The temporary client automation helper, its test world, display utilities and external mods are excluded from the delivered product.

## Timing observation and limits

In one small automated intersection fixture, preparation took roughly 59–71 ms on `CreateRoads-ServerGeometry-1`, while the published main-thread commit took about 0.12 ms. The two traffic batches committed in roughly 0.98 ms and 0.05 ms; a deletion commit took roughly 0.10 ms. These illustrate where work ran and exclude snapshot capture/support sampling. They are not comparative city benchmarks, frame-time guarantees or measurements of the user's modpack.

Changed roads still rebuild whole-road geometry; initial world-data loading and legacy direct API calls can be synchronous. Cache snapshots allocate memory. GPU/relighting limits are soft scheduling budgets, and a single upload can overrun them. Smaller buffers can increase draw calls. Connected roads retain full tessellation at seams. Far-distance eviction/memory caps, per-segment rebuilding, resource-reload/shader-toggle regressions for this version, two-client gameplay, large-city performance and full content-pack vehicle driving remain unverified. No claim of eliminating every freeze is made.

The tested IV JAR remains Modrinth B9xnlDrC, SHA-256 `1d2f7512604636265703b29fdf13d7f8ef2323694b6435f4392973da6e78d251`. Its full driving limitations remain in IV_COLLISION_PATCH_NOTES.md. Earlier shader and IV records are preserved under docs/.
