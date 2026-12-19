# Native gallery regression

Opt-in Java 21 / Minecraft client test, excluded from distributed JARs.

Run `./gradlew -I tools/gallery-qa/gallery.gradle runClient` with a working OpenGL display. It requests a 1920x1080 window and GUI scale 4, opens the actual Paint Roller and verifies visible cards on the initial page, all 16 symbols through paging, arrow category, search/clear, click/preview/Apply/Undo/Cancel, and resizing to GUI scale 3 and back to 4.

Require a successful process exit and `tools/gallery-qa/output/gallery.status` starting PASSED. The base road is seeded directly into the integrated server; card selection and painting use actual widgets and the server edit queue. The test creates a disposable flat world. Native screenshots are vanilla rendering; no shader-pack verification is claimed.

Pure GalleryLayoutTest cases cover logical heights 240–1080, the original 1080p / GUI scale 4 visibility failure, paging completeness and resize capacity. Native tests do not replace a manual ergonomics review.
