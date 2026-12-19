package dev.jonny.createroads.mixin.client;

import dev.jonny.createroads.race.RaceClient;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ClientLevel.class)
abstract class RaceDaylight {
  /** Override LevelTimeAccess's default visual clock without intercepting ClientLevel.tickTime. */
  public long dayTime() {
    return RaceClient.daylight(((ClientLevel)(Object)this).getDayTime());
  }
}
