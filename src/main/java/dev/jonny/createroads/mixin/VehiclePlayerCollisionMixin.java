package dev.jonny.createroads.mixin;

import com.sanctuary.roads.vehicle.RoadVehicle;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EntityGetter.class)
public interface VehiclePlayerCollisionMixin {
  @Redirect(method = "getEntityCollisions", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/level/EntityGetter;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
  private List<Entity> createRoads$walkNearVehicle(
      EntityGetter world, Entity mover, AABB bounds, Predicate<Entity> filter) {
    return world.getEntities(mover, bounds,
        mover instanceof Player ? filter.and(entity -> !(entity instanceof RoadVehicle)) : filter);
  }
}
