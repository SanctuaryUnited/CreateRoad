# Validation record — Create: Roads 0.2.1

Recorded 2026-10-15. Minecraft 1.21.1, NeoForge **21.1.248**, JDK 21.0.12.1, Gradle 9.2.1, ModDevGradle 2.0.148 and official Mojang/NeoForm mappings. JTS Core 1.20.0 remains bundled.

## Automated checks

The release passed `clean build runGameTestServer`, without optional shader mods in the server's mods directory. **All 71 unit tests and all 13 dedicated-server GameTests passed.** The six new geometry regressions cover slope/bank normals, outward shoulder faces, upward junction/paint triangles at large coordinates, all three tunnel profiles, overpass top/underside faces and finite normals for degenerate faces. Existing persistence, permission, network, junction, collision and module regressions remain included.

Saved-data schema **3** and packet protocol **6** are unchanged. Existing 0.2.0 roads require no migration. Install the same release on clients/server for consistent files; this patch retains 0.2.0's wire format.

## Shader configuration

The official release files were used as optional development client additions, with download hashes verified against their published metadata:

| Component | Tested version |
| --- | --- |
| Minecraft / loader | 1.21.1 / NeoForge 21.1.248 |
| Iris, NeoForge | 1.8.12+mc1.21.1 |
| Sodium, NeoForge | 0.6.13+mc1.21.1 |
| Complementary Reimagined | r5.9.3, HIGH profile, default pack options |
| Graphics environment | Mesa 25.2.8 llvmpipe, OpenGL 4.5, virtual display |

Iris's NeoForge JAR identifies itself internally as `1.8.12-snapshot+mc1.21.1-local`, despite being the published 1.8.12 release file. None of these optional mods/packs are bundled or declared as required dependencies.

## Implementation

With Iris active, the renderer uses a standard entity-cutout RenderType and NEW_ENTITY BufferBuilder inputs: vertex color, a white albedo texture, UVs, overlay coordinates, sky/block light and normals. Iris extends those vertices and supplies the shader pack's own program, framebuffer and lighting. Roads, graph-junction patches and tunnel/overpass modules use the same path.

GPU buffers are keyed by the active vertex layout, rather than shader-program identity. Shadow and main programs can share compatible cached meshes without repeatedly clearing the bounded upload queue. Each draw resolves the current program. The no-pack path keeps the original lit road shader with the full vertex format: vanilla entity shaders calculate fog from raw vertex coordinates, which is unsuitable for our cached section-local vertices. The fallback calculates fog from transformed view coordinates and retains Minecraft's lightmap/night behavior.

The renderer restores enclosing OpenGL read/draw framebuffers, vertex-array/array-buffer/program bindings, texture units, shader selection and shader color after its draw. Mesh tessellation, chunk-area grouping, view culling, LOD and bounded relighting remain cached. There is no required Iris API reference on either distribution.

## Graphical checks

The original 0.2.0 build reproduced invisible roads with Complementary Reimagined enabled. The patched client was checked against the saved QA network containing five roads, a graph intersection, a curved six-lane road with an Arched tunnel, and a four-lane overpass above an independent lower road.

With the release build and the shader pack enabled, the close intersection deck, automatic arrows, white stop bars and crosswalks rendered. The curved Arched tunnel and its six-lane road rendered; the overpass showed its deck, rails and piers and cast a shadow over the lower road and ground. Midnight darkened the asphalt and paint.

Toggled shaders Off → On during the loaded world, confirming that the overpass/lower road remained visible with proper vanilla fog and then returned to pack lighting. Pressed F3+T to reload resources and confirmed that cached geometry rendered afterward. A construction ribbon/control-point guide was visible during the shader session; the draft was canceled.

A separate client session with both Iris and Sodium removed loaded the saved network and rendered the overpass/lower road in daylight and at midnight, preserving dark night lighting and normal fog. Earlier 0.2.0 module/editor/save/load checks are preserved in `docs/VALIDATION-0.2.0.md`; earlier junction checks are in `docs/VALIDATION-0.1.4.md`.

Captures: [shader day](docs/021-complementary-day.png), [shader night](docs/021-complementary-night.png), [overpass after resource reload](docs/021-complementary-overpass.png), [tunnel](docs/021-complementary-tunnel.png), [vanilla day](docs/021-vanilla-day.png), [vanilla night](docs/021-vanilla-night.png).

## Limits

These are functional checks with a software OpenGL driver, not a GPU performance benchmark or a promise that every shader pack, setting, graphics driver or rendering-mod combination works. Some distant junction surfaces showed triangular shadow aliasing in the software shader run; close surfaces/paint rendered correctly. This update fixes visibility, rather than guaranteeing pixel-perfect distant shadows. PBR textures, pack-specific materials, world-space reflection modes and all dimensions/weather combinations are not covered. The pack reports warnings for newer-Minecraft biome/custom-uniform names on Iris 1.8.12; it remains enabled in the tested Overworld scene. Do not interpret those warnings as changes supplied by Create: Roads.

No remote two-client session, traffic/vehicle integration or city-scale benchmark was performed. Existing conservative road/module collision and terrain-preservation limitations remain as described in FEATURES_AND_LIMITATIONS.md. Tunnel shells still do not modify Minecraft's world lightmap or excavate blocks; shader-pack shadows are a separate rendering effect.

Build tools, optional shader downloads, the test world and the environment-only Java executable-path agent remain outside the delivered source archive. Normal users build with JDK 21 and `./gradlew build`. Virtual-display audio/authentication errors are nonfatal in this environment.
