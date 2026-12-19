package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.overlayng.*;

class PhaseOneMarkingTest {
  @Test
  void convergingEndpointRoadsDoNotDrawTwoCenterlinesThroughTheirOverlap() {
    var end = StripeJoinTest.point(40.5, 64, .5, 270, 0);
    var a = StripeJoinTest.road(StripeJoinTest.point(-40.5, 64, .5, 270, 0), end);
    var b = StripeJoinTest.road(StripeJoinTest.point(-20.5, 64, -40.5, 315, 0), end);
    var roads = Map.of(a.id(), a, b.id(), b);
    var nodes = List.of(StripeJoinTest.join(a, b, 1));
    var patches = JunctionMeshBuilder.build(roads, nodes, List.of());
    var actual = StripeJoinTest.area(StripeJoinTest.mesh(roads, patches), StripeJoinTest.YELLOW);
    var expected =
        StripeJoinTest.area(
            roads.values().stream().flatMap(r -> BoundaryMeshBuilder.build(r).stream()).toList(),
            StripeJoinTest.YELLOW);
    var window = StripeJoinTest.GF.toGeometry(new Envelope(15, 35, -8, 5));
    double before = OverlayNGRobust.overlay(expected, window, OverlayNG.INTERSECTION).getArea();
    double after = OverlayNGRobust.overlay(actual, window, OverlayNG.INTERSECTION).getArea();
    assertTrue(before > .1, "Fixture must expose converging yellow stripes");
    assertTrue(after < before * .5, "Merge overlap must clear converging centerlines");
    assertEquals(a.points(), roads.get(a.id()).points());
  }

  @Test
  void legacyPairwiseThreeArmNodesClearPaintWithoutRewritingSavedSplines() {
    var mid = StripeJoinTest.point(.5, 64, .5, 0, 0);
    var a = StripeJoinTest.road(StripeJoinTest.point(.5, 64, -40.5, 0, 0), mid);
    var b = StripeJoinTest.road(mid, StripeJoinTest.point(.5, 64, 40.5, 0, 0));
    var c = StripeJoinTest.road(mid.heading(270), StripeJoinTest.point(40.5, 64, .5, 270, 0));
    var ab = StripeJoinTest.join(a, b, 0);
    var ac =
        new RoadJunction(
            UUID.randomUUID(),
            mid.position(),
            List.of(
                new RoadJunction.Attachment(a.id(), 0, 1),
                new RoadJunction.Attachment(c.id(), 0, 0)),
            "GRID_CONNECTION",
            Set.of(),
            "");
    var roads = Map.of(a.id(), a, b.id(), b, c.id(), c);
    var patches = JunctionMeshBuilder.build(roads, List.of(ab, ac), List.of());
    var paint = StripeJoinTest.area(StripeJoinTest.mesh(roads, patches), StripeJoinTest.YELLOW);
    assertFalse(
        paint.covers(StripeJoinTest.GF.createPoint(new Coordinate(.35, .5))),
        "A shared three-arm parent is a junction even in pairwise legacy topology");
  }
}
