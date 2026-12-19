package dev.jonny.createroads.anchor;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import java.util.*;

/** Pure connection drafting shared by client interaction and regression fixtures. */
public final class AnchorConnections {
  private AnchorConnections() {}

  public record Port(RoadControlPoint point, RoadConnections.Request attachment, String label) {}

  public static Port parent(RoadControlPoint point) {
    return new Port(point, null, "Parent Anchor");
  }

  public static Port child(
      RoadSpline road, int lane, int segment, double t, RoadSettings settings) {
    var exact = RoadConnections.lanePoint(road, lane, segment, t);
    var snapped = Snapping.position(exact, settings.grid(), settings.verticalGrid());
    if (!RoadConnections.near(snapped, exact))
      throw new IllegalArgumentException(
          "This child anchor is outside the selected grid tolerance. Choose a finer grid.");
    var tangent = road.tangent(segment, t).mul(road.laneDirection(lane));
    UUID id =
        UUID.nameUUIDFromBytes(
            (road.id() + ":child:" + lane + ":" + segment + ":" + t)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    return new Port(
        new RoadControlPoint(
            snapped,
            Snapping.yaw(Snapping.heading(new V3(0, 0, 0), tangent), settings.yawStep()),
            0,
            tangent.y() / Math.max(.01, tangent.horizontal()),
            1,
            12,
            id),
        new RoadConnections.Request(0, road.id(), road.revision(), segment, t, lane),
        "Child Anchor • Lane " + (lane + 1));
  }

  /**
   * Infer counts only at unambiguous, aligned parent continuations; branches retain tool settings.
   */
  public static RoadSettings connectionSettings(
      Port start, Port end, Collection<RoadSpline> roads, RoadSettings chosen) {
    if (chosen.transitioning() || start.attachment() != null || end.attachment() != null)
      return chosen;
    var a = endpointProfile(start, end, roads);
    var b = endpointProfile(end, start, roads);
    int from = a == null ? chosen.lanes() : a.lanes(), to = b == null ? chosen.lanes() : b.lanes();
    if (from == to) return chosen;
    var base = a == null ? chosen : a;
    return new RoadSettings(
        from,
        base.laneWidth(),
        base.shoulder(),
        chosen.surface(),
        chosen.centerMarkings(),
        chosen.edgeMarkings(),
        chosen.grid(),
        chosen.yawStep(),
        chosen.verticalGrid(),
        chosen.elevation(),
        chosen.speedLimit(),
        chosen.junctionMarkings(),
        chosen.trafficSide(),
        chosen.flow(),
        to,
        Math.max(chosen.transitionLength(), Math.abs(to - from) * base.laneWidth() * 3),
        -1,
        1);
  }

  private static RoadSettings endpointProfile(
      Port port, Port toward, Collection<RoadSpline> roads) {
    RoadSettings found = null;
    var direction = toward.point().position().sub(port.point().position()).normalized();
    for (var road : roads)
      for (int end : new int[] {0, 1}) {
        var cp = end == 0 ? road.points().getFirst() : road.points().getLast();
        if (!Objects.equals(cp.anchor(), port.point().anchor())) continue;
        int segment = end == 0 ? 0 : road.segments() - 1;
        double t = end;
        if (Math.abs(road.tangent(segment, t).dot(direction)) < .94) continue;
        int lanes = end == 0 ? road.settings().lanes() : road.settings().endLanes();
        var value =
            road.settings()
                .withProfile(road.settings().flow(), lanes, road.settings().transitionLength());
        value =
            new RoadSettings(
                lanes,
                value.laneWidth(),
                value.shoulder(),
                value.surface(),
                value.centerMarkings(),
                value.edgeMarkings(),
                value.grid(),
                value.yawStep(),
                value.verticalGrid(),
                value.elevation(),
                value.speedLimit(),
                value.junctionMarkings(),
                value.trafficSide());
        if (found != null
            && (found.lanes() != value.lanes()
                || found.laneWidth() != value.laneWidth()
                || found.shoulder() != value.shoulder())) return null;
        found = value;
      }
    return found;
  }

  public static String invalid(Port start, Port end, Collection<RoadSpline> roads) {
    if (start == null || end == null) return "Aim at a parent or child anchor.";
    if (Objects.equals(start.point.anchor(), end.point.anchor())
        || start.point.position().distance(end.point.position()) < 1)
      return "Start and destination must be different anchors at least one block apart.";
    if (start.point.position().distance(end.point.position()) > 128)
      return "Anchors are over 128 blocks apart. Add an intermediate parent.";
    for (var r : roads) {
      var a = r.points().getFirst().anchor();
      var b = r.points().getLast().anchor();
      if (a != null
          && b != null
          && (a.equals(start.point.anchor()) && b.equals(end.point.anchor())
              || b.equals(start.point.anchor()) && a.equals(end.point.anchor())))
        return "These anchors already have a road segment. Select that segment to edit it.";
    }
    return "";
  }

  public static List<RoadConnections.Request> requests(
      Port start, Port end, Collection<RoadSpline> roads) {
    var links = new LinkedHashSet<RoadConnections.Request>();
    var ordered = roads.stream().sorted(Comparator.comparing(RoadSpline::id)).toList();
    for (int i = 0; i < 2; i++) {
      var port = i == 0 ? start : end;
      if (port.attachment != null) {
        var a = port.attachment;
        var target =
            ordered.stream()
                .filter(r -> r.id().equals(a.road()))
                .findFirst()
                .orElseThrow(
                    () ->
                        new IllegalArgumentException(
                            "The child anchor's road disappeared. Select it again."));
        links.add(
            new RoadConnections.Request(
                i, a.road(), target.revision(), a.segment(), a.t(), a.lane()));
      }
      for (var r : ordered)
        for (int p = 0; p < r.points().size(); p++)
          if (port.point.anchor() != null && port.point.anchor().equals(r.points().get(p).anchor()))
            links.add(
                new RoadConnections.Request(
                    i,
                    r.id(),
                    r.revision(),
                    p == r.points().size() - 1 ? p - 1 : p,
                    p == r.points().size() - 1 ? 1 : 0,
                    -1));
    }
    return List.copyOf(links);
  }

  /** Parent arrows are axes; orient a new segment along that axis toward its destination. */
  public static List<RoadControlPoint> points(Port start, Port end) {
    V3 direction = end.point.position().sub(start.point.position());
    var a = start.point;
    var b = end.point;
    if (start.attachment == null && Snapping.direction(a.yaw()).dot(direction) < -1e-6)
      a = a.heading(Snapping.wrap(a.yaw() + 180));
    if (end.attachment == null && Snapping.direction(b.yaw()).dot(direction) < -1e-6)
      b = b.heading(Snapping.wrap(b.yaw() + 180));
    return List.of(a, b);
  }
}
