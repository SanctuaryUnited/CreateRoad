package dev.jonny.createroads.signals;

import com.sanctuary.roads.vehicle.RoadVehicle;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import dev.jonny.createroads.signals.SignalBlock.Aspect;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Server-owned signal groups bind to the nearby road mesh. Actual aspects sync as block states. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID)
public final class Signals {
  private static final Map<ServerLevel, State> LEVELS = new WeakHashMap<>();
  private static final int GREEN = 120, AMBER = 32, INTERVAL = GREEN + AMBER + 20;
  private static final int WARN = 24, RELEASE = 26;

  record Link(UUID junction, RailZones.Zone zone, RoadPath path, double station,
      V3 center, V3 forward, int sign, double width) {
    boolean rail() { return zone != null; }
  }

  private static final class Cycle {
    long start = -1, lastTrain = -1, lastBell = Long.MIN_VALUE;

    void update(long tick, boolean detected) {
      if (detected) {
        if (start < 0) start = tick;
        lastTrain = tick;
      } else if (start >= 0 && tick - lastTrain >= RELEASE) {
        start = -1;
      }
    }
  }

  private static final class State {
    final Map<SignalMarker, Long> markers = new WeakHashMap<>();
    final Map<RailZones.Key, Cycle> cycles = new HashMap<>();
    final Map<SignalMarker, Cycle> local = new WeakHashMap<>();
    final Map<UUID, EnumSet<Direction.Axis>> axes = new HashMap<>();
    List<RailZones.Zone> zones = List.of();
    Map<UUID,List<RailZones.Rail>> streetJunctions = Map.of();
    final Set<UUID> streetBlocked = new HashSet<>();
    long epoch = Long.MIN_VALUE;
    boolean rebind = true;
  }

  private Signals() {}

  static void touch(ServerLevel level, SignalMarker marker) {
    var state = LEVELS.computeIfAbsent(level, ignored -> new State());
    if (state.markers.put(marker, level.getGameTime()) == null) state.rebind = true;
  }

  @SubscribeEvent
  public static void tick(LevelTickEvent.Pre event) {
    if (!(event.getLevel() instanceof ServerLevel level)) return;
    var state = LEVELS.get(level);
    long tick = level.getGameTime();
    if (state == null || tick % 4 != 0) return;
    state.markers.entrySet().removeIf(entry -> entry.getKey().isRemoved() || tick - entry.getValue() > 8);
    if (state.markers.isEmpty()) {
      LEVELS.remove(level);
      return;
    }
    var network = RoadNetwork.get(level);
    if (state.epoch != network.epoch()) {
      state.epoch = network.epoch();
      state.zones = RailZones.build(network);
      state.streetJunctions = RailZones.streetJunctions(network);
      state.rebind = true;
    }
    if (state.rebind || tick%20==0) {
      var paths = new HashMap<UUID, RoadPath>();
      for(var marker:state.markers.keySet()) {
        marker.controller=controller(level,marker);
        if(marker.controller==null)marker.link=bind(marker,network,state.zones,paths);
      }
      for(var marker:state.markers.keySet())
        if(marker.controller!=null)marker.link=marker.controller.link;
      state.rebind = false;
    }

    var active = new HashMap<RailZones.Key, RailZones.Zone>();
    var forced = new HashSet<RailZones.Key>();
    state.axes.clear();
    for (var marker : state.markers.keySet()) {
      var link = marker.link;
      if (link == null) continue;
      if (link.rail()) {
        active.put(link.zone.key(), link.zone);
        if (level.hasNeighborSignal(marker.getBlockPos())) forced.add(link.zone.key());
      } else {
        state.axes.computeIfAbsent(link.junction, ignored -> EnumSet.noneOf(Direction.Axis.class)).add(axis(link.forward));
      }
    }
    state.cycles.keySet().retainAll(active.keySet());
    state.streetBlocked.clear();
    if (!active.isEmpty() || !state.streetJunctions.isEmpty()) {
      var trains = RailZones.sample(level);
      state.streetJunctions.forEach((junction,rails)->{
        if(!trains.available() || trains.positions().stream().anyMatch(train->RailZones.warns(rails,train)))
          state.streetBlocked.add(junction);
      });
      for (var zone : active.values()) {
        boolean occupied = !trains.available() || forced.contains(zone.key())
            || trains.positions().stream().anyMatch(train -> RailZones.warns(zone, train));
        state.cycles.computeIfAbsent(zone.key(), ignored -> new Cycle()).update(tick, occupied);
      }
    }
    var bellMasters=new IdentityHashMap<Cycle,SignalMarker>();
    for (var marker:state.markers.keySet()) {
      if(!marker.kind().rail() || marker.controller!=null)continue;
      var cycle=cycle(level,state,marker,tick);
      if(cycle==null || cycle.start<0)continue;
      bellMasters.merge(cycle,marker,(a,b)->a.kind().controller()!=b.kind().controller()
          ? a.kind().controller()?a:b : a.getBlockPos().asLong()<b.getBlockPos().asLong()?a:b);
    }
    for(var entry:bellMasters.entrySet()) {
      var cycle=entry.getKey();
      var marker=entry.getValue();
      long beat=(tick-cycle.start)/marker.bell.interval;
      long at=cycle.start+beat*marker.bell.interval;
      if(cycle.lastBell==at)continue;
      cycle.lastBell=at;
      level.playSound(null,marker.getBlockPos(),SoundEvents.NOTE_BLOCK_BELL.value(),SoundSource.BLOCKS,
          .82F,marker.bell.pitch);
    }
    for (var marker : state.markers.keySet()) apply(level, network, marker, state, tick);
  }

  private static Cycle cycle(ServerLevel level,State state,SignalMarker marker,long tick) {
    var root=marker.controller==null?marker:marker.controller;
    if(root.link!=null && root.link.rail())return state.cycles.get(root.link.zone.key());
    var cycle=state.local.computeIfAbsent(root, ignored -> new Cycle());
    cycle.update(tick,level.hasNeighborSignal(root.getBlockPos()));
    return cycle;
  }

  /** Resolve physically joined pieces. Loaded chunks only, with a fixed search budget. */
  private static SignalMarker controller(ServerLevel level,SignalMarker marker) {
    var kind=marker.kind();
    if(kind.controller() || kind==SignalBlock.Kind.HEAD)return null;
    var queue=new ArrayDeque<BlockPos>();
    var seen=new HashSet<BlockPos>();
    queue.add(marker.getBlockPos());
    seen.add(marker.getBlockPos());
    int visitedParts = 0;
    while (!queue.isEmpty() && visitedParts < 128) {
      var pos=queue.removeFirst();
      if(!level.hasChunkAt(pos) || !(level.getBlockState(pos).getBlock() instanceof SignalBlock other))continue;
      if(kind.rail() ? !other.kind().railAssembly() : !other.kind().trafficAssembly())continue;
      visitedParts++;
      if(other.kind().controller() && level.getBlockEntity(pos) instanceof SignalMarker base)return base;
      for(var direction:Direction.values()) {
        var next=pos.relative(direction);
        if(seen.add(next))queue.addLast(next);
      }
    }
    return null;
  }

  private static Link bind(SignalMarker marker, RoadNetwork network,
      List<RailZones.Zone> zones, Map<UUID, RoadPath> paths) {
    var pos = marker.getBlockPos();
    var origin = new V3(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
    var face = marker.getBlockState().getValue(SignalBlock.FACING);
    var incoming = new V3(-face.getStepX(), 0, -face.getStepZ());
    Link best = null;
    double distance = 30;
    if (marker.kind().rail()) {
      for (var zone : zones) {
        var path = zone.road();
        if (path.at((zone.start() + zone.end()) * .5).position().sub(origin).horizontal()
            > (zone.end() - zone.start()) * .5 + 30) continue;
        var at = path.closest(origin);
        var heading = forward(path, at);
        int sign = heading.dot(incoming) >= 0 ? 1 : -1;
        double edge = sign > 0 ? zone.start() : zone.end();
        double gap = (edge - at.distance()) * sign;
        var offset = origin.sub(at.position());
        double width = path.half(at) + 1.2;
        if (gap < -1 || gap > 13 || Math.abs(offset.y()) > 3 || offset.horizontal() > width + 3
            || Math.abs(heading.dot(incoming)) < .5) continue;
        double score = offset.horizontal() + Math.abs(gap);
        if (score >= distance) continue;
        distance = score;
        var stop = path.at(sign > 0 ? Math.min(edge - .35, at.distance()) : Math.max(edge + .35, at.distance()));
        best = new Link(null, zone, path, stop.distance(), stop.position(), forward(path, stop).mul(sign), sign, width);
      }
      return best;
    }

    for (var junction : network.junctions()) {
      var towards = junction.position().sub(origin);
      if (towards.horizontal() > 26 || Math.abs(towards.y()) > 8 || towards.dot(incoming) < 2) continue;
      for (var arm : junction.attachments()) {
        var road = network.road(arm.road());
        if (road == null) continue;
        var path = paths.computeIfAbsent(road.id(), ignored -> new RoadPath(road));
        var at = path.closest(origin);
        var heading = forward(path, at);
        var offset = origin.sub(at.position());
        double width = path.half(at) + .9;
        if (offset.horizontal() > width + 4 || Math.abs(offset.y()) > 8 || Math.abs(heading.dot(incoming)) < .6) continue;
        int sign = heading.dot(incoming) >= 0 ? 1 : -1;
        if ((path.distance(arm.segment(), arm.t()) - at.distance()) * sign < .7) continue;
        double score = towards.horizontal() + offset.horizontal() * .7;
        if (score >= distance) continue;
        distance = score;
        best = new Link(junction.id(), null, path, at.distance(), at.position(), heading.mul(sign), sign, width);
      }
    }
    return best;
  }

  private static V3 forward(RoadPath path, RoadSpline.Sample at) {
    var direction = path.road.tangent(at.segment(), at.t());
    return new V3(direction.x(), 0, direction.z()).normalized();
  }

  private static void apply(ServerLevel level, RoadNetwork net, SignalMarker marker, State state, long tick) {
    var pos = marker.getBlockPos();
    var block = marker.getBlockState();
    var link = marker.link;
    var aspect = Aspect.DARK;
    var next = block;
    if (marker.kind().rail()) {
      var cycle=cycle(level,state,marker,tick);
      if(marker.kind().gate()) {
        var settings=marker.controller==null?marker:marker.controller;
        if(!marker.manualSweep && (settings.side!=SignalMarker.Handedness.AUTO || link!=null)) {
          boolean left=settings.side==SignalMarker.Handedness.LEFT
              || settings.side==SignalMarker.Handedness.AUTO
                  && link.path.road.settings().trafficSide()==RoadSettings.TrafficSide.LEFT;
          next=next.setValue(SignalBlock.REVERSED,left);
        }
        if(marker.armOverride>0)next=next.setValue(SignalBlock.ARM,marker.armOverride);
        else if(link!=null) {
          // With correct curb placement the default arm ends near the painted median.
          var offset=new V3(pos.getX()+.5,pos.getY(),pos.getZ()+.5).sub(link.center);
          double reach=lateral(offset,link.forward);
          next=next.setValue(SignalBlock.ARM,Math.clamp((int)Math.round(reach),3,12));
        }
      }
      if (cycle!=null && cycle.start>=0) {
        long elapsed=tick-cycle.start;
        boolean alternate=(elapsed/8&1)!=0;
        aspect=elapsed<WARN ? (alternate?Aspect.WARN_RIGHT:Aspect.WARN_LEFT)
            : (alternate?Aspect.DOWN_RIGHT:Aspect.DOWN_LEFT);
      }
    } else if (link!=null && state.axes.get(link.junction).size()==2) {
      aspect=phase(tick,link.junction,axis(link.forward));
      var junction=net.junction(link.junction);
      if (state.streetBlocked.contains(link.junction)
          || aspect==Aspect.GREEN && junction!=null && blockedExit(state,junction.position(),link.forward,18))
        aspect=Aspect.RED;
    }
    next = next.setValue(SignalBlock.ASPECT, aspect);
    if (next != block) level.setBlock(pos, next, Block.UPDATE_CLIENTS);
  }

  static Aspect phase(long tick, UUID junction, Direction.Axis axis) {
    int time = Math.floorMod(tick + junction.hashCode(), INTERVAL * 2);
    if ((time < INTERVAL) != (axis == Direction.Axis.Z)) return Aspect.RED;
    int elapsed = time % INTERVAL;
    return elapsed < GREEN ? Aspect.GREEN : elapsed < GREEN + AMBER ? Aspect.AMBER : Aspect.RED;
  }

  public static Aspect movement(ServerLevel level, UUID junction, V3 incoming, V3 exit, V3 outgoing, double length) {
    var state = LEVELS.get(level);
    if (state == null) return Aspect.DARK;
    if (state.streetBlocked.contains(junction) || blockedExit(state, exit, outgoing, length + 4)) return Aspect.RED;
    var axes = state.axes.get(junction);
    if (axes == null || axes.size() < 2) return Aspect.DARK;
    var node = RoadNetwork.get(level).junction(junction);
    if (node != null && blockedExit(state, node.position(), incoming, 18)) return Aspect.RED;
    return phase(level.getGameTime(), junction, axis(incoming));
  }

  private static boolean blockedExit(State state, V3 point, V3 forward, double distance) {
    for (var marker : state.markers.keySet()) {
      var link = marker.link;
      if (link == null || !link.rail() || !closed(state, link) || forward.dot(link.forward) < .65) continue;
      var offset = link.center.sub(point);
      double along = offset.dot(link.forward);
      if (along > -.5 && along < distance && Math.abs(offset.y()) < 2
          && lateral(offset, link.forward) < link.width) return true;
    }
    return false;
  }

  public static double routeLimit(ServerLevel level, RoadVehicle car, List<V3> path,
      int sample, double progress, double[] arc) {
    var state = LEVELS.get(level);
    if (state == null || state.cycles.isEmpty()) return Double.POSITIVE_INFINITY;
    double limit = Double.POSITIVE_INFINITY;
    var position = new V3(car.getX(), car.getY(), car.getZ());
    for (var marker : state.markers.keySet()) {
      var link = marker.link;
      if (link == null || !link.rail() || link.center.sub(position).horizontal() > 34) continue;
      for (int i = sample; i + 1 < path.size() && arc[i] - progress < 28; i++) {
        var from = path.get(i);
        var to = path.get(i + 1);
        double a = from.sub(link.center).dot(link.forward), b = to.sub(link.center).dot(link.forward);
        if (a > 0 || b < 0 || b - a < .001) continue;
        double t = -a / (b - a);
        var offset = from.lerp(to, t).sub(link.center);
        if (offset.horizontal() > link.width || Math.abs(offset.y()) >= 1.65) continue;
        double gap = arc[i] + (arc[i + 1] - arc[i]) * t - progress - nose(car);
        if (gap >= -1 && (closed(state, link) || !receivingSpace(level, car, link)))
          limit = Math.min(limit, brakingSpeed(gap));
        break;
      }
    }
    return limit;
  }

  public static double assistedLimit(ServerLevel level, RoadVehicle car, UUID road, double station, int direction,
      double speed) {
    var state = LEVELS.get(level);
    if (state == null) return Double.POSITIVE_INFINITY;
    double limit = Double.POSITIVE_INFINITY;
    for (var marker : state.markers.keySet()) {
      var link = marker.link;
      if (link == null || link.sign != direction || !link.path.road.id().equals(road)) continue;
      double gap = (link.station - station) * direction - nose(car);
      if (gap < -1 || gap > Math.max(16, speed * 22)) continue;
      var aspect = marker.getBlockState().getValue(SignalBlock.ASPECT);
      boolean stop = link.rail() ? closed(state, link) || !receivingSpace(level, car, link)
          : aspect == Aspect.RED || aspect == Aspect.AMBER;
      if (stop) limit = Math.min(limit, brakingSpeed(gap));
    }
    return limit;
  }

  private static boolean receivingSpace(ServerLevel level, RoadVehicle car, Link link) {
    var path = link.path;
    var edge = path.at(link.sign > 0 ? link.zone.end() : link.zone.start());
    var position = new V3(car.getX(), car.getY(), car.getZ());
    double across = position.sub(link.center).dot(path.at(link.station).right());
    var exit = edge.position().add(edge.right().mul(across));
    var heading = forward(path, edge).mul(link.sign);
    double length = car.trafficLength() + 2;
    var box = new AABB(exit.x() - 1.8, exit.y() - 1, exit.z() - 1.8,
        exit.x() + 1.8, exit.y() + 3, exit.z() + 1.8).expandTowards(heading.x() * length, 0, heading.z() * length);
    for (var other : level.getEntitiesOfClass(RoadVehicle.class, box, v -> v != car)) {
      var delta = new V3(other.getX(), other.getY(), other.getZ()).sub(exit);
      double gap = delta.dot(heading);
      if (gap >= -.5 && gap < length + other.model().length * .5
          && lateral(delta, heading) < (car.model().width + other.model().width) * .45) return false;
    }
    return true;
  }

  private static boolean closed(State state, Link link) {
    var cycle = state.cycles.get(link.zone.key());
    return cycle != null && cycle.start >= 0;
  }

  private static double lateral(V3 a, V3 b) { return Math.abs(a.x() * b.z() - a.z() * b.x()); }
  private static double nose(RoadVehicle car) { return car.model().length * .5 + .25; }
  private static double brakingSpeed(double gap) { return Math.sqrt(Math.max(0, gap) * .052); }
  private static Direction.Axis axis(V3 vector) {
    return Math.abs(vector.x()) > Math.abs(vector.z()) ? Direction.Axis.X : Direction.Axis.Z;
  }
}
