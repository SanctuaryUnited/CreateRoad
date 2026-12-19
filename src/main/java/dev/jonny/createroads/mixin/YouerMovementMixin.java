package dev.jonny.createroads.mixin;

import dev.jonny.createroads.collision.RoadCollisionAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applied only when a hybrid server actually has Paper's alternate collision validator. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class YouerMovementMixin {
  @Inject(
      method =
          "hasNewCollision(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/world/phys/AABB;)Z",
      at = @At("RETURN"),
      cancellable = true,
      remap = false)
  private void createRoads$hybridCollision(
      ServerLevel world,
      Entity entity,
      AABB oldBox,
      AABB newBox,
      CallbackInfoReturnable<Boolean> callback) {
    if (!callback.getReturnValueZ() && RoadCollisionAccess.hasNewCollision(world, oldBox, newBox))
      callback.setReturnValue(true);
  }
}
