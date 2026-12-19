# Create: Roads 2.1.0-dev4 — Lane Sticker Gallery Fix

Minecraft 1.21.1 · Java 21 · NeoForge build target **21.1.248**. Continued from 2.1.0-dev3 in a separate checkpoint. No new dependencies or data migration.

## Reported bug and cause

At 1920×1080 with GUI scale 4, Minecraft's logical screen is 480×270. The old gallery put its first 68-pixel card at y=138, but excluded a whole card whenever its bottom reached the content boundary at y=186. Its bottom was 206, so **every initial card was omitted**, including backgrounds and labels. The art assets were present; the layout hid the widgets. The user's screenshot matches this state. Scrolling or reducing GUI scale could expose them, but this was not an acceptable default.

## Fix

- Combine lane selection and category controls into one row; combine search entry and Search into another.
- Put Previous / Page / Next controls **above** the cards, where they remain reachable at the supported logical heights.
- Fit the number of card rows to logical screen height. At 1080p / scale 4, show **three cards per page**; at scale 3, show **six**. All **16** symbols remain reachable. The smallest normal logical height, 240, uses shorter cards.
- Resize thumbnails and label placement with the cards instead of using a fixed 68-pixel layout.
- Empty searches show No Matching Stickers and Clear Search controls. Category/search/page actions return to the top of the gallery.
- Preserve the dev3 arrow artwork, saved stickers, colors, lane settings, crosswalks, world data and other tool workflows. No renderer, collision or server synchronization implementation changed.

## Verification

| Check | Result |
| --- | --- |
| Full unit suite | **313 passed**, no failures/errors/skips; 12 new gallery layout cases |
| Layout cases | Logical heights 240, 270, 300, 320, 338, 360, 400, 540, 720 and 1080; exact old visibility failure; complete paging and resize capacity |
| Actual native Minecraft gallery | **1920×1080 / GUI scale 4**: three initial cards, all 16 reachable, arrows category, search/clear, selected card preview/Apply/Undo/Cancel passed |
| Native resize | Scale 3 shows six cards; returning to scale 4 keeps three and working paging |
| Full previous native paint workflow | Passed; lane color, arrows, Japanese EditBox text, independent line, presets, crosswalk, Undo/Redo and two-way Hammer taper |
| Native save/reopen/dimensions | Passed for artwork/transition retention, Nether isolation and Overworld return |
| Dedicated NeoForge 21.1.248 + IV 24.0.0 | **56 required GameTests passed** |
| Youer build 920 / 1.21.1-e3158632 / NeoForge 21.1.252 + IV 24.0.0 | **56 required GameTests passed**, no additional plugins |
| Final JAR on Youer without QA agent | Normal startup and clean shutdown passed |
| Archive/resource/class checks | Passed; CRC, version and production bytes checked; opt-in native QA drivers excluded |

The gallery native test seeds a base road, then uses actual Minecraft widgets and the authoritative edit queue to select, preview, apply and undo a sticker. It is not a mouse-driven human playtest. Native screenshots use vanilla rendering/software OpenGL. The previous paint workflow is a separate scripted integration fixture. The host's hidden Java process-command metadata required a local build adapter, and the cold Minecraft cache was restored; those adapters and external server/IV binaries are not runtime dependencies or bundled in the mod.

Final JAR SHA-256: **914c5de156902f1317643f15e66414fd1e4e164ec2979e7d5c10a1d159bef2ba**.

## Install

Back up, stop client/server and replace the old Roads JAR with **Create-Roads-2.1.0-dev4.jar**, leaving one Roads JAR per mods directory. Use matching builds on client/server. Keep Minecraft 1.21.1, Java 21 and the existing loader setup. The build target is still NeoForge 21.1.248; the exact Youer runtime above was tested.

Open the new Paint Roller → Lane Stickers. At GUI scale 4, use the left/right paging buttons above the visible cards to reach the rest. There is no need to recreate roads or stickers. Schema **12**, protocol **15** and stored artwork remain unchanged. Legacy retired sticker data stays retired.

## Remaining limits

- Complementary Reimagined and the full user mod/plugin pack remain unverified for this build. The supplied screenshot's missing-card cause is GUI layout, not missing art; this patch makes no shader-rendering claim.
- Menus still scroll for lower sticker properties; native GUI scale 3 and 4 were exercised, while other logical heights have automated layout coverage.
- Custom mods that force logical UI dimensions below Minecraft's normal 320×240 minimum are not tested.
- OS-level Japanese IME, physical clipboard input, the known short steep ramp seam, existing crowded dashed junction guides and conservative collision retain their previous limits.
- Parking lots, automated vehicles, race courses and Create timers remain future concepts; this patch adds none of them.

## Build and reproduce

```sh
./gradlew build --max-workers=1 -Dorg.gradle.parallel=false
./gradlew runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar
./gradlew -I tools/gallery-qa/gallery.gradle runClient
./gradlew -I tools/paint-qa/pavement.gradle runClient
./gradlew -I tools/paint-qa/pavement.gradle runClient -PqaReopen=true
```

Use Java 21 and gradlew.bat on Windows. JAR output: `build/libs/create_roads-2.1.0-dev4.jar`. Native QA needs an OpenGL display and creates disposable worlds. See tools/gallery-qa/README.md. Evidence is under docs/gallery-fix-validation; earlier validation folders are retained as historical records. Font license and notices are unchanged.
