# Create: Roads 3.0.0-dev3 — three-way arrow branch

Adds **Three-Way Arrow Branch** to the Road Markings creative tab and modular Paint Roller pattern selector. Put this center piece above a neck, then place separate heads above it and to its left/right. This makes a **straight + left + right** arrow. Extend any arm with more neck pieces if needed. Each piece remains independently rotatable, dyeable and removable. The original two-way fork and other parts are retained.

Use Minecraft1.21.1 / Java21 / NeoForge21.1.248. Install matching dev3 JARs on client and server after a backup. **Protocol22** protects the expanded blockstate palette. Spline schema16 and hybrid SavedData v1 remain unchanged. Existing markings are preserved; no automatic migration or deletion. Restore a pre-update world backup when downgrading.

Build/test: `./gradlew build` and `./gradlew runGameTestServer`. The production output is build/libs/create_roads-3.0.0-dev3.jar. Optional asset regeneration is `python3 tools/generate_arrow_pieces.py` (Pillow), but generated assets are already included.

This remains an experimental partial3.0 overhaul. See THREE_WAY_ARROW_PATCH.md for actual verification. README-3.0.0-dev2.md and HYBRID_3_STATUS.md contain the retained hybrid/piece controls and broader unfinished features; their version-specific installation/protocol references are historical.
