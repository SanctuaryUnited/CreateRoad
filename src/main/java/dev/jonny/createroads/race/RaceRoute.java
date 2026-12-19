package dev.jonny.createroads.race;

import dev.jonny.createroads.magnetic.MagneticNetwork;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.function.DoubleFunction;
import net.minecraft.server.level.ServerLevel;

record RaceRoute(List<RaceCourse.Frame> samples, List<RaceCourse.Frame> gates, Set<UUID> roads) {
  private record Edge(UUID road, double length, DoubleFunction<RaceCourse.Frame> frame) {}

  static RaceRoute resolve(ServerLevel level, RaceCourse course) {
    var points = course.anchors();
    if (points.size() < (course.circuit() ? 3 : 2)) throw new IllegalArgumentException("Select more anchors.");
    var gates = new ArrayList<RaceCourse.Frame>();
    var samples = new ArrayList<RaceCourse.Frame>();
    var ids = new HashSet<UUID>();
    for (int index = 1; index < points.size() + (course.circuit() ? 1 : 0); index++) {
      var a = points.get(index - 1);
      var b = points.get(index % points.size());
      var edges = links(level, a, b);
      if (edges.size() > 1) throw new IllegalArgumentException("Two links connect those anchors. Route through a distinct anchor.");
      if (edges.isEmpty()) throw new IllegalArgumentException("Those anchors have no direct link in that direction.");
      var edge = edges.getFirst();
      ids.add(edge.road());
      boolean fork = arms(level, a) > 2;
      int count = Math.max(2, (int)Math.ceil(edge.length() / 2));
      if (samples.size() + count + 1 > RaceCourse.MAX_SAMPLES)
        throw new IllegalArgumentException("This layout exceeds the route sample limit.");
      if (gates.isEmpty()) gates.add(edge.frame().apply(0));
      for (int j = 0; j <= count; j++) {
        double d = edge.length() * j / count;
        samples.add(edge.frame().apply(d).junction(fork && d <= 9));
      }
      gates.add(edge.frame().apply(edge.length()));
    }
    return new RaceRoute(List.copyOf(samples), List.copyOf(gates), Set.copyOf(ids));
  }

  private static int arms(ServerLevel level, RaceCourse.Anchor a) {
    int arms = 0;
    for (var road : RoadNetwork.get(level).roads()) {
      var points = road.points();
      for (int i = 0; i < points.size(); i++) {
        if (a.id().equals(points.get(i).anchor())) arms += i > 0 && i + 1 < points.size() ? 2 : 1;
      }
    }
    for (var road : MagneticNetwork.tracks(level)) if (road.usesAnchor(a.pos())) arms++;
    return arms;
  }

  private static List<Edge> links(ServerLevel level, RaceCourse.Anchor a, RaceCourse.Anchor b) {
    var edges = new ArrayList<Edge>();
    for (var road : RoadNetwork.get(level).roads()) {
      for (int i = 0; i < road.points().size() - 1; i++) {
        var first = road.points().get(i).anchor();
        var last = road.points().get(i+1).anchor();
        boolean forward = a.id().equals(first) && b.id().equals(last);
        boolean backward = b.id().equals(first) && a.id().equals(last);
        if (!forward && !backward) continue;
        int direction = forward ? 1 : -1;
        var surface = road.settings().surface();
        if (surface.racetrack() && road.oneWayDirection() != direction) continue;
        var path = new RoadPath(road);
        double from = path.distance(i, forward ? 0 : 1);
        double to = path.distance(i, forward ? 1 : 0);
        int type = surface.loose() ? RaceCourse.DIRT : surface.racetrack() ? RaceCourse.ASPHALT : RaceCourse.STREET;
        edges.add(new Edge(road.id(), Math.abs(to - from), d -> {
          var sample = path.at(from + direction * d);
          var pos = RoadMeshBuilder.edge(sample, 0, 0);
          var lateral = RoadMeshBuilder.edge(sample, 1, 0).sub(pos).normalized();
          var tangent = road.tangent(sample.segment(), sample.t()).normalized();
          if (RaceCourse.cross(tangent, lateral).y() < 0) lateral = lateral.mul(-1);
          return new RaceCourse.Frame(pos, tangent.mul(direction), lateral.mul(direction),
              RaceCourse.cross(tangent,lateral).normalized(), path.half(sample), type, false);
        }));
      }
    }
    for (var road : MagneticNetwork.tracks(level)) {
      if (!road.anchored(true) || !road.anchored(false)) continue;
      boolean forward = road.start.anchor().equals(a.pos()) && road.end.anchor().equals(b.pos());
      boolean backward = road.start.anchor().equals(b.pos()) && road.end.anchor().equals(a.pos());
      if (!forward && !backward) continue;
      int direction = forward ? 1 : -1;
      edges.add(new Edge(road.id, road.length, d -> {
        double distance = forward ? d : road.length - d;
        var frame = road.at(distance);
        return new RaceCourse.Frame(frame.position(), frame.forward().mul(direction),
            frame.right().mul(direction), frame.up(), road.widthAt(distance)*.5, RaceCourse.MAGNETIC, false);
      }));
    }
    return edges;
  }

  static List<RaceCourse.Frame> drivingLine(List<RaceCourse.Frame> route) {
    var result = new ArrayList<RaceCourse.Frame>(route.size());
    for (int i = 0; i < route.size(); i++) {
      var f = route.get(i);
      var before = route.get(Math.max(0, i - 3));
      var after = route.get(Math.min(route.size() - 1, i + 3));
      double apex = f.forward().dot(f.forward()) - before.forward().dot(after.forward());
      double side = Math.signum(after.forward().sub(before.forward()).dot(f.right()));
      double offset = side * Math.min(.36 * f.halfWidth(), apex * 3.4);
      result.add(new RaceCourse.Frame(f.pos().add(f.right().mul(offset)), f.forward(), f.right(),
          f.up(), f.halfWidth(), f.surface(), f.junction()));
    }
    return List.copyOf(result);
  }
}
