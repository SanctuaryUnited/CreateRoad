package dev.jonny.createroads.hybrid;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;

/** An actual spline span joining a modular prefab port to an existing spline endpoint. */
public final class HybridAdapter {
  public static List<V3> ports(HybridWorldData.Section section) {
    var s = section.spec();
    double across = (s.width() - 1) / 2d;
    var origin = section.origin();
    var start = rotate(origin, across, 0, s.rotation());
    var end = rotate(origin, across, s.length(), s.rotation());
    return List.of(start, end);
  }

  private static V3 rotate(BlockPos o, double x, double z, int rot) {
    double a, b;
    switch (rot) {
      case 0 -> {
        a = -x;
        b = z;
      }
      case 1 -> {
        a = -z;
        b = -x;
      }
      case 2 -> {
        a = x;
        b = -z;
      }
      default -> {
        a = z;
        b = x;
      }
    }
    return new V3(o.getX() + a + .5, o.getY() + 1 - RoadMeshBuilder.SURFACE_OFFSET, o.getZ() + b);
  }

  public static void connect(ServerPlayer player, BlockPos clicked) {
    if (!player.isCreative())
      throw new IllegalArgumentException(
          "Spline adapters currently require Creative mode, like existing spline construction.");
    var data = HybridWorldData.get(player.serverLevel());
    HybridWorldData.Section chosen = null;
    V3 port = null;
    double best = 64;
    var click =
        new V3(
            clicked.getX() + .5,
            clicked.getY() + 1 - RoadMeshBuilder.SURFACE_OFFSET,
            clicked.getZ() + .5);
    for (var section : data.sections.values()) {
      if (!section.owner().equals(player.getUUID()) && !player.hasPermissions(2)) continue;
      for (var point : ports(section)) {
        double d = point.distance(click);
        if (d < best) {
          chosen = section;
          port = point;
          best = d;
        }
      }
    }
    if (chosen == null || best > 6)
      throw new IllegalArgumentException("Select an endpoint of a straight prefab you own.");
    if (chosen.spec().kind() != PrefabPlan.Kind.STRAIGHT
        || chosen.spec().sidewalk()
        || chosen.spec().median())
      throw new IllegalArgumentException(
          "Use a straight road without sidewalks/median for this development adapter.");
    var net = RoadNetwork.get(player.serverLevel());
    RoadSpline target = null;
    int point = 0;
    best = 32;
    for (var r : net.roads())
      for (int i : new int[] {0, r.points().size() - 1}) {
        double d = r.points().get(i).position().distance(port);
        if (d < best && d > 1) {
          target = r;
          point = i;
          best = d;
        }
      }
    if (target == null)
      throw new IllegalArgumentException(
          "No spline endpoint found 1–32 blocks from this prefab port.");
    if (!target.owner().equals(player.getUUID()) && !player.hasPermissions(2))
      throw new IllegalArgumentException("You do not own the target spline.");
    var spec = chosen.spec();
    var state = player.serverLevel().getBlockState(clicked);
    if (!(state.getBlock() instanceof HybridBlocks.Surface))
      throw new IllegalArgumentException("The selected prefab tile was removed.");
    if (target.settings().lanes() != spec.lanes()
        || Math.abs(target.settings().width() - spec.width()) > .01)
      throw new IllegalArgumentException(
          "Match the prefab's lane count and total width to the spline first.");
    var s = target.settings();
    var settings =
        new RoadSettings(
            s.lanes(),
            s.laneWidth(),
            s.shoulder(),
            spec.concrete() ? RoadSettings.Surface.CONCRETE : RoadSettings.Surface.ASPHALT,
            s.centerMarkings(),
            s.edgeMarkings(),
            0,
            0,
            0,
            0,
            s.speedLimit(),
            s.junctionMarkings(),
            s.trafficSide(),
            s.flow(),
            s.lanes(),
            s.transitionLength(),
            s.forwardLanes(),
            s.transitionSide());
    var endpoint = target.points().get(point);
    double yaw = Snapping.wrap(endpoint.yaw() + (point == 0 ? 0 : 180));
    var delta = endpoint.position().sub(port);
    double firstYaw =
        Snapping.wrap(
            spec.direction().toYRot() + (port.distance(ports(chosen).getFirst()) < .01 ? 180 : 0));
    if (delta.dot(Snapping.direction(firstYaw)) < .25)
      throw new IllegalArgumentException("Choose the prefab end facing the spline.");
    var paint = target.paint();
    var surface = (HybridBlocks.Surface) state.getBlock();
    if (state.getValue(HybridBlocks.CUSTOM))
      paint =
          paint.withStyle(
              state.getValue(HybridBlocks.COLOR).getId(),
              paint.shoulder(),
              paint.marking(),
              1,
              paint.stripe(),
              paint.guides(),
              paint.chevrons());
    var road =
        new RoadSpline(
            UUID.randomUUID(),
            player.getUUID(),
            0,
            List.of(
                new RoadControlPoint(port, firstYaw),
                new RoadControlPoint(endpoint.position(), yaw)),
            settings,
            List.of(),
            paint,
            target.oneWayDirection());
    var tag = new CompoundTag();
    tag.putString("op", "CREATE");
    tag.put("road", RoadCodec.road(road));
    tag.put(
        "connections",
        RoadCodec.connections(
            List.of(
                new RoadConnections.Request(
                    1,
                    target.id(),
                    target.revision(),
                    point == 0 ? 0 : target.segments() - 1,
                    point == 0 ? 0 : 1,
                    -1))));
    tag.putUUID("requestId", UUID.randomUUID());
    data.adapters.put(road.id(), port.add(0, RoadMeshBuilder.SURFACE_OFFSET, 0));
    data.setDirty();
    RoadEditQueue.submitHybridAdapter(player, tag);
    HybridServer.message(player, "Transition queued through the existing spline edit worker.");
  }
}
