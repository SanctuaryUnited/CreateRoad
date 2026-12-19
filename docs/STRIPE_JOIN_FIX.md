# Create: Roads — Stripe Join Fix

Internal version **0.4.0-dev1+stripe-joins.1**. Minecraft 1.21.1 / Java 21 / NeoForge compile target 21.1.248. Built from the existing anchor checkpoint in a separate project folder; the original build is preserved.

## Fixed

Double-yellow and other continuous boundary stripes were being cut at a shared road anchor. Every graph connection contributed to the junction paint-clearing mask, even an ordinary two-arm continuation. Approach paint was regenerated only for junctions with three or more arms, leaving the visible blank strip in the first supplied screenshot.

The patch separates the paint-clearing mask from the physical junction geometry. Ordinary two-arm joins retain the original stripe mesh; true multi-arm crossings, branches and ramps retain intersection clearing. Participating road pairs are classified per graph node, so a nearby intersection sharing the same cached patch does not erase a continuation seam. The paint mask is cached across cosmetic edits. Asphalt, shoulders, physical junction bounds, collision and road identities are unchanged.

Solid/double stripes now reach their shared endpoint. Existing custom colors, widths and intentional dash gaps remain. This does not force different user-selected stripe styles to match, synchronize dash phase between all independent sections, or create connections between unrelated crossing roads. Sharp/discontinuous endpoint headings can still need manual adjustment.

## Validation — 2026-10-17 Pacific / 2026-10-18 UTC

| Check | Result |
| --- | --- |
| Unit suite | **179 passed**, zero failures/errors/skips, including seven new final-mesh regressions. |
| Dedicated NeoForge 21.1.248 + real IV 24.0.0 | **All 47 required GameTests passed**. |
| Exact Youer e3158632, bundled NeoForge 21.1.252 + IV 24.0.0 | **All 47 required GameTests passed**. Separate normal startup without QA agent passed; clean exit 0. No user plugins installed. |
| Native Minecraft client | **PASSED**: actual placed anchors, queued flat/curved-sloped sections, connection graph, normal player join, client synchronization, both yellow stripe footprints across the join and actual rendered capture. Vanilla rendering/software OpenGL. |
| Archive | Gradle verifyModArchive passed; final ZIP CRC check passed; no native QA classes. Client production classes match the packaged JAR byte-for-byte. |

The initial straight, curved/sloped/banked and reversed-section regressions all failed before the patch and passed afterward. Additional tests cover independent custom edges/median colors and widths, intentional dashed gaps, a continuation clustered beside a true intersection, and pavement reuse through cosmetic refresh.

Raw final logs/JUnit XML are under docs/stripe-validation. seam-reproduction.log intentionally records the original three failing tests. The final suite is green. The actual native capture is tools/native-qa/output/stripe-join-fixed.png; require stripe-joins.status to begin with PASSED. A Gradle exit alone is insufficient for opt-in client QA.

The existing Youer QA agent only enables production GameTest registration and prints test summaries; it does not change collision or movement. External Minecraft/Youer/IV binaries and host-only tools are not included. Shader-enabled testing, the full user plugin/mod pack, prolonged multiplayer and arbitrary IV vehicle packs were not exercised for this patch. No network protocol or synchronization behavior was changed. No new performance benchmark was run; geometry work remains cached and off the render loop.

**The guardrails spanning the intersection in the second supplied screenshot remain a separate decoration-clipping issue. This patch does not fix that rail geometry.** Existing complex-junction and anchor-rewrite limitations still apply; see ANCHOR_REWRITE.md.

## Install / existing worlds

1. Back up the world and replace the old Create: Roads JAR with **Create-Roads-0.4.0-dev1-Stripe-Join-Fix-neoforge-21.1.248.jar** on clients and server. Keep one copy installed.
2. Restart/reopen the world to regenerate cached meshes. **No conversion, manual road redraw or data migration is required.**
3. Schema **9** and protocol **12** remain unchanged. Existing saved widths, paint, topology and decorations are retained. New defaults remain 3.5-block lanes / 1.0-block shoulders per side, with 15° yaw available.

The compile target remains NeoForge 21.1.248. Your exact Youer e3158632 server with bundled 21.1.252 was tested; this is not a compatibility guarantee for arbitrary future server versions/plugins.

## Build / reproduce

With JDK 21:

```sh
./gradlew build
./gradlew test --tests dev.jonny.createroads.StripeJoinTest
./gradlew runGameTestServer -PivTestJar=/absolute/path/to/immersive-vehicles-24.0.0.jar
./gradlew runClient -I tools/native-qa/stripe-joins.gradle
```

Windows: gradlew.bat. First build needs internet access. IV is optional and must be obtained separately for its additional runtime tests. Native QA needs a working OpenGL display and creates a disposable world. Exact Youer reproduction instructions remain in tools/youer-qa/README.md.

Output: build/libs/create_roads-0.4.0-dev1+stripe-joins.1.jar. JAR size: **3,542,091 bytes**. SHA-256: **`7f448853d0a097d97ef16ad6882b9c07226e781ae073216a59422ecceb33b8d4`**.
