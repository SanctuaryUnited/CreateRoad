package dev.jonny.createroads.collision;

import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

/** Cached shapes in 4x4x4 sectors. No per-road ticks and no world blocks. */
public final class RoadCollisionIndex {
  private record Sector(int x, int y, int z) {}

  private record Entry(AABB box, VoxelShape shape) {}

  private Set<UUID> decor = new HashSet<>();
  private Map<Sector, Map<UUID, List<Entry>>> sectors = new HashMap<>();
  private Map<UUID, Set<Sector>> membership = new HashMap<>();

  public RoadCollisionIndex copy() {
    RoadCollisionIndex copy = new RoadCollisionIndex();
    sectors.forEach((sector, bucket) -> copy.sectors.put(sector, new HashMap<>(bucket)));
    copy.membership.putAll(membership);
    copy.decor.addAll(decor);
    return copy;
  }

  public void replaceWith(RoadCollisionIndex ready) {
    sectors = ready.sectors;
    membership = ready.membership;
    decor = ready.decor;
  }

  private static int sector(double d) {
    return (int) Math.floor(d / 4);
  }

  public void clear() {
    sectors.clear();
    membership.clear();
    decor.clear();
  }

  public void remove(UUID id) {
    decor.remove(id);
    for (Sector s : membership.getOrDefault(id, Set.of())) {
      var bucket = sectors.get(s);
      if (bucket != null) {
        bucket.remove(id);
        if (bucket.isEmpty()) sectors.remove(s);
      }
    }
    membership.remove(id);
  }

  public void put(RoadSpline road) {
    put(road.id(), RoadCollisionRaster.build(road));
  }

  public void put(RoadSpline road, List<JunctionMeshBuilder.Patch> patches) {
    if (patches.isEmpty()) {
      put(road);
      return;
    }
    var quads =
        RoadMeshBuilder.surface(road, 0.5, patches).stream()
            .flatMap(s -> s.quads().stream())
            .toList();
    put(road.id(), RoadCollisionRaster.buildDeckQuads(quads));
  }

  public void put(UUID id, List<RoadCollisionRaster.Box> boxes) {
    put(id, boxes, false);
  }

  public void put(UUID id, List<RoadCollisionRaster.Box> boxes, boolean roadsideDecor) {
    remove(id);
    if (roadsideDecor) decor.add(id);
    Set<Sector> members = new HashSet<>();
    for (var b : boxes) {
      AABB box = new AABB(b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1());
      Entry entry = new Entry(box, Shapes.create(box));
      for (int x = sector(b.x0()); x <= sector(b.x1()); x++)
        for (int z = sector(b.z0()); z <= sector(b.z1()); z++)
          for (int y = sector(b.y0()); y <= sector(b.y1()); y++) {
            Sector s = new Sector(x, y, z);
            sectors
                .computeIfAbsent(s, k -> new HashMap<>())
                .computeIfAbsent(id, k -> new ArrayList<>())
                .add(entry);
            members.add(s);
          }
    }
    membership.put(id, members);
  }

  public List<VoxelShape> query(AABB box) {
    return query(box, Set.of());
  }

  public List<VoxelShape> query(AABB box, Set<UUID> excluded) {
    return query(box, excluded, false);
  }

  List<VoxelShape> query(AABB box, Set<UUID> excluded, boolean ignoreDecor) {
    List<VoxelShape> out = new ArrayList<>();
    Set<Entry> seen = new HashSet<>();
    for (int x = sector(box.minX); x <= sector(box.maxX); x++)
      for (int z = sector(box.minZ); z <= sector(box.maxZ); z++)
        for (int y = sector(box.minY); y <= sector(box.maxY); y++) {
          var bucket = sectors.get(new Sector(x, y, z));
          if (bucket == null) continue;
          for (var member : bucket.entrySet()) {
            if (excluded.contains(member.getKey()) || ignoreDecor && decor.contains(member.getKey())) continue;
            for (Entry e : member.getValue())
              if (e.box.intersects(box) && seen.add(e)) out.add(e.shape);
          }
        }
    return out;
  }
}
