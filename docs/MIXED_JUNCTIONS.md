# Create: Roads 3.0.0-dev6-universal.4

## Build and edit a mixed branch

1. Connect the conventional leg through its road anchor as usual. Use the same conventional anchor as one endpoint of the magnetic branch. Connect it to a magnetic-mode Universal Road Anchor using the Hammer, then confirm the preview.
2. The asphalt follows the branch through the part of its deck that still overlaps the connected road at grade. After the whole width clears, the amber transition appears before the steel deck and cyan perimeter inlays. A direct end-to-end connection retains the short transition. The same layout is calculated when the endpoints are selected in reverse order.
3. Open the Road Hammer on a magnetic link and choose **Road Customization**. With markings enabled, set **Median** and, on roads with more than two lanes, **Dividers**. Both offer None, Dashed, Short dashed, Single solid, Double solid, Solid and dashed, and Double dashed. Select **Apply** to save the settings.

## Lighting and limits

Magnetic lane markings remain emissive. In Iris's shadow pass, the solid deck and physical attachments still draw. Separate lane-paint meshes, magnetic boost/transition overlays, and conventional material and snow overlays are skipped in the shadow pass so they do not cast separate shadows onto the driving surface. The supplied shoulder artifacts still need verification in Complementary Reimagined. The in-game screenshots were captured without a shader pack.

The approach is a surface change. Magnetic grip and vehicle navigation still use the existing spline. Transition placement is derived from conventional roads sharing a control-point anchor with the selected magnetic link. Overpasses at a different grade and independent crossings do not extend the asphalt approach.

## Existing worlds

The new patterns are optional fields in existing magnetic link data. Legacy links with visible markings use a double-solid median and dashed dividers. Previously hidden markings stay hidden. Conventional roads with automatic medians now use double solid. Explicit conventional markings, anchors, road IDs and decoration layers carry forward. Install the same JAR on both client and server because this checkpoint uses protocol 36.

## Verification

The stock NeoForge 21.1.248 client rendered the asphalt fork and the separate magnetic median and divider controls. The screenshots came from that running client. Unit tests cover fork clearance in both build directions, a direct join, a vertically separated road, pattern serialization and the generated emissive strokes. The dedicated-server suite checks both patterns through an authoritative Hammer edit and a SavedData round trip.

All 414 unit tests passed. All 99 required GameTests passed on a fresh test world. An earlier run on a reused test world failed the existing automatic wall-junction test. Its cause was not isolated.
