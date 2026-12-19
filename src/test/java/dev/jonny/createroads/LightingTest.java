package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class LightingTest {
  private RoadSpline road() {
    return new CosmeticUpdateTest().road(false, 64, 4);
  }

  private RoadModule module(RoadSpline r, String type, Map<String, String> p) {
    return new RoadModule(UUID.randomUUID(), type, List.of(r.id()), p);
  }

  @Test
  void arrowsToggleIndependentlyAndCancelStateIsIsolated() {
    var r = road();
    var source = List.<RoadModule>of();
    var draft = new AttachmentDraft(r.id(), source);
    draft.toggle("street_light", "LED", true);
    assertTrue(draft.side("street_light", "LED", true));
    assertFalse(draft.side("street_light", "LED", false));
    draft.toggle("street_light", "LED", false);
    assertEquals("BOTH", draft.find("street_light", "LED").side());
    draft.toggle("street_light", "LED", true);
    assertEquals("RIGHT", draft.find("street_light", "LED").side());
    draft.toggle("street_light", "LED", false);
    assertTrue(draft.modules().isEmpty());
    assertTrue(source.isEmpty());
  }

  @Test
  void galleryPreservesIndependentPartialManualSections() {
    var r = road();
    var manual =
        module(
            r,
            "guardrail",
            Map.of("from", ".2", "to", ".4", "side", "RIGHT", "decorStyle", "STEEL"));
    var draft = new AttachmentDraft(r.id(), List.of(manual));
    draft.toggle("guardrail", null, true);
    assertTrue(draft.modules().contains(manual));
    assertEquals(2, draft.modules().size());
    draft.toggle("guardrail", null, true);
    assertEquals(List.of(manual), draft.modules());
  }

  @Test
  void everyLightStyleBuildsFiniteDistinctGeometryAndEmission() {
    var r = road();
    var shell = module(r, "tunnel", Map.of("style", "ARCHED"));
    var signatures = new HashSet<Integer>();
    for (String style :
        List.of("LED", "CURVED", "LANTERN", "WALL_STRIP", "BULKHEAD", "CEILING_STRIP")) {
      String type =
          List.of("LED", "CURVED", "LANTERN").contains(style) ? "street_light" : "tunnel_light";
      var m = module(r, type, Map.of("lightStyle", style));
      var mesh = ModuleMeshBuilder.build(m, r, List.of(), List.of(shell, m), Map.of(r.id(), r));
      assertFalse(mesh.quads().isEmpty(), style);
      assertFalse(mesh.emissive().isEmpty(), style);
      assertFalse(mesh.lights().isEmpty(), style);
      assertTrue(
          mesh.quads().stream()
              .allMatch(q -> q.a().finite() && q.b().finite() && q.c().finite() && q.d().finite()));
      assertTrue(mesh.lights().stream().allMatch(l -> l.level() == 15 && l.position().finite()));
      assertTrue(signatures.add(mesh.quads().hashCode()), style + " must have its own geometry");
    }
  }

  @Test
  void physicalSidesAreIndependentOfTraffic() {
    var r = road();
    var path = new RoadPath(r);
    for (String side : List.of("LEFT", "RIGHT")) {
      var m = module(r, "street_light", Map.of("side", side));
      var mesh = ModuleMeshBuilder.build(m, r);
      for (var l : mesh.lights()) {
        var s = path.closest(l.position());
        double offset = l.position().sub(s.position()).dot(s.right());
        assertTrue(side.equals("LEFT") ? offset > 0 : offset < 0);
      }
    }
  }

  @Test
  void tunnelLightsRequireShellAndRespectPartialSpan() {
    var r = road();
    var light = module(r, "tunnel_light", Map.of("lightStyle", "BULKHEAD", "spacing", "8"));
    assertTrue(ModuleMeshBuilder.build(light, r).lights().isEmpty());
    var shell = module(r, "tunnel", Map.of("from", ".25", "to", ".75"));
    var mesh =
        ModuleMeshBuilder.build(light, r, List.of(), List.of(shell, light), Map.of(r.id(), r));
    var path = new RoadPath(r);
    assertFalse(mesh.lights().isEmpty());
    for (var l : mesh.lights()) {
      var s = path.closest(l.position());
      assertTrue(s.distance() >= path.length * .25 - .5 && s.distance() <= path.length * .75 + .5);
    }
  }

  @Test
  void tunnelCacheIncludesOwnShellButReusesPaintOnlyRevisions() {
    var r = road();
    var lamp = module(r, "tunnel_light", Map.of());
    var shell = module(r, "tunnel", Map.of("height", "5"));
    var cache = new ModuleGeometryCache();
    cache.refresh(Map.of(r.id(), r), List.of(lamp, shell));
    var before =
        cache.entries().stream()
            .filter(e -> e.module().id().equals(lamp.id()))
            .findFirst()
            .orElseThrow()
            .mesh();
    cache.invalidate();
    cache.refresh(Map.of(r.id(), r), List.of(lamp, shell));
    assertSame(
        before,
        cache.entries().stream()
            .filter(e -> e.module().id().equals(lamp.id()))
            .findFirst()
            .orElseThrow()
            .mesh());
    shell = new RoadModule(shell.id(), "tunnel", shell.roads(), Map.of("height", "8"));
    cache.invalidate();
    cache.refresh(Map.of(r.id(), r), List.of(lamp, shell));
    var after =
        cache.entries().stream()
            .filter(e -> e.module().id().equals(lamp.id()))
            .findFirst()
            .orElseThrow()
            .mesh();
    assertNotEquals(before.lights(), after.lights());
  }

  @Test
  void attachmentValidationPreventsForeignAndReservedIdentities() {
    var r = road();
    var m = module(r, "street_light", Map.of());
    assertThrows(
        IllegalArgumentException.class,
        () -> RoadAttachments.validate(UUID.randomUUID(), List.of(m), Map.of(), Set.of()));
    assertThrows(
        IllegalArgumentException.class,
        () -> RoadAttachments.validate(r.id(), List.of(m, m), Map.of(), Set.of()));
    assertThrows(
        IllegalArgumentException.class,
        () -> RoadAttachments.validate(r.id(), List.of(m), Map.of(), Set.of(m.id())));
    var other = new RoadModule(m.id(), m.type(), List.of(UUID.randomUUID()), m.parameters());
    assertThrows(
        IllegalArgumentException.class,
        () -> RoadAttachments.validate(r.id(), List.of(m), Map.of(m.id(), other), Set.of()));
  }

  @Test
  void newTypesRoundTripAndDraftRemapsToIndependentRoads() {
    var r = road();
    var draft = new AttachmentDraft(r.id(), List.of());
    draft.setEnabled("tunnel", true);
    draft.toggle("tunnel_light", "CEILING_STRIP", false);
    var modules = draft.modules();
    for (var m : modules) assertEquals(m, RoadCodec.module(RoadCodec.module(m)));
    var another = UUID.randomUUID();
    var remapped = RoadAttachments.remap(modules, another);
    assertEquals(remapped, RoadAttachments.remap(modules, another));
    assertNotEquals(modules.getFirst().id(), remapped.getFirst().id());
    assertTrue(remapped.stream().allMatch(m -> m.roads().equals(List.of(another))));
    draft.setEnabled("tunnel", false);
    assertTrue(draft.modules().isEmpty());
  }

  @Test
  void invalidLightValuesAreRejected() {
    var r = road();
    for (var p :
        List.of(
            Map.of("brightness", "16"), Map.of("brightness", "2.5"), Map.of("lightStyle", "BOGUS")))
      assertThrows(IllegalArgumentException.class, () -> module(r, "tunnel_light", p).validate());
  }

  @Test
  void junctionLightSourcesLeaveOpeningsClear() {
    var f = new CosmeticUpdateTest().junction();
    var shell = module(f.a(), "tunnel", Map.of());
    var lamp = module(f.a(), "tunnel_light", Map.of("lightStyle", "BULKHEAD", "spacing", "8"));
    var patches = f.n().geometry.forRoad(f.a().id());
    var mesh =
        ModuleMeshBuilder.build(
            lamp,
            f.a(),
            patches,
            List.of(shell, lamp),
            Map.of(f.a().id(), f.a(), f.b().id(), f.b()));
    assertFalse(mesh.lights().isEmpty());
    var path = new RoadPath(f.a());
    for (var light : mesh.lights()) {
      var sample = path.closest(light.position());
      assertFalse(
          Math.abs(light.position().z() - .5) < f.b().settings().width() / 2,
          "No fixture source inside a junction opening");
    }
  }
}
