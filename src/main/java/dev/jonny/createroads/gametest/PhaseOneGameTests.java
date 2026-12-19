package dev.jonny.createroads.gametest;

import com.mojang.authlib.GameProfile;
import dev.jonny.createroads.*;
import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class PhaseOneGameTests {
  private static ServerPlayer player(GameTestHelper h) {
    var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "PhaseOneQA"));
    p.setGameMode(GameType.CREATIVE);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var pos = h.absolutePos(BlockPos.ZERO);
    p.setPos(pos.getX() + 16, pos.getY() + 6, pos.getZ() + 16);
    return p;
  }

  private static RoadControlPoint anchor(
      GameTestHelper h, ServerPlayer p, int x, int y, int z, double yaw) {
    var pos = h.absolutePos(new BlockPos(x, y, z));
    h.getLevel().setBlockAndUpdate(pos, CreateRoads.ROAD_ANCHOR.get().defaultBlockState());
    var be = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(pos);
    be.placed(p.getUUID(), yaw);
    return be.point();
  }

  private static RoadSpline submit(
      ServerPlayer p, RoadNetwork n, AnchorConnections.Port a, AnchorConnections.Port b) {
    var road =
        new RoadSpline(
            UUID.randomUUID(),
            p.getUUID(),
            0,
            AnchorConnections.points(a, b),
            RoadSettings.defaults(),
            List.of());
    var data = new CompoundTag();
    data.putString("op", "CREATE");
    data.put("road", RoadCodec.road(road));
    data.put("connections", RoadCodec.connections(AnchorConnections.requests(a, b, n.roads())));
    data.putBoolean("autoCrossings", false);
    RoadEditQueue.submit(p, data);
    return road;
  }

  private static void cleanup(RoadNetwork n, Set<UUID> ids) {
    for (var node : List.copyOf(n.junctions()))
      if (node.attachments().stream().anyMatch(a -> ids.contains(a.road())))
        n.removeJunction(node.id());
    ids.forEach(n::removeRoad);
    n.refreshGeometry();
  }

  @GameTest(batch = "phase1_shared_parents", template = "empty", timeoutTicks = 60000)
  public static void parentBranchesAndContinuationCommitThroughTheQueue(GameTestHelper h) {
    var p = player(h);
    var n = RoadNetwork.get(h.getLevel());
    var a = anchor(h, p, 12, 4, 12, 0);
    var b = anchor(h, p, 12, 4, 48, 0);
    var c = anchor(h, p, -24, 4, 12, 90);
    var d = anchor(h, p, 48, 4, 12, 270);
    var e = anchor(h, p, 12, 4, 84, 0);
    var f = anchor(h, p, 48, 4, 48, 270);
    var pairs = List.of(List.of(a, b), List.of(a, c), List.of(a, d), List.of(b, e), List.of(b, f));
    var staged = new ArrayList<RoadSpline>();
    var step = new AtomicInteger();
    staged.add(submit(p, n, AnchorConnections.parent(a), AnchorConnections.parent(b)));
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for the authoritative connection queue");
          var expected = staged.getLast();
          var actual = n.road(expected.id());
          h.assertTrue(
              actual != null, "A→B/C/D and B→E/F must commit; invalid/duplicate point regression");
          for (var road : staged)
            h.assertTrue(
                n.road(road.id()).points().equals(road.points()),
                "Adding a branch must preserve earlier segment shapes");
          int next = step.incrementAndGet();
          if (next < pairs.size()) {
            var pair = pairs.get(next);
            staged.add(
                submit(
                    p,
                    n,
                    AnchorConnections.parent(pair.get(0)),
                    AnchorConnections.parent(pair.get(1))));
            h.assertTrue(false, "Waiting for next branch");
          }
          h.assertTrue(
              n.junctions().stream()
                  .filter(
                      j ->
                          j.position().distance(a.position()) < .01
                              || j.position().distance(b.position()) < .01)
                  .allMatch(j -> j.attachments().size() == 3),
              "Shared parents must be reusable three-arm nodes");
          var loaded = RoadNetwork.load(n.save(new CompoundTag(), null), null);
          for (var road : staged)
            h.assertTrue(
                loaded.road(road.id()).equals(n.road(road.id())), "Branch data must persist");
          cleanup(
              n, staged.stream().map(RoadSpline::id).collect(java.util.stream.Collectors.toSet()));
        });
  }

  @GameTest(batch = "phase1_child_ports", template = "empty", timeoutTicks = 60000)
  public static void bothChildDirectionsCommitWithCorrectLaneTopology(GameTestHelper h) {
    var p = player(h);
    var n = RoadNetwork.get(h.getLevel());
    var a = anchor(h, p, 8, 4, 8, 0);
    var b = anchor(h, p, 8, 4, 56, 0);
    var c = anchor(h, p, -32, 4, -16, 0);
    var d = anchor(h, p, -32, 4, 80, 0);
    var parent =
        new RoadSpline(
            UUID.randomUUID(), p.getUUID(), 1, List.of(a, b), RoadSettings.defaults(), List.of());
    n.put(parent);
    n.refreshGeometry();
    var fromChild =
        submit(
            p,
            n,
            AnchorConnections.child(parent, 0, 0, 0, RoadSettings.defaults()),
            AnchorConnections.parent(c));
    var later = new RoadSpline[1];
    var stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for child connection");
          if (stage.get() == 0) {
            h.assertTrue(n.road(fromChild.id()) != null, "Child→Parent must create a segment");
            later[0] =
                submit(
                    p,
                    n,
                    AnchorConnections.parent(d),
                    AnchorConnections.child(n.road(parent.id()), 0, 0, 1, RoadSettings.defaults()));
            stage.set(1);
            h.assertTrue(false, "Waiting for Parent→Child");
          }
          h.assertTrue(n.road(later[0].id()) != null, "Parent→Child must create a segment");
          h.assertTrue(
              n.road(parent.id()).points().equals(parent.points()),
              "Child branches preserve the parent");
          h.assertTrue(
              n.road(parent.id()).junctions().stream()
                      .map(n::junction)
                      .filter(Objects::nonNull)
                      .filter(
                          j ->
                              j.attachments().stream()
                                  .anyMatch(at -> at.road().equals(parent.id()) && at.lane() == 0))
                      .count()
                  == 2,
              "Both junctions must retain the selected child-lane identity");
          cleanup(n, Set.of(parent.id(), fromChild.id(), later[0].id()));
        });
  }

  @GameTest(batch = "phase1_placement", template = "empty", timeoutTicks = 100)
  public static void actualBlockItemPlacementStoresFacingAndStableIdentity(GameTestHelper h) {
    var p = player(h);
    for (int i = 0; i < 5; i++) {
      double yaw = new double[] {0, 90, 180, 270, 17}[i];
      var pos = h.absolutePos(new BlockPos(3 + i * 3, 4, 3));
      h.getLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
      p.setYRot((float) yaw);
      p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.ANCHOR_ITEM.get()));
      var result =
          CreateRoads.ANCHOR_ITEM
              .get()
              .useOn(
                  new UseOnContext(
                      p,
                      InteractionHand.MAIN_HAND,
                      new BlockHitResult(
                          Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false)));
      h.assertTrue(result.consumesAction(), "Real BlockItem placement must succeed");
      var be = (RoadAnchorBlockEntity) h.getLevel().getBlockEntity(pos);
      h.assertTrue(
          be != null && Math.abs(be.yaw() - Snapping.yaw(yaw, 15)) < 1e-6,
          "Parent must follow placement yaw");
      var saved = be.saveWithFullMetadata(h.getLevel().registryAccess());
      var clone = new RoadAnchorBlockEntity(pos, be.getBlockState());
      clone.loadWithComponents(saved, h.getLevel().registryAccess());
      h.assertTrue(
          clone.id().equals(be.id()) && clone.yaw() == be.yaw(),
          "Heading and anchor ID must survive saving");
      if (i == 0) {
        var n = RoadNetwork.get(h.getLevel());
        var cp = be.point();
        var target =
            new RoadControlPoint(cp.position().add(0, 0, 16), 0, 0, 0, 1, 12, UUID.randomUUID());
        var r =
            new RoadSpline(
                UUID.randomUUID(),
                p.getUUID(),
                1,
                List.of(cp, target),
                RoadSettings.defaults(),
                List.of());
        n.put(r);
        var legacy = saved.copy();
        legacy.remove("anchorId");
        be.loadWithComponents(legacy, h.getLevel().registryAccess());
        be.repairLegacyIdentity();
        h.assertTrue(
            be.id().equals(cp.anchor()),
            "Old reserved-id collisions must recover from a unique owned road reference");
        n.removeRoad(r.id());
      }
    }
    h.succeed();
  }
}
