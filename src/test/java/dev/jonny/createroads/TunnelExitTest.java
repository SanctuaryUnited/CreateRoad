package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class TunnelExitTest {
  RoadModule tunnel(RoadSpline r, String style) {
    return new RoadModule(
        RoadModule.identity(r.id(), "tunnel"), "tunnel", List.of(r.id()), Map.of("style", style));
  }

  ModuleMeshBuilder.Mesh mesh(RampDecorationTest.Fixture f, RoadModule m, RoadModule... extra) {
    var modules = new ArrayList<>(List.of(extra));
    modules.add(m);
    return ModuleMeshBuilder.build(
        m,
        f.net().road(m.roads().getFirst()),
        f.net().geometry.patches(),
        modules,
        Map.of(f.parent().id(), f.parent(), f.child().id(), f.child()));
  }

  @Test
  void uncoveredOnAndOffRampsNeverGrowABoxChamberOrInheritATunnel() {
    for (boolean entrance : List.of(false, true))
      for (String style : List.of("ARCHED", "CIRCULAR", "CONCRETE_BOX")) {
        var f = new RampDecorationTest().fixture(entrance, false);
        var m = tunnel(f.parent(), style);
        var base = ModuleMeshBuilder.build(m, f.parent());
        var actual = mesh(f, m);
        double half = f.parent().settings().width() / 2;
        assertFalse(actual.quads().isEmpty());
        assertNotEquals(base.quads(), actual.quads(), "The ramp must open the original shell");
        for (var q : actual.quads())
          for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
            assertTrue(
                Math.abs(v.x() - .5) <= half + 1.05 + 1e-6,
                "Tunnel must not migrate onto the uncovered ramp");
            if (!style.equals("CONCRETE_BOX")) {
              double wall = (5.35) * (style.equals("ARCHED") ? .5 : .12);
              double x = Math.abs(v.x() - .5) / (half + 1.05);
              double ceiling =
                  64
                      + RoadMeshBuilder.SURFACE_OFFSET
                      + wall
                      + (5.35 - wall) * Math.sqrt(Math.max(0, 1 - x * x));
              assertTrue(
                  v.y() <= ceiling + 1e-6,
                  "A chamber wall/roof replaced the authored curved profile");
            }
          }
        for (var q : base.quads())
          if (List.of(q.a(), q.b(), q.c(), q.d()).stream().allMatch(v -> v.x() > .5 + half + .6))
            assertTrue(
                actual.quads().contains(q), "Untouched exterior wall must retain its profile");
      }
  }

  @Test
  void exitAperturesRemoveActualShellCollisionAtBothSkins() {
    for (boolean entrance : List.of(false, true)) {
      var f = new RampDecorationTest().fixture(entrance, false);
      var m = tunnel(f.parent(), "ARCHED");
      var actual = mesh(f, m);
      for (double lateral :
          new double[] {
            f.parent().settings().width() / 2 + .7, f.parent().settings().width() / 2 + 1.05
          }) {
        var sample =
            f.child().samples(.03).stream()
                .min(Comparator.comparingDouble(s -> Math.abs(s.position().x() - (.5 - lateral))))
                .orElseThrow();
        var p = sample.position().add(0, 1, 0);
        assertTrue(
            actual.collision().stream()
                .noneMatch(
                    b ->
                        b.x0() < p.x()
                            && b.x1() > p.x()
                            && b.y0() < p.y()
                            && b.y1() > p.y()
                            && b.z0() < p.z()
                            && b.z1() > p.z()),
            "An invisible wall still blocks the ramp mouth");
      }
    }
  }

  @Test
  void regularCrossingRetainsVaultedRoofsAndOpenConnectedLanes() {
    var f = new CosmeticUpdateTest().junction();
    for (var r : List.of(f.a(), f.b())) f.n().put(tunnel(r, "ARCHED"));
    f.n().refreshGeometry();
    var p = f.n().geometry.patches().getFirst().origin().add(0, 1, 0);
    for (var e : f.n().moduleGeometry.entries()) {
      assertFalse(e.mesh().quads().isEmpty());
      for (var q : e.mesh().quads()) {
        assertTrue(q.a().finite() && q.b().finite() && q.c().finite() && q.d().finite());
        if (Math.abs(q.normal().y()) > .99)
          assertTrue(
              q.a().distance(q.c()) < 5, "Broad flat slab must not replace intersecting vaults");
      }
      assertTrue(
          e.mesh().collision().stream()
              .noneMatch(
                  b ->
                      b.x0() < p.x()
                          && b.x1() > p.x()
                          && b.y0() < p.y()
                          && b.y1() > p.y()
                          && b.z0() < p.z()
                          && b.z1() > p.z()));
    }
  }

  @Test
  void partialSpanAndCurvedBankedSlopedExitKeepAuthoredShellExtent() {
    for (boolean entrance : List.of(false, true)) {
      var f = new RampDecorationTest().fixture(entrance, true);
      var m =
          new RoadModule(
              UUID.randomUUID(),
              "tunnel",
              List.of(f.parent().id()),
              Map.of("style", "CIRCULAR", "from", ".15", "to", ".85"));
      var actual = mesh(f, m);
      var path = new RoadPath(f.parent());
      assertFalse(actual.quads().isEmpty());
      for (var q : actual.quads())
        for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
          assertTrue(v.finite());
          var sample = path.closest(v);
          assertTrue(
              sample.distance() > path.length * .15 - 2
                  && sample.distance() < path.length * .85 + 2,
              "Exit geometry extends beyond the authored partial tunnel");
        }
    }
  }

  @Test
  void unconnectedStackedRoadCannotPunchHolesInATunnel() {
    var f = new RampDecorationTest().fixture(false, false);
    var m = tunnel(f.parent(), "ARCHED");
    var original = mesh(f, m);
    var r = f.child();
    var high =
        new RoadSpline(
            UUID.randomUUID(),
            r.owner(),
            1,
            r.points().stream()
                .map(p -> new RoadControlPoint(p.position().add(0, 8, 0), p.yaw(), p.bank()))
                .toList(),
            r.settings(),
            List.of());
    var roads = new HashMap<UUID, RoadSpline>();
    roads.put(f.parent().id(), f.parent());
    roads.put(r.id(), r);
    roads.put(high.id(), high);
    assertEquals(
        original.quads(),
        ModuleMeshBuilder.build(
                m,
                f.parent(),
                f.net().geometry.patches(),
                List.of(m, tunnel(high, "CONCRETE_BOX")),
                roads)
            .quads());
  }

  @Test
  void reloadPreservesModulesAndRebuildsTheSameExitGeometry() {
    var f = new RampDecorationTest().fixture(false, true);
    var m = tunnel(f.parent(), "ARCHED");
    f.net().put(m);
    f.net().refreshGeometry();
    var original =
        f.net().moduleGeometry.entries().stream()
            .filter(e -> e.module().id().equals(m.id()))
            .findFirst()
            .orElseThrow();
    var loaded = RoadNetwork.load(f.net().save(new net.minecraft.nbt.CompoundTag(), null), null);
    loaded.refreshGeometry();
    assertTrue(loaded.modules().contains(m));
    assertEquals(
        original.mesh(),
        loaded.moduleGeometry.entries().stream()
            .filter(e -> e.module().id().equals(m.id()))
            .findFirst()
            .orElseThrow()
            .mesh());
  }

  @Test
  void attachingAndRemovingAChildTunnelInvalidatesOnlyTheNecessaryShellCache() {
    var f = new RampDecorationTest().fixture(false, false);
    var m = tunnel(f.parent(), "ARCHED");
    f.net().put(m);
    f.net().refreshGeometry();
    var before =
        f.net().moduleGeometry.entries().stream()
            .filter(e -> e.module().id().equals(m.id()))
            .findFirst()
            .orElseThrow()
            .mesh();
    var child = tunnel(f.child(), "CIRCULAR");
    f.net().put(child);
    f.net().refreshGeometry();
    var after =
        f.net().moduleGeometry.entries().stream()
            .filter(e -> e.module().id().equals(m.id()))
            .findFirst()
            .orElseThrow()
            .mesh();
    assertNotSame(before, after);
    f.net().removeModule(child.id());
    f.net().refreshGeometry();
    assertEquals(
        before,
        f.net().moduleGeometry.entries().stream()
            .filter(e -> e.module().id().equals(m.id()))
            .findFirst()
            .orElseThrow()
            .mesh());
  }
}
