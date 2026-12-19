package dev.jonny.createroads.road;

import dev.jonny.createroads.math.V3;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** One editable parent with stable, constrained offset-spline children; no duplicate road decks. */
public record RoadSplineGroup(UUID id, RoadSpline parent, List<LaneSpline> children) {
  public RoadSplineGroup {
    children = List.copyOf(children);
  }

  public record LaneSpline(
      UUID id, UUID parentId, int lane, int direction, double offset, RoadSpline parent) {
    public boolean open(int segment, double t) {
      if (!parent.settings().transitioning()) return true;
      var path = new RoadPath(parent);
      var s = path.at(path.distance(segment, t));
      return path.laneWidth(lane, s) >= parent.settings().laneWidth() - 1e-6;
    }

    public V3 at(int segment, double t) {
      V3 tangent = parent.tangent(segment, t);
      V3 right = new V3(tangent.z(), 0, -tangent.x()).normalized();
      if (parent.settings().transitioning()) {
        var path = new RoadPath(parent);
        double distance = path.distance(segment, t);
        return RoadMeshBuilder.edge(
            path.at(distance),
            path.laneOffset(lane, path.at(distance)),
            -RoadMeshBuilder.SURFACE_OFFSET);
      }
      double bank =
          parent.points().get(segment).bank() * (1 - t)
              + parent.points().get(segment + 1).bank() * t;
      return parent
          .at(segment, t)
          .add(right.mul(offset))
          .add(0, Math.tan(Math.toRadians(bank)) * offset, 0);
    }

    public List<V3> samples(double spacing) {
      List<V3> points;
      if (parent.settings().transitioning()) {
        var path = new RoadPath(parent);
        points =
            parent.samples(spacing).stream()
                .map(
                    s ->
                        RoadMeshBuilder.edge(
                            s, path.laneOffset(lane, s), -RoadMeshBuilder.SURFACE_OFFSET))
                .toList();
      } else points = parent.samples(spacing).stream().map(s -> at(s.segment(), s.t())).toList();
      if (direction > 0) return points;
      var reversed = new ArrayList<>(points);
      Collections.reverse(reversed);
      return List.copyOf(reversed);
    }
  }

  public static RoadSplineGroup of(RoadSpline parent) {
    List<LaneSpline> lanes = new ArrayList<>();
    if (parent.settings().maxLanes() >= 1)
      for (int i = 0; i < parent.settings().maxLanes(); i++) {
        UUID id =
            UUID.nameUUIDFromBytes((parent.id() + ":lane:" + i).getBytes(StandardCharsets.UTF_8));
        lanes.add(
            new LaneSpline(
                id,
                parent.id(),
                i,
                parent.laneDirection(i),
                (i + .5 - parent.settings().lanes() / 2d) * parent.settings().laneWidth(),
                parent));
      }
    return new RoadSplineGroup(parent.id(), parent, lanes);
  }
}
