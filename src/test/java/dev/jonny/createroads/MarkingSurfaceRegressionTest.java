package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.overlayng.*;

class MarkingSurfaceRegressionTest {
  @ParameterizedTest
  @ValueSource(ints = {15, 45, 90, 225, 270, 315})
  void defaultWhiteEdgesStayOutOfTheFilledJunctionInterior(int yaw) {
    var main = VisualJoinRegressionTest.road(new V3(.5, 64, -31.5), 0, new V3(.5, 64, 32.5), 0);
    var at = main.at(0, .5);
    var branch =
        VisualJoinRegressionTest.road(at, yaw, at.add(Snapping.direction(yaw).mul(32)), yaw);
    var roads = Map.of(main.id(), main, branch.id(), branch);
    var junctions = List.of(VisualJoinRegressionTest.node(at, main, .5, branch, 0));
    var patches = JunctionMeshBuilder.build(roads, junctions, List.of());
    var patch = patches.getFirst();
    var pavement =
        StripeJoinTest.area(
            patch.deck(),
            dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT));
    var white = StripeJoinTest.area(StripeJoinTest.mesh(roads, patches), 0xffeeeedd);
    var intrusion = OverlayNGRobust.overlay(white, pavement.buffer(-1.45), OverlayNG.INTERSECTION);
    assertEquals(
        0,
        intrusion.getArea(),
        1e-6,
        "Original edge strips must not survive inside the newly filled drivable surface");
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, 1000000, 29000000})
  void slopeOverlaysNeverFallBackToTheFirstVertexHeight(double offset) {
    var f = JunctionMeshTest.fixture(45, 12, offset);
    var p = JunctionMeshBuilder.build(f.roads(), List.of(f.junction()), List.of()).getFirst();
    double worst = 0;
    for (var q : p.quads()) {
      double lift = q.color() == 0xff55534f ? .006 : q.color() == 0xffeeeedd ? .015 : -1;
      if (lift < 0) continue;
      for (var point : List.of(q.a(), q.b(), q.c())) {
        double deck = JunctionMeshTest.topAt(p.deck(), point.x(), point.z());
        if (Double.isFinite(deck)) worst = Math.max(worst, Math.abs(point.y() - deck - lift));
      }
    }
    assertTrue(
        worst < .01, "Thin draped faces must stay on their deck, worst height error=" + worst);
  }

  @Test
  void sliverTriangleHeightIsInterpolatedRatherThanFlattened() throws Exception {
    var q =
        new RoadMeshBuilder.Quad(
            new V3(0, 64, 0),
            new V3(10, 66, 0),
            new V3(10, 68, 1e-7),
            new V3(10, 68, 1e-7),
            0xff55534f);
    var method =
        JunctionMeshBuilder.class.getDeclaredMethod(
            "quadHeight", RoadMeshBuilder.Quad.class, double.class, double.class);
    method.setAccessible(true);
    // A clipped vertex can land just outside a very thin triangle after robust overlay rounding.
    // It must continue its supporting plane, rather than falling back to the unrelated first
    // vertex.
    double height = (double) method.invoke(null, q, 10d, 1.00001e-7);
    assertEquals(68.00002, height, 1e-7);
  }

  @ParameterizedTest
  @EnumSource(
      value = RoadPaint.Pattern.class,
      names = {"SOLID", "DASHED", "DOUBLE_SOLID", "DOUBLE_DASHED", "SOLID_DASHED", "DASHED_SOLID"})
  void customizedEdgeStylesAlsoStopAtTheActualExterior(RoadPaint.Pattern pattern) {
    var style = new RoadPaint.Boundary(pattern, 0x1199ff, .18, 2, 2, .3, false, true);
    var paint = RoadPaint.defaults().withBoundaries(Map.of(-1, style, -2, style));
    var main =
        VisualJoinRegressionTest.road(new V3(.5, 64, -31.5), 0, new V3(.5, 64, 32.5), 0)
            .withPaint(paint);
    var at = main.at(0, .5);
    var branch =
        VisualJoinRegressionTest.road(at, 45, at.add(Snapping.direction(45).mul(32)), 45)
            .withPaint(paint);
    var roads = Map.of(main.id(), main, branch.id(), branch);
    var patches =
        JunctionMeshBuilder.build(
            roads, List.of(VisualJoinRegressionTest.node(at, main, .5, branch, 0)), List.of());
    var pavement =
        StripeJoinTest.area(
            patches.getFirst().deck(),
            dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT));
    var colored = StripeJoinTest.area(StripeJoinTest.mesh(roads, patches), 0xff1199ff);
    assertTrue(colored.getArea() > 1, "Custom paint must remain visible outside the join");
    assertEquals(
        0,
        OverlayNGRobust.overlay(colored, pavement.buffer(-1.55), OverlayNG.INTERSECTION).getArea(),
        1e-6,
        "Customized edge styles must not become internal stray strips");
    assertEquals(
        style, main.paint().boundary(-1, main.settings()), "Saved custom styles remain intact");
  }
}
