package dev.jonny.createroads.gametest;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.*;

/** Calls the real IV wrapper, verifying the installed mixin rather than invoking the bridge. */
@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class ImmersiveVehiclesGameTests {
  private record IV(Object world, Class<?> box, Class<?> point, Method contact, Method overlap) {
    Object point(double x, double y, double z) throws ReflectiveOperationException {
      return point.getConstructor(double.class, double.class, double.class).newInstance(x, y, z);
    }

    Object wheel(V3 p) throws ReflectiveOperationException {
      return box.getConstructor(point, double.class, double.class, double.class)
          .newInstance(point(p.x(), p.y() + .21, p.z()), .18, .25, .18);
    }

    boolean overlaps(Object b, double x, double y, double z) throws ReflectiveOperationException {
      return (boolean) overlap.invoke(world, b, point(x, y, z), false, false);
    }

    double depth(Object b) throws ReflectiveOperationException {
      return point.getField("y").getDouble(box.getField("currentCollisionDepth").get(b));
    }

    boolean hasContacts(Object b) throws ReflectiveOperationException {
      return !((List<?>) box.getField("collidingBlockPositions").get(b)).isEmpty();
    }
  }

  private static IV iv(GameTestHelper h) throws ReflectiveOperationException {
    try {
      Class<?> world = Class.forName("mcinterface1211.WrapperWorld");
      Class<?> box = Class.forName("minecrafttransportsimulator.baseclasses.BoundingBox");
      Class<?> point = Class.forName("minecrafttransportsimulator.baseclasses.Point3D");
      return new IV(
          world.getMethod("getWrapperFor", Level.class).invoke(null, h.getLevel()),
          box,
          point,
          world.getMethod("updateBoundingBoxCollisions", box, point, boolean.class),
          world.getMethod("checkForCollisions", box, point, boolean.class, boolean.class));
    } catch (ClassNotFoundException absent) {
      if (Boolean.getBoolean("create_roads.requireIVTests")) {
        throw new IllegalStateException(
            "IV test JAR was requested but its classes are missing", absent);
      }
      CreateRoads.LOGGER.info("IV-specific GameTest skipped: IV is absent.");
      h.succeed();
      return null;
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

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void ivSeesNewAndDeletedRoadDespiteItsAirCache(GameTestHelper h) throws Exception {
    IV iv = iv(h);
    if (iv == null) return;
    var road = road(h, false);
    V3 p = road.at(0, .5).add(0, RoadMeshBuilder.SURFACE_OFFSET, 0);
    Object wheel = iv.wheel(p);
    var network = RoadNetwork.get(h.getLevel());
    h.assertTrue(!iv.overlaps(wheel, 0, 0, 0), "Air must not collide before road exists");
    network.put(road);
    try {
      h.assertTrue(iv.overlaps(wheel, 0, 0, 0), "IV air cache must not hide a new overlay road");
      h.assertTrue(!iv.overlaps(wheel, 0, 3, 0), "Offset probe above deck must remain clear");
      iv.contact.invoke(iv.world, wheel, iv.point(0, -.1, 0), false);
      h.assertTrue(
          Math.abs(iv.depth(wheel) + .04) < 1e-6, "IV must receive exact flat-road contact depth");
      h.assertTrue(iv.hasContacts(wheel), "IV must receive wheel-ground contact positions");
      iv.contact.invoke(iv.world, wheel, iv.point(0, -.01, 0), true);
      h.assertTrue(
          Math.abs(iv.depth(wheel) + .01) < 1e-6, "Clamped IV contact must respect motion");
      h.assertTrue(
          h.getLevel().getBlockState(BlockPos.containing(p.x(), p.y(), p.z())).isAir(),
          "Compatibility must not place road blocks");
      network.removeRoad(road.id());
      h.assertTrue(!iv.overlaps(wheel, 0, 0, 0), "Deleted roads must stop colliding immediately");
      h.succeed();
    } finally {
      network.removeRoad(road.id());
    }
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void ivGetsContactsAlongSlopingRoad(GameTestHelper h) throws Exception {
    IV iv = iv(h);
    if (iv == null) return;
    var road = road(h, true);
    var network = RoadNetwork.get(h.getLevel());
    network.put(road);
    try {
      for (double t : new double[] {.2, .5, .8}) {
        V3 p = road.at(0, t).add(0, RoadMeshBuilder.SURFACE_OFFSET, 0);
        Object wheel = iv.wheel(p);
        iv.contact.invoke(iv.world, wheel, iv.point(0, -.2, .1), false);
        h.assertTrue(
            iv.depth(wheel) < 0 && iv.depth(wheel) > -.4,
            "IV wheel must receive a bounded upward correction on slope at " + t);
        h.assertTrue(iv.hasContacts(wheel), "IV must recognize sloping overlay as ground");
        h.assertTrue(
            iv.overlaps(wheel, 0, 0, 0), "IV slope overlap query must see cached geometry");
      }
      h.succeed();
    } finally {
      network.removeRoad(road.id());
    }
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void ivTreatsOnlySyntheticRoadContactsAsUnbreakableSolid(GameTestHelper h)
      throws Exception {
    IV iv = iv(h);
    if (iv == null) return;
    var road = road(h, false);
    var network = RoadNetwork.get(h.getLevel());
    network.put(road);
    BlockPos position = null;
    net.minecraft.world.level.block.state.BlockState previous = null;
    try {
      V3 p = road.at(0, .5).add(0, RoadMeshBuilder.SURFACE_OFFSET, 0);
      Object wheel = iv.wheel(p);
      iv.contact.invoke(iv.world, wheel, iv.point(0, -.1, 0), false);
      var contacts = (List<?>) iv.box.getField("collidingBlockPositions").get(wheel);
      h.assertTrue(!contacts.isEmpty(), "Road probe must produce a synthetic IV contact");
      Object contact = contacts.getLast();
      double x = iv.point.getField("x").getDouble(contact);
      double y = iv.point.getField("y").getDouble(contact);
      double z = iv.point.getField("z").getDouble(contact);
      Object nativePoint = iv.point(x, y, z);
      position = BlockPos.containing(x, y, z);
      previous = h.getLevel().getBlockState(position);
      h.getLevel()
          .setBlockAndUpdate(
              position, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
      Method hardness = iv.world.getClass().getMethod("getBlockHardness", iv.point);
      Method liquid = iv.world.getClass().getMethod("isBlockLiquid", iv.point);
      h.assertTrue(
          (float) hardness.invoke(iv.world, contact) == Float.MAX_VALUE,
          "Synthetic contact must not let IV break terrain under the road");
      float nativeHardness = (float) hardness.invoke(iv.world, nativePoint);
      h.assertTrue(
          nativeHardness > 0 && nativeHardness < Float.MAX_VALUE,
          "A real block contact at identical coordinates must retain native hardness");
      h.getLevel()
          .setBlockAndUpdate(
              position, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
      h.assertTrue(
          (boolean) liquid.invoke(iv.world, nativePoint), "Fixture must contain real water");
      h.assertTrue(!(boolean) liquid.invoke(iv.world, contact), "Road over water is solid to IV");
      h.assertTrue(
          h.getLevel().getBlockState(position).is(net.minecraft.world.level.block.Blocks.WATER),
          "Checking road contacts must not replace existing terrain or water");
      h.succeed();
    } finally {
      if (position != null && previous != null) h.getLevel().setBlockAndUpdate(position, previous);
      network.removeRoad(road.id());
    }
  }
}
