package dev.jonny.createroads.race;

import com.sanctuary.roads.vehicle.RoadVehicle;
import com.sanctuary.roads.vehicle.VehicleModel;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.RoadAnchorBlockEntity;
import dev.jonny.createroads.math.V3;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = CreateRoads.MOD_ID)
public final class Races {
  enum Phase { LOBBY, COUNTDOWN, RUNNING, INTERMISSION, FINISHED }
  record Draft(String name, List<RaceCourse.Anchor> anchors, CompoundTag options) {}
  private static final class Driver {
    UUID car;
    int next = 1, lap = 1, score, wins, seconds;
    int slot;
    long time;
    boolean dnf;
    V3 previous;
  }
  private static final class Lobby {
    final String name;
    UUID host;
    final List<RaceCourse> rounds;
    final RaceData.Series series;
    final Map<UUID, Driver> drivers = new LinkedHashMap<>();
    final List<UUID> finished = new ArrayList<>();
    int round;
    Phase phase = Phase.LOBBY;
    RaceRoute route;
    long start, firstFinish, roadRevision, magneticRevision;
    Lobby(String name, UUID host, List<RaceCourse> rounds, RaceData.Series series) {
      this.name = name; this.host = host; this.rounds = rounds; this.series = series;
    }
    RaceCourse course() { return rounds.get(round); }
    int capacity() { return rounds.stream().mapToInt(RaceCourse::capacity).min().orElse(1); }
  }
  private static final class State {
    final Map<UUID,Draft> drafts = new HashMap<>();
    final Map<String,Lobby> lobbies = new LinkedHashMap<>();
    final Map<UUID,Lobby> members = new HashMap<>();
  }
  private static final Map<ServerLevel, State> WORLDS = new WeakHashMap<>();

  private Races() {}
  private static State state(ServerLevel level) { return WORLDS.computeIfAbsent(level, ignored -> new State()); }

  static void say(ServerPlayer player, String value) {
    player.sendSystemMessage(Component.literal(value));
  }

  static void edit(ServerPlayer player, String name) {
    var level = player.serverLevel();
    var key = RaceCourse.key(name);
    var saved = RaceData.get(level).courses.get(key);
    if (saved != null) own(player, saved.owner());
    state(level).drafts.put(player.getUUID(), new Draft(name,
        new ArrayList<>(saved == null ? List.of() : saved.anchors()),
        saved == null ? new CompoundTag() : saved.options().copy()));
    say(player, "Race editor: hold a Road Hammer and right-click each anchor in order.");
    showDraft(player);
  }

  static Draft draft(ServerPlayer player) {
    var value = state(player.serverLevel()).drafts.get(player.getUUID());
    if (value == null) throw new IllegalArgumentException("Open a draft with /race edit first.");
    return value;
  }

  static void own(ServerPlayer player, UUID owner) {
    if (!player.getUUID().equals(owner) && !player.hasPermissions(2))
      throw new IllegalArgumentException("You do not own this layout.");
  }

  static void selectAnchor(ServerPlayer player, net.minecraft.core.BlockPos pos) {
    var level=player.serverLevel();
    var draft=state(level).drafts.get(player.getUUID());
    if (draft==null || !player.getMainHandItem().is(CreateRoads.TOOL.get())
        || !level.hasChunkAt(pos) || !player.canInteractWithBlock(pos,0)
        || !(level.getBlockEntity(pos) instanceof RoadAnchorBlockEntity anchor)) return;
    try {
      if (!player.mayInteract(level,pos))
        throw new IllegalArgumentException("You cannot use this anchor.");
      var list = draft.anchors();
      if (player.isShiftKeyDown()) {
        if (!list.isEmpty()) list.removeLast();
      } else {
        var next = new RaceCourse.Anchor(anchor.id(), anchor.getBlockPos());
        if (list.size()>=3 && next.equals(list.getFirst())) {
          save(player,true);
          return;
        }
        if (list.size() >= RaceCourse.MAX_ANCHORS || list.contains(next))
          throw new IllegalArgumentException("Anchor already selected or layout is full. Use /race save circuit to close a loop.");
        if (!list.isEmpty()) {
          RaceRoute.resolve(player.serverLevel(), new RaceCourse(draft.name(),player.getUUID(),
              List.of(list.getLast(),next),false,draft.options()));
        }
        list.add(next);
      }
      showDraft(player);
      player.displayClientMessage(Component.literal("Race route · " + list.size() + " anchors"),true);
    } catch (IllegalArgumentException e) { say(player,e.getMessage()); }
  }

  static void showDraft(ServerPlayer player) {
    var d = draft(player);
    var packet = new CompoundTag();
    if (d.anchors().size() >= 2) {
      var course = new RaceCourse(d.name(), player.getUUID(), d.anchors(), false, d.options());
      var route = RaceRoute.resolve(player.serverLevel(),course);
      packet.put("route", frames(route.samples(),false));
      packet.put("grid", grid(course, route, course.capacity()));
      packet.put("start", RaceCourse.sampleTag(route.gates().getFirst()));
    }
    packet.putBoolean("editing",true);
    RacePackets.send(player,"draft",packet);
  }

  static void save(ServerPlayer player, boolean circuit) {
    var draft = draft(player);
    var level = player.serverLevel();
    var data = RaceData.get(level);
    String key = RaceCourse.key(draft.name());
    var previous = data.courses.get(key);
    if (previous != null) own(player,previous.owner());
    if (previous == null && data.courses.size() >= 48) throw new IllegalArgumentException("The dimension has 48 saved races.");
    if (draft.options().getBoolean("closed") && !player.hasPermissions(2))
      throw new IllegalArgumentException("Only an operator can publish a closed course.");
    var course = new RaceCourse(draft.name(),previous == null ? player.getUUID() : previous.owner(),
        draft.anchors(), circuit, draft.options());
    RaceRoute.resolve(level, course);
    data.courses.put(key, course);
    if (previous != null && (!previous.anchors().equals(course.anchors()) || previous.circuit()!=circuit
        || previous.laps()!=course.laps())) data.records.remove(key);
    data.setDirty();
    cancelDraft(player);
    say(player,"Saved " + course.name());
  }

  static void cancelDraft(ServerPlayer player) {
    state(player.serverLevel()).drafts.remove(player.getUUID());
    RacePackets.send(player,"draft",new CompoundTag());
  }

  static void browse(ServerPlayer player) {
    var level = player.serverLevel();
    var data = RaceData.get(level);
    var result = new CompoundTag();
    var cards = new ListTag();
    for (var entry : data.courses.entrySet()) {
      try {
        var course = entry.getValue();
        var route = RaceRoute.resolve(level,course);
        var card = card(entry.getKey(),course,route);
        var l = state(level).lobbies.get(entry.getKey());
        card.putInt("joined", l == null ? 0 : l.drivers.size());
        card.putString("status", l == null ? "Open to host" : l.phase.name().toLowerCase(Locale.ROOT));
        var board = data.records.getOrDefault(entry.getKey(),List.of());
        if (!board.isEmpty()) {
          var best = board.getFirst();
          card.putString("best",best.driver() + " · " + time(best.ticks()));
        }
        cards.add(card);
      } catch (IllegalArgumentException ignored) {
        // A changed road graph can temporarily make an old layout unavailable.
      }
    }
    for (var s : data.series.values()) {
      if (s.rounds().stream().anyMatch(key -> !data.courses.containsKey(key))) continue;
      var roundCards = new ListTag();
      try {
        for (var key : s.rounds()) {
          var round = data.courses.get(key);
          roundCards.add(card(key,round,RaceRoute.resolve(level,round)));
        }
      } catch (IllegalArgumentException e) { continue; }
      var card = new CompoundTag();
      var first = (CompoundTag)roundCards.getFirst();
      card.put("route",first.get("route").copy());
      card.put("rounds",roundCards);
      var l = state(level).lobbies.get("series:" + RaceCourse.key(s.name()));
      card.putString("key","series:" + RaceCourse.key(s.name()));
      card.putString("name",s.name());
      card.putString("status",l == null ? "Open to host" : l.phase.name().toLowerCase(Locale.ROOT));
      card.putInt("joined", l == null ? 0 : l.drivers.size());
      card.putInt("capacity",s.rounds().stream().map(data.courses::get).mapToInt(RaceCourse::capacity).min().orElse(1));
      cards.add(card);
    }
    result.put("cards",cards);
    RacePackets.send(player,"browse",result);
  }

  private static CompoundTag card(String key, RaceCourse course, RaceRoute route) {
    var tag = new CompoundTag();
    tag.putString("key",key);
    tag.putString("name",course.name());
    tag.putString("classes",course.classes());
    tag.putString("vehicles",course.vehicles());
    tag.putInt("laps",course.laps());
    tag.putInt("capacity",course.capacity());
    tag.putBoolean("circuit",course.circuit());
    tag.put("route",frames(route.samples(),true));
    return tag;
  }

  private static ListTag frames(List<RaceCourse.Frame> frames, boolean preview) {
    var result = new ListTag();
    int step = preview ? Math.max(1,(int)Math.ceil(frames.size()/60.0)) : 1;
    for (int i=0;i<frames.size();i+=step) {
      var frame = frames.get(i);
      if (!preview) result.add(RaceCourse.sampleTag(frame));
      else {
        var tag = new CompoundTag();
        tag.putDouble("x",frame.pos().x()); tag.putDouble("y",frame.pos().y());
        tag.putDouble("z",frame.pos().z()); tag.putInt("s",frame.surface());
        result.add(tag);
      }
    }
    if (preview && (frames.size()-1)%step != 0) {
      var frame=frames.getLast();
      var tag=new CompoundTag();
      tag.putDouble("x",frame.pos().x()); tag.putDouble("y",frame.pos().y());
      tag.putDouble("z",frame.pos().z()); tag.putInt("s",frame.surface());
      result.add(tag);
    }
    return result;
  }

  static void join(ServerPlayer player, String selection) {
    var level = player.serverLevel();
    var state = state(level);
    if (state.members.containsKey(player.getUUID())) throw new IllegalArgumentException("Leave your current lobby first.");
    var data = RaceData.get(level);
    String key = selection.startsWith("series:") ? "series:" + RaceCourse.key(selection.substring(7)) : RaceCourse.key(selection);
    var series = key.startsWith("series:") ? data.series.get(key.substring(7)) : null;
    var course = data.courses.get(key);
    if (series == null && course == null) throw new IllegalArgumentException("Race not found.");
    var lobby = state.lobbies.get(key);
    if (lobby == null) {
      var rounds = series == null ? List.of(course) : series.rounds().stream().map(data.courses::get).toList();
      if (rounds.stream().anyMatch(Objects::isNull) || rounds.isEmpty()) throw new IllegalArgumentException("A series round is missing.");
      for (var round : rounds) {
        RaceRoute.resolve(level,round);
        if (round.closed()) own(player,round.owner());
      }
      lobby = new Lobby(series == null ? course.name() : series.name(),player.getUUID(),rounds,series);
      lobby.route = RaceRoute.resolve(level,lobby.course());
    }
    if (lobby.phase != Phase.LOBBY || lobby.drivers.size() >= lobby.capacity())
      throw new IllegalArgumentException("That lobby is full or has started.");
    if (mounted(player) != null) eligible(lobby,mounted(player));
    var driver = new Driver();
    driver.slot = lobby.drivers.values().stream().mapToInt(d -> d.slot).max().orElse(-1)+1;
    if (driver.slot >= lobby.capacity()) {
      for (int slot=0;slot<lobby.capacity();slot++) {
        final int candidate=slot;
        if (lobby.drivers.values().stream().noneMatch(d->d.slot==candidate)) {driver.slot=slot;break;}
      }
    }
    lobby.drivers.put(player.getUUID(),driver);
    state.lobbies.putIfAbsent(key,lobby);
    state.members.put(player.getUUID(),lobby);
    var ready=new CompoundTag();
    ready.putString("name",lobby.name);
    RacePackets.send(player,"joined",ready);
    say(player,"Joined " + lobby.name + ". Drive to the marked grid. Host uses /race start.");
    sendRoute(player,lobby);
  }

  private static void eligible(Lobby lobby, RoadVehicle vehicle) {
    var rounds = lobby.series != null && !lobby.series.swaps() ? lobby.rounds : List.of(lobby.course());
    for (var course : rounds) {
      String category = category(vehicle.drivingClass());
      if (category.isBlank()) throw new IllegalArgumentException("Use a racing vehicle.");
      if ((!course.classes().isBlank() && !Arrays.asList(course.classes().split(",")).contains(category))
          || (!course.vehicles().isBlank() && !Arrays.asList(course.vehicles().split(",")).contains(vehicle.model().id)))
        throw new IllegalArgumentException("That vehicle is ineligible for " + course.name());
    }
  }

  private static String category(VehicleModel.Kind kind) {
    return switch(kind) {
      case STREET -> "street";
      case RALLY -> "rally";
      case MOTOCROSS -> "motogp";
      case TRACK -> "racing";
      default -> "";
    };
  }

  private static RoadVehicle mounted(ServerPlayer player) {
    return player.getVehicle() instanceof RoadVehicle car && car.driver() == player && !car.isRemoved() ? car : null;
  }

  private static Lobby lobby(ServerPlayer player) {
    var value=state(player.serverLevel()).members.get(player.getUUID());
    if (value == null) throw new IllegalArgumentException("Join a race using /race.");
    return value;
  }

  static void assign(ServerPlayer host, ServerPlayer racer, int slot) {
    var l=lobby(host);
    own(host,l.host);
    if (l.phase!=Phase.LOBBY && l.phase!=Phase.INTERMISSION) throw new IllegalArgumentException("Grid is locked.");
    var driver=l.drivers.get(racer.getUUID());
    if (driver==null || slot>l.capacity()) throw new IllegalArgumentException("Invalid driver or grid slot.");
    for (var other:l.drivers.values()) if (other.slot==slot-1) other.slot=driver.slot;
    driver.slot=slot-1;
    for (var p:host.serverLevel().players()) if (l.drivers.containsKey(p.getUUID())) sendRoute(p,l);
  }

  static void start(ServerPlayer host) {
    var level = host.serverLevel();
    var lobby = lobby(host);
    own(host,lobby.host);
    if (lobby.phase != Phase.LOBBY && lobby.phase != Phase.INTERMISSION)
      throw new IllegalArgumentException("The round is already running.");
    lobby.route = RaceRoute.resolve(level,lobby.course());
    // Players stage themselves. Never teleport a vehicle onto an occupied or unloaded starting grid.
    validateGrid(lobby,level);
    lobby.finished.clear();
    lobby.firstFinish = 0;
    lobby.start = level.getGameTime() + 70;
    lobby.roadRevision=dev.jonny.createroads.road.RoadNetwork.get(level).epoch();
    lobby.magneticRevision=dev.jonny.createroads.magnetic.MagneticNetwork.routingRevision(level);
    lobby.phase = Phase.COUNTDOWN;
    for (var p : level.players()) {
      var driver = lobby.drivers.get(p.getUUID());
      if (driver == null) continue;
      var vehicle = Objects.requireNonNull(mounted(p));
      driver.car = vehicle.getUUID();
      driver.next=1; driver.lap=1; driver.time=0; driver.dnf=false;
      driver.previous = at(vehicle);
      boolean hasRoundSky=lobby.course().options().contains("sky");
      int time=!hasRoundSky && lobby.series!=null?lobby.series.sky():lobby.course().sky();
      if (time >= 0) {
        var sky = new CompoundTag();
        sky.putInt("day",time);
        sky.putDouble("speed",!hasRoundSky && lobby.series!=null?lobby.series.skySpeed():lobby.course().skySpeed());
        RacePackets.send(p,"sky",sky);
      }
      sendRoute(p,lobby);
    }
  }

  private static void validateGrid(Lobby lobby, ServerLevel level) {
    var boxes = new ArrayList<double[]>();
    for (var p : level.players()) {
      var driver = lobby.drivers.get(p.getUUID());
      if (driver == null) continue;
      var car = mounted(p);
      if (car == null) throw new IllegalArgumentException(p.getScoreboardName()+" needs to be driving.");
      eligible(lobby,car);
      if (lobby.round > 0 && lobby.series != null && !lobby.series.swaps()
          && driver.car != null && !driver.car.equals(car.getUUID()))
        throw new IllegalArgumentException(p.getScoreboardName()+" must use the same vehicle.");
      var slot = lobby.course().slot(driver.slot);
      var frame = gridFrame(lobby.route,slot.back());
      var firstGate=lobby.route.gates().get(1);
      if (firstGate.pos().sub(frame.pos()).dot(firstGate.forward()) < car.model().length*.5)
        throw new IllegalArgumentException("Grid slot " + (driver.slot+1) + " is too close to the first checkpoint.");
      double width = car.model().width/2, length = car.model().length/2;
      if (Math.abs(slot.side())+width>frame.halfWidth())
        throw new IllegalArgumentException("Grid slot " + (driver.slot+1) + " puts this vehicle off the pavement.");
      for (var box : boxes)
        if (Math.abs(box[0]-slot.side())<box[2]+width && Math.abs(box[1]-slot.back())<box[3]+length)
          throw new IllegalArgumentException("Two occupied grid slots overlap.");
      boxes.add(new double[]{slot.side(),slot.back(),width,length});
      V3 target = frame.pos().add(frame.right().mul(slot.side()));
      if (target.distance(at(car)) > 2.6 || Math.abs(car.speed()) > .07)
        throw new IllegalArgumentException(p.getScoreboardName()+" must stop in grid slot " + (driver.slot+1));
    }
    if (boxes.size()!=lobby.drivers.size()) throw new IllegalArgumentException("A driver is unavailable.");
  }

  private static RaceCourse.Frame gridFrame(RaceRoute route,double distance) {
    var frames = route.samples();
    double walked = 0;
    for (int i=1;i<frames.size();i++) {
      var a=frames.get(i-1);var b=frames.get(i);
      double length=a.pos().distance(b.pos());
      if (walked+length>=distance && length>1e-5) {
        double t=(distance-walked)/length;
        return new RaceCourse.Frame(a.pos().lerp(b.pos(),t), a.forward().lerp(b.forward(),t).normalized(),
            a.right().lerp(b.right(),t).normalized(),a.up().lerp(b.up(),t).normalized(),
            a.halfWidth()+(b.halfWidth()-a.halfWidth())*t,a.surface(),false);
      }
      walked+=length;
    }
    return frames.getLast();
  }

  private static ListTag grid(RaceCourse course, RaceRoute route, int count) {
    var result=new ListTag();
    for (int i=0;i<count;i++) {
      var slot=course.slot(i);
      var p=gridFrame(route,slot.back());
      p=new RaceCourse.Frame(p.pos().add(p.right().mul(slot.side())),p.forward(),p.right(),p.up(),p.halfWidth(),p.surface(),false);
      var row=RaceCourse.sampleTag(p);
      row.putInt("slot",i+1); result.add(row);
    }
    return result;
  }

  private static void sendRoute(ServerPlayer player, Lobby lobby) {
    var value=new CompoundTag();
    value.put("route",frames(RaceRoute.drivingLine(lobby.route.samples()),false));
    value.putBoolean("line",lobby.course().line());
    value.putInt("slot",lobby.drivers.get(player.getUUID()).slot+1);
    if (lobby.phase==Phase.LOBBY || lobby.phase==Phase.INTERMISSION || lobby.phase==Phase.COUNTDOWN)
      value.put("grid",grid(lobby.course(),lobby.route,lobby.capacity()));
    if (value.contains("grid")) value.put("start",RaceCourse.sampleTag(lobby.route.gates().getFirst()));
    RacePackets.send(player,"route",value);
  }

  static String time(long ticks) {
    return String.format(Locale.ROOT,"%d:%05.2f",ticks/1200,(ticks%1200)/20.0);
  }

  private static V3 at(RoadVehicle car) { return new V3(car.getX(),car.getY(),car.getZ()); }

  @SubscribeEvent
  public static void tick(LevelTickEvent.Post event) {
    if (!(event.getLevel() instanceof ServerLevel level)) return;
    var state=WORLDS.get(level);
    if (state == null || state.lobbies.isEmpty()) return;
    for (var lobby : List.copyOf(state.lobbies.values())) {
      long now=level.getGameTime();
      if (lobby.phase==Phase.COUNTDOWN && now>=lobby.start) lobby.phase=Phase.RUNNING;
      if (lobby.phase!=Phase.COUNTDOWN && lobby.phase!=Phase.RUNNING) continue;
      if (lobby.roadRevision!=dev.jonny.createroads.road.RoadNetwork.get(level).epoch()
          || lobby.magneticRevision!=dev.jonny.createroads.magnetic.MagneticNetwork.routingRevision(level)) {
        try {
          var current=RaceRoute.resolve(level,lobby.course());
          if (!current.equals(lobby.route)) throw new IllegalArgumentException("Course geometry changed.");
          lobby.roadRevision=dev.jonny.createroads.road.RoadNetwork.get(level).epoch();
          lobby.magneticRevision=dev.jonny.createroads.magnetic.MagneticNetwork.routingRevision(level);
        } catch (IllegalArgumentException error) {
          for (var player:level.players()) if (lobby.drivers.containsKey(player.getUUID()))
            say(player,"Race canceled because its course geometry changed.");
          end(level,state,lobby);
          continue;
        }
      }
      for (var player : level.players()) {
        var driver=lobby.drivers.get(player.getUUID());
        if (driver==null || driver.time!=0 || driver.dnf) continue;
        var car=mounted(player);
        if (car==null || !car.getUUID().equals(driver.car)) { driver.dnf=true; clear(player); continue; }
        V3 current=at(car);
        if (lobby.phase==Phase.COUNTDOWN) {
          driver.previous=current;
          if (now%5==0) player.displayClientMessage(Component.literal("Start in "+((lobby.start-now+19)/20)),true);
          continue;
        }
        if (now==lobby.start) sendRoute(player,lobby);
        if (driver.previous!=null && current.distance(driver.previous)<16) {
          var gate=lobby.route.gates().get(driver.next);
          if (gate.crossed(driver.previous,current)) {
            driver.next++;
            if (driver.next==lobby.route.gates().size()) {
              if (driver.lap<lobby.course().laps()) { driver.lap++; driver.next=1; }
              else {
                driver.time=Math.max(1,now-lobby.start);
                if (lobby.firstFinish==0) lobby.firstFinish=now;
                lobby.finished.add(player.getUUID());
                boolean best=RaceData.get(level).record(lobby.course(),player.getUUID(),player.getScoreboardName(),driver.time);
                say(player,"Finished " + lobby.finished.size() + " · " + time(driver.time) + (best?" · New personal best":""));
                clear(player);
              }
            }
          }
        }
        driver.previous=current;
        if (now%4==0 && driver.time==0)
          player.displayClientMessage(Component.literal("Lap "+driver.lap+"/"+lobby.course().laps()
              +"  ·  Checkpoint "+driver.next+"/"+(lobby.route.gates().size()-1)+"  ·  "+time(now-lobby.start)),true);
        if (driver.time==0 && (now-lobby.start>20*60*30 || lobby.firstFinish!=0 && now-lobby.firstFinish>20*90)) {
          driver.dnf=true; say(player,"Round timed out."); clear(player);
        }
      }
      if (lobby.drivers.values().stream().allMatch(d -> d.time>0 || d.dnf)) complete(level,state,lobby);
    }
  }

  private static void complete(ServerLevel level,State state,Lobby lobby) {
    if (lobby.series!=null) {
      for (int i=0;i<lobby.finished.size();i++) {
        var d=lobby.drivers.get(lobby.finished.get(i));
        if (i<lobby.series.points().size()) d.score+=lobby.series.points().get(i);
        if (i==0) d.wins++;
        if (i==1) d.seconds++;
      }
      var ranking=lobby.drivers.keySet().stream().sorted(Comparator
          .<UUID>comparingInt(id -> -lobby.drivers.get(id).score)
          .thenComparingInt(id -> -lobby.drivers.get(id).wins)
          .thenComparingInt(id -> -lobby.drivers.get(id).seconds)
          .thenComparingInt(id -> lobby.finished.contains(id)?lobby.finished.indexOf(id):Integer.MAX_VALUE)).toList();
      for (var p:level.players()) if (lobby.drivers.containsKey(p.getUUID())) {
        for (int i=0;i<ranking.size();i++) {
          var racer=level.getPlayerByUUID(ranking.get(i));
          say(p,(i+1)+". "+(racer==null?"Disconnected":racer.getScoreboardName())+" · "+lobby.drivers.get(ranking.get(i)).score+" pts");
        }
      }
      if (lobby.round+1<lobby.rounds.size()) {
        lobby.round++;
        try {lobby.route=RaceRoute.resolve(level,lobby.course());}
        catch (IllegalArgumentException e) { end(level,state,lobby); return; }
        lobby.phase=Phase.INTERMISSION;
        var grid=new ArrayList<>(lobby.series.grid().equals("standings") ? ranking : lobby.finished);
        if (lobby.series.grid().equals("reverse")) Collections.reverse(grid);
        for (var id:ranking) if (!grid.contains(id)) grid.add(id);
        for (int i=0;i<grid.size();i++) lobby.drivers.get(grid.get(i)).slot=i;
        for (var p:level.players()) if (lobby.drivers.containsKey(p.getUUID())) {
          say(p,"Next round: "+lobby.course().name()+". Stage on the new grid, then /race start.");
          sendRoute(p,lobby);
        }
        return;
      }
    }
    end(level,state,lobby);
  }

  private static void end(ServerLevel level,State state,Lobby lobby) {
    lobby.phase=Phase.FINISHED;
    state.lobbies.values().removeIf(value->value==lobby);
    for (var id:lobby.drivers.keySet()) {
      state.members.remove(id,lobby);
      if(level.getPlayerByUUID(id) instanceof ServerPlayer player) clear(player);
    }
  }

  static void leave(ServerPlayer player, boolean cancel) {
    var level=player.serverLevel(); var state=WORLDS.get(level);
    if (state==null) return;
    var lobby=state.members.get(player.getUUID());
    if (lobby==null) return;
    if (cancel) { own(player,lobby.host); end(level,state,lobby); return; }
    lobby.drivers.remove(player.getUUID()); lobby.finished.remove(player.getUUID());
    state.members.remove(player.getUUID()); clear(player);
    if (lobby.drivers.isEmpty()) end(level,state,lobby);
    else if (lobby.host.equals(player.getUUID())) lobby.host=lobby.drivers.keySet().iterator().next();
  }

  private static void clear(ServerPlayer player) { RacePackets.send(player,"clear",new CompoundTag()); }

  @SubscribeEvent public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent e) {
    if(e.getEntity() instanceof ServerPlayer p) {leave(p,false);state(p.serverLevel()).drafts.remove(p.getUUID());}
  }
  @SubscribeEvent public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
    if (!(e.getEntity() instanceof ServerPlayer p)) return;
    var old = p.server.getLevel(e.getFrom());
    var s = WORLDS.get(old);
    if (s==null) return;
    s.drafts.remove(p.getUUID());
    var lobby=s.members.remove(p.getUUID());
    if(lobby!=null) {
      lobby.finished.remove(p.getUUID()); lobby.drivers.remove(p.getUUID());
      if(lobby.drivers.isEmpty()) end(old,s,lobby);
      else if(lobby.host.equals(p.getUUID())) lobby.host=lobby.drivers.keySet().iterator().next();
    }
    clear(p);
    RacePackets.send(p,"draft",new CompoundTag());
  }

  public static boolean held(RoadVehicle car) {
    var lobby=driverRace(car);
    return lobby!=null && lobby.phase==Phase.COUNTDOWN;
  }
  public static boolean allowsBoost(RoadVehicle car) {
    var lobby=driverRace(car);
    return lobby==null || lobby.phase!=Phase.RUNNING || lobby.course().boost();
  }
  private static Lobby driverRace(RoadVehicle car) {
    if (!(car.driver() instanceof ServerPlayer player)) return null;
    var state=WORLDS.get(player.serverLevel());
    return state==null ? null : state.members.get(player.getUUID());
  }

  public static boolean racing(RoadVehicle car) {
    var lobby=driverRace(car);
    return lobby!=null && lobby.phase==Phase.RUNNING;
  }

  public static boolean closedAt(ServerLevel level, V3 point) {
    var state=WORLDS.get(level);
    if (state==null) return false;
    for (var l:state.lobbies.values()) {
      if (l.route==null || !l.course().closed() || l.phase!=Phase.COUNTDOWN && l.phase!=Phase.RUNNING) continue;
      for (var frame:l.route.samples()) {
        var delta=point.sub(frame.pos());
        if (Math.abs(delta.x()) > frame.halfWidth()+3 || Math.abs(delta.y()) > frame.halfWidth()+3
            || Math.abs(delta.z()) > frame.halfWidth()+3) continue;
        if (Math.abs(delta.dot(frame.forward()))<1.3 && Math.abs(delta.dot(frame.up()))<2
            && Math.abs(delta.dot(frame.right()))<frame.halfWidth()) return true;
      }
    }
    return false;
  }
}
