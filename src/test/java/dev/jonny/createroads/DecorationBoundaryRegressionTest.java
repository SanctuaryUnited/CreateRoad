package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.overlayng.OverlayNGRobust;

class DecorationBoundaryRegressionTest {
  @Test
  void clippedUndersidesKeepTheirDownwardFacingNormal() {
    var f = new CosmeticUpdateTest().junction();
    var patch = f.n().geometry.forRoad(f.a().id()).getFirst();
    var face =
        new RoadMeshBuilder.Quad(
            new V3(-.5, 65, -.5),
            new V3(.5, 65, -.5),
            new V3(.5, 65, .5),
            new V3(-.5, 65, .5),
            0xffaaaaaa);
    assertTrue(face.normal().y() < -.9);
    var clipped = patch.decorationInside(face);
    assertFalse(clipped.isEmpty());
    assertTrue(
        clipped.stream().allMatch(q -> q.normal().y() < -.9),
        "Clipping must not turn guardrail undersides into upward-facing faces");
  }

  RoadModule rail(RoadSpline r, int id) {
    return new RoadModule(
        new UUID(0, id), "guardrail", List.of(r.id()), Map.of("decorStyle", "STEEL"));
  }

  @Test
  void matchingCurvedRampRailsStayOnTheMergedExterior() {
    var f = new RampDecorationTest().fixture(false, true);
    var a = rail(f.parent(), 1);
    var b = rail(f.child(), 2);
    var roads = Map.of(f.parent().id(), f.parent(), f.child().id(), f.child());
    var patches = f.net().geometry.forRoad(f.parent().id());
    int checked = 0;
    for (var m : List.of(a, b)) {
      var mesh =
          ModuleMeshBuilder.build(
              m, roads.get(m.roads().getFirst()), patches, List.of(a, b), roads);
      for (var q : mesh.quads()) {
        var p = q.a().add(q.b()).add(q.c()).add(q.d()).mul(.25);
        for (var patch : patches) {
          if (!patch.contains(p.x(), p.z())) continue;
          double distance = Double.POSITIVE_INFINITY;
          for (var edge : patch.exteriorEdges()) {
            var d = edge.b().sub(edge.a());
            double t =
                Math.clamp(
                    ((p.x() - edge.a().x()) * d.x() + (p.z() - edge.a().z()) * d.z())
                        / Math.max(1e-12, d.x() * d.x() + d.z() * d.z()),
                    0,
                    1);
            distance = Math.min(distance, p.sub(edge.a().lerp(edge.b(), t)).horizontal());
          }
          checked++;
          assertTrue(
              distance < .7, "Rail crosses drivable junction instead of its exterior: " + distance);
        }
      }
    }
    assertTrue(checked > 10);
  }

  @Test
  void matchingFlatIntersectionRailsFormFourContinuousExteriorRuns() {
    var f = new CosmeticUpdateTest().junction();
    var a = rail(f.a(), 1);
    var b = rail(f.b(), 2);
    var roads = Map.of(f.a().id(), f.a(), f.b().id(), f.b());
    var gf = new GeometryFactory();
    var parts = new ArrayList<Geometry>();
    for (var m : List.of(a, b)) {
      var mesh =
          ModuleMeshBuilder.build(
              m,
              roads.get(m.roads().getFirst()),
              f.n().geometry.forRoad(f.a().id()),
              List.of(a, b),
              roads);
      for (var q : mesh.quads()) {
        if (q.normal().y() < .9 || q.a().y() < 64.9) continue;
        var poly =
            gf.createPolygon(new Coordinate[] {c(q.a()), c(q.b()), c(q.c()), c(q.d()), c(q.a())});
        if (poly.getArea() > 1e-10) parts.add(poly);
      }
    }
    // Ignore sub-micrometre overlay roundoff; a visible seam is many orders larger.
    var area = OverlayNGRobust.union(parts, gf).buffer(1e-7);
    var components = new ArrayList<String>();
    for (int i = 0; i < area.getNumGeometries(); i++)
      components.add(
          area.getGeometryN(i).getArea() + " " + area.getGeometryN(i).getEnvelopeInternal());
    assertEquals(
        4,
        area.getNumGeometries(),
        "Guardrail tops have disconnected pieces at junction seams: " + components);
  }

  @Test
  void clippedWoodPostsRemainVerticalOnBankedCurvedRamp() {
    var f = new RampDecorationTest().fixture(false, true);
    var roads = Map.of(f.parent().id(), f.parent(), f.child().id(), f.child());
    var a =
        new RoadModule(
            new UUID(0, 1),
            "guardrail",
            List.of(f.parent().id()),
            Map.of("decorStyle", "WOOD_POST"));
    var b = new RoadModule(new UUID(0, 2), "guardrail", List.of(f.child().id()), a.parameters());
    int checked = 0;
    for (var m : List.of(a, b)) {
      var mesh =
          ModuleMeshBuilder.build(
              m,
              roads.get(m.roads().getFirst()),
              f.net().geometry.forRoad(f.parent().id()),
              List.of(a, b),
              roads);
      var vertices =
          mesh.quads().stream()
              .filter(q -> q.color() == 0xff806044)
              .flatMap(q -> List.of(q.a(), q.b(), q.c(), q.d()).stream())
              .toList();
      var keys = new HashSet<String>();
      vertices.forEach(v -> keys.add(key(v)));
      for (var v : vertices) {
        assertTrue(
            keys.contains(key(v.add(0, .92, 0))) || keys.contains(key(v.add(0, -.92, 0))),
            "Clipped post lost its vertically paired top/bottom vertex at " + v);
        checked++;
      }
    }
    assertTrue(checked > 20);
  }

  String key(V3 p) {
    return Math.round(p.x() * 10000)
        + ":"
        + Math.round(p.y() * 10000)
        + ":"
        + Math.round(p.z() * 10000);
  }

  Coordinate c(V3 p) {
    return new Coordinate(p.x(), p.z());
  }
}
