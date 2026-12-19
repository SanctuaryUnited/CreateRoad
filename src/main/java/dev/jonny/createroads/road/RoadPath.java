package dev.jonny.createroads.road;

import java.util.*;

/** Arc-distance lookup shared by paint and modules; constructed only on geometry changes. */
public final class RoadPath {
  public final RoadSpline road;
  public final List<RoadSpline.Sample> samples;
  public final double length;

  public RoadPath(RoadSpline road) {
    this.road = road;
    samples = road.samples(.5);
    length = samples.getLast().distance();
  }

  public double half(RoadSpline.Sample sample) {
    return road.settings().widthAt(sample.distance(), length) / 2;
  }

  public double laneCount(RoadSpline.Sample sample) {
    return road.settings().laneCountAt(sample.distance(), length);
  }

  public double laneOffset(int lane, RoadSpline.Sample sample) {
    return (boundary(lane, sample) + boundary(lane + 1, sample)) / 2;
  }

  public double boundary(int boundary, RoadSpline.Sample sample) {
    return road.settings().laneBoundaryAt(boundary, sample.distance(), length);
  }

  public double laneWidth(int lane, RoadSpline.Sample sample) {
    return road.settings().laneWidthAt(lane, sample.distance(), length);
  }

  public int laneAt(RoadSpline.Sample sample, double lateral) {
    for (int lane = 0; lane < road.settings().maxLanes(); lane++)
      if (laneWidth(lane, sample) > .05
          && lateral >= boundary(lane, sample) - 1e-6
          && lateral <= boundary(lane + 1, sample) + 1e-6) return lane;
    return -1;
  }

  public RoadSpline.Sample closest(dev.jonny.createroads.math.V3 point) {
    double best = Double.POSITIVE_INFINITY, distance = 0;
    for (int i = 1; i < samples.size(); i++) {
      var a = samples.get(i - 1);
      var b = samples.get(i);
      double dx = b.position().x() - a.position().x(),
          dy = b.position().y() - a.position().y(),
          dz = b.position().z() - a.position().z();
      double u =
          Math.clamp(
              ((point.x() - a.position().x()) * dx
                      + (point.y() - a.position().y()) * dy
                      + (point.z() - a.position().z()) * dz)
                  / Math.max(1e-9, dx * dx + dy * dy + dz * dz),
              0,
              1);
      double x = point.x() - (a.position().x() + dx * u),
          y = point.y() - (a.position().y() + dy * u),
          z = point.z() - (a.position().z() + dz * u);
      double squared = x * x + y * y + z * z;
      if (squared < best) {
        best = squared;
        distance = a.distance() + (b.distance() - a.distance()) * u;
      }
    }
    return at(distance);
  }

  public double distance(int segment, double t) {
    for (int i = 1; i < samples.size(); i++) {
      var b = samples.get(i);
      var a = samples.get(i - 1);
      if (b.segment() == segment && b.t() >= t) {
        double lo = a.segment() == segment ? a.t() : 0;
        return a.distance()
            + (b.distance() - a.distance())
                * Math.clamp((t - lo) / Math.max(1e-9, b.t() - lo), 0, 1);
      }
    }
    return length;
  }

  public RoadSpline.Sample at(double distance) {
    double d = Math.clamp(distance, 0, length);
    int lo = 1, hi = samples.size() - 1;
    while (lo < hi) {
      int mid = (lo + hi) / 2;
      if (samples.get(mid).distance() < d) lo = mid + 1;
      else hi = mid;
    }
    var a = samples.get(lo - 1);
    var b = samples.get(lo);
    double f = Math.clamp((d - a.distance()) / Math.max(1e-9, b.distance() - a.distance()), 0, 1);
    double t = (a.segment() == b.segment() ? a.t() : 0) * (1 - f) + b.t() * f;
    var tangent = road.tangent(b.segment(), t);
    var right = new dev.jonny.createroads.math.V3(tangent.z(), 0, -tangent.x()).normalized();
    return new RoadSpline.Sample(
        road.at(b.segment(), t),
        right,
        d,
        b.segment(),
        t,
        road.points().get(b.segment()).bank() * (1 - t)
            + road.points().get(b.segment() + 1).bank() * t);
  }
}
