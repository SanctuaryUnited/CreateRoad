package dev.jonny.createroads.crossing;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.network.RoadEditQueue;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Derived crossings publish atomically after user jobs; no per-road ticking or world replacement.
 */
@EventBusSubscriber(modid = CreateRoads.MOD_ID)
public final class AutomaticCrossings {
  private static final AtomicLong TRACKS = new AtomicLong();
  private static final Map<ServerLevel, State> STATES = new WeakHashMap<>();
  private static CreateTrackBridge.Capture capture;
  private static long captured = -1, capturing, railRevision, stamp = Long.MIN_VALUE;
  private static List<RailPath> rails = List.of();

  private record Shape(List<RoadControlPoint> points, RoadSettings settings) {}

  private record Key(long rails, Map<UUID, Shape> shapes) {}

  private static final class State {
    Future<GeometryState.Ready> future;
    Key requested, applied;
    long epoch, lastEpoch = Long.MIN_VALUE;
  }

  private AutomaticCrossings() {}

  public static void tracksChanged() {
    TRACKS.incrementAndGet();
  }

  @SubscribeEvent
  public static void stopped(ServerStoppedEvent event) {
    for (var state : STATES.values()) if (state.future != null) state.future.cancel(true);
    STATES.clear();
    capture = null;
    captured = -1;
    railRevision = 0;
    stamp = Long.MIN_VALUE;
    rails = List.of();
    TRACKS.incrementAndGet();
  }

  @SubscribeEvent
  public static void tick(ServerTickEvent.Post event) {
    if (CreateTrackBridge.present() && !CreateTrackBridge.available()) return;
    try {
      if (CreateTrackBridge.available()) {
        long now = CreateTrackBridge.stamp();
        if (now != stamp) {
          stamp = now;
          tracksChanged();
        }
        if (capture == null && captured != TRACKS.get()) {
          capturing = TRACKS.get();
          capture = CreateTrackBridge.capture();
        }
        if (capture != null && capture.step()) {
          var next = capture.result();
          if (!next.equals(rails)) {
            rails = next;
            railRevision++;
          }
          captured = capturing;
          capture = null;
        }
      }
      for (var level : event.getServer().getAllLevels()) update(level);
    } catch (ReflectiveOperationException | RuntimeException e) {
      capture = null;
      captured = TRACKS.get();
      CreateRoads.LOGGER.error(
          "Could not refresh automatic Create crossings; retaining last committed geometry.", e);
    }
  }

  private static Key key(RoadNetwork net) {
    var shapes = new HashMap<UUID, Shape>();
    net.roads().forEach(r -> shapes.put(r.id(), new Shape(r.points(), r.settings())));
    return new Key(railRevision, Map.copyOf(shapes));
  }

  private static void update(ServerLevel level) {
    var net = RoadNetwork.get(level);
    if (net.readOnlyReason() != null) return;
    var state = STATES.computeIfAbsent(level, k -> new State());
    if (state.future != null) {
      if (!state.future.isDone()) return;
      try {
        var ready = state.future.get();
        if (net.epoch() == state.epoch && !RoadEditQueue.dimensionBusy(level)) {
          if (ready != null) {
            var before = net.input();
            net.install(ready);
            RoadEditQueue.broadcastDiff(level, before, ready.input());
          }
          state.applied = state.requested;
          state.lastEpoch = net.epoch();
        }
      } catch (Exception e) {
        CreateRoads.LOGGER.error("Automatic level-crossing geometry failed.", e);
        state.applied = state.requested;
      }
      state.future = null;
      return;
    }
    if (level.getGameTime() % 10 != 0 || RoadEditQueue.dimensionBusy(level) || capture != null)
      return;
    if (state.applied != null
        && state.lastEpoch == net.epoch()
        && state.applied.rails() == railRevision) return;
    var next = key(net);
    if (next.equals(state.applied)) {
      state.lastEpoch = net.epoch();
      return;
    }
    if (net.roads().isEmpty() && net.modules().stream().noneMatch(CrossingData::automatic)) {
      state.applied = next;
      state.lastEpoch = net.epoch();
      return;
    }
    state.requested = next;
    state.epoch = net.epoch();
    var base = net.capture();
    var local =
        rails.stream()
            .filter(r -> r.dimension().equals(level.dimension().location().toString()))
            .toList();
    state.future =
        GeometryWorkers.SERVER.submit(
            () -> {
              var input = derive(base.input(), new CrossingBuilder.Index(local));
              return input.modules().equals(base.input().modules())
                  ? null
                  : GeometryState.build(base, input);
            });
  }

  public static GeometryState.Input derive(GeometryState.Input input, CrossingBuilder.Index rails) {
    var modules = new LinkedHashMap<>(input.modules());
    modules.values().removeIf(CrossingData::automatic);
    for (var road : input.roads().values()) {
      if (Thread.currentThread().isInterrupted()) throw new CancellationException();
      for(var module:java.util.Arrays.asList(CrossingBuilder.plan(road,rails),
          CrossingBuilder.streetRunning(road,rails))) {
        if(module==null)continue;
        if (modules.containsKey(module.id())
            || input.roads().containsKey(module.id())
            || input.junctions().containsKey(module.id()))
          throw new IllegalArgumentException(
              "Automatic crossing identity conflicts with existing data.");
        modules.put(module.id(), module);
      }
    }
    return new GeometryState.Input(input.roads(), input.junctions(), modules);
  }
}
