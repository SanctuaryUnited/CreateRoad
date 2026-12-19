# Create: Roads 3.0.0-dev6-universal.6

## New magnetic roads

Set both Universal Road Anchors to Magnetic for a continuous magnetic deck, even on flat ground. A connection between conventional and magnetic modes retains its asphalt approach. At the transition, two amber bands frame a flush steel threshold and the lane paint stops across the plate. A mixed fork still measures where its conventional shoulder overlap ends.

New magnetic placements include both guardrails, a steel deck, cyan edge lighting, a yellow double-solid median on two-way sections, and white dashed same-direction dividers where applicable. Guardrails have terminal posts, shoulder plates, and closeout caps. At connected joins the rails leave branch entrances open. The clear asphalt approach uses unlit conventional rail and the steel deck uses the magnetic style.

In **Road Hammer → Road Customization**, click the deck, edge LEDs, median, or lane divider color to open the Minecraft dye palette. **Reset colors** resets the four surface channels. Amber transition LEDs and gold boost bands use fixed colors. Existing roads retain their saved colors, divider choices, and decoration layers.

## Underdeck Truss

Select **Underdeck Truss** in **Road Hammer → Roadside Décor**, then **Add layer**. Set coverage, bay spacing, truss depth, and search range. **Beam color** applies to the truss chords, crossbeams, and bracing. **Mount color** applies to the columns, hangers, and mounting plates. The Hammer preview reads loaded terrain and shows the selected arrangement. A wrench can move the two coverage handles in the world.

- **Auto** prefers ground for a flat deck, can select closer solid ground or a wall on a bank, and searches upward for inverted tracks. A flat track can use a ceiling if the ground is out of range.
- **Prefer overhead** checks for a cliff or roof above an upright track before falling back to the normal search. Upright hangers rise outside the guardrails. When the track is inverted, hangers rise from the backing truss.
- **Overhead only** uses ceiling attachments and leaves bays without suitable overhead blocks open.
- **Truss only** draws beams and bracing without mounting hardware.

Supports are decorative geometry. Terrain stays intact. Search crosses water and stops at a solid mounting face within the configured 4–48 block range. Unloaded terrain and obstructed bays can leave gaps in the supports. Near terrain edits, visible trusses survey again at intervals of up to two seconds and rebuild their mesh only when mounting results change.

## Install

Minecraft 1.21.1, NeoForge 21.1.248 and Java 21. Install the same protocol 38 JAR on client and server. The release uses the existing spline and module saves with optional magnetic palette and truss settings. No world conversion is required.

## Tests and previews

All 418 unit tests and 102 required dedicated NeoForge GameTests passed in the final run. Regressions cover flat magnetic links, the steel threshold and paint break, default rail terminals, palette persistence, banked hanger clearance, and supports that attach through water, against a wall, and beneath a ceiling on upright and inverted track. An existing automatic wall-junction test failed on one earlier run and passed on the final fresh world.

The stock Minecraft client produced the attached terrain fixture and Hammer screenshots. The world fixture demonstrates columns through water and overhead hangers on an upright track. Youer, remote multiplayer, and Complementary Reimagined were unverified in this build.
