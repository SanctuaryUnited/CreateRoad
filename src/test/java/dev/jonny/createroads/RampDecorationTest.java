package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class RampDecorationTest {
  record Fixture(RoadSpline parent, RoadSpline child, RoadNetwork net) {}

  Fixture fixture(boolean entrance, boolean curved) {
    var parent = new PhaseOneTest().profile(4, 4, 1, 32);
    if (curved)
      parent =
          new RoadSpline(
              parent.id(),
              parent.owner(),
              1,
              List.of(
                  new RoadControlPoint(new V3(.5, 64, .5), 0, 5),
                  new RoadControlPoint(new V3(18.5, 70, 96.5), 340, 5)),
              parent.settings(),
              List.of());
    var settings =
        new RoadSettings(1, 3, .5, RoadSettings.Surface.ASPHALT, false, true, 1, 45, 1, 0, 50)
            .withProfile(entrance ? -1 : 1, 1, 24);
    var hit = parent.nearest(parent.at(0, entrance ? .7 : .25));
    var spec = new RampBuilder.Spec(0, 24, 25, entrance, true);
    var child =
        new RoadSpline(
            UUID.randomUUID(),
            parent.owner(),
            1,
            RampBuilder.seed(parent, hit, spec, settings),
            settings,
            List.of());
    var link =
        new RoadConnections.Request(0, parent.id(), parent.revision(), hit.segment(), hit.t(), 0);
    var plan =
        RoadConnections.plan(
            child, null, Map.of(parent.id(), parent), List.of(), List.of(link), List.of());
    var net = new RoadNetwork();
    net.put(parent);
    plan.roads().values().forEach(net::put);
    plan.junctions()
        .forEach(
            j ->
                net.put(
                    new RoadJunction(
                        j.id(),
                        j.position(),
                        j.attachments(),
                        "RAMP",
                        j.turningRestrictions(),
                        j.signalMetadata())));
    net.put(RampBuilder.module(parent, child, link, spec));
    net.refreshGeometry();
    return new Fixture(net.road(parent.id()), net.road(child.id()), net);
  }

  RoadModule decor(RoadSpline r, String type, String style, String side) {
    return new RoadModule(
        UUID.randomUUID(),
        type,
        List.of(r.id()),
        Map.of("decorStyle", style, "side", side, "gallery", "true", "color", "12000123"));
  }

  ModuleMeshBuilder.Mesh mesh(Fixture f, RoadModule m) {
    return ModuleMeshBuilder.build(
        m,
        f.parent(),
        f.net().geometry.forRoad(f.parent().id()),
        List.of(m),
        Map.of(f.parent().id(), f.parent(), f.child().id(), f.child()));
  }

  @Test
  void rampKeepsTheOriginalSteelPostsOnTheUnaffectedSide() {
    for (boolean entrance : List.of(false, true)) {
      var f = fixture(entrance, false);
      var m = decor(f.parent(), "guardrail", "STEEL", "LEFT");
      var base = ModuleMeshBuilder.build(m, f.parent());
      var actual = mesh(f, m);
      var posts = base.quads().stream().filter(q -> Math.abs(q.a().y() - q.c().y()) > .8).toList();
      assertFalse(posts.isEmpty());
      for (var q : posts)
        assertTrue(actual.quads().contains(q), "Ramp replaced an original steel support post");
    }
  }

  @Test
  void aParentPresetMustNotGrowRailsAlongAnUndecoratedRamp() {
    var f = fixture(false, false);
    var m = decor(f.parent(), "guardrail", "STEEL", "BOTH");
    var half = f.parent().settings().width() / 2;
    for (var q : mesh(f, m).quads())
      for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
        assertTrue(
            Math.abs(v.x() - .5) <= half + .05, "Parent rail migrated onto the ramp boundary");
  }

  @Test
  void roadsideBollardsAndStreetlightsSurviveTheUnaffectedSide() {
    var f = fixture(false, false);
    var bollards = decor(f.parent(), "roadside", "BOLLARD", "LEFT");
    assertEquals(
        ModuleMeshBuilder.build(bollards, f.parent()).quads(),
        mesh(f, bollards).quads(),
        "Junction must not erase exterior bollards");
  }

  @Test
  void streetlightsRemainOnExteriorRoadEdgesAfterAddingARamp() {
    var f = fixture(false, false);
    var lamp =
        new RoadModule(
            UUID.randomUUID(),
            "street_light",
            List.of(f.parent().id()),
            Map.of("side", "LEFT", "lightStyle", "LED"));
    assertEquals(
        ModuleMeshBuilder.build(lamp, f.parent()).lights(),
        mesh(f, lamp).lights(),
        "Ramp must not erase exterior streetlights");
  }

  @Test
  void rampConnectionAndReloadKeepPresetIdentitiesAndParameters() {
    var f = fixture(true, true);
    var rail = decor(f.parent(), "guardrail", "STEEL", "LEFT");
    var barrier = decor(f.parent(), "barrier", "SOLID", "RIGHT");
    f.net().put(rail);
    f.net().put(barrier);
    f.net().refreshGeometry();
    var loaded = RoadNetwork.load(f.net().save(new net.minecraft.nbt.CompoundTag(), null), null);
    assertTrue(loaded.modules().containsAll(List.of(rail, barrier)));
    var draft =
        new AttachmentDraft(
            f.parent().id(),
            loaded.modules().stream()
                .filter(m -> m.roads().equals(List.of(f.parent().id())))
                .toList());
    assertTrue(draft.side("guardrail", null, true));
    assertTrue(draft.side("barrier", null, false));
  }

  @Test
  void rampMouthHasNoBarrierOrInvisibleDecorationCollision() {
    var f = fixture(false, false);
    var m = decor(f.parent(), "barrier", "SOLID", "RIGHT");
    var mesh = mesh(f, m);
    var sample =
        f.child().samples(.1).stream()
            .min(
                Comparator.comparingDouble(
                    s ->
                        Math.abs(s.position().x() - (.5 - f.parent().settings().width() / 2 + .1))))
            .orElseThrow();
    var probe = sample.position().add(0, .4, 0);
    assertTrue(
        mesh.collision().stream()
            .noneMatch(
                b ->
                    b.x0() < probe.x()
                        && b.x1() > probe.x()
                        && b.y0() < probe.y()
                        && b.y1() > probe.y()
                        && b.z0() < probe.z()
                        && b.z1() > probe.z()),
        "Barrier must open a physical gap at the ramp mouth");
  }

  @Test
  void curvedSlopedRampKeepsManualRangeSideAndSteelStyle() {
    for (boolean entrance : List.of(false, true)) {
      var f = fixture(entrance, true);
      var m =
          new RoadModule(
              UUID.randomUUID(),
              "guardrail",
              List.of(f.parent().id()),
              Map.of(
                  "from",
                  ".1",
                  "to",
                  ".8",
                  "side",
                  "LEFT",
                  "decorStyle",
                  "STEEL",
                  "color",
                  "12000123"));
      var base = ModuleMeshBuilder.build(m, f.parent());
      var actual = mesh(f, m);
      assertFalse(actual.quads().isEmpty());
      assertTrue(
          base.quads().stream()
              .filter(q -> Math.abs(q.a().y() - q.c().y()) > .8)
              .anyMatch(actual.quads()::contains),
          "Retain banked/sloped support posts");
      var path = new RoadPath(f.parent());
      for (var q : actual.quads())
        for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
          var at = path.closest(v);
          assertTrue(v.sub(at.position()).dot(at.right()) > 0, "Keep physical left");
          assertTrue(
              at.distance() >= path.length * .1 - .3 && at.distance() <= path.length * .8 + .3,
              "Keep manual span");
        }
    }
  }
}
