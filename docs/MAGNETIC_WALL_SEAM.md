# Create: Roads 3.0.0-dev5-magnetic.3

Minecraft 1.21.1, Java 21, NeoForge 21.1.248.

## Fix

At a shared anchor between two matching magnetic links, the output ramps can curve away from their aligned end frames. The old renderer used their direction several blocks away to decide whether to break the edge guardrails. On a steep wall-to-floor bend it cut back both guardrails and generated part of a turnout deck across the existing surface.

The renderer now uses the actual shared cross section to identify a direct continuation. Two arms must depart on opposite sides of the same aligned frame with matching deck widths. This keeps full-length guardrails attached through the seam and suppresses the extra turnout deck. The routing path remains available to vehicles. At junctions and interior branches, the existing openings continue to apply. Continuous decorations now sample the exact opening boundaries.

## Verification

The before-and-after Blender renders use mesh data from a two-lane fixture with a wall segment, a floor ramp and full-length illuminated guardrails on both links. Magnetic.2 generated 48 extra turnout faces in the fixture. Magnetic.3 generates zero and both guardrails reach the shared cross section. The regression checks that a routing turnout can still be computed.

Stock NeoForge verification passed 408 unit tests and 97 required dedicated-server GameTests, including the multi-level wall junction. The reported world's save and shader settings were unavailable. Youer and Complementary Reimagined were not exercised for this patch.

## Update

Replace the previous Create: Roads JAR on the client and server. Existing links regenerate their meshes from the saved network. Save data formats and protocol 34 carry forward.
