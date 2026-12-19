package dev.jonny.createroads.client;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.RoadAnchorBlockEntity;
import dev.jonny.createroads.magnetic.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.network.RoadPackets;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.network.PacketDistributor;

final class MagneticTools {
  enum Tool { HAMMER, WAND, AXE, ROLLER }
  record Pick(MagneticTrack track, double unit, double distance) {}
  private static Pick selected;
  private static MagneticTrack preview;
  private static Pick hover;
  private static Pick branchStart, branchEnd;
  private static BlockPos branchAnchor;
  private static Consumer<Double> stationCallback;
  private static UUID stationTrack;
  private static MagneticTrack.Style copiedStyle;
  private static double copiedWidth;
  private static long hoverTick = Long.MIN_VALUE;

  private MagneticTools() {}

  static Tool held() {
    var mc = Minecraft.getInstance();
    if (mc.player == null || mc.player.getVehicle() instanceof com.sanctuary.roads.vehicle.RoadVehicle)
      return null;
    var hand = mc.player.getMainHandItem();
    if (hand.is(CreateRoads.TOOL.get())) return Tool.HAMMER;
    if (hand.is(CreateRoads.ROAD_WAND.get())) return Tool.WAND;
    if (hand.is(CreateRoads.ROAD_AXE.get())) return Tool.AXE;
    return hand.is(CreateRoads.PAINT_BRUSH.get()) ? Tool.ROLLER : null;
  }

  static void clear() {
    selected = null;
    hover = null;
    preview = null;
    branchStart = branchEnd = null;
    branchAnchor = null;
    stationCallback = null;
    stationTrack = null;
    hoverTick = Long.MIN_VALUE;
  }

  static MagneticTrack highlighted() { return hover != null ? hover.track : selected == null ? null : selected.track; }
  static boolean awaiting() { return branchStart != null || stationCallback != null; }
  static MagneticTrack preview() { return preview; }
  static void preview(MagneticTrack value) { preview = value; }

  static void aim() {
    var mc = Minecraft.getInstance();
    if (mc.level == null || mc.screen != null || mc.level.getGameTime() == hoverTick) return;
    hoverTick = mc.level.getGameTime();
    if (selected != null) {
      var original = selected;
      selected = MagneticNetwork.tracks(mc.level).stream().filter(t -> t.id.equals(original.track.id))
          .findFirst().map(t -> new Pick(t,original.unit,original.distance)).orElse(null);
    }
    hover = pick();
  }

  static Pick pick() {
    var mc = Minecraft.getInstance();
    var person = mc.player;
    if (person == null || mc.level == null) return null;
    var eye = person.getEyePosition();
    var look = person.getLookAngle();
    var hit = mc.level.clip(new ClipContext(eye,eye.add(look.scale(96)),
        ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,person));
    double max = hit.getType() == HitResult.Type.MISS ? 96 : hit.getLocation().distanceTo(eye) + .10;
    Pick best = null;
    for (var track : MagneticNetwork.tracks(mc.level)) {
      double distance = MagneticRenderer.pick(track,eye,look,max);
      if (!Double.isFinite(distance)) continue;
      var point = eye.add(look.scale(distance));
      var p = track.project(new V3(point.x,point.y,point.z));
      best = new Pick(track,p.frame().distance()/track.length,distance);
      max = distance;
    }
    if (best == null) return null;
    var normal = AnchorController.pick();
    var ordinary = normal == null ? null : RoadController.pickRoad(normal);
    return ordinary != null && ordinary.distance() + .08 < best.distance ? null : best;
  }

  static boolean tick(Tool tool) {
    aim();
    if (awaiting()) {
      if (RoadClient.CANCEL.consumeClick()) {
        clear();
        RoadController.status = "Magnetic selection canceled.";
      }
      if (branchStart != null) previewBranch(MagneticBuild.target());
      return true;
    }
    var hit = hover;
    if (hit == null && selected == null) return false;
    if (RoadClient.CANCEL.consumeClick()) { clear(); return true; }
    if (RoadClient.SETTINGS.consumeClick()) {
      if (hit != null) selected = hit;
      open(tool);
      return true;
    }
    if (RoadClient.UNDO.consumeClick()) { history(false); return true; }
    if (RoadClient.REDO.consumeClick()) { history(true); return true; }
    return false;
  }

  static boolean use(Tool tool, boolean rightClick, RoadAnchorBlockEntity anchor) {
    var mc = Minecraft.getInstance();
    if (stationCallback != null) {
      var hit = pick();
      if (hit != null && hit.track.id.equals(stationTrack)) {
        var callback = stationCallback;
        stationCallback = null;
        stationTrack = null;
        callback.accept(hit.unit);
      } else RoadController.status = "Aim at the selected magnetic link.";
      return true;
    }
    if (branchStart != null) {
      branch(rightClick, anchor);
      return true;
    }
    var hit = pick();
    if (hit == null) {
      if (tool != Tool.WAND || !rightClick || selected == null) return false;
    } else selected = hit;
    if (rightClick || tool == Tool.ROLLER) open(tool);
    else RoadController.status = "Magnetic road selected. R opens its tool menu.";
    return true;
  }

  private static void open(Tool tool) {
    if (selected != null) Minecraft.getInstance().setScreen(tool == Tool.HAMMER ? HammerScreen.forMagnetic(selected) : new MagneticScreen(tool,selected));
  }

  static void chooseStation(UUID track, Consumer<Double> callback) {
    stationTrack = track;
    stationCallback = callback;
    Minecraft.getInstance().setScreen(null);
    RoadController.status = "Click a point on the selected magnetic road.";
  }

  static void beginBranch(Pick a) {
    preview = null;
    branchStart = a;
    Minecraft.getInstance().setScreen(null);
    RoadController.status = "Aim at an anchor or magnetic deck. Right-click to build the branch.";
  }

  private static void branch(boolean right, RoadAnchorBlockEntity anchor) {
    if (!right) return;
    var mc = Minecraft.getInstance();
    if (mc.player.isShiftKeyDown()) { clear(); return; }
    previewBranch(anchor);
    if (preview == null) return;
    var t=new CompoundTag();
    t.putString("op","MAGNETIC_BRANCH");
    t.put("start", dockTag(branchStart));
    if (branchEnd != null) t.put("end", dockTag(branchEnd));
    else t.putLong("b", branchAnchor.asLong());
    t.putDouble("width", preview.width);
    t.put("style", preview.style.save());
    mc.setScreen(VegetationConfirmScreen.magnetic(mc.screen,t,MagneticTools::clear));
  }

  private static void previewBranch(RoadAnchorBlockEntity anchor) {
    var mc = Minecraft.getInstance();
    if (!MagneticNetwork.live(mc.level, branchStart.track)) {
      clear();
      RoadController.status = "The source road changed. Select the branch again.";
      return;
    }
    var hit = anchor == null ? pick() : null;
    var location = anchor == null ? null : anchor.getBlockPos();
    var port = anchor == null ? null : MagneticTrack.Port.of(anchor);
    if (preview != null && (port != null ? branchAnchor != null && port.equals(preview.end)
        : hit != null && branchEnd != null && hit.track == branchEnd.track
            && dock(hit).equals(preview.endDock))) return;
    preview = null;
    branchEnd = null;
    branchAnchor = null;
    if (hit == null && anchor == null) return;
    try {
      var a = dock(branchStart);
      var b = hit == null ? null : dock(hit);
      double width = branchStart.track.width;
      var style = new MagneticTrack.Style(branchStart.track.style.lanes(),-1,branchStart.track.style.lanes() > 1,null,false)
          .withShoulder(branchStart.track.style.shoulder()).withDefaultRails(new UUID(0,0));
      style=RoadPreferences.magneticStyle(style,new UUID(0,0));
      preview = new MagneticTrack(new UUID(0,0), mc.player.getUUID(), MagneticNetwork.virtualPort(a),
          anchor == null ? MagneticNetwork.virtualPort(b) : MagneticTrack.Port.of(anchor),
          width,style,a,b,0,0,1);
      dev.jonny.createroads.magnetic.MagneticGeometry.validateSpan(preview);
      branchEnd = hit;
      branchAnchor = location;
      RoadController.status = "Right-click to build this magnetic branch.";
    } catch (IllegalArgumentException invalid) {
      preview = null;
      RoadController.status = invalid.getMessage();
    }
  }

  private static MagneticTrack.Dock dock(Pick pick) {
    var level = Minecraft.getInstance().level;
    double unit = MagneticJunctions.snap(pick.track,pick.unit,MagneticNetwork.exits(level,pick.track));
    return MagneticTrack.Dock.at(pick.track,unit);
  }

  private static CompoundTag dockTag(Pick pick) {
    var t = new CompoundTag();
    t.putUUID("track",pick.track.id);
    t.putLong("revision",pick.track.revision);
    t.putDouble("unit",pick.unit);
    return t;
  }

  static void edit(MagneticTrack track, MagneticTrack staged) {
    send("MAGNETIC_EDIT", t -> {
      target(t,track);
      t.putDouble("width",staged.width);
      t.put("style",staged.style.save());
      if (track.startDock == null) t.put("start",angles(staged.start));
      if (track.endDock == null) t.put("end",angles(staged.end));
      t.putDouble("from",staged.trimFrom);
      t.putDouble("to",staged.trimTo);
    });
  }

  static void confirmDelete(MagneticTrack track, ConstructionScreen from) {
    var mc = Minecraft.getInstance();
    mc.setScreen(new ConfirmScreen(ok -> {
      if (ok) {
        send("MAGNETIC_DELETE", t -> target(t,track));
        clear();
        mc.setScreen(null);
      } else mc.setScreen(from);
    },Component.literal("Remove magnetic link?"),
        Component.literal("Docked connectors must be detached before this segment can be removed.")));
  }

  static void copy(MagneticTrack track) {
    copiedStyle = track.style;
    copiedWidth = track.width;
  }

  static void paste(MagneticTrack track) {
    if (copiedStyle == null) throw new IllegalArgumentException("Copy a magnetic road style first.");
    send("MAGNETIC_COPY_STYLE", t -> {
      target(t,track);
      t.put("style",copiedStyle.save());
      t.putDouble("width",copiedWidth);
    });
  }

  static void history(boolean redo) {
    send("MAGNETIC_HISTORY", t -> t.putBoolean("redo",redo));
  }

  private static void target(CompoundTag t, MagneticTrack track) {
    t.putUUID("id",track.id);
    t.putLong("revision",track.revision);
  }

  static CompoundTag angles(MagneticTrack.Port p) {
    var t = new CompoundTag();
    t.putDouble("yaw",p.yaw());
    t.putInt("pitch",p.pitch());
    t.putInt("roll",p.roll());
    return t;
  }

  private static void send(String action, Consumer<CompoundTag> populate) {
    var mc = Minecraft.getInstance();
    if (mc.getConnection() == null) return;
    var t = new CompoundTag();
    t.putString("op",action);
    populate.accept(t);
    PacketDistributor.sendToServer(new RoadPackets.Edit(t));
  }
}
