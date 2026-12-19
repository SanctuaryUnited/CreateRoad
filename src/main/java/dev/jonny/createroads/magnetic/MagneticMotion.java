package dev.jonny.createroads.magnetic;

import com.google.common.collect.MapMaker;
import com.sanctuary.roads.vehicle.RoadVehicle;
import dev.jonny.createroads.math.MagneticSpline.Frame;
import dev.jonny.createroads.math.V3;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class MagneticMotion {
  private record Grip(MagneticTrack track, double distance, double lateral, int facing, MagneticTurnout turnout) {
    Grip(MagneticTrack track, double distance, double lateral, int facing) {
      this(track, distance, lateral, facing, null);
    }
    Frame at(double d) { return turnout == null ? track.at(d) : turnout.at(d); }
    Frame frame() { return at(distance); }
    double width() { return turnout == null ? track.widthAt(distance) : turnout.width(); }
    V3 forward() { return frame().forward().mul(facing); }
  }

  public record WalkView(V3 eye, V3 forward, V3 up, double yaw) {}

  // In an integrated game the two instances share an entity ID, but their grips
  // reference different level-local tracks.
  private static final Map<Entity, Grip> GRIPS = new MapMaker().weakKeys().makeMap();
  private static final Map<Entity, Long> RELEASED = new MapMaker().weakKeys().makeMap();
  private record Turn(int direction, int choice, long expires) {}
  private static final Map<RoadVehicle, Turn> TURNS = new WeakHashMap<>();
  private record Lane(MagneticTrack track, int facing, int target, int input) {}
  private static final Map<RoadVehicle, Lane> LANES = new WeakHashMap<>();
  private record Trail(V3 point,V3 forward,V3 up) {}
  private record SafeGrip(Grip grip,V3 position) {}
  private static final Map<RoadVehicle, Grip> LAST_DRIVE = new WeakHashMap<>();
  private static final Map<RoadVehicle,java.util.ArrayDeque<Trail>> TRAILS = new WeakHashMap<>();
  private static final Map<RoadVehicle,SafeGrip> SAFE = new WeakHashMap<>();
  private static final Map<Player, Grip> PREVIOUS = new MapMaker().weakKeys().makeMap();
  private static final Map<Player, Double> WALK_YAW = new MapMaker().weakKeys().makeMap();
  private static final Map<Player, Double> WALK_PACE = new MapMaker().weakKeys().makeMap();

  private MagneticMotion() {}

  static V3 vector(Vec3 v) { return new V3(v.x, v.y, v.z); }
  private static Vec3 vanilla(V3 v) { return new Vec3(v.x(), v.y(), v.z()); }

  private static void release(Entity entity) {
    if (GRIPS.remove(entity) != null) RELEASED.put(entity, entity.level().getGameTime() + 8);
    if (entity instanceof RoadVehicle car) {
      TURNS.remove(car);
      LANES.remove(car);
      LAST_DRIVE.remove(car);
      TRAILS.remove(car);
      SAFE.remove(car);
    }
    if (entity instanceof Player player) {
      WALK_YAW.remove(player);
      WALK_PACE.remove(player);
      PREVIOUS.remove(player);
    }
  }

  private static Grip current(Entity entity) {
    var grip = GRIPS.get(entity);
    if (grip == null) return null;
    double reach = entity instanceof RoadVehicle car ? car.model().length + 2 : 3;
    if (!MagneticNetwork.live(entity.level(), grip.track)
        || grip.turnout != null && !MagneticNetwork.live(entity.level(), grip.turnout.target())
        || grip.frame().point(grip.lateral, 0).distance(vector(entity.position())) > reach) {
      release(entity);
      return null;
    }
    return grip;
  }

  private static Grip acquire(Entity entity) {
    return acquire(entity,null);
  }

  private static Grip acquire(Entity entity,UUID preferred) {
    if (entity.level().getGameTime() < RELEASED.getOrDefault(entity,Long.MIN_VALUE)) return null;
    var position = entity.position();
    var point = vector(position);
    var look = vector(entity.getViewVector(1));
    Grip best = null;
    double error = .58;
    for (var track : MagneticNetwork.tracks(entity.level())) {
      if (preferred!=null&&!preferred.equals(track.id) || !track.bounds.contains(position)
          || (entity instanceof RoadVehicle car ? car.model().width : entity.getBbWidth()) > track.maxWidth())
        continue;
      var p = track.project(point);
      if (entity instanceof Player player) {
        var body = track.project(point.add(0, player.getBbHeight() * .5, 0));
        var candidate = new Grip(track, body.frame().distance(), body.lateral(), 1);
        double distance = playerOrigin(player, candidate).distance(point);
        if (distance < error && Math.abs(body.overhang()) <= .25
            && Math.abs(body.lateral()) <= candidate.width() * .5
            && player.getBbWidth() <= candidate.width()) {
          double facing = body.frame().forward().dot(look);
          error = distance;
          best = new Grip(track, candidate.distance, candidate.lateral,
              Math.abs(facing) < .05 ? (candidate.distance < track.length / 2 ? 1 : -1) : facing < 0 ? -1 : 1);
          continue;
        }
      }
      var frame = p.frame();
      if ((entity instanceof RoadVehicle car ? car.model().width : entity.getBbWidth()) > track.widthAt(frame.distance())
          || Math.abs(p.lateral()) > track.widthAt(frame.distance()) / 2 + .05 || p.height() < -.15
          || Math.abs(p.overhang()) > .25 || Math.abs(p.height()) >= error) continue;
      double facing = frame.forward().dot(look);
      error = Math.abs(p.height());
      best = new Grip(track, frame.distance(), p.lateral(),
          Math.abs(facing) < .05 ? (frame.distance() < track.length / 2 ? 1 : -1) : facing < 0 ? -1 : 1);
    }
    if (best == null) return null;
    GRIPS.put(entity, best);
    if (entity instanceof Player player) {
      double yaw = Math.toRadians(player.getYRot());
      double local = Math.atan2(-look.dot(best.frame().right()) * best.facing, look.dot(best.forward()));
      WALK_YAW.put(player, yaw - local);
    }
    return best;
  }

  public static void requestTurn(RoadVehicle car, int direction) {
    int side = Integer.signum(direction);
    long now = car.level().getGameTime();
    var previous = TURNS.get(car);
    int choice = previous != null && previous.direction == side && previous.expires >= now ? previous.choice + 1 : 0;
    TURNS.put(car, new Turn(side, choice, now + 45));
  }

  private static Grip advance(Entity entity, Grip from, double distance, double lateral, int requested, int choice) {
    return advance(entity,from,distance,lateral,requested,choice,false,null);
  }

  private static Grip advance(Entity entity, Grip from, double distance, double lateral, int requested,int choice,
      boolean routing,UUID preferred) {
    if (from.turnout != null) return alongTurnout(from, distance, lateral);
    var track = from.track;
    double move = distance - from.distance;
    if (Math.abs(move) < 1e-8) return new Grip(track, from.distance, lateral, from.facing);
    int direction = move > 0 ? 1 : -1;
    double edge = direction > 0 ? track.length : 0;
    boolean ended = (distance - edge) * direction > 0;
    record Route(MagneticJunctions.Exit exit, double ahead, double score, MagneticTurnout path) {}
    var routes = new java.util.ArrayList<Route>();
    var exits = MagneticNetwork.exits(entity.level(), track);
    for (var exit : exits) {
      double ahead = (exit.station() - from.distance) * direction;
      if (ahead < -.02 || ahead > Math.abs(move) + 5.6) continue;
      boolean endpoint = Math.abs(exit.station() - edge) < .05;
      if (routing ? !exit.track().id.equals(preferred) : !endpoint && requested == 0) continue;
      if (entity instanceof RoadVehicle car && car.model().width > exit.track().widthAt(exit.entry())) continue;
      var here = track.at(exit.station());
      var away = exit.track().at(exit.entry());
      var out = MagneticJunctions.outward(exit.track(), exit.entry(), exit.direction());
      var incoming = MagneticJunctions.outward(track, exit.station(), -direction).mul(-1);
      double alignment = incoming.dot(out);
      var right = MagneticTrack.cross(here.up(), incoming).normalized();
      double side = right.dot(out);
      double handoff = here.forward().dot(away.forward()) * direction * exit.direction();
      // Magnetic track right points toward the driver's left; surface up handles vertical forks.
      double preference = requested * (Math.abs(side) > .12 ? -side : here.up().dot(out) * .5);
      var turn = entity instanceof Player && MagneticJunctions.directContinuation(track, exit, exits)
          ? null : MagneticNetwork.turnout(entity.level(), track, direction, exit);
      if (turn == null && (handoff < .75 || here.up().dot(away.up()) < .75 || !endpoint && alignment > .98)) continue;
      double score = requested == 0 ? alignment : preference * 4 - alignment * .25;
      routes.add(new Route(exit, ahead, score, turn));
    }
    if (routes.isEmpty()) return ended ? null : new Grip(track, distance, lateral, from.facing);
    double nearest = routes.stream().mapToDouble(Route::ahead).min().orElseThrow();
    routes.removeIf(route -> route.ahead > nearest + .05);
    routes.sort(java.util.Comparator.comparingDouble(Route::score).reversed()
        .thenComparing(route -> route.exit.track().id).thenComparingInt(route -> route.exit.direction()));
    var selected = routes.get(Math.floorMod(choice, routes.size()));
    var chosen = selected.exit;
    var path = selected.path;
    double start = path == null ? chosen.station() : path.approach();
    if ((start - from.distance) * direction > Math.abs(move) || path == null && !ended)
      return ended ? null : new Grip(track, distance, lateral, from.facing);
    double remaining = Math.max(0, Math.abs(move)
        - Math.max(0, ((path == null ? chosen.station() : path.approach()) - from.distance) * direction));
    if (path != null) {
      var curve = new Grip(track, 0, lateral * direction, from.facing * direction, path);
      // A late turn request can arrive after the beginning of the curve. Enter at the near sample.
      if ((from.distance - path.approach()) * direction > .05)
        remaining += Math.min(path.length(), (from.distance - path.approach()) * direction);
      return alongTurnout(curve, remaining, curve.lateral);
    }
    var sourceFrame = track.at(chosen.station());
    var entry = chosen.track().at(chosen.entry());
    double across = sourceFrame.point(lateral, 0).sub(entry.position()).dot(entry.right());
    return new Grip(chosen.track(), Math.clamp(chosen.entry() + chosen.direction() * remaining, 0, chosen.track().length),
        across, from.facing * direction * chosen.direction());
  }

  private static Grip alongTurnout(Grip grip, double distance, double lateral) {
    var path = grip.turnout;
    if (distance < 0)
      return new Grip(path.source(), Math.clamp(path.approach() + distance * path.incoming(), 0, path.source().length),
          lateral * path.incoming(), grip.facing * path.incoming());
    if (distance > path.length())
      return new Grip(path.target(), Math.clamp(path.departure() + (distance - path.length()) * path.outgoing(),
          0, path.target().length), lateral * path.outgoing(), grip.facing * path.outgoing());
    return new Grip(grip.track, distance, lateral, grip.facing, path);
  }

  public static UUID trackId(RoadVehicle car) {
    var grip=current(car);
    return grip==null?null:grip.track.id;
  }

  public static V3 travelHeading(RoadVehicle car) {
    var grip=current(car);
    return grip==null?null:grip.forward();
  }

  public static boolean engage(RoadVehicle car,UUID planned) {
    if (car.isInWater()) {
      release(car);
      return false;
    }
    return current(car)!=null||(planned!=null&&acquire(car,planned)!=null);
  }

  public static boolean engage(RoadVehicle car) {
    if (car.isInWater()) {
      release(car);
      return false;
    }
    return current(car) != null || acquire(car) != null;
  }

  public static double speed(RoadVehicle car) {
    var grip = GRIPS.get(car);
    return grip == null ? 0 : vector(car.getDeltaMovement()).dot(grip.forward());
  }

  public static boolean boost(RoadVehicle car) {
    var grip = GRIPS.get(car);
    if (grip == null || grip.turnout != null) return false;
    var track = grip.track;
    if (track.boost(grip.distance, grip.lateral)) return true;
    var before = LAST_DRIVE.get(car);
    return before != null && before.turnout == null && before.track == track
        && track.crossesBoost(before.distance, before.lateral, grip.distance, grip.lateral);
  }

  public static boolean drive(RoadVehicle car, double speed, float steering) {
    return drive(car,speed,steering,false,null,-1,false);
  }

  public static boolean drive(RoadVehicle car,double speed,float steering,boolean routing,UUID preferred,
      int lane,boolean assisted) {
    var grip = current(car);
    if (grip == null) return false;
    var model=car.model();
    if (!assisted && SAFE.containsKey(car)) {
      var safe=SAFE.remove(car);
      var position=vector(car.position());
      if (!hullClear(car,grip,position,position,false) && MagneticNetwork.live(car.level(),safe.grip.track)
          && hullClear(car,safe.grip,safe.position,safe.position,false)
          && poseRig(car,safe.grip,safe.position,0,false)) {
        GRIPS.put(car,safe.grip);
        place(car,safe.grip,safe.position,0);
        return true;
      }
    }
    double lateral = steer(car, grip, speed, steering, lane);
    if (grip.turnout != null && speed != 0) {
      var path = grip.turnout;
      boolean exiting = speed * grip.facing > 0;
      var road = exiting ? path.target() : path.source();
      int sign = exiting ? path.outgoing() : path.incoming();
      double station = exiting ? path.departure() : path.approach();
      double target = road.trafficLateral(lateral*sign,grip.facing*sign,station,car.model().width)*sign;
      double remaining = exiting ? path.length()-grip.distance : grip.distance;
      double blend = Math.clamp(Math.abs(speed)/Math.max(Math.abs(speed),remaining),0,1);
      lateral += (target-lateral)*blend;
    }
    var turn = TURNS.get(car);
    int requested = turn != null && turn.expires >= car.level().getGameTime() ? turn.direction : 0;
    var next = advance(car, grip, grip.distance + speed * grip.facing,
        lateral, requested, requested == 0 ? 0 : turn.choice,routing,preferred);
    if (next == null) {
      car.setDeltaMovement(vanilla(grip.forward().mul(speed)));
      release(car);
      return false;
    }
    var frame = next.frame();
    if (car.trafficWidth() > next.width()) {
      car.setDeltaMovement(Vec3.ZERO);
      return true;
    }
    next = clamp(next, car.trafficWidth());
    if (next.turnout == null) {
      double aligned = next.track.trafficLateral(next.lateral,next.facing,next.distance,model.width);
      next = new Grip(next.track,next.distance,aligned,next.facing);
    }
    double clearance = 0;
    V3 contact = frame.point(next.lateral, 0);
    for (double axle : new double[] {model.frontAxle(), model.rearAxle()}) {
      var wheel = next.at(next.distance + axle * next.facing);
      clearance = Math.max(clearance, wheel.point(next.lateral, 0).sub(contact).dot(frame.up()));
    }
    V3 dest = frame.point(next.lateral, .078 + clearance);
    var origin=vector(car.position());
    if (assisted && hullClear(car,grip,origin,origin,false)) SAFE.put(car,new SafeGrip(grip,origin));
    if (!hullClear(car,next,origin,dest,assisted) || !poseRig(car,next,dest,speed,assisted)) {
      car.setDeltaMovement(Vec3.ZERO);
      return true;
    }
    if (assisted && hullClear(car,next,dest,dest,false)) SAFE.put(car,new SafeGrip(next,dest));
    if (next.track != grip.track || grip.turnout == null && next.turnout != null) TURNS.remove(car);
    LAST_DRIVE.put(car, grip);
    GRIPS.put(car, next);
    place(car,next,dest,speed);
    return true;
  }

  private static boolean hullClear(RoadVehicle car,Grip grip,V3 from,V3 to,boolean assisted) {
    var frame=grip.frame();
    var model=car.model();
    var offset=frame.up().mul(model.height*.5);
    return MagneticVehicleCollision.clear(car,frame,from.add(offset),to.add(offset),
        model.length*.5-.025,model.width*.5-.025,model.height*.5-.025,assisted);
  }

  private static boolean poseRig(RoadVehicle car,Grip grip,V3 dest,double speed,boolean assisted) {
    var trailer=car.freightTrailer();
    if (trailer==null&&!car.model().articulated()) return !car.linkedTow();
    var frame=grip.frame();
    var head=new Trail(dest,grip.forward(),frame.up());
    var trail=TRAILS.computeIfAbsent(car,key->new java.util.ArrayDeque<>());
    double span=trailer==null?6.6:trailer.model().hitchOffset()-trailer.model().rearAxle()-car.model().hitchOffset();
    var behind=behind(head,trail,grip,span);
    if (trailer!=null) {
      var pin=dest.add(head.forward.mul(car.model().hitchOffset())).add(head.up.mul(1.10));
      var axis=pin.sub(behind.point.add(behind.up.mul(1.10))).normalized();
      if (axis.length()<.9||axis.dot(head.forward)<.38) return false;
      var right=MagneticTrack.cross(behind.up,axis).normalized();
      var up=MagneticTrack.cross(axis,right).normalized();
      var at=pin.sub(axis.mul(trailer.model().hitchOffset())).sub(up.mul(1.10));
      var trailing=new Frame(at,axis,right,up,0);
      var size=trailer.model();
      var offset=up.mul(size.height*.5);
      if (!MagneticVehicleCollision.clear(trailer,trailing,vector(trailer.position()).add(offset),at.add(offset),
          size.length*.5-.025,size.width*.5-.025,size.height*.5-.025,assisted)) return false;
      trailer.followMagneticTruck(car,vanilla(at),axis,up,(float)speed);
    } else {
      car.followMagneticArticulation(behind.forward,behind.up,head.forward,head.up);
    }
    if (trail.isEmpty()||trail.getFirst().point.distance(dest)>.08) trail.addFirst(head);
    while (trail.size()>384) trail.removeLast();
    return true;
  }

  private static Trail behind(Trail head,java.util.ArrayDeque<Trail> trail,Grip grip,double distance) {
    var previous=head;
    for (var sample:trail){
      double length=previous.point.distance(sample.point);
      if (length>=distance&&length>1e-7){
        double t=distance/length;
        return new Trail(previous.point.lerp(sample.point,t),previous.forward.lerp(sample.forward,t).normalized(),
            previous.up.lerp(sample.up,t).normalized());
      }
      distance-=length;
      previous=sample;
    }
    if (previous!=head) return new Trail(previous.point.sub(previous.forward.mul(distance)),previous.forward,previous.up);
    double station=grip.distance-distance*grip.facing;
    var end=grip.at(station);
    double extra=grip.turnout==null?station-Math.clamp(station,0,grip.track.length):
        station-Math.clamp(station,0,grip.turnout.length());
    return new Trail(end.point(grip.lateral,.078).add(end.forward().mul(extra)),end.forward().mul(grip.facing),end.up());
  }

  private static void place(RoadVehicle car,Grip next,V3 dest,double speed) {
    car.setPos(dest.x(), dest.y(), dest.z());
    var forward = next.forward();
    double horizontal = forward.horizontal();
    float yaw = horizontal < 1e-6 ? car.getYRot() : (float) Math.toDegrees(Math.atan2(-forward.x(), forward.z()));
    float pitch = (float) -Math.toDegrees(Math.atan2(forward.y(), horizontal));
    if (Math.abs(Mth.wrapDegrees(yaw - car.getYRot())) > 90) {
      yaw += 180;
      pitch = 180 - pitch;
    }
    car.setYRot(car.getYRot() + Mth.wrapDegrees(yaw - car.getYRot()));
    car.setXRot(car.getXRot() + Mth.wrapDegrees(pitch - car.getXRot()));
    car.setOnGround(true);
    car.fallDistance = 0;
    car.setDeltaMovement(vanilla(forward.mul(speed)));
  }

  private static double steer(RoadVehicle car, Grip grip, double speed, float steering,int lane) {
    var track = grip.track;
    if (grip.turnout != null) {
      LANES.remove(car);
      return grip.lateral;
    }
    if (lane<0&&(!car.assist() || track.style.maxLanes() == 1) || speed <= 0) {
      LANES.remove(car);
      return grip.lateral - steering * speed * grip.facing * .68 / (1 + Math.abs(speed) * .55);
    }
    var held = LANES.get(car);
    int input = Math.abs(steering) < .2 ? 0 : (int) Math.signum(steering);
    boolean same = held != null && held.track == track && held.facing == grip.facing;
    int target = lane>=0?lane:same ? held.target : track.laneAt(grip.lateral, grip.distance);
    target = track.directionalLane(target,grip.facing,grip.distance);
    if (input != 0 && (!same || input != held.input))
      target = track.directionalLane(target - input * grip.facing,grip.facing,grip.distance);
    LANES.put(car, new Lane(track, grip.facing, target, input));
    double center = (track.laneEdge(target,grip.distance) + track.laneEdge(target+1,grip.distance)) * .5;
    center = track.trafficLateral(center,grip.facing,grip.distance,car.model().width);
    double step = Math.min(.60, .10 + speed * .62);
    return grip.lateral + Math.clamp((center - grip.lateral) * .72, -step, step);
  }

  public static float roll(RoadVehicle car) {
    var grip = GRIPS.get(car);
    if (grip == null) return 0;
    double yaw = Math.toRadians(car.getYRot()), pitch = Math.toRadians(car.getXRot());
    V3 right = new V3(Math.cos(yaw), 0, Math.sin(yaw));
    V3 up = new V3(-Math.sin(yaw) * Math.sin(pitch), Math.cos(pitch), Math.cos(yaw) * Math.sin(pitch));
    return (float) Math.toDegrees(Math.atan2(-grip.frame().up().dot(right), grip.frame().up().dot(up)));
  }

  private static Grip clamp(Grip grip, double width) {
    double edge = Math.max(0, (grip.width() - width) / 2);
    return new Grip(grip.track, grip.distance, Math.clamp(grip.lateral, -edge, edge), grip.facing, grip.turnout);
  }

  private static double yaw(Player player, float partial) {
    return Math.toRadians(Mth.rotLerp(partial, player.yRotO, player.getYRot())) - WALK_YAW.getOrDefault(player, 0.0);
  }

  private static V3 playerOrigin(Player player, Grip grip) {
    double half = player.getBbHeight() * .5;
    return grip.frame().point(grip.lateral, .055 + half).add(0, -half, 0);
  }

  private static boolean canWalk(Player player) {
    return player.isAlive() && !player.isPassenger() && !player.isSpectator()
        && !player.getAbilities().flying && !player.isInWater() && !player.isFallFlying();
  }

  public static synchronized boolean walk(Player player, Vec3 input, boolean jumping) {
    if (!canWalk(player)) {
      release(player);
      return false;
    }
    var grip = current(player);
    if (grip == null) grip = acquire(player);
    if (grip == null) return false;
    PREVIOUS.put(player, grip);
    if (jumping) {
      release(player);
      player.setOnGround(false);
      player.setDeltaMovement(vanilla(grip.frame().up().mul(.32).add(grip.forward().mul(input.z * .13))));
      return true;
    }
    double angle = yaw(player, 1);
    double cosine = Math.cos(angle), sine = Math.sin(angle);
    double inputSize = input.horizontalDistance();
    double target = player.isShiftKeyDown() ? .09 : player.isSprinting() ? .28 : .215;
    double prior = WALK_PACE.getOrDefault(player, 0.0);
    double pace = inputSize < 1e-6 ? 0 : prior + Math.clamp(target - prior, -.07, .10);
    double factor = pace * grip.facing / Math.max(1, inputSize);
    double forward = input.z * cosine + input.x * sine;
    double across = input.x * cosine - input.z * sine;
    int turn = forward > .15 && Math.abs(across) > .35 ? -(int) Math.signum(across) : 0;
    var next = advance(player, grip, grip.distance + forward * factor,
        grip.lateral + across * factor, turn, 0);
    if (next == null) {
      release(player);
      return false;
    }
    next = clamp(next, player.getBbWidth());
    var dest = playerOrigin(player, next);
    double half = player.getBbHeight() * .5;
    if (!MagneticVehicleCollision.clear(player, next.frame(),
        vector(player.position()).add(0, half, 0), dest.add(0, half, 0),
        player.getBbWidth() * .5, player.getBbWidth() * .5, half - .025)) {
      WALK_PACE.remove(player);
      player.setDeltaMovement(Vec3.ZERO);
      return true;
    }
    player.setPos(dest.x(), dest.y(), dest.z());
    GRIPS.put(player, next);
    WALK_PACE.put(player, pace);
    player.horizontalCollision = false;
    player.setDeltaMovement(Vec3.ZERO);
    player.setOnGround(true);
    player.fallDistance = 0;
    player.calculateEntityAnimation(true);
    return true;
  }

  public static synchronized WalkView walkView(Player player, float partial) {
    var grip = current(player);
    if (grip == null || !canWalk(player)) return null;
    var previous = PREVIOUS.get(player);
    var forward = grip.forward();
    var up = grip.frame().up();
    if (previous != null) {
      forward = previous.forward().lerp(forward, partial).normalized();
      up = previous.frame().up().lerp(up, partial);
      up = up.sub(forward.mul(up.dot(forward))).normalized();
    }
    var center = vector(player.getPosition(partial)).add(0, player.getBbHeight() * .5, 0);
    return new WalkView(center.add(up.mul(player.getEyeHeight() - player.getBbHeight() * .5)),
        forward, up, yaw(player, partial));
  }

  /** Only recognized contact within the accepted movement envelope counts as support. */
  public static synchronized boolean supports(Player player) {
    if (!canWalk(player)) return false;
    var grip = current(player);
    if (grip == null) return false;
    return playerOrigin(player, grip).distance(vector(player.position())) < .35;
  }

  public static synchronized void syncAccepted(Player player) {
    if (!canWalk(player)) return;
    var grip = current(player);
    if (grip == null) grip = acquire(player);
    if (grip == null) return;
    if (grip.turnout != null) return;
    V3 target = vector(player.position()).add(0, player.getBbHeight() * .5, 0);
    Grip best = null;
    double error = .24;
    var candidates = new java.util.LinkedHashSet<MagneticTrack>();
    candidates.add(grip.track);
    for (var exit : MagneticNetwork.exits(player.level(), grip.track)) candidates.add(exit.track());
    for (var track : candidates) {
      if (!track.bounds.contains(player.position())
          || !MagneticNetwork.live(player.level(), track)) continue;
      var projection = track.project(target);
      int facing = track == grip.track ? grip.facing
          : grip.forward().dot(projection.frame().forward()) < 0 ? -1 : 1;
      var candidate = clamp(new Grip(track, projection.frame().distance(), projection.lateral(), facing),
          player.getBbWidth());
      double distance = playerOrigin(player, candidate).distance(vector(player.position()));
      if (distance < error) {
        best = candidate;
        error = distance;
      }
    }
    if (best != null) GRIPS.put(player, best);
  }
}
