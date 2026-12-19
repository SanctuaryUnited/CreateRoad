# Stacked bridges and under-deck lights

Open **Road Hammer → Structures → Bridge Deck** on each parallel road. Increase
the lower bridge's **Deck extension**, then use **Guardrail setback** to leave a
ledge beyond its rails. On the upper bridge, select **Piers · Stacked**. Pier
spacing, width, and the position of the upper deck determine where the feet
land. For a centered pair of standard roads, start with a 3.5-block lower deck
extension, 2.5-block lower guardrail setback, and a 3-block upper deck
extension. Check that the pillars have room at any curves or junctions.

The planner requires both feet at a station to fit on the same lower deck.
It skips a pair if either ledge is too narrow, the lower deck crosses at an
angle, clearance is under four blocks, or a solid block or another spline
occupies the proposed column. Stacked mode checks lower bridge decks only.
Automatic and fixed-length support modes remain available for ordinary piers.

Turn on **Under-Deck Lights** on either bridge, then set spacing and block-light
level. Panels switch on at construction time and remain lit during the day.
The owned light nodes are removed when the fixtures are disabled or the deck
is removed.

Open the Create: Roads client settings to switch **Roads & structures** between
Smooth and Voxel. Vehicles keep an independent display setting. The voxel
meshes are visual, so both clients can drive the same roads. Extremely large
structures may use a coarser mesh or fall back to smooth to respect the cell
budget.

Minecraft 1.21.1 requires a matching .26 client and server. The new connection
protocol is 49. The new bridge controls default to the previous appearance on
existing saves.
