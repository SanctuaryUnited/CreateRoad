# Anchor rewrite — current validation

[ANCHOR_TEST_RESULTS.md](ANCHOR_TEST_RESULTS.md) records the current build, test results, native captures and unverified environments. The results below belong to previous checkpoints.

---

# Server collision checkpoint

See SERVER_COLLISION_FIX.md and docs/server-collision-validation for current evidence: 162 unit tests and 42 required GameTests on stock NeoForge 21.1.248 and 21.1.262. Corrected baseline replay reproduces all three new failures. Actual Youer, connected client/shaders and IV runtime are not newly verified by this patch. Older validation below is historical.

# Tunnel exit checkpoint

Current checkpoint: 159 unit tests and 39 required dedicated-server GameTests pass. Native vanilla and active Complementary Reimagined fixtures passed ramp creation, off/on/regular-exit edits and deletion. Detailed scope, actual captures and test limitations are in [TUNNEL_EXIT_FIX.md](TUNNEL_EXIT_FIX.md) and `docs/tunnel-exit-validation/`. Older checkpoint results below are historical.

---

# Decoration / lighting validation

See [DECOR_LIGHTING_REPORT.md](DECOR_LIGHTING_REPORT.md) and `docs/lighting-validation` for this checkpoint: schema 8 / protocol 11. The Phase 2 results below are retained as historical records.

---

# Validation — Create: Roads 0.3.0-dev2 Phase 2

Recorded 2026-10-16 UTC. Minecraft 1.21.1, NeoForge **21.1.248**, Azul Java 21.0.12.1, Gradle 9.2.1, ModDevGradle 2.0.148, official NeoForm/Mojang mappings, bundled JTS 1.20.0. Schema 7 / protocol 10.

## Build and automated checks

- **134 JUnit tests passed, zero failures/errors.** Includes prior road/graph/collision/traffic coverage and new independent paint round trips, default migration, dash endpoints, mixed-pattern reversal, Japanese glyphs, complete numbers, stencil transforms/validity, manual section persistence/gaps/junction clearance, overpass rail removal/migration, and asphalt signature preservation.
- **31 required standalone GameTests passed** (three IV-only cases skip their IV assertions when that mod is absent).
- **31 required dedicated-server GameTests passed with the actual optional Immersive Vehicles 24.0.0 JAR.** New cases exercise authorized/denied Paint Roller requests, Japanese/marking persistence, independent section commits, stale revisions, foreign module identities, manual section preservation through structural Apply, and deletion of server collision.
- Production build and source JAR succeeded. Packaged output is inspected for the licensed glyph resource, bundled JTS and absence of native QA/build-host helper classes. The opt-in UI fixture is explicitly excluded from distribution JARs.

The final standalone run exposed interference between parallel test fixtures that directly mutate the same per-dimension network. Asynchronous fixtures now run in separate named batches, preserving the production revision/retry checks. Both server variants were rerun after this isolation fix.

Commands (normal Java 21 environment):

```sh
./gradlew clean build
./gradlew runGameTestServer
./gradlew runGameTestServer -PivTestJar=/absolute/path/to/the-optional-IV.jar
./gradlew meshBenchmark
```

The build host uses a transient proxy/trust configuration and a process-command instrumentation workaround for its restricted ProcessHandle environment. Those helpers are not part of the mod or required on an ordinary development machine.

## Native Minecraft client checks

Both **vanilla** and **Iris 1.8.12 + Sodium 0.6.13 + Complementary Reimagined r5.9.3** ran a real NeoForge client and integrated server at 1280×800 using Mesa llvmpipe software rendering under Xvfb. The log confirms the shader pack was active. `docs/phase2/` contains captures of the actual screens and rendered road, not concept artwork.

The UI fixture checked boundary Cancel/Apply and independent colors, numeric gallery search and saved presets, new-stencil Cancel, actual focused-window **Ctrl+V Japanese clipboard paste**, Unicode stencil Apply, manual section/gap Cancel/Apply, and retention of the asphalt GPU object. The shader run additionally checked multi-set width editing while preserving individual colors. A native UI blur-order issue found during testing was fixed. See `tools/native-qa/README.md` to reproduce the optional fixture; require its PASSED status, not just a Gradle exit code.

## Limits of verification

Native IME composition/candidate windows, a multi-human remote multiplayer session, hardware GPU/other shader packs and vehicle-content-pack driving remain untested. IV query tests do not establish that every vehicle type drives smoothly. Screen checks use a four-lane sloped fixture; automated geometry covers wider lane configurations and junctions. Tests and compilation do not establish that every possible user network is glitch free.

Timing observations and CPU fixtures are in PERFORMANCE.md; compact results are in `docs/phase2-test-results.json`. Prior Phase 1 evidence remains in PHASE1_REPORT.md and historical docs.
