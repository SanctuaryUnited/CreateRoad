package dev.jonny.createroads.gametest;

import dev.jonny.createroads.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class LightingGameTests {
  private static CompoundTag attachments(RoadSpline r, List<RoadModule> modules) {
    var t = new CompoundTag();
    t.putString("op", "ATTACHMENTS");
    t.putUUID("id", r.id());
    t.putLong("revision", r.revision());
    var tags = new ListTag();
    modules.forEach(m -> tags.add(RoadCodec.module(m)));
    t.put("decorations", tags);
    return t;
  }

  private static RoadModule lamp(RoadSpline r) {
    return new RoadModule(
        UUID.randomUUID(), "street_light", List.of(r.id()), Map.of("side", "LEFT", "height", "5"));
  }

  private static BlockPos node(RoadNetwork n, RoadModule m) {
    var l =
        n.moduleGeometry.entries().stream()
            .filter(e -> e.module().id().equals(m.id()))
            .findFirst()
            .orElseThrow()
            .mesh()
            .lights()
            .getFirst();
    return BlockPos.containing(l.position().x(), l.position().y(), l.position().z());
  }

  private static void cleanup(RoadNetwork n, RoadSpline r) {
    new ArrayList<>(n.modules())
        .stream().filter(m -> m.roads().contains(r.id())).forEach(m -> n.removeModule(m.id()));
    n.removeRoad(r.id());
    n.refreshGeometry();
  }

  @GameTest(batch = "streetlight_clock", template = "empty", timeoutTicks = 200)
  public static void streetlightsFollowClockAndTunnelLightStaysOn(GameTestHelper h) {
    var level = h.getLevel();
    long originalTime = level.getDayTime();
    var player = CosmeticRoadGameTests.player(h);
    var net = RoadNetwork.get(level);
    var road = CosmeticRoadGameTests.road(h, player.getUUID(), 2);
    var street = lamp(road);
    var shell = new RoadModule(UUID.randomUUID(), "tunnel", List.of(road.id()),
        Map.of("style", "CONCRETE_BOX", "height", "6"));
    var interior = new RoadModule(UUID.randomUUID(), "tunnel_light", List.of(road.id()),
        Map.of("lightStyle", "BULKHEAD", "side", "RIGHT"));
    level.setDayTime(6000);
    net.put(road);
    net.put(street);
    net.put(shell);
    net.put(interior);
    net.refreshGeometry();
    var exteriorNode = node(net, street);
    var interiorNode = node(net, interior);
    h.startSequence().thenIdle(6)
        .thenExecute(() -> {
          h.assertTrue(level.getBlockState(exteriorNode).isAir(), "Streetlight off during the day");
          h.assertTrue(level.getBlockState(interiorNode).is(Blocks.LIGHT), "Tunnel lighting on during the day");
          level.setDayTime(18000);
        }).thenIdle(7).thenExecute(() -> {
          h.assertTrue(level.getBlockState(exteriorNode).is(Blocks.LIGHT), "Streetlight on after dusk");
          h.assertTrue(level.getBrightness(LightLayer.BLOCK, exteriorNode.below()) > 0, "Night lamp casts block light");
          level.setDayTime(2000);
        }).thenIdle(7).thenExecute(() -> {
          h.assertTrue(level.getBlockState(exteriorNode).isAir(), "Owned streetlight node is removed at dawn");
          h.assertTrue(level.getBlockState(interiorNode).is(Blocks.LIGHT), "Tunnel remains lit at dawn");
          cleanup(net, road);
          level.setDayTime(originalTime);
        }).thenSucceed();
  }

  @GameTest(
      batch = "roads_async_attachmentgallerylightscommit",
      template = "empty",
      timeoutTicks = 12000)
  public static void attachmentGalleryLightsCommit(GameTestHelper h) {
    long savedTime = h.getLevel().getDayTime();
    h.getLevel().setDayTime(18000);
    var p = CosmeticRoadGameTests.player(h);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    n.put(r);
    n.refreshGeometry();
    var m = lamp(r);
    var shell =
        new RoadModule(
            UUID.randomUUID(),
            "tunnel",
            List.of(r.id()),
            Map.of("style", "CONCRETE_BOX", "height", "6"));
    var interior =
        new RoadModule(
            UUID.randomUUID(),
            "tunnel_light",
            List.of(r.id()),
            Map.of("lightStyle", "BULKHEAD", "side", "RIGHT"));
    RoadEditQueue.submit(p, attachments(r, List.of(m, shell, interior)));
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for atomic attachment edit");
          h.assertTrue(
              n.road(r.id()).revision() == r.revision() + 1,
              "Attachment edit must increment revision");
          h.assertTrue(
              n.modules().containsAll(List.of(m, shell, interior)),
              "Roller must commit structures and lights together");
          var pos = node(n, m);
          h.assertTrue(
              h.getLevel().getBlockState(pos).is(Blocks.LIGHT),
              "Fixture must create real vanilla light");
          h.assertTrue(
              h.getLevel().getBrightness(LightLayer.BLOCK, pos.below()) > 0,
              "Nearby air must receive actual block light");
          var loaded = RoadNetwork.load(n.save(new CompoundTag(), null), null);
          h.assertTrue(
              loaded.modules().containsAll(List.of(m, shell, interior)),
              "New modules must survive serialization");
          cleanup(n, r);
          h.getLevel().setDayTime(savedTime);
        });
  }

  @GameTest(batch = "roads_async_sharedlightnodecleanup", template = "empty", timeoutTicks = 400)
  public static void sharedLightNodeCleanup(GameTestHelper h) {
    long savedTime = h.getLevel().getDayTime();
    h.getLevel().setDayTime(18000);
    var p = CosmeticRoadGameTests.player(h);
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    var a = lamp(r);
    var b = new RoadModule(UUID.randomUUID(), a.type(), a.roads(), a.parameters());
    n.put(r);
    n.put(a);
    n.put(b);
    n.refreshGeometry();
    var pos = node(n, a);
    h.runAfterDelay(
        15,
        () -> {
          h.assertTrue(
              h.getLevel().getBlockState(pos).is(Blocks.LIGHT), "Shared fixture must illuminate");
          n.removeModule(a.id());
          n.refreshGeometry();
          h.runAfterDelay(
              10,
              () -> {
                h.assertTrue(
                    h.getLevel().getBlockState(pos).is(Blocks.LIGHT),
                    "Removing one fixture must retain shared light");
                n.removeModule(b.id());
                n.refreshGeometry();
                h.runAfterDelay(
                    10,
                    () -> {
                      h.assertTrue(
                          h.getLevel().getBlockState(pos).isAir(),
                          "Last fixture must clean up its node");
                      cleanup(n, r);
                      h.getLevel().setDayTime(savedTime);
                      h.succeed();
                    });
              });
        });
  }

  @GameTest(
      batch = "roads_async_lightsneverreplaceplayerblocks",
      template = "empty",
      timeoutTicks = 300)
  public static void lightsNeverReplacePlayerBlocks(GameTestHelper h) {
    long savedTime = h.getLevel().getDayTime();
    h.getLevel().setDayTime(18000);
    var p = CosmeticRoadGameTests.player(h);
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    var m = lamp(r);
    n.put(r);
    n.put(m);
    n.refreshGeometry();
    var pos = node(n, m);
    h.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
    h.runAfterDelay(
        15,
        () -> {
          h.assertTrue(
              h.getLevel().getBlockState(pos).is(Blocks.STONE),
              "Lighting must not overwrite terrain");
          h.getLevel().setBlock(pos, Blocks.LIGHT.defaultBlockState(), 3);
          cleanup(n, r);
          h.runAfterDelay(
              10,
              () -> {
                h.assertTrue(
                    h.getLevel().getBlockState(pos).is(Blocks.LIGHT),
                    "Cleanup must not remove unowned player lights");
                h.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                h.getLevel().setDayTime(savedTime);
                h.succeed();
              });
        });
  }

  @GameTest(
      batch = "roads_async_newroadattachmentswithtool",
      template = "empty",
      timeoutTicks = 12000)
  public static void newRoadAttachmentsWithTool(GameTestHelper h) {
    var p = CosmeticRoadGameTests.player(h);
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    var m = lamp(r);
    var t = new CompoundTag();
    t.putString("op", "CREATE");
    t.put("road", RoadCodec.road(r));
    var tags = new ListTag();
    tags.add(RoadCodec.module(m));
    t.put("modules", tags);
    RoadEditQueue.submit(p, t);
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for road and preset attachments");
          h.assertTrue(
              n.road(r.id()) != null && n.modules().contains(m),
              "New spline construction must create configured light modules");
          cleanup(n, r);
        });
  }
}
