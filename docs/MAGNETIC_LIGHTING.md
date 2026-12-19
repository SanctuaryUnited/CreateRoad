# Create: Roads 3.0.0-dev6-universal.3

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248.

## One Road Hammer

Aim at either road type and open the Hammer with R. The same editor shows **Road Shape**, **Road Customization** and **Roadside Décor**. Both road types use the same décor preset picker, layer, side, coverage and color controls. Guardrail, Barrier, Streetlight and Metal railing are shared choices. The road type supplies the model and the remaining compatible styles. **Apply preset to layer** changes the style while retaining the existing layer, side and coverage. Magnetic boost settings and conventional surface textures remain contextual.

## Magnetic lane glow

Magnetic lane dividers now use the same full-bright lighting path as the cyan edge strips, carrying the existing white divider color through standard magnetic curves and changes of orientation. The Divider lines switch still controls their visibility. Asphalt-side transition markings use normal scene lighting. The lane dividers and edge strips use a separate unlit emissive draw, while the solid deck still submits depth and receives normal light.

## Track shadows

Opaque magnetic geometry now draws directly from the solid-terrain stage while its framebuffer and shader program are active, using the same insertion point as conventional splines. This makes the physical deck and attached geometry available to shader shadow passes that invoke the solid-terrain callback. The magnetic selection and construction holograms still render later. There is no projected or baked shadow overlay.

The exact Iris, Sodium and Complementary Reimagined build was unavailable. Shader shadow casting, receiving and pack-specific bloom are unverified. The unshaded client uses Minecraft's normal lightmap and face shading. Remote multiplayer was not exercised.

Install the same build on client and server. Protocol 35 and existing saved road data carry forward.

## Verification

The Java build, all 411 unit tests and 99 required dedicated NeoForge GameTests passed. The new mesh test checks the magnetic divider, edge strip, normal asphalt paint and solid steel material lighting modes.

The in-game nighttime capture verifies that the white dividers and cyan edge strips both remain visible on an unlit magnetic road. The client test also checked the three shared Hammer tabs, guardrail controls and color palette on conventional and magnetic roads.
