package dev.jonny.createroads.gametest;

import dev.jonny.createroads.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class PhaseThreeGameTests {
  private static CompoundTag decorate(RoadSpline r, List<RoadModule> modules) {
    var t = new CompoundTag();
    t.putString("op", "TOOL_EDIT");
    t.putString("action", "DECORATE");
    t.putUUID("id", r.id());
    t.putLong("revision", r.revision());
    var list = new ListTag();
    modules.forEach(m -> list.add(RoadCodec.module(m)));
    t.put("decorations", list);
    return t;
  }

  private static void cleanup(RoadNetwork n, RoadSpline r) {
    new ArrayList<>(n.modules())
        .stream().filter(m -> m.roads().contains(r.id())).forEach(m -> n.removeModule(m.id()));
    n.removeRoad(r.id());
    n.refreshGeometry();
  }

  @GameTest(batch = "phase3_water_foundation", template = "empty", timeoutTicks = 200)
  public static void supportsReachSolidBottomWithoutReplacingWater(GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    var n = RoadNetwork.get(h.getLevel());
    var original = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    var r =
        new RoadSpline(
            original.id(),
            original.owner(),
            original.revision(),
            original.points().stream().map(cp -> cp.moved(cp.position().add(0, 16, 0))).toList(),
            original.settings(),
            List.of());
    var m =
        new RoadModule(
            UUID.randomUUID(),
            "overpass",
            List.of(r.id()),
            Map.of("deckExtra", "2", "supportWidth", ".25", "spacing", "32"));
    var path = new RoadPath(r);
    var s = path.at(3);
    double edge = path.half(s) + 2 - .125 - .2;
    var pos = RoadMeshBuilder.edge(s, edge, 0);
    int x = (int) Math.floor(pos.x()), z = (int) Math.floor(pos.z());
    int floor = (int) Math.floor(pos.y()) - 8;
    var changes = new HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
    int cx = x >> 4, cz = z >> 4;
    h.getLevel().setChunkForced(cx, cz, true);
    try {
      for (int y = floor; y <= floor + 8; y++) {
        var b = new BlockPos(x, y, z);
        changes.put(b, h.getLevel().getBlockState(b));
        h.getLevel()
            .setBlock(
                b,
                (y == floor ? Blocks.STONE : y <= floor + 5 ? Blocks.WATER : Blocks.AIR)
                    .defaultBlockState(),
                3);
      }
      n.put(r);
      n.refreshGeometry();
      var planned = ModuleSupportPlanner.plan(m, r, n, h.getLevel());
      var pier =
          planned.piers().stream()
              .filter(
                  v ->
                      Math.abs(v.center().x() - pos.x()) < .01
                          && Math.abs(v.center().z() - pos.z()) < .01)
              .findFirst()
              .orElse(null);
      h.assertTrue(pier != null, "Clear submerged column must produce a pier");
      h.assertTrue(
          Math.abs(pier.base() - (floor + 1)) < 1e-7,
          "Pier must reach solid bottom, not water surface");
      h.assertTrue(
          h.getLevel().getBlockState(new BlockPos(x, floor + 3, z)).is(Blocks.WATER),
          "Planning must preserve water");
      n.put(planned);
      n.refreshGeometry();
      h.assertTrue(
          !n.collisions
              .query(
                  new AABB(
                      pos.x() - .05,
                      floor + 3,
                      pos.z() - .05,
                      pos.x() + .05,
                      floor + 4,
                      pos.z() + .05))
              .isEmpty(),
          "Submerged pier must have authoritative collision");
      var loaded = RoadNetwork.load(n.save(new CompoundTag(), null), null);
      h.assertTrue(loaded.modules().contains(planned), "Measured foundation must survive NBT");
      h.succeed();
    } finally {
      cleanup(n, r);
      changes.forEach((b, state) -> h.getLevel().setBlock(b, state, 3));
      h.getLevel().setChunkForced(cx, cz, false);
    }
  }

  @GameTest(batch = "phase3_roller_transaction", template = "empty", timeoutTicks = 12000)
  public static void rollerBuildSurvivesToolSwitchAndUndoesAllDecorations(GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    n.put(r);
    n.refreshGeometry();
    var rail = DecorationSections.defaults(r.id(), "guardrail", null);
    var bridge = DecorationSections.defaults(r.id(), "overpass", null);
    var light =
        new RoadModule(
            UUID.randomUUID(),
            "street_light",
            List.of(r.id()),
            Map.of("height", "1", "lightStyle", "DOUBLE_ARM", "side", "LEFT"));
    RoadEditQueue.submit(p, decorate(r, List.of(rail, bridge, light)));
    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    var stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for Roller edit");
          if (stage.get() == 0) {
            h.assertTrue(
                n.road(r.id()).revision() > r.revision(),
                "Decoration transaction must commit after tool switching");
            h.assertTrue(
                n.modules().stream().anyMatch(m -> m.id().equals(rail.id())),
                "Wood rail must commit");
            h.assertTrue(
                n.modules().stream().anyMatch(m -> m.id().equals(light.id())),
                "One-block lamp must commit");
            var entry =
                n.moduleGeometry.entries().stream()
                    .filter(e -> e.module().id().equals(light.id()))
                    .findFirst()
                    .orElseThrow();
            h.assertTrue(
                entry.mesh().lights().size() >= 2, "Double arm must create two working emitters");
            var pole = entry.mesh().collision().getFirst();
            var bounds = new AABB(pole.x0(), pole.y0(), pole.z0(), pole.x1(), pole.y1(), pole.z1());
            h.assertTrue(
                h.getLevel().getBlockCollisions(p, bounds).iterator().hasNext(),
                "World collision path must see lamp pole");
            var saved = RoadNetwork.load(n.save(new CompoundTag(), null), null);
            h.assertTrue(
                saved.modules().stream().anyMatch(m -> m.id().equals(rail.id())),
                "Rail must survive reload");
            p.setItemInHand(
                InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
            var undo = new CompoundTag();
            undo.putString("op", "TOOL_EDIT");
            undo.putString("action", "UNDO");
            RoadEditQueue.submit(p, undo);
            stage.incrementAndGet();
            throw new GameTestAssertException("Waiting for one-operation undo");
          }
          h.assertTrue(
              n.modules().stream().noneMatch(m -> m.roads().contains(r.id())),
              "One undo must remove the full decoration edit");
          h.assertTrue(n.road(r.id()) != null, "Undo must preserve asphalt road");
          cleanup(n, r);
        });
  }

  @GameTest(batch = "phase3_connected_route", template = "empty", timeoutTicks = 12000)
  public static void connectedRampRouteCommitsAtomicallyAndKeepsStackedDeckSeparate(
      GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
    var n = RoadNetwork.get(h.getLevel());
    var parent = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    n.put(parent);
    var start = parent.at(0, .5);
    var ramp =
        new RoadSpline(
            UUID.randomUUID(),
            p.getUUID(),
            1,
            List.of(
                new RoadControlPoint(start, 270), new RoadControlPoint(start.add(24, 6, 10), 270)),
            RoadSettings.defaults(),
            List.of());
    var connection =
        RoadConnections.plan(
            ramp,
            null,
            n.input().roads(),
            n.junctions(),
            List.of(new RoadConnections.Request(0, parent.id(), parent.revision(), 0, .5, -1)));
    connection.roads().values().forEach(n::put);
    connection.junctions().forEach(n::put);
    var a = n.road(parent.id());
    var b = n.road(ramp.id());
    var stacked =
        new RoadSpline(
            UUID.randomUUID(),
            p.getUUID(),
            1,
            parent.points().stream().map(cp -> cp.moved(cp.position().add(0, 14, 0))).toList(),
            parent.settings(),
            List.of());
    n.put(stacked);
    n.refreshGeometry();
    var route = DecorationRoute.find(n.input().roads(), n.junctions(), a.id(), .1, b.id(), .9);
    h.assertTrue(route.size() == 2, "Ramp route must use real graph connections");
    var command = new CompoundTag();
    command.putString("op", "TOOL_EDIT");
    command.putString("action", "DECORATE_NETWORK");
    var edits = new ListTag();
    for (var r : List.of(a, b)) {
      var edit =
          decorate(
              r,
              List.of(
                  DecorationSections.defaults(r.id(), "overpass", null),
                  DecorationSections.defaults(r.id(), "guardrail", null)));
      edits.add(edit);
    }
    command.put("edits", edits);
    RoadEditQueue.submit(p, command);
    var stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for route transaction");
          if (stage.get() == 0) {
            h.assertTrue(
                n.modules().stream()
                        .filter(m -> m.roads().contains(a.id()) || m.roads().contains(b.id()))
                        .count()
                    == 4,
                "Both road decoration sets must commit together");
            h.assertTrue(
                n.modules().stream().noneMatch(m -> m.roads().contains(stacked.id())),
                "Stacked road must remain independent");
            var loaded = RoadNetwork.load(n.save(new CompoundTag(), null), null);
            h.assertTrue(
                loaded.junctions().size() == n.junctions().size(),
                "Route must preserve navigation topology");
            var undo = new CompoundTag();
            undo.putString("op", "TOOL_EDIT");
            undo.putString("action", "UNDO");
            RoadEditQueue.submit(p, undo);
            stage.incrementAndGet();
            throw new GameTestAssertException("Waiting for route undo");
          }
          h.assertTrue(
              n.modules().stream()
                  .noneMatch(m -> m.roads().contains(a.id()) || m.roads().contains(b.id())),
              "One undo must remove both decoration sets");
          new ArrayList<>(n.junctions())
              .stream()
                  .filter(
                      j ->
                          j.attachments().stream()
                              .anyMatch(v -> v.road().equals(a.id()) || v.road().equals(b.id())))
                  .forEach(j -> n.removeJunction(j.id()));
          cleanup(n, a);
          cleanup(n, b);
          cleanup(n, stacked);
        });
  }

  @GameTest(batch = "phase3_invalid_height", template = "empty", timeoutTicks = 200)
  public static void worldHeightAndForeignPierDataAreValidated(GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    n.put(r);
    n.refreshGeometry();
    try {
      boolean rejected = false;
      try {
        RoadEditQueue.validateOnly(
            p,
            decorate(
                r,
                List.of(
                    new RoadModule(
                        UUID.randomUUID(),
                        "street_light",
                        List.of(r.id()),
                        Map.of("height", "10000")))));
      } catch (IllegalArgumentException e) {
        rejected = true;
      }
      h.assertTrue(rejected, "World height must reject a too-tall fixture");
      var bridge =
          DecorationSections.defaults(r.id(), "overpass", null)
              .withPiers(List.of(new RoadModule.Pier(r.at(0, .5), -60, 250, 1)));
      var result = RoadAttachments.validate(r.id(), List.of(bridge), Map.of(), Set.of()).getFirst();
      h.assertTrue(result.piers().isEmpty(), "Client-provided pier geometry must never be trusted");
      h.succeed();
    } finally {
      cleanup(n, r);
    }
  }
}
