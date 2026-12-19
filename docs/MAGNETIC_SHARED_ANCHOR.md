# Create: Roads 3.0.0-dev6-branch.2

Minecraft 1.21.1, NeoForge 21.1.248, Java 21.

## Build a magnetic fork

1. In Creative, place Magnetic Road Anchor A at the split. Point it along the direction in which the branches initially leave the split. Place B and C on either side farther ahead and aim their headings along the respective exits.
2. With the Road Hammer, right-click A. Aim at B for the green preview and right-click B once to build.
3. Right-click the same A again and aim at C. The preview includes the shared junction deck. Right-click C once to build the second branch.
4. To feed the split, place an approach anchor behind A and connect that anchor to A. The three arms use the same shared deck and the approach has routes to both branches.

Press R while previewing to open the Hammer editor, or sneak-right-click to cancel. Give wide branches enough room to diverge and avoid sharp inside-edge bends.

## Changes

A two-arm magnetic anchor now generates a junction deck when both arms depart in the same direction. The server validates that deck before committing the second link. An aligned two-arm through connection still uses its ordinary shared cross section. The same construction workflow continues to support three or more arms. Branch.1 hover-to-commit controls and Magnetic.4 walking and sprinting carry forward.

The two-branch deck is derived from the existing saved links using the existing rounded junction mesher. World save formats and protocol 34 carry forward. Use matching client and server JARs.

## Verification

408 unit tests and all 99 required dedicated NeoForge GameTests passed. The new test places A → B, A → C, and then connects an approach. It checks both exits, save round-trip, and deck updates after removing the approach and the second branch. Existing aligned-wall seam and four-arm wall-junction coverage passed. Exact Youer, remote multiplayer, and Complementary Reimagined were unverified.

The native Minecraft test verified that the normal Hammer controller commits A → B and A → C on one destination click each. The second hover showed the shared deck, and both completed branches synchronized from the integrated server. The Blender preview uses actual meshes exported for the two-branch and three-arm layouts. The shared hub still uses the existing plain junction finish, with lane markings visible on the arms.
