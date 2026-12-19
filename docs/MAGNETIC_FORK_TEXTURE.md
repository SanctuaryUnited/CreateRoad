# Create: Roads 3.0.0-dev6-branch.3

The shared magnetic fork driving surface now uses the existing magnetic steel texture. UVs are aligned to the junction's local frame, with one tile per block in that plane. The renderer clips the existing surface triangles at texture tile boundaries so the atlas tile repeats across the deck. Sidewalls, underside and cyan inlays retain their materials. The junction takes the surface tint from its mesh-owning link.

Both shared-anchor layouts use this finish. Build A → B and A → C first, then connect the approach to A if desired. The texture appears on existing compatible shared-anchor forks on reload. The shared area keeps its existing marking layout.

Minecraft 1.21.1, NeoForge 21.1.248 and Java 21. Install matching builds on client and server. Save schema and protocol 34 carry forward. The open-ended intermediate deck docking geometry is outside this shared-anchor texture change.

## Verification

All 99 required stock NeoForge GameTests passed. The geometry regression verifies tile coverage, atlas bounds, tint, and block-scale UVs. Blender renders show the two-branch fork and the fork with an approach using mesh data from this build. Complementary Reimagined and Youer were not exercised.
