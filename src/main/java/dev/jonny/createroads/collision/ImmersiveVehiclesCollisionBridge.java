package dev.jonny.createroads.collision;

import dev.jonny.createroads.CreateRoads;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * MTS/Immersive Vehicles 24.0.0 wheel-physics adapter.
 *
 * <p>Their 1.21.1 WrapperWorld queries real BlockStates, bypassing the vanilla Entity collision
 * hook where Create: Roads exposes its overlay shapes. This adapter supplies the same cached road
 * shapes to the IV wrapper's own queries without placing blocks or taking control of the vehicle's
 * physics.
 *
 * <p>The adapter intentionally has no static type dependency on IV. The mixin is only selected when
 * the IV wrapper class exists, so Create: Roads stays standalone.
 */
public final class ImmersiveVehiclesCollisionBridge {
  private ImmersiveVehiclesCollisionBridge() {}

  private static volatile Access access;
  private static volatile boolean reportedError;
  private static final ThreadLocal<VirtualContacts> CONTACTS =
      ThreadLocal.withInitial(VirtualContacts::new);

  private static final class VirtualContacts {
    WeakReference<Level> level = new WeakReference<>(null);
    long tick = Long.MIN_VALUE;
    final IdentityHashMap<Object, Boolean> points = new IdentityHashMap<>();

    void remember(Level world, Object point) {
      if (level.get() != world || tick != world.getGameTime() || points.size() >= 1024) {
        points.clear();
        level = new WeakReference<>(world);
        tick = world.getGameTime();
      }
      points.put(point, Boolean.TRUE);
    }
  }

  /** Only our exact synthetic contact objects are protected; real block contacts stay native. */
  public static boolean isVirtualContact(Level level, Object point) {
    VirtualContacts contacts = CONTACTS.get();
    return contacts.level.get() == level
        && contacts.tick == level.getGameTime()
        && contacts.points.containsKey(point);
  }

  private record BoxState(AABB bounds, Object collisionDepth, List<Object> positions) {}

  private static final class Access {
    final Field center, widthRadius, heightRadius, depthRadius, collisionDepth, positions;
    final Field x, y, z;
    final Constructor<?> point;

    Access(Object box) throws ReflectiveOperationException {
      Class<?> boxClass = box.getClass();
      center = boxClass.getField("globalCenter");
      widthRadius = boxClass.getField("widthRadius");
      heightRadius = boxClass.getField("heightRadius");
      depthRadius = boxClass.getField("depthRadius");
      collisionDepth = boxClass.getField("currentCollisionDepth");
      positions = boxClass.getField("collidingBlockPositions");
      Class<?> pointClass = center.getType();
      x = pointClass.getField("x");
      y = pointClass.getField("y");
      z = pointClass.getField("z");
      point = pointClass.getConstructor(double.class, double.class, double.class);
    }

    double coord(Object point, Field field) throws ReflectiveOperationException {
      return field.getDouble(point);
    }

    BoxState read(Object box) throws ReflectiveOperationException {
      Object origin = center.get(box);
      double cx = coord(origin, x), cy = coord(origin, y), cz = coord(origin, z);
      double rx = widthRadius.getDouble(box),
          ry = heightRadius.getDouble(box),
          rz = depthRadius.getDouble(box);
      @SuppressWarnings("unchecked")
      List<Object> hits = (List<Object>) positions.get(box);
      return new BoxState(
          new AABB(cx - rx, cy - ry, cz - rz, cx + rx, cy + ry, cz + rz),
          collisionDepth.get(box),
          hits);
    }

    AABB offset(AABB box, Object delta) throws ReflectiveOperationException {
      return box.move(coord(delta, x), coord(delta, y), coord(delta, z));
    }

    Object pointAt(AABB box) throws ReflectiveOperationException {
      return point.newInstance(Math.floor(box.minX), Math.floor(box.minY), Math.floor(box.minZ));
    }
  }

  private static Access access(Object box) throws ReflectiveOperationException {
    Access current = access;
    if (current == null) {
      synchronized (ImmersiveVehiclesCollisionBridge.class) {
        current = access;
        if (current == null) access = current = new Access(box);
      }
    }
    return current;
  }

  private static void reportOnce(Exception e) {
    if (!reportedError) {
      reportedError = true;
      CreateRoads.LOGGER.error("Immersive Vehicles collision adapter failed", e);
    }
  }

  /** Merge road collision depths and contact positions using IV 24.0.0's collision algorithm. */
  public static void update(Level level, Object box, Object motion, boolean ignoreIfGreater) {
    try {
      Access a = access(box);
      BoxState state = a.read(box);
      List<VoxelShape> roads = RoadCollisionAccess.query(level, state.bounds());
      Object contact = merge(a, state, roads, motion, ignoreIfGreater);
      if (contact != null) CONTACTS.get().remember(level, contact);
    } catch (ReflectiveOperationException | ClassCastException e) {
      reportOnce(e);
    }
  }

  /** Same adapter with an explicit geometry source for deterministic regression tests. */
  static void merge(List<VoxelShape> roads, Object box, Object motion, boolean ignoreIfGreater)
      throws ReflectiveOperationException {
    Access a = access(box);
    merge(a, a.read(box), roads, motion, ignoreIfGreater);
  }

  private static Object merge(
      Access a, BoxState state, List<VoxelShape> roads, Object motion, boolean ignoreIfGreater)
      throws ReflectiveOperationException {
    if (roads.isEmpty()) return null;
    double mx = a.coord(motion, a.x), my = a.coord(motion, a.y), mz = a.coord(motion, a.z);
    Object depth = state.collisionDepth();
    double dx = a.coord(depth, a.x), dy = a.coord(depth, a.y), dz = a.coord(depth, a.z);
    AABB body = state.bounds();
    AABB firstHit = null;
    for (VoxelShape road : roads)
      for (AABB slab : road.toAabbs()) {
        if (!slab.intersects(body)) continue;
        if (firstHit == null) firstHit = slab;
        if (mx > 0) dx = Math.max(dx, body.maxX - slab.minX);
        else if (mx < 0) dx = Math.min(dx, -(slab.maxX - body.minX));
        if (my > 0) dy = Math.max(dy, body.maxY - slab.minY);
        else if (my < 0) dy = Math.min(dy, -(slab.maxY - body.minY));
        if (mz > 0) dz = Math.max(dz, body.maxZ - slab.minZ);
        else if (mz < 0) dz = Math.min(dz, -(slab.maxZ - body.minZ));
      }
    if (firstHit == null) return null;
    if (ignoreIfGreater) {
      if (mx > 0) dx = Math.min(dx, mx);
      else if (mx < 0) dx = Math.max(dx, mx);
      if (my > 0) dy = Math.min(dy, my);
      else if (my < 0) dy = Math.max(dy, my);
      if (mz > 0) dz = Math.min(dz, mz);
      else if (mz < 0) dz = Math.max(dz, mz);
    }
    a.x.setDouble(depth, dx);
    a.y.setDouble(depth, dy);
    a.z.setDouble(depth, dz);
    if (dx != 0 || dy != 0 || dz != 0) {
      Object contact = a.pointAt(firstHit);
      state.positions().add(contact);
      return contact;
    }
    return null;
  }

  /** IV's separate overlap check is used for wheel climbability and vehicle rotations. */
  public static boolean overlaps(Level level, Object box, Object offset) {
    try {
      Access a = access(box);
      AABB bounds = a.offset(a.read(box).bounds(), offset);
      for (VoxelShape shape : RoadCollisionAccess.query(level, bounds)) {
        for (AABB slab : shape.toAabbs()) if (slab.intersects(bounds)) return true;
      }
    } catch (ReflectiveOperationException | ClassCastException e) {
      reportOnce(e);
    }
    return false;
  }
}
