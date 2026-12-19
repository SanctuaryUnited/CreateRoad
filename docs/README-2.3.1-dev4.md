## Latest patch: 2.3.1-dev4

Island shoulder clipping, continuous matching solid perimeter markings and closed guardrail seams. See ISLAND_BOUNDARY_FIX.md for tests, install instructions and actual limitations. 379 unit tests and 69 stock NeoForge GameTests with/without Create passed. Exact Youer/native/shader/IV tests were not repeated. Schema 16 / protocol 19 unchanged. Lithium remains incompatible in the reported setup.

# Create: Roads 2.3.1-dev3 — Matching guardrail joins

Matching authored decorations now follow one shared junction exterior with common corner frames, complementary clipping, single geometry ownership and coordinated posts. The full-width Create railway crossing fix is retained.

Install matching client/server JARs after a backup and restart. Schema 16 / protocol 19 remain unchanged. Minecraft 1.21.1 / Java 21 / NeoForge target 21.1.248. Read [DECORATION_BOUNDARY_FIX.md](DECORATION_BOUNDARY_FIX.md) for installation, testing, limitations and remaining visual review. Older release notes below are historical.

---

# Create: Roads 2.3.1-dev2 — Full-width crossing fix

Fix automatic crossing panels stopping at internal Create track nodes before reaching the remaining lanes. Detection now follows connected graph edges before clipping panels to the full road surface and shoulders. Divided-road medians stay open; disconnected tracks are kept separate.

Install matching client/server JARs after a backup and restart. Existing crossings recalculate automatically; schema 16 / protocol 19 remain unchanged. Minecraft 1.21.1 / Java 21 / NeoForge target 21.1.248. Create remains optional.

Read [CROSSING_WIDTH_FIX.md](CROSSING_WIDTH_FIX.md) for the root cause, current tests, installation, building and limits. [AUTOMATIC_CROSSINGS.md](AUTOMATIC_CROSSINGS.md) retains the general workflow. Older release notes below are historical.

---

# Create: Roads 2.3.1-dev1 — Automatic Create crossings

Create standard train tracks crossing a road at the same elevation now automatically generate crossing infill, approach panels and server collision. Works from either build order and follows sampled curved track connections. Track removal and road elevation edits update the derived crossing; overpasses/underpasses stay separate. Create remains optional.

Install matching client/server JARs on Minecraft 1.21.1 / Java 21. NeoForge build target stays **21.1.248**. Read [AUTOMATIC_CROSSINGS.md](AUTOMATIC_CROSSINGS.md) for setup, alignment, building, migration and limits, and [CROSSING_TEST_RESULTS.md](CROSSING_TEST_RESULTS.md) for current verification. Schema 16 / protocol 19; back up the world before upgrading.

Historical release notes follow.

---

# Create: Roads 2.3.0-dev1 — Phase 3

Minecraft 1.21.1 · Java 21 · NeoForge 21.1.248 build target. Install the same JAR on clients and server.

Phase 1/2 approval was provided by Jonny before this update. This patch continues 2.2.0-dev2 without replacing its anchors, splines, lane paint, parking, Wand or Axe.

See [PHASE3_GUIDE.md](PHASE3_GUIDE.md) for the new Roller/overpass workflow and [PHASE3_TEST_RESULTS.md](PHASE3_TEST_RESULTS.md) for the actual verification and remaining limits. Back up your world before upgrading.

# Create: Roads — 2.2.0-dev2

Continuous matching-color junction paint, flexible multi-aisle parking and background generation.

Read [PARKING_EXPANSION.md](PARKING_EXPANSION.md) for workflow, installation, migration, building and limits. Current verification is in [PARKING_EXPANSION_TEST_RESULTS.md](PARKING_EXPANSION_TEST_RESULTS.md).

Earlier notes below are historical.

---

# Create: Roads — 2.2.0-dev1

Vertical text and numbers, lane-locked sticker placement, and the first simple paved parking lots.

See [PARKING_AND_PLACEMENT.md](PARKING_AND_PLACEMENT.md) for the workflow, installation, building, migration and actual limitations. Current test evidence is in [PARKING_TEST_RESULTS.md](PARKING_TEST_RESULTS.md).

The following older release notes are retained as history.

# Create: Roads — 2.1.0-dev4

Minecraft 1.21.1 · Java 21 · NeoForge **21.1.248**. Lane Sticker gallery visibility fix, continued from dev3.

The gallery now fits Minecraft GUI scale: three cards per page at 1920×1080 / scale 4, six at scale 3, with paging above the cards. Search, categories and selection work at the reported size. Existing arrow assets, placed stickers, paint, crosswalks, transitions and road data are retained.

Install matching client/server JARs after a backup, leaving one Roads version. No migration: schema 12 / protocol 15 unchanged. Use the existing new creative Paint Roller (road_paint_roller), then Lane Stickers. Page arrows are above the thumbnails; lower editing controls still scroll.

Build with Java 21: ./gradlew build --max-workers=1 -Dorg.gradle.parallel=false (Windows: gradlew.bat). Output: build/libs/create_roads-2.1.0-dev4.jar.

See GALLERY_FIX_TEST_RESULTS.md for 313 unit tests, 56 required server tests per tested runtime, native scale-4 selection/Apply checks and paint/save/reopen regression results. Complementary shaders/full user pack/OS IME remain unverified. The short steep ramp seam remains. Earlier reports are historical. Font licensing remains included.
