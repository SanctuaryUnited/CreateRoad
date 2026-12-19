package dev.jonny.createroads.parking;

import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;

/** Pure bounded generation step. The server owns job lifetime and commits. */
public final class ParkingGeneration {
  private ParkingGeneration() {}

  public record Batch(GeometryState.Input input, long next, long total) {}

  public static Set<UUID> roads(GeometryState.Input in, UUID lot) {
    var ids = new LinkedHashSet<UUID>();
    for (var m : in.modules().values())
      if (m.type().equals("parking") && ParkingPlan.lotId(m).equals(lot)) ids.addAll(m.roads());
    return ids;
  }

  public static long ordinaryRoadCount(GeometryState.Input in) {
    var ids = new HashSet<UUID>();
    for (var m : in.modules().values()) if (m.type().equals("parking")) ids.addAll(m.roads());
    return in.roads().keySet().stream().filter(id -> !ids.contains(id)).count();
  }

  public static Set<UUID> expandDeletion(GeometryState.Input in, Set<UUID> selected) {
    var ids = new LinkedHashSet<>(selected);
    for (var m : in.modules().values())
      if (m.type().equals("parking") && m.roads().stream().anyMatch(selected::contains))
        ids.addAll(roads(in, ParkingPlan.lotId(m)));
    return Set.copyOf(ids);
  }

  public static void validateUpdate(GeometryState.Input in, ParkingPlan plan) {
    var owned = roads(in, plan.id());
    for (UUID id : owned) {
      var old = in.roads().get(id);
      if (old == null) continue;
      var root = in.modules().get(RoadModule.identity(id, "parking"));
      int row = ParkingPlan.modern(root) ? (int) root.value("row", 0) : 0,
          col = ParkingPlan.modern(root) ? (int) root.value("column", 0) : 0;
      var fresh = row < plan.rows() && col < plan.columns() ? plan.road(row, col) : null;
      for (UUID nodeId : old.junctions()) {
        var node = in.junctions().get(nodeId);
        if (node == null
            || node.kind().equals("PARKING_SEAM")
                && node.attachments().stream().allMatch(a -> owned.contains(a.road()))) continue;
        if (fresh == null
            || !fresh.points().equals(old.points())
            || !fresh.settings().sameDimensions(old.settings()))
          throw new IllegalArgumentException(
              "Disconnect entrances before moving/removing their aisle or changing width.");
      }
    }
  }

  public static Batch step(GeometryState.Input before, ParkingPlan plan, long cursor, int budget) {
    if (budget < 1) throw new IllegalArgumentException("Generation budget must be positive.");
    var input = before;
    if (cursor == 0) {
      validateUpdate(before, plan);
      var obsolete = new LinkedHashSet<>(roads(before, plan.id()));
      obsolete.removeIf(
          id -> {
            var m = before.modules().get(RoadModule.identity(id, "parking"));
            int row = ParkingPlan.modern(m) ? (int) m.value("row", 0) : 0,
                col = ParkingPlan.modern(m) ? (int) m.value("column", 0) : 0;
            return row < plan.rows() && col < plan.columns() && plan.roadId(row, col).equals(id);
          });
      if (!obsolete.isEmpty()) input = NetworkOperations.delete(input, obsolete);
      var modules = new LinkedHashMap<>(input.modules());
      modules
          .values()
          .removeIf(
              m ->
                  m.type().equals("parking")
                      && ParkingPlan.lotId(m).equals(plan.id())
                      && ParkingPlan.modern(m)
                      && !m.parameters().get("kind").equals("root"));
      input = new GeometryState.Input(input.roads(), input.junctions(), modules);
    }
    var owned = roads(before, plan.id());
    var roads = new LinkedHashMap<>(input.roads());
    var nodes = new LinkedHashMap<>(input.junctions());
    var modules = new LinkedHashMap<>(input.modules());
    long end = Math.min(plan.total(), cursor + budget);
    for (long i = cursor; i < end; i++) {
      if (Thread.currentThread().isInterrupted())
        throw new java.util.concurrent.CancellationException();
      var unit = plan.unit(i);
      var fresh = unit.road();
      if (fresh != null) {
        if (nodes.containsKey(fresh.id()) || modules.containsKey(fresh.id()))
          throw new IllegalArgumentException("Parking road identity conflicts with existing data.");
        var old = roads.get(fresh.id());
        if (old != null && !owned.contains(fresh.id()))
          throw new IllegalArgumentException("Parking road identity belongs to another road.");
        if (old != null)
          fresh =
              new RoadSpline(
                  fresh.id(),
                  old.owner(),
                  old.revision() + 1,
                  fresh.points(),
                  fresh.settings(),
                  old.junctions(),
                  old.paint(),
                  old.oneWayDirection());
        roads.put(fresh.id(), fresh);
        int row = (int) (i / plan.columns()), col = (int) (i % plan.columns());
        if (col > 0) {
          var previous = roads.get(plan.roadId(row, col - 1));
          UUID jid =
              UUID.nameUUIDFromBytes(
                  (plan.id() + ":seam:" + row + ":" + col)
                      .getBytes(java.nio.charset.StandardCharsets.UTF_8));
          if (roads.containsKey(jid) || modules.containsKey(jid))
            throw new IllegalArgumentException(
                "Parking seam identity conflicts with existing data.");
          var existing = nodes.get(jid);
          if (existing == null)
            for (UUID other : previous.junctions()) {
              var candidate = nodes.get(other);
              UUID nextRoad = fresh.id();
              if (candidate != null
                  && candidate.attachments().stream().anyMatch(a -> a.road().equals(nextRoad))) {
                existing = candidate;
                jid = candidate.id();
                break;
              }
            }
          if (existing != null) {
            UUID prevRoad = previous.id(), nextRoad = fresh.id();
            if (existing.position().distance(fresh.points().getFirst().position()) > .02
                || existing.attachments().stream().noneMatch(a -> a.road().equals(prevRoad))
                || existing.attachments().stream().noneMatch(a -> a.road().equals(nextRoad)))
              throw new IllegalArgumentException(
                  "Parking seam identity belongs to another junction.");
          }
          var node =
              existing != null
                  ? existing
                  : new RoadJunction(
                      jid,
                      fresh.points().getFirst().position(),
                      List.of(
                          new RoadJunction.Attachment(previous.id(), previous.segments() - 1, 1),
                          new RoadJunction.Attachment(fresh.id(), 0, 0)),
                      "PARKING_SEAM",
                      Set.of(),
                      "");
          nodes.put(jid, node);
          roads.put(previous.id(), withNode(previous, jid));
          roads.put(fresh.id(), withNode(fresh, jid));
        }
      }
      for (var m : unit.modules()) {
        m.validate();
        var prior = modules.get(m.id());
        if (roads.containsKey(m.id())
            || nodes.containsKey(m.id())
            || prior != null
                && (!prior.type().equals("parking") || !ParkingPlan.lotId(prior).equals(plan.id())))
          throw new IllegalArgumentException("Parking cell identity conflicts with existing data.");
        modules.put(m.id(), m);
      }
    }
    return new Batch(new GeometryState.Input(roads, nodes, modules), end, plan.total());
  }

  private static RoadSpline withNode(RoadSpline r, UUID node) {
    var js = new ArrayList<>(r.junctions());
    if (!js.contains(node)) js.add(node);
    return new RoadSpline(
        r.id(),
        r.owner(),
        r.revision(),
        r.points(),
        r.settings(),
        js,
        r.paint(),
        r.oneWayDirection());
  }
}
