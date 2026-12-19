package dev.jonny.createroads.gametest;

import com.mojang.authlib.GameProfile;
import dev.jonny.createroads.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.paint.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class PavementGameTests {
  @GameTest(batch = "pavement_two_way_taper", template = "empty", timeoutTicks = 60000)
  public static void twoWayTaperBuildsPersistsAndUndoesThroughTheHammerQueue(GameTestHelper h) {
    var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "TaperQA"));
    player.setGameMode(GameType.CREATIVE);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var pos = h.absolutePos(new BlockPos(8, 6, 8));
    player.setPos(pos.getX(), pos.getY() + 2, pos.getZ());
    var r =
        new RoadSpline(
            UUID.randomUUID(),
            player.getUUID(),
            0,
            List.of(
                new RoadControlPoint(new V3(pos.getX() + .5, pos.getY(), pos.getZ() + .5), 0),
                new RoadControlPoint(new V3(pos.getX() + .5, pos.getY() + 3, pos.getZ() + 64.5), 0)),
            RoadSettings.defaults().withProfile(0, 3, 48).withTransitionSide(1),
            List.of());
    var tag = new CompoundTag();
    tag.putString("op", "CREATE");
    tag.put("road", RoadCodec.road(r));
    RoadEditQueue.validateOnly(player, tag);
    RoadEditQueue.submit(player, tag);
    var net = RoadNetwork.get(h.getLevel());
    var stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(player), "Waiting for Hammer queue");
          if (stage.get() == 0) {
            var built = net.road(r.id());
            h.assertTrue(
                built != null && built.settings().flow() == 0,
                "Two-way taper must commit without changing its traffic mode");
            h.assertTrue(
                built.points().equals(r.points())
                    && built.laneDirection(0) == 1
                    && built.laneDirection(2) == -1,
                "Authored endpoints and opposing directions remain");
            var loaded =
                RoadNetwork.load(
                        net.save(new CompoundTag(), h.getLevel().registryAccess()),
                        h.getLevel().registryAccess())
                    .road(r.id());
            h.assertTrue(loaded.equals(built), "Taper must survive world serialization");
            var undo = new CompoundTag();
            undo.putString("op", "TOOL_EDIT");
            undo.putString("action", "UNDO");
            RoadEditQueue.submit(player, undo);
            stage.set(1);
            h.fail("Waiting for Hammer undo");
          }
          h.assertTrue(net.road(r.id()) == null, "Undo must remove the newly created taper");
        });
  }

  @GameTest(batch = "pavement_queue", template = "empty", timeoutTicks = 60000)
  public static void rollerAppliesPersistsAndUndoesWithoutMovingRoads(GameTestHelper h) {
    var player =
        FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "PavementQA"));
    player.setGameMode(GameType.CREATIVE);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
    var pos = h.absolutePos(new BlockPos(8, 6, 8));
    player.setPos(pos.getX(), pos.getY() + 2, pos.getZ());
    var r =
        new RoadSpline(
            UUID.randomUUID(),
            player.getUUID(),
            1,
            List.of(
                new RoadControlPoint(new V3(pos.getX(), pos.getY(), pos.getZ()), 0),
                new RoadControlPoint(new V3(pos.getX(), pos.getY() + 3, pos.getZ() + 64), 0)),
            RoadSettings.defaults(),
            List.of());
    var net = RoadNetwork.get(h.getLevel());
    net.put(r);
    net.refreshGeometry();
    var art =
        RoadArtwork.EMPTY
            .withCoat(new RoadArtwork.Coat(UUID.randomUUID(), 0, .1, .9, 14))
            .withDecal(
                new RoadArtwork.Decal(
                    UUID.randomUUID(),
                    RoadArtwork.Symbol.STRAIGHT_RIGHT,
                    0,
                    .4,
                    1,
                    0,
                    0,
                    0,
                    .2,
                    false,
                    ""))
            .withCrossing(
                new RoadArtwork.Crossing(
                    UUID.randomUUID(),
                    RoadArtwork.CrossingStyle.LADDER,
                    .7,
                    0,
                    1,
                    3,
                    .6,
                    .6,
                    0,
                    0,
                    true,
                    2,
                    false));
    var tag = new CompoundTag();
    tag.putString("op", "TOOL_EDIT");
    tag.putString("action", "PAINT");
    tag.putUUID("id", r.id());
    tag.putLong("revision", 1);
    tag.put("paint", RoadCodec.paint(r.paint().withArtwork(art)));
    RoadEditQueue.validateOnly(player, tag);
    RoadEditQueue.submit(player, tag);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(player), "Waiting for queued paint edit");
          var current = net.road(r.id());
          if (stage.get() == 0) {
            h.assertTrue(
                current.paint().artwork().equals(art),
                "Roller paint must commit through real worker/queue");
            h.assertTrue(
                current.points().equals(r.points()) && current.settings().equals(r.settings()),
                "Painting cannot change road geometry");
            h.assertTrue(
                RoadNetwork.load(
                        net.save(new CompoundTag(), h.getLevel().registryAccess()),
                        h.getLevel().registryAccess())
                    .road(r.id())
                    .paint()
                    .artwork()
                    .equals(art),
                "Artwork must survive world serialization");
            player.setItemInHand(
                InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
            boolean stale = false;
            try {
              RoadEditQueue.validateOnly(player, tag);
            } catch (IllegalArgumentException e) {
              stale = true;
            }
            h.assertTrue(stale, "Old paint revision must be rejected");
            var undo = new CompoundTag();
            undo.putString("op", "TOOL_EDIT");
            undo.putString("action", "UNDO");
            RoadEditQueue.submit(player, undo);
            stage.set(1);
            h.fail("Waiting for undo");
          }
          h.assertTrue(
              current.paint().equals(r.paint()), "Undo must restore only this road's appearance");
          net.removeRoad(r.id());
          net.refreshGeometry();
        });
  }

  @GameTest(batch = "pavement_permissions", template = "empty")
  public static void paintRequiresRollerOwnershipAndExistingLanes(GameTestHelper h) {
    var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "PaintGuardQA"));
    p.setGameMode(GameType.CREATIVE);
    var at = h.absolutePos(new BlockPos(4, 4, 4));
    p.setPos(at.getX(), at.getY() + 2, at.getZ());
    var r =
        new RoadSpline(
            UUID.randomUUID(),
            p.getUUID(),
            1,
            List.of(
                new RoadControlPoint(new V3(at.getX(), at.getY(), at.getZ()), 0),
                new RoadControlPoint(new V3(at.getX(), at.getY(), at.getZ() + 32), 0)),
            RoadSettings.defaults(),
            List.of());
    var n = RoadNetwork.get(h.getLevel());
    n.put(r);
    n.refreshGeometry();
    var t = new CompoundTag();
    t.putString("op", "TOOL_EDIT");
    t.putString("action", "PAINT");
    t.putUUID("id", r.id());
    t.putLong("revision", 1);
    t.put("paint", RoadCodec.paint(r.paint()));
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    boolean rejected = false;
    try {
      RoadEditQueue.validateOnly(p, t);
    } catch (IllegalArgumentException e) {
      rejected = true;
    }
    h.assertTrue(rejected, "Hammer cannot impersonate a Paint Roller");
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
    t.put(
        "paint",
        RoadCodec.paint(
            r.paint()
                .withArtwork(
                    RoadArtwork.EMPTY.withCoat(
                        new RoadArtwork.Coat(UUID.randomUUID(), 9, 0, 1, 1)))));
    rejected = false;
    try {
      RoadEditQueue.validateOnly(p, t);
    } catch (IllegalArgumentException e) {
      rejected = true;
    }
    h.assertTrue(rejected, "Nonexistent lanes must be rejected without changing road data");
    h.assertTrue(n.road(r.id()).equals(r), "Rejected edits must be inert");
    n.removeRoad(r.id());
    n.refreshGeometry();
    h.succeed();
  }
}
