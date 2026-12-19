# Modular crossings, signals and street-running track

Create: Roads 3.0.0-dev6-universal.27 targets Minecraft 1.21.1, NeoForge 21.1.248 and Java 21. The multiplayer connection protocol is 50. Install the same mod version on client and server.

## Build a railway crossing

1. Lay a Create track across a conventional road spline at the same grade. The existing crossing generator creates the roadway infill and flangeways. The hardware is placed by the player.
2. Place a **Crossing Pole Base** near each approach, facing approaching traffic. Connect the **Crossing Pole**, **Railroad Crossing** crossbuck, **Crossing Hood Extender** and **Roof Crossing Lights** as needed. The lights can hang below the extender. Keep the controller and the active pieces connected through face-adjacent parts. Duplicate the assembly on the opposite approach if needed.
3. Place either **Crossing Gate with Lights** or **Crossing Gate without Lights** beside the base or another linked crossing block. The lit version has emissive red arm lenses. Both variants animate and use the linked warning cycle.
4. Right-click the base with an empty hand to check its link. Crouch-right-click with an empty hand to switch between **Low Bell** and **Fast Bell**. Right-click with a wrench to preview the selected bell. The low bell plays a single low note on each beat. Fast Bell raises both cadence and pitch.
5. Crouch-right-click the base with a wrench to cycle **Auto**, **Left** and **Right**. Auto reads the linked road's traffic side. Crouch-right-click the gate with an empty hand to reverse the sweep manually. Right-click it with a wrench to return sweep control to the crossing. Crouch-right-click the gate with a wrench to cycle its reach through Auto and 3–12 blocks.
6. Apply a redstone signal at the base to test the warning, arm movement and reset. Train-driven crossings need Create and its track data. Existing standalone signals, gates and crossbucks keep their registry identities.

## Build a signal assembly

Place a **Traffic Controller Base** near a spline junction for each approach you need to control. Use **Traffic Signal Poles**, a **Traffic Mast Arm**, a **Traffic Signal Head** and an optional **Traffic Turn Arrow**. Point the controller toward traffic and attach the heads through face-adjacent parts belonging to that controller, with the heads hanging beneath the mast if used. Right-click the turn arrow with a wrench to flip the sign. Turn arrows use the timing of their linked approach. Place the pieces from the Construction Tools creative tab or use their crafting recipes.

## Run Create trains along a street

Lay Create track parallel to the road, preferably along the median, at the same grade as the conventional road spline. Leave sufficient room for the rail flangeways. A sustained run inside the paved width gets derived infill while transverse track still generates a level crossing. At signalized junctions, the train approach holds the road phases red. Separate car and tram lane scheduling, station platforms and per-turn tram signal phases are outside this build. Create handles train routes and stops.

## Default roads and named décor

- In the Road Hammer, use **Save as My Road Default** in the appearance controls. Conventional and magnetic roads keep separate local profiles. New roads have truss supports off by default. The default magnetic guardrail is one layer for both sides.
- Under **Décor → Named décor presets**, name and save the current layers. Rename, copy or remove a preset, use it as the default for future construction, or stage it with **Replace Décor** or **Add Layers**. Review and apply the road edit to commit the staged changes.
- Use the layer controls to name, enable, duplicate, reorder and split supported layers by side. Layer intervals, spacing, paint and style retain their type-specific controls. Guardrails and supported roadside pieces expose an edge offset.
- Local profiles are stored in `config/create-roads-presets.snbt`. The reset controls in `/roads client settings` restore construction defaults while keeping named presets available. Existing world roads retain their installed layers and settings.

## Blender preview

The three scenes show the railway parts, traffic parts and an assembled crossing. The block meshes, emissive lens values and crossbuck textures come from the mod assets. Blender stages the road, rails, example gate poses and lighting. The fixture palettes approximate vanilla blocks. The scene does not depict a live Create train run.
