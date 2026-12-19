package dev.jonny.createroads.mixin;

import dev.jonny.createroads.crossing.AutomaticCrossings;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.simibubi.create.content.trains.GlobalRailwayManager", remap = false)
public abstract class CreateRailwayManagerMixin {
  @Inject(
      method = {"putGraph", "removeGraph", "cleanUp"},
      at = @At("TAIL"),
      require = 0)
  private void createRoads$graphsChanged(CallbackInfo ci) {
    AutomaticCrossings.tracksChanged();
  }
}
