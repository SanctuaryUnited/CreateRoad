package dev.jonny.createroads.road;

import dev.jonny.createroads.math.V3;
import java.util.*;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.index.strtree.STRtree;

/** Transverse X/Z curve intersections, refined against the actual cubics, never the road mesh. */
public final class RoadCrossings {
  private RoadCrossings() {}

  public record Crossing(
      RoadSpline other,
      int segment,
      double t,
      int otherSegment,
      double otherT,
      V3 onRoad,
      V3 onOther) {
    public V3 position() {
      return onRoad.lerp(onOther, .5);
    }
  }

  private record Leaf(int segment, double lo, double hi, Envelope bounds) {}

  /** Adaptive convex-hull bounds retain curved crossings and cache the unchanged target road. */
  public static final class CurveIndex {
    private final RoadSpline road;
    private final List<Leaf> leaves = new ArrayList<>();
    private final STRtree tree = new STRtree();
    private final Envelope bounds = new Envelope();

    public CurveIndex(RoadSpline road) {
      this.road = road;
      for (int s = 0; s < road.segments(); s++)
        subdivide(
            s, 0, 1, road.at(s, 0), road.handle(s, false), road.handle(s, true), road.at(s, 1), 0);
      for (Leaf leaf : leaves) {
        tree.insert(leaf.bounds, leaf);
        bounds.expandToInclude(leaf.bounds);
      }
      tree.build();
    }

    private void subdivide(int segment, double lo, double hi, V3 a, V3 b, V3 c, V3 d, int depth) {
      Envelope box = new Envelope();
      for (V3 p : List.of(a, b, c, d)) box.expandToInclude(p.x(), p.z());
      if (depth >= 18
          || (Math.max(box.getWidth(), box.getHeight()) <= 4
              && flatness(a, b, d) <= .005
              && flatness(a, c, d) <= .005)) {
        box.expandBy(1e-7);
        leaves.add(new Leaf(segment, lo, hi, box));
        return;
      }
      V3 ab = a.lerp(b, .5), bc = b.lerp(c, .5), cd = c.lerp(d, .5);
      V3 abc = ab.lerp(bc, .5), bcd = bc.lerp(cd, .5), mid = abc.lerp(bcd, .5);
      double t = (lo + hi) / 2;
      subdivide(segment, lo, t, a, ab, abc, mid, depth + 1);
      subdivide(segment, t, hi, mid, bcd, cd, d, depth + 1);
    }

    public List<Crossing> intersections(CurveIndex other) {
      if (!bounds.intersects(other.bounds)) return List.of();
      List<Crossing> found = new ArrayList<>();
      for (Leaf a : leaves)
        for (Object object : other.tree.query(a.bounds)) {
          Leaf b = (Leaf) object;
          Crossing crossing = refine(road, a, other.road, b);
          if (crossing != null
              && found.stream()
                  .noneMatch(
                      c ->
                          c.onRoad.distance(crossing.onRoad) < .001
                              && c.onOther.distance(crossing.onOther) < .001)) found.add(crossing);
        }
      found.sort(Comparator.comparingInt(Crossing::segment).thenComparingDouble(Crossing::t));
      return List.copyOf(found);
    }
  }

  private static double flatness(V3 a, V3 p, V3 b) {
    V3 d = b.sub(a), v = p.sub(a);
    double length = d.horizontal();
    return length < 1e-9 ? v.horizontal() : Math.abs(cross(v, d)) / length;
  }

  private static double cross(V3 a, V3 b) {
    return a.x() * b.z() - a.z() * b.x();
  }

  private static Crossing refine(RoadSpline road, Leaf a, RoadSpline other, Leaf b) {
    double t = (a.lo + a.hi) / 2, u = (b.lo + b.hi) / 2;
    for (int i = 0; i < 16; i++) {
      V3 p = road.at(a.segment, t), q = other.at(b.segment, u), delta = q.sub(p);
      V3 d = road.derivative(a.segment, t), e = other.derivative(b.segment, u);
      double det = cross(d, e);
      // Coincident/parallel ribbons do not define discrete intersections.
      if (Math.abs(det) < 1e-8 * Math.max(1, d.horizontal() * e.horizontal())) return null;
      if (delta.horizontal() < 1e-7) break;
      t += cross(delta, e) / det;
      u += cross(delta, d) / det;
      if (t < a.lo - .01 || t > a.hi + .01 || u < b.lo - .01 || u > b.hi + .01) return null;
    }
    if (t < -1e-8 || t > 1 + 1e-8 || u < -1e-8 || u > 1 + 1e-8) return null;
    t = Math.clamp(t, 0, 1);
    u = Math.clamp(u, 0, 1);
    V3 p = road.at(a.segment, t), q = other.at(b.segment, u);
    V3 d = road.derivative(a.segment, t), e = other.derivative(b.segment, u);
    if (Math.abs(cross(d, e)) < 1e-4 * Math.max(1, d.horizontal() * e.horizontal())) return null;
    if (p.sub(q).horizontal() > 1e-5
        || Math.abs(p.y() - q.y()) > RoadJunction.MAX_VERTICAL_OFFSET + 1e-6) return null;
    return new Crossing(other, a.segment, t, b.segment, u, p, q);
  }
}
