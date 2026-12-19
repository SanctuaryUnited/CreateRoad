# Chevrolet Corvette C8 Convertible

The C8 is a two-seat Street vehicle in Create: Roads 3.0.0-dev6-universal.30 for Minecraft 1.21.1, NeoForge 21.1.248, and Java 21. Use matching releases on client and server.

1. Find **Chevrolet Corvette C8 Convertible** in the **Construction Tools** creative tab or use `/give @s create_roads:corvette_c8_convertible`.
2. Place it on a flat, clear section of road and take the driver's seat. Press **R** by default to open Sanctuary Customs.
3. Open **Body Paint**. The Primary row changes the body and matching seat accents. The Secondary row changes the aero trim, windshield surround, and side intake trim. Both rows offer all 16 Minecraft dyes. **Original Finish** restores orange bodywork and black trim for the selected row.
4. While stopped on solid ground, use the **Left-hand drive / Right-hand drive** control to switch driving sides. This moves the steering wheel, both seating positions, and the driver's first-person camera.
5. Use the existing client **Smooth / Voxel** vehicle setting to select the rendering style. Both models use the same dimensions and wheel pivots.

This version models the convertible with its roof down. The second visual pass reshapes the front and rear corners, refines the fender shoulders, and curves the windshield frame. The C8 uses the shared V8 audio. The supplied Blender project has Smooth and Voxel scenes, each with front, rear, and side cameras. Paint materials carry their in-game paint channel names. The project renders the same authored meshes that the Blender script exports to the game.

To regenerate the vehicle meshes and Blender file from the source, run `blender -b --python tools/vehicles/model_corvette_c8.py -- /path/to/output`. Add `--no-render` after the output path to skip the preview rendering.
