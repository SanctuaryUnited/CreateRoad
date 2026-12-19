# Create: Roads 0.3.0-dev2 — Phase 2

Minecraft 1.21.1 · NeoForge **21.1.248** · Java 21 · 2026-10-16 UTC.

This extends the verified Phase 1 project. The original dev1 and Phase 1 packages remain separate. Gradle/mod version stays `0.3.0-dev2`; distribution filenames identify the **Phase2** checkpoint. Do not install both checkpoints together.

## Delivered behavior

- Every road edge and interior divider has an independent saved marking override. The median is an interior boundary, not a mirrored edge setting. Select solid, dashed, double solid, double dashed, solid/dashed, dashed/solid or none; set visibility, pair reversal, arbitrary RGB color, stripe width, dash length, gap and stripe separation.
- Hover highlights the entire marking set. Left click a boundary to edit it. In marking mode, Shift-left click adds/removes sets on the same road. The editor also has Select all and Clear. Batch property edits preserve each set's other properties. Road-network multi-selection belongs to Phase 3.
- A scrollable gallery renders thumbnails from the actual stencil polygons/glyphs. Search, categories and saved brush presets work. The same editor stages placement, coloring, scale, direction reversal, rotation, along-road/across-lane offsets and character spacing.
- Straight+left/right arrows, horizontal STOP and complete numeric stencils are implemented. Enter `10`, `25`, `100` or `2026` as one number. Numbers accept digits only and stay separate from arrows. Local presets persist in `config/create_roads-paint-presets.json`.
- Japanese text uses the 44,810-character Unicode cmap of licensed Noto Sans CJK JP Regular, pre-rasterized into a compressed, server-safe bitmap table. Existing glyphs retain their original appearance. Kanji, kana and Japanese punctuation are available where that font supplies them. The text field accepts committed Unicode and clipboard paste; road text retains travel-aligned vertical layout. Common Japanese glyphs in the native field use Minecraft's own font.
- Right-click stencil placement now opens a staged confirmation editor. Apply sends a revision-guarded server request; Cancel/Esc discards it. Editing/deleting an existing stencil uses the same flow. Up to 32 codepoints per text stencil, 16 numeric digits and 96 stencils per road; a server-side 40,000 planar-face budget limits pathological text requests.
- New overpasses generate their structural deck and supports without decorative rails. Tunnel structural walls remain separate and respect junction boundaries. Existing overpass rails migrate once into editable saved decoration sections; existing explicit barriers are retained.
- Paint Roller decorations have Guardrail, Barrier and Roadside categories. Steel rails/posts, solid concrete barriers and roadside bollards work. Each road can hold up to 64 independently identified sections, each with left/right/both edges and precise start/end/length in metres. Move, shorten, extend, split, create a 1 m gap, recolor or delete sections. Ranges follow road curvature, width transitions, banking and elevation. Junction interiors remain clear, with applicable rails on exposed boundaries.
- Paint and asphalt now use separate CPU/GPU layers. Marking/stencil edits retain the asphalt buffer when its shape/material and junction boundary are unchanged. Decorations use their own module caches and collision data. Preview geometry runs on a coalescing worker and rebuilds when inputs change.
- Server edits validate creative mode, held tool, ownership/operator permissions, distance, revision, ranges, identities and resource limits. Decoration IDs cannot overwrite another road's module. Road Details Apply preserves manually placed decorations.

## Usage

1. Hold the Paint Roller, aim at a road and press **R**. **K** retains existing deck selection for stacked roads.
2. Surface: select one of 16 colors, tint asphalt/shoulders and Apply. Lane markings: select a boundary or several sets; edit only the desired properties and Apply.
3. Stencils: browse/search, choose a thumbnail and configure it. **Place in world** arms the brush. Aim at the lane, then right click to open the confirmation editor. Green/normal preview indicates a valid footprint; red indicates road-end/lane limits. Apply confirms.
4. Left click a custom stencil to edit it; Delete stencil stages removal. A boundary directly under the cursor takes selection precedence; move inward to select a nearby stencil.
5. Decorations: choose the category, Add a section, then edit its metre ranges and side. Split/gap acts on the selected section's middle; start/end fields allow precise subsequent adjustment. Color cycles through the 16-color brush palette. Apply commits the complete staged decoration list for that road.
6. Closing an editor discards its unsubmitted changes. Switching from the paint editor to the decoration editor starts a separate transaction; apply surface/stencil edits first if you want to retain them.

## Persistence and migration

Save schema **7**, network protocol **10**. Schemas 1–6 remain readable. Old paint without overrides keeps its automatic stripe settings; missing stencil transforms mean zero rotation/offset/spacing. A schema-6 or older overpass's rails become saved sections with stable migration identities. Migration skips a pre-existing full-span solid barrier that already covers the same sides/range. Later saves do not regenerate migrated rails. Delete those sections with the Paint Roller to remove them.

Install the same Phase 2 JAR on clients/server. Back up a world before the development update. Downgrading requires restoring the corresponding world backup: older builds cannot retain independent markings, new stencils or manual section metadata.

## Validation

**134 JUnit tests passed with no failures/errors.** The dedicated server passed all **31 required GameTests** standalone and with optional Immersive Vehicles 24.0.0 (IV-only assertions skip when IV is absent). Real native client checks passed without shaders and with Iris 1.8.12 / Sodium 0.6.13 / Complementary Reimagined r5.9.3. These checked Apply/Cancel, Japanese Ctrl+V, presets, manual gaps and retention of the asphalt GPU buffer; the shader run also checked multi-set width edits preserving individual colors. The test fixture uses a software GPU and a four-lane sloped road.

Asynchronous GameTest fixtures now use separate named batches so their setup/cleanup cannot repeatedly invalidate another fixture's shared network snapshot. Production revision/retry validation remains intact.

Build with Java 21 using `./gradlew clean build`; run unit tests with `./gradlew test`, headless checks with `./gradlew runGameTestServer` and a client with `./gradlew runClient`. The optional IV test run uses `-PivTestJar=/absolute/path/to/the-IV.jar`. Install only the Phase 2 JAR from `build/libs`/the distribution on Minecraft 1.21.1 + NeoForge 21.1.248; replace the old Create: Roads JAR on both client and server. See the migration notes above.

In the shader fixture, paint preparation took 0.64–3.17 ms and a two-section decoration preparation took 6.33 ms; main-thread commits were 0.13–1.15 ms and 0.22 ms respectively. These small-fixture observations do not predict large-world TPS or FPS. Geometry remains asynchronous and cached, with separate asphalt/paint/decor buffers. Full CPU benchmark details are in PERFORMANCE.md.

See `docs/phase2-test-results.json` and `VALIDATION.md` for commands and captures. Compilation/unit tests are not evidence of every possible gameplay scenario.

## Remaining limits

- **Native Japanese IME composition/candidate windows have not been verified.** Committed Unicode and actual native clipboard paste are tested separately. Composition behavior remains Minecraft/GLFW/OS dependent; this update does not add a platform-specific IME bridge.
- Font coverage is finite; unsupported emoji/control characters or rare glyphs outside the supplied cmap are rejected with feedback. Glyph geometry is a 20×31 bitmap approximation. Tiny gallery previews of long vertical strings lose detail; their labels remain readable.
- Whole-set selection covers road boundaries and custom stencils. Generated junction arrows/guides/crosswalks remain controlled by existing per-road switches; they are not individually selectable stencil records. Custom road-edge overrides terminate at the junction's clear interior rather than supplying a separately editable junction-perimeter paint record.
- Section splitting/gaps use the selected section's midpoint. Precise positions are available through numeric ranges. Roadside decoration currently means bollards, not a complete lamp/sign/street-furniture library.
- Paint is cosmetic and has no collision. Roads retain half-block deck collision and conservative shell/decoration boxes; these are not mathematically smooth wheel surfaces. No vehicle content pack driving claim follows from IV collision-query tests.
- New sections are manually placed; supports/tunnel structure remain generated by their explicit structural modules. User-created overlapping roads or overlapping manual sections may still overlap visually.
- Shader checks cover the pinned Iris/Sodium/Complementary versions and software GPU fixture, not every shader or hardware driver/reload scenario. Multiplayer join/dimension logic is preserved; no multi-human remote-session test is claimed.
- Multiselection Wand, named groups with Save/Load/Delete/Export/Import, group transforms/undo and the multi-deck generator remain **Phase 3**.
