package dev.jonny.createroads.module;

import dev.jonny.createroads.road.*;
import java.util.*;

/** Road metadata revisions alone do not rebuild a shell. */
public final class ModuleGeometryCache {
  public record Entry(
      RoadModule module,
      RoadSpline road,
      ModuleMeshBuilder.Mesh mesh,
      List<RoadMeshBuilder.Section> sections,
      List<RoadMeshBuilder.Section> emissiveSections,
      List<JunctionMeshBuilder.Patch> patches,
      List<RoadModule> neighbors) {}

  private static boolean sameBoundaries(
      List<JunctionMeshBuilder.Patch> a, List<JunctionMeshBuilder.Patch> b) {
    if (a.size() != b.size()) return false;
    for (int i = 0; i < a.size(); i++)
      if (!a.get(i).id().equals(b.get(i).id()) || !a.get(i).sameBoundary(b.get(i))) return false;
    return true;
  }

  private Map<UUID, Entry> entries = new LinkedHashMap<>();
  private boolean dirty = true;

  public ModuleGeometryCache copy() {
    ModuleGeometryCache copy = new ModuleGeometryCache();
    copy.entries.putAll(entries);
    copy.dirty = dirty;
    return copy;
  }

  public void replaceWith(ModuleGeometryCache ready) {
    entries = ready.entries;
    dirty = ready.dirty;
  }

  public void invalidate() {
    dirty = true;
  }

  public boolean isDirty() {
    return dirty;
  }

  public void clear() {
    entries.clear();
    dirty = true;
  }

  public Collection<Entry> entries() {
    return Collections.unmodifiableCollection(entries.values());
  }

  public Set<UUID> refresh(Map<UUID, RoadSpline> roads, Collection<RoadModule> modules) {
    return refresh(roads, modules, List.of());
  }

  public Set<UUID> refresh(
      Map<UUID, RoadSpline> roads,
      Collection<RoadModule> modules,
      List<JunctionMeshBuilder.Patch> patches) {
    if (!dirty) return Set.of();
    Set<UUID> active = new HashSet<>(), changed = new HashSet<>();
    for (var m : modules) {
      if(!m.enabled())continue;
      if ((!m.attachment()
              && !m.type().equals("parking")
              && !dev.jonny.createroads.crossing.CrossingData.automatic(m))
          || m.roads().size() != 1) continue;
      var road = roads.get(m.roads().getFirst());
      if (road == null) continue;
      try {
        m.validate();
      } catch (IllegalArgumentException ex) {
        continue;
      }
      active.add(m.id());
      var local = patches.stream().filter(p -> p.roads().contains(road.id())).toList();
      var neighbors =
          (m.type().equals("parking") || m.type().equals(MagneticTruss.TYPE))
              ? List.<RoadModule>of()
              : modules.stream()
                  .filter(
                      other ->
                          other.enabled() && other.roads().size() == 1
                              && ((m.type().equals("street_light") || m.decorative())
                                      && other.type().equals("overpass")
                                      && other.roads().contains(road.id())
                                  || (m.type().equals("tunnel_light")
                                      && other.type().equals("tunnel")
                                      && (other.roads().contains(road.id()) || local.stream()
                                          .anyMatch(p -> p.roads().contains(other.roads().getFirst()))))
                                  || (m.decorative()
                                          ? other.decorative()
                                          : m.type().equals(other.type()))
                                      && local.stream()
                                          .anyMatch(
                                              p -> p.roads().contains(other.roads().getFirst()))))
                  .sorted(Comparator.comparing(RoadModule::id))
                  .toList();
      var old = entries.get(m.id());
      if (old != null
          && old.module.equals(m)
          && old.road.points().equals(road.points())
          && old.road.settings().sameDimensions(road.settings())
          && sameBoundaries(old.patches, local)
          && old.neighbors.equals(neighbors)) {
        if (!old.patches.equals(local))
          entries.put(
              m.id(),
              new Entry(m, road, old.mesh, old.sections, old.emissiveSections, local, neighbors));
        continue;
      }
      var mesh = ModuleMeshBuilder.build(m, road, local, modules, roads);
      entries.put(
          m.id(),
          new Entry(
              m,
              road,
              mesh,
              RoadMeshBuilder.sections(mesh.quads()),
              RoadMeshBuilder.sections(mesh.emissive()),
              local,
              neighbors));
      changed.add(m.id());
    }
    for (UUID id : new ArrayList<>(entries.keySet()))
      if (!active.contains(id)) {
        entries.remove(id);
        changed.add(id);
      }
    dirty = false;
    return Set.copyOf(changed);
  }
}
