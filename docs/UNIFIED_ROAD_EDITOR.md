# Create: Roads 3.0.0-dev6-universal.2

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Use matching JARs on client and server. Protocol 35 and the existing save formats carry forward.

## Edit either road type

Hold the Road Hammer and aim at a conventional or magnetic spline. Press R to edit the selected segment. Both use Road Shape, Road Customization, and Roadside Décor in the same screen. The shared Shape controls start with lane count, lane width, shoulder width and end lanes. Road-specific features such as magnetic boosts and conventional Copycat surface textures appear only for their road type.

## Set a décor style

Pick a preset in Roadside Décor. Choose **Add layer** to place it, or select an existing layer and choose **Apply preset to layer** to change its style while retaining the layer, side and coverage. Use the same edge, coverage, spacing and color controls on either road whenever the selected décor supports them. Both can choose Guardrail, Barrier, Streetlight and Metal railing. The selected road supplies the matching model. Conventional roads also show their lanterns, wood fences and reflector posts. Magnetic roads also show their directional panels, ribs and LED strips.

Magnetic presets supply their own primary and light colors. Pick custom colors from the shared palette afterward. Apply commits the staged edits. Cancel discards them. Existing saved decorations retain their parameters unless edited.

## Verification

The Java build, 410 unit tests, and all 99 dedicated stock NeoForge GameTests passed. The Hammer uses the existing conventional and magnetic editing transactions. Youer and shader packs were not tested for this checkpoint.
