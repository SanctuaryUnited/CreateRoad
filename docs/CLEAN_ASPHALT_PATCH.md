# Clean asphalt patch — Create: Roads 3.0.0-dev4

2026-10-26. Prior dev3 source/build preserved.

## Implemented

Approved neutral asphalt source image exported to a dye-neutral 32x32 material with restrained grain. Eight deterministic speckle permutations have exactly the same pixel palette/histogram, avoiding random brightness patches. Asphalt and shoulder blockstates each reference 32 equally weighted models (eight layouts x four rotations). Vanilla position-seeded model selection provides stable per-position variation. No new block properties, block entities, world randomization, extra ticking or network data.

Spline rendering has a **Clean / Classic** client preference, default Clean, saved as cleanAsphalt in config/create_roads-hybrid.json. The control is in the Road Prefab Tool screen beside LOD. The standard NEW_ENTITY cutout rendering path is retained. The clean atlas reuses the exported asphalt and copies all other material slots without changing their pixels. The toggle swaps the RenderType texture; it does not rebuild or clear cached geometry. Works through the same renderer in voxel/smooth modes; actual shader/native appearance remains unverified.

Saved colors and separate lane paint remain authoritative. This material change does not recolor saved data or convert material families. Static asphalt/shoulder blocks always use the new clean variants; the client preference controls spline material rendering only. Spline faces without asphalt texture tags keep their prior behavior.

## Verification

- Build and production ZIP/CRC/resource audit succeeded. **393 unit tests passed**, zero failures/errors. New asset tests verify weighted models/tints, all eight distinct arrangements with identical neutral palette/brightness, and the clean atlas retaining white/concrete/dirt pixels.
- **All 78 required stock NeoForge 21.1.248 server GameTests passed.** Existing placement, prefab, arrows, persistence logic and collision regressions retained. Optional IV-specific branches skipped because IV was absent.
- No fresh native Minecraft/client, exact Youer, Complementary Reimagined or IV driving verification. UI control persistence/toggle appearance still needs native testing. No measured FPS improvement is claimed.
- Actual hosted command: gradle build runGameTestServer -x createMinecraftArtifacts -x downloadAssets using previously prepared official artifacts/assets. No tools-only bootstrap agent in final execution or delivered mod. Normal Java21 systems use the included Gradle wrapper.

## In-game checks

1. Place a large asphalt and shoulder patch. Grain should vary by position without flickering or harsh brightness changes. Save/reopen and rejoin; the same positions should retain the same pattern. Replacing the same spot repeats its pattern by design.
2. Dye neighboring blocks and marking pieces separately. Confirm each selected dye survives; grain rotation must not rotate lane paint.
3. Open Road Prefab Tool settings. Toggle Asphalt: Clean/Classic on an existing straight, curved and sloped spline. Geometry, collision, road colors and lane markings should stay fixed. Try voxel/smooth modes and shaders off/on.
4. Restart the client and verify the spline preference persists. Compare clients on your actual server pack and exact Youer build.

## Install / limitations

Minecraft 1.21.1 / NeoForge 21.1.248 / Java21. Replace the previous Roads JAR on both sides after a backup. Protocol22 and schema16 + hybrid SavedData v1 unchanged. Default clean mode also applies when an older config has no cleanAsphalt key. Classic remains a visual option, not a save migration.

The generated previews are asset compositions, not in-game captures. Variation is seeded by coordinates, not newly rolled on every placement. No seamlessness/native shader certification is inferred from the asset tests. Broader experimental3.0 limitations remain in HYBRID_3_STATUS.md.

JAR SHA-256: `2ca12769920afa57b3b6ea60165ef38c2af5461a7452490c547442a76cc1aaba`.
