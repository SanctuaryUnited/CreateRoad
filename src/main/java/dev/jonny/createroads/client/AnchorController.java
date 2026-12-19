package dev.jonny.createroads.client;

import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.*;
import net.minecraft.world.phys.*;

/** One two-click workflow for every parent/child connection. Existing nodes remain reusable. */
public final class AnchorController {
  public static boolean enabled = true;
  public static RoadControlPoint start;
  public static RoadSpline draft, original, hovered;
  public static RoadConnections.Request branch;
  public static List<RoadConnections.Request> links = List.of();
  public static AnchorConnections.Port hoveredPort;
  public static String targetProblem = "";
  public static RoadConstructionPreset copiedSettings;
  private static AnchorConnections.Port startPort;
  private static long nextClick;

  public static void cancel() {
    start = null;
    startPort = null;
    draft = original = null;
    branch = null;
    links = List.of();
    targetProblem = "";
    RoadController.preview = null;
    RoadController.valid = true;
    RoadRenderer.previewChanged();
  }

  public static void reset() {
    cancel();
    ParkingController.clear();
    hoveredPort = null;
    nextClick = 0;
  }

  public static RoadSpline pick() {
    RoadSpline best = null;
    double distance = Double.POSITIVE_INFINITY;
    for (var r : ClientRoads.ROADS.values()) {
      if (RoadController.deckFocus != null && !r.id().equals(RoadController.deckFocus)) continue;
      var hit = RoadController.pickRoad(r);
      if (hit != null && hit.distance() < distance) {
        distance = hit.distance();
        best = r;
      }
    }
    return best;
  }

  public static AnchorConnections.Port targetPort() {
    var mc = Minecraft.getInstance();
    if (mc.player == null || mc.level == null) return null;
    if (mc.hitResult instanceof BlockHitResult hit
        && mc.level.getBlockEntity(hit.getBlockPos()) instanceof RoadAnchorBlockEntity marker)
      return ParkingController.frontage(marker.getBlockPos())
          ? null
          : AnchorConnections.parent(marker.point());
    var eye = mc.player.getEyePosition();
    var look = mc.player.getLookAngle();
    // Vanilla hit results stop at ordinary block reach. Construction targets use the same
    // 96-block range as virtual/child ports, while solid blocks still occlude physical parents.
    var longHit =
        mc.level.clip(
            new net.minecraft.world.level.ClipContext(
                eye,
                eye.add(look.scale(96)),
                net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                mc.player));
    if (longHit.getType() == HitResult.Type.BLOCK
        && mc.level.getBlockEntity(longHit.getBlockPos()) instanceof RoadAnchorBlockEntity marker)
      return ParkingController.frontage(marker.getBlockPos())
          ? null
          : AnchorConnections.parent(marker.point());
    AnchorConnections.Port best = null;
    double nearest = 96;
    // Select the nearest rendered port along the ray, rather than prioritizing all parents.
    for (var road : ClientRoads.ROADS.values()) {
      if (RoadController.deckFocus != null && !road.id().equals(RoadController.deckFocus)) continue;
      for (int index = 0; index < road.points().size(); index++) {
        var point = road.points().get(index);
        if (point.anchored()) {
          double distance = ray(eye, look, point.position().add(0, .25, 0), .5);
          if (distance < nearest) {
            best = AnchorConnections.parent(point);
            nearest = distance;
          }
        }
        int segment = index == road.points().size() - 1 ? index - 1 : index;
        double t = index == road.points().size() - 1 ? 1 : 0;
        for (var child : road.group().children()) {
          if (!child.open(segment, t)) continue;
          double distance = ray(eye, look, child.at(segment, t).add(0, .28, 0), .42);
          if (distance >= nearest) continue;
          try {
            best = AnchorConnections.child(road, child.lane(), segment, t, RoadController.settings);
            nearest = distance;
          } catch (IllegalArgumentException invalid) {
            targetProblem = invalid.getMessage();
          }
        }
      }
    }
    return best;
  }

  private static double ray(Vec3 eye, Vec3 look, V3 point, double radius) {
    var offset = new Vec3(point.x(), point.y(), point.z()).subtract(eye);
    double distance = offset.dot(look);
    return distance > 0 && distance < 96 && offset.subtract(look.scale(distance)).length() < radius
        ? distance
        : Double.POSITIVE_INFINITY;
  }

  public static void tick() {
    var mc = Minecraft.getInstance();
    hovered = pick();
    targetProblem = "";
    hoveredPort = targetPort();
    while (RoadClient.CANCEL.consumeClick()) {
      ToolSelection.deselect();
      return;
    }
    while (RoadClient.DECK.consumeClick()) RoadController.cycleDeck();
    while (RoadClient.SETTINGS.consumeClick()) {
      if (draft != null) mc.setScreen(new HammerScreen(draft));
      else {
        var r = hovered != null ? hovered : RoadController.selectedRoad();
        if (r != null) edit(r);
        else mc.setScreen(new HammerScreen(null));
      }
    }
    while (RoadClient.UNDO.consumeClick()) FourTools.history("UNDO");
    while (RoadClient.REDO.consumeClick()) FourTools.history("REDO");
    while (RoadClient.DELETE.consumeClick()) {
      var selected = RoadController.selectedRoad();
      if (selected != null)
        FourTools.confirmDelete(Set.of(selected.id()), new HammerScreen(selected));
    }
    while (RoadClient.FINISH.consumeClick())
      if (draft != null) mc.setScreen(new HammerScreen(draft));
    RoadController.target = hoveredPort == null ? null : hoveredPort.point().position();
    RoadController.targetYaw = hoveredPort == null ? 0 : hoveredPort.point().yaw();
    if (start != null && hoveredPort != null)
      targetProblem = AnchorConnections.invalid(startPort, hoveredPort, ClientRoads.ROADS.values());
    RoadController.valid = targetProblem.isBlank();
    if (start != null && hoveredPort != null && RoadController.valid) {
      var preview =
          new RoadSpline(
              new UUID(0, 1),
              mc.player.getUUID(),
              0,
              constructionPoints(startPort, hoveredPort),
              AnchorConnections.connectionSettings(
                  startPort, hoveredPort, ClientRoads.ROADS.values(), RoadController.settings),
              List.of(),
              RoadController.futurePaint);
      if (RoadController.preview == null
          || !RoadController.preview.points().equals(preview.points())
          || !RoadController.preview.settings().equals(preview.settings())) {
        RoadController.preview = preview;
        RoadRenderer.previewChanged();
      }
    } else if (draft == null && RoadController.preview != null) {
      RoadController.preview = null;
      RoadRenderer.previewChanged();
    }
  }

  public static void use() {
    var mc = Minecraft.getInstance();
    if (mc.player == null || mc.level == null) return;
    if (RoadController.pending) {
      RoadController.status = "The previous road operation is still queued.";
      return;
    }
    if (mc.level.getGameTime() < nextClick) return;
    nextClick = mc.level.getGameTime() + 5;
    targetProblem = "";
    if (mc.player.isShiftKeyDown() && startPort != null) {
      cancel();
      RoadController.status = "Road connection canceled.";
      return;
    }
    if (ParkingController.use()) return;
    var target = targetPort();
    if (target != null && !mc.player.isShiftKeyDown()) {
      if (startPort == null) {
        RoadPreferences.loadRegularForNewAnchor();
        startPort = target;
        start = target.point();
        branch = target.attachment();
        original = draft = null;
        RoadController.status =
            target.label() + " selected. Click a destination parent or child anchor.";
      } else connect(target);
      return;
    }
    var selected = pick();
    if (selected != null) {
      RoadController.selected = selected.id();
      if (mc.player.isShiftKeyDown()) edit(selected);
      else RoadController.status = "Road selected. R opens the Hammer. Click an anchor to connect.";
    } else
      RoadController.status =
          targetProblem.isBlank()
              ? "No anchor selected. Aim at a parent block or a lane child anchor."
              : targetProblem;
  }

  private static void connect(AnchorConnections.Port end) {
    var mc = Minecraft.getInstance();
    var problem = AnchorConnections.invalid(startPort, end, ClientRoads.ROADS.values());
    if (!problem.isBlank()) {
      targetProblem = RoadController.status = problem;
      RoadController.valid = false;
      return;
    }
    try {
      RoadController.valid = true;
      targetProblem = "";
      links = AnchorConnections.requests(startPort, end, ClientRoads.ROADS.values());
      original = null;
      draft =
          new RoadSpline(
              UUID.randomUUID(),
              mc.player.getUUID(),
              0,
              constructionPoints(startPort, end),
              AnchorConnections.connectionSettings(
                  startPort, end, ClientRoads.ROADS.values(), RoadController.settings),
              List.of(),
              RoadController.futurePaint);
      RoadController.preview = draft;
      RoadRenderer.previewChanged();
      RoadController.status = startPort.label() + " → " + end.label() + " • Review and Apply.";
      mc.setScreen(new HammerScreen(draft));
    } catch (IllegalArgumentException invalid) {
      RoadController.status = invalid.getMessage();
    }
  }

  public static void edit(RoadSpline road) {
    cancel();
    original = draft = road;
    RoadController.selected = road.id();
    RoadController.settings = road.settings();
    RoadController.preview = road;
    RoadRenderer.previewChanged();
    Minecraft.getInstance().setScreen(new HammerScreen(road));
  }

  private static List<RoadControlPoint> constructionPoints(
      AnchorConnections.Port a, AnchorConnections.Port b) {
    var points = AnchorConnections.points(a, b);
    return copiedSettings == null ? points : copiedSettings.apply(points);
  }

  public static CompoundTag command(RoadSpline staged) {
    var tag = new CompoundTag();
    tag.putString("op", original != null ? "UPDATE" : "CREATE");
    tag.put("road", RoadCodec.road(staged));
    tag.put("connections", RoadCodec.connections(original == null ? links : List.of()));
    tag.putBoolean("autoCrossings", RoadController.autoConnect);
    return tag;
  }

  public static void apply(RoadSpline staged) {
    var game=Minecraft.getInstance();
    game.setScreen(new VegetationConfirmScreen(game.screen,staged,command(staged)));
  }
}
