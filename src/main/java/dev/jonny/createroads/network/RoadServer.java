package dev.jonny.createroads.network;

import dev.jonny.createroads.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.neoforged.neoforge.network.PacketDistributor;

public final class RoadServer {
  private static final Map<ServerPlayer, Long> LAST_EDIT = new WeakHashMap<>(),
      LAST_SYNC = new WeakHashMap<>();
  private static final Map<ServerPlayer, String> SYNC_DIMENSION = new WeakHashMap<>();

  static CompoundTag message(ServerPlayer p, String type) {
    CompoundTag t = new CompoundTag();
    t.putString("dimension", p.level().dimension().location().toString());
    t.putString("type", type);
    return t;
  }

  static void send(ServerPlayer p, CompoundTag tag) {
    PacketDistributor.sendToPlayer(p, new RoadPackets.Sync(tag));
  }

  private static void broadcast(ServerPlayer p, CompoundTag tag) {
    for (ServerPlayer target : p.server.getPlayerList().getPlayers())
      if (target.level() == p.level()) send(target, tag);
  }

  private static void road(ServerPlayer p, RoadSpline road) {
    CompoundTag t = message(p, "road");
    t.put("road", RoadCodec.road(road));
    broadcast(p, t);
  }

  private static void junction(ServerPlayer p, RoadJunction j) {
    CompoundTag t = message(p, "junction");
    t.put("junction", RoadCodec.junction(j));
    broadcast(p, t);
  }

  private static void module(ServerPlayer p, RoadModule module) {
    var t = message(p, "module");
    t.put("module", RoadCodec.module(module));
    broadcast(p, t);
  }

  private static void removeModule(ServerPlayer p, RoadNetwork net, UUID id) {
    net.removeModule(id);
    var t = message(p, "removeModule");
    t.putUUID("id", id);
    broadcast(p, t);
  }

  static void result(ServerPlayer p, boolean ok, String msg) {
    CompoundTag t = message(p, "result");
    t.putBoolean("ok", ok);
    t.putString("message", msg);
    send(p, t);
  }

  public static void snapshot(ServerPlayer p) {
    send(p, message(p, "reset"));
    RoadNetwork n = RoadNetwork.get(p.serverLevel());
    for (RoadSpline r : n.roads()) {
      CompoundTag t = message(p, "road");
      t.put("road", RoadCodec.road(r));
      send(p, t);
    }
    for (RoadJunction j : n.junctions()) {
      CompoundTag t = message(p, "junction");
      t.put("junction", RoadCodec.junction(j));
      send(p, t);
    }
    for (var module : n.modules()) {
      var t = message(p, "module");
      t.put("module", RoadCodec.module(module));
      send(p, t);
    }
  }

  public static void handle(ServerPlayer p, CompoundTag data) {
    if (data == null) return;
    String op = data.getString("op");
    long now = p.server.overworld().getGameTime();
    if (op.equals("SYNC")) {
      String dim = p.level().dimension().location().toString();
      if (dim.equals(SYNC_DIMENSION.get(p)) && now - LAST_SYNC.getOrDefault(p, -100L) < 40) return;
      LAST_SYNC.put(p, now);
      SYNC_DIMENSION.put(p, dim);
      snapshot(p);
      return;
    }
    try {
      require(p.isCreative(), "Road editing currently requires Creative mode.");
      require(
          p.getMainHandItem().is(CreateRoads.TOOL.get()),
          "Hold the Road Spline Tool in your main hand.");
      require(
          now - LAST_EDIT.getOrDefault(p, -100L) >= 3, "Please wait a moment before another edit.");
      LAST_EDIT.put(p, now);
      RoadNetwork net = RoadNetwork.get(p.serverLevel());
      if (op.equals("DELETE")) {
        delete(p, net, data);
        result(p, true, "Road removed.");
        return;
      }
      require(Set.of("CREATE", "UPDATE", "BRANCH").contains(op), "Unknown edit operation.");
      RoadSpline requested = RoadCodec.road(data.getCompound("road")),
          old = net.road(requested.id());
      if (op.equals("UPDATE")) {
        require(old != null, "Road no longer exists. Select it again.");
        authorize(p, old);
        require(
            old.revision() == requested.revision(),
            "Road changed on the server. Cancel and select it again.");
      } else {
        require(old == null, "Road ID is already in use.");
        require(
            dev.jonny.createroads.parking.ParkingGeneration.ordinaryRoadCount(net.input()) < 2048,
            "This dimension reached the development road limit (2048).");
      }
      RoadSpline updated =
          new RoadSpline(
              requested.id(),
              old == null ? p.getUUID() : old.owner(),
              old == null ? 1 : old.revision() + 1,
              requested.points(),
              requested.settings(),
              old == null ? List.of() : old.junctions(),
              old == null ? requested.paint() : old.paint(),
              old == null ? requested.oneWayDirection() : old.oneWayDirection());
      updated = RoadConnections.snapChanges(updated, old);
      validate(p, updated);
      // Reject edits that would silently detach an existing junction or its independent branch.
      if (old != null)
        for (UUID jid : old.junctions()) {
          RoadJunction j = net.junction(jid);
          if (j == null) continue;
          for (var a : j.attachments())
            if (a.road().equals(old.id())) {
              require(
                  a.segment() < updated.segments()
                      && updated.at(a.segment(), a.t()).distance(a.position(j)) < 0.02,
                  "This edit would move a connected branch. Keep its attachment fixed or delete the"
                      + " branch first.");
            }
        }
      Map<UUID, RoadSpline> roads = new LinkedHashMap<>();
      net.roads().forEach(r -> roads.put(r.id(), r));
      List<RoadConnections.Request> connections =
          RoadCodec.connections(data.getList("connections", 10));
      if (op.equals("BRANCH"))
        require(
            connections.stream().anyMatch(c -> c.point() == 0),
            "Branch needs a valid grid-aligned connection at its first point.");
      var crossings =
          data.getBoolean("autoCrossings")
                  && (old == null || !old.points().equals(updated.points()))
              ? net.connections.crossings(updated, updated.id())
              : List.<RoadCrossings.Crossing>of();
      var plan = RoadConnections.plan(updated, old, roads, net.junctions(), connections, crossings);
      for (RoadSpline r : plan.roads().values()) {
        RoadSpline existing = net.road(r.id());
        if (existing != null) authorize(p, existing);
      }
      List<RoadModule> moduleEdits = null;
      if (data.contains("modules")) {
        var tags = data.getList("modules", 10);
        require(tags.size() <= 2, "Use at most one tunnel and one overpass per road.");
        moduleEdits = new ArrayList<>();
        Set<String> types = new HashSet<>();
        for (var tag : tags) {
          var m = RoadCodec.module((CompoundTag) tag);
          m.validate();
          require(
              m.roads().equals(List.of(updated.id())) && types.add(m.type()),
              "Invalid module road or duplicate type.");
          moduleEdits.add(
              new RoadModule(
                  RoadModule.identity(updated.id(), m.type()),
                  m.type(),
                  List.of(updated.id()),
                  m.parameters()));
        }
      }
      // Every participant, revision, grid position and connection is validated before mutation.
      plan.roads().values().forEach(net::put);
      plan.removedJunctions().forEach(net::removeJunction);
      plan.junctions().forEach(net::put);
      plan.roads().values().forEach(r -> road(p, r));
      plan.junctions().forEach(j -> junction(p, j));
      if (moduleEdits != null) {
        var keep =
            moduleEdits.stream().map(RoadModule::id).collect(java.util.stream.Collectors.toSet());
        for (var m : new ArrayList<>(net.modules()))
          if (!m.decorative()
              && !m.type().equals("ramp")
              && m.roads().contains(updated.id())
              && !keep.contains(m.id())) removeModule(p, net, m.id());
        moduleEdits.forEach(net::put);
      }
      net.refreshGeometry();
      // Recompute terrain supports after a road edit, including when a new road passes below
      // an existing overpass. This runs on edits, never per tick.
      for (var m : new ArrayList<>(net.modules())) {
        if (m.roads().size() != 1 || !Set.of("tunnel", "overpass").contains(m.type())) continue;
        var ownerRoad = net.road(m.roads().getFirst());
        if (ownerRoad == null) continue;
        var planned = ModuleSupportPlanner.plan(m, ownerRoad, net, p.serverLevel());
        if (!planned.equals(m)) net.put(planned);
        if (!planned.equals(m) || (moduleEdits != null && m.roads().contains(updated.id())))
          module(p, planned);
      }
      result(
          p,
          true,
          plan.junctions().isEmpty()
              ? "Road applied."
              : "Road applied with "
                  + plan.junctions().size()
                  + " connection(s), including intersections.");
    } catch (IllegalArgumentException e) {
      result(p, false, e.getMessage() == null ? "Invalid road request." : e.getMessage());
    } catch (RuntimeException e) {
      CreateRoads.LOGGER.error(
          "Rejected malformed road request from {}", p.getGameProfile().getName(), e);
      result(p, false, "Malformed road request rejected.");
    }
  }

  static V3 playerPos(ServerPlayer p) {
    return new V3(p.getX(), p.getY(), p.getZ());
  }

  static void authorize(ServerPlayer p, RoadSpline road) {
    require(
        road.owner().equals(p.getUUID()) || p.hasPermissions(2),
        "Only the road owner or a server operator can edit this road.");
  }

  static void require(boolean test, String text) {
    if (!test) throw new IllegalArgumentException(text);
  }

  public static void validate(ServerPlayer player, RoadSpline road) {
    require(road.settings().valid(), "Invalid road settings.");
    road.paint().artwork().fits(road.settings().maxLanes());
    require(
        road.points().size() >= 2 && road.points().size() <= 64,
        "Use between 2 and 64 control points.");
    double total = 0;
    for (int i = 0; i < road.points().size(); i++) {
      var cp = road.points().get(i);
      V3 pos = cp.position();
      require(
          pos.finite()
              && Double.isFinite(cp.yaw())
              && Double.isFinite(cp.bank())
              && Math.abs(cp.bank()) <= 15
              && cp.validShape(),
          "Non-finite position or invalid bank angle.");
      require(
          pos.y() >= player.level().getMinBuildHeight()
              && pos.y() <= player.level().getMaxBuildHeight() - 1,
          "Road is outside this dimension's build height.");
      require(
          player
              .level()
              .getWorldBorder()
              .isWithinBounds(net.minecraft.core.BlockPos.containing(pos.x(), pos.y(), pos.z())),
          "Road is outside the world border.");
      require(
          pos.distance(playerPos(player)) <= 256,
          "Keep edited control points within 256 blocks of you.");
      if (i > 0) {
        double length = pos.distance(road.points().get(i - 1).position());
        require(
            length >= 1 && length <= 128, "Adjacent control points must be 1–128 blocks apart.");
        total += length;
      }
    }
    var existing = RoadNetwork.get(player.serverLevel()).road(road.id());
    if (existing != null
        && road.settings().transitionSide() != 0
        && !existing.settings().sameDimensions(road.settings()))
      for (UUID id : existing.junctions()) {
        var junction = RoadNetwork.get(player.serverLevel()).junction(id);
        if (junction == null) continue;
        for (var attachment : junction.attachments())
          if (attachment.road().equals(road.id()) && attachment.lane() >= 0)
            require(
                LaneTransitions.keepsChild(
                    existing, road, attachment.lane(), attachment.segment(), attachment.t()),
                "This transition would move or close a connected child lane. Detach its branch"
                    + " first or keep the lane in place.");
      }
    String taperProblem = LaneTransitions.problem(road);
    require(taperProblem.isBlank(), taperProblem);
    require(
        total <= 512 && total * road.settings().maxWidth() <= (road.settings().maxLanes() > 10 ? 16384 : 8192),
        "Road exceeds the development mesh budget. Build it in shorter connected sections.");
  }

  private static void delete(ServerPlayer p, RoadNetwork net, CompoundTag data) {
    RoadSpline road = net.road(data.getUUID("id"));
    require(road != null, "Road no longer exists.");
    authorize(p, road);
    require(road.revision() == data.getLong("revision"), "Road changed. Select it again.");
    require(road.nearest(playerPos(p)).distance() < 128, "Road is too far away.");
    for (UUID jid : road.junctions()) {
      RoadJunction j = net.junction(jid);
      if (j == null) continue;
      // Removing an attachment removes this two-road junction, never the connected road.
      for (var a : j.attachments())
        if (!a.road().equals(road.id())) {
          RoadSpline other = net.road(a.road());
          if (other == null) continue;
          var ids = new ArrayList<>(other.junctions());
          ids.remove(jid);
          RoadSpline u =
              new RoadSpline(
                  other.id(),
                  other.owner(),
                  other.revision() + 1,
                  other.points(),
                  other.settings(),
                  ids,
                  other.paint(),
                  other.oneWayDirection());
          net.put(u);
          road(p, u);
        }
      net.removeJunction(jid);
      CompoundTag jt = message(p, "removeJunction");
      jt.putUUID("id", jid);
      broadcast(p, jt);
    }
    net.removeRoad(road.id());
    for (var m : new ArrayList<>(net.modules()))
      if (m.roads().contains(road.id())) removeModule(p, net, m.id());
    CompoundTag t = message(p, "remove");
    t.putUUID("id", road.id());
    broadcast(p, t);
  }
}
