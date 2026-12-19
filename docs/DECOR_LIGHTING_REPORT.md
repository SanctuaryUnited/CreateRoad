# Create: Roads 0.3.0-dev2 — decoration and lighting checkpoint

Minecraft 1.21.1 · NeoForge 21.1.248 · Java 21 · protocol 11 · world schema 8

This is an update to the recovered Phase 2 source. The original Phase 2 ZIP and JAR were kept separate. The compiled distribution is named `Create-Roads-0.3.0-dev2-Decor-Lighting-neoforge-21.1.248.jar`.

## Implemented behavior

- **Paint Roller → R → Decorations** opens a Minecraft-native gallery with Roadside, Tunnel / Overpass and Tunnel lights tabs.
- Streetlights, solid barriers and guardrails have icons with independent left/right arrow buttons. Both toggles means both sides; neither removes the gallery attachment. Sides follow the spline's forward direction rather than traffic direction.
- The gallery targets a selected built road, the current construction draft, or session defaults for new roads. Apply to draft stages settings until the spline is finished. Cancel leaves existing roads untouched.
- Tunnel profile, interior height, junction roof and span controls and overpass span/pier-spacing controls are now in the Paint Roller. The spline tool retains a shortcut. Its normal Apply no longer replaces attachment settings.
- Streetlights have LED, curved-arm and lantern styles, selectable height, spacing and light level.
- Interior lights have wall-strip, industrial bulkhead and ceiling-strip styles, each independently available on the left, right or both sides. They follow tunnel profiles, road curves, slopes and banking and only generate inside the configured tunnel span. Junction openings remain clear.
- Existing manual guardrail/barrier/bollard sections, their IDs, ranges and gap editing remain available. Apply gallery changes before switching to the section editor.
- Light housings and luminous faces have separate cached meshes. Only luminous fixture faces use full light; asphalt, markings and housings retain world-light sampling.
- Illumination is real server-authoritative vanilla block light. Invisible, non-colliding LIGHT blocks have no block entities and do not tick. Nodes are placed only in air; terrain, fluids and unowned player lights are preserved. Shared positions retain the maximum requested light until the last owning fixture is removed.
- The light manager saves ownership and original air variants, limits processing to 32 candidate positions per dimension per tick, and defers unloaded chunks until they load. It never intentionally forces chunk loading. Player excavation at a known source position schedules another reconciliation.
- Unchanged attachments reuse mesh/light plans. Unchanged overpasses retain server-measured piers during lighting edits. The existing asynchronous road conversion queue remains independent of these screens.

## Verification

The final test and build records are included under `docs/lighting-validation` in the source package.

- Java compilation and production JAR build: executed with the project's Gradle 9.2.1 / ModDevGradle configuration and Java 21.
- Automated suite: 145 tests, including side-toggle state, Cancel isolation, manual section preservation, all six style meshes, finite geometry, physical side alignment, partial tunnel spans, shell-dependent cache invalidation/reuse, module validation, draft remapping, junction openings, serialization and light ownership.
- Dedicated NeoForge GameTest server: all 35 required tests pass. New tests exercise Paint Roller attachment transactions, real light propagation, shared-node removal, preservation of player blocks/lights, persistence encoding and creation of a road with configured light modules. Existing construction, intersection, ramp, collision, paint, conversion and manual-decoration tests also pass.
- Actual Minecraft client: native widget-driven Cancel/Apply, independent side settings, manual section preservation, all three tunnel styles, real server/client light-node synchronization, draft Apply through Finish and tunnel preservation after ordinary road settings were exercised. The actual asphalt GPU cache object stayed identical during attachment-only editing.
- Native GUI checks include 640×400 and approximately 427×267 logical resolutions, including widget bounds and overlap checks for the compact structural editor.
- Shader check: Iris 1.8.12 + Sodium 0.6.13 for NeoForge 1.21.1, with Complementary Reimagined r5.9.3. Native screenshots were captured with the real Iris rendering pipeline active. Optional mods and the shader pack are not bundled.

These checks do not establish universal FPS results, all shader-pack settings or behavior with every modpack. Japanese IME composition, vehicle content-pack driving, a separate remote multiplayer client session and a production-world restart were not retested in this checkpoint. Existing text/vehicle integration code remains present. Persistence was verified by module/ownership NBT reload tests and actual client world saving.

## Performance observations

The native 89-block, four-lane fixture edited several attachment types at once. Recorded background preparation was about 16–26 ms and server commit about 0.8–3.3 ms in these individual runs. These are observations, not a before/after benchmark or FPS guarantee. The more important verified behavior is reuse of the actual asphalt GPU object. World-light writes happen later under a bounded server-tick budget, without per-fixture tickers or thousands of block entities.

## Remaining limitations

- Lights are always on. Day/night switching, redstone, colored world light and programmable effects are not implemented.
- A source blocked by terrain or fluid cannot illuminate that position; tunnel interiors must be prepared manually. Lights do not excavate anything.
- Vanilla LIGHT blocks are used for illumination and remain ordinary world blocks. Keep the lighting-ownership saved data with the road network. Restore a world backup when downgrading to an older checkpoint that cannot clean up new lighting modules.
- Tunnel lighting covers Box, Arched and Circular profiles. It omits central junction fixtures and does not add suspended lighting across intersection centers.
- Manual split/range editing in the older section editor applies to guardrails, barriers and bollards; independent streetlight/tunnel-light section splitting is not exposed yet.
- New-road attachment defaults last for the client session. Placed module settings persist with the world.
- The gallery edits one built road at a time. The proposed Multiselection Wand and group import/export remain future work.

## Build and install

Use Java 21 and run `./gradlew build`, `./gradlew test` and `./gradlew runGameTestServer`. On Windows use `gradlew.bat`. Native opt-in UI test instructions are in `tools/native-qa/README.md`. First-time dependency downloads need internet access. No local build-agent or environment workaround is included in the distribution.

Replace the previous Create: Roads JAR in `mods` on the client and server; keep only one version installed. All clients and the server must use this checkpoint because protocol 11 differs from Phase 2. Back up the development world. Schema 8 reads schemas 1–7 without a manual conversion. Existing road IDs, geometry, modules and piers remain valid; no lights are automatically added to old roads.

## Distribution checksum

JAR SHA-256: `8a625966d919d657e8181def58577e696f60d7c2ef2fd94332a77b6ad74906c7`
