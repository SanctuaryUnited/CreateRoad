# Create: Roads 3.0.0-dev6-universal.1

Minecraft 1.21.1, NeoForge 21.1.248 and Java 21. Update both the client and server to this build for protocol 35.

## Universal Road Anchor

- Use the Universal Road Anchor from the construction tools tab. On an upward-facing surface it starts in Conventional mode. Wall and ceiling placement starts in Magnetic mode.
- In Creative, hold a Create Wrench or a compatible tagged wrench and right-click the anchor. The rings use green for yaw, red for pitch and blue for roll. Aim at a ring to see the proposed angle and connected-road guide. Right-click for +15° or sneak-right-click for −15°. Backspace, a click away from the rings, or putting away the wrench closes the gizmo.
- While the gizmo is open, use the Road Settings key (R by default) to switch modes on an unconnected floor anchor. Once connected, the mode stays with the road. The same Hammer sequence builds A → B and A → C from a shared magnetic anchor.
- Conventional pitch is limited to ±60° and bank to ±15°, with the existing road geometry checks applied. Connected magnetic links and dependent docked links rebuild after an approved rotation. A rotation that would break a shared junction is rejected. Anchors shared by both road systems require editing the individual links in this checkpoint.
- Existing Magnetic Road Anchors continue to work under their original save ID. Old conventional anchors default to the upward mount. A world conversion is unnecessary.

## Magnetic shoulders

- Open Road Hammer → Road Shape and change **Shoulders**. The value is per side. It changes the total deck width while leaving lane positions and lane width alone.
- New standalone magnetic builds start with 0.5-block shoulders. New connected anchor builds inherit the shoulder setting from an existing arm when available. Saved roads from older versions retain their authored widths until edited.
- The textured shoulder continues around the shared fork and tapers between arms with different settings. The junction uses the existing edge lights and décor. Lane dividers retain their current layout on the individual arms. Centerline guidance through the shared deck and automatic alignment of unequal shoulders at two-road through seams remain open.

## Verification

The Java build and all 99 required stock NeoForge GameTests passed, including the Universal Anchor fork with unequal shoulders, both exits, persistence, and removal. The Blender scene uses actual meshes with 0.5- and 1-block shoulders. Exact Youer, remote multiplayer and Complementary Reimagined were not exercised.

The native Minecraft test opened the in-world rings, advanced conventional pitch by 15°, changed the road mode with R on the same block, then advanced magnetic roll by 15°. Each change was received from the integrated server. The optional Create mod was not installed for the test. A test-only item in the standard wrench tag exercised the same input and server path, and is absent from the release JAR.
