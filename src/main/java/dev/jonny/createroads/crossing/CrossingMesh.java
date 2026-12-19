package dev.jonny.createroads.crossing;

import dev.jonny.createroads.collision.RoadCollisionRaster;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.geom.util.GeometryFixer;
import org.locationtech.jts.operation.overlayng.*;
import org.locationtech.jts.triangulate.polygon.PolygonTriangulator;

/** Raised rubber infill, tapered outer panels and recessed flangeways; no track blocks changed. */
public final class CrossingMesh {
  private static final GeometryFactory GF = new GeometryFactory();
  // Create 6 standard track: rail centres +/-0.965, model head height 5.54375/16.
  public static final double HEAD = 5.54375 / 16, INNER = .78, OUTER = 1.16, EXTENT = 2.1;

  private record Band(Geometry polygon, V3 a, V3 b, int priority, int color) {}

  private CrossingMesh() {}

  public static ModuleMeshBuilder.Mesh build(
      RoadModule module,
      RoadSpline road,
      List<JunctionMeshBuilder.Patch> patches,
      Collection<RoadModule> modules) {
    var origin = road.points().getFirst().position();
    int infill=CrossingData.street(module)?0xff404348:0xff45494b;
    var bands = new ArrayList<Band>();
    var gaps = new ArrayList<Geometry>();
    for (var path : CrossingData.paths(module))
      for (int i = 1; i < path.size(); i++) {
        var a = path.get(i - 1);
        var b = path.get(i);
        var d = b.sub(a);
        if (d.horizontal() < 1e-6 || Math.abs(d.y()) / d.horizontal() > .08) continue;
        bands.add(new Band(ribbon(a, b, -EXTENT, EXTENT, origin), a, b, 0, 0xff222528));
        bands.add(new Band(ribbon(a, b, -INNER, INNER, origin), a, b, 2, infill));
        bands.add(new Band(ribbon(a, b, -EXTENT, -OUTER, origin), a, b, 1, infill));
        bands.add(new Band(ribbon(a, b, OUTER, EXTENT, origin), a, b, 1, infill));
        gaps.add(ribbon(a, b, -OUTER, -INNER, origin));
        gaps.add(ribbon(a, b, INNER, OUTER, origin));
      }
    bands.sort(Comparator.comparingInt(Band::priority).reversed());
    Geometry channels = gaps.isEmpty() ? GF.createPolygon() : OverlayNGRobust.union(gaps, GF);
    var source = new ArrayList<RoadMeshBuilder.Quad>();
    RoadMeshBuilder.surface(road, .5, patches).forEach(s -> source.addAll(s.quads()));
    for (var patch : patches) {
      boolean owner =
          modules.stream()
              .filter(m -> m.type().equals(module.type()))
              .filter(m -> m.roads().stream().anyMatch(patch.roads()::contains))
              .map(RoadModule::id)
              .min(UUID::compareTo)
              .orElse(module.id())
              .equals(module.id());
      if (owner) source.addAll(patch.deck());
    }
    var faces = new ArrayList<RoadMeshBuilder.Quad>();
    for (var q : source) {
      Geometry available = polygon(q, origin);
      for (var band : bands) {
        if (available.isEmpty()) break;
        if (!available.getEnvelopeInternal().intersects(band.polygon.getEnvelopeInternal()))
          continue;
        Geometry area =
            polygonal(OverlayNGRobust.overlay(available, band.polygon, OverlayNG.INTERSECTION));
        if (band.priority > 0)
          area = polygonal(OverlayNGRobust.overlay(area, channels, OverlayNG.DIFFERENCE));
        if (area.isEmpty() || area.getArea() < 1e-9) continue;
        // Suppress another elevation of a looping spline at every clipped triangle.
        var tris = PolygonTriangulator.triangulate(area);
        for (int ti = 0; ti < tris.getNumGeometries(); ti++) {
          var cs = tris.getGeometryN(ti).getCoordinates();
          if (cs.length < 3) continue;
          var verts = new V3[3];
          boolean valid = true;
          for (int k = 0; k < 3; k++) {
            double x = cs[k].x + origin.x(), z = cs[k].y + origin.z();
            double base = JunctionMeshBuilder.heightOn(q, x, z);
            var delta = band.b.sub(band.a);
            double len2 = delta.x() * delta.x() + delta.z() * delta.z();
            double t =
                Math.clamp(
                    ((x - band.a.x()) * delta.x() + (z - band.a.z()) * delta.z()) / len2, 0, 1);
            double railY = band.a.y() + delta.y() * t;
            if (Math.abs(base - railY) > .24) {
              valid = false;
              break;
            }
            double lateral =
                Math.abs((x - band.a.x()) * delta.z() - (z - band.a.z()) * delta.x())
                    / Math.sqrt(len2);
            double blend =
                band.priority == 2 ? 1 : Math.clamp((EXTENT - lateral) / (EXTENT - 1.45), 0, 1);
            double height =
                band.priority == 0
                    ? base + .032
                    : base + .038 + Math.max(0, railY + HEAD - .03 - base - .038) * blend;
            verts[k] = new V3(x, height, z);
          }
          if (!valid) continue;
          var face = new RoadMeshBuilder.Quad(verts[0], verts[1], verts[2], verts[2], band.color);
          if (face.normal().y() < 0)
            face = new RoadMeshBuilder.Quad(verts[2], verts[1], verts[0], verts[0], band.color);
          faces.add(face);
        }
        available = polygonal(OverlayNGRobust.overlay(available, area, OverlayNG.DIFFERENCE));
      }
    }
    return new ModuleMeshBuilder.Mesh(faces, RoadCollisionRaster.buildDeckQuads(faces));
  }

  private static Geometry polygonal(Geometry geometry) {
    if (geometry instanceof Polygon || geometry instanceof MultiPolygon) return geometry;
    @SuppressWarnings("unchecked")
    var polygons =
        (List<Geometry>)
            (List<?>) org.locationtech.jts.geom.util.PolygonExtracter.getPolygons(geometry);
    return polygons.isEmpty() ? GF.createPolygon() : OverlayNGRobust.union(polygons, GF);
  }

  private static Geometry ribbon(V3 a, V3 b, double lo, double hi, V3 origin) {
    var d = b.sub(a);
    var n = new V3(d.z(), 0, -d.x()).normalized();
    return polygon(
        new RoadMeshBuilder.Quad(
            a.add(n.mul(lo)), b.add(n.mul(lo)), b.add(n.mul(hi)), a.add(n.mul(hi)), 0),
        origin);
  }

  private static Geometry polygon(RoadMeshBuilder.Quad q, V3 o) {
    var points = new Coordinate[] {c(q.a(), o), c(q.b(), o), c(q.c(), o), c(q.d(), o), c(q.a(), o)};
    var p = GF.createPolygon(points);
    return p.isValid() ? p : GeometryFixer.fix(p);
  }

  private static Coordinate c(V3 p, V3 o) {
    return new Coordinate(p.x() - o.x(), p.z() - o.z());
  }
}
