package dev.jonny.createroads.network;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.anchor.RoadVegetation;
import dev.jonny.createroads.parking.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Main-thread validation/commit, bounded pure-data geometry jobs, one active edit per dimension.
 */
@EventBusSubscriber(modid = CreateRoads.MOD_ID)
public final class RoadEditQueue {
  private static final Map<ServerLevel, State> STATES = new WeakHashMap<>();

  private record Request(
      ServerPlayer player,
      CompoundTag data,
      V3 origin,
      UUID removedAnchor,
      boolean paintTool,
      boolean hammerTool,
      boolean hybridAdapter) {
    Request(ServerPlayer player, CompoundTag data, V3 origin) {
      this(
          player,
          data,
          origin,
          null,
          player.getMainHandItem().is(CreateRoads.PAINT_BRUSH.get()),
          player.getMainHandItem().is(CreateRoads.TOOL.get()),
          false);
    }

    Request(ServerPlayer player, CompoundTag data, V3 origin, UUID anchor) {
      this(player, data, origin, anchor, false, false, false);
    }
  }

  /**
   * Trusted typed adapter entry point; clients cannot set the request's internal authorization bit.
   */
  public static void submitHybridAdapter(ServerPlayer player, CompoundTag data) {
    if (!player.getMainHandItem().is(dev.jonny.createroads.hybrid.HybridBlocks.PREFAB.get())
        || !data.getString("op").equals("CREATE"))
      throw new IllegalArgumentException("Invalid adapter request");
    STATES
        .computeIfAbsent(player.serverLevel(), k -> new State())
        .waiting
        .add(
            new Request(
                player, data.copy(), RoadServer.playerPos(player), null, false, false, true));
  }

  /** Internal entry point, never populated from client packet fields. */
  public static void anchorRemoved(ServerPlayer player, UUID anchor) {
    var data = new CompoundTag();
    data.putString("op", "ANCHOR_REMOVED");
    var state = STATES.computeIfAbsent(player.serverLevel(), k -> new State());
    state.waiting.add(new Request(player, data, RoadServer.playerPos(player), anchor));
  }

  private static final class State {
    final Deque<Request> waiting = new ArrayDeque<>();
    Job active;
  }

  private static final class Job {
    final Request request;
    Future<Computed> future;
    GeometryState.Base base;
    long epoch;
    long completed;
    int retries;
    List<UUID> remaining;
    Computed computed;
    RoadNetwork supportView;
    Iterator<RoadModule> supports;
    ModuleSupportPlanner.Task supportTask;
    UUID supportTaskId;
    Map<UUID, RoadModule> supportModules;
    boolean finalPass;
    Parsed parking;
    long parkingCursor;
    ParkingJournal parkingJournal;
    String parkingDimension;

    Job(Request request) {
      this.request = request;
    }
  }

  private record Parsed(
      String op,
      RoadSpline updated,
      List<RoadConnections.Request> connections,
      boolean crossings,
      List<RoadModule> modules,
      UUID deleted,
      RoadSettings.TrafficSide side,
      int radius,
      UUID owner,
      boolean operator,
      V3 origin,
      boolean replaceAttachments,
      CompoundTag extras,
      ToolEdits.Plan toolPlan) {
    Parsed(
        String op,
        RoadSpline updated,
        List<RoadConnections.Request> connections,
        boolean crossings,
        List<RoadModule> modules,
        UUID deleted,
        RoadSettings.TrafficSide side,
        int radius,
        UUID owner,
        boolean operator,
        V3 origin,
        boolean replaceAttachments,
        CompoundTag extras) {
      this(
          op,
          updated,
          connections,
          crossings,
          modules,
          deleted,
          side,
          radius,
          owner,
          operator,
          origin,
          replaceAttachments,
          extras,
          null);
    }
  }

  private record Computed(
      GeometryState.Ready ready, List<UUID> remaining, int converted, long next, long total) {
    Computed(GeometryState.Ready ready, List<UUID> remaining, int converted) {
      this(ready, remaining, converted, 0, 0);
    }
  }

  public static boolean dimensionBusy(ServerLevel level) {
    var state = STATES.get(level);
    return state != null && (state.active != null || !state.waiting.isEmpty());
  }

  public static boolean busy(ServerPlayer player) {
    for (State s : STATES.values()) {
      if (s.active != null && s.active.request.player == player) return true;
      if (s.waiting.stream().anyMatch(r -> r.player == player)) return true;
    }
    return false;
  }

  public static RoadSpline previewRoad(ServerPlayer p,CompoundTag data) {
    var draft=parse(new Request(p,previewGeometry(data),RoadServer.playerPos(p)),RoadNetwork.get(p.serverLevel()).input());
    if(draft.updated==null)throw new IllegalArgumentException("A road spline is required for terrain preview.");
    return draft.updated;
  }

  public static GeometryState.Input previewPaste(ServerPlayer p, CompoundTag data, GeometryState.Input before) {
    var draft=parse(new Request(p,previewGeometry(data),RoadServer.playerPos(p)),before);
    var pasted=draft.toolPlan.operation().apply(before);
    var ids=new LinkedHashSet<>(pasted.roads().keySet());
    ids.removeAll(before.roads().keySet());
    return NetworkOperations.selection(pasted,ids);
  }

  private static CompoundTag previewGeometry(CompoundTag data) {
    var geometry=data.copy();
    geometry.remove("roadEmbankment");
    return geometry;
  }

  public static void validateOnly(ServerPlayer p, CompoundTag data) {
    parse(new Request(p, data, RoadServer.playerPos(p)), RoadNetwork.get(p.serverLevel()).input());
  }

  public static void submit(ServerPlayer p, CompoundTag data) {
    if (data == null) return;
    if (data.getString("op").equals("VEGETATION_PREVIEW")) {
      dev.jonny.createroads.anchor.RoadVegetation.preview(p, data);
      return;
    }
    if (data.getString("op").equals("SYNC")) {
      RoadServer.handle(p, data);
      status(p);
      return;
    }
    if (data.getString("op").equals("JOB_STATUS")) {
      status(p);
      return;
    }
    if (data.getString("op").equals("CANCEL_JOB")) {
      cancel(p);
      return;
    }
    try {
      String readOnly = RoadNetwork.get(p.serverLevel()).readOnlyReason();
      RoadServer.require(readOnly == null, readOnly);
      boolean bulk = data.getString("op").equals("BULK_TRAFFIC");
      if (bulk)
        RoadServer.require(
            p.getMainHandItem().is(CreateRoads.TOOL.get()),
            "Hold the Road Spline Tool to start a conversion.");
      RoadServer.require(
          !requests(p).stream()
              .anyMatch(q -> q.data.getString("op").equals("BULK_TRAFFIC") == bulk),
          bulk
              ? "A traffic conversion is already running."
              : "Your previous road edit is still queued.");
      Request request = new Request(p, data.copy(), RoadServer.playerPos(p));
      parse(request, RoadNetwork.get(p.serverLevel()).input());
      State state = STATES.computeIfAbsent(p.serverLevel(), k -> new State());
      RoadServer.require(state.waiting.size() < 8, "Road queue is busy. Try again shortly.");
      state.waiting.add(request);
      progress(request, "Road operation queued…");
    } catch (IllegalArgumentException e) {
      reply(new Request(p, data, RoadServer.playerPos(p)), false, e.getMessage());
    }
  }

  private static Parsed parse(Request request, GeometryState.Input input) {
    var p = request.player;
    var data = request.data;
    String op = data.getString("op");
    dev.jonny.createroads.anchor.RoadVegetation.validate(p, data);
    RoadServer.require(!p.isRemoved() && p.isCreative(), "Creative mode is required.");
    if (request.removedAnchor != null) {
      var ids = new LinkedHashSet<UUID>();
      for (var r : input.roads().values())
        if (r.points().stream().anyMatch(cp -> request.removedAnchor.equals(cp.anchor()))
            || input.modules().values().stream()
                .anyMatch(
                    m ->
                        m.type().equals("parking")
                            && m.roads().contains(r.id())
                            && m.parameters().containsValue(request.removedAnchor.toString()))) {
          RoadServer.authorize(p, r);
          ids.add(r.id());
        }
      return new Parsed(
          op,
          null,
          List.of(),
          false,
          null,
          null,
          null,
          0,
          p.getUUID(),
          p.hasPermissions(2),
          request.origin,
          false,
          data.copy(),
          new ToolEdits.Plan(current -> NetworkOperations.delete(current, ids)));
    }
    if (ToolEdits.supported(op))
      return new Parsed(
          op,
          null,
          List.of(),
          false,
          null,
          null,
          null,
          0,
          p.getUUID(),
          p.hasPermissions(2),
          request.origin,
          false,
          data.copy(),
          ToolEdits.prepare(p, data, input, request.paintTool));
    RoadServer.require(
        p.getMainHandItem().is(CreateRoads.TOOL.get())
            || request.hybridAdapter
                && op.equals("CREATE")
                && p.getMainHandItem().is(dev.jonny.createroads.hybrid.HybridBlocks.PREFAB.get())
            || op.equals("STRETCH_DECOR") && DecorationEditing.wrench(p.getMainHandItem())
            || op.equals("BULK_TRAFFIC")
            || request.hammerTool && data.getInt("layout") == 2 && op.startsWith("PARKING_"),
        "Hold the Road Hammer.");
    if (data.getInt("layout") == 2 && (op.equals("PARKING_CREATE") || op.equals("PARKING_UPDATE")))
      return parking(request, input);
    if (op.equals("PARKING_CREATE") || op.equals("PARKING_UPDATE")) {
      var a = parkingAnchor(p, data.getCompound("frontA"));
      var b = parkingAnchor(p, data.getCompound("frontB"));
      var spec =
          new dev.jonny.createroads.parking.ParkingLot.Spec(
              data.getDouble("depth"), data.getDouble("spaceWidth"), data.getBoolean("flipped"));
      var lot =
          dev.jonny.createroads.parking.ParkingLot.create(
              data.getUUID("lotId"), p.getUUID(), a.point(), b.point(), spec);
      var previous = input.roads().get(lot.aisle().id());
      var previousModule = input.modules().get(lot.module().id());
      if (op.equals("PARKING_CREATE")) {
        RoadServer.require(
            previous == null && previousModule == null, "Parking identity already exists.");
        RoadServer.require(
            ParkingGeneration.ordinaryRoadCount(input) < 2048, "Dimension road limit reached.");
      } else {
        RoadServer.require(
            previous != null && previousModule != null && previousModule.type().equals("parking"),
            "Parking lot disappeared.");
        RoadServer.authorize(p, previous);
        RoadServer.require(
            previous.revision() == data.getLong("revision")
                && RoadCodec.module(previousModule).equals(data.getCompound("expectedModule")),
            "Parking lot changed. Reopen it.");
        RoadServer.require(
            previousModule.parameters().get("anchorA").equals(a.id().toString())
                && previousModule.parameters().get("anchorB").equals(b.id().toString()),
            "Parking frontage cannot change.");
        if (!previous.junctions().isEmpty())
          RoadServer.require(
              previous.points().equals(lot.aisle().points()),
              "Disconnect entrances before changing lot depth or side.");
        lot =
            new dev.jonny.createroads.parking.ParkingLot.Draft(
                new RoadSpline(
                    previous.id(),
                    previous.owner(),
                    previous.revision() + 1,
                    lot.aisle().points(),
                    previous.settings(),
                    previous.junctions(),
                    previous.paint(),
                    previous.oneWayDirection()),
                lot.module());
      }
      final UUID lotId = lot.aisle().id();
      RoadServer.require(
          input.modules().values().stream()
              .noneMatch(
                  m ->
                      m.type().equals("parking")
                          && !m.roads().contains(lotId)
                          && (m.parameters().containsValue(a.id().toString())
                              || m.parameters().containsValue(b.id().toString()))),
          "A frontage anchor already belongs to another lot.");
      RoadServer.require(
          RoadCodec.road(lot.aisle()).equals(data.getCompound("road")),
          "Parking preview changed. Reopen it.");
      RoadServer.validate(p, lot.aisle());
      return new Parsed(
          op,
          lot.aisle(),
          List.of(),
          false,
          List.of(lot.module()),
          null,
          null,
          0,
          p.getUUID(),
          p.hasPermissions(2),
          request.origin,
          false,
          data.copy());
    }
    if (op.equals("CONVERT_ANCHORS")) {
      var r = input.roads().get(data.getUUID("id"));
      RoadServer.require(r != null, "Road disappeared.");
      RoadServer.authorize(p, r);
      RoadServer.require(
          r.revision() == data.getLong("revision"), "Road changed. Select it again.");
      RoadServer.require(
          r.points().stream().allMatch(cp -> cp.position().distance(request.origin) < 256),
          "Road is too far away.");
      for (UUID jid : r.junctions()) {
        var node = input.junctions().get(jid);
        if (node != null)
          for (var a : node.attachments()) {
            var other = input.roads().get(a.road());
            if (other != null) RoadServer.authorize(p, other);
          }
      }
      return new Parsed(
          op,
          null,
          List.of(),
          false,
          null,
          r.id(),
          null,
          0,
          p.getUUID(),
          p.hasPermissions(2),
          request.origin,
          false,
          data.copy());
    }
    if (op.equals("JUNCTION_MARKINGS")) {
      var old = input.junctions().get(data.getUUID("id"));
      RoadServer.require(old != null, "Intersection no longer exists.");
      RoadServer.require(
          RoadCodec.junction(old).equals(data.getCompound("expected")),
          "Intersection changed. Reopen its editor.");
      RoadServer.require(
          old.position().distance(request.origin) < 128, "Intersection is too far away.");
      for (var a : old.attachments()) {
        var road = input.roads().get(a.road());
        RoadServer.require(road != null, "Connected road disappeared.");
        RoadServer.authorize(p, road);
      }
      var proposed = RoadCodec.junction(data.getCompound("junction"));
      RoadServer.require(
          proposed.withLaneGuides(true).withMarkings(Map.of()).equals(old.withLaneGuides(true).withMarkings(Map.of())),
          "Only intersection markings can change here.");
      for (String key : proposed.markingOverrides().keySet())
        RoadServer.require(
            old.attachments().stream()
                .anyMatch(
                    a ->
                        key.equals(JunctionApproachStyle.key(a.road(), 1))
                            || key.equals(JunctionApproachStyle.key(a.road(), -1))),
            "Invalid intersection approach.");
      for (var e : proposed.markingOverrides().entrySet())
        RoadServer.require(
            e.getValue().fits(JunctionApproachStyle.available(proposed, e.getKey(), input.roads())),
            "A marking extends beyond its approach. Move it closer to the intersection.");
      return new Parsed(
          op,
          null,
          List.of(),
          false,
          null,
          null,
          null,
          0,
          p.getUUID(),
          p.hasPermissions(2),
          request.origin,
          false,
          data.copy());
    }
    if (op.equals("BULK_TRAFFIC")) {
      int radius = data.getInt("radius");
      RoadServer.require(
          Set.of(16, 32, 64, 128).contains(radius), "Choose a 16/32/64/128 block radius.");
      var side = RoadSettings.TrafficSide.valueOf(data.getString("trafficSide"));
      return new Parsed(
          op,
          null,
          List.of(),
          false,
          null,
          null,
          side,
          radius,
          p.getUUID(),
          p.hasPermissions(2),
          request.origin,
          data.getBoolean("replaceAttachments"),
          data.copy());
    }
    if (op.equals("RAMP_UPDATE")) {
      var module = input.modules().get(data.getUUID("module"));
      RoadServer.require(
          module != null && module.type().equals("ramp"), "Ramp module no longer exists.");
      var parent = input.roads().get(module.roads().get(0));
      var child = input.roads().get(module.roads().get(1));
      RoadServer.require(parent != null && child != null, "Ramp road no longer exists.");
      RoadServer.authorize(p, parent);
      RoadServer.authorize(p, child);
      RoadServer.require(
          child.revision() == data.getLong("revision")
              && parent.revision() == data.getLong("parentRevision"),
          "Ramp or highway changed. Reopen the ramp menu.");
      RoadServer.require(
          child.junctions().size() == 1
              && input.junctions().get(child.junctions().getFirst()) != null
              && input.junctions().get(child.junctions().getFirst()).kind().equals("RAMP"),
          "Disconnect additional ramp junctions before rebuilding its merge.");
      int segment = data.getInt("segment");
      double t = data.getDouble("t");
      RoadServer.require(
          segment >= 0 && segment < parent.segments() && Double.isFinite(t) && t >= 0 && t <= 1,
          "Invalid ramp anchor.");
      var spec = RampBuilder.decode(data.getCompound("ramp"));
      var seed =
          RampBuilder.seed(
              parent,
              new RoadSpline.Hit(segment, t, parent.at(segment, t), 0),
              spec,
              child.settings());
      int previous = Boolean.parseBoolean(module.parameters().get("addedLane")) ? 3 : 2;
      List<RoadControlPoint> points = new ArrayList<>(seed);
      if (child.points().size() > previous)
        points.addAll(child.points().subList(previous, child.points().size()));
      var updated =
          new RoadSpline(
              child.id(),
              child.owner(),
              child.revision() + 1,
              points,
              child
                  .settings()
                  .withProfile(
                      child.settings().flow() == 0 ? 0 : spec.entrance() ? -1 : 1,
                      1,
                      child.settings().transitionLength()),
              child.junctions(),
              child.paint(),
              spec.entrance() ? -1 : 1);
      RoadServer.validate(p, updated);
      var link =
          new RoadConnections.Request(0, parent.id(), parent.revision(), segment, t, spec.lane());
      var next = RampBuilder.module(parent, updated, link, spec);
      next.validate();
      return new Parsed(
          op,
          updated,
          List.of(link),
          false,
          List.of(next),
          null,
          null,
          0,
          p.getUUID(),
          p.hasPermissions(2),
          request.origin,
          data.getBoolean("replaceAttachments"),
          data.copy());
    }
    if (op.equals("STRETCH_DECOR")) {
      var road = input.roads().get(data.getUUID("id"));
      RoadServer.require(road != null, "Road no longer exists.");
      RoadServer.authorize(p, road);
      RoadServer.require(road.revision() == data.getLong("revision"), "Road changed. Select it again.");
      var layers = input.modules().values().stream()
          .filter(m -> m.attachment() && m.roads().equals(List.of(road.id()))).toList();
      var changed = DecorationEditing.stretch(layers, data.getUUID("module"),
          data.getDouble("from"), data.getDouble("to"));
      var serialized = new net.minecraft.nbt.ListTag();
      changed.forEach(layer -> serialized.add(RoadCodec.module(layer)));
      var command = data.copy();
      command.put("decorations", serialized);
      return appearance(request, input, "ATTACHMENTS", command);
    }
    if (Set.of("PAINT", "APPEARANCE", "DECOR", "ATTACHMENTS").contains(op))
      return appearance(request, input, op, data);
    if (op.equals("DELETE")) {
      var road = input.roads().get(data.getUUID("id"));
      RoadServer.require(road != null, "Road no longer exists.");
      RoadServer.authorize(p, road);
      for (UUID id : ParkingGeneration.expandDeletion(input, Set.of(road.id())))
        RoadServer.authorize(p, input.roads().get(id));
      RoadServer.require(
          road.revision() == data.getLong("revision"), "Road changed. Select it again.");
      // Cached sampling runs later on the worker; conservative point bounds keep requests local.
      RoadServer.require(
          road.points().stream()
              .anyMatch(cp -> cp.position().distance(RoadServer.playerPos(p)) < 256),
          "Road is too far away.");
      return new Parsed(
          op,
          null,
          List.of(),
          false,
          null,
          road.id(),
          null,
          0,
          p.getUUID(),
          p.hasPermissions(2),
          request.origin,
          data.getBoolean("replaceAttachments"),
          data.copy());
    }
    RoadServer.require(
        Set.of("CREATE", "UPDATE", "BRANCH").contains(op), "Unknown road operation.");
    RoadSpline raw = RoadCodec.road(data.getCompound("road"));
    var old = input.roads().get(raw.id());
    if (op.equals("UPDATE")) {
      RoadServer.require(old != null, "Road no longer exists.");
      RoadServer.authorize(p, old);
      boolean rampRoad =
          input.modules().values().stream()
              .anyMatch(
                  m ->
                      m.type().equals("ramp")
                          && m.roads().size() == 2
                          && m.roads().get(1).equals(old.id()));
      RoadServer.require(
          !rampRoad || raw.settings().lanes() == 1,
          "Ramp modules currently use a single one-way lane.");
      RoadServer.require(
          !rampRoad || raw.settings().flow() == 0 || raw.settings().flow() == old.oneWayDirection(),
          "Use the ramp On/Off setting to reverse ramp traffic.");
      RoadServer.require(
          old.revision() == raw.revision()
              || (data.getBoolean("settingsOnly") && old.points().equals(raw.points())),
          "Road changed. Select it again.");
    } else {
      RoadServer.require(old == null, "Road ID is already in use.");
      RoadServer.require(
          ParkingGeneration.ordinaryRoadCount(input) < 2048, "Dimension road limit reached.");
    }
    if (old != null
        && input.modules().values().stream()
            .anyMatch(m -> m.type().equals("parking") && m.roads().contains(old.id())))
      RoadServer.require(
          raw.points().equals(old.points()) && raw.settings().sameDimensions(old.settings()),
          "Edit parking depth/side through its frontage anchor. Keep the aisle shape and lane"
              + " widths fixed.");
    dev.jonny.createroads.anchor.AnchorRules.validateGrid(raw, old);
    var updated =
        RoadConnections.snapChanges(
            new RoadSpline(
                raw.id(),
                old == null ? p.getUUID() : old.owner(),
                old == null ? 1 : old.revision() + 1,
                raw.points(),
                raw.settings(),
                old == null ? List.of() : old.junctions(),
                old == null || data.getBoolean("sectionEdit") ? raw.paint() : old.paint(),
                old == null ? raw.oneWayDirection() : old.oneWayDirection()),
            old,
            data.contains("ramp"));
    RoadServer.validate(p, updated);
    for (var m : input.modules().values())
      if (m.attachment() && m.roads().contains(updated.id()))
        RoadAttachments.validateWorld(
            m, updated, p.serverLevel().getMinBuildHeight(), p.serverLevel().getMaxBuildHeight());
    if (old != null && data.getBoolean("sectionEdit"))
      RoadServer.require(
          raw.paint().stencils().equals(old.paint().stencils()),
          "Use the Paint Roller to edit stencils.");
    if (old != null)
      for (UUID id : old.junctions()) {
        var j = input.junctions().get(id);
        if (j == null) continue;
        for (var a : j.attachments())
          if (a.road().equals(old.id())) {
            if (a.lane() >= 0)
              RoadServer.require(
                  a.lane() < updated.settings().maxLanes()
                      && a.segment() < updated.segments()
                      && RoadConnections.lanePoint(old, a.lane(), a.segment(), a.t())
                              .distance(
                                  RoadConnections.lanePoint(updated, a.lane(), a.segment(), a.t()))
                          < .02,
                  "Keep connected child-lane attachments fixed; reconfigure or remove the ramp"
                      + " first.");
            RoadServer.require(
                a.segment() < updated.segments()
                    && updated.at(a.segment(), a.t()).distance(a.position(j)) < .02,
                "Keep connected attachments fixed or remove the branch first.");
          }
      }
    var connections = RoadCodec.connections(data.getList("connections", 10));
    dev.jonny.createroads.anchor.AnchorRules.validate(p, updated, old, connections);
    if (op.equals("BRANCH"))
      RoadServer.require(
          connections.stream().anyMatch(c -> c.point() == 0), "Branch needs an anchor connection.");
    List<RoadModule> modules = null;
    if (data.contains("ramp")) {
      var spec = RampBuilder.decode(data.getCompound("ramp"));
      var link =
          connections.stream()
              .filter(c -> c.point() == 0 && c.lane() == spec.lane())
              .findFirst()
              .orElseThrow(
                  () -> new IllegalArgumentException("Ramp requires a child-lane connection."));
      var parent = input.roads().get(link.road());
      RoadServer.require(parent != null, "Ramp parent disappeared.");
      RoadServer.authorize(p, parent);
      RoadServer.require(
          updated.settings().lanes() == 1
              && updated.oneWayDirection() == (spec.entrance() ? -1 : 1),
          "Invalid ramp travel direction.");
      var ramp = RampBuilder.module(parent, updated, link, spec);
      ramp.validate();
      modules = List.of(ramp);
    }
    if (data.contains("modules")) {
      var requested = new ArrayList<RoadModule>();
      for (var tag : data.getList("modules", 10))
        requested.add(RoadCodec.module((CompoundTag) tag));
      var reserved = new HashSet<>(input.roads().keySet());
      reserved.addAll(input.junctions().keySet());
      input.roads().keySet().forEach(id -> reserved.add(RoadModule.identity(id, "paint-layer")));
      var attachments =
          RoadAttachments.validate(updated.id(), requested, input.modules(), reserved);
      for (var m : attachments)
        RoadAttachments.validateWorld(
            m, updated, p.serverLevel().getMinBuildHeight(), p.serverLevel().getMaxBuildHeight());
      var all = new ArrayList<RoadModule>();
      if (modules != null) all.addAll(modules); // Preserve branch/ramp topology metadata.
      all.addAll(attachments);
      modules = List.copyOf(all);
    }
    if (RoadVegetation.wantsRetaining(data)) {
      var all=modules==null?new ArrayList<RoadModule>():new ArrayList<>(modules);
      var current=all.stream().filter(m->m.type().equals("tunnel")).findFirst().orElse(null);
      if(current==null&&!data.getBoolean("replaceAttachments"))
        current=input.modules().values().stream().filter(m->m.type().equals("tunnel")
            &&m.roads().contains(updated.id())).findFirst().orElse(null);
      RoadServer.require(current==null||TunnelProfile.retained(current),"Use Wall Retained for an open cut.");
      var retaining=RoadVegetation.retaining(p,data,updated,current);
      all.removeIf(m->m.type().equals("tunnel"));
      all.add(retaining);
      if(modules==null)
        input.modules().values().stream().filter(m->m.type().equals("overpass")&&m.roads().contains(updated.id()))
            .forEach(all::add);
      modules=List.copyOf(all);
    }
    return new Parsed(
        op,
        updated,
        connections,
        data.getBoolean("autoCrossings"),
        modules,
        null,
        null,
        0,
        p.getUUID(),
        p.hasPermissions(2),
        request.origin,
        data.getBoolean("replaceAttachments"),
        data.copy());
  }

  private static Parsed appearance(Request request, GeometryState.Input input,
      String op, CompoundTag data) {
    var p = request.player;
    var old = input.roads().get(data.getUUID("id"));
    RoadServer.require(old != null, "Road no longer exists.");
    RoadServer.authorize(p, old);
    RoadServer.require(
        old.revision() == data.getLong("revision"),
        "Road changed. Select it again before painting.");
    var paint =
        (op.equals("PAINT") || op.equals("APPEARANCE"))
            ? RoadCodec.paint(data.getCompound("paint"))
            : old.paint();
    List<RoadModule> decor = null;
    if (op.equals("ATTACHMENTS") || op.equals("APPEARANCE")) {
      var requested = new ArrayList<RoadModule>();
      for (var tag : data.getList("decorations", 10))
        requested.add(RoadCodec.module((CompoundTag) tag));
      var reserved = new HashSet<>(input.roads().keySet());
      reserved.addAll(input.junctions().keySet());
      input.roads().keySet().forEach(id -> reserved.add(RoadModule.identity(id, "paint-layer")));
      decor = RoadAttachments.validate(old.id(), requested, input.modules(), reserved);
      for (var m : decor)
        RoadAttachments.validateWorld(
            m, old, p.serverLevel().getMinBuildHeight(), p.serverLevel().getMaxBuildHeight());
    } else if (op.equals("DECOR")) {
      var tags = data.getList("decorations", 10);
      RoadServer.require(tags.size() <= 64, "At most 64 decoration sections per road.");
      decor = new ArrayList<>();
      var ids = new HashSet<UUID>();
      var reserved = new HashSet<>(input.roads().keySet());
      reserved.addAll(input.junctions().keySet());
      input.roads().keySet().forEach(id -> reserved.add(RoadModule.identity(id, "paint-layer")));
      for (var tag : tags) {
        var module = RoadCodec.module((CompoundTag) tag);
        module.validate();
        RoadServer.require(
            module.decorative()
                && module.roads().equals(List.of(old.id()))
                && module.piers().isEmpty()
                && ids.add(module.id()),
            "Invalid decoration attachment or duplicate identity.");
        RoadServer.require(
            !reserved.contains(module.id()),
            "Decoration identity conflicts with a road or junction.");
        var existing = input.modules().get(module.id());
        RoadServer.require(
            existing == null || existing.decorative() && existing.roads().equals(module.roads()),
            "Decoration identity already belongs to another module.");
        decor.add(module);
      }
      decor = List.copyOf(decor);
    }
    for (var stencil : paint.stencils())
      RoadServer.require(
          stencil.lane() < old.settings().maxLanes() && stencil.segment() < old.segments(),
          "Paint references a missing lane or segment.");
    var updated =
        new RoadSpline(
            old.id(),
            old.owner(),
            old.revision() + 1,
            old.points(),
            old.settings(),
            old.junctions(),
            paint,
            old.oneWayDirection());
    return new Parsed(
        op,
        updated,
        List.of(),
        false,
        decor,
        null,
        null,
        0,
        p.getUUID(),
        p.hasPermissions(2),
        request.origin,
        data.getBoolean("replaceAttachments"),
        data.copy());
  }
  private static Parsed parking(Request request, GeometryState.Input input) {
    var p = request.player;
    var data = request.data;
    String op = data.getString("op");
    var a = ParkingAnchors.resolve(p, data.getCompound("frontA"));
    var b = ParkingAnchors.resolve(p, data.getCompound("frontB"));
    RoadServer.require(
        Math.min(
                a.point().position().distance(RoadServer.playerPos(p)),
                b.point().position().distance(RoadServer.playerPos(p)))
            < 128,
        "Stand near either frontage anchor.");
    var plan = ParkingPlan.command(data, p.getUUID(), a.point(), b.point());
    for (var c :
        List.of(
            a.point().position(),
            b.point().position(),
            a.point().position().add(plan.back().mul(plan.spec().depth())),
            b.point().position().add(plan.back().mul(plan.spec().depth()))))
      RoadServer.require(
          p.serverLevel()
                  .getWorldBorder()
                  .isWithinBounds(net.minecraft.core.BlockPos.containing(c.x(), c.y(), c.z()))
              && c.y() >= p.serverLevel().getMinBuildHeight()
              && c.y() < p.serverLevel().getMaxBuildHeight(),
          "Parking footprint is outside world bounds.");
    RoadServer.require(
        !input.junctions().containsKey(plan.id()) && !input.modules().containsKey(plan.id()),
        "Parking identity conflicts with existing data.");
    var previous = input.roads().get(plan.id());
    var module = input.modules().get(RoadModule.identity(plan.id(), "parking"));
    if (op.equals("PARKING_CREATE"))
      RoadServer.require(previous == null && module == null, "Parking identity already exists.");
    else {
      RoadServer.require(
          previous != null && module != null && module.type().equals("parking"),
          "Parking lot disappeared.");
      RoadServer.authorize(p, previous);
      RoadServer.require(
          previous.revision() == data.getLong("revision")
              && RoadCodec.module(module).equals(data.getCompound("expectedModule")),
          "Parking lot changed. Reopen it.");
      RoadServer.require(
          module.parameters().get("anchorA").equals(a.id().toString())
              && module.parameters().get("anchorB").equals(b.id().toString()),
          "Parking frontage cannot change.");
      for (UUID id : ParkingGeneration.roads(input, plan.id()))
        RoadServer.authorize(p, input.roads().get(id));
      ParkingGeneration.validateUpdate(input, plan);
    }
    RoadServer.require(
        input.modules().values().stream()
            .noneMatch(
                m ->
                    m.type().equals("parking")
                        && !ParkingPlan.lotId(m).equals(plan.id())
                        && (m.parameters().containsValue(a.id().toString())
                            || m.parameters().containsValue(b.id().toString()))),
        "A frontage anchor already belongs to another lot.");
    var extras = data.copy();
    plan.write(extras);
    return new Parsed(
        op,
        plan.road(0, 0),
        List.of(),
        false,
        List.of(),
        null,
        null,
        0,
        p.getUUID(),
        p.hasPermissions(2),
        request.origin,
        false,
        extras);
  }

  private static dev.jonny.createroads.anchor.RoadAnchorBlockEntity parkingAnchor(
      ServerPlayer p, CompoundTag tag) {
    var pos = net.minecraft.core.BlockPos.of(tag.getLong("pos"));
    RoadServer.require(
        p.serverLevel().hasChunkAt(pos)
            && p.serverLevel().getBlockState(pos).is(CreateRoads.PARKING_ANCHOR.get()),
        "Parking frontage anchor was removed.");
    var be = p.serverLevel().getBlockEntity(pos);
    RoadServer.require(
        be instanceof dev.jonny.createroads.anchor.RoadAnchorBlockEntity,
        "Invalid parking anchor.");
    var a = (dev.jonny.createroads.anchor.RoadAnchorBlockEntity) be;
    RoadServer.require(
        a.id().equals(tag.getUUID("id")) && (a.owner().equals(p.getUUID()) || p.hasPermissions(2)),
        "Parking anchor identity or ownership changed.");
    RoadServer.require(
        a.point().position().distance(RoadServer.playerPos(p)) < 128,
        "Parking anchor is too far away.");
    return a;
  }

  private static Computed compute(
      GeometryState.Base base, Parsed request, List<UUID> todo, long parkingCursor) {
    long began = System.nanoTime();
    var before = base.input();
    if (request.toolPlan != null)
      return new Computed(
          GeometryState.build(base, request.toolPlan.operation().apply(before)), null, 0);
    var roads = new LinkedHashMap<>(before.roads());
    var junctions = new LinkedHashMap<>(before.junctions());
    var modules = new LinkedHashMap<>(before.modules());
    List<UUID> remaining = null;
    int converted = 0;
    if (request.extras.getInt("layout") == 2
        && (request.op.equals("PARKING_CREATE") || request.op.equals("PARKING_UPDATE"))) {
      var plan =
          ParkingPlan.command(
              request.extras,
              request.owner,
              ParkingPlan.point(request.extras.getCompound("aPoint")),
              ParkingPlan.point(request.extras.getCompound("bPoint")));
      var batch = ParkingGeneration.step(before, plan, parkingCursor, 8);
      return new Computed(
          GeometryState.build(base, batch.input()),
          null,
          (int) (batch.next() - parkingCursor),
          batch.next(),
          batch.total());
    }
    if (request.op.equals("PARKING_CREATE") || request.op.equals("PARKING_UPDATE")) {
      roads.put(request.updated.id(), request.updated);
      request.modules.forEach(m -> modules.put(m.id(), m));
      return new Computed(
          GeometryState.build(base, new GeometryState.Input(roads, junctions, modules)), null, 0);
    }
    if (request.op.equals("CONVERT_ANCHORS")) {
      var convertedInput =
          dev.jonny.createroads.anchor.AnchorConversion.convert(before, request.deleted);
      return new Computed(GeometryState.build(base, convertedInput), null, 0);
    }
    if (request.op.equals("JUNCTION_MARKINGS")) {
      var updated = RoadCodec.junction(request.extras.getCompound("junction"));
      junctions.put(updated.id(), updated);
    } else if (request.op.equals("BULK_TRAFFIC")) {
      if (todo == null)
        todo =
            before.roads().values().stream()
                .filter(
                    r ->
                        (r.owner().equals(request.owner) || request.operator)
                            && r.settings().trafficSide() != request.side)
                .filter(
                    r ->
                        r.nearest(request.origin, base.connections().samples(r)).distance()
                            <= request.radius)
                .map(RoadSpline::id)
                .sorted()
                .toList();
      int count = Math.min(8, todo.size());
      remaining = List.copyOf(todo.subList(count, todo.size()));
      for (UUID id : todo.subList(0, count)) {
        var road = roads.get(id);
        if (road == null || road.settings().trafficSide() == request.side) continue;
        if (!road.owner().equals(request.owner) && !request.operator) continue;
        roads.put(
            id,
            new RoadSpline(
                id,
                road.owner(),
                road.revision() + 1,
                road.points(),
                road.settings().withTrafficSide(request.side),
                road.junctions(),
                road.paint(),
                road.oneWayDirection()));
        converted++;
      }
    } else if ((request.op.equals("PAINT") || request.op.equals("APPEARANCE"))
        || request.op.equals("DECOR")
        || request.op.equals("ATTACHMENTS")) {
      RoadServer.require(
          request
                  .updated
                  .nearest(request.origin, base.connections().samples(request.updated))
                  .distance()
              < 128,
          "Road is too far away.");
      var previous = roads.get(request.updated.id());
      if (request.op.equals("DECOR")
          || request.op.equals("ATTACHMENTS")
          || request.op.equals("APPEARANCE")) {
        var path = new RoadPath(request.updated);
        for (var m : request.modules)
          RoadServer.require(
              (m.to() - m.from()) * path.length >= .25,
              "Decoration sections must be at least 0.25 blocks long.");
        modules
            .values()
            .removeIf(
                m ->
                    ((request.op.equals("ATTACHMENTS") || request.op.equals("APPEARANCE"))
                            ? m.attachment()
                            : m.decorative())
                        && m.roads().contains(previous.id()));
        request.modules.forEach(m -> modules.put(m.id(), m));
      }
      roads.put(request.updated.id(), request.updated);
    } else if (request.op.equals("RAMP_UPDATE")) {
      var child = request.updated;
      var link = request.connections.getFirst();
      var parent = roads.get(link.road());
      var node = child.points().getFirst().position();
      UUID jid = child.junctions().getFirst();
      var old = junctions.get(jid);
      var next =
          new RoadJunction(
              jid,
              node,
              List.of(
                  new RoadJunction.Attachment(
                      parent.id(),
                      link.segment(),
                      link.t(),
                      parent.at(link.segment(), link.t()).sub(node),
                      link.lane()),
                  new RoadJunction.Attachment(child.id(), 0, 0)),
              "RAMP",
              old.turningRestrictions(),
              old.signalMetadata());
      junctions.put(jid, next);
      roads.put(child.id(), child);
      roads.put(
          parent.id(),
          new RoadSpline(
              parent.id(),
              parent.owner(),
              parent.revision() + 1,
              parent.points(),
              parent.settings(),
              parent.junctions(),
              parent.paint(),
              parent.oneWayDirection()));
      request.modules.forEach(m -> modules.put(m.id(), m));
    } else if (request.op.equals("DELETE")) {
      var road = roads.get(request.deleted);
      RoadServer.require(
          road.nearest(request.origin, base.connections().samples(road)).distance() < 128,
          "Road is too far away.");
      return new Computed(
          GeometryState.build(
              base,
              NetworkOperations.delete(
                  before, ParkingGeneration.expandDeletion(before, Set.of(road.id())))),
          null,
          0);
    } else {
      var old = roads.get(request.updated.id());
      var crossings =
          request.crossings && (old == null || !old.points().equals(request.updated.points()))
              ? base.connections().crossings(request.updated, request.updated.id())
              : List.<RoadCrossings.Crossing>of();
      var plan =
          RoadConnections.plan(
              request.updated, old, roads, junctions.values(), request.connections, crossings);
      for (var road : plan.roads().values()) {
        var existing = before.roads().get(road.id());
        RoadServer.require(
            existing == null || existing.owner().equals(request.owner) || request.operator,
            "Another owner must approve this connection.");
      }
      roads.putAll(plan.roads());
      plan.removedJunctions().forEach(junctions::remove);
      boolean ramp =
          request.modules != null
              && request.modules.stream().anyMatch(m -> m.type().equals("ramp"));
      plan.junctions()
          .forEach(
              j ->
                  junctions.put(
                      j.id(),
                      ramp
                          ? new RoadJunction(
                              j.id(),
                              j.position(),
                              j.attachments(),
                              "RAMP",
                              j.turningRestrictions(),
                              j.signalMetadata())
                          : j));
      if (request.modules != null) {
        modules
            .values()
            .removeIf(
                m ->
                    (request.replaceAttachments
                            ? m.attachment()
                            : Set.of("tunnel", "overpass").contains(m.type()))
                        && m.roads().contains(request.updated.id()));
        request.modules.forEach(m -> modules.put(m.id(), m));
      }
    }
    var input = new GeometryState.Input(roads, junctions, modules);
    var ready = GeometryState.build(base, input);
    CreateRoads.LOGGER.debug(
        "Prepared {} road edit in {} ms on {}",
        request.op,
        (System.nanoTime() - began) / 1_000_000d,
        Thread.currentThread().getName());
    return new Computed(ready, remaining, converted);
  }

  private static void start(Job job, ServerLevel level) {
    var net = RoadNetwork.get(level);
    job.base = net.capture();
    job.epoch = net.epoch();
    Parsed parsed = job.parking == null ? parse(job.request, job.base.input()) : job.parking;
    if (parsed.extras.getInt("layout") == 2
        && parsed.op.startsWith("PARKING_")
        && job.parking == null) {
      job.parking = parsed;
      job.parkingJournal = new ParkingJournal();
      job.parkingDimension = level.dimension().location().toString();
    }
    List<UUID> remaining = job.remaining;
    var captured = job.base;
    long cursor = job.parkingCursor;
    job.future = GeometryWorkers.SERVER.submit(() -> compute(captured, parsed, remaining, cursor));
    progress(
        job.request,
        job.completed == 0
            ? "Preparing road geometry…"
            : job.parking != null
                ? "Parking generation: " + job.parkingCursor + " pieces complete…"
                : "Converting nearby roads: " + job.completed + " done…");
  }

  private static boolean xzOverlap(RoadSpline a, RoadSpline b) {
    double ax = Double.POSITIVE_INFINITY,
        az = ax,
        bx = ax,
        bz = ax,
        xx = -ax,
        xz = -ax,
        yx = -ax,
        yz = -ax;
    for (var p : a.points()) {
      ax = Math.min(ax, p.position().x());
      az = Math.min(az, p.position().z());
      xx = Math.max(xx, p.position().x());
      xz = Math.max(xz, p.position().z());
    }
    for (var p : b.points()) {
      bx = Math.min(bx, p.position().x());
      bz = Math.min(bz, p.position().z());
      yx = Math.max(yx, p.position().x());
      yz = Math.max(yz, p.position().z());
    }
    double pad = a.settings().width() + b.settings().width() + 128;
    return ax <= yx + pad && xx + pad >= bx && az <= yz + pad && xz + pad >= bz;
  }

  private static boolean supportRoadChanged(RoadSpline a, RoadSpline b) {
    return b == null
        || !a.points().equals(b.points())
        || !a.settings().sameDimensions(b.settings())
        || !a.junctions().equals(b.junctions());
  }

  private static void beginSupports(Job job) {
    var ready = job.computed.ready;
    var before = job.base.input();
    if (ready.physicalUnchanged()) {
      job.finalPass = true;
      return;
    }
    List<RoadSpline> changed = new ArrayList<>();
    for (var r : before.roads().values())
      if (supportRoadChanged(r, ready.input().roads().get(r.id()))) changed.add(r);
    for (var r : ready.input().roads().values())
      if (supportRoadChanged(r, before.roads().get(r.id()))) changed.add(r);
    // A changed tunnel shell can obstruct existing piers even when the center spline is unchanged.
    // Lighting-only edits do not trigger terrain/support queries.
    var structural = new ArrayList<>(before.modules().values());
    structural.addAll(ready.input().modules().values());
    for (var m : structural) {
      if (!Set.of("tunnel", "overpass").contains(m.type())) continue;
      if (Objects.equals(before.modules().get(m.id()), ready.input().modules().get(m.id())))
        continue;
      var road = ready.input().roads().get(m.roads().getFirst());
      if (road != null) changed.add(road);
    }
    job.supportView = new RoadNetwork();
    job.supportView.install(ready);
    job.supportModules = new LinkedHashMap<>(ready.input().modules());
    job.supports =
        ready.input().modules().values().stream()
            .filter(m -> m.type().equals("overpass"))
            .filter(
                m -> {
                  var r = ready.input().roads().get(m.roads().getFirst());
                  return r != null
                      && (!m.equals(before.modules().get(m.id()))
                          || changed.stream().anyMatch(c -> xzOverlap(c, r)));
                })
            .toList()
            .iterator();
  }

  @SubscribeEvent
  public static void tick(ServerTickEvent.Post event) {
    for (var level : event.getServer().getAllLevels()) {
      State state = STATES.get(level);
      if (state == null) continue;
      if (state.active == null && !state.waiting.isEmpty())
        state.active = new Job(state.waiting.removeFirst());
      Job job = state.active;
      if (job == null) continue;
      try {
        RoadServer.require(
            !job.request.player.isRemoved() && job.request.player.level() == level,
            "Road operation canceled after leaving the dimension.");
        if (job.future == null) {
          start(job, level);
          continue;
        }
        if (!job.future.isDone()) continue;
        if (job.computed == null) job.computed = job.future.get();
        var net = RoadNetwork.get(level);
        if (net.epoch() != job.epoch) {
          RoadServer.require(++job.retries <= 3, "Road network changed repeatedly; try again.");
          job.future = null;
          job.computed = null;
          job.supports = null;
          job.supportTask = null;
          job.finalPass = false;
          continue;
        }
        // Revalidate ownership, held tool, revision, dimension and editing range at commit.
        Parsed check;
        if (job.parking != null) {
          RoadServer.require(job.request.player.isCreative(), "Creative mode is required.");
          ParkingAnchors.resolve(job.request.player, job.request.data.getCompound("frontA"));
          ParkingAnchors.resolve(job.request.player, job.request.data.getCompound("frontB"));
          check = job.parking;
        } else check = parse(job.request, job.base.input());
        if (!job.finalPass && job.supports == null) beginSupports(job);
        if (!job.finalPass) {
          if (job.supportTask == null && job.supports.hasNext()) {
            var m = job.supports.next();
            var r = job.computed.ready.input().roads().get(m.roads().getFirst());
            job.supportTask = new ModuleSupportPlanner.Task(m, r, job.supportView);
            job.supportTaskId = m.id();
          }
          if (job.supportTask != null) {
            if (!job.supportTask.step(level, ModuleSupportPlanner.COLUMNS_PER_TICK)) continue;
            job.supportModules.put(job.supportTaskId, job.supportTask.result());
            job.supportTask = null;
            if (job.supports.hasNext()) continue;
          }
          job.finalPass = true;
          if (!job.supportModules.equals(job.computed.ready.input().modules())) {
            var first = job.computed;
            var r = first.ready;
            var next =
                new GeometryState.Input(
                    r.input().roads(), r.input().junctions(), job.supportModules);
            var base =
                new GeometryState.Base(
                    r.input(), r.geometry(), r.modules(), r.collisions(), r.connections());
            job.future =
                GeometryWorkers.SERVER.submit(
                    () ->
                        new Computed(
                            GeometryState.build(base, next),
                            first.remaining,
                            first.converted,
                            first.next,
                            first.total));
            job.computed = null;
            continue;
          }
        }
        for (var r : job.computed.ready.input().roads().values()) {
          var old = job.base.input().roads().get(r.id());
          if (old != null && !old.equals(r) && !check.op.equals("DELETE"))
            RoadServer.authorize(job.request.player, old);
        }
        long commitStart = System.nanoTime();
        var before = job.base.input();
        dev.jonny.createroads.anchor.PlotClaims.verify(job.request.player,job.base,job.computed.ready);
        var terrain=job.parking==null||job.parkingCursor==0
            ? RoadVegetation.committed(job.request.player,job.request.data)
            : dev.jonny.createroads.anchor.TerrainDelta.EMPTY;
        net.install(job.computed.ready);
        if (job.parking != null) job.parkingJournal.committed(before, job.computed.ready.input());
        if (job.parking == null)
          ToolEdits.committed(
              job.request.player,
              job.request.data,
              before,
              job.computed.ready.input(),
              job.request.paintTool,terrain);
        else job.parkingJournal.terrain(terrain);
        broadcastDiff(level, before, job.computed.ready.input());
        CreateRoads.LOGGER.debug(
            "Committed road edit in {} ms", (System.nanoTime() - commitStart) / 1_000_000d);
        job.completed += job.computed.converted;
        job.remaining = job.computed.remaining;
        job.parkingCursor = job.computed.next;
        boolean parkingMore = job.parking != null && job.computed.next < job.computed.total;
        if (parkingMore || job.remaining != null && !job.remaining.isEmpty()) {
          progress(
              job.request,
              parkingMore
                  ? "Parking: "
                      + job.computed.next
                      + " / "
                      + job.computed.total
                      + " pieces (Cancel keeps completed pieces)."
                  : "Traffic conversion: "
                      + job.completed
                      + " / "
                      + (job.completed + job.remaining.size())
                      + " splines.");
          job.future = null;
          job.computed = null;
          job.supports = null;
          job.supportTask = null;
          job.finalPass = false;
          job.retries = 0;
        } else {
          finishParking(job);
          reply(
              job.request,
              true,
              check.op.equals("BULK_TRAFFIC")
                  ? "Traffic conversion complete: " + job.completed + " spline(s)."
                  : job.parking != null
                      ? "Parking lot complete: " + job.parkingCursor + " pieces."
                      : "Road operation complete.");
          state.active = null;
        }
      } catch (RejectedExecutionException busy) {
        job.future = null;
        job.computed = null;
        job.supports = null;
        job.finalPass = false;
      } catch (Exception error) {
        Throwable cause = error instanceof ExecutionException ? error.getCause() : error;
        if (!(cause instanceof IllegalArgumentException))
          CreateRoads.LOGGER.error("Queued road edit failed", cause);
        reply(
            job.request,
            false,
            cause.getMessage() == null ? "Road operation failed." : cause.getMessage());
        if (job.future != null) job.future.cancel(true);
        finishParking(job);
        state.active = null;
      }
    }
  }

  private static List<Request> requests(ServerPlayer p) {
    List<Request> all = new ArrayList<>();
    for (var state : STATES.values()) {
      if (state.active != null && state.active.request.player == p) all.add(state.active.request);
      state.waiting.stream().filter(r -> r.player == p).forEach(all::add);
    }
    return all;
  }

  private static void reply(Request request, boolean ok, String text) {
    if (!ok)
      CreateRoads.LOGGER.debug(
          "Road operation {} / {} rejected: {}",
          request.data.getString("op"),
          request.data.getString("action"),
          text);
    var tag = RoadServer.message(request.player, "jobResult");
    tag.putString("op", request.data.getString("op"));
    if (request.data.hasUUID("requestId"))
      tag.putUUID("requestId", request.data.getUUID("requestId"));
    tag.putBoolean("ok", ok);
    tag.putString("message", text);
    RoadServer.send(request.player, tag);
  }

  private static void progress(Request request, String text) {
    var tag = RoadServer.message(request.player, "jobProgress");
    tag.putString("op", request.data.getString("op"));
    if (request.data.hasUUID("requestId"))
      tag.putUUID("requestId", request.data.getUUID("requestId"));
    tag.putString("message", text);
    RoadServer.send(request.player, tag);
  }

  public static void status(ServerPlayer p) {
    requests(p)
        .forEach(
            r ->
                progress(
                    r,
                    r.data.getString("op").equals("BULK_TRAFFIC")
                        ? "Traffic conversion continues in background…"
                        : r.data.getInt("layout") == 2
                            ? "Parking generation continues in background…"
                            : "Road edit queued…"));
  }

  private static void cancel(ServerPlayer p) {
    for (State state : STATES.values()) {
      for (var request : new ArrayList<>(state.waiting))
        if (request.player == p
            && (request.data.getString("op").equals("BULK_TRAFFIC")
                || request.data.getInt("layout") == 2)) {
          state.waiting.remove(request);
          reply(request, true, "Traffic conversion canceled.");
        }
      if (state.active != null
          && state.active.request.player == p
          && (state.active.request.data.getString("op").equals("BULK_TRAFFIC")
              || state.active.request.data.getInt("layout") == 2)) {
        var job = state.active;
        if (job.future != null) job.future.cancel(true);
        finishParking(job);
        state.active = null;
        reply(
            job.request,
            true,
            "Canceled; " + job.completed + " completed pieces kept (Undo available).");
      }
    }
  }

  private static void finishParking(Job job) {
    if (job.parkingJournal == null) return;
    ToolEdits.parkingCommitted(
        job.request.player,
        job.parkingDimension,
        job.parkingJournal.before(),
        job.parkingJournal.after(),job.parkingJournal.terrain());
    job.parkingJournal = null;
  }

  private static CompoundTag change(String type) {
    var t = new CompoundTag();
    t.putString("type", type);
    return t;
  }

  public static void broadcastDiff(
      ServerLevel level, GeometryState.Input before, GeometryState.Input after) {
    ListTag changes = new ListTag();
    before.roads().keySet().stream()
        .filter(id -> !after.roads().containsKey(id))
        .forEach(
            id -> {
              var t = change("remove");
              t.putUUID("id", id);
              changes.add(t);
            });
    after.roads().values().stream()
        .filter(r -> !r.equals(before.roads().get(r.id())))
        .forEach(
            r -> {
              var t = change("road");
              t.put("road", RoadCodec.road(r));
              changes.add(t);
            });
    before.junctions().keySet().stream()
        .filter(id -> !after.junctions().containsKey(id))
        .forEach(
            id -> {
              var t = change("removeJunction");
              t.putUUID("id", id);
              changes.add(t);
            });
    after.junctions().values().stream()
        .filter(j -> !j.equals(before.junctions().get(j.id())))
        .forEach(
            j -> {
              var t = change("junction");
              t.put("junction", RoadCodec.junction(j));
              changes.add(t);
            });
    before.modules().keySet().stream()
        .filter(id -> !after.modules().containsKey(id))
        .forEach(
            id -> {
              var t = change("removeModule");
              t.putUUID("id", id);
              changes.add(t);
            });
    after.modules().values().stream()
        .filter(m -> !m.equals(before.modules().get(m.id())))
        .forEach(
            m -> {
              var t = change("module");
              t.put("module", RoadCodec.module(m));
              changes.add(t);
            });
    for (int offset = 0; offset < changes.size(); offset += 16) {
      ListTag part = new ListTag();
      for (int i = offset; i < Math.min(offset + 16, changes.size()); i++) part.add(changes.get(i));
      var tag = change("batch");
      tag.putString("dimension", level.dimension().location().toString());
      tag.put("changes", part);
      for (var p : level.getServer().getPlayerList().getPlayers())
        if (p.level() == level) RoadServer.send(p, tag);
    }
  }

  @SubscribeEvent
  public static void stopped(ServerStoppedEvent event) {
    ToolEdits.clear();
    STATES
        .entrySet()
        .removeIf(
            e -> {
              if (e.getKey().getServer() != event.getServer()) return false;
              if (e.getValue().active != null && e.getValue().active.future != null)
                e.getValue().active.future.cancel(true);
              return true;
            });
  }
}
