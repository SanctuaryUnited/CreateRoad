# Validation record — Create: Roads 0.2.2-dev-iv1

Recorded 2026-10-16 UTC (2026-10-15 America/Los_Angeles). Minecraft 1.21.1, NeoForge 21.1.248, JDK 21.0.12.1, Gradle 9.2.1, ModDevGradle 2.0.148, official Mojang/NeoForm mappings. Saved-data schema 3 and packet protocol 6 are unchanged.

## Automated checks

- `./gradlew build runGameTestServer`: compilation, 77 JUnit tests, and standalone dedicated-server road tests passed with IV absent. Optional IV-specific checks logged their absence instead of claiming integration validation.
- `./gradlew build runGameTestServer -PivTestJar="/absolute/path/Immersive Vehicles-1.21.1-24.0.0.jar"`: 77 JUnit tests and all 16 dedicated-server GameTests passed with the actual IV 24.0.0 mod loaded. No IV-specific test was skipped. Supplying the test JAR property makes missing IV classes a test failure.

The six adapter regressions exercise downward/upward contacts, signed correction clamping, preservation of native contacts, stacked decks, and exact touching/zero-motion behavior. Three optional GameTests invoke IV's actual transformed wrapper to check flat/sloped roads, its air cache, offset queries, immediate road deletion and synthetic-vs-native hardness/liquid classification. The 13 existing server checks cover vanilla player collision, junctions, modules, server validation and persistence.

## Exact IV dependency

Published `Immersive Vehicles-1.21.1-24.0.0.jar`, Modrinth version B9xnlDrC, SHA-256 `1d2f7512604636265703b29fdf13d7f8ef2323694b6435f4392973da6e78d251`. Verified against published SHA-512 before use. Test log identifies both `mts` 24.0.0 and `create_roads` 0.2.2-dev-iv1. IV is a local test runtime input only; no upstream code, binary or content pack is redistributed.

## Limits

No full content-pack vehicle driving, steering/braking/traction/suspension, client/server prediction, trailer, high-speed, banked/tight curve or crash simulation was performed. Server collision-query tests establish that the real optional hooks work, not that every vehicle drives correctly. Existing half-block deck and AABB module collision limits remain. No graphical session or shader regression was rerun for this development patch; renderer files are unchanged from the tested 0.2.1 source. That earlier record is preserved as `docs/VALIDATION-0.2.1.md`.

The headless server logged a nonfatal external authentication-key lookup failure, while all required tests completed successfully. IV logs its welcome banner at ERROR level; no collision-adapter error or mixin application failure was present.

Build preparation required an environment-only Java executable-path workaround for NeoForm Runtime and proxy settings. Those tools, dependency downloads, test worlds and runtime configurations are excluded from the delivered source. Normal builds use JDK 21 and the project Gradle wrapper.
