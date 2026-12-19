package dev.jonny.createroads.gametest;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class TunnelExitGameTests {
  @GameTest(template = "empty", timeoutTicks = 80, batch = "tunnelExitOff")
  public static void playerCanLeaveThroughAnOffRampButSolidWallStillBlocks(GameTestHelper h) {
    exit(h, false, true, false);
  }

  @GameTest(template = "empty", timeoutTicks = 80, batch = "tunnelExitOn")
  public static void playerCanPassThroughAnOnRamp(GameTestHelper h) {
    exit(h, true, true, false);
  }

  @GameTest(template = "empty", timeoutTicks = 80, batch = "tunnelExitRegular")
  public static void playerCanPassThroughARegularExit(GameTestHelper h) {
    exit(h, false, false, false);
  }

  @GameTest(template = "empty", timeoutTicks = 80, batch = "tunnelExitJoined")
  public static void playerCanPassBetweenDifferentConnectedTunnelProfiles(GameTestHelper h) {
    exit(h, false, true, true);
  }

  private static void exit(
      GameTestHelper h, boolean entrance, boolean addedLane, boolean childTunnel) {
    var player =
        FakePlayerFactory.get(
            h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "TunnelExitQA"));
    var at = h.absoluteVec(new Vec3(0, 20, 0));
    var origin = new V3(at.x, at.y, at.z);
    var settings =
        new RoadSettings(4, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 70)
            .withProfile(1, 4, 32);
    var parent =
        new RoadSpline(
            UUID.randomUUID(),
            player.getUUID(),
            1,
            List.of(new RoadControlPoint(origin, 0), new RoadControlPoint(origin.add(0, 0, 96), 0)),
            settings,
            List.of());
    var hit = parent.nearest(parent.at(0, entrance ? .7 : .25));
    var spec = new RampBuilder.Spec(0, 24, 25, entrance, addedLane);
    var childSettings =
        new RoadSettings(1, 3, .5, RoadSettings.Surface.ASPHALT, false, true, 1, 45, 1, 0, 50)
            .withProfile(entrance ? -1 : 1, 1, 24);
    var child =
        new RoadSpline(
            UUID.randomUUID(),
            parent.owner(),
            1,
            RampBuilder.seed(parent, hit, spec, childSettings),
            childSettings,
            List.of());
    var link = new RoadConnections.Request(0, parent.id(), 1, hit.segment(), hit.t(), 0);
    var plan =
        RoadConnections.plan(
            child, null, Map.of(parent.id(), parent), List.of(), List.of(link), List.of());
    var net = RoadNetwork.get(h.getLevel());
    try {
      net.put(parent);
      plan.roads().values().forEach(net::put);
      plan.junctions().forEach(net::put);
      net.put(RampBuilder.module(parent, child, link, spec));
      net.put(
          new RoadModule(
              RoadModule.identity(parent.id(), "tunnel"),
              "tunnel",
              List.of(parent.id()),
              Map.of("style", "ARCHED")));
      if (childTunnel)
        net.put(
            new RoadModule(
                RoadModule.identity(child.id(), "tunnel"),
                "tunnel",
                List.of(child.id()),
                Map.of("style", "CIRCULAR")));
      net.refreshGeometry();
      double wall = origin.x() - parent.settings().width() / 2 - .875;
      var path = new RoadPath(net.road(child.id()));
      var mouth =
          path.samples.stream()
              .min(Comparator.comparingDouble(s -> Math.abs(s.position().x() - wall)))
              .orElseThrow();
      var tangent = child.tangent(mouth.segment(), mouth.t()).normalized();
      var start = mouth.position().sub(tangent.mul(2)).add(0, .08, 0);
      player.setPos(start.x(), start.y(), start.z());
      player.move(MoverType.SELF, new Vec3(tangent.x() * 4, 0, tangent.z() * 4));
      h.assertTrue(
          Math.hypot(player.getX() - start.x(), player.getZ() - start.z()) > 3.8,
          "Real server collision must allow passage through both tunnel skins at the exit");
      var solid = origin.add(0, .08, entrance ? 10 : 85);
      player.setPos(solid.x(), solid.y(), solid.z());
      player.move(MoverType.SELF, new Vec3(-10, 0, 0));
      h.assertTrue(
          player.getX() > origin.x() - 7.4, "An untouched tunnel wall must still stop the player");
      var center = origin.add(0, 2, entrance ? 10 : 85);
      player.setPos(center.x(), center.y(), center.z());
      player.move(MoverType.SELF, new Vec3(0, 8, 0));
      h.assertTrue(
          player.getY() < origin.y() + 4,
          "The retained vault must still provide ceiling collision");
      h.succeed();
    } finally {
      net.removeRoad(parent.id());
      net.removeRoad(child.id());
      net.refreshGeometry();
    }
  }
}
