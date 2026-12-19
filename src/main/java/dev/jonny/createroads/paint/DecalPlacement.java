package dev.jonny.createroads.paint;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;

/** Lane arc coordinates preserve the spline and glyph shapes while snapping. */
public final class DecalPlacement {
  private DecalPlacement() {}

  public static double snap(double distance, double length, double step) {
    return Math.clamp(step > 0 ? Math.round(distance / step) * step : distance, 0, length);
  }

  public static double width(RoadSpline road, RoadArtwork.Decal d) {
    return road.settings().laneWidth() * .72 * d.scale();
  }

  public static double length(RoadSpline road, RoadArtwork.Decal d) {
    if (!d.vertical() || !d.symbol().lettering()) return 5 * d.scale();
    String value = PavementAtlas.value(d.symbol(), d.text());
    return width(road, d) * Math.max(1, value.codePointCount(0, value.length())) * 1.25;
  }

  public static String invalid(RoadSpline road, RoadArtwork.Decal d) {
    if (d.lane() >= road.settings().maxLanes()) return "This lane no longer exists.";
    var p = new RoadPath(road);
    double w = width(road, d) / 2, l = length(road, d) / 2;
    int dir = road.laneDirection(d.lane()) * (d.reverse() ? -1 : 1);
    double angle = Math.toRadians(d.rotation()), c = Math.cos(angle), s = Math.sin(angle);
    int steps = Math.max(1, (int) Math.ceil(2 * l / .25));
    for (int i = 0; i <= steps; i++)
      for (double x : new double[] {-w, w}) {
        double y = -l + 2 * l * i / steps;
        double dx = (x + d.lateral()) * c - y * s,
            at = d.station() * p.length + dir * ((x + d.lateral()) * s + y * c);
        if (at < 0 || at > p.length)
          return "Sticker extends past the road end. Move it inward or allow clipping.";
        if (Math.abs(dx) > p.laneWidth(d.lane(), p.at(at)) / 2 - .015)
          return "Sticker extends outside its lane. Reduce scale/rotation or allow clipping.";
      }
    return "";
  }

  public static boolean contains(RoadPath p, RoadArtwork.Decal d, double distance, double lateral) {
    if (d.lane() >= p.road.settings().maxLanes()) return false;
    int dir = p.road.laneDirection(d.lane()) * (d.reverse() ? -1 : 1);
    var sample = p.at(distance);
    double dx = (p.laneOffset(d.lane(), sample) - lateral) * dir,
        dy = (distance - d.station() * p.length) * dir;
    double r = Math.toRadians(d.rotation()),
        x = dx * Math.cos(r) + dy * Math.sin(r) - d.lateral(),
        y = -dx * Math.sin(r) + dy * Math.cos(r);
    return Math.abs(x) <= width(p.road, d) / 2 + .08 && Math.abs(y) <= length(p.road, d) / 2 + .08;
  }

  public static List<RoadMeshBuilder.Quad> outline(
      RoadSpline road, RoadArtwork.Decal d, int color) {
    var p = new RoadPath(road);
    double w = width(road, d) / 2, l = length(road, d) / 2;
    var out = new ArrayList<RoadMeshBuilder.Quad>();
    for (int side : new int[] {-1, 1}) {
      for (double y = -l; y < l; y += .25)
        add(out, p, d, side * w - .025, y, side * w + .025, Math.min(l, y + .25), color);
      for (double x = -w; x < w; x += .25)
        add(out, p, d, x, side * l - .025, Math.min(w, x + .25), side * l + .025, color);
    }
    return List.copyOf(out);
  }

  private static void add(
      List<RoadMeshBuilder.Quad> out,
      RoadPath p,
      RoadArtwork.Decal d,
      double x,
      double y,
      double xx,
      double yy,
      int color) {
    out.add(
        new RoadMeshBuilder.Quad(
            point(p, d, x, y), point(p, d, x, yy), point(p, d, xx, yy), point(p, d, xx, y), color));
  }

  private static V3 point(RoadPath p, RoadArtwork.Decal d, double x, double y) {
    double r = Math.toRadians(d.rotation()),
        dir = p.road.laneDirection(d.lane()) * (d.reverse() ? -1 : 1);
    double dx = ((x + d.lateral()) * Math.cos(r) - y * Math.sin(r)) * dir;
    var at =
        p.at(
            Math.clamp(
                d.station() * p.length + ((x + d.lateral()) * Math.sin(r) + y * Math.cos(r)) * dir,
                0,
                p.length));
    return RoadMeshBuilder.edge(at, p.laneOffset(d.lane(), at) - dx, .085);
  }
}
