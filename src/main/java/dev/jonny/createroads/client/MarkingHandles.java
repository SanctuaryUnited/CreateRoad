package dev.jonny.createroads.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.DecorationEditing;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Moves authored asphalt junction paint in arc-distance increments. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT)
public final class MarkingHandles {
  private static final V3 UP = new V3(0, 1, 0);
  private static final int BLUE = 0xff73d4ff;
  private static Target chosen;
  private static RoadJunction awaiting;
  private static long sentAt;

  private enum Kind { CROSSWALK, STOP, ARROW }
  private record Key(UUID junction, UUID road, int sign, Kind kind, int lane) {}
  private record Target(Key key, RoadJunction junction, RoadPath path, double anchor, double distance,
      double lateral, double centerOffset) {
    V3 point() {
      var sample = sample();
      return RoadMeshBuilder.edge(sample, lateral, .085);
    }
    RoadSpline.Sample sample() { return path.at(anchor + key.sign * (distance + centerOffset)); }
    V3 forward() {
      var at = sample();
      return path.road.tangent(at.segment(), at.t()).mul(key.sign).normalized();
    }
    V3 handle(int direction) { return point().add(UP.mul(.54)).add(forward().mul(direction * .85)); }
  }

  private MarkingHandles() {}

  private static boolean active(Minecraft mc) {
    return mc.level != null && mc.player != null && mc.player.isCreative() && mc.screen == null
        && !AnchorGizmo.active() && !DecorationHandles.editing()
        && DecorationEditing.wrench(mc.player.getMainHandItem());
  }

  private static double gap(Minecraft mc, V3 point) {
    var aim = mc.player.getLookAngle();
    var eye = mc.player.getEyePosition();
    var relative = point.sub(new V3(eye.x, eye.y, eye.z));
    var forward = new V3(aim.x, aim.y, aim.z);
    double depth = relative.dot(forward);
    return depth <= 0 || depth > 16 ? Double.POSITIVE_INFINITY
        : relative.sub(forward.mul(depth)).length();
  }

  private static List<Target> nearby(Minecraft mc) {
    var result = new ArrayList<Target>();
    var eye = new V3(mc.player.getX(), mc.player.getY(), mc.player.getZ());
    var paths = new HashMap<UUID, RoadPath>();
    for (var patch : ClientRoads.GEOMETRY.patches()) {
      if (patch.origin().distance(eye) > 100) continue;
      for (var arm : patch.approaches()) {
        var road = ClientRoads.ROADS.get(arm.road());
        var junction = ClientRoads.JUNCTIONS.get(arm.junction());
        if (road == null || junction == null) continue;
        var link = junction.attachments().stream().filter(a -> a.road().equals(road.id())).findFirst().orElse(null);
        if (link == null) continue;
        var path = paths.computeIfAbsent(road.id(), ignored -> new RoadPath(road));
        double at = path.distance(link.segment(),link.t());
        var flags = road.settings().junctionMarkings();
        var style = junction.markingOverrides().getOrDefault(JunctionApproachStyle.key(arm.road(),arm.sign()),
            JunctionApproachStyle.defaults());
        if (flags.crosswalks() && style.crosswalkVisible()) {
          double half = path.half(path.at(at)) - road.settings().shoulder();
          for (int i = -3; i <= 3; i++) {
            result.add(new Target(new Key(junction.id(), road.id(), arm.sign(), Kind.CROSSWALK, i),
                junction,path,at,arm.crosswalkNear(),half * i / 4,.5 * (arm.crosswalkFar()-arm.crosswalkNear())));
          }
        }
        for (int lane : arm.incoming()) {
          if (arm.stopVisible()) result.add(new Target(new Key(junction.id(),road.id(),arm.sign(),Kind.STOP,lane),
              junction,path,at,arm.stop(),path.laneOffset(lane,path.at(at + arm.sign() * arm.stop())),.15));
          if (flags.arrows() && !arm.turns().isEmpty()
              && arm.arrow() + 3 < (arm.sign() > 0 ? path.length - at : at))
            result.add(new Target(new Key(junction.id(),road.id(),arm.sign(),Kind.ARROW,lane),
                junction,path,at,arm.arrow(),path.laneOffset(lane,path.at(at + arm.sign() * arm.arrow())),1));
        }
      }
    }
    return result;
  }

  @SubscribeEvent(priority = EventPriority.HIGH)
  public static void click(InputEvent.InteractionKeyMappingTriggered event) {
    var mc = Minecraft.getInstance();
    if (event.isCanceled() || !active(mc) || !event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND) return;
    if (chosen == null) {
      chosen = nearby(mc).stream().filter(target -> gap(mc,target.point()) < .5)
          .min(Comparator.comparingDouble(target -> gap(mc,target.point()))).orElse(null);
      if (chosen == null) return;
      mc.player.displayClientMessage(Component.literal("Click an arrow to move the marking ¼ block"), true);
    } else if (mc.player.isShiftKeyDown()) {
      chosen = null;
      awaiting = null;
    } else if (awaiting == null) {
      double back = gap(mc, chosen.handle(-1)), forward = gap(mc, chosen.handle(1));
      if (Math.min(back, forward) <= .58) send(mc, forward < back ? 1 : -1);
    }
    event.setSwingHand(false);
    event.setCanceled(true);
  }

  private static void send(Minecraft mc, int direction) {
    var latest = ClientRoads.JUNCTIONS.get(chosen.key.junction);
    if (!chosen.junction.equals(latest)) return;
    String approach = JunctionApproachStyle.key(chosen.key.road, chosen.key.sign);
    var styles = new LinkedHashMap<>(latest.markingOverrides());
    var old = styles.getOrDefault(approach,JunctionApproachStyle.defaults());
    double value = chosen.distance + direction * .25;
    double available = chosen.key.sign > 0 ? chosen.path.length-chosen.anchor : chosen.anchor;
    if (value < 0 || value > 96 || chosen.key.kind == Kind.CROSSWALK && value + old.depth() + .3 >= available) return;
    var style = switch (chosen.key.kind) {
      case CROSSWALK -> new JunctionApproachStyle(value, old.stop(), old.depth(), old.stripe(),
          old.gap(), old.crosswalkVisible(), old.stopVisible(), old.arrow());
      case STOP -> new JunctionApproachStyle(old.crosswalk(), value, old.depth(), old.stripe(),
          old.gap(), old.crosswalkVisible(), old.stopVisible(), old.arrow());
      case ARROW -> old.withArrow(value);
    };
    if (!style.fits(available)) return;
    styles.put(approach, style);
    var data = new CompoundTag();
    data.putString("op", "JUNCTION_MARKINGS");
    data.putUUID("id", latest.id());
    data.put("expected", RoadCodec.junction(latest));
    data.put("junction", RoadCodec.junction(latest.withMarkings(styles)));
    RoadController.request(data);
    awaiting = latest;
    sentAt = mc.level.getGameTime();
  }

  @SubscribeEvent public static void tick(ClientTickEvent.Post ignored) {
    var mc = Minecraft.getInstance();
    if (!active(mc)) { chosen = null; awaiting = null; return; }
    if (chosen == null) return;
    var latest = ClientRoads.JUNCTIONS.get(chosen.key.junction);
    if (latest == null) { chosen = null; awaiting = null; return; }
    if (!latest.equals(chosen.junction)) {
      var key = chosen.key;
      chosen = nearby(mc).stream().filter(target -> target.key.equals(key) && target.junction.equals(latest))
          .findFirst().orElse(chosen);
    }
    if (awaiting != null && (chosen.junction.equals(latest) && !awaiting.equals(latest)
        || mc.level.getGameTime() - sentAt > 50)) awaiting = null;
  }

  @SubscribeEvent public static void render(RenderLevelStageEvent event) {
    if (chosen == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
    var camera = event.getCamera().getPosition();
    var matrix = event.getPoseStack().last().pose();
    var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
    for (int sign : new int[]{-1, 1})
      for (var face : DecorationEditing.handle(chosen.handle(sign), chosen.forward(), UP, chosen.sample().right(), sign, BLUE))
        for (var point : List.of(face.a(),face.b(),face.c()))
          buffer.addVertex(matrix,(float)(point.x()-camera.x),(float)(point.y()-camera.y),(float)(point.z()-camera.z))
              .setColor(BLUE);
    RenderSystem.setShader(GameRenderer::getPositionColorShader);
    RenderSystem.disableCull();
    try { BufferUploader.drawWithShader(buffer.buildOrThrow()); }
    finally { RenderSystem.enableCull(); }
  }
}
