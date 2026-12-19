package dev.jonny.createroads.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.signals.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class GateArmRenderer implements BlockEntityRenderer<SignalMarker> {
  private static final float STRIPE_LENGTH = .5F;

  public GateArmRenderer(BlockEntityRendererProvider.Context context) {}

  @SubscribeEvent
  public static void register(EntityRenderersEvent.RegisterRenderers event) {
    event.registerBlockEntityRenderer(CreateRoads.SIGNAL_ENTITY.get(), GateArmRenderer::new);
  }

  @Override public void render(SignalMarker marker, float partialTick, PoseStack pose,
      MultiBufferSource buffers, int light, int overlay) {
    var state = marker.getBlockState();
    if (!(state.getBlock() instanceof SignalBlock signal) || !signal.kind().gate()) return;
    var front = state.getValue(SignalBlock.FACING);
    var reach = state.getValue(SignalBlock.REVERSED) ? front.getCounterClockWise() : front.getClockWise();
    float yaw = (float) Math.toDegrees(Math.atan2(-reach.getStepZ(), reach.getStepX()));
    pose.pushPose();
    pose.translate(.5, .98, .5);
    pose.mulPose(Axis.YP.rotationDegrees(yaw));
    pose.mulPose(Axis.ZP.rotationDegrees(marker.armAngle(partialTick)));
    var dispatcher = Minecraft.getInstance().getBlockRenderer();
    for (int i = 0; i < state.getValue(SignalBlock.ARM) * 2; i++) {
      pose.pushPose();
      pose.translate(i * STRIPE_LENGTH, -.0825, -.07);
      pose.scale(STRIPE_LENGTH, .165F, .14F);
      var stripe = i % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.RED_CONCRETE;
      dispatcher.renderSingleBlock(stripe.defaultBlockState(), pose, buffers, light, overlay);
      pose.popPose();
    }
    if(signal.kind()==SignalBlock.Kind.GATE_LIT
        && state.getValue(SignalBlock.ASPECT)!=SignalBlock.Aspect.DARK) {
      boolean second=state.getValue(SignalBlock.ASPECT)==SignalBlock.Aspect.WARN_RIGHT
          || state.getValue(SignalBlock.ASPECT)==SignalBlock.Aspect.DOWN_RIGHT;
      for(int index=second?1:0;index<state.getValue(SignalBlock.ARM);index+=2) {
        pose.pushPose();
        pose.translate(index+.32,-.045,-.095);
        pose.scale(.18F,.09F,.19F);
        dispatcher.renderSingleBlock(Blocks.REDSTONE_BLOCK.defaultBlockState(),pose,buffers,
            net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,overlay);
        pose.popPose();
      }
    }
    pose.popPose();
  }

  @Override public AABB getRenderBoundingBox(SignalMarker marker) {
    return new AABB(marker.getBlockPos()).inflate(marker.getBlockState().getValue(SignalBlock.ARM));
  }
}
