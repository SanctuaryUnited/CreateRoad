package dev.jonny.createroads.road;

import dev.jonny.createroads.math.*;
import java.util.*;

public record RoadSpline(
    UUID id,
    UUID owner,
    long revision,
    List<RoadControlPoint> points,
    RoadSettings settings,
    List<UUID> junctions,
    RoadPaint paint,
    int oneWayDirection) {
  public RoadSpline(
      UUID id,
      UUID owner,
      long revision,
      List<RoadControlPoint> points,
      RoadSettings settings,
      List<UUID> junctions,
      RoadPaint paint) {
    this(id, owner, revision, points, settings, junctions, paint, 1);
  }

  public RoadSpline(
      UUID id,
      UUID owner,
      long revision,
      List<RoadControlPoint> points,
      RoadSettings settings,
      List<UUID> junctions) {
    this(id, owner, revision, points, settings, junctions, RoadPaint.defaults(), 1);
  }

  public RoadSpline withPaint(RoadPaint p) {
    return new RoadSpline(id, owner, revision, points, settings, junctions, p, oneWayDirection);
  }

  public RoadSpline {
    Objects.requireNonNull(paint);
    if (settings.flow() != 0) oneWayDirection = settings.flow();
    if (oneWayDirection != 1 && oneWayDirection != -1)
      throw new IllegalArgumentException("Invalid lane travel direction.");
    points = List.copyOf(points);
    junctions = List.copyOf(junctions);
  }

  /** Explicit tangents let magnetic tracks retain the classic spline's authored positions. */
  public List<MagneticSpline.Frame> mountedSamples(
      List<V3> tangents, V3 startUp, double spacing) {
    if (tangents.size() != points.size())
      throw new IllegalArgumentException("One mounted tangent is required per control point.");
    var nodes = new ArrayList<MagneticSpline.Node>(points.size());
    for (int i = 0; i < points.size(); i++) {
      var point = points.get(i);
      nodes.add(new MagneticSpline.Node(point.position(), tangents.get(i), point.bank()));
    }
    return MagneticSpline.sample(nodes, startUp, spacing);
  }

  public int segments() {
    return points.size() - 1;
  }

  public RoadSplineGroup group() {
    return RoadSplineGroup.of(this);
  }

  private double slope(int i) {
    V3 a = points.get(Math.max(0, i - 1)).position(),
        b = points.get(Math.min(points.size() - 1, i + 1)).position();
    return (b.y() - a.y()) / Math.max(0.25, b.sub(a).horizontal());
  }

  public V3 handle(int segment, boolean end) {
    int i = segment + (end ? 1 : 0);
    double len =
        points.get(segment + 1).position().sub(points.get(segment).position()).horizontal() / 3;
    V3 d =
        Snapping.direction(points.get(i).yaw())
            .mul(len)
            .add(
                0,
                (Double.isNaN(points.get(i).grade()) ? slope(i) : points.get(i).grade()) * len,
                0);
    return points.get(i).position().add(d.mul(end ? -1 : 1));
  }

  public V3 at(int segment, double t) {
    V3 a = points.get(segment).position(),
        b = handle(segment, false),
        c = handle(segment, true),
        d = points.get(segment + 1).position();
    double u = 1 - t;
    V3 result =
        a.mul(u * u * u).add(b.mul(3 * u * u * t)).add(c.mul(3 * u * t * t)).add(d.mul(t * t * t));
    return shaped(segment)
        ? new V3(
            result.x(),
            SlopeProfile.height(points.get(segment), points.get(segment + 1), t),
            result.z())
        : result;
  }

  private boolean shaped(int s) {
    return !Double.isNaN(points.get(s).grade())
        && !Double.isNaN(points.get(s + 1).grade())
        && points.get(s).transition() > 0
        && points.get(s + 1).transition() > 0;
  }

  public V3 tangent(int segment, double t) {
    return derivative(segment, t).normalized();
  }

  public V3 derivative(int segment, double t) {
    V3 a = points.get(segment).position(),
        b = handle(segment, false),
        c = handle(segment, true),
        d = points.get(segment + 1).position();
    V3 result = CubicSpline.tangent(a, b, c, d, t);
    return shaped(segment)
        ? new V3(
            result.x(),
            SlopeProfile.derivative(points.get(segment), points.get(segment + 1), t),
            result.z())
        : result;
  }

  public record Sample(
      V3 position, V3 right, double distance, int segment, double t, double bank) {}

  public List<Sample> samples(double spacing) {
    List<Sample> out = new ArrayList<>();
    double length = 0;
    V3 previous = null;
    for (int s = 0; s < segments(); s++) {
      V3 a = points.get(s).position(),
          b = handle(s, false),
          c = handle(s, true),
          d = points.get(s + 1).position();
      double estimate = a.distance(b) + b.distance(c) + c.distance(d);
      int steps = Math.max(4, (int) Math.ceil(estimate / spacing));
      boolean shaped = shaped(s);
      for (int j = s == 0 ? 0 : 1; j <= steps; j++) {
        double t = (double) j / steps;
        double u = 1 - t;
        V3 p =
            a.mul(u * u * u)
                .add(b.mul(3 * u * u * t))
                .add(c.mul(3 * u * t * t))
                .add(d.mul(t * t * t));
        V3 dir = b.sub(a).mul(3 * u * u).add(c.sub(b).mul(6 * u * t)).add(d.sub(c).mul(3 * t * t));
        if (shaped) {
          p = new V3(p.x(), SlopeProfile.height(points.get(s), points.get(s + 1), t), p.z());
          dir =
              new V3(
                  dir.x(), SlopeProfile.derivative(points.get(s), points.get(s + 1), t), dir.z());
        }
        dir = dir.normalized();
        V3 right = new V3(dir.z(), 0, -dir.x()).normalized();
        if (previous != null) length += p.distance(previous);
        double bank = points.get(s).bank() * (1 - t) + points.get(s + 1).bank() * t;
        out.add(new Sample(p, right, length, s, t, bank));
        previous = p;
      }
    }
    return List.copyOf(out);
  }

  public record Hit(int segment, double t, V3 position, double distance) {}

  public Hit nearest(V3 p) {
    return nearest(p, samples(1));
  }

  public Hit nearest(V3 p, List<Sample> samples) {
    Hit best = null;
    for (int i = 1; i < samples.size(); i++) {
      Sample a = samples.get(i - 1), b = samples.get(i);
      V3 delta = b.position.sub(a.position);
      double u = Math.clamp(p.sub(a.position).dot(delta) / Math.max(1e-9, delta.dot(delta)), 0, 1);
      int seg = b.segment;
      double ta = a.segment == seg ? a.t : 0;
      double t = ta + (b.t - ta) * u;
      V3 projected = at(seg, t);
      double dist = p.distance(projected);
      if (best == null || dist < best.distance) best = new Hit(seg, t, projected, dist);
    }
    // Refine the parameter without moving the road's actual anchors.
    if (best == null) return null;
    int s = best.segment;
    double lo = Math.max(0, best.t - 0.04), hi = Math.min(1, best.t + 0.04);
    for (int k = 0; k < 16; k++) {
      double a = lo + (hi - lo) / 3, b = hi - (hi - lo) / 3;
      if (at(s, a).distance(p) < at(s, b).distance(p)) hi = b;
      else lo = a;
    }
    double t = (lo + hi) / 2;
    V3 v = at(s, t);
    if (at(s, 0).distance(p) < v.distance(p)) {
      t = 0;
      v = at(s, 0);
    }
    if (at(s, 1).distance(p) < v.distance(p)) {
      t = 1;
      v = at(s, 1);
    }
    return new Hit(s, t, v, v.distance(p));
  }

  /** Lane geometry for future adapters; graph connections are stored separately. */
  public List<V3> laneCenterline(int lane, double spacing) {
    if (lane < 0 || lane >= settings.maxLanes()) throw new IllegalArgumentException("lane");
    if (settings.maxLanes() >= 2) {
      var child = group().children().get(lane);
      return samples(spacing).stream().map(s -> child.at(s.segment(), s.t())).toList();
    }
    double offset = (lane + 0.5 - settings.lanes() / 2d) * settings.laneWidth();
    return samples(spacing).stream().map(s -> s.position.add(s.right.mul(offset))).toList();
  }

  public int laneDirection(int lane) {
    if (lane < 0 || lane >= settings.maxLanes()) throw new IllegalArgumentException("lane");
    if (settings.flow() != 0) return settings.flow();
    if (settings.lanes() == 1
        && settings.forwardLanes() < 0
        && (!settings.transitioning() || settings.transitionSide() == 0)) return oneWayDirection;
    boolean forward =
        settings.trafficSide() == RoadSettings.TrafficSide.RIGHT
            ? lane < settings.medianBoundary()
            : lane >= settings.medianBoundary();
    return forward ? 1 : -1;
  }
}
