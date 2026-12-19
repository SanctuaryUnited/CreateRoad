package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.collision.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.overlayng.OverlayNGRobust;

class PhaseOneTest {
  RoadSpline profile(int start, int end, int flow, double length) {
    var base =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(new V3(.5, 64, .5), 0),
                new RoadControlPoint(new V3(.5, 64, 96.5), 0)));
    var settings =
        new RoadSettings(start, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50)
            .withProfile(flow, end, length);
    return new RoadSpline(base.id(), base.owner(), 1, base.points(), settings, List.of());
  }

  @Test
  void oneWayVariantsPersistDirectionsForEveryLane() {
    for (int count : new int[] {1, 2, 4, 6, 8})
      for (int direction : new int[] {-1, 1}) {
        var road = profile(count, count, direction, 32);
        assertTrue(road.settings().valid());
        road = RoadCodec.road(RoadCodec.road(road));
        assertEquals(direction, road.oneWayDirection());
        for (int lane = 0; lane < count; lane++) assertEquals(direction, road.laneDirection(lane));
        if (count > 1)
          for (var lane : road.group().children()) assertEquals(direction, lane.direction());
        assertTrue(
            RoadMeshBuilder.markings(road, 1).stream().noneMatch(q -> q.color() == 0xffffc744));
      }
  }

  @Test
  void legacyRoadsKeepTwoWaySettingsAndSingleLaneDirection() {
    var encoded =
        RoadCodec.settings(
            new RoadSettings(2, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50));
    encoded.remove("flow");
    encoded.remove("endLanes");
    encoded.remove("transitionLength");
    var restored = RoadCodec.settings(encoded);
    assertEquals(0, restored.flow());
    assertEquals(2, restored.endLanes());
    assertFalse(restored.transitioning());
    assertEquals(1, profile(2, 2, 0, 32).laneDirection(0));
    assertEquals(-1, profile(2, 2, 0, 32).laneDirection(1));
  }

  @Test
  void laneTransitionsHaveCorrectSmoothWidthsAndSurviveSettingsCopies() {
    for (int[] pair : new int[][] {{2, 4}, {4, 6}, {6, 4}, {8, 6}}) {
      var road = profile(pair[0], pair[1], 1, 32);
      var path = new RoadPath(road);
      var set = road.settings();
      assertEquals(pair[0] * 3 + 1, path.half(path.at(0)) * 2, 1e-7);
      assertEquals(pair[1] * 3 + 1, path.half(path.at(path.length)) * 2, 1e-7);
      assertEquals(pair[0] * 3 + 1, path.half(path.at(path.length - 32)) * 2, 1e-7);
      double before = set.widthAt(path.length - 32, path.length),
          after = set.widthAt(path.length - 32 + .001, path.length);
      assertEquals(before, after, 1e-6, "zero derivative at taper start");
      assertEquals(set, RoadCodec.settings(RoadCodec.settings(set)));
      assertTrue(set.withTrafficSide(RoadSettings.TrafficSide.LEFT).transitioning());
      assertEquals(set.endLanes(), set.withJunctionMarkings(RoadMarkings.defaults()).endLanes());
    }
    assertFalse(
        profile(2, 4, 0, 32).settings().valid(),
        "two-way tapers must be explicitly converted first");
  }

  @Test
  void straightHighwayDeckAndShouldersHaveNoOverlappingBaseFaces() {
    var road = profile(6, 6, 1, 32);
    var shapes = new ArrayList<Geometry>();
    for (var q : RoadMeshBuilder.quads(road, .5)) {
      if (Math.abs(q.normal().y()) < .9 || Math.abs(q.a().y() - 64.0625) > 1e-6) continue;
      shapes.add(JunctionMeshTest.polygon(q));
    }
    assertEquals(96 * 19, shapes.stream().mapToDouble(Geometry::getArea).sum(), 1e-6);
    assertEquals(
        OverlayNGRobust.union(shapes).getArea(),
        shapes.stream().mapToDouble(Geometry::getArea).sum(),
        1e-6);
  }

  @Test
  void transitionCollisionMatchesNarrowAndWideSections() {
    var road = profile(2, 6, 1, 32);
    var index = new RoadCollisionIndex();
    index.put(road);
    assertTrue(index.query(new net.minecraft.world.phys.AABB(7, 63.9, 5, 8, 64.1, 6)).isEmpty());
    assertFalse(index.query(new net.minecraft.world.phys.AABB(7, 63.9, 93, 8, 64.1, 94)).isEmpty());
    var path = new RoadPath(road);
    assertThrows(IllegalArgumentException.class, () -> RoadConnections.lanePoint(road, 5, 0, 0));
    assertEquals(
        7.5, path.laneOffset(5, path.at(path.length)), 1e-6); // center x=.5 plus 7.5 offset
  }

  @Test
  void sectionOriginsKeepVerticesLocalNearWorldBorder() {
    var road =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(new V3(29_000_000.5, 64, 29_000_000.5), 0),
                new RoadControlPoint(new V3(29_000_000.5, 64, 29_000_064.5), 0)));
    for (var section : RoadMeshBuilder.build(road, .5))
      for (var q : section.quads())
        for (var p : List.of(q.a(), q.b(), q.c(), q.d())) {
          assertTrue(Math.abs(p.x() - section.originX()) < 32);
          assertTrue(Math.abs(p.z() - section.originZ()) < 32);
          assertEquals(p.x(), section.originX() + (float) (p.x() - section.originX()), .00001);
        }
  }

  @Test
  void splineSamplingMatchesDirectBezierEvaluation() {
    var road =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(new V3(.5, 64, .5), 10, 8),
                new RoadControlPoint(new V3(15.5, 72, 44.5), 70, -4),
                new RoadControlPoint(new V3(-5.5, 65, 90.5), 15, 6)));
    for (var s : road.samples(.35)) {
      assertEquals(0, s.position().distance(road.at(s.segment(), s.t())), 1e-10);
      var t = road.tangent(s.segment(), s.t());
      assertEquals(new V3(t.z(), 0, -t.x()).normalized(), s.right());
    }
  }

  @Test
  void paintAndTrafficChangesReuseStructuralMeshesAtJunctions() {
    var f = new CosmeticUpdateTest().junction();
    var n = f.n();
    var m = new RoadModule(UUID.randomUUID(), "tunnel", List.of(f.a().id()), Map.of());
    n.put(m);
    n.refreshGeometry();
    var original = n.moduleGeometry.entries().iterator().next();
    var patch = n.geometry.patches().getFirst();
    var a = n.road(f.a().id());
    var changed =
        new RoadSpline(
            a.id(),
            a.owner(),
            a.revision() + 1,
            a.points(),
            a.settings().withTrafficSide(RoadSettings.TrafficSide.LEFT),
            a.junctions());
    n.put(changed);
    n.refreshGeometry();
    var retained = n.moduleGeometry.entries().iterator().next();
    assertSame(original.mesh(), retained.mesh());
    assertSame(original.sections(), retained.sections());
    assertTrue(patch.sameBoundary(n.geometry.patches().getFirst()));
    n.put(
        new RoadSpline(
            a.id(),
            a.owner(),
            a.revision() + 2,
            a.points(),
            a.settings().withProfile(1, 4, 16),
            a.junctions()));
    n.refreshGeometry();
    assertNotSame(retained.mesh(), n.moduleGeometry.entries().iterator().next().mesh());
  }

  @Test
  void partialTunnelSpanStillOpensAtBranchAwayFromPatchOrigin() {
    var f = JunctionMeshTest.fixture(315, 0, 0);
    // Narrow parent span lies inside the junction footprint but excludes its anchor at .5.
    var m =
        new RoadModule(
            UUID.randomUUID(),
            "tunnel",
            List.of(f.parent().id()),
            Map.of("style", "CONCRETE_BOX", "from", ".60", "to", ".85"));
    var patches = JunctionMeshBuilder.build(f.roads(), List.of(f.junction()), List.of());
    var mesh = ModuleMeshBuilder.build(m, f.parent(), patches, List.of(m), f.roads());
    for (var box : mesh.collision()) {
      double x = (box.x0() + box.x1()) / 2, z = (box.z0() + box.z1()) / 2;
      // Probe the connected child's lane center, away from the new exterior wall.
      var hit = f.child().nearest(new V3(x, 64, z));
      if (hit.position().sub(new V3(x, 64, z)).horizontal() < 1 && hit.t() > .05 && hit.t() < .8)
        assertFalse(box.y0() < 66.5 && box.y1() > 64.4, "wall through connected branch lane");
    }
  }

  @Test
  void rampAnglesSurviveCoarserYawGridAndSupportLongerMerges() {
    var parent = profile(4, 4, 1, 32);
    var hit = parent.nearest(parent.at(0, .4));
    var settings =
        new RoadSettings(1, 3, .5, RoadSettings.Surface.ASPHALT, false, true, 1, 45, 1, 0, 50);
    var seed =
        RampBuilder.seed(parent, hit, new RampBuilder.Spec(0, 48, 20, false, false), settings);
    assertEquals(20, Math.abs(seed.getLast().yaw() - seed.getFirst().yaw()), 1e-4);
    for (var p : seed) assertEquals(p.position(), Snapping.position(p.position(), 1, 1));
  }

  @Test
  void curvedSlopedRampSeedFollowsParentElevationAndHasAuxiliaryLane() {
    var base = profile(4, 4, 1, 32);
    var parent =
        new RoadSpline(
            base.id(),
            base.owner(),
            1,
            List.of(
                new RoadControlPoint(new V3(.5, 64, .5), 0),
                new RoadControlPoint(new V3(20.5, 80, 96.5), 335)),
            base.settings(),
            List.of());
    var hit = parent.nearest(parent.at(0, .2));
    var seed =
        RampBuilder.seed(
            parent,
            hit,
            new RampBuilder.Spec(0, 24, 25, false, true),
            new RoadSettings(2, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50)
                .withProfile(1, 2, 32));
    assertEquals(3, seed.size());
    assertTrue(seed.getLast().position().y() > seed.getFirst().position().y() + 3);
    assertTrue(seed.get(1).position().finite());
  }

  @Test
  void cachedTrafficPatchMatchesFreshBuildAndReusesDeckFaces() {
    var f = JunctionMeshTest.fixture(315, 2, 0);
    var initial = JunctionMeshBuilder.build(f.roads(), List.of(f.junction()), List.of());
    var changed = new LinkedHashMap<UUID, RoadSpline>();
    for (var r : f.roads().values())
      changed.put(
          r.id(),
          new RoadSpline(
              r.id(),
              r.owner(),
              2,
              r.points(),
              r.settings().withProfile(1, r.settings().lanes(), 32),
              r.junctions(),
              r.paint(),
              r.oneWayDirection()));
    var reused = JunctionMeshBuilder.build(changed, List.of(f.junction()), initial).getFirst();
    var fresh = JunctionMeshBuilder.build(changed, List.of(f.junction()), List.of()).getFirst();
    assertSame(initial.getFirst().deck().getFirst(), reused.deck().getFirst());
    assertEquals(fresh.area(), reused.area(), 1e-9);
    assertEquals(fresh.quads(), reused.quads());
  }

  @Test
  void indexedHeightsMatchLinearNearestSpanOracleOnBankedCurves() {
    var base =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(new V3(.5, 64, -31.5), 350, 8),
                new RoadControlPoint(new V3(.5, 69, 32.5), 10, -6)));
    var other =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(base.at(0, .5), 270),
                new RoadControlPoint(base.at(0, .5).add(40, 3, 0), 250)));
    var j =
        new RoadJunction(
            UUID.randomUUID(),
            base.at(0, .5),
            List.of(
                new RoadJunction.Attachment(base.id(), 0, .5),
                new RoadJunction.Attachment(other.id(), 0, 0)),
            "BRANCH",
            Set.of(),
            "");
    var roads = List.of(base, other);
    var footprints = new ArrayList<Geometry>();
    for (var road : roads) {
      var samples = road.samples(.5);
      List<Geometry> parts = new ArrayList<>();
      for (int i = 1; i < samples.size(); i++) {
        var a = samples.get(i - 1);
        var b = samples.get(i);
        double half = road.settings().width() / 2;
        parts.add(
            JunctionMeshTest.polygon(
                new RoadMeshBuilder.Quad(
                    RoadMeshBuilder.edge(a, -half, 0),
                    RoadMeshBuilder.edge(b, -half, 0),
                    RoadMeshBuilder.edge(b, half, 0),
                    RoadMeshBuilder.edge(a, half, 0),
                    -1)));
      }
      footprints.add(OverlayNGRobust.union(parts));
    }
    var patch =
        JunctionMeshBuilder.build(Map.of(base.id(), base, other.id(), other), List.of(j), List.of())
            .getFirst();
    var random = new Random(713);
    for (int k = 0; k < 120; k++) {
      double x = j.position().x() + random.nextDouble() * 24 - 8,
          z = j.position().z() + random.nextDouble() * 20 - 10;
      var point = JunctionMeshTest.GF.createPoint(new Coordinate(x, z));
      double weighted = 0, total = 0, best = Double.POSITIVE_INFINITY, fallback = 0;
      for (int ri = 0; ri < roads.size(); ri++) {
        var samples = roads.get(ri).samples(.5);
        double nearest = Double.POSITIVE_INFINITY, height = 0;
        for (int i = 1; i < samples.size(); i++) {
          var a = samples.get(i - 1);
          var b = samples.get(i);
          double dx = b.position().x() - a.position().x(), dz = b.position().z() - a.position().z();
          double t =
              Math.clamp(
                  ((x - a.position().x()) * dx + (z - a.position().z()) * dz)
                      / Math.max(1e-8, dx * dx + dz * dz),
                  0,
                  1);
          double px = a.position().x() + dx * t,
              pz = a.position().z() + dz * t,
              d = Math.hypot(x - px, z - pz);
          if (d < nearest) {
            nearest = d;
            var right = a.right().lerp(b.right(), t).normalized();
            height =
                a.position().y()
                    + (b.position().y() - a.position().y()) * t
                    + Math.tan(Math.toRadians(a.bank() * (1 - t) + b.bank() * t))
                        * ((x - px) * right.x() + (z - pz) * right.z())
                    + RoadMeshBuilder.SURFACE_OFFSET;
          }
        }
        if (nearest < best) {
          best = nearest;
          fallback = height;
        }
        double outside = footprints.get(ri).covers(point) ? 0 : footprints.get(ri).distance(point);
        double t = Math.clamp(outside / 2, 0, 1),
            support = 1 - t * t * (3 - 2 * t),
            weight = support / (.25 + nearest * nearest);
        weighted += height * weight;
        total += weight;
      }
      assertEquals(total > 0 ? weighted / total : fallback, patch.height(x, z), 1e-8);
    }
  }

  @Test
  void foldedRibbonFallbackKeepsJunctionFootprintValid() {
    var road =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(new V3(.5, 64, -28.5), 0),
                new RoadControlPoint(new V3(.5, 64, 28.5), 180),
                new RoadControlPoint(new V3(4.5, 64, -24.5), 180)));
    var attach = road.at(0, .35);
    var child =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(attach, 270),
                new RoadControlPoint(attach.add(32, 0, 0), 270)));
    var j =
        new RoadJunction(
            UUID.randomUUID(),
            attach,
            List.of(
                new RoadJunction.Attachment(road.id(), 0, .35),
                new RoadJunction.Attachment(child.id(), 0, 0)),
            "BRANCH",
            Set.of(),
            "");
    var patches =
        JunctionMeshBuilder.build(
            Map.of(road.id(), road, child.id(), child), List.of(j), List.of());
    assertEquals(1, patches.size());
    assertTrue(patches.getFirst().area() > 0);
    for (var q : patches.getFirst().deck())
      assertTrue(q.a().finite() && q.b().finite() && q.c().finite());
  }
}
