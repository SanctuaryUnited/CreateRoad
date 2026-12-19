# Immersive Vehicles collision integration — retained in 0.3.0-dev1

## Target and installation

Minecraft 1.21.1, NeoForge 21.1.248, Java 21, optional **Immersive Vehicles 24.0.0**.
Replace the previous Create: Roads JAR with this development build on clients and server. Keep one Create: Roads JAR installed. The current build writes schema 5 / protocol 8 and reads legacy road worlds. IV and content packs are installed separately and are not bundled.

## Symptom and cause

Players could stand on spline roads while IV vehicles fell through them. Create: Roads exposed its cached overlay shapes through `Entity.collectColliders`; IV's own `WrapperWorld.updateBoundingBoxCollisions` and `checkForCollisions` queried physical block states and bypassed that hook.

## Implementation

- Optional mixins merge our existing cached world-space AABBs into IV's collision-depth and ground-contact data. Motion is already applied to IV contact boxes; it is not applied twice. Its separate overlap query receives its requested offset exactly once.
- Native block contact depths and positions are retained. Corrections follow IV's signed-axis convention and its optional motion clamp.
- Road geometry is queried on every relevant IV collision request, so its block-air cache cannot hide a newly placed road. Deleting a road removes its collision immediately.
- Synthetic road contact points are tagged by object identity for the current world/tick. IV treats those exact objects as unbreakable, non-liquid contacts. Genuine block contacts at identical coordinates retain their original hardness/liquid status. This prevents IV's block-breaking path from targeting terrain below a virtual road.
- Cached reflection avoids a compile-time IV API dependency. Wrapper method/field signatures are checked before enabling the optional mixin. Unknown signatures disable the adapter with a warning. No terrain is placed or replaced and vehicle movement is still handled by IV.

## Verification

The build compiled on JDK 21 and passed 102 unit tests. With the actual published IV 24.0.0 JAR installed, all 23 dedicated-server GameTests passed, including three IV-specific checks calling the transformed IV world wrapper. The standalone server was also checked without IV. See `VALIDATION.md` for recorded commands and exact results.

Published IV file: Modrinth version `B9xnlDrC`, `Immersive Vehicles-1.21.1-24.0.0.jar`.
SHA-256: `1d2f7512604636265703b29fdf13d7f8ef2323694b6435f4392973da6e78d251`.
Download integrity was verified against the publisher's SHA-512 metadata before testing. Published-JAR signatures and bytecode were inspected alongside upstream source at `cdfd2817a7112075e414050c0d5bc042763dd79b`.

## Remaining limits

This is a compiled, server-tested collision development build. It has not had a full driving session with a content-pack car or trailer, or a two-client driving session. Braking/traction/suspension, tight or banked curves, steep grades, body crashes and high-speed thin-surface tunneling need vehicle-level checks. The existing half-block deck raster and conservative shell/rail AABBs are retained. IV material/friction queries still use its normal block-based behavior. No traffic automation, lane following, or compatibility with every IV fork/version is claimed.
