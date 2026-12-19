package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.paint.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ArrowGeometryTest {
  static RoadSpline arrow(RoadArtwork.Symbol symbol, int direction, double rotation, double scale) {
    var r = PavementUpdateTest.road(2, 2, 0);
    r =
        new RoadSpline(
            r.id(),
            r.owner(),
            r.revision(),
            r.points(),
            r.settings().withProfile(0, 2, 64),
            r.junctions());
    return r.withPaint(
        r.paint()
            .withArtwork(
                RoadArtwork.EMPTY.withDecal(
                    new RoadArtwork.Decal(
                        UUID.randomUUID(),
                        symbol,
                        direction > 0 ? 0 : 1,
                        .5,
                        scale,
                        0,
                        rotation,
                        0,
                        .2,
                        false,
                        ""))));
  }

  @ParameterizedTest
  @ValueSource(ints = {1, -1})
  void turnHeadsPointToTheDriversChosenSideInBothDirections(int direction) {
    for (var symbol :
        new RoadArtwork.Symbol[] {RoadArtwork.Symbol.LEFT, RoadArtwork.Symbol.RIGHT}) {
      var r = arrow(symbol, direction, 0, 1);
      var p = new RoadPath(r);
      var d = r.paint().artwork().decals().getFirst();
      double leftArea = 0, rightArea = 0;
      for (var q : ArtworkMesh.build(r, List.of())) {
        var vertices = List.of(q.a(), q.b(), q.c(), q.d());
        var center = vertices.stream().reduce(new V3(0, 0, 0), V3::add).mul(.25);
        var s = p.closest(center);
        double driverRight =
            -(center.sub(s.position()).dot(s.right()) - p.laneOffset(d.lane(), s)) * direction;
        double area =
            Math.abs(
                        (q.b().x() - q.a().x()) * (q.c().z() - q.a().z())
                            - (q.b().z() - q.a().z()) * (q.c().x() - q.a().x()))
                    / 2
                + Math.abs(
                        (q.c().x() - q.a().x()) * (q.d().z() - q.a().z())
                            - (q.c().z() - q.a().z()) * (q.d().x() - q.a().x()))
                    / 2;
        // Inspect the broad head, away from the narrow central stem.
        if (driverRight < -.4) leftArea += area;
        if (driverRight > .4) rightArea += area;
      }
      assertTrue(
          symbol == RoadArtwork.Symbol.LEFT ? leftArea > rightArea : rightArea > leftArea,
          symbol + " must not be mirrored; left/right area " + leftArea + " / " + rightArea);
    }
  }

  @Test
  void outlinesAreConnectedAndHaveNoAccidentalHoles() {
    for (var symbol : RoadArtwork.Symbol.values())
      if (symbol.arrow()) {
        var g = PavementArrows.normalized(symbol);
        assertTrue(g.isValid(), symbol.name());
        assertEquals(1, g.getNumGeometries(), symbol.name() + " " + g);
        assertEquals(
            0, ((org.locationtech.jts.geom.Polygon) g).getNumInteriorRing(), symbol.name());
        assertTrue(g.getArea() > .05);
      }
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, 30, 90, 150})
  void rotatedScaledArrowsAreClippedWithoutSquashedFaces(double rotation) {
    var r = arrow(RoadArtwork.Symbol.STRAIGHT_RIGHT, 1, rotation, 2);
    var p = new RoadPath(r);
    var mesh = ArtworkMesh.build(r, List.of());
    assertFalse(mesh.isEmpty());
    for (var q : mesh) {
      assertTrue(q.normal().y() > 0);
      for (var v : List.of(q.a(), q.b(), q.c())) {
        assertTrue(v.finite());
        var sample = p.closest(v);
        double x = v.sub(sample.position()).dot(sample.right());
        assertTrue(x >= p.boundary(0, sample) - .001 && x <= p.boundary(1, sample) + .001);
      }
      assertTrue(q.a().distance(q.b()) > 1e-7 && q.b().distance(q.c()) > 1e-7);
    }
  }

  @Test
  void vectorMeshPreservesExactOutlineAreaAndExportsCloseUps() throws Exception {
    var svg =
        new StringBuilder(
            "<svg xmlns='http://www.w3.org/2000/svg' width='1120' height='800' viewBox='0 0 1120"
                + " 800'><rect width='1120' height='800' fill='#162430'/><text x='24' y='30'"
                + " fill='white' font-family='sans-serif' font-size='20'>Create: Roads — actual"
                + " arrow mesh, viewed in the direction of travel</text>");
    int index = 0;
    for (var symbol : RoadArtwork.Symbol.values())
      if (symbol.arrow()) {
        var base = arrow(symbol, 1, 0, 1);
        var r =
            new RoadSpline(
                base.id(),
                base.owner(),
                1,
                List.of(
                    new RoadControlPoint(new V3(0, 64, -50), 0),
                    new RoadControlPoint(new V3(0, 64, 50), 0)),
                base.settings(),
                List.of(),
                base.paint());
        var mesh = ArtworkMesh.build(r, List.of());
        double area = 0;
        int x = 20 + (index % 4) * 280, y = 50 + (index / 4) * 375;
        svg.append(
            "<rect x='"
                + x
                + "' y='"
                + y
                + "' width='260' height='350' rx='8' fill='#34373c'/><text x='"
                + (x + 130)
                + "' y='"
                + (y + 25)
                + "' text-anchor='middle' fill='white' font-family='sans-serif' font-size='16'>"
                + symbol.label()
                + "</text>");
        for (var q : mesh) {
          area +=
              Math.abs(
                      (q.b().x() - q.a().x()) * (q.c().z() - q.a().z())
                          - (q.b().z() - q.a().z()) * (q.c().x() - q.a().x()))
                  / 2;
          svg.append("<polygon fill='white' stroke='white' stroke-width='0.04' points='");
          for (var v : List.of(q.a(), q.b(), q.c()))
            svg.append((x + 130 - (v.x() + 1.75) * 52) + "," + (y + 195 - v.z() * 52) + " ");
          svg.append("'/>");
        }
        assertEquals(
            PavementArrows.normalized(symbol).getArea() * 3.5 * .72 * 5, area, 1e-7, symbol.name());
        index++;
      }
    svg.append("</svg>");
    var directory = java.nio.file.Path.of("build/arrow-qa");
    java.nio.file.Files.createDirectories(directory);
    java.nio.file.Files.writeString(directory.resolve("Arrow-Mesh-Closeups.svg"), svg);
  }

  @Test
  void arrowTrianglesFollowCurvesSlopesAndBanking() {
    for (var symbol : RoadArtwork.Symbol.values())
      if (symbol.arrow()) {
        var r = arrow(symbol, 1, 15, 1);
        r =
            new RoadSpline(
                r.id(),
                r.owner(),
                1,
                List.of(
                    new RoadControlPoint(new V3(-20, 64, -40), 0, 8),
                    new RoadControlPoint(new V3(20, 72, 40), 315, 8)),
                r.settings(),
                List.of(),
                r.paint());
        var path = new RoadPath(r);
        var mesh = ArtworkMesh.build(r, List.of());
        assertFalse(mesh.isEmpty());
        for (var q : mesh) {
          assertTrue(q.normal().y() > 0);
          for (var v : List.of(q.a(), q.b(), q.c())) {
            var sample = path.closest(v);
            double lateral = v.sub(sample.position()).dot(sample.right());
            assertEquals(RoadMeshBuilder.edge(sample, lateral, .027).y(), v.y(), .06);
            assertTrue(v.finite());
          }
        }
      }
  }
}
