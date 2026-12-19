# Create: Roads 3.0.0-dev5-magnetic.4

Minecraft 1.21.1, NeoForge 21.1.248 and Java 21.

## Walking controls

Move onto the driving side of a magnetic deck and use the usual movement keys. Hold your configured sprint key while moving forward to sprint. Movement and the camera use the road's local orientation. A continuous wall, ceiling or roll can therefore turn the player without requiring a different movement key. Jump to release magnetic grip.

## Changes

- Separate client and server grip by entity instance. Integrated singleplayer previously used the same entity ID for two different objects, which could replace local grip with a reference to the server's track.
- Use the player's body center to find contact on steep and inverted surfaces. Keep the existing foot acquisition path for entering a road.
- Walk directly across aligned shared sections, with a short ramp-up to walking or sprint pace. Releasing movement stops the player without coasting. Vehicle routing continues to use its existing logic.
- Keep the closest known connected surface as the server's projection after accepted vanilla movement packets.
- Add coverage for walking and sprinting through an inverted roll and sprinting up a wall through a shared anchor.

## Update

Replace Magnetic.3 with Magnetic.4 on the client and server. The patch uses the existing world save formats and protocol 34. The broader construction and infrastructure overhaul is pending. Exact Youer, remote multiplayer, and Complementary Reimagined need separate verification.

## Test results

Java 21 build and distributable archive checks passed. All 408 unit tests and 98 required dedicated NeoForge GameTests passed, including the magnetic wall sprint, inverted roll and existing movement-packet collision checks.

A native Minecraft client used the normal forward and sprint key mappings in a Survival test world with its integrated server. Over 18 ticks each, it climbed 3.66 blocks walking and 4.94 blocks sprinting, crossing the wall seam. The integrated server accepted the resulting position and retained magnetic support.
