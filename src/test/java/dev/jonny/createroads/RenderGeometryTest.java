package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.ModuleMeshBuilder;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Shader inputs must remain finite and face the lit side of each surface. */
class RenderGeometryTest {
  @Test
  void slopedBankedRoadAndPaintNormalsFollowTheSurface() {
    var road =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(new V3(.5, 64, .5), 0, 12),
                new RoadControlPoint(new V3(.5, 72, 32.5), 0, 12)));
    for (var section : RoadMeshBuilder.build(road, .5))
      for (var q : section.quads()) {
        V3 n = q.normal();
        assertTrue(n.finite());
        assertEquals(1, n.length(), 1e-8);
        assertEquals(0, n.dot(q.b().sub(q.a())), 1e-7);
        if (q.color() != 0xff24262a) {
          assertTrue(n.y() > .9);
          assertTrue(n.x() < -.1, "bank must tilt lighting across the road");
          assertTrue(n.z() < -.1, "uphill tangent must tilt the normal");
        }
      }
  }

  @Test
  void bothRoadShoulderWallsFaceOutward() {
    var road = GeometryTest.straight(64);
    for (var section : RoadMeshBuilder.build(road, .5))
      for (var q : section.quads())
        if (q.color() == 0xff24262a) {
          assertTrue(q.normal().x() * (q.a().x() - .5) > 0);
          assertEquals(0, q.normal().y(), 1e-8);
        }
  }

  @Test
  void triangulatedJunctionAsphaltAndPaintFaceUpAtLargeCoordinates() {
    var f = JunctionMeshTest.fixture(270, 3, 1_000_000);
    var patches = JunctionMeshBuilder.build(f.roads(), List.of(f.junction()), List.of());
    List<RoadMeshBuilder.Quad> quads = new ArrayList<>();
    patches.forEach(p -> quads.addAll(p.quads()));
    f.roads()
        .values()
        .forEach(r -> RoadMeshBuilder.build(r, .5, patches).forEach(s -> quads.addAll(s.quads())));
    assertTrue(quads.stream().anyMatch(q -> q.c().equals(q.d())));
    for (var q : quads) {
      assertTrue(q.normal().finite());
      if (q.color() != 0xff24262a) assertTrue(q.normal().y() > 0, "deck/paint must face sky");
    }
  }

  @Test
  void tunnelInnerAndOuterFacesPointTowardTheirVisibleSides() {
    var road = GeometryTest.straight(70);
    for (String style : List.of("CONCRETE_BOX", "ARCHED", "CIRCULAR")) {
      var mesh =
          ModuleMeshBuilder.build(
              Update020Test.module(road, "tunnel", Map.of("style", style)), road);
      for (var q : mesh.quads()) {
        V3 n = q.normal();
        assertTrue(n.finite());
        assertEquals(1, n.length(), 1e-8);
        double x = (q.a().x() + q.b().x() + q.c().x() + q.d().x()) / 4 - .5;
        if (q.color() == 0xffa3a5a4) {
          assertTrue(n.x() * x <= 1e-8, "inner walls face into bore");
          assertTrue(n.y() <= 1e-8, "inner ceiling faces down");
        } else if (q.color() == 0xff858987) {
          assertTrue(n.x() * x >= -1e-8, "outer walls face away from bore");
          assertTrue(n.y() >= -1e-8, "outer roof faces up");
        }
      }
    }
  }

  @Test
  void overpassDeckTopAndUndersideFaceOutward() {
    var road = GeometryTest.straight(70);
    var mesh = ModuleMeshBuilder.build(Update020Test.module(road, "overpass", Map.of()), road);
    for (var q : mesh.quads()) {
      if (q.color() != 0xff999b97) continue;
      if (Math.abs(q.normal().y()) > .9) {
        double y = (q.a().y() + q.b().y() + q.c().y() + q.d().y()) / 4;
        assertTrue(q.normal().y() * (y - (70 + RoadMeshBuilder.SURFACE_OFFSET - .28)) > 0);
      }
    }
  }

  @Test
  void zeroAreaFaceStillHasFiniteUpNormal() {
    V3 p = new V3(1, 64, 1);
    assertEquals(new V3(0, 1, 0), new RoadMeshBuilder.Quad(p, p, p, p, -1).normal());
  }
}
