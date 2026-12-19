# Create: Roads — Stripe Join Fix

Internal version **0.4.0-dev1+stripe-joins.1**, Minecraft 1.21.1, Java 21, NeoForge compile target **21.1.248**. See [STRIPE_JOIN_FIX.md](STRIPE_JOIN_FIX.md) for this patch's fix, tests and limitations. Previous anchor build documentation follows.

Install `Create-Roads-0.4.0-dev1-Stripe-Join-Fix-neoforge-21.1.248.jar` on clients and server, replacing the previous JAR. Restart/reopen the world to rebuild cached geometry. **No road conversion or rebuilding is needed.** Schema 9 and protocol 12 are unchanged; new-road defaults remain 3.5-block lanes and 1.0-block shoulders per side, with 15° snapping available.

Build: `./gradlew build` with JDK 21 (Windows: `gradlew.bat build`). Output: `build/libs/create_roads-0.4.0-dev1+stripe-joins.1.jar`. The original checkpoint remains separate.

---

# Create: Roads 0.4.0-dev1 — Anchor system

**Start here:** [Anchor workflow, installation, conversion and limitations](ANCHOR_REWRITE.md). New defaults: **3.5-block lanes / 1.0-block shoulders**. **15° yaw snapping** is available. Both client and server must use protocol 12.

Install `Create-Roads-0.4.0-dev1-Anchors-neoforge-21.1.248.jar` on the client and server, replacing the previous Create: Roads JAR. Back up your world before optional legacy conversion. Java 21 / Minecraft 1.21.1 are required; NeoForge 21.1.248 is the compile target. This build was also tested on Youer e3158632 with bundled NeoForge 21.1.252.

Build: `./gradlew build` (Windows: `gradlew.bat build`). Output: `build/libs/create_roads-0.4.0-dev1+anchors.1.jar`. Server tests: `./gradlew runGameTestServer`. Optional IV tests: append `-PivTestJar=/absolute/path/to/IV.jar`. First build requires internet access. See [test results](ANCHOR_TEST_RESULTS.md) and [server compatibility](SERVER_COMPATIBILITY.md) for scope.

The previous 0.3.0 documentation is retained below as history; use the anchor guide for this build.

---

# Dedicated-server collision patch

Fixes a confirmed mismatch between overlay entity movement and world collision queries used by server movement-packet validation. Slopes, solid barriers and steel guardrails now participate in the common world collision path; road support also counts for floating-player checks. See [SERVER_COLLISION_FIX.md](SERVER_COLLISION_FIX.md) for reproduction, checks and limitations, and [SERVER_COMPATIBILITY.md](SERVER_COMPATIBILITY.md) for the Youer target.

Install the same Server-Collision-Fix JAR on clients and server, then fully restart them. Existing road data needs no conversion.

# Tunnel exit shell hotfix

Tunnel exits now retain their selected profile and cut lined openings through the actual shell. The oversized junction box and flat chamber roof are no longer generated. See [TUNNEL_EXIT_FIX.md](TUNNEL_EXIT_FIX.md) for behavior, tests and limitations. Existing worlds rebuild geometry on reload; no conversion is needed.

# Ramp decoration hotfix

Fixed parent decoration presets appearing to turn into floating barriers after adding on/off ramps. Guardrails retain their posts, style, side and range; roadside fixtures remain on unaffected exterior edges. See [RAMP_DECORATION_FIX.md](RAMP_DECORATION_FIX.md) for the cause, tests and installation. Reopen the world to rebuild existing geometry; no repaint or conversion is required.

# Decoration and lighting checkpoint

The Paint Roller now owns roadside attachments, tunnels, overpasses and interior lighting. See [DECOR_LIGHTING_REPORT.md](DECOR_LIGHTING_REPORT.md) for the new controls, verification and limitations.

## Using the new gallery

1. Hold the Paint Roller and press **R**, then **Decorations**. With a road selected, this edits that road. With an active construction draft, it stages attachments for that draft. With neither, it configures new-road defaults for the current game session.
2. Choose **Roadside**, **Tunnel / Overpass**, or **Tunnel lights**. Each roadside/light card has independent **← Left** and **Right →** buttons. Both enabled places both sides; neither removes that gallery attachment. Sides follow spline forward direction, independent of traffic.
3. Select styles, spacing, height or brightness. Enable a tunnel before adding interior lights. Tunnel and overpass profile/span/support controls have moved here from the spline tool.
4. **Apply to road** commits one validated attachment transaction. **Apply to draft** waits until you finish the spline. **Cancel** discards staged changes.
5. **Edit individual sections / gaps** retains the existing manual section editor for guardrails, barriers and bollards. Apply full-road gallery changes before entering it.

Streetlight styles: LED, curved arm and lantern. Interior styles: wall strips, industrial bulkheads and ceiling strips; each interior style has its own side buttons. Lights emit real vanilla block light and remain on at all times. Fixtures follow curves, slopes and bank angles, and skip junction openings.

Previous Phase 2 checkpoint

This separate checkpoint adds independent marking sets, a visual stencil gallery, expanded Japanese lettering and manually editable roadside sections. See [PHASE2_REPORT.md](PHASE2_REPORT.md) for controls, scope and limits. The Multiselection Wand remains Phase 3 in [UPDATE_PLAN.md](UPDATE_PLAN.md).

Select a built road with **Shift + right click** using the Road Spline Tool. Open its settings → **Details → Lane group → Merge / Split**. Choose flow, end lane count and taper length. **Preview in world** creates an editable draft: Enter applies it; Esc cancels it. Without a selected road, these settings configure future construction. The taper occupies the final configured distance of the drawn spline (or the full length of a shorter road).

**Details → Traffic** switches one-way/two-way flow and reverses one-way travel. **Merge / Split → On / off ramp settings** configures a selected parent or an existing ramp. Existing connected anchors remain protected; a change that would move a child-lane attachment is rejected until the ramp is repositioned or disconnected.

Use [MIGRATION.md](MIGRATION.md) for installation/world compatibility, [PERFORMANCE.md](PERFORMANCE.md) for timing evidence, and [VALIDATION.md](VALIDATION.md) for what was actually tested.

# Create: Roads 0.3.0-dev2 — junctions, ramps and paint

A standalone Minecraft **1.21.1 / NeoForge 21.1.248 / Java 21** development mod. Create, Traffic Simulator, Immersive Vehicles, Iris and Sodium are optional; none is required or bundled. Roads are editable smooth spline overlays. They do not replace blocks or excavate terrain.

## Installation and building

Replace your previous Create: Roads JAR with **Create-Roads-0.3.0-dev2-Server-Collision-Fix-neoforge-21.1.248.jar** on the client and server. Keep one version installed and back up the development world. All players need this version: packet protocol **11** requires this decoration/lighting checkpoint on both ends. Save schema **8** reads schemas 1–7; use a world backup when downgrading.

The project uses the official NeoForge ModDevGradle MDK, ModDevGradle 2.0.148, Gradle 9.2.1, NeoForm 1.21.1-20240808.144430 and official Mojang mappings. JTS Core 1.20.0 is bundled for polygon operations. No Create/Traffic Simulator APIs are used.

With JDK 21 on PATH/JAVA_HOME:

```sh
./gradlew build
./gradlew runGameTestServer
./gradlew runClient
./gradlew runServer
```

Windows: `gradlew.bat`. Unix: `chmod +x gradlew` if needed. The first build needs internet access. Outputs: `build/libs/create_roads-0.3.0-dev2+server-collision.1.jar` and sources JAR. `runServer` uses normal Minecraft EULA setup. `./gradlew test` runs the supported NeoForge unit-test launch. See VALIDATION.md for executed checks and limitations.

## Road tool and snapping

Enter Creative mode and take the **Road Spline Tool** and **Paint Roller** from the Create: Roads creative tab. Commands: `/give @s create_roads:road_spline_tool` and `/give @s create_roads:paint_roller`.

- Road Tool right click: place control points; **Enter**: submit construction/edit; **Backspace**: cancel an unsent draft; **Z**: remove a draft point.
- **Shift + right click**: select the visible road; **R**: native Road Workshop; **V**: move control points; **X**: extend; **B**: branch; **H**: rotate tangent; **Page Up/Down**: placement elevation.
- Workshop **Delete road…** confirms deletion. Connected roads remain, with junction references cleaned up.
- **K** cycles roads intersected by your view ray, including vertically aligned decks. The chosen deck also becomes the preferred paint/placement target while your view still intersects it.
- All tool shortcuts are rebindable in Minecraft Controls.

Horizontal grid choices: 1 (default), 2, 4, 8, 0.5 blocks and Free. Every horizontal grid shares world origin **X/Z = 0.5**; 1-block points are block centers. Vertical grid: 1, 0.5 or Free, origin Y=0. Yaw: 45° default, 90°, 15° or Free. Snapping moves control points and tangent headings, never every mesh vertex. Minecraft headings: 0 south, 90 west, 180 north, 270 east. Surface offset is 1/16 block above the spline. Placement elevation does not move an existing road; edit its points instead.

1/2/4/6/8 lanes, width, shoulders, asphalt/concrete/dirt, markings, elevation and banking metadata are supported. Two-lane and larger roads now have one center parent and stable lane children. Parent control points generate the shared deck; children do not duplicate pavement.

## Connections, junctions and stacked roads

With **Connect: On**, new/moved points join editable roads within 1.5 horizontal / 0.6 vertical blocks. Same-height crossings between points also create explicit graph intersections. Different-height crossings and vertically aligned roads remain independent. Connect Off keeps crossings independent; B still makes explicit branches.

Shared junction pavement trims connected road ribbons. **Tunnel shells, overpass barriers and solid ground barriers now clip against that footprint and follow exposed exterior edges**, leaving connected mouths and the center clear in rendering and collision. This applies to graph-connected T, Y, fork and crossing shapes, not arbitrary visual overlaps. Existing junctions regenerate under the new rules when loaded; no manual road recreation is needed for the boundary fix.

Paint Roller → R → Decorations → **Tunnel / Overpass** adds an underside deck and terrain-measured piers. It does not generate decorative rails. Use **Paint Roller → Decorations** to place independent guardrail, barrier and bollard sections with Left/Right/Both choices in spline-forward coordinates. Supports are omitted where a column would intersect another indexed road/structure; this allows stacked decks without posts through lower lanes. It does not create engineered cantilevers or relocate supports automatically.

Paint Roller → R → Decorations → **Tunnel / Overpass** offers Box/Arched/Circular profiles, height and span. Junction roofs can be Enclosed or Open. Connected tunnel shells retain their selected profiles and join directly. Roads without tunnel attachments only cut an exit aperture through the existing shell; they do not inherit a tunnel chamber. Any participating tunnel set Open opens the vaulted roof inside the existing junction footprint. Shells do not excavate blocks. Add interior fixtures through the separate **Tunnel lights** tab; no lights are automatically added by enabling a shell.

Dotted junction guides favor through lanes to avoid displaying every possible turning trajectory. Fork-only exits can receive curved guides. Ramp junctions receive chevron treatment where the paved separation footprint permits it, without automatic crosswalks/stop bars/turn arrows. The paint gallery can disable guides or chevrons per road. Ordinary arrows, white stop lines and crosswalks remain separately switchable under Details → Paint.

Clearance warnings are advisory, based on sampled deck separation; they do not forbid close stacking. K selection can target a lower deck through the upper one. No automatic connection is created solely because roads have the same X/Z alignment.

## Child branches and on/off ramps

Select the parent road, then **R → Details → Lane group**:

- Choose a child lane and **Branch from child**. Choose the grid-aligned anchor, draw the branch and press Enter. The graph stores the parent lane reference and exact parent parameter; parent control points remain unchanged.
- **Merge / Split… → On / off ramp settings** opens the merge-first module screen. Choose direction, outer child lane, 8–64-block taper in 8-block steps, 5°–45° departure handle in 5° steps, and merging into that lane or adding a parallel auxiliary section.
- **Position merge in world**, hover the selected parent lane and inspect the seed preview. Right click locks the merge. Draw the remaining ramp outward and Enter commits it. Ramp presets use explicit curve-following headings and departure angles; positions keep your grid. Subsequent ramp drawing starts in free yaw and can be configured in the normal settings. On-ramps store reverse one-way travel, so drawing outward does not reverse traffic flow.
- To edit an existing ramp merge, select its ramp road and reopen **Merge / Split… → On / off ramp settings**. Apply merge settings rebuilds the initial section at the stored anchor. Reposition existing merge lets you choose a new highway parameter, lock it and press Enter. The remaining ramp points, road ID, paint and junction ID are retained.

Merge reconfiguration currently requires the ramp to have only its parent junction. Disconnect other ramp junctions before rebuilding the merge. Moving a merge far from its remaining points may violate normal segment limits; the server rejects that edit atomically. Normal V/X point editing remains available while connected attachment positions stay fixed. Width/lane changes that move an attached child lane are rejected. Ramps are spline connectors with module metadata and generated paint, not a full interchange/traffic simulation.

## Paint Roller

Hold the roller, aim at a road and press **R**. **K** cycles stacked decks. Surface coloring, stencil placement and independent marking edits are staged: **Apply** saves; **Cancel/Esc** discards the transaction.

- **Surface:** sixteen swatches tint asphalt/shoulders with adjustable strength; restore material colors removes tint. Lighting and the base material remain effective.
- **Lane markings:** independent Left edge, Right edge, Median and Divider sets. Hover highlights the entire set; left click opens its editor. In marking mode, Shift-left toggles multiple sets on the same road; the editor also has Select all/Clear. Choose solid/dashed/double/mixed/none, RGB color, stripe width, dash/gap lengths, spacing, pair reversal and visibility. A batch property edit keeps every other property independent.
- **Stencils:** scrollable actual thumbnails, categories and search. Straight, left, right, straight+left/right, STOP, stop bars, crosswalks, chevrons, vertical text and horizontal complete numbers are separate entries. Type a whole number such as `2026`; arrows are not combined with it. Choose one of 16 colors, scale, reversal, rotation, position and character spacing; save local brush presets.
- **Japanese:** licensed glyph coverage expands to the Noto CJK JP cmap, including kanji, kana and punctuation. Native Unicode/clipboard input is supported. Limit: 32 codepoints per text stencil, 16 numeric digits and 96 stencils per road, with a server geometry budget. Native IME composition is **not verified**; unsupported glyphs are rejected.
- **Placement:** Place in world arms the brush. Right click the previewed lane position to open a confirmation editor, then Apply. Left click near a custom stencil to edit/delete it. A boundary directly under the cursor takes selection precedence. Grid choices are 0.5/1/2/4 metres or Free; stencils retain lane/curve/bank/elevation references and align with travel.
- **Decorations:** Guardrail (steel rail/posts), Barrier (solid concrete) and Roadside (bollards). Add multiple sections with left/right/both sides, precise start/end/length, move, shorten/extend, split, gaps, color and deletion. Up to 64 sections per road. These use independent meshes and server collision; editing them retains asphalt geometry.

Junction-guide and ramp-chevron switches remain on the Surface page. Existing automatic arrows/stop lines/crosswalks remain controlled under Road Details. They are not individually selectable records. With no road selected, Surface/Markings Apply configures future roads. Painting and decoration editing are separate transactions; apply paint changes before switching editors to retain them.

## Background traffic conversion

New settings default to **Right-hand traffic**. Older saved roads without a traffic-side field retain Left-hand traffic until explicitly converted.

Open **R → Details → Traffic**, choose Right/Left and a **16/32/64/128-block radius**, then **Convert nearby splines**. Whole roads whose centerlines touch the fixed starting 3D radius are selected. Own roads are eligible; permission-level-2 operators can convert other owners' roads.

The server runs the conversion in the background in batches of up to eight roads. **Apply, closing the menu, or switching items no longer cancels it.** A separate ordinary edit can queue behind conversion. Metadata-only Apply can rebase after conversion revisions when its control points are unchanged. A HUD progress toggle and reopening the menu expose status. **Cancel conversion** explicitly stops remaining work and keeps completed batches. A world/dimension exit or server shutdown ends pending work; jobs are not persisted for restart/resume.

Requests/replies have operation IDs so a conversion result cannot clear an unrelated pending edit. Position and desired traffic side are fixed for the running job. Changing menu settings does not change that job. Road IDs, points, lane-child IDs, paint, modules and graph attachments are retained.

## Performance, collision and optional IV

Normal network edits prepare geometry, connection search and collision snapshots in bounded background workers, with authoritative atomic publication. Clients coalesce obsolete geometry work and retain old meshes until replacements are ready. Road/junction/module/light uploads share the existing soft 2 ms / 2,048-quad frame budget, with sections of at most 512 quads. Junction shell clipping uses a prepared cached mask, not a newly buffered polygon per face.

Collision is real, server-authoritative and indexed by sectors. Road decks use a **0.5-block approximation**, not mathematically smooth contact. Shell walls/ceilings/barriers use conservative small face bounds. There are no ticking road block entities. Terrain is left intact.

Optional **Immersive Vehicles 24.0.0 for 1.21.1** collision query support is retained. To run the actual-IV tests with your local JAR:

```sh
./gradlew build runGameTestServer -PivTestJar="/absolute/path/Immersive Vehicles-1.21.1-24.0.0.jar"
```

Full vehicle-pack driving/suspension/network prediction remains unverified. IV is not a normal build dependency. Traffic Simulator compatibility is not claimed. See FEATURES_AND_LIMITATIONS.md, IV_COLLISION_PATCH_NOTES.md and VALIDATION.md for boundaries and executed checks.

Actual captures are in docs/: Paint gallery, stencil editor/preview, ramp menu, stacked junction and tunnel interior. Historical 0.2.x documentation remains there for reference.
