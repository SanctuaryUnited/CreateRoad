package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.geom.util.GeometryFixer;
import org.locationtech.jts.operation.overlayng.*;

class StripeJoinTest {
  static final GeometryFactory GF = new GeometryFactory();
  static final int YELLOW = 0xffffc744;

  static RoadControlPoint point(double x, double y, double z, double yaw, double bank) {
    return new RoadControlPoint(new V3(x, y, z), yaw, bank, 0, 1, 12, UUID.randomUUID());
  }

  static RoadSpline road(RoadControlPoint a, RoadControlPoint b) {
    var paint = RoadPaint.defaults();
    paint = paint.withStyle(-1, -1, -1, .65, RoadPaint.Stripe.DOUBLE, true, true);
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        List.of(a, b),
        RoadSettings.defaults(),
        List.of(),
        paint);
  }

  static RoadJunction join(RoadSpline a, RoadSpline b, double bt) {
    return new RoadJunction(
        UUID.randomUUID(),
        a.at(0, 1),
        List.of(
            new RoadJunction.Attachment(a.id(), 0, 1), new RoadJunction.Attachment(b.id(), 0, bt)),
        "ANCHOR",
        Set.of(),
        "");
  }

  static List<RoadMeshBuilder.Quad> mesh(
      Map<UUID, RoadSpline> roads, List<JunctionMeshBuilder.Patch> patches) {
    var out = new ArrayList<RoadMeshBuilder.Quad>();
    for (var r : roads.values())
      RoadMeshBuilder.paintLayer(r, patches).forEach(s -> out.addAll(s.quads()));
    patches.forEach(p -> out.addAll(p.quads()));
    return out;
  }

  static Geometry area(Collection<RoadMeshBuilder.Quad> quads, int color) {
    var shapes = new ArrayList<Geometry>();
    for (var q : quads)
      if (q.color() == color) {
        var polygon =
            GF.createPolygon(new Coordinate[] {c(q.a()), c(q.b()), c(q.c()), c(q.d()), c(q.a())});
        shapes.add(GeometryFixer.fix(polygon));
      }
    return shapes.isEmpty() ? GF.createPolygon() : OverlayNGRobust.union(shapes, GF);
  }

  static Coordinate c(V3 p) {
    return new Coordinate(p.x(), p.z());
  }

  static void preservesPaint(
      Map<UUID, RoadSpline> roads, List<RoadJunction> junctions, V3 seam, int color) {
    var patches = JunctionMeshBuilder.build(roads, junctions, List.of());
    var expected =
        area(
            roads.values().stream().flatMap(r -> BoundaryMeshBuilder.build(r).stream()).toList(),
            color);
    var actual = area(mesh(roads, patches), color);
    var window =
        GF.toGeometry(new Envelope(seam.x() - 5, seam.x() + 5, seam.z() - 1, seam.z() + 1));
    var required = OverlayNGRobust.overlay(expected, window, OverlayNG.INTERSECTION).buffer(0);
    assertTrue(required.getArea() > .01, "Fixture must contain paint at the seam");
    var lost = OverlayNGRobust.overlay(required, actual.buffer(1e-6), OverlayNG.DIFFERENCE);
    assertEquals(0, lost.getArea(), 1e-5, "Connected section join must not erase stripe area");
  }

  @Test
  void doubleYellowConnectsAcrossStraightSharedAnchor() {
    var mid = point(.5, 64, .5, 0, 0);
    var a = road(point(.5, 64, -31.5, 0, 0), mid);
    var b = road(mid, point(.5, 64, 32.5, 0, 0));
    preservesPaint(Map.of(a.id(), a, b.id(), b), List.of(join(a, b, 0)), mid.position(), YELLOW);
  }

  @Test
  void curvedBankedSlopePreservesStripesAtSharedAnchor() {
    var mid = point(.5, 64, .5, 45, 6);
    var a = road(point(12.5, 60, -23.5, 0, 0), mid);
    var b = road(mid, point(-23.5, 70, 12.5, 90, 0));
    preservesPaint(Map.of(a.id(), a, b.id(), b), List.of(join(a, b, 0)), mid.position(), YELLOW);
  }

  @Test
  void reversedSectionKeepsBothYellowStripes() {
    var mid = point(.5, 64, .5, 0, 0);
    var a = road(point(.5, 64, -31.5, 0, 0), mid);
    var b = road(point(.5, 64, 32.5, 180, 0), point(.5, 64, .5, 180, 0));
    preservesPaint(Map.of(a.id(), a, b.id(), b), List.of(join(a, b, 1)), mid.position(), YELLOW);
  }

  @Test
  void explicitEdgeAndMedianColorsAndWidthsSurviveTheJoin() {
    var mid = point(.5, 64, .5, 0, 0);
    var a = road(point(.5, 64, -31.5, 0, 0), mid);
    var b = road(mid, point(.5, 64, 32.5, 0, 0));
    var styles =
        Map.of(
            -1,
                new RoadPaint.Boundary(
                    RoadPaint.Pattern.SOLID, 0x2255ff, .2, 3, 3, .3, false, true),
            -2,
                new RoadPaint.Boundary(
                    RoadPaint.Pattern.SOLID, 0xff3355, .15, 3, 3, .3, false, true),
            1,
                new RoadPaint.Boundary(
                    RoadPaint.Pattern.DOUBLE_SOLID, 0x22dd55, .18, 3, 3, .4, false, true));
    a = a.withPaint(a.paint().withBoundaries(styles));
    b = b.withPaint(b.paint().withBoundaries(styles));
    var roads = Map.of(a.id(), a, b.id(), b);
    var junctions = List.of(join(a, b, 0));
    for (int color : List.of(0xff2255ff, 0xffff3355, 0xff22dd55))
      preservesPaint(roads, junctions, mid.position(), color);
  }

  @Test
  void configuredDashesRetainTheirGapsInsteadOfReceivingASolidBridge() {
    var mid = point(.5, 64, .5, 0, 0);
    var a = road(point(.5, 64, -31.5, 0, 0), mid);
    var b = road(mid, point(.5, 64, 32.5, 0, 0));
    var dash =
        new RoadPaint.Boundary(RoadPaint.Pattern.DASHED, 0x3388ff, .2, 1, 4, .3, false, true);
    a = a.withPaint(a.paint().withBoundaries(Map.of(1, dash)));
    b = b.withPaint(b.paint().withBoundaries(Map.of(1, dash)));
    var roads = Map.of(a.id(), a, b.id(), b);
    var junctions = List.of(join(a, b, 0));
    preservesPaint(roads, junctions, mid.position(), 0xff3388ff);
    var output =
        area(mesh(roads, JunctionMeshBuilder.build(roads, junctions, List.of())), 0xff3388ff);
    assertFalse(
        output.covers(GF.createPoint(new Coordinate(.5, -.25))),
        "An intentional dash gap must remain unpainted");
  }

  @Test
  void continuationBesideRealIntersectionDoesNotLoseItsStripesInAClusteredPatch() {
    var mid = point(.5, 64, .5, 0, 0);
    var a = road(point(.5, 64, -31.5, 0, 0), mid);
    var b = road(mid, point(.5, 64, 64.5, 0, 0));
    var c = road(point(-31.5, 64, 22.5, 270, 0), point(32.5, 64, 22.5, 270, 0));
    var crossing =
        new RoadJunction(
            UUID.randomUUID(),
            new V3(.5, 64, 22.5),
            List.of(
                new RoadJunction.Attachment(b.id(), 0, 22d / 64),
                new RoadJunction.Attachment(c.id(), 0, .5)),
            "CROSSING",
            Set.of(),
            "");
    var roads = Map.of(a.id(), a, b.id(), b, c.id(), c);
    var junctions = List.of(join(a, b, 0), crossing);
    preservesPaint(roads, junctions, mid.position(), YELLOW);
    var patches = JunctionMeshBuilder.build(roads, junctions, List.of());
    assertEquals(1, patches.size(), "Fixture must exercise a shared patch cache");
    var output = area(mesh(roads, patches), YELLOW);
    assertFalse(
        output.covers(GF.createPoint(new Coordinate(.35, 22.5))),
        "A true crossing must still clear the solid median");
  }

  @Test
  void cosmeticRefreshReusesDeckAndKeepsTheStripeConnection() {
    var mid = point(.5, 64, .5, 0, 0);
    var a = road(point(.5, 64, -31.5, 0, 0), mid);
    var b = road(mid, point(.5, 64, 32.5, 0, 0));
    var junctions = List.of(join(a, b, 0));
    var roads = Map.of(a.id(), a, b.id(), b);
    var before = JunctionMeshBuilder.build(roads, junctions, List.of());
    a =
        a.withPaint(
            a.paint()
                .withBoundaries(
                    Map.of(
                        -1,
                        new RoadPaint.Boundary(
                            RoadPaint.Pattern.SOLID, 0x2255ff, .2, 3, 3, .3, false, true))));
    roads = Map.of(a.id(), a, b.id(), b);
    var after = JunctionMeshBuilder.build(roads, junctions, before);
    assertSame(
        before.getFirst().deck().getFirst(),
        after.getFirst().deck().getFirst(),
        "Cosmetic repaint must reuse physical pavement");
    assertTrue(
        area(mesh(roads, after), YELLOW).covers(GF.createPoint(new Coordinate(.35, .5))),
        "Cached paint core must retain connected median");
  }
}
