# Three-way arrow patch — Create: Roads3.0.0-dev3

2026-10-26. User-requested static arrow marking expansion. The previous dev2 project/JAR are preserved.

## Implemented

- New `ARROW_BRANCH_THREE` marking state with a central neck and three outgoing ports: forward, left and right. Seven configurable arrow pieces are now available overall.
- Actual16x16 pixel texture, thin overlay block model, all four facing variants, inventory icon and translated configured creative item stack. Available through the existing Paint Roller pattern selector.
- All four edge connectors have the same four-pixel width as the existing heads/necks. Place three separate heads on the outgoing sides. Extra necks can extend each arm.
- Existing fork/branches, colors, static road geometry, prefabs, spline arrows, collisions and network topology remain unchanged. This is a cosmetic marking piece, using the existing supported marking block rather than a block entity.

## Verification

- Build and production archive/CRC/resource audit succeeded; **390 unit tests passed** with zero failures/errors. The existing actual-pixel connector test was expanded to assert the three-way piece has matching ports on all four edges. New block model/texture are included in the production archive audit.
- **All78 required stock NeoForge21.1.248 server GameTests passed**. The piece placement test iterates all configured arrow parts, including the new seventh part, and verifies vanilla BlockItem use places its saved pattern/facing. Other prefab/geometry/collision regressions passed.
- Optional IV-specific branches skipped because IV was absent. No fresh native client/shader/Youer/IV gameplay verification. The provided preview is made from the actual PNG textures on a drawn block grid, not an in-game screenshot.
- Actual hosted invocation: `gradle build runGameTestServer -x createMinecraftArtifacts -x downloadAssets` against already prepared official artifacts/assets; no tools-only bootstrap agent was used in final execution or shipped. On a normal Java21 machine use the provided wrapper.

## Install and review

Install matching Create-Roads-3.0.0-dev3.jar on client/server, MC1.21.1 / Java21 / NeoForge21.1.248. Remove the previous Roads JAR and back up the world first. Protocol22; existing spline schema16 and additive hybrid SavedData v1 unchanged. No save migration. Do not downgrade a new-piece world without restoring a backup.

1. Select Three-Way Arrow Branch from Road Markings, place it over a neck and add straight/left/right heads.
2. Rotate the assembly and check that all three heads still connect. Extend arms with extra neck pieces.
3. Dye parts independently; save/reopen and rejoin; test your normal shaders and server pack.

JAR SHA-256: `fa65d9617ed836c2d755420167668187398b4d32775c207fe363d85386223e3f`.

Broader incomplete3.0 features and the prior piece limitations still apply: manual choice/rotation rather than automatic neighbor shape changes; generic item appearance can remain after breaking a configured marking; one dye per piece; no new traffic AI. Refer to HYBRID_3_STATUS.md and SEGMENTED_ARROW_PATCH.md. Final raw unit/build/server evidence is under docs/three-way-arrow-validation.
