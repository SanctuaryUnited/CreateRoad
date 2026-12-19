package dev.jonny.createroads.mixin;

import dev.jonny.createroads.magnetic.MagneticMotion;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class MagneticPlayerTravel extends LivingEntity {
    protected MagneticPlayerTravel(EntityType<? extends LivingEntity> type,Level level){super(type,level);}

    @Inject(method="travel",at=@At("HEAD"),cancellable=true)
    private void createRoads$walkOnMagneticTrack(Vec3 input,CallbackInfo info){
        if(MagneticMotion.walk((Player)(Object)this,input,jumping))info.cancel();
    }
}
