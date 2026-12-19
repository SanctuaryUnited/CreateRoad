package dev.jonny.createroads.anchor;

import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Reference validation executes on the server thread before worker jobs and again at commit. */
public final class AnchorRules {
  public static void validateGrid(RoadSpline road, RoadSpline old) {
    for (int i = 0; i < road.points().size(); i++) {
      var p = road.points().get(i);
      if (p.anchored()
          && RoadConnections.changed(old, road, i)
          && p.position()
                  .distance(
                      dev.jonny.createroads.math.Snapping.position(
                          p.position(), road.settings().grid(), road.settings().verticalGrid()))
              > 1e-6)
        throw new IllegalArgumentException(
            "A Road Anchor is off the selected grid. Change snapping or place it on a grid point.");
    }
  }

  public static void validate(
      ServerPlayer player, RoadSpline road, RoadSpline old, List<RoadConnections.Request> links) {
    for (int i = 0; i < road.points().size(); i++) {
      var point = road.points().get(i);
      if (point.anchor() == null) continue;
      if (old != null && old.points().stream().anyMatch(p -> point.anchor().equals(p.anchor())))
        continue;
      final int index = i;
      if (links.stream().anyMatch(l -> l.point() == index)) continue;
      var pos =
          BlockPos.containing(point.position().x(), point.position().y(), point.position().z());
      if (player.serverLevel().getBlockEntity(pos) instanceof RoadAnchorBlockEntity marker)
        marker.repairLegacyIdentity();
      if (!player.serverLevel().hasChunkAt(pos)
          || !(player.serverLevel().getBlockEntity(pos) instanceof RoadAnchorBlockEntity be)
          || !be.id().equals(point.anchor())
          || be.point().position().distance(point.position()) > .01)
        throw new IllegalArgumentException("Road Anchor was moved or removed. Select it again.");
      if (!be.owner().equals(player.getUUID()) && !player.hasPermissions(2))
        throw new IllegalArgumentException("Another player owns that Road Anchor.");
    }
  }
}
