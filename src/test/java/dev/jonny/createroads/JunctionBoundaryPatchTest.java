package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.operation.overlayng.*;

class JunctionBoundaryPatchTest {
  @Test
  void replacementSurfaceConsumesAnArmFaceBeyondItsSampledRibbon() {
    var f = new CosmeticUpdateTest().junction();
    var patch = f.n().geometry.forRoad(f.a().id()).getFirst();
    var at = new RoadPath(f.a()).at(new RoadPath(f.a()).length / 2);
    double half = f.a().settings().width() / 2;
    var face =
        new RoadMeshBuilder.Quad(
            RoadMeshBuilder.edge(at, half - .03, 0),
            RoadMeshBuilder.edge(at, half + .03, 0),
            RoadMeshBuilder.edge(at, half + .03, 0).add(0, 0, .3),
            RoadMeshBuilder.edge(at, half - .03, 0).add(0, 0, .3),
            0xff55534f);
    assertTrue(patch.contains(face.a().x(), face.a().z()));
    assertTrue(
        JunctionMeshBuilder.trim(f.a(), face, List.of(patch)).isEmpty(),
        "A sampled arm boundary must not leave shoulder triangles over the replacement junction"
            + " surface");
  }

  @Test
  void matchingAsphaltColorsDoNotEraseTheSharedExteriorWhiteLine() {
    var f = new CosmeticUpdateTest().junction();
    var roads = Map.of(f.a().id(), f.a(), f.b().id(), f.b());
    var expected =
        StripeJoinTest.area(
            StripeJoinTest.mesh(
                roads, JunctionMeshBuilder.build(roads, f.n().junctions(), List.of())),
            0xffeeeedd);
    var colored = new HashMap<UUID, RoadSpline>();
    for (var road : roads.values()) {
      var paint = road.paint();
      for (int lane = 0; lane < road.settings().maxLanes(); lane++)
        paint = paint.withLaneColor(lane, 11);
      colored.put(road.id(), road.withPaint(paint));
    }
    var actual =
        StripeJoinTest.area(
            StripeJoinTest.mesh(
                colored, JunctionMeshBuilder.build(colored, f.n().junctions(), List.of())),
            0xffeeeedd);
    assertEquals(
        0,
        OverlayNGRobust.overlay(expected, actual, OverlayNG.SYMDIFFERENCE).getArea(),
        1e-5,
        "Matching lane colors may clear interior paint, never the shared exterior edge line");
  }

  @Test
  void junctionShoulderBandIsContinuousWhereThereAreNoOriginalDrivingLanes() {
    var f = new CosmeticUpdateTest().junction();
    var roads = Map.of(f.a().id(), f.a(), f.b().id(), f.b());
    var patches = JunctionMeshBuilder.build(roads, f.n().junctions(), List.of());
    var all = new ArrayList<RoadMeshBuilder.Quad>();
    var originals = new ArrayList<RoadMeshBuilder.Quad>();
    for (var road : roads.values()) {
      RoadMeshBuilder.build(road, .5, patches).forEach(section -> all.addAll(section.quads()));
      originals.addAll(RoadMeshBuilder.materialFaces(road));
    }
    patches.forEach(p -> all.addAll(p.quads()));
    var asphalt =
        StripeJoinTest.area(
            all,
            dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT));
    var shoulders = StripeJoinTest.area(all, 0xff55534f);
    var full = OverlayNGRobust.overlay(asphalt, shoulders, OverlayNG.UNION);
    var band =
        OverlayNGRobust.overlay(
            full, full.buffer(-f.a().settings().shoulder(), 8), OverlayNG.DIFFERENCE);
    band =
        OverlayNGRobust.overlay(
            band,
            StripeJoinTest.area(
                originals,
                dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                    dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT)),
            OverlayNG.DIFFERENCE);
    var center = f.n().junctions().iterator().next().position();
    var window =
        StripeJoinTest.GF.toGeometry(
            new org.locationtech.jts.geom.Envelope(
                center.x() - 7, center.x() + 7, center.z() - 7, center.z() + 7));
    band = OverlayNGRobust.overlay(band, window, OverlayNG.INTERSECTION);
    assertEquals(
        0,
        OverlayNGRobust.overlay(band, shoulders.buffer(1e-6), OverlayNG.DIFFERENCE).getArea(),
        1e-4,
        "An independently rounded lane footprint must not cut wedges out of the exterior shoulder"
            + " band");
  }

  @Test
  void splitAndRejoinedRoadsDoNotLeaveShoulderWedgesInTheDrivingSurface() {
    var main =
        new RoadSpline(
            UUID.randomUUID(),
            UUID.randomUUID(),
            1,
            List.of(
                new RoadControlPoint(new V3(0, 64, 0), 0),
                new RoadControlPoint(new V3(0, 64, 80), 0)),
            RoadSettings.defaults(),
            List.of());
    var branch =
        new RoadSpline(
            UUID.randomUUID(),
            main.owner(),
            1,
            List.of(
                new RoadControlPoint(new V3(0, 64, 0), 0),
                new RoadControlPoint(new V3(24, 64, 40), 0),
                new RoadControlPoint(new V3(0, 64, 80), 0)),
            RoadSettings.defaults(),
            List.of());
    var roads = Map.of(main.id(), main, branch.id(), branch);
    var nodes =
        List.of(
            new RoadJunction(
                UUID.randomUUID(),
                main.at(0, 0),
                List.of(
                    new RoadJunction.Attachment(main.id(), 0, 0),
                    new RoadJunction.Attachment(branch.id(), 0, 0)),
                "ANCHOR",
                Set.of(),
                ""),
            new RoadJunction(
                UUID.randomUUID(),
                main.at(0, 1),
                List.of(
                    new RoadJunction.Attachment(main.id(), 0, 1),
                    new RoadJunction.Attachment(branch.id(), 1, 1)),
                "ANCHOR",
                Set.of(),
                ""));
    var patches = JunctionMeshBuilder.build(roads, nodes, List.of());
    var all = new ArrayList<RoadMeshBuilder.Quad>();
    for (var road : roads.values())
      RoadMeshBuilder.build(road, .5, patches).forEach(section -> all.addAll(section.quads()));
    patches.forEach(p -> all.addAll(p.quads()));
    var asphalt =
        StripeJoinTest.area(
            all,
            dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT));
    var shoulders = StripeJoinTest.area(all, 0xff55534f);
    var footprint = OverlayNGRobust.overlay(asphalt, shoulders, OverlayNG.UNION);
    assertTrue(footprint.getArea() > 100, "Fixture needs real road surface");
    assertEquals(
        0,
        OverlayNGRobust.overlay(shoulders, footprint.buffer(-1.05), OverlayNG.INTERSECTION)
            .getArea(),
        1e-4,
        "Shoulders must remain in the one-block exterior band around the island and outer road"
            + " boundary");
  }

  @Test
  void explicitlySavingTheDefaultSolidEdgesDoesNotEraseJunctionCurves() {
    var fixture = new CosmeticUpdateTest().junction();
    var roads = Map.of(fixture.a().id(), fixture.a(), fixture.b().id(), fixture.b());
    var nodes = fixture.n().junctions();
    var expected =
        StripeJoinTest.area(
            StripeJoinTest.mesh(roads, JunctionMeshBuilder.build(roads, nodes, List.of())),
            0xffeeeedd);
    var customized = new HashMap<UUID, RoadSpline>();
    for (var road : roads.values())
      customized.put(
          road.id(),
          road.withPaint(
              road.paint()
                  .withBoundaries(
                      Map.of(
                          -1,
                          road.paint().boundary(-1, road.settings()),
                          -2,
                          road.paint().boundary(-2, road.settings())))));
    var actual =
        StripeJoinTest.area(
            StripeJoinTest.mesh(
                customized, JunctionMeshBuilder.build(customized, nodes, List.of())),
            0xffeeeedd);
    assertEquals(
        0,
        OverlayNGRobust.overlay(expected, actual, OverlayNG.SYMDIFFERENCE).getArea(),
        1e-5,
        "Saving identical solid edges must retain all curved junction boundary paint");
  }
}
