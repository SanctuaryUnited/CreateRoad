# Phase 1 — anchor reliability and legacy Roller retirement

Build: **2.0.1-phase1**, Minecraft 1.21.1, Java 21, compile target **NeoForge 21.1.248**. This continues the existing 2.0.0-dev1 project in a separate checkpoint. It is not an anchor-only rewrite.

## Implemented scope

- Correct the 180-degree parent/child model mismatch. Parent arrows retain the placement reference heading, snapped to 15 degrees. New segment tangents remain independently editable; editing a segment no longer rotates an existing physical parent as a side effect.
- One two-click Hammer workflow for Parent → Parent, Parent → Child and Child → Parent. Reuse the same parent for A → B/C/D and continue B → E/F. No separate Branch Mode button or B binding.
- Canonical shared-parent topology: validate multiple road references at one endpoint, merge compatible co-located nodes, retain marking overrides/restrictions, update references and remove superseded junction IDs atomically. Nearby unrelated or stacked roads are not connected merely by position.
- Specific same-anchor, duplicate-edge, distance and stale-target feedback. Reset selection and invalid-preview state after cancel or a valid new target. Physical anchors use a 96-block construction targeting ray; ordinary solid blocks occlude that ray.
- Copy Road Settings and Use Copied Settings: lane counts/dimensions, traffic, snapping, surface type and endpoint shape parameters. No positions, parent/road IDs, connectivity, paint or modules are copied. Existing sections change only after explicit preview/confirmation.
- Strong green Hammer hover/selection and light-blue Wand hover/selection, with cached translucent ribbons/borders and anchor indicators. These are editing overlays, not emissive asphalt.
- Preserve continuation stripes; clear converging median paint at endpoint merges and treat old co-located pairwise branch nodes as real multi-arm junctions. Saved spline points and lane-marking settings are preserved.
- Save parent UUID under `anchorId`, separate from vanilla's reserved block-entity `id`. Recover old lost identities only when an owned road reference at that position is unique. Keep unambiguous road identities/geometry fixed.
- Remove legacy Paint Roller interaction/controller and eight old menu/gallery/helper classes, plus actual sticker mesh/glyph generators and glyph assets. The old registry ID remains an inert compatibility tombstone, absent from creative; old carried rollers are removed at login. Old container stacks have no editing behavior.
- One-time per-dimension sticker retirement: discard placed sticker payloads, preserve all other road/paint/module fields, mark the dimension migrated and save schema 11. Blueprint and incoming paint decoding cannot reintroduce stickers. Legacy stencil records remain as inert source/data compatibility types.
- Remove inventory control-tip text from Hammer, Wand and Axe. Narrow vegetation clearing to grass and flowers; terrain, crops, trees and ferns are preserved.

## User review and remaining phases

This is the agreed first phase. Existing spline geometry and lane-marking settings are retained. Wand/Axe operations remain; their native duplicate/undo and rotate/undo workflows are exercised. Existing decoration data remains, including existing limitations. The Paint Roller is intentionally unavailable until its replacement phase.

The new Roller, replacement sticker art, decoration boundary overhaul, pointed guardrail/base correction, tunnel overhaul, manual A → B decoration paths and confirmation-screen restyling remain later phases. Existing automatic junction marking flags/approach overrides are preserved separately from placed lane stickers. This checkpoint does not silently reset those saved line/approach settings.

The interchange is a workflow demonstrator built from ordinary road sections and lane connections, not a traffic AI implementation, final engineering standard or completed ramp/module overhaul. It contains four-lane two-way highways at different crossing elevations, four one-way ramp routes (two sections each), and a separate five-section shared-parent proof area. No decorative guardrails/tunnels are added to conceal pending decoration defects.

## Validation

See PHASE1_TEST_RESULTS.md for final measured results, exact runtime versions, capture scope, remaining limitations and artifact hashes. Compilation and scripted menu/controller checks do not replace the user's visual review or full modpack play testing.
