# Magnetic inversions

Create: Roads `3.0.0-dev6-universal.21` targets Minecraft 1.21.1, Java 21, and NeoForge 21.1.248. Use .21 on the client and server.

## Build a preset

1. Place an unconnected Universal Road Anchor in Magnetic mode or use an unused Magnetic Road Anchor. Set the anchor's pitch and roll to zero relative to its mount. Point its yaw toward the direction you want to enter the inversion.
2. Hold the Road Hammer, aim at Anchor A, and press **R**. Open **Inversions**, choose a preset, and adjust length, height, or sideways span in blocks. The lane count and lane width come from your current Hammer settings. The sideways span scales the shape independently of the driving width.
3. Press **Apply** to open build confirmation. Choose terrain preparation, then select **Confirm Preview & Build**. The server places Anchor B with the preset's position, mounting face, and yaw, and builds the spline in the same edit. The exit block must be open and loaded.
4. Cancel in the confirmation screen to return to the draft. Undo removes the spline and its automatically placed anchor together. If you connect another road to Anchor B first, disconnect that road before undoing the inversion.

The presets are Vertical Loop, Corkscrew, Barrel Roll, Half Roll, Half Loop, Half Corkscrew, Corkscrew → Half Loop, and Half Loop → Half Roll. Mirror flips the sideways layout and roll direction. By default the half loop reverses travel direction at an inverted exit, while the half corkscrew exits inverted while continuing forward. A half loop followed by a half roll comes back upright.

The Inversions tab is available only while the selected magnetic anchor has no connections. Built inversions use the regular magnetic Hammer editor for lane and style changes and carry a fixed preset shape. To change the preset or its dimensions after construction, remove that segment and start again from the freed anchor.

## Saves and servers

The preset and dimensions are stored on the single magnetic link. Existing inversion saves continue loading. Match .21 on clients and servers because automatic anchor placement changes the build request semantics.
