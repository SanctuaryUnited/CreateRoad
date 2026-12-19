package dev.jonny.createroads.hybrid.client;

import dev.jonny.createroads.*;
import dev.jonny.createroads.client.*;
import dev.jonny.createroads.hybrid.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.network.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT)
public final class HybridClient {
  private record Ghost(BlockPos origin, List<PrefabPlan.Cell> cells) {}

  private static final dev.jonny.createroads.road.LatestGeometry<Ghost> WORK =
      new dev.jonny.createroads.road.LatestGeometry<>(
          dev.jonny.createroads.road.GeometryWorkers.PREVIEW);
  private static int validateCursor;
  private static boolean blocked;
  private static BlockPos origin;
  private static PrefabPlan.Spec spec;
  private static List<PrefabPlan.Cell> preview = List.of();
  private static BlockPos previewKey;
  private static boolean valid;
  private static long nextClick;
  private static V3 start;
  public static List<V3> route = List.of();
  private static net.minecraft.client.multiplayer.ClientLevel world;

  public static void status(String s) {
    var p = Minecraft.getInstance().player;
    if (p != null)
      p.displayClientMessage(Component.literal(s == null ? "Operation failed" : s), true);
  }

  public static void send(CompoundTag t) {
    PacketDistributor.sendToServer(new RoadPackets.Edit(t));
  }

  public static boolean receive(CompoundTag t) {
    if (!t.getString("type").equals("hybridRoute")) return false;
    var mc = Minecraft.getInstance();
    if (mc.level == null
        || !mc.level.dimension().location().toString().equals(t.getString("dimension")))
      return true;
    var points = new ArrayList<V3>();
    for (var tag : t.getList("points", 10)) {
      var p = (CompoundTag) tag;
      points.add(new V3(p.getDouble("x"), p.getDouble("y"), p.getDouble("z")));
    }
    route = List.copyOf(points);
    return true;
  }

  public static BlockPos aimed() {
    var mc = Minecraft.getInstance();
    return mc.hitResult instanceof BlockHitResult hit ? hit.getBlockPos() : null;
  }

  public static boolean modularAim() {
    var mc = Minecraft.getInstance();
    var p = aimed();
    return mc.level != null
        && p != null
        && (mc.level.getBlockState(p).getBlock() instanceof HybridBlocks.Surface
            || mc.level.getBlockState(p).getBlock() instanceof HybridBlocks.Marking);
  }

  public static BlockPos placement() {
    var mc = Minecraft.getInstance();
    if (mc.hitResult instanceof BlockHitResult hit)
      return mc.level.getBlockState(hit.getBlockPos()).canBeReplaced()
          ? hit.getBlockPos()
          : hit.getBlockPos().relative(hit.getDirection());
    return mc.player == null ? BlockPos.ZERO : mc.player.blockPosition();
  }

  public static void beginPreview(BlockPos o, PrefabPlan.Spec s) {
    origin = o;
    spec = s;
    previewKey = null;
    update(o);
    status(
        "Ghost active: right-click to build, left-click or Backspace to cancel. R changes"
            + " settings.");
  }

  private static void update(BlockPos p) {
    if (p.equals(previewKey)) return;
    previewKey = p;
    origin = p;
    preview = List.of();
    valid = false;
    validateCursor = 0;
    blocked = false;
    var settings = spec;
    WORK.request(() -> new Ghost(p, PrefabPlan.build(p, settings)));
  }

  private static void pollGhost() {
    try {
      var ready = WORK.poll();
      if (ready != null && ready.origin.equals(origin)) {
        preview = ready.cells;
        validateCursor = 0;
        blocked = false;
      }
      if (origin == null || preview.isEmpty()) return;
      var l = Minecraft.getInstance().level;
      int max = Math.min(preview.size(), validateCursor + 1024);
      while (validateCursor < max) {
        var p = preview.get(validateCursor++).pos();
        if (!l.hasChunkAt(p) || !l.getBlockState(p).isAir()) blocked = true;
      }
      valid = validateCursor == preview.size() && !blocked;
    } catch (RuntimeException ex) {
      valid = false;
      status(ex.getMessage());
    }
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post e) {
    var mc = Minecraft.getInstance();
    if (mc.level != world) {
      WORK.clear();
      world = mc.level;
      route = List.of();
      preview = List.of();
      origin = null;
      start = null;
      nextClick = 0;
    }
    if (mc.player == null || mc.screen != null) return;
    boolean prefab = mc.player.getMainHandItem().is(HybridBlocks.PREFAB.get());
    if (prefab) {
      if (origin != null) {
        update(placement());
        pollGhost();
      }
      while (RoadClient.SETTINGS.consumeClick())
        mc.setScreen(new HybridScreen(origin != null ? origin : placement(), false));
      while (RoadClient.CANCEL.consumeClick()) {
        origin = null;
        preview = List.of();
      }
      while (RoadClient.UNDO.consumeClick()) {
        var t = new CompoundTag();
        t.putString("op", "HYBRID_UNDO");
        t.putLong("pos", mc.player.blockPosition().asLong());
        send(t);
      }
    } else if (PavementRoller.holding() && modularAim())
      while (RoadClient.SETTINGS.consumeClick()) mc.setScreen(new HybridScreen(aimed(), true));
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public static void use(InputEvent.InteractionKeyMappingTriggered e) {
    var mc = Minecraft.getInstance();
    if (mc.player == null
        || mc.level == null
        || mc.screen != null
        || e.getHand() != InteractionHand.MAIN_HAND) return;
    var held = mc.player.getMainHandItem();
    boolean prefab = held.is(HybridBlocks.PREFAB.get()),
        map = held.is(HybridBlocks.MAP.get()),
        paint = PavementRoller.holding() && modularAim();
    if (!prefab && !map && !paint) return;
    if (!e.isUseItem() && !e.isAttack()) return;
    e.setCanceled(true);
    e.setSwingHand(false);
    if (mc.level.getGameTime() < nextClick) return;
    nextClick = mc.level.getGameTime() + 5;
    if (e.isAttack()) {
      preview = List.of();
      origin = null;
      if (map) {
        start = null;
        route = List.of();
      }
      return;
    }
    if (paint) {
      mc.setScreen(new HybridScreen(aimed(), true));
      return;
    }
    if (prefab) {
      if (origin == null) {
        mc.setScreen(new HybridScreen(placement(), false));
        return;
      }
      if (!valid) {
        status("Preview is blocked. Choose a clear, loaded area.");
        return;
      }
      var t = new CompoundTag();
      t.putString("op", "HYBRID_PLACE");
      t.putLong("pos", origin.asLong());
      t.put("spec", spec.save());
      send(t);
      origin = null;
      preview = List.of();
      return;
    }
    var r = AnchorController.pick();
    V3 point = null;
    if (r != null) {
      var hit = RoadController.pickRoad(r);
      if (hit != null) point = hit.position();
    }
    if (point == null) {
      var p = aimed();
      if (p != null && mc.level.getBlockState(p).getBlock() instanceof HybridBlocks.Surface)
        point = new V3(p.getX() + .5, p.getY() + 1, p.getZ() + .5);
    }
    if (point == null) {
      status("Aim at a modular road or spline surface.");
      return;
    }
    if (start == null) {
      start = point;
      status("Start selected. Right-click your destination; left-click clears navigation.");
      return;
    }
    var t = new CompoundTag();
    t.putString("op", "HYBRID_ROUTE");
    t.putLong("pos", mc.player.blockPosition().asLong());
    t.putDouble("sx", start.x());
    t.putDouble("sy", start.y());
    t.putDouble("sz", start.z());
    t.putDouble("ex", point.x());
    t.putDouble("ey", point.y());
    t.putDouble("ez", point.z());
    send(t);
    start = null;
  }

  @SubscribeEvent
  public static void render(RenderLevelStageEvent e) {
    if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
    var mc = Minecraft.getInstance();
    if (mc.level == null) return;
    var pose = e.getPoseStack();
    var camera = e.getCamera().getPosition();
    pose.pushPose();
    pose.translate(-camera.x, -camera.y, -camera.z);
    var buffers = mc.renderBuffers().bufferSource();
    var lines = buffers.getBuffer(RenderType.lines());
    if (origin != null) {
      int count = 0;
      for (var c : preview) {
        if (count++ >= 2048) break;
        LevelRenderer.renderLineBox(
            pose, lines, new AABB(c.pos()), valid ? .1f : 1f, valid ? 1f : .15f, .3f, .65f);
      }
    }
    if (mc.screen instanceof HybridScreen screen && screen.painting()) {
      var pos = screen.targetBlock();
      double y = pos.getY() + 1.025;
      var type =
          RenderType.entityTranslucent(
              net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                  CreateRoads.MOD_ID, "textures/block/" + screen.previewTexture() + ".png"));
      var out = buffers.getBuffer(type);
      int rgb = screen.previewColor().getTextureDiffuseColor();
      V3[] q = {
        new V3(pos.getX(), y, pos.getZ()),
        new V3(pos.getX(), y, pos.getZ() + 1),
        new V3(pos.getX() + 1, y, pos.getZ() + 1),
        new V3(pos.getX() + 1, y, pos.getZ())
      };
      for (int k = 0; k < 4; k++) {
        var v = q[k];
        out.addVertex(pose.last().pose(), (float) v.x(), (float) v.y(), (float) v.z())
            .setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, 180)
            .setUv(k >= 2 ? 1 : 0, k == 1 || k == 2 ? 1 : 0)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT)
            .setNormal(pose.last(), 0, 1, 0);
      }
      buffers.endBatch(type);
    }
    if (!route.isEmpty()) {
      var out =
          buffers.getBuffer(
              RenderType.entityTranslucent(
                  net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                      CreateRoads.MOD_ID, "textures/misc/white.png")));
      for (int i = 1; i < route.size(); i++) {
        var a = route.get(i - 1);
        var b = route.get(i);
        if (a.distance(new V3(camera.x, camera.y, camera.z)) > HybridSettings.distance) continue;
        var d = b.sub(a);
        var side = new V3(d.z(), 0, -d.x()).normalized().mul(.12);
        V3[] q = {
          a.add(side).add(0, .09, 0),
          b.add(side).add(0, .09, 0),
          b.sub(side).add(0, .09, 0),
          a.sub(side).add(0, .09, 0)
        };
        for (int k = 0; k < 4; k++) {
          var v = q[k];
          out.addVertex(pose.last().pose(), (float) v.x(), (float) v.y(), (float) v.z())
              .setColor(40, 170, 255, 190)
              .setUv(k >= 2 ? 1 : 0, k == 1 || k == 2 ? 1 : 0)
              .setOverlay(OverlayTexture.NO_OVERLAY)
              .setLight(LightTexture.FULL_BRIGHT)
              .setNormal(pose.last(), 0, 1, 0);
        }
      }
    }
    buffers.endBatch(RenderType.lines());
    buffers.endBatch(
        RenderType.entityTranslucent(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                CreateRoads.MOD_ID, "textures/misc/white.png")));
    pose.popPose();
  }
}
