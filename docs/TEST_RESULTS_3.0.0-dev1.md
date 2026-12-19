# Create: Roads 3.0.0-dev1 — build and test results

Date: 2026-10-26. **Experimental partial 3.0 implementation**, continuing supplied 2.3.1-dev4 source. The original project was not overwritten. This report does not certify the complete overhaul or native gameplay acceptance.

## Build

- Minecraft1.21.1; Java21 (Zulu21.0.9 local runner); NeoForge21.1.248 official artifacts/mappings; Gradle9.2.1 / ModDev2.0.148 retained.
- Production JAR: `Create-Roads-3.0.0-dev1.jar`.
- SHA-256: `9ed8fe110d775e30768e4c4903de4da152853803ed65e2e44ddf18e7cc5dc783`.
- Old spline save schema16 unchanged; network protocol20; new hybrid SavedData v1. Both clients/server need this build.
- Optional Create/IV hooks retained; Create, IV, Lithium and shaders were absent from this new server test run. JTS1.20.0 remains bundled as before; Noto Japanese font and its OFL license are retained.
- Actual final compile/test invocation: `gradle build runGameTestServer -x createMinecraftArtifacts -x downloadAssets` against previously generated exact official artifacts and cached Minecraft assets. `build` includes the production archive/CRC audit. A separate final build/audit after documentation/resource manifest updates is also recorded.
- The hosted environment required a tools-only bootstrap workaround for unavailable ProcessHandle command information during initial NeoForm artifact generation. It did not change mod runtime code, is not in the delivered project/JAR, and was absent from final test runs. On a normal Java21 machine use the shipped Gradle wrapper commands in README.

## Results

| Check | Result |
|---|---|
| Unchanged baseline unit suite |379 passed before implementation|
| Final unit suite |388 passed,0 failures/errors/skipped|
| Stock NeoForge dedicated GameTest server |76 required tests passed; clean shutdown|
| Optional IV-specific branches |3 logged skips because IV was absent; not evidence of IV compatibility|
| Production archive |Bundled JTS/mod metadata/old required assets audited; new blockstates/tool models/atlas/recipe presence and full ZIP CRC checked|
| Resource syntax |All source JSON parsed; binary JAR ZIP CRC checked|
| Real client visual/gameplay run |Not performed; virtual display setup failed (XKB compiler/dependency unavailable). No new in-game screenshots or GPU/shader evidence.|
| Exact Youer e3158632 / NF21.1.252 |Not exercised for3.0|
| Complementary Reimagined |Not exercised for3.0|
| Create track integration / IV physically driving |Not re-exercised for3.0; prior-version reports are historical|
| Real disk world reopen / new client join+dimension resync |Not freshly tested for all new hybrid metadata; modular blockstate serialization tested, old synchronization tests retained|
| Large-city FPS / mesh throughput |Not benchmarked; no performance improvement percentage claimed|

Nine new unit tests cover real stepped curve faces, internal-face suppression, paint elevation, unchanged physical spline/collision, one-way routing, grade separation, explicit adapters and prefab serialization/rotation/default dyes. Seven new server tests exercise actual registered blocks, independent marking color/serialization, material defaults/custom Gray, full-cube collision, real prefab placement, Creative→Survival undo anti-duplication, Survival consumption/refunds, obstacle/material rejection and protected/intervening edits.

Two early prefab undo/refund tests failed. Diagnostics showed loaded-chunk lifetime in the far-away fake-player fixture; active jobs now retain already-loaded chunks, tests keep their controlled region loaded and verify all restored cells. Production undo additionally honors break-event cancellation, preserves changed/unavailable cells and withholds their refund. Final regressions passed. This is not a claim of transactional persistence through crashes.

## Acceptance status

Voxel curves are checked as actual geometry, not texture substitutions; server collision remains the original geometry. A pure route test connects recorded static ports to explicit spline topology. Neither proves the requested native drive-through/static-transition visual acceptance. The exact native curved highway/ramp/elevated highway/adapter/color/vehicle demonstrations remain pending.

The supplied overhaul is larger than this checkpoint. Universal multi-channel colors on one block, full static Wand operations/blueprints, general block-spline lane/marking transitions, comprehensive new intersection templates, unified lane-level traffic/IV pathfinding and complete native/server integration review remain unfinished. See the detailed matrix below.

## Evidence

`docs/hybrid-validation/` in the full source archive contains final unit XML and build/server logs. Earlier failed-run logs are excluded from the release evidence directory; this report records their findings. Historical screenshots in other docs remain labeled as old-version material by the top-level status/README.

