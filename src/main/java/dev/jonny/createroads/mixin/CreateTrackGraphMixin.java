package dev.jonny.createroads.mixin;

import dev.jonny.createroads.crossing.AutomaticCrossings;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.simibubi.create.content.trains.graph.TrackGraph", remap = false)
public abstract class CreateTrackGraphMixin {
  @Inject(
      method = {"connectNodes", "disconnectNodes", "invalidateBounds"},
      at = @At("TAIL"),
      require = 0)
  private void createRoads$tracksChanged(CallbackInfo ci) {
    AutomaticCrossings.tracksChanged();
  }
}
