package dev.jonny.createroads.gametest;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.crossing.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import dev.jonny.createroads.signals.SignalBlock;
import dev.jonny.createroads.signals.SignalBlock.Aspect;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class SignalGameTests {
  @GameTest(template = "empty", timeoutTicks = 140, batch = "railway_redstone_gate")
  public static void redstoneGateWarnsFlashesAndReopens(GameTestHelper h) {
    var gate = new BlockPos(1, 2, 1);
    var power = gate.east();
    h.setBlock(gate, CreateRoads.RAILWAY_GATE.get().defaultBlockState());
    h.setBlock(power, Blocks.REDSTONE_BLOCK);
    h.startSequence().thenWaitUntil(() -> {
      var aspect = h.getBlockState(gate).getValue(SignalBlock.ASPECT);
      h.assertTrue(aspect == Aspect.WARN_LEFT || aspect == Aspect.WARN_RIGHT, "Warn before lowering");
    }).thenWaitUntil(() -> h.assertTrue(h.getBlockState(gate).getValue(SignalBlock.ASPECT) == Aspect.DOWN_LEFT,
        "Gate closes and flashes"))
        .thenWaitUntil(() -> h.assertTrue(h.getBlockState(gate).getValue(SignalBlock.ASPECT) == Aspect.DOWN_RIGHT,
            "Opposite lamp flashes with gate down"))
        .thenExecute(() -> h.setBlock(power, Blocks.AIR)).thenIdle(12)
        .thenExecute(() -> h.assertTrue(h.getBlockState(gate).getValue(SignalBlock.ASPECT) != Aspect.DARK,
            "Gate holds briefly after release"))
        .thenWaitUntil(() -> h.assertTrue(h.getBlockState(gate).getValue(SignalBlock.ASPECT) == Aspect.DARK,
            "Gate reopens safely")).thenSucceed();
  }

  @GameTest(template = "empty", timeoutTicks = 240, batch = "modular_crossing_signals")
  public static void modularGateAndRoofLightsFollowTheBase(GameTestHelper h) {
    var base=new BlockPos(5,4,5);
    var gate=base.east();
    var curb = base.above();
    var foot = base.west(3);
    var roof = foot.above(4).west(9).below();
    h.setBlock(base,CreateRoads.CROSSING_BASE.get());
    h.setBlock(curb,CreateRoads.CURB_LIGHTS.get());
    h.setBlock(curb.above(),CreateRoads.TRACK_PLAQUE.get());
    h.setBlock(curb.above(2),CreateRoads.RAILWAY_CROSSBUCK.get());
    h.setBlock(gate,CreateRoads.RAILWAY_GATE_LIT.get());
    for (int offset = 0; offset <= 3; offset++)
      h.setBlock(base.below().west(offset),CreateRoads.SIGNAL_LINK.get());
    h.setBlock(foot,CreateRoads.GANTRY_FOOTING.get());
    for (int height = 1; height < 4; height++)
      h.setBlock(foot.above(height),CreateRoads.GANTRY_MAST.get());
    h.setBlock(foot.above(4),CreateRoads.GANTRY_BRACKET.get());
    for (int offset = 1; offset < 9; offset++)
      h.setBlock(foot.above(4).west(offset),CreateRoads.CROSSING_EXTENDER.get());
    h.setBlock(foot.above(4).west(9),CreateRoads.GANTRY_END.get());
    h.setBlock(roof,CreateRoads.CROSSING_LIGHTS.get());
    h.setBlock(base.south(),Blocks.REDSTONE_BLOCK);
    h.startSequence().thenWaitUntil(()->{
      var at=h.getBlockState(gate).getValue(SignalBlock.ASPECT);
      h.assertTrue(at==Aspect.WARN_LEFT || at==Aspect.WARN_RIGHT,"Gate receives base warning");
      h.assertTrue(at==h.getBlockState(roof).getValue(SignalBlock.ASPECT)
          && at==h.getBlockState(curb).getValue(SignalBlock.ASPECT),
          "The separate curb and overhead heads stay in phase through the buried link");
    }).thenWaitUntil(()->h.assertTrue(h.getBlockState(gate).getValue(SignalBlock.ASPECT)==Aspect.DOWN_LEFT,
        "The modular gate closes")).thenExecute(()->h.setBlock(base.south(),Blocks.AIR))
      .thenWaitUntil(()->h.assertTrue(h.getBlockState(gate).getValue(SignalBlock.ASPECT)==Aspect.DARK
          && h.getBlockState(roof).getValue(SignalBlock.ASPECT)==Aspect.DARK
          && h.getBlockState(curb).getValue(SignalBlock.ASPECT)==Aspect.DARK,"All linked parts reset"))
      .thenSucceed();
  }

  @GameTest(template = "empty", timeoutTicks = 470, batch = "opposing_signal_groups")
  public static void headsShareOppositeGreen(GameTestHelper h) {
    var level = h.getLevel();
    var base = h.absolutePos(BlockPos.ZERO).above(56).offset(6, 0, 6);
    var at = center(base);
    var id = UUID.randomUUID();
    var ns = road(at.add(0, 0, -20), at.add(0, 0, 20), List.of(id));
    var ew = road(at.add(-20, 0, 0), at.add(20, 0, 0), List.of(id));
    var net = RoadNetwork.get(level);
    net.put(ns);
    net.put(ew);
    net.put(new RoadJunction(id, at, List.of(new RoadJunction.Attachment(ns.id(), 0, .5),
        new RoadJunction.Attachment(ew.id(), 0, .5)), "cross", Set.of(), ""));
    net.refreshGeometry();
    var north = base.offset(-4, 2, -7);
    var south = base.offset(4, 2, 7);
    var east = base.offset(7, 2, -4);
    var west = base.offset(-7, 2, 4);
    var head = CreateRoads.TRAFFIC_LIGHT.get();
    var pole = north.above();
    var mast = pole.above();
    var modular = mast.east();
    var arrow = modular.east();
    place(level, north, CreateRoads.TRAFFIC_BASE.get(), Direction.NORTH);
    place(level, pole, CreateRoads.TRAFFIC_POLE.get(), Direction.NORTH);
    place(level, mast, CreateRoads.TRAFFIC_ARM.get(), Direction.NORTH);
    // The east-facing parts must take their approach from the north-facing controller.
    place(level, modular, CreateRoads.TRAFFIC_HEAD.get(), Direction.EAST);
    place(level, arrow, CreateRoads.TRAFFIC_ARROW.get(), Direction.EAST);
    place(level, south, head, Direction.SOUTH);
    place(level, east, head, Direction.EAST);
    place(level, west, head, Direction.WEST);
    h.startSequence().thenWaitUntil(() -> h.assertTrue(read(level, north) == Aspect.GREEN && read(level, south) == Aspect.GREEN
        && read(level, modular) == Aspect.GREEN && read(level, arrow) == Aspect.GREEN
        && read(level, east) == Aspect.RED && read(level, west) == Aspect.RED, "North–south pair shares green"))
        .thenWaitUntil(() -> h.assertTrue(read(level, east) == Aspect.GREEN && read(level, west) == Aspect.GREEN
            && read(level, north) == Aspect.RED && read(level, south) == Aspect.RED
            && read(level, modular) == Aspect.RED && read(level, arrow) == Aspect.RED, "East–west pair shares green"))
        .thenExecute(() -> {
          for (var pos : List.of(north, south, east, west, pole, mast, modular, arrow)) level.removeBlock(pos, false);
          net.removeJunction(id);
          net.removeRoad(ns.id());
          net.removeRoad(ew.id());
          net.refreshGeometry();
        }).thenSucceed();
  }

  @GameTest(template = "empty", timeoutTicks = 450, batch = "two_create_track_signals")
  public static void createTrainsHoldBothGatesUntilBothTracksClear(GameTestHelper h) throws Exception {
    if (!CreateTrackBridge.present()) {
      h.succeed();
      return;
    }
    var level = h.getLevel();
    var base = h.absolutePos(new BlockPos(4, 34, 4));
    var at = center(base);
    var road = road(at.add(0, 0, -15), at.add(0, 0, 15), List.of());
    var net = RoadNetwork.get(level);
    net.put(road);
    net.refreshGeometry();
    var manager = Class.forName("com.simibubi.create.Create").getField("RAILWAYS").get(null);
    var first = train(level, manager, at.add(0, 0, -2.2), road.owner(), 17D, 15D, .34);
    var second = train(level, manager, at.add(0, 0, 2.2), road.owner(), 50D, 48D, -.34);
    @SuppressWarnings("unchecked")
    var trains = (Map<UUID, Object>) manager.getClass().getField("trains").get(manager);
    var north = base.offset(-4, 0, -7);
    var south = base.offset(4, 0, 7);
    place(level, north, CreateRoads.RAILWAY_GATE.get(), Direction.NORTH);
    place(level, south, CreateRoads.RAILWAY_GATE.get(), Direction.SOUTH);
    h.startSequence().thenWaitUntil(() -> h.assertTrue(net.modules().stream()
          .anyMatch(m -> CrossingData.automatic(m) && m.roads().contains(road.id())), "Waiting for crossing geometry"))
        .thenExecute(() -> {
          trains.put(first.id, first.train);
          trains.put(second.id, second.train);
        }).thenWaitUntil(() -> h.assertTrue(down(level, north) && down(level, south),
            "Both gates respond to actual Create graph and carriage positions"))
        .thenExecute(() -> trains.remove(first.id)).thenIdle(34)
        .thenExecute(() -> h.assertTrue(down(level, north) && down(level, south), "Second track still holds both gates"))
        .thenExecute(() -> trains.remove(second.id))
        .thenWaitUntil(() -> h.assertTrue(read(level, north) == Aspect.DARK && read(level, south) == Aspect.DARK,
            "Gates open after the last train clears"))
        .thenExecute(() -> {
          level.removeBlock(north, false);
          level.removeBlock(south, false);
          net.removeRoad(road.id());
          net.refreshGeometry();
          try {
            manager.getClass().getMethod("removeGraphAndGroup", type("graph.TrackGraph")).invoke(manager, first.graph);
            manager.getClass().getMethod("removeGraphAndGroup", type("graph.TrackGraph")).invoke(manager, second.graph);
          } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
          }
        }).thenSucceed();
  }

  private record TrainFixture(UUID id, Object train, Object graph) {}

  private static TrainFixture train(ServerLevel level, Object manager, V3 at, UUID owner, double front, double rear,
      double speed) throws Exception {
    var graphType = type("graph.TrackGraph");
    var loc = type("graph.TrackNodeLocation");
    var node = type("graph.TrackNode");
    var edge = type("graph.TrackEdge");
    var material = type("track.TrackMaterial");
    var graph = graphType.getConstructor().newInstance();
    var ids = (AtomicInteger) graphType.getField("nodeNetIdGenerator").get(null);
    var endpoints = new ArrayList<Object>();
    for (double x : new double[]{at.x() - 32, at.x() + 32}) {
      var p = loc.getConstructor(double.class, double.class, double.class).newInstance(x, at.y(), at.z());
      loc.getMethod("in", Level.class).invoke(p, level);
      graphType.getMethod("loadNode", loc, int.class, Vec3.class).invoke(graph, p, ids.getAndIncrement(), new Vec3(0, 1, 0));
      endpoints.add(graphType.getMethod("locateNode", loc).invoke(graph, p));
    }
    var connector = edge.getConstructor(node, node, type("track.BezierConnection"), material);
    var andesite = material.getField("ANDESITE").get(null);
    var a = endpoints.getFirst();
    var b = endpoints.getLast();
    var ab = connector.newInstance(a, b, null, andesite);
    var put = graphType.getMethod("putConnection", node, node, edge);
    put.invoke(graph, a, b, ab);
    put.invoke(graph, b, a, connector.newInstance(b, a, null, andesite));
    manager.getClass().getMethod("putGraphWithDefaultGroup", graphType).invoke(manager, graph);
    var travel = type("entity.TravellingPoint");
    var points = travel.getConstructor(node, node, edge, double.class, boolean.class);
    var bogey = type("entity.CarriageBogey");
    var small = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:small_bogey"));
    var wheel = bogey.getConstructor(type("bogey.AbstractBogeyBlock"), boolean.class, CompoundTag.class, travel, travel)
        .newInstance(small, false, new CompoundTag(), points.newInstance(a, b, ab, front, false),
            points.newInstance(a, b, ab, rear, false));
    var carriage = type("entity.Carriage").getConstructor(bogey, bogey, int.class).newInstance(wheel, null, 0);
    var train = type("entity.Train");
    var id = UUID.randomUUID();
    var instance = train.getConstructor(UUID.class, UUID.class, graphType, List.class, List.class, boolean.class, int.class)
        .newInstance(id, owner, graph, List.of(carriage), List.of(), false, 0);
    train.getField("speed").setDouble(instance, speed);
    return new TrainFixture(id, instance, graph);
  }

  private static Class<?> type(String type) throws ClassNotFoundException {
    return Class.forName("com.simibubi.create.content.trains." + type);
  }

  private static void place(ServerLevel level, BlockPos pos, SignalBlock block, Direction direction) {
    level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(SignalBlock.FACING, direction));
  }

  private static Aspect read(ServerLevel level, BlockPos pos) { return level.getBlockState(pos).getValue(SignalBlock.ASPECT); }
  private static boolean down(ServerLevel level, BlockPos pos) {
    var aspect = read(level, pos);
    return aspect == Aspect.DOWN_LEFT || aspect == Aspect.DOWN_RIGHT;
  }

  private static V3 center(BlockPos pos) { return new V3(pos.getX() + .5, pos.getY(), pos.getZ() + .5); }

  private static RoadSpline road(V3 a, V3 b, List<UUID> junctions) {
    return new RoadSpline(UUID.randomUUID(), UUID.randomUUID(), 1,
        List.of(new RoadControlPoint(a, 0), new RoadControlPoint(b, 0)), RoadSettings.defaults(), junctions);
  }
}
