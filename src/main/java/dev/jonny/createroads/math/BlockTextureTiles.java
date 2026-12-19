package dev.jonny.createroads.math;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Clip a surface triangle against the world block grid while retaining its original height. */
public final class BlockTextureTiles {
  private BlockTextureTiles() {}

  public record Tile(int x, int z, List<V3> vertices) {
    public float u(V3 vertex) {
      return (float) Math.clamp(vertex.x() - x, 0, 1);
    }

    public float v(V3 vertex) {
      return (float) Math.clamp(vertex.z() - z, 0, 1);
    }
  }

  public static void split(V3 a, V3 b, V3 c, Consumer<Tile> output) {
    int minX = (int) Math.floor(Math.min(a.x(), Math.min(b.x(), c.x())));
    int maxX = (int) Math.ceil(Math.max(a.x(), Math.max(b.x(), c.x())));
    int minZ = (int) Math.floor(Math.min(a.z(), Math.min(b.z(), c.z())));
    int maxZ = (int) Math.ceil(Math.max(a.z(), Math.max(b.z(), c.z())));
    var triangle = List.of(a, b, c);
    for (int x = minX; x < maxX; x++) {
      var strip = clip(clip(triangle, true, x, true), true, x + 1, false);
      if (strip.size() < 3) continue;
      for (int z = minZ; z < maxZ; z++) {
        var polygon = clip(clip(strip, false, z, true), false, z + 1, false);
        if (polygon.size() < 3) continue;
        double twiceArea = 0;
        for (int i = 1; i + 1 < polygon.size(); i++) {
          var p = polygon.get(i).sub(polygon.getFirst());
          var q = polygon.get(i + 1).sub(polygon.getFirst());
          twiceArea += p.x() * q.z() - p.z() * q.x();
        }
        if (Math.abs(twiceArea) > 1e-9) output.accept(new Tile(x, z, List.copyOf(polygon)));
      }
    }
  }

  private static List<V3> clip(List<V3> input, boolean x, int boundary, boolean keepAbove) {
    if (input.isEmpty()) return input;
    var output = new ArrayList<V3>(5);
    V3 previous = input.getLast();
    double previousDistance = distance(previous, x, boundary, keepAbove);
    for (V3 current : input) {
      double currentDistance = distance(current, x, boundary, keepAbove);
      if ((currentDistance > 0 && previousDistance < 0)
          || (currentDistance < 0 && previousDistance > 0))
        output.add(previous.lerp(current, previousDistance / (previousDistance - currentDistance)));
      if (currentDistance >= 0) output.add(current);
      previous = current;
      previousDistance = currentDistance;
    }
    return output;
  }

  private static double distance(V3 point, boolean x, int boundary, boolean keepAbove) {
    double delta = (x ? point.x() : point.z()) - boundary;
    return keepAbove ? delta : -delta;
  }
}
