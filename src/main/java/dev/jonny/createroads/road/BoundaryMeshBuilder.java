package dev.jonny.createroads.road;

import java.util.*;

/** Each boundary is its own editable marking set. Dash cuts use arc length, independent of LOD. */
public final class BoundaryMeshBuilder {
  public static List<Integer> ids(RoadSettings settings) {
    List<Integer> ids = new ArrayList<>(List.of(-1, -2));
    for (int i = 1; i < settings.maxLanes(); i++) ids.add(i);
    return List.copyOf(ids);
  }

  public static String label(int id, RoadSettings settings) {
    return id == -1
        ? "Left edge"
        : id == -2
            ? "Right edge"
            : settings.flow() == 0 && id == settings.medianBoundary() ? "Median" : "Divider " + id;
  }

  public static double offset(RoadPath path, int id, RoadSpline.Sample sample) {
    double laneHalf = path.laneCount(sample) * path.road.settings().laneWidth() / 2;
    return id == -1 ? laneHalf - .12 : id == -2 ? -laneHalf + .12 : path.boundary(id, sample);
  }

  public static List<RoadMeshBuilder.Quad> build(RoadSpline road) {
    return build(road, ids(road.settings()));
  }

  public static List<RoadMeshBuilder.Quad> build(RoadSpline road, Collection<Integer> ids) {
    var path = new RoadPath(road);
    List<RoadMeshBuilder.Quad> out = new ArrayList<>();
    for (int id : ids)
      out.addAll(build(path, id, road.paint().boundary(id, road.settings()), false));
    return JunctionMeshBuilder.clearArtworkPaint(road, out);
  }

  public static List<RoadMeshBuilder.Quad> highlight(
      RoadSpline road, Collection<Integer> selected) {
    var path = new RoadPath(road);
    List<RoadMeshBuilder.Quad> out = new ArrayList<>();
    for (int id : selected)
      if (ids(road.settings()).contains(id))
        out.addAll(
            build(
                path,
                id,
                new RoadPaint.Boundary(
                    RoadPaint.Pattern.SOLID, 0x53e8d1, .35, 3, 3, .3, false, true),
                true));
    return List.copyOf(out);
  }

  private static List<RoadMeshBuilder.Quad> build(
      RoadPath path, int id, RoadPaint.Boundary b, boolean guide) {
    List<RoadMeshBuilder.Quad> out = new ArrayList<>();
    if (!b.visible() || b.pattern() == RoadPaint.Pattern.NONE) return out;
    int stripes =
        switch (b.pattern()) {
          case DOUBLE_SOLID, DOUBLE_DASHED, SOLID_DASHED, DASHED_SOLID -> 2;
          default -> 1;
        };
    for (int stripe = 0; stripe < stripes; stripe++) {
      int side = b.reverse() ? 1 - stripe : stripe;
      boolean dashed =
          switch (b.pattern()) {
            case DASHED, DOUBLE_DASHED -> true;
            case SOLID_DASHED -> side == 1;
            case DASHED_SOLID -> side == 0;
            default -> false;
          };
      double shift = stripes == 1 ? 0 : (stripe == 0 ? -.5 : .5) * b.separation();
      for (double start = 0; start < path.length - 1e-7; ) {
        if (Thread.currentThread().isInterrupted())
          throw new java.util.concurrent.CancellationException();
        double end = dashed ? Math.min(path.length, start + b.dash()) : path.length;
        for (double from = start; from < end - 1e-7; from += .5) {
          double to = Math.min(end, from + .5);
          var a = path.at(from);
          var c = path.at(to);
          if (id > 0
              && ((path.laneWidth(id - 1, a) < 1e-5 && path.laneWidth(id - 1, c) < 1e-5)
                  || (path.laneWidth(id, a) < 1e-5 && path.laneWidth(id, c) < 1e-5))) continue;
          double x = offset(path, id, a) + shift,
              z = offset(path, id, c) + shift,
              half = b.width() / 2;
          double up = guide ? .085 : .018;
          out.add(
              new RoadMeshBuilder.Quad(
                  RoadMeshBuilder.edge(a, x - half, up),
                  RoadMeshBuilder.edge(c, z - half, up),
                  RoadMeshBuilder.edge(c, z + half, up),
                  RoadMeshBuilder.edge(a, x + half, up),
                  0xff000000 | b.rgb(),
                  0,
                  up));
        }
        if (!dashed) break;
        start += b.dash() + b.gap();
      }
    }
    return List.copyOf(out);
  }
}
