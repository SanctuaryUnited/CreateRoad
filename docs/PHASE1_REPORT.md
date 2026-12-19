# Create: Roads 0.3.0-dev2 — Phase 1

Minecraft 1.21.1 · NeoForge 21.1.248 · Java 21.

This is a separate, playable Phase 1 development build based on the existing dev1 project. The original project/archive was preserved.

## Implemented

- Faster junction clipping/paint draping and structural mesh reuse for traffic/paint changes.
- Correct 16-block GPU origins, adjacent pavement/shoulder faces and stable asphalt color to address known precision/overlap/LOD-band causes of flickering.
- Persisted, reversible one-way 1/2/4/6/8-lane flow and direction indicators.
- Smooth end lane-count profiles, including 2→4, 4→6, 6→4 and 8→6, with matching pavement, collision, shell widths and selection.
- Functional Merge / Split Workshop with staged settings, world preview, Cancel and authoritative Apply.
- Curve/slope-aware ramp seeds, auxiliary approach sections, 8–64-block merge lengths and 5–45-degree departure handles. Grid snapping no longer overrides explicit ramp angles.
- Partial-span tunnel-junction clipping, corresponding-arm/elevation filtering and exterior-boundary walls; connected driving space stays clear in tested fixtures.
- Schema 6 migration reads older road data; packet protocol 9 requires matching client/server builds.

## Verified

- Clean compilation and packaging.
- **116 unit tests**, zero failures.
- **25 dedicated-server GameTests**, standalone and again with actual IV 24.0.0 loaded.
- Native Minecraft client with vanilla rendering and Iris 1.8.12 / Sodium 0.6.13 / Complementary Reimagined r5.9.3.
- Real Merge / Split screen preview, cancel and Apply through the server queue; GPU publication and widened-edge selection.
- JAR inspection confirms temporary QA classes, external client mods and IV are not bundled. Existing JTS is bundled as before.

## Performance

Complete highway CPU mesh fixture: **1409.0 ms → 794.6 ms (43.6% less time)**. Connected pavement mesh component: **500.4 → 50.9 ms**. These are warmed deterministic CPU fixtures, not FPS or full server-operation latency measurements. Fresh junction generation remains costly and was not consistently faster. Full methodology, component results and raw logs are in PERFORMANCE.md and docs/performance/ in the source ZIP.

## Install / build

Back up the world. Remove the previous Create: Roads JAR, then put `Create-Roads-0.3.0-dev2-neoforge-21.1.248.jar` in the client and server mods folders. Use one Create: Roads version. Create and Traffic Simulator are not required; IV remains optional. Older worlds load without manual conversion. Restore the backup if downgrading after using new profile data.

Source build: install Java 21, then `./gradlew build` (Windows: `gradlew.bat build`). Unix users may need `chmod +x gradlew`. Test with `./gradlew runGameTestServer`. Standard output is `build/libs/create_roads-0.3.0-dev2.jar`.

Select a road with Shift + right click using the Road Spline Tool. Open settings → Details → Lane group → Merge / Split. Traffic controls also appear under Details → Traffic. Preview uses an editable world draft: Enter applies; Esc cancels.

## Remaining limits / next phases

This is **Phase 1**, not the complete seven-section feature list. Tapers currently occupy the final stretch of a centered parent spline; there is no arbitrary mid-road topology split command or separate left/right widening policy. Ramps remain single-lane. Collision remains a half-block deck approximation with conservative shell boxes. Existing explicit overpass modules retain legacy automatic decorative rails until Phase 2.

Phase 2 adds independent marking sets, visual stencil/Japanese text improvements and individually editable manual roadside decoration. Phase 3 adds the **Multiselection Wand**, spline groups, **Save / Load / Delete / Export / Import**, group transformations/undo and multi-deck highway tools. These future functions are documented, not represented as implemented.

Native checks used a software GPU and an isolated fixture, not the user's populated modpack. Not every temporal flicker, shader reload/toggle case, complex interchange or actual IV vehicle-pack driving behavior is certified. See FEATURES_AND_LIMITATIONS.md for the full status and CHANGELOG.md for details.
