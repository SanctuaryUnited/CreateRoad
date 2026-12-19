# Create: Roads 3.0.0-dev2 — segmented static lane arrows

Minecraft1.21.1 · Java21 · NeoForge21.1.248. This patch continues the experimental hybrid checkpoint; it does not complete the remaining3.0 overhaul. The original dev1 project and downloads are preserved.

## Build an arrow

1. Open the **Road Markings** creative tab. Pick Arrow Head, Arrow Neck, Arrow Corner, Arrow Branch Left, Arrow Branch Right or Arrow Fork.
2. Place pieces on top of supported road blocks. Each marking occupies one block of the grid; its direction follows your horizontal placement heading.
3. Put a neck directly behind a head for a straight arrow. Add neck blocks to extend its length.
4. Join a neck to a corner for a turn, a branch for straight-plus-turn, or a fork for left-plus-right. Place separate heads at the ends. Rotate each part by changing your placement heading or editing its rotation with the modular Paint Roller.
5. Each port has exactly the same four-pixel width. Parts connect visually at block boundaries when the ports face each other. They do not automatically choose a shape from nearby pieces.
6. Use the Paint Roller marking channel to choose a piece/rotation/color, or sneak-right-click with dye to recolor the targeted marking. Every part is independently dyeable and removable.

New prefab straight arrows use separate head and neck blocks. Existing compact arrows are preserved in saves; they are not automatically converted because that could overwrite nearby paint. The replacement modular Roller cycles through segmented pieces instead of offering compact arrows for new work. Spline artwork and gallery arrows remain unchanged.

In Survival, craft ordinary road-marking items using the retained recipe, then select the piece in the Roller. New prefab arrows cost two marking blocks per straight arrow, rather than one. Creative piece stacks are configured variants of the same actual marking block, not additional dye-block registry variants. Broken pieces preserve their placed pattern/color/direction via existing blockstate loot; the dropped generic marking icon/name may not identify the piece.

## Install / build

Back up your world. Replace the old Roads JAR on client and server with Create-Roads-3.0.0-dev2.jar; do not install two Roads JARs. Match both sides: the new blockstate palette uses protocol21. Target Minecraft1.21.1 / NeoForge21.1.248 / Java21. Existing spline schema16 and additive hybrid SavedData v1 are unchanged. No road, decoration, anchor or traffic data migration is required. New arrow patterns are additive blockstate values; restore a world backup when downgrading rather than opening new piece blocks with dev1.

```sh
./gradlew build
./gradlew runGameTestServer
```

Production output: build/libs/create_roads-3.0.0-dev2.jar. Generated texture/model assets are committed; building does not require Python. Optional regeneration: python3 tools/generate_arrow_pieces.py (Pillow required).

Read SEGMENTED_ARROW_PATCH.md for test results, exact limits and the new assembly preview. README-3.0.0-dev1.md / HYBRID_3_STATUS.md retain the underlying checkpoint instructions and unfinished3.0 feature list. Historical test reports describe their named build only.
