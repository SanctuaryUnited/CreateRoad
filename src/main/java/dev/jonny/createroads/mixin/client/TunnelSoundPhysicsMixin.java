package dev.jonny.createroads.mixin.client;

import dev.jonny.createroads.client.TunnelAcoustics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Pseudo
@Mixin(targets="com.sonicether.soundphysics.SoundPhysics",remap=false)
abstract class TunnelSoundPhysicsMixin {
  @ModifyArgs(method="evaluateEnvironment(IDDDLnet/minecraft/sounds/SoundSource;Ljava/lang/String;Z)Lnet/minecraft/world/phys/Vec3;",
      at=@At(value="INVOKE",target="Lcom/sonicether/soundphysics/SoundPhysics;setEnvironment(IFFFFFFFFFF)V"),
      require=0)
  private static void createRoads$tunnelSend(Args args,int source,double x,double y,double z,
      SoundSource category,String sound,boolean auxiliaryOnly) {
    if(sound==null||!sound.startsWith("create_roads:")||category!=SoundSource.NEUTRAL||auxiliaryOnly)return;
    createRoads$mixWet(args);
  }

  @ModifyArgs(method="evaluateEnvironment(IDDDLnet/minecraft/sounds/SoundSource;Lnet/minecraft/resources/ResourceLocation;F)Lnet/minecraft/world/phys/Vec3;",
      at=@At(value="INVOKE",target="Lcom/sonicether/soundphysics/SoundPhysics;setEnvironment(IFFFFFFFFFF)V"),
      require=0)
  private static void createRoads$tunnelSendResource(Args args,int source,double x,double y,double z,
      SoundSource category,ResourceLocation sound,float directGain) {
    if(sound==null||!sound.getNamespace().equals("create_roads")||category!=SoundSource.NEUTRAL||directGain<=0)return;
    createRoads$mixWet(args);
  }

  @Unique
  private static void createRoads$mixWet(Args args) {
    float wet=TunnelAcoustics.wet();
    if(wet<.001f)return;
    for(int slot=1;slot<=4;slot++) {
      float natural=args.get(slot);
      float weight=switch(slot){case 1->.95f;case 2->.84f;case 3->.67f;default->.5f;};
      args.set(slot,Math.max(natural,wet*weight));
    }
  }
}
