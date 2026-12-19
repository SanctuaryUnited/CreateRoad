package dev.jonny.createroads.gametest;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class DecorationBoundaryGameTests {
  @GameTest(batch = "decoration_boundary", template = "empty", timeoutTicks = 400)
  public static void matchingRailsCollideOnTheExteriorAndLeaveIntersectionClear(GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    var at = h.absolutePos(new BlockPos(10, 20, 10));
    var a = road(p.getUUID(), at, false);
    var b = road(p.getUUID(), at, true);
    var crossings = new RoadCrossings.CurveIndex(b).intersections(new RoadCrossings.CurveIndex(a));
    var plan = RoadConnections.plan(b, null, Map.of(a.id(), a), List.of(), List.of(), crossings);
    var n = RoadNetwork.get(h.getLevel());
    n.put(a);
    plan.roads().values().forEach(n::put);
    plan.junctions().forEach(n::put);
    var modules = new ArrayList<RoadModule>();
    for (var r : List.of(a, b)) {
      var m =
          new RoadModule(
              UUID.randomUUID(), "guardrail", List.of(r.id()), Map.of("decorStyle", "WOOD_POST"));
      modules.add(m);
      n.put(m);
    }
    n.refreshGeometry();
    h.assertTrue(!n.moduleGeometry.entries().isEmpty(), "Missing guardrail mesh");
    var box =
        n.moduleGeometry.entries().stream()
            .filter(e -> modules.contains(e.module()))
            .flatMap(e -> e.mesh().collision().stream())
            .filter(v -> v.y0() > at.getY() + .65)
            .findFirst()
            .orElseThrow();
    h.assertTrue(
        h.getLevel()
            .getBlockCollisions(
                p, new AABB(box.x0(), box.y0(), box.z0(), box.x1(), box.y1(), box.z1()))
            .iterator()
            .hasNext(),
        "World queries must see the new rail collision");
    double x = at.getX() + .5, z = at.getZ() + .5;
    h.assertTrue(
        !h.getLevel()
            .getBlockCollisions(
                p, new AABB(x - .5, at.getY() + .65, z - .5, x + .5, at.getY() + 1.05, z + .5))
            .iterator()
            .hasNext(),
        "No guardrail hitbox may block the drivable intersection center");
    modules.forEach(m -> n.removeModule(m.id()));
    plan.junctions().forEach(j -> n.removeJunction(j.id()));
    n.removeRoad(a.id());
    n.removeRoad(b.id());
    n.refreshGeometry();
    h.assertTrue(
        !h.getLevel()
            .getBlockCollisions(
                p, new AABB(box.x0(), box.y0(), box.z0(), box.x1(), box.y1(), box.z1()))
            .iterator()
            .hasNext(),
        "Deleting decorations must clear their collision");
    h.succeed();
  }

  private static RoadSpline road(UUID owner, BlockPos at, boolean horizontal) {
    double x = at.getX() + .5, y = at.getY(), z = at.getZ() + .5;
    return new RoadSpline(
        UUID.randomUUID(),
        owner,
        1,
        List.of(
            new RoadControlPoint(
                new V3(horizontal ? x - 24 : x, y, horizontal ? z : z - 24), horizontal ? 270 : 0),
            new RoadControlPoint(
                new V3(horizontal ? x + 24 : x, y, horizontal ? z : z + 24), horizontal ? 270 : 0)),
        RoadSettings.defaults(),
        List.of());
  }
}
