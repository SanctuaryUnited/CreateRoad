package dev.jonny.createroads.module;

import dev.jonny.createroads.road.*;
import java.util.*;

/** Shared deck-relative placement prevents fixtures floating beside a widened bridge. */
public final class BridgeDeck {
  private BridgeDeck() {}

  public static double extra(
      UUID road, double distance, double length, Collection<RoadModule> modules) {
    return modules.stream()
        .filter(
            m ->
                m.type().equals("overpass")
                    && m.roads().contains(road)
                    && distance >= m.from() * length - 1e-7
                    && distance <= m.to() * length + 1e-7)
        .mapToDouble(RoadModule::deckExtra)
        .max()
        .orElse(0);
  }

  public static double edge(
      RoadPath path, RoadSpline.Sample sample, Collection<RoadModule> modules) {
    return path.half(sample) + extra(path.road.id(), sample.distance(), path.length, modules);
  }

  /** Setback is measured inward from the deck edge. Pavement and deck size stay fixed. */
  public static double railEdge(RoadPath path, RoadSpline.Sample sample, Collection<RoadModule> modules) {
    double distance = sample.distance();
    double wing = modules.stream()
        .filter(m -> m.type().equals("overpass") && m.roads().contains(path.road.id())
            && distance >= m.from()*path.length-1e-7 && distance <= m.to()*path.length+1e-7)
        .mapToDouble(m -> m.deckExtra()-m.railSetback()).max().orElse(0);
    return path.half(sample)+wing-.15;
  }

  public record Boundary(Map<UUID, RoadSpline> roads, List<JunctionMeshBuilder.Patch> patches) {}

  /** Local structural envelope only: these widened settings are never saved as road settings. */
  public static Boundary boundaries(
      Map<UUID, RoadSpline> roads,
      Collection<RoadModule> modules,
      List<JunctionMeshBuilder.Patch> patches) {
    if (patches.isEmpty()) return new Boundary(roads, patches);
    var wide = new LinkedHashMap<>(roads);
    boolean changed = false;
    var ids = new HashSet<UUID>();
    patches.forEach(p -> ids.addAll(p.roads()));
    for (var id : ids) {
      var r = roads.get(id);
      if (r == null) continue;
      double extra =
          modules.stream()
              .filter(m -> m.type().equals("overpass") && m.roads().contains(id))
              .mapToDouble(RoadModule::deckExtra)
              .max()
              .orElse(0);
      if (extra <= 0) continue;
      var s = r.settings();
      var settings =
          new RoadSettings(
              s.lanes(),
              s.laneWidth(),
              s.shoulder() + extra,
              s.surface(),
              s.centerMarkings(),
              s.edgeMarkings(),
              s.grid(),
              s.yawStep(),
              s.verticalGrid(),
              s.elevation(),
              s.speedLimit(),
              s.junctionMarkings(),
              s.trafficSide(),
              s.flow(),
              s.endLanes(),
              s.transitionLength(),
              s.forwardLanes(),
              s.transitionSide());
      wide.put(
          id,
          new RoadSpline(
              id,
              r.owner(),
              r.revision(),
              r.points(),
              settings,
              r.junctions(),
              r.paint(),
              r.oneWayDirection()));
      changed = true;
    }
    if (!changed) return new Boundary(roads, patches);
    var nodes = new LinkedHashMap<UUID, RoadJunction>();
    patches.forEach(p -> p.junctions().forEach(j -> nodes.put(j.id(), j)));
    return new Boundary(wide, JunctionMeshBuilder.build(wide, nodes.values(), List.of()));
  }
}
