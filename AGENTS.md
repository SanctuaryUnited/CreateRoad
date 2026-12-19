# Project instructions

Continue the existing Create: Roads project. Java 21, Minecraft 1.21.1, build target NeoForge 21.1.248. Preserve current functionality, save schema compatibility and stable road/module identities.

## Server compatibility target

Jonny uses **Youer 1.21.1-e3158632 (2026-09-28), bundled NeoForge 21.1.252**. Treat dedicated NeoForge and Youer as required compatibility targets for future patches. Obtain the exact Youer build/commit, bundled NeoForge version and relevant mod/plugin list before claiming Youer verification. Do not equate passing stock NeoForge tests or merely recognizing Youer with testing that server. Record tested and unverified environments separately in docs/SERVER_COMPATIBILITY.md. Do not change the pinned NeoForge build target without the user's instruction.

Collision changes must cover the common world-query path, client prediction, entity movement/step-up, server movement-packet validation, guardrail gaps/deletion and floating-player support. A FakePlayer.move test alone is insufficient: retain the real ServerGamePacketListenerImpl movement-handler regression and register its player with the level. Keep optional hybrid hooks signature-gated and avoid Bukkit/Youer hard dependencies. Never enable global no-clip or disable all movement/anti-flight validation as a workaround.

Before shipping future patches, run appropriate unit tests and server GameTests, test persistence and normal player join/dimension-change behavior for affected synchronization changes, and test the exact Youer build when available. Document any environment that could not be exercised. Ship a separately named JAR/source checkpoint, retain the original, and identify the internal patch version so server/client installations can be compared.

## Current Phase 1 decisions

Preserve splines, lane-line settings, colors and decoration data. The legacy Paint Roller and placed lane stickers were explicitly retired by the user; do not restore their menus/assets. Keep the inert registry tombstone for old saves. The replacement Roller, decoration boundary/tunnel overhaul and confirmation UI restyling are later phases requiring user review of Phase 1 first. Parent connections are normal two-click operations; do not reintroduce a separate Branch Mode button. Hammer highlights green, Wand highlights light blue. Keep the working Wand/Axe behavior.

## Phase 1 Fix 1 decisions

Do not restore the retired RoadEditorScreen/legacy construction entry links. Use the current Hammer. Keep Deselect button and Backspace behavior consistent across Hammer/Wand/Axe, preserve copied presets and do not cancel submitted jobs. Connected geometry updates must not publish a new junction over old unclipped road/paint GPU buffers. Explicit edge styles must terminate at connected drivable lanes without resetting their saved customization.

## Phase 1 Fix 2 decisions

Retain separate different-height ramp-endpoint patches and their arc-domain/cache-limit regressions. Preserve grouping for two interior branches on the same hillside. Default shoulder tests must use 3.5 lane width and 1.0 shoulder width. Do not restore generated transverse white caps; intentional stop lines remain separate. Short steep ramps still have a documented height/shoulder seam: do not claim arbitrary 3D junctions are watertight until that diagnostic and native captures are addressed.

## Phase 1 Fix 3 decisions

Keep default original-edge restoration confined to open lane caps and retain explicit outer-edge clipping against the merged lane boundary. Preserve saved custom styles. Thin triangle draping must use its supporting plane rather than a degenerate second-triangle fallback; retain the 16 marking/height regressions, including far-world coordinates. Exact user scenes/shaders still need user testing. The short steep ramp seam remains unresolved. Phase 2 awaits Phase 1 review.

## Paint update authorization

The user explicitly authorized the new paint-only Roller and Hammer lane transitions on 2026-10-19. This supersedes the earlier Phase 2 pause for that agreed scope. Retain the legacy Roller/sticker tombstones; use new artwork data/menus and a separate Crosswalk tab. No new roadside decorations. Individual lane colors must have exact, non-blended boundaries. Odd lane differences expose the extra-lane side; even differences distribute evenly. Preserve authored anchor positions, other roads, existing decorations and Phase 1 fixes.

## Parking and placement authorization (2026-10-19)

The user authorized improved sticker placement, vertical text/numbers and the first simple parking lots. Preserve upright vertical glyph stacking and explicit clipping compatibility (older decals default horizontal/allowClipping=true; new gallery decals default false). Save schema 13 / protocol 16. Parking uses frontage A/B blocks, an offset ordinary road aisle and a separate parking module. Do not classify parking as a replaceable roadside attachment: unrelated appearance edits must preserve it. Preserve stable automatic aisle ports, intermediate-parent requests, ownership and queued commits. Reject unsupported parking frontage transforms/import rather than orphaning blocks. Connected aisle positions remain fixed; lot depth/side editing needs disconnection. Full parking shapes, vehicle spawning and drag gizmos remain future scope.

## Parking expansion authorization (2026-10-19)

The user authorized matching-color continuation through real connections and the next parking expansion. Preserve exact color boundaries and grade separation. Use typed dimensions with one-block minimums, multiple aisles, no arbitrary frontage/depth cap, bounded worker geometry, server-only world commits, UI-independent job lifetime, progress/cancel and one-operation delta undo. Keep parking out of replaceable attachment lists and ordinary road count limits. Preserve old lots and paint; reject moving externally connected aisles. Write schema 14 / protocol 17. Do not infer native/shader/IV verification from unit tests or compilation.

## Phase 3 authorization (2026-10-19)

Jonny approved Phase 1/2 and authorized roadside decorations and customizable overpasses. Keep current paint/parking/anchor tools. The new Roller stages independently editable sections and topology-only routes, with one atomic undo. Preserve old deck footprints and light styles. New deck defaults extend 2 blocks per edge. Lights start at 1 block; validate actual world height instead of reintroducing a 12-block cap. Foundation scans skip fluid surfaces and cannot overwrite blocks. Queue terrain work at 8 candidate columns/tick; world reads stay on the main thread. New support previews are representative, not authoritative. Write schema 15 / protocol 18. Tunnel revamp remains later work.


## Automatic crossing authorization (2026-10-20)

Jonny authorized automatically generated Create train crossing surfaces when actual standard track crosses a road spline at grade. Preserve Create as optional, existing road/paint/track data and separate stacked decks. Keep capture of live Create graphs on the server thread and worker inputs immutable. Derived crossing modules are not roadside attachments, authored history entries or exportable templates. Preserve their stable road-based IDs, collision/world-query integration, signature-gated mixins and tested curved-track/removal regressions. Write schema 16 / protocol 19. Gates/signals/train detection and tunnel revamp remain later scope. Do not claim train traversal, shaders, full user packs or IV gameplay from headless tests.


## Crossing width regression (2026-10-20)

Preserve actual Create graph/node identities in immutable RailPath snapshots. A transverse centerline intersection seeds the automatic crossing; it must not truncate coverage to one graph edge. Follow connected candidates before existing road-surface clipping, preserve both shoulders/grass medians and do not infer live graph connectivity from visual overlap. Retain 2–10-lane, reversed angled, sampled curved and segmented-graph/eight-lane coverage tests. Schema 16/protocol 19 remain unchanged for this server-only discovery metadata. Exact user scenes/shaders remain unverified until captured.


## Decoration boundary fix (2026-10-20)

Matching authored sections that reach a real junction share one merged exterior path. Retain complementary region clipping (including vertical faces), shared corner frames/inset, deterministic ownership, common post stations and final-face collision. Independent/mismatched/incomplete sections retain their established path. Preserve the curved-ramp exterior, flat-run continuity, banked upright-post and actual server collision/deletion regressions. No data/protocol change. Exact user screenshots and shaders remain subject to native review; do not describe already vertical base posts as newly rotated.


## Island boundary patch (2026-10-20)
Preserve complete merged-footprint clipping after per-arm height validation, matching explicit/default solid perimeter styles and exterior paint during matching-color continuation. Closed decoration runs share first/last miter frames and evenly distributed loop post stations; retained posts use their original station interval. Keep the six regressions and zero-area filtering in the partition area assertion. Save schema 16/protocol 19 remain unchanged. User confirmed Lithium removal resolved walking and IV slope issues on dev2; this is not a Lithium compatibility fix or dev4 native/Youer certification.
