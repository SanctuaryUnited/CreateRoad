# Create: Roads 3.0.0-dev6-universal.17

Minecraft 1.21.1, NeoForge 21.1.248, Java 21. Install the same release on client and server. This update preserves the existing road save format and network protocol.

## Automatic streetlights

Streetlight fixtures on conventional and magnetic splines turn on at 13,000 world ticks and turn off at 23,000. The lamp surfaces and the block light they cast follow the same clock. Existing streetlights switch automatically. Dimensions with no skylight keep their streetlights on. Tunnel lamps and magnetic guidance LEDs keep their existing lighting behavior.

Lamp switching uses the existing bounded server lighting queue. It does not rebuild road meshes at dawn or dusk, and the light manager only removes nodes it owns. Very large networks can take several ticks to finish updating.

## Railway crossings

Build a regular road spline across level Create track, then place a Railway Crossing Gate on each incoming shoulder about three to five blocks before the outer rail. The lamp faces oncoming traffic. Use an empty hand to check the link, or crouch and right-click to reverse which way the arm extends. A linked gate sizes its arm for the lane bank, up to 12 blocks.

Crossing lamps alternate before the striped arms lower. The crossing plays two pitches of Minecraft's Note Block Bell. Both gates stay closed until the last train clears the crossing and the release delay expires. Gates accept redstone, including when unlinked. Place Railway Crossbucks alone for a passive crossing.

The automatic sensor estimates advance notice from the Create carriage's current heading. Tight bends and switches close to the crossing can shorten the warning window. Redstone input can extend the warning there.

## Traffic signals

Place Traffic Signal heads at the incoming stop lines of a regular spline junction, facing approaching drivers. Roadside and overhead supports can be built from ordinary Minecraft blocks. Install heads on both axes to activate the fixed green, amber, and all-red cycle. Opposing approaches can share green. Conflicting paths and blocked receiving lanes still wait.

Routed traffic and steering assist react to linked signals and crossing gates. A nearby closed gate can hold traffic movements that would queue toward the tracks. Signals, crossbucks, and gates are available in Construction Tools and have survival recipes.

## Compatibility

Existing tunnels, retaining walls, roadbeds, and block-claim hooks from .16 are included. The original road mesh and automatic crossing surface continue to operate independently of placed signal equipment. Live Youer and PlotSquared deployment verification remains open.

## Verification

- 439 unit tests passed.
- 116 dedicated-server GameTests passed on NeoForge 21.1.248 with Create 6.0.10. Fixtures cover streetlight day/night switching on both road types, independent tunnel lighting, opposing greens, redstone gate timing, and a two-track Create crossing.
- The Minecraft client fixture confirmed the daylight lens goes dark, the nighttime lens emits, and the matching block light nodes synchronize. See the side-by-side in-game capture.
