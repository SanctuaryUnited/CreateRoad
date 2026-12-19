package dev.jonny.createroads.paint;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;

/** Baked on the paint worker. Road-aligned masks share their exact silhouette with the gallery. */
public final class ArtworkMesh {
  private ArtworkMesh() {}

  public static List<RoadMeshBuilder.Quad> build(
      RoadSpline road, List<JunctionMeshBuilder.Patch> patches) {
    if (road.paint().artwork().decals().isEmpty() && road.paint().artwork().crossings().isEmpty())
      return List.of();
    var path = new RoadPath(road);
    var out = new ArrayList<RoadMeshBuilder.Quad>();
    for (var d : road.paint().artwork().decals()) {
      if (d.lane() >= road.settings().maxLanes()) continue;
      if (d.symbol().arrow()) {
        ArrowMesh.add(out, path, patches, d);
        continue;
      }
      double at = d.station() * path.length;
      int direction = road.laneDirection(d.lane()) * (d.reverse() ? -1 : 1);
      double width = DecalPlacement.width(road, d), length = DecalPlacement.length(road, d);
      for (var r : PavementAtlas.shape(d.symbol(), d.text(), d.spacing(), d.vertical()))
        rect(
            out,
            path,
            patches,
            at,
            (r.x() - .5) * width + d.lateral(),
            (.5 - r.y() - r.height()) * length,
            r.width() * width,
            r.height() * length,
            d.rotation(),
            direction,
            d.lane(),
            d.lane(),
            RoadPaint.color(d.color()),
            true);
    }
    for (var c : road.paint().artwork().crossings()) {
      if (c.lastLane() >= road.settings().maxLanes()) continue;
      double at = c.station() * path.length;
      var sample = path.at(at);
      double lo = path.boundary(c.firstLane(), sample),
          hi = path.boundary(c.lastLane() + 1, sample);
      double middle = (lo + hi) / 2, span = hi - lo;
      if (span < .1) continue;
      int dir = c.reverse() ? -1 : 1;
      int color = RoadPaint.color(c.color());
      if (c.style() != RoadArtwork.CrossingStyle.TRANSVERSE) {
        for (double x =
                -span / 2
                    - (c.style() == RoadArtwork.CrossingStyle.DIAGONAL_HATCH ? c.depth() * .7 : 0);
            x
                < span / 2
                    + (c.style() == RoadArtwork.CrossingStyle.DIAGONAL_HATCH ? c.depth() * .7 : 0)
                    - 1e-6;
            x += c.stripe() + c.gap()) {
          double w = c.stripe();
          rect(
              out,
              path,
              patches,
              at,
              x,
              -c.depth() / 2,
              w,
              c.depth(),
              c.rotation(),
              dir,
              c.firstLane(),
              c.lastLane(),
              color,
              false,
              c.style() == RoadArtwork.CrossingStyle.DIAGONAL_HATCH ? .7 : 0);
        }
      }
      if (c.style() != RoadArtwork.CrossingStyle.CONTINENTAL)
        for (int sign : new int[] {-1, 1})
          rect(
              out,
              path,
              patches,
              at,
              -span / 2,
              sign * c.depth() / 2 - .08,
              span,
              .16,
              c.rotation(),
              dir,
              c.firstLane(),
              c.lastLane(),
              color,
              false);
      if (c.stopLine()) stop(out, path, patches, c, color, false);
    }
    return List.copyOf(out);
  }

  public static List<RoadMeshBuilder.Quad> clearanceFaces(RoadSpline road) {
    if (road.paint().artwork().crossings().isEmpty()) return List.of();
    var path = new RoadPath(road);
    var out = new ArrayList<RoadMeshBuilder.Quad>();
    for (var c : road.paint().artwork().crossings()) {
      if (c.lastLane() >= road.settings().maxLanes()) continue;
      double at = c.station() * path.length;
      var sample = path.at(at);
      double span = path.boundary(c.lastLane() + 1, sample) - path.boundary(c.firstLane(), sample);
      rect(
          out,
          path,
          List.of(),
          at,
          -span / 2 - .15,
          -c.depth() / 2 - .12,
          span + .3,
          c.depth() + .24,
          c.rotation(),
          c.reverse() ? -1 : 1,
          c.firstLane(),
          c.lastLane(),
          0,
          false);
      if (c.stopLine()) stop(out, path, List.of(), c, 0, true);
    }
    return List.copyOf(out);
  }

  private static void stop(
      List<RoadMeshBuilder.Quad> out,
      RoadPath path,
      List<JunctionMeshBuilder.Patch> patches,
      RoadArtwork.Crossing c,
      int color,
      boolean clearance) {
    int dir = c.reverse() ? -1 : 1, first = -1, last = -1;
    double at = c.station() * path.length;
    var sample = path.at(at + dir * (-c.depth() / 2 - c.setback()));
    for (int lane = c.firstLane(); lane <= c.lastLane(); lane++)
      if (path.road.laneDirection(lane) == dir && path.laneWidth(lane, sample) > .1) {
        if (first < 0) first = lane;
        last = lane;
      }
    if (first < 0) return;
    double span = path.boundary(last + 1, sample) - path.boundary(first, sample);
    rect(
        out,
        path,
        patches,
        at,
        -span / 2 - (clearance ? .15 : 0),
        -c.depth() / 2 - c.setback() - (clearance ? .27 : .2),
        span + (clearance ? .3 : 0),
        clearance ? .54 : .4,
        0,
        dir,
        first,
        last,
        color,
        false);
  }

  private static void rect(
      List<RoadMeshBuilder.Quad> out,
      RoadPath p,
      List<JunctionMeshBuilder.Patch> patches,
      double station,
      double x,
      double y,
      double width,
      double height,
      double rotation,
      int direction,
      int first,
      int last,
      int color,
      boolean laneRelative) {
    rect(
        out,
        p,
        patches,
        station,
        x,
        y,
        width,
        height,
        rotation,
        direction,
        first,
        last,
        color,
        laneRelative,
        0);
  }

  private static void rect(
      List<RoadMeshBuilder.Quad> out,
      RoadPath p,
      List<JunctionMeshBuilder.Patch> patches,
      double station,
      double x,
      double y,
      double width,
      double height,
      double rotation,
      int direction,
      int first,
      int last,
      int color,
      boolean laneRelative,
      double shear) {
    double step = .3;
    for (double v = y; v < y + height - 1e-8; v += step) {
      double to = Math.min(y + height, v + step);
      var a =
          point(
              p,
              patches,
              station,
              x + v * shear,
              v,
              rotation,
              direction,
              first,
              last,
              laneRelative);
      var b =
          point(
              p,
              patches,
              station,
              x + to * shear,
              to,
              rotation,
              direction,
              first,
              last,
              laneRelative);
      var c =
          point(
              p,
              patches,
              station,
              x + width + to * shear,
              to,
              rotation,
              direction,
              first,
              last,
              laneRelative);
      var d =
          point(
              p,
              patches,
              station,
              x + width + v * shear,
              v,
              rotation,
              direction,
              first,
              last,
              laneRelative);
      if (a == null || b == null || c == null || d == null) continue;
      // Upward winding in both travel directions.
      var q = new RoadMeshBuilder.Quad(a, b, c, d, color);
      if (q.normal().y() < 0) q = new RoadMeshBuilder.Quad(d, c, b, a, color);
      if (a.distance(d) > 1e-6 || b.distance(c) > 1e-6) out.add(q);
    }
  }

  private static V3 point(
      RoadPath p,
      List<JunctionMeshBuilder.Patch> patches,
      double station,
      double x,
      double y,
      double rotation,
      int direction,
      int first,
      int last,
      boolean laneRelative) {
    double r = Math.toRadians(rotation),
        dx = (x * Math.cos(r) - y * Math.sin(r)) * direction,
        dy = (x * Math.sin(r) + y * Math.cos(r)) * direction;
    double distance = station + dy;
    if (distance < 0 || distance > p.length) return null;
    var s = p.at(distance);
    double lo = p.boundary(first, s), hi = p.boundary(last + 1, s);
    if (hi - lo < .05) return null;
    if (laneRelative) dx = -dx + p.laneOffset(first, s);
    else dx += (lo + hi) / 2;
    // Diagonal-hatch shear is applied by the crossing author before this helper.
    dx = Math.clamp(dx, lo + .015, hi - .015);
    V3 point = RoadMeshBuilder.edge(s, dx, .027);
    for (var patch : patches)
      if (patch.contains(point.x(), point.z()))
        return new V3(point.x(), patch.height(point.x(), point.z()) + .027, point.z());
    return point;
  }
}
