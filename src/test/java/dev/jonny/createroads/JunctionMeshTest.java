package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.collision.RoadCollisionRaster;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.overlayng.OverlayNGRobust;

class JunctionMeshTest {
  static final GeometryFactory GF = new GeometryFactory();

  record Fixture(
      Map<UUID, RoadSpline> roads, RoadJunction junction, RoadSpline parent, RoadSpline child) {}

  static Fixture fixture(double yaw, double rise, double offset) {
    var a = new RoadControlPoint(new V3(offset + .5, 64, offset - 31.5), 0);
    var b = new RoadControlPoint(new V3(offset + .5, 64, offset + 32.5), 0);
    RoadSpline parent = GeometryTest.road(List.of(a, b));
    V3 anchor = parent.at(0, .5);
    V3 end = anchor.add(dev.jonny.createroads.math.Snapping.direction(yaw).mul(32)).add(0, rise, 0);
    RoadSpline child =
        GeometryTest.road(
            List.of(new RoadControlPoint(anchor, yaw), new RoadControlPoint(end, yaw)));
    var j =
        new RoadJunction(
            UUID.randomUUID(),
            anchor,
            List.of(
                new RoadJunction.Attachment(parent.id(), 0, .5),
                new RoadJunction.Attachment(child.id(), 0, 0)),
            "BRANCH",
            Set.of(),
            "");
    return new Fixture(Map.of(parent.id(), parent, child.id(), child), j, parent, child);
  }

  static List<RoadMeshBuilder.Quad> base(Fixture f, List<JunctionMeshBuilder.Patch> patches) {
    List<RoadMeshBuilder.Quad> out = new ArrayList<>();
    for (var road : f.roads.values())
      RoadMeshBuilder.build(road, .5, patches).forEach(s -> out.addAll(s.quads()));
    patches.forEach(p -> out.addAll(p.quads()));
    return out.stream()
        .filter(
            q ->
                q.color()
                    == dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                        dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT))
        .toList();
  }

  static Polygon polygon(RoadMeshBuilder.Quad q) {
    return GF.createPolygon(new Coordinate[] {c(q.a()), c(q.b()), c(q.c()), c(q.d()), c(q.a())});
  }

  static Coordinate c(V3 p) {
    return new Coordinate(p.x(), p.z());
  }

  static boolean covered(List<RoadMeshBuilder.Quad> quads, int color, double x, double z) {
    var p = GF.createPoint(new Coordinate(x, z));
    return quads.stream().filter(q -> q.color() == color).anyMatch(q -> polygon(q).covers(p));
  }

  @Test
  void tJunctionIsOneNonOverlappingSurfaceWithRoundedCorner() {
    var f = fixture(270, 0, 0);
    var patches = JunctionMeshBuilder.build(f.roads, List.of(f.junction), List.of());
    assertEquals(1, patches.size());
    var patch = patches.getFirst();
    assertTrue(patch.contains(4.5, 4.5), "inside corner is rounded into a walkable fill");
    var polygons =
        base(f, patches).stream().map(JunctionMeshTest::polygon).map(g -> (Geometry) g).toList();
    double sum = polygons.stream().mapToDouble(Geometry::getArea).sum(),
        union = OverlayNGRobust.union(polygons).getArea();
    assertEquals(union, sum, 1e-5, "no duplicate coplanar asphalt faces inside the junction");
    for (var q : patch.quads())
      for (var p : List.of(q.a(), q.b(), q.c(), q.d())) assertTrue(p.finite());
  }

  @Test
  void edgeAndCenterMarkingsDoNotBlockTheBranchMouth() {
    var f = fixture(270, 0, 0);
    var p = JunctionMeshBuilder.build(f.roads, List.of(f.junction), List.of()).getFirst();
    assertFalse(
        covered(p.quads(), 0xffeeeedd, 3.38, .5),
        "parent edge line is opened through the branch mouth");
    assertFalse(
        covered(p.quads(), 0xffffc744, .5, .5),
        "center stripes end before the shared intersection core");
    assertTrue(p.quads().stream().anyMatch(q -> q.color() == 0xffeeeedd));
  }

  @Test
  void angledBranchesAndWorldBorderCoordinatesHaveNoDuplicateBaseArea() {
    for (double yaw : new double[] {225, 315}) {
      var f = fixture(yaw, 0, -29000000);
      var patches = JunctionMeshBuilder.build(f.roads, List.of(f.junction), List.of());
      var polygons =
          base(f, patches).stream().map(JunctionMeshTest::polygon).map(g -> (Geometry) g).toList();
      assertEquals(
          OverlayNGRobust.union(polygons).getArea(),
          polygons.stream().mapToDouble(Geometry::getArea).sum(),
          .005);
    }
  }

  @Test
  void collisionIncludesTheNewCornerAndLeavesSpaceUnderTheDeck() {
    var f = fixture(270, 0, 0);
    var p = JunctionMeshBuilder.build(f.roads, List.of(f.junction), List.of()).getFirst();
    var boxes = RoadCollisionRaster.buildQuads(p.quads());
    assertTrue(
        boxes.stream()
            .anyMatch(b -> b.x0() <= 4.25 && b.x1() >= 4.25 && b.z0() <= 4.25 && b.z1() >= 4.25));
    assertTrue(boxes.stream().allMatch(b -> b.y0() > 63.8 && Math.abs(b.y1() - 64.0625) < 1e-6));
  }

  @Test
  void slopesUseFiniteInterpolatedHeightsAndKeepTheParentSplineUnchanged() {
    var f = fixture(270, 4, 0);
    var before = f.parent.samples(.5);
    var p = JunctionMeshBuilder.build(f.roads, List.of(f.junction), List.of()).getFirst();
    assertEquals(before, f.parent.samples(.5));
    assertEquals(64.0625, p.height(.5, .5), .005);
    for (var q : p.quads())
      for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
        assertTrue(v.finite() && v.y() > 63 && v.y() < 70);
  }

  @Test
  void visualCrossingsWithoutTopologyStaySeparateAndPartialSnapshotsWait() {
    var f = fixture(270, 0, 0);
    assertTrue(JunctionMeshBuilder.build(f.roads, List.of(), List.of()).isEmpty());
    assertTrue(
        JunctionMeshBuilder.build(Map.of(f.parent.id(), f.parent), List.of(f.junction), List.of())
            .isEmpty());
  }

  @Test
  void cacheReusesUnaffectedPatchAndInvalidatesBothRoadsOnChangeAndDeletion() {
    var f = fixture(270, 0, 0);
    RoadGeometryCache cache = new RoadGeometryCache();
    var changed = cache.refresh(f.roads, List.of(f.junction));
    assertTrue(changed.containsAll(f.roads.keySet()));
    var patch = cache.patches().getFirst();
    cache.invalidate();
    assertTrue(cache.refresh(f.roads, List.of(f.junction)).isEmpty());
    assertSame(patch, cache.patches().getFirst());
    cache.invalidate();
    var removed = cache.refresh(f.roads, List.of());
    assertTrue(removed.containsAll(f.roads.keySet()));
    assertTrue(cache.forRoad(f.parent.id()).isEmpty());
  }

  @Test
  void adjacentBranchesShareOnePatchInsteadOfOverlappingJunctionDiscs() {
    var f = fixture(270, 0, 0);
    V3 pos = f.parent.at(0, .625);
    RoadSpline branch =
        GeometryTest.road(
            List.of(new RoadControlPoint(pos, 90), new RoadControlPoint(pos.add(-24, 0, 0), 90)));
    RoadJunction second =
        new RoadJunction(
            UUID.randomUUID(),
            pos,
            List.of(
                new RoadJunction.Attachment(f.parent.id(), 0, .625),
                new RoadJunction.Attachment(branch.id(), 0, 0)),
            "BRANCH",
            Set.of(),
            "");
    Map<UUID, RoadSpline> roads = new HashMap<>(f.roads);
    roads.put(branch.id(), branch);
    var patches = JunctionMeshBuilder.build(roads, List.of(f.junction, second), List.of());
    assertEquals(1, patches.size());
    assertEquals(3, patches.getFirst().roads().size());
  }

  @Test
  void wideningOneRoadRebuildsBothApproachesAndTheirSharedPatch() {
    var f = fixture(270, 0, 0);
    RoadGeometryCache cache = new RoadGeometryCache();
    cache.refresh(f.roads, List.of(f.junction));
    var original = cache.patches().getFirst();
    var settings = f.child.settings();
    RoadSettings wider =
        new RoadSettings(
            4,
            settings.laneWidth(),
            settings.shoulder(),
            settings.surface(),
            true,
            true,
            settings.grid(),
            settings.yawStep(),
            settings.verticalGrid(),
            0,
            50);
    RoadSpline changed =
        new RoadSpline(
            f.child.id(), f.child.owner(), 2, f.child.points(), wider, f.child.junctions());
    var roads = new HashMap<>(f.roads);
    roads.put(changed.id(), changed);
    cache.invalidate();
    Set<UUID> affected = cache.refresh(roads, List.of(f.junction));
    assertTrue(affected.containsAll(f.roads.keySet()));
    assertNotSame(original, cache.patches().getFirst());
    assertTrue(cache.patches().getFirst().area() > original.area());
  }

  @Test
  void steepBranchDoesNotLoseAsphaltWhereTheJunctionProfileEnds() {
    var f = fixture(270, 32, 0);
    var patches = JunctionMeshBuilder.build(f.roads, List.of(f.junction), List.of());
    var original =
        f.roads.values().stream()
            .flatMap(r -> RoadMeshBuilder.quads(r, .5).stream())
            .filter(
                q ->
                    q.color()
                        == dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                            dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT))
            .map(JunctionMeshTest::polygon)
            .map(g -> (Geometry) g)
            .toList();
    var joined =
        base(f, patches).stream().map(JunctionMeshTest::polygon).map(g -> (Geometry) g).toList();
    Geometry oldArea = OverlayNGRobust.union(original), newArea = OverlayNGRobust.union(joined);
    assertTrue(
        oldArea.difference(newArea).getArea() < .01,
        "Junction trimming must never delete an approach without replacing its surface");
  }

  static double topAt(List<RoadMeshBuilder.Quad> quads, double x, double z) {
    double best = Double.NEGATIVE_INFINITY;
    for (var q : quads) {
      if (q.color()
          != dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
              dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT)) continue;
      for (V3[] tri : new V3[][] {{q.a(), q.b(), q.c()}, {q.a(), q.c(), q.d()}}) {
        V3 a = tri[0], b = tri[1], c = tri[2];
        double det = (b.z() - c.z()) * (a.x() - c.x()) + (c.x() - b.x()) * (a.z() - c.z());
        if (Math.abs(det) < 1e-10) continue;
        double u = ((b.z() - c.z()) * (x - c.x()) + (c.x() - b.x()) * (z - c.z())) / det;
        double v = ((c.z() - a.z()) * (x - c.x()) + (a.x() - c.x()) * (z - c.z())) / det;
        if (u >= -1e-7 && v >= -1e-7 && u + v <= 1 + 1e-7)
          best = Math.max(best, u * a.y() + v * b.y() + (1 - u - v) * c.y());
      }
    }
    return best;
  }

  @Test
  void junctionPaintFollowsTheActualTriangulatedDeckOnSlopes() {
    var f = fixture(270, 12, 0);
    var patch = JunctionMeshBuilder.build(f.roads, List.of(f.junction), List.of()).getFirst();
    double worst = 0;
    for (var q : patch.quads()) {
      double offset =
          q.color() == 0xff55534f
              ? .006
              : q.color() == 0xffeeeedd
                  ? .015
                  : (q.color() == 0xffffc744 || q.color() == 0xffeeeeee) ? .018 : -1;
      if (offset < 0) continue;
      V3 center = q.a().add(q.b()).add(q.c()).mul(1d / 3);
      double deck = topAt(patch.quads(), center.x(), center.z());
      if (Double.isFinite(deck)) worst = Math.max(worst, Math.abs(center.y() - deck - offset));
    }
    assertTrue(
        worst < .002,
        "Paint and shoulder overlays must be draped on deck triangles, worst gap=" + worst);
  }

  @Test
  void acuteForkIncludesTheFullOverlapBeforeRoadsSeparate() {
    var f = fixture(15, 0, 0);
    var patches = JunctionMeshBuilder.build(f.roads, List.of(f.junction), List.of());
    var polygons =
        base(f, patches).stream().map(JunctionMeshTest::polygon).map(g -> (Geometry) g).toList();
    assertEquals(
        OverlayNGRobust.union(polygons).getArea(),
        polygons.stream().mapToDouble(Geometry::getArea).sum(),
        .001,
        "Acute approaches must not start overlapping again outside the patch radius");
  }

  @Test
  void nearbyJunctionsOnTheSameHillShareOneSurface() {
    var f = fixture(270, 0, 0);
    RoadSpline hill =
        GeometryTest.road(
            List.of(
                new RoadControlPoint(new V3(.5, 48, -31.5), 0),
                new RoadControlPoint(new V3(.5, 80, 32.5), 0)));
    V3 a = hill.at(0, .5), b = hill.at(0, .625);
    RoadSpline first =
        GeometryTest.road(
            List.of(new RoadControlPoint(a, 270), new RoadControlPoint(a.add(24, 0, 0), 270)));
    RoadSpline second =
        GeometryTest.road(
            List.of(new RoadControlPoint(b, 90), new RoadControlPoint(b.add(-24, 0, 0), 90)));
    RoadJunction j1 =
        new RoadJunction(
            UUID.randomUUID(),
            a,
            List.of(
                new RoadJunction.Attachment(hill.id(), 0, .5),
                new RoadJunction.Attachment(first.id(), 0, 0)),
            "BRANCH",
            Set.of(),
            "");
    RoadJunction j2 =
        new RoadJunction(
            UUID.randomUUID(),
            b,
            List.of(
                new RoadJunction.Attachment(hill.id(), 0, .625),
                new RoadJunction.Attachment(second.id(), 0, 0)),
            "BRANCH",
            Set.of(),
            "");
    assertEquals(
        1,
        JunctionMeshBuilder.build(
                Map.of(hill.id(), hill, first.id(), first, second.id(), second),
                List.of(j1, j2),
                List.of())
            .size());
  }
}
