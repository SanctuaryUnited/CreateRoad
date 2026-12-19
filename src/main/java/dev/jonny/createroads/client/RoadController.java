package dev.jonny.createroads.client;

import dev.jonny.createroads.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.network.RoadPackets;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT)
public final class RoadController {
  public enum Mode {
    BUILD,
    BRANCH,
    EXTEND,
    EDIT
  }

  public static RoadSettings settings = RoadPreferences.regularSettings();
  public static RoadPaint futurePaint = RoadPreferences.regularPaint();
  public static final List<RoadControlPoint> draft = new ArrayList<>();
  public static UUID selected, deckFocus;
  public static Mode mode = Mode.BUILD;
  public static V3 target;
  public static double targetYaw;
  public static boolean autoConnect = true;
  public static RoadConnections.Target connectionTarget;
  public static List<RoadCrossings.Crossing> crossingPreview = List.of();
  public static String crossingWarning = "";
  public static String clearanceWarning = "";
  private static final LatestGeometry<Double> CLEARANCE_WORK =
      new LatestGeometry<>(GeometryWorkers.PREVIEW);
  public static String status = "Ready";
  public static RoadSpline preview;
  public static boolean valid = true, pending = false;
  public static boolean conversionPending, showJobHud = true;
  public static String conversionStatus = "No active conversion";
  private static UUID editRequest, conversionRequest;
  private static boolean settingsOnly;
  public static int branchLane = -1;
  private static RampBuilder.Spec rampSpec;
  private static RoadModule rampEditing;
  private static ClientLevel level;
  private static RoadSpline original, parent;
  private static List<RoadModule> moduleEdits;
  public static List<RoadModule> futureAttachments = RoadPreferences.defaultLayers(false);

  public static List<RoadModule> attachmentTemplates() {
    if (moduleEdits != null) return moduleEdits;
    if (original != null)
      return ClientRoads.MODULES.values().stream()
          .filter(m -> m.attachment() && m.roads().contains(original.id()))
          .toList();
    return futureAttachments;
  }

  public static void configureAttachments(List<RoadModule> modules) {
    if (draft.isEmpty()) futureAttachments = List.copyOf(modules);
    else moduleEdits = List.copyOf(modules);
    previewHash = 0;
    RoadRenderer.previewChanged();
    status =
        draft.isEmpty() ? "Attachments saved for new roads." : "Attachments staged for this draft.";
  }

  private static RoadSpline.Hit branchHit;
  private static int moving = -1;
  private static boolean manualYaw, firstHeadingManual;
  private static V3 lastTarget;
  private static int previewHash;
  private static final LatestGeometry<List<RoadCrossings.Crossing>> CROSSING_WORK =
      new LatestGeometry<>(GeometryWorkers.PREVIEW);
  private static long nextUseTick;

  public static boolean holding() {
    var p = Minecraft.getInstance().player;
    return p != null && !(p.getVehicle() instanceof com.sanctuary.roads.vehicle.RoadVehicle)
        && p.getMainHandItem().is(CreateRoads.TOOL.get());
  }

  public static RoadSpline selectedRoad() {
    return selected == null ? null : ClientRoads.ROADS.get(selected);
  }

  private static V3 v(Vec3 p) {
    return new V3(p.x, p.y, p.z);
  }

  private static Vec3 v(V3 p) {
    return new Vec3(p.x(), p.y(), p.z());
  }

  public static void request(CompoundTag tag) {
    if (!Set.of("SYNC", "CANCEL_JOB", "JOB_STATUS").contains(tag.getString("op"))) {
      UUID id = UUID.randomUUID();
      tag.putUUID("requestId", id);
      if (tag.getString("op").equals("BULK_TRAFFIC")) conversionRequest = id;
      else editRequest = id;
    }
    PacketDistributor.sendToServer(new RoadPackets.Edit(tag));
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    var mc = Minecraft.getInstance();
    if (mc.level != level) {
      level = mc.level;
      nextUseTick = 0;
      ClientRoads.clear();
      CROSSING_WORK.clear();
      pending = false;
      conversionPending = false;
      editRequest = conversionRequest = null;
      cancel();
      AnchorController.reset();
      MagneticBuild.cancel();
      MagneticTools.clear();
      selected = null;
      deckFocus = null;
      if (level != null) {
        CompoundTag sync = new CompoundTag();
        sync.putString("op", "SYNC");
        request(sync);
        MagneticBuild.sync();
        RoadCollisionAccessBridge.attach();
      }
    }
    if (mc.level != null) ClientRoads.refreshGeometry();
    try {
      var gap = CLEARANCE_WORK.poll();
      if (gap != null)
        clearanceWarning =
            gap < 4
                ? String.format(
                    java.util.Locale.ROOT, "Deck clearance %.1f blocks — warning only", gap)
                : "";
    } catch (RuntimeException e) {
      clearanceWarning = "";
    }
    try {
      var crossings = CROSSING_WORK.poll();
      if (crossings != null) {
        crossingPreview = crossings;
        crossingWarning =
            crossings.stream().anyMatch(c -> !editable(c.other()))
                ? "Crossing another owner's road: need permission or Connect: Off."
                : "";
      }
    } catch (RuntimeException failure) {
      crossingPreview = List.of();
      crossingWarning = "Could not prepare intersection preview.";
    }
    if (!holding() || mc.screen != null || mc.player == null) return;
    if (AnchorController.enabled) {
      if (MagneticBuild.tick()) return;
      if (!MagneticTools.tick(MagneticTools.Tool.HAMMER)) AnchorController.tick();
      return;
    }
    if (mode == Mode.BUILD && draft.isEmpty() && MagneticTools.tick(MagneticTools.Tool.HAMMER)) return;
    updateTarget();
    while (RoadClient.SETTINGS.consumeClick()) mc.setScreen(new HammerScreen(selectedRoad()));
    while (RoadClient.FINISH.consumeClick()) finish();
    while (RoadClient.CANCEL.consumeClick()) {
      ToolSelection.deselect();
      return;
    }
    while (RoadClient.DECK.consumeClick()) cycleDeck();
    while (RoadClient.EXTEND.consumeClick()) begin(Mode.EXTEND);
    while (RoadClient.EDIT.consumeClick()) begin(Mode.EDIT);
    while (RoadClient.UP.consumeClick()) adjustElevation(1);
    while (RoadClient.DOWN.consumeClick()) adjustElevation(-1);
    while (RoadClient.YAW.consumeClick()) {
      manualYaw = true;
      targetYaw = Snapping.wrap(targetYaw + (settings.yawStep() == 0 ? 15 : settings.yawStep()));
      if (mode == Mode.EDIT && moving >= 0) refreshPreview();
    }
    while (RoadClient.UNDO.consumeClick())
      if (!pending && !draft.isEmpty() && mode == Mode.BUILD) {
        draft.removeLast();
        manualYaw = false;
      }
    refreshPreview();
  }

  /** Kept here to avoid importing any client class into common collision code. */
  private static final class RoadCollisionAccessBridge {
    static void attach() {
      if (level != null)
        dev.jonny.createroads.collision.RoadCollisionAccess.attach(level, ClientRoads.COLLISIONS);
    }
  }

  @SubscribeEvent
  public static void use(InputEvent.InteractionKeyMappingTriggered event) {
    if (!holding() || Minecraft.getInstance().screen != null) return;
    if (event.isUseItem() || event.isAttack()) {
      event.setCanceled(true);
      event.setSwingHand(false);
    }
    if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND || pending) return;
    var mc = Minecraft.getInstance();
    if (mc.level == null || mc.player == null || mc.level.getGameTime() < nextUseTick) return;
    nextUseTick = mc.level.getGameTime() + 5;
    if (dev.jonny.createroads.race.RaceClient.pickAnchor()) return;
    if (AnchorController.enabled) {
      if (MagneticBuild.use()) return;
      AnchorController.use();
      return;
    }
    if (mode == Mode.BUILD && draft.isEmpty() && MagneticTools.use(MagneticTools.Tool.HAMMER, true, null)) return;
    updateTarget();
    if (mc.player.isShiftKeyDown()) {
      select();
      return;
    }
    if (mode == Mode.BRANCH && draft.isEmpty()) {
      if (parent == null || branchHit == null || !valid) {
        status =
            branchHit == null
                ? "Aim at the selected road to choose a branch point."
                : "No nearby grid anchor. Aim along the road or select a finer grid.";
        return;
      }
      if (rampSpec != null) {
        draft.addAll(RampBuilder.seed(parent, branchHit, rampSpec, settings));
        firstHeadingManual = true;
        status = "Merge locked. Draw the ramp outward; Enter commits.";
      } else draft.add(new RoadControlPoint(target, targetYaw));
      firstHeadingManual = manualYaw;
      manualYaw = false;
      status = "Branch anchored on the grid. Place its next point.";
      return;
    }
    if (mode == Mode.EDIT) {
      if (original == null) return;
      if (moving < 0) {
        moving =
            closestPoint(
                new RoadSpline(
                    original.id(),
                    original.owner(),
                    original.revision(),
                    draft,
                    settings,
                    original.junctions()));
        if (moving >= 0) {
          targetYaw = draft.get(moving).yaw();
          manualYaw = true;
        }
        status =
            moving < 0
                ? "Aim closer to a control point."
                : "Move the point; right click to set it. H rotates its tangent.";
        return;
      }
      if (!valid) return;
      draft.set(moving, new RoadControlPoint(target, targetYaw, draft.get(moving).bank()));
      moving = -1;
      manualYaw = false;
      status = "Point staged. Enter applies the edit.";
      return;
    }
    if (target == null || !valid) {
      status = "Invalid point: adjacent points need 1–128 blocks of separation.";
      return;
    }
    if (draft.size() >= 64) {
      status = "Maximum 64 points per road.";
      return;
    }
    if (draft.size() == 1
        && (mode == Mode.BUILD || mode == Mode.BRANCH)
        && !manualYaw
        && !firstHeadingManual)
      draft.set(0, new RoadControlPoint(draft.getFirst().position(), targetYaw));
    if (draft.isEmpty()) firstHeadingManual = manualYaw;
    draft.add(new RoadControlPoint(target, targetYaw));
    manualYaw = false;
    status = "Point placed. Enter builds; Z removes the last point.";
    refreshPreview();
  }

  private static void updateTarget() {
    var mc = Minecraft.getInstance();
    if (mc.player == null || level == null) return;
    Vec3 eye = mc.player.getEyePosition(), look = mc.player.getLookAngle();
    BlockHitResult hit =
        level.clip(
            new ClipContext(
                eye,
                eye.add(look.scale(96)),
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.ANY,
                mc.player));
    Vec3 raw = hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(16)) : hit.getLocation();
    if (hit.getType() == HitResult.Type.MISS && !draft.isEmpty() && Math.abs(look.y) > 0.01) {
      double distance = (draft.getLast().position().y() - eye.y) / look.y;
      if (distance > 0 && distance < 96) raw = eye.add(look.scale(distance));
    }
    target =
        Snapping.position(
            v(raw).add(0, settings.elevation(), 0), settings.grid(), settings.verticalGrid());
    if (!manualYaw)
      targetYaw =
          Snapping.yaw(
              draft.isEmpty()
                  ? mc.player.getYRot()
                  : Snapping.heading(draft.getLast().position(), target),
              settings.yawStep());
    connectionTarget = null;
    if (mode == Mode.BRANCH && draft.isEmpty() && parent != null) {
      RoadPick pick = pickRoad(parent);
      branchHit =
          pick == null
              ? null
              : parent.nearest(pick.position, ClientRoads.CONNECTIONS.samples(parent));
      if (branchHit != null) {
        var lanePoint =
            branchLane < 0
                ? branchHit.position()
                : RoadConnections.lanePoint(parent, branchLane, branchHit.segment(), branchHit.t());
        target = Snapping.position(lanePoint, settings.grid(), settings.verticalGrid());
        if (RoadConnections.near(target, lanePoint))
          connectionTarget = new RoadConnections.Target(parent, branchHit);
      }
    } else if (autoConnect) {
      // Aim at elevated overlays as well as terrain. A conservative bound filters cached samples.
      RoadPick pick = null;
      for (RoadSpline road : ClientRoads.ROADS.values()) {
        if (deckFocus != null && !road.id().equals(deckFocus)) continue;
        if (!editable(road) || original != null && original.id().equals(road.id())) continue;
        RoadPick candidate = pickRoad(road);
        if (candidate != null && (pick == null || candidate.distance < pick.distance))
          pick = candidate;
      }
      if (pick != null
          && (hit.getType() == HitResult.Type.MISS || pick.distance <= eye.distanceTo(raw) + .2))
        target =
            Snapping.position(
                pick.position.add(0, settings.elevation() - RoadMeshBuilder.SURFACE_OFFSET, 0),
                settings.grid(),
                settings.verticalGrid());
      connectionTarget =
          ClientRoads.CONNECTIONS.nearest(
              target, original == null ? null : original.id(), RoadController::editable);
      if (connectionTarget != null && settings.grid() == 0 && settings.verticalGrid() == 0)
        target = connectionTarget.hit().position();
    }
    if (!manualYaw && !draft.isEmpty())
      targetYaw =
          Snapping.yaw(Snapping.heading(draft.getLast().position(), target), settings.yawStep());
    valid =
        target.finite()
            && target.y() >= level.getMinBuildHeight()
            && target.y() < level.getMaxBuildHeight();
    if (!draft.isEmpty() && mode != Mode.EDIT) {
      double d = target.distance(draft.getLast().position());
      valid &= d >= 1 && d <= 128;
    }
    if (mode == Mode.BRANCH && draft.isEmpty()) valid &= connectionTarget != null;
    lastTarget = target;
  }

  public static void begin(Mode requested) {
    if (pending) return;
    AnchorController.enabled = false;
    RoadSpline selected = selectedRoad();
    if (selected == null) {
      status = "Shift + right click a road first.";
      return;
    }
    cancel();
    settings = selected.settings();
    mode = requested;
    branchLane = -1;
    if (requested == Mode.BRANCH) {
      parent = selected;
      status =
          "Branch: aim at the curve; the anchor stays on your grid. Red means no nearby grid"
              + " connection.";
    } else {
      original = selected;
      draft.addAll(selected.points());
      status =
          requested == Mode.EXTEND
              ? "Extend: place points after the last endpoint, then Enter."
              : "Edit: right click a control point, then right click its new position. Enter"
                  + " applies.";
    }
  }

  public static void beginLaneBranch(int lane) {
    begin(Mode.BRANCH);
    branchLane = lane;
  }

  public static void beginRamp(RampBuilder.Spec spec) {
    var selected = selectedRoad();
    if (selected == null || pending) return;
    begin(Mode.BRANCH);
    branchLane = spec.lane();
    rampSpec = spec;
    var s = selected.settings();
    settings =
        new RoadSettings(
                1,
                s.laneWidth(),
                1.0,
                s.surface(),
                false,
                true,
                s.grid(),
                0,
                s.verticalGrid(),
                0,
                s.speedLimit(),
                new RoadMarkings(false, false, false),
                s.trafficSide())
            .withProfile(0, 1, 32);
    status =
        "Choose the merge position on child lane " + (spec.lane() + 1) + "; right click to lock.";
  }

  public static void beginRampEdit(RoadModule module, RampBuilder.Spec spec) {
    AnchorController.enabled = false;
    var child = ClientRoads.ROADS.get(module.roads().get(1));
    var highway = ClientRoads.ROADS.get(module.roads().get(0));
    if (child == null || highway == null || pending) return;
    cancel();
    selected = child.id();
    parent = highway;
    mode = Mode.BRANCH;
    branchLane = spec.lane();
    rampSpec = spec;
    rampEditing = module;
    settings = child.settings();
    status = "Reposition merge: aim at the highway lane, right click, then Enter.";
  }

  public static void reconfigureRamp(
      RoadModule module, RampBuilder.Spec spec, int segment, double t) {
    if (pending) return;
    var parent = ClientRoads.ROADS.get(module.roads().get(0));
    var child = ClientRoads.ROADS.get(module.roads().get(1));
    if (parent == null || child == null) return;
    var tag = new CompoundTag();
    tag.putString("op", "RAMP_UPDATE");
    tag.putUUID("module", module.id());
    tag.putLong("revision", child.revision());
    tag.putLong("parentRevision", parent.revision());
    tag.putInt("segment", segment);
    tag.putDouble("t", t);
    tag.put("ramp", RampBuilder.encode(spec));
    pending = true;
    status = "Rebuilding ramp merge in background…";
    request(tag);
  }

  public static void cancel() {
    if (pending) return;
    draft.clear();
    preview = null;
    CROSSING_WORK.clear();
    RoadRenderer.previewChanged();
    original = null;
    moduleEdits = null;
    settingsOnly = false;
    rampSpec = null;
    rampEditing = null;
    parent = null;
    branchHit = null;
    connectionTarget = null;
    crossingPreview = List.of();
    crossingWarning = "";
    moving = -1;
    manualYaw = false;
    firstHeadingManual = false;
    mode = Mode.BUILD;
    previewHash = 0;
    status = "Draft canceled. Existing roads are unchanged.";
  }

  public static void finish() {
    if (pending) return;
    if (rampEditing != null) {
      if (branchHit == null || draft.size() < 2) {
        status = "Lock a new merge position first.";
        return;
      }
      reconfigureRamp(rampEditing, rampSpec, branchHit.segment(), branchHit.t());
      return;
    }
    if (draft.size() < 2) {
      status = "Place at least two points.";
      return;
    }
    if (moving >= 0) {
      status = "Set the moving point with right click first.";
      return;
    }
    RoadSpline road =
        new RoadSpline(
            original == null ? UUID.randomUUID() : original.id(),
            Minecraft.getInstance().player.getUUID(),
            original == null ? 0 : original.revision(),
            draft,
            settings,
            List.of(),
            original == null ? futurePaint : original.paint(),
            rampSpec != null && rampSpec.entrance()
                ? -1
                : original == null ? 1 : original.oneWayDirection());
    CompoundTag data = new CompoundTag();
    data.putString("op", original != null ? "UPDATE" : parent != null ? "BRANCH" : "CREATE");
    data.put("road", RoadCodec.road(road));
    if (moduleEdits != null || original == null && !futureAttachments.isEmpty()) {
      var tags = new net.minecraft.nbt.ListTag();
      (original == null
              ? RoadAttachments.remap(attachmentTemplates(), road.id())
              : attachmentTemplates().stream()
                  .map(m -> new RoadModule(m.id(), m.type(), List.of(road.id()), m.parameters()))
                  .toList())
          .forEach(m -> tags.add(RoadCodec.module(m)));
      data.put("modules", tags);
      data.putBoolean("replaceAttachments", true);
    }
    data.putBoolean("autoCrossings", autoConnect);
    data.putBoolean("settingsOnly", settingsOnly);
    if (rampSpec != null) data.put("ramp", RampBuilder.encode(rampSpec));
    List<RoadConnections.Request> connections = new ArrayList<>();
    for (int i = 0; i < road.points().size(); i++) {
      if (!RoadConnections.changed(original, road, i)) continue;
      RoadConnections.Target join =
          i == 0 && parent != null && branchHit != null
              ? new RoadConnections.Target(parent, branchHit)
              : autoConnect
                  ? ClientRoads.CONNECTIONS.nearest(
                      road.points().get(i).position(), road.id(), RoadController::editable)
                  : null;
      if (join != null)
        connections.add(
            i == 0 && parent != null && branchLane >= 0
                ? new RoadConnections.Request(
                    i,
                    parent.id(),
                    parent.revision(),
                    branchHit.segment(),
                    branchHit.t(),
                    branchLane)
                : join.request(i));
    }
    data.put("connections", RoadCodec.connections(connections));
    if(original==null || rampSpec!=null){
      Minecraft.getInstance().setScreen(new VegetationConfirmScreen(
          Minecraft.getInstance().screen,road,data));
    }else{
      pending = true;
      status = "Waiting for server…";
      request(data);
    }
  }

  public static void result(boolean ok, String text) {
    pending = false;
    if (ok) cancel();
    status = text;
  }

  public static void jobMessage(net.minecraft.nbt.CompoundTag tag, boolean done) {
    boolean conversion = tag.getString("op").equals("BULK_TRAFFIC");
    UUID id = tag.hasUUID("requestId") ? tag.getUUID("requestId") : null;
    if (conversion) {
      if (conversionRequest != null && !conversionRequest.equals(id)) return;
      conversionRequest = id;
      conversionPending = !done;
      conversionStatus = tag.getString("message");
    } else if (Objects.equals(id, editRequest)) {
      if (done) result(tag.getBoolean("ok"), tag.getString("message"));
      else status = tag.getString("message");
    }
  }

  public static void bulkTraffic(RoadSettings.TrafficSide side, int radius) {
    if (conversionPending || !draft.isEmpty()) return;
    settings = settings.withTrafficSide(side);
    var tag = new CompoundTag();
    tag.putString("op", "BULK_TRAFFIC");
    tag.putString("trafficSide", side.name());
    tag.putInt("radius", radius);
    conversionPending = true;
    conversionStatus = "Queuing nearby traffic conversion…";
    request(tag);
  }

  public static void cancelQueued() {
    var tag = new CompoundTag();
    tag.putString("op", "CANCEL_JOB");
    request(tag);
  }

  public static void deleteSelected() {
    RoadSpline r = selectedRoad();
    if (r == null || pending) return;
    CompoundTag t = new CompoundTag();
    t.putString("op", "DELETE");
    t.putUUID("id", r.id());
    t.putLong("revision", r.revision());
    pending = true;
    request(t);
  }

  public static void applySettings(RoadSettings changed) {
    if (pending) return;
    settings = changed;
    if (selectedRoad() != null && draft.isEmpty() && mode == Mode.BUILD) {
      original = selectedRoad();
      draft.addAll(original.points());
      mode = Mode.EDIT;
      settingsOnly = true;
      finish();
    }
    refreshPreview();
  }

  public static void applyDetails(RoadSettings changed, List<RoadModule> modules) {
    if (pending) return;
    if (selectedRoad() == null || !draft.isEmpty()) {
      applySettings(changed);
      return;
    }
    settings = changed;
    original = selectedRoad();
    draft.addAll(original.points());
    mode = Mode.EDIT;
    moduleEdits = List.copyOf(modules);
    settingsOnly = true;
    finish();
  }

  private static void adjustElevation(int sign) {
    RoadSettings s = settings;
    settings =
        new RoadSettings(
                s.lanes(),
                s.laneWidth(),
                s.shoulder(),
                s.surface(),
                s.centerMarkings(),
                s.edgeMarkings(),
                s.grid(),
                s.yawStep(),
                s.verticalGrid(),
                Math.clamp(
                    s.elevation() + sign * (s.verticalGrid() == 0 ? 0.25 : s.verticalGrid()),
                    -128,
                    128),
                s.speedLimit(),
                s.junctionMarkings(),
                s.trafficSide())
            .withProfile(s.flow(), s.endLanes(), s.transitionLength());
  }

  public static void refreshPreview() {
    List<RoadControlPoint> pts = new ArrayList<>(draft);
    if (rampSpec != null && pts.isEmpty() && branchHit != null && valid && parent != null)
      pts.addAll(RampBuilder.seed(parent, branchHit, rampSpec, settings));
    if (target != null && !pending) {
      if (mode == Mode.EDIT && moving >= 0)
        pts.set(moving, new RoadControlPoint(target, targetYaw, pts.get(moving).bank()));
      else if (mode != Mode.EDIT
          && !pts.isEmpty()
          && valid
          && !(rampSpec != null && draft.isEmpty())) {
        if (pts.size() == 1
            && (mode == Mode.BUILD || mode == Mode.BRANCH)
            && !manualYaw
            && !firstHeadingManual)
          pts.set(0, new RoadControlPoint(pts.getFirst().position(), targetYaw));
        pts.add(new RoadControlPoint(target, targetYaw));
      }
    }
    int hash =
        Objects.hash(
            pts,
            settings,
            autoConnect,
            attachmentTemplates(),
            ClientRoads.generation,
            original == null ? null : original.id());
    if (hash == previewHash) return;
    previewHash = hash;
    clearanceWarning = "";
    preview =
        pts.size() < 2
            ? null
            : new RoadSpline(
                new UUID(0, 0),
                new UUID(0, 0),
                0,
                pts,
                settings,
                List.of(),
                original == null ? futurePaint : original.paint(),
                rampSpec != null && rampSpec.entrance()
                    ? -1
                    : original == null ? 1 : original.oneWayDirection());
    crossingPreview = List.of();
    crossingWarning = "";
    if (preview != null) {
      var candidate = preview;
      var roads = List.copyOf(ClientRoads.ROADS.values());
      CLEARANCE_WORK.request(() -> RoadClearance.minimum(candidate, roads));
    } else CLEARANCE_WORK.clear();
    if (preview != null
        && autoConnect
        && (original == null || !original.points().equals(preview.points()))) {
      var snapshot = ClientRoads.CONNECTIONS.copy();
      var road = preview;
      var excluded = original == null ? null : original.id();
      CROSSING_WORK.request(() -> snapshot.crossings(road, excluded));
    } else CROSSING_WORK.clear();
    RoadRenderer.previewChanged();
  }

  private static int closestPoint(RoadSpline road) {
    var p = Minecraft.getInstance().player;
    V3 eye = v(p.getEyePosition()), dir = v(p.getLookAngle());
    double best = 2;
    int index = -1;
    for (int i = 0; i < road.points().size(); i++) {
      V3 offset = road.points().get(i).position().sub(eye);
      double t = offset.dot(dir);
      if (t < 0 || t > 96) continue;
      double d = offset.sub(dir.mul(t)).length();
      if (d < best) {
        best = d;
        index = i;
      }
    }
    return index;
  }

  public record RoadPick(V3 position, double distance) {}

  public static boolean editable(RoadSpline road) {
    var p = Minecraft.getInstance().player;
    return p != null && (road.owner().equals(p.getUUID()) || p.hasPermissions(2));
  }

  public static RoadPick pickRoad(RoadSpline road) {
    var player = Minecraft.getInstance().player;
    V3 eye = v(player.getEyePosition()), dir = v(player.getLookAngle());
    if (!ClientRoads.CONNECTIONS.nearRay(road, eye, dir, 96)) return null;
    RoadPick best = null;
    // Intersect the rendered ribbon's triangles, so elevated roads can be selected without a block
    // hit.
    var samples = ClientRoads.CONNECTIONS.samples(road);
    double total = samples.getLast().distance();
    for (int i = 1; i < samples.size(); i++) {
      var a = samples.get(i - 1);
      var b = samples.get(i);
      double halfA = road.settings().widthAt(a.distance(), total) / 2,
          halfB = road.settings().widthAt(b.distance(), total) / 2;
      V3 p = RoadMeshBuilder.edge(a, -halfA, 0),
          q = RoadMeshBuilder.edge(b, -halfB, 0),
          r = RoadMeshBuilder.edge(b, halfB, 0),
          s = RoadMeshBuilder.edge(a, halfA, 0);
      for (V3[] tri : new V3[][] {{p, q, r}, {p, r, s}}) {
        Double t = triangle(eye, dir, tri[0], tri[1], tri[2]);
        if (t != null && t <= 96 && (best == null || t < best.distance))
          best = new RoadPick(eye.add(dir.mul(t)), t);
      }
    }
    return best;
  }

  private static V3 cross(V3 a, V3 b) {
    return new V3(
        a.y() * b.z() - a.z() * b.y(),
        a.z() * b.x() - a.x() * b.z(),
        a.x() * b.y() - a.y() * b.x());
  }

  private static Double triangle(V3 eye, V3 dir, V3 a, V3 b, V3 c) {
    V3 e = b.sub(a), f = c.sub(a), h = cross(dir, f);
    double det = e.dot(h);
    if (Math.abs(det) < 1e-8) return null;
    double inv = 1 / det;
    V3 s = eye.sub(a);
    double u = inv * s.dot(h);
    if (u < 0 || u > 1) return null;
    V3 q = cross(s, e);
    double v = inv * dir.dot(q);
    if (v < 0 || u + v > 1) return null;
    double t = inv * f.dot(q);
    return t >= 0 ? t : null;
  }

  public static void cycleDeck() {
    if (pending || !draft.isEmpty()) {
      status = "Finish the current edit before cycling decks.";
      return;
    }
    var hits = new ArrayList<java.util.Map.Entry<RoadSpline, RoadPick>>();
    for (var road : ClientRoads.ROADS.values()) {
      var hit = pickRoad(road);
      if (hit != null) hits.add(Map.entry(road, hit));
    }
    hits.sort(Comparator.comparingDouble(e -> e.getValue().distance()));
    if (hits.isEmpty()) {
      status = "Aim through the stacked roads to cycle decks.";
      return;
    }
    int index = -1;
    for (int i = 0; i < hits.size(); i++) if (hits.get(i).getKey().id().equals(selected)) index = i;
    var road = hits.get((index + 1) % hits.size()).getKey();
    selected = road.id();
    deckFocus = selected;
    settings = road.settings();
    status =
        "Selected deck Y="
            + String.format(
                java.util.Locale.ROOT,
                "%.1f",
                hits.get((index + 1) % hits.size()).getValue().position().y());
  }

  private static void select() {
    if (!draft.isEmpty()) {
      status = "Finish or cancel the current draft before selecting another road.";
      return;
    }
    double best = 97;
    RoadSpline found = null;
    for (RoadSpline road : ClientRoads.ROADS.values()) {
      RoadPick hit = pickRoad(road);
      if (hit != null && hit.distance < best) {
        best = hit.distance;
        found = road;
      }
    }
    selected = found == null ? null : found.id();
    status =
        found == null
            ? "No road under the crosshair."
            : "Road selected. R settings | X extend | V edit";
    if (found != null) settings = found.settings();
  }

  @SubscribeEvent
  public static void hud(RenderGuiEvent.Post event) {
    var mc = Minecraft.getInstance();
    if (mc.options.hideGui) return;
    if (showJobHud && conversionPending) {
      var gg = event.getGuiGraphics();
      gg.fill(6, 6, Math.min(gg.guiWidth() - 6, 440), 29, 0xd0181b20);
      gg.drawString(mc.font, conversionStatus, 12, 13, 0xff81d9cb);
    }
    if (!holding() || mc.screen != null) return;
    var g = event.getGuiGraphics();
    var font = Minecraft.getInstance().font;
    String first =
        String.format(
            java.util.Locale.ROOT,
            "Yaw: %.0f° | Grid: %s | Elevation: %.2f | %s",
            targetYaw,
            settings.grid() == 0 ? "Free" : settings.grid() + " Block",
            target == null ? 0 : target.y(),
            mode);
    int y = g.guiHeight() - 76;
    g.fill(8, y - 6, Math.min(g.guiWidth() - 8, 620), y + 64, 0xc0181b20);
    g.drawString(font, "CREATE: ROADS  ·  " + first, 14, y, valid ? 0xffe8d79b : 0xffff7777);
    g.drawString(
        font,
        AnchorController.enabled
            ? "Right click: connect anchors | Shift + right click: edit section | R: Hammer"
            : "Right click: point | Shift + right click: select | Enter: build | R: settings",
        14,
        y + 14,
        0xffd4d6dc);
    g.drawString(
        font,
        AnchorController.enabled
            ? "Select parent or child | Delete: selected section | Z/Y: undo/redo | Backspace:"
                + " cancel"
            : "X: extend | V: edit | H: heading | PgUp/PgDn: height | Backspace:" + " cancel",
        14,
        y + 28,
        0xffb8bbc5);
    String feedback =
        !crossingWarning.isEmpty()
            ? crossingWarning
            : !crossingPreview.isEmpty() && !pending
                ? "INTERSECTION × " + crossingPreview.size() + " | same-height spline crossing"
                : connectionTarget != null && valid && !pending
                    ? "CONNECT → "
                        + connectionTarget.road().id().toString().substring(0, 8)
                        + " | anchor stays on grid"
                    : !clearanceWarning.isEmpty() ? clearanceWarning : status;
    if (AnchorController.enabled && !AnchorController.targetProblem.isBlank())
      feedback = AnchorController.targetProblem;
    g.drawString(
        font,
        font.plainSubstrByWidth(feedback, g.guiWidth() - 28),
        14,
        y + 44,
        crossingWarning.isEmpty() ? 0xff81d9cb : 0xffff7777);
  }
}
