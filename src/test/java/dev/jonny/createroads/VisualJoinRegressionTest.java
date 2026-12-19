package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.overlayng.*;

class VisualJoinRegressionTest {
  static RoadSpline road(V3 a, double yawA, V3 b, double yawB) {
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        List.of(new RoadControlPoint(a, yawA), new RoadControlPoint(b, yawB)),
        RoadSettings.defaults(),
        List.of());
  }

  static RoadJunction node(V3 at, RoadSpline a, double ta, RoadSpline b, double tb) {
    return new RoadJunction(
        UUID.randomUUID(),
        at,
        List.of(
            new RoadJunction.Attachment(a.id(), 0, ta), new RoadJunction.Attachment(b.id(), 0, tb)),
        "ANCHOR",
        Set.of(),
        "");
  }

  @ParameterizedTest
  @ValueSource(ints = {15, 90, 345})
  void throughPaintSurvivesMergeButClearsARealIntersection(int yaw) {
    var main = road(new V3(.5,64,-31.5),0,new V3(.5,64,32.5),0);
    int boundary = main.settings().medianBoundary();
    int tint = 0x32bb65;
    main = main.withPaint(main.paint().withBoundaries(Map.of(boundary,
        new RoadPaint.Boundary(RoadPaint.Pattern.DASHED,tint,.14,1.4,1.1,.14,false,true))));
    var at = main.at(0,.5);
    var branch = road(at,yaw,at.add(Snapping.direction(yaw).mul(36)),yaw);
    var join = node(at,main,.5,branch,0).withLaneGuides(false);
    var patches = JunctionMeshBuilder.build(Map.of(main.id(),main,branch.id(),branch),
        List.of(join),List.of());
    var rendered = new ArrayList<RoadMeshBuilder.Quad>();
    RoadMeshBuilder.paintLayer(main,patches).forEach(section -> rendered.addAll(section.quads()));
    patches.forEach(patch -> rendered.addAll(patch.quads()));
    var expected = StripeJoinTest.area(RoadMeshBuilder.markings(main,1),0xff000000 | tint);
    var actual = StripeJoinTest.area(rendered,0xff000000 | tint);
    if (yaw == 90) {
      var crossing = StripeJoinTest.GF.toGeometry(new Envelope(.2,.8,-2,3));
      assertEquals(0,OverlayNGRobust.overlay(actual,crossing,OverlayNG.INTERSECTION).getArea(),1e-5);
    } else {
      assertEquals(0,OverlayNGRobust.overlay(expected,actual,OverlayNG.SYMDIFFERENCE).getArea(),
          1e-5,"A merge keeps the authored dash phase and full stripe length");
      assertTrue(patches.stream().allMatch(patch -> patch.approaches().isEmpty()),
          "A shallow merge does not create stop lines or crosswalks");
    }
  }

  @Test
  void shortBranchDoesNotReceiveATransverseWhiteEndCap() {
    var main = road(new V3(.5, 64, -31.5), 0, new V3(.5, 64, 32.5), 0);
    var child = road(new V3(.5, 64, .5), 270, new V3(8.5, 64, .5), 270);
    var patches =
        JunctionMeshBuilder.build(
            Map.of(main.id(), main, child.id(), child),
            List.of(node(child.at(0, 0), main, .5, child, 0)),
            List.of());
    var paint =
        StripeJoinTest.area(patches.stream().flatMap(p -> p.quads().stream()).toList(), 0xffeeeedd);
    var probe = StripeJoinTest.GF.toGeometry(new Envelope(8.34, 8.42, .2, .8));
    assertEquals(
        0,
        OverlayNGRobust.overlay(paint, probe, OverlayNG.INTERSECTION).getArea(),
        1e-7,
        "An open road end must not receive an automatic white cap");
  }

  @ParameterizedTest
  @ValueSource(ints = {15, 45, 90, 225, 270, 315})
  void defaultShoulderDoesNotBecomeAWideBulb(int yaw) {
    var main = road(new V3(.5, 64, -31.5), 0, new V3(.5, 64, 32.5), 0);
    var at = main.at(0, .5);
    var branch =
        road(at, yaw, at.add(dev.jonny.createroads.math.Snapping.direction(yaw).mul(32)), yaw);
    var p =
        JunctionMeshBuilder.build(
                Map.of(main.id(), main, branch.id(), branch),
                List.of(node(at, main, .5, branch, 0)),
                List.of())
            .getFirst();
    var deck =
        StripeJoinTest.area(
            p.deck(),
            dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT));
    var shoulder = StripeJoinTest.area(p.quads(), 0xff55534f);
    double excess =
        OverlayNGRobust.overlay(shoulder, deck.buffer(-1.05), OverlayNG.INTERSECTION).getArea();
    assertEquals(
        0, excess, 1e-5, "One-block shoulders must stay within their configured exterior strip");
  }

  @Test
  void stackedCrossingConnectedByARampElsewhereKeepsTwoDecks() {
    var lower = road(new V3(-63.5, 64, .5), 270, new V3(64.5, 64, .5), 270);
    var upper = road(new V3(.5, 72, -63.5), 0, new V3(.5, 72, 64.5), 0);
    var ramp = road(lower.at(0, .375), 270, upper.at(0, .375), 0);
    var roads = Map.of(lower.id(), lower, upper.id(), upper, ramp.id(), ramp);
    var nodes =
        List.of(
            node(ramp.at(0, 0), lower, .375, ramp, 0), node(ramp.at(0, 1), upper, .375, ramp, 1));
    var patches = JunctionMeshBuilder.build(roads, nodes, List.of());
    assertEquals(2, patches.size(), "Different-height junctions cannot become one planar patch");
    var low =
        patches.stream().filter(p -> p.roads().contains(lower.id())).findFirst().orElseThrow();
    var high =
        patches.stream().filter(p -> p.roads().contains(upper.id())).findFirst().orElseThrow();
    assertEquals(64.0625, JunctionMeshTest.topAt(low.deck(), .5, .5), 1e-5);
    assertEquals(72.0625, JunctionMeshTest.topAt(high.deck(), .5, .5), 1e-5);
    assertEquals(lower.points(), roads.get(lower.id()).points());
    assertEquals(upper.points(), roads.get(upper.id()).points());
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void narrowChildJoinNeverLeavesAShoulderStripInTheParentLanes(boolean childFirst) {
    var main =
        PhaseOneAnchorTest.road(
            PhaseOneAnchorTest.point(.5, -64.5, UUID.randomUUID(), 0),
            PhaseOneAnchorTest.point(.5, .5, UUID.randomUUID(), 0));
    var settings =
        new RoadSettings(
                1,
                3.5,
                1,
                RoadSettings.Surface.ASPHALT,
                true,
                true,
                1,
                15,
                1,
                0,
                50,
                new RoadMarkings(false, false, false),
                RoadSettings.TrafficSide.RIGHT)
            .withProfile(1, 1, 32);
    var child = dev.jonny.createroads.anchor.AnchorConnections.child(main, 1, 0, 1, settings);
    var parent =
        dev.jonny.createroads.anchor.AnchorConnections.parent(
            PhaseOneAnchorTest.point(-20.5, 40.5, UUID.randomUUID(), 135));
    var a = childFirst ? child : parent;
    var b = childFirst ? parent : child;
    var branch =
        new RoadSpline(
            UUID.randomUUID(),
            main.owner(),
            0,
            dev.jonny.createroads.anchor.AnchorConnections.points(a, b),
            settings,
            List.of());
    var plan =
        RoadConnections.plan(
            branch,
            null,
            Map.of(main.id(), main),
            List.of(),
            dev.jonny.createroads.anchor.AnchorConnections.requests(a, b, List.of(main)));
    var patches = JunctionMeshBuilder.build(plan.roads(), plan.junctions(), List.of());
    var shoulders = StripeJoinTest.area(StripeJoinTest.mesh(plan.roads(), patches), 0xff55534f);
    var mainLanes =
        StripeJoinTest.area(
                RoadMeshBuilder.quads(main, .5),
                dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                    dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT))
            .buffer(-1.05);
    assertEquals(
        0, OverlayNGRobust.overlay(shoulders, mainLanes, OverlayNG.INTERSECTION).getArea(), 1e-6);
  }

  @Test
  void partitionCacheTracksTheOtherDeckAttachment() {
    var lower = road(new V3(-63.5, 64, .5), 270, new V3(64.5, 64, .5), 270);
    var upper = road(new V3(.5, 72, -63.5), 0, new V3(.5, 72, 64.5), 0);
    var ramp = road(lower.at(0, .375), 270, upper.at(0, .375), 0);
    var roads = Map.of(lower.id(), lower, upper.id(), upper, ramp.id(), ramp);
    var low = node(ramp.at(0, 0), lower, .375, ramp, 0);
    var high = node(ramp.at(0, 1), upper, .375, ramp, 1);
    var before = JunctionMeshBuilder.build(roads, List.of(low, high), List.of());
    var after = JunctionMeshBuilder.build(roads, List.of(low), before);
    var old = before.stream().filter(p -> p.id().equals(low.id())).findFirst().orElseThrow();
    assertNotSame(old, after.getFirst(), "Removing the other deck must invalidate its ramp limit");
    assertFalse(old.sameBoundary(after.getFirst()));
    assertSame(after.getFirst(), JunctionMeshBuilder.build(roads, List.of(low), after).getFirst());
  }

  @Test
  void neighbouringDeckPatchesDoNotDuplicateTheRampAtTheirPartition() {
    var lower = road(new V3(-63.5, 64, .5), 270, new V3(64.5, 64, .5), 270);
    var upper = road(new V3(.5, 72, -63.5), 0, new V3(.5, 72, 64.5), 0);
    var ramp = road(lower.at(0, .25), 270, upper.at(0, .25), 0);
    var roads = Map.of(lower.id(), lower, upper.id(), upper, ramp.id(), ramp);
    var nodes =
        List.of(node(ramp.at(0, 0), lower, .25, ramp, 0), node(ramp.at(0, 1), upper, .25, ramp, 1));
    var patches = JunctionMeshBuilder.build(roads, nodes, List.of());
    assertEquals(2, patches.size());
    var faces = new ArrayList<RoadMeshBuilder.Quad>();
    patches.forEach(p -> faces.addAll(p.deck()));
    roads
        .values()
        .forEach(
            r ->
                RoadMeshBuilder.surface(r, .5, patches)
                    .forEach(part -> faces.addAll(part.quads())));
    var middle = new RoadPath(ramp).at(new RoadPath(ramp).length / 2).position();
    var window =
        StripeJoinTest.GF.toGeometry(
            new Envelope(middle.x() - 2, middle.x() + 2, middle.z() - 2, middle.z() + 2));
    var polygons =
        faces.stream()
            .filter(
                q ->
                    q.color()
                        == dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                            dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT))
            .map(JunctionMeshTest::polygon)
            .map(p -> OverlayNGRobust.overlay(p, window, OverlayNG.INTERSECTION))
            // Window-edge contacts have no surface area; mixing their linework into this
            // area-only union invokes JTS's legacy mixed-dimensional overlay path.
            .filter(p -> p.getDimension() == 2 && !p.isEmpty())
            .toList();
    assertTrue(OverlayNGRobust.union(polygons).getArea() > 5, "Probe must cover the ramp seam");
    assertEquals(
        OverlayNGRobust.union(polygons).getArea(),
        polygons.stream().mapToDouble(Geometry::getArea).sum(),
        1e-5,
        "Both deck patches and the original ramp must publish only one asphalt layer");
  }
}
