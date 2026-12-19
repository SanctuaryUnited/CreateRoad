# Phase 3 workflow — 2.3.0-dev1

## Installation and migration

1. Back up the world and existing mod JAR.
2. Replace the previous Create: Roads JAR on the server and every client with `Create-Roads-2.3.0-dev1.jar`. Keep only one version.
3. Use Minecraft 1.21.1 and Java 21. The build target remains NeoForge 21.1.248. See the current test report for exact Youer coverage.
4. Open a copy of an existing world and check roads, parking and paint before continuing your main build.

Save schema 15 keeps the existing road/module IDs and accepts schema 14 and earlier supported saves. Legacy bridge modules without `deckExtra` retain a zero-extension footprint. Applying the new overpass defaults explicitly adds 2 blocks per edge. Streetlight legacy LED/lantern variants continue to render. Protocol 18 prevents mixed protocol clients/server. Downgrading after saving new module settings is unsupported; restore your backup. No terrain excavation or mass clearing is performed.

## Decoration Roller

Select a lane using the current Paint Roller, open **Decorations → Open Decoration Roller**. The paint draft is retained while entering this editor. Apply commits that staged paint and the decoration draft together; Cancel returns to the paint editor.

- **Gallery:** concrete barrier; wood-post and steel-post guardrails; single-arm, double-arm and curved-arm lights; wide overpass deck. Icons open their section properties. Left/right arrows independently toggle the matching section; both can be on. Existing authored attachments are also listed.
- **Section:** choose the section, side, start/end in blocks or total length. `Move by / blocks` plus **Move section** shifts the entire span. Numeric controls support fractional distances.
- **Pick Point A → Point B:** click A on the selected road, aim toward B and inspect the live geometry, then click B to return to review. The station grid defaults to 1 block and is adjustable from 0.25 to 8. Backspace returns to review without a server edit. Apply remains the only commit. K uses the existing stacked-deck selection.
- B can lie on another genuinely connected road. The shortest arc-distance route is previewed; at most 16 road sections per operation. Physical sides are reversed when the next spline is authored in the opposite direction. This is a shortest-route tool, not a click-to-choose every junction-turn tool.
- **Split** divides a rail/barrier/light span into independent identities. **Create gap** splits with a chosen opening centered at the split position. Delete affects the selected authored section only.
- **Apply** queues a server-authoritative edit. Closing the menu or changing tools after submission does not cancel it. The existing Roller Undo/Redo history handles the complete operation.

A route initially copies one style to its road sections. After returning to the editor, each road's section remains independently editable; current-road numeric edits do not silently change all other route segments. To edit another segment, reopen the Roller on that road. Canceling a partially chosen route changes no saved road.

## Overpasses

Add an overpass, then use **Structure**. Set extra deck width per edge, slab thickness, support width and spacing. New decks add 2 blocks per edge outside the road's existing shoulders. This is structural deck space, not new traffic lanes. It follows lane-count transitions, curvature, bank and elevation.

**AUTO / solid bottom** searches down through air/water for a solid upward face. Water does not count as a foundation. Piers use synchronized, server-measured bases and stop below the slab. **MANUAL / length** uses the entered length. Both modes skip columns occupied by terrain/other road structures and do not alter blocks. Foundations cannot extend below the world's lower build bound.

Only loaded chunks are measured; no chunk force-loading is introduced. Missing/obstructed columns are omitted. New live previews sample at most eight candidate support columns, and may show a deck with no supports if those samples lack a loaded foundation. Server Apply checks the whole section, eight candidate columns per tick. Load the affected chunks and re-Apply if missing supports need measuring later. Terrain changes do not automatically rebuild every bridge.

One tunnel and one overpass span per road remain supported by the existing attachment model. For multiple disjoint overpass spans, use separate anchor-to-anchor road sections. Use spacing sufficient to keep at most 256 piers per road module; excessive requests are rejected without committing. Deck extra width is 0–16 blocks per side, thickness 0.2–4 and support width 0.25–4. Support length starts at 1; the world height bounds supply the practical limit.

## Streetlights and collision

The three new gallery variants are single-arm, double-arm and curved-arm. Height starts at 1 block; there is no 12-block cap or arbitrary UI ceiling below the world's build limit. Side, fixture spacing and brightness can be adjusted. New poles use deck-relative positions when an overpass covers their station. The base sits fully within that deck, including a narrow saved deck.

Fixture bodies, rails, barriers, deck wings and piers feed the same authoritative world collision index used by existing road/player collision. Lights create reference-counted vanilla light nodes without replacing occupied blocks. Vanilla block-light propagation still applies: a very tall lamp will not cast infinite-distance light to the road.

Matching authored styles may join along connected rounded junction exteriors. Ramp mouths and drivable interiors remain open. Different styles, absent decorations and roads with no actual junction are not joined merely because they are near. Structural overpass generation never automatically adds decorative guardrails. Use explicit authored sections.

## Build and tests

With Java 21 selected:

```sh
./gradlew build
./gradlew runGameTestServer
```

Build output: `build/libs/create_roads-2.3.0-dev1.jar`. The full JAR includes the existing embedded JTS 1.20.0, font license and resources. Create and Immersive Vehicles remain optional; neither is bundled. The first build requires normal Gradle/NeoForge/Minecraft dependency access.

## Scope and remaining work

This update does not implement the tunnel visual revamp, new tunnel lighting styles, automated traffic, racing, Create timers, new parking shapes or native IV certification. Existing features stay in place. Dedicated-server tests and unit tests do not establish visual quality under Complementary Reimagined or real-client network behavior. See the release report for exact current results.

Complex acute/short steep ramps still need client inspection; the inherited short steep ramp height/shoulder seam is not claimed fixed. Support footings are rectangular columns, not engineered pile caps or custom cross-braces. Collision uses conservative cached boxes, so oblique rails can have a slightly wider effective hitbox. Very dense lights or large decorated networks still consume geometry and collision memory; no FPS guarantee is made.
