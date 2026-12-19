package dev.jonny.createroads.mixin;

import dev.jonny.createroads.collision.ImmersiveVehiclesCollisionBridge;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optional integration with Immersive Vehicles' NeoForge 1.21.1 world wrapper. */
@Pseudo
@Mixin(targets = "mcinterface1211.WrapperWorld", remap = false)
public abstract class ImmersiveVehiclesWorldMixin {
  @Shadow(remap = false)
  @Final
  protected Level world;

  @Inject(
      method = "getBlockHardness",
      at = @At("HEAD"),
      cancellable = true,
      remap = false,
      require = 1)
  private void createRoads$protectOverlay(@Coerce Object point, CallbackInfoReturnable<Float> ci) {
    if (ImmersiveVehiclesCollisionBridge.isVirtualContact(world, point)) {
      ci.setReturnValue(Float.MAX_VALUE);
    }
  }

  @Inject(
      method = "isBlockLiquid",
      at = @At("HEAD"),
      cancellable = true,
      remap = false,
      require = 1)
  private void createRoads$solidOverlay(@Coerce Object point, CallbackInfoReturnable<Boolean> ci) {
    if (ImmersiveVehiclesCollisionBridge.isVirtualContact(world, point)) {
      ci.setReturnValue(false);
    }
  }

  @Inject(method = "updateBoundingBoxCollisions", at = @At("RETURN"), remap = false, require = 1)
  private void createRoads$vehicleContact(
      @Coerce Object box, @Coerce Object motion, boolean ignoreIfGreater, CallbackInfo ci) {
    ImmersiveVehiclesCollisionBridge.update(world, box, motion, ignoreIfGreater);
  }

  @Inject(
      method = "checkForCollisions",
      at = @At("RETURN"),
      cancellable = true,
      remap = false,
      require = 1)
  private void createRoads$vehicleOverlap(
      @Coerce Object box,
      @Coerce Object offset,
      boolean clearCache,
      boolean breakLeaves,
      CallbackInfoReturnable<Boolean> ci) {
    if (!ci.getReturnValueZ() && ImmersiveVehiclesCollisionBridge.overlaps(world, box, offset)) {
      ci.setReturnValue(true);
    }
  }
}
