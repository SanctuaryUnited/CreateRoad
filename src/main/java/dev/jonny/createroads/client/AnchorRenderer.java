package dev.jonny.createroads.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.RoadAnchorBlockEntity;
import dev.jonny.createroads.math.V3;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Actual block models for placed parents and derived lane children. No per-lane world entities. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT)
public final class AnchorRenderer implements BlockEntityRenderer<RoadAnchorBlockEntity> {
  public AnchorRenderer(BlockEntityRendererProvider.Context c) {}

  public static boolean visible() {
    var p = Minecraft.getInstance().player;
    return p != null && (tool(p.getMainHandItem()) || tool(p.getOffhandItem()));
  }

  private static boolean tool(net.minecraft.world.item.ItemStack s) {
    return s.is(CreateRoads.TOOL.get())
        || s.is(CreateRoads.ANCHOR_ITEM.get())
        || s.is(CreateRoads.MAGNETIC_ANCHOR_ITEM.get())
        || s.is(CreateRoads.PARKING_ITEM.get())
        || s.is(CreateRoads.ROAD_WAND.get())
        || s.is(CreateRoads.ROAD_AXE.get())
        || dev.jonny.createroads.module.DecorationEditing.wrench(s);
  }

  @Override
  public void render(
      RoadAnchorBlockEntity a,
      float pt,
      PoseStack pose,
      MultiBufferSource buffer,
      int light,
      int overlay) {
    if (!visible()) return;
    pose.pushPose();
    if (a.getBlockState().hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING)) {
      pose.translate(.5, .5, .5);
      pose.mulPose(a.getBlockState()
          .getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING)
          .getRotation());
      pose.translate(-.5, -.5, -.5);
    }
    pose.translate(.5, .08, .5);
    pose.mulPose(
        Axis.YP.rotationDegrees(
            dev.jonny.createroads.anchor.AnchorOrientation.modelRotation(a.yaw())));
    pose.translate(-.5, 0, -.5);
    var dispatcher = Minecraft.getInstance().getBlockRenderer();
    dispatcher
        .getModelRenderer()
        .renderModel(
            pose.last(),
            buffer.getBuffer(
                RenderType.entityCutoutNoCull(
                    net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS)),
            a.getBlockState(),
            dispatcher.getBlockModel(a.getBlockState()),
            1,
            1,
            1,
            light,
            overlay);
    pose.popPose();
  }

  @EventBusSubscriber(
      modid = CreateRoads.MOD_ID,
      bus = EventBusSubscriber.Bus.MOD,
      value = Dist.CLIENT)
  public static class Registration {
    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers e) {
      e.registerBlockEntityRenderer(CreateRoads.ANCHOR_ENTITY.get(), AnchorRenderer::new);
    }
  }

  @SubscribeEvent
  public static void children(RenderLevelStageEvent e) {
    if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || !visible()) return;
    var mc = Minecraft.getInstance();
    var camera = e.getCamera().getPosition();
    var pose = e.getPoseStack();
    var buffers = mc.renderBuffers().bufferSource();
    var seen = new HashSet<String>();
    var parents = new HashSet<java.util.UUID>();
    var visible = new LinkedHashMap<>(ClientRoads.VISIBLE_ROADS);
    if (AnchorController.draft != null)
      visible.put(AnchorController.draft.id(), AnchorController.draft);
    for (var r : visible.values()) {
      boolean parking = ClientRoads.parkingRoad(r.id());
      for (int index = 0; index < r.points().size(); index++) {
        var cp = r.points().get(index);
        if (cp.position().distance(new V3(camera.x, camera.y, camera.z)) > 80) continue;
        var markerPos =
            net.minecraft.core.BlockPos.containing(
                cp.position().x(), cp.position().y(), cp.position().z());
        if (cp.anchor() != null
            && parents.add(cp.anchor())
            && !(mc.level.getBlockEntity(markerPos) instanceof RoadAnchorBlockEntity)) {
          var p = cp.position().add(0, .12, 0);
          pose.pushPose();
          pose.translate(p.x() - camera.x, p.y() - camera.y, p.z() - camera.z);
          pose.mulPose(
              Axis.YP.rotationDegrees(
                  dev.jonny.createroads.anchor.AnchorOrientation.modelRotation(cp.yaw())));
          pose.translate(-.5, 0, -.5);
          var dispatcher = mc.getBlockRenderer();
          var state =
              (parking ? CreateRoads.PARKING_SUBANCHOR.get() : CreateRoads.ROAD_ANCHOR.get())
                  .defaultBlockState();
          dispatcher
              .getModelRenderer()
              .renderModel(
                  pose.last(),
                  buffers.getBuffer(
                      RenderType.entityCutoutNoCull(
                          net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS)),
                  state,
                  dispatcher.getBlockModel(state),
                  1,
                  1,
                  1,
                  0xf000f0,
                  net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
          pose.popPose();
        }
        int segment = index == r.points().size() - 1 ? index - 1 : index;
        double t = index == r.points().size() - 1 ? 1 : 0;
        for (var child : r.group().children()) {
          if (!child.open(segment, t)) continue;
          var p = child.at(segment, t).add(0, .12, 0);
          String key = p.toString() + ":" + child.direction();
          if (!seen.add(key)) continue;
          pose.pushPose();
          pose.translate(p.x() - camera.x, p.y() - camera.y, p.z() - camera.z);
          pose.mulPose(
              Axis.YP.rotationDegrees(
                  dev.jonny.createroads.anchor.AnchorOrientation.modelRotation(cp.yaw())
                      + (child.direction() < 0 ? 180 : 0)));
          pose.translate(-.5, 0, -.5);
          mc.getBlockRenderer()
              .renderSingleBlock(
                  (parking ? CreateRoads.PARKING_SUBANCHOR.get() : CreateRoads.ROAD_SUBANCHOR.get())
                      .defaultBlockState(),
                  pose,
                  buffers,
                  0xf000f0,
                  net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
          pose.popPose();
        }
      }
    }
  }
}
