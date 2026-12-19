# Create: Roads 3.0.0-dev6-universal.13

## Road Hammer

Open **Roadside Décor → Tunnel and Retaining Walls** to select a profile. The **Interior Height** control takes whole blocks from 3 to 16. Standard Tunnel measures from the road surface to the arch crown. Cubed Tunnel has straight walls and a flat ceiling with open ends. It follows the spline and shoulders and uses the White Concrete default and Copycat picker.

To add lighting, choose **Preset → Tunnel lighting → Add layer**. Choose a fixture, coverage, side, spacing, and brightness. Standard Tunnel offers a crown strip and a compact wall fixture. Wall Cut offers recessed strips, flat ceiling panels, and lamps that follow the actual piers, including moved piers. Cubed Tunnel shares the flat-ceiling lights. A compact wall fixture on a Wall Cut open side mounts to the ceiling. Retaining walls have no overhead tunnel fixture mounts.

## Connected sections

At a junction, Wall Cut tests each pier footprint against the connected arms at the same elevation. It keeps piers on clear shoulders and searches for a nearby place within the same bay when a pier would obstruct a lane. A bay with no clear position keeps the lane open. Retaining walls clip individual shoulder panels at branch openings. The wall cap slopes beneath the terrain block tops so the surfaces have separate depths.

To update an existing retaining wall's saved heights, reopen the wall, select **Apply → Build Only**, and confirm the new terrain survey. The survey covers the selected span and traces both shoulders independently. Heights follow solid terrain and can exceed 16 blocks. Open terrain ends the wall where there is nothing to retain.

## Worlds and servers

Use Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Install the same build on the server and clients. The wire protocol is 44 and the road save schema remains 17. Existing Standard Tunnel settings now resolve to the interior crown height. Raise the setting if an existing tunnel needs the earlier clearance. Legacy Box, Arched, and Circular profiles retain their existing height behavior. Existing Copycat materials and road IDs remain in saved data.

## Verification

- 435 JUnit tests cover the connected curve–straight–curve geometry, branch clearance, three-block tunnel clearance, cap separation from block-top heights, and the new light styles.
- 111 required stock NeoForge GameTests include the full-span terrain survey, a 20-block retaining wall, and terrain undo and redo.
- A stock Minecraft client rendered the Wall Cut pier fixtures with the adjoining segments connected, exercised the Cubed Tunnel and lighting controls, and captured the retaining cap against grass. Applying an existing wall and selecting Build Only opened the resurvey preview.
- The exact Sanctuary MC scene, Youer, and Complementary Reimagined remain unverified.
