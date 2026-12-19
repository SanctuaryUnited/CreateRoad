package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.crossing.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.network.ToolEdits;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.overlayng.OverlayNGRobust;

class AutomaticCrossingTest {
  RoadSpline road() {
    return new CosmeticUpdateTest().road(false, 64, 2);
  }

  RailPath track(String id, double z, double y) {
    return new RailPath(id, "minecraft:overworld", List.of(new V3(-20, y, z), new V3(20, y, z)));
  }

  RoadModule plan(RoadSpline r, RailPath... paths) {
    return CrossingBuilder.plan(r, new CrossingBuilder.Index(List.of(paths)));
  }

  @Test
  void straightAndAngledAtGradeTracksGenerateWithoutChangingRoad() {
    var r = road();
    var before = r;
    assertNotNull(plan(r, track("a", 0, 64)));
    assertNotNull(
        plan(
            r,
            new RailPath(
                "b", "minecraft:overworld", List.of(new V3(-20, 64, -10), new V3(20, 64, 10)))));
    assertEquals(before, r);
    assertEquals(RoadModule.identity(r.id(), CrossingData.TYPE), plan(r, track("a", 0, 64)).id());
  }

  @Test
  void shallowAngledCrossingsAreNotRestrictedToHeadingSnapIncrements() {
    assertNotNull(
        plan(
            road(),
            new RailPath(
                "shallow",
                "minecraft:overworld",
                List.of(new V3(-1, 64, -30), new V3(2, 64, 30)))));
  }

  @Test
  void nativeTrackBoundaryAndMixedDimensionContactsGenerateFinitePanels() {
    for (double offset : new double[] {.5, -.5, .001}) {
      var path =
          new RailPath(
              "native",
              "minecraft:overworld",
              List.of(
                  new V3(-20, 64, offset),
                  new V3(-3, 64, offset),
                  new V3(.5, 64, offset),
                  new V3(20, 64, offset)));
      var r = road();
      var mesh = ModuleMeshBuilder.build(plan(r, path), r);
      assertFalse(mesh.quads().isEmpty());
    }
  }

  @Test
  void overpassesUnderpassesParallelAndNearMissesDoNotGenerate() {
    var r = road();
    assertNull(plan(r, track("upper", 0, 65)));
    assertNull(plan(r, track("lower", 0, 63)));
    assertNull(
        plan(
            r,
            new RailPath(
                "parallel",
                "minecraft:overworld",
                List.of(new V3(.5, 64, -30), new V3(.5, 64, 30)))));
    assertNull(
        plan(
            r,
            new RailPath(
                "miss", "minecraft:overworld", List.of(new V3(2, 64, 0), new V3(20, 64, 0)))));
  }

  @Test
  void curvedTrackAndMultipleRailwaysShareOneStableModule() {
    var r = road();
    var points = new ArrayList<V3>();
    for (int i = 0; i <= 80; i++) {
      double t = i / 80d;
      points.add(new V3(-15 + 30 * t, 64, 3 * Math.sin(t * Math.PI)));
    }
    var curved = new RailPath("curve", "minecraft:overworld", points);
    var m = plan(r, curved, track("parallel1", 6, 64), track("parallel2", -6, 64));
    assertNotNull(m);
    assertEquals(3, CrossingData.paths(m).size());
    assertEquals(m, RoadCodec.module(RoadCodec.module(m)));
    assertFalse(m.attachment());
  }

  @Test
  void panelMeshHasRaisedRubberAndRecessedRailChannels() {
    var r = road();
    var m = plan(r, track("a", 0, 64));
    var mesh = ModuleMeshBuilder.build(m, r);
    assertFalse(mesh.quads().isEmpty());
    assertFalse(mesh.collision().isEmpty());
    assertTrue(
        mesh.quads().stream()
            .flatMap(q -> List.of(q.a(), q.b(), q.c(), q.d()).stream())
            .anyMatch(v -> v.y() > 64.30));
    for (var q : mesh.quads()) {
      var center = q.a().add(q.b()).add(q.c()).mul(1 / 3d);
      double lateral = Math.abs(center.z());
      if (lateral > .79 && lateral < 1.15)
        assertTrue(center.y() < 64.1, "Raised panel obstructed rail flangeway");
      assertTrue(q.normal().y() >= 0);
    }
  }

  @Test
  void adjacentAndParallelRailSegmentsDoNotDuplicatePanelArea() {
    var r = road();
    var rail =
        new RailPath(
            "split",
            "minecraft:overworld",
            List.of(new V3(-20, 64, 0), new V3(0, 64, 0), new V3(20, 64, 0)));
    var mesh = ModuleMeshBuilder.build(plan(r, rail, track("parallel", 3, 64)), r);
    var gf = new GeometryFactory();
    var polygons = new ArrayList<Geometry>();
    double area = 0;
    for (var q : mesh.quads()) {
      var p = gf.createPolygon(new Coordinate[] {c(q.a()), c(q.b()), c(q.c()), c(q.a())});
      area += p.getArea();
      polygons.add(p);
    }
    assertEquals(area, OverlayNGRobust.union(polygons, gf).getArea(), 1e-6);
  }

  private Coordinate c(V3 p) {
    return new Coordinate(p.x(), p.z());
  }

  @Test
  void farWorldCoordinatesRemainFiniteAndClippedToRoad() {
    var r = road();
    var offset = new V3(20000000, 0, -20000000);
    r =
        new RoadSpline(
            r.id(),
            r.owner(),
            1,
            r.points().stream().map(p -> p.moved(p.position().add(offset))).toList(),
            r.settings(),
            List.of());
    var rail =
        new RailPath(
            "far",
            "minecraft:overworld",
            List.of(new V3(19999980, 64, -20000000), new V3(20000020, 64, -20000000)));
    var mesh = ModuleMeshBuilder.build(plan(r, rail), r);
    assertFalse(mesh.quads().isEmpty());
    assertTrue(
        mesh.quads().stream().allMatch(q -> q.a().finite() && q.b().finite() && q.c().finite()));
    assertTrue(
        mesh.quads().stream()
            .flatMap(q -> List.of(q.a(), q.b(), q.c()).stream())
            .allMatch(v -> Math.abs(v.x() - 20000000.5) <= rWidth() / 2 + 1e-6));
  }

  double rWidth() {
    return road().settings().width();
  }

  @Test
  void roadOrRailRemovalRemovesOnlyDerivedPanels() {
    var r = road();
    var rail = track("a", 0, 64);
    var decor = DecorationSections.defaults(r.id(), "guardrail", null);
    var in = GeometryState.input(List.of(r), List.of(), List.of(decor));
    var built = AutomaticCrossings.derive(in, new CrossingBuilder.Index(List.of(rail)));
    assertEquals(2, built.modules().size());
    assertEquals(in.roads(), built.roads());
    var removed = AutomaticCrossings.derive(built, new CrossingBuilder.Index(List.of()));
    assertEquals(in, removed);
    var moved =
        new RoadSpline(
            r.id(),
            r.owner(),
            2,
            r.points().stream().map(p -> p.moved(p.position().add(0, 1, 0))).toList(),
            r.settings(),
            List.of());
    assertEquals(
        1,
        AutomaticCrossings.derive(
                new GeometryState.Input(Map.of(r.id(), moved), built.junctions(), built.modules()),
                new CrossingBuilder.Index(List.of(rail)))
            .modules()
            .size());
  }

  @Test
  void derivedRefreshDoesNotBlockUserPaintUndoAndExportsExcludeCrossings() {
    var r = road();
    var a = plan(r, track("a", 0, 64));
    var b = plan(r, track("b", 5, 64));
    var before = GeometryState.input(List.of(r), List.of(), List.of(a));
    var painted = r.withPaint(r.paint().withLaneColor(0, 14));
    var after = GeometryState.input(List.of(painted), List.of(), List.of(a));
    var history = new NetworkHistory();
    history.record(before, after);
    var current = GeometryState.input(List.of(painted), List.of(), List.of(b));
    var undone = history.preview(current, true);
    assertEquals(r.paint(), undone.roads().get(r.id()).paint());
    assertEquals(b, undone.modules().get(b.id()));
    assertTrue(NetworkOperations.selection(current, Set.of(r.id())).modules().isEmpty());
    assertTrue(ToolEdits.encode(current).getList("modules", 10).isEmpty());
  }

  @Test
  void invalidDataAndOversizeCrossingsAreRejected() {
    var r = road();
    assertThrows(
        IllegalArgumentException.class,
        () ->
            CrossingData.paths(
                new RoadModule(
                    UUID.randomUUID(),
                    CrossingData.TYPE,
                    List.of(r.id()),
                    Map.of("paths", "NaN,64,0;1,64,0"))));
    assertThrows(
        IllegalArgumentException.class,
        () -> CrossingData.module(r.id(), List.of(Collections.nCopies(1025, new V3(0, 64, 0)))));
  }

  @Test
  void multipleDecksKeepCrossingsAtOnlyTheRailElevation() {
    var a = road();
    var b =
        new RoadSpline(
            UUID.randomUUID(),
            a.owner(),
            1,
            a.points().stream().map(p -> p.moved(p.position().add(0, 8, 0))).toList(),
            a.settings(),
            List.of());
    var ready =
        AutomaticCrossings.derive(
            GeometryState.input(List.of(a, b), List.of(), List.of()),
            new CrossingBuilder.Index(List.of(track("a", 0, 64))));
    assertEquals(1, ready.modules().size());
    assertEquals(List.of(a.id()), ready.modules().values().iterator().next().roads());
  }
}
