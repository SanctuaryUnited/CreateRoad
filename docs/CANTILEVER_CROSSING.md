# Cantilever railway crossing

Create: Roads 3.0.0-dev6-universal.28 adds the modular cantilever crossing. Use matching client and server releases. The new blocks are in Construction Tools and have crafting recipes and drops.

1. Place the **Crossing Pole Base** on the curb for a given approach. Stack **Crossing Pole Warning Lights**, the optional **Crossing 2 Tracks Plaque**, and the **Railroad Crossing Crossbucks** on the base in that order. The plaque is a manually placed sign. Attach either gate variant beside the base or connect it with conduit.
2. Place a **Crossing Gantry Footing** slightly behind or outside the curb assembly, along the same approach. Stack **Crossing Twin Gantry Mast** blocks and top them with the **Crossing Gantry Bracket**. The ladder is modeled as part of the mast. Leave enough vertical clearance for the vehicles using the road, measured to the bottom of the hanging signal.
3. Extend **Crossing Hood Extender (Open Truss)** blocks sideways over the approach. Finish with a **Crossing Truss End** and hang **Crossing Overhead Warning Lights** directly underneath it. The extender grows in the axis perpendicular to its facing. Face the overhead and curb lights toward approaching vehicles. For the mirrored layout, rotate the end piece to put its cap outside the span.
4. Connect the curb controller to the gantry footing using **Crossing Signal Conduit** blocks in a face-connected run underneath the ground. One controller powers both warning heads and the gate for that approach. Give the opposite approach its own controller and assembly. The default traversal budget is 128 connected parts per signal.
5. Power the base with redstone to check that both heads flash together and the gate lowers. Remove power to check that all reset. Along an automatic Create crossing the linked zone supplies train detection. For left-hand roads, mirror the block layout. Crouch-right-click the base with a wrench to set Auto, Left or Right gate sweep. For a manual sweep override, crouch-right-click the gate with an empty hand.

Existing crossing blocks keep their registry IDs. Existing extenders, bases, poles, modular gates and overhead heads use the refreshed models automatically. Place the twin mast, end cap, conduit, and separate curb head when building the new layout. See `CROSSINGS_AND_PRESETS.md` for earlier configuration controls.

The Blender file shows the in-game block meshes and textures with staged pavement, rails, lighting, and a lowered gate.
