# Create: Roads 2.1.0-dev3 — Arrow correction patch

Minecraft **1.21.1** · Java **21** · NeoForge target **21.1.248**. Continued from **2.1.0-dev2** in a separate source checkpoint. No new dependency, roadside decoration feature, save schema or network protocol.

## What changed

- Replaced all eight arrow silhouettes: Straight, Left, Right, Straight + Left, Straight + Right, Left + Right, Merge Left, Merge Right. Original continuous vector outlines use consistent stems, distinct turn arms, curved bends and separate heads. They are American-inspired original artwork, not a claim of exact regulatory drawing dimensions.
- Fixed the horizontal coordinate handedness. The road sample's lateral vector points toward physical left; the artwork x-axis is driver-right. The previous projection mirrored asymmetric arrows. New tests inspect actual world-space paint in both travel directions. The same correction makes lettering read without a horizontal reflection.
- Road arrows now use triangulated vector geometry instead of the old 64×128 raster-run rectangles. Gallery masks are generated from the same outline, so gallery and road shapes stay consistent.
- Large/rotated arrows are clipped against the lane region in spline coordinates before draping. They are no longer squeezed to the boundary by clamping every vertex. Portions outside the lane or road ends are intentionally cropped.
- Subdivided triangles follow road curvature, slope, banking and the existing junction paint-height path. Markings stay cosmetic and do not change road collision.
- Retained dev2's two-way taper validation, outside-shoulder selection fix, gallery validation, per-lane colors, crosswalk editor, presets, server history and Phase 1 junction fixes.

## Validation

| Check | Result |
| --- | --- |
| Full unit suite | **301 passed**, no failures/errors/skips; 9 added cases beyond dev2's 292 |
| Arrow regressions | Driver-relative left/right, connected outlines/no accidental holes, exact flat-mesh area, rotated/scaled lane clipping, curves/slopes/banking |
| NeoForge 21.1.248 + Immersive Vehicles 24.0.0 | **56 required GameTests passed** |
| Youer build 920 / 1.21.1-e3158632 / NeoForge 21.1.252 + IV 24.0.0 | **56 required GameTests passed**, no additional plugins |
| Youer with final JAR, no QA agent | Normal startup and clean shutdown passed |
| Native Minecraft client | Full previous paint/transition workflow and dev2 UI regressions passed; all eight arrows captured in forward and reverse one-way fixtures |
| Save / reopen / dimensions | Artwork and two-way taper retained, Nether isolation and Overworld resynchronization passed |
| Distribution | CRC/resource/version/class-byte checks passed; opt-in client QA classes excluded |

The automated orientation test failed on the previous projection (a left arrow occupied the driver's right). During development, outline validation also rejected a disconnected merge-head draft; the neck overlap was corrected before the passing final tests. The finished mesh close-up sheet is generated directly from the test's triangle vertices. Native screenshots use vanilla Minecraft rendering with software OpenGL. These are focused scripted integration checks, not a human playtest or shader-pack verification.

Final JAR SHA-256: **e062ab0c0bdcdaa7c6f049b5addfa92cbf5cafef2ac87fadce22b8caf45614d5**.

## Installation / saved worlds

1. Back up the world and stop client/server. Replace the old Roads JAR with **2.1.0-dev3** on both, leaving one Roads JAR per mods directory.
2. Minecraft 1.21.1 and Java 21 remain required; the NeoForge build target stays 21.1.248. Exact Youer runtime tested above.
3. Existing new-generation lane stickers retain their UUIDs, lane, station, scale, rotation, offset, color and text data. Their derived meshes rebuild with the corrected artwork after restart; no replacement placement or conversion is required.
4. Asymmetric artwork and lateral offsets now follow the corrected driver-relative horizontal axis. This intentionally changes the previously mirrored appearance. Oversize/rotated designs can be cropped at a lane edge; reduce scale or move the offset to show the entire arrow.
5. Schema **12**, protocol **15** remain unchanged. This patch adds no data fields. Pre-dev1 builds still cannot preserve the artwork introduced by dev1; retain backups for downgrades. The retired legacy Roller/sticker tombstones remain retired.

Use the existing new Paint Roller (`create_roads:road_paint_roller`). Lane Stickers and Crosswalks remain separate tabs. No new decorations or tunnel changes are included.

## Remaining limits

- The user's exact scene has not been supplied in this turn. The projection/silhouette issues were reproduced from source and native fixtures; confirm the visual result in the affected world.
- Complementary Reimagined, the full user mod/plugin/vehicle pack, physical keyboard/clipboard and OS Japanese IME remain unverified.
- The known short, steep 3D ramp shoulder/height seam and crowded old dashed junction guides remain unresolved.
- The gallery is still a small pixel-based Minecraft UI thumbnail; the road arrow itself uses vector triangles. This patch does not redesign the menu.
- No FPS, large-network conversion or mesh-generation speedup is claimed. Vector clipping adds work only during changed paint-mesh generation; the existing async/cache paths remain.
- Existing conservative road collision, paint proximity targeting and session-local 20-operation history retain their previous limits. No traffic AI or exact marking-standard compliance is claimed.

## Build / reproduce

```sh
./gradlew build --max-workers=1 -Dorg.gradle.parallel=false
./gradlew runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar
./gradlew -I tools/paint-qa/pavement.gradle runClient
./gradlew -I tools/paint-qa/pavement.gradle runClient -PqaReopen=true
```

Java 21, Windows users: gradlew.bat. Output: `build/libs/create_roads-2.1.0-dev3.jar`. Youer opt-in test-agent instructions remain in tools/youer-qa. No host adapters, Youer or IV binaries are bundled. Font licensing remains under THIRD_PARTY_NOTICES.md and assets/create_roads/paint2/OFL.txt.

Evidence: `docs/arrow-update-validation`. Earlier paint reports are retained as historical checkpoints. The SVG in that folder is the actual mesh inspection export; PNG and native screenshots are provided in the preview gallery.
