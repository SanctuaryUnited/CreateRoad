package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class ConnectionTest {
  static RoadSpline road(V3 a, V3 b, double yaw) {
    return GeometryTest.road(List.of(new RoadControlPoint(a, yaw), new RoadControlPoint(b, yaw)));
  }

  static RoadSpline parent() {
    return road(new V3(.72, 64.25, -20.3), new V3(.72, 64.25, 20.7), 0);
  }

  static RoadSpline child() {
    return road(new V3(.5, 64, .5), new V3(20.5, 64, .5), 270);
  }

  static RoadConnections.Request request(RoadSpline p, RoadSpline c) {
    return new RoadConnections.Target(p, p.nearest(c.points().getFirst().position())).request(0);
  }

  static RoadConnections.Plan plan(RoadSpline p, RoadSpline c) {
    return RoadConnections.plan(c, null, Map.of(p.id(), p), List.of(), List.of(request(p, c)));
  }

  @Test
  void gridAnchorConnectsToOffGridCurveWithoutMovingEitherRoad() {
    var p = parent();
    var c = child();
    var before = p.samples(.5);
    var plan = plan(p, c);
    assertEquals(before, plan.roads().get(p.id()).samples(.5));
    assertEquals(c.points(), plan.roads().get(c.id()).points());
    var j = plan.junctions().getFirst();
    var a = j.attachments().getFirst();
    assertTrue(a.offset().length() > .1);
    assertEquals(p.at(a.segment(), a.t()), a.position(j));
    assertEquals(c.points().getFirst().position(), j.position());
    assertEquals(1, JunctionMeshBuilder.build(plan.roads(), plan.junctions(), List.of()).size());
  }

  @Test
  void newAndMovedPointsSnapButUnchangedLegacyPointsDoNotMove() {
    var old = parent();
    var points = new ArrayList<>(old.points());
    points.add(new RoadControlPoint(new V3(8.13, 65.37, 30.29), 17));
    var extended = new RoadSpline(old.id(), old.owner(), 2, points, old.settings(), List.of());
    var snapped = RoadConnections.snapChanges(extended, old);
    assertEquals(old.points(), snapped.points().subList(0, 2));
    assertEquals(new V3(8.5, 65, 30.5), snapped.points().get(2).position());
    assertEquals(0, snapped.points().get(2).yaw());
    for (double grid : new double[] {.5, 1, 2, 4, 8}) {
      var s = old.settings();
      var settings = new RoadSettings(2, 3, .5, s.surface(), true, true, grid, 45, 1, 0, 50);
      var r = new RoadSpline(UUID.randomUUID(), old.owner(), 1, old.points(), settings, List.of());
      for (var cp : RoadConnections.snapChanges(r, null).points())
        assertEquals(cp.position(), Snapping.position(cp.position(), grid, 1));
    }
  }

  @Test
  void freeformConstructionRemainsAvailable() {
    var p = parent();
    var s = p.settings();
    var free = new RoadSettings(2, 3, .5, s.surface(), true, true, 0, 0, 0, 0, 50);
    var r = new RoadSpline(p.id(), p.owner(), 1, p.points(), free, List.of());
    assertEquals(r, RoadConnections.snapChanges(r, null));
  }

  @Test
  void nearbySearchFiltersOverpassesOwnershipAndSelf() {
    var p = parent();
    var index = new RoadConnections.Index();
    index.put(p);
    assertNotNull(index.nearest(new V3(.5, 64, .5), null, r -> true));
    assertNull(index.nearest(new V3(.5, 68, .5), null, r -> true));
    assertNull(index.nearest(new V3(.5, 64, .5), p.id(), r -> true));
    assertNull(index.nearest(new V3(.5, 64, .5), null, r -> false));
    assertNull(index.nearest(new V3(3, 64, .5), null, r -> true));
  }

  @Test
  void staleOrMalformedRequestsCannotPartiallyChangeTheNetwork() {
    var p = parent();
    var c = child();
    var map = Map.of(p.id(), p);
    var valid = request(p, c);
    var stale = new RoadConnections.Request(0, p.id(), p.revision() + 1, 0, .5);
    assertThrows(
        IllegalArgumentException.class,
        () -> RoadConnections.plan(c, null, map, List.of(), List.of(stale)));
    var malformed = new RoadConnections.Request(1, p.id(), p.revision(), 0, Double.NaN);
    assertThrows(
        IllegalArgumentException.class,
        () -> RoadConnections.plan(c, null, map, List.of(), List.of(valid, malformed)));
    assertEquals(p, map.get(p.id()));
    assertTrue(p.junctions().isEmpty());
  }

  @Test
  void distantAndDifferentElevationConnectionsAreRejected() {
    var p = parent();
    for (var c :
        List.of(
            road(new V3(4.5, 64, .5), new V3(24.5, 64, .5), 270),
            road(new V3(.5, 68, .5), new V3(20.5, 68, .5), 270)))
      assertThrows(IllegalArgumentException.class, () -> plan(p, c));
  }

  @Test
  void bothEndsCanConnectAndEachParticipantIsRevisedOnlyOnce() {
    var p = parent();
    var c = road(new V3(.5, 64, -10.5), new V3(.5, 64, 10.5), 0);
    var a = new RoadConnections.Target(p, p.nearest(c.points().getFirst().position())).request(0);
    var b = new RoadConnections.Target(p, p.nearest(c.points().getLast().position())).request(1);
    var plan = RoadConnections.plan(c, null, Map.of(p.id(), p), List.of(), List.of(a, b));
    assertEquals(2, plan.junctions().size());
    assertEquals(p.revision() + 1, plan.roads().get(p.id()).revision());
    assertEquals(2, plan.roads().get(p.id()).junctions().size());
    assertEquals(2, plan.roads().get(c.id()).junctions().size());
  }

  @Test
  void disabledAutomaticConnectionsLeaveNearbyCrossingsSeparate() {
    var p = parent();
    var c = child();
    var plan = RoadConnections.plan(c, null, Map.of(p.id(), p), List.of(), List.of());
    assertEquals(Map.of(c.id(), c), plan.roads());
    assertTrue(plan.junctions().isEmpty());
  }

  @Test
  void offsetGraphRoundTripsAndRebuildsItsCollision() {
    var p = parent();
    var c = child();
    var plan = plan(p, c);
    var n = new RoadNetwork();
    plan.roads().values().forEach(n::put);
    plan.junctions().forEach(n::put);
    var materialRoad = n.roads().iterator().next();
    var copiedMaterial = "minecraft:gray_concrete";
    n.put(materialRoad.withPaint(materialRoad.paint().withAsphaltMaterial(copiedMaterial)));
    var saved = n.save(new CompoundTag(), null);
    assertEquals(17, saved.getInt("schema"));
    var restored = RoadNetwork.load(saved, null);
    assertEquals(copiedMaterial, restored.road(materialRoad.id()).paint().asphaltMaterial());
    var legacyPaint = RoadCodec.paint(materialRoad.paint().withAsphaltMaterial(copiedMaterial));
    legacyPaint.remove("asphaltMaterial");
    assertEquals("", RoadCodec.paint(legacyPaint).asphaltMaterial());
    var j = plan.junctions().getFirst();
    assertEquals(j, restored.junction(j.id()));
    assertEquals(1, restored.geometry.patches().size());
    assertFalse(
        restored.collisions.query(new net.minecraft.world.phys.AABB(0, 64, 0, 1, 65, 1)).isEmpty());
    assertEquals(
        List.of(request(p, c)),
        RoadCodec.connections(RoadCodec.connections(List.of(request(p, c)))));
  }
}
