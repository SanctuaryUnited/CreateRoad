# Create: Roads — 2.0.1-phase1

Minecraft 1.21.1 · Java 21 · **NeoForge 21.1.248**. Selective Phase 1 update from 2.0.0-dev1; Create and IV remain optional. See PHASE1_SCOPE.md and PHASE1_TEST_RESULTS.md for actual implementation, tests and limitations.

## Install and world migration

Back up the world first. Replace the old Create: Roads JAR on **both client and server** with `Create-Roads-2.0.1-Phase1-neoforge-21.1.248.jar`; keep one mod JAR and restart. Matching protocol-14 builds are required.

Existing schema 1–10 roads load without manual conversion. **Placed lane stickers are intentionally removed** when each dimension's network loads; all other saved spline points, lane-line settings, colors, traffic configuration and decoration modules are retained. Migration writes schema 11 and a completion marker. Old blueprints cannot restore retired stickers. Existing automatic junction marking settings are preserved separately from placed sticker data.

Parents save UUIDs under a dedicated key. Old lost identities are repaired only from a unique owned road reference at that position; ambiguous matches are not guessed. The legacy Roller registry ID is inert for save compatibility and absent from creative. Carried old rollers are removed at login; old container stacks have no editing behavior. The replacement Roller is a later phase.

To downgrade after migration, restore the backup. An older JAR cannot recover deleted sticker placements.

## Hammer workflow

1. Place parent Road Anchors while facing the desired reference heading; placement snaps to 15 degrees.
2. Hold the Road Hammer and click a parent or a visible lane child.
3. Click its destination parent/child. Reuse occupied anchors normally: A→B, A→C, A→D, then B→E. No Branch Mode is needed.
4. Review the green preview in the Hammer. Shape exposes independent start/end tangent adjustments, slope tension and approach controls. New segment shaping preserves previously connected sections.
5. Apply opens the existing vegetation/build confirmation. Cancel preserves the world; grass/flowers require explicit clearing approval. Terrain, trees, crops and ferns stay.

Physical parents use a 96-block targeting ray, matching virtual-port targeting. Solid blocks occlude the physical ray. Connections span at most 128 blocks; use intermediate parents for longer roads. Children are derived lane ports, not ticking block entities. Coarse grids that exceed lane attachment tolerance produce a clear error; choose finer snapping.

Aim at an existing section and press **R**, or Shift-right-click it, to edit. Delete is available in the menu or its configurable key binding; Z/Y undo/redo and Backspace cancel remain. Tool controls are inside menus/context help rather than inventory hover tips.

**Copy Road Settings** captures construction values without geometry, identities, paint or decorations. They become the next construction preset; **Use Copied Settings** stages them in an editor. Existing roads change only after Apply. Wand duplication remains the way to copy actual road geometry.

The Wand retains multi-selection, clipboard, blueprints and transformations with **light-blue** targeting. The Axe retains 15-degree rotation/reset/undo. The Paint Roller and old sticker menus/assets are retired in this phase. Existing decorations remain; their overhaul and the new Roller follow user review.

## Build and tests

```sh
./gradlew build
./gradlew runGameTestServer
./gradlew runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar
./gradlew -I tools/native-qa/phase1.gradle runClient
./gradlew -I tools/native-qa/phase1.gradle runClient -PqaReopen=true
```

Use `gradlew.bat` on Windows. First build downloads dependencies/assets. Output: build/libs/create_roads-2.0.1-phase1.jar. Opt-in QA drivers are excluded from all distributed archives.

Current validation: **204 unit tests**, **52 required NeoForge+IV GameTests**, **52 required exact Youer+IV GameTests**, native workflows and actual saved-world reopen. Shader/full-pack/long-session checks remain unverified. Screenshots and the interchange are developer review evidence, not final approval of every junction shape. Older documentation is retained as history; use the Phase 1 reports for this version.
