package dev.jonny.createroads.math;

public final class Snapping {
  private Snapping() {}

  /** All horizontal grids share origin (0.5,0.5), including the half-block grid. */
  public static double horizontal(double value, double grid) {
    return grid <= 0 ? value : 0.5 + Math.floor((value - 0.5) / grid + 0.5) * grid;
  }

  public static double vertical(double value, double grid) {
    return grid <= 0 ? value : Math.floor(value / grid + 0.5) * grid;
  }

  public static V3 position(V3 p, double grid, double vertical) {
    return new V3(horizontal(p.x(), grid), vertical(p.y(), vertical), horizontal(p.z(), grid));
  }

  public static double wrap(double yaw) {
    return (yaw % 360 + 360) % 360;
  }

  public static double yaw(double angle, int step) {
    return wrap(step <= 0 ? angle : Math.floor(wrap(angle) / step + 0.5) * step);
  }

  /** Minecraft convention: 0 south, 90 west, 180 north, 270 east. */
  public static double heading(V3 from, V3 to) {
    return wrap(Math.toDegrees(Math.atan2(-(to.x() - from.x()), to.z() - from.z())));
  }

  public static V3 direction(double yaw) {
    double r = Math.toRadians(yaw);
    return new V3(-Math.sin(r), 0, Math.cos(r));
  }
}
