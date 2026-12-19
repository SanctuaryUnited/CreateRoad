package dev.jonny.createroads.module;

import net.minecraft.world.level.Level;

/** The same dusk-to-dawn clock drives the server light nodes and the client lenses. */
public final class StreetlightSchedule {
  private StreetlightSchedule() {}

  public static boolean illuminated(Level level) {
    var dimension = level.dimensionType();
    return !dimension.hasSkyLight()
        || illuminatedAt(dimension.fixedTime().orElse(level.getDayTime()));
  }

  public static boolean illuminatedAt(long dayTime) {
    long tick = Math.floorMod(dayTime, 24000);
    return tick >= 13000 && tick < 23000;
  }
}
