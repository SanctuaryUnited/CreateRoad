package dev.jonny.createroads.mixin;

import dev.jonny.createroads.magnetic.MagneticMotion;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class MagneticPlayerPackets {
    @Shadow public ServerPlayer player;
    @Shadow private boolean clientIsFloating;

    @Inject(method="handleMovePlayer",at=@At("RETURN"))
    private void createRoads$acceptMagneticContact(ServerboundMovePlayerPacket packet,CallbackInfo ci){
        if(player.isPassenger()||player.isSpectator()||player.getAbilities().flying||!packet.hasPosition())return;
        var accepted=player.position();
        var reported=new Vec3(packet.getX(accepted.x),packet.getY(accepted.y),packet.getZ(accepted.z));
        if(accepted.distanceToSqr(reported)<.04&&player.isAlive()){
            MagneticMotion.syncAccepted(player);
            if(MagneticMotion.supports(player))clientIsFloating=false;
        }
    }
}
