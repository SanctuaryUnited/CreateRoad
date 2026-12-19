package dev.jonny.createroads.mixin;

import dev.jonny.createroads.collision.RoadCollisionAccess;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Overlay roads are physical support even though their terrain blocks remain air. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerRoadSupportMixin {
  @Inject(method = "noBlocksAround", at = @At("RETURN"), cancellable = true)
  private void createRoads$roadSupport(Entity entity, CallbackInfoReturnable<Boolean> callback) {
    if (callback.getReturnValueZ()
        && !RoadCollisionAccess.query(
                entity.level(), entity.getBoundingBox().inflate(.0625).expandTowards(0, -.55, 0))
            .isEmpty()) callback.setReturnValue(false);
  }
}
