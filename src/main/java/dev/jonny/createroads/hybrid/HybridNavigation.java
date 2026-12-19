package dev.jonny.createroads.hybrid;

import dev.jonny.createroads.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = CreateRoads.MOD_ID)
public final class HybridNavigation {
  private static final Map<UUID, Capture> JOBS = new LinkedHashMap<>();

  private static class Capture {
    ServerPlayer player;
    ServerLevel level;
    V3 start, end;
    Set<BlockPos> seen = new HashSet<>();
    Deque<BlockPos> waiting = new ArrayDeque<>();
    List<HybridRoutePlanner.StaticTile> tiles = new ArrayList<>();
    List<HybridWorldData.Section> sections;
    Future<List<V3>> future;
    List<RoadSpline> roads;
    List<RoadJunction> nodes;
    Map<UUID, V3> adapters;
  }

  public static void request(ServerPlayer p, CompoundTag t) {
    if (JOBS.containsKey(p.getUUID()))
      throw new IllegalArgumentException("A route calculation is already running.");
    var c = new Capture();
    c.player = p;
    c.level = p.serverLevel();
    c.start = new V3(t.getDouble("sx"), t.getDouble("sy"), t.getDouble("sz"));
    c.end = new V3(t.getDouble("ex"), t.getDouble("ey"), t.getDouble("ez"));
    if (!c.start.finite() || !c.end.finite())
      throw new IllegalArgumentException("Invalid route coordinates");
    var n = RoadNetwork.get(c.level);
    c.roads = List.copyOf(n.roads());
    c.nodes = List.copyOf(n.junctions());
    var d = HybridWorldData.get(c.level);
    c.sections = List.copyOf(d.sections.values());
    c.adapters = Map.copyOf(d.adapters);
    c.waiting.add(BlockPos.containing(c.start.x(), c.start.y() - .01, c.start.z()));
    c.waiting.add(BlockPos.containing(c.end.x(), c.end.y() - .01, c.end.z()));
    for (var s : c.sections)
      if (c.level.hasChunkAt(s.origin()))
        c.waiting.add(
            PrefabPlan.position(s.origin(), s.spec().sidewalk() ? 2 : 1, 0, s.spec().rotation()));
    JOBS.put(p.getUUID(), c);
    HybridServer.message(p, "Capturing loaded roads for route calculation…");
  }

  @SubscribeEvent
  public static void tick(ServerTickEvent.Post e) {
    int budget = 256;
    for (var it = JOBS.values().iterator(); it.hasNext() && budget > 0; ) {
      var c = it.next();
      try {
        if (c.player.isRemoved() || c.player.serverLevel() != c.level) {
          it.remove();
          continue;
        }
        while (c.future == null && !c.waiting.isEmpty() && budget-- > 0) {
          var p = c.waiting.remove();
          if (!c.seen.add(p) || !c.level.hasChunkAt(p)) continue;
          if (c.seen.size() > 32768)
            throw new IllegalArgumentException(
                "Loaded block-road component exceeds route capture budget");
          var state = c.level.getBlockState(p);
          if (!(state.getBlock() instanceof HybridBlocks.Surface surface)
              || Set.of("sidewalk", "curb", "median").contains(surface.family)) continue;
          int direction = -1;
          for (var s : c.sections)
            if (s.spec().oneWay()) {
              var delta = p.subtract(s.origin());
              var d = s.spec().direction();
              double along = delta.getX() * d.getStepX() + delta.getZ() * d.getStepZ();
              if (PrefabPlan.contains(s.origin(), p, s.spec())
                  && (s.spec().kind() == PrefabPlan.Kind.STRAIGHT
                      || s.spec().kind() == PrefabPlan.Kind.PARKING)) {
                direction = s.spec().rotation();
                break;
              }
            }
          c.tiles.add(new HybridRoutePlanner.StaticTile(p, direction));
          for (var d : Direction.Plane.HORIZONTAL) c.waiting.add(p.relative(d));
        }
        if (c.future == null && c.waiting.isEmpty()) {
          var tiles = List.copyOf(c.tiles);
          c.future =
              GeometryWorkers.SERVER.submit(
                  () ->
                      HybridRoutePlanner.route(
                          c.roads, c.nodes, tiles, c.adapters, c.start, c.end));
        }
        if (c.future != null && c.future.isDone()) {
          var path = c.future.get();
          if (path.size() > 8192)
            throw new IllegalArgumentException("Route highlight exceeds 8192-point budget");
          var t = new CompoundTag();
          t.putString("type", "hybridRoute");
          t.putString("dimension", c.level.dimension().location().toString());
          var list = new ListTag();
          for (var p : path) {
            var q = new CompoundTag();
            q.putDouble("x", p.x());
            q.putDouble("y", p.y());
            q.putDouble("z", p.z());
            list.add(q);
          }
          t.put("points", list);
          PacketDistributor.sendToPlayer(c.player, new RoadPackets.Sync(t));
          HybridServer.message(c.player, "Route ready: " + path.size() + " points");
          it.remove();
        }
      } catch (Exception ex) {
        HybridServer.message(
            c.player,
            ex.getCause() != null ? ex.getCause().getMessage() : String.valueOf(ex.getMessage()));
        it.remove();
      }
    }
  }

  @SubscribeEvent
  public static void stop(ServerStoppedEvent e) {
    for (var c : JOBS.values()) if (c.future != null) c.future.cancel(true);
    JOBS.clear();
  }
}
