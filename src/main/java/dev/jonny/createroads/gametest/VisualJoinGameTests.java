package dev.jonny.createroads.gametest;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;

/** A connected ramp must not turn its grade-separated crossing into one physical deck. */
@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class VisualJoinGameTests {
  private static RoadSpline road(V3 a, double ya, V3 b, double yb) {
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        List.of(new RoadControlPoint(a, ya), new RoadControlPoint(b, yb)),
        RoadSettings.defaults(),
        List.of());
  }

  private static RoadJunction node(V3 p, RoadSpline a, double ta, RoadSpline b, double tb) {
    return new RoadJunction(
        UUID.randomUUID(),
        p,
        List.of(
            new RoadJunction.Attachment(a.id(), 0, ta), new RoadJunction.Attachment(b.id(), 0, tb)),
        "ANCHOR",
        Set.of(),
        "");
  }

  @GameTest(batch = "visual_join_decks", template = "empty", timeoutTicks = 200)
  public static void stackedCrossingRetainsBothDecksAndClearanceAfterReload(GameTestHelper h) {
    var origin = h.absolutePos(new BlockPos(256, 16, 256));
    double x = origin.getX() + .5, y = origin.getY(), z = origin.getZ() + .5;
    var lower = road(new V3(x - 64, y, z), 270, new V3(x + 64, y, z), 270);
    var upper = road(new V3(x, y + 8, z - 64), 0, new V3(x, y + 8, z + 64), 0);
    var ramp = road(lower.at(0, .375), 270, upper.at(0, .375), 0);
    var nodes =
        List.of(
            node(ramp.at(0, 0), lower, .375, ramp, 0), node(ramp.at(0, 1), upper, .375, ramp, 1));
    var n = RoadNetwork.get(h.getLevel());
    var roads = List.of(lower, upper, ramp);
    roads.forEach(n::put);
    nodes.forEach(n::put);
    try {
      n.refreshGeometry();
      h.assertTrue(
          h.getLevel()
              .getBlockCollisions(null, new AABB(x - .1, y - .05, z - .1, x + .1, y + .05, z + .1))
              .iterator()
              .hasNext(),
          "Lower deck must retain world collision");
      h.assertTrue(
          h.getLevel()
              .getBlockCollisions(
                  null, new AABB(x - .1, y + 7.95, z - .1, x + .1, y + 8.05, z + .1))
              .iterator()
              .hasNext(),
          "Upper deck must retain world collision");
      h.assertTrue(
          !h.getLevel()
              .getBlockCollisions(null, new AABB(x - .3, y + 1, z - .3, x + .3, y + 7, z + .3))
              .iterator()
              .hasNext(),
          "No invented junction surface may fill the clearance between decks");
      var loaded = RoadNetwork.load(n.save(new CompoundTag(), null), null);
      h.assertTrue(
          roads.stream().allMatch(r -> loaded.road(r.id()).equals(r)),
          "Reload preserves road identities and points");
      var patches = JunctionMeshBuilder.build(loaded.input().roads(), nodes, List.of());
      h.assertTrue(patches.size() == 2, "Reload must derive two independent deck patches");
      h.assertTrue(
          patches.stream()
              .noneMatch(p -> p.roads().contains(lower.id()) && p.roads().contains(upper.id())),
          "No patch may connect the unconnected crossing");
      h.succeed();
    } finally {
      nodes.forEach(j -> n.removeJunction(j.id()));
      roads.forEach(r -> n.removeRoad(r.id()));
      n.refreshGeometry();
    }
  }
}
