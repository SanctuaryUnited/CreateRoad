# Create: Roads 0.3.0-dev2 — three development phases

This package is the Phase 2 checkpoint. Phase 1 is retained. Phase 3 remains planned; see PHASE2_REPORT.md for tested scope and limitations.

## Phase 1 — highway stability, geometry and mesh performance

Implement faster mesh generation, investigate straight-highway flickering, repair tunnel merge boundaries, improve curve/slope-aware ramps, add a dedicated Merge / Split editor, implement persisted one-way variants and smooth lane-count profiles. Validate with unit tests, dedicated GameTests, CPU benchmarks and available native client checks.

## Phase 2 — Paint Roller and roadside customization

- Independent left/right/median/interior marking sets: solid, dashed, double solid, double dashed, mixed patterns, colors, widths, dash lengths/gaps, visibility and direction.
- Whole-set hover highlighting, click editing, multi-set selection, removal and live previews.
- Scrollable visual stencil thumbnails, categories/search, staged placement, rotation, position and scaling.
- Straight+left/right arrows, STOP and complete multi-digit numbers with spacing and saved presets. Keep numbers and arrows separate.
- Expand licensed Japanese glyph rendering, Unicode/paste and native text input; test actual IME composition separately.
- Stop automatic decorative guardrail generation, including elevated roads/transitions. Preserve existing decoration through editable sections rather than silently removing it.
- Paint Roller decoration categories and independent spline-following rail/barrier sections: side, start/end/length, move, extend, shorten, split, gaps and delete. Rebuild decorations independently from pavement.

## Phase 3 — Multiselection Wand, groups and multi-deck highways

A separate **Multiselection Wand** item owns road-network selection and spline-group management:

- Shift-click and drag-box selection; Select Connected Roads; Clear Selection.
- Spline Group tool, named **Save / Load / Delete**, and **Export / Import**.
- Saved groups retain editable roads, junctions, markings and modules. Loading/importing creates fresh identities and previews placement before server-authoritative commit.
- Delete a saved group removes its saved template; deleting placed roads is a separately identified world operation. Export/import must validate schema, size, topology and permissions.
- Batch road/lane/paint/decoration edits; move/rotate/elevate while preserving relative placement and connected-junction integrity; preview and undo group operations.
- Linked multi-deck generator with separate road identities, deck spacing, lane counts, horizontal offsets, shared and independent editing.
- Double-decker preset: opposite one-way directions by default; configurable clearances, lane counts and ramps.
- Independent deck branching, ramps between deck elevations and existing deck-selection controls.

No Wand item is included in Phase 1 or Phase 2. It will be introduced with functioning selection/group actions in Phase 3.
