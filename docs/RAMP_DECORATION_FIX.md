# Create: Roads — Ramp Decoration Hotfix

Minecraft 1.21.1 · NeoForge 21.1.248 · Java 21 · 0.3.0-dev2

## What caused the bug

Adding a ramp created a large junction influence area. The decoration generator clipped the parent road's original guardrail, barrier and bollard meshes against that entire area. It then regenerated guardrails/barriers as generic junction-boundary prisms. Steel rails lost their support posts, styles could spill onto an undecorated branch, and discrete roadside fixtures disappeared. Streetlights were also suppressed by a road-center test covering the whole merge region.

The reproduced bug did **not** delete the saved preset: its module IDs and parameters survived. The generated geometry made the preset appear to be replaced.

## The fix

- Retain each decoration section's original spline geometry, posts, style, color, physical side and start/end range.
- Cut openings only where another connected road overlaps the section at the relevant elevation. Keep the opposite exterior edge intact.
- Prevent the generic junction wall generator from producing replacement decoration beams. Tunnel shells and overpass structure still use their existing junction-boundary behavior.
- Keep parent decorations attached to the parent spline. An undecorated ramp does not inherit or grow new barrier sections.
- Test a streetlight's actual pole position against connected pavement, rather than suppressing all lights whose road center falls within the junction area.
- Reuse prepared clipping shapes per junction road profile instead of buffering the same footprint for every mesh strip.
- Regenerate matching collision from the retained/clipped faces. The ramp mouth remains open physically.

## Verified behavior

The regression fixture was run against the previous build first: **3 of 4 tests failed**, reproducing missing posts/bollards and decoration migration onto the ramp. The persistence/identity test passed, confirming a geometry replacement rather than preset deletion.

With the fix:

- **152 automated tests pass**, including 7 ramp-decoration tests covering off-ramps, on-ramps, steel support posts, exterior bollards and streetlights, no propagation onto the branch, an open collision gap at the ramp mouth, curved/sloped/banked manual sections and saved preset identity.
- **All 35 required dedicated-server GameTests pass.** Existing construction, paint, lighting, ramps, junctions, collision and conversion tests remain intact.
- A real Minecraft client/server fixture creates a road with its preset, adds an off-ramp, reconfigures it into an on-ramp, then deletes it. It checks exact preset IDs/parameters, retained posts and exterior lights, absence of migrated parent rails and restoration of the original decoration/light geometry after deleting the ramp.
- Native checks run with vanilla rendering and with **Iris 1.8.12 / Sodium 0.6.13 / Complementary Reimagined r5.9.3**. The shader check requires the actual Iris rendering pipeline; screenshots are included.
- The production JAR is audited to exclude native QA classes and host build helpers.

This hotfix targets decoration replacement around ramps. It does not redesign intersection pavement markings, add new decoration presets, change traffic logic or claim compatibility with every shader/modpack setting. Separate vehicle-pack driving and a remote multiplayer session were not retested.

## Installation and existing worlds

Replace the previous Create: Roads JAR with `Create-Roads-0.3.0-dev2-Ramp-Decor-Fix-neoforge-21.1.248.jar` on both the client and server. Keep one Create: Roads JAR installed. Reopen the world so cached junction/decorative geometry rebuilds.

Save schema **8** and packet protocol **11** are unchanged. No road conversion or repaint operation is required for saved presets affected by this rendering bug. Existing road/module IDs and attachment parameters are preserved. Keep a development-world backup, as usual.

## Building and reproducing

With Java 21:

```sh
./gradlew clean build
./gradlew runGameTestServer
./gradlew test --tests dev.jonny.createroads.RampDecorationTest
```

On an X11/OpenGL desktop, the opt-in native regression fixture creates a fresh QA world:

```sh
./gradlew -I tools/native-qa/ramp-decoration.gradle -PqaLabel=vanilla runClient
```

Require `tools/native-qa/output/vanilla-ramp.status` to start with `PASSED`. For the shader run, install the optional client-only mods and shader pack, enable the pack in Iris, then use `-PqaLabel=complementary`. These optional dependencies are not distributed with the source or JAR. Run a final `clean build` without the QA init script.

New validation records are under `docs/ramp-decoration-validation`; the previous lighting checkpoint's report remains historical documentation.

JAR SHA-256: `9ac8da817e115506e85669da4483813961128d2844932276cacc228abc7fa879`
