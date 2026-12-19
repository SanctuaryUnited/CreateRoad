package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.overlayng.*;

class ChildJoinMeshTest {
  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void customChildEdgeDoesNotRunAcrossConnectedParentLanes(boolean childFirst) {
    var main =
        PhaseOneAnchorTest.road(
            PhaseOneAnchorTest.point(.5, -64.5, UUID.randomUUID(), 0),
            PhaseOneAnchorTest.point(.5, .5, UUID.randomUUID(), 0));
    var port = AnchorConnections.child(main, 1, 0, 1, RoadSettings.defaults());
    port = new AnchorConnections.Port(port.point().heading(90), port.attachment(), port.label());
    var parent =
        AnchorConnections.parent(PhaseOneAnchorTest.point(-32.5, 40.5, UUID.randomUUID(), 135));
    var a = childFirst ? port : parent;
    var b = childFirst ? parent : port;
    var edge = new RoadPaint.Boundary(RoadPaint.Pattern.SOLID, 0x1199ff, .2, 3, 3, .3, false, true);
    var branch =
        new RoadSpline(
            UUID.randomUUID(),
            main.owner(),
            0,
            AnchorConnections.points(a, b),
            RoadSettings.defaults(),
            List.of(),
            RoadPaint.defaults().withBoundaries(Map.of(-1, edge, -2, edge)));
    var plan =
        RoadConnections.plan(
            branch,
            null,
            Map.of(main.id(), main),
            List.of(),
            AnchorConnections.requests(a, b, List.of(main)));
    var patches = JunctionMeshBuilder.build(plan.roads(), plan.junctions(), List.of());
    var paint = StripeJoinTest.area(StripeJoinTest.mesh(plan.roads(), patches), 0xff1199ff);
    var lanes =
        StripeJoinTest.area(
                RoadMeshBuilder.quads(main, .5),
                dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                    dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT))
            .buffer(-.35);
    double intrusion = OverlayNGRobust.overlay(paint, lanes, OverlayNG.INTERSECTION).getArea();
    assertEquals(
        0,
        intrusion,
        1e-6,
        "A branch's edge stripe must terminate at the connected parent's drivable lanes");
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void childLaneConnectionsReplaceOriginalShouldersAndPaint(boolean childFirst) {
    for (int lane = 0; lane < 2; lane++) {
      var settings = RoadSettings.defaults();
      var main =
          PhaseOneAnchorTest.road(
              PhaseOneAnchorTest.point(.5, -64.5, UUID.randomUUID(), 0),
              PhaseOneAnchorTest.point(.5, .5, UUID.randomUUID(), 0));
      var child = AnchorConnections.child(main, lane, 0, 1, settings);
      var parent =
          AnchorConnections.parent(
              PhaseOneAnchorTest.point(
                  lane == 0 ? 32.5 : -32.5, 40.5, UUID.randomUUID(), lane == 0 ? 315 : 45));
      var a = childFirst ? child : parent;
      var b = childFirst ? parent : child;
      var branch =
          new RoadSpline(
              UUID.randomUUID(),
              main.owner(),
              0,
              AnchorConnections.points(a, b),
              settings,
              List.of());
      var plan =
          RoadConnections.plan(
              branch,
              null,
              Map.of(main.id(), main),
              List.of(),
              AnchorConnections.requests(a, b, List.of(main)));
      var patches = JunctionMeshBuilder.build(plan.roads(), plan.junctions(), List.of());
      assertFalse(patches.isEmpty(), "A valid child connection must produce its shared mesh");
      var deck =
          StripeJoinTest.area(
              patches.stream().flatMap(p -> p.deck().stream()).toList(),
              dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                  dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT));
      double duplicated = 0;
      for (var road : plan.roads().values()) {
        var faces =
            RoadMeshBuilder.surface(road, .5, patches).stream()
                .flatMap(s -> s.quads().stream())
                .toList();
        for (var q : faces) {
          // Exclude vertical fascia: the regression concerns duplicate horizontal surface faces.
          if (Math.abs(q.normal().y()) < .5) continue;
          var shape = StripeJoinTest.area(List.of(q), q.color());
          duplicated += OverlayNGRobust.overlay(shape, deck, OverlayNG.INTERSECTION).getArea();
        }
      }
      assertEquals(
          0, duplicated, 1e-6, "Original road faces must not survive under the shared deck");
      assertEquals(main.points(), plan.roads().get(main.id()).points());
    }
  }
}
