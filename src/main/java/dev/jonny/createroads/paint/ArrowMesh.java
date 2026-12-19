package dev.jonny.createroads.paint;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.geom.util.AffineTransformation;
import org.locationtech.jts.operation.overlayng.*;
import org.locationtech.jts.triangulate.polygon.PolygonTriangulator;

/** Continuous vector paint, clipped in road coordinates before draping; never vertex-squashed. */
final class ArrowMesh {
  private static final GeometryFactory GF = new GeometryFactory();
  private static final double STEP = .3;

  static void add(
      List<RoadMeshBuilder.Quad> out,
      RoadPath path,
      List<JunctionMeshBuilder.Patch> patches,
      RoadArtwork.Decal decal) {
    double angle = Math.toRadians(decal.rotation()), c = Math.cos(angle), s = Math.sin(angle);
    double width = path.road.settings().laneWidth() * .72 * decal.scale(),
        length = 5 * decal.scale();
    var shape =
        new AffineTransformation(
                width * c,
                -length * s,
                decal.lateral() * c,
                width * s,
                length * c,
                decal.lateral() * s)
            .transform(PavementArrows.normalized(decal.symbol()));
    var bounds = shape.getEnvelopeInternal();
    double station = decal.station() * path.length;
    int direction = path.road.laneDirection(decal.lane()) * (decal.reverse() ? -1 : 1);
    double minY = Math.max(bounds.getMinY(), direction > 0 ? -station : station - path.length);
    double maxY = Math.min(bounds.getMaxY(), direction > 0 ? path.length - station : station);
    for (double y = minY; y < maxY - 1e-8; y += STEP) {
      double end = Math.min(y + STEP, maxY);
      double a =
          Math.max(0, path.laneWidth(decal.lane(), path.at(station + direction * y)) / 2 - .015);
      double b =
          Math.max(0, path.laneWidth(decal.lane(), path.at(station + direction * end)) / 2 - .015);
      if (Math.max(a, b) < .01) continue;
      var domain =
          GF.createPolygon(
              new Coordinate[] {
                new Coordinate(-a, y),
                new Coordinate(a, y),
                new Coordinate(b, end),
                new Coordinate(-b, end),
                new Coordinate(-a, y)
              });
      var strip = OverlayNGRobust.overlay(shape, domain, OverlayNG.INTERSECTION);
      if (strip.isEmpty() || strip.getArea() < 1e-10) continue;
      var box = strip.getEnvelopeInternal();
      for (double x = box.getMinX(); x < box.getMaxX() - 1e-8; x += STEP) {
        double right = Math.min(x + STEP, box.getMaxX());
        var tile = GF.toGeometry(new Envelope(x, right, y, end));
        var part = OverlayNGRobust.overlay(strip, tile, OverlayNG.INTERSECTION);
        for (int i = 0; i < part.getNumGeometries(); i++) {
          var poly = part.getGeometryN(i);
          if (!(poly instanceof Polygon) || poly.getArea() < 1e-10) continue;
          var triangles = PolygonTriangulator.triangulate(poly);
          for (int j = 0; j < triangles.getNumGeometries(); j++) {
            var points = triangles.getGeometryN(j).getCoordinates();
            V3 p = point(path, patches, station, direction, decal.lane(), points[0]),
                q = point(path, patches, station, direction, decal.lane(), points[1]),
                r = point(path, patches, station, direction, decal.lane(), points[2]);
            int color = RoadPaint.color(decal.color());
            var face = new RoadMeshBuilder.Quad(p, q, r, r, color);
            out.add(face.normal().y() < 0 ? new RoadMeshBuilder.Quad(p, r, q, q, color) : face);
          }
        }
      }
    }
  }

  private static V3 point(
      RoadPath path,
      List<JunctionMeshBuilder.Patch> patches,
      double station,
      int direction,
      int lane,
      Coordinate local) {
    var sample = path.at(Math.clamp(station + direction * local.y, 0, path.length));
    // Road Sample.right points toward physical left; artwork x points toward driver right.
    var p = RoadMeshBuilder.edge(sample, path.laneOffset(lane, sample) - direction * local.x, .027);
    for (var patch : patches)
      if (patch.contains(p.x(), p.z()))
        return new V3(p.x(), patch.height(p.x(), p.z()) + .027, p.z());
    return p;
  }
}
