package dev.jonny.createroads.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.magnetic.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Wrench-driven, ray-selectable endpoints. A preview sends only its finalized interval. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT)
public final class DecorationHandles {
  private static final V3 UP = new V3(0, 1, 0);
  private static final double REACH = 16;
  private static Target target;
  private static ClientLevel dimension;
  private static double from, to, publishedFrom, publishedTo;
  private static int moving;
  private static long nextClick;
  private static List<MagneticDecor.Part> magneticPreview = List.of();
  static boolean editing() { return target != null; }

  private record Edge(V3 pos, V3 forward, V3 up, V3 lateral) {}
  private record Ray(V3 eye, V3 aim, double reach) {
    double gap(V3 p) {
      V3 offset = p.sub(eye);
      double depth = offset.dot(aim);
      return depth < 0 || depth > reach ? Double.POSITIVE_INFINITY
          : offset.sub(aim.mul(depth)).length();
    }
  }

  private record Station(double unit, double gap) {}

  private record Target(RoadPath road, MagneticTrack track, RoadModule module, int side) {
    double length() { return road != null ? road.length : track.length; }

    Edge edge(double unit) {
      double distance = unit * length();
      if (track != null) {
        var frame = track.at(distance);
        boolean truss = module.type().equals(MagneticTruss.TYPE);
        double offset = track.widthAt(distance) / 2 + (truss ? -.64 : .25);
        double altitude = truss ? -MagneticDeckMesh.THICKNESS-MagneticTruss.depth(module) : .61;
        return new Edge(frame.point(side * offset,altitude),frame.forward(),frame.up(),frame.right());
      }
      var s = road.at(distance);
      return new Edge(RoadMeshBuilder.edge(s, side * road.half(s), .65),
          road.road.tangent(s.segment(), s.t()), UP, s.right());
    }

    Station station(Ray ray, double first, double last) {
      int count = Math.max(1, (int) Math.ceil((last - first) * length() / .5));
      Station chosen = new Station(first, Double.POSITIVE_INFINITY);
      for (int i = 0; i <= count; i++) {
        double u = first + (last - first) * i / count;
        double gap = ray.gap(edge(u).pos);
        if (gap < chosen.gap) chosen = new Station(u, gap);
      }
      return chosen;
    }
  }

  private static Ray aim(Minecraft mc) {
    var eye = mc.player.getEyePosition();
    var look = mc.player.getLookAngle();
    return new Ray(new V3(eye.x, eye.y, eye.z), new V3(look.x, look.y, look.z), REACH);
  }

  private static void tell(Minecraft mc, String message) {
    mc.player.displayClientMessage(Component.literal(message), true);
  }

  private static boolean usable(Minecraft mc) {
    return mc.level != null && mc.player != null && mc.player.isCreative()
        && mc.screen == null && DecorationEditing.wrench(mc.player.getMainHandItem());
  }

  private static Target pick(Minecraft mc, Ray ray) {
    Target best = null;
    double gap = .85;
    var paths = new HashMap<UUID, RoadPath>();
    for (var layer : ClientRoads.MODULES.values()) {
      if (!layer.decorative() && !layer.type().equals("street_light")) continue;
      var road = ClientRoads.ROADS.get(layer.roads().getFirst());
      if (road == null || road.nearest(ray.eye, road.samples(3)).distance()
          > REACH + road.settings().maxWidth() * .5 + 3) continue;
      var path = paths.computeIfAbsent(road.id(), key -> new RoadPath(road));
      for (int side : new int[] {-1, 1}) {
        if (layer.side().equals(side < 0 ? "LEFT" : "RIGHT")) continue;
        var pick = new Target(path, null, layer, side);
        double distance = pick.station(ray, layer.from(), layer.to()).gap;
        if (distance < gap) { best = pick; gap = distance; }
      }
    }
    for (var track : MagneticNetwork.tracks(mc.level)) {
      if (track.bounds.distanceToSqr(mc.player.getEyePosition()) > REACH * REACH) continue;
      for (var layer : track.style.decorations())
        for (int side : new int[] {-1, 1}) {
          if (layer.side().equals(side < 0 ? "LEFT" : "RIGHT")) continue;
          var pick = new Target(null, track, layer, side);
          double distance = pick.station(ray, layer.from(), layer.to()).gap;
          if (distance < gap) { best = pick; gap = distance; }
        }
    }
    return best;
  }

  @SubscribeEvent
  public static void interact(InputEvent.InteractionKeyMappingTriggered event) {
    var mc = Minecraft.getInstance();
    if (event.isCanceled() || AnchorGizmo.active() || !usable(mc) || !event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND) return;
    var ray = aim(mc);
    var clicked = target == null ? pick(mc, ray) : target;
    if (clicked == null) return;
    event.setCanceled(true);
    event.setSwingHand(false);
    if (nextClick > mc.level.getGameTime()) return;
    nextClick = mc.level.getGameTime() + 4;
    if (mc.player.isShiftKeyDown()) { clear(); return; }
    if (target == null) {
      target = clicked;
      dimension = mc.level;
      from = publishedFrom = clicked.module.from();
      to = publishedTo = clicked.module.to();
      tell(mc, "Right-click a blue arrow to move that end. Sneak-right-click to cancel.");
      return;
    }
    if (moving == 0) {
      double start = ray.gap(target.edge(from).pos), end = ray.gap(target.edge(to).pos);
      if (Math.min(start, end) > .80) return;
      moving = start <= end ? -1 : 1;
      tell(mc, "Aim along the road edge and right-click to confirm.");
      return;
    }
    if (!aimEnd(ray)) return;
    var command = new CompoundTag();
    boolean magnetic = target.track != null;
    command.putString("op", magnetic ? "MAGNETIC_STRETCH_DECOR" : "STRETCH_DECOR");
    command.putUUID("id", magnetic ? target.track.id : target.road.road.id());
    command.putLong("revision", magnetic ? target.track.revision : target.road.road.revision());
    command.putUUID("module", target.module.id());
    command.putDouble("from", from);
    command.putDouble("to", to);
    RoadController.request(command);
    clear();
  }

  private static boolean aimEnd(Ray ray) {
    var station = target.station(ray, 0, 1);
    if (station.gap > 1.4) return false;
    double limit = Math.min(.05, .25 / target.length());
    if (moving < 0) from = Math.clamp(station.unit, 0, to - limit);
    else to = Math.clamp(station.unit, from + limit, 1);
    return true;
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post ignored) {
    var mc = Minecraft.getInstance();
    if (target == null) return;
    if (!usable(mc) || mc.level != dimension ||
        (target.road != null && ClientRoads.ROADS.get(target.road.road.id()) != target.road.road)
        || (target.track != null && !MagneticNetwork.live(mc.level, target.track))) {
      clear();
      nextClick = 0;
      return;
    }
    if (moving == 0 || !aimEnd(aim(mc)) || (from == publishedFrom && to == publishedTo)) return;
    publishedFrom = from;
    publishedTo = to;
    if (target.road != null) {
      var road = target.road.road;
      var layers = ClientRoads.MODULES.values().stream()
          .filter(m -> m.attachment() && m.roads().equals(List.of(road.id()))).toList();
      EditorPreview.attachmentPreview(road, DecorationEditing.stretch(layers, target.module.id(), from, to), true);
    } else {
      var layer = DecorationEditing.stretch(List.of(target.module), target.module.id(), from, to).getFirst();
      if (layer.type().equals(MagneticTruss.TYPE)) {
        var track = target.track.update(target.track.start,target.track.end,target.track.width,
            target.track.style.withDecorations(List.of(layer)),target.track.trimFrom,target.track.trimTo);
        var decks = MagneticNetwork.junctionDecks(mc.level,target.track);
        var approach = MagneticRenderer.approach(track);
        var mounts = MagneticTruss.survey(track,decks,approach,MagneticTruss.terrain(mc.level));
        magneticPreview = MagneticTruss.build(track,decks,approach,mounts);
      } else magneticPreview = MagneticDecor.build(target.track, layer, d -> false);
    }
  }

  private static void clear() {
    if (target != null && target.road != null) EditorPreview.clearPreview();
    target = null;
    moving = 0;
    dimension = null;
    magneticPreview = List.of();
  }

  @SubscribeEvent
  public static void render(RenderLevelStageEvent event) {
    if (target == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
    var camera = event.getCamera().getPosition();
    var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
    var matrix = event.getPoseStack().last().pose();
    for (int end : new int[] {-1, 1}) {
      var edge = target.edge(end < 0 ? from : to);
      int color = moving == end ? 0xff63ffad : 0xff63c8ff;
      for (var face : DecorationEditing.handle(edge.pos,edge.forward,edge.up,edge.lateral,end,color))
        for (var point : List.of(face.a(),face.b(),face.c()))
          vertex(buffer, matrix, point, camera, color);
    }
    if (moving != 0 && target.track != null) {
      for (var part : magneticPreview) {
        var face = part.face();
        for (var p : List.of(face.a(), face.b(), face.c(), face.a(), face.c(), face.d()))
          vertex(buffer, matrix, p, camera, 0xa063ffad);
      }
    }
    RenderSystem.setShader(GameRenderer::getPositionColorShader);
    RenderSystem.disableCull();
    RenderSystem.enableBlend();
    RenderSystem.defaultBlendFunc();
    try {
      BufferUploader.drawWithShader(buffer.buildOrThrow());
    } finally {
      RenderSystem.disableBlend();
      RenderSystem.enableCull();
    }
  }

  private static void vertex(BufferBuilder buffer, org.joml.Matrix4f matrix,
      V3 v, net.minecraft.world.phys.Vec3 camera, int color) {
    buffer.addVertex(matrix, (float) (v.x() - camera.x), (float) (v.y() - camera.y),
        (float) (v.z() - camera.z)).setColor(color);
  }
}
