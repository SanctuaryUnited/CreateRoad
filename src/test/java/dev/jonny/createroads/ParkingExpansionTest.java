package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.parking.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class ParkingExpansionTest {
  static ParkingPlan plan(double length, double depth, int rows, boolean flip) {
    return new ParkingPlan(
        new UUID(44, 55),
        new UUID(66, 77),
        new RoadControlPoint(new V3(.5, 64, .5), 0, 0, 0, 1, 12, new UUID(1, 1)),
        new RoadControlPoint(new V3(.5, 64, .5 + length), 0, 0, 0, 1, 12, new UUID(2, 2)),
        new ParkingLot.Spec(depth, 2.5, flip),
        7,
        5.5,
        11,
        rows);
  }

  static GeometryState.Input empty() {
    return new GeometryState.Input(Map.of(), Map.of(), Map.of());
  }

  static GeometryState.Input complete(ParkingPlan p) {
    var in = empty();
    long cursor = 0;
    while (cursor < p.total()) {
      var b = ParkingGeneration.step(in, p, cursor, 8);
      assertTrue(b.next() - cursor <= 8);
      cursor = b.next();
      in = b.input();
    }
    return in;
  }

  @Test
  void oneBlockMinimumAndNoFixedFrontageOrDepthCap() {
    var p = plan(1, 1, 1, false);
    assertEquals(1, p.width());
    assertTrue(p.road(0, 0).settings().valid());
    var huge = plan(1_000_000, 100_000, 0, false);
    assertTrue(huge.total() > 1_000_000);
    assertTrue(huge.road(0, 0).points().size() <= 5);
    huge.unit(huge.total() - 1).modules().getFirst().validate();
    assertThrows(IllegalArgumentException.class, () -> new ParkingLot.Spec(.99, 1, false));
  }

  @Test
  void multiAislesAndStableColumnConnections() {
    var p = plan(200, 54, 3, false);
    var in = complete(p);
    assertEquals(9, in.roads().size());
    assertEquals(6, in.junctions().size());
    var a = in.roads().get(p.roadId(1, 0));
    var b = in.roads().get(p.roadId(1, 1));
    assertEquals(a.points().getLast(), b.points().getFirst());
    assertTrue(
        in.junctions().values().stream()
            .allMatch(j -> j.kind().equals("PARKING_SEAM") && j.attachments().size() == 2));
    assertTrue(p.spaces() > 32);
    assertEquals(0, ParkingGeneration.ordinaryRoadCount(in));
  }

  @Test
  void cellsStayBoundedAndTileTheEntirePavementOnEitherSide() {
    for (boolean flip : new boolean[] {false, true}) {
      var p = plan(110, 54, 3, flip);
      double area = 0;
      for (long i = p.roadCount(); i < p.total(); i++) {
        var m = p.unit(i).modules().getFirst();
        m.validate();
        assertEquals(m, RoadCodec.module(RoadCodec.module(m)));
        var r = p.road((int) m.value("row", 0), (int) m.value("column", 0));
        var mesh = ParkingMesh.build(m, r, List.of());
        assertTrue(mesh.quads().size() < 100);
        assertTrue(mesh.collision().size() < 1200);
        for (var q : mesh.quads())
          if (q.color()
              == dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                  dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT)) {
            assertTrue(q.normal().y() > 0);
            area += q.b().sub(q.a()).length() * q.c().sub(q.b()).length();
          }
      }
      assertEquals(p.length() * (p.spec().depth() - p.rows() * p.width()), area, .01);
    }
  }

  @Test
  void updatePreservesPaintAndPartialGenerationCanBeUndone() {
    var p = plan(40, 18, 1, false);
    var in = complete(p);
    var old = in.roads().get(p.id());
    var painted =
        new RoadSpline(
            old.id(),
            old.owner(),
            2,
            old.points(),
            old.settings(),
            old.junctions(),
            old.paint().withLaneColor(0, 9));
    var roads = new HashMap<>(in.roads());
    roads.put(old.id(), painted);
    var before = new GeometryState.Input(roads, in.junctions(), in.modules());
    var changed =
        new ParkingPlan(
            p.id(), p.owner(), p.a(), p.b(), new ParkingLot.Spec(18, 1, false), 7, 5.5, 11, 1);
    var batch = ParkingGeneration.step(before, changed, 0, 3);
    assertEquals(painted.paint(), batch.input().roads().get(old.id()).paint());
    var h = new NetworkHistory();
    h.record(before, batch.input());
    var restored = h.preview(batch.input(), true);
    assertEquals(before.modules(), restored.modules());
    assertEquals(painted.paint(), restored.roads().get(old.id()).paint());
  }

  @Test
  void deletingAnyAisleDeletesWholeLot() {
    var p = plan(200, 54, 3, false);
    var in = complete(p);
    var ids = ParkingGeneration.expandDeletion(in, Set.of(p.roadId(1, 1)));
    assertEquals(9, ids.size());
    var deleted = NetworkOperations.delete(in, ids);
    assertTrue(deleted.roads().isEmpty());
    assertTrue(deleted.modules().isEmpty());
    assertTrue(deleted.junctions().isEmpty());
  }

  @Test
  void parkingAccessResolvesRelativeToEitherConnectionEnd() {
    var s = RoadSettings.defaults();
    assertEquals(-1, ParkingPorts.access(s, ParkingPorts.Access.ENTRANCE_ONLY, true).flow());
    assertEquals(1, ParkingPorts.access(s, ParkingPorts.Access.ENTRANCE_ONLY, false).flow());
    assertEquals(1, ParkingPorts.access(s, ParkingPorts.Access.EXIT_ONLY, true).flow());
    assertEquals(-1, ParkingPorts.access(s, ParkingPorts.Access.EXIT_ONLY, false).flow());
    assertEquals(0, ParkingPorts.access(s, ParkingPorts.Access.TWO_WAY, true).flow());
  }

  @Test
  void journalNeverUndoesUnrelatedChangesBetweenBatches() {
    var p = plan(40, 54, 3, false);
    var first = ParkingGeneration.step(empty(), p, 0, 2);
    var journal = new ParkingJournal();
    journal.committed(empty(), first.input());
    var unrelated = ContinuousColorConnectionTest.road(new UUID(99, 99), 100, 100, 100, 140, 14);
    var roads = new HashMap<>(first.input().roads());
    roads.put(unrelated.id(), unrelated);
    var external =
        new GeometryState.Input(roads, first.input().junctions(), first.input().modules());
    var next = ParkingGeneration.step(external, p, first.next(), 8);
    journal.committed(external, next.input());
    var h = new NetworkHistory();
    h.record(journal.before(), journal.after());
    var undone = h.preview(next.input(), true);
    assertEquals(unrelated, undone.roads().get(unrelated.id()));
    assertTrue(ParkingGeneration.roads(undone, p.id()).isEmpty());
  }

  @Test
  void layoutEditPreservesAnEntranceAtAnInternalColumnSeam() {
    var p = plan(200, 54, 3, false);
    var in = complete(p);
    var seam =
        in.junctions().values().stream()
            .filter(j -> j.attachments().stream().anyMatch(a -> a.road().equals(p.roadId(0, 0))))
            .findFirst()
            .orElseThrow();
    var at = seam.position();
    var external =
        ContinuousColorConnectionTest.road(
            new UUID(88, 99), at.x(), at.z(), at.x() - 30, at.z(), 9);
    var nodes = new HashMap<>(in.junctions());
    var refs = new ArrayList<>(seam.attachments());
    refs.add(new RoadJunction.Attachment(external.id(), 0, 0));
    var joined = new RoadJunction(seam.id(), seam.position(), refs, "PARKING_SEAM", Set.of(), "");
    nodes.put(seam.id(), joined);
    var roads = new HashMap<>(in.roads());
    roads.put(external.id(), external);
    var current = new GeometryState.Input(roads, nodes, in.modules());
    long cursor = 0;
    while (cursor < p.total()) {
      var b = ParkingGeneration.step(current, p, cursor, 8);
      current = b.input();
      cursor = b.next();
    }
    assertEquals(joined, current.junctions().get(seam.id()));
    assertEquals(external, current.roads().get(external.id()));
  }

  @Test
  void generationRejectsForeignRoadAndModuleIdentityCollisions() {
    var p = plan(40, 54, 3, false);
    var foreign = p.road(1, 0);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            ParkingGeneration.step(
                new GeometryState.Input(Map.of(foreign.id(), foreign), Map.of(), Map.of()),
                p,
                0,
                8));
    var module = p.unit(0).modules().getFirst();
    var collision =
        new dev.jonny.createroads.module.RoadModule(
            p.id(), "parking", module.roads(), module.parameters());
    assertThrows(
        IllegalArgumentException.class,
        () ->
            ParkingGeneration.step(
                new GeometryState.Input(Map.of(), Map.of(), Map.of(collision.id(), collision)),
                p,
                0,
                8));
  }
}
