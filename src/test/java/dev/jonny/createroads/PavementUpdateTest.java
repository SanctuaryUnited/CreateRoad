package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.paint.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class PavementUpdateTest {
  static RoadSpline road(int a, int b, int side) {
    var settings = RoadSettings.defaults().withProfile(1, b, 64).withTransitionSide(side);
    settings =
        new RoadSettings(
            a,
            3.5,
            1,
            settings.surface(),
            true,
            true,
            1,
            15,
            1,
            0,
            50,
            settings.junctionMarkings(),
            settings.trafficSide(),
            1,
            b,
            64,
            -1,
            side);
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        List.of(
            new RoadControlPoint(new V3(.5, 64, .5), 0),
            new RoadControlPoint(new V3(.5, 68, 96.5), 0)),
        settings,
        List.of());
  }

  @ParameterizedTest
  @CsvSource({
    "2,3,1", "2,3,-1", "3,2,1", "3,2,-1", "2,4,1", "2,4,-1", "4,2,1", "4,6,1", "6,4,-1", "2,5,1",
    "2,5,-1", "5,2,1", "3,5,-1", "1,10,1"
  })
  void transitionsHaveCompleteDisjointLaneSlotsAndPreserveAnchors(int a, int b, int side) {
    var r = road(a, b, side);
    var p = new RoadPath(r);
    for (double d = 0; d <= p.length; d += p.length / 20) {
      var s = p.at(d);
      double width = 0;
      for (int lane = 0; lane < r.settings().maxLanes(); lane++) {
        double w = p.laneWidth(lane, s);
        assertTrue(w >= -1e-8 && w <= 3.500001);
        width += w;
        assertEquals(p.boundary(lane + 1, s) - p.boundary(lane, s), w, 1e-7);
      }
      assertEquals(p.laneCount(s) * 3.5, width, 1e-6);
    }
    assertEquals(a, p.laneCount(p.at(0)), 1e-8);
    assertEquals(b, p.laneCount(p.at(p.length)), 1e-8);
    assertEquals(new V3(.5, 64, .5), r.at(0, 0));
    assertEquals(new V3(.5, 68, 96.5), r.at(0, 1));
    assertEquals(r, RoadCodec.road(RoadCodec.road(r)));
  }

  @Test
  void oddSideChoosesTheVanishingExteriorSlotAndEvenDifferencesAreSymmetric() {
    var one = road(1, 2, 1);
    one =
        new RoadSpline(
            one.id(),
            one.owner(),
            one.revision(),
            one.points(),
            one.settings().withProfile(0, 2, 64),
            one.junctions());
    assertEquals(1, one.laneDirection(0));
    assertEquals(-1, one.laneDirection(1));

    var left = new RoadPath(road(2, 3, 1));
    var right = new RoadPath(road(2, 3, -1));
    assertEquals(0, left.laneWidth(2, left.at(0)), 1e-7);
    assertEquals(3.5, left.laneWidth(0, left.at(0)), 1e-7);
    assertEquals(0, right.laneWidth(0, right.at(0)), 1e-7);
    assertEquals(3.5, right.laneWidth(2, right.at(0)), 1e-7);
    for (int lane = 0; lane < 4; lane++) {
      var a = new RoadPath(road(2, 4, 1));
      var b = new RoadPath(road(2, 4, -1));
      assertEquals(a.laneOffset(lane, a.at(40)), b.laneOffset(lane, b.at(40)), 1e-6);
    }
  }

  @Test
  void transitionsCannotSilentlyMoveExistingChildBranches() {
    var before = road(2, 2, 0);
    var left =
        new RoadSpline(
            before.id(),
            before.owner(),
            before.revision(),
            before.points(),
            road(2, 3, 1).settings(),
            before.junctions());
    var right =
        new RoadSpline(
            before.id(),
            before.owner(),
            before.revision(),
            before.points(),
            road(2, 3, -1).settings(),
            before.junctions());
    assertTrue(LaneTransitions.keepsChild(before, left, 0, 0, 0));
    assertFalse(LaneTransitions.keepsChild(before, right, 0, 0, 0));
    assertFalse(LaneTransitions.keepsChild(before, right, 1, 0, 0));
  }

  @Test
  void childPortsFollowActualOpenSlotsOnBothSidesOfTheTaper() {
    var r = road(2, 3, -1);
    assertThrows(IllegalArgumentException.class, () -> RoadConnections.lanePoint(r, 0, 0, 0));
    assertDoesNotThrow(() -> RoadConnections.lanePoint(r, 2, 0, 0));
    assertFalse(r.group().children().get(0).open(0, 0));
    assertTrue(r.group().children().get(2).open(0, 0));
    assertDoesNotThrow(() -> RoadConnections.lanePoint(r, 0, 0, 1));
    var left = road(2, 3, 1);
    assertThrows(IllegalArgumentException.class, () -> RoadConnections.lanePoint(left, 2, 0, 0));
    assertDoesNotThrow(() -> RoadConnections.lanePoint(left, 0, 0, 0));
  }

  @Test
  void oldSettingsKeepTheirLegacyTaperAndNewSideSurvivesClones() {
    var s = road(2, 3, 1).settings();
    var tag = RoadCodec.settings(s);
    tag.remove("transitionSide");
    assertEquals(0, RoadCodec.settings(tag).transitionSide());
    assertEquals(1, s.withTrafficSide(RoadSettings.TrafficSide.LEFT).transitionSide());
    assertEquals(1, s.withForwardLanes(1).transitionSide());
    assertEquals(1, s.withProfile(1, 4, 48).transitionSide());
    var shortRoad =
        new RoadSpline(
            UUID.randomUUID(),
            UUID.randomUUID(),
            1,
            List.of(
                new RoadControlPoint(new V3(0, 64, 0), 0),
                new RoadControlPoint(new V3(0, 64, 4), 0)),
            s,
            List.of());
    assertFalse(LaneTransitions.problem(shortRoad).isBlank());
  }

  @Test
  void partialLaneColorsCutAtExactStationsAndNeverTouchTheNeighbour() {
    var r = road(2, 2, 0);
    var path = new RoadPath(r);
    var c = new RoadArtwork.Coat(UUID.randomUUID(), 0, .25, .5, 14);
    r = r.withPaint(r.paint().withArtwork(RoadArtwork.EMPTY.withCoat(c)));
    double min = Double.POSITIVE_INFINITY, max = -min;
    for (var q :
        RoadMeshBuilder.surface(r, .7, List.of()).stream()
            .flatMap(s -> s.quads().stream())
            .toList()) {
      if (q.color() != RoadPaint.color(14)) continue;
      for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
        var sample = path.closest(v);
        min = Math.min(min, sample.distance());
        max = Math.max(max, sample.distance());
        assertTrue(
            v.sub(sample.position()).dot(sample.right()) <= 1e-6, "Paint may not enter lane 2");
      }
    }
    assertEquals(path.length * .25, min, .01);
    assertEquals(path.length * .5, max, .01);
    assertEquals(
        dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
            dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT),
        r.paint()
            .laneColor(
                1,
                dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                    dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT),
                .3));
  }

  @Test
  void coloredJunctionsUseOnlyExactInputColorsAndNeutralAsphalt() {
    var main = VisualJoinRegressionTest.road(new V3(.5, 64, -31.5), 0, new V3(.5, 64, 32.5), 0);
    var at = main.at(0, .5);
    var branch = VisualJoinRegressionTest.road(at, 45, at.add(Snapping.direction(45).mul(32)), 45);
    main =
        main.withPaint(
            main.paint()
                .withArtwork(
                    RoadArtwork.EMPTY
                        .withCoat(new RoadArtwork.Coat(UUID.randomUUID(), 0, 0, 1, 14))
                        .withCoat(new RoadArtwork.Coat(UUID.randomUUID(), 1, 0, 1, 11))));
    var patches =
        JunctionMeshBuilder.build(
            Map.of(main.id(), main, branch.id(), branch),
            List.of(VisualJoinRegressionTest.node(at, main, .5, branch, 0)),
            List.of());
    var allowed =
        Set.of(
            RoadPaint.color(14),
            RoadPaint.color(11),
            dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT),
            0xff55534f);
    var colors = new HashSet<Integer>();
    patches.forEach(p -> p.deck().forEach(q -> colors.add(q.color())));
    assertTrue(allowed.containsAll(colors), "No weighted RGB colors in shared deck: " + colors);
    assertTrue(colors.contains(RoadPaint.color(14)));
    assertTrue(colors.contains(RoadPaint.color(11)));
  }

  @ParameterizedTest
  @EnumSource(RoadArtwork.Symbol.class)
  void eachNewSymbolHasAnActualVisibleMeshAndUpwardFaces(RoadArtwork.Symbol symbol) {
    var r = road(2, 2, 0);
    var d =
        new RoadArtwork.Decal(
            UUID.randomUUID(),
            symbol,
            0,
            .5,
            1,
            0,
            0,
            0,
            .2,
            false,
            symbol == RoadArtwork.Symbol.NUMBER ? "2026" : "止まれ");
    r = r.withPaint(r.paint().withArtwork(RoadArtwork.EMPTY.withDecal(d)));
    var faces = ArtworkMesh.build(r, List.of());
    assertFalse(faces.isEmpty(), symbol.name());
    assertTrue(faces.stream().allMatch(q -> q.normal().y() > 0));
    assertTrue(
        faces.stream()
            .flatMap(q -> List.of(q.a(), q.b(), q.c(), q.d()).stream())
            .allMatch(V3::finite));
  }

  @ParameterizedTest
  @EnumSource(RoadArtwork.CrossingStyle.class)
  void crosswalksAndStopLinesAreEditableAndHaveDistinctStyles(RoadArtwork.CrossingStyle style) {
    var r = road(2, 2, 0);
    var crossing =
        new RoadArtwork.Crossing(
            UUID.randomUUID(), style, .5, 0, 1, 3, .6, .6, 0, 0, true, 2, false);
    var art = RoadArtwork.EMPTY.withCrossing(crossing);
    r = r.withPaint(r.paint().withArtwork(art));
    assertFalse(ArtworkMesh.build(r, List.of()).isEmpty());
    assertEquals(r, RoadCodec.road(RoadCodec.road(r)));
    assertEquals(RoadArtwork.EMPTY, art.without(crossing.id()));
    var other =
        r.withPaint(
            r.paint()
                .withArtwork(
                    RoadArtwork.EMPTY.withCrossing(
                        new RoadArtwork.Crossing(
                            crossing.id(), style, .6, 0, 0, 4, .4, .8, 15, 4, false, 3, true))));
    assertNotEquals(ArtworkMesh.build(r, List.of()), ArtworkMesh.build(other, List.of()));
  }

  @Test
  void crossingPaintClearsUnderlyingMedianWithoutRemovingAsphalt() {
    var r = road(2, 2, 0);
    var path = new RoadPath(r);
    var c =
        new RoadArtwork.Crossing(
            UUID.randomUUID(),
            RoadArtwork.CrossingStyle.CONTINENTAL,
            .5,
            0,
            1,
            4,
            .6,
            .6,
            0,
            0,
            true,
            2,
            false);
    var marked = r.withPaint(r.paint().withArtwork(RoadArtwork.EMPTY.withCrossing(c)));
    var before = BoundaryMeshBuilder.build(r, List.of(1));
    var after = BoundaryMeshBuilder.build(marked, List.of(1));
    assertTrue(after.size() < before.size());
    for (var q : after) {
      double at = path.closest(q.a().add(q.b()).add(q.c()).add(q.d()).mul(.25)).distance();
      assertTrue(
          Math.abs(at - path.length * .5) > 1.99,
          "Median must not run through crossing bars or their gaps");
    }
    assertEquals(
        RoadMeshBuilder.surface(r, .5, List.of()), RoadMeshBuilder.surface(marked, .5, List.of()));
    assertTrue(RoadMeshBuilder.sameSurface(r, marked));
    assertTrue(
        RoadMeshBuilder.paintLayer(marked, List.of()).stream()
            .flatMap(s -> s.quads().stream())
            .anyMatch(q -> q.color() == RoadPaint.color(0)),
        "Crossing belongs in the independently invalidated paint cache");
  }

  @Test
  void stopBarsRespectTheSelectedApproachTrafficDirection() {
    var r = road(2, 2, 0);
    r =
        new RoadSpline(
            r.id(),
            r.owner(),
            r.revision(),
            r.points(),
            r.settings().withProfile(0, 2, 64),
            r.junctions());
    var c =
        new RoadArtwork.Crossing(
            UUID.randomUUID(),
            RoadArtwork.CrossingStyle.CONTINENTAL,
            .5,
            0,
            1,
            3,
            .6,
            .6,
            0,
            0,
            true,
            2,
            false);
    r = r.withPaint(r.paint().withArtwork(RoadArtwork.EMPTY.withCrossing(c)));
    var path = new RoadPath(r);
    int bars = 0;
    double stop = path.length * .5 - 1.5 - 2;
    for (var q : ArtworkMesh.build(r, List.of())) {
      var mid = q.a().add(q.b()).add(q.c()).add(q.d()).mul(.25);
      var sample = path.closest(mid);
      if (Math.abs(sample.distance() - stop) > .25) continue;
      bars++;
      for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
        assertTrue(
            v.sub(path.closest(v).position()).dot(sample.right()) <= 1e-5,
            "Stop bar may not block the opposite traffic lane");
    }
    assertTrue(bars > 0);
  }

  @Test
  void copiedExactColorsRoundTripAndWholeRepaintsDiscardCoveredCoatsOnly() {
    var a =
        RoadArtwork.EMPTY.withCoat(new RoadArtwork.Coat(UUID.randomUUID(), 0, .2, .8, 7, 0x334455));
    a = a.withCoat(new RoadArtwork.Coat(UUID.randomUUID(), 1, 0, 1, 3));
    var p = RoadPaint.defaults().withArtwork(a);
    assertEquals(
        0xff334455,
        p.laneColor(
            0,
            dev.jonny.createroads.road.RoadMeshBuilder.surfaceColor(
                dev.jonny.createroads.road.RoadSettings.Surface.ASPHALT),
            .5));
    assertEquals(p, RoadCodec.paint(RoadCodec.paint(p)));
    a = a.withCoat(new RoadArtwork.Coat(UUID.randomUUID(), 0, 0, 1, 14));
    assertEquals(2, a.coats().size());
    assertEquals(1, a.coats().stream().filter(c -> c.lane() == 1).count());
  }

  @Test
  void newArtworkSurvivesEveryPaintCloneButOldStickersStayRetired() {
    var r = road(2, 2, 0);
    var art =
        RoadArtwork.EMPTY.withDecal(
            new RoadArtwork.Decal(
                UUID.randomUUID(),
                RoadArtwork.Symbol.NUMBER,
                0,
                .5,
                1,
                0,
                0,
                0,
                .2,
                false,
                "2026"));
    var p = r.paint().withArtwork(art);
    assertEquals(art, p.withBoundaries(Map.of()).artwork());
    assertEquals(art, p.withLaneColor(1, 3).artwork());
    assertEquals(art, p.withShoulder(1, 4).artwork());
    assertEquals(art, p.withStyle(1, 2, 3, .8, RoadPaint.Stripe.SOLID, true, true).artwork());
    var tag = RoadCodec.paint(p);
    tag.putString("stencils", "malformed retired payload");
    assertTrue(RoadCodec.paint(tag).stencils().isEmpty());
    assertEquals(art, RoadCodec.paint(tag).artwork());
    tag.remove("artworkV1");
    assertEquals(RoadArtwork.EMPTY, RoadCodec.paint(tag).artwork());
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new RoadArtwork.Decal(
                UUID.randomUUID(),
                RoadArtwork.Symbol.NUMBER,
                0,
                .5,
                1,
                0,
                0,
                0,
                .2,
                false,
                "25 →"));
    assertTrue(PavementAtlas.supports("止まれ 徐行 入口 出口。、"));
    String missing = new String(Character.toChars(0x10ffff));
    assertFalse(PavementAtlas.supports(missing));
    assertFalse(
        PavementAtlas.shape(RoadArtwork.Symbol.TEXT, missing, .2).isEmpty(),
        "Imported missing glyphs use a visible fallback instead of dropping the whole paint layer");
  }
}
