# Stripe Join Fix — no data migration

Version `0.4.0-dev1+stripe-joins.1` retains schema 9 / protocol 12. Replace the old mod JAR on clients and server, restart and reopen the world. Existing roads regenerate their markings from saved geometry automatically. No conversion, deletion or manual redraw is required. Preserve normal world backups; the previous checkpoint remains available separately.

---

# 0.4.0-dev1 anchor migration

Save schema 9 adds optional anchor IDs, endpoint grades/tension/transition fields and per-approach intersection marking overrides. Schemas 1–8 still load; missing shape fields retain legacy interpolation and saved widths. No automatic network conversion occurs. Client/server protocol is now 12, so both sides must update together.

Back up the world before explicit legacy conversion. The conversion guide and unsupported topology cases are in ANCHOR_REWRITE.md. New sections use 3.5-block lanes and 1-block shoulders; existing roads are not resized. Returning to an older build after using new data can discard slope/anchor settings; use the pre-update backup to revert.

---

# Server collision patch

No new data migration; schema 8 / protocol 11 and existing codecs are unchanged. Install the same Server-Collision-Fix checkpoint on client and server, replacing the older JAR, then fully restart. Existing roads and authored sections retain their IDs/settings and rebuild collision normally. See SERVER_COLLISION_FIX.md.

# Tunnel exit shell checkpoint

Replace the previous JAR with `Create-Roads-0.3.0-dev2-Tunnel-Exit-Fix-neoforge-21.1.248.jar` on clients and server, then reopen the world. No road conversion, repainting or tunnel deletion is required. Geometry regenerates from the same saved road/module records. Save schema 8 and protocol 11 are unchanged. Keep a development-world backup and one Create: Roads JAR installed. See [TUNNEL_EXIT_FIX.md](TUNNEL_EXIT_FIX.md).

---

# Decoration / lighting migration

Install `Create-Roads-0.3.0-dev2-Decor-Lighting-neoforge-21.1.248.jar` in place of the previous Create: Roads JAR on every client and the server. Keep one version in `mods`. This checkpoint uses packet protocol **11**; older checkpoints cannot join it.

Back up the development world before opening it. Schema **8** reads schemas 1–7 without manually converting roads. Existing tunnel/overpass/module UUIDs, parameters and saved pier geometry remain intact. Previously saved tunnel and overpass controls are now edited through the Paint Roller. No new lights are automatically added to old roads. The pre-schema-7 overpass-rail migration remains unchanged.

Lighting modules are saved in `create_roads_network.dat`. Light-node ownership is separately saved in `create_roads_light_nodes.dat` per dimension. Light nodes are ordinary invisible vanilla LIGHT blocks placed only in air. They are non-colliding and have no block entities. Removing the final fixture owning a node removes that node if it still matches the mod's recorded state. Overlapping fixtures share the brightest requested level. Unloaded chunks are reconciled when loaded, without forcing chunk loads.

Restore a backup to downgrade: older mod versions do not understand the new lighting modules or their cleanup metadata. Keep both road-network and lighting-ownership saved data together when transferring a world. Session defaults for new road attachments are client settings in memory; placed-road and module settings persist in the world.

---

# Installing the Phase 2 development build

1. Stop Minecraft/server and back up the world.
2. Replace the old Create: Roads JAR with **Create-Roads-0.3.0-dev2-Phase2-neoforge-21.1.248.jar**. Keep exactly one Create: Roads JAR installed.
3. Use Minecraft **1.21.1**, NeoForge **21.1.248** and Java **21**. All clients and the dedicated server need this same checkpoint (protocol **10**).
4. Save schemas **1–6** load automatically. Normal saving writes schema **7**.

Road identities, ownership, points, lane directions, junctions, ramps, snapping and existing paint remain. Missing marking overrides retain the legacy global/automatic settings. Missing stencil transforms mean zero rotation/offset/spacing. Existing glyph artwork stays available.

New overpasses have no decorative rails. Old overpass rails migrate once to saved manual sections; existing explicit barriers remain. The migration has stable section identities and does not rerun after a schema-7 save. A matching pre-existing solid section that already covers the old span/sides prevents duplication. Edit/delete these sections with Paint Roller → Decorations. Structural tunnel walls/decks/piers remain attached to their modules.

Local paint presets are saved in `config/create_roads-paint-presets.json`; copy this file separately to move personal presets. World stencil instances remain server-authoritative and do not require distributing presets.

To downgrade, restore the world backup and its matching JAR. Older builds do not understand new marking/stencil/section metadata. Create and Traffic Simulator remain optional/future integrations; Iris/Sodium/Immersive Vehicles are optional and not bundled. Existing collision approximation and IV validation limits are unchanged.
