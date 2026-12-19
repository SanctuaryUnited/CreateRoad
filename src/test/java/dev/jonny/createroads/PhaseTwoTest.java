package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class PhaseTwoTest {
  RoadSpline road() {
    return new CosmeticUpdateTest().road(false, 64, 4);
  }

  RoadPaint.Boundary boundary(RoadPaint.Pattern p, int rgb) {
    return new RoadPaint.Boundary(p, rgb, .12, 2, 4, .3, false, true);
  }

  RoadModule section(RoadSpline r, double from, double to, String side) {
    return new RoadModule(
        UUID.randomUUID(),
        "barrier",
        List.of(r.id()),
        Map.of(
            "from",
            Double.toString(from),
            "to",
            Double.toString(to),
            "side",
            side,
            "decorStyle",
            "SOLID"));
  }

  @Test
  void boundariesRoundTripWithoutMirroring() {
    var r = road();
    var map =
        Map.of(
            -1,
            boundary(RoadPaint.Pattern.SOLID, 0x12ab34),
            -2,
            boundary(RoadPaint.Pattern.DASHED, 0x654321),
            1,
            boundary(RoadPaint.Pattern.DOUBLE_DASHED, 0xffeeee),
            2,
            boundary(RoadPaint.Pattern.SOLID_DASHED, 0xffac00),
            3,
            boundary(RoadPaint.Pattern.NONE, 0xffffff));
    r = r.withPaint(r.paint().withBoundaries(map));
    assertEquals(r, RoadCodec.road(RoadCodec.road(r)));
    assertNotEquals(r.paint().boundary(-1, r.settings()), r.paint().boundary(-2, r.settings()));
    assertEquals(map, r.paint().withStencils(List.of()).boundaries());
    assertEquals(
        map, r.paint().withStyle(1, 2, 3, .5, RoadPaint.Stripe.SOLID, true, false).boundaries());
  }

  @Test
  void oldPaintWithoutBoundariesRetainsAutomaticDefaults() {
    var r = road();
    var tag = RoadCodec.paint(r.paint());
    tag.remove("boundaries");
    var p = RoadCodec.paint(tag);
    assertTrue(p.boundaries().isEmpty());
    assertEquals(RoadPaint.Pattern.DOUBLE_SOLID, p.boundary(2, r.settings()).pattern());
    assertEquals(RoadPaint.Pattern.DASHED, p.boundary(1, r.settings()).pattern());
    assertEquals(RoadPaint.Pattern.SOLID, p.boundary(-2, r.settings()).pattern());
  }

  @Test
  void deletingOneSetDoesNotDeleteOtherBoundaries() {
    var r = road();
    var disabled =
        new RoadPaint.Boundary(RoadPaint.Pattern.NONE, 0xffffff, .11, 3, 3, .3, false, false);
    var painted = r.withPaint(r.paint().withBoundaries(Map.of(-1, disabled)));
    var original = BoundaryMeshBuilder.build(r);
    var actual = BoundaryMeshBuilder.build(painted);
    assertTrue(actual.size() < original.size());
    assertFalse(actual.isEmpty());
    assertEquals(r.paint().boundary(-2, r.settings()), painted.paint().boundary(-2, r.settings()));
  }

  @Test
  void dashEndsAreCutAtExactArcLengths() {
    var r = road();
    var ids = BoundaryMeshBuilder.ids(r.settings());
    var map = new HashMap<Integer, RoadPaint.Boundary>();
    for (int id : ids)
      map.put(id, new RoadPaint.Boundary(RoadPaint.Pattern.NONE, 0, .1, 2, 4, .3, false, false));
    map.put(1, boundary(RoadPaint.Pattern.DASHED, 0xffffff));
    r = r.withPaint(r.paint().withBoundaries(map));
    var path = new RoadPath(r);
    var quads = BoundaryMeshBuilder.build(r);
    assertFalse(quads.isEmpty());
    for (var q : quads) {
      double a = path.closest(q.a()).distance(), b = path.closest(q.b()).distance();
      assertTrue(
          Math.floor((a + 1e-5) / 6) == Math.floor((b - 1e-5) / 6),
          "One dash must not span its gap");
      assertTrue((a % 6) < 2.0001 || Math.abs(a % 6 - 6) < .001);
      assertTrue((b % 6) < 2.0001 || Math.abs(b % 6 - 6) < .001);
    }
  }

  @Test
  void mixedPatternReversalSwapsTheDashedSide() {
    var r = road();
    var b = boundary(RoadPaint.Pattern.SOLID_DASHED, 0xabc123);
    var a = BoundaryMeshBuilder.build(r.withPaint(r.paint().withBoundaries(Map.of(2, b))));
    var reversed =
        new RoadPaint.Boundary(
            b.pattern(), b.rgb(), b.width(), b.dash(), b.gap(), b.separation(), true, true);
    var c = BoundaryMeshBuilder.build(r.withPaint(r.paint().withBoundaries(Map.of(2, reversed))));
    assertEquals(a.size(), c.size());
    assertNotEquals(a, c);
  }

  @Test
  void malformedDimensionsAreRejectedBeforeGeometry() {
    assertThrows(IllegalArgumentException.class, () -> boundary(RoadPaint.Pattern.SOLID, -1));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new RoadPaint.Boundary(
                RoadPaint.Pattern.SOLID, 0xffffff, Double.NaN, 3, 3, .3, false, true));
    assertThrows(
        IllegalArgumentException.class,
        () -> road().paint().withBoundaries(Map.of(0, boundary(RoadPaint.Pattern.SOLID, 0))));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new RoadPaint.Stencil(
                UUID.randomUUID(),
                RoadPaint.Kind.TEXT,
                0,
                0,
                .5,
                1,
                false,
                0,
                "止まれ",
                0,
                Double.NaN,
                0,
                0));
  }

  @Test
  void overpassesNeverGenerateRailsAbovePavement() {
    var r = road();
    var m = new RoadModule(UUID.randomUUID(), "overpass", List.of(r.id()), Map.of());
    var mesh = ModuleMeshBuilder.build(m, r);
    assertFalse(mesh.quads().isEmpty());
    assertTrue(
        mesh.quads().stream()
            .flatMap(q -> List.of(q.a(), q.b(), q.c(), q.d()).stream())
            .allMatch(p -> p.y() < 64.063));
  }

  @Test
  void oldOverpassRailsMigrateOnceToManualSections() {
    var n = new RoadNetwork();
    var r = road();
    n.put(r);
    n.put(
        new RoadModule(
            UUID.randomUUID(),
            "overpass",
            List.of(r.id()),
            Map.of("side", "LEFT", "from", "0.2", "to", "0.8")));
    var saved = n.save(new CompoundTag(), null);
    saved.putInt("schema", 6);
    var loaded = RoadNetwork.load(saved, null);
    var rails = loaded.modules().stream().filter(RoadModule::decorative).toList();
    assertEquals(1, rails.size());
    assertEquals("LEFT", rails.getFirst().side());
    assertEquals(.2, rails.getFirst().from());
    assertEquals(.8, rails.getFirst().to());
    assertTrue(loaded.isDirty());
    var again = RoadNetwork.load(loaded.save(new CompoundTag(), null), null);
    assertEquals(1, again.modules().stream().filter(RoadModule::decorative).count());
    assertEquals(
        rails.getFirst(),
        again.modules().stream().filter(RoadModule::decorative).findFirst().orElseThrow());
  }

  @Test
  void decorationGapsHaveNoInvisibleCollision() {
    var r = road();
    var a = ModuleMeshBuilder.build(section(r, .1, .4, "LEFT"), r);
    var b = ModuleMeshBuilder.build(section(r, .6, .9, "LEFT"), r);
    var p = new RoadPath(r).at(new RoadPath(r).length * .5);
    var center = RoadMeshBuilder.edge(p, road().settings().width() / 2 - .1, .5);
    assertTrue(
        a.collision().stream()
            .noneMatch(
                box ->
                    box.x0() < center.x()
                        && box.x1() > center.x()
                        && box.z0() < center.z()
                        && box.z1() > center.z()));
    assertTrue(
        b.collision().stream()
            .noneMatch(
                box ->
                    box.x0() < center.x()
                        && box.x1() > center.x()
                        && box.z0() < center.z()
                        && box.z1() > center.z()));
  }

  @Test
  void manualDecorationEditsDoNotInvalidateRoadAsphalt() {
    var r = road();
    var n = new RoadNetwork();
    n.put(r);
    n.refreshGeometry();
    var base = n.capture();
    var s = section(r, .2, .8, "RIGHT");
    var roads = new HashMap<>(base.input().roads());
    roads.put(
        r.id(),
        new RoadSpline(
            r.id(),
            r.owner(),
            r.revision() + 1,
            r.points(),
            r.settings(),
            r.junctions(),
            r.paint(),
            r.oneWayDirection()));
    var ready =
        GeometryState.build(
            base, new GeometryState.Input(roads, base.input().junctions(), Map.of(s.id(), s)));
    assertTrue(ready.affected().contains(s.id()));
    assertFalse(ready.affected().contains(r.id()));
    assertFalse(ready.modules().entries().isEmpty());
  }

  @Test
  void decorationsPersistAsIndependentSectionsAndStyles() {
    var n = new RoadNetwork();
    var r = road();
    n.put(r);
    n.put(section(r, .1, .3, "LEFT"));
    n.put(section(r, .7, .9, "RIGHT"));
    var steel =
        new RoadModule(
            UUID.randomUUID(),
            "guardrail",
            List.of(r.id()),
            Map.of("decorStyle", "STEEL", "side", "RIGHT", "from", ".4", "to", ".6"));
    n.put(steel);
    var loaded = RoadNetwork.load(n.save(new CompoundTag(), null), null);
    assertEquals(3, loaded.modules().size());
    assertTrue(loaded.modules().contains(steel));
    assertEquals(3, loaded.moduleGeometry.entries().size());
  }

  @Test
  void manualModulesLeaveJunctionCenterClear() {
    var f = new CosmeticUpdateTest().junction();
    f.n().put(section(f.a(), 0, 1, "BOTH"));
    f.n().put(section(f.b(), 0, 1, "BOTH"));
    f.n().refreshGeometry();
    var center = f.n().geometry.patches().getFirst().origin();
    for (var e : f.n().moduleGeometry.entries())
      assertTrue(
          e.mesh().collision().stream()
              .noneMatch(
                  b ->
                      b.x0() < center.x()
                          && b.x1() > center.x()
                          && b.z0() < center.z()
                          && b.z1() > center.z()
                          && b.y1() > center.y() + .2
                          && b.y0() < center.y() + 1));
  }

  @Test
  void migrationDoesNotDuplicateAnExistingFullSpanSolidBarrier() {
    var n = new RoadNetwork();
    var r = road();
    n.put(r);
    n.put(new RoadModule(UUID.randomUUID(), "overpass", List.of(r.id()), Map.of()));
    n.put(section(r, 0, 1, "BOTH"));
    var tag = n.save(new CompoundTag(), null);
    tag.putInt("schema", 6);
    var loaded = RoadNetwork.load(tag, null);
    assertEquals(1, loaded.modules().stream().filter(RoadModule::decorative).count());
  }

  @Test
  void paintLayerChangesDoNotChangeTheSurfaceSignature() {
    var r = road();
    var painted =
        r.withPaint(
            r.paint()
                .withBoundaries(Map.of(-1, boundary(RoadPaint.Pattern.DOUBLE_SOLID, 0x135ace))));
    assertTrue(RoadMeshBuilder.sameSurface(r, painted));
    assertEquals(
        RoadMeshBuilder.surface(r, .5, List.of()), RoadMeshBuilder.surface(painted, .5, List.of()));
    assertFalse(
        RoadMeshBuilder.sameSurface(
            r,
            r.withPaint(
                r.paint().withStyle(1, -1, -1, .65, RoadPaint.Stripe.DEFAULT, true, true))));
  }
}
