package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.collision.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class CosmeticUpdateTest {
  RoadSpline road(boolean horizontal, double y, int lanes) {
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        List.of(
            new RoadControlPoint(
                new V3(horizontal ? -32 : .5, y, horizontal ? .5 : -32), horizontal ? 270 : 0),
            new RoadControlPoint(
                new V3(horizontal ? 32 : .5, y, horizontal ? .5 : 32), horizontal ? 270 : 0)),
        new RoadSettings(lanes, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50),
        List.of());
  }

  record Fixture(RoadNetwork n, RoadSpline a, RoadSpline b) {}

  Fixture junction() {
    var a = road(false, 64, 2);
    var b = road(true, 64, 2);
    var network = new RoadNetwork();
    network.put(a);
    var plan =
        RoadConnections.plan(
            b, null, Map.of(a.id(), a), List.of(), List.of(), CrossingTest.find(b, a));
    plan.roads().values().forEach(network::put);
    plan.junctions().forEach(network::put);
    network.refreshGeometry();
    return new Fixture(network, network.road(a.id()), network.road(b.id()));
  }

  RoadModule module(RoadSpline r, String type, Map<String, String> params) {
    return new RoadModule(RoadModule.identity(r.id(), type), type, List.of(r.id()), params);
  }

  @Test
  void twoLaneRoadsHaveStableChildSplines() {
    var r = road(false, 64, 2);
    assertEquals(2, r.group().children().size());
    assertEquals(
        r.group().children().getFirst().id(),
        r.withPaint(RoadPaint.defaults()).group().children().getFirst().id());
  }

  @Test
  void paintAndLaneAttachmentsSurviveCodec() {
    var r = road(false, 64, 2);
    var s =
        new RoadPaint.Stencil(UUID.randomUUID(), RoadPaint.Kind.TEXT, 0, 0, .4, 1, false, 0, "止まれ");
    r = r.withPaint(new RoadPaint(4, 15, 0, .5, RoadPaint.Stripe.DOUBLE, true, false, List.of(s)));
    assertEquals(r, RoadCodec.road(RoadCodec.road(r)));
    var a = new RoadJunction.Attachment(r.id(), 0, .4, new V3(3, 0, 0), 0);
    var j = new RoadJunction(UUID.randomUUID(), new V3(0, 64, 0), List.of(a), "RAMP", Set.of(), "");
    assertEquals(j, RoadCodec.junction(RoadCodec.junction(j)));
  }

  @Test
  void tintAndStripeSettingsChangeActualMesh() {
    var r = road(false, 64, 4);
    var p = new RoadPaint(14, -1, 11, .75, RoadPaint.Stripe.DOUBLE, true, true, List.of());
    assertNotEquals(RoadMeshBuilder.quads(r, 1), RoadMeshBuilder.quads(r.withPaint(p), 1));
    assertTrue(
        RoadMeshBuilder.markings(r.withPaint(p), 1).stream()
            .allMatch(q -> q.color() == RoadPaint.color(11)));
  }

  @Test
  void stackedAlignedRoadsKeepIndependentDecks() {
    var a = road(false, 64, 2);
    var b = road(false, 72, 2);
    assertTrue(CrossingTest.find(a, b).isEmpty());
    var c = RoadCollisionRaster.build(a);
    var d = RoadCollisionRaster.build(b);
    assertTrue(c.stream().allMatch(v -> v.y1() < 66));
    assertTrue(d.stream().allMatch(v -> v.y0() > 70));
    assertEquals(7.5, RoadClearance.minimum(a, List.of(b)), .01);
  }

  @Test
  void junctionBarrierCollisionLeavesCenterOpen() {
    var f = junction();
    for (var r : List.of(f.a, f.b)) f.n.put(module(r, "overpass", Map.of()));
    f.n.refreshGeometry();
    var patch = f.n.geometry.patches().getFirst();
    var center = patch.origin();
    assertFalse(f.n.moduleGeometry.entries().isEmpty());
    for (var entry : f.n.moduleGeometry.entries())
      assertTrue(
          entry.mesh().collision().stream()
              .noneMatch(
                  b ->
                      b.x0() < center.x()
                          && b.x1() > center.x()
                          && b.z0() < center.z()
                          && b.z1() > center.z()
                          && b.y1() > center.y() + .2
                          && b.y0() < center.y() + 1));
  }

  @Test
  void enclosedTunnelHasRoofAndClearBore() {
    var f = junction();
    for (var r : List.of(f.a, f.b)) f.n.put(module(r, "tunnel", Map.of("roof", "ENCLOSED")));
    f.n.refreshGeometry();
    var center = f.n.geometry.patches().getFirst().origin();
    boolean roof = false;
    for (var entry : f.n.moduleGeometry.entries())
      for (var b : entry.mesh().collision()) {
        boolean inside =
            b.x0() <= center.x()
                && b.x1() >= center.x()
                && b.z0() <= center.z()
                && b.z1() >= center.z();
        if (inside && b.y0() > center.y() + 4) roof = true;
        assertFalse(
            inside && b.y0() < center.y() + 3 && b.y1() > center.y() + .3,
            "Tunnel wall blocks junction center");
      }
    assertTrue(roof);
  }

  @Test
  void childLaneBranchRetainsGridAndGraph() {
    var a = road(false, 64, 6);
    var lane = RoadConnections.lanePoint(a, 0, 0, .5);
    var grid = Snapping.position(lane, 1, 1);
    var b =
        new RoadSpline(
            UUID.randomUUID(),
            a.owner(),
            1,
            List.of(new RoadControlPoint(grid, 270), new RoadControlPoint(grid.add(30, 0, 0), 270)),
            new RoadSettings(2, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50),
            List.of());
    var plan =
        RoadConnections.plan(
            b,
            null,
            Map.of(a.id(), a),
            List.of(),
            List.of(new RoadConnections.Request(0, a.id(), 1, 0, .5, 0)));
    assertEquals(grid, plan.roads().get(b.id()).points().getFirst().position());
    assertEquals(0, plan.junctions().getFirst().attachments().getFirst().lane());
    assertEquals(a.points(), plan.roads().get(a.id()).points());
  }

  @Test
  void rampModesChangeSeedAndPreserveEntryTravelDirection() {
    var a = road(false, 64, 4);
    var hit = a.nearest(new V3(.5, 64, 0));
    var s = new RoadSettings(1, 3, .5, RoadSettings.Surface.ASPHALT, false, true, 1, 15, 1, 0, 50);
    var exit = RampBuilder.seed(a, hit, new RampBuilder.Spec(0, 16, 30, false, false), s);
    var entry = RampBuilder.seed(a, hit, new RampBuilder.Spec(0, 16, 30, true, false), s);
    var added = RampBuilder.seed(a, hit, new RampBuilder.Spec(0, 16, 30, false, true), s);
    assertEquals(2, exit.size());
    assertEquals(3, added.size());
    assertNotEquals(exit.get(1).position(), entry.get(1).position());
    var ramp =
        new RoadSpline(
            UUID.randomUUID(), a.owner(), 1, entry, s, List.of(), RoadPaint.defaults(), -1);
    assertEquals(-1, ramp.laneDirection(0));
    assertEquals(-1, RoadCodec.road(RoadCodec.road(ramp)).laneDirection(0));
  }

  @Test
  void invalidPaintAndModuleSettingsAreRejected() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new RoadPaint(16, -1, -1, .5, RoadPaint.Stripe.DEFAULT, true, true, List.of()));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new RoadPaint.Stencil(
                UUID.randomUUID(), RoadPaint.Kind.TEXT, 0, 0, .5, 1, false, 0, "\n"));
    var r = road(false, 64, 2);
    assertThrows(
        IllegalArgumentException.class,
        () -> module(r, "guardrail", Map.of("side", "CENTER")).validate());
  }

  @Test
  void openTunnelJunctionRemovesItsSharedRoof() {
    var f = junction();
    for (var r : List.of(f.a, f.b)) f.n.put(module(r, "tunnel", Map.of("roof", "OPEN")));
    f.n.refreshGeometry();
    var c = f.n.geometry.patches().getFirst().origin();
    for (var e : f.n.moduleGeometry.entries())
      assertTrue(
          e.mesh().collision().stream()
              .noneMatch(
                  b ->
                      b.x0() <= c.x()
                          && b.x1() >= c.x()
                          && b.z0() <= c.z()
                          && b.z1() >= c.z()
                          && b.y0() > c.y() + 4));
  }

  @Test
  void rampDepartureHandlePointsTowardChosenOutsideEdge() {
    var a = road(false, 64, 4);
    var hit = a.nearest(a.at(0, .5));
    var settings =
        new RoadSettings(1, 3, .5, RoadSettings.Surface.ASPHALT, false, true, 1, 15, 1, 0, 50);
    var seed = RampBuilder.seed(a, hit, new RampBuilder.Spec(0, 16, 30, false, false), settings);
    assertTrue(
        Snapping.direction(seed.getLast().yaw()).x() < -.4,
        "Right-side exit on southbound road turns west in Minecraft coordinates");
    assertEquals(0, seed.getLast().yaw() % 15, .001);
  }

  @Test
  void coloredJunctionApproachesKeepTheirPaintLayer() {
    var f = junction();
    var p = new RoadPaint(-1, -1, 11, .65, RoadPaint.Stripe.DEFAULT, true, true, List.of());
    var a = f.a.withPaint(p);
    var paths = Map.of(a.id(), a, f.b.id(), f.b);
    var geometry = new org.locationtech.jts.geom.GeometryFactory();
    var mask = geometry.createPoint(new org.locationtech.jts.geom.Coordinate(0, 0)).buffer(40);
    var core = geometry.createPoint(new org.locationtech.jts.geom.Coordinate(0, 0)).buffer(5);
    var paint =
        JunctionPaintBuilder.build(paths, f.n.junctions(), new V3(.5, 64, .5), mask, mask, core);
    assertTrue(paint.layers().containsKey(RoadPaint.color(11)));
    assertFalse(paint.layers().get(RoadPaint.color(11)).isEmpty());
  }

  @Test
  void physicalGuardrailSideUsesDriverCoordinates() {
    var r = road(false, 64, 2);
    var left = ModuleMeshBuilder.build(module(r, "guardrail", Map.of("side", "LEFT")), r);
    var right = ModuleMeshBuilder.build(module(r, "guardrail", Map.of("side", "RIGHT")), r);
    assertTrue(left.collision().stream().allMatch(b -> b.x0() > .5));
    assertTrue(right.collision().stream().allMatch(b -> b.x1() < .5));
  }

  @Test
  void rebuildingAfterDisconnectRestoresStraightRoadBarriers() {
    var f = junction();
    var m = module(f.a, "guardrail", Map.of());
    f.n.put(m);
    f.n.refreshGeometry();
    var old = f.n.moduleGeometry.entries().iterator().next().mesh();
    for (var j : List.copyOf(f.n.junctions())) f.n.removeJunction(j.id());
    f.n.removeRoad(f.b.id());
    f.n.put(
        new RoadSpline(
            f.a.id(), f.a.owner(), f.a.revision() + 1, f.a.points(), f.a.settings(), List.of()));
    f.n.refreshGeometry();
    var next = f.n.moduleGeometry.entries().iterator().next().mesh();
    assertNotEquals(old, next);
    assertTrue(
        next.collision().stream()
            .anyMatch(b -> b.x0() > 3 && b.z0() < 1 && b.z1() > 0 && b.y1() > 65),
        next.collision().stream().filter(b -> b.z0() < 1 && b.z1() > 0).toList().toString());
  }
}
