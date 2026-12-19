package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class DecorationJoinTest {
  @Test
  void onlyMatchingAuthoredStylesGenerateRoundedConnectors() {
    var f = new CosmeticUpdateTest().junction();
    var a =
        new RoadModule(
            new UUID(0, 1),
            "guardrail",
            List.of(f.a().id()),
            Map.of("decorStyle", "STEEL", "color", "12000123"));
    var b = new RoadModule(new UUID(0, 2), "guardrail", List.of(f.b().id()), a.parameters());
    var mismatch =
        new RoadModule(b.id(), b.type(), b.roads(), Map.of("decorStyle", "STEEL", "color", "1"));
    var roads = Map.of(f.a().id(), f.a(), f.b().id(), f.b());
    var patches = f.n().geometry.forRoad(f.a().id());
    var joined = ModuleMeshBuilder.build(a, f.a(), patches, List.of(a, b), roads);
    var separate = ModuleMeshBuilder.build(a, f.a(), patches, List.of(a, mismatch), roads);
    assertTrue(
        joined.quads().size() > separate.quads().size(),
        "Matching rails need an actual rounded exterior connector");
    var unrelated = ModuleMeshBuilder.build(a, f.a(), List.of(), List.of(a, b), roads);
    assertEquals(
        ModuleMeshBuilder.build(a, f.a()).quads(),
        unrelated.quads(),
        "Proximity alone must not connect decorations");
  }

  @Test
  void overpassDoesNotGrowOntoAnUndecoratedRoad() {
    var f = new CosmeticUpdateTest().junction();
    var deck = new RoadModule(UUID.randomUUID(), "overpass", List.of(f.a().id()), Map.of());
    var actual =
        ModuleMeshBuilder.build(
            deck,
            f.a(),
            f.n().geometry.forRoad(f.a().id()),
            List.of(deck),
            Map.of(f.a().id(), f.a(), f.b().id(), f.b()));
    assertEquals(ModuleMeshBuilder.build(deck, f.a()).quads(), actual.quads());
  }

  @Test
  void matchingMeansEffectiveStyleNotGallerySpanOrIdentity() {
    var road = UUID.randomUUID();
    var a =
        new RoadModule(
            UUID.randomUUID(), "guardrail", List.of(road), Map.of("decorStyle", "STEEL"));
    var b =
        new RoadModule(
            UUID.randomUUID(),
            "guardrail",
            List.of(UUID.randomUUID()),
            Map.of(
                "decorStyle",
                "STEEL",
                "gallery",
                "true",
                "side",
                "LEFT",
                "from",
                "0.1",
                "to",
                "0.5"));
    assertTrue(a.sameStyle(b));
    assertFalse(a.sameStyle(new RoadModule(b.id(), "barrier", b.roads(), b.parameters())));
  }

  @Test
  void newRoadsideTypesGenerateBankedLeftEdgeMeshesAndCollision() {
    var f = new RampDecorationTest().fixture(false, true);
    var r = f.parent();
    var path = new RoadPath(r);
    for (String type : List.of("fence", "sidewalk", "curb", "road_sign")) {
      var m = new RoadModule(UUID.randomUUID(), type, List.of(r.id()), Map.of("side", "LEFT"));
      m.validate();
      var mesh = ModuleMeshBuilder.build(m, r);
      assertFalse(mesh.quads().isEmpty(), type);
      assertFalse(mesh.collision().isEmpty(), type);
      for (var q : mesh.quads())
        for (var p : List.of(q.a(), q.b(), q.c(), q.d())) {
          var sample = path.closest(p);
          assertTrue(
              p.sub(sample.position()).dot(sample.right()) > 0,
              "Left-only decor moved onto the right edge");
          assertTrue(
              p.y() >= sample.position().y() - 2 && p.y() <= sample.position().y() + 5,
              "Decoration lost spline elevation");
        }
    }
  }

  @Test
  void fullOverpassCoverageReusesTheExactCachedJunctionFootprint() {
    var f = new CosmeticUpdateTest().junction();
    var patch = f.n().geometry.forRoad(f.a().id()).getFirst();
    var modules =
        List.of(
            new RoadModule(UUID.randomUUID(), "overpass", List.of(f.a().id()), Map.of()),
            new RoadModule(UUID.randomUUID(), "overpass", List.of(f.b().id()), Map.of()));
    assertEquals(patch.roof(-.45), patch.roof(-.45, modules));
  }

  @Test
  void cachedJunctionHeightStaysCorrectAcrossConcurrentQueries() {
    var f = new CosmeticUpdateTest().junction();
    var patch = f.n().geometry.forRoad(f.a().id()).getFirst();
    java.util.stream.IntStream.range(0, 2000)
        .parallel()
        .forEach(
            i -> {
              double x = (i % 40) * .2 - 4, z = (i / 40) * .2 - 4;
              assertEquals(64 + RoadMeshBuilder.SURFACE_OFFSET, patch.height(x, z), 1e-8);
            });
  }

  @Test
  void equalStartWidthsDoNotHideDifferentTaperedShoulders() {
    var a =
        new RoadSettings(2, 3.5, 2, RoadSettings.Surface.ASPHALT, true, true, 1, 15, 1, 0, 50)
            .withProfile(1, 4, 32);
    var b =
        new RoadSettings(3, 3.5, .25, RoadSettings.Surface.ASPHALT, true, true, 1, 15, 1, 0, 50)
            .withProfile(1, 4, 32);
    assertEquals(a.width(), b.width());
    assertNotEquals(a.widthAt(100, 100), b.widthAt(100, 100));
    assertFalse(a.sameDimensions(b));
  }

  @Test
  void materialShortcutRetainsMixedJunctionColors() {
    var f = new CosmeticUpdateTest().junction();
    var a =
        f.a()
            .withPaint(
                f.a().paint().withStyle(14, -1, -1, .65, RoadPaint.Stripe.DEFAULT, true, true));
    var b =
        f.b()
            .withPaint(
                f.b().paint().withStyle(11, -1, -1, .65, RoadPaint.Stripe.DEFAULT, true, true));
    var patches =
        JunctionMeshBuilder.build(Map.of(a.id(), a, b.id(), b), f.n().junctions(), List.of());
    assertTrue(
        patches.getFirst().deck().stream().map(RoadMeshBuilder.Quad::color).distinct().count() > 2);
  }

  @Test
  void legacyGalleryArrowsPreserveIndependentEdgeStyles() {
    var r = new FourToolTest().road(2);
    var both =
        new RoadModule(
            UUID.randomUUID(),
            "guardrail",
            List.of(r.id()),
            Map.of("side", "BOTH", "decorStyle", "STEEL"));
    var draft = new AttachmentDraft(r.id(), List.of(both));
    draft.edgeParameter("guardrail", true, "decorStyle", "SOLID");
    var right = draft.edge("guardrail", false);
    assertTrue(draft.side("guardrail", null, true));
    assertTrue(draft.side("guardrail", null, false));
    draft.toggle("guardrail", null, true);
    assertNull(draft.edge("guardrail", true));
    assertEquals(right, draft.edge("guardrail", false));
  }
}
