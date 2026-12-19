package dev.jonny.createroads.gametest;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class RoadGameTests {
  @GameTest(template = "empty", timeoutTicks = 80)
  public static void overpassPiersUseTerrainAndAvoidTheRoadBelow(GameTestHelper h) {
    var template = road(h, false);
    var upper =
        new RoadSpline(
            template.id(),
            template.owner(),
            1,
            template.points().stream()
                .map(p -> new RoadControlPoint(p.position().add(0, 4, 0), p.yaw()))
                .toList(),
            template.settings(),
            List.of());
    var path = new RoadPath(upper);
    var sample = path.at(3);
    for (int sign : new int[] {-1, 1}) {
      var pos =
          sample.position().add(sample.right().mul(sign * (upper.settings().width() / 2 - .65)));
      // GameTest supplies a barrier ceiling above its empty template. Clear just these
      // fixture columns so the heightmap represents exposed ground under a bridge.
      for (int y = (int) Math.floor(pos.y() - 6) + 1; y < h.getLevel().getMaxBuildHeight(); y++)
        h.getLevel()
            .setBlockAndUpdate(
                BlockPos.containing(pos.x(), y, pos.z()),
                net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
      h.getLevel()
          .setBlockAndUpdate(
              BlockPos.containing(pos.x(), pos.y() - 6, pos.z()),
              net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
    }
    var module =
        new dev.jonny.createroads.module.RoadModule(
            dev.jonny.createroads.module.RoadModule.identity(upper.id(), "overpass"),
            "overpass",
            List.of(upper.id()),
            Map.of());
    var network = RoadNetwork.get(h.getLevel());
    network.put(upper);
    network.refreshGeometry();
    V3 cross = sample.position().add(0, -3, 0);
    var lower =
        new RoadSpline(
            UUID.randomUUID(),
            template.owner(),
            1,
            List.of(
                new RoadControlPoint(cross.add(-8, 0, 0), 270),
                new RoadControlPoint(cross.add(8, 0, 0), 270)),
            template.settings(),
            List.of());
    try {
      var supported =
          dev.jonny.createroads.module.ModuleSupportPlanner.plan(
              module, upper, network, h.getLevel());
      h.assertTrue(
          supported.piers().size() == 2,
          "Server must place piers on measured exposed terrain; count=" + supported.piers().size());
      network.put(lower);
      network.refreshGeometry();
      var clear =
          dev.jonny.createroads.module.ModuleSupportPlanner.plan(
              module, upper, network, h.getLevel());
      h.assertTrue(clear.piers().isEmpty(), "Support columns must not obstruct the lower road");
      h.succeed();
    } finally {
      network.removeRoad(upper.id());
      network.removeRoad(lower.id());
    }
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void serverAppliesTunnelAndPlayerCannotWalkThroughItsWall(GameTestHelper h) {
    moduleRequest(h, "tunnel", false);
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void serverAppliesOverpassAndPlayerStandsOnItsRoad(GameTestHelper h) {
    moduleRequest(h, "overpass", false);
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void serverRejectsMalformedModuleWithoutChangingRoad(GameTestHelper h) {
    moduleRequest(h, "tunnel", true);
  }

  private static void moduleRequest(GameTestHelper h, String type, boolean malformed) {
    var player =
        FakePlayerFactory.get(
            h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "RoadModuleQA"));
    player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
    player.setItemInHand(
        net.minecraft.world.InteractionHand.MAIN_HAND,
        new net.minecraft.world.item.ItemStack(dev.jonny.createroads.CreateRoads.TOOL.get()));
    var template = road(h, false);
    var road =
        new RoadSpline(
            template.id(), player.getUUID(), 1, template.points(), template.settings(), List.of());
    var n = RoadNetwork.get(h.getLevel());
    n.put(road);
    V3 middle = road.at(0, .5);
    player.setPos(middle.x(), middle.y() + 2, middle.z());
    var params = malformed ? Map.of("height", "NaN") : Map.of("height", "5");
    var module =
        new dev.jonny.createroads.module.RoadModule(
            UUID.randomUUID(), type, List.of(road.id()), params);
    var tags = new net.minecraft.nbt.ListTag();
    tags.add(RoadCodec.module(module));
    var data = new net.minecraft.nbt.CompoundTag();
    data.putString("op", "UPDATE");
    data.put("road", RoadCodec.road(road));
    data.put("modules", tags);
    try {
      dev.jonny.createroads.network.RoadServer.handle(player, data);
      if (malformed) {
        h.assertTrue(n.road(road.id()).equals(road), "Malformed module must not revise the road");
        h.assertTrue(
            n.modules().stream().noneMatch(m -> m.roads().contains(road.id())),
            "Rejected module must not persist");
      } else {
        h.assertTrue(
            n.road(road.id()).revision() == 2, "Module edit must use road revision validation");
        h.assertTrue(
            n.modules().stream().anyMatch(m -> m.roads().contains(road.id())),
            "Module must be saved on server");
        n.refreshGeometry();
        player.setPos(middle.x(), middle.y() + 2, middle.z());
        player.move(MoverType.SELF, new Vec3(0, -3, 0));
        h.assertTrue(
            Math.abs(player.getY() - middle.y() - RoadMeshBuilder.SURFACE_OFFSET) < .02,
            "Module must preserve walkable road deck");
        player.move(MoverType.SELF, new Vec3(7, 0, 0));
        h.assertTrue(
            type.equals("tunnel")
                ? player.getX() < middle.x() + road.settings().width() / 2 + .9
                : player.getX() > middle.x() + 6,
            type.equals("tunnel")
                ? "Tunnel wall must stop the player"
                : "A new overpass must not create invisible automatic guardrails");
        var restored = RoadNetwork.load(n.save(new net.minecraft.nbt.CompoundTag(), null), null);
        h.assertTrue(
            restored.modules().stream().anyMatch(m -> m.roads().contains(road.id())),
            "Modules must survive save/load");
        h.assertTrue(
            h.getLevel()
                .getBlockState(BlockPos.containing(middle.x() + 4, middle.y() + 1, middle.z()))
                .isAir(),
            "Module must not place terrain blocks");
      }
      h.succeed();
    } finally {
      for (var m : new ArrayList<>(n.modules()))
        if (m.roads().contains(road.id())) n.removeModule(m.id());
      n.removeRoad(road.id());
      n.refreshGeometry();
    }
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void serverCreatesInteriorIntersectionWithWalkableCorner(GameTestHelper h) {
    crossingRequest(h, true, true, 0);
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void serverLeavesCrossingOverpassIndependent(GameTestHelper h) {
    crossingRequest(h, true, true, 4);
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void serverHonorsDisabledAutomaticIntersections(GameTestHelper h) {
    crossingRequest(h, false, true, 0);
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void serverRejectsUnauthorizedInteriorCrossingAtomically(GameTestHelper h) {
    crossingRequest(h, true, false, 0);
  }

  private static void crossingRequest(
      GameTestHelper h, boolean enabled, boolean ownsParent, double rise) {
    var player =
        FakePlayerFactory.get(
            h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "RoadCrossQA"));
    player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
    player.setItemInHand(
        net.minecraft.world.InteractionHand.MAIN_HAND,
        new net.minecraft.world.item.ItemStack(dev.jonny.createroads.CreateRoads.TOOL.get()));
    var template = road(h, false);
    var parent =
        new RoadSpline(
            template.id(),
            ownsParent ? player.getUUID() : UUID.randomUUID(),
            1,
            template.points(),
            template.settings(),
            List.of());
    V3 center = parent.at(0, .5);
    var child =
        new RoadSpline(
            UUID.randomUUID(),
            player.getUUID(),
            0,
            List.of(
                new RoadControlPoint(center.add(-8, rise, 0), 270),
                new RoadControlPoint(center.add(8, rise, 0), 270)),
            RoadSettings.defaults(),
            List.of());
    var network = RoadNetwork.get(h.getLevel());
    network.put(parent);
    player.setPos(center.x(), center.y() + 3, center.z());
    var data = new net.minecraft.nbt.CompoundTag();
    data.putString("op", "CREATE");
    data.put("road", RoadCodec.road(child));
    data.putBoolean("autoCrossings", enabled);
    try {
      dev.jonny.createroads.network.RoadServer.handle(player, data);
      var committed = network.road(child.id());
      if (!ownsParent) {
        h.assertTrue(committed == null, "Unauthorized crossing must reject the entire edit");
        h.assertTrue(
            network.road(parent.id()).equals(parent), "Rejected crossing must not change parent");
      } else {
        h.assertTrue(committed != null, "Valid road must be accepted");
        boolean connected = enabled && rise == 0;
        h.assertTrue(
            committed.junctions().size() == (connected ? 1 : 0),
            "Only enabled, same-height crossings may connect");
        if (connected) {
          var j = network.junction(committed.junctions().getFirst());
          h.assertTrue(
              j.attachments().stream().allMatch(a -> Math.abs(a.t() - .5) < 1e-6),
              "Both attachments must be in segment interiors, away from control points");
          h.assertTrue(
              network.road(parent.id()).points().equals(parent.points()),
              "Automatic intersection must preserve the parent curve");
          network.refreshGeometry();
          V3 corner = center.add(4, 0, 4);
          player.setPos(corner.x(), corner.y() + 3, corner.z());
          player.move(MoverType.SELF, new Vec3(0, -5, 0));
          h.assertTrue(
              Math.abs(player.getY() - corner.y() - RoadMeshBuilder.SURFACE_OFFSET) < .02,
              "Player must stand on intersection corner infill outside both old ribbons");
          var restored =
              RoadNetwork.load(network.save(new net.minecraft.nbt.CompoundTag(), null), null);
          h.assertTrue(
              j.equals(restored.junction(j.id())), "Interior topology must survive save/load");
        }
      }
      h.succeed();
    } finally {
      for (var j : new ArrayList<>(network.junctions()))
        if (j.attachments().stream().anyMatch(a -> a.road().equals(child.id())))
          network.removeJunction(j.id());
      network.removeRoad(child.id());
      network.removeRoad(parent.id());
    }
  }

  private static RoadSpline road(GameTestHelper h, boolean slope) {
    BlockPos o = h.absolutePos(BlockPos.ZERO);
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        List.of(
            new RoadControlPoint(new V3(o.getX() + 8.5, o.getY() + 4, o.getZ() + 2.5), 0),
            new RoadControlPoint(
                new V3(o.getX() + 8.5, o.getY() + (slope ? 6 : 4), o.getZ() + 12.5), 0)),
        RoadSettings.defaults(),
        List.of());
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void playerStandsOnElevatedOverlay(GameTestHelper h) {
    var road = road(h, false);
    var net = RoadNetwork.get(h.getLevel());
    net.put(road);
    var player = FakePlayerFactory.getMinecraft(h.getLevel());
    V3 p = road.at(0, 0.5);
    player.setPos(p.x(), p.y() + 3, p.z());
    try {
      player.move(MoverType.SELF, new Vec3(0, -5, 0));
      h.assertTrue(
          Math.abs(player.getY() - (p.y() + RoadMeshBuilder.SURFACE_OFFSET)) < 0.02,
          "Player must land on the rendered road deck, not fall through it");
      h.assertTrue(
          h.getLevel().getBlockState(BlockPos.containing(p.x(), p.y(), p.z())).isAir(),
          "Overlay must not place terrain blocks");
      h.succeed();
    } finally {
      net.removeRoad(road.id());
    }
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void playerClimbsSlopeAndCanPassBelowDeck(GameTestHelper h) {
    var road = road(h, true);
    var net = RoadNetwork.get(h.getLevel());
    net.put(road);
    var player = FakePlayerFactory.getMinecraft(h.getLevel());
    V3 p = road.at(0, 0.4);
    player.setPos(p.x(), p.y() + 2, p.z());
    try {
      player.move(MoverType.SELF, new Vec3(0, -4, 0));
      double landed = player.getY();
      boolean grounded = player.onGround();
      double step = player.maxUpStep();
      h.assertTrue(
          Math.abs(landed - (p.y() + RoadMeshBuilder.SURFACE_OFFSET)) < 0.25,
          "Sloped collision must follow the deck");
      // Walk in ordinary per-tick-sized increments; vanilla stepping takes one riser
      // per move and intentionally need not traverse multiple steps in a one-block teleport.
      for (int i = 0; i < 4; i++) {
        player.move(MoverType.SELF, new Vec3(0, 0, 0.25));
        player.move(MoverType.SELF, new Vec3(0, -0.2, 0));
      }
      h.assertTrue(
          player.getZ() > p.z() + 0.8 && player.getY() > landed + 0.1,
          "Player must step up the sloped collision: ground="
              + grounded
              + " step="
              + step
              + " dz="
              + (player.getZ() - p.z())
              + " dy="
              + (player.getY() - landed));
      player.setPos(p.x(), p.y() - 3, p.z());
      player.move(MoverType.SELF, new Vec3(1, 0, 0));
      h.assertTrue(
          player.getX() > p.x() + 0.9, "Road must leave the space below its thin deck open");
      h.succeed();
    } finally {
      net.removeRoad(road.id());
    }
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void playerStandsOnJunctionCornerInfill(GameTestHelper h) {
    RoadSpline parent = road(h, false);
    V3 anchor = parent.at(0, 0.5);
    RoadSpline branch =
        new RoadSpline(
            UUID.randomUUID(),
            UUID.randomUUID(),
            1,
            List.of(
                new RoadControlPoint(anchor, 270), new RoadControlPoint(anchor.add(6, 0, 0), 270)),
            RoadSettings.defaults(),
            List.of());
    RoadJunction junction =
        new RoadJunction(
            UUID.randomUUID(),
            anchor,
            List.of(
                new RoadJunction.Attachment(parent.id(), 0, .5),
                new RoadJunction.Attachment(branch.id(), 0, 0)),
            "BRANCH",
            Set.of(),
            "");
    RoadNetwork network = RoadNetwork.get(h.getLevel());
    network.put(parent);
    network.put(branch);
    network.put(junction);
    var player = FakePlayerFactory.getMinecraft(h.getLevel());
    // The player's entire footprint is beyond BOTH old road ribbons at this rounded corner.
    V3 target = anchor.add(4, 0, 4);
    try {
      network.refreshGeometry();
      h.assertTrue(
          network.geometry.forRoad(parent.id()).stream()
              .anyMatch(patch -> patch.contains(target.x(), target.z())),
          "Rounded junction infill must cover the test position");
      player.setPos(target.x(), target.y() + 3, target.z());
      player.move(MoverType.SELF, new Vec3(0, -5, 0));
      h.assertTrue(
          Math.abs(player.getY() - (target.y() + RoadMeshBuilder.SURFACE_OFFSET)) < .02,
          "Player must land on the new junction infill, outside both old ribbons");
      h.assertTrue(
          h.getLevel()
              .getBlockState(BlockPos.containing(target.x(), target.y(), target.z()))
              .isAir(),
          "Junction must not place world blocks");
      h.succeed();
    } finally {
      network.removeJunction(junction.id());
      network.removeRoad(branch.id());
      network.removeRoad(parent.id());
    }
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void serverConnectsGridAnchorToOffGridRoadAndPlayerStandsOnIt(GameTestHelper h) {
    var player =
        FakePlayerFactory.get(
            h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "RoadGridQA"));
    player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
    player.setItemInHand(
        net.minecraft.world.InteractionHand.MAIN_HAND,
        new net.minecraft.world.item.ItemStack(dev.jonny.createroads.CreateRoads.TOOL.get()));
    RoadSpline template = road(h, false);
    RoadSpline parent =
        new RoadSpline(
            template.id(),
            player.getUUID(),
            1,
            template.points().stream()
                .map(p -> new RoadControlPoint(p.position().add(.22, .25, .13), p.yaw()))
                .toList(),
            template.settings(),
            List.of());
    V3 anchor = dev.jonny.createroads.math.Snapping.position(parent.at(0, .5), 1, 1);
    RoadSpline child =
        new RoadSpline(
            UUID.randomUUID(),
            player.getUUID(),
            0,
            List.of(
                new RoadControlPoint(anchor.add(.1, .1, .1), 270),
                new RoadControlPoint(anchor.add(8.1, .1, .1), 270)),
            RoadSettings.defaults(),
            List.of());
    var target = new RoadConnections.Target(parent, parent.nearest(anchor));
    var network = RoadNetwork.get(h.getLevel());
    network.put(parent);
    player.setPos(anchor.x(), anchor.y() + 2, anchor.z());
    var data = new net.minecraft.nbt.CompoundTag();
    data.putString("op", "CREATE");
    data.put("road", RoadCodec.road(child));
    data.put("connections", RoadCodec.connections(List.of(target.request(0))));
    try {
      dev.jonny.createroads.network.RoadServer.handle(player, data);
      RoadSpline committed = network.road(child.id());
      h.assertTrue(committed != null, "Server must accept the grid connection request");
      h.assertTrue(
          committed.points().getFirst().position().equals(anchor),
          "Server must retain/enforce the block-center grid");
      h.assertTrue(
          network.road(parent.id()).points().equals(parent.points()),
          "Parent curve must stay unchanged");
      h.assertTrue(
          committed.junctions().size() == 1,
          "Automatic connection must create real graph topology");
      var j = network.junction(committed.junctions().getFirst());
      h.assertTrue(
          j.attachments().getFirst().offset().length() > .1,
          "Off-grid attachment offset must be preserved");
      network.refreshGeometry();
      V3 landing = committed.at(0, .5);
      player.setPos(landing.x(), landing.y() + 3, landing.z());
      player.move(MoverType.SELF, new Vec3(0, -5, 0));
      h.assertTrue(
          Math.abs(player.getY() - landing.y() - RoadMeshBuilder.SURFACE_OFFSET) < .15,
          "The automatically connected road must retain physical collision");
      var restored =
          RoadNetwork.load(network.save(new net.minecraft.nbt.CompoundTag(), null), null);
      h.assertTrue(
          j.equals(restored.junction(j.id())),
          "Saving/loading must retain the offset graph connection");
      h.succeed();
    } finally {
      for (var j : new ArrayList<>(network.junctions()))
        if (j.attachments().stream().anyMatch(a -> a.road().equals(child.id())))
          network.removeJunction(j.id());
      network.removeRoad(child.id());
      network.removeRoad(parent.id());
    }
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void serverRejectsConnectionToAnotherOwnersRoadWithoutPartialChanges(
      GameTestHelper h) {
    var player =
        FakePlayerFactory.get(
            h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "RoadOwnerQA"));
    player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
    player.setItemInHand(
        net.minecraft.world.InteractionHand.MAIN_HAND,
        new net.minecraft.world.item.ItemStack(dev.jonny.createroads.CreateRoads.TOOL.get()));
    var parent = road(h, false);
    var anchor = parent.at(0, .5);
    var child =
        new RoadSpline(
            UUID.randomUUID(),
            player.getUUID(),
            0,
            List.of(
                new RoadControlPoint(anchor, 270), new RoadControlPoint(anchor.add(8, 0, 0), 270)),
            RoadSettings.defaults(),
            List.of());
    var network = RoadNetwork.get(h.getLevel());
    network.put(parent);
    player.setPos(anchor.x(), anchor.y() + 2, anchor.z());
    var data = new net.minecraft.nbt.CompoundTag();
    data.putString("op", "CREATE");
    data.put("road", RoadCodec.road(child));
    data.put(
        "connections",
        RoadCodec.connections(
            List.of(new RoadConnections.Target(parent, parent.nearest(anchor)).request(0))));
    try {
      dev.jonny.createroads.network.RoadServer.handle(player, data);
      h.assertTrue(
          network.road(child.id()) == null,
          "Unauthorized connection must reject the entire new road");
      h.assertTrue(
          network.road(parent.id()).equals(parent),
          "Unauthorized request must not revise the parent");
      h.assertTrue(
          network.junctions().stream()
              .noneMatch(j -> j.attachments().stream().anyMatch(a -> a.road().equals(child.id()))),
          "Unauthorized request must not leave an orphan junction");
      h.succeed();
    } finally {
      network.removeRoad(child.id());
      network.removeRoad(parent.id());
    }
  }
}
