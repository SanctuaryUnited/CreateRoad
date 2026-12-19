package dev.jonny.createroads.gametest;

import com.mojang.authlib.GameProfile;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.network.RoadEditQueue;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class QueuedRoadGameTests {
  private static net.minecraft.server.level.ServerPlayer player(GameTestHelper h) {
    var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "QueuedRoadQA"));
    p.setGameMode(GameType.CREATIVE);
    p.setItemInHand(
        net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    var o = h.absolutePos(BlockPos.ZERO);
    p.setPos(o.getX() + 8.5, o.getY() + 6, o.getZ() + 8.5);
    return p;
  }

  private static RoadSpline road(GameTestHelper h, UUID owner, double shift, boolean horizontal) {
    var o = h.absolutePos(BlockPos.ZERO);
    double x = o.getX() + 8.5 + shift, y = o.getY() + 4, z = o.getZ() + 8.5;
    return new RoadSpline(
        UUID.randomUUID(),
        owner,
        1,
        List.of(
            new RoadControlPoint(
                new V3(horizontal ? x - 7 : x, y, horizontal ? z : z - 7), horizontal ? 270 : 0),
            new RoadControlPoint(
                new V3(horizontal ? x + 7 : x, y, horizontal ? z : z + 7), horizontal ? 270 : 0)),
        RoadSettings.defaults(),
        List.of());
  }

  // GameTestServer advances ticks without real-time pacing; allow workers wall-clock time.
  @GameTest(
      batch = "roads_async_queuedintersectioncreationanddeletioncommitcollisiontogether",
      template = "empty",
      timeoutTicks = 6000)
  public static void queuedIntersectionCreationAndDeletionCommitCollisionTogether(
      GameTestHelper h) {
    var p = player(h);
    var parent = road(h, p.getUUID(), 0, false);
    var child = road(h, p.getUUID(), 0, true);
    var n = RoadNetwork.get(h.getLevel());
    n.put(parent);
    n.refreshGeometry();
    var request = new CompoundTag();
    request.putString("op", "CREATE");
    request.put("road", RoadCodec.road(child));
    request.putBoolean("autoCrossings", true);
    RoadEditQueue.submit(p, request);
    h.assertTrue(
        n.road(child.id()) == null,
        "Queued edit must not mutate the network before preparation finishes");
    AtomicInteger stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for geometry worker and atomic commit");
          if (stage.get() == 0) {
            var built = n.road(child.id());
            h.assertTrue(
                built != null && built.junctions().size() == 1,
                "Worker must create real intersection topology");
            h.assertTrue(
                n.geometry.patches().size() > 0, "Junction mesh must already exist at commit");
            V3 point = built.at(0, .7);
            p.setPos(point.x(), point.y() + 2, point.z());
            p.move(MoverType.SELF, new Vec3(0, -3, 0));
            h.assertTrue(
                Math.abs(p.getY() - point.y() - RoadMeshBuilder.SURFACE_OFFSET) < .1,
                "Committed road must already have server collision");
            var delete = new CompoundTag();
            delete.putString("op", "DELETE");
            delete.putUUID("id", built.id());
            delete.putLong("revision", built.revision());
            RoadEditQueue.submit(p, delete);
            stage.set(1);
            h.assertTrue(false, "Waiting for queued deletion");
          }
          h.assertTrue(n.road(child.id()) == null, "Queued deletion must remove road");
          h.assertTrue(
              n.road(parent.id()).junctions().isEmpty(),
              "Surviving parent must lose removed junction reference");
          n.removeRoad(parent.id());
          n.refreshGeometry();
        });
  }

  @GameTest(
      batch = "roads_async_nearbytrafficrunsinbatchesandskipsotherowners",
      template = "empty",
      timeoutTicks = 6000)
  public static void nearbyTrafficRunsInBatchesAndSkipsOtherOwners(GameTestHelper h) {
    var p = player(h);
    var n = RoadNetwork.get(h.getLevel());
    List<RoadSpline> fixtures = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      var r = road(h, i == 9 ? UUID.randomUUID() : p.getUUID(), i * .5, false);
      r =
          new RoadSpline(
              r.id(),
              r.owner(),
              1,
              r.points(),
              r.settings().withTrafficSide(RoadSettings.TrafficSide.LEFT),
              r.junctions());
      fixtures.add(r);
      n.put(r);
    }
    n.refreshGeometry();
    var request = new CompoundTag();
    request.putString("op", "BULK_TRAFFIC");
    request.putInt("radius", 16);
    request.putString("trafficSide", "RIGHT");
    RoadEditQueue.submit(p, request);
    h.assertTrue(
        fixtures.stream()
            .allMatch(
                r -> n.road(r.id()).settings().trafficSide() == RoadSettings.TrafficSide.LEFT),
        "Bulk submit must not synchronously convert roads");
    h.succeedWhen(
        () -> {
          h.assertTrue(!RoadEditQueue.busy(p), "Waiting for all conversion batches");
          for (int i = 0; i < fixtures.size(); i++) {
            var old = fixtures.get(i);
            var r = n.road(old.id());
            h.assertTrue(
                r.settings().trafficSide()
                    == (i == 9 ? RoadSettings.TrafficSide.LEFT : RoadSettings.TrafficSide.RIGHT),
                "Only eligible owned roads should convert");
            h.assertTrue(
                r.points().equals(old.points()) && r.junctions().equals(old.junctions()),
                "Conversion must preserve spline positions and graph");
          }
          var restored = RoadNetwork.load(n.save(new CompoundTag(), null), null);
          h.assertTrue(
              restored.road(fixtures.getFirst().id()).settings().trafficSide()
                  == RoadSettings.TrafficSide.RIGHT,
              "Traffic side must survive world persistence");
          fixtures.forEach(r -> n.removeRoad(r.id()));
          n.refreshGeometry();
        });
  }

  @GameTest(
      batch = "roads_async_cancelqueuedbulkandrejectinvalidradiuswithoutchanges",
      template = "empty",
      timeoutTicks = 60)
  public static void cancelQueuedBulkAndRejectInvalidRadiusWithoutChanges(GameTestHelper h) {
    var p = player(h);
    var n = RoadNetwork.get(h.getLevel());
    var r = road(h, p.getUUID(), 0, false);
    n.put(r);
    n.refreshGeometry();
    var bad = new CompoundTag();
    bad.putString("op", "BULK_TRAFFIC");
    bad.putInt("radius", 1000000);
    bad.putString("trafficSide", "LEFT");
    RoadEditQueue.submit(p, bad);
    h.assertTrue(!RoadEditQueue.busy(p), "Invalid bulk radius must never enter queue");
    bad.putInt("radius", 16);
    RoadEditQueue.submit(p, bad);
    var cancel = new CompoundTag();
    cancel.putString("op", "CANCEL_JOB");
    RoadEditQueue.submit(p, cancel);
    h.assertTrue(!RoadEditQueue.busy(p), "Cancel must remove queued work");
    h.assertTrue(n.road(r.id()).equals(r), "Canceled job must not publish a result");
    n.removeRoad(r.id());
    n.refreshGeometry();
    h.succeed();
  }
}
