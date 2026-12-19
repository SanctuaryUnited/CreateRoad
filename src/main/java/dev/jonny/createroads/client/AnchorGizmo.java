package dev.jonny.createroads.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.RoadAnchorBlockEntity;
import dev.jonny.createroads.magnetic.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.DecorationEditing;
import dev.jonny.createroads.road.RoadCodec;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.joml.Quaternionf;

@EventBusSubscriber(modid=CreateRoads.MOD_ID,value=Dist.CLIENT)
public final class AnchorGizmo {
  private enum Axis {
    YAW("Yaw",0x55e289,1.03), PITCH("Pitch",0xff6867,1.18), ROLL("Roll",0x5f9bff,1.33);
    final String label;
    final int color;
    final double radius;
    Axis(String label,int color,double radius) { this.label=label; this.color=color; this.radius=radius; }
  }
  private record Ring(Axis axis, List<V3> points) {}
  private record Angles(double yaw,int pitch,int roll) {}
  private record DraftKey(ClientLevel level, BlockPos anchor, Angles angles, long revision) {}

  private static ClientLevel dimension;
  private static BlockPos selected;
  private static UUID identity;
  private static long nextClick;
  private static DraftKey draftKey;
  private static List<List<V3>> guides = List.of();

  private AnchorGizmo() {}

  static boolean active() { return selected != null; }

  private static void clear() {
    dimension = null;
    selected = null;
    identity = null;
    draftKey = null;
    guides = List.of();
    nextClick = 0;
  }

  private static boolean usingWrench(Minecraft mc) {
    return mc.level != null && mc.player != null && mc.player.isCreative() && mc.screen == null
        && DecorationEditing.wrench(mc.player.getMainHandItem());
  }

  private static boolean editable(RoadAnchorBlockEntity anchor) {
    return MagneticNetwork.anchor(anchor);
  }

  private static RoadAnchorBlockEntity selected(Minecraft mc) {
    if (usingWrench(mc) && dimension == mc.level && selected != null
        && Vec3.atCenterOf(selected).distanceTo(mc.player.getEyePosition()) < 9
        && mc.level.getBlockEntity(selected) instanceof RoadAnchorBlockEntity a
        && a.id().equals(identity) && editable(a)) return a;
    clear();
    return null;
  }

  @SubscribeEvent(priority=EventPriority.HIGH)
  public static void click(InputEvent.InteractionKeyMappingTriggered event) {
    var mc = Minecraft.getInstance();
    if (!usingWrench(mc) || !event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND) return;
    var current = selected(mc);
    if (current == null && DecorationHandles.editing()) return;
    var eye = mc.player.getEyePosition();
    var end = eye.add(mc.player.getLookAngle().scale(8));
    var hit = mc.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,mc.player));
    if (current == null) {
      if (hit.getType() != HitResult.Type.BLOCK
          || !(mc.level.getBlockEntity(hit.getBlockPos()) instanceof RoadAnchorBlockEntity anchor)
          || !editable(anchor)) return;
      dimension = mc.level;
      selected = anchor.getBlockPos().immutable();
      identity = anchor.id();
      tell(mc,"Aim at a ring and click to rotate. Sneak-click reverses. R changes road mode.");
    } else {
      var axis = pick(mc,rings(current));
      if (axis != null && mc.level.getGameTime() >= nextClick) {
        nextClick = mc.level.getGameTime() + 5;
        rotate(mc,current,axis);
      } else if (axis == null) {
        clear();
      }
    }
    event.setCanceled(true);
    event.setSwingHand(false);
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    var mc = Minecraft.getInstance();
    var anchor = selected(mc);
    if (anchor == null) return;
    if (RoadClient.CANCEL.consumeClick()) { clear(); return; }
    if (RoadClient.SETTINGS.consumeClick()) {
      var tag = command(anchor);
      tag.putBoolean("toggle",true);
      RoadController.request(tag);
    }
  }

  private static CompoundTag command(RoadAnchorBlockEntity anchor) {
    var tag = new CompoundTag();
    tag.putString("op","MAGNETIC_ANCHOR_GIZMO");
    tag.putLong("a",anchor.getBlockPos().asLong());
    tag.putUUID("anchor",anchor.id());
    tag.putDouble("expectedYaw",anchor.yaw());
    tag.putInt("expectedPitch",anchor.magneticPitch());
    tag.putInt("expectedRoll",anchor.magneticRoll());
    return tag;
  }

  private static Angles rotated(RoadAnchorBlockEntity anchor,Axis axis,int step,boolean magnetic) {
    return new Angles(dev.jonny.createroads.math.Snapping.yaw(anchor.yaw() + (axis == Axis.YAW ? step : 0),15),
        Math.clamp(anchor.magneticPitch() + (axis == Axis.PITCH ? step : 0),magnetic ? -90 : -60,magnetic ? 90 : 60),
        Math.clamp(anchor.magneticRoll() + (axis == Axis.ROLL ? step : 0),magnetic ? -720 : -15,magnetic ? 720 : 15));
  }

  private static boolean magnetic(Minecraft mc,RoadAnchorBlockEntity anchor) {
    return MagneticAnchorBlock.magnetic(anchor.getBlockState())
        || MagneticNetwork.armsAt(mc.level,anchor.getBlockPos()) > 0;
  }

  private static void rotate(Minecraft mc,RoadAnchorBlockEntity anchor,Axis axis) {
    int step = mc.player.isShiftKeyDown() ? -15 : 15;
    var tag = command(anchor);
    if (magnetic(mc,anchor)) {
      tag.putInt(axis.name().toLowerCase(Locale.ROOT) + "Step",step);
    } else {
      var angles = rotated(anchor,axis,step,false);
      tag.putString("op","TOOL_EDIT");
      tag.putString("action","ROTATE_ANCHOR");
      tag.put("position",RoadCodec.vector(anchor.point().position()));
      tag.putDouble("yaw",angles.yaw);
      tag.putInt("pitch",angles.pitch);
      tag.putInt("roll",angles.roll);
    }
    RoadController.request(tag);
  }

  private static void tell(Minecraft mc,String message) {
    mc.player.displayClientMessage(Component.literal(message),true);
  }

  private static List<Ring> rings(RoadAnchorBlockEntity anchor) {
    var state = anchor.getBlockState();
    var orientation = state.hasProperty(BlockStateProperties.FACING)
        ? new Quaternionf(state.getValue(BlockStateProperties.FACING).getRotation()) : new Quaternionf();
    var center = Vec3.atCenterOf(anchor.getBlockPos());
    var origin = new V3(center.x,center.y,center.z).add(transform(orientation,0,.30f,0));
    var heading = new Quaternionf(orientation).rotateY((float)Math.toRadians(-anchor.yaw()));
    var tilt = new Quaternionf(heading).rotateX((float)Math.toRadians(-anchor.magneticPitch()));
    var rings = new ArrayList<Ring>();
    for (var axis : Axis.values()) {
      var points = new ArrayList<V3>();
      for (int i=0;i<=48;i++) {
        double angle = 2 * Math.PI * i / 48;
        float x = (float)(axis.radius * Math.cos(angle)), y = (float)(axis.radius * Math.sin(angle));
        var offset = switch (axis) {
          case YAW -> transform(orientation,x,0,y);
          case PITCH -> transform(heading,0,x,y);
          case ROLL -> transform(tilt,x,y,0);
        };
        points.add(origin.add(offset));
      }
      rings.add(new Ring(axis,points));
    }
    return rings;
  }

  private static V3 transform(Quaternionf rotation,float x,float y,float z) {
    var v = rotation.transform(new org.joml.Vector3f(x,y,z));
    return new V3(v.x,v.y,v.z);
  }

  private static Axis pick(Minecraft mc,List<Ring> rings) {
    var eye = mc.player.getEyePosition();
    var look = mc.player.getLookAngle();
    var origin = new V3(eye.x,eye.y,eye.z);
    var direction = new V3(look.x,look.y,look.z);
    double best = .15;
    Axis result = null;
    for (var ring : rings)
      for (int i=1;i<ring.points.size();i++) {
        var a = ring.points.get(i-1);
        var b = ring.points.get(i);
        var offset = a.sub(origin);
        var edge = b.sub(a);
        var lateral = offset.sub(direction.mul(offset.dot(direction)));
        var tangent = edge.sub(direction.mul(edge.dot(direction)));
        double t = Math.clamp(-lateral.dot(tangent)/Math.max(tangent.dot(tangent),1e-10),0,1);
        var point = offset.add(edge.mul(t));
        double depth = point.dot(direction);
        double distance = point.sub(direction.mul(depth)).length();
        if (depth > 0 && depth < 9 && distance < best) {
          best = distance;
          result = ring.axis;
        }
      }
    return result;
  }

  @SubscribeEvent
  public static void render(RenderLevelStageEvent event) {
    if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
    var mc = Minecraft.getInstance();
    var anchor = selected(mc);
    if (anchor == null) return;
    var rings = rings(anchor);
    var axis = pick(mc,rings);
    var buffers = mc.renderBuffers().bufferSource();
    var lines = buffers.getBuffer(RenderType.lines());
    var pose = event.getPoseStack();
    var camera = event.getCamera().getPosition();
    pose.pushPose();
    var origin = new V3(camera.x,camera.y,camera.z);
    for (var ring : rings)
      line(lines,pose,origin,ring.points,ring.axis.color,axis == ring.axis ? 255 : 160);
    if (axis != null) {
      int step = mc.player.isShiftKeyDown() ? -15 : 15;
      var angles = rotated(anchor,axis,step,magnetic(mc,anchor));
      double angle = switch (axis) {
        case YAW -> angles.yaw;
        case PITCH -> angles.pitch;
        case ROLL -> angles.roll;
      };
      tell(mc,axis.label + " " + Math.round(angle) + "° · click to apply");
      preview(mc,anchor,angles);
      for (var guide : guides) line(lines,pose,origin,guide,0x63dbff,140);
    }
    pose.popPose();
    buffers.endBatch(RenderType.lines());
  }

  private static void preview(Minecraft mc,RoadAnchorBlockEntity anchor,Angles angles) {
    var key = new DraftKey(mc.level,anchor.getBlockPos(),angles,MagneticNetwork.clientRevision(mc.level));
    if (key.equals(draftKey)) return;
    draftKey = key;
    var paths = new ArrayList<List<V3>>();
    var local = MagneticTrack.Port.of(anchor);
    var port = new MagneticTrack.Port(local.anchor(),local.mount(),angles.yaw,angles.pitch,angles.roll,local.magnetic());
    for (var track : MagneticNetwork.tracks(mc.level)) {
      if (!track.usesAnchor(port.anchor())) continue;
      try {
        var draft = track.update(track.startDock == null && track.start.anchor().equals(port.anchor()) ? port : track.start,
            track.endDock == null && track.end.anchor().equals(port.anchor()) ? port : track.end,
            track.width,track.style,track.trimFrom,track.trimTo);
        MagneticGeometry.validateSpan(draft);
        for (int side : new int[]{-1,1})
          paths.add(draft.frames.stream().map(f -> f.point(side*draft.widthAt(f.distance())*.5,.06)).toList());
      } catch (IllegalArgumentException invalid) {
        // The server validates the committed shape.
      }
    }
    if (!magnetic(mc,anchor)) {
      for (var road : ClientRoads.ROADS.values()) {
        if (road.points().stream().noneMatch(p -> anchor.id().equals(p.anchor()))) continue;
        var points = road.points().stream().map(p -> !anchor.id().equals(p.anchor()) ? p :
            new dev.jonny.createroads.road.RoadControlPoint(p.position(),angles.yaw,
                angles.roll == anchor.magneticRoll() ? p.bank() : angles.roll,
                angles.pitch == anchor.magneticPitch() ? p.grade() : Math.tan(Math.toRadians(angles.pitch)),
                p.tension(),p.transition(),p.anchor())).toList();
        var draft = new dev.jonny.createroads.road.RoadSpline(road.id(),road.owner(),road.revision(),
            points,road.settings(),road.junctions(),road.paint(),road.oneWayDirection());
        paths.add(draft.samples(.75).stream().map(sample -> sample.position().add(0,.14,0)).toList());
      }
    }
    guides = paths;
  }

  private static void line(VertexConsumer out,PoseStack pose,V3 origin,List<V3> points,int rgb,int alpha) {
    for (int i=1;i<points.size();i++) {
      var a = points.get(i-1);
      var b = points.get(i);
      var d = b.sub(a).normalized();
      for (var v : List.of(a,b))
        out.addVertex(pose.last(),(float)(v.x()-origin.x()),(float)(v.y()-origin.y()),(float)(v.z()-origin.z()))
            .setColor(rgb >> 16 & 255,rgb >> 8 & 255,rgb & 255,alpha)
            .setNormal(pose.last(),(float)d.x(),(float)d.y(),(float)d.z());
    }
  }
}
