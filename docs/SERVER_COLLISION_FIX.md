# Create: Roads — dedicated-server collision patch

Build: **Create-Roads-0.3.0-dev2-Server-Collision-Fix**. Internal mod version: **0.3.0-dev2+server-collision.1**. Minecraft 1.21.1, Java 21, distribution built with NeoForge 21.1.248.

## Confirmed defect

The attached Tunnel Exit Fix JAR has SHA-256 `f0529b6be9a2157a8ffea43cd070a38f4dc3288fde51094935e9dd419a468fda`. This update uses its matching source checkpoint, without overwriting either original.

The old mod appended overlay shapes only inside Entity.collectColliders. An entity-movement test could therefore pass while world getBlockCollisions, getCollisions and noCollision queries still treated road surfaces and barriers as air. ServerGamePacketListenerImpl uses these separate queries when deciding whether to accept the position in a movement packet. In Creative mode, its moved-wrongly check is relaxed; if the world query misses a road barrier, the requested position can overwrite the collision-clipped position.

This was reproduced using the **original production source** and a properly registered test player going through the real movement-packet handler. Its outgoing network transport is stubbed; movement/validation is not overridden. Three new regressions fail on that source: accepting a position inside a barrier, missing a slope in a world collision query, and missing a guardrail in noCollision. The original 39 server GameTests continue to pass. This establishes a core defect independently of Youer; it does not prove the user's exact server has no additional mod/plugin conflict.

## Implemented

- A common CollisionGetter hook exposes nearby cached road, junction and module shapes to world collision queries and the entity movement/step-up code that consumes those queries. It works on server levels and attached client levels. The old Entity injector is removed, so the same overlay is not appended twice.
- Server floating-player support checks now recognize physical overlays while retaining vanilla checks for terrain. No global movement or anti-flight exemption is introduced.
- A signature-gated optional hook supports the alternate Paper hasNewCollision path found in Youer's upstream patch collection. It preserves existing-contact escape behavior and adds no Bukkit/Youer dependency. Its predicate is unit tested; actual injection on a Youer runtime remains unverified.
- `/create_roads collision` is an operator-only, read-only command reporting the patch version, server brand, detected Youer mod version, dimension, position, road/module counts, nearby contacts, world collision count, noPhysics, flying and game mode. Results also go to the server log. Command registration/execution is covered by a server test.
- Youer is recorded as a standing compatibility target in AGENTS.md and SERVER_COMPATIBILITY.md, with an explicit requirement to identify/test the exact server build before calling it verified.

Existing road/module meshing, editing, painting, junctions, decorations and the optional IV bridge are retained. No new terrain blocks, ticking entities or block entities are introduced by this fix.

## Validation

| Run | Result |
| --- | --- |
| Original collision code with corrected new regression fixture, NeoForge 21.1.248 | 39 existing server tests pass; 3 new collision regressions fail with the expected assertions. |
| Final patch, stock NeoForge 21.1.248 | Clean build; 162 unit tests pass, no failures/errors/skips; all 42 required server GameTests pass. |
| Patch, stock NeoForge 21.1.262 | Build; 162 unit tests pass, no failures/errors/skips; all 42 required server GameTests pass. |
| User's Youer runtime / plugins | Not supplied or launched; unverified. |
| Actual connected Minecraft client / shaders | Not launched for this patch; no new shader or rendering verification claim. |
| Actual Immersive Vehicles runtime | Not installed for these runs; IV-only GameTests explicitly take their absent-mod path. |

New checks cover sloped world collision, road removal, solid barrier collision, authored gaps, barrier removal, Creative movement packets against solid barriers and steel guardrails, packets entering the deck, and the overlay support check. The existing suite also exercises player slope step-up, passing below an elevated road, tunnel walls/junctions, queued edits, persistence, paint and decoration deletion. Headless GameTest execution is an actual server runtime check, not a full multiplayer/client or Youer certification.

Evidence is included under docs/server-collision-validation: baseline replay log/result, per-version build/server logs and JUnit XML. No screenshots from earlier versions are presented as new verification. The initial packet-test setup omitted player tracking registration; that fixture was corrected before the baseline replay used as evidence. An initial host asset-download invocation stalled, and one newer-version preparation attempt lacked its generated asset-path metadata; the final recorded checks completed using the normal asset preparation task. The host's NeoForm process-executable workaround is build-only and not included in the mod or source ZIP.

## Install

1. Stop Minecraft and the server. Keep a world backup when updating a development build.
2. Replace the previous Create: Roads JAR on **both** clients and server with `Create-Roads-0.3.0-dev2-Server-Collision-Fix-neoforge-21.1.248.jar`. Keep exactly one Create: Roads JAR in each mods folder.
3. Fully restart the server and clients. `/reload` cannot install collision mixins.
4. Test an elevated slope and an existing guardrail with flight disabled. Existing roads rebuild their cached collision from saved data; no deletion, repainting or spline conversion is required.
5. On Youer, supply `/version` output and server `latest.log` to finish exact-build verification. If a road still has no collision, stand beside it and run `/create_roads collision`, then include that output and the client/server mod and plugin lists.

Save schema stays **8** and packet protocol stays **11**. Road IDs, module IDs, geometry/settings formats and save/network codecs are unchanged. There is no new data migration. Installing the same patch on both sides is still required for consistent local movement and server validation.

## Build

Use JDK 21 and the existing Gradle 9.2.1 wrapper:

```sh
./gradlew clean build
./gradlew runGameTestServer
```

On Windows use `gradlew.bat`. Build output is `build/libs/create_roads-0.3.0-dev2+server-collision.1.jar`. The optional secondary check is `./gradlew build runGameTestServer -Pneo_version=21.1.262`; it does not change the pinned project property or mean Youer itself was tested.

## Remaining limits and performance

- Exact Youer build/commit, bundled NeoForge version and plugin/modpack behavior still need verification. Recognizing Youer or testing stock NeoForge 262 is not equivalent to running Youer. Future compatibility cannot be guaranteed for arbitrary server updates/plugins.
- Collision retains the existing half-block road raster and conservative module face bounds. This patch fixes collision visibility/validation; it does not implement continuous analytic collision or certify high-speed vehicles.
- Existing broad-phase sector indexing and cached geometry are retained. The world hook concatenates the vanilla iterator with only nearby cached overlay shapes; it performs no per-query mesh generation when caches are clean. No new performance benchmark or FPS improvement is claimed.
- No tunnel redesign, new modules or unrelated gameplay features are included in this collision checkpoint.

JAR SHA-256: `5e0117ae664256aba8063c57ce174804b3b3db61dafa448f8bbb97440ef1e7d4`
