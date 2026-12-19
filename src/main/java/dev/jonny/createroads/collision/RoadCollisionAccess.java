package dev.jonny.createroads.collision;

import com.sanctuary.roads.vehicle.RoadVehicle;
import dev.jonny.createroads.road.RoadNetwork;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class RoadCollisionAccess {
  private static final Map<Level, RoadCollisionIndex> CLIENT = new WeakHashMap<>();

  public static void attach(Level level, RoadCollisionIndex index) {
    CLIENT.clear();
    CLIENT.put(level, index);
  }

  public static void clearClient() {
    CLIENT.clear();
  }

  /** Preserve vanilla's lazy block iterator and append nearby cached overlay shapes once. */
  public static Iterable<VoxelShape> appendWorld(
      Iterable<VoxelShape> original, Level level, AABB bounds, Entity entity) {
    if (entity instanceof RoadVehicle car) {
      var raw=original;
      original=() -> com.google.common.collect.Iterators.filter(raw.iterator(),
          shape -> !car.phaseRouteBlocks(bounds,shape.bounds()));
    }
    var shapes = query(level, bounds, entity);
    return shapes.isEmpty()
        ? original
        : com.google.common.collect.Iterables.concat(original, shapes);
  }

  public static boolean hasNewCollision(Level level, AABB oldBox, AABB newBox) {
    return entersNewShape(query(level, newBox), oldBox, newBox);
  }

  /** Match Paper's existing-contact exemption; never trap an entity inside old collision. */
  public static boolean entersNewShape(Iterable<VoxelShape> shapes, AABB oldBox, AABB newBox) {
    var before = Shapes.create(oldBox);
    var after = Shapes.create(newBox);
    for (var shape : shapes)
      if (Shapes.joinIsNotEmpty(shape, after, BooleanOp.AND)
          && !Shapes.joinIsNotEmpty(shape, before, BooleanOp.AND)) return true;
    return false;
  }

  public static List<VoxelShape> append(
      List<VoxelShape> original, Level level, AABB bounds, Vec3 movement) {
    List<VoxelShape> shapes = query(level, bounds.expandTowards(movement).inflate(0.65));
    if (shapes.isEmpty()) return original;
    List<VoxelShape> combined = new ArrayList<>(original.size() + shapes.size());
    combined.addAll(original);
    combined.addAll(shapes);
    return combined;
  }

  /** Also used by vehicle physics that do not call Entity.collectColliders. */
  public static List<VoxelShape> query(Level level, AABB bounds) {
    return query(level, bounds, null);
  }

  public static List<VoxelShape> query(Level level, AABB bounds, Entity entity) {
    boolean ignoreDecor = entity instanceof RoadVehicle vehicle && vehicle.ignoresRoadsideDecor();
    return query(level,bounds,Set.of(),ignoreDecor);
  }

  public static boolean crossesOtherRoad(Level level, UUID owner, Vec3 from, Vec3 to) {
    var bounds = new AABB(from,to).inflate(.001);
    var block = net.minecraft.core.BlockPos.ZERO;
    for (var shape : query(level,bounds,Set.of(owner),false))
      if (shape.clip(from,to,block) != null) return true;
    return false;
  }

  private static List<VoxelShape> query(Level level,AABB bounds,Set<UUID> excluded,boolean ignoreDecor) {
    RoadCollisionIndex index;
    if (level instanceof ServerLevel server) {
      var network = RoadNetwork.get(server);
      network.refreshGeometry();
      index = network.collisions;
    } else index = CLIENT.get(level);
    return index == null ? List.of() : index.query(bounds, excluded, ignoreDecor);
  }
}
