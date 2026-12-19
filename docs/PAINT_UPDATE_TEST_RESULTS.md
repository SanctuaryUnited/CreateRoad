# Create: Roads — Paint & Lane Transitions — 2.1.0-dev2

Minecraft **1.21.1** · Java **21** · NeoForge build target **21.1.248**. Continued from **2.1.0-dev1**, without overwriting the original checkpoint. No new required mod dependency. This development update implements the agreed **paint-only Roller** plus the **Road Hammer lane-transition feature**. No new roadside decorations, guardrails, lights or tunnel system are included.

## Dev2 stabilization fixes

- New explicit two-way lane-transition profiles now pass client/server validation. The old centered profile keeps its prior validation rule; existing saved roads are not silently converted. Changing only the Hammer start count also enables the new profile consistently.
- Switching lanes resets the Roller target to the selected lane and clears an old copied RGB override. An interior lane can no longer inherit an outside shoulder target.
- Gallery tile clicks catch invalid unfinished number/text input and show a local validation message instead of propagating the exception out of the widget. Cancel leaves authoritative road data untouched.
- No new roadside decoration work or save-format change: schema 12 / protocol 15, NeoForge target 21.1.248 retained. Use matching dev2 builds on client and server.

Twelve new taper cases failed against dev1 validation before the fix, then passed. The native regression exercises outside-shoulder paint, switching to an interior lane, empty number input followed by a gallery click, cancellation, and changing only the start count. The main native workflow now applies and reopens a **two-way** 2→3 sloped taper. A new server test builds it through the real Hammer queue, checks endpoints/directions and serialized state, then undoes construction.

## Implemented (retained and checked in dev2)

### Replacement Paint Roller

- New creative item **Paint Roller**, registry ID `create_roads:road_paint_roller`, with a new item model/icon. The old `paint_roller` ID stays inert and old sticker data remains retired. Take the new item from the Create: Roads creative tab.
- Separate top-level **Lane Colors**, **Lane Lines**, **Lane Stickers**, **Crosswalks**, and **Presets** tabs in the current dark tool-panel UI. This does not restore any retired Roller or construction menu.
- Per-lane solid surface colors from all 16 Minecraft dyes. Whole-section painting or bounded arc-distance sections; the two-click A/B range picker stays on the selected lane. Mouse placement snaps to 0.5-block arc distance; numeric fields allow finer adjustment.
- **No cross-lane color blending.** Asphalt is partitioned into exact colored lane ribbons, with exact cuts at paint-range endpoints. Shared junction cores use neutral asphalt and approach regions use disjoint solid colors. There is no weighted RGB averaging between roads/lanes. Existing legacy tints retain their saved strength.
- Outer shoulder color controls are available only on the corresponding outside lane. Existing shoulder tint behavior is preserved.
- Each physical outer edge, median and interior divider can be selected independently, including multiple sets. Solid, dashed, double-solid, double-dashed, mixed solid/dashed and hidden/none styles; custom RGB hex color, stripe width, dash/gap lengths, double separation, visibility and mixed-pattern reversal. Saved styles are not automatically mirrored.
- Fresh American-inspired straight/left/right, straight+left/right, left+right, merge-left/right silhouettes. The new gallery uses the same authored masks as the road mesh, with categories, search, selection highlighting and pagination/scrolling.
- STOP, ONLY, KEEP CLEAR, bicycle, pedestrian and parking symbols; separate **Number** and **Text** types. Number strings accept 1–16 ASCII digits, including 10, 25, 100 and 2026. They do not automatically add arrows. Sticker position, scale, rotation, lateral offset, color, character spacing and travel-direction reversal affect the mesh. Paint is clipped to the chosen lane and follows curvature, banking and elevation.
- Unicode/Japanese glyph generation from bundled, unmodified **Noto Sans JP** under **SIL OFL 1.1**, with the license beside the font. Unit tests cover 止まれ, 徐行, 入口, 出口 and Japanese punctuation. Native QA sets Japanese text in the actual EditBox and inspects road rendering. See the IME limitation below.
- Dedicated crosswalk builder with **Continental, Ladder, Transverse, Diagonal Hatch**, selected lane span, road position, crossing depth, stripe width/gap, angle, color and approach side. Optional stop bars use the selected approach's incoming lanes and their own setback. Existing crosswalks can be targeted, moved, edited or deleted with their associated bar. Underlying lane paint is cleared from crossing/stop-bar footprints.
- Copy/Paste selected lane style and named local presets. Exact sampled colors and adjacent physical line styles are copied. Presets retain the lane appearance plus symbol/text/scale/spacing and crosswalk-style/dimension templates; a new placement remains a separate action. Preset I/O runs in a background executor.
- Live asynchronous previews, Apply, Cancel, lane-paint reset, conflict-aware Undo/Redo and Backspace/Deselect. Roller Undo closes the stale editor preview so the committed result is visible. Accepted paint jobs retain their authorized tool role if the player switches items while the worker runs.
- White lane/boundary hover highlighting, with existing Hammer green and Wand light-blue workflows retained. The native harness opens screens programmatically; manual input/hover ergonomics still need user review.

### Hammer lane transitions

- Dedicated **Transition** tab: start count A, end count B, taper length, odd extra-lane side, reverse lane-count taper and removal of the transition.
- Supports 1–10 start/end lanes. An odd difference places the extra lane addition/drop on the selected **left or right**, viewed A→B. An even difference distributes additions/drops equally. For 2→5, one lane is added at each edge and the remaining extra lane goes to the chosen edge.
- Smooth eased lane widths and correctly positioned divider/child paths across curves and slopes. A and B remain fixed; through lanes shift laterally where required for endpoint alignment. Lane width and shoulders remain uniform per section; use consistent dimensions on the roads being joined.
- Lane counts are inferred at unambiguous aligned parent continuations. Branches, ambiguous parents and explicit user taper settings retain the chosen configuration. Traffic allocation remains configurable in the Hammer's Traffic tab.
- Minimum taper length is validated before committing new-profile transitions. The server rejects a profile edit that would move or close an existing connected child lane. Fully closed/newly opening child slots are not offered as usable ports; actual lane width determines availability.
- Old saved taper layouts retain the legacy centered behavior until explicitly edited. New side metadata round-trips with the road; lane travel-direction metadata remains available for future traffic adapters.

## Validation

| Check | Result |
| --- | --- |
| Full unit suite | **292 passed**, zero failures/errors/skips; **12 new cases** beyond the previous 280 |
| Build / distributable archive checks | Passed; resource/font/license presence, nested JTS, CRC, version, no retired UI or native QA classes |
| Dedicated NeoForge 21.1.248 + Immersive Vehicles 24.0.0 | **All 56 required GameTests passed** |
| Youer official build 920, **1.21.1-e3158632**, bundled NeoForge **21.1.252** + IV 24.0.0 | **All 56 required GameTests passed**, zero additional plugins |
| Same Youer without QA agent | Normal startup and clean shutdown passed with the final JAR |
| Native Minecraft workflow | Lane section, arrow, Japanese EditBox text, independent line edit, named preset save/load, crosswalk, Cancel, UI Undo/Redo and Hammer taper Apply passed |
| Native save/reopen + dimension change | Artwork/transition data retained; Nether isolation and Overworld resynchronization passed |
| Day/night captures | Actual native captures inspected; vanilla renderer, software OpenGL |

The server suite includes existing actual world-collision, registered-player movement-packet and IV-wrapper regressions. Server tests exercise queued paint commit, persistence, stale revision/wrong tool/nonexistent lane rejection, paint-only undo, a tool switch after acceptance, and the new queued two-way taper build/persistence/undo regression. New pure tests cover asymmetric/even taper slots, child-port availability/protection, exact paint partitions, distant-world legacy geometry regressions, new symbols, crosswalk styles, incoming-lane stop bars and retirement/migration behavior.

Native QA seeds its base road directly into the integrated server, then uses actual screens, widgets, controllers and server queues. The transition is a draft submitted through the Hammer/confirmation flow. This is focused scripted integration testing, not a human playtest or proof of constructing a full interchange by clicks. Japanese text was set through the EditBox API. The final original-source retention and production-class/archive checks are included in the packaged evidence.

A regression caught artwork entering the asphalt cache; it was moved to the separately invalidated paint cache, and an automated check now guards that separation. Two old schema-version assertions were updated for schema 12. Initial native drivers had an inaccessible rebuild call and incorrect scroll assumptions; final native runs passed after correcting the harness. One host archive was truncated and rejected by archive verification; the final serialized build passed all archive/CRC checks. Host Java process-metadata/Xvfb adapters are not shipped in the mod.

Final JAR SHA-256: **21887f18ee5a24b8d1b1324d58abfb076fd0779859aafe16008b410e7422149f**.

## Remaining limits

- **Complementary Reimagined, the exact prior screenshot worlds and the complete user mod/plugin/vehicle pack remain unverified.** The tested Youer runtime is identified separately above.
- **The known very short, steep 3D ramp shoulder/height seam remains.** This update does not replace the multi-layer junction engine. Existing crowded dashed junction guides also retain their prior behavior.
- Junction core color is neutral in this version. Advanced continuation-color routing and manually painted junction areas remain future work.
- Stop bars use contiguous incoming lanes within the chosen crossing span. Crosswalk width follows selected lane boundaries; this is not a free polygon paint editor.
- Sticker/crossing targeting uses lane/position proximity. Overlapping paint objects can be awkward to target. Menus scroll; some controls are below the initial viewport.
- Native operating-system **Japanese IME composition**, physical keyboard input and OS clipboard behavior were not tested. Committed Unicode strings and glyph rendering were tested; unsupported font glyphs produce an editor error. Full physical-input playtesting remains unverified.
- Lane width/shoulders are uniform within a transition. Direction counts may need adjustment for odd two-way tapers; review the Traffic tab and preview, especially when dropping the last lane of a direction. This does not implement traffic AI, acceleration-lane routing or a new highway interchange generator.
- Existing conservative half-block road collision remains; smooth per-triangle vehicle physics is not claimed. No new performance/FPS benchmark or speedup is claimed.
- Presets are local named files and do not automatically stamp saved stickers/crosswalks onto other roads. Undo history is session-local and bounded to 20 operations.

## Install / migration

1. Back up the world and test a copy. Stop Minecraft and the server.
2. Replace Create: Roads on **both client and server**, leaving one JAR. Use Minecraft 1.21.1 and Java 21. NeoForge target remains **21.1.248**; the exact Youer/21.1.252 runtime above was exercised.
3. Take the **new Paint Roller** from the mod's creative tab. Old inventory Roller tombstones stay inert. Aim at a lane/marking and click, or use R. Backspace/Deselect clears local editing without canceling accepted jobs.
4. Use the four paint tabs independently; scroll for more controls. Changes stay local until Apply. Undo/Redo operate through the server history.
5. For a taper, connect A/B or select a section, open Hammer → Transition, choose counts/length/side, review Traffic and the live mesh, then Apply.

Save schema is **12**, protocol **15**. Existing schemas 1–11 remain readable. Stable road/module IDs, points, existing paint/decorations and topology are retained. New paint lives under `paint.artworkV1`; retired `stencils` payloads remain ignored. New settings use `transitionSide`; absent values preserve the old layout. Derived meshes rebuild after loading. Use the pre-update backup for a downgrade: older builds do not preserve the new artwork/profile metadata. Create and IV are optional and are not bundled.

Named presets are saved at `create_roads/paint-presets/<name>.snbt` beneath the Minecraft instance directory. World painting is stored with road SavedData and synchronized by the server.

## Build / reproduce

```sh
./gradlew build --max-workers=1 -Dorg.gradle.parallel=false
./gradlew runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar
./gradlew -I tools/paint-qa/pavement.gradle runClient
./gradlew -I tools/paint-qa/pavement.gradle runClient -PqaReopen=true
```

Use gradlew.bat on Windows. Build output: `build/libs/create_roads-2.1.0-dev2.jar`. The serial options reproduce the verified build in this host; no dependency version was changed. Native QA needs an OpenGL display and creates disposable local worlds. Youer opt-in agent instructions remain under tools/youer-qa. New QA driver instructions are under tools/paint-qa. Host wrappers and external server/IV binaries are not included as runtime dependencies.

## Performance notes

Road surfaces, line/sticker paint and structural decorations retain their existing separate cached paths. New stickers/crosswalks rebuild paint buffers; changing lane surface color rebuilds the affected surface/junction colors. Paint-only operations reuse physical collision data. Preview requests are coalesced on the existing worker. Symbol masks are shared/cached for gallery and mesh generation. Colored junction partitions and detailed text add work during changed-mesh generation; no per-road ticking or per-frame road mesh rebuild is introduced. Actual large-network conversion performance remains a separate measurement task.

Current evidence: `docs/paint-update-validation`; `dev2-reproduction.log` records the intentional pre-fix failures. The first new server fixture used block-boundary positions, and its endpoint comparison correctly caught normal world-grid snapping; the fixture was corrected to use block centers before the passing final runs. Previous reports/images in source are historical. Font attribution/license: `THIRD_PARTY_NOTICES.md` and `assets/create_roads/paint2/OFL.txt`.
