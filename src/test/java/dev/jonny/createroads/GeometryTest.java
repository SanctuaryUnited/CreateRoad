package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.collision.RoadCollisionRaster;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class GeometryTest {
  static RoadSpline road(List<RoadControlPoint> points) {
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        points,
        new RoadSettings(2, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50),
        List.of());
  }

  static RoadSpline straight(double y) {
    return road(
        List.of(
            new RoadControlPoint(new V3(0.5, y, 0.5), 0),
            new RoadControlPoint(new V3(0.5, y, 32.5), 0)));
  }

  @Test
  void worldGridIsConsistentAcrossNegativeCoordinates() {
    for (double grid : new double[] {0.5, 1, 2, 4, 8})
      for (int i = -200; i < 200; i++) {
        double x = i * 0.173;
        double snapped = Snapping.horizontal(x, grid);
        assertEquals(Math.rint((snapped - 0.5) / grid), (snapped - 0.5) / grid, 1e-9);
        assertEquals(snapped, Snapping.horizontal(snapped, grid), 1e-9);
        assertTrue(Math.abs(x - snapped) <= grid / 2 + 1e-8);
      }
    assertEquals(-0.5, Snapping.horizontal(-0.9, 1));
    assertEquals(0.5, Snapping.horizontal(0, 1));
    assertEquals(1.234, Snapping.horizontal(1.234, 0));
    assertEquals(64, Snapping.vertical(64.4, 1));
  }

  @Test
  void yawWrapsAndNeverMovesTheAnchor() {
    assertEquals(0, Snapping.yaw(359, 45));
    assertEquals(315, Snapping.yaw(-46, 45));
    assertEquals(90, Snapping.yaw(87, 90));
    assertEquals(30, Snapping.yaw(28, 15));
    for (int step : new int[] {15, 45, 90})
      for (int yaw = -720; yaw < 720; yaw++) assertEquals(0, Snapping.yaw(yaw, step) % step, 1e-9);
    V3 anchor = Snapping.position(new V3(11.8, 64.6, -9.6), 1, 1);
    var r =
        road(
            List.of(
                new RoadControlPoint(anchor, 0), new RoadControlPoint(new V3(20.5, 68, -2.5), 45)));
    assertEquals(anchor, r.at(0, 0));
    assertEquals(new V3(20.5, 68, -2.5), r.at(0, 1));
  }

  @Test
  void curvedHeadingsRemainSmoothBetweenSnappedPoints() {
    var r =
        road(
            List.of(
                new RoadControlPoint(new V3(0.5, 64, 0.5), 0),
                new RoadControlPoint(new V3(16.5, 68, 16.5), 270),
                new RoadControlPoint(new V3(32.5, 72, 16.5), 270)));
    assertEquals(0.5, r.handle(0, false).x(), 1e-7);
    assertEquals(16.5, r.handle(0, true).z(), 1e-7);
    V3 t0 = r.tangent(0, 1), t1 = r.tangent(1, 0);
    assertTrue(t0.dot(t1) > 0.99999, "shared headings and slope produce continuous direction");
    assertNotEquals(
        r.points().getFirst().position().lerp(r.points().get(1).position(), 0.25), r.at(0, 0.25));
    for (var sample : r.samples(0.5)) assertTrue(sample.position().finite());
  }

  @Test
  void nearestBranchAttachmentDoesNotMutateParent() {
    var r =
        road(
            List.of(
                new RoadControlPoint(new V3(0.5, 70, 0.5), 0),
                new RoadControlPoint(new V3(20.5, 74, 20.5), 270)));
    var before = r.samples(1);
    var hit = r.nearest(r.at(0, 0.371).add(0, 0.01, 0));
    assertEquals(0.371, hit.t(), 0.003);
    assertEquals(before, r.samples(1));
    var branch =
        road(
            List.of(
                new RoadControlPoint(hit.position(), 90),
                new RoadControlPoint(new V3(-10.5, 74, 12.5), 90)));
    assertEquals(r.at(hit.segment(), hit.t()), branch.at(0, 0));
  }

  @Test
  void meshesSpanChunkBoundariesOnceWithExactWidth() {
    var r = straight(80);
    var mesh = RoadMeshBuilder.build(r, 0.5);
    assertTrue(mesh.size() >= 3);
    Set<RoadMeshBuilder.Quad> seen = new HashSet<>();
    int count = 0;
    for (var section : mesh)
      for (var quad : section.quads()) {
        assertTrue(seen.add(quad));
        count++;
        for (V3 p : List.of(quad.a(), quad.b(), quad.c(), quad.d())) assertTrue(p.finite());
      }
    assertTrue(count > 100);
    var samples = r.samples(1);
    for (var sample : samples)
      assertEquals(
          r.settings().width(),
          RoadMeshBuilder.edge(sample, -3.5, 0).distance(RoadMeshBuilder.edge(sample, 3.5, 0)),
          1e-8);
  }

  @Test
  void collisionSupportsElevatedFlatRoadAndDoesNotFillSpaceBelow() {
    var boxes = RoadCollisionRaster.build(straight(90));
    assertFalse(boxes.isEmpty());
    for (var b : boxes) {
      assertEquals(90 + RoadMeshBuilder.SURFACE_OFFSET, b.y1(), 1e-7);
      assertTrue(b.y0() > 89.8);
    }
    assertTrue(
        boxes.stream()
            .anyMatch(b -> b.x0() <= 0.5 && b.x1() >= 0.5 && b.z0() <= 10 && b.z1() >= 10));
    assertTrue(boxes.stream().noneMatch(b -> b.x0() > 4));
  }

  @Test
  void slopeCollisionTracksRenderedSurfaceWithinQuarterBlock() {
    var r =
        road(
            List.of(
                new RoadControlPoint(new V3(0.5, 64, 0.5), 0),
                new RoadControlPoint(new V3(0.5, 72, 32.5), 0)));
    var boxes = RoadCollisionRaster.build(r);
    assertFalse(boxes.isEmpty());
    for (var b : boxes) {
      double expected = 64 + ((b.z0() + b.z1()) / 2 - 0.5) / 4 + RoadMeshBuilder.SURFACE_OFFSET;
      assertEquals(expected, b.y1(), 0.025);
    }
  }

  @Test
  void laneMetadataHasDistinctCentersAndOppositeDirections() {
    var r = straight(64);
    var a = r.laneCenterline(0, 1);
    var b = r.laneCenterline(1, 1);
    assertEquals(a.size(), b.size());
    assertEquals(3, a.get(10).distance(b.get(10)), 1e-7);
    assertEquals(1, r.laneDirection(0));
    assertEquals(-1, r.laneDirection(1));
  }

  @Test
  void malformedSettingsAreRejected() {
    var s = new RoadSettings(2, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50);
    assertTrue(s.valid());
    assertFalse(
        new RoadSettings(999, Double.NaN, 0, s.surface(), true, true, 1, 45, 1, 0, 50).valid());
  }
}
