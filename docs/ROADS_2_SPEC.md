# CREATE: ROADS 2.0 — Four-Tool UI & Workflow Redesign

## Objective

Redesign the four primary tools in Create: Roads for Minecraft 1.21.1 NeoForge using the approved Cities: Skylines-inspired interface.

Each tool must have a consistent visual language:

- Bottom construction or editing toolbar
- Right-side contextual properties panel
- Small top-left control and help panel
- Dark interface, blue selection highlights, road previews, and compact icons
- Live visual feedback when editing the world

Each tool must maintain its own independent functions and menus.

## 1. ROAD HAMMER — Construction Tool

Rename the existing **Road Wrench** to **Road Hammer**.

This is the main road construction and geometry editing tool.

### Core functions

- Place and manipulate road anchors.
- Connect Parent → Parent anchors.
- Connect Child → Parent anchors.
- Connect Parent → Child anchors.
- Join independent spline networks when permitted.
- Build straight and curved roads, branches, merges, and intersections.
- Support 1–10 lanes, including 3, 5, 7, 9, and 10 lanes.
- Support right-hand and left-hand traffic.
- Support one-way and two-way driving.
- Allow custom lane distribution, such as 3 forward and 2 reverse.
- Allow per-segment lane counts, widths, shoulders, and spline geometry.
- Provide configurable slope tension and 15-degree snapping.
- Delete a selected spline from the menu or a configurable keyboard shortcut.

### Menu layout

**Bottom Toolbar**

Road Presets | Shape | Connections | Traffic | Delete

**Right Properties Panel**

Road Style  
Lane Count: 1–10  
Traffic Side: Right / Left  
Driving: One Way / Two Way  
Forward Lanes / Reverse Lanes  
Lane Width: 3.5 default  
Shoulder Width: 1.0 default  
Slope Tension  
Angle Snapping: 15°  
Advanced Geometry

**Top-Left Help Panel**

Display anchor placement, connection, selection, and cancellation controls.

### Road deletion

Selecting Delete should highlight the exact spline segment being removed.

Deletion must:

- Remove the selected spline.
- Remove dependent road and decoration geometry.
- Clear both endpoints' connection references.
- Preserve unrelated road segments.
- Update connected intersections and branches.
- Offer confirmation and undo.

Breaking a Parent Anchor must also remove all its directly connected spline edges in both directions, without destroying unrelated roads.

## 2. PAINT ROLLER — Appearance & Decoration Tool

The Paint Roller must NEVER be used for road construction or changing spline geometry.

It controls road appearance, markings, stickers, and roadside decorations exclusively.

### Main tabs

**Surface | Lane Lines | Lane Stickers | Roadside Decor**

### A. Surface Menu

Allow individual lane selection.

For every lane:

- Select asphalt color.
- Apply one of all 16 Minecraft dye colors.
- Customize the lane independently of neighboring lanes.
- Preview the selected lane before applying changes.

For outside lanes:

- Customize the corresponding shoulder color.
- Enable or disable shoulder appearance options.
- Access roadside decoration settings for that side only.

Interior lanes must not expose unrelated exterior shoulder and roadside settings.

When the leftmost outside lane is selected, only left-side roadside features may be edited.

When the rightmost outside lane is selected, only right-side roadside features may be edited.

These refer to the physical sides of the road, regardless of right-hand or left-hand traffic rules.

### B. Between-Lane Markings Menu

Support the following boundary line patterns:

- Solid Line
- Dashed Line
- Double Solid
- Double Dashed
- Left Solid / Right Dashed
- Left Dashed / Right Solid

Select a specific boundary between adjacent lanes.

Allow independent customization of:

- Boundary marking style
- Marking color
- Line thickness
- Dash spacing
- Visibility

All line colors must support the complete 16-color Minecraft palette.

For mixed solid/dashed patterns, clearly identify left and right using the road's geometric orientation, and preview the actual result before applying.

### C. Lane Stickers Menu

Create a dedicated sticker-selection interface.

Include newly designed, improved markings:

**Directional arrows**
- Straight ahead
- Left turn only
- Right turn only
- Straight or left
- Straight or right
- Left or right
- U-turn
- Additional directional variations

**Crosswalks**
- Zebra crossing
- Parallel-line crossing
- Ladder crossing
- Continental-style crossing
- Other customizable patterns

**Other markings**
- Stop lines
- Yield triangles
- Lane guidance arrows
- Parking lines
- Bus lane symbols
- Bicycle lane symbols
- Text markings
- Custom pavement symbols

Allow sticker rotation, scaling, positioning, and deletion.

All compatible stickers and painted markings must support all 16 Minecraft colors.

Sticker placement must respect the selected road surface and remain attached to the relevant segment when its geometry changes.

### D. Roadside Decor Menu

Manage:

- Streetlights
- Highway lights
- Tunnel lighting
- Guardrails
- Concrete barriers
- Fences
- Sidewalks
- Curbs
- Roadside signs
- Other supported decorations

Decoration editing must be restricted to the corresponding outside lane and road edge.

A decoration on the left edge must not unexpectedly modify the right edge.

Adjacent decorations should connect only when their relevant road edges are topologically connected and their styles are compatible.

All decorations must correctly follow horizontal curves and elevation changes.

## 3. ROAD WAND — Multiselection & Bulk Editing

The Road Wand is the dedicated tool for selecting and managing multiple spline anchors and road segments.

### Menu tabs

**Select | Clipboard | Blueprints | Bulk Actions**

### Selection

Support:

- Individual anchor selection
- Add/remove from selection
- Multiselection of spline anchors
- Selection of complete spline segments
- Selection across multiple connected segments
- Box selection
- Clear selection

Use blue outlines and anchor highlights to indicate selected geometry.

### Clipboard Actions

- Copy
- Paste
- Cut
- Move

Copying must preserve relative geometry, lane configurations, colors, markings, and relevant decoration settings.

Pasted anchors must receive appropriate new identifiers rather than accidentally reusing identifiers belonging to the source network.

### Blueprint Actions

- Save selected road structure as blueprint
- Name blueprint
- Load blueprint
- Preview blueprint placement
- Rotate blueprint before placement
- Delete saved blueprint

A saved blueprint should preserve the relevant selected road geometry and appearance data.

### Bulk Actions

- Mass Delete
- Cut and Move
- Copy and Duplicate

Include confirmation for destructive actions.

Ensure complex selections cannot unintentionally delete unrelated road sections through shared references.

## 4. ROAD AXE — Anchor Rotation Tool

The Road Axe is dedicated to rotating Parent Anchor yaw.

### Main behavior

Click a Parent Anchor to rotate it **15 degrees** around the vertical axis.

Suggested controls:

- Left-click: +15°
- Shift + left-click: −15°
- Right-click: Open rotation menu
- Reset: Restore the anchor's original or saved reference rotation

### Rotation Menu

**ANCHOR ROTATION**

Selected Parent Anchor  
Current Yaw: 0–359°  
Rotation Step: 15°  
Rotate Left  
Rotate Right  
Reset Rotation

Display a rotation ring around the selected anchor.

The road preview should update to reflect the new tangent direction.

Rotation must preserve the anchor position and avoid unintended elevation changes to neighboring roads.

Recalculate affected spline tangents and dependent geometry after rotation.

Do not silently disconnect the anchor from its connected roads.

## 5. Shared Geometry & Rendering Fixes

This menu redesign must be implemented alongside the previously requested spline rewrite.

Fix:

- Parent-to-child connection failures between independent road networks.
- Parent Anchor deletion leaving connections behind.
- Random white lines across roads.
- Guardrails generating X-shaped geometry across bridges.
- Decoration meshes incorrectly connecting between unrelated roads.
- Incorrect road surface seams.
- Slope changes pushing nearby connected roads into terrain.
- Incorrect grade-separated intersection detection.
- Lane marking discontinuities across spline segments.
- Performance issues when editing, deleting, or joining complex roads.

Maintain accurate topology, geometry ownership, server synchronization, and incremental mesh rebuilding.

## 6. UI Behavior Requirements

Every tool menu must be functional, not just decorative.

- Show the appropriate menu when the equipped tool activates it.
- Keep the UI consistent across all four tools.
- Allow tool-specific panels to collapse.
- Retain settings while switching between applicable editing modes.
- Support appropriate undo and redo actions.
- Provide confirmation for destructive operations.
- Preview changes before committing them.
- Synchronize committed road data on dedicated servers.
- Preserve existing world data and working features.

Ensure that the Paint Roller cannot create roads, the Road Wand cannot accidentally modify spline geometry through selection alone, and the Road Axe only performs its defined anchor-rotation operations.

## 7. Implementation & Testing

Inspect the existing Create: Roads source project and dependencies before editing.

Reuse compatible architecture where possible.

Implement all four menus, connect them to the real tool behavior, fix the listed geometry bugs, and test:

1. Every supported anchor connection.
2. Every lane count from 1 through 10.
3. One-way, two-way, right-hand, and left-hand traffic layouts.
4. Per-lane color and marking customization.
5. Left/right outer-lane decoration restrictions.
6. Copying, cutting, moving, and blueprint placement.
7. Parent Anchor yaw rotation in 15-degree increments.
8. Spline and parent-anchor deletion.
9. Bridge and guardrail continuity.
10. Multiplayer and dedicated-server synchronization.

Deliver updated source code, an updated mod build where possible, testing results, and an explicit list of any unresolved issues.

**Design principle: One tool, one clear purpose, one polished menu. Preserve the freedom and flexibility of spline-based road construction.**