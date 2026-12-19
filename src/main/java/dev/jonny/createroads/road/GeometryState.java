package dev.jonny.createroads.road;

import dev.jonny.createroads.collision.*;
import dev.jonny.createroads.module.*;
import java.util.*;

/** Immutable inputs; expensive geometry is prepared without touching a Level or renderer. */
public final class GeometryState {
  public record Input(
      Map<UUID, RoadSpline> roads,
      Map<UUID, RoadJunction> junctions,
      Map<UUID, RoadModule> modules) {
    public Input {
      roads = Map.copyOf(roads);
      junctions = Map.copyOf(junctions);
      modules = Map.copyOf(modules);
    }
  }

  public record Base(
      Input input,
      RoadGeometryCache geometry,
      ModuleGeometryCache modules,
      RoadCollisionIndex collisions,
      RoadConnections.Index connections) {}

  public record Ready(
      Input input,
      RoadGeometryCache geometry,
      ModuleGeometryCache modules,
      RoadCollisionIndex collisions,
      RoadConnections.Index connections,
      Set<UUID> affected,
      boolean physicalUnchanged) {}

  public static Input input(
      Collection<RoadSpline> roads,
      Collection<RoadJunction> junctions,
      Collection<RoadModule> modules) {
    Map<UUID, RoadSpline> r = new LinkedHashMap<>();
    roads.forEach(v -> r.put(v.id(), v));
    Map<UUID, RoadJunction> j = new LinkedHashMap<>();
    junctions.forEach(v -> j.put(v.id(), v));
    Map<UUID, RoadModule> m = new LinkedHashMap<>();
    modules.forEach(v -> m.put(v.id(), v));
    return new Input(r, j, m);
  }

  public static boolean samePhysical(Input before, Input after) {
    if (!before.roads.keySet().equals(after.roads.keySet())
        || !before.junctions.keySet().equals(after.junctions.keySet())
        || before.junctions.values().stream()
            .anyMatch(
                v ->
                    !v.withMarkings(Map.of())
                        .equals(after.junctions.get(v.id()).withMarkings(Map.of())))
        || !before.modules.equals(after.modules)) return false;
    for (var r : after.roads.values()) {
      var old = before.roads.get(r.id());
      if (!old.points().equals(r.points()) || !old.settings().sameDimensions(r.settings()))
        return false;
    }
    return true;
  }

  public static Ready build(Base base, Input input) {
    var geometry = base.geometry.copy();
    geometry.invalidate();
    Set<UUID> affected = new HashSet<>(geometry.refresh(input.roads, input.junctions.values()));
    Set<UUID> ids = new HashSet<>(base.input.roads.keySet());
    ids.addAll(input.roads.keySet());
    var connections = base.connections.copy();
    for (UUID id : ids) {
      var a = base.input.roads.get(id);
      var b = input.roads.get(id);
      if (b == null) connections.remove(id);
      else if (!b.equals(a)) connections.put(b);
      if (a == null
          || b == null
          || !a.points().equals(b.points())
          || !a.settings().equals(b.settings())
          || !a.paint().equals(b.paint())
          || a.oneWayDirection() != b.oneWayDirection()) affected.add(id);
    }
    var modules = base.modules.copy();
    modules.invalidate();
    Set<UUID> changedModules =
        modules.refresh(input.roads, input.modules.values(), geometry.patches());
    affected.addAll(changedModules);
    var collisions = base.collisions.copy();
    boolean same = samePhysical(base.input, input);
    if (!same) {
      for (UUID id : affected) {
        collisions.remove(id);
        var road = input.roads.get(id);
        if (road != null) collisions.put(road, geometry.forRoad(id));
      }
      for (var patch : geometry.patches())
        if (affected.contains(patch.id()))
          collisions.put(patch.id(), RoadCollisionRaster.buildDeckQuads(patch.deck()));
      for (var entry : modules.entries())
        if (changedModules.contains(entry.module().id()))
          collisions.put(entry.module().id(), entry.mesh().collision(), entry.module().roadsideObstacle());
    }
    return new Ready(input, geometry, modules, collisions, connections, Set.copyOf(affected), same);
  }
}
