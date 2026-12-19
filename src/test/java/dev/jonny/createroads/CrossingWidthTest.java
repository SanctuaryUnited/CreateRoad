package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.crossing.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.overlayng.OverlayNGRobust;

class CrossingWidthTest {
  private final GeometryFactory gf = new GeometryFactory();

  RoadSpline road(int lanes, double x) {
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        List.of(
            new RoadControlPoint(new V3(x, 64, -32), 0),
            new RoadControlPoint(new V3(x, 64, 32), 0)),
        new RoadSettings(lanes, 3.5, 1, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50),
        List.of());
  }

  RailPath edge(String id, V3... points) {
    return new RailPath(id, "minecraft:overworld", List.of(points));
  }

  Geometry panels(RoadSpline road, RailPath... rails) {
    var module = CrossingBuilder.plan(road, new CrossingBuilder.Index(List.of(rails)));
    assertNotNull(module);
    var mesh = ModuleMeshBuilder.build(module, road);
    var polygons = new ArrayList<Geometry>();
    for (var q : mesh.quads()) {
      var p = gf.createPolygon(new Coordinate[] {c(q.a()), c(q.b()), c(q.c()), c(q.a())});
      if (p.getArea() > 1e-9) polygons.add(p);
    }
    return OverlayNGRobust.union(polygons, gf);
  }

  private Coordinate c(V3 p) {
    return new Coordinate(p.x(), p.z());
  }

  @Test
  void connectedGraphEdgesCoverEveryLaneAndBothShoulders() {
    for (int lanes : new int[] {2, 4, 6, 8, 10}) {
      var road = road(lanes, .5);
      var area =
          panels(
              road,
              edge("left", new V3(-40, 64, 0), new V3(0, 64, 0)),
              edge("right", new V3(0, 64, 0), new V3(40, 64, 0)));
      double half = road.settings().width() / 2;
      for (double x = .5 - half + .01; x < .5 + half; x += .25)
        assertTrue(
            area.covers(gf.createPoint(new Coordinate(x, 0))),
            "Missing panel across " + lanes + "-lane road at x=" + x);
      assertFalse(area.covers(gf.createPoint(new Coordinate(.5 - half - .01, 0))));
      assertFalse(area.covers(gf.createPoint(new Coordinate(.5 + half + .01, 0))));
    }
  }

  @Test
  void reversedAngledGraphEdgesContinueToBothRoadBoundaries() {
    var road = road(8, .5);
    var area =
        panels(
            road,
            edge("c", new V3(40, 64, 12), new V3(3, 64, .9)),
            edge("b", new V3(-3, 64, -.9), new V3(3, 64, .9)),
            edge("a", new V3(-3, 64, -.9), new V3(-40, 64, -12)));
    double half = road.settings().width() / 2;
    for (double x = .5 - half + .1; x < .5 + half - .1; x += .25)
      assertTrue(
          area.covers(gf.createPoint(new Coordinate(x, x * .3))),
          "Missing angled continuation at x=" + x);
  }

  @Test
  void curvedSegmentsCoverBothEdgesWithoutFillingTheGrassMedian() {
    var rails = new ArrayList<RailPath>();
    for (int part = 0; part < 8; part++) {
      var points = new ArrayList<V3>();
      for (int i = 0; i <= 20; i++) {
        double x = -40 + part * 10 + i * .5;
        points.add(new V3(x, 64, .003 * x * x));
      }
      rails.add(new RailPath("curve" + part, "minecraft:overworld", points));
    }
    var left = road(4, -10.5);
    var right = road(4, 10.5);
    var a = panels(left, rails.toArray(RailPath[]::new));
    var b = panels(right, rails.toArray(RailPath[]::new));
    for (var r : List.of(left, right)) {
      var area = r == left ? a : b;
      double center = r.points().getFirst().position().x(), half = r.settings().width() / 2;
      for (double x = center - half + .1; x < center + half - .1; x += .25)
        assertTrue(area.covers(gf.createPoint(new Coordinate(x, .003 * x * x))));
    }
    assertFalse(
        a.union(b).covers(gf.createPoint(new Coordinate(0, 0))),
        "Crossing panels must not fill the unpaved median");
  }

  @Test
  void liveGraphIdentityConnectsEdgesWithoutJoiningCoincidentDisconnectedTracks() {
    var r = road(8, .5);
    var a =
        new RailPath(
            "a",
            "minecraft:overworld",
            List.of(new V3(-40, 64, 0), new V3(0, 64, 0)),
            "graph:1",
            "graph:2");
    var b =
        new RailPath(
            "b",
            "minecraft:overworld",
            List.of(new V3(0, 64, 0), new V3(40, 64, 0)),
            "graph:2",
            "graph:3");
    assertTrue(panels(r, a, b).covers(gf.createPoint(new Coordinate(-10, 0))));
    var disconnected = new RailPath(a.id(), a.dimension(), a.points(), "other:1", "other:2");
    assertFalse(panels(r, disconnected, b).covers(gf.createPoint(new Coordinate(-10, 0))));
  }

  @Test
  void nearbyDisconnectedAndOtherHeightTracksAreNotPulledIntoCrossing() {
    var r = road(8, .5);
    var area =
        panels(
            r,
            edge("seed", new V3(-40, 64, 0), new V3(40, 64, 0)),
            edge("isolated", new V3(-12, 64, 12), new V3(-5, 64, 12)),
            edge("above", new V3(0, 72, 0), new V3(0, 72, 20)));
    assertFalse(area.covers(gf.createPoint(new Coordinate(-8, 12))));
    assertFalse(area.covers(gf.createPoint(new Coordinate(0, 10))));
  }
}
