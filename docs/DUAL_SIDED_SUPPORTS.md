# Create: Roads 3.0.0-dev6-universal.10

## Building and editing supports

1. Open the Road Hammer on a regular or magnetic spline and select **Roadside Décor → Support & Truss**.
2. Choose **None**, **Under Deck**, **Overhead**, or **Both** in **Support Placement**. Newly placed spline links default to **Under Deck**.
3. In **Both**, switch between the under-deck and overhead settings. Set each side's column style, spacing, extension, thickness, mount style, and primary and secondary colors. Choose the regular beams, cross-deck reinforcement, X-pattern deck bracing, and side X-bracing independently. **Match Both Sides** uses the under-deck profile for both directions. Turning it off restores the independent overhead profile.
4. Use **Coverage from** and **Coverage to** if you only want a truss on part of the segment. Check the 3D preview, then select **Apply**. Cancel discards the draft.

An overhead support starts beyond the outside edge and connects to the underside with an outrigger. A cross-deck overhead frame requires verified mounting space on both sides and leaves at least 4.5 blocks of local road clearance. An inverted road reverses the directions. A vertical road searches toward the surrounding walls. An angled column ends against the face it reaches. Searches pass through water to solid terrain and accept a maximum extension of 128 blocks per direction. A missing surface leaves the road without a column at that station.

## Guardrails, barriers, and pavement

The magnetic steel rail uses the conventional steel rail's mounting inset, width, and height. A straight continuation uses the connected conventional road's effective shoulder width, including a widened overpass, at its shared endpoint. At mixed joins, bulk barrier and guardrail geometry continues through the asphalt approach. Barrier profile and LED height blend into the magnetic section while a barrier's collision follows its visible dimensions. The junction throat stays open where the road geometry requires it.

The conventional pavement shadow pass uses depth bias against pavement self-shadowing and restores the enclosing render state. Mixed-road clipping only removes asphalt that is within the same-grade tolerance of the magnetic surface, so a nearby raised magnetic deck does not cut rectangular sections out of the asphalt below it. Reproduction of the dark bands in the supplied Complementary Reimagined images remains unverified.

## Saves, networking, and performance

Use the same mod build on the client and server. This release uses protocol 41 and keeps the existing world data schema. Road and layer identities, geometry, textures and existing colors are carried forward. Existing magnetic trusses keep their previously saved search behavior. Open their legacy **Support Placement** control to opt in to the new orientation-relative profiles. There is no destructive migration.

The server validates and distributes the authored settings through the existing attachment and magnetic style packets. Clients derive the support meshes from those settings and loaded terrain. Terrain is resurveyed on a 40-tick cache interval, subject to visibility and the conventional survey budget. An unloaded or obstructed path produces no mount until a successful survey can reach it. The support geometry stays outside the active driving area and does not add a new vehicle collision layer. Full magnetic barriers keep their collision.

Road surfaces continue to use the smooth spline renderer shipped in universal.9. The update adds no separate voxel spline mode. Existing voxel vehicle and ordinary block-road rendering continue on their existing paths.

## Verification and limits

- Java 21 build targeting Minecraft 1.21.1 and NeoForge 21.1.248.
- 428 unit tests and 106 required dedicated NeoForge GameTests.
- Geometry tests cover bank, wall and inverted normals, a full roll, a twisted curve, loop sampling, conventional vehicle clearance, mixed barriers, and grade-separated pavement.
- Server fixtures cover ceiling and ground mounting on both sides at once, wall mounting, water traversal, terrain removal and independent profile serialization. Existing long-range and magnetic collision tests were run with the same suite.
- Native NeoForge client verification exercised the conventional and magnetic Hammer editor, independent support colors and ranges, matching and cancel. The world and Hammer screenshots come from those client fixtures, including an asphalt-to-magnetic barrier seam.
- The exact Youer build, remote multiplayer, Complementary Reimagined, and a complete live vehicle drive-through of every requested configuration were unavailable or remain unverified. No comparative shader or FPS benchmark was collected.
