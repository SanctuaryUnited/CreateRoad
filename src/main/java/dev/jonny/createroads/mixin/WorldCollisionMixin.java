package dev.jonny.createroads.mixin;

import dev.jonny.createroads.collision.RoadCollisionAccess;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** One shared source for movement, step-up, world queries and packet validation. */
@Mixin(CollisionGetter.class)
public interface WorldCollisionMixin {
  @Inject(method = "getBlockCollisions", at = @At("RETURN"), cancellable = true)
  private void createRoads$worldCollision(
      Entity entity, AABB bounds, CallbackInfoReturnable<Iterable<VoxelShape>> callback) {
    if ((Object) this instanceof Level level)
      callback.setReturnValue(
          RoadCollisionAccess.appendWorld(callback.getReturnValue(), level, bounds, entity));
  }
}
