# Create: Roads 3.0.0-dev1 — experimental hybrid checkpoint

Minecraft 1.21.1 · Java 21 · NeoForge 21.1.248. Continues 2.3.1-dev4; it is **not the completed 3.0 overhaul**. Read HYBRID_3_STATUS.md before installing. Historical documents and screenshots describe earlier versions unless explicitly dated as 3.0 evidence.

## Install safely

1. Back up the entire world and configs. Test a copy first: 3.0 adds block registries that older JARs cannot read.
2. Remove the previous Roads JAR; put Create-Roads-3.0.0-dev1.jar in `mods` on both client and server. Use matching versions (protocol 20).
3. Use Minecraft 1.21.1, Java 21, NeoForge 21.1.248. Create and Immersive Vehicles remain optional; Lithium is not required and the previously reported collision conflict has not been repaired here.
4. Existing spline data remains schema 16. New section/adapter metadata uses separate per-dimension SavedData `create_roads_hybrid` v1. Existing custom paint values are preserved. Uncustomized spline asphalt/concrete now use Gray/Light Gray dye defaults.
5. To roll back, restore the backup as well as the old JAR. Do not open a newly modified 3.0 world with 2.x and expect new blocks to survive.

## Try the hybrid tools

- **Road Blocks tab:** place asphalt, concrete, shoulders, sidewalks, curbs or medians. These are actual full cubes, with independently removable thin marking blocks above them.
- **Dyes:** right-click a modular road tile for surface color; sneak-right-click for its marking. A marking is one color, distinct from its underlying surface. Standard block state saving/networking carries the colors.
- **Road Prefab Tool:** right-click terrain to configure a straight, T, four-way or parking section; set lanes (1–10), length, traffic, material, colors and optional components. Preview then right-click to place; Backspace/attack cancels the ghost, R reopens settings, Z requests undo while previewing. The screen also offers Place, Undo and Cancel job.
- The placement volume must be air, including marking space. No automatic excavation or terrain replacement. Choose the top of the intended supporting terrain; a full road block is one block tall. Survival requires each planned road/marking item plus dyes for nondefault colors; Creative is free.
- Placement continues after the menu closes. Jobs process a bounded number of cells per tick; undo has eight operations of in-memory history per player. Changed/protected cells are preserved. Neither history nor unfinished construction is crash durable.
- **Paint Roller:** aim at a modular tile to open its new channel/color/material/marking controls. Choose connected-family paint, eyedropper, copy/paste channel or remove marking. The retained spline Roller remains available when aiming at splines. Apply affects the chosen channel; Cancel discards staged choices.
- **Rendering preferences:** open the Prefab screen for Voxel geometry (default on), detail .25/.5/1, LOD and road distance. Settings and named prefab presets are saved to `config/create_roads-hybrid.json`. Copy/paste prefab SNBT through the screen clipboard controls.
- **Adapter (Creative):** place a straight prefab without median/sidewalks. Match its lane count and total width to a nearby spline endpoint (1–32 blocks); click its facing end with the Prefab Tool and choose Connect spline. A real spline span is queued and a static connection port is stored. Only matched widths are supported; no automatic lane taper.
- **Road Map:** right-click a start road, then a destination. The server finds a route on captured loaded modular tiles and connected spline topology; the client shows a blue guide. Attack clears it. Re-select endpoints after edits; there is no automatic reroute or autonomous vehicle driver.
- Existing Hammer, Wand, Axe, parent/subanchors, parking, ramps, tunnels, bridges, collision and spline paint systems are retained.

## Build and test

With Java 21 available:

```sh
./gradlew build
./gradlew runGameTestServer
./gradlew runClient
```

Windows: `gradlew.bat`. Gradle wrapper 9.2.1 and NeoForge ModDev 2.0.148 are retained. Build output is `build/libs/create_roads-3.0.0-dev1.jar`; the delivered copy has a readable Create-Roads name. Production dependencies retain JTS 1.20.0 through Jar-in-Jar. No new Create/IV/Lithium dependency is bundled. Internet access is needed for initial Gradle/Minecraft downloads. Optional local runtime tests: `-PcreateTestJar=/absolute/Create.jar` and `-PivTestJar=/absolute/IV.jar`.

See HYBRID_3_STATUS.md for the exact implementation gaps, TEST_RESULTS_3.0.0-dev1.md for actual test evidence, and CHANGELOG.md for changes. Old README retained as README-2.3.1-dev4.md.
