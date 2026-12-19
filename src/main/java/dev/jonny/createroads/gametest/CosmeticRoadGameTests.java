package dev.jonny.createroads.gametest;

import com.mojang.authlib.GameProfile;
import dev.jonny.createroads.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.network.RoadEditQueue;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class CosmeticRoadGameTests {
  static net.minecraft.server.level.ServerPlayer player(GameTestHelper h) {
    var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "CosmeticQA"));
    p.setGameMode(GameType.CREATIVE);
    p.setItemInHand(
        net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var o = h.absolutePos(BlockPos.ZERO);
    p.setPos(o.getX() + .5, o.getY() + 5, o.getZ() + .5);
    return p;
  }

  static RoadSpline road(GameTestHelper h, UUID owner, int lanes) {
    var o = h.absolutePos(BlockPos.ZERO);
    return new RoadSpline(
        UUID.randomUUID(),
        owner,
        1,
        List.of(
            new RoadControlPoint(new V3(o.getX() + .5, o.getY() + 3, o.getZ() - 20 + .5), 0),
            new RoadControlPoint(new V3(o.getX() + .5, o.getY() + 3, o.getZ() + 20 + .5), 0)),
        new RoadSettings(lanes, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50)
            .withTrafficSide(RoadSettings.TrafficSide.LEFT),
        List.of());
  }

  @GameTest(
      batch = "roads_async_conversionsurvivessettingsapplyandqueuededit",
      template = "empty",
      timeoutTicks = 12000)
  public static void conversionSurvivesSettingsApplyAndQueuedEdit(GameTestHelper h) {
    var p = player(h);
    var n = RoadNetwork.get(h.getLevel());
    var road = road(h, p.getUUID(), 2);
    n.put(road);
    n.refreshGeometry();
    var bulk = new CompoundTag();
    bulk.putString("op", "BULK_TRAFFIC");
    bulk.putString("trafficSide", "RIGHT");
    bulk.putInt("radius", 64);
    bulk.putUUID("requestId", UUID.randomUUID());
    RoadEditQueue.submit(p, bulk);
    var updated =
        new RoadSpline(
            road.id(),
            road.owner(),
            road.revision(),
            road.points(),
            road.settings().withTrafficSide(RoadSettings.TrafficSide.RIGHT),
            road.junctions());
    var apply = new CompoundTag();
    apply.putString("op", "UPDATE");
    apply.put("road", RoadCodec.road(updated));
    apply.putBoolean("settingsOnly", true);
    apply.putUUID("requestId", UUID.randomUUID());
    RoadEditQueue.submit(p, apply);
    h.succeedWhen(
        () -> {
          h.assertTrue(
              !RoadEditQueue.busy(p), "Waiting for background conversion and queued Apply");
          h.assertTrue(
              n.road(road.id()).settings().trafficSide() == RoadSettings.TrafficSide.RIGHT,
              "Apply must not cancel traffic conversion");
          h.assertTrue(
              n.road(road.id()).revision() >= 3,
              "Both jobs must commit, rebasing metadata-only edit");
          n.removeRoad(road.id());
          n.refreshGeometry();
        });
  }

  @GameTest(
      batch = "roads_async_conversioncontinuesafterswitchingitems",
      template = "empty",
      timeoutTicks = 12000)
  public static void conversionContinuesAfterSwitchingItems(GameTestHelper h) {
    var p = player(h);
    var n = RoadNetwork.get(h.getLevel());
    var road = road(h, p.getUUID(), 2);
    n.put(road);
    n.refreshGeometry();
    var bulk = new CompoundTag();
    bulk.putString("op", "BULK_TRAFFIC");
    bulk.putString("trafficSide", "RIGHT");
    bulk.putInt("radius", 64);
    RoadEditQueue.submit(p, bulk);
    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for conversion without held tool");
          h.assertTrue(
              n.road(road.id()).settings().trafficSide() == RoadSettings.TrafficSide.RIGHT,
              "Switching items must not cancel conversion");
          n.removeRoad(road.id());
          n.refreshGeometry();
        });
  }

  @GameTest(
      batch = "roads_async_paintrollersavescolorandjapanesestencil",
      template = "empty",
      timeoutTicks = 12000)
  public static void paintRollerSavesColorAndJapaneseStencil(GameTestHelper h) {
    var p = player(h);
    p.setItemInHand(
        net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var n = RoadNetwork.get(h.getLevel());
    var road = road(h, p.getUUID(), 2);
    n.put(road);
    n.refreshGeometry();
    var paint =
        new RoadPaint(
            14,
            15,
            0,
            .5,
            RoadPaint.Stripe.DOUBLE,
            true,
            true,
            List.of(
                new RoadPaint.Stencil(
                    UUID.randomUUID(), RoadPaint.Kind.TEXT, 0, 0, .5, 1, false, 0, "止まれ")));
    var request = new CompoundTag();
    request.putString("op", "PAINT");
    request.putUUID("id", road.id());
    request.putLong("revision", 1);
    request.put("paint", RoadCodec.paint(paint));
    RoadEditQueue.submit(p, request);
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for paint publication");
          h.assertTrue(n.road(road.id()).paint().equals(paint), "Paint must be authoritative");
          var restored = RoadNetwork.load(n.save(new CompoundTag(), null), null);
          h.assertTrue(restored.road(road.id()).paint().equals(paint), "Paint must persist");
          n.removeRoad(road.id());
          n.refreshGeometry();
        });
  }

  @GameTest(
      batch = "roads_async_onrampbranchesfromchildandtravelstowardhighway",
      template = "empty",
      timeoutTicks = 12000)
  public static void onRampBranchesFromChildAndTravelsTowardHighway(GameTestHelper h) {
    var p = player(h);
    var n = RoadNetwork.get(h.getLevel());
    var parent = road(h, p.getUUID(), 4);
    n.put(parent);
    n.refreshGeometry();
    var hit = parent.nearest(parent.at(0, .5));
    var spec = new RampBuilder.Spec(0, 16, 30, true, false);
    var settings =
        new RoadSettings(
            1,
            3,
            .5,
            RoadSettings.Surface.ASPHALT,
            false,
            true,
            1,
            15,
            1,
            0,
            50,
            new RoadMarkings(false, false, false));
    var child =
        new RoadSpline(
            UUID.randomUUID(),
            p.getUUID(),
            0,
            RampBuilder.seed(parent, hit, spec, settings),
            settings,
            List.of(),
            RoadPaint.defaults(),
            -1);
    var request = new CompoundTag();
    request.putString("op", "BRANCH");
    request.put("road", RoadCodec.road(child));
    request.put("ramp", RampBuilder.encode(spec));
    request.put(
        "connections",
        RoadCodec.connections(
            List.of(
                new RoadConnections.Request(
                    0, parent.id(), parent.revision(), hit.segment(), hit.t(), 0))));
    RoadEditQueue.submit(p, request);
    var stage = new java.util.concurrent.atomic.AtomicInteger();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for ramp");
          var built = n.road(child.id());
          h.assertTrue(built != null, "Ramp must commit");
          if (stage.get() == 0) {
            h.assertTrue(
                built.laneDirection(0) == -1,
                "On-ramp traffic leads to its first point at highway");
            h.assertTrue(
                n.modules().stream()
                    .anyMatch(m -> m.type().equals("ramp") && m.roads().contains(child.id())),
                "Ramp module must reference parent and branch");
            h.assertTrue(
                n.junctions().stream()
                    .anyMatch(
                        j ->
                            j.kind().equals("RAMP")
                                && j.attachments().stream()
                                    .anyMatch(a -> a.road().equals(parent.id()) && a.lane() == 0)),
                "Connection must retain child lane topology");
            var module =
                n.modules().stream()
                    .filter(m -> m.type().equals("ramp") && m.roads().contains(child.id()))
                    .findFirst()
                    .orElseThrow();
            var edit = new CompoundTag();
            edit.putString("op", "RAMP_UPDATE");
            edit.putUUID("module", module.id());
            edit.putLong("revision", built.revision());
            edit.putLong("parentRevision", n.road(parent.id()).revision());
            edit.putInt("segment", 0);
            edit.putDouble("t", .6);
            edit.put("ramp", RampBuilder.encode(new RampBuilder.Spec(0, 8, 45, false, true)));
            RoadEditQueue.submit(p, edit);
            stage.set(1);
            h.assertTrue(false, "Waiting for merge reconfiguration");
          }
          h.assertTrue(built.laneDirection(0) == 1, "Reconfigured off-ramp must travel outward");
          h.assertTrue(
              built.points().size() == 3, "Added auxiliary lane must change the merge geometry");
          h.assertTrue(
              n.road(parent.id()).points().equals(parent.points()),
              "Repositioning a merge must preserve highway control points");
          var attachment = n.junction(built.junctions().getFirst()).attachments().getFirst();
          h.assertTrue(
              Math.abs(attachment.t() - .6) < .00001,
              "Merge must move to the new parent parameter");
          var invalid = new CompoundTag();
          invalid.putString("op", "UPDATE");
          invalid.put(
              "road",
              RoadCodec.road(
                  new RoadSpline(
                      built.id(),
                      built.owner(),
                      built.revision(),
                      built.points(),
                      RoadSettings.defaults(),
                      built.junctions(),
                      built.paint(),
                      built.oneWayDirection())));
          RoadEditQueue.submit(p, invalid);
          h.assertTrue(
              !RoadEditQueue.busy(p) && n.road(built.id()).settings().lanes() == 1,
              "Reject a bidirectional lane count on a one-way ramp module");
          // Fixture cleanup (normal deletion is tested elsewhere).
          for (var id : built.junctions()) n.removeJunction(id);
          n.removeRoad(child.id());
          n.removeRoad(parent.id());
          for (var m : List.copyOf(n.modules()))
            if (m.roads().contains(child.id())) n.removeModule(m.id());
          n.refreshGeometry();
        });
  }
}
