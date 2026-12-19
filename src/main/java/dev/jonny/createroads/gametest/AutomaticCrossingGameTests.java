package dev.jonny.createroads.gametest;

import dev.jonny.createroads.*;
import dev.jonny.createroads.crossing.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class AutomaticCrossingGameTests {
  @SuppressWarnings({"rawtypes", "unchecked"})
  private static BlockState setting(BlockState state, String key, String value) {
    Property p =
        state.getProperties().stream()
            .filter(v -> v.getName().equals(key))
            .findFirst()
            .orElseThrow();
    return state.setValue(p, (Comparable) p.getValue(value).orElseThrow());
  }

  private static RoadSpline road(UUID owner, V3 a, V3 b) {
    return new RoadSpline(
        UUID.randomUUID(),
        owner,
        1,
        List.of(new RoadControlPoint(a, 0), new RoadControlPoint(b, 0)),
        RoadSettings.defaults(),
        List.of());
  }

  private static RoadModule crossing(RoadNetwork n, RoadSpline road) {
    return n.modules().stream()
        .filter(CrossingData::automatic)
        .filter(m -> m.roads().contains(road.id()))
        .findFirst()
        .orElse(null);
  }

  private static void cleanup(RoadNetwork n, RoadSpline road) {
    new ArrayList<>(n.modules())
        .stream().filter(m -> m.roads().contains(road.id())).forEach(m -> n.removeModule(m.id()));
    n.removeRoad(road.id());
    n.refreshGeometry();
  }

  @GameTest(batch = "crossing_create_width", template = "empty", timeoutTicks = 6000)
  public static void segmentedCreateGraphCoversEveryLaneAndBothShoulders(GameTestHelper h)
      throws Exception {
    if (!CreateTrackBridge.present()) {
      h.succeed();
      return;
    }
    var p = CosmeticRoadGameTests.player(h);
    var n = RoadNetwork.get(h.getLevel());
    var at = h.absolutePos(new BlockPos(10, 20, 10));
    double x = at.getX() + .5, y = at.getY(), z = at.getZ() + .5;
    var r =
        new RoadSpline(
            UUID.randomUUID(),
            p.getUUID(),
            1,
            List.of(
                new RoadControlPoint(new V3(x, y, z - 20), 0),
                new RoadControlPoint(new V3(x, y, z + 20), 0)),
            new RoadSettings(8, 3.5, 1, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50),
            List.of());
    n.put(r);
    n.refreshGeometry();
    var loader = AutomaticCrossingGameTests.class.getClassLoader();
    var graphClass =
        Class.forName("com.simibubi.create.content.trains.graph.TrackGraph", true, loader);
    var locationClass =
        Class.forName("com.simibubi.create.content.trains.graph.TrackNodeLocation", true, loader);
    var nodeClass =
        Class.forName("com.simibubi.create.content.trains.graph.TrackNode", true, loader);
    var edgeClass =
        Class.forName("com.simibubi.create.content.trains.graph.TrackEdge", true, loader);
    var curveClass =
        Class.forName("com.simibubi.create.content.trains.track.BezierConnection", true, loader);
    var materialClass =
        Class.forName("com.simibubi.create.content.trains.track.TrackMaterial", true, loader);
    var graph = graphClass.getConstructor().newInstance();
    var ids = (AtomicInteger) graphClass.getField("nodeNetIdGenerator").get(null);
    var nodes = new ArrayList<Object>();
    for (double offset : new double[] {-28, -3, 1, 28}) {
      var loc =
          locationClass
              .getConstructor(double.class, double.class, double.class)
              .newInstance(at.getX() + offset, y, z);
      locationClass
          .getMethod("in", net.minecraft.world.level.Level.class)
          .invoke(loc, h.getLevel());
      graphClass
          .getMethod("loadNode", locationClass, int.class, Vec3.class)
          .invoke(graph, loc, ids.getAndIncrement(), new Vec3(0, 1, 0));
      nodes.add(graphClass.getMethod("locateNode", locationClass).invoke(graph, loc));
    }
    var material = materialClass.getField("ANDESITE").get(null);
    var constructor = edgeClass.getConstructor(nodeClass, nodeClass, curveClass, materialClass);
    var put = graphClass.getMethod("putConnection", nodeClass, nodeClass, edgeClass);
    for (int i = 1; i < nodes.size(); i++) {
      var a = nodes.get(i - 1);
      var b = nodes.get(i);
      put.invoke(graph, a, b, constructor.newInstance(a, b, null, material));
      put.invoke(graph, b, a, constructor.newInstance(b, a, null, material));
    }
    var manager =
        Class.forName("com.simibubi.create.Create", true, loader).getField("RAILWAYS").get(null);
    manager.getClass().getMethod("putGraphWithDefaultGroup", graphClass).invoke(manager, graph);
    h.succeedWhen(
        () -> {
          var m = crossing(n, r);
          h.assertTrue(m != null, "Waiting for wide crossing");
          var mesh =
              n.moduleGeometry.entries().stream()
                  .filter(e -> e.module().id().equals(m.id()))
                  .findFirst()
                  .orElseThrow()
                  .mesh();
          var gf = new org.locationtech.jts.geom.GeometryFactory();
          var polygons = new ArrayList<org.locationtech.jts.geom.Geometry>();
          for (var q : mesh.quads()) {
            var face =
                gf.createPolygon(
                    new org.locationtech.jts.geom.Coordinate[] {
                      new org.locationtech.jts.geom.Coordinate(q.a().x(), q.a().z()),
                      new org.locationtech.jts.geom.Coordinate(q.b().x(), q.b().z()),
                      new org.locationtech.jts.geom.Coordinate(q.c().x(), q.c().z()),
                      new org.locationtech.jts.geom.Coordinate(q.a().x(), q.a().z())
                    });
            if (face.getArea() > 1e-9) polygons.add(face);
          }
          var area = org.locationtech.jts.operation.overlayng.OverlayNGRobust.union(polygons, gf);
          double half = r.settings().width() / 2;
          for (double px = x - half + .1; px < x + half - .1; px += .5)
            h.assertTrue(
                area.covers(gf.createPoint(new org.locationtech.jts.geom.Coordinate(px, z))),
                "Crossing is missing lanes or shoulders at x=" + px);
          cleanup(n, r);
          try {
            manager.getClass().getMethod("removeGraphAndGroup", graphClass).invoke(manager, graph);
          } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
          }
        });
  }

  @GameTest(batch = "crossing_create_straight", template = "empty", timeoutTicks = 6000)
  public static void existingRoadDetectsNewTracksAndRemovesPanelsAfterTrackRemoval(
      GameTestHelper h) {
    if (!CreateTrackBridge.present()) {
      h.succeed();
      return;
    }
    h.assertTrue(
        CreateTrackBridge.available(),
        "Create adapter signatures must match the installed runtime");
    var p = CosmeticRoadGameTests.player(h);
    var n = RoadNetwork.get(h.getLevel());
    var at = h.absolutePos(new BlockPos(10, 20, 10));
    int y = at.getY();
    var r =
        road(
            p.getUUID(),
            new V3(at.getX() + .5, y, at.getZ() - 20 + .5),
            new V3(at.getX() + .5, y, at.getZ() + 20 + .5));
    var upper =
        new RoadSpline(
            UUID.randomUUID(),
            r.owner(),
            1,
            r.points().stream().map(cp -> cp.moved(cp.position().add(0, 8, 0))).toList(),
            r.settings(),
            List.of());
    n.put(r);
    n.put(upper);
    n.refreshGeometry();
    var track = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:track"));
    var state = setting(track.defaultBlockState(), "shape", "xo");
    var blocks = new ArrayList<BlockPos>();
    var forced = new HashSet<Long>();
    for (int x = -14; x <= 14; x++) {
      var b = at.offset(x, 0, 0);
      blocks.add(b);
      long chunk = net.minecraft.world.level.ChunkPos.asLong(b.getX() >> 4, b.getZ() >> 4);
      if (forced.add(chunk)) h.getLevel().setChunkForced(b.getX() >> 4, b.getZ() >> 4, true);
      h.getLevel().setBlock(b, state, 3);
    }
    var stage = new AtomicInteger();
    h.succeedWhen(
        () -> {
          if (stage.get() == 0) {
            var m = crossing(n, r);
            h.assertTrue(
                m != null,
                "Track placement must automatically produce panels on the existing road");
            h.assertTrue(
                crossing(n, upper) == null,
                "A deck eight blocks above the track is not a level crossing");
            var entry =
                n.moduleGeometry.entries().stream()
                    .filter(e -> e.module().id().equals(m.id()))
                    .findFirst()
                    .orElseThrow();
            h.assertTrue(
                !entry.mesh().quads().isEmpty() && !entry.mesh().collision().isEmpty(),
                "Panels need real mesh and collision");
            var box = entry.mesh().collision().getFirst();
            h.assertTrue(
                h.getLevel()
                    .getBlockCollisions(
                        p, new AABB(box.x0(), box.y0(), box.z0(), box.x1(), box.y1(), box.z1()))
                    .iterator()
                    .hasNext(),
                "World collision queries must see crossing panels");
            var saved = RoadNetwork.load(n.save(new CompoundTag(), null), null);
            h.assertTrue(saved.modules().contains(m), "Derived panels must persist");
            h.assertTrue(
                n.road(r.id()).paint().equals(r.paint())
                    && n.road(r.id()).points().equals(r.points()),
                "Automatic panels must preserve road data");
            n.put(
                new RoadSpline(
                    r.id(),
                    r.owner(),
                    r.revision() + 1,
                    r.points().stream().map(cp -> cp.moved(cp.position().add(0, 1, 0))).toList(),
                    r.settings(),
                    r.junctions(),
                    r.paint()));
            stage.incrementAndGet();
            throw new GameTestAssertException("Waiting for raised-road cleanup");
          }
          if (stage.get() == 1) {
            h.assertTrue(
                crossing(n, r) == null,
                "Raising the road away from the track must remove the crossing");
            n.put(
                new RoadSpline(
                    r.id(),
                    r.owner(),
                    r.revision() + 2,
                    r.points(),
                    r.settings(),
                    r.junctions(),
                    r.paint()));
            stage.incrementAndGet();
            throw new GameTestAssertException("Waiting for road reconnection");
          }
          if (stage.get() == 2) {
            h.assertTrue(
                crossing(n, r) != null, "Restoring road elevation must regenerate the crossing");
            blocks.forEach(b -> h.getLevel().setBlock(b, Blocks.AIR.defaultBlockState(), 3));
            stage.incrementAndGet();
            throw new GameTestAssertException("Waiting for automatic crossing cleanup");
          }
          h.assertTrue(
              crossing(n, r) == null, "Removing rails must automatically remove their panels");
          cleanup(n, r);
          cleanup(n, upper);
          forced.forEach(c -> h.getLevel().setChunkForced((int) (long) c, (int) (c >> 32), false));
        });
  }

  @GameTest(batch = "crossing_create_curve", template = "empty", timeoutTicks = 6000)
  public static void newRoadDetectsActualCreateBezierConnectionBetweenTrackBlocks(GameTestHelper h)
      throws Exception {
    if (!CreateTrackBridge.present()) {
      h.succeed();
      return;
    }
    var p = CosmeticRoadGameTests.player(h);
    var n = RoadNetwork.get(h.getLevel());
    var at = h.absolutePos(new BlockPos(10, 20, 10));
    var a = at;
    var b = at.offset(24, 0, 16);
    var track = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:track"));
    var state = setting(setting(track.defaultBlockState(), "shape", "xo"), "turn", "true");
    var forced = new HashSet<Long>();
    for (int x = (a.getX() >> 4) - 1; x <= (b.getX() >> 4) + 1; x++)
      for (int z = (a.getZ() >> 4) - 1; z <= (b.getZ() >> 4) + 1; z++) {
        long chunk = net.minecraft.world.level.ChunkPos.asLong(x, z);
        forced.add(chunk);
        h.getLevel().setChunkForced(x, z, true);
      }
    h.getLevel().setBlock(a, state, 3);
    h.getLevel().setBlock(b, state, 3);
    var loader = AutomaticCrossingGameTests.class.getClassLoader();
    var couple = Class.forName("net.createmod.catnip.data.Couple", true, loader);
    var pair = couple.getMethod("create", Object.class, Object.class);
    var curveClass =
        Class.forName("com.simibubi.create.content.trains.track.BezierConnection", true, loader);
    var matClass =
        Class.forName("com.simibubi.create.content.trains.track.TrackMaterial", true, loader);
    var mat = matClass.getField("ANDESITE").get(null);
    Object positions = pair.invoke(null, a, b),
        starts =
            pair.invoke(
                null,
                Vec3.atBottomCenterOf(a).add(.5, 0, 0),
                Vec3.atBottomCenterOf(b).add(-.5, 0, 0)),
        axes = pair.invoke(null, new Vec3(1, 0, 0), new Vec3(-1, 0, 0)),
        normals = pair.invoke(null, new Vec3(0, 1, 0), new Vec3(0, 1, 0));
    var curve =
        curveClass
            .getConstructor(couple, couple, couple, couple, boolean.class, boolean.class, matClass)
            .newInstance(positions, starts, axes, normals, true, false, mat);
    var beA = h.getLevel().getBlockEntity(a);
    var beB = h.getLevel().getBlockEntity(b);
    beA.getClass().getMethod("addConnection", curveClass).invoke(beA, curve);
    beB.getClass()
        .getMethod("addConnection", curveClass)
        .invoke(beB, curveClass.getMethod("secondary").invoke(curve));
    var r =
        road(
            p.getUUID(),
            new V3(at.getX() + 12.5, at.getY(), at.getZ() - 12 + .5),
            new V3(at.getX() + 12.5, at.getY(), at.getZ() + 32 + .5));
    // The road is created after the actual curved rail connection exists.
    n.put(r);
    n.refreshGeometry();
    h.succeedWhen(
        () -> {
          var m = crossing(n, r);
          h.assertTrue(
              m != null, "A road must detect a curved rail span away from endpoint blocks");
          h.assertTrue(
              CrossingData.paths(m).stream().anyMatch(path -> path.size() > 2),
              "Curved geometry must use sampled Bezier positions");
          h.assertTrue(
              n.moduleGeometry.entries().stream()
                  .anyMatch(e -> e.module().id().equals(m.id()) && !e.mesh().quads().isEmpty()),
              "Curved crossing panels must generate");
          h.getLevel().setBlock(a, Blocks.AIR.defaultBlockState(), 3);
          h.getLevel().setBlock(b, Blocks.AIR.defaultBlockState(), 3);
          cleanup(n, r);
          forced.forEach(c -> h.getLevel().setChunkForced((int) (long) c, (int) (c >> 32), false));
        });
  }
}
