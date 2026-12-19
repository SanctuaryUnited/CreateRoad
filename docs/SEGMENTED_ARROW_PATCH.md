# Segmented static arrow patch — 3.0.0-dev2

2026-10-26. Continues experimental3.0.0-dev1; the full hybrid overhaul remains incomplete. Original dev1 source/JAR are preserved.

## What changed

Static arrows are assembled from independently placed marking blocks: **head, neck, corner, left branch, right branch and fork**. All pieces have matching four-pixel connection ports on a16pixel block face. Rotate parts to route the arrow; extend the neck through additional blocks; place separate heads on branch ends. Their block positions, rotations and dyes remain independently editable.

The Road Markings creative tab offers configured piece stacks with individual icons. The modular Paint Roller can select/rotate/recolor them; its forward pattern selector skips the old compressed one-block arrows. Existing compact arrow patterns are still readable in old saves, without automatically overwriting adjacent markings. New prefabs generate two-block head-and-neck straight arrows with traffic-facing orientation and no partial arrows outside section bounds. Spline arrow artwork, lane lines, collision, roads, anchors and decorations are unchanged.

These are configured states of the actual existing road_marking block, using its normal placement, loot, synchronization and persistence behavior. No per-piece block entities, new ticking scans or terrain replacement were added. There is no automatic shape selection by adjacency: the player selects the correct corner/branch and rotation.

## Actual verification

- MC1.21.1, Java21, NeoForge21.1.248 retained. Gradle9.2.1 / ModDev2.0.148 and existing dependencies unchanged.
- Final build succeeded; **390 unit tests passed**, zero failures/errors/skipped.
- **All78 required stock NeoForge server GameTests passed**. Optional IV-specific branches logged skips because IV was absent.
- New tests inspect the actual texture pixels for matching connector widths and exact left/right mirroring. Real server tests place all six configured piece stacks through vanilla BlockItem use and check their pattern/direction, then validate prefab head/neck adjacency across four rotations, one/two-way flow and RHT/LHT. Existing geometry/collision tests remain.
- Production ZIP/CRC/resource audit passed, including new arrow-piece assets. Source archive checked for ZIP corruption.
- No new native Minecraft/shader, exact Youer or IV driving tests were performed. The assembly preview is a composition of the actual PNG textures with block-grid lines, **not an in-game screenshot**. Passing logic/server tests is not visual gameplay certification.
- Actual hosted command: `gradle build runGameTestServer -x createMinecraftArtifacts -x downloadAssets`, using exact official NeoForge artifacts/assets prepared earlier. No helper agent in final execution or production JAR. Normal users use `./gradlew build` and `./gradlew runGameTestServer` with Java21.

## Installation / data

Install Create-Roads-3.0.0-dev2.jar on both client and server after a world backup. Target Minecraft1.21.1 / NeoForge21.1.248 / Java21. Remove the old Roads JAR. **Protocol21** requires matching clients/server for the expanded marking-state palette. Existing road schema16 and hybrid SavedData v1 are unchanged. Existing placed one-block arrows remain. No automated migration or deletion is performed. To downgrade, restore a pre-patch world backup; older builds do not understand new arrow pattern values.

JAR SHA-256: `2955765e4ff0ee3244ae9765bd2bf741014cd4bae169cb7d610551844583e6ff`.

## Review in-game

1. Build straight arrows from a head and neck. Extend to several neck blocks.
2. Use corner + sideways head for left/right turns. Use branch + separate heads for straight/turn combinations, and fork + two heads for left/right.
3. Check the full assembly in all four rotations on both asphalt and concrete, with shaders off/on.
4. Dye individual pieces, remove/rebuild one piece, save/reopen and rejoin a server. Check pattern, direction and color.
5. Place RHT/LHT and one-way prefabs in each rotation. Confirm every head is attached to its neck and points with traffic. Check Survival payment/undo with the extra marking block.

## Remaining limits

- These are flat overlays on supported blocks, with no independent physical collision. Base road blocks retain full-block collision.
- One dye per piece, no automatic mixed-color blending. Connector alignment is consistent; different colors intentionally meet at the block boundary.
- Creative variants share one base item. Broken configured pieces retain blockstate pattern/color/direction through the old loot mechanism but can display a generic item name/icon. Survival uses the existing road-marking recipe and the Roller pattern selector; no six new dedicated recipes are required.
- Old compact arrow blocks are preserved rather than expanded automatically. Replace them manually using the Roller/new piece stacks.
- Full3.0 limitations in HYBRID_3_STATUS.md still apply: block-spline transitions, static Wand operations, lane-level traffic and native acceptance are incomplete. This arrow patch does not claim those features are finished.

See README.md for controls, building and the retained hybrid systems. See docs/segmented-arrow-validation for final build/server/unit evidence. The supplied preview shows six example assemblies built from the actual new pieces.
