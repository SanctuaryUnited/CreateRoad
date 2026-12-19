package dev.jonny.createroads.road;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.RoadModule;
import java.util.*;

/**
 * Pure atomic network edits. IDs are remapped on duplication; external links never leak into
 * copies.
 */
public final class NetworkOperations {
  private NetworkOperations() {}

  public static GeometryState.Input delete(GeometryState.Input in, Set<UUID> selected) {
    var roads = new LinkedHashMap<>(in.roads());
    selected.forEach(roads::remove);
    var nodes = new LinkedHashMap<UUID, RoadJunction>();
    for (var j : in.junctions().values()) {
      var remaining = j.attachments().stream().filter(a -> roads.containsKey(a.road())).toList();
      if (remaining.stream().map(RoadJunction.Attachment::road).distinct().count() < 2) continue;
      var markings = new LinkedHashMap<String, JunctionApproachStyle>();
      j.markingOverrides()
          .forEach(
              (k, v) -> {
                if (remaining.stream().anyMatch(a -> k.startsWith(a.road() + ":")))
                  markings.put(k, v);
              });
      nodes.put(
          j.id(),
          new RoadJunction(
              j.id(),
              j.position(),
              remaining,
              j.kind(),
              j.turningRestrictions(),
              j.signalMetadata(),
              markings));
    }
    for (var r : new ArrayList<>(roads.values())) {
      var ids =
          nodes.values().stream()
              .filter(j -> j.attachments().stream().anyMatch(a -> a.road().equals(r.id())))
              .map(RoadJunction::id)
              .sorted()
              .toList();
      if (!new HashSet<>(ids).equals(new HashSet<>(r.junctions())))
        roads.put(
            r.id(),
            new RoadSpline(
                r.id(),
                r.owner(),
                r.revision() + 1,
                r.points(),
                r.settings(),
                ids,
                r.paint(),
                r.oneWayDirection()));
    }
    var modules = new LinkedHashMap<>(in.modules());
    modules.values().removeIf(m -> m.roads().stream().anyMatch(selected::contains));
    return new GeometryState.Input(roads, nodes, modules);
  }

  public static Set<UUID> connected(GeometryState.Input in, Set<UUID> seed) {
    var result = new LinkedHashSet<>(seed);
    boolean changed;
    do {
      changed = false;
      for (var j : in.junctions().values())
        if (j.attachments().stream().anyMatch(a -> result.contains(a.road())))
          for (var a : j.attachments()) changed |= result.add(a.road());
    } while (changed);
    return Set.copyOf(result);
  }

  public static GeometryState.Input selection(GeometryState.Input in, Set<UUID> ids) {
    var roads = new LinkedHashMap<UUID, RoadSpline>();
    ids.forEach(
        id -> {
          if (in.roads().containsKey(id)) roads.put(id, in.roads().get(id));
        });
    var nodes = new LinkedHashMap<UUID, RoadJunction>();
    in.junctions()
        .forEach(
            (id, j) -> {
              if (j.attachments().stream().allMatch(a -> ids.contains(a.road()))) nodes.put(id, j);
            });
    var modules = new LinkedHashMap<UUID, RoadModule>();
    in.modules()
        .forEach(
            (id, m) -> {
              if (!dev.jonny.createroads.crossing.CrossingData.automatic(m)
                  && m.roads().stream().allMatch(ids::contains)) modules.put(id, m);
            });
    return new GeometryState.Input(roads, nodes, modules);
  }

  public static V3 transform(V3 p, V3 origin, V3 translation, double yaw) {
    double a = Math.toRadians(yaw), x = p.x() - origin.x(), z = p.z() - origin.z();
    return new V3(
        origin.x() + x * Math.cos(a) - z * Math.sin(a) + translation.x(),
        p.y() + translation.y(),
        origin.z() + x * Math.sin(a) + z * Math.cos(a) + translation.z());
  }

  public static GeometryState.Input transform(
      GeometryState.Input in,
      Set<UUID> selected,
      V3 origin,
      V3 translation,
      double yaw,
      boolean duplicate,
      UUID owner) {
    if (!duplicate && !connected(in, selected).equals(selected))
      throw new IllegalArgumentException("Select Connected Roads before moving a joined network.");
    var source = selection(in, selected);
    var roadIds = new HashMap<UUID, UUID>();
    var nodeIds = new HashMap<UUID, UUID>();
    var anchorIds = new HashMap<UUID, UUID>();
    source.roads().keySet().forEach(id -> roadIds.put(id, duplicate ? UUID.randomUUID() : id));
    source.junctions().keySet().forEach(id -> nodeIds.put(id, duplicate ? UUID.randomUUID() : id));
    var roads = new LinkedHashMap<>(in.roads());
    var nodes = new LinkedHashMap<>(in.junctions());
    var modules = new LinkedHashMap<>(in.modules());
    for (var r : source.roads().values()) {
      var points =
          r.points().stream()
              .map(
                  p ->
                      new RoadControlPoint(
                          transform(p.position(), origin, translation, yaw),
                          Snapping.wrap(p.yaw() + yaw),
                          p.bank(),
                          p.grade(),
                          p.tension(),
                          p.transition(),
                          p.anchor() == null
                              ? null
                              : anchorIds.computeIfAbsent(
                                  p.anchor(), id -> duplicate ? UUID.randomUUID() : id)))
              .toList();
      var js = r.junctions().stream().filter(nodeIds::containsKey).map(nodeIds::get).toList();
      var nr =
          new RoadSpline(
              roadIds.get(r.id()),
              duplicate ? owner : r.owner(),
              duplicate ? 1 : r.revision() + 1,
              points,
              r.settings(),
              js,
              r.paint(),
              r.oneWayDirection());
      roads.put(nr.id(), nr);
    }
    for (var j : source.junctions().values()) {
      var attachments =
          j.attachments().stream()
              .map(
                  a ->
                      new RoadJunction.Attachment(
                          roadIds.get(a.road()),
                          a.segment(),
                          a.t(),
                          transform(a.offset(), new V3(0, 0, 0), new V3(0, 0, 0), yaw),
                          a.lane()))
              .toList();
      var markings = new LinkedHashMap<String, JunctionApproachStyle>();
      j.markingOverrides()
          .forEach(
              (key, v) ->
                  roadIds.forEach(
                      (old, id) -> {
                        if (key.startsWith(old + ":"))
                          markings.put(id + key.substring(old.toString().length()), v);
                      }));
      var nj =
          new RoadJunction(
              nodeIds.get(j.id()),
              transform(j.position(), origin, translation, yaw),
              attachments,
              j.kind(),
              j.turningRestrictions(),
              j.signalMetadata(),
              markings);
      nodes.put(nj.id(), nj);
    }
    for (var m : source.modules().values()) {
      UUID id = duplicate ? UUID.randomUUID() : m.id();
      modules.put(
          id,
          new RoadModule(
              id, m.type(), m.roads().stream().map(roadIds::get).toList(), m.parameters()));
    }
    return new GeometryState.Input(roads, nodes, modules);
  }

  public static GeometryState.Input rotateAnchor(GeometryState.Input in, UUID anchor, double yaw) {
    return rotateAnchor(in,anchor,yaw,null,null);
  }

  public static GeometryState.Input rotateAnchor(GeometryState.Input in, UUID anchor, double yaw,
      Double grade, Double bank) {
    var roads = new LinkedHashMap<>(in.roads());
    var changed = new HashSet<UUID>();
    for (var r : in.roads().values())
      if (r.points().stream().anyMatch(p -> anchor.equals(p.anchor()))) {
        var points =
            r.points().stream()
                .map(p -> {
                  if (!anchor.equals(p.anchor())) return p;
                  return new RoadControlPoint(p.position(),Snapping.wrap(yaw),bank == null ? p.bank() : bank,
                      grade == null ? p.grade() : grade,p.tension(),p.transition(),p.anchor());
                })
                .toList();
        roads.put(
            r.id(),
            new RoadSpline(
                r.id(),
                r.owner(),
                r.revision() + 1,
                points,
                r.settings(),
                r.junctions(),
                r.paint(),
                r.oneWayDirection()));
        changed.add(r.id());
      }
    if (changed.isEmpty())
      throw new IllegalArgumentException("Anchor has no connected road sections.");
    var nodes = new LinkedHashMap<>(in.junctions());
    for (var j : in.junctions().values())
      if (j.attachments().stream().anyMatch(a -> changed.contains(a.road()))) {
        var attachments = new ArrayList<RoadJunction.Attachment>();
        for (var a : j.attachments()) {
          var r = roads.get(a.road());
          var next = a;
          if (changed.contains(a.road())) {
            if (r.at(a.segment(), a.t()).distance(a.position(j)) > .02) {
              var hit = r.nearest(a.position(j));
              next =
                  new RoadJunction.Attachment(
                      a.road(), hit.segment(), hit.t(), hit.position().sub(j.position()), a.lane());
            }
            if (a.lane() >= 0
                && !RoadConnections.near(
                    j.position(), RoadConnections.lanePoint(r, a.lane(), next.segment(), next.t())))
              throw new IllegalArgumentException(
                  "Rotation would move a lane branch outside its connection. Use a smaller"
                      + " rotation.");
          }
          attachments.add(next);
        }
        nodes.put(
            j.id(),
            new RoadJunction(
                j.id(),
                j.position(),
                attachments,
                j.kind(),
                j.turningRestrictions(),
                j.signalMetadata(),
                j.markingOverrides()));
      }
    return new GeometryState.Input(roads, nodes, in.modules());
  }
}
