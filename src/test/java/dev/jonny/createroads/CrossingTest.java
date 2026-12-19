package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.operation.overlayng.OverlayNGRobust;

class CrossingTest {
  static RoadSpline vertical() {
    return ConnectionTest.road(new V3(.5, 64, -23.5), new V3(.5, 64, 24.5), 0);
  }

  static RoadSpline horizontal(double y) {
    return ConnectionTest.road(new V3(-23.5, y, .5), new V3(24.5, y, .5), 270);
  }

  static List<RoadCrossings.Crossing> find(RoadSpline a, RoadSpline b) {
    var index = new RoadConnections.Index();
    index.put(b);
    return index.crossings(a, a.id());
  }

  static RoadConnections.Plan plan(RoadSpline a, RoadSpline b) {
    return RoadConnections.plan(a, null, Map.of(b.id(), b), List.of(), List.of(), find(a, b));
  }

  @Test
  void crossingBetweenControlPointsCreatesTwoExactInteriorAttachments() {
    var a = vertical();
    var b = horizontal(64);
    var plan = plan(a, b);
    assertEquals(1, plan.junctions().size());
    var j = plan.junctions().getFirst();
    assertEquals("INTERSECTION", j.kind());
    assertTrue(j.position().distance(new V3(.5, 64, .5)) < 1e-6);
    for (var attachment : j.attachments()) {
      assertEquals(.5, attachment.t(), 1e-6);
      assertTrue(
          plan.roads()
                  .get(attachment.road())
                  .at(attachment.segment(), attachment.t())
                  .distance(attachment.position(j))
              < 1e-7);
    }
    assertEquals(a.points(), plan.roads().get(a.id()).points());
    assertEquals(b.points(), plan.roads().get(b.id()).points());
    assertEquals(b.revision() + 1, plan.roads().get(b.id()).revision());
  }

  @Test
  void curvedRoadCanCrossAnotherSplineTwice() {
    var curve =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(new V3(-20, 64, -8), 0),
                new RoadControlPoint(new V3(20, 64, -8), 180)));
    var line = ConnectionTest.road(new V3(-30, 64, 0), new V3(30, 64, 0), 270);
    var plan = plan(curve, line);
    assertEquals(2, plan.junctions().size());
    assertTrue(
        plan.junctions().get(0).position().distance(plan.junctions().get(1).position()) > 10);
    assertEquals(line.revision() + 1, plan.roads().get(line.id()).revision());
    for (var j : plan.junctions()) assertEquals(0, j.position().z(), 1e-6);
  }

  @Test
  void overpassesNearbyRibbonsAndParallelOverlapsStayIndependent() {
    var a = vertical();
    assertTrue(find(a, horizontal(68)).isEmpty());
    assertTrue(
        find(a, ConnectionTest.road(new V3(1.5, 64, -23.5), new V3(1.5, 64, 24.5), 0)).isEmpty());
    assertTrue(find(a, vertical()).isEmpty());
    assertTrue(
        find(a, ConnectionTest.road(new V3(4.5, 64, .5), new V3(24.5, 64, .5), 270)).isEmpty());
  }

  @Test
  void tangentialTouchDoesNotCreateManyAmbiguousNodes() {
    var curve =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(new V3(-20, 64, -8), 0),
                new RoadControlPoint(new V3(20, 64, -8), 180)));
    var tangent = ConnectionTest.road(new V3(-30, 64, 2), new V3(30, 64, 2), 270);
    assertTrue(find(curve, tangent).isEmpty());
  }

  @Test
  void smallHeightDifferenceBlendsWithoutChangingSplineElevation() {
    var a = vertical();
    var b = horizontal(64.5);
    var plan = plan(a, b);
    var j = plan.junctions().getFirst();
    assertEquals(64.25, j.position().y(), 1e-7);
    assertEquals(.25, Math.abs(j.attachments().getFirst().offset().y()), 1e-7);
    assertEquals(a.points(), plan.roads().get(a.id()).points());
    assertEquals(1, JunctionMeshBuilder.build(plan.roads(), plan.junctions(), List.of()).size());
  }

  @Test
  void crossingAtSharedSampleAndSegmentEndpointsIsDeduplicated() {
    var a =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(new V3(.5, 64, -23.5), 0),
                new RoadControlPoint(new V3(.5, 64, .5), 0),
                new RoadControlPoint(new V3(.5, 64, 24.5), 0)));
    assertEquals(1, find(a, horizontal(64)).size());
  }

  @Test
  void existingAndNewGridConnectionsAreNotDuplicatedByCrossings() {
    var p = vertical();
    var child = ConnectionTest.road(new V3(.5, 64, .5), new V3(24.5, 64, .5), 270);
    var request =
        new RoadConnections.Target(p, p.nearest(child.points().getFirst().position())).request(0);
    var plan =
        RoadConnections.plan(
            child, null, Map.of(p.id(), p), List.of(), List.of(request), find(child, p));
    assertEquals(1, plan.junctions().size());
    var applied = plan.roads().get(child.id());
    var repeated =
        RoadConnections.plan(
            applied,
            applied,
            plan.roads(),
            plan.junctions(),
            List.of(),
            find(applied, plan.roads().get(p.id())));
    assertTrue(repeated.junctions().isEmpty());
  }

  @Test
  void fourWayMeshHasOneSurfaceOpenedMarkingsAndCornerCollision() {
    var a = vertical();
    var b = horizontal(64);
    var plan = plan(a, b);
    var patches = JunctionMeshBuilder.build(plan.roads(), plan.junctions(), List.of());
    assertEquals(1, patches.size());
    var patch = patches.getFirst();
    assertTrue(patch.contains(4.5, 4.5));
    assertTrue(patch.contains(-3.5, -3.5));
    List<Geometry> polygons = new ArrayList<>();
    for (var r : plan.roads().values())
      for (var section : RoadMeshBuilder.build(r, .5, patches))
        for (var q : section.quads())
          if (q.color()
              == dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                  dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT))
            polygons.add(JunctionMeshTest.polygon(q));
    for (var q : patch.quads())
      if (q.color()
          == dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
              dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT))
        polygons.add(JunctionMeshTest.polygon(q));
    assertEquals(
        OverlayNGRobust.union(polygons).getArea(),
        polygons.stream().mapToDouble(Geometry::getArea).sum(),
        1e-5);
    assertFalse(JunctionMeshTest.covered(patch.quads(), 0xffffc744, .5, .5));
    assertFalse(JunctionMeshTest.covered(patch.quads(), 0xffeeeedd, 3.88, .5));
    assertFalse(
        dev.jonny.createroads.collision.RoadCollisionRaster.buildQuads(patch.quads()).isEmpty());
  }

  @Test
  void graphRoundTripsWithNoExtraNodesOnReload() {
    var a = vertical();
    var b = horizontal(64);
    var plan = plan(a, b);
    var network = new RoadNetwork();
    plan.roads().values().forEach(network::put);
    plan.junctions().forEach(network::put);
    var restored = RoadNetwork.load(network.save(new CompoundTag(), null), null);
    assertEquals(plan.junctions(), new ArrayList<>(restored.junctions()));
    assertEquals(1, restored.geometry.patches().size());
    assertEquals(1, restored.connections.crossings(restored.road(a.id()), a.id()).size());
  }

  @Test
  void existingInteriorIntersectionIsNotCreatedTwice() {
    var a = vertical();
    var b = horizontal(64);
    var first = plan(a, b);
    var applied = first.roads().get(a.id());
    var second =
        RoadConnections.plan(
            applied,
            applied,
            first.roads(),
            first.junctions(),
            List.of(),
            find(applied, first.roads().get(b.id())));
    assertTrue(second.junctions().isEmpty());
    assertEquals(applied, second.roads().get(a.id()));
    assertFalse(second.roads().containsKey(b.id()));
  }

  @Test
  void largeNegativeCoordinatesRefineAgainstActualCurves() {
    double o = -29000000;
    var a = ConnectionTest.road(new V3(o + .5, 64, o - 23.5), new V3(o + .5, 64, o + 24.5), 0);
    var b = ConnectionTest.road(new V3(o - 23.5, 64, o + .5), new V3(o + 24.5, 64, o + .5), 270);
    var crossing = find(a, b).getFirst();
    assertTrue(crossing.position().distance(new V3(o + .5, 64, o + .5)) < 1e-5);
  }

  @Test
  void searchCacheUpdatesOnMovementAndRemovalAndExcludesSelf() {
    var a = vertical();
    var b = horizontal(64);
    var index = new RoadConnections.Index();
    index.put(a);
    index.put(b);
    assertEquals(1, index.crossings(a, a.id()).size());
    var elevated =
        new RoadSpline(
            b.id(),
            b.owner(),
            2,
            b.points().stream()
                .map(p -> new RoadControlPoint(p.position().add(0, 5, 0), p.yaw()))
                .toList(),
            b.settings(),
            List.of());
    index.put(elevated);
    assertTrue(index.crossings(a, a.id()).isEmpty());
    index.put(b);
    index.remove(b.id());
    assertTrue(index.crossings(a, a.id()).isEmpty());
  }

  @Test
  void excessiveCrossingsRejectWithoutMutatingInputs() {
    var a = vertical();
    var index = new RoadConnections.Index();
    for (int i = 0; i < 65; i++) index.put(horizontal(64));
    assertThrows(IllegalArgumentException.class, () -> index.crossings(a, a.id()));
    assertTrue(a.junctions().isEmpty());
  }
}
