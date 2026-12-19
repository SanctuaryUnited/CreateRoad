package dev.jonny.createroads.road;

import java.util.*;

/** Reuses unaffected junction patches and coalesces all packets/mutations before rebuilding. */
public final class RoadGeometryCache {
  private boolean dirty = true;
  private List<JunctionMeshBuilder.Patch> patches = List.of();
  private Map<UUID, List<JunctionMeshBuilder.Patch>> byRoad = Map.of();

  public RoadGeometryCache copy() {
    RoadGeometryCache copy = new RoadGeometryCache();
    copy.dirty = dirty;
    copy.patches = patches;
    copy.byRoad = byRoad;
    return copy;
  }

  public void replaceWith(RoadGeometryCache ready) {
    dirty = ready.dirty;
    patches = ready.patches;
    byRoad = ready.byRoad;
  }

  public boolean isDirty() {
    return dirty;
  }

  public void invalidate() {
    dirty = true;
  }

  public void clear() {
    patches = List.of();
    byRoad = Map.of();
    dirty = true;
  }

  public List<JunctionMeshBuilder.Patch> patches() {
    return patches;
  }

  public List<JunctionMeshBuilder.Patch> forRoad(UUID id) {
    return byRoad.getOrDefault(id, List.of());
  }

  public Set<UUID> refresh(Map<UUID, RoadSpline> roads, Collection<RoadJunction> junctions) {
    if (!dirty) return Set.of();
    var next = JunctionMeshBuilder.build(roads, junctions, patches);
    Set<UUID> affected = new HashSet<>();
    Set<JunctionMeshBuilder.Patch> retained = new HashSet<>(next);
    for (var p : patches)
      if (!retained.contains(p)) {
        affected.add(p.id());
        affected.addAll(p.roads());
      }
    Set<JunctionMeshBuilder.Patch> old = new HashSet<>(patches);
    for (var p : next)
      if (!old.contains(p)) {
        affected.add(p.id());
        affected.addAll(p.roads());
      }
    Map<UUID, List<JunctionMeshBuilder.Patch>> index = new HashMap<>();
    for (var p : next)
      for (UUID id : p.roads()) index.computeIfAbsent(id, k -> new ArrayList<>()).add(p);
    index.replaceAll((id, list) -> List.copyOf(list));
    byRoad = Map.copyOf(index);
    patches = next;
    dirty = false;
    return Set.copyOf(affected);
  }
}
