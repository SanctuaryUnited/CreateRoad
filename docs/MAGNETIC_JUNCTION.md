# Create: Roads 3.0.0-dev5-magnetic.2

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248.

## Magnetic junction polish

- The shared magnetic junction deck now stops at the exposed faces of the outgoing ramps. Its rounded footprint is clipped using the first exposed sections of each arm, evaluated from the same spline frames that drive the road mesh.
- The junction uses constrained Delaunay triangulation. The rounded outline and mouth boundaries remain constraints while the interior is tessellated.
- Road Hammer's orbitable 3D inset now draws the selected magnetic link, connected arms and their shared deck. The inset caches its mesh until the draft geometry, style or network revision changes.
- The three tabs are Road Shape, Road Customization and Roadside Décor. On a magnetic link the controls are specific to magnetic construction.

## Construction and inspection

1. In Creative, place oriented road anchors for the approach and exits. For a wall hub, place a magnetic anchor on the wall and reuse it as the common endpoint.
2. With the Road Hammer, connect the approach to that anchor. Confirm the green preview with the second click. Connect each outgoing arm to the same anchor with the same workflow. The shared magnetic deck is generated when three or more qualifying arms meet there.
3. Aim at an existing link with the Road Hammer and right-click or press R. Drag in the inset to orbit and scroll within it to zoom. Use the connected-segment buttons to choose an arm without leaving the menu.
4. Apply commits staged changes. Cancel closes the editor and discards its draft. Deletion requires confirmation.

## Verification

| Check | Result |
| --- | --- |
| Java 21 build and unit tests | 407 passed |
| Dedicated stock NeoForge GameTests | 97 required tests passed |
| Shared wall hub | Four links built using the server Hammer workflow. A motorcycle reached each of the three exits. Network data round-tripped, and removing one arm refreshed the junction. |
| Native Minecraft client | Opened the actual standard and magnetic Hammer screens in an integrated test world. Captured all three tabs and a magnetic wall junction in the orbitable inset. |
| Exported wall junction | 4,229 faces, zero degenerate faces, zero invalid UVs. The inspected load-bearing surfaces had zero penetrating non-neighbor pairs and one edge-touch candidate. The previous build had two edge-touch candidates under the same classifier. |

The Blender scene uses the exported mod mesh and packaged textures under studio lighting. The optional lane guides and backdrop are inspection aids. The screenshots use the Minecraft GUI and a test junction.

The mesh audit covers the supplied wall, floor and ceiling fork fixture. Other player-built layouts can produce different results. The preview uses a shaded representation of the mesh, with full textures and lighting available in-world. Optional Create runtime behavior, remote client joins, Complementary Reimagined and the exact Youer e3158632 stack were not exercised for this patch.

## Updating

Install magnetic.2 on the client and server. Replace the previous Create: Roads JAR in each mods folder. Back up the world as part of the normal update process. The patch keeps the road save formats and protocol 34, and existing junction meshes are regenerated from the saved links.
