# Create: Roads 3.0.0-dev6-universal.12

## Tunnel construction

Open the **Road Hammer → Roadside Décor → Tunnel and Retaining Walls**. On a new road, adding the tunnel layer sets the lane width to **3.5 blocks** and each shoulder to **0.5 blocks**. With two lanes, the inside faces of walls and piers start 4 blocks from the spline center. Existing roads use their authored dimensions.

| Profile | Controls |
|---|---|
| Standard Tunnel | The vertical wall runs straight up for 3 to 16 blocks. An arch rises above it. |
| Wall Cut | The roof underside is 3 to 16 blocks above the deck. Choose Left, Right, or Both for the openings. Piers and low protective walls follow the open sides outside the shoulders. |
| Wall Retained | The uphill face follows the remaining full-block terrain beside each shoulder. Heights are recorded in whole block levels and can exceed 16 blocks. The wall ends where the adjacent cut face ends. |

Left and Right are viewed from the start anchor toward the end anchor. Use **Copycat Wall Texture** to select an inventory block. **Reset Texture** restores White Concrete. Unsupported or animated models use the White Concrete fallback. Construction mesh previews show the shape and the selected material name. The textured shell is drawn in the world.

The Standard Tunnel and Wall Cut use continuous backing behind the visible lining to meet the voxel cut on curves and grades. The backing extends into the adjacent block grid while leaving the full road cross-section clear. The excavation preview shows the blocks in the swept clearance envelope before confirmation. A pre-dug opening needs to match that envelope for the shell to meet its surrounding blocks.

## Build Options

The confirmation is shared by conventional and magnetic spline placement, including authored branches and ramps.

| Mode | Result |
|---|---|
| Build Only | Places the spline and selected structures without clearing terrain. Wall Retained surveys an existing cut first. |
| Clear Decoration and Build | Previews grass and flower removal. Other blocks stay in place. |
| Excavate and Build | Previews terrain removal for the road clearance or tunnel bore. |
| Excavate, Add Retaining Walls, and Build | Previews the cut and marks the top of surveyed retaining walls in cyan. Use this mode on open conventional roads. |

Keep the area loaded. Larger excavations can be split into shorter segments. Player protection checks, saved anchors, block entities and unsupported materials are respected. A cut that intersects an obstruction reports it before terrain changes are committed. Parking retains its decoration-clearing workflow. Magnetic roads can excavate along their oriented clearance, while the three tunnel profiles and retaining-wall generation are conventional-road features in this checkpoint.

Undo and redo use the existing tool history. They replay the actual before and after block states along with the road and its attachments. Later changes to those positions are preserved and reported. The terrain undo journal lasts for the server session.

## Installation

Use Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Install matching client and server builds for protocol 43. Existing Box, Arched and Circular modules keep their saved profiles. The new wall survey adds optional data to the road module format.

## Verification

The release build passed 432 JUnit tests and all 111 required GameTests on stock NeoForge 21.1.248. The terrain GameTest excavates a road, verifies a 20-block retaining wall, restores original stone and dirt on undo, replays the cut on redo, and preserves a later gold-block edit. The tunnel geometry tests cover the 8-block cross-section, supported height limits and all three Wall Cut opening settings.

A stock Minecraft client opened the gallery on both sides, cycled the three opening settings, changed the height, reset the wall texture to White Concrete and opened and cancelled Build Options. The two screenshots show this fixture and the actual Road Hammer interface.

Youer 1.21.1-e3158632, remote multiplayer, third-party protection integrations and Complementary Reimagined have no verified runtime coverage in this checkpoint.
