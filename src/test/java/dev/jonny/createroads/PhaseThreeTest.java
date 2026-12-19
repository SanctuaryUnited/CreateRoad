package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class PhaseThreeTest {
  @Test
  void nearlyCollinearParkingBranchesRemainStableAcrossJunctionOrderings() {
    for (int i = 0; i < 12; i++) {
      var origin = new V3(1000.5, 88, 1000.5);
      var a = new RoadControlPoint(origin, 0, 0, 0, 1, 12, UUID.randomUUID());
      var b = new RoadControlPoint(origin.add(0, 0, 40), 0, 0, 0, 1, 12, UUID.randomUUID());
      var lot =
          dev.jonny.createroads.parking.ParkingLot.create(
              UUID.randomUUID(),
              UUID.randomUUID(),
              a,
              b,
              new dev.jonny.createroads.parking.ParkingLot.Spec(18, 2.5, false));
      var parent = lot.aisle();
      var settings = RoadSettings.defaults();
      var start = dev.jonny.createroads.anchor.AnchorConnections.child(parent, 0, 1, 0, settings);
      var end =
          dev.jonny.createroads.anchor.AnchorConnections.parent(
              new RoadControlPoint(origin.add(-30, 0, 0), 90, 0, 0, 1, 12, UUID.randomUUID()));
      var branch =
          new RoadSpline(
              UUID.randomUUID(),
              parent.owner(),
              1,
              dev.jonny.createroads.anchor.AnchorConnections.points(start, end),
              settings,
              List.of());
      var plan =
          RoadConnections.plan(
              branch,
              null,
              Map.of(parent.id(), parent),
              List.of(),
              dev.jonny.createroads.anchor.AnchorConnections.requests(start, end, List.of(parent)));
      var n = new RoadNetwork();
      n.put(parent);
      n.put(lot.module());
      plan.roads().values().forEach(n::put);
      plan.junctions().forEach(n::put);
      assertDoesNotThrow(n::refreshGeometry);
    }
  }

  @Test
  void routeFollowsActualJunctionsAndPreservesSideWhenRoadDirectionReverses() {
    var f = new CosmeticUpdateTest().junction();
    var roads = Map.of(f.a().id(), f.a(), f.b().id(), f.b());
    var spans = DecorationRoute.find(roads, f.n().junctions(), f.a().id(), .1, f.b().id(), .9);
    assertEquals(2, spans.size());
    assertEquals(f.a().id(), spans.getFirst().road());
    assertEquals(f.b().id(), spans.getLast().road());
    assertThrows(
        IllegalArgumentException.class,
        () -> DecorationRoute.find(roads, List.of(), f.a().id(), .1, f.b().id(), .9));
    assertEquals("RIGHT", DecorationRoute.side("LEFT", true, false));
    assertEquals("BOTH", DecorationRoute.side("BOTH", true, false));
    var reverse = DecorationRoute.find(roads, f.n().junctions(), f.a().id(), .9, f.a().id(), .1);
    assertEquals(1, reverse.size());
    assertFalse(reverse.getFirst().forward());
  }

  private RoadSpline road() {
    return new CosmeticUpdateTest().road(false, 64, 2);
  }

  private RoadModule module(RoadSpline r, String type, Map<String, String> p) {
    return new RoadModule(UUID.randomUUID(), type, List.of(r.id()), p);
  }

  @Test
  void oneBlockAndTallLightsHaveThreeDistinctStylesAndRealCollision() {
    var r = road();
    var signatures = new HashSet<Integer>();
    for (var style : List.of("SINGLE_ARM", "DOUBLE_ARM", "CURVED")) {
      for (double h : new double[] {1, 32, 200}) {
        var m =
            module(
                r,
                "street_light",
                Map.of("height", Double.toString(h), "lightStyle", style, "side", "LEFT"));
        m.validate();
        var mesh = ModuleMeshBuilder.build(m, r);
        assertFalse(mesh.collision().isEmpty());
        assertFalse(mesh.emissive().isEmpty());
        assertTrue(
            mesh.quads().stream()
                .allMatch(
                    q -> q.a().finite() && q.b().finite() && q.c().finite() && q.d().finite()));
        assertTrue(mesh.collision().stream().anyMatch(b -> b.y1() > 64 + h - .5));
        assertTrue(signatures.add(mesh.quads().hashCode()));
      }
    }
    var single =
        ModuleMeshBuilder.build(module(r, "street_light", Map.of("lightStyle", "SINGLE_ARM")), r);
    var dual =
        ModuleMeshBuilder.build(module(r, "street_light", Map.of("lightStyle", "DOUBLE_ARM")), r);
    assertEquals(single.lights().size() * 2, dual.lights().size());
  }

  @Test
  void worldHeightRatherThanTwelveBlocksLimitsLampAndManualPier() {
    var r = road();
    var tall = module(r, "street_light", Map.of("height", "200"));
    assertDoesNotThrow(() -> RoadAttachments.validateWorld(tall, r, -64, 320));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            RoadAttachments.validateWorld(
                module(r, "street_light", Map.of("height", "260")), r, -64, 320));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            RoadAttachments.validateWorld(
                module(r, "overpass", Map.of("supportMode", "MANUAL", "supportLength", "200")),
                r,
                -64,
                320));
    assertDoesNotThrow(() -> new RoadModule.Pier(new V3(0, 0, 0), -64, 300, 1.1));
    assertThrows(
        IllegalArgumentException.class,
        () -> module(r, "street_light", Map.of("height", ".99")).validate());
  }

  @Test
  void expandedDeckHasWalkableWingsWithoutAnExtraAsphaltSurface() {
    var r = road();
    var bridge = DecorationSections.defaults(r.id(), "overpass", null);
    var mesh = ModuleMeshBuilder.build(bridge, r);
    double half = r.settings().width() / 2;
    assertTrue(mesh.collision().stream().anyMatch(b -> b.x1() > half + 1));
    double y = 64 + RoadMeshBuilder.SURFACE_OFFSET;
    var tops =
        mesh.quads().stream()
            .filter(
                q ->
                    Math.abs(q.a().y() - y) < 1e-7
                        && Math.abs(q.b().y() - y) < 1e-7
                        && Math.abs(q.c().y() - y) < 1e-7
                        && Math.abs(q.d().y() - y) < 1e-7)
            .toList();
    assertFalse(tops.isEmpty());
    for (var q : tops) {
      double mid = (q.a().x() + q.b().x() + q.c().x() + q.d().x()) / 4;
      assertTrue(Math.abs(mid - .5) >= half - .01, "Deck duplicated asphalt");
    }
    assertEquals(0, module(r, "overpass", Map.of()).deckExtra());
  }

  @Test
  void lampBasesFitBothNarrowAndWideBridgeDecks() {
    var r = road();
    var path = new RoadPath(r);
    for (var extra : List.of("0", ".1", "2")) {
      var bridge = module(r, "overpass", Map.of("deckExtra", extra));
      var light = module(r, "street_light", Map.of("side", "LEFT", "lightStyle", "SINGLE_ARM"));
      var mesh =
          ModuleMeshBuilder.build(light, r, List.of(), List.of(bridge, light), Map.of(r.id(), r));
      for (var b : mesh.collision()) {
        if (b.y1() > 64.3) continue;
        assertTrue(b.x1() <= .5 + r.settings().width() / 2 + Double.parseDouble(extra) + 1e-7);
      }
    }
  }

  @Test
  void woodPostsAndSteelRailRemainSeparateMaterials() {
    var r = road();
    var rail = DecorationSections.defaults(r.id(), "guardrail", null);
    var mesh = ModuleMeshBuilder.build(rail, r);
    assertTrue(mesh.quads().stream().anyMatch(q -> q.color() == 0xff806044));
    assertTrue(mesh.quads().stream().anyMatch(q -> q.color() == 0xffb1b5b1));
    assertFalse(mesh.collision().isEmpty());
    assertFalse(rail.sameStyle(DecorationSections.parameter(rail, "decorStyle", "STEEL")));
  }

  @Test
  void splitGapMoveAndResizePreserveUnrelatedSectionData() {
    var r = road();
    var m =
        module(r, "guardrail", Map.of("decorStyle", "WOOD_POST", "color", "255", "side", "LEFT"));
    var resized = DecorationSections.span(m, 10, 50, 64);
    var parts = DecorationSections.split(resized, .5, 4, 64);
    assertEquals(30, parts.getFirst().to() * 64, 1e-7);
    assertEquals(34, parts.getLast().from() * 64, 1e-7);
    assertEquals(m.id(), parts.getFirst().id());
    assertNotEquals(parts.getFirst().id(), parts.getLast().id());
    assertEquals("255", parts.getLast().parameters().get("color"));
    assertEquals("LEFT", parts.getLast().side());
    assertThrows(IllegalArgumentException.class, () -> DecorationSections.span(m, 4, 4.1, 64));
    assertThrows(IllegalArgumentException.class, () -> DecorationSections.span(m, -1, 20, 64));
  }

  @Test
  void decorationEditDoesNotInvalidateAsphaltPatches() {
    var f = new CosmeticUpdateTest().junction();
    var before = f.n().geometry.patches().getFirst();
    var base = f.n().capture();
    var modules = new HashMap<>(base.input().modules());
    var m = DecorationSections.defaults(f.a().id(), "guardrail", null);
    modules.put(m.id(), m);
    var ready =
        GeometryState.build(
            base, new GeometryState.Input(base.input().roads(), base.input().junctions(), modules));
    assertSame(before, ready.geometry().patches().getFirst());
    assertFalse(ready.affected().contains(f.a().id()));
  }

  @Test
  void changingDeckWidthRebuildsItsFixturesButNotUnrelatedLights() {
    var r = road();
    var other = new CosmeticUpdateTest().road(false, 84, 2);
    var deck = module(r, "overpass", Map.of("deckExtra", "1"));
    var lamp = module(r, "street_light", Map.of());
    var otherLamp = module(other, "street_light", Map.of());
    var cache = new ModuleGeometryCache();
    var roads = Map.of(r.id(), r, other.id(), other);
    cache.refresh(roads, List.of(deck, lamp, otherLamp));
    var before = new HashMap<UUID, ModuleMeshBuilder.Mesh>();
    cache.entries().forEach(e -> before.put(e.module().id(), e.mesh()));
    cache.invalidate();
    cache.refresh(
        roads, List.of(DecorationSections.parameter(deck, "deckExtra", "2"), lamp, otherLamp));
    cache
        .entries()
        .forEach(
            e -> {
              if (e.module().id().equals(lamp.id())) assertNotSame(before.get(lamp.id()), e.mesh());
              if (e.module().id().equals(otherLamp.id()))
                assertSame(before.get(otherLamp.id()), e.mesh());
            });
  }

  @Test
  void widenedJunctionHasFiniteWingsAndClearDrivableInterior() {
    var f = new CosmeticUpdateTest().junction();
    var a = module(f.a(), "overpass", Map.of("deckExtra", "2"));
    var b = module(f.b(), "overpass", a.parameters());
    var roads = Map.of(f.a().id(), f.a(), f.b().id(), f.b());
    var modules = List.of(a, b);
    for (var m : modules) {
      var r = roads.get(m.roads().getFirst());
      var mesh = ModuleMeshBuilder.build(m, r, f.n().geometry.forRoad(r.id()), modules, roads);
      assertTrue(
          mesh.quads().stream()
              .allMatch(q -> q.a().finite() && q.b().finite() && q.c().finite() && q.d().finite()));
      assertTrue(mesh.collision().stream().noneMatch(box -> box.y1() > 64.1));
    }
  }

  @Test
  void newSettingsAndTallSupportsRoundTripWithoutChangingLegacyDecks() {
    var r = road();
    var bridge =
        DecorationSections.defaults(r.id(), "overpass", null)
            .withPiers(List.of(new RoadModule.Pier(new V3(0, 0, 0), -60, 250, 1.2)));
    assertEquals(bridge, RoadCodec.module(RoadCodec.module(bridge)));
    assertEquals(0, module(r, "overpass", Map.of()).deckExtra());
    assertThrows(
        IllegalArgumentException.class,
        () -> module(r, "overpass", Map.of("supportMode", "BOGUS")).validate());
  }
}
