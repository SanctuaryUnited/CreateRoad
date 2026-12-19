# Create: Roads 3.0.0-dev6-universal.11

## Road Hammer

In **Road Customization**, select **Copy Appearance** on the source, open the destination, and choose **Colors**, **Décor**, or **Colors and décor**. For decorations, choose **Replace layers** or **Add layers**. Preview the result and use **Apply** to commit, or **Cancel** to discard.

The clipboard carries colors and compatible decoration layers, including normalized coverage, spacing, side, and support settings. The destination retains its geometry, surface material, Copycat texture, and route connections. Across road types, standard paint colors map to the closest Minecraft dye where necessary. Some layers lack an equivalent on the destination. The preview reports skipped layers. Conventional lanes retain their marking patterns and existing artwork. Support mounts resurvey the destination terrain. Overhead spacing remains independently editable in **Roadside Décor → Support & Truss** when **Match Both Sides** is off.

## Magnetic traffic and assisted collision

The existing traffic spawner and schedules can use magnetic lanes. Ground connections use shared conventional-mode anchors and compatible headings. Magnetic junctions use their actual connected exits and turnout geometry. AI stays on the legal side of the median. Scheduled vehicles route to their next stop and can report an unavailable route. Ambient vehicles can spawn on magnetic roads and pick connected routes.

Assisted movement bypasses roadside décor and solid block obstructions in the active route sweep. Block collision and normal traction stay in place for manual driving. Driving and traffic retain entity collision and loaded-chunk checks. Conventional movement keeps the supporting road surface. Magnetic grip continues on its spline frame. The recovery path uses the last clear assisted position where it can still be occupied. The change applies to vehicle movement and leaves player movement and packet checks in place.

A tractor and its linked trailer can use magnetic roads. The trailer follows the tractor's recent path and keeps the hitch connected. Articulated buses use a separate rear pose on magnetic stretches. Routing checks lane width and filters sharp magnetic turnouts for long rigs. Use wider, gentler routes for long vehicles. The existing hitch pairs one tractor with one trailer. Multi-trailer road trains and exhaustive clearance certification for every vehicle and magnetic layout remain outside this build.

## Magnetic lights

The two barrier strips and the guardrail strip are now bands in the same side mesh as the steel. They share edges with the adjacent steel instead of using nearly coplanar overlay faces. The asphalt-to-magnetic taper remains.

## Installation and saves

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Install universal.11 on both the client and server. Protocol 42 carries the updated vehicle data. Existing road, traffic, vehicle, and support save data uses the same format. A saved schedule rebuilds its route from the available graph.

The exact Youer deployment, Complementary Reimagined, remote multiplayer, and the full vehicle-by-geometry matrix remain unverified.

## Verified

- 429 unit tests and 110 required stock NeoForge dedicated-server GameTests passed.
- New server fixtures cover a scheduled bus crossing from asphalt onto magnetic track, conventional and magnetic route obstructions, direct ambient spawning, ambient driving into an inverted section, and towing a single linked box trailer on magnetic track.
- A banked mesh regression checks that the barrier and guardrail LEDs share their longitudinal edges with steel.
- A native client fixture verified a magnetic-to-conventional colors and décor preview and confirmed that Cancel leaves the committed layers in place. The screenshots show the unshaded stock renderer.
