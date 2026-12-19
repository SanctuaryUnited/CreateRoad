package dev.jonny.createroads.gametest;

import dev.jonny.createroads.collision.RoadCollisionAccess;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;

/** World queries used by packet validation must agree with Entity.move. */
@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class WorldCollisionGameTests {
  @GameTest(batch = "roads_assisted_decor_collision", template = "empty", timeoutTicks = 100)
  public static void engagedAssistSkipsDecorOnly(GameTestHelper h) {
    var level = h.getLevel();
    var driver = h.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
    var network = RoadNetwork.get(level);
    var road = CosmeticRoadGameTests.road(h, driver.getUUID(), 2);
    var points = new ArrayList<>(road.points());
    var last = points.getLast();
    points.set(points.size() - 1, new RoadControlPoint(last.position().add(12,0,0),330));
    road = new RoadSpline(road.id(),road.owner(),road.revision(),points,road.settings(),List.of());
    var barrier = new RoadModule(UUID.randomUUID(),"barrier",List.of(road.id()),
        Map.of("from",".1","to",".75","side","LEFT","decorStyle","SOLID"));
    network.put(road);
    network.put(barrier);
    network.refreshGeometry();
    var car = com.sanctuary.roads.VehicleRegistration.TEST_COUPE.get().create(level);
    try {
      var path = new RoadPath(road);
      var sample = path.at(11);
      int lane = road.laneDirection(0) == 1 ? 0 : 1;
      var point = RoadMeshBuilder.edge(sample,path.laneOffset(lane,sample),.02);
      var rail = around(RoadMeshBuilder.edge(sample,road.settings().width()/2-.1,.5),.09);
      var deck = around(RoadMeshBuilder.edge(sample,0,-.06),.08);
      var wall = h.absolutePos(new net.minecraft.core.BlockPos(8,9,8));
      level.setBlockAndUpdate(wall,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
      var block = new AABB(wall).deflate(.1);
      car.moveTo(point.x(),point.y(),point.z(),
          (float)road.points().getFirst().yaw(),0);
      h.assertTrue(driver.startRiding(car,true),"Driver mounts for the assist tick");
      car.setOnGround(true);
      car.setAssist(true);
      h.assertTrue(!level.noCollision(car,rail),"Assist waiting for lane lock still sees the guardrail");
      car.acceptInput(1,0,false,false);
      car.tick();
      h.assertTrue(car.ignoresRoadsideDecor(),"The conventional lane guide engaged");
      h.assertTrue(!level.getBlockCollisions(car,rail).iterator().hasNext(),"Lane-locked car skips roadside décor");
      h.assertTrue(level.getBlockCollisions(car,deck).iterator().hasNext(),"Lane-locked car still sees the deck");
      h.assertTrue(level.getBlockCollisions(car,block).iterator().hasNext(),"Lane-locked car still sees vanilla blocks");
      h.assertTrue(level.getBlockCollisions(driver,rail).iterator().hasNext(),"Players still collide with décor");
      car.setAssist(false);
      h.assertTrue(level.getBlockCollisions(car,rail).iterator().hasNext(),"Switching assist off restores décor collision");
      h.succeed();
    } finally {
      driver.stopRiding();
      car.discard();
      network.removeModule(barrier.id());
      network.removeRoad(road.id());
      network.refreshGeometry();
    }
  }

  @GameTest(batch = "roads_world_collision_packets", template = "empty", timeoutTicks = 100)
  public static void creativePlayerPacketsCannotEnterGuardrailOrRoadDeck(GameTestHelper h) {
    var n = RoadNetwork.get(h.getLevel());
    var p = CosmeticRoadGameTests.player(h);
    p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
    p.noPhysics = false;
    p.getAbilities().flying = false;
    var r = CosmeticRoadGameTests.road(h, p.getUUID(), 2);
    var rail =
        new RoadModule(
            UUID.randomUUID(),
            "barrier",
            List.of(r.id()),
            Map.of("from", ".1", "to", ".4", "side", "LEFT", "decorStyle", "SOLID"));
    var originalConnection = p.connection;
    n.put(r);
    n.put(rail);
    n.refreshGeometry();
    try {
      var sample = new RoadPath(r).at(10);
      var start =
          RoadMeshBuilder.edge(
              sample, r.settings().width() / 2 - 1.2, RoadMeshBuilder.SURFACE_OFFSET);
      var target =
          RoadMeshBuilder.edge(
              sample, r.settings().width() / 2 - .1, RoadMeshBuilder.SURFACE_OFFSET);
      p.setPos(start.x(), start.y(), start.z());
      var listener = new PacketListener(h.getLevel().getServer(), p);
      h.getLevel().addNewPlayer(p);
      listener.handleMovePlayer(
          new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(
              target.x(), target.y(), target.z(), true));
      h.assertTrue(
          p.position()
                  .distanceTo(new net.minecraft.world.phys.Vec3(target.x(), target.y(), target.z()))
              > .25,
          "Actual creative movement packet must not overwrite guardrail collision");

      n.put(
          new RoadModule(
              rail.id(),
              "guardrail",
              List.of(r.id()),
              Map.of("from", ".1", "to", ".4", "side", "LEFT", "decorStyle", "STEEL")));
      n.refreshGeometry();
      p.setPos(start.x(), start.y(), start.z());
      listener = new PacketListener(h.getLevel().getServer(), p);
      listener.handleMovePlayer(
          new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(
              target.x(), target.y(), target.z(), true));
      h.assertTrue(
          p.position()
                  .distanceTo(new net.minecraft.world.phys.Vec3(target.x(), target.y(), target.z()))
              > .25,
          "Actual creative movement packet must not pass through a steel guardrail beam");

      var middle = sample.position();
      p.setPos(middle.x(), middle.y() + .3, middle.z());
      listener = new PacketListener(h.getLevel().getServer(), p);
      listener.handleMovePlayer(
          new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(
              middle.x(), middle.y() - .08, middle.z(), false));
      h.assertTrue(
          p.getY() >= middle.y(), "Actual movement packet must not place player inside road deck");

      p.setPos(middle.x(), middle.y() + RoadMeshBuilder.SURFACE_OFFSET, middle.z());
      try {
        var method =
            net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredMethod(
                "noBlocksAround", net.minecraft.world.entity.Entity.class);
        method.setAccessible(true);
        h.assertTrue(
            !(boolean) method.invoke(listener, p),
            "Road support must prevent an air-only floating verdict");
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException(e);
      }
      h.succeed();
    } finally {
      h.getLevel()
          .removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
      p.connection = originalConnection;
      n.removeModule(rail.id());
      n.removeRoad(r.id());
      n.refreshGeometry();
    }
  }

  /** Real vanilla packet handling, with only outgoing network transport suppressed. */
  private static final class PacketListener
      extends net.minecraft.server.network.ServerGamePacketListenerImpl {
    PacketListener(
        net.minecraft.server.MinecraftServer server, net.minecraft.server.level.ServerPlayer p) {
      super(
          server,
          new net.minecraft.network.Connection(
              net.minecraft.network.protocol.PacketFlow.SERVERBOUND),
          p,
          net.minecraft.server.network.CommonListenerCookie.createInitial(
              p.getGameProfile(), false));
    }

    @Override
    public void send(net.minecraft.network.protocol.Packet<?> packet) {}

    @Override
    public void send(
        net.minecraft.network.protocol.Packet<?> packet,
        net.minecraft.network.PacketSendListener listener) {}
  }

  @GameTest(batch = "roads_world_collision_deck", template = "empty", timeoutTicks = 100)
  public static void worldQueriesSeeSlopedRoadAndRemoveDeletedCollision(GameTestHelper h) {
    var n = RoadNetwork.get(h.getLevel());
    var original = CosmeticRoadGameTests.road(h, UUID.randomUUID(), 2);
    var points = new ArrayList<>(original.points());
    var last = points.getLast();
    points.set(points.size() - 1, new RoadControlPoint(last.position().add(0, 3, 0), last.yaw()));
    var r =
        new RoadSpline(original.id(), original.owner(), 1, points, original.settings(), List.of());
    n.put(r);
    try {
      var p = r.at(0, .65);
      AABB box = around(p.add(0, -.05, 0), .08);
      h.assertTrue(
          !RoadCollisionAccess.query(h.getLevel(), box).isEmpty(), "Road index must contain slope");
      h.assertTrue(
          h.getLevel().getBlockCollisions(null, box).iterator().hasNext(),
          "World block-collision query must include slope");
      h.assertTrue(
          !h.getLevel().noCollision(null, box), "World noCollision must reject entering slope");
      var player = CosmeticRoadGameTests.player(h);
      player.setPos(p.x(), p.y() + RoadMeshBuilder.SURFACE_OFFSET, p.z());
      try {
        int result =
            h.getLevel()
                .getServer()
                .getCommands()
                .getDispatcher()
                .execute(
                    "create_roads collision", player.createCommandSourceStack().withPermission(2));
        h.assertTrue(result == 1, "Collision diagnostic command must register and execute");
      } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
        throw new IllegalStateException(e);
      }
      n.removeRoad(r.id());
      h.assertTrue(h.getLevel().noCollision(null, box), "Deleted road must not leave collision");
      h.succeed();
    } finally {
      n.removeRoad(r.id());
      n.refreshGeometry();
    }
  }

  @GameTest(batch = "roads_world_collision_rail", template = "empty", timeoutTicks = 100)
  public static void worldQueriesSeeGuardrailButPreserveItsGap(GameTestHelper h) {
    var n = RoadNetwork.get(h.getLevel());
    var r = CosmeticRoadGameTests.road(h, UUID.randomUUID(), 2);
    var rail =
        new RoadModule(
            UUID.randomUUID(),
            "barrier",
            List.of(r.id()),
            Map.of("from", ".1", "to", ".4", "side", "LEFT", "decorStyle", "SOLID"));
    n.put(r);
    n.put(rail);
    try {
      var path = new RoadPath(r);
      AABB box = around(RoadMeshBuilder.edge(path.at(10), r.settings().width() / 2 - .1, .5), .08);
      AABB gap = around(RoadMeshBuilder.edge(path.at(28), r.settings().width() / 2 - .1, .5), .08);
      h.assertTrue(
          !RoadCollisionAccess.query(h.getLevel(), box).isEmpty(),
          "Rail index must contain solid section");
      h.assertTrue(
          !h.getLevel().noCollision(null, box), "World noCollision must reject entering guardrail");
      h.assertTrue(
          h.getLevel().getCollisions(null, box).iterator().hasNext(),
          "World collision query must include guardrail");
      h.assertTrue(
          h.getLevel().noCollision(null, gap), "Authored guardrail gap must stay passable");
      n.removeModule(rail.id());
      h.assertTrue(
          h.getLevel().noCollision(null, box), "Deleted guardrail must not leave collision");
      h.succeed();
    } finally {
      n.removeModule(rail.id());
      n.removeRoad(r.id());
      n.refreshGeometry();
    }
  }

  private static AABB around(V3 p, double d) {
    return new AABB(p.x() - d, p.y() - d, p.z() - d, p.x() + d, p.y() + d, p.z() + d);
  }
}
