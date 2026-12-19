package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.network.ToolEdits;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class FourToolTest {
  RoadSpline road(int lanes) {
    var d = RoadSettings.defaults();
    var s =
        new RoadSettings(
            lanes,
            3.5,
            1,
            d.surface(),
            true,
            true,
            1,
            15,
            1,
            0,
            50,
            d.junctionMarkings(),
            d.trafficSide(),
            0,
            lanes,
            32,
            -1);
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        List.of(
            new RoadControlPoint(new V3(.5, 64, .5), 0, 0, 0, 1, 12, UUID.randomUUID()),
            new RoadControlPoint(new V3(.5, 68, 48.5), 0, 0, 0, 1, 12, UUID.randomUUID())),
        s,
        List.of());
  }

  GeometryState.Input input(RoadSpline... roads) {
    return GeometryState.input(List.of(roads), List.of(), List.of());
  }

  @Test
  void everyLaneCountAndTrafficSplitSurvivesCodecAndBuilds() {
    for (int lanes = 1; lanes <= 10; lanes++)
      for (var side : RoadSettings.TrafficSide.values()) {
        var r = road(lanes);
        var s = r.settings().withForwardLanes((lanes + 1) / 2).withTrafficSide(side);
        r =
            new RoadSpline(
                r.id(), r.owner(), r.revision(), r.points(), s, r.junctions(), r.paint());
        assertTrue(s.valid(), "Lane count " + lanes);
        assertEquals(r, RoadCodec.road(RoadCodec.road(r)));
        int count = 0;
        for (int lane = 0; lane < lanes; lane++) if (r.laneDirection(lane) > 0) count++;
        assertEquals((lanes + 1) / 2, count);
        assertEquals(lanes, r.group().children().size());
        assertFalse(RoadMeshBuilder.surface(r, 1, List.of()).isEmpty());
      }
  }

  @Test
  void laneAndShoulderPaintRemainIndependentThroughStencilAndBoundaryChanges() {
    var r = road(5);
    var paint =
        r.paint().withLaneColor(0, 14).withLaneColor(4, 11).withShoulder(1, 5).withShoulder(-1, -2);
    var stencil =
        new RoadPaint.Stencil(
            UUID.randomUUID(), RoadPaint.Kind.NUMBER, 4, 0, .5, 1, false, 0, "2026");
    paint =
        paint
            .withStencils(List.of(stencil))
            .withBoundaries(Map.of(2, paint.boundary(2, r.settings())));
    assertEquals(paint, RoadCodec.paint(RoadCodec.paint(paint)));
    assertEquals(Map.of(0, 14, 4, 11), paint.laneColors());
    assertEquals(5, paint.leftShoulder());
    assertFalse(paint.shoulderVisible(-1));
    assertTrue(paint.shoulderVisible(1));
    var colors =
        RoadMeshBuilder.surface(r.withPaint(paint), 1, List.of()).stream()
            .flatMap(s -> s.quads().stream())
            .map(RoadMeshBuilder.Quad::color)
            .collect(java.util.stream.Collectors.toSet());
    assertTrue(
        colors.contains(
            paint.laneColor(
                0,
                dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                    dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT))));
    assertTrue(
        colors.contains(
            paint.laneColor(
                4,
                dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                    dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT))));
  }

  @Test
  void sideEditingNeverChangesTheOtherEdgeOrManualGap() {
    var r = road(2);
    var both =
        new RoadModule(
            UUID.randomUUID(),
            "guardrail",
            List.of(r.id()),
            Map.of("side", "BOTH", "decorStyle", "STEEL", "gallery", "true"));
    var manual =
        new RoadModule(
            UUID.randomUUID(),
            "barrier",
            List.of(r.id()),
            Map.of("side", "RIGHT", "from", "0.25", "to", "0.4"));
    var draft = new AttachmentDraft(r.id(), List.of(both, manual));
    draft.edgeParameter("guardrail", true, "decorStyle", "SOLID");
    assertEquals("STEEL", draft.edge("guardrail", false).decorationStyle());
    assertEquals("SOLID", draft.edge("guardrail", true).decorationStyle());
    draft.toggleEdge("guardrail", true);
    assertNull(draft.edge("guardrail", true));
    assertNotNull(draft.edge("guardrail", false));
    assertTrue(draft.modules().contains(manual));
  }

  @Test
  void duplicateRemapsAnchorsAndModulesAndPreservesGeometryAndAppearance() {
    var r = road(3).withPaint(RoadPaint.defaults().withLaneColor(1, 5));
    var m = new RoadModule(UUID.randomUUID(), "guardrail", List.of(r.id()), Map.of("side", "LEFT"));
    var in = GeometryState.input(List.of(r), List.of(), List.of(m));
    var out =
        NetworkOperations.transform(
            in,
            Set.of(r.id()),
            r.points().getFirst().position(),
            new V3(10, 2, 0),
            90,
            true,
            r.owner());
    assertEquals(2, out.roads().size());
    var clone =
        out.roads().values().stream().filter(v -> !v.id().equals(r.id())).findFirst().orElseThrow();
    assertEquals(r.paint(), clone.paint());
    assertNotEquals(r.points().getFirst().anchor(), clone.points().getFirst().anchor());
    assertEquals(
        r.points().getFirst().position().add(10, 2, 0), clone.points().getFirst().position());
    var cm =
        out.modules().values().stream()
            .filter(v -> !v.id().equals(m.id()))
            .findFirst()
            .orElseThrow();
    assertEquals(List.of(clone.id()), cm.roads());
    assertEquals(out, ToolEdits.decode(ToolEdits.encode(out)));
  }

  @Test
  void deletionRetainsOtherParticipantsInAMultiRoadJunction() {
    var a = road(2);
    var b = road(2);
    var c = road(2);
    var j =
        new RoadJunction(
            UUID.randomUUID(),
            a.at(0, 0),
            List.of(
                new RoadJunction.Attachment(a.id(), 0, 0),
                new RoadJunction.Attachment(b.id(), 0, 0),
                new RoadJunction.Attachment(c.id(), 0, 0)),
            "T",
            Set.of(),
            "");
    var in = GeometryState.input(List.of(a, b, c), List.of(j), List.of());
    var out = NetworkOperations.delete(in, Set.of(a.id()));
    assertEquals(Set.of(b.id(), c.id()), out.roads().keySet());
    assertEquals(2, out.junctions().get(j.id()).attachments().size());
    assertEquals(List.of(j.id()), out.roads().get(b.id()).junctions());
  }

  @Test
  void undoRedoKeepsUnrelatedEditsAndSupportsMultipleSteps() {
    var a = road(2);
    var b = road(2);
    var h = new NetworkHistory();
    var first = input(a, b);
    var second = NetworkOperations.delete(first, Set.of(a.id()));
    h.record(first, second);
    var third = NetworkOperations.delete(second, Set.of(b.id()));
    h.record(second, third);
    var restoredB = h.preview(third, true);
    h.committed(third, restoredB, true);
    var restoredAll = h.preview(restoredB, true);
    h.committed(restoredB, restoredAll, true);
    assertEquals(2, restoredAll.roads().size());
    var redone = h.preview(restoredAll, false);
    assertEquals(Set.of(b.id()), redone.roads().keySet());
    var unrelated = road(1);
    var extra = GeometryState.input(List.of(b, unrelated), List.of(), List.of());
    var one = new NetworkHistory();
    one.record(first, second);
    assertEquals(3, one.preview(extra, true).roads().size());
  }

  @Test
  void undoRejectsAConflictingAppearanceEdit() {
    var a = road(2);
    var h = new NetworkHistory();
    var before = input(a);
    var after = input(a.withPaint(a.paint().withLaneColor(0, 5)));
    h.record(before, after);
    assertThrows(
        IllegalArgumentException.class,
        () -> h.preview(input(a.withPaint(a.paint().withLaneColor(0, 11))), true));
  }

  @Test
  void axeRotationKeepsParentPositionsAndElevation() {
    var a = road(2);
    var changed =
        NetworkOperations.rotateAnchor(input(a), a.points().getFirst().anchor(), 15)
            .roads()
            .get(a.id());
    assertEquals(
        a.points().stream().map(RoadControlPoint::position).toList(),
        changed.points().stream().map(RoadControlPoint::position).toList());
    assertEquals(15, changed.points().getFirst().yaw());
    assertNotEquals(a.at(0, .25), changed.at(0, .25));
  }

  @Test
  void verticalRailFacesAndCollisionDoNotSurviveAcrossAnOpenJunction() {
    var f = new CosmeticUpdateTest().junction();
    var m =
        new RoadModule(
            UUID.randomUUID(),
            "guardrail",
            List.of(f.a().id()),
            Map.of("side", "LEFT", "decorStyle", "STEEL"));
    var mesh =
        ModuleMeshBuilder.build(
            m,
            f.a(),
            f.n().geometry.forRoad(f.a().id()),
            List.of(m),
            Map.of(f.a().id(), f.a(), f.b().id(), f.b()));
    assertFalse(mesh.quads().isEmpty());
    double center = .5 + f.a().settings().width() / 2 - .1;
    for (double x : new double[] {center - .12, center + .12}) {
      assertFalse(
          mesh.collision().stream()
              .anyMatch(
                  b ->
                      x >= b.x0() - 1e-5
                          && x <= b.x1() + 1e-5
                          && 64.8 >= b.y0()
                          && 64.8 <= b.y1()
                          && .5 >= b.z0()
                          && .5 <= b.z1()),
          "Phantom vertical rail collision across road mouth");
      assertFalse(
          mesh.quads().stream()
              .anyMatch(
                  q -> {
                    var vs = List.of(q.a(), q.b(), q.c(), q.d());
                    return vs.stream().mapToDouble(V3::x).min().orElse(0) <= x + 1e-5
                        && vs.stream().mapToDouble(V3::x).max().orElse(0) >= x - 1e-5
                        && vs.stream().mapToDouble(V3::z).min().orElse(0) < .5
                        && vs.stream().mapToDouble(V3::z).max().orElse(0) > .5
                        && vs.stream().mapToDouble(V3::y).min().orElse(0) < 64.8
                        && vs.stream().mapToDouble(V3::y).max().orElse(0) > 64.8;
                  }),
          "A visible rail face survived across the crossing");
    }
  }
}
