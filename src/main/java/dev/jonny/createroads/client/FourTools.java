package dev.jonny.createroads.client;

import dev.jonny.createroads.*;
import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Client selections are inert; only explicit confirmed commands reach the authoritative server. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT)
public final class FourTools {
  public static final Set<UUID> selection = new LinkedHashSet<>(), anchors = new LinkedHashSet<>();
  public static List<RoadSpline> groupPreview = List.of();
  public static RoadControlPoint axeAnchor;
  public static UUID paintRoad;
  public static int paintLane;
  public static double axeReference;
  public static GeometryState.Input clipboard;
  public static V3 clipboardOrigin;
  private static long nextClick;
  public static org.joml.Matrix4f worldToClip;

  public static GeometryState.Input input() {
    return GeometryState.input(
        ClientRoads.ROADS.values(), ClientRoads.JUNCTIONS.values(), ClientRoads.MODULES.values());
  }

  public static boolean wand() {
    var p = Minecraft.getInstance().player;
    return p != null && !(p.getVehicle() instanceof com.sanctuary.roads.vehicle.RoadVehicle)
        && p.getMainHandItem().is(CreateRoads.ROAD_WAND.get());
  }

  public static boolean axe() {
    var p = Minecraft.getInstance().player;
    return p != null && !(p.getVehicle() instanceof com.sanctuary.roads.vehicle.RoadVehicle)
        && p.getMainHandItem().is(CreateRoads.ROAD_AXE.get());
  }

  public static void clear() {
    selection.clear();
    anchors.clear();
    groupPreview = List.of();
    axeAnchor = null;
    nextClick = 0;
  }

  public static void history(String action) {
    var t = new CompoundTag();
    t.putString("op", "TOOL_EDIT");
    t.putString("action", action);
    send(t);
  }

  public static CompoundTag command(String action, Set<UUID> ids) {
    var t = new CompoundTag();
    t.putString("op", "TOOL_EDIT");
    t.putString("action", action);
    var list = new ListTag();
    for (UUID id : ids) {
      var r = ClientRoads.ROADS.get(id);
      if (r == null) continue;
      var v = new CompoundTag();
      v.putUUID("id", id);
      v.putLong("revision", r.revision());
      list.add(v);
    }
    t.put("selection", list);
    return t;
  }

  public static void send(CompoundTag t) {
    if (RoadController.pending)
      throw new IllegalArgumentException("Wait for the queued road operation.");
    RoadController.pending = true;
    RoadController.request(t);
  }

  public static void confirmDelete(Set<UUID> ids, Screen back) {
    var captured = Set.copyOf(ids);
    var previewIds = dev.jonny.createroads.parking.ParkingGeneration.expandDeletion(input(), ids);
    groupPreview =
        previewIds.stream().map(ClientRoads.ROADS::get).filter(Objects::nonNull).toList();
    Minecraft.getInstance()
        .setScreen(
            new ConfirmScreen(
                ok -> {
                  if (ok) {
                    send(command("DELETE", captured));
                    groupPreview = List.of();
                    Minecraft.getInstance().setScreen(null);
                  } else Minecraft.getInstance().setScreen(back);
                },
                Component.literal("Delete " + previewIds.size() + " highlighted section(s)?"),
                Component.literal(
                    "Attached decorations are removed. Other roads remain. Undo is available.")));
  }

  public static V3 center(GeometryState.Input in) {
    var points =
        in.roads().values().stream()
            .flatMap(r -> r.points().stream())
            .map(RoadControlPoint::position)
            .toList();
    if (points.isEmpty()) return new V3(0, 0, 0);
    V3 sum = new V3(0, 0, 0);
    for (var p : points) sum = sum.add(p);
    return sum.mul(1d / points.size());
  }

  public static V3 target() {
    var mc = Minecraft.getInstance();
    if (mc.hitResult != null) {
      var v = mc.hitResult.getLocation();
      return Snapping.position(new V3(v.x, v.y, v.z), 1, 1);
    }
    var v = mc.player.position();
    return Snapping.position(new V3(v.x, v.y, v.z), 1, 1);
  }

  public static RoadControlPoint pickAnchor() {
    var mc = Minecraft.getInstance();
    if (mc.player == null) return null;
    if (mc.hitResult instanceof BlockHitResult b
        && mc.level.getBlockEntity(b.getBlockPos()) instanceof RoadAnchorBlockEntity be) {
      axeReference = be.referenceYaw();
      for (var r : ClientRoads.ROADS.values())
        for (var cp : r.points()) if (be.id().equals(cp.anchor())) return cp;
      return be.point();
    }
    var eye = mc.player.getEyePosition();
    var look = mc.player.getLookAngle();
    RoadControlPoint best = null;
    double nearest = 96;
    for (var r : ClientRoads.ROADS.values())
      for (var cp : r.points())
        if (cp.anchored()) {
          var v =
              new Vec3(cp.position().x(), cp.position().y() + .25, cp.position().z()).subtract(eye);
          double d = v.dot(look);
          if (d > 0 && d < nearest && v.subtract(look.scale(d)).length() < .7) {
            best = cp;
            nearest = d;
          }
        }
    if (best != null) axeReference = best.yaw();
    return best;
  }

  public static void rotate(RoadControlPoint anchor, double yaw) {
    var t = command("ROTATE_ANCHOR", Set.of());
    t.putUUID("anchor", anchor.anchor());
    t.put("position", RoadCodec.vector(anchor.position()));
    t.putDouble("expectedYaw", anchor.yaw());
    t.putDouble("yaw", Snapping.yaw(yaw, 15));
    send(t);
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post e) {
    var mc = Minecraft.getInstance();
    if (mc.player == null || mc.screen != null) return;
    selection.retainAll(ClientRoads.ROADS.keySet());
    if (wand() || axe()) {
      if (MagneticTools.tick(wand() ? MagneticTools.Tool.WAND : MagneticTools.Tool.AXE)) return;
      while (RoadClient.CANCEL.consumeClick()) {
        ToolSelection.deselect();
        return;
      }
      while (RoadClient.SETTINGS.consumeClick()) {
        if (wand()) mc.setScreen(new WandScreen());
        else {
          axeAnchor = pickAnchor();
          mc.setScreen(new AxeScreen(axeAnchor));
        }
      }
      while (RoadClient.UNDO.consumeClick()) history("UNDO");
      while (RoadClient.REDO.consumeClick()) history("REDO");
      while (RoadClient.DELETE.consumeClick())
        if (wand() && !selection.isEmpty()) confirmDelete(selection, new WandScreen());
    }
  }

  @SubscribeEvent
  public static void use(InputEvent.InteractionKeyMappingTriggered e) {
    var mc = Minecraft.getInstance();
    if (!(wand() || axe()) || mc.screen != null) return;
    if (e.isAttack() || e.isUseItem()) {
      e.setCanceled(true);
      e.setSwingHand(false);
    } else return;
    if (e.getHand() != InteractionHand.MAIN_HAND
        || RoadController.pending
        || mc.level.getGameTime() < nextClick) return;
    nextClick = mc.level.getGameTime() + 5;
    if (MagneticTools.use(wand() ? MagneticTools.Tool.WAND : MagneticTools.Tool.AXE, e.isUseItem(), null)) return;
    if (axe()) {
      axeAnchor = pickAnchor();
      if (axeAnchor == null) {
        RoadController.status = "Aim at a Parent Anchor.";
        return;
      }
      if (e.isAttack())
        rotate(axeAnchor, axeAnchor.yaw() + (mc.player.isShiftKeyDown() ? -15 : 15));
      else mc.setScreen(new AxeScreen(axeAnchor));
      return;
    }
    if (e.isUseItem()) {
      mc.setScreen(new WandScreen());
      return;
    }
    var anchor = pickAnchor();
    var road = AnchorController.pick();
    if (!mc.player.isShiftKeyDown()) {
      selection.clear();
      anchors.clear();
    }
    if (anchor != null) {
      boolean add = anchors.add(anchor.anchor());
      if (!add) anchors.remove(anchor.anchor());
      for (var r : ClientRoads.ROADS.values())
        if (r.points().stream().anyMatch(cp -> anchor.anchor().equals(cp.anchor()))) {
          if (add) selection.add(r.id());
          else selection.remove(r.id());
        }
    } else if (road != null) {
      if (!selection.add(road.id())) selection.remove(road.id());
    }
    RoadController.status = selection.size() + " road section(s) selected. Right-click: Road Wand.";
  }
}
