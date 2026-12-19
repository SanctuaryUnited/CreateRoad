package dev.jonny.createroads.anchor;

/** The authored top arrow points north; Minecraft yaw zero points south. */
public final class AnchorOrientation {
  private AnchorOrientation() {}

  public static float modelRotation(double minecraftYaw) {
    return (float) (180 - minecraftYaw);
  }
}
