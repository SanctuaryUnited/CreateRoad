package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class ContinuousColorConnectionTest {
  static RoadSpline road(UUID id, double ax, double az, double bx, double bz, int color) {
    double yaw = Snapping.heading(new V3(ax, 64, az), new V3(bx, 64, bz));
    return new RoadSpline(
        id,
        new UUID(4, 5),
        1,
        List.of(
            new RoadControlPoint(new V3(ax, 64, az), yaw),
            new RoadControlPoint(new V3(bx, 64, bz), yaw)),
        RoadSettings.defaults(),
        List.of(),
        RoadPaint.defaults().withLaneColor(0, color).withLaneColor(1, color));
  }

  static RoadJunction node(RoadSpline a, RoadSpline b) {
    return new RoadJunction(
        UUID.randomUUID(),
        new V3(0, 64, 0),
        List.of(
            new RoadJunction.Attachment(a.id(), 0, .5), new RoadJunction.Attachment(b.id(), 0, .5)),
        "CROSS",
        Set.of(),
        "");
  }

  @Test
  void equalColorsContinueThroughFormerNeutralCore() {
    var a = road(new UUID(0, 1), 0, -30, 0, 30, 9);
    var b = road(new UUID(0, 2), -30, 0, 30, 0, 9);
    var patches =
        JunctionMeshBuilder.build(Map.of(a.id(), a, b.id(), b), List.of(node(a, b)), List.of());
    assertFalse(patches.isEmpty());
    boolean covered = false;
    for (var p : patches)
      for (var q : p.deck()) {
        var c = q.a().add(q.b()).add(q.c()).add(q.d()).mul(.25);
        if (Math.abs(c.x()) < 2 && Math.abs(c.z()) < 2) {
          covered = true;
          assertEquals(
              a.paint()
                  .laneColor(
                      0,
                      dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                          dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT)),
              q.color());
        }
      }
    assertTrue(covered);
  }

  @Test
  void differentColorsRemainExactAndUnconnectedRoadsDoNotJoin() {
    var a = road(new UUID(0, 1), 0, -30, 0, 30, 14);
    var b = road(new UUID(0, 2), -30, 0, 30, 0, 11);
    var allowed =
        Set.of(
            a.paint()
                .laneColor(
                    0,
                    dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                        dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT)),
            b.paint()
                .laneColor(
                    0,
                    dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                        dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT)),
            dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT),
            0xff55534f);
    for (var p :
        JunctionMeshBuilder.build(Map.of(a.id(), a, b.id(), b), List.of(node(a, b)), List.of()))
      for (var q : p.deck()) assertTrue(allowed.contains(q.color()));
    assertTrue(
        JunctionMeshBuilder.build(Map.of(a.id(), a, b.id(), b), List.of(), List.of()).isEmpty());
  }

  @Test
  void yMergeHasOneNonoverlappingExactColorDeck() {
    for (double offset : new double[] {0, 20_000_000}) {
      var f = JunctionMeshTest.fixture(315, 0, offset);
      var roads = new LinkedHashMap<UUID, RoadSpline>();
      for (var r : f.roads().values()) {
        var paint = r.paint();
        for (int lane = 0; lane < r.settings().maxLanes(); lane++)
          paint = paint.withLaneColor(lane, 9);
        roads.put(
            r.id(),
            new RoadSpline(
                r.id(),
                r.owner(),
                r.revision() + 1,
                r.points(),
                r.settings(),
                r.junctions(),
                paint));
      }
      var patches = JunctionMeshBuilder.build(roads, List.of(f.junction()), List.of());
      var patch = patches.getFirst();
      var at = f.junction().position();
      int color =
          roads
              .values()
              .iterator()
              .next()
              .paint()
              .laneColor(
                  0,
                  dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                      dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT));
      assertTrue(JunctionMeshTest.covered(patch.deck(), color, at.x(), at.z()));
      double sum = 0;
      var polys = new ArrayList<org.locationtech.jts.geom.Geometry>();
      for (var q : patch.deck()) {
        var poly = JunctionMeshTest.polygon(q);
        sum += poly.getArea();
        polys.add(poly);
        for (var v : List.of(q.a(), q.b(), q.c(), q.d())) assertTrue(v.finite());
      }
      assertEquals(
          org.locationtech.jts.operation.overlayng.OverlayNGRobust.union(polys).getArea(),
          sum,
          1e-4);
      assertEquals(
          patch.quads(),
          JunctionMeshBuilder.build(roads, List.of(f.junction()), patches).getFirst().quads());
    }
  }

  @Test
  void matchingPaintDoesNotSpillIntoNeighborLane() {
    var a = road(new UUID(0, 1), 0, -30, 0, 30, 9);
    var b = road(new UUID(0, 2), -30, 0, 30, 0, 9);
    a =
        new RoadSpline(
            a.id(),
            a.owner(),
            2,
            a.points(),
            a.settings(),
            List.of(),
            a.paint().withLaneColor(1, -1));
    b =
        new RoadSpline(
            b.id(),
            b.owner(),
            2,
            b.points(),
            b.settings(),
            List.of(),
            b.paint().withLaneColor(1, -1));
    var p =
        JunctionMeshBuilder.build(Map.of(a.id(), a, b.id(), b), List.of(node(a, b)), List.of())
            .getFirst();
    assertFalse(
        JunctionMeshTest.covered(
            p.deck(),
            a.paint()
                .laneColor(
                    0,
                    dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                        dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT)),
            1.75,
            8));
  }
}
