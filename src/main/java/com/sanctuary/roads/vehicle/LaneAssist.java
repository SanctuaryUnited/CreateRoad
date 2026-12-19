package com.sanctuary.roads.vehicle;

import com.sanctuary.roads.core.DrivingPhysics;
import dev.jonny.createroads.math.V3;
import java.util.List;
import dev.jonny.createroads.road.*;
import net.minecraft.util.Mth;

/** Uses dev4's lane widths, travel directions and authored graph attachments. */
final class LaneAssist {
  record Location(RoadPath path, int lane, int direction, double distance) {
    RoadSpline road() { return path.road; }

    V3 forward(double d) {
      var sample = path.at(d);
      return road().tangent(sample.segment(), sample.t()).mul(direction);
    }

    V3 point(double d) {
      var s = path.at(d);
      return RoadMeshBuilder.edge(s, path.laneOffset(lane, s), 0);
    }
  }

  private record Exit(Location lane, double distanceToJoin, double score) {}
  private record Crossing(Location exit, List<V3> points) {}

  private Crossing crossing;
  private int crossingSample;

  private Location current;
  private int pendingTurn, ticksLeft, lastSteer, searchDelay;
  private boolean guided;

  void requestTurn(int direction) {
    if (Math.abs(direction) == 1) {
      pendingTurn = direction;
      ticksLeft = 100;
    }
  }

  boolean engaged() { return guided; }

  void disengage() { guided = false; }

  void clear() {
    current = null;
    crossing = null;
    guided = false;
    pendingTurn = ticksLeft = lastSteer = searchDelay = 0;
  }

  Location locate(RoadNetwork network, V3 position, double yaw, boolean grounded) {
    if (current != null && current.road() != network.road(current.road().id())) clear();
    if (crossing != null && crossing.exit.road() != network.road(crossing.exit.road().id())) clear();
    if (crossing != null && current != null) {
      double station = current.path().closest(position).distance();
      return current = new Location(current.path(), current.lane(), current.direction(), station);
    }
    if (current != null) {
      var path = current.path();
      var sample = path.closest(position);
      double d = sample.distance();
      var contact = current.point(d).sub(position);
      if (contact.horizontal() <= path.road.settings().maxWidth() / 2 + 1
          && Math.abs(contact.y()) < 1.15 && path.laneWidth(current.lane(), sample) > .20)
        return current = new Location(path, current.lane(), current.direction(), d);
      current = null;
    }
    if (!grounded || searchDelay-- > 0) return null;
    searchDelay = 5;
    double radians = Math.toRadians(yaw);
    var heading = new V3(-Math.sin(radians), 0, Math.cos(radians));
    double best = Double.POSITIVE_INFINITY;
    for (var road : network.roads()) {
      if (!network.connections.nearRay(road, position, new V3(0, 1, 0), 0)) continue;
      var hit = road.nearest(position, network.connections.samples(road));
      if (hit == null || Math.abs(hit.position().y() - position.y()) > 1.15) continue;
      if (hit.position().sub(position).horizontal() > road.settings().maxWidth() / 2 + .3) continue;
      var tangent = road.tangent(hit.segment(), hit.t());
      double dot = tangent.dot(heading);
      if (Math.abs(dot) < .65) continue;
      var path = new RoadPath(road);
      double distance = path.distance(hit.segment(), hit.t());
      var sample = path.at(distance);
      double along = position.sub(sample.position()).dot(tangent);
      if (distance < .1 && along < -.8 || path.length - distance < .1 && along > .8) continue;
      double lateral = position.sub(sample.position()).dot(sample.right());
      int lane = path.laneAt(sample, lateral);
      int direction = dot > 0 ? 1 : -1;
      if (lane < 0 || road.laneDirection(lane) != direction) continue;
      var candidate = new Location(path, lane, direction, distance);
      double error = candidate.point(distance).distance(position);
      if (error < best) {
        best = error;
        current = candidate;
      }
    }
    return current;
  }

  double cruiseLimit(RoadNetwork network, Location location, boolean junctionAssist, double front) {
    if (location == null) return 0;
    if (crossing != null) return .28;
    double remaining = remaining(location);
    if (remaining < 8 && exit(network, location, junctionAssist, 8) == null)
      return Math.min(.28, Math.sqrt(Math.max(0, remaining - front - .35) * .05));
    return .28;
  }

  DrivingPhysics.State guide(RoadNetwork network, Location location, V3 position,
      DrivingPhysics.State normal, float steer, boolean drifting, double oldSpeed,
      boolean junctionAssist) {
    if (ticksLeft > 0 && --ticksLeft == 0) pendingTurn = 0;
    if (crossing != null) return followCrossing(position, normal, drifting, oldSpeed);
    int input = drifting ? 0 : (int) Math.signum(steer);
    if (input != 0 && input != lastSteer && pendingTurn == 0) {
      int lane = location.lane() - input * location.direction();
      var path = location.path();
      if (lane >= 0 && lane < path.road.settings().maxLanes()
          && path.road.laneDirection(lane) == location.direction()
          && path.laneWidth(lane, path.at(location.distance())) > .25)
        location = new Location(path, lane, location.direction(), location.distance());
    }
    lastSteer = input;

    double look = .9 + oldSpeed * 1.35;
    double approach = Math.clamp(1.25 + oldSpeed * 2.7, 1.5, 6.5);
    var exit = exit(network, location, junctionAssist, approach);
    current = location;
    if (exit != null && exit.distanceToJoin() <= approach) {
      var target = exit.lane();
      double available = remaining(target);
      double departure = Math.min(available, approach);
      double end = target.distance() + target.direction() * departure;
      var startPoint = location.point(location.distance());
      var endPoint = target.point(end);
      double chord = endPoint.distance(startPoint);
      if (chord > .3 && departure > .1) {
        double handle = chord * .39;
        crossing = new Crossing(new Location(target.path(), target.lane(), target.direction(), end),
            curve(startPoint, location.forward(location.distance()).mul(handle),
                endPoint, target.forward(end).mul(handle)));
        crossingSample = 0;
        pendingTurn = ticksLeft = 0;
        return followCrossing(position, normal, drifting, oldSpeed);
      }
      current = target;
      location = target;
    }
    double distance = location.distance() + location.direction() * look;
    var target = location.point(distance);
    var travel = location.forward(distance);
    if (remaining(location) < look) {
      if (position.sub(target).dot(travel) > .35) {
        clear();
        return normal;
      }
      target = target.add(travel.mul(.7));
    }
    double lateral = location.point(location.distance()).sub(position)
        .dot(location.path().at(location.distance()).right());
    var aim = target.sub(position);
    if (Math.abs(lateral) > .12) {
      var right = location.path().at(location.distance()).right();
      double correction = Math.clamp(lateral * .60, -1.2, 1.2);
      aim = aim.add(right.mul(correction));
    }
    return follow(normal, aim, drifting, oldSpeed);
  }

  private DrivingPhysics.State followCrossing(V3 position, DrivingPhysics.State normal,
      boolean drifting, double oldSpeed) {
    var points = crossing.points;
    var end = points.getLast();
    if (position.distance(end) < Math.max(.35, oldSpeed * .70)
        || crossingSample >= points.size() - 3
            && position.sub(end).dot(crossing.exit.forward(crossing.exit.distance())) >= 0) {
      current = crossing.exit;
      crossing = null;
      return follow(normal, current.forward(current.distance()), drifting, oldSpeed);
    }
    double best = Double.POSITIVE_INFINITY;
    for (int i = crossingSample; i < points.size(); i++) {
      double error = points.get(i).distance(position);
      if (error < best) {
        best = error;
        crossingSample = i;
      }
    }
    double look = .55 + oldSpeed * .95;
    int pick = Math.min(crossingSample + 1, points.size() - 1);
    for (; pick < points.size() - 1 && points.get(pick).distance(position) < look; pick++) {}
    var aim = points.get(pick).sub(position);
    return follow(normal, aim, drifting, oldSpeed);
  }

  private static List<V3> curve(V3 a, V3 aTangent, V3 b, V3 bTangent) {
    var points = new java.util.ArrayList<V3>(33);
    var p = a.add(aTangent);
    var q = b.sub(bTangent);
    for (int i = 0; i <= 32; i++) {
      double t = i / 32d, u = 1 - t;
      points.add(a.mul(u*u*u).add(p.mul(3*u*u*t)).add(q.mul(3*u*t*t)).add(b.mul(t*t*t)));
    }
    return List.copyOf(points);
  }

  private DrivingPhysics.State follow(DrivingPhysics.State normal, V3 aim,
      boolean drifting, double oldSpeed) {
    guided = true;
    double magnitude = Math.hypot(normal.vx(), normal.vz());
    double speed = drifting ? Math.max(oldSpeed, magnitude) : magnitude;
    double span = aim.horizontal();
    if (speed < .003 || span < 1e-7) return normal;
    double yaw = Math.toDegrees(Math.atan2(-aim.x(), aim.z()));
    return new DrivingPhysics.State(aim.x() / span * speed, aim.z() / span * speed,
        normal.yaw() + Math.clamp(Mth.wrapDegrees(yaw - normal.yaw()), -20, 20));
  }

  private static double remaining(Location lane) {
    return lane.direction() > 0 ? lane.path().length - lane.distance() : lane.distance();
  }

  private Exit exit(RoadNetwork network, Location from, boolean junctionAssist, double look) {
    Exit best = null;
    for (var id : from.road().junctions()) {
      var node = network.junction(id);
      if (node == null) continue;
      for (var approach : node.attachments()) {
        if (!approach.road().equals(from.road().id())
            || approach.lane() >= 0 && approach.lane() != from.lane()) continue;
        double join = from.path().distance(approach.segment(), approach.t());
        double remaining = (join - from.distance()) * from.direction();
        if (remaining < -.7 || remaining > look) continue;
        boolean ends = Math.abs(remaining - remaining(from)) < .5;
        if (!ends && (!junctionAssist || pendingTurn == 0)) continue;
        for (var target : node.attachments()) {
          if (target.road().equals(from.road().id())) continue;
          var other = network.road(target.road());
          if (other == null) continue;
          var path = new RoadPath(other);
          double station = path.distance(target.segment(), target.t());
          for (int lane = 0; lane < other.settings().maxLanes(); lane++) {
            if (target.lane() >= 0 && lane != target.lane()) continue;
            int direction = other.laneDirection(lane);
            if (direction > 0 ? station > path.length - .25 : station < .25) continue;
            if (path.laneWidth(lane, path.at(station + direction * .25)) < .25) continue;
            var choice = new Location(path, lane, direction, station);
            var turn = JunctionPaintBuilder.classifyTurn(from.forward(join), choice.forward(station));
            if (node.turningRestrictions().contains(turn.name())) continue;
            if (pendingTurn != 0 && junctionAssist
                ? turn != (pendingTurn < 0 ? JunctionPaintBuilder.Turn.LEFT : JunctionPaintBuilder.Turn.RIGHT)
                : turn != JunctionPaintBuilder.Turn.STRAIGHT) continue;
            double gap = choice.point(station).distance(from.point(join));
            double score = Math.max(0, remaining) * 2 + gap;
            if (best == null || score < best.score()) best = new Exit(choice, remaining, score);
          }
        }
      }
    }
    return best;
  }
}
