package dev.jonny.createroads.anchor;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.network.RoadEditQueue;
import dev.jonny.createroads.road.RoadNetwork;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Only actual, authorized marker removal queues edge deletion; canceled block breaks do nothing.
 */
@EventBusSubscriber(modid = CreateRoads.MOD_ID)
public final class AnchorBreaks {
  private record Pending(ServerPlayer player, UUID anchor, long tick) {}

  private static final Map<ServerLevel, Map<BlockPos, Pending>> PENDING = new WeakHashMap<>();

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void breaking(BlockEvent.BreakEvent e) {
    if (!(e.getLevel() instanceof ServerLevel level)
        || !(e.getPlayer() instanceof ServerPlayer p)
        || !(level.getBlockEntity(e.getPos()) instanceof RoadAnchorBlockEntity a)) return;
    var roads =
        RoadNetwork.get(level).roads().stream()
            .filter(
                r ->
                    r.points().stream().anyMatch(cp -> a.id().equals(cp.anchor()))
                        || RoadNetwork.get(level).modules().stream()
                            .anyMatch(
                                m ->
                                    m.type().equals("parking")
                                        && m.roads().contains(r.id())
                                        && m.parameters().containsValue(a.id().toString())))
            .toList();
    if (!p.isCreative()
        || roads.stream().anyMatch(r -> !r.owner().equals(p.getUUID()) && !p.hasPermissions(2))
        || !p.hasPermissions(2)
            && dev.jonny.createroads.magnetic.MagneticNetwork.get(level)
                .usedByOthers(e.getPos(), p.getUUID())) {
      e.setCanceled(true);
      return;
    }
    var pending = PENDING.computeIfAbsent(level, k -> new HashMap<>());
    pending.values().removeIf(v -> v.tick() != level.getGameTime());
    pending.put(e.getPos().immutable(), new Pending(p, a.id(), level.getGameTime()));
  }

  /**
   * Returns true when this removal was an authorized player break. Explosions, pistons, commands
   * and other removals return false and leave roads and magnetic links in place.
   */
  public static boolean removed(ServerLevel level, BlockPos pos) {
    var map = PENDING.get(level);
    if (map == null) return false;
    var pending = map.remove(pos);
    if (pending == null || pending.tick() != level.getGameTime()) return false;
    RoadEditQueue.anchorRemoved(pending.player(), pending.anchor());
    return true;
  }
}
