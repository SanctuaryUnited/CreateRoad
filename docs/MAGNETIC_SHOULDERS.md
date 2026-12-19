# Create: Roads 3.0.0-dev6-universal.7

## Magnetic shoulders

Set the shoulder width in **Road Hammer → Road Shape**. The strip at the edge of the main driving deck stays beside the lanes. A second strip marks the outside of the shoulder, inboard of the guardrail. With zero shoulder width, the road uses one edge strip. The strips follow the road's bank and roll, and fork geometry carries both across the joined perimeter while the road mouths stay open.

Use **Road Hammer → Road Customization** to set **Lane edge LEDs**, **Shoulder edge LEDs**, and **Shoulder steel** separately with the Minecraft dye palette. Both strips default to cyan, with darker steel between them. Existing edge tints populate both new LED fields until edited. **Reset colors** restores the default magnetic palette. Amber transition bands and gold boost bands retain their fixed colors.

## Solid barrier

In **Road Hammer → Roadside Décor**, choose **Barrier**. Use **Apply preset to layer** to replace a selected guardrail, or **Add layer** to cover a chosen span. A barrier suppresses an overlapping magnetic guardrail only on its selected side and coverage. Moving or removing the new layer reveals the underlying guardrail again.

The wall begins at deck level, follows the track orientation, and ends with steel caps. Its recessed light strip and solid shell have separate **Barrier LEDs** and **Barrier steel** colors. Vehicles under magnetic grip collide with the wall as they sweep along the track. The collision uses the same wall slices as the render and updates when a layer is removed. The conventional road and décor pipelines retain their prior behavior.

## Install

Minecraft 1.21.1, Java 21 and NeoForge 21.1.248. Install the same protocol 39 JAR on client and server. Existing road, attachment, and truss data require no world conversion.

## Verification

All 420 unit tests and all 103 required dedicated NeoForge GameTests passed. New cases cover strip placement at zero and nonzero widths, banked and inverted strip geometry, independent saved colors, barrier overlap with the existing guardrail, and live magnetic vehicle collision before and after deleting a barrier. The stock client rendered the banked fixture and exercised the new color controls. Youer, remote multiplayer, and Complementary Reimagined remain unverified.
