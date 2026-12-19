package dev.jonny.createroads.road;

import dev.jonny.createroads.math.V3;
import java.util.UUID;

/** NaN grade retains legacy interpolation. Anchored sections have independent vertical controls. */
public record RoadControlPoint(
    V3 position,
    double yaw,
    double bank,
    double grade,
    double tension,
    double transition,
    UUID anchor) {
  public RoadControlPoint(V3 position, double yaw, double bank) {
    this(position, yaw, bank, Double.NaN, 1, 12, null);
  }

  public RoadControlPoint(V3 position, double yaw) {
    this(position, yaw, 0);
  }

  public RoadControlPoint moved(V3 p) {
    return new RoadControlPoint(p, yaw, bank, grade, tension, transition, anchor);
  }

  public RoadControlPoint heading(double y) {
    return new RoadControlPoint(position, y, bank, grade, tension, transition, anchor);
  }

  public boolean anchored() {
    return anchor != null;
  }

  public boolean validShape() {
    return (Double.isNaN(grade) || Double.isFinite(grade) && Math.abs(grade) <= 4)
        && Double.isFinite(tension)
        && tension >= .1
        && tension <= 3
        && Double.isFinite(transition)
        && transition >= 0
        && transition <= 128;
  }
}
