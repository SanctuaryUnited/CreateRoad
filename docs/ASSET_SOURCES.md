# Asset sources — 0.3.0-dev1

## Paint Roller

Production sprite: `src/main/resources/assets/create_roads/textures/item/paint_roller.png`, referenced by the native handheld item model. Created with the built-in image generation tool, with transparent background. This sprite is an illustration; screenshots elsewhere in docs/ are actual Minecraft captures.

Generation prompt:

> Use case: stylized-concept. Asset type: production Minecraft item sprite for the Create: Roads mod, paint_roller. Generate a single isolated recognizable paint roller item on a genuinely transparent background, NO text, NO swatches, NO shadow, NO scene. Crisp hand-placed pixel-art aesthetic, deliberately coarse 32 by 32 pixel sprite design enlarged with hard nearest-neighbor square pixels, no antialiasing or soft shading. Diagonal item composition: a warm brown short wooden handle bottom-left, bent dark gray metal bracket rising upper-right, a horizontal off-white cylindrical foam paint roller at upper-right with light gray pixel shading and a few teal paint pixels. Subtle brass collar at handle top as a Create-inspired mechanical detail. Silhouette fills 85 percent of square canvas, generous transparent margins, all parts connected, strong readable inventory-item silhouette. Flat orthographic item sprite, no 3D environment, no extra objects.

The generated asset retains its original output resolution; it is not a native 32×32 raster. The pixel styling is part of the illustration.

## Lettering

`src/main/resources/assets/create_roads/paint_glyphs.json` contains pre-rasterized glyph row strips derived from Noto Sans JP. They are rendered as lane-relative geometry without a system-font or desktop dependency at runtime. The subset covers the supported Latin/Japanese gallery text. See THIRD_PARTY_NOTICES.md and the retained OFL license.


## 3.0.0-dev4 clean asphalt

The user-approved neutral asphalt image was generated with the built-in image generator for this project. The prompt requested a flat, clean, pixel-art neutral asphalt base with subtle grain and no markings/cracks/lighting gradient. Original retained as tools/asset_sources/clean-asphalt-neutral.png. tools/generate_clean_asphalt.py exports32px dye-neutral material and deterministic palette-preserving permutations. No third-party texture download or proprietary material was introduced. Runtime textures/models are under assets/create_roads; the full-resolution source is outside runtime resources.
