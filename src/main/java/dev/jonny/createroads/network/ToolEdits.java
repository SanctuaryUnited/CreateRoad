package dev.jonny.createroads.network;

import dev.jonny.createroads.*;
import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;

/** Validated four-tool transactions use the same bounded geometry worker and atomic publication. */
public final class ToolEdits {
  public record Plan(UnaryOperator<GeometryState.Input> operation) {}

  private static final Map<ServerPlayer, Map<String, NetworkHistory>> HISTORY = new WeakHashMap<>();

  private record AxeStep(
      GeometryState.Input before,
      GeometryState.Input after,
      UUID anchor,
      V3 position,
      double oldYaw,
      double newYaw,
      AnchorTilt oldTilt,
      AnchorTilt newTilt) {}

  private record AnchorTilt(int pitch, int roll) {}

  private static final class AxeJournal {
    final Deque<AxeStep> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
  }

  private static final Map<ServerPlayer, Map<String, AxeJournal>> AXES = new WeakHashMap<>();

  private static AxeJournal axeJournal(ServerPlayer p) {
    return AXES.computeIfAbsent(p, k -> new HashMap<>())
        .computeIfAbsent(p.level().dimension().location().toString(), k -> new AxeJournal());
  }

  private static AxeStep axeStep(ServerPlayer p, boolean undo) {
    var step = (undo ? axeJournal(p).undo : axeJournal(p).redo).peekLast();
    RoadServer.require(step != null, undo ? "Nothing to undo." : "Nothing to redo.");
    return step;
  }

  private static void marker(ServerPlayer p, UUID id, V3 v, double yaw, AnchorTilt tilt) {
    if (p.serverLevel().getBlockEntity(BlockPos.containing(v.x(), v.y(), v.z()))
            instanceof RoadAnchorBlockEntity marker
        && marker.id().equals(id)) {
      if (tilt == null) marker.rotate(yaw);
      else marker.angles(yaw,tilt.pitch,tilt.roll);
    }
  }

  private static NetworkHistory history(ServerPlayer p) {
    return history(p, p.getMainHandItem().is(CreateRoads.PAINT_BRUSH.get()));
  }

  private static NetworkHistory history(ServerPlayer p, boolean roller) {
    return HISTORY
        .computeIfAbsent(p, k -> new HashMap<>())
        .computeIfAbsent(
            p.level().dimension().location()
                + ":"
                + (roller
                    ? CreateRoads.PAINT_BRUSH.get().getDescriptionId()
                    : p.getMainHandItem().getDescriptionId()),
            k -> new NetworkHistory());
  }

  static void parkingCommitted(
      ServerPlayer p, String dimension, GeometryState.Input before, GeometryState.Input after,
      dev.jonny.createroads.anchor.TerrainDelta terrain) {
    HISTORY
        .computeIfAbsent(p, k -> new HashMap<>())
        .computeIfAbsent(
            dimension + ":" + CreateRoads.TOOL.get().getDescriptionId(), k -> new NetworkHistory())
        .record(before, after,terrain);
  }

  public static boolean supported(String op) {
    return op.equals("TOOL_EDIT");
  }

  public static Plan prepare(ServerPlayer p, CompoundTag tag, GeometryState.Input in) {
    return prepare(p, tag, in, p.getMainHandItem().is(CreateRoads.PAINT_BRUSH.get()));
  }

  static Plan prepare(ServerPlayer p, CompoundTag tag, GeometryState.Input in, boolean paintTool) {
    String action = tag.getString("action");
    boolean hammer = !paintTool && p.getMainHandItem().is(CreateRoads.TOOL.get()),
        wand = !paintTool && p.getMainHandItem().is(CreateRoads.ROAD_WAND.get()),
        axe = !paintTool && p.getMainHandItem().is(CreateRoads.ROAD_AXE.get()),
        roller = paintTool;
    boolean anchorWrench = action.equals("ROTATE_ANCHOR")
        && dev.jonny.createroads.module.DecorationEditing.wrench(p.getMainHandItem());
    RoadServer.require(hammer || wand || axe || roller || anchorWrench, "Hold a road editing tool.");
    if (action.equals("UNDO") || action.equals("REDO")) {
      if (axe) {
        boolean undo = action.equals("UNDO");
        var step = axeStep(p, undo);
        var pos = BlockPos.containing(step.position.x(), step.position.y(), step.position.z());
        var tilt = undo ? step.newTilt : step.oldTilt;
        if (p.serverLevel().getBlockEntity(pos) instanceof RoadAnchorBlockEntity marker)
          RoadServer.require(
              marker.id().equals(step.anchor)
                  && Math.abs(marker.yaw() - (undo ? step.newYaw : step.oldYaw)) < .001
                  && (tilt == null || marker.magneticPitch() == tilt.pitch && marker.magneticRoll() == tilt.roll),
              "Anchor changed since this rotation.");
        var expected = undo ? step.after : step.before;
        var target = undo ? step.before : step.after;
        var ready = NetworkHistory.replay(in, expected, target);
        validateChanges(p, in, ready);
        return new Plan(current -> NetworkHistory.replay(current, expected, target));
      }
      var stack=history(p,paintTool);
      stack.verifyClaims(p,action.equals("UNDO"));
      var ready = stack.preview(in, action.equals("UNDO"));
      validateChanges(p, in, ready, true);
      return new Plan(current -> NetworkHistory.replay(current, in, ready));
    }
    if (action.equals("DECORATE_NETWORK")) {
      RoadServer.require(roller, "Use the Paint Roller for decorations.");
      var tags = tag.getList("edits", 10);
      RoadServer.require(
          !tags.isEmpty() && tags.size() <= 16, "Choose 1–16 connected road sections.");
      var ids = new HashSet<UUID>();
      var plans = new ArrayList<Plan>();
      var working = in;
      for (var value : tags) {
        var child = ((CompoundTag) value).copy();
        RoadServer.require(ids.add(child.getUUID("id")), "A decoration route repeats a road.");
        child.putString("action", "DECORATE");
        var plan = prepare(p, child, working, paintTool);
        working = plan.operation().apply(working);
        plans.add(plan);
      }
      if (ids.size() > 1) {
        var connected = new HashSet<UUID>();
        connected.add(ids.iterator().next());
        boolean more = true;
        while (more) {
          more = false;
          for (var j : in.junctions().values()) {
            var attached =
                j.attachments().stream()
                    .map(RoadJunction.Attachment::road)
                    .filter(ids::contains)
                    .toList();
            if (attached.stream().anyMatch(connected::contains)) more |= connected.addAll(attached);
          }
        }
        RoadServer.require(
            connected.containsAll(ids), "Decoration routes must use connected roads.");
      }
      return new Plan(
          current -> {
            for (var plan : plans) current = plan.operation().apply(current);
            return current;
          });
    }
    if (action.equals("DECORATE")) {
      RoadServer.require(roller, "Use the Paint Roller for decorations.");
      UUID id = tag.getUUID("id");
      var road = in.roads().get(id);
      RoadServer.require(road != null, "Road disappeared. Select it again.");
      RoadServer.authorize(p, road);
      RoadServer.require(
          road.revision() == tag.getLong("revision"), "Road changed. Reopen the Paint Roller.");
      var path = new RoadPath(road);
      RoadServer.require(
          path.closest(RoadServer.playerPos(p)).position().distance(RoadServer.playerPos(p)) < 128,
          "Selected road is too far away.");
      var requested = new ArrayList<RoadModule>();
      var tags = tag.getList("decorations", 10);
      RoadServer.require(tags.size() <= 72, "At most 72 attachments per road.");
      for (var value : tags) requested.add(RoadCodec.module((CompoundTag) value));
      var reserved = new HashSet<>(in.roads().keySet());
      reserved.addAll(in.junctions().keySet());
      in.roads().keySet().forEach(r -> reserved.add(RoadModule.identity(r, "paint-layer")));
      var validated = RoadAttachments.validate(id, requested, in.modules(), reserved);
      for (var m : validated) {
        RoadServer.require(
            (m.to() - m.from()) * path.length >= .25,
            "Sections must be at least 0.25 blocks long.");
        RoadAttachments.validateWorld(
            m, road, p.serverLevel().getMinBuildHeight(), p.serverLevel().getMaxBuildHeight());
      }
      var paint = tag.contains("paint") ? RoadCodec.paint(tag.getCompound("paint")) : road.paint();
      paint.artwork().fits(road.settings().maxLanes());
      for (var d : paint.artwork().decals())
        if (!d.allowClipping())
          RoadServer.require(
              dev.jonny.createroads.paint.DecalPlacement.invalid(road, d).isBlank(),
              "A staged sticker falls outside its lane.");
      return new Plan(
          current -> {
            var existing = current.roads().get(id);
            RoadServer.require(
                existing != null && existing.revision() == road.revision(),
                "Decoration target changed.");
            var roads = new LinkedHashMap<>(current.roads());
            roads.put(
                id,
                new RoadSpline(
                    id,
                    existing.owner(),
                    existing.revision() + 1,
                    existing.points(),
                    existing.settings(),
                    existing.junctions(),
                    paint,
                    existing.oneWayDirection()));
            var modules = new LinkedHashMap<>(current.modules());
            modules.values().removeIf(m -> m.attachment() && m.roads().contains(id));
            validated.forEach(m -> modules.put(m.id(), m));
            return new GeometryState.Input(roads, current.junctions(), modules);
          });
    }
    if (action.equals("PAINT")) {
      RoadServer.require(roller, "Use the Paint Roller for pavement appearance.");
      UUID id = tag.getUUID("id");
      var road = in.roads().get(id);
      RoadServer.require(road != null, "Road disappeared. Select it again.");
      RoadServer.authorize(p, road);
      RoadServer.require(
          road.revision() == tag.getLong("revision"), "Road changed. Reopen the Paint Roller.");
      RoadServer.require(
          new RoadPath(road)
                  .closest(RoadServer.playerPos(p))
                  .position()
                  .distance(RoadServer.playerPos(p))
              < 128,
          "Selected paint is too far away.");
      var paint = RoadCodec.paint(tag.getCompound("paint"));
      paint.artwork().fits(road.settings().maxLanes());
      for (var d : paint.artwork().decals())
        if (!d.allowClipping()) {
          String problem = dev.jonny.createroads.paint.DecalPlacement.invalid(road, d);
          RoadServer.require(problem.isBlank(), problem);
        }
      return new Plan(
          current -> {
            var existing = current.roads().get(id);
            RoadServer.require(
                existing != null && existing.revision() == road.revision(),
                "Paint target changed.");
            var roads = new LinkedHashMap<>(current.roads());
            roads.put(
                id,
                new RoadSpline(
                    existing.id(),
                    existing.owner(),
                    existing.revision() + 1,
                    existing.points(),
                    existing.settings(),
                    existing.junctions(),
                    paint,
                    existing.oneWayDirection()));
            return new GeometryState.Input(roads, current.junctions(), current.modules());
          });
    }
    if (action.equals("ROTATE_ANCHOR")) {
      boolean wrench = dev.jonny.createroads.module.DecorationEditing.wrench(p.getMainHandItem());
      RoadServer.require(axe || wrench, "Use the Road Axe or a wrench for anchor rotation.");
      RoadServer.require(!axe || !tag.contains("pitch"), "Use a wrench for anchor tilt.");
      V3 at = RoadCodec.vector(tag.getCompound("position"));
      AnchorTilt tilt = null;
      if (wrench && !axe) {
        var position = BlockPos.containing(at.x(),at.y(),at.z());
        RoadServer.require(at.finite() && p.getEyePosition().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(position)) < 9
            && p.serverLevel().mayInteract(p,position)
            && p.serverLevel().getBlockEntity(position) instanceof RoadAnchorBlockEntity,
            "Choose a nearby anchor.");
        var marker = (RoadAnchorBlockEntity) p.serverLevel().getBlockEntity(position);
        RoadServer.require(marker.id().equals(tag.getUUID("anchor"))
            && (marker.owner().equals(p.getUUID()) || p.hasPermissions(2))
            && !dev.jonny.createroads.magnetic.MagneticAnchorBlock.magnetic(marker.getBlockState())
            && dev.jonny.createroads.magnetic.MagneticNetwork.armsAt(p.serverLevel(),position) == 0
            && marker.magneticPitch() == tag.getInt("expectedPitch")
            && marker.magneticRoll() == tag.getInt("expectedRoll")
            && Math.abs(marker.yaw() - tag.getDouble("expectedYaw")) < .001,
            "The anchor changed, is shared with magnetic roads, or belongs to another player.");
        int pitch = tag.getInt("pitch"), roll = tag.getInt("roll");
        RoadServer.require(pitch >= -60 && pitch <= 60 && roll >= -15 && roll <= 15 && pitch % 15 == 0
            && roll % 15 == 0, "Conventional anchors use pitch up to 60° and roll up to 15°.");
        tilt = new AnchorTilt(pitch,roll);
      }
      UUID anchor = tag.getUUID("anchor");
      double yaw = tag.getDouble("yaw");
      RoadServer.require(Double.isFinite(yaw), "Invalid anchor yaw.");
      var selected =
          in.roads().values().stream()
              .filter(r -> r.points().stream().anyMatch(cp -> anchor.equals(cp.anchor())))
              .toList();
      RoadServer.require(
          Double.isFinite(tag.getDouble("expectedYaw"))
              && selected.stream()
                  .flatMap(r -> r.points().stream())
                  .filter(cp -> anchor.equals(cp.anchor()))
                  .allMatch(cp -> Math.abs(cp.yaw() - tag.getDouble("expectedYaw")) < .001),
          "Anchor rotation changed. Select it again.");
      for (var r : selected) {
        RoadServer.authorize(p, r);
        RoadServer.require(
            r.points().stream()
                .anyMatch(cp -> cp.position().distance(RoadServer.playerPos(p)) < 128),
            "Anchor is too far away.");
      }
      if (selected.isEmpty()) {
        var pos = RoadCodec.vector(tag.getCompound("position"));
        var block = BlockPos.containing(pos.x(), pos.y(), pos.z());
        RoadServer.require(
            pos.finite()
                && pos.distance(RoadServer.playerPos(p)) < 128
                && p.serverLevel().getBlockEntity(block) instanceof RoadAnchorBlockEntity,
            "Anchor disappeared or is too far away.");
        var marker = (RoadAnchorBlockEntity) p.serverLevel().getBlockEntity(block);
        RoadServer.require(
            marker.id().equals(anchor)
                && (marker.owner().equals(p.getUUID()) || p.hasPermissions(2))
                && Math.abs(marker.yaw() - tag.getDouble("expectedYaw")) < .001,
            "Anchor changed or belongs to another player.");
        return new Plan(current -> current);
      }
      Double grade = tilt == null || tilt.pitch == tag.getInt("expectedPitch")
          ? null : Math.tan(Math.toRadians(tilt.pitch));
      Double bank = tilt == null || tilt.roll == tag.getInt("expectedRoll") ? null : (double) tilt.roll;
      var preview = NetworkOperations.rotateAnchor(in, anchor, Snapping.yaw(yaw, 15),grade,bank);
      validateChanges(p, in, preview);
      return new Plan(
          current -> NetworkOperations.rotateAnchor(current, anchor, Snapping.yaw(yaw, 15),grade,bank));
    }
    RoadServer.require(hammer || wand, "Use the Road Hammer or Road Wand.");
    var ids = new LinkedHashSet<UUID>();
    for (Tag value : tag.getList("selection", 10)) {
      var v = (CompoundTag) value;
      UUID id = v.getUUID("id");
      var r = in.roads().get(id);
      RoadServer.require(r != null, "A selected road disappeared.");
      RoadServer.authorize(p, r);
      RoadServer.require(
          r.revision() == v.getLong("revision"), "Selection changed. Select the roads again.");
      RoadServer.require(
          r.points().stream().anyMatch(cp -> cp.position().distance(RoadServer.playerPos(p)) < 256),
          "Selection is too far away.");
      ids.add(id);
    }
    RoadServer.require(ids.size() <= 128, "Select at most 128 road sections per transaction.");
    if (action.equals("DELETE")) {
      RoadServer.require(!ids.isEmpty(), "Select a road first.");
      var expanded = dev.jonny.createroads.parking.ParkingGeneration.expandDeletion(in, ids);
      for (UUID id : expanded) RoadServer.authorize(p, in.roads().get(id));
      return new Plan(current -> NetworkOperations.delete(current, expanded));
    }
    RoadServer.require(wand, "Clipboard and group transformations require the Road Wand.");
    var translation = RoadCodec.vector(tag.getCompound("translation"));
    var origin = RoadCodec.vector(tag.getCompound("origin"));
    double yaw = tag.getDouble("yaw");
    RoadServer.require(
        translation.finite()
            && origin.finite()
            && Double.isFinite(yaw)
            && (action.equals("PASTE")
                || translation.length() <= 256 && origin.distance(RoadServer.playerPos(p)) <= 256),
        "Invalid placement or transformation.");
    if (action.equals("MOVE") || action.equals("DUPLICATE")) {
      RoadServer.require(!ids.isEmpty(), "Select roads first.");
      RoadServer.require(
          in.modules().values().stream()
              .noneMatch(
                  m -> m.type().equals("parking") && m.roads().stream().anyMatch(ids::contains)),
          "Parking frontage blocks cannot be moved/copied by the Wand yet. Edit the lot through a"
              + " frontage anchor.");
      var preview =
          NetworkOperations.transform(
              in, ids, origin, translation, yaw, action.equals("DUPLICATE"), p.getUUID());
      validateChanges(p, in, preview);
      return new Plan(
          current -> {
            var ready =
                NetworkOperations.transform(
                    current,
                    ids,
                    origin,
                    translation,
                    yaw,
                    action.equals("DUPLICATE"),
                    p.getUUID());
            return ready;
          });
    }
    if (action.equals("PASTE")) {
      var source = decode(tag.getCompound("blueprint"));
      RoadServer.require(
          source.modules().values().stream().noneMatch(m -> m.type().equals("parking")),
          "Parking frontage import is not supported yet. Place frontage anchors to build a lot.");
      RoadServer.require(
          !source.roads().isEmpty() && source.roads().size() <= 128,
          "Blueprint must contain 1–128 roads.");
      for (var r : source.roads().values())
        RoadServer.require(r.settings().valid(), "Invalid blueprint road settings.");
      var moved =
          NetworkOperations.transform(
              source, source.roads().keySet(), origin, translation, yaw, true, p.getUUID());
      var fresh =
          NetworkOperations.selection(
              moved,
              moved.roads().keySet().stream()
                  .filter(id -> !source.roads().containsKey(id))
                  .collect(java.util.stream.Collectors.toSet()));
      var ready = append(in, fresh);
      validateChanges(p, in, ready);
      return new Plan(current -> append(current, fresh));
    }
    throw new IllegalArgumentException("Unknown tool operation.");
  }

  private static void validateChanges(
      ServerPlayer p, GeometryState.Input before, GeometryState.Input after) {
    validateChanges(p, before, after, false);
  }

  private static void validateChanges(
      ServerPlayer p,
      GeometryState.Input before,
      GeometryState.Input after,
      boolean trustedHistory) {
    RoadServer.require(
        trustedHistory
            || dev.jonny.createroads.parking.ParkingGeneration.ordinaryRoadCount(after) <= 2048,
        "Dimension road limit reached.");
    for (var r : before.roads().values())
      if (!after.roads().containsKey(r.id())) RoadServer.authorize(p, r);
    for (var r : after.roads().values())
      if (!r.equals(before.roads().get(r.id()))) {
        for (var m : before.modules().values())
          if (!trustedHistory && m.type().equals("parking") && m.roads().contains(r.id())) {
            var old = before.roads().get(r.id());
            RoadServer.require(
                old != null
                    && old.points().equals(r.points())
                    && old.settings().sameDimensions(r.settings()),
                "Keep parking aisle anchors fixed; edit the lot through a frontage anchor.");
          }
        if (!trustedHistory) {
          RoadServer.validate(p, r);
          // Blueprint paste brings its own modules; hold each road to the editors' limits.
          dev.jonny.createroads.module.RoadAttachments.validateCounts(
              after.modules().values().stream()
                  .filter(m -> m.attachment() && m.roads().equals(List.of(r.id())))
                  .toList());
        } else {
          RoadServer.require(
              r.settings().valid() && r.points().size() >= 2 && r.points().size() <= 64,
              "Invalid history road.");
          for (var cp : r.points())
            RoadServer.require(
                cp.position().finite()
                    && p.serverLevel()
                        .getWorldBorder()
                        .isWithinBounds(
                            BlockPos.containing(
                                cp.position().x(), cp.position().y(), cp.position().z())),
                "History road is outside world bounds.");
          RoadServer.authorize(p, r);
        }
        if (before.roads().containsKey(r.id())) RoadServer.authorize(p, before.roads().get(r.id()));
        for (var m : after.modules().values())
          if (m.attachment() && m.roads().contains(r.id()))
            RoadAttachments.validateWorld(
                m, r, p.serverLevel().getMinBuildHeight(), p.serverLevel().getMaxBuildHeight());
      }
    for (var j : after.junctions().values())
      if (!j.equals(before.junctions().get(j.id()))) {
        RoadServer.require(
            j.position().finite() && j.attachments().size() >= 2 && j.attachments().size() <= 32,
            "Invalid blueprint intersection.");
        for (var a : j.attachments()) {
          var road = after.roads().get(a.road());
          RoadServer.require(
              road != null
                  && a.segment() >= 0
                  && a.segment() < road.segments()
                  && Double.isFinite(a.t())
                  && a.t() >= 0
                  && a.t() <= 1
                  && a.lane() < road.settings().maxLanes(),
              "Invalid blueprint attachment.");
          RoadServer.require(
              road.at(a.segment(), a.t()).distance(a.position(j)) < .03,
              "Blueprint attachment is detached from its road.");
        }
      }
    for (var m : after.modules().values())
      if (!m.equals(before.modules().get(m.id()))) {
        m.validate();
        RoadServer.require(
            m.roads().stream().allMatch(after.roads()::containsKey),
            "Blueprint contains an external module reference.");
        if (m.attachment())
          for (var id : m.roads())
            RoadAttachments.validateWorld(
                m,
                after.roads().get(id),
                p.serverLevel().getMinBuildHeight(),
                p.serverLevel().getMaxBuildHeight());
      }
  }

  private static GeometryState.Input append(GeometryState.Input a, GeometryState.Input b) {
    var roads = new LinkedHashMap<>(a.roads());
    var nodes = new LinkedHashMap<>(a.junctions());
    var modules = new LinkedHashMap<>(a.modules());
    for (UUID id : b.roads().keySet())
      if (roads.containsKey(id)) throw new IllegalArgumentException("Blueprint ID collision.");
    roads.putAll(b.roads());
    nodes.putAll(b.junctions());
    modules.putAll(b.modules());
    return new GeometryState.Input(roads, nodes, modules);
  }

  public static CompoundTag encode(GeometryState.Input in) {
    var t = new CompoundTag();
    var roads = new ListTag();
    in.roads().values().forEach(r -> roads.add(RoadCodec.road(r)));
    t.put("roads", roads);
    var nodes = new ListTag();
    in.junctions().values().forEach(j -> nodes.add(RoadCodec.junction(j)));
    t.put("junctions", nodes);
    var modules = new ListTag();
    in.modules().values().stream()
        .filter(m -> !dev.jonny.createroads.crossing.CrossingData.automatic(m))
        .forEach(m -> modules.add(RoadCodec.module(m)));
    t.put("modules", modules);
    return t;
  }

  public static GeometryState.Input decode(CompoundTag t) {
    RoadServer.require(
        t.getList("roads", 10).size() <= 128
            && t.getList("junctions", 10).size() <= 256
            && t.getList("modules", 10).size() <= 1024,
        "Blueprint exceeds transaction limits.");
    var result =
        GeometryState.input(
            t.getList("roads", 10).stream().map(v -> RoadCodec.road((CompoundTag) v)).toList(),
            t.getList("junctions", 10).stream()
                .map(v -> RoadCodec.junction((CompoundTag) v))
                .toList(),
            t.getList("modules", 10).stream().map(v -> RoadCodec.module((CompoundTag) v)).toList());
    RoadServer.require(
        result.roads().size() == t.getList("roads", 10).size()
            && result.junctions().size() == t.getList("junctions", 10).size()
            && result.modules().size() == t.getList("modules", 10).size(),
        "Duplicate blueprint identifiers.");
    RoadServer.require(
        result.modules().values().stream()
            .noneMatch(dev.jonny.createroads.crossing.CrossingData::automatic),
        "Automatic crossings regenerate from local Create tracks; do not import generated crossing"
            + " data.");
    var all = new HashSet<UUID>();
    for (var ids :
        List.of(result.roads().keySet(), result.junctions().keySet(), result.modules().keySet()))
      for (UUID id : ids) RoadServer.require(all.add(id), "Blueprint identifiers overlap.");
    return result;
  }

  public static void committed(
      ServerPlayer p, CompoundTag command, GeometryState.Input before, GeometryState.Input after) {
    committed(p, command, before, after, p.getMainHandItem().is(CreateRoads.PAINT_BRUSH.get()),
        dev.jonny.createroads.anchor.TerrainDelta.EMPTY);
  }

  static void committed(
      ServerPlayer p,
      CompoundTag command,
      GeometryState.Input before,
      GeometryState.Input after,
      boolean paintTool, dev.jonny.createroads.anchor.TerrainDelta terrain) {
    var action = command.getString("action");
    boolean axe = !paintTool && p.getMainHandItem().is(CreateRoads.ROAD_AXE.get());
    if (command.getString("op").equals("TOOL_EDIT") && action.equals("ROTATE_ANCHOR")) {
      var journal = axeJournal(p);
      var step =
          new AxeStep(
              before,
              after,
              command.getUUID("anchor"),
              RoadCodec.vector(command.getCompound("position")),
              command.getDouble("expectedYaw"),
              command.getDouble("yaw"),
              command.contains("pitch") ? new AnchorTilt(command.getInt("expectedPitch"),command.getInt("expectedRoll")) : null,
              command.contains("pitch") ? new AnchorTilt(command.getInt("pitch"),command.getInt("roll")) : null);
      journal.undo.addLast(step);
      while (journal.undo.size() > 20) journal.undo.removeFirst();
      journal.redo.clear();
      marker(p, step.anchor, step.position, step.newYaw,step.newTilt);
    } else if (axe && (action.equals("UNDO") || action.equals("REDO"))) {
      boolean undo = action.equals("UNDO");
      var step = axeStep(p, undo);
      var journal = axeJournal(p);
      (undo ? journal.undo : journal.redo).removeLast();
      (undo ? journal.redo : journal.undo).addLast(step);
      marker(p, step.anchor, step.position, undo ? step.oldYaw : step.newYaw, undo ? step.oldTilt : step.newTilt);
    } else if (command.getString("op").equals("TOOL_EDIT")
        && (action.equals("UNDO") || action.equals("REDO")))
      history(p, paintTool).committed(before, after, action.equals("UNDO"),p);
    else if (action.equals("PAINT"))
      HISTORY
          .computeIfAbsent(p, k -> new HashMap<>())
          .computeIfAbsent(
              p.level().dimension().location()
                  + ":"
                  + CreateRoads.PAINT_BRUSH.get().getDescriptionId(),
              k -> new NetworkHistory())
          .record(before, after);
    else history(p, paintTool).record(before, after,terrain);
    // Index anchors once, only for edits that changed points. Appearance edits do no marker work.
    var moved =
        before.roads().values().stream()
            .filter(
                r -> {
                  var next = after.roads().get(r.id());
                  return next != null && !r.points().equals(next.points());
                })
            .toList();
    if (!moved.isEmpty()) {
      var anchors = new HashMap<UUID, RoadControlPoint>();
      after
          .roads()
          .values()
          .forEach(
              r ->
                  r.points()
                      .forEach(
                          cp -> {
                            if (cp.anchor() != null) anchors.put(cp.anchor(), cp);
                          }));
      for (var old : moved)
        for (var cp : old.points())
          if (cp.anchor() != null) {
            var replacement = anchors.get(cp.anchor());
            if (replacement != null && replacement.position().distance(cp.position()) > .001) {
              var pos =
                  BlockPos.containing(cp.position().x(), cp.position().y(), cp.position().z());
              if (p.serverLevel().hasChunkAt(pos)
                  && p.serverLevel().getBlockEntity(pos) instanceof RoadAnchorBlockEntity marker
                  && marker.id().equals(cp.anchor())) p.serverLevel().removeBlock(pos, false);
            }
          }
    }
    // Existing physical parents stay synchronized; virtual pasted anchors need no world blocks.
    if (command.getString("op").equals("TOOL_EDIT"))
      for (var r : after.roads().values()) {
        var old = before.roads().get(r.id());
        if (old != null && old.points().equals(r.points())) continue;
        for (var cp : r.points())
          if (cp.anchor() != null) {
            var pos = BlockPos.containing(cp.position().x(), cp.position().y(), cp.position().z());
            if (p.serverLevel().hasChunkAt(pos)
                && p.serverLevel().getBlockEntity(pos) instanceof RoadAnchorBlockEntity marker
                && marker.id().equals(cp.anchor())
                && marker.yaw() != cp.yaw()) marker.rotate(cp.yaw());
          }
      }
  }

  public static void clear() {
    HISTORY.clear();
    AXES.clear();
  }
}
