# Create: Roads 3.0.0-dev6-branch.1

This checkpoint starts the infrastructure overhaul with the magnetic Hammer click sequence. It builds on Magnetic.4, including magnetic walking and sprinting.

## Construct a link

1. In Creative, select the source Magnetic Road Anchor with the Road Hammer.
2. Aim at another road anchor. The proposed deck appears in green.
3. Right-click the destination once to build. Press R while previewing a link from a magnetic anchor to open the Hammer's three-tab editor. Apply builds the staged result.
4. Sneak-right-click or use the cancel key to discard the selection.

Reuse an anchor for a continuation. Adding a third qualifying arm to the same anchor uses the existing shared junction deck. A conventional physical anchor can also be the source of a link to a magnetic anchor.

## Branch from a deck

Open the Road Hammer on a magnetic deck and choose **Start junction link here** at the intended station. Aim at an anchor or another magnetic deck until the green spline appears, then right-click to build. The destination is checked again at the click. If the source changed in multiplayer, the tool asks you to select it again. The server validates and commits construction using the existing road packets.

The conventional road controller continues to handle conventional anchor construction. This patch changes preview and confirmation behavior. Universal anchors, the wrench rotation gizmo, shared branch tessellation and shoulder infrastructure, automatic conversion and retapering, structures, and shader shadows remain open. Save formats and protocol 34 carry forward. Use matching client and server releases.

## Modified source

- `MagneticBuild.java` builds and caches the aimed anchor preview and confirms it on the destination click.
- `MagneticTools.java` previews explicit docked branches while aiming and rechecks the source and destination before sending the build.

## Verification

The Java 21 build, 408 unit tests and 98 required dedicated GameTests passed on stock NeoForge 21.1.248. One repeat run failed the existing automatic wall-junction fixture at a randomized far-world location. The same suite passed on retry. That inconsistency remains open. The patch has no server-side mesh or routing changes. Youer, remote multiplayer, and shader compatibility were unverified.

The supplied source checkpoint has no configured Git remote, and the connected GitHub search returned no accessible Create: Roads repository under SanctuaryUnited. No public release was made.

The integrated Minecraft client test observed the anchor and deck-branch drafts before their destination clicks, then received both constructed links from the integrated server. The screenshot shows the green branch preview and its confirmation prompt.
