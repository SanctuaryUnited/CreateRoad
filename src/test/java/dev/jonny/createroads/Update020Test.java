package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.collision.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;

class Update020Test {
  @Test
  void oneWayExitGetsCrosswalkButNoIncomingStopBar() {
    var template = CrossingTest.vertical();
    var s = template.settings();
    var a =
        new RoadSpline(
            template.id(),
            template.owner(),
            1,
            template.points(),
            new RoadSettings(1, 3, .5, s.surface(), true, true, 1, 45, 1, 0, 50),
            List.of());
    var plan = CrossingTest.plan(a, CrossingTest.horizontal(64));
    var gf = new GeometryFactory();
    var mask = gf.createPoint(new Coordinate(0, 0)).buffer(16);
    var core =
        gf.createPolygon(
            new Coordinate[] {
              new Coordinate(-4, -4),
              new Coordinate(-4, 4),
              new Coordinate(4, 4),
              new Coordinate(4, -4),
              new Coordinate(-4, -4)
            });
    var paint =
        JunctionPaintBuilder.build(
            plan.roads(),
            plan.junctions(),
            plan.junctions().getFirst().position(),
            mask,
            mask,
            core);
    var exit =
        paint.approaches().stream()
            .filter(p -> p.road().equals(a.id()) && p.incoming().isEmpty())
            .findFirst()
            .orElseThrow();
    assertTrue(paint.white().covers(gf.createPoint(new Coordinate(0, exit.crosswalkNear() + 1))));
    assertFalse(paint.white().covers(gf.createPoint(new Coordinate(0, exit.stop() + .15))));
  }

  static RoadSpline wide(int lanes) {
    var r = GeometryTest.straight(70);
    var s = r.settings();
    return new RoadSpline(
        r.id(),
        r.owner(),
        r.revision(),
        r.points(),
        new RoadSettings(lanes, 3, .5, s.surface(), true, true, 1, 45, 1, 0, 50),
        List.of());
  }

  static RoadModule module(RoadSpline road, String type, Map<String, String> params) {
    return new RoadModule(RoadModule.identity(road.id(), type), type, List.of(road.id()), params);
  }

  static boolean covers(List<RoadCollisionRaster.Box> boxes, V3 p) {
    return boxes.stream()
        .anyMatch(
            b ->
                p.x() >= b.x0() - 1e-7
                    && p.x() <= b.x1() + 1e-7
                    && p.y() >= b.y0() - 1e-7
                    && p.y() <= b.y1() + 1e-7
                    && p.z() >= b.z0() - 1e-7
                    && p.z() <= b.z1() + 1e-7);
  }

  @Test
  void sixLaneGroupHasStableDistinctChildrenAndTravelDirections() {
    var r = wide(6);
    var group = r.group();
    assertEquals(r.id(), group.id());
    assertEquals(6, group.children().size());
    assertEquals(
        6, group.children().stream().map(RoadSplineGroup.LaneSpline::id).distinct().count());
    for (int i = 0; i < 6; i++) {
      var child = group.children().get(i);
      assertEquals(i < 3 ? 1 : -1, child.direction());
      assertEquals((i + .5 - 3) * 3, child.at(0, .5).x() - r.at(0, .5).x(), 1e-7);
      assertEquals(r.id(), child.parentId());
    }
    var restored = RoadCodec.road(RoadCodec.road(r));
    assertEquals(
        group.children().stream().map(RoadSplineGroup.LaneSpline::id).toList(),
        restored.group().children().stream().map(RoadSplineGroup.LaneSpline::id).toList());
  }

  @Test
  void parentMovementAndWidthEditsUpdateAllChildrenWithoutChangingIds() {
    var r = wide(4);
    var s = r.settings();
    var moved =
        new RoadSpline(
            r.id(),
            r.owner(),
            2,
            r.points().stream()
                .map(p -> new RoadControlPoint(p.position().add(7, 3, 9), p.yaw()))
                .toList(),
            new RoadSettings(4, 4, .5, s.surface(), true, true, 1, 45, 1, 0, 50),
            List.of());
    for (int i = 0; i < 4; i++) {
      var a = r.group().children().get(i);
      var b = moved.group().children().get(i);
      assertEquals(a.id(), b.id());
      assertEquals(moved.at(0, .5).x() + (i + .5 - 2) * 4, b.at(0, .5).x(), 1e-7);
      assertEquals(r.at(0, .5).y() + 3, b.at(0, .5).y(), 1e-7);
    }
  }

  @Test
  void childCurvesFollowYawBankAndTravelOrdering() {
    var r = wide(6);
    var pts =
        List.of(
            new RoadControlPoint(r.at(0, 0), 0, 8),
            new RoadControlPoint(r.at(0, 1).add(12, 4, 0), 45, 8));
    var curve = new RoadSpline(r.id(), r.owner(), 2, pts, r.settings(), List.of());
    var child = curve.group().children().getFirst();
    V3 point = child.at(0, .4);
    assertEquals(Math.abs(child.offset()), point.sub(curve.at(0, .4)).horizontal(), 1e-6);
    assertEquals(
        Math.tan(Math.toRadians(8)) * child.offset(), point.y() - curve.at(0, .4).y(), 1e-6);
    assertEquals(child.at(0, 0), child.samples(1).getFirst());
    assertEquals(2, GeometryTest.straight(70).group().children().size());
  }

  @Test
  void arclengthLookupHandlesMultiSegmentSlopesAndEndpoints() {
    var r =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(new V3(.5, 70, .5), 0),
                new RoadControlPoint(new V3(.5, 74, 20.5), 45),
                new RoadControlPoint(new V3(-20.5, 77, 40.5), 45)));
    var p = new RoadPath(r);
    assertEquals(r.at(0, 0), p.at(0).position());
    assertEquals(r.at(1, 1), p.at(p.length).position());
    double d = p.distance(1, .37);
    assertTrue(p.at(d).position().distance(r.at(1, .37)) < .002);
  }

  @Test
  void allThreeTunnelProfilesAreHollowPhysicalAndFinite() {
    var r = GeometryTest.straight(70);
    for (String style : List.of("ARCHED", "CONCRETE_BOX", "CIRCULAR")) {
      var mesh = ModuleMeshBuilder.build(module(r, "tunnel", Map.of("style", style)), r);
      assertFalse(mesh.quads().isEmpty());
      assertFalse(mesh.collision().isEmpty());
      assertFalse(covers(mesh.collision(), r.at(0, .5).add(0, 1.5, 0)), "Bore must stay open");
      assertTrue(covers(mesh.collision(), r.at(0, .5).add(4.3, 1, 0)), "Side wall is physical");
      assertTrue(
          mesh.quads().stream()
              .flatMap(q -> List.of(q.a(), q.b(), q.c(), q.d()).stream())
              .allMatch(V3::finite));
    }
  }

  @Test
  void tunnelPartialSpanAndHeightActuallyChangeGeometry() {
    var r = GeometryTest.straight(70);
    var shortMesh =
        ModuleMeshBuilder.build(
            module(r, "tunnel", Map.of("from", "0.25", "to", "0.75", "height", "8")), r);
    assertTrue(
        shortMesh.quads().stream()
            .flatMap(q -> List.of(q.a(), q.b(), q.c(), q.d()).stream())
            .allMatch(p -> p.z() >= r.at(0, .25).z() - 1e-6 && p.z() <= r.at(0, .75).z() + 1e-6));
    assertTrue(shortMesh.quads().stream().mapToDouble(q -> q.a().y()).max().orElseThrow() > 78);
  }

  @Test
  void overpassHasOpenUnderpassAndStoredPhysicalPiersWithoutAutomaticRails() {
    var r = GeometryTest.straight(80);
    V3 center = r.at(0, .5);
    var m =
        module(r, "overpass", Map.of())
            .withPiers(List.of(new RoadModule.Pier(center.add(2.5, 0, 0), 65, 79.6, 1.1)));
    var mesh = ModuleMeshBuilder.build(m, r);
    assertFalse(covers(mesh.collision(), center.add(0, -3, 0)));
    assertFalse(covers(mesh.collision(), center.add(3.4, .7, 0)));
    assertTrue(covers(mesh.collision(), center.add(2.5, -5, 0)));
    assertTrue(
        mesh.quads().stream()
            .noneMatch(
                q ->
                    q.color()
                        == dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                            dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT)),
        "Do not duplicate the road surface");
  }

  @Test
  void shellAndSupportsRoundTripAndRebuildCollision() {
    var r = GeometryTest.straight(70);
    var m = module(r, "tunnel", Map.of("style", "ARCHED"));
    var n = new RoadNetwork();
    n.put(r);
    n.put(m);
    var restored = RoadNetwork.load(n.save(new CompoundTag(), null), null);
    assertEquals(List.of(m), new ArrayList<>(restored.modules()));
    assertEquals(1, restored.moduleGeometry.entries().size());
    assertFalse(restored.collisions.query(new AABB(4.75, 71, 5, 4.9, 72, 6)).isEmpty());
    assertTrue(restored.collisions.query(new AABB(0, 71, 5, 1, 72, 6)).isEmpty());
    var bridge =
        module(r, "overpass", Map.of())
            .withPiers(List.of(new RoadModule.Pier(r.at(0, .5), 60, 69.5, 1)));
    assertEquals(bridge, RoadCodec.module(RoadCodec.module(bridge)));
  }

  @Test
  void unchangedModuleMeshesAreCachedAndDeletionRemovesCollision() {
    var r = GeometryTest.straight(70);
    var m = module(r, "tunnel", Map.of());
    var n = new RoadNetwork();
    n.put(r);
    n.put(m);
    n.refreshGeometry();
    var entry = n.moduleGeometry.entries().iterator().next();
    n.put(new RoadSpline(r.id(), r.owner(), 2, r.points(), r.settings(), r.junctions()));
    n.refreshGeometry();
    assertSame(entry, n.moduleGeometry.entries().iterator().next());
    n.removeModule(m.id());
    n.refreshGeometry();
    assertTrue(n.moduleGeometry.entries().isEmpty());
    assertTrue(n.collisions.query(new AABB(4.75, 71, 5, 4.9, 72, 6)).isEmpty());
  }

  @Test
  void legacySettingsLoadWithAutomaticPaintAndFutureModuleMetadataSurvives() {
    var r = wide(4);
    var t = RoadCodec.road(r);
    t.getCompound("settings").remove("junctionPaint");
    assertEquals(RoadMarkings.defaults(), RoadCodec.road(t).settings().junctionMarkings());
    var n = new RoadNetwork();
    n.put(r);
    var future = module(r, "tunnel", Map.of("style", "TWIN_BORE"));
    n.put(future);
    var data = n.save(new CompoundTag(), null);
    data.putInt("schema", 2);
    var restored = RoadNetwork.load(data, null);
    assertEquals(future, restored.modules().iterator().next());
    assertTrue(restored.moduleGeometry.entries().isEmpty());
  }

  @Test
  void invalidModuleValuesAreRejectedBeforeMeshing() {
    var r = wide(6);
    for (var params :
        List.of(
            Map.of("height", "NaN"),
            Map.of("height", "1000"),
            Map.of("from", ".8", "to", ".2"),
            Map.of("spacing", "0"),
            Map.of("unexpected", "true")))
      assertThrows(IllegalArgumentException.class, () -> module(r, "tunnel", params).validate());
    assertThrows(
        IllegalArgumentException.class,
        () -> new RoadModule.Pier(new V3(0, 0, 0), 0, Double.POSITIVE_INFINITY, 1));
  }

  @Test
  void largeCollisionShapesAreIndexedAcrossEveryTouchedSector() {
    var index = new RoadCollisionIndex();
    index.put(UUID.randomUUID(), List.of(new RoadCollisionRaster.Box(-12, 0, -12, 12, 1, 12)));
    assertFalse(index.query(new AABB(-11, .5, -11, -10, .8, -10)).isEmpty());
    assertFalse(index.query(new AABB(10, .5, 10, 11, .8, 11)).isEmpty());
  }

  @Test
  void fourWayJunctionAddsZebraPaintAndIndependentSwitchesRemoveIt() {
    var a = CrossingTest.vertical();
    var b = CrossingTest.horizontal(64);
    var plan = CrossingTest.plan(a, b);
    var patches = JunctionMeshBuilder.build(plan.roads(), plan.junctions(), List.of());
    assertTrue(patches.getFirst().quads().stream().anyMatch(q -> q.color() == 0xfff3f1e8));
    assertFalse(
        JunctionMeshTest.covered(patches.getFirst().quads(), 0xffffc744, .5, 5),
        "Centerline paint must not reappear between the junction core and crosswalk");
    Map<UUID, RoadSpline> off = new HashMap<>();
    plan.roads()
        .forEach(
            (id, r) ->
                off.put(
                    id,
                    new RoadSpline(
                        r.id(),
                        r.owner(),
                        r.revision() + 1,
                        r.points(),
                        r.settings().withJunctionMarkings(new RoadMarkings(false, false, false)),
                        r.junctions(),
                        new RoadPaint(
                            -1, -1, -1, .65, RoadPaint.Stripe.DEFAULT, false, false, List.of()))));
    var none = JunctionMeshBuilder.build(off, plan.junctions(), patches);
    assertTrue(none.getFirst().quads().stream().noneMatch(q -> q.color() == 0xfff3f1e8));
    assertEquals(patches.getFirst().area(), none.getFirst().area(), 1e-5);
  }

  @Test
  void markingFlagsSurviveSettingsAndNetworkPersistence() {
    var r = wide(6);
    var s = r.settings().withJunctionMarkings(new RoadMarkings(false, true, false));
    assertEquals(s, RoadCodec.settings(RoadCodec.settings(s)));
    var n = new RoadNetwork();
    n.put(new RoadSpline(r.id(), r.owner(), 1, r.points(), s, List.of()));
    assertEquals(
        s, RoadNetwork.load(n.save(new CompoundTag(), null), null).road(r.id()).settings());
  }

  @Test
  void approachLayoutUsesIncomingLanesAndStopBarIsBeforeCrosswalk() {
    var a = CrossingTest.vertical();
    var b = CrossingTest.horizontal(64);
    var plan = CrossingTest.plan(a, b);
    var gf = new GeometryFactory();
    var origin = plan.junctions().getFirst().position();
    Geometry mask = gf.createPoint(new Coordinate(0, 0)).buffer(16);
    Geometry core =
        gf.createPolygon(
            new Coordinate[] {
              new Coordinate(-4, -4),
              new Coordinate(-4, 4),
              new Coordinate(4, 4),
              new Coordinate(4, -4),
              new Coordinate(-4, -4)
            });
    var paint =
        JunctionPaintBuilder.build(plan.roads(), plan.junctions(), origin, mask, mask, core);
    assertEquals(4, paint.approaches().size());
    for (int i = 0; i < paint.white().getNumGeometries(); i++)
      if (paint.white().getGeometryN(i) instanceof Polygon polygon)
        assertEquals(
            0, polygon.getNumInteriorRing(), "Combined arrow heads must not form accidental holes");
    for (var arm : paint.approaches()) {
      assertEquals(1, arm.incoming().size());
      var road = plan.roads().get(arm.road());
      assertEquals(-arm.sign(), road.laneDirection(arm.incoming().getFirst()));
      assertTrue(arm.stop() > arm.crosswalkFar());
      assertTrue(arm.arrow() > arm.stop());
      assertEquals(
          Set.of(
              JunctionPaintBuilder.Turn.LEFT,
              JunctionPaintBuilder.Turn.STRAIGHT,
              JunctionPaintBuilder.Turn.RIGHT),
          arm.turns());
    }
  }

  @Test
  void endToEndConnectionDoesNotPaintAFakeIntersection() {
    var a = GeometryTest.straight(70);
    var anchor = a.at(0, 1);
    var b = ConnectionTest.road(anchor, anchor.add(0, 0, 24), 0);
    var j =
        new RoadJunction(
            UUID.randomUUID(),
            anchor,
            List.of(
                new RoadJunction.Attachment(a.id(), 0, 1),
                new RoadJunction.Attachment(b.id(), 0, 0)),
            "GRID_CONNECTION",
            Set.of(),
            "");
    var patches = JunctionMeshBuilder.build(Map.of(a.id(), a, b.id(), b), List.of(j), List.of());
    assertTrue(patches.getFirst().quads().stream().noneMatch(q -> q.color() == 0xfff3f1e8));
  }
}
