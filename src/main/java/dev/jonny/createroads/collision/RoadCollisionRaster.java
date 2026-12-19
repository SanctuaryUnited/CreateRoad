package dev.jonny.createroads.collision;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;

/** Half-block footprint approximation of the actual ribbon, including bank and slope. */
public final class RoadCollisionRaster {
  public static final double CELL = 0.5;

  public record Box(double x0, double y0, double z0, double x1, double y1, double z1) {}

  private record Cell(int x, int z, int layer) {}

  public static List<Box> build(RoadSpline road) {
    Map<Cell, Double> cells = new HashMap<>();
    var samples = road.samples(0.35);
    double total = samples.getLast().distance();
    for (int i = 1; i < samples.size(); i++) {
      var a = samples.get(i - 1);
      var b = samples.get(i);
      double ha = road.settings().widthAt(a.distance(), total) / 2,
          hb = road.settings().widthAt(b.distance(), total) / 2;
      V3 p = RoadMeshBuilder.edge(a, -ha, 0),
          q = RoadMeshBuilder.edge(b, -hb, 0),
          r = RoadMeshBuilder.edge(b, hb, 0),
          s = RoadMeshBuilder.edge(a, ha, 0);
      triangle(cells, p, q, r);
      triangle(cells, p, r, s);
    }
    return boxes(cells);
  }

  public static List<Box> buildQuads(List<RoadMeshBuilder.Quad> quads) {
    Map<Cell, Double> cells = new HashMap<>();
    for (var q : quads) {
      if (q.offset() > 0) continue;
      if (q.texture() == 0
          && q.color() != 0xff34373c
          && q.color() != 0xffa5a5a0
          && q.color() != 0xff806044
          && q.color() != RoadMeshBuilder.surfaceColor(RoadSettings.Surface.ASPHALT)
          && q.color() != RoadMeshBuilder.surfaceColor(RoadSettings.Surface.CONCRETE)) continue;
      triangle(cells, q.a(), q.b(), q.c());
      triangle(cells, q.a(), q.c(), q.d());
    }
    return boxes(cells);
  }

  public static List<Box> buildDeckQuads(List<RoadMeshBuilder.Quad> quads) {
    Map<Cell, Double> cells = new HashMap<>();
    for (var q : quads) {
      triangle(cells, q.a(), q.b(), q.c());
      triangle(cells, q.a(), q.c(), q.d());
    }
    return boxes(cells);
  }

  private static List<Box> boxes(Map<Cell, Double> cells) {
    List<Box> out = new ArrayList<>(cells.size());
    cells.forEach(
        (c, y) ->
            out.add(
                new Box(c.x * CELL, y - 0.22, c.z * CELL, (c.x + 1) * CELL, y, (c.z + 1) * CELL)));
    return List.copyOf(out);
  }

  private static void triangle(Map<Cell, Double> cells, V3 a, V3 b, V3 c) {
    double det = (b.z() - c.z()) * (a.x() - c.x()) + (c.x() - b.x()) * (a.z() - c.z());
    if (Math.abs(det) < 1e-10) return;
    int x0 = (int) Math.floor(Math.min(a.x(), Math.min(b.x(), c.x())) / CELL),
        x1 = (int) Math.floor(Math.max(a.x(), Math.max(b.x(), c.x())) / CELL);
    int z0 = (int) Math.floor(Math.min(a.z(), Math.min(b.z(), c.z())) / CELL),
        z1 = (int) Math.floor(Math.max(a.z(), Math.max(b.z(), c.z())) / CELL);
    for (int x = x0; x <= x1; x++)
      for (int z = z0; z <= z1; z++) {
        double px = (x + 0.5) * CELL, pz = (z + 0.5) * CELL;
        double u = ((b.z() - c.z()) * (px - c.x()) + (c.x() - b.x()) * (pz - c.z())) / det;
        double v = ((c.z() - a.z()) * (px - c.x()) + (a.x() - c.x()) * (pz - c.z())) / det,
            w = 1 - u - v;
        if (u >= -1e-6 && v >= -1e-6 && w >= -1e-6) {
          double y = a.y() * u + b.y() * v + c.y() * w;
          // A single road may cross above itself. Do not collapse distinct decks.
          cells.merge(new Cell(x, z, (int) Math.floor(y / 2)), y, Math::max);
        }
      }
  }
}
